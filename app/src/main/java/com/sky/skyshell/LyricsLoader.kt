package com.sky.skyshell

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class LyricsMatchCandidate(
    val file: DocumentFile,
    val score: Int
)

private val LyricsFileSegmentRegex =
    Regex(
        """\s+(?:-|–|—|\||•)\s+|_+"""
    )

private val LyricsFeaturingSuffixRegex =
    Regex(
        """\b(?:feat(?:uring)?|ft)\.?\s+.+$""",
        RegexOption.IGNORE_CASE
    )

private val LyricsVersionSuffixRegex =
    Regex(
        """[\[(]\s*(?:feat(?:uring)?\.?.*|ft\.?.*|remaster(?:ed)?(?:\s+\d{4})?|live(?:\s+at.*)?|acoustic|radio edit|single version|album version|mono|stereo|instrumental|karaoke|clean|explicit|sped up|slowed(?:\s+down)?|official lyrics?)\s*[\])]""",
        RegexOption.IGNORE_CASE
    )

private val LyricsNonAlphaNumericRegex =
    Regex(
        """[^\p{L}\p{N}]+"""
    )

private val LyricsWhitespaceRegex =
    Regex(
        """\s+"""
    )

suspend fun loadLyricsForSong(
    context: Context,
    folderUri: Uri,
    songTitle: String,
    artistName: String
): LyricsResult = withContext(
    Dispatchers.IO
) {
    val folder =
        DocumentFile.fromTreeUri(
            context,
            folderUri
        )
            ?: return@withContext LyricsResult(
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
                            ?.endsWith(
                                ".lrc",
                                ignoreCase =
                                    true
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

    val titleTokens =
        lyricsMatchTokens(
            normalizedTitle
        )

    val artistTokens =
        lyricsMatchTokens(
            normalizedArtist
        )

    var bestCandidate:
            LyricsMatchCandidate? = null

    var bestScoreTied =
        false

    for (file in lrcFiles) {
        val candidate =
            scoreLyricsFileCandidate(
                file =
                    file,
                normalizedTitle =
                    normalizedTitle,
                normalizedArtist =
                    normalizedArtist,
                titleTokens =
                    titleTokens,
                artistTokens =
                    artistTokens
            )
                ?: continue

        val currentBest =
            bestCandidate

        when {
            currentBest == null ||
                    candidate.score >
                    currentBest.score -> {
                bestCandidate =
                    candidate

                bestScoreTied =
                    false
            }

            candidate.score ==
                    currentBest.score -> {
                bestScoreTied =
                    true
            }
        }
    }

    val selectedCandidate =
        bestCandidate
            ?: return@withContext LyricsResult(
                message =
                    "No matching .lrc file found."
            )

    if (bestScoreTied) {
        return@withContext LyricsResult(
            message =
                "More than one .lrc file matched this song. Rename the files to include both artist and title."
        )
    }

    val matchingFile =
        selectedCandidate.file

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
        } catch (error: CancellationException) {
            throw error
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
    normalizedArtist: String,
    titleTokens: Set<String>,
    artistTokens: Set<String>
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
        file =
            file,
        score =
            score
    )
}

private fun splitLyricsFileNameSegments(
    baseName: String
): List<String> {
    return baseName
        .split(
            LyricsFileSegmentRegex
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
        .split(' ')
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
            LyricsFeaturingSuffixRegex,
            " "
        )
        .replace(
            LyricsVersionSuffixRegex,
            " "
        )
        .replace(
            LyricsNonAlphaNumericRegex,
            " "
        )
        .trim()
        .replace(
            LyricsWhitespaceRegex,
            " "
        )
}