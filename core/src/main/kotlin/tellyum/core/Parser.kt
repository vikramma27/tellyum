package tellyum.core

/** What a sentence asks for. The app shows it and does nothing by itself. */
sealed interface Act {
    data class Eat(val items: List<Found>, val meal: MealType?, val daysAgo: Int, /** Words nobody understood. */ val rest: List<String>) : Act
    data class Drink(val ml: Int, val daysAgo: Int) : Act
    data class Move(val kind: String, val minutes: Int?, val km: Double?, val daysAgo: Int) : Act
    data class Weigh(val kg: Double) : Act
    /** How much of something so far; [left]: how much is still open. */
    data class Ask(val nutrient: Nutrient?, val span: Span, val left: Boolean) : Act
    data class AskFood(val item: Found, val nutrient: Nutrient?) : Act
    data class Again(val meal: MealType?, val daysAgo: Int) : Act
    data class OpenMeal(val meal: MealType?) : Act
    data class Like(val food: Food, val likes: Boolean) : Act
    data object Yes : Act
    data object No : Act
    /** Not for written rules: a question or a talk for the model. */
    data class Open(val text: String) : Act
}
enum class Span { TODAY, YESTERDAY, WEEK, MONTH }
/** A food with an amount. [guessed]: nobody gave an amount, the usual one was taken. */
data class Found(val food: Food, val amount: Double, val unit: String, val grams: Double, val guessed: Boolean, val sure: Double) {
    fun item() = MealItem(foodId = food.id, name = food.en, ta = food.ta, amount = amount, unit = unit, grams = grams, per100 = food.n, source = food.src, conf = food.conf, look = food.look, sure = sure)
}

/** Understands ordinary sentences about food without any model, in well under a millisecond. */
class Parser(private val foods: Foods, /** A person's usual amount of a food, once approved. */ private val usual: (String) -> Portion? = { null }, private val glassMl: Int = 250, /** A bare number for the weight means pounds. */ private val pounds: Boolean = false) {
    private sealed interface T; private class Num(val v: Double) : T; private class Uni(val u: String) : T; private class Fo(val f: Food, val sure: Double) : T; private data object Sep : T; private class Wo(val w: String) : T; private data object Aqua : T

    private fun ago(w: List<String>) = when { w.any { it in Words.BEFORE_YESTERDAY } || w.windowed(3).any { it == listOf("day", "before", "yesterday") } -> 2; w.any { it in Words.YESTERDAY } -> 1; else -> 0 }
    /** How many days ago the sentence speaks of, whatever else is in it. */
    fun daysAgo(text: String) = ago(Words.split(text.take(600)))

    fun read(text: String): List<Act> {
        val clean = Foods.norm(text); if (clean in Words.YES) return listOf(Act.Yes); if (clean in Words.NO) return listOf(Act.No)
        val w = Words.split(text.take(600)); if (w.isEmpty()) return listOf(Act.Open(text)); val set = w.toSet()
        val ago = ago(w); val meal = mealOf(w); val asks = "?" in set || w[0] in Words.ASK || w.any { it in ASKING }
        val nutrient = w.firstNotNullOfOrNull { Words.PROTEINISH[it] }

        if (!asks && w.any { it in Words.REPEAT } && (ago == 1 || meal != null || "last" in set)) return listOf(Act.Again(meal, if (ago == 0 && set.none { it in Words.TODAY }) 1 else ago))
        likes(w)?.let { return listOf(it) }
        if (!asks && w.any { it in Words.WEIGH }) { val i = w.indexOfFirst { Words.number(it)?.let { n -> n in 20.0..700.0 } == true }; if (i >= 0) { val n = Words.number(w[i])!!; val u = w.getOrNull(i + 1); val lb = u in setOf("lb", "lbs", "pound", "pounds") || pounds && u !in setOf("kg", "kgs", "kilo", "kilos", "kilogram", "kilograms", "கிலோ"); val kg = if (lb) n * 0.45359237 else n; if (kg in 20.0..350.0) return listOf(Act.Weigh(kg)) } }

        val t = tokens(w); val found = t.filterIsInstance<Fo>().filter { !(it.f.id == "sugar" && nutrient == Nutrient.SUGAR) && !(it.f.id == "salt" && nutrient == Nutrient.SODIUM) }
        if (asks) {
            val span = when { "week" in set || "weekly" in set || "வாரம்" in set || "vaaram" in set -> Span.WEEK; "month" in set || "monthly" in set || "மாதம்" in set || "maadham" in set -> Span.MONTH; ago == 1 -> Span.YESTERDAY; else -> Span.TODAY }
            val idea = w.any { it in IDEAS } && nutrient == null
            if (found.isNotEmpty() && nutrient != null) return found(t).take(1).map { Act.AskFood(it, nutrient) }
            if (found.isEmpty() && !idea && (nutrient != null || "summary" in set || "eaten" in set)) return listOf(Act.Ask(nutrient, span, set.any { it in LEFT }))
            return listOf(Act.Open(text))
        }
        if ("summary" in set || "report" in set) return listOf(Act.Ask(null, when { "month" in set || "monthly" in set -> Span.MONTH; "week" in set || "weekly" in set -> Span.WEEK; ago == 1 -> Span.YESTERDAY; else -> Span.TODAY }, false))
        // "I did not eat the vada" must never become an entry.
        if (w.any { it in Words.NOT }) return listOf(Act.Open(text))

        val out = ArrayList<Act>()
        move(w, ago)?.let { out += it }
        val items = found(if (out.isEmpty()) t else t.filterNot { it is Num && t.getOrNull(t.indexOf(it) + 1).let { n -> n is Wo && (n.w in Words.MINUTES || n.w in Words.HOURS || n.w in Words.KM) } })
        water(t)?.let { out += Act.Drink(it, ago) }
        if (items.isNotEmpty()) out += Act.Eat(items, meal, ago, t.filterIsInstance<Wo>().map { it.w }.filter { it !in Words.STOP && it !in Words.MOVES && it !in Words.MINUTES && it !in Words.HOURS && it !in Words.KM && it !in Words.TODAY && it !in Words.YESTERDAY && it !in Words.BEFORE_YESTERDAY && !(ago == 2 && it == "day") && it !in Words.MEALS && it !in Words.WITHOUT && it !in Words.JOIN && it.length > 1 })
        if (out.isEmpty() && (("log" in set || "add" in set) && meal != null)) return listOf(Act.OpenMeal(meal))
        return out.ifEmpty { listOf(Act.Open(text)) }
    }

    private fun mealOf(w: List<String>): MealType? { val i = w.indexOfFirst { it in Words.MEALS }; if (i < 0) return null; val m = Words.MEALS.getValue(w[i]); return if (w[i] == "morning" && w.getOrNull(i + 1)?.startsWith("snack") == true) MealType.MORNING_SNACK else m }

    private fun likes(w: List<String>): Act.Like? {
        val s = w.joinToString(" "); val no = HATE.any { it in " $s " }; val yes = !no && LOVE.any { it in " $s " }; if (!no && !yes) return null
        return tokens(w).filterIsInstance<Fo>().firstOrNull()?.let { Act.Like(it.f, yes) }
    }

    private fun tokens(w: List<String>): List<T> {
        val out = ArrayList<T>(); var i = 0
        outer@ while (i < w.size) {
            val x = w[i]
            if (x == "," || x == "+" || x == "&" || x in Words.JOIN) {
                // "two and a half": a number, not two foods
                val a = out.lastOrNull(); if (x == "and" && a is Num) { val j = if (w.getOrNull(i + 1) == "a") i + 2 else i + 1; val h = w.getOrNull(j)?.let { Words.number(it) }; if (h != null && h < 1) { out[out.lastIndex] = Num(a.v + h); i = j + 1; continue } }
                out += Sep; i++; continue
            }
            if (x == "?") { i++; continue }
            if (x in Words.WITHOUT) { i++; for (n in minOf(foods.longest, w.size - i) downTo 1) if (foods.exact(w.subList(i, i + n).joinToString(" ")) != null) { i += n; continue@outer }; continue }
            // Tamil puts it behind: "sugar illama coffee"
            for (n in minOf(foods.longest, w.size - i) downTo 1) {
                val words = w.subList(i, i + n); if (words.any { it == "," || it == "?" || it == "+" }) continue
                if (n == 1 && (x in Words.WATER || Words.stems(x).any { it in Words.WATER })) { out += Aqua; i++; continue@outer }
                if (n == 1 && (Words.number(x) != null || x in Words.UNITS || x in Words.STOP || x in Words.MEALS)) break
                val f = foods.exact(words.joinToString(" ")) ?: continue
                if (w.getOrNull(i + n) in Words.WITHOUT) { i += n + 1; continue@outer }
                out += Fo(f, 0.95); i += n; continue@outer
            }
            val n = Words.number(x)
            if (n != null) { val a = out.lastOrNull(); val next = w.getOrNull(i + 1)?.let { Words.number(it) }
                if (next != null && next < 1 && n >= 1) { out += Num(n + next); i += 2; continue } // "2 1/2", "2 half"
                if (a is Num && n == 100.0 && a.v < 10) { out[out.lastIndex] = Num(a.v * 100); i++; continue }
                if (x.length > 0) { out += Num(n); i++; continue } }
            Words.UNITS[x]?.let { out += Uni(it); i++; continue@outer }
            if (x == "a" || x == "an") { if (w.getOrNull(i + 1)?.let { Words.number(it) } == null) out += Num(1.0); i++; continue }
            if (x !in Words.STOP && x !in Words.MEALS && x !in Words.MOVES && x !in Words.MINUTES && x !in Words.HOURS && x !in Words.TODAY && x !in Words.YESTERDAY && x !in Words.ASK && x !in Words.PROTEINISH) {
                if (i + 1 < w.size) foods.near(x + " " + w[i + 1])?.let { out += Fo(it, 0.7); i += 2; continue@outer }
                foods.near(x)?.let { out += Fo(it, 0.7); i++; continue@outer }
            }
            out += Wo(x); i++
        }
        return out
    }

    /** Gives every food its amount. People write "3 idli" and "idli 3"; the first sign of a number tells which. */
    private fun found(t: List<T>): List<Found> {
        val foodAt = t.indices.filter { t[it] is Fo }; if (foodAt.isEmpty()) return emptyList()
        val firstNum = t.indexOfFirst { it is Num || it is Uni }; val before = firstNum in 0 until foodAt[0]
        val out = ArrayList<Found>()
        foodAt.forEachIndexed { k, at ->
            val from = if (k == 0) 0 else foodAt[k - 1] + 1; val to = if (k == foodAt.lastIndex) t.size else foodAt[k + 1]
            val left = t.subList(from, at).let { l -> val a = l.indexOfLast { it is Aqua }; if (a >= 0) l.drop(a + 1) else l }; val right = t.subList(at + 1, to).takeWhile { it !is Aqua }
            val sepLeft = left.indexOfLast { it is Sep }; val sepRight = right.indexOfFirst { it is Sep }
            val own = if (before) left.drop(sepLeft + 1) + (if (sepRight >= 0 || k == foodAt.lastIndex) right.take(if (sepRight >= 0) sepRight else right.size).takeIf { left.drop(sepLeft + 1).none { it is Num } } ?: emptyList() else emptyList()) else right.take(if (sepRight >= 0) sepRight else right.size)
            val f = t[at] as Fo; make(f.f, own.filterIsInstance<Num>().firstOrNull()?.v, own.filterIsInstance<Uni>().firstOrNull()?.u, f.sure)?.let { n -> val same = out.indexOfFirst { it.food.id == n.food.id && it.unit == n.unit && !n.guessed && !it.guessed }; if (same >= 0) out[same] = out[same].copy(amount = out[same].amount + n.amount, grams = out[same].grams + n.grams) else if (out.none { it.food.id == n.food.id && n.guessed }) out += n }
        }
        return out
    }

    fun make(f: Food, n: Double?, unit: String?, sure: Double): Found? {
        val habit = usual(f.id)
        if (n == null && unit == null) { for (p in listOfNotNull(habit, f.def)) Nutrition.grams(f, p.value, p.name)?.let { return Found(f, p.value, p.name, it, true, sure) }; return Found(f, 100.0, "g", 100.0, true, sure) }
        val u = unit ?: when { f.def.name != "g" && f.def.name != "ml" -> f.def.name; f.units.isNotEmpty() -> f.units[0].name; else -> "g" }
        // "200 rice" means grams, not two hundred cups.
        val real = if (unit == null && n != null && n >= 30) "g" else u
        val a = n ?: 1.0
        Nutrition.grams(f, a, real)?.let { return Found(f, a, real, it, n == null && unit == null, sure) }
        // This unit says nothing about this food ("a slice of sambar"): take the usual unit and say so.
        val g = Nutrition.grams(f, a, f.def.name) ?: return null; return Found(f, a, f.def.name, g, true, minOf(sure, 0.5))
    }

    private fun water(t: List<T>): Int? {
        var sum = 0.0; var any = false
        t.forEachIndexed { i, x -> if (x is Aqua) { any = true
            val l = t.subList(0, i).takeLastWhile { it !is Fo && it !is Aqua && it !is Sep }; val r = t.drop(i + 1).takeWhile { it !is Fo && it !is Aqua && it !is Sep }; val side = if (l.any { it is Num || it is Uni }) l else r
            val n = side.filterIsInstance<Num>().firstOrNull()?.v; val u = side.filterIsInstance<Uni>().firstOrNull()?.u
            sum += when (u) { "ml" -> n ?: 0.0; "l", "kg" -> (n ?: 1.0) * 1000; "cup" -> (n ?: 1.0) * 200; "tumbler" -> (n ?: 1.0) * 200; null -> if (n != null && n >= 50) n else (n ?: 1.0) * glassMl; else -> (n ?: 1.0) * glassMl } } }
        return sum.toInt().takeIf { any && it in 1..10000 }
    }

    private fun move(w: List<String>, ago: Int): Act.Move? {
        val kind = w.firstNotNullOfOrNull { Words.MOVES[it] } ?: return null; var min: Double? = null; var km: Double? = null
        w.forEachIndexed { i, x -> val n = w.getOrNull(i - 1)?.let { Words.number(it) }
            when (x) { in Words.MINUTES -> if (n != null) min = (min ?: 0.0) + n; in Words.HOURS -> { val h = n ?: if (w.getOrNull(i - 1) in setOf("an", "a")) (if (w.getOrNull(i - 2)?.let { Words.number(it) } == 0.5) 0.5 else 1.0) else null; if (h != null) min = (min ?: 0.0) + h * 60 }; in Words.KM -> km = n } }
        if (min == null && km == null && "for" !in w && w.size > 6) return null
        return Act.Move(kind, min?.toInt()?.takeIf { it in 1..1440 }, km?.takeIf { it > 0 && it < 400 }, ago)
    }

    private companion object {
        val ASKING = setOf("evlo", "evvalavu", "எவ்வளவு", "எவ்ளோ", "என்ன", "enna", "suggest"); val LEFT = setOf("left", "remaining", "remain", "still", "balance", "மீதி", "meethi", "baaki", "பாக்கி"); val IDEAS = setOf("should", "suggest", "cook", "make", "recipe", "idea", "ideas", "samaikka")
        val HATE = listOf(" do not like ", " dont like ", " don t like ", " hate ", " dislike ", " pidikkathu ", " pidikadhu ", " பிடிக்காது ", " allergic to "); val LOVE = listOf(" i like ", " i love ", " pidikkum ", " பிடிக்கும் ", " my favourite ", " my favorite ")
    }
}
