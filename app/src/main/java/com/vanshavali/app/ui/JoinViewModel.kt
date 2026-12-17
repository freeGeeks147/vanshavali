package com.vanshavali.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.JoinLink
import com.vanshavali.app.cloud.JoinLinks
import com.vanshavali.app.cloud.JoinRequest
import com.vanshavali.app.cloud.JoinResult
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What the QR screen shows. */
sealed interface QrState {
    data object Loading : QrState
    /**
     * [link] is in the QR code: scanned face to face before [expiresAt], it lets the relative
     * straight in. [shareLink] is for WhatsApp: whoever opens it can only ask to join.
     */
    data class Ready(
        val link: String,
        val shareLink: String?,
        val expiresAt: Long?,
        val example: Boolean = false,
    ) : QrState
    /** Can't make a QR code yet; [message] says why. */
    data class NotReady(val message: Int, val needsMobileSignIn: Boolean = false) : QrState
}

/** Steps of joining a relative's family by their QR code or link. */
sealed interface JoinState {
    data object Idle : JoinState
    data object Working : JoinState
    /**
     * "Who is Suresh to you?". With [asking], the user is not let in yet: their answer is sent as
     * a request, which someone in the family accepts.
     */
    data class Choose(
        val qrPerson: Person,
        val familyName: String,
        val needMyName: Boolean,
        val asking: Boolean = false,
    ) : JoinState
    /** The request was sent; someone in [personName]'s family has to accept it. */
    data class Requested(val personName: String) : JoinState
    data class Done(val familyName: String) : JoinState
    data class Failed(val message: Int, val needsMobileSignIn: Boolean = false) : JoinState
}

class JoinViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val cloud = vanshavali.cloud
    private val joiner = Joiner(vanshavali)

    // ---- Showing a QR code ----

    val qr = MutableStateFlow<QrState>(QrState.Loading)

    /** Makes a fresh QR code for [person] (each one works for 10 minutes). */
    fun loadQr(person: Person) {
        qr.value = QrState.Loading
        viewModelScope.launch {
            if (vanshavali.exampleMode.value) {
                qr.value = QrState.Ready(JoinLinks.example(EXAMPLE_CODE, person.id), null, null, example = true)
                return@launch
            }
            if (!cloud.isAvailable) { qr.value = QrState.NotReady(R.string.sharing_not_set_up); return@launch }
            if (!cloud.ensureSignedIn()) {
                qr.value = if (!cloud.quickSignInWorks.value) QrState.NotReady(R.string.qr_needs_sign_in, needsMobileSignIn = true)
                else QrState.NotReady(R.string.err_offline)
                return@launch
            }
            val familyId = cloud.activeFamilyId.value
            if (familyId == null) { qr.value = QrState.NotReady(R.string.qr_preparing); return@launch }
            if (cloud.activeRole.value?.canEdit == false) { qr.value = QrState.NotReady(R.string.qr_viewer); return@launch }
            qr.value = try {
                val code = cloud.createQrCode(familyId)
                QrState.Ready(
                    link = JoinLinks.build(familyId, person.id, person.displayName, person.gender, code.code),
                    shareLink = JoinLinks.build(familyId, person.id, person.displayName, person.gender),
                    expiresAt = code.expiresAt,
                )
            } catch (e: Exception) {
                QrState.NotReady(R.string.err_offline)
            }
        }
    }

    // ---- Joining by a scanned QR code, or asking to join by a link ----

    val join = MutableStateFlow<JoinState>(JoinState.Idle)

    private var pendingFamilyId: String? = null
    private var pendingFamily: FamilyGraph = FamilyGraph.EMPTY
    private var pendingQrPerson: Person? = null
    private var pendingName: String = ""
    private var asking = false

    fun reset() { join.value = JoinState.Idle }

    /** Reads a scanned (or pasted) link: joins straight away with a fresh QR code, else asks to join. */
    fun start(text: String?, myId: Long?) {
        val link = JoinLinks.parse(text) ?: run { join.value = JoinState.Failed(R.string.err_not_family_qr); return }
        if (link.code == EXAMPLE_CODE) { join.value = JoinState.Failed(R.string.err_example_qr); return }
        join.value = JoinState.Working
        viewModelScope.launch {
            try {
                if (!cloud.isAvailable) { join.value = JoinState.Failed(R.string.sharing_not_set_up); return@launch }
                if (!cloud.ensureSignedIn()) {
                    join.value = if (!cloud.quickSignInWorks.value) JoinState.Failed(R.string.join_needs_sign_in, needsMobileSignIn = true)
                    else JoinState.Failed(R.string.err_offline)
                    return@launch
                }
                // 1. A QR code shown face to face, still fresh: straight in.
                if (link.code != null) {
                    when (val result = cloud.joinFamily(link.code)) {
                        is JoinResult.Joined -> { openJoined(result.familyId, link, myId); return@launch }
                        JoinResult.NotFound, JoinResult.Expired -> if (link.familyId == null) {
                            join.value = JoinState.Failed(R.string.err_qr_expired)
                            return@launch
                        }
                    }
                }
                val familyId = link.familyId ?: run { join.value = JoinState.Failed(R.string.err_not_family_qr); return@launch }
                // 2. Already in this family.
                if (cloud.isMember(familyId)) { openJoined(familyId, link, myId); return@launch }
                // 3. Anyone else asks, and waits until someone in the family accepts.
                val personId = link.personId ?: run { join.value = JoinState.Failed(R.string.err_not_family_qr); return@launch }
                pendingFamilyId = familyId
                pendingFamily = FamilyGraph.EMPTY
                pendingName = ""
                asking = true
                // Only the name is known from the link: "Suresh Sharma" -> Suresh, Sharma.
                val names = link.personName.orEmpty().trim().split(Regex("\\s+"), limit = 2)
                val qrPerson = Person(id = personId, givenName = names.getOrElse(0) { "" }, surname = names.getOrElse(1) { "" }, gender = link.personGender)
                pendingQrPerson = qrPerson
                join.value = JoinState.Choose(qrPerson, "", needMyName = myPerson(myId) == null, asking = true)
            } catch (e: Exception) {
                join.value = JoinState.Failed(R.string.err_offline)
            }
        }
    }

    private suspend fun myPerson(myId: Long?): Person? {
        if (vanshavali.exampleMode.value || myId == null) return null
        return vanshavali.activeStore.value.snapshot()[myId]
    }

    /** In the family now: ask how the QR person is related. */
    private suspend fun openJoined(familyId: String, link: JoinLink, myId: Long?) {
        val family = cloud.fetchFamily(familyId)
        val name = cloud.familyName(familyId)
        pendingFamilyId = familyId
        pendingFamily = family
        pendingName = name
        asking = false
        val qrPerson = link.personId?.let { family[it] }
        pendingQrPerson = qrPerson
        if (qrPerson == null) {
            joiner.finish(familyId, null, null, announce = false)
            join.value = JoinState.Done(name)
        } else {
            val example = vanshavali.exampleMode.value
            val sameFamily = !example && cloud.activeFamilyId.value == familyId
            val knownMe = !example && myId != null && (!sameFamily || myId in family)
            join.value = JoinState.Choose(qrPerson, name, needMyName = !knownMe)
        }
    }

    /**
     * The user said the QR person is their [relation] (null: "that is me"). In the family already:
     * their own tree comes along now. Asking: the answer goes to the family to accept.
     */
    fun choose(relation: RelationKind?, myId: Long?, myName: String, mySurname: String, myGender: Gender) {
        val familyId = pendingFamilyId ?: return
        val q = pendingQrPerson ?: return
        join.value = JoinState.Working
        viewModelScope.launch {
            try {
                if (asking) {
                    val known = myPerson(myId)
                    cloud.sendRequest(
                        familyId,
                        JoinRequest(
                            uid = cloud.user.value?.uid ?: return@launch,
                            name = known?.givenName ?: myName.trim(),
                            surname = known?.surname ?: mySurname.trim(),
                            gender = known?.gender ?: myGender,
                            relation = relation,
                            personId = q.id,
                            personName = q.displayName,
                        ),
                    )
                    join.value = JoinState.Requested(q.displayName)
                    return@launch
                }
                val meId = joiner.bringMyFamily(
                    familyId, pendingFamily, q.id, relation, myId,
                    Person(givenName = myName.trim(), surname = mySurname.trim(), gender = myGender),
                ) ?: run { join.value = JoinState.Failed(R.string.err_not_family_qr); return@launch }
                val me = if (relation == null) q.displayName else "$myName $mySurname".trim().ifBlank { null }
                    ?: myPerson(myId)?.displayName
                joiner.finish(familyId, meId, me, announce = true)
                join.value = JoinState.Done(pendingName)
            } catch (e: Exception) {
                join.value = JoinState.Failed(R.string.err_offline)
            }
        }
    }

    /** Just open the family, without saying who you are (you can tap "This is me" later). */
    fun justLook() {
        val familyId = pendingFamilyId ?: return
        if (asking) return
        viewModelScope.launch {
            joiner.finish(familyId, null, null, announce = false)
            join.value = JoinState.Done(pendingName)
        }
    }

    companion object {
        /** The example family's QR codes carry this code, which joins nothing. */
        const val EXAMPLE_CODE = "EXAMPXYZ"
    }
}
