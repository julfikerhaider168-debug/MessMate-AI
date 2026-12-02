package com.messmate.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import com.messmate.ai.domain.*
import com.messmate.ai.ui.*

@Composable
fun MoreScreen(state: AppUiState, vm: AppViewModel, initialPage: String, onPage: (String) -> Unit) {
    var page by remember(initialPage) { mutableStateOf(if (initialPage in listOf("Expenses", "Members", "Reports", "Admin AI", "Settings")) initialPage else "Overview") }
    Column(Modifier.fillMaxSize()) {
        if (page != "Overview") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Start) {
                TextButton(onClick = { page = "Overview"; onPage("Overview") }) { Icon(Icons.Default.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("More") }
            }
        }
        when {
            page == "Admin AI" && !state.isAdmin -> {
                LaunchedEffect(state.isAdmin) { page = "Overview"; onPage("Overview") }
                PageColumn { NoticeCard("The Offline AI workspace is available to the current Admin only.") }
            }
            page == "Expenses" -> ExpensesScreen(state, vm)
            page == "Members" -> MembersScreen(state, vm)
            page == "Reports" -> ReportsScreen(state, vm)
            page == "Admin AI" -> AdminAiScreen(state, vm)
            page == "Settings" -> SettingsScreen(state, vm)
            else -> PageColumn {
                SectionTitle("More tools", "Management, reports and preferences")
                MoreEntry("Expenses & payments", "Utility bills, custom shares and deposits", Icons.Default.ReceiptLong) { page = "Expenses"; onPage("Expenses") }
                MoreEntry("Members", "Eight members and individual rent", Icons.Default.Groups) { page = "Members"; onPage("Members") }
                MoreEntry("Reports", "Monthly statements and totals", Icons.Default.Assessment) { page = "Reports"; onPage("Reports") }
                if (state.isAdmin) MoreEntry("Offline AI workspace", "Bangla command parser and calculation helpers", Icons.Default.AutoAwesome) { page = "Admin AI"; onPage("Admin AI") }
                MoreEntry("Settings", "Admin handover, month close and preferences", Icons.Default.Settings) { page = "Settings"; onPage("Settings") }
            }
        }
    }
}

@Composable
private fun MoreEntry(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        ListItem(headlineContent = { Text(title) }, supportingContent = { Text(subtitle) }, leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) })
    }
}

@Composable
fun MembersScreen(state: AppUiState, vm: AppViewModel) {
    val rentInputs = remember { mutableStateMapOf<String, String>() }
    val rentMonths = remember(state.monthRecords, state.attendance, state.market, state.otherExpenses, state.payments, state.currentMonthId) {
        (state.monthRecords.filter { !it.closed }.map { it.id } + state.attendance.map { it.monthId } +
            state.market.map { it.monthId } + state.otherExpenses.map { it.monthId } + state.payments.map { it.monthId } +
            state.currentMonthId).filter { month -> month.isNotBlank() && state.monthRecords.firstOrNull { it.id == month }?.closed != true }
            .distinct().sortedDescending()
    }
    var selectedRentMonth by remember(rentMonths) { mutableStateOf(rentMonths.firstOrNull() ?: state.currentMonthId) }
    PageColumn {
        SectionTitle("Mess members", "Fixed member order • Eight members")
        var rentMonthExpanded by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Rent month", style = MaterialTheme.typography.titleMedium)
            Box {
                OutlinedButton(onClick = { rentMonthExpanded = true }) { Text(selectedRentMonth + " ▾") }
                DropdownMenu(rentMonthExpanded, { rentMonthExpanded = false }) {
                    rentMonths.forEach { month -> DropdownMenuItem(text = { Text(month) }, onClick = { selectedRentMonth = month; rentMonthExpanded = false }) }
                }
            }
        }
        val selectedRentMonthClosed = state.monthRecords.firstOrNull { it.id == selectedRentMonth }?.closed == true
        if (selectedRentMonthClosed) NoticeCard("$selectedRentMonth is closed. Reopen it before changing rent.", Icons.Default.Lock)
        state.members.sortedBy { it.order }.forEach { member ->
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (member.photoUrl.isNotBlank() && !state.lowPerformanceMode) AsyncImage(model = member.photoUrl, contentDescription = "${member.name} profile picture",
                            modifier = Modifier.size(42.dp).clip(CircleShape))
                        else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
                            Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Text(member.name.take(1), color = MaterialTheme.colorScheme.onPrimaryContainer) }
                        }
                        Column {
                        Text("${member.order}. ${member.name}", style = MaterialTheme.typography.titleMedium)
                        if (member.email.isNotBlank()) Text(member.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (member.phone.isNotBlank()) Text(member.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (member.uid.isBlank()) "Account not linked yet" else "Account linked", style = MaterialTheme.typography.labelSmall,
                            color = if (member.uid.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        }
                    }
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                        Text("Rent", style = MaterialTheme.typography.labelSmall)
                        Text(Money.format(member.rentFor(selectedRentMonth)), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (state.isAdmin) {
                    val rentKey = "${member.id}:$selectedRentMonth"
                    OutlinedTextField(rentInputs[rentKey] ?: member.rentFor(selectedRentMonth).toString(), { rentInputs[rentKey] = it },
                        Modifier.fillMaxWidth(), label = { Text("Rent for $selectedRentMonth (৳)") }, singleLine = true)
                    OutlinedButton(onClick = { vm.saveMemberRent(member.id, rentInputs[rentKey] ?: member.rentFor(selectedRentMonth).toString(), selectedRentMonth) },
                        Modifier.fillMaxWidth(), enabled = !state.working && !selectedRentMonthClosed) { Text("Save rent") }
                }
            }
        }
    }
}

@Composable
fun ReportsScreen(state: AppUiState, vm: AppViewModel) {
    val months = remember(state.attendance, state.market, state.otherExpenses, state.payments, state.monthRecords) {
        (state.monthRecords.map { it.id } + state.attendance.map { it.monthId } + state.market.map { it.monthId } +
            state.otherExpenses.map { it.monthId } + state.payments.map { it.monthId } + state.currentMonthId).filter { it.isNotBlank() }.distinct().sortedDescending()
    }
    var selectedMonth by remember(months) { mutableStateOf(months.firstOrNull() ?: state.currentMonthId) }
    val statements = remember(selectedMonth, state.members, state.attendance, state.market, state.otherExpenses, state.payments, state.config, state.monthlyBills, state.monthRecords) { vm.statements(selectedMonth) }
    val visible = if (state.isAdmin) statements else statements.filter { it.memberId == state.profile?.memberId }
    val marketTotal = state.market.filter { it.monthId == selectedMonth }.sumOf { it.total }
    val closed = state.monthRecords.firstOrNull { it.id == selectedMonth }?.closed == true
    PageColumn {
        SectionTitle("Monthly reports", "Transparent breakdown of meal cost, shared expenses, credits and payments")
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) { Text("Month: $selectedMonth  ▾") }
            DropdownMenu(expanded, { expanded = false }) {
                months.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { selectedMonth = m; expanded = false }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Market total", Money.format(marketTotal), "Selected month", Modifier.weight(1f))
            MetricTile("Meal rate", Money.format(statements.firstOrNull()?.mealRate ?: 0.0), "Per weighted meal", Modifier.weight(1f))
        }
        if (closed) NoticeCard("This month is closed. These totals are treated as historical records.", Icons.Default.Lock)
        if (marketTotal > 0.0 && MessCalculator.totalWeightedMeals(state.attendance.filter { it.monthId == selectedMonth }) == 0.0) {
            NoticeCard("No present meals are recorded for this month. The meal rate is not calculable yet, so market payer credits are held at zero until attendance is entered.")
        }
        if (state.isAdmin) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("All members", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { vm.shareReport(selectedMonth) }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(5.dp)); Text("Share CSV") }
            }
        } else SectionTitle("Your statement")
        visible.forEach { b ->
            val member = state.members.firstOrNull { it.id == b.memberId }
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(member?.name ?: b.memberId, style = MaterialTheme.typography.titleMedium)
                    Text(Money.format(b.netPayable), style = MaterialTheme.typography.titleLarge,
                        color = if (b.netPayable < 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
                ReportLine("Weighted meals", String.format("%.1f", b.weightedMeals))
                ReportLine("Meal rate", Money.format(b.mealRate))
                ReportLine("Meal cost", Money.format(b.mealCost))
                ReportLine("Gas", Money.format(b.gas))
                ReportLine("Rent", Money.format(b.rent))
                ReportLine("Other expense share", Money.format(b.otherShare))
                ReportLine("Total cost", Money.format(b.totalCost))
                HorizontalDivider()
                ReportLine("Cash payments", "− ${Money.format(b.cashPayments)}")
                ReportLine("Market paid credit", "− ${Money.format(b.marketPaidCredit)}")
                ReportLine("Other expense paid credit", "− ${Money.format(b.otherPaidCredit)}")
                HorizontalDivider()
                ReportLine(if (b.netPayable >= 0) "Net payable" else "Net credit", Money.format(kotlin.math.abs(b.netPayable)), true)
            }
        }
        if (state.isAdmin) {
            val totalNet = statements.sumOf { it.netPayable }
            NoticeCard("Combined member balance: ${Money.format(totalNet)}. Positive means the mess is still owed; negative means credits exceed bills.")
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
        Text(value, style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun AdminAiScreen(state: AppUiState, vm: AppViewModel) {
    var command by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ParsedAdminCommand?>(null) }
    var paidBy by remember { mutableStateOf(state.profile?.memberId ?: state.members.firstOrNull()?.id.orEmpty()) }
    val today = java.time.LocalDate.now().toString()
    val namedMember = state.members.firstOrNull { command.contains(it.name, ignoreCase = true) }
    val namedStatement = namedMember?.let { vm.statements().firstOrNull { row -> row.memberId == it.id } }
    val queryAnswer = when {
        command.contains("মিল রেট") || command.contains("meal rate", true) -> "এই মাসের Meal Rate: ${Money.format(MessCalculator.mealRate(state.attendance.filter { it.monthId == state.currentMonthId }, state.market.filter { it.monthId == state.currentMonthId }))}"
        command.contains("মোট বাজার") || command.contains("market total", true) -> "এই মাসের মোট বাজার: ${Money.format(state.market.filter { it.monthId == state.currentMonthId }.sumOf { it.total })}"
        command.contains("মোট মিল") || command.contains("total meals", true) -> "এই মাসের মোট Weighted Meals: ${String.format("%.1f", MessCalculator.totalWeightedMeals(state.attendance.filter { it.monthId == state.currentMonthId }))}"
        namedMember != null && (command.contains("বিল") || command.contains("bill", true)) -> "${namedMember.name}-এর বর্তমান Net Payable: ${Money.format(namedStatement?.netPayable ?: 0.0)}"
        namedMember != null && (command.contains("মিল") || command.contains("meal", true)) -> "${namedMember.name}-এর Weighted Meals: ${String.format("%.1f", namedStatement?.weightedMeals ?: 0.0)}"
        else -> ""
    }
    PageColumn {
        SectionTitle("Offline AI workspace", "Works on-device • No online AI service is used")
        NoticeCard("The parser creates a draft only. Check the extracted details and confirm before anything is saved.", Icons.Default.AutoAwesome)
        GlassCard {
            OutlinedTextField(command, { command = it; result = null }, Modifier.fillMaxWidth(), label = { Text("বাংলায় বা English-এ কমান্ড লিখুন") }, minLines = 3)
            Text("উদাহরণ: চাল ৫ কেজি ৭০ টাকা  •  শাহীন দুপুরে খাবে না  •  মিল রেট কত?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { result = OfflineCommandParser.parse(command, state.members, today) }, Modifier.fillMaxWidth(), enabled = command.isNotBlank()) { Text("Parse command") }
        }
        if (queryAnswer.isNotBlank() && command.isNotBlank()) {
            GlassCard { Text("Calculated result", style = MaterialTheme.typography.titleMedium); Text(queryAnswer) }
        }
        when (val parsed = result) {
            is ParsedAdminCommand.MarketDraft -> GlassCard {
                Text("Market entry draft", style = MaterialTheme.typography.titleMedium)
                ReportLine("Item", parsed.item)
                ReportLine("Quantity", "${parsed.quantity} ${parsed.unit}")
                ReportLine("Unit price", Money.format(parsed.unitPrice))
                ReportLine("Line total", Money.format(parsed.total), true)
                MemberDropdown(state.members, paidBy, { paidBy = it }, "Paid by")
                Button(onClick = { vm.saveAiMarketDraft(parsed, paidBy); result = null; command = "" }, Modifier.fillMaxWidth(), enabled = !state.isMonthClosed) { Text("Confirm and save market item") }
            }
            is ParsedAdminCommand.AttendanceDraft -> GlassCard {
                Text("Attendance draft", style = MaterialTheme.typography.titleMedium)
                ReportLine("Member", state.members.firstOrNull { it.id == parsed.memberId }?.name ?: parsed.memberId)
                ReportLine("Date", parsed.date)
                ReportLine("Meal", parsed.meal.label)
                ReportLine("Status", parsed.status.name)
                Button(onClick = { vm.applyAiAttendanceDraft(parsed); result = null; command = "" }, Modifier.fillMaxWidth(), enabled = !state.isMonthClosed) { Text("Confirm attendance change") }
            }
            is ParsedAdminCommand.Unknown -> if (queryAnswer.isBlank()) NoticeCard(parsed.explanation)
            null -> Unit
        }
        SectionTitle("Parser capability")
        Text("""• Item, quantity, unit and unit-price extraction
• Bangla member-name matching
• Meal and attendance command drafts
• Offline meal-rate, market-total and weighted-meal calculations""", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsScreen(state: AppUiState, vm: AppViewModel) {
    var selectedNext by remember { mutableStateOf("") }
    var reopenReason by remember { mutableStateOf("") }
    val openMonths = remember(state.monthRecords, state.attendance, state.market, state.otherExpenses, state.payments, state.currentMonthId) {
        (state.monthRecords.filter { !it.closed }.map { it.id } + state.attendance.map { it.monthId } + state.market.map { it.monthId } + state.otherExpenses.map { it.monthId } +
            state.payments.map { it.monthId } + state.currentMonthId).filter { month ->
            month.isNotBlank() && state.monthRecords.firstOrNull { it.id == month }?.closed != true
        }.distinct().sortedDescending()
    }
    var selectedOpenMonth by remember(openMonths) { mutableStateOf(openMonths.firstOrNull() ?: state.currentMonthId) }
    var gas by remember(state.config.gasByMonth, state.config.gasPerPerson, selectedOpenMonth) {
        mutableStateOf(state.config.gasFor(selectedOpenMonth).toString())
    }
    var linkEmail by remember { mutableStateOf(state.authUser?.email.orEmpty()) }
    var linkPassword by remember { mutableStateOf("") }
    val context = LocalContext.current
    PageColumn {
        SectionTitle("Settings", "Account, theme and monthly administration")
        GlassCard {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!state.profile?.photoUrl.isNullOrBlank() && !state.lowPerformanceMode) AsyncImage(model = state.profile?.photoUrl, contentDescription = "Profile picture",
                    modifier = Modifier.size(52.dp).clip(CircleShape))
                else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Text((state.profile?.fullName ?: "M").take(1), style = MaterialTheme.typography.titleLarge) }
                }
                Column {
                    Text(state.profile?.fullName ?: "Account", style = MaterialTheme.typography.titleMedium)
                    Text(state.authUser?.email.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Member: ${state.currentMember?.name ?: "Not linked"}")
            Text(if (state.profile?.photoUrl.isNullOrBlank()) "Profile picture: optional" else "Google profile picture connected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Dark theme"); Switch(checked = state.darkTheme, onCheckedChange = vm::setTheme)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Reduce motion")
                    Text("Use instant tab changes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = state.reduceMotion, onCheckedChange = vm::setReduceMotion)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Low performance mode")
                    Text("Skip remote profile images", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = state.lowPerformanceMode, onCheckedChange = vm::setLowPerformanceMode)
            }
            TextButton(onClick = { vm.signOut() }) { Text("Sign out") }
        }
        if (state.authUser?.providerData?.none { it.providerId == "password" } == true) {
            GlassCard {
                Text("Add email and password sign-in", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(linkEmail, { linkEmail = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
                OutlinedTextField(linkPassword, { linkPassword = it }, Modifier.fillMaxWidth(), label = { Text("New password") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), singleLine = true)
                Button(onClick = { vm.linkEmailPassword(linkEmail, linkPassword); linkPassword = "" }, Modifier.fillMaxWidth(), enabled = linkEmail.isNotBlank() && linkPassword.length >= 6) { Text("Link email/password to this account") }
            }
        }
        if (state.authUser?.providerData?.none { it.providerId == "google.com" } == true) {
            GlassCard {
                Text("Link Google sign-in", style = MaterialTheme.typography.titleMedium)
                Text("Use the same Firebase account with both Google and Email/Password.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { vm.linkGoogleAccount(context) }, Modifier.fillMaxWidth(), enabled = !state.working) {
                    Text("Link Google account")
                }
            }
        }
        if (state.isAdmin) {
            GlassCard {
                Text("Current Admin", style = MaterialTheme.typography.titleMedium)
                Text(state.currentMember?.name ?: state.config.currentAdminMemberId)
                Text("Admin identity is the currently assigned member account. It changes on the scheduled month handover.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Gas charge per person for $selectedOpenMonth", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(gas, { gas = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("৳ Amount") })
                OutlinedButton(onClick = { vm.saveGas(gas, selectedOpenMonth) }, Modifier.fillMaxWidth(), enabled = !state.working && !state.monthRecords.any { it.id == selectedOpenMonth && it.closed }) { Text("Save gas charge") }
            }
            GlassCard {
                Text("Monthly Admin handover", style = MaterialTheme.typography.titleMedium)
                Text("Select the next month's Admin. The handover applies when that month starts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val candidates = state.members.filter { it.active && it.uid.isNotBlank() && it.uid != state.config.currentAdminUid }.sortedBy { it.order }
                var expanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) {
                        Text(candidates.firstOrNull { it.id == selectedNext }?.name ?: "Select next Admin")
                    }
                    DropdownMenu(expanded, { expanded = false }) {
                        candidates.forEach { member -> DropdownMenuItem(text = { Text(member.name) }, onClick = { selectedNext = member.id; expanded = false }) }
                    }
                }
                Text("Effective month: ${java.time.YearMonth.now().plusMonths(1)}")
                Button(onClick = { vm.scheduleNextAdmin(selectedNext) }, Modifier.fillMaxWidth(), enabled = selectedNext.isNotBlank() && !state.working) { Text("Schedule Admin handover") }
                if (state.config.nextAdminUid.isNotBlank()) {
                    NoticeCard("Scheduled: ${state.members.firstOrNull { it.id == state.config.nextAdminMemberId }?.name} • ${state.config.nextAdminEffectiveMonth}")
                } else Text("No next Admin selected. Current Admin stays in place until a selection is made.", style = MaterialTheme.typography.bodySmall)
            }
            GlassCard {
                Text("Month closing", style = MaterialTheme.typography.titleMedium)
                Text("Close a month after checking attendance, market, expenses and payments. A bill snapshot is saved for every active member.", style = MaterialTheme.typography.bodySmall)
                if (openMonths.isNotEmpty()) {
                    var openMonthExpanded by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { openMonthExpanded = true }, Modifier.fillMaxWidth()) { Text("Select month to close: $selectedOpenMonth") }
                    DropdownMenu(openMonthExpanded, { openMonthExpanded = false }) {
                        openMonths.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { selectedOpenMonth = m; openMonthExpanded = false }) }
                    }
                    Button(onClick = { vm.closeMonth(selectedOpenMonth) }, Modifier.fillMaxWidth(), enabled = !state.working) { Text("Close selected month") }
                } else NoticeCard("There are no open months to close.", Icons.Default.Lock)
                val closedMonths = state.monthRecords.filter { it.closed }.map { it.id }.distinct().sortedDescending()
                var selectedClosedMonth by remember(closedMonths) { mutableStateOf(closedMonths.firstOrNull().orEmpty()) }
                if (closedMonths.isNotEmpty()) {
                    var expandedMonth by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { expandedMonth = true }, Modifier.fillMaxWidth()) { Text("Reopen month: ${selectedClosedMonth.ifBlank { "Select month" }}") }
                    DropdownMenu(expandedMonth, { expandedMonth = false }) {
                        closedMonths.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { selectedClosedMonth = m; expandedMonth = false }) }
                    }
                    OutlinedTextField(reopenReason, { reopenReason = it }, Modifier.fillMaxWidth(), label = { Text("Reason for reopening") }, minLines = 2)
                    Button(onClick = { vm.reopenMonth(selectedClosedMonth, reopenReason); reopenReason = "" }, Modifier.fillMaxWidth(),
                        enabled = selectedClosedMonth.isNotBlank() && reopenReason.isNotBlank() && !state.working) { Text("Reopen selected month") }
                }
            }
            if (state.monthEvents.isNotEmpty()) GlassCard {
                Text("Month history", style = MaterialTheme.typography.titleMedium)
                state.monthEvents.take(12).forEach { event ->
                    Text("${event.monthId} • ${if (event.type == "REOPENED") "Reopened" else "Closed"}", style = MaterialTheme.typography.bodyMedium)
                    if (event.reason.isNotBlank()) Text(event.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                }
            }
            if (state.adminHistory.isNotEmpty()) GlassCard {
                Text("Admin history", style = MaterialTheme.typography.titleMedium)
                state.adminHistory.forEach { item ->
                    Text("${state.members.firstOrNull { it.id == item.fromMemberId }?.name ?: item.fromMemberId} → ${state.members.firstOrNull { it.id == item.toMemberId }?.name ?: item.toMemberId}", style = MaterialTheme.typography.bodyMedium)
                    Text("Effective ${item.effectiveMonth}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            NoticeCard("Current Admin: ${state.members.firstOrNull { it.id == state.config.currentAdminMemberId }?.name ?: "Not selected"}. Admin tools appear for the currently assigned member.")
        }
        GlassCard {
            Text("Data sync", style = MaterialTheme.typography.titleMedium)
            Text("Pending offline changes: ${state.pendingSyncCount}")
            Button(onClick = { vm.syncNow() }, Modifier.fillMaxWidth(), enabled = !state.working) { Icon(Icons.Default.Sync, null); Spacer(Modifier.width(8.dp)); Text("Sync now") }
        }
    }
}
