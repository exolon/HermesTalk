import { useEffect, useId, useRef, useState } from 'react';
import {
  Crop,
  ImagePlus,
  Sparkles,
  Square,
  Trash2,
  Volume2,
  X,
} from 'lucide-react';
import { isButtonHidden } from '../codec/hiddenState';
import type {
  ObfAutoReturn,
  ObfBoard,
  ObfButton,
  ObfVisibility,
  ObzDocument,
} from '../codec/types';
import type { UiStrings } from '../i18n';
import type { EncodedTilePhoto } from '../media/imagePipeline';
import {
  resolveStarterSymbolPreviewUrl,
  resolveVirtualIconKey,
} from '../media/starterSymbols';
import { ArasaacSearchPanel } from './ArasaacSearchPanel';
import {
  flattenBoardsForMoveMenu,
  type FolderTreeResult,
} from '../state/folderTree';
import { normalizeGridMatrix } from '../state/gridOps';
import type { TilePatch } from '../state/workspaceReducer';
import {
  CUSTOM_COLOR_SWATCHES,
  FITZGERALD_PRESETS,
  FITZGERALD_STYLE_IDS,
  normalizeHexColor,
} from '../theme/fitzgerald';

interface InspectorProps {
  doc: ObzDocument;
  folderTree: FolderTreeResult;
  activeBoard: ObfBoard;
  selectedBoard: ObfBoard | null;
  selectedButton: ObfButton | null;
  selectedRow: number | null;
  selectedCol: number | null;
  blobUrls: Record<string, string>;
  strings: UiStrings;
  onClearSelection: () => void;
  onUpdateTile: (boardId: string, buttonId: string, patch: TilePatch) => void;
  onPickTileImage: (boardId: string, buttonId: string, file: Blob) => void;
  onApplyTileSymbol: (boardId: string, buttonId: string, encoded: EncodedTilePhoto) => void;
  onRemoveTileImage: (boardId: string, buttonId: string) => void;
  onCreateAndLinkFolder: (boardId: string, buttonId: string, name: string) => void;
  onMoveTileToBoard: (
    sourceBoardId: string,
    row: number,
    col: number,
    targetBoardId: string,
  ) => void;
  onDeleteTile: (boardId: string, row: number, col: number) => void;
  onUpdateBoardMeta: (
    boardId: string,
    patch: {
      name?: string;
      locale?: string;
      pageRows?: number | null;
      autoReturn?: ObfAutoReturn;
    },
  ) => void;
  onRequestResizeBoard: (boardId: string, rows: number, columns: number) => void;
}

function describePreservedAndroidAction(btn: ObfButton): string | null {
  const parts: string[] = [];
  if (btn.ext_hermes_tile_action && btn.ext_hermes_tile_action !== 'speak_text') {
    const payload = btn.ext_hermes_action_payload ? `: ${btn.ext_hermes_action_payload}` : '';
    parts.push(`${btn.ext_hermes_tile_action}${payload}`);
  }
  if (btn.ext_hermestalk_launch_package) {
    parts.push(btn.ext_hermestalk_launch_package);
  }
  if (typeof btn.ext_hermes_timer_seconds === 'number' && btn.ext_hermes_timer_seconds > 0) {
    parts.push(`${btn.ext_hermes_timer_seconds}s`);
  }
  return parts.length > 0 ? parts.join(' · ') : null;
}

export function Inspector({
  doc,
  folderTree,
  activeBoard,
  selectedBoard,
  selectedButton,
  selectedRow,
  selectedCol,
  blobUrls,
  strings,
  onClearSelection,
  onUpdateTile,
  onPickTileImage,
  onApplyTileSymbol,
  onRemoveTileImage,
  onCreateAndLinkFolder,
  onMoveTileToBoard,
  onDeleteTile,
  onUpdateBoardMeta,
  onRequestResizeBoard,
}: InspectorProps) {
  const imgInputRef = useRef<HTMLInputElement | null>(null);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [imgDropOver, setImgDropOver] = useState(false);
  const [playingButtonId, setPlayingButtonId] = useState<string | null>(null);

  const labelId = useId();
  const vocalId = useId();
  const folderSelectId = useId();
  const moveSelectId = useId();
  const stayCheckId = useId();
  const boardNameId = useId();
  const boardLocaleId = useId();
  const rowsId = useId();
  const colsId = useId();
  const pageRowsId = useId();
  const autoReturnId = useId();

  const activeGrid = normalizeGridMatrix(activeBoard);
  const boardSizeKey = `${activeBoard.id}:${activeGrid.rows}:${activeGrid.columns}`;
  const [sizeDraft, setSizeDraft] = useState<{ key: string; rows: number; cols: number } | null>(
    null,
  );
  const rowsDraft = sizeDraft?.key === boardSizeKey ? sizeDraft.rows : activeGrid.rows;
  const colsDraft = sizeDraft?.key === boardSizeKey ? sizeDraft.cols : activeGrid.columns;

  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current.currentTime = 0;
    }
  }, [selectedButton?.id]);

  // Tile Inspector
  if (selectedButton && selectedBoard && selectedRow !== null && selectedCol !== null) {
    const imgDef = selectedButton.image_id
      ? (selectedBoard.images ?? []).find((img) => img.id === selectedButton.image_id) ?? null
      : null;
    const imgPath = imgDef?.path ?? null;
    const imgUrl = imgPath ? blobUrls[imgPath] ?? null : null;
    const imgBytes = imgPath ? doc.binaryEntries[imgPath] ?? null : null;
    const virtualKey = resolveVirtualIconKey(selectedButton, imgDef);
    const previewUrl = imgUrl || resolveStarterSymbolPreviewUrl(virtualKey);

    const soundDef = selectedButton.sound_id
      ? (selectedBoard.sounds ?? []).find((s) => s.id === selectedButton.sound_id) ?? null
      : null;
    const soundUrl = soundDef?.path ? blobUrls[soundDef.path] ?? null : null;

    const currentVisibility: ObfVisibility = isButtonHidden(selectedButton)
      ? 'hidden_slot'
      : selectedButton.ext_hermes_visibility === 'text_only'
        ? 'text_only'
        : 'visible';
    const hasSavedImage = Boolean(selectedButton.image_id || virtualKey);

    const currentStyleId = selectedButton.ext_hermes_style_id ?? null;
    const preservedAction = describePreservedAndroidAction(selectedButton);
    const otherBoardOptions = flattenBoardsForMoveMenu(
      doc,
      folderTree,
      selectedBoard.id,
      strings.homeBoardLabel,
      strings.coreWordsLabel,
    );

    const handleFileSelect = (event: React.ChangeEvent<HTMLInputElement>) => {
      const file = event.target.files?.[0];
      if (file) {
        onPickTileImage(selectedBoard.id, selectedButton.id, file);
      }
      event.target.value = '';
    };

    const handleCropExisting = () => {
      if (!imgBytes || !imgPath) return;
      const copy = new Uint8Array(imgBytes.byteLength);
      copy.set(imgBytes);
      const blob = new Blob([copy], { type: imgDef?.content_type || 'image/webp' });
      onPickTileImage(selectedBoard.id, selectedButton.id, blob);
    };

    const isPlayingAudio = playingButtonId === selectedButton.id;
    const toggleAudio = () => {
      const el = audioRef.current;
      if (!el || !soundUrl) return;
      if (isPlayingAudio) {
        el.pause();
        el.currentTime = 0;
        setPlayingButtonId(null);
      } else {
        el.currentTime = 0;
        void el
          .play()
          .then(() => setPlayingButtonId(selectedButton.id))
          .catch(() => setPlayingButtonId(null));
      }
    };

    return (
      <aside className="inspector" aria-label={strings.inspectorTileHeading}>
        <div className="inspector-header">
          <h2>{strings.inspectorTileHeading}</h2>
          <button
            type="button"
            className="icon-btn"
            aria-label={strings.closeBtn}
            onClick={onClearSelection}
          >
            <X size={15} aria-hidden="true" />
          </button>
        </div>

        <div className="inspector-scroll">
          <div className="field">
            <label htmlFor={labelId} className="field-label">
              {strings.fieldLabel}
            </label>
            <input
              id={labelId}
              type="text"
              className="text-input"
              placeholder={strings.fieldLabelPlaceholder}
              value={selectedButton.label ?? ''}
              onChange={(e) =>
                onUpdateTile(selectedBoard.id, selectedButton.id, { label: e.target.value })
              }
            />
          </div>

          <div className="field">
            <label htmlFor={vocalId} className="field-label">
              {strings.fieldVocalization}
            </label>
            <input
              id={vocalId}
              type="text"
              className="text-input"
              value={selectedButton.vocalization ?? ''}
              onChange={(e) =>
                onUpdateTile(selectedBoard.id, selectedButton.id, {
                  vocalization: e.target.value.length > 0 ? e.target.value : null,
                })
              }
            />
            <p className="field-hint">{strings.fieldVocalizationHint}</p>
          </div>

          {currentVisibility !== 'text_only' ? (
            <div className="field">
              <span className="field-label">{strings.fieldImage}</span>
              <div
                className={`image-drop-box${imgDropOver ? ' is-over' : ''}`}
                onDragOver={(e) => {
                  if (Array.from(e.dataTransfer.types).includes('Files')) {
                    e.preventDefault();
                    setImgDropOver(true);
                  }
                }}
                onDragLeave={() => setImgDropOver(false)}
                onDrop={(e) => {
                  setImgDropOver(false);
                  const imgFile = Array.from(e.dataTransfer.files).find((f) =>
                    f.type.startsWith('image/'),
                  );
                  if (imgFile) {
                    e.preventDefault();
                    onPickTileImage(selectedBoard.id, selectedButton.id, imgFile);
                  }
                }}
              >
                {previewUrl && (
                  <div className="image-preview-frame">
                    <img src={previewUrl} alt="" />
                  </div>
                )}

                <input
                  ref={imgInputRef}
                  type="file"
                  accept="image/*"
                  tabIndex={-1}
                  aria-hidden="true"
                  style={{ display: 'none' }}
                  onChange={handleFileSelect}
                />

                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, justifyContent: 'center' }}>
                  <button
                    type="button"
                    className="btn btn-sm"
                    onClick={() => imgInputRef.current?.click()}
                  >
                    <ImagePlus size={13} aria-hidden="true" />
                    {strings.pickImageBtn}
                  </button>
                  {imgBytes && (
                    <button type="button" className="btn btn-sm" onClick={handleCropExisting}>
                      <Crop size={13} aria-hidden="true" />
                      {strings.cropImageBtn}
                    </button>
                  )}
                  {(imgUrl || virtualKey) && (
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => onRemoveTileImage(selectedBoard.id, selectedButton.id)}
                    >
                      {strings.removeImageBtn}
                    </button>
                  )}
                </div>

                <p className="field-hint">{strings.pasteImageHint}</p>
                {!imgUrl && virtualKey && (
                  <p className="field-hint">{strings.virtualIconNote(virtualKey)}</p>
                )}
              </div>

              <ArasaacSearchPanel
                key={`${selectedBoard.id}:${selectedButton.id}`}
                tileLabel={selectedButton.label ?? ''}
                boardLocale={
                  selectedBoard.locale ?? doc.manifest.ext_hermes_boardset?.default_locale
                }
                strings={strings}
                onApplySymbol={(encoded) =>
                  onApplyTileSymbol(selectedBoard.id, selectedButton.id, encoded)
                }
              />
            </div>
          ) : (
            hasSavedImage && (
              <div className="text-only-image-note">
                <span className="field-hint">{strings.textOnlyImageHiddenHint}</span>
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => onRemoveTileImage(selectedBoard.id, selectedButton.id)}
                >
                  {strings.removeImageBtn}
                </button>
              </div>
            )
          )}

          <div className="field">
            <span className="field-label">{strings.fieldColor}</span>
            <div className="swatch-grid">
              {FITZGERALD_PRESETS.map((preset) => (
                <button
                  key={preset.styleId ?? 'default'}
                  type="button"
                  className="swatch-btn"
                  aria-pressed={currentStyleId === preset.styleId}
                  onClick={() =>
                    onUpdateTile(selectedBoard.id, selectedButton.id, { styleId: preset.styleId })
                  }
                >
                  <span
                    className="swatch-dot"
                    style={{ backgroundColor: preset.lightAccent }}
                    aria-hidden="true"
                  />
                  <span>{strings[preset.labelKey]}</span>
                </button>
              ))}
            </div>

            <div className="custom-color-row">
              {CUSTOM_COLOR_SWATCHES.map((hex) => (
                <button
                  key={hex}
                  type="button"
                  className="mini-color-dot"
                  style={{ backgroundColor: hex }}
                  aria-label={`${strings.customColorLabel} ${hex}`}
                  onClick={() =>
                    onUpdateTile(selectedBoard.id, selectedButton.id, {
                      styleId: FITZGERALD_STYLE_IDS.CUSTOM,
                      customColorHex: hex,
                    })
                  }
                />
              ))}
              <input
                type="color"
                aria-label={strings.customColorLabel}
                value={normalizeHexColor(selectedButton.border_color ?? '#0F8B8D').slice(0, 7)}
                style={{ width: 26, height: 22, padding: 0, border: 0, background: 'transparent' }}
                onChange={(e) =>
                  onUpdateTile(selectedBoard.id, selectedButton.id, {
                    styleId: FITZGERALD_STYLE_IDS.CUSTOM,
                    customColorHex: e.target.value,
                  })
                }
              />
            </div>
          </div>

          <div className="field">
            <span className="field-label">{strings.fieldVisibility}</span>
            <div className="segmented" style={{ width: '100%' }}>
              {(
                [
                  ['visible', strings.visVisible],
                  ['hidden_slot', strings.visHidden],
                  ['text_only', strings.visTextOnly],
                ] as Array<[ObfVisibility, string]>
              ).map(([vis, label]) => (
                <button
                  key={vis}
                  type="button"
                  className="segmented-btn"
                  style={{ flex: 1 }}
                  aria-pressed={currentVisibility === vis}
                  onClick={() =>
                    onUpdateTile(selectedBoard.id, selectedButton.id, { visibility: vis })
                  }
                >
                  {label}
                </button>
              ))}
            </div>
            <p className="field-hint">{strings.fieldVisibilityHint}</p>
          </div>

          <div className="field">
            <label htmlFor={folderSelectId} className="field-label">
              {strings.fieldFolderLink}
            </label>
            <select
              id={folderSelectId}
              className="select-input"
              value={selectedButton.load_board?.id ?? ''}
              onChange={(e) => {
                const val = e.target.value;
                if (val === '__create__') {
                  const defaultName =
                    selectedButton.label?.trim() || strings.newFolderDefaultName;
                  onCreateAndLinkFolder(selectedBoard.id, selectedButton.id, defaultName);
                  return;
                }
                if (!val) {
                  onUpdateTile(selectedBoard.id, selectedButton.id, { loadBoard: null });
                  return;
                }
                const target = doc.boardsById[val];
                if (target) {
                  onUpdateTile(selectedBoard.id, selectedButton.id, {
                    loadBoard: {
                      id: target.id,
                      path: doc.boardPathsById[target.id] ?? `boards/${target.id}.obf`,
                      name: target.name ?? target.id,
                    },
                  });
                }
              }}
            >
              <option value="">{strings.folderLinkNone}</option>
              {otherBoardOptions.map((opt) => (
                <option key={opt.boardId} value={opt.boardId}>
                  {`${'— '.repeat(Math.min(opt.depth, 4))}${opt.name}`}
                </option>
              ))}
              <option value="__create__">+ {strings.createAndLinkFolder}</option>
            </select>

            {selectedButton.load_board?.id && (
              <label htmlFor={stayCheckId} className="checkbox-row" style={{ marginTop: 4 }}>
                <input
                  id={stayCheckId}
                  type="checkbox"
                  checked={Boolean(selectedButton.ext_hermestalk_stay_in_folder)}
                  onChange={(e) =>
                    onUpdateTile(selectedBoard.id, selectedButton.id, {
                      stayInFolder: e.target.checked,
                    })
                  }
                />
                <span>{strings.stayInFolderLabel}</span>
              </label>
            )}
          </div>

          {otherBoardOptions.length > 0 && (
            <div className="field">
              <label htmlFor={moveSelectId} className="field-label">
                {strings.moveToFolderLabel}
              </label>
              <select
                id={moveSelectId}
                className="select-input"
                value=""
                onChange={(e) => {
                  const targetId = e.target.value;
                  if (targetId) {
                    onMoveTileToBoard(selectedBoard.id, selectedRow, selectedCol, targetId);
                  }
                }}
              >
                <option value="">{strings.moveToSelectPlaceholder}</option>
                {otherBoardOptions.map((opt) => (
                  <option key={opt.boardId} value={opt.boardId}>
                    {`${'— '.repeat(Math.min(opt.depth, 4))}${opt.name}`}
                  </option>
                ))}
              </select>
            </div>
          )}

          {soundUrl && (
            <div className="field">
              <span className="field-label">{strings.audioClipHeading}</span>
              <div className="audio-card">
                <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {soundDef?.path?.replace(/^sounds\//, '')}
                </span>
                <button type="button" className="btn btn-sm" onClick={toggleAudio}>
                  {isPlayingAudio ? (
                    <>
                      <Square size={12} aria-hidden="true" />
                      {strings.stopAudioBtn}
                    </>
                  ) : (
                    <>
                      <Volume2 size={13} aria-hidden="true" />
                      {strings.playAudioBtn}
                    </>
                  )}
                </button>
                <audio
                  ref={audioRef}
                  src={soundUrl}
                  onEnded={() => setPlayingButtonId(null)}
                />
              </div>
            </div>
          )}

          {preservedAction && (
            <div className="quiet-badge">
              <Sparkles size={14} aria-hidden="true" style={{ flexShrink: 0 }} />
              <span>{strings.preservedActionBadge(preservedAction)}</span>
            </div>
          )}

          <hr className="inspector-divider" />

          <button
            type="button"
            className="btn btn-danger"
            onClick={() => onDeleteTile(selectedBoard.id, selectedRow, selectedCol)}
          >
            <Trash2 size={14} aria-hidden="true" />
            {strings.deleteTileBtn}
          </button>
        </div>
      </aside>
    );
  }

  // Board Settings Inspector (no tile selected)
  const sizeChanged = rowsDraft !== activeGrid.rows || colsDraft !== activeGrid.columns;

  return (
    <aside className="inspector" aria-label={strings.inspectorBoardHeading}>
      <div className="inspector-header">
        <h2>{strings.inspectorBoardHeading}</h2>
      </div>

      <div className="inspector-scroll">
        <div className="field">
          <label htmlFor={boardNameId} className="field-label">
            {strings.boardTitleField}
          </label>
          <input
            id={boardNameId}
            type="text"
            className="text-input"
            value={activeBoard.name ?? ''}
            onChange={(e) => onUpdateBoardMeta(activeBoard.id, { name: e.target.value })}
          />
        </div>

        <div className="field">
          <label htmlFor={boardLocaleId} className="field-label">
            {strings.boardLocaleField}
          </label>
          <select
            id={boardLocaleId}
            className="select-input"
            value={activeBoard.locale?.startsWith('en') ? 'en' : 'el'}
            onChange={(e) => onUpdateBoardMeta(activeBoard.id, { locale: e.target.value })}
          >
            <option value="el">{strings.localeGreek}</option>
            <option value="en">{strings.localeEnglish}</option>
          </select>
        </div>

        <div className="field">
          <span className="field-label">{strings.gridSizeField}</span>
          <div className="field-row-2">
            <div className="field">
              <label htmlFor={colsId} className="field-hint">
                {strings.colsLabel}
              </label>
              <input
                id={colsId}
                type="number"
                min={1}
                max={12}
                className="text-input"
                value={colsDraft}
                onChange={(e) => {
                  const nextCols = Math.max(1, Math.min(12, Number(e.target.value) || 1));
                  setSizeDraft({ key: boardSizeKey, rows: rowsDraft, cols: nextCols });
                }}
              />
            </div>
            <div className="field">
              <label htmlFor={rowsId} className="field-hint">
                {strings.rowsLabel}
              </label>
              <input
                id={rowsId}
                type="number"
                min={1}
                max={24}
                className="text-input"
                value={rowsDraft}
                onChange={(e) => {
                  const nextRows = Math.max(1, Math.min(24, Number(e.target.value) || 1));
                  setSizeDraft({ key: boardSizeKey, rows: nextRows, cols: colsDraft });
                }}
              />
            </div>
          </div>
          {sizeChanged && (
            <button
              type="button"
              className="btn btn-sm"
              style={{ marginTop: 4 }}
              onClick={() => onRequestResizeBoard(activeBoard.id, rowsDraft, colsDraft)}
            >
              {strings.applySizeBtn} ({colsDraft} × {rowsDraft})
            </button>
          )}
        </div>

        <div className="field">
          <label htmlFor={pageRowsId} className="field-label">
            {strings.pageRowsField}
          </label>
          <select
            id={pageRowsId}
            className="select-input"
            value={activeBoard.ext_hermes_page_rows ?? ''}
            onChange={(e) => {
              const v = e.target.value;
              onUpdateBoardMeta(activeBoard.id, {
                pageRows: v === '' ? null : Number(v),
              });
            }}
          >
            <option value="">{strings.pageRowsAll}</option>
            {Array.from({ length: Math.min(12, activeGrid.rows) }, (_, i) => i + 1).map((n) => (
              <option key={n} value={n}>
                {n}
              </option>
            ))}
          </select>
        </div>

        {activeBoard.id !== doc.rootBoardId && (
          <div className="field">
            <label htmlFor={autoReturnId} className="field-label">
              {strings.autoReturnField}
            </label>
            <select
              id={autoReturnId}
              className="select-input"
              value={(activeBoard.ext_hermes_auto_return as ObfAutoReturn) ?? 'inherit'}
              onChange={(e) =>
                onUpdateBoardMeta(activeBoard.id, {
                  autoReturn: e.target.value as ObfAutoReturn,
                })
              }
            >
              <option value="inherit">{strings.autoReturnInherit}</option>
              <option value="always">{strings.autoReturnAlways}</option>
              <option value="never">{strings.autoReturnNever}</option>
            </select>
          </div>
        )}

        <hr className="inspector-divider" />

        <p className="field-hint">{strings.doubleClickHint}</p>
      </div>
    </aside>
  );
}
