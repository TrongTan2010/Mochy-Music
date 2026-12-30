// a pile turned into something a canvas can fill

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

internal class PilePath(private val density: Float, private val top: Int, private val under: Int, private val hang: Float) {
    private val outline = PileOutline(Pile.MostColumns)
    private val path = Path()
    private val crestPath = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val softShade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x28060D1F }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x42060D1F }
    private val crest = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xF2FFFFFF.toInt()
        strokeWidth = 1.1f * density
    }
    private var shown = -1
    private var gradientDepth = 0f

    /** draws [pile] with its edge's top left corner at the canvas' origin, in px */
    fun draw(canvas: Canvas, pile: Pile, alpha: Float = 1f) {
        if (pile.version != shown) rebuild(pile)
        if (path.isEmpty) return
        // Soft two-step drop shadow under the snow lip so white snow reads cleanly on both Dark and Light themes
        softShade.alpha = (0x28 * alpha).toInt()
        canvas.save()
        canvas.translate(0f, 2.6f * density)
        canvas.drawPath(path, softShade)
        canvas.restore()
        shade.alpha = (0x42 * alpha).toInt()
        canvas.save()
        canvas.translate(0f, 1.3f * density)
        canvas.drawPath(path, shade)
        canvas.restore()
        fill.alpha = (255 * alpha).toInt()
        canvas.drawPath(path, fill)
        if (!crestPath.isEmpty) {
            crest.alpha = (210 * alpha).toInt()
            canvas.drawPath(crestPath, crest)
        }
    }

    private fun rebuild(pile: Pile) {
        shown = pile.version
        path.rewind()
        crestPath.rewind()
        outline.read(pile, hang)
        if (outline.empty) return
        val n = outline.size
        val x = outline.x
        val up = outline.top
        val down = outline.bottom
        path.moveTo(x[0] * density, up[0] * density)
        // through the middles with the points as handles, so the line rolls instead of zigzagging
        for (i in 1 until n) {
            val mx = (x[i - 1] + x[i]) / 2f * density
            val my = (up[i - 1] + up[i]) / 2f * density
            path.quadTo(x[i - 1] * density, up[i - 1] * density, mx, my)
        }
        path.lineTo(x[n - 1] * density, up[n - 1] * density)
        path.lineTo(x[n - 1] * density, down[n - 1] * density)
        for (i in n - 2 downTo 0) path.quadTo(x[i + 1] * density, down[i + 1] * density, (x[i + 1] + x[i]) / 2f * density, (down[i + 1] + down[i]) / 2f * density)
        path.lineTo(x[0] * density, down[0] * density)
        path.close()

        // Specular top crest ONLY across columns where snow actually accumulated (never stroking empty rounded pill ends!)
        var inCrest = false
        for (i in 1 until n - 1) {
            val thick = pile.heights[i] >= CrestMinHeightDp && (down[i] - up[i]) >= 1.4f
            if (thick) {
                val px = x[i] * density
                val py = (up[i] + 0.55f) * density
                if (!inCrest) {
                    crestPath.moveTo(px, py)
                    inCrest = true
                } else {
                    val mx = (x[i - 1] + x[i]) * 0.5f * density
                    val my = ((up[i - 1] + up[i]) * 0.5f + 0.55f) * density
                    crestPath.quadTo(x[i - 1] * density, (up[i - 1] + 0.55f) * density, mx, my)
                }
            } else {
                inCrest = false
            }
        }

        val depth = pile.deepest * density
        if (depth != gradientDepth) {
            gradientDepth = depth
            fill.shader = LinearGradient(
                0f, -depth * 0.85f, 0f, (hang + 2.4f) * density,
                intArrayOf(0xFFFFFFFF.toInt(), top, under),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
    }

    private companion object {
        const val CrestMinHeightDp = 0.9f
    }
}
