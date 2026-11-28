package com.ohyooo.waimeback

import android.text.Editable
import android.widget.EditText
import java.lang.reflect.Field

object BridgeTest {
    class Buffer : Editable {
        var text = ""
        override fun clear() { text = "" }
    }

    class Editor : EditText() {
        @JvmField val listener = Handler()
        val local = Buffer()
        override fun getText(): Editable = local
    }

    class Handler { @JvmField val watcher = Watcher() }
    class Watcher { @JvmField val processor = Processor() }
    class Processor { @JvmField val callback = Receiver() }

    class Receiver {
        val sent = mutableListOf<String>()
        fun accept(value: Any) { sent.add(value as String) }
    }

    private var checks = 0
    private fun check(ok: Boolean, label: String) {
        checks++
        if (!ok) throw AssertionError(label)
    }

    private fun Class<*>.field(name: String): Field = getDeclaredField(name).apply { isAccessible = true }

    @JvmStatic
    fun main(args: Array<String>) {
        val bridge = WindowsIme.Bridge(
            Editor::class.java.field("listener"), Handler::class.java.field("watcher"),
            Watcher::class.java.field("processor"), Processor::class.java.field("callback"),
            Receiver::class.java.getMethod("accept", Any::class.java),
        )
        val view = Editor()
        val watcher = view.listener.watcher
        val receiver = watcher.processor.callback
        val stockEvents = mutableListOf<String>()
        fun localEdit(value: String): Boolean {
            view.local.text = value
            if (bridge.mutedWatcher.get() !== watcher) stockEvents.add(value)
            return true
        }

        check(bridge.locally(watcher) { localEdit("ni") }, "temporary text accepted")
        check(bridge.locally(watcher) { localEdit("nihao") }, "temporary text updated")
        check(stockEvents.isEmpty() && receiver.sent.isEmpty(), "temporary text stays local")
        check(bridge.commit(view, "你好", { localEdit("你好") }, { false }), "candidate accepted")
        check(receiver.sent == listOf("你好") && stockEvents.isEmpty(), "only final candidate, exactly once")
        check(view.local.text.isEmpty() && bridge.mutedWatcher.get() == null, "buffer and mute cleared")
        check(bridge.commit(view, "𠮷😀", { localEdit("𠮷😀") }, { false }), "supplementary candidate")
        check(receiver.sent == listOf("你好", "𠮷😀"), "whole UTF-16 String preserved")
        for (sample in listOf("日本語", "안녕하세요", "العربية", "नमस्ते")) {
            check(bridge.commit(view, sample, { localEdit(sample) }, { false }), "language-neutral commit")
            check(receiver.sent.last() == sample, "no transliteration or script conversion")
        }
        check(!bridge.commit(view, "不可发", { false }, { false }), "delegate rejection respected")
        check(receiver.sent.size == 6, "rejected edit not sent")
        check(bridge.commit(view, "\n", { false }, { stockEvents.add("Enter") }), "Enter maps to native path")
        check(stockEvents == listOf("Enter") && receiver.sent.size == 6, "Enter not sent as text")
        try { bridge.locally(watcher) { throw IllegalStateException() } }
        catch (_: IllegalStateException) { }
        check(bridge.mutedWatcher.get() == null, "mute restored after exceptional call")
        println("Composition bridge checks: $checks")
    }
}
