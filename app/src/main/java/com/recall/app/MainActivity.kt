package com.recall.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.recall.app.core.media.MediaStoreScanner
import com.recall.app.core.media.PhotoIndexingWorker
import com.recall.app.core.ui.theme.RecallTheme
import com.recall.app.di.RecallContainer
import com.recall.app.feature.recall.RecallScreen
import com.recall.app.feature.recall.RecallViewModel
import com.recall.app.feature.snap.SnapScreen
import com.recall.app.feature.snap.SnapViewModel
import com.recall.app.feature.vault.VaultScreen
import com.recall.app.feature.vault.VaultViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RecallApplication).container
        setContent {
            RecallTheme {
                RecallAppShell(container = container)
            }
        }
    }
}

enum class RecallTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    RECALL("recall", "Recall", Icons.Rounded.AutoAwesome),
    SNAP("snap", "Snap", Icons.Rounded.CameraAlt),
    VAULT("vault", "Vault", Icons.Rounded.FolderSpecial)
}

private fun requiredMediaPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

@Composable
fun RecallAppShell(container: RecallContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val mediaPermission = remember { requiredMediaPermission() }
    var hasMediaPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, mediaPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMediaPermission = granted
        if (granted) {
            PhotoIndexingWorker.enqueueImmediateScan(context)
            PhotoIndexingWorker.enqueuePeriodicOrContentTriggeredScan(context)
        }
    }

    val recallViewModel: RecallViewModel = viewModel(
        factory = remember(container) {
            simpleFactory { container.createRecallViewModel() }
        }
    )
    val snapViewModel: SnapViewModel = viewModel(
        factory = remember(container) {
            simpleFactory { container.createSnapViewModel() }
        }
    )
    val vaultViewModel: VaultViewModel = viewModel(
        factory = remember(container) {
            simpleFactory { container.createVaultViewModel() }
        }
    )

    val indexingProgress by container.photoIndexer.progress.collectAsStateWithLifecycle()
    val indexingStatusText = remember(indexingProgress) {
        when {
            indexingProgress.isRunning && indexingProgress.total > 0 ->
                "Indexing ${indexingProgress.processed}/${indexingProgress.total}"
            indexingProgress.isRunning -> "Scanning last 30 days…"
            else -> null
        }
    }

    var pendingDeleteIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingDeleteIds.isNotEmpty()) {
            vaultViewModel.removeIdsFromIndex(pendingDeleteIds)
        }
        pendingDeleteIds = emptyList()
    }

    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission) {
            PhotoIndexingWorker.enqueuePeriodicOrContentTriggeredScan(context)
            if (!container.preferencesStore.hasCompletedInitialScan.value) {
                PhotoIndexingWorker.enqueueImmediateScan(context)
            }
        }
    }

    DisposableEffect(hasMediaPermission) {
        if (hasMediaPermission) {
            container.mediaObserverCoordinator.start()
        }
        onDispose {
            container.mediaObserverCoordinator.stop()
        }
    }

    val triggerScan: () -> Unit = remember(hasMediaPermission, context) {
        {
            if (hasMediaPermission) {
                PhotoIndexingWorker.enqueueImmediateScan(context, forceRescan = false)
            } else {
                mediaPermissionLauncher.launch(mediaPermission)
            }
        }
    }

    val handleRequestDeleteMedia: (List<String>, List<Long>) -> Unit = remember(context) {
        { uriStrings, ids ->
            val uris = uriStrings.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            val intentSender = MediaStoreScanner.createDeleteRequestIntentSender(context, uris)
            if (intentSender != null) {
                pendingDeleteIds = ids
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } else {
                scope.launch {
                    MediaStoreScanner.deleteMediaImages(context, uris)
                    vaultViewModel.removeIdsFromIndex(ids)
                }
            }
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                RecallTab.entries.forEach { tab ->
                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = RecallTab.RECALL.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(RecallTab.RECALL.route) {
                RecallScreen(
                    viewModel = recallViewModel,
                    isIndexing = indexingProgress.isRunning,
                    indexingStatusText = indexingStatusText,
                    hasMediaPermission = hasMediaPermission,
                    onRequestMediaPermission = { mediaPermissionLauncher.launch(mediaPermission) },
                    onTriggerScan = triggerScan
                )
            }
            composable(RecallTab.SNAP.route) {
                SnapScreen(
                    viewModel = snapViewModel
                )
            }
            composable(RecallTab.VAULT.route) {
                VaultScreen(
                    viewModel = vaultViewModel,
                    isIndexing = indexingProgress.isRunning,
                    indexingStatusText = indexingStatusText,
                    onTriggerRescan = triggerScan,
                    onRequestDeleteMedia = handleRequestDeleteMedia
                )
            }
        }
    }
}

private inline fun <reified T : ViewModel> simpleFactory(
    crossinline creator: () -> T
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
}
