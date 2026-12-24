import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { RotateCcw } from 'lucide-react';
import type { UiStrings } from '../i18n';
import {
  calculateDownscaledSquareSize,
  calculateSquareCropRect,
  cropAndEncodeTilePhoto,
  decodeImageFile,
  MAX_CROP_ZOOM,
  MIN_CROP_ZOOM,
  type EncodedTilePhoto,
} from '../media/imagePipeline';
import { ModalDialog } from './ModalDialog';

interface ImageCropModalProps {
  file: Blob | null;
  strings: UiStrings;
  onCancel: () => void;
  onApply: (encoded: EncodedTilePhoto) => void;
  onDecodeError: () => void;
}

const PREVIEW_PX = 300;

export function ImageCropModal({
  file,
  strings,
  onCancel,
  onApply,
  onDecodeError,
}: ImageCropModalProps) {
  if (!file) return null;
  return (
    <ImageCropSession
      file={file}
      strings={strings}
      onCancel={onCancel}
      onApply={onApply}
      onDecodeError={onDecodeError}
    />
  );
}

interface ImageCropSessionProps {
  file: Blob;
  strings: UiStrings;
  onCancel: () => void;
  onApply: (encoded: EncodedTilePhoto) => void;
  onDecodeError: () => void;
}

function ImageCropSession({
  file,
  strings,
  onCancel,
  onApply,
  onDecodeError,
}: ImageCropSessionProps) {
  const titleId = useId();
  const zoomInputId = useId();
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const dragRef = useRef<{ startX: number; startY: number; panX: number; panY: number } | null>(
    null,
  );

  const [bitmap, setBitmap] = useState<ImageBitmap | null>(null);
  const [zoom, setZoom] = useState(1);
  const [panX, setPanX] = useState(0);
  const [panY, setPanY] = useState(0);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let cancelled = false;
    let decoded: ImageBitmap | null = null;

    decodeImageFile(file)
      .then((bmp) => {
        if (cancelled) {
          bmp.close();
          return;
        }
        decoded = bmp;
        setBitmap(bmp);
      })
      .catch(() => {
        if (!cancelled) {
          onDecodeError();
          onCancel();
        }
      });

    return () => {
      cancelled = true;
      decoded?.close();
    };
  }, [file, onCancel, onDecodeError]);

  const drawPreview = useCallback(() => {
    const canvas = canvasRef.current;
    if (!canvas || !bitmap) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const crop = calculateSquareCropRect(bitmap.width, bitmap.height, zoom, panX, panY);
    ctx.clearRect(0, 0, PREVIEW_PX, PREVIEW_PX);
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    ctx.drawImage(
      bitmap,
      crop.left,
      crop.top,
      crop.size,
      crop.size,
      0,
      0,
      PREVIEW_PX,
      PREVIEW_PX,
    );
  }, [bitmap, zoom, panX, panY]);

  useEffect(() => {
    drawPreview();
  }, [drawPreview]);

  const currentCrop = bitmap
    ? calculateSquareCropRect(bitmap.width, bitmap.height, zoom, panX, panY)
    : null;
  const outputPx = currentCrop ? calculateDownscaledSquareSize(currentCrop.size) : 1024;

  const handlePointerDown = (event: React.PointerEvent<HTMLDivElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId);
    dragRef.current = { startX: event.clientX, startY: event.clientY, panX, panY };
  };

  const handlePointerMove = (event: React.PointerEvent<HTMLDivElement>) => {
    if (!dragRef.current || !bitmap) return;
    const crop = calculateSquareCropRect(bitmap.width, bitmap.height, zoom, panX, panY);
    const maxLeft = Math.max(1, bitmap.width - crop.size);
    const maxTop = Math.max(1, bitmap.height - crop.size);

    const dxScreen = event.clientX - dragRef.current.startX;
    const dyScreen = event.clientY - dragRef.current.startY;
    const scale = crop.size / PREVIEW_PX;

    const nextPanX =
      bitmap.width > crop.size
        ? Math.max(-1, Math.min(1, dragRef.current.panX - (dxScreen * scale * 2) / maxLeft))
        : 0;
    const nextPanY =
      bitmap.height > crop.size
        ? Math.max(-1, Math.min(1, dragRef.current.panY - (dyScreen * scale * 2) / maxTop))
        : 0;

    setPanX(nextPanX);
    setPanY(nextPanY);
  };

  const handlePointerUp = () => {
    dragRef.current = null;
  };

  const handleWheel = (event: React.WheelEvent<HTMLDivElement>) => {
    event.preventDefault();
    const delta = event.deltaY < 0 ? 0.15 : -0.15;
    setZoom((prev) =>
      Number(Math.max(MIN_CROP_ZOOM, Math.min(MAX_CROP_ZOOM, prev + delta)).toFixed(2)),
    );
  };

  const handleKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    const step = 0.08;
    if (event.key === 'ArrowLeft') {
      event.preventDefault();
      setPanX((p) => Math.max(-1, p - step));
    } else if (event.key === 'ArrowRight') {
      event.preventDefault();
      setPanX((p) => Math.min(1, p + step));
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setPanY((p) => Math.max(-1, p - step));
    } else if (event.key === 'ArrowDown') {
      event.preventDefault();
      setPanY((p) => Math.min(1, p + step));
    }
  };

  const handleApply = async () => {
    if (!bitmap || busy) return;
    setBusy(true);
    try {
      const encoded = await cropAndEncodeTilePhoto(bitmap, { zoom, panX, panY });
      onApply(encoded);
    } finally {
      setBusy(false);
    }
  };

  return (
    <ModalDialog
      open
      title={strings.cropModalTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      className="crop-dialog"
      onClose={onCancel}
      footer={
        <>
          <button type="button" className="btn" onClick={onCancel}>
            {strings.cancelBtn}
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={!bitmap || busy}
            onClick={() => void handleApply()}
          >
            {strings.cropApplyBtn}
          </button>
        </>
      }
    >
      <div className="crop-stage-wrap">
        <div
          className="crop-stage"
          tabIndex={0}
          aria-label={strings.cropPanHint}
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerUp}
          onPointerCancel={handlePointerUp}
          onWheel={handleWheel}
          onKeyDown={handleKeyDown}
        >
          <canvas ref={canvasRef} width={PREVIEW_PX} height={PREVIEW_PX} />
          <div className="crop-grid-overlay" aria-hidden="true" />
        </div>

        <div className="crop-controls">
          <div className="crop-slider-row">
            <label htmlFor={zoomInputId}>{strings.cropZoomLabel}</label>
            <input
              id={zoomInputId}
              type="range"
              min={MIN_CROP_ZOOM}
              max={MAX_CROP_ZOOM}
              step={0.05}
              value={zoom}
              onChange={(e) => setZoom(Number(e.target.value))}
            />
            <span style={{ minWidth: 36, textAlign: 'right', fontVariantNumeric: 'tabular-nums' }}>
              {zoom.toFixed(1)}×
            </span>
          </div>

          <div className="crop-meta-row">
            <span>{strings.cropOutputSize(outputPx)}</span>
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => {
                setZoom(1);
                setPanX(0);
                setPanY(0);
              }}
            >
              <RotateCcw size={13} aria-hidden="true" />
              {strings.cropResetBtn}
            </button>
          </div>
          <p className="field-hint">{strings.cropPanHint}</p>
        </div>
      </div>
    </ModalDialog>
  );
}
