package com.focusforge

import android.app.Application
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.focusforge.worker.ServiceWatchdogWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FocusForgeApp : Application(), Configuration.Provider {

    @Inject lateinit var ledger: com.focusforge.data.db.DailyProgressLogDao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val changes = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private val awards = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.startsWith("award/") == true) changes.trySend(Unit)
    }

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        ServiceWatchdogWorker.schedule(this)
        val prefs = getSharedPreferences("quick-study", 0)
        prefs.registerOnSharedPreferenceChangeListener(awards)
        // A pending receipt survives process death. The durable Room token prevents double credit.
        scope.launch {
            for (signal in changes) {
                val pending = prefs.all.keys.filter { it.startsWith("award/") }
                if (pending.isEmpty()) continue
                try {
                    val days = pending.mapNotNull { key ->
                        runCatching { java.time.LocalDate.parse(key.substringAfter('/')) }.getOrNull()
                    }.filter { it <= java.time.LocalDate.now() }
                    ledger.settlePlans(days)
                    if (days.isNotEmpty()) prefs.edit().also { editor ->
                        days.forEach { editor.remove("award/$it") }
                    }.apply()
                } catch (error: android.database.sqlite.SQLiteException) {
                    android.util.Log.w("FocusForge", "Will retry routine credit", error)
                }
            }
        }
        // A cold start repairs older installs. Also settle any background-only days at rollover.
        scope.launch {
            com.focusforge.util.currentDateFlow().collect {
                changes.trySend(Unit)
                try {
                    ledger.reconcile(null)
                } catch (error: android.database.sqlite.SQLiteException) {
                    android.util.Log.w("FocusForge", "Progress review deferred until next start", error)
                }
            }
        }
    }
}
