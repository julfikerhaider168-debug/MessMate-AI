package com.messmate.ai.domain

sealed interface ParsedAdminCommand {
    data class MarketDraft(val item: String, val quantity: Double, val unit: String, val unitPrice: Double, val total: Double) : ParsedAdminCommand
    data class AttendanceDraft(val memberId: String, val date: String, val meal: MealType, val status: AttendanceStatus) : ParsedAdminCommand
    data class Unknown(val explanation: String) : ParsedAdminCommand
}

/** Deterministic offline helper. It proposes a draft only; caller must review and confirm. */
object OfflineCommandParser {
    private val units = listOf("কেজি", "কিলো", "লিটার", "পিস", "টি", "ডজন", "গ্রাম", "প্যাকেট", "বোতল", "হালি", "বস্তা", "মুঠো", "kg", "g", "gram", "liter", "litre", "pcs", "packet", "bottle", "লিঃ")
    private val number = "([0-9০-৯]+(?:\\.[0-9]+)?)"
    private fun normalizeDigits(value: String): String {
        val bn = "০১২৩৪৫৬৭৮৯"
        return value.map { ch -> val i = bn.indexOf(ch); if (i >= 0) ('0'.code + i).toChar() else ch }.joinToString("")
            .replace('٫', '.')
    }

    fun parse(input: String, members: List<Member>, today: String): ParsedAdminCommand {
        val text = input.trim()
        if (text.isBlank()) return ParsedAdminCommand.Unknown("কমান্ড লিখুন")
        val lower = text.lowercase()
        val matchedMember = members.firstOrNull { text.contains(it.name, ignoreCase = true) }
        val meal = when {
            "সকাল" in text || "নাস্তা" in text || "breakfast" in lower -> MealType.BREAKFAST
            "দুপুর" in text || "লাঞ্চ" in text || "lunch" in lower -> MealType.LUNCH
            "রাত" in text || "ডিনার" in text || "dinner" in lower -> MealType.DINNER
            else -> null
        }
        val status = when {
            "অনুপস্থিত" in text || "খাবে না" in text || "absent" in lower -> AttendanceStatus.ABSENT
            "উপস্থিত" in text || "খাবে" in text || "present" in lower -> AttendanceStatus.PRESENT
            else -> null
        }
        if (matchedMember != null && meal != null && status != null) {
            return ParsedAdminCommand.AttendanceDraft(matchedMember.id, today, meal, status)
        }
        val normalized = normalizeDigits(text)
        val unitRegex = units.joinToString("|") { Regex.escape(it) }
        val regex = Regex("(.+?)\\s+$number\\s*($unitRegex)\\s+$number\\s*(?:টাকা|৳|tk)?", RegexOption.IGNORE_CASE)
        val match = regex.find(normalized)
        if (match != null) {
            val item = match.groupValues[1].replace(Regex("^(বাজার|কিনেছি|যোগ করো|add)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val qty = match.groupValues[2].toDoubleOrNull() ?: 0.0
            val unit = match.groupValues[3]
            val price = match.groupValues[4].toDoubleOrNull() ?: 0.0
            if (item.isNotBlank() && qty > 0 && price >= 0) return ParsedAdminCommand.MarketDraft(item, qty, unit, price, Money.round(qty * price))
        }
        return ParsedAdminCommand.Unknown("কমান্ডটি বুঝতে পারিনি। উদাহরণ: চাল ৫ কেজি ৭০ টাকা অথবা শাহীন দুপুরে খাবে না")
    }
}
