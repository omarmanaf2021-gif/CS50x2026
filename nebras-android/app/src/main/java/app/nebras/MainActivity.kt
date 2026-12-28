package app.nebras

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import app.nebras.ui.ChatScreen
import app.nebras.ui.ChangePinScreen
import app.nebras.ui.ExamPlayScreen
import app.nebras.ui.ExamResultScreen
import app.nebras.ui.ExamSetupScreen
import app.nebras.ui.HomeScreen
import app.nebras.ui.Ink
import app.nebras.ui.LockLayer
import app.nebras.ui.NebrasTheme
import app.nebras.ui.OwnerScreen
import app.nebras.ui.SettingsScreen
import app.nebras.ui.StarShape

class MainActivity : ComponentActivity() {
    private val vm: NebrasVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent { NebrasTheme { Root(vm) } }
    }

    override fun onStart() { super.onStart(); vm.returned() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) vm.left() }
}

@Composable
private fun Root(vm: NebrasVm) {
    // Unlocking opens the app through a growing eight-pointed star.
    val reveal = remember { Animatable(if (vm.unlocked) 1f else 0f) }
    LaunchedEffect(vm.unlocked) {
        if (vm.unlocked) reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) else reveal.snapTo(0f)
    }
    Box(Modifier.fillMaxSize().background(Ink.Deep)) {
        if (!vm.unlocked || reveal.value < 1f) LockLayer(vm)
        if (vm.unlocked) Box(Modifier.fillMaxSize().graphicsLayer {
            val r = reveal.value
            if (r < 1f) { clip = true; shape = StarShape(r, cover = true, turn = (1 - r) * .8f) }
        }.background(Ink.Deep)) { Screens(vm) }
    }
}

@Composable
private fun Screens(vm: NebrasVm) {
    BackHandler(vm.stack.size > 1) { vm.back() }
    var depth by remember { mutableIntStateOf(vm.stack.size) }
    val forward = vm.stack.size >= depth
    LaunchedEffect(vm.stack.size) { depth = vm.stack.size }
    AnimatedContent(vm.stack.last(), transitionSpec = {
        // Right-to-left reading: going deeper arrives from the left.
        val dir = if (forward) -1 else 1
        (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 5 * dir } + fadeIn(tween(260))) togetherWith
            (slideOutHorizontally(tween(340, easing = FastOutSlowInEasing)) { -it / 8 * dir } + fadeOut(tween(160)))
    }, label = "screen") { s ->
        when (s) {
            Screen.Home -> HomeScreen(vm)
            Screen.ChatView -> ChatScreen(vm)
            Screen.ExamSetup -> ExamSetupScreen(vm)
            Screen.ExamPlay -> ExamPlayScreen(vm)
            Screen.ExamResult -> ExamResultScreen(vm)
            Screen.Settings -> SettingsScreen(vm)
            Screen.ChangePin -> ChangePinScreen(vm)
            Screen.Owner -> OwnerScreen(vm)
        }
    }
}
