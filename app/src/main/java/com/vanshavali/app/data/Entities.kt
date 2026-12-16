package com.vanshavali.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person

@Entity(tableName = "persons", indices = [Index("fatherId"), Index("motherId")])
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val givenName: String,
    val surname: String,
    val gender: String,
    val birthYear: Int?,
    val deathYear: Int?,
    val isLiving: Boolean,
    val fatherId: Long?,
    val motherId: Long?,
    val gotra: String?,
    val nativePlace: String?,
    val kuldevta: String?,
    val notes: String?,
    val updatedAt: Long = System.currentTimeMillis(),
    // Added in database version 2.
    val phone: String? = null,
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val deathMonth: Int? = null,
    val deathDay: Int? = null,
    /** HinduDate.encode(), e.g. "6K9". */
    val deathTithi: String? = null,
)

@Entity(tableName = "marriages", indices = [Index(value = ["partner1Id", "partner2Id"], unique = true)])
data class MarriageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partner1Id: Long,
    val partner2Id: Long,
    val marriageYear: Int?,
    // Added in database version 2.
    val marriageMonth: Int? = null,
    val marriageDay: Int? = null,
)

fun PersonEntity.toModel() = Person(
    id = id,
    givenName = givenName,
    surname = surname,
    gender = runCatching { Gender.valueOf(gender) }.getOrDefault(Gender.UNKNOWN),
    birthYear = birthYear,
    deathYear = deathYear,
    isLiving = isLiving,
    fatherId = fatherId,
    motherId = motherId,
    gotra = gotra,
    nativePlace = nativePlace,
    kuldevta = kuldevta,
    notes = notes,
    phone = phone,
    birthMonth = birthMonth,
    birthDay = birthDay,
    deathMonth = deathMonth,
    deathDay = deathDay,
    deathTithi = HinduDate.decode(deathTithi),
)

fun Person.toEntity() = PersonEntity(
    id = id,
    givenName = givenName.trim(),
    surname = surname.trim(),
    gender = gender.name,
    birthYear = birthYear,
    deathYear = deathYear,
    isLiving = isLiving,
    fatherId = fatherId,
    motherId = motherId,
    gotra = gotra?.trim()?.ifEmpty { null },
    nativePlace = nativePlace?.trim()?.ifEmpty { null },
    kuldevta = kuldevta?.trim()?.ifEmpty { null },
    notes = notes?.trim()?.ifEmpty { null },
    phone = phone?.trim()?.ifEmpty { null },
    birthMonth = birthMonth,
    birthDay = birthDay,
    deathMonth = deathMonth,
    deathDay = deathDay,
    deathTithi = deathTithi?.encode(),
)

fun MarriageEntity.toModel() = Marriage(id, partner1Id, partner2Id, marriageYear, marriageMonth, marriageDay)

fun Marriage.toEntity(): MarriageEntity = normalized().let {
    MarriageEntity(it.id, it.partner1Id, it.partner2Id, it.marriageYear, it.marriageMonth, it.marriageDay)
}
