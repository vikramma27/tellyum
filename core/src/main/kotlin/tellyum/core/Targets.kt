package tellyum.core

import kotlin.math.roundToInt

/** Suggested goals from published formulas. Each step can be shown to the person. Nothing here is medical advice. */
object Targets {
    class Suggestion(val target: Target, val bmr: Int, val spend: Int, /** Percent added or taken away. */ val change: Int, val proteinPerKg: Double, val proteinKg: Double, val floor: Boolean)
    enum class Missing { AGE, HEIGHT, WEIGHT, ADULT }

    fun missing(p: Profile, kg: Double?, year: Int): List<Missing> = buildList {
        if (p.birthYear == null) add(Missing.AGE) else if (year - p.birthYear < 18) add(Missing.ADULT)
        if (p.heightCm == null) add(Missing.HEIGHT); if (kg == null) add(Missing.WEIGHT)
    }

    /** Mifflin-St Jeor (1990). Without a stated sex, the middle of the two constants. */
    fun bmr(kg: Double, cm: Double, age: Int, sex: Sex) = 10 * kg + 6.25 * cm - 5 * age + when (sex) { Sex.MALE -> 5; Sex.FEMALE -> -161; Sex.AVERAGE -> -78 }

    fun suggest(p: Profile, kg: Double?, year: Int, day: Int): Suggestion? {
        if (missing(p, kg, year).isNotEmpty()) return null
        val w = kg!!; val cm = p.heightCm!!; val base = bmr(w, cm, year - p.birthYear!!, p.sex); val spend = base * p.moves.factor
        val thin = w / (cm / 100 * cm / 100) < 18.5
        // Gentle on purpose: at most 15 % less, never more than 500 kcal, never under the resting need, and nobody who is underweight is told to eat less.
        val change = when (p.goal) { Goal.LOSE -> if (thin) 0 else -15; Goal.GAIN -> 10; Goal.FITNESS -> 5; else -> 0 }
        val wanted = maxOf(spend * (1 + change / 100.0), spend - 500); val kcal = maxOf(wanted, base, 1200.0)
        // Protein follows a weight in the healthy range, not surplus weight.
        val pkg = minOf(w, 25 * cm / 100 * cm / 100); val per = when (p.goal) { Goal.LOSE -> 1.2; Goal.GAIN -> 1.4; Goal.FITNESS -> 1.6; else -> 0.83 }
        val protein = pkg * per; val fat = kcal * 0.28 / 9; val carbs = (kcal - protein * 4 - fat * 9) / 4
        fun r(x: Double, s: Int) = (x / s).roundToInt() * s
        val t = Target(day, r(kcal, 10), protein.roundToInt(), r(carbs, 5), fat.roundToInt(), maxOf(25, (kcal * 14 / 1000).roundToInt()), r((w * 35).coerceIn(1500.0, 3500.0), 50))
        return Suggestion(t, base.roundToInt(), spend.roundToInt(), change, per, pkg, kcal > wanted + 1)
    }

    /** A number somebody typed that nobody should follow without a doctor: under 1,200 kcal, or under what the body needs lying still. */
    fun low(kcal: Int?, p: Profile, kg: Double?, year: Int): Boolean = kcal != null && kcal >= 800 && (kcal < 1200 || kg != null && p.heightCm != null && p.birthYear != null && kcal < bmr(kg, p.heightCm, year - p.birthYear, p.sex) - 5)

    /** Net energy: above what sitting still would have used. MET values follow the 2011 Compendium of Physical Activities, rounded. */
    val METS = mapOf("walk" to listOf(2.8, 3.5, 4.5), "run" to listOf(7.0, 9.0, 11.0), "cycle" to listOf(4.0, 7.0, 10.0), "gym" to listOf(3.5, 5.0, 6.0), "bodyweight" to listOf(2.8, 3.8, 8.0), "yoga" to listOf(2.5, 3.0, 4.0), "sport" to listOf(4.0, 6.0, 8.0), "swim" to listOf(5.0, 6.0, 9.5), "house" to listOf(2.3, 3.3, 4.0), "dance" to listOf(3.0, 5.0, 7.0), "other" to listOf(2.5, 4.0, 6.0))
    fun burn(kind: String, minutes: Int, effort: Int, kg: Double?): Int? = kg?.let { ((METS[kind] ?: METS.getValue("other"))[effort.coerceIn(1, 3) - 1] - 1).times(it * minutes / 60).roundToInt() }
}
