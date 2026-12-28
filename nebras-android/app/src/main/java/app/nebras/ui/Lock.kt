package app.nebras.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.nebras.NebrasVm
import app.nebras.data.PinCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val PIN_LENGTH = 6
private val Drawn = CubicBezierEasing(.45f, 0f, .15f, 1f)

/** Welcome, then the PIN. A returning user gets a shorter version of the same opening. */
@Composable
fun LockLayer(vm: NebrasVm) {
    val first = remember { !vm.hasPin }
    var stage by rememberSaveable { mutableStateOf(if (vm.hasPin) "pin" else "welcome") }
    val draw = remember { Animatable(0f) }
    val fill = remember { Animatable(0f) }
    val wave = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val time by clock(62.83f)

    LaunchedEffect(Unit) {
        val k = if (first) 1f else .4f
        draw.animateTo(1f, tween((2600 * k).toInt(), easing = Drawn))
        launch { fill.animateTo(1f, tween(500)) }
        launch { wave.animateTo(1f, tween((2200 * k).toInt(), easing = LinearEasing)) }
        delay((250 * k).toLong())
        words.animateTo(1f, tween((900 * k).toInt(), easing = FastOutSlowInEasing))
    }
    fun skip() = scope.launch { draw.snapTo(1f); fill.snapTo(1f); wave.snapTo(1f); words.snapTo(1f) }

    val up by animateFloatAsState(if (stage == "welcome") 0f else 1f, spring(stiffness = 120f, dampingRatio = .8f), label = "up")
    Box(Modifier.fillMaxSize().background(Ink.Deep).clickable(remember { MutableInteractionSource() }, null, onClick = { if (draw.value < 1f) skip() })) {
        TileWall({ wave.value }, { time })
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height((110 * (1 - up) + 12).dp))
            Rosette({ draw.value }, Modifier.size((230 - 130 * up).dp), fill = { fill.value }, turn = { time / 62.83f * 360f * fill.value })
            if (stage == "welcome") {
                Spacer(Modifier.height(28.dp))
                Column(Modifier.graphicsLayer { alpha = words.value; translationY = (1 - words.value) * 60f }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("نبراس", style = MaterialTheme.typography.displayLarge, color = Ink.Cream)
                    Text("اسأل عن أي شيء، واختبر نفسك في أي موضوع.", Modifier.padding(top = 6.dp).widthIn(max = 300.dp),
                        style = MaterialTheme.typography.bodyLarge, color = Ink.Mist, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(56.dp))
                    Pill("ابدأ", { stage = "pin" }, Modifier.widthIn(min = 220.dp), enabled = words.value > .5f)
                }
            } else {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.graphicsLayer { alpha = if (first) 1f else words.value }) {
                    if (vm.hasPin) EnterPin(vm) else NewPin("اختر رمزًا من ستة أرقام", "سيُطلب منك كلما فتحت التطبيق") { vm.createPin(it) }
                }
            }
        }
    }
}

@Composable
private fun EnterPin(vm: NebrasVm) {
    var message by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(vm.vault.lockedSeconds()) }
    var forgot by remember { mutableStateOf(false) }
    LaunchedEffect(wait > 0) {
        while (wait > 0) { delay(500); wait = vm.vault.lockedSeconds() }
        message = null
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PinPad("أدخل رمزك", if (wait > 0) "محاولات كثيرة. انتظر ${wait / 60}:${"%02d".format(java.util.Locale.ROOT, wait % 60)}" else message, message != null || wait > 0, wait == 0) { pin ->
            when (val r = vm.check(pin)) {
                PinCheck.Ok -> true
                is PinCheck.Wrong -> { message = "الرمز غير صحيح. " + when (r.triesLeft) { 1 -> "بقيت محاولة واحدة"; 2 -> "بقيت محاولتان"; else -> "بقيت ${r.triesLeft} محاولات" }; false }
                is PinCheck.Locked -> { wait = r.seconds; false }
            }.also { if (it) { delay(260); vm.unlock() } }
        }
        TextButton({ forgot = true }) { Text("نسيت الرمز؟", color = Ink.Mist) }
    }
    if (forgot) AlertDialog(
        onDismissRequest = { forgot = false },
        title = { Text("البدء من جديد") },
        text = { Text("لا يمكن استعادة الرمز. يمكنك تعيين رمز جديد، لكن ستُحذف كل المحادثات والامتحانات من هذا الجهاز نهائيًا.") },
        confirmButton = { TextButton({ forgot = false; vm.wipeAll() }) { Text("احذف وابدأ من جديد", color = Ink.Clay) } },
        dismissButton = { TextButton({ forgot = false }) { Text("إلغاء") } },
    )
}

/** Asks twice; [onDone] gets the PIN once both entries match. */
@Composable
fun NewPin(title: String, hint: String, onDone: suspend (String) -> Unit) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    PinPad(if (firstPin == null) title else "أعد إدخال الرمز للتأكيد", message ?: if (firstPin == null) hint else null, message != null, true) { pin ->
        val f = firstPin
        when {
            f == null && weak(pin) -> { message = "هذا الرمز سهل التخمين. اختر غيره"; false }
            f == null -> { firstPin = pin; message = null; null }
            f == pin -> { delay(260); onDone(pin); true }
            else -> { firstPin = null; message = "الرمزان غير متطابقين. ابدأ من جديد"; false }
        }
    }
}

fun weak(pin: String): Boolean = pin.toSet().size == 1 || pin.zipWithNext { a, b -> b - a }.toSet().let { it == setOf(1) || it == setOf(-1) }

/** [onFull] returns true on success, false to shake and clear, null to clear quietly. */
@Composable
fun PinPad(title: String, note: String?, bad: Boolean, enabled: Boolean, onFull: suspend (String) -> Boolean?) {
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    fun press(d: Char) {
        if (!enabled || busy || pin.length >= PIN_LENGTH) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pin += d
        if (pin.length == PIN_LENGTH) {
            busy = true
            scope.launch {
                delay(160)
                val r = onFull(pin)
                if (r == false) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    for (x in listOf(26f, -22f, 16f, -10f, 0f)) shake.animateTo(x, tween(55))
                }
                if (r != true) pin = ""
                busy = false
            }
        }
    }

    Column(Modifier.widthIn(max = 340.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(note.orEmpty(), Modifier.heightIn(min = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = if (bad) Ink.Clay else Ink.Mist, textAlign = TextAlign.Center)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.padding(vertical = 18.dp).graphicsLayer { translationX = shake.value.dp.toPx() / 2 }
                .semantics { contentDescription = "أُدخل ${pin.length} من $PIN_LENGTH" }, Arrangement.spacedBy(12.dp)) {
                repeat(PIN_LENGTH) { i -> PinTile(i < pin.length, bad && pin.isEmpty()) }
            }
            Column(Modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }, Arrangement.spacedBy(8.dp)) {
                listOf("123", "456", "789", " 0<").forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        row.forEach { ch ->
                            Box(Modifier.weight(1f).aspectRatio(1.55f), Alignment.Center) {
                                when (ch) {
                                    ' ' -> Unit
                                    '<' -> IconBtn(Icons.Erase, "مسح", { if (!busy) pin = pin.dropLast(1) }, size = 60.dp)
                                    else -> Box(Modifier.fillMaxSize().press(enabled) { press(ch) }
                                        .background(Ink.Panel.copy(alpha = .92f), androidx.compose.foundation.shape.CutCornerShape(14.dp)), Alignment.Center) {
                                        Text(ch.toString(), style = MaterialTheme.typography.headlineLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinTile(on: Boolean, bad: Boolean) {
    val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .45f, stiffness = 500f), label = "tile")
    Canvas(Modifier.size(34.dp)) {
        val r = size.minDimension / 2
        drawPath(starPath(center, r * .92f), if (bad) Ink.Clay else Ink.Line, style = Stroke(1.6.dp.toPx()))
        if (k > .01f) drawPath(starPath(center, r * .92f * k, turn = (1 - k) * .8f), Ink.Saffron)
    }
}
