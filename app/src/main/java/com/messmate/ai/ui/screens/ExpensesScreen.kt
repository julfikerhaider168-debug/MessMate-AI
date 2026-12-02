package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messmate.ai.domain.*
import com.messmate.ai.ui.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(state: AppUiState, vm: AppViewModel) {
    var section by remember { mutableStateOf("Other expenses") }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(SharingMode.EQUAL) }
    var payer by remember { mutableStateOf(state.members.firstOrNull()?.id.orEmpty()) }
    var individualMember by remember { mutableStateOf(state.members.firstOrNull()?.id.orEmpty()) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var paymentMember by remember { mutableStateOf(state.members.firstOrNull()?.id.orEmpty()) }
    var paymentAmount by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("Cash") }
    var paymentNote by remember { mutableStateOf("") }
    val allocations = remember { mutableStateMapOf<String, String>() }
    var editingExpense by remember { mutableStateOf<OtherExpense?>(null) }
    var editingPayment by remember { mutableStateOf<Payment?>(null) }
    val months = remember(state.otherExpenses, state.payments, state.attendance, state.market, state.monthRecords, state.monthlyBills, state.currentMonthId) {
        (state.otherExpenses.map { it.monthId } + state.payments.map { it.monthId } +
            state.attendance.map { it.monthId } + state.market.map { it.monthId } +
            state.monthRecords.map { it.id } + state.monthlyBills.map { it.monthId } + state.currentMonthId)
            .filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    var selectedMonth by remember(months) { mutableStateOf(months.firstOrNull() ?: state.currentMonthId) }
    LaunchedEffect(selectedMonth) { date = if (selectedMonth == state.currentMonthId) LocalDate.now().toString() else "$selectedMonth-01" }
    val selectedMonthClosed = state.monthRecords.firstOrNull { it.id == selectedMonth }?.closed == true
    PageColumn {
        SectionTitle("Expenses & payments", "Utilities, shared costs and member deposits")
        var monthExpanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { monthExpanded = true }, Modifier.fillMaxWidth()) { Text("Month: $selectedMonth  ▾") }
            DropdownMenu(monthExpanded, { monthExpanded = false }) {
                months.forEach { month -> DropdownMenuItem(text = { Text(month) }, onClick = { selectedMonth = month; monthExpanded = false }) }
            }
        }
        if (selectedMonthClosed) NoticeCard("This month is closed. Expenses and payments are read-only.")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Other expenses", "Payments").forEachIndexed { index, value ->
                SegmentedButton(selected = section == value, onClick = { section = value }, shape = SegmentedButtonDefaults.itemShape(index, 2)) { Text(value) }
            }
        }
        if (section == "Other expenses") {
            if (state.isAdmin && !selectedMonthClosed) GlassCard {
                Text("Add an expense", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Expense name (water, waste, electricity…)") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Total amount (৳)") }, singleLine = true)
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                MemberDropdown(state.members, payer, { payer = it }, "Paid by")
                Text("Sharing rule", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SharingMode.entries.forEach { item ->
                        FilterChip(selected = mode == item, onClick = { mode = item }, label = { Text(item.name.lowercase().replaceFirstChar(Char::uppercase)) })
                    }
                }
                if (mode == SharingMode.CUSTOM) {
                    Text("Enter each member's share. Total shares must equal the expense.", style = MaterialTheme.typography.bodySmall)
                    state.members.filter { it.active }.sortedBy { it.order }.forEach { member ->
                        OutlinedTextField(value = allocations[member.id] ?: "", onValueChange = { allocations[member.id] = it },
                            Modifier.fillMaxWidth(), label = { Text("${member.name} share (৳)") }, singleLine = true)
                    }
                } else if (mode == SharingMode.INDIVIDUAL) {
                    Text("The full expense will be assigned to one member only.", style = MaterialTheme.typography.bodySmall)
                    MemberDropdown(state.members, individualMember, { individualMember = it }, "Charged to")
                }
                val parsed = Money.parse(amount) ?: 0.0
                val customShares = allocations.mapNotNull { (id, value) -> Money.parse(value)?.let { id to it } }.toMap()
                val shares = when (mode) {
                    SharingMode.EQUAL -> emptyMap()
                    SharingMode.CUSTOM -> customShares
                    SharingMode.INDIVIDUAL -> if (individualMember.isNotBlank()) mapOf(individualMember to parsed) else emptyMap()
                }
                if (mode != SharingMode.EQUAL) Text("Allocated: ${Money.format(shares.values.sum())}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val sharesValid = when (mode) {
                    SharingMode.EQUAL -> true
                    SharingMode.CUSTOM -> kotlin.math.abs(Money.round(shares.values.sum()) - parsed) <= 0.001
                    SharingMode.INDIVIDUAL -> individualMember.isNotBlank()
                }
                Button(onClick = {
                    vm.addOtherExpense(title, amount, mode, payer, date, shares)
                    title = ""; amount = ""; allocations.clear()
                }, Modifier.fillMaxWidth(), enabled = !state.working && !selectedMonthClosed && title.isNotBlank() && parsed > 0 && payer.isNotBlank() && sharesValid &&
                    date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && date.take(7) == selectedMonth) { Text("Save expense") }
            }
            val expenses = state.otherExpenses.filter { it.monthId == selectedMonth }
            if (expenses.isEmpty()) NoticeCard("No other expenses recorded this month.")
            expenses.forEach { expense ->
                GlassCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(expense.title, style = MaterialTheme.typography.titleMedium)
                            Text("${expense.date} • ${expense.mode.name.lowercase()} sharing", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Paid by ${state.members.firstOrNull { it.id == expense.paidBy }?.name ?: expense.paidBy}", style = MaterialTheme.typography.labelMedium)
                        }
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            Text(Money.format(expense.amount), style = MaterialTheme.typography.titleMedium)
                            if (state.isAdmin) Row {
                                IconButton(onClick = { editingExpense = expense }, enabled = !selectedMonthClosed) { Icon(Icons.Default.Edit, "Edit") }
                                IconButton(onClick = { vm.deleteOtherExpense(expense) }, enabled = !selectedMonthClosed) { Icon(Icons.Default.Delete, "Delete") }
                            }
                        }
                    }
                }
            }
        } else {
            if (state.isAdmin && !selectedMonthClosed) GlassCard {
                Text("Record a member payment", style = MaterialTheme.typography.titleMedium)
                MemberDropdown(state.members, paymentMember, { paymentMember = it }, "Received from")
                OutlinedTextField(paymentAmount, { paymentAmount = it }, Modifier.fillMaxWidth(), label = { Text("Amount (৳)") }, singleLine = true)
                OutlinedTextField(paymentMethod, { paymentMethod = it }, Modifier.fillMaxWidth(), label = { Text("Payment method (Cash, bKash, Bank…)") }, singleLine = true)
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(paymentNote, { paymentNote = it }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, singleLine = true)
                Button(onClick = { vm.addPayment(paymentMember, paymentAmount, date, paymentMethod, paymentNote); paymentAmount = ""; paymentNote = "" },
                    Modifier.fillMaxWidth(), enabled = !state.working && !selectedMonthClosed && (Money.parse(paymentAmount) ?: 0.0) > 0 &&
                        date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && date.take(7) == selectedMonth) { Text("Save payment") }
            }
            val payments = state.payments.filter { it.monthId == selectedMonth }.sortedByDescending { it.date }
            if (payments.isEmpty()) NoticeCard("No payments recorded this month.")
            payments.forEach { payment ->
                GlassCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(state.members.firstOrNull { it.id == payment.memberId }?.name ?: payment.memberId, style = MaterialTheme.typography.titleMedium)
                            Text("${payment.date} • ${payment.method}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (payment.note.isNotBlank()) Text(payment.note, style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            Text(Money.format(payment.amount), style = MaterialTheme.typography.titleMedium)
                            if (state.isAdmin) Row {
                                IconButton(onClick = { editingPayment = payment }, enabled = !selectedMonthClosed) { Icon(Icons.Default.Edit, "Edit") }
                                IconButton(onClick = { vm.deletePayment(payment) }, enabled = !selectedMonthClosed) { Icon(Icons.Default.Delete, "Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
    editingExpense?.let { expense ->
        EditOtherExpenseDialog(expense, state, onDismiss = { editingExpense = null }, onSave = { changed ->
            vm.updateOtherExpense(changed); editingExpense = null
        })
    }
    editingPayment?.let { payment ->
        EditPaymentDialog(payment, state, onDismiss = { editingPayment = null }, onSave = { changed ->
            vm.updatePayment(changed); editingPayment = null
        })
    }

}


@Composable
private fun EditOtherExpenseDialog(
    expense: OtherExpense,
    state: AppUiState,
    onDismiss: () -> Unit,
    onSave: (OtherExpense) -> Unit
) {
    var title by remember(expense.id) { mutableStateOf(expense.title) }
    var amount by remember(expense.id) { mutableStateOf(expense.amount.toString()) }
    var date by remember(expense.id) { mutableStateOf(expense.date) }
    var mode by remember(expense.id) { mutableStateOf(expense.mode) }
    var payer by remember(expense.id) { mutableStateOf(expense.paidBy) }
    var individualMember by remember(expense.id) { mutableStateOf(expense.shares.keys.firstOrNull() ?: state.members.firstOrNull { it.active }?.id.orEmpty()) }
    val allocations = remember(expense.id) { mutableStateMapOf<String, String>().apply {
        expense.shares.forEach { (id, value) -> put(id, value.toString()) }
    } }
    val shares = allocations.mapNotNull { (id, raw) -> Money.parse(raw)?.let { id to it } }.toMap()
    val value = Money.parse(amount) ?: 0.0
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit other expense") }, text = {
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Expense name") }, singleLine = true)
            OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Amount (৳)") }, singleLine = true)
            OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date YYYY-MM-DD") }, singleLine = true)
            MemberDropdown(state.members, payer, { payer = it }, "Paid by")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SharingMode.entries.forEach { option ->
                    FilterChip(selected = mode == option, onClick = { mode = option }, label = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) })
                }
            }
            if (mode == SharingMode.CUSTOM) {
                state.members.filter { it.active }.sortedBy { it.order }.forEach { member ->
                    OutlinedTextField(allocations[member.id] ?: "", { allocations[member.id] = it }, Modifier.fillMaxWidth(),
                        label = { Text("${member.name} share (৳)") }, singleLine = true)
                }
            } else if (mode == SharingMode.INDIVIDUAL) {
                MemberDropdown(state.members, individualMember, { individualMember = it }, "Charged to")
            }
            val finalShares = when (mode) {
                SharingMode.EQUAL -> emptyMap()
                SharingMode.CUSTOM -> shares
                SharingMode.INDIVIDUAL -> if (individualMember.isNotBlank()) mapOf(individualMember to value) else emptyMap()
            }
            if (mode != SharingMode.EQUAL) Text("Allocated: ${Money.format(finalShares.values.sum())}", style = MaterialTheme.typography.labelMedium)
        }
    }, confirmButton = {
        val finalShares = when (mode) {
            SharingMode.EQUAL -> emptyMap()
            SharingMode.CUSTOM -> shares
            SharingMode.INDIVIDUAL -> if (individualMember.isNotBlank()) mapOf(individualMember to value) else emptyMap()
        }
        val allocationValid = when (mode) {
            SharingMode.EQUAL -> true
            SharingMode.CUSTOM -> kotlin.math.abs(Money.round(finalShares.values.sum()) - value) <= 0.001
            SharingMode.INDIVIDUAL -> individualMember.isNotBlank()
        }
        TextButton(onClick = { onSave(expense.copy(title = title.trim(), amount = value, date = date,
            monthId = date.take(7), mode = mode, paidBy = payer, shares = finalShares)) },
            enabled = !state.working && title.isNotBlank() && value > 0.0 && payer.isNotBlank() && allocationValid &&
                date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { Text("Save changes") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun EditPaymentDialog(
    payment: Payment,
    state: AppUiState,
    onDismiss: () -> Unit,
    onSave: (Payment) -> Unit
) {
    var memberId by remember(payment.id) { mutableStateOf(payment.memberId) }
    var amount by remember(payment.id) { mutableStateOf(payment.amount.toString()) }
    var date by remember(payment.id) { mutableStateOf(payment.date) }
    var method by remember(payment.id) { mutableStateOf(payment.method) }
    var note by remember(payment.id) { mutableStateOf(payment.note) }
    val parsed = Money.parse(amount) ?: 0.0
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit payment") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MemberDropdown(state.members, memberId, { memberId = it }, "Received from")
            OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Amount (৳)") }, singleLine = true)
            OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date YYYY-MM-DD") }, singleLine = true)
            OutlinedTextField(method, { method = it }, Modifier.fillMaxWidth(), label = { Text("Payment method") }, singleLine = true)
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note") }, singleLine = true)
        }
    }, confirmButton = {
        TextButton(onClick = { onSave(payment.copy(memberId = memberId, amount = parsed, date = date,
            monthId = date.take(7), method = method.trim().ifBlank { "Cash" }, note = note.trim())) },
            enabled = !state.working && parsed > 0.0 && memberId.isNotBlank()) { Text("Save changes") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
