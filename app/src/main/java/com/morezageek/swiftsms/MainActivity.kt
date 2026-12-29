package com.morezageek.swiftsms

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.ui.screens.AppearanceSettingsScreen
import com.morezageek.swiftsms.ui.screens.ChangelogScreen
import com.morezageek.swiftsms.ui.screens.ChatScreen
import com.morezageek.swiftsms.ui.screens.ConversationListScreen
import com.morezageek.swiftsms.ui.screens.DualSimSettingsScreen
import com.morezageek.swiftsms.ui.screens.FilterRulesScreen
import com.morezageek.swiftsms.ui.screens.NewMessageScreen
import com.morezageek.swiftsms.ui.screens.NotificationSettingsScreen
import com.morezageek.swiftsms.ui.screens.SettingsHomeScreen
import com.morezageek.swiftsms.ui.screens.UpdateScreen
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.ui.theme.SwiftSmsTheme
import com.morezageek.swiftsms.ui.viewmodel.MainViewModel
import com.morezageek.swiftsms.updater.UpdateStatus
import java.io.File

private sealed interface PendingNavigationEvent {
    data class OpenThread(
        val threadId: Long,
        val address: String,
        val eventId: Long = System.nanoTime()
    ) : PendingNavigationEvent

    data class OpenCompose(
        val recipient: String,
        val body: String,
        val eventId: Long = System.nanoTime()
    ) : PendingNavigationEvent
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val pendingNavEvent = mutableStateOf<PendingNavigationEvent?>(null)
    private var pendingInstallApk: File? = null

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemState()
    }

    private val defaultSmsRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemState()
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri == null) {
                viewModel.setNotificationSoundEnabled(false)
            } else {
                val ringtone = RingtoneManager.getRingtone(this, uri)
                val title = ringtone?.getTitle(this).orEmpty()
                viewModel.setNotificationSound(uri.toString(), title)
            }
        }
    }

    private val unknownSourcesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val apk = pendingInstallApk
        if (apk != null && apk.exists() && viewModel.updateRepo.canRequestPackageInstalls()) {
            pendingInstallApk = null
            startActivity(viewModel.updateRepo.createInstallApkIntent(apk))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        if (!viewModel.hasSmsPermission.value) {
            requestRequiredPermissions()
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SwiftSmsTheme(settings = settings) {
                SwiftSmsApp(
                    viewModel = viewModel,
                    pendingEvent = pendingNavEvent.value,
                    onConsumePendingEvent = { pendingNavEvent.value = null },
                    onRequestPermissions = { requestRequiredPermissions() },
                    onRequestDefaultSms = { requestDefaultSmsApp() },
                    onPickRingtone = { launchRingtonePicker() },
                    onOpenSystemChannelSettings = { openNotificationChannelSettings() },
                    onInstallApk = { file -> triggerApkInstall(file) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_CONVERSATION, false)) {
            val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
            val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
            if (threadId > 0L || address.isNotBlank()) {
                pendingNavEvent.value = PendingNavigationEvent.OpenThread(threadId, address)
                return
            }
        }

        when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> {
                val data = intent.data
                val recipient = data?.schemeSpecificPart
                    ?.substringBefore("?")
                    ?.let { Uri.decode(it) }
                    .orEmpty()
                val body = intent.getStringExtra("sms_body")
                    ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: ""
                if (recipient.isNotBlank() || body.isNotBlank()) {
                    pendingNavEvent.value = PendingNavigationEvent.OpenCompose(recipient, body)
                }
            }
        }
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionsLauncher.launch(perms.toTypedArray())
    }

    private fun requestDefaultSmsApp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_SMS)
            ) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                defaultSmsRoleLauncher.launch(intent)
                return
            }
        }
        val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
            putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
        }
        runCatching { defaultSmsRoleLauncher.launch(intent) }
    }

    private fun launchRingtonePicker() {
        val currentUri = viewModel.settings.value.notificationSoundUri
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
        }
        runCatching { ringtonePickerLauncher.launch(intent) }
    }

    private fun openNotificationChannelSettings() {
        val channelId = viewModel.notificationManager.ensureNotificationChannel(viewModel.settings.value)
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        }
        runCatching { startActivity(intent) }
    }

    private fun triggerApkInstall(apkFile: File) {
        if (!apkFile.exists()) return
        if (!viewModel.updateRepo.canRequestPackageInstalls()) {
            pendingInstallApk = apkFile
            val isPersian = viewModel.settings.value.isPersian
            viewModel.showMessage(
                if (isPersian) "مجوز نصب از منابع ناشناس را فعال کنید" else "Allow installing unknown apps to continue"
            )
            runCatching {
                unknownSourcesLauncher.launch(viewModel.updateRepo.createUnknownSourcesSettingsIntent())
            }
        } else {
            runCatching {
                startActivity(viewModel.updateRepo.createInstallApkIntent(apkFile))
            }
        }
    }

    companion object {
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_OPEN_CONVERSATION = "extra_open_conversation"
    }
}

private object Routes {
    const val INBOX = "inbox"
    const val SPAM = "spam"
    const val BLOCKED = "blocked"
    const val SETTINGS = "settings"
    const val CHAT = "chat/{threadId}?address={address}&highlightId={highlightId}"
    const val NEW_MESSAGE = "new_message?recipient={recipient}&body={body}"
    const val APPEARANCE = "settings/appearance"
    const val NOTIFICATIONS = "settings/notifications"
    const val DUAL_SIM = "settings/dual_sim"
    const val FILTER_RULES = "settings/filter_rules"
    const val UPDATES = "settings/updates"
    const val CHANGELOG = "settings/changelog"

    fun chat(threadId: Long, address: String, highlightId: Long? = null): String {
        val encAddr = Uri.encode(address)
        val hl = highlightId ?: -1L
        return "chat/$threadId?address=$encAddr&highlightId=$hl"
    }

    fun newMessage(recipient: String = "", body: String = ""): String {
        return "new_message?recipient=${Uri.encode(recipient)}&body=${Uri.encode(body)}"
    }
}

@Composable
private fun SwiftSmsApp(
    viewModel: MainViewModel,
    pendingEvent: PendingNavigationEvent?,
    onConsumePendingEvent: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onPickRingtone: () -> Unit,
    onOpenSystemChannelSettings: () -> Unit,
    onInstallApk: (File) -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val strings = remember(settings.isPersian) { AppStrings(settings.isPersian) }

    val allConversations by viewModel.allConversations.collectAsStateWithLifecycle()
    val inboxConversations by viewModel.inboxConversations.collectAsStateWithLifecycle()
    val spamConversations by viewModel.spamConversations.collectAsStateWithLifecycle()
    val blockedConversations by viewModel.blockedConversations.collectAsStateWithLifecycle()
    val filterRules by viewModel.filterRules.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val isDefaultSmsApp by viewModel.isDefaultSmsApp.collectAsStateWithLifecycle()
    val hasSmsPermission by viewModel.hasSmsPermission.collectAsStateWithLifecycle()
    val isLoadingConversations by viewModel.isLoadingConversations.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchMessageResults by viewModel.searchMessageResults.collectAsStateWithLifecycle()
    val isSearchingMessages by viewModel.isSearchingMessages.collectAsStateWithLifecycle()
    val activeChatState by viewModel.activeChatState.collectAsStateWithLifecycle()
    val contactSuggestions by viewModel.contactSuggestions.collectAsStateWithLifecycle()
    val updateStatus by viewModel.updateStatus.collectAsStateWithLifecycle()
    val changelogReleases by viewModel.changelogReleases.collectAsStateWithLifecycle()
    val isLoadingChangelog by viewModel.isLoadingChangelog.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = msg,
            duration = androidx.compose.material3.SnackbarDuration.Short
        )
        viewModel.clearSnackbar()
    }

    LaunchedEffect(pendingEvent) {
        when (pendingEvent) {
            is PendingNavigationEvent.OpenThread -> {
                onConsumePendingEvent()
                val currentEntry = navController.currentBackStackEntry
                val isOnChat = currentEntry?.destination?.route == Routes.CHAT
                val currentThreadId = currentEntry?.arguments?.getLong("threadId") ?: -1L
                val currentAddress = Uri.decode(currentEntry?.arguments?.getString("address").orEmpty())
                val sameOpenThread = isOnChat && (
                    (pendingEvent.threadId > 0L && currentThreadId == pendingEvent.threadId) ||
                        (pendingEvent.address.isNotBlank() && currentAddress.isNotBlank() && (
                            currentAddress == pendingEvent.address ||
                                com.morezageek.swiftsms.util.PhoneNumberMatcher.canonicalVariants(currentAddress)
                                    .any { it in com.morezageek.swiftsms.util.PhoneNumberMatcher.canonicalVariants(pendingEvent.address) }
                            ))
                    )
                if (sameOpenThread) {
                    // Already viewing this exact conversation: refresh in place without pushing a duplicate screen!
                    viewModel.openThread(pendingEvent.threadId, pendingEvent.address)
                } else {
                    viewModel.prepareThread(pendingEvent.threadId, pendingEvent.address)
                    navController.navigate(Routes.chat(pendingEvent.threadId, pendingEvent.address)) {
                        if (isOnChat) {
                            popUpTo(Routes.INBOX) { inclusive = false }
                        }
                        launchSingleTop = true
                    }
                }
            }

            is PendingNavigationEvent.OpenCompose -> {
                onConsumePendingEvent()
                navController.navigate(Routes.newMessage(pendingEvent.recipient, pendingEvent.body))
            }

            null -> Unit
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(Routes.INBOX, Routes.SPAM, Routes.BLOCKED, Routes.SETTINGS)

    val inboxUnread = remember(inboxConversations) { inboxConversations.sumOf { it.unreadCount } }
    val spamCount = remember(spamConversations) { spamConversations.size }
    val blockedCount = remember(blockedConversations) { blockedConversations.size }
    val availableUpdate = (updateStatus as? UpdateStatus.UpdateAvailable)?.release

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.INBOX,
                        onClick = {
                            navController.navigate(Routes.INBOX) {
                                popUpTo(Routes.INBOX) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (inboxUnread > 0) {
                                        Badge { Text(inboxUnread.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Inbox, contentDescription = strings.inbox)
                            }
                        },
                        label = { Text(strings.inbox) }
                    )

                    NavigationBarItem(
                        selected = currentRoute == Routes.SPAM,
                        onClick = {
                            navController.navigate(Routes.SPAM) {
                                popUpTo(Routes.INBOX) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (spamCount > 0) {
                                        Badge { Text(spamCount.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Report, contentDescription = strings.spam)
                            }
                        },
                        label = { Text(strings.spam) }
                    )

                    NavigationBarItem(
                        selected = currentRoute == Routes.BLOCKED,
                        onClick = {
                            navController.navigate(Routes.BLOCKED) {
                                popUpTo(Routes.INBOX) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (blockedCount > 0) {
                                        Badge { Text(blockedCount.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = strings.blocked)
                            }
                        },
                        label = { Text(strings.blocked) }
                    )

                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.INBOX) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (availableUpdate != null) {
                                        Badge()
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = strings.settings)
                            }
                        },
                        label = { Text(strings.settings) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.INBOX,
                enterTransition = {
                    if (settings.animationsEnabled) {
                        androidx.compose.animation.fadeIn(
                            animationSpec = androidx.compose.animation.core.tween(130)
                        )
                    } else {
                        androidx.compose.animation.EnterTransition.None
                    }
                },
                exitTransition = {
                    if (settings.animationsEnabled) {
                        androidx.compose.animation.fadeOut(
                            animationSpec = androidx.compose.animation.core.tween(110)
                        )
                    } else {
                        androidx.compose.animation.ExitTransition.None
                    }
                },
                popEnterTransition = {
                    if (settings.animationsEnabled) {
                        androidx.compose.animation.fadeIn(
                            animationSpec = androidx.compose.animation.core.tween(130)
                        )
                    } else {
                        androidx.compose.animation.EnterTransition.None
                    }
                },
                popExitTransition = {
                    if (settings.animationsEnabled) {
                        androidx.compose.animation.fadeOut(
                            animationSpec = androidx.compose.animation.core.tween(110)
                        )
                    } else {
                        androidx.compose.animation.ExitTransition.None
                    }
                }
            ) {
                composable(Routes.INBOX) {
                    ConversationListScreen(
                        category = ConversationCategory.INBOX,
                        conversations = inboxConversations,
                        allConversations = allConversations,
                        isLoading = isLoadingConversations,
                        settings = settings,
                        strings = strings,
                        hasSmsPermission = hasSmsPermission,
                        isDefaultSmsApp = isDefaultSmsApp,
                        searchQuery = searchQuery,
                        searchMessageResults = searchMessageResults,
                        isSearchingMessages = isSearchingMessages,
                        availableUpdate = availableUpdate,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onConversationClick = { threadId, address, highlightMsgId ->
                            viewModel.prepareThread(threadId, address)
                            navController.navigate(Routes.chat(threadId, address, highlightMsgId))
                        },
                        onNewMessageClick = { navController.navigate(Routes.newMessage()) },
                        onRequestPermissions = onRequestPermissions,
                        onRequestDefaultSms = onRequestDefaultSms,
                        onOpenUpdates = { navController.navigate(Routes.UPDATES) },
                        onOpenRulesManager = { navController.navigate(Routes.FILTER_RULES) },
                        onAddFilterRule = viewModel::addFilterRule,
                        onQuickSpam = viewModel::quickMarkSpam,
                        onQuickBlock = viewModel::quickBlockSender,
                        onMoveToInbox = viewModel::moveSenderBackToInbox,
                        onMarkRead = viewModel::markThreadAsRead,
                        onDeleteThread = viewModel::deleteThread
                    )
                }

                composable(Routes.SPAM) {
                    ConversationListScreen(
                        category = ConversationCategory.SPAM,
                        conversations = spamConversations,
                        allConversations = allConversations,
                        isLoading = isLoadingConversations,
                        settings = settings,
                        strings = strings,
                        hasSmsPermission = hasSmsPermission,
                        isDefaultSmsApp = isDefaultSmsApp,
                        searchQuery = searchQuery,
                        searchMessageResults = searchMessageResults,
                        isSearchingMessages = isSearchingMessages,
                        availableUpdate = null,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onConversationClick = { threadId, address, highlightMsgId ->
                            viewModel.prepareThread(threadId, address)
                            navController.navigate(Routes.chat(threadId, address, highlightMsgId))
                        },
                        onNewMessageClick = {},
                        onRequestPermissions = onRequestPermissions,
                        onRequestDefaultSms = onRequestDefaultSms,
                        onOpenUpdates = { navController.navigate(Routes.UPDATES) },
                        onOpenRulesManager = { navController.navigate(Routes.FILTER_RULES) },
                        onAddFilterRule = viewModel::addFilterRule,
                        onQuickSpam = viewModel::quickMarkSpam,
                        onQuickBlock = viewModel::quickBlockSender,
                        onMoveToInbox = viewModel::moveSenderBackToInbox,
                        onMarkRead = viewModel::markThreadAsRead,
                        onDeleteThread = viewModel::deleteThread
                    )
                }

                composable(Routes.BLOCKED) {
                    ConversationListScreen(
                        category = ConversationCategory.BLOCKED,
                        conversations = blockedConversations,
                        allConversations = allConversations,
                        isLoading = isLoadingConversations,
                        settings = settings,
                        strings = strings,
                        hasSmsPermission = hasSmsPermission,
                        isDefaultSmsApp = isDefaultSmsApp,
                        searchQuery = searchQuery,
                        searchMessageResults = searchMessageResults,
                        isSearchingMessages = isSearchingMessages,
                        availableUpdate = null,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onConversationClick = { threadId, address, highlightMsgId ->
                            viewModel.prepareThread(threadId, address)
                            navController.navigate(Routes.chat(threadId, address, highlightMsgId))
                        },
                        onNewMessageClick = {},
                        onRequestPermissions = onRequestPermissions,
                        onRequestDefaultSms = onRequestDefaultSms,
                        onOpenUpdates = { navController.navigate(Routes.UPDATES) },
                        onOpenRulesManager = { navController.navigate(Routes.FILTER_RULES) },
                        onAddFilterRule = viewModel::addFilterRule,
                        onQuickSpam = viewModel::quickMarkSpam,
                        onQuickBlock = viewModel::quickBlockSender,
                        onMoveToInbox = viewModel::moveSenderBackToInbox,
                        onMarkRead = viewModel::markThreadAsRead,
                        onDeleteThread = viewModel::deleteThread
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsHomeScreen(
                        settings = settings,
                        strings = strings,
                        isDefaultSmsApp = isDefaultSmsApp,
                        spamRuleCount = filterRules.count { it.category == FilterCategory.SPAM },
                        blockedRuleCount = filterRules.count { it.category == FilterCategory.BLOCKED },
                        hasUpdateAvailable = availableUpdate != null,
                        onOpenAppearance = { navController.navigate(Routes.APPEARANCE) },
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                        onOpenDualSim = { navController.navigate(Routes.DUAL_SIM) },
                        onOpenFilterRules = { navController.navigate(Routes.FILTER_RULES) },
                        onOpenUpdates = { navController.navigate(Routes.UPDATES) },
                        onOpenChangelog = { navController.navigate(Routes.CHANGELOG) },
                        onRequestDefaultSms = onRequestDefaultSms
                    )
                }

                composable(
                    route = Routes.CHAT,
                    arguments = listOf(
                        navArgument("threadId") { type = NavType.LongType },
                        navArgument("address") { type = NavType.StringType; defaultValue = "" },
                        navArgument("highlightId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) { entry ->
                    val threadId = entry.arguments?.getLong("threadId") ?: -1L
                    val address = Uri.decode(entry.arguments?.getString("address").orEmpty())
                    val highlightId = entry.arguments?.getLong("highlightId")?.takeIf { it > 0L }
                    val chatSessionId = remember(entry.id) { viewModel.allocateChatSessionId() }

                    val displayName = remember(allConversations, threadId, address) {
                        val addrVariants = if (address.isNotBlank()) {
                            com.morezageek.swiftsms.util.PhoneNumberMatcher.canonicalVariants(address)
                        } else {
                            emptySet()
                        }
                        allConversations.firstOrNull { conv ->
                            (threadId > 0L && conv.threadId == threadId) ||
                                (address.isNotBlank() && (conv.address == address ||
                                    com.morezageek.swiftsms.util.PhoneNumberMatcher.canonicalVariants(conv.address)
                                        .any { it in addrVariants }))
                        }?.displayName ?: address
                    }

                    LaunchedEffect(chatSessionId, threadId, address) {
                        viewModel.openThread(threadId, address, sessionId = chatSessionId)
                    }

                    androidx.compose.runtime.DisposableEffect(chatSessionId) {
                        onDispose {
                            viewModel.closeThread(sessionId = chatSessionId)
                        }
                    }

                    val matchesActiveChat = activeChatState.matches(threadId, address)
                    val scopedMessages = if (matchesActiveChat) activeChatState.messages else emptyList()
                    val isChatLoading = if (matchesActiveChat) activeChatState.isLoading else true

                    ChatScreen(
                        threadId = if (matchesActiveChat && activeChatState.threadId > 0L) activeChatState.threadId else threadId,
                        address = address,
                        displayName = displayName,
                        messages = scopedMessages,
                        isLoading = isChatLoading,
                        activeSims = activeSims,
                        settings = settings,
                        strings = strings,
                        highlightMessageId = highlightId,
                        onBack = {
                            viewModel.closeThread(sessionId = chatSessionId)
                            navController.popBackStack()
                        },
                        onSendSms = { body, sim -> viewModel.sendSms(address, body, sim) },
                        onResolveDirectSim = viewModel::resolveDirectSimOrNull,
                        onQuickSpam = { viewModel.quickMarkSpam(address) },
                        onQuickBlock = { viewModel.quickBlockSender(address) },
                        onDeleteMessage = viewModel::deleteMessage,
                        onDeleteThread = { viewModel.deleteThread(if (matchesActiveChat && activeChatState.threadId > 0L) activeChatState.threadId else threadId) },
                        onNotifyUser = viewModel::showMessage
                    )
                }

                composable(
                    route = Routes.NEW_MESSAGE,
                    arguments = listOf(
                        navArgument("recipient") { type = NavType.StringType; defaultValue = "" },
                        navArgument("body") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val initialRecipient = Uri.decode(entry.arguments?.getString("recipient").orEmpty())
                    val initialBody = Uri.decode(entry.arguments?.getString("body").orEmpty())

                    NewMessageScreen(
                        initialRecipient = initialRecipient,
                        initialBody = initialBody,
                        contactSuggestions = contactSuggestions,
                        activeSims = activeSims,
                        settings = settings,
                        strings = strings,
                        onRecipientQueryChange = viewModel::searchContacts,
                        onResolveDirectSim = viewModel::resolveDirectSimOrNull,
                        onSendSms = { addr, body, sim ->
                            viewModel.sendSms(addr, body, sim) { threadId ->
                                viewModel.clearContactSuggestions()
                                navController.popBackStack()
                                navController.navigate(Routes.chat(threadId, addr))
                            }
                        },
                        onBack = {
                            viewModel.clearContactSuggestions()
                            navController.popBackStack()
                        }
                    )
                }

                composable(Routes.APPEARANCE) {
                    AppearanceSettingsScreen(
                        settings = settings,
                        strings = strings,
                        onThemeModeChange = viewModel::setThemeMode,
                        onAccentColorChange = viewModel::setAccentColor,
                        onFontChange = viewModel::setFont,
                        onFontScaleChange = viewModel::setFontScale,
                        onBubbleStyleChange = viewModel::setBubbleStyle,
                        onListDensityChange = viewModel::setListDensity,
                        onShowAvatarsChange = viewModel::setShowAvatars,
                        onAnimationsEnabledChange = viewModel::setAnimationsEnabled,
                        onLanguageChange = viewModel::setLanguage,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.NOTIFICATIONS) {
                    NotificationSettingsScreen(
                        settings = settings,
                        strings = strings,
                        onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                        onSoundEnabledChange = viewModel::setNotificationSoundEnabled,
                        onPickRingtone = onPickRingtone,
                        onVibrationEnabledChange = viewModel::setNotificationVibrationEnabled,
                        onVibrationPatternChange = viewModel::setNotificationVibrationPattern,
                        onToggleAction = viewModel::toggleNotificationAction,
                        onMoveAction = viewModel::moveNotificationAction,
                        onNotifySpamChange = viewModel::setNotifySpamMessages,
                        onSendTestNotification = viewModel::sendTestNotification,
                        onOpenSystemChannelSettings = onOpenSystemChannelSettings,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.DUAL_SIM) {
                    DualSimSettingsScreen(
                        settings = settings,
                        activeSims = activeSims,
                        strings = strings,
                        onSimSendModeChange = viewModel::setSimSendMode,
                        onCompactSimBadgeChange = viewModel::setCompactSimBadge,
                        onDeliveryReportsChange = viewModel::setDeliveryReportsEnabled,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.FILTER_RULES) {
                    FilterRulesScreen(
                        rules = filterRules,
                        strings = strings,
                        onAddRule = viewModel::addFilterRule,
                        onDeleteRule = viewModel::removeFilterRule,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.UPDATES) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    UpdateScreen(
                        settings = settings,
                        strings = strings,
                        updateStatus = updateStatus,
                        onAutoCheckChange = viewModel::setAutoCheckUpdates,
                        onCheckNow = { viewModel.checkForUpdates(silent = false) },
                        onDownloadRelease = viewModel::downloadUpdate,
                        onOpenUrl = { url ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        onInstallApk = onInstallApk,
                        onOpenChangelog = { navController.navigate(Routes.CHANGELOG) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.CHANGELOG) {
                    ChangelogScreen(
                        releases = changelogReleases,
                        isLoading = isLoadingChangelog,
                        strings = strings,
                        onRefresh = viewModel::refreshChangelog,
                        onDownloadRelease = { rel ->
                            navController.navigate(Routes.UPDATES)
                            viewModel.downloadUpdate(rel)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
