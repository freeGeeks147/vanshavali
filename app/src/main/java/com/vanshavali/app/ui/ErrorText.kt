package com.vanshavali.app.ui

import android.content.Context
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.vanshavali.app.R

/**
 * A short, plain reason for an error, to show to the user. Never the server's own message: that
 * can name database paths or settings, which are of no use to the user and only help an attacker.
 */
object ErrorText {
    fun of(context: Context, e: Throwable): String = context.getString(
        when {
            e is FirebaseNetworkException || e is java.io.IOException -> R.string.err_reason_offline
            e is FirebaseTooManyRequestsException -> R.string.err_too_many
            e is FirebaseFirestoreException -> when (e.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> R.string.err_reason_offline
                FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED -> R.string.err_permission
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> R.string.err_too_many
                else -> R.string.err_reason_other
            }
            e is FirebaseException -> R.string.err_reason_other
            else -> R.string.err_reason_other
        },
    )
}
