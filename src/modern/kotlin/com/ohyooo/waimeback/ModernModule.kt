package com.ohyooo.waimeback

import android.app.Application
import android.content.Context
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

class ModernModule : XposedModule(), WindowsIme.Hooks {
    private val scheduled = AtomicBoolean()
    private val attached = AtomicBoolean()
    private var eligible = false

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        eligible = !param.isSystemServer && param.processName == Rules.PACKAGE
    }

    override fun onPackageLoaded(pkg: PackageLoadedParam) {
        if (!eligible || pkg.packageName != Rules.PACKAGE || !scheduled.compareAndSet(false, true)) return
        attempt {
            after(Application::class.java.getDeclaredMethod("attach", Context::class.java)) { _, args, result ->
                val context = args[0] as Context
                if (context.packageName == Rules.PACKAGE && attached.compareAndSet(false, true)) {
                    attempt { WindowsIme.attach(context, context.classLoader, this) }
                }
                result
            }
        }
    }

    private inline fun attempt(block: () -> Unit) {
        try {
            block()
        } catch (failure: Exception) {
            warn(failure)
        } catch (failure: LinkageError) {
            warn(failure)
        }
    }

    private fun warn(failure: Throwable) {
        log(Log.WARN, "WindowsAppIMEBack", "Inactive (${failure.javaClass.simpleName}).")
    }

    override fun before(method: Method, callback: (Any?, Array<out Any?>) -> Boolean): () -> Unit =
        hook(method).intercept { chain ->
            if (callback(chain.thisObject, chain.args.toTypedArray())) null else chain.proceed()
        }::unhook

    override fun after(method: Method, callback: (Any?, Array<out Any?>, Any?) -> Any?): () -> Unit =
        hook(method).intercept { chain ->
            val result = chain.proceed()
            callback(chain.thisObject, chain.args.toTypedArray(), result)
        }::unhook
}
