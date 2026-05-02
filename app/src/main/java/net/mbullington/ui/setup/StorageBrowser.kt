package net.mbullington.ui.setup

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageVolume(
    val name: String,
    val path: File
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun StorageBrowser(
    onFolderSelected: (File) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current

    var storageVolumes by remember { mutableStateOf<List<StorageVolume>>(emptyList()) }
    var currentPath by remember { mutableStateOf<File?>(null) }
    var folders by remember { mutableStateOf<List<File>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // Load storage volumes on first composition
    LaunchedEffect(Unit) {
        isLoading = true
        storageVolumes = withContext(Dispatchers.IO) {
            getStorageVolumes(context)
        }
        isLoading = false
    }

    // Load folders when path changes
    LaunchedEffect(currentPath) {
        if (currentPath != null) {
            isLoading = true
            folders = withContext(Dispatchers.IO) {
                currentPath?.listFiles()
                    ?.filter { it.isDirectory && !it.name.startsWith(".") }
                    ?.sortedBy { it.name.lowercase() }
                    ?: emptyList()
            }
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (currentPath == null) "Select Storage" else currentPath!!.name.ifEmpty { currentPath!!.absolutePath },
                style = MaterialTheme.typography.headlineMedium
            )

            Row {
                if (currentPath != null) {
                    Button(onClick = {
                        val parent = currentPath?.parentFile
                        if (parent != null && storageVolumes.any { parent.absolutePath.startsWith(it.path.absolutePath) }) {
                            currentPath = parent
                        } else {
                            currentPath = null
                        }
                    }) {
                        Text("Back")
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                }

                if (currentPath != null) {
                    Button(onClick = { onFolderSelected(currentPath!!) }) {
                        Text("Select This Folder")
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Button(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Current path breadcrumb
        if (currentPath != null) {
            Text(
                text = currentPath!!.absolutePath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Content
        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Loading...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
            currentPath == null -> {
                // Show storage volumes
                if (storageVolumes.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "No storage found",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Please connect a USB drive and try again",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(storageVolumes, key = { it.path.absolutePath }) { volume ->
                            StorageCard(
                                name = volume.name,
                                path = volume.path.absolutePath,
                                onClick = { currentPath = volume.path }
                            )
                        }
                    }
                }
            }
            else -> {
                // Show folder contents
                if (folders.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "No subfolders",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "You can select this folder or go back",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(folders, key = { it.absolutePath }) { folder ->
                            FolderCard(
                                name = folder.name,
                                onClick = { currentPath = folder }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun StorageCard(
    name: String,
    path: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FolderCard(
    name: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private fun getStorageVolumes(context: Context): List<StorageVolume> {
    val volumes = mutableListOf<StorageVolume>()
    val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager

    // Use getExternalFilesDirs to detect mounted volumes, then extract the root path
    val externalDirs = context.getExternalFilesDirs(null)
    for (dir in externalDirs) {
        if (dir == null) continue

        val path = dir.absolutePath
        val androidIndex = path.indexOf("/Android/")
        if (androidIndex > 0) {
            val storageRoot = File(path.substring(0, androidIndex))
            if (storageRoot.exists() && storageRoot.canRead()) {
                val volumeInfo = try {
                    storageManager.getStorageVolume(dir)
                } catch (e: Exception) {
                    null
                }

                val name = when {
                    volumeInfo?.isPrimary == true -> "Internal Storage"
                    volumeInfo?.isRemovable == true -> "USB: ${storageRoot.name}"
                    path.contains("/emulated/") -> "Internal Storage"
                    else -> "USB: ${storageRoot.name}"
                }

                if (!volumes.any { it.path.absolutePath == storageRoot.absolutePath }) {
                    volumes.add(StorageVolume(name, storageRoot))
                }
            }
        }
    }

    // Fallback
    if (volumes.isEmpty()) {
        val primaryExternal = Environment.getExternalStorageDirectory()
        if (primaryExternal.canRead()) {
            volumes.add(StorageVolume("Internal Storage", primaryExternal))
        }
    }

    return volumes.distinctBy { it.path.absolutePath }
}
