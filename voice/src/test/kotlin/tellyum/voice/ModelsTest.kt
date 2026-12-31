package tellyum.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt

/** Needs the files of models.json: VOICE_MODELS names a folder with ta/ and en/. golden.json comes from the models' own Python code. */
class ModelsTest {
    private val golden = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/tellyum/voice/golden.json")).readText()).jsonObject
    private val never = { false }

    @Test fun tamilMatchesTheOriginal() = TamilVoice(models("ta"), 2).use { voice ->
        for (case in golden.cases("tamil")) {
            val spoken = voice.read(case.text("text"))
            assertEquals(case.text("spoken"), spoken)
            val ids = voice.ids(spoken)
            assertArrayEquals(case.longs("ids"), ids)
            val mel = checkNotNull(voice.mel(ids, case.text("voice"), 1f, Random(1), never))
            assertArrayEquals(case.floats("lengths"), mel.lengths, 0.001f)
            assertEquals(case.text("frames").toInt(), mel.frames)
            val (rows, columns) = case.longs("melStep").map { it.toInt() }
            val some = (0 until TinyVoice.BANDS step rows).flatMap { b -> (0 until mel.frames step columns).map { f -> mel.data[b * mel.frames + f] } }
            close("mel", case.floats("mel"), some.toFloatArray(), 0.02)
            val audio = checkNotNull(voice.sound(mel, never))
            val step = case.text("audioStep").toInt()
            close("audio", case.floats("audio"), FloatArray((audio.size + step - 1) / step) { audio[it * step] }, 0.1)
        }
    }

    /** The app's Tamil voice says it, the listener writes it down. */
    @Test fun tamilIsHeard() = TamilVoice(models("ta"), 2).use { voice ->
        TamilEars(models("hear-ta"), 2).use { ears ->
            for ((said, must) in listOf("காலையில மூணு இட்லி சாம்பார் சாப்பிட்டேன்" to listOf("மூணு", "இட்லி", "சாம்பார்"), "மதியம் தயிர் சாதம் சாப்பிட்டேன்" to listOf("தயிர்", "சாதம்"))) {
                val sound = voice.speak(said, "female", 1f, never)
                val slow = FloatArray((sound.size.toLong() * 16_000 / voice.rate).toInt()) { i -> val at = i.toDouble() * voice.rate / 16_000; val k = at.toInt(); val a = sound[k]; a + (sound.getOrElse(k + 1) { a } - a) * (at - k).toFloat() }
                val start = System.nanoTime()
                val heard = checkNotNull(ears.hear(slow, { _, _ -> 0.0 }, { 0.0 }, never))
                println("heard in ${(System.nanoTime() - start) / 1_000_000} ms: ${heard.first().text}")
                for (word in must) assertTrue("$word in ${heard.first().text}", word in heard.first().text)
            }
            assertEquals(null, ears.hear(FloatArray(32_000), { _, _ -> 0.0 }, { 0.0 }) { true })
            assertEquals(emptyList<Heard>(), ears.hear(FloatArray(100), { _, _ -> 0.0 }, { 0.0 }, never))
        }
    }

    /** The numbers come from the same file run by Python on the same drawn picture. */
    @Test fun eyesMatchTheOriginal() = Eyes(File(models("eyes"), "eyes.onnx"), 2).use { eyes ->
        val picture = IntArray(224 * 224) { i ->
            val x = i % 224
            val y = i / 224
            if ((x - 112) * (x - 112) + (y - 112) * (y - 112) < 3600) 0xF0EBDC else (x * 255 / 223 shl 16) or (y * 255 / 223 shl 8) or ((x + y) % 256)
        }
        val start = System.nanoTime()
        val seen = checkNotNull(eyes.see(listOf(picture)))
        println("seen in ${(System.nanoTime() - start) / 1_000_000} ms")
        val should = floatArrayOf(0.0393f, 0.0166f, -0.0167f, 0.0265f, -0.0431f, -0.0017f, -0.0065f, 0.0229f, -0.0258f, 0.0520f, 0.0296f, 0.0051f, 0.0131f, -0.0250f, -0.0125f, -0.0329f)
        assertArrayEquals(should, FloatArray(16) { seen[it * 48] }, 0.004f)
        assertEquals(null, eyes.see(listOf(picture)) { true })
    }

    /** The finder of food opens with the engine of the app, and sees in a drawn plate what Python sees in it. */
    @Test fun finderMatchesTheOriginal() = Finder(File(models("eyes"), "finder.onnx"), 2).use { finder ->
        val square = IntArray(640 * 640) { i -> val x = i % 640; val y = i / 640; val d = (x - 200) * (x - 200) + (y - 320) * (y - 320); val e = (x - 450) * (x - 450) + (y - 320) * (y - 320)
            if (d < 10_000) 0xF0EBDC else if (e < 8_100) 0xB4641E else (110 + x % 7 shl 16) or (90 + y % 5 shl 8) or 70 }
        val seen = checkNotNull(finder.find(square, 640, 640))
        val should = floatArrayOf(0.6985f, 0.1620f, 0.3475f, 0.4661f, 0.6477f, 0.5737f, 0.5679f, 0.3628f, 0.8411f, 0.6389f, 0.4913f, 0.1609f, 0.3475f, 0.8401f, 0.6551f)
        println("found $seen")
        assertEquals(should.size / 5, seen.size)
        assertArrayEquals(should, seen.flatMap { listOf(it.sure, it.left, it.top, it.right, it.bottom) }.toFloatArray(), 0.01f)
        assertEquals(null, finder.find(square, 640, 640) { true })
    }

    @Test fun englishMatchesTheOriginal() = EnglishVoice(models("en"), 2).use { voice ->
        for (case in golden.cases("english")) {
            assertEquals(case.text("spoken"), EnglishText.normalize(case.text("text")))
            val phonemes = voice.phonemes(case.text("text"))
            assertEquals(case.text("phonemes"), phonemes)
            val ids = voice.ids(phonemes)
            assertArrayEquals(case.longs("ids"), ids)
            // The model adds its own noise, so only the timing and the loudness can be compared.
            val spoken = checkNotNull(voice.run(ids, case.text("voice"), 1f, never))
            val frames = case.longs("frames")
            assertEquals(frames.size, spoken.frames.size)
            assertTrue("timing", frames.indices.all { abs(frames[it] - spoken.frames[it]) <= 1 })
            assertEquals(1.0, spoken.audio.size / case.text("samples").toDouble(), 0.03)
            assertEquals(1.0, rms(spoken.audio) / case.text("rms").toDouble(), 0.15)
        }
    }

    @Test fun stopsAtOnce() {
        TamilVoice(models("ta"), 2).use { assertEquals(0, it.speak("வணக்கம்.", "female", 1f) { true }.size) }
        EnglishVoice(models("en"), 2).use { assertEquals(0, it.speak("Good morning.", "grace", 1f) { true }.size) }
        IndianVoice(models("in"), 2).use { assertEquals(0, it.speak("Good morning.", "female", 1f) { true }.size) }
    }

    /** Listen to these: build/samples. */
    @Test fun writesSamples() {
        TamilVoice(models("ta"), 2).use { voice -> for (name in listOf("female", "male")) say(voice, "tamil", name, TAMIL) }
        IndianVoice(models("in"), 2).use { voice -> for (name in listOf("female", "male")) say(voice, "indian", name, ENGLISH) }
        EnglishVoice(models("en"), 2).use { voice -> say(voice, "english", "grace", ENGLISH) }
    }

    /** The short examples that people hear in the app before they download anything. */
    @Test fun writesPreviews() {
        TamilVoice(models("ta"), 2).use { voice -> for (name in listOf("female", "male")) say(voice, "preview_ta", name, listOf("இரண்டு இட்லி, சாம்பார். நல்ல தொடக்கம்.")) }
        IndianVoice(models("in"), 2).use { voice -> for (name in listOf("female", "male")) say(voice, "preview_en", name, listOf(PREVIEW)) }
        EnglishVoice(models("en"), 2).use { voice -> for (name in listOf("grace", "eleanor", "martha", "serena", "iris", "edith", "diana", "otis", "vincent", "max", "danny")) say(voice, "preview_en", name, listOf(PREVIEW)) }
    }

    /** What the listeners hear in the app's test on the phone (app/src/androidTest/assets/ears): 16,000 samples a second. */
    @Test fun writesSoundsForPhones() {
        val folder = File("build/samples/ears").apply { mkdirs() }
        fun put(voice: Voice, name: String, who: String, text: String) { val x = Sound.concat(Speech.sentences(text).map { voice.speak(it, who) }); wav(File(folder, "$name.wav"), FloatArray((x.size.toLong() * 16_000 / voice.rate).toInt()) { i -> val at = i.toDouble() * voice.rate / 16_000; val k = at.toInt(); val a = x[k]; a + (x.getOrElse(k + 1) { a } - a) * (at - k).toFloat() }, 16_000) }
        IndianVoice(models("in"), 2).use { put(it, "en1", "female", "I had three idlis and a cup of sambar for breakfast."); put(it, "en2", "male", "Two chapatis and a glass of buttermilk for lunch."); put(it, "en3", "female", "I ate two dosas with coconut chutney this morning."); put(it, "en4", "male", "One cup of curd rice and a banana.") }
        TamilVoice(models("ta"), 2).use { put(it, "ta1", "female", "காலையில மூணு இட்லி சாம்பார் சாப்பிட்டேன்."); put(it, "ta2", "male", "மதியம் தயிர் சாதம் சாப்பிட்டேன்."); put(it, "mix1", "female", "breakfast-க்கு ரெண்டு தோசை, coconut chutney சாப்பிட்டேன்."); put(it, "mix2", "male", "lunch-க்கு ஒரு plate chicken biryani சாப்பிட்டேன்.") }
    }

    private fun say(voice: Voice, language: String, name: String, texts: List<String>) {
        val folder = File("build/samples").apply { mkdirs() }
        texts.forEachIndexed { i, text ->
            val start = System.nanoTime()
            val parts = Speech.sentences(text).map { voice.speak(it, name) }
            val seconds = (System.nanoTime() - start) / 1e9
            assertTrue(parts.all { it.size > voice.rate / 4 })
            val audio = Sound.concat(parts.flatMap { listOf(it, FloatArray(voice.rate / 8)) })
            assertTrue(audio.all { abs(it) <= 1f })
            println("$language $name ${i + 1}: ${"%.2f".format(seconds * voice.rate / audio.size)} of real time")
            wav(File(folder, "${language}_${name}_${i + 1}.wav"), audio, voice.rate)
        }
    }

    private fun wav(file: File, audio: FloatArray, rate: Int) {
        val out = ByteBuffer.allocate(44 + 2 * audio.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + 2 * audio.size).put("WAVEfmt ".toByteArray()).putInt(16)
        out.putShort(1).putShort(1).putInt(rate).putInt(2 * rate).putShort(2).putShort(16)
        out.put("data".toByteArray()).putInt(2 * audio.size)
        for (x in audio) out.putShort((x * 32767).toInt().toShort())
        file.writeBytes(out.array())
    }

    private fun models(language: String): File {
        val root = System.getenv("VOICE_MODELS").orEmpty()
        assumeTrue("VOICE_MODELS is not set", root.isNotEmpty())
        return File(root, language)
    }

    /** The difference, as a share of the size of [expected]. */
    private fun close(what: String, expected: FloatArray, actual: FloatArray, share: Double) {
        assertEquals(what, expected.size, actual.size)
        val difference = rms(FloatArray(expected.size) { actual[it] - expected[it] }) / rms(expected)
        assertTrue("$what differs by $difference", difference < share)
    }

    private fun rms(x: FloatArray): Double = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    private fun JsonObject.cases(name: String): List<JsonObject> = getValue(name).jsonArray.map { it.jsonObject }
    private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content
    private fun JsonObject.list(name: String): List<JsonElement> = getValue(name).jsonArray
    private fun JsonObject.longs(name: String): LongArray = list(name).map { it.jsonPrimitive.content.toLong() }.toLongArray()
    private fun JsonObject.floats(name: String): FloatArray = list(name).map { it.jsonPrimitive.content.toFloat() }.toFloatArray()

    private companion object {
        const val PREVIEW = "Two idlis with sambar. That is a good start to the day."
        val ENGLISH = listOf(
            "You've had 1,240 calories so far, and protein is a little low. Maybe some sundal this evening?",
            "Nice start! Three idlis with sambar and coconut chutney is about 280 kcal.",
            "You're at 42.5 g of protein, so around 18 g to go. A cup of curd or some dal would do it.",
            "Did you drink enough water today? Another ½ litre should be plenty.",
            "That's 15% less oil than yesterday. Really well done!",
            "Don't worry about the extra dosa, one day doesn't change much. Shall we go for a 20 min walk at 7:30 pm?",
        )
        val TAMIL = listOf(
            "இன்னைக்கு இதுவரைக்கும் 1,240 கலோரி சாப்பிட்டிருக்கீங்க, புரோட்டீன் கொஞ்சம் கம்மியா இருக்கு. சாயங்காலம் கொஞ்சம் சுண்டல் சாப்பிடலாமா?",
            "நல்ல ஆரம்பம்! காலையில மூணு இட்லி, சாம்பார், தேங்காய் சட்னி, மொத்தம் 280 கலோரி தான்.",
            "இப்போ வரைக்கும் 42.5 கிராம் புரோட்டீன் ஆயிடுச்சு, இன்னும் 18 கிராம் தான் பாக்கி. ஒரு கப் தயிர் இல்லனா கொஞ்சம் பருப்பு சேர்த்துக்கோங்க.",
            "இன்னைக்கு போதுமான அளவு தண்ணி குடிச்சீங்களா? இன்னும் அரை லிட்டர் குடிச்சா போதும்.",
            "நேத்து விட இன்னைக்கு 15% எண்ணெய் கம்மி. ரொம்ப நல்லா பண்றீங்க!",
            "ஒரு தோசை அதிகமா சாப்பிட்டா பரவாயில்ல, ஒரு நாள்ல ஒண்ணும் ஆகிடாது. சாயங்காலம் ஒரு இருபது நிமிஷம் நடந்துட்டு வரலாமா?",
        )
    }
}
