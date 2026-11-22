package rw.mworozi.mobile.domain
import rw.mworozi.mobile.i18n.t

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * The daily records a poultry farmer enters from the phone. Codes are the API's record types.
 * [wholeQuantity]: the quantity is counted in whole birds or eggs. [layersOnly]: only flock farms keep it.
 */
enum class RecordKind(
    val code: String,
    val label: String,
    val quantityLabel: String,
    val wholeQuantity: Boolean,
    val layersOnly: Boolean,
) {
    MORTALITY("MORTALITY", "Deaths", t("Birds that died"), wholeQuantity = true, layersOnly = false),
    FEED("FEED", "Feed", t("Feed given (kg)"), wholeQuantity = false, layersOnly = false),
    WATER("WATER", "Water", t("Water given (litres)"), wholeQuantity = false, layersOnly = false),
    WEIGHT("WEIGHT", t("Average weight"), t("Average weight (kg)"), wholeQuantity = false, layersOnly = false),
    EGGS("EGGS", "Eggs", t("Eggs collected"), wholeQuantity = true, layersOnly = true),
    TEMPERATURE("TEMPERATURE", "Temperature", t("Temperature (°C)"), wholeQuantity = false, layersOnly = true),
    ;

    companion object {
        fun fromCode(code: String): RecordKind? = entries.firstOrNull { it.code == code }
    }
}

object RecordRules {

    const val NOTE_MAX = 500

    private val isoDate = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /**
     * Problems with a record the person is about to save. Empty when it can be saved.
     * [details] holds the extra fields of some kinds by name (see [detailsJson]).
     */
    fun problems(
        kind: RecordKind?,
        recordedOn: String,
        quantity: String,
        note: String,
        details: Map<String, String> = emptyMap(),
    ): List<String> {
        val problems = mutableListOf<String>()
        if (kind == null) return listOf(t("Choose what to record."))

        if (!isoDate.matches(recordedOn) || !isRealDate(recordedOn)) {
            problems += t("Enter the date as YYYY-MM-DD, for example 2026-11-20.")
        } else if (LocalDate.parse(recordedOn).isAfter(LocalDate.now())) {
            problems += t("The date cannot be in the future.")
        }

        val value = quantity.trim().replace(",", "").toDoubleOrNull()
        if (value == null || value.isNaN() || value.isInfinite() || value < 0) {
            problems += "Enter a number, zero or more, for ${kind.quantityLabel.lowercase()}."
        } else if (kind.wholeQuantity && value % 1.0 != 0.0) {
            problems += "Enter a whole number for ${kind.quantityLabel.lowercase()}."
        }

        if (note.length > NOTE_MAX) problems += "The note must be $NOTE_MAX characters or fewer."

        when (kind) {
            RecordKind.FEED -> if (details["feedType"].isNullOrBlank()) problems += t("Choose the feed type.")
            RecordKind.WEIGHT -> if ((whole(details["chicksWeighed"]) ?: 0L) <= 0L) {
                problems += t("Enter how many chicks were weighed (a whole number, more than zero).")
            }
            RecordKind.EGGS -> if (details["broken"].orEmpty().isNotBlank() && whole(details["broken"]) == null ||
                details["rejected"].orEmpty().isNotBlank() && whole(details["rejected"]) == null
            ) {
                problems += t("Enter whole numbers for broken and rejected eggs, or leave them empty.")
            }
            RecordKind.TEMPERATURE -> if (details["humidity"].orEmpty().isNotBlank() && details["humidity"]?.trim()?.toDoubleOrNull() == null) {
                problems += t("Enter the humidity as a number, or leave it empty.")
            }
            else -> Unit
        }
        return problems
    }

    /** The `details` object the API expects for each kind (the same fields the web sends). Empty values are left out. */
    fun detailsJson(kind: RecordKind, details: Map<String, String>): JsonObject = buildJsonObject {
        fun text(key: String) = details[key]?.trim()?.takeIf { it.isNotEmpty() }?.let { put(key, it) }
        fun count(key: String) = whole(details[key])?.let { put(key, it) }
        when (kind) {
            RecordKind.MORTALITY -> text("cause")
            RecordKind.FEED -> text("feedType")
            RecordKind.WATER -> Unit
            RecordKind.WEIGHT -> count("chicksWeighed")
            RecordKind.EGGS -> {
                count("broken")
                count("rejected")
            }
            RecordKind.TEMPERATURE -> {
                text("timeOfDay")
                details["humidity"]?.trim()?.toDoubleOrNull()?.let { put("humidity", it) }
            }
        }
    }

    /** Short line for the list, e.g. "Deaths: 3". */
    fun summary(kind: RecordKind, quantity: Double): String {
        val shown = if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()
        return "${kind.label}: $shown"
    }

    private fun whole(text: String?): Long? = text?.trim()?.replace(",", "")?.takeIf { it.isNotEmpty() }?.toLongOrNull()

    private fun isRealDate(text: String): Boolean = try {
        LocalDate.parse(text)
        true
    } catch (e: DateTimeParseException) {
        false
    }
}
