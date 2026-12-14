package com.elite.gyroadjust

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean

class ConfigServerService : Service() {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var workerThread: Thread? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        startServer()
    }

    private fun startForegroundNotification() {
        val channelId = "gyro_adjust_sync"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "GyroAdjust Live Sync",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("GyroAdjust Active")
            .setContentText("Live gyroscope sensitivity sync on 127.0.0.1:${GyroConfig.LOOPBACK_PORT}")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(101, notification)
    }

    private fun startServer() {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread {
            try {
                serverSocket = ServerSocket(
                    GyroConfig.LOOPBACK_PORT,
                    16,
                    InetAddress.getByName("127.0.0.1")
                )
                while (running.get()) {
                    val client = serverSocket?.accept() ?: break
                    try {
                        client.soTimeout = 1000
                        val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                        reader.readLine()
                        val body = loadCurrentConfig().toJson()
                        val writer = PrintWriter(client.getOutputStream(), false)
                        writer.print("HTTP/1.1 200 OK\r\n")
                        writer.print("Content-Type: application/json\r\n")
                        writer.print("Content-Length: ${body.toByteArray().size}\r\n")
                        writer.print("Connection: close\r\n\r\n")
                        writer.print(body)
                        writer.flush()
                    } catch (_: Throwable) {
                    } finally {
                        try { client.close() } catch (_: Throwable) {}
                    }
                }
            } catch (_: Throwable) {
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    private fun loadCurrentConfig(): GyroConfig {
        val prefs = getSharedPreferences(GyroConfig.PREFS_NAME, MODE_PRIVATE)
        return GyroConfig(
            enabled = prefs.getBoolean("enabled", true),
            horizontalScale = prefs.getFloat("horizontalScale", 1.0f),
            verticalScale = prefs.getFloat("verticalScale", 1.0f),
            deadzone = prefs.getFloat("deadzone", 0.0f),
            invertHorizontal = prefs.getBoolean("invertHorizontal", false),
            invertVertical = prefs.getBoolean("invertVertical", false),
            landscapeMode = prefs.getBoolean("landscapeMode", true)
        )
    }

    override fun onDestroy() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Throwable) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
