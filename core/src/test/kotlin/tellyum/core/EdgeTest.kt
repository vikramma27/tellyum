package tellyum.core

import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** The days on which something is different: midnight, journeys, a wrong clock, a restart, a changed medicine. */
class EdgeTest {
    private val india = ZoneId.of("Asia/Kolkata"); /** A Monday. */ private val mon = LocalDate.of(2027, 1, 4); private val d0 = mon.toEpochDay().toInt()
    private fun t(day: Int, h: Int, m: Int = 0, z: ZoneId = india): ZonedDateTime = LocalDate.ofEpochDay(day.toLong()).atTime(h, m).atZone(z)
    private fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()
    private fun at(minute: Int, name: String = "BP tablet") = Pill(name, "5 mg", listOf(PillTime(MealType.OTHER, minute = minute)))
    private fun key(id: String, day: Int, k: String = "OTHER/after") = "pill/$id/$day/$k"
    private fun taken(id: String, day: Int, k: String = "OTHER/after", yes: Boolean = true) = Dose(day, ms(t(day, 9)), id, k, yes)
    /** Looks every ten minutes like the phone would, and writes down what was said. */
    private fun live(from: ZonedDateTime, to: ZonedDateTime, pills: List<Pair<String, Pill>>, start: NudgeLog = NudgeLog(last = from.toInstant().toEpochMilli()), doses: (ZonedDateTime) -> List<Dose> = { emptyList() }, menu: (Int) -> List<Planned> = { emptyList() }, meals: List<Meal> = emptyList(), reminders: List<Reminder> = emptyList()): Pair<List<Pair<ZonedDateTime, Nudge>>, NudgeLog> {
        var log = start; val out = ArrayList<Pair<ZonedDateTime, Nudge>>(); var n = from
        while (!n.isAfter(to)) { log = log.sane(ms(n)); for (x in Nudges.look(World(n, menu, pills, doses(n), meals, reminders = reminders, log = log)).now) { out += n to x; log = log.said(x.keys, ms(n)) }; log = log.seen(ms(n)); n = n.plusMinutes(10) }
        return out to log }

    @Test fun justBeforeMidnight() { val p = listOf("a" to at(1435)); val (l, _) = live(t(d0, 23, 0), t(d0 + 1, 3, 0), p); assertEquals(listOf(key("a", d0), key("a", d0) + "+").first(), l[0].second.keys.single()); assertTrue(l.all { (_, n) -> n.pills.all { it.day == d0 } })
        // Answered after midnight, it counts for the evening, and nothing more is asked.
        val (m, _) = live(t(d0, 23, 0), t(d0 + 1, 3, 0), p, doses = { if (it.toLocalDate() > mon) listOf(taken("a", d0)) else emptyList() }); assertEquals(1, m.size) }
    @Test fun atMidnight() { val (l, _) = live(t(d0, 22, 0), t(d0 + 1, 0, 30), listOf("a" to at(0))); assertEquals(listOf(key("a", d0 + 1)), l.map { it.second.keys.single() }.distinct()); assertEquals(1, l.size) }
    @Test fun missedWhileThePhoneWasOffOverMidnight() { val log = NudgeLog(last = ms(t(d0, 20))); val a = Nudges.look(World(t(d0 + 1, 0, 40), pills = listOf("a" to at(1380)), log = log)); assertEquals(listOf(key("a", d0)), a.now.single().keys); assertTrue("too late to ask", Nudges.look(World(t(d0 + 1, 6, 0), pills = listOf("a" to at(1380)), log = log)).now.isEmpty()) }

    @Test fun yesterdaysMessageGoesBeforeTodaysComes() { val p = listOf("a" to at(480)); fun w(z: ZonedDateTime, l: NudgeLog = NudgeLog()) = World(z, pills = p, log = l); val k = listOf(key("a", d0)); assertFalse("the whole day long it can be answered", Nudges.settled(w(t(d0, 23, 50)), k)); assertTrue("next to today's it would invite a second tablet", Nudges.settled(w(t(d0 + 1, 8, 0)), k))
        val late = listOf("a" to at(1410)); assertFalse(Nudges.settled(World(t(d0 + 1, 1, 0), pills = late), k)); assertTrue(Nudges.settled(World(t(d0 + 1, 4, 0), pills = late), k))
        assertFalse("later was asked for", Nudges.settled(World(t(d0 + 1, 4, 0), pills = late, log = NudgeLog().again(k, ms(t(d0 + 1, 3, 40)))), k)) }

    @Test fun theSameMinute() { val p = listOf("a" to at(480), "b" to at(480, "Iron")); val (l, _) = live(t(d0, 7), t(d0, 8, 30), p); assertEquals(1, l.size); assertEquals(setOf("a", "b"), l[0].second.pills.map { it.id }.toSet())
        // One of them is ticked in the app: the message is about the other one only, so "Taken" cannot overwrite an answer.
        val n = Nudges.renew(World(t(d0, 8, 20), pills = p, doses = listOf(taken("a", d0, yes = false)), log = NudgeLog(sent = l[0].second.keys.associateWith { ms(t(d0, 8)) })), l[0].second.tag, l[0].second.keys)!!; assertEquals(listOf("b"), n.pills.map { it.id }); assertEquals(l[0].second.tag, n.tag) }

    @Test fun twiceADay() { val p = PillTalk.pills("BP tablet at 8 am and 10 am", d0)!!.pills.single(); assertEquals(listOf(480, 600), p.times.map { it.minute }.sortedBy { it }); assertEquals("each has a place of its own", 2, p.times.map { it.key }.distinct().size)
        val (l, _) = live(t(d0, 7), t(d0, 10, 5), listOf("a" to p)); assertEquals(2, l.flatMap { it.second.keys }.map(Nudges::plain).distinct().size)
        val first = p.times.first { it.minute == 480 }.key; val due = Nudges.day(listOf("a" to p), d0, emptyList(), emptyList()); assertNull("the tick of one is not the tick of the other", Nudges.answer(listOf(taken("a", d0, first)), "a", d0, due[1].time.key))
        assertEquals(3, PillTalk.pills("sugar tablet at 8 pm and 9 pm and 10 pm", d0)!!.pills.single().times.map { it.key }.distinct().size) }
    @Test fun aPlaceForEveryTime() { val used = ArrayList<String>(); repeat(MealType.entries.size * 2) { used += pillAt(480 + it, MealType.BREAKFAST, used)!!.key }; assertEquals(used.size, used.distinct().size); assertNull(pillAt(1, MealType.BREAKFAST, used)) }

    @Test fun changedOrRemovedWhileShown() { val k = listOf(key("a", d0)); val log = NudgeLog(sent = mapOf(k[0] to ms(t(d0, 8)))); fun w(p: List<Pair<String, Pill>>) = World(t(d0, 8, 5), pills = p, log = log)
        assertTrue(Nudges.settled(w(emptyList()), k)); assertTrue("paused", Nudges.settled(w(listOf("a" to at(480).copy(on = false))), k)); assertTrue("that time is gone", Nudges.settled(w(listOf("a" to at(480).copy(times = listOf(PillTime(MealType.LUNCH))))), k))
        val n = Nudges.renew(w(listOf("a" to at(480).copy(dose = "10 mg"))), "x", k)!!; assertEquals("10 mg", n.pills.single().pill.dose); assertEquals(k, n.keys); assertNull(Nudges.renew(w(emptyList()), "x", k)) }
    @Test fun renewedWithItsMeal() { val lunch = Planned(Slot.LUNCH, "p/LUNCH", PlanMeal(Slot.LUNCH, text = "2 eggs")); val on = listOf(Reminder("diet", 0)); val p = listOf("a" to Pill("Iron", times = listOf(PillTime(MealType.LUNCH, true))), "b" to Pill("Zinc", times = listOf(PillTime(MealType.LUNCH, true))))
        val m = { _: Int -> listOf(lunch) }; val (l, log) = live(t(d0, 12), t(d0, 13, 20), p, menu = m, reminders = on); val x = l.first { it.second.eat != null }.second; assertEquals(2, x.pills.size)
        val n = Nudges.renew(World(t(d0, 13, 25), m, p, listOf(taken("a", d0, "LUNCH/before")), reminders = on, log = log), x.tag, x.keys)!!; assertEquals(listOf("b"), n.pills.map { it.id }); assertNotNull("the meal stays in it", n.eat) }

    @Test fun afterARestart() { val p = listOf("a" to at(480), "b" to at(500, "Iron")); val (_, log) = live(t(d0, 7), t(d0, 8, 30), p); val w = World(t(d0, 9), pills = p, doses = listOf(taken("a", d0)), log = log); assertTrue(Nudges.look(w).now.isEmpty())
        val back = Nudges.look(World(w.now, pills = p, doses = w.doses, log = Nudges.restarted(w))).now; assertEquals("only what still waits", listOf("b"), back.flatMap { it.pills }.map { it.id })
        val late = World(t(d0, 15), pills = p, log = log); assertTrue("not hours later", Nudges.look(World(late.now, pills = p, log = Nudges.restarted(late))).now.isEmpty()) }
    @Test fun aRestartDoesNotForgetLater() { val k = key("a", d0); val wish = ms(t(d0, 9)); val log = NudgeLog(sent = mapOf(k to ms(t(d0, 8)))).again(listOf(k), wish); val w = World(t(d0, 8, 45), pills = listOf("a" to at(480)), log = log); val b = Nudges.restarted(w); assertEquals(wish, b.later[k]); assertTrue(Nudges.look(World(w.now, pills = w.pills, log = b)).now.isEmpty()) }

    @Test fun aClockThatWasAhead() { val p = listOf("a" to at(480)); val (_, log) = live(t(d0 + 3, 7), t(d0 + 3, 9, 30), p)
        // Put right to Monday; the days come one by one, and Thursday is not silent.
        val (l, _) = live(t(d0, 7), t(d0 + 3, 9, 30), p, start = log); assertEquals((d0..d0 + 3).toSet(), l.flatMap { it.second.pills }.map { it.day }.toSet())
        val small = NudgeLog(sent = mapOf(key("a", d0) to ms(t(d0, 8, 2))), last = ms(t(d0, 8, 2))); assertTrue("two minutes back is not a reason to ask twice", Nudges.look(World(t(d0, 8, 0), pills = p, log = small.sane(ms(t(d0, 8, 0))))).now.isEmpty()) }
    @Test fun aJourney() { val p = listOf("a" to at(480)); val (l, log) = live(t(d0, 7), t(d0, 9, 30), p); assertEquals(d0, l[0].second.pills[0].day)
        // West, so that it is eight in the morning of the same day once more.
        val london = ZoneId.of("Europe/London"); assertTrue("not asked again for the same day", live(t(d0, 7, 0, london), t(d0, 8, 30, london), p, start = log, doses = { listOf(taken("a", d0)) }).first.isEmpty())
        // East: the next morning comes sooner, by the clock of the new place.
        val tokyo = ZoneId.of("Asia/Tokyo"); val (m, _) = live(t(d0 + 1, 7, 0, tokyo), t(d0 + 1, 8, 5, tokyo), p, start = log); assertEquals(d0 + 1, m.single().second.pills.single().day); assertEquals(8, m[0].first.hour) }
    @Test fun summerTime() { val berlin = ZoneId.of("Europe/Berlin"); val spring = LocalDate.of(2027, 3, 28).toEpochDay().toInt(); val autumn = LocalDate.of(2027, 10, 31).toEpochDay().toInt(); for (d in listOf(spring, autumn)) { val (l, _) = live(t(d - 1, 23, 0, berlin), t(d, 8, 5, berlin), listOf("a" to at(480), "b" to at(150, "Night"))); assertEquals("8:00 stays 8:00", 8, l.first { x -> x.second.pills.any { it.id == "a" } }.first.hour); assertEquals(1, l.count { x -> "+" !in x.second.keys[0] && x.second.pills.any { it.id == "b" } }) } }

    @Test fun sundaysOnly() { val p = listOf("a" to at(480).copy(days = 64)); val (l, _) = live(t(d0, 6), t(d0 + 7, 9, 0), p); assertEquals(setOf(d0 + 6), l.flatMap { it.second.pills }.map { it.day }.toSet()) }
    @Test fun aCourseThatEnds() { val p = PillTalk.pills("antibiotic tablet at 8 am for 5 days", d0)!!.pills.single(); assertEquals(d0 + 4, p.to); val (l, _) = live(t(d0, 6), t(d0 + 8, 9, 0), listOf("a" to p)); assertEquals((d0..d0 + 4).toSet(), l.flatMap { it.second.pills }.map { it.day }.toSet())
        val night = listOf("a" to at(1430).copy(to = d0)); assertFalse("the last one can still be answered after midnight", Nudges.settled(World(t(d0 + 1, 0, 10), pills = night), listOf(key("a", d0)))) }
    @Test fun rhythmsThatWeekdaysCannotTell() { for (s in listOf("iron tablet every second day after lunch", "iron tablet every 2 days after lunch", "iron tablet once in two days after lunch", "iron tablet every other day after lunch", "iron tablet on alternate days after lunch", "vitamin D once a week after lunch", "vitamin D weekly after lunch", "vitamin D once a month after lunch", "iron tablet twice a week after lunch", "ஒரு நாள் விட்டு ஒரு நாள் இரும்பு மாத்திரை மதிய உணவுக்குப் பின்")) { val a = PillTalk.pills(s, d0)!!; assertTrue("$s must not become every day", a.odd); assertFalse(s, a.pills[0].name.contains(Regex("second|two|week|month|\\d", RegexOption.IGNORE_CASE))) }
        for (s in listOf("vitamin D once a week on Sunday after lunch", "vitamin D weekly on Sundays after lunch")) { val a = PillTalk.pills(s, d0)!!; assertFalse(s, a.odd); assertEquals(s, 64, a.pills[0].days) }
        for (s in listOf("BP tablet every day after breakfast", "sugar tablet twice a day after food", "antibiotic tablet after lunch for 2 weeks")) assertFalse(s, PillTalk.pills(s, d0)!!.odd) }

    private fun lunch(minute: Int, fate: Fate? = null) = Planned(Slot.LUNCH, "p/LUNCH", PlanMeal(Slot.LUNCH, minute, text = "2 eggs"), fate = fate?.let { PlanFate(d0, "p/LUNCH", it) })
    @Test fun mealsThatWereLoggedMovedOrSkipped() { val on = listOf(Reminder("diet", 0)); fun said(menu: List<Planned>, meals: List<Meal> = emptyList(), log: NudgeLog = NudgeLog(last = ms(t(d0, 12)))) = live(t(d0, 12), t(d0, 16, 30), emptyList(), start = log, menu = { d -> if (d == d0) menu else emptyList() }, meals = meals, reminders = on)
        assertEquals(1, said(listOf(lunch(780))).first.size); assertTrue("logged already", said(listOf(lunch(780)), listOf(Meal(d0, ms(t(d0, 11, 30)), MealType.LUNCH, emptyList()))).first.isEmpty()); assertTrue("skipped", said(listOf(lunch(780, Fate.SKIPPED))).first.isEmpty())
        val (l, _) = said(listOf(lunch(900)), log = NudgeLog(sent = mapOf("eat/$d0/${lunch(780).mark}" to ms(t(d0, 13))), last = ms(t(d0, 12)))).let { it }; assertEquals("moved to three after one o'clock was announced", listOf(15), l.map { it.first.hour }) }
    @Test fun theTabletFollowsTheMeal() { val p = listOf("a" to Pill("Iron", times = listOf(PillTime(MealType.LUNCH)))); fun due(m: List<Planned>, meals: List<Meal> = emptyList()) = live(t(d0, 11), t(d0, 17), p, menu = { d -> if (d == d0) m else emptyList() }, meals = meals).first.first().first.let { it.hour * 60 + it.minute }
        assertEquals(930, due(listOf(lunch(900)))); assertEquals("eaten early", 730, due(listOf(lunch(780)), listOf(Meal(d0, ms(t(d0, 11, 50)), MealType.LUNCH, emptyList())))); assertTrue("no lunch is not no tablet", due(listOf(lunch(780, Fate.SKIPPED))) in 780..840) }
    @Test fun quietHours() { val r = listOf(Reminder("water", 1380), Reminder("diet", 0)); val m = { d: Int -> if (d == d0) listOf(Planned(Slot.DINNER, "p/D", PlanMeal(Slot.DINNER, 1350, text = "2 eggs"))) else emptyList() }; val (l, _) = live(t(d0, 21), t(d0 + 1, 5), listOf("a" to at(1380)), menu = m, reminders = r); assertTrue("a medicine is not held back", l.any { it.second.pills.isNotEmpty() }); assertTrue("a meal is", l.none { it.second.eat != null }); assertTrue("and it does not nag at night", l.none { x -> x.second.keys.any { '+' in it } }) }
    @Test fun nothingTwiceInAWeek() { val r = java.util.Random(5); repeat(40) { val p = (0..2).map { i -> "p$i" to at(r.nextInt(1440), "M$i").copy(days = 1 + r.nextInt(127)) }; val (l, _) = live(t(d0, 0), t(d0 + 7, 0), p); val k = l.flatMap { it.second.keys }; assertEquals(k.size, k.distinct().size); for (d in d0 until d0 + 6) for ((id, x) in p) assertEquals("$id on $d", Nudges.runs(x, d), k.any { it.startsWith("pill/$id/$d/") }) } }

    private val home = 12.90 to 77.60; private val work = 12.98 to 77.70
    @Test fun aPlaceWithoutNetwork() { var x = Track(on = true, home = Spot(home.first, home.second), work = Spot(work.first, work.second), at = "home", seen = ms(t(d0, 8, 40)), hand = mapOf(1 to Hand(540, 1020)))
        // No look for hours: nothing is made up, and typed times go on.
        val w = Rhythm.ways(x, t(d0, 13)); assertFalse(w.gone); assertEquals(540, w.leaveHome(d0)); assertNull(w.atWork); x = Rhythm.feed(x, work.first, work.second, 50.0, t(d0, 13)); assertEquals("work", x.at); assertTrue("nobody knows when it was", x.moves.isEmpty())
        assertEquals("a look without a sense says nothing", x, Rhythm.feed(x, Double.NaN, 77.0, 50.0, t(d0, 14))); assertEquals(x, Rhythm.feed(x, home.first, home.second, 9000.0, t(d0, 14))) }
    @Test fun aWrongClockAndPlaces() { val x = Track(on = true, home = Spot(home.first, home.second), work = Spot(work.first, work.second), at = "home", seen = ms(t(d0 + 5, 9))); assertFalse(Rhythm.ways(x, t(d0, 9)).gone); val y = Rhythm.feed(x, work.first, work.second, 50.0, t(d0, 9)); assertTrue(y.moves.isEmpty()); assertEquals(ms(t(d0, 9)), y.seen) }
}
