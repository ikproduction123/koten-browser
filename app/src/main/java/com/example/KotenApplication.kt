package com.example

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.example.data.BrowserPreferences
import com.example.data.BrowserRepository
import com.example.data.KotenDatabase
import com.example.data.ThemeMode

class KotenApplication : Application() {
    lateinit var database: KotenDatabase
        private set
    lateinit var repository: BrowserRepository
        private set
    lateinit var preferences: BrowserPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        database = KotenDatabase.getInstance(this)
        repository = BrowserRepository(database)
        preferences = BrowserPreferences(this)
        applyTheme(preferences.themeMode)
    }

    fun applyTheme(mode: ThemeMode) {
        val nightMode = when (mode) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }
}
