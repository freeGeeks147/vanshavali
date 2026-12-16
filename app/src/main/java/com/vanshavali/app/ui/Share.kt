package com.vanshavali.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Where relatives download the app (the install page also explains how to install). */
const val INSTALL_URL = "https://vanshavali-3dc0a.web.app"

object Phones {
    /** "98765 43210" -> "+919876543210"; numbers already starting with + keep their country code. */
    fun normalize(input: String): String? {
        val digits = input.filter { it.isDigit() }
        val result = when {
            input.trim().startsWith("+") -> "+$digits"
            digits.length == 10 -> "+91$digits"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            digits.length == 11 && digits.startsWith("0") -> "+91${digits.drop(1)}"
            else -> return null
        }
        return result.takeIf { it.length in 11..16 }
    }

    /** "+919876543210" -> "+91 98765 43210" */
    fun pretty(phone: String): String =
        if (phone.startsWith("+91") && phone.length == 13) "+91 ${phone.substring(3, 8)} ${phone.substring(8)}" else phone
}

object Share {
    /** Opens a WhatsApp chat with [phone] (or lets the user pick a chat), with [text] typed in. */
    fun whatsApp(context: Context, phone: String?, text: String) {
        if (phone != null) {
            val uri = Uri.parse("https://wa.me/${phone.filter { it.isDigit() }}?text=${Uri.encode(text)}")
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                return
            } catch (_: ActivityNotFoundException) { /* fall through to the share sheet */ }
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        try {
            context.startActivity(Intent(send).setPackage("com.whatsapp"))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent.createChooser(send, null))
        }
    }

    fun call(context: Context, phone: String) {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
    }
}
