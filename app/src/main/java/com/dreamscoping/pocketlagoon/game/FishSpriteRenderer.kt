package com.dreamscoping.pocketlagoon.game

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.annotation.DrawableRes
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WidgetTheme

enum class SpriteSizeBucket(val widthPx: Int, val heightPx: Int) {
    THUMBNAIL(192, 116),
    CARD(288, 174),
    HERO(384, 232)
}

/**
 * Multi-layer dynamic tinting and downsampling engine.
 *
 * Composites sculpted grayscale family base sprites (`base_*.png`) with dorsal-to-flank gradients,
 * softly feathered ventral belly masks (`mask_belly.png`), fin masks (`mask_fins.png`), and pattern masks
 * (`mask_stripes.png`, `mask_spots.png`, `mask_mottled.png`, etc.).
 *
 * Uses byte-budgeted [LruCache]s for both composited morph bitmaps and decoded source base/mask layers
 * to bound memory usage across the app and Glance widget process.
 */
object FishSpriteRenderer {
    const val UI_DEFAULT_WIDTH = 384
    const val UI_DEFAULT_HEIGHT = 232
    const val WIDGET_FISH_WIDTH = 288
    const val WIDGET_FISH_HEIGHT = 174
    const val GLANCE_MAX_WIDTH = 640
    const val GLANCE_MAX_HEIGHT = 320

    private const val UI_CACHE_BUDGET_KB = 12 * 1024 // 12 MiB byte-budgeted composite cache
    private const val SOURCE_CACHE_BUDGET_KB = 4 * 1024 // 4 MiB byte-budgeted base & mask cache

    private val uiBitmapCache = object : LruCache<String, Bitmap>(UI_CACHE_BUDGET_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private val sourceBitmapCache = object : LruCache<String, Bitmap>(SOURCE_CACHE_BUDGET_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun getCachedOrNull(
        species: SpeciesDef,
        variant: FishColorVariant,
        bucket: SpriteSizeBucket = SpriteSizeBucket.HERO
    ): Bitmap? = getCachedOrNull(species, variant, bucket.widthPx, bucket.heightPx)

    fun getCachedOrNull(
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = UI_DEFAULT_WIDTH,
        heightPx: Int = UI_DEFAULT_HEIGHT
    ): Bitmap? {
        val cacheKey = buildCompositeKey(species.id, variant.variantId, widthPx, heightPx)
        val cached = uiBitmapCache.get(cacheKey)
        return if (cached != null && !cached.isRecycled) cached else null
    }

    fun clearCaches() {
        uiBitmapCache.evictAll()
        sourceBitmapCache.evictAll()
    }

    fun renderForUi(
        context: Context,
        species: SpeciesDef,
        variant: FishColorVariant,
        bucket: SpriteSizeBucket
    ): Bitmap = renderForUi(context, species, variant, bucket.widthPx, bucket.heightPx)

    fun renderForUi(
        context: Context,
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = UI_DEFAULT_WIDTH,
        heightPx: Int = UI_DEFAULT_HEIGHT
    ): Bitmap {
        val safeW = widthPx.coerceIn(64, 512)
        val safeH = heightPx.coerceIn(40, 320)
        val cacheKey = buildCompositeKey(species.id, variant.variantId, safeW, safeH)
        uiBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val res = context.resources
        val baseRes = VisualAssetRegistry.grayscaleBaseRes(species.bodyShape)
        val baseBitmap = decodeCachedSourceBitmap(res, baseRes, safeW, safeH)
            ?: return Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)

        val output = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val destRect = Rect(0, 0, safeW, safeH)

        // 1. Draw neutral grayscale sculpted base (holds silhouette alpha + 3D shading + scales)
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(baseBitmap, null, destRect, drawPaint)

        // 2. Tint base body with vertical dorsalHex -> flankHex gradient using MULTIPLY
        val dorsalFlankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, safeH * 0.12f, 0f, safeH * 0.78f,
                intArrayOf(variant.dorsalHex.toInt(), variant.flankHex.toInt()),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        }
        canvas.drawRect(0f, 0f, safeW.toFloat(), safeH.toFloat(), dorsalFlankPaint)

        // Restore crisp base-sprite alpha silhouette after MULTIPLY pass
        val maskClipPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(baseBitmap, null, destRect, maskClipPaint)

        // 3. Tint ventral underbelly using feathered mask_belly.png clipped inside silhouette
        applyTintedMaskLayer(
            canvas = canvas,
            res = res,
            maskRes = VisualAssetRegistry.bellyMaskRes(),
            tintColor = variant.ventralHex.toInt(),
            alpha = 195,
            destRect = destRect
        )

        // 4. Tint fin perimeter using feathered mask_fins.png clipped inside silhouette
        applyTintedMaskLayer(
            canvas = canvas,
            res = res,
            maskRes = VisualAssetRegistry.finsMaskRes(),
            tintColor = variant.finHex.toInt(),
            alpha = 180,
            destRect = destRect
        )

        // 5. Tint distinguishing biological pattern overlay using matching mask_*.png
        VisualAssetRegistry.patternMaskRes(variant.patternType)?.let { patternMask ->
            applyTintedMaskLayer(
                canvas = canvas,
                res = res,
                maskRes = patternMask,
                tintColor = variant.patternHex.toInt(),
                alpha = 210,
                destRect = destRect
            )
        }

        // 6. Soft highlight pass from original grayscale base so scales & specular shine stay crisp
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 68
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawBitmap(baseBitmap, null, destRect, highlightPaint)

        // 7. Restore crisp un-tinted eyes so dark dorsal MULTIPLY gradients never muddy the sclera
        drawCrispEyesOverlay(canvas, species.bodyShape, safeW.toFloat(), safeH.toFloat())

        // Final silhouette alpha lock
        canvas.drawBitmap(baseBitmap, null, destRect, maskClipPaint)

        uiBitmapCache.put(cacheKey, output)
        return output
    }

    /**
     * Renders a crisp, aspect-true transparent [Bitmap.Config.ARGB_8888] fish sprite sized safely
     * for Jetpack Glance `Image(contentScale = ContentScale.Fit)` slots (~195 KB), avoiding both
     * `fitXY` aspect distortion and opaque `RGB_565` black corner artifacts on resized widgets.
     */
    fun renderFishForWidget(
        context: Context,
        species: SpeciesDef,
        variant: FishColorVariant,
        widthPx: Int = WIDGET_FISH_WIDTH,
        heightPx: Int = WIDGET_FISH_HEIGHT
    ): Bitmap = renderForUi(
        context = context,
        species = species,
        variant = variant,
        widthPx = widthPx.coerceIn(128, UI_DEFAULT_WIDTH),
        heightPx = heightPx.coerceIn(76, UI_DEFAULT_HEIGHT)
    )

    /**
     * Legacy composite helper retained for compatibility: renders an alpha-safe [Bitmap.Config.ARGB_8888]
     * composite with aspect-preserved fish placement (no `RGB_565` black corners or squashed fish).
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

        val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val fullRect = Rect(0, 0, safeW, safeH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val frameBitmap = decodeSampledBitmap(
            res = res,
            resId = VisualAssetRegistry.widgetThemeFrameRes(theme),
            reqWidth = safeW,
            reqHeight = safeH,
            config = Bitmap.Config.ARGB_8888
        )
        if (frameBitmap != null) {
            canvas.drawBitmap(frameBitmap, null, fullRect, paint)
            frameBitmap.recycle()
        }

        if (species != null && variant != null) {
            val fishBitmap = renderFishForWidget(context, species, variant)
            val slotLeft = safeW * 0.04f
            val slotTop = safeH * 0.26f
            val slotW = safeW * 0.38f
            val slotH = safeH * 0.62f
            val aspect = fishBitmap.width.toFloat() / fishBitmap.height.toFloat().coerceAtLeast(1f)
            val drawW: Float
            val drawH: Float
            if (slotW / slotH > aspect) {
                drawH = slotH
                drawW = drawH * aspect
            } else {
                drawW = slotW
                drawH = drawW / aspect
            }
            val left = slotLeft + (slotW - drawW) * 0.5f
            val top = slotTop + (slotH - drawH) * 0.5f
            canvas.drawBitmap(fishBitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
        }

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

    private fun buildCompositeKey(
        speciesId: String,
        variantId: String,
        widthPx: Int,
        heightPx: Int
    ): String = "$speciesId:$variantId:${widthPx}x${heightPx}"

    private fun decodeCachedSourceBitmap(
        res: Resources,
        @DrawableRes resId: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val key = "$resId:${reqWidth}x${reqHeight}"
        sourceBitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val decoded = decodeSampledBitmap(
            res = res,
            resId = resId,
            reqWidth = reqWidth,
            reqHeight = reqHeight,
            config = Bitmap.Config.ARGB_8888
        ) ?: return null
        sourceBitmapCache.put(key, decoded)
        return decoded
    }

    private fun applyTintedMaskLayer(
        canvas: Canvas,
        res: Resources,
        @DrawableRes maskRes: Int,
        tintColor: Int,
        alpha: Int,
        destRect: Rect
    ) {
        val maskBitmap = decodeCachedSourceBitmap(
            res = res,
            resId = maskRes,
            reqWidth = destRect.width(),
            reqHeight = destRect.height()
        ) ?: return

        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
            this.alpha = alpha
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawBitmap(maskBitmap, null, destRect, tintPaint)
    }

    /**
     * Restores crisp sclera, pupil, and specular highlight on top of tinted layers using
     * normalized eye anchors matching the 512x308 sculpted family base silhouettes.
     */
    private fun drawCrispEyesOverlay(
        canvas: Canvas,
        shape: FishBodyShape,
        w: Float,
        h: Float
    ) {
        val sx = w / 512f
        val sy = h / 308f
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 36, 42, 48) }
        val scleraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 246, 236) }
        val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 22, 26) }
        val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(245, 255, 255, 255) }

        fun drawEye(cx512: Float, cy308: Float, radius512: Float) {
            val cx = cx512 * sx
            val cy = cy308 * sy
            val r = radius512 * ((sx + sy) * 0.5f)
            canvas.drawCircle(cx, cy, r + 1.2f * sx, rimPaint)
            canvas.drawCircle(cx, cy, r, scleraPaint)
            canvas.drawCircle(cx + r * 0.10f, cy, r * 0.56f, pupilPaint)
            canvas.drawCircle(cx - r * 0.26f, cy - r * 0.30f, r * 0.24f, glintPaint)
        }

        when (shape) {
            FishBodyShape.FLATFISH -> {
                drawEye(404f, 128f, 11.2f)
                drawEye(418f, 150f, 10.6f)
            }
            FishBodyShape.BILLFISH -> drawEye(370f, 149f, 10.2f)
            FishBodyShape.PIKE_GAR -> drawEye(386f, 149f, 9.8f)
            FishBodyShape.EEL -> drawEye(456f, 147f, 8.2f)
            FishBodyShape.MAHI_PELAGIC -> drawEye(430f, 134f, 11.8f)
            FishBodyShape.SNOOK -> drawEye(422f, 142f, 13.0f)
            FishBodyShape.SHARK_RAY -> drawEye(422f, 145f, 9.8f)
            FishBodyShape.CATFISH -> drawEye(416f, 143f, 9.2f)
            FishBodyShape.SUNFISH -> drawEye(404f, 144f, 11.8f)
            FishBodyShape.GROUPER_HOGFISH -> drawEye(406f, 142f, 11.8f)
            FishBodyShape.TARPON_JACK -> drawEye(412f, 142f, 11.8f)
            FishBodyShape.TROUT_MACKEREL -> drawEye(422f, 142f, 11.5f)
            FishBodyShape.BOWFIN -> drawEye(410f, 142f, 11.5f)
            FishBodyShape.DRUM -> drawEye(408f, 142f, 11.5f)
            FishBodyShape.SNAPPER_GRUNT -> drawEye(414f, 144f, 11.8f)
            FishBodyShape.BASS -> drawEye(412f, 142f, 11.8f)
        }
    }
}
