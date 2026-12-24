import { useEffect, useRef, useState } from 'react';

const MIME_BY_EXTENSION: Record<string, string> = {
  '.webp': 'image/webp',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.svg': 'image/svg+xml',
  '.svgz': 'image/svg+xml',
  '.m4a': 'audio/mp4',
  '.mp4': 'audio/mp4',
  '.wav': 'audio/wav',
  '.mp3': 'audio/mpeg',
  '.ogg': 'audio/ogg',
  '.aac': 'audio/aac',
};

export function inferMediaMimeType(path: string, declaredType?: string | null): string {
  if (declaredType && declaredType.trim().length > 0) {
    return declaredType.trim();
  }
  const lower = path.toLowerCase();
  for (const [ext, mime] of Object.entries(MIME_BY_EXTENSION)) {
    if (lower.endsWith(ext)) return mime;
  }
  return 'application/octet-stream';
}

interface CacheEntry {
  bytes: Uint8Array;
  url: string;
}

/**
 * Centralized object-URL registry guaranteeing:
 * 1. Imported rasters and SVGs are rendered strictly via `<img src={blobUrl}>` (zero inline SVG).
 * 2. Every revoked/replaced/unmounted entry cleanly calls `URL.revokeObjectURL`.
 */
export class BlobUrlRegistry {
  private readonly map = new Map<string, CacheEntry>();

  sync(binaryEntries: Record<string, Uint8Array>): Record<string, string> {
    const nextPaths = new Set(Object.keys(binaryEntries));

    // Revoke removed entries
    for (const [path, existing] of this.map.entries()) {
      if (!nextPaths.has(path)) {
        URL.revokeObjectURL(existing.url);
        this.map.delete(path);
      }
    }

    const urls: Record<string, string> = {};
    for (const [path, bytes] of Object.entries(binaryEntries)) {
      const existing = this.map.get(path);
      if (existing && existing.bytes === bytes) {
        urls[path] = existing.url;
        continue;
      }
      if (existing) {
        URL.revokeObjectURL(existing.url);
      }
      const copy = new Uint8Array(bytes.byteLength);
      copy.set(bytes);
      const blob = new Blob([copy], { type: inferMediaMimeType(path) });
      const url = URL.createObjectURL(blob);
      this.map.set(path, { bytes, url });
      urls[path] = url;
    }
    return urls;
  }

  revokeAll(): void {
    for (const entry of this.map.values()) {
      URL.revokeObjectURL(entry.url);
    }
    this.map.clear();
  }
}

export function useBlobUrls(
  binaryEntries: Record<string, Uint8Array> | null | undefined,
): Record<string, string> {
  const registryRef = useRef<BlobUrlRegistry | null>(null);
  const [urls, setUrls] = useState<Record<string, string>>({});

  useEffect(() => {
    const registry = registryRef.current ?? new BlobUrlRegistry();
    registryRef.current = registry;
    setUrls(registry.sync(binaryEntries ?? {}));
  }, [binaryEntries]);

  useEffect(() => {
    return () => {
      registryRef.current?.revokeAll();
      registryRef.current = null;
    };
  }, []);

  return urls;
}
