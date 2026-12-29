package tellyum.core

import org.apache.pdfbox.pdmodel.*
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.util.Matrix
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Every plan here is invented. */
class PlanReaderTest {
    private val foods = Foods.read(Foods::class.java.getResourceAsStream("/foods.json")!!.use { it.readBytes().decodeToString() }); private val reader = PlanReader(foods)

    /** Thirteen ways to lay out a plan, each with other names, times, foods, fonts and colours for every number. */
    @Test fun invented() { val bad = (1..780).toList().parallelStream().map { s -> val m = PlanMaker(s).make(); val e = m.check(PlanReader(foods).read(sheets(m.pdf), 20_000)); if (e.isEmpty()) null else "$s ${m.kind}: ${e.take(3)}" }.toList().filterNotNull(); assertTrue("${bad.size} wrong\n" + bad.take(12).joinToString("\n"), bad.isEmpty()) }

    /** Phones and scanners often store a page on its side and only note that it has to be turned. */
    @Test fun turnedPages() { for (turn in listOf(90, 180, 270)) for (s in 1..26) { val m = PlanMaker(s).make(); val e = m.check(reader.read(sheets(turned(m.pdf, turn)), 20_000)); assertTrue("$turn degrees, $s ${m.kind}: $e", e.isEmpty()) } }
    private fun turned(f: ByteArray, turn: Int): ByteArray = PDDocument.load(f).use { d -> for (p in d.pages) { val w = p.mediaBox.width; val h = p.mediaBox.height
        PDPageContentStream(d, p, PDPageContentStream.AppendMode.PREPEND, false).use { it.transform(when (turn) { 90 -> Matrix(0f, 1f, -1f, 0f, h, 0f); 180 -> Matrix(-1f, 0f, 0f, -1f, w, h); else -> Matrix(0f, -1f, 1f, 0f, 0f, w) }) }
        val b = if (turn == 180) PDRectangle(w, h) else PDRectangle(h, w); p.mediaBox = b; p.cropBox = b; p.rotation = turn }; ByteArrayOutputStream().also { d.save(it) }.toByteArray() }

    /** The page the phone tests draw: its title and its goals are no rules. */
    @Test fun titleAndRules() { val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"); val head = listOf("Breakfast 8:30 am", "Lunch 1:00 pm", "Evening 4:30 pm", "Dinner 7:30 pm"); val d = PDDocument(); val p = PDPage(PDRectangle(842f, 595f)); d.addPage(p); val f = org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA; val b = org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA_BOLD
        PDPageContentStream(d, p).use { c -> for ((x, y, t, big) in listOf(listOf(40f, 40f, "Second plan", 20f), listOf(40f, 62f, "Goal calories: 1500 kcal   Protein: 70 g", 10f), listOf(40f, 480f, "Foods to avoid", 10.01f), listOf(40f, 498f, "\u2022 Pickle", 10f), listOf(40f, 514f, "\u2022 Fried snacks", 10f)) + (0..7).flatMap { i -> val y = 106f + i * 46; (if (i == 0) emptyList() else listOf(listOf(43f, y, days[i - 1], 9.01f))) + (0..3).map { s -> listOf(106f + s * 185, y, if (i == 0) head[s] else listOf("2 idli + 1 cup sambar", "rice 100 g + rasam", "1 apple", "2 dosa")[s], if (i == 0) 10.01f else 10f) } }) { val z = big as Float; c.beginText(); c.setFont(if (z == 10f) f else b, z); c.newLineAtOffset(x as Float, 595f - y as Float); c.showText(t as String); c.endText() }
            for (i in 0..7) { val y = 595f - 80 - i * 46; c.addRect(40f, y - 46, 60f, 46f); for (s in 0..3) c.addRect(100f + s * 185, y - 46, 185f, 46f) }; c.stroke() }
        val r = reader.read(sheets(ByteArrayOutputStream().also { d.save(it) }.toByteArray()), 20_000); d.close(); assertEquals("Second plan", r.plan.title); assertEquals(1500, r.plan.kcal); assertEquals(7, r.plan.week.size); assertEquals(listOf("Pickle", "Fried snacks"), r.plan.rules.map { it.text }); assertTrue(r.plan.rules.all { it.kind == RuleKind.AVOID }) }

    @Test fun nothingToRead() { val r = reader.read(listOf(Sheet(600.0, 800.0, emptyList())), 20_000); assertTrue(r.plan.week.isEmpty()); assertTrue(r.doubts.any { it.kind == DoubtKind.NO_TEXT }) }
    @Test fun aFloodIsStopped() { val n = PageNotes(0.0, 0.0, 100.0, 100.0, most = 50); try { repeat(60) { n.move(1.0, 1.0) }; fail("must stop") } catch (_: TooMuch) {} }

    private fun meal(s: Slot, text: String, from: Int? = null) = PlanMeal(s, from, null, text, PlanWords.parts(text, foods))
    private val plan = DietPlan(20_000, 20_027, "Plan", week = listOf(PlanDay(meals = listOf(meal(Slot.BREAKFAST, "2 idli + 1 cup sambar"), meal(Slot.LUNCH, "rice 100 g / 2 chapathi + dal 100 g"), meal(Slot.DINNER, "2 dosa")))), rules = listOf(PlanRule(RuleKind.AVOID, "Pickle"), PlanRule(RuleKind.AVOID, "White rice (excess)")))
    @Test fun nextMeal() { val l = plan.on(20_003).single().meals; assertEquals(Slot.BREAKFAST, Plans.next(l, 400, emptySet())!!.slot); assertEquals(Slot.LUNCH, Plans.next(l, 700, emptySet())!!.slot); assertEquals(Slot.LUNCH, Plans.next(l, 500, setOf(Slot.BREAKFAST))!!.slot); assertNull(Plans.next(l, 1430, emptySet())) }
    @Test fun intoTheDiary() { val l = plan.on(20_003).single().meals; val (i, u) = Plans.items(l[1], foods) { if (it == 0) 1 else 0 }; assertTrue(u.isEmpty()); assertEquals("chapati", i[0].foodId); assertEquals(2.0, i[0].amount, .001); assertEquals(1, Plans.items(l[1], foods) { if (it == 0) null else 0 }.first.size) }
    @Test fun theOldPlanStays() { val a = "a" to plan; val b = "b" to plan.copy(day = 20_028, to = null); assertEquals("a", Plans.on(listOf(a, b), 20_010)!!.first); assertEquals("b", Plans.on(listOf(a, b), 20_028)!!.first); assertNull(Plans.on(listOf(a, b), 19_999)) }
    @Test fun avoided() { assertNotNull(Plans.against(plan, "Mango pickle", null, foods)); assertNull(Plans.against(plan, "Idli", "idli", foods)); assertNull("only too much of it", Plans.against(plan, "Rice", "rice_cooked", foods)) }
    @Test fun howItWent() { val i = Plans.items(plan.on(20_000)[0].meals[0], foods).first; val l = Plans.look("a", plan, listOf(Meal(20_000, 1, MealType.BREAKFAST, i, plan = "a/BREAKFAST"), Meal(20_000, 2, MealType.LUNCH, i), Weight(20_000, 1, 70.0), Weight(20_010, 9, 69.2)), 20_012); assertEquals(1, l.kept); assertEquals(3, l.meals); assertEquals(1, l.written); assertEquals(70.0, l.firstKg!!, .01); assertEquals(69.2, l.lastKg!!, .01) }
    @Test fun questionsAboutThePlan() { for ((q, w) in listOf("What's for lunch?" to PlanWish.Say(Slot.LUNCH, 0), "what should I eat now" to PlanWish.Say(null, 0), "what is my plan for tomorrow" to PlanWish.Say(null, 1), "Can I eat mango pickle?" to PlanWish.May("mango pickle"), "is ginger allowed?" to PlanWish.May("ginger"), "I ate my planned breakfast" to PlanWish.Ate(Slot.BREAKFAST), "2 idlis for breakfast" to null, "what did I have for lunch" to null, "how much protein did I have today" to null, "3 idli and 1 cup sambar" to null, "I walked 30 minutes" to null)) assertEquals(q, w, PlanWish.of(q)) }
    @Test fun allowed() { assertTrue(Plans.may(plan, "pickle", foods) is PlanRule); assertEquals(true, Plans.may(plan, "sambar", foods)); assertNull(Plans.may(plan, "pizza", foods)) }
    @Test fun doneAndGoals() { val i = Plans.items(plan.on(20_000)[0].meals[0], foods).first; assertEquals(setOf(Slot.BREAKFAST, Slot.LUNCH), Plans.done("a", listOf(Meal(1, 1, MealType.OTHER, i, plan = "a/BREAKFAST"), Meal(1, 1, MealType.LUNCH, i)))); assertNull(Plans.goals(plan, 1, null)); assertNull("far too little", Plans.goals(plan.copy(kcal = 500), 1, null)); val g = Plans.goals(plan.copy(kcal = 1500, protein = 80), 1, null)!!; assertEquals(80, g.protein); assertTrue(g.carbs in 150..220) }
    @Test fun aSecondPlanOnTheSameDay() = assertEquals("b", Plans.on(listOf("a" to plan.copy(to = 19_999), "b" to plan), 20_005)!!.first)
}
