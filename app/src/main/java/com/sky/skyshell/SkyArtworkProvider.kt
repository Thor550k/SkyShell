package com.sky.skyshell.playback

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.Size
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

class SkyArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        return true
    }

    override fun getType(
        uri: Uri
    ): String {
        val context =
            requireNotNull(
                context
            )

        validateArtworkUri(
            context,
            uri
        )

        return JPEG_MIME_TYPE
    }

    override fun openFile(
        uri: Uri,
        mode: String
    ): ParcelFileDescriptor {
        if (
            mode != READ_MODE
        ) {
            throw FileNotFoundException(
                "SkyShell artwork is read-only."
            )
        }

        val context =
            requireNotNull(
                context
            )

        val mediaId =
            validateArtworkUri(
                context,
                uri
            )

        val artworkFile =
            ensureArtworkFile(
                context,
                mediaId
            )

        Log.d(
            ARTWORK_LOG_TAG,
            "Opened mediaId=$mediaId"
        )

        return ParcelFileDescriptor.open(
            artworkFile,
            ParcelFileDescriptor.MODE_READ_ONLY
        )
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val context =
            requireNotNull(
                context
            )

        val mediaId =
            validateArtworkUri(
                context,
                uri
            )

        val artworkFile =
            artworkFile(
                context,
                mediaId
            )

        val requestedColumns =
            projection
                ?: arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    OpenableColumns.SIZE
                )

        val cursor =
            MatrixCursor(
                requestedColumns
            )

        val row =
            cursor.newRow()

        requestedColumns.forEach {
                column ->

            when (column) {
                OpenableColumns.DISPLAY_NAME ->
                    row.add(
                        artworkFile.name
                    )

                OpenableColumns.SIZE ->
                    row.add(
                        if (
                            artworkFile.exists()
                        ) {
                            artworkFile.length()
                        } else {
                            null
                        }
                    )

                else ->
                    row.add(
                        null
                    )
            }
        }

        return cursor
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?
    ): Uri? {
        throw UnsupportedOperationException(
            "SkyShell artwork is read-only."
        )
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        throw UnsupportedOperationException(
            "SkyShell artwork is read-only."
        )
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        throw UnsupportedOperationException(
            "SkyShell artwork is read-only."
        )
    }

    companion object {

        private const val CONTENT_SCHEME =
            "content"

        private const val ARTWORK_PATH =
            "artwork"

        private const val ARTWORK_DIRECTORY =
            "android_auto_artwork"

        private const val JPEG_EXTENSION =
            ".jpg"

        private const val JPEG_MIME_TYPE =
            "image/jpeg"

        private const val READ_MODE =
            "r"

        private const val EXPECTED_PATH_SEGMENT_COUNT =
            2

        private const val FILE_NAME_SEGMENT_INDEX =
            1

        private const val ARTWORK_SIZE_PX =
            320

        private val ARTWORK_THUMBNAIL_SIZE =
            Size(
                ARTWORK_SIZE_PX,
                ARTWORK_SIZE_PX
            )

        private const val ARTWORK_JPEG_QUALITY =
            82

        private const val ARTWORK_LOG_TAG =
            "SkyArtworkProvider"

        private val artworkWriteLock =
            Any()

        /**
         * Lightweight URI creation used by the playback service.
         *
         * This does not decode, resize, compress, or write artwork.
         * The image is generated only if an external client opens it.
         */
        fun artworkUri(
            context: Context,
            mediaId: String
        ): Uri {
            requireValidMediaId(
                mediaId
            )

            return Uri.Builder()
                .scheme(
                    CONTENT_SCHEME
                )
                .authority(
                    artworkAuthority(
                        context
                    )
                )
                .appendPath(
                    ARTWORK_PATH
                )
                .appendPath(
                    artworkFileName(
                        mediaId
                    )
                )
                .build()
        }

        /**
         * Kept for compatibility with the current playback service.
         *
         * The next service revision will stop calling this method and
         * use artworkUri() instead.
         */
        fun cacheArtwork(
            context: Context,
            mediaId: String,
            artworkBytes: ByteArray
        ): Uri? {
            if (
                artworkBytes.isEmpty()
            ) {
                return null
            }

            return runCatching {
                requireValidMediaId(
                    mediaId
                )

                val finalFile =
                    artworkFile(
                        context,
                        mediaId
                    )

                writeArtworkBytes(
                    finalFile,
                    artworkBytes
                )

                artworkUri(
                    context,
                    mediaId
                )
            }.getOrNull()
        }

        fun clearArtworkCache(
            context: Context
        ) {
            synchronized(
                artworkWriteLock
            ) {
                artworkDirectory(
                    context
                )
                    .deleteRecursively()
            }
        }

        private fun ensureArtworkFile(
            context: Context,
            mediaId: String
        ): File {
            val finalFile =
                artworkFile(
                    context,
                    mediaId
                )

            if (
                finalFile.exists() &&
                finalFile.isFile &&
                finalFile.length() > 0L
            ) {
                return finalFile
            }

            synchronized(
                artworkWriteLock
            ) {
                if (
                    finalFile.exists() &&
                    finalFile.isFile &&
                    finalFile.length() > 0L
                ) {
                    return finalFile
                }

                Log.d(
                    ARTWORK_LOG_TAG,
                    "Generating mediaId=$mediaId"
                )

                val artworkBytes =
                    loadArtworkBytes(
                        context,
                        mediaId
                    )
                        ?: throw FileNotFoundException(
                            "Artwork not found for mediaId=$mediaId"
                        )

                writeArtworkBytes(
                    finalFile,
                    artworkBytes
                )

                return finalFile
            }
        }

        private fun loadArtworkBytes(
            context: Context,
            mediaId: String
        ): ByteArray? {
            val numericMediaId =
                mediaId.toLongOrNull()
                    ?: return null

            val songUri =
                ContentUris.withAppendedId(
                    MediaStore.Audio.Media
                        .EXTERNAL_CONTENT_URI,
                    numericMediaId
                )

            val albumId =
                context.contentResolver
                    .query(
                        songUri,
                        arrayOf(
                            MediaStore.Audio.Media
                                .ALBUM_ID
                        ),
                        null,
                        null,
                        null
                    )
                    ?.use { cursor ->
                        if (
                            cursor.moveToFirst()
                        ) {
                            cursor.getLong(
                                cursor.getColumnIndexOrThrow(
                                    MediaStore.Audio.Media
                                        .ALBUM_ID
                                )
                            )
                        } else {
                            null
                        }
                    }

            val albumArtworkUri =
                albumId
                    ?.takeIf {
                        it >= 0L
                    }
                    ?.let { safeAlbumId ->
                        ContentUris.withAppendedId(
                            MediaStore.Audio.Albums
                                .EXTERNAL_CONTENT_URI,
                            safeAlbumId
                        )
                    }

            if (
                Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.Q
            ) {
                val albumThumbnail =
                    albumArtworkUri
                        ?.let { uri ->
                            runCatching {
                                context.contentResolver
                                    .loadThumbnail(
                                        uri,
                                        ARTWORK_THUMBNAIL_SIZE,
                                        null
                                    )
                            }.getOrNull()
                        }

                albumThumbnail
                    ?.toSizedJpegBytes(
                        recycleSource = true
                    )
                    ?.let {
                        return it
                    }

                val songThumbnail =
                    runCatching {
                        context.contentResolver
                            .loadThumbnail(
                                songUri,
                                ARTWORK_THUMBNAIL_SIZE,
                                null
                            )
                    }.getOrNull()

                songThumbnail
                    ?.toSizedJpegBytes(
                        recycleSource = true
                    )
                    ?.let {
                        return it
                    }
            }

            val albumBitmap =
                albumArtworkUri
                    ?.let { uri ->
                        runCatching {
                            decodeSampledBitmap(
                                context =
                                    context,
                                uri =
                                    uri
                            )
                        }.getOrNull()
                    }

            albumBitmap
                ?.toSizedJpegBytes(
                    recycleSource = true
                )
                ?.let {
                    return it
                }

            val retriever =
                MediaMetadataRetriever()

            try {
                retriever.setDataSource(
                    context,
                    songUri
                )

                val embeddedBytes =
                    retriever.embeddedPicture

                if (
                    embeddedBytes != null &&
                    embeddedBytes.isNotEmpty()
                ) {
                    val embeddedBitmap =
                        decodeSampledBitmap(
                            bytes =
                                embeddedBytes
                        )

                    embeddedBitmap
                        ?.toSizedJpegBytes(
                            recycleSource = true
                        )
                        ?.let {
                            return it
                        }
                }
            } catch (
                error: Exception
            ) {
                Log.w(
                    ARTWORK_LOG_TAG,
                    "Embedded artwork failed " +
                            "mediaId=$mediaId",
                    error
                )
            } finally {
                runCatching {
                    retriever.release()
                }
            }

            Log.w(
                ARTWORK_LOG_TAG,
                "No artwork mediaId=$mediaId"
            )

            return null
        }

        private fun decodeSampledBitmap(
            context: Context,
            uri: Uri
        ): Bitmap? {
            val bounds =
                BitmapFactory.Options().apply {
                    inJustDecodeBounds =
                        true
                }

            val boundsRead =
                context.contentResolver
                    .openInputStream(
                        uri
                    )
                    ?.use { input ->
                        BitmapFactory.decodeStream(
                            input,
                            null,
                            bounds
                        )

                        true
                    }
                    ?: false

            if (
                !boundsRead ||
                bounds.outWidth <= 0 ||
                bounds.outHeight <= 0
            ) {
                return null
            }

            val options =
                BitmapFactory.Options().apply {
                    inSampleSize =
                        calculateInSampleSize(
                            width =
                                bounds.outWidth,
                            height =
                                bounds.outHeight
                        )
                }

            return context.contentResolver
                .openInputStream(
                    uri
                )
                ?.use { input ->
                    BitmapFactory.decodeStream(
                        input,
                        null,
                        options
                    )
                }
        }

        private fun decodeSampledBitmap(
            bytes: ByteArray
        ): Bitmap? {
            val bounds =
                BitmapFactory.Options().apply {
                    inJustDecodeBounds =
                        true
                }

            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                bounds
            )

            if (
                bounds.outWidth <= 0 ||
                bounds.outHeight <= 0
            ) {
                return null
            }

            val options =
                BitmapFactory.Options().apply {
                    inSampleSize =
                        calculateInSampleSize(
                            width =
                                bounds.outWidth,
                            height =
                                bounds.outHeight
                        )
                }

            return BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                options
            )
        }

        private fun calculateInSampleSize(
            width: Int,
            height: Int
        ): Int {
            val largestDimension =
                maxOf(
                    width,
                    height
                )

            var sampleSize =
                1

            while (
                largestDimension /
                (sampleSize * 2) >=
                ARTWORK_SIZE_PX
            ) {
                sampleSize *=
                    2
            }

            return sampleSize
        }

        private fun Bitmap.toSizedJpegBytes(
            recycleSource: Boolean
        ): ByteArray? {
            if (
                width <= 0 ||
                height <= 0
            ) {
                if (
                    recycleSource &&
                    !isRecycled
                ) {
                    recycle()
                }

                return null
            }

            val largestDimension =
                maxOf(
                    width,
                    height
                )

            val scale =
                if (
                    largestDimension >
                    ARTWORK_SIZE_PX
                ) {
                    ARTWORK_SIZE_PX
                        .toFloat() /
                            largestDimension
                                .toFloat()
                } else {
                    1f
                }

            val outputBitmap =
                if (
                    scale < 1f
                ) {
                    Bitmap.createScaledBitmap(
                        this,
                        (width * scale)
                            .toInt()
                            .coerceAtLeast(
                                1
                            ),
                        (height * scale)
                            .toInt()
                            .coerceAtLeast(
                                1
                            ),
                        true
                    )
                } else {
                    this
                }

            return try {
                ByteArrayOutputStream()
                    .use { output ->
                        val compressed =
                            outputBitmap.compress(
                                Bitmap.CompressFormat.JPEG,
                                ARTWORK_JPEG_QUALITY,
                                output
                            )

                        if (
                            compressed
                        ) {
                            output.toByteArray()
                        } else {
                            null
                        }
                    }
            } finally {
                if (
                    outputBitmap !== this &&
                    !outputBitmap.isRecycled
                ) {
                    outputBitmap.recycle()
                }

                if (
                    recycleSource &&
                    !isRecycled
                ) {
                    recycle()
                }
            }
        }

        private fun writeArtworkBytes(
            finalFile: File,
            artworkBytes: ByteArray
        ) {
            val directory =
                finalFile.parentFile
                    ?: throw FileNotFoundException(
                        "Artwork cache directory is unavailable."
                    )

            if (
                !directory.exists() &&
                !directory.mkdirs()
            ) {
                throw FileNotFoundException(
                    "Unable to create artwork cache directory."
                )
            }

            if (
                finalFile.exists() &&
                finalFile.isFile &&
                finalFile.length() ==
                artworkBytes.size.toLong()
            ) {
                return
            }

            val temporaryFile =
                File(
                    directory,
                    "${finalFile.name}.tmp"
                )

            temporaryFile
                .outputStream()
                .buffered()
                .use { output ->
                    output.write(
                        artworkBytes
                    )
                }

            if (
                finalFile.exists()
            ) {
                finalFile.delete()
            }

            if (
                !temporaryFile.renameTo(
                    finalFile
                )
            ) {
                temporaryFile.copyTo(
                    finalFile,
                    overwrite = true
                )

                temporaryFile.delete()
            }
        }

        private fun validateArtworkUri(
            context: Context,
            uri: Uri
        ): String {
            if (
                uri.scheme !=
                CONTENT_SCHEME ||
                uri.authority !=
                artworkAuthority(
                    context
                ) ||
                uri.pathSegments.size !=
                EXPECTED_PATH_SEGMENT_COUNT ||
                uri.pathSegments.firstOrNull() !=
                ARTWORK_PATH
            ) {
                throw FileNotFoundException(
                    "Invalid SkyShell artwork URI: $uri"
                )
            }

            val fileName =
                uri.pathSegments[
                    FILE_NAME_SEGMENT_INDEX
                ]

            if (
                !fileName.endsWith(
                    JPEG_EXTENSION
                )
            ) {
                throw FileNotFoundException(
                    "Invalid SkyShell artwork filename."
                )
            }

            val mediaId =
                fileName.removeSuffix(
                    JPEG_EXTENSION
                )

            return try {
                requireValidMediaId(
                    mediaId
                )

                mediaId
            } catch (
                error: IllegalArgumentException
            ) {
                throw FileNotFoundException(
                    error.message
                        ?: "Invalid SkyShell media ID."
                )
            }
        }

        private fun requireValidMediaId(
            mediaId: String
        ) {
            require(
                mediaId.isNotBlank() &&
                        mediaId.toLongOrNull() != null
            ) {
                "SkyShell artwork requires a numeric media ID."
            }
        }

        private fun artworkFile(
            context: Context,
            mediaId: String
        ): File {
            return File(
                artworkDirectory(
                    context
                ),
                artworkFileName(
                    mediaId
                )
            )
        }

        private fun artworkFileName(
            mediaId: String
        ): String {
            return "$mediaId$JPEG_EXTENSION"
        }

        private fun artworkAuthority(
            context: Context
        ): String {
            return "${context.packageName}.artwork"
        }

        private fun artworkDirectory(
            context: Context
        ): File {
            return File(
                context.cacheDir,
                ARTWORK_DIRECTORY
            )
        }
    }
}