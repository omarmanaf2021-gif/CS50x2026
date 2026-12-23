package com.omar.sharara

import android.content.Context
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        val repository = (application as App).repository
        val settings = getSharedPreferences("settings", Context.MODE_PRIVATE)
        CollectWorker.schedule(this)

        // Live updates run only while the app is on screen, to save battery and data.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { repository.live() } }

        setContent {
            ShararaTheme {
                var welcomed by rememberSaveable { mutableStateOf(settings.getBoolean("welcomed", false)) }
                val state by repository.state.collectAsStateWithLifecycle()
                AnimatedContent(welcomed, label = "welcome", transitionSpec = {
                    (fadeIn(tween(500)) + scaleIn(tween(500), 0.92f)) togetherWith
                        (fadeOut(tween(300)) + scaleOut(tween(500), 1.15f))
                }) { done ->
                    if (done) NewsApp(state)
                    else Welcome {
                        settings.edit().putBoolean("welcomed", true).apply()
                        welcomed = true
                    }
                }
            }
        }
    }
}
