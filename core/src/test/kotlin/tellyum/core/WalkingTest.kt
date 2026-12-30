package tellyum.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WalkingTest {
    private val home = "Asia/Kolkata"
    private fun at(s: String, z: String = home) = LocalDateTime.parse(s).atZone(ZoneId.of(z)).toInstant().toEpochMilli()
    private fun day(s: String) = LocalDate.parse(s).toEpochDay().toInt()
    /** The phone started at midnight of 1 March 2026. */
    private fun look(count: Long, time: String, boot: Int = 1, start: String = "2026-03-01T00:00", z: String = home, last: Long = 0) = StepLook(count, at(time, z) - at(start), at(time, z), boot, z, last)
    private fun walk(vararg l: StepLook) = l.fold(Counter(on = true)) { c, x -> c.note(x) }
    private fun Counter.on(d: String) = days[day(d)]?.count
    private val d = "2026-03-02"

    @Test fun theFirstLookKnowsNothingOfBefore() { val c = walk(look(8000, "${d}T09:00")); assertTrue(c.days.isEmpty()); assertEquals(300, c.note(look(8300, "${d}T09:10")).on(d)) }
    @Test fun stepsGoIntoTheirHours() { val c = walk(look(0, "${d}T08:50"), look(1000, "${d}T09:10")); assertEquals(listOf(500, 500), c.days[day(d)]!!.steps.subList(8, 10)); assertEquals("nothing is known of the rest", 22, c.days[day(d)]!!.steps.count { it == -1 }) }
    @Test fun aLongTimeWithoutALookLosesNothing() { val c = walk(look(0, "${d}T08:00"), look(3001, "${d}T18:00")); assertEquals(3001, c.on(d)); assertEquals(300, c.days[day(d)]!!.steps[8]) }
    @Test fun midnightDividesTheDays() { val c = walk(look(0, "${d}T23:50"), look(600, "2026-03-03T00:10")); assertEquals(300, c.on(d)); assertEquals(300, c.on("2026-03-03")); assertEquals(setOf(day(d), day("2026-03-03")), c.fresh) }
    @Test fun afterTheLastStepNobodyWalked() { val end = at("${d}T22:30") - at("2026-03-01T00:00"); val c = walk(look(0, "${d}T22:00"), look(400, "2026-03-03T07:00", last = end)); assertEquals(400, c.on(d)); assertEquals("a night of sleep is a zero, no gap", 0, c.on("2026-03-03")); assertEquals(0, c.days[day("2026-03-03")]!!.steps[3]) }
    @Test fun aRestartBeginsAtNothing() { val c = walk(look(5000, "${d}T08:00"), look(5100, "${d}T08:10"), look(40, "${d}T12:05", boot = 2, start = "${d}T12:00")); assertEquals(140, c.on(d)); assertEquals("while it was off nothing is known", -1, c.days[day(d)]!!.steps[10]) }
    @Test fun aRestartWithMoreStepsThanBefore() { val c = walk(look(100, "${d}T08:00"), look(900, "${d}T12:30", boot = 2, start = "${d}T12:00")); assertEquals("it may have gone on counting: rather too few", 800, c.on(d)); assertEquals("hours later it is a new count", 900, walk(look(100, "${d}T08:00"), look(900, "${d}T15:00", boot = 2, start = "${d}T12:00")).on(d)) }
    @Test fun aPhoneThatCountsOnThroughARestart() { assertEquals(120, walk(look(1300, "${d}T08:00"), look(1400, "${d}T08:10"), look(1420, "${d}T08:20", boot = 2, start = "${d}T08:15")).on(d)) }
    @Test fun aCounterThatBeginsAnewWithoutARestart() { val c = walk(look(5000, "${d}T08:00"), look(20, "${d}T08:05")); assertNull("not yet sure", c.on(d)); assertNull("standing still tells nothing", c.note(look(20, "${d}T08:09")).on(d)); assertEquals(60, c.note(look(60, "${d}T08:10")).on(d)); assertEquals(90, c.note(look(60, "${d}T08:10")).note(look(90, "${d}T08:15")).on(d)) }
    @Test fun aSlipOfTheChipCountsNothingTwice() { val c = walk(look(1300, "${d}T08:00"), look(1400, "${d}T08:10")); assertEquals("nothing for a moment", 150, c.note(look(0, "${d}T08:11")).note(look(1450, "${d}T08:12")).on(d)); assertEquals("an old number", 150, c.note(look(1310, "${d}T08:11")).note(look(1310, "${d}T08:14")).note(look(1450, "${d}T08:20")).on(d))
        val z = c.note(look(0, "${d}T08:11")); assertEquals("two slips within a minute", 150, z.note(z.odd!!.copy(count = 1390, up = z.odd!!.up + 20_000, at = z.odd!!.at + 20_000)).note(look(1450, "${d}T08:12")).on(d)); assertNull(z.note(look(1450, "${d}T08:12")).odd) }
    @Test fun jumpsNobodyCanWalkAreLeftOut() { val c = walk(look(0, "${d}T08:00"), look(90_000, "${d}T08:10"), look(90_100, "${d}T08:12")); assertEquals(100, c.on(d)); assertNull(walk(look(10, "${d}T08:00"), look(20, "${d}T08:00")).on(d)) }
    @Test fun aClockSetByHandMovesNoSteps() { val a = look(0, "${d}T08:00"); val b = a.copy(count = 500, up = a.up + 600_000, at = a.at + 600_000 - 3 * 3_600_000); val c = walk(a, b, b.copy(count = 700, up = b.up + 300_000, at = a.at + 900_000)); assertEquals(700, c.days.values.sumOf { it.count }) }
    @Test fun anotherPlaceCountsByItsOwnClock() { val a = look(0, "${d}T08:00"); val b = a.copy(count = 100, up = a.up + 600_000, at = a.at + 600_000, zone = "Asia/Dubai"); val c = walk(a, b, b.copy(count = 300, up = b.up + 600_000, at = b.at + 600_000)); assertEquals(300, c.on(d)); assertEquals(200, c.days[day(d)]!!.steps[6]) }
    @Test fun summerTimeLosesNothing() { val z = "Europe/Berlin"; val c = walk(look(0, "2026-03-28T20:00", start = "2026-03-01T00:00", z = z), look(7001, "2026-03-29T12:00", z = z)); assertEquals(7001, c.days.values.sumOf { it.count }) }
    @Test fun writtenDaysStayOnlyWhileTheyMayChange() { val c = walk(look(0, "${d}T10:00"), look(9000, "2026-03-05T10:00")); assertEquals(4, c.fresh.size); val w = c.written(day("2026-03-05")); assertEquals(setOf(day("2026-03-04"), day("2026-03-05")), w.days.keys); assertTrue(w.fresh.isEmpty()); assertEquals(w, json.decodeFromString(Counter.serializer(), json.encodeToString(Counter.serializer(), w))) }

    private val me = Profile(heightCm = 165.0, birthYear = 1990, moves = Moves.SOME); private val w = Walking.walker(me, 60.0)
    private fun steps(day: Int, n: Int, goal: Int = 7000, hours: List<Int>? = List(24) { if (it == 7) n else 0 }) = Steps(day, n, goal, (n * Walking.kcal(100, 60, w) / 100).toInt(), n * .000683, n / 100, hours)

    @Test fun energyFollowsTheFormula() {
        // 6000 easy steps of 68.3 cm are 4.1 km; 0.1 ml of oxygen a metre and kilo, 5 kcal a litre: half a kcal for each kilo and kilometre.
        assertEquals(4098.6, Walking.metres(6000, 3600, w), .1); assertEquals(4.0986 * 60 / 2, Walking.kcal(6000, 3600, w), .01)
        assertEquals("the same as the older estimate by minutes, about", Targets.burn("walk", 60, 2, 60.0)!!.toDouble(), Walking.kcal(6600, 3600, w), 25.0)
        assertTrue("running takes more", Walking.kcal(9600, 3600, w) > 1.5 * Walking.kcal(6000, 3600, w)); assertEquals(0.0, Walking.kcal(0, 0, w), 0.0) }
    @Test fun whoIsWalking() { assertTrue(Walking.walker(Profile(), null).guess); assertFalse(Walking.walker(Profile(build = "round"), null).guess); assertFalse(Walking.walker(Profile(build = "round"), null).sure); assertEquals(60.0, w.kg, 0.0); assertTrue(w.sure); assertTrue(Walking.walker(Profile(build = "round"), null).kg > Walking.walker(Profile(build = "slim"), null).kg); assertTrue(Walking.walker(Profile(build = "??", heightCm = 9.0), 9999.0).guess) }

    @Test fun twoPhonesAreNotAddedUp() { val l = listOf(steps(1, 6000), steps(1, 5400), steps(2, 100)); assertEquals(6000, Walking.day(l.filter { it.day == 1 }, emptyList(), me, 60.0)!!.steps); assertEquals(mapOf(1 to 6000, 2 to 100), Walking.days(l).mapValues { it.value.count }) }
    @Test fun aWalkWrittenByHandIsNotAddedOnTop() {
        val s = listOf(steps(1, 8000)); val phone = s[0].kcal!!; val walk = Activity(1, 0, "walk", 30, kcal = 75); val gym = Activity(1, 0, "gym", 60, kcal = 300)
        val x = Walking.day(s, listOf(walk, gym), me, 60.0)!!; assertEquals(phone, x.kcal); assertFalse(x.byHand); assertEquals(8000, x.steps)
        val y = Walking.day(listOf(steps(1, 500)), listOf(walk), me, 60.0)!!; assertEquals("the phone stayed at home", 75, y.kcal); assertTrue(y.byHand)
        assertNull(Walking.day(emptyList(), listOf(gym), me, 60.0)); assertFalse(Walking.day(emptyList(), listOf(walk), me, 60.0)!!.counted) }
    @Test fun whatSitsInTheGoalAddsNoRoom() {
        fun room(n: Int, p: Profile = me, kg: Double? = 60.0) = Walking.day(listOf(steps(1, n)), emptyList(), p, kg)!!.room
        assertEquals("the goal already counts on 5,000 steps", 0, room(5000)); assertEquals(62.0, room(8000).toDouble(), 2.0); assertTrue(room(8000, me.copy(moves = Moves.LITTLE)) > room(8000)); assertEquals(0, room(8000, me.copy(moves = Moves.VERY)))
        assertEquals("switched off", 0, room(12_000, me.copy(stepRoom = false))); assertEquals("nothing is added for a body nobody knows", 0, room(12_000, Profile(), null)) }

    @Test fun theGoalFollowsTheWeeksGently() {
        val first = Walking.first(me, 2026); assertEquals(7000, first); assertTrue(Walking.first(me.copy(birthYear = 1950), 2026) < first); for (b in Figure.entries) for (m in Moves.entries) assertTrue(Walking.first(Profile(build = b.key, moves = m), 2026) in 3000..10_000)
        fun week(n: Int, days: Int = 7, goal: Int = 7000) = (100 - days until 100).map { steps(it, n, goal) }
        fun goal(l: List<Steps>, p: Profile = me) = Walking.goal(p, 2026, 100, l)
        assertEquals(7000, goal(emptyList())); assertEquals("a week first", 7000, goal(week(12_000, 6))); assertEquals("never more than 500 at once", 7500, goal(week(12_000))); assertEquals(6500, goal(week(2000))); assertEquals("nearly there is fine", 7000, goal(week(6200)))
        assertEquals("it moved this week", 7500, goal(week(12_000, 10).map { if (it.day > 96) it.copy(goal = 7500) else it })); assertEquals(3000, goal(week(100, goal = 3000))); assertEquals("high enough", 12_000, goal(week(20_000, goal = 12_000)))
        assertEquals("the person's own word", 9000, goal(week(100), me.copy(stepGoal = 9000))); assertEquals("half known days say nothing", 7000, goal(week(2000).map { it.copy(hours = List(24) { h -> if (h < 8) 0 else -1 }) })) }

    @Test fun sentencesNeedEnoughDays() {
        fun l(n: Int) = (0 until n).map { steps(it, if (it % 2 == 0) 9000 else 4000) }
        fun eaten(n: Int, more: Double) = (0 until n).associateWith { 1800.0 + (it % 3) * 20 + if (it % 2 == 0) more else 0.0 }
        fun keys(x: List<Walking.Said>) = x.map { it.key }
        assertFalse(keys(Walking.say(l(9), eaten(9, 300.0))).any { it.startsWith("food") }); val m = Walking.say(l(14), eaten(14, 300.0)).first { it.key == "food_more" }; assertEquals(300.0, m.b.toDouble(), 20.0); assertTrue("food_same" in keys(Walking.say(l(14), eaten(14, 10.0)))); assertTrue("food_less" in keys(Walking.say(l(14), eaten(14, -300.0))))
        assertTrue("hours" in keys(Walking.say(l(7), emptyMap()))); assertTrue(Walking.say(l(3), emptyMap()).isEmpty()); assertNull(Walking.usual(l(3), 9, 0)); assertEquals(6500, Walking.usual(l(6), 9, 0))
        val sunday = (0 until 28).map { steps(it, if (Math.floorMod(it + 3, 7) == 6) 9000 else 4000) }; assertEquals(6, Walking.say(sunday, emptyMap()).first { it.key == "weekday" }.a) }

    @Test fun theRecordIsLetInAndOldOnesToo() {
        fun ok(b: Steps) = Record("steps:1:abc", b, 1, 1, "A").sane()
        assertTrue(ok(steps(1, 9000))); assertTrue(ok(Steps(1, 5, 0))); assertFalse(ok(Steps(1, 5, 0, hours = List(23) { 0 }))); assertFalse(ok(Steps(1, 5, 0, hours = List(24) { -7 }))); assertFalse(ok(Steps(1, 5, 0, minutes = 9999)))
        val r = Walking.record(1, Hours().plus(9, 3000, 1800), 7000, w); assertEquals(3000, r.count); assertEquals(30, r.minutes); assertEquals(2.05, r.km!!, .01); assertEquals(61, r.kcal) }

    @Test fun questions() {
        fun of(s: String) = StepWish.of(s)
        fun what(s: String) = of(s)?.what
        val S = StepWish.What.STEPS; val E = StepWish.What.ENERGY
        for (s in listOf("how many steps today", "How many steps did I walk today?", "steps today", "my steps", "how many steps in the last month", "how much did I walk today", "innaikku evlo steps", "ethana steps nadanthen", "இன்று எத்தனை அடிகள்?", "எத்தனை ஸ்டெப் நடந்தேன்")) assertEquals(s, S, what(s))
        for (s in listOf("how much did I burn walking this week", "calories burned walking", "how many calories did I burn walking today?", "walking la evlo calorie burn aachu", "நடந்து எவ்வளவு கலோரி எரிந்தது")) assertEquals(s, E, what(s))
        assertEquals(6 to 0, of("how much did I burn walking this week")!!.let { it.from to it.to }); assertEquals(1 to 1, of("how many steps yesterday")!!.let { it.from to it.to }); assertEquals(13 to 7, of("how many steps last week")!!.let { it.from to it.to }); assertEquals(6, of("indha vaaram ethana steps")!!.from); assertEquals(6, of("இந்த வாரம் எத்தனை அடிகள்")!!.from); assertEquals(29, of("steps this month")!!.from)
        assertEquals(StepWish.What.WAY, what("how far did I walk today")); assertEquals(StepWish.What.GOAL, what("what is my step goal")); assertEquals(8000, of("set my step goal to 8000")!!.told); assertEquals(StepWish.What.BALANCE, what("how many calories are left after walking, what did i eat minus steps"))
        assertEquals(5000, of("I walked 5,000 steps today")!!.told); assertEquals(StepWish.What.TOLD, what("I walked 5000 steps"))
        for (s in listOf("I walked 30 minutes", "3 idli and sambar", "how do I cook sambar step by step", "what are the steps to make dosa", "I walked for half an hour", "went for a walk after dinner and ate 2 dosas", "2 km walk", "how much protein today", "I burnt the dosa", "இட்லி சாப்பிட்டேன்", "30 நிமிடம் நடந்தேன்", "what did I eat after the walk?")) assertNull(s, of(s)) }

    @Test fun backFromTheDiaryTheDayGoesOn() { val h = Hours().plus(6, 3000, 1800).plus(9, 1000, 600); val w = Walking.walker(Profile(heightCm = 160.0), 60.0); val r = Walking.record(9, h, 7000, w); assertEquals(h, Hours.of(r)); assertEquals(4500, Hours.of(r)!!.plus(10, 500, 300).count); assertNull(Hours.of(r.copy(hours = null))) }
    @Test fun theNameOfARecordTellsNothing() { val a = Walking.id(20_500, "phone-a"); assertEquals(a, Walking.id(20_500, "phone-a")); assertTrue(Regex("[0-9a-f]{32}").matches(a)); assertEquals(3, setOf(a, Walking.id(20_501, "phone-a"), Walking.id(20_500, "phone-b")).size) }
    @Test fun aBundleThatComesLateIsNoJump() { val c = walk(look(0, "${d}T08:00"), look(500, "${d}T08:10"), look(500, "${d}T08:20")); assertEquals("a number ten minutes old, then all of it", 1500, c.note(look(1500, "${d}T08:20").let { it.copy(up = it.up + 1000, at = it.at + 1000) }).on(d))
        assertEquals("nobody walks that much in the time", 500, c.note(look(9000, "${d}T08:21")).on(d)); val night = walk(look(0, "${d}T00:00"), look(0, "${d}T04:00"), look(0, "${d}T08:00")); assertEquals("a quiet night makes no jump believable", 0, night.note(look(20_000, "${d}T08:01")).on(d)) }

    // ---------- the round of rare cases
    @Test fun aFirstDayFromTheAfternoonPullsNothingDown() { val c = walk(look(9000, "${d}T15:00"), look(9400, "${d}T23:59")); val r = Walking.record(day(d), c.days[day(d)]!!, 7000, w); assertEquals(400, r.count); assertFalse(Walking.whole(r))
        val l = (1..7).map { steps(it, 7200) } + r.copy(day = 8); assertEquals("only whole days speak", 7500, Walking.goal(me, 2026, 9, l.map { it.copy(goal = 7000) })); assertTrue(Walking.say(listOf(r), mapOf(r.day to 2000.0)).isEmpty()) }
    @Test fun daysWithoutTheAppKeepEveryStep() { val c = walk(look(100, "${d}T20:00"), look(21_100, "2026-03-05T20:00")); assertEquals(21_000, c.days.values.sumOf { it.count }); assertEquals(7000, c.on("2026-03-03")); assertEquals(4, c.fresh.size); assertEquals(1, c.fresh.count { c.days[it]!!.steps.first() == -1 }) }
    @Test fun whatIsWalkedWithoutLeaveIsNotCounted() { val c = walk(look(0, "${d}T08:00"), look(500, "${d}T08:10")).blind(); assertEquals(500, c.note(look(3500, "${d}T09:00")).on(d)); assertEquals(600, c.note(look(3500, "${d}T09:00")).note(look(3600, "${d}T09:05")).on(d)) }
    @Test fun oldDaysKeepTheirNumbers() { val r = Walking.record(1, Hours().plus(9, 9000, 5400), 7000, w, Moves.SOME); val a = Walking.day(listOf(r), emptyList(), me, 60.0)!!; assertTrue(a.room > 0)
        assertEquals("heavier, another shape, another level", a, Walking.day(listOf(r), emptyList(), me.copy(moves = Moves.VERY, build = "round", heightCm = 180.0), 95.0)); assertEquals("a record from before knows no better", 0, Walking.day(listOf(r.copy(held = null)), emptyList(), me.copy(moves = Moves.VERY), 60.0)!!.room) }
    @Test fun aHugeDayStaysAValidRecord() { fun ok(h: Hours) = Record("a", Walking.record(day(d), h, 7000, Walker(200.0, 300.0, true, false), Moves.VERY), 1, 1, "A").sane()
        val c = walk(look(0, "${d}T00:00"), look(180_000, "${d}T23:59")); assertEquals(180_000, c.on(d)); assertTrue(ok(c.days[day(d)]!!)); assertTrue("the clock went back again and again", ok(Hours(List(24) { 20_000 }, List(24) { 9000 }))) }
    @Test fun leavingAnOwnGoalGoesOnFromThere() { val l = (1..8).map { steps(it, 9500, goal = 9000) }; assertEquals(9000, Walking.goal(me.copy(stepGoal = 9000), 2026, 9, l)); assertEquals(9500, Walking.goal(me, 2026, 9, l)); assertEquals(19_500, Walking.goal(me, 2026, 9, l.map { it.copy(goal = 20_000) })) }
    @Test fun flyingWestLivesHoursTwice() { val a = look(0, "${d}T14:00"); val b = a.copy(count = 600, up = a.up + 3_600_000, at = a.at + 3_600_000, zone = "America/New_York"); val c = walk(a, b, b.copy(count = 1200, up = b.up + 3_600_000, at = b.at + 3_600_000)); assertEquals(1200, c.on(d)); assertEquals("at home until then", 600, c.days[day(d)]!!.steps[14]); assertEquals(600, c.days[day(d)]!!.steps.take(12).sumOf { maxOf(0, it) }) }
    @Test fun aShapeAloneIsEnoughForRoom() { val s = listOf(steps(1, 12_000).copy(held = null)); assertEquals(0, Walking.day(s, emptyList(), Profile(), null)!!.room); assertTrue(Walking.day(s, emptyList(), Profile(build = "soft"), null)!!.room > 0); assertTrue("a slip of the pen is no weight", Walking.walker(Profile(), 6.0).guess) }
    @Test fun aLateNumberThatHadAlreadyRisen() { val start = at("2026-03-01T00:00"); val c = walk(look(500, "${d}T10:10"), look(700, "${d}T10:20", last = at("${d}T10:11:50") - start), look(1500, "${d}T10:20:01", last = at("${d}T10:20:01") - start)); assertEquals(1000, c.on(d))
        assertEquals("a jump is still a jump", 200, walk(look(500, "${d}T10:10"), look(700, "${d}T10:20", last = at("${d}T10:11:50") - start), look(9000, "${d}T10:20:01")).on(d)) }
}
