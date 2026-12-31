package tellyum.app.ai

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tellyum.core.Foods
import tellyum.core.Talk
import tellyum.runtime.AssistantError
import tellyum.runtime.Fuse
import tellyum.runtime.Lesson
import tellyum.runtime.Phone
import tellyum.runtime.SpeechToText
import tellyum.runtime.TinyEars
import tellyum.runtime.Trouble
import tellyum.runtime.WhisperEars
import tellyum.voice.TamilEars
import java.io.File

/** Hears with whatever [Listeners] says, or with what an older version left while the new one is not there or fails. The listeners know the words of the food list, a person's own foods too. */
class Ears(private val c: Context, private val models: Models, private val foods: () -> Foods) : SpeechToText {
    private val whisper = WhisperEars(c); private val tiny = TinyEars(c); private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default); private val one = Mutex()
    private var tamil: TamilEars? = null; private var rest: Job? = null; private val fuse = Fuse(c, "ears-ta")
    private class Known(val foods: Foods, val talk: Talk) { val lesson = HashMap<Ear, Lesson>() }
    private val known = HashMap<Ear, Known>(); private val learning = Mutex()

    override suspend fun hear(model: File, vad: File?, pcm: FloatArray, language: String, hint: String): String {
        val p = models.holding(model) ?: throw AssistantError(Trouble.NO_MODEL); rest?.cancel()
        try {
            val said = try { by(p, vad, pcm, hint) } catch (e: AssistantError) { val spare = models.listeners(p.kind).firstOrNull { it.id != p.id }; if (spare == null || e.why !in BROKEN) throw e; return by(spare, models.file(spare, "vad.bin"), pcm, hint) }
            if (said.isNotBlank()) models.works(p)
            // Tamil with English in between: a second opinion, only when the first makes no sense as a meal.
            if (p.kind != Pack.Kind.EARS_TA) return said; val second = models.listeners(Pack.Kind.EARS_MIX).firstOrNull() ?: return said; val t = known(p.ear!!).talk
            if (t.clear(said)) return said; val other = try { by(second, null, pcm, hint) } catch (e: AssistantError) { return said }; if (other.isNotBlank()) models.works(second)
            return t.pick(listOf(said to 0.0, other to 0.0))
        } finally { rest = scope.launch { delay(30_000); one.withLock { drop() }; learning.withLock { known.clear() } } }
    }

    private suspend fun by(p: Pack, vad: File?, pcm: FloatArray, hint: String): String { val e = p.ear!!; val f = models.file(p, e.main); return when (e) {
        Ear.WHISPER -> { tiny.unload(); one.withLock { drop() }; whisper.hear(f, vad, pcm, e.language, hint) }
        Ear.CONFORMER -> { whisper.unload(); conformer(f, pcm) }
        Ear.TINY_ENGLISH, Ear.TINY_TAMIL -> { whisper.unload(); if (pcm.size < TamilEars.LEAST) "" else { val k = known(e); val l = tiny.hear(f, e.language, TamilEars.calm(pcm), lesson(e, k)); if (e == Ear.TINY_TAMIL) k.talk.pick(l.map { it.text to it.score }) else l.firstOrNull()?.text.orEmpty() } } } }

    private suspend fun conformer(model: File, pcm: FloatArray): String {
        try { return withContext(Dispatchers.Default) { val t = known(Ear.CONFORMER).talk; one.withLock {
            if (!model.exists()) throw AssistantError(Trouble.NO_MODEL); if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY); val job = currentCoroutineContext()[Job]
            fuse.watch { val ears = tamil ?: TamilEars(model.parentFile!!, Phone.threads).also { tamil = it }; ears.hear(pcm, t::gain, t::hope) { job?.isActive == false }?.let { l -> t.pick(l.map { it.text to it.score }) } ?: throw CancellationException() }
        } } } catch (e: CancellationException) { throw e } catch (e: AssistantError) { throw e
        } catch (e: Exception) { one.withLock { drop() }; throw AssistantError(Trouble.FAILED) } // What was said is not logged.
    }

    private suspend fun known(e: Ear): Known = learning.withLock { val f = foods(); known[e]?.takeIf { it.foods === f } ?: withContext(Dispatchers.Default) { val name = when (e) { Ear.CONFORMER -> "/talk-ta.txt"; Ear.TINY_TAMIL -> "/talk-mixed.txt"; else -> "/talk-en.txt" }
        Known(f, Talk(Talk::class.java.getResourceAsStream(name)!!.use { it.readBytes().decodeToString() }, f, english = e.language == "en", whole = e != Ear.CONFORMER)) }.also { known[e] = it } }
    /** All numbers were chosen on the practice sentences: docs/06-ai.md. */
    private suspend fun lesson(e: Ear, k: Known): Lesson = learning.withLock { k.lesson[e] ?: withContext(Dispatchers.Default) { val en = e.language == "en"
        Lesson(k.talk.table(), .5f, 4.5f, 3f, .5f, if (en) k.foods.all.flatMap { it.en.lowercase().split(SPACE) }.filter { it.length > 2 }.distinct() else emptyList(), if (en) 1f else 0f) }.also { k.lesson[e] = it } }

    private fun drop() { tamil?.close(); tamil = null }
    override suspend fun unload() { whisper.unload(); tiny.unload(); one.withLock { withContext(NonCancellable) { drop() } }; learning.withLock { known.clear() } }
    private companion object { val SPACE = Regex("[^\\p{L}\\p{M}]+"); /** Then another listener may still do it. */ val BROKEN = setOf(Trouble.BROKEN_MODEL, Trouble.FAILED, Trouble.RESTING, Trouble.NO_ENGINE, Trouble.NO_MODEL) }
}
