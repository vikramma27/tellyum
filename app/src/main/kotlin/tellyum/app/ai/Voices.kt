package tellyum.app.ai

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tellyum.voice.EnglishVoice
import tellyum.voice.TamilVoice
import tellyum.voice.Voice

/** The natural voices. Only the language in use is kept in memory, and it is put away after two quiet minutes. */
class Voices(private val models: Models, private val scope: CoroutineScope) : Mouth {
    private val one = Mutex(); private var voice: Voice? = null; private var speaks: Boolean? = null; private var rest: Job? = null

    override suspend fun make(text: String, tamil: Boolean): Wave? = withContext(Dispatchers.Default) {
        one.withLock {
            rest?.cancel()
            try {
                val v = ready(tamil) ?: return@withLock null
                val job = currentCoroutineContext()[Job]
                v.speak(text, if (tamil) "female" else "grace", 1f) { job?.isActive == false }.takeIf { it.isNotEmpty() }?.let { Wave(it, v.rate) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { drop(); null // The phone's own voice takes over; what was to be said is not logged.
            } finally { rest = scope.launch { delay(120_000); unload() } }
        }
    }

    private fun ready(tamil: Boolean): Voice? {
        voice?.let { if (speaks == tamil) return it }
        drop()
        val pack = models.of(if (tamil) Pack.Kind.VOICE_TA else Pack.Kind.VOICE_EN)?.takeIf { models.has(it.kind) } ?: return null
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        return (if (tamil) TamilVoice(models.folder(pack), threads) else EnglishVoice(models.folder(pack), threads)).also { voice = it; speaks = tamil }
    }

    private fun drop() { voice?.close(); voice = null; speaks = null }

    suspend fun unload() = one.withLock { drop() }
}
