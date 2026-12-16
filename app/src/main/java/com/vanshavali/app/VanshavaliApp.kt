package com.vanshavali.app

import android.app.Application
import com.vanshavali.app.cloud.CloudManager
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.data.FamilyDatabase
import com.vanshavali.app.data.FamilyStore
import com.vanshavali.app.data.RoomFamilyStore
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class VanshavaliApp : Application() {

    val appScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        Reminders.schedule(this)
    }

    /** Problems reported by the cloud (no permission, network, ...), shown as messages. */
    val cloudErrors = MutableSharedFlow<Exception>(extraBufferCapacity = 8)

    /** The tree kept only on this phone. */
    val phoneStore: RoomFamilyStore by lazy { RoomFamilyStore(FamilyDatabase.create(this).familyDao()) }

    val cloud: CloudManager by lazy { CloudManager(this, appScope) }

    private fun storeFor(uid: String?, familyId: String?): FamilyStore =
        if (uid != null && familyId != null) {
            FirestoreFamilyStore(
                familyId, uid, appScope,
                onError = { cloudErrors.tryEmit(it) },
                myPhone = cloud.myPhone,
                familyName = { cloud.families.value.firstOrNull { it.id == familyId }?.name },
            )
        } else phoneStore

    /** The family the app is showing: the phone's own tree, or a shared cloud family. */
    val activeStore: StateFlow<FamilyStore> by lazy {
        combine(cloud.user, cloud.activeFamilyId) { user, familyId -> user?.uid to familyId }
            .distinctUntilChanged()
            .map { (uid, familyId) -> storeFor(uid, familyId) }
            .stateIn(appScope, SharingStarted.Eagerly, storeFor(cloud.user.value?.uid, cloud.activeFamilyId.value))
    }
}
