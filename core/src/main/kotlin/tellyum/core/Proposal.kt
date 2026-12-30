package tellyum.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What the model may answer. Everything else is thrown away. */
@Serializable data class Proposal(val intent: String, @SerialName("meal_type") val mealType: String? = null, val items: List<Item> = emptyList(), @SerialName("clarification_question") val question: String? = null, val reply: String? = null, val water_ml: Double? = null, val minutes: Double? = null, val activity: String? = null) {
    @Serializable data class Item(@SerialName("food_name") val name: String, val quantity: Double? = null, val unit: String? = null, @SerialName("estimated_grams") val grams: Double? = null, val confidence: Double? = null)
}

/** The gate between a model and the diary. A model can only suggest; what passes here is still shown to the person first. */
class Gate(private val foods: Foods, private val parser: Parser) {
    class Unknown(val name: String, val amount: Double?, val unit: String?, val grams: Double?)
    class Result(val acts: List<Act>, val unknown: List<Unknown>, val question: String?, val reply: String?)

    /** What a sentence really holds. A small model likes to add foods and amounts nobody mentioned. */
    private inner class Said(text: String) {
        // "I skipped the vada, but had a dosa": only the second half was eaten.
        val parts = text.take(600).split(Regex("[,;!?\\n]|\\.(?!\\d)|\\b(?:but|instead)\\b|ஆனால்")).filter { c -> Words.split(c).none { it in Words.NOT } }
        val words = parts.flatMap(Words::split).toSet(); val foods = parts.flatMap { c -> parser.read(c).filterIsInstance<Act.Eat>().flatMap { it.items } }.map { it.food.id }.toSet()
        val numbers = words.mapNotNull(Words::number).toSet(); val units = words.mapNotNull { Words.UNITS[it] }.toSet()
        fun names(name: String) = Words.split(name).filter { it.length > 2 && !filler(it) }.any { n -> n in words || words.any { w -> w.length > 3 && !filler(w) && (w.startsWith(n) || n.startsWith(w)) } }
    }
    private fun filler(w: String) = w in Words.STOP || w in Words.MEALS || w in Words.UNITS || Words.number(w) != null

    /** True: small talk or a question. Then the model may only talk, and nothing can turn into a meal. */
    fun talks(text: String): Boolean {
        val w = Words.split(text.take(600)); if (w.isEmpty()) return true; if (w.any { it == "log" || it == "add" }) return false
        if ("?" in w || w[0] in Words.ASK) return true; val s = Said(Parser.NO_FOOD.replace(text, " "))
        return s.foods.isEmpty() && s.numbers.isEmpty() && s.units.isEmpty() && w.none { it in EATEN || it in Words.WATER || it in Words.MOVES }
    }

    /** Leaves out sentences with calories or grams that the model was not given. */
    private fun honest(s: String?, given: String): String? { if (s == null) return null; val known = Words.split(given).mapNotNull(Words::number).toSet()
        return s.split(Regex("(?<=[.!?])\\s+|\\n")).filter { x -> !FIGURE.containsMatchIn(x) || Words.split(x).mapNotNull { it.toDoubleOrNull() }.all { it in known } }.joinToString(" ").trim().ifEmpty { null } }

    /** Null: not usable. Nothing of it is kept then. [said]: the person's own words; [given]: the figures the model was told. */
    fun check(raw: String, photo: Boolean = false, said: String? = null, given: String? = null): Result? {
        val body = raw.substringAfterLast("</think>").let { s -> val a = s.indexOf('{'); val b = s.lastIndexOf('}'); if (a < 0 || b <= a) return null else s.substring(a, b + 1) }; if (body.length > 8000) return null
        val p = runCatching { json.decodeFromString<Proposal>(body) }.getOrNull() ?: return null
        if (p.intent !in INTENTS) return null
        val ask = plain(p.question, 200); val say = plain(p.reply, 1200).let { if (given == null) it else honest(it, given + " " + said.orEmpty()) }; val own = said?.let(::Said)
        return when (p.intent) {
            "log_meal" -> {
                val good = ArrayList<Found>(); val odd = ArrayList<Unknown>()
                for (i in p.items.take(15)) {
                    val name = plain(i.name, 60)?.let { n -> if (own == null) n else n.split(' ').dropWhile { filler(it.lowercase()) }.joinToString(" ") }?.ifEmpty { null } ?: continue; var q = i.quantity?.takeIf { it.isFinite() && it > 0 && it <= 50 || (i.unit in setOf("g", "ml") && it > 0 && it <= Nutrition.MAX_GRAMS) }; var u = i.unit?.lowercase()?.let { Words.UNITS[it] }
                    val g = i.grams?.takeIf { own == null }?.takeIf { it.isFinite() && it > 0 && it <= 2000 }; val sure = (i.confidence?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.5) * if (photo) 0.8 else 0.9
                    val f = foods.exact(name) ?: foods.made(name) ?: foods.wide(name) ?: foods.near(name) ?: foods.search(name, 1).firstOrNull()?.takeIf { s -> Foods.norm(name).split(' ').any { it.length > 3 && it in Foods.norm(s.en + " " + s.alias.joinToString(" ")).split(' ') } } ?: if (own == null) null else parser.read(name).filterIsInstance<Act.Eat>().firstOrNull()?.items?.singleOrNull()?.food
                    if (own != null) { if (f?.id !in own.foods && !own.names(name)) continue
                        // An amount counts only if the person gave it; otherwise the usual portion is taken and marked as a guess.
                        if (u !in own.units) u = null; if (q !in own.numbers && !(q == 1.0 && u != null)) q = null }
                    if (f == null) { odd += Unknown(name, q, u, g); continue }
                    val made = (parser.make(f, q, u, sure) ?: continue).let { if (q == null) it.copy(guessed = true) else it }
                    // Weight seen in a picture is only a last resort: a counted unit is more reliable.
                    if (good.none { it.food.id == f.id }) good += if (made.guessed && g != null) Found(f, g, "g", g, true, minOf(sure, 0.5)) else made
                }
                if (good.isEmpty() && odd.isEmpty()) null else Result(if (good.isEmpty()) emptyList() else listOf(Act.Eat(good, meal(p.mealType), 0, emptyList())), odd, ask, say)
            }
            "log_water" -> p.water_ml?.takeIf { it in 1.0..10000.0 }?.let { Result(listOf(Act.Drink(it.toInt(), 0)), emptyList(), ask, say) }
            "log_activity" -> p.minutes?.takeIf { it in 1.0..1440.0 }?.let { Result(listOf(Act.Move(p.activity?.takeIf { a -> a in Targets.METS } ?: "other", it.toInt(), null, 0)), emptyList(), ask, say) }
            else -> if (say == null && ask == null) null else Result(emptyList(), emptyList(), ask, say)
        }
    }
    private fun meal(s: String?) = s?.let { m -> MealType.entries.find { it.name.equals(m.replace(' ', '_'), true) } }
    private fun plain(s: String?, most: Int) = s?.filter { it == '\n' || !it.isISOControl() }?.trim()?.take(most)?.takeIf { it.isNotEmpty() }

    companion object {
        val INTENTS = setOf("log_meal", "log_water", "log_activity", "answer")
        private val EATEN = setOf("ate", "eat", "eaten", "had", "drank", "drink", "took", "finished", "grabbed", "சாப்பிட்டேன்", "சாப்டேன்", "சாப்பிட்டோம்", "குடித்தேன்", "குடிச்சேன்", "saapten", "sapten", "saptein", "saaptaen", "sapitten", "saapitten", "saptten", "kudichen", "kudithen", "kuduchen")
        private val FIGURE = Regex("(?i)\\d\\s*(k?cal|calor|கலோரி|கிராம்|g\\b|gm\\b|gram|mg\\b|%)")
        /** For questions and small talk: only words can come out. */
        val TALK = """
root ::= "{" ws "\"intent\":" ws "\"answer\"" "," ws "\"reply\":" ws long ws "}"
long ::= "\"" ([^"\\\x00-\x1F] | "\\n"){1,900} "\""
ws ::= " "?
""".trim()
        /** Forces the shape of the answer while the model writes, in the notation of llama.cpp. */
        val GRAMMAR = """
root ::= "{" ws "\"intent\":" ws intent ("," ws "\"meal_type\":" ws meal)? ("," ws "\"items\":" ws items)? ("," ws "\"water_ml\":" ws num)? ("," ws "\"activity\":" ws act "," ws "\"minutes\":" ws num)? ("," ws "\"clarification_question\":" ws str)? ("," ws "\"reply\":" ws long)? ws "}"
intent ::= "\"log_meal\"" | "\"log_water\"" | "\"log_activity\"" | "\"answer\""
meal ::= "\"breakfast\"" | "\"morning_snack\"" | "\"lunch\"" | "\"evening_snack\"" | "\"dinner\"" | "\"other\"" | "null"
act ::= ${Targets.METS.keys.joinToString(" | ") { "\"\\\"$it\\\"\"" }}
items ::= "[" ws (item ("," ws item){0,11})? ws "]"
item ::= "{" ws "\"food_name\":" ws str "," ws "\"quantity\":" ws (num | "null") "," ws "\"unit\":" ws unit "," ws "\"estimated_grams\":" ws (num | "null") "," ws "\"confidence\":" ws conf ws "}"
unit ::= ${listOf("piece", "cup", "bowl", "katori", "plate", "ladle", "tbsp", "tsp", "glass", "tumbler", "slice", "handful", "small", "medium", "large", "g", "ml").joinToString(" | ") { "\"\\\"$it\\\"\"" }}
conf ::= "0." [0-9]{1,2} | "1.0"
num ::= [0-9]{1,4} ("." [0-9]{1,2})?
str ::= "\"" [^"\\\x00-\x1F]{1,120} "\""
long ::= "\"" ([^"\\\x00-\x1F] | "\\n"){1,900} "\""
ws ::= " "?
""".trim()
    }
}
