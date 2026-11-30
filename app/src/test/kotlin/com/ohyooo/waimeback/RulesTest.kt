package com.ohyooo.waimeback

import java.util.Locale

object RulesTest {
    private var checks = 0
    private fun check(ok: Boolean, label: String) {
        checks++
        if (!ok) throw AssertionError(label)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        check(Rules.supports("com.microsoft.rdc.androidx", "11.0.26101.14342", 214342), "exact target")
        check(!Rules.supports("com.microsoft.rdc.androidx", "11.0.26101.14343", 214343), "new version disabled")
        check(!Rules.supports("com.microsoft.rdc.androidx", "11.0.26101.14342", 214343), "version code guard")
        check(!Rules.supports("com.other.app", "11.0.26101.14342", 214342), "package guard")
        check(Rules.knownEditor(Rules.PACKAGE, 0xa0091, "nm"), "exact observed editor")
        check(!Rules.knownEditor(Rules.PACKAGE, 0xa0091, "auth"), "never regular login editor")
        check(!Rules.knownEditor(Rules.PACKAGE, 0x81, "nm"), "never ordinary password editor")
        check(!Rules.knownEditor("other", 0xa0091, "nm"), "never another app")
        check(Rules.UNICODE_INPUT_TYPE == 0x20001, "normal multiline, no password/no-suggestions flag")
        check(Rules.sendAsText("中文候选词"), "committed phrase")
        check(Rules.sendAsText("😀𠮷"), "supplementary code points")
        check(Rules.sendAsText("a\nb"), "multiline committed text")
        check(!Rules.sendAsText(null) && !Rules.sendAsText(""), "empty text not sent")
        check(Rules.isEnter("\n") && !Rules.sendAsText("\n"), "Enter stays a key")
        for (tag in LocaleCatalog.TEXT.keys) {
            val locale = listOf(Locale.forLanguageTag(tag))
            check(Strings.replacement("use_scan_code", locale) == LocaleCatalog.TEXT.getValue(tag)[0], tag + " title")
            check(Strings.replacement("use_scan_code_content", locale) == LocaleCatalog.TEXT.getValue(tag)[1], tag + " summary")
        }
        check(Strings.replacement("use_scan_code", listOf(Locale.forLanguageTag("zh-HK")))!!.contains("遠端"), "Traditional fallback")
        check(Strings.replacement("use_scan_code", listOf(Locale.forLanguageTag("zh-Hans-HK")))!!.contains("远程"), "Explicit script wins")
        check(Strings.replacement("use_scan_code", listOf(Locale.forLanguageTag("ko-KR"), Locale.JAPAN))!!.contains("リモート"), "Ordered locale fallback")
        check(Strings.replacement("password_title", listOf(Locale.JAPAN)) == null, "unrelated resource untouched")
        println("Rules checks: $checks")
    }
}
