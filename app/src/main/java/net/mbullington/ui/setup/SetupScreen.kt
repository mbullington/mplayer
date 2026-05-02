package net.mbullington.ui.setup

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import net.mbullington.data.StoragePreferences

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SetupScreen(
    storagePreferences: StoragePreferences,
    onSetupComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showBrowser by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember {
        mutableStateOf(checkStoragePermission(context))
    }

    // For MANAGE_EXTERNAL_STORAGE, we need to launch Settings
    val manageStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Check permission again when returning from Settings.
        hasPermission = checkStoragePermission(context)
        permissionMessage = if (hasPermission) {
            null
        } else {
            "File access is still disabled. Turn on full file access for mplayer, then come back."
        }
    }

    // For legacy permissions (Android 10 and below)
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.all { it }
        permissionMessage = if (hasPermission) {
            null
        } else {
            "Storage permission was not granted. mplayer cannot scan your USB drive without it."
        }
    }

    if (showBrowser) {
        StorageBrowser(
            onFolderSelected = { folder ->
                scope.launch {
                    storagePreferences.setLibraryPath(folder.absolutePath)
                    onSetupComplete()
                }
            },
            onCancel = { showBrowser = false }
        )
    } else {
        Surface(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Welcome to mplayer",
                    style = MaterialTheme.typography.displayMedium
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (hasPermission) {
                        "Choose your USB library folder to get started"
                    } else {
                        "Grant file access so mplayer can scan your USB drive"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(48.dp))

                Button(
                    onClick = {
                        hasPermission = checkStoragePermission(context)
                        permissionMessage = null

                        if (hasPermission) {
                            showBrowser = true
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            // Android 11+: broad file access is required for the custom USB browser.
                            val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            val generalIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

                            when {
                                appIntent.resolveActivity(context.packageManager) != null -> {
                                    try {
                                        manageStorageLauncher.launch(appIntent)
                                    } catch (e: ActivityNotFoundException) {
                                        Log.w("SetupScreen", "App file access settings not found", e)
                                        permissionMessage = "Open Android TV Settings and enable full file access for mplayer."
                                    }
                                }
                                generalIntent.resolveActivity(context.packageManager) != null -> {
                                    try {
                                        manageStorageLauncher.launch(generalIntent)
                                    } catch (e: ActivityNotFoundException) {
                                        Log.w("SetupScreen", "General file access settings not found", e)
                                        permissionMessage = "Open Android TV Settings and enable full file access for mplayer."
                                    }
                                }
                                else -> {
                                    Log.w("SetupScreen", "No file access settings available")
                                    permissionMessage = "This TV did not expose the file access settings screen. Enable full file access for mplayer in Android TV Settings."
                                }
                            }
                        } else {
                            // Android 10 and below: Use runtime permissions.
                            permissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
                        }
                    }
                ) {
                    Text(if (hasPermission) "Choose Library Folder" else "Grant File Access")
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = if (hasPermission) {
                        "Select the root folder containing your Films, Movies, and Shows folders"
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        "On the next screen, enable full file access for mplayer, then return here."
                    } else {
                        "Storage permission is required to browse your USB drive."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )

                if (!hasPermission) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            hasPermission = checkStoragePermission(context)
                            permissionMessage = if (hasPermission) null else "File access is still disabled."
                        }
                    ) {
                        Text("I've Granted Access")
                    }
                }

                permissionMessage?.let { message ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private fun checkStoragePermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // Android 11+: Check MANAGE_EXTERNAL_STORAGE
        Environment.isExternalStorageManager()
    } else {
        // Android 10 and below
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}
