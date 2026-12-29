package tellyum.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonemesTest {
    private val dictionary = Dictionary("{\n\"apple\": \"ˈæpᵊl\",\n\"cook\": \"kˈʊk\",\n\"count\": \"kˈWnt\",\n\"dish\": \"dˈɪʃ\",\n\"eat\": \"ˈit\",\n\"the\": \"ðə\"\n}\n".toByteArray())
    private val phonemes = Phonemes { dictionary[it] }

    @Test fun findsWordsInTheFile() {
        assertEquals("ˈæpᵊl", dictionary["apple"])
        assertEquals("ðə", dictionary["the"])
        assertNull(dictionary["app"])
        assertNull(dictionary["apples"])
        assertNull(dictionary[""])
        assertNull(dictionary["é"])
    }

    @Test fun addsEndings() {
        assertEquals("ˈæpᵊlz", phonemes.word("apples"))
        assertEquals("dˈɪʃᵻz", phonemes.word("dishes"))
        assertEquals("kˈʊkt", phonemes.word("cooked"))
        assertEquals("kˈWntᵻd", phonemes.word("counted"))
        assertEquals("ˈiTɪŋ", phonemes.word("eating"))
        assertEquals("kˈʊks", phonemes.word("cook's"))
    }

    @Test fun smallWordsFollowTheNextOne() {
        assertEquals("ði ˈæpᵊl.", phonemes.read("The apple."))
        assertEquals("ðə kˈʊk, tə kˈʊk", phonemes.read("the cook, to cook"))
        assertEquals("pˌiˈɛm", phonemes.read("PM"))
    }

    @Test fun foodListWins() {
        assertTrue(Tables.food.size > 120)
        for ((word, sound) in Tables.food) assertEquals(sound, phonemes.word(word))
    }

    @Test fun unknownWordsNeverFail() {
        for (word in listOf("kuzhambu", "murungakkai", "xyz", "q", "aeiou", "zzz", "poriyal", "vendakkai")) assertTrue(word, phonemes.word(word).isNotEmpty())
        assertEquals(1, phonemes.rules("murungakkai").count { it == 'ˈ' })
    }
}
