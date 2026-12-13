package alasdaircooper.metronome

import android.Manifest
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MetronomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val audioManager by lazy { compose.activity.getSystemService(AudioManager::class.java) }
    private var originalVolume: Int? = null

    @Before
    fun resetCore() {
        compose.runOnIdle {
            val core = ViewModelProvider(compose.activity)[MetronomeCore::class.java]
            core.update(Event.SetTempo(72u))
            core.update(Event.Configure(3u, 2u, true))
        }
    }

    @After
    fun restoreVolume() {
        originalVolume?.let { setVolume(it) }
    }

    @Test
    fun showsStudyAndAdjustsTempoThroughRust() {
        compose.onNodeWithText("Metronome").assertDoesNotExist()
        compose.onNodeWithText("cadence").assertDoesNotExist()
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
    fun coarseTempoChangesClampThroughRust() {
        compose.onNodeWithContentDescription("Increase tempo by 10").performClick()
        compose.onNodeWithText("82").assertIsDisplayed()
        compose.onNodeWithContentDescription("Decrease tempo by 10").performClick()
        compose.onNodeWithText("72").assertIsDisplayed()
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[MetronomeCore::class.java].update(Event.SetTempo(295u))
        }
        compose.onNodeWithContentDescription("Increase tempo by 10").performClick()
        compose.onNodeWithText("300").assertIsDisplayed()
        compose.onNodeWithContentDescription("Increase tempo").assertIsNotEnabled()
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[MetronomeCore::class.java].update(Event.SetTempo(21u))
        }
        compose.onNodeWithContentDescription("Decrease tempo by 10").performClick()
        compose.onNodeWithText("20").assertIsDisplayed()
        compose.onNodeWithContentDescription("Decrease tempo by 10").assertIsNotEnabled()
    }

    @Test
    fun holdingRepeatsAndReleaseStopsWithoutAnExtraStep() {
        compose.mainClock.autoAdvance = false
        val increase = compose.onNodeWithContentDescription("Increase tempo")
        increase.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        val held = ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.bpm
        assertTrue(held > 73u)
        increase.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(held, ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.bpm)
        }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun cancellingAHoldStopsRepeating() {
        compose.mainClock.autoAdvance = false
        val decrease = compose.onNodeWithContentDescription("Decrease tempo")
        decrease.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(750)
        decrease.performTouchInput { cancel() }
        compose.mainClock.advanceTimeByFrame()
        val cancelled = ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.bpm
        assertTrue(cancelled < 71u)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(cancelled, ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.bpm)
        }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun configurationControlsStayInTheSheet() {
        compose.onNodeWithTag("configuration").performScrollTo().performClick()
        compose.onNodeWithText("Rhythm").assertIsDisplayed()
        compose.onNodeWithContentDescription("More beats").performClick()
        compose.onNodeWithText("Triplets").performClick()
        pressBack()
        compose.onNodeWithText("Rhythm").assertDoesNotExist()
        compose.onNodeWithText("4 beats · Triplets · Accent on 1").assertExists()
    }

    @Test
    fun editsTempoInline() {
        val tempo = compose.onNodeWithTag("tempo")
        tempo.performTouchInput { click() }
        tempo.performTextReplacement("128")
        tempo.performImeAction()
        compose.onNodeWithText("128").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(128u, ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.bpm)
        }
    }

    @Test
    fun stepButtonsStayPutAcrossDigitCounts() {
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[MetronomeCore::class.java].update(Event.SetTempo(99u))
        }
        val decrease = compose.onNodeWithContentDescription("Decrease tempo")
        val increase = compose.onNodeWithContentDescription("Increase tempo")
        val before = listOf(decrease, increase).map { it.fetchSemanticsNode().boundsInRoot }
        increase.performClick()
        compose.onNodeWithText("100").assertIsDisplayed()
        assertEquals(before, listOf(decrease, increase).map { it.fetchSemanticsNode().boundsInRoot })
    }

    @Test
    fun mediaVolumeStartsAndStopsPlayback() {
        val muted = compose.onNodeWithText("Media volume is muted")
        // Transition from a known audible state so waiting for playback also waits for the poll.
        setVolume(1)
        waitForPlayback(true)
        muted.assertDoesNotExist()
        setVolume(0)
        waitForPlayback(false)
        muted.assertIsDisplayed()
        setVolume(1)
        waitForPlayback(true)
        muted.assertDoesNotExist()
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[MetronomeCore::class.java].stop()
        }
        waitForPlayback(false)
        muted.assertDoesNotExist()
    }

    @Test
    fun backgroundingStopsPlayback() {
        setVolume(0)
        waitForPlayback(false)
        setVolume(1)
        waitForPlayback(true)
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

    private fun setVolume(index: Int) {
        val stream = AudioManager.STREAM_MUSIC
        if (originalVolume == null) originalVolume = audioManager.getStreamVolume(stream)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.adoptShellPermissionIdentity(Manifest.permission.MODIFY_AUDIO_SETTINGS)
        try {
            audioManager.setStreamVolume(stream, index, 0)
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun waitForPlayback(playing: Boolean) {
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                ViewModelProvider(compose.activity)[MetronomeCore::class.java].view.playing == playing
            }
        }
    }
}
