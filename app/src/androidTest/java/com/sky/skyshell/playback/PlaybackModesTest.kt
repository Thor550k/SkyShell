package com.sky.skyshell.playback

import android.content.ComponentName
import android.content.Context
import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackModesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = context.getSharedPreferences("skyshell_playback_preferences", Context.MODE_PRIVATE)
    private val shuffle = "shuffle_enabled"
    private val repeat = "repeat_mode"

    private fun modes(test: suspend () -> Unit) = runBlocking(Dispatchers.Main) {
        val oldShuffle = prefs.all[shuffle] as Boolean?
        val oldRepeat = prefs.all[repeat] as Int?
        try {
            test()
        } finally {
            prefs.edit().apply {
                if (oldShuffle == null) remove(shuffle) else putBoolean(shuffle, oldShuffle)
                if (oldRepeat == null) remove(repeat) else putInt(repeat, oldRepeat)
            }.apply()
        }
    }

    // Android resolves the component and starts the production service. No Activity or phone model.
    private suspend fun bind(test: suspend (MediaBrowser) -> Unit) {
        val token = SessionToken(context, ComponentName(context, SkyPlaybackService::class.java))
        val future = MediaBrowser.Builder(context, token).buildAsync()
        try {
            test(future.awaitResult())
        } finally {
            MediaController.releaseFuture(future)
            delay(350)
        }
    }

    @Test
    fun serviceFirstRestoresBothPreferencesBeforeFirstClient() = modes {
        prefs.edit().putBoolean(shuffle, true).putInt(repeat, Player.REPEAT_MODE_ALL).apply()
        bind { browser ->
            assertTrue("Service ignored persisted shuffle", browser.shuffleModeEnabled)
            assertEquals(Player.REPEAT_MODE_ALL, browser.repeatMode)
            assertFalse(browser.playWhenReady)
        }
    }

    @Test
    fun defaultAndInvalidRepeatBothStartOff() = modes {
        prefs.edit().remove(shuffle).remove(repeat).apply()
        bind { browser ->
            assertFalse(browser.shuffleModeEnabled)
            assertEquals(Player.REPEAT_MODE_OFF, browser.repeatMode)
            assertFalse(browser.playWhenReady)
        }
        prefs.edit().putInt(repeat, -7).apply()
        bind { browser -> assertEquals(Player.REPEAT_MODE_OFF, browser.repeatMode) }
    }

    @Test
    fun modeChangesSurviveAndroidServiceRecreation() = modes {
        prefs.edit().remove(shuffle).remove(repeat).apply()
        var previous: SessionToken? = null
        bind { browser ->
            previous = browser.connectedToken
            browser.shuffleModeEnabled = true
            browser.repeatMode = Player.REPEAT_MODE_ALL
            withTimeout(4000) {
                while (!prefs.getBoolean(shuffle, false) ||
                    prefs.getInt(repeat, -1) != Player.REPEAT_MODE_ALL) delay(10)
            }
        }
        bind { browser ->
            assertNotNull(previous)
            assertNotEquals("Expected a newly published session", previous, browser.connectedToken)
            assertTrue(browser.shuffleModeEnabled)
            assertEquals(Player.REPEAT_MODE_ALL, browser.repeatMode)
            assertFalse(browser.playWhenReady)
        }
    }

    @Test
    fun phoneAdoptsLiveModesEvenWhenStorageIsStaleAndEditsReachOtherBrowser() = modes {
        prefs.edit().remove(shuffle).remove(repeat).apply()
        bind { browser ->
            browser.shuffleModeEnabled = true
            browser.repeatMode = Player.REPEAT_MODE_ONE
            withTimeout(4000) {
                while (!prefs.getBoolean(shuffle, false) ||
                    prefs.getInt(repeat, -1) != Player.REPEAT_MODE_ONE) delay(10)
            }
            // Simulate an outdated saved snapshot. Attaching a phone must not replay it.
            prefs.edit().putBoolean(shuffle, false).putInt(repeat, Player.REPEAT_MODE_OFF).apply()
            val store = ViewModelStore()
            try {
                val factory = ViewModelProvider.AndroidViewModelFactory(context.applicationContext as Application)
                val phone = ViewModelProvider(store, factory)[PlaybackViewModel::class.java]
                withTimeout(5000) { while (!phone.uiState.value.isConnected) delay(10) }
                assertTrue(phone.uiState.value.isShuffleEnabled)
                assertEquals(Player.REPEAT_MODE_ONE, phone.uiState.value.repeatMode)
                assertTrue(browser.shuffleModeEnabled)
                assertEquals(Player.REPEAT_MODE_ONE, browser.repeatMode)
                assertEquals(Player.REPEAT_MODE_OFF, prefs.getInt(repeat, -1))
                phone.setShuffleEnabled(false)
                phone.setRepeatMode(Player.REPEAT_MODE_ALL)
                withTimeout(4000) {
                    while (browser.shuffleModeEnabled || browser.repeatMode != Player.REPEAT_MODE_ALL ||
                        prefs.getInt(repeat, -1) != Player.REPEAT_MODE_ALL) delay(10)
                }
                assertFalse(browser.playWhenReady)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun independentBrowserChangesPersistWithoutPhone() = modes {
        prefs.edit().remove(shuffle).remove(repeat).apply()
        bind { browser ->
            browser.shuffleModeEnabled = true
            browser.repeatMode = Player.REPEAT_MODE_ONE
            withTimeout(2000) {
                while (!prefs.getBoolean(shuffle, false) ||
                    prefs.getInt(repeat, -1) != Player.REPEAT_MODE_ONE) delay(10)
            }
            assertFalse(browser.playWhenReady)
        }
    }
}
