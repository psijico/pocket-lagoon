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
