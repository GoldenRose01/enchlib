package goldenrose01.enchlib.utils

import java.util.concurrent.ConcurrentHashMap

/**
 * Profiler interno leggero per misurare i tempi di esecuzione dei moduli di EnchLib.
 */
object EnchLibProfiler {
    data class Metric(var count: Long = 0, var totalNanos: Long = 0) {
        val avgMillis: Double get() = if (count == 0L) 0.0 else (totalNanos / count) / 1_000_000.0
    }

    private val metrics = ConcurrentHashMap<String, Metric>()

    inline fun <T> measure(section: String, block: () -> T): T {
        val start = System.nanoTime()
        return try {
            block()
        } finally {
            record(section, System.nanoTime() - start)
        }
    }

    fun record(section: String, elapsedNanos: Long) {
        val metric = metrics.computeIfAbsent(section) { Metric() }
        synchronized(metric) {
            metric.count++
            metric.totalNanos += elapsedNanos
        }
    }

    fun snapshot(): Map<String, Metric> = metrics.mapValues { (_, m) ->
        synchronized(m) { m.copy() }
    }

    fun reset() {
        metrics.clear()
    }
}
