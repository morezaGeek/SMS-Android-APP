package com.morezageek.swiftsms.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.data.model.ConversationItem
import com.morezageek.swiftsms.data.model.SearchMessageResult
import com.morezageek.swiftsms.data.preferences.ListDensity
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.ui.components.AddFilterRuleDialog
import com.morezageek.swiftsms.ui.components.AvatarCircle
import com.morezageek.swiftsms.ui.components.HighlightedText
import com.morezageek.swiftsms.ui.components.SimBadgeChip
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.updater.GitHubReleaseInfo
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import com.morezageek.swiftsms.util.TimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationListScreen(
    category: ConversationCategory,
    conversations: List<ConversationItem>,
    allConversations: List<ConversationItem>,
    isLoading: Boolean,
    settings: UserSettings,
    strings: AppStrings,
    hasSmsPermission: Boolean,
    isDefaultSmsApp: Boolean,
    searchQuery: String,
    searchMessageResults: List<SearchMessageResult>,
    isSearchingMessages: Boolean,
    availableUpdate: GitHubReleaseInfo?,
    onSearchQueryChange: (String) -> Unit,
    onConversationClick: (threadId: Long, address: String, highlightMessageId: Long?) -> Unit,
    onNewMessageClick: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenRulesManager: () -> Unit,
    onAddFilterRule: (pattern: String, matchType: FilterMatchType, category: FilterCategory, note: String) -> Unit,
    onQuickSpam: (address: String) -> Unit,
    onQuickBlock: (address: String) -> Unit,
    onMoveToInbox: (address: String) -> Unit,
    onMarkRead: (threadId: Long, address: String) -> Unit,
    onDeleteThread: (threadId: Long) -> Unit
) {
    var searchExpanded by remember { mutableStateOf(searchQuery.isNotEmpty()) }
    var ruleDialogTarget by remember { mutableStateOf<Pair<String, FilterCategory>?>(null) }

    val screenTitle = when (category) {
        ConversationCategory.INBOX -> strings.appName
        ConversationCategory.SPAM -> strings.spam
        ConversationCategory.BLOCKED -> strings.blocked
    }

    val isSearching = searchExpanded && searchQuery.isNotBlank()

    // Filter conversations matching query across name, number, and preview
    val matchingConversations = remember(allConversations, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else {
            val q = PhoneNumberMatcher.toLatinDigits(searchQuery.trim()).lowercase()
            allConversations.filter { conv ->
                PhoneNumberMatcher.toLatinDigits(conv.displayName).lowercase().contains(q) ||
                    PhoneNumberMatcher.toLatinDigits(conv.address).lowercase().contains(q) ||
                    PhoneNumberMatcher.toLatinDigits(conv.lastMessage).lowercase().contains(q)
            }
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val topConversationMarker = conversations.firstOrNull()?.let { Triple(it.threadId, it.address, it.timestamp) }
    var previousTopTimestamp by remember { mutableStateOf(0L) }

    androidx.compose.runtime.LaunchedEffect(topConversationMarker) {
        val newestTs = topConversationMarker?.third ?: 0L
        if (newestTs > previousTopTimestamp) {
            if (previousTopTimestamp > 0L && listState.firstVisibleItemIndex <= 2) {
                listState.scrollToItem(0)
            }
            previousTopTimestamp = newestTs
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    title = {
                        if (searchExpanded) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = {
                                    Text(
                                        text = strings.searchHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ),
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            if (searchQuery.isNotEmpty()) {
                                                onSearchQueryChange("")
                                            } else {
                                                searchExpanded = false
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 4.dp)
                            )
                        } else {
                            Column {
                                Text(
                                    text = screenTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (category != ConversationCategory.INBOX) {
                                    Text(
                                        text = if (strings.isPersian) {
                                            "${conversations.size} گفتگو"
                                        } else {
                                            "${conversations.size} conversations"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (!searchExpanded) {
                            IconButton(onClick = { searchExpanded = true }) {
                                Icon(Icons.Rounded.Search, contentDescription = strings.searchHint)
                            }
                            if (category != ConversationCategory.INBOX) {
                                IconButton(
                                    onClick = {
                                        val defaultCat = if (category == ConversationCategory.BLOCKED) {
                                            FilterCategory.BLOCKED
                                        } else {
                                            FilterCategory.SPAM
                                        }
                                        ruleDialogTarget = "" to defaultCat
                                    }
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = strings.addPrefixRule)
                                }
                                IconButton(onClick = onOpenRulesManager) {
                                    Icon(Icons.Rounded.Tune, contentDescription = strings.spamAndBlockTitle)
                                }
                            }
                        }
                    }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    thickness = 0.8.dp
                )
            }
        },
        floatingActionButton = {
            if (category == ConversationCategory.INBOX && !isSearching) {
                FloatingActionButton(
                    onClick = onNewMessageClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = strings.newMessage)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isSearchingMessages) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 88.dp)
            ) {
                if (!hasSmsPermission) {
                    item(key = "perm_banner") {
                        ActionBannerCard(
                            title = strings.permissionsNeededTitle,
                            body = strings.permissionsNeededBody,
                            actionLabel = strings.grantPermissions,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            onAction = onRequestPermissions
                        )
                    }
                } else if (!isDefaultSmsApp && category == ConversationCategory.INBOX && !isSearching) {
                    item(key = "default_sms_banner") {
                        ActionBannerCard(
                            title = strings.setDefaultBannerTitle,
                            body = strings.setDefaultBannerBody,
                            actionLabel = strings.setAsDefault,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            onAction = onRequestDefaultSms
                        )
                    }
                }

                if (availableUpdate != null && category == ConversationCategory.INBOX && !isSearching) {
                    item(key = "update_banner") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${strings.updateAvailable} (${availableUpdate.tagName})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(onClick = onOpenUpdates) {
                                    Text(strings.downloadAndInstall)
                                }
                            }
                        }
                    }
                }

                if (isSearching) {
                    if (matchingConversations.isEmpty() && searchMessageResults.isEmpty() && !isSearchingMessages) {
                        item(key = "no_search") {
                            EmptyStateView(
                                icon = Icons.Rounded.Search,
                                message = strings.noSearchResults
                            )
                        }
                    } else {
                        if (matchingConversations.isNotEmpty()) {
                            item(key = "hdr_convs") {
                                SearchSectionHeader("${strings.matchingConversations} (${matchingConversations.size})")
                            }
                            items(matchingConversations, key = { "s_conv_${it.threadId}" }) { conv ->
                                ConversationRow(
                                    item = conv,
                                    settings = settings,
                                    strings = strings,
                                    highlightQuery = searchQuery,
                                    showCategoryPill = true,
                                    onClick = { onConversationClick(conv.threadId, conv.address, null) },
                                    onMarkSpam = { onQuickSpam(conv.address) },
                                    onBlock = { onQuickBlock(conv.address) },
                                    onMoveToInbox = { onMoveToInbox(conv.address) },
                                    onMarkRead = { onMarkRead(conv.threadId, conv.address) },
                                    onDelete = { onDeleteThread(conv.threadId) }
                                )
                            }
                        }

                        if (searchMessageResults.isNotEmpty()) {
                            item(key = "hdr_msgs") {
                                SearchSectionHeader("${strings.matchingMessages} (${searchMessageResults.size})")
                            }
                            items(searchMessageResults, key = { "s_msg_${it.messageId}" }) { msg ->
                                SearchMessageRow(
                                    result = msg,
                                    query = searchQuery,
                                    compactSimBadge = settings.compactSimBadge,
                                    strings = strings,
                                    onClick = {
                                        onConversationClick(msg.threadId, msg.address, msg.messageId)
                                    }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                } else {
                    if (conversations.isEmpty() && isLoading && hasSmsPermission) {
                        item(key = "loading_list") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 84.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (conversations.isEmpty()) {
                        item(key = "empty_list") {
                            EmptyStateView(
                                icon = when (category) {
                                    ConversationCategory.INBOX -> Icons.Rounded.Inbox
                                    ConversationCategory.SPAM -> Icons.Rounded.Report
                                    ConversationCategory.BLOCKED -> Icons.Rounded.Block
                                },
                                message = when (category) {
                                    ConversationCategory.INBOX -> strings.emptyInbox
                                    ConversationCategory.SPAM -> strings.emptySpam
                                    ConversationCategory.BLOCKED -> strings.emptyBlocked
                                }
                            )
                        }
                    } else {
                        items(conversations, key = { "${it.threadId}_${it.address}" }) { conv ->
                            val rowModifier = if (settings.animationsEnabled) {
                                Modifier.animateItem(
                                    fadeInSpec = tween(durationMillis = 110, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 110, easing = androidx.compose.animation.core.FastOutLinearInEasing),
                                    placementSpec = tween(durationMillis = 170, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                )
                            } else {
                                Modifier
                            }
                            ConversationRow(
                                item = conv,
                                settings = settings,
                                strings = strings,
                                highlightQuery = "",
                                showCategoryPill = false,
                                onClick = { onConversationClick(conv.threadId, conv.address, null) },
                                onMarkSpam = { onQuickSpam(conv.address) },
                                onBlock = { onQuickBlock(conv.address) },
                                onMoveToInbox = { onMoveToInbox(conv.address) },
                                onMarkRead = { onMarkRead(conv.threadId, conv.address) },
                                onDelete = { onDeleteThread(conv.threadId) },
                                modifier = rowModifier
                            )
                        }
                    }
                }
            }
        }
    }

    ruleDialogTarget?.let { (addr, cat) ->
        AddFilterRuleDialog(
            strings = strings,
            initialAddress = addr,
            initialCategory = cat,
            onConfirm = onAddFilterRule,
            onDismiss = { ruleDialogTarget = null }
        )
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun SearchMessageRow(
    result: SearchMessageResult,
    query: String,
    compactSimBadge: Boolean,
    strings: AppStrings,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickableWithRipple(onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                HighlightedText(
                    text = result.displayName.ifBlank { result.address },
                    query = query,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (result.category != ConversationCategory.INBOX) {
                    CategoryPill(result.category, strings)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SimBadgeChip(
                    simSlot = result.simSlot,
                    simDisplayName = result.simDisplayName,
                    isPersian = strings.isPersian,
                    compactNumberOnly = compactSimBadge
                )
                Text(
                    text = TimeFormatter.formatConversationDate(result.timestamp, strings.isPersian),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HighlightedText(
            text = result.body,
            query = query,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            autoRtl = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.clickableWithRipple(onClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    item: ConversationItem,
    settings: UserSettings,
    strings: AppStrings,
    highlightQuery: String,
    showCategoryPill: Boolean,
    onClick: () -> Unit,
    onMarkSpam: () -> Unit,
    onBlock: () -> Unit,
    onMoveToInbox: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val verticalPadding = when (settings.listDensity) {
        ListDensity.COMPACT -> 9.dp
        ListDensity.STANDARD -> 12.dp
        ListDensity.COZY -> 15.dp
    }
    val cardVerticalGap = when (settings.listDensity) {
        ListDensity.COMPACT -> 2.5.dp
        ListDensity.STANDARD -> 4.dp
        ListDensity.COZY -> 5.dp
    }
    val avatarSize = when (settings.listDensity) {
        ListDensity.COMPACT -> 38.dp
        ListDensity.STANDARD -> 44.dp
        ListDensity.COZY -> 48.dp
    }
    val hasUnread = item.unreadCount > 0
    val formattedDate = remember(item.timestamp, strings.isPersian) {
        TimeFormatter.formatConversationDate(item.timestamp, strings.isPersian)
    }
    // Flatten line breaks & repeated spaces so Persian/English SMS previews read smoothly without jagged gaps
    val cleanPreview = remember(item.lastMessage) {
        item.lastMessage.replace(previewWhitespaceRegex, " ").trim()
    }
    val scheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(16.dp)
    val cardColor = if (hasUnread) scheme.surfaceContainerHigh else scheme.surfaceContainer
    val cardBorder = if (hasUnread) {
        androidx.compose.foundation.BorderStroke(1.2.dp, scheme.primary.copy(alpha = 0.5f))
    } else {
        androidx.compose.foundation.BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.45f))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = cardVerticalGap)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true }
                ),
            shape = cardShape,
            color = cardColor,
            border = cardBorder,
            shadowElevation = if (hasUnread) 1.5.dp else 0.5.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = verticalPadding, bottom = verticalPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (settings.showAvatars) {
                    AvatarCircle(
                        displayName = item.displayName,
                        address = item.address,
                        size = avatarSize
                    )
                    Spacer(Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HighlightedText(
                                text = item.displayName,
                                query = highlightQuery,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showCategoryPill && item.category != ConversationCategory.INBOX) {
                                CategoryPill(item.category, strings)
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasUnread) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.78f),
                                fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium
                            )
                            if (hasUnread) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(scheme.primary)
                                        .padding(horizontal = 6.5.dp, vertical = 1.5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.unreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    HighlightedText(
                        text = cleanPreview,
                        query = highlightQuery,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = if (hasUnread) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.76f),
                        maxLines = if (settings.listDensity == ListDensity.COMPACT) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        autoRtl = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (item.matchedRulePattern != null && item.category != ConversationCategory.INBOX) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "${strings.matchedRulePrefix} ${item.matchedRulePattern}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.error.copy(alpha = 0.88f)
                        )
                    }
                }

                Spacer(Modifier.width(2.dp))

                // Anchor DropdownMenu directly to the three-dot button on the trailing edge
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (item.unreadCount > 0) {
                            DropdownMenuItem(
                                text = { Text(if (strings.isPersian) "علامت‌گذاری خوانده‌شده" else "Mark as read") },
                                leadingIcon = { Icon(Icons.Rounded.DoneAll, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onMarkRead()
                                }
                            )
                        }
                        if (item.category != ConversationCategory.SPAM) {
                            DropdownMenuItem(
                                text = { Text(strings.addToSpam) },
                                leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onMarkSpam()
                                }
                            )
                        }
                        if (item.category != ConversationCategory.BLOCKED) {
                            DropdownMenuItem(
                                text = { Text(strings.blockSender) },
                                leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onBlock()
                                }
                            )
                        }
                        if (item.category != ConversationCategory.INBOX) {
                            DropdownMenuItem(
                                text = { Text(strings.removeFilter) },
                                leadingIcon = { Icon(Icons.Rounded.Inbox, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToInbox()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(strings.delete, color = scheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = scheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

private val previewWhitespaceRegex = Regex("\\s+")

@Composable
private fun CategoryPill(category: ConversationCategory, strings: AppStrings) {
    val bg = when (category) {
        ConversationCategory.SPAM -> Color(0xFFD97706).copy(alpha = 0.16f)
        ConversationCategory.BLOCKED -> MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
        ConversationCategory.INBOX -> MaterialTheme.colorScheme.primaryContainer
    }
    val fg = when (category) {
        ConversationCategory.SPAM -> Color(0xFFB45309)
        ConversationCategory.BLOCKED -> MaterialTheme.colorScheme.error
        ConversationCategory.INBOX -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = when (category) {
                ConversationCategory.SPAM -> strings.spam
                ConversationCategory.BLOCKED -> strings.blocked
                ConversationCategory.INBOX -> strings.inbox
            },
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ActionBannerCard(
    title: String,
    body: String,
    actionLabel: String,
    containerColor: Color,
    contentColor: Color,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onAction) {
                Text(actionLabel, color = contentColor, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 84.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
