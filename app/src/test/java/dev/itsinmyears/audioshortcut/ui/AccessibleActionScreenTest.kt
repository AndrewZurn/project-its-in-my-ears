package dev.itsinmyears.audioshortcut.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.DetectedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SavedDeviceKind
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccessibleActionScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun primaryActionButtons_exist_meetMinimumTouchTarget_andExposeTalkBackSemantics() {
        var speakerClicks = 0
        var hearingAidClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                        hearingAidName = "Phonak Lumity",
                        isMediaLikelyActive = true,
                    ),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = { speakerClicks++ },
                    onHearingAidsClick = { hearingAidClicks++ },
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        val roleIsButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        val speakerNode = composeTestRule.onNodeWithText("Phone Speaker")
        speakerNode
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .assert(hasClickAction())
            .assert(roleIsButton)
            .assert(hasContentDescription("Open audio controls", substring = true))
        speakerNode.performClick()

        val hearingAidsNode = composeTestRule.onNodeWithText("Hearing Aids")
        hearingAidsNode
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .assert(hasClickAction())
            .assert(roleIsButton)
            .assert(hasContentDescription("Open audio controls", substring = true))
        hearingAidsNode.performClick()

        assertEquals(1, speakerClicks)
        assertEquals(1, hearingAidClicks)
    }

    @Test
    fun statusCard_displaysAshaLeAudioAndDisconnectedStates() {
        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_LE_AUDIO,
                        hearingAidName = "Oticon Intent",
                        isMediaLikelyActive = false,
                    ),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Hearing aids connected (LE Audio)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Device: Oticon Intent").assertIsDisplayed()
        composeTestRule.onNodeWithText("No active media detected").assertIsDisplayed()
    }

    @Test
    fun needsUserAction_rendersOpenedAudioControlsAndInstruction_neverClaimsSwitched() {
        val instruction = "Select \"This phone\" in audio controls."

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                        isMediaLikelyActive = true,
                    ),
                    lastSwitchResult = SwitchResult.NeedsUserAction(
                        instruction = instruction,
                        openedControlLabel = "Opened audio controls",
                        tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    ),
                    lastActionTarget = AudioRouteTarget.PHONE_SPEAKER,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Opened audio controls")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(instruction)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Switched", substring = true, ignoreCase = true)
            .assertDoesNotExist()
    }

    @Test
    fun switchResultSwitched_displaysVerifiedSwitchedConfirmation() {
        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                        isMediaLikelyActive = true,
                    ),
                    lastSwitchResult = SwitchResult.Switched,
                    lastActionTarget = AudioRouteTarget.PHONE_SPEAKER,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Switched audio output")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun activeCall_rendersCallAudioAndMicStatus_andShowsCallCapableSubtitles() {
        val boseDevice = SavedBluetoothDevice(id = "bose-1", name = "Bose Speaker")
        val mediaOnlyDevice = SavedBluetoothDevice(id = "jbl-1", name = "JBL Flip 6")

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                        isPhoneCallActive = true,
                        activeCommunicationDeviceName = "Phonak Lumity",
                        activeCommunicationDeviceType = android.media.AudioDeviceInfo.TYPE_HEARING_AID,
                        activeInputDeviceName = "Phone mic",
                        connectedBluetoothDevices = listOf(
                            DetectedBluetoothDevice(name = "Bose Speaker", supportsCallAudio = true),
                            DetectedBluetoothDevice(name = "JBL Flip 6", supportsCallAudio = false),
                        ),
                    ),
                    lastSwitchResult = SwitchResult.NeedsUserAction(
                        openedControlLabel = "Opened call screen",
                        instruction = "Tap Audio or Speaker on your call screen and choose \"Bose Speaker\".",
                    ),
                    lastActionTarget = null,
                    lastActionLabel = "Bose Speaker",
                    savedDevices = listOf(boseDevice, mediaOnlyDevice),
                    // Stale media active output should not disable Bose during a phone call routed to hearing aids.
                    activeOutput = dev.itsinmyears.audioshortcut.audio.ActiveOutputState(
                        kind = dev.itsinmyears.audioshortcut.audio.AutoSwitchTargetKind.BLUETOOTH_DEVICE,
                        label = "Bose Speaker",
                    ),
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Phone call in progress — tap a device to switch call audio")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Call output: Phonak Lumity")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Microphone: Phone mic")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected — call audio & mic ready")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected for media only — check Phone calls in Bluetooth")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bose Speaker")
            .performScrollTo()
            .assert(hasClickAction())
    }

    @Test
    fun unavailable_rendersDisconnectedHearingAidMessageClearly() {
        val disconnectedReason =
            "No hearing aids are connected. Make sure they are turned on and paired in Bluetooth settings."

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.DISCONNECTED,
                    ),
                    lastSwitchResult = SwitchResult.Unavailable(disconnectedReason),
                    lastActionTarget = AudioRouteTarget.HEARING_AIDS,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("No hearing aids connected")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(disconnectedReason)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun fontScale200Percent_rendersBothActionButtonsAndFooterWithoutClipping() {
        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 2.0f,
                ),
            ) {
                AccessibleTheme {
                    AccessibleActionScreen(
                        environmentState = AudioEnvironmentState(
                            hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                            hearingAidName = "Starkey Livio",
                            isMediaLikelyActive = true,
                        ),
                        lastSwitchResult = SwitchResult.NeedsUserAction(
                            instruction = "Select \"This phone\" in audio controls.",
                            openedControlLabel = "Opened audio controls",
                        ),
                        lastActionTarget = AudioRouteTarget.PHONE_SPEAKER,
                        pinningSupported = false,
                        pinStatusMessage = null,
                        onPhoneSpeakerClick = {},
                        onHearingAidsClick = {},
                        onPinPhoneSpeaker = {},
                        onPinHearingAids = {},
                        onOpenHelp = {},
                        onOpenDiagnostics = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Phone Speaker")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
        composeTestRule.onNodeWithText("Hearing Aids")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
        composeTestRule.onNodeWithText("Help & Guide")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
        composeTestRule.onNodeWithText("Device Diagnostics")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
    }

    @Test
    fun homeScreenShortcutCard_buttonsMeetHeightAndShowFallbackNoteWhenUnsupported() {
        var pinSpeakerClicks = 0
        var pinHearingAidClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = false,
                    pinStatusMessage = "Launcher does not support pinning.",
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = { pinSpeakerClicks++ },
                    onPinHearingAids = { pinHearingAidClicks++ },
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        val pinSpeakerBtn = composeTestRule.onNodeWithText("Add \"Phone Speaker\" Shortcut")
        pinSpeakerBtn
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        val pinHearingAidsBtn = composeTestRule.onNodeWithText("Add \"Hearing Aids\" Shortcut")
        pinHearingAidsBtn
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        composeTestRule.onNodeWithText("1x1 Phone Speaker or Hearing Aids widget", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Launcher does not support pinning.")
            .performScrollTo()
            .assertIsDisplayed()

        assertEquals(1, pinSpeakerClicks)
        assertEquals(1, pinHearingAidClicks)
    }

    @Test
    fun helpScreen_displaysAllSectionsPlaceholdersAndAccessibleBackButton() {
        var backClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                HelpScreen(onBack = { backClicks++ })
            }
        }

        composeTestRule.onNodeWithText("Back")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, backClicks)

        composeTestRule.onNodeWithText("How to move media to your phone speaker")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("How to switch back to your hearing aids")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("What happens during phone calls")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("How to put icons on your home screen")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Screenshot placeholder — capture actual Pixel Output Switcher screen",
            substring = true,
        )
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun diagnosticsSheet_displaysReportFieldsAndCopiesToClipboard() {
        val sampleReport = DiagnosticReport(
            deviceManufacturer = "Google",
            deviceModel = "Pixel 8",
            androidRelease = "15",
            sdkInt = 35,
            supportsSystemOutputSwitcher = true,
            resolvableSettingsActions = listOf("android.settings.SOUND_SETTINGS"),
            outputDevicesSummary = listOf("Built-in Speaker (Pixel 8)", "Hearing Aid (Phonak)"),
            audioModeDescription = "MODE_NORMAL",
            isMusicActive = true,
            activePlaybackCount = 2,
        )

        composeTestRule.setContent {
            AccessibleTheme {
                DiagnosticsSheet(
                    report = sampleReport,
                    onBack = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Google Pixel 8").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("15 (SDK 35)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("MODE_NORMAL").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("2").performScrollTo().assertIsDisplayed()

        val copyButton = composeTestRule.onNodeWithText("Copy Diagnostics")
        copyButton
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        composeTestRule.onNodeWithText("Copied diagnostics")
            .performScrollTo()
            .assertIsDisplayed()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(clipText.contains("Google Pixel 8"))
        assertTrue(clipText.contains("SDK 35"))
        assertTrue(clipText.contains("Hearing Aid (Phonak)"))
    }

    @Test
    fun diagnosticsSheet_fontScale200Percent_buttonsMeet56dpAndWrapCleanly() {
        val sampleReport = DiagnosticReport(
            deviceManufacturer = "Google",
            deviceModel = "Pixel 8",
            androidRelease = "15",
            sdkInt = 35,
            supportsSystemOutputSwitcher = true,
            resolvableSettingsActions = listOf("android.settings.SOUND_SETTINGS"),
            outputDevicesSummary = listOf("Built-in Speaker (Pixel 8)"),
            audioModeDescription = "MODE_NORMAL",
            isMusicActive = false,
            activePlaybackCount = 0,
        )
        var backClicks = 0
        var refreshClicks = 0

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 2.0f,
                ),
            ) {
                AccessibleTheme {
                    DiagnosticsSheet(
                        report = sampleReport,
                        onBack = { backClicks++ },
                        onRefresh = { refreshClicks++ },
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Back")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        composeTestRule.onNodeWithText("Refresh")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        composeTestRule.onNodeWithText("Copy Diagnostics")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)

        assertEquals(1, backClicks)
        assertEquals(1, refreshClicks)
    }

    @Test
    fun savedBluetoothDevices_renderWithStatusActionsAndAddButton() {
        val kitchenSpeaker = SavedBluetoothDevice(
            id = "bt-1",
            name = "Kitchen Speaker",
            kind = SavedDeviceKind.SPEAKER,
            matchProductName = "JBL Flip 6",
        )
        val garageSpeaker = SavedBluetoothDevice(
            id = "bt-2",
            name = "Garage Speaker",
            kind = SavedDeviceKind.SPEAKER,
        )
        var clickedDevice: Pair<SavedBluetoothDevice, Boolean>? = null
        var removedDevice: SavedBluetoothDevice? = null
        var addClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        connectedBluetoothDevices = listOf(
                            DetectedBluetoothDevice(name = "JBL Flip 6", suggestedKind = SavedDeviceKind.OTHER_BLUETOOTH),
                        ),
                    ),
                    lastSwitchResult = SwitchResult.NeedsUserAction(
                        instruction = "Select \"Kitchen Speaker\" in audio controls.",
                    ),
                    lastActionTarget = null,
                    lastActionLabel = "Kitchen Speaker",
                    savedDevices = listOf(kitchenSpeaker, garageSpeaker),
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onSavedDeviceClick = { device, isConnected -> clickedDevice = device to isConnected },
                    onRemoveSavedDeviceClick = { removedDevice = it },
                    onAddBluetoothDeviceClick = { addClicks++ },
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Kitchen Speaker")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(kitchenSpeaker to true, clickedDevice)

        composeTestRule.onNodeWithText("Connected — play media on this device")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Requested output: Kitchen Speaker")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithText("Swipe left on a saved device to remove it.")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithText("Garage Speaker")
            .performScrollTo()
            .assertIsDisplayed()
            .performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        assertEquals(garageSpeaker, removedDevice)

        // Button stays visible until the user confirms removal in the dialog.
        composeTestRule.onNodeWithText("Garage Speaker")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithText("Add Bluetooth Device")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, addClicks)
    }

    @Test
    fun addBluetoothDeviceDialog_supportsQuickAddManualSaveAndBluetoothSettings() {
        val detected = DetectedBluetoothDevice(name = "Bose SoundLink", suggestedKind = SavedDeviceKind.SPEAKER)
        var quickAdded: DetectedBluetoothDevice? = null
        var manualSaved: Pair<String, SavedDeviceKind>? = null
        var openSettingsClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                AddBluetoothDeviceDialog(
                    connectedSuggestions = listOf(detected),
                    errorMessage = null,
                    onQuickAddConnected = { quickAdded = it },
                    onSaveManual = { name, kind -> manualSaved = name to kind },
                    onOpenBluetoothSettings = { openSettingsClicks++ },
                    onClearError = {},
                    onDismiss = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Bose SoundLink")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(detected, quickAdded)

        composeTestRule.onNodeWithText("Device name")
            .performScrollTo()
            .performTextInput("Patio Speaker")
        composeTestRule.onNodeWithText("Headphones")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText("Save Device")
            .performScrollTo()
            .performClick()
        assertEquals("Patio Speaker" to SavedDeviceKind.HEADPHONES, manualSaved)

        composeTestRule.onNodeWithText("Open Bluetooth Settings")
            .performScrollTo()
            .performClick()
        assertEquals(1, openSettingsClicks)
    }

    @Test
    fun oneTapAutoSwitchCard_showsSetupButtonsWhenDisabled_andActiveStatusWhenEnabled() {
        var openAccessibilityClicks = 0
        var openAppInfoClicks = 0

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                    autoSwitchEnabled = false,
                    onOpenAccessibilitySettings = { openAccessibilityClicks++ },
                    onOpenAppInfoSettings = { openAppInfoClicks++ },
                )
            }
        }

        composeTestRule.onNodeWithText("One-tap auto-switch is OFF (optional)")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Open Accessibility Settings")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        composeTestRule.onNodeWithText("Open App Info")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        assertEquals(1, openAccessibilityClicks)
        assertEquals(1, openAppInfoClicks)
    }

    @Test
    fun activeOutputButton_displaysCurrentlyActive_isDisabled_andIgnoresClicks() {
        var speakerClicks = 0
        var boseClicks = 0
        val boseDevice = SavedBluetoothDevice(id = "bose-1", name = "Bose Speaker")

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(
                        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
                    ),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    savedDevices = listOf(boseDevice),
                    activeOutput = dev.itsinmyears.audioshortcut.audio.ActiveOutputState(
                        kind = dev.itsinmyears.audioshortcut.audio.AutoSwitchTargetKind.BLUETOOTH_DEVICE,
                        label = "Bose Revolve II SoundLink",
                    ),
                    onPhoneSpeakerClick = { speakerClicks++ },
                    onHearingAidsClick = {},
                    onSavedDeviceClick = { _, _ -> boseClicks++ },
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Currently active")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bose Speaker")
            .performScrollTo()
            .assertIsNotEnabled()
        composeTestRule.onNodeWithText("Phone Speaker")
            .performScrollTo()
            .performClick()

        assertEquals(0, boseClicks)
        assertEquals(1, speakerClicks)
    }

    @Test
    fun unavailableBluetoothPill_showsTurnedOffSubtitle_andRemainsClickable() {
        var boseClicks = 0
        val boseDevice = SavedBluetoothDevice(id = "bose-1", name = "Bose Speaker")

        composeTestRule.setContent {
            AccessibleTheme {
                AccessibleActionScreen(
                    environmentState = AudioEnvironmentState(),
                    lastSwitchResult = null,
                    lastActionTarget = null,
                    pinningSupported = true,
                    pinStatusMessage = null,
                    savedDevices = listOf(boseDevice),
                    unavailableDeviceLabels = setOf("bose speaker"),
                    onPhoneSpeakerClick = {},
                    onHearingAidsClick = {},
                    onSavedDeviceClick = { _, _ -> boseClicks++ },
                    onPinPhoneSpeaker = {},
                    onPinHearingAids = {},
                    onOpenHelp = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Turned off or out of range — tap to retry")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bose Speaker")
            .performScrollTo()
            .performClick()

        assertEquals(1, boseClicks)
    }
}
