package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messmate.ai.domain.*
import com.messmate.ai.ui.*
import java.time.LocalDate

@Composable
fun MarketScreen(state: AppUiState, vm: AppViewModel) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var item by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("kg") }
    var price by remember { mutableStateOf("") }
    var paidBy by remember { mutableStateOf(state.members.firstOrNull()?.id.orEmpty()) }
    var note by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<MarketEntry?>(null) }
    val months = remember(state.market, state.attendance, state.otherExpenses, state.payments, state.monthRecords, state.monthlyBills, state.currentMonthId) {
        (state.market.map { it.monthId } + state.attendance.map { it.monthId } +
            state.otherExpenses.map { it.monthId } + state.payments.map { it.monthId } +
            state.monthRecords.map { it.id } + state.monthlyBills.map { it.monthId } + state.currentMonthId)
            .filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    var selectedMonth by remember(months) { mutableStateOf(months.firstOrNull() ?: state.currentMonthId) }
    LaunchedEffect(selectedMonth) { date = if (selectedMonth == state.currentMonthId) LocalDate.now().toString() else "$selectedMonth-01" }
    val monthClosed = state.monthRecords.firstOrNull { it.id == selectedMonth }?.closed == true
    val entries = state.market.filter { it.monthId == selectedMonth }.sortedByDescending { it.date }
    PageColumn {
        SectionTitle("Market book", "Every item is a separate entry. Total = quantity × unit price.")
        var monthExpanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { monthExpanded = true }, Modifier.fillMaxWidth()) { Text("Month: $selectedMonth  ▾") }
            DropdownMenu(monthExpanded, { monthExpanded = false }) {
                months.forEach { month -> DropdownMenuItem(text = { Text(month) }, onClick = { selectedMonth = month; monthExpanded = false }) }
            }
        }
        if (monthClosed) NoticeCard("This month is closed. Market entries are read-only.")
        if (state.isAdmin && !monthClosed) GlassCard {
            Text("Add market item", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
            OutlinedTextField(item, { item = it }, Modifier.fillMaxWidth(), label = { Text("Item name") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(quantity, { quantity = it }, Modifier.weight(1f), label = { Text("Quantity") }, singleLine = true)
                OutlinedTextField(unit, { unit = it }, Modifier.weight(1f), label = { Text("Unit (kg/pcs)") }, singleLine = true)
            }
            OutlinedTextField(price, { price = it }, Modifier.fillMaxWidth(), label = { Text("Unit price (৳)") }, singleLine = true)
            MemberDropdown(state.members, paidBy, { paidBy = it }, "Paid by")
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, singleLine = true)
            val parsedQty = Quantity.parse(quantity) ?: 0.0
            val parsedPrice = Money.parse(price) ?: 0.0
            Text("Line total: ${Money.format(parsedQty * parsedPrice)}", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { vm.addMarket(date, item, quantity, unit, price, paidBy, note); item = ""; quantity = ""; price = ""; note = "" },
                Modifier.fillMaxWidth(), enabled = !state.working && !monthClosed && item.isNotBlank() && parsedQty > 0 && unit.isNotBlank() &&
                    paidBy.isNotBlank() && price.isNotBlank() && date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && date.take(7) == selectedMonth) { Text("Save market item") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$selectedMonth entries", style = MaterialTheme.typography.titleMedium)
            Text(Money.format(entries.sumOf { it.total }), style = MaterialTheme.typography.titleLarge)
        }
        if (entries.isEmpty()) NoticeCard("No market purchases recorded this month.")
        entries.forEach { entry ->
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.item, style = MaterialTheme.typography.titleMedium)
                        Text("${entry.date} • ${entry.quantity} ${entry.unit} × ${Money.format(entry.unitPrice)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Paid by ${state.members.firstOrNull { it.id == entry.paidBy }?.name ?: entry.paidBy}", style = MaterialTheme.typography.labelMedium)
                        if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                        Text(Money.format(entry.total), style = MaterialTheme.typography.titleMedium)
                        if (state.isAdmin) {
                            TextButton(onClick = { editing = entry }, enabled = !monthClosed) { Text("Edit") }
                            IconButton(onClick = { vm.deleteMarket(entry) }, enabled = !monthClosed) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
        }
    }
    editing?.let { entry ->
        MarketEditDialog(entry, state, onDismiss = { editing = null }, onSave = { changed -> vm.updateMarket(changed); editing = null })
    }
}

@Composable
private fun MarketEditDialog(entry: MarketEntry, state: AppUiState, onDismiss: () -> Unit, onSave: (MarketEntry) -> Unit) {
    var date by remember(entry.id) { mutableStateOf(entry.date) }
    var item by remember(entry.id) { mutableStateOf(entry.item) }
    var quantity by remember(entry.id) { mutableStateOf(entry.quantity.toString()) }
    var unit by remember(entry.id) { mutableStateOf(entry.unit) }
    var unitPrice by remember(entry.id) { mutableStateOf(entry.unitPrice.toString()) }
    var payer by remember(entry.id) { mutableStateOf(entry.paidBy) }
    var note by remember(entry.id) { mutableStateOf(entry.note) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit market item") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Date YYYY-MM-DD") }, singleLine = true)
            OutlinedTextField(item, { item = it }, Modifier.fillMaxWidth(), label = { Text("Item") }, singleLine = true)
            OutlinedTextField(quantity, { quantity = it }, Modifier.fillMaxWidth(), label = { Text("Quantity") }, singleLine = true)
            OutlinedTextField(unit, { unit = it }, Modifier.fillMaxWidth(), label = { Text("Unit") }, singleLine = true)
            OutlinedTextField(unitPrice, { unitPrice = it }, Modifier.fillMaxWidth(), label = { Text("Unit price") }, singleLine = true)
            MemberDropdown(state.members, payer, { payer = it }, "Paid by")
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note") }, singleLine = true)
        }
    }, confirmButton = {
        TextButton(onClick = {
            val q = Quantity.parse(quantity) ?: 0.0
            val price = Money.parse(unitPrice) ?: 0.0
            onSave(entry.copy(date = date, monthId = date.take(7), item = item.trim(), quantity = q, unit = unit.trim(), unitPrice = price, paidBy = payer, note = note))
        }, enabled = !state.working && item.isNotBlank() && (Quantity.parse(quantity) ?: 0.0) > 0 && unit.isNotBlank() && payer.isNotBlank()) { Text("Save changes") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
