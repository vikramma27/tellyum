package tellyum.voice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Sound at 16,000 samples a second to the 80 bands that NeMo's hearing models were trained on. */
internal object Mel {
    const val BANDS = 80
    const val HOP = 160
    private const val SIZE = 512
    private const val HALF = SIZE / 2
    private const val WIDE = 400
    private const val RATE = 16_000.0
    private val window = DoubleArray(SIZE).also { w -> for (i in 0 until WIDE) w[(SIZE - WIDE) / 2 + i] = 0.5 - 0.5 * cos(2 * PI * i / (WIDE - 1)) }
    private val cosines = DoubleArray(HALF) { cos(2 * PI * it / SIZE) }
    private val sines = DoubleArray(HALF) { -sin(2 * PI * it / SIZE) }
    private val reversed = IntArray(SIZE).also { t -> for (i in 1 until SIZE) t[i] = (t[i shr 1] shr 1) or (if (i and 1 == 1) HALF else 0) }

    /** Slaney's scale: straight up to 1,000 Hz, then in equal ratios. */
    private fun toMel(hz: Double): Double { return if (hz < 1000) hz * 3 / 200 else 15 + ln(hz / 1000) / (ln(6.4) / 27) }
    private fun toHz(mel: Double): Double { return if (mel < 15) mel * 200 / 3 else 1000 * exp((mel - 15) * ln(6.4) / 27) }
    private class Band(val from: Int, val weights: DoubleArray)
    private val bands: List<Band> = run {
        val edges = DoubleArray(BANDS + 2) { toHz(toMel(RATE / 2) * it / (BANDS + 1)) }
        List(BANDS) { b ->
            val (low, mid, high) = Triple(edges[b], edges[b + 1], edges[b + 2])
            val all = DoubleArray(HALF + 1) { k -> val hz = k * RATE / SIZE; max(0.0, min((hz - low) / (mid - low), (high - hz) / (high - mid))) * 2 / (high - low) }
            val from = all.indexOfFirst { it > 0 }.coerceAtLeast(0)
            Band(from, all.copyOfRange(from, all.indexOfLast { it > 0 }.coerceAtLeast(from) + 1))
        }
    }

    fun frames(samples: Int): Int { return samples / HOP }

    /** [BANDS] rows of [frames] numbers, each row with mean 0 and spread 1. */
    fun of(pcm: FloatArray): FloatArray {
        val n = frames(pcm.size)
        val out = FloatArray(BANDS * n)
        val re = DoubleArray(SIZE)
        val im = DoubleArray(SIZE)
        fun at(i: Int): Double { return if (i < 0 || i >= pcm.size) 0.0 else if (i == 0) pcm[0].toDouble() else pcm[i] - 0.97 * pcm[i - 1] }
        for (t in 0 until n) {
            val start = t * HOP - HALF
            for (i in 0 until SIZE) { re[reversed[i]] = at(start + i) * window[i]; im[i] = 0.0 }
            transform(re, im)
            for ((b, band) in bands.withIndex()) {
                var sum = 0.0
                for ((j, w) in band.weights.withIndex()) { val k = band.from + j; sum += w * (re[k] * re[k] + im[k] * im[k]) }
                out[b * n + t] = ln(sum + 1.0 / (1 shl 24)).toFloat()
            }
        }
        for (b in 0 until BANDS) {
            var mean = 0.0
            for (t in 0 until n) mean += out[b * n + t]
            mean /= n
            var spread = 0.0
            for (t in 0 until n) { val d = out[b * n + t] - mean; spread += d * d }
            spread = sqrt(spread / max(1, n - 1)) + 1e-5
            for (t in 0 until n) out[b * n + t] = ((out[b * n + t] - mean) / spread).toFloat()
        }
        return out
    }

    private fun transform(re: DoubleArray, im: DoubleArray) {
        var half = 1
        while (half < SIZE) {
            val step = HALF / half
            var i = 0
            while (i < SIZE) {
                for (j in 0 until half) {
                    val a = i + j
                    val b = a + half
                    val c = cosines[j * step]
                    val s = sines[j * step]
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
                i += half * 2
            }
            half *= 2
        }
    }
}
