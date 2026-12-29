package com.waraqati.app

import androidx.test.core.app.ApplicationProvider
import com.waraqati.app.photo.PagePrep
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.imgcodecs.Imgcodecs
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** What Claude receives for a photo: a straight, evenly lit page, and the drawings on their own. Skipped unless e2e.* is given. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class EndToEndTest {
    @Test fun photosArePrepared() {
        val photos = System.getProperty("e2e.photos"); assumeTrue(photos != null)
        val out = File("build/out").apply { mkdirs() }
        PagePrep(ApplicationProvider.getApplicationContext()).use { prep ->
            for (p in photos!!.split(',').map(::File)) {
                val page = prep.prepare(PagePrep.run { Imgcodecs.imread(p.path) }); val jpeg = page.jpeg()
                assertTrue(jpeg.size in 20_000..5_000_000)
                File(out, "sent-${p.nameWithoutExtension}.jpg").writeBytes(jpeg)
                page.figures.forEachIndexed { i, f -> File(out, "sent-${p.nameWithoutExtension}-$i.png").writeBytes(f.png) }
            }
        }
    }
}
