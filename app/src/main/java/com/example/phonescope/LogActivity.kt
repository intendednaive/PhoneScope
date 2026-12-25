package com.example.phonescope

import android.app.Activity
import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.widget.*
import rikka.shizuku.Shizuku
import kotlin.concurrent.thread

class LogActivity : Activity() {
    private lateinit var text: TextView
    private var logs: ILogs? = null
    private var all = ""
    private var filter = ""
    private val args by lazy { Shizuku.UserServiceArgs(ComponentName(packageName, LogService::class.java.name))
        .daemon(false).processNameSuffix("logs").version(1) }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName, b: IBinder) { logs = ILogs.Stub.asInterface(b); load() }
        override fun onServiceDisconnected(n: ComponentName) { logs = null }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        text = TextView(this).apply { textSize = 11f; setTextIsSelectable(true); setPadding(24, 24, 24, 24) }
        val search = EditText(this).apply { hint = "Filter, e.g. crash"; setSingleLine() }
        search.setOnEditorActionListener { _, _, _ -> filter = search.text.toString(); render(); true }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(Button(context).apply { this.text = "Refresh"; setOnClickListener { connect() } })
            addView(search)
            addView(ScrollView(context).apply { addView(this@LogActivity.text) })
        })
        connect()
    }

    private fun connect() {
        if (!Shizuku.pingBinder()) { text.text = "Start the Shizuku app, then tap Refresh."; return }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            text.text = "Allow the request, then tap Refresh."
            Shizuku.requestPermission(1)
            return
        }
        if (logs != null) load() else Shizuku.bindUserService(args, connection)
    }

    private fun load() {
        val source = logs ?: return
        thread {
            val result = runCatching { source.read() }.getOrElse { "Couldn't read logs: ${it.message}" }
            runOnUiThread { all = result; render() }
        }
    }

    private fun render() {
        text.text = all.lines().filter { it.contains(filter, ignoreCase = true) }.joinToString("\n")
    }

    override fun onDestroy() {
        if (logs != null) runCatching { Shizuku.unbindUserService(args, connection, true) }
        super.onDestroy()
    }
}
