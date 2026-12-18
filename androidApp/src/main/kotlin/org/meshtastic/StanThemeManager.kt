package org.meshtastic.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.meshtastic.core.ui.theme.AppColorPalette

object StanThemeManager {
    private const val PREFS_NAME = "stan_theme"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_APPEARANCE_MODE = "appearance_mode"

    const val THEME_PURPLE = "PURPLE"
    const val THEME_OLIVE = "OLIVE"

    const val MODE_DARK = "DARK"
    const val MODE_LIGHT = "LIGHT"

    var colorTheme by mutableStateOf(THEME_PURPLE)
        private set

    var appearanceMode by mutableStateOf(MODE_DARK)
        private set

    val isDarkTheme: Boolean
        get() = appearanceMode != MODE_LIGHT

    val currentPalette: AppColorPalette
        get() = when (colorTheme) {
            THEME_OLIVE -> AppColorPalette.OLIVE
            else -> AppColorPalette.PURPLE
        }

    // Retained as a property so Android's WeakHashMap listener is not garbage-collected
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        colorTheme = prefs.getString(KEY_COLOR_THEME, THEME_PURPLE) ?: THEME_PURPLE
        appearanceMode = prefs.getString(KEY_APPEARANCE_MODE, MODE_DARK) ?: MODE_DARK

        if (prefListener == null) {
            prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
                when (key) {
                    KEY_COLOR_THEME -> {
                        colorTheme = sharedPrefs.getString(KEY_COLOR_THEME, THEME_PURPLE) ?: THEME_PURPLE
                    }

                    KEY_APPEARANCE_MODE -> {
                        appearanceMode = sharedPrefs.getString(KEY_APPEARANCE_MODE, MODE_DARK) ?: MODE_DARK
                    }
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(prefListener)
        }
    }
}