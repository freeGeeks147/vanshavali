package com.vanshavali.core.calendar

import com.vanshavali.core.graph.FamilyGraph

enum class QuestionKind {
    /** "Do you know X's father's name?" */
    FATHER,
    MOTHER,
    /** "When is X's birthday?" (living) */
    BIRTHDAY,
    /** "On which tithi did X pass away?" */
    DEATH_TITHI,
    /** "Which is X's native village?" */
    NATIVE_PLACE,
    /** "Is X married? Add their wife / husband." */
    SPOUSE,
}

data class TreeQuestion(val personId: Long, val kind: QuestionKind)

/**
 * Small questions that grow the tree a little every day. People closest to [meId] come first,
 * then elders before the young (they hold the memories), and the order turns with [daySeed] so
 * a different question shows each day.
 */
object TreeQuestions {

    fun all(graph: FamilyGraph, meId: Long?): List<TreeQuestion> {
        val distance = distances(graph, meId)
        val people = graph.people.sortedWith(
            compareBy({ distance[it.id] ?: Int.MAX_VALUE }, { it.birthYear ?: Int.MAX_VALUE }, { it.id }),
        )
        val result = ArrayList<TreeQuestion>()
        for (p in people) {
            val adult = p.birthYear?.let { java.time.Year.now().value - it >= 21 } ?: true
            if (p.fatherId == null) result += TreeQuestion(p.id, QuestionKind.FATHER)
            if (p.motherId == null && p.fatherId != null) result += TreeQuestion(p.id, QuestionKind.MOTHER)
            if (p.isLiving && (p.birthMonth == null || p.birthDay == null)) result += TreeQuestion(p.id, QuestionKind.BIRTHDAY)
            if (!p.isLiving && FamilyCalendar.deathTithiKnown(p).not()) result += TreeQuestion(p.id, QuestionKind.DEATH_TITHI)
            if (p.nativePlace.isNullOrBlank() && graph.father(p.id) == null) result += TreeQuestion(p.id, QuestionKind.NATIVE_PLACE)
            if (adult && graph.spouses(p.id).isEmpty() && graph.children(p.id).isNotEmpty()) result += TreeQuestion(p.id, QuestionKind.SPOUSE)
        }
        return result
    }

    /** A few questions for today. */
    fun forToday(graph: FamilyGraph, meId: Long?, daySeed: Long, count: Int = 1): List<TreeQuestion> {
        val list = all(graph, meId)
        if (list.isEmpty()) return emptyList()
        // Stay among the nearest dozen questions, rotating daily.
        val pool = list.take(12)
        val start = Math.floorMod(daySeed, pool.size.toLong()).toInt()
        return (0 until minOf(count, pool.size)).map { pool[(start + it) % pool.size] }
    }

    private fun distances(graph: FamilyGraph, meId: Long?): Map<Long, Int> {
        if (meId == null || meId !in graph) return emptyMap()
        val dist = HashMap<Long, Int>().apply { put(meId, 0) }
        val queue = ArrayDeque(listOf(meId))
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            val d = dist.getValue(id)
            for (n in graph.parents(id) + graph.children(id) + graph.spouses(id) + graph.siblings(id)) {
                if (n.id !in dist) { dist[n.id] = d + 1; queue.addLast(n.id) }
            }
        }
        return dist
    }
}
