package tellyum.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class EnglishTextTest {
    private val spoken = listOf(
        "You've had 1,240 kcal so far" to "You've had one thousand two hundred and forty calories so far.",
        "42.5 g of protein, 1 g of salt." to "forty two point five grams of protein, one gram of salt.",
        "Another ½ litre should do." to "Another half litre should do.",
        "Drink ½ litre and 1½ cups, 1/4 cup oil, ¾ cup rice" to "Drink half a litre and one and a half cups, a quarter cup oil, three quarters of a cup rice.",
        "A 20 min walk at 7:30 pm?" to "A twenty minute walk at seven thirty PM?",
        "Walk for 20 min." to "Walk for twenty minutes.",
        "At 7:05 or 18:00 or 6:00am" to "At seven oh five or six PM or six AM.",
        "15% less, 2-3 idlis" to "fifteen percent less, two to three idlis.",
        "250ml, 5kg, 1 km" to "two hundred and fifty millilitres, five kilos, one kilometre.",
        "₹150 on 1,50,000 steps" to "one hundred and fifty rupees on one lakh fifty thousand steps.",
        "1st and 22nd in 2025" to "first and twenty second in twenty twenty five.",
        "Vitamin B12" to "Vitamin B twelve.",
        "99,999" to "ninety nine thousand nine hundred and ninety nine.",
        "so far," to "so far,",
        "..." to "",
    )

    @Test fun readsSignsAndNumbers() {
        for ((written, expected) in spoken) assertEquals(written, expected, EnglishText.normalize(written))
    }

    @Test fun indianVoiceGetsLetters() {
        val letters = (('a'..'z') + ('A'..'Z') + " .,!?'-".toList()).toSet()
        assertEquals("Three idlees at seven thirty pee em, two hundred and eighty calories.", IndianText.normalize("Three idlis at 7:30 pm, 280 kcal.", letters))
        assertEquals("Your B M I, not dhal.", IndianText.normalize("Your BMI, not dal.", letters))
    }
}
