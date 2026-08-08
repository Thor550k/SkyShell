package com.sky.skyshell.playback

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.id3.AbstractID3v2Frame
import org.jaudiotagger.tag.id3.framebody.FrameBodyTXXX
import java.io.File
import java.util.Locale

data class ReplayGainValues(
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null
)

class ReplayGainRepository(
    context: Context
) {
    private val appContext =
        context.applicationContext

    private val cachePreferences =
        appContext.getSharedPreferences(
            CACHE_PREFERENCES,
            Context.MODE_PRIVATE
        )

    private val scanLock =
        Any()

    private val tempDirectory =
        File(
            appContext.cacheDir,
            TEMP_DIRECTORY_NAME
        )

    fun getReplayGain(
        mediaId: String,
        contentUri: Uri
    ): ReplayGainValues {
        val mediaInfo =
            readMediaInfo(
                contentUri
            )

        synchronized(scanLock) {
            readCached(
                mediaId =
                    mediaId,
                modifiedSeconds =
                    mediaInfo.modifiedSeconds
            )?.let {
                return it
            }

            val values =
                readFromMedia(
                    contentUri =
                        contentUri,
                    mediaInfo =
                        mediaInfo
                )

            writeCached(
                mediaId =
                    mediaId,
                modifiedSeconds =
                    mediaInfo.modifiedSeconds,
                values =
                    values
            )

            return values
        }
    }

    private fun readMediaInfo(
        contentUri: Uri
    ): MediaFileInfo {
        var dataPath =
            ""

        var displayName =
            ""

        var modifiedSeconds =
            0L

        @Suppress("DEPRECATION")
        val projection =
            arrayOf(
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATE_MODIFIED
            )

        runCatching {
            appContext.contentResolver.query(
                contentUri,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    return@use
                }

                @Suppress("DEPRECATION")
                val dataColumn =
                    cursor.getColumnIndex(
                        MediaStore.Audio.Media.DATA
                    )

                val displayNameColumn =
                    cursor.getColumnIndex(
                        MediaStore.Audio.Media.DISPLAY_NAME
                    )

                val modifiedColumn =
                    cursor.getColumnIndex(
                        MediaStore.Audio.Media.DATE_MODIFIED
                    )

                if (dataColumn >= 0) {
                    dataPath =
                        cursor.getString(
                            dataColumn
                        )
                            .orEmpty()
                }

                if (displayNameColumn >= 0) {
                    displayName =
                        cursor.getString(
                            displayNameColumn
                        )
                            .orEmpty()
                }

                if (modifiedColumn >= 0) {
                    modifiedSeconds =
                        cursor.getLong(
                            modifiedColumn
                        )
                }
            }
        }

        val directFile =
            dataPath
                .takeIf {
                    it.isNotBlank()
                }
                ?.let {
                    File(it)
                }
                ?.takeIf {
                    it.isFile &&
                            it.canRead()
                }

        return MediaFileInfo(
            directFile =
                directFile,
            displayName =
                displayName,
            modifiedSeconds =
                modifiedSeconds
        )
    }

    private fun readFromMedia(
        contentUri: Uri,
        mediaInfo: MediaFileInfo
    ): ReplayGainValues {
        mediaInfo.directFile
            ?.let { directFile ->
                return readReplayGain(
                    directFile
                )
            }

        if (
            !tempDirectory.exists() &&
            !tempDirectory.mkdirs()
        ) {
            return ReplayGainValues()
        }

        val suffix =
            chooseTemporarySuffix(
                contentUri =
                    contentUri,
                displayName =
                    mediaInfo.displayName
            )

        val temporaryFile =
            runCatching {
                File.createTempFile(
                    TEMP_FILE_PREFIX,
                    suffix,
                    tempDirectory
                )
            }.getOrNull()
                ?: return ReplayGainValues()

        return try {
            val copied =
                runCatching {
                    appContext
                        .contentResolver
                        .openInputStream(
                            contentUri
                        )
                        ?.use { input ->
                            temporaryFile
                                .outputStream()
                                .buffered()
                                .use { output ->
                                    input.copyTo(
                                        output
                                    )
                                }

                            true
                        }
                        ?: false
                }.getOrDefault(
                    false
                )

            if (!copied) {
                ReplayGainValues()
            } else {
                readReplayGain(
                    temporaryFile
                )
            }
        } finally {
            runCatching {
                temporaryFile.delete()
            }
        }
    }

    private fun readReplayGain(
        audioFile: File
    ): ReplayGainValues {
        return try {
            val tag =
                AudioFileIO
                    .read(
                        audioFile
                    )
                    .tag
                    ?: return ReplayGainValues()

            val id3Values =
                readId3ReplayGainValues(
                    tag
                )

            ReplayGainValues(
                trackGainDb =
                    parseReplayGainDb(
                        id3Values[
                            REPLAYGAIN_TRACK_GAIN
                        ]
                            ?: readFirstTagValue(
                                tag =
                                    tag,
                                keys =
                                    REPLAYGAIN_TRACK_GAIN_KEYS
                            )
                    ),
                albumGainDb =
                    parseReplayGainDb(
                        id3Values[
                            REPLAYGAIN_ALBUM_GAIN
                        ]
                            ?: readFirstTagValue(
                                tag =
                                    tag,
                                keys =
                                    REPLAYGAIN_ALBUM_GAIN_KEYS
                            )
                    ),
                trackPeak =
                    parseReplayGainPeak(
                        id3Values[
                            REPLAYGAIN_TRACK_PEAK
                        ]
                            ?: readFirstTagValue(
                                tag =
                                    tag,
                                keys =
                                    REPLAYGAIN_TRACK_PEAK_KEYS
                            )
                    ),
                albumPeak =
                    parseReplayGainPeak(
                        id3Values[
                            REPLAYGAIN_ALBUM_PEAK
                        ]
                            ?: readFirstTagValue(
                                tag =
                                    tag,
                                keys =
                                    REPLAYGAIN_ALBUM_PEAK_KEYS
                            )
                    )
            )
        } catch (_: Exception) {
            ReplayGainValues()
        } catch (_: LinkageError) {
            ReplayGainValues()
        }
    }

    private fun readId3ReplayGainValues(
        tag: Tag
    ): Map<String, String> {
        val values =
            mutableMapOf<String, String>()

        val fields =
            runCatching {
                tag.getFields(
                    ID3_USER_DEFINED_TEXT_FRAME
                )
            }.getOrNull()
                ?: return values

        for (field in fields) {
            val frame =
                field as? AbstractID3v2Frame
                    ?: continue

            val body =
                frame.body as? FrameBodyTXXX
                    ?: continue

            val key =
                body.description
                    .trim()
                    .uppercase(
                        Locale.ROOT
                    )

            if (
                key !in
                REPLAYGAIN_FIELD_NAMES
            ) {
                continue
            }

            val value =
                body.textWithoutTrailingNulls
                    .trim()

            if (value.isNotBlank()) {
                values[key] =
                    value

                if (
                    values.size ==
                    REPLAYGAIN_FIELD_NAMES.size
                ) {
                    break
                }
            }
        }

        return values
    }

    private fun readFirstTagValue(
        tag: Tag,
        keys: List<String>
    ): String? {
        keys.forEach { key ->
            val value =
                runCatching {
                    tag.getFirst(
                        key
                    )
                }
                    .getOrNull()
                    ?.trim()
                    .orEmpty()

            if (value.isNotBlank()) {
                return value
            }
        }

        return null
    }

    private fun parseReplayGainDb(
        value: String?
    ): Float? {
        val normalized =
            value
                ?.trim()
                ?.replace(
                    "dB",
                    "",
                    ignoreCase =
                        true
                )
                ?.trim()
                .orEmpty()

        return normalized
            .toFloatOrNull()
            ?.takeIf {
                it.isFinite()
            }
    }

    private fun parseReplayGainPeak(
        value: String?
    ): Float? {
        return value
            ?.trim()
            ?.toFloatOrNull()
            ?.takeIf {
                it.isFinite() &&
                        it >= 0f
            }
    }

    private fun chooseTemporarySuffix(
        contentUri: Uri,
        displayName: String
    ): String {
        val extension =
            displayName
                .substringAfterLast(
                    '.',
                    ""
                )
                .trim()
                .lowercase(
                    Locale.ROOT
                )
                .takeIf {
                    SAFE_EXTENSION_REGEX
                        .matches(
                            it
                        )
                }

        if (extension != null) {
            return ".$extension"
        }

        return when (
            appContext
                .contentResolver
                .getType(
                    contentUri
                )
                ?.lowercase(
                    Locale.ROOT
                )
        ) {
            "audio/mpeg",
            "audio/mp3" ->
                ".mp3"

            "audio/flac",
            "audio/x-flac" ->
                ".flac"

            "audio/mp4",
            "audio/m4a",
            "audio/x-m4a" ->
                ".m4a"

            "audio/ogg",
            "application/ogg" ->
                ".ogg"

            "audio/wav",
            "audio/x-wav",
            "audio/wave" ->
                ".wav"

            else ->
                ".audio"
        }
    }

    private fun readCached(
        mediaId: String,
        modifiedSeconds: Long
    ): ReplayGainValues? {
        val prefix =
            cachePrefix(
                mediaId
            )

        if (
            !cachePreferences.getBoolean(
                "${prefix}scanned",
                false
            )
        ) {
            return null
        }

        val cachedModifiedSeconds =
            cachePreferences.getLong(
                "${prefix}modified",
                Long.MIN_VALUE
            )

        if (
            modifiedSeconds > 0L &&
            cachedModifiedSeconds !=
            modifiedSeconds
        ) {
            return null
        }

        return ReplayGainValues(
            trackGainDb =
                cachedFloat(
                    "${prefix}track_gain"
                ),
            albumGainDb =
                cachedFloat(
                    "${prefix}album_gain"
                ),
            trackPeak =
                cachedFloat(
                    "${prefix}track_peak"
                ),
            albumPeak =
                cachedFloat(
                    "${prefix}album_peak"
                )
        )
    }

    private fun writeCached(
        mediaId: String,
        modifiedSeconds: Long,
        values: ReplayGainValues
    ) {
        val prefix =
            cachePrefix(
                mediaId
            )

        val editor =
            cachePreferences
                .edit()
                .putBoolean(
                    "${prefix}scanned",
                    true
                )
                .putLong(
                    "${prefix}modified",
                    modifiedSeconds
                )

        putNullableFloat(
            editor =
                editor,
            key =
                "${prefix}track_gain",
            value =
                values.trackGainDb
        )

        putNullableFloat(
            editor =
                editor,
            key =
                "${prefix}album_gain",
            value =
                values.albumGainDb
        )

        putNullableFloat(
            editor =
                editor,
            key =
                "${prefix}track_peak",
            value =
                values.trackPeak
        )

        putNullableFloat(
            editor =
                editor,
            key =
                "${prefix}album_peak",
            value =
                values.albumPeak
        )

        editor.apply()
    }

    private fun cachedFloat(
        key: String
    ): Float? {
        if (
            !cachePreferences.contains(
                key
            )
        ) {
            return null
        }

        return cachePreferences
            .getFloat(
                key,
                0f
            )
            .takeIf {
                it.isFinite()
            }
    }

    private fun putNullableFloat(
        editor:
        android.content.SharedPreferences.Editor,
        key: String,
        value: Float?
    ) {
        if (
            value != null &&
            value.isFinite()
        ) {
            editor.putFloat(
                key,
                value
            )
        } else {
            editor.remove(
                key
            )
        }
    }

    private fun cachePrefix(
        mediaId: String
    ): String {
        return mediaId
            .ifBlank {
                "unknown"
            }
            .replace(
                CACHE_PREFIX_SANITIZER,
                "_"
            ) +
                "."
    }

    private data class MediaFileInfo(
        val directFile: File?,
        val displayName: String,
        val modifiedSeconds: Long
    )

    private companion object {
        const val CACHE_PREFERENCES =
            "skyshell_replaygain_cache_v1"

        const val TEMP_DIRECTORY_NAME =
            "replaygain_scan"

        const val TEMP_FILE_PREFIX =
            "skyshell_rg_"

        const val ID3_USER_DEFINED_TEXT_FRAME =
            "TXXX"

        const val REPLAYGAIN_TRACK_GAIN =
            "REPLAYGAIN_TRACK_GAIN"

        const val REPLAYGAIN_ALBUM_GAIN =
            "REPLAYGAIN_ALBUM_GAIN"

        const val REPLAYGAIN_TRACK_PEAK =
            "REPLAYGAIN_TRACK_PEAK"

        const val REPLAYGAIN_ALBUM_PEAK =
            "REPLAYGAIN_ALBUM_PEAK"

        val SAFE_EXTENSION_REGEX =
            Regex(
                "[a-z0-9]{1,8}"
            )

        val CACHE_PREFIX_SANITIZER =
            Regex(
                "[^A-Za-z0-9_.-]"
            )

        val REPLAYGAIN_TRACK_GAIN_KEYS =
            replayGainKeysFor(
                REPLAYGAIN_TRACK_GAIN
            )

        val REPLAYGAIN_ALBUM_GAIN_KEYS =
            replayGainKeysFor(
                REPLAYGAIN_ALBUM_GAIN
            )

        val REPLAYGAIN_TRACK_PEAK_KEYS =
            replayGainKeysFor(
                REPLAYGAIN_TRACK_PEAK
            )

        val REPLAYGAIN_ALBUM_PEAK_KEYS =
            replayGainKeysFor(
                REPLAYGAIN_ALBUM_PEAK
            )

        val REPLAYGAIN_FIELD_NAMES =
            setOf(
                REPLAYGAIN_TRACK_GAIN,
                REPLAYGAIN_ALBUM_GAIN,
                REPLAYGAIN_TRACK_PEAK,
                REPLAYGAIN_ALBUM_PEAK
            )

        private fun replayGainKeysFor(
            key: String
        ): List<String> {
            val lowerCaseKey =
                key.lowercase(
                    Locale.ROOT
                )

            return listOf(
                key,
                lowerCaseKey,
                "----:com.apple.iTunes:$key",
                "----:com.apple.iTunes:$lowerCaseKey"
            )
        }
    }
}