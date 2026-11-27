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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.recall.app.core.media.MediaStoreScanner
import com.recall.app.core.media.PhotoIndexingWorker
import com.recall.app.core.ui.theme.RecallTheme
import com.recall.app.di.RecallContainer
import com.recall.app.feature.recall.RecallScreen
import com.recall.app.feature.recall.RecallViewModel
import com.recall.app.feature.snap.SnapScreen
import com.recall.app.feature.snap.SnapViewModel
import com.recall.app.feature.vault.HybridStatusCard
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

private object RecallRoutes {
    const val RECALL = "recall"
    const val SNAP = "snap"
    const val VAULT = "vault"
}

private fun requiredMediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasAnyMediaAccess(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
    ) {
        return true
    }
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecallAppShell(container: RecallContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()

    val mediaPermissions = remember { requiredMediaPermissions() }
    var hasMediaPermission by remember {
        mutableStateOf(hasAnyMediaAccess(context))
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = hasAnyMediaAccess(context)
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
            indexingProgress.isRunning -> "Scanning…"
            else -> null
        }
    }

    var showHybridStatusSheet by remember { mutableStateOf(false) }
    val telemetry by vaultViewModel.telemetry.collectAsStateWithLifecycle()
    val isCheckingOnDevice by vaultViewModel.isCheckingOnDevice.collectAsStateWithLifecycle()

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
                mediaPermissionLauncher.launch(mediaPermissions)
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

    NavHost(
        navController = navController,
        startDestination = RecallRoutes.RECALL,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(RecallRoutes.RECALL) {
            RecallScreen(
                viewModel = recallViewModel,
                isIndexing = indexingProgress.isRunning,
                indexingStatusText = indexingStatusText,
                hasMediaPermission = hasMediaPermission,
                onRequestMediaPermission = { mediaPermissionLauncher.launch(mediaPermissions) },
                onTriggerScan = triggerScan,
                onOpenSnap = {
                    navController.navigate(RecallRoutes.SNAP) {
                        launchSingleTop = true
                    }
                },
                onOpenLibrary = {
                    navController.navigate(RecallRoutes.VAULT) {
                        launchSingleTop = true
                    }
                },
                onOpenSettings = { showHybridStatusSheet = true }
            )
        }
        composable(RecallRoutes.SNAP) {
            SnapScreen(
                viewModel = snapViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(RecallRoutes.VAULT) {
            VaultScreen(
                viewModel = vaultViewModel,
                isIndexing = indexingProgress.isRunning,
                indexingStatusText = indexingStatusText,
                onTriggerRescan = triggerScan,
                onRequestDeleteMedia = handleRequestDeleteMedia,
                onNavigateBack = { navController.popBackStack() },
                onCategoryClick = { category ->
                    recallViewModel.onCategorySelected(category)
                    navController.popBackStack()
                }
            )
        }
    }

    if (showHybridStatusSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHybridStatusSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Privacy & AI Engine",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recall prioritizes private on-device AI and only uses cloud when needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                HybridStatusCard(
                    telemetry = telemetry,
                    isRefreshing = isCheckingOnDevice,
                    onRefreshStatus = vaultViewModel::refreshOnDeviceStatus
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
