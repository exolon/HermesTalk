import { describe, expect, it } from 'vitest';
import { getUiStrings } from '../i18n';
import { FITZGERALD_STYLE_IDS } from '../theme/fitzgerald';
import {
  collectUnlinkedFolderIds,
  copyTileFromBoard,
  createAutoLinkedFolderInDoc,
  placeFolderTileOnBoardInDoc,
} from './folderAndClipOps';
import { addPageToBoard, createNewBoardset, findFirstOpenSlotPreferringPage } from './gridOps';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from './workspaceReducer';

describe('folderAndClipOps (auto-linked folders, orphans, copy/paste)', () => {
  it('auto-links new 5x3 folder into first open slot and reverts both in a single Undo step', () => {
    const doc = createNewBoardset({
      title: 'Αρχική',
      locale: 'el',
      rows: 2,
      columns: 2,
      includePinnedCore: true,
      includeSampleTiles: false,
    });

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    const homeBefore = state.doc!.boardsById[doc.rootBoardId]!;
    expect(homeBefore.buttons?.length).toBe(0);

    state = workspaceReducer(state, {
      type: 'CREATE_AUTO_LINKED_FOLDER',
      name: 'Φαγητά',
      navigateToNew: true,
    });

    const newFolderId = state.activeBoardId!;
    const newFolder = state.doc!.boardsById[newFolderId]!;
    expect(newFolder.name).toBe('Φαγητά');
    expect(newFolder.grid?.columns).toBe(5);
    expect(newFolder.grid?.rows).toBe(3);

    // Linked fitzgerald_folder tile placed at Home (0, 0)
    const homeAfter = state.doc!.boardsById[doc.rootBoardId]!;
    const placedId = homeAfter.grid?.order?.[0]?.[0];
    expect(placedId).toBeTruthy();
    const placedBtn = homeAfter.buttons?.find((b) => b.id === placedId);
    expect(placedBtn?.ext_hermes_style_id).toBe(FITZGERALD_STYLE_IDS.FOLDER);
    expect(placedBtn?.load_board?.id).toBe(newFolderId);
    expect(collectUnlinkedFolderIds(state.doc!).has(newFolderId)).toBe(false);

    // Single Undo step removes BOTH the folder board and its linked tile
    state = workspaceReducer(state, { type: 'UNDO' });
    expect(state.doc!.boardsById[newFolderId]).toBeUndefined();
    expect(state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[0]?.[0]).toBeNull();
    expect(state.doc!.boardsById[doc.rootBoardId]!.buttons?.length).toBe(0);
  });

  it('places linked folder tile on Home board when currently viewing Core Words', () => {
    const doc = createNewBoardset({
      title: 'Αρχική',
      locale: 'el',
      rows: 2,
      columns: 2,
      includePinnedCore: true,
      includeSampleTiles: false,
    });
    const coreId = doc.boardsById[doc.rootBoardId]!.ext_hermes_pinned_core_board_id!;

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc,
      activeBoardId: coreId,
    });

    state = workspaceReducer(state, {
      type: 'CREATE_AUTO_LINKED_FOLDER',
      name: 'Παιχνίδια',
      navigateToNew: true,
    });

    const coreAfter = state.doc!.boardsById[coreId]!;
    const homeAfter = state.doc!.boardsById[doc.rootBoardId]!;
    expect(coreAfter.buttons?.length).toBe(0);
    expect(homeAfter.buttons?.length).toBe(1);
    expect(homeAfter.buttons?.[0]?.load_board?.id).toBe(state.activeBoardId);
  });

  it('handles full-board fallback by creating unlinked folder, detects orphan, and places tile on demand', () => {
    const doc = createNewBoardset({
      title: 'Γεμάτος',
      locale: 'el',
      rows: 2,
      columns: 2,
      includePinnedCore: false,
      includeSampleTiles: true, // fills all 4 cells of 2x2
    });

    const res = createAutoLinkedFolderInDoc(doc, 'Ζώα', doc.rootBoardId);
    expect(res.placedTile).toBe(false);
    expect(res.doc.boardsById[res.folderId]?.name).toBe('Ζώα');
    expect(collectUnlinkedFolderIds(res.doc).has(res.folderId)).toBe(true);

    // Free a slot on Home, then place tile for the unlinked folder
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: res.doc,
    });
    state = workspaceReducer(state, {
      type: 'DELETE_TILE',
      boardId: doc.rootBoardId,
      row: 1,
      col: 1,
    });
    state = workspaceReducer(state, {
      type: 'PLACE_FOLDER_TILE_ON_BOARD',
      folderBoardId: res.folderId,
    });

    expect(collectUnlinkedFolderIds(state.doc!).has(res.folderId)).toBe(false);
    const placedId = state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[1]?.[1];
    const placedBtn = state.doc!.boardsById[doc.rootBoardId]!.buttons?.find(
      (b) => b.id === placedId,
    );
    expect(placedBtn?.load_board?.id).toBe(res.folderId);
  });

  it('supports "Add folder here" at a specific empty cell in a single Undo step', () => {
    const doc = createNewBoardset({
      title: 'Αρχική',
      locale: 'el',
      rows: 3,
      columns: 4,
      includePinnedCore: false,
      includeSampleTiles: false,
    });

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    state = workspaceReducer(state, {
      type: 'CREATE_AUTO_LINKED_FOLDER',
      name: 'Σχολείο',
      preferredCell: { boardId: doc.rootBoardId, row: 2, col: 3 },
      navigateToNew: false,
    });

    const home = state.doc!.boardsById[doc.rootBoardId]!;
    const cellId = home.grid?.order?.[2]?.[3];
    expect(cellId).toBeTruthy();
    const btn = home.buttons?.find((b) => b.id === cellId);
    expect(btn).toBeDefined();
    expect(btn!.ext_hermes_style_id).toBe(FITZGERALD_STYLE_IDS.FOLDER);
    const createdFolderId = btn!.load_board!.id!;
    expect(state.doc!.boardsById[createdFolderId]?.grid?.columns).toBe(5);
    expect(state.doc!.boardsById[createdFolderId]?.grid?.rows).toBe(3);

    state = workspaceReducer(state, { type: 'UNDO' });
    expect(state.doc!.boardsById[createdFolderId]).toBeUndefined();
    expect(state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[2]?.[3]).toBeNull();
  });

  it('copies and pastes a tile into an empty cell with a fresh btn_ ID while preserving label, vocalization, style, and image', () => {
    const doc = createNewBoardset({
      title: 'Αρχική',
      locale: 'el',
      rows: 2,
      columns: 3,
      includePinnedCore: false,
      includeSampleTiles: false,
    });
    const root = doc.boardsById[doc.rootBoardId]!;
    root.images = [
      { id: 'img-apple', path: 'images/photo_aabbccdd11223344.webp', content_type: 'image/webp' },
    ];
    root.buttons = [
      {
        id: 'btn_original1234',
        label: 'μήλο',
        vocalization: 'θέλω μήλο',
        image_id: 'img-apple',
        ext_hermes_style_id: FITZGERALD_STYLE_IDS.NOUN,
        background_color: '#FFF7ED',
        border_color: '#D97736',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
    ];
    root.grid = {
      rows: 2,
      columns: 3,
      order: [
        ['btn_original1234', null, null],
        [null, null, null],
      ],
    };

    const clipboard = copyTileFromBoard(doc, doc.rootBoardId, 'btn_original1234');
    expect(clipboard).not.toBeNull();

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    state = workspaceReducer(state, {
      type: 'PASTE_TILE_AT_CELL',
      boardId: doc.rootBoardId,
      row: 1,
      col: 2,
      clipboard: clipboard!,
    });

    const pastedId = state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[1]?.[2];
    expect(pastedId).toMatch(/^btn_[a-zA-Z0-9]{12}$/);
    expect(pastedId).not.toBe('btn_original1234');

    const pastedBtn = state.doc!.boardsById[doc.rootBoardId]!.buttons?.find(
      (b) => b.id === pastedId,
    );
    expect(pastedBtn).toBeDefined();
    expect(pastedBtn!.label).toBe('μήλο');
    expect(pastedBtn!.vocalization).toBe('θέλω μήλο');
    expect(pastedBtn!.image_id).toBe('img-apple');
    expect(pastedBtn!.ext_hermes_style_id).toBe(FITZGERALD_STYLE_IDS.NOUN);

    // Undo cleanly removes the pasted clone
    state = workspaceReducer(state, { type: 'UNDO' });
    expect(state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[1]?.[2]).toBeNull();
    expect(state.doc!.boardsById[doc.rootBoardId]!.buttons?.length).toBe(1);
  });

  it('searches current page first then falls back to Page 2 when Page 1 is full, switching activePageIndex', () => {
    const doc = createNewBoardset({
      title: 'Πολυσέλιδος',
      locale: 'el',
      rows: 2,
      columns: 2,
      includePinnedCore: false,
      includeSampleTiles: true, // Page 1 (rows 0..1) is 100% full (4/4 tiles)
    });

    // Add Page 2 (rows 2..3 all empty)
    const rootWithPage2 = addPageToBoard(doc.boardsById[doc.rootBoardId]!).board;
    doc.boardsById[doc.rootBoardId] = rootWithPage2;

    // Searching from Page 1 finds Page 2 (row 2, col 0) instead of reporting board full
    const matchFromPage1 = findFirstOpenSlotPreferringPage(rootWithPage2, 0);
    expect(matchFromPage1).toEqual({ coord: { row: 2, col: 0 }, pageIndex: 1 });

    // Auto-linked folder creation while on Page 1 lands on Page 2 (pageIndex 1)
    const autoRes = createAutoLinkedFolderInDoc(doc, 'Σπορ', doc.rootBoardId, undefined, undefined, 0);
    expect(autoRes.placedTile).toBe(true);
    expect(autoRes.linkedPageIndex).toBe(1);
    expect(autoRes.linkedCell).toEqual({ row: 2, col: 0 });

    // Create an unlinked folder manually, then place its tile while on Page 1 -> lands on Page 2 & switches activePageIndex
    const docWithOrphan = autoRes.doc;
    docWithOrphan.boardsById['orphan-1'] = {
      format: 'open-board-0.1',
      id: 'orphan-1',
      locale: 'el',
      name: 'Μουσική',
      buttons: [],
      grid: { rows: 3, columns: 5, order: Array.from({ length: 3 }, () => Array.from({ length: 5 }, () => null)) },
    };
    docWithOrphan.boardPathsById['orphan-1'] = 'boards/orphan-1.obf';

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: docWithOrphan,
    });
    expect(state.activePageIndex).toBe(0);

    state = workspaceReducer(state, {
      type: 'PLACE_FOLDER_TILE_ON_BOARD',
      folderBoardId: 'orphan-1',
    });

    // Placed at Page 2 (row 2, col 1) and activePageIndex switched to 1
    expect(state.activePageIndex).toBe(1);
    expect(state.selectedCell).toEqual({ boardId: doc.rootBoardId, row: 2, col: 1 });
    expect(collectUnlinkedFolderIds(state.doc!).has('orphan-1')).toBe(false);
  });

  it('only reports full when every page is occupied and keeps distinct messages for create vs place', () => {
    const doc = createNewBoardset({
      title: 'Γεμάτος',
      locale: 'el',
      rows: 2,
      columns: 2,
      includePinnedCore: false,
      includeSampleTiles: true,
    });
    const orphanRes = createAutoLinkedFolderInDoc(doc, 'Τέχνη', doc.rootBoardId);
    expect(orphanRes.placedTile).toBe(false);

    const placeRes = placeFolderTileOnBoardInDoc(orphanRes.doc, orphanRes.folderId, doc.rootBoardId);
    expect(placeRes.placed).toBe(false);
    expect(placeRes.reason).toBe('TARGET_FULL');

    const el = getUiStrings('el');
    const en = getUiStrings('en');
    expect(el.folderCreatedUnlinkedNotice).not.toBe(el.placeFolderTileBoardFullNotice);
    expect(en.folderCreatedUnlinkedNotice).not.toBe(en.placeFolderTileBoardFullNotice);
    expect(el.folderCreatedUnlinkedNotice).toContain('καμία σελίδα');
    expect(el.placeFolderTileBoardFullNotice).toContain('προσθέστε μια νέα σελίδα πρώτα');
    expect(el.tilePlacedOnPageNotice(2)).toBe('Το πλακίδιο προστέθηκε στη Σελίδα 2');
    expect(en.tilePlacedOnPageNotice(2)).toBe('Tile placed on Page 2');
  });
});
