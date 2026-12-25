package dev.itsinmyears.audioshortcut.audio

import android.content.Context
import android.os.SystemClock
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

/** Logical target category for an armed Output Switcher auto-tap request. */
enum class AutoSwitchTargetKind {
    PHONE_SPEAKER,
    HEARING_AIDS,
    BLUETOOTH_DEVICE,
}

/** Two-phase state machine for tapping the target output row and then dismissing with "Done". */
enum class AutoSwitchPhase {
    WAITING_FOR_TARGET,
    WAITING_FOR_DONE,
}

/**
 * Ephemeral request created immediately before launching Android's system Output Switcher.
 * Expires automatically so [OutputSwitcherAccessibilityService] never clicks unrelated UI.
 */
data class AutoSwitchRequest(
    val targetKind: AutoSwitchTargetKind,
    val preferredLabels: List<String>,
    val fallbackContainsTokens: List<String> = emptyList(),
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val phase: AutoSwitchPhase = AutoSwitchPhase.WAITING_FOR_TARGET,
    val targetClickedAtMs: Long? = null,
) {
    fun isExpired(nowMs: Long): Boolean = nowMs >= expiresAtMs
}

/** Lightweight snapshot of an accessibility node for pure JVM unit testing. */
data class SwitcherNodeSnapshot(
    val index: Int,
    val text: String? = null,
    val contentDescription: String? = null,
    val className: String? = null,
    val viewIdResourceName: String? = null,
    val isClickable: Boolean = false,
    val isEnabled: Boolean = true,
    val isChecked: Boolean = false,
    val isSelected: Boolean = false,
    val parentIndex: Int? = null,
) {
    /** Normalized searchable label combining visible text and content description. */
    val searchableLabels: List<String>
        get() = listOfNotNull(
            text?.trim()?.takeIf { it.isNotEmpty() },
            contentDescription?.trim()?.takeIf { it.isNotEmpty() },
        )
}

/** Represents the audio output last confirmed active inside SystemUI's Output Switcher. */
data class ActiveOutputState(
    val kind: AutoSwitchTargetKind,
    val label: String? = null,
) {
    /** Returns true when this active output matches [device] (name, product name, or unique nickname token). */
    fun matchesSavedDevice(device: SavedBluetoothDevice): Boolean {
        if (kind != AutoSwitchTargetKind.BLUETOOTH_DEVICE) return false
        val activeLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val preferred = buildList {
            device.matchProductName?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            device.name.trim().takeIf { it.isNotEmpty() }?.let { name ->
                if (none { it.equals(name, ignoreCase = true) }) add(name)
            }
        }
        return OutputSwitcherMatcher.matchesPreferredDeviceLabel(
            preferredLabels = preferred,
            candidateLabel = activeLabel,
        )
    }
}

/** One-shot notice emitted when an armed Bluetooth device is missing from SystemUI's Output Switcher. */
data class UnavailableDeviceNotice(
    val deviceLabel: String,
    val message: String,
)

/** Action computed by [OutputSwitcherMatcher] for the current SystemUI window tree. */
sealed interface AutoSwitchDecision {
    /** Wait for more window updates without clicking anything. */
    data object Wait : AutoSwitchDecision

    /** Click the node at [nodeIndex] (the target device row) and move to [AutoSwitchPhase.WAITING_FOR_DONE]. */
    data class ClickTarget(
        val nodeIndex: Int,
        val matchedLabel: String,
    ) : AutoSwitchDecision

    /** Target row is already active; advance directly to clicking "Done". */
    data class TargetAlreadySelected(
        val matchedLabel: String? = null,
    ) : AutoSwitchDecision

    /** Click the node at [nodeIndex] (the "Done" button) and finish the request. */
    data class ClickDone(
        val nodeIndex: Int,
        val matchedLabel: String? = null,
    ) : AutoSwitchDecision

    /** Window no longer looks like the Output Switcher after clicking; finish cleanly. */
    data object CompleteWithoutDone : AutoSwitchDecision

    /** Confirmed switcher dialog is populated, but the target row is genuinely absent. */
    data class TargetMissingInSwitcher(
        val doneNodeIndex: Int?,
    ) : AutoSwitchDecision
}

/** Abstraction for arming/disarming the optional [OutputSwitcherAccessibilityService]. */
interface AutoSwitchController {
    fun isAutoSwitchEnabled(): Boolean
    fun lastKnownHearingAidName(): String? = null
    fun armForPhoneSpeaker()
    fun armForHearingAids(deviceName: String?)
    fun armForBluetoothDevice(deviceName: String, matchProductName: String? = null)
    fun disarm()
}

/** Default no-op implementation used when the auto-switch service is unavailable or in unit tests. */
object NoOpAutoSwitchController : AutoSwitchController {
    override fun isAutoSwitchEnabled(): Boolean = false
    override fun armForPhoneSpeaker() = Unit
    override fun armForHearingAids(deviceName: String?) = Unit
    override fun armForBluetoothDevice(deviceName: String, matchProductName: String?) = Unit
    override fun disarm() = Unit
}

/**
 * Pure matching logic that locates the requested output row and the "Done" button inside
 * Android SystemUI's Media Output Switcher without risking clicks on unrelated UI.
 */
object OutputSwitcherMatcher {

    const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    const val DONE_DELAY_MS = 600L
    const val MISSING_TARGET_GRACE_MS = 700L
    const val REQUEST_TIMEOUT_MS = 8_000L

    val PHONE_SPEAKER_LABELS = listOf(
        "This phone",
        "Phone speaker",
        "Phone",
        "Built-in speaker",
        "Speaker",
    )

    val HEARING_AID_FALLBACK_TOKENS = listOf(
        "hearing aid",
        "hearing device",
    )

    private val DONE_LABELS = listOf("Done", "Close")
    private val ID_MEDIA_OUTPUT_DIALOG = "com.android.systemui:id/media_output_dialog"
    private val ID_DONE_BUTTON = "com.android.systemui:id/done"
    private val ID_DEVICE_LIST = "com.android.systemui:id/device_list"
    private val ID_MAIN_CONTENT = "com.android.systemui:id/main_content"
    private val ID_TITLE = "com.android.systemui:id/title"
    private val GENERIC_NAME_STOPWORDS = setOf(
        "speaker", "speakers", "headphone", "headphones", "headset",
        "earbud", "earbuds", "bluetooth", "bt", "device", "audio",
        "sound", "wireless", "my", "the", "a", "an", "room",
    )
    private val SWITCHER_CONTEXT_HINTS = listOf(
        "this phone",
        "connect a device",
        "connect device",
        "pair new device",
        "stop casting",
        "play on",
        "media output",
        "speakers & displays",
        "hearing device",
    )

    fun evaluate(
        nodes: List<SwitcherNodeSnapshot>,
        request: AutoSwitchRequest,
        nowMs: Long,
    ): AutoSwitchDecision {
        if (nodes.isEmpty() || request.isExpired(nowMs)) {
            return AutoSwitchDecision.Wait
        }

        val doneIndex = nodes.firstOrNull { node ->
            node.isEnabled &&
                node.viewIdResourceName == ID_DONE_BUTTON &&
                findNearestClickableAncestor(nodes, node.index) != null
        }?.let { findNearestClickableAncestor(nodes, it.index) }
            ?: findBestClickableMatch(
                nodes = nodes,
                exactLabels = DONE_LABELS,
                containsTokens = emptyList(),
                requireButtonLike = false,
            )

        val isSwitcherDialog = looksLikeOutputSwitcher(nodes, doneIndex != null)

        return when (request.phase) {
            AutoSwitchPhase.WAITING_FOR_TARGET -> {
                if (!isSwitcherDialog) {
                    return AutoSwitchDecision.Wait
                }
                val target = findTargetNode(nodes, request)
                if (target == null) {
                    val hasDeviceList = nodes.any { it.viewIdResourceName == ID_DEVICE_LIST }
                    val elapsedMs = nowMs - request.createdAtMs
                    return if ((request.targetKind == AutoSwitchTargetKind.HEARING_AIDS ||
                            request.targetKind == AutoSwitchTargetKind.BLUETOOTH_DEVICE) &&
                        hasDeviceList &&
                        elapsedMs >= MISSING_TARGET_GRACE_MS
                    ) {
                        AutoSwitchDecision.TargetMissingInSwitcher(doneNodeIndex = doneIndex)
                    } else {
                        AutoSwitchDecision.Wait
                    }
                }
                val clickableIndex = findNearestClickableAncestor(nodes, target.index)
                val alreadyActive = isNodeOrAncestorSelected(nodes, target.index) ||
                    (clickableIndex == null && isActiveNonClickableDeviceRow(nodes, target.index))

                if (alreadyActive) {
                    val label = target.searchableLabels.firstOrNull()
                    if (doneIndex != null) {
                        AutoSwitchDecision.ClickDone(nodeIndex = doneIndex, matchedLabel = label)
                    } else {
                        AutoSwitchDecision.TargetAlreadySelected(matchedLabel = label)
                    }
                } else {
                    if (clickableIndex == null) return AutoSwitchDecision.Wait
                    val label = target.searchableLabels.firstOrNull().orEmpty()
                    AutoSwitchDecision.ClickTarget(
                        nodeIndex = clickableIndex,
                        matchedLabel = label,
                    )
                }
            }

            AutoSwitchPhase.WAITING_FOR_DONE -> {
                val activeLabel = findActiveDeviceRowLabel(nodes)
                val targetNowActive = activeLabel != null &&
                    targetMatchesRequest(activeLabel, request)
                val clickedAt = request.targetClickedAtMs ?: nowMs
                if (!targetNowActive && nowMs - clickedAt < DONE_DELAY_MS) {
                    return AutoSwitchDecision.Wait
                }
                if (doneIndex != null) {
                    AutoSwitchDecision.ClickDone(
                        nodeIndex = doneIndex,
                        matchedLabel = if (targetNowActive) activeLabel else null,
                    )
                } else {
                    // SystemUI already dismissed the switcher modal (or auto-closed on selection).
                    val stillShowsSwitcher = isSwitcherDialog && findTargetNode(nodes, request) != null
                    if (stillShowsSwitcher) {
                        AutoSwitchDecision.Wait
                    } else {
                        AutoSwitchDecision.CompleteWithoutDone
                    }
                }
            }
        }
    }

    private fun looksLikeOutputSwitcher(
        nodes: List<SwitcherNodeSnapshot>,
        hasDoneButton: Boolean,
    ): Boolean {
        if (hasDoneButton) return true
        if (nodes.any { it.viewIdResourceName == ID_MEDIA_OUTPUT_DIALOG }) return true
        return nodes.any { node ->
            node.searchableLabels.any { label ->
                SWITCHER_CONTEXT_HINTS.any { hint -> label.contains(hint, ignoreCase = true) }
            }
        }
    }

    private fun findTargetNode(
        nodes: List<SwitcherNodeSnapshot>,
        request: AutoSwitchRequest,
    ): SwitcherNodeSnapshot? {
        val candidateNodes = getDeviceRowCandidates(nodes)

        // 1. Exact label match in preference order (case-insensitive).
        for (preferred in request.preferredLabels) {
            val normalizedPreferred = preferred.trim()
            if (normalizedPreferred.isEmpty()) continue
            val exact = candidateNodes.firstOrNull { node ->
                node.searchableLabels.any { it.equals(normalizedPreferred, ignoreCase = true) }
            }
            if (exact != null) return exact
        }

        // 2. Substring match on preferred labels (handles suffixes like "Phonak Lumity • Active").
        for (preferred in request.preferredLabels) {
            val normalizedPreferred = preferred.trim()
            if (normalizedPreferred.length < 3) continue
            // Avoid matching generic "Phone" inside unrelated strings like "Headphones".
            if (normalizedPreferred.equals("Phone", ignoreCase = true)) continue
            val partial = candidateNodes.firstOrNull { node ->
                node.searchableLabels.any { it.contains(normalizedPreferred, ignoreCase = true) }
            }
            if (partial != null) return partial
        }

        // 3. Fallback tokens (e.g., "hearing aid" when the device product name wasn't exposed).
        for (token in request.fallbackContainsTokens) {
            val normalizedToken = token.trim()
            if (normalizedToken.isEmpty()) continue
            val fallback = candidateNodes.firstOrNull { node ->
                node.searchableLabels.any { it.contains(normalizedToken, ignoreCase = true) }
            }
            if (fallback != null) return fallback
        }

        // 4. Unique meaningful-token match for friendly Bluetooth nicknames
        //    (e.g., user saved "Bose Speaker", SystemUI lists "Bose Revolve II SoundLink").
        if (request.targetKind == AutoSwitchTargetKind.BLUETOOTH_DEVICE) {
            val meaningfulTokens = request.preferredLabels
                .flatMap { tokenize(it) }
                .filter { it.length >= 3 && it !in GENERIC_NAME_STOPWORDS }
                .distinct()

            if (meaningfulTokens.isNotEmpty()) {
                val matchedRows = candidateNodes.filter { node ->
                    val rowLabels = node.searchableLabels.map { it.lowercase() }
                    meaningfulTokens.any { token ->
                        rowLabels.any { label -> containsWord(label, token) }
                    }
                }
                if (matchedRows.size == 1) {
                    return matchedRows.single()
                }
            }
        }

        return null
    }

    /**
     * When SystemUI exposes `com.android.systemui:id/device_list` and `main_content` / `title` IDs,
     * restrict candidates strictly to device rows (both clickable and the active non-clickable row),
     * excluding section headers like "Speakers & Displays" and footer buttons.
     */
    private fun getDeviceRowCandidates(nodes: List<SwitcherNodeSnapshot>): List<SwitcherNodeSnapshot> {
        val byIndex = nodes.associateBy { it.index }
        val hasDeviceList = nodes.any { it.viewIdResourceName == ID_DEVICE_LIST }
        if (hasDeviceList) {
            val scopedTitles = nodes.filter { node ->
                node.isEnabled &&
                    node.viewIdResourceName == ID_TITLE &&
                    !isDismissLabel(node) &&
                    hasAncestorWithId(byIndex, node.index, ID_DEVICE_LIST) &&
                    hasAncestorWithId(byIndex, node.index, ID_MAIN_CONTENT)
            }
            if (scopedTitles.isNotEmpty()) {
                return scopedTitles
            }
        }
        return nodes.filter { node ->
            node.isEnabled &&
                !isDismissLabel(node) &&
                (findNearestClickableAncestor(nodes, node.index) != null || isActiveNonClickableDeviceRow(nodes, node.index))
        }
    }

    private fun isActiveNonClickableDeviceRow(
        nodes: List<SwitcherNodeSnapshot>,
        startIndex: Int,
    ): Boolean {
        val byIndex = nodes.associateBy { it.index }
        var current = byIndex[startIndex]
        val visited = mutableSetOf<Int>()
        while (current != null && visited.add(current.index)) {
            if (current.viewIdResourceName == ID_MAIN_CONTENT) {
                return !current.isClickable && hasAncestorWithId(byIndex, current.index, ID_DEVICE_LIST)
            }
            current = current.parentIndex?.let(byIndex::get)
        }
        return false
    }

    private fun hasAncestorWithId(
        byIndex: Map<Int, SwitcherNodeSnapshot>,
        startIndex: Int,
        targetId: String,
    ): Boolean {
        var current = byIndex[startIndex]
        val visited = mutableSetOf<Int>()
        while (current != null && visited.add(current.index)) {
            if (current.viewIdResourceName == targetId) return true
            current = current.parentIndex?.let(byIndex::get)
        }
        return false
    }

    private fun targetMatchesRequest(
        activeLabel: String,
        request: AutoSwitchRequest,
    ): Boolean = when (request.targetKind) {
        AutoSwitchTargetKind.PHONE_SPEAKER ->
            PHONE_SPEAKER_LABELS.any { it.equals(activeLabel.trim(), ignoreCase = true) }
        AutoSwitchTargetKind.HEARING_AIDS ->
            request.preferredLabels.any { activeLabel.equals(it, ignoreCase = true) || activeLabel.contains(it, ignoreCase = true) } ||
                request.fallbackContainsTokens.any { activeLabel.contains(it, ignoreCase = true) }
        AutoSwitchTargetKind.BLUETOOTH_DEVICE ->
            matchesPreferredDeviceLabel(request.preferredLabels, activeLabel)
    }

    /** Returns true when [candidateLabel] matches any preferred Bluetooth device label or nickname token. */
    internal fun matchesPreferredDeviceLabel(
        preferredLabels: List<String>,
        candidateLabel: String,
    ): Boolean {
        val candidate = candidateLabel.trim()
        if (candidate.isEmpty()) return false
        for (preferred in preferredLabels) {
            val normalized = preferred.trim()
            if (normalized.isEmpty()) continue
            if (candidate.equals(normalized, ignoreCase = true)) return true
            if (normalized.length >= 3 && candidate.contains(normalized, ignoreCase = true)) return true
        }
        val meaningfulTokens = preferredLabels
            .flatMap { tokenize(it) }
            .filter { it.length >= 3 && it !in GENERIC_NAME_STOPWORDS }
            .distinct()
        return meaningfulTokens.any { token -> containsWord(candidate.lowercase(), token) }
    }

    /** Returns the visible title of the currently active (non-clickable `main_content`) row, if present. */
    fun findActiveDeviceRowLabel(nodes: List<SwitcherNodeSnapshot>): String? {
        val byIndex = nodes.associateBy { it.index }
        return nodes.firstOrNull { node ->
            node.isEnabled &&
                node.viewIdResourceName == ID_TITLE &&
                isActiveNonClickableDeviceRow(nodes, node.index) &&
                hasAncestorWithId(byIndex, node.index, ID_DEVICE_LIST)
        }?.searchableLabels?.firstOrNull()
    }

    private fun tokenize(value: String): List<String> =
        value.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }

    private fun containsWord(haystackLower: String, tokenLower: String): Boolean =
        tokenize(haystackLower).contains(tokenLower)

    private fun findBestClickableMatch(
        nodes: List<SwitcherNodeSnapshot>,
        exactLabels: List<String>,
        containsTokens: List<String>,
        requireButtonLike: Boolean,
    ): Int? {
        for (label in exactLabels) {
            val matched = nodes.firstOrNull { node ->
                node.isEnabled &&
                    (!requireButtonLike || node.className?.contains("Button", ignoreCase = true) == true) &&
                    node.searchableLabels.any { it.equals(label, ignoreCase = true) } &&
                    findNearestClickableAncestor(nodes, node.index) != null
            }
            if (matched != null) {
                return findNearestClickableAncestor(nodes, matched.index)
            }
        }
        for (token in containsTokens) {
            val matched = nodes.firstOrNull { node ->
                node.isEnabled &&
                    node.searchableLabels.any { it.contains(token, ignoreCase = true) } &&
                    findNearestClickableAncestor(nodes, node.index) != null
            }
            if (matched != null) {
                return findNearestClickableAncestor(nodes, matched.index)
            }
        }
        return null
    }

    private fun isDismissLabel(node: SwitcherNodeSnapshot): Boolean =
        node.searchableLabels.any { label ->
            DONE_LABELS.any { dismiss -> label.equals(dismiss, ignoreCase = true) }
        }

    internal fun findNearestClickableAncestor(
        nodes: List<SwitcherNodeSnapshot>,
        startIndex: Int,
    ): Int? {
        val byIndex = nodes.associateBy { it.index }
        val visited = mutableSetOf<Int>()
        var current: SwitcherNodeSnapshot? = byIndex[startIndex]
        while (current != null && visited.add(current.index)) {
            if (current.isEnabled && current.isClickable) {
                return current.index
            }
            current = current.parentIndex?.let(byIndex::get)
        }
        return null
    }

    private fun isNodeOrAncestorSelected(
        nodes: List<SwitcherNodeSnapshot>,
        startIndex: Int,
    ): Boolean {
        val byIndex = nodes.associateBy { it.index }
        val visited = mutableSetOf<Int>()
        var current: SwitcherNodeSnapshot? = byIndex[startIndex]
        while (current != null && visited.add(current.index)) {
            if (current.isSelected || current.isChecked) {
                return true
            }
            current = current.parentIndex?.let(byIndex::get)
        }
        return false
    }
}

/**
 * In-memory coordinator holding the single short-lived armed request shared between
 * [AudioRouteCoordinator] and [OutputSwitcherAccessibilityService].
 */
class AutoSwitchCoordinator internal constructor(
    private val clockMs: () -> Long,
    private val enabledProvider: () -> Boolean,
) : AutoSwitchController {

    constructor(context: Context) : this(
        clockMs = { SystemClock.elapsedRealtime() },
        enabledProvider = { OutputSwitcherAccessibilityService.isEnabled(context) },
    )

    private val pendingRef = AtomicReference<AutoSwitchRequest?>(null)
    private val lastKnownHearingAidNameRef = AtomicReference<String?>(null)
    private val pendingHearingAidReturnRef = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _activeOutput = MutableStateFlow<ActiveOutputState?>(null)
    private val _unavailableNotice = MutableStateFlow<UnavailableDeviceNotice?>(null)

    /** Last confirmed active audio output reported by SystemUI's Output Switcher. */
    val activeOutput: StateFlow<ActiveOutputState?> = _activeOutput.asStateFlow()

    /** One-shot message set when an armed Bluetooth device is missing from SystemUI's Output Switcher. */
    val unavailableNotice: StateFlow<UnavailableDeviceNotice?> = _unavailableNotice.asStateFlow()

    fun reportUnavailableNotice(deviceLabel: String, message: String) {
        _unavailableNotice.value = UnavailableDeviceNotice(
            deviceLabel = deviceLabel,
            message = message,
        )
    }

    fun clearUnavailableNotice() {
        _unavailableNotice.value = null
    }

    override fun lastKnownHearingAidName(): String? = lastKnownHearingAidNameRef.get()

    fun rememberHearingAidName(name: String?) {
        val trimmed = name?.trim()?.takeIf { it.isNotEmpty() } ?: return
        lastKnownHearingAidNameRef.set(trimmed)
    }

    fun markPendingHearingAidReturn() {
        pendingHearingAidReturnRef.set(true)
    }

    fun consumePendingHearingAidReturn(): Boolean =
        pendingHearingAidReturnRef.getAndSet(false)

    fun updateActiveOutput(state: ActiveOutputState?) {
        if (state?.kind == AutoSwitchTargetKind.HEARING_AIDS) {
            rememberHearingAidName(state.label)
        }
        _activeOutput.value = state
    }

    fun clearActiveOutput() {
        _activeOutput.value = null
    }

    override fun isAutoSwitchEnabled(): Boolean = enabledProvider()

    override fun armForPhoneSpeaker() {
        arm(
            targetKind = AutoSwitchTargetKind.PHONE_SPEAKER,
            preferredLabels = OutputSwitcherMatcher.PHONE_SPEAKER_LABELS,
            fallbackContainsTokens = emptyList(),
        )
    }

    override fun armForHearingAids(deviceName: String?) {
        rememberHearingAidName(deviceName)
        val effectiveName = deviceName?.trim()?.takeIf { it.isNotEmpty() }
            ?: lastKnownHearingAidNameRef.get()
        val preferred = listOfNotNull(effectiveName)
        arm(
            targetKind = AutoSwitchTargetKind.HEARING_AIDS,
            preferredLabels = preferred,
            fallbackContainsTokens = OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS,
        )
    }

    override fun armForBluetoothDevice(deviceName: String, matchProductName: String?) {
        val preferred = buildList {
            matchProductName?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            deviceName.trim().takeIf { it.isNotEmpty() }?.let { name ->
                if (none { it.equals(name, ignoreCase = true) }) add(name)
            }
        }
        if (preferred.isEmpty()) {
            disarm()
            return
        }
        arm(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = preferred,
            fallbackContainsTokens = emptyList(),
        )
    }

    override fun disarm() {
        pendingRef.set(null)
    }

    fun peekActive(nowMs: Long = clockMs()): AutoSwitchRequest? {
        val current = pendingRef.get() ?: return null
        if (current.isExpired(nowMs)) {
            pendingRef.compareAndSet(current, null)
            return null
        }
        return current
    }

    fun markTargetClicked(nowMs: Long = clockMs()) {
        pendingRef.updateAndGet { current ->
            if (current == null || current.isExpired(nowMs)) {
                null
            } else {
                current.copy(
                    phase = AutoSwitchPhase.WAITING_FOR_DONE,
                    targetClickedAtMs = nowMs,
                )
            }
        }
    }

    internal fun arm(
        targetKind: AutoSwitchTargetKind,
        preferredLabels: List<String>,
        fallbackContainsTokens: List<String>,
    ) {
        if (!isAutoSwitchEnabled()) {
            pendingRef.set(null)
            return
        }
        val now = clockMs()
        pendingRef.set(
            AutoSwitchRequest(
                targetKind = targetKind,
                preferredLabels = preferredLabels,
                fallbackContainsTokens = fallbackContainsTokens,
                createdAtMs = now,
                expiresAtMs = now + OutputSwitcherMatcher.REQUEST_TIMEOUT_MS,
            ),
        )
    }

    companion object {
        /** Shared process-local coordinator accessed by [OutputSwitcherAccessibilityService]. */
        @Volatile
        internal var activeCoordinator: AutoSwitchCoordinator? = null
    }
}
