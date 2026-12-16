package com.vanshavali.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.data.FamilyRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.io.BackupCodec
import com.vanshavali.core.io.BackupFormatException
import com.vanshavali.core.io.GedcomExporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import com.vanshavali.core.model.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import com.vanshavali.core.calendar.FamilyCalendar
import com.vanshavali.core.calendar.FamilyEvent
import com.vanshavali.core.calendar.TreeQuestion
import com.vanshavali.core.calendar.TreeQuestions
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.kinship.RelationshipFinder
import java.time.LocalDate

/** What the home screen shows above the list: the coming days and a question for today. */
data class TodayInfo(
    val date: LocalDate,
    val events: List<FamilyEvent>,
    val pitruPaksha: ClosedRange<LocalDate>?,
    val question: TreeQuestion?,
)

/** One ViewModel shared by every screen: the whole family is small enough to hold in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val cloud = vanshavali.cloud

    /** Actions go to whichever family is showing: this phone's, or a shared cloud family. */
    private val repository: FamilyRepository get() = FamilyRepository(vanshavali.activeStore.value)

    /** null while the family is being read (at start-up and after switching family). */
    val graph: StateFlow<FamilyGraph?> = vanshavali.activeStore
        .flatMapLatest { store -> flow { emit(null); emitAll(store.graph) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** False for viewers of a shared family: they can look but not change. */
    val canEdit: StateFlow<Boolean> = combine(cloud.activeFamilyId, cloud.activeRole) { familyId, role ->
        familyId == null || role?.canEdit == true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Name of the shared family being shown, or null for this phone's own tree. */
    val familyName: StateFlow<String?> = cloud.activeFamilyName

    val isShared: StateFlow<Boolean> = cloud.activeFamilyId.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, cloud.activeFamilyId.value != null)

    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Month names as North Indian calendars print them (purnimanta) or as in the South and West (amanta). */
    val purnimanta = MutableStateFlow(settings.getBoolean(KEY_PURNIMANTA, true))

    fun setPurnimanta(value: Boolean) {
        settings.edit().putBoolean(KEY_PURNIMANTA, value).apply()
        purnimanta.value = value
    }

    private val phoneTreeMe = MutableStateFlow(settings.getLong(KEY_ME, -1L).takeIf { it >= 0 })

    /**
     * Which person in the shown tree is the user: as they chose, or else the person with their
     * signed-in mobile number.
     */
    val me: StateFlow<Long?> = combine(graph, cloud.activeFamilyId, cloud.activeMember, phoneTreeMe) { g, familyId, member, local ->
        if (g == null) return@combine null
        val chosen = if (familyId == null) local else member?.personId
        chosen?.takeIf { it in g } ?: cloud.myPhone?.let { phone -> g.people.firstOrNull { it.phone == phone }?.id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setMe(personId: Long?) {
        val familyId = cloud.activeFamilyId.value
        if (familyId == null) {
            settings.edit().putLong(KEY_ME, personId ?: -1L).apply()
            phoneTreeMe.value = personId
        } else viewModelScope.launch {
            try { cloud.setMyPersonId(familyId, personId) } catch (e: Exception) { say(R.string.err_cloud, e.message ?: "") }
        }
        if (personId != null) say(R.string.msg_me_set, graph.value?.get(personId)?.displayName ?: "")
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

    /** Today's date, checked every few minutes so the home screen turns over at midnight. */
    private val dates = flow {
        while (true) {
            emit(LocalDate.now())
            delay(5 * 60_000L)
        }
    }.distinctUntilChanged()

    val today: StateFlow<TodayInfo?> = combine(graph, me, dates) { g, meId, date -> Triple(g, meId, date) }
        .mapLatest { (g, meId, date) ->
            if (g == null) null
            else withContext(Dispatchers.Default) {
                val events = FamilyCalendar.upcoming(g, date, UPCOMING_DAYS)
                val pitru = listOf(date.year, date.year + 1).firstNotNullOfOrNull { y ->
                    FamilyCalendar.pitruPakshaDates(y)?.takeIf { !it.endInclusive.isBefore(date) }
                }
                TodayInfo(date, events, pitru, TreeQuestions.forToday(g, meId, date.toEpochDay()).firstOrNull())
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            cloud.autoJoined.collect { ids ->
                if (ids.isNotEmpty()) {
                    // Wait for the family list so the message can name the family.
                    val name = cloud.families.first { list -> list.any { it.id in ids } }.first { it.id in ids }.name
                    say(R.string.msg_auto_joined, name)
                    cloud.autoJoined.value = emptyList()
                }
            }
        }
        viewModelScope.launch {
            vanshavali.cloudErrors.collect { e ->
                val denied = e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                if (denied) say(R.string.err_permission) else say(R.string.err_cloud, e.message ?: "")
            }
        }
    }

    private fun text(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)
    private fun say(id: Int, vararg args: Any) { _messages.tryEmit(text(id, *args)) }

    /** Saves a new or edited person. For a new relative pass [ofId] and [kind]. */
    fun save(person: Person, isNew: Boolean, ofId: Long?, kind: RelationKind?, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            val id = when {
                !isNew -> { repository.updatePerson(person); person.id }
                ofId != null && kind != null ->
                    repository.addRelative(ofId, kind, person, text(R.string.placeholder_father, graph.value?.get(ofId)?.givenName ?: ""))
                else -> repository.addPerson(person)
            }
            say(R.string.msg_saved, person.displayName)
            onSaved(id)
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

    fun setWeddingDate(marriageId: Long, year: Int?, month: Int?, day: Int?) {
        viewModelScope.launch {
            repository.setWeddingDate(marriageId, year, month, day)
            say(R.string.msg_saved_short)
        }
    }

    fun unlink(a: Long, b: Long) {
        viewModelScope.launch {
            repository.unlink(a, b)
            say(R.string.msg_unlinked)
        }
    }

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

    companion object {
        private const val KEY_PURNIMANTA = "purnimanta"
        private const val KEY_ME = "me_phone_tree"
        const val UPCOMING_DAYS = 60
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
