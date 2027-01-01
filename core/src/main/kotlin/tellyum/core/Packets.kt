package tellyum.core

import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Steps of an amount under two buttons: a half, one, two, three. Whoever had half an egg on the list and ate two gets there with two touches. */
object Stepper {
    fun up(a: Double, unit: String): Double = if (unit in WEIGHED) (Math.floor(a / 10 + 1e-6) + 1) * 10 else when { a < .25 - EPS -> .25; a < .5 - EPS -> .5; a < 1 - EPS -> 1.0; unit in SHARED && a < 3 - EPS -> (Math.floor(a * 2 + EPS) + 1) / 2; else -> Math.floor(a + EPS) + 1 }
    /** Never down to nothing; for that there is the bin. */
    fun down(a: Double, unit: String): Double = if (unit in WEIGHED) maxOf(minOf(a, 5.0), (Math.ceil(a / 10 - 1e-6) - 1) * 10) else when { a <= .25 + EPS -> a; a <= .5 + EPS -> .25; a <= 1 + EPS -> .5; unit in SHARED && a <= 3 + EPS -> (Math.ceil(a * 2 - EPS) - 1) / 2; else -> Math.ceil(a - EPS) - 1 }
    private const val EPS = 1e-6; private val WEIGHED = setOf("g", "ml"); /** One and a half is an everyday amount of these. */ private val SHARED = setOf("cup", "bowl", "katori", "plate", "ladle", "glass", "tumbler", "packet", "serving", "handful")
}

/** Food in packets: what the public list Open Food Facts says about a number, checked, and turned into something one can eat three pieces of. */
object Packets {
    /** [n]: per 100 g. [grams]: the whole packet. [pieces]: how many are in it. [piece], [serving]: grams. Whatever the list does not say is null. */
    data class Found(val code: String, val name: String, val brand: String, val photo: String?, val n: Values, val grams: Double?, val pieces: Int?, val piece: Double?, val serving: Double?, val drink: Boolean, val look: String, val allergens: List<String>, val traces: List<String> = emptyList())

    const val FIELDS = "code,product_name,product_name_en,brands,quantity,product_quantity,product_quantity_unit,serving_size,serving_quantity,nutriments,image_front_url,categories_tags,allergens_tags,traces_tags"
    /** The last figure of a barcode proves the others. */
    fun valid(code: String): Boolean = code.length in setOf(8, 12, 13, 14) && code.all { it in '0'..'9' } && code.any { it != '0' } && code.reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10 == 0
    /** A twelve-figure number is the same number with a nought before it. */
    fun same(a: String?, b: String?) = a != null && b != null && a.trimStart('0') == b.trimStart('0') && b.any { it != '0' }

    /** Null: the list does not know this number, or says nothing useful about it. Everybody can write in that list, so nothing in it is taken on trust. */
    fun read(raw: String, code: String): Found? = runCatching {
        val o = json.parseToJsonElement(raw).jsonObject; val p = o["product"] as? JsonObject ?: return null; fun t(k: String) = (p[k] as? JsonPrimitive)?.contentOrNull?.filter { !it.isISOControl() }?.trim().orEmpty()
        fun d(k: String) = (p[k] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
        if (!same(t("code").ifEmpty { (o["code"] as? JsonPrimitive)?.contentOrNull }, code)) return null
        val name = t("product_name").ifEmpty { t("product_name_en") }.take(80); val brand = t("brands").substringBefore(',').trim().take(60); if (name.isEmpty() && brand.isEmpty()) return null
        fun tags(k: String) = (p[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        val cats = tags("categories_tags").joinToString(" ")
        val q = weigh(t("quantity")); val unit = t("product_quantity_unit").lowercase(); val grams = (d("product_quantity")?.takeIf { unit == "g" || unit == "ml" || unit.isEmpty() && q.first != null } ?: q.first)?.takeIf { it in 1.0..20_000.0 }
        val s = t("serving_size"); val (sg, sn) = weigh(s); val serving = (d("serving_quantity") ?: sg)?.takeIf { it in 1.0..2000.0 && (grams == null || it <= grams * 1.05) }
        val piece = if (sn != null && sg != null && sn > 0) sg / sn else null; val pieces = q.second?.takeIf { it in 2..200 } ?: if (piece != null && grams != null) (grams / piece).roundToInt().takeIf { it in 2..200 } else null
        Found(code, name.ifEmpty { brand }, if (name.isEmpty()) "" else brand, t("image_front_url").takeIf { it.startsWith("https://images.openfoodfacts.org/") }, values(p["nutriments"] as? JsonObject), grams, pieces, piece ?: if (pieces != null && grams != null) grams / pieces else null, serving,
            /* Coffee powder is sold in grams and is no glass. */ DRINKS.containsMatchIn(cats) && !Regex("\\d\\s*(kg|g|gms?|grams?)\\b").containsMatchIn(t("quantity").lowercase()), LOOKS.firstOrNull { it.first.containsMatchIn(cats) }?.second ?: "biscuit", tags("allergens_tags").mapNotNull { ALLERGENS[it.removePrefix("en:")] }.distinct(), tags("traces_tags").mapNotNull { ALLERGENS[it.removePrefix("en:")] }.distinct()) }.getOrNull()

    /** Energy is written down in two units and follows from the rest: of two that contradict each other, the one that fits counts, and one that fits nothing is left out. */
    private fun values(o: JsonObject?): Values { fun v(k: String) = (o?.get(k + "_100g") as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        fun g(k: String) = v(k)?.takeIf { it <= 100 }
        val p = g("proteins"); val c = g("carbohydrates"); val f = g("fat"); val fibre = g("fiber"); val sum = if (p != null && c != null && f != null) p * 4 + c * 4 + f * 9 + (fibre ?: 0.0) * 2 else null
        val said = listOfNotNull(v("energy-kcal"), v("energy-kj")?.div(4.184), v("energy")?.div(4.184)).filter { it <= 902 }; val k = if (sum == null) said.firstOrNull() else said.minByOrNull { abs(it - sum) }?.takeIf { abs(it - sum) <= maxOf(30.0, sum * .25) }
        val all = listOf(k, p, c, f, fibre, g("sugars")?.takeIf { c == null || it <= c + 1 }, g("saturated-fat")?.takeIf { f == null || it <= f + 1 }, v("sodium")?.times(1000)?.takeIf { it <= 40_000 }); return if (Nutrition.plausible(all)) all else List(8) { null } }

    /** "10 x 12 g": 120 grams in ten pieces. "4 biscuits (30 g)": 30 grams, four pieces. "1.5 L": 1500. */
    fun weigh(s: String): Pair<Double?, Int?> { val t = s.lowercase().replace(',', '.').replace('×', 'x').replace('*', 'x'); val many = MANY.find(t); val n = COUNT.find(t)?.groupValues?.get(1)?.toIntOrNull()
        fun g(x: String, u: String) = x.toDoubleOrNull()?.let { it * when (u) { "kg", "l", "lt", "ltr", "litre", "liter" -> 1000.0; "cl" -> 10.0; "oz" -> 28.35; else -> 1.0 } }
        if (many != null) { val k = many.groupValues[1].toIntOrNull(); val one = g(many.groupValues[2], many.groupValues[3]); if (k != null && one != null && k in 1..200) return one * k to k }
        val m = WEIGHT.findAll(t).lastOrNull(); return m?.let { g(it.groupValues[1], it.groupValues[2]) } to n }
    private const val UNIT = "(kg|g|gm|gms|gram|grams|grm|ml|cl|l|lt|ltr|litre|liter|oz)\\b"
    private val WEIGHT = Regex("(\\d+(?:\\.\\d+)?)\\s*$UNIT"); private val MANY = Regex("(\\d{1,3})\\s*(?:[a-z]+\\s*)?x\\s*(\\d+(?:\\.\\d+)?)\\s*$UNIT")
    private val COUNT = Regex("(\\d{1,3})\\s*(?:u\\s*)?(?:n\\b|nos?\\b|pcs?\\b|pieces?|biscuits?|cookies?|crackers?|rusks?|bars?|cand(?:y|ies)|toffees?|chocolates?|squares?|slices?|wafers?|sticks?|cakes?|eggs?|idlis?|tablets?|units?\\b)")
    private val DRINKS = Regex("en:(beverages|sodas|carbonated-drinks|juices|fruit-juices|waters|milks|non-alcoholic-beverages|sweetened-beverages|iced-teas|energy-drinks|buttermilks|flavoured-milks|dairy-drinks|plant-based-milks|fruit-based-beverages)\\b")
    private val LOOKS = listOf(Regex("noodles|pasta") to "noodles", Regex("biscuits|cookies|crackers|cakes|rusks") to "biscuit", Regex("chips|crisps|namkeen|salty-snacks|puffed") to "snack_fried", Regex("chocolate|cand|sweets|confectioner") to "sweet_square", Regex("breads") to "bread", Regex("cheese|butters") to "cheese", Regex("yogurt|curds") to "curd", Regex("milks") to "milk", Regex("juices|fruit-based-bev") to "juice", Regex("sodas|carbonated|en:beverages") to "soda", Regex("nuts") to "nuts")
    private val ALLERGENS = mapOf("milk" to "milk", "gluten" to "gluten", "eggs" to "egg", "peanuts" to "peanut", "nuts" to "nuts", "fish" to "fish", "crustaceans" to "shellfish", "molluscs" to "shellfish", "soybeans" to "soy", "sesame-seeds" to "sesame", "mustard" to "mustard")

    fun food(id: String, f: Found, look: String?): Food = shape(Food(id, f.name, cat = if (f.drink) "drink" else "own", look = look ?: f.look, allergens = f.allergens, traces = f.traces - f.allergens.toSet(), n = f.n, units = listOfNotNull(f.serving?.let { Portion("serving", it) }, f.piece?.let { Portion("piece", it) }), src = "off"), f.grams, f.pieces)

    fun weight(f: Food) = f.units.firstOrNull { it.name == "packet" }?.value
    fun pieces(f: Food): Int? { val w = weight(f) ?: return null; val one = f.units.firstOrNull { it.name == "piece" }?.value ?: return null; return (w / one).roundToInt().coerceAtLeast(1) }
    /** The person corrects it. An emptied count means that it is not counted at all. */
    fun correct(f: Food, grams: Double?, pieces: Int?) = shape(if (pieces == null && pieces(f) != null) f.copy(units = f.units.filter { it.name != "piece" }) else f, grams, pieces)
    /** Says how much a packet holds and in how many pieces. What is logged first is one piece, else a serving, else a small helping: never the packet. */
    fun shape(f: Food, grams: Double?, pieces: Int?): Food { val had = f.units.associate { it.name to it.value }; val one = if (grams != null && pieces != null && pieces > 0) grams / pieces else had["piece"]
        val serving = had["serving"]?.takeIf { grams == null || it < grams * .6 }; val drink = f.cat == "drink"
        val units = listOfNotNull(one?.let { Portion("piece", it) }, serving?.let { Portion("serving", it) }, if (drink) Portion("glass", 250.0) else null, grams?.let { Portion("packet", it) })
        return f.copy(units = units, def = when { one != null -> Portion("piece", 1.0); /* A "serving" of half a hundred grams in a packet of unknown weight is mostly the packet. */ serving != null && (grams != null || serving <= 45 || drink) -> Portion("serving", 1.0); drink -> Portion("ml", if (grams != null) minOf(200.0, grams) else 200.0); grams != null -> Portion("g", (minOf(30.0, grams / 2) / 5).roundToInt().coerceAtLeast(1) * 5.0); else -> Portion("g", 30.0) }) }
}
