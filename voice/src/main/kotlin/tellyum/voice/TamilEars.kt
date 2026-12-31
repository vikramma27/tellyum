package tellyum.voice

import java.io.File
import kotlin.math.max
import kotlin.math.sqrt

/** Tamil speech to words with AI4Bharat's IndicConformer. Not for two threads at once. */
class TamilEars(dir: File, threads: Int) : AutoCloseable {
    private val pieces = Letters.pieces(File(dir, "vocab.txt").readText())
    private val blank = pieces.indexOf("<blk>").also { require(it >= 0) { "no blank" } }
    private val graph = Graph(File(dir, "model.int8.onnx"), threads)

    /**
     * [pcm]: 16,000 samples a second. The likeliest readings, best first; empty when nothing was said, null when [stop] ended it.
     * [gain] is what a word is worth after another one, [hope] the most that a word begun like this can still be worth.
     */
    fun hear(pcm: FloatArray, gain: (String, String) -> Double, hope: (String) -> Double, stop: () -> Boolean = { false }): List<Heard>? {
        if (pcm.size < LEAST) return emptyList()
        val sound = calm(pcm)
        val frames = Mel.frames(sound.size)
        val chances = graph.run(mapOf("audio_signal" to Graph.Floats(Mel.of(sound), 1, Mel.BANDS.toLong(), frames.toLong()), "length" to Graph.Longs(longArrayOf(frames.toLong()), 1)), stop) { it.floats(0) } ?: return null
        return Letters(pieces, blank, gain, hope).read(chances, chances.size / pieces.size, READINGS).filter { it.text.isNotEmpty() }
    }

    override fun close() { graph.close() }

    companion object {
        /** A fifth of a second. */
        const val LEAST = 3_200
        private const val QUIET = 6_400
        /** The hiss against the loudness of what was said, and the least loudness to go by. */
        private const val HISS = 0.1
        private const val LEVEL = 1e-3
        private const val READINGS = 12

        /** Without a moment of quiet on both sides a listener misses the first word, and perfect silence confuses it: hence the faint hiss. */
        fun calm(pcm: FloatArray): FloatArray {
            var power = 0.0
            for (x in pcm) power += x.toDouble() * x
            val loud = max(LEVEL, sqrt(power / max(1, pcm.size))) * HISS
            val hiss = java.util.Random(7)
            return FloatArray(pcm.size + 2 * QUIET) { i -> pcm.getOrElse(i - QUIET) { 0f } + (hiss.nextGaussian() * loud).toFloat() }
        }
    }
}
