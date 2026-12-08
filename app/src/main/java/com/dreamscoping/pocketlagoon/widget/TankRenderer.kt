package com.dreamscoping.pocketlagoon.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.dreamscoping.pocketlagoon.data.Cosmetic
import com.dreamscoping.pocketlagoon.data.CosmeticSlot
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.game.FishArtPainter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One fish swimming in the home-screen tank. */
data class TankFish(val species: SpeciesDef, val variant: FishColorVariant)

/**
 * Draws the animation loop for the home-screen tank: up to three pinned fish swimming together over
 * the chosen tank decor, with rising bubbles. Frames are played back by the widget's ViewFlipper.
 */
object TankRenderer {
    const val FRAME_COUNT = 8

    /** Where each fish sits, as (left, top, width) fractions of the frame; the newest pin is in front. */
    private val layouts = mapOf(
        1 to listOf(Slot(0.05f, 0.08f, 0.90f, 0f)),
        2 to listOf(Slot(0.02f, 0.30f, 0.66f, 0f), Slot(0.42f, 0.04f, 0.52f, 2.1f)),
        3 to listOf(Slot(0.02f, 0.42f, 0.52f, 0f), Slot(0.30f, 0.0f, 0.44f, 2.1f), Slot(0.54f, 0.50f, 0.42f, 4.2f))
    )

    private data class Slot(val left: Float, val top: Float, val width: Float, val phaseOffset: Float)

    fun renderFrames(
        fish: List<TankFish>,
        decor: Cosmetic,
        widthPx: Int = 340,
        heightPx: Int = 190,
        frameCount: Int = FRAME_COUNT
    ): List<Bitmap> {
        require(decor.slot == CosmeticSlot.TANK)
        val school = fish.take(3)
        val slots = layouts.getValue(school.size.coerceIn(1, 3))
        val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = android.graphics.Color.argb(170, 230, 248, 255)
        }
        return (0 until frameCount).map { i ->
            val phase = i / frameCount.toFloat() * 2f * PI.toFloat()
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawDecor(canvas, decor, widthPx.toFloat(), heightPx.toFloat(), phase)

            // Back fish first so the newest pin swims in front
            school.indices.reversed().forEach { index ->
                val f = school[index]
                val slot = slots[index]
                val p = phase + slot.phaseOffset
                val w = widthPx * slot.width
                val h = w * 0.5f
                canvas.save()
                canvas.translate(
                    widthPx * slot.left + w * 0.02f * sin(p * 0.5f),
                    heightPx * slot.top + h * 0.05f * sin(p)
                )
                canvas.rotate(2.5f * cos(p), w * 0.45f, h * 0.45f)
                FishArtPainter.paint(canvas, w.toInt(), h.toInt(), f.species, f.variant, tailAngle = 14f * sin(p))
                canvas.restore()
            }

            repeat(3) { b ->
                val t = ((i / frameCount.toFloat()) + b / 3f) % 1f
                val x = widthPx * (0.9f + 0.03f * sin(phase + b))
                val y = heightPx * (0.85f - t * 0.75f)
                canvas.drawCircle(x, y, 2.5f + b * 1.2f, bubble)
            }
            bitmap
        }
    }

    private fun drawDecor(canvas: Canvas, decor: Cosmetic, w: Float, h: Float, phase: Float) {
        val main = decor.primary.toInt()
        val accent = decor.secondary.toInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        when (decor) {
            Cosmetic.TANK_SEAGRASS -> {
                // Blades rooted along the bottom, swaying with the loop
                val blades = listOf(0.06f, 0.14f, 0.24f, 0.72f, 0.82f, 0.93f)
                blades.forEachIndexed { n, x ->
                    val height = h * (0.45f + 0.18f * ((n * 37) % 5) / 4f)
                    val sway = w * 0.03f * sin(phase + n)
                    val base = w * x
                    val path = Path().apply {
                        moveTo(base - w * 0.012f, h)
                        quadTo(base + sway * 0.5f, h - height * 0.5f, base + sway, h - height)
                        quadTo(base + sway * 0.5f + w * 0.02f, h - height * 0.5f, base + w * 0.012f, h)
                        close()
                    }
                    fill.color = if (n % 2 == 0) main else accent
                    canvas.drawPath(path, fill)
                }
            }
            Cosmetic.TANK_CORAL -> {
                // Branching coral on the left, round brain coral on the right
                fill.color = main
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = main
                    style = Paint.Style.STROKE
                    strokeWidth = w * 0.022f
                    strokeCap = Paint.Cap.ROUND
                }
                val bx = w * 0.12f
                canvas.drawLine(bx, h, bx, h * 0.62f, stroke)
                canvas.drawLine(bx, h * 0.78f, bx - w * 0.06f, h * 0.6f, stroke)
                canvas.drawLine(bx, h * 0.72f, bx + w * 0.06f, h * 0.55f, stroke)
                fill.color = accent
                canvas.drawOval(RectF(w * 0.76f, h * 0.8f, w * 0.96f, h * 1.08f), fill)
                fill.color = main
                canvas.drawCircle(w * 0.7f, h * 0.95f, w * 0.04f, fill)
            }
            Cosmetic.TANK_TREASURE -> {
                // Small chest on the sand, its lid bobbing open with a sparkle
                fill.color = android.graphics.Color.argb(150, 230, 205, 150)
                canvas.drawOval(RectF(-w * 0.1f, h * 0.88f, w * 1.1f, h * 1.2f), fill)
                val cx = w * 0.8f
                val cw = w * 0.16f
                val ch = h * 0.16f
                fill.color = main
                canvas.drawRect(cx - cw / 2, h * 0.96f - ch, cx + cw / 2, h * 0.96f, fill)
                val lidLift = ch * 0.15f * (1f + sin(phase)) / 2f
                canvas.drawRoundRect(RectF(cx - cw / 2, h * 0.96f - ch * 1.45f - lidLift, cx + cw / 2, h * 0.96f - ch - lidLift), cw * 0.2f, cw * 0.2f, fill)
                fill.color = accent
                canvas.drawRect(cx - cw * 0.06f, h * 0.96f - ch * 1.05f, cx + cw * 0.06f, h * 0.96f - ch * 0.6f, fill)
                fill.alpha = (120 + 120 * (1f + sin(phase * 2f)) / 2f).toInt()
                canvas.drawCircle(cx + cw * 0.3f, h * 0.96f - ch * 1.7f - lidLift, w * 0.012f, fill)
            }
            else -> Unit
        }
    }
}
