package com.vanshavali.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.cloud.JoinLinks
import com.vanshavali.app.cloud.JoinResult
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.join.JoinPlanner
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What the QR screen shows. */
sealed interface QrState {
    data object Loading : QrState
    data class Ready(val link: String, val code: String, val example: Boolean = false) : QrState
    /** Can't make a QR code yet; [message] says why. */
    data class NotReady(val message: Int, val needsMobileSignIn: Boolean = false) : QrState
}

/** Steps of joining a relative's family by their QR code. */
sealed interface JoinState {
    data object Idle : JoinState
    data object Working : JoinState
    data class Choose(val qrPerson: Person, val familyName: String, val needMyName: Boolean) : JoinState
    data class Done(val familyName: String) : JoinState
    data class Failed(val message: Int, val needsMobileSignIn: Boolean = false) : JoinState
}

class JoinViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val cloud = vanshavali.cloud

    // ---- Showing a QR code ----

    val qr = MutableStateFlow<QrState>(QrState.Loading)

    fun loadQr(personId: Long) {
        qr.value = QrState.Loading
        viewModelScope.launch {
            if (vanshavali.exampleMode.value) {
                qr.value = QrState.Ready(JoinLinks.build(EXAMPLE_CODE, personId), EXAMPLE_CODE, example = true)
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
            qr.value = try {
                val code = cloud.joinCode(familyId)
                if (code == null) QrState.NotReady(R.string.qr_ask_owner) else QrState.Ready(JoinLinks.build(code, personId), code)
            } catch (e: Exception) {
                QrState.NotReady(R.string.err_offline)
            }
        }
    }

    // ---- Joining by a scanned QR code ----

    val join = MutableStateFlow<JoinState>(JoinState.Idle)

    private var pendingFamilyId: String? = null
    private var pendingFamily: FamilyGraph = FamilyGraph.EMPTY
    private var pendingQrPerson: Long? = null
    private var pendingName: String = ""

    fun reset() { join.value = JoinState.Idle }

    /** Reads a scanned (or pasted) link, joins that family, then asks how the QR person is related. */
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
                val familyId = when (val result = cloud.joinFamily(link.code)) {
                    is JoinResult.Joined -> result.familyId
                    JoinResult.NotFound -> { join.value = JoinState.Failed(R.string.err_invite_not_found); return@launch }
                    JoinResult.Expired -> { join.value = JoinState.Failed(R.string.err_invite_expired); return@launch }
                }
                val family = cloud.fetchFamily(familyId)
                val name = cloud.familyName(familyId)
                pendingFamilyId = familyId
                pendingFamily = family
                pendingName = name
                val qrPerson = link.personId?.let { family[it] }
                pendingQrPerson = qrPerson?.id
                if (qrPerson == null) {
                    finish(familyId, null, name, null)
                } else {
                    val example = vanshavali.exampleMode.value
                    val sameFamily = !example && cloud.activeFamilyId.value == familyId
                    val knownMe = !example && myId != null && (!sameFamily || myId in family)
                    join.value = JoinState.Choose(qrPerson, name, needMyName = !knownMe)
                }
            } catch (e: Exception) {
                join.value = JoinState.Failed(R.string.err_offline)
            }
        }
    }

    /**
     * The user said the QR person is their [relation] (null: "that is me"). Their own tree comes
     * along and is joined at that point.
     */
    fun choose(relation: RelationKind?, myId: Long?, myName: String, mySurname: String, myGender: Gender) {
        val familyId = pendingFamilyId ?: return
        val q = pendingQrPerson ?: return
        val uid = cloud.user.value?.uid ?: return
        join.value = JoinState.Working
        viewModelScope.launch {
            try {
                val example = vanshavali.exampleMode.value
                val sameFamily = !example && cloud.activeFamilyId.value == familyId
                val mine = when {
                    sameFamily -> pendingFamily
                    example -> FamilyGraph.EMPTY
                    else -> vanshavali.activeStore.value.snapshot()
                }
                val me = myId.takeIf { !example }?.takeIf { it in mine }
                val plan = JoinPlanner.plan(
                    family = pendingFamily,
                    qrPersonId = q,
                    relation = relation,
                    mine = mine,
                    myId = me,
                    newMe = Person(givenName = myName.trim(), surname = mySurname.trim(), gender = myGender),
                    sameFamily = sameFamily,
                    placeholderFatherName = getApplication<Application>().getString(R.string.placeholder_father, pendingFamily[q]?.givenName ?: ""),
                ) ?: run { join.value = JoinState.Failed(R.string.err_not_family_qr); return@launch }
                FirestoreFamilyStore(familyId, uid, viewModelScope, onError = { vanshavali.cloudErrors.tryEmit(it) }, myPhone = cloud.myPhone)
                    .apply(plan.changes)
                finish(familyId, plan.meId, pendingName, if (relation == null) pendingFamily[q]?.displayName else "$myName $mySurname".trim().ifBlank { null })
            } catch (e: Exception) {
                join.value = JoinState.Failed(R.string.err_offline)
            }
        }
    }

    /** Just open the family, without saying who you are (you can tap "This is me" later). */
    fun justLook() {
        val familyId = pendingFamilyId ?: return
        viewModelScope.launch { finish(familyId, null, pendingName, null) }
    }

    private suspend fun finish(familyId: String, meId: Long?, familyName: String, myName: String?) {
        if (meId != null) {
            runCatching { cloud.setMyPersonId(familyId, meId) }
            vanshavali.settings.edit().putLong(VanshavaliApp.KEY_ME, meId).apply()
            if (cloud.profile.value?.name.isNullOrBlank() && myName != null) runCatching { cloud.saveName(myName) }
        }
        vanshavali.setExampleMode(false)
        cloud.selectFamily(familyId)
        join.value = JoinState.Done(familyName)
    }

    companion object {
        /** The example family's QR codes carry this code, which joins nothing. */
        const val EXAMPLE_CODE = "EXAMPXYZ"
    }
}
