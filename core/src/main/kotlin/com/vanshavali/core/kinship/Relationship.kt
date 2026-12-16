package com.vanshavali.core.kinship

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

enum class HopKind { PARENT, CHILD, SIBLING, SPOUSE }

/** One step along a relationship path, landing on [person]. */
data class Hop(val kind: HopKind, val person: Person)

/** A kinship term in romanised Hindi and Devanagari, e.g. ("Chacha", "चाचा"). */
data class KinTerm(val roman: String, val devanagari: String) {
    override fun toString(): String = "$roman ($devanagari)"
}

/**
 * How [to] is related to [from]: "[to] is [from]'s <english>" / "<hindi>".
 *
 * [code] uses standard kinship notation, one letter per hop:
 * F father, M mother, P parent, S son, D daughter, C child,
 * B brother, Z sister, G sibling, H husband, W wife, E spouse.
 * e.g. "FB" = father's brother.
 */
data class Relationship(
    val from: Person,
    val to: Person,
    val hops: List<Hop>,
    val code: String,
    val hindi: KinTerm?,
    val english: String,
    /** Literal chain such as "father's brother's wife". */
    val description: String,
) {
    /** True when the path never passes through a marriage. */
    val isBloodRelation: Boolean get() = hops.none { it.kind == HopKind.SPOUSE }
}

class RelationshipFinder(private val graph: FamilyGraph) {

    /** Shortest relationship path from [fromId] to [toId], or null if they are not connected. */
    fun find(fromId: Long, toId: Long, maxHops: Int = 16): Relationship? {
        val from = graph[fromId] ?: return null
        val to = graph[toId] ?: return null
        if (fromId == toId) {
            return Relationship(from, to, emptyList(), "", KinTerm("Swayam", "स्वयं"), "self", "self")
        }

        // Breadth-first search. Neighbour order (parents, siblings, children, spouses) breaks ties
        // in favour of blood relations and the most "natural" description.
        val previous = HashMap<Long, Pair<Long, HopKind>>()
        val depth = HashMap<Long, Int>().apply { put(fromId, 0) }
        val queue = ArrayDeque(listOf(fromId))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current == toId) break
            val d = depth.getValue(current)
            if (d >= maxHops) continue
            for ((kind, neighbour) in neighbours(current)) {
                if (neighbour in depth) continue
                depth[neighbour] = d + 1
                previous[neighbour] = current to kind
                queue.addLast(neighbour)
            }
        }
        if (toId !in depth) return null

        val hops = ArrayDeque<Hop>()
        var cursor = toId
        while (cursor != fromId) {
            val (prev, kind) = previous.getValue(cursor)
            hops.addFirst(Hop(kind, graph[cursor]!!))
            cursor = prev
        }
        return describe(from, to, hops.toList())
    }

    private fun neighbours(id: Long): List<Pair<HopKind, Long>> =
        graph.parents(id).map { HopKind.PARENT to it.id } +
            graph.siblings(id).map { HopKind.SIBLING to it.id } +
            graph.children(id).map { HopKind.CHILD to it.id } +
            graph.spouses(id).map { HopKind.SPOUSE to it.id }

    companion object {
        fun letter(hop: Hop): Char = when (hop.kind) {
            HopKind.PARENT -> hop.person.gender.pick('F', 'M', 'P')
            HopKind.CHILD -> hop.person.gender.pick('S', 'D', 'C')
            HopKind.SIBLING -> hop.person.gender.pick('B', 'Z', 'G')
            HopKind.SPOUSE -> hop.person.gender.pick('H', 'W', 'E')
        }

        fun describe(from: Person, to: Person, hops: List<Hop>): Relationship {
            val code = hops.joinToString("") { letter(it).toString() }
            val chain = listOf(from) + hops.map { it.person }
            val description = code.map { WORDS.getValue(it) }.joinToString("'s ")
            return Relationship(
                from = from,
                to = to,
                hops = hops,
                code = code,
                hindi = KinshipTerms.hindi(code, chain),
                english = KinshipTerms.english(code, chain) ?: description,
                description = description,
            )
        }

        private val WORDS = mapOf(
            'F' to "father", 'M' to "mother", 'P' to "parent",
            'S' to "son", 'D' to "daughter", 'C' to "child",
            'B' to "brother", 'Z' to "sister", 'G' to "sibling",
            'H' to "husband", 'W' to "wife", 'E' to "spouse",
        )
    }
}

internal fun <T> Gender.pick(male: T, female: T, unknown: T): T = when (this) {
    Gender.MALE -> male
    Gender.FEMALE -> female
    Gender.UNKNOWN -> unknown
}
