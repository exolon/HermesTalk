import type { ObzDocument } from '../codec/types';
import type { DriveFileLink } from '../drive/driveTypes';
import { hashBytes, hashString } from './contentHash';
import {
  DEFAULT_DRAFT_DB_NAME,
  openEditorDb,
  sanitizeDriveLink,
  SNAPSHOT_BLOBS_STORE_NAME,
  SNAPSHOTS_STORE_NAME,
  type SnapshotDocumentJson,
  type SnapshotReason,
  type StoredSnapshotBlobRecord,
  type StoredSnapshotRecord,
} from './draftStore';

export type { SnapshotReason };

export const MAX_UNPINNED_SNAPSHOTS = 5;
export const MAX_SNAPSHOT_BLOB_BYTES = 50 * 1024 * 1024; // 50 MB

export interface SnapshotSummary {
  id: string;
  createdAt: number;
  reason: SnapshotReason;
  pinned: boolean;
  boardCount: number;
  tileCount: number;
  sourceFileName: string;
  title: string;
  contentHash: string;
}

export interface RestoredSnapshot {
  doc: ObzDocument;
  activeBoardId: string | null;
  driveLink: DriveFileLink | null;
  summary: SnapshotSummary;
}

export interface SaveSnapshotParams {
  doc: ObzDocument;
  activeBoardId: string | null;
  reason: SnapshotReason;
  pinned?: boolean;
  driveLink?: DriveFileLink | null;
}

export interface SaveSnapshotOptions {
  dbName?: string;
  maxUnpinned?: number;
  maxTotalBlobBytes?: number;
  now?: () => number;
  forceFallbackHash?: boolean;
}

export interface SaveSnapshotResult {
  saved: boolean;
  summary?: SnapshotSummary;
  skipped?: boolean;
  quotaExceeded?: boolean;
  evictedForBudget?: boolean;
}

export interface SnapshotStorageStats {
  snapshotCount: number;
  blobCount: number;
  totalBlobBytes: number;
}

let snapshotSeq = 0;

function generateSnapshotId(createdAt: number): string {
  snapshotSeq = (snapshotSeq + 1) % 1_000_000;
  const seqPart = snapshotSeq.toString(36).padStart(4, '0');
  const timePart = Math.max(0, createdAt).toString(36).padStart(10, '0');
  const randPart =
    typeof globalThis.crypto?.randomUUID === 'function'
      ? globalThis.crypto.randomUUID().slice(0, 8)
      : Math.random().toString(36).slice(2, 10);
  return `snap_${timePart}_${seqPart}_${randPart}`;
}

function compareNewestFirst(a: StoredSnapshotRecord, b: StoredSnapshotRecord): number {
  if (b.createdAt !== a.createdAt) return b.createdAt - a.createdAt;
  return b.id.localeCompare(a.id);
}

function toSummary(record: StoredSnapshotRecord): SnapshotSummary {
  return {
    id: record.id,
    createdAt: record.createdAt,
    reason: record.reason,
    pinned: record.pinned,
    boardCount: record.boardCount,
    tileCount: record.tileCount,
    sourceFileName: record.sourceFileName,
    title: record.title,
    contentHash: record.contentHash,
  };
}

function countTilesInDoc(doc: ObzDocument): number {
  let total = 0;
  for (const board of Object.values(doc.boardsById)) {
    total += board.buttons?.length ?? 0;
  }
  return total;
}

function extractDocJson(doc: ObzDocument): SnapshotDocumentJson {
  return {
    sourceKind: doc.sourceKind,
    sourceFileName: doc.sourceFileName,
    manifest: doc.manifest,
    hasManifestInSource: doc.hasManifestInSource,
    styles: doc.styles,
    hasStylesInSource: doc.hasStylesInSource,
    boardsById: doc.boardsById,
    boardPathsById: doc.boardPathsById,
    rootBoardId: doc.rootBoardId,
  };
}

function normalizeBlobBytes(raw: Uint8Array | ArrayBuffer): Uint8Array {
  return raw instanceof Uint8Array ? raw : new Uint8Array(raw);
}

export function isQuotaExceededError(err: unknown): boolean {
  if (!err || typeof err !== 'object') return false;
  const candidate = err as {
    name?: unknown;
    code?: unknown;
    message?: unknown;
    cause?: unknown;
  };
  if (
    candidate.name === 'QuotaExceededError' ||
    candidate.name === 'NS_ERROR_DOM_QUOTA_REACHED' ||
    candidate.code === 22 ||
    candidate.code === 1014
  ) {
    return true;
  }
  if (typeof candidate.message === 'string' && /quota/i.test(candidate.message)) {
    return true;
  }
  if (candidate.cause && isQuotaExceededError(candidate.cause)) {
    return true;
  }
  return false;
}

function computeReferencedBytes(
  snapshots: StoredSnapshotRecord[],
  blobSizesByHash: Map<string, number>,
): number {
  const uniqueHashes = new Set<string>();
  for (const snap of snapshots) {
    for (const hash of Object.values(snap.binaryRefs)) {
      uniqueHashes.add(hash);
    }
  }
  let total = 0;
  for (const hash of uniqueHashes) {
    total += blobSizesByHash.get(hash) ?? 0;
  }
  return total;
}

export async function saveSnapshot(
  params: SaveSnapshotParams,
  options: SaveSnapshotOptions = {},
): Promise<SaveSnapshotResult> {
  const dbName = options.dbName ?? DEFAULT_DRAFT_DB_NAME;
  const maxUnpinned = options.maxUnpinned ?? MAX_UNPINNED_SNAPSHOTS;
  const maxTotalBlobBytes = options.maxTotalBlobBytes ?? MAX_SNAPSHOT_BLOB_BYTES;
  const now = options.now ?? Date.now;
  const hashOpts = options.forceFallbackHash ? { forceFallback: true } : undefined;

  const { doc, activeBoardId, reason } = params;
  const pinned = params.pinned ?? reason === 'on-open';
  const createdAt = now();

  // Compute all content hashes BEFORE opening the IndexedDB transaction so microtasks never auto-commit it.
  const binaryRefs: Record<string, string> = {};
  const uniqueBlobs = new Map<string, Uint8Array>();
  const entryPaths = Object.keys(doc.binaryEntries).sort();
  for (const path of entryPaths) {
    const raw = doc.binaryEntries[path];
    if (!raw) continue;
    const bytes = normalizeBlobBytes(raw);
    const hash = await hashBytes(bytes, hashOpts);
    binaryRefs[path] = hash;
    if (!uniqueBlobs.has(hash)) {
      uniqueBlobs.set(hash, bytes);
    }
  }

  const docJson = extractDocJson(doc);
  const contentHash = await hashString(JSON.stringify({ docJson, binaryRefs }), hashOpts);
  const rootBoard = doc.boardsById[doc.rootBoardId];
  const record: StoredSnapshotRecord = {
    id: generateSnapshotId(createdAt),
    createdAt,
    reason,
    pinned,
    boardCount: Object.keys(doc.boardsById).length,
    tileCount: countTilesInDoc(doc),
    sourceFileName: doc.sourceFileName,
    title: rootBoard?.name?.trim() || doc.sourceFileName,
    activeBoardId,
    driveLink: sanitizeDriveLink(params.driveLink),
    docJson,
    binaryRefs,
    contentHash,
  };

  let db;
  try {
    db = await openEditorDb(dbName);
  } catch (err) {
    if (isQuotaExceededError(err)) {
      return { saved: false, quotaExceeded: true };
    }
    throw err;
  }

  try {
    const tx = db.transaction([SNAPSHOTS_STORE_NAME, SNAPSHOT_BLOBS_STORE_NAME], 'readwrite');
    const snapStore = tx.objectStore(SNAPSHOTS_STORE_NAME);
    const blobStore = tx.objectStore(SNAPSHOT_BLOBS_STORE_NAME);

    const existingSnapshots = await snapStore.getAll();
    existingSnapshots.sort(compareNewestFirst);

    // Periodic checkpoints skip if content is identical to the latest stored snapshot.
    if (reason === 'periodic' && existingSnapshots[0]?.contentHash === contentHash) {
      await tx.done;
      return { saved: false, skipped: true };
    }

    // Store deduplicated blobs only if not already present.
    for (const [hash, bytes] of uniqueBlobs.entries()) {
      const existingKey = await blobStore.getKey(hash);
      if (existingKey === undefined) {
        const blobRecord: StoredSnapshotBlobRecord = {
          hash,
          bytes,
          byteLength: bytes.byteLength,
        };
        await blobStore.put(blobRecord);
      }
    }

    // Keep at most 1 pinned 'on-open' snapshot for the active document.
    if (pinned) {
      for (const existing of existingSnapshots) {
        if (existing.pinned) {
          await snapStore.delete(existing.id);
        }
      }
    }

    await snapStore.put(record);

    // Apply rolling cap and blob byte budget.
    const allAfter = await snapStore.getAll();
    allAfter.sort(compareNewestFirst);

    const pinnedList = allAfter.filter((s) => s.pinned);
    const unpinnedList = allAfter.filter((s) => !s.pinned);

    while (unpinnedList.length > maxUnpinned) {
      const oldest = unpinnedList.pop();
      if (oldest) {
        await snapStore.delete(oldest.id);
      }
    }

    // Build size lookup for referenced blobs to enforce the total byte budget.
    const allBlobs = await blobStore.getAll();
    const blobSizesByHash = new Map<string, number>();
    for (const blob of allBlobs) {
      blobSizesByHash.set(
        blob.hash,
        typeof blob.byteLength === 'number'
          ? blob.byteLength
          : normalizeBlobBytes(blob.bytes).byteLength,
      );
    }

    let surviving = [...pinnedList, ...unpinnedList];
    while (
      unpinnedList.length > 0 &&
      computeReferencedBytes(surviving, blobSizesByHash) > maxTotalBlobBytes
    ) {
      const oldest = unpinnedList.pop();
      if (oldest) {
        await snapStore.delete(oldest.id);
      }
      surviving = [...pinnedList, ...unpinnedList];
    }

    // Garbage-collect any blobs not referenced by surviving snapshots.
    const referencedHashes = new Set<string>();
    for (const snap of surviving) {
      for (const hash of Object.values(snap.binaryRefs)) {
        referencedHashes.add(hash);
      }
    }
    for (const blob of allBlobs) {
      if (!referencedHashes.has(blob.hash)) {
        await blobStore.delete(blob.hash);
      }
    }

    await tx.done;

    const survived = surviving.some((s) => s.id === record.id);
    if (!survived) {
      return { saved: false, evictedForBudget: true };
    }
    return { saved: true, summary: toSummary(record) };
  } catch (err) {
    if (isQuotaExceededError(err)) {
      return { saved: false, quotaExceeded: true };
    }
    throw err;
  } finally {
    db.close();
  }
}

export async function listSnapshots(
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<SnapshotSummary[]> {
  const db = await openEditorDb(dbName);
  try {
    const records = await db.getAll(SNAPSHOTS_STORE_NAME);
    records.sort(compareNewestFirst);
    return records.map(toSummary);
  } finally {
    db.close();
  }
}

export async function loadSnapshotById(
  snapshotId: string,
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<RestoredSnapshot | null> {
  const db = await openEditorDb(dbName);
  try {
    const tx = db.transaction([SNAPSHOTS_STORE_NAME, SNAPSHOT_BLOBS_STORE_NAME], 'readonly');
    const record = await tx.objectStore(SNAPSHOTS_STORE_NAME).get(snapshotId);
    if (!record) return null;

    const blobStore = tx.objectStore(SNAPSHOT_BLOBS_STORE_NAME);
    const binaryEntries: Record<string, Uint8Array> = {};
    const fetchedByHash = new Map<string, Uint8Array>();

    for (const [path, hash] of Object.entries(record.binaryRefs ?? {})) {
      let bytes = fetchedByHash.get(hash);
      if (!bytes) {
        const blobRecord = await blobStore.get(hash);
        if (blobRecord?.bytes) {
          bytes = normalizeBlobBytes(blobRecord.bytes);
          fetchedByHash.set(hash, bytes);
        }
      }
      if (bytes) {
        binaryEntries[path] = bytes;
      }
    }

    await tx.done;

    const doc: ObzDocument = {
      ...record.docJson,
      binaryEntries,
    };

    return {
      doc,
      activeBoardId: record.activeBoardId,
      driveLink: sanitizeDriveLink(record.driveLink),
      summary: toSummary(record),
    };
  } finally {
    db.close();
  }
}

export async function clearSnapshotHistory(
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<void> {
  const db = await openEditorDb(dbName);
  try {
    const tx = db.transaction([SNAPSHOTS_STORE_NAME, SNAPSHOT_BLOBS_STORE_NAME], 'readwrite');
    await tx.objectStore(SNAPSHOTS_STORE_NAME).clear();
    await tx.objectStore(SNAPSHOT_BLOBS_STORE_NAME).clear();
    await tx.done;
  } finally {
    db.close();
  }
}

export async function getSnapshotStorageStats(
  dbName: string = DEFAULT_DRAFT_DB_NAME,
): Promise<SnapshotStorageStats> {
  const db = await openEditorDb(dbName);
  try {
    const tx = db.transaction([SNAPSHOTS_STORE_NAME, SNAPSHOT_BLOBS_STORE_NAME], 'readonly');
    const snapshots = await tx.objectStore(SNAPSHOTS_STORE_NAME).getAll();
    const blobs = await tx.objectStore(SNAPSHOT_BLOBS_STORE_NAME).getAll();
    await tx.done;

    let totalBlobBytes = 0;
    for (const blob of blobs) {
      totalBlobBytes +=
        typeof blob.byteLength === 'number'
          ? blob.byteLength
          : normalizeBlobBytes(blob.bytes).byteLength;
    }

    return {
      snapshotCount: snapshots.length,
      blobCount: blobs.length,
      totalBlobBytes,
    };
  } finally {
    db.close();
  }
}
