package com.polka.app.data

import android.content.Context

class CostSettings(context: Context) {
    private val preferences = context.getSharedPreferences("polka_cost_settings", Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    companion object {
        private const val KEY_ENABLED = "cost_tracking_enabled"
    }
}
