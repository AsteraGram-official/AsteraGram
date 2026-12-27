/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.plugins.xposed

import com.chaquo.python.PyException
import com.chaquo.python.PyObject
import com.asteragram.messenger.plugins.PluginsConstants
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.plugins.utils.PyObjectUtils
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import org.telegram.messenger.FileLog
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

class PyMethodReplacement : XC_MethodReplacement, AutoCloseable {
    private val pluginId: String
    private val pythonCallback: PyObject
    private val replaceHook: PyObject
    @Volatile
    private var disabled = false
    @Volatile
    private var closed = false

    constructor(pluginId: String, pythonCallback: PyObject?) : super() {
        requireNotNull(pythonCallback) { "Python callback object cannot be null" }
        require(pythonCallback.containsKey(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD)) {
            "Python callback object must contain a method named 'replaceHookedMethod'"
        }
        this.pluginId = pluginId
        this.pythonCallback = pythonCallback
        replaceHook = requireNotNull(pythonCallback[PluginsConstants.Xposed.REPLACE_HOOKED_METHOD])
    }

    constructor(pluginId: String, pythonCallback: PyObject?, priority: Int) : super(priority) {
        requireNotNull(pythonCallback) { "Python callback object cannot be null" }
        require(pythonCallback.containsKey(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD)) {
            "Python callback object must contain a method named 'replaceHookedMethod'"
        }
        this.pluginId = pluginId
        this.pythonCallback = pythonCallback
        replaceHook = requireNotNull(pythonCallback[PluginsConstants.Xposed.REPLACE_HOOKED_METHOD])
    }

    private fun invokeOriginal(param: MethodHookParam): Any? {
        return try {
            XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args)
        } catch (e: InvocationTargetException) {
            throw e.targetException ?: e
        }
    }

    override fun replaceHookedMethod(param: MethodHookParam): Any? {
        if (disabled || !PluginsController.getInstance().isHookCallbackActive(pluginId)) {
            return invokeOriginal(param)
        }

        var pyResult: PyObject? = null
        var javaResult: Any? = null
        try {
            pyResult = replaceHook.call(param)
            val returnType = (param.method as? Method)?.returnType
            if (returnType == java.lang.Void.TYPE) return null
            javaResult = pyResult?.toJava(Any::class.java)
            val valid = when (returnType) {
                java.lang.Boolean.TYPE -> javaResult is Boolean
                java.lang.Byte.TYPE -> javaResult is Byte
                java.lang.Short.TYPE -> javaResult is Short
                java.lang.Integer.TYPE -> javaResult is Int
                java.lang.Long.TYPE -> javaResult is Long
                java.lang.Float.TYPE -> javaResult is Float
                java.lang.Double.TYPE -> javaResult is Double
                java.lang.Character.TYPE -> javaResult is Char
                null -> true
                else -> !returnType.isPrimitive && (javaResult == null || returnType.isInstance(javaResult))
            }
            if (valid) return javaResult
            if (pyResult != null && returnType != null) {
                // Chaquopy may represent a Python number differently from the Java primitive.
                javaResult = PyObjectUtils.toJavaCompat(pyResult, returnType)
                if (javaResult != null) return javaResult
            }
            FileLog.e("Plugin '$pluginId' returned an incompatible replacement result")
        } catch (t: Throwable) {
            handleHookError(t)
        } finally {
            if (!PyObjectUtils.isSharedValue(javaResult)) {
                PyObjectUtils.closeSafely(pyResult)
            }
        }
        return invokeOriginal(param)
    }

    override fun close() {
        if (closed) {
            return
        }
        closed = true
        disabled = true
        PyObjectUtils.closeSafely(replaceHook)
    }

    private fun handleHookError(t: Throwable) {
        if (t is PyException && t.message != null && t.message!!.contains("closed")) {
            disabled = true
            FileLog.e("Attempted to call a closed PyObject callback in $pluginId")
            return
        }
        FileLog.e("Plugin '$pluginId' crashed in replaceHookedMethod: ${t.message}", t)
    }
}