package com.dreamscoping.pocketlagoon.ui.tutorial

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dreamscoping.pocketlagoon.game.FishingPhase
import com.dreamscoping.pocketlagoon.ui.theme.SunsetGold

enum class TutorialStep(val title: String, val body: String) {
    CAST(
        "Cast your line",
        "Drag across the water and drop the bobber on a fish shadow. Or hold the Cast button, slide to aim, and let go in the sweet spot."
    ),
    WAIT(
        "Wait for a bite",
        "Fish that like your bait swim over to inspect it. Watch the bobber for nibbles."
    ),
    HOOK(
        "Set the hook!",
        "Tap the big HOOK button before the timer runs out."
    ),
    REEL(
        "Reel it in",
        "Hold REEL to pull the fish in. Let go when the line turns red or the fish surges, or it'll snap."
    ),
    CHOOSE(
        "Nice catch! Now choose",
        "Sell for coins, Release for bonus XP (rare fish give tokens), or Keep it in your locker to cash in later."
    );

    val number: Int get() = ordinal + 1

    companion object {
        val count: Int = entries.size
    }
}

/** What the tutorial shows for the current phase, plus a retry tip after a fumbled step. */
data class TutorialProgress(
    val step: TutorialStep = TutorialStep.CAST,
    val retryTip: String? = null,
    val finished: Boolean = false,
    /** False on a first play, where the tutorial is required; replays from the Dock can be skipped. */
    val skippable: Boolean = true
)

object FishingTutorial {
    const val MISSED_HOOK_TIP = "Too slow, the fish spat the hook. Tap HOOK as soon as it bites."
    const val LOST_FISH_TIP = "It got away! Ease off the reel when the line turns red or the fish surges."

    fun stepFor(phase: FishingPhase): TutorialStep = when (phase) {
        FishingPhase.IDLE, FishingPhase.CASTING -> TutorialStep.CAST
        FishingPhase.WAITING_FOR_BITE -> TutorialStep.WAIT
        FishingPhase.BITING -> TutorialStep.HOOK
        FishingPhase.REELING -> TutorialStep.REEL
        FishingPhase.CAUGHT_MODAL -> TutorialStep.CHOOSE
    }

    /** The tutorial finishes once the player resolves their first catch. */
    fun advance(current: TutorialProgress, from: FishingPhase, to: FishingPhase): TutorialProgress {
        if (current.finished || from == to) return current
        if (from == FishingPhase.CAUGHT_MODAL) return current.copy(finished = true)
        val retryTip = when {
            from == FishingPhase.BITING && to == FishingPhase.IDLE -> MISSED_HOOK_TIP
            from == FishingPhase.REELING && to == FishingPhase.IDLE -> LOST_FISH_TIP
            to == FishingPhase.IDLE || to == FishingPhase.CASTING -> current.retryTip
            else -> null
        }
        return current.copy(step = stepFor(to), retryTip = retryTip)
    }
}

class TutorialStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val isCompleted: Boolean get() = prefs.getBoolean(KEY_COMPLETED, false)

    fun markCompleted() {
        prefs.edit().putBoolean(KEY_COMPLETED, true).apply()
    }

    fun reset() {
        prefs.edit().putBoolean(KEY_COMPLETED, false).apply()
    }

    private companion object {
        const val PREFS_NAME = "tutorial"
        const val KEY_COMPLETED = "fishing_tutorial_completed"
    }
}

@Composable
fun TutorialCoachCard(
    progress: TutorialProgress,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val step = progress.step
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xF20E2A36),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, SunsetGold, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = SunsetGold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "  Step ${step.number} of ${TutorialStep.count} · ${step.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = SunsetGold,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                if (progress.skippable) {
                    TextButton(onClick = onSkip) {
                        Text("Skip", color = Color(0xFFBFDDE6))
                    }
                } else {
                    // Keeps the header height steady without offering a way out
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }
            progress.retryTip?.let { tip ->
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF9C87),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
            Text(
                text = step.body,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE8F6FA),
                modifier = Modifier.padding(end = 10.dp)
            )
            StepDots(current = step)
        }
    }
}

@Composable
private fun StepDots(current: TutorialStep) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.padding(top = 3.dp)
    ) {
        TutorialStep.entries.forEach { step ->
            Surface(
                shape = CircleShape,
                color = if (step.ordinal <= current.ordinal) SunsetGold else Color(0x44FFFFFF),
                modifier = Modifier.size(width = if (step == current) 16.dp else 7.dp, height = 7.dp)
            ) {}
        }
    }
}
