package tellyum.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class WeekTalkTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay().toInt()
    // A Wednesday
    private val wed = d("2026-01-14"); private fun iso(x: Int) = LocalDate.ofEpochDay(x.toLong()).toString()
    private fun show(w: WeekWish?): String { fun s(x: Slot?): String { return x?.name ?: "-" }; return when (w) { null -> "none"; is WeekWish.Eaten -> "eaten ${iso(w.from)} ${iso(w.to)} " + (w.meal?.let { m -> Slot.entries.firstOrNull { it.meal == m && it != Slot.WAKING }?.name } ?: "-"); is WeekWish.Last -> "last ${w.food}"; is WeekWish.Count -> "count ${w.food} ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Kept -> "kept ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Left -> "left ${iso(w.from)} ${iso(w.to)}"
        is WeekWish.Compare -> "compare ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Say -> "say ${iso(w.day)} ${s(w.slot)}"; is WeekWish.Skip -> "skip ${iso(w.day)} ${s(w.slot)}"; is WeekWish.Move -> "move ${iso(w.from)} ${s(w.slot)} ${iso(w.to)} ${s(w.toSlot)}"; is WeekWish.Want -> "want ${w.days.joinToString("+") { iso(it) }} ${s(w.slot)} ${w.text}"; is WeekWish.Aim -> "aim ${w.text} ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Had -> "had ${iso(w.day)} ${s(w.slot)} ${w.text}" } }
    private fun check(vararg l: Pair<String, String>, today: Int = wed) { val bad = l.mapNotNull { (a, b) -> show(WeekTalk(today).read(a)).let { if (it == b) null else "$a\n   want: $b\n   got:  $it" } }; assertTrue(bad.joinToString("\n", "${bad.size} of ${l.size} wrong\n"), bad.isEmpty()) }

    @Test fun lookingBack() = check(
        "What did I eat last Thursday?" to "eaten 2026-01-08 2026-01-08 -", "what did I have this Friday" to "eaten 2026-01-09 2026-01-09 -", "yesterday's lunch" to "eaten 2026-01-13 2026-01-13 LUNCH", "what did I eat on Monday for dinner" to "eaten 2026-01-12 2026-01-12 DINNER", "what did I eat last night" to "eaten 2026-01-13 2026-01-13 DINNER",
        "what was my lunch on Tuesday" to "eaten 2026-01-13 2026-01-13 LUNCH", "what did i eat on 25th december" to "eaten 2025-12-25 2025-12-25 -", "what did I eat 3 days ago" to "eaten 2026-01-11 2026-01-11 -", "what did I eat on Thursday last week" to "eaten 2026-01-08 2026-01-08 -", "what did I eat last week" to "eaten 2026-01-05 2026-01-11 -",
        "pona viyalan enna saapten" to "eaten 2026-01-08 2026-01-08 -", "நேத்து மதியம் என்ன சாப்பிட்டேன்" to "eaten 2026-01-13 2026-01-13 LUNCH", "போன வியாழக்கிழமை என்ன சாப்பிட்டேன்?" to "eaten 2026-01-08 2026-01-08 -", "when did I last eat biryani" to "last biryani", "biryani kadaisiya eppo saapten" to "last biryani", "how many eggs did I eat this week" to "count eggs 2026-01-12 2026-01-14", "did I eat biryani last week" to "count biryani 2026-01-05 2026-01-11",
        "did I follow my plan this week" to "kept 2026-01-12 2026-01-14", "what did I skip" to "left 2026-01-12 2026-01-14", "which meals did I miss last week" to "left 2026-01-05 2026-01-11", "compare my plan with what I ate yesterday" to "compare 2026-01-13 2026-01-13", "what is the plan for Friday dinner" to "say 2026-01-16 DINNER", "how much protein did I have last Thursday" to "eaten 2026-01-08 2026-01-08 -")
    @Test fun changingThePlan() = check(
        "move today's lunch to Wednesday" to "none", "move today's lunch to Friday" to "move 2026-01-14 LUNCH 2026-01-16 -", "Monday's meal shifted to Wednesday" to "move 2026-01-12 - 2026-01-14 -", "move lunch to dinner" to "move 2026-01-14 LUNCH 2026-01-14 DINNER", "can you move tomorrow's dinner to Saturday lunch?" to "move 2026-01-15 DINNER 2026-01-17 LUNCH", "innaiku lunch a velli ku maathu" to "move 2026-01-14 LUNCH 2026-01-16 -", "இன்றைய மதிய உணவை வெள்ளிக்கிழமைக்கு மாற்று" to "move 2026-01-14 LUNCH 2026-01-16 -",
        "skip dinner" to "skip 2026-01-14 DINNER", "I skipped breakfast yesterday" to "skip 2026-01-13 BREAKFAST", "I did not eat lunch" to "skip 2026-01-14 LUNCH", "no dinner tonight" to "skip 2026-01-14 DINNER", "இரவு உணவு வேண்டாம்" to "skip 2026-01-14 DINNER", "I skipped breakfast and had 2 dosas" to "none", "don't skip dinner" to "none", "skip the vada" to "none",
        "on Thursday I will eat 250 g biryani for lunch" to "want 2026-01-15 LUNCH 250 g biryani", "curd rice in the plan on Thursday lunch, but I will have 250 g biryani" to "want 2026-01-15 LUNCH 250 g biryani", "change Thursday's lunch from curd rice to biryani" to "want 2026-01-15 LUNCH biryani", "instead of curd rice I will have 2 dosas for lunch tomorrow" to "want 2026-01-15 LUNCH 2 dosas", "naalaiku lunch ku biryani saapida poren" to "want 2026-01-15 LUNCH biryani", "வெள்ளிக்கிழமை இரவு 2 தோசை சாப்பிடுவேன்" to "want 2026-01-16 DINNER 2 தோசை",
        "plan 8 eggs this week" to "aim 8 eggs 2026-01-14 2026-01-20", "I want to eat 8 eggs next week" to "aim 8 eggs 2026-01-19 2026-01-25", "on Monday I had 3 idlis for breakfast" to "had 2026-01-12 BREAKFAST i had 3 idlis for breakfast")
    /** The same words on other days of the week, and around the turn of the year. */
    @Test fun nearTheEdges() {
        fun e(today: String, s: String): WeekWish.Eaten { return WeekTalk(d(today)).read(s) as WeekWish.Eaten }
        e("2026-01-15", "what did I eat last Thursday").let { assertEquals("on a Thursday it is a week ago", "2026-01-08", iso(it.from)); assertNull(it.also) }
        e("2026-01-17", "what did I eat last Thursday").let { assertEquals("two days ago", "2026-01-15", iso(it.from)); assertEquals("or the one before: both are told", "2026-01-08", iso(it.also!!)) }
        e("2026-01-12", "what did I eat last Sunday").let { assertEquals("2026-01-11", iso(it.from)); assertNull("another week already", it.also) }
        e("2026-01-18", "what did I eat this Friday").let { assertEquals("2026-01-16", iso(it.from)) }; e("2026-01-12", "what did I have this Friday").let { assertEquals("Friday is still to come, so the last one", "2026-01-09", iso(it.from)) }
        e("2026-01-01", "what did I eat last Thursday").let { assertEquals("2025-12-25", iso(it.from)) }; e("2026-01-02", "what did I eat on 31 December").let { assertEquals("2025-12-31", iso(it.from)) }; e("2026-01-14", "what did I eat last to last Thursday").let { assertEquals("2026-01-01", iso(it.from)) }
        check("move Monday's lunch to Wednesday" to "move 2026-01-19 LUNCH 2026-01-21 -", today = d("2026-01-18")); check("move Monday's lunch to Wednesday" to "move 2026-01-12 LUNCH 2026-01-14 -", today = d("2026-01-13")); check("move Friday's dinner to Wednesday" to "move 2026-01-16 DINNER 2026-01-21 -", today = d("2026-01-12"))
    }
    private fun read(f: String) = WeekTalkTest::class.java.getResourceAsStream(f)!!.bufferedReader().readLines().filter { it.isNotBlank() }
    /** Ordinary reports of food must go on as before: 1,030 Tamil ones, written long before this. */
    @Test fun reportsAreLeftAlone() { val l = read("/talk-ta.txt"); val bad = l.mapNotNull { s -> WeekTalk(wed).read(s)?.let { "$s -> ${show(it)}" } }.filter { !it.contains("-> skip") || " " !in it }; println("WeekTalk: ${l.size} reports, ${bad.size} taken by mistake"); bad.take(40).forEach(::println); assertTrue(bad.take(20).joinToString("\n"), bad.size <= l.size / 200)
        for (s in listOf("2 idlis and sambar for breakfast", "I had biryani yesterday", "3 dosa", "yes", "no", "log it", "same as yesterday", "how much protein did I have today", "how many calories yesterday", "I walked 30 minutes", "my weight is 70 kg", "what's for lunch", "can I eat pickle", "I like biryani", "what should I eat tonight", "log yesterday's lunch again", "a glass of water", "I ate what was planned", "Why is fibre good for me?", "summary of this week", "I had 2 dosas on the way home")) assertNull("$s -> ${show(WeekTalk(wed).read(s))}", WeekTalk(wed).read(s)) }

    /** Written by somebody who never saw the rules. The numbers are printed as they are; docs/10-diet-plans.md names the first ones. */
    @Test fun sealed() = score("week-sealed", FLOOR)
    /** Written after the rules had been mended with the first set, again by somebody who saw neither. */
    @Test fun sealedAgain() = score("week-sealed2", FLOOR2)
    @Test fun sealedThird() = score("week-sealed3", FLOOR3)
    private fun score(file: String, floor: Int) { val l = read("/$file.tsv").map { it.split('\t') }; val bad = ArrayList<String>(); val by = java.util.TreeMap<String, IntArray>()
        for ((s, want) in l) { val got = show(WeekTalk(wed).read(s)); val a = want.trim().split(' '); val b = got.split(' '); fun rest(x: List<String>): List<String> { return x.filter { it.matches(Regex("\\d{4}-.*|-|[A-Z_]{5,}")) } }
            val food = if (a[0] in setOf("last", "count", "want", "aim", "had")) a.drop(1).filter { it !in rest(a) } else emptyList(); val ok = a[0] == b[0] && rest(a) == rest(b).let { if (a[0] == "last") emptyList() else it } && food.all { f -> b.any { it.startsWith(f.take(4)) } }
            by.getOrPut(a[0]) { IntArray(2) }.let { it[1]++; if (ok) it[0]++ }; if (!ok) bad += "$s\n   want: $want\n   got:  $got" }
        println("WeekTalk $file: ${l.size - bad.size} of ${l.size}; " + by.entries.joinToString { "${it.key} ${it.value[0]}/${it.value[1]}" }); bad.forEach(::println); java.io.File("build/reports/tests").apply { mkdirs() }.resolve("$file.txt").writeText("${l.size - bad.size} of ${l.size}\n" + by.entries.joinToString("\n") { "${it.key} ${it.value[0]}/${it.value[1]}" } + "\n" + bad.joinToString("\n")); assertTrue(l.size >= 100); assertTrue("${bad.size} of ${l.size} wrong", (l.size - bad.size) * 100 >= l.size * floor) }
    private companion object { /** Raised once the first honest numbers are known; it only keeps later changes from making it worse. */ const val FLOOR = 0; const val FLOOR2 = 0; const val FLOOR3 = 0 }
}
