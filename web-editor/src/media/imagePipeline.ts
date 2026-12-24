export const MAX_PHOTO_DIMENSION_PX = 1024;
export const MIN_CROP_ZOOM = 1;
export const MAX_CROP_ZOOM = 4;
export const WEBP_EXPORT_QUALITY = 0.88;

export interface SquareCropRect {
  left: number;
  top: number;
  size: number;
}

export interface CropParams {
  zoom: number;
  /** Normalized horizontal offset in [-1, 1], where 0 is centered. */
  panX: number;
  /** Normalized vertical offset in [-1, 1], where 0 is centered. */
  panY: number;
}

export interface EncodedTilePhoto {
  path: string;
  contentType: string;
  bytes: Uint8Array;
  width: number;
  height: number;
  imageSource?: 'arasaac';
  arasaacId?: number;
}

/**
 * Pure 1:1 square crop region math mirroring Android `ImageImportMath.calculateSquareCropRect`.
 */
export function calculateSquareCropRect(
  srcWidth: number,
  srcHeight: number,
  zoom: number = 1,
  panX: number = 0,
  panY: number = 0,
): SquareCropRect {
  const safeW = Math.max(1, Math.floor(srcWidth));
  const safeH = Math.max(1, Math.floor(srcHeight));
  const clampedZoom = Math.min(MAX_CROP_ZOOM, Math.max(MIN_CROP_ZOOM, zoom));
  const baseSide = Math.min(safeW, safeH);
  const cropSide = Math.max(1, Math.min(baseSide, Math.round(baseSide / clampedZoom)));

  const maxLeft = Math.max(0, safeW - cropSide);
  const maxTop = Math.max(0, safeH - cropSide);
  const normX = (Math.min(1, Math.max(-1, panX)) + 1) * 0.5;
  const normY = (Math.min(1, Math.max(-1, panY)) + 1) * 0.5;

  const left = Math.max(0, Math.min(maxLeft, Math.round(maxLeft * normX)));
  const top = Math.max(0, Math.min(maxTop, Math.round(maxTop * normY)));

  return { left, top, size: cropSide };
}

/**
 * Caps cropped square dimension to `maxDimensionPx` (1024px) without upscaling smaller images.
 */
export function calculateDownscaledSquareSize(
  cropSizePx: number,
  maxDimensionPx: number = MAX_PHOTO_DIMENSION_PX,
): number {
  return Math.min(Math.max(1, Math.floor(maxDimensionPx)), Math.max(1, Math.floor(cropSizePx)));
}

/**
 * Maps the actual `blob.type` returned by `canvas.toBlob()` to its exact extension and MIME type
 * (Spec Guardrail 4: never hardcode `.webp` if the browser fell back to PNG/JPEG).
 */
export function resolveImageFormatFromBlobType(blobType: string | null | undefined): {
  extension: 'webp' | 'png' | 'jpg';
  contentType: 'image/webp' | 'image/png' | 'image/jpeg';
} {
  const normalized = (blobType ?? '').trim().toLowerCase();
  if (normalized === 'image/webp') {
    return { extension: 'webp', contentType: 'image/webp' };
  }
  if (normalized === 'image/jpeg' || normalized === 'image/jpg') {
    return { extension: 'jpg', contentType: 'image/jpeg' };
  }
  return { extension: 'png', contentType: 'image/png' };
}

export async function sha256Hex16(bytes: Uint8Array): Promise<string> {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const digest = await globalThis.crypto.subtle.digest('SHA-256', copy.buffer);
  const view = new Uint8Array(digest);
  let hex = '';
  for (let i = 0; i < 8; i += 1) {
    hex += view[i]!.toString(16).padStart(2, '0');
  }
  return hex;
}

export async function buildPhotoArchiveMetadata(
  bytes: Uint8Array,
  blobType: string,
): Promise<{ path: string; contentType: string }> {
  const { extension, contentType } = resolveImageFormatFromBlobType(blobType);
  const hash16 = await sha256Hex16(bytes);
  return {
    path: `images/photo_${hash16}.${extension}`,
    contentType,
  };
}

/**
 * Decodes an image file respecting EXIF orientation (`imageOrientation: 'from-image'`, Spec Guardrail 4).
 */
export async function decodeImageFile(file: Blob): Promise<ImageBitmap> {
  if (typeof globalThis.createImageBitmap === 'function') {
    return globalThis.createImageBitmap(file, { imageOrientation: 'from-image' });
  }
  throw new Error('Browser does not support createImageBitmap.');
}

function canvasToBlob(
  canvas: HTMLCanvasElement,
  mimeType: string,
  quality: number,
): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (blob) {
          resolve(blob);
        } else {
          reject(new Error('Failed to encode cropped image.'));
        }
      },
      mimeType,
      quality,
    );
  });
}

export async function cropAndEncodeTilePhoto(
  bitmap: ImageBitmap,
  params: CropParams,
): Promise<EncodedTilePhoto> {
  const crop = calculateSquareCropRect(
    bitmap.width,
    bitmap.height,
    params.zoom,
    params.panX,
    params.panY,
  );
  const outSize = calculateDownscaledSquareSize(crop.size, MAX_PHOTO_DIMENSION_PX);

  const canvas = document.createElement('canvas');
  canvas.width = outSize;
  canvas.height = outSize;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('Could not initialize 2D canvas context.');
  }

  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = 'high';
  ctx.clearRect(0, 0, outSize, outSize);
  ctx.drawImage(bitmap, crop.left, crop.top, crop.size, crop.size, 0, 0, outSize, outSize);

  const blob = await canvasToBlob(canvas, 'image/webp', WEBP_EXPORT_QUALITY);
  const arrayBuffer = await blob.arrayBuffer();
  const bytes = new Uint8Array(arrayBuffer);
  const { path, contentType } = await buildPhotoArchiveMetadata(bytes, blob.type);

  return {
    path,
    contentType,
    bytes,
    width: outSize,
    height: outSize,
  };
}

export interface ContainedDrawRect {
  x: number;
  y: number;
  width: number;
  height: number;
}

/**
 * Fits a source image inside a square output canvas without cropping or upscaling distortion.
 */
export function calculateContainedSquareDrawRect(
  srcWidth: number,
  srcHeight: number,
  outSize: number,
): ContainedDrawRect {
  const safeW = Math.max(1, srcWidth);
  const safeH = Math.max(1, srcHeight);
  const scale = Math.min(outSize / safeW, outSize / safeH);
  const width = Math.max(1, Math.round(safeW * scale));
  const height = Math.max(1, Math.round(safeH * scale));
  const x = Math.floor((outSize - width) / 2);
  const y = Math.floor((outSize - height) / 2);
  return { x, y, width, height };
}

/**
 * Decodes an image Blob (such as an opt-in ARASAAC PNG pictogram), preserves transparency
 * while fitting inside a `<= maxDimensionPx` square canvas, and encodes to WebP/PNG with
 * content-addressed `images/photo_<sha256_16>.<ext>` metadata.
 */
export async function encodeBlobAsTilePhoto(
  sourceBlob: Blob,
  maxDimensionPx: number = 512,
): Promise<EncodedTilePhoto> {
  const bitmap = await decodeImageFile(sourceBlob);
  try {
    const longestSide = Math.max(bitmap.width, bitmap.height);
    const outSize = calculateDownscaledSquareSize(longestSide, maxDimensionPx);
    const draw = calculateContainedSquareDrawRect(bitmap.width, bitmap.height, outSize);

    const canvas = document.createElement('canvas');
    canvas.width = outSize;
    canvas.height = outSize;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      throw new Error('Could not initialize 2D canvas context.');
    }

    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    ctx.clearRect(0, 0, outSize, outSize);
    ctx.drawImage(bitmap, 0, 0, bitmap.width, bitmap.height, draw.x, draw.y, draw.width, draw.height);

    const encodedBlob = await canvasToBlob(canvas, 'image/webp', WEBP_EXPORT_QUALITY);
    const arrayBuffer = await encodedBlob.arrayBuffer();
    const bytes = new Uint8Array(arrayBuffer);
    const { path, contentType } = await buildPhotoArchiveMetadata(bytes, encodedBlob.type);

    return {
      path,
      contentType,
      bytes,
      width: outSize,
      height: outSize,
    };
  } finally {
    bitmap.close();
  }
}

export function extractImageFileFromClipboard(
  clipboardData: DataTransfer | null,
): File | null {
  if (!clipboardData) return null;
  for (const item of Array.from(clipboardData.items ?? [])) {
    if (item.kind === 'file' && item.type.startsWith('image/')) {
      const file = item.getAsFile();
      if (file) return file;
    }
  }
  for (const file of Array.from(clipboardData.files ?? [])) {
    if (file.type.startsWith('image/')) return file;
  }
  return null;
}
