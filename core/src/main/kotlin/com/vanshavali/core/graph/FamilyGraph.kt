package com.vanshavali.core.graph

import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person

/**
 * Immutable, indexed view over all people and marriages. Every query is safe against
 * dangling ids (a parent id that points at a deleted person is ignored) and against
 * accidental cycles in user-entered data.
 */
class FamilyGraph(persons: Collection<Person>, marriages: Collection<Marriage>) {

    private val byId: Map<Long, Person> = persons.associateBy { it.id }

    val people: List<Person> = byId.values.sortedBy { it.id }

    val marriages: List<Marriage> = marriages
        .filter { it.partner1Id in byId && it.partner2Id in byId && it.partner1Id != it.partner2Id }
        .map { it.normalized() }
        .distinctBy { it.partner1Id to it.partner2Id }

    private val childrenOf: Map<Long, List<Long>> = buildMap<Long, MutableList<Long>> {
        for (p in people) {
            for (parent in listOfNotNull(p.fatherId, p.motherId).distinct()) {
                if (parent in byId && parent != p.id) getOrPut(parent) { mutableListOf() }.add(p.id)
            }
        }
    }.mapValues { (_, ids) -> ids.sortedWith(compareBy({ byId[it]?.birthYear ?: Int.MAX_VALUE }, { it })) }

    private val spousesOf: Map<Long, List<Long>> = buildMap<Long, MutableList<Long>> {
        for (m in this@FamilyGraph.marriages) {
            getOrPut(m.partner1Id) { mutableListOf() }.add(m.partner2Id)
            getOrPut(m.partner2Id) { mutableListOf() }.add(m.partner1Id)
        }
    }

    val size: Int get() = byId.size
    fun isEmpty(): Boolean = byId.isEmpty()

    operator fun get(id: Long?): Person? = id?.let { byId[it] }
    operator fun contains(id: Long): Boolean = id in byId

    fun father(id: Long): Person? = byId[id]?.fatherId?.takeIf { it != id }?.let { byId[it] }
    fun mother(id: Long): Person? = byId[id]?.motherId?.takeIf { it != id }?.let { byId[it] }
    fun parents(id: Long): List<Person> = listOfNotNull(father(id), mother(id)).distinctBy { it.id }
    fun children(id: Long): List<Person> = childrenOf[id].orEmpty().mapNotNull { byId[it] }
    fun spouses(id: Long): List<Person> = spousesOf[id].orEmpty().mapNotNull { byId[it] }

    /** Everyone who shares at least one recorded parent with [id], eldest first. */
    fun siblings(id: Long): List<Person> =
        parents(id).flatMap { children(it.id) }
            .filter { it.id != id }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.birthYear ?: Int.MAX_VALUE }, { it.id }))

    fun isMarried(a: Long, b: Long): Boolean = spousesOf[a].orEmpty().contains(b)

    /** All recorded ancestors of [id] (not including [id]). */
    fun ancestors(id: Long): Set<Long> {
        val seen = LinkedHashSet<Long>()
        val queue = ArrayDeque(parents(id).map { it.id })
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (next == id || !seen.add(next)) continue
            parents(next).forEach { queue.addLast(it.id) }
        }
        return seen
    }

    /** All recorded descendants of [id] (not including [id]). */
    fun descendants(id: Long): Set<Long> {
        val seen = LinkedHashSet<Long>()
        val queue = ArrayDeque(childrenOf[id].orEmpty())
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (next == id || !seen.add(next)) continue
            childrenOf[next].orEmpty().forEach { queue.addLast(it) }
        }
        return seen
    }

    /** True when making [parentId] a parent of [childId] would make someone their own ancestor. */
    fun wouldCreateCycle(childId: Long, parentId: Long): Boolean =
        childId == parentId || parentId in descendants(childId)

    /** The eldest person reachable by following fathers upward (the head of the vansh). */
    fun patrilinealRoot(id: Long): Person? {
        var current = byId[id] ?: return null
        val seen = mutableSetOf(current.id)
        while (true) {
            val f = father(current.id) ?: return current
            if (!seen.add(f.id)) return current
            current = f
        }
    }

    /** The paternal line from [id] up to the eldest known forefather: [self, father, grandfather, ...]. */
    fun paternalLine(id: Long): List<Person> {
        val line = mutableListOf<Person>()
        var current = byId[id]
        val seen = mutableSetOf<Long>()
        while (current != null && seen.add(current.id)) {
            line += current
            current = father(current.id)
        }
        return line
    }

    /** Number of generations in the longest recorded parent→child chain. */
    fun generationCount(): Int {
        val memo = HashMap<Long, Int>()
        fun depth(id: Long, stack: MutableSet<Long>): Int {
            memo[id]?.let { return it }
            if (!stack.add(id)) return 0 // cycle guard
            val d = 1 + (parents(id).maxOfOrNull { depth(it.id, stack) } ?: 0)
            stack.remove(id)
            memo[id] = d
            return d
        }
        return people.maxOfOrNull { depth(it.id, mutableSetOf()) } ?: 0
    }

    fun search(query: String): List<Person> {
        val q = query.trim().lowercase()
        val sorted = people.sortedWith(compareBy({ it.displayName.lowercase() }, { it.id }))
        if (q.isEmpty()) return sorted
        return sorted.filter { p ->
            p.displayName.lowercase().contains(q) ||
                p.gotra?.lowercase()?.contains(q) == true ||
                p.nativePlace?.lowercase()?.contains(q) == true
        }
    }

    companion object {
        val EMPTY = FamilyGraph(emptyList(), emptyList())
    }
}

fun Gender.opposite(): Gender = when (this) {
    Gender.MALE -> Gender.FEMALE
    Gender.FEMALE -> Gender.MALE
    Gender.UNKNOWN -> Gender.UNKNOWN
}

/** This family after [changes] are saved (deletions first, then additions and updates). */
fun FamilyGraph.applying(changes: com.vanshavali.core.edit.ChangeSet): FamilyGraph {
    val persons = people.associateBy { it.id }.toMutableMap()
    val marriageMap = marriages.associateBy { it.id }.toMutableMap()
    changes.deletePersonIds.forEach { persons.remove(it) }
    changes.deleteMarriageIds.forEach { marriageMap.remove(it) }
    changes.upsertPersons.forEach { persons[it.id] = it }
    changes.upsertMarriages.forEach { marriageMap[it.id] = it }
    return FamilyGraph(persons.values, marriageMap.values)
}

/** One person with their closest family, as the family screen shows them. */
data class CloseFamily(
    val person: Person,
    val father: Person?,
    val mother: Person?,
    val spouses: List<Person>,
    val siblings: List<Person>,
    val children: List<Person>,
)

fun FamilyGraph.closeFamily(id: Long): CloseFamily? {
    val p = this[id] ?: return null
    return CloseFamily(p, father(id), mother(id), spouses(id), siblings(id), children(id))
}
