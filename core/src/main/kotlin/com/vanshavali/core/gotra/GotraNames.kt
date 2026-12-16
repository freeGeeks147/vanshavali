package com.vanshavali.core.gotra

/**
 * Gotra names are typed in many spellings ("Kashyap", "Kashyapa", "Kasyap", "कश्यप").
 * [key] reduces a name to a spelling-tolerant comparison key so those match each other.
 */
object GotraNames {

    /** Common gotras for autocomplete: romanised name to Devanagari. Not exhaustive. */
    val COMMON: List<Pair<String, String>> = listOf(
        "Agastya" to "अगस्त्य", "Angiras" to "अंगिरस", "Atri" to "अत्रि",
        "Bharadwaj" to "भारद्वाज", "Bhargav" to "भार्गव", "Bhrigu" to "भृगु",
        "Dhananjay" to "धनंजय", "Garg" to "गर्ग", "Gautam" to "गौतम",
        "Harit" to "हारीत", "Jamadagni" to "जमदग्नि", "Kashyap" to "कश्यप",
        "Katyayan" to "कात्यायन", "Kaundinya" to "कौण्डिन्य", "Kaushik" to "कौशिक",
        "Kutsa" to "कुत्स", "Mudgal" to "मुद्गल", "Parashar" to "पराशर",
        "Sankrit" to "सांकृत", "Shandilya" to "शांडिल्य", "Upamanyu" to "उपमन्यु",
        "Vashishtha" to "वशिष्ठ", "Vatsa" to "वत्स", "Vishwamitra" to "विश्वामित्र",
    )

    private val devanagariToRoman: Map<String, String> = COMMON.associate { (roman, deva) -> deva to roman }

    private const val VOWELS = "aeiou"

    /**
     * Comparison key: Devanagari names are mapped to their romanised form when known, then the
     * romanised spelling is reduced to its first letter plus its consonants, with aspiration
     * (h), doubled letters and the w/v, sh/s variations removed.
     * "Bharadwaj", "Bhardwaj" and "Bharadvaja" all give "brdvj".
     */
    fun key(name: String?): String? {
        val trimmed = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val roman = devanagariToRoman[trimmed] ?: trimmed
        if (roman.any { it in 'ऀ'..'ॿ' }) {
            // Unknown Devanagari name: compare as typed, minus nukta / invisible joiners.
            return roman.filterNot { it == '़' || it == '‌' || it == '‍' || it.isWhitespace() }
        }
        val letters = roman.lowercase().filter { it in 'a'..'z' }
        if (letters.isEmpty()) return null
        val simplified = letters.replace('w', 'v').replace("h", "")
        val skeleton = StringBuilder().append(simplified[0])
        for (c in simplified.drop(1)) if (c !in VOWELS) skeleton.append(c)
        return skeleton.fold(StringBuilder()) { acc, c -> if (acc.isNotEmpty() && acc.last() == c) acc else acc.append(c) }
            .toString()
    }

    fun same(a: String?, b: String?): Boolean {
        val ka = key(a) ?: return false
        return ka == key(b)
    }

    /** Autocomplete suggestions for what the user has typed so far. */
    fun suggest(prefix: String, limit: Int = 6): List<String> {
        val p = prefix.trim().lowercase()
        if (p.isEmpty()) return emptyList()
        return COMMON.filter { (roman, deva) -> roman.lowercase().startsWith(p) || deva.startsWith(prefix.trim()) }
            .map { it.first }
            .filterNot { it.equals(prefix.trim(), ignoreCase = true) }
            .take(limit)
    }
}
