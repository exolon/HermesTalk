import { openDB, type DBSchema, type IDBPDatabase } from 'idb';
import type { ObzDocument } from '../codec/types';
import type { DriveFileLink } from '../drive/driveTypes';

export const DEFAULT_DRAFT_DB_NAME = 'hermestalk-web-editor-v1';
export const DRAFT_DB_VERSION = 2;
const DRAFT_STORE_NAME = 'drafts';
export const SNAPSHOTS_STORE_NAME = 'snapshots';
export const SNAPSHOT_BLOBS_STORE_NAME = 'snapshotBlobs';
const ACTIVE_DRAFT_KEY = 'active';

export type SnapshotReason =
  | 'on-open'
  | 'pre-delete'
  | 'pre-resize'
  | 'pre-replace'
  | 'pre-drive-reload'
  | 'pre-restore'
  | 'periodic';

export type SnapshotDocumentJson = Omit<ObzDocument, 'binaryEntries'>;

export interface StoredSnapshotRecord {
  id: string;
  createdAt: number;
  reason: SnapshotReason;
  pinned: boolean;
  boardCount: number;
  tileCount: number;
  sourceFileName: string;
  title: string;
  activeBoardId: string | null;
  driveLink: DriveFileLink | null;
  docJson: SnapshotDocumentJson;
  /** Maps archive entry path (e.g. "images/photo.webp") -> SHA-256 content hash. */
  binaryRefs: Record<string, string>;
  /** Fingerprint of docJson + binaryRefs for periodic checkpoint deduplication. */
  contentHash: string;
}

export interface StoredSnapshotBlobRecord {
  hash: string;
  bytes: Uint8Array;
  byteLength: number;
}

export interface StoredDraftRecord {
  id: typeof ACTIVE_DRAFT_KEY;
  doc: ObzDocument;
  activeBoardId: string | null;
  savedAt: number;
  dirty: boolean;
  /** Optional non-secret Google Drive file link metadata (never stores OAuth tokens). */
  driveLink?: DriveFileLink | null;
}

export interface DraftSummary {
  title: string;
  fileName: string;
  boardCount: number;
  savedAt: number;
}

export interface HermesEditorDb extends DBSchema {
  drafts: {
    key: string;
    value: StoredDraftRecord;
  };
  snapshots: {
    key: string;
    value: StoredSnapshotRecord;
    indexes: {
      'by-createdAt': number;
    };
  };
  snapshotBlobs: {
    key: string;
    value: StoredSnapshotBlobRecord;
  };
}

export function openEditorDb(dbName: string): Promise<IDBPDatabase<HermesEditorDb>> {
  return openDB<HermesEditorDb>(dbName, DRAFT_DB_VERSION, {
    upgrade(db) {
      if (!db.objectStoreNames.contains(DRAFT_STORE_NAME)) {
        db.createObjectStore(DRAFT_STORE_NAME, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(SNAPSHOTS_STORE_NAME)) {
        const snapStore = db.createObjectStore(SNAPSHOTS_STORE_NAME, { keyPath: 'id' });
        snapStore.createIndex('by-createdAt', 'createdAt');
      }
      if (!db.objectStoreNames.contains(SNAPSHOT_BLOBS_STORE_NAME)) {
        db.createObjectStore(SNAPSHOT_BLOBS_STORE_NAME, { keyPath: 'hash' });
      }
    },
  });
}

export function normalizeBinaryEntries(
  rawEntries: Record<string, Uint8Array | ArrayBuffer>,
): Record<string, Uint8Array> {
  const result: Record<string, Uint8Array> = {};
  for (const [key, value] of Object.entries(rawEntries)) {
    result[key] = value instanceof Uint8Array ? value : new Uint8Array(value);
  }
  return result;
}

export function sanitizeDriveLink(raw?: DriveFileLink | null): DriveFileLink | null {
  if (!raw || typeof raw.fileId !== 'string' || !raw.fileId.trim()) {
    return null;
  }
  return {
    fileId: raw.fileId,
    fileName: typeof raw.fileName === 'string' ? raw.fileName : 'board.obz',
    headRevisionId: typeof raw.headRevisionId === 'string' ? raw.headRevisionId : null,
    modifiedTime: typeof raw.modifiedTime === 'string' ? raw.modifiedTime : null,
    md5Checksum: typeof raw.md5Checksum === 'string' ? raw.md5Checksum : null,
    syncedAt: typeof raw.syncedAt === 'number' && Number.isFinite(raw.syncedAt) ? raw.syncedAt : 0,
  };
}

export async function saveDraft(
  doc: ObzDocument,
  activeBoardId: string | null,
  dirty: boolean,
  dbName: string = DEFAULT_DRAFT_DB_NAME,
  driveLink?: DriveFileLink | null,
): Promise<number> {
  const db = await openEditorDb(dbName);
  const savedAt = Date.now();
  try {
    const cleanDriveLink = sanitizeDriveLink(driveLink);
    const record: StoredDraftRecord = {
      id: ACTIVE_DRAFT_KEY,
      doc,
      activeBoardId,
      savedAt,
      dirty,
      ...(cleanDriveLink ? { driveLink: cleanDriveLink } : {}),
    };
    await db.put(DRAFT_STORE_NAME, record);
    return savedAt;
  } finally {
    db.close();
  }
}

export async function loadDraft(
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<StoredDraftRecord | null> {
  const db = await openEditorDb(dbName);
  try {
    const record = await db.get(DRAFT_STORE_NAME, ACTIVE_DRAFT_KEY);
    if (!record || !record.doc) return null;
    return {
      ...record,
      driveLink: sanitizeDriveLink(record.driveLink),
      doc: {
        ...record.doc,
        binaryEntries: normalizeBinaryEntries(record.doc.binaryEntries ?? {}),
      },
    };
  } finally {
    db.close();
  }
}

export async function getDraftSummary(
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<DraftSummary | null> {
  const record = await loadDraft(dbName);
  if (!record) return null;
  const rootBoard = record.doc.boardsById[record.doc.rootBoardId];
  return {
    title: rootBoard?.name?.trim() || record.doc.sourceFileName,
    fileName: record.doc.sourceFileName,
    boardCount: Object.keys(record.doc.boardsById).length,
    savedAt: record.savedAt,
  };
}

export async function clearDraft(dbName: string = DEFAULT_DRAFT_DB_NAME): Promise<void> {
  const db = await openEditorDb(dbName);
  try {
    await db.delete(DRAFT_STORE_NAME, ACTIVE_DRAFT_KEY);
  } finally {
    db.close();
  }
}
