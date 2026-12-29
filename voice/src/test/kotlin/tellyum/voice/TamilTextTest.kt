package tellyum.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TamilTextTest {
    private val letters = (('\u0B80'..'\u0BFF') + " !',-.?".toList()).toSet()
    private val text = TamilText(letters)

    private val numbers = listOf(
        "0" to "பூஜ்ஜியம்",
        "21" to "இருபத்தொன்று",
        "42" to "நாற்பத்திரண்டு",
        "99" to "தொண்ணூற்றொன்பது",
        "100" to "நூறு",
        "280" to "இருநூற்று எண்பது",
        "1000" to "ஆயிரம்",
        "1,240" to "ஆயிரத்து இருநூற்று நாற்பது",
        "1999" to "ஆயிரத்து தொள்ளாயிரத்து தொண்ணூற்றொன்பது",
        "2000" to "இரண்டாயிரம்",
        "5,000" to "ஐயாயிரம்",
        "10000" to "பத்தாயிரம்",
        "21,500" to "இருபத்தோராயிரத்து ஐநூறு",
        "42.5" to "நாற்பத்திரண்டு புள்ளி ஐந்து",
    )

    private val spoken = listOf(
        "42.5 g புரோட்டீன்" to "நாற்பத்திரண்டு புள்ளி ஐந்து கிராம் புரோட்டீன்.",
        "15% கம்மி" to "பதினைந்து சதவீதம் கம்மி.",
        "½ லிட்டர், 1½ கப்" to "அரை லிட்டர், ஒன்றரை கப்.",
        "250 ml, 1.5 kg" to "இருநூற்று ஐம்பது மில்லி, ஒன்றரை கிலோ.",
        "1 தோசை" to "ஒரு தோசை.",
        "2-3 இட்லி" to "இரண்டு முதல் மூன்று இட்லி.",
        "7:30 மணிக்கு" to "ஏழரை மணிக்கு.",
        "8:15 மணிக்கு" to "எட்டேகால் மணிக்கு.",
        "இரவு 7:30 pm" to "இரவு ஏழரை மணி.",
        "காலை 9 am" to "காலை ஒன்பது மணி.",
        "20 min நடை" to "இருபது நிமிஷம் நடை.",
        "௧௨ கிராம்" to "பன்னிரண்டு கிராம்.",
        "breakfast-க்கு oats நல்லது" to "பிரேக்ஃபாஸ்டுக்கு ஓட்ஸ் நல்லது.",
        "protein target" to "புரோட்டீன் டார்கெட்.",
    )

    @Test fun joinsNumberWords() {
        for ((written, expected) in numbers) assertEquals(written, expected, TamilNumbers.number(written))
    }

    @Test fun readsMixedSentences() {
        for ((written, expected) in spoken) assertEquals(written, expected, text.normalize(written))
    }

    @Test fun everyNumberAndLatinLetterCanBeSpoken() {
        for (n in 0..99_999 step 7) assertTrue("$n", TamilNumbers.cardinal(n).all { it in letters })
        for (c in 'a'..'z') for (d in 'a'..'z') {
            val word = Latin(emptyMap()).word("$c$d" + "a$c")
            assertTrue(word, word.isNotEmpty() && word.all { it in letters })
        }
    }
}
