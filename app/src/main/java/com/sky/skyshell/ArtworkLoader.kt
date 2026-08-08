package com.sky.skyshell.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkCacheStats(
    val itemCount: Int,
    val currentSizeKilobytes: Int,
    val maxSizeKilobytes: Int
)

class ArtworkLoader(
    context: Context
) {
    private val appContext =
        context.applicationContext

    private val bitmapCache =
        object : LruCache<String, Bitmap>(
            calculateCacheSizeKilobytes()
        ) {
            override fun sizeOf(
                key: String,
                value: Bitmap
            ): Int {
                return value.byteCount / 1024
            }
        }

    suspend fun load(
        artworkUri: Uri?
    ): Bitmap? {
        if (artworkUri == null) {
            return null
        }

        val cacheKey =
            artworkUri.toString()

        bitmapCache.get(cacheKey)?.let {
            return it
        }

        val bitmap =
            withContext(Dispatchers.IO) {
                loadBitmapFromUri(
                    artworkUri
                )
            }

        if (bitmap != null) {
            bitmapCache.put(
                cacheKey,
                bitmap
            )
        }

        return bitmap
    }

    fun cacheStats(): ArtworkCacheStats {
        return ArtworkCacheStats(
            itemCount =
                bitmapCache.snapshot().size,
            currentSizeKilobytes =
                bitmapCache.size(),
            maxSizeKilobytes =
                bitmapCache.maxSize()
        )
    }

    fun clear() {
        bitmapCache.evictAll()
    }

    private fun loadBitmapFromUri(
        artworkUri: Uri
    ): Bitmap? {
        return runCatching {
            if (
                Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.Q
            ) {
                appContext
                    .contentResolver
                    .loadThumbnail(
                        artworkUri,
                        Size(768, 768),
                        null
                    )
            } else {
                appContext
                    .contentResolver
                    .openInputStream(
                        artworkUri
                    )
                    ?.use { inputStream ->
                        BitmapFactory.decodeStream(
                            inputStream
                        )
                    }
            }
        }.getOrNull()
    }

    private fun calculateCacheSizeKilobytes(): Int {
        val availableMemoryKilobytes =
            Runtime.getRuntime()
                .maxMemory()
                .div(1024L)

        return (
                availableMemoryKilobytes / 16L
                )
            .coerceIn(
                8L * 1024L,
                32L * 1024L
            )
            .toInt()
    }
}