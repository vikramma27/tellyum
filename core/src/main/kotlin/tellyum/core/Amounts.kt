package tellyum.core

/** How people write amounts, brought into one shape before the sentence is read. Nothing here adds an amount that was not said. */
internal object Amounts {
    private const val EDGE = "(?<![\\p{L}\\p{M}\\p{N}])"; private const val END = "(?![\\p{L}\\p{M}\\p{N}])"
    private fun r(s: String) = Regex("(?i)$s")
    private val HAND = "(ஒரு|ரெண்டு|இரண்டு|அரை|oru|rendu|arai|ara|one|two|[0-9½]+)"
    private val WAYS: List<Pair<Regex, String>> = listOf(
        // A price or a time is no amount: "₹20", "8:30 am".
        r("(?:₹|$EDGE(?:rs|inr)\\.?)\\s*\\d+(?:\\.\\d+)?") to " ", r("$EDGE\\d+\\s*/-") to " ", r("$EDGE\\d{1,2}:\\d\\d(?:\\s*[ap]\\.?m)?$END") to " ", r("$EDGE\\d{1,2}\\.\\d\\d\\s*(?:[ap]\\.?m|மணி\\S*|mani\\S*)$END") to " ",
        // "2x eggs", "idli x 3"
        r("(\\d)\\s*[x×*]\\s+(?=\\p{L})") to "$1 ", r("$EDGE[x×*]\\s*(?=\\d)") to " ",
        r("$EDGE(\\d/\\d)(?:th|rd|nd)$END") to "$1", r("$EDGE(?:one|a|1)[ -](?:fourth|quarter)$END") to "1/4", r("${EDGE}three[ -](?:fourths?|quarters?)$END") to "3/4", r("$EDGE(?:one|a)[ -]third$END") to "1/3", r("${EDGE}two[ -]thirds?$END") to "2/3",
        r("${EDGE}table[ -]spoon") to "tablespoon", r("${EDGE}tea[ -]spoon") to "teaspoon", r("$EDGE(?:big|periya|பெரிய) (?:spoon|ஸ்பூன்)") to "tablespoon", r("டேபிள் ஸ்பூன்") to "டேபிள்ஸ்பூன்", r("டீ ஸ்பூன்") to "டீஸ்பூன்",
        // The hand as a measure
        r("$EDGE$HAND (?:கை|kai|பிடி|pidi|pudi)(?: ?(?:அளவு|நிறைய|பிடி|ப்பிடி|alavu|niraya|neraya|nirayya|pidi|pudi))?$END") to "$1 handful", r("$EDGE(?:கை நிறைய|kai niraya|kai neraya|kai alavu|கை அளவு)$END") to "1 handful",
        // One egg stays one, however it is cut, and a white has no yolk.
        r(",?\\s+(?:cut|sliced|chopped|divided|split) (?:in|into|to) (?:\\w+)(?: (?:pieces|halves|parts|slices|half))?$END") to " ", r("${EDGE}eggs?(?: with)? (?:without|no|minus|less)(?: the| any)? yolks?$END") to "egg white",
        // "One full egg and another"
        r("$EDGE(?:one|an?|1) ((?:\\w+ ){0,2}?\\w+)(?:,? and|,) another(?: one)?(?=\\s*(?:$|[,.;]|(?:for|in|at)\\s))") to "2 $1", r("${EDGE}another (?=\\p{L})(?!(?:one|two|three|four|five|six|half|quarter|few|couple)$END)") to "1 ",
        r("$EDGE(omelette?s?|omlette?s?|ஆம்லெட்) (?:with|of|from|using|made with|made of) (\\w+) eggs?$END") to "$2 $1",
        r("${EDGE}cloves? (?:of )?(garlic|poondu|pundu|பூண்டு)$END") to "pieces $1", r("$EDGE(garlic|poondu|pundu|பூண்டு)((?: \\w+)?) (?:cloves?|pods?|pallu|pal|பல்லு|பல்)$END") to "$1$2 pieces", r("$EDGE(?:pallu|pal|பல்லு|பல்) (poondu|pundu|பூண்டு)$END") to "pieces $1",
    )
    private val RANGE = Regex("(?<![\\d./-])(\\d{1,4})\\s*[-–—~]\\s*(\\d{1,4})(?![\\d/.-])")

    fun tidy(text: String): String { var s = text.take(1200); for ((a, b) in WAYS) s = a.replace(s, b)
        // "5-6 almonds" becomes "5 or 6".
        return RANGE.replace(s) { m -> val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt(); if (a in 1 until b && b <= a * 4) "$a or $b" else m.value } }

    /** Grams in a usual packet, bottle or tin, when the food itself does not say. Always shown as a guess. */
    fun pack(f: Food, unit: String): Double? = when (unit) {
        "packet" -> when (f.cat) { "snack" -> 50.0; "bread" -> 400.0; "dairy" -> 500.0; "drink" -> 200.0; "western" -> 70.0; "sweet" -> 40.0; "nut", "fruit" -> 100.0; "grain", "legume" -> 500.0; "condiment" -> 100.0; else -> null }
        "bottle" -> if (f.cat == "drink") 500.0 else null
        "can" -> when (f.cat) { "drink" -> 330.0; "legume", "fish", "vegetable" -> 150.0; else -> null }
        "bunch" -> if (f.cat == "vegetable" || f.cat == "fruit") 200.0 else null
        else -> null
    }
}
