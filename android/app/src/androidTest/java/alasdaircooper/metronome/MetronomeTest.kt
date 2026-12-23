package alasdaircooper.metronome

import android.Manifest
import android.app.NotificationManager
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
import androidx.lifecycle.Lifecycle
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
            val core = compose.activity.core
            core.update(Event.SetTempo(72u))
            core.update(Event.Configure(3u, 2u, true))
        }
    }

    @After
    fun restoreVolume() {
        compose.runOnIdle { compose.activity.core.stop() }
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
            compose.activity.core.update(Event.SetTempo(295u))
        }
        compose.onNodeWithContentDescription("Increase tempo by 10").performClick()
        compose.onNodeWithText("300").assertIsDisplayed()
        compose.onNodeWithContentDescription("Increase tempo").assertIsNotEnabled()
        compose.runOnIdle {
            compose.activity.core.update(Event.SetTempo(21u))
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
        val held = compose.activity.core.view.bpm
        assertTrue(held > 73u)
        increase.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(held, compose.activity.core.view.bpm)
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
        val cancelled = compose.activity.core.view.bpm
        assertTrue(cancelled < 71u)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(cancelled, compose.activity.core.view.bpm)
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
            assertEquals(128u, compose.activity.core.view.bpm)
        }
    }

    @Test
    fun stepButtonsStayPutAcrossDigitCounts() {
        compose.runOnIdle {
            compose.activity.core.update(Event.SetTempo(99u))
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
        muteVolume()
        waitForPlayback(false)
        val muted = compose.onNodeWithText("Media volume is muted")
        muted.assertIsDisplayed()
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
            compose.activity.core.stop()
        }
        waitForPlayback(false)
        muted.assertDoesNotExist()
    }

    @Test
    fun clickKeepsAdvancingInBackgroundAndZeroVolumeStopsIt() {
        muteVolume()
        waitForPlayback(false)
        setVolume(1)
        waitForPlayback(true)
        val core = compose.activity.core
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        try {
            val firstBeat = compose.runOnUiThread { core.view.beat }
            compose.waitUntil(5_000) {
                compose.runOnUiThread { core.view.playing && core.view.beat != firstBeat }
            }
            setVolume(0)
            waitForPlayback(false, core)
        } finally {
            scenario.moveToState(Lifecycle.State.RESUMED)
        }
    }

    @Test
    fun notificationStopDoesNotRestartPlaybackOnReturn() {
        muteVolume()
        waitForPlayback(false)
        setVolume(1)
        waitForPlayback(true)
        val core = compose.activity.core
        val notifications = compose.activity.getSystemService(NotificationManager::class.java)
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        try {
            compose.waitUntil(5_000) { notifications.activeNotifications.isNotEmpty() }
            notifications.activeNotifications.single().notification.actions.single().actionIntent.send()
            waitForPlayback(false, core)
            compose.waitUntil(5_000) { notifications.activeNotifications.isEmpty() }
        } finally {
            scenario.moveToState(Lifecycle.State.RESUMED)
        }
        compose.runOnIdle { assertFalse(core.view.playing) }
        muteVolume()
        setVolume(1)
        waitForPlayback(true)
    }

    @Test
    fun rotationRetainsTempoAndRhythm() {
        compose.runOnIdle {
            val core = compose.activity.core
            core.update(Event.SetTempo(108u))
            core.update(Event.Configure(5u, 3u, false))
        }
        compose.activityRule.scenario.recreate()
        compose.runOnIdle {
            val view = compose.activity.core.view
            assertEquals(108u, view.bpm)
            assertEquals(5u, view.beats)
            assertEquals(3u, view.subdivision)
            assertFalse(view.accent)
        }
    }

    private fun muteVolume() {
        val core = compose.activity.core
        setVolume(0)
        compose.waitUntil(5_000) { compose.runOnUiThread { core.isMediaMuted } }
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

    private fun waitForPlayback(playing: Boolean, core: MetronomeCore = compose.activity.core) {
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                core.view.playing == playing
            }
        }
    }
}
