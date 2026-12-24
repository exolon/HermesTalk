export type UnknownJsonFields = Record<string, unknown>;

export type ObfVisibility = 'visible' | 'hidden_slot' | 'text_only';
export type ObfTextPosition = 'inherit' | 'above' | 'below' | 'hidden';
export type ObfPagingMode = 'vertical_snap' | 'horizontal_snap' | 'vertical_scroll';
export type ObfAutoReturn = 'inherit' | 'always' | 'never';
export type TileActionType = 'speak_text' | 'sound_effect' | 'system_macro' | 'open_app';

export interface HermesBoardsetMeta extends UnknownJsonFields {
  schema_version?: string;
  revision?: number;
  updated_at?: string;
  device_id?: string;
  default_locale?: string;
}

export interface ManifestPaths extends UnknownJsonFields {
  boards?: Record<string, string>;
  images?: Record<string, string>;
  sounds?: Record<string, string>;
}

export interface BoardManifest extends UnknownJsonFields {
  format: string;
  root: string;
  paths?: ManifestPaths;
  ext_hermes_boardset?: HermesBoardsetMeta | null;
}

export interface TileStyleDef extends UnknownJsonFields {
  label?: string;
  fitzgerald_role?: string;
  light_border?: string;
  light_accent?: string;
  light_surface?: string | null;
  dark_border?: string;
  dark_accent?: string;
  dark_surface?: string | null;
  dense_full_fill_light?: string | null;
  dense_full_fill_dark?: string | null;
}

export interface StyleCatalog extends UnknownJsonFields {
  schema_version?: string;
  styles?: Record<string, TileStyleDef>;
}

export interface LayoutGeometry extends UnknownJsonFields {
  cell_gap_dp?: number;
  grid_padding_dp?: number;
}

export interface VsdHotspot extends UnknownJsonFields {
  button_id: string;
  polygon?: number[][];
}

export interface ObfGrid extends UnknownJsonFields {
  rows: number;
  columns: number;
  order: Array<Array<string | null>>;
}

export interface ObfImage extends UnknownJsonFields {
  id: string;
  path?: string | null;
  url?: string | null;
  content_type?: string | null;
  width?: number | null;
  height?: number | null;
  ext_hermestalk_image_source?: 'arasaac' | string | null;
  ext_hermestalk_arasaac_id?: number | null;
}

export interface ObfSound extends UnknownJsonFields {
  id: string;
  path?: string | null;
  content_type?: string | null;
  duration?: number | null;
}

export interface LoadBoardRef extends UnknownJsonFields {
  id?: string | null;
  path?: string | null;
  name?: string | null;
}

export interface HermesGrammar extends UnknownJsonFields {
  lemma?: string | null;
  pos?: string | null;
  gender?: string | null;
  number?: string | null;
  case?: string | null;
  person?: string | null;
  lock_form?: boolean;
}

export interface HermesBehavior extends UnknownJsonFields {
  kind?: string;
  speak_on_tap?: boolean;
  delay_ms?: number;
  modifier_op?: string | null;
  sequence_items?: string[];
  countdown_sec?: number | null;
}

export interface ObfButton extends UnknownJsonFields {
  id: string;
  label?: string;
  vocalization?: string | null;
  image_id?: string | null;
  sound_id?: string | null;
  load_board?: LoadBoardRef | null;
  action?: string | null;
  actions?: string[] | null;
  background_color?: string | null;
  border_color?: string | null;
  // HermesTalk board/button extension keys (ext_hermes_*)
  ext_hermes_style_id?: string | null;
  ext_hermes_visibility?: ObfVisibility | string;
  ext_hermes_text_position?: ObfTextPosition | string;
  ext_hermes_grammar?: HermesGrammar | null;
  ext_hermes_behavior?: HermesBehavior | null;
  ext_hermes_tile_action?: TileActionType | string | null;
  ext_hermes_action_payload?: string | null;
  ext_hermes_timer_seconds?: number | null;
  // Lossless OBZ round-trip extension keys (ext_hermestalk_*)
  ext_hermestalk_hidden?: boolean | null;
  ext_hermestalk_symbol_pack?: string | null;
  ext_hermestalk_symbol_id?: string | null;
  ext_hermestalk_icon_key?: string | null;
  ext_hermestalk_launch_package?: string | null;
  ext_hermestalk_stay_in_folder?: boolean;
}

export interface ObfBoard extends UnknownJsonFields {
  format?: string;
  id: string;
  locale?: string;
  name?: string;
  buttons?: ObfButton[];
  grid?: ObfGrid;
  images?: ObfImage[];
  sounds?: ObfSound[];
  // HermesTalk board-level extension keys (8 keys)
  ext_hermes_board_type?: 'grid' | 'vsd' | string;
  ext_hermes_pinned_core_board_id?: string | null;
  ext_hermes_paging_mode?: ObfPagingMode | string;
  ext_hermes_page_rows?: number | null;
  ext_hermes_auto_return?: ObfAutoReturn | string;
  ext_hermes_context_tags?: string[];
  ext_hermes_layout_geometry?: LayoutGeometry | null;
  ext_hermes_vsd_hotspots?: VsdHotspot[] | null;
}

export interface ObzDocument {
  sourceKind: 'obz' | 'obf';
  sourceFileName: string;
  manifest: BoardManifest;
  hasManifestInSource: boolean;
  styles: StyleCatalog | null;
  hasStylesInSource: boolean;
  boardsById: Record<string, ObfBoard>;
  boardPathsById: Record<string, string>;
  rootBoardId: string;
  /**
   * Raw byte-for-byte passthrough entries from the `.obz` archive
   * (images/*, sounds/*, and any unrecognized extra files).
   */
  binaryEntries: Record<string, Uint8Array>;
}

export interface BoardSummaryItem {
  id: string;
  name: string;
  path: string;
  locale: string;
  rows: number;
  columns: number;
  pageRows: number | null;
  tileCount: number;
  hiddenTileCount: number;
  folderTileCount: number;
  isRoot: boolean;
  isPinnedCore: boolean;
}

export interface BoardsetInspectionSummary {
  sourceKind: 'obz' | 'obf';
  sourceFileName: string;
  rootBoardId: string;
  rootBoardName: string;
  locale: string;
  rows: number;
  columns: number;
  pageRows: number | null;
  boardCount: number;
  folderCount: number;
  tileCount: number;
  hiddenTileCount: number;
  imageEntryCount: number;
  soundEntryCount: number;
  extraEntryCount: number;
  virtualDrawableCount: number;
  extensionKeysDetected: string[];
  boards: BoardSummaryItem[];
}
