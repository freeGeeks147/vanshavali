package com.vanshavali.app.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.cloud.JoinResult
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.cloud.Role
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.io.FamilyBackup
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PhoneStep {
    data object EnterPhone : PhoneStep
    data object Sending : PhoneStep
    data class EnterCode(val verificationId: String, val phone: String) : PhoneStep
    data object Verifying : PhoneStep
}

@OptIn(ExperimentalCoroutinesApi::class)
class SharingViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    val cloud = vanshavali.cloud

    val step = MutableStateFlow<PhoneStep>(PhoneStep.EnterPhone)
    val busy = MutableStateFlow(false)
    val lastInvite = MutableStateFlow<Pair<String, Role>?>(null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val members: StateFlow<List<Member>> = cloud.activeFamilyId
        .flatMapLatest { id -> if (id == null || !cloud.isAvailable) flowOf(emptyList()) else cloud.members(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many people are in the tree kept only on this phone. */
    val phoneTreeSize: StateFlow<Int> = vanshavali.phoneStore.graph.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private fun text(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)
    private fun say(id: Int, vararg args: Any) { _messages.tryEmit(text(id, *args)) }

    /** Runs a cloud action with a busy indicator; failures become a message. */
    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            try {
                block()
            } catch (e: Exception) {
                say(R.string.err_cloud, e.message ?: e.javaClass.simpleName)
            } finally {
                busy.value = false
            }
        }
    }

    // ---- Sign-in ----

    /** "98765 43210" -> "+919876543210"; numbers already starting with + are kept as they are. */
    fun normalizePhone(input: String): String {
        val digits = input.filter { it.isDigit() }
        return when {
            input.trim().startsWith("+") -> "+$digits"
            digits.length == 10 -> "+91$digits"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            digits.length == 11 && digits.startsWith("0") -> "+91${digits.drop(1)}"
            else -> "+$digits"
        }
    }

    fun sendCode(activity: Activity, input: String) {
        val phone = normalizePhone(input)
        if (phone.length < 11) { say(R.string.err_phone); return }
        step.value = PhoneStep.Sending
        cloud.startPhoneVerification(activity, phone, object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            // Some phones read the SMS automatically and sign in without typing the code.
            override fun onVerificationCompleted(credential: PhoneAuthCredential) = signIn { cloud.signIn(credential) }

            override fun onVerificationFailed(e: FirebaseException) {
                step.value = PhoneStep.EnterPhone
                reportAuthError(e)
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                step.value = PhoneStep.EnterCode(verificationId, phone)
            }
        })
    }

    fun verify(code: String) {
        val current = step.value as? PhoneStep.EnterCode ?: return
        signIn { cloud.signInWithCode(current.verificationId, code.filter { it.isDigit() }) }
    }

    private fun signIn(block: suspend () -> Unit) {
        val previous = step.value
        step.value = PhoneStep.Verifying
        viewModelScope.launch {
            try {
                block()
                step.value = PhoneStep.EnterPhone
            } catch (e: Exception) {
                step.value = if (previous is PhoneStep.EnterCode) previous else PhoneStep.EnterPhone
                reportAuthError(e)
            }
        }
    }

    private fun reportAuthError(e: Exception) = when (e) {
        is FirebaseAuthInvalidCredentialsException -> say(R.string.err_bad_code)
        is FirebaseTooManyRequestsException -> say(R.string.err_too_many)
        else -> say(R.string.err_cloud, e.message ?: e.javaClass.simpleName)
    }

    fun changeNumber() { step.value = PhoneStep.EnterPhone }

    fun signOut() = cloud.signOut()

    fun saveName(name: String) = run { cloud.saveName(name) }

    // ---- Families ----

    fun select(familyId: String?) = cloud.selectFamily(familyId)

    fun createFamily(name: String, copyPhoneTree: Boolean) = run {
        val familyId = cloud.createFamily(name)
        if (copyPhoneTree) copyPhoneTreeInto(familyId, FamilyGraph.EMPTY, name)
        cloud.selectFamily(familyId)
        say(R.string.msg_family_created, name)
    }

    fun join(code: String) = run {
        when (val result = cloud.joinFamily(code)) {
            is JoinResult.Joined -> { cloud.selectFamily(result.familyId); say(R.string.msg_joined) }
            JoinResult.NotFound -> say(R.string.err_invite_not_found)
            JoinResult.Expired -> say(R.string.err_invite_expired)
        }
    }

    /** Adds everyone from this phone's own tree to the shared family, with new ids. */
    fun copyPhoneTreeIntoActiveFamily() = run {
        val familyId = cloud.activeFamilyId.value ?: return@run
        copyPhoneTreeInto(familyId, vanshavali.activeStore.value.snapshot(), cloud.activeFamilyName.value)
        say(R.string.msg_copied)
    }

    private suspend fun copyPhoneTreeInto(familyId: String, current: FamilyGraph, familyName: String?) {
        val uid = cloud.user.value?.uid ?: return
        val phone = vanshavali.phoneStore.snapshot()
        if (phone.isEmpty()) return
        val changes = FamilyEditor(current).importBackup(FamilyBackup(persons = phone.people, marriages = phone.marriages), replaceExisting = false)
        FirestoreFamilyStore(
            familyId, uid, viewModelScope,
            onError = { vanshavali.cloudErrors.tryEmit(it) },
            myPhone = cloud.myPhone,
            familyName = { familyName },
        ).apply(changes)
    }

    fun invite(role: Role) = run {
        val familyId = cloud.activeFamilyId.value ?: return@run
        lastInvite.value = cloud.createInvite(familyId, role) to role
    }

    fun setRole(member: Member, role: Role) = run {
        cloud.setRole(cloud.activeFamilyId.value ?: return@run, member.uid, role)
    }

    fun remove(member: Member) = run {
        cloud.removeMember(cloud.activeFamilyId.value ?: return@run, member.uid)
    }

    fun leave() = run {
        cloud.leaveFamily(cloud.activeFamilyId.value ?: return@run)
        say(R.string.msg_left)
    }
}
