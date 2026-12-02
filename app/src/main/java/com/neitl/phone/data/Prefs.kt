package com.neitl.phone.data

import android.content.Context
import android.content.SharedPreferences
import com.neitl.phone.ui.ThemeId

class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeId(): ThemeId = ThemeId.fromId(sp.getString(KEY_THEME_ID, ThemeId.OLED.id))

    fun hasExplicitTheme(): Boolean = sp.getBoolean(KEY_THEME_EXPLICIT, false)

    fun setThemeId(id: ThemeId, explicit: Boolean = true) {
        sp.edit()
            .putString(KEY_THEME_ID, id.id)
            .apply {
                if (explicit) putBoolean(KEY_THEME_EXPLICIT, true)
            }
            .apply()
    }

    /**
     * Adopts a theme synced from NEITL Launcher unless the user explicitly chose a theme in Phone.
     * Returns true if the active theme changed.
     */
    fun adoptSyncedThemeIfNotOverridden(themeIdStr: String?): Boolean {
        if (themeIdStr.isNullOrBlank() || hasExplicitTheme()) return false
        val incoming = ThemeId.entries.firstOrNull { it.id == themeIdStr } ?: return false
        if (incoming == getThemeId()) return false
        setThemeId(incoming, explicit = false)
        return true
    }

    companion object {
        private const val PREFS_NAME = "neitl_phone_prefs"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_THEME_EXPLICIT = "theme_explicit"
    }
}
