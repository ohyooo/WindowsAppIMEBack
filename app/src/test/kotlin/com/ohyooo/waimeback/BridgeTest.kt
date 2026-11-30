package com.ohyooo.waimeback

import java.lang.reflect.Field
import org.junit.Test

class BridgeTest {
    class Editor {
        @JvmField val listener = Handler()
        var local = ""
    }

    class Handler { @JvmField val watcher = Watcher() }
    class Watcher { @JvmField val processor = Processor() }
    class Processor { @JvmField val callback = Receiver() }

    class Receiver {
        val sent = mutableListOf<String>()
        fun accept(value: Any) { sent.add(value as String) }
    }

    private fun check(ok: Boolean, label: String) {
        if (!ok) throw AssertionError(label)
    }

    private fun Class<*>.field(name: String): Field = getDeclaredField(name).apply { isAccessible = true }

    @Test
    fun inputConnectionBridge() {
        val bridge = WindowsIme.Bridge(
            Editor::class.java.field("listener"), Handler::class.java.field("watcher"),
            Watcher::class.java.field("processor"), Processor::class.java.field("callback"),
            Receiver::class.java.getMethod("accept", Any::class.java),
        )
        val view = Editor()
        val watcher = bridge.watcher(view) as Watcher
        val receiver = watcher.processor.callback
        val stockEvents = mutableListOf<String>()
        fun localEdit(value: String): Boolean {
            view.local = value
            if (bridge.mutedWatcher.get() !== watcher) stockEvents.add(value)
            return true
        }

        fun commit(text: String, delegate: () -> Boolean, enter: () -> Boolean): Boolean =
            bridge.commit(watcher, text, delegate, enter) {
                view.local = ""
                true
            }

        check(bridge.locally(watcher) { localEdit("ni") }, "temporary text accepted")
        check(bridge.locally(watcher) { localEdit("nihao") }, "temporary text updated")
        check(stockEvents.isEmpty() && receiver.sent.isEmpty(), "temporary text stays local")
        check(commit("你好", { localEdit("你好") }, { false }), "candidate accepted")
        check(receiver.sent == listOf("你好") && stockEvents.isEmpty(), "only final candidate, exactly once")
        check(view.local.isEmpty() && bridge.mutedWatcher.get() == null, "buffer and mute cleared")
        check(commit("𠮷😀", { localEdit("𠮷😀") }, { false }), "supplementary candidate")
        check(receiver.sent == listOf("你好", "𠮷😀"), "whole UTF-16 String preserved")
        for (sample in listOf("日本語", "안녕하세요", "العربية", "नमस्ते")) {
            check(commit(sample, { localEdit(sample) }, { false }), "language-neutral commit")
            check(receiver.sent.last() == sample, "no transliteration or script conversion")
        }
        check(!commit("不可发", { false }, { false }), "delegate rejection respected")
        check(receiver.sent.size == 6, "rejected edit not sent")
        check(commit("\n", { false }, { stockEvents.add("Enter") }), "Enter maps to native path")
        check(stockEvents == listOf("Enter") && receiver.sent.size == 6, "Enter not sent as text")
        try { bridge.locally(watcher) { throw IllegalStateException() } }
        catch (_: IllegalStateException) { }
        check(bridge.mutedWatcher.get() == null, "mute restored after exceptional call")
    }
}
