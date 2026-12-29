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
import com.morezageek.swiftsms.data.repository.LiveSmsEvent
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
import kotlinx.coroutines.coroutineScope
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
        if (targetThreadId > 0L && threadId > 0L && threadId == targetThreadId) return true
        if (targetAddress.isBlank() || address.isBlank()) return false
        if (address == targetAddress) return true
        val targetVariants = PhoneNumberMatcher.canonicalVariants(targetAddress)
        return PhoneNumberMatcher.canonicalVariants(address).any { it in targetVariants }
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
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val inboxConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.inbox }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val spamConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.spam }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val blockedConversations: StateFlow<List<ConversationItem>> = categorizedConversations
        .map { it.blocked }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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

    // Thread-scoped active chat state + small in-memory cache + session-token ownership
    // (eliminates both previous-chat flash AND white screen from overlapping NavHost dispose!)
    private val _activeThreadId = MutableStateFlow(-1L)
    private val _activeThreadAddress = MutableStateFlow("")
    private val _activeChatState = MutableStateFlow(ActiveChatState())
    val activeChatState: StateFlow<ActiveChatState> = _activeChatState.asStateFlow()

    private val chatSessionCounter = AtomicLong(0L)
    @Volatile
    private var activeChatSessionId: Long = 0L

    private val threadMessagesCache = object : LinkedHashMap<Long, List<SmsMessageItem>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<SmsMessageItem>>?): Boolean =
            size > 20
    }
    // Recent live SMS buffer (last 10 seconds) so DB reloads can NEVER erase a just-arrived message
    private val recentLiveMessages = ArrayDeque<SmsMessageItem>()
    private var loadThreadJob: Job? = null
    private var fullSyncJob: Job? = null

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
    private val activeChatGen = AtomicLong(0L)

    init {
        refreshSystemState()

        // 1. Instant 0ms in-memory injection of incoming/outgoing SMS & delivery status updates.
        // Never suspend inside collect so MessageInserted is ALWAYS processed immediately in <1ms!
        viewModelScope.launch {
            smsRepo.liveSmsEvents.collect { event ->
                when (event) {
                    is LiveSmsEvent.MessageInserted -> handleLiveMessageInserted(event)
                    is LiveSmsEvent.MessageStatusUpdated -> handleLiveStatusUpdated(event)
                    LiveSmsEvent.FullSyncRequested -> triggerBackgroundFullSync()
                }
            }
        }

        // 2. Permission-aware system ContentObserver on Telephony.Sms + Telephony.MmsSms (background reconciliation)
        viewModelScope.launch {
            _hasSmsPermission
                .flatMapLatest { granted ->
                    if (granted) smsRepo.observeSmsChanges().debounce(350L) else emptyFlow()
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

    private fun triggerBackgroundFullSync() {
        fullSyncJob?.cancel()
        fullSyncJob = viewModelScope.launch {
            syncConversationsAndActiveChat()
        }
    }

    private fun recordRecentLiveMessage(msg: SmsMessageItem) {
        val now = System.currentTimeMillis()
        synchronized(recentLiveMessages) {
            while (recentLiveMessages.isNotEmpty() && now - recentLiveMessages.first().timestamp > 12_000L) {
                recentLiveMessages.removeFirst()
            }
            recentLiveMessages.addLast(msg)
            while (recentLiveMessages.size > 30) {
                recentLiveMessages.removeFirst()
            }
        }
    }

    private fun mergeRecentLiveMessages(
        threadId: Long,
        address: String,
        loaded: List<SmsMessageItem>
    ): List<SmsMessageItem> {
        val now = System.currentTimeMillis()
        val addrVariants = if (address.isNotBlank()) PhoneNumberMatcher.canonicalVariants(address) else emptySet()
        val extras = synchronized(recentLiveMessages) {
            recentLiveMessages.filter { live ->
                if (now - live.timestamp > 12_000L) return@filter false
                val threadMatch = threadId > 0L && live.threadId == threadId
                val addrMatch = address.isNotBlank() && (
                    live.address == address ||
                        PhoneNumberMatcher.canonicalVariants(live.address).any { it in addrVariants }
                    )
                if (!threadMatch && !addrMatch) return@filter false
                loaded.none { existing ->
                    (live.id > 0L && existing.id == live.id) ||
                        (existing.body == live.body &&
                            existing.isIncoming == live.isIncoming &&
                            kotlin.math.abs(existing.timestamp - live.timestamp) <= 10_000L)
                }
            }
        }
        return if (extras.isEmpty()) loaded else (loaded + extras).sortedBy { it.timestamp }
    }

    private fun handleLiveMessageInserted(event: LiveSmsEvent.MessageInserted) {
        val msg = event.message
        recordRecentLiveMessage(msg)

        val currentChat = _activeChatState.value
        val hasOpenChat = _activeThreadId.value > 0L || _activeThreadAddress.value.isNotBlank()
        val isCurrentlyOpenChat = hasOpenChat && currentChat.matches(msg.threadId, msg.address)

        // A. Inject into active ChatScreen immediately (0ms!) and bump activeChatGen so stale reads cannot overwrite
        if (isCurrentlyOpenChat) {
            activeChatGen.incrementAndGet()
            val alreadyPresent = currentChat.messages.any { existing ->
                (msg.id > 0L && existing.id == msg.id) ||
                    (existing.body == msg.body &&
                        existing.isIncoming == msg.isIncoming &&
                        kotlin.math.abs(existing.timestamp - msg.timestamp) <= 3_000L)
            }
            if (!alreadyPresent) {
                val updatedMessages = currentChat.messages + msg
                val targetThreadId = if (msg.threadId > 0L) msg.threadId else currentChat.threadId
                if (targetThreadId > 0L) {
                    _activeThreadId.value = targetThreadId
                    synchronized(threadMessagesCache) { threadMessagesCache[targetThreadId] = updatedMessages }
                }
                _activeChatState.value = currentChat.copy(
                    threadId = targetThreadId,
                    address = currentChat.address.ifBlank { msg.address },
                    messages = updatedMessages,
                    isLoading = false
                )
            }
            if (msg.isIncoming && !msg.isRead) {
                viewModelScope.launch {
                    smsRepo.markThreadAsRead(msg.threadId, msg.address, emitFullSync = false)
                }
            }
        } else if (msg.threadId > 0L) {
            // Keep cached thread messages up to date so tapping the notification opens with 0ms flash
            synchronized(threadMessagesCache) {
                val cached = threadMessagesCache[msg.threadId]
                if (cached != null && cached.none { it.id == msg.id && msg.id > 0L }) {
                    threadMessagesCache[msg.threadId] = cached + msg
                }
            }
        }

        // B. Immediately inject/promote conversation to index 0 of Inbox / Spam / Blocked (0ms!)
        // Bump conversationsLoadGen so any in-flight pre-SMS query discards its stale snapshot.
        conversationsLoadGen.incrementAndGet()
        val msgVariants = PhoneNumberMatcher.canonicalVariants(msg.address)
        val currentRaw = _rawConversations.value
        val existingIdx = currentRaw.indexOfFirst { conv ->
            (msg.threadId > 0L && conv.threadId == msg.threadId) ||
                conv.address == msg.address ||
                PhoneNumberMatcher.canonicalVariants(conv.address).any { it in msgVariants }
        }
        val existing = if (existingIdx >= 0) currentRaw[existingIdx] else null
        val updatedConv = ConversationItem(
            threadId = if (msg.threadId > 0L) msg.threadId else (existing?.threadId ?: -msg.timestamp),
            address = existing?.address ?: msg.address,
            displayName = event.displayName.ifBlank { existing?.displayName ?: msg.address },
            lastMessage = msg.body,
            timestamp = msg.timestamp,
            unreadCount = if (isCurrentlyOpenChat) 0 else (existing?.unreadCount ?: 0) + event.unreadIncrement,
            messageCount = (existing?.messageCount ?: 0) + 1,
            lastSimSlot = msg.simSlot ?: existing?.lastSimSlot,
            lastSimDisplayName = msg.simDisplayName ?: existing?.lastSimDisplayName,
            lastIsIncoming = msg.isIncoming,
            category = existing?.category ?: ConversationCategory.INBOX,
            matchedRuleId = existing?.matchedRuleId,
            matchedRulePattern = existing?.matchedRulePattern
        )
        val updatedRaw = ArrayList<ConversationItem>(currentRaw.size + 1).apply {
            add(updatedConv)
            for (i in currentRaw.indices) {
                if (i != existingIdx) add(currentRaw[i])
            }
        }
        _rawConversations.value = updatedRaw
        _isLoadingConversations.value = false
        viewModelScope.launch(Dispatchers.IO) {
            smsRepo.saveCachedConversations(updatedRaw)
        }
    }

    private fun handleLiveStatusUpdated(event: LiveSmsEvent.MessageStatusUpdated) {
        val currentChat = _activeChatState.value
        if (currentChat.messages.any { it.id == event.smsId }) {
            activeChatGen.incrementAndGet()
            val patched = currentChat.messages.map { m ->
                if (m.id == event.smsId) {
                    m.copy(
                        type = event.type ?: m.type,
                        status = event.status ?: m.status
                    )
                } else m
            }
            if (currentChat.threadId > 0L) {
                synchronized(threadMessagesCache) { threadMessagesCache[currentChat.threadId] = patched }
            }
            _activeChatState.value = currentChat.copy(messages = patched)
        }
    }

    private suspend fun syncConversationsAndActiveChat() = coroutineScope {
        val currentThread = _activeThreadId.value
        val currentAddr = _activeThreadAddress.value
        // NEVER block active chat reload (~8ms) behind full conversation list scan! Run concurrently.
        if (currentThread > 0L || currentAddr.isNotBlank()) {
            launch { reloadActiveThreadMessages(currentThread, currentAddr) }
        }
        launch { loadRawConversationsInternal() }
    }

    fun refreshSystemState() {
        _isDefaultSmsApp.value = smsRepo.isDefaultSmsApp()
        _hasSmsPermission.value = smsRepo.hasReadSmsPermission()
        _activeSims.value = simManager.getActiveSims()
        // Keep bulk contacts RAM index warm (refreshes automatically every 5 min) so onResume never stalls!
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
        // Guard against an older slower query overwriting a newer snapshot or live SMS injection
        if (myGen == conversationsLoadGen.get()) {
            _rawConversations.value = fresh
            _isLoadingConversations.value = false
            viewModelScope.launch(Dispatchers.IO) {
                smsRepo.saveCachedConversations(fresh)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun allocateChatSessionId(): Long = chatSessionCounter.incrementAndGet()

    /**
     * Synchronously prepares cached messages before navigating to ChatScreen so the first frame
     * never flashes a previous conversation.
     */
    fun prepareThread(threadId: Long, address: String) {
        val current = _activeChatState.value
        if (current.matches(threadId, address) && current.messages.isNotEmpty()) return
        val cached = if (threadId > 0L) synchronized(threadMessagesCache) { threadMessagesCache[threadId] } else null
        val initial = mergeRecentLiveMessages(threadId, address, cached.orEmpty())
        _activeChatState.value = ActiveChatState(
            threadId = threadId,
            address = address,
            messages = initial,
            isLoading = initial.isEmpty()
        )
    }

    fun openThread(threadId: Long, address: String, sessionId: Long = activeChatSessionId) {
        if (sessionId > 0L) {
            activeChatSessionId = sessionId
        }
        val existingState = _activeChatState.value
        val sameThread = existingState.matches(threadId, address)
        _activeThreadId.value = if (threadId > 0L) threadId else existingState.threadId.takeIf { sameThread } ?: threadId
        _activeThreadAddress.value = address.ifBlank { if (sameThread) existingState.address else "" }

        // Keep existing or cached messages immediately; never flash a different conversation!
        val cached = if (threadId > 0L) synchronized(threadMessagesCache) { threadMessagesCache[threadId] } else null
        val baseMessages = when {
            sameThread && existingState.messages.isNotEmpty() -> existingState.messages
            !cached.isNullOrEmpty() -> cached
            else -> emptyList()
        }
        val mergedInitial = mergeRecentLiveMessages(threadId, address, baseMessages)
        _activeChatState.value = ActiveChatState(
            threadId = _activeThreadId.value,
            address = _activeThreadAddress.value,
            messages = mergedInitial,
            isLoading = mergedInitial.isEmpty()
        )

        // Optimistically clear unread badge in raw conversation list
        val addrVariants = if (address.isNotBlank()) PhoneNumberMatcher.canonicalVariants(address) else emptySet()
        _rawConversations.value = _rawConversations.value.map { conv ->
            val matched = (threadId > 0L && conv.threadId == threadId) ||
                (address.isNotBlank() && (conv.address == address ||
                    PhoneNumberMatcher.canonicalVariants(conv.address).any { it in addrVariants }))
            if (matched && conv.unreadCount > 0) conv.copy(unreadCount = 0) else conv
        }

        loadThreadJob?.cancel()
        loadThreadJob = viewModelScope.launch {
            val resolvedThreadId = if (threadId > 0L) threadId else smsRepo.getOrCreateThreadId(address)
            if (sessionId > 0L && activeChatSessionId != sessionId) return@launch
            if (resolvedThreadId > 0L) {
                _activeThreadId.value = resolvedThreadId
            }

            val loadedFromDb = smsRepo.loadMessagesForThread(resolvedThreadId, address)
            val merged = mergeRecentLiveMessages(resolvedThreadId, address, loadedFromDb)
            val finalThreadId = merged.lastOrNull { it.threadId > 0L }?.threadId
                ?: resolvedThreadId
            val finalAddress = address.ifBlank { merged.lastOrNull { it.address.isNotBlank() }?.address.orEmpty() }

            if (sessionId <= 0L || activeChatSessionId == sessionId) {
                if (finalThreadId > 0L) {
                    _activeThreadId.value = finalThreadId
                    synchronized(threadMessagesCache) { threadMessagesCache[finalThreadId] = merged }
                }
                if (finalAddress.isNotBlank()) {
                    _activeThreadAddress.value = finalAddress
                }
                _activeChatState.value = ActiveChatState(
                    threadId = finalThreadId,
                    address = finalAddress,
                    messages = merged,
                    isLoading = false
                )
            }

            if (finalThreadId > 0L || finalAddress.isNotBlank()) {
                smsRepo.markThreadAsRead(finalThreadId, finalAddress, emitFullSync = false)
                notificationManager.cancelForThread(finalThreadId, finalAddress)
            }
        }
    }

    private suspend fun reloadActiveThreadMessages(threadId: Long, address: String) {
        val capturedSessionId = activeChatSessionId
        if (capturedSessionId <= 0L) return
        val loadedFromDb = smsRepo.loadMessagesForThread(threadId, address)
        val merged = mergeRecentLiveMessages(threadId, address, loadedFromDb)
        val stillSameChat = activeChatSessionId == capturedSessionId && (
            _activeChatState.value.matches(threadId, address) ||
                _activeThreadId.value == threadId ||
                (address.isNotBlank() && _activeThreadAddress.value == address)
            )

        if (stillSameChat) {
            val finalThreadId = merged.lastOrNull { it.threadId > 0L }?.threadId ?: threadId
            val finalAddress = address.ifBlank { merged.lastOrNull { it.address.isNotBlank() }?.address.orEmpty() }
            if (finalThreadId > 0L) {
                synchronized(threadMessagesCache) { threadMessagesCache[finalThreadId] = merged }
            }
            _activeChatState.value = ActiveChatState(
                threadId = finalThreadId,
                address = finalAddress,
                messages = merged,
                isLoading = false
            )
        }
    }

    fun closeThread(sessionId: Long) {
        // Ownership check: a disposed older ChatScreen composable can NEVER wipe a newer ChatScreen!
        if (sessionId <= 0L || activeChatSessionId != sessionId) {
            return
        }
        loadThreadJob?.cancel()
        activeChatGen.incrementAndGet()
        activeChatSessionId = 0L
        _activeThreadId.value = -1L
        _activeThreadAddress.value = ""
        _activeChatState.value = ActiveChatState()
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
