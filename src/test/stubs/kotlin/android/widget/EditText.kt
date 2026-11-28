package android.widget

import android.text.Editable

open class EditText {
    open fun getText(): Editable = throw UnsupportedOperationException()
}
