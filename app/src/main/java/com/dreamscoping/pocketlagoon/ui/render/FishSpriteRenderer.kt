package com.dreamscoping.pocketlagoon.ui.render

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer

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
    val imageBitmap = remember(species.id, resolvedVariant.variantId) {
        FishSpriteRenderer.renderForUi(context, species, resolvedVariant).asImageBitmap()
    }
    Image(
        bitmap = imageBitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}
