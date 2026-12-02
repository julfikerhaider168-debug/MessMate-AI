package com.messmate.ai.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.auth.*
import com.google.firebase.firestore.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.messmate.ai.domain.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class FirebaseRepository(context: Context) {
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val syncMutex = Mutex()
    private val queueTimestampLock = Any()
    @Volatile private var lastQueueTimestamp = 0L
    private val appContext = context.applicationContext
    private val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val dao = LocalDatabase.get(context).dao()
    private val gson = Gson()
    val messId: String = DEFAULT_MESS_ID
    private fun root() = db.collection("messes").document(messId)
    private fun path(collection: String) = "messes/$messId/$collection"
    private fun collection(collection: String) = root().collection(collection)

    suspend fun register(email: String, password: String) = auth.createUserWithEmailAndPassword(email.trim(), password).await()
    suspend fun login(email: String, password: String) = auth.signInWithEmailAndPassword(email.trim(), password).await()
    suspend fun resetPassword(email: String) = auth.sendPasswordResetEmail(email.trim()).await()
    suspend fun signOut() = auth.signOut()
    suspend fun linkEmailPassword(email: String, password: String) {
        val user = auth.currentUser ?: error("Sign in first")
        user.linkWithCredential(EmailAuthProvider.getCredential(email.trim(), password)).await()
    }

    suspend fun initializeMess() {
        if (!hasNetwork()) return
        val existing = root().get().await()
        if (!existing.exists()) {
            val config = MessConfig(initialized = true)
            root().set(gson.toMap(config)).await()
        }
        val members = collection("members").get().await()
        val existingIds = members.documents.map { it.id }.toSet()
        FIXED_MEMBERS.filterNot { it.id in existingIds }.forEach { member ->
            collection("members").document(member.id).set(gson.toMap(member)).await()
        }
    }

    suspend fun <T : Any> loadAll(collectionName: String, type: Class<T>): List<T> {
        val cachePath = path(collectionName)
        val localRows = dao.documents(cachePath)
        val local = localRows.mapNotNull { runCatching { gson.fromJson(it.json, type) }.getOrNull() }
        return try {
            val snapshot = collection(collectionName).get().await()
            val pending = dao.pending().filter { it.collectionPath == cachePath }
            val merged = linkedMapOf<String, String>()
            snapshot.documents.forEach { doc -> merged[doc.id] = gson.toJson(doc.data ?: emptyMap<String, Any>()) }
            if (snapshot.metadata.isFromCache) localRows.forEach { merged.putIfAbsent(it.documentId, it.json) }
            pending.forEach { op ->
                if (op.deleteOperation) merged.remove(op.documentId) else merged[op.documentId] = op.json
            }
            dao.clearCollection(cachePath)
            dao.putDocuments(merged.map { (id, json) -> CachedDocumentEntity(cachePath, id, json) })
            merged.values.mapNotNull { runCatching { gson.fromJson(it, type) }.getOrNull() }
        } catch (_: Exception) { local }
    }

    suspend fun <T : Any> save(collectionName: String, id: String, value: T) {
        val p = path(collectionName)
        val json = gson.toJson(value)
        dao.putDocument(CachedDocumentEntity(p, id, json))
        enqueueOperation(p, id, json, false)
        if (collectionName in setOf("attendance", "market_expenses", "other_expenses", "payments", "members", "monthly_records", "monthly_bills", "meal_requests", "month_events")) {
            val audit = mapOf(
                "id" to UUID.randomUUID().toString(), "action" to "UPSERT", "collection" to collectionName,
                "documentId" to id, "actorUid" to (auth.currentUser?.uid ?: ""),
                "createdAt" to System.currentTimeMillis()
            )
            val auditId = audit["id"] as String
            val auditPath = path("audit_logs")
            val auditJson = gson.toJson(audit)
            dao.putDocument(CachedDocumentEntity(auditPath, auditId, auditJson))
            enqueueOperation(auditPath, auditId, auditJson, false)
        }
        flushPending()
    }

    suspend fun delete(collectionName: String, id: String) {
        val p = path(collectionName)
        dao.deleteDocument(p, id)
        enqueueOperation(p, id, "{}", true)
        val audit = mapOf("id" to UUID.randomUUID().toString(), "action" to "DELETE", "collection" to collectionName,
            "documentId" to id, "actorUid" to (auth.currentUser?.uid ?: ""), "createdAt" to System.currentTimeMillis())
        val auditPath = path("audit_logs")
        val auditId = audit["id"] as String
        val auditJson = gson.toJson(audit)
        dao.putDocument(CachedDocumentEntity(auditPath, auditId, auditJson))
        enqueueOperation(auditPath, auditId, auditJson, false)
        flushPending()
    }

    private fun hasNetwork(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun registerNetworkCallback(onNetworkAvailable: () -> Unit): ConnectivityManager.NetworkCallback {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) { onNetworkAvailable.invoke() }
        }
        connectivity.registerDefaultNetworkCallback(callback)
        return callback
    }

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback?) {
        if (callback != null) runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    suspend fun assignMemberAccount(memberId: String, uid: String, phone: String, email: String, photoUrl: String): Member {
        val ref = collection("members").document(memberId)
        var assigned = Member()
        db.runTransaction { tx ->
            val snapshot = tx.get(ref)
            val current = snapshot.toObject(Member::class.java) ?: FIXED_MEMBERS.first { it.id == memberId }
            require(current.uid.isBlank() || current.uid == uid) { "This member is already linked to another account." }
            assigned = current.copy(uid = uid, phone = phone, email = email, photoUrl = photoUrl)
            tx.set(ref, assigned)
        }.await()
        return assigned
    }

    suspend fun flushPending(): Int = syncMutex.withLock {
        if (!hasNetwork()) return@withLock 0
        var completed = 0
        for (op in dao.pending()) {
            try {
                val ref = db.document("${op.collectionPath}/${op.documentId}")
                if (op.deleteOperation) {
                    withTimeout(8_000) { ref.delete().await() }
                } else {
                    val mapType = object : TypeToken<Map<String, Any>>() {}.type
                    val data: MutableMap<String, Any> = gson.fromJson(op.json, mapType)
                    db.runTransaction { tx ->
                        val current = tx.get(ref)
                        val nextVersion = (current.getLong("_version") ?: 0L) + 1L
                        data["_version"] = nextVersion
                        data["_updatedAt"] = System.currentTimeMillis()
                        data["_updatedBy"] = auth.currentUser?.uid.orEmpty()
                        // Merge-only operations update only their supplied fields. This is used
                        // for Gas settings so a delayed offline Gas write cannot reset Admin rotation.
                        tx.set(ref, data, SetOptions.merge())
                    }.let { task -> withTimeout(8_000) { task.await() } }
                }
                dao.removePending(op.operationId)
                completed++
            } catch (_: Exception) { break }
        }
        completed
    }

    suspend fun config(): MessConfig {
        val p = "messes/$messId"
        val pending = dao.pending().lastOrNull { it.collectionPath == "messes" && it.documentId == messId }
        val base = try {
            val snap = root().get().await()
            (snap.toObject(MessConfig::class.java) ?: MessConfig()).also {
                dao.putDocument(CachedDocumentEntity(p, messId, gson.toJson(it)))
            }
        } catch (_: Exception) {
            dao.document(p, messId)?.let { gson.fromJson(it.json, MessConfig::class.java) } ?: MessConfig()
        }
        if (pending == null) return base
        if (pending.deleteOperation) return MessConfig()
        return if (pending.mergeOnly) mergeConfigPatch(base, pending.json)
        else gson.fromJson(pending.json, MessConfig::class.java)
    }

    suspend fun saveConfig(value: MessConfig) {
        val p = "messes/$messId"
        dao.putDocument(CachedDocumentEntity(p, messId, gson.toJson(value)))
        val patch = mapOf("gasPerPerson" to value.gasPerPerson, "gasByMonth" to value.gasByMonth)
        enqueueOperation("messes", messId, gson.toJson(patch), false, mergeOnly = true)
        flushPending()
    }

    private fun mergeConfigPatch(base: MessConfig, json: String): MessConfig {
        val type = object : TypeToken<Map<String, Any>>() {}.type
        val patch: Map<String, Any> = gson.fromJson(json, type)
        val gas = (patch["gasPerPerson"] as? Number)?.toDouble() ?: base.gasPerPerson
        val gasByMonth = (patch["gasByMonth"] as? Map<*, *>)?.mapNotNull { (key, value) ->
            val month = key as? String
            val amount = (value as? Number)?.toDouble()
            if (month != null && amount != null) month to amount else null
        }?.toMap() ?: base.gasByMonth
        return base.copy(gasPerPerson = gas, gasByMonth = gasByMonth)
    }

    suspend fun initializeFirstAdmin(uid: String, memberId: String): MessConfig {
        var result = MessConfig()
        db.runTransaction { tx ->
            val snap = tx.get(root())
            val old = snap.toObject(MessConfig::class.java) ?: MessConfig()
            if (old.currentAdminUid.isBlank()) {
                result = old.copy(currentAdminUid = uid, currentAdminMemberId = memberId, initialized = true)
                val firstAdminHistory = AdminHistory(
                    fromUid = "", fromMemberId = "", toUid = uid, toMemberId = memberId,
                    effectiveMonth = old.currentMonthId
                )
                tx.set(root(), result)
                tx.set(collection("admin_history").document(firstAdminHistory.id), firstAdminHistory)
            } else result = old
        }.await()
        return result
    }

    suspend fun scheduleAdmin(nextMember: Member, targetMonth: String): MessConfig {
        val currentUid = auth.currentUser?.uid ?: error("Login required")
        var result = MessConfig()
        db.runTransaction { tx ->
            val snap = tx.get(root())
            val old = snap.toObject(MessConfig::class.java) ?: MessConfig()
            require(old.currentAdminUid == currentUid) { "Only current Admin can schedule handover" }
            require(nextMember.uid.isNotBlank()) { "This member has not linked an account yet" }
            result = old.copy(nextAdminUid = nextMember.uid, nextAdminMemberId = nextMember.id,
                nextAdminEffectiveMonth = targetMonth, adminReminderForMonth = "")
            tx.set(root(), result)
        }.await()
        return result
    }

    suspend fun applyDueHandover(monthId: String): MessConfig {
        var result = config()
        if (!hasNetwork()) return result
        return try {
        db.runTransaction { tx ->
            val snap = tx.get(root())
            val old = snap.toObject(MessConfig::class.java) ?: MessConfig()
            if (old.nextAdminUid.isNotBlank() && old.nextAdminEffectiveMonth.isNotBlank() && old.nextAdminEffectiveMonth <= monthId) {
                val history = AdminHistory(
                    fromUid = old.currentAdminUid, fromMemberId = old.currentAdminMemberId,
                    toUid = old.nextAdminUid, toMemberId = old.nextAdminMemberId,
                    effectiveMonth = old.nextAdminEffectiveMonth
                )
                tx.set(collection("admin_history").document(history.id), history)
                result = old.copy(currentAdminUid = old.nextAdminUid, currentAdminMemberId = old.nextAdminMemberId,
                    currentMonthId = monthId, nextAdminUid = "", nextAdminMemberId = "", nextAdminEffectiveMonth = "",
                    adminReminderForMonth = "")
                tx.set(root(), result)
            } else if (old.currentMonthId != monthId) {
                result = old.copy(currentMonthId = monthId,
                    adminReminderForMonth = if (old.nextAdminUid.isBlank() && old.currentAdminUid.isNotBlank()) monthId else old.adminReminderForMonth)
                tx.set(root(), result)
            } else result = old
        }.await()
        result
        } catch (_: Exception) { config() }
    }

    fun <T : Any> listenCollection(collectionName: String, type: Class<T>, onChange: (List<T>) -> Unit): ListenerRegistration =
        collection(collectionName).addSnapshotListener { snapshot, error ->
            if (error == null && snapshot != null) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    val cachePath = path(collectionName)
                    val localRows = dao.documents(cachePath)
                    val pending = dao.pending().filter { it.collectionPath == cachePath }
                    val merged = linkedMapOf<String, String>()
                    snapshot.documents.forEach { doc -> merged[doc.id] = gson.toJson(doc.data ?: emptyMap<String, Any>()) }
                    if (snapshot.metadata.isFromCache) localRows.forEach { merged.putIfAbsent(it.documentId, it.json) }
                    pending.forEach { op -> if (op.deleteOperation) merged.remove(op.documentId) else merged[op.documentId] = op.json }
                    dao.clearCollection(cachePath)
                    dao.putDocuments(merged.map { (id, json) -> CachedDocumentEntity(cachePath, id, json) })
                    val values = merged.values.mapNotNull { runCatching { gson.fromJson(it, type) }.getOrNull() }
                    withContext(Dispatchers.Main) { onChange(values) }
                }
            }
        }

    fun listenConfig(onChange: (MessConfig) -> Unit): ListenerRegistration =
        root().addSnapshotListener { snapshot, error ->
            if (error == null && snapshot != null && snapshot.exists()) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    val pending = dao.pending().lastOrNull { it.collectionPath == "messes" && it.documentId == messId }
                    val remote = snapshot.toObject(MessConfig::class.java) ?: MessConfig()
                    val value = if (pending != null && !pending.deleteOperation) {
                        if (pending.mergeOnly) mergeConfigPatch(remote, pending.json)
                        else gson.fromJson(pending.json, MessConfig::class.java)
                    } else remote
                    dao.putDocument(CachedDocumentEntity("messes/$messId", messId, gson.toJson(value)))
                    withContext(Dispatchers.Main) { onChange(value) }
                }
            }
        }

    fun listenUnreadCount(memberId: String, currentUid: String, onChange: (Int) -> Unit): ListenerRegistration =
        collection("chats").document(memberId).collection("messages")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val unread = snapshot.documents.count { document ->
                        val message = runCatching { document.toObject(ChatMessage::class.java) }.getOrNull()
                        message != null && message.senderUid != currentUid && currentUid !in message.readBy
                    }
                    onChange(unread)
                }
            }

    fun listenMessages(memberId: String, onChange: (List<ChatMessage>) -> Unit): ListenerRegistration =
        collection("chats").document(memberId).collection("messages").orderBy("createdAt")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                        val p = "messes/$messId/chats/$memberId/messages"
                        val localRows = dao.documents(p)
                        val pending = dao.pending().filter { it.collectionPath == p }
                        val merged = linkedMapOf<String, String>()
                        snapshot.documents.forEach { doc -> merged[doc.id] = gson.toJson(doc.data ?: emptyMap<String, Any>()) }
                        if (snapshot.metadata.isFromCache) localRows.forEach { merged.putIfAbsent(it.documentId, it.json) }
                        pending.forEach { op -> if (op.deleteOperation) merged.remove(op.documentId) else merged[op.documentId] = op.json }
                        dao.clearCollection(p)
                        dao.putDocuments(merged.map { (id, json) -> CachedDocumentEntity(p, id, json) })
                        val values = merged.values.mapNotNull { runCatching { gson.fromJson(it, ChatMessage::class.java) }.getOrNull() }
                            .sortedBy { it.createdAt }
                        withContext(Dispatchers.Main) { onChange(values) }
                    }
                }
            }

    suspend fun messages(memberId: String): List<ChatMessage> {
        val p = "messes/$messId/chats/$memberId/messages"
        val localRows = dao.documents(p)
        val merged = linkedMapOf<String, String>()
        localRows.forEach { merged[it.documentId] = it.json }
        return try {
            val snapshot = collection("chats").document(memberId).collection("messages").orderBy("createdAt").get().await()
            snapshot.documents.forEach { doc -> merged[doc.id] = gson.toJson(doc.data ?: emptyMap<String, Any>()) }
            dao.pending().filter { it.collectionPath == p }.forEach { op ->
                if (op.deleteOperation) merged.remove(op.documentId) else merged[op.documentId] = op.json
            }
            dao.clearCollection(p)
            dao.putDocuments(merged.map { (id, json) -> CachedDocumentEntity(p, id, json) })
            merged.values.mapNotNull { runCatching { gson.fromJson(it, ChatMessage::class.java) }.getOrNull() }
                .sortedBy { it.createdAt }
        } catch (_: Exception) {
            dao.pending().filter { it.collectionPath == p }.forEach { op ->
                if (op.deleteOperation) merged.remove(op.documentId) else merged[op.documentId] = op.json
            }
            merged.values.mapNotNull { runCatching { gson.fromJson(it, ChatMessage::class.java) }.getOrNull() }
                .sortedBy { it.createdAt }
        }
    }

    suspend fun markMessagesRead(memberId: String, uid: String) {
        if (uid.isBlank()) return
        val unread = messages(memberId).filter { it.senderUid != uid && uid !in it.readBy }
        unread.forEach { message -> queueMessage(message.copy(readBy = (message.readBy + uid).distinct())) }
        if (unread.isNotEmpty()) flushPending()
    }

    suspend fun sendMessage(message: ChatMessage) {
        queueMessage(message)
        flushPending()
    }

    private suspend fun queueMessage(message: ChatMessage) {
        val p = "messes/$messId/chats/${message.memberId}/messages"
        val json = gson.toJson(message)
        dao.putDocument(CachedDocumentEntity(p, message.id, json))
        enqueueOperation(p, message.id, json, false)
    }


    private suspend fun enqueueOperation(collectionPath: String, documentId: String, json: String, delete: Boolean, mergeOnly: Boolean = false) {
        val latestStored = dao.pending().maxOfOrNull { it.createdAt } ?: 0L
        val timestamp = synchronized(queueTimestampLock) {
            maxOf(System.currentTimeMillis(), lastQueueTimestamp + 1L, latestStored + 1L)
                .also { lastQueueTimestamp = it }
        }
        dao.enqueue(PendingOperationEntity(UUID.randomUUID().toString(), collectionPath, documentId, json, delete, timestamp, mergeOnly))
    }

    private fun Gson.toMap(value: Any): Map<String, Any> {
        val type = object : TypeToken<Map<String, Any>>() {}.type
        return fromJson(toJson(value), type)
    }

    suspend fun pendingCount(): Int = dao.pendingCount()
}
