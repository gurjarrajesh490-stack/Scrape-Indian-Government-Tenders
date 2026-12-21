package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class Tender(
    @DocumentId val docId: String = "",
    @get:PropertyName("tender_id") @PropertyName("tender_id") val tenderId: String = "",
    val title: String = "",
    val department: String = "",
    @get:PropertyName("source_portal") @PropertyName("source_portal") val sourcePortal: String = "",
    val city: String = "",
    val state: String = "",
    val category: String = "",
    @get:PropertyName("estimated_value") @PropertyName("estimated_value") val estimatedValue: Double = 0.0,
    @get:PropertyName("emd_amount") @PropertyName("emd_amount") val emdAmount: Double = 0.0,
    @get:PropertyName("closing_date") @PropertyName("closing_date") val closingDate: String = "",
    @get:PropertyName("pdf_url") @PropertyName("pdf_url") val pdfUrl: String = "",
    @ServerTimestamp
    @get:PropertyName("updated_at") @PropertyName("updated_at") val updatedAt: Timestamp? = null
) {
    /** Stable identifier preferring explicit tender_id field, falling back to Firestore doc ID. */
    val effectiveId: String
        get() = tenderId.ifBlank { docId }

    fun toSavedTender(userId: String): SavedTender = SavedTender(
        docId = effectiveId,
        userId = userId,
        tenderId = effectiveId,
        title = title.take(400),
        department = department.take(200),
        sourcePortal = sourcePortal.take(100),
        city = city.lowercase().trim().take(100),
        state = state.lowercase().trim().take(100),
        category = category.take(100),
        estimatedValue = estimatedValue.coerceAtLeast(0.0),
        emdAmount = emdAmount.coerceAtLeast(0.0),
        closingDate = closingDate.take(20),
        pdfUrl = pdfUrl.take(1000)
    )
}

@Keep
@IgnoreExtraProperties
data class SavedTender(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val tenderId: String = "",
    val title: String = "",
    val department: String = "",
    val sourcePortal: String = "",
    val city: String = "",
    val state: String = "",
    val category: String = "",
    val estimatedValue: Double = 0.0,
    val emdAmount: Double = 0.0,
    val closingDate: String = "",
    val pdfUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toTender(): Tender = Tender(
        docId = tenderId.ifBlank { docId },
        tenderId = tenderId.ifBlank { docId },
        title = title,
        department = department,
        sourcePortal = sourcePortal,
        city = city,
        state = state,
        category = category,
        estimatedValue = estimatedValue,
        emdAmount = emdAmount,
        closingDate = closingDate,
        pdfUrl = pdfUrl,
        updatedAt = updatedAt ?: createdAt
    )
}

enum class ClosingWindow(val label: String) {
    ALL_ACTIVE("All Active"),
    TODAY("Today"),
    NEXT_7_DAYS("Next 7 Days")
}

enum class SortOption(val label: String) {
    CLOSING_SOONEST("Closing Soonest"),
    HIGHEST_VALUE("Highest Value"),
    NEWEST_FIRST("Newest First")
}

data class TenderFilters(
    val searchQuery: String = "",
    val selectedState: String = ALL_OPTION,
    val selectedPortal: String = ALL_OPTION,
    val selectedCategory: String = ALL_OPTION,
    val closingWindow: ClosingWindow = ClosingWindow.ALL_ACTIVE,
    val sortOption: SortOption = SortOption.CLOSING_SOONEST,
    val maxValueInr: Double? = null
) {
    val activeFilterCount: Int
        get() = listOf(
            selectedState != ALL_OPTION,
            selectedPortal != ALL_OPTION,
            selectedCategory != ALL_OPTION,
            closingWindow != ClosingWindow.ALL_ACTIVE,
            sortOption != SortOption.CLOSING_SOONEST,
            maxValueInr != null
        ).count { it }

    companion object {
        const val ALL_OPTION = "All"

        val budgetPresets: List<Pair<String, Double?>> = listOf(
            "Any" to null,
            "≤ ₹10L" to 1_000_000.0,
            "≤ ₹25L" to 2_500_000.0,
            "≤ ₹50L" to 5_000_000.0,
            "≤ ₹1 Cr" to 10_000_000.0,
            "≤ ₹5 Cr" to 50_000_000.0,
            "≤ ₹10 Cr" to 100_000_000.0,
            "≤ ₹50 Cr" to 500_000_000.0
        )
    }
}

sealed interface TenderDataSource {
    data object FirestoreLive : TenderDataSource
    data object DeviceLive : TenderDataSource
    data object FallbackSample : TenderDataSource

    val isLive: Boolean
        get() = this is FirestoreLive || this is DeviceLive
}
