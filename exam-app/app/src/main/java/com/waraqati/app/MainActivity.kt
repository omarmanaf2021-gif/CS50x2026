package com.waraqati.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.waraqati.app.ui.Root
import com.waraqati.app.ui.WaraqatiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!state.lock.hasPin)
        setContent { WaraqatiTheme { Root(state) } }
    }
    override fun onStart() { super.onStart(); state.lock.returned() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) state.lock.left() }
}
