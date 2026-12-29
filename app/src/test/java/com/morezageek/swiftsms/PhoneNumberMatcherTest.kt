package com.morezageek.swiftsms

import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberMatcherTest {

    @Test
    fun convertsPersianAndArabicDigitsToLatin() {
        assertEquals("09123456789", PhoneNumberMatcher.toLatinDigits("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("982000", PhoneNumberMatcher.toLatinDigits("٩٨٢٠٠٠"))
    }

    @Test
    fun matchesPrefixShortcodesAcrossCountryCodeFormats() {
        val rule = FilterRuleEntity(
            id = 1,
            pattern = "۹۸۲۰۰۰",
            matchType = FilterMatchType.PREFIX,
            category = FilterCategory.SPAM
        )
        assertTrue(PhoneNumberMatcher.matchesRule("+982000123456", rule))
        assertTrue(PhoneNumberMatcher.matchesRule("00982000555", rule))
        assertTrue(PhoneNumberMatcher.matchesRule("982000999", rule))
        assertFalse(PhoneNumberMatcher.matchesRule("983000999", rule))
    }

    @Test
    fun matchesIranianMobileExactAcrossInternationalAndLocalFormats() {
        val rule = FilterRuleEntity(
            id = 2,
            pattern = "0912 345 6789",
            matchType = FilterMatchType.EXACT,
            category = FilterCategory.BLOCKED
        )
        assertTrue(PhoneNumberMatcher.matchesRule("+989123456789", rule))
        assertTrue(PhoneNumberMatcher.matchesRule("00989123456789", rule))
        assertTrue(PhoneNumberMatcher.matchesRule("09123456789", rule))
        assertFalse(PhoneNumberMatcher.matchesRule("09123456780", rule))
    }

    @Test
    fun blockedTakesPrecedenceOverSpam() {
        val rules = listOf(
            FilterRuleEntity(1, "982000", FilterMatchType.PREFIX, FilterCategory.SPAM),
            FilterRuleEntity(2, "+982000111", FilterMatchType.EXACT, FilterCategory.BLOCKED)
        )
        assertEquals(ConversationCategory.BLOCKED, PhoneNumberMatcher.classifyAddress("+982000111", rules))
        assertEquals(ConversationCategory.SPAM, PhoneNumberMatcher.classifyAddress("+982000222", rules))
        assertEquals(ConversationCategory.INBOX, PhoneNumberMatcher.classifyAddress("+989121112233", rules))
    }

    @Test
    fun extractsSuggestedShortcodePrefix() {
        assertEquals("982000", PhoneNumberMatcher.extractSuggestedPrefix("+982000123456"))
        assertEquals("5000", PhoneNumberMatcher.extractSuggestedPrefix("50004000123"))
        assertEquals("09121234567", PhoneNumberMatcher.extractSuggestedPrefix("09121234567"))
    }
}
