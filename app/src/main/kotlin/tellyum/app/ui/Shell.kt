package tellyum.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import tellyum.app.*
import tellyum.app.ai.Draft
import tellyum.core.*
import kotlin.math.roundToInt

@Serializable sealed interface Page {
    @Serializable data object Today : Page; @Serializable data object Diary : Page; @Serializable data object Kitchen : Page; @Serializable data object You : Page
    @Serializable data object Chat : Page; @Serializable data object Live : Page; @Serializable data class Search(val forWhat: String = "log", val text: String = "") : Page; @Serializable data class FoodInfo(val id: String) : Page; @Serializable data class NewFood(val name: String = "", val barcode: String = "", val id: String? = null) : Page; @Serializable data class Barcode(val code: String = "") : Page; @Serializable data object Look : Page
    @Serializable data object Confirm : Page; @Serializable data class MealInfo(val id: String) : Page; @Serializable data class Calendar(val day: Int) : Page; @Serializable data object Trends : Page; @Serializable data object Water : Page; @Serializable data object Weight : Page; @Serializable data object Moves : Page
    @Serializable data class RecipeInfo(val id: String) : Page; @Serializable data class RecipeEdit(val id: String? = null, val from: String? = null) : Page; @Serializable data object Plan : Page; @Serializable data class Diet(val id: String? = null) : Page; @Serializable data object DietAdd : Page; @Serializable data object DietReview : Page; @Serializable data class DietPaper(val id: String) : Page; @Serializable data object Groceries : Page; @Serializable data object Ideas : Page
    @Serializable data object Profile : Page; @Serializable data object Goals : Page; @Serializable data object Memory : Page; @Serializable data object Downloads : Page; @Serializable data object Voices : Page; @Serializable data object Backup : Page; @Serializable data object Account : Page; @Serializable data object Devices : Page; @Serializable data object Settings : Page; @Serializable data object Reminders : Page; @Serializable data object Privacy : Page; @Serializable data object About : Page; @Serializable data class Paper(val name: String) : Page
    @Serializable data object Week : Page; @Serializable data class Compare(val day: Int) : Page; @Serializable data object Pills : Page; @Serializable data class PillEdit(val id: String? = null) : Page; @Serializable data object Steps : Page; @Serializable data object Places : Page; @Serializable data object RecipeTalk : Page; @Serializable data object Update : Page
}
val TABS = listOf(Page.Today, Page.Diary, Page.Kitchen, Page.You)

/** What the screens share: the way between them, the short notice, and the meal that is being put together. */
class Nav(val app: App, val main: Main, first: List<Page>, val scope: CoroutineScope) {
    var stack by mutableStateOf(first); var forward by mutableStateOf(true); var tell by mutableStateOf(false); /** Pages where the dark wood lies under the clock at the moment, so that the clock must be light. */ val tops = androidx.compose.runtime.mutableStateMapOf<String, Boolean>(); val photoTop get() = tops["welcome"] == true || tops[now.toString()] == true; private var draftNow by mutableStateOf<Draft?>(null); /** A new one goes to the planned meal it was started for. */ var draft: Draft? get() = draftNow; set(v) { draftNow = if (draftNow == null && v != null) app.companion.fill(v) else v }; var note by mutableStateOf<Note?>(null); /** The day the diary shows. */ var day by mutableIntStateOf(today()); /** Food picked in the search for somebody else. */ var picked by mutableStateOf<MealItem?>(null); /** The item that the picked food shall replace. */ var swap by mutableStateOf<String?>(null); /** The unknown word that the picked food explains. */ var naming by mutableStateOf<String?>(null); /** The item whose amount is open when the meal page comes up. */ var openItem by mutableStateOf<String?>(null); /** Items just logged, so that they can land on the leaf. */ var landed by mutableStateOf<Set<String>>(emptySet())
    val now get() = stack.last(); val store get() = app.store
    fun go(p: Page) { if (p == now) return; forward = true; tell = false; stack = stack + p }; fun tab(p: Page) { forward = TABS.indexOf(p) > TABS.indexOf(stack.first()); stack = listOf(p) }; fun replace(p: Page) { forward = true; stack = stack.dropLast(1) + p }
    fun back() { forward = false; if (stack.size > 1) stack = stack.dropLast(1) else if (now != Page.Today) stack = listOf(Page.Today) }
    fun home() { forward = false; stack = listOf(Page.Today) }
    fun say(text: String, action: String? = null, f: suspend () -> Unit = {}) { note = Note(text, action, f) }
    fun run(f: suspend () -> Unit) { scope.launch { f() } }
    fun remove(id: String, what: String) = run { store.delete(id); say(tr("$what removed", "$what நீக்கப்பட்டது"), tr("Undo", "திரும்பப் பெறு")) { store.revive(id) } }
}
class Note(val text: String, val action: String?, val f: suspend () -> Unit)
val LocalNav = staticCompositionLocalOf<Nav> { error("no way") }; val nav: Nav @Composable @ReadOnlyComposable get() = LocalNav.current

@Composable fun Root(app: App, main: Main) { val prefs by app.store.prefs.collectAsState(); val started by app.started.collectAsState(); val broken by app.store.broken.collectAsState(); val locked by main.locked.collectAsState()
    // Both live above the lock, so that locking takes nothing away from the person.
    val ser = remember { ListSerializer(Page.serializer()) }; val inside = rememberSaveableStateHolder()
    val n = rememberSaveable(saver = Saver<Nav, String>({ json.encodeToString(ser, it.stack) }, { Nav(app, main, runCatching { json.decodeFromString(ser, it) }.getOrDefault(listOf(Page.Today)).filter { p -> p != Page.Confirm && p != Page.Look && p != Page.DietReview }.ifEmpty { listOf(Page.Today) }, app.scope) })) { Nav(app, main, listOf(Page.Today), app.scope) }
    Look(prefs.theme, prefs.wallpaperColours) { val dark = ink.dark; val top = n.photoTop; LaunchedEffect(dark, locked, top) { androidx.core.view.WindowCompat.getInsetsController(main.window, main.window.decorView).run { isAppearanceLightStatusBars = !dark && (locked || !top); isAppearanceLightNavigationBars = !dark } }
        Box(Modifier.fillMaxSize().background(ink.ground)) { if (broken) Broken(app) else if (!started) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Tellyum", style = Type.title, color = ink.leaf) } else if (locked) Locked(main) else inside.SaveableStateProvider("inside") { Inside(app, main, n) } } } }

@Composable private fun Inside(app: App, main: Main, n: Nav) {
    var welcome by remember { mutableStateOf<Boolean?>(null) }; LaunchedEffect(Unit) { welcome = withContext(Dispatchers.IO) { app.store.get("welcomed") == null && app.store.one(PROFILE) == null } }
    val wish by main.wish.collectAsState(); LaunchedEffect(wish, welcome) { if (wish != null && welcome == false) { main.wish.value = null; if (wish == "weight") n.go(Page.Weight) else if (wish == "water") n.go(Page.Water) else if (wish == "diet" || wish == "home") n.home() else if (wish == "pills") { n.tell = false; n.stack = listOf(Page.Today, Page.Pills) } else if (wish == "update") { n.tell = false; n.stack = listOf(Page.Today, Page.Update) } else if (wish == "tomorrow") { n.tell = false; n.stack = listOf(Page.Today, Page.Week) } else n.tell = true } }
    // A plan that was shared to the app, or opened with it.
    val photo by main.photo.collectAsState(); LaunchedEffect(photo, welcome) { val u = photo; if (u != null && welcome == false) { main.photo.value = null; app.shot = u; n.tell = false; n.stack = listOf(Page.Today, Page.Look) } }
    val gift by main.gift.collectAsState(); LaunchedEffect(gift, welcome) { val u = gift; if (u != null && welcome == false) { main.gift.value = null; app.planDraft = null; app.desk.take(u); n.tell = false; n.stack = listOf(Page.Today, Page.DietAdd) } }
    CompositionLocalProvider(LocalNav provides n) { when (welcome) { null -> {}; true -> Welcome { welcome = false }; false -> Shell() } } }

@Composable private fun Shell() { val n = nav; val still = LocalStill.current; val keep = rememberSaveableStateHolder(); val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // What belonged to a page goes when the page goes: an old form must never come back with old numbers.
    var before by remember { mutableStateOf(n.stack) }; val focus = LocalFocusManager.current; val keys = LocalSoftwareKeyboardController.current; LaunchedEffect(n.stack) { if (n.stack.size < before.size || n.stack.last() in TABS) { focus.clearFocus(true); keys?.hide() }; val gone = before.toSet() - n.stack.toSet(); before = n.stack; gone.filter { it !in TABS }.forEach { p -> keep.removeState(p.toString()); if (p is Page.RecipeEdit && n.app.recipeDraft.key == p.toString()) n.app.recipeDraft.key = ""; if (p == Page.Look || p is Page.Barcode) withContext(Dispatchers.IO) { n.app.photos.dropShot() } } }
    BackHandler(n.tell || n.stack.size > 1 || n.now != Page.Today) { if (n.tell) n.tell = false else n.back() }
    Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize()) {
        // The page ends above the tabs or the keyboard already; a panel in it must not make room for them a second time.
        AnimatedContent(n.stack, Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(if (ime) WindowInsets.ime.union(WindowInsets.navigationBars) else WindowInsets.navigationBars), transitionSpec = { if (still) EnterTransition.None togetherWith ExitTransition.None else { val s = if (n.forward) 1 else -1; (slideInHorizontally(spring(0.9f, 500f)) { it / 7 * s } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(spring(0.9f, 500f)) { -it / 9 * s } + fadeOut(tween(110))) } }, contentKey = { it.size.toString() + it.last() }, label = "page") { st -> val p = st.last(); keep.SaveableStateProvider(p.toString()) { Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) { Show(p) } } }
        Notice(!n.tell); if (!ime) Bottom() else Spacer(Modifier.imePadding())
    }
    LaunchedEffect(Unit) { n.app.unsaved.collect { n.say(tr("This could not be saved. The phone may be full. Free some space and try again.", "சேமிக்க முடியவில்லை. மொபைலில் இடம் இல்லாமல் இருக்கலாம். இடம் உருவாக்கி மீண்டும் முயலவும்.")) } }
    // Somebody who closes the panel or goes back to a page means the planned meal no longer.
    LaunchedEffect(n.tell, n.stack) { if (!n.tell && (n.now in TABS || n.now is Page.Diet || n.now == Page.Week || n.now == Page.Plan)) { n.app.companion.filling = null; n.draft = null } }
    Tell() } }

@Composable private fun Bottom() { val n = nav; val bar = ink.raised; /* Tamil names are long: rather small than cut off. */ val small = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 350; Column(Modifier.fillMaxWidth().background(bar)) { Line(); Row(Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
    @Composable fun one(p: Page, i: Icon, s: String) { val on = n.stack.first() == p; Column(Modifier.weight(1f).fillMaxHeight().tap(role = Role.Tab) { n.tell = false; n.tab(p) }.semantics { selected = on }, Arrangement.Center, Alignment.CenterHorizontally) { Sign(i, if (on) ink.leaf else ink.quiet); val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, if (!tamil) 1.3f else if (small) .9f else 1.15f))) { Text(s, color = if (on) ink.leaf else ink.quiet, style = Type.small.copy(fontSize = 13.sp, lineHeight = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
    one(Page.Today, Icon.LEAF, tr("Today", "இன்று")); one(Page.Diary, Icon.BOOK, tr("Diary", "குறிப்பேடு"))
    val word = tr("Tell what you ate", "சாப்பிட்டதைச் சொல்லுங்கள்"); Box(Modifier.weight(1f), Alignment.Center) { Box(Modifier.size(58.dp).tap(shape = CircleShape, tick = true) { n.tell = !n.tell }.background(ink.leaf).semantics { contentDescription = word }, Alignment.Center) { Sign(Icon.TELL, ink.onLeaf, 30.dp) } }
    one(Page.Kitchen, Icon.POT, tr("Kitchen", "சமையல்")); one(Page.You, Icon.PERSON, tr("You", "நீங்கள்")) } } }

/** Says what was done, with the way back. It has a place of its own: whatever stands above makes room, so it never lies on a button. */
@OptIn(ExperimentalLayoutApi::class) @Composable fun Notice(here: Boolean) { val n = nav; val x = n.note; LaunchedEffect(x, here) { if (x != null && here) { delay(if (x.action != null) 6000 else 3200); if (n.note === x) n.note = null } }; var last by remember { mutableStateOf<Note?>(null) }; if (x != null) last = x
    androidx.compose.animation.AnimatedVisibility(x != null && here, Modifier.fillMaxWidth().background(ink.ground), expandVertically() + fadeIn(), shrinkVertically() + fadeOut()) { last?.let { t ->
        val m = Modifier.widthIn(max = 520.dp).fillMaxWidth().background(ink.text, RoundedCornerShape(18.dp)).semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).defaultMinSize(minHeight = 48.dp)
        @Composable fun words(k: Modifier) = Text(t.text, k.padding(vertical = 6.dp), color = ink.ground, style = Type.small)
        @Composable fun back() { if (t.action != null) Box(Modifier.tap { n.note = null; n.run(t.f) }.defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp), Alignment.Center) { Text(t.action, color = if (ink.dark) Day.leaf else Night.leaf, style = Type.button) } }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Alignment.Center) { if (narrow()) FlowRow(m, horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) { words(Modifier); back() } else Row(m, verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f)); back() } } } } }

/** A panel from below that follows the finger. */
@Composable fun Sheet(open: Boolean, close: () -> Unit, m: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) { val y = remember { Animatable(1f) }; var h by remember { mutableIntStateOf(1) }; val scope = rememberCoroutineScope(); val still = LocalStill.current; var here by remember { mutableStateOf(false) }; if (open) here = true
    LaunchedEffect(open) { if (still) y.snapTo(if (open) 0f else 1f) else y.animateTo(if (open) 0f else 1f, spring(0.86f, 420f)); if (!open) here = false }; if (!here) return
    BackHandler(open) { close() }; val drag = rememberDraggableState { d -> scope.launch { y.snapTo((y.value + d / h).coerceIn(0f, 1f)) } }; fun end(v: Float) { if (y.value > 0.3f || v > 1200) close() else scope.launch { y.animateTo(0f, spring(0.86f, 420f)) } }
    val word = tr("Close", "மூடு"); Box(Modifier.fillMaxSize().zIndex(2f)) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - y.value }.background(Color(0x8A0A120C)).pointerInput(Unit) { detectTapGestures { close() } }.semantics { contentDescription = word; onClick { close(); true } })
        Column(m.align(Alignment.BottomCenter).statusBarsPadding().widthIn(max = 640.dp).fillMaxWidth().onSizeChanged { h = maxOf(1, it.height) }.graphicsLayer { translationY = y.value * h }.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(ink.ground).pointerInput(Unit) { detectTapGestures { } }.draggable(drag, Orientation.Vertical, onDragStopped = { end(it) }).imePadding().navigationBarsPadding()) { Box(Modifier.fillMaxWidth().height(26.dp), Alignment.Center) { Box(Modifier.size(44.dp, 5.dp).background(ink.line, CircleShape)) }; content() } } }

/** Asks before something that cannot be undone. */
@Composable fun Ask(open: Boolean, title: String, text: String, yes: String, close: () -> Unit, f: () -> Unit) = Sheet(open, close) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp, top = 6.dp), Arrangement.spacedBy(12.dp)) { Heading(title); Text(text); Spacer(Modifier.height(4.dp)); Main(yes, Modifier.fillMaxWidth(), danger = true) { f(); close() }; Soft(tr("Keep it", "வேண்டாம்"), Modifier.fillMaxWidth(), onClick = close) } }

/** A page with a name on top that scrolls away with its content. */
/** A page. [top]: a picture across the whole width, behind the clock, instead of the title line. */
@Composable fun Paper(title: String, back: Boolean = true, gap: Dp = 16.dp, actions: @Composable RowScope.() -> Unit = {}, foot: (@Composable ColumnScope.() -> Unit)? = null, top: (@Composable () -> Unit)? = null, topHeight: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) { val n = nav; val sc = rememberScrollState(); if (top != null) LightClock(remember { n.now.toString() }, sc, topHeight - 40.dp)
    Column(if (top != null) Modifier.fillMaxSize() else Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth()) { Column(Modifier.fillMaxSize().verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) { top?.invoke()
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = if (top != null) 20.dp else 0.dp, bottom = 28.dp), Arrangement.spacedBy(gap)) { if (top == null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { if (back) Round(Icon.BACK, tr("Back", "பின்"), Modifier.offset(x = (-12).dp)) { n.back() }; Title(title, Modifier.weight(1f)); actions() }; content() } }
            if (top != null) ClockGround(sc, topHeight - 40.dp)
            if (foot != null) { val g = ink.ground; Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp).background(Brush.verticalGradient(listOf(g.copy(alpha = 0f), g)))) } }
        if (foot != null) Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), content = foot) } }

@Composable private fun Show(p: Page) = when (p) { Page.Today -> TodayPage(); Page.Diary -> DiaryPage(); Page.Kitchen -> KitchenPage(); Page.You -> YouPage(); Page.Chat -> ChatPage(); Page.Live -> LivePage(); is Page.Search -> SearchPage(p.forWhat, p.text); is Page.FoodInfo -> FoodPage(p.id); is Page.NewFood -> NewFoodPage(p); is Page.Barcode -> BarcodePage(p.code); Page.Look -> LookPage(); Page.Confirm -> ConfirmPage(); is Page.MealInfo -> MealPage(p.id); is Page.Calendar -> CalendarPage(p.day); Page.Trends -> TrendsPage(); Page.Water -> WaterPage(); Page.Weight -> WeightPage(); Page.Moves -> MovesPage()
    is Page.RecipeInfo -> RecipePage(p.id); is Page.RecipeEdit -> RecipeEditPage(p); Page.Plan -> PlanPage(); is Page.Diet -> DietPage(p.id); Page.DietAdd -> DietAddPage(); Page.DietReview -> DietReviewPage(); is Page.DietPaper -> DietPaperPage(p.id); Page.Groceries -> GroceryPage(); Page.Ideas -> IdeasPage(); Page.Profile -> ProfilePage(); Page.Goals -> GoalsPage(); Page.Memory -> MemoryPage(); Page.Downloads -> DownloadsPage(); Page.Voices -> VoicesPage(); Page.Backup -> BackupPage(); Page.Account -> AccountPage(); Page.Devices -> DevicesPage(); Page.Settings -> SettingsPage(); Page.Reminders -> RemindersPage(); Page.Privacy -> PrivacyPage(); Page.About -> AboutPage(); is Page.Paper -> if (p.name == "texts") TextsPage() else PaperPage(p.name)
    Page.Week -> WeekPage(); is Page.Compare -> ComparePage(p.day); Page.Pills -> PillsPage(); is Page.PillEdit -> PillEditPage(p.id); Page.Steps -> StepsPage(); Page.Places -> PlacesPage(); Page.RecipeTalk -> RecipeTalkPage(); Page.Update -> UpdatePage() }
