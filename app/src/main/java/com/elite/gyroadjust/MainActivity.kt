package com.elite.gyroadjust

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.elite.gyroadjust.databinding.ActivityMainBinding
import java.util.Locale

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sensorManager: SensorManager
    private var gyroSensor: Sensor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        loadAndBindUi()
        startSyncService()
    }

    private fun getWritablePrefs(): android.content.SharedPreferences {
        return try {
            @Suppress("DEPRECATION")
            @SuppressLint("WorldReadableFiles")
            getSharedPreferences(GyroConfig.PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            getSharedPreferences(GyroConfig.PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun loadAndBindUi() {
        val prefs = getWritablePrefs()
        val enabled = prefs.getBoolean("enabled", true)
        val hScale = prefs.getFloat("horizontalScale", 1.0f).coerceIn(0.1f, 5.0f)
        val vScale = prefs.getFloat("verticalScale", 1.0f).coerceIn(0.1f, 5.0f)
        val deadzone = prefs.getFloat("deadzone", 0.0f).coerceIn(0.0f, 0.5f)
        val invertH = prefs.getBoolean("invertHorizontal", false)
        val invertV = prefs.getBoolean("invertVertical", false)
        val landscape = prefs.getBoolean("landscapeMode", true)

        binding.switchEnabled.isChecked = enabled
        binding.sliderHorizontal.value = hScale
        binding.sliderVertical.value = vScale
        binding.sliderDeadzone.value = deadzone
        binding.switchInvertH.isChecked = invertH
        binding.switchInvertV.isChecked = invertV
        binding.switchLandscape.isChecked = landscape
        updateLabels()

        binding.switchEnabled.setOnCheckedChangeListener { _, _ -> savePrefs() }
        binding.switchInvertH.setOnCheckedChangeListener { _, _ -> savePrefs() }
        binding.switchInvertV.setOnCheckedChangeListener { _, _ -> savePrefs() }
        binding.switchLandscape.setOnCheckedChangeListener { _, _ -> savePrefs() }

        binding.sliderHorizontal.addOnChangeListener { _, _, _ ->
            updateLabels()
            savePrefs()
        }
        binding.sliderVertical.addOnChangeListener { _, _, _ ->
            updateLabels()
            savePrefs()
        }
        binding.sliderDeadzone.addOnChangeListener { _, _, _ ->
            updateLabels()
            savePrefs()
        }

        binding.btnReset.setOnClickListener {
            binding.switchEnabled.isChecked = true
            binding.sliderHorizontal.value = 1.0f
            binding.sliderVertical.value = 1.0f
            binding.sliderDeadzone.value = 0.0f
            binding.switchInvertH.isChecked = false
            binding.switchInvertV.isChecked = false
            savePrefs()
            Toast.makeText(this, "Reset to 1.0x", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLabels() {
        binding.tvHorizontalValue.text = String.format(Locale.US, "%.2fx", binding.sliderHorizontal.value)
        binding.tvVerticalValue.text = String.format(Locale.US, "%.2fx", binding.sliderVertical.value)
        binding.tvDeadzoneValue.text = String.format(Locale.US, "%.3f rad/s", binding.sliderDeadzone.value)
    }

    private fun savePrefs() {
        val prefs = getWritablePrefs()
        prefs.edit()
            .putBoolean("enabled", binding.switchEnabled.isChecked)
            .putFloat("horizontalScale", binding.sliderHorizontal.value)
            .putFloat("verticalScale", binding.sliderVertical.value)
            .putFloat("deadzone", binding.sliderDeadzone.value)
            .putBoolean("invertHorizontal", binding.switchInvertH.isChecked)
            .putBoolean("invertVertical", binding.switchInvertV.isChecked)
            .putBoolean("landscapeMode", binding.switchLandscape.isChecked)
            .apply()

        getSharedPreferences(GyroConfig.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", binding.switchEnabled.isChecked)
            .putFloat("horizontalScale", binding.sliderHorizontal.value)
            .putFloat("verticalScale", binding.sliderVertical.value)
            .putFloat("deadzone", binding.sliderDeadzone.value)
            .putBoolean("invertHorizontal", binding.switchInvertH.isChecked)
            .putBoolean("invertVertical", binding.switchInvertV.isChecked)
            .putBoolean("landscapeMode", binding.switchLandscape.isChecked)
            .apply()
    }

    private fun startSyncService() {
        val intent = Intent(this, ConfigServerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        gyroSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size < 3) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        binding.tvLiveGyro.text = String.format(
            Locale.US,
            "Raw: X=%.3f  Y=%.3f  Z=%.3f",
            x, y, z
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
