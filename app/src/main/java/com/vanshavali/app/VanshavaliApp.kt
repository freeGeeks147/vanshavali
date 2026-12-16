package com.vanshavali.app

import android.app.Application
import com.vanshavali.app.data.FamilyDatabase
import com.vanshavali.app.data.FamilyRepository

class VanshavaliApp : Application() {
    val repository: FamilyRepository by lazy { FamilyRepository(FamilyDatabase.create(this)) }
}
