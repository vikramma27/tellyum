package tellyum.runtime

internal object Native {
    interface Sink { /** False stops the writing. */ fun piece(bytes: ByteArray): Boolean }
    val ready: Boolean by lazy { runCatching { System.loadLibrary("tellyum") }.isSuccess }
    external fun open(model: ByteArray, eyes: ByteArray?, context: Int, threads: Int, imageTokens: Int): Long
    external fun write(h: Long, prompt: ByteArray, rgb: ByteArray?, w: Int, hgt: Int, grammar: ByteArray?, most: Int, temp: Float, sink: Sink): Int
    external fun weigh(h: Long, asks: Array<ByteArray>, rgb: ByteArray, w: Int, hgt: Int, letters: Int): FloatArray?
    external fun stop(h: Long); external fun close(h: Long); external fun times(h: Long): DoubleArray; external fun marker(): ByteArray
    external fun openEars(model: ByteArray): Long
    external fun hear(h: Long, pcm: FloatArray, lang: ByteArray, vad: ByteArray?, hint: ByteArray?, threads: Int): ByteArray?
    external fun stopEars(h: Long); external fun closeEars(h: Long)
    external fun openTiny(model: ByteArray, lang: ByteArray, threads: Int): Long
    external fun teachTiny(h: Long, table: ByteArray, weights: FloatArray, words: ByteArray, push: Float): Boolean
    external fun hearTiny(h: Long, pcm: FloatArray, beam: Int): ByteArray?
    external fun stopTiny(h: Long, on: Boolean); external fun closeTiny(h: Long)
}
