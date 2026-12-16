package com.vanshavali.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class FamilyDao {

    @Query("SELECT * FROM persons")
    abstract fun observePersons(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM marriages")
    abstract fun observeMarriages(): Flow<List<MarriageEntity>>

    @Query("SELECT * FROM persons")
    abstract suspend fun allPersons(): List<PersonEntity>

    @Query("SELECT * FROM marriages")
    abstract suspend fun allMarriages(): List<MarriageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertPersons(persons: List<PersonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertMarriages(marriages: List<MarriageEntity>)

    @Query("DELETE FROM persons WHERE id IN (:ids)")
    abstract suspend fun deletePersons(ids: List<Long>)

    @Query("DELETE FROM marriages WHERE id IN (:ids)")
    abstract suspend fun deleteMarriages(ids: List<Long>)

    /** Applies one change set atomically: deletions first, then inserts and updates. */
    @Transaction
    open suspend fun apply(
        deletePersonIds: List<Long>,
        deleteMarriageIds: List<Long>,
        persons: List<PersonEntity>,
        marriages: List<MarriageEntity>,
    ) {
        if (deleteMarriageIds.isNotEmpty()) deleteMarriages(deleteMarriageIds)
        if (deletePersonIds.isNotEmpty()) deletePersons(deletePersonIds)
        if (persons.isNotEmpty()) upsertPersons(persons)
        if (marriages.isNotEmpty()) upsertMarriages(marriages)
    }
}
