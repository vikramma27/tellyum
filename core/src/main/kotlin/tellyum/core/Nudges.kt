package tellyum.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/** What was said already. Kept on this phone only. */
@Serializable data class NudgeLog(
    /** What was announced, and when. */ val sent: Map<String, Long> = emptyMap(), /** What the person wants to hear about again, and when. */ val later: Map<String, Long> = emptyMap(),
    /** When the app last looked. What came into being after its own time is not announced any more. */ val last: Long? = null, /** A day the person does not go out. */ val off: Int? = null,
) {
    fun said(keys: Collection<String>, now: Long) = copy(sent = sent + keys.associateWith { now }, later = later - keys.map(Nudges::plain).toSet())
    fun seen(now: Long): NudgeLog { val old = now - 15L * 86_400_000; return copy(last = now, sent = sent.filterValues { it > old }, later = later.filterValues { it > old }) }
    /** The clock was ahead and was put right: what was said "later than now" would keep the real day silent. */
    fun sane(now: Long): NudgeLog { val soon = now + 10 * 60_000L; return copy(sent = sent.filterValues { it <= soon }, later = later.filterValues { it <= soon + Nudges.LATER * 60_000L }, last = last?.coerceAtMost(now)) }
    /** As if these had never been announced. */ fun forget(keys: Set<String>) = copy(sent = sent.filterKeys { Nudges.plain(it.removePrefix("hush/")) !in keys }, later = later - keys)
    /** A medicine entered at noon is not announced for the morning. */ fun hush(l: List<Due>, now: Long) = copy(sent = sent + l.associate { "hush/${it.key}" to now })
    /** Medicines to hear about again at [at]. */ fun again(keys: Collection<String>, at: Long) = copy(later = later + keys.map(Nudges::plain).associateWith { at })
}

/** When somebody goes and comes. Learnt or typed; everything may be unknown. */
class Ways(
    /** Minute of the day somebody usually leaves home on a day, null: stays or not known. */ val leaveHome: (Int) -> Int? = { null }, /** The same for the way home from work. */ val leaveWork: (Int) -> Int? = { null },
    /** Has left for the day already. */ val gone: Boolean = false, /** Left work today at this minute. */ val leftWork: Int? = null, /** Was at work today; null when nobody looks. */ val atWork: Boolean? = null,
)

/** One medicine at one time of one day. */
data class Due(val id: String, val pill: Pill, val time: PillTime, val day: Int, /** Days in a row without it, up to yesterday. */ val missed: Int = 0, /** The person said so about each of them; otherwise there is only no tick. */ val told: Boolean = false) { val key get() = "pill/$id/$day/${time.key}" }

sealed interface Part {
    /** [again]: asked once before. */ data class Take(val pills: List<Due>, val again: Boolean) : Part
    /** Leaves at [minute]; takes along what is needed before the way back. */ data class Leave(val day: Int, val minute: Int, val carry: List<Due>, val food: List<Planned>) : Part
    data class Eat(val day: Int, val meal: Planned) : Part
    /** What the next day brings, in time to buy or to cook it. [out]: the person is still at work or on the way. */ data class Tomorrow(val day: Int, val meals: List<Planned>, val out: Boolean) : Part
    /** breakfast, lunch, dinner or weight. */ data class Note(val kind: String) : Part
    /** A glass of water. [asked]: how often today without a glass since. [left]: millilitres to the goal, or to two litres when there is none. */ data class Drink(val day: Int, val nth: Int, val asked: Int, val left: Int, /** Far behind the hour. */ val behind: Boolean) : Part
}
/** A time on the clock. Times of one medicine are told apart by meal and side, so a second one in the same part of the day gets a free place; null when all are in use. */
fun pillAt(minute: Int, meal: MealType, used: Collection<String>): PillTime? = (listOf(meal) + MealType.entries).distinct().flatMap { listOf(PillTime(it, false, minute), PillTime(it, true, minute)) }.firstOrNull { it.key !in used }

/** One message. Things that come close together share it. */
data class Nudge(val tag: String, val keys: List<String>, val parts: List<Part>) {
    /** The medicines the buttons are about. */ val pills get() = parts.filterIsInstance<Part.Take>().flatMap { it.pills }
    val eat get() = parts.filterIsInstance<Part.Eat>().singleOrNull(); val leave get() = parts.filterIsInstance<Part.Leave>().firstOrNull(); val drink get() = parts.filterIsInstance<Part.Drink>().singleOrNull()
}

/** Everything the decision needs, and nothing that asks the phone. */
class World(
    val now: ZonedDateTime, val menu: (Int) -> List<Planned> = { emptyList() }, val pills: List<Pair<String, Pill>> = emptyList(), /** Of the last two weeks. */ val doses: List<Dose> = emptyList(), /** Of yesterday and today. */ val meals: List<Meal> = emptyList(),
    val waterMl: Int = 0, val waterGoal: Int? = null, val lastWater: Long? = null, val weighed: Boolean = false, val reminders: List<Reminder> = emptyList(), val log: NudgeLog = NudgeLog(), val ways: Ways = Ways(),
    val glassMl: Int = 250, /** Days of the last week on which water was written down. */ val drank: Set<Int> = emptySet(), /** Reminders nobody asked for: they are on by themselves and step back when they are not wanted. */ val auto: Set<String> = emptySet(),
) { val today = now.toLocalDate().toEpochDay().toInt() }

/**
 * Decides what to say now and when to look again. Knows nothing about Android and changes nothing.
 * Medicines are never held back by a limit or by the night. Whatever is written down already is never mentioned.
 */
object Nudges {
    class Answer(val now: List<Nudge>, /** When something comes next. */ val next: Instant?, /** When a medicine or a departure comes next; this one should be on time. */ val exact: Instant?)

    /** Messages a day without a medicine in them. */ const val LIMIT = 8
    /** Minutes before leaving home. */ const val LEAD = 20
    const val AGAIN = 60; const val LATER = 30; const val EVENING = 19 * 60; const val NIGHT = 22 * 60; const val MORNING = 6 * 60 + 30
    private const val NEAR = 25; private const val PATIENCE = 240

    /** Water: how long after a glass or a question the next question may come at the earliest, and when it is enough for the day. */
    const val PLENTY = 2000; private const val SIP = 75; private val patience = listOf(75, 100, 160); private const val GLASSES = 7
    /** What speaks up although nobody asked for it, until it is switched off. The times are late enough that most people have written the meal down by then. */
    val usualOnes = listOf(Reminder("water", 0), Reminder("breakfast", 9 * 60 + 45, asks = true), Reminder("lunch", 14 * 60 + 15, asks = true), Reminder("dinner", 21 * 60 + 15, asks = true))
    /** The reminders of a person together with those that are on by themselves, and which those are. */
    fun complete(l: List<Reminder>): Pair<List<Reminder>, Set<String>> { val more = usualOnes.filter { u -> l.none { it.kind == u.kind } }; return l + more to more.map { it.kind }.toSet() }

    fun plain(key: String) = key.substringBefore('+').substringBefore('@')
    private fun at(w: World, day: Int, minute: Int): ZonedDateTime = LocalDate.ofEpochDay(day.toLong()).atStartOfDay().plusMinutes(minute.toLong()).atZone(w.now.zone)
    private fun bit(day: Int) = 1 shl LocalDate.ofEpochDay(day.toLong()).dayOfWeek.value - 1

    /** Some kinds are on until switched off, because they only speak when there is something the person entered. */
    private val always = setOf("pills", "leave", "tomorrow")
    fun on(l: List<Reminder>, kind: String) = l.firstOrNull { it.kind == kind }?.on ?: (kind in always)
    private fun night(l: List<Reminder>) = (l.firstOrNull { it.kind == "night" }?.minute ?: NIGHT) to (l.firstOrNull { it.kind == "morning" }?.minute ?: MORNING)
    fun quiet(l: List<Reminder>, minute: Int): Boolean { val (a, b) = night(l); val m = Math.floorMod(minute, 1440); return if (a > b) m >= a || m < b else m in a until b }

    private val usual = mapOf(MealType.BREAKFAST to 510, MealType.MORNING_SNACK to 660, MealType.LUNCH to 795, MealType.EVENING_SNACK to 1020, MealType.DINNER to 1230, MealType.OTHER to 1290)
    private val kinds = mapOf(MealType.BREAKFAST to "breakfast", MealType.LUNCH to "lunch", MealType.DINNER to "dinner")
    fun minute(p: Planned) = p.meal?.takeIf { it.slot == p.slot }?.start ?: p.slot.minute
    /** When a medicine is due: around the meal of that day, or at its own time. */
    fun minute(t: PillTime, menu: List<Planned>, reminders: List<Reminder>): Int { t.minute?.let { return it }; if (t.meal == MealType.OTHER) return usual.getValue(t.meal)
        val meal = menu.firstOrNull { it.open && it.slot.meal == t.meal }?.let(::minute) ?: /* When a forgotten meal is asked for by itself is not when it is eaten: a tablet never waits for that. */ reminders.firstOrNull { r -> r.kind == kinds[t.meal] && !r.asks }?.minute ?: usual.getValue(t.meal); return if (t.before) maxOf(0, meal - 20) else minOf(1439, meal + 30) }

    fun runs(p: Pill, day: Int) = p.on && p.days and bit(day) != 0 && (p.from == null || day >= p.from) && (p.to == null || day <= p.to)
    fun answer(doses: List<Dose>, id: String, day: Int, key: String) = doses.filter { it.pill == id && it.day == day && it.at == key }.maxByOrNull { it.time }
    /** All medicines of a day in the order of the day. */
    fun day(pills: List<Pair<String, Pill>>, day: Int, menu: List<Planned>, reminders: List<Reminder>) = pills.filter { runs(it.second, day) }.flatMap { (id, p) -> p.times.distinctBy { it.key }.map { Due(id, p, it, day) } }.sortedBy { minute(it.time, menu, reminders) }

    fun eaten(p: Planned, meals: List<Meal>): Boolean = meals.any { if (it.plan != null) it.plan == p.tag else p.slot.meal != MealType.OTHER && it.type == p.slot.meal }

    /** Days in a row without the medicine. A day without an answer only counts when the app had asked. */
    fun missed(w: World, d: Due): Pair<Int, Boolean> { var n = 0; var told = true; for (k in d.day - 1 downTo d.day - 14) { if (!runs(d.pill, k)) continue; val a = answer(w.doses, d.id, k, d.time.key); if (a?.taken == true) break; if (a == null) { val key = "pill/${d.id}/$k/${d.time.key}"; if (key !in w.log.sent) break; told = false }; n++ }; return n to (told && n > 0) }

    private class Want(val key: String, val due: ZonedDateTime, val until: ZonedDateTime, val part: Part, /** Still counts when it came into being late. */ val late: Boolean = false, /** How many minutes it may come early to share a message. */ val early: Int = NEAR, /** When it was due at first. */ val first: ZonedDateTime = due, /** Said together with it. */ val more: List<String> = emptyList()) { val medicine = part is Part.Take || part is Part.Leave && part.carry.isNotEmpty() || more.isNotEmpty() }

    private fun open(w: World, day: Int, menu: List<Planned>) = day(w.pills, day, menu, w.reminders).filter { answer(w.doses, it.id, day, it.time.key) == null }

    private fun wants(w: World, day: Int, limit: Boolean): List<Want> {
        val r = w.reminders; val out = ArrayList<Want>(); val menu = w.menu(day); val meals = w.meals.filter { it.day == day }; val now = w.now; val here = day == w.today; val bits = bit(day); fun say(k: String) = on(r, k) && (r.firstOrNull { it.kind == k }?.days ?: 127) and bits != 0
        val open = if (on(r, "pills")) open(w, day, menu) else emptyList()
        fun due(d: Due): Int { val m = minute(d.time, menu, r); if (d.time.minute != null || d.time.before) return m
            // Eaten earlier than usual: "after breakfast" comes earlier, too.
            val ate = meals.filter { it.type == d.time.meal }.maxOfOrNull { val t = Instant.ofEpochMilli(it.time).atZone(now.zone); if (t.toLocalDate().toEpochDay().toInt() == day) t.hour * 60 + t.minute else 1440 } ?: return m; return minOf(m, ate + 15) }
        fun full(d: Due) = missed(w, d).let { (n, t) -> d.copy(missed = n, told = t) }

        // Leaving home: everything for the way in one message.
        val go = w.ways.leaveHome(day)?.takeIf { say("leave") && w.log.off != day && !(here && w.ways.gone) }; var pulled = emptySet<String>()
        if (go != null) { val start = maxOf(0, go - LEAD); val end = at(w, day, go + 10); val back = (w.ways.leaveWork(day)?.takeIf { it > go } ?: (go + 540)) + 30
            if ("leave/$day" !in w.log.sent && now < end) { val take = open.filter { val m = due(it); if (it.time.minute != null) m in start - 10..start + 10 || m < start && it.key in w.log.sent else m in start - 10..go + 30 || m < start && it.key in w.log.sent }; val carry = open.filter { it !in take && due(it) in go + 1..back }
                val food = menu.filter { it.open && (it.meal != null || it.own != null) && !eaten(it, meals) && minute(it) in go + 1..back && it.slot.meal in setOf(MealType.MORNING_SNACK, MealType.LUNCH) }
                pulled = take.map { it.key }.toSet(); if (take.isNotEmpty() || carry.isNotEmpty() || food.isNotEmpty()) out += Want("leave/$day", at(w, day, start), end, Part.Leave(day, go, carry.map(::full), food), early = 0, more = take.map { if (it.key in w.log.sent) it.key + "+" else it.key }) } }

        for (d in open) { val m = due(d); val first = at(w, day, m); val next = d.pill.times.filter { it.key != d.time.key }.map { minute(it, menu, r) }.filter { it > m }.minOrNull(); val until = at(w, day, minOf(m + PATIENCE, next ?: Int.MAX_VALUE)); val sent = w.log.sent[d.key]; val wish = w.log.later[d.key]
            if (wish != null) { val t = Instant.ofEpochMilli(wish).atZone(now.zone); val k = "${d.key}@$wish"; out += Want(k, t, t.plusMinutes(180), Part.Take(listOf(full(d)), true), late = true, early = 5, first = first); continue }
            if (d.key in pulled || "hush/${d.key}" in w.log.sent) continue
            if (sent == null) out += Want(d.key, first, until, Part.Take(listOf(full(d)), false), late = true, early = if (d.time.before && d.time.minute == null) NEAR else 10)
            else { val t = Instant.ofEpochMilli(sent).atZone(now.zone).plusMinutes(AGAIN.toLong()); if (w.log.sent.keys.none { it.startsWith(d.key + "@") } && !quiet(r, t.hour * 60 + t.minute)) out += Want(d.key + "+", t, maxOf(until, t.plusMinutes(60)), Part.Take(listOf(full(d)), true), late = true, early = 5, first = first) } }
        if (!limit) return out

        // Tomorrow, early enough to buy what is missing: before leaving work, otherwise in the evening.
        if (say("tomorrow")) { val l = w.menu(day + 1).filter { it.open && it.slot.meal in setOf(MealType.BREAKFAST, MealType.MORNING_SNACK, MealType.LUNCH) && (it.meal != null || it.own != null) }; if (l.isNotEmpty()) { val left = if (here) w.ways.leftWork?.takeIf { it >= 720 } else null; val work = w.ways.leaveWork(day)?.takeIf { it >= 720 && w.log.off != day && !(here && w.ways.atWork == false) }; val evening = r.firstOrNull { it.kind == "tomorrow" }?.minute ?: EVENING; val (a, _) = night(r); val end = if (a > 720) a else 1439; val m = minOf(left ?: work?.minus(30) ?: evening, end - 30)
            out += Want("tomorrow/$day", at(w, day, m), at(w, day, minOf(m + 180, end)), Part.Tomorrow(day + 1, l, left != null || work != null), late = left != null) } }
        // At the table.
        val table = menu.filter { it.open && (it.meal != null || it.own != null) }
        if (say("diet")) for (p in table) { val m = minute(p); if (!eaten(p, meals) && !quiet(r, m)) { val k = "eat/$day/${p.mark}"; /* Moved to later after it was announced: once more at its new time. */ val moved = w.log.sent[k]?.let { at(w, day, m).toInstant().toEpochMilli() - it > (NEAR + 5) * 60_000L } == true; out += Want(if (moved) "$k@$m" else k, at(w, day, m), at(w, day, m + 60), Part.Eat(day, p)) } }
        for ((type, k) in kinds) { val x = r.firstOrNull { it.kind == k } ?: continue; if (k in w.auto && (ignored(w, k, day) || quiet(r, x.minute)) || !say(k) || meals.any { it.type == type } || menu.any { it.slot.meal == type && (say("diet") || !it.open) }) continue; /* What nobody asked for never rings into the night, not even when the phone was off until then. */ val late = night(r).first; out += Want("$k/$day", at(w, day, x.minute), at(w, day, (x.minute + 120).let { if (k in w.auto && late > x.minute) minOf(it, late) else it }), Part.Note(k)) }
        if (say("water")) drink(w, day)?.let { out += it }
        r.firstOrNull { it.kind == "weight" }?.takeIf { say("weight") }?.let { x -> if (!(here && w.weighed)) out += Want("weight/$day", at(w, day, x.minute), at(w, day, x.minute + 240), Part.Note("weight")) }
        return out
    }

    /** Asked on three of the last six days and never used: then only every third day. */
    private fun ignored(w: World, k: String, day: Int) = (1..6).count { "$k/${day - it}" in w.log.sent } >= 3 && (1..2).any { "$k/${day - it}" in w.log.sent }

    /** The next question about water. The goal is spread over the waking hours, and it is asked when the glasses fall behind the clock: not after a glass, less often when nobody answers, never at night, and no more once it is enough. */
    private fun drink(w: World, day: Int): Want? { val (late, early) = night(w.reminders); val start = (if (early < 720) early else MORNING) + 75; val end = (if (late > 720) late else NIGHT) - 45; if (end - start < 240) return null
        val here = day == w.today; val goal = (w.waterGoal ?: PLENTY).coerceAtLeast(500); val had = if (here) w.waterMl else 0; if (had >= goal) return null
        fun minute(ms: Long) = Instant.ofEpochMilli(ms).atZone(w.now.zone).let { if (it.toLocalDate().toEpochDay().toInt() == day) it.hour * 60 + it.minute else null }
        val mine = w.log.sent.filterKeys { it.startsWith("water/$day/") }; val last = w.lastWater?.takeIf { here }?.let(::minute); val open = mine.values.filter { it > (w.lastWater?.takeIf { here } ?: 0L) }; val n = mine.size
        // Whoever does not write water down is asked once a day, not seven times.
        val lazy = "water" in w.auto && (1..3).all { k -> w.log.sent.keys.any { it.startsWith("water/${day - k}/") } && day - k !in w.drank } && had == 0
        val key = "water/$day/$n"; val part = { m: Int -> Part.Drink(day, n, open.size, goal - had, had < goal * .5 * (m - start) / (end - start)) }
        val wish = w.log.later.entries.firstOrNull { it.key.startsWith("water/$day/") && open.isNotEmpty() && it.value > w.now.toInstant().toEpochMilli() - 80 * 60_000L }
        if (wish != null) { val m = minute(wish.value) ?: return null; return if (quiet(w.reminders, m)) null else Want("${wish.key}@${wish.value}", at(w, day, m), at(w, day, minOf(m + 90, end + 45)), part(m), late = true) }
        if (n >= (if (lazy) 1 else GLASSES) || open.size >= patience.size) return null
        val other = w.log.sent.entries.filter { (k, _) -> !k.startsWith("water/") && !k.startsWith("hush/") }.mapNotNull { minute(it.value) }.maxOrNull()
        val pace = start + (end - start) * had / goal; val from = maxOf(pace, last?.plus(SIP) ?: 0, open.mapNotNull(::minute).maxOrNull()?.plus(patience[open.size.coerceIn(1, 3) - 1]) ?: 0, /* Not on the heels of another message. */ other?.plus(25) ?: 0)
        // Every half hour is a chance, each day at other minutes. What has passed since the last look is not made up for.
        val seen = w.log.last?.let(::minute)?.takeIf { here } ?: if (here && w.log.last != null && Instant.ofEpochMilli(w.log.last).atZone(w.now.zone).toLocalDate().toEpochDay() < day) -1 else if (here) w.now.hour * 60 + w.now.minute - 1 else -1; val shift = Math.floorMod(day * 11, 30)
        val m = generateSequence(start - start % 30 + shift) { it + 30 }.first { it >= from && it > seen && (it > end || !quiet(w.reminders, it)) }; return if (m > end) null else Want(key, at(w, day, m), at(w, day, minOf(m + 60, end + 30)), part(m), early = 0) }

    /** The same, while messages about medicines cannot be heard: they hold nothing else back and take nothing with them. */
    fun without(w: World) = World(w.now, w.menu, emptyList(), w.doses, w.meals, w.waterMl, w.waterGoal, w.lastWater, w.weighed, w.reminders, w.log, w.ways, w.glassMl, w.drank, w.auto)

    fun look(w: World): Answer {
        val now = w.now; val ms = now.toInstant().toEpochMilli(); val last = w.log.last?.takeIf { it <= ms }
        // Yesterday only for what is taken late in the evening.
        val all = (wants(w, w.today - 1, false) + (w.today..w.today + 7).flatMap { wants(w, it, true) }).filter { it.key !in w.log.sent && now < it.until }.sortedBy { it.due }
        val used = w.log.sent.entries.filter { (k, t) -> !k.startsWith("pill/") && !k.startsWith("hush/") && !k.startsWith("leave/") && !k.startsWith("water/") && Instant.ofEpochMilli(t).atZone(now.zone).toLocalDate() == now.toLocalDate() }.map { it.value }.distinct().size
        fun may(x: Want) = x.medicine || x.part is Part.Drink || used < LIMIT
        val due = all.filter { it.due <= now && (it.late || last == null || it.due.toInstant().toEpochMilli() > last) && may(it) && /* Asked just before the quiet hours, and the phone slept until they had begun. */ !(it.part is Part.Drink && quiet(w.reminders, now.hour * 60 + now.minute)) }
        // Water waits when there is something else to say; it has its own buttons.
        val ready = due.filter { it.part !is Part.Drink }.ifEmpty { due }
        val rest = all.filter { it.due > now }
        val soon = if (ready.isEmpty()) emptyList() else rest.filter { it.part !is Part.Drink && ready.none { x -> x.part is Part.Drink } && it.due <= now.plusMinutes(it.early.toLong()) && may(it) }
        val coming = rest - soon.toSet(); return Answer(join(w, ready + soon), coming.minOfOrNull { it.due.toInstant() }, coming.filter { it.medicine || it.part is Part.Leave }.minOfOrNull { it.due.toInstant() })
    }

    private fun join(w: World, l: List<Want>): List<Nudge> {
        if (l.isEmpty()) return emptyList(); val out = ArrayList<Nudge>()
        // Buttons speak for every medicine of a message, so those of different meals stay apart.
        val pills = l.filter { it.part is Part.Take }.sortedBy { it.first }; val groups = ArrayList<MutableList<Want>>(); for (p in pills) { val g = groups.lastOrNull(); if (g != null && !p.first.isAfter(g[0].first.plusMinutes(45))) g += p else groups += mutableListOf(p) }
        for (g in groups) out += Nudge(plain(g[0].key), g.map { it.key }, listOf(Part.Take(g.flatMap { (it.part as Part.Take).pills }, g.all { (it.part as Part.Take).again })))
        l.firstOrNull { it.part is Part.Leave }?.let { x -> val day = (x.part as Part.Leave).day; val menu = w.menu(day); val with = x.more.map(::plain).toSet(); val take = open(w, day, menu).filter { it.key in with }.map { d -> missed(w, d).let { (n, t) -> d.copy(missed = n, told = t) } }; out += Nudge(x.key, listOf(x.key) + x.more, listOfNotNull(x.part, take.takeIf { it.isNotEmpty() }?.let { Part.Take(it, x.more.all { k -> k.endsWith("+") }) })) }
        val more = l.filter { it.part !is Part.Take && it.part !is Part.Leave }.sortedBy { rank(it.part) }; if (more.isEmpty()) return out
        if (out.isEmpty()) return listOf(Nudge(more[0].key, more.map { it.key }, more.map { it.part })); val z = out.removeAt(out.size - 1); return out + z.copy(keys = z.keys + more.map { it.key }, parts = z.parts + more.map { it.part })
    }
    private fun rank(p: Part) = when (p) { is Part.Eat -> 0; is Part.Tomorrow -> 1; is Part.Note -> 2; else -> 0 }

    /** Until when a medicine is asked for. After that a message of yesterday goes: next to the one of today it would invite a second tablet. */
    private fun end(w: World, day: Int, t: PillTime, key: String): ZonedDateTime { val a = at(w, day, minute(t, w.menu(day), w.reminders) + PATIENCE); val b = w.log.later[key]?.let { Instant.ofEpochMilli(it).atZone(w.now.zone).plusMinutes(180) }; return if (b != null && b > a) b else a }

    private fun dayOf(key: String) = key.split('/').let { x -> x.getOrNull(if (x[0] == "pill") 2 else 1)?.toIntOrNull() }
    /** A message that is on the screen, as it should read now: a medicine that was answered, removed or changed since is no longer in it. Null: nothing is left of it. */
    fun renew(w: World, tag: String, keys: List<String>): Nudge? { val k = keys.map(::plain).toSet(); val v = World(w.now, w.menu, w.pills, w.doses, w.meals, w.waterMl, w.waterGoal, w.lastWater, w.weighed, w.reminders, w.log.forget(k), w.ways, w.glassMl, w.drank, w.auto)
        val l = join(v, k.mapNotNull(::dayOf).distinct().flatMap { wants(v, it, it >= w.today) }.filter { plain(it.key) in k }); val pills = l.flatMap { it.pills }.distinctBy { it.key }.filter { it.key in k }; val rest = l.flatMap { it.parts }.filter { it !is Part.Take }
        val parts = rest.filterIsInstance<Part.Leave>() + listOfNotNull(pills.takeIf { it.isNotEmpty() }?.let { Part.Take(it, keys.any { x -> '+' in x || x.startsWith("pill/") && '@' in x }) }) + rest.filter { it !is Part.Leave }; return if (parts.isEmpty()) null else Nudge(tag, keys, parts) }
    /** A restart wipes the messages off the screen. The medicines that still wait for an answer may be said again. */
    fun restarted(w: World): NudgeLog { val k = (w.today - 1..w.today).flatMap { d -> open(w, d, w.menu(d)).filter { w.now < end(w, d, it.time, it.key) } }.map { it.key }.toSet(); return w.log.copy(sent = w.log.sent.filterKeys { plain(it) !in k }) }

    /** Nothing in a message waits for an answer any more, so it can go. */
    fun settled(w: World, keys: List<String>): Boolean = keys.map(::plain).all { k -> val x = k.split('/'); val day = x.getOrNull(if (x[0] == "pill") 2 else 1)?.toIntOrNull() ?: return@all true
        when (x[0]) { "pill" -> { val p = w.pills.firstOrNull { it.first == x[1] }?.second; val at = x.drop(3).joinToString("/"); val time = p?.times?.firstOrNull { it.key == at }; p == null || time == null || !runs(p, day) || answer(w.doses, x[1], day, at) != null || day < w.today && w.now >= end(w, day, time, k) }
            "eat" -> { val id = x.drop(2).joinToString("/"); val p = w.menu(day).firstOrNull { it.mark == id }; day < w.today || p == null || !p.open || eaten(p, w.meals.filter { it.day == day }) }
            "leave" -> { val go = w.ways.leaveHome(day); day < w.today || w.log.off == day || go == null || w.now > at(w, day, go + 60) && keys.none { it.startsWith("pill/") } }
            "breakfast", "lunch", "dinner" -> day < w.today || w.meals.any { m -> m.day == day && kinds[m.type] == x[0] }; "weight" -> day < w.today || w.weighed; "water" -> day < w.today || w.lastWater != null && w.lastWater > (w.log.sent[k] ?: Long.MAX_VALUE); else -> day < w.today } }

    /** Things that spoil and are bought fresh. The rest is in most kitchens. */ private val fresh = listOf("egg", "fish", "meat", "dairy", "vegetable", "fruit")
    /** What should be at home for these meals, without what the shopping list says is bought. */
    fun stock(meals: List<Planned>, foods: Foods, recipes: Map<String, Recipe>, have: Set<String> = emptySet(), most: Int = 6): List<Grocery> =
        Kitchen.shopping(meals.map { p -> Plan(0, p.slot.meal, DayMenu.items(p, foods).first) }, foods, recipes).filter { it.cat in fresh && it.foodId !in have && (it.grams ?: 0.0) >= 20 }.sortedWith(compareBy({ fresh.indexOf(it.cat) }, { -(it.grams ?: 0.0) })).take(most)
    /** Eggs are counted, not weighed. */
    fun pieces(g: Grocery, foods: Foods): Int? { if (g.cat != "egg") return null; val one = foods[g.foodId]?.gramsOf("piece") ?: 50.0; return Math.round((g.grams ?: return null) / one).toInt().coerceAtLeast(1) }
}
