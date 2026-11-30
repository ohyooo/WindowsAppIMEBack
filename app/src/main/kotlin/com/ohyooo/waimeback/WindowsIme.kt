package com.ohyooo.waimeback

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import android.os.Build
import android.text.Selection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import java.lang.reflect.Field
import java.lang.reflect.Method

internal object WindowsIme {
    private const val EDITOR = "com.microsoft.a3rdc.desktop.view.ForwardEditText"
    private const val HANDLER = "com.microsoft.a3rdc.desktop.view.input.BaseInputHandler"
    private const val WATCHER = "com.microsoft.windowsapp.input.text.InputTextWatcher"
    private const val PROCESSOR = "com.microsoft.windowsapp.input.text.InputTextProcessor"
    private const val RDP = "com.microsoft.a3rdc.rdp.RdpInputConnection"

    interface Hooks {
        fun before(method: Method, callback: (Any?, Array<out Any?>) -> Boolean): () -> Unit
        fun after(method: Method, callback: (Any?, Array<out Any?>, Any?) -> Any?): () -> Unit
    }

    fun attach(context: Context, loader: ClassLoader, hooks: Hooks) {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(Rules.PACKAGE, 0)
        if (Rules.supports(info.packageName, info.versionName, info.longVersionCode)) install(context, loader, hooks)
    }

    private fun Class<*>.checkedField(name: String, expected: Class<*>): Field =
        getDeclaredField(name).apply {
            if (type != expected) throw NoSuchFieldException(name)
            isAccessible = true
        }

    private fun install(context: Context, loader: ClassLoader, api: Hooks) {
        fun appClass(name: String): Class<*> = Class.forName(name, false, loader)
        val editor = appClass(EDITOR)
        val watcher = appClass(WATCHER)
        val processor = appClass(PROCESSOR)
        val handler = appClass(HANDLER)
        val rdp = appClass(RDP)
        val callback = appClass("e5")
        val listener = appClass("com.microsoft.a3rdc.desktop.view.input.IOnKeyInputListener")
        val createConnection = editor.getDeclaredMethod("onMAMCreateInputConnection", EditorInfo::class.java)
        val watch = watcher.getDeclaredMethod("onTextChanged", CharSequence::class.java, Int::class.java, Int::class.java, Int::class.java)
        val sendCode = rdp.getDeclaredMethod("sendUnicode", Int::class.java, Int::class.java)
        val sendString = rdp.getDeclaredMethod("sendUnicodeString", String::class.java)
        val send = callback.getDeclaredMethod("invoke", Any::class.java).apply { isAccessible = true }
        val bridge = Bridge(
            editor.checkedField("n", listener), handler.checkedField("r", watcher),
            watcher.checkedField("i", processor), processor.checkedField("b", callback), send,
        )
        check(EditText::class.java.isAssignableFrom(editor) &&
            handler.isAssignableFrom(appClass("com.microsoft.a3rdc.desktop.view.input.InputHandler")) &&
            InputConnection::class.java.isAssignableFrom(createConnection.returnType)) { "Unexpected editor" }

        val prefs = context.getSharedPreferences(Rules.PREFERENCES, Context.MODE_PRIVATE)
        val hooks = mutableListOf<() -> Unit>()
        try {
            hooks += api.before(watch) { receiver, _ -> bridge.mutedWatcher.get() === receiver }
            hooks += api.before(sendCode) { _, _ -> scancode(prefs) }
            hooks += api.before(sendString) { _, _ -> scancode(prefs) }
            hooks += api.after(createConnection) { receiver, args, result ->
                val connection = result as? InputConnection ?: return@after result
                val info = args[0] as? EditorInfo ?: return@after result
                val view = receiver as EditText
                if (!Rules.knownEditor(view.context.packageName, info.inputType, info.privateImeOptions)) return@after result
                if (scancode(prefs)) {
                    return@after when {
                        Build.VERSION.SDK_INT >= 34 -> ScancodeConnection34(connection)
                        Build.VERSION.SDK_INT >= 33 -> ScancodeConnection33(connection)
                        else -> ScancodeConnection(connection)
                    }
                }
                val wrapped = when {
                    Build.VERSION.SDK_INT >= 34 -> Connection34(connection, view, bridge)
                    Build.VERSION.SDK_INT >= 33 -> Connection33(connection, view, bridge)
                    else -> UnicodeConnection(connection, view, bridge)
                }
                info.inputType = Rules.UNICODE_INPUT_TYPE
                info.imeOptions = (info.imeOptions and EditorInfo.IME_FLAG_FORCE_ASCII.inv()) or
                    EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                wrapped
            }
        } catch (failure: Throwable) {
            if (failure is RuntimeException || failure is ReflectiveOperationException || failure is LinkageError) {
                hooks.forEach { it() }
            }
            throw failure
        }
        installLabels(context, api)
    }

    private fun installLabels(context: Context, api: Hooks) {
        // Settings labels are optional; a missing resource must not disable the input fix.
        try {
            val labels = labels(context.resources)
            if (labels.isEmpty()) return
            api.after(Resources::class.java.getMethod("getText", Int::class.java)) { receiver, args, result ->
                val id = args.firstOrNull() as? Int ?: return@after result
                val key = labels[id] ?: return@after result
                val owner = receiver as? Resources ?: return@after result
                try {
                    if (owner.getResourcePackageName(id) != Rules.PACKAGE) return@after result
                    val locales = owner.configuration.locales
                    Strings.replacement(key, List(locales.size()) { locales[it] }) ?: result
                } catch (_: RuntimeException) {
                    result
                } catch (_: LinkageError) {
                    result
                }
            }
        } catch (_: Exception) {
            // Keep the original labels.
        } catch (_: LinkageError) {
            // Keep the original labels.
        }
    }

    private fun labels(resources: Resources): Map<Int, String> = buildMap {
        for (key in listOf("settings_scancode_enabled_title", "settings_scancode_enabled_summary",
            "use_scan_code", "use_scan_code_content")) {
            val id = resources.getIdentifier(key, "string", Rules.PACKAGE)
            if (id != 0) put(id, key)
        }
    }

    private fun scancode(prefs: SharedPreferences): Boolean = try {
        prefs.getBoolean(Rules.SCAN_CODES, false)
    } catch (_: ClassCastException) {
        true
    }

    class Bridge(
        private val editorListener: Field,
        private val handlerWatcher: Field,
        private val watcherProcessor: Field,
        private val processorCallback: Field,
        private val send: Method,
    ) {
        val mutedWatcher = ThreadLocal<Any>()

        fun watcher(view: Any): Any? = reflectionOrNull {
            val listener = editorListener.get(view)
            if (handlerWatcher.declaringClass.isInstance(listener)) handlerWatcher.get(listener) else null
        }

        fun locally(watcher: Any?, call: () -> Boolean): Boolean {
            if (watcher == null) return false
            val previous = mutedWatcher.get()
            mutedWatcher.set(watcher)
            return try {
                call()
            } finally {
                if (previous == null) mutedWatcher.remove() else mutedWatcher.set(previous)
            }
        }

        fun commit(view: EditText, text: CharSequence?, delegate: () -> Boolean, enter: () -> Boolean): Boolean =
            commit(watcher(view), text, delegate, enter) { clear(view) }

        internal fun commit(
            watcher: Any?, text: CharSequence?, delegate: () -> Boolean, enter: () -> Boolean, clear: () -> Boolean,
        ): Boolean {
            if (watcher == null) return false
            if (Rules.isEnter(text)) {
                locally(watcher, clear)
                return enter() // Keep native Enter behavior.
            }
            if (text.isNullOrEmpty()) return locally(watcher, delegate)
            val onText = reflectionOrNull {
                watcherProcessor.get(watcher)?.let { processorCallback.get(it) }
            } ?: return false
            val committed = text.toString()
            if (!locally(watcher, delegate)) return false
            return try {
                reflectionOrNull {
                    send.invoke(onText, committed) // The app's original whole-string Unicode callback.
                    true
                } ?: false
            } finally {
                locally(watcher, clear)
            }
        }

        private fun clear(view: EditText): Boolean {
            view.text?.let {
                it.clear()
                Selection.setSelection(it, 0)
            }
            return true
        }

        private inline fun <T> reflectionOrNull(action: () -> T): T? = try {
            action()
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}
