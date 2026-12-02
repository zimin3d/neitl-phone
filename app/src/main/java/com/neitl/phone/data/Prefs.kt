package com.neitl.phone.data

import android.content.Context
import android.content.SharedPreferences
import com.neitl.phone.ui.ThemeId

class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeId(): ThemeId = ThemeId.fromId(sp.getString(KEY_THEME_ID, ThemeId.OLED.id))

    fun setThemeId(id: ThemeId) {
        sp.edit().putString(KEY_THEME_ID, id.id).apply()
    }

    companion object {
        private const val PREFS_NAME = "neitl_phone_prefs"
        private const val KEY_THEME_ID = "theme_id"
    }
}
