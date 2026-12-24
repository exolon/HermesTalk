import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Printer } from 'lucide-react';
import type { ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import {
  DEFAULT_PRINT_OPTIONS,
  hasArasaacSymbols,
  hasUntaggedCustomImages,
  planCutoutPages,
  planFullBoardPages,
  type PrintOptions,
} from '../print/printLayout';
import type { FolderTreeResult } from '../state/folderTree';
import { ModalDialog } from './ModalDialog';
import { PrintSheet } from './PrintSheet';

interface PrintModalProps {
  open: boolean;
  doc: ObzDocument | null;
  folderTree: FolderTreeResult | null;
  activeBoardId: string | null;
  activePageIndex: number;
  blobUrls: Record<string, string>;
  strings: UiStrings;
  onClose: () => void;
}

const PAGE_STYLE_ID = 'hermestalk-print-page-rule';

function syncDynamicPageRule(orientation: 'landscape' | 'portrait'): void {
  let styleEl = document.getElementById(PAGE_STYLE_ID) as HTMLStyleElement | null;
  if (!styleEl) {
    styleEl = document.createElement('style');
    styleEl.id = PAGE_STYLE_ID;
    document.head.appendChild(styleEl);
  }
  styleEl.textContent = `@media print { @page { size: A4 ${orientation}; margin: 8mm; } }`;
}

function waitForImagesReady(container: HTMLElement | null): Promise<void> {
  if (!container) return Promise.resolve();
  const images = Array.from(container.querySelectorAll('img'));
  if (images.length === 0) return Promise.resolve();

  return Promise.all(
    images.map(
      (img) =>
        new Promise<void>((resolve) => {
          if (img.complete && img.naturalWidth > 0) {
            if (typeof img.decode === 'function') {
              img.decode().catch(() => undefined).finally(resolve);
            } else {
              resolve();
            }
            return;
          }
          const timer = window.setTimeout(resolve, 4000);
          const done = () => {
            window.clearTimeout(timer);
            resolve();
          };
          img.addEventListener('load', done, { once: true });
          img.addEventListener('error', done, { once: true });
        }),
    ),
  ).then(() => undefined);
}

export function PrintModal({
  open,
  doc,
  folderTree,
  activeBoardId,
  activePageIndex,
  blobUrls,
  strings,
  onClose,
}: PrintModalProps) {
  const titleId = useId();
  const [options, setOptions] = useState<PrintOptions>(DEFAULT_PRINT_OPTIONS);
  const [manualAttributionOverride, setManualAttributionOverride] = useState<boolean | null>(null);
  const [preparing, setPreparing] = useState(false);
  const printRootRef = useRef<HTMLDivElement | null>(null);

  const labels = useMemo(
    () => ({
      homeLabel: strings.homeBoardLabel,
      coreLabel: strings.coreWordsLabel,
    }),
    [strings.homeBoardLabel, strings.coreWordsLabel],
  );

  const planned = useMemo(() => {
    if (!open || !doc || !folderTree || !activeBoardId) {
      return { boardPages: [], cutoutPages: [], totalCards: 0 };
    }
    if (options.mode === 'cutout') {
      const { pages, totalCards } = planCutoutPages(
        doc,
        folderTree,
        activeBoardId,
        activePageIndex,
        options,
        labels,
      );
      return { boardPages: [], cutoutPages: pages, totalCards };
    }
    const boardPages = planFullBoardPages(
      doc,
      folderTree,
      activeBoardId,
      activePageIndex,
      options,
      labels,
    );
    return { boardPages, cutoutPages: [], totalCards: 0 };
  }, [open, doc, folderTree, activeBoardId, activePageIndex, options, labels]);

  useEffect(() => {
    if (!open) return;
    syncDynamicPageRule(options.orientation);
  }, [open, options.orientation]);

  useEffect(() => {
    return () => {
      document.getElementById(PAGE_STYLE_ID)?.remove();
    };
  }, []);

  const handleClose = () => {
    setManualAttributionOverride(null);
    onClose();
  };

  if (!open || !doc || !folderTree || !activeBoardId) return null;

  const detectedArasaac = hasArasaacSymbols(planned);
  const showUntaggedHint = !detectedArasaac && hasUntaggedCustomImages(planned);
  const effectiveOptions: PrintOptions = {
    ...options,
    includeArasaacAttribution: manualAttributionOverride ?? detectedArasaac,
  };

  const hasPinnedCore = Object.values(doc.boardsById).some(
    (b) => Boolean(b.ext_hermes_pinned_core_board_id),
  );
  const totalPages =
    options.mode === 'cutout' ? planned.cutoutPages.length : planned.boardPages.length;
  const isEmpty = totalPages === 0;

  const previewBoardPages = planned.boardPages.slice(0, 1);
  const previewCutoutPages = planned.cutoutPages.slice(0, 1);

  const handlePrint = async () => {
    if (isEmpty || preparing) return;
    setPreparing(true);
    syncDynamicPageRule(options.orientation);
    try {
      await waitForImagesReady(printRootRef.current);
      await new Promise<void>((resolve) =>
        window.requestAnimationFrame(() => window.requestAnimationFrame(() => resolve())),
      );
      window.print();
    } finally {
      setPreparing(false);
    }
  };

  const summaryText =
    options.mode === 'cutout'
      ? strings.printCutoutCountSummary(planned.totalCards, totalPages)
      : strings.printPageCountSummary(totalPages);

  return (
    <>
      <ModalDialog
        open={open}
        title={strings.printModalTitle}
        titleId={titleId}
        closeLabel={strings.closeBtn}
        onClose={handleClose}
        className="print-dialog"
        footer={
          <div className="file-info-foot">
            <span className="field-hint">{summaryText}</span>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="button" className="btn" onClick={handleClose}>
                {strings.cancelBtn}
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={isEmpty || preparing}
                onClick={() => void handlePrint()}
              >
                <Printer size={14} aria-hidden="true" />
                {preparing ? strings.printPreparingBtn : strings.printActionBtn}
              </button>
            </div>
          </div>
        }
      >
        <div className="print-modal-layout">
          <div className="print-options-col">
            <div className="field">
              <span className="field-label">{strings.printModeLabel}</span>
              <div className="segmented print-seg-full" role="group" aria-label={strings.printModeLabel}>
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.mode === 'board'}
                  onClick={() => setOptions((prev) => ({ ...prev, mode: 'board' }))}
                >
                  {strings.printModeBoard}
                </button>
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.mode === 'cutout'}
                  onClick={() => setOptions((prev) => ({ ...prev, mode: 'cutout' }))}
                >
                  {strings.printModeCutout}
                </button>
              </div>
            </div>

            <div className="field">
              <label htmlFor="print-scope-select" className="field-label">
                {strings.printScopeLabel}
              </label>
              <select
                id="print-scope-select"
                className="select-input"
                value={options.scope}
                onChange={(e) =>
                  setOptions((prev) => ({
                    ...prev,
                    scope: e.target.value as PrintOptions['scope'],
                  }))
                }
              >
                <option value="active_page">{strings.printScopeActivePage}</option>
                <option value="active_board">{strings.printScopeActiveBoard}</option>
                <option value="all_boards">{strings.printScopeAllBoards}</option>
              </select>
            </div>

            <div className="field">
              <span className="field-label">{strings.printOrientationLabel}</span>
              <div
                className="segmented print-seg-full"
                role="group"
                aria-label={strings.printOrientationLabel}
              >
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.orientation === 'landscape'}
                  onClick={() => setOptions((prev) => ({ ...prev, orientation: 'landscape' }))}
                >
                  {strings.printOrientationLandscape}
                </button>
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.orientation === 'portrait'}
                  onClick={() => setOptions((prev) => ({ ...prev, orientation: 'portrait' }))}
                >
                  {strings.printOrientationPortrait}
                </button>
              </div>
            </div>

            {options.mode === 'cutout' && (
              <div className="field">
                <span className="field-label">{strings.printDensityLabel}</span>
                <div
                  className="segmented print-seg-full"
                  role="group"
                  aria-label={strings.printDensityLabel}
                >
                  <button
                    type="button"
                    className="segmented-btn"
                    aria-pressed={options.cutoutDensity === 12}
                    onClick={() => setOptions((prev) => ({ ...prev, cutoutDensity: 12 }))}
                  >
                    {strings.printDensity12}
                  </button>
                  <button
                    type="button"
                    className="segmented-btn"
                    aria-pressed={options.cutoutDensity === 24}
                    onClick={() => setOptions((prev) => ({ ...prev, cutoutDensity: 24 }))}
                  >
                    {strings.printDensity24}
                  </button>
                </div>
              </div>
            )}

            <div className="field">
              <span className="field-label">{strings.printColorModeLabel}</span>
              <div
                className="segmented print-seg-full"
                role="group"
                aria-label={strings.printColorModeLabel}
              >
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.colorMode === 'color'}
                  onClick={() => setOptions((prev) => ({ ...prev, colorMode: 'color' }))}
                >
                  {strings.printColorModeColor}
                </button>
                <button
                  type="button"
                  className="segmented-btn"
                  aria-pressed={options.colorMode === 'ink_saver'}
                  onClick={() => setOptions((prev) => ({ ...prev, colorMode: 'ink_saver' }))}
                >
                  {strings.printColorModeInkSaver}
                </button>
              </div>
            </div>

            <div className="field" style={{ gap: 8 }}>
              <label className="checkbox-row">
                <input
                  type="checkbox"
                  checked={options.excludeHidden}
                  onChange={(e) =>
                    setOptions((prev) => ({ ...prev, excludeHidden: e.target.checked }))
                  }
                />
                <span>{strings.printExcludeHiddenLabel}</span>
              </label>

              {options.mode === 'board' && hasPinnedCore && (
                <label className="checkbox-row">
                  <input
                    type="checkbox"
                    checked={options.includePinnedCore}
                    onChange={(e) =>
                      setOptions((prev) => ({ ...prev, includePinnedCore: e.target.checked }))
                    }
                  />
                  <span>{strings.printIncludePinnedCoreLabel}</span>
                </label>
              )}

              <label className="checkbox-row">
                <input
                  type="checkbox"
                  checked={effectiveOptions.includeArasaacAttribution}
                  onChange={(e) => {
                    const checked = e.target.checked;
                    setManualAttributionOverride(checked);
                    setOptions((prev) => ({
                      ...prev,
                      includeArasaacAttribution: checked,
                    }));
                  }}
                />
                <span>{strings.printIncludeAttributionLabel}</span>
              </label>

              {showUntaggedHint && (
                <p className="field-hint print-attribution-hint">
                  {strings.printNoTaggedArasaacHint}
                </p>
              )}
            </div>
          </div>

          <div className="print-preview-col">
            {isEmpty ? (
              <div className="print-preview-empty">{strings.printEmptyNotice}</div>
            ) : (
              <div className="print-preview-paper-wrap">
                <PrintSheet
                  boardPages={previewBoardPages}
                  cutoutPages={previewCutoutPages}
                  options={effectiveOptions}
                  blobUrls={blobUrls}
                  strings={strings}
                  className="print-preview-sheets"
                />
              </div>
            )}
          </div>
        </div>
      </ModalDialog>

      {createPortal(
        <div ref={printRootRef} className="print-root" aria-hidden="true">
          <PrintSheet
            boardPages={planned.boardPages}
            cutoutPages={planned.cutoutPages}
            options={effectiveOptions}
            blobUrls={blobUrls}
            strings={strings}
          />
        </div>,
        document.body,
      )}
    </>
  );
}
