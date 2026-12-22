package com.harputoglu.orhun.data.local

import android.content.Context
import android.content.ContextWrapper
import java.io.File

/**
 * Emplacement physique de la base SQLCipher : stockage interne ou carte SD amovible.
 *
 * La préférence est lue par [OrhunApp.initDatabase] à chaque ouverture. Le contexte
 * retourné par [openContext] redirige getDatabasePath() vers le dossier choisi, ce qui
 * permet à Room et SQLCipher d'ouvrir la base directement sur la carte SD.
 */
object DatabaseLocation {
    private const val PREFS = "orhun_db_location"
    private const val KEY_LOCATION = "db_location"
    private const val KEY_LAST_MOVE_AT = "db_last_move_at"
    private const val DB_SUBDIR = "database"

    const val INTERNAL = "internal"
    const val SD = "sd"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun location(context: Context): String =
        prefs(context).getString(KEY_LOCATION, INTERNAL) ?: INTERNAL

    fun setLocation(context: Context, location: String) {
        prefs(context).edit().putString(KEY_LOCATION, if (location == SD) SD else INTERNAL).apply()
    }

    /** Date du dernier déplacement réel de la base (0 si aucun). */
    fun lastMoveAt(context: Context): Long = prefs(context).getLong(KEY_LAST_MOVE_AT, 0L)

    fun markMoved(context: Context, at: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_MOVE_AT, at).apply()
    }

    /** Dossier externe de l'application sur la carte SD amovible, ou null si absente. */
    fun sdRoot(context: Context): File? = runCatching {
        val app = context.applicationContext
        val internal = app.getExternalFilesDir(null)?.absolutePath
        val dirs = app.getExternalFilesDirs(null).filterNotNull()
        val secondary = dirs.firstOrNull { it.absolutePath != internal } ?: return@runCatching null
        val ready = if (secondary.exists()) true else runCatching { secondary.mkdirs() }.getOrDefault(false)
        if (ready && secondary.canWrite()) secondary else null
    }.getOrNull()

    fun sdDatabaseDir(context: Context): File? =
        sdRoot(context)?.let { File(it, DB_SUBDIR).apply { if (!exists()) runCatching { mkdirs() } } }

    fun internalDatabaseDir(context: Context): File {
        val dir = context.applicationContext.getDatabasePath(DatabaseCipher.DB_NAME).parentFile
            ?: File(context.applicationContext.filesDir, "databases")
        runCatching { dir.mkdirs() }
        return dir
    }

    /** Dossier effectif de la base. Repli interne si la carte SD est absente. */
    fun dataDir(context: Context): File {
        if (location(context) == SD) {
            sdDatabaseDir(context)?.let { return it }
        }
        val dir = internalDatabaseDir(context)
        runCatching { dir.mkdirs() }
        return dir
    }

    /** Fichier de base pour [name] dans l'emplacement actif. */
    fun databaseFile(context: Context, name: String = DatabaseCipher.DB_NAME): File =
        File(dataDir(context), name)

    fun isUsingSd(context: Context): Boolean =
        location(context) == SD && sdDatabaseDir(context) != null

    /** Vrai si des fichiers de base existent dans [dir]. */
    fun hasDatabaseFiles(dir: File?): Boolean {
        if (dir == null || !dir.isDirectory) return false
        return dir.listFiles()?.any { it.isFile && (it.name.startsWith(DatabaseCipher.DB_NAME) || it.name.endsWith(".db")) } == true
    }

    /**
     * Vrai si l'utilisateur a choisi la carte SD mais que la carte (ou la base dessus)
     * est absente. L'application ne doit pas ouvrir silencieusement une base interne vide.
     */
    fun sdDatabaseMissing(context: Context): Boolean {
        if (location(context) != SD) return false
        val sdDir = sdDatabaseDir(context) ?: return true
        return !hasDatabaseFiles(sdDir)
    }

    /**
     * Contexte dont getDatabasePath(name) pointe dans le dossier SQLCipher actif
     * (interne ou carte SD). Room l'utilise pour ouvrir la base au bon endroit.
     */
    fun openContext(context: Context): Context {
        val app = context.applicationContext
        val dir = dataDir(app)
        runCatching { dir.mkdirs() }
        return object : ContextWrapper(app) {
            override fun getDatabasePath(name: String): File = File(dir, name)
        }
    }
}
