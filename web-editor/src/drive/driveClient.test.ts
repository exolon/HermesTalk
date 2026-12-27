import { describe, expect, it, vi } from 'vitest';
import {
  buildMultipartRelatedBody,
  createObzFile,
  downloadFileBytes,
  downloadRevisionBytes,
  getFileMetadata,
  listFileRevisions,
  MAX_DRIVE_FILE_BYTES,
  pinRevisionKeepForever,
  updateObzFile,
  type FetchLike,
} from './driveClient';

function jsonResponse(body: unknown, status: number = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('driveClient', () => {
  it('fetches file metadata with required fields, supportsAllDrives, and Bearer header', async () => {
    const fetchMock = vi.fn<FetchLike>(async (url, init) => {
      expect(url).toContain('/drive/v3/files/file_42?');
      expect(url).toContain('supportsAllDrives=true');
      expect(url).toContain('headRevisionId');
      expect(url).toContain('md5Checksum');
      expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer tok-1');
      return jsonResponse({
        id: 'file_42',
        name: 'GreekBoard.obz',
        mimeType: 'application/zip',
        size: '1024',
        modifiedTime: '2026-12-24T12:00:00.000Z',
        headRevisionId: 'rev-1',
        md5Checksum: 'abc123',
        trashed: false,
      });
    });

    const meta = await getFileMetadata('tok-1', 'file_42', fetchMock);
    expect(meta.id).toBe('file_42');
    expect(meta.headRevisionId).toBe('rev-1');
    expect(meta.md5Checksum).toBe('abc123');
  });

  it('downloads exact bytes and enforces the 250 MB safety cap before downloading', async () => {
    const fetchOversize = vi.fn<FetchLike>();
    await expect(
      downloadFileBytes('tok-1', 'huge-file', {
        expectedSize: MAX_DRIVE_FILE_BYTES + 1,
        fetchImpl: fetchOversize,
      }),
    ).rejects.toMatchObject({ code: 'FILE_TOO_LARGE' });
    expect(fetchOversize).not.toHaveBeenCalled();

    // Also blocks oversized Content-Length header
    const fetchHeaderOversize = vi.fn<FetchLike>(async () => {
      return new Response(new Uint8Array([1, 2, 3]), {
        status: 200,
        headers: { 'Content-Length': String(MAX_DRIVE_FILE_BYTES + 10) },
      });
    });
    await expect(
      downloadFileBytes('tok-1', 'huge-header', { fetchImpl: fetchHeaderOversize }),
    ).rejects.toMatchObject({ code: 'FILE_TOO_LARGE' });

    // Valid payload returns exact Uint8Array
    const payload = new Uint8Array([0x50, 0x4b, 0x03, 0x04, 0xde, 0xad, 0xbe, 0xef]);
    const fetchOk = vi.fn<FetchLike>(async (url) => {
      expect(url).toContain('alt=media');
      expect(url).toContain('supportsAllDrives=true');
      return new Response(payload, { status: 200 });
    });
    const downloaded = await downloadFileBytes('tok-1', 'ok-file', { fetchImpl: fetchOk });
    expect(Array.from(downloaded)).toEqual(Array.from(payload));
  });

  it('builds multipart/related Blob payloads for POST create and PATCH update', async () => {
    const sampleBytes = new Uint8Array([0x50, 0x4b, 0x03, 0x04, 0x00, 0xff, 0x10]);
    const built = buildMultipartRelatedBody(
      { name: 'Test.obz', mimeType: 'application/zip' },
      sampleBytes,
      'application/zip',
      'fixed_boundary',
    );
    expect(built.contentType).toBe('multipart/related; boundary=fixed_boundary');
    expect(built.body).toBeInstanceOf(Blob);

    const rawBytes = new Uint8Array(await built.body.arrayBuffer());
    const textPrefix = new TextDecoder().decode(rawBytes.slice(0, 220));
    expect(textPrefix).toContain('--fixed_boundary');
    expect(textPrefix).toContain('{"name":"Test.obz","mimeType":"application/zip"}');
    expect(textPrefix).toContain('Content-Type: application/zip');
    // Confirm binary tail bytes survived unmodified
    const rawHex = Array.from(rawBytes).map((b) => b.toString(16).padStart(2, '0')).join('');
    expect(rawHex).toContain('504b030400ff10');

    const createFetch = vi.fn<FetchLike>(async (url, init) => {
      expect(init?.method).toBe('POST');
      expect(url).toContain('/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true');
      expect(init?.body).toBeInstanceOf(Blob);
      return jsonResponse({ id: 'new-id', name: 'Test.obz', headRevisionId: 'rev-1' });
    });
    const created = await createObzFile('tok-1', 'Test.obz', sampleBytes, createFetch);
    expect(created.id).toBe('new-id');

    const patchFetch = vi.fn<FetchLike>(async (url, init) => {
      expect(init?.method).toBe('PATCH');
      expect(url).toContain('/upload/drive/v3/files/new-id?uploadType=multipart&supportsAllDrives=true');
      expect(init?.body).toBeInstanceOf(Blob);
      return jsonResponse({ id: 'new-id', name: 'Test.obz', headRevisionId: 'rev-2' });
    });
    const updated = await updateObzFile('tok-1', 'new-id', 'Test.obz', sampleBytes, patchFetch);
    expect(updated.headRevisionId).toBe('rev-2');
  });

  it('maps Drive HTTP errors and network failures to structured DriveError codes', async () => {
    const cases: Array<{ status: number; body: unknown; expected: string }> = [
      { status: 401, body: { error: { message: 'Invalid Credentials' } }, expected: 'TOKEN_EXPIRED' },
      {
        status: 403,
        body: { error: { errors: [{ reason: 'storageQuotaExceeded' }], message: 'Quota exceeded' } },
        expected: 'QUOTA_EXCEEDED',
      },
      { status: 403, body: { error: { message: 'Forbidden' } }, expected: 'FORBIDDEN' },
      { status: 404, body: { error: { message: 'File not found' } }, expected: 'NOT_FOUND' },
      { status: 500, body: { error: { message: 'Internal error' } }, expected: 'UNKNOWN' },
    ];

    for (const c of cases) {
      const fetchErr = vi.fn<FetchLike>(async () => jsonResponse(c.body, c.status));
      await expect(getFileMetadata('tok-1', 'id-1', fetchErr)).rejects.toMatchObject({
        code: c.expected,
        status: c.status,
      });
    }

    const fetchNetwork = vi.fn<FetchLike>(async () => {
      throw new TypeError('Failed to fetch');
    });
    await expect(getFileMetadata('tok-1', 'id-1', fetchNetwork)).rejects.toMatchObject({
      code: 'NETWORK_ERROR',
    });
  });

  it('lists revisions newest-first, pins keepForever, and downloads revision bytes with size guard', async () => {
    const listFetch = vi.fn<FetchLike>(async (url, init) => {
      expect(url).toContain('/drive/v3/files/file_9/revisions?');
      expect(url).toContain('pageSize=50');
      expect(url).toContain('keepForever');
      expect(url).toContain('lastModifyingUser');
      expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer tok-rev');
      // Return oldest-first (matching Drive API default) to verify newest-first sorting
      return jsonResponse({
        revisions: [
          {
            id: 'rev-1',
            modifiedTime: '2026-12-20T09:00:00.000Z',
            size: '2048',
            keepForever: false,
            lastModifyingUser: { displayName: 'Alice' },
          },
          {
            id: 'rev-2',
            modifiedTime: '2026-12-26T15:30:00.000Z',
            size: '4096',
            keepForever: true,
            lastModifyingUser: { displayName: 'Bob' },
          },
        ],
      });
    });

    const revisions = await listFileRevisions('tok-rev', 'file_9', listFetch);
    expect(revisions.map((r) => r.id)).toEqual(['rev-2', 'rev-1']);
    expect(revisions[0]?.lastModifyingUser?.displayName).toBe('Bob');

    const patchFetch = vi.fn<FetchLike>(async (url, init) => {
      expect(init?.method).toBe('PATCH');
      expect(url).toContain('/drive/v3/files/file_9/revisions/rev-1?fields=id,keepForever');
      expect(init?.body).toBe('{"keepForever":true}');
      return jsonResponse({ id: 'rev-1', keepForever: true });
    });
    const pinned = await pinRevisionKeepForever('tok-rev', 'file_9', 'rev-1', patchFetch);
    expect(pinned.keepForever).toBe(true);

    const revPayload = new Uint8Array([0x50, 0x4b, 0x03, 0x04, 0x11, 0x22]);
    const dlFetch = vi.fn<FetchLike>(async (url) => {
      expect(url).toContain('/drive/v3/files/file_9/revisions/rev-1?alt=media');
      return new Response(revPayload, { status: 200 });
    });
    const bytes = await downloadRevisionBytes('tok-rev', 'file_9', 'rev-1', {
      expectedSize: String(revPayload.byteLength),
      fetchImpl: dlFetch,
    });
    expect(Array.from(bytes)).toEqual(Array.from(revPayload));

    await expect(
      downloadRevisionBytes('tok-rev', 'file_9', 'rev-1', {
        expectedSize: MAX_DRIVE_FILE_BYTES + 1,
        fetchImpl: vi.fn<FetchLike>(),
      }),
    ).rejects.toMatchObject({ code: 'FILE_TOO_LARGE' });
  });
});
