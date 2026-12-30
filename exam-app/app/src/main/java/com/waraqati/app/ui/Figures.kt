package com.waraqati.app.ui

import android.graphics.RectF
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.waraqati.app.R
import com.waraqati.app.core.ShapeSpec
import com.waraqati.app.export.Shapes

@Composable
fun ShapePicture(s: ShapeSpec, modifier: Modifier, textDp: Float = 14f) {
    val ctx = LocalContext.current; val font = remember { ResourcesCompat.getFont(ctx, R.font.amiri_bold)!! }
    Canvas(modifier) { val a = Shapes.aspect(s); val w = minOf(size.width, size.height * a); val h = w / a; val x = (size.width - w) / 2; val y = (size.height - h) / 2
        drawIntoCanvas { Shapes.draw(it.nativeCanvas, s, RectF(x, y, x + w, y + h), textDp.dp.toPx(), font) } }
}

/** Pick a shape, then name its corners and write its measures while the drawing follows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShapeSheet(start: ShapeSpec?, close: () -> Unit, use: (ShapeSpec) -> Unit) {
    var spec by remember { mutableStateOf(start) }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        AnimatedContent(spec == null, label = "shape") { choosing ->
            val s = spec
            if (choosing || s == null) Column(Modifier.padding(horizontal = 16.dp)) {
                Text("اختر شكلًا", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ShapeSpec.Type.entries) { t -> Column(Modifier.press { spec = ShapeSpec(t) }.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ShapePicture(ShapeSpec(t), Modifier.fillMaxWidth().height(70.dp), if (t == ShapeSpec.Type.NUMBER_LINE || t == ShapeSpec.Type.AXES) 5f else 5.5f); Text(t.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) } }
                }
            } else Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(s.type.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); TextButton({ spec = null }) { Text("شكل آخر") } }
                ShapePicture(s, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).background(Color.White), 13f)
                fun put(l: List<String>, i: Int, v: String, n: Int) = List(n) { k -> if (k == i) v.replace(',', ' ').replace('،', ' ').replace('\n', ' ').take(24) else l.getOrElse(k) { "" } }
                if (s.type.corners > 0) { Text("أسماء النقاط", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(s.type.corners) { i -> OutlinedTextField(s.points.getOrElse(i) { "" }, { v -> spec = s.copy(points = put(s.points, i, v.take(3), s.type.corners)) }, Modifier.weight(1f), singleLine = true) } } }
                s.type.measures.forEachIndexed { i, m -> OutlinedTextField(s.sides.getOrElse(i) { "" }, { v -> spec = s.copy(sides = put(s.sides, i, v, s.type.measures.size)) }, Modifier.fillMaxWidth(), label = { Text(m) }, singleLine = true) }
                Text("الرسم تقريبي وليس بمقياس رسم.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button({ use(s) }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) { Text(if (start == null) "أضف الشكل" else "حفظ الشكل") }
            }
        }
    }
}
