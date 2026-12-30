package org.hermestalk.aac.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImageImportCropMathTest {

    @Test
    fun calculateMaxPanBoundsMatchesAspectFillAndZoom() {
        // Landscape 4000x3000 inside a 600px square viewport at zoom = 1x:
        // rendered size is 800x600 -> maxOffsetX = (800 - 600)/2 = 100, maxOffsetY = 0
        val bounds1x = ImageImportMath.calculateMaxPanBounds(
            srcWidth = 4000,
            srcHeight = 3000,
            zoom = 1f,
            viewportPx = 600
        )
        assertEquals(100f, bounds1x.maxOffsetX, 0.01f)
        assertEquals(0f, bounds1x.maxOffsetY, 0.01f)

        // At zoom = 2x: rendered size is 1600x1200 -> maxOffsetX = 500, maxOffsetY = 300
        val bounds2x = ImageImportMath.calculateMaxPanBounds(
            srcWidth = 4000,
            srcHeight = 3000,
            zoom = 2f,
            viewportPx = 600
        )
        assertEquals(500f, bounds2x.maxOffsetX, 0.01f)
        assertEquals(300f, bounds2x.maxOffsetY, 0.01f)

        // Zero or invalid viewport/image dimensions yield zero pan bounds safely
        val emptyBounds = ImageImportMath.calculateMaxPanBounds(4000, 3000, zoom = 2f, viewportPx = 0)
        assertEquals(0f, emptyBounds.maxOffsetX, 0.001f)
        assertEquals(0f, emptyBounds.maxOffsetY, 0.001f)
    }

    @Test
    fun clampPanOffsetEnforcesBoundsWhenZoomingOut() {
        // Start panned far out at zoom = 3x, then zoom out to 1x inside 600px viewport
        val clamped = ImageImportMath.clampPanOffset(
            offsetX = 950f,
            offsetY = -420f,
            srcWidth = 4000,
            srcHeight = 3000,
            zoom = 1f,
            viewportPx = 600
        )
        assertEquals(100f, clamped.offsetX, 0.01f)
        assertEquals(0f, clamped.offsetY, 0.01f)
    }

    @Test
    fun rescaleAndClampPreservesCropRectAcrossOrientationResize() {
        val srcW = 4000
        val srcH = 3000
        val zoom = 2.25f

        // Portrait viewport: 780px square, user pans to an interior offset
        val portraitPx = 780
        val initialPan = ImageImportMath.clampPanOffset(
            offsetX = 312f,
            offsetY = -195f,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = portraitPx
        )
        val (portraitFracX, portraitFracY) = ImageImportMath.toPanFractions(
            offsetX = initialPan.offsetX,
            offsetY = initialPan.offsetY,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = portraitPx
        )
        val portraitRect = ImageImportMath.calculateSquareCropRect(
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            panXFraction = portraitFracX,
            panYFraction = portraitFracY
        )

        // Rotate to horizontal layout: square viewport shrinks to 420px
        val landscapePx = 420
        val rescaledToLandscape = ImageImportMath.rescaleAndClampPanOffset(
            offsetX = initialPan.offsetX,
            offsetY = initialPan.offsetY,
            oldViewportPx = portraitPx,
            newViewportPx = landscapePx,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom
        )
        val landscapeBounds = ImageImportMath.calculateMaxPanBounds(srcW, srcH, zoom, landscapePx)
        assertTrue(abs(rescaledToLandscape.offsetX) <= landscapeBounds.maxOffsetX + 0.01f)
        assertTrue(abs(rescaledToLandscape.offsetY) <= landscapeBounds.maxOffsetY + 0.01f)

        val (landscapeFracX, landscapeFracY) = ImageImportMath.toPanFractions(
            offsetX = rescaledToLandscape.offsetX,
            offsetY = rescaledToLandscape.offsetY,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = landscapePx
        )
        val landscapeRect = ImageImportMath.calculateSquareCropRect(
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            panXFraction = landscapeFracX,
            panYFraction = landscapeFracY
        )

        // Same framed region in source pixels before and after rotation
        assertEquals(portraitRect, landscapeRect)

        // Rotate back to portrait (420px -> 780px): framing remains identical
        val rescaledBack = ImageImportMath.rescaleAndClampPanOffset(
            offsetX = rescaledToLandscape.offsetX,
            offsetY = rescaledToLandscape.offsetY,
            oldViewportPx = landscapePx,
            newViewportPx = portraitPx,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom
        )
        val (backFracX, backFracY) = ImageImportMath.toPanFractions(
            offsetX = rescaledBack.offsetX,
            offsetY = rescaledBack.offsetY,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = portraitPx
        )
        val backRect = ImageImportMath.calculateSquareCropRect(
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            panXFraction = backFracX,
            panYFraction = backFracY
        )
        assertEquals(portraitRect, backRect)
    }

    @Test
    fun rescaleAndClampHandlesInitialAndZeroViewportsSafely() {
        // When oldViewportPx == 0, still clamps any stale/restored offset to new viewport bounds
        val clampedFromZeroOld = ImageImportMath.rescaleAndClampPanOffset(
            offsetX = 999f,
            offsetY = -999f,
            oldViewportPx = 0,
            newViewportPx = 400,
            srcWidth = 3000,
            srcHeight = 4000,
            zoom = 1.5f
        )
        val bounds = ImageImportMath.calculateMaxPanBounds(3000, 4000, 1.5f, 400)
        assertEquals(bounds.maxOffsetX, clampedFromZeroOld.offsetX, 0.01f)
        assertEquals(-bounds.maxOffsetY, clampedFromZeroOld.offsetY, 0.01f)

        // Defensive zero newViewportPx returns (0, 0)
        val zeroNew = ImageImportMath.rescaleAndClampPanOffset(
            offsetX = 50f,
            offsetY = 50f,
            oldViewportPx = 400,
            newViewportPx = 0,
            srcWidth = 3000,
            srcHeight = 4000,
            zoom = 1.5f
        )
        assertEquals(0f, zeroNew.offsetX, 0.001f)
        assertEquals(0f, zeroNew.offsetY, 0.001f)
    }

    @Test
    fun visualPanOffsetsMapAccuratelyToSourceCropEdges() {
        val srcW = 4000
        val srcH = 3000
        val viewportPx = 600
        val zoom = 2f
        val bounds = ImageImportMath.calculateMaxPanBounds(srcW, srcH, zoom, viewportPx)

        // Dragging image right (+maxX) and down (+maxY) frames the top-left corner of the photo
        val (topLeftFracX, topLeftFracY) = ImageImportMath.toPanFractions(
            offsetX = bounds.maxOffsetX,
            offsetY = bounds.maxOffsetY,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = viewportPx
        )
        val topLeftRect = ImageImportMath.calculateSquareCropRect(srcW, srcH, zoom, topLeftFracX, topLeftFracY)
        assertEquals(SquareCropRect(left = 0, top = 0, size = 1500), topLeftRect)

        // Dragging image left (-maxX) and up (-maxY) frames the bottom-right corner of the photo
        val (bottomRightFracX, bottomRightFracY) = ImageImportMath.toPanFractions(
            offsetX = -bounds.maxOffsetX,
            offsetY = -bounds.maxOffsetY,
            srcWidth = srcW,
            srcHeight = srcH,
            zoom = zoom,
            viewportPx = viewportPx
        )
        val bottomRightRect = ImageImportMath.calculateSquareCropRect(
            srcW, srcH, zoom, bottomRightFracX, bottomRightFracY
        )
        assertEquals(SquareCropRect(left = 2500, top = 1500, size = 1500), bottomRightRect)
    }
}
