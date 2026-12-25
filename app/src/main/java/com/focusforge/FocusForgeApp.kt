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

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        ServiceWatchdogWorker.schedule(this)
        // A cold start repairs older installs. Also settle any background-only days at rollover.
        scope.launch {
            com.focusforge.util.currentDateFlow().collect {
                try {
                    ledger.reconcile(null)
                } catch (error: android.database.sqlite.SQLiteException) {
                    android.util.Log.w("FocusForge", "Progress review deferred until next start", error)
                }
            }
        }
    }
}
