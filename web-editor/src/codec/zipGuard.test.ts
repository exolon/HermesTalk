import { strToU8, zipSync, type Zippable } from 'fflate';
import { describe, expect, it } from 'vitest';
import {
  assertSafeZipEntryPath,
  isSafeZipEntryPath,
  MAX_UNCOMPRESSED_BYTES,
  MAX_ZIP_ENTRIES,
  ObzSecurityError,
  safeUnzipObz,
} from './zipGuard';

function expectSecurityError(fn: () => unknown, reason: ObzSecurityError['reason']): void {
  let caught: unknown;
  try {
    fn();
  } catch (err) {
    caught = err;
  }
  expect(caught).toBeInstanceOf(ObzSecurityError);
  expect((caught as ObzSecurityError).reason).toBe(reason);
}

/**
 * Patches the uncompressed-size fields (local header + central directory) of a single-entry
 * ZIP so we can verify the real 250 MB pre-inflate guard without allocating 250 MB in RAM.
 */
function craftZipWithDeclaredSize(declaredUncompressedSize: number): Uint8Array {
  const base = zipSync({ 'boards/big.obf': [strToU8('{}'), { level: 0 }] });
  const copy = new Uint8Array(base);
  const view = new DataView(copy.buffer, copy.byteOffset, copy.byteLength);

  // Local file header signature PK\x03\x04 -> uncompressed size at offset 22
  expect(view.getUint32(0, true)).toBe(0x04034b50);
  view.setUint32(22, declaredUncompressedSize, true);

  // Locate Central Directory header PK\x01\x02 -> uncompressed size at +24
  let cdOffset = -1;
  for (let i = 0; i <= copy.length - 4; i += 1) {
    if (view.getUint32(i, true) === 0x02014b50) {
      cdOffset = i;
      break;
    }
  }
  expect(cdOffset).toBeGreaterThan(0);
  view.setUint32(cdOffset + 24, declaredUncompressedSize, true);
  return copy;
}

describe('zipGuard', () => {
  it('accepts safe relative POSIX and Greek UTF-8 paths', () => {
    expect(assertSafeZipEntryPath('manifest.json')).toBe('manifest.json');
    expect(assertSafeZipEntryPath('boards/home.obf')).toBe('boards/home.obf');
    expect(assertSafeZipEntryPath('boards/φαγητό.obf')).toBe('boards/φαγητό.obf');
    expect(assertSafeZipEntryPath('sounds/rec_abc123456789.m4a')).toBe('sounds/rec_abc123456789.m4a');
    expect(isSafeZipEntryPath('images/photo_0123456789abcdef.webp')).toBe(true);
  });

  it('rejects Zip-Slip traversal, absolute paths, drive letters, and null bytes', () => {
    const maliciousPaths = [
      '../evil.obf',
      'boards/../../evil.obf',
      '/etc/passwd',
      '\\Windows\\System32\\cmd.exe',
      'C:\\foo\\bar.obf',
      'C:/foo/bar.obf',
      'd:relative.obf',
      'boards/home\u0000.obf',
      '',
      '   ',
    ];

    for (const badPath of maliciousPaths) {
      expect(isSafeZipEntryPath(badPath)).toBe(false);
      expectSecurityError(() => assertSafeZipEntryPath(badPath), 'ZIP_SLIP');
    }
  });

  it('rejects malicious ZIP archive entries before inflating', () => {
    const evilZip = zipSync({ '../evil.obf': strToU8('{"id":"x"}') });
    expectSecurityError(() => safeUnzipObz(evilZip), 'ZIP_SLIP');

    const driveZip = zipSync({ 'C:\\foo\\board.obf': strToU8('{"id":"x"}') });
    expectSecurityError(() => safeUnzipObz(driveZip), 'ZIP_SLIP');

    const absZip = zipSync({ '/abs/board.obf': strToU8('{"id":"x"}') });
    expectSecurityError(() => safeUnzipObz(absZip), 'ZIP_SLIP');

    const nullZip = zipSync({ 'boards/a\u0000b.obf': strToU8('{"id":"x"}') });
    expectSecurityError(() => safeUnzipObz(nullZip), 'ZIP_SLIP');
  });

  it('rejects archives exceeding 2,000 entries pre-inflate', () => {
    const manyFiles: Zippable = {};
    const tiny = new Uint8Array([1]);
    for (let i = 0; i <= MAX_ZIP_ENTRIES; i += 1) {
      manyFiles[`images/f_${i}.bin`] = [tiny, { level: 0 }];
    }
    const zipBytes = zipSync(manyFiles);
    expectSecurityError(() => safeUnzipObz(zipBytes), 'TOO_MANY_ENTRIES');
  });

  it('rejects archives declaring > 250 MB uncompressed pre-inflate', () => {
    expect(MAX_UNCOMPRESSED_BYTES).toBe(250 * 1024 * 1024);
    const oversizedHeaderZip = craftZipWithDeclaredSize(MAX_UNCOMPRESSED_BYTES + 1);
    expectSecurityError(() => safeUnzipObz(oversizedHeaderZip), 'TOO_LARGE');
  });

  it('rejects archives whose actual inflated bytes exceed the byte cap', () => {
    const bigPayload = new Uint8Array(64 * 1024); // 64 KiB of zeros compresses tiny
    const zipBytes = zipSync({ 'images/bomb.bin': [bigPayload, { level: 9 }] });
    expectSecurityError(
      () => safeUnzipObz(zipBytes, { maxUncompressedBytes: 32 * 1024 }),
      'TOO_LARGE',
    );
  });
});
