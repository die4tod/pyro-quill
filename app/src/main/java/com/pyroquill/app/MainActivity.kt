package com.pyroquill.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import com.pyroquill.app.data.ThemeMode
import com.pyroquill.app.ocr.ScanMode
import com.pyroquill.app.ui.AppTab
import com.pyroquill.app.ui.MainViewModel
import com.pyroquill.app.ui.components.HomeSkeletonScreen
import com.pyroquill.app.ui.screens.HistoryScreen
import com.pyroquill.app.ui.screens.HomeScreen
import com.pyroquill.app.ui.screens.PreviewScreen
import com.pyroquill.app.ui.screens.PrinterScreen
import com.pyroquill.app.ui.screens.SettingsScreen
import com.pyroquill.app.ui.theme.PyroColors
import com.pyroquill.app.ui.theme.PyroQuillTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val isDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window
                    if (window != null) {
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !isDark
                        controller.isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            PyroQuillTheme(darkTheme = isDark) {
                PyroQuillApp(viewModel = viewModel, isDarkTheme = isDark)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        if (intent.action == Intent.ACTION_SEND &&
            (intent.type?.startsWith("image/") == true || intent.type == "*/*")
        ) {
            val imageUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (imageUri != null) {
                intent.action = null
                viewModel.processImageUri(imageUri, ScanMode.AUTO)
            }
        }
    }
}

@Composable
private fun PyroQuillApp(
    viewModel: MainViewModel,
    isDarkTheme: Boolean
) {
    val settings by viewModel.settings.collectAsState()
    val history by viewModel.history.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val editingReceipt by viewModel.editingReceipt.collectAsState()
    val isInitialLoading by viewModel.isInitialLoading.collectAsState()
    val loadingState by viewModel.loadingState.collectAsState()
    val autoConfirmState by viewModel.autoConfirmState.collectAsState()
    val pairedDevices by viewModel.pairedDevices.collectAsState()
    val printerStatus by viewModel.printerStatus.collectAsState()
    val isPrinting by viewModel.isPrinting.collectAsState()
    val testingConnection by viewModel.testingConnection.collectAsState()
    val testConnectionResult by viewModel.testConnectionResult.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingScanMode by remember { mutableStateOf(ScanMode.TRF) }
    var hasBtPerms by remember { mutableStateOf(viewModel.printerManager.hasRequiredPermissions()) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val scanImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.processImageUri(uri, pendingScanMode)
        }
    }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateLogoFromUri(uri)
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasBtPerms = viewModel.printerManager.hasRequiredPermissions()
        if (hasBtPerms) {
            viewModel.refreshPairedDevices(silent = false)
        } else {
            viewModel.emitMessage("Izin Bluetooth ditolak")
        }
    }

    val previewRecord = editingReceipt
    BackHandler(enabled = previewRecord != null) {
        viewModel.closePreview()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (previewRecord == null) {
                NavigationBar(containerColor = PyroColors.Surface) {
                    NavigationBarItem(
                        selected = currentTab == AppTab.HOME,
                        onClick = { viewModel.selectTab(AppTab.HOME) },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                        label = { Text("Beranda") }
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.HISTORY,
                        onClick = { viewModel.selectTab(AppTab.HISTORY) },
                        icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                        label = { Text("Riwayat") }
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.PRINTER,
                        onClick = {
                            hasBtPerms = viewModel.printerManager.hasRequiredPermissions()
                            viewModel.selectTab(AppTab.PRINTER)
                        },
                        icon = { Icon(Icons.Rounded.Print, contentDescription = null) },
                        label = { Text("Printer") }
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.SETTINGS,
                        onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        label = { Text("Pengaturan") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            if (previewRecord != null) {
                PreviewScreen(
                    record = previewRecord,
                    settings = settings,
                    printerStatus = printerStatus,
                    isPrinting = isPrinting,
                    onBack = viewModel::closePreview,
                    onSelectTemplate = viewModel::selectTemplate,
                    onUpdateField = viewModel::updateSingleField,
                    onSaveFullEdit = viewModel::saveEditedReceipt,
                    onShare = viewModel::shareCurrentReceipt,
                    onPrint = viewModel::printCurrentReceipt
                )
            } else {
                Crossfade(
                    targetState = isInitialLoading,
                    animationSpec = tween(durationMillis = 100),
                    label = "initialLoading"
                ) { loading ->
                    if (loading) {
                        HomeSkeletonScreen(isDark = isDarkTheme)
                    } else {
                        when (currentTab) {
                            AppTab.HOME -> HomeScreen(
                                settings = settings,
                                history = history,
                                printerStatus = printerStatus,
                                loadingState = loadingState,
                                autoConfirmState = autoConfirmState,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = { viewModel.toggleDarkMode(isDarkTheme) },
                                onScanClick = { mode ->
                                    pendingScanMode = mode
                                    scanImagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onCreateManual = viewModel::createManualReceipt,
                                onOpenReceipt = viewModel::openReceiptInPreview,
                                onGoHistory = { viewModel.selectTab(AppTab.HISTORY) },
                                onGoPrinter = {
                                    hasBtPerms = viewModel.printerManager.hasRequiredPermissions()
                                    viewModel.selectTab(AppTab.PRINTER)
                                },
                                onGoSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                onConfirmAuto = viewModel::confirmAutoResult,
                                onSwitchToTypePicker = viewModel::showAutoTypePicker,
                                onBackToAutoConfirm = viewModel::showAutoConfirmCard,
                                onChooseAutoType = viewModel::chooseAutoType,
                                onDismissAuto = viewModel::dismissAutoDialog
                            )
                            AppTab.HISTORY -> HistoryScreen(
                                history = history,
                                onOpenReceipt = viewModel::openReceiptInPreview,
                                onDeleteReceipt = viewModel::deleteHistoryItem
                            )
                            AppTab.PRINTER -> PrinterScreen(
                                settings = settings,
                                printerStatus = printerStatus,
                                pairedDevices = pairedDevices,
                                hasBtPermissions = hasBtPerms,
                                isBtEnabled = viewModel.printerManager.isBluetoothEnabled(),
                                onRequestPermissions = {
                                    btPermissionLauncher.launch(viewModel.printerManager.requiredPermissions())
                                },
                                onRefreshDevices = {
                                    hasBtPerms = viewModel.printerManager.hasRequiredPermissions()
                                    if (!hasBtPerms) {
                                        btPermissionLauncher.launch(viewModel.printerManager.requiredPermissions())
                                    } else {
                                        viewModel.refreshPairedDevices(silent = false)
                                    }
                                },
                                onConnectDevice = viewModel::connectPrinter,
                                onReconnectSaved = viewModel::reconnectSavedPrinter,
                                onTestPrint = viewModel::testPrint,
                                onForgetPrinter = viewModel::forgetPrinter
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                testingConnection = testingConnection,
                                testConnectionResult = testConnectionResult,
                                onSelectThemeMode = viewModel::setThemeMode,
                                onSelectParseMode = viewModel::setParseMode,
                                onSaveSettings = viewModel::saveSettings,
                                onTestApiConnection = viewModel::testApiConnection,
                                onClearTestResult = viewModel::clearTestConnectionResult,
                                onPickLogo = {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemoveLogo = viewModel::removeLogo
                            )
                        }
                    }
                }
            }
        }
    }
}
