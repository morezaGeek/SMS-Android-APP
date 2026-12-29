package com.morezageek.swiftsms.ui.screens

import android.provider.Telephony
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.model.SmsMessageItem
import com.morezageek.swiftsms.data.preferences.BubbleStyle
import com.morezageek.swiftsms.data.preferences.SimSendMode
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.ui.components.HighlightedText
import com.morezageek.swiftsms.ui.components.SimBadgeChip
import com.morezageek.swiftsms.ui.components.SimPickerDialog
import com.morezageek.swiftsms.ui.components.bubbleShapeFor
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.util.OtpExtractor
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import com.morezageek.swiftsms.util.TextDirectionHelper
import com.morezageek.swiftsms.util.TimeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    threadId: Long,
    address: String,
    displayName: String,
    messages: List<SmsMessageItem>,
    activeSims: List<SimInfo>,
    settings: UserSettings,
    strings: AppStrings,
    highlightMessageId: Long? = null,
    onBack: () -> Unit,
    onSendSms: (body: String, sim: SimInfo?) -> Unit,
    onResolveDirectSim: () -> SimInfo?,
    onQuickSpam: () -> Unit,
    onQuickBlock: () -> Unit,
    onDeleteMessage: (smsId: Long) -> Unit,
    onDeleteThread: () -> Unit,
    onNotifyUser: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var draftText by remember { mutableStateOf("") }
    var showSimDialog by remember { mutableStateOf(false) }
    var pendingSendBody by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    // In-conversation search state
    var inChatSearchOpen by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var activeMatchIndex by remember { mutableIntStateOf(0) }

    val matchedIndices = remember(messages, inChatQuery) {
        if (inChatQuery.isBlank()) emptyList()
        else {
            val q = PhoneNumberMatcher.toLatinDigits(inChatQuery.trim()).lowercase()
            messages.mapIndexedNotNull { index, msg ->
                if (PhoneNumberMatcher.toLatinDigits(msg.body).lowercase().contains(q)) index else null
            }
        }
    }

    // Scroll to highlighted search message or latest message
    LaunchedEffect(messages.size, highlightMessageId) {
        if (messages.isEmpty()) return@LaunchedEffect
        val targetIdx = highlightMessageId?.let { targetId ->
            messages.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }
        }
        if (targetIdx != null) {
            listState.scrollToItem(targetIdx)
        } else {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(matchedIndices) {
        if (matchedIndices.isNotEmpty()) {
            activeMatchIndex = matchedIndices.lastIndex
            listState.animateScrollToItem(matchedIndices[activeMatchIndex])
        } else {
            activeMatchIndex = 0
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    if (inChatSearchOpen) {
                        OutlinedTextField(
                            value = inChatQuery,
                            onValueChange = { inChatQuery = it },
                            placeholder = { Text(strings.searchInChatHint, maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = Color.Transparent,
                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column {
                            Text(
                                text = displayName.ifBlank { address },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (displayName.isNotBlank() && displayName != address) {
                                Text(
                                    text = address,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (inChatSearchOpen) {
                        if (matchedIndices.isNotEmpty()) {
                            Text(
                                text = "${activeMatchIndex + 1}/${matchedIndices.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    activeMatchIndex =
                                        if (activeMatchIndex > 0) activeMatchIndex - 1 else matchedIndices.lastIndex
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(matchedIndices[activeMatchIndex])
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null)
                            }
                            IconButton(
                                onClick = {
                                    activeMatchIndex = (activeMatchIndex + 1) % matchedIndices.size
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(matchedIndices[activeMatchIndex])
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                            }
                        }
                        IconButton(
                            onClick = {
                                inChatSearchOpen = false
                                inChatQuery = ""
                            }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close)
                        }
                    } else {
                        IconButton(onClick = { inChatSearchOpen = true }) {
                            Icon(Icons.Rounded.Search, contentDescription = strings.searchInChatHint)
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.addToSpam) },
                                    leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onQuickSpam()
                                        onBack()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.blockSender) },
                                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onQuickBlock()
                                        onBack()
                                    }
                                )
                                if (threadId > 0L) {
                                    DropdownMenuItem(
                                        text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onDeleteThread()
                                            onBack()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            ChatComposerBar(
                text = draftText,
                onTextChange = { draftText = it },
                settings = settings,
                activeSims = activeSims,
                strings = strings,
                onSimChipClick = {
                    if (draftText.isNotBlank()) {
                        pendingSendBody = draftText.trim()
                        showSimDialog = true
                    } else {
                        showSimDialog = true
                    }
                },
                onSendClick = {
                    val body = draftText.trim()
                    if (body.isBlank()) return@ChatComposerBar
                    val directSim = onResolveDirectSim()
                    if (directSim == null) {
                        // ASK_EVERY_TIME: ask user which SIM (SIM 1 or SIM 2) to send from!
                        pendingSendBody = body
                        showSimDialog = true
                    } else {
                        onSendSms(body, directSim)
                        draftText = ""
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                val showDayHeader = index == 0 ||
                    !TimeFormatter.isSameCalendarDay(messages[index - 1].timestamp, msg.timestamp)

                if (showDayHeader) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = TimeFormatter.formatDayDivider(msg.timestamp, strings.isPersian),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                val isFocusedResult = (highlightMessageId != null && msg.id == highlightMessageId) ||
                    (matchedIndices.isNotEmpty() && matchedIndices.getOrNull(activeMatchIndex) == index)

                MessageBubbleRow(
                    message = msg,
                    bubbleStyle = settings.bubbleStyle,
                    compactSimBadge = settings.compactSimBadge,
                    strings = strings,
                    searchQuery = inChatQuery,
                    isFocusedHighlight = isFocusedResult,
                    onCopyText = { text ->
                        clipboard.setText(AnnotatedString(text))
                        onNotifyUser("${strings.copied}: ${text.take(24)}")
                    },
                    onDeleteMessage = { onDeleteMessage(msg.id) }
                )
            }
        }
    }

    if (showSimDialog) {
        SimPickerDialog(
            sims = activeSims,
            strings = strings,
            onSelectSim = { selectedSim ->
                showSimDialog = false
                val toSend = pendingSendBody
                pendingSendBody = null
                if (!toSend.isNullOrBlank()) {
                    onSendSms(toSend, selectedSim)
                    draftText = ""
                }
            },
            onDismiss = {
                showSimDialog = false
                pendingSendBody = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: SmsMessageItem,
    bubbleStyle: BubbleStyle,
    compactSimBadge: Boolean,
    strings: AppStrings,
    searchQuery: String,
    isFocusedHighlight: Boolean,
    onCopyText: (String) -> Unit,
    onDeleteMessage: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val otp = remember(message.body) {
        if (message.isIncoming) OtpExtractor.extractOtp(message.body) else null
    }

    val isIncoming = message.isIncoming
    val shape = bubbleShapeFor(bubbleStyle, isIncoming)

    val containerColor = when {
        bubbleStyle == BubbleStyle.MINIMAL_OUTLINED -> MaterialTheme.colorScheme.surface
        isIncoming -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.primary
    }
    val contentColor = when {
        bubbleStyle == BubbleStyle.MINIMAL_OUTLINED -> MaterialTheme.colorScheme.onSurface
        isIncoming -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val border = when {
        isFocusedHighlight -> BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary)
        bubbleStyle == BubbleStyle.MINIMAL_OUTLINED -> BorderStroke(
            width = 1.2.dp,
            color = if (isIncoming) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary
        )
        else -> null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isIncoming) Alignment.Start else Alignment.End
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(shape)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { menuExpanded = true }
                    ),
                shape = shape,
                color = containerColor,
                border = border,
                tonalElevation = if (bubbleStyle == BubbleStyle.MINIMAL_OUTLINED) 0.dp else 1.dp
            ) {
                val isRtlBody = remember(message.body) { TextDirectionHelper.isRtlText(message.body) }
                Column(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    horizontalAlignment = if (isRtlBody) Alignment.End else Alignment.Start
                ) {
                    HighlightedText(
                        text = message.body,
                        query = searchQuery,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor,
                        linkColor = if (!isIncoming && bubbleStyle != BubbleStyle.MINIMAL_OUTLINED) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        autoRtl = true,
                        clickableLinks = true
                    )

                    if (otp != null) {
                        Spacer(Modifier.height(6.dp))
                        AssistChip(
                            onClick = { onCopyText(otp) },
                            label = {
                                Text(
                                    text = "${strings.copyOtpPrefix}: $otp",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(strings.copy) },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onCopyText(message.body)
                    }
                )
                if (otp != null) {
                    DropdownMenuItem(
                        text = { Text("${strings.copyOtpPrefix} ($otp)") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCopyText(otp)
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeleteMessage()
                    }
                )
            }
        }

        // Metadata line RIGHT beside/under message: SIM card badge + Time + Delivery state!
        Spacer(Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            SimBadgeChip(
                simSlot = message.simSlot,
                simDisplayName = message.simDisplayName,
                isPersian = strings.isPersian,
                showCarrier = true,
                compactNumberOnly = compactSimBadge
            )
            Text(
                text = TimeFormatter.formatMessageTime(message.timestamp, strings.isPersian),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isIncoming) {
                when {
                    message.type == Telephony.Sms.MESSAGE_TYPE_FAILED ||
                        message.status >= Telephony.Sms.STATUS_FAILED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = strings.statusFailed,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.statusFailed,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    message.status in 0..31 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = strings.statusDelivered,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.statusDelivered,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    message.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX ||
                        message.type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = strings.statusSending,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Done,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    settings: UserSettings,
    activeSims: List<SimInfo>,
    strings: AppStrings,
    onSimChipClick: () -> Unit,
    onSendClick: () -> Unit
) {
    val isUnicode = remember(text) { text.any { it.code > 127 } }
    val isRtlInput = remember(text) { TextDirectionHelper.isRtlText(text) }
    val pageLimit = if (isUnicode) 70 else 160
    val multiPageLimit = if (isUnicode) 67 else 153
    val parts = when {
        text.isEmpty() -> 0
        text.length <= pageLimit -> 1
        else -> ((text.length - 1) / multiPageLimit) + 1
    }

    val simChipLabel = when (settings.simSendMode) {
        SimSendMode.ASK_EVERY_TIME -> strings.askSimChip
        SimSendMode.ALWAYS_SIM_1 -> if (settings.compactSimBadge) "1" else if (strings.isPersian) "سیم ۱" else "SIM 1"
        SimSendMode.ALWAYS_SIM_2 -> if (settings.compactSimBadge) "2" else if (strings.isPersian) "سیم ۲" else "SIM 2"
    }

    Surface(
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onSimChipClick
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = simChipLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                        if (activeSims.size >= 2 && settings.simSendMode == SimSendMode.ASK_EVERY_TIME) {
                            Text(
                                text = "(1 / 2)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (text.isNotEmpty()) {
                    Text(
                        text = "${text.length} • $parts SMS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    placeholder = { Text(strings.messageHint) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = if (isRtlInput) TextDirection.Rtl else TextDirection.Content
                    ),
                    maxLines = 5,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = CircleShape,
                    color = if (text.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp),
                    onClick = onSendClick
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = strings.send,
                            tint = if (text.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
