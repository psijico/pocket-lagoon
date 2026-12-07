package com.dreamscoping.pocketlagoon.ui.fishing

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.ActiveShadow
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import com.dreamscoping.pocketlagoon.game.FishingEngine
import com.dreamscoping.pocketlagoon.game.FishingPhase
import com.dreamscoping.pocketlagoon.game.ShadowBehavior
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val ShadowSilhouetteColor = Color(0xFF1B2228)
private const val WATER_HORIZON_FRACTION = 0.30f
private const val WATER_BOTTOM_FRACTION = 0.78f
private val DEPTH_DRAW_ORDER = listOf(DepthZone.BOTTOM, DepthZone.MID_COLUMN, DepthZone.SURFACE)
private val AIM_TICK_ANGLES_DEG = listOf(-45.0, 0.0, 45.0)

private data class SpotPalette(
    val skyTop: Color,
    val skyHorizon: Color,
    val waterFar: Color,
    val waterNear: Color,
    val shimmerColor: Color
)

private data class LoadedBiomeBitmaps(
    val bg: ImageBitmap? = null,
    val depthOverlay: ImageBitmap? = null,
    val foreProps: ImageBitmap? = null
)

private fun paletteFor(spot: WaterBody): SpotPalette = when (spot) {
    WaterBody.FRESHWATER_CANAL -> SpotPalette(
        skyTop = Color(0xFF284360),
        skyHorizon = Color(0xFFF4C593),
        waterFar = Color(0xFF2E5C6B),
        waterNear = Color(0xFF123240),
        shimmerColor = Color(0x45FFE3B3)
    )

    WaterBody.LILY_PADS_SWAMP -> SpotPalette(
        skyTop = Color(0xFF2C5B63),
        skyHorizon = Color(0xFFD5EAD0),
        waterFar = Color(0xFF215E51),
        waterNear = Color(0xFF0C2F2A),
        shimmerColor = Color(0x36D5F8E8)
    )

    WaterBody.DEEP_RIVER_SPRINGS -> SpotPalette(
        skyTop = Color(0xFF1D5E82),
        skyHorizon = Color(0xFFCDEEF5),
        waterFar = Color(0xFF258E9C),
        waterNear = Color(0xFF0B4154),
        shimmerColor = Color(0x4CB3FAFF)
    )

    WaterBody.BRACKISH_ESTUARY -> SpotPalette(
        skyTop = Color(0xFF3D3461),
        skyHorizon = Color(0xFFF8BE6A),
        waterFar = Color(0xFF3B787B),
        waterNear = Color(0xFF163F46),
        shimmerColor = Color(0x52FFD27D)
    )

    WaterBody.GRASS_FLATS -> SpotPalette(
        skyTop = Color(0xFF217BB5),
        skyHorizon = Color(0xFFDDF5FA),
        waterFar = Color(0xFF2EA8A8),
        waterNear = Color(0xFF145E69),
        shimmerColor = Color(0x52E6FFFF)
    )

    WaterBody.OFFSHORE_REEF_PIER -> SpotPalette(
        skyTop = Color(0xFF132D5E),
        skyHorizon = Color(0xFFA7D3F2),
        waterFar = Color(0xFF1B5294),
        waterNear = Color(0xFF09224D),
        shimmerColor = Color(0x4ACAE8FF)
    )
}

@Composable
fun WaterSceneCanvas(
    waterBody: WaterBody,
    phase: FishingPhase,
    activeShadows: List<ActiveShadow>,
    targetDepthZone: DepthZone,
    castPower: Float,
    castAngle: Float,
    isDraggingBobber: Boolean,
    dragTargetXNorm: Float,
    dragTargetYNorm: Float,
    bobberXNorm: Float,
    bobberYNorm: Float,
    nibbleDipIntensity: Float,
    catchProgress: Float,
    lineTension: Float,
    isFishSurging: Boolean,
    engagedShadowId: Long? = null,
    onWaterDragStart: (Float, Float) -> Unit = { _, _ -> },
    onWaterDragMove: (Float, Float) -> Unit = { _, _ -> },
    onWaterDragDrop: () -> Unit = {},
    onWaterDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "water_scene_anim")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val ripplePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_phase"
    )
    val fightPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fight_phase"
    )

    val density = LocalDensity.current
    val questionTextSizePx = with(density) { 14.sp.toPx() }
    val pillTextSizePx = with(density) { 11.5.sp.toPx() }
    val waterTopPadPx = with(density) { 5.dp.toPx() }
    val dragBottomGuardPx = with(density) { 14.dp.toPx() }

    val questionPaint = remember(questionTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFF0B8.toInt()
            textSize = questionTextSizePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val distanceBadgePaint = remember(pillTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFF6D6.toInt()
            textSize = pillTextSizePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val mismatchBadgePaint = remember(pillTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFD0BD.toInt()
            textSize = pillTextSizePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    // Hoist PathEffects and reusable Paths to avoid per-frame DrawScope allocations
    val zoneDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 14f)) }
    val arcDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 11f)) }
    val fanDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 10f)) }
    val sightDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 12f)) }
    val reusableArcPath = remember { Path() }
    val reusableLinePath = remember { Path() }
    val reusableRodPath = remember { Path() }
    val reusableShadowPath = remember { Path() }

    val currentOnDragStart by rememberUpdatedState(onWaterDragStart)
    val currentOnDragMove by rememberUpdatedState(onWaterDragMove)
    val currentOnDragDrop by rememberUpdatedState(onWaterDragDrop)
    val currentOnDragCancel by rememberUpdatedState(onWaterDragCancel)

    val context = LocalContext.current.applicationContext
    val biomeAssets = remember(waterBody) { VisualAssetRegistry.biomeLayers(waterBody) }
    val loadedBitmaps by produceState(initialValue = LoadedBiomeBitmaps(), key1 = waterBody) {
        value = withContext(Dispatchers.Default) {
            val res = context.resources
            LoadedBiomeBitmaps(
                bg = FishSpriteRenderer.decodeSampledBitmap(
                    res, biomeAssets.backgroundRes, 540, 960, Bitmap.Config.RGB_565
                )?.asImageBitmap(),
                depthOverlay = FishSpriteRenderer.decodeSampledBitmap(
                    res, biomeAssets.waterDepthOverlayRes, 540, 960, Bitmap.Config.ARGB_8888
                )?.asImageBitmap(),
                foreProps = FishSpriteRenderer.decodeSampledBitmap(
                    res, biomeAssets.forePropsRes, 540, 960, Bitmap.Config.ARGB_8888
                )?.asImageBitmap()
            )
        }
    }

    val palette = remember(waterBody) { paletteFor(waterBody) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(phase, waterTopPadPx, dragBottomGuardPx) {
                if (phase != FishingPhase.IDLE) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val waterTopY = h * WATER_HORIZON_FRACTION + waterTopPadPx
                    val waterBottomY = (h * WATER_BOTTOM_FRACTION - dragBottomGuardPx).coerceAtLeast(waterTopY + 80f)
                    // Align drag start strictly to playable water bounds (no sky taps or bottom HUD overlap)
                    if (down.position.y < waterTopY || down.position.y > waterBottomY) {
                        return@awaitEachGesture
                    }
                    val waterSpanY = (h * WATER_BOTTOM_FRACTION - waterTopY).coerceAtLeast(100f)

                    fun toWaterX(px: Float): Float = (px / w).coerceIn(0.08f, 0.92f)
                    fun toWaterY(py: Float): Float = ((py - waterTopY) / waterSpanY)
                        .coerceIn(FishingEngine.WATER_MIN_Y_NORM, FishingEngine.WATER_MAX_Y_NORM)

                    var dropped = false
                    currentOnDragStart(toWaterX(down.position.x), toWaterY(down.position.y))
                    down.consume()

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                dropped = true
                                break
                            }
                            currentOnDragMove(toWaterX(change.position.x), toWaterY(change.position.y))
                            change.consume()
                        }
                        if (dropped) {
                            currentOnDragDrop()
                        }
                    } finally {
                        if (!dropped) {
                            currentOnDragCancel()
                        }
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val dpScale = (density.density / 2.625f).coerceIn(0.75f, 1.5f)
        val dstFullSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
        val horizonY = h * WATER_HORIZON_FRACTION
        val waterTopY = horizonY + waterTopPadPx
        val waterBottomY = h * WATER_BOTTOM_FRACTION
        val waterSpanY = (waterBottomY - waterTopY).coerceAtLeast(100f)

        // --- LAYER 1 & 2: 2.5D Biome Background Art (with palette gradient fallback while decoding) ---
        val bgBitmap = loadedBitmaps.bg
        if (bgBitmap != null) {
            drawImage(
                image = bgBitmap,
                dstOffset = IntOffset.Zero,
                dstSize = dstFullSize
            )
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.skyTop, palette.skyHorizon),
                    startY = 0f,
                    endY = horizonY
                ),
                size = Size(w, horizonY)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.waterFar, palette.waterNear),
                    startY = horizonY,
                    endY = h
                ),
                topLeft = Offset(0f, horizonY),
                size = Size(w, h - horizonY)
            )
        }

        // Subtle highlight band showing the active tackle's target DepthZone
        val zoneTopY = waterTopY + waterSpanY * targetDepthZone.minYFraction
        val zoneHeight = waterSpanY * (targetDepthZone.maxYFraction - targetDepthZone.minYFraction)
        drawRect(
            color = Color(0x14B8F5FF),
            topLeft = Offset(0f, zoneTopY),
            size = Size(w, zoneHeight)
        )
        drawLine(
            color = Color(0x28FFFFFF),
            start = Offset(0f, zoneTopY),
            end = Offset(w, zoneTopY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = zoneDashEffect
        )
        drawLine(
            color = Color(0x28FFFFFF),
            start = Offset(0f, zoneTopY + zoneHeight),
            end = Offset(w, zoneTopY + zoneHeight),
            strokeWidth = 1.dp.toPx(),
            pathEffect = zoneDashEffect
        )

        // Symmetrically centered perspective water shimmer lines
        val shimmerCenterX = w * 0.50f
        for (i in 0 until 8) {
            val depth = i / 7f
            val y = horizonY + (h - horizonY) * (0.06f + depth * depth * 0.84f)
            val drift = sin(wavePhase + i * 0.8f) * (8f + depth * 12f) * dpScale
            val halfSpan = w * (0.12f + depth * 0.24f)
            val cx = shimmerCenterX + drift
            drawLine(
                color = palette.shimmerColor.copy(alpha = (0.38f - depth * 0.20f).coerceAtLeast(0.08f)),
                start = Offset(cx - halfSpan, y),
                end = Offset(cx + halfSpan, y),
                strokeWidth = (1.2.dp.toPx() + depth * 1.4.dp.toPx()),
                cap = StrokeCap.Round
            )
        }

        // --- LAYER 3: Active Underwater Dark Fish Silhouettes (zero-allocation depth-ordered draw) ---
        if (phase != FishingPhase.REELING) {
            for (zone in DEPTH_DRAW_ORDER) {
                for (shadow in activeShadows) {
                    if (shadow.depthZone != zone) continue
                    val sx = w * shadow.xNorm
                    val sy = waterTopY + waterSpanY * shadow.yNorm
                    drawAnatomicalShadow(
                        reusablePath = reusableShadowPath,
                        center = Offset(sx, sy),
                        bodyShape = shadow.hookedFish.species.bodyShape,
                        sizeScale = shadow.sizeScale * dpScale,
                        facingRight = shadow.facingRight,
                        alpha = shadow.depthZone.shadowAlpha,
                        wagPhase = shadow.wagPhase
                    )
                    if (shadow.showQuestionMark) {
                        drawQuestionIndicator(
                            position = Offset(sx, sy - 12.dp.toPx() * shadow.sizeScale),
                            radius = 9.dp.toPx(),
                            textPaint = questionPaint
                        )
                    }
                }
            }
        }

        // --- LAYER 3.5: 2.5D Water Depth Overlay (Biome-specific Submerged Sunbeams & Depth Glaze) ---
        loadedBitmaps.depthOverlay?.let { overlay ->
            drawImage(
                image = overlay,
                dstOffset = IntOffset.Zero,
                dstSize = dstFullSize
            )
        }

        // --- LAYER 3.8: Foreground Parallax Props (overscanned horizontally so sway never exposes edge gaps) ---
        loadedBitmaps.foreProps?.let { props ->
            val maxParallaxPx = 4.dp.toPx()
            val overscanPx = (maxParallaxPx * 2f).roundToInt().coerceAtLeast(12)
            val parallaxX = (sin(wavePhase * 0.5f) * maxParallaxPx).roundToInt()
            drawImage(
                image = props,
                dstOffset = IntOffset(parallaxX - overscanPx / 2, 0),
                dstSize = IntSize(dstFullSize.width + overscanPx, dstFullSize.height)
            )
        }

        // --- LAYER 4: Gameplay 2D Sprites (Centered Symmetrical Rod, Aim Arc, Bobber, Fighting Shadow) ---
        val centerX = w * 0.50f
        val rodBase = Offset(centerX, h * 0.94f)
        val landedX = w * bobberXNorm
        val landedY = waterTopY + waterSpanY * bobberYNorm

        val bendX = when (phase) {
            FishingPhase.REELING -> sin(fightPhase * 2f) * (4.dp.toPx() + lineTension * 7.dp.toPx())
            FishingPhase.BITING -> sin(fightPhase * 3f) * 4.5.dp.toPx()
            else -> 0f
        }
        val bendY = when {
            phase == FishingPhase.CASTING -> castPower * 12.dp.toPx()
            phase == FishingPhase.IDLE && isDraggingBobber -> castPower * 10.dp.toPx()
            phase == FishingPhase.REELING -> lineTension * 19.dp.toPx()
            else -> 0f
        }

        val bobberPos = when (phase) {
            FishingPhase.REELING -> {
                val p = catchProgress.coerceIn(0f, 1f)
                val progressY = landedY + (h * 0.76f - 16.dp.toPx() - landedY) * p
                val baseReelX = landedX + (centerX - landedX) * p
                val swimAmp = if (isFishSurging) w * 0.14f else w * 0.07f
                val swimX = (baseReelX + sin(fightPhase) * swimAmp).coerceIn(w * 0.10f, w * 0.90f)
                Offset(swimX, progressY + sin(fightPhase * 2f) * 2.5.dp.toPx())
            }

            FishingPhase.BITING -> {
                Offset(
                    landedX + sin(fightPhase * 3f) * 3.dp.toPx(),
                    landedY + 4.dp.toPx() + sin(fightPhase * 4f) * 3.dp.toPx()
                )
            }

            else -> {
                val dipY = nibbleDipIntensity * 6.dp.toPx()
                Offset(
                    landedX + sin(wavePhase) * 1.5.dp.toPx(),
                    landedY + sin(wavePhase * 1.5f) * 1.5.dp.toPx() + dipY
                )
            }
        }

        val rodAimOffsetX = when (phase) {
            FishingPhase.IDLE, FishingPhase.CASTING -> castAngle.coerceIn(-1f, 1f) * w * 0.11f
            FishingPhase.WAITING_FOR_BITE, FishingPhase.BITING, FishingPhase.REELING ->
                ((bobberPos.x - centerX) * 0.18f).coerceIn(-w * 0.10f, w * 0.10f)
            FishingPhase.CAUGHT_MODAL -> 0f
        }
        val rodAimLiftY = when (phase) {
            FishingPhase.IDLE, FishingPhase.CASTING -> abs(castAngle.coerceIn(-1f, 1f)) * 5.dp.toPx()
            else -> 0f
        }
        val rodTip = Offset(centerX + rodAimOffsetX + bendX, h * 0.76f + rodAimLiftY + bendY)

        // Subtle symmetrical aim fan & sightline while IDLE (when not actively dragging bobber)
        if (phase == FishingPhase.IDLE && !isDraggingBobber) {
            val aimLanding = FishingEngine.computeCastLanding(
                depthZone = targetDepthZone,
                castPower = 0.72f,
                castAngle = castAngle
            )
            val aimTarget = Offset(w * aimLanding.xNorm, waterTopY + waterSpanY * aimLanding.yNorm)
            drawAimFanGuide(
                rodBase = rodBase,
                rodTip = rodTip,
                aimTarget = aimTarget,
                fanDashEffect = fanDashEffect,
                sightDashEffect = sightDashEffect
            )
        }

        // Direct Drag-and-Drop Bobber Placement Preview with depth-mismatch cue & auto-sized DPI pill
        if (phase == FishingPhase.IDLE && isDraggingBobber) {
            val targetPos = Offset(w * dragTargetXNorm, waterTopY + waterSpanY * dragTargetYNorm)
            val distFt = FishingEngine.computeCastDistanceFeet(dragTargetYNorm)
            val zoneAtDrop = FishingEngine.depthZoneForYNorm(dragTargetYNorm)
            val isDepthMismatch = zoneAtDrop != targetDepthZone

            val haloColor = if (isDepthMismatch) Color(0xEEFF8E6E) else Color(0xEEFFE28A)
            val arcColor = if (isDepthMismatch) Color(0xE6FFC5B3) else Color(0xE6FFF4D2)
            val pulseR = 16.dp.toPx() + ripplePhase * 9.dp.toPx()
            val innerR = 15.dp.toPx()

            reusableArcPath.reset()
            reusableArcPath.moveTo(rodTip.x, rodTip.y)
            reusableArcPath.quadraticTo(
                (rodTip.x + targetPos.x) * 0.5f,
                (rodTip.y + targetPos.y) * 0.5f - (38.dp.toPx() + castPower * 58.dp.toPx()),
                targetPos.x,
                targetPos.y
            )
            drawPath(
                path = reusableArcPath,
                color = arcColor,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = arcDashEffect
                )
            )

            // Pulsing drop halo
            drawOval(
                color = haloColor.copy(alpha = (1f - ripplePhase) * 0.85f),
                topLeft = Offset(targetPos.x - pulseR, targetPos.y - pulseR * 0.44f),
                size = Size(pulseR * 2f, pulseR * 0.88f),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawOval(
                color = haloColor,
                topLeft = Offset(targetPos.x - innerR, targetPos.y - innerR * 0.44f),
                size = Size(innerR * 2f, innerR * 0.88f),
                style = Stroke(width = 1.6.dp.toPx())
            )

            drawBobberSprite(
                center = Offset(targetPos.x, targetPos.y - 8.dp.toPx()),
                scale = 0.92f * dpScale
            )

            // Auto-measured floating distance & depth pill (highlights lure depth mismatch)
            val pillText = if (isDepthMismatch) {
                "$distFt ft • ${zoneAtDrop.shortLabel.uppercase()} (Lure: ${targetDepthZone.shortLabel})"
            } else {
                "$distFt ft • ${zoneAtDrop.shortLabel.uppercase()}"
            }
            val badgePaint = if (isDepthMismatch) mismatchBadgePaint else distanceBadgePaint
            val pillW = (badgePaint.measureText(pillText) + 22.dp.toPx()).coerceAtLeast(88.dp.toPx())
            val pillH = 24.dp.toPx()
            val sideMargin = 8.dp.toPx()
            val pillX = targetPos.x.coerceIn(pillW * 0.5f + sideMargin, (w - pillW * 0.5f - sideMargin).coerceAtLeast(pillW * 0.5f))
            val pillY = (targetPos.y - 38.dp.toPx()).coerceAtLeast(horizonY - 12.dp.toPx())
            val pillRadius = pillH * 0.5f
            drawRoundRect(
                color = if (isDepthMismatch) Color(0xEB3B1816) else Color(0xD90E2A36),
                topLeft = Offset(pillX - pillW * 0.5f, pillY - pillH * 0.5f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillRadius, pillRadius)
            )
            drawRoundRect(
                color = if (isDepthMismatch) Color(0xDDFF8E6E) else Color(0xCCFFE28A),
                topLeft = Offset(pillX - pillW * 0.5f, pillY - pillH * 0.5f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillRadius, pillRadius),
                style = Stroke(width = 1.2.dp.toPx())
            )
            val fm = badgePaint.fontMetrics
            val textBaselineY = pillY - (fm.ascent + fm.descent) * 0.5f
            drawContext.canvas.nativeCanvas.drawText(
                pillText,
                pillX,
                textBaselineY,
                badgePaint
            )
        }

        // Live parabolic cast arc preview while charging cast (angle + power)
        if (phase == FishingPhase.CASTING) {
            val landing = FishingEngine.computeCastLanding(
                depthZone = targetDepthZone,
                castPower = castPower,
                castAngle = castAngle
            )
            val targetPos = Offset(w * landing.xNorm, waterTopY + waterSpanY * landing.yNorm)
            val inSweetSpot = castPower in 0.65f..0.95f
            val ringColor = if (inSweetSpot) Color(0xDDFFE28A) else Color(0xBB9DF0E4)

            reusableArcPath.reset()
            reusableArcPath.moveTo(rodTip.x, rodTip.y)
            reusableArcPath.quadraticTo(
                (rodTip.x + targetPos.x) * 0.5f,
                (rodTip.y + targetPos.y) * 0.5f - (44.dp.toPx() + castPower * 60.dp.toPx()),
                targetPos.x,
                targetPos.y
            )
            drawPath(
                path = reusableArcPath,
                color = if (inSweetSpot) Color(0xDDFFF3C4) else Color(0xCCDAF8F5),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = arcDashEffect
                )
            )
            val outerRx = 13.dp.toPx()
            val outerRy = 5.5.dp.toPx()
            drawOval(
                color = ringColor,
                topLeft = Offset(targetPos.x - outerRx, targetPos.y - outerRy),
                size = Size(outerRx * 2f, outerRy * 2f),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawOval(
                color = ringColor.copy(alpha = 0.45f),
                topLeft = Offset(targetPos.x - outerRx * 0.46f, targetPos.y - outerRy * 0.46f),
                size = Size(outerRx * 0.92f, outerRy * 0.92f),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = ringColor,
                radius = 1.8.dp.toPx(),
                center = targetPos
            )
        }

        if (phase == FishingPhase.WAITING_FOR_BITE ||
            phase == FishingPhase.BITING ||
            phase == FishingPhase.REELING
        ) {
            // Fighting dark silhouette under bobber during REELING (uses engagedShadowId, fallback to enum check)
            if (phase == FishingPhase.REELING) {
                val activeShadow = engagedShadowId?.let { id ->
                    activeShadows.firstOrNull { it.id == id }
                } ?: activeShadows.firstOrNull { it.behavior == ShadowBehavior.BITING }
                val shape = activeShadow?.hookedFish?.species?.bodyShape ?: FishBodyShape.BASS
                val scale = (activeShadow?.sizeScale ?: 1.0f) * dpScale
                drawAnatomicalShadow(
                    reusablePath = reusableShadowPath,
                    center = Offset(bobberPos.x, bobberPos.y + 9.dp.toPx()),
                    bodyShape = shape,
                    sizeScale = scale,
                    facingRight = cos(fightPhase) >= 0f,
                    alpha = if (isFishSurging) 0.84f else 0.70f,
                    wagPhase = fightPhase * 2f
                )
            }

            // Concentric water ripples around bobber (amplified on nibbles & bites)
            val rippleCount = if (phase == FishingPhase.BITING || nibbleDipIntensity > 0.2f || isFishSurging) 3 else 2
            val maxRippleRadius = when {
                phase == FishingPhase.BITING -> 30.dp.toPx()
                nibbleDipIntensity > 0.2f -> 25.dp.toPx()
                else -> 19.dp.toPx()
            }
            val minRippleRadius = 6.dp.toPx()
            for (rIdx in 0 until rippleCount) {
                val p = (ripplePhase + rIdx / rippleCount.toFloat()) % 1f
                val rx = minRippleRadius + p * maxRippleRadius
                val ry = rx * 0.42f
                drawOval(
                    color = Color.White.copy(alpha = (1f - p) * (0.58f + nibbleDipIntensity * 0.30f)),
                    topLeft = Offset(bobberPos.x - rx, bobberPos.y - ry + 3.dp.toPx()),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(
                        width = if (phase == FishingPhase.BITING || nibbleDipIntensity > 0.2f) 1.7.dp.toPx() else 1.dp.toPx()
                    )
                )
            }

            // Splash droplets on bite, nibble dip, or surge
            if (phase == FishingPhase.BITING || nibbleDipIntensity > 0.45f || (phase == FishingPhase.REELING && isFishSurging)) {
                val splashBase = 7.dp.toPx()
                val splashSpan = 12.dp.toPx()
                val dropR = 1.6.dp.toPx()
                for (drop in 0 until 6) {
                    val angle = -PI * (0.15 + drop * 0.14)
                    val radius = splashBase + ((ripplePhase * 2f + drop * 0.2f) % 1f) * splashSpan
                    val dx = cos(angle).toFloat() * radius
                    val dy = sin(angle).toFloat() * radius
                    drawCircle(
                        color = Color(0xDDFFFFFF),
                        radius = dropR,
                        center = Offset(bobberPos.x + dx, bobberPos.y + dy)
                    )
                }
            }

            // Fishing line from rod tip to bobber
            val lineColor = when {
                phase == FishingPhase.REELING && lineTension > 0.78f -> Color(0xFFFF6B57)
                phase == FishingPhase.REELING && lineTension > 0.55f -> Color(0xFFFFD166)
                else -> Color(0xDCEEF8FF)
            }
            reusableLinePath.reset()
            reusableLinePath.moveTo(rodTip.x, rodTip.y)
            val slack = if (phase == FishingPhase.WAITING_FOR_BITE) 11.dp.toPx() else (1f - lineTension) * 6.5.dp.toPx()
            reusableLinePath.quadraticTo(
                (rodTip.x + bobberPos.x) * 0.5f,
                (rodTip.y + bobberPos.y) * 0.5f + slack,
                bobberPos.x,
                bobberPos.y - 3.dp.toPx()
            )
            drawPath(
                path = reusableLinePath,
                color = lineColor,
                style = Stroke(width = if (phase == FishingPhase.REELING) 1.5.dp.toPx() else 1.dp.toPx())
            )

            drawBobberSprite(bobberPos, scale = 0.85f * dpScale)
        }

        drawDockAndRod(reusableRodPath, rodBase, rodTip)
    }
}

private fun DrawScope.drawAnatomicalShadow(
    reusablePath: Path,
    center: Offset,
    bodyShape: FishBodyShape,
    sizeScale: Float,
    facingRight: Boolean,
    alpha: Float,
    wagPhase: Float
) {
    val color = ShadowSilhouetteColor.copy(alpha = alpha)
    val scaleX = (if (facingRight) 1f else -1f) * sizeScale
    val scaleY = sizeScale
    val wag = sin(wagPhase) * 4.5f

    withTransform({
        translate(center.x, center.y)
        scale(scaleX, scaleY, pivot = Offset.Zero)
    }) {
        reusablePath.reset()
        when (bodyShape) {
            FishBodyShape.SUNFISH -> {
                reusablePath.moveTo(-30f, wag)
                reusablePath.lineTo(-18f, -12f)
                reusablePath.cubicTo(-6f, -20f, 16f, -16f, 24f, 0f)
                reusablePath.cubicTo(16f, 16f, -6f, 20f, -18f, 12f)
                reusablePath.close()
            }

            FishBodyShape.PIKE_GAR, FishBodyShape.BILLFISH -> {
                reusablePath.moveTo(-36f, wag)
                reusablePath.lineTo(-24f, -6f)
                reusablePath.cubicTo(-4f, -9f, 16f, -7f, 38f, 0f)
                reusablePath.cubicTo(16f, 7f, -4f, 9f, -24f, 6f)
                reusablePath.close()
            }

            FishBodyShape.EEL -> {
                reusablePath.moveTo(-34f, wag)
                reusablePath.quadraticTo(-16f, -8f - wag * 0.5f, 0f, wag * 0.4f)
                reusablePath.quadraticTo(16f, 8f - wag * 0.4f, 30f, 0f)
                reusablePath.quadraticTo(16f, 12f - wag * 0.4f, 0f, 6f + wag * 0.4f)
                reusablePath.quadraticTo(-16f, -2f - wag * 0.5f, -34f, wag)
                reusablePath.close()
            }

            FishBodyShape.SHARK_RAY -> {
                reusablePath.moveTo(-36f, wag)
                reusablePath.lineTo(-22f, -8f)
                reusablePath.lineTo(-2f, -18f)
                reusablePath.lineTo(10f, -8f)
                reusablePath.quadraticTo(26f, -6f, 36f, 0f)
                reusablePath.quadraticTo(24f, 8f, 12f, 9f)
                reusablePath.lineTo(-2f, 20f)
                reusablePath.lineTo(-10f, 8f)
                reusablePath.lineTo(-22f, 8f)
                reusablePath.close()
            }

            FishBodyShape.FLATFISH -> {
                reusablePath.moveTo(-28f, wag)
                reusablePath.lineTo(-16f, -12f)
                reusablePath.cubicTo(0f, -22f, 18f, -14f, 26f, 0f)
                reusablePath.cubicTo(18f, 14f, 0f, 22f, -16f, 12f)
                reusablePath.close()
            }

            FishBodyShape.CATFISH -> {
                reusablePath.moveTo(-34f, wag - 8f)
                reusablePath.lineTo(-22f, wag)
                reusablePath.lineTo(-34f, wag + 8f)
                reusablePath.lineTo(-18f, 7f)
                reusablePath.cubicTo(0f, 12f, 18f, 11f, 28f, 0f)
                reusablePath.cubicTo(18f, -11f, 0f, -12f, -18f, -7f)
                reusablePath.close()
            }

            FishBodyShape.GROUPER_HOGFISH, FishBodyShape.BOWFIN -> {
                reusablePath.moveTo(-32f, wag - 9f)
                reusablePath.quadraticTo(-26f, wag, -32f, wag + 9f)
                reusablePath.lineTo(-18f, 11f)
                reusablePath.cubicTo(0f, 17f, 20f, 14f, 30f, 0f)
                reusablePath.cubicTo(20f, -14f, 0f, -17f, -18f, -11f)
                reusablePath.close()
            }

            else -> {
                reusablePath.moveTo(-32f, wag - 9f)
                reusablePath.lineTo(-22f, wag)
                reusablePath.lineTo(-32f, wag + 9f)
                reusablePath.lineTo(-16f, 9f)
                reusablePath.cubicTo(2f, 14f, 20f, 10f, 30f, 0f)
                reusablePath.cubicTo(20f, -10f, 2f, -14f, -16f, -9f)
                reusablePath.close()
            }
        }
        drawPath(reusablePath, color = color)
    }
}

private fun DrawScope.drawQuestionIndicator(
    position: Offset,
    radius: Float,
    textPaint: Paint
) {
    drawCircle(
        color = Color(0xCC112A36),
        radius = radius,
        center = position
    )
    drawCircle(
        color = Color(0xBBF4B860),
        radius = radius,
        center = position,
        style = Stroke(width = 1.2.dp.toPx())
    )
    val fm = textPaint.fontMetrics
    drawContext.canvas.nativeCanvas.drawText(
        "?",
        position.x,
        position.y - (fm.ascent + fm.descent) * 0.5f,
        textPaint
    )
}

private fun DrawScope.drawBobberSprite(center: Offset, scale: Float) {
    val r = 13f * scale
    drawArc(
        color = Color(0xFFE65336),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f)
    )
    drawArc(
        color = Color(0xFFFFF8EE),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f)
    )
    drawLine(
        color = Color(0xFFFFF8EE),
        start = Offset(center.x, center.y - r),
        end = Offset(center.x, center.y - r - 9f * scale),
        strokeWidth = 3f * scale,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = Color(0x88FFFFFF),
        radius = 3.2f * scale,
        center = Offset(center.x - r * 0.35f, center.y - r * 0.35f)
    )
}

private fun DrawScope.drawAimFanGuide(
    rodBase: Offset,
    rodTip: Offset,
    aimTarget: Offset,
    fanDashEffect: PathEffect,
    sightDashEffect: PathEffect
) {
    val arcRadius = (rodBase.y - rodTip.y).coerceAtLeast(36.dp.toPx()) * 1.15f
    drawArc(
        color = Color(0x40E4FAFF),
        startAngle = 225f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(rodBase.x - arcRadius, rodBase.y - arcRadius),
        size = Size(arcRadius * 2f, arcRadius * 2f),
        style = Stroke(
            width = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = fanDashEffect
        )
    )

    val tickInner = 3.dp.toPx()
    val tickOuterCenter = 4.dp.toPx()
    val tickOuterSide = 2.5.dp.toPx()
    for (deg in AIM_TICK_ANGLES_DEG) {
        val rad = Math.toRadians(deg - 90.0)
        val innerR = arcRadius - tickInner
        val outerR = arcRadius + if (deg == 0.0) tickOuterCenter else tickOuterSide
        drawLine(
            color = if (deg == 0.0) Color(0x99FFE28A) else Color(0x66DAF5FA),
            start = Offset(
                rodBase.x + cos(rad).toFloat() * innerR,
                rodBase.y + sin(rad).toFloat() * innerR
            ),
            end = Offset(
                rodBase.x + cos(rad).toFloat() * outerR,
                rodBase.y + sin(rad).toFloat() * outerR
            ),
            strokeWidth = if (deg == 0.0) 1.4.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    drawLine(
        color = Color(0x66FFF4D2),
        start = rodTip,
        end = aimTarget,
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = sightDashEffect
    )
    val ovalRx = 8.dp.toPx()
    val ovalRy = 3.5.dp.toPx()
    drawOval(
        color = Color(0x66FFF4D2),
        topLeft = Offset(aimTarget.x - ovalRx, aimTarget.y - ovalRy),
        size = Size(ovalRx * 2f, ovalRy * 2f),
        style = Stroke(width = 1.dp.toPx())
    )
    drawCircle(
        color = Color(0x99FFF4D2),
        radius = 1.4.dp.toPx(),
        center = aimTarget
    )
}

private fun DrawScope.drawDockAndRod(reusableRodPath: Path, rodBase: Offset, rodTip: Offset) {
    val deckHalfW = size.width * 0.24f
    val deckTopY = size.height * 0.895f
    drawRoundRect(
        color = Color(0x66342216),
        topLeft = Offset(rodBase.x - deckHalfW, deckTopY),
        size = Size(deckHalfW * 2f, size.height - deckTopY + 6.dp.toPx()),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
    )
    drawLine(
        color = Color(0x886E4B32),
        start = Offset(rodBase.x - deckHalfW + 5.dp.toPx(), deckTopY + 1.dp.toPx()),
        end = Offset(rodBase.x + deckHalfW - 5.dp.toPx(), deckTopY + 1.dp.toPx()),
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round
    )

    reusableRodPath.reset()
    reusableRodPath.moveTo(rodBase.x, rodBase.y)
    reusableRodPath.quadraticTo(
        rodBase.x + (rodTip.x - rodBase.x) * 0.42f,
        rodBase.y - (rodBase.y - rodTip.y) * 0.58f,
        rodTip.x,
        rodTip.y
    )
    drawPath(
        path = reusableRodPath,
        color = Color(0xFF2B1B12),
        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = reusableRodPath,
        color = Color(0xFFC48B52),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )
    drawCircle(
        color = Color(0xFFF6D48A),
        radius = 2.2.dp.toPx(),
        center = rodTip
    )
}
