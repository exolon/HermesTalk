import 'fake-indexeddb/auto';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { decodeObzOrObf, encodeObz, encodeSingleObf } from '../codec/obzCodec';
import { createNewBoardset } from '../state/gridOps';
import { loadDraft, saveDraft } from '../storage/draftStore';
import type { FetchLike } from './driveClient';
import type { DriveConfig } from './driveConfig';
import {
  listDriveBoardRevisions,
  openBoardFromDrive,
  reloadBoardFromDrive,
  restoreDriveBoardRevision,
  saveObzToDrive,
  type DriveSyncDeps,
} from './driveSyncService';
import type {
  DriveFileLink,
  DriveRevisionMetadata,
  GooglePickerResponse,
  GoogleWindowGlobals,
} from './driveTypes';
import { invalidateAccessToken } from './gisAuth';

const TEST_CONFIG: DriveConfig = {
  clientId: '1234567890-test.example.invalid',
  apiKey: 'test-picker-key',
  appId: '1234567890',
};

function createMockWindow(pickedDoc?: { id: string; name: string; mimeType: string } | null) {
  let tokenCount = 0;

  class FakeDocsView {
    setIncludeFolders() { return this; }
    setMimeTypes() { return this; }
    setOwnedByMe() { return this; }
  }

  class FakePickerBuilder {
    private cb: ((data: GooglePickerResponse) => void) | null = null;
    addView() { return this; }
    setOAuthToken() { return this; }
    setDeveloperKey() { return this; }
    setAppId() { return this; }
    setOrigin() { return this; }
    setLocale() { return this; }
    setCallback(cb: (data: GooglePickerResponse) => void) {
      this.cb = cb;
      return this;
    }
    build() {
      return {
        setVisible: (visible: boolean) => {
          if (!visible || !this.cb) return;
          if (pickedDoc === null) this.cb({ action: 'cancel' });
          else if (pickedDoc) this.cb({ action: 'picked', docs: [pickedDoc] });
        },
      };
    }
  }

  const win: GoogleWindowGlobals = {
    location: { origin: 'https://editor.hermes-talk.gr' },
    google: {
      accounts: {
        oauth2: {
          initTokenClient: ({ callback }) => ({
            requestAccessToken: () => {
              callback({ access_token: `tok-${++tokenCount}`, expires_in: 3600 });
            },
          }),
          hasGrantedAllScopes: () => true,
          revoke: (_t, done) => done?.(),
        },
      },
      picker: {
        Action: { PICKED: 'picked', CANCEL: 'cancel' },
        ViewId: { DOCS: 'docs' },
        DocsView: FakeDocsView as never,
        PickerBuilder: FakePickerBuilder as never,
      },
    },
  };

  return { win, getTokenCount: () => tokenCount };
}

function jsonResp(data: unknown, status: number = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('driveSyncService', () => {
  beforeEach(() => {
    invalidateAccessToken();
  });

  it('opens a real encoded .obz from Drive with linked DriveFileLink and lossless decode', async () => {
    const doc = createNewBoardset({
      title: 'Πίνακας Drive', locale: 'el', rows: 3, columns: 4, includePinnedCore: true, includeSampleTiles: true,
    });
    const obzBytes = encodeObz(doc);

    const { win } = createMockWindow({
      id: 'drive-obz-1',
      name: 'Pinakas.obz',
      mimeType: 'application/zip',
    });

    const fetchImpl = vi.fn<FetchLike>(async (url) => {
      if (url.includes('alt=media')) {
        return new Response(new Uint8Array(obzBytes), { status: 200 });
      }
      return jsonResp({
        id: 'drive-obz-1',
        name: 'Pinakas.obz',
        mimeType: 'application/zip',
        size: String(obzBytes.byteLength),
        modifiedTime: '2026-12-24T10:00:00.000Z',
        headRevisionId: 'rev-10',
        md5Checksum: 'md5-abc',
        trashed: false,
      });
    });

    const opened = await openBoardFromDrive('el', {
      config: TEST_CONFIG, win, fetchImpl, now: () => 1700000000000, skipScriptLoad: true,
    });

    expect(opened).not.toBeNull();
    expect(opened?.format).toBe('obz');
    expect(opened?.driveLink).toEqual({
      fileId: 'drive-obz-1',
      fileName: 'Pinakas.obz',
      headRevisionId: 'rev-10',
      modifiedTime: '2026-12-24T10:00:00.000Z',
      md5Checksum: 'md5-abc',
      syncedAt: 1700000000000,
    });

    const decoded = decodeObzOrObf(opened!.bytes, opened!.fileName);
    expect(decoded.boardsById[decoded.rootBoardId]?.name).toBe('Πίνακας Drive');
  });

  it('opens a single .obf from Drive unlinked (driveLink = null) so it can never be overwritten with a ZIP', async () => {
    const doc = createNewBoardset({
      title: 'Single OBF', locale: 'en', rows: 2, columns: 2, includePinnedCore: false, includeSampleTiles: false,
    });
    const obfBytes = encodeSingleObf(doc.boardsById[doc.rootBoardId]!);

    const { win } = createMockWindow({
      id: 'drive-obf-1',
      name: 'home.obf',
      mimeType: 'application/json',
    });
    const fetchImpl = vi.fn<FetchLike>(async (url) => {
      if (url.includes('alt=media')) {
        return new Response(new Uint8Array(obfBytes), { status: 200 });
      }
      return jsonResp({
        id: 'drive-obf-1',
        name: 'home.obf',
        mimeType: 'application/json',
        size: String(obfBytes.byteLength),
        modifiedTime: '2026-12-24T10:00:00.000Z',
        headRevisionId: 'rev-1',
        trashed: false,
      });
    });

    const opened = await openBoardFromDrive('en', {
      config: TEST_CONFIG, win, fetchImpl, skipScriptLoad: true,
    });

    expect(opened?.format).toBe('obf');
    expect(opened?.driveLink).toBeNull();
  });

  it('detects conflict via headRevisionId or modifiedTime BEFORE invoking getBytes() and performs zero PATCH', async () => {
    const { win } = createMockWindow();
    const localLink: DriveFileLink = {
      fileId: 'file-conflict',
      fileName: 'Board.obz',
      headRevisionId: 'rev-1',
      modifiedTime: '2026-12-24T10:00:00.000Z',
      syncedAt: 1000,
    };

    const getBytes = vi.fn(() => new Uint8Array([1, 2, 3]));
    const fetchConflictRev = vi.fn<FetchLike>(async (_url, init) => {
      expect(init?.method).toBe('GET');
      return jsonResp({
        id: 'file-conflict',
        name: 'Board.obz',
        headRevisionId: 'rev-2',
        modifiedTime: '2026-12-24T11:00:00.000Z',
        trashed: false,
      });
    });

    const resRev = await saveObzToDrive({
      getBytes,
      fileName: 'Board.obz',
      currentLink: localLink,
      mode: 'save',
      deps: { config: TEST_CONFIG, win, fetchImpl: fetchConflictRev, skipScriptLoad: true },
    });

    expect(resRev.status).toBe('conflict');
    expect(getBytes).not.toHaveBeenCalled();
    expect(fetchConflictRev).toHaveBeenCalledTimes(1);

    // Fallback check using modifiedTime when headRevisionId is absent
    const linkNoRev: DriveFileLink = { ...localLink, headRevisionId: null };
    const fetchConflictTime = vi.fn<FetchLike>(async () =>
      jsonResp({
        id: 'file-conflict',
        name: 'Board.obz',
        modifiedTime: '2026-12-24T12:30:00.000Z',
        trashed: false,
      }),
    );

    const resTime = await saveObzToDrive({
      getBytes,
      fileName: 'Board.obz',
      currentLink: linkNoRev,
      mode: 'save',
      deps: { config: TEST_CONFIG, win, fetchImpl: fetchConflictTime, skipScriptLoad: true },
    });

    expect(resTime.status).toBe('conflict');
    expect(getBytes).not.toHaveBeenCalled();
  });

  it('supports overwrite, save-copy, reload, and trashed/404 handling cleanly', async () => {
    const { win } = createMockWindow();
    const localLink: DriveFileLink = {
      fileId: 'file-1',
      fileName: 'Board.obz',
      headRevisionId: 'rev-1',
      modifiedTime: '2026-12-24T10:00:00.000Z',
      syncedAt: 1000,
    };

    // Overwrite performs direct PATCH
    const patchFetch = vi.fn<FetchLike>(async (_url, init) => {
      expect(init?.method).toBe('PATCH');
      return jsonResp({ id: 'file-1', name: 'Board.obz', headRevisionId: 'rev-3' });
    });
    const overwritten = await saveObzToDrive({
      getBytes: () => new Uint8Array([9, 8, 7]),
      fileName: 'Board.obz',
      currentLink: localLink,
      mode: 'overwrite',
      deps: { config: TEST_CONFIG, win, fetchImpl: patchFetch, skipScriptLoad: true },
    });
    expect(overwritten.status).toBe('saved');
    if (overwritten.status === 'saved') {
      expect(overwritten.link.headRevisionId).toBe('rev-3');
    }

    // Save-copy performs POST new file without touching file-1
    const postFetch = vi.fn<FetchLike>(async (_url, init) => {
      expect(init?.method).toBe('POST');
      return jsonResp({ id: 'file-copy-2', name: 'Board.obz', headRevisionId: 'rev-1' });
    });
    const copied = await saveObzToDrive({
      getBytes: () => new Uint8Array([4, 5, 6]),
      fileName: 'Board',
      currentLink: localLink,
      mode: 'save-copy',
      deps: { config: TEST_CONFIG, win, fetchImpl: postFetch, skipScriptLoad: true },
    });
    expect(copied.status).toBe('saved');
    if (copied.status === 'saved') {
      expect(copied.link.fileId).toBe('file-copy-2');
      expect(copied.link.fileName).toBe('Board.obz');
    }

    // Trashed file and 404 both return { status: 'not-found' }
    const trashedFetch = vi.fn<FetchLike>(async () =>
      jsonResp({ id: 'file-1', name: 'Board.obz', trashed: true }),
    );
    const trashedRes = await saveObzToDrive({
      getBytes: () => new Uint8Array([1]),
      fileName: 'Board.obz',
      currentLink: localLink,
      mode: 'save',
      deps: { config: TEST_CONFIG, win, fetchImpl: trashedFetch, skipScriptLoad: true },
    });
    expect(trashedRes).toEqual({ status: 'not-found' });

    const missingFetch = vi.fn<FetchLike>(async () =>
      jsonResp({ error: { message: 'Not found' } }, 404),
    );
    const missingRes = await saveObzToDrive({
      getBytes: () => new Uint8Array([1]),
      fileName: 'Board.obz',
      currentLink: localLink,
      mode: 'save',
      deps: { config: TEST_CONFIG, win, fetchImpl: missingFetch, skipScriptLoad: true },
    });
    expect(missingRes).toEqual({ status: 'not-found' });

    // Reload downloads remote bytes + fresh DriveFileLink
    const reloadPayload = new Uint8Array([0x50, 0x4b, 0x05, 0x06]);
    const reloadFetch = vi.fn<FetchLike>(async (url) => {
      if (url.includes('alt=media')) return new Response(reloadPayload, { status: 200 });
      return jsonResp({
        id: 'file-1',
        name: 'Board.obz',
        size: String(reloadPayload.byteLength),
        headRevisionId: 'rev-9',
        modifiedTime: '2026-12-24T14:00:00.000Z',
        trashed: false,
      });
    });
    const reloaded = await reloadBoardFromDrive(localLink, {
      config: TEST_CONFIG,
      win,
      fetchImpl: reloadFetch,
      skipScriptLoad: true,
    });
    expect(Array.from(reloaded.bytes)).toEqual(Array.from(reloadPayload));
    expect(reloaded.driveLink.headRevisionId).toBe('rev-9');
  });

  it('recovers from 401 mid-save via single GIS re-auth retry while keeping IndexedDB draft intact', async () => {
    const dbName = `hermestalk-drive-401-${Date.now()}-${Math.random()}`;
    const doc = createNewBoardset({
      title: 'Draft Safe Board', locale: 'en', rows: 2, columns: 3, includePinnedCore: false, includeSampleTiles: true,
    });
    const link: DriveFileLink = {
      fileId: 'file-auth-retry',
      fileName: 'DraftSafe.obz',
      headRevisionId: 'rev-1',
      modifiedTime: '2026-12-24T10:00:00.000Z',
      syncedAt: 1000,
    };
    await saveDraft(doc, doc.rootBoardId, true, dbName, link);

    const { win, getTokenCount } = createMockWindow();
    let patchAttempts = 0;
    const fetchImpl = vi.fn<FetchLike>(async (_url, init) => {
      if (init?.method === 'GET') {
        return jsonResp({
          id: 'file-auth-retry',
          name: 'DraftSafe.obz',
          headRevisionId: 'rev-1',
          modifiedTime: '2026-12-24T10:00:00.000Z',
          trashed: false,
        });
      }
      patchAttempts++;
      if (patchAttempts === 1) {
        return jsonResp({ error: { message: 'Token expired' } }, 401);
      }
      return jsonResp({
        id: 'file-auth-retry',
        name: 'DraftSafe.obz',
        headRevisionId: 'rev-2',
        modifiedTime: '2026-12-24T15:00:00.000Z',
      });
    });

    const deps: DriveSyncDeps = { config: TEST_CONFIG, win, fetchImpl, skipScriptLoad: true };

    const result = await saveObzToDrive({
      getBytes: () => encodeObz(doc),
      fileName: 'DraftSafe.obz',
      currentLink: link,
      mode: 'save',
      deps,
    });

    expect(result.status).toBe('saved');
    expect(patchAttempts).toBe(2);
    expect(getTokenCount()).toBe(2);

    // Confirm IndexedDB draft remained intact throughout the 401 re-auth retry
    const draftAfter = await loadDraft(dbName);
    expect(draftAfter).not.toBeNull();
    expect(draftAfter?.doc.boardsById[draftAfter.doc.rootBoardId]?.name).toBe('Draft Safe Board');
    expect(draftAfter?.driveLink?.fileId).toBe('file-auth-retry');
  });

  it('restores head vs already-pinned vs unpinned older revisions (including stale local head) and handles 403', async () => {
    const { win } = createMockWindow();
    const link: DriveFileLink = {
      fileId: 'file-rev-test',
      fileName: 'Therapy.obz',
      headRevisionId: 'rev-head',
      modifiedTime: '2026-12-26T12:00:00.000Z',
      syncedAt: 2000,
    };
    const payload = new Uint8Array([0x50, 0x4b, 0x03, 0x04, 0xaa, 0xbb]);

    const metaResponse = (remoteHeadId: string) =>
      jsonResp({
        id: 'file-rev-test',
        name: 'Therapy.obz',
        headRevisionId: remoteHeadId,
        modifiedTime: '2026-12-26T12:00:00.000Z',
        trashed: false,
      });

    // 1. Head revision downloads via files/{fileId}?alt=media and skips PATCH keepForever
    const headCalls: string[] = [];
    const headFetch = vi.fn<FetchLike>(async (url, init) => {
      headCalls.push(`${init?.method ?? 'GET'} ${url}`);
      if (!url.includes('alt=media')) return metaResponse('rev-head');
      return new Response(payload, { status: 200 });
    });
    const headRev: DriveRevisionMetadata = {
      id: 'rev-head',
      modifiedTime: '2026-12-26T12:00:00.000Z',
      keepForever: false,
    };
    const headResult = await restoreDriveBoardRevision(link, headRev, {
      config: TEST_CONFIG,
      win,
      fetchImpl: headFetch,
      skipScriptLoad: true,
    });
    expect(Array.from(headResult.bytes)).toEqual(Array.from(payload));
    expect(headCalls).toHaveLength(2);
    expect(headCalls[1]).toContain('/files/file-rev-test?alt=media');
    expect(headCalls.some((c) => c.startsWith('PATCH'))).toBe(false);

    // 1b. Newer remote head (revisions[0].id !== stale link.headRevisionId) downloads directly without PATCH keepForever,
    //     while restoring stale link.headRevisionId treats it as an older revision and downloads from revisions/{id}?alt=media.
    const newerHeadCalls: string[] = [];
    const newerHeadFetch = vi.fn<FetchLike>(async (url, init) => {
      newerHeadCalls.push(`${init?.method ?? 'GET'} ${url}`);
      if (!url.includes('alt=media')) return metaResponse('rev-newer-remote');
      return new Response(payload, { status: 200 });
    });
    const newerHeadRev: DriveRevisionMetadata = {
      id: 'rev-newer-remote',
      modifiedTime: '2026-12-27T09:00:00.000Z',
      keepForever: false,
    };
    await restoreDriveBoardRevision(link, newerHeadRev, {
      config: TEST_CONFIG,
      win,
      fetchImpl: newerHeadFetch,
      skipScriptLoad: true,
    });
    expect(newerHeadCalls).toHaveLength(2);
    expect(newerHeadCalls[1]).toContain('/files/file-rev-test?alt=media');
    expect(newerHeadCalls.some((c) => c.startsWith('PATCH'))).toBe(false);

    const staleOldCalls: string[] = [];
    const staleOldFetch = vi.fn<FetchLike>(async (url, init) => {
      const method = init?.method ?? 'GET';
      staleOldCalls.push(`${method} ${url}`);
      if (method === 'PATCH') return jsonResp({ id: 'rev-head', keepForever: true });
      if (!url.includes('alt=media')) return metaResponse('rev-newer-remote');
      return new Response(payload, { status: 200 });
    });
    await restoreDriveBoardRevision(link, headRev, {
      config: TEST_CONFIG,
      win,
      fetchImpl: staleOldFetch,
      skipScriptLoad: true,
    });
    expect(staleOldCalls).toHaveLength(3);
    expect(staleOldCalls[1]).toMatch(/^PATCH .*\/revisions\/rev-head\?fields=id,keepForever$/);
    expect(staleOldCalls[2]).toMatch(/^GET .*\/revisions\/rev-head\?alt=media$/);

    // 2. Already-pinned older revision skips PATCH keepForever and downloads via revisions/{id}?alt=media
    const pinnedCalls: string[] = [];
    const pinnedFetch = vi.fn<FetchLike>(async (url, init) => {
      pinnedCalls.push(`${init?.method ?? 'GET'} ${url}`);
      if (!url.includes('alt=media')) return metaResponse('rev-head');
      return new Response(payload, { status: 200 });
    });
    const pinnedOlder: DriveRevisionMetadata = {
      id: 'rev-old-pinned',
      modifiedTime: '2026-12-21T08:00:00.000Z',
      keepForever: true,
    };
    const pinnedResult = await restoreDriveBoardRevision(link, pinnedOlder, {
      config: TEST_CONFIG,
      win,
      fetchImpl: pinnedFetch,
      skipScriptLoad: true,
    });
    expect(pinnedResult.pinnedKeepForever).toBe(true);
    expect(pinnedCalls).toHaveLength(2);
    expect(pinnedCalls[1]).toContain('/files/file-rev-test/revisions/rev-old-pinned?alt=media');
    expect(pinnedCalls.some((c) => c.startsWith('PATCH'))).toBe(false);

    // 3. Unpinned older revision calls PATCH keepForever:true ONCE before GET revisions/{id}?alt=media
    const unpinnedCalls: string[] = [];
    const unpinnedFetch = vi.fn<FetchLike>(async (url, init) => {
      const method = init?.method ?? 'GET';
      unpinnedCalls.push(`${method} ${url}`);
      if (method === 'PATCH') {
        expect(init?.body).toBe('{"keepForever":true}');
        return jsonResp({ id: 'rev-old-unpinned', keepForever: true });
      }
      if (!url.includes('alt=media')) return metaResponse('rev-head');
      return new Response(payload, { status: 200 });
    });
    const unpinnedOlder: DriveRevisionMetadata = {
      id: 'rev-old-unpinned',
      modifiedTime: '2026-12-20T08:00:00.000Z',
      keepForever: false,
    };
    const unpinnedResult = await restoreDriveBoardRevision(link, unpinnedOlder, {
      config: TEST_CONFIG,
      win,
      fetchImpl: unpinnedFetch,
      skipScriptLoad: true,
    });
    expect(unpinnedResult.pinnedKeepForever).toBe(true);
    expect(unpinnedCalls).toHaveLength(3);
    expect(unpinnedCalls[1]).toMatch(/^PATCH .*\/files\/file-rev-test\/revisions\/rev-old-unpinned\?fields=id,keepForever$/);
    expect(unpinnedCalls[2]).toMatch(/^GET .*\/files\/file-rev-test\/revisions\/rev-old-unpinned\?alt=media$/);

    // 4. Read-only shared file 403 maps cleanly to FORBIDDEN on both list and restore
    const forbiddenFetch = vi.fn<FetchLike>(async () =>
      jsonResp({ error: { message: 'Insufficient permissions' } }, 403),
    );
    await expect(
      listDriveBoardRevisions(link, {
        config: TEST_CONFIG,
        win,
        fetchImpl: forbiddenFetch,
        skipScriptLoad: true,
      }),
    ).rejects.toMatchObject({ code: 'FORBIDDEN', status: 403 });

    const forbiddenRestoreFetch = vi.fn<FetchLike>(async (url, init) => {
      if ((init?.method ?? 'GET') === 'GET' && !url.includes('revisions')) {
        return metaResponse('rev-head');
      }
      return jsonResp({ error: { message: 'Insufficient permissions' } }, 403);
    });
    await expect(
      restoreDriveBoardRevision(link, unpinnedOlder, {
        config: TEST_CONFIG,
        win,
        fetchImpl: forbiddenRestoreFetch,
        skipScriptLoad: true,
      }),
    ).rejects.toMatchObject({ code: 'FORBIDDEN', status: 403 });
  });
});
