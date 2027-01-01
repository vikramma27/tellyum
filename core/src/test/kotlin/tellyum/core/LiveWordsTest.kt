package tellyum.core

import org.junit.Assert.*
import org.junit.Test

class LiveWordsTest {
    @Test fun goodbyes() { for (s in listOf("Bye.", "stop", "That's all.", "podhum", "போதும்.", "I'm done")) assertTrue(s, LiveWords.bye(s)); for (s in listOf("I stopped at two dosas", "no", "yes", "bus stop tea", "")) assertFalse(s, LiveWords.bye(s)) }
    @Test fun questionsForTheEye() { for (s in listOf("What is this?", "What's this", "Look at my plate", "look", "can you see this", "what's on my plate?", "idhu enna", "இது என்ன?", "பாரு", "I'm eating this", "take a look please")) assertTrue(s, LiveWords.look(s)); for (s in listOf("what is the protein in dosa", "what did I eat today", "2 idlis", "I ate this morning", "what is for dinner", "how much is this week", "")) assertFalse(s, LiveWords.look(s)) }
}
