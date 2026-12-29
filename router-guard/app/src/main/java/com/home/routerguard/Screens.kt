package com.home.routerguard

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as Sys
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** تعديل جهاز موجود (known) أو إضافة جهاز. mac=null: إضافة يدوية. */
data class Edit(val mac: String?, val known: Device?)

private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
private fun open(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i) }
    .onFailure { runCatching { ctx.startActivity(Intent(Sys.ACTION_SETTINGS)) } }

// ───────────────────────── الآن ─────────────────────────

@Composable
fun NowScreen(act: Activity, st: AppState, now: Long, edit: (Edit) -> Unit, cut: (CutJob) -> Unit, openRouter: () -> Unit) {
    val present = st.guard.present.values.sortedBy { it.firstSeen }
    val strangers = present.filter { Guard.isStranger(it, st.byMac) }
    val active = present.filter { !Guard.isStranger(it, st.byMac) }
    // الأحدث مغادرةً أولاً
    val offline = st.devices.filter { it.mac !in st.guard.present }.sortedByDescending { st.guard.lastKnown[it.mac]?.time ?: 0 }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { CountCard(st, now) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val big = Modifier.weight(1f).heightIn(min = 54.dp)
                if (st.settings.monitoring) OutlinedButton({ MonitorService.stop(act) }, big) { Text("أوقف المراقبة") }
                else Button({ MonitorService.start(act) }, big) { Text("ابدأ المراقبة", fontWeight = FontWeight.Bold) }
                FilledTonalButton({ Engine.scanNow(act) }, big, enabled = !st.scanning) { Text(if (st.scanning) "يفحص الآن…" else "افحص الآن") }
            }
        }
        if (st.ringing != null) item {
            Notice(alarmTitle(st.ringing, st.settings.limit), "المنبه يرن الآن.", "إيقاف المنبه") { Alarm.stop(act) }
        }
        item { Problems(act, st, openRouter) }
        section("غرباء", strangers.size)
        items(strangers, { it.mac }) { SeenRow(st, it, now, true, cut) { edit(Edit(it.mac, null)) } }
        section(if (st.live) "نشط الآن" else "كان نشطاً", active.size, always = true)
        if (active.isEmpty()) item {
            Hint(if (st.guard.lastStep == 0L) "اضغط «افحص الآن» لترى الأجهزة المتصلة. يستغرق الفحص نحو 13 ثانية." else "لا يوجد جهاز معروف متصل.")
        }
        items(active, { it.mac }) { s -> SeenRow(st, s, now, false, cut) { edit(Edit(s.mac, st.byMac[s.mac])) } }
        section("غير نشط", offline.size)
        items(offline, { it.mac }) { d ->
            RowCard({ edit(Edit(d.mac, d)) }) {
                Dot(MaterialTheme.colorScheme.outlineVariant)
                Text(d.name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(horizontalAlignment = Alignment.End) {
                    if (d.mac in st.cut) Text("عليه بلوك", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                    else st.guard.lastKnown[d.mac]?.let {
                        Text("آخر ظهور ${ago(it.time, now)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BlockButton(st, d.mac, d.name, cut)
                }
            }
        }
    }
}

@Composable
private fun CountCard(st: AppState, now: Long) {
    val limit = st.settings.limit
    val count = st.count
    val over = count > limit
    Surface(shape = RoundedCornerShape(28.dp), color = when { !st.live -> Color(0xFF55676A); over -> Alert; else -> Color(0xFF14323A) }, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("$count", fontSize = 84.sp, lineHeight = 84.sp, fontWeight = FontWeight.Black)
                Column {
                    Text(activeWord(count), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when { !st.live -> "آخر عدد معروف، وليس الآن"; over -> "تجاوز الحد ($limit)"; count == limit -> "وصل الحد، والتالي يرنّ"; else -> "المنبه يرن فوق $limit" },
                        color = Color.White.copy(alpha = .85f),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(maxOf(limit, count).coerceAtMost(24)) { i ->
                    val c = when { i >= limit -> Color.White; i < count -> Amber; else -> Color.White.copy(alpha = .18f) }
                    Box(Modifier.weight(1f).height(10.dp).background(c, RoundedCornerShape(5.dp)))
                }
            }
            val last = if (st.guard.lastStep == 0L) "" else "، آخر قراءة ${ago(st.guard.lastStep, now)}"
            Text((if (st.settings.monitoring) "المراقبة تعمل" else "المراقبة متوقفة") + last, fontSize = 14.sp, color = Color.White.copy(alpha = .85f))
        }
    }
}

/** كل ما يمنع المنبه من العمل، مع زر يحلّه. */
@SuppressLint("BatteryLife")
@Composable
private fun Problems(act: Activity, st: AppState, openRouter: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val pkg = Uri.parse("package:${act.packageName}")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (st.devices.isEmpty()) {
            if (st.guard.present.keys.none { Mac.normalize(it) != null }) Notice("لم تسجّل أي جهاز بعد", "اضغط «افحص الآن»، ثم سجّل أجهزة بيتك. بعدها يرن المنبه لأي جهاز غريب.", null) {}
            else Notice("هل كل هذه الأجهزة لبيتك؟", "سجّلها كلها بضغطة، ثم سمِّها من تبويب «الأجهزة». إن كان بينها غريب فعرّف أجهزتك واحداً واحداً.", "سجّلها كلها", Repo::registerAllPresent)
        }
        when (st.status) {
            Status.OK, Status.NEVER -> Unit
            Status.OTHER_ROUTER -> Notice(statusText(st), "لا يرن المنبه خارج البيت. إن كنت غيّرت الراوتر فاعتمد الجديد.", "هذا راوتر بيتي") {
                Repo.settings { it.copy(homeRouterMac = null) }; Engine.scanNow(act)
            }
            Status.BLOCKED, Status.PAGE_EMPTY -> Notice(
                statusText(st), "سجّل الدخول في صفحة الراوتر وافتح قائمة الأجهزة المتصلة، ثم اختر «راقب من هذه الصفحة».", "افتح صفحة الراوتر", openRouter,
            )
            else -> Notice(statusText(st), "المراقبة تنتظر، وتعود وحدها عند الاتصال بشبكة البيت.", null) {}
        }
        key(tick) {
            if (!NotificationManagerCompat.from(act).areNotificationsEnabled())
                Notice("الإشعارات مغلقة", "بدونها لا تظهر شاشة المنبه فوق القفل.", "فعّل الإشعارات") {
                    open(act, if (Build.VERSION.SDK_INT >= 26) Intent(Sys.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Sys.EXTRA_APP_PACKAGE, act.packageName)
                    else Intent(Sys.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
                }
            if (Build.VERSION.SDK_INT >= 23 && !act.service<PowerManager>().isIgnoringBatteryOptimizations(act.packageName))
                Notice("توفير البطارية قد يوقف المراقبة", "اسمح للتطبيق بالعمل في الخلفية كي يرن والشاشة مطفأة.", "اسمح بالعمل") {
                    open(act, Intent(Sys.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                }
            if (Build.VERSION.SDK_INT >= 34 && !act.service<NotificationManager>().canUseFullScreenIntent())
                Notice("شاشة المنبه الكاملة غير مسموحة", "الصوت سيعمل، لكن الشاشة لن تضيء وحدها.", "اسمح بها") {
                    open(act, Intent(Sys.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
                }
        }
    }
}

@Composable
private fun SeenRow(st: AppState, s: Seen, now: Long, stranger: Boolean, cut: (CutJob) -> Unit, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val d = st.byMac[s.mac]
    RowCard(click, if (stranger) c.errorContainer else c.surfaceContainerLowest) {
        Dot(if (stranger) c.error else if (s.misses == 0) Color(0xFF2FA36B) else Amber)
        Column(Modifier.weight(1f)) {
            Text(st.nameOf(s) + if (s.self && d != null) " (هذا الهاتف)" else "", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            val unnamed = Mac.normalize(s.mac) == null
            val mac = if (unnamed) "" else s.mac
            Text(ltr(listOf(mac, s.ip).filter { it.isNotEmpty() }.joinToString("   ")), fontSize = 13.sp, color = c.onSurfaceVariant)
            if (stranger && Mac.isRandom(s.mac))
                Text("عنوان عشوائي: قد يكون جوالاً من العائلة فُعّل فيه «ماك خاص».", fontSize = 13.sp, color = c.onErrorContainer)
            if (unnamed && st.devices.any { it.mac !in st.guard.present }) Text("اضغط لتختار اسمه من القائمة", fontSize = 13.sp, color = c.primary)
            if (d?.counted == false) Text("لا يدخل في العدد", fontSize = 13.sp, color = c.onSurfaceVariant)
            st.cut[s.mac]?.let { if (now - it > 180_000) Text("عملت له بلوك، لكنه ما زال متصلاً", fontSize = 13.sp, color = c.error) }
        }
        if (stranger) Column(horizontalAlignment = Alignment.End) {
            Text("عرّفه", color = c.error, fontWeight = FontWeight.Bold)
            BlockButton(st, s.mac, st.nameOf(s), cut)
        }
        else Column(horizontalAlignment = Alignment.End) {
            Text("منذ ${clock(s.firstSeen)}", fontSize = 13.sp, color = c.onSurfaceVariant)
            if (s.misses > 0) Text("ردّ ${ago(s.lastSeen, now)}", fontSize = 13.sp, color = c.onSurfaceVariant)
            BlockButton(st, s.mac, st.nameOf(s), cut)
        }
    }
}

// ───────────────────────── الأجهزة ─────────────────────────

@Composable
fun DevicesScreen(st: AppState, cut: (CutJob) -> Unit, edit: (Edit) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("الأجهزة المعروفة", "أي ماك خارج هذه القائمة يُعدّ غريباً ويرن له المنبه.") }
        items(st.devices, { it.mac }) { d ->
            RowCard({ edit(Edit(d.mac, d)) }) {
                Dot(if (d.mac in st.guard.present) Color(0xFF2FA36B) else MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.weight(1f)) {
                    Text(d.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text(ltr(d.mac) + if (d.counted) "" else "  لا يدخل في العدد", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("تعديل", color = MaterialTheme.colorScheme.primary)
                    BlockButton(st, d.mac, d.name, cut)
                }
            }
        }
        item { Button({ edit(Edit(null, null)) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("أضف جهازاً") } }
    }
}

/** أندرويد لا يكشف للتطبيق ماك الهاتف نفسه، فيختاره المستخدم من قائمته مرة واحدة. */
@Composable
private fun SelfDialog(st: AppState, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text("أي جهاز هو هذا الهاتف؟") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            st.devices.forEach { d ->
                Text(d.name, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { chooseSelf(d.mac); close() }.padding(vertical = 13.dp, horizontal = 8.dp), fontSize = 17.sp)
            }
        }
    },
    confirmButton = { TextButton(close) { Text("إلغاء") } },
)

/** يحوّل السطر المجهول «هذا الهاتف» إلى الاسم المختار فوراً، دون انتظار الفحص التالي. */
private fun chooseSelf(mac: String) = Repo.update { st ->
    val present = st.guard.present.values.filter { it.self || it.mac != mac }
        .associate { s -> (if (s.self) s.copy(mac = mac) else s).let { it.mac to it } }
    st.copy(settings = st.settings.copy(selfMac = mac), guard = st.guard.copy(present = present))
}

@Composable
fun EditDialog(st: AppState, e: Edit, cut: (CutJob) -> Unit, close: () -> Unit) {
    if (e.mac != null && Mac.normalize(e.mac) == null) return SelfDialog(st, close)
    var name by remember { mutableStateOf(e.known?.name ?: "") }
    var mac by remember { mutableStateOf(e.mac ?: "") }
    var counted by remember { mutableStateOf(e.known?.counted ?: true) }
    var self by remember { mutableStateOf(e.mac != null && st.settings.selfMac == e.mac) }
    var guarded by remember { mutableStateOf(e.known?.guarded == true) }
    val locked = e.mac != null && st.isLocked(e.mac)
    val clean = Mac.normalize(mac)
    val taken = clean != null && clean != e.known?.mac && clean in st.byMac
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (e.known != null) "تعديل الجهاز" else "إضافة جهاز معروف") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(
                    mac, { mac = it }, label = { Text("الماك") }, singleLine = true, placeholder = { Text(ltr("AA:BB:CC:DD:EE:FF")) },
                    isError = mac.isNotBlank() && clean == null || taken,
                    supportingText = {
                        if (taken) Text("هذا الماك مسجّل باسم ${st.byMac[clean]?.name}")
                        else if (mac.isNotBlank() && clean == null) Text("اكتب 12 خانة هكذا: ${ltr("AA:BB:CC:DD:EE:FF")}")
                    },
                )
                SwitchRow("يدخل في العدد", "أغلقه للتلفاز أو الطابعة أو مقوّي الشبكة", counted) { counted = it }
                SwitchRow("هذا هو هذا الهاتف", "فعّله إن لم يتعرّف التطبيق على هاتفك وحده", self) { self = it }
                if (locked) Text("محمي دائماً: لا يمكن عمل بلوك له.", color = MaterialTheme.colorScheme.primary)
                else SwitchRow("محمي من البلوك", "يخفي زر «بلوك» لهذا الجهاز", guarded) { guarded = it }
                if (e.known != null && st.canCut(e.known.mac)) {
                    val restore = e.known.mac in st.cut
                    OutlinedButton({ close(); cut(CutJob(e.known.mac, e.known.name, restore)) }, Modifier.fillMaxWidth()) {
                        Text(if (restore) "فك البلوك" else "بلوك")
                    }
                }
                if (e.known != null) TextButton({ Repo.removeDevice(e.known.mac); close() }) {
                    Text("احذف من المعروفين", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button({
                Repo.putDevice(Device(clean!!, name.trim(), counted, guarded), e.known?.mac)
                if (self) chooseSelf(clean) else Repo.settings {
                    if (it.selfMac == clean || it.selfMac == e.known?.mac) it.copy(selfMac = null) else it
                }
                close()
            }, enabled = name.isNotBlank() && clean != null && !taken) { Text("حفظ") }
        },
        dismissButton = { TextButton(close) { Text("إلغاء") } },
    )
}

// ───────────────────────── الراوتر ─────────────────────────

@Composable
fun RouterScreen(act: Activity, st: AppState, job: CutJob?, endCut: () -> Unit, leave: () -> Unit, edit: (Edit) -> Unit) {
    BackHandler { if (!RouterPage.back()) leave() }
    val scope = rememberCoroutineScope()
    var read by remember { mutableStateOf<List<String>?>(null) }
    val pageMode = st.settings.source == Source.PAGE
    DisposableEffect(job) { RouterPage.cutting = job != null; onDispose { RouterPage.cutting = false } }
    Column(Modifier.fillMaxSize()) {
        if (job != null) CutPanel(act, st, job, endCut)
        else Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (pageMode) "المراقبة تقرأ من هذه الصفحة. أبقِ قائمة الأجهزة مفتوحة هنا."
                else "سجّل الدخول وافتح قائمة الأجهزة المتصلة، ثم اضغط «اقرأ الأجهزة».",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ scope.launch { read = RouterPage.read(refresh = false) } }, Modifier.weight(1f)) { Text("اقرأ الأجهزة") }
                OutlinedButton({ RouterPage.openHome(act) }, Modifier.weight(1f)) { Text("ارجع للبداية") }
            }
        }
        val crashed by RouterPage.crashed.collectAsStateWithLifecycle()
        var attempt by remember { mutableIntStateOf(0) }
        if (crashed) Box(Modifier.padding(16.dp)) {
            Notice("توقفت الصفحة عن العمل", "أعد فتحها ثم سجّل الدخول من جديد.", "أعد فتح الصفحة") { RouterPage.crashed.value = false; attempt++ }
        } else key(attempt) { AndroidView(
            factory = { FrameLayout(it).apply { addView(RouterPage.attach(act), FrameLayout.LayoutParams(-1, -1)) } },
            onRelease = { RouterPage.detach(act) },
            modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Color.White),
        ) }
    }
    read?.let { list ->
        AlertDialog(
            onDismissRequest = { read = null },
            title = { Text(if (list.isEmpty()) "لا توجد ماكات في هذه الصفحة" else "في الصفحة ${list.size} ماك") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.isEmpty()) Text("افتح صفحة قائمة الأجهزة المتصلة (Clients أو DHCP List أو Wireless Statistics) ثم أعد القراءة.")
                    list.forEach { m ->
                        val d = st.byMac[m]
                        val router = m == st.settings.homeRouterMac
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !router) { read = null; edit(Edit(m, d)) }.padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (router) "الراوتر نفسه" else d?.name ?: "غريب", fontWeight = FontWeight.SemiBold,
                                color = if (d == null && !router) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(ltr(m), fontSize = 13.sp)
                        }
                    }
                    if (list.isNotEmpty() && !pageMode)
                        Text("المراقبة من الصفحة تعدّ كل ماك فيها جهازاً نشطاً، فلا تستخدمها إلا لصفحة تعرض المتصلين الآن فقط.", fontSize = 13.sp)
                }
            },
            confirmButton = {
                if (list.isNotEmpty() || pageMode) TextButton({
                    Repo.settings { it.copy(source = if (pageMode) Source.SCAN else Source.PAGE) }
                    read = null
                }) { Text(if (pageMode) "عُد لفحص الشبكة" else "راقب من هذه الصفحة") }
            },
            dismissButton = { TextButton({ read = null }) { Text("إغلاق") } },
        )
    }
}

/** يرافق المستخدم داخل صفحة الراوتر خطوة خطوة، وزر الحظر نفسه يضغطه هو. */
@Composable
private fun CutPanel(act: Activity, st: AppState, job: CutJob, end: () -> Unit) {
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var view by remember(job) { mutableStateOf<CutView?>(null) }
    var reply by remember(job) { mutableStateOf("") }
    var busy by remember(job) { mutableStateOf(false) }
    // وصلنا إلى صفحة الحظر: بعد الحفظ قد يعيد الراوتر التشغيل أو يعرض صفحة انتظار، فلا نتنقل وحدنا ولا نعطّل «تم»
    var reached by remember(job) { mutableStateOf(false) }
    val failed by RouterPage.failed.collectAsStateWithLifecycle()
    val guarded = (st.devices.map { it.mac }.filter(st::isGuarded) + st.locked.map { it.mac } + listOfNotNull(st.settings.selfMac)).distinct()
    suspend fun advance(v: CutView) {
        busy = true
        try {
            if (v.blockPage) reply = RouterPage.help(job)
            else reply = if (RouterPage.goToBlockPage(job)) "" else "lost"
            view = RouterPage.look(job, guarded)
        } finally { busy = false }
    }
    // بعد تسجيل الدخول يصل ويعبّئ وحده؛ الأزرار للإعادة فقط
    LaunchedEffect(job) {
        var walks = 0
        var idle = 0
        var done = false
        while (true) {
            if (!busy) {
                val v = RouterPage.look(job, guarded)
                view = v
                if (v?.blockPage == true) reached = true
                if (v != null && (v.blockPage || v.menu || v.login)) RouterPage.failed.value = false
                if (v != null && !v.login && !v.guardedPicked && v.mode != "white") {
                    if (!v.blockPage && v.menu && !reached && walks < 2) { walks++; delay(1_500); advance(v) }
                    else if (!v.blockPage && v.ready && !v.menu && !reached && !failed && ++idle == 4) reply = "lost" // واجهة لا نعرف قوائمها
                    else if (v.blockPage && !done && (v.listed || v.field && !job.restore)) { done = true; advance(v) }
                }
            }
            delay(1_500)
        }
    }
    val v = view ?: CutView()
    val danger = when {
        v.guardedPicked -> "توقف: على الصفحة جهاز محمي محدَّد. ألغِ تحديده قبل أي ضغطة."
        v.mode == "white" -> "انتبه: الوضع المختار «Whitelist / Allow» يفصل كل من ليس في القائمة، والبيت كله معهم. غيّره إلى «Blacklist / Deny» أولاً."
        else -> null
    }
    val step = when {
        reached && !v.blockPage && !busy -> if (job.restore) "إن ضغطت Save أو Apply فاضغط «تم فك البلوك». وإلا فارجع إلى صفحة الحظر." else "إن ضغطت Save أو Apply فاضغط «تم البلوك». وإلا فارجع إلى صفحة الحظر."
        v.login -> "1. سجّل الدخول إلى الراوتر."
        failed -> "لم تُفتح صفحة الراوتر. تأكد أن الهاتف على واي فاي البيت، ثم أعد المحاولة."
        busy && !v.blockPage -> "2. أبحث عن صفحة الحظر…"
        !v.blockPage && reply == "lost" -> "لم أجد صفحة الحظر وحدي. افتحها أنت: Advanced ثم Network Filter، أو Wireless ثم MAC Filter. في واجهة D-Link الزرقاء: Connected Clients، ثم القلم بجانب الجهاز، ثم الحظر."
        !v.blockPage && !v.ready -> "1. أنتظر صفحة الراوتر. إن طلبت كلمة المرور فأدخلها."
        !v.blockPage -> "2. اضغط «وصّلني لصفحة الحظر»."
        job.restore -> "3. احذف هذا الماك من القائمة (Delete أو Clear أو إلغاء علامته)، ثم Save أو Apply، ثم «تم». زر «ظلّل سطره» يدلّك عليه."
        v.mode == "off" -> "3. الفلترة مطفأة. اختر DENY (وليس ALLOW) من القائمة."
        reply == "filled" -> "3. عبّأت الماك. تأكد أن الوضع DENY أو Blacklist وأن المربع بجانبه معلَّم إن وُجد، ثم اضغط Save أو Apply، وبعدها «تم»."
        v.listed -> "3. الجهاز في هذه الصفحة وظلّلت سطره. اختره واضغط Block أو Save، ثم «تم»."
        reply == "add" -> "3. اضغط زر Add المظلّل في الصفحة، ثم «عبّئ الماك»."
        reply == "none" -> "3. لا أرى خانة ماك فارغة هنا. افتح تبويب MAC Addresses أو زر Add، ثم «عبّئ الماك»."
        else -> "3. تأكد أن الوضع DENY أو Blacklist، ثم اضغط «عبّئ الماك»."
    }
    Surface(color = if (danger != null) c.errorContainer else c.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text((if (job.restore) "فك بلوك " else "بلوك ") + job.name + "   " + ltr(job.mac), fontWeight = FontWeight.Bold)
            Text(danger ?: step, fontSize = 15.sp, color = if (danger != null) c.onErrorContainer else c.onSurface)
            if (!job.restore && job.mac !in st.byMac && Mac.isRandom(job.mac))
                Text("عنوانه عشوائي: تأكد أنه ليس جوالاً محمياً فُعّل فيه «ماك خاص».", fontSize = 13.sp, color = c.error)
            if (!job.restore && st.settings.selfMac == null && st.guard.present.values.none { it.self && Mac.normalize(it.mac) != null })
                Text("تأكد أنه ليس هذا الهاتف نفسه، وإلا انقطعت عن الراوتر.", fontSize = 13.sp, color = c.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!v.login) Button({
                    if (failed) RouterPage.openHome(act) else scope.launch { advance(v) }
                }, Modifier.weight(1f), enabled = !busy && danger == null) {
                    Text(if (busy) "لحظة…" else if (failed) "أعد المحاولة" else if (!v.blockPage) "وصّلني لصفحة الحظر" else if (v.listed || job.restore) "ظلّل سطره" else "عبّئ الماك")
                }
                OutlinedButton({
                    act.service<android.content.ClipboardManager>().setPrimaryClip(android.content.ClipData.newPlainText("MAC", job.mac))
                    toast(act, "نُسخ الماك")
                }) { Text("انسخ الماك") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({
                    Repo.cutDone(job)
                    if (st.settings.source == Source.PAGE) { RouterPage.openHome(act); toast(act, "افتح قائمة المتصلين في صفحة الراوتر لتستمر المراقبة") }
                    end()
                }, Modifier.weight(1f), enabled = !busy && danger == null && (job.restore || v.mode != "off") && (reached || reply == "lost" && !failed && !v.login)) { Text(if (job.restore) "تم فك البلوك" else "تم البلوك") }
                TextButton(end) { Text("إلغاء") }
            }
        }
    }
}

// ───────────────────────── السجل ─────────────────────────

@Composable
fun LogScreen(st: AppState) {
    val c = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Title("السجل", "آخر 300 حدث: من اتصل ومن غادر ومتى رنّ المنبه.") }
        if (st.log.isEmpty()) item { Hint("لا أحداث بعد.") }
        st.log.groupBy { day(it.time) }.forEach { (d, list) ->
            item { Text(d, Modifier.padding(top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Bold, color = c.primary) }
            items(list) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(clock(it.time), fontSize = 14.sp, color = c.onSurfaceVariant)
                    Dot(when (it.kind) { LogKind.JOIN -> Color(0xFF2FA36B); LogKind.LEAVE -> c.outline; LogKind.ALARM -> c.error; LogKind.INFO -> Amber })
                    Text(it.text, Modifier.weight(1f), fontWeight = if (it.kind == LogKind.ALARM) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

// ───────────────────────── الإعدادات ─────────────────────────

@Composable
fun SettingsScreen(act: Activity, st: AppState) {
    val s = st.settings
    var ip by remember { mutableStateOf(s.routerIp) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            Repo.settings { it.copy(ringtone = uri?.toString()) }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("الإعدادات", null)
        Group("متى يرن المنبه") {
            SwitchRow("عند تجاوز العدد", "يرن إذا زادت الأجهزة النشطة عن الحد", s.limitAlarm) { v -> Repo.settings { it.copy(limitAlarm = v) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الحد", Modifier.weight(1f))
                FilledTonalIconButton({ Repo.settings { it.copy(limit = (it.limit - 1).coerceAtLeast(1)) } }) { Text("−", fontSize = 22.sp) }
                Text("${s.limit}", Modifier.padding(horizontal = 18.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                FilledTonalIconButton({ Repo.settings { it.copy(limit = (it.limit + 1).coerceAtMost(100)) } }) { Text("+", fontSize = 22.sp) }
            }
            SwitchRow("عند دخول جهاز غريب", "أي ماك ليس في قائمة الأجهزة", s.strangerAlarm) { v -> Repo.settings { it.copy(strangerAlarm = v) } }
            Choice("كرّر المنبه ما دام العدد متجاوزاً", listOf(0 to "لا", 5 to "5 د", 15 to "15 د", 30 to "30 د"), s.repeatMin) { v -> Repo.settings { it.copy(repeatMin = v) } }
        }
        Group("الصوت") {
            SwitchRow("ارفع الصوت إلى أقصاه", "ثم يعود كما كان بعد الإيقاف", s.maxVolume) { v -> Repo.settings { it.copy(maxVolume = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({
                    runCatching {
                        pick.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.ringtone?.let(Uri::parse)))
                    }.onFailure { toast(act, "لا يوجد مختار نغمات على هذا الهاتف") }
                }, Modifier.weight(1f)) { Text("اختر النغمة") }
                if (st.ringing == null) Button({ Alarm.fire(act, AlarmReason(overCount = s.limit + 1)) }, Modifier.weight(1f)) { Text("جرّب المنبه") }
                else Button({ Alarm.stop(act) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error)) { Text("إيقاف") }
            }
        }
        Group("الفحص") {
            Choice("يصبح غير نشط إذا لم يردّ لمدة", listOf(60 to "دقيقة", 180 to "3 د", 300 to "5 د"), s.leaveSec) { v -> Repo.settings { it.copy(leaveSec = v) } }
            Text("إن ظهر جوال نائم «غير نشط» وهو في البيت فارفع المدة.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Choice("ابحث عن أجهزة جديدة كل", listOf(30 to "30 ث", 60 to "دقيقة", 120 to "دقيقتان", 300 to "5 د"), s.intervalSec) { v -> Repo.settings { it.copy(intervalSec = v) } }
            Choice("مصدر المراقبة", listOf(Source.SCAN to "فحص الشبكة", Source.PAGE to "صفحة الراوتر"), s.source) { v -> Repo.settings { it.copy(source = v) } }
            OutlinedTextField(
                ip, {
                    ip = it.trim()
                    if ((ip.isEmpty() || Subnet.toInt(ip) != null) && ip != Repo.now.settings.routerIp) Repo.settings { o -> o.copy(routerIp = ip, homeRouterMac = null) }
                },
                Modifier.fillMaxWidth(), label = { Text("عنوان الراوتر") }, singleLine = true, isError = ip.isNotEmpty() && Subnet.toInt(ip) == null,
                placeholder = { Text("تلقائي") }, supportingText = { Text("اتركه فارغاً ليتعرف عليه التطبيق وحده") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Text(
                s.homeRouterMac?.let { "راوتر البيت المحفوظ: ${ltr(it)}" } ?: "سيُحفظ راوتر البيت تلقائياً عند أول فحص ناجح.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Group("نسخة احتياطية من الأجهزة") {
            val clip = act.service<ClipboardManager>()
            Text("انسخ القائمة واحفظها حيث تشاء، أو الصق قائمة فيها «ماك ثم اسم».", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({
                    clip.setPrimaryClip(ClipData.newPlainText("devices", DeviceList.format(st.devices)))
                    toast(act, "نُسخت ${st.devices.size} أجهزة")
                }, Modifier.weight(1f)) { Text("نسخ القائمة") }
                OutlinedButton({
                    val list = DeviceList.parse(clip.primaryClip?.getItemAt(0)?.coerceToText(act)?.toString() ?: "")
                    list.forEach { Repo.putDevice(it) }
                    toast(act, if (list.isEmpty()) "لا توجد ماكات في الحافظة" else "أُضيف أو حُدّث ${list.size}")
                }, Modifier.weight(1f)) { Text("لصق قائمة") }
            }
        }
    }
}

// ───────────────────────── عناصر مشتركة ─────────────────────────

private fun LazyListScope.section(title: String, n: Int, always: Boolean = false) {
    if (n > 0 || always) item(key = title) {
        Text("$title ($n)", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun Title(t: String, sub: String?) = Column(Modifier.padding(bottom = 4.dp)) {
    Text(t, fontSize = 26.sp, fontWeight = FontWeight.Black)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Hint(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 24.sp)

@Composable
private fun SmallButton(t: String, color: Color, click: () -> Unit) =
    TextButton(click, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) { Text(t, color = color, fontWeight = FontWeight.Bold) }

/** بلوك لكل جهاز، ما عدا المحميين وهذا الهاتف. */
@Composable
private fun BlockButton(st: AppState, mac: String, name: String, cut: (CutJob) -> Unit) {
    val blocked = mac in st.cut
    if (st.canCut(mac)) SmallButton(if (blocked) "فك البلوك" else "بلوك", if (blocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) { cut(CutJob(mac, name, blocked)) }
    else if (st.isGuarded(mac)) Text("محمي", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Dot(c: Color) = Box(Modifier.size(11.dp).background(c, CircleShape))

@Composable
private fun RowCard(click: () -> Unit, color: Color = MaterialTheme.colorScheme.surfaceContainerLowest, content: @Composable RowScope.() -> Unit) =
    Surface(click, shape = RoundedCornerShape(16.dp), color = color) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 11.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content,
        )
    }

@Composable
private fun Notice(title: String, body: String, action: String?, click: () -> Unit) =
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, fontSize = 14.sp, lineHeight = 21.sp)
            if (action != null) Button(click, colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error)) { Text(action) }
        }
    }

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { set(!on) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, set)
    }

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, value: T, set: (T) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) ->
                SegmentedButton(v == value, { set(v) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
