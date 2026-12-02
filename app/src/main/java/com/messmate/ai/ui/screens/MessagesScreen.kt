package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messmate.ai.ui.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessagesScreen(state: AppUiState, vm: AppViewModel) {
    var message by remember { mutableStateOf("") }
    var selectedMember by remember { mutableStateOf(state.selectedChatMemberId.ifBlank { state.profile?.memberId.orEmpty() }) }
    val currentThread = if (state.isAdmin) selectedMember else state.profile?.memberId.orEmpty()
    val otherParticipantUid = if (state.isAdmin) state.members.firstOrNull { it.id == currentThread }?.uid.orEmpty() else state.config.currentAdminUid
    LaunchedEffect(currentThread) { if (currentThread.isNotBlank() && currentThread != state.selectedChatMemberId) vm.loadThread(currentThread) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(if (state.isAdmin) "Admin inbox" else "Private chat with Admin", if (state.isAdmin) "Each member has a separate conversation." else "Only you and the current Admin use this thread.")
        if (state.isAdmin) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.members.sortedBy { it.order }.forEach { member ->
                    val unread = state.unreadCounts[member.id] ?: 0
                    FilterChip(selected = selectedMember == member.id, onClick = { selectedMember = member.id; vm.loadThread(member.id) },
                        label = { Text(if (unread > 0) "${member.name} · $unread" else member.name) })
                }
            }
        }
        Text(state.members.firstOrNull { it.id == currentThread }?.name?.let { if (state.isAdmin) "Conversation • $it" else "Conversation with Admin" } ?: "Conversation",
            style = MaterialTheme.typography.titleMedium)
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.chatMessages, key = { it.id }) { item ->
                val mine = item.senderUid == state.authUser?.uid
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Card(colors = CardDefaults.cardColors(containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.widthIn(max = 300.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!mine) Text(item.senderName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(item.body)
                            Text(SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(item.createdAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (mine) Text(if (otherParticipantUid.isNotBlank() && otherParticipantUid in item.readBy) "Seen" else "Sent",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (state.chatMessages.isEmpty()) item { NoticeCard("No messages yet. Start the conversation below.") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(message, { message = it }, Modifier.weight(1f), label = { Text("Write a message") }, maxLines = 3)
            FilledIconButton(onClick = { vm.sendChatMessage(currentThread, message); message = "" }, enabled = message.isNotBlank() && currentThread.isNotBlank()) {
                Icon(Icons.Default.Send, "Send message")
            }
        }
    }
}
