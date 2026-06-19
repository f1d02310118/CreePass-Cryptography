package com.razyntha.creepass.core.security

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("creepass_settings", Context.MODE_PRIVATE)

    var autoLockMillis: Long
        get() = prefs.getLong(KEY_AUTO_LOCK, 60_000L)
        set(value) = prefs.edit().putLong(KEY_AUTO_LOCK, value).apply()

    var clipboardClearMillis: Long
        get() = prefs.getLong(KEY_CLIPBOARD, 30_000L)
        set(value) = prefs.edit().putLong(KEY_CLIPBOARD, value).apply()

    var pbkdf2Iterations: Int
        get() = prefs.getInt(KEY_ITERATIONS, 600_000)
        set(value) = prefs.edit().putInt(KEY_ITERATIONS, value.coerceIn(600_000, 2_000_000)).apply()

    var sortOrder: String
        get() = prefs.getString(KEY_SORT, "TITLE_ASC") ?: "TITLE_ASC"
        set(value) = prefs.edit().putString(KEY_SORT, value).apply()

    companion object {
        private const val KEY_AUTO_LOCK = "auto_lock"
        private const val KEY_CLIPBOARD = "clipboard_clear"
        private const val KEY_ITERATIONS = "pbkdf2_iterations"
        private const val KEY_SORT = "sort_order"
    }
}
