package com.morezageek.swiftsms.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.morezageek.swiftsms.BuildConfig
import com.morezageek.swiftsms.SwiftSmsApplication
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import com.morezageek.swiftsms.data.model.ContactSuggestion
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.data.model.ConversationItem
import com.morezageek.swiftsms.data.model.SearchMessageResult
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.model.SmsMessageItem
import com.morezageek.swiftsms.data.preferences.AccentColor
import com.morezageek.swiftsms.data.preferences.AppFont
import com.morezageek.swiftsms.data.preferences.AppLanguage
import com.morezageek.swiftsms.data.preferences.BubbleStyle
import com.morezageek.swiftsms.data.preferences.ListDensity
import com.morezageek.swiftsms.data.preferences.NotificationActionType
import com.morezageek.swiftsms.data.preferences.SimSendMode
import com.morezageek.swiftsms.data.preferences.ThemeMode
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.data.preferences.VibrationPattern
import com.morezageek.swiftsms.updater.GitHubReleaseInfo
import com.morezageek.swiftsms.updater.LocalChangelogData
import com.morezageek.swiftsms.updater.SemVerComparator
import com.morezageek.swiftsms.updater.UpdateStatus
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SwiftSmsApplication
    private val prefsRepo = app.preferencesRepository
    private val ruleDao = app.database.filterRuleDao()
    private val smsRepo = app.smsRepository
    private val smsSender = app.smsSender
    val simManager = app.simManager
    val notificationManager = app.notificationManager
    val updateRepo = app.updateRepository

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val filterRules: StateFlow<List<FilterRuleEntity>> = ruleDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _allConversations = MutableStateFlow<List<ConversationItem>>(emptyList())
    val allConversations: StateFlow<List<ConversationItem>> = _allConversations.asStateFlow()

    val inboxConversations: StateFlow<List<ConversationItem>> = _allConversations
        .combine(MutableStateFlow(Unit)) { list, _ ->
            list.filter { it.category == ConversationCategory.INBOX }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val spamConversations: StateFlow<List<ConversationItem>> = _allConversations
        .combine(MutableStateFlow(Unit)) { list, _ ->
            list.filter { it.category == ConversationCategory.SPAM }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockedConversations: StateFlow<List<ConversationItem>> = _allConversations
        .combine(MutableStateFlow(Unit)) { list, _ ->
            list.filter { it.category == ConversationCategory.BLOCKED }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeSims = MutableStateFlow<List<SimInfo>>(emptyList())
    val activeSims: StateFlow<List<SimInfo>> = _activeSims.asStateFlow()

    private val _isDefaultSmsApp = MutableStateFlow(false)
    val isDefaultSmsApp: StateFlow<Boolean> = _isDefaultSmsApp.asStateFlow()

    private val _hasSmsPermission = MutableStateFlow(false)
    val hasSmsPermission: StateFlow<Boolean> = _hasSmsPermission.asStateFlow()

    private val _isLoadingConversations = MutableStateFlow(false)
    val isLoadingConversations: StateFlow<Boolean> = _isLoadingConversations.asStateFlow()

    // Global SMS search state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchMessageResults = MutableStateFlow<List<SearchMessageResult>>(emptyList())
    val searchMessageResults: StateFlow<List<SearchMessageResult>> = _searchMessageResults.asStateFlow()

    private val _isSearchingMessages = MutableStateFlow(false)
    val isSearchingMessages: StateFlow<Boolean> = _isSearchingMessages.asStateFlow()

    // Active conversation messages
    private val _activeThreadId = MutableStateFlow(-1L)
    private val _activeThreadAddress = MutableStateFlow("")
    private val _activeMessages = MutableStateFlow<List<SmsMessageItem>>(emptyList())
    val activeMessages: StateFlow<List<SmsMessageItem>> = _activeMessages.asStateFlow()

    // Contact autocomplete for New Message
    private val _contactSuggestions = MutableStateFlow<List<ContactSuggestion>>(emptyList())
    val contactSuggestions: StateFlow<List<ContactSuggestion>> = _contactSuggestions.asStateFlow()

    // Updater & Changelog state
    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    private val _changelogReleases = MutableStateFlow<List<GitHubReleaseInfo>>(
        LocalChangelogData.getBundledReleases(isPersian = false)
    )
    val changelogReleases: StateFlow<List<GitHubReleaseInfo>> = _changelogReleases.asStateFlow()

    private val _isLoadingChangelog = MutableStateFlow(false)
    val isLoadingChangelog: StateFlow<Boolean> = _isLoadingChangelog.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        refreshSystemState()

        // Reactively reload conversations & active thread whenever SMS DB or Filter Rules change
        viewModelScope.launch {
            combine(
                smsRepo.observeSmsChanges().debounce(200L),
                ruleDao.observeAll()
            ) { _, rules -> rules }
                .collect { rules ->
                    loadConversationsInternal(rules)
                    val currentThread = _activeThreadId.value
                    val currentAddr = _activeThreadAddress.value
                    if (currentThread > 0L || currentAddr.isNotBlank()) {
                        _activeMessages.value = smsRepo.loadMessagesForThread(currentThread, currentAddr)
                    }
                }
        }

        // Debounced full-text SMS search across all messages
        viewModelScope.launch {
            combine(
                _searchQuery.debounce(180L).distinctUntilChanged(),
                ruleDao.observeAll()
            ) { q, rules -> q to rules }
                .collect { (q, rules) ->
                    if (q.isBlank()) {
                        _searchMessageResults.value = emptyList()
                        _isSearchingMessages.value = false
                    } else {
                        _isSearchingMessages.value = true
                        _searchMessageResults.value = smsRepo.searchAllMessages(q, rules)
                        _isSearchingMessages.value = false
                    }
                }
        }

        // Keep local fallback changelog synced with selected language
        viewModelScope.launch {
            settings.collect { currentSettings ->
                val currentList = _changelogReleases.value
                if (currentList.all { it.isLocalFallback }) {
                    _changelogReleases.value = LocalChangelogData.getBundledReleases(currentSettings.isPersian)
                }
            }
        }

        // Optional silent auto-check on launch
        viewModelScope.launch {
            val initialSettings = prefsRepo.settingsFlow.first()
            notificationManager.ensureNotificationChannel(initialSettings)
            if (initialSettings.autoCheckUpdates) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun refreshSystemState() {
        _isDefaultSmsApp.value = smsRepo.isDefaultSmsApp()
        _hasSmsPermission.value = smsRepo.hasReadSmsPermission()
        _activeSims.value = simManager.getActiveSims()
        smsRepo.clearContactCache()
        viewModelScope.launch {
            loadConversationsInternal(filterRules.value)
        }
    }

    private suspend fun loadConversationsInternal(rules: List<FilterRuleEntity>) {
        if (!smsRepo.hasReadSmsPermission()) {
            _allConversations.value = emptyList()
            return
        }
        _isLoadingConversations.value = true
        _allConversations.value = smsRepo.loadConversations(rules)
        _isLoadingConversations.value = false
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openThread(threadId: Long, address: String) {
        _activeThreadId.value = threadId
        _activeThreadAddress.value = address
        _allConversations.value = _allConversations.value.map { conv ->
            if (conv.threadId == threadId || (address.isNotBlank() && conv.address == address)) {
                conv.copy(unreadCount = 0)
            } else {
                conv
            }
        }
        viewModelScope.launch {
            val resolvedThreadId = if (threadId > 0L) threadId else smsRepo.getOrCreateThreadId(address)
            _activeThreadId.value = resolvedThreadId
            if (resolvedThreadId > 0L || address.isNotBlank()) {
                smsRepo.markThreadAsRead(resolvedThreadId, address)
                notificationManager.cancelForThread(resolvedThreadId, address)
            }
            _activeMessages.value = smsRepo.loadMessagesForThread(resolvedThreadId, address)
            loadConversationsInternal(filterRules.value)
        }
    }

    fun closeThread() {
        _activeThreadId.value = -1L
        _activeThreadAddress.value = ""
        _activeMessages.value = emptyList()
    }

    fun searchContacts(query: String) {
        viewModelScope.launch {
            _contactSuggestions.value = smsRepo.searchContacts(query)
        }
    }

    fun clearContactSuggestions() {
        _contactSuggestions.value = emptyList()
    }

    fun sendSms(address: String, body: String, sim: SimInfo?, onSent: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val result = smsSender.sendSms(address, body, sim)
            if (result.isSuccess) {
                val threadId = smsRepo.getOrCreateThreadId(address)
                _activeThreadId.value = threadId
                _activeThreadAddress.value = address
                _activeMessages.value = smsRepo.loadMessagesForThread(threadId, address)
                loadConversationsInternal(filterRules.value)
                onSent(threadId)
            } else {
                val isPersian = settings.value.isPersian
                _snackbarMessage.value = if (isPersian) {
                    "خطا در ارسال پیامک: ${result.exceptionOrNull()?.localizedMessage.orEmpty()}"
                } else {
                    "Failed to send SMS: ${result.exceptionOrNull()?.localizedMessage.orEmpty()}"
                }
            }
        }
    }

    fun resolveDirectSimOrNull(): SimInfo? {
        val sims = _activeSims.value.ifEmpty { simManager.getActiveSims() }
        return when (settings.value.simSendMode) {
            SimSendMode.ASK_EVERY_TIME -> null
            SimSendMode.ALWAYS_SIM_1 -> sims.firstOrNull { it.slotNumber == 1 } ?: sims.firstOrNull()
            SimSendMode.ALWAYS_SIM_2 -> sims.firstOrNull { it.slotNumber == 2 } ?: sims.lastOrNull()
        }
    }

    fun addFilterRule(
        pattern: String,
        matchType: FilterMatchType,
        category: FilterCategory,
        note: String = ""
    ) {
        val cleaned = PhoneNumberMatcher.toLatinDigits(pattern).trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            ruleDao.insert(
                FilterRuleEntity(
                    pattern = cleaned,
                    matchType = matchType,
                    category = category,
                    note = note.trim()
                )
            )
            val isPersian = settings.value.isPersian
            _snackbarMessage.value = if (isPersian) {
                if (category == FilterCategory.SPAM) "به لیست اسپم اضافه شد" else "در لیست مسدود ثبت شد"
            } else {
                if (category == FilterCategory.SPAM) "Added to Spam rules" else "Added to Blocked rules"
            }
        }
    }

    fun quickMarkSpam(address: String) {
        addFilterRule(
            pattern = address,
            matchType = FilterMatchType.EXACT,
            category = FilterCategory.SPAM,
            note = ""
        )
    }

    fun quickBlockSender(address: String) {
        addFilterRule(
            pattern = address,
            matchType = FilterMatchType.EXACT,
            category = FilterCategory.BLOCKED,
            note = ""
        )
    }

    fun removeFilterRule(ruleId: Long) {
        viewModelScope.launch {
            ruleDao.deleteById(ruleId)
        }
    }

    fun moveSenderBackToInbox(address: String) {
        viewModelScope.launch {
            val rules = ruleDao.getAll()
            rules.filter { PhoneNumberMatcher.matchesRule(address, it) }
                .forEach { ruleDao.delete(it) }
            val isPersian = settings.value.isPersian
            _snackbarMessage.value = if (isPersian) "به صندوق ورودی بازگردانده شد" else "Moved back to Inbox"
        }
    }

    fun markThreadAsRead(threadId: Long, address: String = "") {
        // Optimistically clear unread badge immediately for crisp UI response
        _allConversations.value = _allConversations.value.map { conv ->
            if (conv.threadId == threadId || (address.isNotBlank() && conv.address == address)) {
                conv.copy(unreadCount = 0)
            } else {
                conv
            }
        }
        viewModelScope.launch {
            val updated = smsRepo.markThreadAsRead(threadId, address)
            notificationManager.cancelForThread(threadId, address)
            if (!updated && !smsRepo.isDefaultSmsApp()) {
                _snackbarMessage.value = if (settings.value.isPersian) {
                    "برای علامت‌گذاری خوانده‌شده، SwiftSMS را پیش‌فرض پیامک کنید"
                } else {
                    "Set SwiftSMS as Default SMS app to mark as read"
                }
            }
            loadConversationsInternal(filterRules.value)
        }
    }

    fun deleteThread(threadId: Long) {
        viewModelScope.launch {
            val ok = smsRepo.deleteThread(threadId)
            if (!ok && !smsRepo.isDefaultSmsApp()) {
                _snackbarMessage.value = if (settings.value.isPersian) {
                    "برای حذف پیامک ابتدا SwiftSMS را برنامه پیش‌فرض پیامک کنید"
                } else {
                    "Set SwiftSMS as Default SMS app to delete conversations"
                }
            } else {
                loadConversationsInternal(filterRules.value)
            }
        }
    }

    fun deleteMessage(smsId: Long) {
        viewModelScope.launch {
            val ok = smsRepo.deleteMessage(smsId)
            if (!ok && !smsRepo.isDefaultSmsApp()) {
                _snackbarMessage.value = if (settings.value.isPersian) {
                    "برای حذف پیام ابتدا SwiftSMS را برنامه پیش‌فرض پیامک کنید"
                } else {
                    "Set SwiftSMS as Default SMS app to delete messages"
                }
            } else {
                val threadId = _activeThreadId.value
                val addr = _activeThreadAddress.value
                if (threadId > 0L || addr.isNotBlank()) {
                    _activeMessages.value = smsRepo.loadMessagesForThread(threadId, addr)
                }
                loadConversationsInternal(filterRules.value)
            }
        }
    }

    // Appearance & Behavior Preferences
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setAccentColor(color: AccentColor) = viewModelScope.launch { prefsRepo.setAccentColor(color) }
    fun setFont(font: AppFont) = viewModelScope.launch { prefsRepo.setFont(font) }
    fun setFontScale(scale: Float) = viewModelScope.launch { prefsRepo.setFontScale(scale) }
    fun setBubbleStyle(style: BubbleStyle) = viewModelScope.launch { prefsRepo.setBubbleStyle(style) }
    fun setListDensity(density: ListDensity) = viewModelScope.launch { prefsRepo.setListDensity(density) }
    fun setShowAvatars(show: Boolean) = viewModelScope.launch { prefsRepo.setShowAvatars(show) }
    fun setLanguage(language: AppLanguage) = viewModelScope.launch { prefsRepo.setLanguage(language) }
    fun setSimSendMode(mode: SimSendMode) = viewModelScope.launch { prefsRepo.setSimSendMode(mode) }
    fun setCompactSimBadge(compact: Boolean) = viewModelScope.launch { prefsRepo.setCompactSimBadge(compact) }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoCheckUpdates(enabled) }

    // Notification Preferences
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setNotificationsEnabled(enabled)
    }

    fun setNotificationSoundEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setNotificationSoundEnabled(enabled)
        notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
    }

    fun setNotificationSound(uri: String?, title: String) = viewModelScope.launch {
        prefsRepo.setNotificationSound(uri, title)
        notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
    }

    fun setNotificationVibrationEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setNotificationVibrationEnabled(enabled)
        notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
    }

    fun setNotificationVibrationPattern(pattern: VibrationPattern) = viewModelScope.launch {
        prefsRepo.setNotificationVibrationPattern(pattern)
        notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
    }

    fun toggleNotificationAction(action: NotificationActionType) = viewModelScope.launch {
        val current = settings.value.notificationActions.toMutableList()
        if (action in current) {
            current.remove(action)
        } else {
            if (current.size >= 3) {
                _snackbarMessage.value = if (settings.value.isPersian) {
                    "حداکثر ۳ دکمه در نوتیفیکیشن پشتیبانی می‌شود"
                } else {
                    "Maximum 3 notification action buttons supported"
                }
                return@launch
            }
            current.add(action)
        }
        prefsRepo.setNotificationActions(current)
    }

    fun moveNotificationAction(action: NotificationActionType, moveUp: Boolean) = viewModelScope.launch {
        val current = settings.value.notificationActions.toMutableList()
        val idx = current.indexOf(action)
        if (idx < 0) return@launch
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in current.indices) return@launch
        current.removeAt(idx)
        current.add(target, action)
        prefsRepo.setNotificationActions(current)
    }

    fun setNotifySpamMessages(notify: Boolean) = viewModelScope.launch {
        prefsRepo.setNotifySpamMessages(notify)
    }

    fun sendTestNotification() {
        val currentSettings = settings.value
        notificationManager.sendTestNotification(currentSettings, _activeSims.value.firstOrNull())
    }

    // GitHub Updater & Changelog
    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _updateStatus.value = UpdateStatus.Checking
            }
            val result = updateRepo.checkLatestUpdate()
            if (result.isSuccess) {
                val latest = result.getOrNull()
                if (latest != null && SemVerComparator.isNewer(latest.tagName, BuildConfig.VERSION_NAME)) {
                    _updateStatus.value = UpdateStatus.UpdateAvailable(latest)
                } else if (!silent) {
                    _updateStatus.value = UpdateStatus.UpToDate(
                        currentVersion = BuildConfig.VERSION_NAME,
                        latestTag = latest?.tagName ?: "v${BuildConfig.VERSION_NAME}"
                    )
                }
            } else if (!silent) {
                val isPersian = settings.value.isPersian
                val err = result.exceptionOrNull()?.localizedMessage.orEmpty()
                _updateStatus.value = UpdateStatus.Error(
                    if (isPersian) "خطا در بررسی گیتهاب: $err" else "Update check failed: $err"
                )
            }
        }
    }

    fun downloadUpdate(release: GitHubReleaseInfo) {
        viewModelScope.launch {
            _updateStatus.value = UpdateStatus.Downloading(
                release = release,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes
            )
            val result = updateRepo.downloadApk(release) { downloaded, total, progress ->
                _updateStatus.value = UpdateStatus.Downloading(
                    release = release,
                    progress = progress,
                    downloadedBytes = downloaded,
                    totalBytes = total
                )
            }
            if (result.isSuccess) {
                _updateStatus.value = UpdateStatus.ReadyToInstall(release, result.getOrThrow())
            } else {
                val isPersian = settings.value.isPersian
                val reason = result.exceptionOrNull()?.localizedMessage.orEmpty()
                _updateStatus.value = UpdateStatus.Error(
                    message = if (isPersian) {
                        "دانلود آپدیت ناموفق بود ($reason)"
                    } else {
                        "Download failed ($reason)"
                    },
                    release = release
                )
            }
        }
    }

    fun refreshChangelog() {
        viewModelScope.launch {
            _isLoadingChangelog.value = true
            val isPersian = settings.value.isPersian
            val localFallback = LocalChangelogData.getBundledReleases(isPersian)
            val remoteResult = updateRepo.fetchAllReleases()
            if (remoteResult.isSuccess) {
                val remote = remoteResult.getOrDefault(emptyList())
                if (remote.isNotEmpty()) {
                    // Merge remote releases with any local fallback versions not yet on GitHub
                    val remoteTags = remote.map { SemVerComparator.parse(it.tagName) }.toSet()
                    val merged = (remote + localFallback.filter {
                        SemVerComparator.parse(it.tagName) !in remoteTags
                    }).sortedWith(compareByDescending { SemVerComparator.parse(it.tagName) })
                    _changelogReleases.value = merged
                } else {
                    _changelogReleases.value = localFallback
                }
            } else {
                _changelogReleases.value = localFallback
            }
            _isLoadingChangelog.value = false
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }
}
