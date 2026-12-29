package platelore.core

/** Finds what repeats. It only ever suggests; a single occurrence is never enough, and a "no" is remembered too. */
object Memories {
    private const val DAY = 86_400_000L
    class Change(val time: Long, val recordId: String, val from: MealItem, val to: MealItem)

    fun notice(meals: List<Record>, known: List<Memory>, today: Int, corrections: List<Memory> = emptyList()): List<Memory> {
        val have = known.map { it.key }.toSet(); val out = ArrayList<Memory>()
        val recent = meals.filter { !it.deleted && it.body is Meal && it.body.day > today - 60 }.sortedByDescending { (it.body as Meal).time }
        // Portions: the same chosen amount on at least four different days, and in most of the last servings.
        val byFood = HashMap<String, ArrayList<Triple<Record, MealItem, Meal>>>()
        for (r in recent) { val m = r.body as Meal; for (i in m.items) if (i.foodId != null) byFood.getOrPut(i.foodId) { ArrayList() }.add(Triple(r, i, m)) }
        for ((id, l) in byFood) {
            val last = l.take(8); val best = last.groupBy { it.second.amount to it.second.unit }.maxByOrNull { it.value.size } ?: continue; val days = best.value.map { it.third.day }.distinct().size
            if (days >= 4 && best.value.size * 10 >= last.size * 6) { val key = "portion:$id"; if (key !in have) out += Memory(MemoryKind.PORTION, key, id, amount = best.key.first, unit = best.key.second, state = MemoryState.SUGGESTED, evidence = best.value.take(6).map { Evidence(it.third.time, it.first.id) }) }
        }
        // Habits: the same food in the same meal on at least five days and in most of these meals of the last four weeks.
        val month = recent.filter { (it.body as Meal).day > today - 28 }
        for (type in MealType.entries) {
            val of = month.filter { (it.body as Meal).type == type }; val days = of.map { (it.body as Meal).day }.distinct().size; if (days < 7) continue
            for ((id, l) in of.flatMap { r -> (r.body as Meal).items.mapNotNull { it.foodId }.distinct().map { it to r } }.groupBy({ it.first }, { it.second })) { val n = l.map { (it.body as Meal).day }.distinct().size; val key = "habit:$type:$id"; if (n >= 5 && n * 2 >= days && key !in have) out += Memory(MemoryKind.HABIT, key, id, meal = type, state = MemoryState.SUGGESTED, evidence = l.take(6).map { Evidence((it.body as Meal).time, it.id) }) }
        }
        return out.sortedByDescending { it.evidence.size }.take(5)
    }

    /** Called when somebody changes what the app had proposed. From the third equal change on, the app asks whether to remember it. */
    fun corrected(old: Memory?, c: Change): Memory? {
        if (c.from.foodId == null || c.from.foodId == c.to.foodId || c.to.foodId == null) return null
        val key = "correction:${c.from.foodId}>${c.to.foodId}"; val e = (old?.evidence.orEmpty() + Evidence(c.time, c.recordId, "${c.from.name} → ${c.to.name}")).takeLast(8)
        return (old ?: Memory(MemoryKind.CORRECTION, key, c.from.foodId, toFoodId = c.to.foodId, state = MemoryState.SUGGESTED)).copy(evidence = e)
    }
    /** Worth asking about: not before it has happened three times. */
    fun ripe(m: Memory) = m.state == MemoryState.SUGGESTED && (m.kind != MemoryKind.CORRECTION || m.evidence.map { it.time / DAY }.distinct().size >= 2 && m.evidence.size >= 3)

    fun usual(all: List<Memory>): (String) -> Portion? { val m = all.filter { it.kind == MemoryKind.PORTION && it.state == MemoryState.CONFIRMED && it.amount != null && it.unit != null }.associate { it.foodId to Portion(it.unit!!, it.amount!!) }; return { m[it] } }
    /** The few memories that matter for a question, for a model with little room. */
    fun relevant(all: List<Memory>, text: String, foods: Foods, limit: Int = 8): List<Memory> {
        val ids = foods.hints(text, 20).map { it.id }.toSet(); return all.filter { it.state == MemoryState.CONFIRMED }.sortedByDescending { (if (it.foodId in ids) 10 else 0) + when (it.kind) { MemoryKind.CONTEXT -> 6; MemoryKind.DISLIKE -> 5; MemoryKind.LIKE -> 4; MemoryKind.HABIT -> 2; else -> 0 } }.take(limit)
    }
}
