import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { EyeOff, FolderOpen, Search, Type } from 'lucide-react';
import type { ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import {
  resolveStarterSymbolPreviewUrl,
  resolveVirtualIconKey,
} from '../media/starterSymbols';
import { searchTilesAcrossBoardset, type TileSearchResult } from '../state/boardSearch';
import type { FolderTreeResult } from '../state/folderTree';
import { resolveTileVisualColors } from '../theme/fitzgerald';
import { ModalDialog } from './ModalDialog';

interface GlobalSearchModalProps {
  open: boolean;
  doc: ObzDocument | null;
  folderTree: FolderTreeResult | null;
  blobUrls: Record<string, string>;
  strings: UiStrings;
  onClose: () => void;
  onSelectResult: (result: TileSearchResult) => void;
}

export function GlobalSearchModal({
  open,
  doc,
  folderTree,
  blobUrls,
  strings,
  onClose,
  onSelectResult,
}: GlobalSearchModalProps) {
  const titleId = useId();
  const inputId = useId();
  const listboxId = useId();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const itemRefs = useRef<Array<HTMLButtonElement | null>>([]);
  const [query, setQuery] = useState('');
  const [activeIndex, setActiveIndex] = useState(0);

  const results = useMemo(() => {
    if (!open || !doc || !folderTree) return [];
    return searchTilesAcrossBoardset(doc, folderTree, query, {
      homeLabel: strings.homeBoardLabel,
      coreLabel: strings.coreWordsLabel,
    });
  }, [open, doc, folderTree, query, strings.homeBoardLabel, strings.coreWordsLabel]);

  const safeActiveIndex = results.length === 0 ? 0 : Math.min(activeIndex, results.length - 1);

  useEffect(() => {
    if (!open) return;
    window.requestAnimationFrame(() => {
      inputRef.current?.focus();
      inputRef.current?.select();
    });
  }, [open]);

  useEffect(() => {
    if (!open || results.length === 0) return;
    const node = itemRefs.current[safeActiveIndex];
    node?.scrollIntoView({ block: 'nearest' });
  }, [open, safeActiveIndex, results.length]);

  const handleSelect = (item: TileSearchResult) => {
    onSelectResult(item);
    setQuery('');
    setActiveIndex(0);
  };

  const handleClose = () => {
    setQuery('');
    setActiveIndex(0);
    onClose();
  };

  const handleInputKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.nativeEvent.isComposing || event.keyCode === 229) return;

    if (event.key === 'ArrowDown') {
      if (results.length === 0) return;
      event.preventDefault();
      setActiveIndex((prev) => (prev + 1) % results.length);
    } else if (event.key === 'ArrowUp') {
      if (results.length === 0) return;
      event.preventDefault();
      setActiveIndex((prev) => (prev - 1 + results.length) % results.length);
    } else if (event.key === 'Enter') {
      const target = results[safeActiveIndex];
      if (!target) return;
      event.preventDefault();
      handleSelect(target);
    }
  };

  if (!open || !doc || !folderTree) return null;

  const trimmed = query.trim();

  return (
    <ModalDialog
      open={open}
      title={strings.globalSearchTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={handleClose}
      className="search-dialog"
    >
      <div className="search-input-wrap">
        <Search size={15} className="search-input-icon" aria-hidden="true" />
        <label htmlFor={inputId} className="visually-hidden">
          {strings.globalSearchTitle}
        </label>
        <input
          ref={inputRef}
          id={inputId}
          type="search"
          role="combobox"
          aria-expanded={results.length > 0}
          aria-controls={listboxId}
          aria-activedescendant={
            results[safeActiveIndex] ? `${listboxId}-opt-${safeActiveIndex}` : undefined
          }
          className="text-input search-modal-input"
          placeholder={strings.globalSearchPlaceholder}
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setActiveIndex(0);
          }}
          onKeyDown={handleInputKeyDown}
        />
      </div>

      {trimmed.length === 0 ? (
        <p className="field-hint search-empty-hint">{strings.globalSearchStartHint}</p>
      ) : results.length === 0 ? (
        <p className="field-hint search-empty-hint" role="status">
          {strings.globalSearchNoResults}
        </p>
      ) : (
        <>
          <div className="search-result-meta" role="status">
            {strings.globalSearchResultCount(results.length)}
          </div>
          <div id={listboxId} role="listbox" className="search-results-list">
            {results.map((item, idx) => {
              const colors = resolveTileVisualColors(item.button);
              const imgPath = item.imageDef?.path ?? null;
              const imgUrl = imgPath ? blobUrls[imgPath] ?? null : null;
              const virtualKey = resolveVirtualIconKey(item.button, item.imageDef);
              const previewUrl =
                !item.isTextOnly && (imgUrl || resolveStarterSymbolPreviewUrl(virtualKey))
                  ? imgUrl || resolveStarterSymbolPreviewUrl(virtualKey)
                  : null;
              const labelText = item.button.label?.trim() || strings.emptyTilePlaceholder;
              const vocalText = item.button.vocalization?.trim() || '';
              const showVocal = vocalText.length > 0 && vocalText !== labelText;
              const active = idx === safeActiveIndex;

              return (
                <button
                  key={item.key}
                  ref={(el) => {
                    itemRefs.current[idx] = el;
                  }}
                  id={`${listboxId}-opt-${idx}`}
                  type="button"
                  role="option"
                  aria-selected={active}
                  className={`search-result-row${active ? ' is-active' : ''}`}
                  onMouseEnter={() => setActiveIndex(idx)}
                  onClick={() => handleSelect(item)}
                >
                  <span
                    className="search-thumb"
                    style={{
                      borderColor: colors.lightBorder,
                      borderTopColor: colors.lightAccent,
                    }}
                    aria-hidden="true"
                  >
                    {previewUrl ? (
                      <img src={previewUrl} alt="" />
                    ) : (
                      <span className="search-thumb-text">
                        <Type size={14} />
                      </span>
                    )}
                  </span>

                  <span className="search-result-main">
                    <span className="search-result-title">
                      <span className="search-result-label">{labelText}</span>
                      {showVocal && (
                        <span className="search-result-vocal">“{vocalText}”</span>
                      )}
                      {item.button.load_board?.id && (
                        <FolderOpen size={12} className="search-folder-ico" aria-hidden="true" />
                      )}
                    </span>
                    <span className="search-result-path">
                      {item.boardPath} · {strings.pageLabel(item.pageNumber)}
                    </span>
                  </span>

                  {(item.isHidden || item.isTextOnly) && (
                    <span className="search-result-badges">
                      {item.isHidden && (
                        <span className="search-mini-badge">
                          <EyeOff size={10} aria-hidden="true" />
                          {strings.hiddenBadge}
                        </span>
                      )}
                      {item.isTextOnly && (
                        <span className="search-mini-badge">
                          {strings.globalSearchTextOnlyBadge}
                        </span>
                      )}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </>
      )}
    </ModalDialog>
  );
}
