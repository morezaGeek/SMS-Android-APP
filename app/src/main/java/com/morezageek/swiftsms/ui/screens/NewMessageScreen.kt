package com.morezageek.swiftsms.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.morezageek.swiftsms.data.model.ContactSuggestion
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.ui.components.AvatarCircle
import com.morezageek.swiftsms.ui.components.SimPickerDialog
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.util.PhoneNumberMatcher

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    initialRecipient: String,
    initialBody: String,
    contactSuggestions: List<ContactSuggestion>,
    activeSims: List<SimInfo>,
    settings: UserSettings,
    strings: AppStrings,
    onRecipientQueryChange: (String) -> Unit,
    onResolveDirectSim: () -> SimInfo?,
    onSendSms: (address: String, body: String, sim: SimInfo?) -> Unit,
    onBack: () -> Unit
) {
    var recipient by remember { mutableStateOf(initialRecipient) }
    var messageBody by remember { mutableStateOf(initialBody) }
    var showSimPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(strings.newMessage, fontWeight = FontWeight.Bold) }
            )
        },
        bottomBar = {
            ChatComposerBar(
                text = messageBody,
                onTextChange = { messageBody = it },
                settings = settings,
                activeSims = activeSims,
                strings = strings,
                onSimChipClick = {
                    if (recipient.isNotBlank() && messageBody.isNotBlank()) {
                        showSimPicker = true
                    }
                },
                onSendClick = {
                    val cleanRecipient = PhoneNumberMatcher.toLatinDigits(recipient).trim()
                    val cleanBody = messageBody.trim()
                    if (cleanRecipient.isBlank() || cleanBody.isBlank()) return@ChatComposerBar
                    val directSim = onResolveDirectSim()
                    if (directSim == null) {
                        showSimPicker = true
                    } else {
                        onSendSms(cleanRecipient, cleanBody, directSim)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = recipient,
                onValueChange = {
                    recipient = it
                    onRecipientQueryChange(it)
                },
                label = { Text(strings.recipientHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(contactSuggestions, key = { "${it.name}_${it.phoneNumber}" }) { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                recipient = contact.phoneNumber
                                onRecipientQueryChange("")
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(displayName = contact.name, address = contact.phoneNumber, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = contact.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = contact.phoneNumber,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }

    if (showSimPicker) {
        SimPickerDialog(
            sims = activeSims,
            strings = strings,
            onSelectSim = { selectedSim ->
                showSimPicker = false
                val cleanRecipient = PhoneNumberMatcher.toLatinDigits(recipient).trim()
                val cleanBody = messageBody.trim()
                if (cleanRecipient.isNotBlank() && cleanBody.isNotBlank()) {
                    onSendSms(cleanRecipient, cleanBody, selectedSim)
                }
            },
            onDismiss = { showSimPicker = false }
        )
    }
}
