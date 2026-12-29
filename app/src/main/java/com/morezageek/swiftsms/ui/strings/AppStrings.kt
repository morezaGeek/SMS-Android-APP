package com.morezageek.swiftsms.ui.strings

import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.preferences.AccentColor
import com.morezageek.swiftsms.data.preferences.AppFont
import com.morezageek.swiftsms.data.preferences.BubbleStyle
import com.morezageek.swiftsms.data.preferences.ListDensity
import com.morezageek.swiftsms.data.preferences.NotificationActionType
import com.morezageek.swiftsms.data.preferences.SimSendMode
import com.morezageek.swiftsms.data.preferences.ThemeMode
import com.morezageek.swiftsms.data.preferences.VibrationPattern

class AppStrings(val isPersian: Boolean) {
    val appName = if (isPersian) "پیامک سریع" else "SwiftSMS"
    val inbox = if (isPersian) "پیام‌ها" else "Inbox"
    val spam = if (isPersian) "اسپم" else "Spam"
    val blocked = if (isPersian) "مسدود" else "Blocked"
    val settings = if (isPersian) "تنظیمات" else "Settings"

    val searchHint = if (isPersian) "جستجو در پیامک‌ها، شماره‌ها و مخاطبین..." else "Search SMS messages, numbers, contacts..."
    val searchInChatHint = if (isPersian) "جستجو در این گفتگو..." else "Search in conversation..."
    val matchingConversations = if (isPersian) "گفتگوهای مرتبط" else "Matching Conversations"
    val matchingMessages = if (isPersian) "پیام‌های یافت‌شده" else "Matching Messages"
    val noSearchResults = if (isPersian) "هیچ پیامکی با این عبارت پیدا نشد" else "No SMS messages matched your search"
    val searching = if (isPersian) "در حال جستجو..." else "Searching..."

    val newMessage = if (isPersian) "پیام جدید" else "New Message"
    val recipientHint = if (isPersian) "شماره یا نام مخاطب..." else "Phone number or contact name..."
    val messageHint = if (isPersian) "متن پیام را بنویسید..." else "Type a message..."
    val send = if (isPersian) "ارسال" else "Send"
    val cancel = if (isPersian) "انصراف" else "Cancel"
    val save = if (isPersian) "ذخیره" else "Save"
    val add = if (isPersian) "افزودن" else "Add"
    val delete = if (isPersian) "حذف" else "Delete"
    val copy = if (isPersian) "کپی" else "Copy"
    val copied = if (isPersian) "کپی شد" else "Copied"
    val copyOtpPrefix = if (isPersian) "کپی کد" else "Copy code"
    val close = if (isPersian) "بستن" else "Close"
    val refresh = if (isPersian) "بروزرسانی" else "Refresh"

    val setDefaultBannerTitle = if (isPersian) "برنامه پیش‌فرض پیامک نیست" else "Not default SMS app"
    val setDefaultBannerBody = if (isPersian) "برای ارسال، دریافت، فیلتر اسپم و حذف پیامک، SwiftSMS را پیش‌فرض کنید." else "Set SwiftSMS as default to receive, filter, delete, and manage SMS."
    val setAsDefault = if (isPersian) "تنظیم پیش‌فرض" else "Set Default"
    val permissionsNeededTitle = if (isPersian) "نیاز به دسترسی پیامک" else "SMS permissions needed"
    val permissionsNeededBody = if (isPersian) "برای خواندن پیامک‌ها، نمایش سیم‌کارت و ارسال پیام، دسترسی‌ها را تایید کنید." else "Grant SMS, Phone State (Dual-SIM), Contacts, and Notification permissions."
    val grantPermissions = if (isPersian) "اعطای دسترسی" else "Grant"

    val emptyInbox = if (isPersian) "پیامی در صندوق ورودی نیست" else "No messages in Inbox"
    val emptySpam = if (isPersian) "پیام اسپمی وجود ندارد" else "No Spam messages"
    val emptyBlocked = if (isPersian) "پیام مسدودشده‌ای وجود ندارد" else "No Blocked messages"

    // SIM
    val chooseSimTitle = if (isPersian) "ارسال پیامک با کدام سیم‌کارت؟" else "Send SMS with which SIM?"
    val chooseSimSubtitle = if (isPersian) "سیم‌کارت مورد نظر برای ارسال این پیام را انتخاب کنید" else "Choose the SIM card to send this message"
    val simSettingsTitle = if (isPersian) "تنظیمات دو سیم‌کارت و ارسال" else "Dual-SIM & Messaging"
    val simSettingsDesc = if (isPersian) "انتخاب سیم‌کارت، نمایش سیم و گزارش تحویل (Delivery)" else "SIM prompt, badge style, and SMS delivery reports"
    val activeSimsLabel = if (isPersian) "سیم‌کارت‌های فعال دستگاه" else "Active SIM Cards"
    val askSimChip = if (isPersian) "انتخاب سیم" else "Ask SIM"
    val simDisplayTitle = if (isPersian) "نمایش برچسب سیم‌کارت" else "SIM Badge Display"
    val compactSimBadgeLabel = if (isPersian) "نمایش خلاصه (فقط ۱ و ۲)" else "Compact SIM badge (1 / 2 only)"
    val compactSimBadgeDesc = if (isPersian) "برای خلوت‌تر شدن چت، به‌جای نام اپراتور فقط عدد ۱ یا ۲ نمایش داده شود" else "Show only 1 or 2 instead of full SIM & carrier name"
    val deliveryReportsTitle = if (isPersian) "گزارش تحویل پیامک (Delivery)" else "SMS Delivery Reports"
    val deliveryReportsLabel = if (isPersian) "درخواست گزارش تحویل (Delivery)" else "Request delivery reports"
    val deliveryReportsDesc = if (isPersian) "بررسی خودکار رسیدن پیامک به گوشی مخاطب و نمایش تیک دوتایی تحویل" else "Automatically check when sent SMS messages are delivered to recipients"
    val statusSending = if (isPersian) "در حال ارسال" else "Sending"
    val statusDelivered = if (isPersian) "تحویل شد" else "Delivered"
    val statusFailed = if (isPersian) "ناموفق" else "Failed"

    // Spam & Block
    val addToSpam = if (isPersian) "افزودن به اسپم" else "Mark as Spam"
    val blockSender = if (isPersian) "مسدود کردن (بلاک)" else "Block Sender"
    val addPrefixRule = if (isPersian) "افزودن سرشماره / شماره" else "Add Prefix / Number"
    val removeFilter = if (isPersian) "خروج از لیست (بازگشت به پیام‌ها)" else "Move back to Inbox"
    val spamAndBlockTitle = if (isPersian) "قوانین اسپم و مسدودسازی" else "Spam & Block Rules"
    val spamAndBlockDesc = if (isPersian) "مدیریت سرشماره‌ها و شماره‌های اسپم یا مسدودشده" else "Manage blocked & spam numbers, prefixes, and keywords"
    val patternHint = if (isPersian) "شماره یا سرشماره (مثلاً 982000 یا 5000)" else "Number or prefix (e.g. 982000, 5000)"
    val noteHint = if (isPersian) "توضیح اختیاری (مثلاً تبلیغاتی)" else "Optional note (e.g. Ads)"
    val ruleAdded = if (isPersian) "قانون جدید اضافه شد" else "Rule added"
    val noRulesYet = if (isPersian) "هنوز شماره‌ای در این لیست ثبت نشده است" else "No rules added yet"
    val matchedRulePrefix = if (isPersian) "قانون:" else "Rule:"

    // Appearance
    val appearanceTitle = if (isPersian) "ظاهر، تم، فونت و استایل" else "Theme, Font & Style"
    val appearanceDesc = if (isPersian) "تم روشن/تاریک/AMOLED، رنگ‌ها، فونت فارسی و استایل حباب چت" else "Light/Dark/AMOLED, accents, fonts, text size, bubble styles"
    val livePreview = if (isPersian) "پیش‌نمایش زنده گفتگو" else "Live Chat Preview"
    val themeModeLabel = if (isPersian) "حالت تم" else "Theme Mode"
    val accentColorLabel = if (isPersian) "رنگ اصلی برنامه" else "Accent Color"
    val fontFamilyLabel = if (isPersian) "فونت برنامه" else "Font Family"
    val fontSizeLabel = if (isPersian) "اندازه فونت" else "Font Size"
    val bubbleStyleLabel = if (isPersian) "استایل حباب پیام" else "Chat Bubble Style"
    val listDensityLabel = if (isPersian) "تراکم لیست گفتگوها" else "Conversation Density"
    val showAvatarsLabel = if (isPersian) "نمایش آواتار مخاطب" else "Show Contact Avatars"
    val animationsEnabledLabel = if (isPersian) "انیمیشن‌ها و افکت‌ها" else "Animations & Effects"
    val animationsEnabledDesc = if (isPersian) "افکت محو شدن اسپم/بلاک و جابه‌جایی نرم بین صفحات (برای حداکثر سرعت خاموش کنید)" else "Smooth Spam/Block transitions and page effects (turn off for instant 0ms UI)"
    val languageLabel = if (isPersian) "زبان برنامه" else "App Language"

    // Notifications
    val notificationsTitle = if (isPersian) "تنظیمات نوتیفیکیشن" else "Notifications"
    val notificationsDesc = if (isPersian) "دکمه‌های اعلان (پاسخ، خوانده شد...)، صدا و ویبره" else "Action buttons (Reply, Mark read...), sound & vibration"
    val enableNotifications = if (isPersian) "فعال بودن اعلان پیامک" else "Enable SMS Notifications"
    val notifSound = if (isPersian) "صدای اعلان" else "Notification Sound"
    val selectRingtone = if (isPersian) "انتخاب آهنگ اعلان" else "Choose Notification Tone"
    val defaultRingtone = if (isPersian) "صدای پیش‌فرض سیستم" else "System Default Tone"
    val notifVibration = if (isPersian) "ویبره اعلان" else "Notification Vibration"
    val vibrationPatternLabel = if (isPersian) "الگوی ویبره (برای تست لمس کنید)" else "Vibration Pattern (tap to feel)"
    val notifButtonsTitle = if (isPersian) "دکمه‌های قابل نمایش در نوتیفیکیشن" else "Notification Action Buttons"
    val notifButtonsSubtitle = if (isPersian) "حداکثر ۳ دکمه را فعال کنید و ترتیب آن‌ها را تغییر دهید" else "Enable up to 3 buttons and reorder them"
    val notifySpamToggle = if (isPersian) "نمایش اعلان برای پیام‌های اسپم" else "Show notifications for Spam"
    val sendTestNotification = if (isPersian) "ارسال نوتیفیکیشن آزمایشی" else "Send Test Notification"
    val openSystemChannel = if (isPersian) "تنظیمات سیستمی کانال اعلان" else "System Channel Settings"

    // Updater & Changelog
    val updatesTitle = if (isPersian) "بررسی آپدیت از گیتهاب" else "GitHub App Updates"
    val updatesDesc = if (isPersian) "بررسی ریلیزهای جدید و دانلود/نصب مستقیم درون برنامه" else "Check GitHub Releases and install updates in-app"
    val changelogTitle = if (isPersian) "تغییرات نسخه‌ها (Changelog)" else "Version Changelog"
    val changelogDesc = if (isPersian) "مشاهده لیست کامل تغییرات و امکانات هر نسخه" else "View release notes and changes for every version"
    val currentVersionLabel = if (isPersian) "نسخه فعلی" else "Current Version"
    val latestVersionLabel = if (isPersian) "آخرین نسخه گیتهاب" else "Latest GitHub Release"
    val checkForUpdates = if (isPersian) "بررسی آپدیت جدید" else "Check for Updates"
    val checkingUpdates = if (isPersian) "در حال بررسی گیتهاب..." else "Checking GitHub..."
    val upToDate = if (isPersian) "شما از آخرین نسخه استفاده می‌کنید" else "You are on the latest version"
    val updateAvailable = if (isPersian) "نسخه جدید آماده دانلود است!" else "New version available!"
    val downloadAndInstall = if (isPersian) "دانلود و نصب آپدیت" else "Download & Install"
    val installNow = if (isPersian) "نصب نسخه دانلودشده" else "Install Downloaded APK"
    val allowInstallHint = if (isPersian) "لطفاً مجوز نصب از منابع ناشناس را برای SwiftSMS فعال کنید" else "Please allow installing unknown apps for SwiftSMS"
    val autoCheckUpdatesLabel = if (isPersian) "بررسی خودکار آپدیت هنگام باز شدن برنامه" else "Auto-check updates on app launch"
    val currentBadge = if (isPersian) "نسخه فعلی" else "Installed"
    val newBadge = if (isPersian) "نسخه جدید" else "New"

    fun themeName(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> if (isPersian) "سیستم" else "System"
        ThemeMode.LIGHT -> if (isPersian) "روشن" else "Light"
        ThemeMode.DARK -> if (isPersian) "تاریک" else "Dark"
        ThemeMode.AMOLED -> if (isPersian) "AMOLED مشکی" else "AMOLED"
    }

    fun accentName(accent: AccentColor): String = when (accent) {
        AccentColor.DYNAMIC -> if (isPersian) "پویا (سیستم)" else "Dynamic"
        AccentColor.OCEAN -> if (isPersian) "اقیانوسی" else "Ocean"
        AccentColor.EMERALD -> if (isPersian) "زمردی" else "Emerald"
        AccentColor.PURPLE -> if (isPersian) "بنفش" else "Purple"
        AccentColor.CORAL -> if (isPersian) "مرجانی" else "Coral"
        AccentColor.AMBER -> if (isPersian) "طلایی" else "Amber"
        AccentColor.ROSE -> if (isPersian) "رز" else "Rose"
    }

    fun fontName(font: AppFont): String = when (font) {
        AppFont.VAZIRMATN -> if (isPersian) "وزیرمتن (Vazirmatn)" else "Vazirmatn"
        AppFont.SAHEL -> if (isPersian) "ساحل (Sahel)" else "Sahel"
        AppFont.SYSTEM -> if (isPersian) "فونت سیستم" else "System Sans"
        AppFont.SERIF -> if (isPersian) "کلاسیک (Serif)" else "Serif"
        AppFont.MONOSPACE -> if (isPersian) "مونواسپیس" else "Monospace"
    }

    fun bubbleStyleName(style: BubbleStyle): String = when (style) {
        BubbleStyle.MODERN_ROUNDED -> if (isPersian) "مدرن گرد" else "Modern"
        BubbleStyle.MESSENGER_TAIL -> if (isPersian) "دنباله‌دار پایین" else "Bottom Tail"
        BubbleStyle.CLASSIC -> if (isPersian) "کلاسیک مربعی" else "Classic Box"
        BubbleStyle.MINIMAL_OUTLINED -> if (isPersian) "خطی مینیمال" else "Outlined"
        BubbleStyle.PILL -> if (isPersian) "کپسولی پاستلی" else "Soft Pill"
        BubbleStyle.GRADIENT -> if (isPersian) "گرادیان رنگی" else "Gradient"
        BubbleStyle.ELEVATED_CARD -> if (isPersian) "کارت برجسته" else "Elevated Card"
        BubbleStyle.FLAT_ACCENT -> if (isPersian) "خط‌دار تخت" else "Accent Bar"
    }

    fun densityName(density: ListDensity): String = when (density) {
        ListDensity.COMPACT -> if (isPersian) "فشرده" else "Compact"
        ListDensity.STANDARD -> if (isPersian) "استاندارد" else "Standard"
        ListDensity.COZY -> if (isPersian) "راحت" else "Cozy"
    }

    fun simSendModeName(mode: SimSendMode): String = when (mode) {
        SimSendMode.ASK_EVERY_TIME -> if (isPersian) "هر بار بپرس (سیم ۱ یا سیم ۲)" else "Ask every time (SIM 1 or SIM 2)"
        SimSendMode.ALWAYS_SIM_1 -> if (isPersian) "همیشه سیم‌کارت ۱" else "Always SIM 1"
        SimSendMode.ALWAYS_SIM_2 -> if (isPersian) "همیشه سیم‌کارت ۲" else "Always SIM 2"
    }

    fun vibrationName(pattern: VibrationPattern): String = when (pattern) {
        VibrationPattern.SHORT -> if (isPersian) "کوتاه" else "Short"
        VibrationPattern.NORMAL -> if (isPersian) "معمولی" else "Normal"
        VibrationPattern.LONG -> if (isPersian) "بلند" else "Long"
        VibrationPattern.DOUBLE_PULSE -> if (isPersian) "دوضربه‌ای" else "Double"
        VibrationPattern.TRIPLE_TAP -> if (isPersian) "سه‌ضربه‌ای" else "Triple"
    }

    fun notificationActionName(action: NotificationActionType): String = when (action) {
        NotificationActionType.REPLY -> if (isPersian) "پاسخ سریع (Reply)" else "Inline Reply"
        NotificationActionType.MARK_AS_READ -> if (isPersian) "خوانده شد (Mark as read)" else "Mark as Read"
        NotificationActionType.COPY_OTP -> if (isPersian) "کپی کد تایید (Copy OTP)" else "Copy OTP / Text"
        NotificationActionType.MARK_SPAM -> if (isPersian) "افزودن به اسپم (Spam)" else "Mark as Spam"
        NotificationActionType.DELETE -> if (isPersian) "حذف پیام (Delete)" else "Delete"
    }

    fun matchTypeName(type: FilterMatchType): String = when (type) {
        FilterMatchType.PREFIX -> if (isPersian) "سرشماره (شروع با)" else "Prefix (Starts with)"
        FilterMatchType.EXACT -> if (isPersian) "شماره دقیق" else "Exact Number"
        FilterMatchType.CONTAINS -> if (isPersian) "شامل عبارت" else "Contains"
    }

    fun categoryName(category: FilterCategory): String = when (category) {
        FilterCategory.SPAM -> spam
        FilterCategory.BLOCKED -> blocked
    }
}
