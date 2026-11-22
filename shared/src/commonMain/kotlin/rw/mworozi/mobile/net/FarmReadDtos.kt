package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable

// Feed stock and egg production, as GET /me/farms/{farmId}/feed and /eggs return them.

@Serializable
data class FeedInventoryDto(
    val stocks: List<FeedStockDto> = emptyList(),
    val transactions: List<FeedTransactionDto> = emptyList(),
    val since: String? = null,
)

@Serializable
data class FeedStockDto(
    val feedType: String = "",
    val stockKg: Double = 0.0,
    /** Average a day over the 7 days before today. */
    val dailyUseKg: Double = 0.0,
    /** At the daily use. Null when the feed is not in use. */
    val daysLeft: Int? = null,
    /** Under 5 days left. */
    val low: Boolean = false,
)

@Serializable
data class FeedTransactionDto(
    val id: String = "",
    val date: String = "",
    /** DELIVERY or USAGE. */
    val type: String = "",
    val feedType: String = "",
    val party: String? = null,
    val quantityKg: Double = 0.0,
    val stockAfterKg: Double = 0.0,
    val priceRwf: Double? = null,
)

@Serializable
data class EggProductionDto(
    val from: String? = null,
    val to: String? = null,
    val rows: List<EggRowDto> = emptyList(),
    val days: List<EggDayDto> = emptyList(),
    /** Eggs in stock now. */
    val stock: Int = 0,
)

@Serializable
data class EggDayDto(
    val date: String = "",
    val collected: Int = 0,
    val broken: Int = 0,
    val rejected: Int = 0,
    val saleable: Int = 0,
    val sold: Int = 0,
    val losses: Int = 0,
    val opening: Int = 0,
    val closing: Int = 0,
    /** A laying flock's collection is missing for the day. */
    val missing: Boolean = false,
)

@Serializable
data class EggRowDto(
    val date: String = "",
    val batchCode: String? = null,
    val house: Int? = null,
    val houseName: String? = null,
    val collected: Int = 0,
    val broken: Int = 0,
    val rejected: Int = 0,
    val saleable: Int = 0,
    /** Eggs collected per live hen, in %. */
    val layRate: Double? = null,
)
