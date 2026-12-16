package com.vanshavali.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PersonEntity::class, MarriageEntity::class], version = 2, exportSchema = true)
abstract class FamilyDatabase : RoomDatabase() {
    abstract fun familyDao(): FamilyDao

    companion object {
        /** Version 2: phone number, birthday, date and tithi of passing, wedding date. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "persons" to "phone TEXT", "persons" to "birthMonth INTEGER", "persons" to "birthDay INTEGER",
                    "persons" to "deathMonth INTEGER", "persons" to "deathDay INTEGER", "persons" to "deathTithi TEXT",
                    "marriages" to "marriageMonth INTEGER", "marriages" to "marriageDay INTEGER",
                ).forEach { (table, column) -> db.execSQL("ALTER TABLE $table ADD COLUMN $column") }
            }
        }

        fun create(context: Context): FamilyDatabase =
            Room.databaseBuilder(context.applicationContext, FamilyDatabase::class.java, "vanshavali.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
