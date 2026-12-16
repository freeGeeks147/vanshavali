package com.vanshavali.app.cloud

import android.net.Uri

/** What a family QR code holds: the family's join code and whose QR it is. */
data class JoinLink(val code: String, val personId: Long?)

object JoinLinks {
    const val BASE = "https://vanshavali-3dc0a.web.app"

    fun build(code: String, personId: Long): String = "$BASE/?join=$code&p=$personId"

    /** Reads a scanned or pasted link (or a bare 8-letter code). */
    fun parse(text: String?): JoinLink? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val urlText = Regex("""(https?://|vanshavali://)\S+""").find(raw)?.value
        if (urlText != null) {
            val uri = runCatching { Uri.parse(urlText) }.getOrNull() ?: return null
            val code = (uri.getQueryParameter("join") ?: uri.getQueryParameter("c"))
                ?.let(CloudManager::normalizeCode)?.takeIf { it.length == CloudManager.CODE_LENGTH } ?: return null
            return JoinLink(code, uri.getQueryParameter("p")?.toLongOrNull())
        }
        val code = CloudManager.normalizeCode(raw)
        return if (code.length == CloudManager.CODE_LENGTH && raw.length <= 12) JoinLink(code, null) else null
    }
}
