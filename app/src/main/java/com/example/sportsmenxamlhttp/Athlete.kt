package com.example.sportsmenxamlhttp

import kotlinx.serialization.Serializable

@Serializable
data class Team(val title: String, val city: String)

@Serializable
data class Athlete(
    val id: Int,
    val name: String,
    val goals: Int,
    val captain: Boolean = false,
    val team: Team? = null,
    val positions: List<String> = emptyList()
)

@Serializable
data class AthleteResponse(val athletes: List<Athlete>, val total: Int)