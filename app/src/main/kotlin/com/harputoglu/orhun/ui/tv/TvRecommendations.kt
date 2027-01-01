package com.harputoglu.orhun.ui.tv

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.net.Uri
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.util.AppLocale

/**
 * Recommandations Android TV : publie des programmes dans la rangée « À suivre »
 * (Watch Next / Play Next) du lanceur TV via le fournisseur système
 * [TvContract.WatchNextPrograms]. Sur un téléphone ou si le fournisseur TV est
 * absent, toutes les erreurs sont ignorées : l'application ne plante pas.
 *
 * Les identifiants créés sont mémorisés dans des préférences dédiées pour être
 * supprimés et remplacés proprement à chaque mise à jour.
 */
object TvRecommendations {

    private const val RECOMMENDATION_PREFS = "orhun_tv_recommendations"
    private const val KEY_IDS = "watch_next_ids"

    // Valeurs de colonnes du fournisseur TV (TvContract.WatchNextPrograms).
    private const val COL_TYPE = "type"
    private const val COL_TITLE = "title"
    private const val COL_SHORT_DESCRIPTION = "short_description"
    private const val COL_INTENT_URI = "intent_uri"
    private const val COL_POSTER_ART_URI = "poster_art_uri"
    private const val COL_INTERNAL_PROVIDER_ID = "internal_provider_id"
    private const val COL_WATCH_NEXT_TYPE = "watch_next_type"
    private const val COL_LAST_ENGAGEMENT = "last_engagement_time_utc_millis"

    private const val WATCH_NEXT_TYPE_WATCHLIST = 3

    data class TvRecommendation(
        val key: String,
        val title: String,
        val description: String,
        val intent: Intent,
        val posterArtUri: Uri? = null
    )

    /**
     * Construit et publie les recommandations du profil courant : accès à l'assistant,
     * aux notes récentes, à la rédaction et aux automatisations.
     */
    fun publishForProfile(context: Context, notes: List<NoteEntity>) {
        val app = context.applicationContext
        val language = UserPreferences(app).uiLanguage
        fun string(id: Int, vararg args: Any?): String = AppLocale.getString(app, language, id, *args)
        val items = ArrayList<TvRecommendation>()

        items.add(
            TvRecommendation(
                key = "assistant",
                title = string(R.string.tvx_recommendation_assistant_title),
                description = string(R.string.tvx_recommendation_assistant_desc),
                intent = Intent(app, TvHomeActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(TvHomeActivity.EXTRA_FOCUS_ASSISTANT, true)
                },
                posterArtUri = posterUri(app)
            )
        )
        items.add(
            TvRecommendation(
                key = "notes",
                title = string(R.string.tvx_card_notes),
                description = string(R.string.tvx_recommendation_notes_desc),
                intent = homeIntent(app, HomeActivity.TAB_NOTES),
                posterArtUri = posterUri(app)
            )
        )
        items.add(
            TvRecommendation(
                key = "writer",
                title = string(R.string.tvx_card_writer),
                description = string(R.string.tvx_recommendation_writer_desc),
                intent = homeIntent(app, HomeActivity.TAB_WRITER),
                posterArtUri = posterUri(app)
            )
        )
        items.add(
            TvRecommendation(
                key = "automation",
                title = string(R.string.tvx_card_automation),
                description = string(R.string.tvx_recommendation_automation_desc),
                intent = homeIntent(app, HomeActivity.TAB_AUTOMATION),
                posterArtUri = posterUri(app)
            )
        )
        notes.take(5).forEach { note ->
            val cleanTitle = note.title.trim().ifBlank { string(R.string.tvx_card_notes) }
            val cleanContent = note.content.trim().replace(Regex("\\s+"), " ").take(120)
            items.add(
                TvRecommendation(
                    key = "note_${note.id}",
                    title = cleanTitle.take(60),
                    description = string(R.string.tvx_recommendation_note_desc, cleanContent),
                    intent = homeIntent(app, HomeActivity.TAB_NOTES),
                    posterArtUri = posterUri(app)
                )
            )
        }
        publish(app, items)
    }

    /**
     * Remplace les recommandations Orhun dans le fournisseur TV par [items].
     * Retourne le nombre de programmes insérés (0 sur téléphone ou en cas d'échec).
     */
    fun publish(context: Context, items: List<TvRecommendation>): Int {
        val app = context.applicationContext
        return runCatching {
            val resolver = app.contentResolver
            val prefs = app.getSharedPreferences(RECOMMENDATION_PREFS, Context.MODE_PRIVATE)
            val oldIds = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
            oldIds.forEach { rawId ->
                val id = rawId.toLongOrNull() ?: return@forEach
                runCatching { resolver.delete(TvContract.buildWatchNextProgramUri(id), null, null) }
            }

            val newIds = LinkedHashSet<String>()
            var inserted = 0
            for (item in items.take(12)) {
                val uri = runCatching {
                    resolver.insert(
                        TvContract.WatchNextPrograms.CONTENT_URI,
                        contentValues(item)
                    )
                }.getOrNull() ?: continue
                val id = uri.lastPathSegment?.toLongOrNull()
                if (id != null) {
                    newIds.add(id.toString())
                    inserted++
                }
            }
            prefs.edit()
                .putStringSet(KEY_IDS, if (newIds.isEmpty()) emptySet() else newIds.toSet())
                .apply()
            inserted
        }.getOrDefault(0)
    }

    /** Supprime toutes les recommandations Orhun du fournisseur TV (sans erreur sur téléphone). */
    fun clear(context: Context) {
        val app = context.applicationContext
        runCatching {
            val resolver = app.contentResolver
            val prefs = app.getSharedPreferences(RECOMMENDATION_PREFS, Context.MODE_PRIVATE)
            val oldIds = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
            oldIds.forEach { rawId ->
                val id = rawId.toLongOrNull() ?: return@forEach
                runCatching { resolver.delete(TvContract.buildWatchNextProgramUri(id), null, null) }
            }
            prefs.edit().putStringSet(KEY_IDS, emptySet()).apply()
        }
    }

    private fun contentValues(item: TvRecommendation): ContentValues = ContentValues().apply {
        put(COL_TYPE, 0) // TYPE_MOVIE
        // Mêmes joints de mots que les cartes de l'écran d'accueil TV : la rangée
        // « À suivre » du lanceur ne coupe pas 作成, コマンド ou シークレットモード.
        put(COL_TITLE, protectJapaneseWords(item.title).take(120))
        put(COL_SHORT_DESCRIPTION, protectJapaneseWords(item.description).take(300))
        put(COL_INTENT_URI, item.intent.toUri(Intent.URI_INTENT_SCHEME))
        put(COL_INTERNAL_PROVIDER_ID, "orhun_${item.key}")
        put(COL_WATCH_NEXT_TYPE, WATCH_NEXT_TYPE_WATCHLIST)
        put(COL_LAST_ENGAGEMENT, System.currentTimeMillis())
        item.posterArtUri?.let { put(COL_POSTER_ART_URI, it.toString()) }
    }

    /**
     * Le lanceur TV ne peut ouvrir qu'une activité exportée : on passe par
     * TvHomeActivity (exportée) qui ouvre ensuite l'écran Orhun demandé.
     */
    private fun homeIntent(app: Context, tab: String): Intent =
        Intent(app, TvHomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(TvHomeActivity.EXTRA_OPEN_TAB, tab)
        }

    private fun posterUri(app: Context): Uri? = runCatching {
        Uri.parse("android.resource://${app.packageName}/${R.mipmap.ic_launcher}")
    }.getOrNull()
}
