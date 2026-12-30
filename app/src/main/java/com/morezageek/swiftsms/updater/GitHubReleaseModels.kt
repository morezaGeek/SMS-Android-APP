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
    data class Error(val message: String, val release: GitHubReleaseInfo? = null) : UpdateStatus
}

object LocalChangelogData {
    fun getBundledReleases(isPersian: Boolean): List<GitHubReleaseInfo> {
        val v109Notes = if (isPersian) {
            """
            ### رفع باگ نمایش لحظه‌ای «Failed» هنگام ارسال پیامک و روشن‌تر شدن متون تم‌های دارک در نسخه ۱.۰.۹
            - **رفع ریشه‌ای باگ «اول Failed می‌زند بعد دو تیک Delivered می‌شود»**: در `SmsStatusReceiver` مقدار `resultCode` بعد از `goAsync()` خوانده می‌شد که در اندروید همیشه `0` (`RESULT_CANCELED`) برمی‌گرداند و باعث می‌شد هر پیامک ارسالی تا رسیدن گزارش تحویل به اشتباه `Failed` نمایش داده شود! حالا `resultCode` پیش از `goAsync()` ثبت می‌شود تا وضعیت ارسال به‌درستی `در حال ارسال (🕒) ← ارسال شد (✓) ← تحویل شد (✓✓)` نمایش داده شود
            - **روشن‌تر و خواناتر شدن نوشته‌ها در تم‌های Dark و AMOLED**: افزایش روشنایی و کنتراست متن‌های اصلی (`onSurface`) و متن‌های فرعی (`onSurfaceVariant` شامل پیش‌نمایش پیام‌ها در صفحه اصلی، ساعت‌ها، زیرعنوان شماره مخاطب و متن‌های تنظیمات) در تمام تم‌های تیره و AMOLED و حذف کدرشدگی (alpha) اضافه از لیست گفتگوها
            - **خوانایی بهتر برچسب سیم‌کارت (`1`/`2`) و آواتارها در حالت دارک**: استفاده از رنگ‌های روشن‌تر و واضح‌تر برای برچسب سیم‌کارت و آواتارها روی پس‌زمینه مشکی AMOLED و تم‌های تیره
            """.trimIndent()
        } else {
            """
            ### Fixed False "Failed" Flash on Send & Brighter Dark/AMOLED Typography in v1.0.9
            - **Fixed Outgoing SMS Showing "Failed" Before "✓✓ Delivered"**: Captured `BroadcastReceiver.resultCode` *before* calling `goAsync()` in `SmsStatusReceiver` (calling `resultCode` after `goAsync()` always returned `0` / `RESULT_CANCELED` on Android!), so sent messages now transition cleanly `Sending (🕒) → Sent (✓) → Delivered (✓✓)`
            - **Brighter, Crisper Text in Dark & AMOLED Themes**: Boosted `onBackground`, `onSurface`, `onSurfaceVariant`, and `onSecondaryContainer` across all Dark, AMOLED, and Dynamic Dark palettes, and removed extra alpha dimming on conversation previews, timestamps, and menu icons
            - **Clearer SIM Badges & Avatars on Dark Surfaces**: Added dark-mode-aware brighter colors for `SimBadgeChip` (`1`/`2`) and `AvatarCircle` on dark and pure-black AMOLED screens
            """.trimIndent()
        }

        val v108Notes = if (isPersian) {
            """
            ### رفع ریشه‌ای تاخیر ۴ ثانیه‌ای، رفرش نشدن چت و صفحه سفید هنگام کلیک روی نوتیفیکیشن در نسخه ۱.۰.۸
            - **رفع کامل باگ صفحه سفید هنگام کلیک روی نوتیفیکیشن**: با افزودن سیستم مالکیت سشن (`chatSessionId`) و جلوگیری از ساخت صفحه چت تکراری روی نوتیفیکیشن، دیگر انیمیشن خروج صفحه قبلی (`DisposableEffect`) هرگز لیست پیام‌ها را پاک نمی‌کند و با کلیک روی نوتیفیکیشن همیشه پیام‌ها فوراً نمایش داده می‌شوند
            - **تزریق مستقیم ۰ میلی‌ثانیه‌ای در حافظه (`LiveSmsEvent`)**: به‌محض دریافت پیامک (حتی قبل از ظاهر شدن نوتیفیکیشن!)، پیام مستقیماً در RAM به صفحه چت فعال و ردیف اول صندوق ورودی اضافه می‌شود و بدون نیاز به خروج و ورود مجدد در لحظه رفرش و اسکرول می‌شود
            - **رفع گلوگاه ۴ ثانیه‌ای مخاطبین (`N+1 PhoneLookup`)**: به‌جای صدها کوئری جداگانه مخاطب هنگام بارگذاری لیست، تمام مخاطبین فقط در **یک کوئری سریع (~۲۰ میلی‌ثانیه)** کش می‌شوند و در حافظه می‌مانند (تا ۱۰۰ برابر سریع‌تر!)
            - **بازگشت هوشمند به شماره سرشماره (`Address Fallback`) و بافر پیام‌های زنده**: اگر `threadId` نوتیفیکیشن با دیتابیس اختلاف فرمت (`+98` / `98` / `09`) داشته باشد، پیام‌ها به‌طور خودکار با تمام فرمت‌های معادل شماره و بافر زنده بارگذاری می‌شوند تا هرگز صفحه خالی نماند
            - **به‌روزرسانی آنی وضعیت تحویل (`Delivery`)**: تغییر تیک ارسال به `✓✓ Delivered` در ۰ میلی‌ثانیه در حافظه اعمال می‌شود
            """.trimIndent()
        } else {
            """
            ### Root-Cause Fix for Live SMS Refresh, 4s Delay & Blank White Notification Screen in v1.0.8
            - **Fixed Blank White Screen on Notification Tap**: Added unique `chatSessionId` ownership tokens and in-place notification navigation so an outgoing `ChatScreen`'s `DisposableEffect` can never wipe `_activeChatState` or push duplicate chat entries onto the backstack
            - **Zero-Latency 0ms In-Memory Live Injection (`LiveSmsEvent.MessageInserted`)**: Incoming & outgoing SMS are injected straight into both the active **ChatScreen** and index `0` of the **Inbox** in RAM (<5ms) BEFORE the notification finishes appearing, with non-blocking event handling, generation guards, and a 12s live-message merge buffer so reloads never erase fresh SMS
            - **Eliminated 4-Second Contacts Bottleneck (`N+1 PhoneLookup` → Single Bulk Query)**: Replaced hundreds of sequential `ContactsContract.PhoneLookup` IPC queries (and wiping contact cache on `onResume`) with a single ~20ms RAM-cached bulk contacts index (up to 100x faster Inbox refresh)
            - **Canonical Address Fallback & Always-On `SMS_DELIVER` Handling**: `loadMessagesForThread` now automatically falls back to canonical address variants (`+98` / `98` / `09` / raw shortcode) if a `threadId` query returns empty, and `ChatScreen` shows a proper loading indicator and reliably auto-scrolls to every new SMS
            - **Instant 0ms Delivery Status Patching**: `✓` → `✓✓ Delivered` updates patch the open chat in memory instantaneously
            """.trimIndent()
        }

        val v107Notes = if (isPersian) {
            """
            ### رفع کامل باگ همگام‌سازی زنده پیامک‌ها در نسخه ۱.۰.۷
            - رفع کامل باگ نمایش داده نشدن پیامک جدید در لیست اصلی برنامه هنگام دریافت هم‌زمان با نوتیفیکیشن (و پس از بازگشت از صفحه چت)
            - اضافه شدن باس همگام‌سازی فوری درون‌برنامه‌ای (`localSmsChanges` بدون تاخیر) تا هر پیامک ورودی، ارسالی، خوانده‌شده یا حذف‌شده در ۰ میلی‌ثانیه هم‌زمان با نوتیفیکیشن در صندوق ورودی و صفحه چت باز نمایش داده شود
            - ثبت مجدد خودکار `ContentObserver` روی هر دو URI (`Telephony.Sms` و `Telephony.MmsSms`) پس از دریافت مجوز SMS و محافظت در برابر بازنویسی لیست با کوئری قدیمی
            - اصلاح زمان ثبت پیامک‌های ورودی (`DATE` = زمان دریافت گوشی و `DATE_SENT` = زمان مرکز پیامک اپراتور) تا پیامک جدید حتی در صورت اختلاف ساعت اپراتور همیشه در ردیف اول لیست قرار گیرد
            - حفظ خودکار اسکرول در بالای لیست هنگام ورود پیامک جدید تا پیام تازه وارد شده هیچ‌گاه بالای کادر صفحه پنهان نشود
            """.trimIndent()
        } else {
            """
            ### Real-Time Incoming SMS Sync Fix in v1.0.7
            - Fixed incoming SMS not appearing live in the Inbox list when already inside the app (and remaining missing after opening from notification and pressing Back)
            - Added an instant in-process reactive sync bus (`localSmsChanges`) with 0ms delay so incoming, outgoing, read, and deleted SMS update Inbox and active Chat simultaneously with the notification (no longer dependent on MIUI/HyperOS `ContentObserver` quirks)
            - Fixed permission-aware `ContentObserver` auto-registration across both `Telephony.Sms` and `Telephony.MmsSms` URIs, plus a monotonic load generation guard so older queries can never overwrite newer snapshots
            - Fixed incoming SMS timestamp handling (`DATE` = device receipt time, `DATE_SENT` = carrier SMSC PDU timestamp) so new messages never get buried down the list due to carrier clock/timezone skew
            - Auto-scrolls Inbox to index 0 when a brand-new SMS arrives while at the top of the list so Compose `LazyColumn` key-anchoring never hides the new message above the viewport
            """.trimIndent()
        }

        val v106Notes = if (isPersian) {
            """
            ### آیکون جدید AMOLED، خوانایی بیشتر صفحه اصلی و رفع باگ حباب در نسخه ۱.۰.۶
            - جایگزینی آیکون برنامه با طرح جدید **Dark AMOLED Delivery** (پس‌زمینه مشکی، حباب درخشان آبی–زمردی با تیک دوتایی تحویل بال‌دار) در تمام رزولوشن‌ها + پشتیبانی از آیکون تک‌رنگ اندروید ۱۳+ و آیکون هماهنگ نوتیفیکیشن
            - رفع باگ کشیدگی عمودی و فضای خالی زیاد در استایل‌های حباب **Accent Bar** و **Elevated Card** (جایگزینی `IntrinsicSize.Min` با رسم مستقیم نوار رنگی با `drawBehind`)
            - بازطراحی صفحه اصلی پیام‌ها برای خوانایی بسیار بیشتر: حذف خط‌شکست‌های اضافه (`\n`) در پیش‌نمایش پیامک‌ها، نمایش هر گفتگو درون کارت تمیز با کادر و فاصله مناسب، تفکیک واضح پیام‌های خوانده‌شده و خوانده‌نشده، و تراز بهتر زمان و دکمه سه‌نقطه
            """.trimIndent()
        } else {
            """
            ### New Dark AMOLED Icon, Enhanced Main Screen Readability & Chat Bubble Bug Fix in v1.0.6
            - Applied the new **Dark AMOLED Delivery** app icon (obsidian backdrop with glowing cyan-emerald speech bubble & winged double-checkmark) across all Adaptive Icon densities (`mdpi`–`xxxhdpi`), Android 13+ monochrome themed icon, and matching notification bar icon
            - Fixed the vertical bubble stretching bug in **Accent Bar** (`FLAT_ACCENT`) and **Elevated Card** (`ELEVATED_CARD`) styles where multiline SMS messages had large empty space inside the bubble (replaced `IntrinsicSize.Min` Row with zero-overhead `drawBehind` stripe rendering)
            - Upgraded Main Screen (Inbox / Spam / Blocked) readability: flattened embedded line breaks (`\n`) in conversation previews, placed each conversation in a crisp rounded card with stronger read vs. unread contrast, subtle TopAppBar separation, sharper avatars, and cleanly centered trailing menu buttons
            """.trimIndent()
        }

        val v105Notes = if (isPersian) {
            """
            ### بهبود سرعت، رفع باگ منو و ویبره، و ۸ استایل حباب جدید در نسخه ۱.۰.۵
            - رفع باگ باز شدن منوی سه‌نقطه در سمت چپ صفحه: منو حالا دقیقاً کنار همان دکمه سه‌نقطه در سمت راست باز می‌شود
            - بهینه‌سازی شدید سرعت و واکنش‌پذیری (Responsive): انتقال فیلتر اسپم/بلاک به ترد پس‌زمینه با کش و قوانین ازپیش‌کامپایل‌شده، حذف پردازش تکراری حین انیمیشن، و انیمیشن سریع و روان (۱۱۰–۱۷۰ میلی‌ثانیه)
            - افزودن گزینه فعال/غیرفعال کردن «انیمیشن‌ها و افکت‌ها» در تنظیمات ظاهر (با خاموش کردن آن تمام جابه‌جایی‌ها و اسپم کردن در ۰ میلی‌ثانیه انجام می‌شود)
            - رفع کامل مشکل پخش نشدن تست ویبره در شیائومی (MIUI / HyperOS) و اندروید ۱۳ تا ۱۵ با استفاده از VibrationAttributes.USAGE_ALARM، شدت کامل ویبره و حذف تداخل cancel، به‌همراه افزودن الگوی جدید «سه‌ضربه‌ای»
            - افزودن ۸ استایل کاملاً متفاوت برای حباب پیام (مدرن گرد، دنباله‌دار پایین، کلاسیک مربعی، خطی مینیمال، کپسولی پاستلی، گرادیان رنگی، کارت برجسته، خط‌دار تخت)
            - افزایش محسوس کنتراست و تفکیک بین پس‌زمینه، کارت‌های بخش‌های مختلف تنظیمات، لیست پیام‌ها و پیش‌نمایش زنده در همه تم‌ها (و رفع نشت رنگ بنفش در تم زمردی)
            """.trimIndent()
        } else {
            """
            ### Performance, Menu Anchor & Vibration Fixes, and 8 Bubble Styles in v1.0.5
            - Fixed three-dot (⋮) menu opening on the far left: the popup menu now anchors directly beside the three-dot button on the right
            - Major responsiveness upgrade: offloaded Spam/Block rule matching to background threads with cached canonical variants & pre-compiled rules, deduplicated optimistic emissions, annotated UI models `@Immutable`, and tuned crisp 110–170ms transitions
            - Added **Animations & Effects** toggle in **Appearance Settings** so you can turn all list/page animations ON or OFF (0ms instant mode) anytime
            - Fixed vibration pattern preview not buzzing on Xiaomi MIUI/HyperOS & Android 13–15 (uses explicit full-strength amplitudes without leading 0ms or cancel race, and `VibrationAttributes.USAGE_ALARM`), plus added a new **Triple** pattern
            - Expanded **Chat Bubble Style** to **8 genuinely distinct styles**: Modern, Bottom Tail, Classic Box, Outlined, Soft Pill, Gradient, Elevated Card, and Accent Bar
            - Significantly stronger visual contrast & crisp separation between background canvas, section cards, conversation rows, and the Live Chat Preview across all themes (and fixed neutral surface tinting in Emerald/Coral/Amber/Rose themes)
            """.trimIndent()
        }

        val v104Notes = if (isPersian) {
            """
            ### بهبودها و امکانات جدید نسخه ۱.۰.۴
            - کش دائمی لیست گفتگوها در دیتابیس داخلی (Room) + نمایش نشانگر بارگذاری تا بعد از آپدیت یا اجرای مجدد، لیست پیامک‌ها فوراً نمایش داده شود و صفحه خالی نشان ندهد
            - غیرفعال‌سازی کامل چرخش صفحه (قفل روی حالت عمودی / Portrait) و حذف دکمه مزاحم چرخش اندروید روی تب‌های پایین
            - پخش تست ویبره یک‌باره هنگام کلیک روی هر یک از الگوهای ویبره (کوتاه، معمولی، بلند، دوضربه‌ای) در تنظیمات نوتیفیکیشن
            - انیمیشن نرم و روان هنگام Mark as Spam یا Block: ردیف پیام با افکت محو می‌شود و بقیه گفتگوها نرم یک سطر به بالا می‌آیند
            - فعال بودن پیش‌فرض گزارش تحویل پیامک (Delivery Reports) با رفع مشکل Android 12+ و نمایش واضح تیک دوتایی تحویل‌شده در چت (قابل تنظیم در تنظیمات دو سیم‌کارت و ارسال)
            """.trimIndent()
        } else {
            """
            ### Improvements & New Features in v1.0.4
            - Persistent on-disk SMS conversation cache (Room DB v2 migration) + proper loading indicator so conversations appear immediately after updating or cold-starting without flashing an empty Inbox
            - Locked app orientation to Portrait (disables rotation and hides Android's floating rotate button over bottom navigation tabs)
            - Instant one-time vibration preview whenever you tap a vibration pattern (Short, Normal, Long, Double) in Notification Settings
            - Smooth Mark as Spam & Block list animation: removed rows fade out cleanly while remaining conversations glide up smoothly by one row
            - SMS Delivery Reports enabled by default (with Android 12+ mutable PendingIntent & PDU status parsing fixes, clear Delivered checkmarks in chat, and toggle in Dual-SIM & Messaging settings)
            """.trimIndent()
        }

        val v103Notes = if (isPersian) {
            """
            ### رفع باگ‌ها و بهبود سرعت نسخه ۱.۰.۳
            - رفع باگ نمایش لحظه‌ای پیام‌های گفتگوی قبلی هنگام باز کردن یک چت جدید (کش اختصاصی و تفکیک وضعیت هر گفتگو)
            - حذف تاخیر و باگ انتقال به اسپم/مسدود: فیلترسازی فوری در حافظه (۰ میلی‌ثانیه بدون کوئری مجدد کل پیامک‌ها)
            - نمایش برچسب سیم‌کارت فقط در داخل پیام‌های چت (حذف از لیست بیرونی گفتگوها برای ظاهر تمیزتر و خلوت‌تر)
            - ثابت کردن پیش‌نمایش زنده (Pinned Live Preview) در بالای صفحه تنظیمات ظاهر تا هنگام تغییر استایل حباب، تراکم لیست و آواتار در پایین صفحه، نتیجه را لحظه‌ای ببینید
            - امکان کلیک روی لینک‌ها درون پیامک‌ها و باز شدن مستقیم در مرورگر پیش‌فرض سیستم (بدون مرورگر داخلی)
            """.trimIndent()
        } else {
            """
            ### Bug Fixes & Speed Improvements in v1.0.3
            - Fixed stale chat flash bug where opening a new conversation briefly displayed the previously viewed thread
            - Eliminated Mark as Spam / Block delay with instant in-memory optimistic filtering (0ms response without re-querying all SMS from storage)
            - Cleaner conversation list: SIM card badge is now shown strictly inside chat messages instead of cluttering the outer conversation list
            - Pinned Live Preview in Appearance Settings showing both a conversation list row and chat bubbles so Bubble Style, List Density, Avatars, Font, and Theme changes stay visible live while scrolling
            - Clickable links in SMS messages that open directly in Android's default external browser
            """.trimIndent()
        }

        val v102Notes = if (isPersian) {
            """
            ### بهبود آپدیت درون‌برنامه‌ای و امضای دائمی نسخه ۱.۰.۲
            - رفع خطای HTTP 400 هنگام دانلود مستقیم APK از گیتهاب (اصلاح هدرهای Redirect، استفاده از HTTP/1.1 + `Accept-Encoding: identity` و Fallback خودکار به `HttpURLConnection`)
            - افزودن اعتبارسنجی فایل APK دانلودشده و دکمه «دانلود با مرورگر / تلاش مجدد» روی صفحه آپدیت
            - راه‌اندازی کلید امضای دائمی (Release Keystore) در GitHub Actions تا تمام آپدیت‌های بعدی مستقیم روی نسخه فعلی بدون خطای تداخل پکیج نصب شوند
            """.trimIndent()
        } else {
            """
            ### In-App Updater Reliability & Persistent Signing in v1.0.2
            - Fixed HTTP 400 error during in-app APK downloads from GitHub Releases (HTTP/1.1, clean cross-host redirect header stripping, `Accept-Encoding: identity`, and automatic `HttpURLConnection` fallback)
            - Added APK archive integrity validation, Retry button, and Open in Browser fallback button on the Updates screen
            - Configured a persistent release signing keystore in GitHub Actions so all future updates install cleanly in-place without package conflict errors
            """.trimIndent()
        }

        val v101Notes = if (isPersian) {
            """
            ### بهبودها و رفع اشکالات نسخه ۱.۰.۱
            - راست‌چین‌سازی خودکار (RTL) برای پیامک‌های فارسی و عربی حتی زمانی که زبان رابط کاربری انگلیسی باشد
            - افزودن گزینه «نمایش خلاصه سیم‌کارت (فقط ۱ و ۲)» در تنظیمات دو سیم‌کارت برای خلوت‌تر شدن صفحه چت و لیست پیام‌ها
            - رفع مشکل نمایش بنر «برنامه پیش‌فرض پیامک نیست» در اندروید ۱۰ به بالا (پشتیبانی کامل از RoleManager)
            - رفع مشکل پاک نشدن شمارنده پیام‌های خوانده‌نشده پس از لمس Mark as Read
            - انتقال فوری و تک‌کلیکی به اسپم (Mark as Spam) یا مسدود (Block) بدون پرسیدن سوال اضافه
            - تنظیم زبان پیش‌فرض برنامه روی انگلیسی (با امکان تغییر به فارسی در تنظیمات ظاهر)
            """.trimIndent()
        } else {
            """
            ### Improvements & Fixes in v1.0.1
            - Automatic Right-to-Left (RTL) text direction & alignment for Persian/Arabic SMS messages even when the UI language is English
            - Added Compact SIM Badge option (show only 1 / 2) in Dual-SIM Settings for a cleaner chat and conversation list
            - Fixed false "Not default SMS app" banner on Android 10+ / MIUI / HyperOS using RoleManager.isRoleHeld(ROLE_SMS)
            - Fixed Mark as Read so unread message count badges clear immediately and reliably
            - Instant one-tap Mark as Spam and Block Sender without confirmation popup dialogs
            - Set English as default app language (Persian RTL remains available in Appearance Settings)
            """.trimIndent()
        }

        val v100Notes = if (isPersian) {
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
                tagName = "v1.0.9",
                title = if (isPersian) "نسخه ۱.۰.۹ — رفع باگ Failed هنگام ارسال و روشن‌تر شدن متون تم‌های دارک" else "v1.0.9 — Fixed False Failed Flash on Send & Brighter Dark/AMOLED Text",
                body = v109Notes,
                publishedAt = "2026-12-30",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.9",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.8",
                title = if (isPersian) "نسخه ۱.۰.۸ — رفع ریشه‌ای تاخیر ۴ ثانیه‌ای چت و صندوق ورودی (۰ میلی‌ثانیه!)" else "v1.0.8 — Root-Cause 0ms Incoming SMS Fix & 100x Faster Bulk Contacts Cache",
                body = v108Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.8",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.7",
                title = if (isPersian) "نسخه ۱.۰.۷ — رفع باگ همگام‌سازی زنده پیامک جدید با لیست اصلی و نوتیفیکیشن" else "v1.0.7 — Instant Live Incoming SMS Sync Between Notification, Chat & Inbox",
                body = v107Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.7",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.6",
                title = if (isPersian) "نسخه ۱.۰.۶ — آیکون AMOLED جدید، خوانایی بیشتر صفحه اصلی و رفع باگ حباب" else "v1.0.6 — New AMOLED App Icon, Readable Inbox Cards & Bubble Bug Fix",
                body = v106Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.6",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.5",
                title = if (isPersian) "نسخه ۱.۰.۵ — ۸ استایل حباب، کنتراست بالا، رفع ویبره و منوی سه‌نقطه، سرعت بیشتر" else "v1.0.5 — 8 Bubble Styles, High Contrast, Menu & Vibration Fixes, Faster UI",
                body = v105Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.5",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.4",
                title = if (isPersian) "نسخه ۱.۰.۴ — کش دائمی، گزارش تحویل (Delivery)، تست ویبره و انیمیشن اسپم" else "v1.0.4 — Persistent Cache, Delivery Reports, Vibration Test & Smooth Spam Animation",
                body = v104Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.4",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.3",
                title = if (isPersian) "نسخه ۱.۰.۳ — رفع باگ چت، اسپم فوری و پیش‌نمایش ثابت" else "v1.0.3 — Instant Spam, Chat Flash Fix & Pinned Preview",
                body = v103Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.3",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.2",
                title = if (isPersian) "نسخه ۱.۰.۲ — رفع خطای دانلود آپدیت و امضای دائمی" else "v1.0.2 — Updater HTTP 400 Fix & Persistent Signing",
                body = v102Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.2",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.1",
                title = if (isPersian) "نسخه ۱.۰.۱ — راست‌چین پیام‌های فارسی و بهبودهای کاربری" else "v1.0.1 — Auto-RTL Persian SMS, Compact SIM & Fixes",
                body = v101Notes,
                publishedAt = "2026-12-29",
                htmlUrl = "https://github.com/morezaGeek/SMS-Android-APP/releases/tag/v1.0.1",
                apkDownloadUrl = null,
                apkFileName = null,
                apkSizeBytes = 0L,
                isLocalFallback = true
            ),
            GitHubReleaseInfo(
                tagName = "v1.0.0",
                title = if (isPersian) "نسخه ۱.۰.۰ — انتشار اولیه" else "v1.0.0 — Initial Release",
                body = v100Notes,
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
