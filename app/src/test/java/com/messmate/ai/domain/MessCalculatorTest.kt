package com.messmate.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessCalculatorTest {
    private val date = "2026-12-01"
    private val month = "2026-12"

    @Test fun fixedMemberRosterHasExpectedOrder() {
        assertEquals(8, FIXED_MEMBERS.size)
        assertEquals(listOf("শাহীন", "ইমরান", "ওসমান", "সজিব", "সাদিক", "ইমন", "সিয়াম", "মুবিন"),
            FIXED_MEMBERS.sortedBy { it.order }.map { it.name })
    }

    @Test fun mealWeightsAreHalfOneHalf() {
        assertEquals(0.5, MealType.BREAKFAST.weight, 0.0001)
        assertEquals(1.0, MealType.LUNCH.weight, 0.0001)
        assertEquals(0.5, MealType.DINNER.weight, 0.0001)
        assertEquals(2.0, MealType.entries.sumOf { it.weight }, 0.0001)
    }

    @Test fun onlyPresentAttendanceContributesToMeals() {
        val records = listOf(
            AttendanceRecord("a-b", month, date, "a", MealType.BREAKFAST, AttendanceStatus.PRESENT),
            AttendanceRecord("a-l", month, date, "a", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("a-d", month, date, "a", MealType.DINNER, AttendanceStatus.ABSENT),
            AttendanceRecord("b-l", month, date, "b", MealType.LUNCH, AttendanceStatus.NOT_RECORDED)
        )
        assertEquals(1.5, MessCalculator.weightedMeals(records, "a"), 0.0001)
        assertEquals(0.0, MessCalculator.weightedMeals(records, "b"), 0.0001)
        assertNotEqualsStatus(records[2].status, records[3].status)
    }

    @Test fun mealRateIsMarketTotalDividedByPresentWeightedMeals() {
        val records = listOf(
            AttendanceRecord("1", month, date, "a", MealType.BREAKFAST, AttendanceStatus.PRESENT),
            AttendanceRecord("2", month, date, "a", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("3", month, date, "b", MealType.DINNER, AttendanceStatus.ABSENT),
            AttendanceRecord("4", month, date, "b", MealType.LUNCH, AttendanceStatus.NOT_RECORDED)
        )
        val market = listOf(MarketEntry("m1", month, date, "Rice", 2.0, "kg", 60.0, "a"))
        assertEquals(120.0, MessCalculator.totalMarket(market), 0.0001)
        assertEquals(80.0, MessCalculator.mealRate(records, market), 0.0001)
    }

    @Test fun zeroRecordedMealsNeverDividesByZero() {
        val records = listOf(AttendanceRecord("1", month, date, "a", MealType.LUNCH, AttendanceStatus.NOT_RECORDED))
        val market = listOf(MarketEntry("m1", month, date, "Rice", 1.0, "kg", 100.0, "a"))
        assertEquals(0.0, MessCalculator.mealRate(records, market), 0.0001)
    }

    @Test fun marketItemsRemainIndividuallyCalculated() {
        val items = listOf(
            MarketEntry("m1", month, date, "Egg", 12.0, "pcs", 12.0, "a"),
            MarketEntry("m2", month, date, "Milk", 1.5, "litre", 90.0, "b")
        )
        assertEquals(144.0, items[0].total, 0.0001)
        assertEquals(135.0, items[1].total, 0.0001)
        assertEquals(279.0, MessCalculator.totalMarket(items), 0.0001)
    }

    @Test fun equalSharingDistributesRoundingRemainderExactly() {
        val members = listOf("a", "b", "c")
        val expense = OtherExpense("e", month, "Water", 10.0, SharingMode.EQUAL)
        val shares = members.map { MessCalculator.share(expense, it, members) }
        assertEquals(10.0, shares.sum(), 0.0001)
        assertEquals(3.33, shares[0], 0.0001)
        assertEquals(3.33, shares[1], 0.0001)
        assertEquals(3.34, shares[2], 0.0001)
    }

    @Test fun customAndIndividualSharingUseMemberSpecificAmounts() {
        val members = listOf("a", "b")
        val custom = OtherExpense("c", month, "Electricity", 100.0, SharingMode.CUSTOM, mapOf("a" to 70.0, "b" to 30.0))
        val individual = OtherExpense("i", month, "Personal item", 25.0, SharingMode.INDIVIDUAL, mapOf("a" to 25.0))
        assertEquals(70.0, MessCalculator.share(custom, "a", members), 0.0001)
        assertEquals(30.0, MessCalculator.share(custom, "b", members), 0.0001)
        assertEquals(25.0, MessCalculator.share(individual, "a", members), 0.0001)
        assertEquals(0.0, MessCalculator.share(individual, "b", members), 0.0001)
    }

    @Test fun statementAccountsForMarketCreditExpenseCreditAndCashPaymentOnce() {
        val members = listOf(
            Member("a", "A", rent = 1000.0),
            Member("b", "B", rent = 900.0)
        )
        val attendance = listOf(
            AttendanceRecord("a1", month, date, "a", MealType.BREAKFAST, AttendanceStatus.PRESENT),
            AttendanceRecord("a2", month, date, "a", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("b1", month, date, "b", MealType.DINNER, AttendanceStatus.PRESENT)
        )
        val market = listOf(MarketEntry("m1", month, date, "Food", 4.0, "unit", 50.0, "a"))
        val other = listOf(OtherExpense("o1", month, "Water", 100.0, SharingMode.EQUAL, paidBy = "a", date = date))
        val payments = listOf(Payment("p1", month, "a", 20.0, date))
        val a = MessCalculator.statement(members[0], month, attendance, market, other, payments, members, 500.0)
        val b = MessCalculator.statement(members[1], month, attendance, market, other, payments, members, 500.0)
        assertEquals(1.5, a.weightedMeals, 0.0001)
        assertEquals(0.5, b.weightedMeals, 0.0001)
        assertEquals(100.0, a.mealRate, 0.0001)
        assertEquals(150.0, a.mealCost, 0.0001)
        assertEquals(50.0, b.mealCost, 0.0001)
        assertEquals(200.0, a.marketPaidCredit, 0.0001)
        assertEquals(100.0, a.otherPaidCredit, 0.0001)
        assertEquals(20.0, a.cashPayments, 0.0001)
        assertEquals(1380.0, a.netPayable, 0.0001)
        assertEquals(1500.0, b.netPayable, 0.0001)
    }


    @Test fun mealRateKeepsPrecisionInsteadOfRoundingBeforeBilling() {
        val records = listOf(
            AttendanceRecord("a", month, date, "a", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("b", month, date, "b", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("c", month, date, "c", MealType.LUNCH, AttendanceStatus.PRESENT)
        )
        val market = listOf(MarketEntry("m", month, date, "Food", 1.0, "lot", 1.0, "a"))
        val rate = MessCalculator.mealRate(records, market)
        assertEquals(1.0 / 3.0, rate, 0.0000001)
        assertTrue(rate > 0.33 && rate < 0.34)
    }

    @Test fun moneyUsesHalfUpCurrencyRounding() {
        assertEquals(1.01, Money.round(1.005), 0.0001)
        assertEquals(2.68, Money.round(2.675), 0.0001)
    }

    @Test fun monthlyStatementsKeepCreditsSeparateAndTotalTheirLedger() {
        val members = listOf(Member("a", "A"), Member("b", "B"))
        val attendance = listOf(
            AttendanceRecord("a1", month, date, "a", MealType.LUNCH, AttendanceStatus.PRESENT),
            AttendanceRecord("b1", month, date, "b", MealType.LUNCH, AttendanceStatus.PRESENT)
        )
        val market = listOf(MarketEntry("m1", month, date, "Food", 1.0, "lot", 100.0, "a"))
        val other = listOf(OtherExpense("o1", month, "Water", 30.0, SharingMode.EQUAL, paidBy = "b", date = date))
        val statements = MessCalculator.monthStatements(members, month, attendance, market, other, emptyList(), 0.0)
        assertEquals(50.0, statements[0].mealCost, 0.0001)
        assertEquals(15.0, statements[0].otherShare, 0.0001)
        assertEquals(100.0, statements[0].marketPaidCredit, 0.0001)
        assertEquals(30.0, statements[1].otherPaidCredit, 0.0001)
        assertEquals(-35.0, statements[0].netPayable, 0.0001)
        assertEquals(35.0, statements[1].netPayable, 0.0001)
        assertEquals(0.0, statements.sumOf { it.netPayable }, 0.0001)
    }

    @Test fun historicalRentAndGasCanBeMonthSpecific() {
        val member = Member("a", "A", rent = 1200.0, rentByMonth = mapOf("2026-11" to 1000.0, "2026-12" to 1200.0))
        val gas = MessConfig(gasPerPerson = 500.0, gasByMonth = mapOf("2026-11" to 450.0, "2026-12" to 500.0))
        assertEquals(1000.0, member.rentFor("2026-11"), 0.0001)
        assertEquals(1200.0, member.rentFor("2026-12"), 0.0001)
        assertEquals(450.0, gas.gasFor("2026-11"), 0.0001)
        assertEquals(500.0, gas.gasFor("2026-12"), 0.0001)
    }

    @Test fun zeroMealMonthDoesNotGiveMarketPayerAnUnallocatedCredit() {
        val member = Member("a", "A", rent = 1000.0)
        val market = listOf(MarketEntry("m1", month, date, "Rice", 2.0, "kg", 100.0, "a"))
        val statement = MessCalculator.statement(member, month, emptyList(), market, emptyList(), emptyList(), listOf(member), 500.0)
        assertEquals(0.0, statement.mealRate, 0.0001)
        assertEquals(0.0, statement.marketPaidCredit, 0.0001)
    }

    @Test fun bengaliNumbersAreAcceptedForMoneyAndQuantity() {
        assertEquals(500.0, Money.parse("৳ ৫০০ টাকা")!!, 0.0001)
        assertEquals(0.125, Quantity.parse("০.১২৫")!!, 0.0001)
    }

    @Test fun marketCostPennyRemainderIsAllocatedWithoutCreatingOrLosingMoney() {
        val members = listOf(Member("a", "A", order = 1), Member("b", "B", order = 2), Member("c", "C", order = 3))
        val attendance = members.map { member ->
            AttendanceRecord(member.id, month, date, member.id, MealType.LUNCH, AttendanceStatus.PRESENT)
        }
        val market = listOf(MarketEntry("m", month, date, "Food", 1.0, "lot", 0.01, "a"))
        val allocation = MessCalculator.allocatedMealCosts(month, attendance, market, members)
        assertEquals(0.01, allocation.values.sum(), 0.0001)
        assertEquals(0.01, allocation["a"]!!, 0.0001)
        assertEquals(0.0, allocation["b"]!!, 0.0001)
        assertEquals(0.0, allocation["c"]!!, 0.0001)
    }

    @Test fun marketCostRoundingUsesLargestRemainderForAllMembers() {
        val members = (1..8).map { Member("m$it", "M$it", order = it) }
        val attendance = members.map { member ->
            AttendanceRecord(member.id, month, date, member.id, MealType.LUNCH, AttendanceStatus.PRESENT)
        }
        val market = listOf(MarketEntry("m", month, date, "Food", 1.0, "lot", 1.00, "m1"))
        val allocation = MessCalculator.allocatedMealCosts(month, attendance, market, members)
        assertEquals(1.00, allocation.values.sum(), 0.0001)
        assertEquals(4.0, allocation.values.count { it == 0.13 }.toDouble(), 0.0001)
        assertEquals(4.0, allocation.values.count { it == 0.12 }.toDouble(), 0.0001)
    }

    @Test fun eightMemberLedgerBalancesAcrossMealAndExpenseCredits() {
        val members = FIXED_MEMBERS.mapIndexed { index, member ->
            member.copy(rent = 900.0 + index * 25.0)
        }
        val attendance = buildList {
            members.forEachIndexed { index, member ->
                add(AttendanceRecord("${member.id}-b", month, date, member.id, MealType.BREAKFAST,
                    if (index % 3 == 0) AttendanceStatus.ABSENT else AttendanceStatus.PRESENT))
                add(AttendanceRecord("${member.id}-l", month, date, member.id, MealType.LUNCH,
                    if (index % 4 == 0) AttendanceStatus.NOT_RECORDED else AttendanceStatus.PRESENT))
            }
        }
        val market = listOf(
            MarketEntry("m1", month, date, "Rice", 4.5, "kg", 70.0, members[0].id),
            MarketEntry("m2", month, date, "Oil", 2.0, "litre", 180.0, members[3].id),
            MarketEntry("m3", month, date, "Vegetables", 3.25, "kg", 45.0, members[7].id)
        )
        val other = listOf(
            OtherExpense("o1", month, "Water", 250.0, SharingMode.EQUAL, paidBy = members[1].id, date = date),
            OtherExpense("o2", month, "Electricity", 850.0, SharingMode.CUSTOM,
                members.associate { it.id to 106.25 }, paidBy = members[2].id, date = date),
            OtherExpense("o3", month, "Personal use", 125.0, SharingMode.INDIVIDUAL,
                mapOf(members[5].id to 125.0), paidBy = members[4].id, date = date)
        )
        val payments = listOf(
            Payment("p1", month, members[0].id, 300.0, date),
            Payment("p2", month, members[5].id, 150.0, date)
        )
        val statements = MessCalculator.monthStatements(members, month, attendance, market, other, payments, 500.0)
        assertEquals(MessCalculator.totalMarket(market), statements.sumOf { it.mealCost }, 0.0001)
        assertEquals(MessCalculator.totalMarket(market), statements.sumOf { it.marketPaidCredit }, 0.0001)
        assertEquals(other.sumOf { it.amount }, statements.sumOf { it.otherShare }, 0.0001)
        assertEquals(other.sumOf { it.amount }, statements.sumOf { it.otherPaidCredit }, 0.0001)
        val expectedNet = members.size * 500.0 + members.sumOf { it.rent } - payments.sumOf { it.amount }
        assertEquals(expectedNet, statements.sumOf { it.netPayable }, 0.0001)
    }

    private fun assertNotEqualsStatus(first: AttendanceStatus, second: AttendanceStatus) {
        assertFalse(first == second)
    }
}
