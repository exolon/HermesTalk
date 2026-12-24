import { defaultBoardArchivePath, generateBoardId, generateButtonId } from '../codec/ids';
import type { ObfBoard, ObfButton, ObfImage, ObzDocument } from '../codec/types';
import { sha256Hex16 } from '../media/imagePipeline';
import { createDefaultStyleCatalog, FITZGERALD_STYLE_IDS } from '../theme/fitzgerald';
import {
  classifyUnmappedAction,
  decodeDataUrlBytes,
  detectProprietarySymbol,
  detectTreeLocale,
  extensionForMime,
  fallbackEncodeImageBytes,
  guessMimeFromPathOrMagic,
  normalizeArchiveEntryKey,
  normalizeExternalHexColor,
  resolveButtonCoords,
  resolveGridDimensions,
  type AacButtonLike,
  type AacTreeLike,
  type ConvertedBinaryImage,
} from './converterHelpers';
import type {
  ConversionReport,
  ConversionResult,
  ConvertibleFormat,
  MissingSymbolIssue,
  UnmappedActionIssue,
} from './formatRouter';

export type { AacButtonLike, AacPageLike, AacTreeLike, ConvertedBinaryImage } from './converterHelpers';

export type ImageBytesEncoder = (
  rawBytes: Uint8Array,
  mimeType: string,
  originalEntryPath: string,
) => Promise<ConvertedBinaryImage | null>;

export interface NormalizeAacOptions {
  sourceFileName: string;
  sourceFormat: ConvertibleFormat;
  formatDisplayName: string;
  experimental: boolean;
  /** Optional map of archive entry paths -> raw bytes for extracting embedded images. */
  archiveEntries?: Record<string, Uint8Array>;
  /** Optional browser image encoder (e.g. `encodeBlobAsTilePhoto`) to normalize into <=1024px WebP. */
  encodeImage?: ImageBytesEncoder;
}

async function resolveButtonRawImage(
  srcBtn: AacButtonLike,
  archiveLookup: Map<string, { path: string; bytes: Uint8Array }>,
): Promise<{ bytes: Uint8Array; mimeType: string; key: string; origPath: string } | null> {
  const resolvedKey = srcBtn.resolvedImageEntry
    ? normalizeArchiveEntryKey(srcBtn.resolvedImageEntry)
    : null;
  const archiveMatch = resolvedKey ? archiveLookup.get(resolvedKey) ?? null : null;
  if (archiveMatch) {
    return {
      bytes: archiveMatch.bytes,
      mimeType: guessMimeFromPathOrMagic(archiveMatch.path, archiveMatch.bytes),
      key: `zip:${archiveMatch.path}`,
      origPath: archiveMatch.path,
    };
  }
  if (typeof srcBtn.image === 'string' && srcBtn.image.startsWith('data:')) {
    const decoded = decodeDataUrlBytes(srcBtn.image);
    if (decoded) {
      const hash = await sha256Hex16(decoded.bytes);
      return {
        bytes: decoded.bytes,
        mimeType: decoded.mimeType,
        key: `data:${hash}`,
        origPath: `inline.${extensionForMime(decoded.mimeType)}`,
      };
    }
  }
  if (srcBtn.parameters?.imageData instanceof Uint8Array) {
    const bytes = srcBtn.parameters.imageData;
    const mimeType = guessMimeFromPathOrMagic('embedded.png', bytes);
    const hash = await sha256Hex16(bytes);
    return {
      bytes,
      mimeType,
      key: `param:${hash}`,
      origPath: `embedded.${extensionForMime(mimeType)}`,
    };
  }
  return null;
}

export async function normalizeAacTreeToObz(
  tree: AacTreeLike,
  options: NormalizeAacOptions,
): Promise<ConversionResult> {
  const pageEntries = Object.values(tree.pages ?? {});
  if (pageEntries.length === 0) {
    throw new Error('No pages were found in the imported board file.');
  }

  const locale = detectTreeLocale(tree);
  const archiveLookup = new Map<string, { path: string; bytes: Uint8Array }>();
  for (const [entryPath, bytes] of Object.entries(options.archiveEntries ?? {})) {
    archiveLookup.set(normalizeArchiveEntryKey(entryPath), { path: entryPath, bytes });
  }

  const pageIdMap = new Map<string, string>();
  const pageNameMap = new Map<string, string>();
  for (const page of pageEntries) {
    pageIdMap.set(page.id, generateBoardId());
    pageNameMap.set(page.id, page.name?.trim() || page.id);
  }

  const preferredRootOrigId =
    (tree.rootId && pageIdMap.has(tree.rootId) ? tree.rootId : null) ??
    (tree.metadata?.defaultHomePageId && pageIdMap.has(tree.metadata.defaultHomePageId)
      ? tree.metadata.defaultHomePageId
      : null) ??
    pageEntries[0]!.id;
  const rootBoardId = pageIdMap.get(preferredRootOrigId)!;

  const boardsById: Record<string, ObfBoard> = {};
  const boardPathsById: Record<string, string> = {};
  const binaryEntries: Record<string, Uint8Array> = {};
  const manifestImages: Record<string, string> = {};
  const encodedCache = new Map<string, ConvertedBinaryImage>();

  const missingSymbols: MissingSymbolIssue[] = [];
  const unmappedActions: UnmappedActionIssue[] = [];
  let tilesImported = 0;
  let folderLinksResolved = 0;
  let embeddedImagesPreserved = 0;

  const encodeImageOnce = async (
    cacheKey: string,
    rawBytes: Uint8Array,
    mimeType: string,
    originalPath: string,
  ): Promise<ConvertedBinaryImage | null> => {
    const cached = encodedCache.get(cacheKey);
    if (cached) return cached;
    let encoded = options.encodeImage
      ? await options.encodeImage(rawBytes, mimeType, originalPath)
      : null;
    if (!encoded) {
      if (mimeType === 'image/gif' || originalPath.toLowerCase().endsWith('.animatedgif')) {
        return null;
      }
      encoded = await fallbackEncodeImageBytes(rawBytes, mimeType);
    }
    encodedCache.set(cacheKey, encoded);
    binaryEntries[encoded.path] = encoded.bytes;
    return encoded;
  };

  for (const page of pageEntries) {
    const boardId = pageIdMap.get(page.id)!;
    const boardPath = defaultBoardArchivePath(boardId);
    const boardName = pageNameMap.get(page.id) || boardId;
    const { rows, columns } = resolveGridDimensions(page);
    const order: Array<Array<string | null>> = Array.from({ length: rows }, () =>
      Array.from({ length: columns }, () => null),
    );
    const occupied = new Set<string>();
    const buttons: ObfButton[] = [];
    const boardImages: ObfImage[] = [];
    const boardImgByPath = new Map<string, string>();

    for (const srcBtn of page.buttons ?? []) {
      const coords = resolveButtonCoords(page, srcBtn, occupied, rows, columns);
      if (!coords) continue;

      if (srcBtn.contentType === 'Workspace') {
        unmappedActions.push({
          id: `act_${boardId}_${coords.row}_${coords.col}`,
          boardId,
          boardName,
          pageIndex: 0,
          row: coords.row,
          col: coords.col,
          buttonId: null,
          label: srcBtn.label?.trim() || 'Workspace',
          actionName: 'Workspace (Message Bar)',
          skippedTile: true,
        });
        occupied.add(`${coords.row}:${coords.col}`);
        continue;
      }

      occupied.add(`${coords.row}:${coords.col}`);
      const buttonId = generateButtonId();

      const grid3TextParam = srcBtn.semanticAction?.platformData?.grid3?.parameters?.text;
      const rawLabel = (srcBtn.label ?? '').trim();
      const rawSpeakText = (
        srcBtn.semanticAction?.text ??
        (typeof grid3TextParam === 'string' ? grid3TextParam : undefined) ??
        srcBtn.message ??
        ''
      ).trim();
      const label = rawLabel || rawSpeakText;
      const vocalization = rawSpeakText.length > 0 && rawSpeakText !== label ? rawSpeakText : null;

      const rawTargetOrigId = srcBtn.targetPageId ?? srcBtn.semanticAction?.targetId ?? null;
      const mappedTargetId =
        rawTargetOrigId && pageIdMap.has(rawTargetOrigId) ? pageIdMap.get(rawTargetOrigId)! : null;
      const mappedTargetName =
        rawTargetOrigId && pageNameMap.has(rawTargetOrigId)
          ? pageNameMap.get(rawTargetOrigId)!
          : undefined;
      if (mappedTargetId) folderLinksResolved += 1;

      const unmappedAction = classifyUnmappedAction(srcBtn, mappedTargetId);
      if (unmappedAction) {
        unmappedActions.push({
          id: `act_${buttonId}`,
          boardId,
          boardName,
          pageIndex: 0,
          row: coords.row,
          col: coords.col,
          buttonId,
          label: label || unmappedAction,
          actionName: unmappedAction,
          skippedTile: false,
        });
      }

      let imageId: string | null = null;
      const rawImgPayload = await resolveButtonRawImage(srcBtn, archiveLookup);
      if (rawImgPayload) {
        const encoded = await encodeImageOnce(
          rawImgPayload.key,
          rawImgPayload.bytes,
          rawImgPayload.mimeType,
          rawImgPayload.origPath,
        );
        if (encoded) {
          let existingBoardImgId = boardImgByPath.get(encoded.path);
          if (!existingBoardImgId) {
            existingBoardImgId = `img_${buttonId}`;
            boardImgByPath.set(encoded.path, existingBoardImgId);
            boardImages.push({
              id: existingBoardImgId,
              path: encoded.path,
              content_type: encoded.contentType,
              width: encoded.width ?? null,
              height: encoded.height ?? null,
            });
            manifestImages[existingBoardImgId] = encoded.path;
          }
          imageId = existingBoardImgId;
          embeddedImagesPreserved += 1;
        }
      } else {
        const proprietary = detectProprietarySymbol(srcBtn);
        if (proprietary) {
          missingSymbols.push({
            id: `sym_${buttonId}`,
            boardId,
            boardName,
            pageIndex: 0,
            row: coords.row,
            col: coords.col,
            buttonId,
            label: label || proprietary.ref,
            symbolLibrary: proprietary.library,
            symbolRef: proprietary.ref,
          });
        }
      }

      const normBorder = normalizeExternalHexColor(srcBtn.style?.borderColor);
      const normBg = normalizeExternalHexColor(srcBtn.style?.backgroundColor);
      const accentColor =
        normBorder && normBorder !== '#FFFFFF' && normBorder !== '#000000'
          ? normBorder
          : normBg && normBg !== '#FFFFFF' && normBg !== '#F5F5F5'
            ? normBg
            : null;
      const isHidden =
        srcBtn.visibility === 'Hidden' ||
        srcBtn.visibility === 'Disabled' ||
        srcBtn.visibility === 'Empty';

      buttons.push({
        id: buttonId,
        label,
        vocalization,
        image_id: imageId,
        sound_id: null,
        load_board: mappedTargetId
          ? {
              id: mappedTargetId,
              path: defaultBoardArchivePath(mappedTargetId),
              name: mappedTargetName,
            }
          : null,
        background_color: mappedTargetId && !accentColor ? '#F0FDFA' : '#FFFFFF',
        border_color: accentColor ?? (mappedTargetId ? '#0F8B8D' : '#CBD5E1'),
        ext_hermes_style_id:
          mappedTargetId && !accentColor
            ? FITZGERALD_STYLE_IDS.FOLDER
            : accentColor
              ? FITZGERALD_STYLE_IDS.CUSTOM
              : null,
        ext_hermes_visibility: isHidden ? 'hidden_slot' : 'visible',
        ext_hermestalk_hidden: isHidden,
        ext_hermes_behavior: mappedTargetId ? { kind: 'folder' } : { kind: 'word' },
      });
      order[coords.row]![coords.col] = buttonId;
      tilesImported += 1;
    }

    boardsById[boardId] = {
      format: 'open-board-0.1',
      id: boardId,
      locale: page.locale?.trim() || locale,
      name: boardName,
      buttons,
      grid: { rows, columns, order },
      images: boardImages,
      sounds: [],
      ext_hermes_board_type: 'grid',
      ext_hermes_pinned_core_board_id: null,
      ext_hermes_paging_mode: 'vertical_snap',
      ext_hermes_page_rows: rows,
      ext_hermes_auto_return: 'inherit',
      ext_hermes_layout_geometry: { cell_gap_dp: 8, grid_padding_dp: 10 },
    };
    boardPathsById[boardId] = boardPath;
  }

  const nowIso = new Date().toISOString();
  const rootPath = boardPathsById[rootBoardId] ?? defaultBoardArchivePath(rootBoardId);
  const doc: ObzDocument = {
    sourceKind: 'obz',
    sourceFileName: `${options.sourceFileName.replace(/\.[^.]+$/, '')}.obz`,
    manifest: {
      format: 'open-board-manifest-0.1',
      root: rootPath,
      paths: { boards: { ...boardPathsById }, images: manifestImages, sounds: {} },
      ext_hermes_boardset: {
        schema_version: '0.1',
        revision: 1,
        updated_at: nowIso,
        device_id: 'web-editor-converter',
        default_locale: locale,
      },
    },
    hasManifestInSource: true,
    styles: createDefaultStyleCatalog(),
    hasStylesInSource: true,
    boardsById,
    boardPathsById,
    rootBoardId,
    binaryEntries,
  };

  const report: ConversionReport = {
    sourceFileName: options.sourceFileName,
    sourceFormat: options.sourceFormat,
    formatDisplayName: options.formatDisplayName,
    experimental: options.experimental,
    detectedLocale: locale,
    convertedAtIso: nowIso,
    stats: {
      boardsImported: pageEntries.length,
      tilesImported,
      folderLinksResolved,
      embeddedImagesPreserved,
      missingSymbolsFlagged: missingSymbols.length,
      unmappedActionsSkipped: unmappedActions.length,
    },
    missingSymbols,
    unmappedActions,
  };

  return { doc, report };
}
