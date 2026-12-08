package com.dreamscoping.pocketlagoon.ui.render

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FishMorphArtwork(
    species: SpeciesDef?,
    variant: FishColorVariant?,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    if (species == null) {
        Image(
            painter = painterResource(id = R.drawable.fish_silhouette_empty),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val resolvedVariant = variant ?: species.defaultVariant
    // Cached art shows instantly; first-time paints happen off the main thread
    val imageBitmap: ImageBitmap? by produceState(
        initialValue = FishSpriteRenderer.cachedForUi(species, resolvedVariant)?.asImageBitmap(),
        species.id,
        resolvedVariant.variantId
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                FishSpriteRenderer.renderForUi(context, species, resolvedVariant).asImageBitmap()
            }
        }
    }
    val bitmap = imageBitmap
    if (bitmap == null) {
        Box(modifier = modifier)
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    }
}
