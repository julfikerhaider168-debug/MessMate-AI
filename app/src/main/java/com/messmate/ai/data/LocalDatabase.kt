package com.messmate.ai.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration

@Entity(tableName = "cached_documents", primaryKeys = ["collectionPath", "documentId"])
data class CachedDocumentEntity(
    val collectionPath: String,
    val documentId: String,
    val json: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_operations")
data class PendingOperationEntity(
    @PrimaryKey val operationId: String,
    val collectionPath: String,
    val documentId: String,
    val json: String,
    val deleteOperation: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val mergeOnly: Boolean = false
)

@Dao
interface LocalDao {
    @Query("SELECT * FROM cached_documents WHERE collectionPath = :path ORDER BY updatedAt DESC")
    suspend fun documents(path: String): List<CachedDocumentEntity>
    @Query("SELECT * FROM cached_documents WHERE collectionPath = :path AND documentId = :id LIMIT 1")
    suspend fun document(path: String, id: String): CachedDocumentEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDocument(document: CachedDocumentEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDocuments(documents: List<CachedDocumentEntity>)
    @Query("DELETE FROM cached_documents WHERE collectionPath = :path")
    suspend fun clearCollection(path: String)
    @Query("DELETE FROM cached_documents WHERE collectionPath = :path AND documentId = :id")
    suspend fun deleteDocument(path: String, id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(operation: PendingOperationEntity)
    @Query("SELECT * FROM pending_operations ORDER BY createdAt ASC")
    suspend fun pending(): List<PendingOperationEntity>
    @Query("DELETE FROM pending_operations WHERE operationId = :id")
    suspend fun removePending(id: String)
    @Query("SELECT COUNT(*) FROM pending_operations")
    suspend fun pendingCount(): Int
}

@Database(entities = [CachedDocumentEntity::class, PendingOperationEntity::class], version = 2, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun dao(): LocalDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pending_operations ADD COLUMN mergeOnly INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile private var INSTANCE: LocalDatabase? = null
        fun get(context: Context): LocalDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, LocalDatabase::class.java, "messmate-local.db")
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration().build().also { INSTANCE = it }
        }
    }
}
