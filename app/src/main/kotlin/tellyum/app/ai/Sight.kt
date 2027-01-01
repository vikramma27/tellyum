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
import tellyum.voice.Finder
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
class Sight(private val c: Context, private val models: Models, private val store: Store, private val foods: StateFlow<Foods>, private val scope: CoroutineScope, private val closer: Closer? = null) {
    @Serializable private class Known(val food: String, val picture: String)
    private val one = Mutex(); private var eyes: Eyes? = null; private var finder: Finder? = null; private var menu: Menu? = null; private var rest: Job? = null; private val fuse = Fuse(c, "eyes")
    val on get() = models.has(Pack.Kind.EYES)

    /** A place on a photo and what is there. */
    class Place(val spot: Finder.Spot, val seen: Seen, /** How strong the colours in its middle are, 0 to 1. */ val colour: Double)
    /** [whole]: what the photo is, taken as one dish. */
    class Table(val places: List<Place>, val whole: Seen)

    suspend fun look(b: Bitmap): Seen = open { stop, usual, known -> name(b, usual, known, stop) }

    /** First where there is food, then for each place what it is. [found]: after each place, everything named so far. */
    suspend fun table(b: Bitmap, /** How many milliseconds the second look may take in all. */ patience: Long = PATIENCE, found: (List<Seen>) -> Unit = {}): Table = open { stop, usual, known ->
        val pack = models.of(Pack.Kind.EYES)!!; val f = min(Finder.SIDE / b.width.toFloat(), Finder.SIDE / b.height.toFloat()); val w = (b.width * f).roundToInt().coerceIn(1, Finder.SIDE); val h = (b.height * f).roundToInt().coerceIn(1, Finder.SIDE)
        val square = IntArray(Finder.SIDE * Finder.SIDE) { Finder.GREY }; small(b, w, h).getPixels(square, (Finder.SIDE - h) / 2 * Finder.SIDE + (Finder.SIDE - w) / 2, Finder.SIDE, 0, 0, w, h)
        val spots = fuse.watch { val e = finder ?: Finder(models.file(pack, "finder.onnx"), Phone.threads).also { finder = it }; e.find(square, w, h, stop) } ?: throw CancellationException()
        val out = ArrayList<Place>(); for (s in spots) { val mx = (s.right - s.left) * RIM; val my = (s.bottom - s.top) * RIM; val x = ((s.left - mx) * b.width).toInt().coerceIn(0, b.width - 1); val y = ((s.top - my) * b.height).toInt().coerceIn(0, b.height - 1)
            val cw = ((s.right + mx) * b.width).toInt().coerceIn(x + 1, b.width) - x; val ch = ((s.bottom + my) * b.height).toInt().coerceIn(y + 1, b.height) - y; if (cw < 12 || ch < 12) continue
            val part = Bitmap.createBitmap(b, x, y, cw, ch); out += Place(s, name(part, usual, known, stop), colour(part)); found(out.map { it.seen }) }
        val whole = name(b, usual, known, stop); if (closer?.on == true) again(b, out, closer, patience, found)
        Table(out, whole) }

    /** The most doubtful places first, as long as patience lasts. */
    private suspend fun again(b: Bitmap, out: MutableList<Place>, closer: Closer, patience: Long, found: (List<Seen>) -> Unit) { val end = System.nanoTime() + patience * 1_000_000
        for (i in out.indices.filter { SecondLook.doubtful(out[it].seen.dishes) }.sortedBy { out[it].seen.dishes[0].second }) { if (System.nanoTime() > end) return; val p = out[i]; val s = p.spot; val mx = (s.right - s.left) * WIDE; val my = (s.bottom - s.top) * WIDE
            val x = ((s.left - mx) * b.width).toInt().coerceIn(0, b.width - 1); val y = ((s.top - my) * b.height).toInt().coerceIn(0, b.height - 1); val w = ((s.right + mx) * b.width).toInt().coerceIn(x + 1, b.width) - x; val h = ((s.bottom + my) * b.height).toInt().coerceIn(y + 1, b.height) - y
            val f = Closer.SIDE / maxOf(w, h).toFloat(); val d = closer.look(small(Bitmap.createBitmap(b, x, y, w, h), (w * f).roundToInt().coerceAtLeast(28), (h * f).roundToInt().coerceAtLeast(28)), p.seen.dishes) ?: return
            out[i] = Place(s, Seen(p.seen.picture, d), p.colour); found(out.map { it.seen }) } }

    /** Loads what is needed, and lets go of it after a while. */
    private suspend fun <T> open(work: suspend (() -> Boolean, Map<String, Double>, List<Pair<String, FloatArray>>) -> T): T {
        rest?.cancel(); models.of(Pack.Kind.EYES)?.takeIf { models.has(it.kind) } ?: throw AssistantError(Trouble.NO_MODEL)
        if (Phone.memory(c).lowMemory) throw AssistantError(Trouble.NO_MEMORY)
        val usual = usual(); val known = known()
        try { return withContext(Dispatchers.Default) { one.withLock { val job = currentCoroutineContext()[Job]; work({ job?.isActive == false }, usual, known) } }
        } catch (e: CancellationException) { throw e } catch (e: AssistantError) { throw e
        } catch (e: Exception) { android.util.Log.e("Sight", "the photo reader stopped", e); withContext(NonCancellable) { one.withLock { drop() } }; throw AssistantError(Trouble.FAILED)
        } finally { rest = scope.launch { delay(30_000); unload() } }
    }

    private fun name(b: Bitmap, usual: Map<String, Double>, known: List<Pair<String, FloatArray>>, stop: () -> Boolean): Seen {
        val pack = models.of(Pack.Kind.EYES)!!; val s = min(b.width, b.height); val middle = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
        val v = fuse.watch { val e = eyes ?: Eyes(models.file(pack, "eyes.onnx"), Phone.threads).also { eyes = it }; e.see(listOf(pixels(b), pixels(middle)), stop) } ?: throw CancellationException()
        val near = HashMap<String, Double>(); for ((id, p) in known) { val like = v.indices.sumOf { (v[it] * p[it]).toDouble() }; near[id] = maxOf(near[id] ?: 0.0, LEARNT * ((like - ALIKE) / (1 - ALIKE)).coerceIn(0.0, 1.0)) }
        val m = menu ?: c.assets.open("menu.bin").use { Menu(it) }.also { menu = it }; val f = foods.value
        return Seen(v, m.read(v) { (usual[it] ?: 0.0) + (near[it] ?: 0.0) }.mapNotNull { (id, x) -> f[id]?.let { it to x } })
    }

    /** The middle value of the saturation of the middle of a picture: white rice is far below .7, orange rice above .8. */
    private fun colour(b: Bitmap): Double { val t = small(b, 40, 40); val p = IntArray(24 * 24); t.getPixels(p, 0, 24, 8, 8, 24, 24); return p.map { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val l = c and 255; val m = maxOf(r, g, l); if (m == 0) 0.0 else (m - minOf(r, g, l)) / m.toDouble() }.sorted()[p.size / 2] }

    /** Halving first keeps thin things like idiyappam from turning into noise. */
    private fun small(b: Bitmap, w: Int, h: Int): Bitmap { var x = b; while (x.width >= 2 * w && x.height >= 2 * h) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true); return Bitmap.createScaledBitmap(x, w, h, true) }
    private fun pixels(b: Bitmap): IntArray = IntArray(Eyes.SIDE * Eyes.SIDE).also { small(b, Eyes.SIDE, Eyes.SIDE).getPixels(it, 0, Eyes.SIDE, 0, 0, Eyes.SIDE, Eyes.SIDE) }

    /** Dishes of the last month and of today's plan are somewhat likelier than all others. */
    private suspend fun usual(): Map<String, Double> { val t = today(); val out = HashMap<String, Double>(); val eaten = withContext(Dispatchers.IO) { store.list(t - 30, t, "meal") }.flatMap { (it.body as Meal).items }.mapNotNull { it.foodId }.groupingBy { it }.eachCount(); eaten.forEach { (id, k) -> out[id] = min(MOST, HABIT * ln(1.0 + k)) }
        val plan = Plans.on(store.diets.value, t)?.second?.on(t).orEmpty().flatMap { it.meals }.flatMap { it.parts }.flatMap { it.options }.mapNotNull { it.foodId }.toSet(); plan.forEach { out[it] = min(MOST, (out[it] ?: 0.0) + PLANNED) }; return out }

    private suspend fun known(): List<Pair<String, FloatArray>> = withContext(Dispatchers.IO) { runCatching { json.decodeFromString<List<Known>>(store.get(KEY) ?: "[]").map { k -> val b = Base64.getDecoder().decode(k.picture); k.food to Eyes.unit(FloatArray(b.size) { b[it].toFloat() }) } }.getOrDefault(emptyList()) }

    /** The person said what it is: next time a photo like this one is read better. Only its numbers are kept, on this phone, not the photo. */
    suspend fun learn(answers: List<Pair<Seen, String>>) { if (answers.isEmpty()) return; withContext(Dispatchers.IO) { val new = answers.map { (s, dish) -> val most = s.picture.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6f); Known(dish, Base64.getEncoder().encodeToString(ByteArray(s.picture.size) { (s.picture[it] / most * 127).roundToInt().toByte() })) }; val l = runCatching { json.decodeFromString<List<Known>>(store.get(KEY) ?: "[]") }.getOrDefault(emptyList()); store.set(KEY, json.encodeToString((l + new).takeLast(MEMORY))) } }

    private fun drop() { eyes?.close(); eyes = null; finder?.close(); finder = null; menu = null }
    suspend fun unload() = one.withLock { drop() }

    private companion object { const val KEY = "looks"; const val MEMORY = 300; const val HABIT = 0.35; const val PLANNED = 0.7; const val MOST = 1.2; const val LEARNT = 4.0; const val ALIKE = 0.8; /** A little of what lies around each food helps to name it. */ const val RIM = 0.06f; /** The second look sees more of it. */ const val WIDE = 0.15f; const val PATIENCE = 25_000L }
}
