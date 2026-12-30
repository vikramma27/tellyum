package tellyum.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import tellyum.app.*
import tellyum.app.ai.*
import tellyum.app.data.*
import tellyum.core.*

/** What the talk looks like at one moment. Kept as text, so that neither Back nor a closed app loses a pot. */
@Serializable data class Talk(val told: Told = Told(), /** The last words of the person. */ val mine: String = "", /** What the app understood of them. */ val reply: String = "", /** Earlier pots, for Undo. */ val past: List<Told> = emptyList())

// ---------- the words
private fun short(i: MealItem) = if (tamil && i.ta.isNotEmpty()) i.ta.substringBefore('(').trim() else i.name.substringBefore(',').substringBefore(" (").lowercase()
private fun several(s: String) = when { s.endsWith("s") || s.endsWith("leaves") -> s; s.endsWith("leaf") -> s.dropLast(4) + "leaves"; s.endsWith("chilli") || s.endsWith("tomato") || s.endsWith("potato") -> s + "es"; s.endsWith("y") && s.dropLast(1).lastOrNull() !in "aeiou".toList() -> s.dropLast(1) + "ies"; else -> s + "s" }
/** "2 cups of rice", "3 onions", "10 curry leaves". */
fun inPot(i: MealItem): String { val s = short(i); if (tamil) return "$s ${portion(i.amount, i.unit)}"; val many = i.amount > 1; return when (i.unit) { "piece" -> "${amount(i.amount)} ${if (many) several(s) else s}"; "small", "medium", "large" -> "${amount(i.amount)} ${if (i.unit == "medium") "" else i.unit + " "}${if (many) several(s) else s}"; "leaf" -> if (s.endsWith("leaf") || s.endsWith("leaves")) "${amount(i.amount)} ${if (many) several(s) else s}" else "${portion(i.amount, i.unit)} of $s"; else -> "${portion(i.amount, i.unit)} of $s" } }
private fun list(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString() + tr(" and ", ", ") + l.last()
/** What a turn did, said back in one or two short sentences. */
private fun answer(g: Grasped): String { val t = g.told; val l = ArrayList<String>(); val new = g.did.filterIsInstance<Did.Added>().map { it.put }; val sure = new.filter { it.how != How.OPEN }; val by = t.items.associateBy { it.id }
    if (sure.isNotEmpty()) l += tr("In the pot: ", "பாத்திரத்தில்: ") + list(sure.map { inPot(it.item) }) + "."
    sure.filter { it.how.guessed }.map { short(it.item) }.let { if (it.isNotEmpty()) l += if (it.size > 3) tr("Some amounts are my guess, marked with ≈.", "சில அளவுகள் என் யூகம், ≈ குறி உள்ளவை.") else tr("I guessed how much ${list(it)}.", "${list(it)} அளவு என் யூகம்.") }
    val now = g.did.mapNotNull { d -> if (d is Did.Changed) d.put.item else null } + g.did.filterIsInstance<Did.Scaled>().flatMap { d -> d.items.mapNotNull { by[it.id] } }; if (now.isNotEmpty()) l += tr("Now it is ", "இப்போது ") + list(now.distinctBy { it.id }.map { inPot(it) }) + "."
    g.did.forEach { d -> when (d) { is Did.Removed -> l += tr("Taken out: ${short(d.item)}.", "${short(d.item)} நீக்கப்பட்டது."); is Did.Absent -> l += tr("There is no ${d.food.en.substringBefore(',').lowercase()} in the pot.", "பாத்திரத்தில் ${d.food.title()} இல்லை.")
        is Did.Scaled -> if (d.items.isEmpty()) l += when (d.by) { 2.0 -> tr("Everything doubled.", "எல்லாம் இரண்டு மடங்கு."); .5 -> tr("Everything halved.", "எல்லாம் பாதி."); else -> tr("Everything times ${num(d.by, 2)}.", "எல்லாம் ${num(d.by, 2)} மடங்கு.") }
        is Did.Named -> l += tr("I call it ${d.name}.", "பெயர்: ${d.name}."); is Did.Serves -> l += if (d.guessed) tr("I take ${num(d.n, 1)} servings, going by the weight.", "எடையைப் பார்த்து ${num(d.n, 1)} பரிமாறல் என்று வைக்கிறேன்.") else tr("It feeds ${num(d.n, 1)}.", "${num(d.n, 1)} பேருக்கு."); is Did.Cooked -> l += tr("${num(d.grams)} g once cooked.", "சமைத்த பின் ${num(d.grams)} கிராம்."); is Did.Lost -> l += tr("I did not understand “${d.text}”.", "“${d.text}” புரியவில்லை."); else -> {} } }
    if (g.did.any { it is Did.Step }) l += tr("I wrote that step down.", "அந்த முறையைக் குறித்துக்கொண்டேன்."); return l.joinToString(" ") }
/** The one thing the app wants to know next. */
private fun question(t: Told): String { val i = t.items.firstOrNull { it.id == t.want.about }; return when (t.want.what) {
    What.START -> tr("What goes in first?", "முதலில் என்ன போடுகிறீர்கள்?"); What.ODD -> tr("What is “${t.want.about}”?", "“${t.want.about}” என்றால் என்ன?"); What.AMOUNT -> i?.let { tr("How much ${short(it)}?", "${short(it)} எவ்வளவு?") } ?: tr("How much?", "எவ்வளவு?")
    What.MORE -> tr("What else goes in?", "வேறு என்ன சேர்க்கிறீர்கள்?"); What.SERVES -> tr("How many people does it feed?", "எத்தனை பேருக்கு இது?"); What.NAME -> tr("What do you call it?", "இதன் பெயர் என்ன?")
    What.DOUBT -> i?.let { tr("${inPot(it).replaceFirstChar { c -> c.uppercase() }} is a lot for this pot. Is that right?", "${inPot(it)}, இந்தப் பாத்திரத்துக்கு அதிகம். சரிதானா?") } ?: tr("Is that right?", "சரிதானா?"); What.SAVE -> tr("Shall I save it?", "சேமிக்கவா?"); What.CHANGE -> tr("What shall I change?", "எதை மாற்ற வேண்டும்?") } }
/** Everything read back before the yes. */
private fun whole(t: Told) = tr("${t.name}, for ${num(t.serves ?: 1.0, 1)}: ", "${t.name}, ${num(t.serves ?: 1.0, 1)} பேருக்கு: ") + list(t.items.map { inPot(it) }) + "."

// ---------- the page
/** A recipe told in one's own words, over as many turns as it takes. Nothing is saved before a clear yes. */
@OptIn(ExperimentalLayoutApi::class) @Composable fun RecipeTalkPage() { val n = nav; val app = n.app; val s = n.store; val foods by app.foods.collectAsState(); val prefs by s.prefs.collectAsState(); val speaking by app.speaker.speaking.collectAsState(); val h = app.recipeDraft; val still = LocalStill.current; val scope = rememberCoroutineScope()
    var kept by rememberSaveable { mutableStateOf(h.talk) }; val talk = remember(kept) { kept?.let { runCatching { json.decodeFromString(Talk.serializer(), it) }.getOrNull() } ?: Talk() }; val t = talk.told; val teller by produceState<RecipeTeller?>(null, foods, prefs.glassMl) { value = h.teller(foods, prefs.glassMl) }
    var text by rememberSaveable { mutableStateOf("") }; var open by rememberSaveable { mutableStateOf<String?>(null) }; var asking by rememberSaveable { mutableStateOf<String?>(null) }; var saved by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; val hear = rememberHearing(); val sc = rememberScrollState()
    val room = with(LocalDensity.current) { val k = WindowInsets.ime.getBottom(this); if (k == 0) 9999f else (LocalWindowInfo.current.containerSize.height - k).toDp().value / fontScale }; val tight = room < 460
    /** The pot of this very moment. A button may still hold the functions of an earlier turn, so nothing below may work with [t] as it was drawn. */
    fun now(): Talk = kept?.let { runCatching { json.decodeFromString(Talk.serializer(), it) }.getOrNull() } ?: Talk()
    fun keep(x: Talk) { val j = json.encodeToString(Talk.serializer(), x); h.talk = j; kept = j }
    fun save() { if (saved) return; val k = teller ?: return; val t = now().told; saved = true; n.run { try { val id = newId(); s.put(k.recipe(t), id); s.recipes.first { l -> l.any { it.first == id } }; h.talk = null; if (prefs.speak) app.speaker.say(tr("Saved. ${t.name} is in your kitchen now.", "சேமித்துவிட்டேன். ${t.name} இனி உங்கள் சமையலறையில்.")); if (!still) delay(1100); if (n.now == Page.RecipeTalk) n.replace(Page.RecipeInfo(id)) } finally { saved = false } } }
    /** One turn is over: remember the old pot, say what changed and ask the next thing. */
    fun over(g: Grasped, said: String) { val talk = now(); val t = talk.told; if (g.did.any { it is Did.Save }) return save()
        if (g.did.any { it is Did.Undo }) { val old = talk.past.lastOrNull(); keep(if (old == null) talk.copy(mine = said, reply = tr("There is nothing to undo.", "திரும்பப் பெற ஒன்றுமில்லை.")) else Talk(old.copy(last = emptyList()), said, tr("That is undone.", "திரும்பப் பெறப்பட்டது."), talk.past.dropLast(1))) }
        else { val same = g.told.copy(last = emptyList(), want = t.want) == t.copy(last = emptyList()); val a = if (g.did.any { it is Did.Clear }) tr("The pot is empty again.", "பாத்திரம் மீண்டும் காலி.") else answer(g).ifEmpty { if (same && g.told.want == t.want && said.isNotEmpty()) tr("I did not catch that. Try it in other words.", "புரியவில்லை. வேறு விதமாகச் சொல்லுங்கள்.") else "" }
            keep(Talk(g.told, said, if (g.told.want.what == What.SAVE) listOf(a, whole(g.told)).filter { it.isNotEmpty() }.joinToString(" ") else a, if (same) talk.past else (talk.past + t).takeLast(12))) }
        val x = json.decodeFromString(Talk.serializer(), h.talk!!); scope.launch { sc.scrollTo(0) }; if (prefs.speak) app.speaker.say((x.reply + " " + question(x.told)).trim()) }
    /** Words that were taught to the app before are known here too. */
    fun taught(k: RecipeTeller, g: Grasped): Grasped { var x = g; g.told.odd.forEach { o -> val f = h.words[Foods.norm(o.word)] ?: foods.exact(o.word)?.takeIf { it.isIngredient() }; if (f != null) { val y = k.solve(x.told, o.word, f); x = Grasped(y.told, x.did + y.did) } }; return x }
    fun send(said: String) { if (said.isBlank() || busy || saved) return; open = null; busy = true; scope.launch { try { /* Whoever is quick speaks before the rules are ready. No word may be lost. */ val k = snapshotFlow { teller }.filterNotNull().first(); over(withContext(Dispatchers.Default) { taught(k, k.tell(now().told, said)) }, said.trim()) } finally { busy = false } } }
    fun means(w: String, f: Food) { val k = teller ?: return; h.words[Foods.norm(w)] = f; n.run { app.companion.learn(w, f) }; over(k.solve(now().told, w, f), "$w = ${f.title()}") }
    fun hand(x: Told) { val talk = now(); keep(talk.copy(told = x, past = (talk.past + talk.told).takeLast(12))) }
    LaunchedEffect(n.picked, teller) { val i = n.picked; val k = teller; if (i != null && k != null) { n.picked = null; val w = asking; asking = null; val f = k.food(i.foodId); if (w != null && f != null && now().told.odd.any { it.word == w }) means(w, f) else over(Grasped(k.add(now().told, i), listOf(Did.Added(Put(i)))), i.title()) } }
    DisposableEffect(Unit) { onDispose { if (!saved) app.speaker.stop() } }
    // Only for words the rules do not know. The model may name a thing from the list, and the person decides.
    var idea by remember { mutableStateOf<Pair<String, Food>?>(null) }; val odd = t.want.about.takeIf { t.want.what == What.ODD }; val near = remember(odd, teller) { odd?.let { teller?.maybe(it, 3) }.orEmpty() }
    LaunchedEffect(odd, teller) { val k = teller; val m = app.companion.files(); if (odd == null || k == null || near.isNotEmpty() || m == null) return@LaunchedEffect; try { app.brain.load(m); val a = app.brain.generate("You know the kitchens of South India. Answer with the plain English name of one ingredient and nothing else. If you are not sure, answer: unknown", listOf(tellyum.runtime.Turn(true, "Which cooking ingredient is \"$odd\"?")), most = 12); k.raw.exact(a.trim().trim('.', '"'))?.let { idea = odd to it } } catch (e: tellyum.runtime.AssistantError) {} }

    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Round(Icon.BACK, tr("Back", "பின்")) { n.back() }; Heading(tr("Tell your recipe", "செய்முறையைச் சொல்லுங்கள்"), Modifier.weight(1f)); Round(if (speaking) Icon.STOP else Icon.SOUND, if (speaking) tr("Stop speaking", "பேச்சை நிறுத்து") else if (prefs.speak) tr("Spoken answers are on", "பேசும் பதில்கள் இயக்கத்தில்") else tr("Spoken answers are off", "பேசும் பதில்கள் நிறுத்தப்பட்டுள்ளன"), c = if (prefs.speak) ink.leaf else ink.quiet) { if (speaking) app.speaker.stop() else n.run { s.put(prefs.copy(speak = !prefs.speak), PREFS); n.say(if (!prefs.speak) tr("Answers are spoken now", "பதில்கள் இனி பேசப்படும்") else tr("Answers stay silent", "பதில்கள் எழுத்தில் மட்டும்")) } } }
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth()) { /* The answer must be seen without scrolling, also on a small phone. */ val low = maxHeight < 300.dp; val tall = (maxHeight * if (low) .3f else if (wide()) .26f else .42f).coerceIn(if (low) 64.dp else 84.dp, 270.dp); Column(Modifier.fillMaxSize().verticalScroll(sc).padding(horizontal = 20.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
            if (!tight) PotScene(t, saved, Modifier.fillMaxWidth().height(tall))
            if (talk.mine.isNotEmpty() && !tight && !low) Quiet(tr("You: ", "நீங்கள்: ") + talk.mine)
            Column(Modifier.semantics(true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp)) { if (saved) Title(tr("Saved", "சேமிக்கப்பட்டது")) else { if (talk.reply.isNotEmpty() && !(tight && wide())) Text(talk.reply); Title(question(t)) }; if (t.want.what == What.START) Text(tr("Say it the way you would tell a friend. “Two glasses of water, three bay leaves, a pinch of salt, one tablespoon of turmeric.”", "நண்பரிடம் சொல்வது போலச் சொல்லுங்கள். “ரெண்டு கிளாஸ் தண்ணி, மூணு பிரிஞ்சி இலை, ஒரு சிட்டிகை உப்பு.”"), color = ink.quiet) else if (t.want.what == What.MORE) Quiet(tr("You can also say “no, two onions”, “remove the salt” or how you cook it.", "“இல்ல, ரெண்டு வெங்காயம்”, “உப்பு வேண்டாம்” என்றும் சொல்லலாம். எப்படிச் சமைப்பது என்றும் சொல்லலாம்.")) else if (t.want.what == What.SERVES) Quiet(tr("Then I can count one serving.", "அப்போதுதான் ஒரு பரிமாறலைக் கணக்கிட முடியும்.")) }
            if (!saved) Answers(t, near.ifEmpty { listOfNotNull(idea?.takeIf { it.first == odd }?.second) }, teller, { send(it) }, { w, f -> means(w, f) }, { w -> asking = w; n.go(Page.Search("cook")) }) { x, said -> over(Grasped(x, emptyList()), said) }
            if (busy) Busy()
            if (t.pot.isNotEmpty() || talk.past.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { if (talk.past.isNotEmpty()) Soft(tr("Undo", "திரும்பப் பெறு")) { over(Grasped(now().told, listOf(Did.Undo)), "") }; if (t.pot.isNotEmpty()) Soft(tr("Start over", "முதலிலிருந்து")) { over(Grasped(Told(), listOf(Did.Clear)), "") } }
            val k = teller; if (k != null && t.pot.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Heading(tr("In the pot", "பாத்திரத்தில்")); if (t.pot.any { it.how.guessed && it.how != How.OPEN }) Quiet(tr("≈ is my guess. Touch it to change the amount.", "≈ என் யூகம். தொட்டு அளவை மாற்றலாம்."))
                t.pot.forEach { p -> key(p.item.id) { InPot(p.item, p.how.guessed, p.how == How.OPEN, open == p.item.id, k.food(p.item.foodId), { open = if (open == p.item.id) null else p.item.id }, { hand(k.touch(now().told, it)) }) { hand(k.drop(now().told, p.item.id)) } } }
                Soft(tr("Add from the list", "பட்டியலிலிருந்து சேர்"), Modifier.fillMaxWidth(), Icon.PLUS) { asking = null; n.go(Page.Search("cook")) }; Facts(t, k) { hand(it) } }
            Soft(tr("Type it in a form instead", "படிவத்தில் தட்டச்சு செய்கிறேன்"), Modifier.fillMaxWidth(), Icon.EDIT) { if (k != null && t != Told()) { h.value = k.recipe(t).copy(servings = t.serves ?: 4.0); h.key = Page.RecipeEdit().toString() }; n.replace(Page.RecipeEdit()) } } }
        Box(Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 10.dp)) { TellBar(text, { text = it }, hear, false, tight, tr("2 onions, a pinch of salt", "2 வெங்காயம், ஒரு சிட்டிகை உப்பு"), tr("Your recipe", "உங்கள் செய்முறை"), { if (busy || saved) text = it else send(it) }) { if (!busy && !saved) { send(text); text = "" } } } } }

/** Answers one can touch instead of saying them. */
@OptIn(ExperimentalLayoutApi::class) @Composable private fun Answers(t: Told, near: List<Food>, k: RecipeTeller?, send: (String) -> Unit, means: (String, Food) -> Unit, look: (String) -> Unit, set: (Told, String) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { val w = t.want.about; if (k != null) when (t.want.what) {
    What.ODD -> { near.forEach { f -> Chip(f.title(), false) { means(w, f) } }; Chip(tr("Look in the list", "பட்டியலில் தேடு"), false) { look(w) }; Chip(tr("Leave it out", "விட்டுவிடு"), false) { set(k.forget(t, w), tr("Leave it out", "விட்டுவிடு")) } }
    What.AMOUNT -> { val i = t.items.firstOrNull { it.id == w }; val f = k.food(i?.foodId); if (i != null && f != null) amounts(f).forEach { (a, u) -> val g = Nutrition.grams(f, a, u); if (g != null) Chip(measure(a, u), false) { set(k.touch(t, i.copy(amount = a, unit = u, grams = g)), measure(a, u)) } }; Chip(tr("You guess", "நீங்களே சொல்லுங்கள்"), false) { send("you guess") } }
    What.MORE -> Chip(tr("That is all", "அவ்வளவுதான்"), true) { send("that is all") }
    What.SERVES -> { listOf(1, 2, 4, 6, 8).forEach { x -> Chip("$x", false) { set(k.with(t, serves = x.toDouble()), "$x") } }; Chip(tr("You guess", "நீங்களே சொல்லுங்கள்"), false) { send("you guess") } }
    What.NAME -> Chip(tr("You choose", "நீங்களே வையுங்கள்"), false) { send("you guess") }
    What.DOUBT -> { Chip(tr("Yes, right", "ஆம், சரி"), false) { send("yes") }; Chip(tr("No, change it", "இல்லை, மாற்று"), false) { send("no") } }
    What.SAVE -> { Main(tr("Yes, save it", "ஆம், சேமி")) { send("yes") }; Soft(tr("Change something", "மாற்ற வேண்டும்"), Modifier.heightIn(min = 54.dp)) { send("no") } }
    else -> {} } }
/** A few amounts that are usual for such a thing. */
private fun amounts(f: Food): List<Pair<Double, String>> { val piece = listOf("piece", "medium").firstOrNull { f.gramsOf(it) != null }; return if (piece != null && f.cat != "grain" && f.cat != "legume") listOf(1.0, 2.0, 3.0, 5.0).map { it to piece } else if (f.cat == "oil" || f.cat == "condiment") listOf(1.0 to "tsp", 1.0 to "tbsp", 2.0 to "tbsp") else if (f.gramsOf("cup") != null) listOf(.5 to "cup", 1.0 to "cup", 2.0 to "cup") else listOf(100.0 to "g", 250.0 to "g", 500.0 to "g") }

/** One thing in the pot. Touched, it shows its amount for changing. */
@Composable fun InPot(i: MealItem, guess: Boolean, ask: Boolean, open: Boolean, f: Food?, toggle: () -> Unit, change: (MealItem) -> Unit, remove: () -> Unit) = Column(Modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(10.dp)) { Row(Modifier.fillMaxWidth().tap(onClick = toggle), verticalAlignment = Alignment.CenterVertically) { Dish(i.look, 44.dp)
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Text(i.title()); if (ask) Text(tr("How much?", "எவ்வளவு?"), color = ink.turmeric, style = Type.small) else Quiet((if (guess) "≈ " else "") + portion(i.amount, i.unit) + if (i.unit == "g") "" else ", ${grams(i.grams)}") }; Round(Icon.CLOSE, tr("Remove ${i.name}", "${i.title()} நீக்கு"), c = ink.quiet, onClick = remove) }; if (open) Amount(f, i, change) }

/** Name, servings, weight and steps: all of it can be said, and all of it can be touched. */
@Composable private fun Facts(t: Told, k: RecipeTeller, set: (Told) -> Unit) { var open by rememberSaveable { mutableStateOf(false) }; val s = t.serves
    if (s != null && t.pot.none { it.how == How.OPEN }) { val x = Kitchen.serving("", k.recipe(t)); Row(Modifier.fillMaxWidth().background(ink.raised, RoundedCornerShape(18.dp)).padding(16.dp).semantics(true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text(num(x.total[Nutrient.KCAL]), color = ink.turmeric, style = Type.title); Text(tr("kcal in one serving, about ${num(x.grams)} g", "கலோரி ஒரு பரிமாறலில், சுமார் ${num(x.grams)} கி"), Modifier.weight(1f), style = Type.small) } }
    Entry(tr("Name, servings, steps", "பெயர், பரிமாறல், முறை"), listOfNotNull(t.name.ifBlank { null }, s?.let { tr("for ${num(it, 1)}", "${num(it, 1)} பேருக்கு") }, t.cooked?.let { tr("${num(it)} g cooked", "சமைத்த பின் ${num(it)} கி") }, t.steps.size.takeIf { it > 0 }?.let { tr(many(it, "step"), "$it படிகள்") }).joinToString().ifEmpty { tr("You can say these too", "இவற்றையும் சொல்லலாம்") }, Icon.EDIT) { open = !open }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Field(t.name, { set(k.with(t, name = it.take(80))) }, tr("Name", "பெயர்"), hint = tr("Amma's sambar", "அம்மாவின் சாம்பார்"))
        var sv by remember(s) { mutableStateOf(s?.let { num(it, 1) } ?: "") }; Field(sv, { sv = it; it.toDoubleOrNull()?.takeIf { v -> v in .5..100.0 }?.let { v -> set(k.with(t, serves = v)) } }, tr("How many does it feed?", "எத்தனை பேருக்கு?"), number = true)
        var y by remember { mutableStateOf(t.cooked?.let { num(it).replace(",", "") } ?: "") }; val v = y.toDoubleOrNull(); val bad = v != null && (v < t.grams * .15 || v > t.grams * 12); Field(y, { y = it; val c = it.toDoubleOrNull(); if (c == null || c >= t.grams * .15 && c <= t.grams * 12) set(k.with(t, cooked = c)) }, tr("Weight after cooking (optional)", "சமைத்த பின் எடை (விருப்பம்)"), number = true, suffix = "g", hint = tr("Raw it is ${num(t.grams)}", "பச்சையாக ${num(t.grams)}"), error = if (bad) tr("That does not fit ${num(t.grams)} g of ingredients", "${num(t.grams)} கி பொருட்களுக்கு இது பொருந்தவில்லை") else null)
        Heading(tr("Cooking steps (optional)", "சமைக்கும் முறை (விருப்பம்)")); Tall(t.steps.joinToString("\n"), { x -> set(k.with(t, steps = if (x.isBlank()) emptyList() else x.take(4000).lines())) }, tr("Pressure cook the dal for 3 whistles.", "பருப்பை 3 விசில் வேகவைக்கவும்."), tr("Cooking steps", "சமைக்கும் முறை")) } }

// ---------- the pot
private enum class Bit { GRAIN, RING, LEAF, CHUNK, SPECK, DROP }
/** Colour and shape of a thing in the pot. */
private fun bit(i: MealItem): Pair<Color, Bit> { val id = i.foodId.orEmpty()
    fun has(vararg w: String) = w.any { it in id }
    return when {
    has("coconut_milk", "milk", "curd", "yogurt", "cream") -> Color(0xFFF6EFDD) to Bit.DROP; id == "water" -> Color(0xFF9CC9DB) to Bit.DROP; has("oil", "ghee", "butter") -> Color(0xFFF2C14A) to Bit.DROP; has("turmeric") -> Color(0xFFF0A81C) to Bit.SPECK; has("green_chilli", "capsicum", "beans", "peas", "ladies_finger", "drumstick") -> Color(0xFF5E9A3C) to Bit.CHUNK; has("chilli") -> Color(0xFFC5321F) to Bit.SPECK
    has("onion", "shallot") -> Color(0xFFC77C9B) to Bit.RING; has("tomato") -> Color(0xFFDB4A32) to Bit.CHUNK; has("leaves", "leaf", "keerai", "spinach", "mint", "coriander_l") -> Color(0xFF3F8A3D) to Bit.LEAF; has("carrot", "pumpkin") -> Color(0xFFE98A2E) to Bit.CHUNK; has("potato", "ginger", "garlic", "paneer", "radish", "cauliflower") -> Color(0xFFEBD9A0) to Bit.CHUNK; has("brinjal", "beetroot") -> Color(0xFF7A3B6B) to Bit.CHUNK; has("salt", "sugar", "rava", "maida", "flour") -> Color(0xFFF7F3EA) to Bit.SPECK
    has("rice", "pori") -> Color(0xFFF7F0DC) to Bit.GRAIN; has("coconut") -> Color(0xFFFBF6E8) to Bit.CHUNK; has("dal", "gram", "chana", "moong") -> Color(0xFFE8B23C) to Bit.GRAIN; has("mustard", "pepper", "clove", "tamarind", "cinnamon", "tea") -> Color(0xFF5A3420) to Bit.SPECK; has("egg") -> Color(0xFFFBEFD0) to Bit.CHUNK; has("chicken", "mutton", "fish", "prawn", "meat") -> Color(0xFFC98B66) to Bit.CHUNK; else -> (if (i.grams < 20) Color(0xFF9A6A35) else Color(0xFFD9A85B)) to if (i.grams < 20) Bit.SPECK else Bit.CHUNK } }
private class Piece(val x: Float, val y: Float, val turn: Float, val size: Float, val c: Color, val kind: Bit, val new: Boolean, val late: Float)
/** A glass pot on dark wood. It fills with what was understood; nothing is drawn anew while nothing moves. */
@Composable private fun PotScene(t: Told, saved: Boolean, m: Modifier) { val still = LocalStill.current; val pot = t.pot.filter { it.how != How.OPEN }; val fall = remember { Animatable(1f) }; val sum = pot.sumOf { it.item.grams }; val level by animateFloatAsState(if (pot.isEmpty()) 0f else (.14f + .74f * (1 - kotlin.math.exp(-sum / 1100)).toFloat()), if (still) snap() else spring(.7f, 60f), label = "level")
    val mark = pot.map { it.item.id to it.item.grams }; LaunchedEffect(mark) { if (still || mark.isEmpty()) fall.snapTo(1f) else { fall.snapTo(0f); fall.animateTo(1f, tween(1900, easing = LinearEasing)) } }; val steam = remember { Animatable(0f) }; LaunchedEffect(saved) { if (saved && !still) steam.animateTo(1f, tween(1100)) else steam.snapTo(0f) }
    val bits = remember(mark) { val fresh = t.last.toSet(); var at = 0; pot.flatMap { p -> val (c, kind) = bit(p.item); val r = kotlin.random.Random(p.item.id.hashCode()); val n = if (kind == Bit.DROP) 5 else (2 + kotlin.math.sqrt(p.item.grams) * if (kind == Bit.GRAIN) 2.2 else if (kind == Bit.SPECK) 4.0 else .5).toInt().coerceIn(3, if (kind == Bit.GRAIN) 46 else if (kind == Bit.SPECK) 22 else 9); val late = if (p.item.id in fresh) at++ else 0
        List(n) { Piece(r.nextFloat(), r.nextFloat(), r.nextFloat() * 360, .8f + r.nextFloat() * .4f, c, kind, p.item.id in fresh, late.coerceAtMost(6) * .07f + r.nextFloat() * .14f) } } }
    val broth = remember(mark) { var a = 0.0; var r = 0.0; var g = 0.0; var b = 0.0; pot.forEach { p -> val (c, _) = bit(p.item); val id = p.item.foodId.orEmpty(); val w = p.item.grams * when { id == "water" -> .12; "onion" in id -> .4; id == "turmeric" -> 26.0; "chilli_powder" in id || "powder" in id || "masala" in id -> 14.0; id == "tamarind" -> 7.0; id == "salt" -> .1; "tomato" in id -> 1.6; else -> 1.0 }; a += w; r += c.red * w; g += c.green * w; b += c.blue * w }; if (a <= 0) Color(0xFF9CC9DB) else Color((r / a).toFloat(), (g / a).toFloat(), (b / a).toFloat()) }
    val words = if (pot.isEmpty()) tr("An empty pot", "காலிப் பாத்திரம்") else tr("A pot with ${many(pot.size, "ingredient")}, ${num(sum)} g", "${pot.size} பொருட்கள் உள்ள பாத்திரம், ${num(sum)} கி")
    Wood(m.semantics(true) { contentDescription = words }) { Canvas(Modifier.fillMaxSize()) { val f = fall.value; val hgt = size.height * .66f; val wid = minOf(hgt * 1.75f, size.width * .72f); val x0 = (size.width - wid) / 2; val y0 = size.height * .22f; val x1 = x0 + wid; val y1 = y0 + hgt; val ry = hgt * .085f; val round = hgt * .34f; val thin = 2.dp.toPx()
        drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent), Offset(size.width / 2, y1), wid * .62f), Offset(x0 - wid * .12f, y1 - ry * 1.4f), Size(wid * 1.24f, ry * 3f))
        for (k in listOf(-1, 1)) drawArc(Color(0xFFD8A24A), if (k < 0) 90f else 270f, 180f, false, Offset(if (k < 0) x0 - hgt * .15f else x1 - hgt * .15f, y0 + hgt * .16f), Size(hgt * .3f, hgt * .24f), style = Stroke(hgt * .045f, cap = StrokeCap.Round))
        val body = Path().apply { moveTo(x0, y0); lineTo(x0, y1 - round); quadraticTo(x0, y1, x0 + round, y1); lineTo(x1 - round, y1); quadraticTo(x1, y1, x1, y1 - round); lineTo(x1, y0); close() }; drawPath(body, Color.White.copy(alpha = .10f)); drawOval(Color.Black.copy(alpha = .22f), Offset(x0, y0 - ry), Size(wid, ry * 2))
        val top = y1 - hgt * .95f * level; val swell = kotlin.math.sin(f * 22f) * (1 - f) * hgt * .035f
        fun place(p: Piece): Offset { val inset = .07f + .1f * p.y * p.y; return Offset(x0 + wid * (inset + (1 - 2 * inset) * p.x), top + ry * .3f + (y1 - top - hgt * .09f - ry * .3f).coerceAtLeast(0f) * p.y) }
        fun paint(p: Piece, at: Offset, a: Float) { val u = hgt * .05f * p.size; rotate(p.turn, at) { when (p.kind) { Bit.GRAIN -> drawOval(p.c.copy(alpha = a), at - Offset(u * .62f, u * .26f), Size(u * 1.24f, u * .52f)); Bit.RING -> { drawCircle(p.c.copy(alpha = a), u * 1.3f, at, style = Stroke(u * .42f)); drawCircle(Color.White.copy(alpha = a * .5f), u * .75f, at, style = Stroke(u * .2f)) }
            Bit.LEAF -> { drawPath(Path().apply { moveTo(at.x - u * 1.7f, at.y); quadraticTo(at.x, at.y - u * 1.3f, at.x + u * 1.7f, at.y); quadraticTo(at.x, at.y + u * 1.3f, at.x - u * 1.7f, at.y) }, p.c.copy(alpha = a)); drawLine(Color.White.copy(alpha = a * .35f), at - Offset(u * 1.4f, 0f), at + Offset(u * 1.4f, 0f), thin * .5f) }
            Bit.CHUNK -> { drawRoundRect(p.c.copy(alpha = a), at - Offset(u * 1.15f, u * .9f), Size(u * 2.3f, u * 1.8f), CornerRadius(u * .6f)); drawRoundRect(Color.White.copy(alpha = a * .22f), at - Offset(u * .8f, u * .65f), Size(u * 1.2f, u * .45f), CornerRadius(u * .3f)) }; Bit.SPECK -> drawCircle(p.c.copy(alpha = a), u * .24f, at); Bit.DROP -> drawCircle(p.c.copy(alpha = a), u * .6f, at) } } }
        if (level > .01f) clipPath(body) { val wave = Path().apply { moveTo(x0, top); quadraticTo(x0 + wid * .25f, top + swell, x0 + wid / 2, top); quadraticTo(x0 + wid * .75f, top - swell, x1, top); lineTo(x1, y1); lineTo(x0, y1); close() }; drawPath(wave, Brush.verticalGradient(listOf(broth.copy(alpha = .86f), lerp(broth, Color(0xFF3A1D0C), .34f).copy(alpha = .94f)), top, y1)); drawOval(lerp(broth, Color.White, .22f).copy(alpha = .8f), Offset(x0 + thin, top - ry * .8f), Size(wid - 2 * thin, ry * 1.6f))
            bits.forEach { p -> if (!p.new || f >= 1f) { if (p.kind != Bit.DROP) paint(p, place(p), .95f) } } }
        if (f < 1f) bits.forEach { p -> if (p.new) { val q = ((f - p.late) / .42f).coerceIn(0f, 1f); if (q > 0f) { val to = place(p); val from = -hgt * .15f; val y = if (q < .8f) from + (to.y - from) * (q / .8f) * (q / .8f) else to.y - kotlin.math.sin((q - .8f) / .2f * 3.1416f) * hgt * .04f; paint(p, Offset(to.x, y), if (p.kind == Bit.DROP) (1 - q) * .95f else .95f) } } }
        drawPath(body, Color.White.copy(alpha = .34f), style = Stroke(thin)); drawRoundRect(Color.White.copy(alpha = .26f), Offset(x0 + wid * .06f, y0 + hgt * .14f), Size(wid * .028f, hgt * .5f), CornerRadius(wid)); drawOval(Color(0xFFD8A24A), Offset(x0 - thin, y0 - ry), Size(wid + 2 * thin, ry * 2), style = Stroke(hgt * .03f))
        val s = steam.value; if (s > 0f) for (k in -1..1) { val cx = size.width / 2 + k * wid * .22f; val rise = s * size.height * .3f; drawPath(Path().apply { moveTo(cx, y0 - rise * .3f); cubicTo(cx - hgt * .09f, y0 - rise * .6f, cx + hgt * .09f, y0 - rise * .8f, cx, y0 - rise * 1.2f) }, Color.White.copy(alpha = kotlin.math.sin(s * 3.1416f) * .6f), style = Stroke(hgt * .035f, cap = StrokeCap.Round)) } } } }
