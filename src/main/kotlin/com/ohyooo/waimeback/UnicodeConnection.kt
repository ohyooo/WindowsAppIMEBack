package com.ohyooo.waimeback

import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.TextAttribute
import android.widget.EditText

internal open class UnicodeConnection(
    original: InputConnection,
    protected val view: EditText,
    protected val bridge: WindowsIme.Bridge,
) : InputConnectionWrapper(original, false) {
    protected fun local(action: () -> Boolean): Boolean = bridge.locally(bridge.watcher(view), action)

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        local { super.setComposingText(text, newCursorPosition) }

    override fun setComposingRegion(start: Int, end: Int): Boolean =
        local { super.setComposingRegion(start, end) }

    override fun finishComposingText(): Boolean = local { super.finishComposingText() }

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        val originalEdit = { super.commitText(text, newCursorPosition) }
        return bridge.commit(view, text, originalEdit, originalEdit)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
        if (view.length() != 0) local { super.deleteSurroundingText(beforeLength, afterLength) }
        else super.deleteSurroundingText(beforeLength, afterLength)

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
        if (view.length() != 0) local { super.deleteSurroundingTextInCodePoints(beforeLength, afterLength) }
        else super.deleteSurroundingText(beforeLength, afterLength)
}

// Keep newer Android types out of the base class's method signatures.
internal open class Connection33(
    original: InputConnection, view: EditText, bridge: WindowsIme.Bridge,
) : UnicodeConnection(original, view, bridge) {
    override fun setComposingText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean =
        local { super.setComposingText(text, newCursorPosition, textAttribute) }

    override fun setComposingRegion(start: Int, end: Int, textAttribute: TextAttribute?): Boolean =
        local { super.setComposingRegion(start, end, textAttribute) }

    override fun commitText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean {
        val originalEdit = { super.commitText(text, newCursorPosition, textAttribute) }
        return bridge.commit(view, text, originalEdit, originalEdit)
    }
}

internal class Connection34(
    original: InputConnection, view: EditText, bridge: WindowsIme.Bridge,
) : Connection33(original, view, bridge) {
    override fun replaceText(
        start: Int, end: Int, text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?,
    ): Boolean = bridge.commit(view, text,
        { super.replaceText(start, end, text, newCursorPosition, textAttribute) },
        { super.commitText(text, newCursorPosition, textAttribute) },
    )
}
