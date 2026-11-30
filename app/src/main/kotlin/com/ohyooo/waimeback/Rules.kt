package com.ohyooo.waimeback

internal object Rules {
    const val PACKAGE = "com.microsoft.rdc.androidx"
    const val VERSION = "11.0.26101.14342"
    const val VERSION_CODE = 214342L
    const val PREFERENCES = "app_settings"
    const val SCAN_CODES = "scancode_enabled_v2"
    const val STOCK_INPUT_TYPE = 0x000a0091
    const val UNICODE_INPUT_TYPE = 0x00020001

    fun supports(packageName: String?, version: String?, code: Long): Boolean =
        packageName == PACKAGE && version == VERSION && code == VERSION_CODE

    fun knownEditor(packageName: String?, inputType: Int, privateImeOptions: String?): Boolean =
        packageName == PACKAGE && inputType == STOCK_INPUT_TYPE && privateImeOptions == "nm"

    fun isEnter(text: CharSequence?): Boolean = text?.length == 1 && text[0] == '\n'

    fun sendAsText(text: CharSequence?): Boolean = !text.isNullOrEmpty() && !isEnter(text)
}
