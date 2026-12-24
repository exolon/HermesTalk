import 'fake-indexeddb/auto';
import { describe, expect, it } from 'vitest';
import { createNewBoardset } from '../state/gridOps';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from '../state/workspaceReducer';
import { clearDraft, getDraftSummary, loadDraft, saveDraft } from './draftStore';

describe('draftStore (IndexedDB autosave & auto-restore)', () => {
  it('saves, auto-restores directly into active board with binary assets, and clears to welcome state', async () => {
    const dbName = `hermestalk-test-${Date.now()}-${Math.random()}`;
    const doc = createNewBoardset({
      title: 'Πρόχειρος Πίνακας',
      locale: 'el',
      rows: 3,
      columns: 4,
      includePinnedCore: true,
      includeSampleTiles: true,
    });

    const pinnedCoreId = doc.boardsById[doc.rootBoardId]!.ext_hermes_pinned_core_board_id!;
    const audioBytes = new Uint8Array([0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x4d, 0x34, 0x41]);
    const imageBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50]);
    doc.binaryEntries['sounds/rec_abc123456789.m4a'] = audioBytes;
    doc.binaryEntries['images/photo_0123456789abcdef.webp'] = imageBytes;

    const savedAt = await saveDraft(doc, pinnedCoreId, true, dbName);
    expect(savedAt).toBeGreaterThan(0);

    const summary = await getDraftSummary(dbName);
    expect(summary).not.toBeNull();
    expect(summary?.title).toBe('Πρόχειρος Πίνακας');
    expect(summary?.boardCount).toBe(2);

    // Simulate reload auto-restore directly into the saved active board
    const loaded = await loadDraft(dbName);
    expect(loaded).not.toBeNull();
    const restoredState = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: loaded!.doc,
      activeBoardId: loaded!.activeBoardId,
      dirty: loaded!.dirty,
    });
    expect(restoredState.doc).not.toBeNull();
    expect(restoredState.activeBoardId).toBe(pinnedCoreId);
    expect(restoredState.dirty).toBe(true);
    expect(Array.from(restoredState.doc!.binaryEntries['sounds/rec_abc123456789.m4a']!)).toEqual(
      Array.from(audioBytes),
    );
    expect(Array.from(restoredState.doc!.binaryEntries['images/photo_0123456789abcdef.webp']!)).toEqual(
      Array.from(imageBytes),
    );

    // Clearing draft returns null so Welcome screen renders
    await clearDraft(dbName);
    expect(await loadDraft(dbName)).toBeNull();
    expect(await getDraftSummary(dbName)).toBeNull();
  });
});
