package com.sky.skyshell.library

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.sky.skyshell.model.Song

class MusicScanner(
    private val context: Context
) {

    fun scanSongs(): List<Song> {
        val songs =
            mutableListOf<Song>()

        val collection =
            MediaStore.Audio.Media
                .EXTERNAL_CONTENT_URI

        val projection =
            buildList {
                add(
                    MediaStore.Audio.Media._ID
                )
                add(
                    MediaStore.Audio.Media.TITLE
                )
                add(
                    MediaStore.Audio.Media.ARTIST
                )
                add(
                    MediaStore.Audio.Media.ALBUM
                )
                add(
                    MediaStore.Audio.Media.ALBUM_ID
                )
                add(
                    MediaStore.Audio.Media.DURATION
                )
                add(
                    MediaStore.Audio.Media.DISPLAY_NAME
                )
                add(
                    MediaStore.Audio.Media.IS_RINGTONE
                )
                add(
                    MediaStore.Audio.Media.IS_NOTIFICATION
                )
                add(
                    MediaStore.Audio.Media.IS_ALARM
                )
                add(
                    MediaStore.Audio.Media.IS_PODCAST
                )

                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.Q
                ) {
                    add(
                        MediaStore.Audio.Media.RELATIVE_PATH
                    )
                } else {
                    @Suppress("DEPRECATION")
                    add(
                        MediaStore.Audio.Media.DATA
                    )
                }
            }.toTypedArray()

        val selection =
            buildString {
                append(
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0"
                )
                append(
                    " AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0"
                )
                append(
                    " AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0"
                )
                append(
                    " AND ${MediaStore.Audio.Media.IS_ALARM} = 0"
                )
                append(
                    " AND ${MediaStore.Audio.Media.IS_PODCAST} = 0"
                )
            }

        val sortOrder =
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->

            val idColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media._ID
                )

            val titleColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.TITLE
                )

            val artistColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ARTIST
                )

            val albumColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ALBUM
                )

            val albumIdColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ALBUM_ID
                )

            val durationColumn =
                cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.DURATION
                )

            val displayNameColumn =
                cursor.getColumnIndex(
                    MediaStore.Audio.Media.DISPLAY_NAME
                )

            val pathColumn =
                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.Q
                ) {
                    cursor.getColumnIndex(
                        MediaStore.Audio.Media.RELATIVE_PATH
                    )
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(
                        MediaStore.Audio.Media.DATA
                    )
                }

            while (cursor.moveToNext()) {
                val id =
                    cursor.getLong(
                        idColumn
                    )

                val title =
                    cursor.getString(
                        titleColumn
                    )
                        ?: "Unknown title"

                val artist =
                    cursor.getString(
                        artistColumn
                    )
                        ?: "Unknown artist"

                val album =
                    cursor.getString(
                        albumColumn
                    )
                        ?: "Unknown album"

                val albumId =
                    cursor.getLong(
                        albumIdColumn
                    )

                val duration =
                    cursor.getLong(
                        durationColumn
                    )

                val displayName =
                    displayNameColumn
                        .takeIf {
                            it >= 0
                        }
                        ?.let { column ->
                            cursor.getString(
                                column
                            )
                        }
                        .orEmpty()

                val storagePath =
                    pathColumn
                        .takeIf {
                            it >= 0
                        }
                        ?.let { column ->
                            cursor.getString(
                                column
                            )
                        }
                        .orEmpty()

                if (
                    shouldExcludeAudio(
                        title =
                            title,
                        displayName =
                            displayName,
                        storagePath =
                            storagePath
                    )
                ) {
                    continue
                }

                val songUri =
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Media
                            .EXTERNAL_CONTENT_URI,
                        id
                    )

                val albumArtUri =
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Albums
                            .EXTERNAL_CONTENT_URI,
                        albumId
                    )

                songs +=
                    Song(
                        id =
                            id,
                        title =
                            title,
                        artist =
                            artist,
                        album =
                            album,
                        durationMs =
                            duration,
                        contentUri =
                            songUri,
                        albumArtUri =
                            albumArtUri
                    )
            }
        }

        return songs
    }

    private fun shouldExcludeAudio(
        title: String,
        displayName: String,
        storagePath: String
    ): Boolean {
        val normalizedTitle =
            title
                .trim()
                .lowercase()

        val normalizedName =
            displayName
                .trim()
                .lowercase()

        val normalizedPath =
            storagePath
                .replace(
                    '\\',
                    '/'
                )
                .lowercase()

        val blockedPathTerms =
            listOf(
                "/voicemail",
                "/voicemails",
                "/voice recorder",
                "/voice recordings",
                "/call recording",
                "/call recordings",
                "/ringtones",
                "/notifications",
                "/alarms"
            )

        if (
            blockedPathTerms.any {
                normalizedPath.contains(
                    it
                )
            }
        ) {
            return true
        }

        val blockedNamePrefixes =
            listOf(
                "voicemail",
                "voice mail",
                "voice message",
                "voice memo",
                "call recording",
                "call_recording",
                "recording_",
                "recording "
            )

        return blockedNamePrefixes.any { prefix ->
            normalizedTitle.startsWith(
                prefix
            ) ||
                    normalizedName.startsWith(
                        prefix
                    )
        }
    }
}