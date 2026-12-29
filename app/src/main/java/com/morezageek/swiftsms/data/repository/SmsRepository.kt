package com.morezageek.swiftsms.data.repository

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.morezageek.swiftsms.data.local.AppDatabase
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import com.morezageek.swiftsms.data.local.MessageSimMetaEntity
import com.morezageek.swiftsms.data.model.ContactSuggestion
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.data.model.ConversationItem
import com.morezageek.swiftsms.data.model.SearchMessageResult
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.model.SmsMessageItem
import com.morezageek.swiftsms.data.model.toConversationCategory
import com.morezageek.swiftsms.data.sim.SimManager
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

sealed interface LiveSmsEvent {
    data class MessageInserted(
        val message: SmsMessageItem,
        val displayName: String,
        val unreadIncrement: Int
    ) : LiveSmsEvent

    data class MessageStatusUpdated(
        val smsId: Long,
        val type: Int?,
        val status: Int?
    ) : LiveSmsEvent

    data object FullSyncRequested : LiveSmsEvent
}

class SmsRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val simManager: SimManager
) {
    private val contactNameCache = ConcurrentHashMap<String, String>()
    @Volatile
    private var bulkContactsByNormalized: Map<String, String> = emptyMap()
    @Volatile
    private var bulkContactsByLast10: Map<String, String> = emptyMap()
    @Volatile
    private var bulkContactsLoadedAt: Long = 0L
    private val contactsLoadLock = Any()

    // Instant 0ms in-process event bus so incoming/outgoing/status/read/delete events
    // hit ChatScreen & Inbox at the exact same millisecond as the notification (zero DB scan wait!).
    private val _liveSmsEvents = MutableSharedFlow<LiveSmsEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val liveSmsEvents: SharedFlow<LiveSmsEvent> = _liveSmsEvents.asSharedFlow()

    fun notifyLocalSmsChanged() {
        _liveSmsEvents.tryEmit(LiveSmsEvent.FullSyncRequested)
    }

    private fun notifyProviderChanged(event: LiveSmsEvent = LiveSmsEvent.FullSyncRequested) {
        _liveSmsEvents.tryEmit(event)
        runCatching {
            context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
            context.contentResolver.notifyChange(Telephony.MmsSms.CONTENT_URI, null)
        }
    }

    fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun isDefaultSmsApp(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                return true
            }
        }
        return Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    }

    /**
     * Emits whenever Android's SMS / MMS-SMS content provider changes.
     */
    fun observeSmsChanges(): Flow<Long> = callbackFlow {
        trySend(System.currentTimeMillis())
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(System.currentTimeMillis())
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                observer
            )
            context.contentResolver.registerContentObserver(
                Telephony.MmsSms.CONTENT_URI,
                true,
                observer
            )
        } catch (_: SecurityException) {
            // Permission not granted yet
        }
        awaitClose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    suspend fun loadConversations(rules: List<FilterRuleEntity>): List<ConversationItem> =
        withContext(Dispatchers.IO) {
            if (!hasReadSmsPermission()) return@withContext emptyList()

            // Bulk-load all contacts in ONE single query (~20ms once per 5 min) instead of 400+ IPC queries!
            ensureBulkContactsLoaded()

            val sims = simManager.getActiveSims()
            val simsBySubId = sims.associateBy { it.subscriptionId }

            val projection = arrayOf(
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.READ,
                Telephony.Sms.SUBSCRIPTION_ID
            )

            data class ThreadAcc(
                val threadId: Long,
                val address: String,
                val lastBody: String,
                val lastDate: Long,
                val lastIsIncoming: Boolean,
                val lastSimSlot: Int?,
                val lastSimName: String?,
                var unreadCount: Int,
                var messageCount: Int
            )

            val threads = LinkedHashMap<Long, ThreadAcc>(128)

            try {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                    val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                    val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                    val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                    while (cursor.moveToNext()) {
                        val threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else -1L
                        val address = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                        if (threadId <= 0L && address.isBlank()) continue

                        val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                        val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
                        val isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true

                        val existing = threads[threadId]
                        if (existing == null) {
                            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                            val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                            val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1
                            val activeSim = simsBySubId[subId]
                            threads[threadId] = ThreadAcc(
                                threadId = threadId,
                                address = address.ifBlank { "Unknown" },
                                lastBody = body,
                                lastDate = date,
                                lastIsIncoming = isIncoming,
                                lastSimSlot = activeSim?.slotNumber,
                                lastSimName = activeSim?.let { it.carrierName.ifBlank { it.displayName } },
                                unreadCount = if (isIncoming && !isRead) 1 else 0,
                                messageCount = 1
                            )
                        } else {
                            existing.messageCount += 1
                            if (isIncoming && !isRead) {
                                existing.unreadCount += 1
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }

            val compiledRules = if (rules.isEmpty()) emptyList() else PhoneNumberMatcher.compileRules(rules)
            threads.values.map { acc ->
                val matchedRule = if (compiledRules.isEmpty()) null else PhoneNumberMatcher.findMatchingCompiledRule(acc.address, compiledRules)
                val category = matchedRule?.category?.toConversationCategory()
                    ?: ConversationCategory.INBOX
                ConversationItem(
                    threadId = acc.threadId,
                    address = acc.address,
                    displayName = resolveContactName(acc.address),
                    lastMessage = acc.lastBody,
                    timestamp = acc.lastDate,
                    unreadCount = acc.unreadCount,
                    messageCount = acc.messageCount,
                    lastSimSlot = acc.lastSimSlot,
                    lastSimDisplayName = acc.lastSimName,
                    lastIsIncoming = acc.lastIsIncoming,
                    category = category,
                    matchedRuleId = matchedRule?.id,
                    matchedRulePattern = matchedRule?.pattern
                )
            }
        }

    suspend fun loadMessagesForThread(threadId: Long, fallbackAddress: String? = null): List<SmsMessageItem> =
        withContext(Dispatchers.IO) {
            if (!hasReadSmsPermission()) return@withContext emptyList()

            val sims = simManager.getActiveSims()
            val simsBySubId = sims.associateBy { it.subscriptionId }
            val recentSimMeta = runCatching { db.messageSimMetaDao().getRecent() }.getOrDefault(emptyList())
            val simMetaBySmsId = recentSimMeta.filter { it.smsId > 0 }.associateBy { it.smsId }

            fun queryMessages(selection: String, selectionArgs: Array<String>): List<SmsMessageItem> {
                val projection = arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.TYPE,
                    Telephony.Sms.READ,
                    Telephony.Sms.STATUS,
                    Telephony.Sms.SUBSCRIPTION_ID
                )
                val list = ArrayList<SmsMessageItem>()
                try {
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        projection,
                        selection,
                        selectionArgs,
                        "${Telephony.Sms.DATE} ASC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                        val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                        val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                        val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                        val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                        val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                        val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                        val statusIdx = cursor.getColumnIndex(Telephony.Sms.STATUS)
                        val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                        while (cursor.moveToNext()) {
                            val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                            val tId = if (threadIdx >= 0) cursor.getLong(threadIdx) else threadId
                            val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else fallbackAddress.orEmpty()
                            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                            val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                            val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                            val isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else Telephony.Sms.STATUS_NONE
                            val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1

                            val (slot, simName) = resolveSimForMessage(
                                smsId = id,
                                address = addr,
                                timestamp = date,
                                subId = subId,
                                simsBySubId = simsBySubId,
                                simMetaBySmsId = simMetaBySmsId,
                                recentSimMeta = recentSimMeta,
                                activeSims = sims
                            )

                            list.add(
                                SmsMessageItem(
                                    id = id,
                                    threadId = tId,
                                    address = addr,
                                    body = body,
                                    timestamp = date,
                                    isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                                    isRead = isRead,
                                    type = type,
                                    status = status,
                                    subscriptionId = subId,
                                    simSlot = slot,
                                    simDisplayName = simName
                                )
                            )
                        }
                    }
                } catch (_: Exception) {
                    return emptyList()
                }
                return list
            }

            // 1. Primary query by threadId
            if (threadId > 0L) {
                val byThread = queryMessages(
                    selection = "${Telephony.Sms.THREAD_ID} = ?",
                    selectionArgs = arrayOf(threadId.toString())
                )
                if (byThread.isNotEmpty()) return@withContext byThread
            }

            // 2. Fallback query by canonical address variants (+98 / 98 / 09 / raw)
            if (!fallbackAddress.isNullOrBlank()) {
                val candidates = linkedSetOf(fallbackAddress.trim()).apply {
                    addAll(PhoneNumberMatcher.canonicalVariants(fallbackAddress))
                }.filter { it.isNotBlank() }
                if (candidates.isNotEmpty()) {
                    val placeholders = candidates.joinToString(",") { "?" }
                    val byAddr = queryMessages(
                        selection = "${Telephony.Sms.ADDRESS} IN ($placeholders)",
                        selectionArgs = candidates.toTypedArray()
                    )
                    if (byAddr.isNotEmpty()) {
                        // If Telephony assigned a different real threadId, load the full thread so both sides appear
                        val discoveredThreadId = byAddr.lastOrNull { it.threadId > 0L }?.threadId ?: -1L
                        if (discoveredThreadId > 0L && discoveredThreadId != threadId) {
                            val fullThread = queryMessages(
                                selection = "${Telephony.Sms.THREAD_ID} = ?",
                                selectionArgs = arrayOf(discoveredThreadId.toString())
                            )
                            if (fullThread.isNotEmpty()) return@withContext fullThread
                        }
                        return@withContext byAddr
                    }
                }
            }

            emptyList()
        }

    private fun resolveSimForMessage(
        smsId: Long,
        address: String,
        timestamp: Long,
        subId: Int,
        simsBySubId: Map<Int, SimInfo>,
        simMetaBySmsId: Map<Long, MessageSimMetaEntity>,
        recentSimMeta: List<MessageSimMetaEntity>,
        activeSims: List<SimInfo>
    ): Pair<Int?, String?> {
        // 1. Direct match from Android's Telephony.Sms.SUBSCRIPTION_ID
        val activeSim = simsBySubId[subId]
        if (activeSim != null) {
            return activeSim.slotNumber to (activeSim.carrierName.ifBlank { activeSim.displayName })
        }

        // 2. Match from local Room SIM cache by SMS ID
        val byId = simMetaBySmsId[smsId]
        if (byId != null) {
            return byId.simSlot to byId.simDisplayName.ifBlank { null }
        }

        // 3. Match from local Room SIM cache by normalized address + near timestamp
        val normAddr = PhoneNumberMatcher.normalize(address)
        val near = recentSimMeta.firstOrNull {
            it.normalizedAddress == normAddr && kotlin.math.abs(it.timestamp - timestamp) <= 15_000L
        }
        if (near != null) {
            return near.simSlot to near.simDisplayName.ifBlank { null }
        }

        // 4. Fallback heuristic if subId is 1 or 2 or single SIM device
        if (subId in 1..2 && activeSims.size <= 2) {
            val bySlot = activeSims.firstOrNull { it.slotNumber == subId }
            if (bySlot != null) {
                return bySlot.slotNumber to (bySlot.carrierName.ifBlank { bySlot.displayName })
            }
        }
        if (activeSims.size == 1) {
            val only = activeSims.first()
            return only.slotNumber to (only.carrierName.ifBlank { only.displayName })
        }
        return null to null
    }

    /**
     * Loads all device phone contacts in a single fast query (~20ms) and caches them in RAM for 5 minutes.
     * Eliminates the N+1 PhoneLookup IPC bottleneck that previously added 3–4 seconds to Inbox loading!
     */
    private fun ensureBulkContactsLoaded(force: Boolean = false) {
        if (!hasContactsPermission()) return
        val now = System.currentTimeMillis()
        if (!force && bulkContactsLoadedAt > 0L && (now - bulkContactsLoadedAt) < CONTACTS_CACHE_TTL_MS) {
            return
        }
        synchronized(contactsLoadLock) {
            val checkNow = System.currentTimeMillis()
            if (!force && bulkContactsLoadedAt > 0L && (checkNow - bulkContactsLoadedAt) < CONTACTS_CACHE_TTL_MS) {
                return
            }
            val exactMap = HashMap<String, String>(512)
            val suffixMap = HashMap<String, String>(512)
            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.NUMBER,
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val number = cursor.getString(0) ?: continue
                        val name = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                        val digits = extractDigits(number)
                        if (digits.isNotEmpty()) {
                            exactMap.putIfAbsent(digits, name)
                            if (digits.length >= 10) {
                                suffixMap.putIfAbsent(digits.takeLast(10), name)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep existing maps on error
            }
            bulkContactsByNormalized = exactMap
            bulkContactsByLast10 = suffixMap
            bulkContactsLoadedAt = System.currentTimeMillis()
            contactNameCache.clear()
        }
    }

    private fun extractDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
            }
        }
        return sb.toString()
    }

    fun resolveContactName(address: String): String {
        if (address.isBlank()) return ""
        contactNameCache[address]?.let { return it }
        if (!hasContactsPermission()) return address

        ensureBulkContactsLoaded()

        val digits = extractDigits(address)
        val resolved = if (digits.isNotEmpty()) {
            bulkContactsByNormalized[digits]
                ?: (if (digits.length >= 10) bulkContactsByLast10[digits.takeLast(10)] else null)
                ?: address
        } else {
            address
        }

        contactNameCache[address] = resolved
        return resolved
    }

    suspend fun searchContacts(query: String): List<ContactSuggestion> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission() || query.isBlank()) return@withContext emptyList()
        val results = ArrayList<ContactSuggestion>()
        val seen = HashSet<String>()
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection =
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
                    "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
            val like = "%${query.trim()}%"
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                arrayOf(like, like),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext() && results.size < 25) {
                    val name = cursor.getString(0).orEmpty()
                    val number = cursor.getString(1).orEmpty().trim()
                    val key = "${name}|${PhoneNumberMatcher.normalize(number)}"
                    if (number.isNotBlank() && seen.add(key)) {
                        results.add(ContactSuggestion(name = name.ifBlank { number }, phoneNumber = number))
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore contact query errors
        }
        results
    }

    suspend fun getOrCreateThreadId(address: String): Long = withContext(Dispatchers.IO) {
        try {
            Telephony.Threads.getOrCreateThreadId(context, address)
        } catch (_: Exception) {
            // Fallback query existing thread by address
            findThreadIdByAddress(address)
        }
    }

    private fun findThreadIdByAddress(address: String): Long {
        if (!hasReadSmsPermission() || address.isBlank()) return -1L
        val candidates = linkedSetOf(address.trim()).apply {
            addAll(PhoneNumberMatcher.canonicalVariants(address))
        }.filter { it.isNotBlank() }
        if (candidates.isEmpty()) return -1L
        val placeholders = candidates.joinToString(",") { "?" }
        return try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.ADDRESS} IN ($placeholders)",
                candidates.toTypedArray(),
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun queryThreadIdForInsertedRow(uri: Uri?, insertedId: Long): Long {
        if (uri != null) {
            val fromUri = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(Telephony.Sms.THREAD_ID),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else -1L
                } ?: -1L
            }.getOrDefault(-1L)
            if (fromUri > 0L) return fromUri
        }
        if (insertedId > 0L) {
            val fromId = runCatching {
                context.contentResolver.query(
                    Uri.withAppendedPath(Telephony.Sms.CONTENT_URI, insertedId.toString()),
                    arrayOf(Telephony.Sms.THREAD_ID),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else -1L
                } ?: -1L
            }.getOrDefault(-1L)
            if (fromId > 0L) return fromId
        }
        return -1L
    }

    suspend fun insertIncomingSms(
        address: String,
        body: String,
        timestamp: Long,
        subscriptionId: Int,
        simSlot: Int?,
        simDisplayName: String?,
        markAsRead: Boolean = false,
        dateSent: Long = timestamp,
        forceInsert: Boolean = false
    ): Pair<Long, Long> = withContext(Dispatchers.IO) {
        var insertedId = -1L
        var threadId = getOrCreateThreadId(address)

        if (forceInsert || isDefaultSmsApp()) {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.DATE_SENT, dateSent)
                put(Telephony.Sms.READ, if (markAsRead) 1 else 0)
                put(Telephony.Sms.SEEN, if (markAsRead) 1 else 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (subscriptionId >= 0) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                }
            }
            val uri = runCatching {
                context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            }.getOrNull()
            insertedId = uri?.lastPathSegment?.toLongOrNull() ?: -1L
            val providerThreadId = queryThreadIdForInsertedRow(uri, insertedId)
            if (providerThreadId > 0L) {
                threadId = providerThreadId
            }
        }

        if (simSlot != null) {
            runCatching {
                db.messageSimMetaDao().insert(
                    MessageSimMetaEntity(
                        smsId = insertedId,
                        normalizedAddress = PhoneNumberMatcher.normalize(address),
                        timestamp = timestamp,
                        subscriptionId = subscriptionId,
                        simSlot = simSlot,
                        simDisplayName = simDisplayName.orEmpty()
                    )
                )
            }
        }

        val resolvedDisplayName = resolveContactName(address)
        val liveMessage = SmsMessageItem(
            id = if (insertedId > 0L) insertedId else -timestamp,
            threadId = threadId,
            address = address,
            body = body,
            timestamp = timestamp,
            isIncoming = true,
            isRead = markAsRead,
            type = Telephony.Sms.MESSAGE_TYPE_INBOX,
            status = Telephony.Sms.STATUS_NONE,
            subscriptionId = subscriptionId,
            simSlot = simSlot,
            simDisplayName = simDisplayName
        )
        notifyProviderChanged(
            LiveSmsEvent.MessageInserted(
                message = liveMessage,
                displayName = resolvedDisplayName,
                unreadIncrement = if (markAsRead) 0 else 1
            )
        )
        insertedId to threadId
    }

    suspend fun insertOutgoingSms(
        address: String,
        body: String,
        timestamp: Long,
        subscriptionId: Int,
        simSlot: Int?,
        simDisplayName: String?,
        type: Int = Telephony.Sms.MESSAGE_TYPE_OUTBOX,
        initialStatus: Int = Telephony.Sms.STATUS_PENDING
    ): Long = withContext(Dispatchers.IO) {
        var insertedId = -1L
        var threadId = getOrCreateThreadId(address)
        if (isDefaultSmsApp()) {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.STATUS, initialStatus)
                if (subscriptionId >= 0) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                }
            }
            val uri = runCatching {
                context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
            }.getOrNull()
            insertedId = uri?.lastPathSegment?.toLongOrNull() ?: -1L
            val providerThreadId = queryThreadIdForInsertedRow(uri, insertedId)
            if (providerThreadId > 0L) {
                threadId = providerThreadId
            }
        }
        if (simSlot != null) {
            runCatching {
                db.messageSimMetaDao().insert(
                    MessageSimMetaEntity(
                        smsId = insertedId,
                        normalizedAddress = PhoneNumberMatcher.normalize(address),
                        timestamp = timestamp,
                        subscriptionId = subscriptionId,
                        simSlot = simSlot,
                        simDisplayName = simDisplayName.orEmpty()
                    )
                )
            }
        }
        val liveMessage = SmsMessageItem(
            id = if (insertedId > 0L) insertedId else -timestamp,
            threadId = threadId,
            address = address,
            body = body,
            timestamp = timestamp,
            isIncoming = false,
            isRead = true,
            type = type,
            status = initialStatus,
            subscriptionId = subscriptionId,
            simSlot = simSlot,
            simDisplayName = simDisplayName
        )
        notifyProviderChanged(
            LiveSmsEvent.MessageInserted(
                message = liveMessage,
                displayName = resolveContactName(address),
                unreadIncrement = 0
            )
        )
        insertedId
    }

    suspend fun updateMessageTypeAndStatus(smsId: Long, type: Int? = null, status: Int? = null) =
        withContext(Dispatchers.IO) {
            if (smsId <= 0L || !isDefaultSmsApp()) return@withContext
            val values = ContentValues().apply {
                if (type != null) put(Telephony.Sms.TYPE, type)
                if (status != null) put(Telephony.Sms.STATUS, status)
            }
            if (values.size() > 0) {
                val updated = runCatching {
                    context.contentResolver.update(
                        Uri.withAppendedPath(Telephony.Sms.CONTENT_URI, smsId.toString()),
                        values,
                        null,
                        null
                    )
                }.getOrDefault(0)
                if (updated > 0) {
                    notifyProviderChanged(
                        LiveSmsEvent.MessageStatusUpdated(
                            smsId = smsId,
                            type = type,
                            status = status
                        )
                    )
                }
            }
        }

    suspend fun markThreadAsRead(
        threadId: Long,
        address: String? = null,
        emitFullSync: Boolean = true
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (threadId <= 0L && address.isNullOrBlank()) return@withContext false
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            var updated = 0
            if (threadId > 0L) {
                updated += runCatching {
                    context.contentResolver.update(
                        Telephony.Sms.CONTENT_URI,
                        values,
                        "${Telephony.Sms.THREAD_ID} = ? AND (${Telephony.Sms.READ} = 0 OR ${Telephony.Sms.READ} IS NULL OR ${Telephony.Sms.SEEN} = 0)",
                        arrayOf(threadId.toString())
                    )
                }.getOrDefault(0)

                if (updated == 0) {
                    updated += runCatching {
                        context.contentResolver.update(
                            Telephony.Sms.Inbox.CONTENT_URI,
                            values,
                            "${Telephony.Sms.THREAD_ID} = ?",
                            arrayOf(threadId.toString())
                        )
                    }.getOrDefault(0)
                }
            }

            if (updated == 0 && !address.isNullOrBlank()) {
                updated += runCatching {
                    context.contentResolver.update(
                        Telephony.Sms.Inbox.CONTENT_URI,
                        values,
                        "${Telephony.Sms.ADDRESS} = ?",
                        arrayOf(address)
                    )
                }.getOrDefault(0)
            }

            if (updated > 0 && emitFullSync) {
                notifyProviderChanged()
            }
            updated > 0
        }

    suspend fun deleteMessage(smsId: Long): Boolean = withContext(Dispatchers.IO) {
        if (smsId <= 0L || !isDefaultSmsApp()) return@withContext false
        val deleted = runCatching {
            context.contentResolver.delete(
                Uri.withAppendedPath(Telephony.Sms.CONTENT_URI, smsId.toString()),
                null,
                null
            ) > 0
        }.getOrDefault(false)
        if (deleted) notifyProviderChanged()
        deleted
    }

    suspend fun deleteThread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        if (threadId <= 0L || !isDefaultSmsApp()) return@withContext false
        val deleted = runCatching {
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString())
            ) > 0
        }.getOrDefault(false)
        if (deleted) notifyProviderChanged()
        deleted
    }

    suspend fun searchAllMessages(
        query: String,
        rules: List<FilterRuleEntity>,
        limit: Int = 120
    ): List<SearchMessageResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (!hasReadSmsPermission() || trimmed.isBlank()) return@withContext emptyList()

        val latinQuery = PhoneNumberMatcher.toLatinDigits(trimmed)
        val sims = simManager.getActiveSims()
        val simsBySubId = sims.associateBy { it.subscriptionId }
        val recentSimMeta = runCatching { db.messageSimMetaDao().getRecent() }.getOrDefault(emptyList())
        val simMetaBySmsId = recentSimMeta.filter { it.smsId > 0 }.associateBy { it.smsId }

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )

        val likeRaw = "%$trimmed%"
        val likeLatin = "%$latinQuery%"
        val selection =
            "${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.BODY} LIKE ? OR " +
                "${Telephony.Sms.ADDRESS} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?"
        val selectionArgs = arrayOf(likeRaw, likeLatin, likeRaw, likeLatin)

        val results = ArrayList<SearchMessageResult>()
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                while (cursor.moveToNext() && results.size < limit) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else -1L
                    val address = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1

                    val (slot, simName) = resolveSimForMessage(
                        smsId = id,
                        address = address,
                        timestamp = date,
                        subId = subId,
                        simsBySubId = simsBySubId,
                        simMetaBySmsId = simMetaBySmsId,
                        recentSimMeta = recentSimMeta,
                        activeSims = sims
                    )
                    val category = PhoneNumberMatcher.classifyAddress(address, rules)
                    results.add(
                        SearchMessageResult(
                            messageId = id,
                            threadId = threadId,
                            address = address,
                            displayName = resolveContactName(address),
                            body = body,
                            timestamp = date,
                            isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            simSlot = slot,
                            simDisplayName = simName,
                            category = category
                        )
                    )
                }
            }
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        results
    }

    suspend fun loadCachedConversations(): List<ConversationItem> = withContext(Dispatchers.IO) {
        runCatching {
            db.cachedConversationDao().getAll().map { e ->
                ConversationItem(
                    threadId = e.threadId,
                    address = e.address,
                    displayName = e.displayName,
                    lastMessage = e.lastMessage,
                    timestamp = e.timestamp,
                    unreadCount = e.unreadCount,
                    messageCount = e.messageCount,
                    lastSimSlot = e.lastSimSlot,
                    lastSimDisplayName = e.lastSimDisplayName,
                    lastIsIncoming = e.lastIsIncoming,
                    category = ConversationCategory.INBOX
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveCachedConversations(items: List<ConversationItem>) = withContext(Dispatchers.IO) {
        runCatching {
            val entities = items.map { c ->
                com.morezageek.swiftsms.data.local.CachedConversationEntity(
                    threadId = c.threadId,
                    address = c.address,
                    displayName = c.displayName,
                    lastMessage = c.lastMessage,
                    timestamp = c.timestamp,
                    unreadCount = c.unreadCount,
                    messageCount = c.messageCount,
                    lastSimSlot = c.lastSimSlot,
                    lastSimDisplayName = c.lastSimDisplayName,
                    lastIsIncoming = c.lastIsIncoming
                )
            }
            db.cachedConversationDao().replaceAll(entities)
        }
    }

    fun clearContactCache() {
        contactNameCache.clear()
        bulkContactsLoadedAt = 0L
    }

    companion object {
        private const val CONTACTS_CACHE_TTL_MS = 5 * 60 * 1000L
    }
}
