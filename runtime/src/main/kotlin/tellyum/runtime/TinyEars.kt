package tellyum.runtime

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.Executors

/** What the search should expect to hear: a [table] of words and what follows what (core/Talk.kt), what that is worth, and single [words] to lean towards. */
class Lesson(val table: String, val word: Float, val each: Float, val strange: Float, val long: Float, val words: List<String> = emptyList(), val push: Float = 0f)
/** One way to read what was said. */
class Reading(val text: String, val score: Double)

/** TinyASR: one small engine for every language, with a model file for each. It knows nothing about food; a [Lesson] tells it. */
@OptIn(InternalCoroutinesApi::class)
class TinyEars(private val c: Context, private val idleMs: Long = 30_000) {
    private val lane = Executors.newSingleThreadExecutor { Thread(null, it, "tiny-ears", 8L shl 20) }.asCoroutineDispatcher(); private val scope = CoroutineScope(SupervisorJob() + lane); private val one = Mutex()
    @Volatile private var h = 0L; private var have: String? = null; private var learnt: Lesson? = null; private var idle: Job? = null; private val fuse = Fuse(c, "ears-tiny")

    /** The likeliest readings, best first; empty when nothing was said. [pcm]: 16,000 samples a second, half a minute at most. */
    suspend fun hear(model: File, language: String, pcm: FloatArray, lesson: Lesson): List<Reading> { idle?.cancel(); try { return one.withLock { withContext(lane) {
        if (!Phone.fit) throw AssistantError(Trouble.OLD_PROCESSOR); if (!Native.ready) throw AssistantError(Trouble.NO_ENGINE); if (!model.exists()) throw AssistantError(Trouble.NO_MODEL); if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY)
        if (h == 0L || have != model.path) { free(); h = fuse.watch { Native.openTiny(model.path.toByteArray(), language.toByteArray(), Phone.threads) }; have = model.path; if (h == 0L) throw AssistantError(Trouble.BROKEN_MODEL) }
        if (learnt !== lesson) { learnt = null; if (!fuse.watch { Native.teachTiny(h, lesson.table.toByteArray(), floatArrayOf(lesson.word, lesson.each, lesson.strange, lesson.long), lesson.words.joinToString("\n").toByteArray(), lesson.push) }) throw AssistantError(Trouble.FAILED); learnt = lesson }
        val x = h; Native.stopTiny(x, false); val off = coroutineContext[Job]!!.invokeOnCompletion(onCancelling = true) { if (it != null) Native.stopTiny(x, true) }
        try { val r = fuse.watch { Native.hearTiny(x, pcm, BEAM) }; ensureActive(); String(r ?: throw AssistantError(Trouble.FAILED), Charsets.UTF_8).lines().filter { '\t' in it }.map { l -> Reading(l.substringAfter('\t').trim().trimEnd('"', '\'').trim(), l.substringBefore('\t').toDouble()) }.filter { it.text.isNotEmpty() } } finally { off.dispose() }
    } } } finally { idle = scope.launch { delay(idleMs); one.withLock { free() } } } }
    private fun free() { if (h != 0L) Native.closeTiny(h); h = 0; have = null; learnt = null }
    suspend fun unload() { one.withLock { withContext(NonCancellable + lane) { free() } } }

    private companion object { /** Chosen on the practice sentences: docs/06-ai.md. */ const val BEAM = 12 }
}
