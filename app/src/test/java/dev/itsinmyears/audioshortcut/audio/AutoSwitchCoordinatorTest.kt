package dev.itsinmyears.audioshortcut.audio

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutoSwitchCoordinatorTest {

    @Test
    fun `matcher clicks clickable ancestor for This phone and then Done after delay`() {
        val nodes = listOf(
            SwitcherNodeSnapshot(index = 0, text = "Play on"),
            SwitcherNodeSnapshot(index = 1, isClickable = true, parentIndex = 0),
            SwitcherNodeSnapshot(index = 2, text = "This phone", parentIndex = 1),
            SwitcherNodeSnapshot(index = 3, isClickable = true, parentIndex = 0),
            SwitcherNodeSnapshot(index = 4, text = "Phonak Lumity", parentIndex = 3),
            SwitcherNodeSnapshot(index = 5, text = "Done", className = "android.widget.Button", isClickable = true, parentIndex = 0),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.PHONE_SPEAKER,
            preferredLabels = OutputSwitcherMatcher.PHONE_SPEAKER_LABELS,
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        val clickTarget = OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 1_100L)
        assertEquals(AutoSwitchDecision.ClickTarget(nodeIndex = 1, matchedLabel = "This phone"), clickTarget)

        val waitingForDone = request.copy(
            phase = AutoSwitchPhase.WAITING_FOR_DONE,
            targetClickedAtMs = 1_100L,
        )
        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(nodes, waitingForDone, nowMs = 1_200L),
        )
        assertEquals(
            AutoSwitchDecision.ClickDone(nodeIndex = 5),
            OutputSwitcherMatcher.evaluate(nodes, waitingForDone, nowMs = 1_100L + OutputSwitcherMatcher.DONE_DELAY_MS),
        )
    }

    @Test
    fun `matcher clicks Done immediately when target hearing aid is already selected`() {
        val nodes = listOf(
            SwitcherNodeSnapshot(index = 0, text = "Media output"),
            SwitcherNodeSnapshot(index = 1, isClickable = true, isSelected = true, parentIndex = 0),
            SwitcherNodeSnapshot(index = 2, text = "Phonak Lumity • Active", parentIndex = 1),
            SwitcherNodeSnapshot(index = 3, text = "Done", isClickable = true, parentIndex = 0),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.HEARING_AIDS,
            preferredLabels = listOf("Phonak Lumity"),
            fallbackContainsTokens = OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS,
            createdAtMs = 100L,
            expiresAtMs = 8_100L,
        )

        assertEquals(
            AutoSwitchDecision.ClickDone(nodeIndex = 3, matchedLabel = "Phonak Lumity • Active"),
            OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 200L),
        )
    }

    @Test
    fun `matcher falls back to hearing aid token when product name is missing`() {
        val nodes = listOf(
            SwitcherNodeSnapshot(index = 0, text = "This phone", isClickable = true),
            SwitcherNodeSnapshot(index = 1, text = "Left & Right Hearing Aid", isClickable = true),
            SwitcherNodeSnapshot(index = 2, text = "Done", isClickable = true),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.HEARING_AIDS,
            preferredLabels = emptyList(),
            fallbackContainsTokens = OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS,
            createdAtMs = 100L,
            expiresAtMs = 8_100L,
        )

        val decision = OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 200L)
        assertEquals(
            AutoSwitchDecision.ClickTarget(nodeIndex = 1, matchedLabel = "Left & Right Hearing Aid"),
            decision,
        )
    }

    @Test
    fun `matcher ignores non-switcher SystemUI windows like notification shade`() {
        val shadeNodes = listOf(
            SwitcherNodeSnapshot(index = 0, text = "Internet", isClickable = true),
            SwitcherNodeSnapshot(index = 1, text = "Phone", isClickable = true),
            SwitcherNodeSnapshot(index = 2, text = "Bluetooth", isClickable = true),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.PHONE_SPEAKER,
            preferredLabels = OutputSwitcherMatcher.PHONE_SPEAKER_LABELS,
            createdAtMs = 100L,
            expiresAtMs = 8_100L,
        )

        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(shadeNodes, request, nowMs = 200L),
        )
    }

    @Test
    fun `matcher completes without done when switcher auto-closes after target click`() {
        val appWindowWithoutSwitcher = listOf(
            SwitcherNodeSnapshot(index = 0, text = "Volume", isClickable = false),
        )
        val waitingForDone = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = listOf("Kitchen Speaker"),
            createdAtMs = 100L,
            expiresAtMs = 8_100L,
            phase = AutoSwitchPhase.WAITING_FOR_DONE,
            targetClickedAtMs = 200L,
        )

        assertEquals(
            AutoSwitchDecision.CompleteWithoutDone,
            OutputSwitcherMatcher.evaluate(
                appWindowWithoutSwitcher,
                waitingForDone,
                nowMs = 200L + OutputSwitcherMatcher.DONE_DELAY_MS,
            ),
        )
    }

    @Test
    fun `coordinator does not arm when disabled and expires stale requests`() {
        var now = 1_000L
        var enabled = false
        val coordinator = AutoSwitchCoordinator(
            clockMs = { now },
            enabledProvider = { enabled },
        )

        coordinator.armForPhoneSpeaker()
        assertNull(coordinator.peekActive())

        enabled = true
        coordinator.armForHearingAids("Oticon Intent")
        val armed = coordinator.peekActive()
        assertNotNull(armed)
        assertEquals(AutoSwitchTargetKind.HEARING_AIDS, armed?.targetKind)
        assertEquals(listOf("Oticon Intent"), armed?.preferredLabels)

        coordinator.markTargetClicked()
        assertEquals(AutoSwitchPhase.WAITING_FOR_DONE, coordinator.peekActive()?.phase)

        now += OutputSwitcherMatcher.REQUEST_TIMEOUT_MS
        assertNull(coordinator.peekActive())
    }

    @Test
    fun `isEnabled detects OutputSwitcherAccessibilityService in secure settings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = ComponentName(context, OutputSwitcherAccessibilityService::class.java)

        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, null)
        assertFalse(OutputSwitcherAccessibilityService.isEnabled(context))

        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.example.other/.Service:${component.flattenToShortString()}",
        )
        assertTrue(OutputSwitcherAccessibilityService.isEnabled(context))
    }

    @Test
    fun `android 17 pixel dialog matches nickname Bose Speaker to Bose Revolve II SoundLink`() {
        val nodes = pixel10DialogNodes()
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = listOf("Bose Speaker"),
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        val decision = OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 1_100L)
        assertEquals(
            AutoSwitchDecision.ClickTarget(nodeIndex = 9, matchedLabel = "Bose Revolve II SoundLink"),
            decision,
        )
    }

    @Test
    fun `android 17 pixel dialog treats non-clickable active hearing aid main_content as already selected`() {
        val nodes = pixel10DialogNodes()
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.HEARING_AIDS,
            preferredLabels = listOf("SHERYL's hearing aids"),
            fallbackContainsTokens = OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS,
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        val decision = OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 1_100L)
        assertEquals(AutoSwitchDecision.ClickDone(nodeIndex = 11, matchedLabel = "SHERYL's hearing aids"), decision)
    }

    @Test
    fun `activeOutputState matches saved Bluetooth nickname and findActiveDeviceRowLabel detects active row`() {
        val nodes = pixel10DialogNodes()
        assertEquals("SHERYL's hearing aids", OutputSwitcherMatcher.findActiveDeviceRowLabel(nodes))

        val boseActive = ActiveOutputState(
            kind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            label = "Bose Revolve II SoundLink",
        )
        val savedBose = dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice(
            id = "bose-1",
            name = "Bose Speaker",
        )
        val savedJbl = dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice(
            id = "jbl-1",
            name = "JBL Speaker",
        )
        assertTrue(boseActive.matchesSavedDevice(savedBose))
        assertFalse(boseActive.matchesSavedDevice(savedJbl))
    }

    @Test
    fun `matcher waits during grace period then reports TargetMissingInSwitcher for absent hearing aid`() {
        val nodesWithoutHearingAid = listOf(
            SwitcherNodeSnapshot(index = 0, viewIdResourceName = "com.android.systemui:id/media_output_dialog"),
            SwitcherNodeSnapshot(index = 1, viewIdResourceName = "com.android.systemui:id/device_list", parentIndex = 0),
            SwitcherNodeSnapshot(index = 2, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = false, parentIndex = 1),
            SwitcherNodeSnapshot(index = 3, text = "This phone", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 2),
            SwitcherNodeSnapshot(index = 4, text = "Done", viewIdResourceName = "com.android.systemui:id/done", isClickable = true, parentIndex = 0),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.HEARING_AIDS,
            preferredLabels = listOf("SHERYL's hearing aids"),
            fallbackContainsTokens = OutputSwitcherMatcher.HEARING_AID_FALLBACK_TOKENS,
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(nodesWithoutHearingAid, request, nowMs = 1_200L),
        )
        assertEquals(
            AutoSwitchDecision.TargetMissingInSwitcher(doneNodeIndex = 4),
            OutputSwitcherMatcher.evaluate(
                nodesWithoutHearingAid,
                request,
                nowMs = 1_000L + OutputSwitcherMatcher.MISSING_TARGET_GRACE_MS,
            ),
        )
    }

    @Test
    fun `coordinator remembers last known hearing aid name across hidden AudioManager snapshots`() {
        val coordinator = AutoSwitchCoordinator(
            clockMs = { 1_000L },
            enabledProvider = { true },
        )

        coordinator.rememberHearingAidName("SHERYL's hearing aids")
        coordinator.armForHearingAids(null)
        assertEquals(listOf("SHERYL's hearing aids"), coordinator.peekActive()?.preferredLabels)

        coordinator.markPendingHearingAidReturn()
        assertTrue(coordinator.consumePendingHearingAidReturn())
        assertFalse(coordinator.consumePendingHearingAidReturn())
    }

    @Test
    fun `matcher reports TargetMissingInSwitcher for sleeping Bluetooth speaker after grace period`() {
        val nodesWithoutSpeaker = listOf(
            SwitcherNodeSnapshot(index = 0, viewIdResourceName = "com.android.systemui:id/media_output_dialog"),
            SwitcherNodeSnapshot(index = 1, viewIdResourceName = "com.android.systemui:id/device_list", parentIndex = 0),
            SwitcherNodeSnapshot(index = 2, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = false, parentIndex = 1),
            SwitcherNodeSnapshot(index = 3, text = "This phone", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 2),
            SwitcherNodeSnapshot(index = 4, text = "Done", viewIdResourceName = "com.android.systemui:id/done", isClickable = true, parentIndex = 0),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = listOf("Bose Speaker"),
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(nodesWithoutSpeaker, request, nowMs = 1_200L),
        )
        assertEquals(
            AutoSwitchDecision.TargetMissingInSwitcher(doneNodeIndex = 4),
            OutputSwitcherMatcher.evaluate(
                nodesWithoutSpeaker,
                request,
                nowMs = 1_000L + OutputSwitcherMatcher.MISSING_TARGET_GRACE_MS,
            ),
        )
    }

    @Test
    fun `waiting for done clicks immediately once target moves to active row and never clobbers with stale row`() {
        val staleNodes = pixel10DialogNodes() // SHERYL's hearing aids still active
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = listOf("Bose Speaker"),
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
            phase = AutoSwitchPhase.WAITING_FOR_DONE,
            targetClickedAtMs = 1_100L,
        )

        // While stale row is still active before timeout, keep waiting.
        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(staleNodes, request, nowMs = 1_300L),
        )
        // After timeout with stale row still shown, click Done with matchedLabel=null so service does not clobber Bose.
        assertEquals(
            AutoSwitchDecision.ClickDone(nodeIndex = 11, matchedLabel = null),
            OutputSwitcherMatcher.evaluate(staleNodes, request, nowMs = 1_100L + OutputSwitcherMatcher.DONE_DELAY_MS),
        )

        // Once Bose moves to the non-clickable active row, click Done immediately with matchedLabel confirmed!
        val updatedNodes = listOf(
            SwitcherNodeSnapshot(index = 0, viewIdResourceName = "com.android.systemui:id/media_output_dialog"),
            SwitcherNodeSnapshot(index = 1, viewIdResourceName = "com.android.systemui:id/device_list", parentIndex = 0),
            SwitcherNodeSnapshot(index = 2, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = false, parentIndex = 1),
            SwitcherNodeSnapshot(index = 3, text = "Bose Revolve II SoundLink", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 2),
            SwitcherNodeSnapshot(index = 4, text = "Done", viewIdResourceName = "com.android.systemui:id/done", isClickable = true, parentIndex = 0),
        )
        assertEquals(
            AutoSwitchDecision.ClickDone(nodeIndex = 4, matchedLabel = "Bose Revolve II SoundLink"),
            OutputSwitcherMatcher.evaluate(updatedNodes, request, nowMs = 1_250L),
        )
    }

    @Test
    fun `android 17 pixel dialog ignores ambiguous meaningful token match`() {
        val nodes = pixel10DialogNodes() + listOf(
            SwitcherNodeSnapshot(
                index = 12,
                viewIdResourceName = "com.android.systemui:id/main_content",
                isClickable = true,
                parentIndex = 1,
            ),
            SwitcherNodeSnapshot(
                index = 13,
                text = "Bose Mini",
                viewIdResourceName = "com.android.systemui:id/title",
                parentIndex = 12,
            ),
        )
        val request = AutoSwitchRequest(
            targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
            preferredLabels = listOf("Bose Speaker"),
            createdAtMs = 1_000L,
            expiresAtMs = 9_000L,
        )

        assertEquals(
            AutoSwitchDecision.Wait,
            OutputSwitcherMatcher.evaluate(nodes, request, nowMs = 1_100L),
        )
    }

    private fun pixel10DialogNodes(): List<SwitcherNodeSnapshot> = listOf(
        SwitcherNodeSnapshot(index = 0, viewIdResourceName = "com.android.systemui:id/media_output_dialog"),
        SwitcherNodeSnapshot(index = 1, viewIdResourceName = "com.android.systemui:id/device_list", parentIndex = 0),
        // Active hearing aid row: main_content has isClickable=false on Android 17!
        SwitcherNodeSnapshot(index = 2, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = false, parentIndex = 1),
        SwitcherNodeSnapshot(index = 3, viewIdResourceName = "com.android.systemui:id/text_container", parentIndex = 2),
        SwitcherNodeSnapshot(index = 4, text = "SHERYL's hearing aids", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 3),
        // Section header (no main_content ancestor)
        SwitcherNodeSnapshot(index = 5, text = "Speakers & Displays", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 1),
        // Phone speaker row
        SwitcherNodeSnapshot(index = 6, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = true, parentIndex = 1),
        SwitcherNodeSnapshot(index = 7, text = "This phone", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 6),
        // Bose speaker row
        SwitcherNodeSnapshot(index = 8, viewIdResourceName = "com.android.systemui:id/text_container", parentIndex = 9),
        SwitcherNodeSnapshot(index = 9, viewIdResourceName = "com.android.systemui:id/main_content", isClickable = true, parentIndex = 1),
        SwitcherNodeSnapshot(index = 10, text = "Bose Revolve II SoundLink", viewIdResourceName = "com.android.systemui:id/title", parentIndex = 8),
        // Done button
        SwitcherNodeSnapshot(index = 11, text = "Done", className = "android.widget.Button", viewIdResourceName = "com.android.systemui:id/done", isClickable = true, parentIndex = 0),
    )
}
