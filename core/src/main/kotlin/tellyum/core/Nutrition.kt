package tellyum.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** The eight values the app follows, in the order in which every food lists them, per 100 g. */
enum class Nutrient(val unit: String) { KCAL("kcal"), PROTEIN("g"), CARBS("g"), FAT("g"), FIBRE("g"), SUGAR("g"), SATFAT("g"), SODIUM("mg") }

/** Eight values; null means that the source does not say. It is never the same as zero. */
typealias Values = List<Double?>
val Values.kcal get() = this[0]
operator fun Values.get(n: Nutrient) = this[n.ordinal]

/** A sum that remembers which values were unknown somewhere in it. Such a sum is "at least" so much. */
@Serializable data class Total(val sums: List<Double> = List(8) { 0.0 }, val gaps: List<Boolean> = List(8) { false }) {
    operator fun get(n: Nutrient) = sums[n.ordinal]
    fun atLeast(n: Nutrient) = gaps[n.ordinal]
    operator fun plus(o: Total) = Total(sums.zip(o.sums) { a, b -> a + b }, gaps.zip(o.gaps) { a, b -> a || b })
    operator fun div(d: Double) = Total(sums.map { it / d }, gaps)
    operator fun times(d: Double) = Total(sums.map { it * d }, gaps)
}

object Nutrition {
    const val MAX_GRAMS = 5000.0
    const val CUP_ML = 200.0

    /** What [grams] of a food with [per100] contain. */
    fun of(per100: Values, grams: Double): Total {
        require(per100.size == 8) { "eight values expected" }; require(grams.isFinite() && grams >= 0) { "amount" }
        return Total(per100.map { (it ?: 0.0) * grams / 100 }, per100.map { it == null && grams > 0 })
    }
    fun of(items: List<MealItem>) = items.fold(Total()) { a, i -> a + of(i.per100, i.grams) }

    /** Grams of an amount in a unit, or null when nobody knows how much this unit of this food weighs. */
    fun grams(food: Food, amount: Double, unit: String): Double? {
        if (!amount.isFinite() || amount <= 0) return null
        val g = when (unit) {
            "g" -> amount; "kg" -> amount * 1000
            "ml" -> amount * (food.gramsOf("cup")?.div(CUP_ML) ?: if (food.cat == "drink" || food.cat == "dairy") 1.0 else return null)
            "l" -> return grams(food, amount * 1000, "ml")
            else -> amount * (food.gramsOf(unit) ?: kin(food, unit) ?: return null)
        }
        return g.takeIf { it <= MAX_GRAMS }
    }

    /** A spoon follows from a cup of the same food, and a pinch from a spoon: 1 tbsp = 15 ml, 1 tsp = 5 ml, a pinch = 1/16 tsp. */
    private fun kin(f: Food, unit: String): Double? { val spoon = f.gramsOf("tsp") ?: f.gramsOf("tbsp")?.div(3) ?: f.gramsOf("cup")?.div(CUP_ML / 5)
        return when (unit) { "tsp" -> spoon; "tbsp" -> spoon?.times(3); "pinch" -> spoon?.div(16); "cup" -> f.gramsOf("tbsp")?.times(CUP_ML / 15); "handful" -> f.gramsOf("cup")?.div(4).takeIf { f.cat in setOf("nut", "snack", "grain", "legume", "vegetable", "fruit") }; "leaf" -> f.gramsOf("piece"); "piece" -> f.gramsOf("leaf") ?: f.gramsOf("medium"); "medium" -> f.gramsOf("piece"); "glass" -> f.gramsOf("cup")?.times(250 / CUP_ML).takeIf { f.cat == "drink" || f.cat == "dairy" }; "tumbler" -> f.gramsOf("cup")?.times(.75).takeIf { f.cat == "drink" || f.cat == "dairy" }; else -> null } }

    /** Values per 100 g of a cooked dish. [yieldGrams] is the weight after cooking. A value missing in a noticeable ingredient is missing in the dish. */
    fun recipe(parts: List<Pair<Food, Double>>, yieldGrams: Double): Values {
        require(yieldGrams > 0); val raw = parts.sumOf { it.second }
        return List(8) { i -> if (parts.any { (f, g) -> f.n[i] == null && g > raw * 0.02 }) null else parts.sumOf { (f, g) -> (f.n[i] ?: 0.0) * g / 100 } * 100 / yieldGrams }
    }

    /** True if the energy and the three energy carriers of a label fit together. Fibre and alcohol explain small differences. */
    fun plausible(v: Values): Boolean {
        val k = v[0] ?: return true; if (v.any { it != null && (it < 0 || !it.isFinite()) } || k > 902) return false
        val p = v[1] ?: return true; val c = v[2] ?: return true; val f = v[3] ?: return true
        if (p + c + f > 101) return false
        return abs(p * 4 + c * 4 + f * 9 - k) <= maxOf(25.0, k * 0.25)
    }
}
