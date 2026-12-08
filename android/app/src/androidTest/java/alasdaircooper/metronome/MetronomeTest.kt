package alasdaircooper.metronome

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import org.junit.Before
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MetronomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetCore() {
        compose.runOnIdle {
            val core = ViewModelProvider(compose.activity)[MetronomeCore::class.java]
            core.stop()
            core.update(Event.SetTempo(72u))
            core.update(Event.Configure(3u, 2u, true))
        }
    }

    @Test
    fun showsStudyAndAdjustsTempoThroughRust() {
        compose.onNodeWithText("Adagio").assertIsDisplayed()
        compose.onNodeWithContentDescription("Increase tempo").performClick()
        compose.onNodeWithText("73").assertIsDisplayed()
        compose.onNodeWithContentDescription("Decrease tempo").performClick()
        compose.onNodeWithText("72").assertIsDisplayed()
    }

    @Test
    fun selectsTempoFromAMarking() {
        compose.onNodeWithText("Adagio").performClick()
        compose.onNodeWithText("Moderato · 112 BPM").performClick()
        compose.onNodeWithText("Moderato").assertIsDisplayed()
        compose.onNodeWithText("112").assertIsDisplayed()
    }

    @Test
    fun configurationControlsStayInTheSheet() {
        compose.onNodeWithTag("configuration").performScrollTo().performClick()
        compose.onNodeWithText("Rhythm").assertIsDisplayed()
        compose.onNodeWithContentDescription("More beats").performClick()
        compose.onNodeWithText("Triplets").performClick()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.onNodeWithText("4 beats · Triplets · Accent on 1").assertExists()
    }

    @Test
    fun tappingTheTempoStartsAndStopsWithoutAStartButton() {
        compose.onNodeWithTag("tempo").performClick()
        compose.waitUntil(5_000) {
            ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.playing
        }
        compose.onNodeWithTag("tempo").performClick()
        compose.runOnIdle {
            assertFalse(ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.playing)
        }
    }

    @Test
    fun backgroundingStopsPlayback() {
        compose.onNodeWithTag("tempo").performClick()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.onActivity {
            assertFalse(ViewModelProvider(it)[MetronomeCore::class.java].view.playing)
        }
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
    }

    @Test
    fun rotationRetainsTempoAndRhythm() {
        compose.runOnIdle {
            val core = ViewModelProvider(compose.activity)[MetronomeCore::class.java]
            core.update(Event.SetTempo(108u))
            core.update(Event.Configure(5u, 3u, false))
        }
        compose.activityRule.scenario.recreate()
        compose.runOnIdle {
            val view = ViewModelProvider(compose.activity)[MetronomeCore::class.java].view
            assertEquals(108u, view.bpm)
            assertEquals(5u, view.beats)
            assertEquals(3u, view.subdivision)
            assertFalse(view.accent)
        }
    }
}
