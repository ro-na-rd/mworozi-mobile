package rw.mworozi.mobile.ui

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * The one-line summary of a farm's answers, as each card in the design shows it, e.g.
 * "Broiler: 1,500 birds in 2 houses" (poultry), "Breeding: 24 pigs · Middle · room for 60 pigs · Enclosed" (piggery),
 * "Modern: 50 hives, 42 in use · Traditional: 6 hives" (apiary). Null when nothing has been answered yet.
 */
fun farmSummary(category: String?, answers: Map<String, JsonElement>): String? = when (category) {
    "poultry" -> poultrySummary(answers)
    "piggery" -> piggerySummary(answers)
    "apiculture" -> apiarySummary(answers)
    else -> null
}

/** Occupancy under the piggery numbers: pigs now ÷ maximum capacity, as a whole percentage. Null until both are given. */
fun pigOccupancy(answers: Map<String, JsonElement>): Int? {
    val now = (number(answers, "breederNow") ?: 0L) + (number(answers, "meatNow") ?: 0L)
    val capacity = number(answers, "capacity") ?: return null
    if (capacity <= 0L || (number(answers, "breederNow") == null && number(answers, "meatNow") == null)) return null
    return ((now * 100) / capacity).toInt()
}

private fun poultrySummary(answers: Map<String, JsonElement>): String? {
    val lines = list(answers, "productions").mapNotNull { production ->
        val birds = number(answers, production + "Now")
        val houses = number(answers, production + "Houses")
        if (birds == null && houses == null) {
            null
        } else {
            "${poultryLabel(production)}: ${count(birds)} birds in ${count(houses)} ${if (houses == 1L) "house" else "houses"}"
        }
    }
    return lines.joinToString(" · ").ifBlank { null }
}

private fun piggerySummary(answers: Map<String, JsonElement>): String? {
    val productions = list(answers, "productions").mapNotNull { production ->
        val pigs = number(answers, if (production == "breeder") "breederNow" else "meatNow") ?: return@mapNotNull null
        "${if (production == "breeder") "Breeding" else "Fattening"}: ${count(pigs)} pigs"
    }
    if (productions.isEmpty()) return null
    val parts = mutableListOf(productions.joinToString(" · "))
    text(answers, "farmerType")?.let { parts += it.replaceFirstChar { c -> c.uppercase() } }
    number(answers, "capacity")?.let { parts += "room for ${count(it)} pigs" }
    list(answers, "housing").takeIf { it.isNotEmpty() }?.let { housing ->
        parts += housing.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }
    }
    return parts.joinToString(" · ")
}

private fun apiarySummary(answers: Map<String, JsonElement>): String? {
    val parts = mutableListOf<String>()
    if ("modern" in list(answers, "hives")) {
        val onSite = number(answers, "modernHives")
        val inUse = number(answers, "now")
        if (onSite != null || inUse != null) parts += "Modern: ${count(onSite)} hives, ${count(inUse)} in use"
    }
    if ("traditional" in list(answers, "hives")) {
        number(answers, "traditionalHives")?.let { parts += "Traditional: ${count(it)} hives" }
    }
    return parts.joinToString(" · ").ifBlank { null }
}

private fun poultryLabel(production: String): String = when (production) {
    "layer" -> "Layer"
    "broiler" -> "Broiler"
    "dual" -> "Dual-purpose"
    "indigenous" -> "Indigenous"
    "turkey" -> "Turkey"
    "duck" -> "Duck"
    else -> production.replaceFirstChar { it.uppercase() }
}

/** A whole number, with commas between thousands; spaces and commas typed in are ignored. */
private fun number(answers: Map<String, JsonElement>, key: String): Long? =
    (answers[key] as? JsonPrimitive)?.content?.replace(Regex("[\\s,]"), "")?.toLongOrNull()

private fun count(value: Long?): String = value?.let { "%,d".format(it) } ?: "—"

private fun text(answers: Map<String, JsonElement>, key: String): String? =
    (answers[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

private fun list(answers: Map<String, JsonElement>, key: String): List<String> =
    (answers[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
