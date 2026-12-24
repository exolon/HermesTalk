import type { CSSProperties } from 'react';
import { FolderOpen } from 'lucide-react';
import type { UiStrings } from '../i18n';
import { ARASAAC_SITE_URL } from '../media/arasaac';
import {
  resolveStarterSymbolPreviewUrl,
  resolveVirtualIconKey,
} from '../media/starterSymbols';
import type {
  CutoutPrintPage,
  FullBoardPrintPage,
  PrintOptions,
  PrintTileCell,
} from '../print/printLayout';
import { resolveTileVisualColors } from '../theme/fitzgerald';

interface PrintSheetProps {
  boardPages: FullBoardPrintPage[];
  cutoutPages: CutoutPrintPage[];
  options: PrintOptions;
  blobUrls: Record<string, string>;
  strings: UiStrings;
  className?: string;
}

function PrintTile({
  cell,
  blobUrls,
  inkSaver,
  cutout,
  strings,
}: {
  cell: PrintTileCell;
  blobUrls: Record<string, string>;
  inkSaver: boolean;
  cutout: boolean;
  strings: UiStrings;
}) {
  const colors = resolveTileVisualColors(cell.button);
  const imgPath = cell.imageDef?.path ?? null;
  const imgUrl = imgPath ? blobUrls[imgPath] ?? null : null;
  const virtualKey = resolveVirtualIconKey(cell.button, cell.imageDef);
  const previewUrl =
    !cell.isTextOnly && (imgUrl || resolveStarterSymbolPreviewUrl(virtualKey))
      ? imgUrl || resolveStarterSymbolPreviewUrl(virtualKey)
      : null;

  const style: CSSProperties = inkSaver
    ? {
        borderColor: '#1c1b18',
        borderTopColor: '#1c1b18',
      }
    : {
        borderColor: colors.lightBorder,
        borderTopColor: colors.lightAccent,
      };

  const labelText = cell.button.label?.trim() || strings.emptyTilePlaceholder;

  return (
    <div
      className={[
        'print-tile',
        cutout ? 'is-cutout' : '',
        !previewUrl ? 'is-text-only' : '',
        cell.isHidden ? 'is-hidden' : '',
        inkSaver ? 'is-ink-saver' : '',
      ]
        .filter(Boolean)
        .join(' ')}
      style={style}
    >
      {cell.isFolder && (
        <span className="print-folder-mark" aria-hidden="true">
          <FolderOpen size={11} />
        </span>
      )}
      {previewUrl && (
        <div className="print-tile-media">
          <img src={previewUrl} alt="" decoding="sync" loading="eager" />
        </div>
      )}
      <div className="print-tile-label">{labelText}</div>
    </div>
  );
}

function PrintFooter({ options, strings }: { options: PrintOptions; strings: UiStrings }) {
  if (!options.includeArasaacAttribution) return null;
  const logoSrc =
    options.colorMode === 'ink_saver'
      ? './attribution/logo_ARASAAC_black.png'
      : './attribution/logo_ARASAAC.png';

  return (
    <footer className="print-attribution-footer">
      <img
        src={logoSrc}
        alt={strings.aboutArasaacLogoAlt}
        className="print-arasaac-logo"
        decoding="sync"
        loading="eager"
      />
      <span>
        {strings.aboutArasaacCreditPrefix}
        {ARASAAC_SITE_URL}
        {strings.aboutArasaacCreditSuffix}
      </span>
    </footer>
  );
}

export function PrintSheet({
  boardPages,
  cutoutPages,
  options,
  blobUrls,
  strings,
  className,
}: PrintSheetProps) {
  const inkSaver = options.colorMode === 'ink_saver';
  const orientationClass = options.orientation === 'portrait' ? 'is-portrait' : 'is-landscape';

  if (options.mode === 'cutout') {
    return (
      <div className={className}>
        {cutoutPages.map((page) => {
          const gridStyle: CSSProperties = {
            gridTemplateColumns: `repeat(${page.columns}, minmax(0, 1fr))`,
            gridTemplateRows: `repeat(${page.rows}, minmax(0, 1fr))`,
          };
          return (
            <section
              key={page.key}
              className={`print-sheet ${orientationClass}${inkSaver ? ' is-ink-saver' : ''}`}
            >
              <header className="print-sheet-head">
                <strong>{strings.printCutoutBoardLabel}</strong>
                <span>
                  {page.pageIndex + 1} / {page.pageCount}
                </span>
              </header>
              <div className="print-cutout-grid" style={gridStyle}>
                {page.cards.map((card) => (
                  <div key={card.key} className="print-cutout-slot">
                    <PrintTile
                      cell={card}
                      blobUrls={blobUrls}
                      inkSaver={inkSaver}
                      cutout
                      strings={strings}
                    />
                  </div>
                ))}
              </div>
              <PrintFooter options={options} strings={strings} />
            </section>
          );
        })}
      </div>
    );
  }

  return (
    <div className={className}>
      {boardPages.map((page) => {
        const gridStyle: CSSProperties = {
          gridTemplateColumns: `repeat(${page.columns}, minmax(0, 1fr))`,
          gridTemplateRows: `repeat(${page.rows}, minmax(0, 1fr))`,
        };
        return (
          <section
            key={page.key}
            className={`print-sheet ${orientationClass}${inkSaver ? ' is-ink-saver' : ''}`}
          >
            <header className="print-sheet-head">
              <strong>{page.boardPath}</strong>
              {page.pageCount > 1 && (
                <span>
                  {strings.pageLabel(page.pageIndex + 1)} / {page.pageCount}
                </span>
              )}
            </header>

            <div className={`print-board-body${page.pinnedCore ? ' has-core' : ''}`}>
              {page.pinnedCore && (
                <div className="print-core-strip">
                  <div className="print-core-head">{page.pinnedCore.boardName}</div>
                  <div
                    className="print-core-grid"
                    style={{
                      gridTemplateColumns: `repeat(${page.pinnedCore.columns}, minmax(0, 1fr))`,
                      gridTemplateRows: `repeat(${page.pinnedCore.rows}, minmax(0, 1fr))`,
                    }}
                  >
                    {page.pinnedCore.cells.map((rowArr, r) =>
                      rowArr.map((cell, c) =>
                        cell ? (
                          <PrintTile
                            key={cell.key}
                            cell={cell}
                            blobUrls={blobUrls}
                            inkSaver={inkSaver}
                            cutout={false}
                            strings={strings}
                          />
                        ) : (
                          <div key={`core-empty-${r}-${c}`} className="print-empty-cell" />
                        ),
                      ),
                    )}
                  </div>
                </div>
              )}

              <div className="print-board-grid" style={gridStyle}>
                {page.cells.map((rowArr, r) =>
                  rowArr.map((cell, c) =>
                    cell ? (
                      <PrintTile
                        key={cell.key}
                        cell={cell}
                        blobUrls={blobUrls}
                        inkSaver={inkSaver}
                        cutout={false}
                        strings={strings}
                      />
                    ) : (
                      <div key={`empty-${r}-${c}`} className="print-empty-cell" />
                    ),
                  ),
                )}
              </div>
            </div>

            <PrintFooter options={options} strings={strings} />
          </section>
        );
      })}
    </div>
  );
}
