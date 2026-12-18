package com.neitl.phone.data

import android.content.Context
import android.content.Intent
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

    fun getFontScale(): Float = sp.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.6f)

    fun setFontScale(scale: Float) {
        sp.edit().putFloat(KEY_FONT_SCALE, scale.coerceIn(0.85f, 1.6f)).apply()
    }

    fun isBoldText(): Boolean = sp.getBoolean(KEY_BOLD_TEXT, false)

    fun setBoldText(enabled: Boolean) {
        sp.edit().putBoolean(KEY_BOLD_TEXT, enabled).apply()
    }

    fun adoptSyncedTypography(intent: Intent?): Boolean {
        if (intent == null) return false
        var changed = false
        if (intent.hasExtra(EXTRA_FONT_SCALE)) {
            val incoming = intent.getFloatExtra(EXTRA_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.6f)
            if (incoming != getFontScale()) {
                setFontScale(incoming)
                changed = true
            }
        }
        if (intent.hasExtra(EXTRA_BOLD_TEXT)) {
            val incomingBold = intent.getBooleanExtra(EXTRA_BOLD_TEXT, false)
            if (incomingBold != isBoldText()) {
                setBoldText(incomingBold)
                changed = true
            }
        }
        return changed
    }

    fun isContactsOnlyCallsEnabled(): Boolean = sp.getBoolean(KEY_CONTACTS_ONLY_CALLS, false)

    fun setContactsOnlyCallsEnabled(enabled: Boolean) {
        sp.edit().putBoolean(KEY_CONTACTS_ONLY_CALLS, enabled).apply()
    }

    companion object {
        const val EXTRA_FONT_SCALE = "com.neitl.EXTRA_FONT_SCALE"
        const val EXTRA_BOLD_TEXT = "com.neitl.EXTRA_BOLD_TEXT"
        private const val PREFS_NAME = "neitl_phone_prefs"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_THEME_EXPLICIT = "theme_explicit"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_BOLD_TEXT = "bold_text"
        private const val KEY_CONTACTS_ONLY_CALLS = "contacts_only_calls"
    }
}
