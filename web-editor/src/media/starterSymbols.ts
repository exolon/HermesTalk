import { isVirtualDrawablePath } from '../codec/obzCodec';
import type { ObfButton, ObfImage } from '../codec/types';

export const BUNDLED_STARTER_SYMBOL_KEYS = new Set<string>([
  'sym_apple',
  'sym_ball',
  'sym_book',
  'sym_bowl',
  'sym_bread',
  'sym_car',
  'sym_finished',
  'sym_folder_food',
  'sym_folder_play',
  'sym_help',
  'sym_more',
  'sym_music',
  'sym_no',
  'sym_open',
  'sym_outside',
  'sym_person_dad',
  'sym_person_mom',
  'sym_sleep',
  'sym_stop',
  'sym_toy_blocks',
  'sym_want',
  'sym_water',
  'sym_yes',
]);

export function resolveVirtualIconKey(
  button: ObfButton | null | undefined,
  imageDef: ObfImage | null | undefined,
): string | null {
  if (button?.ext_hermestalk_icon_key && button.ext_hermestalk_icon_key.trim().length > 0) {
    return button.ext_hermestalk_icon_key.trim();
  }
  if (isVirtualDrawablePath(imageDef?.path) && imageDef?.path) {
    return imageDef.path.replace(/^drawable\//, '').trim();
  }
  return null;
}

/**
 * Resolves a browser-only static SVG preview URL for the 23 bundled Android vector drawables.
 * Never written to `doc.binaryEntries` or zipped into `.obz` exports.
 */
export function resolveStarterSymbolPreviewUrl(iconKey: string | null): string | null {
  if (!iconKey || !BUNDLED_STARTER_SYMBOL_KEYS.has(iconKey)) {
    return null;
  }
  return `./symbols/${iconKey}.svg`;
}
