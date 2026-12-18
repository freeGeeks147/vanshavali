package com.vanshavali.app

import android.app.Application
import android.content.Context
import com.vanshavali.app.care.CareAlerts
import com.vanshavali.app.care.CareStore
import com.vanshavali.app.care.FirestoreCareStore
import com.vanshavali.app.care.MemoryCareStore
import com.vanshavali.app.cloud.CloudManager
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.feed.ExampleDaily
import com.vanshavali.app.rishta.FirestoreRishtaStore
import com.vanshavali.app.rishta.MemoryRishtaStore
import com.vanshavali.app.rishta.RishtaStore
import com.vanshavali.app.shagun.FirestoreShagunStore
import com.vanshavali.app.shagun.MemoryShagunStore
import com.vanshavali.app.shagun.ShagunStore
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.data.FamilyDatabase
import com.vanshavali.app.data.FamilyStore
import com.vanshavali.app.data.MemoryFamilyStore
import com.vanshavali.app.data.RoomFamilyStore
import com.vanshavali.app.feed.ExampleFeed
import com.vanshavali.app.feed.FeedStore
import com.vanshavali.app.feed.FirestoreFeedStore
import com.vanshavali.app.feed.MemoryFeedStore
import com.vanshavali.core.sample.ExampleFamilies
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
open class VanshavaliApp : Application() {

    val appScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        startBackgroundWork()
    }

    /** Morning reminders, and the cloud: quietly sign in and keep the family there for QR sharing. */
    protected open fun startBackgroundWork() {
        runCatching { Reminders.schedule(this) }
        runCatching { CareAlerts.schedule(this) }
        appScope.launch { runCatching { cloud.keepFamilyInCloud(phoneStore, settings) } }
    }

    /** False in tests, so they never touch the real cloud. */
    protected open val useCloud: Boolean = true

    /** Small settings shared by the screens and the cloud set-up ("who am I" in the phone's tree). */
    val settings by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    /** Problems reported by the cloud (no permission, network, ...), shown as messages. */
    val cloudErrors = MutableSharedFlow<Exception>(extraBufferCapacity = 8)

    /** The tree kept only on this phone (used until the cloud family is ready, or without internet). */
    val phoneStore: RoomFamilyStore by lazy { RoomFamilyStore(FamilyDatabase.create(this).familyDao()) }

    val cloud: CloudManager by lazy { CloudManager(this, appScope, enabled = useCloud) }

    /** True while the user is looking around the example family. */
    val exampleMode = MutableStateFlow(false)
    private var exampleStore = MemoryFamilyStore(ExampleFamilies.graph)

    private var exampleFeed: MemoryFeedStore? = null
    private var exampleCare: MemoryCareStore? = null
    private var exampleShagun: MemoryShagunStore? = null
    private var exampleRishta: MemoryRishtaStore? = null

    fun setExampleMode(on: Boolean) {
        if (on) {
            exampleStore = MemoryFamilyStore(ExampleFamilies.graph)
            exampleFeed = ExampleFeed.create(this)
            exampleCare = ExampleDaily.care()
            exampleShagun = ExampleDaily.shagun(this)
            exampleRishta = ExampleDaily.rishta(this)
        }
        exampleMode.value = on
    }

    /** Builds something for the family being shown, again each time that changes. */
    private fun <T> perFamily(make: (example: Boolean, uid: String?, familyId: String?) -> T): StateFlow<T> =
        combine(exampleMode, cloud.user, cloud.activeFamilyId) { example, user, familyId -> Triple(example, user?.uid, familyId) }
            .distinctUntilChanged()
            .map { (example, uid, familyId) -> make(example, uid, familyId) }
            .stateIn(appScope, SharingStarted.Eagerly, make(exampleMode.value, cloud.user.value?.uid, cloud.activeFamilyId.value))

    /** The elders' daily check-ins; null for a tree kept only on this phone. */
    val activeCare: StateFlow<CareStore?> by lazy {
        perFamily { example, uid, familyId ->
            when {
                example -> exampleCare ?: ExampleDaily.care().also { exampleCare = it }
                uid != null && familyId != null -> FirestoreCareStore(familyId, uid)
                else -> null
            }
        }
    }

    /** Matches the family is looking for; null for a tree kept only on this phone. */
    val activeRishta: StateFlow<RishtaStore?> by lazy {
        perFamily { example, uid, familyId ->
            when {
                example -> exampleRishta ?: ExampleDaily.rishta(this).also { exampleRishta = it }
                uid != null && familyId != null -> FirestoreRishtaStore(familyId, uid)
                else -> null
            }
        }
    }

    /** Kept when no one is signed in (no internet on first start): until the cloud is ready. */
    private val phoneShagun = MemoryShagunStore()

    /** This household's private shagun register (the same whichever family is shown). */
    val activeShagun: StateFlow<ShagunStore> by lazy {
        perFamily { example, uid, _ ->
            when {
                example -> exampleShagun ?: ExampleDaily.shagun(this).also { exampleShagun = it }
                uid != null -> FirestoreShagunStore(uid)
                else -> phoneShagun
            }
        }
    }

    /** The members of the family being shown (made-up ones in the example). */
    val activeMembers: StateFlow<List<Member>> by lazy {
        combine(exampleMode, cloud.activeFamilyId) { example, familyId -> example to familyId }
            .distinctUntilChanged()
            .flatMapLatest { (example, familyId) ->
                when {
                    example -> flowOf(ExampleDaily.members)
                    familyId != null && cloud.isAvailable -> cloud.members(familyId)
                    else -> flowOf(emptyList())
                }
            }
            .stateIn(appScope, SharingStarted.Eagerly, emptyList())
    }

    private fun storeFor(example: Boolean, uid: String?, familyId: String?): FamilyStore = when {
        example -> exampleStore
        uid != null && familyId != null -> FirestoreFamilyStore(
            familyId, uid, appScope,
            onError = { cloudErrors.tryEmit(it) },
            myPhone = cloud.myPhone,
            familyName = { cloud.families.value.firstOrNull { it.id == familyId }?.name },
        )
        else -> phoneStore
    }

    /** The family the app is showing: the example, a shared cloud family, or the phone's own tree. */
    val activeStore: StateFlow<FamilyStore> by lazy {
        combine(exampleMode, cloud.user, cloud.activeFamilyId) { example, user, familyId -> Triple(example, user?.uid, familyId) }
            .distinctUntilChanged()
            .map { (example, uid, familyId) -> storeFor(example, uid, familyId) }
            .stateIn(appScope, SharingStarted.Eagerly, storeFor(exampleMode.value, cloud.user.value?.uid, cloud.activeFamilyId.value))
    }

    /** The news of the family being shown; null for a tree kept only on this phone. */
    val activeFeed: StateFlow<FeedStore?> by lazy {
        combine(exampleMode, cloud.user, cloud.activeFamilyId) { example, user, familyId -> Triple(example, user?.uid, familyId) }
            .distinctUntilChanged()
            .map { (example, uid, familyId) -> feedFor(example, uid, familyId) }
            .stateIn(appScope, SharingStarted.Eagerly, feedFor(exampleMode.value, cloud.user.value?.uid, cloud.activeFamilyId.value))
    }

    private fun feedFor(example: Boolean, uid: String?, familyId: String?): FeedStore? = when {
        example -> exampleFeed ?: ExampleFeed.create(this).also { exampleFeed = it }
        uid != null && familyId != null -> FirestoreFeedStore(familyId, uid)
        else -> null
    }

    /** The news of [familyId], which this user belongs to. */
    fun feedOf(familyId: String): FeedStore? = cloud.user.value?.uid?.let { FirestoreFeedStore(familyId, it) }

    companion object {
        const val KEY_ME = "me_phone_tree"
    }
}
