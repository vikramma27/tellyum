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
import androidx.compose.ui.text.font.FontWeight
import java.time.format.DateTimeFormatter

/** Two pans of brass on one beam. The heavier side sinks; when nobody can know which it is, the beam stays level. */
@Composable fun Balance(plan: Total, ate: Total, left: List<String>, right: List<String>, m: Modifier = Modifier, high: Dp = 236.dp) { val still = LocalStill.current; val g = Gap.of(plan, ate, Nutrient.KCAL); val base = maxOf(150.0, plan[Nutrient.KCAL], ate[Nutrient.KCAL])
    val lean = when (g) { is Gap.More -> (g.by / base).toFloat().coerceIn(.15f, 1f); is Gap.Less -> -(g.by / base).toFloat().coerceIn(.15f, 1f); else -> 0f }; val a = remember { Animatable(if (still) lean else 0f) }; LaunchedEffect(lean) { if (still) a.snapTo(lean) else a.animateTo(lean, spring(.24f, 28f)) }
    val word = tr("A balance. Plan ${value(plan, Nutrient.KCAL)}, plate ${value(ate, Nutrient.KCAL)}: ", "தராசு. திட்டம் ${value(plan, Nutrient.KCAL)}, தட்டு ${value(ate, Nutrient.KCAL)}: ") + gapWords(g, Nutrient.KCAL)
    BoxWithConstraints(m.fillMaxWidth().height(high).clearAndSetSemantics { contentDescription = word }) { val w = maxWidth; val k = high / 236.dp; val arm = minOf(w * .27f, 120.dp); val r = minOf(w * .2f, 78.dp * k); val top = 34.dp * k; val hang = 104.dp * k; val brass = Color(0xFFE2B45A); val dark = Color(0xFF8A5F1E)
        fun end(side: Int): Pair<Dp, Dp> { val t = Math.toRadians(a.value * 15.0); return w / 2 + arm * (side * Math.cos(t)).toFloat() to top + arm * (side * Math.sin(t)).toFloat() }
        Canvas(Modifier.fillMaxSize()) { val cx = size.width / 2; val foot = size.height - 12.dp.toPx(); drawLine(dark, Offset(cx, top.toPx()), Offset(cx, foot), 7.dp.toPx(), StrokeCap.Round); drawLine(brass, Offset(cx - 1.dp.toPx(), top.toPx()), Offset(cx - 1.dp.toPx(), foot), 3.dp.toPx(), StrokeCap.Round); drawOval(dark, Offset(cx - 44.dp.toPx(), foot - 6.dp.toPx()), Size(88.dp.toPx(), 15.dp.toPx())); drawOval(brass, Offset(cx - 44.dp.toPx(), foot - 9.dp.toPx()), Size(88.dp.toPx(), 14.dp.toPx()))
            val (lx, ly) = end(-1); val (rx, ry) = end(1); drawLine(dark, Offset(lx.toPx(), ly.toPx() + 2.dp.toPx()), Offset(rx.toPx(), ry.toPx() + 2.dp.toPx()), 7.dp.toPx(), StrokeCap.Round); drawLine(brass, Offset(lx.toPx(), ly.toPx()), Offset(rx.toPx(), ry.toPx()), 5.dp.toPx(), StrokeCap.Round); drawCircle(brass, 9.dp.toPx(), Offset(cx, top.toPx())); drawCircle(dark, 4.dp.toPx(), Offset(cx, top.toPx()))
            for ((x, y) in listOf(lx to ly, rx to ry)) { val px = x.toPx(); val py = y.toPx(); val by = py + hang.toPx(); val pr = r.toPx(); for (u in listOf(-.96f, 0f, .96f)) drawLine(brass.copy(alpha = .75f), Offset(px, py), Offset(px + pr * u, by - if (u == 0f) pr * .36f else 0f), 1.5.dp.toPx()); drawOval(dark, Offset(px - pr, by - pr * .36f + 6.dp.toPx()), Size(pr * 2, pr * .8f)); drawOval(Brush.radialGradient(listOf(Color(0xFFF6D68E), brass), Offset(px, by), pr), Offset(px - pr, by - pr * .4f), Size(pr * 2, pr * .8f)) } }
        for ((side, l) in listOf(-1 to left, 1 to right)) { val few = l.distinct().take(3); val z = if (few.size > 1) r * .95f else r * 1.25f; few.forEachIndexed { i, look -> val dx = if (few.size == 1) 0.dp else r * .56f * (i - (few.size - 1) / 2f) * if (few.size == 2) 1.4f else 1f; Dish(look, z, Modifier.offset { val (x, y) = end(side); IntOffset((x + dx - z / 2).roundToPx(), (y + hang - z / 2 - 5.dp).roundToPx()) }.graphicsLayer { scaleY = .72f }) } } } }

private fun looks(l: List<MealItem>) = l.filter { it.foodId != "water" }.sortedByDescending { it.total[Nutrient.KCAL] }.map { it.look }
/** Both amounts of one nutrient on the same scale, and the difference in words. */
@Composable private fun Twins(n: Nutrient, d: Duel, order: Int) { val still = LocalStill.current; val top = maxOf(d.plan[n], d.ate[n], .001); val x = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { delay(order * 90L); x.animateTo(1f, spring(.8f, 90f)) }; val i = ink; val plan = tr("Plan", "திட்டம்"); val plate = tr("Plate", "தட்டு")
    Column(Modifier.fillMaxWidth().semantics(true) { }, Arrangement.spacedBy(6.dp)) { val gap = gapWords(Gap.of(d.plan, d.ate, n), n); if (wide()) { Text(nutrientName(n)); Text(gap, style = Type.heading) } else Row(verticalAlignment = Alignment.Bottom) { Text(nutrientName(n), Modifier.weight(1f)); Text(gap, style = Type.heading) }
        for ((s, t, c) in listOf(Triple(plan, d.plan, i.turmeric), Triple(plate, d.ate, i.leaf))) { Canvas(Modifier.fillMaxWidth().height(10.dp)) { drawRoundRect(i.line, cornerRadius = CornerRadius(size.height)); val w = (t[n] / top).toFloat() * size.width * x.value; if (w > 1f) drawRoundRect(c, size = Size(maxOf(size.height, w), size.height), cornerRadius = CornerRadius(size.height)) }; Quiet("$s ${value(t, n)}") } } }

/** What the diet plan gave for a day beside what was eaten. */
@Composable fun ComparePage(day: Int) { val n = nav; val t = rememberToday(); val mon = day - (date(day).dayOfWeek.value - 1); val end = maxOf(day, minOf(t, mon + 6)); val all = rememberRecall(mon, end); var what by rememberSaveable { mutableStateOf("day") }
    val here = all?.firstOrNull { it.day == day }; val on = here?.sides.orEmpty().filter { it.counts }; val one = on.firstOrNull { it.p.tag == what }; val d = remember(all, what) { if (all == null || here == null) null else if (one != null) Duel(one.plan.total, one.ate, listOf(one), emptyList(), emptyList()) else if (what == "week") Recall.duel(all) else here.duel }
    Paper(tr("Plan and plate", "திட்டமும் தட்டும்"), topHeight = 330.dp, top = { Wood(Modifier.fillMaxWidth(), 0.dp) { Column(Modifier.statusBarsPadding().widthIn(max = 640.dp).fillMaxWidth().align(Alignment.Center).padding(bottom = 14.dp)) { Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Round(Icon.BACK, tr("Back", "பின்"), c = Color.White) { n.back() }; Column(Modifier.weight(1f)) { Text(tr("Plan and plate", "திட்டமும் தட்டும்"), Modifier.semantics { heading() }, color = Color.White, style = Type.title); Text(if (what == "week") tr("Monday to ", "திங்கள் – ") + dayName(end).mid() else dayName(day), color = Color(0xFFE9DFD6), style = Type.small) } }
        if (d != null) { Balance(d.plan, d.ate, looks(d.sides.flatMap { it.plan.items }), looks(d.sides.flatMap { it.items } + d.extras.flatMap { it.second.items })); Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { @Composable fun word(s: String, x: Total) = Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(s, color = Color(0xFFE9DFD6), style = Type.small); Text(value(x, Nutrient.KCAL), color = Color.White, style = Type.heading, textAlign = TextAlign.Center) }
            word(tr("Plan", "திட்டம்"), d.plan); word(tr("Plate", "தட்டு"), d.ate) } } } } }) {
        if (all == null || d == null) return@Paper; val names = listOf("day") + (if (on.size > 1) on.map { it.p.tag } else emptyList()) + "week"; Choice(names, if (one == null && what != "week") "day" else what, { k -> when (k) { "day" -> tr("The day", "நாள்"); "week" -> tr("This week", "வாரம்"); else -> on.firstOrNull { it.p.tag == k }?.let { slotName(it.p.slot) }.orEmpty() } }) { what = it }
        if (!d.any) { Empty(tr("Nothing to compare yet", "ஒப்பிட இன்னும் எதுவும் இல்லை"), tr("As soon as a planned meal is eaten or skipped, both sides stand here.", "திட்ட உணவைச் சாப்பிட்டதும் அல்லது தவிர்த்ததும் இங்கே தெரியும்."), Icon.SCALE); return@Paper }
        key(what) { FIVE.forEachIndexed { i, x -> Twins(x, d, i) } }
        d.sides.filter { it.deviates }.forEach { s -> Column(Modifier.fillMaxWidth().background(ink.raised, RoundedCornerShape(22.dp)).padding(16.dp), Arrangement.spacedBy(10.dp)) { Heading(slotName(s.p.slot) + if (what == "week") ", " + dayName(s.day).mid() else ""); if (s.went == Went.SKIPPED) Text(tr("Skipped: ", "தவிர்த்தது: ") + s.p.words(n.app.foods.value)) else { if (s.missed.isNotEmpty()) Text(tr("Planned, not eaten: ", "திட்டத்தில் இருந்து சாப்பிடாதது: ") + dishes(s.missed)); if (s.extra.isNotEmpty()) Text(tr("Eaten, not planned: ", "திட்டத்தில் இல்லாமல் சாப்பிட்டது: ") + dishes(s.extra)); s.other.forEach { (a, b) -> Text(tr("${b.title()}: ${measure(b.amount, b.unit)} instead of ${measure(a.amount, a.unit)}", "${b.title()}: ${measure(a.amount, a.unit)} பதிலாக ${measure(b.amount, b.unit)}")) } } } }
        if (d.extras.isNotEmpty()) Text(tr("Also on the plate, beside the planned meals: ", "திட்ட உணவுகளைத் தவிர தட்டில்: ") + dishes(d.extras.flatMap { it.second.items }))
        val usual = d.sides.flatMap { it.plan.usual }.distinct(); val unknown = d.sides.flatMap { it.plan.unknown }.distinct(); val open = d.open.filter { it.day < t || it.day == day }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Heading(tr("What these figures rest on", "இந்த எண்களின் அடிப்படை")); Quiet(tr("${many(d.sides.size, "planned meal")} with something written about it. The food list holds average values, so small differences mean little.", "பதிவுள்ள ${d.sides.size} திட்ட உணவுகள். சராசரி மதிப்புகள் என்பதால் சிறு வித்தியாசங்களுக்குப் பொருளில்லை.")); if (usual.isNotEmpty()) Quiet(tr("The plan names no amount here, so I took a usual portion: ", "திட்டத்தில் அளவு இல்லை, வழக்கமான அளவு எடுத்தேன்: ") + usual.joinToString() + "."); if (unknown.isNotEmpty()) Quiet(tr("Not in the food list and so not counted for the plan: ", "பட்டியலில் இல்லாததால் கணக்கில் இல்லை: ") + unknown.joinToString() + "."); if (what != "week" && one == null && open.isNotEmpty()) Quiet(tr("Nothing is written about ${open.joinToString { slotName(it.p.slot).lowercase() }}, so it is left out on both sides.", "${open.joinToString { slotName(it.p.slot) }}: பதிவு இல்லாததால் இரு பக்கமும் சேர்க்கவில்லை.")) else if (what == "week" && open.isNotEmpty()) Quiet(tr("${many(open.size, "planned meal")} without a word are left out on both sides.", "பதிவில்லாத ${open.size} திட்ட உணவுகள் இரு பக்கமும் சேர்க்கப்படவில்லை.")) } } }

/** After a meal that was not the planned one: how the two compare, in one look. */
@Composable fun CompareCard(day: Int) { val n = nav; val r = rememberRecall(day, day)?.firstOrNull { it.day == day } ?: return; val s = r.sides.filter { it.went == Went.CHANGED || it.went == Went.PARTLY }.maxByOrNull { x -> x.meals.maxOf { it.second.time } } ?: return; val g = Gap.of(s.plan.total, s.ate, Nutrient.KCAL); val p = Gap.of(s.plan.total, s.ate, Nutrient.PROTEIN)
    Column(Modifier.fillMaxWidth().tap(tr("Compare plan and plate", "திட்டத்தையும் தட்டையும் ஒப்பிடு"), shape = RoundedCornerShape(22.dp)) { n.go(Page.Compare(day)) }.background(ink.raised)) { Wood(Modifier.fillMaxWidth(), 0.dp) { Balance(s.plan.total, s.ate, looks(s.plan.items), looks(s.items), high = 168.dp) }
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { Heading(tr("${slotName(s.p.slot)}: plan and plate", "${slotName(s.p.slot)}: திட்டமும் தட்டும்")); Text(if (g == Gap.Unknown) tr("The amounts do not tell how far apart they are.", "அளவுகளிலிருந்து வித்தியாசம் தெரியவில்லை.") else nutrientName(Nutrient.KCAL) + ": " + gapWords(g, Nutrient.KCAL)); if (p != Gap.Unknown) Quiet(nutrientName(Nutrient.PROTEIN) + ": " + gapWords(p, Nutrient.PROTEIN)) }; Sign(Icon.NEXT, ink.quiet, 18.dp) } } }
