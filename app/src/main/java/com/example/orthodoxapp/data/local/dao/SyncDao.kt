package com.example.orthodoxapp.data.local.dao

import androidx.room.*
import com.example.orthodoxapp.data.model.SyncQueue
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToQueue(item: SyncQueue): Long

    @Query("SELECT * FROM sync_queue WHERE isSynced = 0 ORDER BY timestamp ASC")
    fun getQueue(): Flow<List<SyncQueue>>

    @Query("SELECT * FROM sync_queue WHERE isSynced IN (0, 2) ORDER BY timestamp ASC")
    fun getActiveAndFailedQueue(): Flow<List<SyncQueue>>

    @Query("SELECT * FROM sync_queue WHERE isSynced = 0 ORDER BY timestamp ASC LIMIT 1")
    suspend fun getNextInQueue(): SyncQueue?

    @Query("UPDATE sync_queue SET isSynced = 1 WHERE id = :id")
    suspend fun markAsSynced(id: Long)

    @Query("UPDATE sync_queue SET isSynced = 0 WHERE id = :id AND isSynced = 2")
    suspend fun retryFailedItem(id: Long)

    @Query("DELETE FROM sync_queue WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun removeByEntity(entityType: String, entityId: Long)

    @Delete
    suspend fun removeFromQueue(item: SyncQueue)

    @Update
    suspend fun updateQueueItem(item: SyncQueue)

    @Query("DELETE FROM sync_queue")
    suspend fun clearQueue()
}
