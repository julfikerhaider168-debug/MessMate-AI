package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messmate.ai.domain.*
import com.messmate.ai.ui.*
import java.time.LocalDate

@Composable
fun AttendanceScreen(state: AppUiState, vm: AppViewModel) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var memberId by remember { mutableStateOf(state.members.firstOrNull()?.id.orEmpty()) }
    var meal by remember { mutableStateOf(MealType.LUNCH) }
    var status by remember { mutableStateOf(AttendanceStatus.PRESENT) }
    var requestOpen by remember { mutableStateOf(false) }
    var requestMeal by remember { mutableStateOf(MealType.LUNCH) }
    var requestReason by remember { mutableStateOf("") }
    val months = remember(state.attendance, state.market, state.otherExpenses, state.payments, state.monthRecords, state.monthlyBills, state.currentMonthId) {
        (state.attendance.map { it.monthId } + state.market.map { it.monthId } +
            state.otherExpenses.map { it.monthId } + state.payments.map { it.monthId } +
            state.monthRecords.map { it.id } + state.monthlyBills.map { it.monthId } + state.currentMonthId)
            .filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    var selectedMonth by remember(months) { mutableStateOf(months.firstOrNull() ?: state.currentMonthId) }
    LaunchedEffect(selectedMonth) { date = if (selectedMonth == state.currentMonthId) LocalDate.now().toString() else "$selectedMonth-01" }
    val selectedMonthClosed = state.monthRecords.firstOrNull { it.id == selectedMonth }?.closed == true
    val monthAttendance = state.attendance.filter { it.monthId == selectedMonth }.sortedByDescending { it.date }
    PageColumn {
        SectionTitle("Meal attendance", "Breakfast 0.5 • Lunch 1.0 • Dinner 0.5")
        var monthExpanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { monthExpanded = true }, Modifier.fillMaxWidth()) { Text("Month: $selectedMonth  ▾") }
            DropdownMenu(monthExpanded, { monthExpanded = false }) {
                months.forEach { month -> DropdownMenuItem(text = { Text(month) }, onClick = { selectedMonth = month; monthExpanded = false }) }
            }
        }
        if (selectedMonthClosed) NoticeCard("$selectedMonth is closed. Attendance records are read-only.")
        if (state.isAdmin) {
            GlassCard {
                Text("Record attendance", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                MemberDropdown(state.members, memberId, { memberId = it }, "Member")
                MealDropdown(meal, { meal = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AttendanceStatus.entries.forEach { item ->
                        FilterChip(selected = status == item, onClick = { status = item },
                            label = { Text(when(item) { AttendanceStatus.PRESENT -> "Present"; AttendanceStatus.ABSENT -> "Absent"; AttendanceStatus.NOT_RECORDED -> "Not recorded" }) })
                    }
                }
                val inputMonthClosed = state.monthRecords.any { it.id == date.take(7) && it.closed }
                Button(onClick = { vm.saveAttendance(date, memberId, meal, status) }, Modifier.fillMaxWidth(),
                    enabled = !state.working && !inputMonthClosed && memberId.isNotBlank() &&
                        date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && date.take(7) == selectedMonth) { Text("Save attendance") }
                if (inputMonthClosed) Text("Month is closed. Reopen it from Settings to edit.", color = MaterialTheme.colorScheme.error)
            }
            val pending = state.requests.filter { it.status == RequestStatus.PENDING && it.date.take(7) == selectedMonth }
            if (pending.isNotEmpty()) {
                SectionTitle("Pending member requests")
                pending.forEach { request ->
                    GlassCard {
                        Text("${state.members.firstOrNull { it.id == request.memberId }?.name ?: request.memberId} • ${request.meal.label}", style = MaterialTheme.typography.titleMedium)
                        Text("${request.date}  ${request.reason}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Approving marks this meal Absent. It does not change until you approve.", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.reviewMealRequest(request, true) }, enabled = !state.working && !state.monthRecords.any { it.id == request.date.take(7) && it.closed }, modifier = Modifier.weight(1f)) { Text("Approve") }
                            OutlinedButton(onClick = { vm.reviewMealRequest(request, false) }, modifier = Modifier.weight(1f), enabled = !state.working) { Text("Reject") }
                        }
                    }
                }
            }
        } else {
            NoticeCard("Need to cancel a meal? Send a request to the current Admin. Attendance changes only after approval.", Icons.Default.Info)
            Button(onClick = { requestOpen = true }, Modifier.fillMaxWidth(), enabled = !state.working && !selectedMonthClosed) {
                Icon(Icons.Default.Send, null); Spacer(Modifier.width(8.dp)); Text("Request meal cancellation")
            }
            val myRequests = state.requests.filter { it.memberId == state.profile?.memberId && it.date.take(7) == selectedMonth }
                .sortedByDescending { it.createdAt }
            if (myRequests.isNotEmpty()) {
                SectionTitle("My meal requests")
                myRequests.forEach { request ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${request.date} • ${request.meal.label}", style = MaterialTheme.typography.titleMedium)
                                if (request.reason.isNotBlank()) Text(request.reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            AssistChip(onClick = {}, label = {
                                Text(when (request.status) {
                                    RequestStatus.PENDING -> "Pending"
                                    RequestStatus.APPROVED -> "Approved"
                                    RequestStatus.REJECTED -> "Rejected"
                                })
                            })
                        }
                    }
                }
            }
        }
        SectionTitle("$selectedMonth records")
        if (monthAttendance.isEmpty()) NoticeCard("No attendance has been recorded for this month yet.")
        monthAttendance.forEach { record ->
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(state.members.firstOrNull { it.id == record.memberId }?.name ?: record.memberId, style = MaterialTheme.typography.titleMedium)
                        Text("${record.date} • ${record.meal.label} (${record.meal.weight})", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AssistChip(onClick = {}, label = { Text(record.status.name.replace('_', ' ')) })
                }
            }
        }
    }
    if (requestOpen) AlertDialog(onDismissRequest = { requestOpen = false }, title = { Text("Meal cancellation request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date") })
                MealDropdown(requestMeal, { requestMeal = it })
                OutlinedTextField(requestReason, { requestReason = it }, Modifier.fillMaxWidth(), label = { Text("Reason (optional)") }, minLines = 2)
            }
        }, confirmButton = { TextButton(onClick = { vm.submitMealRequest(date, requestMeal, requestReason); requestOpen = false }, enabled = !state.working && date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && date.take(7) == selectedMonth) { Text("Send request") } },
        dismissButton = { TextButton(onClick = { requestOpen = false }) { Text("Cancel") } })
}

@Composable
fun MemberDropdown(members: List<Member>, selectedId: String, onSelected: (String) -> Unit, label: String) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) {
            Text("$label: ${members.firstOrNull { it.id == selectedId }?.name ?: "Select"}")
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            members.sortedBy { it.order }.filter { it.active }.forEach { member ->
                DropdownMenuItem(text = { Text(member.name) }, onClick = { onSelected(member.id); expanded = false })
            }
        }
    }
}

@Composable
fun MealDropdown(selected: MealType, onSelected: (MealType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) { Text("Meal: ${selected.label}") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            MealType.entries.forEach { item -> DropdownMenuItem(text = { Text("${item.label} • ${item.weight}") }, onClick = { onSelected(item); expanded = false }) }
        }
    }
}
