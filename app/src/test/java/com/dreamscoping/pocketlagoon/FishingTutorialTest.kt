package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.game.FishingPhase
import com.dreamscoping.pocketlagoon.ui.tutorial.FishingTutorial
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialProgress
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FishingTutorialTest {

    private fun play(vararg phases: FishingPhase): TutorialProgress =
        phases.toList().zipWithNext().fold(TutorialProgress()) { progress, (from, to) ->
            FishingTutorial.advance(progress, from, to)
        }

    @Test
    fun followsEveryStepOfAFirstCatchAndFinishesAfterTheChoice() {
        val steps = mutableListOf(TutorialStep.CAST)
        var progress = TutorialProgress()
        val phases = listOf(
            FishingPhase.IDLE, FishingPhase.CASTING, FishingPhase.WAITING_FOR_BITE,
            FishingPhase.BITING, FishingPhase.REELING, FishingPhase.CAUGHT_MODAL
        )
        phases.zipWithNext().forEach { (from, to) ->
            progress = FishingTutorial.advance(progress, from, to)
            if (steps.last() != progress.step) steps += progress.step
        }
        assertEquals(TutorialStep.entries, steps)
        assertFalse(progress.finished)

        assertTrue(FishingTutorial.advance(progress, FishingPhase.CAUGHT_MODAL, FishingPhase.IDLE).finished)
    }

    @Test
    fun missedHookAndLostFishGiveRetryTipsUntilTheNextAttemptProgresses() {
        val missed = play(FishingPhase.IDLE, FishingPhase.WAITING_FOR_BITE, FishingPhase.BITING, FishingPhase.IDLE)
        assertEquals(TutorialStep.CAST, missed.step)
        assertEquals(FishingTutorial.MISSED_HOOK_TIP, missed.retryTip)
        assertEquals(FishingTutorial.MISSED_HOOK_TIP, FishingTutorial.advance(missed, FishingPhase.IDLE, FishingPhase.CASTING).retryTip)
        assertNull(FishingTutorial.advance(missed, FishingPhase.IDLE, FishingPhase.WAITING_FOR_BITE).retryTip)

        val lost = play(FishingPhase.BITING, FishingPhase.REELING, FishingPhase.IDLE)
        assertEquals(FishingTutorial.LOST_FISH_TIP, lost.retryTip)
        assertFalse(lost.finished)
    }

    @Test
    fun finishedTutorialStaysFinished() {
        val done = TutorialProgress(finished = true)
        assertEquals(done, FishingTutorial.advance(done, FishingPhase.IDLE, FishingPhase.REELING))
    }
}
