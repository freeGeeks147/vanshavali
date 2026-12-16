package com.vanshavali.core.edit

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlin.random.Random

/**
 * Everything one user action changes. The phone database applies it in one transaction and the
 * cloud applies it in one batch, so the rules about families live here, once.
 */
data class ChangeSet(
    val upsertPersons: List<Person> = emptyList(),
    val upsertMarriages: List<Marriage> = emptyList(),
    val deletePersonIds: Set<Long> = emptySet(),
    val deleteMarriageIds: Set<Long> = emptySet(),
) {
    val isEmpty: Boolean
        get() = upsertPersons.isEmpty() && upsertMarriages.isEmpty() && deletePersonIds.isEmpty() && deleteMarriageIds.isEmpty()

    val size: Int get() = upsertPersons.size + upsertMarriages.size + deletePersonIds.size + deleteMarriageIds.size

    /** Combines two change sets; for the same id, the later version wins. */
    operator fun plus(other: ChangeSet) = ChangeSet(
        upsertPersons = (upsertPersons + other.upsertPersons).associateBy { it.id }.values.toList(),
        upsertMarriages = (upsertMarriages + other.upsertMarriages).associateBy { it.id }.values.toList(),
        deletePersonIds = deletePersonIds + other.deletePersonIds,
        deleteMarriageIds = deleteMarriageIds + other.deleteMarriageIds,
    )

    /** Splits into pieces of at most [maxOps] operations (cloud batches are limited in size). */
    fun chunked(maxOps: Int): List<ChangeSet> {
        val ops = upsertPersons.map { ChangeSet(upsertPersons = listOf(it)) } +
            upsertMarriages.map { ChangeSet(upsertMarriages = listOf(it)) } +
            deletePersonIds.map { ChangeSet(deletePersonIds = setOf(it)) } +
            deleteMarriageIds.map { ChangeSet(deleteMarriageIds = setOf(it)) }
        return ops.chunked(maxOps).map { chunk -> chunk.fold(EMPTY) { acc, c -> acc + c } }
    }

    companion object {
        val EMPTY = ChangeSet()
    }
}

/** Result of an edit that may be refused. */
sealed interface EditResult {
    data class Done(val changes: ChangeSet, val personId: Long? = null) : EditResult
    data class Refused(val problem: LinkProblem) : EditResult
}

object Ids {
    /** Largest integer that every platform (including JavaScript) stores exactly. */
    const val MAX_SAFE: Long = (1L shl 53) - 1

    /** Random ids let several phones add people to one family without clashing. */
    fun random(): Long = Random.nextLong(1L, MAX_SAFE)
}

class FamilyEditor(private val graph: FamilyGraph, private val newId: () -> Long = Ids::random) {

    private val usedPersonIds = graph.people.map { it.id }.toMutableSet()
    private val usedMarriageIds = graph.marriages.map { it.id }.toMutableSet()

    private fun freshPersonId(): Long = generateSequence { newId() }.first { usedPersonIds.add(it) }
    private fun freshMarriageId(): Long = generateSequence { newId() }.first { usedMarriageIds.add(it) }

    fun addPerson(person: Person): EditResult.Done {
        val id = freshPersonId()
        return EditResult.Done(ChangeSet(upsertPersons = listOf(person.copy(id = id))), id)
    }

    fun updatePerson(person: Person): ChangeSet = ChangeSet(upsertPersons = listOf(person))

    /** Removes a person and every link to them; their children stay, with that parent unknown. */
    fun deletePerson(id: Long): ChangeSet {
        val children = graph.people
            .filter { it.fatherId == id || it.motherId == id }
            .map { it.copy(fatherId = it.fatherId.takeIf { f -> f != id }, motherId = it.motherId.takeIf { m -> m != id }) }
        val marriages = graph.marriages.filter { it.partner1Id == id || it.partner2Id == id }.map { it.id }
        return ChangeSet(upsertPersons = children, deletePersonIds = setOf(id), deleteMarriageIds = marriages.toSet())
    }

    /** Changes the wedding date of [marriageId]. */
    fun setWeddingDate(marriageId: Long, year: Int?, month: Int?, day: Int?): ChangeSet {
        val m = graph.marriages.firstOrNull { it.id == marriageId } ?: return ChangeSet.EMPTY
        return ChangeSet(upsertMarriages = listOf(m.copy(marriageYear = year, marriageMonth = month, marriageDay = day)))
    }

    fun marry(a: Long, b: Long, year: Int? = null): ChangeSet {
        if (a == b || graph.isMarried(a, b)) return ChangeSet.EMPTY
        return ChangeSet(upsertMarriages = listOf(Marriage(freshMarriageId(), a, b, year).normalized()))
    }

    /**
     * Adds [draft] as a new relative of [ofId]. A sibling of someone with no recorded parents
     * gets a placeholder father, because siblings are linked through shared parents.
     */
    fun addRelative(ofId: Long, kind: RelationKind, draft: Person, placeholderFatherName: String): EditResult.Done {
        val of = graph[ofId] ?: return addPerson(draft)
        val id = freshPersonId()
        val person = draft.copy(id = id)
        val changes = when (kind) {
            RelationKind.FATHER, RelationKind.MOTHER -> {
                val updatedOf = if (kind == RelationKind.FATHER) of.copy(fatherId = id) else of.copy(motherId = id)
                val otherParent = if (kind == RelationKind.FATHER) of.motherId else of.fatherId
                // If the other parent is already known (and single), record the couple as married.
                val marriage = if (otherParent != null && otherParent in graph && graph.spouses(otherParent).isEmpty()) {
                    marry(id, otherParent)
                } else ChangeSet.EMPTY
                ChangeSet(upsertPersons = listOf(person, updatedOf)) + marriage
            }
            RelationKind.SPOUSE -> ChangeSet(upsertPersons = listOf(person)) + marry(ofId, id)
            RelationKind.SON, RelationKind.DAUGHTER ->
                ChangeSet(upsertPersons = listOf(Relatives.withParent(graph, ofId, person)))
            RelationKind.BROTHER, RelationKind.SISTER ->
                if (graph.parents(ofId).isEmpty()) {
                    val fatherId = freshPersonId()
                    val father = Person(
                        id = fatherId, givenName = placeholderFatherName, surname = of.surname,
                        gender = Gender.MALE, gotra = of.gotra,
                    )
                    ChangeSet(
                        upsertPersons = listOf(
                            father,
                            of.copy(fatherId = fatherId),
                            person.copy(fatherId = fatherId, motherId = of.motherId),
                        ),
                    )
                } else {
                    ChangeSet(upsertPersons = listOf(Relatives.withSameParents(graph, ofId, person)))
                }
        }
        return EditResult.Done(changes, id)
    }

    /** Links two people who are already in the family. */
    fun link(ofId: Long, kind: RelationKind, otherId: Long): EditResult {
        Relatives.validateLink(graph, ofId, kind, otherId)?.let { return EditResult.Refused(it) }
        val of = graph[ofId]!!
        val other = graph[otherId]!!
        val changes = when (kind) {
            RelationKind.FATHER -> ChangeSet(upsertPersons = listOf(of.copy(fatherId = otherId)))
            RelationKind.MOTHER -> ChangeSet(upsertPersons = listOf(of.copy(motherId = otherId)))
            RelationKind.SPOUSE -> marry(ofId, otherId)
            RelationKind.SON, RelationKind.DAUGHTER -> ChangeSet(upsertPersons = listOf(Relatives.withParent(graph, ofId, other)))
            RelationKind.BROTHER, RelationKind.SISTER -> ChangeSet(upsertPersons = listOf(Relatives.withSameParents(graph, ofId, other)))
        }
        return EditResult.Done(changes)
    }

    /** Removes whatever direct link (marriage, parent or child) exists between [a] and [b]. */
    fun unlink(a: Long, b: Long): ChangeSet {
        val marriages = graph.marriages
            .filter { (it.partner1Id == a && it.partner2Id == b) || (it.partner1Id == b && it.partner2Id == a) }
            .map { it.id }.toSet()
        val people = listOfNotNull(graph[a], graph[b]).mapNotNull { p ->
            val other = if (p.id == a) b else a
            val updated = p.copy(
                fatherId = p.fatherId.takeIf { it != other },
                motherId = p.motherId.takeIf { it != other },
            )
            updated.takeIf { it != p }
        }
        return ChangeSet(upsertPersons = people, deleteMarriageIds = marriages)
    }

    /**
     * Brings in a backup. Every imported person gets a new id so nothing already here is
     * overwritten. With [replaceExisting], everyone currently in the family is removed first.
     */
    fun importBackup(backup: FamilyBackup, replaceExisting: Boolean): ChangeSet {
        if (replaceExisting) {
            usedPersonIds.clear()
            usedMarriageIds.clear()
        }
        val map = backup.persons.associate { it.id to freshPersonId() }
        val persons = backup.persons.map { p ->
            p.copy(id = map.getValue(p.id), fatherId = p.fatherId?.let(map::get), motherId = p.motherId?.let(map::get))
        }
        val marriages = backup.marriages.mapNotNull { m ->
            val x = map[m.partner1Id] ?: return@mapNotNull null
            val y = map[m.partner2Id] ?: return@mapNotNull null
            m.copy(id = freshMarriageId(), partner1Id = x, partner2Id = y).normalized()
        }
        val deletions = if (replaceExisting) {
            ChangeSet(deletePersonIds = graph.people.map { it.id }.toSet(), deleteMarriageIds = graph.marriages.map { it.id }.toSet())
        } else ChangeSet.EMPTY
        // New ids never equal old ones (unless replacing, where old ids are deleted anyway and
        // the deletion is listed first, so an upsert of a reused id is still applied last).
        return deletions + ChangeSet(upsertPersons = persons, upsertMarriages = marriages)
            .let { cs -> cs.copy(deletePersonIds = cs.deletePersonIds - persons.map { it.id }.toSet(), deleteMarriageIds = cs.deleteMarriageIds - marriages.map { it.id }.toSet()) }
    }
}
