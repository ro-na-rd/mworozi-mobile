package rw.mworozi.mobile.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PendingRegistration::class, PendingRecord::class, PendingBatch::class, PendingDecision::class, CacheEntry::class],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun pendingRegistrations(): PendingRegistrationDao
    abstract fun pendingRecords(): PendingRecordDao
    abstract fun pendingBatches(): PendingBatchDao
    abstract fun pendingDecisions(): PendingDecisionDao
    abstract fun cache(): CacheDao

    companion object {
        /** Version 4 adds the outbox of approvals and rejections made by administrators. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_decisions` (" +
                        "`id` TEXT NOT NULL, `reference` TEXT NOT NULL, `siteId` TEXT, `action` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, `note` TEXT, `status` TEXT NOT NULL, `attempts` INTEGER NOT NULL, " +
                        "`lastError` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
            }
        }

        /** Version 1 had only the registration outbox. Keep what is already on the phone. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_records` (" +
                        "`id` TEXT NOT NULL, `farmId` TEXT NOT NULL, `farmName` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, `recordedOn` TEXT NOT NULL, `summary` TEXT NOT NULL, " +
                        "`payload` TEXT NOT NULL, `status` TEXT NOT NULL, `attempts` INTEGER NOT NULL, " +
                        "`lastError` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `local_cache` (" +
                        "`cacheKey` TEXT NOT NULL, `json` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`cacheKey`))",
                )
            }
        }

        /** Version 2 added records and the cache. Version 3 adds the batch outbox. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_batches` (" +
                        "`id` TEXT NOT NULL, `farmId` TEXT NOT NULL, `farmName` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, `payload` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`attempts` INTEGER NOT NULL, `lastError` TEXT, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "mworozi.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
