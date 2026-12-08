package com.dreamscoping.pocketlagoon

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.game.FishAnatomy
import com.dreamscoping.pocketlagoon.game.FishArtPainter
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders every body shape with real Android graphics, checks the fit, and saves a contact sheet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [33])
class FishArtRenderTest {

    @Before
    fun loadCatalog() {
        val asset = listOf(File("src/main/assets/species_catalog.json"), File("app/src/main/assets/species_catalog.json"))
            .first { it.exists() }
        asset.inputStream().use { SpeciesCatalog.loadFromStream(it) }
    }

    @Test
    fun everyBodyShapeFillsItsFrameWithoutClipping() {
        val w = 560
        val h = 280
        val samples = FishBodyShape.entries.mapNotNull { shape -> SpeciesCatalog.all.firstOrNull { it.bodyShape == shape } }
        val cols = 4
        val rows = (samples.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(w * cols, (h + 24) * rows, Bitmap.Config.ARGB_8888)
        val sheetCanvas = Canvas(sheet).apply { drawColor(Color.rgb(19, 51, 66)) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 18f }

        samples.forEachIndexed { i, species ->
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            FishArtPainter.paint(Canvas(bitmap), w, h, species, species.defaultVariant)

            val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            val coverage = pixels.count { Color.alpha(it) > 128 } / pixels.size.toFloat()
            assertTrue("${species.bodyShape} coverage $coverage", coverage in 0.08f..0.75f)
            val edgeHits = (0 until w).count { Color.alpha(pixels[it]) > 128 || Color.alpha(pixels[(h - 1) * w + it]) > 128 } +
                (0 until h).count { Color.alpha(pixels[it * w]) > 128 || Color.alpha(pixels[it * w + w - 1]) > 128 }
            assertTrue("${species.bodyShape} touches the frame edge", edgeHits == 0)

            val x = (i % cols) * w.toFloat()
            val y = (i / cols) * (h + 24f)
            sheetCanvas.drawBitmap(bitmap, x, y + 24f, null)
            sheetCanvas.drawText("${species.bodyShape} · ${species.commonName}", x + 8f, y + 18f, label)

            // Underwater shadow silhouette, as the water scene draws it
            val plan = FishAnatomy.planFor(species.bodyShape)
            val silhouette = FishAnatomy.silhouetteWithoutTail(plan).apply { addPath(FishAnatomy.tailPath(plan)) }
            val bounds = RectF().also { silhouette.computeBounds(it, true) }
            val s = 110f / bounds.width()
            silhouette.transform(Matrix().apply {
                postTranslate(-bounds.centerX(), -bounds.centerY())
                postScale(s, s)
                postTranslate(x + w - 70f, y + 24f + h - 30f)
            })
            sheetCanvas.drawPath(silhouette, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 6, 20, 28) })
        }

        File("build/fish-previews").apply { mkdirs() }.resolve("body_shapes.png").outputStream().use {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
