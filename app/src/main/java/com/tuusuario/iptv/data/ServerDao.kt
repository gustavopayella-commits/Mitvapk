package com.tuusuario.iptv.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {

    @Query("SELECT * FROM servers ORDER BY enabled DESC, name COLLATE NOCASE ASC")
    fun observeServers(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE enabled = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getEnabledServers(): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ServerEntity?

    @Query("SELECT COUNT(*) FROM servers WHERE enabled = 1")
    suspend fun countEnabledServers(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(server: ServerEntity): Long

    @Upsert
    suspend fun upsert(server: ServerEntity)

    @Update
    suspend fun update(server: ServerEntity)

    @Query("UPDATE servers SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM servers")
    suspend fun deleteAll()
}
