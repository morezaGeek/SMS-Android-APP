package com.morezageek.swiftsms

import android.app.Activity
import android.provider.Telephony
import com.morezageek.swiftsms.sms.SmsStatusReceiver
import com.morezageek.swiftsms.updater.SemVerComparator
import com.morezageek.swiftsms.util.LinkExtractor
import com.morezageek.swiftsms.util.OtpExtractor
import com.morezageek.swiftsms.util.TextDirectionHelper
import com.morezageek.swiftsms.util.TimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreUtilsTest {

    @Test
    fun extractsPersianAndEnglishOtpCodes() {
        assertEquals("482910", OtpExtractor.extractOtp("کد تایید شما: ۴۸۲۹۱۰"))
        assertEquals("75391", OtpExtractor.extractOtp("رمز پویا: 75391 - محرمانه"))
        assertEquals("123456", OtpExtractor.extractOtp("Your verification code is 123456"))
        assertEquals("908172", OtpExtractor.extractOtp("G-908172 is your Google verification code."))
        assertNull(OtpExtractor.extractOtp("سلام، فردا ساعت ۵ می‌بینمت"))
    }

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(SemVerComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVerComparator.isNewer("v1.2.0", "v1.1.9"))
        assertTrue(SemVerComparator.isNewer("2.0.0", "1.9.9"))
        assertTrue(SemVerComparator.isNewer("1.0.0", "1.0.0-beta.1"))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(SemVerComparator.isNewer("v0.9.9", "1.0.0"))
        assertTrue(SemVerComparator.isSame("v1.0.0", "1.0.0"))
    }

    @Test
    fun convertsGregorianToJalaliAccurately() {
        // 2026-03-21 is 1405-01-01 (Nowruz 1405)
        val nowruz = TimeFormatter.gregorianToJalali(2026, 3, 21)
        assertEquals(TimeFormatter.JalaliDate(1405, 1, 1), nowruz)

        // 2026-12-29 is 1405-10-08
        val dec29 = TimeFormatter.gregorianToJalali(2026, 12, 29)
        assertEquals(TimeFormatter.JalaliDate(1405, 10, 8), dec29)
    }

    @Test
    fun detectsPersianAndArabicRtlTextAccurately() {
        assertTrue(TextDirectionHelper.isRtlText("همکار گرامی سلام! خرید کنید."))
        assertTrue(TextDirectionHelper.isRtlText("IR-MCI: مشترک گرامی اعتبار شما فعال شد https://mci.ir/etebar"))
        assertFalse(TextDirectionHelper.isRtlText("Your verification code is 123456"))
        assertFalse(TextDirectionHelper.isRtlText("https://example.com 12345"))
    }

    @Test
    fun extractsLinksFromPersianAndEnglishSms() {
        val mci = LinkExtractor.extractLinks("مشاهده فروشگاه‌ها:\nhttps://mci.ir/etebar.")
        assertEquals(1, mci.size)
        assertEquals("https://mci.ir/etebar", mci[0].url)

        val bare = LinkExtractor.extractLinks("برای خرید کلیک کنید: www.digikala.com/test و همچنین snapp.ir/a!")
        assertEquals(2, bare.size)
        assertEquals("https://www.digikala.com/test", bare[0].url)
        assertEquals("https://snapp.ir/a", bare[1].url)

        assertTrue(LinkExtractor.extractLinks("نسخه 1.0.3 منتشر شد").isEmpty())
    }

    @Test
    fun mapsDeliveryReportStatusCorrectly() {
        // GSM (3gpp) TP-Status mapping
        assertEquals(
            Telephony.Sms.STATUS_COMPLETE,
            SmsStatusReceiver.mapDeliveryStatus(0, "3gpp", Activity.RESULT_OK)
        )
        assertEquals(
            Telephony.Sms.STATUS_PENDING,
            SmsStatusReceiver.mapDeliveryStatus(32, "3gpp", Activity.RESULT_OK)
        )
        assertEquals(
            Telephony.Sms.STATUS_FAILED,
            SmsStatusReceiver.mapDeliveryStatus(64, "3gpp", Activity.RESULT_OK)
        )
        // Fallback when PDU is null
        assertEquals(
            Telephony.Sms.STATUS_COMPLETE,
            SmsStatusReceiver.mapDeliveryStatus(null, null, Activity.RESULT_OK)
        )
        assertEquals(
            Telephony.Sms.STATUS_FAILED,
            SmsStatusReceiver.mapDeliveryStatus(null, null, Activity.RESULT_CANCELED)
        )
    }

    @Test
    fun matchesCompiledFilterRulesFastAndAccurately() {
        val rules = listOf(
            com.morezageek.swiftsms.data.local.FilterRuleEntity(
                id = 1,
                pattern = "982000",
                matchType = com.morezageek.swiftsms.data.local.FilterMatchType.PREFIX,
                category = com.morezageek.swiftsms.data.local.FilterCategory.SPAM
            ),
            com.morezageek.swiftsms.data.local.FilterRuleEntity(
                id = 2,
                pattern = "+9820005393",
                matchType = com.morezageek.swiftsms.data.local.FilterMatchType.EXACT,
                category = com.morezageek.swiftsms.data.local.FilterCategory.BLOCKED
            )
        )
        val compiled = com.morezageek.swiftsms.util.PhoneNumberMatcher.compileRules(rules)
        // BLOCKED takes precedence over SPAM
        assertEquals(
            com.morezageek.swiftsms.data.local.FilterCategory.BLOCKED,
            com.morezageek.swiftsms.util.PhoneNumberMatcher.findMatchingCompiledRule("+9820005393", compiled)?.category
        )
        // Other 982000 prefix matches SPAM
        assertEquals(
            com.morezageek.swiftsms.data.local.FilterCategory.SPAM,
            com.morezageek.swiftsms.util.PhoneNumberMatcher.findMatchingCompiledRule("+9820009999", compiled)?.category
        )
        assertNull(
            com.morezageek.swiftsms.util.PhoneNumberMatcher.findMatchingCompiledRule("Snapp", compiled)
        )
    }

    @Test
    fun matchesActiveChatByThreadIdOrCanonicalAddress() {
        val state = com.morezageek.swiftsms.ui.viewmodel.ActiveChatState(
            threadId = 42L,
            address = "+989123456789"
        )
        assertTrue(state.matches(42L, ""))
        assertTrue(state.matches(-1L, "09123456789"))
        assertTrue(state.matches(-1L, "989123456789"))
        assertFalse(state.matches(99L, "+989120000000"))

        val shortcodeState = com.morezageek.swiftsms.ui.viewmodel.ActiveChatState(
            threadId = -1L,
            address = "988937034"
        )
        assertTrue(shortcodeState.matches(-1L, "988937034"))
        assertTrue(shortcodeState.matches(77L, "+988937034"))
        assertFalse(shortcodeState.matches(77L, "988937035"))
    }
}
