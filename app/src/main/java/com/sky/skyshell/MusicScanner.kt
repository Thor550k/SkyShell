package com.sky.skyshell.library

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.sky.skyshell.model.Song
import java.util.Locale

private val BlockedPathTerms =
    arrayOf(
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

private val BlockedNamePrefixes =
    arrayOf(
        "voicemail",
        "voice mail",
        "voice message",
        "voice memo",
        "call recording",
        "call_recording",
        "recording_",
        "recording "
    )

class MusicScanner(
    context: Context
) {
    private val appContext =
        context.applicationContext

    fun scanSongs(): List<Song> {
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
                add(MediaStore.Audio.Media.SIZE)
                add(MediaStore.Audio.Media.DATE_ADDED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    add(MediaStore.Audio.Media.ALBUM_ARTIST)
                }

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

        return appContext.contentResolver
            .query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )
            ?.use { cursor ->
                val songs =
                    ArrayList<Song>(
                        cursor.count
                            .coerceAtLeast(0)
                    )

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

                val sizeColumn = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val addedColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val albumArtistColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST) else -1
                fun nonNegative(index: Int) = if (index < 0 || cursor.isNull(index)) 0L
                    else cursor.getLong(index).coerceAtLeast(0)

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

                    val duration = if (cursor.isNull(durationColumn)) 0L
                        else cursor.getLong(durationColumn).coerceAtLeast(0L)

                    val displayName =
                        if (displayNameColumn >= 0) {
                            cursor.getString(
                                displayNameColumn
                            ).orEmpty()
                        } else {
                            ""
                        }

                    val storagePath =
                        if (pathColumn >= 0) {
                            cursor.getString(
                                pathColumn
                            ).orEmpty()
                        } else {
                            ""
                        }

                    if (
                        shouldExcludeAudio(
                            title = title,
                            displayName = displayName,
                            storagePath = storagePath
                        )
                    ) {
                        continue
                    }

                    val songUri =
                        ContentUris.withAppendedId(
                            collection,
                            id
                        )

                    val albumArtUri =
                        ContentUris.withAppendedId(
                            MediaStore.Audio.Albums
                                .EXTERNAL_CONTENT_URI,
                            albumId
                        )

                    songs.add(
                        Song(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = duration,
                            contentUri = songUri,
                            albumArtUri = albumArtUri,
                            albumArtist = if (albumArtistColumn >= 0) cursor.getString(albumArtistColumn) else null,
                            sizeBytes = nonNegative(sizeColumn),
                            addedSeconds = nonNegative(addedColumn)
                        )
                    )
                }

                songs
            }
            ?: throw java.io.IOException("MediaStore did not return a music library cursor.")
    }

    private fun shouldExcludeAudio(
        title: String,
        displayName: String,
        storagePath: String
    ): Boolean {
        if (storagePath.isNotBlank()) {
            val normalizedPath =
                storagePath
                    .replace(
                        '\\',
                        '/'
                    )
                    .lowercase(
                        Locale.ROOT
                    )

            if (
                BlockedPathTerms.any { term ->
                    normalizedPath.contains(
                        term
                    )
                }
            ) {
                return true
            }
        }

        val normalizedTitle =
            title
                .trim()
                .lowercase(
                    Locale.ROOT
                )

        val normalizedName =
            displayName
                .trim()
                .lowercase(
                    Locale.ROOT
                )

        return BlockedNamePrefixes.any { prefix ->
            normalizedTitle.startsWith(
                prefix
            ) ||
                    normalizedName.startsWith(
                        prefix
                    )
        }
    }
}
