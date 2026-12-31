package com.fasih.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.fasih.core.Arabic
import kotlinx.coroutines.delay
import kotlin.math.*

/** ساعة الرسوم المتحركة: 30 إطارا في الثانية تكفي العين وتترك المعالج لتوليد الصوت. تُقرأ عند الرسم فقط فلا تعيد بناء الواجهة. */
@Composable fun clock(on: Boolean = true): FloatState {
    val t = remember { mutableFloatStateOf(0f) }; val ctx = LocalContext.current
    LaunchedEffect(on) { if (!on || android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@LaunchedEffect
        var last = 0L; while (true) withInfiniteAnimationFrameNanos { n -> if (last == 0L) last = n; if (n - last >= 31_000_000L) { t.floatValue += ((n - last) / 1e9f).coerceAtMost(.1f); last = n } } }
    return t
}

/** دخول متتابع: يصعد العنصر ويظهر مرة واحدة. */
@Composable fun Modifier.rise(i: Int = 0): Modifier {
    var seen by rememberSaveable { mutableStateOf(false) }; val a = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) { if (!seen) { delay(70L * i); seen = true; a.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) } }
    return graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 28 * density }
}

/** وضع ألوان التطبيق نفسه، لا إعداد النظام. */
@Composable fun dark() = MaterialTheme.colorScheme.background.luminance() < .5f

/** سطح يُضغط: ينكمش قليلا تحت الإصبع ويرتد. */
@Composable fun Press(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape, color: Color, content: Color, enabled: Boolean = true, body: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .955f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "press")
    Surface(onClick, modifier.graphicsLayer { scaleX = s; scaleY = s }, enabled, shape, color, content, interactionSource = src, content = body)
}

/** الحروف بلونها والحركات ذهبية تُرسم من اليمين إلى اليسار كأن قلما يشكّلها. الطبقتان متطابقتا العرض لأن الحركة لا عرض لها. */
@Composable fun Marked(text: String, style: TextStyle, ink: Color, marks: Color, modifier: Modifier = Modifier, lines: Int = 1, wait: Int = 0, ms: Int = 1100) {
    val p = remember(text) { Animatable(0f) }; LaunchedEffect(text) { p.animateTo(1f, tween(ms, wait, LinearOutSlowInEasing)) }; val bare = remember(text) { Arabic.strip(text) }
    Box(modifier) {
        Text(text, Modifier.clearAndSetSemantics {}.drawWithContent { clipRect(left = size.width * (1 - p.value), top = -size.height, bottom = 2 * size.height) { this@drawWithContent.drawContent() } }, color = marks, style = style, maxLines = lines, overflow = TextOverflow.Visible)
        Text(bare, color = ink, style = style, maxLines = lines, overflow = TextOverflow.Visible)
    }
}

/** جسم الصوت: شكل حي يتموج، لكل صوت لونه وعدد موجاته، ويتسع مع شدة الكلام. */
@Composable fun Orb(v: Voice, modifier: Modifier = Modifier, live: Boolean = true) {
    val t = clock(live); val a = Color(v.tint.first); val b = Color(v.tint.second); val k = 2 + VOICES.indexOf(v) % 4; val path = remember { Path() }
    Canvas(modifier.aspectRatio(1f)) { val now = t.floatValue; val lv = if (live) Reader.level else 0f; val r = size.minDimension * .33f
        drawCircle(Brush.radialGradient(listOf(b.copy(alpha = .30f + .25f * lv), Color.Transparent), radius = size.minDimension / 2), size.minDimension / 2)
        for (layer in 2 downTo 0) { path.rewind(); val amp = .045f + .03f * layer + .10f * lv; val rr = r * (1f + .09f * layer)
            for (q in 0..72) { val th = q * PI.toFloat() / 36; val m = 1 + amp * sin(k * th + now * (.9f + .3f * layer) + layer) + amp * .6f * sin((k + 1) * th - now * 1.25f + 2 * layer)
                val x = center.x + rr * m * cos(th); val y = center.y + rr * m * sin(th); if (q == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            path.close(); if (layer > 0) drawPath(path, b.copy(alpha = .20f / layer)) else drawPath(path, Brush.linearGradient(listOf(b, a), center - Offset(r, r), center + Offset(r, r))) } }
}

/** حلقة التجهيز: أشعة كموجة صوتية تمتلئ مع النسبة، ثم تتناثر حركات عند الاكتمال. */
@Composable fun Ring(progress: Float, on: Boolean, done: Boolean, v: Voice, modifier: Modifier = Modifier, inside: @Composable BoxScope.() -> Unit) {
    val t = clock(on || done); val p by animateFloatAsState(progress, tween(900, easing = FastOutSlowInEasing), label = "ring"); val b = Color(v.tint.second)
    val burst = remember { Animatable(0f) }; LaunchedEffect(done) { if (done) burst.animateTo(1f, tween(1500, easing = LinearOutSlowInEasing)) }
    Box(modifier.aspectRatio(1f), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val n = 84; val R = size.minDimension / 2; val r0 = R * .68f; val now = t.floatValue
            drawCircle(Brush.radialGradient(listOf(Color(v.tint.first).copy(alpha = .55f), Color.Transparent), radius = R), R)
            for (i in 0 until n) { val f = i / n.toFloat(); val th = -PI.toFloat() / 2 - f * 2 * PI.toFloat()                     // تمتلئ عكس عقارب الساعة، باتجاه القراءة
                val fill = ((p * n - i)).coerceIn(0f, 1f); val wave = .5f + .5f * sin(i * .55f + now * 3f) * cos(i * .21f - now * 1.7f)
                val head = if (on) exp(-abs(p * n - i) / 3f) else 0f; val len = R * (.045f + fill * (.05f + .10f * wave) + .10f * head)
                val d = Offset(cos(th), sin(th)); drawLine(if (fill > 0) lerp(b, Color.White, head * .8f).copy(alpha = .35f + .65f * fill) else Color.White.copy(alpha = .16f), center + d * r0, center + d * (r0 + len), R * .018f, StrokeCap.Round) }
            val q = burst.value; if (q > 0f && q < 1f) for (i in 0 until 40) { val th = i * 2.399f; val far = R * (.55f + q * (.35f + .5f * ((i * 37 % 17) / 17f))); val c = center + Offset(cos(th), sin(th)) * far + Offset(0f, q * q * R * .15f)
                val col = (if (i % 3 == 0) Color.White else if (i % 3 == 1) Saffron else b).copy(alpha = 1 - q); val s = R * .045f
                if (i % 4 == 3) drawCircle(col, s * .6f, c, style = Stroke(R * .014f)) else drawLine(col, c + Offset(s, -s * .5f), c - Offset(s, -s * .5f), R * .018f, StrokeCap.Round) } }
        inside() }
}

/** شريط الموضع على هيئة موجة: المسموع بلون الصوت، والجاهز أخف، وما لم يُجهز باهت. يُسحب ويُلمس. */
@Composable fun Wave(share: Float, ready: (Float) -> Boolean, tint: Color, playing: Boolean, modifier: Modifier = Modifier, label: String, seek: (Float) -> Unit) {
    val t = clock(playing); val base = MaterialTheme.colorScheme.onSurface; var drag by remember { mutableStateOf<Float?>(null) }; val pos by animateFloatAsState(share, tween(350), label = "pos"); val go by rememberUpdatedState(seek)
    Canvas(modifier.fillMaxWidth().height(44.dp())
        .semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f); setProgress { go(it); true } }
        .pointerInput(Unit) { detectTapGestures { go((1 - it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) { detectHorizontalDragGestures({ drag = (1 - it.x / size.width).coerceIn(0f, 1f) }, { drag?.let(go); drag = null }, { drag = null }) { c, _ -> drag = (1 - c.position.x / size.width).coerceIn(0f, 1f) } }) {
        val w = size.width; val step = 6 * density; val n = (w / step).toInt(); val at = drag ?: pos; val now = t.floatValue; val lv = if (playing) Reader.level else 0f
        for (i in 0 until n) { val f = (i + .5f) / n; val near = exp(-abs(f - at) * 18); val h = size.height * (.16f + .34f * abs(sin(i * 1.7f) * cos(i * .63f)) + near * (.12f + .45f * lv * (.6f + .4f * sin(now * 9 + i)))).coerceAtMost(1f)
            val x = w - (i + .5f) * step; val c = if (f <= at) tint else if (ready(f)) tint.copy(alpha = .38f) else base.copy(alpha = .13f)
            drawLine(c, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), 3 * density, StrokeCap.Round) } }
}
private fun Int.dp() = androidx.compose.ui.unit.Dp(toFloat())
