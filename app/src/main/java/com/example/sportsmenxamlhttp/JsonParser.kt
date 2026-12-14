
package com.example.sportsmenxamlhttp

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

object JsonParser {
    private val jsonFormat = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun decodeAthletes(jsonText: String): MutableList<Athlete> =
        jsonFormat.decodeFromString<AthleteResponse>(jsonText).athletes.toMutableList()

    fun encodeAthletes(list: List<Athlete>): String =
        jsonFormat.encodeToString(AthleteResponse(athletes = list, total = list.size))

    fun normalizeEditedJson(source: String, total: Int): String {
        val root = jsonFormat.parseToJsonElement(source).jsonObject
        return jsonFormat.encodeToString(JsonObject(root + ("total" to JsonPrimitive(total))))
    }

    fun appendAthlete(source: String, athlete: Athlete, total: Int): String {
        val root = jsonFormat.parseToJsonElement(source).jsonObject
        val athletes = root.getValue("athletes").jsonArray
        val updated = JsonArray(athletes + jsonFormat.encodeToJsonElement(Athlete.serializer(), athlete))
        return jsonFormat.encodeToString(
            JsonObject(root + ("athletes" to updated) + ("total" to JsonPrimitive(total)))
        )
    }
}
