package com.starmoor.sensedark.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ZH_CN("zh-CN"),
    RU("ru"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim().orEmpty().lowercase(Locale.ROOT)
            return when {
                normalized.isEmpty() -> SYSTEM
                normalized.startsWith("zh") -> ZH_CN
                normalized.startsWith("ru") -> RU
                normalized.startsWith("en") -> EN
                else -> SYSTEM
            }
        }
    }
}

object LocaleHelper {

    private const val PREF_NAME = "sensedark_locale"
    private const val KEY_LANGUAGE = "app_language"

    fun getSavedLanguage(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val appLocales = localeManager?.applicationLocales
            if (appLocales != null && !appLocales.isEmpty) {
                return AppLanguage.fromTag(appLocales[0]?.toLanguageTag())
            }
            return AppLanguage.SYSTEM
        }
        val tag = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "")
        return AppLanguage.fromTag(tag)
    }

    /**
     * 保存并应用应用内语言。
     * @return 若需要调用 Activity.recreate() 立即刷新界面则返回 true（Android 12 及以下）。
     */
    fun setAppLanguage(context: Context, language: AppLanguage): Boolean {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.tag)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            localeManager?.applicationLocales = if (language == AppLanguage.SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            return false
        }
        return true
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val language = getSavedLanguage(base)
        if (language == AppLanguage.SYSTEM) {
            return base
        }
        val locale = Locale.forLanguageTag(language.tag)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }
}
