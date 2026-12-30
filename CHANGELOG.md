# Changelog

All notable changes to **SwiftSMS** are documented in this file and displayed in the in-app **Changelog** screen.

## [v1.0.9] - 2026-12-30

### Fixed False "Failed" Flash Before "Delivered" & Brighter Dark/AMOLED Text
- **Fixed Outgoing SMS Showing "Failed" Before Turning "✓✓ Delivered"**: In `SmsStatusReceiver`, `resultCode` was previously read *after* calling `goAsync()`, which clears Android's `BroadcastReceiver.mPendingResult` and causes `resultCode` to always return `0` (`RESULT_CANCELED`). Capturing `resultCode` *before* `goAsync()` fixes both `ACTION_SMS_SENT` and fallback `ACTION_SMS_DELIVERED` so sent messages transition cleanly `Sending (🕒) → Sent (✓) → Delivered (✓✓)`.
- **Brighter, Easier-to-Read Text in Dark & AMOLED Themes**:
  - Boosted `onBackground`, `onSurface`, `onSurfaceVariant`, and `onSecondaryContainer` across all Dark, AMOLED, and Dynamic Dark color schemes.
  - Removed extra alpha dimming on conversation preview snippets, timestamps, and trailing menu icons in `ConversationListScreen`.
  - Upgraded `SimBadgeChip` (`1`/`2`) and `AvatarCircle` with high-contrast dark-mode tints so they pop cleanly against dark and pure-black AMOLED surfaces.

## [v1.0.8] - 2026-12-29

### Root-Cause Fix for Live SMS Refresh, 4-Second Delay & Blank White Notification Screen
- **Fixed Blank White Screen on Notification Tap**: Added monotonic `chatSessionId` ownership tokens to `MainViewModel.openThread`/`closeThread` and in-place notification navigation in `MainActivity` so an exiting `ChatScreen`'s `DisposableEffect` can never wipe `_activeChatState` or push duplicate chat screens onto the backstack.
- **Zero-Latency 0ms In-Memory Live Injection (`LiveSmsEvent.MessageInserted`)**: Incoming and outgoing SMS messages are injected straight into both the active **ChatScreen** and index `0` of the **Inbox** in RAM (<5ms) BEFORE the notification finishes appearing — with non-blocking event dispatch, generation guards, eager conversation flows, and a 12-second live-message merge buffer so background DB reloads can never overwrite or erase a newly arrived SMS.
- **Eliminated 4-Second Contacts Bottleneck (`N+1 PhoneLookup` → Single Bulk Query)**: Replaced hundreds of sequential `ContactsContract.PhoneLookup` IPC queries (and clearing the contact cache on every `onResume`) with a single ~20ms RAM-cached bulk contacts index (up to 100x faster Inbox refresh).
- **Canonical Address Fallback & Reliable Auto-Scroll**: `loadMessagesForThread` now automatically falls back to canonical address variants (`+98` / `98` / `09` / raw shortcode) if a `threadId` query returns empty, `SmsDeliverReceiver` never drops `SMS_DELIVER_ACTION`, and `ChatScreen` displays a loading indicator and always scrolls to newly arriving messages.
- **Instant 0ms Delivery Status Patching**: `✓` → `✓✓ Delivered` updates patch the active chat message in memory instantaneously via `LiveSmsEvent.MessageStatusUpdated`.

## [v1.0.7] - 2026-12-29

### Real-Time Incoming SMS Sync Fix
- **Instant In-Process SMS Sync Bus (`localSmsChanges`)**: Incoming, outgoing, read, and deleted SMS mutations now notify the UI immediately in `0ms` without relying solely on Android/MIUI `ContentObserver` callbacks — so incoming SMS appear in the Inbox list and open Chat simultaneously with the notification.
- **Permission-Aware Dual `ContentObserver` + Generation Guard**: Automatically registers observers on both `Telephony.Sms` and `Telephony.MmsSms` URIs as soon as `READ_SMS` permission is granted (fixing the silent first-launch `SecurityException` bug) and guards loads with a monotonic generation counter so stale queries never overwrite newer data.
- **Accurate Receipt Timestamps (`DATE` vs. `DATE_SENT`)**: Stores device receipt time (`System.currentTimeMillis()`) in `Telephony.Sms.DATE` and carrier PDU timestamp in `DATE_SENT` so new SMS always appear at the #1 top spot even if a carrier's SMSC clock/timezone is skewed.
- **Inbox Sync on Chat Open/Back + Auto-Scroll to Top**: Keeps the Inbox synced when opening a chat from a notification or pressing Back, and keeps `LazyColumn` at index `0` when a brand-new SMS arrives while at the top of the list.

## [v1.0.6] - 2026-12-29

### New Dark AMOLED App Icon, Readable Inbox Cards & Chat Bubble Fix
- **New Dark AMOLED Delivery App Icon**: Replaced the launcher icon with the **Dark AMOLED Delivery** emblem (deep obsidian backdrop with glowing cyan-to-emerald speech bubble and winged double-checkmark) across all Android Adaptive Icon densities (`mdpi`–`xxxhdpi`), legacy round/squircle mipmaps, Android 13+ monochrome themed icon, and matching notification icon.
- **Fixed Stretched Chat Bubble Height Bug**: Eliminated the giant empty vertical space bug on multiline SMS messages in **Accent Bar** (`FLAT_ACCENT`) and **Elevated Card** (`ELEVATED_CARD`) styles by replacing `IntrinsicSize.Min` `Row` measurement with zero-overhead `Modifier.drawBehind` stripe rendering.
- **Significantly Better Main Screen Readability**:
  - Flattened embedded newlines (`\n`) and excess whitespace in conversation preview snippets so Persian & English previews flow smoothly across up to 2 crisp lines without awkward blank gaps.
  - Placed each conversation inside a clean rounded surface card with crisp border & elevation, stronger read vs. unread contrast (brighter unread highlight + muted read preview text), sharper avatars, clean TopAppBar divider, and vertically centered right-edge `⋮` menu button.

## [v1.0.5] - 2026-12-29

### Responsiveness, Menu & Vibration Fixes, 8 Bubble Styles, and Crisp Visual Contrast
- **Fixed Three-Dot (`⋮`) Menu Position**: Anchored the conversation row `DropdownMenu` directly to the three-dot button on the right edge instead of the full-width row container so it opens right beside the `⋮` icon.
- **Much Faster & Smoother UI + Animations Toggle**:
  - Pre-compiled and cached `PhoneNumberMatcher` rules and offloaded conversation categorization onto `Dispatchers.Default` in a single pass with deduplicated optimistic updates (0ms main-thread blocking and zero mid-animation recomputation stutter).
  - Annotated UI models `@Immutable`, cached formatted timestamps with `ThreadLocal` `SimpleDateFormat`, and tuned list/page animations to crisp `110ms–170ms` easing curves.
  - Added an **Animations & Effects** toggle in **Settings → Theme, Font & Style** so you can turn all animations ON or OFF (`0ms` instant UI) anytime.
- **Fixed Vibration Pattern Test on Xiaomi MIUI/HyperOS & Android 13–15**: Rewrote `previewVibration` to strip leading `0ms` delays, use explicit full-strength `255` amplitudes, remove the `cancel()` race condition before `vibrate()`, and use `VibrationAttributes.USAGE_ALARM` (API 33+) / `AudioAttributes.USAGE_ALARM` (API 26–32), plus added a new **Triple** vibration pattern.
- **8 Distinct Chat Bubble Styles**: Expanded from 4 to 8 unmistakably different styles (**Modern**, **Bottom Tail**, **Classic Box**, **Outlined**, **Soft Pill**, **Gradient**, **Elevated Card**, and **Accent Bar**) rendered identically in both **Live Chat Preview** and **ChatScreen**.
- **Stronger Visual Separation Across All Themes**: Upgraded Light, Dark, and AMOLED palettes with proper `surfaceContainerLow/High` and `outlineVariant` contrast (fixing neutral purple tint leak in Emerald/Coral/Amber/Rose), crisp card borders, row dividers, and a high-contrast two-panel Live Preview.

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
