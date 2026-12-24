import type { ObzDocument } from '../codec/types';

export type ConvertibleFormat = 'gridset' | 'snap' | 'touchchat';

export interface FormatSpec {
  format: ConvertibleFormat;
  extensions: readonly string[];
  displayName: string;
  experimental: boolean;
  requiresSqlite: boolean;
}

export const NATIVE_OBF_EXTENSIONS = ['.obz', '.obf', '.zip'] as const;

export const CONVERTIBLE_FORMAT_SPECS: readonly FormatSpec[] = [
  {
    format: 'gridset',
    extensions: ['.gridset'],
    displayName: 'Grid 3 (.gridset)',
    experimental: false,
    requiresSqlite: false,
  },
  {
    format: 'snap',
    extensions: ['.sps'],
    displayName: 'TD Snap (.sps)',
    experimental: false,
    requiresSqlite: true,
  },
  {
    format: 'snap',
    extensions: ['.spb'],
    displayName: 'TD Snap (.spb)',
    experimental: true,
    requiresSqlite: true,
  },
  {
    format: 'touchchat',
    extensions: ['.ce'],
    displayName: 'TouchChat (.ce)',
    experimental: false,
    requiresSqlite: true,
  },
] as const;

export const CONVERTIBLE_EXTENSIONS: readonly string[] = CONVERTIBLE_FORMAT_SPECS.flatMap(
  (spec) => spec.extensions,
);

export const ALL_ACCEPTED_EXTENSIONS: readonly string[] = [
  ...NATIVE_OBF_EXTENSIONS,
  ...CONVERTIBLE_EXTENSIONS,
];

export const BOARD_FILE_PICKER_ACCEPT = [
  ...ALL_ACCEPTED_EXTENSIONS,
  'application/zip',
  'application/json',
].join(',');

export type BoardFileRoute =
  | { route: 'native-obf' }
  | {
      route: 'convert';
      format: ConvertibleFormat;
      displayName: string;
      experimental: boolean;
      requiresSqlite: boolean;
    }
  | { route: 'unsupported-encrypted-gridset' }
  | { route: 'unknown' };

export function detectBoardFileRoute(fileName: string): BoardFileRoute {
  const lower = fileName.trim().toLowerCase();
  if (!lower) return { route: 'unknown' };

  if (lower.endsWith('.gridsetx')) {
    return { route: 'unsupported-encrypted-gridset' };
  }

  // Keep .obz / .obf (including .obz.zip) strictly on the lossless native codec
  if (lower.endsWith('.obz') || lower.endsWith('.obf') || lower.endsWith('.obz.zip')) {
    return { route: 'native-obf' };
  }

  for (const spec of CONVERTIBLE_FORMAT_SPECS) {
    if (spec.extensions.some((ext) => lower.endsWith(ext))) {
      return {
        route: 'convert',
        format: spec.format,
        displayName: spec.displayName,
        experimental: spec.experimental,
        requiresSqlite: spec.requiresSqlite,
      };
    }
  }

  if (lower.endsWith('.zip')) {
    return { route: 'native-obf' };
  }

  return { route: 'unknown' };
}

export function isAcceptedBoardFileName(fileName: string): boolean {
  const route = detectBoardFileRoute(fileName);
  return route.route === 'native-obf' || route.route === 'convert' || route.route === 'unsupported-encrypted-gridset';
}

export interface MissingSymbolIssue {
  id: string;
  boardId: string;
  boardName: string;
  pageIndex: number;
  row: number;
  col: number;
  buttonId: string;
  label: string;
  symbolLibrary: string;
  symbolRef: string;
}

export interface UnmappedActionIssue {
  id: string;
  boardId: string;
  boardName: string;
  pageIndex: number;
  row: number;
  col: number;
  buttonId: string | null;
  label: string;
  actionName: string;
  skippedTile: boolean;
}

export interface ConversionStats {
  boardsImported: number;
  tilesImported: number;
  folderLinksResolved: number;
  embeddedImagesPreserved: number;
  missingSymbolsFlagged: number;
  unmappedActionsSkipped: number;
}

export interface ConversionReport {
  sourceFileName: string;
  sourceFormat: ConvertibleFormat;
  formatDisplayName: string;
  experimental: boolean;
  detectedLocale: string;
  convertedAtIso: string;
  stats: ConversionStats;
  missingSymbols: MissingSymbolIssue[];
  unmappedActions: UnmappedActionIssue[];
}

export interface ConversionResult {
  doc: ObzDocument;
  report: ConversionReport;
}
