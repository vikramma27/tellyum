package tellyum.app.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import tellyum.app.data.Store
import tellyum.app.tamil
import java.util.Locale
import kotlin.math.sqrt

/** Records while a person speaks, and stops by itself after a pause. Nothing is ever written to storage. */
class Mic(private val c: Context) {
    val level = MutableStateFlow(0f)
    @Volatile private var go = false
    fun finish() { go = false }
    /** Null: the microphone could not be opened. Empty: nobody spoke. */
    @SuppressLint("MissingPermission") suspend fun record(most: Int = 30, /** What was heard just before: the person is talking already. */ head: ShortArray? = null): FloatArray? = withContext(Dispatchers.IO) {
        val rate = 16000; val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); if (min <= 0) return@withContext null
        val r = try { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400)) } catch (e: Exception) { return@withContext null }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return@withContext null }
        val all = ShortArray(rate * most); var n = 0; var spoke = head != null; var quiet = 0; if (head != null) { n = minOf(head.size, all.size); System.arraycopy(head, 0, all, 0, n) }; var floor = 0.01f; val b = ShortArray(640)
        try { go = true; r.startRecording(); while (go && isActive && n + b.size <= all.size) { val k = r.read(b, 0, b.size); if (k <= 0) break; System.arraycopy(b, 0, all, n, k); n += k
            var s = 0.0; for (i in 0 until k) s += b[i].toDouble() * b[i]; val v = (sqrt(s / k) / 32768).toFloat(); level.value = (v * 9).coerceIn(0f, 1f)
            if (!spoke) floor = minOf(floor * 0.95f + v * 0.05f, 0.03f); if (v > maxOf(0.012f, floor * 2.5f)) { spoke = true; quiet = 0 } else quiet += k
            if (spoke && quiet > rate * 1.5) break; if (!spoke && n > rate * 8) break } }
        finally { runCatching { r.stop() }; r.release(); level.value = 0f; go = false }
        if (!spoke) FloatArray(0) else FloatArray(n) { all[it] / 32768f } }

    /** Listens while the app itself speaks. Comes back as soon as somebody talks over it, with their first words. Null at once on a phone that cannot take its own voice out of the sound. */
    @SuppressLint("MissingPermission") suspend fun overhear(): ShortArray? = withContext(Dispatchers.IO) { if (!android.media.audiofx.AcousticEchoCanceler.isAvailable()) return@withContext null
        val rate = 16000; val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); if (min <= 0) return@withContext null
        val r = try { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400)) } catch (e: Exception) { return@withContext null }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return@withContext null }; val e = runCatching { android.media.audiofx.AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } }.getOrNull(); if (e == null || !e.enabled) { e?.release(); r.release(); return@withContext null }
        val cut = CutIn(); val last = ArrayDeque<ShortArray>()
        try { r.startRecording(); while (isActive) { val b = ShortArray(640); val k = r.read(b, 0, b.size); if (k <= 0) return@withContext null; last += b.copyOf(k); if (last.size > 20) last.removeFirst(); var s = 0.0; for (i in 0 until k) s += b[i].toDouble() * b[i]
            if (cut.hear((sqrt(s / k) / 32768).toFloat())) { val o = ShortArray(last.sumOf { it.size }); var i = 0; for (x in last) { System.arraycopy(x, 0, o, i, x.size); i += x.size }; return@withContext o } }; null }
        finally { runCatching { r.stop() }; e.release(); r.release() } }
}

/** Decides, from the loudness of pieces of 40 ms, whether somebody talks over the app. What is left of the app's own voice sets the mark; a spoon that falls is too short. */
class CutIn { private var own = 0f; private var n = 0; private var hits = 0
    fun hear(v: Float): Boolean { n++; if (n <= 15) { own = maxOf(own, v); return false }; if (v > maxOf(.03f, own * 2.2f)) { if (++hits >= 8) return true } else { hits = maxOf(0, hits - 2); own = own * .97f + v * .03f }; return false } }

/** Something that turns one sentence into sound. */
interface Mouth { /** Null: it cannot say this. */ suspend fun make(text: String, tamil: Boolean): Wave? }
class Wave(val sound: FloatArray, val rate: Int)

/** Speaks answers sentence by sentence, so the first words come quickly. The natural voices do the speaking; the phone's own voice only steps in without them. */
class Speaker(private val c: Context, private val models: Models, private val store: Store, private val scope: CoroutineScope) {
    val speaking = MutableStateFlow(false); private var job: Job? = null; private var tts: TextToSpeech? = null; @Volatile private var ready = false
    private val mouth: Mouth = Voices(models, store, scope)
    suspend fun unload() = (mouth as Voices).unload()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    private val attributes get() = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    companion object { fun isTamil(s: String) = s.count { it in '\u0B80'..'\u0BFF' } * 3 > s.count { it.isLetter() } }
    fun stop() { job?.cancel(); tts?.stop(); speaking.value = false }
    fun say(text: String) { stop(); val old = job; job = scope.launch { old?.join(); speaking.value = true; val am = c.getSystemService(AudioManager::class.java); am.requestAudioFocus(focus); try { val l = tellyum.voice.Speech.sentences(text)
        if (!natural(isTamil(text))) phone(text) else coroutineScope { val q = Channel<Pair<Wave?, String>>(2); launch(Dispatchers.Default) { for (s in l) q.send(mouth.make(s, isTamil(text)) to s); q.close() }; for ((x, s) in q) if (x != null) play(x.sound, x.rate) else phone(s) } }
        finally { am.abandonAudioFocusRequest(focus); speaking.value = false } } }
    /** The same, and comes back when it is said. */ suspend fun tell(text: String) { say(text); job?.join() }
    fun natural(ta: Boolean) = (mouth as Voices).has(ta)
    /** A short recorded example that comes with the app, so that nobody has to download a voice to hear it. */
    fun preview(ta: Boolean, name: String) { stop(); val old = job; job = scope.launch { old?.join(); speaking.value = true; val am = c.getSystemService(AudioManager::class.java); am.requestAudioFocus(focus); val p = android.media.MediaPlayer(); try { val end = CompletableDeferred<Unit>(); p.setAudioAttributes(attributes); c.assets.openFd("voices/${if (ta) "ta" else "en"}_$name.ogg").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }; p.setOnCompletionListener { end.complete(Unit) }; p.setOnErrorListener { _, _, _ -> end.complete(Unit); true }; withContext(Dispatchers.IO) { p.prepare() }; p.start(); withTimeoutOrNull(15_000) { end.await() } } catch (_: java.io.IOException) {} finally { p.release(); am.abandonAudioFocusRequest(focus); speaking.value = false } } }
    private suspend fun play(x: FloatArray, rate: Int) = withContext(Dispatchers.IO) { val t = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), rate)).build()
        try { t.play(); var i = 0; while (i < x.size && isActive) { val n = t.write(x, i, minOf(2400, x.size - i), AudioTrack.WRITE_BLOCKING); if (n <= 0) break; i += n }; if (isActive) { t.stop(); while (isActive && t.playbackHeadPosition < x.size && t.playState != AudioTrack.PLAYSTATE_STOPPED) delay(20); delay(120) } } finally { t.release() } }
    private suspend fun phone(s: String) { if (!ready) { val d = CompletableDeferred<Boolean>(); withContext(Dispatchers.Main) { tts = TextToSpeech(c) { d.complete(it == TextToSpeech.SUCCESS) } }; ready = withTimeoutOrNull(6000) { d.await() } == true }; val t = tts ?: return; if (!ready) return
        if (t.setLanguage(Locale.forLanguageTag(if (isTamil(s)) "ta-IN" else "en-IN")) < 0) return
        // Some of the phone's voices send the text to a server. Those are never used.
        fun here(v: android.speech.tts.Voice?) = v != null && !v.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty();
        val lang = if (isTamil(s)) "ta" else "en"
        if (!here(t.voice)) { val v = runCatching { t.voices }.getOrNull()?.filter { here(it) && it.locale.language == lang }?.maxByOrNull { (if (it.locale.country == "IN") 1000 else 0) + it.quality } ?: return; if (t.setVoice(v) != TextToSpeech.SUCCESS) return }
        val d = CompletableDeferred<Unit>(); t.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) {}; override fun onDone(id: String?) { d.complete(Unit) }; @Deprecated("") override fun onError(id: String?) { d.complete(Unit) }; override fun onStop(id: String?, i: Boolean) { d.complete(Unit) } })
        t.speak(s, TextToSpeech.QUEUE_FLUSH, null, "s"); try { withTimeoutOrNull(60_000) { d.await() } } finally { if (!currentCoroutineContext().isActive) t.stop() } }
}
