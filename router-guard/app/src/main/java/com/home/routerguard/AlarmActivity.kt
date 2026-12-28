package com.home.routerguard

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** شاشة المنبه الكاملة، تظهر فوق شاشة القفل. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 27)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            GuardTheme {
                val st by Repo.state.collectAsStateWithLifecycle()
                val a = st.ringing
                LaunchedEffect(a == null) { if (a == null) finish() }
                if (a != null) Column(
                    Modifier.fillMaxSize().background(Alert).safeDrawingPadding().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(32.dp))
                        if (a.overCount > 0) {
                            Text("${a.overCount}", color = Color.White, fontSize = 120.sp, lineHeight = 120.sp, fontWeight = FontWeight.Black)
                            Text("${activeWord(a.overCount)}، والحد المسموح ${st.settings.limit}", color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center)
                            Text(
                                st.guard.present.values.joinToString("، ") { st.nameOf(it) },
                                color = Color.White.copy(alpha = .9f), fontSize = 17.sp, lineHeight = 28.sp, textAlign = TextAlign.Center,
                            )
                        }
                        if (a.strangers.isNotEmpty()) {
                            Text(
                                if (a.strangers.size == 1) "جهاز غريب على الشبكة" else "أجهزة غريبة على الشبكة",
                                color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            )
                            a.strangers.forEach {
                                Column(
                                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .18f), RoundedCornerShape(16.dp)).padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(ltr(it.mac), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                    if (it.ip.isNotEmpty()) Text(ltr(it.ip), color = Color.White.copy(alpha = .85f), fontSize = 16.sp)
                                }
                            }
                        }
                    }
                    Button(
                        { Alarm.stop(this@AlarmActivity) }, Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Alert),
                    ) { Text("إيقاف المنبه", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    TextButton({
                        Alarm.stop(this@AlarmActivity)
                        startActivity(Intent(this@AlarmActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, Modifier.fillMaxWidth().height(56.dp)) { Text("إيقاف وعرض الأجهزة", color = Color.White, fontSize = 17.sp) }
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = Unit // الإيقاف بالزر فقط، كي لا يُسكت المنبه بالخطأ
}
