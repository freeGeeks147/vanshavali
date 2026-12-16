package com.vanshavali.app.data

import androidx.room.withTransaction
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.io.BackupCodec
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant

/** All reads and writes of family data. The UI never talks to Room directly. */
class FamilyRepository(private val db: FamilyDatabase) {

    private val dao = db.familyDao()

    val graph: Flow<FamilyGraph> = combine(dao.observePersons(), dao.observeMarriages()) { persons, marriages ->
        FamilyGraph(persons.map { it.toModel() }, marriages.map { it.toModel() })
    }

    private suspend fun snapshot(): FamilyGraph =
        FamilyGraph(dao.allPersons().map { it.toModel() }, dao.allMarriages().map { it.toModel() })

    suspend fun addPerson(person: Person): Long = dao.insertPerson(person.copy(id = 0).toEntity())

    suspend fun updatePerson(person: Person) = dao.updatePerson(person.toEntity())

    suspend fun deletePerson(id: Long) = dao.deletePerson(id)

    /**
     * Saves [draft] as a new relative of [ofId] and links them. Returns the new person's id.
     * Adding a sibling to someone with no recorded parents first creates a placeholder father,
     * because siblings are linked through shared parents.
     */
    suspend fun addRelative(ofId: Long, kind: RelationKind, draft: Person, placeholderFatherName: String): Long =
        db.withTransaction { addRelativeInTransaction(ofId, kind, draft, placeholderFatherName) }

    private suspend fun addRelativeInTransaction(ofId: Long, kind: RelationKind, draft: Person, placeholderFatherName: String): Long {
        val graph = snapshot()
        val of = graph[ofId] ?: return addPerson(draft)
        return when (kind) {
            RelationKind.FATHER, RelationKind.MOTHER -> {
                val newId = addPerson(draft)
                val updated = if (kind == RelationKind.FATHER) of.copy(fatherId = newId) else of.copy(motherId = newId)
                updatePerson(updated)
                // If the other parent is already known, record the couple as married.
                val otherParent = if (kind == RelationKind.FATHER) of.motherId else of.fatherId
                if (otherParent != null && graph.spouses(otherParent).isEmpty()) marry(newId, otherParent)
                newId
            }
            RelationKind.SPOUSE -> addPerson(draft).also { marry(ofId, it) }
            RelationKind.SON, RelationKind.DAUGHTER -> addPerson(Relatives.withParent(graph, ofId, draft))
            RelationKind.BROTHER, RelationKind.SISTER -> {
                var current = of
                if (graph.parents(ofId).isEmpty()) {
                    val fatherId = addPerson(
                        Person(givenName = placeholderFatherName, surname = of.surname, gender = Gender.MALE, gotra = of.gotra),
                    )
                    current = of.copy(fatherId = fatherId)
                    updatePerson(current)
                }
                addPerson(draft.copy(fatherId = current.fatherId, motherId = current.motherId))
            }
        }
    }

    /** Links two existing people. Returns the reason it was refused, or null on success. */
    suspend fun link(ofId: Long, kind: RelationKind, otherId: Long): LinkProblem? =
        db.withTransaction { linkInTransaction(ofId, kind, otherId) }

    private suspend fun linkInTransaction(ofId: Long, kind: RelationKind, otherId: Long): LinkProblem? {
        val graph = snapshot()
        Relatives.validateLink(graph, ofId, kind, otherId)?.let { return it }
        val of = graph[ofId]!!
        val other = graph[otherId]!!
        when (kind) {
            RelationKind.FATHER -> updatePerson(of.copy(fatherId = otherId))
            RelationKind.MOTHER -> updatePerson(of.copy(motherId = otherId))
            RelationKind.SPOUSE -> marry(ofId, otherId)
            RelationKind.SON, RelationKind.DAUGHTER -> updatePerson(Relatives.withParent(graph, ofId, other))
            RelationKind.BROTHER, RelationKind.SISTER -> updatePerson(Relatives.withSameParents(graph, ofId, other))
        }
        return null
    }

    /** Removes the recorded link between [aId] and [bId] (parent, child or marriage). */
    suspend fun unlink(aId: Long, bId: Long) = db.withTransaction {
        dao.deleteMarriage(aId, bId)
        dao.clearFatherOf(childId = aId, parentId = bId)
        dao.clearMotherOf(childId = aId, parentId = bId)
        dao.clearFatherOf(childId = bId, parentId = aId)
        dao.clearMotherOf(childId = bId, parentId = aId)
    }

    suspend fun marry(a: Long, b: Long, year: Int? = null) {
        if (a == b) return
        dao.insertMarriage(Marriage(0, a, b, year).toEntity())
    }

    suspend fun exportBackup(): FamilyBackup = FamilyBackup(
        exportedAt = Instant.now().toString(),
        persons = dao.allPersons().map { it.toModel() },
        marriages = dao.allMarriages().map { it.toModel() },
    )

    suspend fun currentGraph(): FamilyGraph = snapshot()

    suspend fun replaceAll(backup: FamilyBackup) =
        dao.replaceAll(backup.persons.map { it.toEntity() }, backup.marriages.map { it.toEntity() })

    /** Adds a backup next to existing data, renumbering its ids so nothing is overwritten. */
    suspend fun addFromBackup(backup: FamilyBackup) {
        val renumbered = BackupCodec.renumber(backup, dao.maxPersonId() + 1, dao.maxMarriageId() + 1)
        dao.addAll(renumbered.persons.map { it.toEntity() }, renumbered.marriages.map { it.toEntity() })
    }
}
