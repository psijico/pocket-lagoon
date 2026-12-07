package com.dreamscoping.pocketlagoon.ui.render

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import com.dreamscoping.pocketlagoon.game.SpriteSizeBucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FishMorphArtwork(
    species: SpeciesDef?,
    variant: FishColorVariant?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    sizeBucket: SpriteSizeBucket = SpriteSizeBucket.HERO,
    colorFilter: ColorFilter? = null
) {
    if (species == null) {
        Image(
            painter = painterResource(id = R.drawable.fish_silhouette_empty),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current.applicationContext
    val resolvedVariant = variant ?: species.defaultVariant

    // Fast-path: immediate cache hit avoids placeholder flash on scroll reuse
    val cachedBitmap: ImageBitmap? = remember(species.id, resolvedVariant.variantId, sizeBucket) {
        FishSpriteRenderer.getCachedOrNull(species, resolvedVariant, sizeBucket)?.asImageBitmap()
    }

    val renderedBitmap by produceState<ImageBitmap?>(
        initialValue = cachedBitmap,
        key1 = species.id,
        key2 = resolvedVariant.variantId,
        key3 = sizeBucket
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                FishSpriteRenderer.renderForUi(
                    context = context,
                    species = species,
                    variant = resolvedVariant,
                    bucket = sizeBucket
                ).asImageBitmap()
            }
        }
    }

    val bitmap = renderedBitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.fish_silhouette_empty),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = modifier.alpha(0.32f)
        )
    }
}
