package com.harputoglu.orhun.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Applications YouTube officielles ou alternatives (« YouTube Pro Sam Mod »,
 * « YouTube ReVanced », « YouTube Vanced », NewPipe, LibreTube…). Quand plusieurs
 * versions sont installées, Orhun demande laquelle ouvrir et garde le choix en mémoire.
 * Si YouTube officiel est désactivé ou absent, les alternatives actives restent utilisables.
 * Les fonctions pures (recherche, classement, lecture du choix) sont testables sur JVM.
 */
object YouTubeApps {

    const val OFFICIAL_PACKAGE = "com.google.android.youtube"
    private const val MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
    private const val PENDING_TTL_MS = 120_000L

    private val thirdPartyPackages = setOf(
        "org.schabi.newpipe",
        "org.schabi.newpipelegacy",
        "org.schabi.newpipe.debug",
        "org.polymorphicshade.newpipe",
        "infinityloop1309.newpipeenhanced",
        "com.github.libretube",
        "com.github.libretube.dev",
        "free.rm.skytube.oss",
        "free.rm.skytube.pro",
        "com.liskovsoft.smarttubetv",
        "com.liskovsoft.smarttubetv.beta"
    )
    private val thirdPartyWords = setOf("newpipe", "libretube", "skytube", "smarttube")

    enum class PendingKind { OPEN, SEARCH, MEDIA }

    /** Action à exécuter après le choix de l'application. */
    data class PendingAction(
        val kind: PendingKind,
        val query: String = "",
        val uri: String = "",
        val webFallback: String = "",
        val linkKind: String = ""
    )

    data class PendingChoice(
        val profileId: Long,
        val candidates: List<InstalledApps.App>,
        val action: PendingAction,
        val createdAt: Long
    )

    @Volatile
    private var pendingChoice: PendingChoice? = null

    private val genericQueries = setOf(
        "youtube", "you tube", "yt", "youtube app", "youtube application",
        "application youtube", "appli youtube", "app youtube",
        "ouvre youtube", "open youtube", "lance youtube", "lancer youtube"
    )

    private val cancelWords = setOf(
        "annule", "annuler", "annulation", "non", "stop", "cancel", "abort",
        "iptal", "vazgec", "laisse", "laisse tomber", "rien", "aucun", "aucune"
    )

    private val ordinals = mapOf(
        "premier" to 1, "premiere" to 1, "first" to 1, "birinci" to 1, "ilk" to 1,
        "deuxieme" to 2, "second" to 2, "seconde" to 2, "ikinci" to 2,
        "troisieme" to 3, "third" to 3, "ucuncu" to 3,
        "quatrieme" to 4, "fourth" to 4, "dorduncu" to 4,
        "cinquieme" to 5, "fifth" to 5, "besinci" to 5
    )

    private fun normalize(raw: String): String = PhoneticMatcher.normalize(raw)

    /** Vrai si le libellé ressemble à « YouTube » (exact, début, ou petite faute). */
    fun isYoutubeLikeName(label: String): Boolean {
        val norm = normalize(label)
        if (norm.isEmpty()) return false
        if (norm.contains("youtube") || norm.contains("youtub")) return true
        return norm.split(' ')
            .filter { it.length >= 6 }
            .any { PhoneticMatcher.levenshteinDistance(it, "youtube") <= 1 }
    }

    private fun isThirdPartyClient(app: InstalledApps.App): Boolean {
        val pkg = app.packageName.lowercase(Locale.ROOT)
        if (pkg == MUSIC_PACKAGE) return false
        if (pkg in thirdPartyPackages) return true
        if (thirdPartyWords.any { pkg.contains(it) }) return true
        val norm = normalize(app.label)
        if (norm == "new pipe" || norm.startsWith("new pipe ")) return true
        return norm.split(' ').any { it in thirdPartyWords }
    }

    /** Vrai si l'application est une version de YouTube (officielle, modifiée ou cliente tierce). */
    fun isYoutubeLike(app: InstalledApps.App): Boolean {
        val pkg = app.packageName.lowercase(Locale.ROOT)
        val norm = normalize(app.label)
        if (pkg == MUSIC_PACKAGE || norm == "youtube music" || norm.startsWith("youtube music ")) return false
        if (pkg == OFFICIAL_PACKAGE || pkg.contains("youtube") || pkg.contains("youtub")) return true
        if (isThirdPartyClient(app)) return true
        return isYoutubeLikeName(app.label)
    }

    private fun rank(app: InstalledApps.App): Int {
        val norm = normalize(app.label)
        if (app.packageName == OFFICIAL_PACKAGE) return 0
        return when {
            norm == "youtube" -> 1
            norm.startsWith("youtube ") -> 2
            norm.contains("youtub") -> 3
            norm.split(' ').any { it.length >= 6 && PhoneticMatcher.levenshteinDistance(it, "youtube") <= 1 } -> 4
            app.packageName.lowercase(Locale.ROOT).contains("youtube") -> 5
            isThirdPartyClient(app) -> 6
            else -> 7
        }
    }

    /**
     * Applications YouTube actives : officielle, versions modifiées, puis clientes
     * alternatives comme NewPipe ou LibreTube. La version officielle vient en premier
     * quand elle est active ; si elle est désactivée, elle n'apparaît pas dans [apps].
     */
    fun candidates(apps: List<InstalledApps.App>): List<InstalledApps.App> =
        apps.filter { isYoutubeLike(it) }
            .distinctBy { it.packageName }
            .sortedWith(
                compareBy<InstalledApps.App> { rank(it) }
                    .thenBy { it.label.lowercase(Locale.ROOT) }
                    .thenBy { it.packageName }
            )

    /** Vrai pour une demande générique (« ouvre YouTube »), fausse pour un nom précis. */
    fun isGenericYoutubeQuery(raw: String): Boolean {
        val norm = normalize(raw)
        if (norm.isEmpty()) return false
        return norm in genericQueries
    }

    /** Vrai si la demande cite YouTube ou un nom proche (« YouTube Pro Sam Mod »). */
    fun isYoutubeRelatedQuery(raw: String): Boolean {
        val norm = normalize(raw)
        if (norm.isEmpty()) return false
        if (norm == "youtube music" || norm.startsWith("youtube music ")) return false
        return norm.split(' ').any { token ->
            token == "youtube" || token == "yt" ||
                (token.length >= 6 && PhoneticMatcher.levenshteinDistance(token, "youtube") <= 1)
        }
    }

    /** Vrai si la réponse annule le choix en cours. */
    fun isCancelReply(reply: String): Boolean {
        val norm = normalize(reply)
        if (norm.isEmpty()) return false
        return norm in cancelWords || norm.startsWith("annul")
    }

    /**
     * Lit la réponse à la question « laquelle ? » : numéro (« 2 », « le 2 », « 2e »),
     * ordinal (« deuxième », « the second »), nom exact, partie du nom ou nom approchant.
     * Retourne null si la réponse ne désigne aucune application.
     */
    fun selectChoice(reply: String, candidates: List<InstalledApps.App>): InstalledApps.App? {
        if (candidates.isEmpty()) return null
        val norm = normalize(reply)
        if (norm.isEmpty()) return null

        val number = Regex(
            "^(?:(?:le|la|les|l|option|choix|numero|num|number|no|n)\\s+)*(\\d{1,2})(?:\\s*(?:er|ere|e|eme|st|nd|rd|th))?$"
        ).find(norm)?.groupValues?.get(1)?.toIntOrNull()
        if (number != null) return candidates.getOrNull(number - 1)

        val ordinal = norm.split(' ').firstNotNullOfOrNull { ordinals[it] }
        if (ordinal != null) return candidates.getOrNull(ordinal - 1)

        val exact = candidates.filter { normalize(it.label) == norm }
        if (exact.size == 1) return exact.first()

        if (norm.length >= 3) {
            val partial = candidates.filter { app ->
                val labelNorm = normalize(app.label)
                labelNorm.isNotEmpty() && (labelNorm.contains(norm) || (norm.length >= 4 && norm.contains(labelNorm)))
            }
            if (partial.size == 1) return partial.first()
        }

        return InstalledApps.match(reply, candidates)
    }

    /** Question posée quand plusieurs versions de YouTube sont installées. */
    fun question(lang: String, candidates: List<InstalledApps.App>): String {
        val list = candidates.mapIndexed { index, app -> "${index + 1}. ${app.label}" }.joinToString("\n")
        return when (lang) {
            "en" -> "Several YouTube apps found:\n$list\nReply with the number or the name."
            "tr" -> "Birkaç YouTube uygulaması bulundu:\n$list\nNumarayı veya adı yazın."
            else -> "Plusieurs applications YouTube trouvées :\n$list\nRépondez par le numéro ou le nom."
        }
    }

    @Synchronized
    fun storePending(
        profileId: Long,
        candidates: List<InstalledApps.App>,
        action: PendingAction,
        now: Long = System.currentTimeMillis()
    ) {
        pendingChoice = PendingChoice(profileId, candidates.toList(), action, now)
    }

    @Synchronized
    fun peekPending(profileId: Long, now: Long = System.currentTimeMillis()): PendingChoice? {
        val pending = pendingChoice ?: return null
        if (now - pending.createdAt > PENDING_TTL_MS) {
            pendingChoice = null
            return null
        }
        return if (pending.profileId == profileId) pending else null
    }

    @Synchronized
    fun clearPending() {
        pendingChoice = null
    }

    // ---------- Lancement Android ----------

    fun launchApp(context: Context, packageName: String): Boolean {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(packageName) }.getOrNull()
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    private fun viewInPackage(context: Context, packageName: String, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    private fun viewAnywhere(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    private fun sendTextToPackage(context: Context, packageName: String, text: String): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    /** Recherche YouTube dans l'application choisie, avec repli sur son écran d'accueil. */
    fun openSearch(context: Context, packageName: String, query: String): Boolean {
        val url = AppIntents.youtubeSearchUrl(query)
        if (viewInPackage(context, packageName, url)) return true
        // NewPipe et certains clients tiers refusent l'URL des résultats mais ouvrent la recherche via le partage de texte.
        if (sendTextToPackage(context, packageName, query)) return true
        if (launchApp(context, packageName)) return true
        return viewAnywhere(context, url)
    }

    /**
     * Ouvre une vidéo ou une playlist YouTube dans l'application choisie. Les versions
     * alternatives acceptent le lien https plus souvent que l'URI native vnd.youtube.
     */
    fun openMedia(context: Context, packageName: String, uri: String, webFallback: String): Boolean {
        val targets = listOf(webFallback, uri).map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        for (target in targets) {
            if (viewInPackage(context, packageName, target)) return true
        }
        if (launchApp(context, packageName)) return true
        return viewAnywhere(context, webFallback.ifBlank { uri })
    }
}
