package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GuestChatEntity::class, GuestMessageEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class GuestChatDatabase : RoomDatabase() {
    abstract fun guestChatDao(): GuestChatDao

    companion object {
        /**
         * Preserves all existing guest conversations while adding pin/unpin support.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE guest_chats ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        @Volatile
        private var instance: GuestChatDatabase? = null

        fun getInstance(context: Context): GuestChatDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GuestChatDatabase::class.java,
                    "shis_guest_chats.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
