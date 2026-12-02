package com.messmate.ai.domain

import java.time.YearMonth
import java.util.UUID

const val DEFAULT_MESS_ID = "messmate-main"
const val DEFAULT_GAS_CHARGE = 500.0

val FIXED_MEMBERS = listOf(
    Member("shaheen", "শাহীন", order = 1),
    Member("imran", "ইমরান", order = 2),
    Member("osman", "ওসমান", order = 3),
    Member("sajib", "সজিব", order = 4),
    Member("sadik", "সাদিক", order = 5),
    Member("imon", "ইমন", order = 6),
    Member("shiam", "সিয়াম", order = 7),
    Member("mubin", "মুবিন", order = 8)
)

enum class UserRole { ADMIN, MEMBER }
enum class AttendanceStatus { PRESENT, ABSENT, NOT_RECORDED }
enum class MealType(val weight: Double, val label: String) {
    BREAKFAST(0.5, "Breakfast"), LUNCH(1.0, "Lunch"), DINNER(0.5, "Dinner")
}
enum class SharingMode { EQUAL, CUSTOM, INDIVIDUAL }
enum class RequestStatus { PENDING, APPROVED, REJECTED }
enum class RequestType { CANCEL_MEAL }
enum class MessageType { TEXT, MEAL_REQUEST }

data class Member(
    val id: String = "",
    val name: String = "",
    val rent: Double = 0.0,
    val rentByMonth: Map<String, Double> = emptyMap(),
    val phone: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val uid: String = "",
    val active: Boolean = true,
    val order: Int = 0
)

fun Member.rentFor(monthId: String): Double = Money.round(rentByMonth[monthId] ?: rent)
fun MessConfig.gasFor(monthId: String): Double = Money.round(gasByMonth[monthId] ?: gasPerPerson)

data class UserProfile(
    val uid: String = "",
    val memberId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val completed: Boolean = false
)

data class MessConfig(
    val messId: String = DEFAULT_MESS_ID,
    val currentMonthId: String = YearMonth.now().toString(),
    val currentAdminUid: String = "",
    val currentAdminMemberId: String = "",
    val nextAdminUid: String = "",
    val nextAdminMemberId: String = "",
    val nextAdminEffectiveMonth: String = "",
    val adminReminderForMonth: String = "",
    val gasPerPerson: Double = DEFAULT_GAS_CHARGE,
    val gasByMonth: Map<String, Double> = emptyMap(),
    val initialized: Boolean = false
)

data class AttendanceRecord(
    val id: String = UUID.randomUUID().toString(),
    val monthId: String = YearMonth.now().toString(),
    val date: String = "",
    val memberId: String = "",
    val meal: MealType = MealType.LUNCH,
    val status: AttendanceStatus = AttendanceStatus.NOT_RECORDED,
    val updatedAt: Long = System.currentTimeMillis()
)

data class MarketEntry(
    val id: String = UUID.randomUUID().toString(),
    val monthId: String = YearMonth.now().toString(),
    val date: String = "",
    val item: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val unitPrice: Double = 0.0,
    val paidBy: String = "",
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val total: Double get() = Money.round(quantity * unitPrice)
}

data class OtherExpense(
    val id: String = UUID.randomUUID().toString(),
    val monthId: String = YearMonth.now().toString(),
    val title: String = "",
    val amount: Double = 0.0,
    val mode: SharingMode = SharingMode.EQUAL,
    val shares: Map<String, Double> = emptyMap(),
    val paidBy: String = "",
    val date: String = "",
    val note: String = ""
)

data class Payment(
    val id: String = UUID.randomUUID().toString(),
    val monthId: String = YearMonth.now().toString(),
    val memberId: String = "",
    val amount: Double = 0.0,
    val date: String = "",
    val method: String = "Cash",
    val note: String = ""
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val memberId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val body: String = "",
    val type: MessageType = MessageType.TEXT,
    val createdAt: Long = System.currentTimeMillis(),
    val readBy: List<String> = emptyList(),
    val requestId: String = ""
)

data class MealRequest(
    val id: String = UUID.randomUUID().toString(),
    val memberId: String = "",
    val requesterUid: String = "",
    val date: String = "",
    val meal: MealType = MealType.LUNCH,
    val reason: String = "",
    val status: RequestStatus = RequestStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedBy: String = "",
    val reviewedAt: Long = 0L
)

data class MonthRecord(
    val id: String = YearMonth.now().toString(),
    val closed: Boolean = false,
    val closedAt: Long = 0L,
    val closedBy: String = "",
    val reopenedAt: Long = 0L,
    val reopenReason: String = ""
)

data class MonthEvent(
    val id: String = UUID.randomUUID().toString(),
    val monthId: String = "",
    val type: String = "CLOSED",
    val reason: String = "",
    val actorUid: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class AdminHistory(
    val id: String = UUID.randomUUID().toString(),
    val fromUid: String = "",
    val fromMemberId: String = "",
    val toUid: String = "",
    val toMemberId: String = "",
    val effectiveMonth: String = "",
    val changedAt: Long = System.currentTimeMillis()
)

data class BillStatement(
    val memberId: String = "",
    val monthId: String = "",
    val weightedMeals: Double = 0.0,
    val mealRate: Double = 0.0,
    val mealCost: Double = 0.0,
    val gas: Double = 0.0,
    val rent: Double = 0.0,
    val otherShare: Double = 0.0,
    val totalCost: Double = 0.0,
    val cashPayments: Double = 0.0,
    val marketPaidCredit: Double = 0.0,
    val otherPaidCredit: Double = 0.0,
    val netPayable: Double = 0.0
)

object Quantity {
    fun parse(value: String): Double? {
        val bengaliDigits = "০১২৩৪৫৬৭৮৯"
        val normalized = value.trim().map { ch ->
            val index = bengaliDigits.indexOf(ch)
            if (index >= 0) ('0'.code + index).toChar() else ch
        }.joinToString("").replace(",", "").replace("٬", "").trim()
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { kotlin.math.round(it * 10_000.0) / 10_000.0 }
    }
}

object Money {
    fun round(value: Double): Double {
        require(value.isFinite()) { "Amount must be a finite number" }
        return java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()
    }
    fun parse(value: String): Double? {
        val bengaliDigits = "০১২৩৪৫৬৭৮৯"
        val normalized = value.trim().map { ch ->
            val index = bengaliDigits.indexOf(ch)
            if (index >= 0) ('0'.code + index).toChar() else ch
        }.joinToString("").replace(",", "").replace("٬", "").replace("৳", "").replace("টাকা", "").trim()
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let(::round)
    }
    fun format(value: Double): String = "৳" + String.format(java.util.Locale.US, "%,.2f", round(value))
}
