package com.waraqati.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.waraqati.app.Lock as Guard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class Page(val title: String, val text: String)
private val PAGES = listOf(
    Page("أهلًا بك في ورقتي", "من خط يدك إلى امتحان مطبوع أنيق، في دقائق."),
    Page("ستايلات لكل ذوق", "اختر شكل الورقة ولونها وحجم خطها، وأضف الصور والأشكال الهندسية."),
    Page("مساعد ذكي معك", "اطلب التعديل بكلامك، وأرفق صورة أو ملفًا. تُرسل الورقة وما ترفقه إلى خدمة ذكاء اصطناعي عبر الإنترنت."),
)

@Composable
fun WelcomeScreen(lock: Guard) {
    var pin by rememberSaveable { mutableStateOf(false) }
    AnimatedContent(pin, transitionSpec = { turn(targetState) }, label = "welcome") { choosing ->
        if (choosing) { BackHandler { pin = false }; PinScreen(lock, create = true, note = "احمِ امتحاناتك برمز من 4 أرقام", skip = { lock.finishWelcome() }) { lock.finishWelcome() } }
        else NightSky {
            val pager = rememberPagerState { PAGES.size }; val scope = rememberCoroutineScope()
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                HorizontalPager(pager, Modifier.weight(1f)) { i ->
                    val off = (pager.currentPage - i) + pager.currentPageOffsetFraction
                    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).graphicsLayer { val a = kotlin.math.abs(off).coerceAtMost(1f); alpha = 1 - a * .8f; scaleX = 1 - a * .18f; scaleY = scaleX }, Arrangement.Center, Alignment.CenterHorizontally) {
                        Box(Modifier.enter(0).fillMaxWidth().weight(1f, false).height(300.dp), Alignment.Center) { when (i) { 0 -> HandToPrint(Modifier.fillMaxSize()); 1 -> FanOfSheets(Modifier.fillMaxSize()); else -> TalkingBubbles(Modifier.fillMaxSize()) } }
                        Spacer(Modifier.height(30.dp))
                        Text(PAGES[i].title, Modifier.enter(2), color = Color.White, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(PAGES[i].text, Modifier.enter(3), color = Color(0xFFD5DEF5), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    }
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(PAGES.size) { i -> val w by animateDpAsState(if (i == pager.currentPage) 26.dp else 8.dp, spring(.6f, 300f), label = "dot"); Box(Modifier.size(w, 8.dp).background(if (i == pager.currentPage) Gold else Color(0x66FFFFFF), CircleShape)) }
                }
                val last = pager.currentPage == PAGES.lastIndex
                Button({ if (last) pin = true else scope.launch { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(520, easing = FastOutSlowInEasing)) } }, Modifier.padding(horizontal = 28.dp).fillMaxWidth().height(56.dp).shine(), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(Gold, Color(0xFF1B2440))) {
                    AnimatedContent(last, label = "next") { Text(if (it) "ابدأ" else "التالي", style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

/** Asks for the code, or with [create] lets the teacher choose one by typing it twice. */
@Composable
fun PinScreen(lock: Guard, create: Boolean, note: String, skip: (() -> Unit)? = null, back: (() -> Unit)? = null, done: () -> Unit) {
    var typed by remember { mutableStateOf("") }; var first by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var ok by remember { mutableStateOf(false) }
    var wait by remember { mutableLongStateOf(if (create) 0 else lock.wait()) }
    val shake = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val touch = LocalHapticFeedback.current
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(500); wait = lock.wait() } }
    back?.let { BackHandler(onBack = it) }

    fun wrong(text: String) { typed = ""; message = text; touch.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { shake.snapTo(1f); shake.animateTo(0f, spring(.18f, 900f)) } }
    fun finish() { ok = true; scope.launch { delay(420); done() } }
    fun type(d: String) {
        if (busy || ok || wait > 0 || typed.length >= 4) return
        touch.performHapticFeedback(HapticFeedbackType.TextHandleMove); message = null; typed += d
        if (typed.length < 4) return
        busy = true; val pin = typed
        scope.launch {
            delay(130)   // the fourth dot is seen before anything happens
            if (!create) { if (lock.check(pin)) finish() else { wait = lock.wait(); wrong("الرمز غير صحيح") } }
            else if (first == null) { first = pin; typed = "" }
            else if (first == pin) { lock.setPin(pin); finish() } else { first = null; wrong("الرمزان مختلفان. ابدأ من جديد") }
            busy = false
        }
    }

    NightSky {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(.7f))
            val pop by animateFloatAsState(if (ok) 1.25f else 1f, spring(.4f, 400f), label = "pop")
            Box(Modifier.enter(0).graphicsLayer { scaleX = pop; scaleY = pop }.size(84.dp).background(Color(0x26FFFFFF), CircleShape), Alignment.Center) { if (ok) Tick(Modifier.size(52.dp)) else Icon(Icons.Rounded.Lock, null, Modifier.size(38.dp), tint = Gold) }
            Spacer(Modifier.height(18.dp))
            AnimatedContent(if (first != null) "أعد كتابة الرمز" else note, label = "note") { Text(it, Modifier.fillMaxWidth(), color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(26.dp))
            Row(Modifier.graphicsLayer { translationX = shake.value * 26.dp.toPx() }.semantics { contentDescription = "كُتب ${typed.length} من 4 أرقام" }, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                repeat(4) { i -> val on = i < typed.length || ok; val s by animateFloatAsState(if (on) 1f else .62f, spring(.35f, 500f), label = "dot")
                    Box(Modifier.size(20.dp).graphicsLayer { scaleX = s; scaleY = s }.background(if (on) Gold else Color(0x55FFFFFF), CircleShape)) }
            }
            Text(if (wait > 0) "محاولات كثيرة. انتظر ${(wait + 999) / 1000} ثانية" else message.orEmpty(), Modifier.padding(top = 16.dp).heightIn(min = 26.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Color(0xFFFFC2B8), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((r, row) in listOf("123", "456", "789", " 0<").withIndex()) Row(Modifier.enter(r + 1).fillMaxWidth(), Arrangement.SpaceEvenly) {
                        for (c in row) when (c) {
                            ' ' -> Spacer(Modifier.size(70.dp))
                            '<' -> Box(Modifier.press { if (!busy) typed = typed.dropLast(1) }.size(70.dp), Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.Backspace, "مسح رقم", tint = Color.White) }
                            else -> Box(Modifier.press { type("$c") }.size(70.dp).clip(CircleShape).background(Color(0x22FFFFFF)), Alignment.Center) { Text("$c", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            when { skip != null -> TextButton(skip) { Text("بدون رمز الآن", color = Color(0xFFD5DEF5)) }; back != null -> TextButton(back) { Text("إلغاء", color = Color(0xFFD5DEF5)) }; !create -> Forgotten(lock, done) }
        }
    }
}

/** The phone's own screen lock proves who is asking; without one there is nothing to check against. */
@Composable
private fun Forgotten(lock: Guard, done: () -> Unit) {
    val ctx = LocalContext.current; var none by remember { mutableStateOf(false) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) { lock.removePin(); done() } }
    TextButton({
        @Suppress("DEPRECATION") val i = (ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).createConfirmDeviceCredentialIntent("ورقتي", "أكّد قفل شاشة جوالك لإلغاء الرمز")
        if (i == null) none = true else runCatching { lock.errand(); confirm.launch(i) }.onFailure { none = true }
    }) { Text("نسيت الرمز؟", color = Color(0xFFD5DEF5)) }
    if (none) AlertDialog({ none = false }, confirmButton = { TextButton({ none = false }) { Text("حسنًا") } }, text = { Text("يُلغى الرمز بقفل شاشة الجوال، ولا يوجد قفل على هذا الجوال. أضف قفل شاشة من إعدادات الجوال ثم عد إلى هنا.") })
}

/** Back must not get past the code. */
@Composable
fun LeaveOnBack() { val activity = LocalActivity.current; BackHandler { activity?.moveTaskToBack(true) } }
