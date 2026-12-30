package tellyum.core

/** One meal of a day as it stands now: what the diet plan gave, what the person wants instead, and what became of it. */
data class Planned(
    val slot: Slot, /** id of the diet plan / moment of the day; null for a meal the diet plan does not have. */ val key: String?, /** From the diet plan, on this day or moved here from another one. */ val meal: PlanMeal?,
    /** What the person wants to eat instead, or on top: id of the record and the record. */ val own: Pair<String, Plan>? = null, val fate: PlanFate? = null, /** The day it was moved here from. */ val from: Int? = null,
) { /** Still to be eaten on this day. */ val open get() = fate?.fate != Fate.SKIPPED && fate?.fate != Fate.MOVED }

object DayMenu {
    /** Everything meant to be eaten on [day], in the order of the day. Moved and skipped meals stay in the list, marked by their [Planned.fate]. */
    fun of(day: Int, diets: List<Pair<String, DietPlan>>, plans: List<Pair<String, Plan>>, fates: List<PlanFate>): List<Planned> {
        fun diet(d: Int) = Plans.on(diets, d)?.takeIf { (_, p) -> p.to == null || d <= p.to }
        fun last(d: Int, key: String) = fates.filter { it.day == d && it.plan == key }.maxByOrNull { it.time }
        val mine = plans.filter { it.second.day == day }; val used = HashSet<String>(); val out = ArrayList<Planned>()
        diet(day)?.let { (id, p) -> p.on(day).firstOrNull()?.meals.orEmpty().forEach { m -> val key = "$id/${m.slot.name}"; val own = mine.firstOrNull { it.second.instead == key }; own?.let { used += it.first }; out += Planned(m.slot, key, m, own, last(day, key)) } }
        for (f in fates.filter { it.fate == Fate.MOVED && it.to == day && it.day != day }) { if (last(f.day, f.plan) != f) continue; val m = diets.firstOrNull { it.first == f.plan.substringBefore('/') }?.second?.on(f.day)?.firstOrNull()?.meals?.firstOrNull { it.slot.name == f.plan.substringAfter('/') } ?: continue; out += Planned(f.toSlot ?: m.slot, f.plan, m, from = f.day) }
        for (x in mine) if (x.first !in used) out += Planned(Slot.entries.firstOrNull { it.meal == x.second.type } ?: Slot.EVENING, null, null, x)
        return out.sortedBy { it.meal?.takeIf { m -> m.slot == it.slot }?.start ?: it.slot.minute }
    }
    /** Dishes of a planned meal: the person's own choice first, else the first choice of the diet plan. What the list does not know comes back by name. */
    fun items(p: Planned, foods: Foods): Pair<List<MealItem>, List<String>> = p.own?.let { it.second.items to emptyList<String>() } ?: p.meal?.let { Plans.items(it, foods) } ?: (emptyList<MealItem>() to emptyList())
}
