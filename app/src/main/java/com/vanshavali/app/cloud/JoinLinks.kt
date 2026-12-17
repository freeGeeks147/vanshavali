package com.vanshavali.app.cloud

import android.net.Uri
import com.vanshavali.core.model.Gender

/**
 * What a family QR code or link holds.
 *
 *  - [code]: a short-lived join code, only in a QR code shown face to face (10 minutes). Without
 *    it, or once it has run out, the link can only be used to *ask* to join.
 *  - [familyId], [personId], [personName], [personGender]: whose QR or link it is, so someone
 *    who may not see the family yet can still say "Suresh Sharma is my father".
 */
data class JoinLink(
    val code: String?,
    val personId: Long?,
    val familyId: String? = null,
    val personName: String? = null,
    val personGender: Gender = Gender.UNKNOWN,
)

object JoinLinks {
    const val BASE = "https://vanshavali-3dc0a.web.app"

    /** A link to [personName]'s place in [familyId]; with [code] it joins straight away (in person). */
    fun build(familyId: String, personId: Long, personName: String, personGender: Gender, code: String? = null): String {
        val g = when (personGender) { Gender.MALE -> "m"; Gender.FEMALE -> "f"; else -> "u" }
        val codePart = if (code != null) "&c=$code" else ""
        return "$BASE/?f=${Uri.encode(familyId)}&p=$personId&g=$g&n=${Uri.encode(personName)}$codePart"
    }

    /** Only for the example family: a link that joins nothing. */
    fun example(code: String, personId: Long): String = "$BASE/?c=$code&p=$personId"

    /** Reads a scanned or pasted link (or a bare 8-letter code). */
    fun parse(text: String?): JoinLink? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val urlText = Regex("""(https?://|vanshavali://)\S+""").find(raw)?.value
        if (urlText != null) {
            val uri = runCatching { Uri.parse(urlText) }.getOrNull() ?: return null
            val code = (uri.getQueryParameter("join") ?: uri.getQueryParameter("c"))
                ?.let(CloudManager::normalizeCode)?.takeIf { it.length == CloudManager.CODE_LENGTH }
            val familyId = uri.getQueryParameter("f")?.takeIf { it.matches(Regex("[A-Za-z0-9]{10,40}")) }
            if (code == null && familyId == null) return null
            val gender = when (uri.getQueryParameter("g")) { "m" -> Gender.MALE; "f" -> Gender.FEMALE; else -> Gender.UNKNOWN }
            return JoinLink(
                code = code,
                personId = uri.getQueryParameter("p")?.toLongOrNull(),
                familyId = familyId,
                personName = uri.getQueryParameter("n")?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                personGender = gender,
            )
        }
        val code = CloudManager.normalizeCode(raw)
        return if (code.length == CloudManager.CODE_LENGTH && raw.length <= 12) JoinLink(code, null) else null
    }
}
