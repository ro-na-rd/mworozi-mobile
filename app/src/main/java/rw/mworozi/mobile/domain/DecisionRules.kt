package rw.mworozi.mobile.domain

/** Rules for reviewing registrations on the phone. They match the API's checks, so a bad note is caught before it is saved. */
object DecisionRules {

    const val MIN_NOTE = 3
    const val MAX_NOTE = 500

    /** The problem with a rejection note, or null when it is fine. The farmer reads this note. */
    fun noteProblem(note: String): String? {
        val text = note.trim()
        return when {
            text.length < MIN_NOTE -> "Say why, so the farmer knows (at least $MIN_NOTE characters)."
            text.length > MAX_NOTE -> "Keep the note under $MAX_NOTE characters."
            else -> null
        }
    }

    /**
     * Whether a registration matches what was typed: part of the name, the phone number, or the reference
     * (REG-000123, or just 123). Works offline, on the list already on the phone.
     */
    fun matches(query: String, reference: String, name: String, phone: String?): Boolean {
        val text = query.trim()
        if (text.isEmpty()) return true
        val digits = text.filter { it.isDigit() }
        val phoneMatch = phone != null && digits.length >= 3 && phone.filter { it.isDigit() }.contains(digits)
        val numberMatch = reference.removePrefix("REG-").trimStart('0').let { number ->
            text.removePrefix("REG-").removePrefix("reg-").trimStart('0') == number && text.any { it.isDigit() }
        }
        return name.contains(text, ignoreCase = true) || reference.contains(text, ignoreCase = true) || phoneMatch || numberMatch
    }
}
