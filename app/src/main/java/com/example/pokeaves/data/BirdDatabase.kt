package com.example.pokeaves.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [BirdEntity::class], version = 1)
abstract class BirdDatabase : RoomDatabase() {
    abstract fun birdDao(): BirdDao

    companion object {
        @Volatile private var INSTANCE: BirdDatabase? = null

        fun get(context: Context): BirdDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BirdDatabase::class.java,
                    "pokedex.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
