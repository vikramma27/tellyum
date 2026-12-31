package tellyum.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tellyum.app.ai.*
import tellyum.app.data.*
import tellyum.core.*
import tellyum.runtime.*

/** Everything the app is made of, put together by hand in one place. */
class App : Application() {
    /** Something could not be written, most likely because the phone is full. The screens say so. */ val unsaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e -> if (e is android.database.sqlite.SQLiteException) unsaved.tryEmit(Unit) else Thread.currentThread().let { t -> (t.uncaughtExceptionHandler ?: Thread.getDefaultUncaughtExceptionHandler())?.uncaughtException(t, e) } })
    val store by lazy { Store(this, scope) }; val models by lazy { Models(this, store, scope) }; val brain: MultimodalAssistant by lazy { LlamaAssistant(this) }; val ears: SpeechToText by lazy { Ears(this, models) { foods.value } }
    val online by lazy { Online(this, store, scope) }; val foods = MutableStateFlow(Foods(emptyList())); val companion by lazy { Companion(store, models, brain, foods, scope) }; val speaker by lazy { Speaker(this, models, store, scope) }; val photos by lazy { Photos(this) }; val shelf by lazy { PacketList(this) }; val sight by lazy { Sight(this, models, store, foods, scope) }; val plates by lazy { Plates(sight, foods) }; val desk by lazy { PlanDesk(this, foods, scope) }; val bend by lazy { Bending(this) }
    val steps by lazy { StepCounter(this) }; val updates by lazy { Updater(this) }
    /** True once the database is open and the food list is read. */ val started = MutableStateFlow(false)
    /** A picture on its way to the page that looks at it. */ var shot: android.net.Uri? = null
    /** A barcode that was on the last photo of food. */ @Volatile var packetSeen: String? = null; /** How each item of the last photo looked; what the person logs for it is learnt. */ var toLearn: Map<String, Seen> = emptyMap()
    /** The recipe being written. */ val recipeDraft = tellyum.app.ui.RecipeDraft()
    /** The diet plan that was read and waits for a yes. */ var planDraft by androidx.compose.runtime.mutableStateOf<DietPlan?>(null); /** Which of several whole days was taken, and when. */ var dietOption by androidx.compose.runtime.mutableStateOf(0 to 0)
    /** The leaf unrolls once a day. */ var leafSeen = 0
    override fun onCreate() { super.onCreate(); updates.start(); scope.launch { start() } }
    suspend fun start() {
        if (!store.open()) return
        val list = withContext(Dispatchers.IO) { Foods.read(Foods::class.java.getResourceAsStream("/foods.json")!!.use { it.readBytes().decodeToString() }).with(lazy { shelf() }) }; foods.value = list
        val p = withContext(Dispatchers.IO) { store.one(PREFS)?.body as? Prefs }; tamil = p?.tamil ?: withContext(Dispatchers.IO) { (store.get("lang") ?: resources.configuration.locales[0].language.also { store.set("lang", it) }) == "ta" }; store.warm()
        scope.launch { combine(store.ownFoods, store.recipes, store.memories) { o, r, m -> (o.map { it.second.food } + r.map { (id, x) -> asFood(id, x) }) to m.map { it.second }.filter { it.kind == MemoryKind.CORRECTION && it.foodId == null && it.toFoodId != null }.associate { it.text to it.toFoodId!! } }.distinctUntilChanged().collect { (own, called) -> foods.value = withContext(Dispatchers.IO) { list.with(own, called) } } }
        scope.launch { store.prefs.drop(1).collect { tamil = it.tamil } }
        startParts(this); models.start(); online.start(); online.follow(); started.value = true
        scope.launch(Dispatchers.IO) { store.dropCopy(); store.scrub(); val used = store.photoInUse(); photos.tidy(used); desk.tidy(store.diets.value.mapNotNull { it.second.file }.toSet()) }
    }
    /** The big list stays in the package and is read in place. Without it the app still knows its own foods. */
    private fun shelf(): Catalogue? = runCatching { assets.openFd("catalogue.tfc").let { Catalogue(java.io.FileInputStream(it.fileDescriptor).channel, it.startOffset, it) } }.getOrNull()
    /** A recipe can be found and logged like any food. */
    private fun asFood(id: String, r: Recipe): Food { val g = (r.yieldGrams ?: r.items.sumOf { it.grams }) / r.servings.coerceAtLeast(0.1); return Food("recipe:$id", r.name, look = r.look, n = Kitchen.per100(r), units = listOf(Portion("serving", g)), def = Portion("serving", 1.0), src = "recipe", conf = "calculated") }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_BACKGROUND) scope.launch { brain.unload(); ears.unload(); speaker.unload(); sight.unload() } }
}
