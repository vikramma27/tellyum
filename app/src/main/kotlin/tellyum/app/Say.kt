package tellyum.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tellyum.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The language of the app, chosen inside it. Both texts stand side by side, so none can be forgotten. */
var tamil by mutableStateOf(false)
/** "1 day", "3 days". */
fun many(n: Int, word: String) = "${num(n)} $word" + if (n == 1) "" else "s"
fun tr(en: String, ta: String) = if (tamil) ta else en
val locale: Locale get() = if (tamil) Locale.forLanguageTag("ta-IN") else Locale.ENGLISH

/** Only tests set this: they look at another day of the week than the phone's own. */ @Volatile var dayShift = 0
fun today() = LocalDate.now().toEpochDay().toInt() + dayShift
fun date(day: Int): LocalDate = LocalDate.ofEpochDay(day.toLong())
fun hour() = java.time.LocalTime.now().hour

fun num(x: Double, digits: Int = 0): String = java.text.NumberFormat.getInstance(Locale.forLanguageTag("en-IN")).apply { maximumFractionDigits = digits; minimumFractionDigits = 0 }.format(if (digits == 0) x.roundToInt().toDouble() else x)
fun num(x: Int) = num(x.toDouble())
fun amount(x: Double): String { val w = Math.floor(x).toInt(); val f = when (((x - w) * 100).roundToInt()) { 0 -> ""; 25 -> "¼"; 50 -> "½"; 75 -> "¾"; else -> return num(x, 2) }; return if (w == 0 && f.isNotEmpty()) f else "$w$f" }

fun unitName(u: String, n: Double = 1.0): String { val many = n > 1; return when (u) {
    "g" -> tr("g", "கி"); "kg" -> tr("kg", "கிலோ"); "ml" -> tr("ml", "மி.லி"); "l" -> tr("l", "லி"); "piece" -> tr(if (many) "pieces" else "piece", "எண்ணிக்கை"); "cup" -> tr(if (many) "cups" else "cup", "கப்"); "bowl" -> tr(if (many) "bowls" else "bowl", "கிண்ணம்"); "katori" -> tr(if (many) "small bowls" else "small bowl", "சிறு கிண்ணம்"); "plate" -> tr(if (many) "platefuls" else "plateful", "தட்டு அளவு"); "ladle" -> tr(if (many) "ladles" else "ladle", "கரண்டி")
    "tbsp" -> tr("tbsp", "மேசைக்கரண்டி"); "tsp" -> tr("tsp", "தேக்கரண்டி"); "glass" -> tr(if (many) "glasses" else "glass", "கிளாஸ்"); "tumbler" -> tr(if (many) "tumblers" else "tumbler", "டம்ளர்"); "slice" -> tr(if (many) "slices" else "slice", "துண்டு"); "handful" -> tr(if (many) "handfuls" else "handful", "கைப்பிடி"); "small" -> tr("small", "சிறியது"); "medium" -> tr("medium", "நடுத்தரம்"); "large" -> tr("large", "பெரியது"); "serving" -> tr(if (many) "servings" else "serving", "பரிமாறல்")
    "pinch" -> tr(if (many) "pinches" else "pinch", "சிட்டிகை"); "leaf" -> tr(if (many) "leaves" else "leaf", "இலை"); "stick" -> tr(if (many) "sticks" else "stick", "குச்சி"); "clove" -> tr(if (many) "cloves" else "clove", "பல்"); "inch" -> tr(if (many) "inches" else "inch", "அங்குலம்"); "sprig" -> tr(if (many) "sprigs" else "sprig", "கொத்து"); "bunch" -> tr(if (many) "bunches" else "bunch", "கட்டு"); "packet" -> tr(if (many) "packets" else "packet", "பாக்கெட்"); "bottle" -> tr(if (many) "bottles" else "bottle", "பாட்டில்"); "can" -> tr(if (many) "cans" else "can", "கேன்"); else -> u } }
/** Where the name of the food does not stand beside it. */
/** In Tamil a counted thing needs no word for "piece". */
fun measure(a: Double, u: String) = if (tamil && u == "piece") amount(a) else "${amount(a)} ${unitName(u, a)}"
fun portion(a: Double, u: String) = if (u == "piece") amount(a) else "${amount(a)} ${unitName(u, a)}"

fun mealName(m: MealType) = when (m) { MealType.BREAKFAST -> tr("Breakfast", "காலை உணவு"); MealType.MORNING_SNACK -> tr("Morning snack", "முற்பகல் சிற்றுண்டி"); MealType.LUNCH -> tr("Lunch", "மதிய உணவு"); MealType.EVENING_SNACK -> tr("Evening snack", "மாலை சிற்றுண்டி"); MealType.DINNER -> tr("Dinner", "இரவு உணவு"); MealType.OTHER -> tr("Something else", "மற்றவை") }
fun nutrientName(n: Nutrient) = when (n) { Nutrient.KCAL -> tr("Energy", "ஆற்றல்"); Nutrient.PROTEIN -> tr("Protein", "புரதம்"); Nutrient.CARBS -> tr("Carbs", "மாவுச்சத்து"); Nutrient.FAT -> tr("Fat", "கொழுப்பு"); Nutrient.FIBRE -> tr("Fibre", "நார்ச்சத்து"); Nutrient.SUGAR -> tr("Sugar", "சர்க்கரை"); Nutrient.SATFAT -> tr("Saturated fat", "நிறைவுற்ற கொழுப்பு"); Nutrient.SODIUM -> tr("Sodium", "சோடியம்") }
fun value(t: Total, n: Nutrient, digits: Int = if (n == Nutrient.KCAL || n == Nutrient.SODIUM) 0 else if (t[n] < 10) 1 else 0): String = if (t.atLeast(n) && t[n] == 0.0) tr("not known", "தெரியவில்லை") else (if (t.atLeast(n)) tr("at least ", "குறைந்தது ") else "") + num(t[n], digits) + " " + n.unit
fun confName(c: String) = when (c) { "measured" -> tr("Measured", "அளக்கப்பட்டது"); "calculated" -> tr("Calculated from a recipe", "செய்முறையிலிருந்து கணக்கிட்டது"); "estimated" -> tr("Rough estimate", "தோராய மதிப்பு"); else -> tr("Your own value", "உங்கள் மதிப்பு") }
fun moveName(k: String) = when (k) { "walk" -> tr("Walking", "நடை"); "run" -> tr("Running", "ஓட்டம்"); "cycle" -> tr("Cycling", "சைக்கிள்"); "gym" -> tr("Gym", "ஜிம்"); "bodyweight" -> tr("Bodyweight exercise", "உடற்பயிற்சி"); "yoga" -> tr("Yoga", "யோகா"); "sport" -> tr("Sport", "விளையாட்டு"); "swim" -> tr("Swimming", "நீச்சல்"); "house" -> tr("Housework", "வீட்டு வேலை"); "dance" -> tr("Dancing", "நடனம்"); else -> tr("Something else", "மற்றவை") }
/** "Today" inside an English sentence. */ fun String.mid(): String = if (listOf("Today", "Yesterday", "Tomorrow").any { startsWith(it) }) replaceFirstChar { it.lowercase() } else this
fun dayName(d: Int): String { val t = today(); return when (d) { t -> tr("Today", "இன்று"); t - 1 -> tr("Yesterday", "நேற்று"); t + 1 -> tr("Tomorrow", "நாளை"); else -> date(d).format(DateTimeFormatter.ofPattern(if (date(d).year == date(t).year) "EEEE, d MMMM" else "d MMMM yyyy", locale)) } }
fun clock(time: Long): String = java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase()
fun kilos(kg: Double, pounds: Boolean) = if (pounds) num(kg / 0.45359237, 1) + tr(" lb", " பவுண்டு") else num(kg, 1) + tr(" kg", " கிலோ")
fun size(b: Long) = if (b >= 1_000_000_000) "%.1f GB".format(Locale.ENGLISH, b / 1e9) else "%d MB".format(Locale.ENGLISH, (b + 999_999) / 1_000_000)
fun MealItem.title() = if (tamil && ta.isNotEmpty()) ta else name
fun Food.title() = name(tamil)

fun insight(i: Insights.Insight, foods: Foods): String { val a = num(i.a); val b = num(i.b); return when (i.key) {
    "protein_low" -> tr("Protein was under your goal on $a of $b days. Dal, sundal, egg or curd would close the gap.", "$b நாட்களில் $a நாட்கள் புரதம் இலக்கை விடக் குறைவு. பருப்பு, சுண்டல், முட்டை அல்லது தயிர் உதவும்.")
    "protein_good" -> tr("You reached your protein goal on $a of $b days.", "$b நாட்களில் $a நாட்கள் புரத இலக்கை அடைந்தீர்கள்."); "fibre_low" -> tr("Fibre was low on $a of $b days. A keerai or poriyal more would help.", "$b நாட்களில் $a நாட்கள் நார்ச்சத்து குறைவு. கீரை அல்லது பொரியல் சேர்க்கலாம்.")
    "energy_steady" -> tr("On $a of $b days you were close to your energy goal.", "$b நாட்களில் $a நாட்கள் ஆற்றல் இலக்கை ஒட்டி இருந்தீர்கள்."); "water_good" -> tr("You drank enough water on $a of $b days.", "$b நாட்களில் $a நாட்கள் போதுமான தண்ணீர் குடித்தீர்கள்.")
    "salt_high" -> tr("You averaged $a mg of sodium a day. The WHO suggests less than 2,000 mg.", "ஒரு நாளுக்குச் சராசரியாக $a மி.கி சோடியம். உலக சுகாதார நிறுவனம் 2,000 மி.கி-க்குக் கீழ் பரிந்துரைக்கிறது."); "dinner_heavy" -> tr("$a% of your energy came at dinner.", "உங்கள் ஆற்றலில் $a% இரவு உணவில் வந்தது.")
    "top_food" -> { val f = foods[i.name]; tr("Your most frequent food was ${f?.en ?: i.name}, $a times.", "அடிக்கடி சாப்பிட்டது ${f?.ta ?: i.name}, $a முறை.") }; else -> "" } }
