package dev.itsinmyears.audioshortcut.audio

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Optional, narrowly scoped [AccessibilityService] that completes the user's tap inside Android
 * SystemUI's Media Output Switcher modal.
 *
 * Safety invariants:
 * - Only inspects `com.android.systemui` windows (configured in `output_switcher_accessibility_service.xml`).
 * - Only acts during the short window ([OutputSwitcherMatcher.REQUEST_TIMEOUT_MS]) immediately
 *   after the user taps a button inside this app.
 * - Never runs in the background during normal phone use and never stores screen content.
 */
class OutputSwitcherAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val followUpCheckRunnable = Runnable {
        processCurrentWindow()
    }
    private val callCardCheckRunnable = Runnable {
        tryTapExpandedCallCard()
    }
    private val returnToAppRunnable = Runnable {
        val rootPkg = rootInActiveWindow?.packageName?.toString()
        if (rootPkg in CallAudioPickerMatcher.CALL_UI_PACKAGES) {
            Log.i(TAG, "Returning from call screen to Audio Output")
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeService === this) {
            activeService = null
        }
        mainHandler.removeCallbacks(followUpCheckRunnable)
        mainHandler.removeCallbacks(callCardCheckRunnable)
        mainHandler.removeCallbacks(returnToAppRunnable)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null &&
            pkg != OutputSwitcherMatcher.SYSTEM_UI_PACKAGE &&
            pkg !in CallAudioPickerMatcher.CALL_UI_PACKAGES
        ) {
            return
        }
        processCurrentWindow()
    }

    override fun onInterrupt() {
        mainHandler.removeCallbacks(followUpCheckRunnable)
        mainHandler.removeCallbacks(callCardCheckRunnable)
        mainHandler.removeCallbacks(returnToAppRunnable)
    }

    override fun onDestroy() {
        if (activeService === this) {
            activeService = null
        }
        mainHandler.removeCallbacks(followUpCheckRunnable)
        mainHandler.removeCallbacks(callCardCheckRunnable)
        mainHandler.removeCallbacks(returnToAppRunnable)
        super.onDestroy()
    }

    private fun processCurrentWindow() {
        val coordinator = AutoSwitchCoordinator.activeCoordinator ?: return
        val request = coordinator.peekActive() ?: return
        val root = rootInActiveWindow ?: return

        val rootPackage = root.packageName?.toString()
        if (request.switchContext == AutoSwitchContext.CALL_AUDIO) {
            if (rootPackage in CallAudioPickerMatcher.CALL_UI_PACKAGES) {
                mainHandler.removeCallbacks(callCardCheckRunnable)
                processCallAudioWindow(root = root, coordinator = coordinator, request = request)
            } else if (rootPackage == OutputSwitcherMatcher.SYSTEM_UI_PACKAGE) {
                tryTapExpandedCallCard()
            }
            return
        }
        if (rootPackage != OutputSwitcherMatcher.SYSTEM_UI_PACKAGE) {
            return
        }

        val collected = collectSnapshots(root)
        when (val decision = OutputSwitcherMatcher.evaluate(collected.snapshots, request, nowMs = android.os.SystemClock.elapsedRealtime())) {
            AutoSwitchDecision.Wait -> {
                if (request.phase == AutoSwitchPhase.WAITING_FOR_TARGET) {
                    OutputSwitcherMatcher.findActiveDeviceRowLabel(collected.snapshots)?.let { activeLabel ->
                        coordinator.updateActiveOutput(classifyActiveLabel(activeLabel))
                    }
                }
                if (request.phase == AutoSwitchPhase.WAITING_FOR_DONE) {
                    scheduleFollowUp(OutputSwitcherMatcher.DONE_DELAY_MS)
                } else if (request.targetKind == AutoSwitchTargetKind.HEARING_AIDS ||
                    request.targetKind == AutoSwitchTargetKind.BLUETOOTH_DEVICE
                ) {
                    val remainingMs = OutputSwitcherMatcher.MISSING_TARGET_GRACE_MS -
                        (android.os.SystemClock.elapsedRealtime() - request.createdAtMs)
                    if (remainingMs > 0L) {
                        scheduleFollowUp(remainingMs + 50L)
                    }
                }
            }
            is AutoSwitchDecision.ClickTarget -> {
                val targetNode = collected.nodesByIndex[decision.nodeIndex]
                if (targetNode != null && targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    coordinator.updateActiveOutput(
                        ActiveOutputState(
                            kind = request.targetKind,
                            label = decision.matchedLabel.takeIf { it.isNotBlank() },
                        ),
                    )
                    coordinator.markTargetClicked()
                    scheduleFollowUp(OutputSwitcherMatcher.DONE_DELAY_MS + 50L)
                }
            }
            is AutoSwitchDecision.TargetAlreadySelected -> {
                coordinator.updateActiveOutput(
                    ActiveOutputState(
                        kind = request.targetKind,
                        label = decision.matchedLabel?.takeIf { it.isNotBlank() },
                    ),
                )
                coordinator.markTargetClicked()
                scheduleFollowUp(OutputSwitcherMatcher.DONE_DELAY_MS)
            }
            is AutoSwitchDecision.ClickDone -> {
                // Only update activeOutput when the matcher specifically confirmed the target row.
                // Never overwrite the freshly clicked target with a stale pre-click active row.
                val confirmedLabel = decision.matchedLabel?.takeIf { it.isNotBlank() }
                if (confirmedLabel != null) {
                    coordinator.updateActiveOutput(
                        ActiveOutputState(
                            kind = request.targetKind,
                            label = confirmedLabel,
                        ),
                    )
                }
                val doneNode = collected.nodesByIndex[decision.nodeIndex]
                if (doneNode != null) {
                    doneNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
            }
            AutoSwitchDecision.CompleteWithoutDone -> {
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
            }
            is AutoSwitchDecision.TargetMissingInSwitcher -> {
                decision.doneNodeIndex?.let { index ->
                    collected.nodesByIndex[index]?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
                if (request.targetKind == AutoSwitchTargetKind.HEARING_AIDS) {
                    coordinator.markPendingHearingAidReturn()
                    openBluetoothSettingsFromService()
                } else {
                    val displayName = request.preferredLabels.lastOrNull() ?: "That speaker"
                    coordinator.reportUnavailableNotice(
                        deviceLabel = displayName,
                        message = "$displayName appears to be turned off or out of range. Turn it on and try again.",
                    )
                }
            }
        }
    }

    private fun processCallAudioWindow(
        root: AccessibilityNodeInfo,
        coordinator: AutoSwitchCoordinator,
        request: AutoSwitchRequest,
    ) {
        val collected = collectSnapshots(root)
        val nowMs = android.os.SystemClock.elapsedRealtime()
        when (val decision = CallAudioPickerMatcher.evaluate(collected.snapshots, request, nowMs = nowMs)) {
            CallPickerDecision.Wait -> {
                if (request.pickerOpenedAtMs != null) {
                    val remainingMs = CallAudioPickerMatcher.SINGLE_TOGGLE_SETTLE_MS -
                        (nowMs - request.pickerOpenedAtMs)
                    if (remainingMs > 0L) {
                        scheduleFollowUp(remainingMs + 50L)
                    }
                } else if (request.targetKind == AutoSwitchTargetKind.HEARING_AIDS ||
                    request.targetKind == AutoSwitchTargetKind.BLUETOOTH_DEVICE
                ) {
                    val remainingMs = OutputSwitcherMatcher.MISSING_TARGET_GRACE_MS - (nowMs - request.createdAtMs)
                    if (remainingMs > 0L) {
                        scheduleFollowUp(remainingMs + 50L)
                    }
                }
            }
            is CallPickerDecision.ReturnToCall -> {
                val bannerNode = collected.nodesByIndex[decision.nodeIndex]
                if (bannerNode != null && bannerNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    Log.i(TAG, "Tapped Return to call banner")
                    scheduleFollowUp(350L)
                }
            }
            is CallPickerDecision.OpenPicker -> {
                val buttonNode = collected.nodesByIndex[decision.nodeIndex]
                if (buttonNode != null && buttonNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    Log.i(TAG, "Tapped in-call audio route button")
                    coordinator.markCallPickerOpened()
                    scheduleFollowUp(350L)
                }
            }
            is CallPickerDecision.ClickOption -> {
                val optionNode = collected.nodesByIndex[decision.nodeIndex]
                if (optionNode != null && optionNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    Log.i(TAG, "Selected call audio route: ${decision.matchedLabel}")
                    coordinator.updateActiveOutput(
                        ActiveOutputState(
                            kind = request.targetKind,
                            label = decision.matchedLabel.takeIf { it.isNotBlank() },
                        ),
                    )
                    mainHandler.removeCallbacks(followUpCheckRunnable)
                    coordinator.disarm()
                    scheduleReturnToApp()
                }
            }
            is CallPickerDecision.AlreadySelected -> {
                Log.i(TAG, "Call audio route already active")
                coordinator.updateActiveOutput(
                    ActiveOutputState(
                        kind = request.targetKind,
                        label = decision.matchedLabel?.takeIf { it.isNotBlank() },
                    ),
                )
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
                scheduleReturnToApp()
            }
            CallPickerDecision.TargetMissing -> {
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
                val displayName = request.preferredLabels.lastOrNull() ?: "That device"
                coordinator.reportUnavailableNotice(
                    deviceLabel = displayName,
                    message = "$displayName isn't available for this phone call. Make sure it is turned on, paired, and supports Phone calls in Bluetooth settings.",
                )
            }
            CallPickerDecision.Complete -> {
                mainHandler.removeCallbacks(followUpCheckRunnable)
                coordinator.disarm()
            }
        }
    }

    private fun scheduleReturnToApp() {
        mainHandler.removeCallbacks(returnToAppRunnable)
        mainHandler.postDelayed(returnToAppRunnable, RETURN_TO_APP_DELAY_MS)
    }

    private fun clickOngoingCallChip(): Boolean {
        val currentWindows = runCatching { windows }.getOrNull() ?: return false
        for (window in currentWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val root = window.root ?: continue
            if (root.packageName?.toString() != OutputSwitcherMatcher.SYSTEM_UI_PACKAGE) continue
            val collected = collectSnapshots(root)
            val chipIndex = CallAudioPickerMatcher.findOngoingCallChip(collected.snapshots) ?: continue
            val chipNode = collected.nodesByIndex[chipIndex] ?: continue
            if (chipNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.i(TAG, "Tapped SystemUI ongoing call chip")
                // On Android 17 (Pixel 10), tapping the status-bar chip expands a Live-Update call card
                // from the top of the screen rather than opening InCallActivity directly.
                mainHandler.removeCallbacks(callCardCheckRunnable)
                mainHandler.postDelayed(callCardCheckRunnable, CALL_CARD_CHECK_DELAY_MS)
                return true
            }
        }
        return false
    }

    private fun tryTapExpandedCallCard() {
        val coordinator = AutoSwitchCoordinator.activeCoordinator ?: return
        val request = coordinator.peekActive() ?: return
        if (request.switchContext != AutoSwitchContext.CALL_AUDIO) return
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg in CallAudioPickerMatcher.CALL_UI_PACKAGES) return

        val currentWindows = runCatching { windows }.getOrNull() ?: return
        if (tryTapExpandedCallCardInWindows(currentWindows)) {
            mainHandler.removeCallbacks(callCardCheckRunnable)
            return
        }
        val elapsedMs = android.os.SystemClock.elapsedRealtime() - request.createdAtMs
        if (elapsedMs < CALL_CARD_RETRY_WINDOW_MS) {
            mainHandler.removeCallbacks(callCardCheckRunnable)
            mainHandler.postDelayed(callCardCheckRunnable, CALL_CARD_CHECK_DELAY_MS)
        }
    }

    private fun tryTapExpandedCallCardInWindows(
        currentWindows: List<AccessibilityWindowInfo>,
    ): Boolean {
        val bounds = android.graphics.Rect()
        for (window in currentWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            window.getBoundsInScreen(bounds)
            // Skip the compact top status bar itself so we only click the expanded call card.
            if (bounds.height() <= STATUS_BAR_MAX_HEIGHT_PX) continue
            val root = window.root ?: continue
            if (root.packageName?.toString() != OutputSwitcherMatcher.SYSTEM_UI_PACKAGE) continue
            val collected = collectSnapshots(root)
            val cardIndex = CallAudioPickerMatcher.findOngoingCallNotificationCard(collected.snapshots) ?: continue
            val cardNode = collected.nodesByIndex[cardIndex] ?: continue
            if (cardNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.i(TAG, "Tapped expanded Ongoing call card")
                return true
            }
        }
        return false
    }

    private fun openBluetoothSettingsFromService() {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Leave the user on the current screen if Bluetooth settings cannot be opened.
        } catch (_: SecurityException) {
            // Leave the user on the current screen if launch is denied.
        }
    }

    private fun classifyActiveLabel(activeLabel: String): ActiveOutputState = when {
        OutputSwitcherMatcher.PHONE_SPEAKER_LABELS.any { it.equals(activeLabel, ignoreCase = true) } ->
            ActiveOutputState(kind = AutoSwitchTargetKind.PHONE_SPEAKER, label = activeLabel)
        OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS.any { activeLabel.contains(it, ignoreCase = true) } ->
            ActiveOutputState(kind = AutoSwitchTargetKind.HEARING_AIDS, label = activeLabel)
        else ->
            ActiveOutputState(kind = AutoSwitchTargetKind.BLUETOOTH_DEVICE, label = activeLabel)
    }

    private fun scheduleFollowUp(delayMs: Long) {
        mainHandler.removeCallbacks(followUpCheckRunnable)
        mainHandler.postDelayed(followUpCheckRunnable, delayMs)
    }

    private class CollectedTree(
        val snapshots: List<SwitcherNodeSnapshot>,
        val nodesByIndex: Map<Int, AccessibilityNodeInfo>,
    )

    private fun collectSnapshots(root: AccessibilityNodeInfo): CollectedTree {
        val snapshots = mutableListOf<SwitcherNodeSnapshot>()
        val nodesByIndex = mutableMapOf<Int, AccessibilityNodeInfo>()

        fun visit(node: AccessibilityNodeInfo, parentIndex: Int?) {
            if (snapshots.size >= MAX_TRAVERSED_NODES) return
            val index = snapshots.size
            snapshots.add(
                SwitcherNodeSnapshot(
                    index = index,
                    text = node.text?.toString(),
                    contentDescription = node.contentDescription?.toString(),
                    className = node.className?.toString(),
                    viewIdResourceName = node.viewIdResourceName,
                    isClickable = node.isClickable,
                    isEnabled = node.isEnabled,
                    isChecked = node.isChecked,
                    isSelected = node.isSelected,
                    parentIndex = parentIndex,
                ),
            )
            nodesByIndex[index] = node

            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                visit(child, index)
            }
        }

        visit(root, parentIndex = null)
        return CollectedTree(snapshots = snapshots, nodesByIndex = nodesByIndex)
    }

    companion object {
        private const val TAG = "OutputSwitcherA11y"
        private const val MAX_TRAVERSED_NODES = 250
        private const val RETURN_TO_APP_DELAY_MS = 450L
        private const val CALL_CARD_CHECK_DELAY_MS = 250L
        private const val CALL_CARD_RETRY_WINDOW_MS = 1_600L
        private const val STATUS_BAR_MAX_HEIGHT_PX = 220

        @Volatile
        internal var activeService: OutputSwitcherAccessibilityService? = null

        /** Attempts to jump directly to the active call screen by tapping the status-bar call chip. */
        fun tryOpenActiveCallFromStatusBar(): Boolean =
            activeService?.clickOngoingCallChip() == true

        /** Checks whether this app's optional auto-switch service is enabled in Android Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val expectedComponent = ComponentName(context, OutputSwitcherAccessibilityService::class.java)
            val enabledServices = try {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            } catch (_: SecurityException) {
                null
            } ?: return false

            return enabledServices
                .split(':')
                .mapNotNull(ComponentName::unflattenFromString)
                .any { it == expectedComponent }
        }
    }
}
