package tellyum.app.ai

import android.graphics.Bitmap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.selects.select
import tellyum.app.hour
import tellyum.app.today
import tellyum.app.tr
import tellyum.core.*
import tellyum.runtime.AssistantError

/** Twice eight seconds. */ private const val SILENT = 2
/** In a talk nobody waits long for a second look. */ private const val SOON = 6_000L

/** What live talk needs of the phone. A test puts its own in their place. */
interface LiveParts {
    /** Null: no microphone. Empty: nobody spoke. [head]: what was said already while the app was still talking. */ suspend fun listen(head: ShortArray?): FloatArray?
    suspend fun hear(x: FloatArray, ta: Boolean): String
    suspend fun speak(text: String)
    /** Comes back with the first words when somebody talks over the app. Null: this phone cannot tell its own voice from the person's. */ suspend fun overhear(): ShortArray?
    fun hush()
}

/** A talk without buttons: it listens, answers aloud, stops when somebody talks over it, and listens again. Nothing is saved without a yes, as everywhere in the app. */
class LiveTalk(private val parts: LiveParts, private val co: Companion, private val plates: Plates, private val photos: Photos) {
    enum class At { REST, LISTENING, THINKING, LOOKING, SPEAKING }
    val at = MutableStateFlow(At.REST); val heard = MutableStateFlow(""); val answer = MutableStateFlow(""); /** Why it stopped by itself. */ val note = MutableStateFlow<String?>(null)
    @Volatile private var touched = false
    /** The person touched the screen to get a word in. */ fun cut() { touched = true; parts.hush() }

    /** Runs until the person is finished, or has been silent for a while: a microphone must not stay open beside somebody who has left. [eye]: the picture the camera shows now, null when it is off. */
    suspend fun run(ta: () -> Boolean, eye: suspend () -> Bitmap?, first: String?) { var head: ShortArray? = null; var silent = 0; note.value = null
        try { if (first != null) head = tell(first)
            while (true) {
                at.value = At.LISTENING; val x = parts.listen(head); val cutIn = head != null; head = null
                if (x == null) { note.value = tr("The microphone is in use by another app.", "மைக் வேறு செயலியில் பயன்பாட்டில் உள்ளது."); return }
                if (x.isEmpty()) { if (++silent >= SILENT) { note.value = tr("I heard nothing for a while, so I stopped listening.", "சிறிது நேரம் எதுவும் கேட்கவில்லை. கேட்பதை நிறுத்திவிட்டேன்."); return }; continue }
                at.value = At.THINKING; val s = parts.hear(x, ta()).trim()
                if (s.isEmpty()) { if (++silent >= SILENT) { note.value = tr("I could not make out any words. Please try again.", "சொற்கள் புரியவில்லை. மீண்டும் முயலவும்."); return }; if (!cutIn) head = tell(tr("Sorry, once more please.", "மன்னிக்கவும், மீண்டும் சொல்லுங்கள்.")); continue }
                silent = 0; heard.value = s; if (LiveWords.bye(s)) { val open = co.cards.value.isNotEmpty(); tell(if (open) tr("All right. What is on the card is not logged yet.", "சரி. அட்டையில் உள்ளது இன்னும் பதிவாகவில்லை.") else tr("All right, see you.", "சரி, பிறகு பார்ப்போம்.")); return }
                head = tell(if (LiveWords.look(s)) look(eye()) else co.talk(s))
            }
        } catch (e: AssistantError) { note.value = co.trouble(e.why) } finally { parts.hush(); at.value = At.REST } }

    private suspend fun look(b: Bitmap?): String { if (!plates.on) return tr("To see your plate I need the photo reader. You find it under You, AI and voice.", "தட்டைப் பார்க்க, படம் படிக்கும் பகுதி தேவை. நீங்கள், AI மற்றும் குரல் பக்கத்தில் உள்ளது."); if (b == null) return tr("My eyes are closed. Touch the camera first.", "கேமரா நிறுத்தப்பட்டுள்ளது. முதலில் அதைத் தொடவும்.")
        at.value = At.LOOKING; val l = plates.look(b, SOON) ?: return tr("I see no food there. Hold the phone above the plate, a little closer.", "உணவு தெரியவில்லை. தட்டுக்கு மேலே, சற்று அருகில் பிடிக்கவும்.")
        val d = co.fill(Draft(l.items, MealType.at(hour()), today(), Origin.PHOTO, l.unknown, photo = photos.keep(b), others = l.others, also = l.also)); co.cards.value = listOf(Card.MealCard(d)); return tr("I see: ", "நான் பார்ப்பது: ") + co.propose(d) }

    /** Says it, unless the person does. The result is the beginning of what they said. */
    private suspend fun tell(s: String): ShortArray? { answer.value = s; if (s.isBlank()) return null; at.value = At.SPEAKING; touched = false
        return coroutineScope { val mouth = launch { parts.speak(s) }; val ear = async { parts.overhear() }; try { select { mouth.onJoin { null }; ear.onAwait { x -> if (x == null) mouth.join() else { parts.hush(); mouth.cancelAndJoin() }; x } } } finally { ear.cancel() } } }
}
