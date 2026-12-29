package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.DreamAlias
import com.example.domain.model.DreamNarrativeSuggester
import com.example.domain.model.SuggestionFeedback
import com.example.domain.model.SuggestionTargetCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.suggestionPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oniria_suggestion_prefs"
)

class SuggestionPreferencesRepository(private val context: Context) {

    private object Keys {
        val ALIASES_JSON = stringPreferencesKey("aliases_json")
        val CUSTOM_EMOTIONS_JSON = stringPreferencesKey("custom_emotions_json")
        val FEEDBACK_JSON = stringPreferencesKey("suggestion_feedback_json")
    }

    val aliasesFlow: Flow<List<DreamAlias>> = context.suggestionPrefsDataStore.data.map { prefs ->
        val raw = prefs[Keys.ALIASES_JSON]
        if (raw == null) {
            defaultAliases()
        } else {
            parseAliases(raw)
        }
    }

    val customEmotionsFlow: Flow<List<String>> = context.suggestionPrefsDataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_EMOTIONS_JSON] ?: "[]"
        parseStringList(raw)
    }

    val feedbackFlow: Flow<Map<String, SuggestionFeedback>> =
        context.suggestionPrefsDataStore.data.map { prefs ->
            val raw = prefs[Keys.FEEDBACK_JSON] ?: "{}"
            parseFeedbackMap(raw)
        }

    suspend fun addAlias(
        triggersRaw: String,
        targetValue: String,
        category: SuggestionTargetCategory
    ) {
        val cleanTarget = targetValue.trim()
        val triggers = parseTriggers(triggersRaw)
        if (cleanTarget.isEmpty() || triggers.isEmpty()) return

        context.suggestionPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.ALIASES_JSON]?.let(::parseAliases) ?: defaultAliases()
            val updated = current + DreamAlias(
                id = UUID.randomUUID().toString(),
                triggers = triggers,
                targetValue = cleanTarget,
                category = category
            )
            prefs[Keys.ALIASES_JSON] = encodeAliases(updated)
        }
    }

    suspend fun updateAlias(
        id: String,
        triggersRaw: String,
        targetValue: String,
        category: SuggestionTargetCategory
    ) {
        val cleanTarget = targetValue.trim()
        val triggers = parseTriggers(triggersRaw)
        if (cleanTarget.isEmpty() || triggers.isEmpty()) return

        context.suggestionPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.ALIASES_JSON]?.let(::parseAliases) ?: defaultAliases()
            val updated = current.map { alias ->
                if (alias.id == id) {
                    alias.copy(
                        triggers = triggers,
                        targetValue = cleanTarget,
                        category = category
                    )
                } else {
                    alias
                }
            }
            prefs[Keys.ALIASES_JSON] = encodeAliases(updated)
        }
    }

    suspend fun deleteAlias(id: String) {
        context.suggestionPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.ALIASES_JSON]?.let(::parseAliases) ?: defaultAliases()
            val updated = current.filterNot { it.id == id }
            prefs[Keys.ALIASES_JSON] = encodeAliases(updated)
        }
    }

    suspend fun addCustomEmotion(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        context.suggestionPrefsDataStore.edit { prefs ->
            val current = parseStringList(prefs[Keys.CUSTOM_EMOTIONS_JSON] ?: "[]")
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                prefs[Keys.CUSTOM_EMOTIONS_JSON] = encodeStringList(listOf(clean) + current)
            }
        }
    }

    suspend fun renameCustomEmotion(oldName: String, newName: String) {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty()) return
        context.suggestionPrefsDataStore.edit { prefs ->
            val current = parseStringList(prefs[Keys.CUSTOM_EMOTIONS_JSON] ?: "[]")
            val mapped = current.map { existing ->
                if (existing.equals(cleanOld, ignoreCase = true)) cleanNew else existing
            }
            prefs[Keys.CUSTOM_EMOTIONS_JSON] = encodeStringList(distinctIgnoringCase(mapped))
        }
    }

    suspend fun deleteCustomEmotion(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        context.suggestionPrefsDataStore.edit { prefs ->
            val current = parseStringList(prefs[Keys.CUSTOM_EMOTIONS_JSON] ?: "[]")
            val filtered = current.filterNot { it.equals(clean, ignoreCase = true) }
            prefs[Keys.CUSTOM_EMOTIONS_JSON] = encodeStringList(filtered)
        }
    }

    suspend fun recordAccepted(
        feedbackKey: String,
        displayLabel: String,
        confirmedCategory: SuggestionTargetCategory,
        alsoRecordEntityKey: Boolean = false
    ) {
        context.suggestionPrefsDataStore.edit { prefs ->
            val map = parseFeedbackMap(prefs[Keys.FEEDBACK_JSON] ?: "{}").toMutableMap()
            val keysToUpdate = buildList {
                add(feedbackKey)
                add(DreamNarrativeSuggester.feedbackKey(confirmedCategory, displayLabel))
                if (alsoRecordEntityKey) {
                    add(DreamNarrativeSuggester.entityFeedbackKey(displayLabel))
                }
            }.distinct()

            keysToUpdate.forEach { key ->
                val existing = map[key]
                map[key] = SuggestionFeedback(
                    key = key,
                    displayLabel = displayLabel,
                    learnedCategory = confirmedCategory,
                    acceptCount = (existing?.acceptCount ?: 0) + 1,
                    dismissCount = existing?.dismissCount ?: 0
                )
            }
            prefs[Keys.FEEDBACK_JSON] = encodeFeedbackMap(map)
        }
    }

    suspend fun recordDismissed(
        feedbackKey: String,
        displayLabel: String,
        category: SuggestionTargetCategory
    ) {
        context.suggestionPrefsDataStore.edit { prefs ->
            val map = parseFeedbackMap(prefs[Keys.FEEDBACK_JSON] ?: "{}").toMutableMap()
            val existing = map[feedbackKey]
            map[feedbackKey] = SuggestionFeedback(
                key = feedbackKey,
                displayLabel = displayLabel,
                learnedCategory = existing?.learnedCategory ?: category,
                acceptCount = existing?.acceptCount ?: 0,
                dismissCount = (existing?.dismissCount ?: 0) + 1
            )
            prefs[Keys.FEEDBACK_JSON] = encodeFeedbackMap(map)
        }
    }

    companion object {
        fun defaultAliases(): List<DreamAlias> = listOf(
            DreamAlias(
                id = "default_mama",
                triggers = listOf("mamá", "madre", "mami"),
                targetValue = "Mamá",
                category = SuggestionTargetCategory.PERSON
            )
        )

        fun parseTriggers(raw: String): List<String> =
            distinctIgnoringCase(
                raw.split(",", ";", "\n")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            )

        private fun distinctIgnoringCase(values: List<String>): List<String> {
            val seen = HashSet<String>()
            val out = ArrayList<String>()
            values.forEach { value ->
                val clean = value.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    out.add(clean)
                }
            }
            return out
        }

        private fun parseStringList(raw: String): List<String> = runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())

        private fun encodeStringList(items: List<String>): String {
            val array = JSONArray()
            items.forEach { array.put(it) }
            return array.toString()
        }

        private fun parseAliases(raw: String): List<DreamAlias> = runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val target = obj.optString("targetValue").trim()
                    if (target.isEmpty()) continue
                    val triggersArr = obj.optJSONArray("triggers")
                    val triggers = buildList {
                        if (triggersArr != null) {
                            for (j in 0 until triggersArr.length()) {
                                val t = triggersArr.optString(j).trim()
                                if (t.isNotEmpty()) add(t)
                            }
                        }
                    }
                    if (triggers.isEmpty()) continue
                    val catName = obj.optString("category", SuggestionTargetCategory.PERSON.name)
                    val category = SuggestionTargetCategory.entries.firstOrNull {
                        it.name == catName
                    } ?: SuggestionTargetCategory.PERSON
                    add(
                        DreamAlias(
                            id = id,
                            triggers = triggers,
                            targetValue = target,
                            category = category
                        )
                    )
                }
            }
        }.getOrDefault(defaultAliases())

        private fun encodeAliases(items: List<DreamAlias>): String {
            val array = JSONArray()
            items.forEach { alias ->
                array.put(
                    JSONObject().apply {
                        put("id", alias.id)
                        put("triggers", JSONArray(alias.triggers))
                        put("targetValue", alias.targetValue)
                        put("category", alias.category.name)
                    }
                )
            }
            return array.toString()
        }

        private fun parseFeedbackMap(raw: String): Map<String, SuggestionFeedback> = runCatching {
            val root = JSONObject(raw)
            val result = linkedMapOf<String, SuggestionFeedback>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val catName = obj.optString("learnedCategory", "")
                val learnedCategory = SuggestionTargetCategory.entries.firstOrNull { it.name == catName }
                result[key] = SuggestionFeedback(
                    key = key,
                    displayLabel = obj.optString("displayLabel", key),
                    learnedCategory = learnedCategory,
                    acceptCount = obj.optInt("acceptCount", 0),
                    dismissCount = obj.optInt("dismissCount", 0)
                )
            }
            result
        }.getOrDefault(emptyMap())

        private fun encodeFeedbackMap(map: Map<String, SuggestionFeedback>): String {
            val root = JSONObject()
            map.forEach { (key, item) ->
                root.put(
                    key,
                    JSONObject().apply {
                        put("displayLabel", item.displayLabel)
                        put("learnedCategory", item.learnedCategory?.name.orEmpty())
                        put("acceptCount", item.acceptCount)
                        put("dismissCount", item.dismissCount)
                    }
                )
            }
            return root.toString()
        }
    }
}
