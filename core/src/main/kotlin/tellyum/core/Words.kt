package tellyum.core

/** Words of everyday English, Tamil and Tamil in Latin letters. */
object Words {
    val NUMBERS: Map<String, Double> = HashMap<String, Double>().apply {
        fun p(v: Double, s: String) = s.split(' ').forEach { put(it, v) }
        p(1.0, "one ஒரு ஒன்று ஒண்ணு ஒன்னு oru onnu ondru onu"); p(2.0, "two couple இரண்டு ரெண்டு இரு rendu randu irandu rende"); p(3.0, "three மூன்று மூணு moonu munu moondru muunu"); p(4.0, "four நான்கு நாலு naalu nalu naangu")
        p(5.0, "five ஐந்து அஞ்சு anju ainthu aindhu"); p(6.0, "six ஆறு aaru aru"); p(7.0, "seven ஏழு ezhu elu yezhu"); p(8.0, "eight எட்டு ettu"); p(9.0, "nine ஒன்பது ombadhu onbathu ombothu"); p(10.0, "ten பத்து pathu paththu pattu")
        p(11.0, "eleven பதினொன்று"); p(12.0, "twelve dozen பன்னிரண்டு"); p(15.0, "fifteen பதினைந்து pathinanju padhinanju"); p(20.0, "twenty இருபது irubadhu irupathu"); p(30.0, "thirty முப்பது muppadhu muppathu"); p(40.0, "forty நாற்பது naapadhu"); p(45.0, "fortyfive"); p(50.0, "fifty ஐம்பது ambadhu"); p(60.0, "sixty அறுபது arubadhu"); p(100.0, "hundred நூறு nooru"); p(200.0, "இருநூறு erunooru irunooru"); p(250.0, "இருநூற்றைம்பது"); p(500.0, "ஐநூறு ainooru anjunooru")
        p(0.5, "half அரை arai ara"); p(0.25, "quarter கால் kaal"); p(0.75, "முக்கால் mukkaal mukkal"); p(1.5, "ஒன்றரை ஒண்ணரை onnarai onrarai"); p(2.5, "இரண்டரை ரெண்டரை rendarai"); p(3.5, "மூன்றரை moonarai")
    }
    val UNITS: Map<String, String> = HashMap<String, String>().apply {
        fun p(u: String, s: String) = s.split(' ').forEach { put(it, u) }
        p("g", "g gm gms gram grams கிராம் kiraam"); p("kg", "kg kgs kilo kilos kilogram kilograms கிலோ"); p("ml", "ml mls millilitre millilitres milliliter milliliters மில்லி milli மிலி"); p("l", "l litre litres liter liters லிட்டர் லிட்டரு littar")
        p("piece", "piece pieces pc pcs nos துண்டு thundu"); p("cup", "cup cups கப் kap"); p("bowl", "sombu chombu சொம்பு bowl bowls கிண்ணம் kinnam"); p("katori", "katori katoris கிண்ணி"); p("plate", "plate plates தட்டு thattu பிளேட்"); p("ladle", "ladle ladles scoop scoops கரண்டி karandi")
        p("tbsp", "tbsp tablespoon tablespoons"); p("tsp", "tsp teaspoon teaspoons spoon spoons ஸ்பூன் spoonu"); p("glass", "glass glasses கிளாஸ் கண்ணாடி glassu"); p("tumbler", "tumbler tumblers டம்ளர் tamlar thambler"); p("slice", "slice slices"); p("handful", "handful handfuls கைப்பிடி kaipidi kaippidi")
        p("pinch", "pinch pinches சிட்டிகை சிட்டிக sittigai sitigai chittigai chitigai sittika chittika"); p("leaf", "leaf leaves இலை இலைகள் ilai ilaigal"); p("sprig", "sprig sprigs stalk stalks கொத்து kothu koththu"); p("bunch", "bunch bunches கட்டு kattu"); p("packet", "packet packets pkt pack packs பாக்கெட் pocket paakettu pakettu pakket"); p("bottle", "bottle bottles பாட்டில் paattil battil"); p("can", "tin டின்")
        p("small", "small சின்ன chinna சிறிய"); p("medium", "medium"); p("large", "large big பெரிய periya")
    }
    val MEALS: Map<String, MealType> = HashMap<String, MealType>().apply {
        fun p(m: MealType, s: String) = s.split(' ').forEach { put(it, m) }
        p(MealType.BREAKFAST, "breakfast காலை காலையில் காலைல kaalai kaalaila kalaila kaalayil tiffin டிபன் morning"); p(MealType.LUNCH, "lunch மதியம் மதியத்துக்கு madhiyam mathiyam madhyanam afternoon noon"); p(MealType.DINNER, "dinner supper இரவு ராத்திரி iravu raathiri rathiri night tonight nightu"); p(MealType.EVENING_SNACK, "evening சாயங்காலம் மாலை saayangalam sayangalam maalai")
    }
    val BEFORE_YESTERDAY = setOf("முந்தாநாள்", "முந்தாநேத்து", "mundhanaal", "munthanal", "mundhaneththu"); val YESTERDAY = setOf("yesterday", "nethu", "nethiku", "netru", "நேற்று", "நேத்து", "yesterdays"); val TODAY = setOf("today", "innaiku", "inniku", "indru", "இன்று", "இன்னைக்கு", "இன்னிக்கு", "todays")
    val WATER = setOf("water", "thanni", "thani", "thaneer", "thanneer", "தண்ணி", "தண்ணீர்", "தண்ணீ", "வெந்நீர்", "venneer", "vennir", "சுடுதண்ணி", "சுடுதண்ணீர்", "sudhuthanni")
    val YES = setOf("yes", "yeah", "yep", "ok", "okay", "sure", "correct", "right", "aama", "aamaa", "ama", "seri", "sari", "ஆமா", "ஆம்", "ஆமாம்", "சரி", "log it", "yes please", "save", "save it", "podu", "ok log it", "yes log it"); val NO = setOf("no", "nope", "cancel", "wrong", "illa", "illai", "vendam", "venam", "இல்லை", "இல்ல", "வேண்டாம்", "வேணாம்", "dont", "don t", "no thanks")
    val NOT = setOf("not", "didn", "didnt", "never", "skipped", "skip", "saapidala", "sapdala", "sapidala", "சாப்பிடல", "சாப்பிடவில்லை", "சாப்பிடலை", "missed")
    val WITHOUT = setOf("without", "illama", "illaama", "இல்லாம", "இல்லாமல்", "thavira", "தவிர", "except")
    val JOIN = setOf("and", "with", "plus", "then", "also", "மற்றும்", "கூட", "kooda", "appuram", "apparam", "aprom", "apram", "அப்பறம்", "அப்புறம்", "&")
    val PROTEINISH: Map<String, Nutrient> = HashMap<String, Nutrient>().apply {
        fun p(n: Nutrient, s: String) = s.split(' ').forEach { put(it, n) }
        p(Nutrient.KCAL, "calorie calories kcal cal cals energy கலோரி கலோரிகள் kalori"); p(Nutrient.PROTEIN, "protein proteins புரதம் புரோட்டீன் puradham purotham"); p(Nutrient.CARBS, "carb carbs carbohydrate carbohydrates மாவுச்சத்து கார்ப்ஸ்"); p(Nutrient.FAT, "fat fats கொழுப்பு kozhuppu"); p(Nutrient.FIBRE, "fibre fiber நார்ச்சத்து naarchathu"); p(Nutrient.SUGAR, "sugar sugars சர்க்கரை sakkarai"); p(Nutrient.SODIUM, "sodium salt உப்பு uppu சோடியம்")
    }
    val MOVES: Map<String, String> = HashMap<String, String>().apply {
        fun p(k: String, s: String) = s.split(' ').forEach { put(it, k) }
        p("walk", "walk walked walking நடந்தேன் நடை நடைப்பயிற்சி நடந்த nadanthen nadandhen nadai vaaking"); p("run", "run ran running jog jogged jogging ஓடினேன் ஓட்டம் odinen"); p("cycle", "cycle cycled cycling bicycle சைக்கிள் bike biked"); p("gym", "gym workout weights lifting ஜிம்"); p("bodyweight", "pushups squats planks exercise exercised உடற்பயிற்சி"); p("yoga", "yoga யோகா"); p("sport", "badminton cricket football tennis basketball volleyball kabaddi கிரிக்கெட்"); p("swim", "swim swam swimming நீச்சல்"); p("dance", "dance danced dancing")
    }
    val MINUTES = setOf("min", "mins", "minute", "minutes", "நிமிடம்", "நிமிஷம்", "நிமிடங்கள்", "nimisham", "nimidam"); val HOURS = setOf("hour", "hours", "hr", "hrs", "மணிநேரம்", "manineram"); val KM = setOf("km", "kms", "kilometre", "kilometres", "kilometer", "kilometers", "கிலோமீட்டர்")
    val WEIGH = setOf("weight", "weigh", "weighed", "weighing", "எடை", "edai", "weightu")
    val ASK = setOf("how", "what", "which", "can", "should", "could", "is", "are", "does", "do", "why", "show", "tell", "evlo", "evvalavu", "enna", "எவ்வளவு", "எவ்ளோ", "என்ன", "will", "suggest")
    val REPEAT = setOf("repeat", "same", "again", "மறுபடியும்", "அதே", "athe", "adhe", "marubadiyum", "copy")
    val STOP = setOf("i", "had", "have", "has", "ate", "eat", "eaten", "drank", "drink", "drunk", "took", "take", "of", "for", "the", "a", "an", "my", "me", "in", "at", "to", "some", "just", "log", "add", "about", "around", "approximately", "approx", "nearly", "please", "was", "were", "it", "on", "this", "that", "from", "consumed", "finished", "home", "made", "homemade", "hot", "cold", "fresh", "s", "ve", "also", "only", "more", "so", "far", "minute", "after", "before", "by", "is", "today", "meal", "snack", "snacks", "food", "am", "pm", "extra", "full", "each",
        "நான்", "naan", "nan", "சாப்பிட்டேன்", "சாப்டேன்", "சாப்பிட்டோம்", "குடித்தேன்", "குடிச்சேன்", "saapten", "sapten", "saptein", "saaptaen", "sapitten", "saapitten", "kudichen", "kudithen", "kuduchen", "la", "ku", "ல", "எனக்கு", "enaku", "enakku", "சாப்பாடு", "saapadu", "sapadu", "saappadu", "sappadu", "மட்டும்", "mattum", "konjam", "கொஞ்சம்", "தான்", "நானே", "naane", "dhaan", "thaan")

    private val cut = Regex("(?<=[0-9½¼¾])(?=\\p{L})|[^\\p{L}\\p{M}\\p{N}./½¼¾&?+,]+"); private val mark = Regex("([,?+&])")
    /** Splits a sentence into words; "200g" becomes two, a comma stays as a sign of its own. */
    fun split(s: String): List<String> = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).lowercase().replace('’', '\'').replace("n't", " not").replace("'s", " ").map { if (it in '௦'..'௯') '0' + (it - '௦') else it }.joinToString("").replace(Regex("(?<=[0-9]),(?=[0-9]{3})"), "").replace(mark, " $1 ").split(cut).map { it.trim('.').trim('/') }.filter { it.isNotEmpty() }

    private val drawn = Regex("(?<=[a-z]{3})([aeiou])\\1+$")
    fun number(w: String): Double? = NUMBERS[w] ?: NUMBERS[drawn.replace(w, "$1")] ?: when (w) { "½" -> 0.5; "¼" -> 0.25; "¾" -> 0.75; else -> null } ?: run {
        val f = w.split('/'); if (f.size == 2) { val a = f[0].toDoubleOrNull(); val b = f[1].toDoubleOrNull(); if (a != null && b != null && b > 0) return@run a / b }
        val t = w.last(); if (t in "½¼¾" && w.length > 1) return@run w.dropLast(1).toDoubleOrNull()?.plus(number(t.toString())!!)
        w.takeIf { it[0].isDigit() }?.toDoubleOrNull()
    }

    private val latin = listOf("ies" to "y", "es" to "", "s" to "", "yum" to "", "vum" to "", "um" to "", "um" to "u", "gal" to "", "ngal" to "m", "la" to "", "oda" to "", "yoda" to "", "ai" to "", "yai" to "")
    private val tamil = listOf("ல" to "", "க்கு" to "", "களும்" to "", "கள்" to "", "களை" to "", "ங்கள்" to "ம்", "ங்களும்" to "ம்", "யும்" to "", "வும்" to "", "ும்" to "்", "மும்" to "ம்", "யை" to "", "வை" to "", "ை" to "்", "த்தை" to "ம்", "த்தோட" to "ம்", "யோட" to "", "வோட" to "", "ோட" to "்", "யுடன்" to "", "வுடன்" to "", "ுடன்" to "்", "ோடு" to "்", "ுல" to "்", "யில்" to "", "ில்" to "்", "ும்" to "ு", "ை" to "ு")
    /** Other forms a name can have: "idlis", "sambarum", "சாம்பாரும்". Only useful when one of them is a known name. */
    fun stems(k: String): List<String> = (latin + tamil).mapNotNull { (e, r) -> if (k.length > e.length + 1 && k.endsWith(e)) k.dropLast(e.length) + r else null }
}
