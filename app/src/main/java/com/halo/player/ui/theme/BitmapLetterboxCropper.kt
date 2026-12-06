package com.halo.player.ui.theme

import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import coil.transform.Transformation

/**
 * Shared bitmap utility that crops out black letterbox bars (both horizontal top/bottom on 4:3
 * thumbnails AND vertical left/right sidebars on portrait/vertical YouTube thumbnails).
 */
object BitmapLetterboxCropper {

    fun cropWithoutLetterbox(bitmap: Bitmap, forceSquare: Boolean = true): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return bitmap

        var topTrim = 0
        var bottomTrim = h
        if (h >= 80) {
            val x1 = (w * 0.16f).toInt().coerceIn(0, w - 1)
            val x2 = (w * 0.38f).toInt().coerceIn(0, w - 1)
            val x3 = (w * 0.62f).toInt().coerceIn(0, w - 1)
            val x4 = (w * 0.84f).toInt().coerceIn(0, w - 1)
            val maxVTrim = (h * 0.25f).toInt()
            while (topTrim < maxVTrim && isNearBlackHorizontalRow(bitmap, topTrim, x1, x2, x3, x4)) {
                topTrim += 2
            }
            while (bottomTrim - 1 > h - maxVTrim && isNearBlackHorizontalRow(bitmap, bottomTrim - 1, x1, x2, x3, x4)) {
                bottomTrim -= 2
            }
            if (topTrim >= 4) topTrim = (topTrim + 2).coerceAtMost(maxVTrim)
            if (h - bottomTrim >= 4) bottomTrim = (bottomTrim - 2).coerceAtLeast(h - maxVTrim)
        }

        val spanH = (bottomTrim - topTrim).coerceAtLeast(4)
        val y1 = (topTrim + spanH * 0.15f).toInt().coerceIn(0, h - 1)
        val y2 = (topTrim + spanH * 0.38f).toInt().coerceIn(0, h - 1)
        val y3 = (topTrim + spanH * 0.62f).toInt().coerceIn(0, h - 1)
        val y4 = (topTrim + spanH * 0.85f).toInt().coerceIn(0, h - 1)

        var leftTrim = 0
        var rightTrim = w
        if (w >= 80) {
            val maxHTrim = (w * 0.42f).toInt()
            while (leftTrim < maxHTrim && isNearBlackVerticalCol(bitmap, leftTrim, y1, y2, y3, y4)) {
                leftTrim += 2
            }
            while (rightTrim - 1 > w - maxHTrim && isNearBlackVerticalCol(bitmap, rightTrim - 1, y1, y2, y3, y4)) {
                rightTrim -= 2
            }
            if (leftTrim >= 4) leftTrim = (leftTrim + 2).coerceAtMost(maxHTrim)
            if (w - rightTrim >= 4) rightTrim = (rightTrim - 2).coerceAtLeast(w - maxHTrim)
        }

        val activeW = (rightTrim - leftTrim).coerceAtLeast(1)
        val activeH = (bottomTrim - topTrim).coerceAtLeast(1)

        if (!forceSquare) {
            if (leftTrim == 0 && rightTrim == w && topTrim == 0 && bottomTrim == h) {
                return bitmap
            }
            return runCatching {
                Bitmap.createBitmap(bitmap, leftTrim, topTrim, activeW, activeH)
            }.getOrDefault(bitmap)
        }

        val side = minOf(activeW, activeH)
        if (side <= 0 || (side == w && side == h && topTrim == 0 && leftTrim == 0)) {
            return bitmap
        }
        val startX = (leftTrim + (activeW - side) / 2).coerceIn(0, (w - side).coerceAtLeast(0))
        val startY = (topTrim + (activeH - side) / 2).coerceIn(0, (h - side).coerceAtLeast(0))
        return runCatching {
            Bitmap.createBitmap(bitmap, startX, startY, side, side)
        }.getOrDefault(bitmap)
    }

    private fun isNearBlackHorizontalRow(
        bitmap: Bitmap,
        y: Int,
        x1: Int,
        x2: Int,
        x3: Int,
        x4: Int
    ): Boolean {
        return isDarkPixel(bitmap.getPixel(x1, y)) &&
            isDarkPixel(bitmap.getPixel(x2, y)) &&
            isDarkPixel(bitmap.getPixel(x3, y)) &&
            isDarkPixel(bitmap.getPixel(x4, y))
    }

    private fun isNearBlackVerticalCol(
        bitmap: Bitmap,
        x: Int,
        y1: Int,
        y2: Int,
        y3: Int,
        y4: Int
    ): Boolean {
        return isDarkPixel(bitmap.getPixel(x, y1)) &&
            isDarkPixel(bitmap.getPixel(x, y2)) &&
            isDarkPixel(bitmap.getPixel(x, y3)) &&
            isDarkPixel(bitmap.getPixel(x, y4))
    }

    private fun isDarkPixel(pixel: Int): Boolean {
        return Color.red(pixel) < 24 && Color.green(pixel) < 24 && Color.blue(pixel) < 24
    }
}

class TrimLetterboxTransformation : Transformation {
    override val cacheKey: String = "playit_trim_letterbox_square_v2"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        return BitmapLetterboxCropper.cropWithoutLetterbox(input, forceSquare = true)
    }
}
