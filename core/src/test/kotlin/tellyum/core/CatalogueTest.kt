package tellyum.core

import org.junit.Assert.*
import org.junit.Test

/** The big list, read from the same file the app carries. */
class CatalogueTest {
    private val big = SHELF.value!!
    @Test fun size() { println("CATALOGUE ${big.size} foods"); assertTrue(big.size >= 100_000) }

    @Test fun findsByWordsAndHalfWords() {
        for (q in listOf("doritos", "peanut butter cups", "greek yogurt straw", "haldiram", "pad thai", "chicken noodle soup", "tortilla chip")) { val l = big.search(q, 10); println("CATALOGUE $q -> ${l.take(5).map { it.en }}"); assertTrue(q, l.isNotEmpty()); for (f in l) { val name = Catalogue.split(f.en).map { Catalogue.root(it) }; assertTrue("$q: ${f.en}", Catalogue.split(q).all { w -> name.any { it.startsWith(Catalogue.root(w)) || it.startsWith(w) } }) } }
        assertTrue(big.search("zzqxv").isEmpty()); assertTrue(big.search("").isEmpty()); assertTrue(big.search("a").isEmpty()); assertTrue(big.search("அரிசி").isEmpty())
    }

    @Test fun everyFoodCanBeOpenedAgain() {
        val l = listOf("milk", "soup", "chips", "cake", "beans", "sauce", "bread", "rice", "tea", "nuts").flatMap { big.search(it, 40) }; assertTrue(l.size > 300)
        for (f in l) { assertEquals(f, big[f.id]); assertTrue(f.en, Nutrition.plausible(f.n) || f.src == "usda"); assertNotNull(f.en, Nutrition.grams(f, f.def.value, f.def.name)); assertTrue(f.en, f.en == f.en.trim() && f.en.length in 3..130) }
        assertNull(big["usda:1"]); assertNull(big["usda:99999999"]); assertNull(big["idli"]); assertNull(big["usda:"])
    }

    @Test fun plainWordsStayPlain() {
        for (w in listOf("rice", "idli", "coffee", "dosa", "tea", "milk", "egg", "bread", "sambar", "biryani", "samosa", "murukku", "chicken", "banana", "curd", "butter", "pizza", "burger", "noodles", "soup")) { val f = FOODS.search(w, 5).first(); assertFalse("$w -> ${f.en}", f.id.startsWith("usda:")); FOODS.exact(w)?.let { assertFalse(it.id.startsWith("usda:")) }
            Parser(FOODS).read("i ate 2 $w").filterIsInstance<Act.Eat>().flatMap { it.items }.forEach { assertFalse("$w -> ${it.food.en}", it.food.id.startsWith("usda:")) } }
        // One word alone is never a packet.
        for (w in listOf("original", "classic", "chocolate", "natural", "honey", "crunchy", "premium", "deluxe", "favorite")) assertNotEquals(w, "usda-label", big.exact(w)?.src)
    }

    @Test fun ordinaryTalkNamesNoPacket() {
        for (s in listOf("I had a long day at work and my mother called", "please remind me to drink water every two hours", "the weather is very good today", "my son went to school in the morning", "I walked for 30 minutes in the park", "நேற்று நான் ஊருக்கு போனேன்", "how are you doing", "it was a hard day and my heart is beating fast", "the kidney doctor said seven days of rest", "I took the green line to the dock", "open the settings page")) assertTrue(s, Parser(FOODS).read(s).filterIsInstance<Act.Eat>().flatMap { it.items }.none { it.food.id.startsWith("usda:") })
    }

    @Test fun quickEnough() {
        val q = listOf("chocolate", "ch", "chicken soup", "organic milk", "cheese cracker", "a very long name that nobody has", "strawberry yog"); q.forEach { big.search(it) }
        for (x in q) { val t = System.nanoTime(); repeat(5) { big.search(x) }; val ms = (System.nanoTime() - t) / 5e6; println("CATALOGUE time \"$x\" ${"%.1f".format(java.util.Locale.ROOT, ms)} ms"); assertTrue("$x took $ms ms", ms < 400) }
        val t = System.nanoTime(); SHELF_FILE.let { Catalogue.open(it).close() }; println("CATALOGUE opens in ${"%.1f".format(java.util.Locale.ROOT, (System.nanoTime() - t) / 1e6)} ms")
    }

    /** Only told, not judged: the hand-made list is read at every start, so its growth since 1.0.0 (1,503 foods) costs time. */
    @Test fun startTime() { val all = Foods::class.java.getResourceAsStream("/foods.json")!!.bufferedReader().readText(); val file = json.decodeFromString<FoodFile>(all); val old = json.encodeToString(FoodFile.serializer(), file.copy(foods = file.foods.take(1503)))
        fun ms(s: String): Double { repeat(15) { Foods.read(s) }; return List(15) { val t = System.nanoTime(); Foods.read(s); (System.nanoTime() - t) / 1e6 }.sorted()[7] }
        println("CATALOGUE start: ${file.foods.size} foods ${"%.1f".format(java.util.Locale.ROOT, ms(all))} ms, 1503 foods ${"%.1f".format(java.util.Locale.ROOT, ms(old))} ms") }

    @Test fun chickenDishesThatLookAlikeStayApart() { val own = mapOf("tandoori chicken" to "tandoori_chicken", "grilled chicken" to "chicken_grilled", "bbq chicken" to "barbecue_chicken", "dragon chicken" to "dragon_chicken", "chilli chicken" to "chilli_chicken", "pepper chicken" to "pepper_chicken", "schezwan chicken" to "schezwan_chicken", "garlic chicken" to "garlic_chicken", "chicken 65" to "chicken_65", "chicken manchurian" to "chicken_manchurian", "டிராகன் சிக்கன்" to "dragon_chicken")
        own.forEach { (name, id) -> assertEquals(name, listOf(id), Parser(FOODS).read(if (name[0] < '\u0b80') "I ate $name" else name).filterIsInstance<Act.Eat>().flatMap { it.items }.map { it.food.id }) } }

    /** The quick way of sounding a word out gives what the patterns gave, for every name there is, and how long the whole table takes. */
    @Test fun soundsAsBefore() { val latin = listOf("zh" to "l", "sh" to "s", "th" to "t", "dh" to "d", "bh" to "b", "gh" to "g", "kh" to "k", "ph" to "f", "ck" to "k", "ee" to "i", "oo" to "u", "ou" to "u", "ae" to "e", "w" to "v").map { Regex(it.first) to it.second }; val twice = Regex("([a-z])\\1+"); val last = Regex("(?<=[a-z]{3})(?:ai|ay|ei|y)(?= |$)")
        fun slow(k: String): String { var s = k; for ((a, b) in latin) s = a.replace(s, b); return last.replace(twice.replace(s, "$1"), "a") }
        val names = (FOODS.all.flatMap { listOf(it.en) + it.alias }.map { Foods.norm(it) } + listOf("aaay", "abay", "abcay", "abcy", "ab1ay", "abcdaiy", "ay", "y", "", "dosai podi", "vadaay", "a  bcday", "kaaapi")).filter { k -> k.none { it in '\u0b80'..'\u0bff' } && k.split(' ').none { it in setOf("biriyani", "briyani", "biriani", "beriyani", "barotta", "porotta", "kolambu", "omelet", "omlet", "omlette", "idly") } }.distinct()
        for (k in names) assertEquals(k, slow(k), Foods.sound(k)); fun ms(f: (String) -> String): Double { repeat(3) { names.forEach { f(it) } }; val t = System.nanoTime(); names.forEach { f(it) }; return (System.nanoTime() - t) / 1e6 }
        println("CATALOGUE sounds: ${names.size} names, patterns ${"%.1f".format(java.util.Locale.ROOT, ms(::slow))} ms, now ${"%.1f".format(java.util.Locale.ROOT, ms(Foods::sound))} ms") }
}
