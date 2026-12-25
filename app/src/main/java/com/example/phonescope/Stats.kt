package com.example.phonescope

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter

fun stats(c: Context): String {
    val m = ActivityManager.MemoryInfo()
    c.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
    val i = c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
    val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
    val disk = StatFs(Environment.getDataDirectory().path)
    return "Battery $level% · $temp °C\nRAM free ${Formatter.formatShortFileSize(c, m.availMem)}\n" +
        "Storage free ${Formatter.formatShortFileSize(c, disk.availableBytes)}"
}
