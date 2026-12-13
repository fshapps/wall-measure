package com.wallmeasure.ui.measure

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallmeasure.ar.ArAvailabilityResult
import com.wallmeasure.ar.ArCoreAvailabilityChecker
import com.wallmeasure.ar.ArSessionManager
import com.wallmeasure.ar.HitTargetResolver
import com.wallmeasure.ar.gl.ArGlRenderer

/**
 * Single-screen live AR Wall & Section Measurer hosting the ARCore GLSurfaceView,
 * camera permission/ARCore guards, Compose HUD overlay, Save Scan dialog, and Saved Scans sheet.
 */
@Composable
fun ArMeasureScreen(
    viewModel: ArMeasureViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var arUnsupportedMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.onConsumeFeedback()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !hasCameraPermission -> {
                    BlockingNotice(
                        title = "Camera Permission Needed",
                        body = "WallMeasure uses your camera and ARCore to measure walls and sections in 3D.",
                        actionLabel = "Grant Camera Access",
                        onAction = { permissionLauncher.launch(Manifest.permission.CAMERA) }
                    )
                }

                arUnsupportedMessage != null -> {
                    BlockingNotice(
                        title = "ARCore Unavailable",
                        body = arUnsupportedMessage.orEmpty(),
                        actionLabel = "View Saved Scans (${uiState.savedScans.size})",
                        onAction = viewModel::onOpenSavedSheet
                    )
                }

                else -> {
                    val availabilityChecker = remember { ArCoreAvailabilityChecker() }
                    val sessionManager = remember { ArSessionManager() }
                    val hitResolver = remember { HitTargetResolver() }
                    val glRenderer = remember(context) {
                        ArGlRenderer(
                            context = context,
                            sessionManager = sessionManager,
                            hitTargetResolver = hitResolver,
                            onFrameUpdate = viewModel::onFrame
                        )
                    }

                    // Keep GL renderer overlay state synced with ViewModel state
                    LaunchedEffect(uiState.renderOverlayState) {
                        glRenderer.overlayState = uiState.renderOverlayState
                    }

                    var glSurfaceView by remember { mutableStateOf<GLSurfaceView?>(null) }

                    DisposableEffect(lifecycleOwner, activity) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> {
                                    if (activity != null) {
                                        when (val avail = availabilityChecker.ensureAvailable(activity)) {
                                            ArAvailabilityResult.Ready -> {
                                                sessionManager.resume(activity)
                                                    .onFailure { err ->
                                                        arUnsupportedMessage = err.message
                                                            ?: "Failed to start ARCore session."
                                                    }
                                                glSurfaceView?.onResume()
                                            }
                                            ArAvailabilityResult.InstallRequested -> Unit
                                            is ArAvailabilityResult.Unsupported -> {
                                                arUnsupportedMessage = avail.message
                                            }
                                        }
                                    }
                                }
                                Lifecycle.Event.ON_PAUSE -> {
                                    glSurfaceView?.onPause()
                                    sessionManager.pause()
                                    hitResolver.reset()
                                }
                                Lifecycle.Event.ON_DESTROY -> {
                                    sessionManager.close()
                                }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            glSurfaceView?.onPause()
                            sessionManager.close()
                        }
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                preserveEGLContextOnPause = true
                                setEGLContextClientVersion(2)
                                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                                setRenderer(glRenderer)
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glSurfaceView = this
                            }
                        }
                    )

                    MeasureHudOverlay(
                        state = uiState,
                        onPrimaryAction = viewModel::onPrimaryAction,
                        onStartAddSection = viewModel::onStartAddSection,
                        onUndo = viewModel::onUndo,
                        onReset = viewModel::onReset,
                        onToggleUnit = viewModel::onToggleUnit,
                        onOpenSavedSheet = viewModel::onOpenSavedSheet
                    )
                }
            }
        }
    }

    if (uiState.showSaveDialog) {
        SaveScanDialog(
            defaultName = viewModel.defaultScanName(),
            measurement = uiState.measurement,
            unit = uiState.unit,
            onDismiss = viewModel::onDismissSaveDialog,
            onConfirmSave = viewModel::onConfirmSave
        )
    }

    if (uiState.showSavedSheet) {
        SavedScansSheet(
            scans = uiState.savedScans,
            unit = uiState.unit,
            onDismiss = viewModel::onDismissSavedSheet,
            onRename = viewModel::onRenameSavedScan,
            onDelete = viewModel::onDeleteSavedScan,
            onCopiedFeedback = { msg ->
                viewModel.onDismissSavedSheet()
                // Surface clipboard confirmation via snackbar
                // Note: reuse ViewModel feedback pathway cleanly if needed
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun BlockingNotice(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onAction) {
            Text(actionLabel)
        }
    }
}
