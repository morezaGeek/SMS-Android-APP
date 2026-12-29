package com.morezageek.swiftsms.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.morezageek.swiftsms.BuildConfig
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.preferences.AccentColor
import com.morezageek.swiftsms.data.preferences.AppFont
import com.morezageek.swiftsms.data.preferences.AppLanguage
import com.morezageek.swiftsms.data.preferences.BubbleStyle
import com.morezageek.swiftsms.data.preferences.ListDensity
import com.morezageek.swiftsms.data.preferences.NotificationActionType
import com.morezageek.swiftsms.data.preferences.SimSendMode
import com.morezageek.swiftsms.data.preferences.ThemeMode
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.data.preferences.VibrationPattern
import com.morezageek.swiftsms.ui.components.AddFilterRuleDialog
import com.morezageek.swiftsms.ui.components.AvatarCircle
import com.morezageek.swiftsms.ui.components.SimBadgeChip
import com.morezageek.swiftsms.ui.components.bubbleShapeFor
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.ui.theme.accentSwatchColor
import com.morezageek.swiftsms.ui.theme.resolveFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHomeScreen(
    settings: UserSettings,
    strings: AppStrings,
    isDefaultSmsApp: Boolean,
    spamRuleCount: Int,
    blockedRuleCount: Int,
    hasUpdateAvailable: Boolean,
    onOpenAppearance: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenDualSim: () -> Unit,
    onOpenFilterRules: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenChangelog: () -> Unit,
    onRequestDefaultSms: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.settings,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.Palette,
                    title = strings.appearanceTitle,
                    subtitle = strings.appearanceDesc,
                    onClick = onOpenAppearance
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.Notifications,
                    title = strings.notificationsTitle,
                    subtitle = strings.notificationsDesc,
                    onClick = onOpenNotifications
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.SimCard,
                    title = strings.simSettingsTitle,
                    subtitle = strings.simSendModeName(settings.simSendMode),
                    onClick = onOpenDualSim
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.Shield,
                    title = strings.spamAndBlockTitle,
                    subtitle = if (strings.isPersian) {
                        "$spamRuleCount قانون اسپم • $blockedRuleCount قانون مسدود"
                    } else {
                        "$spamRuleCount spam rules • $blockedRuleCount blocked rules"
                    },
                    onClick = onOpenFilterRules
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.SystemUpdate,
                    title = strings.updatesTitle,
                    subtitle = "${strings.currentVersionLabel}: v${BuildConfig.VERSION_NAME}",
                    badgeText = if (hasUpdateAvailable) strings.newBadge else null,
                    onClick = onOpenUpdates
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.History,
                    title = strings.changelogTitle,
                    subtitle = strings.changelogDesc,
                    onClick = onOpenChangelog
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Rounded.Sms,
                    title = if (strings.isPersian) "برنامه پیش‌فرض پیامک" else "Default SMS App",
                    subtitle = if (isDefaultSmsApp) {
                        if (strings.isPersian) "SwiftSMS به عنوان برنامه پیش‌فرض فعال است" else "SwiftSMS is active as Default SMS app"
                    } else {
                        strings.setDefaultBannerBody
                    },
                    badgeText = if (isDefaultSmsApp) (if (strings.isPersian) "فعال" else "Active") else null,
                    onClick = onRequestDefaultSms
                )
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (badgeText != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsScreen(
    settings: UserSettings,
    strings: AppStrings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (AccentColor) -> Unit,
    onFontChange: (AppFont) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onBubbleStyleChange: (BubbleStyle) -> Unit,
    onListDensityChange: (ListDensity) -> Unit,
    onShowAvatarsChange: (Boolean) -> Unit,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(strings.appearanceTitle, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Pinned High-Contrast Live Preview (distinct inbox card + distinct chat stage)
            val previewDensityPad = when (settings.listDensity) {
                ListDensity.COMPACT -> 4.dp
                ListDensity.STANDARD -> 8.dp
                ListDensity.COZY -> 12.dp
            }
            val previewAvatarSize = when (settings.listDensity) {
                ListDensity.COMPACT -> 28.dp
                ListDensity.STANDARD -> 34.dp
                ListDensity.COZY -> 40.dp
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.livePreview,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = strings.bubbleStyleName(settings.bubbleStyle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Mini inbox list row preview (reflects Show Avatars, List Density, Font, Font Size)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = previewDensityPad),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (settings.showAvatars) {
                                AvatarCircle(
                                    displayName = if (strings.isPersian) "علی" else "Alex",
                                    address = "+989121234567",
                                    size = previewAvatarSize
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (strings.isPersian) "علی محمدی" else "Alex",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (strings.isPersian) "۱۴:۳۳" else "14:33",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (strings.isPersian) "پیش‌نمایش تراکم لیست و نمایش آواتار" else "List density & avatar preview",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (settings.listDensity == ListDensity.COZY) 2 else 1
                                )
                            }
                        }
                    }

                    // Distinct tinted Chat Stage showing ALL 8 Bubble Styles unmistakably
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                                com.morezageek.swiftsms.ui.components.ChatBubbleSurface(
                                    style = settings.bubbleStyle,
                                    isIncoming = true
                                ) { contentColor, _ ->
                                    Text(
                                        text = if (strings.isPersian) "پیش‌نمایش استایل حباب و فونت" else "Bubble style & font preview",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SimBadgeChip(1, "Irancell", strings.isPersian, showCarrier = true, compactNumberOnly = settings.compactSimBadge)
                                    Text(
                                        text = if (strings.isPersian) "۱۴:۳۲" else "14:32",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                                com.morezageek.swiftsms.ui.components.ChatBubbleSurface(
                                    style = settings.bubbleStyle,
                                    isIncoming = false
                                ) { contentColor, _ ->
                                    Text(
                                        text = if (strings.isPersian) "عالی و سریع ✨" else "Crisp & fast ✨",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Theme mode
                item {
                    SectionCard(title = strings.themeModeLabel) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = { Text(strings.themeName(mode)) }
                                )
                            }
                        }
                    }
                }

                // Accent color
                item {
                    SectionCard(title = strings.accentColorLabel) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccentColor.entries.forEach { accent ->
                                val swatch = accentSwatchColor(accent)
                                val selected = settings.accentColor == accent
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onAccentColorChange(accent) }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .then(
                                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = strings.accentName(accent),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                // Bubble Style (8 distinct styles!)
                item {
                    SectionCard(title = strings.bubbleStyleLabel) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BubbleStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = settings.bubbleStyle == style,
                                    onClick = { onBubbleStyleChange(style) },
                                    label = { Text(strings.bubbleStyleName(style)) }
                                )
                            }
                        }
                    }
                }

                // Font family
                item {
                    SectionCard(title = strings.fontFamilyLabel) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppFont.entries.forEach { font ->
                                val selected = settings.font == font
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onFontChange(font) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selected, onClick = { onFontChange(font) })
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = strings.fontName(font),
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = resolveFontFamily(font)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Font size scale
                item {
                    SectionCard(title = "${strings.fontSizeLabel} (${(settings.fontScale * 100).roundToInt()}%)") {
                        Slider(
                            value = settings.fontScale,
                            onValueChange = onFontScaleChange,
                            valueRange = 0.85f..1.35f,
                            steps = 9
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (strings.isPersian) "کوچک" else "Small", style = MaterialTheme.typography.labelSmall)
                            Text(if (strings.isPersian) "استاندارد" else "Normal", style = MaterialTheme.typography.labelSmall)
                            Text(if (strings.isPersian) "بزرگ" else "Large", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // List density, Avatars, Animations toggle, Language
                item {
                    SectionCard(title = strings.listDensityLabel) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ListDensity.entries.forEach { density ->
                                FilterChip(
                                    selected = settings.listDensity == density,
                                    onClick = { onListDensityChange(density) },
                                    label = { Text(strings.densityName(density)) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(strings.showAvatarsLabel, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = settings.showAvatars, onCheckedChange = onShowAvatarsChange)
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.animationsEnabledLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = strings.animationsEnabledDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = settings.animationsEnabled,
                                onCheckedChange = onAnimationsEnabledChange
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(Modifier.height(10.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.language == AppLanguage.PERSIAN,
                                onClick = { onLanguageChange(AppLanguage.PERSIAN) },
                                label = { Text("فارسی (RTL)") }
                            )
                            FilterChip(
                                selected = settings.language == AppLanguage.ENGLISH,
                                onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                                label = { Text("English (LTR)") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsScreen(
    settings: UserSettings,
    strings: AppStrings,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onSoundEnabledChange: (Boolean) -> Unit,
    onPickRingtone: () -> Unit,
    onVibrationEnabledChange: (Boolean) -> Unit,
    onVibrationPatternChange: (VibrationPattern) -> Unit,
    onToggleAction: (NotificationActionType) -> Unit,
    onMoveAction: (NotificationActionType, Boolean) -> Unit,
    onNotifySpamChange: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onOpenSystemChannelSettings: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(strings.notificationsTitle, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(title = strings.notificationsTitle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.enableNotifications, style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = onNotificationsEnabledChange
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.notifySpamToggle, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.notifySpamMessages,
                            onCheckedChange = onNotifySpamChange
                        )
                    }
                }
            }

            // Sound & Vibration section
            item {
                SectionCard(title = "${strings.notifSound} & ${strings.notifVibration}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.notifSound, style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = settings.notificationSoundEnabled,
                            onCheckedChange = onSoundEnabledChange
                        )
                    }

                    if (settings.notificationSoundEnabled) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onPickRingtone),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.selectRingtone, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = settings.notificationSoundTitle.ifBlank { strings.defaultRingtone },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.notifVibration, style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = settings.notificationVibrationEnabled,
                            onCheckedChange = onVibrationEnabledChange
                        )
                    }

                    if (settings.notificationVibrationEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = strings.vibrationPatternLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VibrationPattern.entries.forEach { pattern ->
                                FilterChip(
                                    selected = settings.notificationVibrationPattern == pattern,
                                    onClick = { onVibrationPatternChange(pattern) },
                                    label = { Text(strings.vibrationName(pattern)) }
                                )
                            }
                        }
                    }
                }
            }

            // Customizable notification action buttons
            item {
                SectionCard(title = strings.notifButtonsTitle) {
                    Text(
                        text = strings.notifButtonsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    val orderedList = remember(settings.notificationActions) {
                        settings.notificationActions + NotificationActionType.entries.filter {
                            it !in settings.notificationActions
                        }
                    }

                    orderedList.forEach { actionType ->
                        val enabledIndex = settings.notificationActions.indexOf(actionType)
                        val isEnabled = enabledIndex >= 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleAction(actionType) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isEnabled,
                                onCheckedChange = { onToggleAction(actionType) }
                            )
                            Text(
                                text = strings.notificationActionName(actionType),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (isEnabled) {
                                IconButton(
                                    enabled = enabledIndex > 0,
                                    onClick = { onMoveAction(actionType, true) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    enabled = enabledIndex < settings.notificationActions.lastIndex,
                                    onClick = { onMoveAction(actionType, false) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Test notification + System channel settings
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSendTestNotification,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.sendTestNotification)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenSystemChannelSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.openSystemChannel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualSimSettingsScreen(
    settings: UserSettings,
    activeSims: List<SimInfo>,
    strings: AppStrings,
    onSimSendModeChange: (SimSendMode) -> Unit,
    onCompactSimBadgeChange: (Boolean) -> Unit,
    onDeliveryReportsChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(strings.simSettingsTitle, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(title = strings.activeSimsLabel) {
                    if (activeSims.isEmpty()) {
                        Text(
                            text = if (strings.isPersian) "سیم‌کارتی شناسایی نشد" else "No active SIM cards detected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        activeSims.forEach { sim ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SimBadgeChip(
                                    simSlot = sim.slotNumber,
                                    simDisplayName = sim.carrierName,
                                    isPersian = strings.isPersian,
                                    showCarrier = true,
                                    compactNumberOnly = false
                                )
                                if (sim.phoneNumber.isNotBlank()) {
                                    Text(
                                        text = sim.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = strings.deliveryReportsTitle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.deliveryReportsLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = strings.deliveryReportsDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.deliveryReportsEnabled,
                            onCheckedChange = onDeliveryReportsChange
                        )
                    }
                }
            }

            item {
                SectionCard(title = strings.simDisplayTitle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.compactSimBadgeLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = strings.compactSimBadgeDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.compactSimBadge,
                            onCheckedChange = onCompactSimBadgeChange
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimBadgeChip(
                            simSlot = 1,
                            simDisplayName = "IR-MCI",
                            isPersian = strings.isPersian,
                            showCarrier = true,
                            compactNumberOnly = settings.compactSimBadge
                        )
                        SimBadgeChip(
                            simSlot = 2,
                            simDisplayName = "Irancell",
                            isPersian = strings.isPersian,
                            showCarrier = true,
                            compactNumberOnly = settings.compactSimBadge
                        )
                    }
                }
            }

            item {
                SectionCard(title = strings.chooseSimTitle) {
                    SimSendMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSimSendModeChange(mode) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.simSendMode == mode,
                                onClick = { onSimSendModeChange(mode) }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.simSendModeName(mode),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterRulesScreen(
    rules: List<FilterRuleEntity>,
    strings: AppStrings,
    onAddRule: (pattern: String, matchType: FilterMatchType, category: FilterCategory, note: String) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(FilterCategory.SPAM) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredRules = remember(rules, selectedTab) {
        rules.filter { it.category == selectedTab }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(strings.spamAndBlockTitle, fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addPrefixRule)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedTab == FilterCategory.SPAM,
                    onClick = { selectedTab = FilterCategory.SPAM },
                    leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = {
                        val count = rules.count { it.category == FilterCategory.SPAM }
                        Text("${strings.spam} ($count)")
                    }
                )
                FilterChip(
                    selected = selectedTab == FilterCategory.BLOCKED,
                    onClick = { selectedTab = FilterCategory.BLOCKED },
                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = {
                        val count = rules.count { it.category == FilterCategory.BLOCKED }
                        Text("${strings.blocked} ($count)")
                    }
                )
            }

            if (filteredRules.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noRulesYet,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredRules, key = { it.id }) { rule ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.pattern,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = buildString {
                                            append(strings.matchTypeName(rule.matchType))
                                            if (rule.note.isNotBlank()) {
                                                append(" • ")
                                                append(rule.note)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddFilterRuleDialog(
            strings = strings,
            initialAddress = "",
            initialCategory = selectedTab,
            onConfirm = onAddRule,
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
internal fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
