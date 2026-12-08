package com.dreamscoping.pocketlagoon.ui.fishing

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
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
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.dreamscoping.pocketlagoon.data.Cosmetic
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.ActiveShadow
import com.dreamscoping.pocketlagoon.game.FishAnatomy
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
private val DEPTH_DRAW_ORDER = listOf(DepthZone.BOTTOM, DepthZone.MID_COLUMN, DepthZone.SURFACE)
private val AIM_TICK_ANGLES_DEG = doubleArrayOf(-45.0, 0.0, 45.0)

private data class LoadedBiomeBitmaps(
    val bg: ImageBitmap? = null,
    val depthOverlay: ImageBitmap? = null,
    val foreProps: ImageBitmap? = null
)

private data class SpotPalette(
    val skyTop: Color,
    val skyMid: Color,
    val skyHorizon: Color,
    val sunColor: Color,
    val farTrees: Color,
    val midBank: Color,
    val waterFar: Color,
    val waterMid: Color,
    val waterNear: Color,
    val shimmerColor: Color
)

private fun paletteFor(spot: WaterBody): SpotPalette = when (spot) {
    WaterBody.FRESHWATER_CANAL -> SpotPalette(
        skyTop = Color(0xFF284360),
        skyMid = Color(0xFF7D7E96),
        skyHorizon = Color(0xFFF4C593),
        sunColor = Color(0xFFFFE5A8),
        farTrees = Color(0xFF243D3E),
        midBank = Color(0xFF1D332B),
        waterFar = Color(0xFF2E5C6B),
        waterMid = Color(0xFF1D4858),
        waterNear = Color(0xFF123240),
        shimmerColor = Color(0x45FFE3B3)
    )

    WaterBody.LILY_PADS_SWAMP -> SpotPalette(
        skyTop = Color(0xFF2C5B63),
        skyMid = Color(0xFF6A9E92),
        skyHorizon = Color(0xFFD5EAD0),
        sunColor = Color(0xFFFFF5CC),
        farTrees = Color(0xFF20483A),
        midBank = Color(0xFF173628),
        waterFar = Color(0xFF215E51),
        waterMid = Color(0xFF15473E),
        waterNear = Color(0xFF0C2F2A),
        shimmerColor = Color(0x36D5F8E8)
    )

    WaterBody.DEEP_RIVER_SPRINGS -> SpotPalette(
        skyTop = Color(0xFF1D5E82),
        skyMid = Color(0xFF5CA6C2),
        skyHorizon = Color(0xFFCDEEF5),
        sunColor = Color(0xFFFFFBE0),
        farTrees = Color(0xFF1D4E4A),
        midBank = Color(0xFF3E4B45),
        waterFar = Color(0xFF258E9C),
        waterMid = Color(0xFF146B7D),
        waterNear = Color(0xFF0B4154),
        shimmerColor = Color(0x4CB3FAFF)
    )

    WaterBody.BRACKISH_ESTUARY -> SpotPalette(
        skyTop = Color(0xFF3D3461),
        skyMid = Color(0xFFC26D54),
        skyHorizon = Color(0xFFF8BE6A),
        sunColor = Color(0xFFFFE082),
        farTrees = Color(0xFF3B3F33),
        midBank = Color(0xFF2B3828),
        waterFar = Color(0xFF3B787B),
        waterMid = Color(0xFF255F64),
        waterNear = Color(0xFF163F46),
        shimmerColor = Color(0x52FFD27D)
    )

    WaterBody.GRASS_FLATS -> SpotPalette(
        skyTop = Color(0xFF217BB5),
        skyMid = Color(0xFF68BBE3),
        skyHorizon = Color(0xFFDDF5FA),
        sunColor = Color(0xFFFFF5B8),
        farTrees = Color(0xFF356B58),
        midBank = Color(0xFFD9C598),
        waterFar = Color(0xFF2EA8A8),
        waterMid = Color(0xFF1E878C),
        waterNear = Color(0xFF145E69),
        shimmerColor = Color(0x52E6FFFF)
    )

    WaterBody.OFFSHORE_REEF_PIER -> SpotPalette(
        skyTop = Color(0xFF132D5E),
        skyMid = Color(0xFF2E63A1),
        skyHorizon = Color(0xFFA7D3F2),
        sunColor = Color(0xFFFFECAD),
        farTrees = Color(0xFF1A3A63),
        midBank = Color(0xFF143157),
        waterFar = Color(0xFF1B5294),
        waterMid = Color(0xFF103B75),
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
    bobberStyle: Cosmetic = Cosmetic.BOBBER_CLASSIC,
    rodSkin: Cosmetic = Cosmetic.ROD_CEDAR,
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

    val questionPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFF0B8.toInt()
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val distanceBadgePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFF6D6.toInt()
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val mismatchBadgePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFD0BD.toInt()
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    // Created once rather than every frame (this canvas redraws at animation rate)
    val zoneDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 14f)) }
    val dropArcDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 11f)) }
    val castArcDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 12f)) }
    val fanDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 10f)) }
    val sightDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 12f)) }
    val arcPath = remember { Path() }
    val linePath = remember { Path() }
    val rodPath = remember { Path() }

    // The drag gesture below is only restarted on phase changes, so read the latest callbacks
    val currentOnDragStart by rememberUpdatedState(onWaterDragStart)
    val currentOnDragMove by rememberUpdatedState(onWaterDragMove)
    val currentOnDragDrop by rememberUpdatedState(onWaterDragDrop)
    val currentOnDragCancel by rememberUpdatedState(onWaterDragCancel)

    val context = LocalContext.current.applicationContext
    // Decode the biome art off the main thread; the palette gradient stands in meanwhile
    val loadedBitmaps by produceState(initialValue = LoadedBiomeBitmaps(), key1 = waterBody) {
        value = LoadedBiomeBitmaps()
        value = withContext(Dispatchers.IO) {
            val res = context.resources
            val assets = VisualAssetRegistry.biomeLayers(waterBody)
            LoadedBiomeBitmaps(
                bg = FishSpriteRenderer.decodeSampledBitmap(
                    res, assets.backgroundRes, 540, 960, Bitmap.Config.RGB_565
                )?.asImageBitmap(),
                depthOverlay = FishSpriteRenderer.decodeSampledBitmap(
                    res, assets.waterDepthOverlayRes, 540, 960, Bitmap.Config.ARGB_8888
                )?.asImageBitmap(),
                foreProps = FishSpriteRenderer.decodeSampledBitmap(
                    res, assets.forePropsRes, 540, 960, Bitmap.Config.ARGB_8888
                )?.asImageBitmap()
            )
        }
    }

    val palette = remember(waterBody) { paletteFor(waterBody) }
    val bobberCap = remember(bobberStyle) { Color(bobberStyle.primary) }
    val bobberBase = remember(bobberStyle) { Color(bobberStyle.secondary) }
    val rodBody = remember(rodSkin) { Color(rodSkin.primary) }
    val rodWrap = remember(rodSkin) { Color(rodSkin.secondary) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(phase) {
                if (phase != FishingPhase.IDLE) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    // Interactive water/horizon drag zone (between top HUD and bottom cast controls)
                    if (down.position.y < h * 0.21f || down.position.y > h * 0.80f) {
                        return@awaitEachGesture
                    }
                    val waterTopY = h * 0.30f + 12f
                    val waterSpanY = (h * 0.78f - waterTopY).coerceAtLeast(100f)

                    fun toWaterX(px: Float): Float = (px / w).coerceIn(0.08f, 0.92f)
                    fun toWaterY(py: Float): Float = ((py - waterTopY) / waterSpanY)
                        .coerceIn(FishingEngine.WATER_MIN_Y_NORM, FishingEngine.WATER_MAX_Y_NORM)

                    currentOnDragStart(toWaterX(down.position.x), toWaterY(down.position.y))
                    down.consume()

                    var dropped = false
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
                        if (dropped) currentOnDragDrop()
                    } finally {
                        // Also runs if the gesture is cancelled, so a drag can never stay armed
                        if (!dropped) currentOnDragCancel()
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val dstFullSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
        val horizonY = h * 0.30f
        val waterTopY = horizonY + 12f
        val waterBottomY = h * 0.78f
        val waterSpanY = (waterBottomY - waterTopY).coerceAtLeast(100f)

        // --- LAYER 1 & 2: 2.5D Biome Background Art (Sky, Sun, Treeline, Water Depth Base) ---
        val bgBitmap = loadedBitmaps.bg
        if (bgBitmap != null) {
            drawImage(
                image = bgBitmap,
                dstOffset = IntOffset.Zero,
                dstSize = dstFullSize
            )
        } else {
            // Sky and water gradients while the biome art decodes
            drawRect(
                brush = Brush.verticalGradient(listOf(palette.skyTop, palette.skyHorizon), endY = horizonY),
                size = Size(w, horizonY)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(palette.waterFar, palette.waterMid, palette.waterNear),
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
            strokeWidth = 1.5f,
            pathEffect = zoneDashEffect
        )
        drawLine(
            color = Color(0x28FFFFFF),
            start = Offset(0f, zoneTopY + zoneHeight),
            end = Offset(w, zoneTopY + zoneHeight),
            strokeWidth = 1.5f,
            pathEffect = zoneDashEffect
        )

        // Symmetrically centered perspective water shimmer lines
        val shimmerCenterX = w * 0.50f
        for (i in 0 until 8) {
            val depth = i / 7f
            val y = horizonY + (h - horizonY) * (0.06f + depth * depth * 0.84f)
            val drift = sin(wavePhase + i * 0.8f) * (8f + depth * 12f)
            val halfSpan = w * (0.12f + depth * 0.24f)
            val cx = shimmerCenterX + drift
            drawLine(
                color = palette.shimmerColor.copy(alpha = (0.38f - depth * 0.20f).coerceAtLeast(0.08f)),
                start = Offset(cx - halfSpan, y),
                end = Offset(cx + halfSpan, y),
                strokeWidth = 2f + depth * 3f,
                cap = StrokeCap.Round
            )
        }

        // --- LAYER 3: Active Underwater Dark Fish Silhouettes (4–6 Entities Across 3 Depth Bands) ---
        if (phase != FishingPhase.REELING) {
            // Deepest first so shallower fish draw on top, without sorting a new list every frame
            for (zone in DEPTH_DRAW_ORDER) {
                for (shadow in activeShadows) {
                    if (shadow.depthZone != zone) continue
                    val sx = w * shadow.xNorm
                    val sy = waterTopY + waterSpanY * shadow.yNorm
                    drawAnatomicalShadow(
                        center = Offset(sx, sy),
                        bodyShape = shadow.hookedFish.species.bodyShape,
                        sizeScale = shadow.sizeScale,
                        facingRight = shadow.facingRight,
                        alpha = shadow.depthZone.shadowAlpha,
                        wagPhase = shadow.wagPhase
                    )
                    if (shadow.showQuestionMark) {
                        drawQuestionIndicator(
                            position = Offset(sx, sy - 26f * shadow.sizeScale),
                            textPaint = questionPaint
                        )
                    }
                }
            }
        }

        // --- LAYER 3.5: 2.5D Water Depth Overlay (Submerged Sunbeams & Depth Glaze) ---
        loadedBitmaps.depthOverlay?.let { overlay ->
            drawImage(
                image = overlay,
                dstOffset = IntOffset.Zero,
                dstSize = dstFullSize
            )
        }

        // --- LAYER 3.8: Foreground Parallax Props (Reeds, Cypress/Lily Pads, Mangroves, Pier Pilings) ---
        loadedBitmaps.foreProps?.let { props ->
            // Drawn wider than the screen so the sway never uncovers a bare edge
            val maxParallaxPx = 6f
            val overscanPx = (maxParallaxPx * 2f).roundToInt()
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
            FishingPhase.REELING -> sin(fightPhase * 2f) * (8f + lineTension * 16f)
            FishingPhase.BITING -> sin(fightPhase * 3f) * 10f
            else -> 0f
        }
        val bendY = when {
            phase == FishingPhase.CASTING -> castPower * 26f
            phase == FishingPhase.IDLE && isDraggingBobber -> castPower * 22f
            phase == FishingPhase.REELING -> lineTension * 42f
            else -> 0f
        }

        // Compute bobber position inside the target depth zone (or smoothly reeling toward center rod)
        val bobberPos = when (phase) {
            FishingPhase.REELING -> {
                val p = catchProgress.coerceIn(0f, 1f)
                val progressY = landedY + (h * 0.76f - 36f - landedY) * p
                val baseReelX = landedX + (centerX - landedX) * p
                val swimAmp = if (isFishSurging) w * 0.14f else w * 0.07f
                val swimX = (baseReelX + sin(fightPhase) * swimAmp).coerceIn(w * 0.10f, w * 0.90f)
                Offset(swimX, progressY + sin(fightPhase * 2f) * 5f)
            }

            FishingPhase.BITING -> {
                Offset(landedX + sin(fightPhase * 3f) * 7f, landedY + 10f + sin(fightPhase * 4f) * 7f)
            }

            else -> {
                val dipY = nibbleDipIntensity * 12f
                Offset(landedX + sin(wavePhase) * 3f, landedY + sin(wavePhase * 1.5f) * 3f + dipY)
            }
        }

        val rodAimOffsetX = when (phase) {
            FishingPhase.IDLE, FishingPhase.CASTING -> castAngle.coerceIn(-1f, 1f) * w * 0.11f
            FishingPhase.WAITING_FOR_BITE, FishingPhase.BITING, FishingPhase.REELING ->
                ((bobberPos.x - centerX) * 0.18f).coerceIn(-w * 0.10f, w * 0.10f)
            FishingPhase.CAUGHT_MODAL -> 0f
        }
        val rodAimLiftY = when (phase) {
            FishingPhase.IDLE, FishingPhase.CASTING -> abs(castAngle.coerceIn(-1f, 1f)) * 11f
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

        // Direct Drag-and-Drop Bobber Placement Preview (reaches anywhere on water, near to far horizon!)
        if (phase == FishingPhase.IDLE && isDraggingBobber) {
            val targetPos = Offset(w * dragTargetXNorm, waterTopY + waterSpanY * dragTargetYNorm)
            val distFt = FishingEngine.computeCastDistanceFeet(dragTargetYNorm)
            val zoneAtDrop = FishingEngine.depthZoneForYNorm(dragTargetYNorm)
            // Coral instead of gold when the drop depth doesn't suit the bait on the line
            val isDepthMismatch = zoneAtDrop != targetDepthZone
            val haloColor = if (isDepthMismatch) Color(0xEEFF8E6E) else Color(0xEEFFE28A)
            val pulseR = 32f + ripplePhase * 18f

            arcPath.reset()
            arcPath.moveTo(rodTip.x, rodTip.y)
            arcPath.quadraticTo(
                (rodTip.x + targetPos.x) * 0.5f,
                (rodTip.y + targetPos.y) * 0.5f - (85f + castPower * 135f),
                targetPos.x,
                targetPos.y
            )
            drawPath(
                path = arcPath,
                color = if (isDepthMismatch) Color(0xE6FFC5B3) else Color(0xE6FFF4D2),
                style = Stroke(
                    width = 4.2f,
                    cap = StrokeCap.Round,
                    pathEffect = dropArcDashEffect
                )
            )

            // Wide pulsing drop halo (stays clearly visible around the player's fingertip)
            drawOval(
                color = haloColor.copy(alpha = (1f - ripplePhase) * 0.85f),
                topLeft = Offset(targetPos.x - pulseR, targetPos.y - pulseR * 0.44f),
                size = Size(pulseR * 2f, pulseR * 0.88f),
                style = Stroke(width = 3.2f)
            )
            drawOval(
                color = haloColor,
                topLeft = Offset(targetPos.x - 32f, targetPos.y - 14f),
                size = Size(64f, 28f),
                style = Stroke(width = 3.2f)
            )

            // Live draggable bobber hovering over the drop spot
            drawBobberSprite(
                center = Offset(targetPos.x, targetPos.y - 16f),
                scale = 0.92f,
                cap = bobberCap,
                base = bobberBase
            )

            // Floating cast distance pill above the drop point, sized to its text and kept on screen
            val pillText = if (isDepthMismatch) {
                "$distFt ft • ${zoneAtDrop.shortLabel.uppercase()} (bait: ${targetDepthZone.shortLabel})"
            } else {
                "$distFt ft • ${zoneAtDrop.shortLabel.uppercase()}"
            }
            val badgePaint = if (isDepthMismatch) mismatchBadgePaint else distanceBadgePaint
            val pillW = (badgePaint.measureText(pillText) + 44f).coerceIn(186f, w - 32f)
            val pillH = 42f
            val pillX = targetPos.x.coerceIn(pillW * 0.5f + 16f, (w - pillW * 0.5f - 16f).coerceAtLeast(pillW * 0.5f + 16f))
            val pillY = (targetPos.y - 78f).coerceAtLeast(horizonY - 26f)
            drawRoundRect(
                color = if (isDepthMismatch) Color(0xEB3B1816) else Color(0xD90E2A36),
                topLeft = Offset(pillX - pillW * 0.5f, pillY - pillH * 0.5f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(21f, 21f)
            )
            drawRoundRect(
                color = if (isDepthMismatch) Color(0xDDFF8E6E) else Color(0xCCFFE28A),
                topLeft = Offset(pillX - pillW * 0.5f, pillY - pillH * 0.5f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(21f, 21f),
                style = Stroke(width = 2f)
            )
            drawContext.canvas.nativeCanvas.drawText(
                pillText,
                pillX,
                pillY + 10f,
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

            arcPath.reset()
            arcPath.moveTo(rodTip.x, rodTip.y)
            arcPath.quadraticTo(
                (rodTip.x + targetPos.x) * 0.5f,
                (rodTip.y + targetPos.y) * 0.5f - (100f + castPower * 135f),
                targetPos.x,
                targetPos.y
            )
            drawPath(
                path = arcPath,
                color = if (inSweetSpot) Color(0xDDFFF3C4) else Color(0xCCDAF8F5),
                style = Stroke(
                    width = 4f,
                    cap = StrokeCap.Round,
                    pathEffect = castArcDashEffect
                )
            )
            // Symmetrical glowing landing target reticle
            drawOval(
                color = ringColor,
                topLeft = Offset(targetPos.x - 26f, targetPos.y - 11f),
                size = Size(52f, 22f),
                style = Stroke(width = 3.2f)
            )
            drawOval(
                color = ringColor.copy(alpha = 0.45f),
                topLeft = Offset(targetPos.x - 12f, targetPos.y - 5f),
                size = Size(24f, 10f),
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = ringColor,
                radius = 3.5f,
                center = targetPos
            )
        }

        if (phase == FishingPhase.WAITING_FOR_BITE ||
            phase == FishingPhase.BITING ||
            phase == FishingPhase.REELING
        ) {
            // Fighting dark silhouette under bobber during REELING: the shadow that actually bit
            if (phase == FishingPhase.REELING) {
                val activeShadow = engagedShadowId?.let { id -> activeShadows.firstOrNull { it.id == id } }
                    ?: activeShadows.firstOrNull { it.behavior == ShadowBehavior.BITING }
                val shape = activeShadow?.hookedFish?.species?.bodyShape ?: FishBodyShape.BASS
                val scale = activeShadow?.sizeScale ?: 1.0f
                drawAnatomicalShadow(
                    center = Offset(bobberPos.x, bobberPos.y + 18f),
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
                phase == FishingPhase.BITING -> 68f
                nibbleDipIntensity > 0.2f -> 56f
                else -> 42f
            }
            for (rIdx in 0 until rippleCount) {
                val p = (ripplePhase + rIdx / rippleCount.toFloat()) % 1f
                val rx = 13f + p * maxRippleRadius
                val ry = rx * 0.42f
                drawOval(
                    color = Color.White.copy(alpha = (1f - p) * (0.58f + nibbleDipIntensity * 0.30f)),
                    topLeft = Offset(bobberPos.x - rx, bobberPos.y - ry + 6f),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = if (phase == FishingPhase.BITING || nibbleDipIntensity > 0.2f) 3.4f else 2.0f)
                )
            }

            // Splash droplets on bite, nibble dip, or surge
            if (phase == FishingPhase.BITING || nibbleDipIntensity > 0.45f || (phase == FishingPhase.REELING && isFishSurging)) {
                for (drop in 0 until 6) {
                    val angle = -PI * (0.15 + drop * 0.14)
                    val radius = 15f + ((ripplePhase * 2f + drop * 0.2f) % 1f) * 26f
                    val dx = cos(angle).toFloat() * radius
                    val dy = sin(angle).toFloat() * radius
                    drawCircle(
                        color = Color(0xDDFFFFFF),
                        radius = 3.2f,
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
            val slack = if (phase == FishingPhase.WAITING_FOR_BITE) 24f else (1f - lineTension) * 14f
            linePath.reset()
            linePath.moveTo(rodTip.x, rodTip.y)
            linePath.quadraticTo(
                (rodTip.x + bobberPos.x) * 0.5f,
                (rodTip.y + bobberPos.y) * 0.5f + slack,
                bobberPos.x,
                bobberPos.y - 6f
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = if (phase == FishingPhase.REELING) 3f else 2f)
            )

            drawBobberSprite(bobberPos, scale = 0.85f, cap = bobberCap, base = bobberBase)
        }

        drawDockAndRod(rodPath, rodBase, rodTip, rodBody, rodWrap)
    }
}

private fun DrawScope.drawAnatomicalShadow(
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
    val silhouette = shadowSilhouetteFor(bodyShape)

    withTransform({
        translate(center.x, center.y)
        scale(scaleX, scaleY, pivot = Offset.Zero)
    }) {
        drawPath(silhouette.body, color = color)
        // Tail swings from its root so swimming reads as a real kick
        rotate(degrees = sin(wagPhase) * 16f, pivot = silhouette.tailRoot) {
            drawPath(silhouette.tail, color = color)
        }
    }
}

private class ShadowSilhouette(val body: Path, val tail: Path, val tailRoot: Offset)

private val shadowSilhouettes = HashMap<FishBodyShape, ShadowSilhouette>()

/** Anatomy silhouettes scaled to ~72 units long and centred, matching the old shadow footprint. */
private fun shadowSilhouetteFor(shape: FishBodyShape): ShadowSilhouette = shadowSilhouettes.getOrPut(shape) {
    val plan = FishAnatomy.planFor(shape)
    val body = FishAnatomy.silhouetteWithoutTail(plan)
    val tail = FishAnatomy.tailPath(plan)
    val bounds = RectF()
    android.graphics.Path(body).apply { addPath(tail) }.computeBounds(bounds, true)
    val scale = 72f / bounds.width()
    val matrix = Matrix().apply {
        postTranslate(-bounds.centerX(), -bounds.centerY())
        postScale(scale, scale)
    }
    body.transform(matrix)
    tail.transform(matrix)
    val root = floatArrayOf(0f, 0f).also { matrix.mapPoints(it) }
    ShadowSilhouette(body.asComposePath(), tail.asComposePath(), Offset(root[0], root[1]))
}

private fun DrawScope.drawQuestionIndicator(
    position: Offset,
    textPaint: Paint
) {
    drawCircle(
        color = Color(0xCC112A36),
        radius = 18f,
        center = position
    )
    drawCircle(
        color = Color(0xBBF4B860),
        radius = 18f,
        center = position,
        style = Stroke(width = 2.2f)
    )
    drawContext.canvas.nativeCanvas.drawText(
        "?",
        position.x,
        position.y + 12f,
        textPaint
    )
}

private fun DrawScope.drawBobberSprite(center: Offset, scale: Float, cap: Color, base: Color) {
    val r = 13f * scale
    drawArc(
        color = cap,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f)
    )
    drawArc(
        color = base,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f)
    )
    drawLine(
        color = base,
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
    // Symmetrical angle compass arc centered directly above the rod base
    val arcRadius = (rodBase.y - rodTip.y).coerceAtLeast(80f) * 1.15f
    drawArc(
        color = Color(0x40E4FAFF),
        startAngle = 225f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(rodBase.x - arcRadius, rodBase.y - arcRadius),
        size = Size(arcRadius * 2f, arcRadius * 2f),
        style = Stroke(
            width = 2.2f,
            cap = StrokeCap.Round,
            pathEffect = fanDashEffect
        )
    )

    // Symmetrical tick marks at -45°, 0° (center), and +45°
    for (deg in AIM_TICK_ANGLES_DEG) {
        val rad = Math.toRadians(deg - 90.0)
        val innerR = arcRadius - 6f
        val outerR = arcRadius + if (deg == 0.0) 8f else 5f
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
            strokeWidth = if (deg == 0.0) 2.6f else 2f,
            cap = StrokeCap.Round
        )
    }

    // Soft dotted sightline from rod tip toward current aim target
    drawLine(
        color = Color(0x66FFF4D2),
        start = rodTip,
        end = aimTarget,
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
        pathEffect = sightDashEffect
    )
    drawOval(
        color = Color(0x66FFF4D2),
        topLeft = Offset(aimTarget.x - 16f, aimTarget.y - 7f),
        size = Size(32f, 14f),
        style = Stroke(width = 2f)
    )
    drawCircle(
        color = Color(0x99FFF4D2),
        radius = 2.8f,
        center = aimTarget
    )
}

private fun DrawScope.drawDockAndRod(rodPath: Path, rodBase: Offset, rodTip: Offset, body: Color, wrap: Color) {
    // Centered symmetrical weathered dock rail framing behind the rod
    val deckHalfW = size.width * 0.24f
    val deckTopY = size.height * 0.895f
    drawRoundRect(
        color = Color(0x66342216),
        topLeft = Offset(rodBase.x - deckHalfW, deckTopY),
        size = Size(deckHalfW * 2f, size.height - deckTopY + 12f),
        cornerRadius = CornerRadius(14f, 14f)
    )
    drawLine(
        color = Color(0x886E4B32),
        start = Offset(rodBase.x - deckHalfW + 10f, deckTopY + 2f),
        end = Offset(rodBase.x + deckHalfW - 10f, deckTopY + 2f),
        strokeWidth = 3f,
        cap = StrokeCap.Round
    )

    // Symmetrical center-flexing rod (straight when castAngle == 0)
    rodPath.reset()
    rodPath.moveTo(rodBase.x, rodBase.y)
    rodPath.quadraticTo(
        rodBase.x + (rodTip.x - rodBase.x) * 0.42f,
        rodBase.y - (rodBase.y - rodTip.y) * 0.58f,
        rodTip.x,
        rodTip.y
    )
    drawPath(
        path = rodPath,
        color = wrap,
        style = Stroke(width = 10f, cap = StrokeCap.Round)
    )
    drawPath(
        path = rodPath,
        color = body,
        style = Stroke(width = 6f, cap = StrokeCap.Round)
    )
    drawCircle(
        color = Color(0xFFF6D48A),
        radius = 4.5f,
        center = rodTip
    )
}
