import type { ObfButton, ObfVisibility } from './types';

/**
 * Resolves hidden state identically to Android's `ObfButton.isHiddenSlot` and
 * `ObzArchiveManager.materializeImport`: `ext_hermestalk_hidden` takes precedence
 * when explicitly boolean, falling back to `ext_hermes_visibility === 'hidden_slot'`.
 */
export function isButtonHidden(button: ObfButton): boolean {
  if (typeof button.ext_hermestalk_hidden === 'boolean') {
    return button.ext_hermestalk_hidden;
  }
  return button.ext_hermes_visibility === 'hidden_slot';
}

/**
 * Sets `ext_hermes_visibility` (`visible` | `hidden_slot` | `text_only`) while keeping
 * `ext_hermestalk_hidden` strictly synchronized for lossless Android round-trips.
 * Leaves all other button fields (including action/timer extensions and unknown keys) untouched.
 */
export function setButtonVisibility(
  button: ObfButton,
  visibility: ObfVisibility,
): ObfButton {
  return {
    ...button,
    ext_hermes_visibility: visibility,
    ext_hermestalk_hidden: visibility === 'hidden_slot',
  };
}

/**
 * Toggles a button's hidden-slot state while keeping `ext_hermes_visibility` and
 * `ext_hermestalk_hidden` in sync. When un-hiding, preserves `text_only` if requested
 * or already set; otherwise transitions to `visible`.
 */
export function toggleButtonHidden(
  button: ObfButton,
  hidden: boolean,
  unhiddenVisibility: 'visible' | 'text_only' = 'visible',
): ObfButton {
  if (hidden) {
    return setButtonVisibility(button, 'hidden_slot');
  }
  const target: 'visible' | 'text_only' =
    button.ext_hermes_visibility === 'text_only' ? 'text_only' : unhiddenVisibility;
  return setButtonVisibility(button, target);
}
