package com.projectbaby.ai.memory

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val providerTag: String = "Hybrid",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "sheet_rows")
data class SheetRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sheetName: String = "Baby Vision Sheet",
    val col1: String = "",
    val col2: String = "",
    val col3: String = "",
    val col4: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val summary: String,
    val severity: String = "INFO",
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAtMs DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateSessionTitle(id: Long, title: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentMessages(sessionId: Long, limit: Int = 16): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("SELECT COUNT(*) FROM chat_messages")
    suspend fun getTotalMessageCount(): Int
}

@Dao
interface SheetDao {
    @Query("SELECT * FROM sheet_rows WHERE sheetName = :sheetName ORDER BY id ASC")
    fun observeRowsForSheet(sheetName: String): Flow<List<SheetRowEntity>>

    @Query("SELECT DISTINCT sheetName FROM sheet_rows ORDER BY updatedAtMs DESC")
    fun observeSheetNames(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRow(row: SheetRowEntity): Long

    @Update
    suspend fun updateRow(row: SheetRowEntity)

    @Query("DELETE FROM sheet_rows WHERE id = :id")
    suspend fun deleteRow(id: Long)

    @Query("DELETE FROM sheet_rows WHERE sheetName = :sheetName")
    suspend fun clearSheet(sheetName: String)
}

@Dao
interface AuditDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestampMs DESC LIMIT 50")
    fun observeRecentLogs(): Flow<List<AuditLogEntity>>
    fun observeRecentAudit(): Flow<List<AuditLogEntity>> = observeRecentLogs()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(item: AuditLogEntity): Long

    @Query("DELETE FROM audit_logs WHERE id NOT IN (SELECT id FROM audit_logs ORDER BY timestampMs DESC LIMIT 200)")
    suspend fun pruneOldLogs()
}

/**
 * Room + SQLCipher AES-256 Encrypted Local Memory Database (history.db).
 * Passphrase is hardware-protected inside Android Keystore via ZeroTrustVault.
 */
@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        SheetRowEntity::class,
        AuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BabyDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun sheetDao(): SheetDao
    abstract fun auditDao(): AuditDao

    companion object {
        @Volatile
        private var INSTANCE: BabyDatabase? = null

        fun getInstance(context: Context, vault: ZeroTrustVault): BabyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext, vault).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context, vault: ZeroTrustVault): BabyDatabase {
            val passphrase = vault.getOrCreateDatabasePassphrase()
            val factory = SupportOpenHelperFactory(passphrase)
            return Room.databaseBuilder(context, BabyDatabase::class.java, "history.db")
                .openHelperFactory(factory)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
typealias ActivityAuditEntity = AuditLogEntity
