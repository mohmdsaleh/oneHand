package com.appname.onehand.core.data

/** Small in-memory meter: how long the pie takes to appear, plus battery level at service start. */
object PerfStats {
    private const val MAX = 200
    private val samples = ArrayDeque<Long>()
    @Volatile var startedAt: Long = 0L
        private set
    @Volatile var startBattery: Int = -1
        private set

    @Synchronized fun recordOpen(ms: Long) {
        samples.addLast(ms)
        while (samples.size > MAX) samples.removeFirst()
    }

    @Synchronized fun markStart(nowMs: Long, batteryPercent: Int) {
        startedAt = nowMs
        startBattery = batteryPercent
        samples.clear()
    }

    @Synchronized fun snapshot(): Snapshot {
        val s = samples.sorted()
        return Snapshot(
            count = s.size,
            avgMs = if (s.isEmpty()) 0 else s.average().toLong(),
            p95Ms = if (s.isEmpty()) 0 else s[((s.size - 1) * 0.95).toInt()],
            maxMs = s.lastOrNull() ?: 0,
        )
    }

    data class Snapshot(val count: Int, val avgMs: Long, val p95Ms: Long, val maxMs: Long)
}
