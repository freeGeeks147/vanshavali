package com.vanshavali.core

import com.vanshavali.core.edit.ChangeSet
import com.vanshavali.core.edit.Duplicates
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.applying
import com.vanshavali.core.graph.closeFamily
import com.vanshavali.core.join.JoinPlanner
import com.vanshavali.core.kinship.RelationshipFinder
import com.vanshavali.core.model.Gender.FEMALE
import com.vanshavali.core.model.Gender.MALE
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import com.vanshavali.core.sample.ExampleFamilies
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JoinTest {

    private fun names(g: FamilyGraph, people: List<Person>) = people.map { it.givenName }.sorted()
    private fun find(g: FamilyGraph, name: String) = g.people.single { it.givenName == name }

    @Test
    fun `ten example families are one connected tree`() {
        val g = ExampleFamilies.graph
        assertEquals(10, g.people.map { it.surname }.toSet().size)
        assertTrue(ExampleFamilies.FAMILY_NAMES.all { s -> g.people.any { it.surname == s } })
        assertTrue(g.size >= 55, "size ${g.size}")
        val finder = RelationshipFinder(g)
        val unreachable = g.people.filter { finder.find(ExampleFamilies.ME, it.id, maxHops = 30) == null }
        assertEquals(emptyList(), unreachable.map { it.displayName })
        // Nothing odd in the data: no one is their own ancestor, parents are older than children.
        for (p in g.people) {
            assertTrue(p.id !in g.ancestors(p.id))
            for (parent in g.parents(p.id)) assertTrue(parent.birthYear!! + 15 <= p.birthYear!!, "${parent.givenName} -> ${p.givenName}")
        }
    }

    @Test
    fun `relations from me in the example`() {
        val g = ExampleFamilies.graph
        val finder = RelationshipFinder(g)
        fun hindi(id: Long) = finder.find(ExampleFamilies.ME, id)!!.hindi?.roman
        assertEquals("Dadi", hindi(ExampleFamilies.KAMLA))
        assertEquals("Nana", hindi(ExampleFamilies.MOHAN))
        assertEquals("Bua", hindi(ExampleFamilies.GEETA))
        assertEquals("Chachi", hindi(ExampleFamilies.REKHA))
        assertEquals("Mama", hindi(ExampleFamilies.ANIL))
        assertEquals("Sasur", hindi(ExampleFamilies.GOPAL))
        assertEquals("Beta", hindi(ExampleFamilies.AARAV))
        val close = g.closeFamily(ExampleFamilies.ME)!!
        assertEquals("Suresh", close.father?.givenName)
        assertEquals("Sunita", close.mother?.givenName)
        assertEquals(listOf("Priya"), close.spouses.map { it.givenName })
        assertEquals(listOf("Neha"), close.siblings.map { it.givenName })
        assertEquals(listOf("Aarav"), close.children.map { it.givenName })
    }

    @Test
    fun `then drops what a later step deletes`() {
        val a = Person(1, "A")
        val first = ChangeSet(upsertPersons = listOf(a, Person(2, "B")))
        val combined = first.then(ChangeSet(deletePersonIds = setOf(1)))
        assertEquals(listOf(2L), combined.upsertPersons.map { it.id })
        assertEquals(setOf(1L), combined.deletePersonIds)
        val back = combined.then(ChangeSet(upsertPersons = listOf(a)))
        assertEquals(emptySet(), back.deletePersonIds)
    }

    @Test
    fun `merging a duplicate father moves children, marriage and details`() {
        val g = FamilyGraph(
            listOf(
                Person(1, "Suresh", "Sharma", MALE, birthYear = 1970),
                Person(2, "Suresh", "", MALE, phone = "+919000000011"),
                Person(3, "Amit", gender = MALE, fatherId = 1),
                Person(4, "Neha", gender = FEMALE, fatherId = 2, motherId = 5),
                Person(5, "Sunita", gender = FEMALE),
                Person(6, "Sunita", gender = FEMALE),
            ),
            listOf(Marriage(10, 1, 6), Marriage(11, 2, 5)),
        )
        val plan = Duplicates.plan(g, keepId = 1, dropId = 2)
        assertEquals(mapOf(2L to 1L, 5L to 6L), plan)
        val after = g.applying(FamilyEditor(g).merge(plan))
        assertEquals(4, after.size)
        assertEquals("+919000000011", after[1]!!.phone)
        assertEquals(1970, after[1]!!.birthYear)
        assertEquals(listOf("Amit", "Neha"), names(after, after.children(1)))
        assertEquals(6L, after[4]!!.motherId)
        assertEquals(1, after.marriages.size)
    }

    @Test
    fun `merge refuses a man and a woman, or an ancestor`() {
        val g = FamilyGraph(
            listOf(Person(1, "Asha", gender = FEMALE), Person(2, "Asha", gender = MALE), Person(3, "X", fatherId = 1)),
            emptyList(),
        )
        assertEquals(emptyMap(), Duplicates.plan(g, 1, 2))
        assertEquals(emptyMap(), Duplicates.plan(g, 1, 3))
    }

    // Suresh = Sunita with son Amit, as entered by Amit.
    private val amitsFamily = FamilyGraph(
        listOf(
            Person(1, "Suresh", "Sharma", MALE),
            Person(2, "Sunita", "Sharma", FEMALE),
            Person(3, "Amit", "Sharma", MALE, fatherId = 1, motherId = 2),
        ),
        listOf(Marriage(9, 1, 2)),
    )

    @Test
    fun `sister scans brother's QR and the shared parents are merged`() {
        // Neha's own tree: her parents (typed by her) and her husband.
        val nehas = FamilyGraph(
            listOf(
                Person(101, "Neha", "Joshi", FEMALE, fatherId = 102, motherId = 103),
                Person(102, "Suresh", "Sharma", MALE),
                Person(103, "Sunita", "", FEMALE, birthMonth = 8, birthDay = 8),
                Person(104, "Rahul", "Joshi", MALE),
            ),
            listOf(Marriage(20, 102, 103), Marriage(21, 101, 104)),
        )
        val plan = JoinPlanner.plan(amitsFamily, qrPersonId = 3, relation = RelationKind.BROTHER, mine = nehas, myId = 101, newMe = null)!!
        val g = amitsFamily.applying(plan.changes)
        assertEquals(5, g.size)
        assertEquals("Neha", g[plan.meId]!!.givenName)
        assertEquals(listOf("Neha"), names(g, g.siblings(3)))
        assertEquals(8, g[2]!!.birthDay) // Sunita got the birthday Neha knew
        assertEquals(listOf("Rahul"), names(g, g.spouses(plan.meId)))
        assertEquals(2, g.marriages.size)
    }

    @Test
    fun `scanning your own QR claims your place and brings your wife and son`() {
        val mine = FamilyGraph(
            listOf(
                Person(201, "Amit", "Sharma", MALE, birthYear = 1996),
                Person(202, "Priya", "Sharma", FEMALE),
                Person(203, "Aarav", "Sharma", MALE, fatherId = 201, motherId = 202),
            ),
            listOf(Marriage(30, 201, 202)),
        )
        val plan = JoinPlanner.plan(amitsFamily, qrPersonId = 3, relation = null, mine = mine, myId = 201, newMe = null)!!
        val g = amitsFamily.applying(plan.changes)
        assertEquals(3L, plan.meId)
        assertEquals(5, g.size)
        assertEquals(1996, g[3]!!.birthYear)
        assertEquals(listOf("Priya"), names(g, g.spouses(3)))
        assertEquals(listOf("Aarav"), names(g, g.children(3)))
        assertEquals("Suresh", g.father(3)!!.givenName)
    }

    @Test
    fun `new user with no tree scans father's QR`() {
        val plan = JoinPlanner.plan(
            amitsFamily, qrPersonId = 1, relation = RelationKind.FATHER,
            mine = FamilyGraph.EMPTY, myId = null, newMe = Person(givenName = "Neha", gender = FEMALE),
        )!!
        val g = amitsFamily.applying(plan.changes)
        assertEquals(4, g.size)
        val neha = g[plan.meId]!!
        assertEquals(1L, neha.fatherId)
        assertEquals(2L, neha.motherId) // father's only wife is her mother
        assertEquals(listOf("Neha"), names(g, g.siblings(3)))
    }

    @Test
    fun `mother typed by me is merged when I scan my father`() {
        val mine = FamilyGraph(
            listOf(Person(301, "Neha", gender = FEMALE, motherId = 302), Person(302, "Mummy", gender = FEMALE)),
            emptyList(),
        )
        val plan = JoinPlanner.plan(amitsFamily, 1, RelationKind.FATHER, mine, 301, null)!!
        val g = amitsFamily.applying(plan.changes)
        assertEquals(4, g.size)
        assertEquals(2L, g[plan.meId]!!.motherId)
    }

    @Test
    fun `father scans son's QR and becomes the father already in the tree`() {
        val mine = FamilyGraph(
            listOf(Person(401, "Suresh", gender = MALE, fatherId = 402), Person(402, "Ramesh", gender = MALE)),
            emptyList(),
        )
        val plan = JoinPlanner.plan(amitsFamily, 3, RelationKind.SON, mine, 401, null)!!
        val g = amitsFamily.applying(plan.changes)
        assertEquals(1L, plan.meId)
        assertEquals(4, g.size)
        assertEquals("Ramesh", g.father(1)!!.givenName)
    }

    @Test
    fun `wife scans husband's QR`() {
        val family = FamilyGraph(listOf(Person(1, "Amit", gender = MALE)), emptyList())
        val plan = JoinPlanner.plan(family, 1, RelationKind.SPOUSE, FamilyGraph.EMPTY, null, Person(givenName = "Priya", gender = FEMALE))!!
        val g = family.applying(plan.changes)
        assertEquals(listOf("Priya"), names(g, g.spouses(1)))
    }

    @Test
    fun `siblings without parents get a shared father`() {
        val family = FamilyGraph(listOf(Person(1, "Amit", "Sharma", MALE)), emptyList())
        val plan = JoinPlanner.plan(
            family, 1, RelationKind.BROTHER, FamilyGraph.EMPTY, null, Person(givenName = "Neha", gender = FEMALE),
            placeholderFatherName = "Amit's father",
        )!!
        val g = family.applying(plan.changes)
        assertEquals(listOf("Neha"), names(g, g.siblings(1)))
        assertEquals("Amit's father", g.father(1)!!.givenName)
    }

    @Test
    fun `this is me inside the same family changes nothing`() {
        val plan = JoinPlanner.plan(amitsFamily, 3, null, amitsFamily, null, null, sameFamily = true)!!
        assertTrue(plan.changes.isEmpty)
        assertEquals(3L, plan.meId)
        assertNull(JoinPlanner.plan(amitsFamily, 99, null, amitsFamily, null, null, sameFamily = true))
    }

    @Test
    fun `joining the example family keeps it whole`() {
        val g0 = ExampleFamilies.graph
        // Riya's friend? No: Riya's husband-to-be scans her QR with his own small tree.
        val mine = FamilyGraph(
            listOf(Person(1, "Yash", "Kapoor", MALE, fatherId = 2), Person(2, "Raj", "Kapoor", MALE)),
            emptyList(),
        )
        val plan = JoinPlanner.plan(g0, ExampleFamilies.RIYA, RelationKind.SPOUSE, mine, 1, null)!!
        val g = g0.applying(plan.changes)
        assertEquals(g0.size + 2, g.size)
        assertNotNull(RelationshipFinder(g).find(ExampleFamilies.ME, plan.meId))
    }
}
