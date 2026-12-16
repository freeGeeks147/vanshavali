package com.vanshavali.core.kinship

import com.vanshavali.core.model.Person

/**
 * Hindi (North-Indian usage) and English names for relationship codes.
 *
 * [chain] is the list of people along the path: chain[0] is the person we start from,
 * chain[i] is the person reached after hop i. Some Hindi terms depend on relative age
 * (Tau vs Chacha, Jeth vs Devar); when birth years are missing both are offered.
 */
object KinshipTerms {

    private fun t(roman: String, devanagari: String) = KinTerm(roman, devanagari)

    /** true if [a] is older than [b], false if younger, null if unknown or same year. */
    internal fun elder(a: Person, b: Person): Boolean? {
        val ya = a.birthYear ?: return null
        val yb = b.birthYear ?: return null
        return if (ya == yb) null else ya < yb
    }

    private fun byAge(elder: Boolean?, older: KinTerm, younger: KinTerm): KinTerm = when (elder) {
        true -> older
        false -> younger
        null -> KinTerm("${younger.roman} / ${older.roman}", "${younger.devanagari} / ${older.devanagari}")
    }

    private val FIXED: Map<String, KinTerm> = mapOf(
        "F" to t("Pita", "पिता"), "M" to t("Mata", "माता"),
        "S" to t("Beta", "बेटा"), "D" to t("Beti", "बेटी"),
        "H" to t("Pati", "पति"), "W" to t("Patni", "पत्नी"),

        "FF" to t("Dada", "दादा"), "FM" to t("Dadi", "दादी"),
        "MF" to t("Nana", "नाना"), "MM" to t("Nani", "नानी"),
        "FFF" to t("Pardada", "परदादा"), "FFM" to t("Pardadi", "परदादी"),
        "MFF" to t("Parnana", "परनाना"), "MFM" to t("Parnani", "परनानी"),

        "SS" to t("Pota", "पोता"), "SD" to t("Poti", "पोती"),
        "DS" to t("Nati (Navasa)", "नाती"), "DD" to t("Natin (Navasi)", "नातिन"),
        "SSS" to t("Parpota", "परपोता"), "SSD" to t("Parpoti", "परपोती"),

        "FZ" to t("Bua", "बुआ"), "FZH" to t("Phupha", "फूफा"),
        "MB" to t("Mama", "मामा"), "MBW" to t("Mami", "मामी"),
        "MZ" to t("Mausi", "मौसी"), "MZH" to t("Mausa", "मौसा"),

        "BS" to t("Bhatija", "भतीजा"), "BD" to t("Bhatiji", "भतीजी"),
        "ZS" to t("Bhanja", "भांजा"), "ZD" to t("Bhanji", "भांजी"),
        "HBS" to t("Bhatija", "भतीजा"), "HBD" to t("Bhatiji", "भतीजी"),
        "HZS" to t("Bhanja", "भांजा"), "HZD" to t("Bhanji", "भांजी"),

        "FBS" to t("Chachera Bhai", "चचेरा भाई"), "FBD" to t("Chacheri Behen", "चचेरी बहन"),
        "FZS" to t("Phuphera Bhai", "फुफेरा भाई"), "FZD" to t("Phupheri Behen", "फुफेरी बहन"),
        "MBS" to t("Mamera Bhai", "ममेरा भाई"), "MBD" to t("Mameri Behen", "ममेरी बहन"),
        "MZS" to t("Mausera Bhai", "मौसेरा भाई"), "MZD" to t("Mauseri Behen", "मौसेरी बहन"),

        "HF" to t("Sasur", "ससुर"), "WF" to t("Sasur", "ससुर"),
        "HM" to t("Saas", "सास"), "WM" to t("Saas", "सास"),
        "SW" to t("Bahu", "बहू"), "DH" to t("Damad", "दामाद"),
        "BW" to t("Bhabhi", "भाभी"),
        "HZ" to t("Nanad", "ननद"), "HZH" to t("Nandoi", "ननदोई"),
        "WB" to t("Sala", "साला"), "WBW" to t("Salhaj", "सलहज"),
        "WZ" to t("Sali", "साली"), "WZH" to t("Sadhu (Saadu)", "साढ़ू"),

        "SWF" to t("Samdhi", "समधी"), "DHF" to t("Samdhi", "समधी"),
        "SWM" to t("Samdhan", "समधन"), "DHM" to t("Samdhan", "समधन"),

        "FW" to t("Sauteli Maa", "सौतेली माँ"), "MH" to t("Sautele Pita", "सौतेले पिता"),
    )

    fun hindi(code: String, chain: List<Person>): KinTerm? = when (code) {
        "B" -> when (elder(chain[1], chain[0])) {
            true -> t("Bada Bhai (Bhaiya)", "बड़ा भाई")
            false -> t("Chhota Bhai", "छोटा भाई")
            null -> t("Bhai", "भाई")
        }
        "Z" -> when (elder(chain[1], chain[0])) {
            true -> t("Badi Behen (Didi)", "बड़ी बहन")
            false -> t("Chhoti Behen", "छोटी बहन")
            null -> t("Behen", "बहन")
        }
        // Father's elder brother is Tau, younger is Chacha; their wives Tai / Chachi.
        "FB" -> byAge(elder(chain[2], chain[1]), t("Tau (Taya)", "ताऊ"), t("Chacha", "चाचा"))
        "FBW" -> byAge(elder(chain[2], chain[1]), t("Tai", "ताई"), t("Chachi", "चाची"))
        // Husband's elder brother is Jeth, younger is Devar; their wives Jethani / Devrani.
        "HB" -> byAge(elder(chain[2], chain[1]), t("Jeth", "जेठ"), t("Devar", "देवर"))
        "HBW" -> byAge(elder(chain[2], chain[1]), t("Jethani", "जेठानी"), t("Devrani", "देवरानी"))
        // Elder sister's husband is Jija, younger sister's husband is Behnoi.
        "ZH" -> byAge(elder(chain[1], chain[0]), t("Jija", "जीजा"), t("Behnoi", "बहनोई"))
        else -> FIXED[code]
    }

    private val ENGLISH_FIXED: Map<String, String> = mapOf(
        "F" to "father", "M" to "mother", "P" to "parent",
        "S" to "son", "D" to "daughter", "C" to "child",
        "H" to "husband", "W" to "wife", "E" to "spouse",
        "FW" to "step-mother (father's wife)", "MH" to "step-father (mother's husband)",
        "HF" to "father-in-law", "WF" to "father-in-law", "EF" to "father-in-law",
        "HM" to "mother-in-law", "WM" to "mother-in-law", "EM" to "mother-in-law",
        "HB" to "brother-in-law", "WB" to "brother-in-law", "ZH" to "brother-in-law",
        "HZ" to "sister-in-law", "WZ" to "sister-in-law", "BW" to "sister-in-law",
        "SW" to "daughter-in-law", "DH" to "son-in-law",
        "SWF" to "son's father-in-law", "DHF" to "daughter's father-in-law",
        "SWM" to "son's mother-in-law", "DHM" to "daughter's mother-in-law",
    )

    fun english(code: String, chain: List<Person>): String? {
        ENGLISH_FIXED[code]?.let { return it }
        if (code.length == 1 && code[0] in "BZG") {
            val base = mapOf('B' to "brother", 'Z' to "sister", 'G' to "sibling").getValue(code[0])
            return when (elder(chain[1], chain[0])) {
                true -> "elder $base"
                false -> "younger $base"
                null -> base
            }
        }
        // Straight up the tree: grandfather, great-grandmother, ...
        if (code.length >= 2 && code.all { it in "FMP" }) {
            val last = mapOf('F' to "father", 'M' to "mother", 'P' to "parent").getValue(code.last())
            val side = when (code[0]) { 'F' -> "paternal "; 'M' -> "maternal "; else -> "" }
            return side + "great-".repeat(code.length - 2) + "grand" + last
        }
        // Straight down: grandson, great-granddaughter, ...
        if (code.length >= 2 && code.all { it in "SDC" }) {
            val last = mapOf('S' to "son", 'D' to "daughter", 'C' to "child").getValue(code.last())
            return "great-".repeat(code.length - 2) + "grand" + last
        }
        if (code.length == 2 && code[0] in "FMP" && code[1] in "BZG") {
            return mapOf('B' to "uncle", 'Z' to "aunt", 'G' to "uncle / aunt").getValue(code[1])
        }
        if (code.length == 3 && code[0] in "FMP" && code[1] in "BZG" && code[2] in "HWE") {
            return mapOf('H' to "uncle", 'W' to "aunt", 'E' to "uncle / aunt").getValue(code[2])
        }
        if (code.length == 3 && code[0] in "FMP" && code[1] in "BZG" && code[2] in "SDC") {
            return "first cousin"
        }
        val nephewNiece = Regex("^[HWE]?[BZG][SDC]$")
        if (nephewNiece.matches(code)) {
            return mapOf('S' to "nephew", 'D' to "niece", 'C' to "nephew / niece").getValue(code.last())
        }
        return null
    }
}
