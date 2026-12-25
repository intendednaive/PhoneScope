package com.example.phonescope

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.content.IntentFilter
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.Settings
import kotlin.concurrent.thread
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.*
import android.text.format.Formatter
import android.view.Display
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private lateinit var box: LinearLayout
    private var tab = "Dashboard"
    private val handler = Handler(Looper.getMainLooper())
    private val values = mutableListOf<TextView>()
    private val tick = object : Runnable {
        override fun run() {
            if (tab == "Dashboard" || tab == "Battery" || tab == "Network") show()
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val tabs = LinearLayout(this)
        for (name in listOf("Dashboard", "Hardware", "System", "Battery", "Network", "Camera", "Sensors", "Tools"))
            tabs.addView(Button(this).apply { text = name; setOnClickListener { tab = name; values.clear(); show() } })
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 16, 40, 40) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(HorizontalScrollView(context).apply { addView(tabs) })
            addView(ScrollView(context).apply { addView(box) })
        })
        show()
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { handler.removeCallbacks(tick); super.onPause() }

    private fun tools() {
        box.removeAllViews()
        values.clear()
        fun button(text: String, action: () -> Unit) =
            box.addView(Button(this).apply { this.text = text; setOnClickListener { action() } })
        fun test(name: String) = startActivity(Intent(this, TestActivity::class.java).putExtra("test", name))
        val result = TextView(this).apply { textSize = 16f }
        button("Run benchmark (about 10 s)") {
            result.text = "Running…"
            thread {
                val text = runCatching { Benchmark.run(cacheDir) }.getOrElse { "Failed: ${it.message}" }
                runOnUiThread { result.text = text }
            }
        }
        box.addView(result)
        button("Start floating monitor") {
            if (Settings.canDrawOverlays(this)) startForegroundService(Intent(this, Monitor::class.java))
            else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("Stop floating monitor") { stopService(Intent(this, Monitor::class.java)) }
        button("Add home screen widget") {
            AppWidgetManager.getInstance(this).requestPinAppWidget(ComponentName(this, Widget::class.java), null, null)
        }
        button("Screen color test (tap to change)") { test("screen") }
        button("Multi-touch test") { test("touch") }
        button("Accelerometer test") { test("sensor") }
        button("Vibration test") {
            getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        button("Speaker test") {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tone.startTone(ToneGenerator.TONE_DTMF_5, 800)
            handler.postDelayed({ tone.release() }, 1000)
        }
        var torch = false
        button("Flashlight test (on/off)") {
            runCatching {
                val cm = getSystemService(CameraManager::class.java)
                val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                torch = !torch
                cm.setTorchMode(id, torch)
            }
        }
        button("Log reader (needs Shizuku)") { startActivity(Intent(this, LogActivity::class.java)) }
    }

    private fun show() {
        if (tab == "Tools") return tools()
        val rows = runCatching {
            when (tab) {
                "Hardware" -> hardware()
                "System" -> system()
                "Battery" -> battery()
                "Network" -> network()
                "Camera" -> cameras()
                "Sensors" -> sensors()
                else -> listOf("Device" to "${Build.MANUFACTURER} ${Build.MODEL}", "Android" to Build.VERSION.RELEASE) +
                    memory() + battery().take(2) + cores()
            }
        }.getOrElse { listOf("Not available" to (it.message ?: "")) }
        // reuse the views on refresh so the list doesn't jump
        if (values.size != rows.size) {
            box.removeAllViews()
            values.clear()
            for ((name, _) in rows) {
                box.addView(TextView(this).apply { text = name; textSize = 13f; alpha = 0.6f; setPadding(0, 24, 0, 0) })
                val v = TextView(this).apply { textSize = 17f; setTextIsSelectable(true) }
                values.add(v)
                box.addView(v)
            }
        }
        rows.forEachIndexed { i, row -> if (values[i].text.toString() != row.second) values[i].text = row.second }
    }

    private fun size(bytes: Long) = Formatter.formatFileSize(this, bytes)

    private fun memory(): List<Pair<String, String>> {
        val m = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(m)
        val disk = StatFs(Environment.getDataDirectory().path)
        return listOf("RAM free" to "${size(m.availMem)} of ${size(m.totalMem)}",
            "Storage free" to "${size(disk.availableBytes)} of ${size(disk.totalBytes)}")
    }

    private fun cores() = (0 until Runtime.getRuntime().availableProcessors()).map { i ->
        val khz = runCatching { File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").readText().trim().toInt() }.getOrNull()
        "CPU core $i" to (khz?.let { "${it / 1000} MHz" } ?: "Not readable")
    }

    private fun hardware(): List<Pair<String, String>> {
        val mode = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode
        val dm = resources.displayMetrics
        return listOf(
            "Processor" to if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE,
            "Cores" to Runtime.getRuntime().availableProcessors().toString(),
            "Architecture" to Build.SUPPORTED_ABIS.joinToString(),
            "OpenGL ES" to getSystemService(ActivityManager::class.java).deviceConfigurationInfo.glEsVersion,
            "Screen" to "${mode.physicalWidth} × ${mode.physicalHeight}",
            "Refresh rate" to "${Math.round(mode.refreshRate)} Hz",
            "Density" to "${dm.densityDpi} dpi") + memory()
    }

    private fun system(): List<Pair<String, String>> {
        val minutes = SystemClock.elapsedRealtime() / 60000
        val rooted = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }
        return listOf(
            "Manufacturer" to Build.MANUFACTURER, "Model" to Build.MODEL, "Codename" to Build.DEVICE,
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Security patch" to Build.VERSION.SECURITY_PATCH, "Build" to Build.DISPLAY,
            "Bootloader" to Build.BOOTLOADER, "Kernel" to (System.getProperty("os.version") ?: "Unknown"),
            "Time since restart" to "${minutes / 60} h ${minutes % 60} min",
            "Root (basic check)" to if (rooted) "su found" else "No su found")
    }

    private fun battery(): List<Pair<String, String>> {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return emptyList()
        fun get(key: String) = i.getIntExtra(key, 0)
        val status = when (get(BatteryManager.EXTRA_STATUS)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            else -> "Not charging"
        }
        return listOf(
            "Battery level" to "${get(BatteryManager.EXTRA_LEVEL) * 100 / maxOf(1, get(BatteryManager.EXTRA_SCALE))}%",
            "Battery temperature" to "${get(BatteryManager.EXTRA_TEMPERATURE) / 10.0} °C",
            "Status" to status,
            "Voltage" to "${get(BatteryManager.EXTRA_VOLTAGE)} mV",
            "Health" to if (get(BatteryManager.EXTRA_HEALTH) == BatteryManager.BATTERY_HEALTH_GOOD) "Good" else "Check battery",
            "Technology" to (i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unknown"))
    }

    private fun network(): List<Pair<String, String>> {
        val cm = getSystemService(ConnectivityManager::class.java)
        val net = cm.activeNetwork ?: return listOf("Connection" to "Offline")
        val caps = cm.getNetworkCapabilities(net) ?: return listOf("Connection" to "Unknown")
        val link = cm.getLinkProperties(net)
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            else -> "Other"
        }
        return listOf("Connection" to type,
            "Signal" to if (caps.signalStrength == Int.MIN_VALUE) "Not reported" else "${caps.signalStrength} dBm",
            "Estimated download" to "${caps.linkDownstreamBandwidthKbps / 1000} Mbps",
            "IP addresses" to (link?.linkAddresses?.joinToString("\n") { it.address.hostAddress ?: "" } ?: ""),
            "DNS servers" to (link?.dnsServers?.joinToString("\n") { it.hostAddress ?: "" } ?: ""))
    }

    private fun cameras(): List<Pair<String, String>> {
        val cm = getSystemService(CameraManager::class.java)
        return cm.cameraIdList.map { id ->
            val c = cm.getCameraCharacteristics(id)
            val side = if (c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT) "Front" else "Rear"
            val px = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val f = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
            val mm = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            "$side camera $id" to "%.1f MP · f/%.1f · %.1f mm".format(
                (px?.width ?: 0) * (px?.height ?: 0) / 1e6, f ?: 0f, mm ?: 0f)
        }
    }

    private fun sensors() = getSystemService(SensorManager::class.java).getSensorList(Sensor.TYPE_ALL).map {
        it.name to "${it.vendor} · ${it.power} mA · resolution ${it.resolution}"
    }
}
