package com.messmate.ai.domain

object MessCalculator {
    fun weightedMeals(records: List<AttendanceRecord>, memberId: String): Double =
        Money.round(records.asSequence()
            .filter { it.memberId == memberId && it.status == AttendanceStatus.PRESENT }
            .sumOf { it.meal.weight })

    fun totalMarket(items: List<MarketEntry>): Double = Money.round(items.sumOf { it.total })

    fun totalWeightedMeals(records: List<AttendanceRecord>): Double = Money.round(
        records.asSequence().filter { it.status == AttendanceStatus.PRESENT }.sumOf { it.meal.weight }
    )

    fun mealRate(records: List<AttendanceRecord>, items: List<MarketEntry>): Double {
        val meals = totalWeightedMeals(records)
        return if (meals <= 0.0) 0.0 else totalMarket(items) / meals
    }

    fun share(expense: OtherExpense, memberId: String, activeMemberIds: List<String>): Double = when (expense.mode) {
        SharingMode.EQUAL -> {
            val ordered = activeMemberIds.distinct()
            val index = ordered.indexOf(memberId)
            if (index < 0 || ordered.isEmpty()) 0.0 else {
                val totalCents = java.math.BigDecimal.valueOf(expense.amount)
                    .movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
                val baseCents = totalCents / ordered.size
                val remainderCents = totalCents % ordered.size
                val memberCents = if (index == ordered.lastIndex) baseCents + remainderCents else baseCents
                memberCents / 100.0
            }
        }
        SharingMode.CUSTOM, SharingMode.INDIVIDUAL -> Money.round(expense.shares[memberId] ?: 0.0)
    }

    /**
     * Allocates every market penny across active members in proportion to their weighted meals.
     * Largest-remainder allocation prevents per-member currency rounding from creating or losing
     * money when all statements are added together.
     */
    fun allocatedMealCosts(
        monthId: String,
        attendance: List<AttendanceRecord>,
        market: List<MarketEntry>,
        activeMembers: List<Member>
    ): Map<String, Double> {
        val monthAttendance = attendance.filter { it.monthId == monthId }
        val monthMarket = market.filter { it.monthId == monthId }
        val totalMeals = totalWeightedMeals(monthAttendance)
        val cents = java.math.BigDecimal.valueOf(totalMarket(monthMarket))
            .movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
        val ordered = activeMembers.filter { it.active }.distinctBy { it.id }.sortedBy { it.order }
        val zeroes = ordered.associate { it.id to 0.0 }.toMutableMap()
        if (totalMeals <= 0.0 || cents <= 0L || ordered.isEmpty()) return zeroes

        data class FractionalShare(val id: String, val baseCents: Long, val remainder: java.math.BigDecimal, val order: Int)
        val total = java.math.BigDecimal.valueOf(totalMeals)
        val allocations = ordered.mapNotNull { member ->
            val weight = java.math.BigDecimal.valueOf(weightedMeals(monthAttendance, member.id))
            if (weight.signum() <= 0) return@mapNotNull null
            val exact = java.math.BigDecimal.valueOf(cents).multiply(weight)
                .divide(total, 16, java.math.RoundingMode.DOWN)
            val base = exact.setScale(0, java.math.RoundingMode.DOWN).longValueExact()
            FractionalShare(member.id, base, exact.subtract(java.math.BigDecimal.valueOf(base)), member.order)
        }
        val baseTotal = allocations.sumOf { it.baseCents }
        var remainderCents = cents - baseTotal
        val remainderRecipients = allocations.sortedWith(
            compareByDescending<FractionalShare> { it.remainder }.thenBy { it.order }
        )
        val extraCents = mutableSetOf<String>()
        for (share in remainderRecipients) {
            if (remainderCents <= 0L) break
            extraCents += share.id
            remainderCents--
        }
        allocations.forEach { share ->
            zeroes[share.id] = (share.baseCents + if (share.id in extraCents) 1L else 0L) / 100.0
        }
        return zeroes
    }

    fun statement(
        member: Member,
        monthId: String,
        attendance: List<AttendanceRecord>,
        market: List<MarketEntry>,
        otherExpenses: List<OtherExpense>,
        payments: List<Payment>,
        activeMembers: List<Member>,
        gasPerPerson: Double
    ): BillStatement {
        val monthAttendance = attendance.filter { it.monthId == monthId }
        val monthMarket = market.filter { it.monthId == monthId }
        val monthOther = otherExpenses.filter { it.monthId == monthId }
        val monthPayments = payments.filter { it.monthId == monthId }
        val meals = weightedMeals(monthAttendance, member.id)
        val rate = mealRate(monthAttendance, monthMarket)
        val mealCost = allocatedMealCosts(monthId, monthAttendance, monthMarket, activeMembers)[member.id] ?: 0.0
        val memberIds = activeMembers.filter { it.active }.sortedBy { it.order }.map { it.id }
        val otherShare = Money.round(monthOther.sumOf { share(it, member.id, memberIds) })
        val memberRent = member.rentFor(monthId)
        val monthGas = Money.round(gasPerPerson)
        val totalCost = Money.round(mealCost + monthGas + memberRent + otherShare)
        val cashPayments = Money.round(monthPayments.filter { it.memberId == member.id }.sumOf { it.amount })
        val marketCredit = if (totalWeightedMeals(monthAttendance) > 0.0) {
            Money.round(monthMarket.filter { it.paidBy == member.id }.sumOf { it.total })
        } else 0.0
        val otherCredit = Money.round(monthOther.filter { it.paidBy == member.id }.sumOf { it.amount })
        val net = Money.round(totalCost - cashPayments - marketCredit - otherCredit)
        return BillStatement(member.id, monthId, meals, rate, mealCost, monthGas, memberRent,
            otherShare, totalCost, cashPayments, marketCredit, otherCredit, net)
    }

    fun monthStatements(
        members: List<Member>, monthId: String, attendance: List<AttendanceRecord>, market: List<MarketEntry>,
        other: List<OtherExpense>, payments: List<Payment>, gas: Double
    ): List<BillStatement> = members.filter { it.active }.sortedBy { it.order }.map {
        statement(it, monthId, attendance, market, other, payments, members, gas)
    }

}
