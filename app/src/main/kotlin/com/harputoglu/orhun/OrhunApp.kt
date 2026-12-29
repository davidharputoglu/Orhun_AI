package com.harputoglu.orhun

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import androidx.room.Room
import com.harputoglu.orhun.ai.HfSearch
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.data.local.AppDatabase
import com.harputoglu.orhun.data.local.DatabaseCipher
import com.harputoglu.orhun.data.local.DatabaseLocation
import com.harputoglu.orhun.data.local.ProfileDatabaseManager
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.BackupManager
import com.harputoglu.orhun.util.DatabaseMover
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.util.StorageMigration
import com.harputoglu.orhun.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OrhunApp : Application() {

    companion object {
        private const val TAG = "OrhunApp"

        lateinit var database: AppDatabase
            private set

        lateinit var appContext: Context
            private set

        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val dbLock = Any()

        /** Nom du fichier actuellement ouvert (utile aux diagnostics et aux hooks). */
        @Volatile
        var currentDatabaseName: String = ""
            private set

        /** Identifiant du profil dont la base est actuellement ouverte. */
        @Volatile
        var openProfileId: Long = 0L
            private set

        /**
         * Rouvre la base du profil actif. À appeler par ProfileStore après avoir changé
         * `prefs.activeProfileId` (switchTo, exitGuest, delete du profil actif).
         */
        fun reopenDatabaseForActiveProfile(context: Context = appContext) {
            initDatabase(context)
        }

        /**
         * Rouvre la base seulement si le profil actif a changé depuis la dernière ouverture.
         * Sans effet en mode de repli (ancienne base unique).
         */
        fun syncDatabaseWithActiveProfile(context: Context = appContext) {
            val app = context.applicationContext
            if (runCatching { ProfileDatabaseManager.shouldUseLegacyFallback(app) }.getOrDefault(false)) return
            val desired = UserPreferences(app).activeProfileId.takeIf { it > 0L } ?: 1L
            val open = ::database.isInitialized &&
                runCatching { database.isOpen }.getOrDefault(false)
            if (!open || openProfileId != desired) {
                initDatabase(app)
            }
        }

        private fun roomBuilder(context: Context, dbName: String, prepared: DatabaseCipher.PreparedDatabase): AppDatabase {
            val builder = Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                dbName
            )
                .addMigrations(
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10,
                    AppDatabase.MIGRATION_10_11
                )
                .fallbackToDestructiveMigration()

            if (prepared.nativeAvailable) {
                val factory = DatabaseCipher.createFactory(prepared.key)
                if (factory != null) {
                    builder.openHelperFactory(factory)
                } else {
                    Log.e(TAG, "Fabrique SQLCipher indisponible : base non chiffrée")
                }
            } else {
                Log.e(TAG, "SQLCipher indisponible : base non chiffrée")
            }
            return builder.build()
        }

        /**
         * Initialise (ou rouvre) la base Room chiffrée SQLCipher AES-256 du profil actif.
         * Chaque profil a son propre fichier SQLCipher et sa propre clé AES-256 ; les données
         * des autres profils restent chiffrées avec leurs clés respectives. Peut être rappelée
         * après un changement de profil ou un déplacement de stockage : la base existante est
         * d'abord fermée proprement et le registre des profils est synchronisé.
         */
        fun initDatabase(context: Context) {
            synchronized(dbLock) {
                val app = context.applicationContext
                appContext = app
                val hadOpen = ::database.isInitialized &&
                    runCatching { database.isOpen }.getOrDefault(false) &&
                    currentDatabaseName.isNotEmpty()
                if (hadOpen) {
                    // La base du profil quitté fait foi pour la liste des profils (créations,
                    // éditions, suppressions faites pendant la session).
                    runCatching { ProfileDatabaseManager.dumpProfiles(app, database) }
                    runCatching { database.close() }
                }

                val mode = runCatching { ProfileDatabaseManager.prepareMigration(app) }
                    .getOrDefault(ProfileDatabaseManager.MODE_LEGACY)
                val legacyFallback = mode == ProfileDatabaseManager.MODE_LEGACY
                val userPrefs = UserPreferences(app)
                val activeId = userPrefs.activeProfileId.takeIf { it > 0L } ?: 1L

                val dbName: String
                val prepared: DatabaseCipher.PreparedDatabase
                val builderContext: Context
                if (legacyFallback) {
                    dbName = DatabaseCipher.DB_NAME
                    runCatching { DatabaseLocation.dataDir(app).mkdirs() }
                    prepared = DatabaseCipher.prepare(app)
                    builderContext = DatabaseLocation.openContext(app)
                } else {
                    dbName = ProfileDatabaseManager.profileDbName(activeId)
                    runCatching { DatabaseLocation.dataDir(app).mkdirs() }
                    prepared = DatabaseCipher.prepareProfile(app, activeId)
                    builderContext = DatabaseLocation.openContext(app)
                }

                database = roomBuilder(builderContext, dbName, prepared)
                currentDatabaseName = dbName
                openProfileId = if (legacyFallback) 0L else activeId

                if (!legacyFallback) {
                    runCatching { syncProfilesOnOpen(app, activeId, dbName, hadOpen) }
                }

                if (prepared.migratedFromPlaintext) {
                    Log.i(TAG, "Base migrée vers SQLCipher AES-256 ($dbName)")
                }
                if (prepared.recoveredFromUnreadable) {
                    Log.w(TAG, "Une base précédente a été conservée en quarantaine")
                }
            }
        }

        private fun syncProfilesOnOpen(app: Context, activeId: Long, dbName: String, hadOpen: Boolean) {
            // Force l'ouverture Room (création du schéma si la base du profil est nouvelle).
            database.openHelper.writableDatabase
            val registry = ProfileDatabaseManager.readRegistry(app)
            if (hadOpen) {
                // Changement de profil ou réouverture : le registre issu de l'ancienne base
                // active est la source de vérité, on l'applique à la base cible.
                if (registry.isNotEmpty()) ProfileDatabaseManager.applyRegistryToDatabase(database, registry)
            } else {
                // Démarrage : la base du profil actif peut contenir des profils créés/édités
                // depuis le dernier enregistrement du registre.
                val rows = ProfileDatabaseManager.readProfilesFromDatabase(database)
                if (rows.isNotEmpty()) {
                    ProfileDatabaseManager.writeRegistry(app, rows)
                } else if (registry.isNotEmpty()) {
                    ProfileDatabaseManager.applyRegistryToDatabase(database, registry)
                }
            }
            val valid = ProfileDatabaseManager.readProfilesFromDatabase(database).map { it.id }.toMutableSet()
            if (valid.isNotEmpty()) {
                valid.add(activeId)
                ProfileDatabaseManager.pruneOrphanProfileDatabases(app, valid, dbName)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        // Retire les anciens secrets des fichiers de préférences sauvegardés.
        runCatching { OnlineLlm.migrateSecrets(this) }
        runCatching { HfSearch.migrateSecrets(this) }
        Diagnostics.installCrashHandler(this)
        runCatching { StorageMigration.applyPendingRestoreOnStartup(this) }
        initDatabase(this)
        runCatching { DatabaseMover.notifyIfSdMissing(this) }

        runCatching { IncognitoManager.sync(UserPreferences(this)) }
        appScope.launch {
            // Termine une installation silencieuse root interrompue avant l'écriture du statut.
            runCatching { UpdateManager.reconcileInstalledUpdate(this@OrhunApp) }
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
            runCatching { StorageMigration.ensureAutoBackupScheduled(this@OrhunApp) }
            // Modèles d'IA et voix sur la carte micro SD par défaut.
            runCatching {
                val prefs = UserPreferences(this@OrhunApp)
                val pending = !prefs.incognito &&
                    !prefs.prefs.contains(StorageManager.KEY_STORAGE_BIG_DIR) &&
                    StorageManager.sdDir(this@OrhunApp) != null
                if (pending) {
                    val wakeEnabled = prefs.wakeWordEnabled
                    if (wakeEnabled) runCatching { WakeWordService.stop(this@OrhunApp) }
                    try {
                        StorageManager.ensureDefaultBigStorage(this@OrhunApp)
                    } finally {
                        if (wakeEnabled) runCatching { WakeWordService.start(this@OrhunApp) }
                    }
                }
            }
            runCatching { UpdateManager.ensureScheduled(this@OrhunApp) }
            runCatching { UpdateManager.autoUpdateIfDue(this@OrhunApp) }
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
