
package com.pampatv.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ChannelEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PampaDatabase : RoomDatabase() {

    abstract fun channelDao(): ChannelDao

    companion object {

        @Volatile
        private var INSTANCE: PampaDatabase? = null

        fun get(context: Context): PampaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PampaDatabase::class.java,
                    "pampatv.db"
                )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
