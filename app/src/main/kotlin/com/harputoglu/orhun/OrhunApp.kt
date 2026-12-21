package com.harputoglu.orhun

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.room.Room
import com.harputoglu.orhun.data.local.AppDatabase
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OrhunApp : Application() {

    companion object {
        lateinit var database: AppDatabase
            private set

        lateinit var appContext: Context
            private set

        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        Diagnostics.installCrashHandler(this)
        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "orhun_db"
        )
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6)
            .fallbackToDestructiveMigration()
            .build()

        runCatching { IncognitoManager.sync(UserPreferences(this)) }
        appScope.launch {
            runCatching { ProfileStore.ensureDefault(UserPreferences(this@OrhunApp)) }
            runCatching {
                val mainId = UserPreferences(this@OrhunApp).activeProfileId
                database.noteDao().assignOrphans(mainId)
                database.documentDao().assignOrphans(mainId)
                database.chatDao().assignOrphans(mainId)
                database.customCommandDao().assignOrphans(mainId)
                database.scenarioDao().assignOrphans(mainId)
            }
            runCatching { BackupManager.ensureScheduled(this@OrhunApp) }
        }

        // Scénarios « internet / wifi » : surveille les changements de réseau.
        runCatching {
            val cm = getSystemService(ConnectivityManager::class.java) ?: return@runCatching
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runNetworkScenarios()
                }

                override fun onLost(network: Network) {
                    runNetworkScenarios()
                }
            })
        }
    }

    private fun runNetworkScenarios() {
        val prefs = UserPreferences(this)
        appScope.launch {
            runCatching {
                val connected = runCatching {
                    val cm = getSystemService(ConnectivityManager::class.java)
                    cm?.activeNetwork != null
                }.getOrDefault(false)
                ScenarioExecutor.runForCondition(this@OrhunApp, prefs, ScenarioEngine.COND_WIFI) { connected }
                ScenarioExecutor.runForCondition(this@OrhunApp, prefs, ScenarioEngine.COND_INTERNET) { connected }
            }
        }
    }
}
