package com.vanshavali.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.JoinRequest
import com.vanshavali.app.data.FamilyRepository
import com.vanshavali.app.feed.PostKind
import com.vanshavali.core.calendar.EventKind
import com.vanshavali.core.calendar.FamilyCalendar
import com.vanshavali.core.calendar.FamilyEvent
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.io.BackupCodec
import com.vanshavali.core.io.BackupFormatException
import com.vanshavali.core.io.GedcomExporter
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.kinship.RelationshipFinder
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import com.vanshavali.core.sample.ExampleFamilies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** One ViewModel shared by every screen: the whole family is small enough to hold in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val cloud = vanshavali.cloud
    private val settings = vanshavali.settings

    /** Actions go to whichever family is showing. */
    private val repository: FamilyRepository get() = FamilyRepository(vanshavali.activeStore.value)

    /** null while the family is being read (at start-up and after switching family). */
    val graph: StateFlow<FamilyGraph?> = vanshavali.activeStore
        .flatMapLatest { store -> flow { emit(null); emitAll(store.graph) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val exampleMode: StateFlow<Boolean> = vanshavali.exampleMode

    /** False for viewers of a shared family: they can look but not change. */
    val canEdit: StateFlow<Boolean> = combine(cloud.activeFamilyId, cloud.activeRole, exampleMode) { familyId, role, example ->
        example || familyId == null || role?.canEdit == true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Name of the shared family being shown. */
    val familyName: StateFlow<String?> = cloud.activeFamilyName

    /** True once the family is in the cloud, so it can be shared by QR code. */
    val isShared: StateFlow<Boolean> = cloud.activeFamilyId.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, cloud.activeFamilyId.value != null)

    private val phoneTreeMe = MutableStateFlow(settings.getLong(VanshavaliApp.KEY_ME, -1L).takeIf { it >= 0 })

    /** Which person in the shown tree is the user. */
    val me: StateFlow<Long?> = combine(graph, cloud.activeFamilyId, cloud.activeMember, phoneTreeMe, exampleMode) { g, familyId, member, local, example ->
        when {
            g == null -> null
            example -> ExampleFamilies.ME
            else -> {
                val chosen = if (familyId == null) local else member?.personId
                chosen?.takeIf { it in g } ?: cloud.myPhone?.let { phone -> g.people.firstOrNull { it.phone == phone }?.id }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setMe(personId: Long?, announce: Boolean = true) {
        if (exampleMode.value) return
        val familyId = cloud.activeFamilyId.value
        // Kept for the phone's tree too, which becomes the cloud family.
        settings.edit().putLong(VanshavaliApp.KEY_ME, personId ?: -1L).apply()
        phoneTreeMe.value = personId
        if (familyId != null) viewModelScope.launch {
            try { cloud.setMyPersonId(familyId, personId) } catch (e: Exception) { say(R.string.err_cloud, ErrorText.of(getApplication<Application>(), e)) }
        }
        if (personId != null && announce) say(R.string.msg_me_set, graph.value?.get(personId)?.displayName ?: "")
    }

    /** How everyone is related to the user ("Chacha", "Bua", ...), when the user is known. */
    val relationsToMe: StateFlow<Map<Long, Relationship>> = combine(graph, me) { g, meId -> g to meId }
        .mapLatest { (g, meId) ->
            if (g == null || meId == null) emptyMap()
            else withContext(Dispatchers.Default) {
                val finder = RelationshipFinder(g)
                g.people.asSequence().filter { it.id != meId }
                    .mapNotNull { p -> finder.find(meId, p.id)?.let { p.id to it } }.toMap()
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    // ---- Who is in the middle of the family screen ----

    private val requestedCenter = MutableStateFlow<Long?>(null)
    private val history = MutableStateFlow<List<Long>>(emptyList())

    /** The person whose family is shown: the one tapped last, else the user, else the first person. */
    val center: StateFlow<Long?> = combine(graph, requestedCenter, me) { g, requested, meId ->
        if (g == null || g.isEmpty()) null
        else requested?.takeIf { it in g } ?: meId?.takeIf { it in g } ?: g.people.first().id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val canGoBack: StateFlow<Boolean> = history.map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Shows [id]'s family. */
    fun open(id: Long) {
        val current = center.value
        if (current == id) return
        if (current != null) history.value = (history.value + current).takeLast(50)
        requestedCenter.value = id
    }

    /** Goes back to the person shown before; false when there is nowhere to go back to. */
    fun back(): Boolean {
        val h = history.value
        if (h.isEmpty()) return false
        requestedCenter.value = h.last()
        history.value = h.dropLast(1)
        return true
    }

    fun goToMe() {
        history.value = emptyList()
        requestedCenter.value = null
    }

    // ---- Birthdays and anniversaries ----

    private val dates = flow {
        while (true) {
            emit(LocalDate.now())
            delay(5 * 60_000L)
        }
    }.distinctUntilChanged()

    val today: StateFlow<LocalDate> = dates.stateIn(viewModelScope, SharingStarted.Eagerly, LocalDate.now())

    /** Birthdays, wedding anniversaries and remembrance days in the coming weeks. */
    val upcoming: StateFlow<List<FamilyEvent>> = combine(graph, dates) { g, date -> g to date }
        .mapLatest { (g, date) ->
            if (g == null) emptyList()
            else withContext(Dispatchers.Default) {
                FamilyCalendar.upcoming(g, date, UPCOMING_DAYS).filter { it.kind in SIMPLE_EVENTS }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            vanshavali.cloudErrors.collect { e ->
                if (exampleMode.value) return@collect
                val denied = e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                if (denied) say(R.string.err_permission) else say(R.string.err_cloud, ErrorText.of(getApplication<Application>(), e))
            }
        }
        // A different family: start again from the user.
        viewModelScope.launch {
            vanshavali.activeStore.drop(1).collect { goToMe() }
        }
    }

    private fun text(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)
    private fun say(id: Int, vararg args: Any) { _messages.tryEmit(text(id, *args)) }

    // ---- People asking to join ----

    /** The example family has one made-up request, to show what it looks like. */
    private val exampleRequests = MutableStateFlow<List<JoinRequest>>(emptyList())

    /** People asking to join the family shown, for those who may let them in. */
    val requests: StateFlow<List<JoinRequest>> = combine(cloud.activeFamilyId, canEdit, exampleMode) { familyId, edit, example ->
        Triple(familyId, edit, example)
    }.distinctUntilChanged().flatMapLatest { (familyId, edit, example) ->
        when {
            example -> exampleRequests
            familyId == null || !edit || !cloud.isAvailable -> flowOf(emptyList())
            else -> cloud.requests(familyId)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The user's name, as the family knows them. */
    fun myName(): String =
        me.value?.let { graph.value?.get(it)?.displayName } ?: cloud.profile.value?.name?.takeIf { it.isNotBlank() } ?: ""

    fun accept(request: JoinRequest) {
        if (exampleMode.value) {
            exampleRequests.value = exampleRequests.value - request
            say(R.string.msg_example_accepted, request.displayName)
            return
        }
        val familyId = cloud.activeFamilyId.value ?: return
        viewModelScope.launch {
            try {
                cloud.acceptRequest(familyId, request, myName())
                say(R.string.msg_request_accepted, request.displayName)
            } catch (e: Exception) {
                say(R.string.err_cloud, ErrorText.of(getApplication<Application>(), e))
            }
        }
    }

    fun decline(request: JoinRequest) {
        if (exampleMode.value) { exampleRequests.value = exampleRequests.value - request; return }
        val familyId = cloud.activeFamilyId.value ?: return
        viewModelScope.launch {
            try {
                cloud.declineRequest(familyId, request, myName())
                say(R.string.msg_request_declined, request.displayName)
            } catch (e: Exception) {
                say(R.string.err_cloud, ErrorText.of(getApplication<Application>(), e))
            }
        }
    }

    /** True while this user waits for a family to accept their request. */
    val waitingForApproval = MutableStateFlow(cloud.isAvailable && cloud.pendingRequests().isNotEmpty())

    /** Looks whether the families this user asked have answered (at start and whenever the app is opened). */
    fun checkMyRequests() {
        if (!cloud.isAvailable || cloud.pendingRequests().isEmpty()) { waitingForApproval.value = false; return }
        viewModelScope.launch {
            val news = runCatching { Joiner(vanshavali).checkRequests(me.value) }.getOrNull() ?: return@launch
            news.joined.forEach { say(R.string.msg_you_were_accepted, it) }
            news.declined.forEach { say(R.string.msg_you_were_declined, it) }
            if (news.joined.isNotEmpty()) goToMe()
            waitingForApproval.value = cloud.pendingRequests().isNotEmpty()
        }
    }

    fun cancelMyRequests() {
        viewModelScope.launch {
            cloud.pendingRequests().forEach { runCatching { cloud.cancelRequest(it) } }
            waitingForApproval.value = false
        }
    }

    // ---- Example family ----

    fun startExample() {
        exampleRequests.value = listOf(
            JoinRequest(
                uid = "example-request", name = "Rohan", surname = "Gupta", gender = Gender.MALE,
                relation = RelationKind.SISTER, personId = ExampleFamilies.RIYA, personName = "Riya Gupta",
            ),
        )
        vanshavali.setExampleMode(true)
    }

    fun exitExample() {
        vanshavali.setExampleMode(false)
    }

    // ---- Changes ----

    /** The very first person: the user. */
    fun startWithMe(givenName: String, surname: String, gender: Gender) {
        viewModelScope.launch {
            val id = repository.addPerson(Person(givenName = givenName.trim(), surname = surname.trim(), gender = gender))
            // They just typed their own name: no need to tell them it is them.
            setMe(id, announce = false)
        }
    }

    /** Adds a relative of [ofId] from the quick form; the family view stays where it is. */
    fun addRelative(ofId: Long, kind: RelationKind, draft: Person) {
        viewModelScope.launch {
            val g = graph.value ?: return@launch
            // Keep what the form doesn't ask (surname suggestions etc. come from the form itself).
            val base = Relatives.prefill(g, ofId, kind)
            val person = base.copy(
                givenName = draft.givenName.trim(),
                surname = draft.surname.trim(),
                gender = draft.gender,
                isLiving = draft.isLiving,
                phone = draft.phone,
                birthYear = draft.birthYear,
            )
            val placeholder = text(R.string.placeholder_father, g[ofId]?.givenName ?: "")
            val newId = repository.addRelative(ofId, kind, person, placeholder)
            say(R.string.msg_added, person.givenName)
            // The family hears about it in their news.
            runCatching { vanshavali.activeFeed.value?.post(PostKind.ADDED, myName(), personIds = listOf(newId, ofId), relation = kind) }
        }
    }

    /** Saves the edit form. */
    fun save(person: Person, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            repository.updatePerson(person)
            say(R.string.msg_saved, person.displayName)
            onSaved(person.id)
        }
    }

    fun delete(id: Long, onDeleted: () -> Unit) {
        val name = graph.value?.get(id)?.displayName ?: ""
        viewModelScope.launch {
            repository.deletePerson(id)
            say(R.string.msg_deleted, name)
            onDeleted()
        }
    }

    /** [dropId] was entered twice; it becomes [keepId]. */
    fun merge(keepId: Long, dropId: Long) {
        viewModelScope.launch {
            val keepName = graph.value?.get(keepId)?.displayName ?: ""
            repository.merge(keepId, dropId)
            if (me.value == dropId) setMe(keepId)
            if (requestedCenter.value == dropId) requestedCenter.value = keepId
            say(R.string.msg_merged, keepName)
        }
    }

    fun link(ofId: Long, kind: RelationKind, otherId: Long) {
        viewModelScope.launch {
            when (repository.link(ofId, kind, otherId)) {
                null -> say(R.string.msg_linked)
                LinkProblem.SAME_PERSON -> say(R.string.err_same_person)
                LinkProblem.WOULD_CREATE_CYCLE -> say(R.string.err_cycle)
                LinkProblem.ALREADY_MARRIED -> say(R.string.err_already_married)
                LinkProblem.NEEDS_A_PARENT -> say(R.string.err_needs_parent)
                LinkProblem.NOT_FOUND -> say(R.string.err_not_found)
            }
        }
    }

    fun unlink(a: Long, b: Long) {
        viewModelScope.launch {
            repository.unlink(a, b)
            say(R.string.msg_unlinked)
        }
    }

    fun setWeddingDate(marriageId: Long, year: Int?, month: Int?, day: Int?) {
        viewModelScope.launch {
            repository.setWeddingDate(marriageId, year, month, day)
            say(R.string.msg_saved_short)
        }
    }

    // ---- Backup ----

    fun writeBackup(uri: Uri) = io(R.string.msg_backup_saved) {
        val json = BackupCodec.encode(repository.exportBackup())
        write(uri, json)
    }

    fun writeGedcom(uri: Uri, hideLiving: Boolean) = io(R.string.msg_gedcom_saved) {
        write(uri, GedcomExporter.export(vanshavali.activeStore.value.snapshot(), privatizeLiving = hideLiving))
    }

    fun importBackup(uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                } ?: error("empty")
                val backup = BackupCodec.decode(text)
                repository.importBackup(backup, replaceExisting)
                say(R.string.msg_imported, backup.persons.size)
            } catch (e: BackupFormatException) {
                say(R.string.err_bad_backup)
            } catch (e: Exception) {
                say(R.string.err_io, e.message ?: "")
            }
        }
    }

    /** Waits for the family to be loaded (used right after joining). */
    suspend fun awaitGraph(): FamilyGraph = graph.first { it != null }!!

    companion object {
        const val UPCOMING_DAYS = 45
        val SIMPLE_EVENTS = setOf(EventKind.BIRTHDAY, EventKind.WEDDING_ANNIVERSARY, EventKind.DEATH_ANNIVERSARY)
    }

    private suspend fun write(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(content.encodeToByteArray()) }
            ?: error("cannot open file")
    }

    private fun io(successMessage: Int, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                say(successMessage)
            } catch (e: Exception) {
                say(R.string.err_io, e.message ?: "")
            }
        }
    }
}
