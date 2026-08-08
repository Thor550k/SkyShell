package com.sky.skyshell.library

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SkyLibraryLoader(
    context: Context
) {
    private val appContext =
        context.applicationContext

    suspend fun scanMediaItems(): List<MediaItem> {
        val songs =
            withContext(Dispatchers.IO) {
                MusicScanner(appContext)
                    .scanSongs()
            }

        return withContext(
            Dispatchers.Default
        ) {
            songs.map { song ->
                song.toMediaItem()
            }
        }
    }

    suspend fun loadInto(
        controller: MediaController
    ): Int {
        val mediaItems =
            scanMediaItems()

        if (mediaItems.isEmpty()) {
            return 0
        }

        controller.setMediaItems(
            mediaItems,
            0,
            0L
        )

        controller.prepare()

        return mediaItems.size
    }
}
