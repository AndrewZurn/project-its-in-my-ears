package dev.itsinmyears.audioshortcut.audio

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null && pkg != OutputSwitcherMatcher.SYSTEM_UI_PACKAGE) {
            return
        }
        processCurrentWindow()
    }

    override fun onInterrupt() {
        mainHandler.removeCallbacks(followUpCheckRunnable)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(followUpCheckRunnable)
        super.onDestroy()
    }

    private fun processCurrentWindow() {
        val coordinator = AutoSwitchCoordinator.activeCoordinator ?: return
        val request = coordinator.peekActive() ?: return
        val root = rootInActiveWindow ?: return

        val rootPackage = root.packageName?.toString()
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
        private const val MAX_TRAVERSED_NODES = 250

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
