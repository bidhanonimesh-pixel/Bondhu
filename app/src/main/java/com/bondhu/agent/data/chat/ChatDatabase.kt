package com.bondhu.agent.data.chat

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,
    val text: String,
    val createdAt: Long
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("messageId")]
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val ref: String,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: String
)

@Entity(
    tableName = "tool_steps",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class ToolStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val tool: String,
    val arguments: String,
    val result: String,
    val ok: Boolean,
    val createdAt: Long
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val triggerAt: Long,
    val repeatRule: String,
    val enabled: Boolean = true,
    val createdAt: Long
)

@Entity(tableName = "followups")
data class FollowupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val note: String,
    val createdAt: Long
)

@Entity(tableName = "calls")
data class CallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val at: Long,
    val action: String
)

@Dao
interface ChatDao {

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY id ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query(
        "SELECT * FROM attachments WHERE messageId IN " +
            "(SELECT id FROM messages WHERE conversationId = :conversationId)"
    )
    fun observeAttachments(conversationId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM tool_steps WHERE conversationId = :conversationId ORDER BY id ASC")
    fun observeToolSteps(conversationId: Long): Flow<List<ToolStepEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY id ASC")
    suspend fun messagesOnce(conversationId: Long): List<MessageEntity>

    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    suspend fun attachmentsOnce(messageId: Long): List<AttachmentEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId")
    suspend fun countMessages(conversationId: Long): Int

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestConversation(): ConversationEntity?

    @Query("SELECT MAX(createdAt) FROM messages")
    suspend fun lastMessageAt(): Long?

    @Query("SELECT * FROM messages WHERE role = 'assistant' ORDER BY id DESC LIMIT 1")
    suspend fun lastAssistantMessage(): MessageEntity?

    @Insert
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    @Insert
    suspend fun insertAttachment(attachment: AttachmentEntity): Long

    @Insert
    suspend fun insertToolStep(step: ToolStepEntity): Long

    @Query("UPDATE conversations SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun renameConversation(id: Long, title: String, now: Long)

    @Query("UPDATE conversations SET updatedAt = :now WHERE id = :id")
    suspend fun touchConversation(id: Long, now: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    // Reminders
    @Query("SELECT * FROM reminders ORDER BY triggerAt ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY triggerAt ASC")
    suspend fun remindersOnce(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminderById(id: Long): ReminderEntity?

    @Insert
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Query("UPDATE reminders SET triggerAt = :triggerAt WHERE id = :id")
    suspend fun updateReminderTime(id: Long, triggerAt: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    // Follow-ups
    @Query("SELECT * FROM followups ORDER BY id DESC LIMIT 20")
    fun observeFollowups(): Flow<List<FollowupEntity>>

    @Query("SELECT * FROM followups ORDER BY id DESC LIMIT 6")
    suspend fun recentFollowups(): List<FollowupEntity>

    @Insert
    suspend fun insertFollowup(followup: FollowupEntity): Long

    @Query("DELETE FROM followups WHERE id = :id")
    suspend fun deleteFollowup(id: Long)

    // Calls
    @Query("SELECT * FROM calls ORDER BY at DESC LIMIT 100")
    fun observeCalls(): Flow<List<CallEntity>>

    @Insert
    suspend fun insertCall(call: CallEntity): Long

    @Query("DELETE FROM calls")
    suspend fun clearCalls()
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `attachments` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`messageId` INTEGER NOT NULL, " +
                "`ref` TEXT NOT NULL, `name` TEXT NOT NULL, `mime` TEXT NOT NULL, " +
                "`size` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                "FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_messageId` ON `attachments` (`messageId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tool_steps` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`conversationId` INTEGER NOT NULL, `tool` TEXT NOT NULL, `arguments` TEXT NOT NULL, " +
                "`result` TEXT NOT NULL, `ok` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_tool_steps_conversationId` ON `tool_steps` (`conversationId`)"
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminders` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`triggerAt` INTEGER NOT NULL, `repeatRule` TEXT NOT NULL, " +
                "`enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `followups` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `note` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `calls` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` TEXT NOT NULL, " +
                "`at` INTEGER NOT NULL, `action` TEXT NOT NULL )"
        )
    }
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        AttachmentEntity::class,
        ToolStepEntity::class,
        ReminderEntity::class,
        FollowupEntity::class,
        CallEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class BondhuDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
}
