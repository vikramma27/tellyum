package tellyum.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Everything that can go differently with a plan, one line for each case. All of them run, and the list with its results is printed. */
class PlanEdgeTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay().toInt();
        private fun iso(x: Int) = LocalDate.ofEpochDay(x.toLong()).toString()
    private val mon = d("2026-01-12"); private val wed = mon + 2
    private fun meal(s: Slot, t: String) = Plans.meal(s, null, null, t, FOODS)
    private fun diet(from: Int, to: Int?, lunch: String = "curd rice 1 cup", dinner: String = "2 chapati + dal 100 g") = DietPlan(from, to, "P", week = listOf(PlanDay(meals = listOf(meal(Slot.BREAKFAST, "2 idli + sambar 1 cup"), meal(Slot.LUNCH, lunch), meal(Slot.DINNER, dinner)))))
    private fun item(id: String, n: Double, u: String) = Parser(FOODS).make(FOODS[id]!!, n, u, 1.0)!!.item()
    private val biryani = item("chicken_biryani", 250.0, "g"); private val curd = item("curd_rice", 1.0, "cup")
    /** The records of one person, one for each id, as in the database. */
    private inner class Book(vararg l: Pair<String, DietPlan>) { val diets = LinkedHashMap(l.toMap()); val rec = LinkedHashMap<String, Body>(); var t = 1L
        val plans get() = rec.mapNotNull { (k, b) -> (b as? Plan)?.let { k to it } }; val meals get() = rec.mapNotNull { (k, b) -> (b as? Meal)?.let { k to it } }
        fun write(l: List<Write>): List<Write> { val old = l.map { it.first to rec[it.first] }; l.forEach { (k, b) -> if (b == null) rec.remove(k) else rec[k] = b }; return old.asReversed() }
        fun menu(x: Int, option: Int = 0) = DayMenu.of(x, diets.toList(), plans, rec.values.filterIsInstance<PlanFate>(), option)
        fun day(x: Int) = Recall.day(x, menu(x), meals, FOODS)
        fun at(x: Int, s: Slot = Slot.LUNCH, moved: Boolean = false) = menu(x).first { it.slot == s && (it.from != null) == moved }
        fun side(x: Int, s: Slot = Slot.LUNCH, moved: Boolean = false) = day(x).sides.first { it.p.slot == s && (it.p.from != null) == moved }
        fun move(p: Planned, a: Int, b: Int, s: Slot = p.slot) = write(Bend.move(p, a, b, s, plans, t++));
        fun skip(p: Planned, x: Int) = write(Bend.skip(p, x, t++));
        fun clear(p: Planned, x: Int) = write(Bend.clear(p, x, plans, t++));
        fun want(p: Planned, x: Int, vararg i: MealItem) = write(listOf(Bend.want(p, x, i.toList())))
        fun eat(id: String, x: Int, vararg i: MealItem, type: MealType = MealType.LUNCH, plan: String? = null, origin: Origin = Origin.TEXT) = write(listOf(id to Meal(x, t++, type, i.toList(), origin = origin, plan = plan)))
        fun replace(id: String, p: DietPlan) { diets.replaceAll { _, o -> if (o.day <= p.day && (o.to == null || o.to!! >= p.day)) o.copy(to = p.day - 1) else o }; diets[id] = p } }
    private val out = ArrayList<Pair<String, String?>>()
    private fun case(name: String, f: () -> Unit) { out += name to runCatching(f).exceptionOrNull()?.let { it.message ?: it.toString() } }
    private fun done(what: String) { val bad = out.filter { it.second != null }; println("EDGE $what: ${out.size - bad.size} of ${out.size}"); out.forEach { (n, e) -> println("EDGE ${if (e == null) "ok  " else "FAIL"} $n" + if (e == null) "" else " :: " + e.replace('\n', ' ').take(300)) }; assertTrue("${bad.size} of ${out.size} cases fail", bad.isEmpty()) }
    private fun eq(a: Any?, b: Any?) = assertEquals(a, b)

    @Test fun plans() {
        case("no plan: every day is empty and nothing is compared") { val b = Book(); assertTrue(b.menu(mon).isEmpty()); b.eat("m", mon, biryani); eq(1, b.day(mon).extras.size); assertFalse(b.day(mon).duel.any); eq(0, Recall.kept(listOf(b.day(mon))).planned) }
        case("plan starts tomorrow: today is empty, tomorrow is not") { val b = Book("d" to diet(mon + 1, null)); assertTrue(b.menu(mon).isEmpty()); eq(3, b.menu(mon + 1).size) }
        case("plan starts tomorrow: a meal can be brought forward to today") { val b = Book("d" to diet(mon + 1, null)); b.move(b.at(mon + 1), mon + 1, mon); eq(mon + 1, b.menu(mon).single().from); assertFalse(b.at(mon + 1).open) }
        case("plan ended yesterday: today is empty, the last day is not") { val b = Book("d" to diet(mon - 7, mon - 1)); assertTrue(b.menu(mon).isEmpty()); eq(3, b.menu(mon - 1).size) }
        case("plan ended: an own choice still stands") { val b = Book("d" to diet(mon - 7, mon - 1)); b.write(listOf("x" to Plan(mon, MealType.LUNCH, listOf(biryani)))); eq("own/x", b.menu(mon).single().tag) }
        case("two plans in a row: each day has its own") { val b = Book("d" to diet(mon, mon + 6), "e" to diet(mon + 7, null, "2 dosa")); eq("curd rice 1 cup", b.at(mon + 6).meal!!.text); eq("2 dosa", b.at(mon + 7).meal!!.text) }
        case("two plans in a row: a meal moves across the border and back") { val b = Book("d" to diet(mon, mon + 6), "e" to diet(mon + 7, null, "2 dosa")); b.move(b.at(mon + 6), mon + 6, mon + 7); eq(setOf("2 dosa", "curd rice 1 cup"), b.menu(mon + 7).filter { it.slot == Slot.LUNCH }.map { it.meal!!.text }.toSet()); b.clear(b.at(mon + 6), mon + 6); assertTrue(b.rec.isEmpty()) }
        case("a gap between two plans is empty") { val b = Book("d" to diet(mon, mon + 2), "e" to diet(mon + 5, null)); assertTrue(b.menu(mon + 3).isEmpty()); eq(3, b.menu(mon + 5).size) }
        case("replaced mid-week: past days keep the old plan and what was eaten") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, curd, plan = "d/LUNCH"); b.replace("e", diet(wed, null, "2 dosa")); eq(Went.AS_PLANNED, b.side(mon).went); eq("2 dosa", b.at(wed).meal!!.text) }
        case("replaced mid-week: an own choice for Friday stays with Friday's lunch") { val b = Book("d" to diet(mon, null)); b.want(b.at(mon + 4), mon + 4, biryani); b.replace("e", diet(wed, null, "2 dosa")); eq(3, b.menu(mon + 4).size); val p = b.at(mon + 4); eq("2 dosa", p.meal!!.text); eq("chicken_biryani", p.own?.second?.items?.single()?.foodId) }
        case("replaced mid-week: a dinner skipped for Friday stays skipped, and can come back") { val b = Book("d" to diet(mon, null)); b.skip(b.at(mon + 4, Slot.DINNER), mon + 4); b.replace("e", diet(wed, null)); assertFalse(b.at(mon + 4, Slot.DINNER).open); b.clear(b.at(mon + 4, Slot.DINNER), mon + 4); assertTrue(b.at(mon + 4, Slot.DINNER).open) }
        case("replaced today: this morning's breakfast is still this morning's breakfast") { val b = Book("d" to diet(mon, null)); b.eat("m", wed, item("idli", 2.0, "piece"), item("sambar", 1.0, "cup"), type = MealType.BREAKFAST, plan = "d/BREAKFAST"); b.replace("e", diet(wed, null, "2 dosa")); eq(Went.AS_PLANNED, b.side(wed, Slot.BREAKFAST).went); assertTrue(b.day(wed).extras.isEmpty()) }
        case("replaced today: a meal of the old plan moved from a day that is now the new plan's is gone") { val b = Book("d" to diet(mon, null)); b.move(b.at(wed), wed, wed + 2); b.replace("e", diet(wed, null, "2 dosa")); eq(3, b.menu(wed + 2).size); assertTrue(b.at(wed).open) }
        case("replaced today: a meal moved here from yesterday stays") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon + 1), mon + 1, wed + 1); b.replace("e", diet(wed, null, "2 dosa")); eq("curd rice 1 cup", b.at(wed + 1, moved = true).meal!!.text) }
        case("plan deleted: an own choice stays, moved meals go") { val b = Book("d" to diet(mon, null)); b.want(b.at(wed), wed, biryani); b.move(b.at(mon), mon, wed); b.diets.clear(); eq(listOf("chicken_biryani"), b.menu(wed).map { it.own!!.second.items.single().foodId }) }
        case("several menus to choose from: the one that was moved arrives") { val p = DietPlan(mon, null, "O", week = listOf(PlanDay(name = "Option 1", set = 0, meals = listOf(meal(Slot.LUNCH, "curd rice 1 cup"))), PlanDay(name = "Option 2", set = 1, meals = listOf(meal(Slot.LUNCH, "2 dosa"))))); val b = Book("o" to p); b.move(b.menu(mon, 1).single(), mon, mon + 1); eq("2 dosa", b.at(mon + 1, moved = true).meal!!.text) }
        done("plans") }

    @Test fun moves() {
        case("moved twice: one record, right place, right food") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.move(b.at(wed, moved = true), wed, wed + 1, Slot.DINNER); eq(1, b.rec.size); eq(3, b.menu(wed).size); eq("curd rice 1 cup", b.at(wed + 1, Slot.DINNER, true).meal!!.text) }
        case("moved twice: each step can be undone") { val b = Book("d" to diet(mon, null)); val u = b.move(b.at(mon), mon, wed); val v = b.move(b.at(wed, moved = true), wed, wed + 1); b.write(v); eq(4, b.menu(wed).size); eq(3, b.menu(wed + 1).size); b.write(u); assertTrue(b.rec.isEmpty()) }
        case("moved to another week and back") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, mon + 9); eq(mon, b.at(mon + 9, moved = true).from); b.move(b.at(mon + 9, moved = true), mon + 9, mon); assertTrue(b.rec.isEmpty()) }
        case("moved onto a day with the same meal: both are there, each eaten by itself") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); val l = b.menu(wed).filter { it.slot == Slot.LUNCH }; eq(2, l.map { it.tag }.toSet().size); b.eat("m", wed, curd, plan = l[1].tag); eq(listOf(Went.OPEN, Went.AS_PLANNED), b.day(wed).sides.filter { it.p.slot == Slot.LUNCH }.map { it.went }.sorted()) }
        case("two meals change places") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.move(b.at(wed), wed, mon); eq(wed, b.menu(mon).single { it.slot == Slot.LUNCH && it.open }.from); eq(mon, b.menu(wed).single { it.slot == Slot.LUNCH && it.open }.from) }
        case("moved, then the own choice changes, then moved back") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.want(b.at(wed, moved = true), wed, biryani); b.clear(b.at(mon), mon); eq("chicken_biryani", b.at(mon).own!!.second.items.single().foodId); eq(3, b.menu(wed).size) }
        case("moved and eaten there: home says moved, the other day says eaten") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.eat("m", wed, curd, plan = b.at(wed, moved = true).tag); eq(Went.MOVED, b.side(mon).went); eq(Went.AS_PLANNED, b.side(wed, moved = true).went) }
        case("moved, eaten there, then moved back: the food stays in the diary") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.eat("m", wed, curd, plan = b.at(wed, moved = true).tag); b.clear(b.at(mon), mon); eq(listOf("m"), b.day(wed).extras.map { it.first }); eq(Went.OPEN, b.side(mon).went) }
        case("moved and then skipped there; brought back it is open again") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon), mon, wed); b.skip(b.at(wed, moved = true), wed); eq(Went.SKIPPED, b.side(wed, moved = true).went); b.clear(b.at(wed, moved = true), wed); assertTrue(b.at(wed, moved = true).open) }
        case("moved from 31 December to 1 January and back") { val x = d("2026-12-31"); val b = Book("d" to diet(mon, null)); b.move(b.at(x, Slot.DINNER), x, x + 1); eq("2027-01-01", iso((b.rec.values.single() as PlanFate).to!!)); eq(x, b.at(x + 1, Slot.DINNER, true).from); b.clear(b.at(x, Slot.DINNER), x); assertTrue(b.rec.isEmpty()) }
        done("moves") }

    @Test fun diary() { fun half() = item("curd_rice", .5, "cup")
        case("eaten in part") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, half(), plan = "d/LUNCH"); eq(Went.PARTLY, b.side(mon).went); val g = Gap.of(b.side(mon).plan.total, b.side(mon).ate, Nutrient.KCAL); assertTrue("$g", g is Gap.Less) }
        case("eaten in part, then corrected in the diary to the whole") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, half(), plan = "d/LUNCH"); b.write(Bend.changed(b.at(mon), mon, 5)); b.eat("m", mon, curd, plan = "d/LUNCH"); eq(Went.AS_PLANNED, b.side(mon).went) }
        case("eaten in part, then deleted in the diary: open again") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, half(), plan = "d/LUNCH"); b.write(Bend.changed(b.at(mon), mon, 5)); b.write(listOf("m" to null)); eq(Went.OPEN, b.side(mon).went); assertFalse(b.day(mon).duel.any) }
        case("own choice eaten, then deleted in the diary: the reminder may come again") { val b = Book("d" to diet(mon, null)); b.want(b.at(mon), mon, biryani); val (k, o) = b.at(mon).own!!; b.write(listOf(k to o.copy(eaten = true))); eq(Went.OPEN, b.side(mon).went); assertFalse(Nudges.eaten(b.at(mon), emptyList())) }
        case("moved to another day in the diary: the planned meal is open again") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, curd, plan = "d/LUNCH"); b.eat("m", mon + 1, curd); eq(Went.OPEN, b.side(mon).went); eq(Went.AS_PLANNED, b.side(mon + 1).went) }
        case("replaced, and the replacement undone") { val b = Book("d" to diet(mon, null)); val u = b.want(b.at(mon), mon, biryani); b.write(u); assertNull(b.at(mon).own); eq(3, b.menu(mon).size); assertTrue(b.rec.isEmpty()) }
        case("replaced twice: one choice, the last one") { val b = Book("d" to diet(mon, null)); b.want(b.at(mon), mon, biryani); b.want(b.at(mon), mon, item("dosa", 2.0, "piece")); eq("dosa", b.at(mon).own!!.second.items.single().foodId); eq(1, b.rec.size) }
        case("skipped, but then a full lunch is logged: the person is asked") { val b = Book("d" to diet(mon, null)); b.skip(b.at(mon), mon); b.eat("m", mon, biryani); eq(listOf("d/LUNCH"), b.day(mon).ask.single().second.map { it.tag }); assertEquals("until then it stays skipped", Went.SKIPPED, b.side(mon).went) }
        case("skipped, but then a tea at noon: nobody is asked") { val b = Book("d" to diet(mon, null)); b.skip(b.at(mon), mon); b.eat("m", mon, item("tea", 1.0, "tumbler")); assertTrue(b.day(mon).ask.isEmpty()); eq(1, b.day(mon).extras.size) }
        case("skipped, then logged and tied: eaten wins") { val b = Book("d" to diet(mon, null)); b.skip(b.at(mon), mon); b.eat("m", mon, biryani, plan = "d/LUNCH"); eq(Went.CHANGED, b.side(mon).went) }
        case("one logged meal fits two planned ones: asked, counted once") { val b = Book("d" to diet(mon, null)); b.move(b.at(mon + 1), mon + 1, mon); b.eat("m", mon, biryani); val r = b.day(mon); eq(2, r.ask.single().second.size); eq(1, r.eaten.size); assertTrue(r.sides.filter { it.p.slot == Slot.LUNCH }.all { it.went == Went.OPEN }) }
        case("eaten in two sittings: both count for the one meal") { val b = Book("d" to diet(mon, null)); b.eat("m", mon, half(), plan = "d/LUNCH"); b.eat("n", mon, half(), plan = "d/LUNCH"); eq(Went.AS_PLANNED, b.side(mon).went) }
        case("a day with nothing logged: no comparison, no blame") { val b = Book("d" to diet(mon, null)); val r = b.day(mon); assertFalse(r.duel.any); eq(0.0, r.duel.plan[Nutrient.KCAL]); eq(3, Recall.kept(listOf(r)).open); eq(0, Recall.kept(listOf(r)).skipped) }
        done("diary") }

    private fun show(w: WeekWish?): String { fun s(x: Slot?): String { return x?.name ?: "-" }; return when (w) { null -> "none"; is WeekWish.Eaten -> "eaten ${iso(w.from)} ${iso(w.to)} ${w.meal?.name ?: "-"}"; is WeekWish.Last -> "last ${w.food}"; is WeekWish.Count -> "count ${w.food} ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Kept -> "kept ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Left -> "left ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Compare -> "compare ${iso(w.from)} ${iso(w.to)}"
        is WeekWish.Say -> "say ${iso(w.day)} ${s(w.slot)}"; is WeekWish.Skip -> "skip ${iso(w.day)} ${s(w.slot)}"; is WeekWish.Move -> "move ${iso(w.from)} ${s(w.slot)} ${iso(w.to)} ${s(w.toSlot)}"; is WeekWish.Want -> "want ${w.days.joinToString("+") { iso(it) }} ${s(w.slot)} ${w.text}"; is WeekWish.Aim -> "aim ${w.text} ${iso(w.from)} ${iso(w.to)}"; is WeekWish.Had -> "had ${iso(w.day)} ${s(w.slot)} ${w.text}" } }
    private fun says(today: String, text: String, want: String) = case("[$today] $text") { eq(want, show(WeekTalk(d(today)).read(text))) }

    @Test fun days() {
        says("2026-01-15", "what did I eat last Thursday", "eaten 2026-01-08 2026-01-08 -"); says("2026-01-15", "போன வியாழக்கிழமை என்ன சாப்பிட்டேன்", "eaten 2026-01-08 2026-01-08 -"); says("2026-01-15", "pona viyalan enna saapten", "eaten 2026-01-08 2026-01-08 -"); says("2026-01-15", "what did I eat on Thursday", "eaten 2026-01-15 2026-01-15 -")
        says("2026-01-14", "what did I eat the day before yesterday", "eaten 2026-01-12 2026-01-12 -"); says("2026-01-14", "day before yesterday's dinner", "eaten 2026-01-12 2026-01-12 DINNER"); says("2026-01-14", "முந்தாநாள் என்ன சாப்பிட்டேன்", "eaten 2026-01-12 2026-01-12 -"); says("2026-01-14", "mundhaanaal night enna sapten", "eaten 2026-01-12 2026-01-12 DINNER")
        says("2027-01-01", "what did I eat yesterday", "eaten 2026-12-31 2026-12-31 -"); says("2027-01-01", "what did I eat on 31 December", "eaten 2026-12-31 2026-12-31 -"); says("2027-01-01", "what did I eat last week", "eaten 2026-12-21 2026-12-27 -"); says("2027-01-01", "did I follow my plan this week", "kept 2026-12-28 2027-01-01"); says("2027-01-01", "what did I eat last month", "eaten 2026-12-01 2026-12-31 -")
        says("2026-12-31", "move today's lunch to 1 January", "move 2026-12-31 LUNCH 2027-01-01 -"); says("2026-12-31", "move today's dinner to tomorrow", "move 2026-12-31 DINNER 2027-01-01 -"); says("2026-12-31", "what is the plan for 2 January", "say 2027-01-02 -"); says("2027-01-01", "what is the plan for 31 December", "say 2026-12-31 -"); says("2026-12-31", "plan 8 eggs this week", "aim 8 eggs 2026-12-31 2027-01-06"); says("2026-12-31", "on Friday I will eat biryani for lunch", "want 2027-01-01 LUNCH biryani")
        says("2026-01-14", "what did I eat next Friday", "say 2026-01-23 -"); says("2026-01-14", "what did I eat on 20 January", "eaten 2025-01-20 2025-01-20 -"); says("2026-03-01", "what did I eat yesterday", "eaten 2026-02-28 2026-02-28 -"); says("2026-03-02", "what did I eat on 29 February", "eaten 2024-02-29 2024-02-29 -")
        done("days") }

    @Test fun words() { val t = "2026-01-14"
        says(t, "any meals I missed", "left 2026-01-12 2026-01-14"); says(t, "any meals I missed last week?", "left 2026-01-05 2026-01-11"); says(t, "any meals I missed in the last 7 days", "left 2026-01-08 2026-01-14"); says(t, "any meals I missed yesterday", "left 2026-01-13 2026-01-13"); says(t, "show the meals that got moved in the last 7 days", "left 2026-01-08 2026-01-14"); says(t, "போன வாரம் நான் தவறவிட்ட வேளைகள் என்ன", "left 2026-01-05 2026-01-11")
        says(t, "aim for 4 servings of greens next week", "aim 4 servings greens 2026-01-19 2026-01-25"); says(t, "aim for 100 g protein this week", "none"); says(t, "aim for 2000 kcal", "none")
        says(t, "monday lunch ku diet chart la enna pottirukku", "say 2026-01-19 LUNCH"); says(t, "didnt eat my evening snack yesterday", "skip 2026-01-13 EVENING"); says(t, "நாளைக்கு காலை டிபன் சாப்பிட மாட்டேன்", "skip 2026-01-15 BREAKFAST"); says(t, "naalaikku night saapida maatten", "skip 2026-01-15 DINNER"); says(t, "naan meen saapida maatten", "none"); says(t, "naalaikku lunch ku meen saapida maatten", "none")
        says(t, "i missed mondays lunch, put it on friday", "move 2026-01-12 LUNCH 2026-01-16 -"); says(t, "tomorrow lunch il have biryani at a wedding", "want 2026-01-15 LUNCH biryani"); says(t, "இன்னைக்கு காலையில நான் என்ன சாப்பிட்டேன்னு சொல்லு", "eaten 2026-01-14 2026-01-14 BREAKFAST"); says(t, "indha vaaram enna saptirken paaru", "eaten 2026-01-12 2026-01-14 -")
        says(t, "tomorrow for breakfast I will have one and a half dosa", "want 2026-01-15 BREAKFAST one and half dosa"); says(t, "on Friday I will eat half plate biryani for lunch", "want 2026-01-16 LUNCH half plate biryani"); says(t, "I aim to be healthy", "none"); says(t, "I got 2 idlis yesterday", "none")
        done("words") }

    @Test fun portions() { fun reads(s: String, want: String) = case(s) { eq(want, Parser(FOODS).read(s).filterIsInstance<Act.Eat>().flatMap { it.items }.groupBy { it.food.id }.entries.joinToString { (k, l) -> k + " " + l.sumOf { it.amount }.toString().removeSuffix(".0") + " " + l[0].unit }) }
        reads("half an egg", "egg_boiled 0.5 piece"); reads("one and a half eggs", "egg_boiled 1.5 piece"); reads("one full egg and another cut in two", "egg_boiled 2 piece"); reads("I had one dosa and another for lunch", "dosa 2 piece"); reads("one dosa and another vada", "dosa 1 piece, medu_vada 1 piece"); reads("1.5 dosa", "dosa 1.5 piece"); reads("half a cup of curd rice", "curd_rice 0.5 cup"); reads("அரை கப் தயிர் சாதம்", "curd_rice 0.5 cup"); reads("ஒன்றரை தோசை", "dosa 1.5 piece"); reads("onnarai dosai", "dosa 1.5 piece"); reads("arai cup curd rice", "curd_rice 0.5 cup"); reads("a quarter cup of sambar", "sambar 0.25 cup"); reads("one and half cup sambar", "sambar 1.5 cup")
        done("portions") }
}
