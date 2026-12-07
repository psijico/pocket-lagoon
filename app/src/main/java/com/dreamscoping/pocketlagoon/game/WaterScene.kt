package com.dreamscoping.pocketlagoon.game

import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.random.Random

enum class ShadowBehavior {
    PATROLLING,
    APPROACHING,
    INSPECTING,
    NIBBLING,
    BITING,
    REJECTED
}

data class ActiveShadow(
    val id: Long,
    val hookedFish: HookedFish,
    val depthZone: DepthZone,
    val xNorm: Float,
    val yNorm: Float,
    val facingRight: Boolean,
    val speedPerSec: Float,
    val sizeScale: Float,
    val behavior: ShadowBehavior = ShadowBehavior.PATROLLING,
    val nibbleCount: Int = 0,
    val targetNibbles: Int = 2,
    val stateTimerSec: Float = 0f,
    val cooldownSec: Float = 0f,
    val showQuestionMark: Boolean = false,
    val wagPhase: Float = 0f
)

data class WaterSceneTickResult(
    val shadows: List<ActiveShadow>,
    val nibblePulseEvent: Boolean = false,
    val bitingShadow: ActiveShadow? = null,
    val rejectedShadow: ActiveShadow? = null
)

object WaterScene {
    const val MIN_SHADOWS = 4
    const val MAX_SHADOWS = 6

    private val nextShadowId = AtomicLong(1L)

    fun computeSizeScale(weightOz: Int): Float {
        // Log-scaled visual silhouette size from tiny panfish (0.58x) to giant trophy sharks/groupers (1.48x)
        val logVal = ln(weightOz.coerceAtLeast(2).toDouble()).toFloat()
        return (0.46f + (logVal - 0.7f) * 0.145f).coerceIn(0.56f, 1.48f)
    }

    fun spawnBiomeShadows(
        biome: WaterBody,
        rod: RodItem,
        lure: LureItem,
        existingCatches: List<FishCatchEntity>,
        desiredCount: Int = 5,
        random: Random = Random.Default
    ): List<ActiveShadow> {
        val count = desiredCount.coerceIn(MIN_SHADOWS, MAX_SHADOWS)
        val result = ArrayList<ActiveShadow>(count)
        // Guarantee balanced depth-zone coverage across Surface, Mid-Column, and Bottom
        val preferredZones = listOf(
            DepthZone.SURFACE,
            DepthZone.MID_COLUMN,
            DepthZone.BOTTOM,
            lure.depthZone,
            DepthZone.MID_COLUMN,
            DepthZone.BOTTOM
        )
        for (i in 0 until count) {
            result.add(
                spawnSingleShadow(
                    biome = biome,
                    rod = rod,
                    lure = lure,
                    existingCatches = existingCatches,
                    preferredDepthZone = preferredZones.getOrNull(i),
                    random = random
                )
            )
        }
        return result
    }

    fun spawnSingleShadow(
        biome: WaterBody,
        rod: RodItem,
        lure: LureItem,
        existingCatches: List<FishCatchEntity>,
        preferredDepthZone: DepthZone? = null,
        random: Random = Random.Default
    ): ActiveShadow {
        val biomePool = SpeciesCatalog.forWaterBody(biome).ifEmpty { SpeciesCatalog.all }
        val zonePool = if (preferredDepthZone != null) {
            biomePool.filter { it.depthZone == preferredDepthZone }.ifEmpty { biomePool }
        } else {
            biomePool
        }
        val chosen = WeightedSpawnEngine.rollCatch(
            pool = zonePool,
            equippedLureId = lure.id,
            rodLuckLevel = rod.rodLuckLevel,
            random = random
        )
        // Discovery/PB flags here are provisional; FishingEngine.settleForCast recomputes them at hook-set.
        val hooked = FishingEngine.buildHookedFish(
            chosen = chosen,
            spot = biome,
            lure = lure,
            previousCatchCountForSpecies = { id -> existingCatches.count { it.speciesId == id } },
            previousBestWeightForSpecies = { id ->
                existingCatches.filter { it.speciesId == id }.maxOfOrNull { it.weightOz }
            },
            random = random
        )
        val zone = chosen.depthZone
        val xNorm = 0.12f + random.nextFloat() * 0.76f
        val yNorm = zone.minYFraction + random.nextFloat() * (zone.maxYFraction - zone.minYFraction)
        val speed = 0.045f + random.nextFloat() * 0.055f

        return ActiveShadow(
            id = nextShadowId.getAndIncrement(),
            hookedFish = hooked,
            depthZone = zone,
            xNorm = xNorm,
            yNorm = yNorm,
            facingRight = random.nextBoolean(),
            speedPerSec = speed,
            sizeScale = computeSizeScale(hooked.weightOz),
            behavior = ShadowBehavior.PATROLLING,
            wagPhase = random.nextFloat() * (2f * PI.toFloat())
        )
    }

    /** Scales inspect/nibble timers: faster-biting tackle (higher biteSpeedMultiplier) commits sooner. */
    fun tackleTimerScale(tackle: LureItem): Float = 1f / tackle.biteSpeedMultiplier.coerceAtLeast(0.5f)

    fun resetAllToPatrolling(shadows: List<ActiveShadow>): List<ActiveShadow> =
        shadows.map { s ->
            s.copy(
                behavior = ShadowBehavior.PATROLLING,
                nibbleCount = 0,
                stateTimerSec = 0f,
                showQuestionMark = false
            )
        }

    fun tickShadows(
        shadows: List<ActiveShadow>,
        dtSec: Float,
        isCastWaiting: Boolean,
        bobberXNorm: Float,
        bobberYNorm: Float,
        equippedTackle: LureItem,
        random: Random = Random.Default
    ): WaterSceneTickResult {
        if (shadows.isEmpty()) return WaterSceneTickResult(shadows)

        val timerScale = tackleTimerScale(equippedTackle)
        var nibblePulse = false
        var bitingShadow: ActiveShadow? = null
        var rejectedShadow: ActiveShadow? = null

        val hasEngagedShadow = shadows.any {
            it.behavior == ShadowBehavior.APPROACHING ||
                it.behavior == ShadowBehavior.INSPECTING ||
                it.behavior == ShadowBehavior.NIBBLING ||
                it.behavior == ShadowBehavior.BITING
        }

        // If a cast is waiting and no shadow is currently engaged, attract the closest patrolling shadow to where the bobber landed
        val attractTargetId: Long? = if (isCastWaiting && !hasEngagedShadow) {
            val candidates = shadows.filter {
                it.behavior == ShadowBehavior.PATROLLING && it.cooldownSec <= 0f
            }
            val nearby = candidates.filter {
                hypot(it.xNorm - bobberXNorm, it.yNorm - bobberYNorm) <= 0.32f ||
                    abs(it.yNorm - bobberYNorm) <= 0.18f
            }
            val chosenPool = nearby.ifEmpty {
                candidates.filter { it.depthZone == equippedTackle.depthZone }.ifEmpty { candidates }
            }
            chosenPool.minByOrNull { hypot(it.xNorm - bobberXNorm, it.yNorm - bobberYNorm) }?.id
        } else {
            null
        }

        val updated = shadows.map { shadow ->
            val nextCooldown = (shadow.cooldownSec - dtSec).coerceAtLeast(0f)
            val wagSpeed = when (shadow.behavior) {
                ShadowBehavior.NIBBLING, ShadowBehavior.BITING -> 14f
                ShadowBehavior.APPROACHING -> 9.5f
                else -> 5.2f
            }
            val nextWag = (shadow.wagPhase + dtSec * wagSpeed) % (2f * PI.toFloat())

            // Start approaching if selected
            val current = if (shadow.id == attractTargetId) {
                shadow.copy(
                    behavior = ShadowBehavior.APPROACHING,
                    cooldownSec = 0f,
                    showQuestionMark = false,
                    wagPhase = nextWag
                )
            } else {
                shadow.copy(cooldownSec = nextCooldown, wagPhase = nextWag)
            }

            if (!isCastWaiting && current.behavior != ShadowBehavior.PATROLLING && current.behavior != ShadowBehavior.REJECTED) {
                return@map advancePatrol(
                    current.copy(
                        behavior = ShadowBehavior.PATROLLING,
                        nibbleCount = 0,
                        stateTimerSec = 0f,
                        showQuestionMark = false
                    ),
                    dtSec
                )
            }

            when (current.behavior) {
                ShadowBehavior.PATROLLING -> advancePatrol(current, dtSec)

                ShadowBehavior.APPROACHING -> {
                    val dx = bobberXNorm - current.xNorm
                    val dy = bobberYNorm - current.yNorm
                    val dist = hypot(dx, dy)
                    if (dist <= 0.055f) {
                        val inspectDuration = (0.72f + random.nextFloat() * 0.40f) * timerScale
                        current.copy(
                            behavior = ShadowBehavior.INSPECTING,
                            facingRight = dx >= 0f,
                            stateTimerSec = inspectDuration
                        )
                    } else {
                        val step = (current.speedPerSec * 2.15f) * dtSec
                        val nx = (current.xNorm + (dx / dist) * step).coerceIn(0.08f, 0.92f)
                        val ny = (current.yNorm + (dy / dist) * step)
                            .coerceIn(
                                minOf(current.depthZone.minYFraction, bobberYNorm),
                                maxOf(current.depthZone.maxYFraction, bobberYNorm)
                            )
                        current.copy(
                            xNorm = nx,
                            yNorm = ny,
                            facingRight = dx >= 0f
                        )
                    }
                }

                ShadowBehavior.INSPECTING -> {
                    val remaining = current.stateTimerSec - dtSec
                    if (remaining <= 0f) {
                        if (equippedTackle.isCompatibleWith(current.hookedFish.rarity)) {
                            val nibbles = if (random.nextBoolean()) 2 else 1
                            current.copy(
                                behavior = ShadowBehavior.NIBBLING,
                                nibbleCount = 0,
                                targetNibbles = nibbles,
                                stateTimerSec = 0.48f * timerScale,
                                showQuestionMark = false
                            )
                        } else {
                            val rejected = current.copy(
                                behavior = ShadowBehavior.REJECTED,
                                facingRight = current.xNorm >= bobberXNorm,
                                stateTimerSec = 1.35f,
                                showQuestionMark = true
                            )
                            rejectedShadow = rejected
                            rejected
                        }
                    } else {
                        current.copy(stateTimerSec = remaining)
                    }
                }

                ShadowBehavior.NIBBLING -> {
                    val remaining = current.stateTimerSec - dtSec
                    if (remaining <= 0f) {
                        val nextNibbles = current.nibbleCount + 1
                        nibblePulse = true
                        if (nextNibbles >= current.targetNibbles) {
                            val committing = current.copy(
                                behavior = ShadowBehavior.BITING,
                                nibbleCount = nextNibbles,
                                stateTimerSec = 0f
                            )
                            bitingShadow = committing
                            committing
                        } else {
                            current.copy(
                                nibbleCount = nextNibbles,
                                stateTimerSec = (0.62f + random.nextFloat() * 0.30f) * timerScale
                            )
                        }
                    } else {
                        current.copy(stateTimerSec = remaining)
                    }
                }

                ShadowBehavior.BITING -> current

                ShadowBehavior.REJECTED -> {
                    val remaining = current.stateTimerSec - dtSec
                    val dir = if (current.facingRight) 1f else -1f
                    val nx = (current.xNorm + dir * current.speedPerSec * 1.15f * dtSec).coerceIn(0.08f, 0.92f)
                    val targetY = current.depthZone.centerYFraction
                    val ny = current.yNorm + (targetY - current.yNorm) * (dtSec * 1.5f).coerceAtMost(1f)
                    if (remaining <= 0f) {
                        current.copy(
                            xNorm = nx,
                            yNorm = ny.coerceIn(current.depthZone.minYFraction, current.depthZone.maxYFraction),
                            behavior = ShadowBehavior.PATROLLING,
                            showQuestionMark = false,
                            cooldownSec = 4.5f,
                            stateTimerSec = 0f
                        )
                    } else {
                        current.copy(
                            xNorm = nx,
                            yNorm = ny,
                            stateTimerSec = remaining,
                            showQuestionMark = true
                        )
                    }
                }
            }
        }

        return WaterSceneTickResult(
            shadows = updated,
            nibblePulseEvent = nibblePulse,
            bitingShadow = bitingShadow,
            rejectedShadow = rejectedShadow
        )
    }

    private fun advancePatrol(shadow: ActiveShadow, dtSec: Float): ActiveShadow {
        val dir = if (shadow.facingRight) 1f else -1f
        var nx = shadow.xNorm + dir * shadow.speedPerSec * dtSec
        var facingRight = shadow.facingRight
        if (nx >= 0.91f) {
            nx = 0.91f
            facingRight = false
        } else if (nx <= 0.09f) {
            nx = 0.09f
            facingRight = true
        }
        val bobY = sin(shadow.wagPhase * 0.35f) * 0.012f * dtSec
        val ny = (shadow.yNorm + bobY).coerceIn(shadow.depthZone.minYFraction, shadow.depthZone.maxYFraction)
        return shadow.copy(xNorm = nx, yNorm = ny, facingRight = facingRight)
    }
}
