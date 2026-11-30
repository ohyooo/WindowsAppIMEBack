package com.ohyooo.waimeback

import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.TextAttribute

internal open class ScancodeConnection(original: InputConnection) : InputConnectionWrapper(original, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        Rules.isEnter(text) && super.commitText(text, newCursorPosition)

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean = false
    override fun setComposingRegion(start: Int, end: Int): Boolean = false
}

internal open class ScancodeConnection33(original: InputConnection) : ScancodeConnection(original) {
    override fun commitText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean =
        Rules.isEnter(text) && super.commitText(text, newCursorPosition, textAttribute)

    override fun setComposingText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean = false
    override fun setComposingRegion(start: Int, end: Int, textAttribute: TextAttribute?): Boolean = false
}

internal class ScancodeConnection34(original: InputConnection) : ScancodeConnection33(original) {
    override fun replaceText(
        start: Int, end: Int, text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?,
    ): Boolean = false
}
