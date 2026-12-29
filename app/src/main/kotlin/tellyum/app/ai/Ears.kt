package tellyum.app.ai

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tellyum.core.Foods
import tellyum.core.Talk
import tellyum.runtime.AssistantError
import tellyum.runtime.Fuse
import tellyum.runtime.Phone
import tellyum.runtime.SpeechToText
import tellyum.runtime.Trouble
import tellyum.runtime.WhisperEars
import tellyum.voice.TamilEars
import java.io.File

/** Hears English with one model and Tamil with another. The Tamil one knows the words of the food list, a person's own foods too. */
class Ears(private val c: Context, private val foods: () -> Foods) : SpeechToText {
    private val english = WhisperEars(c); private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default); private val one = Mutex()
    private var tamil: TamilEars? = null; private var talk: Talk? = null; private var knows: Foods? = null; private var rest: Job? = null; private val fuse = Fuse(c, "ears-ta")

    override suspend fun hear(model: File, vad: File?, pcm: FloatArray, language: String, hint: String): String {
        if (language != "ta") return english.hear(model, vad, pcm, language, hint)
        rest?.cancel(); english.unload()
        try { return withContext(Dispatchers.Default) { one.withLock {
            if (!model.exists()) throw AssistantError(Trouble.NO_MODEL); if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY)
            val job = currentCoroutineContext()[Job]; val f = foods()
            fuse.watch {
                val t = talk?.takeIf { knows === f } ?: Talk(Talk::class.java.getResourceAsStream("/talk-ta.txt")!!.use { it.readBytes().decodeToString() }, f).also { talk = it; knows = f }
                val ears = tamil ?: TamilEars(model.parentFile!!, Phone.threads).also { tamil = it }
                ears.hear(pcm, t::gain, t::hope) { job?.isActive == false }?.let { l -> t.pick(l.map { it.text to it.score }) } ?: throw CancellationException()
            }
        } } } catch (e: CancellationException) { throw e } catch (e: AssistantError) { throw e
        } catch (e: Exception) { drop(); throw AssistantError(Trouble.FAILED) // What was said is not logged.
        } finally { rest = scope.launch { delay(30_000); one.withLock { drop() } } }
    }
    private fun drop() { tamil?.close(); tamil = null; talk = null; knows = null }
    override suspend fun unload() { english.unload(); one.withLock { withContext(NonCancellable) { drop() } } }
}
