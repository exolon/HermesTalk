#!/usr/bin/env python3
"""Audit ELF PT_LOAD alignment and ZIP storage alignment for Android 16 KB page-size compliance.

Zero external dependencies (Python 3 standard library only).
Inspects every `.so` shared library inside one or more `.aab` or `.apk` archives.
"""

from __future__ import annotations

import argparse
import pathlib
import struct
import sys
import zipfile
from dataclasses import dataclass

PAGE_16K = 16384
PAGE_4K = 4096
PT_LOAD = 1
ARCH_64BIT_ABIS = {"arm64-v8a", "x86_64"}


@dataclass
class SoAuditRow:
    archive_name: str
    entry_path: str
    abi: str
    elf_class: str
    pt_load_aligns: list[int]
    zip_stored: bool
    zip_data_offset: int
    elf_16k_ok: bool
    zip_16k_ok: bool | None
    status: str


def parse_elf_pt_load_aligns(data: bytes) -> tuple[str, list[int]]:
    if len(data) < 64 or data[:4] != b"\x7fELF":
        raise ValueError("Not a valid ELF binary")

    ei_class = data[4]
    ei_data = data[5]
    endian = "<" if ei_data == 1 else ">" if ei_data == 2 else None
    if endian is None:
        raise ValueError(f"Unsupported ELF endianness: {ei_data}")

    aligns: list[int] = []
    if ei_class == 2:  # ELF64
        e_phoff = struct.unpack_from(f"{endian}Q", data, 32)[0]
        e_phentsize, e_phnum = struct.unpack_from(f"{endian}HH", data, 54)
        for i in range(e_phnum):
            off = e_phoff + i * e_phentsize
            p_type = struct.unpack_from(f"{endian}I", data, off)[0]
            if p_type == PT_LOAD:
                p_align = struct.unpack_from(f"{endian}Q", data, off + 48)[0]
                aligns.append(p_align)
        return "ELF64", aligns

    if ei_class == 1:  # ELF32
        e_phoff = struct.unpack_from(f"{endian}I", data, 28)[0]
        e_phentsize, e_phnum = struct.unpack_from(f"{endian}HH", data, 42)
        for i in range(e_phnum):
            off = e_phoff + i * e_phentsize
            p_type = struct.unpack_from(f"{endian}I", data, off)[0]
            if p_type == PT_LOAD:
                p_align = struct.unpack_from(f"{endian}I", data, off + 28)[0]
                aligns.append(p_align)
        return "ELF32", aligns

    raise ValueError(f"Unsupported ELF class: {ei_class}")


def zip_entry_data_offset(raw_file, info: zipfile.ZipInfo) -> int:
    raw_file.seek(info.header_offset + 26)
    fname_len, extra_len = struct.unpack("<HH", raw_file.read(4))
    return info.header_offset + 30 + fname_len + extra_len


def infer_abi(entry_path: str) -> str:
    parts = entry_path.split("/")
    for i, part in enumerate(parts):
        if part == "lib" and i + 1 < len(parts):
            return parts[i + 1]
    return "unknown"


def audit_archive(path: pathlib.Path) -> list[SoAuditRow]:
    if not path.is_file():
        raise FileNotFoundError(f"Archive not found: {path}")

    is_apk = path.suffix.lower() == ".apk"
    rows: list[SoAuditRow] = []

    with path.open("rb") as raw_f, zipfile.ZipFile(raw_f, "r") as zf:
        so_entries = sorted(
            (info for info in zf.infolist() if info.filename.endswith(".so")),
            key=lambda i: i.filename,
        )
        for info in so_entries:
            blob = zf.read(info)
            elf_class, aligns = parse_elf_pt_load_aligns(blob)
            abi = infer_abi(info.filename)
            is_64bit = abi in ARCH_64BIT_ABIS or elf_class == "ELF64"
            elf_ok = bool(aligns) and all(a >= PAGE_16K and a % PAGE_16K == 0 for a in aligns)

            zip_stored = info.compress_type == zipfile.ZIP_STORED
            data_offset = zip_entry_data_offset(raw_f, info)
            zip_ok: bool | None = (zip_stored and data_offset % PAGE_16K == 0) if is_apk else None

            if not is_64bit:
                status = "INFO (32-bit)"
            elif elf_ok and (zip_ok is None or zip_ok):
                status = "PASS"
            else:
                status = "FAIL"

            rows.append(
                SoAuditRow(
                    archive_name=path.name,
                    entry_path=info.filename,
                    abi=abi,
                    elf_class=elf_class,
                    pt_load_aligns=aligns,
                    zip_stored=zip_stored,
                    zip_data_offset=data_offset,
                    elf_16k_ok=elf_ok,
                    zip_16k_ok=zip_ok,
                    status=status,
                )
            )

    return rows


def format_align(aligns: list[int]) -> str:
    if not aligns:
        return "none"
    unique = sorted(set(aligns))
    return ",".join(f"{a} ({a // 1024}KB)" if a % 1024 == 0 else str(a) for a in unique)


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(
        description="Audit 16 KB ELF PT_LOAD and ZIP alignment for Android .aab / .apk archives."
    )
    parser.add_argument(
        "archives",
        nargs="*",
        help="Paths to .aab / .apk files (defaults to release AAB + arm64 APK).",
    )
    args = parser.parse_args(argv)

    default_paths = [
        pathlib.Path("android/app/build/outputs/bundle/release/app-release.aab"),
        pathlib.Path("android/app/build/outputs/apk/release/app-arm64-v8a-release.apk"),
    ]
    targets = [pathlib.Path(p) for p in args.archives] if args.archives else default_paths

    all_rows: list[SoAuditRow] = []
    for target in targets:
        all_rows.extend(audit_archive(target))

    if not all_rows:
        print("No .so native libraries found in target archives.")
        return 0

    header = (
        f"{'Archive':<30} {'ABI':<12} {'Library':<44} {'Class':<6} "
        f"{'PT_LOAD p_align':<20} {'ZIP':<18} {'Status'}"
    )
    print(header)
    print("-" * len(header))

    failures = 0
    for row in all_rows:
        if row.status == "FAIL":
            failures += 1
        lib_name = pathlib.PurePosixPath(row.entry_path).name
        if row.zip_16k_ok is None:
            zip_col = "STORED" if row.zip_stored else "DEFLATED (AAB)"
        else:
            mod_kb = (
                "16KB"
                if row.zip_data_offset % PAGE_16K == 0
                else ("4KB" if row.zip_data_offset % PAGE_4K == 0 else "UNALIGNED")
            )
            zip_col = f"{'STORED' if row.zip_stored else 'DEFLATED'}/{mod_kb}"

        print(
            f"{row.archive_name:<30} {row.abi:<12} {lib_name:<44} {row.elf_class:<6} "
            f"{format_align(row.pt_load_aligns):<20} {zip_col:<18} {row.status}"
        )

    print()
    if failures > 0:
        print(f"RESULT: FAIL ({failures} 64-bit native library check(s) failed 16 KB alignment).")
        return 1

    print("RESULT: PASS (all 64-bit native libraries satisfy 16 KB ELF & APK ZIP alignment).")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
