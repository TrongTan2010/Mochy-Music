// TetPathFloraArt.kt — 100% Path-drawn (cubic Bezier) Vietnamese Tet flora sprites:
// Hoa Mai vang (5 sculpted petals + curved stamens), Hoa Dao hong (5 notched petals + veins),
// La Loc Non (fresh light-green spring bud leaf + midrib & veins), single sculpted petals & soft golden bokeh.

package com.mochyy.mochymusic.ui.holiday

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates the 6 canonical Tet flora sprites purely with cubic Bezier [Path] geometry & multi-stop gradients:
 *  0 = Full 5-petal Hoa Mai vang
 *  1 = Full 5-petal Hoa Dao hong (with delicate V-notched petal tips)
 *  2 = La Loc Non xanh nhat (tender spring bud leaf with curved midrib & lateral veins)
 *  3 = Single sculpted Hoa Mai golden petal
 *  4 = Single sculpted Hoa Dao blush-pink notched petal
 *  5 = Soft radial warm golden bokeh ember (never a flat solid circle)
 */
internal fun buildTetPathFloraBitmaps(): List<Bitmap> = listOf(
    drawPathHoaMai(92),
    drawPathHoaDao(92),
    drawPathLaLocNon(84),
    drawPathSingleMaiPetal(60),
    drawPathSingleDaoPetal(60),
    drawSoftGoldBokeh(36),
)

private fun buildSculptedPetalPath(len: Float, wid: Float, notched: Boolean): Path = Path().apply {
    moveTo(0f, 0f)
    if (notched) {
        // Cherry / Hoa Dao petal with organic V-notch at the tip
        cubicTo(-wid * 0.78f, -len * 0.26f, -wid * 0.92f, -len * 0.80f, -wid * 0.22f, -len * 0.98f)
        quadTo(0f, -len * 0.83f, wid * 0.22f, -len * 0.98f)
        cubicTo(wid * 0.92f, -len * 0.80f, wid * 0.78f, -len * 0.26f, 0f, 0f)
    } else {
        // Hoa Mai petal: fuller sculpted golden teardrop
        cubicTo(-wid * 0.82f, -len * 0.22f, -wid * 1.02f, -len * 0.82f, 0f, -len)
        cubicTo(wid * 1.02f, -len * 0.82f, wid * 0.82f, -len * 0.22f, 0f, 0f)
    }
    close()
}

private fun drawPathHoaMai(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val half = size * 0.5f
    val petalLen = size * 0.40f
    val petalWid = size * 0.225f
    val petalPath = buildSculptedPetalPath(petalLen, petalWid, notched = false)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, -petalLen,
            intArrayOf(0xFFD97706.toInt(), 0xFFFBBF24.toInt(), 0xFFFDE047.toInt(), 0xFFFEF9C3.toInt()),
            floatArrayOf(0f, 0.32f, 0.82f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.013f
        color = 0x5892400E
    }

    c.save()
    c.translate(half, half)
    for (i in 0 until 5) {
        c.save()
        c.rotate(i * 72f + (i % 2) * 2.4f)
        c.drawPath(petalPath, fillPaint)
        c.drawPath(petalPath, rimPaint)
        c.restore()
    }

    // Delicate curved stamens & elliptical anthers (no glued flat center disk)
    val filamentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = size * 0.012f
        color = 0xDAB45309.toInt()
    }
    val antherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF92400E.toInt() }
    val stamenPath = Path()
    val antherBox = RectF()
    for (i in 0 until 12) {
        val rad = i * (2.0 * PI / 12.0) + 0.12
        val r = size * (0.095f + (i % 3) * 0.028f)
        val ex = cos(rad).toFloat() * r
        val ey = sin(rad).toFloat() * r
        val cx = cos(rad + 0.22).toFloat() * r * 0.52f
        val cy = sin(rad + 0.22).toFloat() * r * 0.52f
        stamenPath.rewind()
        stamenPath.moveTo(0f, 0f)
        stamenPath.quadTo(cx, cy, ex, ey)
        c.drawPath(stamenPath, filamentPaint)
        val aw = size * 0.018f
        val ah = size * 0.013f
        antherBox.set(ex - aw, ey - ah, ex + aw, ey + ah)
        c.drawOval(antherBox, antherPaint)
    }
    c.restore()
    return bmp
}

private fun drawPathHoaDao(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val half = size * 0.5f
    val petalLen = size * 0.40f
    val petalWid = size * 0.225f
    val petalPath = buildSculptedPetalPath(petalLen, petalWid, notched = true)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, -petalLen,
            intArrayOf(0xFFBE185D.toInt(), 0xFFF472B6.toInt(), 0xFFFBCFE8.toInt(), 0xFFFFF1F2.toInt()),
            floatArrayOf(0f, 0.28f, 0.76f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.012f
        color = 0x4E9D174D
    }
    val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = size * 0.010f
        color = 0x44DB2777
    }

    c.save()
    c.translate(half, half)
    for (i in 0 until 5) {
        c.save()
        c.rotate(i * 72f - 6f)
        c.drawPath(petalPath, fillPaint)
        c.drawPath(petalPath, rimPaint)
        c.drawLine(0f, -size * 0.04f, 0f, -petalLen * 0.64f, veinPaint)
        c.restore()
    }

    val filamentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = size * 0.011f
        color = 0xD8BE185D.toInt()
    }
    val antherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDE047.toInt() }
    val antherBox = RectF()
    for (i in 0 until 11) {
        val rad = i * (2.0 * PI / 11.0)
        val r = size * (0.090f + (i % 2) * 0.036f)
        val ex = cos(rad).toFloat() * r
        val ey = sin(rad).toFloat() * r
        c.drawLine(0f, 0f, ex, ey, filamentPaint)
        val aw = size * 0.017f
        val ah = size * 0.012f
        antherBox.set(ex - aw, ey - ah, ex + aw, ey + ah)
        c.drawOval(antherBox, antherPaint)
    }
    c.restore()
    return bmp
}

private fun drawPathLaLocNon(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size / 72f

    val leafPath = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-17f * s, -10f * s, -19f * s, -34f * s, 2f * s, -46f * s)
        cubicTo(17f * s, -32f * s, 16f * s, -12f * s, 0f, 0f)
        close()
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            -8f * s, 0f, 8f * s, -46f * s,
            intArrayOf(0xFF65A30D.toInt(), 0xFFA3E635.toInt(), 0xFFD9F99D.toInt(), 0xFFF7FEE7.toInt()),
            floatArrayOf(0f, 0.42f, 0.84f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.15f * s
        color = 0x6E3F6212
    }
    val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.2f * s
        color = 0xA64D7C0F.toInt()
    }
    val midrib = Path().apply {
        moveTo(-1f * s, 6f * s)
        quadTo(-2f * s, -18f * s, 1.5f * s, -42f * s)
    }

    c.save()
    c.translate(size * 0.50f, size * 0.78f)
    c.rotate(-10f)
    c.drawPath(leafPath, fillPaint)
    c.drawPath(leafPath, rimPaint)
    c.drawPath(midrib, veinPaint)

    veinPaint.strokeWidth = 0.8f * s
    for ((py, dx) in arrayOf(-13f to 7f, -23f to 8f, -32f to 5f)) {
        c.drawLine(-0.5f * s, py * s, -dx * s, (py - 5f) * s, veinPaint)
        c.drawLine(-0.5f * s, (py - 2f) * s, dx * 0.9f * s, (py - 7f) * s, veinPaint)
    }
    c.restore()
    return bmp
}

private fun drawPathSingleMaiPetal(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val len = size * 0.68f
    val wid = size * 0.34f
    val path = buildSculptedPetalPath(len, wid, notched = false)
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, -len,
            intArrayOf(0xFFEA580C.toInt(), 0xFFFACC15.toInt(), 0xFFFEF9C3.toInt()),
            floatArrayOf(0f, 0.38f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.018f
        color = 0x5292400E
    }
    c.save()
    c.translate(size * 0.5f, size * 0.84f)
    c.drawPath(path, fillPaint)
    c.drawPath(path, rimPaint)
    c.restore()
    return bmp
}

private fun drawPathSingleDaoPetal(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val len = size * 0.68f
    val wid = size * 0.34f
    val path = buildSculptedPetalPath(len, wid, notched = true)
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, -len,
            intArrayOf(0xFFDB2777.toInt(), 0xFFF9A8D4.toInt(), 0xFFFFF1F2.toInt()),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * 0.017f
        color = 0x489D174D
    }
    c.save()
    c.translate(size * 0.5f, size * 0.84f)
    c.drawPath(path, fillPaint)
    c.drawPath(path, rimPaint)
    c.restore()
    return bmp
}

private fun drawSoftGoldBokeh(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val half = size * 0.5f
    val r = size * 0.45f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            half, half, r,
            intArrayOf(0xF0FFFBEB.toInt(), 0x99FDE047.toInt(), 0x2AF59E0B, 0x00F59E0B),
            floatArrayOf(0f, 0.38f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    c.drawCircle(half, half, r, paint)
    return bmp
}
