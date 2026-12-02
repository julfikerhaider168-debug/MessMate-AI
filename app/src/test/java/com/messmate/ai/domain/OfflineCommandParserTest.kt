package com.messmate.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCommandParserTest {
    @Test fun parsesBengaliMarketEntry() {
        val parsed = OfflineCommandParser.parse("চাল ৫ কেজি ৭০ টাকা", FIXED_MEMBERS, "2026-12-02")
        assertTrue(parsed is ParsedAdminCommand.MarketDraft)
        parsed as ParsedAdminCommand.MarketDraft
        assertEquals("চাল", parsed.item)
        assertEquals(5.0, parsed.quantity, 0.0001)
        assertEquals("কেজি", parsed.unit)
        assertEquals(70.0, parsed.unitPrice, 0.0001)
        assertEquals(350.0, parsed.total, 0.0001)
    }

    @Test fun parsesBengaliAttendanceCommand() {
        val parsed = OfflineCommandParser.parse("শাহীন দুপুরে খাবে না", FIXED_MEMBERS, "2026-12-02")
        assertTrue(parsed is ParsedAdminCommand.AttendanceDraft)
        parsed as ParsedAdminCommand.AttendanceDraft
        assertEquals("shaheen", parsed.memberId)
        assertEquals(MealType.LUNCH, parsed.meal)
        assertEquals(AttendanceStatus.ABSENT, parsed.status)
        assertEquals("2026-12-02", parsed.date)
    }

    @Test fun unknownCommandDoesNotCreateWriteAction() {
        val parsed = OfflineCommandParser.parse("কালকে বাজারের হিসাব দাও", FIXED_MEMBERS, "2026-12-02")
        assertTrue(parsed is ParsedAdminCommand.Unknown)
    }
}
