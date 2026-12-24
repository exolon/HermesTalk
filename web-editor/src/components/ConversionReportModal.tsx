import { useId, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  FileJson,
  FileText,
  ImageOff,
  Info,
  Sparkles,
} from 'lucide-react';
import type { ConversionReport } from '../converters/formatRouter';
import type { UiStrings } from '../i18n';
import { ModalDialog } from './ModalDialog';

export interface ConversionJumpTarget {
  boardId: string;
  pageIndex: number;
  row: number;
  col: number;
  buttonId: string | null;
}

interface ConversionReportModalProps {
  open: boolean;
  report: ConversionReport | null;
  strings: UiStrings;
  onClose: () => void;
  onJumpToTile: (target: ConversionJumpTarget) => void;
  onDownloadText: (report: ConversionReport) => void;
  onDownloadJson: (report: ConversionReport) => void;
}

type ReportTab = 'symbols' | 'actions';
const INITIAL_VISIBLE_ROWS = 150;

export function ConversionReportModal({
  open,
  report,
  strings,
  onClose,
  onJumpToTile,
  onDownloadText,
  onDownloadJson,
}: ConversionReportModalProps) {
  const titleId = useId();
  const [selectedTab, setSelectedTab] = useState<ReportTab | null>(null);
  const [visibleLimit, setVisibleLimit] = useState(INITIAL_VISIBLE_ROWS);

  if (!open || !report) return null;

  const defaultTab: ReportTab =
    report.missingSymbols.length > 0
      ? 'symbols'
      : report.unmappedActions.length > 0
        ? 'actions'
        : 'symbols';
  const activeTab: ReportTab = selectedTab ?? defaultTab;

  const resetAndClose = () => {
    setSelectedTab(null);
    setVisibleLimit(INITIAL_VISIBLE_ROWS);
    onClose();
  };

  const visibleSymbols = report.missingSymbols.slice(0, visibleLimit);
  const remainingSymbols = Math.max(0, report.missingSymbols.length - visibleSymbols.length);
  const visibleActions = report.unmappedActions.slice(0, visibleLimit);
  const remainingActions = Math.max(0, report.unmappedActions.length - visibleActions.length);

  return (
    <ModalDialog
      open={open}
      title={strings.conversionReportTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={resetAndClose}
      className="conversion-report-dialog"
      footer={
        <div className="file-info-foot">
          <div className="conversion-download-actions">
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => onDownloadText(report)}
            >
              <FileText size={13} aria-hidden="true" />
              <span>{strings.conversionDownloadTxtBtn}</span>
            </button>
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => onDownloadJson(report)}
            >
              <FileJson size={13} aria-hidden="true" />
              <span>{strings.conversionDownloadJsonBtn}</span>
            </button>
          </div>
          <button type="button" className="btn btn-primary btn-sm" onClick={resetAndClose}>
            {strings.closeBtn}
          </button>
        </div>
      }
    >
      <div className="conversion-meta-header">
        <div className="conversion-meta-row">
          <strong className="conversion-filename">{report.sourceFileName}</strong>
          <span className="conversion-format-pill">{report.formatDisplayName}</span>
          {report.experimental && (
            <span className="conversion-experimental-pill">
              {strings.conversionExperimentalBadge}
            </span>
          )}
        </div>
        <p className="field-hint" style={{ margin: 0 }}>
          {report.experimental ? strings.conversionExperimentalNote : strings.conversionTestedNote}
        </p>
      </div>

      {report.stats.missingSymbolsFlagged > 0 && (
        <div className="conversion-f50-callout">
          <Info size={15} aria-hidden="true" className="conversion-f50-icon" />
          <div className="conversion-f50-text">
            <strong>{strings.conversionF50CalloutTitle}</strong>
            <p>{strings.conversionF50CalloutBody}</p>
          </div>
        </div>
      )}

      <dl className="info-stats-grid conversion-stats-grid">
        <div className="info-stat">
          <dt>{strings.conversionStatBoards}</dt>
          <dd>{report.stats.boardsImported}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.conversionStatTiles}</dt>
          <dd>{report.stats.tilesImported}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.conversionStatImages}</dt>
          <dd>{report.stats.embeddedImagesPreserved}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.conversionStatMissingSymbols}</dt>
          <dd>{report.stats.missingSymbolsFlagged}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.conversionStatUnmappedActions}</dt>
          <dd>{report.stats.unmappedActionsSkipped}</dd>
        </div>
      </dl>

      {report.missingSymbols.length === 0 && report.unmappedActions.length === 0 ? (
        <div className="conversion-clean-notice" role="status">
          <Sparkles size={15} aria-hidden="true" />
          <span>{strings.conversionNoIssuesNotice}</span>
        </div>
      ) : (
        <div className="conversion-issues-section">
          <div className="conversion-issues-head">
            <div className="segmented" role="group" aria-label={strings.conversionFilterGroupAria}>
              <button
                type="button"
                className="segmented-btn"
                aria-pressed={activeTab === 'symbols'}
                onClick={() => {
                  setSelectedTab('symbols');
                  setVisibleLimit(INITIAL_VISIBLE_ROWS);
                }}
              >
                <ImageOff size={13} aria-hidden="true" />
                <span>
                  {strings.conversionTabMissingSymbols} ({report.missingSymbols.length})
                </span>
              </button>
              <button
                type="button"
                className="segmented-btn"
                aria-pressed={activeTab === 'actions'}
                onClick={() => {
                  setSelectedTab('actions');
                  setVisibleLimit(INITIAL_VISIBLE_ROWS);
                }}
              >
                <AlertTriangle size={13} aria-hidden="true" />
                <span>
                  {strings.conversionTabUnmappedActions} ({report.unmappedActions.length})
                </span>
              </button>
            </div>
            <p className="field-hint" style={{ margin: 0 }}>
              {activeTab === 'symbols'
                ? strings.conversionMissingSymbolsHint
                : strings.conversionUnmappedActionsHint}
            </p>
          </div>

          {activeTab === 'symbols' ? (
            report.missingSymbols.length === 0 ? (
              <p className="field-hint">{strings.conversionEmptyCategoryNotice}</p>
            ) : (
              <ul className="conversion-issue-list" role="list">
                {visibleSymbols.map((item) => (
                  <li key={item.id} className="conversion-issue-row">
                    <div className="conversion-issue-main">
                      <span className="conversion-issue-label">{item.label}</span>
                      <span className="conversion-issue-sub">
                        {item.boardName} · {strings.conversionCellCoord(item.row + 1, item.col + 1)}
                      </span>
                    </div>
                    <span className="conversion-issue-tag">{item.symbolLibrary}</span>
                    <button
                      type="button"
                      className="btn btn-sm conversion-jump-btn"
                      aria-label={strings.conversionJumpAria(item.label, item.boardName)}
                      onClick={() => {
                        setSelectedTab(null);
                        setVisibleLimit(INITIAL_VISIBLE_ROWS);
                        onJumpToTile({
                          boardId: item.boardId,
                          pageIndex: item.pageIndex,
                          row: item.row,
                          col: item.col,
                          buttonId: item.buttonId,
                        });
                      }}
                    >
                      <span>{strings.conversionJumpBtn}</span>
                      <ArrowUpRight size={13} aria-hidden="true" />
                    </button>
                  </li>
                ))}
                {remainingSymbols > 0 && (
                  <li>
                    <button
                      type="button"
                      className="btn btn-sm"
                      style={{ width: '100%' }}
                      onClick={() => setVisibleLimit((n) => n + INITIAL_VISIBLE_ROWS)}
                    >
                      {strings.conversionShowMoreBtn(remainingSymbols)}
                    </button>
                  </li>
                )}
              </ul>
            )
          ) : report.unmappedActions.length === 0 ? (
            <p className="field-hint">{strings.conversionEmptyCategoryNotice}</p>
          ) : (
            <ul className="conversion-issue-list" role="list">
              {visibleActions.map((item) => (
                <li key={item.id} className="conversion-issue-row">
                  <div className="conversion-issue-main">
                    <span className="conversion-issue-label">{item.label}</span>
                    <span className="conversion-issue-sub">
                      {item.boardName} · {strings.conversionCellCoord(item.row + 1, item.col + 1)}
                    </span>
                  </div>
                  <span className="conversion-issue-tag">{item.actionName}</span>
                  <button
                    type="button"
                    className="btn btn-sm conversion-jump-btn"
                    aria-label={strings.conversionJumpAria(item.label, item.boardName)}
                    onClick={() => {
                      setSelectedTab(null);
                      setVisibleLimit(INITIAL_VISIBLE_ROWS);
                      onJumpToTile({
                        boardId: item.boardId,
                        pageIndex: item.pageIndex,
                        row: item.row,
                        col: item.col,
                        buttonId: item.buttonId,
                      });
                    }}
                  >
                    <span>{strings.conversionJumpBtn}</span>
                    <ArrowUpRight size={13} aria-hidden="true" />
                  </button>
                </li>
              ))}
              {remainingActions > 0 && (
                <li>
                  <button
                    type="button"
                    className="btn btn-sm"
                    style={{ width: '100%' }}
                    onClick={() => setVisibleLimit((n) => n + INITIAL_VISIBLE_ROWS)}
                  >
                    {strings.conversionShowMoreBtn(remainingActions)}
                  </button>
                </li>
              )}
            </ul>
          )}
        </div>
      )}
    </ModalDialog>
  );
}
