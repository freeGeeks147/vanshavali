package com.vanshavali.core.io

import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class FamilyBackup(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAt: String? = null,
    val persons: List<Person>,
    val marriages: List<Marriage>,
) {
    companion object {
        const val FORMAT = "vanshavali-backup"
    }
}

class BackupFormatException(message: String) : Exception(message)

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true // newer app versions may add fields
        encodeDefaults = true
    }

    fun encode(backup: FamilyBackup): String = json.encodeToString(FamilyBackup.serializer(), backup)

    /** Parses and cleans a backup: drops references to people that are not in the file. */
    fun decode(text: String): FamilyBackup {
        val raw = try {
            json.decodeFromString(FamilyBackup.serializer(), text)
        } catch (e: Exception) {
            throw BackupFormatException("Not a valid Vanshavali backup file: ${e.message}")
        }
        if (raw.format != FamilyBackup.FORMAT) throw BackupFormatException("Unknown format '${raw.format}'")
        val ids = raw.persons.map { it.id }.toSet()
        if (ids.size != raw.persons.size) throw BackupFormatException("Duplicate person ids in backup")
        return raw.copy(
            persons = raw.persons.map { p ->
                p.copy(
                    fatherId = p.fatherId?.takeIf { it in ids && it != p.id },
                    motherId = p.motherId?.takeIf { it in ids && it != p.id },
                )
            },
            marriages = raw.marriages.filter { it.partner1Id in ids && it.partner2Id in ids && it.partner1Id != it.partner2Id },
        )
    }

    /**
     * Renumbers every id so the backup can be added next to existing data without clashes:
     * person ids start at [firstPersonId], marriage ids at [firstMarriageId].
     */
    fun renumber(backup: FamilyBackup, firstPersonId: Long, firstMarriageId: Long): FamilyBackup {
        val map = backup.persons.mapIndexed { i, p -> p.id to firstPersonId + i }.toMap()
        return backup.copy(
            persons = backup.persons.map { p ->
                p.copy(id = map.getValue(p.id), fatherId = p.fatherId?.let(map::get), motherId = p.motherId?.let(map::get))
            },
            marriages = backup.marriages.mapIndexedNotNull { i, m ->
                val a = map[m.partner1Id] ?: return@mapIndexedNotNull null
                val b = map[m.partner2Id] ?: return@mapIndexedNotNull null
                m.copy(id = firstMarriageId + i, partner1Id = a, partner2Id = b).normalized()
            },
        )
    }
}
