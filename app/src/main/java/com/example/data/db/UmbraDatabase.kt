package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaItem::class,
        Album::class,
        Tag::class,
        MediaTagCrossRef::class,
        CollageItem::class,
        MediaFts::class
    ],
    version = 4,
    exportSchema = false
)
abstract class UmbraDatabase : RoomDatabase() {
    abstract fun umbraDao(): UmbraDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_type ON media_items(type)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_size ON media_items(size)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_trashedAt ON media_items(trashedAt)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `media_fts` USING FTS4(`originalName` TEXT NOT NULL, `tags` TEXT NOT NULL, content=`media_items`)"
                )
                db.execSQL("INSERT INTO `media_fts`(`media_fts`) VALUES('rebuild')")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `media_items` ADD COLUMN `storageMode` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `media_items` ADD COLUMN `shieldSeed` BLOB NOT NULL DEFAULT X''")
                db.execSQL("ALTER TABLE `media_items` ADD COLUMN `shieldRegion` INTEGER NOT NULL DEFAULT 65536")
                db.execSQL("ALTER TABLE `media_items` ADD COLUMN `physicalName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_storageMode` ON `media_items`(`storageMode`)")
                db.execSQL("UPDATE `media_items` SET `storageMode` = 2 WHERE `encrypted` = 1")
            }
        }

        @Volatile
        private var INSTANCE: UmbraDatabase? = null

        fun getInstance(context: Context): UmbraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UmbraDatabase::class.java,
                    "umbra_vault.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
