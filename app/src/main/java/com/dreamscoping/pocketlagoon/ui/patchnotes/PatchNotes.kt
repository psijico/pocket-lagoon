package com.dreamscoping.pocketlagoon.ui.patchnotes

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

data class ReleaseNotes(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val notes: List<String>
)

/**
 * Player-facing notes shown once after an update. Every build installed on a device must bump
 * `versionCode` in app/build.gradle.kts and add its entry at the top of [releases].
 */
object PatchNotes {
    val releases: List<ReleaseNotes> = listOf(
        ReleaseNotes(
            versionCode = 7,
            versionName = "1.5.0",
            title = "Goals, sound & a fuller tank",
            notes = listOf(
                "Daily goals: three small goals every day pay coins, and finishing all three earns Trophy Tokens. Keep a daily streak going for bigger token bonuses.",
                "Spot mastery: catch every species at a spot to master it and claim a one-time coin and token reward.",
                "New in the Store's Style tab: spend tokens on bobber colours, rod finishes and decor for your home-screen tank.",
                "Sound! Splashes, reel clicks, a catch jingle and gentle water while you fish. Toggle it next to vibration on the Dock.",
                "Your home-screen tank holds up to 3 fish now, swimming together. Tap the tank to open the front fish's page. Tap \"In tank\" in the Trophy Room to take a fish out.",
                "A cleaner, more colourful Dock: one Cast off card that shows the best bait for your spot, today's goals, and spots you swipe through.",
                "New players start on the water, and the first-time tutorial can't be skipped. You can still replay it, and skip the replay, from How to play."
            )
        ),
        ReleaseNotes(
            versionCode = 6,
            versionName = "1.4.0",
            title = "Polish pass",
            notes = listOf(
                "Fixed: the home-screen tank could flip between your old and new fish after you pinned a different catch. It now shows only the fish you pinned.",
                "Dragging to drop your bobber turns coral when that depth doesn't suit your bait, and says where the bait fishes.",
                "The fish fighting under your bobber is now the same one that bit.",
                "Species Dex: search by name or Latin name, filter by fishing spot, or show only fish you haven't caught yet.",
                "Keep in Locker now says what it pays later: sell for coins + XP, or release for XP and tokens.",
                "The Store shows a message when you buy or equip something.",
                "The spot name on the Fish screen shows a ▾ when you can tap it to change spots.",
                "Fixed: casting or reeling could stay \"held\" if your finger was interrupted mid-press.",
                "Smoother lagoon: less work per frame, and spot art loads in the background."
            )
        ),
        ReleaseNotes(
            versionCode = 5,
            versionName = "1.3.0",
            title = "Living fish & a longer journey",
            notes = listOf(
                "Every fish has been redrawn: proper fins with rays, real tail shapes, natural colouring, scales and lifelike eyes.",
                "Fish shadows in the water now show each species' real outline and kick their tails as they swim.",
                "Your home-screen tank is alive: the pinned fish swims in place, with bubbles. Big catches like sharks no longer cover the caption.",
                "Choosing bait is simpler: one button shows what's on your line; tap it for every bait sorted from top-water to bottom.",
                "Each fishing spot now tells you its best baits, on the Dock, in the Store and in the bait picker (★ Best here).",
                "Your equipped gear is listed first on the Dock and in the Store.",
                "Ranks take more XP as you climb, and spots open at ranks 4, 7, 10, 13 and 16. Spots you've already unlocked stay unlocked.",
                "Trophy Room tidy-up: all four filters fit on screen, bigger fish pictures, and cleaner cards.",
                "Clearer Store descriptions (no more \"Catches Tiers 1–1\")."
            )
        ),
        ReleaseNotes(
            versionCode = 4,
            versionName = "1.2.0",
            title = "Learn to fish & a tidier Dock",
            notes = listOf(
                "New: a short tutorial walks you through your first catch: cast, hook, reel, then Sell, Release or Keep. It shows once next time you fish; tap Skip if you're already a pro.",
                "Replay the tutorial any time from How to play on the Dock.",
                "The Dock is cleaner: one big Continue fishing button, your rank, coins and species up top, only the tackle you can use right now, and compact fishing spots.",
                "Smoother and easier on the battery: the lagoon now pauses while you're on another tab or the app is in the background.",
                "Spot pictures load in the background, so scrolling the Dock no longer stutters.",
                "Sell / Release / Keep grey out while your catch is being saved.",
                "Fixed the squashed PLAY button on the Dock."
            )
        ),
        ReleaseNotes(
            versionCode = 3,
            versionName = "1.1.1",
            title = "Last-bait fix",
            notes = listOf(
                "Fixed: landing a fish with your very last bait could leave the catch screen stuck on Sell / Release / Keep.",
                "Behind the scenes: new automated checks for fights, pausing, gear swaps and payouts to keep updates stable."
            )
        ),
        ReleaseNotes(
            versionCode = 2,
            versionName = "1.1.0",
            title = "Fairer catches & steadier saves",
            notes = listOf(
                "Fish now match your tackle: high-tier lures attract fish they'll actually bite, so far fewer \"?\" walk-offs.",
                "Rarity odds are fair across every spot, and a better rod now noticeably boosts Rare & Trophy fish.",
                "Every species has a real home depth, and all baits are some fish's favourite.",
                "Nail the sweet spot on Hold & Slide to Cast for 25% longer to set the hook.",
                "Each bait's bite speed now matters: premium baits bring nibbles sooner.",
                "Changing gear in the Store mid-fight no longer changes the fish on your line.",
                "Cashing in from the PB Locker now also pays the catch's XP.",
                "Fixed: a quick double tap on Sell / Release / Keep could pay out twice, and first-catch bonus XP could repeat.",
                "\"Pin to Home Tank\" is only pre-checked for new species, new personal bests, or an empty tank.",
                "Coins, XP and catches are now saved together, so progress can't get out of sync."
            )
        )
    )

    /** Releases newer than [lastSeenVersionCode] up to [currentVersionCode], newest first. */
    fun unseen(lastSeenVersionCode: Int, currentVersionCode: Int): List<ReleaseNotes> =
        releases.filter { it.versionCode in (lastSeenVersionCode + 1)..currentVersionCode }
}

class PatchNotesStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val currentVersionCode: Int by lazy {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        PackageInfoCompat.getLongVersionCode(info).toInt()
    }

    fun unseenReleases(): List<ReleaseNotes> =
        PatchNotes.unseen(prefs.getInt(KEY_LAST_SEEN, FIRST_VERSION_CODE), currentVersionCode)

    fun markCurrentSeen() {
        prefs.edit().putInt(KEY_LAST_SEEN, currentVersionCode).apply()
    }

    private companion object {
        const val PREFS_NAME = "patch_notes"
        const val KEY_LAST_SEEN = "last_seen_version_code"

        /** Builds before patch notes existed had no record, so treat them as having seen v1. */
        const val FIRST_VERSION_CODE = 1
    }
}
