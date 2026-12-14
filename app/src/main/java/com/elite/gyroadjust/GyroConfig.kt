package com.elite.gyroadjust

import org.json.JSONObject

data class GyroConfig(
    val enabled: Boolean = true,
    val horizontalScale: Float = 1.0f,
    val verticalScale: Float = 1.0f,
    val deadzone: Float = 0.0f,
    val invertHorizontal: Boolean = false,
    val invertVertical: Boolean = false,
    val landscapeMode: Boolean = true
) {
    fun toJson(): String = JSONObject().apply {
        put("enabled", enabled)
        put("horizontalScale", horizontalScale.toDouble())
        put("verticalScale", verticalScale.toDouble())
        put("deadzone", deadzone.toDouble())
        put("invertHorizontal", invertHorizontal)
        put("invertVertical", invertVertical)
        put("landscapeMode", landscapeMode)
    }.toString()

    companion object {
        const val PREFS_NAME = "gyro_adjust_prefs"
        const val LOOPBACK_PORT = 47892

        fun fromJson(raw: String): GyroConfig {
            val obj = JSONObject(raw)
            return GyroConfig(
                enabled = obj.optBoolean("enabled", true),
                horizontalScale = obj.optDouble("horizontalScale", 1.0).toFloat(),
                verticalScale = obj.optDouble("verticalScale", 1.0).toFloat(),
                deadzone = obj.optDouble("deadzone", 0.0).toFloat(),
                invertHorizontal = obj.optBoolean("invertHorizontal", false),
                invertVertical = obj.optBoolean("invertVertical", false),
                landscapeMode = obj.optBoolean("landscapeMode", true)
            )
        }
    }
}
