import { defaultBoardArchivePath, generateBoardId, generateButtonId } from '../codec/ids';
import type { ObfBoard, ObfButton, ObfImage, ObzDocument } from '../codec/types';
import {
  createDefaultStyleCatalog,
  FITZGERALD_STYLE_IDS,
  obfColorsForStyle,
} from '../theme/fitzgerald';

export interface NewBoardsetOptions {
  title: string;
  locale: 'el' | 'en';
  rows: number;
  columns: number;
  includePinnedCore: boolean;
  includeSampleTiles: boolean;
}

export const BOARD_SIZE_PRESETS: ReadonlyArray<{ label: string; columns: number; rows: number }> = [
  { label: '4 × 3', columns: 4, rows: 3 },
  { label: '5 × 4', columns: 5, rows: 4 },
  { label: '6 × 4', columns: 6, rows: 4 },
  { label: '10 × 6', columns: 10, rows: 6 },
];

/**
 * Exact bundled Android vector drawable keys (`drawable/sym_*`) for the default
 * starter sample tiles, audited read-only against `GreekStarterBuilderDsl.kt`,
 * `StarterLevel1Early.kt`, `StarterLevel2CoreFringe.kt`, `StarterLevel3Expanding.kt`,
 * and `StarterEnglishCoreFringe.kt`. Words without a bundled symbol (`εγώ`/`I`,
 * `ευχαριστώ`/`thank you`) intentionally stay text-only.
 */
export const STARTER_SAMPLE_ICON_KEYS: Readonly<Record<string, string>> = {
  θέλω: 'sym_want',
  want: 'sym_want',
  όχι: 'sym_no',
  no: 'sym_no',
  ναι: 'sym_yes',
  yes: 'sym_yes',
  'κι άλλο': 'sym_more',
  more: 'sym_more',
  βοήθεια: 'sym_help',
  help: 'sym_help',
  νερό: 'sym_water',
  water: 'sym_water',
  φαγητό: 'sym_folder_food',
  food: 'sym_folder_food',
  παίζω: 'sym_ball',
  play: 'sym_ball',
};

export function createEmptyButton(
  label: string,
  styleId: string | null = null,
  randomHex12?: () => string,
  iconKey?: string | null,
): ObfButton {
  const colors = obfColorsForStyle(styleId);
  const resolvedIcon = iconKey?.trim() || null;
  return {
    id: generateButtonId(randomHex12),
    label,
    vocalization: null,
    ...(resolvedIcon
      ? {
          image_id: `img_${resolvedIcon}`,
          ext_hermestalk_icon_key: resolvedIcon,
        }
      : {}),
    background_color: colors.background_color,
    border_color: colors.border_color,
    ext_hermes_style_id: styleId,
    ext_hermes_visibility: 'visible',
    ext_hermestalk_hidden: false,
    ext_hermes_text_position: 'inherit',
  };
}

function registerVirtualStarterImage(
  imagesById: Map<string, ObfImage>,
  iconKey: string | null | undefined,
): void {
  const trimmed = iconKey?.trim();
  if (!trimmed) return;
  const imgId = `img_${trimmed}`;
  if (!imagesById.has(imgId)) {
    imagesById.set(imgId, {
      id: imgId,
      path: `drawable/${trimmed}`,
      content_type: 'image/xml+vector',
    });
  }
}

export function createNewBoardset(
  options: NewBoardsetOptions,
  randomHex12?: () => string,
): ObzDocument {
  const safeRows = Math.max(2, Math.min(12, Math.floor(options.rows)));
  const safeCols = Math.max(2, Math.min(12, Math.floor(options.columns)));
  const locale = options.locale === 'en' ? 'en' : 'el';
  const defaultTitle = locale === 'el' ? 'Νέος πίνακας' : 'New Board';
  const title = options.title.trim() || defaultTitle;

  const rootId = 'custom-home';
  const rootPath = 'boards/home.obf';
  const boardsById: Record<string, ObfBoard> = {};
  const boardPathsById: Record<string, string> = {};

  let pinnedCoreId: string | null = null;

  if (options.includePinnedCore) {
    pinnedCoreId = generateBoardId(randomHex12);
    const corePath = defaultBoardArchivePath(pinnedCoreId);
    const coreButtons: ObfButton[] = [];
    const coreImages = new Map<string, ObfImage>();
    const coreOrder: Array<Array<string | null>> = [
      [null, null],
      [null, null],
      [null, null],
    ];

    if (options.includeSampleTiles) {
      const sampleCore: Array<[string, string]> =
        locale === 'el'
          ? [
              ['εγώ', FITZGERALD_STYLE_IDS.PRONOUN],
              ['θέλω', FITZGERALD_STYLE_IDS.VERB],
              ['όχι', FITZGERALD_STYLE_IDS.SOCIAL],
              ['ναι', FITZGERALD_STYLE_IDS.SOCIAL],
              ['κι άλλο', FITZGERALD_STYLE_IDS.DESCRIPTOR],
              ['βοήθεια', FITZGERALD_STYLE_IDS.VERB],
            ]
          : [
              ['I', FITZGERALD_STYLE_IDS.PRONOUN],
              ['want', FITZGERALD_STYLE_IDS.VERB],
              ['no', FITZGERALD_STYLE_IDS.SOCIAL],
              ['yes', FITZGERALD_STYLE_IDS.SOCIAL],
              ['more', FITZGERALD_STYLE_IDS.DESCRIPTOR],
              ['help', FITZGERALD_STYLE_IDS.VERB],
            ];

      sampleCore.forEach(([label, styleId], idx) => {
        const iconKey = STARTER_SAMPLE_ICON_KEYS[label] ?? null;
        const btn = createEmptyButton(label, styleId, randomHex12, iconKey);
        registerVirtualStarterImage(coreImages, iconKey);
        coreButtons.push(btn);
        coreOrder[Math.floor(idx / 2)]![idx % 2] = btn.id;
      });
    }

    boardsById[pinnedCoreId] = {
      format: 'open-board-0.1',
      id: pinnedCoreId,
      locale,
      name: locale === 'el' ? 'Βασικές λέξεις' : 'Core Words',
      buttons: coreButtons,
      grid: { rows: 3, columns: 2, order: coreOrder },
      images: Array.from(coreImages.values()),
      sounds: [],
      ext_hermes_board_type: 'grid',
      ext_hermes_pinned_core_board_id: null,
      ext_hermes_paging_mode: 'vertical_snap',
      ext_hermes_page_rows: 3,
      ext_hermes_auto_return: 'never',
      ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 10 },
    };
    boardPathsById[pinnedCoreId] = corePath;
  }

  const homeOrder: Array<Array<string | null>> = Array.from({ length: safeRows }, () =>
    Array.from({ length: safeCols }, () => null),
  );
  const homeButtons: ObfButton[] = [];
  const homeImages = new Map<string, ObfImage>();

  if (options.includeSampleTiles) {
    const sampleHome: Array<[string, string]> =
      locale === 'el'
        ? [
            ['νερό', FITZGERALD_STYLE_IDS.NOUN],
            ['φαγητό', FITZGERALD_STYLE_IDS.NOUN],
            ['παίζω', FITZGERALD_STYLE_IDS.VERB],
            ['ευχαριστώ', FITZGERALD_STYLE_IDS.SOCIAL],
          ]
        : [
            ['water', FITZGERALD_STYLE_IDS.NOUN],
            ['food', FITZGERALD_STYLE_IDS.NOUN],
            ['play', FITZGERALD_STYLE_IDS.VERB],
            ['thank you', FITZGERALD_STYLE_IDS.SOCIAL],
          ];

    sampleHome.forEach(([label, styleId], idx) => {
      const r = Math.floor(idx / safeCols);
      const c = idx % safeCols;
      if (r < safeRows && c < safeCols) {
        const iconKey = STARTER_SAMPLE_ICON_KEYS[label] ?? null;
        const btn = createEmptyButton(label, styleId, randomHex12, iconKey);
        registerVirtualStarterImage(homeImages, iconKey);
        homeButtons.push(btn);
        homeOrder[r]![c] = btn.id;
      }
    });
  }

  boardsById[rootId] = {
    format: 'open-board-0.1',
    id: rootId,
    locale,
    name: title,
    buttons: homeButtons,
    grid: { rows: safeRows, columns: safeCols, order: homeOrder },
    images: Array.from(homeImages.values()),
    sounds: [],
    ext_hermes_board_type: 'grid',
    ext_hermes_pinned_core_board_id: pinnedCoreId,
    ext_hermes_paging_mode: 'vertical_snap',
    ext_hermes_page_rows: safeRows,
    ext_hermes_auto_return: 'never',
    ext_hermes_context_tags: ['custom'],
    ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 10 },
  };
  boardPathsById[rootId] = rootPath;

  return {
    sourceKind: 'obz',
    sourceFileName: `${title.toLowerCase().replace(/\s+/g, '-') || 'boardset'}.obz`,
    manifest: {
      format: 'open-board-manifest-0.1',
      root: rootPath,
      paths: {
        boards: { ...boardPathsById },
        images: {},
        sounds: {},
      },
      ext_hermes_boardset: {
        schema_version: '0.1',
        revision: 1,
        updated_at: new Date().toISOString(),
        default_locale: locale,
      },
    },
    hasManifestInSource: true,
    styles: createDefaultStyleCatalog(),
    hasStylesInSource: true,
    boardsById,
    boardPathsById,
    rootBoardId: rootId,
    binaryEntries: {},
  };
}
