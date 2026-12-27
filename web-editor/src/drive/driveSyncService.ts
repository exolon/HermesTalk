import type { UiLocale } from '../i18n';
import {
  createObzFile,
  downloadFileBytes,
  downloadRevisionBytes,
  getFileMetadata,
  listFileRevisions,
  pinRevisionKeepForever,
  updateObzFile,
  type FetchLike,
} from './driveClient';
import { getDriveConfig, type DriveConfig } from './driveConfig';
import {
  DriveError,
  type DriveConflictInfo,
  type DriveFileLink,
  type DriveFileMetadata,
  type DriveRevisionMetadata,
  type DriveSaveMode,
  type GoogleWindowGlobals,
} from './driveTypes';
import { clearDriveSession, withDriveAuthRetry, type GisAuthDeps } from './gisAuth';
import { pickDriveBoardFile } from './googlePicker';
import { ensureGoogleApisLoaded, type ScriptLoaderDeps } from './googleScriptLoader';

export interface DriveOpenResult {
  bytes: Uint8Array;
  fileName: string;
  format: 'obz' | 'obf';
  /** Linked Drive file metadata for `.obz` files; always `null` for `.obf` so an `.obf` is never overwritten with a ZIP. */
  driveLink: DriveFileLink | null;
}

export type DriveSaveResult =
  | { status: 'saved'; link: DriveFileLink }
  | { status: 'conflict'; conflict: DriveConflictInfo }
  | { status: 'not-found' };

export interface DriveReloadResult {
  bytes: Uint8Array;
  fileName: string;
  driveLink: DriveFileLink;
}

export interface DriveRevisionRestoreResult {
  bytes: Uint8Array;
  fileName: string;
  pinnedKeepForever: boolean;
}

export interface DriveSyncDeps {
  config?: DriveConfig | null;
  win?: GoogleWindowGlobals;
  fetchImpl?: FetchLike;
  now?: () => number;
  loaderDeps?: ScriptLoaderDeps;
  skipScriptLoad?: boolean;
}

function buildAuthDeps(deps?: DriveSyncDeps): GisAuthDeps {
  return {
    win: deps?.win,
    config: deps?.config,
    now: deps?.now,
  };
}

function ensureObzExtension(rawName: string): string {
  const trimmed = rawName.trim().replace(/\.(obz|obf|zip)$/i, '') || 'hermestalk-board';
  return `${trimmed}.obz`;
}

function detectDriveBoardFormat(fileName: string, mimeType: string): 'obz' | 'obf' {
  const lowerName = fileName.trim().toLowerCase();
  if (lowerName.endsWith('.obf') || lowerName.endsWith('.json')) {
    return 'obf';
  }
  if (lowerName.endsWith('.obz') || lowerName.endsWith('.zip')) {
    return 'obz';
  }
  if (mimeType.toLowerCase() === 'application/json') {
    return 'obf';
  }
  return 'obz';
}

function metadataToFileLink(meta: DriveFileMetadata, syncedAt: number): DriveFileLink {
  return {
    fileId: meta.id,
    fileName: meta.name,
    headRevisionId: meta.headRevisionId ?? null,
    modifiedTime: meta.modifiedTime ?? null,
    md5Checksum: meta.md5Checksum ?? null,
    syncedAt,
  };
}

export function hasRemoteDiverged(localLink: DriveFileLink, remoteMeta: DriveFileMetadata): boolean {
  if (localLink.headRevisionId && remoteMeta.headRevisionId) {
    return localLink.headRevisionId !== remoteMeta.headRevisionId;
  }
  if (localLink.modifiedTime && remoteMeta.modifiedTime) {
    return localLink.modifiedTime !== remoteMeta.modifiedTime;
  }
  return false;
}

async function ensureReady(deps?: DriveSyncDeps): Promise<DriveConfig> {
  const config = deps?.config !== undefined ? deps.config : getDriveConfig();
  if (!config) {
    throw new DriveError('NOT_CONFIGURED', 'Google Drive is not configured.');
  }
  if (!deps?.skipScriptLoad) {
    await ensureGoogleApisLoaded(deps?.loaderDeps ?? { win: deps?.win });
  }
  return config;
}

export async function openBoardFromDrive(
  locale: UiLocale,
  deps?: DriveSyncDeps,
): Promise<DriveOpenResult | null> {
  const config = await ensureReady(deps);
  const authDeps = buildAuthDeps(deps);
  const now = deps?.now ?? Date.now;

  const picked = await withDriveAuthRetry(async (accessToken) => {
    return await pickDriveBoardFile({
      accessToken,
      apiKey: config.apiKey,
      appId: config.appId,
      locale,
      win: deps?.win,
    });
  }, authDeps);

  if (!picked) {
    return null;
  }

  return await withDriveAuthRetry(async (accessToken) => {
    const meta = await getFileMetadata(accessToken, picked.fileId, deps?.fetchImpl);
    if (meta.trashed) {
      throw new DriveError('NOT_FOUND', 'Selected Google Drive file is in Trash.', 404);
    }
    const bytes = await downloadFileBytes(accessToken, picked.fileId, {
      expectedSize: meta.size,
      fetchImpl: deps?.fetchImpl,
    });
    const fileName = meta.name || picked.name;
    const format = detectDriveBoardFormat(fileName, meta.mimeType || picked.mimeType);
    const driveLink = format === 'obz' ? metadataToFileLink(meta, now()) : null;

    return { bytes, fileName, format, driveLink };
  }, authDeps);
}

export async function saveObzToDrive(params: {
  getBytes: () => Uint8Array;
  fileName: string;
  currentLink: DriveFileLink | null;
  mode: DriveSaveMode;
  deps?: DriveSyncDeps;
}): Promise<DriveSaveResult> {
  const { getBytes, currentLink, mode, deps } = params;
  await ensureReady(deps);
  const authDeps = buildAuthDeps(deps);
  const now = deps?.now ?? Date.now;
  const obzFileName = ensureObzExtension(params.fileName);

  return await withDriveAuthRetry(async (accessToken) => {
    if (mode === 'save' && currentLink) {
      let remoteMeta: DriveFileMetadata;
      try {
        remoteMeta = await getFileMetadata(accessToken, currentLink.fileId, deps?.fetchImpl);
      } catch (err) {
        if (err instanceof DriveError && err.code === 'NOT_FOUND') {
          return { status: 'not-found' };
        }
        throw err;
      }

      if (remoteMeta.trashed) {
        return { status: 'not-found' };
      }

      if (hasRemoteDiverged(currentLink, remoteMeta)) {
        return {
          status: 'conflict',
          conflict: {
            localLink: currentLink,
            remoteFileName: remoteMeta.name || currentLink.fileName,
            remoteHeadRevisionId: remoteMeta.headRevisionId ?? null,
            remoteModifiedTime: remoteMeta.modifiedTime ?? null,
          },
        };
      }

      // Note: Drive REST v3 PATCH does not support server-side If-Match locks,
      // so a small TOCTOU window remains between the metadata check above and this upload.
      const bytes = getBytes();
      const updated = await updateObzFile(
        accessToken,
        currentLink.fileId,
        obzFileName,
        bytes,
        deps?.fetchImpl,
      );
      return { status: 'saved', link: metadataToFileLink(updated, now()) };
    }

    if (mode === 'overwrite' && currentLink) {
      const bytes = getBytes();
      try {
        const updated = await updateObzFile(
          accessToken,
          currentLink.fileId,
          obzFileName,
          bytes,
          deps?.fetchImpl,
        );
        return { status: 'saved', link: metadataToFileLink(updated, now()) };
      } catch (err) {
        if (err instanceof DriveError && err.code === 'NOT_FOUND') {
          return { status: 'not-found' };
        }
        throw err;
      }
    }

    const bytes = getBytes();
    const created = await createObzFile(accessToken, obzFileName, bytes, deps?.fetchImpl);
    return { status: 'saved', link: metadataToFileLink(created, now()) };
  }, authDeps);
}

export async function reloadBoardFromDrive(
  link: DriveFileLink,
  deps?: DriveSyncDeps,
): Promise<DriveReloadResult> {
  await ensureReady(deps);
  const authDeps = buildAuthDeps(deps);
  const now = deps?.now ?? Date.now;

  return await withDriveAuthRetry(async (accessToken) => {
    const meta = await getFileMetadata(accessToken, link.fileId, deps?.fetchImpl);
    if (meta.trashed) {
      throw new DriveError('NOT_FOUND', 'Google Drive file is in Trash.', 404);
    }
    const bytes = await downloadFileBytes(accessToken, link.fileId, {
      expectedSize: meta.size,
      fetchImpl: deps?.fetchImpl,
    });
    return {
      bytes,
      fileName: meta.name || link.fileName,
      driveLink: metadataToFileLink(meta, now()),
    };
  }, authDeps);
}

export async function listDriveBoardRevisions(
  link: DriveFileLink,
  deps?: DriveSyncDeps,
): Promise<DriveRevisionMetadata[]> {
  await ensureReady(deps);
  const authDeps = buildAuthDeps(deps);

  return await withDriveAuthRetry(async (accessToken) => {
    return await listFileRevisions(accessToken, link.fileId, deps?.fetchImpl);
  }, authDeps);
}

export async function restoreDriveBoardRevision(
  link: DriveFileLink,
  revision: DriveRevisionMetadata,
  deps?: DriveSyncDeps,
): Promise<DriveRevisionRestoreResult> {
  await ensureReady(deps);
  const authDeps = buildAuthDeps(deps);
  const fileName = revision.originalFilename?.trim() || link.fileName;

  return await withDriveAuthRetry(async (accessToken) => {
    // Check live remote headRevisionId so stale local links never download the wrong revision
    // or unnecessarily pin a newer remote head with keepForever.
    const meta = await getFileMetadata(accessToken, link.fileId, deps?.fetchImpl);
    if (meta.trashed) {
      throw new DriveError('NOT_FOUND', 'Google Drive file is in Trash.', 404);
    }

    const remoteHeadId = meta.headRevisionId ?? null;
    if (remoteHeadId && revision.id === remoteHeadId) {
      const bytes = await downloadFileBytes(accessToken, link.fileId, {
        expectedSize: revision.size ?? meta.size,
        fetchImpl: deps?.fetchImpl,
      });
      return {
        bytes,
        fileName,
        pinnedKeepForever: Boolean(revision.keepForever),
      };
    }

    // Older binary revisions require keepForever=true before Drive API v3 allows revisions.get?alt=media.
    if (!revision.keepForever) {
      await pinRevisionKeepForever(accessToken, link.fileId, revision.id, deps?.fetchImpl);
    }
    const bytes = await downloadRevisionBytes(accessToken, link.fileId, revision.id, {
      expectedSize: revision.size,
      fetchImpl: deps?.fetchImpl,
    });
    return {
      bytes,
      fileName,
      pinnedKeepForever: true,
    };
  }, authDeps);
}

export async function disconnectDriveSession(deps?: DriveSyncDeps): Promise<void> {
  await clearDriveSession(buildAuthDeps(deps));
}
