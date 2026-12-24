import type { ObfButton, StyleCatalog } from '../codec/types';

export const FITZGERALD_STYLE_IDS = {
  VERB: 'fitzgerald_verb',
  NOUN: 'fitzgerald_noun',
  PRONOUN: 'fitzgerald_pronoun',
  SOCIAL: 'fitzgerald_social',
  DESCRIPTOR: 'fitzgerald_descriptor',
  FOLDER: 'fitzgerald_folder',
  QUESTION: 'fitzgerald_question',
  CUSTOM: 'custom_color',
} as const;

export interface FitzgeraldPresetSpec {
  styleId: string | null;
  labelKey:
    | 'styleDefault'
    | 'styleVerb'
    | 'styleNoun'
    | 'stylePronoun'
    | 'styleSocial'
    | 'styleDescriptor'
    | 'styleFolder'
    | 'styleQuestion';
  obfBackgroundColor: string;
  obfBorderColor: string;
  lightBorder: string;
  lightAccent: string;
  darkBorder: string;
  darkAccent: string;
}

/**
 * Exact Fitzgerald Key presets matching Android `FitzgeraldPresets.kt` & `Color.kt`.
 */
export const FITZGERALD_PRESETS: readonly FitzgeraldPresetSpec[] = [
  {
    styleId: null,
    labelKey: 'styleDefault',
    obfBackgroundColor: '#FFFFFF',
    obfBorderColor: '#CBD5E1',
    lightBorder: '#D5D0C5',
    lightAccent: '#9A9488',
    darkBorder: '#3C3B36',
    darkAccent: '#7C786F',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.VERB,
    labelKey: 'styleVerb',
    obfBackgroundColor: '#F0FDF4',
    obfBorderColor: '#3B945E',
    lightBorder: '#95C8A3',
    lightAccent: '#3B945E',
    darkBorder: '#3A6E4D',
    darkAccent: '#66BA86',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.NOUN,
    labelKey: 'styleNoun',
    obfBackgroundColor: '#FFF7ED',
    obfBorderColor: '#D97736',
    lightBorder: '#E4AF8A',
    lightAccent: '#D97736',
    darkBorder: '#8A5432',
    darkAccent: '#E6965E',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.PRONOUN,
    labelKey: 'stylePronoun',
    obfBackgroundColor: '#FFFBEB',
    obfBorderColor: '#D4A72C',
    lightBorder: '#E2C87A',
    lightAccent: '#D4A72C',
    darkBorder: '#8C7330',
    darkAccent: '#E2BD54',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.SOCIAL,
    labelKey: 'styleSocial',
    obfBackgroundColor: '#FDF2F8',
    obfBorderColor: '#C45B84',
    lightBorder: '#DDA2B8',
    lightAccent: '#C45B84',
    darkBorder: '#82455E',
    darkAccent: '#DE80A5',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.DESCRIPTOR,
    labelKey: 'styleDescriptor',
    obfBackgroundColor: '#EFF6FF',
    obfBorderColor: '#3B82C4',
    lightBorder: '#96BCE0',
    lightAccent: '#3B82C4',
    darkBorder: '#3A648C',
    darkAccent: '#6AAAE6',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.FOLDER,
    labelKey: 'styleFolder',
    obfBackgroundColor: '#F0FDFA',
    obfBorderColor: '#0F8B8D',
    lightBorder: '#7EC5C7',
    lightAccent: '#0F8B8D',
    darkBorder: '#286B6D',
    darkAccent: '#52C7C9',
  },
  {
    styleId: FITZGERALD_STYLE_IDS.QUESTION,
    labelKey: 'styleQuestion',
    obfBackgroundColor: '#F5F3FF',
    obfBorderColor: '#7C4DFF',
    lightBorder: '#C4A7E7',
    lightAccent: '#7C4DFF',
    darkBorder: '#63489A',
    darkAccent: '#B394F7',
  },
];

export const CUSTOM_COLOR_SWATCHES: readonly string[] = [
  '#D9383A',
  '#E67E22',
  '#D4A72C',
  '#2E8B57',
  '#0F8B8D',
  '#2563EB',
  '#7C3AED',
  '#DB2777',
];

export function normalizeHexColor(raw: string): string {
  const cleaned = raw.trim().replace(/^#/, '').toUpperCase();
  if (/^[0-9A-F]{6}$/.test(cleaned) || /^[0-9A-F]{8}$/.test(cleaned)) {
    return `#${cleaned}`;
  }
  return CUSTOM_COLOR_SWATCHES[0] ?? '#D9383A';
}

export function findFitzgeraldPreset(styleId: string | null | undefined): FitzgeraldPresetSpec | null {
  if (styleId === null || styleId === undefined) {
    return FITZGERALD_PRESETS[0] ?? null;
  }
  return FITZGERALD_PRESETS.find((preset) => preset.styleId === styleId) ?? null;
}

export function obfColorsForStyle(
  styleId: string | null,
  customColorHex?: string | null,
): { background_color: string; border_color: string } {
  if (styleId === FITZGERALD_STYLE_IDS.CUSTOM && customColorHex) {
    return {
      background_color: '#FFFFFF',
      border_color: normalizeHexColor(customColorHex),
    };
  }
  const preset = findFitzgeraldPreset(styleId) ?? FITZGERALD_PRESETS[0]!;
  return {
    background_color: preset.obfBackgroundColor,
    border_color: preset.obfBorderColor,
  };
}

export interface ResolvedTileVisualColors {
  lightBorder: string;
  lightAccent: string;
  darkBorder: string;
  darkAccent: string;
}

export function resolveTileVisualColors(button: ObfButton): ResolvedTileVisualColors {
  const styleId = button.ext_hermes_style_id ?? null;
  const isFolder = button.load_board != null || button.ext_hermes_behavior?.kind === 'folder';

  if (styleId === FITZGERALD_STYLE_IDS.CUSTOM && button.border_color) {
    const hex = normalizeHexColor(button.border_color);
    return {
      lightBorder: hex,
      lightAccent: hex,
      darkBorder: hex,
      darkAccent: hex,
    };
  }

  const preset = styleId ? findFitzgeraldPreset(styleId) : null;
  if (preset && preset.styleId !== null) {
    return {
      lightBorder: preset.lightBorder,
      lightAccent: preset.lightAccent,
      darkBorder: preset.darkBorder,
      darkAccent: preset.darkAccent,
    };
  }

  if (button.border_color && /^#[0-9A-Fa-f]{6,8}$/.test(button.border_color.trim())) {
    const upper = button.border_color.trim().toUpperCase();
    const matched = FITZGERALD_PRESETS.find((p) => p.obfBorderColor.toUpperCase() === upper);
    if (matched) {
      return {
        lightBorder: matched.lightBorder,
        lightAccent: matched.lightAccent,
        darkBorder: matched.darkBorder,
        darkAccent: matched.darkAccent,
      };
    }
    return {
      lightBorder: upper,
      lightAccent: upper,
      darkBorder: upper,
      darkAccent: upper,
    };
  }

  const fallback = isFolder
    ? FITZGERALD_PRESETS.find((p) => p.styleId === FITZGERALD_STYLE_IDS.FOLDER)!
    : FITZGERALD_PRESETS[0]!;

  return {
    lightBorder: fallback.lightBorder,
    lightAccent: fallback.lightAccent,
    darkBorder: fallback.darkBorder,
    darkAccent: fallback.darkAccent,
  };
}

export function createDefaultStyleCatalog(): StyleCatalog {
  const styles: StyleCatalog['styles'] = {};
  for (const preset of FITZGERALD_PRESETS) {
    if (!preset.styleId) continue;
    styles[preset.styleId] = {
      label: preset.styleId.replace(/^fitzgerald_/, ''),
      fitzgerald_role: preset.styleId.replace(/^fitzgerald_/, ''),
      light_border: preset.lightBorder,
      light_accent: preset.lightAccent,
      dark_border: preset.darkBorder,
      dark_accent: preset.darkAccent,
    };
  }
  return {
    schema_version: '0.1',
    styles,
  };
}
