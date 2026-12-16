package com.vanshavali.core

import com.vanshavali.core.SampleFamily.AMIT
import com.vanshavali.core.SampleFamily.GEETA
import com.vanshavali.core.SampleFamily.RAMPRASAD
import com.vanshavali.core.SampleFamily.SUNITA
import com.vanshavali.core.SampleFamily.SURESH
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.layout.TreeLayout
import com.vanshavali.core.layout.TreeLayouter
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LayoutAndRelativesTest {
    private val g = SampleFamily.graph()

    private fun assertNoOverlaps(layout: TreeLayout) {
        layout.nodes.groupBy { it.depth }.forEach { (_, row) ->
            row.sortedBy { it.x }.zipWithNext().forEach { (a, b) ->
                assertTrue(a.right + TreeLayouter.GAP <= b.x + 1e-9, "overlap between ${a.personId} and ${b.personId}")
            }
        }
    }

    @Test fun descendantLayout() {
        val layout = TreeLayouter.descendants(g, RAMPRASAD)
        assertNoOverlaps(layout)
        assertEquals(3, layout.depthCount)
        // Everyone in the Sharma line appears exactly once, spouses beside them.
        val shown = layout.nodes.flatMap { listOf(it.personId) + it.partnerIds }
        assertEquals(shown.size, shown.toSet().size)
        assertEquals(listOf(SUNITA), layout.node(SURESH)!!.partnerIds)
        // Parents are centred over their children.
        for (node in layout.nodes) {
            val kids = layout.edges.filter { it.from == node.personId }.map { layout.node(it.to)!! }
            if (kids.isNotEmpty()) assertEquals((kids.first().anchorX + kids.last().anchorX) / 2, node.anchorX, 1e-9)
        }
    }

    @Test fun wideFamilyHasNoOverlaps() {
        // A root with 6 married children, each with 0-3 children, forces subtree shifting.
        val people = mutableListOf(Person(1, "Root", gender = Gender.MALE))
        val marriages = mutableListOf<Marriage>()
        var id = 2L
        repeat(6) { i ->
            val child = id++
            people += Person(child, "C$i", gender = Gender.MALE, fatherId = 1)
            val wife = id++
            people += Person(wife, "W$i", gender = Gender.FEMALE)
            marriages += Marriage(i.toLong(), child, wife)
            repeat(i % 4) { people += Person(id++, "G$i$it", fatherId = child, motherId = wife) }
        }
        assertNoOverlaps(TreeLayouter.descendants(FamilyGraph(people, marriages), 1))
    }

    @Test fun ancestorLayout() {
        val layout = TreeLayouter.ancestors(g, AMIT)
        assertNoOverlaps(layout)
        assertEquals(7, layout.nodes.size)
        assertEquals(3, layout.depthCount)
    }

    @Test fun relativesRules() {
        // A new child of Suresh gets Sunita as mother automatically.
        val child = Relatives.withParent(g, SURESH, Person(givenName = "New"))
        assertEquals(SURESH, child.fatherId)
        assertEquals(SUNITA, child.motherId)
        // ...and adding through the mother gives the father too.
        val viaMother = Relatives.withParent(g, SUNITA, Person(givenName = "New"))
        assertEquals(SURESH, viaMother.fatherId)

        val son = Relatives.prefill(g, SUNITA, RelationKind.SON)
        assertEquals("Sharma", son.surname)
        assertEquals(Gender.MALE, son.gender)
        assertNull(son.gotra) // inherited from the father, not copied

        val father = Relatives.prefill(g, RAMPRASAD, RelationKind.FATHER)
        assertEquals("Kashyap", father.gotra)

        assertEquals(LinkProblem.WOULD_CREATE_CYCLE, Relatives.validateLink(g, RAMPRASAD, RelationKind.FATHER, AMIT))
        assertEquals(LinkProblem.ALREADY_MARRIED, Relatives.validateLink(g, SURESH, RelationKind.SPOUSE, SUNITA))
        assertEquals(LinkProblem.SAME_PERSON, Relatives.validateLink(g, AMIT, RelationKind.SON, AMIT))
        assertEquals(LinkProblem.NEEDS_A_PARENT, Relatives.validateLink(g, RAMPRASAD, RelationKind.BROTHER, GEETA))
        assertNull(Relatives.validateLink(g, AMIT, RelationKind.SPOUSE, GEETA))
    }
}
