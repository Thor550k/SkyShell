package com.sky.skyshell

import android.content.Context
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private val AboutSettingsBackground =
    Color.Black

private val AboutSettingsSecondaryText =
    Color(0xFFB8B8B8)

@Immutable
private data class AboutScreenDetail(
    val icon: String,
    val title: String,
    val description: String
)

private val underTheHoodDetails =
    listOf(
        AboutScreenDetail(
            icon = "K",
            title = "Kotlin + Jetpack Compose",
            description =
                "SkyShell’s interface is built with modern declarative Android UI."
        ),
        AboutScreenDetail(
            icon = "▶",
            title = "Android Media3",
            description =
                "Playback, seeking, shuffle, repeat, and queue control run through Media3."
        ),
        AboutScreenDetail(
            icon = "⌕",
            title = "Local music scanner",
            description =
                "Songs are scanned directly from the device and converted into playable media items."
        ),
        AboutScreenDetail(
            icon = "▣",
            title = "Cached album artwork",
            description =
                "Artwork thumbnails use Android media loading plus an in-memory bitmap cache."
        ),
        AboutScreenDetail(
            icon = "⇅",
            title = "Independent Library and Queue",
            description =
                "The permanent music library stays intact while the playback queue can be reordered or trimmed."
        ),
        AboutScreenDetail(
            icon = "✓",
            title = "Persistent preferences",
            description =
                "Accent, artwork, shuffle, repeat, and other choices survive app restarts."
        )
    )

@Composable
fun AboutSkyShellSettingsScreen(
    modifier: Modifier,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val aboutSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AboutSettingsBackground
        }

    val context =
        LocalContext.current

    val versionLabel =
        remember(context) {
            readSkyShellVersion(
                context
            )
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                aboutSettingsBackground
            ),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 190.dp
            ),
        verticalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        item(
            key = "about_header"
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Text(
                    text = "‹",
                    fontSize = 38.sp,
                    color =
                        accentColor,
                    modifier = Modifier
                        .clickable(
                            onClick =
                                onBack
                        )
                        .padding(
                            end = 14.dp,
                            bottom = 4.dp
                        )
                )

                Column {
                    Text(
                        text =
                            "About SkyShell",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "The nerdy bits behind the music",
                        fontSize = 15.sp,
                        color =
                            AboutSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "about_hero"
        ) {
            AboutHeroCard(
                accentColor =
                    accentColor,
                versionLabel =
                    versionLabel
            )
        }

        item(
            key = "under_the_hood_heading"
        ) {
            AboutSectionHeading(
                title =
                    "Under the hood"
            )
        }

        items(
            items =
                underTheHoodDetails,
            key = { detail ->
                detail.title
            }
        ) { detail ->
            AboutDetailCard(
                detail =
                    detail
            )
        }

        item(
            key = "built_in_polish_heading"
        ) {
            AboutSectionHeading(
                title =
                    "Built-in polish"
            )
        }

        item(
            key = "built_in_polish"
        ) {
            AboutTextCard(
                title =
                    "Made to feel like SkyShell",
                body =
                    "Custom Listen, MiniPlayer, Lyrics, Library, and Queue screens • Ice, Glacier, Forest Green, Nova Purple, and Isabella Red accents • Adjustable artwork shape, size, and theme border • Tap-to-play, drag-to-reorder, and Clear Up Next"
            )
        }

        item(
            key = "nerdy_tidbits_heading"
        ) {
            AboutSectionHeading(
                title =
                    "Nerdy tidbits"
            )
        }

        item(
            key = "nerdy_tidbits"
        ) {
            AboutTextCard(
                title =
                    "Development lore",
                body =
                    "• Queue and Library are separate now. We do not discuss the incident.\n\n" +
                            "• The accent now called Nova Purple was added before SkyShell’s first official showcase.\n\n" +
                            "• Album-art thumbnails share a cache so scrolling does not repeatedly decode the same images.\n\n" +
                            "• The accent-colored artwork border follows whichever theme is active."
            )
        }

        item(
            key = "credits_heading"
        ) {
            AboutSectionHeading(
                title =
                    "Credits"
            )
        }

        item(
            key = "credits"
        ) {
            AboutCreditsCard(
                accentColor =
                    accentColor
            )
        }
    }
}

@Composable
private fun AboutHeroCard(
    accentColor: Color,
    versionLabel: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    accentColor.copy(
                        alpha = 0.12f
                    )
            )
    ) {
        Column(
            modifier =
                Modifier.padding(20.dp)
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Image(
                    bitmap =
                        ImageBitmap.imageResource(
                            id = R.drawable.skyshell_logo_master
                        ),
                    contentDescription =
                        "SkyShell logo",
                    modifier = Modifier
                        .size(width = 76.dp, height = 50.dp),
                    contentScale =
                        ContentScale.Fit,
                    filterQuality =
                        FilterQuality.None
                )

                Spacer(
                    modifier =
                        Modifier.width(14.dp)
                )

                Column {
                    Text(
                        text =
                            "SkyShell",
                        fontSize = 30.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            versionLabel,
                        fontSize = 14.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            AboutSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(12.dp)
            )

            Text(
                text =
                    "A local music player designed and built by Sky.",
                fontSize = 16.sp,
                color =
                    Color.White
            )
        }
    }
}

@Composable
private fun AboutSectionHeading(
    title: String
) {
    Text(
        text =
            title,
        fontSize = 18.sp,
        fontWeight =
            FontWeight.Bold,
        color =
            Color.White,
        modifier =
            Modifier.padding(
                top = 12.dp,
                bottom = 2.dp
            )
    )
}

@Composable
private fun AboutDetailCard(
    detail: AboutScreenDetail
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 14.dp
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text =
                    detail.icon,
                fontSize = 22.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    accentColor
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp
                    )
            ) {
                Text(
                    text =
                        detail.title,
                    fontSize = 16.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        Color.White
                )

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        detail.description,
                    fontSize = 14.sp,
                    color =
                        AboutSettingsSecondaryText,
                    maxLines = 3,
                    overflow =
                        TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AboutTextCard(
    title: String,
    body: String
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
    ) {
        Column(
            modifier =
                Modifier.padding(16.dp)
        ) {
            Text(
                text =
                    title,
                fontSize = 16.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    accentColor
            )

            Spacer(
                modifier =
                    Modifier.height(7.dp)
            )

            Text(
                text =
                    body,
                fontSize = 14.sp,
                color =
                    AboutSettingsSecondaryText
            )
        }
    }
}

@Composable
private fun AboutCreditsCard(
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    accentColor.copy(
                        alpha = 0.12f
                    )
            )
    ) {
        Column(
            modifier =
                Modifier.padding(20.dp)
        ) {
            Text(
                text =
                    "Designed and developed by Sky",
                fontSize = 18.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    accentColor
            )

            Spacer(
                modifier =
                    Modifier.height(8.dp)
            )

            Text(
                text =
                    "Special thanks to Mel — inspiration behind Nova Purple and the first official SkyShell showcase.",
                fontSize = 15.sp,
                color =
                    Color.White
            )
        }
    }
}

private fun readSkyShellVersion(
    context: Context
): String {
    return runCatching {
        val packageInfo =
            context.packageManager
                .getPackageInfo(
                    context.packageName,
                    0
                )

        val versionName =
            packageInfo.versionName
                ?.takeIf {
                    it.isNotBlank()
                }
                ?: "Development"

        val versionCode =
            if (
                Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.P
            ) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
                    .toLong()
            }

        "Version $versionName • Build $versionCode"
    }.getOrElse {
        "Development build"
    }
}
