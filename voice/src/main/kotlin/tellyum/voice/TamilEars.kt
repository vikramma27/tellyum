package tellyum.voice

import java.io.File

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
        // Without a moment of quiet on both sides the model misses the first word.
        val sound = FloatArray(pcm.size + 2 * QUIET)
        val hiss = java.util.Random(7)
        for (i in sound.indices) sound[i] = pcm.getOrElse(i - QUIET) { (hiss.nextGaussian() * HISS).toFloat() }
        val frames = Mel.frames(sound.size)
        val chances = graph.run(mapOf("audio_signal" to Graph.Floats(Mel.of(sound), 1, Mel.BANDS.toLong(), frames.toLong()), "length" to Graph.Longs(longArrayOf(frames.toLong()), 1)), stop) { it.floats(0) } ?: return null
        return Letters(pieces, blank, gain, hope).read(chances, chances.size / pieces.size, READINGS).filter { it.text.isNotEmpty() }
    }

    override fun close() { graph.close() }

    private companion object {
        /** A fifth of a second. */
        const val LEAST = 3_200
        const val QUIET = 8_000
        const val HISS = 3e-4
        const val READINGS = 12
    }
}
