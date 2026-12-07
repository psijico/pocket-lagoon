package com.dreamscoping.pocketlagoon.data

import android.content.Context
import androidx.annotation.DrawableRes
import com.dreamscoping.pocketlagoon.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

data class SpeciesDef(
    val id: String,
    val commonName: String,
    val latinName: String,
    val description: String,
    val tagline: String,
    val rarity: Rarity,
    val nativeBiomes: Set<WaterBody>,
    val minWeightOz: Int,
    val maxWeightOz: Int,
    val minLengthTenthsIn: Int,
    val maxLengthTenthsIn: Int,
    val baseCoinValue: Int,
    val baseXpValue: Int = rarity.baseXp,
    val baseTokenValue: Int = rarity.releaseTrophyTokens,
    val preferredLureId: String,
    val fightDifficulty: Float,
    @DrawableRes val drawableRes: Int,
    val bodyShape: FishBodyShape,
    val depthZone: DepthZone,
    val colorVariants: List<FishColorVariant>
) {
    val variants: List<FishColorVariant>
        get() = colorVariants

    val baseSpawnWeight: Double
        get() = rarity.baseSpawnWeight

    val defaultVariant: FishColorVariant
        get() = colorVariants.first()

    fun variantById(variantId: String?): FishColorVariant =
        if (variantId.isNullOrBlank()) {
            defaultVariant
        } else {
            colorVariants.firstOrNull { it.variantId == variantId } ?: defaultVariant
        }
}

typealias FishSpecies = SpeciesDef

object SpeciesCatalog {
    private const val ASSET_FILE = "species_catalog.json"

    private val drawableLookup: Map<String, Int> = mapOf(
        "fish_bluegill" to R.drawable.fish_bluegill,
        "fish_largemouth_bass" to R.drawable.fish_largemouth_bass,
        "fish_channel_catfish" to R.drawable.fish_channel_catfish,
        "fish_chain_pickerel" to R.drawable.fish_chain_pickerel,
        "fish_bowfin" to R.drawable.fish_bowfin,
        "fish_snook" to R.drawable.fish_snook,
        "fish_redfish" to R.drawable.fish_redfish,
        "fish_spotted_seatrout" to R.drawable.fish_spotted_seatrout,
        "fish_mangrove_snapper" to R.drawable.fish_mangrove_snapper,
        "fish_gar" to R.drawable.fish_gar,
        "fish_eel" to R.drawable.fish_eel,
        "fish_tarpon" to R.drawable.fish_tarpon,
        "fish_shark" to R.drawable.fish_shark,
        "fish_flounder" to R.drawable.fish_flounder,
        "fish_grouper" to R.drawable.fish_grouper,
        "fish_mahi" to R.drawable.fish_mahi,
        "fish_billfish" to R.drawable.fish_billfish,
        "fish_jack" to R.drawable.fish_jack,
        "fish_peacock_bass" to R.drawable.fish_peacock_bass
    )

    @Volatile
    private var loadedList: List<SpeciesDef> = emptyList()

    @Volatile
    private var byIdMap: Map<String, SpeciesDef> = emptyMap()

    val all: List<SpeciesDef>
        get() = loadedList

    fun ensureLoaded(context: Context) {
        if (loadedList.isNotEmpty()) return
        synchronized(this) {
            if (loadedList.isNotEmpty()) return
            context.applicationContext.assets.open(ASSET_FILE).use { stream ->
                loadFromStreamLocked(stream)
            }
        }
    }

    fun loadFromStream(stream: InputStream) {
        synchronized(this) {
            loadFromStreamLocked(stream)
        }
    }

    private fun loadFromStreamLocked(stream: InputStream) {
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parsed = parseJson(raw)
        loadedList = parsed
        byIdMap = parsed.associateBy { it.id }
    }

    fun byId(speciesId: String): SpeciesDef? = byIdMap[speciesId]

    fun findById(speciesId: String): SpeciesDef? = byIdMap[speciesId]

    fun findVariant(speciesId: String, variantId: String?): FishColorVariant? =
        byIdMap[speciesId]?.variantById(variantId)

    fun resolveLatinName(speciesId: String, storedLatinName: String = ""): String =
        storedLatinName.ifBlank { byIdMap[speciesId]?.latinName.orEmpty() }

    @DrawableRes
    fun resolveDrawableRes(speciesId: String): Int =
        byIdMap[speciesId]?.drawableRes ?: R.drawable.fish_silhouette_empty

    fun forWaterBody(waterBody: WaterBody): List<SpeciesDef> =
        loadedList.filter { waterBody in it.nativeBiomes }

    private fun parseJson(jsonText: String): List<SpeciesDef> {
        val root = JSONArray(jsonText)
        val result = ArrayList<SpeciesDef>(root.length())
        for (i in 0 until root.length()) {
            val obj = root.getJSONObject(i)
            val rarity = Rarity.valueOf(obj.getString("rarity"))
            val biomes = parseBiomes(obj.getJSONArray("nativeBiomes"))
            val drawableName = obj.optString("drawableName", "")
            val drawableRes = drawableLookup[drawableName] ?: R.drawable.fish_silhouette_empty
            val bodyShape = runCatching {
                FishBodyShape.valueOf(obj.getString("bodyShape"))
            }.getOrDefault(FishBodyShape.BASS)

            val variantsArray = if (obj.has("colorVariants")) {
                obj.getJSONArray("colorVariants")
            } else {
                obj.getJSONArray("variants")
            }
            val variants = ArrayList<FishColorVariant>(variantsArray.length())
            for (j in 0 until variantsArray.length()) {
                variants.add(parseVariant(variantsArray.getJSONObject(j)))
            }

            val id = obj.getString("id")
            val preferredLureId = obj.getString("preferredLureId")
            val depthZone = obj.optString("depthZone", "").takeIf { it.isNotBlank() }
                ?.let { runCatching { DepthZone.valueOf(it) }.getOrNull() }
                ?: inferDepthZone(id, bodyShape, preferredLureId)

            result.add(
                SpeciesDef(
                    id = id,
                    commonName = obj.getString("commonName"),
                    latinName = obj.getString("latinName"),
                    description = obj.getString("description"),
                    tagline = obj.optString("tagline", obj.getString("description")),
                    rarity = rarity,
                    nativeBiomes = biomes,
                    minWeightOz = obj.getInt("minWeightOz"),
                    maxWeightOz = obj.getInt("maxWeightOz"),
                    minLengthTenthsIn = obj.getInt("minLengthTenthsIn"),
                    maxLengthTenthsIn = obj.getInt("maxLengthTenthsIn"),
                    baseCoinValue = obj.getInt("baseCoinValue"),
                    baseXpValue = obj.optInt("baseXpValue", rarity.baseXp),
                    baseTokenValue = obj.optInt("baseTokenValue", rarity.releaseTrophyTokens),
                    preferredLureId = preferredLureId,
                    fightDifficulty = obj.getDouble("fightDifficulty").toFloat(),
                    drawableRes = drawableRes,
                    bodyShape = bodyShape,
                    depthZone = depthZone,
                    colorVariants = variants
                )
            )
        }
        return result
    }

    private fun parseVariant(obj: JSONObject): FishColorVariant {
        val prefBiomes = if (obj.has("preferredBiomes")) {
            parseBiomes(obj.getJSONArray("preferredBiomes"))
        } else {
            emptySet()
        }
        val patternType = runCatching {
            PatternType.valueOf(obj.getString("patternType"))
        }.getOrDefault(PatternType.COUNTERSHADE_CLEAN)

        return FishColorVariant(
            variantId = obj.getString("variantId"),
            label = obj.getString("label"),
            bioNote = obj.getString("bioNote"),
            spawnWeight = obj.getDouble("spawnWeight"),
            preferredBiomes = prefBiomes,
            dorsalHex = parseHexColor(obj.getString("dorsalHex")),
            flankHex = parseHexColor(obj.getString("flankHex")),
            ventralHex = parseHexColor(obj.getString("ventralHex")),
            finHex = parseHexColor(obj.getString("finHex")),
            patternHex = parseHexColor(obj.getString("patternHex")),
            patternType = patternType
        )
    }

    private fun parseBiomes(arr: JSONArray): Set<WaterBody> {
        val set = LinkedHashSet<WaterBody>(arr.length())
        for (i in 0 until arr.length()) {
            set.add(WaterBody.fromStoredName(arr.getString(i)))
        }
        return set
    }

    internal fun inferDepthZone(
        speciesId: String,
        bodyShape: FishBodyShape,
        preferredLureId: String
    ): DepthZone {
        val surfaceIds = setOf(
            "brook_silverside", "golden_shiner", "threadfin_shad", "striped_mullet",
            "atlantic_needlefish", "houndfish", "ladyfish", "tarpon", "tripletail",
            "dolphinfish", "atlantic_sailfish", "bullseye_snakehead", "bowfin",
            "florida_gar", "spotted_gar", "longnose_gar", "alligator_gar",
            "butterfly_peacock_bass", "largemouth_bass", "chain_pickerel", "redfin_pickerel"
        )
        val bottomIds = setOf(
            "redear_sunfish", "warmouth", "mud_sunfish", "pirate_perch", "lake_chubsucker",
            "spotted_sucker", "gulf_sturgeon", "striped_mojarra", "yellowfin_mojarra",
            "atlantic_croaker", "spot_croaker", "sheepshead", "black_drum", "red_drum",
            "nurse_shark", "inshore_lizardfish", "florida_pompano", "bonefish", "permit",
            "sand_perch", "black_sea_bass", "gray_triggerfish", "hogfish", "red_snapper",
            "gag_grouper", "red_grouper", "goliath_grouper"
        )
        return when {
            speciesId in surfaceIds -> DepthZone.SURFACE
            speciesId in bottomIds -> DepthZone.BOTTOM
            bodyShape in setOf(FishBodyShape.CATFISH, FishBodyShape.FLATFISH, FishBodyShape.EEL, FishBodyShape.GROUPER_HOGFISH) -> DepthZone.BOTTOM
            bodyShape in setOf(FishBodyShape.MAHI_PELAGIC, FishBodyShape.BILLFISH, FishBodyShape.BOWFIN) -> DepthZone.SURFACE
            preferredLureId == "topwater_frog" || preferredLureId == "offshore_skirt" -> DepthZone.SURFACE
            preferredLureId == "bucktail_jig" -> DepthZone.BOTTOM
            else -> DepthZone.MID_COLUMN
        }
    }

    internal fun parseHexColor(hex: String): Long {
        val clean = hex.trim().removePrefix("#")
        val rgb = clean.toLong(16)
        return if (clean.length <= 6) (0xFF000000L or rgb) else rgb
    }
}
