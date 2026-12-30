package tellyum.core

import kotlinx.serialization.Serializable
import java.time.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * One look at the step counter of the phone. [count] begins at nothing with every start of the phone; [boot] numbers those, [up] is the time since then.
 * [last]: when the last step was, on the clock of [up]; 0 when the phone does not say. [at] is the time of day, [zone] the place.
 */
@Serializable data class StepLook(val count: Long, val up: Long, val at: Long, val boot: Int, val zone: String, val last: Long = 0)

/** What this phone counted on one day, hour by hour. -1 steps: nothing is known of that hour, which is no zero. */
@Serializable data class Hours(val steps: List<Int> = List(24) { -1 }, val seconds: List<Int> = List(24) { 0 }) {
    val count get() = steps.sumOf { maxOf(0, it) }
    fun plus(h: Int, n: Int, time: Int) = Hours(steps.mapIndexed { i, x -> if (i == h) maxOf(0, x) + n else x }, seconds.mapIndexed { i, x -> if (i == h) x + time else x })
    companion object { /** Back from the diary, which keeps the minutes of the whole day only. */ fun of(s: Steps): Hours? { val h = s.hours ?: return null; val time = (s.minutes ?: 0) * 60; val all = h.sumOf { maxOf(0, it) }; return Hours(h, h.map { if (all == 0) 0 else (time.toLong() * maxOf(0, it) / all).toInt() }) } }
}

/** The counter as this phone remembers it between two looks. [days]: those that may still change; [fresh]: those the diary has not got yet. */
@Serializable data class Counter(val on: Boolean = false, val look: StepLook? = null, val days: Map<Int, Hours> = emptyMap(), val fresh: Set<Int> = emptySet(), /** When the diary got it last. */ val wrote: Long = 0, /** A reading below the last look: a slip of the chip, or the counter began anew. The next looks tell. */ val odd: StepLook? = null, /** The first look that gave the same number as the last one. */ val calm: StepLook? = null) {
    /** Look and numbers change together: a phone that goes out in between counts nothing twice. */
    fun note(new: StepLook): Counter {
        val old = look ?: return copy(look = new, odd = null, calm = new)
        // Some chips say 0 or an old number for a moment. Taken for a new beginning, everything since the start of the phone would count again. So a smaller number counts nothing
        // yet; only when the counter goes on from there, at least a minute later and still below the last look, has it begun anew.
        if (new.boot == old.boot && new.up >= old.up && new.count < old.count) { val o = odd?.takeIf { it.boot == new.boot && it.up <= new.up }
            if (o == null || new.count < o.count) return copy(odd = new); if (new.count == o.count || new.up - o.up < 60_000) return copy(odd = o) }
        // The chip reports in bundles: a look may have got a number that was some minutes old, and the steps of those minutes come all at once with the next one. They are no jump then,
        // but belong to the time since that number: since its own time when the chip says it, else since it last changed.
        val since = if (old.last in 1..old.up) old.last else calm?.takeIf { it.boot == old.boot && it.count == old.count }?.up ?: old.up
        val late = old.boot == new.boot && new.count > old.count && since < old.up && new.count - old.count > Walking.most((new.up - old.up) / 1000.0)
        val from = if (late) minOf(old.up - since, Walking.LATE).let { old.copy(up = old.up - it, at = old.at - it) } else old
        val d = HashMap(days); val f = HashSet(fresh)
        Walking.between(from, new).forEach { s -> Walking.spread(s) { day, h, n, time -> d[day] = (d[day] ?: Hours()).plus(h, n, time); f += day } }
        return copy(look = new, days = d, fresh = f, odd = null, calm = if (new.boot == old.boot && new.count == old.count) calm ?: old else new)
    }
    /** Android no longer allows it: what is walked until it does again is not known, and is not counted afterwards either. */
    fun blind() = if (look == null && odd == null && calm == null) this else copy(look = null, odd = null, calm = null)
    /** The diary has everything now. A day stays while steps may still be added to it. */
    fun written(today: Int, at: Long = 0) = copy(days = days.filterKeys { it in today - 1..today + 1 }, fresh = emptySet(), wrote = at)
}

/** How somebody is built, as they picked it from five drawings. Only for a first goal, and for a guess at the weight as long as none is written down. */
enum class Figure(internal val bmi: Double, internal val first: Int) { SLIM(19.5, 8000), MIDDLE(22.5, 7500), STRONG(25.5, 8000), SOFT(27.5, 6500), ROUND(32.0, 5500); val key get() = name.lowercase(); companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } } }

/** The body the numbers are worked out for. [sure]: the weight was written down; [guess]: neither weight nor shape is known. */
data class Walker(val cm: Double, val kg: Double, val sure: Boolean, val guess: Boolean)

/** A day on foot. [kcal] is what walking took beyond resting; [byHand]: this comes from a walk the person wrote down themselves. [room]: what it adds to the goal of the day. */
data class OnFoot(val steps: Int, val km: Double, val kcal: Int, val minutes: Int, val byHand: Boolean, val room: Int, val goal: Int?, val hours: List<Int>?, val counted: Boolean)

/** Steps of the phone, turned into a way and into energy. Everything here is "about". */
object Walking {
    /** Steps a minute at an easy pace: Tudor-Locke and others, Br J Sports Med 2018;52:776. Who made fewer in an hour stood still for a part of it. */ const val EASY = 100.0
    private const val HOUR = 3600.0; private const val FAR = 60 * 86_400_000L

    /** How old a number of the chip may be: a bundle of ten minutes, and some time for the phone to bring it. */ internal const val LATE = 900_000L

    /** More than anybody walks in so many seconds: five steps a second for an hour, three in the long run. */
    fun most(seconds: Double) = 5 * (minOf(seconds, HOUR) + 10) + 3 * (seconds - HOUR).coerceAtLeast(0.0)
    data class Stretch(val from: Long, val to: Long, val steps: Long, val zone: String)

    /** What is known after the look [new], when the one before was [old]. Left out is what the counter cannot know: the time before a restart, and numbers nobody can walk. */
    fun between(old: StepLook, new: StepLook): List<Stretch> {
        val same = old.boot == new.boot && new.up >= old.up
        // Smaller than before: the counter began anew, and all it has is new. Some phones go on counting through a restart: soon after one, a number that is no smaller is taken for that.
        // At worst a few steps are missing then; the other way, everything ever counted would come twice.
        val steps = if (new.count >= old.count && (same || new.up < 3_600_000)) new.count - old.count else new.count
        val span = if (same) new.up - old.up else new.up; val zone = if (same) old.zone else new.zone
        if (span !in 1..FAR || steps < 0 || steps > most(span / 1000.0)) return emptyList()
        // Since the last step nobody has walked.
        val rest = if (steps > 0 && new.last > new.up - span && new.last <= new.up) new.up - new.last else 0L
        val still = if (rest >= 60_000 && steps <= most((span - rest) / 1000.0)) rest else 0L
        return listOfNotNull(Stretch(new.at - span, new.at - still, steps, zone), if (still > 0) Stretch(new.at - still, new.at, 0, zone) else null)
    }

    /** Spreads a stretch over its hours, evenly and without losing a step: day, hour, steps, seconds of walking. */
    fun spread(x: Stretch, put: (Int, Int, Int, Int) -> Unit) {
        val zone = runCatching { ZoneId.of(x.zone) }.getOrDefault(ZoneOffset.UTC); val span = x.to - x.from; if (span <= 0) return
        val pace = maxOf(EASY, x.steps * 60_000.0 / span); var at = x.from; var given = 0L; var timed = 0L
        while (at < x.to) {
            val t = Instant.ofEpochMilli(at).atZone(zone); val end = minOf(x.to, t.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli())
            val steps = x.steps * (end - x.from) / span; val time = (steps * 60 / pace).roundToLong()
            put(t.toLocalDate().toEpochDay().toInt(), t.hour, (steps - given).toInt(), (time - timed).toInt()); given = steps; timed = time; at = end
        }
    }

    /** The profile first; a weight guessed from the picked shape next; else a person in the middle. */
    fun walker(p: Profile, kg: Double?): Walker { val cm = p.heightCm?.takeIf { it in 90.0..250.0 } ?: 165.0; val w = (kg ?: p.startKg)?.takeIf { it in 20.0..300.0 }; val b = Figure.of(p.build); return Walker(cm, w ?: ((b ?: Figure.MIDDLE).bmi * cm * cm / 10_000), w != null, w == null && b == null) }

    /** Metres of one step: 0.414 of the height at an easy pace (a rule of thumb of pedometers), longer with a faster pace, since step length and pace grow together (Sekiya and Nagasaki, Gait & Posture 1998;7:225). */
    fun step(w: Walker, pace: Double = EASY) = w.cm / 100 * 0.414 * (pace / EASY).coerceIn(0.8, 1.5)
    private fun pace(steps: Int, seconds: Int) = if (seconds <= 0) EASY else steps * 60.0 / seconds
    fun metres(steps: Int, seconds: Int, w: Walker) = if (steps <= 0) 0.0 else steps * step(w, pace(steps, seconds))
    /**
     * Net energy, above resting. The walking equation of the American College of Sports Medicine on level ground is VO2 = 3.5 + 0.1 v (ml per kg and minute, v in metres a minute),
     * running above 134 m a minute 3.5 + 0.2 v. The 3.5 is resting and already part of the goal, so only the second part counts; a litre of oxygen stands for 5 kcal.
     */
    fun kcal(steps: Int, seconds: Int, w: Walker): Double { val m = metres(steps, seconds, w); val v = if (seconds <= 0) 0.0 else m / (seconds / 60.0); return m * (if (v > 134) 0.2 else 0.1) * w.kg / 1000 * 5 }

    /**
     * The name of that record, the same each time for a day and a phone. With an account, names are all the server can read: a hash with the phone's random mark in it, which itself
     * is only ever sent encrypted, tells it neither the day nor that this is about steps.
     */
    fun id(day: Int, device: String) = java.security.MessageDigest.getInstance("SHA-256").digest("steps:$day:$device".toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    /** The record for the diary. */
    fun record(day: Int, h: Hours, goal: Int, w: Walker, moves: Moves? = null) = Steps(day, h.count, goal, (0..23).sumOf { kcal(h.steps[it], h.seconds[it], w) }.roundToInt().coerceAtMost(100_000), (0..23).sumOf { metres(h.steps[it], h.seconds[it], w) }.let { (it / 10).roundToInt() / 100.0 }, (h.seconds.sum() / 60.0).roundToInt().coerceAtMost(1440), h.steps, moves?.let { held(it, w) })
    /** What the energy goal already holds of walking, in kcal. A day keeps its own, so that a new weight or level changes no old day. */
    private fun held(m: Moves, w: Walker) = (included(m) * step(w) * 0.1 * w.kg / 1000 * 5).roundToInt()
    /** Several phones of one person were mostly carried together. Adding them up would count a step twice, so the one that counted most speaks for the day. */
    fun one(l: List<Steps>): Steps? = l.maxByOrNull { it.count }
    fun days(l: List<Steps>): Map<Int, Steps> = l.groupBy { it.day }.mapValues { one(it.value)!! }
    /** At least half of the day is known. Days with less would pull every average down. */
    fun whole(s: Steps) = s.hours?.let { h -> h.count { it >= 0 } >= 12 } ?: true

    /**
     * Steps a day that the activity level in the profile already stands for, and with it the energy goal: the lower ends of the classes of Tudor-Locke and Bassett
     * (Sports Med 2004;34:1) and Tudor-Locke and others (Appl Physiol Nutr Metab 2009;34:1). Only what is walked beyond them is new.
     */
    fun included(m: Moves) = when (m) { Moves.LITTLE -> 2500; Moves.SOME -> 5000; Moves.ACTIVE -> 7500; Moves.VERY -> 10_000 }

    /** A day on foot from what the phones counted and what the person wrote down. The same walk is mostly in both, so the larger one counts and never the sum. Null: neither is there. */
    fun day(steps: List<Steps>, moves: List<Activity>, p: Profile, kg: Double?): OnFoot? {
        val s = one(steps); val hand = moves.filter { it.kind == "walk" || it.kind == "run" }; if (s == null && hand.isEmpty()) return null; val w = walker(p, kg)
        val mine = hand.sumOf { it.kcal ?: Targets.burn(it.kind, it.minutes, it.effort, w.kg) ?: 0 }; val phone = s?.kcal ?: 0; val byHand = mine > phone; val all = maxOf(mine, phone)
        val sits = s?.held ?: held(p.moves, w)
        return OnFoot(s?.count ?: 0, if (byHand) maxOf(s?.km ?: 0.0, hand.sumOf { it.km ?: 0.0 }) else s?.km ?: 0.0, all, maxOf(s?.minutes ?: 0, if (byHand) hand.sumOf { it.minutes } else 0), byHand, if (p.stepRoom && !w.guess) (all - sits).coerceAtLeast(0) else 0, s?.goal, s?.hours, s != null)
    }

    // ---------- the goal
    private fun round(x: Double) = (x / 500).roundToInt() * 500
    /** An easy beginning: people gain most up to about 6,000 to 8,000 steps after sixty, 8,000 to 10,000 before (Paluch and others, Lancet Public Health 2022;7:e219). */
    fun first(p: Profile, year: Int): Int { val b = (Figure.of(p.build) ?: Figure.MIDDLE).first; val age = p.birthYear?.let { year - it }; return round(b * (when (p.moves) { Moves.LITTLE -> 0.8; Moves.SOME -> 0.9; Moves.ACTIVE -> 1.0; Moves.VERY -> 1.15 }) - if (age != null && age >= 60) 1000 else 0).coerceAtLeast(3000) }
    /** The goal of [today]: the person's own; else the last one, moved by at most 500 steps after a week that says so. [past]: one record for each day before. */
    fun goal(p: Profile, year: Int, today: Int, past: Collection<Steps>): Int {
        p.stepGoal?.let { return it }; val l = past.filter { it.day < today && it.goal > 0 }.sortedBy { it.day }; val now = l.lastOrNull()?.goal ?: return first(p, year)
        val week = l.filter { it.day >= today - 7 }; if (week.any { it.goal != now } || l.none { it.day <= today - 7 }) return now
        val full = week.filter(::whole).map { it.count }.sorted(); if (full.size < 5) return now; val usual = full[full.size / 2]
        return if (usual >= now && now < 12_000) minOf(now + 500, maxOf(now, round(usual * 1.05))) else if (usual < now * 0.7 && now > 3000) now - 500 else now
    }

    // ---------- what the days say
    /** How many steps there usually are at this time of the day. Null: too few days. */
    fun usual(past: Collection<Steps>, hour: Int, minute: Int): Int? { val l = past.filter { it.hours != null && whole(it) }.sortedBy { it.day }.takeLast(14); return if (l.size < 4) null else l.map { s -> s.hours!!.take(hour).sumOf { maxOf(0, it) } + maxOf(0, s.hours[hour]) * minute / 60.0 }.average().roundToInt() }
    /** Steps on foot beside what was eaten, day by day. [key] chooses the sentence. */
    data class Said(val key: String, val a: Int, val b: Int = 0, val c: Int = 0)
    /** Every sentence needs enough whole days behind it, otherwise there is none. [eaten]: kcal of the days on which something was written down. */
    fun say(past: Collection<Steps>, eaten: Map<Int, Double>): List<Said> = buildList {
        val l = past.filter(::whole).sortedBy { it.day }; val both = l.filter { (eaten[it.day] ?: 0.0) > 0 }
        if (both.size >= 10) { val mid = both.map { it.count }.sorted()[both.size / 2]; val (far, near) = both.partition { it.count >= mid }
            if (far.size >= 4 && near.size >= 4) { val x = far.map { eaten.getValue(it.day) }; val y = near.map { eaten.getValue(it.day) }; fun spread(v: List<Double>) = v.average().let { m -> v.sumOf { (it - m) * (it - m) } / (v.size - 1) } / v.size
                val d = x.average() - y.average(); val clear = abs(d) > 2 * sqrt(spread(x) + spread(y)) && abs(d) >= 50; add(Said(if (!clear) "food_same" else if (d > 0) "food_more" else "food_less", mid, (abs(d) / 10).roundToInt() * 10, both.size)) } }
        if (l.size >= 21) l.groupBy { Math.floorMod(it.day + 3, 7) }.filter { it.value.size >= 3 }.takeIf { it.size == 7 }?.mapValues { e -> e.value.map { it.count }.average() }?.let { m -> val top = m.maxBy { it.value }; if (top.value > 1.2 * m.values.average()) add(Said("weekday", top.key, top.value.roundToInt())) }
        val h = l.filter { it.hours != null }; if (h.size >= 7) { val sum = (0..23).map { i -> h.sumOf { maxOf(0, it.hours!![i]) } }; val all = sum.sum(); val at = (0..22).maxWith(compareBy({ sum[it] + sum[it + 1] }, { sum[it] })); val share = if (all == 0) 0 else (sum[at] + sum[at + 1]) * 100 / all; if (share >= 25) add(Said("hours", at, share)) }
        val g = l.filter { it.goal > 0 }; if (g.size >= 5) { val n = g.count { it.count >= it.goal }; if (n * 3 >= g.size) add(Said("goal", n, g.size)) }
    }
}

/** A question about walking, understood without a model. Null: it is about something else. */
data class StepWish(val what: What, val from: Int, /** Days before today. */ val to: Int, /** "I walked 5000 steps"; with [What.GOAL] the goal that is wished for. */ val told: Int? = null) {
    enum class What { STEPS, ENERGY, WAY, GOAL, BALANCE, TOLD }
    companion object {
        private val STEP = Regex("\\b(foot)?steps?\\b|\\bstep ?count\\b|\\badigal\\b|\\bkaaladi|ஸ்டெப்|அடிகள்|காலடி|(எத்தனை|எவ்வளவு) அடி")
        private val WALK = Regex("\\bwalk(ed|ing|s)?\\b|\\bon foot\\b|\\bnad(a|an|ai)(n?dh?|kk?)?\\w*|\\bnadai\\b|\\bvaaking\\b|நட(ந்த|க்க|ந்து|ப்ப|ை)|வாக்கிங்")
        private val ASKS = Regex("\\bhow (many|much|far|long)\\b|\\bwhat\\b|\\bshow\\b|\\bmy\\b|\\btell me\\b|\\bdid i\\b|\\bhave i\\b|\\bev(a|v)?l(o|ov|avu)\\b|\\bevv?alavu\\b|\\bet?th?ana\\b|\\bethanai\\b|\\benna\\b|எத்தனை|எவ்வளவு|என்ன|எவ்ளோ|\\?")
        private val BURN = Regex("\\bburn(t|ed|ing)?\\b|\\bcalories?\\b|\\bkcal\\b|\\benergy\\b|\\berinj|\\bkara(i|in)j|கலோரி|எரி(த்த|ஞ்ச|ந்த)|கரைஞ்ச|ஆற்றல்")
        private val WAY = Regex("\\bhow far\\b|\\bdistance\\b|\\bkm\\b|\\bkilomet|\\bdh?ooram\\b|தூரம்|கிலோமீட்டர்")
        private val GOAL = Regex("\\bgoal\\b|\\btarget\\b|\\bilakku\\b|இலக்கு"); private val FOOD = Regex("\\beat(en)?\\b|\\bate\\b|\\bfood\\b|\\bminus\\b|\\bleft\\b|\\bnet\\b|\\bsaa?p|\\bmeedh?i\\b|சாப்ப|மீதி|உணவு")
        private val NOT = Regex("\\brecipe|\\bcook|\\bprepar|\\bto make\\b|\\bnext step\\b|\\bstep by step\\b|\\bsteps (to|for|of) (?!today|yesterday|this|my|the (day|week|month))|செய்முறை|சமை|\\bsamai"); private val TIME = Regex("\\d+\\s*(min|minutes?|hours?|hrs?|km|kilomet\\w*|nimi\\w*|mani\\w*)\\b|நிமிட|மணி நேர")
        fun of(text: String): StepWish? { val s = text.lowercase().trim(); if (s.length > 160 || NOT.containsMatchIn(s)) return null
            val step = STEP.containsMatchIn(s); val walk = WALK.containsMatchIn(s); if (!step && !walk) return null; val asks = ASKS.containsMatchIn(s); val words = s.split(Regex("\\s+")).size
            val (from, to) = when { Regex("\\b(last|previous|pona) (week|vaa?ram)\\b|(கடந்த|போன) வார").containsMatchIn(s) -> 13 to 7; Regex("\\bweek|\\bvaa?ra(m|thu)|வார").containsMatchIn(s) -> 6 to 0; Regex("\\bmonth|\\bmaa?sa(m|thu)|\\bmaadh?am|மாத|மாச").containsMatchIn(s) -> 29 to 0; Regex("\\byesterday|\\bnee?th?u\\b|\\bnetru\\b|நேற்று|நேத்து").containsMatchIn(s) -> 1 to 1; else -> 0 to 0 }
            // Somebody tells instead of asking: "I walked 5000 steps". A walk with minutes or kilometres is logged like before.
            val n = Regex("(\\d[\\d,]*)\\s*(foot)?(steps?\\b|adigal|ஸ்டெப்|அடி)").find(s)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
            if (n != null && n in 1..200_000 && !Regex("\\bhow\\b|\\?|எத்தனை|எவ்வளவு|\\bgoal\\b|இலக்கு").containsMatchIn(s)) return if (from == to) StepWish(What.TOLD, from, to, n) else null
            if (TIME.containsMatchIn(s) || !asks && !((step || BURN.containsMatchIn(s)) && words <= 4)) return null
            val what = when { step && GOAL.containsMatchIn(s) -> What.GOAL; BURN.containsMatchIn(s) && FOOD.containsMatchIn(s) || Regex("\\bminus\\b").containsMatchIn(s) -> What.BALANCE; BURN.containsMatchIn(s) -> What.ENERGY; WAY.containsMatchIn(s) -> What.WAY; step -> What.STEPS
                // "Did I eat after the walk?" is about food.
                FOOD.containsMatchIn(s) -> return null; Regex("\\bhow (much|long|many)\\b|\\bdid i walk|\\bhave i walked|evl|evv?al|எவ்").containsMatchIn(s) -> What.STEPS; else -> return null }
            return StepWish(what, from, to, if (what == What.GOAL) Regex("\\d[\\d,]*").findAll(s).mapNotNull { it.value.replace(",", "").toIntOrNull() }.firstOrNull { it in 1000..50_000 } else null) }
    }
}
