package com.dreamscoping.pocketlagoon

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.dreamscoping.pocketlagoon.data.Cosmetic
import com.dreamscoping.pocketlagoon.data.CosmeticSlot
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.widget.TankFish
import com.dreamscoping.pocketlagoon.widget.TankRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the home-screen tank with 1-3 fish over every decor and saves a contact sheet for review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [33])
class TankRenderTest {

    @Test
    fun tankDrawsEachSchoolSizeOverEveryDecor() {
        val asset = listOf(File("src/main/assets/species_catalog.json"), File("app/src/main/assets/species_catalog.json"))
            .first { it.exists() }
        asset.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        val school = listOf(FishBodyShape.SHARK_RAY, FishBodyShape.SUNFISH, FishBodyShape.BASS).map { shape ->
            SpeciesCatalog.all.first { it.bodyShape == shape }.let { TankFish(it, it.defaultVariant) }
        }
        val decors = Cosmetic.inSlot(CosmeticSlot.TANK)
        val w = 340
        val h = 190
        val sheet = Bitmap.createBitmap(w * 3, h * decors.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(20, 80, 104))
        decors.forEachIndexed { row, decor ->
            (1..3).forEach { count ->
                val frames = TankRenderer.renderFrames(school.take(count), decor, w, h)
                assertEquals(TankRenderer.FRAME_COUNT, frames.size)
                val first = frames.first()
                var painted = 0
                for (y in 0 until h step 4) for (x in 0 until w step 4) if (Color.alpha(first.getPixel(x, y)) > 0) painted++
                assertTrue("$count fish over ${decor.displayName} drew almost nothing", painted > 150)
                canvas.drawBitmap(first, (count - 1) * w.toFloat(), row * h.toFloat(), null)
            }
        }
        File("build/fish-previews").apply { mkdirs() }.resolve("tank_layouts.png").outputStream().use {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
