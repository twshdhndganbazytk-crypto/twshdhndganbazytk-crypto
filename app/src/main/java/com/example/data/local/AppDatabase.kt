package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.ActivityDao
import com.example.data.local.dao.AssistantMessageDao
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.ConversationMemoryDao
import com.example.data.local.dao.ConversationSessionDao
import com.example.data.local.dao.DailyReviewDao
import com.example.data.local.dao.GoalDao
import com.example.data.local.dao.GoalMilestoneDao
import com.example.data.local.dao.HabitDao
import com.example.data.local.dao.HabitLogDao
import com.example.data.local.dao.IdempotencyDao
import com.example.data.local.dao.NoteDao
import com.example.data.local.dao.PurchaseReceiptDao
import com.example.data.local.dao.ReminderDao
import com.example.data.local.dao.RoutineDao
import com.example.data.local.dao.RoutineStepDao
import com.example.data.local.dao.SupportConversationDao
import com.example.data.local.dao.SupportMessageDao
import com.example.data.local.dao.UserMemoryDao
import com.example.data.local.dao.WeeklyReviewDao
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.AssistantMessageEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ConversationMemoryEntity
import com.example.data.local.entity.ConversationSessionEntity
import com.example.data.local.entity.DailyReviewEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.GoalMilestoneEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.HabitLogEntity
import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.local.entity.NoteEntity
import com.example.data.local.entity.PurchaseReceiptEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.RoutineEntity
import com.example.data.local.entity.RoutineStepEntity
import com.example.data.local.entity.SupportConversationEntity
import com.example.data.local.entity.SupportMessageEntity
import com.example.data.local.entity.UserMemoryEntity
import com.example.data.local.entity.WeeklyReviewEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CategoryEntity::class,
        GoalEntity::class,
        GoalMilestoneEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        ActivityTaskEntity::class,
        RoutineEntity::class,
        RoutineStepEntity::class,
        ReminderEntity::class,
        ConversationSessionEntity::class,
        AssistantMessageEntity::class,
        ConversationMemoryEntity::class,
        UserMemoryEntity::class,
        DailyReviewEntity::class,
        WeeklyReviewEntity::class,
        IdempotencyRecordEntity::class,
        NoteEntity::class,
        SupportConversationEntity::class,
        SupportMessageEntity::class,
        PurchaseReceiptEntity::class
    ],
    version = 11,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun goalDao(): GoalDao
    abstract fun goalMilestoneDao(): GoalMilestoneDao
    abstract fun habitDao(): HabitDao
    abstract fun habitLogDao(): HabitLogDao
    abstract fun activityDao(): ActivityDao
    abstract fun routineDao(): RoutineDao
    abstract fun routineStepDao(): RoutineStepDao
    abstract fun reminderDao(): ReminderDao
    abstract fun conversationSessionDao(): ConversationSessionDao
    abstract fun assistantMessageDao(): AssistantMessageDao
    abstract fun conversationMemoryDao(): ConversationMemoryDao
    abstract fun userMemoryDao(): UserMemoryDao
    abstract fun dailyReviewDao(): DailyReviewDao
    abstract fun weeklyReviewDao(): WeeklyReviewDao
    abstract fun idempotencyDao(): IdempotencyDao
    abstract fun noteDao(): NoteDao
    abstract fun supportConversationDao(): SupportConversationDao
    abstract fun supportMessageDao(): SupportMessageDao
    abstract fun purchaseReceiptDao(): PurchaseReceiptDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val defaultCategories = listOf(
            CategoryEntity(name = "کار و شغل", colorHex = 0xFF7B74F2, iconKey = "work", isDefault = true),
            CategoryEntity(name = "سلامت و ورزش", colorHex = 0xFF49C78A, iconKey = "fitness", isDefault = true),
            CategoryEntity(name = "آموزش و مطالعه", colorHex = 0xFFD067C9, iconKey = "school", isDefault = true),
            CategoryEntity(name = "شخصی", colorHex = 0xFF48A9FE, iconKey = "person", isDefault = true),
            CategoryEntity(name = "مالی", colorHex = 0xFFE89138, iconKey = "wallet", isDefault = true),
            CategoryEntity(name = "خانواده و خانه", colorHex = 0xFFE86A92, iconKey = "home", isDefault = true)
        )

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `conversation_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `conversation_sessions` (`id`, `title`, `createdAt`, `updatedAt`)
                    VALUES (1, 'گفتگوی اصلی', 0, 0)
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `sessionId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `isError` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `pendingActionType` TEXT")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `pendingActionPayload` TEXT")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `pendingActionStatus` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assistant_messages_sessionId` ON `assistant_messages` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assistant_messages_timestamp` ON `assistant_messages` (`timestamp`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_memories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `level` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `consentGranted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_memories_level` ON `user_memories` (`level`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goal_milestones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goalId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `targetEpochDay` INTEGER,
                        `linkedActivityId` INTEGER,
                        FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_milestones_goalId` ON `goal_milestones` (`goalId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_reviews` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `epochDay` INTEGER NOT NULL,
                        `reviewPhase` TEXT NOT NULL,
                        `energyLevel` TEXT NOT NULL,
                        `mainObstacle` TEXT,
                        `availableMinutes` INTEGER,
                        `userNote` TEXT NOT NULL,
                        `completedCount` INTEGER NOT NULL,
                        `missedCount` INTEGER NOT NULL,
                        `unreportedCount` INTEGER NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `idempotencyKey` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_reviews_epochDay_reviewPhase` ON `daily_reviews` (`epochDay`, `reviewPhase`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `weekly_reviews` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `weekStartEpochDay` INTEGER NOT NULL,
                        `weekEndEpochDay` INTEGER NOT NULL,
                        `totalTasks` INTEGER NOT NULL,
                        `completedTasks` INTEGER NOT NULL,
                        `missedTasks` INTEGER NOT NULL,
                        `habitConsistencyPercent` INTEGER NOT NULL,
                        `topObstacle` TEXT,
                        `trendSummary` TEXT NOT NULL,
                        `reportText` TEXT NOT NULL,
                        `idempotencyKey` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_weekly_reviews_weekStartEpochDay` ON `weekly_reviews` (`weekStartEpochDay`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `idempotency_records` (
                        `idempotencyKey` TEXT NOT NULL PRIMARY KEY,
                        `operationType` TEXT NOT NULL,
                        `resultTag` TEXT,
                        `resultMessage` TEXT NOT NULL,
                        `createdEntityId` INTEGER,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `deliveryStatus` TEXT NOT NULL DEFAULT 'SENT'")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `clientMessageId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assistant_messages_clientMessageId` ON `assistant_messages` (`clientMessageId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `conversation_memories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `conversationId` INTEGER NOT NULL,
                        `rollingSummary` TEXT NOT NULL,
                        `factsJson` TEXT NOT NULL,
                        `activeTopic` TEXT NOT NULL,
                        `summarizedMessageCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`conversationId`) REFERENCES `conversation_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_conversation_memories_conversationId` ON `conversation_memories` (`conversationId`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `targetAmount` REAL")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `currentAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `amountUnit` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `actionModule` TEXT")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `actionEntityId` INTEGER")
                db.execSQL("ALTER TABLE `assistant_messages` ADD COLUMN `actionDataJson` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `categoryTag` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updatedAt` ON `notes` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_categoryTag` ON `notes` (`categoryTag`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `support_conversations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fullName` TEXT NOT NULL,
                        `contactPhone` TEXT NOT NULL,
                        `initialProblem` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `backendTicketId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_conversations_updatedAt` ON `support_conversations` (`updatedAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `support_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `conversationId` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `isFromUser` INTEGER NOT NULL,
                        `deliveryStatus` TEXT NOT NULL,
                        `clientMessageId` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `timestamp` INTEGER NOT NULL,
                        FOREIGN KEY(`conversationId`) REFERENCES `support_conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_messages_conversationId` ON `support_messages` (`conversationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_messages_timestamp` ON `support_messages` (`timestamp`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_support_messages_conversationId_clientMessageId` ON `support_messages` (`conversationId`, `clientMessageId`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `support_conversations` ADD COLUMN `remoteConversationId` TEXT")
                db.execSQL("ALTER TABLE `support_conversations` ADD COLUMN `customerId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `support_conversations` ADD COLUMN `clientCreationKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `support_conversations` ADD COLUMN `closedAt` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_conversations_remoteConversationId` ON `support_conversations` (`remoteConversationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_conversations_clientCreationKey` ON `support_conversations` (`clientCreationKey`)")

                db.execSQL("ALTER TABLE `support_messages` ADD COLUMN `remoteMessageId` TEXT")
                db.execSQL("ALTER TABLE `support_messages` ADD COLUMN `deliveredAt` INTEGER")
                db.execSQL("ALTER TABLE `support_messages` ADD COLUMN `readAt` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_support_messages_remoteMessageId` ON `support_messages` (`remoteMessageId`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `purchase_receipts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uniquePurchaseKey` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `productName` TEXT NOT NULL,
                        `purchaseTypeLabel` TEXT NOT NULL,
                        `orderId` TEXT,
                        `purchaseToken` TEXT,
                        `purchaseTimeMillis` INTEGER,
                        `amountDisplay` TEXT,
                        `currencyDisplay` TEXT,
                        `storeName` TEXT NOT NULL,
                        `statusLabel` TEXT NOT NULL,
                        `developerPayload` TEXT,
                        `originalJson` TEXT NOT NULL,
                        `signature` TEXT NOT NULL,
                        `verifiedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_receipts_uniquePurchaseKey` ON `purchase_receipts` (`uniquePurchaseKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_purchase_receipts_verifiedAtMillis` ON `purchase_receipts` (`verifiedAtMillis`)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `purchase_receipts` ADD COLUMN `internalReceiptId` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `second` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `alarmSoundKey` TEXT NOT NULL DEFAULT 'DEFAULT_ALARM'")
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `alarmSoundUri` TEXT")

                db.execSQL("ALTER TABLE `goals` ADD COLUMN `reminderSecond` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `reminderEpochDay` INTEGER")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `reminderRepeatingDaily` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `alarmSoundKey` TEXT NOT NULL DEFAULT 'DEFAULT_ALARM'")
                db.execSQL("ALTER TABLE `goals` ADD COLUMN `alarmSoundUri` TEXT")

                db.execSQL("ALTER TABLE `habits` ADD COLUMN `reminderSecond` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `alarmSoundKey` TEXT NOT NULL DEFAULT 'DEFAULT_ALARM'")
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `alarmSoundUri` TEXT")

                db.execSQL("ALTER TABLE `activities` ADD COLUMN `reminderSecond` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `reminderEpochDay` INTEGER")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `alarmSoundKey` TEXT NOT NULL DEFAULT 'DEFAULT_ALARM'")
                db.execSQL("ALTER TABLE `activities` ADD COLUMN `alarmSoundUri` TEXT")

                db.execSQL("ALTER TABLE `routines` ADD COLUMN `executionSecond` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `alarmSoundKey` TEXT NOT NULL DEFAULT 'DEFAULT_ALARM'")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `alarmSoundUri` TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                "planyar_local.db"
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11
                )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            INSTANCE?.categoryDao()?.insertAll(defaultCategories)
                            INSTANCE?.conversationSessionDao()?.insert(
                                ConversationSessionEntity(id = 1L, title = "گفتگوی اصلی")
                            )
                        }
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
