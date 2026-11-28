package com.ohyooo.waimeback

import java.util.Locale

internal object Strings {
    fun replacement(key: String, preferred: List<Locale>): String? {
        val column = when (key) {
            "settings_scancode_enabled_title", "use_scan_code" -> 0
            "settings_scancode_enabled_summary", "use_scan_code_content" -> 1
            else -> return null
        }
        for (locale in preferred) {
            LocaleCatalog.TEXT[locale.stripExtensions().toLanguageTag()]?.let { return it[column] }
            val region = locale.country
            val language = when (locale.language) {
                "zh" -> if (locale.script == "Hant" ||
                    (locale.script.isEmpty() && region in setOf("TW", "HK", "MO"))
                ) "zh-TW" else "zh-CN"
                "pt" -> "pt-BR"
                "no" -> "nb"
                else -> locale.language
            }
            LocaleCatalog.TEXT[language]?.let { return it[column] }
        }
        return LocaleCatalog.TEXT.getValue("en")[column]
    }
}
