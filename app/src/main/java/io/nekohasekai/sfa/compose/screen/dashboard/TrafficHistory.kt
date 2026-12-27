package io.nekohasekai.sfa.compose.screen.dashboard

/** Main-thread, one hour of one-second samples. Missing time is left blank. */
internal class TrafficHistory(
    private val seconds: () -> Long = { System.nanoTime() / 1_000_000_000L },
) {
    private val at = LongArray(3600) { Long.MIN_VALUE }
    private val down = FloatArray(at.size)
    private val up = FloatArray(at.size)

    fun clear() = at.fill(Long.MIN_VALUE)

    fun add(
        download: Float,
        upload: Float,
    ) {
        val now = seconds()
        val i = (now % at.size).toInt()
        at[i] = now
        down[i] = download
        up[i] = upload
    }

    fun samples(range: Int): List<Pair<Float, Float>> {
        val now = seconds()
        val step =
            when (range) {
                1 -> 5
                2 -> 60
                else -> 1
            }
        return List(60) { bucket ->
            var d = 0f
            var u = 0f
            for (offset in 0 until step) {
                val time = now - (59 - bucket) * step - offset
                val i = ((time % at.size + at.size) % at.size).toInt()
                if (at[i] == time) {
                    d = maxOf(d, down[i])
                    u = maxOf(u, up[i])
                }
            }
            d to u
        }
    }
}
