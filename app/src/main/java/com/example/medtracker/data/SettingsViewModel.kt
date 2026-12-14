package com.example.medtracker.data

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Настройки внешнего вида; сохраняются между запусками (SharedPreferences). */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _lightTheme = MutableStateFlow(prefs.getBoolean("light_theme", false))
    val lightTheme: StateFlow<Boolean> = _lightTheme.asStateFlow()

    private val _realism = MutableStateFlow(prefs.getBoolean("realism", false))
    val realism: StateFlow<Boolean> = _realism.asStateFlow()

    fun setLightTheme(on: Boolean) {
        _lightTheme.value = on
        prefs.edit().putBoolean("light_theme", on).apply()
    }

    fun setRealism(on: Boolean) {
        _realism.value = on
        prefs.edit().putBoolean("realism", on).apply()
    }
}
