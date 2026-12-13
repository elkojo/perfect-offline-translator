package sk.lingualocal.translator.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import sk.lingualocal.translator.TranslatorUiState

/**
 * Interactive visual swatch preview card for Carbon / Snow / Neon Cypherpunk themes.
 */
@Composable
fun ThemePreviewCard(
    mode: AppThemeMode,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val (bg, surface, fg, accent, border) = when (mode) {
        AppThemeMode.CARBON -> listOf(
            Color(0xFF000000),
            Color(0xFF141416),
            Color(0xFFFFFFFF),
            Color(0xFFFFFFFF),
            Color(0xFF3F3F46),
        )
        AppThemeMode.SNOW -> listOf(
            Color(0xFFFFFFFF),
            Color(0xFFF4F4F6),
            Color(0xFF09090B),
            Color(0xFF09090B),
            Color(0xFFD4D4D8),
        )
        AppThemeMode.CYPHERPUNK -> listOf(
            Color(0xFF05060D),
            Color(0xFF0E1426),
            Color(0xFFE6FFF5),
            Color(0xFF00FF9C),
            Color(0xFF00F0FF),
        )
    }

    val shape = RoundedCornerShape(if (mode == AppThemeMode.CYPHERPUNK) 8.dp else 14.dp)
    val strokeColor = if (selected) MaterialTheme.colorScheme.primary else border
    val strokeWidth = if (selected) 2.5.dp else 1.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = BorderStroke(strokeWidth, strokeColor),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live mini app preview window
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 46.dp)
                    .clip(RoundedCornerShape(if (mode == AppThemeMode.CYPHERPUNK) 4.dp else 8.dp))
                    .background(surface)
                    .border(1.dp, border, RoundedCornerShape(if (mode == AppThemeMode.CYPHERPUNK) 4.dp else 8.dp))
                    .padding(6.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                        Box(modifier = Modifier.height(4.dp).width(28.dp).clip(RoundedCornerShape(2.dp)).background(fg.copy(alpha = 0.85f)))
                    }
                    Box(modifier = Modifier.height(5.dp).fillMaxWidth(0.9f).clip(RoundedCornerShape(2.dp)).background(fg.copy(alpha = 0.35f)))
                    Box(modifier = Modifier.height(10.dp).fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(accent.copy(alpha = if (mode == AppThemeMode.CYPHERPUNK) 0.25f else 0.14f)))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = fg,
                    fontWeight = FontWeight.Bold,
                    fontFamily = if (mode == AppThemeMode.CYPHERPUNK) FontFamily.Monospace else FontFamily.SansSerif,
                    fontSize = 15.sp,
                )
                Text(
                    text = subtitle,
                    color = fg.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * First-launch onboarding theme picker modal (asks the user right away: Carbon / Snow / Neon Cypherpunk).
 */
@Composable
fun ThemeOnboardingDialog(
    currentTheme: AppThemeMode,
    s: UiStrings,
    onSelectTheme: (AppThemeMode) -> Unit,
    onConfirm: () -> Unit,
) {
    val extras = LocalAppThemeExtras.current
    Dialog(
        onDismissRequest = onConfirm,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(extras.cardRadiusDp.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, extras.accentBorder.copy(alpha = 0.55f)),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Perfect Offline Translator",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.statusGreen,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = s.themeOnboardingTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = s.themeOnboardingSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(2.dp))

                ThemePreviewCard(
                    mode = AppThemeMode.CARBON,
                    title = s.themeCarbonName,
                    subtitle = s.themeCarbonDesc,
                    selected = currentTheme == AppThemeMode.CARBON,
                    onClick = { onSelectTheme(AppThemeMode.CARBON) },
                )
                ThemePreviewCard(
                    mode = AppThemeMode.SNOW,
                    title = s.themeSnowName,
                    subtitle = s.themeSnowDesc,
                    selected = currentTheme == AppThemeMode.SNOW,
                    onClick = { onSelectTheme(AppThemeMode.SNOW) },
                )
                ThemePreviewCard(
                    mode = AppThemeMode.CYPHERPUNK,
                    title = s.themeCypherName,
                    subtitle = s.themeCypherDesc,
                    selected = currentTheme == AppThemeMode.CYPHERPUNK,
                    onClick = { onSelectTheme(AppThemeMode.CYPHERPUNK) },
                )

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(extras.cardRadiusDp.dp),
                ) {
                    Text(s.continueBtn, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Full Settings modal: Theme Switcher + Offline Network Lockdown + Android OS Network Permission shortcut + Highlight-to-Translate guide.
 */
@Composable
fun SettingsDialog(
    state: TranslatorUiState,
    s: UiStrings,
    onSelectTheme: (AppThemeMode) -> Unit,
    onToggleNetworkLockdown: (Boolean) -> Unit,
    onSelectUiLang: (String) -> Unit,
    onOpenDonate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalAppThemeExtras.current
    val shape = RoundedCornerShape(extras.cardRadiusDp.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.cardBorder),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.settingsTitle, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.closeBtn)
                    }
                }

                // 1) Theme section
                Text(s.themeTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                ThemePreviewCard(
                    mode = AppThemeMode.CARBON,
                    title = s.themeCarbonName,
                    subtitle = s.themeCarbonDesc,
                    selected = state.themeMode == AppThemeMode.CARBON,
                    onClick = { onSelectTheme(AppThemeMode.CARBON) },
                )
                ThemePreviewCard(
                    mode = AppThemeMode.SNOW,
                    title = s.themeSnowName,
                    subtitle = s.themeSnowDesc,
                    selected = state.themeMode == AppThemeMode.SNOW,
                    onClick = { onSelectTheme(AppThemeMode.SNOW) },
                )
                ThemePreviewCard(
                    mode = AppThemeMode.CYPHERPUNK,
                    title = s.themeCypherName,
                    subtitle = s.themeCypherDesc,
                    selected = state.themeMode == AppThemeMode.CYPHERPUNK,
                    onClick = { onSelectTheme(AppThemeMode.CYPHERPUNK) },
                )

                HorizontalDivider(color = extras.cardBorder)

                // 2) Offline Network Lockdown & OS Permission Revocation
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (state.networkLockdown) Icons.Default.WifiOff else Icons.Default.Security,
                        contentDescription = null,
                        tint = if (state.networkLockdown) extras.statusGreen else MaterialTheme.colorScheme.primary,
                    )
                    Text(s.networkLockTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }

                // Readiness status strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.readinessTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ReadinessPill("LLM", state.installedModels.isNotEmpty(), Modifier.weight(1f))
                            ReadinessPill("TTS", state.installedVoiceIds.isNotEmpty(), Modifier.weight(1f))
                            ReadinessPill("ASR", state.installedSttIds.isNotEmpty(), Modifier.weight(1f))
                            ReadinessPill("OCR", state.installedOcrLangs.isNotEmpty(), Modifier.weight(1f))
                        }
                    }
                }

                // In-app network kill-switch
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.networkLockdown) extras.statusGreen.copy(alpha = 0.12f) else extras.subtleSurface,
                    border = BorderStroke(
                        1.dp,
                        if (state.networkLockdown) extras.statusGreen else extras.cardBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (state.networkLockdown) s.networkLockActiveBadge else s.networkLockTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.networkLockdown) extras.statusGreen else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = s.networkLockSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.networkLockdown,
                            onCheckedChange = onToggleNetworkLockdown,
                        )
                    }
                }

                // 1-tap jump to Android/GrapheneOS System App Permissions -> Network
                OutlinedButton(
                    onClick = {
                        try {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        } catch (_: Throwable) {
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extras.cardBorder),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.openOsPermissionsBtn, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = s.openOsPermissionsHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(color = extras.cardBorder)

                // 3) Highlight-to-Translate guide card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "⚡ ${s.quickTranslateTipTitle}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = s.quickTranslateTipBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 4) Donate + Close footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenDonate()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = extras.donateAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.donateBtn)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Text(s.closeBtn)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessPill(label: String, ready: Boolean, modifier: Modifier = Modifier) {
    val extras = LocalAppThemeExtras.current
    val tint = if (ready) extras.statusGreen else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (ready) extras.statusGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (ready) extras.statusGreen.copy(alpha = 0.6f) else extras.cardBorder),
    ) {
        Text(
            text = if (ready) "✓ $label" else "· $label",
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
        )
    }
}
