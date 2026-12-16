package com.vanshavali.app.cloud

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person

/* Conversions between the app's model and Firestore documents. Document ids are the numeric ids as text. */

internal fun Person.toFirestore(uid: String): Map<String, Any?> = mapOf(
    "givenName" to givenName,
    "surname" to surname,
    "gender" to gender.name,
    "birthYear" to birthYear,
    "deathYear" to deathYear,
    "isLiving" to isLiving,
    "fatherId" to fatherId,
    "motherId" to motherId,
    "gotra" to gotra,
    "nativePlace" to nativePlace,
    "kuldevta" to kuldevta,
    "notes" to notes,
    "phone" to phone,
    "birthMonth" to birthMonth,
    "birthDay" to birthDay,
    "deathMonth" to deathMonth,
    "deathDay" to deathDay,
    "deathTithi" to deathTithi?.encode(),
    "updatedAt" to FieldValue.serverTimestamp(),
    "updatedBy" to uid,
)

internal fun DocumentSnapshot.toPerson(): Person? {
    val id = id.toLongOrNull() ?: return null
    return Person(
        id = id,
        givenName = getString("givenName").orEmpty(),
        surname = getString("surname").orEmpty(),
        gender = runCatching { Gender.valueOf(getString("gender") ?: "") }.getOrDefault(Gender.UNKNOWN),
        birthYear = getLong("birthYear")?.toInt(),
        deathYear = getLong("deathYear")?.toInt(),
        isLiving = getBoolean("isLiving") ?: true,
        fatherId = getLong("fatherId"),
        motherId = getLong("motherId"),
        gotra = getString("gotra"),
        nativePlace = getString("nativePlace"),
        kuldevta = getString("kuldevta"),
        notes = getString("notes"),
        phone = getString("phone"),
        birthMonth = getLong("birthMonth")?.toInt(),
        birthDay = getLong("birthDay")?.toInt(),
        deathMonth = getLong("deathMonth")?.toInt(),
        deathDay = getLong("deathDay")?.toInt(),
        deathTithi = HinduDate.decode(getString("deathTithi")),
    )
}

internal fun Marriage.toFirestore(uid: String): Map<String, Any?> = normalized().let {
    mapOf(
        "partner1Id" to it.partner1Id,
        "partner2Id" to it.partner2Id,
        "marriageYear" to it.marriageYear,
        "marriageMonth" to it.marriageMonth,
        "marriageDay" to it.marriageDay,
        "updatedAt" to FieldValue.serverTimestamp(),
        "updatedBy" to uid,
    )
}

internal fun DocumentSnapshot.toMarriage(): Marriage? {
    val id = id.toLongOrNull() ?: return null
    val a = getLong("partner1Id") ?: return null
    val b = getLong("partner2Id") ?: return null
    return Marriage(id, a, b, getLong("marriageYear")?.toInt(), getLong("marriageMonth")?.toInt(), getLong("marriageDay")?.toInt())
}
