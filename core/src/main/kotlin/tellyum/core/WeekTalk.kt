package tellyum.core

import java.time.LocalDate

/** What somebody wants to know about past days, or to change in the days ahead. Days are always real dates, so that the answer can name them. */
sealed interface WeekWish {
    /** What was eaten. [also]: the same weekday a week earlier, when "last Thursday" can mean either. */ data class Eaten(val from: Int, val to: Int, val meal: MealType? = null, val nutrient: Nutrient? = null, val also: Int? = null) : WeekWish
    /** When it was eaten last. */ data class Last(val food: String) : WeekWish
    /** How often, and how much of it. */ data class Count(val food: String, val from: Int, val to: Int) : WeekWish
    /** Was the plan followed? */ data class Kept(val from: Int, val to: Int) : WeekWish
    /** What was skipped or moved. */ data class Left(val from: Int, val to: Int) : WeekWish
    /** Plan against plate. */ data class Compare(val from: Int, val to: Int) : WeekWish
    /** What is meant to be eaten on a day. */ data class Say(val day: Int, val slot: Slot?) : WeekWish
    data class Skip(val day: Int, /** null: the whole day */ val slot: Slot?) : WeekWish
    data class Move(val from: Int, val slot: Slot?, val to: Int, val toSlot: Slot?) : WeekWish
    /** Something else instead of the plan, or on top of it. [text]: the food, in the person's words. */ data class Want(val days: List<Int>, val slot: Slot?, val text: String) : WeekWish
    /** So much of a food over some days. */ data class Aim(val text: String, val from: Int, val to: Int) : WeekWish
    /** Eaten on a weekday or date that is over. */ data class Had(val day: Int, val slot: Slot?, val text: String) : WeekWish
}

/** Understands sentences about yesterday, last Thursday and the week ahead. Null: it is about something else, and nothing here may stand in its way. */
class WeekTalk(private val today: Int) {
    private enum class Kind { OFF, DOW, DATE, DOM, WEEK, DAYS, MONTH, WEEKEND }
    private enum class Q { LAST, THIS, NEXT, BEFORE }
    private class Mark(val at: Int, val kind: Kind, val a: Int, val b: Int = 0, val q: Q? = null, /** "to Wednesday" */ val to: Boolean = false, /** The calendar week it was put into: "Thursday last week". */ val week: Int? = null, /** How many words it took. */ val n: Int = 1)
    private class Moment(val at: Int, val slot: Slot, val to: Boolean)

    private val monday = today - (LocalDate.ofEpochDay(today.toLong()).dayOfWeek.value - 1)
    private fun dow(d: Int) = LocalDate.ofEpochDay(d.toLong()).dayOfWeek.value

    fun read(text: String): WeekWish? { val all = plain(Words.split(text.take(400)).map { TYPO[it] ?: it }); sentence(all)?.let { return it }
        // "I skipped lunch, was in a meeting": what follows is only the reason, if it says so and names no meal.
        fun change(w: WeekWish?) = w.takeIf { it is WeekWish.Skip || it is WeekWish.Move }
        val c = all.indexOf(","); val why = all.indexOfFirst { it in REASON }; if (why < 0 && c < 0) return null
        for (cut in listOf(c, why).filter { it >= 2 }) { val rest = all.drop(cut); if (rest.any { it in REASON } && rest.none { known(it, MOMENTS) != null || Words.number(it) != null || it in ATE || ATE_TA.matches(it) }) change(sentence(all.take(cut)))?.let { return it } }
        if (why >= 0) change(sentence(all.filter { it != "," && it !in REASON }))?.let { return it }
        // "Swap it around, put tomorrow's dinner on Friday"
        return if (c >= 0) sentence(all.drop(c + 1)).takeIf { it is WeekWish.Move && all.take(c).none { x -> known(x, MOMENTS) != null || known(x, DAYS) != null } } else null }
    /** Without the words that only say "and not what the plan has". */
    private fun plain(l: List<String>): List<String> { var w = l; fun drop(a: Int, b: Int) { w = w.take(a) + w.drop(b) }
        for (i in 0 until w.size - 1) if (w[i] == "leave" && w[i + 1] == "out") { w = w.take(i) + "skip" + w.drop(i + 2); break }
        val of = w.indexOf("instead"); if (of > 0 && w.getOrNull(of + 1) == "of") { val e = (of + 2 until minOf(w.size, of + 7)).firstOrNull { w[it] in PLAN }; if (e != null && (of + 2 until e).all { w[it] in setOf("what", "is", "the", "in", "s", "my", "was", "diet") }) drop(of, e + 1) }
        val no = w.indexOfFirst { it in setOf("vendam", "vendaam", "venam", "venaam", "வேண்டாம்", "வேணாம்") }; if (no > 0) { val a = (maxOf(0, no - 3) until no).firstOrNull { known(w[it], PLAN) != null }; if (a != null && w.size > no - a + 3) drop(a, no + 1) }
        val not = (3 until w.size - 1).firstOrNull { w[it] in setOf("and", ",") && w[it + 1] == "not" }; if (not != null && w.take(not).any { it in WILL }) w = w.take(not)
        // "At a wedding" says where, not what.
        val at = (1 until w.size - 1).firstOrNull { w[it] == "at" && w.drop(it + 1).firstOrNull { x -> x !in setOf("a", "an", "the", "my", "our") } in PLACES }; if (at != null) { val e = (at + 1 until w.size).first { w[it] in PLACES }; drop(at, e + 1) }
        return w.dropWhile { it == "," } }
    private fun sentence(l: List<String>): WeekWish? {
        var raw = l; while (raw.size > 1) raw = if (raw.size > 2 && raw[0] in setOf("can", "could", "will", "would") && raw[1] == "you") raw.drop(2) - "?" else if (raw[0] == "please" || raw[0] in Words.TODAY && raw[1] == ",") raw.drop(1) else break
        for (you in listOf("can you", "could you", "will you").map { it.split(' ') }) { val i = java.util.Collections.indexOfSubList(raw, you); if (i > 0) raw = raw.take(i) + raw.drop(i + 2) }
        // "How long since I ate it", "how many days has it been" ask for the last time.
        val since = "since" in raw && "long" in raw || raw.any { it in PASSED } && raw.any { known(it, DAY) != null }; if (since) raw = raw.filter { it !in PASSED && it !in setOf("since", "long") && known(it, DAY) == null } + "when"
        val w = raw; if (w.isEmpty() || w.size > 40) return null; val used = BooleanArray(w.size); val days = ArrayList<Mark>(); val slots = ArrayList<Moment>()
        days(w, used, days); slots(w, used, slots); if (slots.size > 1 && slots[0].slot == slots[1].slot && (days.size < 2 || "tonight" in w)) slots.removeAt(1)
        // "Thursday last week" is one day, not a week.
        days.firstOrNull { it.kind == Kind.WEEK }?.let { k -> if (days.any { it.kind == Kind.DOW }) { days.remove(k); days.replaceAll { if (it.kind == Kind.DOW) Mark(it.at, it.kind, it.a, it.b, it.q, it.to, k.a, it.n) else it } } }
        val set = w.toSet(); fun any(s: Set<String>) = w.indices.any { !used[it] && known(w[it], s) != null }
        val ask = "?" in set || (w[0] in Words.ASK || w[0] in ASKS) && w.getOrNull(1) != "not" || w.any { it in ASKING || ASK_TA.matches(it) }; val not = w.any { it in NOT }; val eat = any(EAT) || w.any { ATE_TA.matches(it) }; val ate = any(ATE) || w.any { ATE_TA.matches(it) } || eat && "did" in set || ask && ("was" in set || "were" in set)
        val plan = any(PLAN); val will = any(WILL) || w.any { WILL_TA.matches(it) } || w.windowed(2).any { it == listOf("plan", "to") } || "having" in set && days.isNotEmpty() || w.any { it in GOING } || w.windowed(2).any { it == listOf("let", "me") || it == listOf("like", "to") }; val order = w[0] in ORDERS && !(w[0] == "plan" && ask) || w.any { it in ORDERS_TA } || w.windowed(2).any { it[0] in setOf("put", "move", "shift") && it[1] == "it" }; val advice = w.any { it in ADVICE }
        val skip = any(SKIP) || w.any { SKIP_TA.matches(it) }; val move = any(MOVE)
        val nutrient = if (ask) w.indices.firstOrNull { !used[it] && w[it] in Words.PROTEINISH }?.also { used[it] = true }?.let { Words.PROTEINISH[w[it]] } else null
        val left = w.indices.filter { !used[it] && w[it] !in FILL && known(w[it], VERBS) == null && !ATE_TA.matches(w[it]) && !WILL_TA.matches(w[it]) && !SKIP_TA.matches(w[it]) }; val slot = slots.firstOrNull()?.slot; val one = days.firstOrNull()

        if (ask) {
            if (plan && not && (eat || ate) && !will && !advice && left.isEmpty()) return span(one, WeekWish::Left)
            if (nutrient != null) { val d = one ?: return null; val far = d.kind == Kind.DOW || d.kind == Kind.DATE || d.kind == Kind.DOM || d.kind == Kind.OFF && d.a < -1; return if (far && left.isEmpty() && !advice) past(d).let { (a, b) -> WeekWish.Eaten(a, a, slot?.meal, nutrient, b) } else null }
            if (left.isEmpty() && !will && !eat && w.indices.any { w[it] == "on" && w.getOrNull(if (w.getOrNull(it + 1) in setOf("my", "the", "diet")) it + 2 else it + 1) in setOf("plan", "diet", "track") } && w[0] in setOf("was", "am", "have", "did")) return span(one, WeekWish::Kept)
            if (any(FOLLOW) && (plan || "followed" in set || "track" in set)) return if (left.isEmpty()) span(one, WeekWish::Kept) else null
            if (any(VERSUS) && left.isEmpty()) return span(one ?: Mark(0, Kind.OFF, 0), WeekWish::Compare)
            if ((skip || move) && !will && !advice && left.isEmpty() && !order) return span(one, WeekWish::Left)
            val time = w.any { it in WHEN } || "time" in set && "last" in set
            if (left.isNotEmpty() && time && !advice && !will && !plan && (ate || eat || "time" in set) && one.let { it == null || it.kind == Kind.OFF && it.a < 0 }) return WeekWish.Last(food(w, used) ?: return null)
            // "What did I eat next Friday": nothing yet, but the plan can tell.
            if (ate && one != null && one.single && one.week == null && (one.q == Q.NEXT || one.kind == Kind.OFF && one.a > 0)) return if (left.isEmpty() && !will && !advice) WeekWish.Say(future(one), slot) else null
            if (left.isNotEmpty() && ate && !advice && !will && !plan && one != null && slot == null) return food(w, used)?.let { f -> span(one) { a, b -> WeekWish.Count(f, a, b) } }
            if (left.isNotEmpty()) return null
            if ((ate || (slot != null || w.any { it in RECORD }) && one != null && !one.single) && !plan && !will && !advice) return eaten(one, slot)
            if (one != null && one.single && (plan || !ate) && !(one.kind == Kind.OFF && one.a in 0..1) && (plan || one.kind != Kind.OFF || one.a > 0)) return if (plan && ate || one.q == Q.LAST || one.kind == Kind.OFF && one.a < 0) WeekWish.Say(past(one).first, slot) else WeekWish.Say(if (one.kind == Kind.DATE) dates(one).minByOrNull { Math.abs(it - today) } ?: today else future(one), slot)
            return if (one != null && one.single && !plan && !will && !advice && over(one)) eaten(one, slot) else null
        }
        if (any(VERSUS) && left.isEmpty() && (plan || ate || one != null)) return span(one ?: Mark(0, Kind.OFF, 0), WeekWish::Compare)
        if (left.isEmpty() && w.any { it in RECORD } && !plan && !will && !order && !skip && !move && !not && one != null && (!one.single || over(one) || one.kind == Kind.DATE || one.kind == Kind.DOM)) return eaten(one, slot)
        // "I will have tonight's dinner tomorrow afternoon", "put yesterday's missed dinner on Thursday"
        if (left.isEmpty() && (will || order) && !not && !ask && slots.isNotEmpty() && days.all { it.single } && (days.size == 2 || slots.map { it.slot }.distinct().size == 2 && ("instead" in w || plan))) return moved(days, slots)
        // "Yesterday's lunch"
        if (left.isEmpty() && !plan && !will && !ate && !eat && !skip && !move && !not && days.size == 1 && slot != null && over(one!!) && w.size <= 7) return eaten(one, slot)
        if (w[0] == "any" && (skip || move) && left.isEmpty() && slot == null && !order && !will) return span(one, WeekWish::Left)
        if (left.isEmpty() && (skip && !not || (not || w[0] == "no") && !skip && (eat || ate || w[0] == "no")) && !move && (slot != null || skip && one != null && w.any { it in MEAL })) {
            if (slots.size > 1 || days.size > 1 || one != null && !one.single) return null; val gone = ate || w.any { it in GONE } || w.any { SKIP_TA.matches(it) }; return WeekWish.Skip(one?.let { if (gone || over(it)) past(it).first else future(it) } ?: today, slot) }
        if (w.any { it in WONT }) return null
        // "Any meals I moved or skipped in the past week"
        if ((skip || move) && left.isEmpty() && slot == null && !order && !will && one != null && !one.single) return span(one, WeekWish::Left)
        if (not) return null
        if (move && left.isEmpty() && (days.isNotEmpty() || slots.size > 1)) return moved(days, slots)
        // Everything below names a food.
        if (left.isEmpty()) return null; val f = food(w, used) ?: return null
        val week = days.singleOrNull()?.takeIf { it.kind == Kind.WEEK || it.kind == Kind.DAYS }; if (week != null) return if (!ate && w.none { it in Words.PROTEINISH || it in setOf("kcal", "calories", "calorie") } && (will || order) && slots.isEmpty() && Words.split(f).any { Words.number(it) != null }) ahead(week).let { (a, b) -> val i = w.indexOfFirst { it == "times" || it == "time" }; val n = w.getOrNull(i - 1)?.takeIf { Words.number(it) != null }; WeekWish.Aim(if (n == null) f else n + " " + Words.split(f).filter { it != n }.joinToString(" "), a, b) } else null
        if (days.any { !it.single }) return null
        if (ate && !will && !order) { val d = one ?: return null; return if (days.size == 1 && (d.kind != Kind.OFF || d.a < -2 || d.b == 1) ) WeekWish.Had(past(d).first, slot, w.indices.filter { i -> days.none { i in it.at until it.at + it.n || i == it.at - 1 && w[i] in setOf("on", "for") } }.joinToString(" ") { w[it] }) else null }
        if ((will || order || w.any { it in SWAP }) && w.none { it.startsWith("தவிர்") } && (one != null || slot != null)) { val l = days.map { future(it) }.ifEmpty { listOf(today) }.distinct().sorted(); if (l.any { it < today } || order && !will && w[0] in setOf("add", "make", "keep", "put", "set") && one == null && !plan) return null; return WeekWish.Want(l, slot, wanted(w, used) ?: f) }
        return null
    }

    private val Mark.single get() = kind == Kind.OFF || kind == Kind.DOW || kind == Kind.DATE || kind == Kind.DOM
    private fun over(d: Mark) = d.kind == Kind.OFF && d.a < 0 || d.q == Q.LAST || d.q == Q.BEFORE || (d.week ?: 0) < 0
    private fun eaten(d: Mark?, slot: Slot?): WeekWish = if (d == null) WeekWish.Eaten(today, today, slot?.meal) else if (d.single) past(d).let { (a, b) -> WeekWish.Eaten(a, a, slot?.meal, also = b) } else back(d).let { (a, b) -> WeekWish.Eaten(a, b, slot?.meal) }
    /** A stretch of days that lies behind; without one, this week so far. */
    private fun span(d: Mark?, f: (Int, Int) -> WeekWish): WeekWish = if (d == null) f(monday, today) else if (d.single) past(d).first.let { f(it, it) } else back(d).let { (a, b) -> f(a, b) }

    // ---------- which day is meant
    /** Looking back: the day, and the other one it could be. */
    private fun past(d: Mark): Pair<Int, Int?> = when (d.kind) {
        Kind.DOW -> { val k = d.week; val ago = Math.floorMod(dow(today) - d.a, 7); if (k != null) (monday + 7 * k + d.a - 1).let { if (k == 0 && it > today) it - 7 else it } to null
            else when (d.q) { Q.LAST -> { val x = today - if (ago == 0) 7 else ago; x to (x - 7).takeIf { x >= monday } }; Q.BEFORE -> today - (if (ago == 0) 7 else ago) - 7 to null; else -> today - ago to null } }
        Kind.DATE, Kind.DOM -> (dates(d).lastOrNull { it <= today } ?: today) to null
        else -> today + d.a to null }
    private fun future(d: Mark): Int = when (d.kind) {
        Kind.DOW -> { val k = d.week; val on = Math.floorMod(d.a - dow(today), 7); if (k != null) monday + 7 * k + d.a - 1 else when (d.q) { Q.LAST, Q.BEFORE -> past(d).first; Q.NEXT -> (today + if (on == 0) 7 else on).let { if (it < monday + 7) it + 7 else it }; else -> today + on } }
        Kind.DATE, Kind.DOM -> dates(d).firstOrNull { it >= today } ?: today
        else -> today + d.a }
    /** The days of that name around today, a year each way. */
    private fun dates(d: Mark): List<Int> { val t = LocalDate.ofEpochDay(today.toLong()); val l = if (d.kind == Kind.DATE) (if (d.a == 29 && d.b == 2) -8..8 else -1..1).map { t.year + it to d.b } else (-13..13).map { t.plusMonths(it.toLong()).let { x -> x.year to x.monthValue } }
        return l.mapNotNull { (y, m) -> runCatching { LocalDate.of(y, m, d.a).toEpochDay().toInt() }.getOrNull() }.sorted() }
    private fun back(d: Mark): Pair<Int, Int> = when (d.kind) { Kind.WEEK -> if (d.a >= 0) monday to today else monday + 7 * d.a to monday + 7 * d.a + 6; Kind.DAYS -> today - d.a + 1 to today
        Kind.WEEKEND -> { val sat = (monday + 5).let { if (it > today || d.a < 0) it - 7 else it }; sat to minOf(today, sat + 1) }
        else -> { val m = LocalDate.ofEpochDay(today.toLong()).withDayOfMonth(1).plusMonths(d.a.toLong()); m.toEpochDay().toInt() to minOf(today, m.plusMonths(1).toEpochDay().toInt() - 1) } }
    /** The seven days ahead, or the next calendar week. */
    private fun ahead(d: Mark) = if (d.kind == Kind.WEEK && d.a == 1) monday + 7 to monday + 13 else today to today + 6

    private fun moved(days: List<Mark>, slots: List<Moment>): WeekWish? {
        if (days.any { !it.single } || days.size > 2 || slots.size > 2) return null
        val to = days.lastOrNull { it.to } ?: days.lastOrNull().takeIf { days.size == 2 || slots.size < 2 }; val from = days.firstOrNull { it !== to }; val slot = slots.firstOrNull()?.slot
        // A weekday that is over counts only if it was a day or three ago in this week; else the coming one is meant.
        val a = if (from == null) today else if (from.kind != Kind.DOW || from.q != null || from.week != null) if (over(from)) past(from).first else future(from) else past(from).first.takeIf { it >= monday && today - it <= 3 } ?: future(from)
        val b = if (to == null) a else future(to).let { if (to.kind == Kind.DOW && to.q == null && to.week == null && it < a) it + 7 else it }
        val s = slots.getOrNull(1)?.slot; return if (a == b && (s == null || s == slot)) null else WeekWish.Move(a, slot, b, s)
    }

    // ---------- finding the words
    private fun days(w: List<String>, used: BooleanArray, out: MutableList<Mark>) {
        var i = 0
        fun put(from: Int, n: Int, k: Kind, a: Int, b: Int = 0, q: Q? = null, dative: Boolean = false) { var s = from; while (s > 0 && w[s - 1] in setOf("the", "on", "this", "last", "next", "previous", "coming") && !used[s - 1]) s--; val to = w.getOrNull(s - 1) in TO || dative; for (j in from until minOf(w.size, from + n)) used[j] = true; out += Mark(from, k, a, b, q, to, n = n); i = from + n }
        while (i < w.size) { val x = w[i]; val q = when { x in LAST -> Q.LAST; x in THIS -> Q.THIS; x in NEXT -> Q.NEXT; else -> null }; val y = w.getOrNull(i + 1); val num = Words.number(x)?.takeIf { it % 1 == 0.0 }?.toInt()
            // "last to last Thursday", "the Thursday before last"
            if (q == Q.LAST && y == "to" && w.getOrNull(i + 2) in LAST && w.getOrNull(i + 3)?.let(::weekday) != null) { put(i, 4, Kind.DOW, weekday(w[i + 3])!!, q = Q.BEFORE); continue }
            if (q != null && y != null) {
                weekday(y, true)?.let { d -> put(i, 2 + tail(w, i + 2), Kind.DOW, d, q = q, dative = dative(w, i + 1)) }?.let { continue }
                if (known(y, WEEK) != null) { put(i, 2, Kind.WEEK, when (q) { Q.LAST -> -1; Q.NEXT -> 1; else -> 0 }); continue }
                if (known(y, MONTH) != null && q != Q.NEXT) { put(i, 2, Kind.MONTH, if (q == Q.LAST) -1 else 0); continue }
                if (y == "weekend") { put(i, 2, Kind.WEEKEND, if (q == Q.LAST) -1 else 0); continue }
                if (q == Q.LAST && y in setOf("night", "evening")) { used[i] = true; out += Mark(i, Kind.OFF, -1, 1); i++; continue }
                val n = Words.number(y)?.toInt(); if (q == Q.LAST && n != null && n in 2..60 && known(w.getOrNull(i + 2).orEmpty(), DAY) != null) { put(i, 3, Kind.DAYS, n); continue } }
            if (x == "past" && known(y.orEmpty(), WEEK) != null) { put(i, 2, Kind.DAYS, 7); continue }
            if (x == "day" && y in setOf("before", "after") && w.getOrNull(i + 2) in setOf("yesterday", "tomorrow")) { put(i, 3, Kind.OFF, if (y == "before") -2 else 2); continue }
            if (known(x, AWAY) == 1 && known(y.orEmpty(), setOf("marunaal", "marunal", "மறுநாள்", "மறுநாளைக்கு")) != null) { put(i, 2, Kind.OFF, 2, dative = true); continue }
            // Both a day and a meal: the meal is found later.
            if (x == "tonight") { out += Mark(i, Kind.OFF, 0); i++; continue }
            known(x, AWAY)?.let { put(i, 1, Kind.OFF, it) }?.let { continue }
            weekday(x, w.getOrNull(i - 1) in setOf("on", "for", "to", "from"))?.let { d -> val before = y == "before" && w.getOrNull(i + 2) == "last" || y == "before" && i + 2 == w.size; put(i, 1 + if (before) minOf(2, w.size - i - 1) else tail(w, i + 1), Kind.DOW, d, q = if (before) Q.BEFORE else null, dative = dative(w, i)) }?.let { continue }
            if (num != null) { val z = w.getOrNull(i + 2)
                if (known(y.orEmpty(), DAY) != null && (z in AGO)) { put(i, 3, Kind.OFF, -num); continue }
                val k = if (y in NTH) 2 else 1; val j = if (w.getOrNull(i + k) == "of") k + 1 else k; val m = month(w.getOrNull(i + j)); if (m != null && num in 1..31) { put(i, j + 1 + year(w, i + j + 1), Kind.DATE, num, m, dative = dative(w, i + j)); continue }
                if (k == 2 && num in 1..31 && w[i][0].isDigit()) { put(i, 2, Kind.DOM, num); continue } }
            if (month(x) != null && y != null) { val n = Words.number(y)?.toInt(); if (n != null && n in 1..31 && y[0].isDigit()) { val k = if (w.getOrNull(i + 2) in NTH) 3 else 2; put(i, k + year(w, i + k), Kind.DATE, n, month(x)!!); continue } }
            if ('/' in x && w.getOrNull(i - 1) == "on") { val p = x.split('/'); val a = p[0].toIntOrNull(); val b = p.getOrNull(1)?.toIntOrNull(); if (a != null && b != null && a in 1..31 && b in 1..12) { put(i, 1, Kind.DATE, a, b); continue } }
            if (known(x, WEEK) != null) { put(i, 1, Kind.WEEK, 0); continue }
            i++ }
    }
    private fun year(w: List<String>, i: Int) = if (w.getOrNull(i)?.let { it.length == 4 && it.startsWith("20") && it.all(Char::isDigit) } == true) 1 else 0
    /** "kizhamai", "அன்று", "ku" after the name of a day. */ private fun tail(w: List<String>, i: Int): Int { var n = 0; while (w.getOrNull(i + n)?.let { known(it, KIZHAMAI) != null } == true) n++; return n }
    private fun dative(w: List<String>, i: Int): Boolean { val n = tail(w, i + 1); return (i..i + n).any { k -> w[k].let { it.endsWith("ku") || it.endsWith("க்கு") } } || w.getOrNull(i + n + 1) in setOf("ku", "kku", "க்கு") }
    /** [sure]: the word before says that a day follows, so that "sat" and "sun" may stand for one. */
    private fun weekday(x: String, sure: Boolean = false): Int? = known(x, DAYS) ?: if (sure) SHORT[x] else null
    private fun month(x: String?): Int? = x?.let { s -> MONTHS.indexOfFirst { l -> l.any { it == s } || s.length > 3 && s[0] >= '஀' && l.any { it[0] >= '஀' && it.length > 2 && s.startsWith(it) } }.takeIf { it >= 0 }?.plus(1) }

    private fun slots(w: List<String>, used: BooleanArray, out: MutableList<Moment>) { var i = 0
        while (i < w.size) { if (used[i]) { i++; continue }; val x = w[i]; val y = w.getOrNull(i + 1); val snack = y in setOf("snack", "snacks"); var n = 1
            val s = when { x == "mid" && y == "morning" -> { n = if (w.getOrNull(i + 2) in setOf("snack", "snacks")) 3 else 2; Slot.MID_MORNING }; x == "morning" && snack -> { n = 2; Slot.MID_MORNING }; x == "before" && y in setOf("bed", "sleep", "sleeping") -> { n = 2; Slot.BEDTIME }; else -> known(x, MOMENTS) }
            if (s == null) { i++; continue }; if (n == 1 && snack) n = 2; val b = w.getOrNull(i - 1).let { if (it == "the" || it == "my") w.getOrNull(i - 2) else it }; for (j in i until i + n) used[j] = true; out += Moment(i, s, b in TO); i += n } }

    // ---------- the food in it
    private fun words(w: List<String>, used: BooleanArray, r: IntRange): String? = r.filter { i -> !used[i] && (w[i] in Words.JOIN || w[i] == "," || w[i] == "+" || w[i] !in FILL && known(w[i], VERBS) == null && !ATE_TA.matches(w[i]) && !WILL_TA.matches(w[i])) }.map { w[it] }
        .dropWhile { it in EDGE }.dropLastWhile { it in EDGE }.joinToString(" ").takeIf { it.isNotBlank() }
    private fun food(w: List<String>, used: BooleanArray) = words(w, used, w.indices)
    /** "Curd rice is in the plan, but I will have biryani", "instead of curd rice, biryani", "change it from curd rice to biryani": only what is wanted. */
    private fun wanted(w: List<String>, used: BooleanArray): String? {
        val but = w.indices.lastOrNull { w[it] in BUT }; if (but != null) words(w, used, but + 1 until w.size)?.let { return it }
        val of = w.indices.firstOrNull { w[it] == "instead" && w.getOrNull(it + 1) == "of" }; if (of != null) { val end = (of + 2 until w.size).firstOrNull { used[it] || w[it] == "," || w[it] in setOf("i", "have", "eat", "put", "will") } ?: w.size; val u = used.copyOf(); for (i in of until end) u[i] = true; return words(w, u, w.indices) }
        val x = w.indices.firstOrNull { w[it] in SWAP }; if (x != null) { val c = (x + 1 until w.size).lastOrNull { w[it] in setOf("to", "with", "by", "into", "for") && words(w, used, it + 1 until w.size) != null }; if (c != null) return words(w, used, c + 1 until w.size) }
        return food(w, used)
    }

    private companion object {
        fun set(s: String) = s.trim().split(Regex("\\s+")).toSet()
        fun <T> table(vararg l: Pair<T, String>): Map<String, T> = l.flatMap { (k, s) -> set(s).map { it to k } }.toMap()
        /** What Tamil hangs on the end of a word: "Wednesday-ku", "lunch-a", "மதியத்துக்கு". */
        val ENDS = listOf("ukku" to "", "kku" to "", "uku" to "", "ku" to "", "oda" to "", "yoda" to "", "la" to "", "le" to "", "ah" to "", "ai" to "", "yai" to "", "a" to "", "um" to "", "s" to "",
            "த்துக்கு" to "ம்", "த்திற்கு" to "ம்", "த்தை" to "ம்", "த்தில்" to "ம்", "த்துல" to "ம்", "துக்கு" to "து", "ுக்கு" to "்", "ுக்கு" to "ு", "க்கு" to "", "யை" to "", "வை" to "", "ை" to "்", "ில்" to "்", "யில்" to "", "யின்" to "", "ல" to "", "ும்" to "்", "யும்" to "", "அன்று" to "", "ஐ" to "")
        fun known(w: String, s: Set<String>): String? = if (w in s) w else ENDS.firstNotNullOfOrNull { (e, r) -> if (w.length > e.length + 2 && w.endsWith(e)) (w.dropLast(e.length) + r).takeIf { it in s } else null }
        fun <T> known(w: String, m: Map<String, T>): T? = known(w, m.keys)?.let { m[it] }

        val DAYS = table(1 to "monday mondays thingal thingalkizhamai thingakizhamai thinkal திங்கள் திங்கட்கிழமை திங்கக்கிழமை திங்கள்கிழமை", 2 to "tuesday tuesdays tues sevvai sevvaai chevvai sevvaikizhamai செவ்வாய் செவ்வாய்க்கிழமை செவ்வாய்கிழமை", 3 to "wednesday wednesdays budhan pudhan puthan budhankizhamai pudhankizhamai புதன் புதன்கிழமை",
            4 to "thursday thursdays thur thurs viyazhan viyalan vyalan vyazhan viyaazhan viyazhakizhamai viyalakizhamai வியாழன் வியாழக்கிழமை வியாழ", 5 to "friday fridays velli vellikizhamai vellikilamai வெள்ளி வெள்ளிக்கிழமை", 6 to "saturday saturdays sani sanikizhamai sanikilamai சனி சனிக்கிழமை", 7 to "sunday sundays nyayiru njayiru gnayiru nyaayiru gnayitru njaayiru nyayitrukizhamai ஞாயிறு ஞாயிற்றுக்கிழமை ஞாயித்துக்கிழமை")
        val SHORT = mapOf("mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7)
        val AWAY = table(0 to "today todays innaiku innaikku inniku innikku indru இன்று இன்றைய இன்றைக்கு இன்னைக்கு இன்னிக்கு", -1 to "yesterday yesterdays nethu neththu nethiku nethikku nethaiku netru நேற்று நேற்றைய நேற்றைக்கு நேத்து நேத்திக்கு", -2 to "mundhaanaal mundhaanal munthaanaal munthaanal mundhanaal munthanal mundhaneththu mundhanethu munthanethu munthaanethu munthaneththu முந்தாநேற்று நேற்றுமுன்தினம் முந்தாநாள் முந்தாநேத்து", 1 to "tomorrow tomorrows naalai naalaikku naalaiku nalaiku nalaikku nalai நாளை நாளைக்கு நாளைய")
        val MONTHS = listOf("january jan ஜனவரி", "february feb பிப்ரவரி", "march mar மார்ச்", "april apr ஏப்ரல்", "may மே", "june jun ஜூன்", "july jul ஜூலை", "august aug ஆகஸ்ட்", "september sep sept செப்டம்பர்", "october oct அக்டோபர்", "november nov நவம்பர்", "december dec டிசம்பர்").map(::set)
        val LAST = set("last previous pona poana kadantha kadandha போன கடந்த சென்ற"); val THIS = set("this indha intha இந்த"); val NEXT = set("next coming adutha varum அடுத்த வரும்")
        val WEEK = set("week weeks weekly vaaram varam வாரம் வாரத்தில்"); val MONTH = set("month maadham maasam மாதம் மாசம்"); val DAY = set("day days naal naalaiku நாள் நாட்கள் நாளைக்கு நாளுக்கு"); val AGO = set("ago back before munnadi munnaadi munnala முன் முன்பு முன்னாடி முன்னால்"); val NTH = set("st nd rd th"); val TO = set("to onto till until")
        val KIZHAMAI = set("kizhamai kilamai kelamai kizhama கிழமை அன்று அன்னைக்கு அன்னிக்கு annaiku annaikku andru")
        val MOMENTS = table(Slot.BREAKFAST to "breakfast bf tiffin morning kaalai kaalaila kalaila kaalayil காலை காலையில் காலையில காலைல டிபன்", Slot.MID_MORNING to "midmorning முற்பகல்", Slot.LUNCH to "lunch afternoon noon madhiyam mathiyam madhyanam mathiya madhiya மதியம் மதிய", Slot.EVENING to "evening snack snacks saayangalam sayangalam maalai saayandharam சாயங்காலம் சாயந்திரம் மாலை", Slot.DINNER to "dinner supper night tonight iravu raathiri rathiri rathri nightu இரவு ராத்திரி நைட்", Slot.BEDTIME to "bedtime")
        val ASKS = set("tell did when have where was list am has is show"); val ASKING = set("eppa என்றைக்கு என்னைக்கு ennaiku endha entha edhellam எவை what whatever when which how show ethellam edhellam ethellaam எந்தெந்த எதையெல்லாம் எதெல்லாம் எந்த enna ennenna eppo eppodhu eppadi evlo ethana ethanai etthana என்ன என்னென்ன எப்போ எப்போது எப்ப எப்படி எவ்வளவு எத்தனை எத்தன")
        val WHEN = set("eppa என்றைக்கு என்னைக்கு ennaiku when eppo eppodhu எப்போ எப்போது எப்ப kadaisiya kadaisiyaa கடைசியா கடைசியாக"); val ADVICE = set("should can could may shall must recommend suggest why allowed good saapidalama sapidalama சாப்பிடலாமா saapidalam சாப்பிடலாம் vendum வேண்டும்")
        val EAT = set("eat eating eaten having have had ate drink drank take saapadu saappadu"); val ATE = set("ate had eaten drank finished took")
        val ASK_TA = Regex(".*[\u0B95-\u0BB9]ேனா|(?:saa?p+[ie]?t+|pann?|pann?in|kud[iu]ch+|skip ?pann?)[ae]+na+")
        val ATE_TA = Regex("saa?p+t+om|saa?p+[ie]?t+(?:iru?k+[ea]+n|u|a[td]?h?ukum|a[td]?h?ayum|a[td]?h?um|a[td]?h?u|en?nu)|சாப்(?:பி)?(?:ட்டேன்னு|ட்டிருக்கேன்|ட்டு|ட்டதையும்|ட்டதுக்கும்|ட்டதை)|saa?p+[ie]?t+[ae]+[nm]?|saa?p+[ie]?ta[ei]n|saa?p+itt?(?:adhu|athu|om)|kud[iu](?:ch|th|dh)+[ea]+n|சாப்(?:பி)?(?:ட்டேன்|டேன்|ட்டோம்|ட்டது|ட்ட|ட்டிருக்கேன்|ட்டேனா|டேனா)|சாப்பிட்டேனா|குடி(?:ச்சேன்|த்தேன்)|saa?p+[ie]?t+[ae]+na?")
        val WILL = set("will ll going gonna planning want wanna intend would need"); val WILL_TA = Regex("saa?p+[ie]?t+uk[aiu]?r+[ea]n|saa?p+[iu]?d(?:u|a)?(?:ven|vaen|poren|poraen|num|anum|ren)?|por(?:e|ae)n|pogiren|சாப்(?:பி)?(?:டலாம்னு|டலாம்ன்னு|ட்டுக்கறேன்|ட்டுக்கிறேன்|ட்டுக்குறேன்|டுவேன்|டணும்|டனும்|டறேன்|டுறேன்|டப்போறேன்|டப்போகிறேன்)|போ(?:றேன்|கிறேன்)|வேணும்|venum|vaenum")
        val ORDERS = set("aim plan put set schedule replace change swap switch make keep add"); val ORDERS_TA = set("pannu panunga pannunga podu vei vai vechuko vachuko போடு வை வைங்க பண்ணு பண்ணுங்க வெச்சுக்கோ vachidu vechidu வெச்சிடு வச்சிடு")
        val SKIP = set("skip miss skipped skipping miss missed missing vendam vendaam venam venaam வேண்டாம் வேணாம் thavirthen தவிர்த்தேன்"); val SKIP_TA = Regex("maa?tt?[ae]+n|மாட்டேன்|தவறவிட்ட|saa?pd[ae]+(?:ve|ma|mal)?|saa?p+[iu]?d[ae]+(?:ve|ma|mal)|vitt?ut+[ae]+n|சாப்(?:பி)?டவே|சாப்(?:பி)?டாம(?:ல்|லே)?|(?:தவற)?விட்(?:டுட்)?டேன்|saa?p+[iu]?dal[ae]?|saa?pdal[ae]?|சாப்(?:பி)?ட(?:ல|லை|வில்லை)"); val WONT = set("maatten matten maaten mattaen maattaen மாட்டேன்"); val PLACES = set("wedding party office home restaurant hotel temple function friend friends relatives")
        val GONE = set("did didnt couldnt skipped missed was aayiduchu ayiduchu aayiduthu ஆயிடுச்சு pannitten panniten pannen")
        val MOVE = set("move moved moving shift shifted postpone postponed push pushed reschedule rescheduled bring change changed swap maathu mathu mathunga maathunga maththu mathidu maatru maathi maathidu maathiru மாற்று மாத்து மாத்துங்க மாற்றுங்கள் மாத்திடு மாற்றவும் thalli தள்ளி"); val SWAP = set("change replace swap switch")
        val PLAN = set("supposed பிளான் பிளானை பிளான்ல பிளானில் ப்ளான் ப்ளான்ல plan planned plans diet chart menu dietitian dietician thittam திட்டம் திட்டத்தில் டயட் டயட்டை டயட்ட திட்டத்தையும் திட்டத்தோட"); val FOLLOW = set("கடைப்பிடிச்சேனா கடைபிடிச்சேனா கடைப்பிடித்தேனா ஃபாலோ follow followed following stick stuck track padi paditen pinpatrinen திட்டப்படி பின்பற்றினேன்"); val VERSUS = set("side compare comparison compared versus vs difference oppidu ஒப்பிட்டு ஒப்பிட்டுக் ஒப்பிடு ஒப்பீடு")
        val NOT = set("not never dont didnt wont couldnt cant havent")
        /** Slips of the finger and short forms. */ val TYPO = mapOf("wat" to "what", "wht" to "what", "wt" to "what", "whats" to "what", "wen" to "when", "wich" to "which", "yest" to "yesterday", "ystrdy" to "yesterday", "tmrw" to "tomorrow", "tmr" to "tomorrow", "tommorow" to "tomorrow", "tomorow" to "tomorrow", "brkfast" to "breakfast", "breakfst" to "breakfast", "wk" to "week", "skiped" to "skipped", "didn" to "didnt", "dont" to "not", "wont" to "not", "im" to "i", "il" to "will")
        /** "So many days have passed." */ val PASSED = set("aachu achu aagudhu aaguthu ஆச்சு ஆகுது ஆயிற்று ஆகிறது ஆயிடுச்சு"); val GOING = set("iruken irukken irukkaen இருக்கேன் இருக்கிறேன்"); val RECORD = set("diary records meals")
        val REASON = set("viradham stuck blood appointment was because since busy work velai vela வேலை meeting travel travelling traveling test late sick fever fast fasting viratham விரதம் party function wedding hungry pasikala pasikkala பசிக்கல tired full stomach going out jaasthi அதிகம்"); val MEAL = set("meal meals food everything"); val BUT = set("but aana aanaa ஆனா ஆனால்"); val EDGE = Words.JOIN + setOf(",", "+", "&", "for", "with")
        val VERBS = EAT + ATE + WILL + ORDERS + ORDERS_TA + SKIP + MOVE + PLAN + FOLLOW + VERSUS + ASKING + WHEN + LAST
        val FILL = set("got paaru paar வேளைகள் pottirukku potirukku pottiruku didnt couldnt cant havent dont never me m d re ve fulla list side get over around right ஆம் ம் தேதி theedhi thethi உணவாக உணவுகள் எவை kaatu olunga ozhunga panninena panniruken pannidren pannren aana um irundhu irundha irukardhu irukkuradhu இருந்த இருந்து இருக்கறது இருக்கிறது இருந்ததையும் இருக்கறதை aagiduchu everything far diary forgot check any per actually actual properly proper correct correctly records think guess ellam ellaam full edhuvum ethuvum ithuvaraikkum idhuvarai இதுவரை இதுவரைக்கும் எல்லாம் அன்று அன்னைக்கு வேளை எதுவும் சரியா சரியாக காட்டு kaattu kattu பண்ணேனா பண்ணினேனா panna pannena panen pannunen illa illai இல்லை இல்ல தூங்கிட்டேன் thoongiten thoongitten thungiten kum nu iruken irukken இருக்கேன் இருக்கிறேன் aayiduchu ayiduchu ஆயிடுச்சு sapadu saapadu சாப்பாட்ட சாப்பிட சாப்பிடப் saapida sapida dhaan than தான் சொல்லு மட்டும் இருந்து லிருந்து i've ive ill i my we the a an for on at in of to from is was were be been am are do did does have has having please pls can could you your tell show give say about it that this these those there all day whole entire full exactly really again now then so as and with or by , ? + & s ll wo not no if just only also as like meal meals food foods item items thing things anything something else ever time times often many much well go went gone doing instead into proposed says said ok okay hey hi both each every during recently between having today's list remind remember let us lets naan nan naa en ennoda enaku enakku நான் என் எனக்கு என்னோட நான unavu unava உணவு உணவை உணவுக்கு சாப்பாடு சாப்பாட்டை saapaadu sapadu saapaatu enna irukku iruku இருக்கு ena nu mattum pannen panniten பண்ணேன் பண்ணிட்டேன் pannitten vaanga solu sollu solunga சொல்லு சொல்லுங்க idha adha ah la ku ல க்கு kku should would why ma da pa bro")
    }
}
