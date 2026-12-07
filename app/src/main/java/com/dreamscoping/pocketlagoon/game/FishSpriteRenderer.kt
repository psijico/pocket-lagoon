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
 * Multi-layer dynamic tinting and downsampling engine.
 *
 * Composites sculpted grayscale family base sprites (`base_*.png`) with dorsal-to-flank gradients,
 * ventral underbelly masks (`mask_belly.png`), fin masks (`mask_fins.png`), and pattern masks
 * (`mask_stripes.png`, `mask_spots.png`, `mask_mottled.png`, etc.).
 *
 * Uses [Bitmap.Config.ARGB_8888] for crisp Compose UI rendering and [Bitmap.Config.RGB_565]
 * (capped at 640px) for Glance home-screen widget composites to prevent RemoteViews OOM crashes.
 */
object FishSpriteRenderer {
    const val UI_DEFAULT_WIDTH = 384
    const val UI_DEFAULT_HEIGHT = 232
    const val GLANCE_MAX_WIDTH = 640
    const val GLANCE_MAX_HEIGHT = 320

    private val uiBitmapCache = LruCache<String, Bitmap>(72)

    fun renderForUi(
        context: Context,
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = UI_DEFAULT_WIDTH,
        heightPx: Int = UI_DEFAULT_HEIGHT
    ): Bitmap {
        val cacheKey = "${species.id}:${variant.variantId}:${widthPx}x${heightPx}"
        uiBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val res = context.resources
        val baseRes = VisualAssetRegistry.grayscaleBaseRes(species.bodyShape)
        val baseBitmap = decodeSampledBitmap(res, baseRes, widthPx, heightPx, Bitmap.Config.ARGB_8888)
            ?: return Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)

        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val destRect = Rect(0, 0, widthPx, heightPx)

        // 1. Draw neutral grayscale sculpted base (holds silhouette alpha + 3D shading + scales)
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(baseBitmap, null, destRect, drawPaint)

        // 2. Tint base body with vertical dorsalHex -> flankHex gradient using MULTIPLY
        val dorsalFlankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, heightPx * 0.12f, 0f, heightPx * 0.78f,
                intArrayOf(variant.dorsalHex.toInt(), variant.flankHex.toInt()),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), dorsalFlankPaint)

        // Restore crisp base-sprite alpha silhouette after MULTIPLY pass
        val maskClipPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(baseBitmap, null, destRect, maskClipPaint)

        // 3. Tint ventral underbelly using mask_belly.png clipped inside silhouette
        applyTintedMaskLayer(
            canvas = canvas,
            res = res,
            maskRes = VisualAssetRegistry.bellyMaskRes(),
            tintColor = variant.ventralHex.toInt(),
            alpha = 200,
            destRect = destRect
        )

        // 4. Tint fin perimeter using mask_fins.png clipped inside silhouette
        applyTintedMaskLayer(
            canvas = canvas,
            res = res,
            maskRes = VisualAssetRegistry.finsMaskRes(),
            tintColor = variant.finHex.toInt(),
            alpha = 185,
            destRect = destRect
        )

        // 5. Tint distinguishing biological pattern overlay using matching mask_*.png
        VisualAssetRegistry.patternMaskRes(variant.patternType)?.let { patternMask ->
            applyTintedMaskLayer(
                canvas = canvas,
                res = res,
                maskRes = patternMask,
                tintColor = variant.patternHex.toInt(),
                alpha = 215,
                destRect = destRect
            )
        }

        // 6. Soft highlight pass from original grayscale base so eyes & specular shine stay crisp
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 72
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawBitmap(baseBitmap, null, destRect, highlightPaint)

        // Final silhouette alpha lock
        canvas.drawBitmap(baseBitmap, null, destRect, maskClipPaint)

        baseBitmap.recycle()
        uiBitmapCache.put(cacheKey, output)
        return output
    }

    /**
     * Generates a memory-safe 640px [Bitmap.Config.RGB_565] composite for Jetpack Glance widgets,
     * flattening the widget theme backdrop, morph-tinted fish artwork, and transparent glass sheen
     * into a single compressed bitmap to prevent OutOfMemoryError in the home-screen process.
     */
    fun renderForGlanceWidget(
        context: Context,
        species: SpeciesDef?,
        variant: FishColorVariant?,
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

        // Layer 2: Tinted Fish Morph Sprite positioned cleanly in left showcase area
        if (species != null && variant != null) {
            val fishBitmap = renderForUi(context, species, variant, widthPx = 280, heightPx = 168)
            val fishLeft = (safeW * 0.04f).toInt()
            val fishTop = (safeH * 0.28f).toInt()
            val fishRight = (safeW * 0.42f).toInt()
            val fishBottom = (safeH * 0.88f).toInt()
            canvas.drawBitmap(fishBitmap, null, Rect(fishLeft, fishTop, fishRight, fishBottom), paint)
        }

        // Layer 3: Transparent Aquarium Glass Specular Overlay for glass tank themes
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

    private fun applyTintedMaskLayer(
        canvas: Canvas,
        res: Resources,
        @DrawableRes maskRes: Int,
        tintColor: Int,
        alpha: Int,
        destRect: Rect
    ) {
        val maskBitmap = decodeSampledBitmap(
            res = res,
            resId = maskRes,
            reqWidth = destRect.width(),
            reqHeight = destRect.height(),
            config = Bitmap.Config.ARGB_8888
        ) ?: return

        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
            this.alpha = alpha
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawBitmap(maskBitmap, null, destRect, tintPaint)
        maskBitmap.recycle()
    }
}
