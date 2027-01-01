package tellyum.runtime

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.Executors

class ModelFiles(val id: String, val text: File, /** The part that sees; null for a model that only reads. */ val eyes: File?, val context: Int = 4096, val imageTokens: Int = 300, /** Memory it needs while working. */ val memory: Long)
class Turn(val mine: Boolean, val text: String)
class Speed(val firstMs: Double, val promptMs: Double, val promptTokens: Int, val writeMs: Double, val writeTokens: Int, val loadMs: Double) { val perSecond get() = if (writeMs > 0) writeTokens * 1000 / writeMs else 0.0 }
enum class Status { OFF, LOADING, READY, THINKING, WRITING }
enum class Trouble { NO_ENGINE, OLD_PROCESSOR, NO_MEMORY, NO_MODEL, BROKEN_MODEL, TOO_LONG, BAD_PICTURE, /** It has taken the whole app down with it more than once. */ RESTING, FAILED }
class AssistantError(val why: Trouble) : Exception(why.name)

/** An engine that crashes takes the whole app with it, and no code can catch that. So a note is left before each dangerous step and taken away after it; if the note is still there twice at the next start, the engine rests until the person asks for it again. */
class Fuse(private val f: File) {
    constructor(c: Context, name: String) : this(File(c.noBackupFilesDir, "$name-at-work"))
    private val fell get() = if (f.exists()) runCatching { f.readText().toInt() }.getOrDefault(1) else 0
    fun <T> watch(work: () -> T): T { val n = fell; if (n >= 2) throw AssistantError(Trouble.RESTING); runCatching { f.writeText("${n + 1}") }; try { return work() } finally { f.delete() } }
    fun reset() { f.delete() }
}

/** One compact model for words and pictures. No screen and no rule of the app knows which model or engine is behind it. */
interface MultimodalAssistant {
    /** The person wants to try again after [Trouble.RESTING]. */ fun wake() {}
    val status: StateFlow<Status>
    suspend fun load(m: ModelFiles)
    suspend fun unload()
    /** Writes an answer. [grammar] forces its shape. [piece] gets the text as it comes. Cancelling the coroutine stops the engine at once. */
    suspend fun generate(system: String, turns: List<Turn>, picture: Bitmap? = null, grammar: String? = null, most: Int = 400, warmth: Float = 0f, piece: (String) -> Unit = {}): String
    val speed: Speed?
}

object Phone {
    /** Fast cores only: slow ones hold the others up. */
    val threads: Int by lazy { val f = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { runCatching { File("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull() }; val n = if (f.isEmpty()) Runtime.getRuntime().availableProcessors() / 2 else f.count { it > f.min() }.let { if (it == 0) f.size / 2 else it }; n.coerceIn(2, 4) }
    /** The engine is built for arm64 processors with dot products. */
    val fit: Boolean by lazy { if (android.os.Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") true else runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("").let { it.isEmpty() || "asimddp" in it && "asimdhp" in it } }
    fun memory(c: Context) = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
}

@OptIn(InternalCoroutinesApi::class)
class LlamaAssistant(private val c: Context, private val idleMs: Long = 60_000, name: String = "assistant") : MultimodalAssistant {
    private val lane = Executors.newSingleThreadExecutor { Thread(null, it, "assistant", 8L shl 20) }.asCoroutineDispatcher(); private val scope = CoroutineScope(SupervisorJob() + lane); private val one = Mutex()
    @Volatile private var h = 0L; private var have: String? = null; private var idle: Job? = null; private var loadMs = 0.0; private var last: ModelFiles? = null
    /** See [Fuse]. */ val fuse = Fuse(c, name); override fun wake() = fuse.reset()
    override val status = MutableStateFlow(Status.OFF); override var speed: Speed? = null; private set

    override suspend fun load(m: ModelFiles) { last = m; one.withLock { withContext(lane) { ready(m) } }; rest() }
    private fun ready(m: ModelFiles) {
        if (h != 0L && have == m.id) return; free(); if (!Phone.fit) throw AssistantError(Trouble.OLD_PROCESSOR); if (!Native.ready) throw AssistantError(Trouble.NO_ENGINE); if (!m.text.exists() || m.eyes?.exists() == false) throw AssistantError(Trouble.NO_MODEL)
        val i = Phone.memory(c); if (i.lowMemory || i.availMem < m.memory / 2) throw AssistantError(Trouble.NO_MEMORY)
        status.value = Status.LOADING; val t = System.nanoTime(); try { h = fuse.watch { Native.open(m.text.path.toByteArray(), m.eyes?.path?.toByteArray(), m.context, Phone.threads, m.imageTokens) } } catch (e: AssistantError) { status.value = Status.OFF; throw e }; if (h == 0L) { status.value = Status.OFF; throw AssistantError(Trouble.BROKEN_MODEL) }
        loadMs = (System.nanoTime() - t) / 1e6; have = m.id; status.value = Status.READY
    }
    /** Stopping comes from other threads and must never meet an engine that is just being closed. */ private val gate = Any()
    private fun halt() = synchronized(gate) { if (h != 0L) Native.stop(h) }
    private fun free() { synchronized(gate) { if (h != 0L) { Native.close(h); h = 0; have = null } }; status.value = Status.OFF }
    override suspend fun unload() { halt(); one.withLock { withContext(NonCancellable + lane) { free() } } }
    private fun rest() { idle?.cancel(); idle = scope.launch { delay(idleMs); one.withLock { free() } } }

    override suspend fun generate(system: String, turns: List<Turn>, picture: Bitmap?, grammar: String?, most: Int, warmth: Float, piece: (String) -> Unit): String {
        val m = last ?: throw AssistantError(Trouble.NO_MODEL); idle?.cancel()
        try { return one.withLock { withContext(lane) {
            ready(m); status.value = Status.THINKING; val rgb = picture?.let(::pixels); val out = StringBuilder(); val job = coroutineContext[Job]!!; val off = job.invokeOnCompletion(onCancelling = true) { if (it != null) halt() }
            try {
                val r = fuse.watch { Native.write(h, prompt(system, turns, picture != null).toByteArray(), rgb, picture?.width ?: 0, picture?.height ?: 0, grammar?.toByteArray(), most, warmth, object : Native.Sink { override fun piece(bytes: ByteArray): Boolean { val s = String(bytes, Charsets.UTF_8); if (out.isEmpty()) status.value = Status.WRITING; out.append(s); piece(s); return job.isActive } }) }
                Native.times(h).let { speed = Speed(it[0], it[1], it[2].toInt(), it[3], it[4].toInt(), loadMs) }; ensureActive()
                when (r) { 0, 1 -> out.toString(); 2 -> throw AssistantError(Trouble.TOO_LONG); 4 -> throw AssistantError(Trouble.BAD_PICTURE); else -> throw AssistantError(Trouble.FAILED) }
            } finally { off.dispose(); status.value = Status.READY }
        } } } finally { rest() }
    }

    /** Questions about one picture that are answered with a letter. For each of them: how likely each of the first [letters] letters is, as logarithms. The form is the one LFM2.5-VL was trained with. */
    suspend fun weigh(m: ModelFiles, picture: Bitmap, asks: List<String>, letters: Int): List<FloatArray> { last = m; idle?.cancel()
        try { return one.withLock { withContext(lane) { ready(m); status.value = Status.THINKING; val off = coroutineContext[Job]!!.invokeOnCompletion(onCancelling = true) { if (it != null) halt() }
            try { val form = asks.map { "<|im_start|>user\n${String(Native.marker())}${it.replace("<|", "< |").replace("<__", "< __")}<|im_end|>\n<|im_start|>assistant\n".toByteArray() }.toTypedArray()
                val r = fuse.watch { Native.weigh(h, form, pixels(picture), picture.width, picture.height, letters) }; ensureActive(); if (r == null || r.size != asks.size * letters) throw AssistantError(Trouble.FAILED); r.toList().chunked(letters).map { it.toFloatArray() }
            } finally { off.dispose(); status.value = Status.READY } } } } finally { rest() } }

    /** The form Qwen was trained with. The empty thought switches its long thinking off. A person's text cannot open a new role. */
    private fun prompt(system: String, turns: List<Turn>, picture: Boolean) = buildString {
        fun clean(s: String): String { return s.replace("<|", "< |").replace("<__", "< __") }
        if (system.isNotEmpty()) append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        turns.forEachIndexed { i, t -> append(if (t.mine) "<|im_start|>user\n" else "<|im_start|>assistant\n"); if (picture && i == turns.lastIndex) append(String(Native.marker())).append('\n'); append(clean(t.text)).append("<|im_end|>\n") }
        append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
    }
    private fun pixels(b: Bitmap): ByteArray { val s = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false); val p = IntArray(s.width * s.height); s.getPixels(p, 0, s.width, 0, 0, s.width, s.height); val o = ByteArray(p.size * 3); for (i in p.indices) { o[i * 3] = (p[i] shr 16).toByte(); o[i * 3 + 1] = (p[i] shr 8).toByte(); o[i * 3 + 2] = p[i].toByte() }; return o }
}

/** Speech to text on the phone. */
interface SpeechToText { /** 16,000 samples a second, one channel. Empty: nobody spoke. */ suspend fun hear(model: File, vad: File?, pcm: FloatArray, language: String, hint: String): String; suspend fun unload() }
@OptIn(InternalCoroutinesApi::class)
class WhisperEars(private val c: Context, private val idleMs: Long = 30_000) : SpeechToText {
    private val lane = Executors.newSingleThreadExecutor { Thread(null, it, "ears", 8L shl 20) }.asCoroutineDispatcher(); private val scope = CoroutineScope(SupervisorJob() + lane); private val one = Mutex(); @Volatile private var h = 0L; private var have: String? = null; private var idle: Job? = null; private val fuse = Fuse(c, "ears")
    override suspend fun hear(model: File, vad: File?, pcm: FloatArray, language: String, hint: String): String { idle?.cancel(); try { return one.withLock { withContext(lane) {
        if (!Phone.fit) throw AssistantError(Trouble.OLD_PROCESSOR); if (!Native.ready) throw AssistantError(Trouble.NO_ENGINE); if (!model.exists()) throw AssistantError(Trouble.NO_MODEL); if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY)
        if (h == 0L || have != model.path) { free(); h = fuse.watch { Native.openEars(model.path.toByteArray()) }; have = model.path; if (h == 0L) throw AssistantError(Trouble.BROKEN_MODEL) }
        val x = h; val off = coroutineContext[Job]!!.invokeOnCompletion(onCancelling = true) { if (it != null) Native.stopEars(x) }
        try { val r = fuse.watch { Native.hear(h, pcm, language.toByteArray(), vad?.takeIf { it.exists() }?.path?.toByteArray(), hint.toByteArray(), Phone.threads) }; ensureActive(); String(r ?: throw AssistantError(Trouble.FAILED), Charsets.UTF_8).trim() } finally { off.dispose() }
    } } } finally { idle = scope.launch { delay(idleMs); one.withLock { free() } } } }
    private fun free() { if (h != 0L) Native.closeEars(h); h = 0; have = null }
    override suspend fun unload() { val x = h; if (x != 0L) Native.stopEars(x); one.withLock { withContext(NonCancellable + lane) { free() } } }
}
