package com.sky.skyshell.playback

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException

class PrimaryRecoveryPolicyTest {
    private val policy = PrimaryRecoveryPolicy()

    private fun failure(
        uid: Any,
        category: PrimaryFailure = PrimaryFailure.MISSING,
        authorized: Boolean = true,
        automatic: Boolean = true,
        repeatOne: Boolean = false
    ) = policy.decide(uid, category, authorized, automatic, repeatOne)

    @Test
    fun deniedAccessOverridesMissingAndTimeoutWrappers() {
        val denied = FileNotFoundException().apply { initCause(SecurityException()) }
        for (code in listOf(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED)) {
            assertEquals(PrimaryFailure.PERMISSION, classifyPrimaryFailure(code, IOException(denied)))
        }
        assertEquals(PrimaryFailure.PERMISSION,
            classifyPrimaryFailure(PlaybackException.ERROR_CODE_IO_NO_PERMISSION, null))
    }

    @Test
    fun onlyPositiveEvidenceOfTemporarySourceFailurePermitsRetry() {
        val io = PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        assertEquals(PrimaryFailure.INACCESSIBLE, classifyPrimaryFailure(io, IOException()))
        assertEquals(PrimaryFailure.TRANSIENT, classifyPrimaryFailure(io, IOException(SocketTimeoutException())))
        assertEquals(PrimaryFailure.MISSING, classifyPrimaryFailure(io, FileNotFoundException()))
        assertEquals(PrimaryFailure.UNKNOWN, classifyPrimaryFailure(PlaybackException.ERROR_CODE_TIMEOUT, null))
        assertEquals(PrimaryFailure.UNKNOWN, classifyPrimaryFailure(999999, null))
    }

    @Test
    fun decoderAndUnsupportedFormatHaveDifferentRemedies() {
        for (code in listOf(PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED)) {
            assertEquals(PrimaryFailure.DECODER, classifyPrimaryFailure(code, null))
        }
        for (code in listOf(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)) {
            assertEquals(PrimaryFailure.FORMAT, classifyPrimaryFailure(code, null))
        }
    }

    @Test
    fun repeatOneAndRevokedAuthorizationAlwaysStop() {
        for (category in PrimaryFailure.entries) {
            assertEquals(RecoveryAction.STOP, failure(1, category, authorized = false))
            assertEquals(RecoveryAction.STOP, failure(1, category, repeatOne = true))
        }
    }

    @Test
    fun explicitOpenNeverAdvancesAndUnknownOrPermissionErrorsStop() {
        for (category in PrimaryFailure.entries - PrimaryFailure.TRANSIENT) {
            assertEquals(RecoveryAction.STOP, failure(1, category, automatic = false))
        }
        for (category in listOf(PrimaryFailure.UNKNOWN, PrimaryFailure.PERMISSION,
            PrimaryFailure.INACCESSIBLE, PrimaryFailure.DECODER)) {
            assertEquals(RecoveryAction.STOP, failure(1, category))
        }
    }

    @Test
    fun oneRetryPerOccurrenceEvenAfterProgress() {
        assertEquals(RecoveryAction.RETRY, failure("a", PrimaryFailure.TRANSIENT))
        policy.played("a", 1500, completed = false)
        assertEquals(RecoveryAction.STOP, failure("a", PrimaryFailure.TRANSIENT))
        assertEquals(RecoveryAction.RETRY, failure("b", PrimaryFailure.TRANSIENT))
        assertEquals(RecoveryAction.STOP, failure("b", PrimaryFailure.TRANSIENT))
    }

    @Test
    fun repeatAllCannotWrapBackIntoFailedOccurrence() {
        assertEquals(RecoveryAction.ADVANCE, failure(1))
        assertFalse(policy.canAdvanceTo(1))
        assertTrue(policy.canAdvanceTo(2))
        assertEquals(RecoveryAction.STOP, failure(1))
    }

    @Test
    fun threeDistinctWindowsStopEvenWithBriefReadyOrPlayingSignals() {
        assertEquals(RecoveryAction.ADVANCE, failure(1))
        policy.played(2, 0, completed = true)
        assertEquals(RecoveryAction.ADVANCE, failure(2, PrimaryFailure.FORMAT))
        policy.played(3, 999, completed = false)
        assertEquals(RecoveryAction.STOP, failure(3))
        assertEquals(RecoveryAction.STOP, failure(4, PrimaryFailure.TRANSIENT))
    }

    @Test
    fun sustainedPlaybackOrCompletionOfAShortTrackClearsFailureStreak() {
        for (completed in listOf(false, true)) {
            assertEquals(RecoveryAction.ADVANCE, failure(1))
            assertEquals(RecoveryAction.ADVANCE, failure(2))
            policy.played(3, if (completed) 200 else 1000, completed)
            assertEquals(RecoveryAction.ADVANCE, failure(4))
            assertTrue(policy.canAdvanceTo(1))
            policy.reset()
        }
    }
}
