package dev.itsinmyears.audioshortcut.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import android.media.AudioDeviceInfo
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.audio.ActiveOutputState
import dev.itsinmyears.audioshortcut.audio.AutoSwitchTargetKind
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import dev.itsinmyears.audioshortcut.domain.isLikelyConnected
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleThemeTokens

/**
 * Pure state-driven main screen offering large, high-contrast controls for moving media playback
 * between the Pixel phone speaker, connected hearing aids, and saved Bluetooth devices.
 */
@Composable
fun AccessibleActionScreen(
    environmentState: AudioEnvironmentState,
    lastSwitchResult: SwitchResult?,
    lastActionTarget: AudioRouteTarget?,
    pinningSupported: Boolean,
    pinStatusMessage: String?,
    onPhoneSpeakerClick: () -> Unit,
    onHearingAidsClick: () -> Unit,
    onPinPhoneSpeaker: () -> Unit,
    onPinHearingAids: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
    savedDevices: List<SavedBluetoothDevice> = emptyList(),
    lastActionLabel: String? = null,
    onSavedDeviceClick: (SavedBluetoothDevice, Boolean) -> Unit = { _, _ -> },
    onRemoveSavedDeviceClick: (SavedBluetoothDevice) -> Unit = {},
    onAddBluetoothDeviceClick: () -> Unit = {},
    autoSwitchEnabled: Boolean = false,
    autoSwitchStatusMessage: String? = null,
    activeOutput: ActiveOutputState? = null,
    unavailableDeviceLabels: Set<String> = emptySet(),
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenAppInfoSettings: () -> Unit = {},
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeaderSection()

        EnvironmentStatusCard(environmentState = environmentState)

        if (environmentState.isPhoneCallActive) {
            CallActiveBanner(environmentState = environmentState)
        }

        PrimaryActionsSection(
            environmentState = environmentState,
            savedDevices = savedDevices,
            activeOutput = activeOutput,
            unavailableDeviceLabels = unavailableDeviceLabels,
            onPhoneSpeakerClick = onPhoneSpeakerClick,
            onHearingAidsClick = onHearingAidsClick,
            onSavedDeviceClick = onSavedDeviceClick,
            onRemoveSavedDeviceClick = onRemoveSavedDeviceClick,
            onAddBluetoothDeviceClick = onAddBluetoothDeviceClick,
        )

        if (lastSwitchResult != null) {
            SwitchResultBanner(
                result = lastSwitchResult,
                target = lastActionTarget,
                customTargetLabel = lastActionLabel,
            )
        }

        OneTapAutoSwitchCard(
            autoSwitchEnabled = autoSwitchEnabled,
            statusMessage = autoSwitchStatusMessage,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenAppInfoSettings = onOpenAppInfoSettings,
        )

        AddToHomeScreenCard(
            pinningSupported = pinningSupported,
            pinStatusMessage = pinStatusMessage,
            onPinPhoneSpeaker = onPinPhoneSpeaker,
            onPinHearingAids = onPinHearingAids,
        )

        FooterActionsSection(
            onOpenHelp = onOpenHelp,
            onOpenDiagnostics = onOpenDiagnostics,
        )
    }
}

@Composable
private fun HeaderSection() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(id = R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(id = R.string.ui_main_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EnvironmentStatusCard(environmentState: AudioEnvironmentState) {
    val tokens = AccessibleThemeTokens.colors
    val isConnected = environmentState.hearingAidState != HearingAidConnectionState.DISCONNECTED
    val isStandby = !isConnected && environmentState.connectedBluetoothDevices.isNotEmpty()
    val hearingAidLabel = when {
        environmentState.hearingAidState == HearingAidConnectionState.CONNECTED_ASHA ->
            stringResource(id = R.string.ui_status_hearing_aids_asha)
        environmentState.hearingAidState == HearingAidConnectionState.CONNECTED_LE_AUDIO ->
            stringResource(id = R.string.ui_status_hearing_aids_le_audio)
        environmentState.hearingAidState == HearingAidConnectionState.CONNECTED_UNKNOWN_PROTOCOL ->
            stringResource(id = R.string.ui_status_hearing_aids_connected)
        isStandby ->
            stringResource(id = R.string.ui_status_hearing_aids_standby)
        else ->
            stringResource(id = R.string.ui_status_hearing_aids_disconnected)
    }
    val deviceName = environmentState.hearingAidName?.takeIf { it.isNotBlank() }
    val mediaLabel = if (environmentState.isMediaLikelyActive) {
        stringResource(id = R.string.ui_status_media_active)
    } else {
        stringResource(id = R.string.ui_status_media_idle)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = BorderStroke(1.5.dp, tokens.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(id = R.string.ui_status_section_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    isConnected -> tokens.successContainer
                    isStandby -> tokens.infoContainer
                    else -> tokens.warningContainer
                },
                contentColor = when {
                    isConnected -> tokens.onSuccessContainer
                    isStandby -> tokens.onInfoContainer
                    else -> tokens.onWarningContainer
                },
                border = BorderStroke(
                    width = 1.5.dp,
                    color = when {
                        isConnected -> tokens.successBorder
                        isStandby -> tokens.infoBorder
                        else -> tokens.warningBorder
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when {
                            isConnected || isStandby -> Icons.Rounded.BluetoothAudio
                            else -> Icons.Rounded.Warning
                        },
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = hearingAidLabel,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (isConnected && deviceName != null) {
                            Text(
                                text = stringResource(id = R.string.ui_status_device_name, deviceName),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = if (environmentState.isMediaLikelyActive) {
                        Icons.Rounded.MusicNote
                    } else {
                        Icons.Rounded.MusicOff
                    },
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = mediaLabel,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            if (!environmentState.hasBuiltInSpeaker) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(id = R.string.ui_status_speaker_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun CallActiveBanner(environmentState: AudioEnvironmentState) {
    val tokens = AccessibleThemeTokens.colors
    val commOutput = environmentState.activeCommunicationDeviceName?.takeIf { it.isNotBlank() }
    val micInput = environmentState.activeInputDeviceName?.takeIf { it.isNotBlank() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = tokens.infoContainer,
        contentColor = tokens.onInfoContainer,
        border = BorderStroke(2.dp, tokens.infoBorder),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.PhoneInTalk,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(id = R.string.ui_call_warning_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(id = R.string.ui_call_warning_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (commOutput != null) {
                    Text(
                        text = stringResource(id = R.string.ui_call_status_output, commOutput),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (micInput != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(id = R.string.ui_call_status_input, micInput),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionsSection(
    environmentState: AudioEnvironmentState,
    savedDevices: List<SavedBluetoothDevice>,
    activeOutput: ActiveOutputState?,
    unavailableDeviceLabels: Set<String>,
    onPhoneSpeakerClick: () -> Unit,
    onHearingAidsClick: () -> Unit,
    onSavedDeviceClick: (SavedBluetoothDevice, Boolean) -> Unit,
    onRemoveSavedDeviceClick: (SavedBluetoothDevice) -> Unit,
    onAddBluetoothDeviceClick: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    val hasCallDeviceInfo = environmentState.isPhoneCallActive &&
        (environmentState.activeCommunicationDeviceType != null ||
            !environmentState.activeCommunicationDeviceName.isNullOrBlank())
    val effectiveActiveOutput = if (environmentState.isPhoneCallActive) {
        if (hasCallDeviceInfo) {
            when (environmentState.activeCommunicationDeviceType) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE ->
                    ActiveOutputState(AutoSwitchTargetKind.PHONE_SPEAKER, environmentState.activeCommunicationDeviceName)
                AudioDeviceInfo.TYPE_HEARING_AID ->
                    ActiveOutputState(AutoSwitchTargetKind.HEARING_AIDS, environmentState.activeCommunicationDeviceName)
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> null
                else -> environmentState.activeCommunicationDeviceName?.let { name ->
                    ActiveOutputState(AutoSwitchTargetKind.BLUETOOTH_DEVICE, name)
                }
            }
        } else {
            null
        }
    } else {
        activeOutput
    }
    val phoneSpeakerActive = effectiveActiveOutput?.kind == AutoSwitchTargetKind.PHONE_SPEAKER
    val hearingAidsActive = effectiveActiveOutput?.kind == AutoSwitchTargetKind.HEARING_AIDS
    val currentlyActiveSub = stringResource(id = R.string.ui_action_currently_active)
    val phoneSpeakerLabel = stringResource(id = R.string.ui_action_phone_speaker)
    val hearingAidsLabel = stringResource(id = R.string.ui_action_hearing_aids)

    val phoneSpeakerCd = if (phoneSpeakerActive) {
        stringResource(id = R.string.ui_action_currently_active_cd, phoneSpeakerLabel)
    } else {
        stringResource(id = R.string.ui_action_phone_speaker_cd)
    }
    val hearingAidsCd = when {
        hearingAidsActive -> stringResource(id = R.string.ui_action_currently_active_cd, hearingAidsLabel)
        environmentState.hearingAidState == HearingAidConnectionState.DISCONNECTED ->
            stringResource(id = R.string.ui_action_hearing_aids_disconnected_cd)
        else -> stringResource(id = R.string.ui_action_hearing_aids_cd)
    }
    val addBtDeviceCd = stringResource(id = R.string.ui_action_add_bt_device_cd)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(id = R.string.ui_actions_section_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )

        PrimaryRouteButton(
            label = phoneSpeakerLabel,
            subtitle = if (phoneSpeakerActive) {
                currentlyActiveSub
            } else {
                stringResource(id = R.string.ui_action_phone_speaker_sub)
            },
            contentDescriptionText = phoneSpeakerCd,
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            containerColor = tokens.phoneSpeakerFill,
            contentColor = tokens.onPhoneSpeakerFill,
            iconContainerColor = tokens.phoneSpeakerIconContainer,
            iconTintColor = tokens.onPhoneSpeakerIconContainer,
            isActive = phoneSpeakerActive,
            onClick = onPhoneSpeakerClick,
        )

        PrimaryRouteButton(
            label = hearingAidsLabel,
            subtitle = if (hearingAidsActive) {
                currentlyActiveSub
            } else {
                stringResource(id = R.string.ui_action_hearing_aids_sub)
            },
            contentDescriptionText = hearingAidsCd,
            icon = Icons.Rounded.Hearing,
            containerColor = tokens.hearingAidsFill,
            contentColor = tokens.onHearingAidsFill,
            iconContainerColor = tokens.hearingAidsIconContainer,
            iconTintColor = tokens.onHearingAidsIconContainer,
            isActive = hearingAidsActive,
            onClick = onHearingAidsClick,
        )

        savedDevices.forEach { device ->
            key(device.id) {
                val isActive = effectiveActiveOutput?.matchesSavedDevice(device) == true
                val isUnavailable = !isActive && (
                    device.name.lowercase() in unavailableDeviceLabels ||
                        (device.matchProductName?.lowercase()?.let { it in unavailableDeviceLabels } == true)
                    )
                val matchedConnected = environmentState.connectedBluetoothDevices.firstOrNull { detected ->
                    val targetMatch = device.matchProductName?.trim()?.takeIf { it.isNotEmpty() }
                    val detectedName = detected.name.trim()
                    detectedName.isNotEmpty() && (
                        (targetMatch != null && detectedName.equals(targetMatch, ignoreCase = true)) ||
                            detectedName.equals(device.name.trim(), ignoreCase = true)
                        )
                }
                val isConnected = isActive || matchedConnected != null ||
                    device.isLikelyConnected(environmentState.connectedBluetoothDevices)
                val subtitle = when {
                    isActive -> currentlyActiveSub
                    isUnavailable -> stringResource(id = R.string.ui_action_bt_device_unavailable_sub)
                    isConnected && environmentState.isPhoneCallActive -> {
                        if (matchedConnected?.supportsCallAudio == true) {
                            stringResource(id = R.string.ui_action_bt_device_call_ready_sub)
                        } else {
                            stringResource(id = R.string.ui_action_bt_device_media_only_sub)
                        }
                    }
                    isConnected -> stringResource(id = R.string.ui_action_bt_device_connected_sub)
                    else -> stringResource(id = R.string.ui_action_bt_device_saved_sub)
                }
                val deviceCd = when {
                    isActive -> stringResource(id = R.string.ui_action_currently_active_cd, device.name)
                    isUnavailable -> "${device.name}. Turned off or out of range. Tap to try again."
                    isConnected -> stringResource(id = R.string.ui_action_bt_device_connected_cd, device.name)
                    else -> stringResource(id = R.string.ui_action_bt_device_cd, device.name)
                }
                val removeCd = stringResource(id = R.string.ui_action_remove_bt_device_cd, device.name)

                SwipeToRemoveDeviceItem(
                    label = device.name,
                    subtitle = subtitle,
                    contentDescriptionText = deviceCd,
                    removeActionLabel = removeCd,
                    icon = iconForDeviceKind(device.kind),
                    isActive = isActive,
                    isUnavailable = isUnavailable,
                    onClick = { onSavedDeviceClick(device, isConnected) },
                    onRequestRemove = { onRemoveSavedDeviceClick(device) },
                )
            }
        }

        if (savedDevices.isNotEmpty()) {
            Text(
                text = stringResource(id = R.string.ui_action_bt_swipe_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        OutlinedButton(
            onClick = onAddBluetoothDeviceClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                    contentDescription = addBtDeviceCd
                    role = Role.Button
                },
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(id = R.string.ui_action_add_bt_device),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemoveDeviceItem(
    label: String,
    subtitle: String,
    contentDescriptionText: String,
    removeActionLabel: String,
    icon: ImageVector,
    isActive: Boolean = false,
    isUnavailable: Boolean = false,
    onClick: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    val currentOnRequestRemove by rememberUpdatedState(onRequestRemove)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            if (targetValue == SwipeToDismissBoxValue.EndToStart) {
                currentOnRequestRemove()
            }
            // Never auto-dismiss: snap the pill back until the user confirms in the dialog.
            false
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.45f },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val isRevealing = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart ||
                dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val bgColor = if (isRevealing) {
                tokens.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            val contentColor = if (isRevealing) {
                tokens.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(40.dp))
                    .background(bgColor)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (isRevealing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.ui_action_bt_swipe_remove_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                        )
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        },
        content = {
            PrimaryRouteButton(
                label = label,
                subtitle = subtitle,
                contentDescriptionText = contentDescriptionText,
                icon = icon,
                containerColor = if (isUnavailable) tokens.errorContainer else tokens.bluetoothDeviceFill,
                contentColor = if (isUnavailable) tokens.onErrorContainer else tokens.onBluetoothDeviceFill,
                iconContainerColor = if (isUnavailable) tokens.errorBorder else tokens.bluetoothDeviceIconContainer,
                iconTintColor = if (isUnavailable) MaterialTheme.colorScheme.onError else tokens.onBluetoothDeviceIconContainer,
                isActive = isActive,
                isUnavailable = isUnavailable,
                onClick = onClick,
                modifier = Modifier.semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(label = removeActionLabel) {
                            currentOnRequestRemove()
                            true
                        },
                    )
                },
            )
        },
    )
}

@Composable
private fun PrimaryRouteButton(
    label: String,
    subtitle: String,
    contentDescriptionText: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconContainerColor: Color,
    iconTintColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    isUnavailable: Boolean = false,
) {
    val tokens = AccessibleThemeTokens.colors
    Button(
        onClick = onClick,
        enabled = !isActive,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            },
        shape = RoundedCornerShape(40.dp),
        border = when {
            isActive -> BorderStroke(2.5.dp, tokens.successBorder)
            isUnavailable -> BorderStroke(2.dp, tokens.errorBorder)
            else -> null
        },
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = iconContainerColor,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTintColor,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(28.dp),
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (isActive) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = tokens.successBorder,
                    modifier = Modifier.size(28.dp),
                )
            } else if (isUnavailable) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = tokens.errorBorder,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun SwitchResultBanner(
    result: SwitchResult,
    target: AudioRouteTarget?,
    customTargetLabel: String? = null,
) {
    val tokens = AccessibleThemeTokens.colors
    val targetLabel = when {
        !customTargetLabel.isNullOrBlank() ->
            stringResource(id = R.string.ui_result_target_custom, customTargetLabel)
        target == AudioRouteTarget.PHONE_SPEAKER ->
            stringResource(id = R.string.ui_result_target_phone_speaker)
        target == AudioRouteTarget.HEARING_AIDS ->
            stringResource(id = R.string.ui_result_target_hearing_aids)
        else -> null
    }

    val containerColor: Color
    val contentColor: Color
    val borderColor: Color
    val icon: ImageVector
    val titleText: String
    val bodyText: String?

    when (result) {
        is SwitchResult.NeedsUserAction -> {
            containerColor = tokens.infoContainer
            contentColor = tokens.onInfoContainer
            borderColor = tokens.infoBorder
            icon = Icons.Rounded.Info
            titleText = result.openedControlLabel
            bodyText = result.instruction
        }
        is SwitchResult.Unavailable -> {
            containerColor = tokens.errorContainer
            contentColor = tokens.onErrorContainer
            borderColor = tokens.errorBorder
            icon = Icons.Rounded.ErrorOutline
            titleText = stringResource(id = R.string.ui_result_unavailable_title)
            bodyText = result.reason
        }
        SwitchResult.Switched -> {
            containerColor = tokens.successContainer
            contentColor = tokens.onSuccessContainer
            borderColor = tokens.successBorder
            icon = Icons.Rounded.CheckCircle
            titleText = stringResource(id = R.string.ui_result_switched)
            bodyText = null
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(2.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (targetLabel != null) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (bodyText != null) {
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun OneTapAutoSwitchCard(
    autoSwitchEnabled: Boolean,
    statusMessage: String?,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    val openAccessibilityCd = stringResource(id = R.string.ui_autoswitch_btn_open_accessibility_cd)
    val openAppInfoCd = stringResource(id = R.string.ui_autoswitch_btn_open_app_info_cd)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = BorderStroke(1.5.dp, tokens.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(id = R.string.ui_autoswitch_section_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (autoSwitchEnabled) tokens.successContainer else tokens.infoContainer,
                contentColor = if (autoSwitchEnabled) tokens.onSuccessContainer else tokens.onInfoContainer,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (autoSwitchEnabled) tokens.successBorder else tokens.infoBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (autoSwitchEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(
                            id = if (autoSwitchEnabled) {
                                R.string.ui_autoswitch_status_on
                            } else {
                                R.string.ui_autoswitch_status_off
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            Text(
                text = stringResource(
                    id = if (autoSwitchEnabled) {
                        R.string.ui_autoswitch_body_on
                    } else {
                        R.string.ui_autoswitch_body_off
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            if (!autoSwitchEnabled) {
                Text(
                    text = stringResource(id = R.string.ui_autoswitch_restricted_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            OutlinedButton(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics {
                        contentDescription = openAccessibilityCd
                        role = Role.Button
                    },
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(
                            id = if (autoSwitchEnabled) {
                                R.string.ui_autoswitch_btn_manage
                            } else {
                                R.string.ui_autoswitch_btn_open_accessibility
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!autoSwitchEnabled) {
                OutlinedButton(
                    onClick = onOpenAppInfoSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription = openAppInfoCd
                            role = Role.Button
                        },
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(id = R.string.ui_autoswitch_btn_open_app_info),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (statusMessage != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.warningContainer,
                    contentColor = tokens.onWarningContainer,
                    border = BorderStroke(1.5.dp, tokens.warningBorder),
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddToHomeScreenCard(
    pinningSupported: Boolean,
    pinStatusMessage: String?,
    onPinPhoneSpeaker: () -> Unit,
    onPinHearingAids: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    val pinSpeakerCd = stringResource(id = R.string.ui_pin_phone_speaker_cd)
    val pinHearingAidsCd = stringResource(id = R.string.ui_pin_hearing_aids_cd)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = BorderStroke(1.5.dp, tokens.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(id = R.string.ui_shortcuts_section_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(id = R.string.ui_shortcuts_intro),
                style = MaterialTheme.typography.bodyMedium,
            )

            ShortcutPinButton(
                label = stringResource(id = R.string.ui_pin_phone_speaker),
                contentDescriptionText = pinSpeakerCd,
                onClick = onPinPhoneSpeaker,
            )

            ShortcutPinButton(
                label = stringResource(id = R.string.ui_pin_hearing_aids),
                contentDescriptionText = pinHearingAidsCd,
                onClick = onPinHearingAids,
            )

            if (pinStatusMessage != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.infoContainer,
                    contentColor = tokens.onInfoContainer,
                    border = BorderStroke(1.5.dp, tokens.infoBorder),
                ) {
                    Text(
                        text = pinStatusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (!pinningSupported) {
                    tokens.warningContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                contentColor = if (!pinningSupported) {
                    tokens.onWarningContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (!pinningSupported) tokens.warningBorder else tokens.cardBorder,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.ui_pin_fallback_title),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = stringResource(id = R.string.ui_pin_fallback_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutPinButton(
    label: String,
    contentDescriptionText: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            },
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FooterActionsSection(
    onOpenHelp: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val helpCd = stringResource(id = R.string.ui_footer_help_cd)
    val diagnosticsCd = stringResource(id = R.string.ui_footer_diagnostics_cd)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onOpenHelp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                    contentDescription = helpCd
                    role = Role.Button
                },
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(id = R.string.ui_footer_help),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        OutlinedButton(
            onClick = onOpenDiagnostics,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                    contentDescription = diagnosticsCd
                    role = Role.Button
                },
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Build,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(id = R.string.ui_footer_diagnostics),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
