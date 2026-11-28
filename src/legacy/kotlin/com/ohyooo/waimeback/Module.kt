package com.ohyooo.waimeback

import android.app.Application
import android.content.Context
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

class Module : IXposedHookLoadPackage {
    private val attached = AtomicBoolean()

    override fun handleLoadPackage(pkg: XC_LoadPackage.LoadPackageParam) {
        if (pkg.packageName != Rules.PACKAGE || pkg.processName != Rules.PACKAGE) return
        val hooks = LegacyHooks()
        hooks.after(Application::class.java.getDeclaredMethod("attach", Context::class.java)) { _, args, result ->
            val context = args[0] as Context
            if (context.packageName == Rules.PACKAGE && attached.compareAndSet(false, true)) {
                try {
                    WindowsIme.attach(context, pkg.classLoader, hooks)
                } catch (failure: Exception) {
                    warn(failure)
                } catch (failure: LinkageError) {
                    warn(failure)
                }
            }
            result
        }
    }

    private fun warn(failure: Throwable) {
        XposedBridge.log("WindowsAppIMEBack: inactive (${failure.javaClass.simpleName}).")
    }

    private class LegacyHooks : WindowsIme.Hooks {
        override fun before(method: Method, callback: (Any?, Array<out Any?>) -> Boolean): () -> Unit =
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(call: MethodHookParam) {
                    if (callback(call.thisObject, call.args)) call.result = null
                }
            })::unhook

        override fun after(method: Method, callback: (Any?, Array<out Any?>, Any?) -> Any?): () -> Unit =
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun afterHookedMethod(call: MethodHookParam) {
                    if (!call.hasThrowable()) call.result = callback(call.thisObject, call.args, call.result)
                }
            })::unhook
    }
}
