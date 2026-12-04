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
        CollageItem::class
    ],
    version = 2,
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

        @Volatile
        private var INSTANCE: UmbraDatabase? = null

        fun getInstance(context: Context): UmbraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UmbraDatabase::class.java,
                    "umbra_vault.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
