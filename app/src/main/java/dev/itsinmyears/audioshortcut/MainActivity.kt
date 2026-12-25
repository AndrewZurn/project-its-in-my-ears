package dev.itsinmyears.audioshortcut

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.itsinmyears.audioshortcut.audio.ActiveOutputState
import dev.itsinmyears.audioshortcut.audio.AutoSwitchCoordinator
import dev.itsinmyears.audioshortcut.audio.OutputSwitcherAccessibilityService
import dev.itsinmyears.audioshortcut.domain.AppHost
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.PinShortcutOutcome
import dev.itsinmyears.audioshortcut.domain.SaveDeviceResult
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.ShortcutPinningController
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import dev.itsinmyears.audioshortcut.ui.AccessibleActionScreen
import dev.itsinmyears.audioshortcut.ui.AddBluetoothDeviceDialog
import dev.itsinmyears.audioshortcut.ui.DiagnosticsSheet
import dev.itsinmyears.audioshortcut.ui.HelpScreen
import dev.itsinmyears.audioshortcut.ui.RemoveBluetoothDeviceDialog
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class Screen {
    MAIN,
    HELP,
    DIAGNOSTICS,
}

/** Main accessible UI entry activity for media audio switching, shortcut setup, help, and diagnostics. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appHost = (application as? AppHost) ?: PreviewFallbackHost
        setContent {
            AccessibleTheme {
                AudioOutputAppContent(appHost = appHost)
            }
        }
    }
}

@Composable
private fun AudioOutputAppContent(appHost: AppHost) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val environmentState by remember(appHost) {
        appHost.observeEnvironmentState()
    }.collectAsStateWithLifecycle(initialValue = AudioEnvironmentState())
    val savedDevices by remember(appHost) {
        appHost.savedDeviceStore.observeDevices()
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeOutputFlow = remember {
        AutoSwitchCoordinator.activeCoordinator?.activeOutput ?: flowOf<ActiveOutputState?>(null)
    }
    val rawActiveOutput by activeOutputFlow.collectAsStateWithLifecycle(initialValue = null)
    val activeOutput = remember(rawActiveOutput, environmentState.connectedBluetoothDevices) {
        val current = rawActiveOutput
        if (current?.kind == dev.itsinmyears.audioshortcut.audio.AutoSwitchTargetKind.BLUETOOTH_DEVICE &&
            environmentState.connectedBluetoothDevices.isEmpty()
        ) {
            null
        } else {
            current
        }
    }

    var currentScreen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    var lastSwitchResult by remember { mutableStateOf<SwitchResult?>(null) }
    var lastActionTarget by remember { mutableStateOf<AudioRouteTarget?>(null) }
    var lastActionLabel by remember { mutableStateOf<String?>(null) }
    var isSwitching by remember { mutableStateOf(false) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var addDeviceError by remember { mutableStateOf<String?>(null) }
    var devicePendingRemoval by remember { mutableStateOf<SavedBluetoothDevice?>(null) }
    var pinningSupported by remember(appHost) {
        mutableStateOf(appHost.shortcutPinningController.isPinningSupported())
    }
    var pinStatusMessage by remember { mutableStateOf<String?>(null) }
    var diagnosticReport by remember(appHost) {
        mutableStateOf(appHost.buildDiagnosticReport())
    }
    var autoSwitchEnabled by remember(context) {
        mutableStateOf(OutputSwitcherAccessibilityService.isEnabled(context))
    }
    var autoSwitchStatusMessage by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                autoSwitchEnabled = OutputSwitcherAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val connectedSuggestions = remember(environmentState.connectedBluetoothDevices, savedDevices) {
        environmentState.connectedBluetoothDevices.filter { detected ->
            savedDevices.none { saved ->
                saved.name.equals(detected.name, ignoreCase = true) ||
                    saved.matchProductName?.equals(detected.name, ignoreCase = true) == true
            }
        }
    }

    BackHandler(enabled = currentScreen != Screen.MAIN) {
        currentScreen = Screen.MAIN
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)

        when (currentScreen) {
            Screen.MAIN -> {
                AccessibleActionScreen(
                    environmentState = environmentState,
                    lastSwitchResult = lastSwitchResult,
                    lastActionTarget = lastActionTarget,
                    lastActionLabel = lastActionLabel,
                    savedDevices = savedDevices,
                    pinningSupported = pinningSupported,
                    pinStatusMessage = pinStatusMessage,
                    onPhoneSpeakerClick = {
                        if (!isSwitching) {
                            scope.launch {
                                isSwitching = true
                                try {
                                    lastActionTarget = AudioRouteTarget.PHONE_SPEAKER
                                    lastActionLabel = null
                                    lastSwitchResult = appHost.audioOutputController.switchToPhoneSpeaker()
                                } finally {
                                    isSwitching = false
                                }
                            }
                        }
                    },
                    onHearingAidsClick = {
                        if (!isSwitching) {
                            scope.launch {
                                isSwitching = true
                                try {
                                    lastActionTarget = AudioRouteTarget.HEARING_AIDS
                                    lastActionLabel = null
                                    lastSwitchResult = appHost.audioOutputController.switchToHearingAids()
                                } finally {
                                    isSwitching = false
                                }
                            }
                        }
                    },
                    onSavedDeviceClick = { device, isLikelyConnected ->
                        if (!isSwitching) {
                            scope.launch {
                                isSwitching = true
                                try {
                                    lastActionTarget = null
                                    lastActionLabel = device.name
                                    lastSwitchResult = appHost.audioOutputController.switchToBluetoothDevice(
                                        deviceName = device.name,
                                        isLikelyConnected = isLikelyConnected,
                                        matchProductName = device.matchProductName,
                                    )
                                } finally {
                                    isSwitching = false
                                }
                            }
                        }
                    },
                    onRemoveSavedDeviceClick = { device ->
                        devicePendingRemoval = device
                    },
                    onAddBluetoothDeviceClick = {
                        addDeviceError = null
                        showAddDeviceDialog = true
                    },
                    autoSwitchEnabled = autoSwitchEnabled,
                    autoSwitchStatusMessage = autoSwitchStatusMessage,
                    activeOutput = activeOutput,
                    onOpenAccessibilitySettings = {
                        val opened = openSettingsIntent(
                            context = context,
                            intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        )
                        autoSwitchStatusMessage = if (opened) {
                            null
                        } else {
                            context.getString(R.string.ui_autoswitch_settings_error)
                        }
                    },
                    onOpenAppInfoSettings = {
                        val appInfoIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        val opened = openSettingsIntent(context = context, intent = appInfoIntent)
                        autoSwitchStatusMessage = if (opened) {
                            null
                        } else {
                            context.getString(R.string.ui_autoswitch_settings_error)
                        }
                    },
                    onPinPhoneSpeaker = {
                        val outcome = appHost.shortcutPinningController.requestPinPhoneSpeaker()
                        if (outcome == PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER) {
                            pinningSupported = false
                        }
                        pinStatusMessage = formatPinOutcome(context, outcome)
                    },
                    onPinHearingAids = {
                        val outcome = appHost.shortcutPinningController.requestPinHearingAids()
                        if (outcome == PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER) {
                            pinningSupported = false
                        }
                        pinStatusMessage = formatPinOutcome(context, outcome)
                    },
                    onOpenHelp = {
                        currentScreen = Screen.HELP
                    },
                    onOpenDiagnostics = {
                        diagnosticReport = appHost.buildDiagnosticReport()
                        currentScreen = Screen.DIAGNOSTICS
                    },
                    modifier = contentModifier,
                )
            }

            Screen.HELP -> {
                HelpScreen(
                    onBack = { currentScreen = Screen.MAIN },
                    modifier = contentModifier,
                )
            }

            Screen.DIAGNOSTICS -> {
                DiagnosticsSheet(
                    report = diagnosticReport,
                    onBack = { currentScreen = Screen.MAIN },
                    onRefresh = { diagnosticReport = appHost.buildDiagnosticReport() },
                    modifier = contentModifier,
                )
            }
        }
    }

    if (showAddDeviceDialog) {
        AddBluetoothDeviceDialog(
            connectedSuggestions = connectedSuggestions,
            errorMessage = addDeviceError,
            onQuickAddConnected = { detected ->
                when (
                    appHost.savedDeviceStore.addDevice(
                        name = detected.name,
                        kind = detected.suggestedKind,
                        matchProductName = detected.name,
                    )
                ) {
                    is SaveDeviceResult.Saved -> {
                        addDeviceError = null
                        showAddDeviceDialog = false
                    }
                    SaveDeviceResult.Duplicate -> {
                        addDeviceError = context.getString(R.string.ui_add_bt_error_duplicate)
                    }
                    SaveDeviceResult.InvalidName -> {
                        addDeviceError = context.getString(R.string.ui_add_bt_error_invalid_name)
                    }
                }
            },
            onSaveManual = { name, kind ->
                when (appHost.savedDeviceStore.addDevice(name = name, kind = kind)) {
                    is SaveDeviceResult.Saved -> {
                        addDeviceError = null
                        showAddDeviceDialog = false
                    }
                    SaveDeviceResult.Duplicate -> {
                        addDeviceError = context.getString(R.string.ui_add_bt_error_duplicate)
                    }
                    SaveDeviceResult.InvalidName -> {
                        addDeviceError = context.getString(R.string.ui_add_bt_error_invalid_name)
                    }
                }
            },
            onOpenBluetoothSettings = {
                if (!appHost.openBluetoothSettings()) {
                    addDeviceError = context.getString(R.string.ui_add_bt_error_open_settings)
                }
            },
            onClearError = { addDeviceError = null },
            onDismiss = {
                addDeviceError = null
                showAddDeviceDialog = false
            },
        )
    }

    val pendingRemoval = devicePendingRemoval
    if (pendingRemoval != null) {
        RemoveBluetoothDeviceDialog(
            device = pendingRemoval,
            onConfirmRemove = {
                appHost.savedDeviceStore.removeDevice(pendingRemoval.id)
                if (lastActionLabel == pendingRemoval.name) {
                    lastActionLabel = null
                    lastSwitchResult = null
                }
                devicePendingRemoval = null
            },
            onDismiss = { devicePendingRemoval = null },
        )
    }
}

private fun openSettingsIntent(context: Context, intent: Intent): Boolean = try {
    if (context !is android.app.Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

private fun formatPinOutcome(
    context: Context,
    outcome: PinShortcutOutcome,
): String = when (outcome) {
    PinShortcutOutcome.REQUESTED -> context.getString(R.string.ui_pin_outcome_requested)
    PinShortcutOutcome.ALREADY_PINNED -> context.getString(R.string.ui_pin_outcome_already_pinned)
    PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER -> context.getString(R.string.ui_pin_outcome_unsupported)
    PinShortcutOutcome.FAILED -> context.getString(R.string.ui_pin_outcome_failed)
}

/** Safe standalone fallback used in Compose previews or isolated Activity tests without `AudioShortcutApp`. */
internal object PreviewFallbackHost : AppHost {
    override val audioOutputController: AudioOutputController = object : AudioOutputController {
        override suspend fun switchToPhoneSpeaker(): SwitchResult =
            SwitchResult.NeedsUserAction(
                instruction = "Press a volume button, tap the output icon, and choose \"This phone\".",
                openedControlLabel = "Manual steps required",
                tierUsed = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
            )

        override suspend fun switchToHearingAids(): SwitchResult =
            SwitchResult.NeedsUserAction(
                instruction = "Press a volume button, tap the output icon, and choose your hearing aids.",
                openedControlLabel = "Manual steps required",
                tierUsed = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
            )
    }

    override val shortcutPinningController: ShortcutPinningController =
        object : ShortcutPinningController {
            override fun isPinningSupported(): Boolean = false
            override fun requestPinPhoneSpeaker(): PinShortcutOutcome =
                PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER

            override fun requestPinHearingAids(): PinShortcutOutcome =
                PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER
        }

    override fun observeEnvironmentState(): Flow<AudioEnvironmentState> =
        flowOf(AudioEnvironmentState())

    override fun buildDiagnosticReport(): DiagnosticReport = DiagnosticReport(
        deviceManufacturer = Build.MANUFACTURER ?: "Unknown",
        deviceModel = Build.MODEL ?: "Preview",
        androidRelease = Build.VERSION.RELEASE ?: "Unknown",
        sdkInt = Build.VERSION.SDK_INT,
        supportsSystemOutputSwitcher = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
        resolvableSettingsActions = emptyList(),
        outputDevicesSummary = emptyList(),
        audioModeDescription = "MODE_NORMAL",
        isMusicActive = false,
        activePlaybackCount = 0,
    )
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    AccessibleTheme {
        AudioOutputAppContent(appHost = PreviewFallbackHost)
    }
}
