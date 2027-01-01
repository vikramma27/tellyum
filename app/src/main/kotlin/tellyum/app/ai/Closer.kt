package tellyum.app.ai

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import tellyum.core.*
import tellyum.runtime.*

/** The optional second look at a food the recogniser is unsure about: see [SecondLook]. Whatever goes wrong here, the first look stands. */
class Closer(private val models: Models, private val mind: LlamaAssistant) {
    val on get() = models.has(Pack.Kind.CLOSER)
    /** Null: it could not look, and trying again for this photo makes no sense. */
    suspend fun look(part: Bitmap, d: List<Pair<Food, Double>>): List<Pair<Food, Double>>? {
        val p = models.of(Pack.Kind.CLOSER)?.takeIf { models.has(it.kind) } ?: return null; val names = d.take(SecondLook.MOST).map { it.first.name(false) }; val o = SecondLook.orders(names)
        return try { SecondLook.join(d, o, mind.weigh(ModelFiles(p.id, models.file(p, "text.gguf"), models.file(p, "eyes.gguf"), context = 1024, memory = 700_000_000), part, o.map { SecondLook.question(names, it) }, names.size))
        } catch (e: CancellationException) { throw e } catch (e: AssistantError) { null }
    }
    suspend fun unload() = mind.unload(); fun wake() = mind.wake()
    companion object { /** The longer side of what it is shown, as in the measurement. */ const val SIDE = 448 }
}
