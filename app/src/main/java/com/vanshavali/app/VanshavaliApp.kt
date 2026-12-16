package com.vanshavali.app

import android.app.Application
import android.content.Context
import com.vanshavali.app.cloud.CloudManager
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.data.FamilyDatabase
import com.vanshavali.app.data.FamilyStore
import com.vanshavali.app.data.MemoryFamilyStore
import com.vanshavali.app.data.RoomFamilyStore
import com.vanshavali.core.sample.ExampleFamilies
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

open class VanshavaliApp : Application() {

    val appScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        startBackgroundWork()
    }

    /** Morning reminders, and the cloud: quietly sign in and keep the family there for QR sharing. */
    protected open fun startBackgroundWork() {
        runCatching { Reminders.schedule(this) }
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

    fun setExampleMode(on: Boolean) {
        if (on) exampleStore = MemoryFamilyStore(ExampleFamilies.graph)
        exampleMode.value = on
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

    companion object {
        const val KEY_ME = "me_phone_tree"
    }
}
