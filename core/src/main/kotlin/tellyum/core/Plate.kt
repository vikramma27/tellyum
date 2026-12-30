package tellyum.core

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Reads the list a seeing model wrote about a photo: every food on the plate by itself, with how many or how much. The model only names and counts; which food of the list that is, and what it holds, is decided here. */
object Plate {
    @Serializable private data class Answer(val foods: List<Line> = emptyList())
    @Serializable private data class Line(val name: String, val count: Double = 1.0, val grams: Double = 0.0)
    /** [others]: what else it could be, likeliest first, to swap with one touch. */
    class Part(val said: String, val food: Found, val others: List<Food>)
    /** [unknown]: words that fit no food at all. */
    class Result(val parts: List<Part>, val unknown: List<String>)

    /** No example foods in here: small models repeat them instead of looking. */
    const val ASK = "List every separate food in this photo of a meal, most of them Indian or South Indian. Look first, then name each one by its exact everyday dish name, with its kind if you can see it. Name only what is really in the photo. One entry for each kind of food; do not list the same food twice. count: how many pieces of it are there, with halves and cut pieces put together into whole ones (two halves of an egg are 1); for food that is not in pieces, such as rice or curry, 1. grams: your estimate of the weight of all of it. Leave out plates, spoons, hands and leaves used as plates."
    val GRAMMAR = """
root ::= "{\"foods\": [" item (", " item){0,13} "]}"
item ::= "{\"name\": \"" [a-zA-Z0-9 ()'&,/-]{2,40} "\", \"count\": " [0-9]{1,3} ("." [0-9]{1,2})? ", \"grams\": " [0-9]{1,4} "}"
""".trim()

    /** [seen]: what the picture recogniser says about the whole photo, likeliest first. It knows South Indian dishes better than the model, but cannot see that there are several. */
    fun read(raw: String, foods: Foods, seen: List<Food> = emptyList()): Result? {
        val a = raw.indexOf('{'); if (a < 0 || raw.length > 8000) return null
        val lines = runCatching { json.decodeFromString<Answer>(raw.substring(a, raw.lastIndexOf('}') + 1)).foods }.getOrNull() ?: LINE.findAll(raw).map { Line(it.groupValues[1], it.groupValues[2].toDoubleOrNull() ?: 1.0, it.groupValues[3].toDoubleOrNull() ?: 0.0) }.toList()
        val parts = ArrayList<Part>(); val odd = ArrayList<String>()
        for (l in lines.take(14)) {
            val whole = l.name.replace('_', ' ').filter { !it.isISOControl() }.trim().take(60); val said = whole.substringBefore(" or "); val second = whole.substringAfter(" or ", ""); val name = clean(said); if (name.isEmpty() || name in DISHWARE) continue
            val kind = KINDS.firstOrNull { it.vague.matches(name) }
            val f = (kind?.pick(foods, seen, name, parts.map { it.food.food.id }) ?: foods.exact(name) ?: foods.made(name) ?: foods.near(name) ?: close(foods, name) ?: KINDS.firstOrNull { it.word.containsMatchIn(name) }?.pick(foods, seen, name, emptyList()))
            if (f == null) { if (said !in odd) odd += said; continue }
            val share = when { QUARTER.containsMatchIn(said) -> .25; HALF.containsMatchIn(said) -> .5; else -> 1.0 }
            val found = amount(f, l.count * share, l.grams, CUT.containsMatchIn(said) && f.cat == "vegetable") ?: continue
            val same = parts.indexOfFirst { it.food.food.id == f.id }
            // The same food named twice is one food; when it was counted, the counts belong together.
            if (same >= 0) { val o = parts[same]; if (found.unit == o.food.unit && found.unit in PIECES && said != o.said) Nutrition.grams(f, o.food.amount + found.amount, found.unit)?.let { parts[same] = Part(o.said, o.food.copy(amount = o.food.amount + found.amount, grams = it), o.others) }; continue }
            parts += Part(said, found, (listOfNotNull(clean(second).takeIf { it.isNotEmpty() }?.let { foods.exact(it) }) + others(f, name, foods, seen)).filter { it.id != f.id }.distinctBy { it.id }.take(4))
        }
        return if (parts.isEmpty() && odd.isEmpty()) null else Result(parts, odd)
    }

    /** What else it could be: dishes of the same kind that the recogniser finds likely, then foods with a similar name. */
    fun others(f: Food, name: String, foods: Foods, seen: List<Food>): List<Food> { val kind = KINDS.firstOrNull { it.has(f) }
        return (seen.filter { if (kind != null) kind.has(it) else it.cat == f.cat }.take(3) + foods.maybe(name, 3) + foods.search(name, 3) + kind?.usual.orEmpty().mapNotNull { foods[it] }).filter { it.id != f.id }.distinctBy { it.id }.take(4) }

    /** Pieces are counted. For everything else the model's weight counts, unless it is out of all proportion to a usual helping. */
    fun amount(f: Food, count: Double, grams: Double, /** Sliced or chopped: the number says nothing. */ cut: Boolean = false): Found? {
        val unit = f.def.name; val usual = Nutrition.grams(f, f.def.value, unit) ?: return null
        if (cut && grams.isFinite() && grams in 5.0..usual * 2.5) return Found(f, ((grams / 5).roundToInt() * 5).toDouble(), "g", ((grams / 5).roundToInt() * 5).toDouble(), true, .8)
        if (unit in PIECES && count.isFinite() && count > 0 && count <= 30) { val n = ((count * 4).roundToInt() / 4.0).coerceAtLeast(.25); Nutrition.grams(f, n, unit)?.let { return Found(f, n, unit, it, true, .8) } }
        if (grams.isFinite() && grams >= usual * .25 && grams <= usual * 2.5) { val g = ((grams / 5).roundToInt() * 5).coerceAtLeast(5).toDouble(); return Found(f, g, "g", g, true, .8) }
        return Found(f, f.def.value, unit, usual, true, .8)
    }

    fun clean(s: String) = Foods.norm(s.replace(BRACKETS, " ").replace(Regex("(?i)hard[- ]?boiled"), "boiled")).replace(Regex(" \\d+$"), "").split(' ').filter { it !in EXTRA }.joinToString(" ").replace(OF, "").trim()

    /** The best hit of the search, if it holds the word that says what it is, which is the last one: "crispy fried okra" must not become fried rice. */
    private fun close(foods: Foods, name: String): Food? { val last = name.split(' ').lastOrNull { it.length > 2 } ?: return null; val stems = Words.stems(last) + last
        return foods.search(name, 5).firstOrNull { s -> Foods.norm(s.en + " " + s.alias.joinToString(" ")).split(' ').any { it in stems } } }

    /** A kind of food that a model often names no closer than this. */
    private class Kind(/** Names that say only the kind. */ val vague: Regex, /** Any name of this kind. */ val word: Regex, val cats: Set<String>, val usual: List<String>, val plain: Regex? = null) {
        fun has(f: Food) = f.cat in cats || f.id in usual
        /** [had]: what is on the plate already; a second curry is another curry. */
        fun pick(foods: Foods, seen: List<Food>, name: String, had: List<String>): Food? = (if (plain != null && plain.containsMatchIn(name)) null else seen.firstOrNull { has(it) && it.id !in had }) ?: usual.firstNotNullOfOrNull { i -> foods[i]?.takeIf { it.id !in had } } ?: usual.firstNotNullOfOrNull { foods[it] }
    }
    private val KINDS = listOf(
        Kind(Regex("(white |plain |yellow |green |orange |brown |red |spiced |seasoned |mixed |variety |flavou?red |cooked |steamed |herb(ed)? |masala )*rice( dish)?"), Regex("\\brice\\b"), setOf("rice"), listOf("rice_cooked"), Regex("white|plain|steamed")),
        Kind(Regex("(crispy |fried |crunchy |thin |indian )*(cracker|crackers|wafer|wafers|papadum|poppadom|poppadum|pappadam|crisp|crisps|crispy snack|fried item|fried snack|snack)"), Regex("cracker|wafer|crisp"), emptySet(), listOf("appalam")),
        Kind(Regex("(indian |folded |round |thin |wheat |whole wheat )*(flatbread|flatbreads|flat bread)"), Regex("flat ?bread"), setOf("bread"), listOf("chapati")),
        Kind(Regex("(brown |red |yellow |orange |spicy |thick |thin |indian |meat |vegetable |mixed )*(curry|gravy|curry sauce|stew)"), Regex("curry|gravy|stew"), setOf("curry"), listOf("veg_kurma", "sambar", "chicken_curry")),
        Kind(Regex("(white |creamy |spiced )*(yogurt|yoghurt)( sauce| dip)?"), Regex("yogh?urt|raita"), setOf("dairy"), listOf("curd")),
    )
    private val PIECES = setOf("piece", "slice", "small", "medium", "large")
    private val DISHWARE = setOf("plate", "bowl", "spoon", "fork", "banana leaf", "leaf", "hand", "cup", "glass", "tray", "food", "meal", "dish", /* Garnish and seasoning are part of the dish they lie on. */ "cilantro", "coriander", "coriander leaves", "mint", "mint leaves", "curry leaves", "spice", "spices", "herbs", "garnish", "spoonful", "batter", "seasoning")
    private val EXTRA = setOf("fresh", "cooked", "sliced", "slices", "slice", "homemade", "chopped", "garnish", "garnished", "traditional", "pieces", "piece", "halves", "half", "halved", "quarter", "quarters", "quartered", "whole", "some", "small", "large", "big", "cut", "side", "portion", "serving")
    private val CUT = Regex("(?i)\\b(sliced?s?|chopped|rings?|shredded|grated|fried|diced)\\b")
    private val OF = Regex("^(a |the )?(bowl|plate|cup|glass|slices?|heap|pile) of ")
    private val BRACKETS = Regex("\\([^)]*\\)?"); private val HALF = Regex("(?i)\\bhal(f|ves|ved)\\b"); private val QUARTER = Regex("(?i)\\bquarter")
    private val LINE = Regex("\"name\":\\s*\"([^\"]+)\",\\s*\"count\":\\s*([\\d.]+)(?:,\\s*\"grams\":\\s*([\\d.]+))?")
}
