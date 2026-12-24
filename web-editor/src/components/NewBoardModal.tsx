import { useId, useState } from 'react';
import type { UiLocale, UiStrings } from '../i18n';
import { BOARD_SIZE_PRESETS, type NewBoardsetOptions } from '../state/gridOps';
import { ModalDialog } from './ModalDialog';

interface NewBoardModalProps {
  open: boolean;
  defaultLocale: UiLocale;
  strings: UiStrings;
  onClose: () => void;
  onCreate: (options: NewBoardsetOptions) => void;
}

export function NewBoardModal({
  open,
  defaultLocale,
  strings,
  onClose,
  onCreate,
}: NewBoardModalProps) {
  const titleId = useId();
  const nameInputId = useId();
  const localeSelectId = useId();
  const rowsInputId = useId();
  const colsInputId = useId();
  const coreCheckboxId = useId();
  const sampleCheckboxId = useId();

  const [title, setTitle] = useState(
    defaultLocale === 'el' ? 'Νέος πίνακας' : 'New Board',
  );
  const [boardLocale, setBoardLocale] = useState<'el' | 'en'>(defaultLocale);
  const [columns, setColumns] = useState(4);
  const [rows, setRows] = useState(3);
  const [includePinnedCore, setIncludePinnedCore] = useState(true);
  const [includeSampleTiles, setIncludeSampleTiles] = useState(true);

  if (!open) return null;

  const handleSubmit = (event: React.FormEvent) => {
    event.preventDefault();
    onCreate({
      title,
      locale: boardLocale,
      rows,
      columns,
      includePinnedCore,
      includeSampleTiles,
    });
    onClose();
  };

  return (
    <ModalDialog
      open={open}
      title={strings.newBoardModalTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn" onClick={onClose}>
            {strings.cancelBtn}
          </button>
          <button type="submit" form="new-board-form" className="btn btn-primary">
            {strings.createBtn}
          </button>
        </>
      }
    >
      <form id="new-board-form" onSubmit={handleSubmit} className="field" style={{ gap: 14 }}>
        <div className="field">
          <label htmlFor={nameInputId} className="field-label">
            {strings.newBoardTitleField}
          </label>
          <input
            id={nameInputId}
            type="text"
            className="text-input"
            value={title}
            autoFocus
            onChange={(e) => setTitle(e.target.value)}
          />
        </div>

        <div className="field">
          <label htmlFor={localeSelectId} className="field-label">
            {strings.boardLocaleField}
          </label>
          <select
            id={localeSelectId}
            className="select-input"
            value={boardLocale}
            onChange={(e) => setBoardLocale(e.target.value === 'en' ? 'en' : 'el')}
          >
            <option value="el">{strings.localeGreek}</option>
            <option value="en">{strings.localeEnglish}</option>
          </select>
        </div>

        <div className="field">
          <span className="field-label">{strings.newBoardPresetLabel}</span>
          <div className="preset-grid">
            {BOARD_SIZE_PRESETS.map((preset) => {
              const active = preset.columns === columns && preset.rows === rows;
              return (
                <button
                  key={preset.label}
                  type="button"
                  className="preset-btn"
                  aria-pressed={active}
                  onClick={() => {
                    setColumns(preset.columns);
                    setRows(preset.rows);
                  }}
                >
                  {preset.label}
                </button>
              );
            })}
          </div>
        </div>

        <div className="field-row-2">
          <div className="field">
            <label htmlFor={colsInputId} className="field-label">
              {strings.colsLabel}
            </label>
            <input
              id={colsInputId}
              type="number"
              min={2}
              max={12}
              className="text-input"
              value={columns}
              onChange={(e) =>
                setColumns(Math.max(2, Math.min(12, Number(e.target.value) || 2)))
              }
            />
          </div>
          <div className="field">
            <label htmlFor={rowsInputId} className="field-label">
              {strings.rowsLabel}
            </label>
            <input
              id={rowsInputId}
              type="number"
              min={2}
              max={12}
              className="text-input"
              value={rows}
              onChange={(e) =>
                setRows(Math.max(2, Math.min(12, Number(e.target.value) || 2)))
              }
            />
          </div>
        </div>

        <label htmlFor={coreCheckboxId} className="checkbox-row">
          <input
            id={coreCheckboxId}
            type="checkbox"
            checked={includePinnedCore}
            onChange={(e) => setIncludePinnedCore(e.target.checked)}
          />
          <span>{strings.includeCoreRailLabel}</span>
        </label>

        <label htmlFor={sampleCheckboxId} className="checkbox-row">
          <input
            id={sampleCheckboxId}
            type="checkbox"
            checked={includeSampleTiles}
            onChange={(e) => setIncludeSampleTiles(e.target.checked)}
          />
          <span>{strings.includeSampleTilesLabel}</span>
        </label>
      </form>
    </ModalDialog>
  );
}
