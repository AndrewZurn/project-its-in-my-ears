package dev.itsinmyears.audioshortcut.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleThemeTokens

/** Formats a [DiagnosticReport] as plain, shareable text for troubleshooting or device test logs. */
fun formatDiagnosticReport(report: DiagnosticReport): String = buildString {
    appendLine("Audio Output — Device Diagnostics")
    appendLine("Device: ${report.deviceManufacturer} ${report.deviceModel}".trim())
    appendLine("Android: ${report.androidRelease} (SDK ${report.sdkInt})")
    appendLine("System Output Switcher supported: ${report.supportsSystemOutputSwitcher}")
    appendLine(
        "Resolvable Settings actions: " +
            if (report.resolvableSettingsActions.isEmpty()) {
                "None"
            } else {
                report.resolvableSettingsActions.joinToString(", ")
            },
    )
    appendLine(
        "Output devices summary: " +
            if (report.outputDevicesSummary.isEmpty()) {
                "None detected"
            } else {
                report.outputDevicesSummary.joinToString("; ")
            },
    )
    appendLine("Active call / communication device: ${report.communicationDeviceSummary}")
    appendLine(
        "Input / microphone devices: " +
            if (report.inputDevicesSummary.isEmpty()) {
                "None detected"
            } else {
                report.inputDevicesSummary.joinToString("; ")
            },
    )
    appendLine("Audio mode: ${report.audioModeDescription}")
    appendLine("Music active: ${report.isMusicActive}")
    append("Active playback count: ${report.activePlaybackCount}")
}

/**
 * Full-screen local diagnostics sheet showing every [DiagnosticReport] field and a large
 * clipboard copy control.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsSheet(
    report: DiagnosticReport,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val tokens = AccessibleThemeTokens.colors
    val scrollState = rememberScrollState()
    var copiedConfirmed by remember(report) { mutableStateOf(false) }

    val backCd = stringResource(id = R.string.diag_back_cd)
    val refreshCd = stringResource(id = R.string.diag_refresh_cd)
    val copyCd = stringResource(id = R.string.diag_copy_button_cd)

    val noneLabel = stringResource(id = R.string.diag_value_none)
    val switcherText = if (report.supportsSystemOutputSwitcher) {
        stringResource(id = R.string.diag_value_yes)
    } else {
        stringResource(id = R.string.diag_value_no)
    }
    val musicActiveText = if (report.isMusicActive) {
        stringResource(id = R.string.diag_value_true)
    } else {
        stringResource(id = R.string.diag_value_false)
    }
    val settingsActionsText = if (report.resolvableSettingsActions.isEmpty()) {
        noneLabel
    } else {
        report.resolvableSettingsActions.joinToString("\n")
    }
    val outputDevicesText = if (report.outputDevicesSummary.isEmpty()) {
        noneLabel
    } else {
        report.outputDevicesSummary.joinToString("\n")
    }
    val inputDevicesText = if (report.inputDevicesSummary.isEmpty()) {
        noneLabel
    } else {
        report.inputDevicesSummary.joinToString("\n")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .semantics {
                        contentDescription = backCd
                        role = Role.Button
                    },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.diag_back),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (onRefresh != null) {
                OutlinedButton(
                    onClick = {
                        copiedConfirmed = false
                        onRefresh()
                    },
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription = refreshCd
                            role = Role.Button
                        },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.diag_refresh),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(id = R.string.diag_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(id = R.string.diag_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = {
                val formatted = formatDiagnosticReport(report)
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                if (clipboard != null) {
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("Audio Output Diagnostics", formatted),
                    )
                    copiedConfirmed = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                    contentDescription = copyCd
                    role = Role.Button
                },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(id = R.string.diag_copy_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        if (copiedConfirmed) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(12.dp),
                color = tokens.successContainer,
                contentColor = tokens.onSuccessContainer,
                border = BorderStroke(1.5.dp, tokens.successBorder),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(id = R.string.diag_copied_confirmation),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_device),
                    value = "${report.deviceManufacturer} ${report.deviceModel}".trim(),
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_android),
                    value = "${report.androidRelease} (SDK ${report.sdkInt})",
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_output_switcher),
                    value = switcherText,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_settings_actions),
                    value = settingsActionsText,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_output_devices),
                    value = outputDevicesText,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_comm_device),
                    value = report.communicationDeviceSummary,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_input_devices),
                    value = inputDevicesText,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_audio_mode),
                    value = report.audioModeDescription,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_music_active),
                    value = musicActiveText,
                )
                HorizontalDivider(color = tokens.cardBorder)
                DiagnosticRow(
                    label = stringResource(id = R.string.diag_label_playback_count),
                    value = report.activePlaybackCount.toString(),
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
