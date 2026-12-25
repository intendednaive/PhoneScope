package com.example.phonescope

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

object Benchmark {
    private fun cpu(threads: Int): Long {
        val total = AtomicLong()
        val end = System.nanoTime() + 2_000_000_000
        (1..threads).map {
            thread {
                var x = 1.0
                var n = 0L
                while (System.nanoTime() < end) {
                    for (i in 1..10_000) x = Math.sqrt(x + i)
                    n++
                }
                if (x > 0) total.addAndGet(n)
            }
        }.forEach { it.join() }
        return total.get() / 2
    }

    fun run(cache: File): String {
        val single = cpu(1)
        val multi = cpu(Runtime.getRuntime().availableProcessors())
        val from = ByteArray(16 * 1024 * 1024)
        val to = ByteArray(from.size)
        var start = System.nanoTime()
        repeat(40) { System.arraycopy(from, 0, to, 0, from.size) }
        val memory = 40 * 16 / ((System.nanoTime() - start) / 1e9)
        val file = File(cache, "bench.tmp")
        start = System.nanoTime()
        FileOutputStream(file).use { out -> repeat(8) { out.write(from) }; out.fd.sync() }
        val write = 128 / ((System.nanoTime() - start) / 1e9)
        file.delete()
        return "CPU single core: $single\nCPU all cores: $multi\n" +
            "Memory copy: ${memory.toInt()} MB/s\nStorage write: ${write.toInt()} MB/s"
    }
}
