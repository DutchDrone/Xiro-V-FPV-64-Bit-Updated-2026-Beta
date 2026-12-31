package nl.xiro.xplorerv

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.BackExitController
import nl.xiro.xplorerv.ui.KeepScreenOnPolicy
import nl.xiro.xplorerv.ui.camera.CameraFlightScreen
import nl.xiro.xplorerv.ui.camera.GalleryScreen
import nl.xiro.xplorerv.ui.fpv.FpvScreen
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import nl.xiro.xplorerv.ui.meer.MeerScreen
import nl.xiro.xplorerv.ui.locale.ProvideAppLocale
import nl.xiro.xplorerv.ui.theme.XiroTheme

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            val appViewModel: AppViewModel = viewModel()
            val fpvViewModel: FpvViewModel = viewModel()
            val settings by appViewModel.settings.collectAsStateWithLifecycle()
            val settingsReady by appViewModel.settingsReady.collectAsStateWithLifecycle()
            val fpvState by fpvViewModel.state.collectAsStateWithLifecycle()
            ProvideAppLocale(settings.language) {
                XiroTheme {
                    PreviousExitDialog()
                    when {
                        !settingsReady -> Box(Modifier.fillMaxSize())
                        !settings.hasChosenAppMode -> {
                            var pickerExitHint by remember { mutableStateOf(false) }
                            val pickerBack = remember { BackExitController() }
                            val pickerHint = stringResource(R.string.back_exit_hint)
                            val pickerScope = rememberCoroutineScope()
                            val pickerSnack = remember { SnackbarHostState() }
                            BackHandler {
                                when (pickerBack.onRootBack(SystemClock.elapsedRealtime())) {
                                    BackExitController.RootBackResult.HINT -> {
                                        pickerExitHint = true
                                        Toast.makeText(this@MainActivity, pickerHint, Toast.LENGTH_SHORT).show()
                                        pickerScope.launch { pickerSnack.showSnackbar(pickerHint) }
                                    }
                                    BackExitController.RootBackResult.EXIT -> finish()
                                }
                            }
                            Scaffold(
                                snackbarHost = { SnackbarHost(pickerSnack) },
                                contentWindowInsets = WindowInsets.systemBars,
                            ) { padding ->
                                Box(Modifier.padding(padding)) {
                                    nl.xiro.xplorerv.ui.AppModePickerScreen(
                                        language = settings.language,
                                        onLanguage = { appViewModel.setLanguage(it) },
                                        onChoose = { appViewModel.chooseAppMode(it) },
                                    )
                                    if (pickerExitHint) {
                                        Text(pickerHint, modifier = Modifier.testTag("back-exit-hint"))
                                    }
                                }
                            }
                        }
                        else -> MainTabs(
                            settings = settings,
                            fpvState = fpvState,
                            appViewModel = appViewModel,
                            fpvViewModel = fpvViewModel,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun PreviousExitDialog() {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        var report by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            report = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                nl.xiro.xplorerv.diag.CrashLogStore.pendingDialogText(context)
            }
        }
        val text = report ?: return
        AlertDialog(
            onDismissRequest = {
                nl.xiro.xplorerv.diag.CrashLogStore.markDialogSeen(context)
                report = null
            },
            title = { Text(stringResource(R.string.crash_dialog_title)) },
            text = { Text(text.take(4000)) },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(text))
                }) { Text(stringResource(R.string.crash_dialog_copy)) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                        }
                        startActivity(android.content.Intent.createChooser(send, null))
                    }) { Text(stringResource(R.string.crash_dialog_share)) }
                    TextButton(onClick = {
                        nl.xiro.xplorerv.diag.CrashLogStore.markDialogSeen(context)
                        report = null
                    }) { Text(stringResource(R.string.crash_dialog_close)) }
                }
            },
        )
    }

    @Composable
    private fun MainTabs(
        settings: nl.xiro.xplorerv.data.AppSettings,
        fpvState: nl.xiro.xplorerv.ui.fpv.FpvUiState,
        appViewModel: AppViewModel,
        fpvViewModel: FpvViewModel,
    ) {
                    var tab by remember { mutableIntStateOf(0) }
                    var askedPermissions by remember { mutableStateOf(false) }
                    var fpvFullscreen by remember { mutableStateOf(false) }
                    var recordingExitOpen by remember { mutableStateOf(false) }
                    var exitHintVisible by remember { mutableStateOf(false) }
                    val backExit = remember { BackExitController() }
                    val snackbarHostState = remember { SnackbarHostState() }
                    val scope = rememberCoroutineScope()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    var foreground by remember {
                        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
                    }
                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, _ ->
                            foreground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }
                    val hintText = stringResource(R.string.back_exit_hint)
                    val wifi by appViewModel.wifi.collectAsStateWithLifecycle()

                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions(),
                    ) {
                        appViewModel.refreshWifi()
                    }

                    LaunchedEffect(Unit) {
                        if (!askedPermissions) {
                            askedPermissions = true
                            permissionLauncher.launch(requiredPermissions())
                        }
                        appViewModel.refreshWifi()
                    }

                    LaunchedEffect(tab) {
                        fpvViewModel.setFlyTabVisible(tab == 0)
                        if (tab != 0) {
                            fpvFullscreen = false
                            backExit.reset()
                            exitHintVisible = false
                            recordingExitOpen = false
                        }
                    }

                    LaunchedEffect(foreground, settings.rtspUrl, settings.cameraIp) {
                        fpvViewModel.setActivityStarted(foreground)
                        fpvViewModel.startRtspWatch()
                        fpvViewModel.syncRtsp(settings)
                    }

                    LaunchedEffect(Unit) {
                        while (true) {
                            fpvViewModel.onDownloadActiveChanged(
                                (this@MainActivity.application as nl.xiro.xplorerv.XiroApp).sdDownloadActive.get(),
                            )
                            kotlinx.coroutines.delay(400)
                        }
                    }

                    DisposableEffect(tab, foreground) {
                        if (KeepScreenOnPolicy.shouldKeepAwake(tab, foreground)) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                        onDispose {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }

                    BackHandler {
                        when {
                            recordingExitOpen -> recordingExitOpen = false
                            tab != 0 -> tab = 0
                            fpvState.recordingGuess -> recordingExitOpen = true
                            else -> when (backExit.onRootBack(SystemClock.elapsedRealtime())) {
                                BackExitController.RootBackResult.HINT -> {
                                    exitHintVisible = true
                                    Toast.makeText(this@MainActivity, hintText, Toast.LENGTH_SHORT).show()
                                    scope.launch { snackbarHostState.showSnackbar(hintText) }
                                }
                                BackExitController.RootBackResult.EXIT -> finish()
                            }
                        }
                    }

                    val hideChrome = tab == 0 && fpvFullscreen
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.systemBars,
                        bottomBar = {
                            if (!hideChrome) {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = tab == 0,
                                        onClick = { tab = 0 },
                                        icon = {
                                            Icon(
                                                painterResource(R.drawable.ic_fpv),
                                                contentDescription = stringResource(R.string.tab_fly),
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_fly)) },
                                    )
                                    NavigationBarItem(
                                        selected = tab == 1,
                                        onClick = { tab = 1 },
                                        icon = {
                                            Icon(
                                                painterResource(R.drawable.ic_record),
                                                contentDescription = stringResource(R.string.tab_camera),
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_camera)) },
                                    )
                                    NavigationBarItem(
                                        selected = tab == 2,
                                        onClick = { tab = 2 },
                                        icon = {
                                            Icon(
                                                painterResource(R.drawable.ic_photo),
                                                contentDescription = stringResource(R.string.tab_sd),
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_sd)) },
                                    )
                                    NavigationBarItem(
                                        selected = tab == 3,
                                        onClick = { tab = 3 },
                                        icon = {
                                            Icon(
                                                painterResource(R.drawable.ic_more),
                                                contentDescription = stringResource(R.string.tab_options),
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_options)) },
                                    )
                                }
                            }
                        },
                    ) { padding ->
                        Box(Modifier.padding(if (hideChrome) PaddingValues() else padding)) {
                            when (tab) {
                                0 -> FpvScreen(
                                    settings = settings,
                                    fullscreen = fpvFullscreen,
                                    onFullscreenChange = { fpvFullscreen = it },
                                    onOpenTelemetry = { tab = 3 },
                                    viewModel = fpvViewModel,
                                )
                                1 -> CameraFlightScreen(settings)
                                2 -> GalleryScreen(settings, recordingGuess = fpvState.recordingGuess)
                                else -> MeerScreen(
                                    settings = settings,
                                    wifi = wifi,
                                    onRefreshWifi = { appViewModel.refreshWifi() },
                                    onOpenFpv = { tab = 0 },
                                )
                            }
                            if (exitHintVisible) {
                                Text(
                                    hintText,
                                    modifier = Modifier.testTag("back-exit-hint"),
                                )
                            }
                        }
                    }

                    if (recordingExitOpen) {
                        BackHandler { recordingExitOpen = false }
                        AlertDialog(
                            onDismissRequest = { recordingExitOpen = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        fpvViewModel.toggleRecord(settings, start = false)
                                        recordingExitOpen = false
                                        finish()
                                    },
                                    modifier = Modifier.testTag("back-exit-stop"),
                                ) { Text(stringResource(R.string.back_exit_stop)) }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { recordingExitOpen = false },
                                    modifier = Modifier.testTag("back-exit-stay"),
                                ) { Text(stringResource(R.string.back_exit_stay)) }
                            },
                            title = { Text(stringResource(R.string.back_exit_title)) },
                            text = { Text(stringResource(R.string.back_exit_body)) },
                            modifier = Modifier.testTag("back-exit-dialog"),
                        )
                    }
    }

    override fun onStart() {
        super.onStart()
        val fpv = ViewModelProvider(this)[FpvViewModel::class.java]
        fpv.setActivityStarted(true)
        fpv.startRtspWatch()
        fpv.syncRtsp()
        fpv.startUdp6800()
    }

    override fun onStop() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { ViewModelProvider(this)[FpvViewModel::class.java].setActivityStarted(false) }
        runCatching { (application as XiroApp).rtspSession.stopRelease(intentional = true) }
        runCatching { (application as XiroApp).flightWifiLock.releaseAll() }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { (application as XiroApp).voiceAlerts.shutdown() }
        runCatching { (application as XiroApp).gpsStore.hide() }
        runCatching { (application as XiroApp).flightSafety.finishSession() }
        runCatching { (application as XiroApp).rtspSession.stopRelease(intentional = true) }
        runCatching { (application as XiroApp).flightWifiLock.releaseAll() }
        super.onDestroy()
    }

    private fun requiredPermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            list += Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            list += Manifest.permission.ACCESS_FINE_LOCATION
            list += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT <= 28) {
            list += Manifest.permission.WRITE_EXTERNAL_STORAGE
            list += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return list.toTypedArray()
    }
}
