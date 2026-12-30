package tellyum.app.ai

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import tellyum.core.*
import tellyum.runtime.*

/** Finds every food on a photo by itself, on the phone. The seeing model lists and counts, [Sight] knows the South Indian dishes, [Plate] turns both into foods. With only one of the two downloaded it still gives its best answer. */
class Plates(private val models: Models, private val brain: MultimodalAssistant, private val sight: Sight, private val foods: StateFlow<Foods>) {
    /** [others]: for each item, what else it could be. [seen]: to learn from the person's answer, when the plate held one food. */
    class Look(val items: List<MealItem>, val others: Map<String, List<String>>, val unknown: List<String>, val seen: Seen?, /** Offered, not listed: only the second look found them. */ val also: List<MealItem> = emptyList())
    private val files get() = models.of(Pack.Kind.PLATE)?.takeIf { models.has(it.kind) }?.let { ModelFiles(it.id, models.file(it, "text.gguf"), models.file(it, "eyes.gguf"), context = 4096, imageTokens = 1024, memory = 2_000_000_000) }
    val on get() = files != null || sight.on

    /** [found]: the names so far, while the model is still looking. Null: there is no food in it. */
    suspend fun look(b: Bitmap, found: (List<String>) -> Unit = {}): Look? {
        val m = files; var why: AssistantError? = null
        val seen = if (sight.on) try { sight.look(b) } catch (e: AssistantError) { why = e; null } else null
        if (m != null) try { if (sight.on) sight.unload(); brain.load(m); val s = StringBuilder(); val likely = seen?.dishes.orEmpty().map { it.first }
            suspend fun ask(q: String) = brain.generate("", listOf(Turn(true, q)), b, Plate.GRAMMAR, 500, 0f) { s.append(it); found(NAME.findAll(s).map { x -> x.groupValues[1] }.distinctBy { x -> x.lowercase() }.toList()) }.let { raw -> withContext(Dispatchers.Default) { Plate.read(raw, foods.value, likely) } }
            val first = ask(Plate.ASK); val second = try { ask(Plate.AGAIN) } catch (e: AssistantError) { if (first == null) throw e; null }; val r = first ?: second; val also = if (first == null) emptyList() else Plate.also(first, second).map { it.food.item() }
            if (r != null) { val l = r.parts.map { it.food.item() to it.others.map { o -> o.id } }; return Look(l.map { it.first }, l.associate { (i, o) -> i.id to o }, r.unknown, seen.takeIf { l.size == 1 }, also) }
            if (seen == null) return null
        } catch (e: CancellationException) { throw e } catch (e: AssistantError) { why = e }
        val best = seen?.dishes?.firstOrNull()?.first ?: throw why ?: AssistantError(Trouble.NO_MODEL)
        val i = Parser(foods.value).make(best, null, null, .8)?.item() ?: return null; return Look(listOf(i), mapOf(i.id to seen.dishes.drop(1).take(Seen.SHOWN - 1).map { it.first.id }), emptyList(), seen)
    }
    private companion object { val NAME = Regex("\"name\": \"([^\"]+)\"") }
}
