package com.example.sportsmenxamlhttp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonParserTest {
    @Test
    fun decodesNullAndMissingTeam() {
        val source = """
            {
                "athletes": [
                    {"id": 1, "name": "Игорь", "goals": 14, "team": null},
                    {"id": 2, "name": "Артём", "goals": 9, "extraField": true}
                ],
                "total": 2
            }
        """.trimIndent()

        val athletes = JsonParser.decodeAthletes(source)

        assertEquals(2, athletes.size)
        assertNull(athletes[0].team)
        assertNull(athletes[1].team)
    }

    @Test
    fun exportsAllAthletesWithUpdatedTotalAndExplicitNullTeam() {
        val athletes = listOf(
            Athlete(1, "Игорь", 14, team = Team("Динамо", "Москва")),
            Athlete(2, "Артём", 9)
        )

        val exported = JsonParser.encodeAthletes(athletes)
        val root = Json.parseToJsonElement(exported).jsonObject

        assertTrue(exported.contains("\n    \"athletes\""))
        assertEquals("2", root.getValue("total").jsonPrimitive.content)
        assertEquals("null", root.getValue("athletes").jsonArray[1]
            .jsonObject.getValue("team").jsonPrimitive.content)
        assertEquals(athletes, JsonParser.decodeAthletes(exported))
    }
    @Test
    fun keepsCustomFieldsWhenSavingAnEditAndAddingAnotherAthlete() {
        val edited = """
            {
                "athletes": [{"id": 1, "name": "Игорь", "goals": 14, "number": 10}],
                "total": 99,
                "season": "2026"
            }
        """.trimIndent()

        val saved = JsonParser.normalizeEditedJson(edited, 1)
        val appended = JsonParser.appendAthlete(saved, Athlete(2, "Артём", 9), 2)
        val root = Json.parseToJsonElement(appended).jsonObject

        assertEquals("1", Json.parseToJsonElement(saved).jsonObject.getValue("total").jsonPrimitive.content)
        assertEquals("2", root.getValue("total").jsonPrimitive.content)
        assertEquals("2026", root.getValue("season").jsonPrimitive.content)
        assertEquals("10", root.getValue("athletes").jsonArray[0]
            .jsonObject.getValue("number").jsonPrimitive.content)
        assertEquals(listOf("Игорь", "Артём"), JsonParser.decodeAthletes(appended).map { it.name })
    }
}
