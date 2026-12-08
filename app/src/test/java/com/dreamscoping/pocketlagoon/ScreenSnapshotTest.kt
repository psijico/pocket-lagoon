package com.dreamscoping.pocketlagoon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.FishingEngine
import com.dreamscoping.pocketlagoon.game.FishingPhase
import com.dreamscoping.pocketlagoon.game.FishingUiState
import com.dreamscoping.pocketlagoon.ui.fishing.FishingScreen
import com.dreamscoping.pocketlagoon.ui.menu.HomeMenuScreen
import com.dreamscoping.pocketlagoon.ui.tackle.TackleShopScreen
import com.dreamscoping.pocketlagoon.ui.theme.PocketLagoonTheme
import com.dreamscoping.pocketlagoon.ui.trophy.TrophyLogScreen
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialProgress
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialStep
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Renders the main screens at Pixel 7 Pro size with a mid-game save into build/screen-snapshots,
 * so layout problems can be reviewed without a device. Fails only if a screen cannot render.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-port-420dpi")
class ScreenSnapshotTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var prefs: GamePrefs
    private lateinit var catches: List<FishCatchEntity>

    @Before
    fun setup() {
        val asset = listOf(File("src/main/assets/species_catalog.json"), File("app/src/main/assets/species_catalog.json"))
            .first { it.exists() }
        asset.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        prefs = GamePrefs(
            coins = 329,
            anglerXp = 3570,
            equippedRodId = "graphite_pro",
            equippedLureId = "rigged_ballyhoo",
            unlockedRodIds = setOf("cane_pole", "graphite_pro", "fiberglass_spinner"),
            unlockedLureIds = setOf("live_shrimp_jig"),
            baitCounts = mapOf(
                "bobber_worm" to 8, "cut_squid" to 5, "live_minnows" to 9, "live_shrimp_bait" to 5,
                "live_finger_mullet" to 2, "rigged_ballyhoo" to 2, "heavy_cut_bait" to 8
            ),
            activeSpot = WaterBody.OFFSHORE_REEF_PIER,
            trapLastCollectedMs = System.currentTimeMillis()
        )
        val random = Random(7)
        catches = SpeciesCatalog.all.shuffled(random).take(27).mapIndexed { i, species ->
            FishCatchEntity(
                id = i + 1L,
                speciesId = species.id,
                commonName = species.commonName,
                latinName = species.latinName,
                variantId = species.defaultVariant.variantId,
                variantLabel = species.defaultVariant.label,
                weightOz = (species.minWeightOz + species.maxWeightOz) / 2,
                lengthTenthsIn = (species.minLengthTenthsIn + species.maxLengthTenthsIn) / 2,
                rarity = species.rarity,
                waterBody = species.nativeBiomes.first(),
                lureId = species.preferredLureId,
                // A few from today so the Dock's daily goals show progress
                caughtAtEpochMs = if (i < 4) System.currentTimeMillis() - i * 60_000L else 1_796_000_000_000L - i * 3_600_000L,
                isPinnedToWidget = i == 0,
                isInLocker = i == 1 || i == 2,
                coinValue = species.baseCoinValue,
                xpValue = species.baseXpValue,
                keepXpValue = species.baseXpValue * 2 / 3,
                disposition = if (i == 1 || i == 2) "LOCKER" else "SOLD"
            )
        }
    }

    private fun uiState(phase: FishingPhase = FishingPhase.IDLE) = FishingUiState(phase = phase, prefs = prefs, catches = catches)

    private fun render(content: @Composable () -> Unit) {
        // Water and shimmer animations never go idle, so time is advanced by hand
        compose.mainClock.autoAdvance = false
        compose.setContent { PocketLagoonTheme { content() } }
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeBy(400)
            // Lets off-main-thread art decoding finish and post back
            Thread.sleep(150)
        }
        compose.mainClock.advanceTimeBy(400)
    }

    /** Draws the top-most window (the screen, or an open dialog) in software and saves it. */
    private fun SemanticsNodeInteraction.save(name: String) {
        settle()
        val view = windowRoots().last()
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(8, 24, 32))
        view.draw(canvas)
        File("build/screen-snapshots").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun windowRoots(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
        return views.filter { it.isShown }
    }

    @Test
    fun dock() {
        render {
            HomeMenuScreen(
                uiState = uiState(), onStartFishing = {}, onSelectLocationAndFish = {}, onOpenStore = {},
                onOpenTrophyRoom = {}, onDigForFreeWorms = {}, onCollectTrap = {}, onToggleVibrations = {},
                onToggleSound = {}, onClaimDailyGoal = {}, onClaimDailyBonus = {}, onClaimMastery = {},
                onReplayTutorial = {}
            )
        }
        compose.onRoot().save("dock")
    }

    @Test
    fun store() {
        render {
            TackleShopScreen(
                prefs = prefs, isTrapFull = false, statusMessage = "Bought 10 Live Shrimp",
                onUnlockOrEquipWidgetTheme = {}, onUnlockOrEquipCosmetic = {}, onBuyOrEquipRod = {}, onEquipTackle = {}, onBuyNaturalBaitPack = {},
                onBuyOrReplaceArtificialLure = {}, onDigForFreeWorms = {}, onCollectTrap = {}
            )
        }
        compose.onRoot().save("store_baits")
        compose.onNodeWithText("Lures").performClick()
        compose.onRoot().save("store_lures")
        compose.onNodeWithText("Rods").performClick()
        compose.onRoot().save("store_rods")
        compose.onNodeWithText("Style").performClick()
        compose.onRoot().save("store_themes")
    }

    @Test
    fun trophies() {
        render {
            TrophyLogScreen(
                prefs = prefs, catches = catches, statusMessage = null, pendingPinnedLockerClaim = null,
                onDisplayOnWidget = { _, _ -> }, onCashInFromLocker = {}, onReleaseFromLocker = {},
                onConfirmPinnedLockerClaim = {}, onDismissPinnedLockerClaim = {}
            )
        }
        compose.onRoot().save("trophies")
    }

    @Test
    fun fishingWithTutorialAndBaitPicker() {
        render {
            FishingScreen(
                uiState = uiState(), onCastPressStart = {}, onCastPressRelease = {}, onCastPressCancel = {}, onCastAngleDelta = {},
                onWaterDragStart = { _, _ -> }, onWaterDragMove = { _, _ -> }, onWaterDragDrop = {}, onWaterDragCancel = {},
                onCancelWaiting = {}, onHookTap = {}, onReelHoldChanged = {}, onTogglePinOnKeep = {}, onSellCatch = {},
                onCatchAndRelease = {}, onKeepInLocker = {}, onCollectTrap = {}, onEquipTackle = {}, onOpenMenu = {},
                onOpenTackle = {}, tutorial = TutorialProgress(TutorialStep.CAST)
            )
        }
        compose.onRoot().save("fishing_tutorial")
        compose.onNodeWithContentDescription("Change bait").performClick()
        compose.onNode(isDialog()).save("fishing_bait_picker")
    }

    @Test
    fun caughtFishModal() {
        val species = SpeciesCatalog.all.first { it.id.contains("snapper") }
        val fish = FishingEngine.buildHookedFish(species, WaterBody.OFFSHORE_REEF_PIER, TackleCatalog.lureById("cut_squid"), random = Random(3))
        render {
            FishingScreen(
                uiState = uiState(FishingPhase.CAUGHT_MODAL).copy(activeFish = fish), onCastPressStart = {},
                onCastPressRelease = {}, onCastPressCancel = {}, onCastAngleDelta = {}, onWaterDragStart = { _, _ -> }, onWaterDragMove = { _, _ -> },
                onWaterDragDrop = {}, onWaterDragCancel = {}, onCancelWaiting = {}, onHookTap = {}, onReelHoldChanged = {},
                onTogglePinOnKeep = {}, onSellCatch = {}, onCatchAndRelease = {}, onKeepInLocker = {}, onCollectTrap = {},
                onEquipTackle = {}, onOpenMenu = {}, onOpenTackle = {}
            )
        }
        compose.onNode(isDialog()).save("caught_modal")
    }
}
