import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import {
  decodeObzOrObf,
  encodeObz,
  encodeSingleObf,
  inspectObzDocument,
} from './obzCodec';
import type { BoardManifest, ObfBoard, StyleCatalog } from './types';

function buildFullFixtureArchive(): {
  zipBytes: Uint8Array;
  audioBytes: Uint8Array;
  webpBytes: Uint8Array;
  extraNotesBytes: Uint8Array;
} {
  const audioBytes = new Uint8Array([0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70, 0x4d, 0x34, 0x41, 0x20, 0xde, 0xad, 0xbe, 0xef]);
  const webpBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x10, 0x20, 0x30, 0x40, 0x57, 0x45, 0x42, 0x50]);
  const extraNotesBytes = strToU8('{"custom_tool":"keep-me","greek":"Γεια σου"}\n');

  const manifest: BoardManifest = {
    format: 'open-board-manifest-0.1',
    root: 'boards/home.obf',
    paths: {
      boards: {
        'starter-core-el-v1': 'boards/core.obf',
        'el-home': 'boards/home.obf',
        'el-food': 'boards/φαγητό.obf',
      },
      images: {
        img_water: 'drawable/sym_water',
        img_apple: 'images/μήλο.webp',
      },
      sounds: {
        snd_rec_abc123456789: 'sounds/rec_abc123456789.m4a',
      },
      ext_unknown_paths_key: 'keep-paths-key',
    },
    ext_hermes_boardset: {
      schema_version: '0.1',
      revision: 12,
      updated_at: '2026-12-23T14:00:00Z',
      device_id: 'pixel-tablet-qa',
      default_locale: 'el',
      ext_meta_unknown: 42,
    },
    ext_manifest_unknown: { nested: ['a', 'b'] },
  };

  const styles: StyleCatalog = {
    schema_version: '0.1',
    styles: {
      fitzgerald_noun: {
        label: 'Noun',
        fitzgerald_role: 'noun',
        light_border: '#E4AF8A',
        light_accent: '#D97736',
        ext_style_unknown: true,
      },
    },
    ext_styles_root_unknown: 'preserve-styles',
  };

  const coreBoard: ObfBoard = {
    format: 'open-board-0.1',
    id: 'starter-core-el-v1',
    locale: 'el',
    name: 'Βασικές Λέξεις',
    ext_hermes_board_type: 'grid',
    ext_hermes_pinned_core_board_id: null,
    ext_hermes_paging_mode: 'vertical_snap',
    ext_hermes_page_rows: 1,
    ext_hermes_auto_return: 'never',
    ext_hermes_context_tags: ['core'],
    ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 10 },
    grid: { rows: 1, columns: 1, order: [['core-el-01-want']] },
    buttons: [
      {
        id: 'core-el-01-want',
        label: 'θέλω',
        ext_hermes_style_id: 'fitzgerald_verb',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
    ],
    images: [],
    sounds: [],
  };

  const homeBoard: ObfBoard = {
    format: 'open-board-0.1',
    id: 'el-home',
    locale: 'el',
    name: 'Αρχική — Δοκιμή',
    ext_hermes_board_type: 'grid',
    ext_hermes_pinned_core_board_id: 'starter-core-el-v1',
    ext_hermes_paging_mode: 'vertical_snap',
    ext_hermes_page_rows: 2,
    ext_hermes_auto_return: 'never',
    ext_hermes_context_tags: ['home', 'qa'],
    ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 12, ext_geom_unknown: 99 },
    ext_hermes_vsd_hotspots: [{ button_id: 'btn_water', polygon: [[0.1, 0.2], [0.5, 0.5]] }],
    ext_board_root_unknown: 'preserve-at-board-root',
    grid: {
      rows: 2,
      columns: 2,
      order: [
        ['btn_water', 'btn_food_folder'],
        ['btn_hidden_timer', null],
      ],
      ext_grid_unknown: { keepGrid: 'yes' },
    },
    buttons: [
      {
        id: 'btn_water',
        label: 'νερό',
        vocalization: 'θέλω κρύο νερό',
        image_id: 'img_water',
        sound_id: 'snd_rec_abc123456789',
        background_color: '#FFF7ED',
        border_color: '#D97736',
        ext_hermes_style_id: 'fitzgerald_noun',
        ext_hermes_visibility: 'visible',
        ext_hermes_text_position: 'below',
        ext_hermes_grammar: {
          lemma: 'νερό',
          pos: 'noun',
          gender: 'neuter',
          number: 'singular',
          case: 'accusative',
          person: null,
          lock_form: false,
          ext_grammar_unknown: 'keep-grammar',
        },
        ext_hermes_behavior: {
          kind: 'word',
          speak_on_tap: true,
          delay_ms: 0,
          modifier_op: null,
          sequence_items: [],
          countdown_sec: null,
          ext_behavior_unknown: 7,
        },
        ext_hermes_tile_action: 'speak_text',
        ext_hermes_action_payload: null,
        ext_hermes_timer_seconds: null,
        ext_hermestalk_hidden: false,
        ext_hermestalk_symbol_pack: 'picom-ai-cute-v1',
        ext_hermestalk_symbol_id: 'picom_cute_101',
        ext_hermestalk_icon_key: 'sym_water',
        ext_hermestalk_launch_package: null,
        ext_hermestalk_stay_in_folder: true,
        ext_button_unknown: ['keep', 'button'],
      },
      {
        id: 'btn_food_folder',
        label: 'Φαγητό',
        load_board: {
          id: 'el-food',
          path: 'boards/φαγητό.obf',
          name: 'Φαγητό',
          ext_load_board_unknown: 'keep-lb',
        },
        ext_hermes_style_id: 'fitzgerald_folder',
        ext_hermes_visibility: 'visible',
        ext_hermes_behavior: { kind: 'folder', speak_on_tap: false },
        ext_hermestalk_hidden: false,
      },
      {
        id: 'btn_hidden_timer',
        label: 'Κρυφό Χρονόμετρο',
        ext_hermes_visibility: 'hidden_slot',
        ext_hermestalk_hidden: true,
        ext_hermes_tile_action: 'open_app',
        ext_hermes_action_payload: 'com.example.timer',
        ext_hermestalk_launch_package: 'com.example.timer',
        ext_hermes_timer_seconds: 60,
      },
    ],
    images: [
      {
        id: 'img_water',
        path: 'drawable/sym_water',
        content_type: 'image/xml+vector',
        ext_image_unknown: 'keep-image',
      },
    ],
    sounds: [
      {
        id: 'snd_rec_abc123456789',
        path: 'sounds/rec_abc123456789.m4a',
        content_type: 'audio/mp4',
        duration: 1.8,
        ext_sound_unknown: 'keep-sound',
      },
    ],
  };

  const foodBoard: ObfBoard = {
    format: 'open-board-0.1',
    id: 'el-food',
    locale: 'el',
    name: 'Φαγητό',
    ext_hermes_pinned_core_board_id: 'starter-core-el-v1',
    ext_hermes_page_rows: 1,
    grid: { rows: 1, columns: 1, order: [['btn_apple']] },
    buttons: [
      {
        id: 'btn_apple',
        label: 'μήλο',
        image_id: 'img_apple',
        ext_hermes_style_id: 'fitzgerald_noun',
        ext_hermes_visibility: 'visible',
        ext_hermestalk_hidden: false,
      },
    ],
    images: [
      {
        id: 'img_apple',
        path: 'images/μήλο.webp',
        content_type: 'image/webp',
      },
    ],
    sounds: [],
  };

  const zipBytes = zipSync({
    'manifest.json': strToU8(JSON.stringify(manifest, null, 2)),
    'styles.json': strToU8(JSON.stringify(styles, null, 2)),
    'boards/core.obf': strToU8(JSON.stringify(coreBoard, null, 2)),
    'boards/home.obf': strToU8(JSON.stringify(homeBoard, null, 2)),
    'boards/φαγητό.obf': strToU8(JSON.stringify(foodBoard, null, 2)),
    'images/μήλο.webp': [webpBytes, { level: 0 }],
    'sounds/rec_abc123456789.m4a': [audioBytes, { level: 0 }],
    'extra/custom_notes.json': extraNotesBytes,
  });

  return { zipBytes, audioBytes, webpBytes, extraNotesBytes };
}

describe('obzCodec lossless round-trip', () => {
  it('preserves all 23 ext_* fields, unknown JSON keys at all 5 levels, binary sounds/images, extra entries, virtual drawables, and Greek UTF-8 filenames', () => {
    const { zipBytes, audioBytes, webpBytes, extraNotesBytes } = buildFullFixtureArchive();

    const doc = decodeObzOrObf(zipBytes, 'pixel_tablet_export.obz');
    const summary = inspectObzDocument(doc);

    expect(summary.sourceKind).toBe('obz');
    expect(summary.rootBoardId).toBe('el-home');
    expect(summary.rootBoardName).toBe('Αρχική — Δοκιμή');
    expect(summary.boardCount).toBe(3);
    expect(summary.tileCount).toBe(5);
    expect(summary.hiddenTileCount).toBe(1);
    expect(summary.folderCount).toBe(1);
    expect(summary.imageEntryCount).toBe(1);
    expect(summary.soundEntryCount).toBe(1);
    expect(summary.extraEntryCount).toBe(1);
    expect(summary.virtualDrawableCount).toBe(1);

    // Verify all 23 audited HermesTalk extension keys were detected
    const audited23 = [
      'ext_hermes_boardset',
      'ext_hermes_board_type',
      'ext_hermes_pinned_core_board_id',
      'ext_hermes_paging_mode',
      'ext_hermes_page_rows',
      'ext_hermes_auto_return',
      'ext_hermes_context_tags',
      'ext_hermes_layout_geometry',
      'ext_hermes_vsd_hotspots',
      'ext_hermes_style_id',
      'ext_hermes_visibility',
      'ext_hermes_text_position',
      'ext_hermes_grammar',
      'ext_hermes_behavior',
      'ext_hermes_tile_action',
      'ext_hermes_action_payload',
      'ext_hermes_timer_seconds',
      'ext_hermestalk_hidden',
      'ext_hermestalk_symbol_pack',
      'ext_hermestalk_symbol_id',
      'ext_hermestalk_icon_key',
      'ext_hermestalk_launch_package',
      'ext_hermestalk_stay_in_folder',
    ];
    for (const key of audited23) {
      expect(summary.extensionKeysDetected).toContain(key);
    }

    // Re-encode and decode a second time to verify lossless round-trip
    const exportedZip = encodeObz(doc);
    const rawOutEntries = unzipSync(exportedZip);

    // Greek UTF-8 filenames preserved verbatim
    expect(rawOutEntries['boards/φαγητό.obf']).toBeDefined();
    expect(rawOutEntries['images/μήλο.webp']).toBeDefined();

    // Virtual drawable/sym_water is NOT fabricated as a zipped file under images/ or drawable/
    expect(Object.keys(rawOutEntries).some((k) => k.includes('sym_water'))).toBe(false);

    // Binary passthrough byte-for-byte identical
    expect(rawOutEntries['sounds/rec_abc123456789.m4a']).toEqual(audioBytes);
    expect(rawOutEntries['images/μήλο.webp']).toEqual(webpBytes);
    expect(rawOutEntries['extra/custom_notes.json']).toEqual(extraNotesBytes);

    // Decode exported archive and check every unknown key at all 5 levels + manifest + styles
    const roundTripped = decodeObzOrObf(exportedZip, 'roundtrip.obz');
    expect(roundTripped.manifest['ext_manifest_unknown']).toEqual({ nested: ['a', 'b'] });
    expect(roundTripped.manifest.paths?.['ext_unknown_paths_key']).toBe('keep-paths-key');
    expect(roundTripped.manifest.ext_hermes_boardset?.['ext_meta_unknown']).toBe(42);
    expect(roundTripped.styles?.['ext_styles_root_unknown']).toBe('preserve-styles');
    expect(roundTripped.styles?.styles?.['fitzgerald_noun']?.['ext_style_unknown']).toBe(true);

    const outHome = roundTripped.boardsById['el-home']!;
    // Level 1: board root unknown key + Greek label
    expect(outHome.name).toBe('Αρχική — Δοκιμή');
    expect(outHome['ext_board_root_unknown']).toBe('preserve-at-board-root');
    expect(outHome.ext_hermes_layout_geometry?.['ext_geom_unknown']).toBe(99);
    // Level 2: grid unknown key + null motor-planning slot preserved
    expect(outHome.grid?.['ext_grid_unknown']).toEqual({ keepGrid: 'yes' });
    expect(outHome.grid?.order).toEqual([
      ['btn_water', 'btn_food_folder'],
      ['btn_hidden_timer', null],
    ]);
    // Level 3: button unknown key + all HermesTalk button extensions
    const homeButtons = outHome.buttons ?? [];
    const waterBtn = homeButtons.find((b) => b.id === 'btn_water');
    expect(waterBtn).toBeDefined();
    if (!waterBtn) throw new Error('Expected btn_water');
    expect(waterBtn.label).toBe('νερό');
    expect(waterBtn.vocalization).toBe('θέλω κρύο νερό');
    expect(waterBtn['ext_button_unknown']).toEqual(['keep', 'button']);
    expect(waterBtn.ext_hermes_grammar?.['ext_grammar_unknown']).toBe('keep-grammar');
    expect(waterBtn.ext_hermes_behavior?.['ext_behavior_unknown']).toBe(7);
    expect(waterBtn.ext_hermestalk_symbol_pack).toBe('picom-ai-cute-v1');
    expect(waterBtn.ext_hermestalk_symbol_id).toBe('picom_cute_101');
    expect(waterBtn.ext_hermestalk_icon_key).toBe('sym_water');
    expect(waterBtn.ext_hermestalk_stay_in_folder).toBe(true);

    const folderBtn = homeButtons.find((b) => b.id === 'btn_food_folder');
    expect(folderBtn).toBeDefined();
    if (!folderBtn) throw new Error('Expected btn_food_folder');
    expect(folderBtn.load_board?.path).toBe('boards/φαγητό.obf');
    expect(folderBtn.load_board?.['ext_load_board_unknown']).toBe('keep-lb');

    const timerBtn = homeButtons.find((b) => b.id === 'btn_hidden_timer');
    expect(timerBtn).toBeDefined();
    if (!timerBtn) throw new Error('Expected btn_hidden_timer');
    expect(timerBtn.ext_hermes_tile_action).toBe('open_app');
    expect(timerBtn.ext_hermes_action_payload).toBe('com.example.timer');
    expect(timerBtn.ext_hermestalk_launch_package).toBe('com.example.timer');
    expect(timerBtn.ext_hermes_timer_seconds).toBe(60);
    expect(timerBtn.ext_hermestalk_hidden).toBe(true);

    // Level 4: image unknown key + virtual drawable path preserved
    expect(outHome.images?.[0]?.path).toBe('drawable/sym_water');
    expect(outHome.images?.[0]?.['ext_image_unknown']).toBe('keep-image');

    // Level 5: sound unknown key + path preserved
    expect(outHome.sounds?.[0]?.path).toBe('sounds/rec_abc123456789.m4a');
    expect(outHome.sounds?.[0]?.['ext_sound_unknown']).toBe('keep-sound');

    // Greek UTF-8 content inside nested board preserved
    expect(roundTripped.boardsById['el-food']?.buttons?.[0]?.label).toBe('μήλο');
  });

  it('round-trips a standalone single .obf JSON file preserving unknown keys and Greek UTF-8', () => {
    const singleObf: ObfBoard = {
      format: 'open-board-0.1',
      id: 'single-el-board',
      locale: 'el',
      name: 'Σχολείο',
      ext_single_root: { alpha: 1 },
      grid: { rows: 1, columns: 2, order: [['btn_1', null]], ext_single_grid: true },
      buttons: [
        {
          id: 'btn_1',
          label: 'σχολείο',
          vocalization: 'πάω στο σχολείο',
          ext_single_btn: 'ok',
        },
      ],
      images: [{ id: 'i1', path: 'drawable/sym_book', ext_single_img: 2 }],
      sounds: [{ id: 's1', path: 'sounds/hello.wav', ext_single_snd: 3 }],
    };

    const raw = strToU8(JSON.stringify(singleObf, null, 2));
    const doc = decodeObzOrObf(raw, 'σχολείο.obf');
    expect(doc.sourceKind).toBe('obf');
    expect(doc.rootBoardId).toBe('single-el-board');

    const reExportedBytes = encodeSingleObf(doc.boardsById[doc.rootBoardId]!);
    const parsedBack = JSON.parse(strFromU8(reExportedBytes)) as ObfBoard;
    expect(parsedBack).toEqual(singleObf);
  });

  it('passes through wav, mp3, ogg, and aac audio clips byte-for-byte and rejects empty or corrupt inputs', () => {
    const wavBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x01, 0x02]);
    const mp3Bytes = new Uint8Array([0x49, 0x44, 0x33, 0x03, 0x00, 0x04]);
    const oggBytes = new Uint8Array([0x4f, 0x67, 0x67, 0x53, 0x00, 0x05]);
    const aacBytes = new Uint8Array([0xff, 0xf1, 0x50, 0x80, 0x00, 0x06]);
    const board: ObfBoard = {
      format: 'open-board-0.1',
      id: 'audio-board',
      locale: 'el',
      name: 'Ήχοι',
      grid: { rows: 1, columns: 1, order: [['btn_1']] },
      buttons: [{ id: 'btn_1', label: 'ήχος', sound_id: 's_wav' }],
      images: [],
      sounds: [{ id: 's_wav', path: 'sounds/clip.wav', content_type: 'audio/wav' }],
    };
    const zipBytes = zipSync({
      'manifest.json': strToU8(
        JSON.stringify({
          format: 'open-board-manifest-0.1',
          root: 'boards/audio-board.obf',
          paths: { boards: { 'audio-board': 'boards/audio-board.obf' } },
        }),
      ),
      'boards/audio-board.obf': strToU8(JSON.stringify(board)),
      'sounds/clip.wav': [wavBytes, { level: 0 }],
      'sounds/clip.mp3': [mp3Bytes, { level: 0 }],
      'sounds/clip.ogg': [oggBytes, { level: 0 }],
      'sounds/clip.aac': [aacBytes, { level: 0 }],
    });

    const doc = decodeObzOrObf(zipBytes, 'audio.obz');
    const summary = inspectObzDocument(doc);
    expect(summary.soundEntryCount).toBe(4);

    const outEntries = unzipSync(encodeObz(doc));
    expect(outEntries['sounds/clip.wav']).toEqual(wavBytes);
    expect(outEntries['sounds/clip.mp3']).toEqual(mp3Bytes);
    expect(outEntries['sounds/clip.ogg']).toEqual(oggBytes);
    expect(outEntries['sounds/clip.aac']).toEqual(aacBytes);

    expect(() => decodeObzOrObf(new Uint8Array(0), 'empty.obz')).toThrow();
    expect(() => decodeObzOrObf(strToU8('not-json-not-zip'), 'bad.obf')).toThrow();
  });
});
