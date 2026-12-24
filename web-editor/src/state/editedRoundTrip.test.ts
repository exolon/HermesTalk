import { strToU8, unzipSync, zipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import { decodeObzOrObf, encodeObz, inspectObzDocument } from '../codec/obzCodec';
import { FITZGERALD_STYLE_IDS } from '../theme/fitzgerald';
import {
  INITIAL_WORKSPACE_STATE,
  touchBoardsetRevisionForExport,
  workspaceReducer,
  type WorkspaceState,
} from './workspaceReducer';

function buildRichAndroidFixtureObz(): {
  zipBytes: Uint8Array;
  soundBytes: Uint8Array;
  extraBytes: Uint8Array;
} {
  const soundBytes = new Uint8Array([0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70, 0x4d, 0x34, 0x41]);
  const extraBytes = strToU8('future-metadata-payload\n');

  const manifest = {
    format: 'open-board-manifest-0.1',
    root: 'boards/home.obf',
    paths: {
      boards: {
        'home-el': 'boards/home.obf',
        'core-el': 'boards/core.obf',
      },
      images: { 'img-water': 'drawable/sym_water' },
      sounds: { 'snd-mom': 'sounds/rec_abc123456789.m4a' },
      unknown_paths_key: 'keep-me-paths',
    },
    ext_hermes_boardset: {
      schema_version: '0.1',
      revision: 7,
      updated_at: '2026-01-01T00:00:00Z',
      device_id: 'pixel-tablet-01',
      default_locale: 'el',
      unknown_meta_key: 42,
    },
    unknown_manifest_key: 'keep-me-manifest',
  };

  const styles = {
    schema_version: '0.1',
    styles: {
      fitzgerald_verb: { label: 'verb', light_border: '#95C8A3', custom_style_extra: true },
    },
    unknown_styles_key: 'keep-me-styles',
  };

  const homeBoard = {
    format: 'open-board-0.1',
    id: 'home-el',
    locale: 'el',
    name: 'Αρχική',
    unknown_board_key: { nested: 'preserve' },
    ext_hermes_board_type: 'grid',
    ext_hermes_pinned_core_board_id: 'core-el',
    ext_hermes_paging_mode: 'vertical_snap',
    ext_hermes_page_rows: 2,
    ext_hermes_auto_return: 'never',
    ext_hermes_context_tags: ['home'],
    ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 12, unknown_geom: 9 },
    ext_hermes_vsd_hotspots: null,
    grid: {
      rows: 2,
      columns: 3,
      order: [
        ['t1', 't2', 't3'],
        ['t4', 't5', 't6'],
      ],
      unknown_grid_key: 'keep-grid',
    },
    images: [
      { id: 'img-water', path: 'drawable/sym_water', content_type: 'image/svg+xml', unknown_img: 1 },
    ],
    sounds: [
      { id: 'snd-mom', path: 'sounds/rec_abc123456789.m4a', content_type: 'audio/mp4', unknown_snd: 2 },
    ],
    buttons: [
      {
        id: 't1',
        label: 'νερό',
        image_id: 'img-water',
        ext_hermestalk_icon_key: 'sym_water',
        ext_hermestalk_symbol_pack: null,
        ext_hermestalk_symbol_id: null,
        ext_hermes_style_id: 'fitzgerald_noun',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
        ext_hermes_text_position: 'below',
        ext_hermes_grammar: { lemma: 'νερό', pos: 'noun', unknown_gram: 'x' },
        ext_hermes_behavior: { kind: 'word', speak_on_tap: true, unknown_beh: 'y' },
        unknown_btn_key: 'keep-btn-1',
      },
      {
        id: 't2',
        label: 'μαμά',
        sound_id: 'snd-mom',
        ext_hermes_style_id: 'fitzgerald_pronoun',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
        unknown_btn_key: 'keep-btn-2',
      },
      {
        id: 't3',
        label: 'γέλιο',
        ext_hermes_tile_action: 'sound_effect',
        ext_hermes_action_payload: 'laugh',
        ext_hermes_timer_seconds: 5,
        ext_hermestalk_launch_package: null,
        ext_hermestalk_stay_in_folder: false,
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
      {
        id: 't4',
        label: 'μπάλα',
        ext_hermestalk_symbol_pack: 'arasaac',
        ext_hermestalk_symbol_id: '1234',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
      {
        id: 't5',
        label: 'παίζω',
        ext_hermes_style_id: 'fitzgerald_verb',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
      {
        id: 't6',
        label: 'YouTube',
        ext_hermes_tile_action: 'open_app',
        ext_hermestalk_launch_package: 'com.google.android.youtube',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
    ],
  };

  const coreBoard = {
    format: 'open-board-0.1',
    id: 'core-el',
    locale: 'el',
    name: 'Βασικές λέξεις',
    grid: { rows: 1, columns: 2, order: [['c1', 'c2']] },
    buttons: [
      { id: 'c1', label: 'θέλω', ext_hermes_style_id: 'fitzgerald_verb' },
      { id: 'c2', label: 'όχι', ext_hermes_style_id: 'fitzgerald_social' },
    ],
  };

  const zipBytes = zipSync({
    'manifest.json': strToU8(JSON.stringify(manifest)),
    'styles.json': strToU8(JSON.stringify(styles)),
    'boards/home.obf': strToU8(JSON.stringify(homeBoard)),
    'boards/core.obf': strToU8(JSON.stringify(coreBoard)),
    'sounds/rec_abc123456789.m4a': soundBytes,
    'extras/custom.txt': extraBytes,
  });

  return { zipBytes, soundBytes, extraBytes };
}

describe('End-to-end edited .obz round-trip', () => {
  it('edits 5 tiles, hides one, swaps cells, assigns photo, adds folder + page, and preserves every extension and binary', () => {
    const { zipBytes, soundBytes, extraBytes } = buildRichAndroidFixtureObz();
    const loadedDoc = decodeObzOrObf(zipBytes, 'tablet-backup.obz');

    let state: WorkspaceState = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: loadedDoc,
    });

    // Edit 5 tiles (t2..t6 — keeping t1 virtual drawable/sym_water untouched!)
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: 'home-el',
      buttonId: 't2',
      patch: { label: 'μαμάκα', vocalization: 'μαμά' },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: 'home-el',
      buttonId: 't3',
      patch: { label: 'χαρά', styleId: FITZGERALD_STYLE_IDS.SOCIAL },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: 'home-el',
      buttonId: 't4',
      patch: { visibility: 'hidden_slot' },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: 'home-el',
      buttonId: 't5',
      patch: { label: 'τρέχω', styleId: FITZGERALD_STYLE_IDS.VERB },
    });
    state = workspaceReducer(state, {
      type: 'UPDATE_TILE',
      boardId: 'home-el',
      buttonId: 't6',
      patch: { label: 'Βίντεο' },
    });

    // Swap (0,1) and (1,1)
    state = workspaceReducer(state, {
      type: 'REORDER_TILE',
      sourceBoardId: 'home-el',
      targetBoardId: 'home-el',
      from: { row: 0, col: 1 },
      to: { row: 1, col: 1 },
    });

    // Cross-region drag (Core -> Fringe) must be rejected
    const beforeCross = state.doc;
    state = workspaceReducer(state, {
      type: 'REORDER_TILE',
      sourceBoardId: 'core-el',
      targetBoardId: 'home-el',
      from: { row: 0, col: 0 },
      to: { row: 0, col: 0 },
    });
    expect(state.doc).toBe(beforeCross);

    // Assign new cropped photo to t4 (must clear its replaced symbol pack keys)
    const newPhotoBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x10, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50]);
    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: 'home-el',
      buttonId: 't4',
      image: {
        path: 'images/photo_0123456789abcdef.webp',
        bytes: newPhotoBytes,
        contentType: 'image/webp',
        width: 512,
        height: 512,
      },
    });

    // Create new folder linked from t5 & add page 2 to home
    state = workspaceReducer(state, {
      type: 'CREATE_FOLDER_BOARD',
      name: 'Παιχνίδια',
      templateBoardId: 'home-el',
      linkFrom: { boardId: 'home-el', buttonId: 't5' },
    });
    state = workspaceReducer(state, { type: 'ADD_PAGE', boardId: 'home-el' });

    // Verify Undo & Redo preserve state cleanly
    const afterPageCount = state.doc!.boardsById['home-el']!.grid!.rows;
    expect(afterPageCount).toBe(4);
    state = workspaceReducer(state, { type: 'UNDO' });
    expect(state.doc!.boardsById['home-el']!.grid!.rows).toBe(2);
    state = workspaceReducer(state, { type: 'REDO' });
    expect(state.doc!.boardsById['home-el']!.grid!.rows).toBe(4);

    // Export and re-decode
    const exportedDoc = touchBoardsetRevisionForExport(state.doc!);
    const outZip = encodeObz(exportedDoc);
    const rawZipEntries = unzipSync(outZip);
    // Virtual drawable/sym_water must NEVER be zipped as a file
    expect(rawZipEntries['drawable/sym_water']).toBeUndefined();
    expect(rawZipEntries['images/photo_0123456789abcdef.webp']).toBeDefined();

    const redecoded = decodeObzOrObf(outZip, 'edited.obz');
    const summary = inspectObzDocument(redecoded);

    // Revision bumped & unknown manifest/styles/board/grid/button/image/sound keys intact
    expect(redecoded.manifest.ext_hermes_boardset?.revision).toBe(8);
    expect(redecoded.manifest.unknown_manifest_key).toBe('keep-me-manifest');
    expect(redecoded.manifest.paths?.unknown_paths_key).toBe('keep-me-paths');
    expect(redecoded.manifest.ext_hermes_boardset?.unknown_meta_key).toBe(42);
    expect(redecoded.styles?.unknown_styles_key).toBe('keep-me-styles');

    const home = redecoded.boardsById['home-el']!;
    expect(home.unknown_board_key).toEqual({ nested: 'preserve' });
    expect(home.grid?.unknown_grid_key).toBe('keep-grid');
    expect(home.grid?.order?.[0]?.[1]).toBe('t5');
    expect(home.grid?.order?.[1]?.[1]).toBe('t2');
    expect(home.images?.find((i) => i.id === 'img-water')?.path).toBe('drawable/sym_water');
    expect(home.images?.find((i) => i.id === 'img-water')?.unknown_img).toBe(1);
    expect(home.sounds?.find((s) => s.id === 'snd-mom')?.unknown_snd).toBe(2);

    const t1 = home.buttons!.find((b) => b.id === 't1')!;
    expect(t1.ext_hermestalk_icon_key).toBe('sym_water');
    expect(t1.unknown_btn_key).toBe('keep-btn-1');
    expect(t1.ext_hermes_grammar?.unknown_gram).toBe('x');
    expect(t1.ext_hermes_behavior?.unknown_beh).toBe('y');

    const t2 = home.buttons!.find((b) => b.id === 't2')!;
    expect(t2.label).toBe('μαμάκα');
    expect(t2.vocalization).toBe('μαμά');
    expect(t2.sound_id).toBe('snd-mom');
    expect(t2.unknown_btn_key).toBe('keep-btn-2');

    // Preserved Android-only actions untouched after label/color edits
    const t3 = home.buttons!.find((b) => b.id === 't3')!;
    expect(t3.ext_hermes_tile_action).toBe('sound_effect');
    expect(t3.ext_hermes_action_payload).toBe('laugh');
    expect(t3.ext_hermes_timer_seconds).toBe(5);

    const t4 = home.buttons!.find((b) => b.id === 't4')!;
    expect(t4.ext_hermes_visibility).toBe('hidden_slot');
    expect(t4.ext_hermestalk_hidden).toBe(true);
    expect(t4.ext_hermestalk_symbol_pack).toBeNull();
    expect(t4.ext_hermestalk_symbol_id).toBeNull();

    const t5 = home.buttons!.find((b) => b.id === 't5')!;
    expect(t5.load_board?.id).toBeTruthy();
    expect(redecoded.boardsById[t5.load_board!.id!]?.name).toBe('Παιχνίδια');

    const t6 = home.buttons!.find((b) => b.id === 't6')!;
    expect(t6.ext_hermes_tile_action).toBe('open_app');
    expect(t6.ext_hermestalk_launch_package).toBe('com.google.android.youtube');

    // Byte-for-byte passthrough of custom audio & unrecognized ZIP entry
    expect(Array.from(redecoded.binaryEntries['sounds/rec_abc123456789.m4a']!)).toEqual(
      Array.from(soundBytes),
    );
    expect(Array.from(redecoded.binaryEntries['extras/custom.txt']!)).toEqual(
      Array.from(extraBytes),
    );
    expect(Array.from(redecoded.binaryEntries['images/photo_0123456789abcdef.webp']!)).toEqual(
      Array.from(newPhotoBytes),
    );

    // All 23 ext_* keys detected
    expect(summary.extensionKeysDetected.length).toBe(23);
    expect(summary.virtualDrawableCount).toBe(1);
    expect(summary.boardCount).toBe(3);
  });
});
