package com.example.phonescope

import kotlin.system.exitProcess

class LogService : ILogs.Stub() {
    override fun read(): String = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500"))
        .inputStream.bufferedReader().readText().takeLast(100_000)
    override fun destroy() { exitProcess(0) }
}
