import { describe, expect, it } from 'vitest';
import { createNewBoardset } from '../state/boardFactory';
import { buildFolderTree } from '../state/folderTree';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from '../state/workspaceReducer';
import {
  DEFAULT_PRINT_OPTIONS,
  getCutoutGridDimensions,
  hasArasaacSymbols,
  hasUntaggedCustomImages,
  planCutoutPages,
  planFullBoardPages,
} from './printLayout';

const LABELS = {
  homeLabel: 'Home',
  coreLabel: 'Core Words',
};

describe('printLayout planner', () => {
  it('filters hidden tiles while preserving motor-planning cell coordinates on full boards', () => {
    const doc = createNewBoardset({
      title: 'Print Demo',
      locale: 'en',
      rows: 2,
      columns: 3,
      includePinnedCore: true,
      includeSampleTiles: true,
    });
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    const homeId = state.doc!.rootBoardId;
    const firstBtn = state.doc!.boardsById[homeId]!.buttons![0]!;

    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: homeId,
      buttonId: firstBtn.id,
      patch: { visibility: 'hidden_slot' },
    });

    const tree = buildFolderTree(state.doc!, 'en');

    const excluded = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, excludeHidden: true, includePinnedCore: true },
      LABELS,
    );
    expect(excluded).toHaveLength(1);
    expect(excluded[0]!.pinnedCore).not.toBeNull();
    expect(excluded[0]!.cells[0]![0]).toBeNull();
    expect(excluded[0]!.cells[0]![1]).not.toBeNull();

    const included = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, excludeHidden: false },
      LABELS,
    );
    expect(included[0]!.cells[0]![0]?.isHidden).toBe(true);
  });

  it('slices multi-page boards cleanly for active_page vs active_board scopes', () => {
    const doc = createNewBoardset({
      title: 'Paged',
      locale: 'en',
      rows: 2,
      columns: 2,
      includePinnedCore: false,
      includeSampleTiles: false,
    });
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    const homeId = state.doc!.rootBoardId;
    state = workspaceReducer(state, { type: 'ADD_PAGE', boardId: homeId });
    state = workspaceReducer(state, { type: 'ADD_PAGE', boardId: homeId });

    const tree = buildFolderTree(state.doc!, 'en');

    const singlePage = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      1,
      { ...DEFAULT_PRINT_OPTIONS, scope: 'active_page' },
      LABELS,
    );
    expect(singlePage).toHaveLength(1);
    expect(singlePage[0]!.pageIndex).toBe(1);
    expect(singlePage[0]!.pageCount).toBe(3);

    const allPages = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, scope: 'active_board' },
      LABELS,
    );
    expect(allPages).toHaveLength(3);
  });

  it('chunks cutout cards into 12-card (3x4) and 24-card (4x6) pages respecting orientation', () => {
    const doc = createNewBoardset({
      title: 'Cutouts',
      locale: 'en',
      rows: 5,
      columns: 5,
      includePinnedCore: false,
      includeSampleTiles: false,
    });
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    const homeId = state.doc!.rootBoardId;

    // Populate all 25 slots
    for (let r = 0; r < 5; r += 1) {
      for (let c = 0; c < 5; c += 1) {
        state = workspaceReducer(state, {
          type: 'ADD_TILE',
          boardId: homeId,
          row: r,
          col: c,
          label: `Tile ${r}-${c}`,
        });
      }
    }

    const tree = buildFolderTree(state.doc!, 'en');

    const twelvePortrait = planCutoutPages(
      state.doc!,
      tree,
      homeId,
      0,
      {
        ...DEFAULT_PRINT_OPTIONS,
        mode: 'cutout',
        scope: 'active_board',
        orientation: 'portrait',
        cutoutDensity: 12,
      },
      LABELS,
    );
    expect(twelvePortrait.totalCards).toBe(25);
    expect(twelvePortrait.pages).toHaveLength(3);
    expect(twelvePortrait.pages[0]!.cards).toHaveLength(12);
    expect(twelvePortrait.pages[1]!.cards).toHaveLength(12);
    expect(twelvePortrait.pages[2]!.cards).toHaveLength(1);
    expect(getCutoutGridDimensions(12, 'portrait')).toEqual({ columns: 3, rows: 4 });
    expect(getCutoutGridDimensions(12, 'landscape')).toEqual({ columns: 4, rows: 3 });

    const twentyFourLandscape = planCutoutPages(
      state.doc!,
      tree,
      homeId,
      0,
      {
        ...DEFAULT_PRINT_OPTIONS,
        mode: 'cutout',
        scope: 'active_board',
        orientation: 'landscape',
        cutoutDensity: 24,
      },
      LABELS,
    );
    expect(twentyFourLandscape.totalCards).toBe(25);
    expect(twentyFourLandscape.pages).toHaveLength(2);
    expect(twentyFourLandscape.pages[0]!.cards).toHaveLength(24);
    expect(twentyFourLandscape.pages[1]!.cards).toHaveLength(1);
    expect(getCutoutGridDimensions(24, 'portrait')).toEqual({ columns: 4, rows: 6 });
    expect(getCutoutGridDimensions(24, 'landscape')).toEqual({ columns: 6, rows: 4 });
  });

  it('detects ARASAAC symbols strictly on rendered tiles (ignoring hidden, text_only, and non-printed boards)', () => {
    const doc = createNewBoardset({
      title: 'Provenance Test',
      locale: 'el',
      rows: 2,
      columns: 3,
      includePinnedCore: true,
      includeSampleTiles: true,
    });
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    const homeId = state.doc!.rootBoardId;
    const coreId = state.doc!.boardsById[homeId]!.ext_hermes_pinned_core_board_id!;
    const homeBtn0 = state.doc!.boardsById[homeId]!.buttons![0]!;
    const homeBtn1 = state.doc!.boardsById[homeId]!.buttons![1]!;

    // Starter board with only virtual drawable/sym_* has neither ARASAAC nor untagged custom photos
    let tree = buildFolderTree(state.doc!, 'el');
    let homePages = planFullBoardPages(state.doc!, tree, homeId, 0, DEFAULT_PRINT_OPTIONS, LABELS);
    expect(hasArasaacSymbols({ boardPages: homePages })).toBe(false);
    expect(hasUntaggedCustomImages({ boardPages: homePages })).toBe(false);

    // Assign an untagged local custom photo to homeBtn0
    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: homeId,
      buttonId: homeBtn0.id,
      image: {
        path: 'images/photo_aaaa1111bbbb2222.webp',
        contentType: 'image/webp',
        bytes: new Uint8Array([1, 2, 3]),
        width: 512,
        height: 512,
      },
    });
    tree = buildFolderTree(state.doc!, 'el');
    homePages = planFullBoardPages(state.doc!, tree, homeId, 0, DEFAULT_PRINT_OPTIONS, LABELS);
    expect(hasArasaacSymbols({ boardPages: homePages })).toBe(false);
    expect(hasUntaggedCustomImages({ boardPages: homePages })).toBe(true);

    // Assign a tagged ARASAAC image to homeBtn1, then hide it -> excluded by default
    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: homeId,
      buttonId: homeBtn1.id,
      image: {
        path: 'images/photo_cccc3333dddd4444.webp',
        contentType: 'image/webp',
        bytes: new Uint8Array([4, 5, 6]),
        width: 500,
        height: 500,
        imageSource: 'arasaac',
        arasaacId: 2248,
      },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: homeId,
      buttonId: homeBtn1.id,
      patch: { visibility: 'hidden_slot' },
    });

    tree = buildFolderTree(state.doc!, 'el');
    const excludedHidden = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, excludeHidden: true },
      LABELS,
    );
    expect(hasArasaacSymbols({ boardPages: excludedHidden })).toBe(false);

    const includedHidden = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, excludeHidden: false },
      LABELS,
    );
    expect(hasArasaacSymbols({ boardPages: includedHidden })).toBe(true);

    // Switch homeBtn1 to text_only -> still ignored because no image prints
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: homeId,
      buttonId: homeBtn1.id,
      patch: { visibility: 'text_only' },
    });
    tree = buildFolderTree(state.doc!, 'el');
    const textOnlyPages = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, excludeHidden: false },
      LABELS,
    );
    expect(hasArasaacSymbols({ boardPages: textOnlyPages })).toBe(false);

    // Put an external arasaac.org URL image on a separate folder + a tagged ARASAAC image on Core Words
    state = workspaceReducer(state, {
      type: 'CREATE_FOLDER_BOARD',
      name: 'Φαγητό',
      templateBoardId: homeId,
      navigateToNew: false,
    });
    const folderId = Object.keys(state.doc!.boardsById).find(
      (id) => state.doc!.boardsById[id]?.name === 'Φαγητό',
    )!;
    state = workspaceReducer(state, {
      type: 'ADD_TILE',
      boardId: folderId,
      row: 0,
      col: 0,
      label: 'μήλο',
    });
    const folderBtn = state.doc!.boardsById[folderId]!.buttons![0]!;
    state.doc!.boardsById[folderId] = {
      ...state.doc!.boardsById[folderId]!,
      buttons: [{ ...folderBtn, image_id: 'img_ext_arasaac' }],
      images: [
        {
          id: 'img_ext_arasaac',
          url: 'https://static.arasaac.org/pictograms/2462/2462_500.png',
          content_type: 'image/png',
        },
      ],
    };

    const coreBtn = state.doc!.boardsById[coreId]!.buttons![0]!;
    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: coreId,
      buttonId: coreBtn.id,
      image: {
        path: 'images/photo_eeee5555ffff6666.webp',
        contentType: 'image/webp',
        bytes: new Uint8Array([7, 8, 9]),
        width: 500,
        height: 500,
        imageSource: 'arasaac',
        arasaacId: 6964,
      },
    });

    tree = buildFolderTree(state.doc!, 'el');
    // Active page on Home without Core Words ignores folder & Core Words ARASAAC symbols
    const homeOnly = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, scope: 'active_page', includePinnedCore: false },
      LABELS,
    );
    expect(hasArasaacSymbols({ boardPages: homeOnly })).toBe(false);

    // Enabling includePinnedCore picks up the Core Words ARASAAC symbol
    const homeWithCore = planFullBoardPages(
      state.doc!,
      tree,
      homeId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, scope: 'active_page', includePinnedCore: true },
      LABELS,
    );
    expect(hasArasaacSymbols({ boardPages: homeWithCore })).toBe(true);

    // Printing the folder detects the `arasaac.org` URL image in both board and cutout modes
    const folderCutouts = planCutoutPages(
      state.doc!,
      tree,
      folderId,
      0,
      { ...DEFAULT_PRINT_OPTIONS, mode: 'cutout', scope: 'active_board' },
      LABELS,
    );
    expect(hasArasaacSymbols({ cutoutPages: folderCutouts.pages })).toBe(true);
  });
});
