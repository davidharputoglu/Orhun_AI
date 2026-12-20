package com.harputoglu.orhun.util

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

/** Résultat de recherche de fichier local. */
data class FileHit(val name: String, val path: String, val sizeBytes: Long, val mime: String)

/** Recherche locale de fichiers par nom (MediaStore), sans quitter l'appareil. */
object FileSearch {
    fun search(context: Context, query: String, limit: Int = 20): List<FileHit> {
        val q = query.trim()
        if (q.isEmpty() || limit <= 0) return emptyList()
        val hits = ArrayList<FileHit>()
        runCatching {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.MIME_TYPE
            )
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$q%")
            val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            context.contentResolver.query(collection, projection, selection, args, sort)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                while (cursor.moveToNext() && hits.size < limit) {
                    val name = cursor.getString(nameCol)
                    if (name.isNullOrBlank()) continue
                    val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
                    val mime = if (cursor.isNull(mimeCol)) "" else (cursor.getString(mimeCol) ?: "")
                    val id = cursor.getLong(idCol)
                    hits.add(
                        FileHit(
                            name = name,
                            path = ContentUris.withAppendedId(collection, id).toString(),
                            sizeBytes = size,
                            mime = mime
                        )
                    )
                }
            }
        }
        return hits
    }
}
