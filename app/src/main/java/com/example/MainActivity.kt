package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.GoogleAuthHelper
import com.example.model.BroadcastState
import com.example.model.LayerType
import com.example.notifications.FcmTopicHelper
import com.example.ui.StudioScreen
import com.example.ui.StudioViewModel
import com.example.ui.theme.LiveStudioProTheme
import com.example.util.LocalAppLanguage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val useDark = when (uiState.themeMode) {
                com.example.model.AppThemeMode.DARK -> true
                com.example.model.AppThemeMode.LIGHT -> false
                com.example.model.AppThemeMode.SYSTEM -> systemDark
            }
            DisposableEffect(useDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }
            val scope = rememberCoroutineScope()
            LiveStudioProTheme(
                themeMode = uiState.themeMode,
                accentPreset = uiState.accentPreset,
            ) {
                CompositionLocalProvider(LocalAppLanguage provides uiState.appLanguage) {
                val broadcastState by studioViewModel.broadcastState.collectAsStateWithLifecycle()
                val screenPreviewBitmap by studioViewModel.screenPreviewBitmap.collectAsStateWithLifecycle()
                val isScreenCaptureActive by studioViewModel.isScreenCaptureActive.collectAsStateWithLifecycle()
                val screenCaptureState by studioViewModel.screenCaptureState.collectAsStateWithLifecycle()
                val videoPlaybackState by studioViewModel.videoPlaybackState.collectAsStateWithLifecycle()
                val networkHealth by studioViewModel.networkHealth.collectAsStateWithLifecycle()
                val recordingState by studioViewModel.recordingState.collectAsStateWithLifecycle()
                val recordings by studioViewModel.recordings.collectAsStateWithLifecycle()

                var pendingLayerImageType by remember { mutableStateOf<LayerType?>(null) }

                // Sync runtime permissions on launch & attempt silent Google Credential Manager sign-in
                LaunchedEffect(Unit) {
                    studioViewModel.updatePermissionStates(
                        cameraGranted = hasPermission(Manifest.permission.CAMERA),
                        micGranted = hasPermission(Manifest.permission.RECORD_AUDIO),
                    )
                    val restored = GoogleAuthHelper.attemptAutoSignIn(this@MainActivity)
                    if (restored.isSignedIn) {
                        studioViewModel.onSignedInAccount(restored)
                    }
                    FcmTopicHelper.subscribeDefaultTopics(this@MainActivity)
                }

                // Keep screen awake during live broadcast, recording, or active screen capture
                val keepAwake = broadcastState is BroadcastState.Live || isScreenCaptureActive || recordingState.isRecording
                DisposableEffect(keepAwake) {
                    if (keepAwake) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                val screenCaptureLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    val data = result.data
                    if (result.resultCode == Activity.RESULT_OK && data != null) {
                        studioViewModel.onScreenCaptureResult(result.resultCode, data)
                    } else {
                        studioViewModel.onScreenCapturePermissionDenied()
                    }
                }

                var pendingScreenCaptureAfterPerms by remember { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    val micOk = results[Manifest.permission.RECORD_AUDIO] ?: hasPermission(Manifest.permission.RECORD_AUDIO)
                    studioViewModel.updatePermissionStates(
                        cameraGranted = results[Manifest.permission.CAMERA] ?: hasPermission(Manifest.permission.CAMERA),
                        micGranted = micOk,
                    )
                    if (pendingScreenCaptureAfterPerms) {
                        pendingScreenCaptureAfterPerms = false
                        if (!micOk) studioViewModel.onCaptureMicPermissionDenied()
                        val projectionMgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        studioViewModel.onScreenCaptureConsentLaunching()
                        screenCaptureLauncher.launch(projectionMgr.createScreenCaptureIntent())
                    }
                }

                // Zero-permission Android Photo Picker for image source & logo/image layers
                val mediaSourcePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    uri?.let {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                it,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        studioViewModel.setMediaSourceUri(it.toString())
                    }
                }

                // Android Storage Access Framework (SAF) picker for durable MP4 playlist persistence across restarts
                val localVideoPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            }
                        }
                        studioViewModel.addLocalVideos(uris)
                    }
                }

                // Zero-permission SAF audio picker for Background Music Deck
                val bgmAudioPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    uri?.let {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                it,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        studioViewModel.setBgmUri(it)
                    }
                }

                val layerImagePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    val type = pendingLayerImageType
                    pendingLayerImageType = null
                    if (uri != null && type != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        val selectedLayer = uiState.layers.firstOrNull { it.id == uiState.selectedLayerId }
                        if (selectedLayer != null && selectedLayer.type == type && selectedLayer.imageUriString != null) {
                            studioViewModel.updateLayer(selectedLayer.copy(imageUriString = uri.toString()))
                        } else {
                            studioViewModel.addLayer(type, imageUriString = uri.toString())
                        }
                    } else if (type != null) {
                        studioViewModel.addLayer(type, imageUriString = null)
                    }
                }

                fun requestCapturePermissionsThenScreen() {
                    val perms = buildList {
                        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                        ) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    if (perms.isNotEmpty()) {
                        pendingScreenCaptureAfterPerms = true
                        permissionLauncher.launch(perms.toTypedArray())
                    } else {
                        val projectionMgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        studioViewModel.onScreenCaptureConsentLaunching()
                        screenCaptureLauncher.launch(projectionMgr.createScreenCaptureIntent())
                    }
                }

                StudioScreen(
                    uiState = uiState,
                    broadcastState = broadcastState,
                    screenPreviewBitmap = screenPreviewBitmap,
                    isScreenCaptureActive = isScreenCaptureActive,
                    screenCaptureState = screenCaptureState,
                    videoPlaybackState = videoPlaybackState,
                    viewModel = studioViewModel,
                    onRequestScreenCapture = { requestCapturePermissionsThenScreen() },
                    onOpenExternalUrl = { url -> openExternalFacebookUrl(url) },
                    onRequestCameraPermission = {
                        val perms = buildList {
                            add(Manifest.permission.CAMERA)
                            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
                        }
                        permissionLauncher.launch(perms.toTypedArray())
                    },
                    onPickMediaImage = {
                        mediaSourcePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onPickLocalVideos = {
                        localVideoPicker.launch(arrayOf("video/mp4", "video/*"))
                    },
                    onPickImageForLayer = { type ->
                        pendingLayerImageType = type
                        layerImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    networkHealth = networkHealth,
                    recordingState = recordingState,
                    recordings = recordings,
                    onPickBgmAudio = { bgmAudioPicker.launch(arrayOf("audio/*")) },
                    onPlayRecording = { path -> launchRecordingIntent(path, share = false) },
                    onShareRecording = { path -> launchRecordingIntent(path, share = true) },
                    onSignInGoogle = {
                        scope.launch {
                            GoogleAuthHelper.signInInteractive(this@MainActivity)
                                .onSuccess { studioViewModel.onSignedInAccount(it) }
                                .onFailure { err ->
                                    studioViewModel.onSignedInAccount(
                                        uiState.authAccount.copy(lastError = err.message.orEmpty()),
                                    )
                                }
                        }
                    },
                    onSignOutGoogle = {
                        scope.launch {
                            GoogleAuthHelper.signOut(this@MainActivity)
                            studioViewModel.onSignedInAccount(com.example.model.AuthAccountState())
                        }
                    },
                )
                }
            }
        }
    }

    private fun launchRecordingIntent(filePath: String, share: Boolean) {
        runCatching {
            val file = File(filePath)
            if (!file.exists()) return
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = if (share) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "video/mp4")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            startActivity(Intent.createChooser(intent, if (share) "Share Recording" else "Play Recording"))
        }
    }

    private fun openExternalFacebookUrl(url: String) {
        if (!com.example.util.ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally(url)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }.onFailure { err ->
            studioViewModel.broadcastEngine.reportScreenCaptureError("Could not open external app/browser: ${err.message}")
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
