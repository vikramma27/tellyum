package tellyum.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import tellyum.app.*
import tellyum.app.Updater.Step

/** A leaf in the dark that fills with light from its stem as the new version arrives. */
@Composable private fun Arriving(share: Float, busy: Boolean) { val b = Art.get("leaf"); val still = LocalStill.current; val x by animateFloatAsState(share.coerceIn(0f, 1f), if (still) snap() else spring(1f, 60f), label = "leaf"); val t = rememberInfiniteTransition(label = "glow"); val g by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow"); val word = tr("${(share * 100).toInt()} percent", "${(share * 100).toInt()} சதவீதம்")
    Wood(Modifier.fillMaxWidth().height(sceneHeight(230.dp, .28f)).semantics { if (busy) contentDescription = word }) { if (b != null) Canvas(Modifier.fillMaxSize().padding(14.dp)) { val k = minOf(size.width / b.width, size.height / b.height); val w = (b.width * k).toInt(); val h = (b.height * k).toInt(); val at = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()); val to = IntSize(w, h); val edge = at.x + w * x
        drawImage(b, dstOffset = at, dstSize = to, alpha = .28f, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })); clipRect(right = edge) { drawImage(b, dstOffset = at, dstSize = to) }
        if (busy && x > 0f && x < 1f) { val r = h * .55f; val a = if (still) .3f else .18f + .2f * g; drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFF4B321).copy(alpha = a), Color.Transparent), edge - r / 2, edge + r / 2), androidx.compose.ui.geometry.Offset(edge - r / 2, at.y.toFloat()), androidx.compose.ui.geometry.Size(r, h.toFloat())) } } } }

@Composable private fun News(l: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Sign(Icon.LEAF, ink.leaf, 18.dp, m = Modifier.padding(top = 4.dp)); Text(it, Modifier.weight(1f)) } } }

@Composable fun UpdatePage() { val n = nav; Paper(tr("Updates", "புதுப்பிப்புகள்")) { UpdateBody(n.app, true) }; UpdateMetered(n.app) }

private var asked by mutableStateOf(false)
/** Asks before a large download on mobile data. */
@Composable fun UpdateMetered(app: App) { val u = app.updates; val r = u.state.collectAsState().value.release; Sheet(asked, { asked = false }) { Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) { Heading(tr("You are on mobile data", "மொபைல் டேட்டாவில் உள்ளீர்கள்")); Text(tr("This download is ${size(r?.size ?: 0)}.", "இந்தப் பதிவிறக்கம் ${size(r?.size ?: 0)}.")); Main(tr("Wait for Wi-Fi", "Wi-Fi வரை காத்திரு"), Modifier.fillMaxWidth()) { asked = false; again(app, false) }; Soft(tr("Use mobile data", "மொபைல் டேட்டாவைப் பயன்படுத்து"), Modifier.fillMaxWidth()) { asked = false; again(app, true) } } } }
private fun again(app: App, mobile: Boolean) { val u = app.updates; if (u.state.value.release?.code == BuildConfig.VERSION_CODE) u.repair(mobile) else u.get(mobile, true) }
private fun begin(app: App) { if (app.updates.metered() && !app.updates.will.value.mobile) asked = true else again(app, true) }

/** Also stands on the page that comes up when the diary cannot be opened, so it needs nothing of the diary. */
@Composable fun UpdateBody(app: App, whole: Boolean) { val u = app.updates; val c = LocalContext.current; val s by u.state.collectAsState(); val w by u.will.collectAsState(); val looked by u.looked.collectAsState(); val r = s.release; val newer = r != null && r.code > BuildConfig.VERSION_CODE; var may by remember { mutableStateOf(u.may()) }; androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { may = u.may(); onPauseOrDispose { } }
    if (!u.there) { Text(tr("This is a test build. It gets no updates.", "இது சோதனைப் பதிப்பு. இதற்குப் புதுப்பிப்புகள் இல்லை.")); return }
    val busy = s.step in setOf(Step.WAITING, Step.COMING, Step.CHECKING, Step.INSTALLING)
    if (whole) Arriving(if (busy) s.share else if (newer && s.step != Step.READY) 0f else 1f, busy)
    if (s.why.isNotEmpty()) Text(s.why, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = ink.chilli)
    when (s.step) {
        Step.LOOKING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Busy(); Text(tr("Looking", "பார்க்கிறேன்")) }
        Step.REST -> { Heading(if (looked > 0 && s.why.isEmpty()) tr("You have the newest version", "உங்களிடம் புதிய பதிப்பு உள்ளது") else tr("Version ${BuildConfig.VERSION_NAME}", "பதிப்பு ${BuildConfig.VERSION_NAME}")); if (looked > 0) Quiet(tr("Version ${BuildConfig.VERSION_NAME}. Last looked ${lookedAt(looked)}.", "பதிப்பு ${BuildConfig.VERSION_NAME}. கடைசியாகப் பார்த்தது: ${lookedAt(looked)}.")); Main(tr("Look now", "இப்போது பார்")) { u.lookNow() } }
        Step.NEW -> { Heading(tr("Version ${r!!.name} is here", "பதிப்பு ${r.name} வந்துள்ளது")); News(r.news(tamil)); Main(tr("Update now", "இப்போது புதுப்பி"), Modifier.fillMaxWidth()) { begin(app) }; Quiet(tr("${size(r.size)}. Your diary, photos and downloaded voices stay as they are.", "${size(r.size)}. குறிப்பேடு, படங்கள், பதிவிறக்கிய குரல்கள் அப்படியே இருக்கும்.")) }
        Step.WAITING, Step.COMING, Step.CHECKING -> { Heading(tr("Version ${r?.name}", "பதிப்பு ${r?.name}")); Row(verticalAlignment = Alignment.CenterVertically) { Text(when (s.step) { Step.WAITING -> tr("Waiting for the network", "இணையத்துக்குக் காத்திருக்கிறேன்"); Step.CHECKING -> tr("Checking the file", "சரிபார்க்கிறேன்"); else -> "${(s.share * 100).toInt()} %" }, Modifier.weight(1f)); Soft(tr("Stop", "நிறுத்து")) { u.stop() } }; Quiet(tr("You can go on using the app.", "செயலியைத் தொடர்ந்து பயன்படுத்தலாம்.")) }
        Step.READY -> { Heading(tr("Version ${r?.name} is loaded", "பதிப்பு ${r?.name} தயார்")); if (newer) News(r!!.news(tamil)); if (!may) { Text(tr("One step is left, only this once: Android wants to know if Tellyum may install its own new versions. Turn it on, then come back here.", "ஒரே ஒரு முறை: Tellyum தன் புதிய பதிப்புகளை நிறுவலாமா என்று Android கேட்கிறது. அதை இயக்கிவிட்டு இங்கே திரும்பவும்.")); Main(tr("Open Android's settings", "Android அமைப்புகள்"), Modifier.fillMaxWidth()) { u.wish(); u.askAndroid(c) } } else { Main(tr("Install now", "இப்போது நிறுவு"), Modifier.fillMaxWidth()) { u.installNow() }; Quiet(tr("The app closes for a moment. Then open it again.", "செயலி சிறிது நேரம் மூடப்படும். பிறகு மீண்டும் திறக்கவும்.")) } }
        Step.INSTALLING -> { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Busy(); Text(tr("Installing", "நிறுவுகிறேன்")) }; Quiet(tr("The app closes for a moment. Then open it again.", "செயலி சிறிது நேரம் மூடப்படும். பிறகு மீண்டும் திறக்கவும்.")) } }
    if (!whole) return
    Line(); Switch(tr("Look for new versions", "புதிய பதிப்புகளைத் தேடு"), tr("Once a day, at github.com. Nothing about you is sent.", "தினமும் ஒருமுறை, github.com-இல். உங்களைப் பற்றி எதுவும் அனுப்பப்படாது."), w.look) { u.set(w.copy(look = it, self = w.self && it)) }
    Switch(tr("Install by itself", "தானாகவே நிறுவு"), if (android.os.Build.VERSION.SDK_INT >= 31) tr("While you are not using the app", "நீங்கள் செயலியைப் பயன்படுத்தாதபோது") else tr("It loads by itself. This Android then asks you before it installs.", "தானாகவே பதிவிறக்கும். நிறுவும் முன் இந்த Android உங்களைக் கேட்கும்."), w.self) { u.set(w.copy(self = it, look = w.look || it)) }
    if (w.self && !may) Warn(tr("Android has not allowed this yet.", "Android இதை இன்னும் அனுமதிக்கவில்லை."), action = tr("Allow", "அனுமதி")) { u.askAndroid(c) }
    Switch(tr("Also with mobile data", "மொபைல் டேட்டாவிலும்"), tr("Off: large files wait for Wi-Fi", "நிறுத்தினால் Wi-Fi வரை காத்திருக்கும்"), w.mobile) { u.set(w.copy(mobile = it)) }
    if (s.step == Step.REST && r?.code == BuildConfig.VERSION_CODE) Entry(tr("Install this version again", "இதே பதிப்பை மீண்டும் நிறுவு"), tr("If something is not right. Your diary stays.", "ஏதாவது சரியில்லை என்றால். குறிப்பேடு அப்படியே இருக்கும்."), Icon.DOWN) { begin(app) } }
private fun lookedAt(t: Long) = dayName(java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay().toInt()).lowercase() + ", " + clock(t)

/** On Today: a new version waits, or has just come. */
@Composable fun UpdateCard() { val n = nav; val u = n.app.updates; val s by u.state.collectAsState(); val fresh by u.fresh.collectAsState(); val later by u.later.collectAsState(); val r = s.release; val c = LocalContext.current
    @Composable fun card(title: String, inside: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().background(ink.raised, RoundedCornerShape(22.dp)).padding(18.dp), Arrangement.spacedBy(12.dp)) { Heading(title); inside() }
    if (fresh) { val l = remember { runCatching { tellyum.core.json.decodeFromString<Map<String, List<String>>>(c.assets.open("news.json").bufferedReader().readText()) }.getOrDefault(emptyMap()) }; card(tr("Tellyum is now ${BuildConfig.VERSION_NAME}", "Tellyum இப்போது ${BuildConfig.VERSION_NAME}")) { News((if (tamil) l["ta"] else l["en"]).orEmpty()); Soft(tr("Good", "சரி")) { u.read() } } }
    else if (r != null && r.code > BuildConfig.VERSION_CODE && s.step != Step.REST && System.currentTimeMillis() > later) card(tr("Version ${r.name} is here", "பதிப்பு ${r.name} வந்துள்ளது")) { r.news(tamil).firstOrNull()?.let { Text(it) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Main(tr("See it", "பார்")) { n.go(Page.Update) }; Soft(tr("Later", "பிறகு")) { u.rest() } } } }
