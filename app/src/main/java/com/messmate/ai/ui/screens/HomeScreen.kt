package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messmate.ai.domain.Money
import com.messmate.ai.ui.*

@Composable
fun HomeScreen(state: AppUiState, vm: AppViewModel, onGo: (String) -> Unit) {
    val month = state.currentMonthId
    val statements = remember(state.members, state.attendance, state.market, state.otherExpenses, state.payments, state.config, state.monthlyBills, state.monthRecords) { vm.statements(month) }
    val myStatement = statements.firstOrNull { it.memberId == state.profile?.memberId }
    val meals = state.attendance.filter { it.monthId == month && it.status == com.messmate.ai.domain.AttendanceStatus.PRESENT }.sumOf { it.meal.weight }
    val rate = com.messmate.ai.domain.MessCalculator.mealRate(state.attendance.filter { it.monthId == month }, state.market.filter { it.monthId == month })
    PageColumn {
        Text("Good ${if (java.time.LocalTime.now().hour < 12) "morning" else "day"}, ${state.profile?.fullName?.substringBefore(' ') ?: "there"}", style = MaterialTheme.typography.headlineSmall)
        Text("Here is your mess at a glance.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.shouldRemindAdmin) {
            val reminderText = if (state.config.adminReminderForMonth == state.currentMonthId || state.config.currentMonthId < state.currentMonthId)
                "No next Admin was selected before this month began. Select the next Admin to keep the rotation moving."
            else "Month end is approaching. Select next month's Admin to keep the handover ready."
            NoticeCard(reminderText, Icons.Default.EventAvailable)
        }
        if (state.isAdmin && state.config.nextAdminUid.isNotBlank()) NoticeCard("Next Admin is scheduled for ${state.config.nextAdminEffectiveMonth}.", Icons.Default.SwapHoriz)
        if (state.config.currentAdminUid.isBlank()) {
            NoticeCard("No current Admin is selected yet. The first member can start the rotation.", Icons.Default.AdminPanelSettings)
            Button(onClick = { vm.makeMeFirstAdmin() }, Modifier.fillMaxWidth(), enabled = !state.working) { Text("Make me the first Admin") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Meal rate", Money.format(rate), "Per weighted meal", Modifier.weight(1f))
            MetricTile("Recorded meals", String.format("%.1f", meals), "All members", Modifier.weight(1f))
        }
        if (state.isAdmin) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Market total", Money.format(state.market.filter { it.monthId == month }.sumOf { it.total }), "This month", Modifier.weight(1f))
                MetricTile("Members", state.members.count { it.active }.toString(), "Active", Modifier.weight(1f))
            }
        } else {
            MetricTile("Your current net", Money.format(myStatement?.netPayable ?: 0.0), "Positive = payable • Negative = credit")
        }
        if (state.isAdmin && state.isMonthClosed) NoticeCard("This month is closed. Reopen it with a reason before editing.", Icons.Default.Lock)
        if (state.isAdmin && state.market.any { it.monthId == month } && meals == 0.0) NoticeCard("No Present meals are recorded yet. Market costs cannot be allocated until attendance is entered.", Icons.Default.Info)
        SectionTitle("Quick access")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onGo("MEALS") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Restaurant, null); Spacer(Modifier.width(6.dp)); Text("Meals") }
            FilledTonalButton(onClick = { onGo("MARKET") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.ShoppingBasket, null); Spacer(Modifier.width(6.dp)); Text("Market") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onGo("MESSAGES") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Chat, null); Spacer(Modifier.width(6.dp)); Text("Messages") }
            OutlinedButton(onClick = { onGo("Expenses") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.ReceiptLong, null); Spacer(Modifier.width(6.dp)); Text("Expenses") }
        }
        SectionTitle("Monthly activity")
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Market entries"); Text(state.market.count { it.monthId == month }.toString(), style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Other expenses"); Text(state.otherExpenses.count { it.monthId == month }.toString(), style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Payments recorded"); Text(state.payments.count { it.monthId == month }.toString(), style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Pending meal requests"); Text(state.requests.count { it.status == com.messmate.ai.domain.RequestStatus.PENDING }.toString(), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.notice.isNotBlank()) Text(state.notice, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
}
