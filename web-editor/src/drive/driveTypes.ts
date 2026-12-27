export interface DriveFileLink {
  fileId: string;
  fileName: string;
  headRevisionId: string | null;
  modifiedTime: string | null;
  md5Checksum?: string | null;
  syncedAt: number;
}

export interface DriveConflictInfo {
  localLink: DriveFileLink;
  remoteFileName: string;
  remoteHeadRevisionId: string | null;
  remoteModifiedTime: string | null;
}

export type DriveSaveMode = 'save' | 'save-copy' | 'overwrite';

export type DriveErrorCode =
  | 'NOT_CONFIGURED'
  | 'SCRIPT_LOAD_FAILED'
  | 'AUTH_CANCELLED'
  | 'SCOPE_DENIED'
  | 'TOKEN_EXPIRED'
  | 'FORBIDDEN'
  | 'QUOTA_EXCEEDED'
  | 'NOT_FOUND'
  | 'NETWORK_ERROR'
  | 'FILE_TOO_LARGE'
  | 'UNKNOWN';

export class DriveError extends Error {
  readonly code: DriveErrorCode;
  readonly status?: number;

  constructor(code: DriveErrorCode, message: string, status?: number) {
    super(message);
    this.name = 'DriveError';
    this.code = code;
    this.status = status;
  }
}

export interface DriveFileMetadata {
  id: string;
  name: string;
  mimeType?: string;
  size?: string;
  modifiedTime?: string;
  headRevisionId?: string;
  md5Checksum?: string;
  trashed?: boolean;
}

export interface DriveRevisionMetadata {
  id: string;
  modifiedTime: string;
  size?: string;
  keepForever?: boolean;
  lastModifyingUser?: {
    displayName?: string;
  };
  originalFilename?: string;
}

export interface PickedDriveFile {
  fileId: string;
  name: string;
  mimeType: string;
}

// Minimal ambient interfaces for Google Identity Services & Google Picker globals
export interface GisTokenResponse {
  access_token?: string;
  expires_in?: number | string;
  scope?: string;
  error?: string;
  error_description?: string;
}

export interface GisErrorResponse {
  type?: string;
  message?: string;
}

export interface GisTokenClient {
  requestAccessToken: (overrideConfig?: { prompt?: string }) => void;
}

export interface GisOAuth2Namespace {
  initTokenClient: (config: {
    client_id: string;
    scope: string;
    callback: (response: GisTokenResponse) => void;
    error_callback?: (error: GisErrorResponse) => void;
  }) => GisTokenClient;
  hasGrantedAllScopes?: (
    tokenResponse: GisTokenResponse,
    firstScope: string,
    ...restScopes: string[]
  ) => boolean;
  revoke?: (accessToken: string, done?: () => void) => void;
}

export interface GooglePickerDocument {
  id: string;
  name: string;
  mimeType?: string;
}

export interface GooglePickerResponse {
  action: string;
  docs?: GooglePickerDocument[];
}

export interface GooglePickerDocsView {
  setIncludeFolders: (include: boolean) => GooglePickerDocsView;
  setMimeTypes: (mimeTypes: string) => GooglePickerDocsView;
  setOwnedByMe?: (ownedByMe: boolean) => GooglePickerDocsView;
}

export interface GooglePickerInstance {
  setVisible: (visible: boolean) => void;
}

export interface GooglePickerBuilder {
  addView: (view: GooglePickerDocsView) => GooglePickerBuilder;
  setOAuthToken: (token: string) => GooglePickerBuilder;
  setDeveloperKey: (key: string) => GooglePickerBuilder;
  setAppId: (appId: string) => GooglePickerBuilder;
  setOrigin: (origin: string) => GooglePickerBuilder;
  setLocale: (locale: string) => GooglePickerBuilder;
  setCallback: (cb: (data: GooglePickerResponse) => void) => GooglePickerBuilder;
  build: () => GooglePickerInstance;
}

export interface GooglePickerNamespace {
  Action: {
    PICKED: string;
    CANCEL: string;
  };
  ViewId: {
    DOCS: string;
  };
  DocsView: new (viewId: string) => GooglePickerDocsView;
  PickerBuilder: new () => GooglePickerBuilder;
}

export interface GoogleGlobalNamespace {
  accounts?: {
    oauth2?: GisOAuth2Namespace;
  };
  picker?: GooglePickerNamespace;
}

export interface GapiGlobalNamespace {
  load: (
    libraries: string,
    options:
      | (() => void)
      | {
          callback: () => void;
          onerror?: () => void;
          timeout?: number;
          ontimeout?: () => void;
        },
  ) => void;
}

export interface GoogleWindowGlobals {
  google?: GoogleGlobalNamespace;
  gapi?: GapiGlobalNamespace;
  location?: { origin?: string };
}
