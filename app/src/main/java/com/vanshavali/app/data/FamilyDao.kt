package com.vanshavali.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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

    @Query("SELECT * FROM persons WHERE id = :id")
    abstract suspend fun person(id: Long): PersonEntity?

    @Query("SELECT COALESCE(MAX(id), 0) FROM persons")
    abstract suspend fun maxPersonId(): Long

    @Query("SELECT COALESCE(MAX(id), 0) FROM marriages")
    abstract suspend fun maxMarriageId(): Long

    @Insert
    abstract suspend fun insertPerson(person: PersonEntity): Long

    @Update
    abstract suspend fun updatePerson(person: PersonEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertMarriage(marriage: MarriageEntity): Long

    @Query("DELETE FROM marriages WHERE (partner1Id = :a AND partner2Id = :b) OR (partner1Id = :b AND partner2Id = :a)")
    abstract suspend fun deleteMarriage(a: Long, b: Long)

    @Query("UPDATE persons SET fatherId = NULL WHERE id = :childId AND fatherId = :parentId")
    abstract suspend fun clearFatherOf(childId: Long, parentId: Long)

    @Query("UPDATE persons SET motherId = NULL WHERE id = :childId AND motherId = :parentId")
    abstract suspend fun clearMotherOf(childId: Long, parentId: Long)

    @Query("UPDATE persons SET fatherId = NULL WHERE fatherId = :id")
    abstract suspend fun clearAsFather(id: Long)

    @Query("UPDATE persons SET motherId = NULL WHERE motherId = :id")
    abstract suspend fun clearAsMother(id: Long)

    @Query("DELETE FROM marriages WHERE partner1Id = :id OR partner2Id = :id")
    abstract suspend fun deleteMarriagesOf(id: Long)

    @Query("DELETE FROM persons WHERE id = :id")
    abstract suspend fun deletePersonRow(id: Long)

    @Query("DELETE FROM persons")
    abstract suspend fun deleteAllPersons()

    @Query("DELETE FROM marriages")
    abstract suspend fun deleteAllMarriages()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertPersons(persons: List<PersonEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertMarriages(marriages: List<MarriageEntity>)

    /** Deletes a person and every link to them; their children stay, with that parent unknown. */
    @Transaction
    open suspend fun deletePerson(id: Long) {
        clearAsFather(id)
        clearAsMother(id)
        deleteMarriagesOf(id)
        deletePersonRow(id)
    }

    @Transaction
    open suspend fun replaceAll(persons: List<PersonEntity>, marriages: List<MarriageEntity>) {
        deleteAllMarriages()
        deleteAllPersons()
        insertPersons(persons)
        insertMarriages(marriages)
    }

    @Transaction
    open suspend fun addAll(persons: List<PersonEntity>, marriages: List<MarriageEntity>) {
        insertPersons(persons)
        insertMarriages(marriages)
    }
}
