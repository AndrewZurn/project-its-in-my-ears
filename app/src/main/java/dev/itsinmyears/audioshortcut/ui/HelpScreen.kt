package dev.itsinmyears.audioshortcut.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.ui.theme.AccessibleThemeTokens

/**
 * Plain-language, large-text guide explaining how to switch media audio, what happens during calls,
 * how to place home-screen icons, and where real-Pixel screenshots belong.
 */
@Composable
fun HelpScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val scrollState = rememberScrollState()
    val backCd = stringResource(id = R.string.help_back_cd)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(id = R.string.help_back),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Text(
            text = stringResource(id = R.string.help_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )

        Text(
            text = stringResource(id = R.string.help_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HelpSectionCard(
            title = stringResource(id = R.string.help_sec1_title),
            body = stringResource(id = R.string.help_sec1_body),
            placeholderTitle = stringResource(id = R.string.help_sec1_placeholder_title),
            placeholderBody = stringResource(id = R.string.help_sec1_placeholder_body),
        )

        HelpSectionCard(
            title = stringResource(id = R.string.help_sec2_title),
            body = stringResource(id = R.string.help_sec2_body),
            placeholderTitle = stringResource(id = R.string.help_sec2_placeholder_title),
            placeholderBody = stringResource(id = R.string.help_sec2_placeholder_body),
        )

        HelpSectionCard(
            title = stringResource(id = R.string.help_sec3_title),
            body = stringResource(id = R.string.help_sec3_body),
            placeholderTitle = null,
            placeholderBody = null,
        )

        HelpSectionCard(
            title = stringResource(id = R.string.help_sec4_title),
            body = stringResource(id = R.string.help_sec4_body),
            placeholderTitle = stringResource(id = R.string.help_sec4_placeholder_title),
            placeholderBody = stringResource(id = R.string.help_sec4_placeholder_body),
        )

        Spacer(modifier = Modifier.heightIn(min = 8.dp))
    }
}

@Composable
private fun HelpSectionCard(
    title: String,
    body: String,
    placeholderTitle: String?,
    placeholderBody: String?,
) {
    val tokens = AccessibleThemeTokens.colors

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
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (placeholderTitle != null && placeholderBody != null) {
                ScreenshotPlaceholderBox(
                    title = placeholderTitle,
                    description = placeholderBody,
                )
            }
        }
    }
}

@Composable
private fun ScreenshotPlaceholderBox(
    title: String,
    description: String,
) {
    val tokens = AccessibleThemeTokens.colors

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, tokens.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Image,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
