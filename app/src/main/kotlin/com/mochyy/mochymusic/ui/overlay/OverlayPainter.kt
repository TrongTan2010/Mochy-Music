// draws one frame of an overlay: its pieces, the balls with whatever the stack wears, the pile on the mini player and the powder

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import com.mochyy.mochymusic.modules.skin.StackPart
import com.mochyy.mochymusic.modules.skin.StackSpot
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

internal class OverlayPainter(private val stage: OverlayStage) {
    private val px = stage.density
    private val art = stage.art
    private val pieces = OverlayPieces(stage)
    private val pill = stage.overlay.pile?.let { PilePath(px, it.top.toArgb(), it.under.toArgb(), PillHang) }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stage.overlay.dust.toArgb() }
    private val chunkShade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB8D4F5.toInt() }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E060D1F }
    private val groundShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5208142C }
    private val gleamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FFFFFF.toInt() }
    private val chunkPath = Path()
    private val box = RectF()

    fun draw(canvas: Canvas) {
        pieces.draw(canvas, front = false)
        balls(canvas)
        val pile = stage.pillPile
        val shelf = stage.bodies.shelves[0]
        val pileAlpha = stage.pillAlpha * stage.bodiesAlpha
        if (pile != null && shelf.solid && pileAlpha > 0f) {
            canvas.save()
            canvas.translate(shelf.left * px, shelf.top * px)
            pill?.draw(canvas, pile, pileAlpha)
            canvas.restore()
        }
        powder(canvas)
        pieces.draw(canvas, front = true)
    }

    private fun powder(canvas: Canvas) {
        val sky = stage.sky
        val shown = stage.bodiesAlpha
        if (shown <= 0f) return
        for (i in sky.powderLife.indices) {
            val life = sky.powderLife[i]
            if (life <= 0f) continue
            val a = min(1f, life * 1.5f) * shown
            val cx = sky.powderX[i] * px
            val cy = sky.powderY[i] * px
            val s = sky.powderSize[i] * (0.55f + 0.45f * life) * px
            if (s > 1.9f * px) {
                // Irregular sculpted snow chunk (never a flat solid circle)
                chunkPath.rewind()
                chunkPath.moveTo(cx - s, cy - s * 0.35f)
                chunkPath.lineTo(cx + s * 0.30f, cy - s * 0.95f)
                chunkPath.lineTo(cx + s, cy + s * 0.25f)
                chunkPath.lineTo(cx - s * 0.25f, cy + s * 0.85f)
                chunkPath.close()
                chunkShade.alpha = (210f * a).toInt()
                canvas.drawPath(chunkPath, chunkShade)
                dot.alpha = (230f * a).toInt()
                canvas.save()
                canvas.translate(-0.4f * px, -0.4f * px)
                canvas.scale(0.82f, 0.82f, cx, cy)
                canvas.drawPath(chunkPath, dot)
                canvas.restore()
            } else {
                // Soft layered snow mist puff
                dot.alpha = (75f * a).toInt()
                canvas.drawCircle(cx, cy, s * 1.85f, dot)
                dot.alpha = (180f * a).toInt()
                canvas.drawCircle(cx, cy, s * 0.95f, dot)
            }
        }
    }

    private fun balls(canvas: Canvas) {
        val solid = (stage.bodiesAlpha * 255f).toInt()
        if (solid <= 0) return
        for (ball in stage.bodies.balls) {
            // Grounded contact shadow directly beneath the snowball on whichever shelf lies below it
            for (shelf in stage.bodies.shelves) {
                if (!shelf.solid) continue
                if (ball.x > shelf.left - ball.r && ball.x < shelf.right + ball.r && ball.y < shelf.top + 4f) {
                    val gap = (shelf.top - (ball.y + ball.r)).coerceAtLeast(0f)
                    if (gap < 80f) {
                        val factor = 1f - gap / 80f
                        val sw = ball.r * (0.92f + (1f - factor) * 0.50f) * px
                        val sh = (ball.r * 0.26f * factor * px).coerceAtLeast(1.8f * px)
                        groundShadow.alpha = (84f * factor * stage.bodiesAlpha).toInt().coerceIn(0, 120)
                        box.set(ball.x * px - sw, shelf.top * px - sh * 0.45f, ball.x * px + sw, shelf.top * px + sh * 0.85f)
                        canvas.drawOval(box, groundShadow)
                        break
                    }
                }
            }

            val place = if (ball.place >= 0) ball.place else ball.lastPlace
            val tall = if (ball.place >= 0) ball.tall else ball.lastTall
            val r = ball.r * px
            canvas.save()
            canvas.translate(ball.x * px, ball.y * px)
            canvas.rotate((ball.angle - ball.upright) * Degrees)
            wear(canvas, ball, place, tall, behind = true)
            shade.alpha = 0x2E * solid / 255
            canvas.drawCircle(0f, 1.2f * px, r, shade)
            if (art.ball != null) {
                picture.alpha = solid
                box.set(-r * BallArt, -r * BallArt, r * BallArt, r * BallArt)
                canvas.drawBitmap(art.ball, null, box, picture)
            } else {
                dot.alpha = solid
                canvas.drawCircle(0f, 0f, r, dot)
            }
            wear(canvas, ball, place, tall, behind = false)
            canvas.restore()

            // Fixed top-left sky specular highlight so lighting stays grounded while packed-snow dimples rotate underneath
            gleamPaint.alpha = (110 * solid / 255).coerceIn(0, 140)
            canvas.drawCircle(ball.x * px - r * 0.30f, ball.y * px - r * 0.30f, r * 0.16f, gleamPaint)
        }
    }

    private fun wear(canvas: Canvas, ball: StackBall, place: Int, tall: Int, behind: Boolean) {
        if (place < 0) return
        art.parts.forEachIndexed { index, (part, bitmap) ->
            if (part.behind != behind || tall < part.from || place != placeOf(part, tall)) return@forEachIndexed
            // popped on only while it stands, one rolling away already has everything it had
            val pop = if (ball.place >= 0) popped(stage.partAges[index]) else 1f
            if (pop <= 0f) return@forEachIndexed
            val r = ball.r * px
            val halfW = part.width * r / 2f * pop
            val halfH = halfW * bitmap.height / bitmap.width
            val x = part.x * r
            val y = part.y * r - (1f - pop) * r * 0.8f
            picture.alpha = (stage.bodiesAlpha * 255f).toInt()
            box.set(x - halfW, y - halfH, x + halfW, y + halfH)
            canvas.drawBitmap(bitmap, null, box, picture)
        }
    }

    private fun placeOf(part: StackPart, tall: Int): Int = when (part.on) {
        StackSpot.Top -> tall - 1
        StackSpot.Second -> max(0, tall - 2)
        StackSpot.Bottom -> 0
    }

    // a hop past full size and back
    private fun popped(age: Float): Float {
        val t = ((age - 0.06f) / 0.34f).coerceIn(0f, 1f) - 1f
        return 1f + 2.70158f * t * t * t + 1.70158f * t * t
    }

    private companion object {
        const val PillHang = 3.4f
        // the ball's picture has a little air around it
        const val BallArt = 1.06f
        const val Degrees = 180f / PI.toFloat()
    }
}
