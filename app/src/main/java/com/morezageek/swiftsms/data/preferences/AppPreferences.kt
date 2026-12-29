package com.morezageek.swiftsms.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "swiftsms_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

enum class AccentColor {
    DYNAMIC,
    OCEAN,
    EMERALD,
    PURPLE,
    CORAL,
    AMBER,
    ROSE
}

enum class AppFont {
    VAZIRMATN,
    SAHEL,
    SYSTEM,
    SERIF,
    MONOSPACE
}

enum class BubbleStyle {
    MODERN_ROUNDED,
    MESSENGER_TAIL,
    CLASSIC,
    MINIMAL_OUTLINED,
    PILL,
    GRADIENT,
    ELEVATED_CARD,
    FLAT_ACCENT
}

enum class ListDensity {
    COMPACT,
    STANDARD,
    COZY
}

enum class AppLanguage {
    PERSIAN,
    ENGLISH
}

enum class SimSendMode {
    ASK_EVERY_TIME,
    ALWAYS_SIM_1,
    ALWAYS_SIM_2
}

enum class VibrationPattern(val timings: LongArray) {
    SHORT(longArrayOf(0, 120)),
    NORMAL(longArrayOf(0, 250, 140, 250)),
    LONG(longArrayOf(0, 550, 180, 550)),
    DOUBLE_PULSE(longArrayOf(0, 110, 90, 110, 240, 280)),
    TRIPLE_TAP(longArrayOf(0, 80, 75, 80, 75, 80))
}

enum class NotificationActionType {
    REPLY,
    MARK_AS_READ,
    COPY_OTP,
    MARK_SPAM,
    DELETE
}

@Immutable
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: AccentColor = AccentColor.OCEAN,
    val font: AppFont = AppFont.VAZIRMATN,
    val fontScale: Float = 1.0f,
    val bubbleStyle: BubbleStyle = BubbleStyle.MODERN_ROUNDED,
    val listDensity: ListDensity = ListDensity.STANDARD,
    val showAvatars: Boolean = true,
    val animationsEnabled: Boolean = true,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val simSendMode: SimSendMode = SimSendMode.ASK_EVERY_TIME,
    val compactSimBadge: Boolean = true,
    val deliveryReportsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notificationSoundEnabled: Boolean = true,
    val notificationSoundUri: String? = null,
    val notificationSoundTitle: String = "",
    val notificationVibrationEnabled: Boolean = true,
    val notificationVibrationPattern: VibrationPattern = VibrationPattern.NORMAL,
    val notificationChannelVersion: Int = 1,
    val notificationActions: List<NotificationActionType> = listOf(
        NotificationActionType.REPLY,
        NotificationActionType.MARK_AS_READ,
        NotificationActionType.COPY_OTP
    ),
    val notifySpamMessages: Boolean = false,
    val autoCheckUpdates: Boolean = true
) {
    val isPersian: Boolean get() = language == AppLanguage.PERSIAN
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val APP_FONT = stringPreferencesKey("app_font")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val BUBBLE_STYLE = stringPreferencesKey("bubble_style")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val SHOW_AVATARS = booleanPreferencesKey("show_avatars")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val LANGUAGE = stringPreferencesKey("language")
        val SIM_SEND_MODE = stringPreferencesKey("sim_send_mode")
        val COMPACT_SIM_BADGE = booleanPreferencesKey("compact_sim_badge")
        val DELIVERY_REPORTS_ENABLED = booleanPreferencesKey("delivery_reports_enabled")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_SOUND_ENABLED = booleanPreferencesKey("notif_sound_enabled")
        val NOTIF_SOUND_URI = stringPreferencesKey("notif_sound_uri")
        val NOTIF_SOUND_TITLE = stringPreferencesKey("notif_sound_title")
        val NOTIF_VIBRATION_ENABLED = booleanPreferencesKey("notif_vibration_enabled")
        val NOTIF_VIBRATION_PATTERN = stringPreferencesKey("notif_vibration_pattern")
        val NOTIF_CHANNEL_VERSION = intPreferencesKey("notif_channel_version")
        val NOTIF_ACTIONS = stringPreferencesKey("notif_actions")
        val NOTIFY_SPAM = booleanPreferencesKey("notify_spam")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawActions = prefs[Keys.NOTIF_ACTIONS]
        val parsedActions = if (rawActions == null) {
            UserSettings().notificationActions
        } else if (rawActions.isBlank()) {
            emptyList()
        } else {
            rawActions.split(",")
                .mapNotNull { token ->
                    runCatching { NotificationActionType.valueOf(token.trim()) }.getOrNull()
                }
                .distinct()
                .take(3)
        }

        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            accentColor = prefs[Keys.ACCENT_COLOR]?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() }
                ?: AccentColor.OCEAN,
            font = prefs[Keys.APP_FONT]?.let { runCatching { AppFont.valueOf(it) }.getOrNull() }
                ?: AppFont.VAZIRMATN,
            fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
            bubbleStyle = prefs[Keys.BUBBLE_STYLE]?.let { runCatching { BubbleStyle.valueOf(it) }.getOrNull() }
                ?: BubbleStyle.MODERN_ROUNDED,
            listDensity = prefs[Keys.LIST_DENSITY]?.let { runCatching { ListDensity.valueOf(it) }.getOrNull() }
                ?: ListDensity.STANDARD,
            showAvatars = prefs[Keys.SHOW_AVATARS] ?: true,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ENGLISH,
            simSendMode = prefs[Keys.SIM_SEND_MODE]?.let { runCatching { SimSendMode.valueOf(it) }.getOrNull() }
                ?: SimSendMode.ASK_EVERY_TIME,
            compactSimBadge = prefs[Keys.COMPACT_SIM_BADGE] ?: true,
            deliveryReportsEnabled = prefs[Keys.DELIVERY_REPORTS_ENABLED] ?: true,
            notificationsEnabled = prefs[Keys.NOTIF_ENABLED] ?: true,
            notificationSoundEnabled = prefs[Keys.NOTIF_SOUND_ENABLED] ?: true,
            notificationSoundUri = prefs[Keys.NOTIF_SOUND_URI]?.takeIf { it.isNotBlank() },
            notificationSoundTitle = prefs[Keys.NOTIF_SOUND_TITLE] ?: "",
            notificationVibrationEnabled = prefs[Keys.NOTIF_VIBRATION_ENABLED] ?: true,
            notificationVibrationPattern = prefs[Keys.NOTIF_VIBRATION_PATTERN]?.let {
                runCatching { VibrationPattern.valueOf(it) }.getOrNull()
            } ?: VibrationPattern.NORMAL,
            notificationChannelVersion = prefs[Keys.NOTIF_CHANNEL_VERSION] ?: 1,
            notificationActions = parsedActions,
            notifySpamMessages = prefs[Keys.NOTIFY_SPAM] ?: false,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true
        )
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentColor(color: AccentColor) {
        context.dataStore.edit { it[Keys.ACCENT_COLOR] = color.name }
    }

    suspend fun setFont(font: AppFont) {
        context.dataStore.edit { it[Keys.APP_FONT] = font.name }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setBubbleStyle(style: BubbleStyle) {
        context.dataStore.edit { it[Keys.BUBBLE_STYLE] = style.name }
    }

    suspend fun setListDensity(density: ListDensity) {
        context.dataStore.edit { it[Keys.LIST_DENSITY] = density.name }
    }

    suspend fun setShowAvatars(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_AVATARS] = show }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setSimSendMode(mode: SimSendMode) {
        context.dataStore.edit { it[Keys.SIM_SEND_MODE] = mode.name }
    }

    suspend fun setCompactSimBadge(compact: Boolean) {
        context.dataStore.edit { it[Keys.COMPACT_SIM_BADGE] = compact }
    }

    suspend fun setDeliveryReportsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DELIVERY_REPORTS_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIF_ENABLED] = enabled }
    }

    suspend fun setNotificationSoundEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[Keys.NOTIF_SOUND_ENABLED] = enabled
            it[Keys.NOTIF_CHANNEL_VERSION] = (it[Keys.NOTIF_CHANNEL_VERSION] ?: 1) + 1
        }
    }

    suspend fun setNotificationSound(uri: String?, title: String) {
        context.dataStore.edit {
            it[Keys.NOTIF_SOUND_URI] = uri ?: ""
            it[Keys.NOTIF_SOUND_TITLE] = title
            it[Keys.NOTIF_SOUND_ENABLED] = true
            it[Keys.NOTIF_CHANNEL_VERSION] = (it[Keys.NOTIF_CHANNEL_VERSION] ?: 1) + 1
        }
    }

    suspend fun setNotificationVibrationEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[Keys.NOTIF_VIBRATION_ENABLED] = enabled
            it[Keys.NOTIF_CHANNEL_VERSION] = (it[Keys.NOTIF_CHANNEL_VERSION] ?: 1) + 1
        }
    }

    suspend fun setNotificationVibrationPattern(pattern: VibrationPattern) {
        context.dataStore.edit {
            it[Keys.NOTIF_VIBRATION_PATTERN] = pattern.name
            it[Keys.NOTIF_VIBRATION_ENABLED] = true
            it[Keys.NOTIF_CHANNEL_VERSION] = (it[Keys.NOTIF_CHANNEL_VERSION] ?: 1) + 1
        }
    }

    suspend fun setNotificationActions(actions: List<NotificationActionType>) {
        context.dataStore.edit {
            it[Keys.NOTIF_ACTIONS] = actions.distinct().take(3).joinToString(",") { a -> a.name }
        }
    }

    suspend fun setNotifySpamMessages(notify: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_SPAM] = notify }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }
}
