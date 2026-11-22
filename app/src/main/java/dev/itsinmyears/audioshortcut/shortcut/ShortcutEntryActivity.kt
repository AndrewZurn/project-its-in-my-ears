package dev.itsinmyears.audioshortcut.shortcut

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.AppHost
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Lightweight foreground entry Activity launched by home-screen shortcuts and 1x1 widgets.
 *
 * Waits for [onWindowFocusChanged] (`hasFocus == true`) before invoking [AudioOutputController]
 * so Android 14+ foreground checks for `MediaRouter2.showSystemOutputSwitcher()` succeed.
 */
class ShortcutEntryActivity : ComponentActivity() {

    @VisibleForTesting
    internal var controllerOverride: AudioOutputController? = null

    private var currentTarget by mutableStateOf<AudioRouteTarget?>(null)
    private var switchResult by mutableStateOf<SwitchResult?>(null)
    private var isLoading by mutableStateOf(false)

    private var hasDispatchedForCurrentIntent = false
    private var dispatchGeneration = 0
    private var dispatchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState != null) {
            restoreState(savedInstanceState)
        } else {
            applyIntent(intent)
        }

        setContent {
            ShortcutEntryTheme {
                ShortcutEntryScreen(
                    target = currentTarget,
                    switchResult = switchResult,
                    isLoading = isLoading,
                    onTryAgain = {
                        hasDispatchedForCurrentIntent = true
                        dispatchSwitchForCurrentTarget()
                    },
                    onOpenApp = ::openMainApp,
                    onDone = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntent(intent)
        if (hasWindowFocus()) {
            maybeDispatchForCurrentIntent()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            maybeDispatchForCurrentIntent()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TARGET, currentTarget?.name)
        outState.putBoolean(KEY_DISPATCHED, hasDispatchedForCurrentIntent && switchResult != null)
        when (val result = switchResult) {
            is SwitchResult.NeedsUserAction -> {
                outState.putString(KEY_RESULT_KIND, KIND_NEEDS_USER_ACTION)
                outState.putString(KEY_RESULT_LABEL, result.openedControlLabel)
                outState.putString(KEY_RESULT_TEXT, result.instruction)
                outState.putString(KEY_RESULT_TIER, result.tierUsed.name)
            }
            is SwitchResult.Unavailable -> {
                outState.putString(KEY_RESULT_KIND, KIND_UNAVAILABLE)
                outState.putString(KEY_RESULT_TEXT, result.reason)
            }
            SwitchResult.Switched -> {
                outState.putString(KEY_RESULT_KIND, KIND_SWITCHED)
            }
            null -> Unit
        }
    }

    private fun restoreState(savedInstanceState: Bundle) {
        val savedTarget = savedInstanceState.getString(KEY_TARGET)?.let { raw ->
            AudioRouteTarget.entries.firstOrNull { it.name == raw }
        }
        currentTarget = savedTarget ?: ShortcutIntents.parseTarget(intent)

        val restoredResult = when (savedInstanceState.getString(KEY_RESULT_KIND)) {
            KIND_NEEDS_USER_ACTION -> {
                val tier = savedInstanceState.getString(KEY_RESULT_TIER)?.let { raw ->
                    OutputSwitcherTier.entries.firstOrNull { it.name == raw }
                } ?: OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY
                SwitchResult.NeedsUserAction(
                    instruction = savedInstanceState.getString(KEY_RESULT_TEXT).orEmpty(),
                    openedControlLabel = savedInstanceState.getString(KEY_RESULT_LABEL)
                        ?: DEFAULT_OPENED_LABEL,
                    tierUsed = tier,
                )
            }
            KIND_UNAVAILABLE -> SwitchResult.Unavailable(
                reason = savedInstanceState.getString(KEY_RESULT_TEXT)
                    ?: getString(R.string.shortcut_entry_controller_missing_reason),
            )
            KIND_SWITCHED -> SwitchResult.Switched
            else -> null
        }

        switchResult = restoredResult
        isLoading = false
        hasDispatchedForCurrentIntent =
            restoredResult != null && savedInstanceState.getBoolean(KEY_DISPATCHED, false)

        if (currentTarget == null && switchResult == null) {
            switchResult = SwitchResult.Unavailable(
                getString(R.string.shortcut_entry_missing_target_reason),
            )
            hasDispatchedForCurrentIntent = true
        }
    }

    private fun applyIntent(intent: Intent?) {
        dispatchJob?.cancel()
        dispatchGeneration++
        val parsed = ShortcutIntents.parseTarget(intent)
        currentTarget = parsed
        isLoading = false
        if (parsed == null) {
            switchResult = SwitchResult.Unavailable(
                getString(R.string.shortcut_entry_missing_target_reason),
            )
            hasDispatchedForCurrentIntent = true
        } else {
            switchResult = null
            hasDispatchedForCurrentIntent = false
        }
    }

    private fun maybeDispatchForCurrentIntent() {
        if (hasDispatchedForCurrentIntent) return
        hasDispatchedForCurrentIntent = true
        dispatchSwitchForCurrentTarget()
    }

    private fun dispatchSwitchForCurrentTarget() {
        val target = currentTarget ?: run {
            switchResult = SwitchResult.Unavailable(
                getString(R.string.shortcut_entry_missing_target_reason),
            )
            isLoading = false
            return
        }

        val controller = controllerOverride ?: (application as? AppHost)?.audioOutputController
        if (controller == null) {
            switchResult = SwitchResult.Unavailable(
                getString(R.string.shortcut_entry_controller_missing_reason),
            )
            isLoading = false
            return
        }

        dispatchJob?.cancel()
        val requestGeneration = ++dispatchGeneration
        isLoading = true
        dispatchJob = lifecycleScope.launch {
            val result = try {
                when (target) {
                    AudioRouteTarget.PHONE_SPEAKER -> controller.switchToPhoneSpeaker()
                    AudioRouteTarget.HEARING_AIDS -> controller.switchToHearingAids()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                SwitchResult.Unavailable(
                    getString(R.string.shortcut_entry_controller_missing_reason),
                )
            }
            if (requestGeneration == dispatchGeneration) {
                switchResult = result
                isLoading = false
            }
        }
    }

    private fun openMainApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: Intent().apply {
            component = ComponentName(packageName, MAIN_ACTIVITY_CLASS_NAME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val isResolvable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                launchIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            ) != null
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(launchIntent, PackageManager.MATCH_DEFAULT_ONLY) != null
        }
        if (!isResolvable) {
            return
        }
        try {
            startActivity(launchIntent)
            finish()
        } catch (_: ActivityNotFoundException) {
            // Keep recovery UI open if main activity cannot be launched.
        } catch (_: SecurityException) {
            // Keep recovery UI open if main activity launch is denied.
        }
    }

    private companion object {
        const val MAIN_ACTIVITY_CLASS_NAME = "dev.itsinmyears.audioshortcut.MainActivity"
        const val DEFAULT_OPENED_LABEL = "Opened audio controls"

        const val KEY_TARGET = "shortcut_entry_target"
        const val KEY_DISPATCHED = "shortcut_entry_dispatched"
        const val KEY_RESULT_KIND = "shortcut_entry_result_kind"
        const val KEY_RESULT_LABEL = "shortcut_entry_result_label"
        const val KEY_RESULT_TEXT = "shortcut_entry_result_text"
        const val KEY_RESULT_TIER = "shortcut_entry_result_tier"

        const val KIND_NEEDS_USER_ACTION = "needs_user_action"
        const val KIND_UNAVAILABLE = "unavailable"
        const val KIND_SWITCHED = "switched"
    }
}

private data class ShortcutPalette(
    val background: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val onSurface: Color,
    val secondaryText: Color,
    val speakerAccent: Color,
    val hearingAidAccent: Color,
    val onAccent: Color,
    val infoBackground: Color,
    val infoBorder: Color,
    val onInfo: Color,
    val errorBackground: Color,
    val errorBorder: Color,
    val onError: Color,
    val successBackground: Color,
    val successBorder: Color,
    val onSuccess: Color,
    val outlinedButtonBackground: Color,
    val outlinedButtonBorder: Color,
)

private val LightShortcutPalette = ShortcutPalette(
    background = Color(0xFFF8FAFC),
    cardBackground = Color(0xFFFFFFFF),
    cardBorder = Color(0xFF1E293B),
    onSurface = Color(0xFF0F172A),
    secondaryText = Color(0xFF334155),
    speakerAccent = Color(0xFF0D47A1),
    hearingAidAccent = Color(0xFF004D40),
    onAccent = Color(0xFFFFFFFF),
    infoBackground = Color(0xFFEFF6FF),
    infoBorder = Color(0xFF1D4ED8),
    onInfo = Color(0xFF1E3A8A),
    errorBackground = Color(0xFFFEF2F2),
    errorBorder = Color(0xFF991B1B),
    onError = Color(0xFF7F1D1D),
    successBackground = Color(0xFFECFDF5),
    successBorder = Color(0xFF047857),
    onSuccess = Color(0xFF064E3B),
    outlinedButtonBackground = Color(0xFFFFFFFF),
    outlinedButtonBorder = Color(0xFF0F172A),
)

private val DarkShortcutPalette = ShortcutPalette(
    background = Color(0xFF0B1120),
    cardBackground = Color(0xFF111827),
    cardBorder = Color(0xFFCBD5E1),
    onSurface = Color(0xFFF8FAFC),
    secondaryText = Color(0xFFE2E8F0),
    speakerAccent = Color(0xFF93C5FD),
    hearingAidAccent = Color(0xFF5EEAD4),
    onAccent = Color(0xFF0B1120),
    infoBackground = Color(0xFF172554),
    infoBorder = Color(0xFF93C5FD),
    onInfo = Color(0xFFDBEAFE),
    errorBackground = Color(0xFF450A0A),
    errorBorder = Color(0xFFFCA5A5),
    onError = Color(0xFFFECACA),
    successBackground = Color(0xFF022C22),
    successBorder = Color(0xFF6EE7B7),
    onSuccess = Color(0xFFD1FAE5),
    outlinedButtonBackground = Color(0xFF1E293B),
    outlinedButtonBorder = Color(0xFFE2E8F0),
)

@Composable
private fun ShortcutEntryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkShortcutPalette else LightShortcutPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.speakerAccent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.onSurface,
            surface = palette.cardBackground,
            onSurface = palette.onSurface,
        )
    } else {
        lightColorScheme(
            primary = palette.speakerAccent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.onSurface,
            surface = palette.cardBackground,
            onSurface = palette.onSurface,
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}

@Composable
private fun ShortcutEntryScreen(
    target: AudioRouteTarget?,
    switchResult: SwitchResult?,
    isLoading: Boolean,
    onTryAgain: () -> Unit,
    onOpenApp: () -> Unit,
    onDone: () -> Unit,
) {
    val palette = if (isSystemInDarkTheme()) DarkShortcutPalette else LightShortcutPalette

    val titleText = when (target) {
        AudioRouteTarget.PHONE_SPEAKER -> stringResource(R.string.shortcut_entry_title_phone_speaker)
        AudioRouteTarget.HEARING_AIDS -> stringResource(R.string.shortcut_entry_title_hearing_aids)
        null -> stringResource(R.string.shortcut_entry_title_unknown)
    }
    val subtitleText = when (target) {
        AudioRouteTarget.PHONE_SPEAKER -> stringResource(R.string.shortcut_entry_subtitle_phone_speaker)
        AudioRouteTarget.HEARING_AIDS -> stringResource(R.string.shortcut_entry_subtitle_hearing_aids)
        null -> stringResource(R.string.shortcut_entry_subtitle_unknown)
    }
    val primaryColor = when (target) {
        AudioRouteTarget.HEARING_AIDS -> palette.hearingAidAccent
        AudioRouteTarget.PHONE_SPEAKER, null -> palette.speakerAccent
    }
    val badgeDrawable = when (target) {
        AudioRouteTarget.HEARING_AIDS -> R.drawable.ic_hearing_aids
        AudioRouteTarget.PHONE_SPEAKER, null -> R.drawable.ic_phone_speaker
    }

    Scaffold(
        containerColor = palette.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.cardBackground),
                border = BorderStroke(2.dp, palette.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Image(
                            painter = painterResource(id = badgeDrawable),
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = titleText,
                                color = palette.onSurface,
                                fontSize = 28.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = subtitleText,
                                color = palette.secondaryText,
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                            )
                        }
                    }

                    ResultStatusBanner(
                        switchResult = switchResult,
                        isLoading = isLoading,
                        palette = palette,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val tryAgainCd = stringResource(R.string.shortcut_entry_cd_try_again)
                Button(
                    onClick = onTryAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription = tryAgainCd
                            role = Role.Button
                        },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryColor,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.shortcut_entry_btn_try_again),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                val openAppCd = stringResource(R.string.shortcut_entry_cd_open_app)
                OutlinedButton(
                    onClick = onOpenApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription = openAppCd
                            role = Role.Button
                        },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, palette.outlinedButtonBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.outlinedButtonBackground,
                        contentColor = palette.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.shortcut_entry_btn_open_app),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                val doneCd = stringResource(R.string.shortcut_entry_cd_done)
                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription = doneCd
                            role = Role.Button
                        },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, palette.outlinedButtonBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.outlinedButtonBackground,
                        contentColor = palette.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.shortcut_entry_btn_done),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultStatusBanner(
    switchResult: SwitchResult?,
    isLoading: Boolean,
    palette: ShortcutPalette,
) {
    val bannerContainer: Color
    val bannerBorder: Color
    val bannerText: Color
    val bannerIcon = when {
        isLoading || switchResult == null -> {
            bannerContainer = palette.infoBackground
            bannerBorder = palette.infoBorder
            bannerText = palette.onInfo
            Icons.Rounded.Info
        }
        switchResult is SwitchResult.NeedsUserAction -> {
            bannerContainer = palette.infoBackground
            bannerBorder = palette.infoBorder
            bannerText = palette.onInfo
            Icons.Rounded.Info
        }
        switchResult is SwitchResult.Unavailable -> {
            bannerContainer = palette.errorBackground
            bannerBorder = palette.errorBorder
            bannerText = palette.onError
            Icons.Rounded.WarningAmber
        }
        else -> {
            bannerContainer = palette.successBackground
            bannerBorder = palette.successBorder
            bannerText = palette.onSuccess
            Icons.Rounded.CheckCircleOutline
        }
    }

    val headline: String
    val detail: String
    when {
        isLoading || switchResult == null -> {
            headline = stringResource(R.string.shortcut_entry_opening_controls)
            detail = stringResource(R.string.shortcut_entry_opening_controls_hint)
        }
        switchResult is SwitchResult.NeedsUserAction -> {
            headline = switchResult.openedControlLabel
            detail = switchResult.instruction
        }
        switchResult is SwitchResult.Unavailable -> {
            headline = stringResource(R.string.shortcut_entry_unavailable_title)
            detail = switchResult.reason
        }
        else -> {
            headline = stringResource(R.string.shortcut_entry_switched_title)
            detail = stringResource(R.string.shortcut_entry_switched_body)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        shape = RoundedCornerShape(16.dp),
        color = bannerContainer,
        border = BorderStroke(2.dp, bannerBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = bannerIcon,
                    contentDescription = null,
                    tint = bannerText,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = headline,
                    color = bannerText,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = detail,
                color = bannerText,
                fontSize = 18.sp,
                lineHeight = 26.sp,
            )
        }
    }
}
