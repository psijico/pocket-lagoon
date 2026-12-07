package com.dreamscoping.pocketlagoon.data

import androidx.datastore.preferences.core.*
import androidx.room.*
import org.json.JSONArray
import org.json.JSONObject

enum class CatchDisposition { SOLD, RELEASED, LOCKER, LEGACY }

/** The single authoritative player state. DataStore is read only for the initial import. */
@Entity(tableName = "player_wallet")
data class PlayerWalletEntity(
    @PrimaryKey val id: Int = 1,
    val coins: Int,
    val anglerXp: Int,
    val trophyTokens: Int,
    val preferencesJson: String
)

@Entity(tableName = "settlement_ledger", indices = [Index("catchId")])
data class SettlementLedgerEntity(
    @PrimaryKey val operationId: String,
    val catchId: Long,
    val disposition: String,
    val createdAtEpochMs: Long
)

/** Typed serialization for the existing preference keys; wallet values stay in SQL columns. */
internal object PlayerStateCodec {
    private val coins = intPreferencesKey("coins")
    private val xp = intPreferencesKey("angler_xp")
    private val tokens = intPreferencesKey("trophy_tokens")

    fun encode(prefs: Preferences): PlayerWalletEntity {
        val json = JSONObject()
        prefs.asMap().forEach { (key, value) ->
            if (key.name !in setOf(coins.name, xp.name, tokens.name)) {
                val type = when (value) {
                    is Int -> "int"
                    is Long -> "long"
                    is Boolean -> "boolean"
                    is String -> "string"
                    is Set<*> -> "set"
                    else -> error("Unsupported preference ${key.name}")
                }
                json.put(key.name, JSONObject().put("type", type)
                    .put("value", if (value is Set<*>) JSONArray(value.toList()) else value))
            }
        }
        return PlayerWalletEntity(coins = prefs[coins] ?: GamePrefs.DEFAULT_STARTING_COINS,
            anglerXp = prefs[xp] ?: 0, trophyTokens = prefs[tokens] ?: 0,
            preferencesJson = json.toString())
    }

    fun decode(state: PlayerWalletEntity): MutablePreferences {
        val prefs = mutablePreferencesOf(coins to state.coins, xp to state.anglerXp, tokens to state.trophyTokens)
        val json = JSONObject(state.preferencesJson)
        json.keys().forEach { name ->
            val entry = json.getJSONObject(name)
            when (entry.getString("type")) {
                "int" -> prefs[intPreferencesKey(name)] = entry.getInt("value")
                "long" -> prefs[longPreferencesKey(name)] = entry.getLong("value")
                "boolean" -> prefs[booleanPreferencesKey(name)] = entry.getBoolean("value")
                "string" -> prefs[stringPreferencesKey(name)] = entry.getString("value")
                "set" -> {
                    val values = entry.getJSONArray("value")
                    prefs[stringSetPreferencesKey(name)] = (0 until values.length()).map { values.getString(it) }.toSet()
                }
                else -> error("Unknown preference type for $name")
            }
        }
        return prefs
    }
}
