package com.example.phonescope

import android.app.Activity
import android.graphics.*
import android.hardware.*
import android.os.Bundle
import android.view.*

class TestActivity : Activity(), SensorEventListener {
    private var color = 0
    private var points = listOf<PointF>()
    private var tilt = ""
    private lateinit var view: View

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val test = intent.getStringExtra("test")
        val colors = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE, Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f }
        view = object : View(this) {
            override fun onDraw(c: Canvas) {
                c.drawColor(if (test == "screen") colors[color] else Color.BLACK)
                paint.color = Color.CYAN
                if (test == "touch") {
                    points.forEach { c.drawCircle(it.x, it.y, 90f, paint) }
                    c.drawText("Fingers: ${points.size}", 48f, 160f, paint)
                }
                if (test == "sensor") c.drawText(tilt, 48f, 300f, paint)
            }
            override fun onTouchEvent(e: MotionEvent): Boolean {
                if (test == "screen" && e.actionMasked == MotionEvent.ACTION_DOWN) color = (color + 1) % colors.size
                points = if (e.actionMasked == MotionEvent.ACTION_UP) emptyList()
                    else (0 until e.pointerCount).map { PointF(e.getX(it), e.getY(it)) }
                invalidate()
                return true
            }
        }
        setContentView(view)
    }

    override fun onResume() {
        super.onResume()
        val sensors = getSystemService(SensorManager::class.java)
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }
    override fun onPause() { getSystemService(SensorManager::class.java).unregisterListener(this); super.onPause() }
    override fun onSensorChanged(e: SensorEvent) {
        tilt = "X %.1f   Y %.1f   Z %.1f".format(e.values[0], e.values[1], e.values[2])
        view.invalidate()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
