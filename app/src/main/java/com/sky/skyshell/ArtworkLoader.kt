package com.sky.skyshell.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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

    private val loadLocks =
        ConcurrentHashMap<String, Mutex>()

    private val bitmapCache =
        object : LruCache<String, Bitmap>(
            calculateCacheSizeKilobytes()
        ) {
            override fun sizeOf(
                key: String,
                value: Bitmap
            ): Int {
                return (
                        value.allocationByteCount /
                                1024
                        )
                    .coerceAtLeast(1)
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

        bitmapCache.get(
            cacheKey
        )?.let { cachedBitmap ->
            return cachedBitmap
        }

        val loadLock =
            loadLocks.getOrPut(
                cacheKey
            ) {
                Mutex()
            }

        return try {
            loadLock.withLock {
                bitmapCache.get(
                    cacheKey
                )?.let { cachedBitmap ->
                    return@withLock cachedBitmap
                }

                val bitmap =
                    withContext(
                        Dispatchers.IO
                    ) {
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

                bitmap
            }
        } finally {
            loadLocks.remove(
                cacheKey,
                loadLock
            )
        }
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
            val decodedBitmap =
                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.Q
                ) {
                    appContext
                        .contentResolver
                        .loadThumbnail(
                            artworkUri,
                            Size(
                                ARTWORK_TARGET_SIZE_PX,
                                ARTWORK_TARGET_SIZE_PX
                            ),
                            null
                        )
                } else {
                    loadLegacyBitmap(
                        artworkUri
                    )
                }

            decodedBitmap
                ?.let { bitmap ->
                    scaleBitmapToTarget(
                        bitmap
                    )
                }
        }.getOrNull()
    }

    private fun loadLegacyBitmap(
        artworkUri: Uri
    ): Bitmap? {
        val boundsOptions =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

        appContext
            .contentResolver
            .openInputStream(
                artworkUri
            )
            ?.use { inputStream ->
                BitmapFactory.decodeStream(
                    inputStream,
                    null,
                    boundsOptions
                )
            }

        val sourceWidth =
            boundsOptions.outWidth

        val sourceHeight =
            boundsOptions.outHeight

        val decodeOptions =
            BitmapFactory.Options().apply {
                inSampleSize =
                    calculateLegacySampleSize(
                        width = sourceWidth,
                        height = sourceHeight
                    )
            }

        return appContext
            .contentResolver
            .openInputStream(
                artworkUri
            )
            ?.use { inputStream ->
                BitmapFactory.decodeStream(
                    inputStream,
                    null,
                    decodeOptions
                )
            }
    }

    private fun calculateLegacySampleSize(
        width: Int,
        height: Int
    ): Int {
        val largestDimension =
            maxOf(
                width,
                height
            )

        if (
            largestDimension <=
            ARTWORK_TARGET_SIZE_PX
        ) {
            return 1
        }

        var sampleSize =
            1

        while (
            largestDimension /
            (sampleSize * 2) >=
            ARTWORK_TARGET_SIZE_PX
        ) {
            sampleSize *=
                2
        }

        return sampleSize
    }

    private fun scaleBitmapToTarget(
        bitmap: Bitmap
    ): Bitmap {
        val largestDimension =
            maxOf(
                bitmap.width,
                bitmap.height
            )

        if (
            largestDimension <=
            ARTWORK_TARGET_SIZE_PX
        ) {
            return bitmap
        }

        val scale =
            ARTWORK_TARGET_SIZE_PX
                .toFloat() /
                    largestDimension
                        .toFloat()

        val targetWidth =
            (
                    bitmap.width *
                            scale
                    )
                .roundToInt()
                .coerceAtLeast(1)

        val targetHeight =
            (
                    bitmap.height *
                            scale
                    )
                .roundToInt()
                .coerceAtLeast(1)

        val scaledBitmap =
            Bitmap.createScaledBitmap(
                bitmap,
                targetWidth,
                targetHeight,
                true
            )

        if (
            scaledBitmap !==
            bitmap
        ) {
            bitmap.recycle()
        }

        return scaledBitmap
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

    private companion object {
        const val ARTWORK_TARGET_SIZE_PX =
            768
    }
}