package com.vanshavali.core.io

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/**
 * Writes GEDCOM 5.5.1, the standard exchange format understood by most genealogy software
 * (FamilySearch, Ancestry, MyHeritage, Gramps, ...). Gotra and kuldevta use custom tags
 * (_GOTRA, _KULDEVTA), which other programs keep but may not display.
 */
object GedcomExporter {

    fun export(graph: FamilyGraph, privatizeLiving: Boolean = false): String {
        val out = StringBuilder()
        fun line(level: Int, tag: String, value: String? = null) {
            out.append(level).append(' ').append(tag)
            if (!value.isNullOrEmpty()) out.append(' ').append(value)
            out.append('\n')
        }
        fun text(level: Int, tag: String, value: String) {
            val lines = value.replace("\r", "").split('\n')
            line(level, tag, clean(lines.first()))
            lines.drop(1).forEach { line(level + 1, "CONT", clean(it)) }
        }

        // Families: one per marriage, plus one per parent pair that has children but no recorded marriage.
        data class Fam(val id: Int, val husband: Long?, val wife: Long?, val date: String?, val children: MutableList<Long> = mutableListOf())
        val families = mutableListOf<Fam>()
        fun familyFor(a: Long?, b: Long?, date: String? = null): Fam {
            val (h, w) = orderCouple(graph[a], graph[b])
            families.firstOrNull { setOf(it.husband, it.wife) == setOf(h, w) }?.let { return it }
            return Fam(families.size + 1, h, w, date).also { families += it }
        }
        graph.marriages.forEach { familyFor(it.partner1Id, it.partner2Id, date(it.marriageYear, it.marriageMonth, it.marriageDay)) }
        for (p in graph.people) {
            val f = graph.father(p.id)?.id
            val m = graph.mother(p.id)?.id
            if (f != null || m != null) familyFor(f, m).children += p.id
        }

        line(0, "HEAD")
        line(1, "SOUR", "VANSHAVALI")
        line(2, "NAME", "Vanshavali")
        line(1, "GEDC")
        line(2, "VERS", "5.5.1")
        line(2, "FORM", "LINEAGE-LINKED")
        line(1, "CHAR", "UTF-8")

        for (p in graph.people) {
            val hidden = privatizeLiving && p.isLiving
            line(0, "@I${p.id}@", "INDI")
            if (hidden) {
                line(1, "NAME", "Living /${clean(p.surname)}/")
            } else {
                line(1, "NAME", "${clean(p.givenName)} /${clean(p.surname)}/")
                if (p.givenName.isNotBlank()) line(2, "GIVN", clean(p.givenName))
            }
            if (p.surname.isNotBlank()) line(2, "SURN", clean(p.surname))
            line(1, "SEX", when (p.gender) { Gender.MALE -> "M"; Gender.FEMALE -> "F"; Gender.UNKNOWN -> "U" })
            if (!hidden) date(p.birthYear, p.birthMonth, p.birthDay)?.let { line(1, "BIRT"); line(2, "DATE", it) }
            if (!p.isLiving) {
                val died = date(p.deathYear, p.deathMonth, p.deathDay)
                if (died != null) { line(1, "DEAT"); line(2, "DATE", died) } else line(1, "DEAT", "Y")
                p.deathTithi?.let { line(1, "_TITHI", it.encode()) }
            }
            p.gotra?.takeIf { it.isNotBlank() }?.let { line(1, "_GOTRA", clean(it)) }
            if (!hidden) {
                p.kuldevta?.takeIf { it.isNotBlank() }?.let { line(1, "_KULDEVTA", clean(it)) }
                p.nativePlace?.takeIf { it.isNotBlank() }?.let { line(1, "RESI"); line(2, "PLAC", clean(it)); line(2, "NOTE", "Native place") }
                p.notes?.takeIf { it.isNotBlank() }?.let { text(1, "NOTE", it) }
            }
            families.filter { p.id in it.children }.forEach { line(1, "FAMC", "@F${it.id}@") }
            families.filter { it.husband == p.id || it.wife == p.id }.forEach { line(1, "FAMS", "@F${it.id}@") }
        }
        for (f in families) {
            line(0, "@F${f.id}@", "FAM")
            f.husband?.let { line(1, "HUSB", "@I$it@") }
            f.wife?.let { line(1, "WIFE", "@I$it@") }
            f.children.forEach { line(1, "CHIL", "@I$it@") }
            if (f.date != null) { line(1, "MARR"); line(2, "DATE", f.date) }
        }
        line(0, "TRLR")
        return out.toString()
    }

    /** Puts the man first when genders are known, so HUSB/WIFE are filled correctly. */
    private fun orderCouple(a: Person?, b: Person?): Pair<Long?, Long?> = when {
        a?.gender == Gender.FEMALE || b?.gender == Gender.MALE -> b?.id to a?.id
        else -> a?.id to b?.id
    }

    /** GEDCOM lines cannot contain line breaks, and '@' must be doubled. */
    private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    /** GEDCOM date: "12 SEP 1985", "SEP 1985", "1985" or "12 SEP" (year unknown). */
    private fun date(year: Int?, month: Int?, day: Int?): String? {
        val m = month?.takeIf { it in 1..12 }?.let { MONTHS[it - 1] }
        return listOfNotNull(day?.takeIf { m != null }?.toString(), m, year?.toString()).joinToString(" ").ifEmpty { null }
    }

    private fun clean(s: String) = s.replace("\n", " ").replace("@", "@@").trim()
}
