package com.gymgo.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gymgo_settings")

enum class AppThemeMode(val label: String) {
    DARK("深色"),
    LIGHT("亮色"),
    SYSTEM("跟随系统");

    companion object {
        fun fromString(raw: String?): AppThemeMode = entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class SetCheckMode(val label: String, val description: String) {
    QUICK_CHECK("快捷打勾", "单击按当前设定直接打勾，长按弹窗编辑并在确认后打勾"),
    CONFIRM_DIALOG("弹窗确认", "单击组数触发弹窗确认重量、次数与组休，确认后自动打勾");

    companion object {
        fun fromString(raw: String?): SetCheckMode = entries.firstOrNull { it.name == raw } ?: QUICK_CHECK
    }
}

enum class LiveUpdatePillMode(val label: String, val description: String) {
    UNLOCKED_ONLY(
        "锁屏切默认",
        "亮屏解锁时胶囊每秒跳动；息屏/锁屏切回默认标题（不卡死在旧秒数、不反复弹窗），推荐澎湃 OS"
    ),
    ALWAYS_TICK(
        "始终跳秒",
        "含息屏/AOD/锁屏在内每秒刷新胶囊（基于静音默认通道，部分机型可能略增耗电或闪动）"
    ),
    NATIVE_AOSP(
        "AOSP 原生",
        "不传静态短文本、不每秒发通知，完全由系统原生计时器走秒（最省电，推荐原生 Android）"
    );

    companion object {
        fun fromString(raw: String?): LiveUpdatePillMode =
            entries.firstOrNull { it.name == raw } ?: UNLOCKED_ONLY
    }
}

const val DEFAULT_WEBDAV_SUBDIR = "GymGo"

data class WebDavConfig(
    val url: String = "",
    val directory: String = DEFAULT_WEBDAV_SUBDIR,
    val username: String = "",
    val password: String = ""
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

const val DEFAULT_LEKE_DOOR_URI = "lekefitness://app.leoao.com/platform/widgetOpenDoor"
const val DEFAULT_LEKE_SCAN_URI = "lekefitness://app.leoao.com/platform/widgetScanQR"

data class UserSettings(
    val autoStartRestTimer: Boolean = true,
    val setCheckMode: SetCheckMode = SetCheckMode.QUICK_CHECK,
    val liveUpdatePillMode: LiveUpdatePillMode = LiveUpdatePillMode.UNLOCKED_ONLY,
    val vibrateOnTimerFinish: Boolean = true,
    val soundOnTimerFinish: Boolean = true,
    val defaultRestSeconds: Int = 90,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val keepScreenOnDuringWorkout: Boolean = false,
    val fitnessGoal: String = "",
    val webDav: WebDavConfig = WebDavConfig(),
    val lastWebDavSyncMillis: Long = 0L,
    val showLekeShortcuts: Boolean = true,
    val lekeDoorUri: String = DEFAULT_LEKE_DOOR_URI,
    val lekeScanUri: String = DEFAULT_LEKE_SCAN_URI
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val AUTO_START_REST_TIMER = booleanPreferencesKey("auto_start_rest_timer")
        val SET_CHECK_MODE = stringPreferencesKey("set_check_mode")
        val LIVE_UPDATE_PILL_MODE = stringPreferencesKey("live_update_pill_mode")
        val VIBRATE_ON_FINISH = booleanPreferencesKey("vibrate_on_timer_finish")
        val SOUND_ON_FINISH = booleanPreferencesKey("sound_on_timer_finish")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_during_workout")
        val FITNESS_GOAL = stringPreferencesKey("fitness_goal")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_DIRECTORY = stringPreferencesKey("webdav_directory")
        val WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val WEBDAV_PASSWORD = stringPreferencesKey("webdav_password")
        val LAST_WEBDAV_SYNC = longPreferencesKey("last_webdav_sync_millis")
        val SHOW_LEKE_SHORTCUTS = booleanPreferencesKey("show_leke_shortcuts")
        val LEKE_DOOR_URI = stringPreferencesKey("leke_door_uri")
        val LEKE_SCAN_URI = stringPreferencesKey("leke_scan_uri")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            autoStartRestTimer = prefs[Keys.AUTO_START_REST_TIMER] ?: true,
            setCheckMode = SetCheckMode.fromString(prefs[Keys.SET_CHECK_MODE]),
            liveUpdatePillMode = LiveUpdatePillMode.fromString(prefs[Keys.LIVE_UPDATE_PILL_MODE]),
            vibrateOnTimerFinish = prefs[Keys.VIBRATE_ON_FINISH] ?: true,
            soundOnTimerFinish = prefs[Keys.SOUND_ON_FINISH] ?: true,
            defaultRestSeconds = prefs[Keys.DEFAULT_REST_SECONDS] ?: 90,
            themeMode = AppThemeMode.fromString(prefs[Keys.THEME_MODE]),
            keepScreenOnDuringWorkout = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            fitnessGoal = prefs[Keys.FITNESS_GOAL] ?: "",
            webDav = WebDavConfig(
                url = prefs[Keys.WEBDAV_URL] ?: "",
                directory = prefs[Keys.WEBDAV_DIRECTORY] ?: DEFAULT_WEBDAV_SUBDIR,
                username = prefs[Keys.WEBDAV_USERNAME] ?: "",
                password = prefs[Keys.WEBDAV_PASSWORD] ?: ""
            ),
            lastWebDavSyncMillis = prefs[Keys.LAST_WEBDAV_SYNC] ?: 0L,
            showLekeShortcuts = prefs[Keys.SHOW_LEKE_SHORTCUTS] ?: true,
            lekeDoorUri = prefs[Keys.LEKE_DOOR_URI]?.takeIf { it.isNotBlank() } ?: DEFAULT_LEKE_DOOR_URI,
            lekeScanUri = prefs[Keys.LEKE_SCAN_URI]?.takeIf { it.isNotBlank() } ?: DEFAULT_LEKE_SCAN_URI
        )
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun setAutoStartRestTimer(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_START_REST_TIMER] = enabled }
    }

    suspend fun setSetCheckMode(mode: SetCheckMode) {
        context.dataStore.edit { it[Keys.SET_CHECK_MODE] = mode.name }
    }

    suspend fun setLiveUpdatePillMode(mode: LiveUpdatePillMode) {
        context.dataStore.edit { it[Keys.LIVE_UPDATE_PILL_MODE] = mode.name }
    }

    suspend fun setVibrateOnFinish(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VIBRATE_ON_FINISH] = enabled }
    }

    suspend fun setSoundOnFinish(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ON_FINISH] = enabled }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceIn(15, 600) }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setFitnessGoal(goal: String) {
        context.dataStore.edit { it[Keys.FITNESS_GOAL] = goal.trim() }
    }

    suspend fun setWebDavConfig(config: WebDavConfig) {
        context.dataStore.edit {
            it[Keys.WEBDAV_URL] = config.url.trim()
            it[Keys.WEBDAV_DIRECTORY] = config.directory.trim().trim('/')
            it[Keys.WEBDAV_USERNAME] = config.username.trim()
            it[Keys.WEBDAV_PASSWORD] = config.password
        }
    }

    suspend fun setLastWebDavSyncMillis(millis: Long) {
        context.dataStore.edit { it[Keys.LAST_WEBDAV_SYNC] = millis }
    }

    suspend fun setLekeShortcuts(show: Boolean, doorUri: String, scanUri: String) {
        context.dataStore.edit {
            it[Keys.SHOW_LEKE_SHORTCUTS] = show
            it[Keys.LEKE_DOOR_URI] = doorUri.trim().ifBlank { DEFAULT_LEKE_DOOR_URI }
            it[Keys.LEKE_SCAN_URI] = scanUri.trim().ifBlank { DEFAULT_LEKE_SCAN_URI }
        }
    }
}
