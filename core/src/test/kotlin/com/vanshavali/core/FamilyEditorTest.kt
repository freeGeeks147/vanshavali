package com.vanshavali.core

import com.vanshavali.core.SampleFamily.AMIT
import com.vanshavali.core.SampleFamily.GEETA
import com.vanshavali.core.SampleFamily.RAMPRASAD
import com.vanshavali.core.SampleFamily.SUNITA
import com.vanshavali.core.SampleFamily.SURESH
import com.vanshavali.core.SampleFamily.VINOD
import com.vanshavali.core.edit.ChangeSet
import com.vanshavali.core.edit.EditResult
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.edit.Ids
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FamilyEditorTest {
    private val g = SampleFamily.graph()

    /** Applies a change set the way the stores do, for checking results. */
    private fun FamilyGraph.apply(c: ChangeSet): FamilyGraph {
        val persons = people.filter { it.id !in c.deletePersonIds }.associateBy { it.id }.toMutableMap()
        c.upsertPersons.forEach { persons[it.id] = it }
        val marriages = this.marriages.filter { it.id !in c.deleteMarriageIds }.associateBy { it.id }.toMutableMap()
        c.upsertMarriages.forEach { marriages[it.id] = it }
        return FamilyGraph(persons.values, marriages.values)
    }

    private fun counter(start: Long = 1000): () -> Long { var n = start; return { n++ } }

    @Test fun idsNeverClashWithExisting() {
        // The generator first returns ids already in use; the editor must skip them.
        val ids = mutableListOf(AMIT, SURESH, 500L)
        val done = FamilyEditor(g) { ids.removeAt(0) }.addPerson(Person(givenName = "New"))
        assertEquals(500L, done.personId)
        repeat(1000) { assertTrue(Ids.random() in 1..Ids.MAX_SAFE) }
    }

    @Test fun addFatherMarriesExistingMother() {
        val people = listOf(Person(1, "Child", motherId = 2), Person(2, "Mother", gender = Gender.FEMALE))
        val g0 = FamilyGraph(people, emptyList())
        val done = FamilyEditor(g0, counter()).addRelative(1, RelationKind.FATHER, Person(givenName = "Father", gender = Gender.MALE), "?")
        val g1 = g0.apply(done.changes)
        assertEquals(done.personId, g1[1]!!.fatherId)
        assertTrue(g1.isMarried(done.personId!!, 2))
    }

    @Test fun addChildGetsBothParents() {
        val done = FamilyEditor(g, counter()).addRelative(SUNITA, RelationKind.DAUGHTER, Person(givenName = "Riya", gender = Gender.FEMALE), "?")
        val child = g.apply(done.changes)[done.personId]!!
        assertEquals(SURESH, child.fatherId)
        assertEquals(SUNITA, child.motherId)
    }

    @Test fun siblingWithoutParentsGetsPlaceholderFather() {
        val g0 = FamilyGraph(listOf(Person(1, "Ram", "Verma", Gender.MALE, gotra = "Atri")), emptyList())
        val done = FamilyEditor(g0, counter()).addRelative(1, RelationKind.BROTHER, Person(givenName = "Shyam", gender = Gender.MALE), "Father of Ram")
        val g1 = g0.apply(done.changes)
        assertEquals(3, g1.size)
        assertEquals(listOf(done.personId), g1.siblings(1).map { it.id })
        val father = g1.father(1)!!
        assertEquals("Father of Ram", father.givenName)
        assertEquals("Atri", father.gotra)
    }

    @Test fun deleteKeepsChildrenAndRemovesLinks() {
        val g1 = g.apply(FamilyEditor(g).deletePerson(SURESH))
        assertEquals(null, g1[SURESH])
        assertEquals(null, g1[AMIT]!!.fatherId)
        assertEquals(SUNITA, g1[AMIT]!!.motherId)
        assertTrue(g1.spouses(SUNITA).isEmpty())
    }

    @Test fun linkAndUnlink() {
        val refused = FamilyEditor(g).link(RAMPRASAD, RelationKind.FATHER, AMIT)
        assertEquals(EditResult.Refused(LinkProblem.WOULD_CREATE_CYCLE), refused)

        val unmarried = g.apply(FamilyEditor(g).unlink(GEETA, VINOD))
        assertTrue(!unmarried.isMarried(GEETA, VINOD))
        val noFather = g.apply(FamilyEditor(g).unlink(SURESH, AMIT))
        assertEquals(null, noFather[AMIT]!!.fatherId)
        assertTrue(FamilyEditor(g).unlink(AMIT, VINOD).isEmpty)
        // Marrying twice changes nothing.
        assertTrue(FamilyEditor(g).marry(GEETA, VINOD).isEmpty)
    }

    @Test fun importAddsWithNewIdsOrReplaces() {
        val backup = FamilyBackup(
            persons = listOf(Person(1, "Father", gender = Gender.MALE), Person(2, "Child", fatherId = 1)),
            marriages = listOf(Marriage(1, 1, 1)),
        )
        val added = g.apply(FamilyEditor(g, counter()).importBackup(backup, replaceExisting = false))
        assertEquals(g.size + 2, added.size)
        val child = added.people.single { it.givenName == "Child" }
        assertEquals("Father", added.father(child.id)!!.givenName)
        assertTrue(child.id !in g)

        val replaced = g.apply(FamilyEditor(g, counter()).importBackup(backup, replaceExisting = true))
        assertEquals(setOf("Father", "Child"), replaced.people.map { it.givenName }.toSet())
    }

    @Test fun chunking() {
        val big = ChangeSet(upsertPersons = (1L..1200L).map { Person(it, "P$it") }, deletePersonIds = (2000L..2100L).toSet())
        val chunks = big.chunked(450)
        assertEquals(3, chunks.size)
        assertTrue(chunks.all { it.size <= 450 })
        assertEquals(big.size, chunks.sumOf { it.size })
    }
}
