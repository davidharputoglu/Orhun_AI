package com.harputoglu.orhun.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

/**
 * Partage de fichiers avec les applications tierces.
 * Utilise le FileProvider `${applicationId}.files` (déclaré dans le manifeste) et
 * `Intent.ACTION_SEND` avec autorisation temporaire de lecture.
 */
object FileSharing {

    fun authority(context: Context): String = context.packageName + ".files"

    fun uriFor(context: Context, file: File): Uri? = runCatching {
        FileProvider.getUriForFile(context, authority(context), file)
    }.getOrNull()

    fun mimeFor(context: Context, uri: Uri, name: String? = null): String {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!fromResolver.isNullOrBlank()) return fromResolver
        val ext = (name ?: uri.lastPathSegment.orEmpty()).substringAfterLast('.', "").lowercase()
        return runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "*/*"
    }

    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "fichier"
    }

    /** Partage un fichier local via FileProvider. */
    fun shareFile(
        context: Context,
        file: File,
        mime: String? = null,
        app: String = PreferredApps.SYSTEM,
        title: String? = null
    ): Boolean {
        if (!file.exists() || !file.isFile) return false
        val uri = uriFor(context, file) ?: return false
        return shareContentUri(context, uri, mime ?: mimeFor(context, uri, file.name), app, title)
    }

    /** Partage un contenu choisi (URI de document, image, etc.). */
    fun shareContentUri(
        context: Context,
        uri: Uri,
        mime: String? = null,
        app: String = PreferredApps.SYSTEM,
        title: String? = null
    ): Boolean {
        val appSafe = PreferredApps.normalizeFileApp(app)
        val type = mime ?: mimeFor(context, uri)
        val send = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "fichier", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pkg = PreferredApps.packageFor(appSafe)
        if (pkg != null && SystemController.isPackageInstalled(context, pkg)) {
            val direct = Intent(send).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(direct) }.isSuccess) return true
        }
        val chooser = Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { context.startActivity(chooser) }.isSuccess
    }

    /** Partage un fichier désigné par son chemin (chemin interne ou externe lisible). */
    fun sharePath(
        context: Context,
        path: String,
        mime: String? = null,
        app: String = PreferredApps.SYSTEM,
        title: String? = null
    ): Boolean {
        val clean = path.trim()
        if (clean.isEmpty()) return false
        if (clean.startsWith("content://")) {
            return shareContentUri(context, Uri.parse(clean), mime, app, title)
        }
        val file = File(if (clean.startsWith("file://")) Uri.parse(clean).path.orEmpty() else clean)
        return shareFile(context, file, mime, app, title)
    }
}
