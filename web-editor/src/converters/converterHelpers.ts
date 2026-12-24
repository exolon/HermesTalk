import { sha256Hex16 } from '../media/imagePipeline';
import type { ConversionReport } from './formatRouter';

export interface AacButtonLike {
  id?: string;
  label?: string;
  message?: string;
  targetPageId?: string;
  contentType?: string;
  image?: string;
  resolvedImageEntry?: string;
  symbolLibrary?: string;
  symbolPath?: string;
  x?: number;
  y?: number;
  columnSpan?: number;
  rowSpan?: number;
  visibility?: string;
  style?: {
    backgroundColor?: string;
    borderColor?: string;
  };
  semanticAction?: {
    intent?: string;
    text?: string;
    targetId?: string;
    platformData?: {
      grid3?: {
        commandId?: string;
        parameters?: Record<string, unknown>;
      };
    };
  };
  parameters?: Record<string, unknown>;
}

export interface AacPageLike {
  id: string;
  name?: string;
  locale?: string;
  grid?: Array<Array<AacButtonLike | null>>;
  buttons?: AacButtonLike[];
}

export interface AacTreeLike {
  rootId?: string | null;
  pages: Record<string, AacPageLike>;
  metadata?: {
    locale?: string;
    name?: string;
    description?: string;
    defaultHomePageId?: string;
  };
}

export interface ConvertedBinaryImage {
  path: string;
  contentType: string;
  bytes: Uint8Array;
  width?: number | null;
  height?: number | null;
}

const GREEK_CHAR_RE = /[\u0370-\u03FF\u1F00-\u1FFF]/;
const KNOWN_SPEAK_INTENTS = new Set(['SPEAK_TEXT', 'SPEAK_IMMEDIATE', 'INSERT_TEXT']);

const PROPRIETARY_LIBRARY_LABELS: Record<string, string> = {
  widgit: 'Widgit',
  'sstix#': 'SymbolStix',
  sstix: 'SymbolStix',
  symbolstix: 'SymbolStix',
  'pcshc#': 'PCS High Contrast',
  'pcs#': 'PCS',
  pcs: 'PCS',
  grid3x: 'Grid 3',
  touchchat: 'TouchChat',
  metacom: 'Metacom',
  bliss: 'Bliss',
  smartbox: 'Grid 3',
};

export function normalizeArchiveEntryKey(rawPath: string): string {
  return rawPath.replace(/\\/g, '/').replace(/^\/+/, '').toLowerCase();
}

export function normalizeExternalHexColor(raw: string | undefined | null): string | null {
  if (!raw || typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;

  // TD Snap signed 32-bit ARGB integer rendered as negative hex (e.g. #-ee37df)
  const negHex = /^#-([0-9A-Fa-f]{1,8})$/.exec(trimmed);
  if (negHex && negHex[1]) {
    const signed = -Number.parseInt(negHex[1], 16);
    const unsigned = signed >>> 0;
    const rgb = (unsigned & 0x00ffffff).toString(16).padStart(6, '0').toUpperCase();
    return `#${rgb}`;
  }

  // #RRGGBBAA (Grid 3 format) -> #RRGGBB
  const hex8 = /^#([0-9A-Fa-f]{6})([0-9A-Fa-f]{2})$/.exec(trimmed);
  if (hex8 && hex8[1]) {
    if (hex8[2]?.toUpperCase() === '00') return null;
    return `#${hex8[1].toUpperCase()}`;
  }

  const hex6 = /^#([0-9A-Fa-f]{6})$/.exec(trimmed);
  if (hex6 && hex6[1]) {
    return `#${hex6[1].toUpperCase()}`;
  }

  const hex3 = /^#([0-9A-Fa-f])([0-9A-Fa-f])([0-9A-Fa-f])$/.exec(trimmed);
  if (hex3 && hex3[1] && hex3[2] && hex3[3]) {
    return `#${hex3[1]}${hex3[1]}${hex3[2]}${hex3[2]}${hex3[3]}${hex3[3]}`.toUpperCase();
  }

  const rgbMatch = /^rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})/.exec(trimmed);
  if (rgbMatch && rgbMatch[1] && rgbMatch[2] && rgbMatch[3]) {
    const toHex = (s: string) =>
      Math.max(0, Math.min(255, Number.parseInt(s, 10)))
        .toString(16)
        .padStart(2, '0')
        .toUpperCase();
    return `#${toHex(rgbMatch[1])}${toHex(rgbMatch[2])}${toHex(rgbMatch[3])}`;
  }

  return null;
}

export function guessMimeFromPathOrMagic(path: string, bytes: Uint8Array): string {
  if (bytes.byteLength >= 4) {
    if (bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47) {
      return 'image/png';
    }
    if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
      return 'image/jpeg';
    }
    if (bytes[0] === 0x47 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x38) {
      return 'image/gif';
    }
    if (
      bytes.byteLength >= 12 &&
      bytes[0] === 0x52 &&
      bytes[1] === 0x49 &&
      bytes[2] === 0x46 &&
      bytes[3] === 0x46 &&
      bytes[8] === 0x57 &&
      bytes[9] === 0x45 &&
      bytes[10] === 0x42 &&
      bytes[11] === 0x50
    ) {
      return 'image/webp';
    }
  }
  const lower = path.toLowerCase();
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
  if (lower.endsWith('.webp')) return 'image/webp';
  if (lower.endsWith('.gif') || lower.endsWith('.animatedgif')) return 'image/gif';
  if (lower.endsWith('.svg')) return 'image/svg+xml';
  return 'image/png';
}

export function extensionForMime(mimeType: string): string {
  switch (mimeType.toLowerCase()) {
    case 'image/webp':
      return 'webp';
    case 'image/jpeg':
    case 'image/jpg':
      return 'jpg';
    case 'image/svg+xml':
      return 'svg';
    default:
      return 'png';
  }
}

export function decodeDataUrlBytes(dataUrl: string): { bytes: Uint8Array; mimeType: string } | null {
  const match = /^data:([^;,]+);base64,([A-Za-z0-9+/=\s]+)$/.exec(dataUrl.trim());
  if (!match || !match[1] || !match[2]) return null;
  try {
    const raw = atob(match[2].replace(/\s+/g, ''));
    const bytes = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; i += 1) {
      bytes[i] = raw.charCodeAt(i);
    }
    return { bytes, mimeType: match[1] };
  } catch {
    return null;
  }
}

export function detectProprietarySymbol(btn: AacButtonLike): { library: string; ref: string } | null {
  const formatLib = (rawLib: string) =>
    PROPRIETARY_LIBRARY_LABELS[rawLib.trim().toLowerCase()] ?? (rawLib.trim() || 'Proprietary');

  if (btn.symbolLibrary && btn.symbolLibrary.trim().length > 0) {
    return {
      library: formatLib(btn.symbolLibrary),
      ref: btn.symbolPath?.trim() || btn.image?.trim() || btn.symbolLibrary.trim(),
    };
  }
  const rawImg = typeof btn.image === 'string' ? btn.image.trim() : '';
  if (!rawImg) return null;
  const bracket = /^\[([^\]]+)\](.*)$/.exec(rawImg);
  if (bracket && bracket[1]) {
    return { library: formatLib(bracket[1]), ref: rawImg };
  }
  if (/\.(emf|wmf)$/i.test(rawImg)) {
    return { library: 'Grid 3', ref: rawImg };
  }
  return null;
}

export function detectTreeLocale(tree: AacTreeLike): string {
  const metaLocale = tree.metadata?.locale?.trim().toLowerCase();
  if (metaLocale?.startsWith('el')) return 'el';
  if (metaLocale?.startsWith('en')) return 'en';

  let greekHits = 0;
  let latinHits = 0;
  for (const page of Object.values(tree.pages)) {
    if (page.name && GREEK_CHAR_RE.test(page.name)) greekHits += 1;
    for (const btn of page.buttons ?? []) {
      const sample = `${btn.label ?? ''} ${btn.message ?? ''}`;
      if (GREEK_CHAR_RE.test(sample)) greekHits += 1;
      else if (/[A-Za-z]/.test(sample)) latinHits += 1;
    }
  }
  if (greekHits > 0 && (latinHits === 0 || greekHits >= latinHits * 0.25)) return 'el';
  if (latinHits > 0) return 'en';
  return 'el';
}

export function classifyUnmappedAction(
  btn: AacButtonLike,
  resolvedTargetId: string | null,
): string | null {
  const intent = btn.semanticAction?.intent;
  const gridCmd = btn.semanticAction?.platformData?.grid3?.commandId;

  if (btn.contentType === 'Workspace') return 'Workspace (Message Bar)';
  if (
    btn.contentType === 'Prediction' ||
    btn.contentType === 'LiveCell' ||
    btn.contentType === 'Inflector' ||
    btn.contentType === 'AutoContent'
  ) {
    return `${btn.contentType} cell`;
  }
  if (gridCmd === 'Action.Speak') return 'Action.Speak';
  if (gridCmd === 'Speech.SpeakNow' || resolvedTargetId) return null;
  if (!intent || KNOWN_SPEAK_INTENTS.has(intent)) return null;
  if (intent === 'NAVIGATE_TO') {
    return gridCmd ? `${gridCmd} (unresolved target)` : 'Unresolved navigation target';
  }
  return gridCmd || intent;
}

export async function fallbackEncodeImageBytes(
  rawBytes: Uint8Array,
  mimeType: string,
): Promise<ConvertedBinaryImage> {
  const hash16 = await sha256Hex16(rawBytes);
  const ext = extensionForMime(mimeType);
  return {
    path: `images/photo_${hash16}.${ext}`,
    contentType: mimeType === 'image/gif' ? 'image/png' : mimeType,
    bytes: rawBytes,
    width: null,
    height: null,
  };
}

export function resolveGridDimensions(page: AacPageLike): { rows: number; columns: number } {
  let maxRow = page.grid?.length ?? 0;
  let maxCol = page.grid?.reduce((max, r) => Math.max(max, r?.length ?? 0), 0) ?? 0;
  for (const btn of page.buttons ?? []) {
    if (typeof btn.y === 'number' && btn.y + 1 > maxRow) maxRow = btn.y + 1;
    if (typeof btn.x === 'number' && btn.x + 1 > maxCol) maxCol = btn.x + 1;
  }
  return { rows: Math.max(1, maxRow), columns: Math.max(1, maxCol) };
}

export function resolveButtonCoords(
  page: AacPageLike,
  btn: AacButtonLike,
  occupied: Set<string>,
  rows: number,
  columns: number,
): { row: number; col: number } | null {
  if (
    typeof btn.y === 'number' &&
    typeof btn.x === 'number' &&
    btn.y >= 0 &&
    btn.x >= 0 &&
    btn.y < rows &&
    btn.x < columns &&
    !occupied.has(`${btn.y}:${btn.x}`)
  ) {
    return { row: btn.y, col: btn.x };
  }
  if (page.grid) {
    for (let r = 0; r < page.grid.length; r += 1) {
      const rowArr = page.grid[r];
      if (!rowArr) continue;
      for (let c = 0; c < rowArr.length; c += 1) {
        if (rowArr[c] === btn && !occupied.has(`${r}:${c}`)) return { row: r, col: c };
      }
    }
  }
  for (let r = 0; r < rows; r += 1) {
    for (let c = 0; c < columns; c += 1) {
      if (!occupied.has(`${r}:${c}`)) return { row: r, col: c };
    }
  }
  return null;
}

export function formatConversionReportText(
  report: ConversionReport,
  locale: 'el' | 'en',
): string {
  const isEl = locale === 'el';
  const lines: string[] = [
    isEl
      ? `Αναφορά μετατροπής HermesTalk — ${report.sourceFileName}`
      : `HermesTalk Conversion Report — ${report.sourceFileName}`,
    `${isEl ? 'Μορφή' : 'Format'}: ${report.formatDisplayName}${
      report.experimental ? (isEl ? ' (Πειραματικό)' : ' (Experimental)') : ''
    }`,
    `${isEl ? 'Ημερομηνία' : 'Timestamp'}: ${report.convertedAtIso}`,
    '',
    isEl ? 'Σύνοψη:' : 'Summary:',
    `- ${isEl ? 'Πίνακες' : 'Boards imported'}: ${report.stats.boardsImported}`,
    `- ${isEl ? 'Πλακίδια' : 'Tiles imported'}: ${report.stats.tilesImported}`,
    `- ${isEl ? 'Σύνδεσμοι φακέλων' : 'Folder links resolved'}: ${report.stats.folderLinksResolved}`,
    `- ${isEl ? 'Ενσωματωμένες εικόνες' : 'Embedded images preserved'}: ${report.stats.embeddedImagesPreserved}`,
    `- ${isEl ? 'Ελλείποντα / ιδιόκτητα σύμβολα' : 'Missing / proprietary symbols'}: ${report.stats.missingSymbolsFlagged}`,
    `- ${isEl ? 'Μη αντιστοιχισμένες ενέργειες' : 'Unmapped actions skipped'}: ${report.stats.unmappedActionsSkipped}`,
  ];

  if (report.missingSymbols.length > 0) {
    lines.push('', isEl ? 'Ελλείποντα / ιδιόκτητα σύμβολα:' : 'Missing / proprietary symbols:');
    for (const item of report.missingSymbols) {
      lines.push(
        `- [${item.boardName} (${item.row + 1},${item.col + 1})] ${item.label} — ${item.symbolLibrary} (${item.symbolRef})`,
      );
    }
  }

  if (report.unmappedActions.length > 0) {
    lines.push('', isEl ? 'Μη αντιστοιχισμένες ενέργειες:' : 'Unmapped actions / commands:');
    for (const item of report.unmappedActions) {
      lines.push(
        `- [${item.boardName} (${item.row + 1},${item.col + 1})] ${item.label} — ${item.actionName}`,
      );
    }
  }

  return `${lines.join('\n')}\n`;
}

export function formatConversionReportJson(report: ConversionReport): string {
  return `${JSON.stringify(report, null, 2)}\n`;
}
