package com.messmate.ai.ui

import android.app.Application
import android.content.Intent
import android.content.ClipData
import androidx.core.content.FileProvider
import java.io.File
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.ListenerRegistration
import android.net.ConnectivityManager
import com.messmate.ai.data.FirebaseRepository
import com.messmate.ai.data.GoogleAuth
import com.messmate.ai.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

private const val COLLECTION_MEMBERS = "members"

data class AppUiState(
    val loading: Boolean = false,
    val working: Boolean = false,
    val error: String = "",
    val notice: String = "",
    val authUser: FirebaseUser? = null,
    val profile: UserProfile? = null,
    val config: MessConfig = MessConfig(),
    val members: List<Member> = FIXED_MEMBERS,
    val attendance: List<AttendanceRecord> = emptyList(),
    val market: List<MarketEntry> = emptyList(),
    val otherExpenses: List<OtherExpense> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val monthlyBills: List<BillStatement> = emptyList(),
    val requests: List<MealRequest> = emptyList(),
    val monthRecord: MonthRecord = MonthRecord(),
    val monthRecords: List<MonthRecord> = emptyList(),
    val adminHistory: List<AdminHistory> = emptyList(),
    val monthEvents: List<MonthEvent> = emptyList(),
    val selectedChatMemberId: String = "",
    val chatMessages: List<ChatMessage> = emptyList(),
    val unreadCounts: Map<String, Int> = emptyMap(),
    val pendingSyncCount: Int = 0,
    val darkTheme: Boolean = true,
    val reduceMotion: Boolean = false,
    val lowPerformanceMode: Boolean = false
) {
    val isSignedIn: Boolean get() = authUser != null
    val profileComplete: Boolean get() = profile?.completed == true
    val isAdmin: Boolean get() = authUser?.uid?.let { it.isNotBlank() && it == config.currentAdminUid } == true
    val currentMonthId: String get() = YearMonth.now().toString()
    val currentMember: Member? get() = profile?.memberId?.let { id -> members.firstOrNull { it.id == id } }
    val isMonthClosed: Boolean get() = monthRecord.closed
    val shouldRemindAdmin: Boolean get() {
        if (!isAdmin || config.nextAdminUid.isNotBlank()) return false
        val today = LocalDate.now()
        val endWindowStarts = today.lengthOfMonth() - 4
        return today.dayOfMonth >= endWindowStarts || config.adminReminderForMonth == currentMonthId || config.currentMonthId < currentMonthId
    }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FirebaseRepository(application)
    private val googleAuth = GoogleAuth(application, repository)
    private val realtimeListeners = mutableListOf<ListenerRegistration>()
    private val unreadListeners = mutableListOf<ListenerRegistration>()
    private var unreadListenerKey: String = ""
    private var chatListener: ListenerRegistration? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val preferences = application.getSharedPreferences("settings", 0)
    private val _state = MutableStateFlow(AppUiState(
        darkTheme = preferences.getBoolean("dark", true),
        reduceMotion = preferences.getBoolean("reduce_motion", false),
        lowPerformanceMode = preferences.getBoolean("low_performance", false)
    ))
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    init {
        val user = repository.auth.currentUser
        _state.value = _state.value.copy(authUser = user)
        if (user != null) viewModelScope.launch { loadForUser() }
    }

    private fun update(block: (AppUiState) -> AppUiState) { _state.value = block(_state.value) }
    private fun fail(error: Throwable) {
        update { it.copy(working = false, loading = false, error = error.message ?: "Something went wrong") }
    }
    private suspend fun <T : Any> safeLoad(name: String, type: Class<T>): List<T> =
        runCatching { repository.loadAll(name, type) }.getOrDefault(emptyList())

    fun clearMessages() = update { it.copy(error = "", notice = "") }
    fun setTheme(dark: Boolean) {
        preferences.edit().putBoolean("dark", dark).apply()
        update { it.copy(darkTheme = dark) }
    }
    fun setReduceMotion(enabled: Boolean) {
        preferences.edit().putBoolean("reduce_motion", enabled).apply()
        update { it.copy(reduceMotion = enabled) }
    }
    fun setLowPerformanceMode(enabled: Boolean) {
        preferences.edit().putBoolean("low_performance", enabled).apply()
        update { it.copy(lowPerformanceMode = enabled) }
    }

    fun signIn(email: String, password: String) = runAuth { repository.login(email, password); loadForUser() }
    fun register(email: String, password: String) = runAuth { repository.register(email, password); loadForUser() }
    fun resetPassword(email: String) = runAuth { repository.resetPassword(email); update { it.copy(notice = "Password reset email sent.") } }
    fun googleSignIn(context: Context) = runAuth { googleAuth.signIn(context); loadForUser() }
    fun linkGoogleAccount(context: Context) = runAuth {
        googleAuth.linkToCurrentAccount(context)
        update { it.copy(notice = "Google sign-in linked to this account.") }
        loadForUser()
    }
    fun linkEmailPassword(email: String, password: String) = runAuth {
        repository.linkEmailPassword(email, password)
        update { it.copy(notice = "Email/password sign-in linked to this account.") }
        loadForUser()
    }
    fun signOut() = viewModelScope.launch {
        realtimeListeners.forEach { it.remove() }
        realtimeListeners.clear()
        unreadListeners.forEach { it.remove() }
        unreadListeners.clear(); unreadListenerKey = ""
        chatListener?.remove(); chatListener = null
        repository.unregisterNetworkCallback(networkCallback); networkCallback = null
        repository.signOut()
        val previous = _state.value
        update { AppUiState(authUser = null, darkTheme = previous.darkTheme,
            reduceMotion = previous.reduceMotion, lowPerformanceMode = previous.lowPerformanceMode) }
    }

    private fun runAuth(action: suspend () -> Unit) = viewModelScope.launch {
        update { it.copy(working = true, error = "", notice = "") }
        runCatching { action() }.onFailure(::fail).onSuccess { update { it.copy(working = false) } }
    }

    private suspend fun loadForUser() {
        val user = repository.auth.currentUser ?: run { update { it.copy(authUser = null) }; return }
        update { it.copy(loading = true, working = false, error = "", authUser = user) }
        runCatching {
            repository.initializeMess()
            val profile = safeLoad("users", UserProfile::class.java).firstOrNull { it.uid == user.uid }
            val members = safeLoad(COLLECTION_MEMBERS, Member::class.java).ifEmpty { FIXED_MEMBERS }
            update { it.copy(profile = profile, members = members.sortedBy { member -> member.order }, loading = false) }
            if (profile?.completed == true) { startRealtimeListeners(); refreshData().join() }
        }.onFailure(::fail)
    }

    private fun startRealtimeListeners() {
        if (networkCallback == null) {
            networkCallback = repository.registerNetworkCallback {
                viewModelScope.launch { repository.flushPending(); refreshData().join() }
            }
        }
        realtimeListeners.forEach { it.remove() }
        realtimeListeners.clear()
        realtimeListeners += repository.listenConfig { config ->
            update { it.copy(config = config) }
            syncUnreadListeners()
        }
        realtimeListeners += repository.listenCollection(COLLECTION_MEMBERS, Member::class.java) { items ->
            update { it.copy(members = items.sortedBy { member -> member.order }) }
            syncUnreadListeners()
        }
        realtimeListeners += repository.listenCollection("attendance", AttendanceRecord::class.java) { items -> update { it.copy(attendance = items) } }
        realtimeListeners += repository.listenCollection("market_expenses", MarketEntry::class.java) { items -> update { it.copy(market = items) } }
        realtimeListeners += repository.listenCollection("other_expenses", OtherExpense::class.java) { items -> update { it.copy(otherExpenses = items) } }
        realtimeListeners += repository.listenCollection("payments", Payment::class.java) { items -> update { it.copy(payments = items) } }
        realtimeListeners += repository.listenCollection("monthly_bills", BillStatement::class.java) { items -> update { it.copy(monthlyBills = items) } }
        realtimeListeners += repository.listenCollection("meal_requests", MealRequest::class.java) { items -> update { it.copy(requests = items) } }
        realtimeListeners += repository.listenCollection("monthly_records", MonthRecord::class.java) { items ->
            val current = items.firstOrNull { it.id == YearMonth.now().toString() } ?: MonthRecord()
            update { it.copy(monthRecords = items, monthRecord = current) }
        }
        realtimeListeners += repository.listenCollection("admin_history", AdminHistory::class.java) { items ->
            update { it.copy(adminHistory = items.sortedByDescending { item -> item.changedAt }) }
        }
        realtimeListeners += repository.listenCollection("month_events", MonthEvent::class.java) { items ->
            update { it.copy(monthEvents = items.sortedByDescending { item -> item.createdAt }) }
        }
        syncUnreadListeners()
    }

    private fun syncUnreadListeners() {
        val s = _state.value
        val uid = s.authUser?.uid?.takeIf { it.isNotBlank() } ?: return
        if (!s.profileComplete) return
        val memberIds = if (s.isAdmin) s.members.filter { it.active }.map { it.id }
            else listOfNotNull(s.profile?.memberId?.takeIf { it.isNotBlank() })
        val key = uid + "|" + memberIds.sorted().joinToString(",")
        if (key == unreadListenerKey) return
        unreadListeners.forEach { it.remove() }
        unreadListeners.clear()
        unreadListenerKey = key
        update { it.copy(unreadCounts = memberIds.associateWith { 0 }) }
        memberIds.forEach { memberId ->
            unreadListeners += repository.listenUnreadCount(memberId, uid) { count ->
                update { current -> current.copy(unreadCounts = current.unreadCounts + (memberId to count)) }
            }
        }
    }

    override fun onCleared() {
        realtimeListeners.forEach { it.remove() }
        unreadListeners.forEach { it.remove() }
        chatListener?.remove()
        repository.unregisterNetworkCallback(networkCallback)
        super.onCleared()
    }

    fun completeProfile(memberId: String, fullName: String, phone: String, contactEmail: String) = viewModelScope.launch {
        val user = repository.auth.currentUser ?: return@launch
        val name = fullName.trim()
        val number = phone.trim()
        val email = contactEmail.trim()
        if (name.isBlank() || number.isBlank() || email.isBlank() || memberId.isBlank()) {
            update { it.copy(error = "Name, phone, email and member are required.") }; return@launch
        }
        if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email)) {
            update { it.copy(error = "Enter a valid email address.") }; return@launch
        }
        update { it.copy(working = true, error = "") }
        runCatching {
            repository.initializeMess()
            require(FIXED_MEMBERS.any { it.id == memberId }) { "Member not found" }
            val profile = UserProfile(user.uid, memberId, name, number, email, user.photoUrl?.toString().orEmpty(), true)
            repository.assignMemberAccount(memberId, user.uid, number, email, user.photoUrl?.toString().orEmpty())
            repository.save("users", user.uid, profile)
            update { it.copy(profile = profile, notice = "Profile saved.") }
            startRealtimeListeners()
            refreshData().join()
        }.onFailure(::fail).onSuccess { update { it.copy(working = false) } }
    }

    fun refreshData() = viewModelScope.launch {
        update { it.copy(loading = true, error = "") }
        runCatching {
            repository.flushPending()
            val month = YearMonth.now().toString()
            var config = repository.config()
            config = repository.applyDueHandover(month)
            val members = safeLoad(COLLECTION_MEMBERS, Member::class.java).ifEmpty { FIXED_MEMBERS }
            val attendance = safeLoad("attendance", AttendanceRecord::class.java)
            val market = safeLoad("market_expenses", MarketEntry::class.java)
            val other = safeLoad("other_expenses", OtherExpense::class.java)
            val payments = safeLoad("payments", Payment::class.java)
            val monthlyBills = safeLoad("monthly_bills", BillStatement::class.java)
            val requests = safeLoad("meal_requests", MealRequest::class.java)
            val monthRecords = safeLoad("monthly_records", MonthRecord::class.java)
            val monthRecord = monthRecords.firstOrNull { it.id == month } ?: MonthRecord(id = month)
            val adminHistory = safeLoad("admin_history", AdminHistory::class.java).sortedByDescending { it.changedAt }
            val monthEvents = safeLoad("month_events", MonthEvent::class.java).sortedByDescending { it.createdAt }
            val profile = _state.value.profile
            update { it.copy(config = config, members = members.sortedBy { m -> m.order }, attendance = attendance,
                market = market, otherExpenses = other, payments = payments, monthlyBills = monthlyBills, requests = requests,
                monthRecord = monthRecord, monthRecords = monthRecords, adminHistory = adminHistory, monthEvents = monthEvents, loading = false) }
            if (profile?.memberId?.isNotBlank() == true) loadThread(profile.memberId)
            val pendingCount = repository.pendingCount()
            update { it.copy(pendingSyncCount = pendingCount) }
        }.onFailure(::fail)
    }

    fun syncNow() = viewModelScope.launch {
        update { it.copy(working = true, error = "") }
        runCatching { repository.flushPending(); refreshData().join() }
            .onFailure(::fail).onSuccess { update { it.copy(working = false, notice = "Sync complete.") } }
    }

    fun makeMeFirstAdmin() = viewModelScope.launch {
        if (_state.value.working) return@launch
        val profile = _state.value.profile ?: return@launch
        val uid = repository.auth.currentUser?.uid ?: return@launch
        update { it.copy(working = true, error = "") }
        runCatching {
            val result = repository.initializeFirstAdmin(uid, profile.memberId)
            check(result.currentAdminUid == uid) { "Another member has already been selected as the first Admin." }
            refreshData().join()
        }.onFailure(::fail).onSuccess { update { it.copy(working = false, notice = "Current Admin selected.") } }
    }

    fun scheduleNextAdmin(memberId: String) = viewModelScope.launch {
        if (_state.value.working) return@launch
        if (!_state.value.isAdmin) { update { it.copy(error = "Only the current Admin can schedule a handover.") }; return@launch }
        val next = _state.value.members.firstOrNull { it.id == memberId && it.active } ?: run {
            update { it.copy(error = "Select an active member") }; return@launch
        }
        if (next.uid.isBlank() || next.uid == repository.auth.currentUser?.uid) {
            update { it.copy(error = "Select another member with a linked account") }; return@launch
        }
        val target = YearMonth.now().plusMonths(1).toString()
        update { it.copy(working = true, error = "") }
        runCatching { repository.scheduleAdmin(next, target); refreshData().join() }
            .onFailure(::fail).onSuccess { update { it.copy(working = false, notice = "Next Admin scheduled for $target.") } }
    }

    fun saveAttendance(date: String, memberId: String, meal: MealType, status: AttendanceStatus) = runAdminWrite {
        requireValidDate(date)
        requireMonthOpen(date.take(7))
        require(_state.value.members.any { it.id == memberId && it.active }) { "Select an active member" }
        val month = date.take(7)
        val id = "${date}_${memberId}_${meal.name}"
        repository.save("attendance", id, AttendanceRecord(id, month, date, memberId, meal, status))
        refreshData().join()
    }

    fun addMarket(date: String, item: String, quantity: String, unit: String, unitPrice: String, paidBy: String, note: String) = runAdminWrite {
        requireValidDate(date)
        requireMonthOpen(date.take(7))
        val q = Quantity.parse(quantity) ?: error("Enter a valid quantity")
        val price = Money.parse(unitPrice) ?: error("Enter a valid unit price")
        require(item.isNotBlank() && unit.isNotBlank() && paidBy.isNotBlank() && q > 0) { "Complete all market fields" }
        require(_state.value.members.any { it.id == paidBy && it.active }) { "Select an active member as payer" }
        val entry = MarketEntry(date = date, monthId = date.take(7), item = item.trim(), quantity = q,
            unit = unit.trim(), unitPrice = price, paidBy = paidBy, note = note.trim())
        repository.save("market_expenses", entry.id, entry)
        refreshData().join()
    }

    fun updateMarket(entry: MarketEntry) = runAdminWrite {
        requireValidDate(entry.date)
        require(entry.monthId == entry.date.take(7)) { "Market month must match its date" }
        requireMonthOpen(entry.monthId)
        require(entry.item.isNotBlank() && entry.quantity.isFinite() && entry.quantity > 0.0 &&
            entry.unit.isNotBlank() && entry.unitPrice.isFinite() && entry.unitPrice >= 0.0 && entry.paidBy.isNotBlank())
        require(_state.value.members.any { it.id == entry.paidBy && it.active }) { "Select an active member as payer" }
        repository.save("market_expenses", entry.id, entry.copy(item = entry.item.trim(), unit = entry.unit.trim(), note = entry.note.trim(), updatedAt = System.currentTimeMillis()))
        refreshData().join()
    }

    fun deleteMarket(entry: MarketEntry) = runAdminWrite {
        requireMonthOpen(entry.monthId); repository.delete("market_expenses", entry.id); refreshData().join()
    }

    fun addOtherExpense(title: String, amount: String, mode: SharingMode, payer: String, date: String, shares: Map<String, Double>) = runAdminWrite {
        requireValidDate(date)
        requireMonthOpen(date.take(7))
        val value = Money.parse(amount) ?: error("Enter a valid amount")
        require(value > 0.0) { "Expense amount must be greater than zero" }
        require(title.isNotBlank() && payer.isNotBlank()) { "Title and payer are required" }
        require(_state.value.members.any { it.id == payer && it.active }) { "Select an active member as payer" }
        val expense = OtherExpense(title = title.trim(), amount = value, mode = mode, paidBy = payer,
            date = date, monthId = date.take(7), shares = shares)
        if (mode != SharingMode.EQUAL) {
            require(shares.values.all { it.isFinite() && it >= 0.0 } && shares.keys.all { id -> _state.value.members.any { it.id == id && it.active } }) { "Choose valid active-member shares." }
            require(kotlin.math.abs(Money.round(shares.values.sum()) - value) <= 0.001) { "Member shares must add up to the expense total." }
            if (mode == SharingMode.INDIVIDUAL) require(shares.size == 1 && shares.values.singleOrNull() == value) {
                "Individual expenses must be assigned in full to exactly one member."
            }
        }
        repository.save("other_expenses", expense.id, expense)
        refreshData().join()
    }

    fun addPayment(memberId: String, amount: String, date: String, method: String, note: String) = runAdminWrite {
        requireValidDate(date)
        requireMonthOpen(date.take(7))
        val value = Money.parse(amount) ?: error("Enter a valid payment")
        require(value > 0 && memberId.isNotBlank()) { "Select member and amount" }
        require(_state.value.members.any { it.id == memberId && it.active }) { "Select an active member" }
        val payment = Payment(memberId = memberId, monthId = date.take(7), amount = value, date = date, method = method, note = note)
        repository.save("payments", payment.id, payment)
        refreshData().join()
    }

    private fun knownMonthIds(): List<String> {
        val s = _state.value
        return (s.monthRecords.map { it.id } + s.attendance.map { it.monthId } + s.market.map { it.monthId } +
            s.otherExpenses.map { it.monthId } + s.payments.map { it.monthId } + s.currentMonthId)
            .filter { it.matches(Regex("\\d{4}-\\d{2}")) }.distinct().sorted()
    }

    fun saveMemberRent(memberId: String, rent: String, monthId: String = _state.value.currentMonthId) = runAdminWrite {
        runCatching { YearMonth.parse(monthId) }.getOrElse { error("Month must be YYYY-MM") }
        requireMonthOpen(monthId)
        val value = Money.parse(rent) ?: error("Enter a valid rent")
        val member = _state.value.members.firstOrNull { it.id == memberId } ?: error("Member not found")
        val rentHistory = member.rentByMonth.toMutableMap()
        if (monthId == _state.value.currentMonthId) {
            val frozenHistory = knownMonthIds().filter { it < monthId }.associateWith { member.rentFor(it) }
            rentHistory.putAll(frozenHistory)
            rentHistory[monthId] = value
            repository.save(COLLECTION_MEMBERS, memberId, member.copy(rent = value, rentByMonth = rentHistory))
        } else {
            rentHistory[monthId] = value
            repository.save(COLLECTION_MEMBERS, memberId, member.copy(rentByMonth = rentHistory))
        }
        refreshData().join()
    }

    fun saveGas(value: String, monthId: String = _state.value.currentMonthId) = runAdminWrite {
        runCatching { YearMonth.parse(monthId) }.getOrElse { error("Month must be YYYY-MM") }
        requireMonthOpen(monthId)
        val gas = Money.parse(value) ?: error("Enter a valid gas charge")
        val config = _state.value.config
        val gasHistory = config.gasByMonth.toMutableMap()
        if (monthId == _state.value.currentMonthId) {
            val frozenHistory = knownMonthIds().filter { it < monthId }.associateWith { config.gasFor(it) }
            gasHistory.putAll(frozenHistory)
            gasHistory[monthId] = gas
            repository.saveConfig(config.copy(gasPerPerson = gas, gasByMonth = gasHistory))
        } else {
            gasHistory[monthId] = gas
            repository.saveConfig(config.copy(gasByMonth = gasHistory))
        }
        refreshData().join()
    }

    fun submitMealRequest(date: String, meal: MealType, reason: String) = viewModelScope.launch {
        if (_state.value.working) return@launch
        runCatching { LocalDate.parse(date) }.getOrElse { update { it.copy(error = "Date must be YYYY-MM-DD") }; return@launch }
        val profile = _state.value.profile ?: return@launch
        if (_state.value.members.none { it.id == profile.memberId && it.active }) {
            update { it.copy(error = "Your linked member is not active.") }; return@launch
        }
        if (_state.value.monthRecords.any { it.id == date.take(7) && it.closed }) {
            update { it.copy(error = "This month is closed. Meal requests cannot be added.") }
            return@launch
        }
        if (_state.value.requests.any { it.memberId == profile.memberId && it.date == date && it.meal == meal && it.status == RequestStatus.PENDING }) {
            update { it.copy(error = "A pending request already exists for this meal.") }; return@launch
        }
        val request = MealRequest(memberId = profile.memberId, requesterUid = profile.uid, date = date, meal = meal, reason = reason)
        val msg = ChatMessage(memberId = profile.memberId, senderUid = profile.uid, senderName = profile.fullName,
            body = "Meal cancellation request: ${meal.label} on $date. ${reason.trim()}", type = MessageType.MEAL_REQUEST, requestId = request.id)
        update { it.copy(working = true, error = "") }
        runCatching { repository.save("meal_requests", request.id, request); repository.sendMessage(msg); loadThread(profile.memberId); refreshData().join() }
            .onFailure(::fail).onSuccess { update { it.copy(working = false, notice = "Request sent to Admin. Attendance was not changed.") } }
    }

    fun reviewMealRequest(request: MealRequest, approve: Boolean) = runAdminWrite {
        check(request.status == RequestStatus.PENDING) { "This request has already been reviewed." }
        if (approve) requireMonthOpen(request.date.take(7))
        if (approve) {
            val id = "${request.date}_${request.memberId}_${request.meal.name}"
            repository.save("attendance", id, AttendanceRecord(id, request.date.take(7), request.date,
                request.memberId, request.meal, AttendanceStatus.ABSENT))
        }
        repository.save("meal_requests", request.id, request.copy(status = if (approve) RequestStatus.APPROVED else RequestStatus.REJECTED,
            reviewedBy = repository.auth.currentUser?.uid.orEmpty(), reviewedAt = System.currentTimeMillis()))
        refreshData().join()
    }

    fun loadThread(memberId: String) = viewModelScope.launch {
        val messages = repository.messages(memberId)
        update { it.copy(selectedChatMemberId = memberId, chatMessages = messages) }
        chatListener?.remove()
        chatListener = repository.listenMessages(memberId) { latest ->
            update { it.copy(selectedChatMemberId = memberId, chatMessages = latest) }
        }
        repository.markMessagesRead(memberId, repository.auth.currentUser?.uid.orEmpty())
        val updatedMessages = repository.messages(memberId)
        val pendingCount = repository.pendingCount()
        update { it.copy(chatMessages = updatedMessages, pendingSyncCount = pendingCount) }
    }

    fun sendChatMessage(memberId: String, body: String) = viewModelScope.launch {
        val s = _state.value
        val profile = s.profile ?: return@launch
        val threadExists = s.members.any { it.id == memberId && it.active }
        if (!threadExists || (!s.isAdmin && memberId != profile.memberId)) {
            update { it.copy(error = "This conversation is not available.") }; return@launch
        }
        if (body.isBlank() || s.working) return@launch
        val message = ChatMessage(memberId = memberId, senderUid = profile.uid, senderName = profile.fullName, body = body.trim())
        runCatching {
            repository.sendMessage(message)
            val pendingCount = repository.pendingCount()
            update { it.copy(pendingSyncCount = pendingCount) }
            loadThread(memberId)
        }.onFailure(::fail)
    }

    fun closeMonth(month: String = YearMonth.now().toString()) = runAdminWrite {
        val parsedMonth = runCatching { YearMonth.parse(month) }.getOrElse { error("Month must be YYYY-MM") }
        require(!parsedMonth.isAfter(YearMonth.now())) { "A future month cannot be closed." }
        requireMonthOpen(month)
        check(_state.value.requests.none { it.date.take(7) == month && it.status == RequestStatus.PENDING }) {
            "Review all pending meal cancellation requests before closing this month."
        }
        val monthAttendance = _state.value.attendance.filter { it.monthId == month }
        val monthMarket = _state.value.market.filter { it.monthId == month }
        check(MessCalculator.totalMarket(monthMarket) <= 0.0 || MessCalculator.totalWeightedMeals(monthAttendance) > 0.0) {
            "This month has market expenses but no Present meals. Correct attendance before closing the month."
        }
        val bills = statements(month)
        bills.forEach { repository.save("monthly_bills", "${month}_${it.memberId}", it) }
        val actor = repository.auth.currentUser?.uid.orEmpty()
        val now = System.currentTimeMillis()
        repository.save("monthly_records", month, MonthRecord(month, true, now, actor))
        repository.save("month_events", UUID.randomUUID().toString(), MonthEvent(monthId = month, type = "CLOSED", actorUid = actor, createdAt = now))
        refreshData().join()
    }

    fun reopenMonth(month: String, reason: String) = runAdminWrite {
        require(reason.isNotBlank()) { "Write a reason for reopening the month" }
        val old = _state.value.monthRecords.firstOrNull { it.id == month } ?: error("Month record not found")
        check(old.closed) { "This month is not closed." }
        val actor = repository.auth.currentUser?.uid.orEmpty()
        val now = System.currentTimeMillis()
        repository.save("monthly_records", month, old.copy(closed = false, reopenedAt = now, reopenReason = reason.trim()))
        repository.save("month_events", UUID.randomUUID().toString(), MonthEvent(monthId = month, type = "REOPENED", reason = reason.trim(), actorUid = actor, createdAt = now))
        refreshData().join()
    }

    fun statements(month: String = YearMonth.now().toString()): List<BillStatement> {
        val s = _state.value
        val isClosed = s.monthRecords.firstOrNull { it.id == month }?.closed == true
        val snapshot = s.monthlyBills.filter { it.monthId == month }.associateBy { it.memberId }
        val calculated = MessCalculator.monthStatements(s.members, month, s.attendance, s.market, s.otherExpenses, s.payments, s.config.gasFor(month))
        if (isClosed && snapshot.isNotEmpty()) {
            return calculated.map { snapshot[it.memberId] ?: it }
                .sortedBy { b -> s.members.firstOrNull { it.id == b.memberId }?.order ?: 99 }
        }
        return calculated
    }

    fun applyAiAttendanceDraft(draft: ParsedAdminCommand.AttendanceDraft) =
        saveAttendance(draft.date, draft.memberId, draft.meal, draft.status)

    fun saveAiMarketDraft(draft: ParsedAdminCommand.MarketDraft, paidBy: String) {
        addMarket(LocalDate.now().toString(), draft.item, draft.quantity.toString(), draft.unit,
            draft.unitPrice.toString(), paidBy, "Added from offline command parser")
    }



    fun shareReport(month: String) {
        if (!_state.value.isAdmin) {
            update { it.copy(error = "Reports can be shared by the current Admin.") }
            return
        }
        val s = _state.value
        val rows = statements(month)
        val memberNames = s.members.associate { it.id to it.name }
        val header = listOf("Month", "Member", "Weighted meals", "Meal rate", "Meal cost", "Gas", "Rent", "Other share", "Total cost", "Cash payments", "Market credit", "Other expense credit", "Net payable")
        fun cell(value: String): String = "\"${value.replace("\"", "\"\"")}\""
        val csv = buildString {
            appendLine(header.joinToString(",") { cell(it) })
            rows.forEach { b ->
                val values = listOf(month, memberNames[b.memberId] ?: b.memberId,
                    b.weightedMeals.toString(), b.mealRate.toString(), b.mealCost.toString(), b.gas.toString(),
                    b.rent.toString(), b.otherShare.toString(), b.totalCost.toString(), b.cashPayments.toString(),
                    b.marketPaidCredit.toString(), b.otherPaidCredit.toString(), b.netPayable.toString())
                appendLine(values.joinToString(",") { cell(it) })
            }
        }
        runCatching {
            val context = getApplication<Application>()
            val exportDirectory = File(context.cacheDir, "reports").apply { mkdirs() }
            val reportFile = File(exportDirectory, "messmate-report-$month.csv")
            reportFile.writeText("\uFEFF$csv", Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", reportFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "MessMate AI report - $month")
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "MessMate CSV report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share monthly report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure(::fail)
    }

    private fun requireValidDate(date: String) {
        runCatching { LocalDate.parse(date) }.getOrElse { error("Date must be YYYY-MM-DD") }
    }

    private fun requireMonthOpen(monthId: String) {
        val record = _state.value.monthRecords.firstOrNull { it.id == monthId }
        check(record?.closed != true) { "This month is closed. Reopen it with a reason before editing." }
    }

    fun updateOtherExpense(item: OtherExpense) = runAdminWrite {
        requireValidDate(item.date)
        require(item.monthId == item.date.take(7)) { "Expense month must match its date" }
        requireMonthOpen(item.monthId)
        require(item.title.isNotBlank() && item.paidBy.isNotBlank() && item.amount.isFinite() && item.amount > 0.0)
        val activeIds = _state.value.members.filter { it.active }.sortedBy { it.order }.map { it.id }
        require(item.paidBy in activeIds) { "Select an active payer" }
        if (item.mode != SharingMode.EQUAL) {
            require(item.shares.values.all { it.isFinite() && it >= 0.0 }) { "Invalid share amount." }
            require(kotlin.math.abs(Money.round(item.shares.values.sum()) - Money.round(item.amount)) <= 0.001) { "Shares must add up to the expense total." }
            require(item.shares.keys.all { it in activeIds }) { "Invalid member allocation." }
            if (item.mode == SharingMode.INDIVIDUAL) require(item.shares.size == 1 && item.shares.values.singleOrNull() == Money.round(item.amount)) {
                "Individual expenses must be assigned in full to exactly one member."
            }
        }
        repository.save("other_expenses", item.id, item); refreshData().join()
    }

    fun updatePayment(item: Payment) = runAdminWrite {
        requireValidDate(item.date)
        require(item.monthId == item.date.take(7)) { "Payment month must match its date" }
        requireMonthOpen(item.monthId)
        require(item.amount.isFinite() && item.amount > 0.0 && _state.value.members.any { it.id == item.memberId && it.active })
        repository.save("payments", item.id, item); refreshData().join()
    }

    fun deleteOtherExpense(item: OtherExpense) = runAdminWrite {
        requireMonthOpen(item.monthId); repository.delete("other_expenses", item.id); refreshData().join()
    }

    fun deletePayment(item: Payment) = runAdminWrite {
        requireMonthOpen(item.monthId); repository.delete("payments", item.id); refreshData().join()
    }

    private fun runAdminWrite(action: suspend () -> Unit) = viewModelScope.launch {
        val s = _state.value
        if (s.working) return@launch
        if (!s.isAdmin) { update { it.copy(error = "This action is available to the current Admin only.") }; return@launch }
        update { it.copy(working = true, error = "", notice = "") }
        runCatching { action() }.onFailure(::fail).onSuccess { update { it.copy(working = false) } }
    }
}
