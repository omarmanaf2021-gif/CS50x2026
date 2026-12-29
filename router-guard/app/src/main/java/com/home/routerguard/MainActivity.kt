package com.home.routerguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String, val icon: Int) {
    NOW("الآن", R.drawable.ic_now), DEVICES("الأجهزة", R.drawable.ic_devices), ROUTER("الراوتر", R.drawable.ic_stat),
    LOG("السجل", R.drawable.ic_log), SETTINGS("الإعدادات", R.drawable.ic_settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // إن كانت المراقبة مفعّلة والخدمة مقتولة، فتح التطبيق يعيدها
        if (Repo.now.settings.monitoring) MonitorService.start(this)
        // والمراقبة متوقفة: القائمة تتحدث وحدها ما دام التطبيق مفتوحاً أمامك، دون منبه
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Repo.state.map { it.settings.monitoring }.distinctUntilChanged().collectLatest { on ->
                    if (!on) withContext(Dispatchers.Default) { Engine.watch(applicationContext, Channel()) }
                }
            }
        }
        setContent { GuardTheme { Root(this) } }
    }

    override fun onDestroy() {
        RouterPage.detach(this)
        super.onDestroy()
    }
}

@Composable
private fun Root(act: MainActivity) {
    val st by Repo.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.NOW) }
    var editing by remember { mutableStateOf<Edit?>(null) }
    var cutting by remember { mutableStateOf<CutJob?>(null) }
    val startCut = { job: CutJob -> cutting = job; tab = Tab.ROUTER }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(10_000); value = System.currentTimeMillis() } }
    BackHandler(tab != Tab.NOW) { tab = Tab.NOW }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach {
                    NavigationBarItem(tab == it, { tab = it }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label, maxLines = 1) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            when (tab) {
                Tab.NOW -> NowScreen(act, st, maxOf(now, st.guard.lastStep), { editing = it }, startCut) { tab = Tab.ROUTER }
                Tab.DEVICES -> DevicesScreen(st, startCut) { editing = it }
                Tab.ROUTER -> RouterScreen(act, st, cutting, { cutting = null; tab = Tab.NOW }, { tab = Tab.NOW }) { editing = it }
                Tab.LOG -> LogScreen(st)
                Tab.SETTINGS -> SettingsScreen(act, st)
            }
        }
    }
    editing?.let { EditDialog(st, it, startCut) { editing = null } }
}
