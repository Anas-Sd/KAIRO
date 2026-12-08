package com.kairo.app

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.kairo.app.feature.auth.AuthFeatureFacade
import com.kairo.app.ui.MainScreen
import com.kairo.app.ui.theme.KAIROTheme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kairo.app.feature.tasks.alarm.FullScreenAlarmPermissionManager
import com.kairo.app.ui.theme.KairoPrimary
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            try {
                com.kairo.app.feature.tasks.location.TaskLocationFacade.syncGeofencesWithActiveTasks(this)
            } catch (e: Throwable) {
                android.util.Log.e("MainActivity", "Error syncing geofences: ${e.message}", e)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestAppPermissions()

        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                com.kairo.app.feature.tasks.location.TaskLocationFacade.syncGeofencesWithActiveTasks(this)
            }
        } catch (e: Throwable) {
            android.util.Log.e("MainActivity", "Error syncing geofences: ${e.message}", e)
        }

        setContent {
            KAIROTheme {
                var showSplashScreen by remember { mutableStateOf(true) }

                if (showSplashScreen) {
                    com.kairo.app.ui.screens.KairoSplashScreen(
                        onAnimationFinished = { showSplashScreen = false }
                    )
                } else {
                    val session by AuthFeatureFacade.sessionState.collectAsState()
                    val hasOverlay = FullScreenAlarmPermissionManager.hasOverlayPermission(this@MainActivity)
                    val hasFullScreenIntent = FullScreenAlarmPermissionManager.hasFullScreenIntentPermission(this@MainActivity)
                    val hasExactAlarm = FullScreenAlarmPermissionManager.hasExactAlarmPermission(this@MainActivity)
                    var showOverlayPrompt by remember {
                        mutableStateOf(!hasOverlay || !hasFullScreenIntent || !hasExactAlarm)
                    }

                    if (session == null) {
                        AuthFeatureFacade.LoginView()
                    } else {
                        MainScreen()
                    }

                    if (showOverlayPrompt) {
                    AlertDialog(
                        onDismissRequest = { showOverlayPrompt = false },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = KairoPrimary
                            )
                        },
                        title = {
                            Text(
                                text = "Alarm Permissions",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        text = {
                            Text(
                                text = "Allow KAIRO to ring alarms when your screen is locked so you never miss a reminder.",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showOverlayPrompt = false
                                    if (!hasExactAlarm) {
                                        FullScreenAlarmPermissionManager.openExactAlarmSettings(this@MainActivity)
                                    } else if (!hasFullScreenIntent) {
                                        FullScreenAlarmPermissionManager.openFullScreenIntentSettings(this@MainActivity)
                                    } else {
                                        FullScreenAlarmPermissionManager.openOverlaySettings(this@MainActivity)
                                    }
                                    if (FullScreenAlarmPermissionManager.isXiaomiDevice()) {
                                        FullScreenAlarmPermissionManager.openXiaomiPermissions(this@MainActivity)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = KairoPrimary)
                            ) {
                                Text("Turn On")
                            }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { showOverlayPrompt = false }) {
                                Text("Not Now")
                            }
                        }
                    )
                }
            }
        }
    }
    }

    private fun requestAppPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        // Location Permissions for Hardware Geofences
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (permissions.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissions.toTypedArray())
        }
    }

    private var syncJob: Job? = null

    override fun onResume() {
        super.onResume()
        triggerAllSyncs()

        // Periodic foreground sync loop every 25 seconds (avoid saturating UI/network on tab navigation)
        syncJob?.cancel()
        syncJob = lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            while (true) {
                delay(25_000L)
                triggerAllSyncs()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        syncJob?.cancel()
        syncJob = null
    }

    private fun triggerAllSyncs() {
        try {
            com.kairo.app.feature.sync.SyncManager.triggerSync()
            com.kairo.app.feature.lists.data.ListRepository.fetchFromSupabase()
            com.kairo.app.feature.habits.data.HabitRepository.fetchFromSupabase()
        } catch (e: Throwable) {
            android.util.Log.e("MainActivity", "Error triggering background syncs: ${e.message}", e)
        }
    }
}

