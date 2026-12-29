package com.prankcallai.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters ORDER BY name ASC")
    fun observeAll(): Flow<List<CharacterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(characters: List<CharacterEntity>)

    @Query("SELECT COUNT(*) FROM characters")
    suspend fun count(): Int
}

@Dao
interface CallDao {
    @Query("SELECT * FROM calls ORDER BY startTime DESC")
    fun observeAllCalls(): Flow<List<CallEntity>>

    @Query("SELECT COUNT(*) FROM calls")
    fun observeTotalCallCount(): Flow<Int>

    @Query("SELECT * FROM calls WHERE id = :callId LIMIT 1")
    suspend fun getCallById(callId: Long): CallEntity?

    @Insert
    suspend fun insertCall(call: CallEntity): Long

    @Query("UPDATE calls SET duration = :duration, status = :status WHERE id = :callId")
    suspend fun finishCall(callId: Long, duration: Long, status: String)

    @Query("DELETE FROM calls WHERE id = :callId")
    suspend fun deleteCall(callId: Long)

    @Query("DELETE FROM calls")
    suspend fun deleteAllCalls()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE callId = :callId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForCall(callId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE callId = :callId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesForCall(callId: Long): List<MessageEntity>

    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("DELETE FROM messages WHERE callId = :callId")
    suspend fun deleteMessagesForCall(callId: Long)

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()
}
