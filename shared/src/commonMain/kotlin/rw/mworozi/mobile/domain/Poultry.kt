package rw.mworozi.mobile.domain

// Mirrors mworozi-frontend: features/farmer/components/poultry/production.ts and hooks/use-farms.ts.

/** Chicks kept for eggs, or for eggs and meat: they are recorded by flock. */
private val FLOCK_PRODUCTIONS = setOf("layer", "dual", "indigenous")

/** Birds raised for meat are recorded by batch, from placement to sale. */
private val BATCH_PRODUCTIONS = setOf("broiler", "turkey", "duck")

fun isPoultry(production: String?): Boolean = production != null && (production in FLOCK_PRODUCTIONS || production in BATCH_PRODUCTIONS)

/** Egg records (eggs, temperature) are kept by flock, so only flock farms have them. */
fun keepsFlocks(production: String?): Boolean = production != null && production in FLOCK_PRODUCTIONS

/** Eggs come from flocks old enough to lay (16 weeks, as on the web). */
const val EGG_RECORDS_FROM_DAY = 16 * 7

/** Times of day the temperature record asks for (same list as the web). */
val TIMES_OF_DAY = listOf("Morning", "Afternoon", "Evening", "Night")

/** Causes of death the mortality record offers (same list as the web). */
val MORTALITY_CAUSES = listOf(
    "Weak chicks",
    "Heat stress",
    "Cold / chilling",
    "Crushing / piling",
    "Suspected disease (not confirmed)",
    "Predators",
    "Unknown",
)

/** The usual feed for a batch's age, as the web suggests it. */
fun suggestedFeed(layer: Boolean, ageDays: Int?): String {
    if (layer) {
        return when {
            ageDays == null -> "Layer mash"
            ageDays < 56 -> "Chick mash"
            ageDays < 16 * 7 -> "Grower mash"
            ageDays < 18 * 7 -> "Pre-layer mash"
            else -> "Layer mash"
        }
    }
    return when {
        ageDays == null -> "Broiler starter"
        ageDays < 14 -> "Broiler starter"
        ageDays < 28 -> "Broiler grower"
        else -> "Broiler finisher"
    }
}
