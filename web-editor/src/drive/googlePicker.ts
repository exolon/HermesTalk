import type { UiLocale } from '../i18n';
import { DriveError, type GoogleWindowGlobals, type PickedDriveFile } from './driveTypes';

export const DRIVE_PICKER_MIME_TYPES =
  'application/zip,application/x-zip,application/x-zip-compressed,application/octet-stream,application/json,application/vnd.openboard.obz,application/vnd.openboard.obf';

export interface PickDriveFileOptions {
  accessToken: string;
  apiKey: string;
  appId: string;
  locale: UiLocale;
  origin?: string;
  win?: GoogleWindowGlobals;
}

function getDefaultWindow(): GoogleWindowGlobals {
  return globalThis as unknown as GoogleWindowGlobals;
}

export function pickDriveBoardFile(
  options: PickDriveFileOptions,
): Promise<PickedDriveFile | null> {
  const win = options.win ?? getDefaultWindow();
  const pickerNs = win.google?.picker;
  if (!pickerNs) {
    return Promise.reject(
      new DriveError('SCRIPT_LOAD_FAILED', 'Google Picker API is not loaded.'),
    );
  }

  const origin = options.origin ?? win.location?.origin ?? '';

  return new Promise<PickedDriveFile | null>((resolve) => {
    const myDriveView = new pickerNs.DocsView(pickerNs.ViewId.DOCS)
      .setIncludeFolders(true)
      .setMimeTypes(DRIVE_PICKER_MIME_TYPES);
    myDriveView.setOwnedByMe?.(true);

    const sharedWithMeView = new pickerNs.DocsView(pickerNs.ViewId.DOCS)
      .setIncludeFolders(true)
      .setMimeTypes(DRIVE_PICKER_MIME_TYPES);
    sharedWithMeView.setOwnedByMe?.(false);

    const builder = new pickerNs.PickerBuilder()
      .addView(myDriveView)
      .addView(sharedWithMeView)
      .setOAuthToken(options.accessToken)
      .setDeveloperKey(options.apiKey)
      .setAppId(options.appId)
      .setOrigin(origin)
      .setLocale(options.locale)
      .setCallback((data) => {
        if (data.action === pickerNs.Action.PICKED) {
          const picked = data.docs?.[0];
          if (!picked?.id) {
            resolve(null);
            return;
          }
          resolve({
            fileId: picked.id,
            name: picked.name || 'board.obz',
            mimeType: picked.mimeType ?? '',
          });
        } else if (data.action === pickerNs.Action.CANCEL) {
          resolve(null);
        }
      });

    const picker = builder.build();
    picker.setVisible(true);
  });
}
