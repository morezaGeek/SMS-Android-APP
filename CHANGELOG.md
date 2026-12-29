# Changelog

All notable changes to **SwiftSMS** are documented in this file and displayed in the in-app **Changelog** screen.

## [v1.0.4] - 2026-12-29

### Improvements & New Features
- **Persistent On-Disk Conversation Cache + Loading State**: Added a persistent Room `cached_conversations` table (safe DB migration `1 -> 2` preserving all Spam/Block rules and SIM metadata) plus a proper loading spinner so conversations appear immediately after updating or cold-starting instead of flashing `"No messages in Inbox"`.
- **Portrait Lock (Rotation Disabled)**: Locked `MainActivity` to portrait orientation so the screen never rotates accidentally and Android's floating rotate button no longer overlaps the bottom navigation tabs.
- **Live Vibration Pattern Preview**: Tapping any vibration pattern (**Short**, **Normal**, **Long**, **Double**) or enabling vibration in **Notification Settings** immediately plays a one-time vibration test so you can feel each pattern live.
- **Smooth Mark as Spam & Block Animation**: Removing a conversation via **Mark as Spam** or **Block** now fades out the row cleanly while all remaining rows smoothly glide up by one row (`LazyColumn` `animateItem`).
- **SMS Delivery Reports Enabled by Default**: Delivery reports are now **ON by default** (toggleable in **Settings → Dual-SIM & Messaging**), fixed for Android 12–15 (`FLAG_MUTABLE` explicit `PendingIntent`s + GSM/CDMA PDU status parsing + instant `ContentObserver` UI refresh), showing crisp Sending, Sent, Delivered (`✓✓ Delivered`), and Failed indicators in chat.

## [v1.0.3] - 2026-12-29

### Bug Fixes & UI Polish
- **Fixed Stale Chat Flash**: Opening a conversation now scopes message state strictly to the target thread and uses a fast in-memory cache so the previously viewed conversation never flashes on screen.
- **Instant Spam & Block (0ms Delay)**: Rule filtering now runs purely in-memory with optimistic updates instead of re-querying all SMS from storage, eliminating the lag/glitch when moving messages to Spam or Blocked.
- **Cleaner Conversation List**: SIM card badge is now shown strictly inside chat messages (removed from the outer conversation list rows).
- **Pinned Live Appearance Preview**: The live preview card (showing both a mini conversation row and chat bubbles) is now pinned at the top of **Appearance Settings** so changing **Bubble Style**, **List Density**, **Show Avatars**, **Font**, or **Theme** updates live right in front of you while scrolling.
- **Clickable SMS Links in Default Browser**: URLs and domains inside SMS messages (e.g. `https://mci.ir/etebar`, `www.example.com`) are now clickable and open directly in your system's default browser (no internal browser/WebView).

## [v1.0.2] - 2026-12-29

### In-App Updater Reliability & Persistent Release Signing
- **Fixed In-App APK Download `HTTP 400`**: Rewrote the updater downloader to use `HTTP/1.1` with clean cross-host redirect handling (stripping GitHub headers before reaching Azure Blob CDN), `Accept-Encoding: identity`, and an automatic `HttpURLConnection` fallback.
- **APK Validation & Browser Fallback**: Verifies downloaded APKs are valid ZIP/APK archives before installing, and adds **Retry** + **Download in Browser** buttons on the Updates screen.
- **Persistent Release Keystore Signing**: Configured a permanent release signing keystore in GitHub Actions Secrets so all future versions (`v1.0.2` → `v1.0.3` → `v1.1.0` ...) install directly as in-place upgrades with zero package conflict errors.

## [v1.0.1] - 2026-12-29

### Improvements & Fixes
- **Automatic RTL for Persian/Arabic SMS**: Messages containing Persian or Arabic script now render Right-to-Left (RTL) with proper right-alignment and punctuation placement even when the app UI is in English.
- **Compact SIM Badge Setting (`1` / `2` only)**: Added a toggle in **Settings → Dual-SIM Settings** to display compact `1` / `2` SIM badges instead of full carrier names for a cleaner interface.
- **Fixed Default SMS App Detection**: Uses `RoleManager.isRoleHeld(ROLE_SMS)` on Android 10+ so the "Not default SMS app" banner disappears immediately once SwiftSMS is set as default.
- **Fixed Mark as Read Unread Badge**: Tapping **Mark as read** (or opening a thread) now reliably updates Android's SMS database and immediately clears the unread count badge.
- **Instant One-Tap Spam & Block**: Tapping **Mark as Spam** or **Block Sender** moves the sender immediately without confirmation dialogs.
- **English Default UI**: Default language is now English (LTR), with Persian (RTL) selectable anytime in Appearance Settings.

## [v1.0.0] - 2026-12-29

### امکانات نسخه اولیه / Initial Release
- **سرعت بالا و طراحی مدرن Material 3**: رابط کاربری روان با پشتیبانی کامل از فارسی (RTL) و انگلیسی (LTR) و تاریخ شمسی (جلالی).
- **شخصی‌سازی کامل تم، فونت و استایل**:
  - تم‌های سیستم، روشن، تاریک و AMOLED مشکی خالص.
  - ۷ پالت رنگی + رنگ پویا (Material You در اندروید ۱۲ به بالا).
  - فونت‌های داخلی وزیرمتن (Vazirmatn)، ساحل (Sahel)، سیستم، Serif و Monospace همراه با تنظیم اندازه فونت (۸۵٪ تا ۱۳۵٪).
  - ۴ استایل حباب پیام (مدرن گرد، کلاسیک، مینیمال خطی، کپسولی نرم) + تنظیم تراکم لیست و نمایش/مخفی‌سازی آواتار همراه با پیش‌نمایش زنده.
- **مدیریت پیشرفته اسپم (SPAM) و مسدودسازی (Block)**:
  - امکان افزودن سرشماره (Prefix مثل `982000`، `5000`، `1000`)، شماره دقیق یا عبارت دلخواه به لیست اسپم یا بلاک.
  - تب‌های کاملاً مجزا برای **پیام‌ها (Inbox)**، **اسپم (Spam)** و **مسدودشده‌ها (Blocked)** به همراه مدیریت کامل قوانین.
- **پشتیبانی کامل از دو سیم‌کارت (Dual-SIM)**:
  - نمایش سیم‌کارت دریافت‌کننده (`سیم ۱` / `سیم ۲` و نام اپراتور) به همراه ساعت کنار هر پیام.
  - پرسش انتخاب سیم‌کارت (سیم ۱ یا سیم ۲) هنگام ارسال پیامک (با امکان تنظیم پیش‌فرض در تنظیمات).
- **جستجوی سریع در پیامک‌ها (SMS Search)**:
  - جستجوی سراسری در کل متن پیامک‌ها، شماره‌ها و مخاطبین با هایلایت کلمه و پرش مستقیم به همان پیام.
  - جستجو در داخل هر گفتگو با شمارنده نتایج و دکمه‌های قبلی/بعدی.
- **تنظیمات پیشرفته نوتیفیکیشن**:
  - انتخاب و مرتب‌سازی دکمه‌های نوتیفیکیشن (پاسخ سریع Inline Reply، خوانده شد Mark as Read، کپی کد تایید Copy OTP، اسپم، حذف).
  - باز شدن مستقیم گفتگوی مربوطه با کلیک روی نوتیفیکیشن.
  - تنظیم صدا و انتخاب آهنگ اعلان، تنظیم ویبره و ۴ الگوی ویبره + ارسال نوتیفیکیشن آزمایشی.
- **آپدیت درون‌برنامه‌ای از گیتهاب و بخش Changelog**:
  - بررسی خودکار و دستی نسخه‌های جدید از GitHub Releases (`morezaGeek/SMS-Android-APP`).
  - دانلود مستقیم APK با نوار پیشرفت و نصب درون‌برنامه‌ای.
  - صفحه اختصاصی **تغییرات نسخه‌ها (Changelog)** درون برنامه.
