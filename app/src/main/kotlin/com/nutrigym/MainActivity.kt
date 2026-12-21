package com.nutrigym

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.nutrigym.ui.App
import com.nutrigym.ui.Lock
import com.nutrigym.ui.Nav

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Files.watch(this)
        Store.open(this)
    }
}

class MainActivity : ComponentActivity() {
    private var watcher: android.content.BroadcastReceiver? = null

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("screens", com.nutrigym.ui.Nav.save()) }

    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(state)
        com.nutrigym.ui.Nav.keep(state?.getString("screens"))
        Rest.recover(this)
        watcher = Lock.watch(this)
        setContent {
            LaunchedEffect(Unit) { snapshotFlow { listOf(Store.ready, Store.live?.start, Store.settings.lockMenu, Nav.pile.lastOrNull()) }.collect { Lock.refresh(this@MainActivity) } }
            // A new day, or another language: every screen starts again, so that "today" is today and no word is kept from before.
            androidx.compose.runtime.key(day, com.nutrigym.ui.Tr.on) { App { Lock.unlock(this) } }
        }
        // Also when Android brings the app back after closing it, if it came from a notification; but only once.
        if (!intent.getBooleanExtra("handled", false)) handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    // The app out of sight and Android short of memory: the reader gives back its models, so the workout is not the one closed.
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) { Engine.free(); if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) com.nutrigym.ui.Chart.clear() } }

    private fun handle(i: Intent) {
        i.putExtra("handled", true)
        // The PC asks for label tests with "--ez work true".
        if (i.getBooleanExtra("live", false)) Nav.live()
        if (i.getBooleanExtra("supplements", false) && Nav.pile.lastOrNull() != com.nutrigym.ui.Place.Supplements) Nav.go(com.nutrigym.ui.Place.Supplements)
        if (i.getBooleanExtra("clock", false) && Nav.pile.lastOrNull() !is com.nutrigym.ui.Place.Tools) Nav.go(com.nutrigym.ui.Place.Tools(0))
    }

    override fun onStart() { super.onStart(); Rest.visible = true; if (Store.ready) Rest.show(this) }

    private var day by androidx.compose.runtime.mutableStateOf(java.time.LocalDate.now())
    // Not with a screen open on top: what was being written there would be lost.
    override fun onResume() { super.onResume(); java.time.LocalDate.now().let { if (it != day && Nav.pile.isEmpty()) day = it }; Lock.refresh(this) }

    /** What the notification says may have changed while the app was open. */
    override fun onStop() { super.onStop(); Rest.visible = false; if (Store.live != null) Rest.show(this); if (Store.opened) Files.dailyCopy(applicationContext) }

    override fun onDestroy() { watcher?.let(::unregisterReceiver); super.onDestroy() }
}
