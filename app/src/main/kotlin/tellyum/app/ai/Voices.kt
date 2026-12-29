package tellyum.app.ai

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tellyum.app.data.Store
import tellyum.voice.EnglishVoice
import tellyum.voice.IndianVoice
import tellyum.voice.TamilVoice
import tellyum.voice.Voice

/** The natural voices. Only the language in use is kept in memory, and it is put away after two quiet minutes. */
class Voices(private val models: Models, private val store: Store, private val scope: CoroutineScope) : Mouth {
    companion object {
        /** The natural Indian voices are called female and male; every other English name is an American one. */ val PLAIN = listOf("female", "male"); val AMERICAN = listOf("grace", "eleanor", "martha", "serena", "iris", "edith", "diana", "otis", "vincent", "max", "danny")
        fun pack(tamil: Boolean, name: String) = if (tamil) Pack.Kind.VOICE_TA else if (name in AMERICAN) Pack.Kind.VOICE_US else Pack.Kind.VOICE_EN
    }
    /** The chosen voice, or another one of the same language that is here. */
    private fun chosen(tamil: Boolean): Pair<Pack.Kind, String>? { val p = store.prefs.value; val name = if (tamil) p.tamilVoice else p.englishVoice; val k = pack(tamil, name); return if (models.has(k)) k to name else if (tamil) null else if (models.has(Pack.Kind.VOICE_EN)) Pack.Kind.VOICE_EN to "female" else if (models.has(Pack.Kind.VOICE_US)) Pack.Kind.VOICE_US to "grace" else null }
    fun has(tamil: Boolean) = chosen(tamil) != null
    private val one = Mutex(); private var voice: Voice? = null; private var speaks: Pack.Kind? = null; private var rest: Job? = null

    override suspend fun make(text: String, tamil: Boolean): Wave? = withContext(Dispatchers.Default) {
        one.withLock {
            rest?.cancel()
            try {
                val (kind, name) = chosen(tamil) ?: return@withLock null; val v = ready(kind) ?: return@withLock null
                val job = currentCoroutineContext()[Job]
                v.speak(text, name, 1f) { job?.isActive == false }.takeIf { it.isNotEmpty() }?.let { Wave(it, v.rate) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { drop(); null // The phone's own voice takes over; what was to be said is not logged.
            } finally { rest = scope.launch { delay(120_000); unload() } }
        }
    }

    private fun ready(kind: Pack.Kind): Voice? {
        voice?.let { if (speaks == kind) return it }
        drop()
        val pack = models.of(kind)?.takeIf { models.has(it.kind) } ?: return null
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        val d = models.folder(pack)
        return when (kind) { Pack.Kind.VOICE_TA -> TamilVoice(d, threads); Pack.Kind.VOICE_US -> EnglishVoice(d, threads); else -> IndianVoice(d, threads) }.also { voice = it; speaks = kind }
    }

    private fun drop() { voice?.close(); voice = null; speaks = null }

    suspend fun unload() = one.withLock { drop() }
}
