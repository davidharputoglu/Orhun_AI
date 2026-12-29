package com.harputoglu.orhun.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.NoteVersionEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.DocumentExporter
import com.harputoglu.orhun.util.FileSharing
import com.harputoglu.orhun.util.InstalledApps
import com.harputoglu.orhun.util.OrkhonRunes
import com.harputoglu.orhun.util.RichMarker
import com.harputoglu.orhun.util.RichStyle
import com.harputoglu.orhun.util.RichText
import com.harputoglu.orhun.util.YouTubeApps
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.util.deleteCachedNotePdf
import com.harputoglu.orhun.util.deleteNoteFiles
import com.harputoglu.orhun.util.sharedNotePdfFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val MODE_ACTIVE = 0
private const val MODE_ARCHIVED = 1
private const val MODE_TRASH = 2
private const val TRASH_RETENTION_MS = 30L * 24 * 3600 * 1000
internal const val NOTE_IMAGES_DIR = "note_images"

/** Séparateur entre les pages d'une note (saut de page). */
private const val NOTE_PAGE_SEPARATOR = '\u000C'

private fun splitNotePages(content: String): List<String> =
    content.split(NOTE_PAGE_SEPARATOR).ifEmpty { listOf("") }

// Papier parchemin : encres brunes, feuilles claires au centre et plus foncées sur les bords.
private val InkBrown = Color(0xFF3B2A18)
private val InkBrownSoft = Color(0xFF6E5438)
private val ParchmentLine = Color(0xFFB99A6B)
private val ParchmentLight = Color(0xFFFBF2E0)
private val ParchmentBase = Color(0xFFF0DFBE)
private val ParchmentEdge = Color(0xFFD8BE90)

private val ParchmentScheme = lightColorScheme(
    primary = Color(0xFF6B4423),
    onPrimary = Color(0xFFFFF6E3),
    primaryContainer = Color(0xFFE8D2A8),
    onPrimaryContainer = InkBrown,
    secondary = Color(0xFF8A5A2B),
    onSecondary = Color(0xFFFFF6E3),
    secondaryContainer = Color(0xFFE8D2A8),
    onSecondaryContainer = InkBrown,
    tertiary = Color(0xFF8A5A2B),
    background = ParchmentBase,
    onBackground = InkBrown,
    surface = ParchmentLight,
    onSurface = InkBrown,
    surfaceVariant = ParchmentBase,
    onSurfaceVariant = InkBrownSoft,
    surfaceContainer = ParchmentBase,
    surfaceContainerLow = ParchmentLight,
    surfaceContainerLowest = ParchmentLight,
    surfaceContainerHigh = ParchmentLight,
    surfaceContainerHighest = ParchmentBase,
    outline = ParchmentLine,
    outlineVariant = ParchmentLine.copy(alpha = 0.5f),
    error = Color(0xFFB3261E)
)

/** Police manuscrite libre Caveat (OFL) pour les notes. */
private val NoteHandwritingFont = FontFamily(Font(R.font.caveat))

/** Police des runes vieux-turques (Noto Sans Old Turkic). */
private val NoteRuneFont = FontFamily(Font(R.font.noto_sans_old_turkic))

/** Couleurs d'une feuille de vieux papier : centre clair, bords plus foncés, taches et lignes. */
private data class ParchmentPalette(
    val light: Color,
    val base: Color,
    val edge: Color,
    val stain: Color,
    val line: Color
)

private val ParchmentPalettes = listOf(
    ParchmentPalette(Color(0xFFFBF2E0), Color(0xFFF0DFBE), Color(0xFFD8BE90), Color(0xFFB7935B), Color(0xFFB99A6B)),
    ParchmentPalette(Color(0xFFF9EDCC), Color(0xFFECD7A9), Color(0xFFD1B174), Color(0xFFAD8648), Color(0xFFB49158)),
    ParchmentPalette(Color(0xFFF5E8D7), Color(0xFFE6D2B8), Color(0xFFC9AB89), Color(0xFFA8805A), Color(0xFFAE906E)),
    ParchmentPalette(Color(0xFFF6F0DB), Color(0xFFE8DDBB), Color(0xFFCCB986), Color(0xFFA89558), Color(0xFFB4A16E)),
    ParchmentPalette(Color(0xFFF8E9DA), Color(0xFFEAD4BB), Color(0xFFCFAF8B), Color(0xFFAA835D), Color(0xFFB58F6A)),
    ParchmentPalette(Color(0xFFF0E7D4), Color(0xFFDFD2B7), Color(0xFFC2AF8C), Color(0xFF9B8566), Color(0xFFA99675))
)

/**
 * Feuille de vieux papier / parchemin dessinée. Chaque page ([pageSeed]) a sa propre
 * teinte, ses taches, ses plis et ses lignes : deux pages ne se ressemblent pas.
 */
private fun Modifier.parchmentPaper(ruled: Boolean, pageSeed: Int = 0): Modifier = drawBehind {
    val palette = ParchmentPalettes[Math.floorMod(pageSeed, ParchmentPalettes.size)]
    val rng = java.util.Random(pageSeed * 7349L + 41L)
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(palette.light, palette.base, palette.edge),
            center = Offset(w * (0.3f + rng.nextFloat() * 0.4f), h * (0.25f + rng.nextFloat() * 0.35f)),
            radius = maxOf(w, h) * (0.72f + rng.nextFloat() * 0.28f)
        )
    )
    // Zones plus foncées, différentes sur chaque page.
    repeat(4 + rng.nextInt(4)) {
        val cx = rng.nextFloat() * w
        val cy = rng.nextFloat() * h
        val rx = w * (0.06f + rng.nextFloat() * 0.16f)
        val ry = rx * (0.45f + rng.nextFloat() * 0.6f)
        drawOval(
            color = palette.stain.copy(alpha = 0.03f + rng.nextFloat() * 0.05f),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2f, ry * 2f)
        )
    }
    // Petites taches de rousseur du vieux papier.
    repeat(8 + rng.nextInt(7)) {
        drawCircle(
            color = palette.stain.copy(alpha = 0.08f + rng.nextFloat() * 0.14f),
            radius = 1.2.dp.toPx() + rng.nextFloat() * 2.6.dp.toPx(),
            center = Offset(rng.nextFloat() * w, rng.nextFloat() * h)
        )
    }
    // Un ou deux plis, avec une ombre claire à côté.
    repeat(1 + rng.nextInt(2)) {
        val horizontal = rng.nextBoolean()
        val pos = (if (horizontal) h else w) * (0.18f + rng.nextFloat() * 0.64f)
        val drift = (rng.nextFloat() - 0.5f) * 0.12f
        val stroke = (0.8f + rng.nextFloat() * 0.8f).dp.toPx()
        val dark = palette.stain.copy(alpha = 0.10f + rng.nextFloat() * 0.10f)
        val light = palette.light.copy(alpha = 0.18f)
        if (horizontal) {
            drawLine(dark, Offset(0f, pos), Offset(w, pos + h * drift), stroke)
            drawLine(light, Offset(0f, pos + stroke), Offset(w, pos + h * drift + stroke), stroke * 0.6f)
        } else {
            drawLine(dark, Offset(pos, 0f), Offset(pos + w * drift, h), stroke)
            drawLine(light, Offset(pos + stroke, 0f), Offset(pos + w * drift + stroke, h), stroke * 0.6f)
        }
    }
    // Bords irrégulièrement plus foncés.
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(palette.edge.copy(alpha = 0.20f), Color.Transparent, palette.edge.copy(alpha = 0.15f)),
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )
    if (ruled) {
        val step = 34.dp.toPx() + (rng.nextFloat() - 0.5f) * 4.dp.toPx()
        var y = 50.dp.toPx() + rng.nextFloat() * 12.dp.toPx()
        val lineAlpha = 0.15f + rng.nextFloat() * 0.12f
        while (y < h) {
            drawLine(
                color = palette.line.copy(alpha = lineAlpha),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = (0.7f + rng.nextFloat() * 0.6f).dp.toPx()
            )
            y += step
        }
    }
    drawRect(
        color = palette.line.copy(alpha = 0.35f + rng.nextFloat() * 0.25f),
        style = Stroke(width = (1.2f + rng.nextFloat() * 1.6f).dp.toPx())
    )
}

private fun shareText(context: Context, title: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, if (title.isBlank()) content else "$title\n\n$content")
    }
    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
}

/** Ouvre un lien YouTube dans l'application YouTube ou dans le navigateur. */
private fun openYouTubeLink(context: Context, url: String) {
    if (url.isBlank()) return
    val app = YouTubeApps.candidates(InstalledApps.launchable(context)).firstOrNull()
    val opened = (app != null && YouTubeApps.openMedia(context, app.packageName, url, url)) ||
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.isSuccess
    if (!opened) {
        Toast.makeText(context, R.string.notes2_youtube_open_failed, Toast.LENGTH_SHORT).show()
    }
}

private data class NoteShareBundle(
    val ink: Map<Int, NoteInkDrawing>,
    val imagePaths: List<String>,
    val youTubeUrls: List<String>,
    val audioNames: List<String>
)

/**
 * Partage une note. S'il y a un texte stylé ou coloré, un dessin au doigt, une image jointe,
 * une vidéo YouTube ou un audio (vocal/musique), un PDF (tout le contenu de la note) est
 * partagé en fichier. Sinon, le texte simple est partagé comme avant.
 */
private suspend fun shareNote(context: Context, note: NoteEntity) {
    val loaded = withContext(Dispatchers.IO) {
        val ink = loadNoteInk(context, note.inkPaths)
        val imagePaths = runCatching {
            val dir = StorageManager.noteImagesDir(context)
            note.imagePaths.split('\n')
                .filter { it.isNotBlank() }
                .map { File(dir, it) }
                .filter { it.exists() }
                .map { it.absolutePath }
        }.getOrDefault(emptyList())
        val youTubeUrls = note.youtubeUrls.split('\n').filter { it.isNotBlank() }
        val audioNames = note.audioPaths.split('\n').filter { it.isNotBlank() }
        NoteShareBundle(ink, imagePaths, youTubeUrls, audioNames)
    }
    val ink = loaded.ink
    val imagePaths = loaded.imagePaths
    val youTubeUrls = loaded.youTubeUrls
    val audioNames = loaded.audioNames
    val rawPages = splitNotePages(note.content)
    val parsedPages = rawPages.map { RichText.parse(it) }
    val hasStyles = parsedPages.any { it.spans.isNotEmpty() }
    if (!hasStyles && ink.values.none { it.strokes.isNotEmpty() } && imagePaths.isEmpty() && youTubeUrls.isEmpty() && audioNames.isEmpty()) {
        shareText(context, note.title, RichText.plainText(note.content))
        return
    }
    val pages = parsedPages.map { it.text }
    val inkPages = pages.indices.map { ink[it]?.strokes ?: emptyList() }
    val inkAspects = pages.indices.mapNotNull { index -> ink[index]?.let { index to it.aspectRatio } }.toMap()
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = DocumentExporter.buildNotePdf(
                context = context,
                title = note.title,
                pages = pages,
                inkPages = inkPages,
                imagePaths = imagePaths,
                youTubeUrls = youTubeUrls,
                inkAspects = inkAspects,
                audioNames = audioNames,
                styledPages = rawPages
            )
            val dir = File(context.cacheDir, "note_share").apply { mkdirs() }
            sharedNotePdfFile(context, note.title).apply { writeBytes(bytes) }
        }.getOrNull()
    }
    val shared = file != null && FileSharing.shareFile(
        context,
        file,
        mime = "application/pdf",
        title = note.title
    )
    if (!shared) shareText(context, note.title, RichText.plainText(note.content))
}

/** Copie une image choisie ou partagée dans le dossier privé des notes ; retourne son nom de fichier. */
internal fun copyImageToNoteDir(context: Context, uri: Uri): String? = runCatching {
    if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) return null
    val dir = com.harputoglu.orhun.util.StorageManager.noteImagesDir(context).apply { mkdirs() }
    val mime = context.contentResolver.getType(uri).orEmpty()
    val ext = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        else -> "jpg"
    }
    val name = "img_${UUID.randomUUID()}.$ext"
    val out = File(dir, name)
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { output -> input.copyTo(output) }
    } ?: return@runCatching null
    name
}.getOrNull()

/** Nom lisible d'un fichier choisi via le sélecteur Android (ou d'un fichier local file://). */
private fun queryDisplayName(context: Context, uri: Uri): String? {
    if (uri.scheme == "file") return uri.lastPathSegment?.let { File(it).name }
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

/** Extension sans risque pour un nom de fichier importé (toutes extensions acceptées). */
private fun safeAudioExtension(displayName: String): String {
    val ext = displayName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(8)
    return ext.ifBlank { "bin" }
}

/** Base de nom de fichier nettoyée (lettres, chiffres, tiret, underscore ; 60 caractères max). */
private fun sanitizeAudioBase(displayName: String): String =
    displayName.substringBeforeLast('.', displayName).trim()
        .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
        .trim('_')
        .take(60)
        .ifBlank { "audio" }

/** Vérifie que le lecteur du téléphone sait lire le fichier. */
private fun isPlayableAudio(file: File): Boolean = runCatching {
    val player = MediaPlayer()
    try {
        player.setDataSource(file.absolutePath)
        player.prepare()
        true
    } finally {
        runCatching { player.release() }
    }
}.getOrDefault(false)

/** Copie un fichier audio choisi (musique, vocal, toutes extensions) dans le dossier privé des audios de notes. */
internal fun importNoteAudioFile(context: Context, uri: Uri): String? = runCatching {
    if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) return null
    val dir = StorageManager.noteAudioDir(context).apply { mkdirs() }
    val display = queryDisplayName(context, uri)?.takeIf { it.isNotBlank() } ?: "audio_${System.currentTimeMillis()}"
    val ext = safeAudioExtension(display)
    val base = sanitizeAudioBase(display)
    var name = "$base.$ext"
    if (File(dir, name).exists()) name = "${base}_${UUID.randomUUID().toString().take(6)}.$ext"
    val out = File(dir, name)
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { output -> input.copyTo(output) }
    } ?: return@runCatching null
    if (!isPlayableAudio(out)) {
        runCatching { out.delete() }
        return@runCatching null
    }
    name
}.getOrNull()

/** Copie un son choisi comme son de tourne-page dans le dossier privé (un seul son personnalisé à la fois). */
internal fun importPageSound(context: Context, uri: Uri): String? = runCatching {
    if (com.harputoglu.orhun.util.IncognitoWriteGate.isIncognito(context)) return null
    val dir = StorageManager.noteSoundDir(context).apply { mkdirs() }
    val display = queryDisplayName(context, uri)?.takeIf { it.isNotBlank() } ?: "son"
    val ext = safeAudioExtension(display)
    val tmp = File(dir, "page_sound_tmp.$ext")
    context.contentResolver.openInputStream(uri)?.use { input ->
        tmp.outputStream().use { output -> input.copyTo(output) }
    } ?: return@runCatching null
    if (!isPlayableAudio(tmp)) {
        runCatching { tmp.delete() }
        return@runCatching null
    }
    val target = File(dir, "page_sound.$ext")
    if (target.exists()) runCatching { target.delete() }
    if (!tmp.renameTo(target)) {
        runCatching { tmp.delete() }
        return@runCatching null
    }
    // Supprime les anciens sons personnalisés (autres extensions).
    dir.listFiles()?.forEach { f ->
        if (f.name.startsWith("page_sound.") && f.name != target.name) runCatching { f.delete() }
    }
    target.name
}.getOrNull()

/** Charge le son de tourne-page : son personnalisé s'il existe, sinon le son d'origine. */
private fun loadPageSound(context: Context, name: String): MediaPlayer? {
    val custom = name.takeIf { it.isNotBlank() }?.let { File(StorageManager.noteSoundDir(context), it) }
    if (custom != null && custom.exists()) {
        val player = runCatching {
            MediaPlayer().apply {
                setDataSource(custom.absolutePath)
                prepare()
            }
        }.getOrNull()
        if (player != null) return player
    }
    return runCatching { MediaPlayer.create(context, R.raw.page_turn) }.getOrNull()
}

/** Vrai si l'appareil a un vrai sélecteur de fichiers système (DocumentsUI), pas un écran factice de TV. */
private fun hasSystemFilePicker(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val resolved = runCatching {
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrNull() ?: return false
    val info = resolved.activityInfo ?: return false
    if (info.packageName.contains("frameworkpackagestubs") || info.name.contains("DocumentsStub")) return false
    return true
}

/** Un fichier audio trouvé sur l'appareil (sélecteur de secours quand DocumentsUI manque, par exemple sur TV). */
private data class AudioChoice(val uri: Uri, val name: String)

/** Liste les fichiers audio indexés par Android (musique, vocaux, sons). */
private fun queryAudioChoices(context: Context): List<AudioChoice> {
    val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME)
    fun read(uri: Uri, sort: String?): List<AudioChoice> {
        val found = mutableListOf<AudioChoice>()
        context.contentResolver.query(uri, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            while (cursor.moveToNext() && found.size < 100) {
                val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                found.add(AudioChoice(ContentUris.withAppendedId(uri, cursor.getLong(idCol)), name))
            }
        }
        return found
    }
    fun readFiles(volume: String): List<AudioChoice> {
        val filesUri = MediaStore.Files.getContentUri(volume)
        val found = mutableListOf<AudioChoice>()
        context.contentResolver.query(
            filesUri,
            arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?",
            arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString()),
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            while (cursor.moveToNext() && found.size < 100) {
                val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                found.add(AudioChoice(ContentUris.withAppendedId(filesUri, cursor.getLong(idCol)), name))
            }
        }
        return found
    }
    // Plusieurs pistes selon l'appareil : volume primaire explicite, volume externe, table des fichiers.
    val attempts: List<() -> List<AudioChoice>> = listOf(
        { read(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), "${MediaStore.Audio.Media.DATE_MODIFIED} DESC") },
        { read(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), null) },
        { read(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null) },
        { readFiles(MediaStore.VOLUME_EXTERNAL_PRIMARY) },
        { readFiles(MediaStore.VOLUME_EXTERNAL) }
    )
    for (attempt in attempts) {
        runCatching { attempt() }.onSuccess { if (it.isNotEmpty()) return it }
    }
    // Repli : parcourt les dossiers publics (Téléchargements, Musique, Documents).
    return scanPublicAudioFolders()
}

/** Extensions audio courantes lues par Android (les formats rares comme wma ou ape sont ignorés). */
private val AUDIO_FILE_EXTENSIONS = setOf(
    "mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "wave", "flac",
    "amr", "awb", "mid", "midi", "xmf", "mxmf", "3gp", "3gpp", "mp4", "m4v",
    "mkv", "webm", "mka"
)

/** Liste les fichiers audio des dossiers publics, du plus récent au plus ancien. */
private fun scanPublicAudioFolders(): List<AudioChoice> {
    val base = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrNull() ?: return emptyList()
    val dirs = listOf(
        File(base, android.os.Environment.DIRECTORY_DOWNLOADS),
        File(base, android.os.Environment.DIRECTORY_MUSIC),
        File(base, android.os.Environment.DIRECTORY_DOCUMENTS),
        File(base, "Orhun")
    )
    val found = mutableListOf<AudioChoice>()
    dirs.forEach { dir ->
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0 && f.extension.lowercase() in AUDIO_FILE_EXTENSIONS) {
                    found.add(AudioChoice(Uri.fromFile(f), f.name))
                }
            }
        }
    }
    return found.distinctBy { it.uri }.sortedBy { it.name.lowercase() }.take(100)
}

/** Durée d'un fichier audio en millisecondes (0 si inconnue). */
private fun audioDurationMs(file: File): Long = runCatching {
    if (!file.exists()) return@runCatching 0L
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } finally {
        runCatching { retriever.release() }
    }
}.getOrDefault(0L)

/** Durée lisible au format m:ss (par exemple 0:07 ou 2:05). */
private fun formatAudioDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return String.format(java.util.Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

/** Enregistre l'ancienne version d'une note (historique illimité). */
private suspend fun recordNoteVersion(old: NoteEntity) {
    runCatching {
        val vDao = OrhunApp.database.noteVersionDao()
        vDao.insert(
            NoteVersionEntity(
                noteId = old.id,
                title = old.title,
                content = old.content,
                imagePaths = old.imagePaths,
                savedAt = System.currentTimeMillis()
            )
        )
    }
}

/** Rendu formaté du mini-formatage des notes (**gras**, *italique*, __souligné__, couleurs). */
@Composable
fun RichTextView(
    source: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    fontFamily: FontFamily? = null
) {
    val doc = remember(source) { RichText.parse(source) }
    val annotated = remember(doc) {
        buildAnnotatedString {
            append(doc.text)
            doc.spans.forEach { span ->
                val start = span.start.coerceIn(0, doc.text.length)
                val end = span.end.coerceIn(start, doc.text.length)
                if (end <= start) return@forEach
                val spanStyle = when (span.style) {
                    RichStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                    RichStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                    RichStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
                    else -> SpanStyle(color = Color(span.style.argb))
                }
                addStyle(spanStyle, start, end)
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = if (fontFamily != null) style.copy(fontFamily = fontFamily) else style,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
fun NotesScreen(
    startNewNote: Boolean = false,
    onNewNoteStarted: () -> Unit = {}
) {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()
    val prefs = remember { UserPreferences(context) }
    val profileId = prefs.activeProfileId

    var mode by rememberSaveable { mutableIntStateOf(MODE_ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<NoteEntity?>(null) }

    // Ouverture directe de l'éditeur sur une nouvelle note (accueil TV, note rapide).
    LaunchedEffect(startNewNote) {
        if (startNewNote) {
            editing = null
            editorOpen = true
            onNewNoteStarted()
        }
    }

    val active by remember(profileId) { dao.getActiveNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val archived by remember(profileId) { dao.getArchivedNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val trash by remember(profileId) { dao.getTrashNotesForProfile(profileId) }
        .collectAsState(initial = emptyList())
    val searchResults by remember(profileId, query) { dao.searchNotesForProfile(profileId, query) }
        .collectAsState(initial = emptyList())

    fun blockedEdit(): Boolean {
        if (!prefs.incognito) return false
        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
        return true
    }

    LaunchedEffect(Unit) {
        if (!prefs.incognito) {
            withContext(Dispatchers.IO) {
                val cutoff = System.currentTimeMillis() - TRASH_RETENTION_MS
                dao.getTrashNotesBefore(cutoff).forEach { deleteNoteFiles(context, it) }
                dao.purgeTrashBefore(cutoff)
            }
        }
    }

    MaterialTheme(colorScheme = ParchmentScheme) {
    CompositionLocalProvider(LocalContentColor provides InkBrown) {
    if (editorOpen) {
        NoteEditor(
            note = editing,
            profileId = profileId,
            onClose = {
                editorOpen = false
                editing = null
            }
        )
    } else {
        val notes = when {
            mode == MODE_ACTIVE && query.isNotBlank() -> searchResults
            mode == MODE_ARCHIVED -> archived
            mode == MODE_TRASH -> trash
            else -> active
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .parchmentPaper(ruled = false)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.notes_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = NoteHandwritingFont,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    editing = null
                    editorOpen = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.notes_new))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (mode == MODE_ACTIVE) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.notes_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == MODE_ACTIVE,
                    onClick = { mode = MODE_ACTIVE },
                    label = { Text(stringResource(R.string.notes_filter_active)) }
                )
                FilterChip(
                    selected = mode == MODE_ARCHIVED,
                    onClick = { mode = MODE_ARCHIVED },
                    label = { Text(stringResource(R.string.notes_filter_archived)) }
                )
                FilterChip(
                    selected = mode == MODE_TRASH,
                    onClick = { mode = MODE_TRASH },
                    label = { Text(stringResource(R.string.notes_filter_trash)) }
                )
            }
            if (mode == MODE_TRASH) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.notes_trash_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (trash.isNotEmpty()) {
                        TextButton(onClick = {
                            if (!blockedEdit()) {
                                scope.launch(Dispatchers.IO) {
                                    dao.getAllTrashNotes().forEach { deleteNoteFiles(context, it) }
                                    dao.emptyTrash()
                                }
                            }
                        }) {
                            Text(stringResource(R.string.notes_empty_trash))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (notes.isEmpty()) {
                Text(
                    text = stringResource(
                        if (mode == MODE_TRASH) R.string.notes_trash_empty else R.string.notes_empty
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            inTrash = mode == MODE_TRASH,
                            onClick = {
                                editing = note
                                editorOpen = true
                            },
                            onTogglePin = {
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(
                                            note.copy(
                                                isPinned = !note.isPinned,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            },
                            onToggleArchive = {
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(
                                            note.copy(
                                                isArchived = !note.isArchived,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            },
                            onDelete = {
                                if (!blockedEdit()) {
                                    if (mode == MODE_TRASH) {
                                        noteToDelete = note
                                    } else {
                                        scope.launch(Dispatchers.IO) {
                                            dao.updateNote(note.copy(deletedAt = System.currentTimeMillis()))
                                        }
                                    }
                                }
                            },
                            onRestore = {
                                if (!blockedEdit()) {
                                    scope.launch(Dispatchers.IO) {
                                        dao.updateNote(note.copy(deletedAt = null))
                                    }
                                }
                            },
                            onShare = {
                                scope.launch { shareNote(context, note) }
                            }
                        )
                    }
                }
            }
        }
    }

    noteToDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text(stringResource(R.string.notes_delete_forever)) },
            text = { Text(stringResource(R.string.notes_confirm_delete)) },
            confirmButton = {
                TextButton(onClick = {
                    if (!blockedEdit()) {
                        scope.launch(Dispatchers.IO) {
                            deleteNoteFiles(context, note)
                            dao.deleteNote(note)
                        }
                        noteToDelete = null
                    }
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    }
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    inTrash: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onShare: () -> Unit
) {
    val preview = remember(note.content) { RichText.plainText(note.content.replace(NOTE_PAGE_SEPARATOR, ' ')) }
    val previewFont = if (OrkhonRunes.containsOrkhon(preview)) NoteRuneFont else NoteHandwritingFont
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !inTrash) { onClick() },
        colors = CardDefaults.cardColors(containerColor = ParchmentLight.copy(alpha = 0.94f)),
        border = BorderStroke(1.dp, ParchmentLine.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = NoteHandwritingFont,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.isPinned) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = stringResource(R.string.notes_pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = preview,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = previewFont,
                        fontSize = if (previewFont == NoteRuneFont) 24.sp else 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val meta = buildString {
                append(note.category)
                if (note.tags.isNotBlank()) append(" • ").append(note.tags)
                val imageCount = note.imagePaths.split('\n').count { it.isNotBlank() }
                if (imageCount > 0) append(" • ").append(imageCount).append(" 🖼")
                val audioCount = note.audioPaths.split('\n').count { it.isNotBlank() }
                if (audioCount > 0) append(" • ").append(audioCount).append(" 🎤")
                if (note.inkPaths.isNotBlank()) append(" • ✍")
                append(" • ").append(formatDateTime(note.updatedAt))
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (inTrash) {
                    IconButton(onClick = onRestore) {
                        Icon(
                            Icons.Default.RestoreFromTrash,
                            contentDescription = stringResource(R.string.notes_restore)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.notes_delete_forever)
                        )
                    }
                } else {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = stringResource(R.string.notes_pin)
                        )
                    }
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            if (note.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = stringResource(
                                if (note.isArchived) R.string.notes_unarchive else R.string.notes_archive
                            )
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(R.string.notes_share)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.notes_delete)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(note: NoteEntity?, profileId: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { OrhunApp.database.noteDao() }
    val scope = rememberCoroutineScope()
    val prefs = remember { UserPreferences(context) }
    val isNew = note == null || note.id == 0L

    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    val pages = remember(note?.id) {
        mutableStateListOf<String>().apply { addAll(splitNotePages(note?.content ?: "")) }
    }
    var pageIndex by remember(note?.id) { mutableIntStateOf(0) }
    var contentField by remember(note?.id) {
        mutableStateOf(TextFieldValue(pages.first(), TextRange(pages.first().length)))
    }
    var category by remember(note?.id) { mutableStateOf(note?.category ?: "Général") }
    var tags by remember(note?.id) { mutableStateOf(note?.tags ?: "") }
    var pinned by remember(note?.id) { mutableStateOf(note?.isPinned ?: false) }
    var images by remember(note?.id) {
        mutableStateOf(note?.imagePaths?.split('\n')?.filter { it.isNotBlank() } ?: emptyList())
    }
    var audios by remember(note?.id) {
        mutableStateOf(note?.audioPaths?.split('\n')?.filter { it.isNotBlank() } ?: emptyList())
    }
    var youTubeUrls by remember(note?.id) {
        mutableStateOf(note?.youtubeUrls?.split('\n')?.filter { it.isNotBlank() } ?: emptyList())
    }
    val inkAspectByPage = remember(note?.id) { mutableStateMapOf<Int, Float>() }
    val inkByPage = remember(note?.id) {
        mutableStateMapOf<Int, List<NoteInkStroke>>().apply {
            val dir = runCatching { StorageManager.noteInkDir(context) }.getOrNull()
            if (dir != null) {
                parseInkMap(note?.inkPaths ?: "").forEach { (page, name) ->
                    runCatching {
                        val file = File(dir, name)
                        if (file.exists()) {
                            val drawing = decodeNoteInkDrawing(file.readText())
                            put(page, drawing.strokes)
                            inkAspectByPage[page] = drawing.aspectRatio
                        }
                    }
                }
            }
        }
    }
    var drawMode by remember(note?.id) { mutableStateOf(false) }
    val undoStack = remember(note?.id) { mutableStateListOf<String>() }
    val redoStack = remember(note?.id) { mutableStateListOf<String>() }
    var pageSoundName by remember { mutableStateOf(prefs.notePageSound) }
    var showExport by remember { mutableStateOf(false) }
    var showRunes by remember { mutableStateOf(false) }
    var showBraille by remember { mutableStateOf(false) }
    var showMorse by remember { mutableStateOf(false) }
    var showSign by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showYouTubeDialog by remember { mutableStateOf(false) }
    var youTubeInput by remember { mutableStateOf("") }

    val content = contentField.text
    val contentUsesRunes = OrkhonRunes.containsOrkhon(content)
    val contentFont = if (contentUsesRunes) NoteRuneFont else NoteHandwritingFont
    val fullContent = pages.joinToString(NOTE_PAGE_SEPARATOR.toString())
    val fullUsesRunes = OrkhonRunes.containsOrkhon(fullContent)
    val titleUsesRunes = OrkhonRunes.containsOrkhon(title)
    val allRunes = (fullContent.isNotBlank() || title.isNotBlank()) &&
        (fullContent.isBlank() || fullUsesRunes) &&
        (title.isBlank() || titleUsesRunes)

    // Tourne une page : la feuille visible pivote et se retire pour révéler la suivante.
    var turnFrom by remember { mutableStateOf("") }
    var turnFromPage by remember { mutableIntStateOf(0) }
    var turnDir by remember { mutableIntStateOf(1) }
    var pageTurn by remember { mutableIntStateOf(0) }
    val turnProgress = remember { Animatable(1f) }
    val pageSound = remember(pageSoundName) { loadPageSound(context, pageSoundName) }
    DisposableEffect(pageSound) { onDispose { runCatching { pageSound?.release() } } }
    LaunchedEffect(pageTurn) {
        if (pageTurn > 0) {
            turnProgress.snapTo(0f)
            runCatching {
                pageSound?.seekTo(0)
                pageSound?.start()
            }
            turnProgress.animateTo(1f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
        }
    }

    fun pushUndo() {
        undoStack.add(fullContent)
        redoStack.clear()
    }

    fun applyDocument(doc: String, keepPage: Int = pageIndex) {
        val parts = splitNotePages(doc)
        pages.clear()
        pages.addAll(parts)
        pageIndex = keepPage.coerceIn(0, pages.lastIndex)
        contentField = TextFieldValue(pages[pageIndex], TextRange(pages[pageIndex].length))
    }

    fun goToPage(target: Int) {
        if (target == pageIndex) return
        val from = pages[pageIndex]
        while (pages.size <= target) pages.add("")
        pages[pageIndex] = contentField.text
        turnDir = if (target > pageIndex) 1 else -1
        turnFrom = from
        turnFromPage = pageIndex
        pageIndex = target.coerceAtMost(pages.lastIndex)
        contentField = TextFieldValue(pages[pageIndex], TextRange(pages[pageIndex].length))
        undoStack.clear()
        redoStack.clear()
        pageTurn++
    }

    fun replaceContent(newText: String, selection: TextRange? = null) {
        if (newText != contentField.text) {
            pushUndo()
            pages[pageIndex] = newText
        }
        contentField = TextFieldValue(newText, selection ?: TextRange(newText.length))
    }

    fun applyMarker(marker: RichMarker) {
        val result = RichText.wrapSelection(
            contentField.text,
            contentField.selection.min,
            contentField.selection.max,
            marker
        )
        pushUndo()
        pages[pageIndex] = result.text
        contentField = TextFieldValue(
            result.text,
            TextRange(result.selectionStart, result.selectionEnd)
        )
    }

    /** Ajoute ou retire une case à cocher au début de la ligne du curseur. */
    fun toggleChecklist() {
        val text = contentField.text
        val caret = contentField.selection.min.coerceIn(0, text.length)
        val lineStart = if (caret == 0) 0 else {
            val nl = text.lastIndexOf('\n', caret - 1)
            if (nl < 0) 0 else nl + 1
        }
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val box = "☐ "
        val newText: String
        val delta: Int
        when {
            line.startsWith(box) -> {
                newText = text.removeRange(lineStart, lineStart + box.length)
                delta = -box.length
            }
            line.startsWith("☑ ") -> {
                newText = text.replaceRange(lineStart, lineStart + 2, box)
                delta = 0
            }
            else -> {
                newText = text.substring(0, lineStart) + box + text.substring(lineStart)
                delta = box.length
            }
        }
        val newCaret = (caret + delta).coerceIn(0, newText.length)
        replaceContent(newText, TextRange(newCaret))
    }

    fun undo() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(fullContent)
            applyDocument(undoStack.removeAt(undoStack.lastIndex))
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(fullContent)
            applyDocument(redoStack.removeAt(redoStack.lastIndex))
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (prefs.incognito) {
                Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    val name = withContext(Dispatchers.IO) { copyImageToNoteDir(context, uri) }
                    if (name != null) {
                        images = images + name
                    } else {
                        Toast.makeText(context, R.string.notes2_image_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var audioRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var playingAudio by remember { mutableStateOf<String?>(null) }
    var audioPaused by remember { mutableStateOf(false) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var audioDurations by remember(note?.id) { mutableStateOf<Map<String, Long>>(emptyMap()) }

    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            recordSeconds++
        }
    }

    // Lit la durée de chaque vocal ou musique pour l'afficher dans la liste.
    LaunchedEffect(audios) {
        val missing = audios.filter { it !in audioDurations }
        if (missing.isNotEmpty()) {
            val dir = StorageManager.noteAudioDir(context)
            val computed = withContext(Dispatchers.IO) {
                missing.associateWith { name -> audioDurationMs(File(dir, name)) }
            }
            audioDurations = audioDurations + computed
        }
    }

    fun stopAudio() {
        runCatching { audioPlayer?.stop() }
        runCatching { audioPlayer?.release() }
        audioPlayer = null
        playingAudio = null
        audioPaused = false
    }

    fun playAudio(name: String) {
        stopAudio()
        val file = File(StorageManager.noteAudioDir(context), name)
        if (!file.exists()) {
            Toast.makeText(context, R.string.notes2_audio_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val player = runCatching {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopAudio() }
                setOnErrorListener { _, _, _ -> stopAudio(); true }
                prepare()
                start()
            }
        }.getOrNull()
        if (player == null) {
            Toast.makeText(context, R.string.notes2_audio_failed, Toast.LENGTH_SHORT).show()
        } else {
            audioPlayer = player
            playingAudio = name
            audioPaused = false
        }
    }

    fun pauseAudio() {
        runCatching { audioPlayer?.pause() }
        audioPaused = true
    }

    fun resumeAudio() {
        runCatching { audioPlayer?.start() }
        audioPaused = false
    }

    fun stopRecording() {
        val rec = audioRecorder
        audioRecorder = null
        recording = false
        val file = recordFile
        recordFile = null
        if (rec != null) {
            val ok = runCatching { rec.stop() }.isSuccess
            runCatching { rec.release() }
            if (ok && file != null && file.length() > 0) {
                audios = audios + file.name
            } else {
                runCatching { file?.delete() }
            }
        }
    }

    fun startRecording() {
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        stopAudio()
        val file = File(StorageManager.noteAudioDir(context), "vocal_${System.currentTimeMillis()}.m4a")
        val rec = runCatching {
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(128000)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            r
        }.getOrNull()
        if (rec == null) {
            runCatching { file.delete() }
            Toast.makeText(context, R.string.notes2_audio_failed, Toast.LENGTH_SHORT).show()
            return
        }
        audioRecorder = rec
        recordFile = file
        recordSeconds = 0
        recording = true
    }

    val recordPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            Toast.makeText(context, R.string.notes2_audio_permission, Toast.LENGTH_SHORT).show()
        }
    }

    fun importChosenAudio(uri: Uri, forPage: Boolean) {
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                if (forPage) importPageSound(context, uri) else importNoteAudioFile(context, uri)
            }
            if (name == null) {
                Toast.makeText(context, R.string.notes2_audio_unsupported, Toast.LENGTH_SHORT).show()
            } else if (forPage) {
                prefs.notePageSound = name
                pageSoundName = name
                Toast.makeText(context, R.string.notes2_page_sound_saved, Toast.LENGTH_SHORT).show()
            } else {
                audios = audios + name
            }
        }
    }

    val pageSoundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importChosenAudio(uri, forPage = true)
    }

    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importChosenAudio(uri, forPage = false)
    }

    var audioPickerForPage by remember { mutableStateOf(false) }
    var showAudioChoices by remember { mutableStateOf(false) }
    var audioChoices by remember { mutableStateOf<List<AudioChoice>>(emptyList()) }

    val audioReadPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                audioChoices = withContext(Dispatchers.IO) { queryAudioChoices(context) }
                showAudioChoices = true
            }
        } else {
            Toast.makeText(context, R.string.notes2_audio_read_permission, Toast.LENGTH_SHORT).show()
        }
    }

    /** Ouvre le sélecteur système ; s'il manque (TV), propose les fichiers audio de l'appareil. */
    fun requestAudioPicker(forPage: Boolean) {
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        if (hasSystemFilePicker(context)) {
            runCatching {
                if (forPage) pageSoundPicker.launch(arrayOf("*/*")) else musicPicker.launch(arrayOf("*/*"))
            }
            return
        }
        audioPickerForPage = forPage
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
            scope.launch {
                audioChoices = withContext(Dispatchers.IO) { queryAudioChoices(context) }
                showAudioChoices = true
            }
        } else {
            audioReadPermission.launch(perm)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioRecorder?.let { rec ->
                runCatching { rec.stop() }
                runCatching { rec.release() }
                runCatching { recordFile?.delete() }
            }
            stopAudio()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .parchmentPaper(ruled = true, pageSeed = pageIndex)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            Text(
                text = stringResource(if (isNew) R.string.notes_new else R.string.notes_edit),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = NoteHandwritingFont,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                if (recording) stopRecording()
                val hasInk = inkByPage.values.any { it.isNotEmpty() }
                if (title.isBlank() && pages.all { it.isBlank() } && images.isEmpty() && audios.isEmpty() && youTubeUrls.isEmpty() && !hasInk) {
                    onClose()
                } else if (prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                } else {
                    val now = System.currentTimeMillis()
                    val old = note
                    // Enregistre les dessins de chaque page et efface les anciens fichiers inutiles.
                    val oldInkMap = parseInkMap(old?.inkPaths ?: "")
                    val newInkMap = mutableMapOf<Int, String>()
                    val inkDir = runCatching { StorageManager.noteInkDir(context).apply { mkdirs() } }.getOrNull()
                    if (inkDir != null) {
                        inkByPage.forEach { (pageIdx, strokes) ->
                            if (pageIdx <= pages.lastIndex && strokes.isNotEmpty()) {
                                val name = oldInkMap[pageIdx] ?: "ink_${UUID.randomUUID()}.txt"
                                val aspect = inkAspectByPage[pageIdx]
                                if (runCatching { File(inkDir, name).writeText(encodeNoteInk(strokes, aspect)) }.isSuccess) {
                                    newInkMap[pageIdx] = name
                                }
                            }
                        }
                        oldInkMap.forEach { (pageIdx, name) ->
                            if (newInkMap[pageIdx] != name) runCatching { File(inkDir, name).delete() }
                        }
                    }
                    val entity = (old ?: NoteEntity(title = "", content = "")).copy(
                        title = title.trim(),
                        content = fullContent,
                        category = category.trim().ifEmpty { "Général" },
                        tags = tags.trim(),
                        isPinned = pinned,
                        updatedAt = now,
                        imagePaths = images.joinToString("\n"),
                        audioPaths = audios.joinToString("\n"),
                        inkPaths = formatInkMap(newInkMap),
                        youtubeUrls = youTubeUrls.joinToString("\n"),
                        profileId = old?.profileId?.takeIf { it != 0L } ?: profileId
                    )
                    if (old != null && old.title.trim() != entity.title) {
                        deleteCachedNotePdf(context, old.title)
                    }
                    scope.launch(Dispatchers.IO) {
                        if (isNew || old == null) {
                            dao.insertNote(entity)
                        } else {
                            recordNoteVersion(old)
                            dao.updateNote(entity)
                        }
                    }
                    Toast.makeText(context, R.string.notes_saved, Toast.LENGTH_SHORT).show()
                    onClose()
                }
            }) {
                Text(stringResource(R.string.notes_save))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(stringResource(R.string.notes_title_label)) },
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = if (OrkhonRunes.containsOrkhon(title)) NoteRuneFont else NoteHandwritingFont,
                color = InkBrown,
                fontSize = if (OrkhonRunes.containsOrkhon(title)) 26.sp else 22.sp
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = contentField,
                onValueChange = { newValue ->
                    if (newValue.text != contentField.text) {
                        pushUndo()
                    }
                    contentField = newValue
                    pages[pageIndex] = newValue.text
                },
                label = { Text(stringResource(R.string.notes_content_label)) },
                textStyle = TextStyle(
                    fontFamily = contentFont,
                    color = InkBrown,
                    fontSize = if (contentUsesRunes) 26.sp else 20.sp,
                    lineHeight = if (contentUsesRunes) 36.sp else 28.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp),
                minLines = 8
            )
            // Feuille qui se tourne : visible seulement pendant l'animation.
            if (turnProgress.value < 1f) {
                val fromUsesRunes = OrkhonRunes.containsOrkhon(turnFrom)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            rotationY = (if (turnDir > 0) 82f else -82f) * turnProgress.value
                            transformOrigin = TransformOrigin(if (turnDir > 0) 0f else 1f, 0.5f)
                            cameraDistance = 14f * density
                        }
                        .parchmentPaper(ruled = true, pageSeed = turnFromPage)
                        .padding(start = 14.dp, top = 22.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    Text(
                        text = RichText.plainText(turnFrom),
                        color = InkBrown,
                        fontFamily = if (fromUsesRunes) NoteRuneFont else NoteHandwritingFont,
                        fontSize = if (fromUsesRunes) 26.sp else 20.sp,
                        lineHeight = if (fromUsesRunes) 36.sp else 28.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        NoteInkArea(
            pageKey = pageIndex,
            pageStrokes = inkByPage[pageIndex].orEmpty(),
            onStrokesChange = { inkByPage[pageIndex] = it },
            drawMode = drawMode,
            onDrawModeChange = { want ->
                if (want && prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
                } else {
                    drawMode = want
                }
            },
            onAspectChange = { inkAspectByPage[pageIndex] = it }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { if (pageIndex > 0) goToPage(pageIndex - 1) },
                enabled = pageIndex > 0
            ) {
                Text(stringResource(R.string.notes_page_prev))
            }
            Text(
                text = stringResource(R.string.notes_page_of, pageIndex + 1, pages.size),
                fontFamily = NoteHandwritingFont,
                fontSize = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { if (pageIndex < pages.lastIndex) goToPage(pageIndex + 1) },
                enabled = pageIndex < pages.lastIndex
            ) {
                Text(stringResource(R.string.notes_page_next))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(onClick = { goToPage(pages.size) }) {
                Text(stringResource(R.string.notes_page_new))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { requestAudioPicker(forPage = true) }) {
                Text(
                    stringResource(
                        if (pageSoundName.isNotBlank()) R.string.notes2_page_sound_change
                        else R.string.notes2_page_sound_choose
                    )
                )
            }
            if (pageSoundName.isNotBlank()) {
                TextButton(onClick = {
                    val old = pageSoundName
                    prefs.notePageSound = ""
                    pageSoundName = ""
                    runCatching { File(StorageManager.noteSoundDir(context), old).delete() }
                }) {
                    Text(stringResource(R.string.notes2_page_sound_default))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.notes2_formats_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    RichMarker.BOLD to R.string.notes2_fmt_bold,
                    RichMarker.ITALIC to R.string.notes2_fmt_italic,
                    RichMarker.UNDERLINE to R.string.notes2_fmt_underline
                ).forEach { (marker, label) ->
                    OutlinedButton(onClick = { applyMarker(marker) }) {
                        Text(stringResource(label))
                    }
                }
                OutlinedButton(onClick = { toggleChecklist() }) {
                    Text("☐ " + stringResource(R.string.notes_checklist))
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    RichMarker.RED to R.string.notes2_fmt_red,
                    RichMarker.BLUE to R.string.notes2_fmt_blue,
                    RichMarker.GREEN to R.string.notes2_fmt_green,
                    RichMarker.TURQUOISE to R.string.notes2_fmt_turquoise,
                    RichMarker.AQUAMARINE to R.string.notes2_fmt_aquamarine,
                    RichMarker.ORANGE to R.string.notes2_fmt_orange,
                    RichMarker.VIOLET to R.string.notes2_fmt_violet,
                    RichMarker.ROSE to R.string.notes2_fmt_rose,
                    RichMarker.BROWN to R.string.notes2_fmt_brown,
                    RichMarker.GRAY to R.string.notes2_fmt_gray
                ).forEach { (marker, label) ->
                    OutlinedButton(onClick = { applyMarker(marker) }) {
                        Text(stringResource(label))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { undo() }, enabled = undoStack.isNotEmpty()) {
                Text(stringResource(R.string.notes2_undo))
            }
            TextButton(onClick = { redo() }, enabled = redoStack.isNotEmpty()) {
                Text(stringResource(R.string.notes2_redo))
            }
        }
        if (content.isNotBlank()) {
            Text(
                text = stringResource(R.string.notes2_preview),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                RichTextView(
                    source = content,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (contentUsesRunes) 26.sp else 20.sp,
                        lineHeight = if (contentUsesRunes) 36.sp else 28.sp
                    ),
                    fontFamily = contentFont
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text(stringResource(R.string.notes_category_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = tags,
            onValueChange = { tags = it },
            label = { Text(stringResource(R.string.notes_tags_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.notes_pin),
                modifier = Modifier.weight(1f)
            )
            Switch(checked = pinned, onCheckedChange = { pinned = it })
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(onClick = {
            if (prefs.incognito) {
                Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            } else {
                runCatching {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            }
        }) {
            Text(stringResource(R.string.notes2_add_image))
        }
        if (images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.notes2_images_label),
                style = MaterialTheme.typography.labelLarge
            )
            images.forEach { name ->
                Spacer(modifier = Modifier.height(4.dp))
                AsyncImage(
                    model = File(com.harputoglu.orhun.util.StorageManager.noteImagesDir(context), name),
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                )
                TextButton(onClick = { images = images - name }) {
                    Text(stringResource(R.string.notes2_remove_image))
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(onClick = {
            youTubeInput = ""
            showYouTubeDialog = true
        }) {
            Text(stringResource(R.string.notes2_youtube_add))
        }
        if (youTubeUrls.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.notes2_youtube_label),
                style = MaterialTheme.typography.labelLarge
            )
            youTubeUrls.forEach { url ->
                val videoId = youTubeVideoId(url)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        // La miniature (affiche) est cliquable : elle ouvre la vidéo YouTube.
                        Box(
                            modifier = Modifier
                                .widthIn(max = 420.dp)
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF232323))
                                .clickable { openYouTubeLink(context, url) }
                        ) {
                            if (videoId != null) {
                                AsyncImage(
                                    model = youTubeThumbnailUrl(videoId),
                                    contentDescription = stringResource(R.string.notes2_youtube_thumb),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = stringResource(R.string.notes2_youtube_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { openYouTubeLink(context, url) }
                        )
                        TextButton(onClick = { youTubeUrls = youTubeUrls - url }) {
                            Text(stringResource(R.string.notes2_youtube_remove))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = {
                if (recording) {
                    stopRecording()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startRecording()
                } else {
                    recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }) {
                Text(
                    if (recording) stringResource(R.string.notes2_audio_stop_recording, recordSeconds)
                    else stringResource(R.string.notes2_audio_record)
                )
            }
            OutlinedButton(onClick = { requestAudioPicker(forPage = false) }) {
                Text(stringResource(R.string.notes2_audio_import))
            }
        }
        if (audios.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.notes2_audio_label),
                style = MaterialTheme.typography.labelLarge
            )
            audios.forEachIndexed { index, name ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (name.startsWith("vocal_") && name.endsWith(".m4a")) {
                                stringResource(R.string.notes2_audio_item, index + 1)
                            } else {
                                name.substringBeforeLast('.').ifBlank {
                                    stringResource(R.string.notes2_audio_music_item, index + 1)
                                }
                            },
                            fontFamily = NoteHandwritingFont,
                            fontSize = 22.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val duration = audioDurations[name] ?: 0L
                        if (duration > 0L) {
                            Text(
                                text = formatAudioDuration(duration),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (playingAudio == name) {
                        if (audioPaused) {
                            TextButton(onClick = { resumeAudio() }) {
                                Text(stringResource(R.string.notes2_audio_resume))
                            }
                        } else {
                            TextButton(onClick = { pauseAudio() }) {
                                Text(stringResource(R.string.notes2_audio_pause))
                            }
                        }
                        TextButton(onClick = { stopAudio() }) {
                            Text(stringResource(R.string.notes2_audio_stop))
                        }
                    } else {
                        TextButton(onClick = { playAudio(name) }) {
                            Text(stringResource(R.string.notes2_audio_play))
                        }
                        TextButton(onClick = {
                            audios = audios.filterNot { it == name }
                            runCatching { File(StorageManager.noteAudioDir(context), name).delete() }
                        }) {
                            Text(stringResource(R.string.notes2_audio_delete))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    .orEmpty()
                if (pasted.isNotEmpty()) {
                    val newText = if (contentField.text.isEmpty()) pasted else contentField.text + "\n" + pasted
                    replaceContent(newText)
                }
            }) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.notes_paste))
            }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    Toast.makeText(context, R.string.sec2_write_incognito_note, Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (pasted.isEmpty()) {
                    Toast.makeText(context, R.string.sec2_write_clipboard_empty, Toast.LENGTH_SHORT).show()
                } else {
                    val start = contentField.selection.min.coerceIn(0, contentField.text.length)
                    val before = contentField.text.substring(0, start)
                    val after = contentField.text.substring(start)
                    val prefix = if (before.isNotEmpty() && !before.endsWith("\n") && !before.endsWith(" ")) "\n" else ""
                    val suffix = if (after.isNotEmpty() && !after.startsWith("\n")) "\n" else ""
                    val insertion = prefix + pasted + suffix
                    val newText = before + insertion + after
                    replaceContent(newText, TextRange((before + insertion).length))
                    Toast.makeText(context, R.string.sec2_write_link_pasted, Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.sec2_write_paste_link))
            }
            OutlinedButton(onClick = {
                if (prefs.incognito) {
                    Toast.makeText(context, R.string.incognito_export_blocked, Toast.LENGTH_SHORT).show()
                } else {
                    showExport = true
                }
            }) {
                Text(stringResource(R.string.notes_export))
            }
            OutlinedButton(
                onClick = {
                    // « Tout en runes » convertit le titre et le contenu dans le même sens.
                    val toRunes = !allRunes
                    pushUndo()
                    val converted = pages.map { page ->
                        if (toRunes) OrkhonRunes.toOrkhon(page) else OrkhonRunes.fromOrkhon(page)
                    }
                    pages.clear()
                    pages.addAll(converted)
                    contentField = TextFieldValue(pages[pageIndex], TextRange(pages[pageIndex].length))
                    title = if (toRunes) OrkhonRunes.toOrkhon(title) else OrkhonRunes.fromOrkhon(title)
                },
                enabled = pages.any { it.isNotBlank() } || title.isNotBlank()
            ) {
                Text(
                    stringResource(
                        if (allRunes) R.string.notes_runes_all_back else R.string.notes_runes_all
                    )
                )
            }
            OutlinedButton(
                onClick = {
                    title = if (titleUsesRunes) OrkhonRunes.fromOrkhon(title) else OrkhonRunes.toOrkhon(title)
                },
                enabled = title.isNotBlank()
            ) {
                Text(
                    stringResource(
                        if (titleUsesRunes) R.string.notes_runes_title_back else R.string.notes_runes_title_to
                    )
                )
            }
            OutlinedButton(
                onClick = {
                    val toRunes = !fullUsesRunes
                    pushUndo()
                    val converted = pages.map { page ->
                        if (toRunes) OrkhonRunes.toOrkhon(page) else OrkhonRunes.fromOrkhon(page)
                    }
                    pages.clear()
                    pages.addAll(converted)
                    contentField = TextFieldValue(pages[pageIndex], TextRange(pages[pageIndex].length))
                },
                enabled = pages.any { it.isNotBlank() }
            ) {
                Text(
                    stringResource(
                        if (fullUsesRunes) R.string.notes_runes_content_back else R.string.notes_runes_content_to
                    )
                )
            }
            OutlinedButton(
                onClick = { showRunes = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_runes_title))
            }
            OutlinedButton(
                onClick = { showBraille = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_braille_title))
            }
            OutlinedButton(
                onClick = { showMorse = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_morse_title))
            }
            OutlinedButton(
                onClick = { showSign = true },
                enabled = content.isNotBlank()
            ) {
                Text(stringResource(R.string.tools_sign_title))
            }
            OutlinedButton(
                onClick = { showHistory = true },
                enabled = !isNew && note != null
            ) {
                Text(stringResource(R.string.notes2_history))
            }
        }
    }

    if (showExport) {
        ExportDialog(
            title = title,
            content = pages.joinToString("\n\n") { RichText.plainText(it) },
            pdfPages = pages.map { RichText.plainText(it) },
            styledPages = pages,
            inkPages = pages.indices.map { inkByPage[it] ?: emptyList() },
            inkAspects = inkAspectByPage.toMap(),
            imagePaths = images.map { File(StorageManager.noteImagesDir(context), it).absolutePath },
            youTubeUrls = youTubeUrls,
            audioNames = audios,
            onDismiss = { showExport = false },
            onFinished = {}
        )
    }

    if (showRunes) {
        RunesDialog(
            text = pages.joinToString("\n") { RichText.plainText(it) },
            onDismiss = { showRunes = false },
            onInsert = { runes ->
                val newText =
                    if (contentField.text.isBlank()) runes
                    else contentField.text.trimEnd() + "\n" + runes
                replaceContent(newText)
            },
            onReplace = { runes ->
                pushUndo()
                applyDocument(runes)
            }
        )
    }

    if (showBraille) {
        AccessibilityDialog(
            mode = AccessibilityMode.BRAILLE,
            text = pages.joinToString("\n") { RichText.plainText(it) },
            onDismiss = { showBraille = false },
            onInsert = { converted ->
                val newText =
                    if (contentField.text.isBlank()) converted
                    else contentField.text.trimEnd() + "\n" + converted
                replaceContent(newText)
            }
        )
    }

    if (showMorse) {
        AccessibilityDialog(
            mode = AccessibilityMode.MORSE,
            text = pages.joinToString("\n") { RichText.plainText(it) },
            onDismiss = { showMorse = false },
            onInsert = { converted ->
                val newText =
                    if (contentField.text.isBlank()) converted
                    else contentField.text.trimEnd() + "\n" + converted
                replaceContent(newText)
            }
        )
    }

    if (showSign) {
        AccessibilityDialog(
            mode = AccessibilityMode.SIGN,
            text = pages.joinToString("\n") { RichText.plainText(it) },
            onDismiss = { showSign = false },
            onInsert = { converted ->
                val newText =
                    if (contentField.text.isBlank()) converted
                    else contentField.text.trimEnd() + "\n" + converted
                replaceContent(newText)
            }
        )
    }

    if (showHistory && note != null) {
        NoteHistoryDialog(
            noteId = note.id,
            currentContent = pages.joinToString("\n") { it },
            onRestore = { version ->
                val before = fullContent
                title = version.title
                applyDocument(version.content, keepPage = 0)
                images = version.imagePaths.split('\n').filter { it.isNotBlank() }
                if (version.content != before) {
                    undoStack.add(before)
                    redoStack.clear()
                }
                showHistory = false
            },
            onDismiss = { showHistory = false }
        )
    }

    if (showYouTubeDialog) {
        AlertDialog(
            onDismissRequest = { showYouTubeDialog = false },
            title = { Text(stringResource(R.string.notes2_youtube_add)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.notes2_youtube_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = youTubeInput,
                        onValueChange = { youTubeInput = it },
                        label = { Text(stringResource(R.string.notes2_youtube_field)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val pasted = clipboard.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (pasted.isNotEmpty()) youTubeInput = pasted
                    }) {
                        Text(stringResource(R.string.notes2_youtube_paste))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = normalizeYouTubeUrl(youTubeInput)
                    if (url == null) {
                        Toast.makeText(context, R.string.notes2_youtube_invalid, Toast.LENGTH_SHORT).show()
                    } else {
                        youTubeUrls = (youTubeUrls + url).distinct()
                        showYouTubeDialog = false
                    }
                }) {
                    Text(stringResource(R.string.notes2_youtube_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showYouTubeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAudioChoices) {
        AlertDialog(
            onDismissRequest = { showAudioChoices = false },
            title = { Text(stringResource(R.string.notes2_audio_choose_title)) },
            text = {
                if (audioChoices.isEmpty()) {
                    Text(stringResource(R.string.notes2_audio_choose_empty))
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        audioChoices.forEach { choice ->
                            TextButton(
                                onClick = {
                                    showAudioChoices = false
                                    importChosenAudio(choice.uri, audioPickerForPage)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = choice.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioChoices = false }) {
                    Text(stringResource(R.string.runes_dialog_close))
                }
            }
        )
    }
}

@Composable
private fun NoteHistoryDialog(
    noteId: Long,
    currentContent: String,
    onRestore: (NoteVersionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val dao = remember { OrhunApp.database.noteVersionDao() }
    val versions by dao.observeForNote(noteId).collectAsState(initial = emptyList())
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notes2_history_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (versions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.notes2_history_empty),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    versions.forEach { version ->
                        TextButton(
                            onClick = {
                                selectedId = if (selectedId == version.id) null else version.id
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = formatDateTime(version.savedAt),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = version.title.ifBlank {
                                        stringResource(R.string.notes_untitled)
                                    } + " — " + RichText.plainText(version.content).take(60),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (selectedId == version.id) {
                            Text(
                                text = stringResource(R.string.notes2_history_current),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RichTextView(
                                    source = currentContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.notes2_history_version),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RichTextView(
                                    source = version.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    if (prefs.incognito) {
                                        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
                                    } else {
                                        onRestore(version)
                                    }
                                }) {
                                    Text(stringResource(R.string.notes2_history_restore))
                                }
                                TextButton(onClick = {
                                    if (prefs.incognito) {
                                        Toast.makeText(context, R.string.incognito_edit_blocked, Toast.LENGTH_SHORT).show()
                                    } else {
                                        scope.launch(Dispatchers.IO) { dao.deleteForNote(noteId) }
                                        selectedId = null
                                    }
                                }) {
                                    Text(stringResource(R.string.notes2_history_clear))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.runes_dialog_close))
            }
        }
    )
}
