import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { Loader2, RotateCcw, Search, X } from 'lucide-react';
import type { UiStrings } from '../i18n';
import {
  ARASAAC_HAIR_SWATCHES,
  ARASAAC_INITIAL_VISIBLE,
  ARASAAC_SKIN_SWATCHES,
  ArasaacError,
  DEFAULT_ARASAAC_APPEARANCE,
  downloadAndEncodeArasaacPictogram,
  hasCustomArasaacAppearance,
  normalizeArasaacLocale,
  readArasaacAppearancePrefs,
  resolveArasaacResultUrls,
  saveArasaacAppearancePrefs,
  searchArasaacPictograms,
  type ArasaacAppearancePrefs,
  type ArasaacHair,
  type ArasaacLocale,
  type ArasaacPictogramResult,
  type ArasaacSkin,
} from '../media/arasaac';
import type { EncodedTilePhoto } from '../media/imagePipeline';

interface ArasaacSearchPanelProps {
  tileLabel: string;
  boardLocale: string | null | undefined;
  strings: UiStrings;
  onApplySymbol: (encoded: EncodedTilePhoto) => void;
}

export function ArasaacSearchPanel({
  tileLabel,
  boardLocale,
  strings,
  onApplySymbol,
}: ArasaacSearchPanelProps) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState(() => tileLabel.trim());
  const [searchLocale, setSearchLocale] = useState<ArasaacLocale>(() =>
    normalizeArasaacLocale(boardLocale),
  );
  const [appearance, setAppearance] = useState<ArasaacAppearancePrefs>(() =>
    readArasaacAppearancePrefs(),
  );
  const [results, setResults] = useState<ArasaacPictogramResult[] | null>(null);
  const [showAll, setShowAll] = useState(false);
  const [loading, setLoading] = useState(false);
  const [downloadingId, setDownloadingId] = useState<number | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const inputId = useId();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const updateAppearance = (next: ArasaacAppearancePrefs) => {
    setAppearance(next);
    saveArasaacAppearancePrefs(next);
  };

  const toggleSkin = (skin: ArasaacSkin) => {
    updateAppearance({
      ...appearance,
      skin: appearance.skin === skin ? null : skin,
    });
  };

  const toggleHair = (hair: ArasaacHair) => {
    updateAppearance({
      ...appearance,
      hair: appearance.hair === hair ? null : hair,
    });
  };

  const resolvedResults = useMemo(() => {
    if (!results) return null;
    return results.map((item) => {
      const urls = resolveArasaacResultUrls(item, appearance);
      return {
        ...item,
        previewUrl: urls.previewUrl,
        downloadUrl: urls.downloadUrl,
      };
    });
  }, [results, appearance]);

  const cancelInFlight = () => {
    abortRef.current?.abort();
    abortRef.current = null;
  };

  const handleOpen = () => {
    setQuery(tileLabel.trim());
    setSearchLocale(normalizeArasaacLocale(boardLocale));
    setAppearance(readArasaacAppearancePrefs());
    setResults(null);
    setShowAll(false);
    setErrorMsg(null);
    setOpen(true);
    window.requestAnimationFrame(() => {
      inputRef.current?.focus();
      inputRef.current?.select();
    });
  };

  const handleClose = () => {
    cancelInFlight();
    setLoading(false);
    setDownloadingId(null);
    setOpen(false);
  };

  const runSearch = async (targetQuery: string, targetLocale: ArasaacLocale) => {
    const trimmed = targetQuery.trim();
    if (!trimmed) {
      setResults([]);
      setErrorMsg(null);
      return;
    }

    cancelInFlight();
    const controller = new AbortController();
    abortRef.current = controller;

    setLoading(true);
    setErrorMsg(null);
    setShowAll(false);

    try {
      const items = await searchArasaacPictograms(trimmed, targetLocale, {
        signal: controller.signal,
        appearance,
      });
      if (abortRef.current === controller) {
        setResults(items);
      }
    } catch (err) {
      if (err instanceof ArasaacError && err.code === 'ABORTED') return;
      if (abortRef.current === controller) {
        setResults(null);
        setErrorMsg(strings.arasaacErrorOffline);
      }
    } finally {
      if (abortRef.current === controller) {
        setLoading(false);
      }
    }
  };

  const handleSubmit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void runSearch(query, searchLocale);
  };

  const handlePickResult = async (item: ArasaacPictogramResult) => {
    if (downloadingId !== null) return;
    cancelInFlight();
    const controller = new AbortController();
    abortRef.current = controller;

    setDownloadingId(item.id);
    setErrorMsg(null);

    try {
      const encoded = await downloadAndEncodeArasaacPictogram(item.id, {
        signal: controller.signal,
        appearance,
        supportsSkin: item.supportsSkin,
        supportsHair: item.supportsHair,
      });
      if (abortRef.current === controller) {
        onApplySymbol(encoded);
      }
    } catch (err) {
      if (err instanceof ArasaacError && err.code === 'ABORTED') return;
      if (abortRef.current === controller) {
        setErrorMsg(strings.arasaacErrorOffline);
      }
    } finally {
      if (abortRef.current === controller) {
        setDownloadingId(null);
      }
    }
  };

  if (!open) {
    return (
      <button
        type="button"
        className="btn btn-sm arasaac-trigger-btn"
        onClick={handleOpen}
      >
        <Search size={13} aria-hidden="true" />
        {strings.arasaacSearchBtn}
      </button>
    );
  }

  const otherLocale: ArasaacLocale = searchLocale === 'el' ? 'en' : 'el';
  const otherLocaleLabel = otherLocale === 'en' ? 'EN' : 'ΕΛ';
  const hasAppearance = hasCustomArasaacAppearance(appearance);
  const visibleResults =
    resolvedResults && !showAll
      ? resolvedResults.slice(0, ARASAAC_INITIAL_VISIBLE)
      : resolvedResults ?? [];
  const hiddenCount =
    resolvedResults && resolvedResults.length > ARASAAC_INITIAL_VISIBLE
      ? resolvedResults.length - ARASAAC_INITIAL_VISIBLE
      : 0;

  return (
    <div className="arasaac-panel">
      <div className="arasaac-panel-head">
        <span className="arasaac-notice">{strings.arasaacNotice}</span>
        <button
          type="button"
          className="sidebar-mini-btn"
          aria-label={strings.closeBtn}
          onClick={handleClose}
        >
          <X size={13} aria-hidden="true" />
        </button>
      </div>

      <form className="arasaac-form" onSubmit={handleSubmit}>
        <label htmlFor={inputId} className="visually-hidden">
          {strings.arasaacSearchBtn}
        </label>
        <input
          ref={inputRef}
          id={inputId}
          type="search"
          className="text-input arasaac-input"
          placeholder={strings.arasaacQueryPlaceholder}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && (e.nativeEvent.isComposing || e.keyCode === 229)) {
              e.preventDefault();
            }
          }}
        />
        <button
          type="button"
          className="btn btn-sm arasaac-locale-btn"
          aria-label={strings.arasaacLocaleToggleAria}
          title={strings.arasaacLocaleToggleAria}
          onClick={() => setSearchLocale(otherLocale)}
        >
          {searchLocale === 'el' ? 'ΕΛ' : 'EN'}
        </button>
        <button
          type="submit"
          className="btn btn-sm"
          disabled={loading || downloadingId !== null || query.trim().length === 0}
          aria-label={strings.arasaacSubmitBtn}
          title={strings.arasaacSubmitBtn}
        >
          <Search size={13} aria-hidden="true" />
        </button>
      </form>

      <div className="arasaac-appearance">
        <div className="arasaac-appearance-head">
          <span>{strings.arasaacAppearanceHeading}</span>
          {hasAppearance && (
            <button
              type="button"
              className="arasaac-reset-btn"
              onClick={() => updateAppearance(DEFAULT_ARASAAC_APPEARANCE)}
              aria-label={strings.arasaacAppearanceResetBtn}
              title={strings.arasaacAppearanceResetBtn}
            >
              <RotateCcw size={11} aria-hidden="true" />
              <span>{strings.arasaacAppearanceResetBtn}</span>
            </button>
          )}
        </div>

        <div className="arasaac-swatch-row" role="group" aria-label={strings.arasaacSkinLabel}>
          <span className="arasaac-swatch-label">{strings.arasaacSkinLabel}</span>
          <div className="arasaac-swatch-list">
            {ARASAAC_SKIN_SWATCHES.map((opt) => {
              const selected = appearance.skin === opt.value;
              const name = strings.arasaacSkinNames[opt.value];
              return (
                <button
                  key={opt.value}
                  type="button"
                  className="arasaac-tone-dot"
                  style={{ backgroundColor: opt.color }}
                  aria-pressed={selected}
                  aria-label={`${strings.arasaacSkinLabel}: ${name}`}
                  title={name}
                  onClick={() => toggleSkin(opt.value)}
                />
              );
            })}
          </div>
        </div>

        <div className="arasaac-swatch-row" role="group" aria-label={strings.arasaacHairLabel}>
          <span className="arasaac-swatch-label">{strings.arasaacHairLabel}</span>
          <div className="arasaac-swatch-list">
            {ARASAAC_HAIR_SWATCHES.map((opt) => {
              const selected = appearance.hair === opt.value;
              const name = strings.arasaacHairNames[opt.value];
              return (
                <button
                  key={opt.value}
                  type="button"
                  className="arasaac-tone-dot"
                  style={{ backgroundColor: opt.color }}
                  aria-pressed={selected}
                  aria-label={`${strings.arasaacHairLabel}: ${name}`}
                  title={name}
                  onClick={() => toggleHair(opt.value)}
                />
              );
            })}
          </div>
        </div>
      </div>

      {loading && (
        <div className="arasaac-status" role="status">
          <Loader2 size={14} className="arasaac-spin" aria-hidden="true" />
          <span>{strings.arasaacLoading}</span>
        </div>
      )}

      {downloadingId !== null && (
        <div className="arasaac-status" role="status">
          <Loader2 size={14} className="arasaac-spin" aria-hidden="true" />
          <span>{strings.arasaacDownloading}</span>
        </div>
      )}

      {errorMsg && (
        <p className="arasaac-error" role="alert">
          {errorMsg}
        </p>
      )}

      {!loading && resolvedResults !== null && resolvedResults.length === 0 && !errorMsg && (
        <div className="arasaac-empty">
          <p className="field-hint">
            <strong>{strings.arasaacEmptyTitle}</strong>{' '}
            {strings.arasaacEmptyHint(otherLocaleLabel)}
          </p>
          <button
            type="button"
            className="btn btn-sm"
            onClick={() => {
              setSearchLocale(otherLocale);
              void runSearch(query, otherLocale);
            }}
          >
            {strings.arasaacTryOtherLangBtn(otherLocaleLabel)}
          </button>
        </div>
      )}

      {!loading && visibleResults.length > 0 && (
        <>
          <div className="arasaac-grid">
            {visibleResults.map((item) => {
              const busy = downloadingId === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  className={`arasaac-thumb-btn${busy ? ' is-busy' : ''}`}
                  disabled={downloadingId !== null}
                  title={item.label}
                  aria-label={strings.arasaacSelectAria(item.label)}
                  onClick={() => void handlePickResult(item)}
                >
                  <img
                    src={item.previewUrl}
                    alt={item.label}
                    loading="lazy"
                    decoding="async"
                    crossOrigin="anonymous"
                    referrerPolicy="no-referrer"
                  />
                </button>
              );
            })}
          </div>

          {hiddenCount > 0 && (
            <button
              type="button"
              className="btn btn-sm arasaac-more-btn"
              onClick={() => setShowAll((prev) => !prev)}
            >
              {showAll ? strings.arasaacShowLessBtn : strings.arasaacShowMoreBtn(hiddenCount)}
            </button>
          )}
        </>
      )}
    </div>
  );
}
