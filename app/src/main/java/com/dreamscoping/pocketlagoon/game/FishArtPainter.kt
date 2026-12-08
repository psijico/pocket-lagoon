package com.dreamscoping.pocketlagoon.game

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.PatternType
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Paints a side-view fish from its [FishBodyPlan] and colour variant: fins with rays behind the body,
 * countershaded flank, species pattern, scales, gill cover, lateral line, eye and highlights.
 */
object FishArtPainter {

    /** @param tailAngle degrees the tail swings about its root, for swimming animation frames. */
    fun paint(
        canvas: Canvas,
        width: Int,
        height: Int,
        species: SpeciesDef,
        variant: FishColorVariant,
        tailAngle: Float = 0f
    ) {
        val plan = FishAnatomy.planFor(species.bodyShape)
        val body = FishAnatomy.bodyPath(plan)
        val tail = FishAnatomy.tailPath(plan)
        val bill = FishAnatomy.billPath(plan)

        // Fit the whole fish, fins included, into the canvas with a little breathing room
        val bounds = RectF()
        FishAnatomy.silhouetteWithoutTail(plan).apply { addPath(tail) }.computeBounds(bounds, true)
        // Barbels trail beyond the outline, below and ahead of the mouth
        if (plan.barbels) bounds.union(1f + plan.depth * 0.3f, plan.mouthPoint.y + plan.depth * 0.75f)
        val pad = 0.04f
        val scale = min(width * (1f - pad * 2) / bounds.width(), height * (1f - pad * 2) / bounds.height())
        val matrix = Matrix().apply {
            postTranslate(-bounds.centerX(), -bounds.centerY())
            postScale(scale, scale)
            postTranslate(width / 2f, height / 2f)
        }
        val unit = 1f / scale
        val random = Random(species.id.hashCode() * 31 + variant.variantId.hashCode())

        canvas.save()
        canvas.concat(matrix)

        val dorsal = variant.dorsalHex.toInt()
        val flank = variant.flankHex.toInt()
        val ventral = variant.ventralHex.toInt()
        val fin = variant.finHex.toInt()
        val outline = darken(dorsal, 0.45f)

        // Soft contact shadow so the fish sits on the card instead of floating
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
            // Blur radius is in local units; the canvas matrix scales it to pixels
            maskFilter = BlurMaskFilter(plan.depth * 0.18f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.save()
        canvas.translate(0f, plan.depth * 0.12f)
        canvas.scale(1f, 0.55f, 0.5f, plan.depthBottom)
        canvas.drawPath(body, shadowPaint)
        canvas.restore()

        // Fins behind the body
        val finEdges = plan.dorsal.map { FishAnatomy.finEdge(plan, it, upper = true) to it } +
            listOfNotNull(plan.anal?.let { FishAnatomy.finEdge(plan, it, upper = false) to it })
        finEdges.forEach { (edge, spec) -> drawFin(canvas, FishAnatomy.finPath(edge), edge, spec.rays, fin, outline, unit) }
        if (plan.adipose) drawMembrane(canvas, FishAnatomy.adiposePath(plan), fin, outline, unit)
        if (plan.pelvic) drawMembrane(canvas, FishAnatomy.pelvicPath(plan), fin, outline, unit)
        canvas.save()
        canvas.rotate(tailAngle, 0.03f, 0f)
        drawTail(canvas, plan, tail, fin, outline, unit)
        canvas.restore()

        // Countershaded body
        val top = plan.topY(plan.peakX)
        val bottom = plan.bottomY(plan.peakX)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(dorsal, blend(dorsal, flank, 0.6f), flank, ventral, ventral),
                floatArrayOf(0f, 0.28f, 0.55f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        bill?.let { canvas.drawPath(it, bodyPaint) }
        canvas.drawPath(body, bodyPaint)

        canvas.save()
        canvas.clipPath(body)
        drawPattern(canvas, plan, variant.patternType, variant.patternHex.toInt(), random, unit)
        if (plan.scaled) drawScales(canvas, plan, dorsal, unit)
        drawVolumeShading(canvas, plan, top, bottom)
        drawLateralLine(canvas, plan, outline, unit)
        drawHead(canvas, plan, outline, dorsal, unit)
        canvas.restore()

        drawPectoral(canvas, plan, fin, outline, unit)

        // Crisp outline ties the shapes together
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * unit
            color = withAlpha(outline, 150)
        }
        bill?.let { canvas.drawPath(it, outlinePaint) }
        canvas.drawPath(body, outlinePaint)

        if (plan.barbels) drawBarbels(canvas, plan, outline, unit)
        drawMouth(canvas, plan, outline, unit)
        drawEye(canvas, plan, plan.eyeCenter, unit)
        if (plan.twoEyesUp) {
            val eye = plan.eyeCenter
            drawEye(canvas, plan, PointF(eye.x - plan.eyeRadius * 1.8f, eye.y - plan.eyeRadius * 2.4f), unit)
        }

        canvas.restore()
    }

    private fun drawFin(
        canvas: Canvas,
        path: Path,
        edge: List<Pair<PointF, PointF>>,
        rays: Boolean,
        fin: Int,
        outline: Int,
        unit: Float
    ) {
        drawMembrane(canvas, path, fin, outline, unit)
        if (!rays) return
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * unit
            color = withAlpha(darken(fin, 0.35f), 150)
        }
        edge.forEach { (base, tip) -> canvas.drawLine(base.x, base.y, tip.x, tip.y, rayPaint) }
    }

    private fun drawMembrane(canvas: Canvas, path: Path, fin: Int, outline: Int, unit: Float, alpha: Int = 225) {
        val bounds = RectF().also { path.computeBounds(it, true) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.right, bounds.centerY(), bounds.left, bounds.centerY(),
                withAlpha(fin, alpha), withAlpha(lighten(fin, 0.18f), (alpha * 0.7f).toInt()),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, fill)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * unit
            color = withAlpha(outline, 110)
        })
    }

    private fun drawPectoral(canvas: Canvas, plan: FishBodyPlan, fin: Int, outline: Int, unit: Float) {
        val path = FishAnatomy.pectoralPath(plan)
        drawMembrane(canvas, path, fin, outline, unit, alpha = 165)
        if (plan.gillSlits) return
        val bounds = RectF().also { path.computeBounds(it, true) }
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * unit
            color = withAlpha(darken(fin, 0.4f), 120)
        }
        canvas.save()
        canvas.clipPath(path)
        val base = PointF(bounds.right, bounds.centerY())
        for (i in 0..6) {
            val f = i / 6f
            canvas.drawLine(base.x, base.y, bounds.left, bounds.top + bounds.height() * (0.1f + f * 1.1f), rayPaint)
        }
        canvas.restore()
    }

    private fun drawTail(canvas: Canvas, plan: FishBodyPlan, tail: Path, fin: Int, outline: Int, unit: Float) {
        drawMembrane(canvas, tail, fin, outline, unit)
        if (plan.tail == TailStyle.SHARK || plan.tail == TailStyle.POINTED) return
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * unit
            color = withAlpha(darken(fin, 0.35f), 140)
        }
        canvas.save()
        canvas.clipPath(tail)
        val rays = 11
        for (i in 0..rays) {
            val f = i / rays.toFloat() * 2f - 1f
            canvas.drawLine(
                0.02f, f * plan.peduncle * 0.8f,
                -plan.tailLength * 1.05f, f * plan.tailSpread * 1.15f,
                rayPaint
            )
        }
        canvas.restore()
    }

    private fun drawPattern(canvas: Canvas, plan: FishBodyPlan, type: PatternType, color: Int, random: Random, unit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val headX = 1f - plan.headLength
        when (type) {
            PatternType.COUNTERSHADE_CLEAN -> Unit

            PatternType.LATERAL_LINE_STRIPE -> {
                val stripe = Path()
                val steps = 20
                for (i in 0..steps) {
                    val x = 0.02f + (headX - 0.02f) * i / steps
                    val y = lateralY(plan, x)
                    if (i == 0) stripe.moveTo(x, y) else stripe.lineTo(x, y)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = plan.depth * 0.09f
                paint.alpha = 220
                canvas.drawPath(stripe, paint)
            }

            PatternType.VERTICAL_BARS -> {
                val bars = 6
                paint.alpha = 150
                for (i in 0 until bars) {
                    val x = 0.12f + (headX - 0.16f) * (i + 0.5f) / bars
                    val w = (headX - 0.16f) / bars * 0.45f
                    val top = plan.topY(x)
                    val bottom = top + (plan.bottomY(x) - top) * 0.78f
                    paint.shader = LinearGradient(0f, top, 0f, bottom, color, withAlpha(color, 0), Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(RectF(x - w / 2, top, x + w / 2, bottom), w / 2, w / 2, paint)
                }
            }

            PatternType.MOTTLED_NET -> {
                // Irregular soft blotches of mixed size, denser on the back
                repeat(56) {
                    val x = random.nextFloat() * 0.97f
                    val top = plan.topY(x)
                    val y = top + (plan.bottomY(x) - top) * random.nextFloat().let { it * it } * 0.8f
                    val r = plan.depth * (0.025f + random.nextFloat() * random.nextFloat() * 0.09f)
                    paint.alpha = 50 + random.nextInt(70)
                    canvas.save()
                    canvas.rotate(random.nextFloat() * 180f, x, y)
                    canvas.drawOval(RectF(x - r * (1f + random.nextFloat()), y - r, x + r * (1f + random.nextFloat()), y + r), paint)
                    canvas.restore()
                }
            }

            PatternType.SPOTTED_BODY -> {
                paint.alpha = 230
                repeat(46) {
                    // Spots cluster on the upper flank and towards the tail
                    val x = (random.nextFloat() * random.nextFloat().coerceAtLeast(0.4f)) * 0.98f
                    val top = plan.topY(x)
                    val y = top + (plan.bottomY(x) - top) * random.nextFloat() * 0.6f
                    val r = plan.depth * (0.018f + random.nextFloat() * 0.022f)
                    canvas.drawCircle(x, y, r, paint)
                }
            }

            PatternType.TAIL_OCELLUS -> drawOcellus(canvas, plan, 0.08f, color, unit)

            PatternType.MULTI_TAIL_OCELLUS -> {
                drawOcellus(canvas, plan, 0.07f, color, unit)
                drawOcellus(canvas, plan, 0.18f, color, unit, sizeScale = 0.75f)
                drawOcellus(canvas, plan, 0.27f, color, unit, sizeScale = 0.6f)
            }

            PatternType.BANDED_REEF -> {
                paint.alpha = 200
                listOf(0.2f, headX - 0.08f).forEach { x ->
                    val w = plan.depth * 0.22f
                    canvas.drawRect(RectF(x - w / 2, -1f, x + w / 2, 1f), paint)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = plan.depth * 0.05f
                paint.alpha = 160
                paint.color = lighten(color, 0.55f)
                listOf(0.2f, headX - 0.08f).forEach { x ->
                    val w = plan.depth * 0.22f
                    canvas.drawRect(RectF(x - w / 2, -1f, x + w / 2, 1f), paint)
                }
            }

            PatternType.PELAGIC_IRIDESCENT -> {
                // Wavy dorsal tiger lines plus a scatter of glinting flecks
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = plan.depth * 0.035f
                paint.alpha = 170
                for (i in 0 until 9) {
                    val x0 = 0.08f + i * (headX - 0.1f) / 9f
                    val top = plan.topY(x0)
                    val wave = Path().apply {
                        moveTo(x0, top)
                        val len = (plan.bottomY(x0) - top) * 0.45f
                        quadTo(x0 + 0.03f, top + len * 0.5f, x0 - 0.005f, top + len)
                    }
                    canvas.drawPath(wave, paint)
                }
                val fleck = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(150, 255, 255, 255) }
                repeat(26) {
                    val x = random.nextFloat() * 0.9f
                    val top = plan.topY(x)
                    val y = top + (plan.bottomY(x) - top) * (0.3f + random.nextFloat() * 0.4f)
                    canvas.drawCircle(x, y, 1.4f * unit, fleck)
                }
            }
        }
    }

    private fun drawOcellus(canvas: Canvas, plan: FishBodyPlan, x: Float, color: Int, unit: Float, sizeScale: Float = 1f) {
        val top = plan.topY(x)
        val y = top + (plan.bottomY(x) - top) * 0.32f
        val r = max(plan.peduncle * 0.8f, plan.depth * 0.08f) * sizeScale
        canvas.drawCircle(x, y, r * 1.35f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(lighten(color, 0.7f), 200) })
        canvas.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun drawScales(canvas: Canvas, plan: FishBodyPlan, dorsal: Int, unit: Float) {
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * unit
            color = withAlpha(darken(dorsal, 0.5f), 38)
        }
        val size = plan.depth * 0.085f
        val headX = 1f - plan.headLength
        var row = 0
        var y = plan.topY(plan.peakX) - size
        while (y < plan.bottomY(plan.peakX) + size) {
            var x = if (row % 2 == 0) 0f else size * 0.5f
            while (x < headX) {
                canvas.drawArc(RectF(x - size, y - size * 0.6f, x, y + size * 0.6f), -70f, 140f, false, dark)
                x += size
            }
            y += size * 0.62f
            row++
        }
    }

    private fun drawVolumeShading(canvas: Canvas, plan: FishBodyPlan, top: Float, bottom: Float) {
        val h = bottom - top
        // Sun from above: bright back, a specular streak, and darker rims top and bottom
        canvas.drawRect(-1f, top, 2f, bottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(
                    Color.argb(70, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(55, 255, 255, 255),
                    Color.argb(0, 255, 255, 255), Color.argb(0, 0, 0, 0), Color.argb(80, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.12f, 0.3f, 0.45f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        val glint = RectF(0.3f, top + h * 0.2f, 0.85f, top + h * 0.34f)
        canvas.drawOval(glint, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                glint.centerX(), glint.centerY(), glint.width() / 2f,
                Color.argb(60, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP
            )
        })
    }

    private fun lateralY(plan: FishBodyPlan, x: Float): Float {
        val top = plan.topY(x)
        return top + (plan.bottomY(x) - top) * 0.38f
    }

    private fun drawLateralLine(canvas: Canvas, plan: FishBodyPlan, outline: Int, unit: Float) {
        val line = Path()
        val end = 1f - plan.headLength
        for (i in 0..20) {
            val x = 0.02f + (end - 0.02f) * i / 20f
            if (i == 0) line.moveTo(x, lateralY(plan, x)) else line.lineTo(x, lateralY(plan, x))
        }
        canvas.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * unit
            color = withAlpha(outline, 70)
        })
    }

    private fun drawHead(canvas: Canvas, plan: FishBodyPlan, outline: Int, dorsal: Int, unit: Float) {
        val gillX = 1f - plan.headLength
        val top = plan.topY(gillX)
        val bottom = plan.bottomY(gillX)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 1.8f * unit
            color = withAlpha(outline, 130)
        }
        if (plan.gillSlits) {
            for (i in 0 until 5) {
                val x = gillX + i * plan.headLength * 0.07f
                val y = (plan.topY(x) + plan.bottomY(x)) / 2f
                val len = plan.depth * 0.18f
                canvas.drawLine(x, y - len / 2, x - len * 0.15f, y + len / 2, stroke)
            }
            return
        }
        // Gill cover: a forward-bowed arc with a soft shadow behind it
        val gill = Path().apply {
            moveTo(gillX + 0.01f, top + (bottom - top) * 0.12f)
            quadTo(gillX - plan.depth * 0.18f, (top + bottom) / 2f, gillX + 0.02f, top + (bottom - top) * 0.92f)
        }
        canvas.drawPath(gill, Paint(stroke).apply {
            strokeWidth = 5f * unit
            color = withAlpha(darken(dorsal, 0.6f), 45)
        })
        canvas.drawPath(gill, stroke)
    }

    private fun drawMouth(canvas: Canvas, plan: FishBodyPlan, outline: Int, unit: Float) {
        val mouth = plan.mouthPoint
        val path = Path().apply {
            moveTo(mouth.x - 0.004f, mouth.y)
            quadTo(
                mouth.x - plan.mouthLength * 0.5f, mouth.y + plan.depth * 0.03f,
                mouth.x - plan.mouthLength, mouth.y + plan.depth * 0.015f
            )
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2f * unit
            color = withAlpha(outline, 200)
        })
    }

    private fun drawBarbels(canvas: Canvas, plan: FishBodyPlan, outline: Int, unit: Float) {
        val mouth = plan.mouthPoint
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.2f * unit
            color = withAlpha(darken(outline, 0.2f), 220)
        }
        val reach = plan.depth * 0.9f
        listOf(-0.5f, 0.15f, 0.55f, 0.9f).forEachIndexed { i, droop ->
            val start = PointF(mouth.x - 0.01f - i * 0.006f, mouth.y - plan.depth * 0.05f + i * plan.depth * 0.04f)
            val path = Path().apply {
                moveTo(start.x, start.y)
                quadTo(
                    start.x + reach * 0.25f, start.y + droop * reach * 0.2f,
                    start.x + reach * (0.35f - i * 0.05f), start.y + droop * reach * 0.6f + reach * 0.15f
                )
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawEye(canvas: Canvas, plan: FishBodyPlan, center: PointF, unit: Float) {
        val r = plan.eyeRadius
        canvas.drawCircle(center.x, center.y, r * 1.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 0, 0, 0)
        })
        canvas.drawCircle(center.x, center.y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                center.x, center.y, r,
                intArrayOf(Color.rgb(196, 170, 104), Color.rgb(150, 118, 58), Color.rgb(64, 50, 26)),
                floatArrayOf(0.45f, 0.8f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        canvas.drawCircle(center.x + r * 0.06f, center.y, r * 0.64f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(10, 12, 16)
        })
        canvas.drawCircle(center.x + r * 0.3f, center.y - r * 0.3f, r * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
        })
    }

    private fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
        255,
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    private fun darken(color: Int, amount: Float): Int = blend(color, Color.BLACK, amount)

    private fun lighten(color: Int, amount: Float): Int = blend(color, Color.WHITE, amount)
}
