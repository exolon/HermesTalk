import { useEffect, useRef, useState } from 'react';
import {
  ArrowLeftRight,
  ChevronDown,
  ChevronRight,
  Cloud,
  CloudOff,
  Copy,
  Download,
  Eye,
  EyeOff,
  FileCode2,
  History,
  Moon,
  MoveHorizontal,
  Paintbrush,
  Printer,
  Redo2,
  Search,
  Sun,
  Undo2,
} from 'lucide-react';
import type { UiLocale, UiStrings } from '../i18n';
import type { DragReorderMode } from '../state/gridOps';
import type { PaintBrush } from '../state/workspaceReducer';
import { FITZGERALD_PRESETS } from '../theme/fitzgerald';

interface TopBarProps {
  hasDoc: boolean;
  boardsetTitle: string;
  activeBoardName: string;
  isRootBoard: boolean;
  saveStatusText: string;
  dragMode: DragReorderMode;
  paintBrush: PaintBrush | null;
  canUndo: boolean;
  canRedo: boolean;
  locale: UiLocale;
  strings: UiStrings;
  onRenameBoardset: (title: string) => void;
  onSelectHomeBoard: () => void;
  onSetDragMode: (mode: DragReorderMode) => void;
  onSetPaintBrush: (brush: PaintBrush | null) => void;
  onUndo: () => void;
  onRedo: () => void;
  onExportObz: () => void;
  onExportObf: () => void;
  onOpenPrint: () => void;
  onOpenSearch: () => void;
  onOpenVersionHistory: () => void;
  onToggleLocale: (next: UiLocale) => void;
  onToggleColorScheme: () => void;
  driveEnabled?: boolean;
  driveBusy?: boolean;
  hasDriveLink?: boolean;
  canDisconnectDrive?: boolean;
  onSaveToDrive?: () => void;
  onSaveCopyToDrive?: () => void;
  onDisconnectDrive?: () => void;
}

export function TopBar({
  hasDoc,
  boardsetTitle,
  activeBoardName,
  isRootBoard,
  saveStatusText,
  dragMode,
  paintBrush,
  canUndo,
  canRedo,
  locale,
  strings,
  onRenameBoardset,
  onSelectHomeBoard,
  onSetDragMode,
  onSetPaintBrush,
  onUndo,
  onRedo,
  onExportObz,
  onExportObf,
  onOpenPrint,
  onOpenSearch,
  onOpenVersionHistory,
  onToggleLocale,
  onToggleColorScheme,
  driveEnabled = false,
  driveBusy = false,
  hasDriveLink = false,
  canDisconnectDrive = false,
  onSaveToDrive,
  onSaveCopyToDrive,
  onDisconnectDrive,
}: TopBarProps) {
  const [editingTitle, setEditingTitle] = useState<string | null>(null);
  const [paintOpen, setPaintOpen] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);
  const paintWrapRef = useRef<HTMLDivElement | null>(null);
  const exportWrapRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!paintOpen && !exportOpen) return;
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node | null;
      if (paintOpen && paintWrapRef.current && target && !paintWrapRef.current.contains(target)) {
        setPaintOpen(false);
      }
      if (exportOpen && exportWrapRef.current && target && !exportWrapRef.current.contains(target)) {
        setExportOpen(false);
      }
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setPaintOpen(false);
        setExportOpen(false);
      }
    };
    window.addEventListener('pointerdown', onPointerDown);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('pointerdown', onPointerDown);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [paintOpen, exportOpen]);

  const commitTitle = () => {
    if (editingTitle === null) return;
    const trimmed = editingTitle.trim();
    setEditingTitle(null);
    if (trimmed && trimmed !== boardsetTitle) {
      onRenameBoardset(trimmed);
    }
  };

  return (
    <header className="topbar">
      <div className="topbar-left">
        <button
          type="button"
          className="brand-mark"
          onClick={hasDoc ? onSelectHomeBoard : undefined}
          aria-label={strings.brandName}
        >
          <img
            src="./hermestalk-icon.png"
            alt=""
            width={22}
            height={22}
            className="brand-app-icon"
          />
          <span>{strings.brandName}</span>
        </button>

        {hasDoc && (
          <>
            <span className="topbar-divider" aria-hidden="true" />
            <input
              type="text"
              className="title-input"
              aria-label={strings.boardsetTitleLabel}
              value={editingTitle ?? boardsetTitle}
              onFocus={() => setEditingTitle(boardsetTitle)}
              onChange={(e) => setEditingTitle(e.target.value)}
              onBlur={commitTitle}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  if (e.nativeEvent.isComposing || e.keyCode === 229) return;
                  e.preventDefault();
                  commitTitle();
                  e.currentTarget.blur();
                } else if (e.key === 'Escape') {
                  setEditingTitle(null);
                  e.currentTarget.blur();
                }
              }}
            />
            {saveStatusText && <span className="save-status">{saveStatusText}</span>}
          </>
        )}
      </div>

      {hasDoc && (
        <div className="topbar-center">
          {!isRootBoard && (
            <nav className="breadcrumb" aria-label="Breadcrumb">
              <button type="button" className="breadcrumb-link" onClick={onSelectHomeBoard}>
                {strings.homeBoardLabel}
              </button>
              <ChevronRight size={13} aria-hidden="true" />
              <span className="breadcrumb-current">{activeBoardName}</span>
            </nav>
          )}

          <div className="segmented" role="group" aria-label={strings.modeGroupLabel}>
            <button
              type="button"
              className="segmented-btn"
              aria-pressed={dragMode === 'swap'}
              onClick={() => onSetDragMode('swap')}
            >
              <ArrowLeftRight size={13} aria-hidden="true" />
              {strings.modeSwap}
            </button>
            <button
              type="button"
              className="segmented-btn"
              aria-pressed={dragMode === 'shift'}
              onClick={() => onSetDragMode('shift')}
            >
              <MoveHorizontal size={13} aria-hidden="true" />
              {strings.modeShift}
            </button>
          </div>

          <div className="popover-anchor" ref={paintWrapRef}>
            <button
              type="button"
              className={`icon-btn${paintBrush ? ' is-active' : ''}`}
              aria-expanded={paintOpen}
              onClick={() => setPaintOpen((open) => !open)}
            >
              <Paintbrush size={14} aria-hidden="true" />
              <span>{strings.paintBrushBtn}</span>
            </button>

            {paintOpen && (
              <div className="dropdown-panel align-left" style={{ minWidth: 248, padding: 10 }}>
                <div className="field" style={{ gap: 8 }}>
                  <span className="field-label">{strings.paintBrushTitle}</span>
                  <div className="swatch-grid">
                    {FITZGERALD_PRESETS.map((preset) => {
                      const active =
                        paintBrush?.kind === 'style' && paintBrush.styleId === preset.styleId;
                      return (
                        <button
                          key={preset.styleId ?? 'default'}
                          type="button"
                          className="swatch-btn"
                          aria-pressed={active}
                          onClick={() => {
                            onSetPaintBrush({ kind: 'style', styleId: preset.styleId });
                            setPaintOpen(false);
                          }}
                        >
                          <span
                            className="swatch-dot"
                            style={{ backgroundColor: preset.lightAccent }}
                            aria-hidden="true"
                          />
                          <span>{strings[preset.labelKey]}</span>
                        </button>
                      );
                    })}
                  </div>
                  <div className="field-row-2">
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => {
                        onSetPaintBrush({ kind: 'visibility', visibility: 'hidden_slot' });
                        setPaintOpen(false);
                      }}
                    >
                      <EyeOff size={13} aria-hidden="true" />
                      {strings.paintHide}
                    </button>
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => {
                        onSetPaintBrush({ kind: 'visibility', visibility: 'visible' });
                        setPaintOpen(false);
                      }}
                    >
                      <Eye size={13} aria-hidden="true" />
                      {strings.paintShow}
                    </button>
                  </div>
                  {paintBrush && (
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => {
                        onSetPaintBrush(null);
                        setPaintOpen(false);
                      }}
                    >
                      {strings.paintBrushClear}
                    </button>
                  )}
                </div>
              </div>
            )}
          </div>

          <div className="history-btn-group">
            <button
              type="button"
              className="history-btn"
              disabled={!canUndo}
              title={strings.undoTooltip}
              aria-label={strings.undoTooltip}
              onClick={onUndo}
            >
              <Undo2 size={16} aria-hidden="true" />
            </button>
            <button
              type="button"
              className="history-btn"
              disabled={!canRedo}
              title={strings.redoTooltip}
              aria-label={strings.redoTooltip}
              onClick={onRedo}
            >
              <Redo2 size={16} aria-hidden="true" />
            </button>
            <button
              type="button"
              className="history-btn"
              title={strings.versionHistoryBtn}
              aria-label={strings.versionHistoryBtn}
              onClick={onOpenVersionHistory}
            >
              <History size={16} aria-hidden="true" />
            </button>
          </div>
        </div>
      )}

      <div className="topbar-right">
        {hasDoc && (
          <button
            type="button"
            className="icon-btn search-trigger-btn"
            aria-label={`${strings.globalSearchBtn} (${strings.globalSearchShortcut})`}
            onClick={onOpenSearch}
          >
            <Search size={14} aria-hidden="true" />
            <span>{strings.globalSearchBtn}</span>
            <kbd className="search-shortcut-kbd" aria-hidden="true">
              {strings.globalSearchShortcut}
            </kbd>
          </button>
        )}

        {hasDoc && (
          <div className="popover-anchor" ref={exportWrapRef}>
            {driveEnabled && hasDriveLink && onSaveToDrive ? (
              <button
                type="button"
                className="btn btn-primary btn-sm"
                style={{ borderTopRightRadius: 0, borderBottomRightRadius: 0 }}
                disabled={driveBusy}
                onClick={onSaveToDrive}
              >
                <Cloud size={14} aria-hidden="true" />
                {strings.driveSaveShortBtn}
              </button>
            ) : (
              <button
                type="button"
                className="btn btn-primary btn-sm"
                style={{ borderTopRightRadius: 0, borderBottomRightRadius: 0 }}
                onClick={onExportObz}
              >
                <Download size={14} aria-hidden="true" />
                {strings.exportObzBtn}
              </button>
            )}
            <button
              type="button"
              className="btn btn-primary btn-sm"
              style={{
                borderTopLeftRadius: 0,
                borderBottomLeftRadius: 0,
                borderLeft: '1px solid rgba(255,255,255,0.28)',
                padding: '0 7px',
              }}
              aria-label={strings.exportMenuLabel}
              aria-expanded={exportOpen}
              onClick={() => setExportOpen((o) => !o)}
            >
              <ChevronDown size={14} aria-hidden="true" />
            </button>

            {exportOpen && (
              <div className="dropdown-panel">
                {driveEnabled && hasDriveLink && (
                  <button
                    type="button"
                    className="dropdown-item"
                    onClick={() => {
                      setExportOpen(false);
                      onExportObz();
                    }}
                  >
                    <Download size={14} aria-hidden="true" />
                    <span>{strings.exportObzBtn}</span>
                  </button>
                )}
                <button
                  type="button"
                  className="dropdown-item"
                  onClick={() => {
                    setExportOpen(false);
                    onExportObf();
                  }}
                >
                  <FileCode2 size={14} aria-hidden="true" />
                  <span>{strings.exportObfBtn}</span>
                </button>
                <button
                  type="button"
                  className="dropdown-item"
                  onClick={() => {
                    setExportOpen(false);
                    onOpenPrint();
                  }}
                >
                  <Printer size={14} aria-hidden="true" />
                  <span>{strings.printPdfBtn}</span>
                </button>
                {driveEnabled && onSaveToDrive && (
                  <>
                    <hr className="inspector-divider" style={{ margin: '4px 0' }} />
                    {!hasDriveLink && (
                      <button
                        type="button"
                        className="dropdown-item"
                        disabled={driveBusy}
                        onClick={() => {
                          setExportOpen(false);
                          onSaveToDrive();
                        }}
                      >
                        <Cloud size={14} aria-hidden="true" />
                        <span>{strings.driveSaveBtn}</span>
                      </button>
                    )}
                    {hasDriveLink && onSaveCopyToDrive && (
                      <button
                        type="button"
                        className="dropdown-item"
                        disabled={driveBusy}
                        onClick={() => {
                          setExportOpen(false);
                          onSaveCopyToDrive();
                        }}
                      >
                        <Copy size={14} aria-hidden="true" />
                        <span>{strings.driveSaveCopyBtn}</span>
                      </button>
                    )}
                    {canDisconnectDrive && onDisconnectDrive && (
                      <button
                        type="button"
                        className="dropdown-item"
                        disabled={driveBusy}
                        onClick={() => {
                          setExportOpen(false);
                          onDisconnectDrive();
                        }}
                      >
                        <CloudOff size={14} aria-hidden="true" />
                        <span>{strings.driveDisconnectBtn}</span>
                      </button>
                    )}
                    <p className="dropdown-note">{strings.driveVersionsMenuNote}</p>
                  </>
                )}
              </div>
            )}
          </div>
        )}

        <div className="segmented" role="group" aria-label={strings.languageLabel}>
          <button
            type="button"
            className="segmented-btn"
            aria-pressed={locale === 'el'}
            onClick={() => onToggleLocale('el')}
          >
            ΕΛ
          </button>
          <button
            type="button"
            className="segmented-btn"
            aria-pressed={locale === 'en'}
            onClick={() => onToggleLocale('en')}
          >
            EN
          </button>
        </div>

        <button
          type="button"
          className="icon-btn"
          onClick={onToggleColorScheme}
          aria-label={`${strings.switchToLight} / ${strings.switchToDark}`}
        >
          <span className="theme-icon-sun" aria-hidden="true">
            <Sun size={15} />
          </span>
          <span className="theme-icon-moon" aria-hidden="true">
            <Moon size={15} />
          </span>
        </button>
      </div>
    </header>
  );
}
