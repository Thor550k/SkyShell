package com.sky.skyshell
import java.text.Normalizer
import java.util.Locale

fun parseLrc(
    rawLyrics: String
): List<LyricLine> {
    val timestampPattern = Regex(
        """\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]"""
    )

    val parsedLines = mutableListOf<LyricLine>()

    rawLyrics
        .lineSequence()
        .forEach { rawLine ->
            val matches =
                timestampPattern
                    .findAll(rawLine)
                    .toList()

            if (matches.isEmpty()) {
                return@forEach
            }

            val lyricText =
                rawLine
                    .replace(timestampPattern, "")
                    .trim()

            matches.forEach { match ->
                val minutes =
                    match.groupValues[1]
                        .toLongOrNull()
                        ?: 0L

                val seconds =
                    match.groupValues[2]
                        .toLongOrNull()
                        ?: 0L

                val fractionText =
                    match.groupValues[3]

                val fractionMs =
                    when (fractionText.length) {
                        1 -> {
                            fractionText
                                .toLongOrNull()
                                ?.times(100L)
                                ?: 0L
                        }

                        2 -> {
                            fractionText
                                .toLongOrNull()
                                ?.times(10L)
                                ?: 0L
                        }

                        3 -> {
                            fractionText
                                .toLongOrNull()
                                ?: 0L
                        }

                        else -> 0L
                    }

                val totalMs =
                    (minutes * 60_000L) +
                            (seconds * 1_000L) +
                            fractionMs

                parsedLines.add(
                    LyricLine(
                        timeMs = totalMs,
                        text = lyricText
                    )
                )
            }
        }

    return parsedLines.sortedBy { it.timeMs }
}

fun normalizeName(
    value: String
): String {
    return Normalizer.normalize(
        value,
        Normalizer.Form.NFD
    )
        .replace("\\p{M}+".toRegex(), "")
        .lowercase(Locale.ROOT)
        .replace("&", "and")
        .replace("[^a-z0-9]+".toRegex(), "")
}