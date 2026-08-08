package com.sky.skyshell

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class LyricsMatchCandidate(
    val file: DocumentFile,
    val score: Int
)

suspend fun loadLyricsForSong(
    context: Context,
    folderUri: Uri,
    songTitle: String,
    artistName: String
): LyricsResult = withContext(Dispatchers.IO) {
    val folder =
        DocumentFile.fromTreeUri(
            context,
            folderUri
        ) ?: return@withContext LyricsResult(
            message =
                "Could not open Lyrics folder."
        )

    val lrcFiles =
        folder
            .listFiles()
            .filter { file ->
                file.isFile &&
                        file.name
                            ?.trim()
                            ?.lowercase(
                                Locale.ROOT
                            )
                            ?.endsWith(
                                ".lrc"
                            ) == true
            }

    if (lrcFiles.isEmpty()) {
        return@withContext LyricsResult(
            message =
                "No .lrc files are visible in this folder."
        )
    }

    val normalizedTitle =
        normalizeLyricsMatchText(
            songTitle
        )

    val normalizedArtist =
        normalizeLyricsMatchText(
            artistName
        )

    if (normalizedTitle.isBlank()) {
        return@withContext LyricsResult(
            message =
                "The current song does not have enough title metadata to match lyrics."
        )
    }

    val candidates =
        lrcFiles
            .mapNotNull { file ->
                scoreLyricsFileCandidate(
                    file = file,
                    normalizedTitle =
                        normalizedTitle,
                    normalizedArtist =
                        normalizedArtist
                )
            }
            .sortedByDescending { candidate ->
                candidate.score
            }

    val bestCandidate =
        candidates.firstOrNull()
            ?: return@withContext LyricsResult(
                message =
                    "No matching .lrc file found."
            )

    val secondCandidate =
        candidates.getOrNull(1)

    if (
        secondCandidate != null &&
        secondCandidate.score ==
        bestCandidate.score
    ) {
        return@withContext LyricsResult(
            message =
                "More than one .lrc file matched this song. Rename the files to include both artist and title."
        )
    }

    val matchingFile =
        bestCandidate.file

    val rawLyrics =
        try {
            context.contentResolver
                .openInputStream(
                    matchingFile.uri
                )
                ?.bufferedReader(
                    Charsets.UTF_8
                )
                ?.use { reader ->
                    reader.readText()
                }
                ?: return@withContext LyricsResult(
                    message =
                        "Could not read the matching .lrc file."
                )
        } catch (error: Exception) {
            return@withContext LyricsResult(
                message =
                    "Could not load lyrics: ${
                        error.message
                            ?: "unknown error"
                    }"
            )
        }

    val parsedLines =
        parseLrc(
            rawLyrics
        )

    if (parsedLines.isEmpty()) {
        LyricsResult(
            message =
                "No timed lyric lines were found."
        )
    } else {
        LyricsResult(
            lines =
                parsedLines
        )
    }
}

private fun scoreLyricsFileCandidate(
    file: DocumentFile,
    normalizedTitle: String,
    normalizedArtist: String
): LyricsMatchCandidate? {
    val baseName =
        file.name
            ?.substringBeforeLast(
                "."
            )
            .orEmpty()

    val normalizedWholeName =
        normalizeLyricsMatchText(
            baseName
        )

    if (normalizedWholeName.isBlank()) {
        return null
    }

    val normalizedSegments =
        splitLyricsFileNameSegments(
            baseName
        )

    val titleTokens =
        lyricsMatchTokens(
            normalizedTitle
        )

    val artistTokens =
        lyricsMatchTokens(
            normalizedArtist
        )

    val wholeTokens =
        lyricsMatchTokens(
            normalizedWholeName
        )

    val exactArtistTitle =
        normalizedArtist.isNotBlank() &&
                (
                        normalizedWholeName ==
                                "$normalizedArtist $normalizedTitle" ||
                                normalizedWholeName ==
                                "$normalizedTitle $normalizedArtist"
                        )

    val exactTitleOnly =
        normalizedWholeName ==
                normalizedTitle

    val exactTitleSegment =
        normalizedSegments.any { segment ->
            segment ==
                    normalizedTitle
        }

    val exactArtistSegment =
        normalizedArtist.isNotBlank() &&
                normalizedSegments.any { segment ->
                    segment ==
                            normalizedArtist
                }

    val containsAllTitleTokens =
        titleTokens.isNotEmpty() &&
                wholeTokens.containsAll(
                    titleTokens
                )

    val containsAllArtistTokens =
        artistTokens.isNotEmpty() &&
                wholeTokens.containsAll(
                    artistTokens
                )

    val hasAdditionalNamedSegment =
        normalizedSegments.any { segment ->
            segment != normalizedTitle &&
                    segment.isNotBlank()
        }

    val score =
        when {
            exactArtistTitle ->
                150

            exactTitleSegment &&
                    exactArtistSegment ->
                145

            exactTitleSegment &&
                    containsAllArtistTokens ->
                140

            exactTitleOnly ->
                125

            exactTitleSegment &&
                    !hasAdditionalNamedSegment ->
                120

            exactTitleSegment &&
                    normalizedArtist.isBlank() ->
                115

            containsAllTitleTokens &&
                    containsAllArtistTokens ->
                105

            else ->
                0
        }

    if (score < 100) {
        return null
    }

    /*
     * A filename such as "Different Artist - Same Title.lrc" must not
     * match merely because the title segment is exact.
     */
    if (
        exactTitleSegment &&
        hasAdditionalNamedSegment &&
        normalizedArtist.isNotBlank() &&
        !containsAllArtistTokens
    ) {
        return null
    }

    return LyricsMatchCandidate(
        file = file,
        score = score
    )
}

private fun splitLyricsFileNameSegments(
    baseName: String
): List<String> {
    return baseName
        .split(
            Regex(
                """\s+(?:-|–|—|\||•)\s+|_+"""
            )
        )
        .map(
            ::normalizeLyricsMatchText
        )
        .filter { segment ->
            segment.isNotBlank()
        }
        .distinct()
}

private fun lyricsMatchTokens(
    normalizedText: String
): Set<String> {
    return normalizedText
        .split(" ")
        .filter { token ->
            token.isNotBlank()
        }
        .toSet()
}

private fun normalizeLyricsMatchText(
    value: String
): String {
    return value
        .lowercase(
            Locale.ROOT
        )
        .replace(
            "&",
            " and "
        )
        .replace(
            Regex(
                """(?i)\b(?:feat(?:uring)?|ft)\.?\s+.+$"""
            ),
            " "
        )
        .replace(
            Regex(
                """(?i)[\[(]\s*(?:feat(?:uring)?\.?.*|ft\.?.*|remaster(?:ed)?(?:\s+\d{4})?|live(?:\s+at.*)?|acoustic|radio edit|single version|album version|mono|stereo|instrumental|karaoke|clean|explicit|sped up|slowed(?:\s+down)?|official lyrics?)\s*[\])]"""
            ),
            " "
        )
        .replace(
            Regex(
                """[^\p{L}\p{N}]+"""
            ),
            " "
        )
        .trim()
        .replace(
            Regex(
                """\s+"""
            ),
            " "
        )
}
