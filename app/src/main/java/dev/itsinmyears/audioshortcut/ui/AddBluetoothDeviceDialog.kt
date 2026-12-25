package dev.itsinmyears.audioshortcut.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.DetectedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SavedDeviceKind
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleThemeTokens

/** Maps a [SavedDeviceKind] to a recognizable, accessible Material icon. */
internal fun iconForDeviceKind(kind: SavedDeviceKind): ImageVector = when (kind) {
    SavedDeviceKind.SPEAKER -> Icons.Rounded.Speaker
    SavedDeviceKind.HEADPHONES -> Icons.Rounded.Headphones
    SavedDeviceKind.OTHER_BLUETOOTH -> Icons.Rounded.Bluetooth
}

/**
 * Accessible dialog for saving a Bluetooth audio device (speaker, headphones, etc.) into the
 * local app list, either in one tap from a currently connected device or by entering a name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddBluetoothDeviceDialog(
    connectedSuggestions: List<DetectedBluetoothDevice>,
    errorMessage: String?,
    onQuickAddConnected: (DetectedBluetoothDevice) -> Unit,
    onSaveManual: (name: String, kind: SavedDeviceKind) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    var nameInput by rememberSaveable { mutableStateOf("") }
    var selectedKind by rememberSaveable { mutableStateOf(SavedDeviceKind.SPEAKER) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(2.dp, tokens.cardBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(id = R.string.ui_add_bt_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )

                if (connectedSuggestions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(id = R.string.ui_add_bt_connected_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        connectedSuggestions.forEach { device ->
                            val itemCd = stringResource(
                                id = R.string.ui_add_bt_connected_item_cd,
                                device.name,
                            )
                            OutlinedButton(
                                onClick = { onQuickAddConnected(device) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .semantics {
                                        contentDescription = itemCd
                                        role = Role.Button
                                    },
                                shape = RoundedCornerShape(28.dp),
                                border = BorderStroke(2.dp, tokens.bluetoothDeviceIconContainer),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = tokens.bluetoothDeviceFill,
                                    contentColor = tokens.onBluetoothDeviceFill,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = iconForDeviceKind(device.suggestedKind),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = tokens.cardBorder)
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(id = R.string.ui_add_bt_manual_title),
                        style = MaterialTheme.typography.titleMedium,
                    )

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = {
                            nameInput = it
                            if (errorMessage != null) onClearError()
                        },
                        label = {
                            Text(
                                text = stringResource(id = R.string.ui_add_bt_name_label),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        placeholder = {
                            Text(
                                text = stringResource(id = R.string.ui_add_bt_name_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { onSaveManual(nameInput, selectedKind) },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = stringResource(id = R.string.ui_add_bt_kind_label),
                        style = MaterialTheme.typography.labelMedium,
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DeviceKindOptionButton(
                            label = stringResource(id = R.string.ui_add_bt_kind_speaker),
                            icon = Icons.Rounded.Speaker,
                            isSelected = selectedKind == SavedDeviceKind.SPEAKER,
                            onClick = { selectedKind = SavedDeviceKind.SPEAKER },
                        )
                        DeviceKindOptionButton(
                            label = stringResource(id = R.string.ui_add_bt_kind_headphones),
                            icon = Icons.Rounded.Headphones,
                            isSelected = selectedKind == SavedDeviceKind.HEADPHONES,
                            onClick = { selectedKind = SavedDeviceKind.HEADPHONES },
                        )
                        DeviceKindOptionButton(
                            label = stringResource(id = R.string.ui_add_bt_kind_other),
                            icon = Icons.Rounded.Bluetooth,
                            isSelected = selectedKind == SavedDeviceKind.OTHER_BLUETOOTH,
                            onClick = { selectedKind = SavedDeviceKind.OTHER_BLUETOOTH },
                        )
                    }
                }

                if (errorMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.errorContainer,
                        contentColor = tokens.onErrorContainer,
                        border = BorderStroke(1.5.dp, tokens.errorBorder),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Button(
                    onClick = { onSaveManual(nameInput, selectedKind) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = stringResource(id = R.string.ui_add_bt_save),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                HorizontalDivider(color = tokens.cardBorder)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(id = R.string.ui_add_bt_open_settings_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenBluetoothSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsBluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(id = R.string.ui_add_bt_open_settings),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.ui_add_bt_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceKindOptionButton(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = AccessibleThemeTokens.colors
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 56.dp)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            },
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.5.dp,
            color = if (isSelected) tokens.bluetoothDeviceIconContainer else MaterialTheme.colorScheme.outline,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSelected) {
                tokens.bluetoothDeviceFill
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (isSelected) {
                tokens.onBluetoothDeviceFill
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/** Confirmation dialog before removing a saved Bluetooth device from the local app list. */
@Composable
fun RemoveBluetoothDeviceDialog(
    device: SavedBluetoothDevice,
    onConfirmRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(id = R.string.ui_remove_bt_title, device.name),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.ui_remove_bt_body, device.name),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmRemove,
                modifier = Modifier.heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(
                    text = stringResource(id = R.string.ui_remove_bt_confirm),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 56.dp),
            ) {
                Text(
                    text = stringResource(id = R.string.ui_remove_bt_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
