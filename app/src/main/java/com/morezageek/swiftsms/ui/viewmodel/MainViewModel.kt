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
import com.morezageek.swiftsms.data.model.toConversationCategory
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
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class CategorizedConversations(
    val all: List<ConversationItem> = emptyList(),
    val inbox: List<ConversationItem> = emptyList(),
    val spam: List<ConversationItem> = emptyList(),
    val blocked: List<ConversationItem> = emptyList()
)

data class ActiveChatState(
    val threadId: Long = -1L,
    val address: String = "",
    val messages: List<SmsMessageItem> = emptyList(),
    val isLoading: Boolean = false
) {
    fun matches(targetThreadId: Long, targetAddress: String): Boolean {
        if (targetThreadId > 0L && threadId == targetThreadId) return true
        return targetAddress.isNotBlank() && address == targetAddress
    }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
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

    // Optimistic rule overlay applied synchronously so Spam/Block reacts on the very first frame
    private val _optimisticAddedRules = MutableStateFlow<List<FilterRuleEntity>>(emptyList())
    private val _optimisticRemovedRuleIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _optimisticClearedSenders = MutableStateFlow<Set<String>>(emptySet())

    // Raw conversations loaded from Android Telephony.Sms ONLY when SMS DB changes (never re-queried on rule change!)
    private val _rawConversations = MutableStateFlow<List<ConversationItem>>(emptyList())

    // Deduplicated by normalized rule signature so persisting an optimistic rule into Room emits ZERO duplicate work mid-animation!
    private val effectiveRules: StateFlow<List<FilterRuleEntity>> = combine(
        filterRules,
        _optimisticAddedRules,
        _optimisticRemovedRuleIds,
        _optimisticClearedSenders
    ) { dbRules, added, removedIds, clearedSenders ->
        val filtered = dbRules.filter { rule ->
            rule.id !in removedIds && clearedSenders.none { addr -> PhoneNumberMatcher.matchesRule(addr, rule) }
        }
        added + filtered
    }
        .distinctUntilChangedBy { list ->
            list.mapTo(HashSet(list.size)) {
                Triple(PhoneNumberMatcher.normalize(it.pattern), it.matchType, it.category)
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Single-pass background categorization using pre-compiled rules (0ms main-thread blocking!)
    private val categorizedConversations: StateFlow<CategorizedConversations> = combine(
        _rawConversations,
        effectiveRules
    ) { rawList, rules ->
        if (rawList.isEmpty()) {
            CategorizedConversations()
        } else {
            val compiled = PhoneNumberMatcher.compileRules(rules)
            val all = ArrayList<ConversationItem>(rawList.size)
            val inbox = ArrayList<ConversationItem>(rawList.size)
            val spam = ArrayList<ConversationItem>()
            val blocked = ArrayList<ConversationItem>()

            for (conv in rawList) {
                val matchedRule = PhoneNumberMatcher.findMatchingCompiledRule(conv.address, compiled)
                val category = matchedRule?.category?.toConversationCategory() ?: ConversationCategory.INBOX
                val item = if (conv.category == category &&
                    conv.matchedRuleId == matchedRule?.id &&
                    conv.matchedRulePattern == matchedRule?.pattern
                ) {
                    conv
                } else {
                    conv.copy(
                        category = category,
                        matchedRuleId = matchedRule?.id,
                        matchedRulePattern = matchedRule?.pattern
                    )
                }
                all.add(item)
                when (category) {
                    ConversationCategory.INBOX -> inbox.add(item)
                    ConversationCategory.SPAM -> spam.add(item)
                    ConversationCategory.BLOCKED -> blocked.add(item)
                }
            }
            CategorizedConversations(all = all, inbox = inbox, spam = spam, blocked = blocked)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, CategorizedConversations())

    val allConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.all }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val inboxConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.inbox }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val spamConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.spam }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockedConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.blocked }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    // Thread-scoped active chat state + small in-memory cache (eliminates previous-chat flash!)
    private val _activeThreadId = MutableStateFlow(-1L)
    private val _activeThreadAddress = MutableStateFlow("")
    private val _activeChatState = MutableStateFlow(ActiveChatState())
    val activeChatState: StateFlow<ActiveChatState> = _activeChatState.asStateFlow()

    private val threadMessagesCache = object : LinkedHashMap<Long, List<SmsMessageItem>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<SmsMessageItem>>?): Boolean =
            size > 20
    }
    private var loadThreadJob: Job? = null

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

    private val conversationsLoadGen = AtomicLong(0L)

    init {
        refreshSystemState()

        // 1. Instant 0ms in-process sync whenever SwiftSMS receives, sends, reads, or deletes an SMS
        viewModelScope.launch {
            smsRepo.localSmsChanges.collectLatest {
                syncConversationsAndActiveChat()
            }
        }

        // 2. Permission-aware system ContentObserver on Telephony.Sms + Telephony.MmsSms (auto re-registers when permission is granted!)
        viewModelScope.launch {
            _hasSmsPermission
                .flatMapLatest { granted ->
                    if (granted) smsRepo.observeSmsChanges().debounce(150L) else emptyFlow()
                }
                .collectLatest {
                    syncConversationsAndActiveChat()
                }
        }

        // Debounced full-text SMS search across all messages
        viewModelScope.launch {
            combine(
                _searchQuery.debounce(180L).distinctUntilChanged(),
                effectiveRules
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

    private suspend fun syncConversationsAndActiveChat() {
        loadRawConversationsInternal()
        val currentThread = _activeThreadId.value
        val currentAddr = _activeThreadAddress.value
        if (currentThread > 0L || currentAddr.isNotBlank()) {
            reloadActiveThreadMessages(currentThread, currentAddr)
        }
    }

    fun refreshSystemState() {
        _isDefaultSmsApp.value = smsRepo.isDefaultSmsApp()
        _hasSmsPermission.value = smsRepo.hasReadSmsPermission()
        _activeSims.value = simManager.getActiveSims()
        smsRepo.clearContactCache()
        viewModelScope.launch {
            if (_rawConversations.value.isEmpty() && smsRepo.hasReadSmsPermission()) {
                _isLoadingConversations.value = true
                val cached = smsRepo.loadCachedConversations()
                if (cached.isNotEmpty() && _rawConversations.value.isEmpty()) {
                    _rawConversations.value = cached
                }
            }
            syncConversationsAndActiveChat()
        }
    }

    private suspend fun loadRawConversationsInternal() {
        if (!smsRepo.hasReadSmsPermission()) {
            _rawConversations.value = emptyList()
            _isLoadingConversations.value = false
            return
        }
        val myGen = conversationsLoadGen.incrementAndGet()
        if (_rawConversations.value.isEmpty()) {
            _isLoadingConversations.value = true
        }
        val fresh = smsRepo.loadConversations(emptyList())
        // Guard against an older slower query overwriting a newer snapshot
        if (myGen == conversationsLoadGen.get()) {
            _rawConversations.value = fresh
            _isLoadingConversations.value = false
            smsRepo.saveCachedConversations(fresh)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openThread(threadId: Long, address: String) {
        val isDifferentThread = _activeThreadId.value != threadId || _activeThreadAddress.value != address
        _activeThreadId.value = threadId
        _activeThreadAddress.value = address

        // Immediately swap UI state to cached messages for THIS thread or empty loading state (never flash old thread!)
        val cached = if (threadId > 0L) synchronized(threadMessagesCache) { threadMessagesCache[threadId] } else null
        if (isDifferentThread || !_activeChatState.value.matches(threadId, address)) {
            _activeChatState.value = ActiveChatState(
                threadId = threadId,
                address = address,
                messages = cached.orEmpty(),
                isLoading = cached == null
            )
        }

        // Optimistically clear unread badge in raw conversation list
        _rawConversations.value = _rawConversations.value.map { conv ->
            if (conv.threadId == threadId || (address.isNotBlank() && conv.address == address)) {
                conv.copy(unreadCount = 0)
            } else {
                conv
            }
        }

        loadThreadJob?.cancel()
        loadThreadJob = viewModelScope.launch {
            val resolvedThreadId = if (threadId > 0L) threadId else smsRepo.getOrCreateThreadId(address)
            if (_activeThreadId.value != threadId && _activeThreadAddress.value != address) return@launch
            _activeThreadId.value = resolvedThreadId

            val loaded = smsRepo.loadMessagesForThread(resolvedThreadId, address)
            if (_activeThreadId.value == resolvedThreadId || _activeThreadAddress.value == address) {
                if (resolvedThreadId > 0L) {
                    synchronized(threadMessagesCache) { threadMessagesCache[resolvedThreadId] = loaded }
                }
                _activeChatState.value = ActiveChatState(
                    threadId = resolvedThreadId,
                    address = address,
                    messages = loaded,
                    isLoading = false
                )
            }

            if (resolvedThreadId > 0L || address.isNotBlank()) {
                smsRepo.markThreadAsRead(resolvedThreadId, address)
                notificationManager.cancelForThread(resolvedThreadId, address)
            }
            // Ensure Inbox stays 100% synced with the messages just loaded/read (e.g. when opened via notification)
            loadRawConversationsInternal()
        }
    }

    private suspend fun reloadActiveThreadMessages(threadId: Long, address: String) {
        val loaded = smsRepo.loadMessagesForThread(threadId, address)
        if (_activeThreadId.value == threadId || _activeThreadAddress.value == address) {
            if (threadId > 0L) {
                synchronized(threadMessagesCache) { threadMessagesCache[threadId] = loaded }
            }
            _activeChatState.value = ActiveChatState(
                threadId = threadId,
                address = address,
                messages = loaded,
                isLoading = false
            )
        }
    }

    fun closeThread(threadId: Long? = null, address: String? = null) {
        if (threadId != null &&
            _activeThreadId.value != threadId &&
            (address.isNullOrBlank() || _activeThreadAddress.value != address)
        ) {
            return
        }
        loadThreadJob?.cancel()
        _activeThreadId.value = -1L
        _activeThreadAddress.value = ""
        _activeChatState.value = ActiveChatState()
        viewModelScope.launch {
            loadRawConversationsInternal()
        }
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
            val result = smsSender.sendSms(
                address = address,
                body = body,
                sim = sim,
                requestDeliveryReport = settings.value.deliveryReportsEnabled
            )
            if (result.isSuccess) {
                val threadId = smsRepo.getOrCreateThreadId(address)
                _activeThreadId.value = threadId
                _activeThreadAddress.value = address
                reloadActiveThreadMessages(threadId, address)
                loadRawConversationsInternal()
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

        // Synchronous in-memory optimistic rule update -> 0ms instant move with zero lag!
        val optimisticRule = FilterRuleEntity(
            id = -System.nanoTime(),
            pattern = cleaned,
            matchType = matchType,
            category = category,
            note = note.trim()
        )
        _optimisticClearedSenders.value = _optimisticClearedSenders.value - cleaned
        _optimisticAddedRules.value = listOf(optimisticRule) + _optimisticAddedRules.value

        val isPersian = settings.value.isPersian
        _snackbarMessage.value = if (isPersian) {
            if (category == FilterCategory.SPAM) "به لیست اسپم منتقل شد" else "مسدود شد"
        } else {
            if (category == FilterCategory.SPAM) "Moved to Spam" else "Sender blocked"
        }

        viewModelScope.launch {
            ruleDao.insert(
                FilterRuleEntity(
                    pattern = cleaned,
                    matchType = matchType,
                    category = category,
                    note = note.trim()
                )
            )
            // Remove temporary optimistic copy once persisted into Room
            _optimisticAddedRules.value = _optimisticAddedRules.value.filterNot { it.id == optimisticRule.id }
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
        _optimisticRemovedRuleIds.value = _optimisticRemovedRuleIds.value + ruleId
        viewModelScope.launch {
            ruleDao.deleteById(ruleId)
            _optimisticRemovedRuleIds.value = _optimisticRemovedRuleIds.value - ruleId
        }
    }

    fun moveSenderBackToInbox(address: String) {
        _optimisticClearedSenders.value = _optimisticClearedSenders.value + address
        _optimisticAddedRules.value = _optimisticAddedRules.value.filterNot {
            PhoneNumberMatcher.matchesRule(address, it)
        }
        val isPersian = settings.value.isPersian
        _snackbarMessage.value = if (isPersian) "به صندوق ورودی بازگردانده شد" else "Moved back to Inbox"

        viewModelScope.launch {
            val rules = ruleDao.getAll()
            rules.filter { PhoneNumberMatcher.matchesRule(address, it) }
                .forEach { ruleDao.delete(it) }
            _optimisticClearedSenders.value = _optimisticClearedSenders.value - address
        }
    }

    fun markThreadAsRead(threadId: Long, address: String = "") {
        _rawConversations.value = _rawConversations.value.map { conv ->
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
            loadRawConversationsInternal()
        }
    }

    fun deleteThread(threadId: Long) {
        synchronized(threadMessagesCache) { threadMessagesCache.remove(threadId) }
        viewModelScope.launch {
            val ok = smsRepo.deleteThread(threadId)
            if (!ok && !smsRepo.isDefaultSmsApp()) {
                _snackbarMessage.value = if (settings.value.isPersian) {
                    "برای حذف پیامک ابتدا SwiftSMS را برنامه پیش‌فرض پیامک کنید"
                } else {
                    "Set SwiftSMS as Default SMS app to delete conversations"
                }
            } else {
                loadRawConversationsInternal()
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
                    reloadActiveThreadMessages(threadId, addr)
                }
                loadRawConversationsInternal()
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
    fun setAnimationsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAnimationsEnabled(enabled) }
    fun setLanguage(language: AppLanguage) = viewModelScope.launch { prefsRepo.setLanguage(language) }
    fun setSimSendMode(mode: SimSendMode) = viewModelScope.launch { prefsRepo.setSimSendMode(mode) }
    fun setCompactSimBadge(compact: Boolean) = viewModelScope.launch { prefsRepo.setCompactSimBadge(compact) }
    fun setDeliveryReportsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeliveryReportsEnabled(enabled) }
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

    fun setNotificationVibrationEnabled(enabled: Boolean) {
        if (enabled) {
            notificationManager.previewVibration(settings.value.notificationVibrationPattern)
        }
        viewModelScope.launch {
            prefsRepo.setNotificationVibrationEnabled(enabled)
            notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
        }
    }

    fun setNotificationVibrationPattern(pattern: VibrationPattern) {
        // Trigger vibration preview immediately on the touch frame (0ms delay)
        notificationManager.previewVibration(pattern)
        viewModelScope.launch {
            prefsRepo.setNotificationVibrationPattern(pattern)
            notificationManager.ensureNotificationChannel(prefsRepo.getSettings())
        }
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
