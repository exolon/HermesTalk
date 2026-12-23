import { useCallback, useEffect, useId, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  Download,
  FileArchive,
  FolderOpen,
  ShieldCheck,
  Upload,
} from 'lucide-react';
import {
  decodeObzOrObf,
  encodeObz,
  encodeSingleObf,
  inspectObzDocument,
} from './codec/obzCodec';
import type { ObzDocument } from './codec/types';
import { ObzSecurityError } from './codec/zipGuard';
import { detectInitialLocale, getUiStrings, type UiLocale } from './i18n';

function ensureHashRoute(): string {
  if (typeof window === 'undefined') return '#/';
  if (!window.location.hash || !window.location.hash.startsWith('#/')) {
    window.history.replaceState(null, '', '#/');
    return '#/';
  }
  return window.location.hash;
}

function triggerBlobDownload(bytes: Uint8Array, mimeType: string, fileName: string): void {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const blob = new Blob([copy], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function makeExportFileName(sourceFileName: string, ext: '.obz' | '.obf'): string {
  const stripped = sourceFileName.replace(/\.(obz|obf)$/i, '').trim() || 'hermestalk-board';
  return `${stripped}-roundtrip${ext}`;
}

export function App() {
  const [locale, setLocale] = useState<UiLocale>(detectInitialLocale);
  const [, setHashRoute] = useState<string>(ensureHashRoute);
  const [doc, setDoc] = useState<ObzDocument | null>(null);
  const [isDragging, setIsDragging] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string>('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const fileInputId = useId();
  const strings = useMemo(() => getUiStrings(locale), [locale]);

  useEffect(() => {
    document.documentElement.lang = locale;
    try {
      window.localStorage.setItem('hermestalk_editor_locale', locale);
    } catch {
      // Ignore restricted storage
    }
  }, [locale]);

  useEffect(() => {
    const onHashChange = () => setHashRoute(ensureHashRoute());
    window.addEventListener('hashchange', onHashChange);
    return () => window.removeEventListener('hashchange', onHashChange);
  }, []);

  const summary = useMemo(() => (doc ? inspectObzDocument(doc) : null), [doc]);

  const handleFile = useCallback(
    async (file: File) => {
      setErrorMessage(null);
      try {
        const buffer = await file.arrayBuffer();
        const parsed = decodeObzOrObf(new Uint8Array(buffer), file.name);
        const inspected = inspectObzDocument(parsed);
        setDoc(parsed);
        window.location.hash = '#/inspect';
        setStatusMessage(
          strings.statusLoaded(file.name, inspected.boardCount, inspected.tileCount),
        );
      } catch (err) {
        setDoc(null);
        if (err instanceof ObzSecurityError) {
          switch (err.reason) {
            case 'ZIP_SLIP':
              setErrorMessage(strings.errorZipSlip);
              break;
            case 'TOO_LARGE':
              setErrorMessage(strings.errorTooLarge);
              break;
            case 'TOO_MANY_ENTRIES':
              setErrorMessage(strings.errorTooManyEntries);
              break;
            default:
              setErrorMessage(`${strings.errorInvalid} (${err.message})`);
          }
        } else {
          setErrorMessage(strings.errorInvalid);
        }
      }
    },
    [strings],
  );

  const onFileInputChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (file) {
      void handleFile(file);
    }
    event.target.value = '';
  };

  const onDrop = (event: React.DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(false);
    const file = event.dataTransfer.files?.[0];
    if (file) {
      void handleFile(file);
    }
  };

  const handleReExportObz = () => {
    if (!doc) return;
    const outBytes = encodeObz(doc);
    const fileName = makeExportFileName(doc.sourceFileName, '.obz');
    triggerBlobDownload(outBytes, 'application/zip', fileName);
    setStatusMessage(strings.statusExported(fileName));
  };

  const handleReExportObf = () => {
    if (!doc) return;
    const rootBoard = doc.boardsById[doc.rootBoardId];
    if (!rootBoard) return;
    const outBytes = encodeSingleObf(rootBoard);
    const fileName = makeExportFileName(doc.sourceFileName, '.obf');
    triggerBlobDownload(outBytes, 'application/json', fileName);
    setStatusMessage(strings.statusExported(fileName));
  };

  const handleReset = () => {
    setDoc(null);
    setErrorMessage(null);
    setStatusMessage('');
    window.location.hash = '#/';
  };

  return (
    <div className="shell">
      <a href="#main-content" className="skip-link">
        {strings.skipToMain}
      </a>

      <header className="top-header">
        <div className="brand-group">
          <h1>{strings.appTitle}</h1>
          <p className="brand-subtitle">{strings.appSubtitle}</p>
        </div>

        <div className="header-controls">
          <span className="pill-badge">
            <ShieldCheck size={16} aria-hidden="true" />
            {strings.milestoneBadge}
          </span>
          <div className="lang-switch" role="group" aria-label={strings.languageLabel}>
            <button
              type="button"
              className="lang-btn"
              aria-pressed={locale === 'el'}
              onClick={() => setLocale('el')}
            >
              ΕΛ
            </button>
            <button
              type="button"
              className="lang-btn"
              aria-pressed={locale === 'en'}
              onClick={() => setLocale('en')}
            >
              EN
            </button>
          </div>
        </div>
      </header>

      <main id="main-content" className="main-content" tabIndex={-1}>
        <div className="sr-only" aria-live="polite" aria-atomic="true">
          {statusMessage}
        </div>

        {errorMessage && (
          <div className="error-banner" role="alert">
            <AlertCircle size={20} aria-hidden="true" />
            <span>{errorMessage}</span>
          </div>
        )}

        <div
          className={`dropzone${isDragging ? ' is-dragging' : ''}`}
          onDragOver={(e) => {
            e.preventDefault();
            setIsDragging(true);
          }}
          onDragLeave={() => setIsDragging(false)}
          onDrop={onDrop}
        >
          <Upload size={32} aria-hidden="true" />
          <h2>{strings.dropzoneTitle}</h2>
          <p>{strings.dropzoneHint}</p>
          <input
            ref={fileInputRef}
            id={fileInputId}
            type="file"
            accept=".obz,.obf,application/zip,application/json"
            className="sr-only"
            onChange={onFileInputChange}
          />
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => fileInputRef.current?.click()}
          >
            <FolderOpen size={18} aria-hidden="true" />
            {strings.chooseFileButton}
          </button>
          <p>{strings.supportedFormats}</p>
          <p>{strings.privacyLine}</p>
        </div>

        {doc && summary && (
          <>
            <section className="card" aria-labelledby="summary-heading">
              <div className="summary-header">
                <div>
                  <h2 id="summary-heading">
                    {strings.summaryHeading}: {summary.rootBoardName}
                  </h2>
                  <p className="file-meta">
                    {summary.sourceFileName} · {summary.sourceKind.toUpperCase()}
                  </p>
                </div>

                <div className="btn-row">
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={handleReExportObz}
                  >
                    <Download size={18} aria-hidden="true" />
                    {strings.exportObzButton}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={handleReExportObf}
                  >
                    <FileArchive size={18} aria-hidden="true" />
                    {strings.exportObfButton}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={handleReset}
                  >
                    {strings.clearFileButton}
                  </button>
                </div>
              </div>

              <dl className="stats-grid">
                <div className="stat-item">
                  <dt>{strings.statLocale}</dt>
                  <dd>{summary.locale}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statGrid}</dt>
                  <dd>
                    {summary.rows} × {summary.columns}
                    {summary.pageRows && summary.pageRows < summary.rows
                      ? ` (${summary.pageRows}/p)`
                      : ''}
                  </dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statBoards}</dt>
                  <dd>{summary.boardCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statTiles}</dt>
                  <dd>{summary.tileCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statHidden}</dt>
                  <dd>{summary.hiddenTileCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statImages}</dt>
                  <dd>{summary.imageEntryCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statSounds}</dt>
                  <dd>{summary.soundEntryCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statDrawables}</dt>
                  <dd>{summary.virtualDrawableCount}</dd>
                </div>
                <div className="stat-item">
                  <dt>{strings.statExtraEntries}</dt>
                  <dd>{summary.extraEntryCount}</dd>
                </div>
              </dl>
            </section>

            <section className="card" aria-labelledby="boards-heading">
              <h2 id="boards-heading" className="section-heading">
                {strings.boardsHeading}
              </h2>
              <div className="table-wrap">
                <table className="boards-table">
                  <thead>
                    <tr>
                      <th scope="col">{strings.tableColBoard}</th>
                      <th scope="col">{strings.tableColPath}</th>
                      <th scope="col">{strings.tableColGrid}</th>
                      <th scope="col">{strings.tableColTiles}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {summary.boards.map((item) => (
                      <tr key={item.id}>
                        <td>
                          <strong>{item.name}</strong>
                          {(item.isRoot || item.isPinnedCore) && (
                            <span className="inline-tags">
                              {item.isRoot && <span className="tag">{strings.badgeRoot}</span>}
                              {item.isPinnedCore && (
                                <span className="tag">{strings.badgePinnedCore}</span>
                              )}
                            </span>
                          )}
                        </td>
                        <td className="mono">{item.path}</td>
                        <td>
                          {item.rows} × {item.columns}
                        </td>
                        <td>
                          {item.tileCount}
                          {item.hiddenTileCount > 0 ? ` (${item.hiddenTileCount} ${strings.statHidden.toLowerCase()})` : ''}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>

            <section className="card" aria-labelledby="extensions-heading">
              <h2 id="extensions-heading" className="section-heading">
                {strings.extensionsHeading} ({summary.extensionKeysDetected.length})
              </h2>
              {summary.extensionKeysDetected.length === 0 ? (
                <p className="brand-subtitle">{strings.noExtensionsFound}</p>
              ) : (
                <ul className="ext-list">
                  {summary.extensionKeysDetected.map((key) => (
                    <li key={key} className="ext-chip">
                      {key}
                    </li>
                  ))}
                </ul>
              )}
            </section>
          </>
        )}

        <section className="card roadmap-note" aria-labelledby="roadmap-heading">
          <h2 id="roadmap-heading">{strings.milestone0BTitle}</h2>
          <p>{strings.milestone0BNote}</p>
        </section>
      </main>

      <footer className="footer">{strings.footerText}</footer>
    </div>
  );
}
