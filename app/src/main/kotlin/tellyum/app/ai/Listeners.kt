package tellyum.app.ai

import tellyum.runtime.Phone

/** What can listen, how the folder of its files begins, and the file that is opened. A new model file gets a new folder, so the one before it goes on working until the new one has. */
enum class Ear(val folder: String, val main: String, val language: String) {
    WHISPER("ears-en", "model.bin", "en"), CONFORMER("ears-ta", "model.int8.onnx", "ta"), TINY_ENGLISH("tiny-en", "ear.tzf", "en"), TINY_TAMIL("tiny-ta", "ear.tzf", "ta");
    companion object { fun of(folder: String): Ear? { return entries.firstOrNull { folder == it.folder || folder.startsWith(it.folder + "-") } } }
}

/** Who listens to what. [mixed]: Tamil with English in between, for what the Tamil one makes no sense of; null: the Tamil one does it alone. */
class Listeners(val english: Ear, val tamil: Ear, val mixed: Ear?) {
    val all = listOfNotNull(english, tamil, mixed).distinct()
    fun kind(e: Ear): Pack.Kind { return if (e == mixed && e != tamil) Pack.Kind.EARS_MIX else if (e.language == "ta") Pack.Kind.EARS_TA else Pack.Kind.EARS_EN }
    companion object {
        /** THE switch, one word a language. The model files are in voice/ears.json. What stands here has passed bench/hearing/RULES.md. Processors from before about 2018 cannot run TinyASR; they keep IndicConformer, which runs on every one. */
        fun on(fit: Boolean) = if (fit) Listeners(english = Ear.TINY_ENGLISH, tamil = Ear.TINY_TAMIL, mixed = null) else Listeners(english = Ear.TINY_ENGLISH, tamil = Ear.CONFORMER, mixed = null)
        val NOW by lazy { on(Phone.fit) }
    }
}
