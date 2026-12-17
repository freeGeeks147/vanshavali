package com.vanshavali.app.cloud

import android.app.Activity
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import android.content.SharedPreferences
import com.vanshavali.app.data.RoomFamilyStore
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.model.Gender
import com.vanshavali.core.io.FamilyBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date
import java.util.concurrent.TimeUnit

enum class Role {
    OWNER, EDITOR, VIEWER;

    val key: String get() = name.lowercase()
    val canEdit: Boolean get() = this != VIEWER

    companion object {
        fun from(key: String?): Role? = entries.firstOrNull { it.key == key }
    }
}

data class FamilySummary(val id: String, val name: String, val role: Role)
/** [how]: "qr" (scanned a QR code in person), "request" (asked and was accepted), or null. */
data class Member(
    val uid: String,
    val name: String,
    val role: Role,
    val personId: Long? = null,
    val how: String? = null,
    val addedByName: String? = null,
)

/**
 * Someone asking to join a family. They say who [personId] is to them: [relation] is what that
 * person is to the one asking (FATHER: "Suresh is my father"); null means "I am Suresh".
 */
data class JoinRequest(
    val uid: String,
    val name: String,
    val surname: String,
    val gender: Gender,
    val relation: RelationKind?,
    val personId: Long,
    val personName: String,
    val status: String = STATUS_PENDING,
    val decidedByName: String? = null,
) {
    val displayName: String get() = listOf(name, surname).filter { it.isNotBlank() }.joinToString(" ")

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_DECLINED = "declined"
        const val ME = "ME"
    }
}

/** A join code shown in a QR code: it works until [expiresAt] (milliseconds). */
data class QrCode(val code: String, val expiresAt: Long)
data class Profile(val name: String?, val familyIds: List<String>)

sealed interface JoinResult {
    data class Joined(val familyId: String) : JoinResult
    data object NotFound : JoinResult
    data object Expired : JoinResult
}

/**
 * Sign-in, family spaces, members and invites. Firestore layout (see firestore.rules):
 *
 *  users/{uid}                          name, familyIds
 *  families/{familyId}                  name, ownerUid, createdAt
 *  families/{familyId}/members/{uid}    role (owner | editor | viewer), name, invite, joinedAt,
 *                                       personId (who they are in the tree), how (qr | request),
 *                                       addedBy, addedByName
 *  families/{familyId}/requests/{uid}   someone asking to join: name, surname, gender, relation,
 *                                       personId, personName, status (pending | accepted | declined)
 *  families/{familyId}/feed/{postId}    family news (see FirestoreFeedStore)
 *  families/{familyId}/persons/{id}     one family member of the tree
 *  families/{familyId}/marriages/{id}
 *  invites/{code}                       familyId, role, createdBy, createdAt, expiresAt: a QR code
 *                                       shown face to face, which works for 10 minutes only
 *  phoneInvites/{phone}_{familyId}      familyId, familyName, personId, personName, role, invitedBy:
 *                                       written when an editor adds someone's mobile number; that
 *                                       person joins automatically when they sign in with it
 *
 * When the app was built without Firebase's config file, [isAvailable] is false and nothing
 * here touches Firebase.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudManager(context: Context, scope: CoroutineScope, enabled: Boolean = true) {

    val isAvailable: Boolean = enabled && FirebaseApp.getApps(context).isNotEmpty()

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val prefs = context.getSharedPreferences("cloud", Context.MODE_PRIVATE)

    val user: StateFlow<FirebaseUser?> =
        if (!isAvailable) MutableStateFlow(null)
        else callbackFlow {
            val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser)

    private val selectedFamily = MutableStateFlow(prefs.getString(KEY_ACTIVE, null))

    /** The cloud family shown in the app, or null for the tree kept only on this phone. */
    val activeFamilyId: StateFlow<String?> = combine(user, selectedFamily) { u, f -> if (u == null) null else f }
        .stateIn(scope, SharingStarted.Eagerly, if (user.value == null) null else selectedFamily.value)

    fun selectFamily(familyId: String?) {
        prefs.edit().putString(KEY_ACTIVE, familyId).apply()
        selectedFamily.value = familyId
    }

    val profile: StateFlow<Profile?> = user.flatMapLatest { u ->
        if (u == null) flowOf(null)
        else documentFlow(db.collection("users").document(u.uid)).map { doc ->
            Profile(
                name = doc?.getString("name"),
                familyIds = (doc?.get("familyIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Families this user belongs to. Families they were removed from are left out. */
    val families: StateFlow<List<FamilySummary>> = combine(user, profile) { u, p -> u?.uid to p?.familyIds.orEmpty() }
        .distinctUntilChanged()
        .mapLatest { (uid, ids) ->
            if (uid == null) return@mapLatest emptyList()
            ids.mapNotNull { id ->
                runCatching {
                    val family = db.collection("families").document(id).get().await()
                    val member = family.reference.collection("members").document(uid).get().await()
                    val role = Role.from(member.getString("role"))
                    if (!family.exists() || role == null) null
                    else FamilySummary(id, family.getString("name").orEmpty(), role)
                }.getOrNull()
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** This user's membership of the active family (null while unknown or when not a member). */
    val activeMember: StateFlow<Member?> = combine(user, activeFamilyId) { u, f -> u?.uid to f }
        .distinctUntilChanged()
        .flatMapLatest { (uid, fid) ->
            if (uid == null || fid == null) flowOf(null)
            else documentFlow(db.collection("families").document(fid).collection("members").document(uid))
                .map { it?.toMember() }
        }.stateIn(scope, SharingStarted.Eagerly, null)

    /** This user's role in the active family (null while unknown or when not a member). */
    val activeRole: StateFlow<Role?> = activeMember.map { it?.role }.stateIn(scope, SharingStarted.Eagerly, null)

    /** The signed-in mobile number, e.g. "+919876543210". */
    val myPhone: String? get() = if (!isAvailable) null else auth.currentUser?.phoneNumber

    /** Families joined automatically at the last sign-in (for a welcome message). */
    val autoJoined = MutableStateFlow<List<String>>(emptyList())

    init {
        if (isAvailable) {
            // Whenever someone signs in, join the families whose tree has their mobile number.
            scope.launch {
                user.map { it?.uid }.distinctUntilChanged().collect { uid ->
                    if (uid != null) runCatching { acceptPhoneInvites() }
                }
            }
        }
    }

    val activeFamilyName: StateFlow<String?> = combine(activeFamilyId, families) { id, list ->
        list.firstOrNull { it.id == id }?.name
    }.stateIn(scope, SharingStarted.Eagerly, null)

    fun members(familyId: String): Flow<List<Member>> = callbackFlow {
        val registration = db.collection("families").document(familyId).collection("members")
            .orderBy("joinedAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.documents.orEmpty().mapNotNull { it.toMember() })
            }
        awaitClose { registration.remove() }
    }

    // ---- Quiet sign-in and automatic family ----

    /** False once the project has refused sign-in without a mobile number. */
    val quickSignInWorks = MutableStateFlow(true)

    /**
     * Makes sure someone is signed in: without a mobile number (no SMS needed) when nobody is.
     * Returns false when that isn't possible (no internet, or switched off in the project).
     */
    suspend fun ensureSignedIn(): Boolean {
        if (!isAvailable) return false
        if (auth.currentUser != null) return true
        return try {
            auth.signInAnonymously().await()
            quickSignInWorks.value = true
            true
        } catch (e: Exception) {
            if (e.message?.contains("ADMIN_ONLY", ignoreCase = true) == true ||
                e.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
                e.message?.contains("restricted to administrators", ignoreCase = true) == true
            ) quickSignInWorks.value = false
            false
        }
    }

    /**
     * Runs for as long as the app does. Once signed in and the phone's tree has someone in it,
     * that tree becomes a family in the cloud (or the user's existing family is opened), so it
     * can be shared by QR code. The user never has to think about "phone" and "cloud".
     */
    suspend fun keepFamilyInCloud(phoneStore: RoomFamilyStore, settings: SharedPreferences) {
        if (!isAvailable) return
        ensureSignedIn()
        combine(user, activeFamilyId, phoneStore.graph.map { it.size }) { u, f, n -> Triple(u?.uid, f, n) }
            .distinctUntilChanged()
            .collect { (uid, familyId, size) ->
                when {
                    uid == null -> ensureSignedIn()
                    familyId != null -> Unit
                    else -> runCatching { openOrCreateFamily(uid, phoneStore, settings, size) }
                }
            }
    }

    private suspend fun openOrCreateFamily(uid: String, phoneStore: RoomFamilyStore, settings: SharedPreferences, phoneTreeSize: Int) {
        val ids = (db.collection("users").document(uid).get().await().get("familyIds") as? List<*>)
            ?.filterIsInstance<String>().orEmpty()
        for (id in ids) {
            val member = runCatching { db.collection("families").document(id).collection("members").document(uid).get().await() }.getOrNull()
            if (member?.exists() == true) { selectFamily(id); return }
        }
        if (phoneTreeSize == 0) return
        val phone = phoneStore.snapshot()
        val meOld = settings.getLong(com.vanshavali.app.VanshavaliApp.KEY_ME, -1L).takeIf { it >= 0 && it in phone }
        val me = phone[meOld] ?: phone.people.first()
        saveName(me.displayName)
        val familyId = createFamily(if (me.surname.isNotBlank()) "${me.surname} Parivar" else "${me.givenName} Parivar")
        val (changes, newIds) = FamilyEditor(FamilyGraph.EMPTY).importWithIds(FamilyBackup(persons = phone.people, marriages = phone.marriages))
        FirestoreFamilyStore(familyId, uid, kotlinx.coroutines.MainScope(), onError = {}, myPhone = myPhone).apply(changes)
        newIds[me.id]?.let { setMyPersonId(familyId, it) }
        selectFamily(familyId)
    }

    /** The whole tree of [familyId], read from the server (for a family just joined). */
    suspend fun fetchFamily(familyId: String): FamilyGraph {
        val family = db.collection("families").document(familyId)
        val persons = family.collection("persons").get(Source.SERVER).await().documents.mapNotNull { it.toPerson() }
        val marriages = family.collection("marriages").get(Source.SERVER).await().documents.mapNotNull { it.toMarriage() }
        return FamilyGraph(persons, marriages)
    }

    /** Name of a family this user belongs to (read from the server). */
    suspend fun familyName(familyId: String): String =
        db.collection("families").document(familyId).get().await().getString("name").orEmpty()

    // ---- Sign-in with mobile number ----

    fun startPhoneVerification(activity: Activity, phoneNumber: String, callbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks) {
        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneNumber)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    suspend fun signInWithCode(verificationId: String, code: String) =
        signIn(PhoneAuthProvider.getCredential(verificationId, code))

    suspend fun signIn(credential: PhoneAuthCredential) {
        // Signed in without a number so far: add the number to the same account, keeping its families.
        val current = auth.currentUser
        if (current != null && current.isAnonymous) {
            try {
                current.linkWithCredential(credential).await()
                return
            } catch (e: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                // The number already has its own account: switch to it.
                auth.signInWithCredential(e.updatedCredential ?: credential).await()
                return
            }
        }
        auth.signInWithCredential(credential).await()
    }

    fun signOut() {
        selectFamily(null)
        auth.signOut()
    }

    private fun uid(): String = auth.currentUser?.uid ?: error("Not signed in")

    suspend fun saveName(name: String) {
        val uid = uid()
        db.collection("users").document(uid).set(mapOf("name" to name.trim()), SetOptions.merge()).await()
        // Show the new name in every family's member list too.
        for (id in profile.value?.familyIds.orEmpty()) {
            runCatching {
                db.collection("families").document(id).collection("members").document(uid).update("name", name.trim()).await()
            }
        }
    }

    /**
     * Joins every family where an editor added this user's mobile number to the tree, linked to
     * that person. Returns the ids of families joined now. Needs internet.
     */
    suspend fun acceptPhoneInvites(): List<String> {
        val uid = uid()
        val phone = myPhone ?: return emptyList()
        val invites = db.collection("phoneInvites").whereEqualTo("phone", phone).get().await().documents
        val joined = mutableListOf<String>()
        for (invite in invites) {
            val familyId = invite.getString("familyId") ?: continue
            val role = invite.getString("role") ?: continue
            val members = db.collection("families").document(familyId).collection("members")
            val already = runCatching { members.document(uid).get().await().exists() }.getOrDefault(false)
            if (!already) {
                val name = profile.value?.name?.takeIf { it.isNotBlank() } ?: invite.getString("personName").orEmpty()
                db.batch()
                    .set(
                        members.document(uid),
                        mapOf("role" to role, "name" to name, "personId" to invite.getLong("personId"), "joinedAt" to FieldValue.serverTimestamp()),
                    )
                    .set(db.collection("users").document(uid), mapOf("familyIds" to FieldValue.arrayUnion(familyId)), SetOptions.merge())
                    .commit().await()
                joined += familyId
            }
            runCatching { invite.reference.delete().await() }
        }
        if (joined.isNotEmpty()) {
            if (selectedFamily.value == null) selectFamily(joined.first())
            autoJoined.value = joined
        }
        return joined
    }

    /** Records which person in the active family's tree this user is. */
    suspend fun setMyPersonId(familyId: String, personId: Long?) {
        db.collection("families").document(familyId).collection("members").document(uid())
            .update("personId", personId).await()
    }

    // ---- Families ----

    /** Creates a family owned by this user and returns its id. Needs internet. */
    suspend fun createFamily(name: String): String {
        val uid = uid()
        val family = db.collection("families").document()
        db.batch()
            .set(family, mapOf("name" to name.trim(), "ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp()))
            .set(
                family.collection("members").document(uid),
                mapOf("role" to Role.OWNER.key, "name" to (profile.value?.name ?: ""), "joinedAt" to FieldValue.serverTimestamp()),
            )
            .set(db.collection("users").document(uid), mapOf("familyIds" to FieldValue.arrayUnion(family.id)), SetOptions.merge())
            .commit().await()
        return family.id
    }

    /**
     * Joins a family with a QR code's join code. Needs internet. Whether the code is still fresh
     * is decided by the server's clock (see firestore.rules): a refusal means it has run out.
     */
    suspend fun joinFamily(rawCode: String): JoinResult {
        val uid = uid()
        val code = normalizeCode(rawCode)
        if (code.length != CODE_LENGTH) return JoinResult.NotFound
        val invite = db.collection("invites").document(code).get(Source.SERVER).await()
        if (!invite.exists()) return JoinResult.NotFound
        val familyId = invite.getString("familyId") ?: return JoinResult.NotFound
        val role = invite.getString("role") ?: return JoinResult.NotFound
        if (isMember(familyId)) return JoinResult.Joined(familyId)
        try {
            db.batch()
                .set(
                    db.collection("families").document(familyId).collection("members").document(uid),
                    mapOf(
                        "role" to role, "name" to (profile.value?.name ?: ""), "invite" to code,
                        "joinedAt" to FieldValue.serverTimestamp(), "how" to "qr", "addedBy" to invite.getString("createdBy"),
                    ),
                )
                .set(db.collection("users").document(uid), mapOf("familyIds" to FieldValue.arrayUnion(familyId)), SetOptions.merge())
                .commit().await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return JoinResult.Expired
            throw e
        }
        return JoinResult.Joined(familyId)
    }

    /**
     * A new join code for a QR code shown face to face. It works for [QR_MINUTES] minutes, so a
     * photo of the QR code forwarded later lets nobody in: they can only ask to join.
     */
    suspend fun createQrCode(familyId: String): QrCode {
        val code = (1..CODE_LENGTH).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")
        val expires = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(QR_MINUTES)
        db.collection("invites").document(code).set(
            mapOf(
                "familyId" to familyId, "role" to Role.EDITOR.key, "createdBy" to uid(),
                "createdAt" to FieldValue.serverTimestamp(), "expiresAt" to Timestamp(Date(expires)),
            ),
        ).await()
        return QrCode(code, expires)
    }

    /** True when this user is a member of [familyId] (read from the server). */
    suspend fun isMember(familyId: String): Boolean =
        db.collection("families").document(familyId).collection("members").document(uid()).get(Source.SERVER).await().exists()

    // ---- Asking to join ----

    private fun requestsOf(familyId: String) = db.collection("families").document(familyId).collection("requests")

    /** People waiting for someone in [familyId] to accept them, oldest first. Only editors can see them. */
    fun requests(familyId: String): Flow<List<JoinRequest>> = callbackFlow {
        val registration = requestsOf(familyId)
            .whereEqualTo("status", JoinRequest.STATUS_PENDING)
            .addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.documents.orEmpty().mapNotNull { it.toRequest() }.sortedBy { it.name })
            }
        awaitClose { registration.remove() }
    }

    /** Asks to join [familyId]. The family sees nothing of this user's tree until they accept. */
    suspend fun sendRequest(familyId: String, request: JoinRequest) {
        val uid = uid()
        val doc = requestsOf(familyId).document(uid)
        // An earlier request (declined, or with a mistake in it) is replaced.
        runCatching { doc.delete().await() }
        doc.set(
            mapOf(
                "name" to request.name.trim().take(100),
                "surname" to request.surname.trim().take(100),
                "gender" to request.gender.name,
                "relation" to (request.relation?.name ?: JoinRequest.ME),
                "personId" to request.personId,
                "personName" to request.personName.take(200),
                "status" to JoinRequest.STATUS_PENDING,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        prefs.edit().putStringSet(KEY_REQUESTS, pendingRequests() + familyId).apply()
    }

    /** Families this user has asked to join and not heard back from yet. */
    fun pendingRequests(): Set<String> = prefs.getStringSet(KEY_REQUESTS, emptySet()).orEmpty().toSet()

    fun forgetRequest(familyId: String) {
        prefs.edit().putStringSet(KEY_REQUESTS, pendingRequests() - familyId).apply()
    }

    /** This user's own request to [familyId] as it stands now, or null if there is none. */
    suspend fun myRequest(familyId: String): JoinRequest? =
        requestsOf(familyId).document(uid()).get(Source.SERVER).await().takeIf { it.exists() }?.toRequest()

    /** Withdraws this user's request. */
    suspend fun cancelRequest(familyId: String) {
        runCatching { requestsOf(familyId).document(uid()).delete().await() }
        forgetRequest(familyId)
    }

    /** Lets [request]'s sender in: they become an editor and see the family. */
    suspend fun acceptRequest(familyId: String, request: JoinRequest, myName: String) {
        val members = db.collection("families").document(familyId).collection("members")
        db.batch()
            .set(
                members.document(request.uid),
                mapOf(
                    "role" to Role.EDITOR.key, "name" to request.displayName, "joinedAt" to FieldValue.serverTimestamp(),
                    "how" to "request", "addedBy" to uid(), "addedByName" to myName.take(100),
                ),
            )
            .update(
                requestsOf(familyId).document(request.uid),
                mapOf(
                    "status" to JoinRequest.STATUS_ACCEPTED, "decidedBy" to uid(), "decidedByName" to myName.take(100),
                    "decidedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .commit().await()
    }

    suspend fun declineRequest(familyId: String, request: JoinRequest, myName: String) {
        requestsOf(familyId).document(request.uid).update(
            mapOf(
                "status" to JoinRequest.STATUS_DECLINED, "decidedBy" to uid(), "decidedByName" to myName.take(100),
                "decidedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** After being accepted: lists the family among this user's own families. */
    suspend fun rememberFamily(familyId: String) {
        db.collection("users").document(uid())
            .set(mapOf("familyIds" to FieldValue.arrayUnion(familyId)), SetOptions.merge()).await()
    }

    suspend fun setRole(familyId: String, memberUid: String, role: Role) {
        db.collection("families").document(familyId).collection("members").document(memberUid)
            .update("role", role.key).await()
    }

    suspend fun removeMember(familyId: String, memberUid: String) {
        db.collection("families").document(familyId).collection("members").document(memberUid).delete().await()
    }

    suspend fun leaveFamily(familyId: String) {
        val uid = uid()
        db.batch()
            .delete(db.collection("families").document(familyId).collection("members").document(uid))
            .set(db.collection("users").document(uid), mapOf("familyIds" to FieldValue.arrayRemove(familyId)), SetOptions.merge())
            .commit().await()
        if (selectedFamily.value == familyId) selectFamily(null)
    }

    private fun DocumentSnapshot.toMember(): Member? =
        Role.from(getString("role"))?.let {
            Member(id, getString("name").orEmpty(), it, getLong("personId"), getString("how"), getString("addedByName"))
        }

    private fun DocumentSnapshot.toRequest(): JoinRequest? {
        val personId = getLong("personId") ?: return null
        val relationKey = getString("relation") ?: return null
        val relation = if (relationKey == JoinRequest.ME) null
        else RelationKind.entries.firstOrNull { it.name == relationKey } ?: return null
        return JoinRequest(
            uid = id,
            name = getString("name").orEmpty(),
            surname = getString("surname").orEmpty(),
            gender = runCatching { Gender.valueOf(getString("gender") ?: "") }.getOrDefault(Gender.UNKNOWN),
            relation = relation,
            personId = personId,
            personName = getString("personName").orEmpty(),
            status = getString("status") ?: JoinRequest.STATUS_PENDING,
            decidedByName = getString("decidedByName"),
        )
    }

    private fun documentFlow(ref: DocumentReference): Flow<DocumentSnapshot?> = callbackFlow {
        val registration = ref.addSnapshotListener { snapshot, error ->
            trySend(if (error != null) null else snapshot?.takeIf { it.exists() })
        }
        awaitClose { registration.remove() }
    }

    companion object {
        private const val KEY_ACTIVE = "active_family"
        private const val KEY_REQUESTS = "pending_requests"
        const val CODE_LENGTH = 8
        /** How long a QR code shown face to face lets someone straight in. */
        const val QR_MINUTES = 10L
        /** No 0/O or 1/I/L, so codes can be read out over the phone. */
        private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun normalizeCode(raw: String): String = raw.uppercase().filter { it in CODE_ALPHABET }
    }
}
