package com.ohyooo.waimeback

import java.io.IOException
import java.util.Locale
import java.util.Properties

internal object Strings {
    private val loaded = mutableMapOf<String, Properties>()

    fun replacement(key: String, preferred: List<Locale>): String? {
        val entry = when (key) {
            "settings_scancode_enabled_title", "use_scan_code" -> "title"
            "settings_scancode_enabled_summary", "use_scan_code_content" -> "summary"
            else -> return null
        }
        for (locale in preferred) {
            value(locale.stripExtensions().toLanguageTag(), entry)?.let { return it }
            val language = when (locale.language) {
                "zh" -> if (locale.script == "Hant" ||
                    (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
                ) "zh-TW" else "zh-CN"
                "pt" -> "pt-BR"
                "no" -> "nb"
                else -> locale.language
            }
            value(language, entry)?.let { return it }
        }
        return value("en", entry)
    }

    @Synchronized
    private fun value(tag: String, entry: String): String? {
        val strings = loaded[tag] ?: read(tag)?.also { loaded[tag] = it }
        return strings?.getProperty(entry)
    }

    // Use the module's APK class loader, not the Windows App resource package.
    private fun read(tag: String): Properties? = try {
        Strings::class.java.getResourceAsStream("/imeback/$tag.properties")
            ?.bufferedReader(Charsets.UTF_8)?.use { reader -> Properties().apply { load(reader) } }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
