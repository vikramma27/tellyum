package tellyum.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The moments of a day a diet plan speaks of. */
enum class Slot(val meal: MealType, /** Usual start, in minutes, when the plan names no time. */ val minute: Int) {
    WAKING(MealType.OTHER, 390), PRE_WORKOUT(MealType.OTHER, 420), POST_WORKOUT(MealType.OTHER, 480), BREAKFAST(MealType.BREAKFAST, 510), MID_MORNING(MealType.MORNING_SNACK, 660), LUNCH(MealType.LUNCH, 780), EVENING(MealType.EVENING_SNACK, 990), DINNER(MealType.DINNER, 1170), BEDTIME(MealType.OTHER, 1290)
}

/** One thing to eat. [text] is what the plan says; the rest is what the app understood of it. */
@Serializable data class PlanChoice(val text: String, val foodId: String? = null, val amount: Double? = null, val unit: String? = null)
/** Something that belongs to the meal; any one of [options] will do. */
@Serializable data class PlanPart(val options: List<PlanChoice>)
@Serializable data class PlanMeal(val slot: Slot, /** Minutes of the day. */ val from: Int? = null, val to: Int? = null, /** Word for word from the plan. */ val text: String, val parts: List<PlanPart> = emptyList()) { val start get() = from ?: slot.minute }
/** [days]: a bit for each weekday, Monday first. 0: the [nth] day of a plan that counts its days. */
@Serializable data class PlanDay(val days: Int = 127, val nth: Int = 0, val meals: List<PlanMeal>, /** "Option 2" and the like. */ val name: String = "", /** Plans with several weeks or menus number them from 0. */ val set: Int = 0)
enum class RuleKind { DO, EAT, LIMIT, AVOID, HOW }
@Serializable data class PlanRule(val kind: RuleKind, val text: String, val group: String = "")

/** A diet plan somebody was given. It is in force from [day] until the next one begins; older ones stay as they were. */
@Serializable @SerialName("diet") data class DietPlan(
    override val day: Int, /** The last day, if the plan says how long it runs. */ val to: Int? = null, val title: String = "", val by: String = "", val person: String = "", val daysMin: Int? = null, val daysMax: Int? = null,
    val kcal: Int? = null, val kcalGiven: Int? = null, val protein: Int? = null, val carbs: Int? = null, val fat: Int? = null, val fibre: Int? = null, val waterMl: Int? = null, val saltG: Double? = null, val sleepH: Double? = null, val moveMin: Int? = null, val moveMax: Int? = null, val heightCm: Double? = null, val weightKg: Double? = null,
    val week: List<PlanDay> = emptyList(), val rules: List<PlanRule> = emptyList(), /** The original on this phone, if it is still here. */ val file: String? = null, val note: String = "",
) : Body {
    /** What the plan offers on a day; more than one when it gives whole days to choose from. */
    fun on(d: Int): List<PlanDay> {
        val bit = 1 shl java.time.LocalDate.ofEpochDay(d.toLong()).dayOfWeek.value - 1
        // "Week 1", "Week 2": one after the other, and over again. Several menus without such names are there to choose from.
        val weeks = week.filter { it.name.startsWith("Week") || it.name.startsWith("Phase") }.map { it.set }.distinct().sorted(); val week = if (weeks.size < 2) week else weeks[Math.floorMod(Math.floorDiv(d - day, 7), weeks.size)].let { s -> week.filter { it.set == s } }
        week.filter { it.days and bit != 0 }.let { l -> val own = l.filter { it.days != 127 }; if (own.isNotEmpty()) return own; if (l.isNotEmpty()) return l }
        val n = week.filter { it.nth > 0 }.groupBy { it.nth }.toSortedMap().values.toList(); return if (n.isEmpty()) emptyList() else n[Math.floorMod(d - day, n.size)]
    }
}

object Plans {
    /** The plan in force on a day: the latest that has begun. */
    fun on(plans: List<Pair<String, DietPlan>>, d: Int) = plans.filter { it.second.day <= d }.maxWithOrNull(compareBy({ it.second.day }, { it.second.to ?: Int.MAX_VALUE }))
    /** The meal to think of now: the next one that is neither eaten nor more than [late] minutes past. */
    fun next(meals: List<PlanMeal>, minute: Int, done: Set<Slot>, late: Int = 90): PlanMeal? { val l = meals.sortedBy { it.start }; return l.firstOrNull { it.slot !in done && (it.to ?: (it.start + 30)) + late >= minute } }

    /** What of a day is behind the person: the slots eaten from the plan, and those whose meal was told in other words. */
    fun done(id: String, meals: List<Meal>): Set<Slot> { val own = meals.mapNotNull { it.plan }.filter { it.startsWith("$id/") }.mapNotNull { p -> Slot.entries.firstOrNull { it.name == p.substringAfter('/') } }; val types = meals.filter { it.plan == null }.map { it.type }.toSet() - MealType.OTHER; return own.toSet() + Slot.entries.filter { it.meal in types } }
    /** A meal in the words of the person or the plan, taken apart anew. */
    fun meal(slot: Slot, from: Int?, to: Int?, text: String, foods: Foods) = PlanMeal(slot, from, to, text.trim(), PlanWords.parts(text.trim(), foods))
    /** The plan's own numbers as goals; what it leaves open comes from [base] or from an even split. Null when it names no energy, or so little that nobody should follow it without a doctor beside them. */
    fun goals(p: DietPlan, day: Int, base: Target?): Target? { val k = p.kcal?.takeIf { it in 800..6000 } ?: return null; return Target(day, k, (p.protein ?: base?.protein ?: k / 20).coerceIn(10, 400), (p.carbs ?: k / 8).coerceIn(20, 900), (p.fat ?: k / 30).coerceIn(10, 300), (p.fibre ?: base?.fibre ?: 25).coerceIn(5, 100), (p.waterMl ?: base?.waterMl ?: 2200).coerceIn(500, 8000), own = true) }
    /** What the plan says about a food: the rule against it, or true if it is part of the plan, or null when it is not mentioned. */
    fun may(p: DietPlan, f: String, foods: Foods): Any? { val id = foods.exact(f)?.id; against(p, f, id, foods)?.let { return it }; val t = terms(f); return if (t.isNotEmpty() && (p.week.any { d -> d.meals.any { m -> t.all { it in terms(m.text) } } } || p.rules.any { it.kind == RuleKind.EAT && t.all { w -> w in terms(it.text) } })) true else null }

    /** Two places of one plan that do not agree. Only the person who wrote the plan can say which one counts. */
    data class Clash(val word: String, val avoid: String, val eat: String)
    private val vague = words("food foods item items product products high low fat fatty excess whole white red snack snacks meat meats health body small quantity portion large limit limited needed worsens symptoms outside packed processed fried junk meals meal drink drinks daily spicy cold hot warm full cream easy hard digestive water sugar sweet sweets fruit fruits vegetable vegetables veg veggies raw plain ripe over juice juices gut good more take make made also with only like such than from your this that them they dont avoid include skip don consume intake salty salted oil oils unhealthy healthy based items per day time")
    private fun words(s: String) = s.split(' ').toSet()
    internal fun terms(s: String) = PAIRS.fold(Foods.norm(s)) { t, (a, b) -> t.replace(a, b) }.split(' ').filter { it.length > 3 && it !in vague && it[0].isLetter() }.map(::root).toSet()
    internal fun root(w: String) = when { w.length > 5 && w.endsWith("oes") -> w.dropLast(2); w.length > 5 && w.endsWith("ies") -> w.dropLast(3) + "y"; w.length > 4 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1); else -> w }
    /** Foods of two words whose single words mean something else. */ private val PAIRS = listOf("custard apple" to "custardapple", "sweet potato" to "sweetpotato", "butter milk" to "buttermilk", "butter beans" to "butterbeans", "butter bean" to "butterbeans", "peanut butter" to "peanutbutter", "coconut water" to "coconutwater", "green gram" to "greengram", "ash gourd" to "ashgourd", "bitter gourd" to "bittergourd", "millet rice" to "millet", "millets rice" to "millet", "egg white" to "eggwhite", "egg whites" to "eggwhite", "ice cream" to "icecream", "white bread" to "whitebread", "red meat" to "redmeat")
    private val spice = setOf("coconut", "olive", "pepper", "mint")
    fun clashes(p: DietPlan): List<Clash> {
        val eat = p.week.flatMap { d -> d.meals.map { it.text } } + p.rules.filter { it.kind == RuleKind.EAT || it.kind == RuleKind.DO && !NO.containsMatchIn(it.text) }.map { it.text }
        val at = LinkedHashMap<String, String>(); for (t in eat) for (w in terms(t)) at.putIfAbsent(w, t); val out = LinkedHashMap<String, Clash>()
        for (r in p.rules.filter { it.kind == RuleKind.AVOID }) for (w in terms(r.text.replace(PART, " "))) if (w !in spice) at[w]?.let { out.putIfAbsent(w, Clash(w, r.text, it)) }
        return out.values.toList()
    }
    private val NO = Regex("(?i)\\b(avoid|don.?t|do not|never|not|no)\\b"); /** "white rice (excess)" and "ghee (limit to ½ tsp)" do not forbid the thing itself. */ private val PART = Regex("(?i)[\\p{L} ]+\\((?:excess|limit)[^)]*\\)")

    /** The rule a food goes against, or null. Whole words only, so that "mango" does not catch "mangosteen". */
    fun against(p: DietPlan, f: String, id: String?, foods: Foods): PlanRule? {
        val names = terms(f) + (foods[id]?.let { terms(it.en.substringBefore('(')) } ?: emptySet()); if (names.isEmpty()) return null
        val planned = p.week.any { d -> d.meals.any { m -> m.parts.any { x -> x.options.any { it.foodId != null && it.foodId == id } } } }; if (planned) return null
        return p.rules.firstOrNull { r -> r.kind == RuleKind.AVOID && terms(r.text.replace(PART, " ")).any { it in names } }
    }

    /** The dishes of a planned meal as entries for the diary. [pick]: which option of each part, null to leave it out. What the list does not know comes back by name. */
    fun items(m: PlanMeal, foods: Foods, pick: (Int) -> Int? = { 0 }): Pair<List<MealItem>, List<String>> {
        val out = ArrayList<MealItem>(); val unknown = ArrayList<String>()
        m.parts.forEachIndexed { i, p -> val c = pick(i)?.let { p.options.getOrNull(it) } ?: return@forEachIndexed; val x = item(c, foods); if (x == null) unknown += c.text else out += x }
        return out to unknown
    }
    fun item(c: PlanChoice, foods: Foods): MealItem? { val f = foods[c.foodId] ?: return null; return Parser(foods).make(f, c.amount, c.unit, 1.0)?.item()?.copy(sure = null) }

    /** How a stretch of days went, for the person and for whoever wrote the plan. */
    class Look(val days: Int, val written: Int, /** Planned meals on the written days, and how many of them were eaten as planned. */ val meals: Int, val kept: Int, val average: Total?, val waterMl: Int?, val minutes: Int, val firstKg: Double?, val lastKg: Double?)
    fun look(id: String, p: DietPlan, records: List<Body>, until: Int): Look {
        val end = minOf(until, p.to ?: until); val q = Insights.period(records, p.day, maxOf(p.day, end)); val meals = records.filterIsInstance<Meal>().filter { it.day in p.day..end }; val on = q.logged.map { it.day }
        // Something else in the place of a planned meal is written there too, but it is not the plan.
        val other = records.filterIsInstance<PlanFate>().filter { it.fate == Fate.CHANGED }.map { it.day to it.plan }.toSet()
        val w = records.filterIsInstance<Weight>().filter { it.day in p.day - 3..end }.sortedBy { it.time }
        return Look(end - p.day + 1, on.size, on.sumOf { d -> p.on(d).firstOrNull()?.meals?.size ?: 0 }, meals.filter { it.plan?.startsWith("$id/") == true && (it.day to it.plan) !in other }.distinctBy { it.day to it.plan }.size, q.average, q.waterDays.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.waterMl } / l.size }, q.days.sumOf { it.minutes }, w.firstOrNull()?.kg, w.lastOrNull()?.kg)
    }

    /** Every dish of a week, the first choice of each, for the shopping list. */
    fun week(p: DietPlan, from: Int, foods: Foods): List<Plan> = (from..from + 6).flatMap { d -> p.on(d).firstOrNull()?.meals.orEmpty().map { m -> Plan(d, m.slot.meal, items(m, foods).first) } }.filter { it.items.isNotEmpty() }
}

/** What somebody wants to know about their plan. */
sealed interface PlanWish {
    /** What does it say for a meal, or for now. */ data class Say(val slot: Slot?, val ahead: Int) : PlanWish
    /** Is this food allowed? */ data class May(val food: String) : PlanWish
    /** They ate what was planned. */ data class Ate(val slot: Slot?) : PlanWish
    companion object {
        private val MAY = listOf(Regex("^(?:can|may|could|should) i (?:eat|have|drink|take) (?:some |a |an |any )?(.+?)(?: now| today| tonight| daily)?$"), Regex("^(?:is|are) (.+?) (?:allowed|ok|okay|good for me|in my plan|on my plan|fine)(?: .*)?$"), Regex("^(.+?) சாப்பிடலாமா$"), Regex("^(.+?) sapidalama$"))
        private val ASK = Regex("\\b(what|whats|which|show|tell|when)\\b|என்ன|\\benna\\b"); private val PLAN = Regex("\\b(diet|plan|planned|menu)\\b|திட்ட"); private val EAT = Regex("\\b(should i eat|do i eat|to eat|next meal|can i eat|should i have)\\b|சாப்பிட வேண்டும்|enna sapida"); private val ATE = Regex("\\b(ate|had|finished|followed|done|eaten)\\b|சாப்பிட்டேன்")
        fun of(s: String): PlanWish? { val t = s.lowercase().replace("'", "").replace("’", "").replace(Regex("[?.!,]"), " ").replace(Regex("\\s+"), " ").trim(); val ahead = if (Regex("\\btomorrow\\b|நாளை").containsMatchIn(t)) 1 else 0
            for (r in MAY) r.find(t)?.groupValues?.get(1)?.takeIf { it.length > 2 && it !in setOf("now", "next", "today", "something") }?.let { return May(it) }
            val slot = when { Regex("breakfast|காலை").containsMatchIn(t) -> Slot.BREAKFAST; Regex("mid.?morning|முற்பகல்").containsMatchIn(t) -> Slot.MID_MORNING; Regex("lunch|மதிய").containsMatchIn(t) -> Slot.LUNCH; Regex("evening|snack|மாலை").containsMatchIn(t) -> Slot.EVENING; Regex("dinner|supper|tonight|இரவு").containsMatchIn(t) -> Slot.DINNER; else -> null }
            val ask = ASK.containsMatchIn(t); val plan = PLAN.containsMatchIn(t); if (!ask && plan && ATE.containsMatchIn(t) && !Regex("\\b(not|didnt|never)\\b").containsMatchIn(t)) return Ate(slot)
            return if (ask && (plan || EAT.containsMatchIn(t) || slot != null && Regex("\\bfor\\b").containsMatchIn(t) && !Regex("\\b(did|had|ate|was)\\b").containsMatchIn(t))) Say(slot, ahead) else null }
    }
}
