package com.vanshavali.core.layout

import com.vanshavali.core.graph.FamilyGraph

/**
 * A positioned box group. [x] is the left edge and [width] the number of person boxes in the
 * group (the person plus spouses shown beside them), both in box units. [depth] is the row.
 */
data class LayoutNode(
    val personId: Long,
    val partnerIds: List<Long>,
    val x: Double,
    val depth: Int,
    val width: Int,
) {
    val right: Double get() = x + width
    /** Where lines to the next row attach: between a couple, or the middle of a single box. */
    val anchorX: Double get() = x + width / 2.0
}

data class LayoutEdge(val from: Long, val to: Long)

data class TreeLayout(val nodes: List<LayoutNode>, val edges: List<LayoutEdge>) {
    val width: Double get() = nodes.maxOfOrNull { it.right } ?: 0.0
    val depthCount: Int get() = (nodes.maxOfOrNull { it.depth } ?: -1) + 1
    fun node(personId: Long): LayoutNode? = nodes.firstOrNull { it.personId == personId }
}

/**
 * Lays out a tree without overlaps: each subtree is placed left to right, parents are centred over
 * their children, and a subtree is pushed right whenever any of its rows would collide with what is
 * already placed on that row. People who appear twice (e.g. cousin marriages) are drawn once.
 */
object TreeLayouter {

    const val GAP = 0.25

    /** Descendants of [rootId], with spouses beside each person. Row 0 is the root. */
    fun descendants(graph: FamilyGraph, rootId: Long, maxDepth: Int = 12): TreeLayout =
        Builder(
            childrenOf = { id -> graph.children(id).map { it.id } },
            partnersOf = { id -> graph.spouses(id).map { it.id } },
            maxDepth = maxDepth,
        ).build(rootId)

    /** Ancestors of [rootId]: row 0 is the person, row 1 the parents, and so on (draw upwards). */
    fun ancestors(graph: FamilyGraph, rootId: Long, maxDepth: Int = 6): TreeLayout =
        Builder(
            childrenOf = { id -> graph.parents(id).map { it.id } },
            partnersOf = { emptyList() },
            maxDepth = maxDepth,
        ).build(rootId)

    private class Placed(
        val personId: Long,
        val partnerIds: List<Long>,
        var x: Double,
        val depth: Int,
        val width: Int,
        val kids: List<Placed>,
    ) {
        val center get() = x + width / 2.0
    }

    private class Builder(
        val childrenOf: (Long) -> List<Long>,
        val partnersOf: (Long) -> List<Long>,
        val maxDepth: Int,
    ) {
        val nextFree = HashMap<Int, Double>()
        val visited = HashSet<Long>()

        fun build(rootId: Long): TreeLayout {
            val root = place(rootId, 0) ?: return TreeLayout(emptyList(), emptyList())
            val nodes = mutableListOf<LayoutNode>()
            val edges = mutableListOf<LayoutEdge>()
            fun collect(p: Placed) {
                nodes += LayoutNode(p.personId, p.partnerIds, p.x, p.depth, p.width)
                p.kids.forEach { edges += LayoutEdge(p.personId, it.personId); collect(it) }
            }
            collect(root)
            return TreeLayout(nodes, edges)
        }

        fun place(id: Long, depth: Int): Placed? {
            if (!visited.add(id)) return null
            val partners = partnersOf(id).filter { visited.add(it) }
            val width = 1 + partners.size
            val kids = if (depth < maxDepth) childrenOf(id).mapNotNull { place(it, depth + 1) } else emptyList()
            val free = nextFree[depth] ?: 0.0
            var left = if (kids.isEmpty()) free else (kids.first().center + kids.last().center) / 2 - width / 2.0
            if (left < free) {
                val shift = free - left
                kids.forEach { shift(it, shift) }
                left = free
            }
            nextFree[depth] = left + width + GAP
            return Placed(id, partners, left, depth, width, kids)
        }

        /** Moves a subtree right. It is the right-most content on each of its rows, so free space grows. */
        fun shift(p: Placed, dx: Double) {
            p.x += dx
            nextFree[p.depth] = maxOf(nextFree[p.depth] ?: 0.0, p.x + p.width + GAP)
            p.kids.forEach { shift(it, dx) }
        }
    }
}
