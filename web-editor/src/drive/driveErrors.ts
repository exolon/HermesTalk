import { ObzSecurityError } from '../codec/zipGuard';
import type { UiStrings } from '../i18n';
import type { DriveErrorCode } from './driveTypes';

export function extractDriveErrorCode(err: unknown): DriveErrorCode | null {
  if (err && typeof err === 'object' && 'code' in err) {
    const code = (err as { code?: unknown }).code;
    if (typeof code === 'string') {
      return code as DriveErrorCode;
    }
  }
  return null;
}

export function formatDriveError(err: unknown, strings: UiStrings): string | null {
  if (err instanceof ObzSecurityError) {
    switch (err.reason) {
      case 'ZIP_SLIP':
        return strings.errorZipSlip;
      case 'TOO_LARGE':
        return strings.errorTooLarge;
      case 'TOO_MANY_ENTRIES':
        return strings.errorTooManyEntries;
      default:
        return strings.errorInvalid;
    }
  }

  const code = extractDriveErrorCode(err);
  switch (code) {
    case 'AUTH_CANCELLED':
      return null;
    case 'SCRIPT_LOAD_FAILED':
      return strings.driveErrorScriptLoad;
    case 'SCOPE_DENIED':
      return strings.driveErrorScopeDenied;
    case 'FORBIDDEN':
      return strings.driveErrorForbidden;
    case 'QUOTA_EXCEEDED':
      return strings.driveErrorQuota;
    case 'NOT_FOUND':
      return strings.driveErrorNotFound;
    case 'NETWORK_ERROR':
      return strings.driveErrorNetwork;
    case 'FILE_TOO_LARGE':
      return strings.driveErrorTooLarge;
    case 'NOT_CONFIGURED':
      return null;
    default:
      return strings.driveErrorUnknown;
  }
}
