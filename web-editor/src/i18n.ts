export type UiLocale = 'el' | 'en';

export interface UiStrings {
  skipToMain: string;
  appTitle: string;
  appSubtitle: string;
  milestoneBadge: string;
  languageLabel: string;
  dropzoneTitle: string;
  dropzoneHint: string;
  chooseFileButton: string;
  supportedFormats: string;
  privacyLine: string;
  summaryHeading: string;
  boardsHeading: string;
  extensionsHeading: string;
  exportObzButton: string;
  exportObfButton: string;
  clearFileButton: string;
  statLocale: string;
  statGrid: string;
  statBoards: string;
  statTiles: string;
  statHidden: string;
  statImages: string;
  statSounds: string;
  statDrawables: string;
  statExtraEntries: string;
  badgeRoot: string;
  badgePinnedCore: string;
  noExtensionsFound: string;
  tableColBoard: string;
  tableColPath: string;
  tableColGrid: string;
  tableColTiles: string;
  milestone0BTitle: string;
  milestone0BNote: string;
  statusLoaded: (fileName: string, boards: number, tiles: number) => string;
  statusExported: (fileName: string) => string;
  errorInvalid: string;
  errorZipSlip: string;
  errorTooLarge: string;
  errorTooManyEntries: string;
  footerText: string;
}

const EL: UiStrings = {
  skipToMain: 'Μετάβαση στο κύριο περιεχόμενο',
  appTitle: 'Επεξεργαστής Πινάκων HermesTalk',
  appSubtitle: 'Εργαλείο επεξεργασίας .obf / .obz 100% στον browser, χωρίς server',
  milestoneBadge: 'Ορόσημο 0A · Επαλήθευση .obf/.obz',
  languageLabel: 'Γλώσσα διεπαφής',
  dropzoneTitle: 'Σύρετε ένα αρχείο .obz ή .obf εδώ',
  dropzoneHint: 'ή επιλέξτε ένα τοπικό αντίγραφο από τον υπολογιστή ή το tablet σας.',
  chooseFileButton: 'Επιλογή αρχείου .obz / .obf',
  supportedFormats: 'Υποστηρίζει Open Board Format 0.1 (.obz, .obf) · Έως 250 MB / 2.000 εγγραφές',
  privacyLine: 'Όλα παραμένουν τοπικά στον browser σας — χωρίς μεταφόρτωση, χωρίς cookies, χωρίς analytics.',
  summaryHeading: 'Σύνοψη Πίνακα',
  boardsHeading: 'Πίνακες & Φάκελοι',
  extensionsHeading: 'Κλειδιά Επεκτάσεων που Εντοπίστηκαν',
  exportObzButton: 'Επανεξαγωγή .obz',
  exportObfButton: 'Επανεξαγωγή .obf',
  clearFileButton: 'Άνοιγμα άλλου αρχείου',
  statLocale: 'Γλώσσα',
  statGrid: 'Πλέγμα (Αρχική)',
  statBoards: 'Πίνακες',
  statTiles: 'Πλακίδια',
  statHidden: 'Κρυφά',
  statImages: 'Εικόνες ZIP',
  statSounds: 'Ήχοι ZIP',
  statDrawables: 'Εικονίδια drawable/',
  statExtraEntries: 'Επιπλέον αρχεία ZIP',
  badgeRoot: 'Αρχική',
  badgePinnedCore: 'Καρφιτσωμένος Πυρήνας',
  noExtensionsFound: 'Δεν εντοπίστηκαν κλειδιά ext_* σε αυτό το αρχείο.',
  tableColBoard: 'Πίνακας',
  tableColPath: 'Διαδρομή',
  tableColGrid: 'Πλέγμα',
  tableColTiles: 'Πλακίδια',
  milestone0BTitle: 'Επόμενο βήμα — Ορόσημο 0B',
  milestone0BNote:
    'Το Ορόσημο 0B θα προσθέσει οπτική επεξεργασία πλακιδίων, μεταφορά/ανταλλαγή (drag-and-drop Swap/Shift), περικοπή εικόνας 1:1 (<=1024px WebP) και αυτόματη αποθήκευση IndexedDB.',
  statusLoaded: (fileName, boards, tiles) =>
    `Φορτώθηκε το «${fileName}»: ${boards} πίνακες, ${tiles} πλακίδια.`,
  statusExported: (fileName) => `Εξήχθη το «${fileName}» χωρίς απώλειες.`,
  errorInvalid: 'Το αρχείο δεν είναι έγκυρο .obz ή .obf.',
  errorZipSlip: 'Απορρίφθηκε για λόγους ασφαλείας (μη ασφαλής διαδρομή μέσα στο ZIP).',
  errorTooLarge: 'Το αρχείο υπερβαίνει το όριο ασφαλείας των 250 MB αποσυμπιεσμένων δεδομένων.',
  errorTooManyEntries: 'Το αρχείο ZIP υπερβαίνει το όριο των 2.000 εγγραφών.',
  footerText: 'HermesTalk AAC · Τοπική επεξεργασία στον browser · Μηδενικός backend',
};

const EN: UiStrings = {
  skipToMain: 'Skip to main content',
  appTitle: 'HermesTalk Web Board Editor',
  appSubtitle: 'Offline-first client-side .obf / .obz board tool with zero backend',
  milestoneBadge: 'Milestone 0A · Lossless .obf/.obz Codec',
  languageLabel: 'Interface language',
  dropzoneTitle: 'Drop a local .obz or .obf file here',
  dropzoneHint: 'or pick a backup exported from HermesTalk on your computer or tablet.',
  chooseFileButton: 'Choose .obz / .obf file',
  supportedFormats: 'Supports Open Board Format 0.1 (.obz, .obf) · Up to 250 MB / 2,000 entries',
  privacyLine: 'Everything stays locally in your browser — zero uploads, zero cookies, zero analytics.',
  summaryHeading: 'Boardset Summary',
  boardsHeading: 'Boards & Folders',
  extensionsHeading: 'Detected Extension Keys',
  exportObzButton: 'Re-export .obz',
  exportObfButton: 'Re-export .obf',
  clearFileButton: 'Open another file',
  statLocale: 'Locale',
  statGrid: 'Root Grid',
  statBoards: 'Boards',
  statTiles: 'Tiles',
  statHidden: 'Hidden',
  statImages: 'ZIP Images',
  statSounds: 'ZIP Sounds',
  statDrawables: 'Virtual drawable/',
  statExtraEntries: 'Extra ZIP Entries',
  badgeRoot: 'Root',
  badgePinnedCore: 'Pinned Core',
  noExtensionsFound: 'No ext_* keys detected in this file.',
  tableColBoard: 'Board',
  tableColPath: 'Path',
  tableColGrid: 'Grid',
  tableColTiles: 'Tiles',
  milestone0BTitle: 'Up next — Milestone 0B',
  milestone0BNote:
    'Milestone 0B will add visual tile editing, drag-and-drop Swap/Shift reordering, built-in 1:1 image cropper (<=1024px WebP), and IndexedDB autosave with draft recovery.',
  statusLoaded: (fileName, boards, tiles) =>
    `Loaded "${fileName}": ${boards} board(s), ${tiles} tile(s).`,
  statusExported: (fileName) => `Exported "${fileName}" losslessly.`,
  errorInvalid: 'The selected file is not a valid .obz or .obf board.',
  errorZipSlip: 'Blocked for security: unsafe path detected inside the ZIP archive.',
  errorTooLarge: 'Archive exceeds the 250 MB uncompressed safety limit.',
  errorTooManyEntries: 'Archive exceeds the 2,000 ZIP entry safety limit.',
  footerText: 'HermesTalk AAC · Local browser processing · Zero backend',
};

export function getUiStrings(locale: UiLocale): UiStrings {
  return locale === 'el' ? EL : EN;
}

export function detectInitialLocale(): UiLocale {
  try {
    const saved = window.localStorage.getItem('hermestalk_editor_locale');
    if (saved === 'el' || saved === 'en') return saved;
  } catch {
    // Ignore storage restriction errors
  }
  const navLang = typeof navigator !== 'undefined' ? navigator.language.toLowerCase() : 'el';
  return navLang.startsWith('el') ? 'el' : 'en';
}
