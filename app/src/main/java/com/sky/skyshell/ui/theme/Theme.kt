package com.sky.skyshell.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

private val DarkColorScheme =
    darkColorScheme(
        primary = Purple80,
        secondary = PurpleGrey80,
        tertiary = Pink80
    )

private val LightColorScheme =
    lightColorScheme(
        primary = Purple40,
        secondary = PurpleGrey40,
        tertiary = Pink40
    )

@Composable
fun SkyShellTheme(
    darkTheme: Boolean =
        isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context =
        LocalContext.current

    val fontFamily =
        LocalSkyShellFont
            .current
            .fontFamily

    val colorScheme =
        remember(
            context,
            darkTheme,
            dynamicColor
        ) {
            when {
                dynamicColor &&
                        Build.VERSION.SDK_INT >=
                        Build.VERSION_CODES.S -> {
                    if (darkTheme) {
                        dynamicDarkColorScheme(
                            context
                        )
                    } else {
                        dynamicLightColorScheme(
                            context
                        )
                    }
                }

                darkTheme ->
                    DarkColorScheme

                else ->
                    LightColorScheme
            }
        }

    val selectedTypography =
        remember(
            fontFamily
        ) {
            Typography.copy(
                displayLarge =
                    Typography.displayLarge.withFont(
                        fontFamily
                    ),
                displayMedium =
                    Typography.displayMedium.withFont(
                        fontFamily
                    ),
                displaySmall =
                    Typography.displaySmall.withFont(
                        fontFamily
                    ),
                headlineLarge =
                    Typography.headlineLarge.withFont(
                        fontFamily
                    ),
                headlineMedium =
                    Typography.headlineMedium.withFont(
                        fontFamily
                    ),
                headlineSmall =
                    Typography.headlineSmall.withFont(
                        fontFamily
                    ),
                titleLarge =
                    Typography.titleLarge.withFont(
                        fontFamily
                    ),
                titleMedium =
                    Typography.titleMedium.withFont(
                        fontFamily
                    ),
                titleSmall =
                    Typography.titleSmall.withFont(
                        fontFamily
                    ),
                bodyLarge =
                    Typography.bodyLarge.withFont(
                        fontFamily
                    ),
                bodyMedium =
                    Typography.bodyMedium.withFont(
                        fontFamily
                    ),
                bodySmall =
                    Typography.bodySmall.withFont(
                        fontFamily
                    ),
                labelLarge =
                    Typography.labelLarge.withFont(
                        fontFamily
                    ),
                labelMedium =
                    Typography.labelMedium.withFont(
                        fontFamily
                    ),
                labelSmall =
                    Typography.labelSmall.withFont(
                        fontFamily
                    )
            )
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = selectedTypography,
        content = content
    )
}

private fun TextStyle.withFont(
    fontFamily: FontFamily
): TextStyle {
    return copy(
        fontFamily = fontFamily
    )
}