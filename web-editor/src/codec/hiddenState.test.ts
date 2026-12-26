import { describe, expect, it } from 'vitest';
import { isButtonHidden, setButtonVisibility, toggleButtonHidden } from './hiddenState';
import { generateBoardId, generateButtonId, normalizeLoadBoardPath } from './ids';
import type { ObfButton } from './types';

describe('hiddenState & ids', () => {
  it('synchronizes ext_hermestalk_hidden and ext_hermes_visibility across visible, hidden_slot, and text_only', () => {
    const base: ObfButton = {
      id: 'btn_111122223333',
      label: 'μήλο',
      ext_hermes_visibility: 'visible',
      ext_hermestalk_hidden: false,
      ext_hermes_tile_action: 'sound_effect',
      ext_hermes_action_payload: 'drumroll',
      ext_hermestalk_launch_package: null,
      ext_hermes_timer_seconds: 30,
      ext_custom_unknown: { keep: true },
    };

    expect(isButtonHidden(base)).toBe(false);

    // visible -> hidden_slot
    const hidden = toggleButtonHidden(base, true);
    expect(hidden.ext_hermes_visibility).toBe('hidden_slot');
    expect(hidden.ext_hermestalk_hidden).toBe(true);
    expect(isButtonHidden(hidden)).toBe(true);
    // Action/timer/unknown keys pass through untouched
    expect(hidden.ext_hermes_tile_action).toBe('sound_effect');
    expect(hidden.ext_hermes_action_payload).toBe('drumroll');
    expect(hidden.ext_hermes_timer_seconds).toBe(30);
    expect(hidden['ext_custom_unknown']).toEqual({ keep: true });

    // hidden_slot -> visible
    const revealed = toggleButtonHidden(hidden, false);
    expect(revealed.ext_hermes_visibility).toBe('visible');
    expect(revealed.ext_hermestalk_hidden).toBe(false);
    expect(isButtonHidden(revealed)).toBe(false);

    // visible -> text_only preserves image_id & ext_hermestalk_icon_key intact
    const withMedia: ObfButton = {
      ...revealed,
      image_id: 'img_water',
      ext_hermestalk_icon_key: 'sym_water',
    };
    const textOnly = setButtonVisibility(withMedia, 'text_only');
    expect(textOnly.ext_hermes_visibility).toBe('text_only');
    expect(textOnly.ext_hermestalk_hidden).toBe(false);
    expect(textOnly.image_id).toBe('img_water');
    expect(textOnly.ext_hermestalk_icon_key).toBe('sym_water');
    expect(isButtonHidden(textOnly)).toBe(false);

    // hidden_slot -> text_only explicitly
    const backToTextOnly = toggleButtonHidden(hidden, false, 'text_only');
    expect(backToTextOnly.ext_hermes_visibility).toBe('text_only');
    expect(backToTextOnly.ext_hermestalk_hidden).toBe(false);
  });

  it('matches Android precedence where ext_hermestalk_hidden overrides visibility when boolean', () => {
    const btn: ObfButton = {
      id: 'btn_a',
      label: 'νερό',
      ext_hermes_visibility: 'visible',
      ext_hermestalk_hidden: true,
    };
    expect(isButtonHidden(btn)).toBe(true);

    const legacyBtn: ObfButton = {
      id: 'btn_b',
      label: 'ψωμί',
      ext_hermes_visibility: 'hidden_slot',
    };
    expect(isButtonHidden(legacyBtn)).toBe(true);
  });

  it('generates btn_<12char> and board_<12char> IDs and preserves existing load_board.path', () => {
    expect(generateButtonId(() => 'abcdef012345')).toBe('btn_abcdef012345');
    expect(generateBoardId(() => '9876543210fe')).toBe('board_9876543210fe');
    expect(generateButtonId()).toMatch(/^btn_[a-zA-Z0-9]{12}$/);
    expect(generateBoardId()).toMatch(/^board_[a-zA-Z0-9]{12}$/);

    // Preserves existing custom path verbatim
    const existing = { id: 'food', path: 'boards/custom_food_v1.obf', name: 'Φαγητό' };
    expect(normalizeLoadBoardPath(existing, { food: 'boards/food.obf' })).toBe(existing);

    // Fills missing path using boardPathsById when absent
    expect(
      normalizeLoadBoardPath({ id: 'food', name: 'Φαγητό' }, { food: 'boards/φαγητό.obf' }),
    ).toEqual({
      id: 'food',
      name: 'Φαγητό',
      path: 'boards/φαγητό.obf',
    });
  });
});
