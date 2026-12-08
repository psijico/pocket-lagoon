package com.dreamscoping.pocketlagoon.ui.trophy

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.FishFormatters
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.LockerClaimMode
import com.dreamscoping.pocketlagoon.game.PendingPinnedLockerClaim
import com.dreamscoping.pocketlagoon.ui.render.FishMorphArtwork
import com.dreamscoping.pocketlagoon.ui.theme.CoralBobber
import com.dreamscoping.pocketlagoon.ui.theme.MintRipple
import com.dreamscoping.pocketlagoon.ui.theme.SunsetGold
import com.dreamscoping.pocketlagoon.ui.theme.rarityColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TrophyFilter(val label: String) {
    ALL("All"),
    PERSONAL_BESTS("Bests"),
    PB_LOCKER("Locker"),
    SPECIES_DEX("Dex")
}

private data class DetailSheetSelection(
    val species: SpeciesDef,
    val catchEntity: FishCatchEntity?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrophyLogScreen(
    prefs: GamePrefs,
    catches: List<FishCatchEntity>,
    statusMessage: String?,
    pendingPinnedLockerClaim: PendingPinnedLockerClaim?,
    onDisplayOnWidget: (catchId: Long, fishName: String) -> Unit,
    onCashInFromLocker: (FishCatchEntity) -> Unit,
    onReleaseFromLocker: (FishCatchEntity) -> Unit,
    onConfirmPinnedLockerClaim: (replacementPinCatchId: Long?) -> Unit,
    onDismissPinnedLockerClaim: () -> Unit,
    focusCatchId: Long? = null,
    onFocusCatchShown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeFilter by rememberSaveable { mutableStateOf(TrophyFilter.ALL) }
    var dexQuery by rememberSaveable { mutableStateOf("") }
    var dexSpot by rememberSaveable { mutableStateOf<WaterBody?>(null) }
    var dexUncaughtOnly by rememberSaveable { mutableStateOf(false) }
    var detailSelection by remember { mutableStateOf<DetailSheetSelection?>(null) }

    // Opened from the home-screen tank: show that fish's page once its catch has loaded
    LaunchedEffect(focusCatchId, catches) {
        val target = focusCatchId?.let { id -> catches.firstOrNull { it.id == id } } ?: return@LaunchedEffect
        SpeciesCatalog.byId(target.speciesId)?.let { detailSelection = DetailSheetSelection(it, target) }
        onFocusCatchShown()
    }

    val catchesBySpecies = remember(catches) { catches.groupBy { it.speciesId } }
    val bestBySpecies = remember(catchesBySpecies) {
        catchesBySpecies.mapValues { (_, list) -> list.maxBy { it.weightOz } }
    }
    val discoveredMorphsBySpecies = remember(catchesBySpecies) {
        catchesBySpecies.mapValues { (speciesId, list) ->
            val sp = SpeciesCatalog.byId(speciesId)
            list.mapNotNull { catchItem ->
                catchItem.variantId.ifBlank { sp?.defaultVariant?.variantId }
            }.toSet()
        }
    }
    val personalBestList = remember(bestBySpecies) {
        bestBySpecies.values.sortedByDescending { it.weightOz }
    }
    val personalBestIds = remember(bestBySpecies) {
        bestBySpecies.values.map { it.id }.toSet()
    }
    val stashedCatches = remember(catches) {
        catches.filter { it.isInLocker }
    }
    val displayedCatches = remember(activeFilter, catches, stashedCatches, personalBestList) {
        when (activeFilter) {
            TrophyFilter.ALL -> catches
            TrophyFilter.PERSONAL_BESTS -> personalBestList
            TrophyFilter.PB_LOCKER -> stashedCatches
            TrophyFilter.SPECIES_DEX -> emptyList()
        }
    }
    val orderedSpeciesDex = remember(bestBySpecies, dexQuery, dexSpot, dexUncaughtOnly) {
        val query = dexQuery.trim()
        SpeciesCatalog.all
            .filter { dexSpot == null || dexSpot in it.nativeBiomes }
            .filter { !dexUncaughtOnly || it.id !in bestBySpecies }
            .filter {
                query.isEmpty() ||
                    it.commonName.contains(query, ignoreCase = true) ||
                    it.latinName.contains(query, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<SpeciesDef> { it.id in bestBySpecies }
                    .thenBy { it.commonName }
            )
    }

    val discoveredCount = bestBySpecies.size
    val biggestCatch = remember(catches) { catches.maxByOrNull { it.weightOz } }
    val nextLockedSpot = WaterBody.entries.firstOrNull { !prefs.isSpotUnlocked(it) }
    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Angler Rank Progress Card
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Trophy Room & Species Dex",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )

                    if (statusMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1D4D5C),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Angler Rank Progress Card
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stars,
                                        contentDescription = null,
                                        tint = SunsetGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Angler Rank ${prefs.anglerRank}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${prefs.xpIntoCurrentRank} / ${prefs.xpForNextRank} XP",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SunsetGold
                                )
                            }

                            LinearProgressIndicator(
                                progress = { prefs.rankProgressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                                color = SunsetGold,
                                trackColor = Color(0xFF0E2A36)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total XP: ${prefs.anglerXp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (nextLockedSpot != null) {
                                        "Next Unlock: ${nextLockedSpot.displayName} (Rank ${nextLockedSpot.requiredRank})"
                                    } else {
                                        "All Fishing Spots Unlocked!"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintRipple,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Summary stats strip
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            TrophyStat("SPECIES", "$discoveredCount/${SpeciesCatalog.all.size}")
                            TrophyStat("STASHED", "${stashedCatches.size}")
                            TrophyStat("RECORD", biggestCatch?.let { FishFormatters.formatWeight(it.weightOz) } ?: "—")
                            TrophyStat("TOKENS", "${prefs.trophyTokens}")
                        }
                    }
                }
            }

            // Filter Chips: All Catches / Personal Bests / PB Locker / Species Dex
            item {
                // All four filters always fit on one row (the old scrolling row hid the Dex)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrophyFilter.entries.forEach { filter ->
                        val badge = when (filter) {
                            TrophyFilter.ALL -> "${catches.size}"
                            TrophyFilter.PERSONAL_BESTS -> "${personalBestList.size}"
                            TrophyFilter.PB_LOCKER -> "${stashedCatches.size}"
                            TrophyFilter.SPECIES_DEX -> "$discoveredCount"
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            modifier = Modifier.weight(1f),
                            label = {
                                Text(
                                    text = "${filter.label} $badge",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SunsetGold,
                                selectedLabelColor = Color(0xFF1E170B)
                            )
                        )
                    }
                }
            }

            if (activeFilter == TrophyFilter.SPECIES_DEX) {
                item(key = "dex_controls") {
                    DexControls(
                        query = dexQuery,
                        onQueryChange = { dexQuery = it },
                        spot = dexSpot,
                        onSpotChange = { dexSpot = it },
                        uncaughtOnly = dexUncaughtOnly,
                        onUncaughtOnlyChange = { dexUncaughtOnly = it }
                    )
                }
                if (orderedSpeciesDex.isEmpty()) {
                    item(key = "dex_empty") {
                        Text(
                            text = "No species match. Try another spot or clear the search.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        )
                    }
                }
                items(orderedSpeciesDex, key = { it.id }) { species ->
                    val pb = bestBySpecies[species.id]
                    val discoveredMorphIds = discoveredMorphsBySpecies[species.id].orEmpty()
                    SpeciesDexCard(
                        species = species,
                        personalBest = pb,
                        discoveredMorphCount = discoveredMorphIds.size,
                        onOpenDetails = {
                            detailSelection = DetailSheetSelection(species = species, catchEntity = pb)
                        },
                        onDisplayPbInTank = {
                            if (pb != null) onDisplayOnWidget(pb.id, pb.commonName)
                        }
                    )
                }
            } else if (displayedCatches.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.fish_silhouette_empty),
                                contentDescription = null,
                                modifier = Modifier.size(width = 110.dp, height = 66.dp)
                            )
                            Text(
                                text = when (activeFilter) {
                                    TrophyFilter.PB_LOCKER -> "Your PB Locker is empty"
                                    TrophyFilter.PERSONAL_BESTS -> "No Personal Bests yet"
                                    else -> "No catches logged yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = when (activeFilter) {
                                    TrophyFilter.PB_LOCKER -> "Choose 'Keep in Locker' on the Catch Modal to stash fish and claim Coins or XP/Tokens later."
                                    else -> "Cast a line to log catches, study all ${SpeciesCatalog.all.size} native species in the Species Dex, and display any catch in your Home Tank!"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(displayedCatches, key = { it.id }) { item ->
                    val speciesDef = SpeciesCatalog.byId(item.speciesId)
                    CatchLogCard(
                        catchEntity = item,
                        isSpeciesPersonalBest = item.id in personalBestIds,
                        formattedDate = dateFormatter.format(Date(item.caughtAtEpochMs)),
                        onCardClick = {
                            if (speciesDef != null) {
                                detailSelection = DetailSheetSelection(species = speciesDef, catchEntity = item)
                            }
                        },
                        onDisplayOnWidget = { onDisplayOnWidget(item.id, item.commonName) },
                        onCashIn = { onCashInFromLocker(item) },
                        onRelease = { onReleaseFromLocker(item) }
                    )
                }
            }
        }

        // Fish Detail Sheet (tapping any Catch Card or Species Dex card)
        val activeDetail = detailSelection
        if (activeDetail != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { detailSelection = null },
                sheetState = sheetState,
                containerColor = Color(0xFF102A36)
            ) {
                FishDetailSheetContent(
                    species = activeDetail.species,
                    catchEntity = activeDetail.catchEntity,
                    discoveredMorphIds = discoveredMorphsBySpecies[activeDetail.species.id].orEmpty(),
                    formattedDate = activeDetail.catchEntity?.let { dateFormatter.format(Date(it.caughtAtEpochMs)) },
                    onDisplayInTank = {
                        val target = activeDetail.catchEntity
                        if (target != null) {
                            onDisplayOnWidget(target.id, target.commonName)
                            detailSelection = null
                        }
                    }
                )
            }
        }

        // Prompt when cashing in / releasing a currently pinned stashed fish
        if (pendingPinnedLockerClaim != null) {
            val replacementCandidates = remember(catches, pendingPinnedLockerClaim) {
                catches.filter { it.id != pendingPinnedLockerClaim.targetCatch.id }
            }
            PinnedLockerResolveDialog(
                pendingClaim = pendingPinnedLockerClaim,
                replacementCandidates = replacementCandidates,
                onSelectReplacementAndClaim = { replacementId ->
                    onConfirmPinnedLockerClaim(replacementId)
                },
                onClearPinAndClaim = { onConfirmPinnedLockerClaim(null) },
                onDismiss = onDismissPinnedLockerClaim
            )
        }
    }
}

/** Search plus spot / not-yet-caught filters for the Species Dex. */
@Composable
private fun DexControls(
    query: String,
    onQueryChange: (String) -> Unit,
    spot: WaterBody?,
    onSpotChange: (WaterBody?) -> Unit,
    uncaughtOnly: Boolean,
    onUncaughtOnlyChange: (Boolean) -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = SunsetGold,
        selectedLabelColor = Color(0xFF1E170B)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = "Search by name or Latin name",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8AA8B5)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MintRipple,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = Color(0xFFBBD7E0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = MintRipple,
                unfocusedBorderColor = Color(0x44FFFFFF),
                focusedContainerColor = Color(0xFF102A36),
                unfocusedContainerColor = Color(0xFF102A36)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            item {
                FilterChip(
                    selected = uncaughtOnly,
                    onClick = { onUncaughtOnlyChange(!uncaughtOnly) },
                    label = { Text("Not caught yet", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MintRipple,
                        selectedLabelColor = Color(0xFF0A241E)
                    )
                )
            }
            item {
                FilterChip(
                    selected = spot == null,
                    onClick = { onSpotChange(null) },
                    label = { Text("All spots", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                    colors = chipColors
                )
            }
            items(WaterBody.entries, key = { it.name }) { option ->
                FilterChip(
                    selected = spot == option,
                    onClick = { onSpotChange(if (spot == option) null else option) },
                    label = { Text(option.displayName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                    colors = chipColors
                )
            }
        }
    }
}

@Composable
private fun TrophyStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = SunsetGold,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeciesDexCard(
    species: SpeciesDef,
    personalBest: FishCatchEntity?,
    discoveredMorphCount: Int,
    onOpenDetails: () -> Unit,
    onDisplayPbInTank: () -> Unit
) {
    val discovered = personalBest != null
    val totalMorphs = species.colorVariants.size

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (discovered) MaterialTheme.colorScheme.surface else Color(0xFF102732)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (personalBest?.isPinnedToWidget == true) {
                    Modifier.border(1.5.dp, SunsetGold, RoundedCornerShape(18.dp))
                } else if (discovered) {
                    Modifier.border(1.dp, rarityColor(species.rarity).copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onOpenDetails)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 86.dp, height = 58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0B222C))
                        .padding(5.dp)
                ) {
                    if (personalBest != null) {
                        FishMorphArtwork(
                            species = species,
                            variant = species.variantById(personalBest.variantId),
                            contentDescription = species.commonName,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.fish_silhouette_empty),
                            contentDescription = species.commonName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.4f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(shape = CircleShape, color = rarityColor(species.rarity)) {
                            Text(
                                text = species.rarity.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF141B1F),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = CircleShape, color = Color(0xFF1A4B45)) {
                            Text(
                                text = "$discoveredMorphCount / $totalMorphs Morphs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintRipple,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = species.commonName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = species.latinName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = Color(0xFF9AC2D1)
                    )
                    Text(
                        text = if (personalBest != null) {
                            "PB: ${FishFormatters.formatWeight(personalBest.weightOz)}  •  ${FishFormatters.formatLength(personalBest.lengthTenthsIn)}"
                        } else {
                            "Not yet caught  •  Tap for habitat & morph guide"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (personalBest != null) SunsetGold else Color(0xFF8AA8B5)
                    )
                }
            }

            Text(
                text = species.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD2E6EE),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                species.nativeBiomes.forEach { biome ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF123747)
                    ) {
                        Text(
                            text = biome.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFBBD7E0),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (personalBest != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (personalBest.isPinnedToWidget) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF473415),
                            onClick = onDisplayPbInTank
                        ) {
                            Text(
                                text = "In tank · tap to remove",
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetGold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDisplayPbInTank,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = SunsetGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add PB to Tank",
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatchLogCard(
    catchEntity: FishCatchEntity,
    isSpeciesPersonalBest: Boolean,
    formattedDate: String,
    onCardClick: () -> Unit,
    onDisplayOnWidget: () -> Unit,
    onCashIn: () -> Unit,
    onRelease: () -> Unit
) {
    val speciesDef = SpeciesCatalog.byId(catchEntity.speciesId)
    val resolvedVariant = speciesDef?.variantById(catchEntity.variantId)
    val latinName = SpeciesCatalog.resolveLatinName(catchEntity.speciesId, catchEntity.latinName)
    val morphLabel = catchEntity.variantLabel.ifBlank { resolvedVariant?.label.orEmpty() }
    val badgeColor = rarityColor(catchEntity.rarity)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (catchEntity.isPinnedToWidget) {
                    Modifier.border(1.5.dp, SunsetGold, RoundedCornerShape(18.dp))
                } else if (catchEntity.isInLocker) {
                    Modifier.border(1.dp, MintRipple.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 118.dp, height = 74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E2A36))
                        .padding(3.dp)
                ) {
                    FishMorphArtwork(
                        species = speciesDef,
                        variant = resolvedVariant,
                        contentDescription = catchEntity.commonName,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(shape = CircleShape, color = badgeColor) {
                            Text(
                                text = catchEntity.rarity.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF141B1F),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (isSpeciesPersonalBest) {
                            Surface(shape = CircleShape, color = Color(0xFF473415)) {
                                Text(
                                    text = "PB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SunsetGold,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (catchEntity.isInLocker) {
                            Surface(shape = CircleShape, color = Color(0xFF1A4B45)) {
                                Text(
                                    text = "IN LOCKER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintRipple,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = catchEntity.commonName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    if (latinName.isNotBlank()) {
                        Text(
                            text = latinName,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFF9AC2D1)
                        )
                    }

                    Text(
                        text = "${FishFormatters.formatWeight(catchEntity.weightOz)}  •  ${FishFormatters.formatLength(catchEntity.lengthTenthsIn)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE2F1F5),
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = "Caught at ${FishFormatters.formatLocation(catchEntity.waterBody)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFBBD7E0)
                    )

                    if (morphLabel.isNotBlank()) {
                        Text(
                            text = morphLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MintRipple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Bottom action strip: Display in Tank + (if stashed) Cash In / Release
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (catchEntity.isPinnedToWidget) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF473415),
                        onClick = onDisplayOnWidget
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SunsetGold,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "In tank · tap to remove",
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onDisplayOnWidget,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = SunsetGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add to Tank",
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (catchEntity.isInLocker) {
                    Button(
                        onClick = onCashIn,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunsetGold,
                            contentColor = Color(0xFF1E170B)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Cash In (${catchEntity.coinValue}c)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (catchEntity.isInLocker) {
                val releaseText = if (catchEntity.tokenValue > 0) {
                    "Release from Locker  (+${catchEntity.xpValue} XP, +${catchEntity.tokenValue} Token${if (catchEntity.tokenValue == 1) "" else "s"})"
                } else {
                    "Release from Locker  (+${catchEntity.xpValue} XP)"
                }
                OutlinedButton(
                    onClick = onRelease,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MintRipple,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = releaseText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MintRipple,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FishDetailSheetContent(
    species: SpeciesDef,
    catchEntity: FishCatchEntity?,
    discoveredMorphIds: Set<String>,
    formattedDate: String?,
    onDisplayInTank: () -> Unit
) {
    val activeVariant = catchEntity?.let { species.variantById(it.variantId) } ?: species.defaultVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Artwork hero stage
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF235D73), Color(0xFF0A212B))
                    )
                )
        ) {
            FishMorphArtwork(
                species = species,
                variant = activeVariant,
                contentDescription = species.commonName,
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(110.dp)
            )
        }

        // Common Name + Latin Name + Rarity
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = species.commonName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = species.latinName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF9AC2D1)
                )
            }
            Surface(shape = CircleShape, color = rarityColor(species.rarity)) {
                Text(
                    text = species.rarity.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF141B1F),
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Specific Catch Stats (when opened from a Catch Log / PB card)
        if (catchEntity != null) {
            val lureName = TackleCatalog.lureById(catchEntity.lureId).name
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF153847))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    DetailMetric("WEIGHT", FishFormatters.formatWeight(catchEntity.weightOz))
                    DetailMetric("LENGTH", FishFormatters.formatLength(catchEntity.lengthTenthsIn))
                    DetailMetric("LURE USED", lureName)
                }
                Text(
                    text = "Location Caught: ${FishFormatters.formatLocation(catchEntity.waterBody)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MintRipple
                )
                if (formattedDate != null) {
                    Text(
                        text = "Caught On: $formattedDate",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFBBD7E0)
                    )
                }
                if (!catchEntity.isPinnedToWidget) {
                    Button(
                        onClick = onDisplayInTank,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunsetGold,
                            contentColor = Color(0xFF1E170B)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add to Home Tank (holds 3)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDisplayInTank,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Remove from Home Tank", color = SunsetGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Field Guide Description
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0D2430))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Field Guide Description",
                style = MaterialTheme.typography.titleMedium,
                color = SunsetGold,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = species.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE0F0F5)
            )
            Text(
                text = "Typical Range: ${FishFormatters.formatWeight(species.minWeightOz)} – ${FishFormatters.formatWeight(species.maxWeightOz)}  •  ${FishFormatters.formatLength(species.minLengthTenthsIn)} – ${FishFormatters.formatLength(species.maxLengthTenthsIn)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF9AC2D1)
            )
        }

        // Native Habitats
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Native Habitats",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                species.nativeBiomes.forEach { biome ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1A4B45)
                    ) {
                        Text(
                            text = biome.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MintRipple,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Color Morphs Discovery Guide
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Color Variations (${discoveredMorphIds.size} / ${species.colorVariants.size} Discovered)",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            species.colorVariants.forEach { variant ->
                val isDiscovered = variant.variantId in discoveredMorphIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDiscovered) Color(0xFF173D4E) else Color(0xFF0E2530))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FishMorphArtwork(
                        species = species,
                        variant = variant,
                        contentDescription = variant.label,
                        modifier = Modifier
                            .size(width = 74.dp, height = 46.dp)
                            .alpha(if (isDiscovered) 1f else 0.45f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = variant.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isDiscovered) Color.White else Color(0xFFA0BCC7),
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = if (isDiscovered) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (isDiscovered) MintRipple else Color(0xFF6B8A96),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = variant.bioNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBBD7E0)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9AC2D1)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PinnedLockerResolveDialog(
    pendingClaim: PendingPinnedLockerClaim,
    replacementCandidates: List<FishCatchEntity>,
    onSelectReplacementAndClaim: (Long) -> Unit,
    onClearPinAndClaim: () -> Unit,
    onDismiss: () -> Unit
) {
    val target = pendingClaim.targetCatch
    val actionTitle = when (pendingClaim.mode) {
        LockerClaimMode.CASH_IN_COINS -> if (target.keepXpValue > 0) {
            "Cash In (+${target.coinValue}c, +${target.keepXpValue} XP)"
        } else {
            "Cash In (+${target.coinValue}c)"
        }
        LockerClaimMode.RELEASE_XP_TOKENS -> if (target.tokenValue > 0) {
            "Release (+${target.xpValue} XP, +${target.tokenValue}T)"
        } else {
            "Release (+${target.xpValue} XP)"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF133342)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, SunsetGold, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Currently Displayed in Tank",
                    style = MaterialTheme.typography.titleMedium,
                    color = SunsetGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Your ${target.commonName} (${FishFormatters.formatWeight(target.weightOz)}) is pinned to the Home Screen Tank. Pick another catch to display or clear the widget pin before completing $actionTitle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD7ECF2)
                )

                if (replacementCandidates.isNotEmpty()) {
                    Text(
                        text = "Switch Home Tank Display To:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MintRipple
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(replacementCandidates, key = { it.id }) { candidate ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1C4657),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectReplacementAndClaim(candidate.id) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.commonName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${FishFormatters.formatWeight(candidate.weightOz)} • ${candidate.rarity.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFB3D3DE)
                                        )
                                    }
                                    Text(
                                        text = "Select",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SunsetGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onClearPinAndClaim,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralBobber,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Clear Tank Pin & $actionTitle",
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Cancel", color = Color(0xFFBBD7E0))
                }
            }
        }
    }
}
