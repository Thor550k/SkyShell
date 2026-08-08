package com.sky.skyshell

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private const val LYRICS_SETTINGS_PREFERENCES =
    "skyshell_preferences"

private const val LYRICS_SETTINGS_FOLDER_URI_KEY =
    "lyrics_folder_uri"

private val LyricsSettingsBackground =
    Color.Black

private val LyricsSettingsSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun LyricsSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val context =
        LocalContext.current

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val lyricsSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            LyricsSettingsBackground
        }

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                LYRICS_SETTINGS_PREFERENCES,
                Context.MODE_PRIVATE
            )
        }

    var lyricsFolderUri by
    remember(preferences) {
        mutableStateOf(
            preferences
                .getString(
                    LYRICS_SETTINGS_FOLDER_URI_KEY,
                    null
                )
                ?.let(Uri::parse)
        )
    }

    val folderPicker =
        rememberLauncherForActivityResult(
            contract =
                ActivityResultContracts
                    .OpenDocumentTree()
        ) { selectedUri ->
            if (selectedUri != null) {
                val previousUri =
                    lyricsFolderUri

                persistLyricsSettingsFolderPermission(
                    context = context,
                    selectedUri = selectedUri
                )

                preferences
                    .edit()
                    .putString(
                        LYRICS_SETTINGS_FOLDER_URI_KEY,
                        selectedUri.toString()
                    )
                    .apply()

                lyricsFolderUri =
                    selectedUri

                if (
                    previousUri != null &&
                    previousUri != selectedUri
                ) {
                    releaseLyricsSettingsFolderPermission(
                        context = context,
                        folderUri = previousUri
                    )
                }
            }
        }

    val folderSelected =
        lyricsFolderUri != null

    val folderLabel =
        remember(
            lyricsFolderUri
        ) {
            lyricsFolderUri
                ?.let(
                    ::lyricsSettingsFolderLabel
                )
                ?: "No folder selected"
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                lyricsSettingsBackground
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
            key =
                "lyrics_settings_header"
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
                        text = "Lyrics",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Folder access and synchronized .lrc behavior",
                        fontSize = 15.sp,
                        color =
                            LyricsSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key =
                "lyrics_status_summary"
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
                            if (folderSelected) {
                                "Lyrics folder configured"
                            } else {
                                "Lyrics folder required"
                            },
                        fontSize = 20.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Spacer(
                        modifier =
                            Modifier.height(6.dp)
                    )

                    Text(
                        text =
                            if (folderSelected) {
                                "SkyShell can search the selected folder for synchronized lyrics files."
                            } else {
                                "Choose the folder containing your .lrc files before SkyShell can load synchronized lyrics."
                            },
                        fontSize = 14.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key =
                "lyrics_folder_status"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(18.dp)
                ) {
                    Text(
                        text =
                            "Selected folder",
                        fontSize = 17.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            Color.White
                    )

                    Spacer(
                        modifier =
                            Modifier.height(5.dp)
                    )

                    Text(
                        text =
                            folderLabel,
                        fontSize = 14.sp,
                        color =
                            if (folderSelected) {
                                accentColor
                            } else {
                                LyricsSettingsSecondaryText
                            }
                    )

                    Spacer(
                        modifier =
                            Modifier.height(16.dp)
                    )

                    Button(
                        onClick = {
                            folderPicker.launch(
                                lyricsFolderUri
                            )
                        },
                        modifier =
                            Modifier.fillMaxWidth(),
                        colors =
                            ButtonDefaults
                                .buttonColors(
                                    containerColor =
                                        accentColor,
                                    contentColor =
                                        Color.Black
                                )
                    ) {
                        Text(
                            text =
                                if (folderSelected) {
                                    "Change Lyrics Folder"
                                } else {
                                    "Choose Lyrics Folder"
                                },
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Button(
                        onClick = {
                            val previousUri =
                                lyricsFolderUri

                            preferences
                                .edit()
                                .remove(
                                    LYRICS_SETTINGS_FOLDER_URI_KEY
                                )
                                .apply()

                            lyricsFolderUri =
                                null

                            previousUri
                                ?.let { folderUri ->
                                    releaseLyricsSettingsFolderPermission(
                                        context = context,
                                        folderUri = folderUri
                                    )
                                }
                        },
                        enabled =
                            folderSelected,
                        modifier =
                            Modifier.fillMaxWidth(),
                        colors =
                            ButtonDefaults
                                .buttonColors(
                                    containerColor =
                                        Color(0xFF2A2A2A),
                                    contentColor =
                                        Color.White,
                                    disabledContainerColor =
                                        Color(0xFF1A1A1A),
                                    disabledContentColor =
                                        Color(0xFF666666)
                                )
                    ) {
                        Text(
                            text =
                                if (folderSelected) {
                                    "Clear Lyrics Folder Selection"
                                } else {
                                    "No Lyrics Folder Selected"
                                },
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }
                }
            }
        }

        item(
            key =
                "lyrics_current_behavior"
        ) {
            LyricsSettingsInfoCard(
                title =
                    "Current behavior",
                lines =
                    listOf(
                        "Reads synchronized .lrc files from the selected folder",
                        "Uses the current song title and artist metadata for lookup",
                        "Advances lyric lines using the current playback position",
                        "Keeps folder access available across app launches"
                    ),
                accentColor =
                    accentColor
            )
        }

        item(
            key =
                "lyrics_file_tips"
        ) {
            LyricsSettingsInfoCard(
                title =
                    "File matching tips",
                lines =
                    listOf(
                        "Keep song titles and artist names close to SkyShell's displayed metadata",
                        "Store the .lrc files together inside the selected folder",
                        "Use properly timestamped .lrc lines for synchronized display",
                        "Change the selected folder here whenever the lyrics library moves"
                    ),
                accentColor =
                    accentColor
            )
        }

        item(
            key =
                "lyrics_clear_note"
        ) {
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
                            "Safe to clear",
                        fontSize = 16.sp,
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
                            "Clearing the folder selection only removes SkyShell's saved folder choice. It does not delete or modify any .lrc files.",
                        fontSize = 14.sp,
                        color =
                            LyricsSettingsSecondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsSettingsInfoCard(
    title: String,
    lines: List<String>,
    accentColor: Color
) {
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
                    Modifier.height(8.dp)
            )

            Text(
                text =
                    lines.joinToString(
                        separator = "\n"
                    ) { line ->
                        "• $line"
                    },
                fontSize = 14.sp,
                color =
                    LyricsSettingsSecondaryText
            )
        }
    }
}

private fun persistLyricsSettingsFolderPermission(
    context: Context,
    selectedUri: Uri
) {
    try {
        context.contentResolver
            .takePersistableUriPermission(
                selectedUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
    } catch (_: SecurityException) {
        // Permission may already be persisted.
    }
}

private fun releaseLyricsSettingsFolderPermission(
    context: Context,
    folderUri: Uri
) {
    try {
        context.contentResolver
            .releasePersistableUriPermission(
                folderUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
    } catch (_: SecurityException) {
        // The grant may already be gone or may not belong to SkyShell.
    }
}

private fun lyricsSettingsFolderLabel(
    folderUri: Uri
): String {
    val documentId =
        runCatching {
            DocumentsContract
                .getTreeDocumentId(
                    folderUri
                )
        }.getOrNull()

    return documentId
        ?.replace(
            ":",
            "/"
        )
        ?.takeIf {
            it.isNotBlank()
        }
        ?: folderUri.toString()
}