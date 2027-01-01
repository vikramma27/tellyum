package tellyum.core

/** The few things one says to a listener that stays open. Everything else is an ordinary sentence. */
object LiveWords {
    private val BYE = setOf("bye", "bye bye", "goodbye", "stop", "stop listening", "thats all", "that s all", "that is all", "im done", "i m done", "i am done", "thats it", "that s it", "podhum", "pothum", "podum", "போதும்", "அவ்வளவுதான்", "avlodhan", "avlo dhan", "நிறுத்து", "niruthu", "முடிஞ்சது", "முடிந்தது")
    private val LOOK = Regex("(?i)^(?:(?:hey|ok|okay|now|please|can you|could you) )*(?:look(?: at (?:this|it|that|my (?:plate|food|lunch|dinner|breakfast)))?|see (?:this|my plate)|what(?: s|s| is) (?:this|that|on (?:my|the|this) plate|in (?:this|my) plate)|what do you see|what am i (?:eating|having)|take a (?:photo|picture|look)|i(?: m| am|m) (?:eating|having) this|(?:idhu?|ithu?) enna(?: food| sapadu)?|(?:idha|itha)? ?(?:paaru|paru|parunga|paarunga)|(?:இது|இதுல|தட்டுல) என்ன(?: இருக்கு)?|(?:இதை|இத|இதப்)? ?(?:பாரு|பார்|பாருங்க|பாருங்கள்)|என்ன தெரியுது)(?: please)?$")
    /** The person is finished. Only when it is all they said: "stop" inside a sentence is a word like any other. */
    fun bye(s: String) = Foods.norm(s) in BYE
    /** "What is this?", "look at my plate": a question for the camera. */
    fun look(s: String) = LOOK.matches(Foods.norm(s))
}
