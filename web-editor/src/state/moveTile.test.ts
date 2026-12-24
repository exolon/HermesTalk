import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { unzipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import { encodeObz } from '../codec/obzCodec';
import type { ObzDocument } from '../codec/types';
import {
  BUNDLED_STARTER_SYMBOL_KEYS,
  resolveStarterSymbolPreviewUrl,
} from '../media/starterSymbols';
import {
  DEFAULT_FOLDER_COLUMNS,
  DEFAULT_FOLDER_ROWS,
  findFirstOpenSlot,
  moveTileToBoardInDoc,
} from './docOps';
import { createNewBoardset } from './gridOps';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from './workspaceReducer';

function makeMoveFixture(): ObzDocument {
  const doc = createNewBoardset({
    title: 'Αρχική',
    locale: 'el',
    rows: 2,
    columns: 2,
    includePinnedCore: false,
    includeSampleTiles: false,
  });

  const root = doc.boardsById[doc.rootBoardId]!;
  root.images = [
    { id: 'img-water', path: 'drawable/sym_water', content_type: 'image/svg+xml' },
    { id: 'img-photo', path: 'images/photo_1234567890abcdef.webp', content_type: 'image/webp' },
  ];
  root.sounds = [
    { id: 'snd-1', path: 'sounds/rec_111122223333.m4a', content_type: 'audio/mp4' },
  ];
  root.buttons = [
    {
      id: 'btn_water',
      label: 'νερό',
      image_id: 'img-water',
      sound_id: 'snd-1',
      ext_hermestalk_icon_key: 'sym_water',
      ext_hermes_tile_action: 'sound_effect',
      ext_hermes_action_payload: 'cheer',
      unknown_custom_field: 'keep-me',
    },
    {
      id: 'btn_photo',
      label: 'φωτό',
      image_id: 'img-photo',
    },
  ];
  root.grid = {
    rows: 2,
    columns: 2,
    order: [
      ['btn_water', 'btn_photo'],
      [null, null],
    ],
  };

  doc.boardsById['folder-open'] = {
    format: 'open-board-0.1',
    id: 'folder-open',
    locale: 'el',
    name: 'Ποτά',
    buttons: [{ id: 'btn_existing', label: 'γάλα' }],
    grid: {
      rows: 2,
      columns: 2,
      order: [
        ['btn_existing', null],
        [null, null],
      ],
    },
    images: [],
    sounds: [],
  };
  doc.boardPathsById['folder-open'] = 'boards/folder-open.obf';

  doc.boardsById['folder-full'] = {
    format: 'open-board-0.1',
    id: 'folder-full',
    locale: 'el',
    name: 'Γεμάτος',
    buttons: [
      { id: 'f1', label: 'ένα' },
      { id: 'f2', label: 'δύο' },
    ],
    grid: {
      rows: 1,
      columns: 2,
      order: [['f1', 'f2']],
    },
    images: [],
    sounds: [],
  };
  doc.boardPathsById['folder-full'] = 'boards/folder-full.obf';

  doc.binaryEntries['images/photo_1234567890abcdef.webp'] = new Uint8Array([1, 2, 3, 4]);
  doc.binaryEntries['sounds/rec_111122223333.m4a'] = new Uint8Array([5, 6, 7, 8]);
  return doc;
}

describe('Move tile to folder, 5x3 new folders & starter symbol previews', () => {
  it('moves tile to first open slot, preserves metadata/images/sounds, and reverts cleanly on Undo', () => {
    const doc = makeMoveFixture();
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc,
    });

    state = workspaceReducer(state, {
      type: 'MOVE_TILE_TO_BOARD',
      sourceBoardId: doc.rootBoardId,
      from: { row: 0, col: 0 },
      targetBoardId: 'folder-open',
    });

    const srcAfter = state.doc!.boardsById[doc.rootBoardId]!;
    const tgtAfter = state.doc!.boardsById['folder-open']!;

    // Source slot cleared & button removed
    expect(srcAfter.grid?.order?.[0]?.[0]).toBeNull();
    expect(srcAfter.buttons?.some((b) => b.id === 'btn_water')).toBe(false);

    // Target receives tile at first open slot (0, 1) with image, sound, ext_* and unknown key intact
    expect(tgtAfter.grid?.order?.[0]?.[1]).toBe('btn_water');
    const movedBtn = tgtAfter.buttons?.find((b) => b.id === 'btn_water');
    expect(movedBtn?.ext_hermestalk_icon_key).toBe('sym_water');
    expect(movedBtn?.ext_hermes_action_payload).toBe('cheer');
    expect(movedBtn?.unknown_custom_field).toBe('keep-me');
    expect(tgtAfter.images?.some((i) => i.id === 'img-water' && i.path === 'drawable/sym_water')).toBe(
      true,
    );
    expect(tgtAfter.sounds?.some((s) => s.id === 'snd-1')).toBe(true);

    // Undo restores both source and target boards identically
    state = workspaceReducer(state, { type: 'UNDO' });
    expect(state.doc!.boardsById[doc.rootBoardId]!.grid?.order?.[0]?.[0]).toBe('btn_water');
    expect(state.doc!.boardsById['folder-open']!.grid?.order?.[0]?.[1]).toBeNull();
    expect(state.doc!.boardsById['folder-open']!.buttons?.length).toBe(1);
  });

  it('guards against moving into a full board without mutating state', () => {
    const doc = makeMoveFixture();
    expect(findFirstOpenSlot(doc.boardsById['folder-full']!)).toBeNull();

    const res = moveTileToBoardInDoc(doc, doc.rootBoardId, { row: 0, col: 0 }, 'folder-full');
    expect(res.moved).toBe(false);
    expect(res.reason).toBe('TARGET_FULL');
    expect(res.doc).toBe(doc);
  });

  it('defaults newly created folders to 5x3 (15 cells)', () => {
    const doc = makeMoveFixture();
    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, { type: 'LOAD_DOCUMENT', doc });
    state = workspaceReducer(state, {
      type: 'CREATE_FOLDER_BOARD',
      name: 'Παιχνίδια',
      navigateToNew: true,
    });

    const folder = state.doc!.boardsById[state.activeBoardId!]!;
    expect(folder.grid?.columns).toBe(DEFAULT_FOLDER_COLUMNS);
    expect(folder.grid?.rows).toBe(DEFAULT_FOLDER_ROWS);
    expect(folder.ext_hermes_page_rows).toBe(3);
  });

  it('provides static SVG previews for all 23 sym_* keys without leaking them into .obz exports', () => {
    expect(BUNDLED_STARTER_SYMBOL_KEYS.size).toBe(23);
    for (const key of BUNDLED_STARTER_SYMBOL_KEYS) {
      expect(resolveStarterSymbolPreviewUrl(key)).toBe(`./symbols/${key}.svg`);
      const svgPath = resolve(import.meta.dirname, '../../public/symbols', `${key}.svg`);
      expect(existsSync(svgPath)).toBe(true);
    }

    const doc = makeMoveFixture();
    const zipBytes = encodeObz(doc);
    const entries = unzipSync(zipBytes);
    expect(entries['drawable/sym_water']).toBeUndefined();
    expect(entries['images/sym_water.svg']).toBeUndefined();
    expect(entries['symbols/sym_water.svg']).toBeUndefined();
  });
});
