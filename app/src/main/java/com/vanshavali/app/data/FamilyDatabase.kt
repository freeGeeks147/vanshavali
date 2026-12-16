package com.vanshavali.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PersonEntity::class, MarriageEntity::class], version = 1, exportSchema = true)
abstract class FamilyDatabase : RoomDatabase() {
    abstract fun familyDao(): FamilyDao

    companion object {
        fun create(context: Context): FamilyDatabase =
            Room.databaseBuilder(context.applicationContext, FamilyDatabase::class.java, "vanshavali.db").build()
    }
}
