package com.sky.skyshell.playback

import android.system.ErrnoException
import android.system.OsConstants
import androidx.media3.common.PlaybackException
import java.io.FileNotFoundException
import java.net.SocketTimeoutException

internal enum class PrimaryFailure(val message: String) {
    MISSING("Recording unavailable. Rescan the music library."),
    FORMAT("This recording is damaged or uses an unsupported format."),
    PERMISSION("Check SkyShell’s permission to access music and audio."),
    TRANSIENT("Reading this recording timed out or the source was busy. Try Play again."),
    INACCESSIBLE("SkyShell could not read this recording. Check the storage device."),
    DECODER("Audio decoding failed. Try Play again or choose another recording."),
    UNKNOWN("Playback stopped. Try Play again or choose another recording.")
}

// FileDataSource and ContentDataSource wrap their causes differently. In particular,
// a denied open may look like a missing file. Never skip on a known access denial.
internal fun classifyPrimaryFailure(code: Int, cause: Throwable?): PrimaryFailure {
    if (code == PlaybackException.ERROR_CODE_IO_NO_PERMISSION) return PrimaryFailure.PERMISSION
    var missing = false
    var temporary = false
    var nested = cause
    var depth = 0
    while (nested != null && depth++ < 12) {
        when (nested) {
            is SecurityException -> return PrimaryFailure.PERMISSION
            is ErrnoException -> when (nested.errno) {
                OsConstants.EACCES, OsConstants.EPERM -> return PrimaryFailure.PERMISSION
                OsConstants.ETIMEDOUT, OsConstants.EAGAIN -> temporary = true
                OsConstants.ENOENT -> missing = true
                else -> return PrimaryFailure.INACCESSIBLE
            }
            is SocketTimeoutException -> temporary = true
            is FileNotFoundException -> missing = true
        }
        nested = nested.cause
    }
    return when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PrimaryFailure.TRANSIENT
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> when {
            temporary -> PrimaryFailure.TRANSIENT
            missing || code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PrimaryFailure.MISSING
            else -> PrimaryFailure.INACCESSIBLE
        }
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> PrimaryFailure.FORMAT
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED -> PrimaryFailure.DECODER
        else -> PrimaryFailure.UNKNOWN
    }
}

internal enum class RecoveryAction { STOP, RETRY, ADVANCE }

/** Occurrences, not titles or media IDs, count toward the limit. */
internal class PrimaryRecoveryPolicy {
    private val failed = mutableSetOf<Any>()
    private var retried: Any? = null

    fun reset() {
        failed.clear()
        retried = null
    }

    fun played(uid: Any, progressMs: Long, completed: Boolean) {
        // READY, buffering and a seek alone are not evidence of successful audio.
        if (progressMs >= 1_000 || (completed && progressMs > 0)) {
            failed.clear()
            if (retried != uid) retried = null
        }
    }

    fun canAdvanceTo(uid: Any): Boolean = uid !in failed && failed.size < 3

    fun decide(
        uid: Any,
        failure: PrimaryFailure,
        authorized: Boolean,
        automatic: Boolean,
        repeatOne: Boolean
    ): RecoveryAction {
        if (!authorized || repeatOne || !canAdvanceTo(uid)) return RecoveryAction.STOP
        if (failure == PrimaryFailure.TRANSIENT && retried != uid) {
            retried = uid
            return RecoveryAction.RETRY
        }
        if (!automatic || (failure != PrimaryFailure.MISSING && failure != PrimaryFailure.FORMAT)) {
            return RecoveryAction.STOP
        }
        failed.add(uid)
        return if (failed.size < 3) RecoveryAction.ADVANCE else RecoveryAction.STOP
    }
}
