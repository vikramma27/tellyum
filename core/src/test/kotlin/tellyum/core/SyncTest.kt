package tellyum.core

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class Mem(val dev: String) : Shelf {
    val all = LinkedHashMap<String, Local>(); val losers = ArrayList<Record>(); override var mark: String? = null; var clock = 1000L
    fun save(id: String, b: Body, deleted: Boolean = false) { val o = all[id]; all[id] = Local(Record(id, b, clock, clock, dev, deleted), o?.version ?: 0, true) }
    override fun waiting(limit: Int) = all.values.filter { it.dirty }.take(limit);
        override fun find(id: String) = all[id];
        override fun take(r: Record, version: Long) { all[r.id] = Local(r, version, false) }
    override fun base(id: String, version: Long) { all[id] = Local(all[id]!!.record, version, true) }; override fun sent(id: String, updated: Long, version: Long) { val l = all[id]!!; all[id] = Local(l.record, version, l.record.updated != updated) }; override fun lost(r: Record) { losers += r }
    fun view() = all.values.filter { !it.record.deleted }.associate { it.record.id to it.record.body }
}
class FakeCloud : Remote {
    val docs = LinkedHashMap<String, Sealed>(); var n = 0L; var failAfter = Int.MAX_VALUE; var answerLost = false; val seen = ArrayList<ByteArray>()
    private fun tick() { if (failAfter-- <= 0) throw IOException("network") }
    override fun since(mark: String?, limit: Int): Pair<List<Sealed>, String?> { tick(); val l = docs.values.filter { it.time.toLong() > (mark?.toLong() ?: 0) }.sortedBy { it.time.toLong() }.take(limit); return l to (l.lastOrNull()?.time ?: mark) }
    override fun put(id: String, expected: Long, key: String, data: ByteArray): Boolean { tick(); if ((docs[id]?.version ?: 0) != expected) return false; docs[id] = Sealed(id, expected + 1, key, data, (++n).toString()); seen += data; if (answerLost) { answerLost = false; throw IOException("answer lost") }; return true }
    override fun get(id: String) = docs[id]
}

class SyncTest {
    private val ring = Ring.make(); private fun w(ml: Int) = Water(1, 1, ml);
        private val far = { 1_000_000_000L }
    private fun sync(m: Mem, c: Remote, r: Ring = ring) = Sync(m, c, "u", r, far).run()

    @Test fun wordsMatchTheStandard() {
        assertEquals("abandon ".repeat(11) + "about", Phrase.of(ByteArray(16)).joinToString(" ")); assertEquals("zoo ".repeat(11) + "wrong", Phrase.of(ByteArray(16) { -1 }).joinToString(" "))
        assertEquals("legal winner thank year wave sausage worth useful legal winner thank yellow", Phrase.of(ByteArray(16) { 0x7f }).joinToString(" "))
        repeat(200) { val p = Phrase.make(); assertEquals(p, Phrase.of(Phrase.entropy(" " + p.joinToString(", ").uppercase() + "\n")!!)) }; assertNull(Phrase.entropy("abandon ".repeat(12))); assertEquals("hallo", Phrase.stranger("zoo hallo"))
    }
    @Test fun sealsHoldTight() {
        val r = Record("a", w(5), 1, 1, "A"); val (k, c) = Seal.record(ring, "u", r, 3); assertEquals(r, Seal.open(ring, "u", "a", 3, k, c)); assertFalse(String(c, Charsets.ISO_8859_1).contains("water"))
        fun broken(f: () -> Unit) = try { f(); fail("opened") } catch (e: Broken) { }
        broken { Seal.open(ring, "v", "a", 3, k, c) }; broken { Seal.open(ring, "u", "b", 3, k, c) }; broken { Seal.open(ring, "u", "a", 4, k, c) }; broken { Seal.open(Ring.make(), "u", "a", 3, k, c) }; for (i in c.indices) broken { Seal.open(ring, "u", "a", 3, k, c.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }) }
        val p = Phrase.make(); val x = Seal.wrap(ring, p, "u"); assertEquals(ring.newest.key, Seal.unwrap(x, p.joinToString(" "), "u")!!.newest.key); assertNull(Seal.unwrap(x, Phrase.make().joinToString(" "), "u")); assertNull(Seal.unwrap(x, p.joinToString(" "), "v")); assertEquals(r, Seal.open(ring.rotated(), "u", "a", 3, k, c))
    }
    @Test fun twoPhonesAgree() {
        val c = FakeCloud(); val a = Mem("A"); val b = Mem("B"); a.save("1", w(1)); a.save("2", w(2)); sync(a, c); sync(b, c); assertEquals(a.view(), b.view())
        a.clock = 2000; b.clock = 3000; a.save("1", w(10)); b.save("1", w(20)); b.save("2", w(2), deleted = true); sync(a, c); val o = sync(b, c); assertEquals(1, o.conflicts); sync(a, c); assertEquals(mapOf<String, Body>("1" to w(20)), a.view()); assertEquals(a.view(), b.view()); assertEquals("the loser is kept", w(10), b.losers.single().body)
    }
    @Test fun aLostAnswerDoublesNothing() { val c = FakeCloud(); val a = Mem("A"); a.save("1", w(1)); c.answerLost = true; assertThrows(IOException::class.java) { sync(a, c) }; assertTrue(a.all["1"]!!.dirty); val o = sync(a, c); assertEquals(0, o.conflicts); assertFalse(a.all["1"]!!.dirty); assertEquals(1, c.docs.size) }
    @Test fun randomOrdersAndFailuresEndEqual() {
        for (seed in 0L until 150) { val r = java.util.Random(seed); val c = FakeCloud(); val p = listOf(Mem("A"), Mem("B"), Mem("C")); var t = 1000L; val last = HashMap<String, Long>()
            repeat(60) { val m = p[r.nextInt(3)]; when (r.nextInt(4)) { 0, 1 -> { t += r.nextInt(5); m.clock = t; val id = "${r.nextInt(6)}"; m.save(id, w(r.nextInt(1000)), r.nextInt(5) == 0); last[id] = maxOf(t, last[id] ?: 0) }; 2 -> { c.failAfter = r.nextInt(6); runCatching { sync(m, c) }; c.failAfter = Int.MAX_VALUE }; else -> { c.answerLost = r.nextBoolean(); runCatching { sync(m, c) }; c.answerLost = false } } }
            repeat(2) { p.forEach { sync(it, c) } }; assertEquals("$seed", p[0].view(), p[1].view()); assertEquals("$seed", p[1].view(), p[2].view()); assertTrue(p.all { m -> m.all.values.none { it.dirty } }); for ((id, at) in last) assertEquals("$seed: the newest wins", at, p[0].all[id]!!.record.updated) }
    }
    @Test fun damagedOnlineCopyNeverReplacesAGoodOne() { val c = FakeCloud(); val a = Mem("A"); a.save("1", w(1)); sync(a, c); val s = c.docs["1"]!!; c.docs["1"] = Sealed("1", 2, s.key, s.data, "99"); val o = sync(a, c); assertEquals(listOf("1"), o.damaged); assertEquals(w(1), a.view()["1"]); a.clock = 5000; a.save("1", w(7)); sync(a, c); val b = Mem("B"); sync(b, c); assertEquals(w(7), b.view()["1"]) }
    /** A phone with old keys must neither lose nor overwrite what it cannot read. */
    @Test fun newWordsElsewhereStopAnOldPhone() {
        val c = FakeCloud(); val a = Mem("A"); val b = Mem("B"); a.save("1", w(1)); sync(a, c); sync(b, c); val newer = ring.rotated()
        a.clock = 2000; a.save("1", w(10)); sync(a, c, newer); val mark = b.mark; b.clock = 3000; b.save("2", w(5)); assertThrows(UnknownKey::class.java) { sync(b, c) }; assertEquals("it comes back for them later", mark, b.mark)
        b.save("1", w(1)); assertThrows(UnknownKey::class.java) { sync(b, c) }; assertEquals("A's copy is still there", w(10), Seal.open(newer, "u", "1", 2, c.docs["1"]!!.key, c.docs["1"]!!.data).body)
        b.all["1"] = Local(b.all["1"]!!.record.copy(updated = 1500), 1, true); sync(b, c, newer); sync(a, c, newer); assertEquals(w(10), b.view()["1"]); assertEquals(a.view(), b.view()); assertEquals(w(5), a.view()["2"])
    }
    @Test fun aClockAheadDoesNotWinForEver() { val c = FakeCloud(); val a = Mem("A"); a.clock = far() * 5; a.save("1", w(1)); sync(a, c); val b = Mem("B"); sync(b, c); assertEquals(far(), b.all["1"]!!.record.updated) }
    @Test fun changedWhileSending() { val a = Mem("A"); a.save("1", w(1)); val c = object : Remote by FakeCloud() { val real = FakeCloud(); var first = true; override fun since(mark: String?, limit: Int) = real.since(mark, limit);
        override fun get(id: String) = real.get(id);
        override fun put(id: String, expected: Long, key: String, data: ByteArray): Boolean { val r = real.put(id, expected, key, data); if (first) { first = false; a.clock = 2000; a.save("1", w(2)) }; return r } }; sync(a, c); val b = Mem("B"); sync(b, c.real); assertEquals(w(2), b.view()["1"]) }

    /** A file or an account in the wrong hands must not be able to stop the app. */
    @Test fun poisonedRecordsStayOutside() {
        val i = MealItem(name = "x", amount = 1.0, unit = "g", grams = 1.0, per100 = emptyList(), source = "", conf = ""); fun r(b: Body, id: String = "a", t: Long = 1) = Record(id, b, 1, t, "A")
        val bad = listOf(r(Recipe("R", 1.0, listOf(i))), r(Recipe("R", 0.0, emptyList())), r(w(1), "a/b"), r(w(1), "a".repeat(81)), r(w(1), "__x__"), r(Weight(1, 1, Double.POSITIVE_INFINITY)), r(Prefs(reminders = listOf(Reminder("lunch", 99_999)))), r(Meal(1, 1, MealType.LUNCH, emptyList(), photo = "../x.jpg")), r(Meal(Int.MAX_VALUE, 1, MealType.LUNCH, emptyList())))
        for (x in bad) assertFalse("$x", x.sane()); val m = LinkedHashMap<String, Record>(); assertEquals(1, Backup.merge(bad + r(w(5), "good", 7_000_000_000_000), 5_000, { m[it] }) { m[it.id] = it }); assertEquals(5_000, m["good"]!!.updated)
        val c = FakeCloud(); val (k, d) = Seal.record(ring, "u", bad[0], 1); c.docs["a"] = Sealed("a", 1, k, d, "1"); val a = Mem("A"); assertEquals(listOf("a"), sync(a, c).damaged); assertTrue(a.all.isEmpty())
    }
    @Test fun nothingPersonalIsLeftOfARemovedRecord() { val x = Record("a", Memory(MemoryKind.LIKE, "secret", "secret", "secret", state = MemoryState.CONFIRMED), 1, 1, "A", true); val e = x.copy(body = x.body.emptied()); assertFalse("secret" in json.encodeToString(Record.serializer(), e)); assertTrue(e.sane()) }
    /** Every kind of record can be written and read; the brief's whole diary depends on it. */
    @Test fun everyKindOfRecordCanBeKept() {
        val i = MealItem(foodId = "idli", name = "Idli", amount = 3.0, unit = "piece", grams = 120.0, per100 = List(8) { 1.0 }, source = "x", conf = "measured"); val f = Food("own:1", "Bar", n = List(8) { 1.0 }, units = emptyList(), def = Portion("g", 100.0), src = "you", conf = "you")
        val l = listOf(Meal(1, 2, MealType.LUNCH, listOf(i)), w(3), Weight(1, 2, 60.0), Activity(1, 2, "walk", 30), Profile("M"), Target(1, 1900, 60, 260, 60, 28, 2200), OwnFood(f), Recipe("R", 2.0, listOf(i)), Plan(1, MealType.DINNER, listOf(i)), Grocery("Rice"), Memory(MemoryKind.LIKE, "like:idli", "idli", state = MemoryState.CONFIRMED), Message("main", 1, true, "hi"), Prefs(reminders = listOf(Reminder("lunch", 795))), DietPlan(1, 28, "P", kcal = 1500, week = listOf(PlanDay(meals = listOf(PlanMeal(Slot.LUNCH, text = "rice", parts = listOf(PlanPart(listOf(PlanChoice("rice", "rice_cooked", 100.0, "g")))))))), rules = listOf(PlanRule(RuleKind.AVOID, "Pickle"))))
        assertEquals("a new kind belongs into this list", 14, l.map { it.javaClass }.distinct().size)
        for (b in l) { val r = Record("x", b, 1, 2, "A"); assertTrue("$b", r.sane()); assertTrue(b.emptied().javaClass == b.javaClass && r.copy(body = b.emptied()).sane()); assertEquals(r, json.decodeFromString(Record.serializer(), json.encodeToString(Record.serializer(), r))); val (k, c) = Seal.record(ring, "u", r, 1); assertEquals(r, Seal.open(ring, "u", "x", 1, k, c)) }
    }
    @Test fun backupFile() {
        val l = (1..1203).map { Record("$it", w(it), 1, 1, "A") }; val o = ByteArrayOutputStream(); Backup.write(o, "correct horse", l, listOf("p.jpg" to { ByteArray(5) { 7 } }), 5, 1000); val f = o.toByteArray(); var got = 0
        assertEquals(l, Backup.read(ByteArrayInputStream(f), "correct horse") { n, b -> assertEquals("p.jpg", n); got = b.size }.records); assertEquals(5, got)
        fun why(b: ByteArray, p: String) = try { Backup.read(ByteArrayInputStream(b), p); "fine" } catch (e: Broken) { e.message }
        assertEquals("password", why(f, "wrong")); assertEquals("cut off", why(f.copyOf(f.size - 9), "correct horse")); assertEquals("damaged", why(f.copyOf().also { it[f.size - 40] = (it[f.size - 40] + 1).toByte() }, "correct horse")); assertEquals("not a backup", why(ByteArray(100), "x")); assertNotEquals("fine", why(ByteArray(0), "x"))
    }

    // ---------- the real thing: Google's own emulator of sign-in and database, with the rules that will be used
    private fun cloud(): Cloud { val a = System.getenv("FIREBASE_AUTH_EMULATOR_HOST"); val f = System.getenv("FIRESTORE_EMULATOR_HOST"); assumeTrue("no emulator here", !a.isNullOrEmpty() && !f.isNullOrEmpty()); return Cloud("demo-tellyum", "demo", a, f) }
    private fun verify(c: Cloud, s: Session, ac: Accounts) { ac.sendVerification(s); val l = c.call("GET", c.auth.substringBefore("/identitytoolkit") + "/emulator/v1/projects/${c.project}/oobCodes").toString(); val link = Regex("http[^\"]*mode=verifyEmail[^\"]*").findAll(l).last().value.replace("0.0.0.0", "127.0.0.1"); java.net.URI(link).toURL().readText(); assertTrue(ac.checkVerified(s)); ac.renew(s) }
    @Test fun aLostPhoneComesBack() {
        val c = cloud(); val ac = Accounts(c); val mail = "t${System.nanoTime()}@example.com"; val s = ac.signUp(mail, "first-password"); val early = Firestore(c, ac, s)
        assertEquals("nothing before the mail is confirmed", 403, assertThrows(Refused::class.java) { early.putRing(ByteArray(9), null) }.status); verify(c, s, ac)
        val fs = Firestore(c, ac, s); val p = Phrase.make(); assertTrue(fs.putRing(Seal.wrap(ring, p, s.uid), null)); assertFalse("a second phone must not replace the keys", fs.putRing(ByteArray(3), null)); val at = fs.ringAt()!!; assertTrue(fs.putRing(at.first, at.second)); assertFalse("an old look at the keys must not replace newer ones", fs.putRing(ByteArray(3), at.second))
        val a = Mem("A"); repeat(330) { a.save("w$it", w(it)) }; a.save("m", Memory(MemoryKind.LIKE, "like:idli", "idli", state = MemoryState.CONFIRMED)); a.save("gone", w(1), true); fs.join("A", "sealed"); fs.signOut(fs.devices().single()); fs.hello("A", "still sealed"); fs.devices().single().let { assertTrue("a sign of life never undoes a sign-out", it.out); assertEquals("still sealed", it.name) }; fs.join("A", "sealed"); assertFalse(fs.devices().single().out); val o = Sync(a, fs, s.uid, ring).run(); assertEquals(332, o.sent)
        // The phone is gone. A new one knows the mail address, the password and the twelve words.
        val ac2 = Accounts(c); val s2 = ac2.signIn(mail, "first-password"); assertTrue(s2.verified); val f2 = Firestore(c, ac2, s2); assertNull(Seal.unwrap(f2.ring()!!, Phrase.make().joinToString(" "), s2.uid)); val r2 = Seal.unwrap(f2.ring()!!, p.joinToString(" "), s2.uid)!!
        val b = Mem("B"); val o2 = Sync(b, f2, s2.uid, r2).run(); assertEquals(a.view(), b.view()); assertEquals(0, o2.damaged.size); assertTrue(o2.got >= 331)
        // Both change the same thing; both go on.
        a.clock = 5000; b.clock = 6000; a.save("w1", w(111)); b.save("w1", w(222)); Sync(a, fs, s.uid, ring).run(); Sync(b, f2, s2.uid, r2).run(); Sync(a, fs, s.uid, ring).run(); assertEquals(w(222), a.view()["w1"]); assertEquals(a.view(), b.view())
        // What the server has is not readable.
        val raw = c.call("GET", c.db + "/users/${s.uid}/r?pageSize=300", bearer = s.id).toString(); assertFalse(raw.contains("idli") || raw.contains("water"))
        // Somebody else gets nothing, nor does anybody without an account; versions cannot be skipped.
        val e = ac.signUp("e$mail", "another-password"); verify(c, e, ac); assertEquals(403, assertThrows(Refused::class.java) { c.call("GET", c.db + "/users/${s.uid}/r", bearer = e.id) }.status); assertEquals(403, assertThrows(Refused::class.java) { c.call("GET", c.db + "/users/${s.uid}/r/m") }.status); assertFalse(fs.put("w1", 7, "k", ByteArray(3)))
        assertEquals(1, fs.devices().size); fs.signOut(fs.devices()[0]); assertTrue(fs.devices()[0].out)
        val s3 = ac.changePassword(s, "second-password"); assertThrows(Refused::class.java) { Accounts(c).signIn(mail, "first-password") }; val f3 = Firestore(c, ac, s3); f3.wipe(); assertNull(f3.ring()); assertTrue(f3.since(null, 10).first.isEmpty()); assertThrows("another phone cannot fill a deleted account again", Refused::class.java) { f3.put("late", 0, "k", ByteArray(30)) }; assertThrows(Refused::class.java) { f3.hello("A", "x") }; ac.delete(s3); assertThrows(Refused::class.java) { Accounts(c).signIn(mail, "second-password") }
    }
    @Test fun messagesOfRefusal() { val ac = Accounts(cloud()); val m = "d${System.nanoTime()}@example.com"; ac.signUp(m, "good-password"); assertEquals("EMAIL_EXISTS", assertThrows(Refused::class.java) { ac.signUp(m, "good-password") }.code); assertEquals("WEAK_PASSWORD", assertThrows(Refused::class.java) { ac.signUp("x$m", "abc") }.code) }
}
