package tellyum.core

/** One meal of a day as it stands now: what the diet plan gave, what the person wants instead, and what became of it. */
data class Planned(
    val slot: Slot, /** id of the diet plan / moment of the day; null for a meal the diet plan does not have. */ val key: String?, /** From the diet plan, on this day or moved here from another one. */ val meal: PlanMeal?,
    /** What the person wants to eat instead, or on top: id of the record and the record. */ val own: Pair<String, Plan>? = null, val fate: PlanFate? = null, /** The day it was moved here from. */ val from: Int? = null,
) {
    /** Still to be eaten on this day. */ val open get() = fate?.fate != Fate.SKIPPED && fate?.fate != Fate.MOVED
    /** What [Meal.plan] holds once this was eaten. A meal that was moved here is not the one that belongs here, even at the same moment of the day. */
    val tag get() = if (key == null) "own/" + own?.first.orEmpty() else if (from == null) key else "$key@$from"
    /** [tag] inside the key of a reminder, where @ has another meaning. */ val mark get() = tag.replace('@', '~')
    val start get() = meal?.takeIf { it.slot == slot }?.start ?: slot.minute
}

object DayMenu {
    /** Everything meant to be eaten on [day], in the order of the day. Moved and skipped meals stay in the list, marked by their [Planned.fate]. [option]: which one, where the plan gives several whole days to choose from. */
    fun of(day: Int, diets: List<Pair<String, DietPlan>>, plans: List<Pair<String, Plan>>, fates: List<PlanFate>, option: Int = 0): List<Planned> {
        fun diet(d: Int) = Plans.on(diets, d)?.takeIf { (_, p) -> p.to == null || d <= p.to }
        // A plan that was replaced in the middle leaves the person's own wishes behind: Friday's lunch is still Friday's lunch.
        fun older(tag: String, now: String) = '@' !in tag && '@' !in now && tag.substringAfter('/') == now.substringAfter('/') && tag != now && !now.startsWith("own/") && !tag.startsWith("own/")
        fun last(d: Int, tag: String) = fates.filter { it.day == d && (it.plan == tag || it.fate == Fate.SKIPPED && older(it.plan, tag)) }.maxByOrNull { it.time }
        val mine = plans.filter { it.second.day == day }; val used = HashSet<String>(); val out = ArrayList<Planned>()
        fun own(tag: String) = (mine.firstOrNull { it.second.instead == tag && it.first !in used } ?: mine.firstOrNull { x -> x.first !in used && x.second.instead?.let { older(it, tag) } == true })?.also { used += it.first }
        diet(day)?.let { (id, p) -> p.on(day).let { it.getOrNull(option) ?: it.firstOrNull() }?.meals.orEmpty().forEach { m -> val key = "$id/${m.slot.name}"; out += Planned(m.slot, key, m, own(key), last(day, key)) } }
        for (f in fates.filter { it.fate == Fate.MOVED && it.to == day && '@' !in it.plan }.distinctBy { it.day to it.plan }) {
            if (last(f.day, f.plan) != f || diet(f.day)?.first != f.plan.substringBefore('/')) continue; val same = diet(f.day)?.second?.on(f.day).orEmpty().mapNotNull { d -> d.meals.firstOrNull { it.slot.name == f.plan.substringAfter('/') } }
            // Of several menus to choose from, the one that was chosen when it moved.
            val m = same.firstOrNull { it.text.take(300) == f.note } ?: same.firstOrNull() ?: continue
            // To another moment of the same day is a move too; to the very same place is none.
            val slot = f.toSlot ?: m.slot; if (f.day == day && slot == m.slot) continue; val tag = "${f.plan}@${f.day}"; out += Planned(slot, f.plan, m, own(tag), last(day, tag), f.day) }
        for (x in mine) if (x.first !in used) out += Planned(Slot.entries.firstOrNull { it.meal == x.second.type } ?: Slot.EVENING, null, null, x, last(day, "own/${x.first}"))
        return out.sortedBy { it.start }
    }
    /** Dishes of a planned meal: the person's own choice first, else the first choice of the diet plan. What the list does not know comes back by name. */
    fun items(p: Planned, foods: Foods): Pair<List<MealItem>, List<String>> = p.own?.let { it.second.items to emptyList<String>() } ?: p.meal?.let { Plans.items(it, foods) } ?: (emptyList<MealItem>() to emptyList())
}

/** Something to write down: the record, or null to take it away. */
typealias Write = Pair<String, Body?>

/** How a person bends a plan. Nothing here touches the diet plan itself; every change is a record of its own and can be taken back. */
object Bend {
    /** One record for one planned meal of one day, on whatever phone it is written. */
    fun id(day: Int, tag: String) = "fate:$day:" + tag.replace('/', ':').replace('@', '.').filter { it.isLetterOrDigit() && it.code < 128 || it in ":_.-" }.takeLast(66)
    /** All records about one planned meal of a day; one of them may come from the plan before this one. */
    fun ids(p: Planned, day: Int) = setOfNotNull(id(day, p.tag), p.fate?.takeIf { it.day == day }?.let { id(day, it.plan) })
    private fun fate(p: Planned, day: Int, f: Fate, now: Long, to: Int? = null, slot: Slot? = null) = PlanFate(day, p.tag, f, to, slot, (p.meal?.text ?: p.own?.second?.items?.joinToString { it.name }).orEmpty().take(300), now)

    fun skip(p: Planned, day: Int, now: Long): List<Write> = listOf(id(day, p.tag) to fate(p, day, Fate.SKIPPED, now))
    fun changed(p: Planned, day: Int, now: Long): List<Write> = listOf(id(day, p.tag) to fate(p, day, Fate.CHANGED, now))
    /** Back to how the plan has it: not skipped, not moved, not changed. */
    fun clear(p: Planned, day: Int, plans: List<Pair<String, Plan>>, now: Long): List<Write> = if (p.fate?.fate == Fate.MOVED && p.meal != null) move(p, day, day, p.slot, plans, now) else ids(p, day).map { it to null }

    /** To another day, or another moment. A meal that was moved before goes on from where it is; there is always one step from the plan to where it lies now. The person's own choice goes with it. [plans]: all of those, wherever they lie. */
    fun move(p: Planned, day: Int, to: Int, slot: Slot, plans: List<Pair<String, Plan>>, now: Long): List<Write> {
        val key = p.key; val own = p.own ?: plans.firstOrNull { key != null && it.second.instead == "$key@${p.from ?: day}" }
        if (key == null) return own?.let { (k, x) -> listOf(k to x.copy(day = to, type = slot.meal)) }.orEmpty()
        val home = p.from ?: day; val first = p.meal?.slot ?: p.slot; val back = to == home && slot == first; val out = ArrayList<Write>()
        if (p.from != null) out += id(day, p.tag) to null
        out += id(home, key) to if (back) null else PlanFate(home, key, Fate.MOVED, to, slot.takeIf { it != first }, p.meal?.text.orEmpty().take(300), now)
        if (own != null) out += own.first to own.second.copy(day = to, type = slot.meal, instead = if (back) key else "$key@$home")
        return out
    }
    /** Something else instead of the planned meal. */
    fun want(p: Planned, day: Int, items: List<MealItem>): Write = (p.own?.first ?: newId()) to (p.own?.second?.copy(items = items, name = "") ?: Plan(day, p.slot.meal, items, instead = p.tag.takeIf { p.key != null }))
}
