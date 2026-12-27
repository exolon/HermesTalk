import 'fake-indexeddb/auto';
import { openDB } from 'idb';
import { createElement } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { DriveConflictModal } from '../components/DriveConflictModal';
import { VersionHistoryModal } from '../components/VersionHistoryModal';
import { getUiStrings } from '../i18n';
import { createNewBoardset } from '../state/gridOps';
import {
  INITIAL_WORKSPACE_STATE,
  touchBoardsetRevisionForExport,
  workspaceReducer,
} from '../state/workspaceReducer';
import { hashBytes } from './contentHash';
import { loadDraft } from './draftStore';
import {
  clearSnapshotHistory,
  getSnapshotStorageStats,
  isQuotaExceededError,
  listSnapshots,
  loadSnapshotById,
  saveSnapshot,
} from './snapshotStore';

function uniqueDbName(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

function makeSampleDoc(title: string) {
  return createNewBoardset({
    title,
    locale: 'el',
    rows: 2,
    columns: 2,
    includePinnedCore: false,
    includeSampleTiles: true,
  });
}

describe('contentHash (WebCrypto & pure-TS SHA-256 parity)', () => {
  it('produces identical SHA-256 digests between WebCrypto and pure-TS fallback', async () => {
    const payload = new Uint8Array([0x00, 0x01, 0x02, 0x68, 0x65, 0x72, 0x6d, 0x65, 0x73, 0xff]);
    const webCryptoHash = await hashBytes(payload);
    const pureHash = await hashBytes(payload, { forceFallback: true });
    expect(pureHash).toBe(webCryptoHash);
    expect(pureHash).toMatch(/^[0-9a-f]{64}$/);
  });
});

describe('IndexedDB v1 -> v2 upgrade', () => {
  it('preserves existing v1 active draft while creating snapshots and snapshotBlobs stores', async () => {
    const dbName = uniqueDbName('hermestalk-v1-upgrade');
    const doc = makeSampleDoc('Πίνακας v1');
    const sampleImg = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
    doc.binaryEntries['images/v1.png'] = sampleImg;

    // Seed a real schema version 1 database with only the legacy `drafts` object store
    const v1Db = await openDB(dbName, 1, {
      upgrade(db) {
        db.createObjectStore('drafts', { keyPath: 'id' });
      },
    });
    await v1Db.put('drafts', {
      id: 'active',
      doc,
      activeBoardId: doc.rootBoardId,
      savedAt: 1700000000000,
      dirty: true,
    });
    v1Db.close();

    // Opening via v2 draftStore preserves the existing draft intact
    const loadedDraft = await loadDraft(dbName);
    expect(loadedDraft).not.toBeNull();
    expect(loadedDraft?.doc.boardsById[loadedDraft.doc.rootBoardId]?.name).toBe('Πίνακας v1');
    expect(Array.from(loadedDraft!.doc.binaryEntries['images/v1.png']!)).toEqual(
      Array.from(sampleImg),
    );

    // And the new snapshot ring stores work on the upgraded database
    const snapRes = await saveSnapshot(
      { doc, activeBoardId: doc.rootBoardId, reason: 'on-open', pinned: true },
      { dbName },
    );
    expect(snapRes.saved).toBe(true);
    const list = await listSnapshots(dbName);
    expect(list).toHaveLength(1);
    expect(list[0]?.pinned).toBe(true);
  });
});

describe('snapshotStore (content-addressed deduplication, GC, caps & restore)', () => {
  it('deduplicates identical binary blobs across snapshots and garbage-collects orphan blobs', async () => {
    const dbName = uniqueDbName('hermestalk-dedup-gc');
    let clock = 1000;
    const now = () => {
      clock += 1000;
      return clock;
    };

    const sharedBytes = new Uint8Array(256).fill(0x2a);
    const ephemeralBytes = new Uint8Array(128).fill(0x7f);

    // 1. Pinned on-open with sharedBytes
    const doc1 = makeSampleDoc('Dedup Board');
    doc1.binaryEntries['images/shared.webp'] = sharedBytes;
    await saveSnapshot(
      { doc: doc1, activeBoardId: doc1.rootBoardId, reason: 'on-open', pinned: true },
      { dbName, now },
    );

    // 2. First unpinned checkpoint adds ephemeralBytes alongside sharedBytes
    const doc2 = makeSampleDoc('Dedup Board');
    doc2.binaryEntries['images/shared.webp'] = new Uint8Array(sharedBytes); // identical content
    doc2.binaryEntries['images/ephemeral.webp'] = ephemeralBytes;
    await saveSnapshot(
      { doc: doc2, activeBoardId: doc2.rootBoardId, reason: 'pre-delete' },
      { dbName, now },
    );

    const statsAfter2 = await getSnapshotStorageStats(dbName);
    expect(statsAfter2.snapshotCount).toBe(2);
    // sharedBytes stored once + ephemeralBytes stored once
    expect(statsAfter2.blobCount).toBe(2);
    expect(statsAfter2.totalBlobBytes).toBe(256 + 128);

    // 3. Push 5 more unpinned checkpoints without ephemeralBytes so doc2 ages out of the 5-item ring
    for (let i = 0; i < 5; i += 1) {
      const nextDoc = makeSampleDoc(`Dedup Board v${i + 3}`);
      nextDoc.binaryEntries['images/shared.webp'] = new Uint8Array(sharedBytes);
      await saveSnapshot(
        { doc: nextDoc, activeBoardId: nextDoc.rootBoardId, reason: 'pre-resize' },
        { dbName, now },
      );
    }

    const list = await listSnapshots(dbName);
    expect(list).toHaveLength(6); // 1 pinned + 5 unpinned
    expect(list.filter((s) => s.pinned)).toHaveLength(1);
    expect(list.filter((s) => !s.pinned)).toHaveLength(5);

    // Orphan ephemeralBytes must be garbage-collected; sharedBytes remains deduplicated to 1 blob
    const statsFinal = await getSnapshotStorageStats(dbName);
    expect(statsFinal.blobCount).toBe(1);
    expect(statsFinal.totalBlobBytes).toBe(256);
  });

  it('enforces pinned on-open replacement, 5-checkpoint rolling cap, periodic dedup, and 50 MB budget eviction', async () => {
    const dbName = uniqueDbName('hermestalk-caps-budget');
    let clock = 5000;
    const now = () => {
      clock += 1000;
      return clock;
    };

    // Pinned on-open (300 B)
    const openDoc = makeSampleDoc('Budget Board');
    openDoc.binaryEntries['images/open.webp'] = new Uint8Array(300).fill(1);
    await saveSnapshot(
      { doc: openDoc, activeBoardId: openDoc.rootBoardId, reason: 'on-open', pinned: true },
      { dbName, now, maxTotalBlobBytes: 1000 },
    );

    // Periodic checkpoint with identical content is skipped
    const periodicSkip = await saveSnapshot(
      { doc: openDoc, activeBoardId: openDoc.rootBoardId, reason: 'periodic' },
      { dbName, now, maxTotalBlobBytes: 1000 },
    );
    expect(periodicSkip.saved).toBe(false);
    expect(periodicSkip.skipped).toBe(true);

    // Add 3 unpinned checkpoints with distinct 300 B blobs (budget 1000 B -> keeps pinned 300 B + newest 2 unpinned = 900 B)
    for (let i = 1; i <= 3; i += 1) {
      const d = makeSampleDoc(`Step ${i}`);
      d.binaryEntries[`images/step_${i}.webp`] = new Uint8Array(300).fill(i + 10);
      await saveSnapshot(
        { doc: d, activeBoardId: d.rootBoardId, reason: 'pre-delete' },
        { dbName, now, maxTotalBlobBytes: 1000 },
      );
    }

    const list = await listSnapshots(dbName);
    expect(list).toHaveLength(3); // 1 pinned + 2 newest unpinned (Step 1 evicted for budget)
    expect(list.some((s) => s.title === 'Step 1')).toBe(false);
    expect(list.some((s) => s.title === 'Step 2')).toBe(true);
    expect(list.some((s) => s.title === 'Step 3')).toBe(true);
    expect(list.some((s) => s.pinned && s.title === 'Budget Board')).toBe(true);

    const stats = await getSnapshotStorageStats(dbName);
    expect(stats.totalBlobBytes).toBe(900);

    // A new pinned on-open replaces the previous pinned snapshot
    const nextOpenDoc = makeSampleDoc('New Opened Board');
    nextOpenDoc.binaryEntries['images/new_open.webp'] = new Uint8Array(200).fill(99);
    await saveSnapshot(
      { doc: nextOpenDoc, activeBoardId: nextOpenDoc.rootBoardId, reason: 'on-open', pinned: true },
      { dbName, now, maxTotalBlobBytes: 1000 },
    );

    const afterReopen = await listSnapshots(dbName);
    const pinnedEntries = afterReopen.filter((s) => s.pinned);
    expect(pinnedEntries).toHaveLength(1);
    expect(pinnedEntries[0]?.title).toBe('New Opened Board');

    // Clear history removes both snapshots and blobs
    await clearSnapshotHistory(dbName);
    const clearedStats = await getSnapshotStorageStats(dbName);
    expect(clearedStats).toEqual({ snapshotCount: 0, blobCount: 0, totalBlobBytes: 0 });
  });

  it('restores a snapshot with previously removed tile images intact', async () => {
    const dbName = uniqueDbName('hermestalk-restore-image');
    const baseDoc = makeSampleDoc('Photo Board');
    const rootBoard = baseDoc.boardsById[baseDoc.rootBoardId]!;
    const firstBtnId = rootBoard.buttons![0]!.id;
    const photoBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x10, 0x20, 0x30, 0x40, 0x57, 0x45]);

    // Assign image to tile via workspaceReducer
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: baseDoc,
    });
    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: rootBoard.id,
      buttonId: firstBtnId,
      image: {
        path: 'images/custom_tile.webp',
        bytes: photoBytes,
        contentType: 'image/webp',
        width: 256,
        height: 256,
      },
    });

    // Capture checkpoint while the image is attached
    const saved = await saveSnapshot(
      { doc: state.doc!, activeBoardId: state.activeBoardId, reason: 'pre-delete' },
      { dbName },
    );
    expect(saved.saved).toBe(true);

    // Remove the image from the active document (prunes binaryEntries)
    state = workspaceReducer(state, {
      type: 'REMOVE_TILE_IMAGE',
      boardId: rootBoard.id,
      buttonId: firstBtnId,
    });
    expect(state.doc!.binaryEntries['images/custom_tile.webp']).toBeUndefined();
    expect(
      state.doc!.boardsById[rootBoard.id]!.buttons!.find((b) => b.id === firstBtnId)?.image_id,
    ).toBeNull();

    // Restore snapshot -> image bytes and tile image_id are completely restored
    const restored = await loadSnapshotById(saved.summary!.id, dbName);
    expect(restored).not.toBeNull();
    expect(Array.from(restored!.doc.binaryEntries['images/custom_tile.webp']!)).toEqual(
      Array.from(photoBytes),
    );
    const restoredBtn = restored!.doc.boardsById[rootBoard.id]!.buttons!.find(
      (b) => b.id === firstBtnId,
    );
    expect(restoredBtn?.image_id).toBeTruthy();
  });

  it('recognizes QuotaExceededError variants non-fatally', () => {
    const domErr = new Error('Storage full');
    domErr.name = 'QuotaExceededError';
    expect(isQuotaExceededError(domErr)).toBe(true);
    expect(isQuotaExceededError({ name: 'NS_ERROR_DOM_QUOTA_REACHED' })).toBe(true);
    expect(isQuotaExceededError({ code: 22 })).toBe(true);
    expect(isQuotaExceededError(new Error('Random failure'))).toBe(false);
  });
});

describe('workspaceReducer SYNC_EXPORTED_REVISION', () => {
  it('syncs bumped revision and clears dirty without wiping Undo/Redo history', () => {
    const baseDoc = makeSampleDoc('Undo Safe');
    baseDoc.manifest.ext_hermes_boardset = {
      schema_version: '1.0',
      revision: 4,
      updated_at: '2026-12-20T00:00:00.000Z',
    };

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: baseDoc,
    });

    const boardId = baseDoc.rootBoardId;
    const btnId = baseDoc.boardsById[boardId]!.buttons![0]!.id;

    // Make 2 edits
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId,
      buttonId: btnId,
      patch: { label: 'First Edit' },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId,
      buttonId: btnId,
      patch: { label: 'Second Edit' },
    });

    expect(state.dirty).toBe(true);
    expect(state.past).toHaveLength(2);

    // Export / Drive save bumps revision and dispatches SYNC_EXPORTED_REVISION
    const docAtStart = state.doc!;
    const exported = touchBoardsetRevisionForExport(docAtStart);
    state = workspaceReducer(state, {
      type: 'SYNC_EXPORTED_REVISION',
      exportedDoc: exported,
      sourceDoc: docAtStart,
    });

    expect(state.dirty).toBe(false);
    expect(state.doc!.manifest.ext_hermes_boardset?.revision).toBe(5);
    expect(state.past).toHaveLength(2);
    expect(state.future).toHaveLength(0);

    // Undo still reverts back to First Edit cleanly
    const undone = workspaceReducer(state, { type: 'UNDO' });
    expect(undone.past).toHaveLength(1);
    expect(undone.future).toHaveLength(1);
    expect(
      undone.doc!.boardsById[boardId]!.buttons!.find((b) => b.id === btnId)?.label,
    ).toBe('First Edit');

    // If the user edited again while an async Drive save was in flight, dirty stays true
    const concurrent = workspaceReducer(
      workspaceReducer(state, {
        type: 'UPDATE_TILE',
        boardId,
        buttonId: btnId,
        patch: { label: 'Third Edit' },
      }),
      {
        type: 'SYNC_EXPORTED_REVISION',
        exportedDoc: exported,
        sourceDoc: docAtStart,
      },
    );
    expect(concurrent.dirty).toBe(true);
    expect(
      concurrent.doc!.boardsById[boardId]!.buttons!.find((b) => b.id === btnId)?.label,
    ).toBe('Third Edit');
  });
});

describe('VersionHistoryModal & DriveConflictModal SSR smoke checks', () => {
  it('renders Local tab with natural Greek copy, unified pinned reason badge, and Restore action', () => {
    const html = renderToStaticMarkup(
      createElement(VersionHistoryModal, {
        open: true,
        snapshots: [
          {
            id: 'snap-1',
            createdAt: 1700000000000,
            reason: 'on-open',
            pinned: true,
            boardCount: 3,
            tileCount: 24,
            sourceFileName: 'home.obz',
            title: 'Αρχική',
            contentHash: 'abc',
          },
        ],
        loading: false,
        busy: false,
        locale: 'el',
        strings: getUiStrings('el'),
        onClose: () => {},
        onRestoreSnapshot: () => {},
        onClearHistory: () => {},
      }),
    );

    expect(html).toContain('role="tablist"');
    expect(html).toContain('role="tab"');
    expect(html).toContain('role="tabpanel"');
    expect(html).toContain('Τοπικό ιστορικό');
    expect(html).toContain('Αρχικό αντίγραφο');
    expect(html).not.toContain('Καρφιτσωμένο');
    expect(html).toContain('Επαναφορά');
    expect(html).toContain('Διαγραφή τοπικού ιστορικού');
    // Drive tab is hidden when not linked to Drive
    expect(html).not.toContain('Google Drive');
  });

  it('renders Google Drive tab with Current/Pinned badges, author, size, and DriveConflictModal reassurance note', () => {
    const historyHtml = renderToStaticMarkup(
      createElement(VersionHistoryModal, {
        open: true,
        snapshots: [],
        loading: false,
        busy: false,
        locale: 'el',
        strings: getUiStrings('el'),
        onClose: () => {},
        onRestoreSnapshot: () => {},
        onClearHistory: () => {},
        driveEnabled: true,
        hasDriveLink: true,
        headRevisionId: 'rev-2',
        initialTab: 'drive',
        driveRevisions: [
          {
            id: 'rev-2',
            modifiedTime: '2026-12-26T12:00:00.000Z',
            size: '153600',
            keepForever: false,
            lastModifyingUser: { displayName: 'Μαρία' },
          },
          {
            id: 'rev-1',
            modifiedTime: '2026-12-20T09:00:00.000Z',
            size: '102400',
            keepForever: true,
            lastModifyingUser: { displayName: 'Μαρία' },
          },
        ],
        onLoadDriveRevisions: () => {},
        onRestoreDriveRevision: () => {},
      }),
    );

    expect(historyHtml).toContain('Google Drive');
    expect(historyHtml).toContain('Τρέχουσα');
    expect(historyHtml).toContain('Διατηρείται');
    expect(historyHtml).toContain('Μαρία');
    expect(historyHtml).toContain('150 KB');
    expect(historyHtml).toContain('Διατήρηση για πάντα');

    const conflictHtml = renderToStaticMarkup(
      createElement(DriveConflictModal, {
        conflict: {
          localLink: {
            fileId: 'f1',
            fileName: 'Board.obz',
            headRevisionId: 'rev-1',
            modifiedTime: '2026-12-25T10:00:00.000Z',
            syncedAt: 1000,
          },
          remoteFileName: 'Board.obz',
          remoteHeadRevisionId: 'rev-2',
          remoteModifiedTime: '2026-12-26T10:00:00.000Z',
        },
        busy: false,
        locale: 'en',
        strings: getUiStrings('en'),
        onClose: () => {},
        onReload: () => {},
        onSaveCopy: () => {},
        onOverwrite: () => {},
      }),
    );

    expect(conflictHtml).toContain('Reloading saves a local backup first.');
    expect(conflictHtml).toContain("Google Drive&#x27;s version history");
  });
});
