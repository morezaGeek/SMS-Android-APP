package com.morezageek.swiftsms.updater

import java.io.File

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val isPrerelease: Boolean = false,
    val isLocalFallback: Boolean = false
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateStatus
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateStatus
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateStatus
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File) : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

object LocalChangelogData {
    fun getBundledReleases(isPersian: Boolean): List<GitHubReleaseInfo> {
        val notes = if (isPersian) {
            """
            ### انتشار اولیه SwiftSMS
            - سرعت بالا و رابط کاربری مدرن Material 3 با پشتیبانی کامل از زبان فارسی و انگلیسی
            - شخصی‌سازی کامل تم (روشن، تاریک، AMOLED)، پالت رنگی، فونت (وزیرمتن، ساحل و...)، اندازه فونت و استایل حباب پیام‌ها
            - مدیریت پیشرفته اسپم و مسدودسازی (افزودن شماره، سرشماره یا عبارت دلخواه به لیست SPAM یا مسدودها)
            - بخش‌های کاملاً مجزا برای مشاهده صندوق ورودی، پیام‌های اسپم و پیام‌های مسدودشده
            - پشتیبانی کامل از دو سیم‌کارت: نمایش سیم‌کارت دریافت‌کننده و زمان کنار هر پیام، و پرسش سیم‌کارت (سیم ۱ یا سیم ۲) هنگام ارسال پیامک
            - جستجوی سریع در کل پیامک‌ها (متن پیام، شماره و مخاطب) و جستجو در داخل هر گفتگو
            - شخصی‌سازی کامل نوتیفیکیشن: انتخاب دکمه‌های اعلان (پاسخ سریع، خوانده شد، کپی کد تایید، اسپم، حذف)، باز کردن مستقیم گفتگو با کلیک روی اعلان، تنظیم صدا و الگوی ویبره
            - بررسی خودکار و دستی نسخه‌های جدید از گیتهاب، دانلود و آپدیت درون‌برنامه‌ای و صفحه تغییرات نسخه‌ها (Changelog)
            """.trimIndent()
        } else {
            """
            ### Initial Release of SwiftSMS
            - Fast, lightweight Material 3 SMS client with full Persian (RTL) and English (LTR) support
            - Full customization: Light / Dark / AMOLED themes, accent palettes, bundled fonts (Vazirmatn, Sahel, System, Serif, Monospace), font scaling, and chat bubble styles
            - Advanced Spam & Block filtering by exact number, sender prefix (shortcode), or keyword
            - Dedicated separate tabs for Inbox, Spam, and Blocked messages plus a full rule manager
            - Full Dual-SIM support: shows receiving SIM slot and timestamp alongside every message, and asks which SIM (SIM 1 or SIM 2) to send from
            - Fast global full-text search across all SMS messages, senders, and contacts, plus in-conversation search
            - Customizable notification action buttons (Inline Reply, Mark as Read, Copy OTP, Mark as Spam, Delete), tap-to-open conversation, custom ringtone, and vibration patterns
            - Built-in GitHub Releases update checker, in-app APK downloader/installer, and version Changelog viewer
            """.trimIndent()
        }

        return listOf(
            GitHubReleaseInfo(
                tagName = "v1.0.0",
                title = if (isPersian) "نسخه ۱.۰.۰ — انتشار اولیه" else "v1.0.0 — Initial Release",
                body = notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.0",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            )
        )
    }
}
