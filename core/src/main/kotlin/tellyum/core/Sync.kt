package tellyum.core

/** What the phone remembers about a record besides its contents. [version] is the last one seen online, 0 for none. */
class Local(val record: Record, val version: Long, val dirty: Boolean)
class Sealed(val id: String, val version: Long, val key: String, val data: ByteArray, val time: String)

/** The phone's own storage, as far as sync needs it. Every call must be complete when it returns. */
interface Shelf {
    fun waiting(limit: Int): List<Local>
    fun find(id: String): Local?
    /** Takes over a record from outside; it is not waiting afterwards. */ fun take(r: Record, version: Long)
    /** Only the version changes; the own, newer contents stay and wait to be sent. */ fun base(id: String, version: Long)
    /** Sent. If the record was changed meanwhile ([updated] differs), it goes on waiting. */ fun sent(id: String, updated: Long, version: Long)
    /** Keeps the version that lost. */ fun lost(r: Record)
    var mark: String?
}
/** The online side. It never sees anything but sealed records. */
interface Remote {
    /** Records changed since [mark], oldest first, and the mark for the next call. */
    fun since(mark: String?, limit: Int): Pair<List<Sealed>, String?>
    /** False if somebody else was faster: the version online is not [expected] any more. */
    fun put(id: String, expected: Long, key: String, data: ByteArray): Boolean
    fun get(id: String): Sealed?
}

/** Something online was sealed with a key this phone does not have: another phone made new words. Nothing may be overwritten until they are typed here. */
class UnknownKey : Exception()

/** [newest]: this phone surely has the newest key ring, so a record it cannot open is damaged for everybody. */
class Sync(private val shelf: Shelf, private val remote: Remote, private val uid: String, private val ring: Ring, private val now: () -> Long = System::currentTimeMillis, private val newest: Boolean = false) {
    class Outcome(var sent: Int = 0, var got: Int = 0, var conflicts: Int = 0, val damaged: MutableList<String> = ArrayList())

    fun run(progress: (Outcome) -> Unit = {}): Outcome {
        val o = Outcome(); pull(o, progress)
        while (true) {
            val w = shelf.waiting(100); if (w.isEmpty()) break; var moved = false
            for (l in w) { if (push(l, o)) moved = true; progress(o) }
            if (!moved) break
        }
        return o
    }

    private fun pull(o: Outcome, progress: (Outcome) -> Unit) {
        while (true) { val (l, next) = remote.since(shelf.mark, PAGE); for (s in l) merge(s, o); if (next != null) shelf.mark = next; progress(o); if (l.size < PAGE) return }
    }

    private fun merge(s: Sealed, o: Outcome) {
        val mine = shelf.find(s.id); if (mine != null && s.version <= mine.version) return
        val got = try { Seal.open(ring, uid, s.id, s.version, s.key, s.data).also { if (!it.sane()) throw Broken("contents") } } catch (e: Broken) { if (!newest && ring[s.key] == null) throw UnknownKey(); o.damaged += s.id; return }
        // A phone whose clock runs ahead must not win for ever.
        val r = if (got.updated > now() + AHEAD) got.copy(updated = now()) else got
        if (mine == null || !mine.dirty) { shelf.take(r, s.version); o.got++; return }
        if (mine.record.copy(updated = 0, device = "") == r.copy(updated = 0, device = "")) { shelf.take(r, s.version); return }
        o.conflicts++
        if (wins(r, mine.record)) { shelf.lost(mine.record); shelf.take(r, s.version); o.got++ } else { shelf.lost(r); shelf.base(s.id, s.version) }
    }

    private fun push(first: Local, o: Outcome): Boolean {
        var l = first
        repeat(4) {
            if (!l.dirty) return true; val v = l.version + 1; val (k, c) = Seal.record(ring, uid, l.record, v)
            if (remote.put(l.record.id, l.version, k, c)) { shelf.sent(l.record.id, l.record.updated, v); o.sent++; return true }
            val s = remote.get(l.record.id) ?: return false; val before = o.damaged.size; merge(s, o)
            // The copy online cannot be read by anybody. The good one from this phone replaces it.
            if (o.damaged.size > before) shelf.base(s.id, s.version)
            l = shelf.find(l.record.id) ?: return true
        }
        return false
    }

    companion object { const val PAGE = 100; const val AHEAD = 10 * 60_000L
        /** All phones decide alike, in whatever order the news reaches them. */
        fun wins(a: Record, b: Record) = if (a.updated != b.updated) a.updated > b.updated else a.device > b.device }
}

/** Everything of a person in one encrypted file, without any account. */
object Backup {
    @kotlinx.serialization.Serializable class Head(val app: String = "tellyum", val format: Int = 1, val made: Long, val records: Int, val photos: Int)
    fun write(out: java.io.OutputStream, password: String, records: List<Record>, photos: List<Pair<String, () -> ByteArray>>, now: Long, rounds: Int = 600_000) {
        val parts = records.chunked(500); Seal.writeFile(out, password, listOf<Pair<String, () -> ByteArray>>("head" to { json.encodeToString(Head.serializer(), Head(made = now, records = records.size, photos = photos.size)).toByteArray() }) + parts.mapIndexed { i, p -> "records/$i" to { json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Record.serializer()), p).toByteArray() } } + photos.map { (n, g) -> "photo/$n" to g }, rounds)
    }
    class Contents(val head: Head, val records: List<Record>)
    /** Reads the whole file before anything is changed. [photo] gets the pictures as they come, with safe names only. */
    fun read(input: java.io.InputStream, password: String, photo: (String, ByteArray) -> Unit = { _, _ -> }): Contents {
        var head: Head? = null; val l = ArrayList<Record>()
        Seal.readFile(input, password) { name, b -> try { when { name == "head" -> head = json.decodeFromString(Head.serializer(), String(b, Charsets.UTF_8)); name.startsWith("records/") -> l += json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Record.serializer()), String(b, Charsets.UTF_8)); name.startsWith("photo/") -> name.removePrefix("photo/").takeIf { it.matches(Regex("[A-Za-z0-9-]{1,60}\\.(jpg|webp)")) }?.let { photo(it, b) } } } catch (e: IllegalArgumentException) { throw Broken("contents") } }
        val h = head ?: throw Broken("not a backup"); if (h.records != l.size) throw Broken("damaged"); return Contents(h, l.filter { it.sane() })
    }
    /** Puts records in without ever replacing something newer. Returns how many were new or newer. */
    fun merge(records: List<Record>, now: Long = System.currentTimeMillis(), find: (String) -> Record?, put: (Record) -> Unit): Int { var n = 0; for (x in records) { if (!x.sane()) continue; val r = if (x.updated > now + Sync.AHEAD) x.copy(updated = now) else x; val m = find(r.id); if (m == null || Sync.wins(r, m)) { put(r); n++ } }; return n }

    /** A table anybody can open. Readable by anybody, too. */
    fun csv(records: List<Record>): String = buildString {
        append("date,time,kind,meal,name,amount,unit,grams,kcal,protein_g,carbs_g,fat_g,fibre_g,sugar_g,saturated_fat_g,sodium_mg,source,certainty\r\n")
        // A leading sign would make a spreadsheet run the text as a formula.
        fun q(s: String) = "\"" + (if (s.firstOrNull() in setOf('=', '+', '-', '@', '\t')) "'$s" else s).replace("\"", "\"\"") + "\""
        fun line(day: Int, time: Long, kind: String, rest: List<String>) { append(java.time.LocalDate.ofEpochDay(day.toLong())).append(',').append(java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withNano(0)).append(',').append(kind).append(',').append(rest.joinToString(",")).append("\r\n") }
        for (r in records.filter { !it.deleted }.sortedBy { it.body.day ?: 0 }) when (val b = r.body) {
            is Meal -> b.items.forEach { i -> val t = i.total; line(b.day, b.time, "food", listOf(b.type.name.lowercase(), q(i.name), i.amount.toString(), i.unit, "%.1f".format(java.util.Locale.ROOT, i.grams)) + Nutrient.entries.map { n -> if (t.atLeast(n)) "" else "%.1f".format(java.util.Locale.ROOT, t[n]) } + listOf(q(i.source), i.conf)) }
            is Water -> line(b.day, b.time, "water", listOf("", "", b.ml.toString(), "ml")); is Weight -> line(b.day, b.time, "weight", listOf("", "", b.kg.toString(), "kg")); is Activity -> line(b.day, b.time, "activity", listOf("", q(b.name.ifEmpty { b.kind }), b.minutes.toString(), "min", "", (b.kcal ?: "").toString())); else -> {} }
    }
}
