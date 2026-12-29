package tellyum.app.ai

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import tellyum.app.data.Store
import tellyum.app.today
import tellyum.core.*
import tellyum.runtime.AssistantError
import tellyum.runtime.Fuse
import tellyum.runtime.Phone
import tellyum.runtime.Trouble
import tellyum.voice.Eyes
import tellyum.voice.Menu
import java.util.Base64
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/** What a picture may show, likeliest first, each with a chance between 0 and 1. [picture]: its numbers, to learn from the answer. */
class Seen(val picture: FloatArray, val dishes: List<Pair<Food, Double>>) {
    /** Sure enough to be chosen already; the person still says yes. */ val sure get() = (dishes.firstOrNull()?.second ?: 0.0) >= SURE
    companion object { const val SURE = 0.7; const val SHOWN = 6 }
}

/** Recognises dishes in photos, on the phone. It knows what this person often eats, what the diet plan has for today, and which dishes they named on earlier photos. */
class Sight(private val c: Context, private val models: Models, private val store: Store, private val foods: StateFlow<Foods>, private val scope: CoroutineScope) {
    @Serializable private class Known(val food: String, val picture: String)
    private val one = Mutex(); private var eyes: Eyes? = null; private var menu: Menu? = null; private var rest: Job? = null; private val fuse = Fuse(c, "eyes")
    val on get() = models.has(Pack.Kind.EYES)

    suspend fun look(b: Bitmap): Seen {
        rest?.cancel(); val pack = models.of(Pack.Kind.EYES)?.takeIf { models.has(it.kind) } ?: throw AssistantError(Trouble.NO_MODEL)
        if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY)
        val usual = usual(); val known = known()
        try { return withContext(Dispatchers.Default) { one.withLock {
            val job = currentCoroutineContext()[Job]; val s = min(b.width, b.height); val middle = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
            val v = fuse.watch { val e = eyes ?: Eyes(models.file(pack, "eyes.onnx"), Phone.threads).also { eyes = it }; e.see(listOf(pixels(b), pixels(middle))) { job?.isActive == false } } ?: throw CancellationException()
            val near = HashMap<String, Double>(); for ((id, p) in known) { val like = v.indices.sumOf { (v[it] * p[it]).toDouble() }; near[id] = maxOf(near[id] ?: 0.0, LEARNT * ((like - ALIKE) / (1 - ALIKE)).coerceIn(0.0, 1.0)) }
            val m = menu ?: c.assets.open("menu.bin").use { Menu(it) }.also { menu = it }; val f = foods.value
            Seen(v, m.read(v) { (usual[it] ?: 0.0) + (near[it] ?: 0.0) }.mapNotNull { (id, x) -> f[id]?.let { it to x } })
        } } } catch (e: CancellationException) { throw e } catch (e: AssistantError) { throw e
        } catch (e: Exception) { withContext(NonCancellable) { one.withLock { drop() } }; throw AssistantError(Trouble.FAILED)
        } finally { rest = scope.launch { delay(30_000); unload() } }
    }

    /** Halving first keeps thin things like idiyappam from turning into noise. */
    private fun pixels(b: Bitmap): IntArray { var x = b; while (x.width >= 2 * Eyes.SIDE && x.height >= 2 * Eyes.SIDE) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true); x = Bitmap.createScaledBitmap(x, Eyes.SIDE, Eyes.SIDE, true); return IntArray(Eyes.SIDE * Eyes.SIDE).also { x.getPixels(it, 0, Eyes.SIDE, 0, 0, Eyes.SIDE, Eyes.SIDE) } }

    /** Dishes of the last month and of today's plan are somewhat likelier than all others. */
    private suspend fun usual(): Map<String, Double> { val t = today(); val out = HashMap<String, Double>(); val eaten = withContext(Dispatchers.IO) { store.list(t - 30, t, "meal") }.flatMap { (it.body as Meal).items }.mapNotNull { it.foodId }.groupingBy { it }.eachCount(); eaten.forEach { (id, k) -> out[id] = min(MOST, HABIT * ln(1.0 + k)) }
        val plan = Plans.on(store.diets.value, t)?.second?.on(t).orEmpty().flatMap { it.meals }.flatMap { it.parts }.flatMap { it.options }.mapNotNull { it.foodId }.toSet(); plan.forEach { out[it] = min(MOST, (out[it] ?: 0.0) + PLANNED) }; return out }

    private suspend fun known(): List<Pair<String, FloatArray>> = withContext(Dispatchers.IO) { runCatching { json.decodeFromString<List<Known>>(store.get(KEY) ?: "[]").map { k -> val b = Base64.getDecoder().decode(k.picture); k.food to Eyes.unit(FloatArray(b.size) { b[it].toFloat() }) } }.getOrDefault(emptyList()) }

    /** The person said what it is: next time a photo like this one is read better. Only its numbers are kept, on this phone, not the photo. */
    suspend fun learn(s: Seen, dish: String) = withContext(Dispatchers.IO) { val most = s.picture.maxOf { kotlin.math.abs(it) }; val k = Known(dish, Base64.getEncoder().encodeToString(ByteArray(s.picture.size) { (s.picture[it] / most * 127).roundToInt().toByte() })); val l = runCatching { json.decodeFromString<List<Known>>(store.get(KEY) ?: "[]") }.getOrDefault(emptyList()); store.set(KEY, json.encodeToString((l + k).takeLast(150))) }

    private fun drop() { eyes?.close(); eyes = null; menu = null }
    suspend fun unload() = one.withLock { drop() }

    private companion object { const val KEY = "pictures"; const val HABIT = 0.35; const val PLANNED = 0.7; const val MOST = 1.2; const val LEARNT = 4.0; const val ALIKE = 0.8 }
}
