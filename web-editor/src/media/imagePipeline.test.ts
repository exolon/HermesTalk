import { describe, expect, it } from 'vitest';
import {
  buildPhotoArchiveMetadata,
  calculateContainedSquareDrawRect,
  calculateDownscaledSquareSize,
  calculateSquareCropRect,
  resolveImageFormatFromBlobType,
  sha256Hex16,
} from './imagePipeline';

describe('imagePipeline', () => {
  it('computes 1:1 square crop rects with zoom and pan clamping', () => {
    const centered = calculateSquareCropRect(1600, 900, 1, 0, 0);
    expect(centered).toEqual({ left: 350, top: 0, size: 900 });

    const zoomedRightBottom = calculateSquareCropRect(1600, 900, 2, 1, 1);
    expect(zoomedRightBottom).toEqual({ left: 1150, top: 450, size: 450 });

    const clampedOutOfRange = calculateSquareCropRect(800, 800, 10, -5, 5);
    expect(clampedOutOfRange).toEqual({ left: 0, top: 600, size: 200 });
  });

  it('caps output dimensions at 1024px without upscaling smaller squares', () => {
    expect(calculateDownscaledSquareSize(2400)).toBe(1024);
    expect(calculateDownscaledSquareSize(1024)).toBe(1024);
    expect(calculateDownscaledSquareSize(512)).toBe(512);
    expect(calculateDownscaledSquareSize(500, 512)).toBe(500);
    expect(calculateDownscaledSquareSize(1000, 512)).toBe(512);
  });

  it('centers non-square images inside a transparent square output canvas without clipping', () => {
    expect(calculateContainedSquareDrawRect(500, 500, 500)).toEqual({
      x: 0,
      y: 0,
      width: 500,
      height: 500,
    });
    expect(calculateContainedSquareDrawRect(1000, 500, 512)).toEqual({
      x: 0,
      y: 128,
      width: 512,
      height: 256,
    });
    expect(calculateContainedSquareDrawRect(250, 500, 500)).toEqual({
      x: 125,
      y: 0,
      width: 250,
      height: 500,
    });
  });

  it('matches filename extension and content_type strictly to actual blob.type', async () => {
    expect(resolveImageFormatFromBlobType('image/webp')).toEqual({
      extension: 'webp',
      contentType: 'image/webp',
    });
    expect(resolveImageFormatFromBlobType('image/png')).toEqual({
      extension: 'png',
      contentType: 'image/png',
    });
    expect(resolveImageFormatFromBlobType('image/jpeg')).toEqual({
      extension: 'jpg',
      contentType: 'image/jpeg',
    });
    expect(resolveImageFormatFromBlobType('')).toEqual({
      extension: 'png',
      contentType: 'image/png',
    });

    const bytes = new Uint8Array([1, 2, 3, 4, 5, 6, 7, 8]);
    const hash = await sha256Hex16(bytes);
    expect(hash).toMatch(/^[0-9a-f]{16}$/);

    const webpMeta = await buildPhotoArchiveMetadata(bytes, 'image/webp');
    expect(webpMeta).toEqual({
      path: `images/photo_${hash}.webp`,
      contentType: 'image/webp',
    });

    const pngFallbackMeta = await buildPhotoArchiveMetadata(bytes, 'image/png');
    expect(pngFallbackMeta).toEqual({
      path: `images/photo_${hash}.png`,
      contentType: 'image/png',
    });
  });
});
