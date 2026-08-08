package com.sky.skyshell

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private val NotificationSettingsBackground =
    Color.Black

private val NotificationSettingsSecondaryText =
    Color(0xFFB8B8B8)

private enum class SkyNotificationAccessState {
    ALLOWED,
    PERMISSION_REQUIRED,
    BLOCKED_IN_SETTINGS
}

@Composable
fun NotificationsSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val context =
        LocalContext.current

    val lifecycleOwner =
        LocalLifecycleOwner.current

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val notificationSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            NotificationSettingsBackground
        }

    var permissionGranted by
    remember(context) {
        mutableStateOf(
            hasNotificationPermission(
                context
            )
        )
    }

    var notificationsEnabled by
    remember(context) {
        mutableStateOf(
            NotificationManagerCompat
                .from(context)
                .areNotificationsEnabled()
        )
    }

    fun refreshNotificationState() {
        permissionGranted =
            hasNotificationPermission(
                context
            )

        notificationsEnabled =
            NotificationManagerCompat
                .from(context)
                .areNotificationsEnabled()
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract =
                ActivityResultContracts
                    .RequestPermission()
        ) {
            refreshNotificationState()
        }

    DisposableEffect(
        lifecycleOwner,
        context
    ) {
        val observer =
            LifecycleEventObserver {
                    _,
                    event ->

                if (
                    event ==
                    Lifecycle.Event.ON_RESUME
                ) {
                    refreshNotificationState()
                }
            }

        lifecycleOwner
            .lifecycle
            .addObserver(
                observer
            )

        onDispose {
            lifecycleOwner
                .lifecycle
                .removeObserver(
                    observer
                )
        }
    }

    val accessState =
        when {
            !permissionGranted ->
                SkyNotificationAccessState
                    .PERMISSION_REQUIRED

            !notificationsEnabled ->
                SkyNotificationAccessState
                    .BLOCKED_IN_SETTINGS

            else ->
                SkyNotificationAccessState
                    .ALLOWED
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                notificationSettingsBackground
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
                "notification_settings_header"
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
                            "Notifications",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Playback controls and Android notification access",
                        fontSize = 15.sp,
                        color =
                            NotificationSettingsSecondaryText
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
                "notification_access_summary"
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
                            "Notification access",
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
                            "SkyShell uses Android's media notification system for playback information and transport controls.",
                        fontSize = 14.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key =
                "notification_access_status"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {
                    Column(
                        modifier =
                            Modifier.weight(1f)
                    ) {
                        Text(
                            text =
                                notificationStatusTitle(
                                    accessState
                                ),
                            fontSize = 17.sp,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                Color.White
                        )

                        Spacer(
                            modifier =
                                Modifier.height(4.dp)
                        )

                        Text(
                            text =
                                notificationStatusDescription(
                                    accessState
                                ),
                            fontSize = 14.sp,
                            color =
                                NotificationSettingsSecondaryText
                        )
                    }

                    Text(
                        text =
                            notificationStatusBadge(
                                accessState
                            ),
                        fontSize = 14.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )
                }
            }
        }

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU &&
            !permissionGranted
        ) {
            item(
                key =
                    "request_notification_permission"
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
                                "Permission required",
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
                                "Android 13 and newer require notification permission before SkyShell can place playback controls in the notification shade.",
                            fontSize = 14.sp,
                            color =
                                NotificationSettingsSecondaryText
                        )

                        Spacer(
                            modifier =
                                Modifier.height(16.dp)
                        )

                        Button(
                            onClick = {
                                permissionLauncher
                                    .launch(
                                        Manifest.permission
                                            .POST_NOTIFICATIONS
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
                                    "Request Notification Permission",
                                fontSize = 15.sp,
                                fontWeight =
                                    FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item(
            key =
                "android_notification_settings"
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
                            "Android settings",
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
                            "Open SkyShell's system notification page to manage visibility, lock-screen behavior, sounds, and any notification channels Android exposes.",
                        fontSize = 14.sp,
                        color =
                            NotificationSettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(16.dp)
                    )

                    Button(
                        onClick = {
                            openSkyShellNotificationSettings(
                                context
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
                                "Open Android Notification Settings",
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
                "notification_behavior_info"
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
                            "Current behavior",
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
                            "• Media3 manages the active playback notification.\n" +
                                    "• Playback controls reflect the current SkyShell session.\n" +
                                    "• This page refreshes automatically after returning from Android settings.\n" +
                                    "• No playback-service behavior is changed here.",
                        fontSize = 14.sp,
                        color =
                            NotificationSettingsSecondaryText
                    )
                }
            }
        }

        item(
            key =
                "notification_planned_features"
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
                            "Still planned",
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
                            "• Notification artwork preferences\n" +
                                    "• Playback-action customization\n" +
                                    "• Lock-screen presentation options",
                        fontSize = 14.sp,
                        color =
                            NotificationSettingsSecondaryText
                    )
                }
            }
        }
    }
}

private fun hasNotificationPermission(
    context: Context
): Boolean {
    return if (
        Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.TIRAMISU
    ) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission
                .POST_NOTIFICATIONS
        ) ==
                PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun notificationStatusTitle(
    accessState:
    SkyNotificationAccessState
): String {
    return when (accessState) {
        SkyNotificationAccessState.ALLOWED ->
            "Notifications are allowed"

        SkyNotificationAccessState
            .PERMISSION_REQUIRED ->
            "Notification permission is required"

        SkyNotificationAccessState
            .BLOCKED_IN_SETTINGS ->
            "Notifications are blocked"
    }
}

private fun notificationStatusDescription(
    accessState:
    SkyNotificationAccessState
): String {
    return when (accessState) {
        SkyNotificationAccessState.ALLOWED ->
            "SkyShell can display its playback notification and media controls."

        SkyNotificationAccessState
            .PERMISSION_REQUIRED ->
            "Grant Android's notification permission to enable notification-shade playback controls."

        SkyNotificationAccessState
            .BLOCKED_IN_SETTINGS ->
            "Permission exists, but notifications are disabled for SkyShell in Android settings."
    }
}

private fun notificationStatusBadge(
    accessState:
    SkyNotificationAccessState
): String {
    return when (accessState) {
        SkyNotificationAccessState.ALLOWED ->
            "Allowed"

        SkyNotificationAccessState
            .PERMISSION_REQUIRED ->
            "Permission"

        SkyNotificationAccessState
            .BLOCKED_IN_SETTINGS ->
            "Blocked"
    }
}

private fun openSkyShellNotificationSettings(
    context: Context
) {
    val notificationIntent =
        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.O
        ) {
            Intent(
                Settings
                    .ACTION_APP_NOTIFICATION_SETTINGS
            ).putExtra(
                Settings.EXTRA_APP_PACKAGE,
                context.packageName
            )
        } else {
            Intent(
                Settings
                    .ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse(
                    "package:${context.packageName}"
                )
            )
        }

    notificationIntent.addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK
    )

    val openedNotificationSettings =
        runCatching {
            context.startActivity(
                notificationIntent
            )
        }.isSuccess

    if (!openedNotificationSettings) {
        val fallbackIntent =
            Intent(
                Settings
                    .ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse(
                    "package:${context.packageName}"
                )
            ).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
            )

        runCatching {
            context.startActivity(
                fallbackIntent
            )
        }
    }
}