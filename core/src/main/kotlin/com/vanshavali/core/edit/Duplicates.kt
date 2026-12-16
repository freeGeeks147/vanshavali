package com.vanshavali.core.edit

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** Finding people entered twice, e.g. when two relatives' trees are joined. */
object Duplicates {

    private fun norm(name: String) = name.trim().lowercase().filter { it.isLetterOrDigit() }

    /** Same first name (ignoring case, spaces and dots). */
    fun sameName(a: Person, b: Person): Boolean = norm(a.givenName).let { it.isNotEmpty() && it == norm(b.givenName) }

    private fun compatible(a: Person, b: Person) =
        a.gender == Gender.UNKNOWN || b.gender == Gender.UNKNOWN || a.gender == b.gender

    /**
     * Says that [dropId] is really [keepId], then follows the family outwards: their fathers are
     * then the same person, so are their mothers, their spouses (same name, or each has only
     * one) and their children of the same name. Returns removed id → kept id, for
     * [FamilyEditor.merge]. Pairs that can't be the same person (different gender, or one is
     * the other's ancestor) are left alone.
     */
    fun plan(graph: FamilyGraph, keepId: Long, dropId: Long): Map<Long, Long> {
        val map = LinkedHashMap<Long, Long>()
        fun resolve(id: Long): Long {
            var x = id
            while (x in map) x = map.getValue(x)
            return x
        }
        val queue = ArrayDeque(listOf(keepId to dropId))
        while (queue.isNotEmpty()) {
            val (k0, d0) = queue.removeFirst()
            val k = resolve(k0)
            val d = resolve(d0)
            if (k == d) continue
            val kp = graph[k] ?: continue
            val dp = graph[d] ?: continue
            if (!compatible(kp, dp)) continue
            if (d in graph.ancestors(k) || d in graph.descendants(k)) continue
            map[d] = k

            val kf = graph.father(k)
            val df = graph.father(d)
            if (kf != null && df != null) queue += kf.id to df.id
            val km = graph.mother(k)
            val dm = graph.mother(d)
            if (km != null && dm != null) queue += km.id to dm.id

            val ks = graph.spouses(k)
            val ds = graph.spouses(d)
            for (s in ds) {
                val match = ks.firstOrNull { sameName(it, s) } ?: ks.singleOrNull()?.takeIf { ds.size == 1 }
                if (match != null) queue += match.id to s.id
            }
            val kc = graph.children(k)
            for (c in graph.children(d)) {
                kc.firstOrNull { sameName(it, c) && compatible(it, c) }?.let { queue += it.id to c.id }
            }
        }
        return map
    }

    /** Pairs of people in the same immediate family (siblings or a parent's children) with the same name. */
    fun likely(graph: FamilyGraph): List<Pair<Person, Person>> {
        val out = mutableListOf<Pair<Person, Person>>()
        for (p in graph.people) {
            for (s in graph.siblings(p.id)) if (p.id < s.id && sameName(p, s) && compatible(p, s)) out += p to s
            val spouses = graph.spouses(p.id)
            for (i in spouses.indices) for (j in i + 1 until spouses.size) {
                if (sameName(spouses[i], spouses[j])) out += spouses[i] to spouses[j]
            }
        }
        return out.distinctBy { it.first.id to it.second.id }
    }
}
