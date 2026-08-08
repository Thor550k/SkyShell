package com.sky.skyshell

import java.text.Normalizer
import java.util.Locale

private val LrcTimestampPattern =
    Regex(
        """\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]"""
    )

private val CombiningMarksPattern =
    Regex(
        """\p{M}+"""
    )

private val NonAlphaNumericNamePattern =
    Regex(
        """[^a-z0-9]+"""
    )

fun parseLrc(
    rawLyrics: String
): List<LyricLine> {
    val parsedLines =
        mutableListOf<LyricLine>()

    rawLyrics
        .lineSequence()
        .forEach { rawLine ->
            var match =
                LrcTimestampPattern.find(
                    rawLine
                )
                    ?: return@forEach

            val lyricText =
                rawLine
                    .replace(
                        LrcTimestampPattern,
                        ""
                    )
                    .trim()

            while (true) {
                val minutes =
                    match.groupValues[1]
                        .toLongOrNull()
                        ?: 0L

                val seconds =
                    match.groupValues[2]
                        .toLongOrNull()
                        ?: 0L

                if (seconds in 0L..59L) {
                    val fractionText =
                        match.groupValues[3]

                    val fractionMs =
                        when (fractionText.length) {
                            1 ->
                                fractionText
                                    .toLongOrNull()
                                    ?.times(
                                        100L
                                    )
                                    ?: 0L

                            2 ->
                                fractionText
                                    .toLongOrNull()
                                    ?.times(
                                        10L
                                    )
                                    ?: 0L

                            3 ->
                                fractionText
                                    .toLongOrNull()
                                    ?: 0L

                            else ->
                                0L
                        }

                    val totalMs =
                        (minutes * 60_000L) +
                                (seconds * 1_000L) +
                                fractionMs

                    parsedLines.add(
                        LyricLine(
                            timeMs =
                                totalMs,
                            text =
                                lyricText
                        )
                    )
                }

                match =
                    match.next()
                        ?: break
            }
        }

    parsedLines.sortBy {
        it.timeMs
    }

    return parsedLines
}

fun normalizeName(
    value: String
): String {
    return Normalizer.normalize(
        value,
        Normalizer.Form.NFD
    )
        .replace(
            CombiningMarksPattern,
            ""
        )
        .lowercase(
            Locale.ROOT
        )
        .replace(
            "&",
            "and"
        )
        .replace(
            NonAlphaNumericNamePattern,
            ""
        )
}