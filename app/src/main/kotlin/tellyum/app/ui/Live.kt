package tellyum.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import tellyum.app.*
import tellyum.app.ai.*

/** The real microphone, listeners and voices. */
private class Phones(private val app: App, private val hear: Hearing) : LiveParts { private val mic = Mic(app); val level get() = mic.level
    override suspend fun listen(head: ShortArray?) = mic.record(head = head)
    override suspend fun hear(x: FloatArray, ta: Boolean): String { val p = hear.pack(ta) ?: throw tellyum.runtime.AssistantError(tellyum.runtime.Trouble.NO_MODEL); return app.ears.hear(app.models.file(p, p.ear!!.main), app.models.file(p, "vad.bin"), x, if (ta) "ta" else "en", if (ta) "" else Hearing.HINT) }
    override suspend fun speak(text: String) = app.speaker.tell(text)
    override suspend fun overhear() = mic.overhear()
    override fun hush() = app.speaker.stop() }

/** A talk without buttons, with an eye that can be opened. The camera is only looked through: nothing is filmed, and one picture is read when the person asks "what is this?". */
@Composable fun LivePage() { val n = nav; val app = n.app; val c = LocalContext.current; val hear = rememberHearing(); val parts: LiveParts = remember { app.liveParts ?: Phones(app, hear) }; val talk = remember { LiveTalk(parts, app.companion, app.plates, app.photos) }; val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }; var ta by rememberSaveable { mutableStateOf(tamil) }; var eye by rememberSaveable { mutableStateOf(false) }; var glass by remember { mutableStateOf<PreviewView?>(null) }; var lost by remember { mutableStateOf(false) }; var refused by remember { mutableStateOf<String?>(null) }
    val at by talk.at.collectAsState(); val heard by talk.heard.collectAsState(); val answer by talk.answer.collectAsState(); val note by talk.note.collectAsState(); val cards by app.companion.cards.collectAsState(); val states by app.models.state.collectAsState(); val ready = app.liveParts != null || hear.pack(ta)?.let { states[it.id]?.got == Got.YES } == true; val on = at != LiveTalk.At.REST
    fun start(first: Boolean) { if (job?.isActive == true) return; refused = null; val hello = if (first) tr("I am listening. What did you eat?", "கேட்கிறேன். என்ன சாப்பிட்டீர்கள்?") else null; job = scope.launch { talk.run({ ta }, { withContext(Dispatchers.Main) { if (eye) glass?.bitmap else null } }, hello) } }
    fun stop() { job?.cancel(); parts.hush() }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) start(true) else refused = tr("Without the microphone I cannot hear you. You can allow it in Android's settings for Tellyum.", "மைக் அனுமதி இல்லாமல் கேட்க முடியாது. Android அமைப்புகளில் அனுமதிக்கலாம்.") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) eye = true else refused = tr("Without the camera I cannot see your plate. Talking works all the same.", "கேமரா அனுமதி இல்லாமல் தட்டைப் பார்க்க முடியாது. பேசுவது எப்போதும்போல் வேலை செய்யும்.") }
    fun may(p: String) = app.liveParts != null || c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    // Away from this page, or with the screen off, nothing listens and nothing looks.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { stop() }; DisposableEffect(Unit) { onDispose { stop() } }; val view = LocalView.current; DisposableEffect(on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
    Paper(tr("Live talk", "நேரடிப் பேச்சு")) {
        if (!ready) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Quiet(tr("I speak", "நான் பேசுவது")); Chip("English", !ta) { ta = false }; Chip("தமிழ்", ta) { ta = true } }; Empty(tr("One download first", "முதலில் ஒரு பதிவிறக்கம்"), tr("To understand ${if (ta) "Tamil" else "English"} speech without internet, the app needs a file of ${size(hear.pack(ta)?.size ?: 0)}. You fetch it once.", "இணையம் இல்லாமல் பேச்சைப் புரிந்துகொள்ள ${size(hear.pack(ta)?.size ?: 0)} கோப்பு தேவை. ஒருமுறை மட்டும்."), Icon.MIC, action = tr("See downloads", "பதிவிறக்கங்கள்")) { n.go(Page.Downloads) }; return@Paper }
        if (eye) Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(ink.raised), Alignment.Center) { Lens({ glass = it }) { lost = true; eye = false }; if (at == LiveTalk.At.LOOKING) Text(tr("Looking", "பார்க்கிறேன்"), Modifier.align(Alignment.BottomCenter).padding(14.dp).background(ink.ground, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp), style = Type.small) }
        val word = when (at) { LiveTalk.At.REST -> tr("Touch to talk", "பேசத் தொடவும்"); LiveTalk.At.LISTENING -> tr("I am listening", "கேட்கிறேன்"); LiveTalk.At.THINKING -> tr("One moment", "ஒரு நொடி"); LiveTalk.At.LOOKING -> tr("Looking at your plate", "தட்டைப் பார்க்கிறேன்"); LiveTalk.At.SPEAKING -> tr("Touch to interrupt me", "இடைமறிக்கத் தொடவும்") }
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { Breath(at, (parts as? Phones)?.level?.collectAsState()?.value ?: 0f, /* Once there is something to read, the lamp makes room for it. */ animateDpAsState(if (eye || heard.isNotEmpty() || cards.isNotEmpty()) 116.dp else 190.dp, label = "lamp").value, word) { when (at) { LiveTalk.At.REST -> if (may(Manifest.permission.RECORD_AUDIO)) start(heard.isEmpty()) else mic.launch(Manifest.permission.RECORD_AUDIO); LiveTalk.At.SPEAKING -> talk.cut(); else -> {} } }; Text(word, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.heading, textAlign = TextAlign.Center) }
        (refused ?: note ?: if (lost) tr("The camera could not be opened.", "கேமராவைத் திறக்க முடியவில்லை.") else null)?.let { Warn(it) }
        if (heard.isNotEmpty()) Quiet("“$heard”", Modifier.fillMaxWidth(), TextAlign.Center); if (answer.isNotEmpty()) Text(answer, Modifier.fillMaxWidth(), textAlign = TextAlign.Center); cards.forEach { CardView(it) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Soft(if (eye) tr("Close the eye", "கேமராவை மூடு") else tr("Show my plate", "தட்டைக் காட்டு"), Modifier.weight(1f), Icon.CAMERA) { lost = false; if (eye) eye = false else if (!app.plates.on && app.liveParts == null) n.go(Page.Look) else if (may(Manifest.permission.CAMERA)) eye = true else cam.launch(Manifest.permission.CAMERA) }; if (on) Soft(tr("Finish", "முடி"), Modifier.weight(1f), Icon.STOP) { stop() } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Quiet(tr("I speak", "நான் பேசுவது")); Chip("English", !ta) { ta = false }; Chip("தமிழ்", ta) { ta = true } }
        Quiet(tr("Say what you ate, then yes or no. With the eye open, ask “what is this?”. Say “bye” when you are done. Your voice and the picture stay on this phone; the voice is forgotten at once.", "சாப்பிட்டதைச் சொல்லுங்கள், பிறகு ஆம் அல்லது இல்லை. கேமரா திறந்திருந்தால் “இது என்ன?” என்று கேளுங்கள். முடிந்ததும் “போதும்” என்று சொல்லுங்கள். குரலும் படமும் இந்த மொபைலிலேயே இருக்கும்; குரல் உடனே மறக்கப்படும்.")) } }

/** What the camera sees. */
@Composable private fun Lens(set: (PreviewView?) -> Unit, failed: () -> Unit) { val c = LocalContext.current; val owner = LocalLifecycleOwner.current; val view = remember { PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    LaunchedEffect(view) { var p: ProcessCameraProvider? = null; try { p = ProcessCameraProvider.awaitInstance(c); val u = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }; p.unbindAll(); p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, u); set(view); awaitCancellation() } catch (e: CancellationException) { throw e } catch (e: Exception) { failed() } finally { set(null); p?.unbindAll() } }
    AndroidView({ view }, Modifier.fillMaxSize()) }

/** A lamp that burns with the voice. */
@Composable private fun Breath(at: LiveTalk.At, level: Float, size: Dp, word: String, touch: () -> Unit) { val still = LocalStill.current; val i = ink; val t = rememberInfiniteTransition(label = "breath"); val slow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (at == LiveTalk.At.THINKING || at == LiveTalk.At.LOOKING) 700 else 2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val v by animateFloatAsState(if (still) 0f else when (at) { LiveTalk.At.LISTENING -> .15f + level * .85f; LiveTalk.At.SPEAKING -> .35f + slow * .45f; LiveTalk.At.REST -> 0f; else -> .2f + slow * .3f }, spring(.7f, 260f), label = "voice"); val c by animateColorAsState(when (at) { LiveTalk.At.REST -> i.quiet; LiveTalk.At.SPEAKING -> i.turmeric; else -> i.leaf }, label = "colour")
    Box(Modifier.size(size).tap(word, shape = CircleShape, onClick = touch), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { val r = this.size.minDimension / 2; for (k in 3 downTo 1) drawCircle(c.copy(alpha = .10f + .05f * (3 - k)), r * (.5f + .165f * k * v)); drawCircle(c, r * .48f) }; Sign(if (at == LiveTalk.At.SPEAKING) Icon.SOUND else Icon.MIC, i.onLeaf, 40.dp) } }
