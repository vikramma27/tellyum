package tellyum.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import tellyum.app.data.Store
import tellyum.app.size
import tellyum.app.tr
import tellyum.core.json
import java.io.File
import java.security.MessageDigest

@Serializable class Part(val path: String, val url: String, val size: Long, val sha256: String)
/** Something that can be fetched. [memory]: how much the phone should have in all. */
class Pack(val id: String, val kind: Kind, val name: String, val licence: String, val parts: List<Part>, val memory: Long) { enum class Kind { BRAIN, /** Lists every food on a photo. */ PLATE, EYES, EARS_EN, EARS_TA, VOICE_EN, VOICE_TA, /** More English voices, American ones. */ VOICE_US }; val size = parts.sumOf { it.size } }
enum class Got { NO, WAITING, COMING, CHECKING, YES, FAILED }
class Progress(val got: Got, val share: Float = 0f, val why: String = "")

/** Fetches models when asked, checks every byte, and removes them again. Android itself does the fetching, so it goes on while the app is closed. */
class Models(private val c: Context, private val store: Store, private val scope: CoroutineScope) {
    private val hf = "https://huggingface.co"; private val vad = Part("vad.bin", "$hf/ggml-org/whisper-vad/resolve/9ffd54a1e1ee413ddf265af9913beaf518d1639b/ggml-silero-v6.2.0.bin", 885098, "2aa269b785eeb53a82983a20501ddf7c1d9c48e33ab63a41391ac6c9f7fb6987")
    @Serializable private class VoiceSet(val files: List<Part>)
    private val voices: Map<String, List<Part>> by lazy { runCatching { json.decodeFromString<Map<String, VoiceSet>>(c.assets.open("voices.json").bufferedReader().readText()).mapValues { it.value.files } }.getOrDefault(emptyMap()) }
    val all: List<Pack> by lazy { listOf(
        Pack("qwen", Pack.Kind.BRAIN, "Qwen3.5 0.8B", "Apache-2.0", listOf(Part("text.gguf", "$hf/unsloth/Qwen3.5-0.8B-GGUF/resolve/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0/Qwen3.5-0.8B-Q4_K_M.gguf", 532517120, "bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517")), 3_600_000_000),
        Pack("plate", Pack.Kind.PLATE, "MiniCPM-V 4.7, 1B", "Apache-2.0", listOf(Part("text.gguf", "$hf/openbmb/MiniCPM-V-4.7-1B-gguf/resolve/e81247fa2eac0d99e43aeac55da199221959af15/MiniCPM-V-4_7-1B-Q4_K_M.gguf", 672003680, "f18f594747e5317ab490cff9c06339c9cfb89acbe2f02ebc48a4e167bc23576d"), Part("eyes.gguf", "$hf/openbmb/MiniCPM-V-4.7-1B-gguf/resolve/e81247fa2eac0d99e43aeac55da199221959af15/mmproj-model-f16-4x.gguf", 901033888, "1e0ab439877e6896ded59ff24cdd242fdffb236394f6fc4a5b019cbd60bb5f4a")), 5_000_000_000),
        Pack("ears-en", Pack.Kind.EARS_EN, "Whisper base", "MIT", listOf(Part("model.bin", "$hf/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-base-q5_1.bin", 59707625, "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"), vad), 2_500_000_000)) +
        listOfNotNull(voices["eyes"]?.let { Pack("eyes", Pack.Kind.EYES, "SigLIP 2, base", "Apache-2.0", it, 2_500_000_000) }, voices["listener-tamil"]?.let { Pack("ears-ta", Pack.Kind.EARS_TA, "IndicConformer, Tamil", "MIT", it, 2_500_000_000) }, voices["indian"]?.let { Pack("voice-in", Pack.Kind.VOICE_EN, "Indic Tiny TTS, Indian English", "CC-BY-4.0", it, 2_500_000_000) }, voices["tamil"]?.let { Pack("voice-ta", Pack.Kind.VOICE_TA, "Indic Tiny TTS, Tamil", "CC-BY-4.0", it, 2_500_000_000) }, voices["english"]?.let { Pack("voice-us", Pack.Kind.VOICE_US, "KittenTTS 2 Mini", "Apache-2.0", it, 2_500_000_000) }) }
    val state = MutableStateFlow<Map<String, Progress>>(emptyMap())
    private val dm by lazy { c.getSystemService(DownloadManager::class.java) }; /** Android's downloader can only write here, where other apps may reach on old Android versions. */ private val porch: File? by lazy { c.getExternalFilesDir("models") }; /** Only checked files get in here, and no other app can. */ private val root: File by lazy { File(c.filesDir, "models") }; private var eye: Job? = null
    fun of(k: Pack.Kind) = all.firstOrNull { it.kind == k };
        fun folder(p: Pack) = File(root, p.id);
        fun file(p: Pack, name: String) = File(folder(p), name)
    fun has(k: Pack.Kind) = of(k)?.let { state.value[it.id]?.got == Got.YES } == true
    fun used() = all.filter { state.value[it.id]?.got == Got.YES }.sumOf { it.size };
        fun free() = c.filesDir.usableSpace
    fun roomy(p: Pack) = tellyum.runtime.Phone.memory(c).totalMem >= p.memory
    /** The same file, already here for something else: it is copied and not fetched again. */
    private fun twin(p: Pack, x: Part): File? = all.firstNotNullOfOrNull { o -> if (o === p || state.value[o.id]?.got != Got.YES) null else o.parts.firstOrNull { it.sha256 == x.sha256 }?.let { file(o, it.path) }?.takeIf { it.length() == x.size } }
    /** What really has to come over the network. */
    fun toFetch(p: Pack) = p.parts.filter { twin(p, it) == null }.sumOf { it.size }
    private fun put(p: Pack, s: Progress) { state.value = state.value + (p.id to s) }
    private fun marker(p: Pack) = File(folder(p), "complete");
        private fun stamp(p: Pack) = p.parts.joinToString { it.sha256 }

    suspend fun start() = withContext(Dispatchers.IO) { for (p in all) { val f = marker(p); if (f.exists() && f.readText() == stamp(p) && p.parts.all { file(p, it.path).length() == it.size }) put(p, Progress(Got.YES)) else if (store.get("get-${p.id}") != null) put(p, Progress(Got.COMING)) else put(p, Progress(Got.NO)) }; follow() }

    fun fetch(p: Pack, mobile: Boolean) { scope.launch(Dispatchers.IO) {
        if (free() < p.size + p.parts.maxOf { it.size } + 500_000_000) { put(p, Progress(Got.FAILED, why = tr("There is no room for it. It needs ${size(p.size)} and some space to spare.", "இடம் போதவில்லை. இதற்கு ${size(p.size)} மற்றும் கொஞ்சம் கூடுதல் இடம் வேண்டும்."))); return@launch }
        stop(p); marker(p).delete(); folder(p).mkdirs(); parcel(p, "x").parentFile?.mkdirs()
        val ids = p.parts.map { x -> val f = file(p, x.path); if (f.length() == x.size && sum(f) == x.sha256) return@map -1L; f.parentFile?.mkdirs(); twin(p, x)?.let { h -> val c2 = File(f.path + ".new"); if (runCatching { carry(h, c2) == x.sha256 && c2.renameTo(f) }.getOrDefault(false)) return@map -1L; c2.delete() }; val t = parcel(p, x.path); t.parentFile?.mkdirs(); t.delete()
            try { dm.enqueue(DownloadManager.Request(Uri.parse(x.url)).setTitle("Tellyum: ${p.name}").setAllowedOverMetered(mobile).setAllowedOverRoaming(false).setDestinationUri(Uri.fromFile(t))) } catch (e: Exception) { put(p, Progress(Got.FAILED, why = tr("Android could not start the download.", "பதிவிறக்கத்தைத் தொடங்க முடியவில்லை."))); return@launch } }
        store.set("get-${p.id}", ids.joinToString(",")); put(p, Progress(Got.COMING)); follow() } }
    private fun follow() { if (eye?.isActive == true) return; eye = scope.launch(Dispatchers.IO) { while (true) { var busy = false; for (p in all) if (store.get("get-${p.id}") != null) { busy = true; look(p) }; if (!busy) break; delay(1500) } } }
    private fun look(p: Pack) {
        val ids = store.get("get-${p.id}")?.split(',')?.mapNotNull { it.toLongOrNull() } ?: return; var bytes = 0L; var done = 0; var wait = false
        p.parts.forEachIndexed { i, x -> val id = ids.getOrNull(i) ?: return fail(p, ""); if (id < 0) { bytes += x.size; done++; return@forEachIndexed }
            val q = dm.query(DownloadManager.Query().setFilterById(id))?.use { c -> if (!c.moveToFirst()) null else Triple(c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)), c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)), c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))) }
            if (q == null) { stop(p); put(p, Progress(Got.NO)); return } // somebody stopped it in Android's list
            bytes += maxOf(0, q.third)
            when (q.first) { DownloadManager.STATUS_SUCCESSFUL -> done++; DownloadManager.STATUS_PAUSED -> wait = true; DownloadManager.STATUS_FAILED -> return fail(p, if (q.second == DownloadManager.ERROR_INSUFFICIENT_SPACE) tr("There is no room left on the phone.", "மொபைலில் இடம் இல்லை.") else tr("The download broke off. Please try again.", "பதிவிறக்கம் நின்றுவிட்டது. மீண்டும் முயலவும்.")) } }
        if (done < p.parts.size) { put(p, Progress(if (wait) Got.WAITING else Got.COMING, (bytes.toFloat() / p.size).coerceIn(0f, 1f))); return }
        put(p, Progress(Got.CHECKING, 1f)); for (x in p.parts) { val f = file(p, x.path); val t = parcel(p, x.path); if (t.exists()) { val h = File(f.path + ".new"); f.parentFile?.mkdirs(); val good = try { t.length() == x.size && carry(t, h) == x.sha256 } catch (e: java.io.IOException) { h.delete(); return fail(p, tr("The file could not be saved.", "கோப்பைச் சேமிக்க முடியவில்லை.")) }; t.delete(); if (!good) { h.delete(); return fail(p, tr("The file arrived damaged and was thrown away. Please try again.", "கோப்பு சேதமடைந்து வந்ததால் நீக்கப்பட்டது. மீண்டும் முயலவும்.")) }; f.delete(); if (!h.renameTo(f)) return fail(p, tr("The file could not be saved.", "கோப்பைச் சேமிக்க முடியவில்லை.")) } }
        ids.filter { it >= 0 }.forEach { runCatching { dm.remove(it) } }; if (p.parts.any { file(p, it.path).length() != it.size }) return fail(p, tr("The file could not be saved.", "கோப்பைச் சேமிக்க முடியவில்லை.")); marker(p).writeText(stamp(p)); store.set("get-${p.id}", null); put(p, Progress(Got.YES)) }
    private fun fail(p: Pack, why: String) { stop(p); put(p, Progress(Got.FAILED, why = why)) }
    private fun stop(p: Pack) { store.get("get-${p.id}")?.split(',')?.mapNotNull { it.toLongOrNull() }?.filter { it >= 0 }?.forEach { runCatching { dm.remove(it) } }; store.set("get-${p.id}", null) }
    fun remove(p: Pack) { scope.launch(Dispatchers.IO) { stop(p); folder(p).deleteRecursively(); porch?.let { File(it, p.id).deleteRecursively() }; put(p, Progress(Got.NO)) } }
    private fun parcel(p: Pack, name: String) = File(File(porch, p.id), "$name.part")
    /** Copies and checks in one go: what is checked is what was kept. */
    private fun carry(from: File, to: File): String { val d = MessageDigest.getInstance("SHA-256"); from.inputStream().use { s -> to.outputStream().use { o -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n); o.write(b, 0, n) }; o.fd.sync() } }; return d.digest().joinToString("") { "%02x".format(it) } }
    private fun sum(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { s -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }
}
