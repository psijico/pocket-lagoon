package com.dreamscoping.pocketlagoon.game

import android.graphics.Path
import android.graphics.PointF
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class TailStyle { FORKED, LUNATE, ROUNDED, SQUARE, SHARK, POINTED }

/** A fin along the back or belly, in body-length units (0 = tail base, 1 = snout). */
data class FinSpec(
    val back: Float,
    val front: Float,
    val height: Float,
    val spiny: Boolean = false,
    val sweep: Float = 0.35f,
    val rays: Boolean = true
)

/**
 * Side-view anatomy of a body shape. The fish faces right; x runs from the tail base (0) to the
 * snout (1), y is in the same units with negative values above the midline.
 */
data class FishBodyPlan(
    val depth: Float,
    val peakX: Float,
    val bellyShare: Float = 0.5f,
    val headBlunt: Float,
    val mouthY: Float = 0f,
    val mouthLength: Float = 0.08f,
    val peduncle: Float,
    val tail: TailStyle,
    val tailLength: Float,
    val tailSpread: Float,
    val dorsal: List<FinSpec>,
    val anal: FinSpec?,
    val adipose: Boolean = false,
    val pelvic: Boolean = true,
    val pectoralLength: Float = 0.14f,
    val headLength: Float = 0.27f,
    val eyeSize: Float = 0.12f,
    val bill: Float = 0f,
    val barbels: Boolean = false,
    val gillSlits: Boolean = false,
    val scaled: Boolean = true,
    val twoEyesUp: Boolean = false
) {
    val depthTop: Float get() = depth * (1f - bellyShare)
    val depthBottom: Float get() = depth * bellyShare
    val mouthPoint: PointF get() = PointF(1f, mouthY * depth)

    /** Upper body edge at [x]. */
    fun topY(x: Float): Float = profileY(x, -depthTop, peduncleSign = -1f)

    /** Lower body edge at [x]. */
    fun bottomY(x: Float): Float = profileY(x, depthBottom, peduncleSign = 1f)

    private fun profileY(x: Float, peak: Float, peduncleSign: Float): Float {
        val snout = mouthY * depth
        return if (x <= peakX) {
            val t = (x / peakX).coerceIn(0f, 1f)
            val ped = peduncleSign * peduncle
            // Slow start keeps a slim tail stem before the body swells
            ped + (peak - ped) * sin(t * PI / 2).toFloat().pow(1.5f)
        } else {
            val t = ((x - peakX) / (1f - peakX)).coerceIn(0f, 1f)
            // Blunt heads hold their depth longer before closing on the snout
            val ease = 1f - cos(t * PI / 2).toFloat()
            val shaped = ease * (1f - headBlunt * 0.45f) + ease * ease * ease * headBlunt * 0.45f
            peak + (snout - peak) * shaped
        }
    }

    val eyeCenter: PointF
        get() {
            val x = 1f - headLength * 0.32f
            val top = topY(x)
            val mouth = mouthY * depth
            return PointF(x, mouth + (top - mouth) * 0.55f)
        }

    val eyeRadius: Float get() = (eyeSize * depth).coerceIn(0.015f, 0.04f)
}

object FishAnatomy {

    fun planFor(shape: FishBodyShape): FishBodyPlan = when (shape) {
        FishBodyShape.SUNFISH -> FishBodyPlan(
            depth = 0.62f, peakX = 0.52f, headBlunt = 0.55f, mouthY = -0.05f, mouthLength = 0.05f,
            peduncle = 0.075f, tail = TailStyle.SQUARE, tailLength = 0.24f, tailSpread = 0.3f,
            dorsal = listOf(
                FinSpec(back = 0.12f, front = 0.4f, height = 0.15f, sweep = 0.25f),
                FinSpec(back = 0.38f, front = 0.68f, height = 0.11f, spiny = true, sweep = 0.4f)
            ),
            anal = FinSpec(back = 0.12f, front = 0.42f, height = 0.13f, sweep = 0.25f),
            headLength = 0.3f, eyeSize = 0.1f
        )

        FishBodyShape.BASS -> FishBodyPlan(
            depth = 0.31f, peakX = 0.55f, headBlunt = 0.35f, mouthY = -0.05f, mouthLength = 0.15f,
            peduncle = 0.065f, tail = TailStyle.SQUARE, tailLength = 0.22f, tailSpread = 0.2f,
            dorsal = listOf(
                FinSpec(back = 0.12f, front = 0.36f, height = 0.13f, sweep = 0.25f),
                FinSpec(back = 0.38f, front = 0.68f, height = 0.12f, spiny = true, sweep = 0.4f)
            ),
            anal = FinSpec(back = 0.12f, front = 0.3f, height = 0.1f, sweep = 0.3f),
            headLength = 0.3f
        )

        FishBodyShape.CATFISH -> FishBodyPlan(
            depth = 0.23f, peakX = 0.68f, bellyShare = 0.55f, headBlunt = 0.85f, mouthY = 0.05f,
            mouthLength = 0.07f, peduncle = 0.06f, tail = TailStyle.FORKED, tailLength = 0.2f, tailSpread = 0.18f,
            dorsal = listOf(FinSpec(back = 0.56f, front = 0.66f, height = 0.15f, spiny = true, sweep = 0.5f)),
            anal = FinSpec(back = 0.05f, front = 0.36f, height = 0.07f, sweep = 0.2f),
            adipose = true, pectoralLength = 0.15f, headLength = 0.26f, eyeSize = 0.1f,
            barbels = true, scaled = false
        )

        FishBodyShape.PIKE_GAR -> FishBodyPlan(
            depth = 0.14f, peakX = 0.45f, headBlunt = 0.05f, mouthY = 0.05f, mouthLength = 0.16f,
            peduncle = 0.045f, tail = TailStyle.ROUNDED, tailLength = 0.16f, tailSpread = 0.13f,
            dorsal = listOf(FinSpec(back = 0.03f, front = 0.17f, height = 0.09f, sweep = 0.4f)),
            anal = FinSpec(back = 0.03f, front = 0.17f, height = 0.08f, sweep = 0.4f),
            headLength = 0.34f, eyeSize = 0.22f, bill = 0.14f
        )

        FishBodyShape.BOWFIN -> FishBodyPlan(
            depth = 0.24f, peakX = 0.55f, headBlunt = 0.6f, mouthY = 0f, mouthLength = 0.1f,
            peduncle = 0.08f, tail = TailStyle.ROUNDED, tailLength = 0.2f, tailSpread = 0.19f,
            dorsal = listOf(FinSpec(back = 0.06f, front = 0.64f, height = 0.075f, sweep = 0.15f)),
            anal = FinSpec(back = 0.06f, front = 0.22f, height = 0.07f, sweep = 0.3f),
            headLength = 0.27f, eyeSize = 0.12f
        )

        FishBodyShape.SNOOK -> FishBodyPlan(
            depth = 0.24f, peakX = 0.55f, headBlunt = 0.15f, mouthY = -0.08f, mouthLength = 0.14f,
            peduncle = 0.05f, tail = TailStyle.FORKED, tailLength = 0.22f, tailSpread = 0.19f,
            dorsal = listOf(
                FinSpec(back = 0.12f, front = 0.34f, height = 0.12f, sweep = 0.3f),
                FinSpec(back = 0.4f, front = 0.62f, height = 0.15f, spiny = true, sweep = 0.4f)
            ),
            anal = FinSpec(back = 0.12f, front = 0.26f, height = 0.1f, sweep = 0.3f),
            headLength = 0.32f
        )

        FishBodyShape.DRUM -> FishBodyPlan(
            depth = 0.33f, peakX = 0.6f, bellyShare = 0.42f, headBlunt = 0.55f, mouthY = 0.22f,
            mouthLength = 0.07f, peduncle = 0.065f, tail = TailStyle.SQUARE, tailLength = 0.21f, tailSpread = 0.2f,
            dorsal = listOf(
                FinSpec(back = 0.1f, front = 0.44f, height = 0.11f, sweep = 0.2f),
                FinSpec(back = 0.45f, front = 0.68f, height = 0.14f, spiny = true, sweep = 0.4f)
            ),
            anal = FinSpec(back = 0.12f, front = 0.24f, height = 0.1f, sweep = 0.3f),
            headLength = 0.29f
        )

        FishBodyShape.TROUT_MACKEREL -> FishBodyPlan(
            depth = 0.23f, peakX = 0.52f, headBlunt = 0.25f, mouthY = -0.02f, mouthLength = 0.1f,
            peduncle = 0.04f, tail = TailStyle.FORKED, tailLength = 0.23f, tailSpread = 0.22f,
            dorsal = listOf(FinSpec(back = 0.44f, front = 0.62f, height = 0.13f, sweep = 0.4f)),
            anal = FinSpec(back = 0.14f, front = 0.26f, height = 0.09f, sweep = 0.35f),
            adipose = true, headLength = 0.26f
        )

        FishBodyShape.SNAPPER_GRUNT -> FishBodyPlan(
            depth = 0.36f, peakX = 0.56f, headBlunt = 0.3f, mouthY = 0.02f, mouthLength = 0.1f,
            peduncle = 0.055f, tail = TailStyle.FORKED, tailLength = 0.22f, tailSpread = 0.24f,
            dorsal = listOf(FinSpec(back = 0.14f, front = 0.68f, height = 0.12f, spiny = true, sweep = 0.3f)),
            anal = FinSpec(back = 0.13f, front = 0.3f, height = 0.11f, sweep = 0.35f),
            headLength = 0.3f
        )

        FishBodyShape.FLATFISH -> FishBodyPlan(
            depth = 0.46f, peakX = 0.5f, headBlunt = 0.7f, mouthY = 0.05f, mouthLength = 0.06f,
            peduncle = 0.06f, tail = TailStyle.ROUNDED, tailLength = 0.17f, tailSpread = 0.17f,
            dorsal = listOf(FinSpec(back = 0.04f, front = 0.88f, height = 0.07f, sweep = 0.1f)),
            anal = FinSpec(back = 0.04f, front = 0.74f, height = 0.07f, sweep = 0.1f),
            pelvic = false, pectoralLength = 0.1f, headLength = 0.26f, eyeSize = 0.07f, twoEyesUp = true
        )

        FishBodyShape.GROUPER_HOGFISH -> FishBodyPlan(
            depth = 0.36f, peakX = 0.5f, headBlunt = 0.45f, mouthY = 0.02f, mouthLength = 0.15f,
            peduncle = 0.085f, tail = TailStyle.ROUNDED, tailLength = 0.2f, tailSpread = 0.22f,
            dorsal = listOf(FinSpec(back = 0.13f, front = 0.7f, height = 0.11f, spiny = true, sweep = 0.25f)),
            anal = FinSpec(back = 0.12f, front = 0.28f, height = 0.11f, sweep = 0.25f),
            pectoralLength = 0.16f, headLength = 0.33f, eyeSize = 0.1f
        )

        FishBodyShape.SHARK_RAY -> FishBodyPlan(
            depth = 0.2f, peakX = 0.6f, bellyShare = 0.52f, headBlunt = 0.3f, mouthY = 0.25f,
            mouthLength = 0.07f, peduncle = 0.035f, tail = TailStyle.SHARK, tailLength = 0.3f, tailSpread = 0.2f,
            dorsal = listOf(
                FinSpec(back = 0.1f, front = 0.15f, height = 0.05f, sweep = 0.4f, rays = false),
                FinSpec(back = 0.46f, front = 0.6f, height = 0.2f, sweep = 0.55f, rays = false)
            ),
            anal = FinSpec(back = 0.08f, front = 0.13f, height = 0.05f, sweep = 0.4f, rays = false),
            pectoralLength = 0.22f, headLength = 0.25f, eyeSize = 0.08f, gillSlits = true, scaled = false
        )

        FishBodyShape.EEL -> FishBodyPlan(
            depth = 0.1f, peakX = 0.6f, headBlunt = 0.35f, mouthY = 0.05f, mouthLength = 0.06f,
            peduncle = 0.02f, tail = TailStyle.POINTED, tailLength = 0.07f, tailSpread = 0.05f,
            dorsal = listOf(FinSpec(back = 0f, front = 0.62f, height = 0.04f, sweep = 0.1f, rays = false)),
            anal = FinSpec(back = 0f, front = 0.5f, height = 0.035f, sweep = 0.1f, rays = false),
            pelvic = false, pectoralLength = 0.05f, headLength = 0.14f, eyeSize = 0.22f, scaled = false
        )

        FishBodyShape.TARPON_JACK -> FishBodyPlan(
            depth = 0.34f, peakX = 0.56f, headBlunt = 0.55f, mouthY = 0.02f, mouthLength = 0.08f,
            peduncle = 0.032f, tail = TailStyle.LUNATE, tailLength = 0.26f, tailSpread = 0.3f,
            dorsal = listOf(
                FinSpec(back = 0.1f, front = 0.42f, height = 0.12f, sweep = 0.45f),
                FinSpec(back = 0.46f, front = 0.58f, height = 0.07f, spiny = true, sweep = 0.4f)
            ),
            anal = FinSpec(back = 0.1f, front = 0.36f, height = 0.11f, sweep = 0.45f),
            headLength = 0.28f
        )

        FishBodyShape.MAHI_PELAGIC -> FishBodyPlan(
            depth = 0.29f, peakX = 0.8f, headBlunt = 0.95f, mouthY = 0.18f, mouthLength = 0.06f,
            peduncle = 0.03f, tail = TailStyle.LUNATE, tailLength = 0.26f, tailSpread = 0.28f,
            dorsal = listOf(FinSpec(back = 0.06f, front = 0.92f, height = 0.09f, sweep = 0.2f)),
            anal = FinSpec(back = 0.06f, front = 0.46f, height = 0.08f, sweep = 0.2f),
            headLength = 0.22f
        )

        FishBodyShape.BILLFISH -> FishBodyPlan(
            depth = 0.2f, peakX = 0.6f, headBlunt = 0.35f, mouthY = 0.05f, mouthLength = 0.06f,
            peduncle = 0.025f, tail = TailStyle.LUNATE, tailLength = 0.3f, tailSpread = 0.32f,
            dorsal = listOf(FinSpec(back = 0.36f, front = 0.86f, height = 0.24f, sweep = 0.3f)),
            anal = FinSpec(back = 0.14f, front = 0.3f, height = 0.1f, sweep = 0.5f),
            pectoralLength = 0.18f, headLength = 0.24f, bill = 0.32f
        )
    }

    fun bodyPath(plan: FishBodyPlan): Path {
        val path = Path()
        val steps = 28
        // Upper edge from tail base to snout, then lower edge back to the tail base
        path.moveTo(0f, plan.topY(0f))
        for (i in 1..steps) {
            val x = i / steps.toFloat()
            path.lineTo(x, plan.topY(x))
        }
        for (i in steps downTo 0) {
            val x = i / steps.toFloat()
            path.lineTo(x, plan.bottomY(x))
        }
        // Rounded stem end where the tail fin takes over
        path.quadTo(-plan.peduncle * 0.7f, 0f, 0f, plan.topY(0f))
        path.close()
        return path
    }

    fun billPath(plan: FishBodyPlan): Path? {
        if (plan.bill <= 0f) return null
        val mouth = plan.mouthPoint
        val base = plan.depth * 0.16f
        return Path().apply {
            moveTo(0.94f, mouth.y - base)
            quadTo(1f + plan.bill * 0.5f, mouth.y - base * 0.35f, 1f + plan.bill, mouth.y)
            quadTo(1f + plan.bill * 0.5f, mouth.y + base * 0.35f, 0.94f, mouth.y + base)
            close()
        }
    }

    /** Caudal fin, attached at x = 0 and extending left. */
    fun tailPath(plan: FishBodyPlan): Path {
        val t = plan.tailLength
        val h = plan.tailSpread
        val p = plan.peduncle
        // The root sits under the body so the join reads as one tapered stem
        val root = 0.06f
        return Path().apply {
            moveTo(root, -p)
            when (plan.tail) {
                TailStyle.FORKED -> {
                    quadTo(-t * 0.45f, -h * 0.55f, -t, -h)
                    quadTo(-t * 0.62f, -h * 0.25f, -t * 0.55f, 0f)
                    quadTo(-t * 0.62f, h * 0.25f, -t, h)
                    quadTo(-t * 0.45f, h * 0.55f, root, p)
                }
                TailStyle.LUNATE -> {
                    quadTo(-t * 0.35f, -h * 0.35f, -t, -h * 1.05f)
                    quadTo(-t * 0.5f, -h * 0.4f, -t * 0.3f, 0f)
                    quadTo(-t * 0.5f, h * 0.4f, -t, h * 1.05f)
                    quadTo(-t * 0.35f, h * 0.35f, root, p)
                }
                TailStyle.ROUNDED -> {
                    cubicTo(-t * 0.35f, -h * 1.05f, -t, -h * 0.85f, -t, 0f)
                    cubicTo(-t, h * 0.85f, -t * 0.35f, h * 1.05f, root, p)
                }
                TailStyle.SQUARE -> {
                    quadTo(-t * 0.5f, -h * 0.75f, -t, -h)
                    quadTo(-t * 0.82f, 0f, -t, h)
                    quadTo(-t * 0.5f, h * 0.75f, root, p)
                }
                TailStyle.SHARK -> {
                    quadTo(-t * 0.5f, -h * 0.55f, -t, -h * 1.25f)
                    quadTo(-t * 0.72f, -h * 0.35f, -t * 0.52f, h * 0.05f)
                    lineTo(-t * 0.42f, h * 0.62f)
                    quadTo(-t * 0.2f, h * 0.38f, root, p)
                }
                TailStyle.POINTED -> {
                    quadTo(-t * 0.5f, -h, -t, 0f)
                    quadTo(-t * 0.5f, h, root, p)
                }
            }
            close()
        }
    }

    /** Fin edge points from front base to back base, used for both outline and rays. */
    fun finEdge(plan: FishBodyPlan, fin: FinSpec, upper: Boolean): List<Pair<PointF, PointF>> {
        val n = ((fin.front - fin.back) * 40f).toInt().coerceIn(4, 30)
        val sign = if (upper) -1f else 1f
        return (0..n).map { i ->
            val f = i / n.toFloat()
            val x = fin.front + (fin.back - fin.front) * f
            val baseY = (if (upper) plan.topY(x) else plan.bottomY(x)) - sign * 0.008f
            val profile = if (fin.spiny) {
                // Spiny fins peak early and fall away, with membrane notches between spines
                val peak = sin(((f * 0.9f + 0.1f).coerceAtMost(1f)) * PI).toFloat().coerceAtLeast(0.25f)
                if (i % 2 == 1) peak * 0.72f else peak
            } else {
                (sin((f * 0.85f + 0.15f) * PI).toFloat() * 0.85f + 0.15f) * (1f - f * 0.25f)
            }
            val height = fin.height * profile * if (i == 0 || i == n) 0.15f else 1f
            val edge = PointF(x - fin.sweep * height, baseY + sign * height)
            PointF(x, baseY) to edge
        }
    }

    fun finPath(edge: List<Pair<PointF, PointF>>): Path = Path().apply {
        val (firstBase, _) = edge.first()
        moveTo(firstBase.x, firstBase.y)
        edge.forEachIndexed { i, (_, tip) ->
            if (i == 0) {
                lineTo(tip.x, tip.y)
            } else {
                val prev = edge[i - 1].second
                quadTo(prev.x, prev.y, (prev.x + tip.x) / 2f, (prev.y + tip.y) / 2f)
            }
        }
        val last = edge.last()
        lineTo(last.second.x, last.second.y)
        lineTo(last.first.x, last.first.y)
        // Close along the body edge back to the front base
        edge.asReversed().forEach { (base, _) -> lineTo(base.x, base.y) }
        close()
    }

    fun adiposePath(plan: FishBodyPlan): Path {
        val x0 = 0.1f
        val x1 = 0.2f
        val y0 = plan.topY(x0) + 0.006f
        val y1 = plan.topY(x1) + 0.006f
        return Path().apply {
            moveTo(x1, y1)
            cubicTo(x1 - 0.02f, y1 - 0.06f, x0 - 0.02f, y0 - 0.05f, x0 - 0.01f, y0)
            close()
        }
    }

    fun pelvicPath(plan: FishBodyPlan): Path {
        val x = (plan.peakX + 0.06f).coerceAtMost(0.75f)
        val y = plan.bottomY(x) - 0.01f
        val len = plan.depth * 0.32f
        return Path().apply {
            moveTo(x + 0.03f, y)
            quadTo(x - len * 0.2f, y + len * 0.5f, x - len * 0.6f, y + len * 0.55f)
            quadTo(x - len * 0.2f, y + len * 0.15f, x - 0.02f, y)
            close()
        }
    }

    /** Pectoral fin drawn over the flank just behind the gill cover. */
    fun pectoralPath(plan: FishBodyPlan): Path {
        val x = 1f - plan.headLength - 0.01f
        val mid = (plan.topY(x) + plan.bottomY(x)) / 2f
        val y = mid + (plan.bottomY(x) - mid) * 0.35f
        val len = plan.pectoralLength
        return Path().apply {
            moveTo(x + 0.01f, y - 0.015f)
            cubicTo(x - len * 0.4f, y - len * 0.35f, x - len, y - len * 0.05f, x - len * 0.95f, y + len * 0.18f)
            cubicTo(x - len * 0.6f, y + len * 0.22f, x - len * 0.2f, y + 0.03f, x + 0.01f, y + 0.015f)
            close()
        }
    }

    /** Body, bill and fins merged into one outline, for silhouettes. Tail excluded so it can wag. */
    fun silhouetteWithoutTail(plan: FishBodyPlan): Path = Path().apply {
        addPath(bodyPath(plan))
        billPath(plan)?.let { addPath(it) }
        plan.dorsal.forEach { addPath(finPath(finEdge(plan, it, upper = true))) }
        plan.anal?.let { addPath(finPath(finEdge(plan, it, upper = false))) }
        if (plan.pelvic) addPath(pelvicPath(plan))
        addPath(pectoralPath(plan))
        fillType = Path.FillType.WINDING
    }
}
