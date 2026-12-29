package tellyum.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
import kotlin.math.roundToInt

/** English speech with Kitten TTS 2 Mini; the voice names are in the README. [dir] holds the "english" files of models.json. */
class EnglishVoice(dir: File, threads: Int) : Voice {
    override val rate: Int = 24_000

    private val symbols: Map<Char, Long> = Json.parseToJsonElement(File(dir, "vocab.json").readText()).jsonObject
        .entries.filter { it.key.length == 1 }.associate { it.key[0] to it.value.jsonPrimitive.content.toLong() }
    private val dictionary = Dictionary(File(dir, "g2p/cmu_misaki_us.json"))
    private val phonemes = Phonemes { dictionary[it] }
    private val pack = File(dir, "voices_en.npz")
    private val voices: Set<String> = ZipFile(pack).use { zip -> zip.entries().asSequence().map { it.name.removeSuffix(".npy") }.toSet() }
    private var loaded = ""
    private var styles = FloatArray(0)
    private val graph = Graph(listOf("kitten_tts_2_mini_int4.onnx", "kitten_tts_2_mini.onnx").map { File(dir, it) }.first { it.isFile }, threads)

    override fun speak(sentence: String, voice: String, speed: Float, stop: () -> Boolean): FloatArray {
        val parts = ArrayList<FloatArray>()
        for (piece in Speech.wrap(phonemes(sentence), LONGEST)) {
            if (piece.none { it in symbols && it.isLetter() }) continue
            val spoken = run(ids(piece), voice, speed, stop) ?: return FloatArray(0)
            if (parts.isNotEmpty()) parts += FloatArray((GAP * rate).toInt())
            parts += trim(spoken, keepStart = parts.isEmpty())
        }
        return if (stop()) FloatArray(0) else Sound.level(Sound.concat(parts))
    }

    internal fun phonemes(sentence: String): String = phonemes.read(EnglishText.normalize(sentence))

    internal fun ids(phonemes: String): LongArray {
        val known = phonemes.mapNotNull { symbols[it] }
        val out = LongArray(known.size + 3)
        for (i in known.indices) out[i + 1] = known[i]
        out[out.size - 2] = END
        return out
    }

    /** [frames]: how long each input is spoken. */
    internal class Spoken(val audio: FloatArray, val frames: LongArray)

    internal fun run(ids: LongArray, voice: String, speed: Float, stop: () -> Boolean): Spoken? {
        val style = style(voice, ids.size)
        val inputs = mapOf(
            "input_ids" to Graph.Longs(ids, 1, ids.size.toLong()),
            "style" to Graph.Floats(style, 1, STYLE.toLong()),
            "speed" to Graph.Floats(floatArrayOf(speed.coerceIn(0.5f, 2f)), 1),
        )
        return graph.run(inputs, stop) { Spoken(it.floats(0), it.longs(1)) }
    }

    /** Cuts the silence of the end mark, fades the edges for 5 ms. */
    private fun trim(spoken: Spoken, keepStart: Boolean): FloatArray {
        val audio = spoken.audio
        val frames = spoken.frames
        val perFrame = maxOf(1, (audio.size.toDouble() / maxOf(frames.sum(), 1L)).roundToInt())
        val lead = if (keepStart) 0 else maxOf(0, frames.first().toInt() - 1) * perFrame
        val trail = maxOf(0, frames.last().toInt() - 1) * perFrame
        val out = if (lead + trail + perFrame < audio.size) audio.copyOfRange(lead, audio.size - trail) else audio
        val fade = minOf(120, out.size / 8)
        for (i in 0 until fade) {
            val gain = if (fade == 1) 0f else i.toFloat() / (fade - 1)
            out[i] *= gain
            out[out.size - 1 - i] *= gain
        }
        for (i in out.indices) out[i] = out[i].coerceIn(-1f, 1f)
        return out
    }

    /** The voice as 256 numbers; each voice has one row per input length. */
    private fun style(voice: String, length: Int): FloatArray {
        val name = voice.lowercase().let { if (it in voices) it else DEFAULT }
        if (name != loaded) {
            styles = ZipFile(pack).use { zip -> zip.getInputStream(zip.getEntry("$name.npy")).use { readNpy(DataInputStream(it.buffered())) } }
            loaded = name
        }
        val row = minOf(length - 1, styles.size / STYLE - 1)
        return styles.copyOfRange(row * STYLE, (row + 1) * STYLE)
    }

    private fun readNpy(input: DataInputStream): FloatArray {
        val head = ByteArray(10)
        input.readFully(head)
        require(head[0] == 0x93.toByte() && head[6].toInt() == 1) { "not a voice file" }
        val header = ByteArray((head[8].toInt() and 0xFF) or ((head[9].toInt() and 0xFF) shl 8))
        input.readFully(header)
        val text = String(header, Charsets.US_ASCII)
        require("'<f4'" in text && "'fortran_order': False" in text) { "unexpected voice format" }
        val numbers = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(numbers.remaining()).also { numbers.get(it) }
    }

    override fun close() = graph.close()

    private companion object {
        const val STYLE = 256
        const val END = 10L
        const val GAP = 0.15
        /** The voice was trained on up to 350 phonemes at once. */
        const val LONGEST = 350
        const val DEFAULT = "grace"
    }
}
