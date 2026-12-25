package com.screentime.controller

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.screentime.controller.data.GuardDb
import com.screentime.controller.data.MIGRATION_1_2
import com.screentime.controller.data.PhoneUsage
import com.screentime.controller.data.Prefs

class App : Application() {
    val dao by lazy { Room.databaseBuilder(this, GuardDb::class.java, "guard.db").addMigrations(MIGRATION_1_2).build().dao() }
    val prefs by lazy { Prefs(this) }
    val phone by lazy { PhoneUsage(this) }
}

val Context.app get() = applicationContext as App
