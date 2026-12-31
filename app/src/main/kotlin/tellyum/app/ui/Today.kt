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
import tellyum.app.*
import tellyum.app.ai.*
import tellyum.app.data.*
import tellyum.core.*
import tellyum.core.Target

/** Pictures of dishes, kept while the app is open. */
object Art { private val have = android.util.LruCache<String, ImageBitmap>(48)
    @Composable fun get(name: String): ImageBitmap? { val c = LocalContext.current; return key(name) { produceState(have[name], name) { if (value == null) value = withContext(Dispatchers.IO) { load(c, name) ?: load(c, if (name.startsWith("photo:")) "biscuit" else "plate") } }.value } }
    private fun load(c: android.content.Context, n: String): ImageBitmap? = have[n] ?: runCatching { (if (n.startsWith("photo:")) android.graphics.BitmapFactory.decodeFile(java.io.File(c.filesDir, "photos/" + java.io.File(n.substring(6)).name).path) else c.assets.open("dishes/$n.webp").use { android.graphics.BitmapFactory.decodeStream(it) }).asImageBitmap() }.getOrNull()?.also { have.put(n, it) } }
@Composable fun Dish(look: String, size: Dp, m: Modifier = Modifier) { val b = Art.get(look); Box(m.size(size)) { if (b != null) /* A packet is shown as it is. */ if (look.startsWith("photo:")) Box(Modifier.fillMaxSize().padding(size * .04f), Alignment.Center) { val w = b.width.toFloat() / b.height.coerceAtLeast(1); Image(b, null, Modifier.aspectRatio(w.coerceIn(.4f, 2.5f), w < 1).clip(RoundedCornerShape(size * .1f)), contentScale = ContentScale.Crop) } else Image(b, null, Modifier.fillMaxSize()) } }

/** The table under the leaf, also used where food is laid out on other pages. */
@Composable fun Wood(m: Modifier = Modifier, corner: Dp = 22.dp, content: @Composable BoxScope.() -> Unit) { val b = Art.get("table"); Box(m.clip(RoundedCornerShape(corner)).background(Color(0xFF33201A))) { if (b != null) Image(b, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop); content() } }
/** Tells the frame whether the dark wood lies under the clock at the moment. */
@Composable fun LightClock(key: String, sc: ScrollState, edge: Dp) { val n = nav; val px = with(LocalDensity.current) { edge.toPx() }; LaunchedEffect(sc, px) { snapshotFlow { sc.value < px }.collect { n.tops[key] = it } }; DisposableEffect(key) { onDispose { n.tops.remove(key) } } }
@Composable fun wide() = LocalDensity.current.fontScale > 1.3f
/** Two things in one line would squeeze each other: large letters, or a narrow phone. */
@Composable fun narrow() = wide() || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 350

/** Where the dishes stand on the leaf, best places first: x and y from 0 to 1, and a size. The big thing lies near the diner, small bowls along the top, drinks beside the leaf. */
private val PLACES = listOf(Triple(.46f, .70f, .40f), Triple(.44f, .27f, .31f), Triple(.68f, .28f, .30f), Triple(.74f, .68f, .33f), Triple(.24f, .44f, .27f), Triple(.24f, .73f, .25f), Triple(.60f, .48f, .25f), Triple(.87f, .45f, .25f))
private val DRINKS = setOf("coffee", "tea", "milk", "buttermilk", "juice", "water", "soda"); private val BIG = setOf("rice", "biryani", "colourrice", "curdrice", "dosa", "idli", "pongal", "upma", "chapati", "parotta", "poori", "noodles", "pizza", "uttapam", "idiyappam", "puttu", "appam", "kali", "burger", "sandwich")

/** The day, drawn: a banana leaf from above with everything on it that was written down. */
/** On a small screen the picture leaves room for the words. */ @Composable fun sceneHeight(most: Dp, share: Float = .42f): Dp = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * share).toDp() }.coerceIn(200.dp, most)

/** The greeting stands above the leaf, also in large letters. */ @Composable private fun greetingRoom(): Dp = maxOf(62.dp, WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp + with(LocalDensity.current) { Type.heading.lineHeight.toDp() })
@Composable private fun leafHeight(): Dp = sceneHeight(320.dp) + greetingRoom() - 62.dp
@Composable fun LeafScene(meals: List<Pair<String, Meal>>, m: Modifier = Modifier, open: (String) -> Unit) { val n = nav; val still = LocalStill.current; val leaf = Art.get("leaf"); val table = Art.get("table")
    val all = remember(meals) { meals.flatMap { (id, x) -> x.items.map { id to it } } }
    // The newest things are the ones to see; the same dish twice is drawn once.
    val shown = remember(all) { val l = all.asReversed().distinctBy { it.second.look }.take(10); val drinks = l.filter { it.second.look in DRINKS }.take(2); val food = l.filter { it !in drinks }.take(PLACES.size).asReversed().sortedByDescending { it.second.look in BIG }; food to drinks }
    val h = remember { hour() }; val light = when (h) { in 5..9 -> Color(0x26FFD08A); in 10..15 -> Color(0x00000000); in 16..18 -> Color(0x33FF9A4D); else -> Color(0x4D0B1C3A) }
    val unroll = remember { Animatable(if (still || n.app.leafSeen == today()) 1f else 0f) }; LaunchedEffect(leaf) { if (leaf != null) { unroll.animateTo(1f, tween(700, easing = FastOutSlowInEasing)); n.app.leafSeen = today() } }
    val words = if (all.isEmpty()) tr("A bare leaf. Nothing logged yet.", "வெறும் இலை. இன்னும் எதுவும் பதிவாகவில்லை.") else tr("On the leaf: ", "இலையில்: ") + all.joinToString { it.second.title() }
    BoxWithConstraints(m.fillMaxWidth().height(leafHeight()).clipToBounds().semantics { contentDescription = words }) { val w = maxWidth; val head = greetingRoom(); val lw = minOf(w * 1.02f, 470.dp, (maxHeight - head - 4.dp) * 1.44f); val lh = lw / 1.44f; val x0 = (w - lw) / 2; val y0 = head + (maxHeight - head - lh) / 2
        if (table != null) Image(table, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Box(Modifier.fillMaxSize().background(Color(0xFF33201A)))
        if (leaf != null) Image(leaf, null, Modifier.offset(x0, y0).size(lw, lh).drawWithContent { val r = unroll.value; clipRect(right = size.width * r) { this@drawWithContent.drawContent() }; if (r < 1f) { val c = size.width * r; drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF2E6B1F), Color(0xFF8CC765), Color(0xFF24551A)), c - 16.dp.toPx(), c + 16.dp.toPx()), Offset(c - 16.dp.toPx(), size.height * .06f), Size(32.dp.toPx(), size.height * .88f), androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())) } })
        shown.first.forEachIndexed { i, (id, it) -> val (px, py, s) = PLACES[i]; key(it.id) { Served(it, lw * s, x0 + lw * px, y0 + lh * py, it.id in n.landed, i, unroll.value > .95f) { open(id) } } }
        shown.second.forEachIndexed { i, (id, it) -> key(it.id) { Served(it, lw * .24f, x0 + lw * (if (i == 0) .92f else .08f), y0 + lh * (if (i == 0) .10f else .13f), it.id in n.landed, 8 + i, true) { open(id) } } }
        Box(Modifier.fillMaxSize().background(light)); Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(0x99120A06), Color.Transparent)))) }
    LaunchedEffect(n.landed) { if (n.landed.isNotEmpty()) { delay(2500); n.landed = emptySet() } } }

/** A dish drops onto the leaf, settles, and is felt. */
@Composable private fun Served(i: MealItem, size: Dp, cx: Dp, cy: Dp, lands: Boolean, order: Int, ready: Boolean, click: () -> Unit) { val still = LocalStill.current; val y = remember { Animatable(if (lands && !still) 1f else 0f) }; val h = LocalHapticFeedback.current; val view = LocalView.current
    LaunchedEffect(Unit) { if (y.value > 0) { delay(120L + order * 90); launch { delay(190); h.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick) }; y.animateTo(0f, spring(0.55f, 380f)) } }
    val hot = lands && !still && i.look in setOf("idli", "rice", "sambar", "rasam", "coffee", "tea", "pongal", "upma", "biryani", "dosa", "porridge"); val steam = remember { Animatable(0f) }; if (hot) LaunchedEffect(Unit) { delay(700); steam.animateTo(1f, tween(2600, easing = LinearEasing)) }
    val pack = i.look.startsWith("photo:"); /* A packet fills its square and a dish does not: it is drawn smaller, with its corners, and nothing steams from it. */ val big = if (pack) size * .72f else size
    if (ready || lands) Dish(i.look, big, Modifier.offset(cx - big / 2, cy - big / 2).graphicsLayer { val v = y.value; translationY = -v * 190.dp.toPx(); scaleX = 1 + v * .45f; scaleY = 1 + v * .45f; alpha = (1.2f - v).coerceIn(0f, 1f) }.clip(if (pack) RoundedCornerShape(12.dp) else CircleShape).clickable(onClickLabel = tr("Open the meal", "உணவைத் திற"), onClick = click).semantics { contentDescription = i.title() }.drawWithContent { drawContent(); val s = steam.value; if (!pack && s > 0f && s < 1f) for (k in -1..1) { val p = Path(); val x = this.size.width * (.5f + k * .13f); val b = this.size.height * (.42f - s * .22f); p.moveTo(x, b); p.cubicTo(x + 9f * k + 8, b - 18, x - 12, b - 34, x + 5, b - 58); drawPath(p, Color.White.copy(alpha = .32f * Math.sin(s * Math.PI).toFloat()), style = Stroke(5f, cap = StrokeCap.Round)) } }) }

@Composable fun TodayPage() { val n = nav; val day = rememberToday(); val s = n.store; val rec by remember(day) { s.days(day, day) }.collectAsState(null); val profile by s.profile.collectAsState(); val targets by s.targets.collectAsState(); val prefs by s.prefs.collectAsState(); val mem by s.memories.collectAsState(); val diets by s.diets.collectAsState(); val planned = remember(diets, day) { Plans.on(diets, day)?.second?.let { it.to == null || day <= it.to!! } == true }
    val list = rec; val meals = remember(list) { list.orEmpty().mapNotNull { r -> (r.body as? Meal)?.let { r.id to it } } }; val total = remember(meals) { Nutrition.of(meals.flatMap { it.second.items }) }; val goal = remember(targets, day) { s.targetOn(day) }; val water = list.orEmpty().sumOf { (it.body as? Water)?.ml ?: 0 }; val moves = list.orEmpty().mapNotNull { it.body as? Activity }
    val sc = rememberScrollState(); LightClock(Page.Today.toString(), sc, leafHeight() - 40.dp)
    Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize().verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) {
        Box { LeafScene(meals) { n.go(Page.MealInfo(it)) }; Column(Modifier.graphicsLayer { alpha = (1f - sc.value / 18.dp.toPx()).coerceIn(0f, 1f) }.statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) { val h = hour(); val hi = when (h) { in 4..11 -> tr("Good morning", "காலை வணக்கம்"); in 12..16 -> tr("Good afternoon", "மதிய வணக்கம்"); else -> tr("Good evening", "மாலை வணக்கம்") }; Text(if (profile.name.isBlank()) hi else "$hi, ${profile.name}", Modifier.semantics { heading() }, color = Color.White, style = Type.heading) } }
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 28.dp), Arrangement.spacedBy(22.dp)) {
            UpdateCard()
            if (list != null) { BellCard(); PlanNow(day); CompareCard(day); WeekCard(day); PillCard(day); StepCard(day) }
            if (list != null && meals.isEmpty() && !planned) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Heading(tr("What was the first thing you ate?", "முதலில் என்ன சாப்பிட்டீர்கள்?")); Quiet(tr("Say it the way you would tell a friend, like “3 idlis with sambar”.", "நண்பரிடம் சொல்வது போலச் சொல்லுங்கள்: “3 இட்லி, சாம்பார்”.")); Main(tr("Tell", "சொல்லுங்கள்")) { n.tell = true } }
            else Energy(total, goal, rememberFoot(day)?.room ?: 0)
            if (goal == null && list != null) Entry(tr("Set your goals", "இலக்குகளை அமைக்கவும்"), tr("Takes a minute. You can also go without.", "ஒரு நிமிடம் போதும். இல்லாமலும் பயன்படுத்தலாம்."), Icon.GOAL) { n.go(Page.Goals) }
            val ripe = mem.firstOrNull { Memories.ripe(it.second) }; if (ripe != null) Suggestion(ripe.first, ripe.second)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                Column(Modifier.weight(1f).fillMaxHeight().tap(shape = RoundedCornerShape(22.dp)) { n.go(Page.Water) }.background(ink.raised).padding(16.dp), Arrangement.spacedBy(8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(tr("Water", "தண்ணீர்"), Modifier.weight(1f), style = Type.small, color = ink.quiet); Round(Icon.PLUS, tr("Add a glass", "ஒரு கிளாஸ் சேர்"), fill = ink.lake.copy(alpha = .16f), c = ink.lake) { n.run { val id = s.put(Water(day, System.currentTimeMillis(), prefs.glassMl)); n.say(tr("${prefs.glassMl} ml of water", "${prefs.glassMl} மி.லி தண்ணீர்"), tr("Undo", "திரும்பப் பெறு")) { s.delete(id) } } } }; Text(tr("${num(water / 1000.0, 2)} l", "${num(water / 1000.0, 2)} லி"), style = Type.title); Bar(if (goal != null) water / goal.waterMl.toFloat() else 0f, ink.lake); if (goal != null) Quiet(tr("of ${num(goal.waterMl / 1000.0, 2)} l", "இலக்கு ${num(goal.waterMl / 1000.0, 2)} லி")) }
                Column(Modifier.weight(1f).fillMaxHeight().tap(shape = RoundedCornerShape(22.dp)) { n.go(Page.Moves) }.background(ink.raised).padding(16.dp), Arrangement.spacedBy(8.dp)) { Row(Modifier.defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(tr("Movement", "உடல் இயக்கம்"), Modifier.weight(1f), style = Type.small, color = ink.quiet); Sign(Icon.WALK, ink.turmeric) }; Text(tr("${moves.sumOf { it.minutes }} min", "${moves.sumOf { it.minutes }} நிமி"), style = Type.title); Quiet(moves.lastOrNull()?.let { moveName(it.kind) } ?: tr("Add a walk", "நடையைச் சேர்")) } }
            if (meals.isNotEmpty()) Column { Heading(tr("Meals", "உணவுகள்"), Modifier.padding(bottom = 6.dp)); meals.sortedBy { it.second.type.ordinal * 100_000_000_000_000 + it.second.time }.forEach { (id, m) -> MealRow(m) { n.go(Page.MealInfo(id)) } } }
        } }; ClockGround(sc, leafHeight() - 40.dp); BendSheets() } }
@Composable fun rememberToday(): Int { var d by remember { mutableIntStateOf(today()) }; androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { d = today(); onPauseOrDispose { } }; LaunchedEffect(Unit) { while (true) { delay(60_000); d = today() } }; return d }

/** Once the picture on top has scrolled away, the clock stands on plain ground and nothing slides under it. */
@Composable fun ClockGround(sc: ScrollState, edge: Dp) { val px = with(LocalDensity.current) { edge.toPx() }; val on by remember(sc, px) { derivedStateOf { sc.value >= px } }; val a by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "clock")
    /* Over a picture a scrolled title would run through the clock: a dark veil keeps them apart. */ Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).graphicsLayer { alpha = (sc.value / 20.dp.toPx()).coerceIn(0f, 1f) * (1f - a) }.background(Brush.verticalGradient(0f to Color(0xF20B120E), .72f to Color(0xE60B120E), 1f to Color(0x990B120E))))
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).graphicsLayer { alpha = a }.background(ink.ground)) }
/** The number of the day and the four bars. [room]: what walking adds to the goal today. */
@Composable fun Energy(t: Total, g: Target?, room: Int = 0) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Column(Modifier.semantics(true) { }) { Text(num(t[Nutrient.KCAL]), style = Type.number); val all = (g?.kcal ?: 0) + room; val left = g?.let { all - t[Nutrient.KCAL] }; Quiet((if (t.atLeast(Nutrient.KCAL)) tr("at least, ", "குறைந்தது, ") else "") + when { left == null -> tr("kcal so far", "கலோரி இதுவரை"); left >= 0 -> tr("kcal so far, ${num(left)} left of ${num(all)}", "கலோரி, ${num(all)}-ல் ${num(left)} மீதம்"); else -> tr("kcal so far, ${num(-left)} over your ${num(all)}", "கலோரி, ${num(all)}-ஐ விட ${num(-left)} அதிகம்") } + if (room > 0 && g != null) tr(". Walking added ${num(room)}.", ". நடை சேர்த்தது ${num(room)}.") else "") }
    Macros(t, g) } }
@Composable fun Macros(t: Total, g: Target?) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { listOf(Triple(Nutrient.PROTEIN, g?.protein, ink.chilli), Triple(Nutrient.CARBS, g?.carbs, ink.gold), Triple(Nutrient.FAT, g?.fat, ink.lake), Triple(Nutrient.FIBRE, g?.fibre, ink.fibre)).forEach { (n, goal, c) -> Column(Modifier.semantics(true) { }, Arrangement.spacedBy(5.dp)) { Row(Modifier.fillMaxWidth()) { Text(nutrientName(n), Modifier.weight(1f), style = Type.small); Text(value(t, n) + if (goal != null) " / ${num(goal)}" else "", style = Type.small, color = ink.quiet) }; if (goal != null && goal > 0) Bar((t[n] / goal).toFloat(), c) } } }
@Composable fun MealRow(m: Meal, click: () -> Unit) = Row(Modifier.fillMaxWidth().tap(onClick = click).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Dish(m.items.firstOrNull()?.look ?: "plate", 64.dp); Column(Modifier.weight(1f)) { Text(m.name.ifEmpty { m.items.joinToString { it.title() } }, style = Type.heading.copy(fontSize = 18.sp, lineHeight = 25.sp), maxLines = 2, overflow = TextOverflow.Ellipsis); Quiet("${mealName(m.type)}, ${clock(m.time)}") }; Column(horizontalAlignment = Alignment.End) { Text(num(m.total[Nutrient.KCAL]), style = Type.heading); Quiet("kcal") } }

/** Without Android's yes nobody hears about water, tablets and meals. The first page asks; who said no, perhaps without meaning to, sees once more what is missing. "Not now" is kept for a week, after that for a month. */
@Composable fun BellCard() { val n = nav; val c = androidx.compose.ui.platform.LocalContext.current; val (ok, ring) = rememberBell(); val prefs by n.store.prefs.collectAsState(); val pills by n.store.pills.collectAsState(); val t = rememberToday()
    // What was answered: null is not read yet, "" nothing, "1" the question, "day:times" not before that day.
    var said by remember { mutableStateOf<String?>(null) }; LaunchedEffect(Unit) { said = withContext(Dispatchers.IO) { n.store.get("bell").orEmpty() } }
    fun keep(s: String) { said = s; n.run { withContext(Dispatchers.IO) { n.store.set("bell", s) } } }
    val s = said ?: return; val taken = pills.any { it.second.on }; if (ok || !taken && Nudges.complete(prefs.reminders).first.none { it.on }) return
    val (until, times) = s.split(':').let { (if (it.size == 2) it[0].toIntOrNull() ?: 0 else 0) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    if (s.isEmpty()) BellBox(tr("May I tap you on the shoulder?", "தோளில் லேசாகத் தட்டலாமா?"), tr("A glass of water, a tablet, a meal you forgot to note. You answer with one touch in the message.", "ஒரு கிளாஸ் தண்ணீர், ஒரு மாத்திரை, பதிய மறந்த உணவு. செய்தியிலேயே ஒரு தொடுதலில் பதில் சொல்லலாம்."), tr("Yes, please", "சரி, தட்டுங்கள்"), { keep("1"); ring() }, tr("No, thanks", "வேண்டாம்")) { keep("1") }
    else if (t >= until) { val all = !c.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        // Only the medicines are silenced, and there are none: nothing is missing.
        if (all || taken) BellBox(if (all) tr("My messages are switched off", "என் செய்திகள் நிறுத்தப்பட்டுள்ளன") else tr("Medicine messages are switched off", "மருந்துச் செய்திகள் நிறுத்தப்பட்டுள்ளன"), (if (all) bellWords() else tr("Android is keeping the reminders for your tablets from you.", "மாத்திரை நினைவூட்டல்களை Android தடுக்கிறது.")) + " " + tr("If the phone's settings open, switch on notifications there.", "மொபைலின் அமைப்புகள் திறந்தால், அங்கே அறிவிப்புகளை இயக்குங்கள்."), tr("Allow messages", "செய்திகளை அனுமதி"), ring, tr("Not now", "இப்போது வேண்டாம்")) { keep("${t + if (times == 0) 7 else 30}:${times + 1}") } } }
@OptIn(ExperimentalLayoutApi::class) @Composable private fun BellBox(title: String, words: String, yes: String, onYes: () -> Unit, no: String, onNo: () -> Unit) = Column(Modifier.fillMaxWidth().background(ink.lake.copy(alpha = .14f), RoundedCornerShape(22.dp)).padding(18.dp), Arrangement.spacedBy(12.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Dish("water", 64.dp); Column(Modifier.weight(1f)) { Heading(title); Quiet(words) } }; FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Main(yes, onClick = onYes); Soft(no, Modifier.heightIn(min = 54.dp), onClick = onNo) } }

/** The app noticed something and asks whether it is true. */
@Composable fun Suggestion(id: String, m: Memory) { val n = nav; val f by n.app.foods.collectAsState(); fun answer(s: MemoryState) = n.run { n.store.put(m.copy(state = s), id); n.say(if (s == MemoryState.CONFIRMED) tr("Remembered", "நினைவில் வைத்தேன்") else tr("All right, I will not ask again", "சரி, மீண்டும் கேட்க மாட்டேன்")) }
    Column(Modifier.fillMaxWidth().background(ink.raised, RoundedCornerShape(22.dp)).padding(18.dp), Arrangement.spacedBy(12.dp)) { Text(memoryWords(m, f, true)); Quiet(tr("Noticed ${m.evidence.size} times", "${m.evidence.size} முறை கவனித்தேன்")); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Main(tr("Yes", "ஆம்")) { answer(MemoryState.CONFIRMED) }; Soft(tr("No", "இல்லை")) { answer(MemoryState.DISMISSED) } } } }
fun memoryWords(m: Memory, f: Foods, ask: Boolean = false): String { val a = f[m.foodId]?.title() ?: m.foodId.orEmpty().replace('_', ' '); val b = f[m.toFoodId]?.title().orEmpty(); val s = when (m.kind) { MemoryKind.LIKE -> tr("You like $a", "$a பிடிக்கும்"); MemoryKind.DISLIKE -> tr("You do not like $a", "$a பிடிக்காது"); MemoryKind.HABIT -> tr("You often have $a for ${mealName(m.meal ?: MealType.OTHER).lowercase()}", "${mealName(m.meal ?: MealType.OTHER)}: அடிக்கடி $a"); MemoryKind.PORTION -> tr("Your usual $a is ${portion(m.amount ?: 1.0, m.unit ?: "g")}", "வழக்கமான $a: ${portion(m.amount ?: 1.0, m.unit ?: "g")}"); MemoryKind.CORRECTION -> if (m.foodId == null) tr("“${m.text}” means $b", "“${m.text}” என்றால் $b") else tr("When the app says $a, you mean $b", "$a என்றால் நீங்கள் சொல்வது $b"); MemoryKind.CONTEXT -> m.text }; return if (ask) "$s. " + tr("Shall I remember that?", "நினைவில் வைக்கட்டுமா?") else s }
