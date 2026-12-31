package tellyum.core

import org.junit.Assert.*
import org.junit.Test

val FOODS: Foods by lazy { Foods.read(Foods::class.java.getResourceAsStream("/foods.json")!!.bufferedReader().readText()).with(SHELF) }
val SHELF_FILE = java.io.File("../app/src/main/assets/catalogue.tfc")
/** The big list as the app carries it. */ val SHELF: Lazy<Catalogue?> = lazy { Catalogue.open(SHELF_FILE) }

class ParserTest {
    private val p = Parser(FOODS)
    private fun eat(s: String) = p.read(s).filterIsInstance<Act.Eat>().firstOrNull() ?: throw AssertionError("no food in \"$s\": ${p.read(s)}")
    /** "idli 3 piece, sambar 1 cup" */
    private fun is_(s: String, want: String) = assertEquals(s, want, eat(s).items.joinToString(", ") { "${it.food.id} ${if (it.amount % 1 == 0.0) it.amount.toInt() else it.amount} ${it.unit}" })

    @Test fun theBriefsOwnSentences() {
        is_("I had three idlis and one cup of sambar for breakfast.", "idli 3 piece, sambar 1 cup"); assertEquals(MealType.BREAKFAST, eat("I had three idlis and one cup of sambar for breakfast").meal)
        assertEquals(listOf(2.0, 4.0), eat("I had two eggs and four slices of bread.").items.map { it.amount })
        assertEquals(Act.Ask(Nutrient.PROTEIN, Span.TODAY, false), p.read("How much protein have I consumed today?")[0])
        assertTrue(p.read("What should I eat for dinner?")[0] is Act.Open)
        assertEquals(Act.Ask(null, Span.WEEK, false), p.read("Show me my weekly nutrition summary.")[0])
        assertEquals(Act.Again(MealType.BREAKFAST, 1), p.read("Repeat yesterday's breakfast.")[0])
        assertEquals(listOf(Act.Drink(500, 0)), p.read("I drank 500 ml of water."))
        assertEquals(listOf(Act.Move("walk", 30, null, 0)), p.read("I walked for 30 minutes."))
        assertEquals(Act.OpenMeal(MealType.LUNCH), p.read("Log my lunch.")[0])
    }
    @Test fun tamil() {
        is_("காலையில் மூணு இட்லி ஒரு கப் சாம்பார் சாப்பிட்டேன்", "idli 3 piece, sambar 1 cup"); assertEquals(MealType.BREAKFAST, eat("காலையில் மூணு இட்லி சாப்பிட்டேன்").meal)
        is_("இரண்டு தோசையும் ஒரு வடையும்", "dosa 2 piece, medu_vada 1 piece")
        is_("இட்லி 3", "idli 3 piece")
        assertEquals(Act.Ask(Nutrient.PROTEIN, Span.TODAY, false), p.read("இன்று எவ்வளவு புரதம்?")[0])
        assertEquals(listOf(Act.Drink(500, 0)), p.read("500 மில்லி தண்ணீர் குடித்தேன்"))
        assertEquals(listOf(Act.Move("walk", 30, null, 0)), p.read("30 நிமிடம் நடந்தேன்"))
    }
    @Test fun tanglish() {
        is_("kaalaila moonu idli oru cup sambar saapten", "idli 3 piece, sambar 1 cup"); is_("rendu dosai saapten", "dosa 2 piece"); is_("idli moonu saapten", "idli 3 piece"); is_("oru filter coffee kudichen", "filter_coffee 1 tumbler")
        assertEquals(1, eat("nethu nightu rendu chapati").daysAgo); assertEquals(MealType.DINNER, eat("nethu nightu rendu chapati").meal)
        assertEquals(Act.Ask(Nutrient.PROTEIN, Span.TODAY, false), p.read("innaiku evlo protein saapten")[0])
    }
    @Test fun amounts() {
        is_("200g curd rice", "curd_rice 200 g"); is_("half cup rasam", "rasam 0.5 cup"); is_("two and a half dosas", "dosa 2.5 piece"); is_("2 1/2 chapati", "chapati 2.5 piece"); is_("1½ dosa", "dosa 1.5 piece")
        is_("a dosa", "dosa 1 piece"); is_("2 idli, 1 vada", "idli 2 piece, medu_vada 1 piece"); is_("2 idli and 1 idli", "idli 3 piece")
        assertTrue(eat("idli").items[0].guessed); assertFalse(eat("3 idli").items[0].guessed)
        assertEquals(listOf(Act.Drink(500, 0)), p.read("2 glasses of water")); assertEquals(listOf(Act.Drink(1500, 0)), p.read("1.5 litres water"))
        assertEquals(Act.Weigh(72.4), p.read("my weight is 72.4 kg")[0]); assertEquals(68.04, (p.read("I weigh 150 lbs")[0] as Act.Weigh).kg, 0.01)
        assertEquals(Act.Move("run", null, 5.0, 0), p.read("ran 5 km")[0]); assertEquals(Act.Move("cycle", 60, null, 1), p.read("cycled for an hour yesterday")[0])
    }
    @Test fun mixed() {
        val a = p.read("2 idli and 500 ml water"); assertEquals(1, a.filterIsInstance<Act.Eat>().single().items.size); assertEquals(500, a.filterIsInstance<Act.Drink>().single().ml)
        assertTrue(p.read("tea without sugar").filterIsInstance<Act.Eat>().single().items.none { it.food.id == "sugar" })
        assertEquals("the unknown word is kept for a question", listOf("zorblax"), eat("2 idli and zorblax").rest)
    }
    @Test fun neverLogsWhatWasNotEaten() {
        for (s in listOf("I did not eat dosa", "I didn't have idli today", "naan idli saapidala", "Can I eat biryani?", "Is dosa healthy?", "should i have parotta tonight", "இட்லி சாப்பிடலை", "")) assertTrue("$s -> ${p.read(s)}", p.read(s).none { it is Act.Eat })
        assertEquals(Nutrient.KCAL, (p.read("how many calories in 2 idli?")[0] as Act.AskFood).nutrient); assertEquals(2.0, (p.read("how many calories in 2 idli?")[0] as Act.AskFood).item.amount, 0.0)
    }
    @Test fun openQuestionsAreNotTotals() {
        for (s in listOf("Why is fibre good for me", "why is protein important?", "what are the benefits of iron", "which foods are rich in protein", "what should I eat for more protein", "suggest something with more fibre", "is sugar bad for the heart?", "what does saturated fat mean", "புரதம் ஏன் முக்கியம்?", "how can I reduce sugar?".replace(" I", ""))) assertTrue("$s -> ${p.read(s)}", p.read(s).single() is Act.Open)
        for ((s, n) in listOf("how much protein did I have today" to Nutrient.PROTEIN, "how much protein should I eat" to Nutrient.PROTEIN, "what is my fibre today" to Nutrient.FIBRE, "is my sugar good today" to Nutrient.SUGAR, "how many calories are left" to Nutrient.KCAL, "protein evlo innaiku?" to Nutrient.PROTEIN, "how much fat this week" to Nutrient.FAT)) assertEquals(s, n, (p.read(s).single() as Act.Ask).nutrient)
    }
    @Test fun changesOfMind() {
        is_("4 idlis, no wait, two", "idli 2 piece"); is_("ragi dosai 2, no 3", "ragi_dosa 3 piece"); is_("நாலு சப்பாத்தி, இல்ல இல்ல மூணு", "chapati 3 piece")
        is_("kaju katli, 2 pieces", "kaju_katli 2 piece"); is_("chicken curry, 3 chapati".substringAfter(", "), "chapati 3 piece"); assertEquals(3.0, eat("chicken curry, 3 chapati").items[1].amount, 0.0); assertEquals(4.0, eat("rasam with 4 idly").items[1].amount, 0.0)
        assertEquals("a time is no amount", true, eat("dosa at 9").items[0].guessed)
    }
    /** Food in a sentence that the speaker did not eat. */
    @Test fun nearFoodButNotEaten() { fun ids(s: String) = p.read(s).filterIsInstance<Act.Eat>().flatMap { it.items }.map { it.food.id }.toSet()
        for ((s, want) in listOf("The baby had banana and I had 2 dosas" to setOf("dosa"), "Bought two kilos of tomato at the market" to emptySet(), "milk without sugar, one glass" to setOf("milk"), "Biryani? No, I had curd rice" to setOf("curd_rice"), "coffee venam nu tea kudichen" to setOf("tea"),
            "yesterday was pizza, today 2 idli" to setOf("idli"), "tomorrow I will have vada" to emptySet(), "my aunt gave me one laddu" to setOf("laddu"), "I gave my vada to the dog and ate 2 idli" to setOf("idli"), "sugar level went up to 180" to emptySet(), "பேரன் பீட்சா சாப்பிட்டான், எனக்கு இட்லி" to setOf("idli"), "டீ குடிக்கல பால் குடிச்சேன்" to setOf("milk"), "chapati illa, dosa moonu" to setOf("dosa"), "no dosa today, had upma instead" to setOf("upma"))) assertEquals(s, want, ids(s))
        assertEquals("tea_no_sugar", ids("sakkarai illama oru tea").single()) }
    @Test fun othersAndRefused() {
        for (s in listOf("I did not have idli, dosa or vada", "my son had the noodles", "gave the laddu to my friend", "dosa vendam", "was going to have a gulab jamun", "I skipped the vada and the dosa", "தம்பிக்கு லட்டு கொடுத்துட்டேன்")) assertTrue("$s -> ${p.read(s)}", p.read(s).none { it is Act.Eat })
        is_("bought a samosa but did not eat it, 2 idlis", "idli 2 piece"); is_("2 dosas but not very tasty", "dosa 2 piece"); is_("2 eggs", "egg_boiled 2 piece"); is_("my son had 2 dosas, I had 3 idlis", "idli 3 piece"); is_("I did not eat the vada but had 2 dosas", "dosa 2 piece"); is_("skipped breakfast, 2 idlis for lunch", "idli 2 piece")
        for (s in listOf("so crispy", "sunday", "nothing till noon", "actually")) assertTrue("$s -> ${p.read(s)}", p.read(s).none { it is Act.Eat })
    }
    @Test fun slips() { is_("2 idly", "idli 2 piece"); is_("3 chapathi", "chapati 3 piece"); assertEquals("sambar", eat("1 cup sambhar").items[0].food.id); assertEquals("parotta", eat("2 parota").items[0].food.id) }
    @Test fun likes() { assertEquals(false, (p.read("I don't like upma")[0] as Act.Like).likes); assertEquals(true, (p.read("I love dosa")[0] as Act.Like).likes) }
    @Test fun yesNo() { assertEquals(Act.Yes, p.read("Yes.")[0]); assertEquals(Act.Yes, p.read("சரி")[0]); assertEquals(Act.No, p.read("வேண்டாம்")[0]) }
    @Test fun usualAmount() { val q = Parser(FOODS, { if (it == "idli") Portion("piece", 4.0) else null }); assertEquals(4.0, (q.read("idli")[0] as Act.Eat).items[0].amount, 0.0); assertEquals(2.0, (q.read("2 idli")[0] as Act.Eat).items[0].amount, 0.0) }
    @Test fun survivesAnything() { val r = java.util.Random(7); val bits = listOf("idli", "3", "½", "1/0", "/", ".", "and", "without", "of", "water", "ml", ",", "?", "🍛", "இட்லி", "ும்", "NaN", "1e999", "-5", "\u0000", "a", "cup"); repeat(20000) { p.read((0..r.nextInt(9)).joinToString(if (r.nextInt(5) == 0) "" else " ") { bits[r.nextInt(bits.size)] }).filterIsInstance<Act.Eat>().forEach { e -> e.items.forEach { assertTrue(it.grams > 0 && it.grams <= Nutrition.MAX_GRAMS) } } } }
    @Test fun fast() { val s = "kaalaila moonu idli oru cup sambar oru vada appuram oru filter coffee saapten"; repeat(200) { p.read(s) }; val t = System.nanoTime(); repeat(200) { p.read(s) }; val ms = (System.nanoTime() - t) / 2e8; println("parser: %.2f ms a sentence".format(ms)); assertTrue(ms < 20) }
    @Test fun everyNameIsFound() { val bad = ArrayList<String>(); for (f in FOODS.all) { if (FOODS.exact(f.en) == null) bad += "${f.id}: ${f.en}"; FOODS.exact(f.ta)?.id.let { if (it != null && it != f.id) bad += "${f.id}: ${f.ta} is $it" }; if (Nutrition.grams(f, f.def.value, f.def.name) == null) bad += "${f.id}: usual amount"; if (FOODS.search(f.en, 3).none { it.id == f.id }) bad += "${f.id}: search" }; assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
    @Test fun theBriefsFoodsAreThere() { for (n in listOf("idli", "dosa", "kal dosa", "podi dosa", "rava dosa", "pongal", "ven pongal", "sweet pongal", "upma", "paniyaram", "adai", "appam", "idiyappam", "puttu", "sambar", "rasam", "kootu", "sundal", "curd rice", "lemon rice", "tamarind rice", "chicken biryani", "chapati", "parotta", "ragi kali", "kambu koozh", "filter coffee", "buttermilk")) assertNotNull(n, FOODS.exact(n)) }
    @Test fun theRightDayAndUnit() {
        val p = Parser(FOODS); assertEquals(1, p.daysAgo("yesterday I had some glorp")); assertEquals(2, p.daysAgo("The day before yesterday I had two idlis")); assertEquals(0, p.daysAgo("2 idlis"))
        val e = p.read("the day before yesterday I had 2 idlis").single() as Act.Eat; assertEquals(2, e.daysAgo); assertEquals("nothing left to wonder about", emptyList<String>(), e.rest)
        val lb = Parser(FOODS, pounds = true); assertEquals(68.0, (lb.read("my weight is 150").single() as Act.Weigh).kg, .1); assertEquals(70.0, (lb.read("my weight is 70 kg").single() as Act.Weigh).kg, .01)
        val none = Parser(FOODS, { Portion("no such unit", 2.0) }); assertNotNull("an old habit never blocks a food", none.make(FOODS["idli"]!!, null, null, 1.0))
    }

    @Test fun spokenTamilNumbers() {
        for ((a, b) in listOf("எழுபத்தி ரெண்டு கிலோ" to "72 கிலோ", "நூத்தம்பது கிராம்" to "150 கிராம்", "அறுபத்தைந்து" to "65", "இருபது" to "20", "எரநூறு மில்லி" to "200 மில்லி", "நூத்தி இருபது" to "120", "அறுபது புள்ளி அஞ்சு" to "60.5", "முந்நூற்றி ஐம்பத்தி நாலு" to "354", "பன்னெண்டு," to "12,", "ரெண்டு இட்லி" to "ரெண்டு இட்லி", "நூல் பரோட்டா" to "நூல் பரோட்டா")) assertEquals(b, Numerals.digits(a))
        assertEquals(72.0, (Parser(FOODS).read("என் எடை எழுபத்தி ரெண்டு கிலோ").single() as Act.Weigh).kg, .001)
        val m = Parser(FOODS).read("சிக்கன் அறுபத்தி அஞ்சு சாப்பிட்டேன்").filterIsInstance<Act.Eat>().single().items.single(); assertEquals("chicken_65", m.food.id)
    }
    @Test fun heardSpeechHasNoCommas() {
        fun ids(s: String): List<String> { return Parser(FOODS).read(s).filterIsInstance<Act.Eat>().flatMap { e -> e.items.map { it.food.id } } }
        assertEquals(listOf("filter_coffee"), ids("சேமியா உப்புமா பிடிக்கல அதனால விட்டுட்டேன் காபி மட்டும்"))
        assertEquals(listOf("curd_rice"), ids("நேத்து பிரியாணி இன்னைக்கு வெறும் மோர் சாதம்"))
        assertEquals(listOf("banana", "milk"), ids("வாழை பழம் ஒன்னு பால் ஒரு டம்ளர்"))
    }
    @Test fun unknownNamesGetSuggestionsAndAreLearnt() {
        for ((x, y) in listOf("kaipulla kuzhambu" to "vatha_kuzhambu", "schezwan momo fry" to "schezwan_noodles", "சுண்டக்காய் குழம்பு" to "sundakkai_vathal_kuzhambu", "thatte idly podi" to "podi_idli", "keto brownie" to "brownie")) assertTrue("$x: ${FOODS.maybe(x).map { it.id }}", y in FOODS.maybe(x).map { it.id })
        for ((x, y) in listOf("I ate glorpal" to "glorpal", "one bowl of glorpal for lunch" to "glorpal", "நான் குளோர்பல் சாப்பிட்டேன்" to "குளோர்பல்", "yesterday I had a plate of zorbi mundu and glorpal" to "zorbi mundu, glorpal", "I had a headache" to null, "what is glorpal?" to null, "I did not eat glorpal" to null, "good morning" to null)) assertEquals(x, y, p.strange(x)?.rest?.joinToString())
        assertTrue(FOODS.maybe("glorpal").isEmpty())
        val mine = FOODS.with(emptyList(), mapOf("glorpal" to "idli", "dosa" to "idli", "gone" to "no_such_food", "blip" to "mix:beetroot sambar"))
        assertEquals("idli", mine.exact("Glorpal")?.id); assertEquals("dosa", mine.exact("dosa")?.id); assertNull(mine.exact("gone")); assertEquals("mix:beetroot sambar", mine.exact("blip")?.id)
        val again = Parser(mine).read("I had 2 glorpal and a dosa").filterIsInstance<Act.Eat>().first(); assertEquals(listOf("idli", "dosa"), again.items.map { it.food.id }); assertEquals(2.0, again.items[0].amount, 0.0)
    }
    @Test fun wordsThatFollowEachOther() {
        val t = Talk("ரெண்டு இட்லி சாம்பார் சாப்பிட்டேன்\nஇட்லி சாம்பார்", FOODS)
        assertTrue(t.gain("இட்லி", "சாம்பார்") > t.gain("இட்லி", "சம்பா")); assertTrue(t.hope("சாம்") > t.hope("சம்ப்")); assertTrue(t.gain("", "சாதமும்") > t.gain("", "சாதமுக"))
        assertEquals("இட்லி சாம்பார்", t.pick(listOf("இட்லி சம்பா" to 0.5, "இட்லி சாம்பார்" to 0.0)))
        assertTrue(t.clear("ரெண்டு இட்லி சாம்பார் சாப்பிட்டேன்")); assertFalse(t.clear("ரெண்டு இட்லி கொக்கநட் சாப்பிட்டேன்")); assertFalse(t.clear(""))
    }
    /** What the search inside TinyASR is given: every line has the shape it reads, and the sums come out as in Kotlin. */
    @Test fun theTableForTheSearch() {
        for ((file, en, a, b) in listOf(listOf("/talk-en.txt", "en", "two", "idlis"), listOf("/talk-mixed.txt", "ta", "ரெண்டு", "இட்லி"))) {
            val t = Talk(Talk::class.java.getResource(file)!!.readText(), FOODS, english = en == "en", whole = true); val l = t.table().trim().lines().map { it.split('\t') }
            assertTrue(l.all { (it[0] == "w" && it.size == 3 && it[2].toDouble() > 0) || (it[0] in "fp" && it.size == 4) }); assertEquals(1.0, l.filter { it[0] == "w" }.sumOf { it[2].toDouble() }, 1e-6)
            val u = l.first { it[0] == "w" && it[1] == b }[2].toDouble(); val (n, d) = l.first { it[0] == "f" && it[1] == a }.drop(2).map { it.toDouble() }; val p = l.firstOrNull { it[0] == "p" && it[1] == a && it[2] == b }?.get(3)?.toDouble() ?: 0.0
            assertEquals(t.gain(a, b), .5 * kotlin.math.ln((p + d * u) / (n + d)) + 3.0, 1e-9)
        }
    }
}
