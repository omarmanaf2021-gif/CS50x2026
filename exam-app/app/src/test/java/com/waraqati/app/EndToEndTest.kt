package com.waraqati.app

import android.graphics.Bitmap
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.waraqati.app.core.*
import com.waraqati.app.export.*
import com.waraqati.app.offline.FastReader
import com.waraqati.app.offline.OfflineReader
import com.waraqati.app.offline.PagePrep
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.imgcodecs.Imgcodecs
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Photo in, printed exam out: the shipping Kotlin and JNI code with the real model. Skipped unless e2e.* is given. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class EndToEndTest {
    @Test fun photosToExam() = runBlocking {
        val photos = System.getProperty("e2e.photos"); assumeTrue(photos != null)
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val out = File("build/out").apply { mkdirs() }
        val load = { f: File -> PagePrep.run { Imgcodecs.imread(f.path) } }
        val reader = System.getProperty("e2e.model")?.let { OfflineReader(ctx, File(it), File(System.getProperty("e2e.vision")!!), (System.getProperty("e2e.pixels") ?: "2.6e6").toDouble(), load) } ?: FastReader(ctx, load)
        reader.use { r ->
            for (p in photos!!.split(',').map(::File)) {
                val t = System.currentTimeMillis()
                val parts = r.read(p) { _, _, _ -> }
                File(out, "e2e-${p.nameWithoutExtension}.txt").writeText(parts.joinToString("\n") { if (it is ExamParser.Part.Text) it.text else "[FIGURE]" } + "\n# unsure: ${parts.filterIsInstance<ExamParser.Part.Text>().flatMap { it.doubts }}\n# ${(System.currentTimeMillis() - t) / 1000}s")
                val exam = ExamParser.parse(parts)
                val page = PageRenderer(exam, Style(), ResourcesCompat.getFont(ctx, R.font.amiri_regular)!!, ResourcesCompat.getFont(ctx, R.font.amiri_bold)!!)
                File(out, "e2e-${p.nameWithoutExtension}.png").outputStream().use { page.bitmap(0, 1190).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
