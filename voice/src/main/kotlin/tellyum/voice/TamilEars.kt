package tellyum.voice

import java.io.File

/**
 * Tamil speech to words with AI4Bharat's IndicConformer. [worth] says how much a word deserves to be read rather than a
 * near miss: above nothing for a known word, below nothing for a string that is no word. Not for two threads at once.
 */
class TamilEars(dir: File, threads: Int, worth: (String) -> Double) : AutoCloseable {
    private val pieces = Letters.pieces(File(dir, "vocab.txt").readText())
    private val letters = Letters(pieces, pieces.indexOf("<blk>").also { require(it >= 0) { "no blank" } }, worth)
    private val graph = Graph(File(dir, "model.int8.onnx"), threads)

    /** [pcm]: 16,000 samples a second. Empty when nothing was said; null when [stop] ended it early. */
    fun hear(pcm: FloatArray, stop: () -> Boolean = { false }): String? {
        val frames = Mel.frames(pcm.size)
        if (frames < LEAST) return ""
        val sound = mapOf("audio_signal" to Graph.Floats(Mel.of(pcm), 1, Mel.BANDS.toLong(), frames.toLong()), "length" to Graph.Longs(longArrayOf(frames.toLong()), 1))
        val chances = graph.run(sound, stop) { it.floats(0) } ?: return null
        return letters.read(chances, chances.size / pieces.size)
    }

    override fun close() { graph.close() }

    private companion object {
        /** A fifth of a second. */
        const val LEAST = 20
    }
}
