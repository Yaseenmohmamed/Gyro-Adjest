package com.elite.gyroadjust.hook

import android.hardware.Sensor
import android.util.SparseArray
import com.elite.gyroadjust.GyroConfig
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class GyroHook : IXposedHookLoadPackage {

    @Volatile
    private var config = GyroConfig()

    @Volatile
    private var lastSyncMs = 0L

    private val handleToType = ConcurrentHashMap<Int, Int>()
    private var xPrefs: XSharedPreferences? = null

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == "com.elite.gyroadjust" || lpparam.packageName == "android") {
            return
        }

        initXSharedPreferences()
        startBackgroundLoopbackSync()

        try {
            val queueClass = XposedHelpers.findClass(
                "android.hardware.SystemSensorManager\$SensorEventQueue",
                lpparam.classLoader
            )

            XposedHelpers.findAndHookMethod(
                queueClass,
                "dispatchSensorEvent",
                Int::class.javaPrimitiveType,
                FloatArray::class.java,
                Int::class.javaPrimitiveType,
                Long::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val cfg = config
                        if (!cfg.enabled) return

                        val values = param.args[1] as? FloatArray ?: return
                        if (values.size < 3) return

                        val handle = param.args[0] as Int
                        val sensorType = resolveSensorType(param.thisObject, handle)
                        if (sensorType != Sensor.TYPE_GYROSCOPE &&
                            sensorType != Sensor.TYPE_GYROSCOPE_UNCALIBRATED
                        ) {
                            return
                        }

                        var vx = values[0]
                        var vy = values[1]
                        var vz = values[2]

                        if (cfg.deadzone > 0f) {
                            if (abs(vx) < cfg.deadzone) vx = 0f
                            if (abs(vy) < cfg.deadzone) vy = 0f
                            if (abs(vz) < cfg.deadzone) vz = 0f
                        }

                        val hSign = if (cfg.invertHorizontal) -1f else 1f
                        val vSign = if (cfg.invertVertical) -1f else 1f

                        if (cfg.landscapeMode) {
                            values[0] = vx * cfg.verticalScale * vSign
                            values[1] = vy * cfg.horizontalScale * hSign
                            values[2] = vz * cfg.horizontalScale * hSign
                        } else {
                            values[0] = vx * cfg.verticalScale * vSign
                            values[1] = vy * cfg.horizontalScale * hSign
                            values[2] = vz * cfg.horizontalScale * hSign
                        }
                    }
                }
            )
            XposedBridge.log("GyroAdjust: Hooked SensorEventQueue in ${lpparam.packageName}")
        } catch (t: Throwable) {
            XposedBridge.log("GyroAdjust: Failed to hook in ${lpparam.packageName}: ${t.message}")
        }
    }

    private fun resolveSensorType(queueObj: Any, handle: Int): Int {
        handleToType[handle]?.let { return it }
        return try {
            val manager = XposedHelpers.getObjectField(queueObj, "mManager")
            @Suppress("UNCHECKED_CAST")
            val map = XposedHelpers.getObjectField(manager, "mHandleToSensor") as? SparseArray<Sensor>
            val sensor = map?.get(handle)
            val type = sensor?.type ?: -1
            if (type != -1) {
                handleToType[handle] = type
            }
            type
        } catch (_: Throwable) {
            -1
        }
    }

    private fun initXSharedPreferences() {
        try {
            val pref = XSharedPreferences("com.elite.gyroadjust", GyroConfig.PREFS_NAME)
            if (pref.file.canRead()) {
                xPrefs = pref
                readFromXPrefs()
            }
        } catch (_: Throwable) {
        }
    }

    private fun readFromXPrefs() {
        val pref = xPrefs ?: return
        pref.reload()
        config = GyroConfig(
            enabled = pref.getBoolean("enabled", true),
            horizontalScale = pref.getFloat("horizontalScale", 1.0f),
            verticalScale = pref.getFloat("verticalScale", 1.0f),
            deadzone = pref.getFloat("deadzone", 0.0f),
            invertHorizontal = pref.getBoolean("invertHorizontal", false),
            invertVertical = pref.getBoolean("invertVertical", false),
            landscapeMode = pref.getBoolean("landscapeMode", true)
        )
    }

    private fun startBackgroundLoopbackSync() {
        Thread {
            while (true) {
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastSyncMs >= 1500L) {
                        lastSyncMs = now
                        if (xPrefs != null && xPrefs!!.file.canRead()) {
                            readFromXPrefs()
                        } else {
                            val conn = (URL("http://127.0.0.1:${GyroConfig.LOOPBACK_PORT}/config")
                                .openConnection() as HttpURLConnection).apply {
                                connectTimeout = 400
                                readTimeout = 400
                            }
                            if (conn.responseCode == 200) {
                                val body = conn.inputStream.bufferedReader().use { it.readText() }
                                config = GyroConfig.fromJson(body)
                            }
                            conn.disconnect()
                        }
                    }
                    Thread.sleep(1500L)
                } catch (_: Throwable) {
                    try { Thread.sleep(2500L) } catch (_: Throwable) {}
                }
            }
        }.apply {
            isDaemon = true
            name = "GyroAdjustSync"
            start()
        }
    }
}
