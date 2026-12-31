package tellyum.app.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tellyum.core.*
import tellyum.core.Target

/** Everything a person owns. The phone's own database is the only place the app works with; the online copy follows later. */
class Store(private val c: Context, private val scope: CoroutineScope, private val name: String = "tellyum.db", private val clock: () -> Long = System::currentTimeMillis) : Shelf {
    /** Set when the database cannot be opened. The old file stays untouched. */
    val broken = MutableStateFlow(false)
    private val db: Db by lazy { Room.databaseBuilder(c, Db::class.java, name).openHelperFactory(Careful { broken.value = true }).build() }
    /** Only for tests: how large the file may grow; null lifts the limit. */ @androidx.annotation.VisibleForTesting fun limit(bytes: Long?) { db.runInTransaction(Runnable { db.openHelper.writableDatabase.setMaximumSize(bytes ?: (1L shl 40)) }) }
    val dao: Records get() = db.records()
    val device: String by lazy { get("device") ?: newId().also { set("device", it) } }

    fun get(k: String) = dao.get(k);
        fun set(k: String, v: String?) = if (v == null) dao.unset(k) else dao.set(Kv(k, v));
        fun watch(k: String) = dao.watch(k)
    suspend fun open(): Boolean = withContext(Dispatchers.IO) { runCatching { device; dao.count(); dao.forget(clock() - 30L * 86_400_000) }.onFailure { broken.value = true }.isSuccess && !broken.value }
    /** Puts the unreadable file aside and begins with an empty one; a backup or the online copy can then be brought in. */
    fun setAside() { runCatching { db.close() }; val t = clock(); listOf("", "-wal", "-shm").forEach { s -> val f = c.getDatabasePath("$name$s"); if (f.exists()) f.renameTo(c.getDatabasePath("old-$t-$name$s")) } }

    private fun copy(end: String = "") = c.getDatabasePath("kept-$name$end")
    /** The diary as it is now, put beside it before a new version comes. The write lock keeps the file and its journal together while they are copied. */
    fun keepCopy() { if (broken.value) return; val f = c.getDatabasePath(name); if (f.parentFile!!.usableSpace < f.length() * 3 + 50_000_000) return; dropCopy(0); try { db.runInTransaction { for (e in listOf("-wal", "")) c.getDatabasePath(name + e).takeIf { it.exists() }?.copyTo(copy(e), true) } } catch (e: Exception) { dropCopy(0); throw e } }
    /** When the copy was made, or null. */ fun copied(): Long? = copy().takeIf { it.exists() }?.lastModified()
    fun dropCopy(after: Long = 7 * 86_400_000L) { val t = copied(); if (after <= 0L || (t != null && clock() - t > after)) listOf("", "-wal", "-shm").forEach { copy(it).delete() } }
    /** The damaged file goes aside and the copy takes its place. The app has to start again. */
    fun bringCopyBack(): Boolean { if (copied() == null) return false; setAside(); return listOf("-wal", "").all { e -> !copy(e).exists() || copy(e).renameTo(c.getDatabasePath(name + e)) } }

    // ---------- writing: the record and its place in the queue are one step
    private fun type(b: Body) = when (b) { is Meal -> "meal"; is Water -> "water"; is Weight -> "weight"; is Activity -> "activity"; is Profile -> "profile"; is Target -> "target"; is OwnFood -> "food"; is Recipe -> "recipe"; is Plan -> "plan"; is Grocery -> "grocery"; is Memory -> "memory"; is Message -> "message"; is Prefs -> "prefs"; is DietPlan -> "diet"; is PlanFate -> "fate"; is Pill -> "pill"; is Dose -> "dose"; is Steps -> "steps" }
    private fun row(r: Record, version: Long, dirty: Boolean) = Row(r.id, type(r.body), r.body.day, r.deleted, r.updated, version, dirty, json.encodeToString(Record.serializer(), r))
    fun record(r: Row): Record? = runCatching { json.decodeFromString(Record.serializer(), r.body) }.getOrNull()
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1); /** Something wants to be synced. */ val changed: SharedFlow<Unit> = changes

    suspend fun put(body: Body, id: String = newId()): String = withContext(Dispatchers.IO) { db.runInTransaction { write(id) { body } }; changes.tryEmit(Unit); id }
    suspend fun putAll(l: List<Pair<String, Body>>) = withContext(Dispatchers.IO) { db.runInTransaction { l.forEach { (id, b) -> write(id) { b } } }; changes.tryEmit(Unit); Unit }
    /** Writes [v] and [l] only while there is something under [k]. False: all data were deleted in the meantime, and nothing may bring any of it back. */
    suspend fun goOn(k: String, v: String, l: List<Pair<String, Body>> = emptyList()): Boolean = withContext(Dispatchers.IO) { var there = false; db.runInTransaction { there = dao.get(k) != null; if (there) { dao.set(Kv(k, v)); l.forEach { (id, b) -> write(id) { b } } } }; if (there && l.isNotEmpty()) changes.tryEmit(Unit); there }
    private fun write(id: String, deleted: Boolean = false, f: (Body?) -> Body?) { val o = dao.find(id); val old = o?.let(::record); val b = f(old?.body) ?: return; val t = maxOf(clock(), (old?.updated ?: 0) + 1); dao.put(row(Record(id, b, old?.created ?: t, t, device, deleted), o?.version ?: 0, true)) }
    suspend fun delete(id: String) = withContext(Dispatchers.IO) { db.runInTransaction { write(id, true) { b -> if (b is Message) b.copy(text = "", photo = null, recordIds = emptyList()) else b } }; changes.tryEmit(Unit); scope.launch { delay(UNDO + 1000); scrub() }; Unit }
    /** Once a removal can no longer be undone, only the fact that something was removed stays, for the other phones. */
    suspend fun scrub() = withContext(Dispatchers.IO) { var n = 0; db.runInTransaction { for (r in dao.removed(clock() - UNDO)) { dao.dropLost(r.id); val x = record(r) ?: continue; val e = x.body.emptied(); if (x.body != e) { dao.put(row(x.copy(body = e), r.version, r.dirty || r.version > 0)); n++ } } }; if (n > 0) changes.tryEmit(Unit) }
    /** Undo of [delete]. Not for conversations: their words are really gone. */
    suspend fun revive(id: String) = withContext(Dispatchers.IO) { db.runInTransaction { write(id) { it } }; changes.tryEmit(Unit); Unit }
    suspend fun one(id: String, any: Boolean = false): Record? = withContext(Dispatchers.IO) { dao.find(id)?.let(::record)?.takeIf { any || !it.deleted } }

    // ---------- reading
    inline fun <reified T : Body> all(type: String): Flow<List<Pair<String, T>>> = dao.flow(type).map { l -> l.mapNotNull { r -> record(r)?.let { x -> (x.body as? T)?.let { x.id to it } } } }.flowOn(Dispatchers.IO)
    fun days(from: Int, to: Int, types: List<String> = listOf("meal", "water", "weight", "activity")): Flow<List<Record>> = dao.flow(types, from, to).map { l -> l.mapNotNull(::record) }.flowOn(Dispatchers.IO)
    suspend fun list(from: Int, to: Int, vararg types: String): List<Record> = withContext(Dispatchers.IO) { dao.between(types.toList(), from, to).mapNotNull(::record) }
    fun messages(n: Int = 200) = dao.messages(n).map { l -> l.mapNotNull(::record).mapNotNull { r -> (r.body as? Message)?.let { r.id to it } }.sortedBy { it.second.time } }.flowOn(Dispatchers.IO)

    private val loading = java.util.Collections.synchronizedList(ArrayList<CompletableDeferred<Unit>>())
    private fun <T> keep(f: Flow<T>, first: T): StateFlow<T> { val d = CompletableDeferred<Unit>(); loading += d; val s = MutableStateFlow(first); scope.launch { f.catch { broken.value = true; d.complete(Unit) }.collect { s.value = it; d.complete(Unit) } }; return s }
    /** Returns once everything below holds what is really in the database, so that no page can mistake "not read yet" for "empty". */
    suspend fun warm() { listOf(profile, prefs, targets, ownFoods, recipes, memories, weights, grocery, diets, pills, fates); loading.toList().awaitAll() }
    val profile by lazy { keep(all<Profile>("profile").map { it.firstOrNull()?.second ?: Profile() }, Profile()) }
    val prefs by lazy { keep(combine(all<Prefs>("prefs"), watch("lang")) { l, g -> l.firstOrNull()?.second ?: Prefs(tamil = g == "ta") }, Prefs()) }
    val targets by lazy { keep(all<Target>("target").map { l -> l.map { it.second }.sortedBy { it.day } }, emptyList()) }
    val ownFoods by lazy { keep(all<OwnFood>("food"), emptyList()) }
    val recipes by lazy { keep(all<Recipe>("recipe"), emptyList()) }
    val memories by lazy { keep(all<Memory>("memory"), emptyList()) }
    val weights by lazy { keep(all<Weight>("weight").map { l -> l.sortedBy { it.second.time } }, emptyList()) }
    val grocery by lazy { keep(all<Grocery>("grocery"), emptyList()) }
    /** Every diet plan there ever was, the oldest first. */ val diets by lazy { keep(all<DietPlan>("diet").map { l -> l.sortedBy { it.second.day } }, emptyList()) }
    val pills by lazy { keep(all<Pill>("pill"), emptyList()) }
    /** Meals of the diet plan that were skipped, moved or changed. */ val fates by lazy { keep(all<PlanFate>("fate"), emptyList()) }
    fun targetOn(day: Int) = targets.value.lastOrNull { it.day <= day } ?: targets.value.firstOrNull()

    // ---------- for sync
    override fun waiting(limit: Int) = dao.waiting(limit, prefs.value.chatsInBackup).mapNotNull { r -> record(r)?.let { Local(it, r.version, true) } }
    override fun find(id: String) = dao.find(id)?.let { r -> record(r)?.let { Local(it, r.version, r.dirty) } }
    override fun take(r: Record, version: Long) = dao.put(row(r, version, false))
    override fun base(id: String, version: Long) { db.runInTransaction { dao.find(id)?.let { dao.put(Row(it.id, it.type, it.day, it.deleted, it.updated, version, true, it.body)) } } }
    override fun sent(id: String, updated: Long, version: Long) { db.runInTransaction { dao.find(id)?.let { dao.put(Row(it.id, it.type, it.day, it.deleted, it.updated, version, it.updated != updated, it.body)) } } }
    override fun lost(r: Record) = dao.lose(Lost(recordId = r.id, at = clock(), body = json.encodeToString(Record.serializer(), r)))
    override var mark: String? get() = get("mark"); set(v) = set("mark", v)
    /** Another account: everything here has to be sent anew. */
    fun startOver() { db.runInTransaction { dao.startOver(); set("mark", null) } }
    suspend fun everything(withChats: Boolean) = withContext(Dispatchers.IO) { dao.everything().mapNotNull(::record).map { if (it.deleted) it.copy(body = it.body.emptied()) else it }.filter { withChats || it.body !is Message } }
    /** Brings in the records of a backup; whatever is newer here stays. */
    suspend fun bring(l: List<Record>): Int = withContext(Dispatchers.IO) { var n = 0; db.runInTransaction { n = Backup.merge(l, clock(), { dao.find(it)?.let(::record) }) { r -> dao.put(row(r, dao.find(r.id)?.version ?: 0, true)) } }; changes.tryEmit(Unit); n }
    /** Photos that still belong to something: to a meal, to one removed less than a day ago, or to the loser of a conflict. */
    fun photoInUse(): (String) -> Boolean { val t = clock() - 86_400_000; val l = dao.photos(t); return { n -> l.any { n in it } } }
    suspend fun clear() = withContext(Dispatchers.IO) { db.runInTransaction { dao.clear(); dao.clearLost(); set("mark", null); /** What was learnt from photos. */ set("looks", null); /** A recipe being told. */ set("pot", null); /** What the step counter still had in hand. */ set("steps", null) }; c.getDatabasePath(name).parentFile?.listFiles()?.filter { it.name.startsWith("old-") || it.name.startsWith("kept-") }?.forEach { it.delete() }; Unit }
    private companion object { const val UNDO = 60_000L }
}
