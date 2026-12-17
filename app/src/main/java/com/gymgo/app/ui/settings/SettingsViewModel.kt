package com.gymgo.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gymgo.app.data.prefs.AppThemeMode
import com.gymgo.app.data.prefs.LiveUpdatePillMode
import com.gymgo.app.data.prefs.SetCheckMode
import com.gymgo.app.data.prefs.SettingsDataStore
import com.gymgo.app.data.prefs.UserSettings
import com.gymgo.app.data.prefs.WebDavConfig
import com.gymgo.app.data.repo.ExportBackupRepository
import com.gymgo.app.data.repo.PlanRepository
import com.gymgo.app.data.repo.WebDavRepository
import com.gymgo.app.domain.DateUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ExportRange(val label: String) {
    LAST_7("近 7 天"),
    LAST_14("近 14 天"),
    LAST_30("近 30 天"),
    ACTIVE_CYCLE("当前周期")
}

enum class ExportFormat(val label: String) {
    MARKDOWN("Markdown"),
    JSON("JSON")
}

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    private val exportBackupRepository: ExportBackupRepository,
    private val planRepository: PlanRepository,
    private val webDavRepository: WebDavRepository
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _selectedRange = MutableStateFlow(ExportRange.LAST_7)
    val selectedRange: StateFlow<ExportRange> = _selectedRange.asStateFlow()

    private val _selectedFormat = MutableStateFlow(ExportFormat.MARKDOWN)
    val selectedFormat: StateFlow<ExportFormat> = _selectedFormat.asStateFlow()

    private val _generatedPreview = MutableStateFlow("")
    val generatedPreview: StateFlow<String> = _generatedPreview.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun selectRange(range: ExportRange) {
        _selectedRange.value = range
    }

    fun selectFormat(format: ExportFormat) {
        _selectedFormat.value = format
    }

    fun setAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoStartRestTimer(enabled)
        }
    }

    fun setSetCheckMode(mode: SetCheckMode) {
        viewModelScope.launch {
            settingsDataStore.setSetCheckMode(mode)
        }
    }

    fun setLiveUpdatePillMode(mode: LiveUpdatePillMode) {
        viewModelScope.launch {
            settingsDataStore.setLiveUpdatePillMode(mode)
        }
    }

    fun setVibrate(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setVibrateOnFinish(enabled)
        }
    }

    fun setSound(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setSoundOnFinish(enabled)
        }
    }

    fun setDefaultRestSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsDataStore.setDefaultRestSeconds(seconds)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsDataStore.setThemeMode(mode)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setKeepScreenOn(enabled)
        }
    }

    fun saveFitnessGoal(goal: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            settingsDataStore.setFitnessGoal(goal)
            onDone()
        }
    }

    fun saveLekeShortcuts(show: Boolean, doorUri: String, scanUri: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            settingsDataStore.setLekeShortcuts(show, doorUri, scanUri)
            onDone()
        }
    }

    fun saveWebDavConfig(config: WebDavConfig, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            settingsDataStore.setWebDavConfig(config)
            onDone()
        }
    }

    fun testWebDav(config: WebDavConfig, onResult: (Result<String>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                settingsDataStore.setWebDavConfig(config)
                val result = webDavRepository.testConnection(config)
                onResult(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun uploadWebDavBackup(config: WebDavConfig, onResult: (Result<Long>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                settingsDataStore.setWebDavConfig(config)
                val result = webDavRepository.uploadBackup(config)
                onResult(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun restoreWebDavBackup(config: WebDavConfig, onResult: (Result<Unit>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                settingsDataStore.setWebDavConfig(config)
                val result = webDavRepository.downloadAndRestoreLatest(config)
                onResult(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun generateAiReview(onReady: (String) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val today = DateUtils.today()
                val (startDate, endDate) = when (_selectedRange.value) {
                    ExportRange.LAST_7 -> today.minusDays(6) to today
                    ExportRange.LAST_14 -> today.minusDays(13) to today
                    ExportRange.LAST_30 -> today.minusDays(29) to today
                    ExportRange.ACTIVE_CYCLE -> {
                        val active = planRepository.getActiveCycleForDate(DateUtils.todayIso())
                        if (active != null) {
                            val start = DateUtils.parseIso(active.cycle.startDate) ?: today.minusDays(6)
                            val cycleEnd = DateUtils.parseIso(active.cycle.endDate) ?: today
                            val clampedEnd = if (cycleEnd.isAfter(today)) today else cycleEnd
                            start to if (clampedEnd.isBefore(start)) start else clampedEnd
                        } else {
                            today.minusDays(6) to today
                        }
                    }
                }
                val pkg = exportBackupRepository.buildAiReviewPackage(startDate, endDate)
                val formatted = when (_selectedFormat.value) {
                    ExportFormat.MARKDOWN -> exportBackupRepository.formatAiReviewAsMarkdown(pkg)
                    ExportFormat.JSON -> exportBackupRepository.formatAiReviewAsJson(pkg)
                }
                _generatedPreview.value = formatted
                onReady(formatted)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportFullJson(onReady: (String) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val json = exportBackupRepository.exportFullBackupJson()
                onReady(json)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importFullJson(raw: String, onDone: (Result<Unit>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = exportBackupRepository.importFullBackupJson(raw)
                onDone(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportDb(uri: Uri, onDone: (Result<Unit>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = exportBackupRepository.exportDatabaseFile(uri)
                onDone(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importDb(uri: Uri, onDone: (Result<Unit>) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = exportBackupRepository.importDatabaseFile(uri)
                onDone(result)
            } finally {
                _isBusy.value = false
            }
        }
    }

    companion object {
        fun factory(
            settingsDataStore: SettingsDataStore,
            exportBackupRepository: ExportBackupRepository,
            planRepository: PlanRepository,
            webDavRepository: WebDavRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    settingsDataStore = settingsDataStore,
                    exportBackupRepository = exportBackupRepository,
                    planRepository = planRepository,
                    webDavRepository = webDavRepository
                ) as T
            }
        }
    }
}
