import { unzipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import { decodeObzOrObf, encodeObz } from '../codec/obzCodec';
import { BUNDLED_STARTER_SYMBOL_KEYS } from '../media/starterSymbols';
import { createNewBoardset } from './boardFactory';

describe('boardFactory starter sym_* assignment integrity', () => {
  it('assigns exact bundled Android sym_* virtual drawables on Greek starter boards without zipping SVGs into images/', () => {
    const doc = createNewBoardset({
      title: 'Αρχική',
      locale: 'el',
      rows: 3,
      columns: 4,
      includePinnedCore: true,
      includeSampleTiles: true,
    });

    const home = doc.boardsById[doc.rootBoardId]!;
    const core = doc.boardsById[home.ext_hermes_pinned_core_board_id!]!;
    const allButtons = [...(core.buttons ?? []), ...(home.buttons ?? [])];
    const byLabel = new Map(allButtons.map((btn) => [btn.label, btn]));

    const expectedMatched: Record<string, string> = {
      θέλω: 'sym_want',
      όχι: 'sym_no',
      ναι: 'sym_yes',
      'κι άλλο': 'sym_more',
      βοήθεια: 'sym_help',
      νερό: 'sym_water',
      φαγητό: 'sym_folder_food',
      παίζω: 'sym_ball',
    };

    for (const [label, iconKey] of Object.entries(expectedMatched)) {
      expect(BUNDLED_STARTER_SYMBOL_KEYS.has(iconKey)).toBe(true);
      const btn = byLabel.get(label);
      expect(btn).toBeDefined();
      expect(btn?.ext_hermestalk_icon_key).toBe(iconKey);
      expect(btn?.image_id).toBe(`img_${iconKey}`);
    }

    // Words with no exact bundled Android vector drawable stay text-only
    for (const textOnlyLabel of ['εγώ', 'ευχαριστώ']) {
      const btn = byLabel.get(textOnlyLabel);
      expect(btn).toBeDefined();
      expect(btn?.ext_hermestalk_icon_key).toBeUndefined();
      expect(btn?.image_id).toBeUndefined();
    }

    // Virtual drawable image definitions exist on board.images[], never in binaryEntries
    expect(core.images?.map((i) => i.path).sort()).toEqual([
      'drawable/sym_help',
      'drawable/sym_more',
      'drawable/sym_no',
      'drawable/sym_want',
      'drawable/sym_yes',
    ]);
    expect(home.images?.map((i) => i.path).sort()).toEqual([
      'drawable/sym_ball',
      'drawable/sym_folder_food',
      'drawable/sym_water',
    ]);
    expect(Object.keys(doc.binaryEntries)).toEqual([]);

    // Export to .obz must NEVER leak preview SVGs into images/ or drawable/
    const zipBytes = encodeObz(doc);
    const entries = unzipSync(zipBytes);
    const leaked = Object.keys(entries).filter(
      (k) => k.startsWith('images/') || k.startsWith('drawable/') || k.endsWith('.svg'),
    );
    expect(leaked).toEqual([]);

    // Re-decoded .obz retains virtual icon keys and Home ext_hermes_auto_return untouched
    const redecoded = decodeObzOrObf(zipBytes, 'starter-el.obz');
    expect(redecoded.boardsById[redecoded.rootBoardId]?.ext_hermes_auto_return).toBe('never');
    const reWater = redecoded.boardsById[redecoded.rootBoardId]!.buttons!.find(
      (b) => b.label === 'νερό',
    )!;
    expect(reWater.ext_hermestalk_icon_key).toBe('sym_water');
  });

  it('assigns the same 8 exact bundled sym_* icons on English starter boards and leaves I / thank you text-only', () => {
    const doc = createNewBoardset({
      title: 'Home',
      locale: 'en',
      rows: 3,
      columns: 4,
      includePinnedCore: true,
      includeSampleTiles: true,
    });

    const home = doc.boardsById[doc.rootBoardId]!;
    const core = doc.boardsById[home.ext_hermes_pinned_core_board_id!]!;
    const allButtons = [...(core.buttons ?? []), ...(home.buttons ?? [])];
    const byLabel = new Map(allButtons.map((btn) => [btn.label, btn]));

    expect(byLabel.get('want')?.ext_hermestalk_icon_key).toBe('sym_want');
    expect(byLabel.get('no')?.ext_hermestalk_icon_key).toBe('sym_no');
    expect(byLabel.get('yes')?.ext_hermestalk_icon_key).toBe('sym_yes');
    expect(byLabel.get('more')?.ext_hermestalk_icon_key).toBe('sym_more');
    expect(byLabel.get('help')?.ext_hermestalk_icon_key).toBe('sym_help');
    expect(byLabel.get('water')?.ext_hermestalk_icon_key).toBe('sym_water');
    expect(byLabel.get('food')?.ext_hermestalk_icon_key).toBe('sym_folder_food');
    expect(byLabel.get('play')?.ext_hermestalk_icon_key).toBe('sym_ball');

    expect(byLabel.get('I')?.ext_hermestalk_icon_key).toBeUndefined();
    expect(byLabel.get('thank you')?.ext_hermestalk_icon_key).toBeUndefined();
  });
});
