package com.nhiptim.app

object Dsp {
    // Trả về (BPM, độ tin cậy 0..1) từ chuỗi thời điểm (ms) và kênh đỏ; null nếu tín hiệu yếu
    fun uocLuong(t: List<Long>, v: List<Double>): Pair<Int, Double>? {
        val n = t.size
        if (n < 60) return null
        val fs = n / ((t.last() - t[0]) / 1000.0)
        val w = maxOf(3, Math.round(fs * 0.6).toInt())
        val x = DoubleArray(n) { i ->
            val a = maxOf(0, i - w); val b = minOf(n - 1, i + w)
            var m = 0.0; for (j in a..b) m += v[j]
            -(v[i] - m / (b - a + 1))
        }
        val y = DoubleArray(n) { i -> (x[maxOf(0, i - 1)] + x[i] + x[minOf(n - 1, i + 1)]) / 3 }
        val sd = Math.sqrt(y.sumOf { it * it } / n)
        if (sd < 0.05) return null
        val pk = ArrayList<Int>()
        for (i in 1 until n - 1) {
            if (y[i] > y[i - 1] && y[i] >= y[i + 1] && y[i] > 0.3 * sd) {
                val l = pk.lastOrNull()
                if (l == null || t[i] - t[l] >= 300) pk.add(i) else if (y[i] > y[l]) pk[pk.size - 1] = i
            }
        }
        val iv = ArrayList<Long>()
        for (i in 1 until pk.size) { val d = t[pk[i]] - t[pk[i - 1]]; if (d in 300L..1500L) iv.add(d) }
        if (iv.size < 5) return null
        val med = iv.sorted()[iv.size / 2]
        return Pair(Math.round(60000.0 / med).toInt(), iv.count { Math.abs(it - med) < 0.2 * med }.toDouble() / iv.size)
    }
}
