package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.ui.patchnotes.PatchNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PatchNotesTest {

    @Test
    fun releasesAreNewestFirstUniqueAndNonEmpty() {
        val codes = PatchNotes.releases.map { it.versionCode }
        assertEquals(codes.sortedDescending(), codes)
        assertEquals(codes.distinct(), codes)
        assertTrue(PatchNotes.releases.all { it.notes.isNotEmpty() && it.title.isNotBlank() })
    }

    @Test
    fun everyInstalledVersionCodeHasPatchNotes() {
        val gradle = listOf(File("build.gradle.kts"), File("app/build.gradle.kts")).first {
            it.exists() && it.readText().contains("versionCode")
        }
        val versionCode = Regex("""versionCode\s*=\s*(\d+)""").find(gradle.readText())!!.groupValues[1].toInt()
        val versionName = Regex("""versionName\s*=\s*"([^"]+)"""").find(gradle.readText())!!.groupValues[1]
        val newest = PatchNotes.releases.first()
        assertEquals("Bumped versionCode needs a PatchNotes entry", versionCode, newest.versionCode)
        assertEquals(versionName, newest.versionName)
    }

    @Test
    fun unseenShowsOnlyReleasesAfterLastSeen() {
        assertEquals(listOf(2), PatchNotes.unseen(lastSeenVersionCode = 1, currentVersionCode = 2).map { it.versionCode })
        assertTrue(PatchNotes.unseen(lastSeenVersionCode = 2, currentVersionCode = 2).isEmpty())
    }
}
