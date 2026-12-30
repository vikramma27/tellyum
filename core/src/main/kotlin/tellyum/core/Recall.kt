package tellyum.core

import kotlin.math.abs

/** What became of a planned meal. */
enum class Went { /** Nothing is written about it yet. */ OPEN, AS_PLANNED, /** The planned dishes, but fewer, more, or something beside them. */ PARTLY, /** Something else was eaten. */ CHANGED, SKIPPED, MOVED;
    val eaten get() = this == AS_PLANNED || this == PARTLY || this == CHANGED; /** The person said or did something about it. */ val settled get() = this != OPEN }

/** What the plan's side of a comparison is made of. */
class Basis(val items: List<MealItem>, /** Parts the food list cannot count, in the words of the plan. */ val unknown: List<String>, /** Parts for which the plan names no amount; the usual portion stands in. */ val usual: List<String>) {
    val total: Total = Nutrition.of(items).let { if (unknown.isEmpty()) it else it.copy(gaps = List(8) { true }) }
}

/** One planned meal beside what was eaten for it. */
class Side(val day: Int, val p: Planned, val went: Went, val plan: Basis, val meals: List<Pair<String, Meal>>) {
    val items = meals.flatMap { it.second.items }; val ate: Total = Nutrition.of(items)
    /** Both sides are known: it was eaten or left out. A meal that moved away counts on the day it went to. */ val counts get() = went.eaten || went == Went.SKIPPED
    val deviates get() = went == Went.PARTLY || went == Went.CHANGED || went == Went.SKIPPED
    /** Dishes of the plan that were not eaten, and dishes that were eaten and not planned. */
    val missed get() = if (went == Went.AS_PLANNED) emptyList() else plan.items.filter { x -> items.none { Recall.same(x, it) } }
    val extra get() = if (went == Went.AS_PLANNED) emptyList() else items.filter { x -> plan.items.none { Recall.same(x, it) } }
    /** Eaten as well, but another amount: the plan's and the person's. */
    val other get() = if (went == Went.AS_PLANNED) emptyList() else plan.items.mapNotNull { x -> val g = items.filter { Recall.same(x, it) }; if (g.isEmpty() || Recall.near(x.grams, g.sumOf { it.grams })) null else x to g.first().copy(grams = g.sumOf { it.grams }, amount = if (g.all { it.unit == g[0].unit }) g.sumOf { it.amount } else g.sumOf { it.grams }, unit = if (g.all { it.unit == g[0].unit }) g[0].unit else "g") }
}

/** How far the plate is from the plan in one value. What is not known is never guessed. */
sealed interface Gap {
    data object Same : Gap; data class More(val by: Double, val atLeast: Boolean) : Gap; data class Less(val by: Double, val atLeast: Boolean) : Gap; data object Unknown : Gap
    companion object {
        /** A sum with a hole in it is "at least" so much. From that, only some differences can be told. */
        fun of(plan: Total, ate: Total, n: Nutrient): Gap { val p = plan[n]; val a = ate[n]; val pg = plan.atLeast(n); val ag = ate.atLeast(n); val d = a - p; val small = if (n == Nutrient.KCAL) 10.0 else if (n == Nutrient.SODIUM) 50.0 else .5
            return when { pg && ag -> Unknown; ag -> if (d >= small) More(d, true) else Unknown; pg -> if (d <= -small) Less(-d, true) else Unknown; abs(d) < small -> Same; d > 0 -> More(d, false); else -> Less(-d, false) } }
    }
}

/** A stretch of days, plan against plate. */
class Duel(val plan: Total, val ate: Total, /** Planned meals that count here. */ val sides: List<Side>, /** Eaten beside the plan. */ val extras: List<Pair<String, Meal>>, /** Planned, and nothing is written about them: left out of both sums. */ val open: List<Side>) { val any get() = sides.isNotEmpty() }

/** One day, sorted: every planned meal with what was eaten for it, and the rest. */
class DayRecall(val day: Int, val sides: List<Side>, /** Meals that belong to no planned one. */ val extras: List<Pair<String, Meal>>, /** Meals that may belong to a planned one; only the person can say. */ val ask: List<Pair<Pair<String, Meal>, List<Planned>>>) {
    val duel get() = Recall.duel(listOf(this)); val eaten get() = sides.flatMap { it.meals } + extras + ask.map { it.first }
}

object Recall {
    /** The mark on a meal that the person said belongs to no planned one. */ const val ALONE = "alone"
    internal fun near(a: Double, b: Double) = abs(a - b) <= maxOf(5.0, a * .1)
    private val PLAIN = setOf("egg_raw", "egg_boiled", "egg_fried", "egg_scrambled_plain"); private val STATE = Regex("_(raw|boiled|cooked)$")
    /** The same food, whatever state it was measured in. */ fun same(a: MealItem, b: MealItem): Boolean { val x = a.foodId; val y = b.foodId; return if (x == null || y == null) Foods.norm(a.name) == Foods.norm(b.name) else x == y || x in PLAIN && y in PLAIN || x.replace(STATE, "") == y.replace(STATE, "") }
    private val AIR = setOf("water", "salt")

    /** The plan's side. Where the plan leaves a choice, the one that was eaten counts, else the first. */
    fun basis(p: Planned, foods: Foods, eaten: List<MealItem> = emptyList()): Basis {
        val m = p.meal ?: return Basis(p.own?.second?.items.orEmpty(), emptyList(), emptyList()); val ids = eaten.mapNotNull { it.foodId }.toSet()
        if (m.parts.isEmpty()) return Basis(emptyList(), listOf(m.text), emptyList()); val items = ArrayList<MealItem>(); val unknown = ArrayList<String>(); val usual = ArrayList<String>()
        for (part in m.parts) { val c = part.options.firstOrNull { it.foodId != null && it.foodId in ids } ?: part.options.firstOrNull() ?: continue; val i = Plans.item(c, foods); if (i == null) unknown += c.text else { items += i; if (c.amount == null && i.foodId !in AIR) usual += c.text } }
        return Basis(items, unknown, usual)
    }

    private fun went(p: Planned, b: Basis, meals: List<Meal>): Went {
        if (meals.isEmpty()) return when (p.fate?.fate) { Fate.SKIPPED -> Went.SKIPPED; Fate.MOVED -> Went.MOVED; else -> Went.OPEN }
        val ate = meals.flatMap { it.items }.filter { it.foodId !in AIR }; val plan = b.items.filter { it.foodId !in AIR }; val extra = ate.filter { x -> plan.none { same(x, it) } }; val hit = plan.filter { x -> ate.any { same(x, it) } }
        val all = hit.size == plan.size && plan.all { x -> near(x.grams, ate.filter { same(x, it) }.sumOf { it.grams }) }
        // What the list did not know was named by the person when they logged the planned meal.
        val named = meals.any { it.origin == Origin.PLAN } && extra.size <= b.unknown.size
        return when { all && (extra.isEmpty() || named) && (plan.isNotEmpty() || named) -> Went.AS_PLANNED; hit.isNotEmpty() || named -> Went.PARTLY; else -> Went.CHANGED }
    }

    /** Which planned meal a meal belongs to that says nothing about it: one, several to ask about, or none. */
    fun match(m: Meal, free: List<Planned>, foods: Foods): List<Planned> {
        if (m.items.isEmpty()) return emptyList(); val ids = m.items.mapNotNull { it.foodId }.toSet()
        fun shares(p: Planned) = p.own?.second?.items?.any { it.foodId in ids } == true || p.meal?.parts?.any { x -> x.options.any { it.foodId != null && it.foodId in ids } } == true
        val now = free.filter { it.slot.meal == m.type && m.type != MealType.OTHER }; val alike = now.filter(::shares); if (alike.size == 1) return alike
        // Before breakfast, after exercise, at bedtime: only the same food speaks for it.
        if (now.isEmpty()) return if (m.type == MealType.OTHER) free.filter { it.slot.meal == MealType.OTHER && shares(it) }.take(1) else emptyList()
        if (now.size > 1) return now; val k = m.total[Nutrient.KCAL]; val p = basis(now[0], foods).total[Nutrient.KCAL]
        // A coffee at one o'clock is not yet lunch. Then both are given back, with the one twice: a question.
        return if (k >= 150 || k >= p * .4) now else now + now
    }

    fun day(day: Int, menu: List<Planned>, meals: List<Pair<String, Meal>>, foods: Foods): DayRecall {
        val mine = meals.filter { it.second.day == day }.sortedBy { it.second.time }; val tags = menu.associateBy { it.tag }; val tied = LinkedHashMap<String, ArrayList<Pair<String, Meal>>>(); val extras = ArrayList<Pair<String, Meal>>(); val ask = ArrayList<Pair<Pair<String, Meal>, List<Planned>>>()
        fun tie(p: Planned, m: Pair<String, Meal>) { tied.getOrPut(p.tag) { ArrayList() } += m }
        for (m in mine) { val t = m.second.plan ?: continue; val p = tags[t] ?: menu.firstOrNull { '@' !in t && '/' in t && it.key != null && it.from == null && it.slot.name == t.substringAfter('/') }; if (p != null) tie(p, m) else extras += m }
        for (m in mine) { if (m.second.plan != null) continue; val l = match(m.second, menu.filter { it.tag !in tied && it.open }, foods); when (l.size) { 0 -> { val left = match(m.second, menu.filter { it.tag !in tied && it.fate?.fate == Fate.SKIPPED && it.slot.meal != MealType.OTHER }, foods).takeIf { x -> x.size == x.distinct().size }.orEmpty(); /* Skipped, and then a whole meal after all: was it that one? */ if (left.isEmpty()) extras += m else ask += m to left }; 1 -> tie(l[0], m); else -> ask += m to l.distinct() } }
        val sides = menu.map { p -> val l = tied[p.tag].orEmpty(); val b = basis(p, foods, l.flatMap { it.second.items }); val w = went(p, b, l.map { it.second }); Side(day, p, w, b, l) }
        return DayRecall(day, sides, extras, ask)
    }

    /** Plan against plate over some days. Only what is written counts, on both sides: a planned meal nobody said anything about is unknown and not zero. */
    fun duel(days: List<DayRecall>): Duel {
        val s = days.flatMap { it.sides }; val on = s.filter { it.counts }; val with = days.filter { d -> d.sides.any { it.counts } }; val extras = with.flatMap { d -> d.extras + d.ask.map { it.first } }
        return Duel(on.fold(Total()) { a, x -> a + x.plan.total }, on.fold(Total()) { a, x -> a + x.ate } + Nutrition.of(extras.flatMap { it.second.items }), on, extras, s.filter { it.went == Went.OPEN })
    }

    /** What a day would bring if it goes as it stands now: the person's own choices, else the plan; meals already eaten as they were. */
    fun ahead(d: DayRecall, foods: Foods): Pair<List<MealItem>, List<String>> { val items = ArrayList<MealItem>(); val odd = ArrayList<String>()
        for (s in d.sides) when { s.went.eaten -> items += s.items; s.went == Went.OPEN -> { val (i, u) = DayMenu.items(s.p, foods); items += i; odd += u } }
        items += d.extras.flatMap { it.second.items }; items += d.ask.flatMap { it.first.second.items }; return items to odd }
    /** The same dish of several days as one line: "8 eggs", "1.2 kg rice". The most frequent first. */
    class Sum(val item: MealItem, val amount: Double, val unit: String, val times: Int)
    fun sums(items: List<MealItem>): List<Sum> { val g = ArrayList<ArrayList<MealItem>>(); for (i in items) if (i.foodId !in AIR) (g.firstOrNull { same(it[0], i) } ?: ArrayList<MealItem>().also { g.add(it) }).add(i)
        return g.map { l -> val u = l[0].unit; if (l.all { it.unit == u }) Sum(l[0], l.sumOf { it.amount }, u, l.size) else Sum(l[0], l.sumOf { it.grams }, "g", l.size) }.sortedByDescending { it.times } }

    /** Is it time to offer a look at the week? On its first day to everybody, later only to those with a plan and no choice of their own yet. [away]: the first day of the week in which the offer was sent away. */
    fun offer(day: Int, away: String?, days: List<DayRecall>): Boolean { val first = monday(day); if (away == "$first") return false; return day == first || days.any { it.sides.isNotEmpty() } && days.none { d -> d.sides.any { it.p.own != null || it.p.from != null } } }
    fun monday(day: Int) = day - (java.time.LocalDate.ofEpochDay(day.toLong()).dayOfWeek.value - 1)

    /** How well a stretch of days followed the plan. */
    class Kept(val planned: Int, val asPlanned: Int, val partly: Int, val changed: Int, val skipped: Int, val moved: Int, val open: Int)
    fun kept(days: List<DayRecall>): Kept { val s = days.flatMap { it.sides }.filter { it.p.key != null }; fun n(w: Went) = s.count { it.went == w }
        return Kept(s.size, n(Went.AS_PLANNED), n(Went.PARTLY), n(Went.CHANGED), n(Went.SKIPPED), n(Went.MOVED), n(Went.OPEN)) }

    /** Is this dish what somebody means by [name]? "Biryani" is every biryani; "chicken biryani" only that one. */
    fun means(name: String, i: MealItem, foods: Foods): Boolean {
        val k = Foods.sound(Foods.norm(name)).trim(); if (k.isEmpty()) return false; val f = foods[i.foodId]; val w = listOf(k) + Words.stems(Foods.norm(name)).filter { it.length > 2 }.map { Foods.sound(it) }
        val main = listOfNotNull(i.name, i.ta, f?.en, f?.ta).filter { it.isNotEmpty() }.map { " " + Foods.sound(Foods.norm(it)) + " " }; val all = main + f?.alias.orEmpty().map { " " + Foods.sound(Foods.norm(it)) + " " }
        return f != null && foods.exact(name)?.id == f.id || w.any { x -> /* A rice idli is an idli and no rice; an egg curry holds eggs. */ all.any { it.endsWith(" $x ") } || main.any { it.startsWith(" $x ") } }
    }

    /** Dishes to add so that the days hold [want] of a food in all: spread over the days that have the least of it. */
    fun spread(have: Map<Int, Double>, want: Double): Map<Int, Double> { val days = have.keys.sorted(); if (days.isEmpty()) return emptyMap(); var left = want - have.values.sum(); val add = LinkedHashMap<Int, Double>()
        while (left > 1e-6) { val step = minOf(1.0, left); val d = days.minWith(compareBy({ have.getValue(it) + (add[it] ?: 0.0) }, { days.indexOf(it) * 3 % 7 })); add.merge(d, step, Double::plus); left -= step }; return add.toSortedMap() }
}
