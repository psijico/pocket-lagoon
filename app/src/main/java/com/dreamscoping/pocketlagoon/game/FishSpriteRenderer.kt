package com.dreamscoping.pocketlagoon.game

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.util.LruCache
import androidx.annotation.DrawableRes
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WidgetTheme

/**
 * Fish artwork cache and bitmap helpers. Fish are painted procedurally by [FishArtPainter].
 *
 * Uses [Bitmap.Config.ARGB_8888] for crisp Compose UI rendering and [Bitmap.Config.RGB_565]
 * (capped at 640px) for Glance home-screen widget composites to prevent RemoteViews OOM crashes.
 */
object FishSpriteRenderer {
    // 2:1 suits a side-on fish, so less of the frame is empty water
    const val UI_DEFAULT_WIDTH = 560
    const val UI_DEFAULT_HEIGHT = 280
    const val GLANCE_MAX_WIDTH = 640
    const val GLANCE_MAX_HEIGHT = 320

    // Bounded by bytes rather than entries so larger renders can't exhaust memory
    private val uiBitmapCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun renderForUi(
        context: Context,
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = UI_DEFAULT_WIDTH,
        heightPx: Int = UI_DEFAULT_HEIGHT
    ): Bitmap {
        val cacheKey = cacheKey(species, variant, widthPx, heightPx)
        uiBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        FishArtPainter.paint(Canvas(output), widthPx, heightPx, species, variant)
        uiBitmapCache.put(cacheKey, output)
        return output
    }

    /** Already-rendered artwork, so callers can show it immediately and render misses off the main thread. */
    fun cachedForUi(
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = UI_DEFAULT_WIDTH,
        heightPx: Int = UI_DEFAULT_HEIGHT
    ): Bitmap? = uiBitmapCache.get(cacheKey(species, variant, widthPx, heightPx))?.takeUnless { it.isRecycled }

    private fun cacheKey(species: SpeciesDef, variant: FishColorVariant, widthPx: Int, heightPx: Int) =
        "${species.id}:${variant.variantId}:${widthPx}x${heightPx}"

    /**
     * Swimming animation frames for the home-screen widget: one full tail beat with a gentle bob and
     * rising bubbles. Frames are small so the whole loop stays well inside the widget bitmap budget.
     */
    fun renderSwimFrames(
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = 300,
        heightPx: Int = 160,
        frameCount: Int = 8
    ): List<Bitmap> = (0 until frameCount).map { i ->
        val phase = i / frameCount.toFloat() * 2f * Math.PI.toFloat()
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = 0.1f
        canvas.save()
        canvas.translate(widthPx * inset * 0.5f, heightPx * (inset * 0.5f + 0.03f * kotlin.math.sin(phase)))
        canvas.rotate(2.5f * kotlin.math.cos(phase), widthPx * 0.45f, heightPx * 0.45f)
        FishArtPainter.paint(
            canvas,
            (widthPx * (1f - inset)).toInt(),
            (heightPx * (1f - inset)).toInt(),
            species,
            variant,
            tailAngle = 14f * kotlin.math.sin(phase)
        )
        canvas.restore()

        // Bubbles drift up in front of the mouth and loop with the animation
        val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = android.graphics.Color.argb(170, 230, 248, 255)
        }
        repeat(3) { b ->
            val t = ((i / frameCount.toFloat()) + b / 3f) % 1f
            val x = widthPx * (0.86f + 0.03f * kotlin.math.sin(phase + b))
            val y = heightPx * (0.5f - t * 0.45f)
            canvas.drawCircle(x, y, 2.5f + b * 1.2f, bubble)
        }
        bitmap
    }

    /**
     * Generates a memory-safe 640px [Bitmap.Config.RGB_565] backdrop for Jetpack Glance widgets,
     * flattening the widget theme frame and transparent glass sheen into a single compressed bitmap.
     * The fish itself is laid out separately by the widget so it can never overlap the caption.
     */
    fun renderForGlanceWidget(
        context: Context,
        theme: WidgetTheme,
        widthPx: Int = GLANCE_MAX_WIDTH,
        heightPx: Int = GLANCE_MAX_HEIGHT
    ): Bitmap {
        val safeW = widthPx.coerceIn(240, GLANCE_MAX_WIDTH)
        val safeH = heightPx.coerceIn(120, GLANCE_MAX_HEIGHT)
        val res = context.resources

        val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        val fullRect = Rect(0, 0, safeW, safeH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Layer 1: Custom Widget Theme Frame (LIVE_TANK, WOOD_PLAQUE, REEF_TANK, NIGHT_GLOW)
        val frameBitmap = decodeSampledBitmap(
            res = res,
            resId = VisualAssetRegistry.widgetThemeFrameRes(theme),
            reqWidth = safeW,
            reqHeight = safeH,
            config = Bitmap.Config.RGB_565
        )
        if (frameBitmap != null) {
            canvas.drawBitmap(frameBitmap, null, fullRect, paint)
            frameBitmap.recycle()
        }

        // Layer 2: Transparent Aquarium Glass Specular Overlay for glass tank themes
        if (theme != WidgetTheme.WOOD_PLAQUE) {
            val glassBitmap = decodeSampledBitmap(
                res = res,
                resId = VisualAssetRegistry.tankGlassOverlayRes(),
                reqWidth = safeW,
                reqHeight = safeH,
                config = Bitmap.Config.ARGB_8888
            )
            if (glassBitmap != null) {
                canvas.drawBitmap(glassBitmap, null, fullRect, paint)
                glassBitmap.recycle()
            }
        }

        return out
    }

    fun decodeSampledBitmap(
        res: Resources,
        @DrawableRes resId: Int,
        reqWidth: Int,
        reqHeight: Int,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888
    ): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeResource(res, resId, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                rawWidth = boundsOpts.outWidth,
                rawHeight = boundsOpts.outHeight,
                reqWidth = reqWidth,
                reqHeight = reqHeight
            )
            inPreferredConfig = config
            inScaled = false
        }
        return BitmapFactory.decodeResource(res, resId, decodeOpts)
    }

    internal fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
