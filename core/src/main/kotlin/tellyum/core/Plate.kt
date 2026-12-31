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
    const val ASK = "Break this photo of food into its parts: the main food, what lies on top of it, what lies next to it, and what is in the bowls. One entry for each different food, by its everyday name. count: number of whole pieces, 1 if it is not in pieces. grams: estimated weight."
    /** Asked about the same picture afterwards. It finds things the first question missed, but names wrong ones too, so its extra finds are only offered. */
    const val AGAIN = "Look at this photo of food from corner to corner. Which foods and drinks do you see, also small side dishes, sauces, vegetables and pieces lying at the rim? Give each its common name, and list each only once. count: number of whole pieces, 1 if it is not in pieces. grams: estimated weight."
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
            parts += Part(said, found, (listOfNotNull(clean(second).takeIf { it.isNotEmpty() }?.let { foods.exact(it) }) + others(f, name, foods, seen)).filter { it.id != f.id }.distinctBy { it.id }.take(7))
        }
        return if (parts.isEmpty() && odd.isEmpty()) null else Result(parts, odd)
    }

    /** One place on the photo where there is food. [dishes]: what it may be, likeliest first, with shares of 1. [left] to [bottom]: where, in shares of the photo. [colour]: how strong the colours in its middle are, 0 (white, grey) to 1. */
    class Spot(val left: Double, val top: Double, val right: Double, val bottom: Double, val sure: Double, val dishes: List<Pair<Food, Double>>, val colour: Double = 0.0) {
        val area get() = (right - left).coerceAtLeast(0.0) * (bottom - top).coerceAtLeast(0.0)
        /** How much of this lies within [o]. */
        fun within(o: Spot): Double { val w = minOf(right, o.right) - maxOf(left, o.left); val h = minOf(bottom, o.bottom) - maxOf(top, o.top); return if (w <= 0 || h <= 0 || area <= 0) 0.0 else w * h / area }
    }

    /** Which spot of the photo each food of [Placed.result] came from, to learn from the answer. */
    class Placed(val result: Result, val spots: List<Int>, /** What is only a guess: offered to touch, never listed. */ val maybe: List<Part> = emptyList())

    /** A spot with its name settled. [share]: how sure the name, or at least its kind, is. [kind]: only the kind is clear. */
    private class Named(val at: Int, val spot: Spot, val dishes: List<Pair<Food, Double>>, val share: Double, val kind: String?, val bed: Boolean) { val top get() = dishes[0].first }

    /** The foods of a photo from its spots. Pieces of the same food are counted; the same gravy seen twice is one gravy; a frame around several foods that were found one by one is left out. A weak guess is never put on the list as if it were a fact: it is offered beside it. */
    fun place(spots: List<Spot>, foods: Foods? = null): Placed? {
        val lively = spots.map { it.colour >= LIVELY && ricey(it.dishes) > .3 }
        val seen = company(spots.mapIndexed { i, s -> if (lively[i]) s.weigh { if (it.id in PALE) .1 else 1.0 } else s }).withIndex().filter { it.value.dishes.isNotEmpty() && it.value.area > 0 }.map { (i, s) -> name(i, s, lively[i], foods) }
        // A big frame around others says what the plate is as a whole. It only counts when it says something the parts do not, when it is one thing that is counted, or when it is the rice the others lie on.
        var single = seen.filter { a -> val inside = seen.filter { b -> b !== a && b.spot.area < a.spot.area * .6 && b.spot.within(a.spot) > .85 }; val plate = WHOLE.containsMatchIn(a.top.id)
            inside.size < 2 || !plate && (a.bed && a.share >= KIND || a.dishes[0].second >= CLEAR && inside.none { it.top.id == a.top.id } && inside.sumOf { it.spot.area } < a.spot.area * .3) || a.top.def.name == "piece" && a.share >= CLEAR }
        val rice = ArrayList<Named>(); for (x in single.filter { it.bed }.sortedByDescending { it.share * it.spot.sure }) if (rice.any { over(x.spot, it.spot) }) single = single - x else rice += x
        val groups = LinkedHashMap<String, MutableList<Named>>()
        for (x in single.sortedByDescending { it.spot.sure * it.share }) { val f = best(x, groups.keys); if (f.id !in groups && x.dishes[0].second < VAGUE && x.spot.sure < DIM) continue; groups.getOrPut(f.id) { ArrayList() } += x }
        val sure = ArrayList<Triple<Part, Int, Double>>(); val maybe = ArrayList<Triple<Part, Int, Double>>()
        for ((id, all) in groups) {
            // A frame around several pieces of the same food is no further piece, and two frames on nearly the same place are one, however the finder drew them.
            val loose = all.filter { x -> all.count { it !== x && it.spot.within(x.spot) > .7 && it.spot.area < x.spot.area * .6 } < 2 }.ifEmpty { all }
            val own = ArrayList<Named>(); for (x in loose) if (own.none { over(x.spot, it.spot) }) own += x
            val first = own.maxBy { it.share }; val f = first.dishes.firstOrNull { it.first.id == id }?.first ?: continue
            val found = amount(f, if (f.def.name in PIECES) maxOf(own.size.toDouble(), if (own.size == 1 || /* Of small things like fryums many share a frame. */ (f.gramsOf(f.def.name) ?: 99.0) < 10) f.def.value else 0.0) else 1.0, 0.0) ?: continue
            val near = alike(f); val rest = first.dishes.filter { it.first.id != id }; val others = (rest.take(2) + rest.filter { it.first.id in near } + rest).map { it.first }.distinctBy { it.id }.take(7)
            (if (first.share >= LISTED) sure else maybe) += Triple(Part(f.en, found.copy(sure = if (first.share >= CLEAR && first.kind == null) .8 else .5), others), first.at, first.share)
        }
        // Better one honest question than an empty page.
        if (sure.isEmpty()) maybe.maxByOrNull { it.third }?.let { sure += it; maybe -= it }
        return if (sure.isEmpty()) null else Placed(Result(sure.take(14).map { it.first }, emptyList()), sure.take(14).map { it.second }, maybe.sortedByDescending { it.third }.take(5).map { it.first })
    }
    private fun over(a: Spot, b: Spot) = a.within(b) > .7 || b.within(a) > .7

    /** When the name is doubtful but the kind is not (three biryanis share the chance), the likeliest of that kind stands for it. */
    private fun name(at: Int, s: Spot, lively: Boolean, foods: Foods?): Named { val top = s.dishes[0]; val sums = HashMap<String, Double>(); for ((f, p) in s.dishes) kind(f)?.let { sums[it] = (sums[it] ?: 0.0) + p }; val (k, sum) = sums.maxByOrNull { it.value }?.toPair() ?: ("" to 0.0)
        if (top.second >= CLEAR || !(sum >= KIND || lively && k == "rice" && sum >= .2)) return Named(at, s, s.dishes, top.second, null, lively && k == "rice" && top.first.id !in PALE)
        var l = s.dishes; var m = l.firstOrNull { kind(it.first) == k && !(lively && far(it.first)) } ?: l.first { kind(it.first) == k }
        // Biryanis that disagree about the meat are biryani rice.
        if (k == "rice") { val b = l.filter { "biryani" in it.first.id || it.first.id == "kuska" }; val all = b.sumOf { it.second }; if (b.size > 1 && all > m.second) m = if (b[0].second >= .6 * all) b[0] else (l.firstOrNull { it.first.id == "kuska" }?.first ?: foods?.get("kuska"))?.let { it to all } ?: b[0]; l = l.filter { it.first.id != m.first.id } + m }
        return Named(at, s, listOf(m) + l.filter { it !== m }, if (lively) maxOf(sum, KIND) else sum, k, lively && k == "rice") }

    private fun kind(f: Food) = when { f.cat == "rice" || f.id in RICE -> "rice"; f.cat in setOf("curry", "bread", "fish", "egg") -> f.cat; else -> null }
    private fun ricey(d: List<Pair<Food, Double>>) = d.sumOf { (f, p) -> if (kind(f) == "rice") p else 0.0 }
    private val RICE = setOf("rice_cooked", "paella", "risotto")
    /** Never strongly coloured. Orange rice is no plain rice. */ private val PALE = "rice_cooked curd_rice ven_pongal pori puttu idiyappam paruppu mashed_potato".split(' ').toSet()
    private const val LIVELY = .8; /** From here on a food is listed; below it is offered. */ private const val LISTED = .35; private const val KIND = .4

    /** Pieces that lie together are mostly the same thing: a doubtful spot joins a food that is on the plate already. */
    private fun best(x: Named, had: Set<String>): Food { val top = x.dishes[0]; if (x.share >= CLEAR) return top.first; val near = x.dishes.take(4).firstOrNull { it.first.id in had && it.second >= top.second * .6 }?.first ?: top.first
        return if (near.id in had || x.bed) near else x.dishes.firstOrNull { it.first.id in had && it.second >= .05 }?.first ?: near }
    private const val CLEAR = .45
    /** A frame the finder doubts, with a name the recogniser doubts, is more often a shadow or a pattern than food. */ private const val DIM = .5; private const val VAGUE = .15

    /** A plate has company: the white bowl beside biryani is raita, not clam chowder. Beside a clear dish of an Indian meal, foods of other tables count a quarter. They stay in the list to choose from. */
    private fun company(spots: List<Spot>): List<Spot> = if (spots.none { s -> s.sure >= .4 && (ricey(s.dishes) >= KIND && s.dishes[0].first.id !in ANYWHERE || s.dishes.firstOrNull()?.let { (f, p) -> p >= CLEAR && f.cat in HOME && f.id !in ANYWHERE } == true) }) spots else spots.map { s -> s.weigh { if (far(it)) .25 else 1.0 } }
    private fun far(f: Food) = f.cat == "western" || f.id in ELSEWHERE
    private fun Spot.weigh(by: (Food) -> Double) = Spot(left, top, right, bottom, sure, dishes.map { (f, p) -> f to p * by(f) }.sortedByDescending { it.second }, colour)
    private val HOME = setOf("tiffin", "curry", "rice", "bread")
    /** Eaten at other tables just as well. */ private val ANYWHERE = "chicken_fried_rice veg_fried_rice egg_fried_rice bread_white bread_wheat burger_bun naan".split(' ').toSet()
    private val ELSEWHERE = "clam_chowder ceviche miso_soup jam milk pasta_cooked tomato_pasta sausage taco_chicken cappuccino coffee_black".split(' ').toSet()
    /** Names of whole plates; once the parts are found they say no more. */ private val WHOLE = Regex("meals|thali|combo|platter")

    /** What the second look found beyond the first: other foods, not another name for one that is listed. */
    fun also(first: Result, second: Result?): List<Part> { val had = first.parts.map { it.food.food }; return second?.parts.orEmpty().filter { p -> val f = p.food.food; had.none { it.id == f.id || alike(it).any { a -> a == f.id } } && first.parts.none { o -> o.others.any { it.id == f.id } && KINDS.any { k -> k.has(f) && k.has(o.food.food) } } }.take(5) }

    /** Dishes that look much the same on a photo: colour, char and sauce differ, and sometimes only the taste. */
    fun alike(f: Food): List<String> = FAMILIES.filter { f.id in it }.flatten().filter { it != f.id }.distinct()
    private val FAMILIES = listOf(
        "tandoori_chicken chicken_kebab barbecue_chicken chicken_grilled chicken_65 chilli_chicken pepper_chicken dragon_chicken schezwan_chicken garlic_chicken chicken_manchurian chicken_fry_masala chicken_roast chicken_lollipop fried_chicken andhra_chilli_chicken",
        "chicken_curry butter_chicken chicken_tikka_masala chicken_kurma chettinad_chicken_curry andhra_chicken_curry kerala_chicken_curry mutton_kuzhambu mutton_roganjosh mutton_kurma",
        "mutton_chukka pepper_chicken mutton_roast mutton_chops mutton_liver_fry", "fish_fry fish_tawa fish_grilled fish_65 jilebi_fish_fry",
        "paneer_tikka paneer_65 chilli_paneer paneer_pakoda", "paneer_butter_masala paneer_tikka_masala kadai_paneer shahi_paneer matar_paneer paneer_kurma", "gobi_65 gobi_manchurian chilli_gobi mushroom_fry",
        "chicken_biryani mutton_biryani veg_biryani egg_biryani prawn_biryani fish_biryani", "veg_fried_rice chicken_fried_rice egg_fried_rice prawn_fried_rice schezwan_chicken_rice").map { it.split(' ') }

    /** What else it could be: look-alikes in the order the recogniser finds them likely, then other dishes of the same kind, then foods with a similar name. */
    fun others(f: Food, name: String, foods: Foods, seen: List<Food>): List<Food> { val kind = KINDS.firstOrNull { it.has(f) }; val same = alike(f)
        return (seen.filter { it.id in same } + same.mapNotNull { foods[it] } + seen.filter { if (kind != null) kind.has(it) else it.cat == f.cat }.take(3) + foods.maybe(name, 3) + foods.search(name, 3) + kind?.usual.orEmpty().mapNotNull { foods[it] }).filter { it.id != f.id }.distinctBy { it.id }.take(if (same.isEmpty()) 4 else 7) }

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
        Kind(Regex("(spicy |red |crispy |marinated |spiced |indian |dry )*chicken( pieces?| dish| legs?| drumsticks?| wings?)*"), Regex("\\bchicken\\b"), emptySet(), "chicken_fry_masala tandoori_chicken chicken_kebab barbecue_chicken chicken_grilled chicken_65 chilli_chicken pepper_chicken schezwan_chicken garlic_chicken chicken_manchurian chicken_roast chicken_lollipop fried_chicken chicken_curry butter_chicken chicken_tikka_masala".split(' ')),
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
