import { describe, expect, it } from 'vitest';
import { createNewBoardset } from './boardFactory';
import { normalizeSearchText, searchTilesAcrossBoardset } from './boardSearch';
import { buildFolderTree } from './folderTree';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from './workspaceReducer';

const LABELS = {
  homeLabel: 'Αρχική',
  coreLabel: 'Βασικές λέξεις',
};

describe('boardSearch', () => {
  it('normalizes Greek accents, uppercase, dialytika, and final sigma', () => {
    expect(normalizeSearchText('Νερό')).toBe('νερο');
    expect(normalizeSearchText('σπίτι')).toBe('σπιτι');
    expect(normalizeSearchText('ΣΠΙΤΙ')).toBe('σπιτι');
    expect(normalizeSearchText('Μαμάς')).toBe('μαμασ');
    expect(normalizeSearchText('μαμασ')).toBe('μαμασ');
    expect(normalizeSearchText('  Café  ')).toBe('cafe');
    expect(normalizeSearchText('γαϊδούρι')).toBe('γαιδουρι');
  });

  it('finds tiles across Home, Core Words, nested folders, and page 2 with hidden/text_only flags', () => {
    const doc = createNewBoardset({
      title: 'Test',
      locale: 'el',
      rows: 2,
      columns: 3,
      includePinnedCore: true,
      includeSampleTiles: true,
    });

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc,
    });

    const homeId = state.doc!.rootBoardId;
    // Add a second page to Home and place a tile there
    state = workspaceReducer(state, { type: 'ADD_PAGE', boardId: homeId });
    state = workspaceReducer(state, {
      type: 'ADD_TILE',
      boardId: homeId,
      row: 2,
      col: 1,
      label: 'σπίτι',
    });
    const page2Btn = state.doc!.boardsById[homeId]!.buttons!.find((b) => b.label === 'σπίτι')!;
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: homeId,
      buttonId: page2Btn.id,
      patch: { visibility: 'hidden_slot' },
    });

    // Create a nested folder with a vocalization-only match and text_only flag
    state = workspaceReducer(state, {
      type: 'CREATE_FOLDER_BOARD',
      name: 'Φαγητό',
      templateBoardId: homeId,
      navigateToNew: false,
    });
    const folderId = Object.keys(state.doc!.boardsById).find(
      (id) => state.doc!.boardsById[id]?.name === 'Φαγητό',
    )!;
    // Link Home tile to folder so it appears under Home › Φαγητό
    state = workspaceReducer(state, {
      type: 'ADD_TILE',
      boardId: homeId,
      row: 3,
      col: 0,
      label: 'Φαγητό',
    });
    const linkBtn = state.doc!.boardsById[homeId]!.buttons!.find((b) => b.label === 'Φαγητό')!;
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: homeId,
      buttonId: linkBtn.id,
      patch: { loadBoard: { id: folderId } },
    });

    state = workspaceReducer(state, {
      type: 'ADD_TILE',
      boardId: folderId,
      row: 0,
      col: 0,
      label: 'μπανάνα',
    });
    const bananaBtn = state.doc!.boardsById[folderId]!.buttons!.find(
      (b) => b.label === 'μπανάνα',
    )!;
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: folderId,
      buttonId: bananaBtn.id,
      patch: {
        vocalization: 'θέλω μια ώριμη μπανάνας',
        visibility: 'text_only',
      },
    });

    const tree = buildFolderTree(state.doc!, 'el');

    // Empty query returns zero hits
    expect(searchTilesAcrossBoardset(state.doc!, tree, '   ', LABELS)).toEqual([]);

    // Accent-insensitive search finds page 2 hidden tile
    const homeHits = searchTilesAcrossBoardset(state.doc!, tree, 'σπιτι', LABELS);
    expect(homeHits).toHaveLength(1);
    expect(homeHits[0]!).toMatchObject({
      boardId: homeId,
      boardPath: 'Αρχική',
      row: 2,
      col: 1,
      pageIndex: 1,
      pageNumber: 2,
      isHidden: true,
      isTextOnly: false,
      matchField: 'label',
    });

    // Vocalization + final sigma search finds text_only tile inside linked folder
    const vocalHits = searchTilesAcrossBoardset(state.doc!, tree, 'ωριμη μπανανασ', LABELS);
    expect(vocalHits).toHaveLength(1);
    expect(vocalHits[0]!).toMatchObject({
      boardId: folderId,
      boardPath: 'Αρχική › Φαγητό',
      pageNumber: 1,
      isHidden: false,
      isTextOnly: true,
      matchField: 'vocalization',
    });

    // Accent-insensitive search finds Core Words or Home sample tile `νερό`
    const waterHits = searchTilesAcrossBoardset(state.doc!, tree, 'νερο', LABELS);
    expect(waterHits.length).toBeGreaterThanOrEqual(1);
    expect(waterHits[0]!.button.label).toBe('νερό');
  });
});
