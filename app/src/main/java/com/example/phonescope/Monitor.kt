package com.example.phonescope

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.TextView

class Monitor : Service() {
    private var view: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { view?.text = stats(this@Monitor); handler.postDelayed(this, 2000) }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("monitor", "Floating monitor", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "monitor").setSmallIcon(R.drawable.icon_front)
            .setContentTitle("Floating monitor is on").build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, note)
        if (view != null) return START_NOT_STICKY

        val windows = getSystemService(WindowManager::class.java)
        val params = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        val v = TextView(this).apply {
            textSize = 12f; setTextColor(Color.WHITE); setBackgroundColor(0xBB000000.toInt()); setPadding(20, 12, 20, 12)
        }
        var startX = 0f
        var startY = 0f
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) { startX = e.rawX - params.x; startY = e.rawY - params.y }
            if (e.action == MotionEvent.ACTION_MOVE) {
                params.x = (e.rawX - startX).toInt(); params.y = (e.rawY - startY).toInt()
                windows.updateViewLayout(v, params)
            }
            true
        }
        view = v
        windows.addView(v, params)
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        view?.let { getSystemService(WindowManager::class.java).removeView(it) }
    }
}
