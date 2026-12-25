package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.ui.deleteNoteInkFiles
import java.io.File

/**
 * Supprime les fichiers d'une note supprimée définitivement : images, vocaux/musiques,
 * dessins et PDF partagé en cache. Les fichiers absents ou hors du stockage privé
 * de l'app sont ignorés.
 */
fun deleteNoteFiles(context: Context, note: NoteEntity) {
    val app = context.applicationContext
    deleteNoteImageFiles(app, note.imagePaths)
    deleteNoteAudioFiles(app, note.audioPaths)
    deleteNoteInkFiles(app, note.inkPaths)
    deleteCachedNotePdf(app, note.title)
}

/** Fichier PDF d'une note partagée, dans le dossier cache `note_share`. */
fun sharedNotePdfFile(context: Context, title: String): File {
    val safeTitle = title.trim().ifEmpty { "note" }
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .take(60)
    return File(File(context.cacheDir, "note_share"), "$safeTitle.pdf")
}

/** Supprime le PDF partagé en cache d'une note (suppression définitive ou changement de titre). */
fun deleteCachedNotePdf(context: Context, title: String) {
    runCatching {
        val dir = File(context.cacheDir, "note_share")
        val file = sharedNotePdfFile(context, title)
        val allowed = file.canonicalPath.startsWith(dir.canonicalPath)
        if (allowed && file.isFile) file.delete()
    }
}

/** Supprime les images d'une note (chemins séparés par des retours à la ligne). */
fun deleteNoteImageFiles(context: Context, imagePaths: String) {
    val app = context.applicationContext
    val dir = runCatching { StorageManager.noteImagesDir(app) }
        .getOrElse { File(app.filesDir, StorageManager.NOTE_IMAGES_KIND) }
    deleteNoteStoredFiles(app, imagePaths, dir, StorageManager.NOTE_IMAGES_KIND)
}

/** Supprime les vocaux et musiques d'une note (noms séparés par des retours à la ligne). */
fun deleteNoteAudioFiles(context: Context, audioPaths: String) {
    val app = context.applicationContext
    val dir = runCatching { StorageManager.noteAudioDir(app) }
        .getOrElse { File(app.filesDir, StorageManager.NOTE_AUDIO_KIND) }
    deleteNoteStoredFiles(app, audioPaths, dir, StorageManager.NOTE_AUDIO_KIND)
}

private fun deleteNoteStoredFiles(context: Context, rawPaths: String, dir: File, kind: String) {
    if (rawPaths.isBlank()) return
    rawPaths.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
        runCatching {
            val candidates = if (File(name).isAbsolute) {
                listOf(File(name))
            } else {
                listOf(File(dir, name), File(context.filesDir, "$kind/$name"))
            }
            candidates.forEach { file ->
                val canonical = file.canonicalPath
                val allowed = canonical.startsWith(dir.canonicalPath) ||
                    canonical.startsWith(context.filesDir.canonicalPath)
                if (allowed && file.isFile) file.delete()
            }
        }
    }
}
