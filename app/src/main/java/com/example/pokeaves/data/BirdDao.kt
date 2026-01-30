package com.example.pokeaves.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface BirdDao {

    @Query("SELECT * FROM birds ORDER BY lastSeenAt DESC")
    suspend fun getAll(): List<BirdEntity>

    @Query("SELECT * FROM birds WHERE key = :key LIMIT 1")
    suspend fun getByKey(key: String): BirdEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bird: BirdEntity)

    @Query("UPDATE birds SET isNew = 0 WHERE `key` = :key")
    suspend fun markNotNew(key: String)

    @Query("SELECT COUNT(*) FROM birds")
    suspend fun countDiscovered(): Int

    @Query("SELECT COUNT(*) FROM birds WHERE isNew = 1")
    suspend fun countNew(): Int


}
