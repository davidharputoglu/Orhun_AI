package com.harputoglu.orhun.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.ai.OnlineConsentPrompt
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunAccessibilityService
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.WakeWordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import com.harputoglu.orhun.net.NewsClient
import com.harputoglu.orhun.net.WeatherClient
import com.harputoglu.orhun.net.WebSearchClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Routeur de commandes locales : incognito, thème, commandes personnalisées, applications,
 * calcul, runes, météo, actualités, recherche web, traduction, rappels, agenda, fichiers.
 * Retourne null si la demande doit être traitée par l'IA locale.
 */
object CommandRouter {

    private fun pick(lang: String, fr: String, en: String, tr: String): String = when (lang) {
        "en" -> en
        "tr" -> tr
        else -> fr
    }

    private fun stripAccents(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /**
     * Retire un ou plusieurs noms d'appel avec la sensibilité réglée par l'utilisateur,
     * comme [AiActionRouter]. Retourne null si le texte restant est vide
     * (« Orhun, » ou « Orhun, Orhun, » seuls).
     */
    internal fun commandText(
        raw: String,
        aiName: String,
        wakeWord: String,
        appellations: String,
        sensitivity: Float
    ): String? {
        val text = WakeWordMatcher.stripLeadingCallNames(
            raw.trim(), aiName, wakeWord, appellations, sensitivity = sensitivity
        )
        return text.takeIf { it.isNotEmpty() }
    }

    suspend fun handle(
        context: Context,
        prefs: UserPreferences,
        raw: String,
        onOnlineConsent: OnlineConsentPrompt = { false }
    ): String? {
        // « Orhun, ouvre Gallery » (écrit ou dicté) : retire le nom d'appel comme le fait
        // le service de mot d'activation pour une commande prononcée après « Orhun »,
        // avec la sensibilité du mot d'activation réglée par l'utilisateur.
        val text = commandText(
            raw, prefs.aiName, prefs.wakeWord, prefs.aiAppellations,
            sensitivity = prefs.wakeSensitivity
        ) ?: return null
        val app = context.applicationContext
        IncognitoManager.touch(prefs)
        val lower = text.lowercase(Locale.ROOT).trimEnd('?', '!', '.', ' ')
        val flat = stripAccents(lower)
        val lang = prefs.uiLanguage
        val childRestricted = IncognitoManager.isChildRestricted(prefs)
        if (childRestricted && ChildFilter.isBlockedRequest(text)) return childFilterMessage(lang)
        if (childRestricted && (
                Regex("^(active|activer|demarre|entre en|start|enable|turn on|ac)\\s+(le\\s+|mode\\s+)*incognito.*").containsMatchIn(flat) ||
                    flat == "incognito on" || flat == "mode incognito" || flat == "panic" ||
                    flat == "mode panique" || flat == "panique" || flat == "panik"
                )
        ) {
            return childRestrictedMessage(lang)
        }

        // ----- Choix en attente d'une application YouTube -----
        YouTubeApps.peekPending(prefs.activeProfileId)?.let { pending ->
            if (YouTubeApps.isCancelReply(text)) {
                YouTubeApps.clearPending()
                return pick(lang, "Choix annulé.", "Choice cancelled.", "Seçim iptal edildi.")
            }
            val chosen = YouTubeApps.selectChoice(text, pending.candidates)
            if (chosen != null) {
                YouTubeApps.clearPending()
                return executeYouTubeAction(app, prefs, chosen, pending.action, lang)
            }
            // Réponse sans rapport : on oublie le choix et on continue la commande.
            YouTubeApps.clearPending()
        }

        // ----- Orhun AI écrit dans le bloc-notes -----
        AiNoteWriter.parse(text)?.let { request ->
            return AiNoteWriter.write(context, prefs, request, onOnlineConsent)
        }

        // ----- Incognito / Panic -----
        if (Regex("^(active|activer|demarre|entre en|start|enable|turn on|aç)\\s+(le\\s+|mode\\s+)*incognito.*").containsMatchIn(flat) ||
            flat == "incognito on" || flat == "mode incognito"
        ) {
            IncognitoManager.startAndMask(app, prefs)
            return pick(lang, "Mode incognito activé. Aucun historique, aucun journal, pas d’internet ni de contrôle d’applications.", "Incognito mode on. No history, no log, no internet and no app control.", "Gizli mod açık. Geçmiş, günlük, internet ve uygulama kontrolü yok.")
        }
        if (Regex("^(desactive|arrete|quitte|sors du|stop|disable|turn off|kapat)\\s+(le\\s+|mode\\s+)*incognito.*").containsMatchIn(flat) ||
            flat == "incognito off"
        ) {
            if (prefs.incognitoLock && com.harputoglu.orhun.ui.hasIncognitoLockCredential(prefs)) {
                return pick(lang, "Le verrou incognito est actif : quitte le mode incognito depuis l’application avec ton code PIN ou l’empreinte.", "Incognito lock is on: leave incognito mode in the app with your PIN or fingerprint.", "Gizli mod kilidi açık: gizli moddan uygulamada PIN veya parmak iziyle çık.")
            }
            IncognitoManager.stop(prefs)
            return pick(lang, "Mode incognito désactivé.", "Incognito mode off.", "Gizli mod kapalı.")
        }
        if (flat == "panic" || flat == "mode panique" || flat == "panique" || flat == "panik") {
            IncognitoManager.panic(app, prefs)
            return pick(lang, "Mode Panic : historique et journal effacés, incognito arrêté.", "Panic mode: history and log erased, incognito stopped.", "Panik modu: geçmiş ve günlük silindi, gizli mod kapandı.")
        }

        // Nom d'application seul (« WhatsApp », « what's app », « ouate sape ») :
        // même traitement que « ouvre WhatsApp ».
        if (isBareAppQuery(text) && resolveApp(app, text) != null) {
            return openWithGate(app, prefs, text)
        }

        // ----- Fermer Orhun (robot flottant et écoute du mot d'activation) -----
        if (FinishAppsVoice.isSelfCloseCommand(text)) {
            if (!prefs.incognito) prefs.wakeWordEnabled = false
            runCatching { WakeWordService.stop(app) }
            runCatching { app.stopService(Intent(app, OverlayService::class.java)) }
            return pick(
                lang,
                "Orhun se ferme : robot et mot d’activation arrêtés. L’application reste ouverte.",
                "Orhun is closing: robot and wake word stopped. The app stays open.",
                "Orhun kapanıyor: robot ve etkinleştirme sözcüğü durduruldu. Uygulama açık kalır."
            )
        }

        // ----- Thème -----
        if (Regex("(theme|tema)").containsMatchIn(flat) && Regex("(noir|sombre|dark|koyu)").containsMatchIn(flat) &&
            Regex("^(change|mets|met|passe|switch|set|change le|mets le|passe en)").containsMatchIn(flat)
        ) {
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            prefs.appTheme = UserPreferences.THEME_DARK
            return pick(lang, "Thème sombre activé.", "Dark theme on.", "Koyu tema açık.")
        }
        if (Regex("(theme|tema)").containsMatchIn(flat) && Regex("(clair|light|acik)").containsMatchIn(flat) &&
            Regex("^(change|mets|met|passe|switch|set)").containsMatchIn(flat)
        ) {
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            prefs.appTheme = UserPreferences.THEME_LIGHT
            return pick(lang, "Thème clair activé.", "Light theme on.", "Açık tema açık.")
        }
        if (Regex("(theme|tema)").containsMatchIn(flat) && Regex("(systeme|system|sistem)").containsMatchIn(flat) &&
            Regex("^(change|mets|met|passe|switch|set)").containsMatchIn(flat)
        ) {
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            prefs.appTheme = UserPreferences.THEME_SYSTEM
            return pick(lang, "Thème du système activé.", "System theme on.", "Sistem teması açık.")
        }

        // ----- Commandes vocales : alarme, police, clavier, permissions, stockage, licence, GitHub -----
        FinishAppsVoice.parseAlarmCommand(flat)?.let { alarm ->
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, alarm.hour)
                putExtra(AlarmClock.EXTRA_MINUTES, alarm.minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Orhun")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { context.startActivity(intent) }.isSuccess
            return if (ok) {
                pick(lang, "Alarme réglée pour ${alarm.label()}.", "Alarm set for ${alarm.label()}.", "Alarm ${alarm.label()} için kuruldu.")
            } else {
                pick(lang, "Impossible d’ouvrir l’application Horloge pour régler l’alarme.", "Cannot open the Clock app to set the alarm.", "Alarmı kurmak için Saat uygulaması açılamadı.")
            }
        }
        if (FinishAppsVoice.isFontCommand(text)) {
            val fontId = FinishAppsVoice.matchFontId(text)
            if (fontId != null) {
                if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
                val option = Fonts.OPTIONS.firstOrNull { it.id == fontId }
                prefs.fontChoice = option?.id ?: fontId
                val label = when {
                    option == null -> fontId
                    option.labelRes != 0 -> context.getString(option.labelRes)
                    else -> option.label
                }
                return pick(lang, "Police changée : $label.", "Font changed: $label.", "Yazı tipi değiştirildi: $label.")
            }
            val available = Fonts.OPTIONS.joinToString(", ") {
                if (it.labelRes != 0) context.getString(it.labelRes) else it.label
            }
            return pick(lang, "Police inconnue. Polices disponibles : $available.", "Unknown font. Available fonts: $available.", "Bilinmeyen yazı tipi. Kullanılabilir yazı tipleri: $available.")
        }
        if (FinishAppsVoice.isKeyboardCommand(text)) {
            val ok = runCatching {
                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            return if (ok) {
                pick(lang, "Réglages du clavier ouverts : active le clavier Orhun puis choisis-le.", "Keyboard settings opened: enable the Orhun keyboard, then select it.", "Klavye ayarları açıldı: Orhun klavyesini etkinleştir, sonra seç.")
            } else {
                pick(lang, "Impossible d’ouvrir les réglages du clavier.", "Cannot open keyboard settings.", "Klavye ayarları açılamadı.")
            }
        }
        if (FinishAppsVoice.isPermissionListCommand(text)) {
            val perms = withContext(Dispatchers.IO) {
                runCatching { AppPermissionGate.list() }.getOrDefault(emptyList())
            }
            if (perms.isEmpty()) {
                return pick(lang, "Aucune permission par application enregistrée pour ce profil.", "No per-app permission saved for this profile.", "Bu profil için kayıtlı uygulama izni yok.")
            }
            val lines = perms.map { p ->
                "• ${p.label.ifBlank { p.packageName }} (${p.packageName}) : ${permissionLabel(p.decision, lang)}"
            }
            return pick(lang, "Permissions enregistrées :\n", "Saved permissions:\n", "Kayıtlı izinler:\n") + lines.joinToString("\n")
        }
        if (FinishAppsVoice.isMoveToSdCommand(text)) {
            if (childRestricted) return childRestrictedMessage(lang)
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            val result = StorageMigration.migrateAllToSd(
                app,
                onBeforeClose = { runCatching { OrhunApp.database.close() } },
                onAfterOpen = { runCatching { OrhunApp.initDatabase(app) } }
            )
            return if (result.ok) {
                pick(lang, "Données copiées vers la carte SD (${StorageManager.formatBytes(result.bytesCopied)}).", "Data copied to SD card (${StorageManager.formatBytes(result.bytesCopied)}).", "Veriler SD karta kopyalandı (${StorageManager.formatBytes(result.bytesCopied)}).")
            } else {
                pick(lang, "Migration vers la carte SD impossible : ${result.error.ifBlank { "?" }}. Ouvre Paramètres → Stockage.", "Migration to SD card failed: ${result.error.ifBlank { "?" }}. Open Settings → Storage.", "SD karta taşıma başarısız: ${result.error.ifBlank { "?" }}. Ayarlar → Depolama bölümünü aç.")
            }
        }
        if (FinishAppsVoice.isStorageCommand(text)) {
            val info = runCatching { StorageManager.info(app) }.getOrNull()
                ?: return pick(lang, "Espace de stockage indisponible.", "Storage space unavailable.", "Depolama alanı bilgisi alınamadı.")
            val internalLine = pick(
                lang,
                "Interne : ${StorageManager.formatBytes(info.internalUsed)} utilisés, ${StorageManager.formatBytes(info.internalFree)} libres sur ${StorageManager.formatBytes(info.internalTotal)}.",
                "Internal: ${StorageManager.formatBytes(info.internalUsed)} used, ${StorageManager.formatBytes(info.internalFree)} free of ${StorageManager.formatBytes(info.internalTotal)}.",
                "Dahili: ${StorageManager.formatBytes(info.internalUsed)} kullanılıyor, ${StorageManager.formatBytes(info.internalTotal)} alanın ${StorageManager.formatBytes(info.internalFree)} kadarı boş."
            )
            val sdLine = if (info.hasSd && info.sdTotal != null && info.sdUsed != null && info.sdFree != null) {
                pick(
                    lang,
                    "Carte SD : ${StorageManager.formatBytes(info.sdUsed)} utilisés, ${StorageManager.formatBytes(info.sdFree)} libres sur ${StorageManager.formatBytes(info.sdTotal)}.",
                    "SD card: ${StorageManager.formatBytes(info.sdUsed)} used, ${StorageManager.formatBytes(info.sdFree)} free of ${StorageManager.formatBytes(info.sdTotal)}.",
                    "SD kart: ${StorageManager.formatBytes(info.sdUsed)} kullanılıyor, ${StorageManager.formatBytes(info.sdTotal)} alanın ${StorageManager.formatBytes(info.sdFree)} kadarı boş."
                )
            } else {
                pick(lang, "Carte SD : absente.", "SD card: not found.", "SD kart: yok.")
            }
            return internalLine + "\n" + sdLine
        }
        if (FinishAppsVoice.isLicenseCommand(text)) {
            return pick(
                lang,
                "Orhun AI est distribué sous licence GNU GPL-3.0. Développeur : HARPUTOGLU David. Code source : https://github.com/davidharputoglu/Orhun_AI",
                "Orhun AI is released under the GNU GPL-3.0 license. Developer: HARPUTOGLU David. Source code: https://github.com/davidharputoglu/Orhun_AI",
                "Orhun AI, GNU GPL-3.0 lisansı altındadır. Geliştirici: HARPUTOGLU David. Kaynak kodu: https://github.com/davidharputoglu/Orhun_AI"
            )
        }
        if (FinishAppsVoice.isContributeCommand(text)) {
            return pick(
                lang,
                "Pour contribuer : lis CONTRIBUTING.md, ouvre une issue ou une pull request sur https://github.com/davidharputoglu/Orhun_AI. Les contributions restent sous licence GPL-3.0.",
                "To contribute: read CONTRIBUTING.md, then open an issue or a pull request on https://github.com/davidharputoglu/Orhun_AI. Contributions stay under GPL-3.0.",
                "Katkıda bulunmak için: CONTRIBUTING.md dosyasını oku, https://github.com/davidharputoglu/Orhun_AI adresinde bir issue veya pull request aç. Katkılar GPL-3.0 altında kalır."
            )
        }
        if (FinishAppsVoice.isGithubCommand(text)) {
            if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
            val opened = SystemActions.openUrl(app, "https://github.com/davidharputoglu/Orhun_AI")
            return if (opened) {
                pick(lang, "Dépôt GitHub ouvert dans le navigateur.", "GitHub repository opened in the browser.", "GitHub deposu tarayıcıda açıldı.")
            } else {
                pick(lang, "Impossible d’ouvrir le dépôt GitHub.", "Cannot open the GitHub repository.", "GitHub deposu açılamadı.")
            }
        }

        // ----- Autoriser / refuser une application -----
        Regex("^(?:autorise|autoriser|allow|permet|permets|izin ver)\\s+(.+)$").find(flat)?.let { m ->
            val resolved = resolveApp(app, m.groupValues[1].trim())
            if (resolved != null) {
                if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
                AppPermissionGate.setDecision(resolved.first, resolved.second, UserPreferences.PERMISSION_ALLOW)
                ActionLogger.log(app, prefs, ActionLogger.TYPE_PERMISSION, "Autorisé : ${resolved.second}")
                return pick(lang, "Application autorisée : ${resolved.second}.", "App allowed: ${resolved.second}.", "Uygulamaya izin verildi: ${resolved.second}.")
            }
        }
        Regex("^(?:refuse|refuser|deny|bloque|bloquer|engelle)\\s+(.+)$").find(flat)?.let { m ->
            val resolved = resolveApp(app, m.groupValues[1].trim())
            if (resolved != null) {
                if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
                AppPermissionGate.setDecision(resolved.first, resolved.second, UserPreferences.PERMISSION_DENY)
                ActionLogger.log(app, prefs, ActionLogger.TYPE_PERMISSION, "Refusé : ${resolved.second}")
                return context.getString(R.string.cmd_app_denied, resolved.second)
            }
        }

        // ----- Commandes personnalisées (profil actif uniquement) -----
        val customCommands = runCatching {
            val dao = OrhunApp.database.customCommandDao()
            val pid = prefs.activeProfileId
            if (pid > 0) dao.getAllEnabledForProfile(pid) else dao.getAllEnabled()
        }.getOrDefault(emptyList())
        if (customCommands.isNotEmpty()) {
            val match = CustomCommandEngine.match(text, customCommands.map { it.id to it.phrase })
            if (match != null) {
                val command = customCommands.firstOrNull { it.id == match.commandId }
                val action = CustomCommandEngine.formatAction(
                    command?.action ?: "", match.action, match.action, prefs.uiLanguage
                )
                if (childRestricted && !childAllowsCustomAction(action)) return childRestrictedMessage(lang)
                val done = runCustomAction(app, prefs, action)
                return context.getString(if (done) R.string.cmd_perso_done else R.string.cmd_perso_failed)
            }
        }

        // ----- E-mail, itinéraire, navigateur, vidéo YouTube, playlist Spotify -----
        AppIntents.parseEmailCommand(text)?.let { req ->
            if (childRestricted) return childRestrictedMessage(lang)
            val email = withContext(Dispatchers.IO) { resolveEmailAddress(app, req.recipient) }
            if (email == null) return context.getString(R.string.sec2_apps_email_unknown, req.recipient)
            val gate = gatePackage(app, prefs, resolveEmailPackage(app), null)
            if (gate != null) return gate
            val opened = SystemActions.composeEmail(app, email, req.subject, req.body)
            if (!opened) return context.getString(R.string.sec2_apps_email_failed)
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Email à $email")
            return pick(lang, "Email ouvert pour ${req.recipient}.", "Email opened for ${req.recipient}.", "${req.recipient} için e-posta açıldı.")
        }
        AppIntents.parseNavigationRequest(text)?.let { destination ->
            val maps = "com.google.android.apps.maps"
            val installed = SystemController.isPackageInstalled(app, maps)
            val pkg = if (installed) maps else resolveViewPackage(app, AppIntents.mapsGeoUri(destination))
            val gate = gatePackage(app, prefs, pkg, if (installed) "Google Maps" else null)
            if (gate != null) return gate
            val opened = SystemActions.openNavigation(app, destination)
            if (!opened) return context.getString(R.string.sec2_apps_nav_failed)
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Itinéraire : $destination")
            return pick(lang, "Itinéraire ouvert vers $destination.", "Directions opened to $destination.", "$destination için yol tarifi açıldı.")
        }
        AppIntents.parseBrowserSearch(text)?.let { query ->
            val pkg = resolveViewPackage(app, "https://www.google.com")
            val gate = gatePackage(app, prefs, pkg, null)
            if (gate != null) return gate
            val opened = SystemActions.openBrowserSearch(app, query)
            if (!opened) return context.getString(R.string.sec2_apps_browser_failed)
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Recherche navigateur : $query")
            return pick(lang, "Recherche ouverte dans le navigateur : $query", "Search opened in the browser: $query", "Tarayıcıda arama açıldı: $query")
        }
        if (AppIntents.isBrowserOpenCommand(text)) {
            val pkg = resolveViewPackage(app, "https://www.google.com")
            val gate = gatePackage(app, prefs, pkg, null)
            if (gate != null) return gate
            val opened = SystemActions.openBrowser(app)
            if (!opened) return context.getString(R.string.sec2_apps_browser_failed)
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Ouverture du navigateur")
            return pick(lang, "Navigateur ouvert.", "Browser opened.", "Tarayıcı açıldı.")
        }
        val looksLikeMessageOrFile = Regex(
            "\\b(envoie|envoies|envoyer|ecris|ecrire|programme|send|write|partage|partager|share|appelle|appeler|call|gonder|yolla|ara)\\b"
        ).containsMatchIn(flat) || Regex(
            "\\b(message|fichier|file|email|e-mail|courriel|whatsapp|telegram|signal|messenger|instagram|sms)\\b"
        ).containsMatchIn(flat)
        if (!looksLikeMessageOrFile) {
            FinishAppsMedia.parse(text)?.let { link ->
                return handleMediaLink(app, prefs, link)
            }
        }
        AppIntents.parseYoutubeVideoRequest(text)?.let { query ->
            val candidates = YouTubeApps.candidates(InstalledApps.launchable(app))
            if (candidates.size > 1) {
                YouTubeApps.storePending(
                    prefs.activeProfileId, candidates,
                    YouTubeApps.PendingAction(kind = YouTubeApps.PendingKind.SEARCH, query = query)
                )
                return YouTubeApps.question(lang, candidates)
            }
            if (candidates.size == 1) {
                val gate = gatePackage(app, prefs, candidates[0].packageName, candidates[0].label)
                if (gate != null) return gate
                val opened = YouTubeApps.openSearch(app, candidates[0].packageName, query)
                if (!opened) return context.getString(R.string.sec2_apps_action_failed, "YouTube")
                ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "YouTube vidéo : $query")
                return pick(lang, "YouTube ouvert pour : $query", "YouTube opened for: $query", "YouTube açıldı: $query")
            }
            val gate = gatePackage(app, prefs, "com.google.android.youtube", "YouTube")
            if (gate != null) return gate
            val opened = SystemController.searchYouTube(app, query)
            if (!opened) return context.getString(R.string.sec2_apps_action_failed, "YouTube")
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "YouTube vidéo : $query")
            return pick(lang, "YouTube ouvert pour : $query", "YouTube opened for: $query", "YouTube açıldı: $query")
        }
        AppIntents.parseSpotifyPlaylistRequest(text)?.let { name ->
            val gate = gatePackage(app, prefs, "com.spotify.music", "Spotify")
            if (gate != null) return gate
            val opened = SystemController.searchSpotifyPlaylist(app, name)
            if (!opened) return context.getString(R.string.sec2_apps_action_failed, "Spotify")
            ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Spotify playlist : $name")
            return pick(lang, "Spotify ouvert pour la playlist : $name", "Spotify opened for playlist: $name", "Spotify çalma listesi için açıldı: $name")
        }

        // ----- Actions précises dans YouTube et Spotify -----
        PreciseAppCommand.parse(text)?.let { precise ->
            return handlePreciseApp(app, prefs, precise)
        }

        // ----- Capture d'écran → note (service d'accessibilité requis) -----
        if (isScreenshotCommand(flat)) {
            return captureScreenshotToNote(app, prefs)
        }

        // ----- Commandes locales (ouvrir app, volume, médias, navigation) -----
        LocalCommandParser.parse(text)?.let { command ->
            return when (command) {
                is LocalCommand.OpenApp -> openWithGate(app, prefs, command.query)
                else -> {
                    if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(app, prefs)
                    SystemController.execute(
                        app, command,
                        app.getString(R.string.cmd_opened), app.getString(R.string.cmd_open_failed),
                        app.getString(R.string.cmd_volume_up), app.getString(R.string.cmd_volume_down),
                        app.getString(R.string.cmd_media_ok), app.getString(R.string.cmd_media_failed),
                        app.getString(R.string.cmd_nav_ok), app.getString(R.string.cmd_nav_failed)
                    ).also {
                        ActionLogger.log(app, prefs, ActionLogger.TYPE_APP_CONTROL, "Commande : $text")
                    }
                }
            }
        }

        // ----- Calcul et conversions -----
        Calculator.handle(text)?.let { result ->
            return if (result.ok) result.text else context.getString(R.string.cmd_calc_error)
        }

        // ----- Runes Orkhon : retranscription (runes -> texte normal) -----
        Regex(
            "^(?:déchiffre|déchiffrer|dechiffre|dechiffrer|décrypte|decrypte|décrypter|decrypter|retranscris|retranscrire|transcris|transcrire|décode|decode|décoder|decoder|çöz|coz|çözümle|cozumle)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(text)?.let { m ->
            return context.getString(R.string.cmd_runes_decoded, OrkhonRunes.fromOrkhon(m.groupValues[1].trim()))
        }

        // ----- Runes Orkhon : chiffrement (texte -> runes) -----
        Regex(
            "^(?:runes?|orkhon|orhon|chiffre|chiffrer|chiffrez|crypte|crypter|cryptez|şifre|sifre|şifrele|sifrele)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(text)?.let { m ->
            return context.getString(R.string.cmd_runes_result, OrkhonRunes.toOrkhon(m.groupValues[1].trim()))
        }

        // ----- Blocage rédaction en incognito -----
        if (prefs.incognito && Regex("^(ecris|ecrire|redige|rediger|write|draft|yaz)\\b").containsMatchIn(flat)) {
            return pick(lang, "La rédaction de documents est désactivée en mode incognito.", "Document writing is disabled in incognito mode.", "Gizli modda belge yazma kapalıdır.")
        }

        // ----- Heure / date -----
        if (flat in setOf("quelle heure est-il", "quelle heure il est", "il est quelle heure", "what time is it", "time", "saat kac", "saat kaç")) {
            val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            return context.getString(R.string.cmd_time, now)
        }
        if (flat in setOf("quelle date sommes-nous", "on est quel jour", "quel jour sommes-nous", "what is the date", "what's the date", "today's date", "bugun ayin kaci", "bugün ayın kaçı")) {
            val today = SimpleDateFormat("EEEE d MMMM yyyy", Locale.getDefault()).format(Date())
            return context.getString(R.string.cmd_date, today)
        }

        // ----- Agenda -----
        if (flat in setOf("mon agenda", "agenda", "agenda du jour", "mes rendez-vous", "rendez-vous du jour", "today's events", "agenda today", "ajanda", "bugunku ajanda")) {
            val events = runCatching { CalendarHelper.todayEvents(app) }.getOrDefault(emptyList())
            if (events.isEmpty()) return context.getString(R.string.cmd_agenda_empty)
            return events.joinToString("\n") { (title, time) -> "• $time  $title" }
        }
        parseEvent(lower)?.let { spec ->
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, spec.dayOffset)
                set(Calendar.HOUR_OF_DAY, spec.hour)
                set(Calendar.MINUTE, spec.minute)
                set(Calendar.SECOND, 0)
            }
            val ok = CalendarHelper.createEvent(app, spec.title, cal.timeInMillis, cal.timeInMillis + 3600_000L)
            return if (ok) context.getString(R.string.cmd_event_opening, spec.title) else context.getString(R.string.cmd_event_failed)
        }

        // ----- Rappels -----
        parseReminder(lower)?.let { (what, triggerAt) ->
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            ReminderScheduler.schedule(app, what, triggerAt)
            val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerAt))
            return context.getString(R.string.cmd_reminder_set, hm, what)
        }

        // ----- Envoi de fichier via application préférée -----
        AppIntents.parseFileCommand(text)?.let { req ->
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            if (IncognitoManager.isChildRestricted(prefs)) return context.getString(R.string.sched_msg_child_blocked)
            val path = req.filePath
            if (path.isNullOrBlank()) {
                return pick(
                    lang,
                    "Indique le chemin du fichier à envoyer, par exemple : envoie le fichier /sdcard/Download/rapport.pdf à ${req.target}.",
                    "Give the file path to send, for example: send file /sdcard/Download/report.pdf to ${req.target}.",
                    "Gönderilecek dosyanın yolunu yaz, örneğin: /sdcard/Download/rapor.pdf dosyasını ${req.target} kişisine gönder."
                )
            }
            val appLabel = PreferredApps.appLabel(req.app)
            val ok = runCatching { FileSharing.sharePath(app, path, app = req.app) }.getOrDefault(false)
            if (!ok) {
                return pick(
                    lang,
                    "Impossible de partager le fichier $path.",
                    "Cannot share the file $path.",
                    "$path dosyası paylaşılamadı."
                )
            }
            if (!prefs.incognito) {
                runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Fichier partagé ($appLabel) : $path") }
            }
            return pick(
                lang,
                "Fichier partagé via $appLabel.",
                "File shared via $appLabel.",
                "Dosya $appLabel ile paylaşıldı."
            )
        }

        // ----- Messages WhatsApp / SMS / applications tierces (immédiats ou programmés) -----
        val packCommands = withContext(Dispatchers.IO) {
            if (LanguagePacks.isBuiltIn(prefs.uiLanguage)) null
            else LanguagePacks.commands(app, prefs.uiLanguage)
        }
        val preferredMessageApp = PreferredApps.messageApp(prefs)
        val messageReq = MessageCommandParser.parse(text, preferredMessageApp)
            ?: packCommands?.let { MessageCommandParser.parseWithPack(text, preferredMessageApp, it) }
        if (messageReq != null && IncognitoWriteGate.blocks(app, prefs)) {
            return context.getString(R.string.incognito_write_blocked)
        }
        messageReq?.let { req -> return runMessageRequest(context, prefs, req) }

        // ----- Appels via l'application préférée (téléphone, WhatsApp, Telegram, Signal) -----
        AppIntents.parseCallCommand(text)?.let { req ->
            if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
            if (childRestricted) return childRestrictedMessage(lang)
            val recipient = withContext(Dispatchers.IO) { resolveMessageRecipient(app, req.target) }
                ?: return context.getString(R.string.sched_msg_contact_missing, req.target)
            val name = recipient.first
            val number = recipient.second
            val appLabel = PreferredApps.appLabel(req.app)
            if (req.app != PreferredApps.PHONE) {
                val gate = gatePackage(app, prefs, PreferredApps.packageFor(req.app), appLabel)
                if (gate != null) return gate
                val service = OrhunAccessibilityService.instance
                val accessibilityOn = service != null && OrhunAccessibilityService.isEnabled(app)
                val sendPkg = autoPackage(app, req.app)
                if (accessibilityOn && service != null && sendPkg != null && MessageSender.isInstalled(app, req.app)) {
                    val clicked = suspendCancellableCoroutine { cont ->
                        service.callAuto(sendPkg, number) { ok ->
                            if (cont.isActive) cont.resume(ok)
                        }
                    }
                    if (clicked) {
                        if (!prefs.incognito) {
                            runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Appel automatique ($appLabel) à $name") }
                        }
                        return pick(
                            lang,
                            "Appel lancé dans $appLabel pour $name.",
                            "Call started in $appLabel for $name.",
                            "$name için arama $appLabel içinde başlatıldı."
                        )
                    }
                    val fallbackOpen = MessageSender.openCall(app, req.app, number)
                    if (!fallbackOpen) {
                        return pick(
                            lang,
                            "Impossible d’ouvrir $appLabel pour appeler $name.",
                            "Cannot open $appLabel to call $name.",
                            "$name kişisini aramak için $appLabel açılamadı."
                        )
                    }
                    if (!prefs.incognito) {
                        runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Conversation d’appel ($appLabel) à $name") }
                    }
                    return pick(
                        lang,
                        "Conversation ouverte dans $appLabel, mais le bouton d’appel n’a pas été trouvé. Appuie sur Appeler.",
                        "Conversation opened in $appLabel, but the call button was not found. Tap Call.",
                        "$appLabel içinde sohbet açıldı ama arama düğmesi bulunamadı. Ara düğmesine bas."
                    )
                }
            }
            val ok = MessageSender.openCall(app, req.app, number)
            if (!ok) {
                return pick(
                    lang,
                    "Impossible d’ouvrir $appLabel pour appeler $name.",
                    "Cannot open $appLabel to call $name.",
                    "$name kişisini aramak için $appLabel açılamadı."
                )
            }
            if (!prefs.incognito) {
                runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Appel ($appLabel) à $name") }
            }
            return if (req.app == PreferredApps.PHONE) {
                pick(
                    lang,
                    "Appel de $name ouvert.",
                    "Call to $name opened.",
                    "$name için arama açıldı."
                )
            } else {
                pick(
                    lang,
                    "Conversation ouverte dans $appLabel pour appeler $name. Appuie sur Appeler.",
                    "Conversation opened in $appLabel to call $name. Tap Call.",
                    "$name kişisini aramak için $appLabel içinde sohbet açıldı. Ara düğmesine bas."
                )
            }
        }

        // ----- Météo -----
        val weatherCity = parseWeatherCity(lower, flat)
        if (weatherCity != null) {
            if (weatherCity.isBlank()) return context.getString(R.string.cmd_weather_ask_city)
            val decision = InternetGate.check(prefs.incognito, prefs.internetMode, prefs.internetConsent, IncognitoManager.isChildRestricted(prefs))
            if (decision != InternetDecision.ALLOWED) return gateMessage(app, prefs, decision)
            val info = withContext(Dispatchers.IO) { WeatherClient.forCity(weatherCity, lang) }
            ActionLogger.log(app, prefs, ActionLogger.TYPE_INTERNET, "Météo : $weatherCity")
            if (info.ok) {
                return context.getString(R.string.cmd_weather_fmt, info.city, formatTemp(info.temperatureC), info.description, info.windKmh.toInt())
            }
            return context.getString(R.string.cmd_weather_error, info.message.ifBlank { weatherCity })
        }

        // ----- Actualités -----
        if (flat in setOf("actualites", "les actualites", "actualite", "news", "the news", "haberler", "haber") || flat.startsWith("actualites ")) {
            val decision = InternetGate.check(prefs.incognito, prefs.internetMode, prefs.internetConsent, IncognitoManager.isChildRestricted(prefs))
            if (decision != InternetDecision.ALLOWED) return gateMessage(app, prefs, decision)
            val items = withContext(Dispatchers.IO) { NewsClient.top(lang, 5) }
            ActionLogger.log(app, prefs, ActionLogger.TYPE_INTERNET, "Actualités")
            if (items.isEmpty()) return context.getString(R.string.cmd_news_empty)
            return context.getString(R.string.cmd_news_header) + "\n" + items.mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString("\n")
        }

        // ----- Recherche de fichiers -----
        Regex("^(?:cherche|recherche|trouve|find|search)\\s+(?:le\\s+|la\\s+|les\\s+|mon\\s+|ma\\s+|mes\\s+)?fichiers?\\s+(.+)$").find(flat)?.let { m ->
            val query = m.groupValues[1].trim()
            val hits = withContext(Dispatchers.IO) { FileSearch.search(app, query, 8) }
            if (hits.isEmpty()) return context.getString(R.string.cmd_file_empty, query)
            return context.getString(R.string.cmd_file_header) + "\n" + hits.joinToString("\n") { "• ${it.name} (${formatSize(it.sizeBytes)}) — ${it.path}" }
        }

        // ----- Traduction -----
        if (Regex("^(?:traduis|traduire|translate|cevir|cevirir misin)\\b").containsMatchIn(flat)) {
            val rest = text.replaceFirst(Regex("(?i)^(traduis|traduire|translate|cevir|cevirir misin)\\s*"), "").trim()
            var body = rest
            var language: String? = null
            Regex("^(?:en|vers|to|into|in|→)\\s+([\\p{L}]+)\\s*[:\\-–]?\\s*(.*)$", RegexOption.DOT_MATCHES_ALL).find(rest)?.let { m ->
                val code = langCode(m.groupValues[1])
                if (code != null) {
                    language = code
                    body = m.groupValues[2].trim().ifBlank { rest }
                }
            }
            if (language == null) {
                Regex("^(.+?)\\s+(?:en|vers|to|into)\\s+([\\p{L}]+)$", RegexOption.DOT_MATCHES_ALL).find(rest)?.let { m ->
                    val code = langCode(m.groupValues[2])
                    if (code != null) {
                        language = code
                        body = m.groupValues[1].trim()
                    }
                }
            }
            val target = language ?: prefs.translateLang
            if (body.isBlank()) return context.getString(R.string.cmd_translate_need_text)
            val installed = runCatching { LlmEngine.installedModel(app) }.getOrNull()
            if (installed == null) return context.getString(R.string.cmd_translate_need_model)
            val translated = runCatching { Translator.translate(app, body, target) }.getOrDefault("")
            if (translated.isBlank()) return context.getString(R.string.cmd_translate_error)
            return translated
        }

        return null
    }

    // ---------- Actions précises et capture d'écran ----------

    private fun isScreenshotCommand(flat: String): Boolean {
        val norm = flat.replace('’', '\'').replace(Regex("\\s+"), " ").trim()
        if (norm in setOf("capture", "capture d'ecran", "screenshot", "ekran goruntusu", "ekran resmi")) return true
        return Regex(
            "^(?:(?:fais|faire|prends|prendre)\\s+)?(?:une\\s+)?(?:capture(?:\\s+d'ecran)?|screenshot|ekran goruntusu|ekran resmi)" +
                "(?:\\s+et\\s+(?:ajoute[- ]la|mets[- ]la)\\s+(?:au|dans le)\\s+bloc[- ]notes?)?$"
        ).matches(norm)
    }

    private suspend fun handlePreciseApp(
        context: Context,
        prefs: UserPreferences,
        precise: PreciseAppCommand.Result
    ): String {
        val lang = prefs.uiLanguage
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        val isYoutube = precise.target == PreciseAppCommand.Target.YOUTUBE
        if (isYoutube) {
            val candidates = YouTubeApps.candidates(InstalledApps.launchable(context))
            if (candidates.isNotEmpty()) {
                val link = FinishAppsMedia.parse(precise.query)
                    ?.takeIf { it.target == PreciseAppCommand.Target.YOUTUBE }
                val action = if (link != null) {
                    YouTubeApps.PendingAction(
                        kind = YouTubeApps.PendingKind.MEDIA,
                        uri = link.uri,
                        webFallback = link.webFallback,
                        linkKind = link.kind
                    )
                } else {
                    YouTubeApps.PendingAction(kind = YouTubeApps.PendingKind.SEARCH, query = precise.query)
                }
                if (candidates.size > 1) {
                    YouTubeApps.storePending(prefs.activeProfileId, candidates, action)
                    return YouTubeApps.question(lang, candidates)
                }
                return executeYouTubeAction(context, prefs, candidates.first(), action, lang)
            }
        }
        val pkg = if (isYoutube) "com.google.android.youtube" else "com.spotify.music"
        val label = if (isYoutube) "YouTube" else "Spotify"
        if (AppPermissionGate.isBankingApp(pkg, label)) return context.getString(R.string.cmd_app_bank_blocked, label)
        when (AppPermissionGate.getDecision(pkg)) {
            UserPreferences.PERMISSION_DENY -> return context.getString(R.string.cmd_app_denied, label)
            UserPreferences.PERMISSION_ONCE -> AppPermissionGate.consumeOnce(pkg)
            UserPreferences.PERMISSION_ALLOW -> Unit
            else -> return context.getString(R.string.cmd_app_ask, label)
        }
        FinishAppsMedia.parse(precise.query)?.let { link ->
            val openedLink = if (link.target == PreciseAppCommand.Target.YOUTUBE) {
                SystemController.openYouTubeMedia(context, link.uri, link.webFallback)
            } else {
                SystemController.openSpotifyMedia(context, link.uri, link.webFallback)
            }
            if (!openedLink) return "$label : ${context.getString(R.string.cmd_open_failed)}"
            ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "$label : ${link.kind} ${link.uri}")
            return context.getString(R.string.about2_cmd_precise_opened, label, precise.query)
        }
        val opened = if (isYoutube) SystemController.searchYouTube(context, precise.query)
        else SystemController.searchSpotify(context, precise.query)
        if (!opened) return "$label : ${context.getString(R.string.cmd_open_failed)}"
        ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "$label : ${precise.query}")

        // Si le service d'accessibilité est actif, tente de lancer le premier résultat
        // dont le texte contient la recherche. Sans service, l'application reste ouverte
        // sur les résultats : ce n'est pas bloquant.
        val service = OrhunAccessibilityService.instance
        if (service != null) {
            runCatching {
                delay(1800)
                withContext(Dispatchers.Main) {
                    service.clickByText(precise.query, exact = false)
                }
            }
        }
        return context.getString(R.string.about2_cmd_precise_opened, label, precise.query)
    }

    private suspend fun captureScreenshotToNote(context: Context, prefs: UserPreferences): String {
        val lang = prefs.uiLanguage
        if (prefs.incognito) return context.getString(R.string.incognito_save_blocked)
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        val service = OrhunAccessibilityService.instance
        if (service == null || !OrhunAccessibilityService.isEnabled(context)) {
            return pick(
                lang,
                "Active le service d’accessibilité Orhun dans Paramètres → Accessibilité pour faire une capture d’écran.",
                "Enable the Orhun accessibility service in Settings → Accessibility to take a screenshot.",
                "Ekran görüntüsü için Ayarlar → Erişilebilirlik bölümünde Orhun erişilebilirlik hizmetini aç."
            )
        }
        val file: File? = suspendCancellableCoroutine { cont ->
            service.takeScreenshot { created ->
                if (cont.isActive) cont.resume(created)
            }
        }
        if (file == null) {
            return pick(lang, "Capture d’écran impossible.", "Screenshot failed.", "Ekran görüntüsü alınamadı.")
        }
        val inserted = runCatching {
            OrhunApp.database.noteDao().insertNote(
                NoteEntity(
                    title = "Capture d’écran",
                    content = "",
                    imagePaths = file.name,
                    profileId = prefs.activeProfileId
                )
            )
        }.isSuccess
        if (!inserted) {
            return pick(
                lang,
                "Capture enregistrée, mais la note n’a pas pu être créée.",
                "Screenshot saved, but the note could not be created.",
                "Ekran görüntüsü kaydedildi ama not oluşturulamadı."
            )
        }
        ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "Capture d’écran")
        return pick(lang, "Capture d’écran ajoutée aux notes.", "Screenshot added to notes.", "Ekran görüntüsü notlara eklendi.")
    }

    // ---------- Applications ----------

    private val appAliases = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "whats app" to "com.whatsapp",
        "what s app" to "com.whatsapp",
        "what's app" to "com.whatsapp",
        "what'sapp" to "com.whatsapp",
        "what sapp" to "com.whatsapp",
        "whatsap" to "com.whatsapp",
        "watsap" to "com.whatsapp",
        "wats app" to "com.whatsapp",
        "watsapp" to "com.whatsapp",
        "whatapp" to "com.whatsapp",
        "whatapps" to "com.whatsapp",
        "ouate sape" to "com.whatsapp",
        "ouate-sape" to "com.whatsapp",
        "ouatesape" to "com.whatsapp",
        "ouatsape" to "com.whatsapp",
        "ouat sap" to "com.whatsapp",
        "ouate sap" to "com.whatsapp",
        "oua te sape" to "com.whatsapp",
        "whats up" to "com.whatsapp",
        "what's up" to "com.whatsapp",
        "whatsup" to "com.whatsapp",
        "spotify" to "com.spotify.music",
        "gmail" to "com.google.android.gm",
        "mail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "chrome" to "com.android.chrome",
        "telegram" to "org.telegram.messenger",
        "messenger" to "com.facebook.orca",
        "instagram" to "com.instagram.android",
        "signal" to "org.thoughtcrime.securesms",
        "youtube music" to "com.google.android.apps.youtube.music",
        "play store" to "com.android.vending",
        "sms" to "com.android.mms",
        "telephone" to "com.android.dialer",
        "phone" to "com.android.dialer",
        "photos" to "com.google.android.apps.photos",
        "galerie" to "com.google.android.apps.photos",
        "calendar" to "com.google.android.calendar",
        "agenda" to "com.google.android.calendar",
        "calculatrice" to "com.google.android.calculator",
        "camera" to "com.google.android.GoogleCamera",
        "appareil photo" to "com.google.android.GoogleCamera"
    )

    /** Nettoie un nom d'application dicté ou tapé (guillemets et ponctuation autour). */
    private fun cleanAppQuery(raw: String): String =
        raw.trim().trim('?', '!', '.', ',', ';', ':', '"', '\'', '«', '»', '“', '”').trim()

    private val openAppVerbs = setOf(
        "ouvre", "ouvrir", "lance", "lancer", "open", "launch", "start",
        "aç", "açar", "başlat", "autorise", "autoriser", "allow", "refuse", "refuser", "deny"
    )

    /** Vrai si [raw] est court et ressemble à un nom d'application seul (1 à 3 mots). */
    internal fun isBareAppQuery(raw: String): Boolean {
        val clean = cleanAppQuery(raw)
        if (clean.isEmpty() || clean.length > 40) return false
        val words = clean.lowercase(Locale.ROOT).split(Regex("\\s+"))
        if (words.size > 3) return false
        return words.first() !in openAppVerbs
    }

    /** Paquet correspondant à un alias connu d'application, ou null si aucun ne correspond. */
    internal fun aliasPackage(raw: String): String? {
        val q = cleanAppQuery(raw).lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        val qNorm = PhoneticMatcher.normalize(q)
        if (qNorm.isEmpty()) return null
        appAliases.entries.firstOrNull { PhoneticMatcher.normalize(it.key) == qNorm }?.let { return it.value }
        val fuzzyAlias = PhoneticMatcher.bestMatch(
            qNorm,
            appAliases.keys.filter { PhoneticMatcher.normalize(it).length >= 5 },
            15
        )
        return fuzzyAlias?.let { appAliases[it] }
    }

    internal fun resolveApp(context: Context, query: String): Pair<String, String>? {
        val pm = context.packageManager
        val q = cleanAppQuery(query).lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        if (PhoneticMatcher.normalize(q).isEmpty()) return null
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        fun appForPackage(pkg: String): Pair<String, String>? {
            val info = apps.firstOrNull { it.packageName == pkg }
            if (info != null) {
                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg)
                return pkg to label
            }
            if (Regex("[a-z0-9_]+(\\.[a-z0-9_]+)+").matches(pkg) &&
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            ) return pkg to pkg
            return null
        }
        // 0. Nom précis d'une version de YouTube (« youtube pro sam mod »).
        if (YouTubeApps.isYoutubeRelatedQuery(q) && !YouTubeApps.isGenericYoutubeQuery(q)) {
            InstalledApps.match(q, YouTubeApps.candidates(InstalledApps.launchable(context)))
                ?.let { return it.packageName to it.label }
        }
        // 1. Alias exact ou proche (« whatapps », « ouate sape » → WhatsApp).
        aliasPackage(q)?.let { pkg -> appForPackage(pkg)?.let { return it } }
        if (Regex("[a-z0-9_]+(\\.[a-z0-9_]+)+").matches(q)) appForPackage(q)?.let { return it }
        // 2. N'importe quelle application lancable : nom exact, début, partie du nom,
        //    mots dans un autre ordre ou petite faute de frappe / reconnaissance vocale.
        return InstalledApps.match(q, InstalledApps.launchable(context))
            ?.let { it.packageName to it.label }
    }

    /** Ouvre une application avec les mêmes contrôles que « ouvre <application> ». */
    internal suspend fun openAppByName(context: Context, prefs: UserPreferences, query: String): String =
        openWithGate(context, prefs, query)

    /** Exécute une demande de message (fixe ou comprise par l'IA) avec tous les contrôles. */
    internal suspend fun runMessageRequest(
        context: Context,
        prefs: UserPreferences,
        req: MessageRequest
    ): String {
        val app = context.applicationContext
        val lang = prefs.uiLanguage
        val childRestricted = IncognitoManager.isChildRestricted(prefs)
        if (IncognitoWriteGate.blocks(app, prefs)) return context.getString(R.string.incognito_write_blocked)
        if (childRestricted) {
            // Profil Enfant : message autorisé uniquement vers un contact déjà enregistré.
            val trimmedTarget = req.target.trim()
            val targetDigits = trimmedTarget.filter { it.isDigit() }
            val phoneLike = targetDigits.length >= 6 &&
                trimmedTarget.all { it.isDigit() || it == '+' || it == ' ' || it == '.' || it == '-' || it == '(' || it == ')' }
            val knownContact = !phoneLike && runCatching {
                withContext(Dispatchers.IO) {
                    com.harputoglu.orhun.data.repository.ContactRepository(app).searchContacts(trimmedTarget)
                }
            }.getOrDefault(emptyList()).any { !it.phoneNumber.isNullOrBlank() }
            if (!knownContact) return childRestrictedMessage(lang)
        }
        val recipient = withContext(Dispatchers.IO) { resolveMessageRecipient(app, req.target) }
        if (recipient == null) {
            return context.getString(R.string.sched_msg_contact_missing, req.target)
        }
        val name = recipient.first
        val number = recipient.second
        val appLabel = MessageSender.appLabel(req.app)
        // Envoi automatique générique (WhatsApp, Telegram, Messenger, Signal, Instagram) :
        // service d'accessibilité Orhun actif + application autorisée.
        val isWhatsApp = req.app == PreferredApps.WHATSAPP
        val autoPermissionPkg = PreferredApps.packageFor(req.app)
        val autoInstalled = autoPermissionPkg != null && MessageSender.isInstalled(app, req.app)
        val accessibilityOn = OrhunAccessibilityService.instance != null && OrhunAccessibilityService.isEnabled(app)
        val sendPackage = if (autoPermissionPkg != null) autoPackage(app, req.app) else null
        val targetDigits = number.filter { it.isDigit() }
        val targetIsPhone = targetDigits.length >= 6 &&
            number.count { it.isDigit() || it in " +-()." } == number.length
        val autoSupported = autoPermissionPkg != null && PreferredApps.supportsAutoSend(req.app) &&
            req.message.isNotBlank() &&
            !(req.app == PreferredApps.INSTAGRAM && targetIsPhone) &&
            PreferredApps.conversationUri(req.app, number, req.message) != null
        val appDecision = if (autoPermissionPkg != null) {
            runCatching { AppPermissionGate.getDecision(autoPermissionPkg) }
                .getOrDefault(UserPreferences.PERMISSION_ASK)
        } else ""
        val permissionOk = appDecision == UserPreferences.PERMISSION_ALLOW ||
            appDecision == UserPreferences.PERMISSION_ONCE
        val autoReady = !childRestricted && autoSupported && accessibilityOn && autoInstalled && permissionOk
        val sched = req.schedule
        if (sched != null) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, sched.dayOffset)
                set(Calendar.HOUR_OF_DAY, sched.hour)
                set(Calendar.MINUTE, sched.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                // Heure déjà passée aujourd'hui : on programme pour demain.
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val item = ScheduledMessageStore.add(app, req.app, number, name, req.message, cal.timeInMillis)
            val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.triggerAt))
            if (!prefs.incognito) {
                runCatching {
                    ActionLogger.log(app, prefs, ActionLogger.TYPE_SYSTEM, "Message programmé ($appLabel) à $name pour $hm")
                }
            }
            // L'envoi programmé automatique n'est câblé que pour WhatsApp (ScheduledMessageReceiver).
            return if (isWhatsApp && autoReady) {
                context.getString(R.string.sched_msg_scheduled_auto, hm, name, appLabel)
            } else {
                val base = context.getString(R.string.sched_msg_scheduled_fmt, hm, name, appLabel)
                if (isWhatsApp) base + " " + context.getString(R.string.sched_msg_auto_needs) else base
            }
        }
        // Envoi immédiat.
        if (!childRestricted && autoSupported && accessibilityOn && autoInstalled && autoPermissionPkg != null) {
            if (appDecision == UserPreferences.PERMISSION_ASK) {
                return context.getString(R.string.cmd_app_ask, appLabel)
            }
            if (appDecision == UserPreferences.PERMISSION_DENY) {
                return context.getString(R.string.cmd_app_denied, appLabel)
            }
        }
        if (autoReady && sendPackage != null && autoPermissionPkg != null) {
            val service = OrhunAccessibilityService.instance
            if (service != null) {
                if (appDecision == UserPreferences.PERMISSION_ONCE) {
                    runCatching { AppPermissionGate.consumeOnce(autoPermissionPkg) }
                }
                service.sendMessageAuto(sendPackage, number, req.message) { }
                if (!prefs.incognito) {
                    runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Message $appLabel automatique à $name") }
                }
                return context.getString(R.string.sched_msg_sending_auto, name, appLabel)
            }
        }
        val opened = MessageSender.open(app, req.app, number, req.message)
        if (!opened) return context.getString(R.string.sched_msg_open_failed, appLabel)
        if (!prefs.incognito) {
            runCatching { ActionLogger.log(app, prefs, ActionLogger.TYPE_CONTACT, "Message ($appLabel) à $name") }
        }
        return context.getString(R.string.sched_msg_open_ok, appLabel, name)
    }

    private suspend fun openWithGate(context: Context, prefs: UserPreferences, query: String): String {
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        if (YouTubeApps.isGenericYoutubeQuery(query)) {
            val candidates = YouTubeApps.candidates(InstalledApps.launchable(context))
            if (candidates.size > 1) {
                YouTubeApps.storePending(
                    prefs.activeProfileId, candidates,
                    YouTubeApps.PendingAction(kind = YouTubeApps.PendingKind.OPEN)
                )
                return YouTubeApps.question(prefs.uiLanguage, candidates)
            }
            if (candidates.size == 1) {
                return executeYouTubeAction(
                    context, prefs, candidates.first(),
                    YouTubeApps.PendingAction(kind = YouTubeApps.PendingKind.OPEN),
                    prefs.uiLanguage
                )
            }
        }
        val resolved = resolveApp(context, query)
        if (resolved == null) {
            return if (SystemController.openApp(context, query)) "$query : ${context.getString(R.string.cmd_opened)}"
            else "$query : ${context.getString(R.string.cmd_open_failed)}"
        }
        val (pkg, label) = resolved
        if (AppPermissionGate.isBankingApp(pkg, label)) return context.getString(R.string.cmd_app_bank_blocked, label)
        return when (AppPermissionGate.getDecision(pkg)) {
            UserPreferences.PERMISSION_DENY -> context.getString(R.string.cmd_app_denied, label)
            UserPreferences.PERMISSION_ALLOW -> {
                val opened = SystemController.openApp(context, pkg)
                if (opened) ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "Ouverture de $label")
                "$label : ${context.getString(if (opened) R.string.cmd_opened else R.string.cmd_open_failed)}"
            }
            UserPreferences.PERMISSION_ONCE -> {
                AppPermissionGate.consumeOnce(pkg)
                val opened = SystemController.openApp(context, pkg)
                if (opened) ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "Ouverture de $label")
                "$label : ${context.getString(if (opened) R.string.cmd_opened else R.string.cmd_open_failed)}"
            }
            else -> context.getString(R.string.cmd_app_ask, label)
        }
    }

    /** Ouvre l'application YouTube choisie et exécute l'action demandée, avec les contrôles habituels. */
    private suspend fun executeYouTubeAction(
        context: Context,
        prefs: UserPreferences,
        app: InstalledApps.App,
        action: YouTubeApps.PendingAction,
        lang: String
    ): String {
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        if (IncognitoManager.isChildRestricted(prefs)) return context.getString(R.string.cmd_blocked_child)
        val pkg = app.packageName
        val label = app.label
        if (AppPermissionGate.isBankingApp(pkg, label)) return context.getString(R.string.cmd_app_bank_blocked, label)
        when (AppPermissionGate.getDecision(pkg)) {
            UserPreferences.PERMISSION_DENY -> return context.getString(R.string.cmd_app_denied, label)
            UserPreferences.PERMISSION_ONCE -> AppPermissionGate.consumeOnce(pkg)
            UserPreferences.PERMISSION_ALLOW -> Unit
            else -> return context.getString(R.string.cmd_app_ask, label)
        }
        val opened = when (action.kind) {
            YouTubeApps.PendingKind.OPEN -> YouTubeApps.launchApp(context, pkg)
            YouTubeApps.PendingKind.SEARCH -> YouTubeApps.openSearch(context, pkg, action.query)
            YouTubeApps.PendingKind.MEDIA -> YouTubeApps.openMedia(context, pkg, action.uri, action.webFallback)
        }
        if (!opened) return "$label : ${context.getString(R.string.cmd_open_failed)}"
        when (action.kind) {
            YouTubeApps.PendingKind.OPEN ->
                ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "Ouverture de $label")
            YouTubeApps.PendingKind.SEARCH ->
                ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "$label : ${action.query}")
            YouTubeApps.PendingKind.MEDIA ->
                ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "$label : ${action.linkKind} ${action.uri}")
        }
        return when (action.kind) {
            YouTubeApps.PendingKind.OPEN -> "$label : ${context.getString(R.string.cmd_opened)}"
            YouTubeApps.PendingKind.SEARCH -> context.getString(R.string.about2_cmd_precise_opened, label, action.query)
            YouTubeApps.PendingKind.MEDIA -> pick(
                lang,
                "Média précis ouvert dans $label (${action.linkKind}).",
                "Exact media opened in $label (${action.linkKind}).",
                "$label içinde tam medya açıldı (${action.linkKind})."
            )
        }
    }

    private fun blockedAppControl(context: Context, prefs: UserPreferences): String {
        val lang = prefs.uiLanguage
        return if (IncognitoManager.isChildRestricted(prefs)) context.getString(R.string.cmd_blocked_child)
        else pick(lang, "Le contrôle d’applications est désactivé en mode incognito.", "App control is disabled in incognito mode.", "Gizli modda uygulama kontrolü kapalıdır.")
    }

    private suspend fun runCustomAction(context: Context, prefs: UserPreferences, spec: String): Boolean {
        val idx = spec.indexOf(':')
        val key = (if (idx >= 0) spec.substring(0, idx) else spec).trim().lowercase(Locale.ROOT)
        val value = if (idx >= 0) spec.substring(idx + 1).trim() else ""
        if (IncognitoManager.isChildRestricted(prefs) && !childAllowsCustomAction(spec)) return false
        return when (key) {
            "open", "app", "open_app" -> if (!IncognitoManager.allowsAppControl(prefs)) false
            else ScenarioExecutor.execute(context, ScenarioEngine.ACT_OPEN_APP, value, prefs)
            "notify", "notification" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_NOTIFY, value, prefs)
            "speak", "say" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_SPEAK, value, prefs)
            "url", "link" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_URL, value, prefs)
            "note" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_NOTE, value, prefs)
            "theme" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_THEME, value, prefs)
            "incognito" -> ScenarioExecutor.execute(
                context,
                if (value.lowercase(Locale.ROOT) in setOf("on", "true", "1", "oui", "aç")) ScenarioEngine.ACT_INCOGNITO_ON else ScenarioEngine.ACT_INCOGNITO_OFF,
                value, prefs
            )
            "sms" -> if (!IncognitoManager.allowsAppControl(prefs)) false
            else ScenarioExecutor.execute(context, ScenarioEngine.ACT_SMS, value, prefs)
            "call", "appel", "appeler" -> if (!IncognitoManager.allowsAppControl(prefs)) false
            else ScenarioExecutor.execute(context, ScenarioEngine.ACT_CALL, value, prefs)
            "clipboard", "copy", "copier", "copie" ->
                ScenarioExecutor.execute(context, ScenarioEngine.ACT_CLIPBOARD, value, prefs)
            "translate", "traduire", "traduis" ->
                ScenarioExecutor.execute(context, ScenarioEngine.ACT_TRANSLATE, value, prefs)
            "read", "read_aloud", "lire" ->
                ScenarioExecutor.execute(context, ScenarioEngine.ACT_READ_ALOUD, value, prefs)
            "wifi" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_WIFI_PANEL, value, prefs)
            "bluetooth" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_BLUETOOTH_PANEL, value, prefs)
            "airplane", "avion" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_AIRPLANE_PANEL, value, prefs)
            "internet_on" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_INTERNET_ON, value, prefs)
            "internet_off" -> ScenarioExecutor.execute(context, ScenarioEngine.ACT_INTERNET_OFF, value, prefs)
            "reminder", "rappel" -> {
                if (IncognitoWriteGate.blocks(context, prefs)) false
                else {
                    val trigger = System.currentTimeMillis() + 60_000L
                    ReminderScheduler.schedule(context, value.ifBlank { "Rappel" }, trigger)
                    true
                }
            }
            else -> false
        }
    }

    // ---------- Analyse des phrases ----------

    private fun parseWeatherCity(lower: String, flat: String): String? {
        Regex("^(?:quelle est la |quel temps fait-il a |la )?meteo(?:\\s+(?:a|pour|de|en|sur))?\\s+(.+)$").find(flat)?.let { return it.groupValues[1].trim() }
        if (flat == "meteo" || flat == "la meteo" || flat == "weather") return ""
        Regex("^(?:what(?:'s| is) the )?weather(?:\\s+(?:in|for|at))?\\s+(.+)$").find(lower)?.let { return it.groupValues[1].trim() }
        Regex("^hava durumu\\s+(.+)$").find(lower)?.let { return it.groupValues[1].trim() }
        Regex("^(.+?)\\s+hava durumu(?: nasil)?$").find(flat)?.let { return it.groupValues[1].trim() }
        if (flat == "hava durumu") return ""
        return null
    }

    private fun parseReminder(lower: String): Pair<String, Long>? {
        val m1 = Regex("^(?:rappelle[- ]moi(?:\\s+de)?|rappel(?:\\s+de)?|remind me to|reminder)\\s+(.+?)\\s+(?:à|a|pour|at|for)\\s+(\\d{1,2})\\s*(?:h|:|\\.)\\s*(\\d{0,2})\\s*(am|pm)?$").find(lower)
        if (m1 != null) {
            var hour = m1.groupValues[2].toIntOrNull() ?: return null
            val minute = m1.groupValues[3].toIntOrNull() ?: 0
            val ampm = m1.groupValues[4]
            if (ampm == "pm" && hour < 12) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            if (hour !in 0..23 || minute !in 0..59) return null
            return m1.groupValues[1].trim() to nextOccurrence(hour, minute)
        }
        val m2 = Regex("^hatirlat\\s+(.+?)\\s+saat\\s+(\\d{1,2})[:.](\\d{2})$").find(stripAccents(lower))
        if (m2 != null) {
            val hour = m2.groupValues[2].toIntOrNull() ?: return null
            val minute = m2.groupValues[3].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return m2.groupValues[1].trim() to nextOccurrence(hour, minute)
        }
        val m3 = Regex("^(?:rappelle[- ]moi(?:\\s+de)?|rappel(?:\\s+de)?|remind me to)\\s+(.+?)\\s+dans\\s+(\\d+)\\s*(?:minutes?|min|heures?|hours?)$").find(lower)
        if (m3 != null) {
            val n = m3.groupValues[2].toLongOrNull() ?: return null
            val unit = if (lower.contains("heure") || lower.contains("hour")) 3_600_000L else 60_000L
            return m3.groupValues[1].trim() to (System.currentTimeMillis() + n * unit)
        }
        return null
    }

    private fun nextOccurrence(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    private data class EventSpec(val title: String, val dayOffset: Int, val hour: Int, val minute: Int)

    private fun parseEvent(lower: String): EventSpec? {
        if (!Regex("(rendez-vous|rdv|réunion|reunion|event|meeting|randevu)").containsMatchIn(lower)) return null
        val m = Regex("^(?:ajoute[rz]?\\s+(?:un\\s+|une\\s+)?|crée\\s+|cree\\s+|planifie\\s+|add\\s+|create\\s+|ekle\\s+)?(?:rendez-vous|rdv|réunion|reunion|event|meeting|randevu)\\s*(?:avec\\s+)?(.+?)\\s+(demain|aujourd'hui|aujourd’hui|tomorrow|today|yarın|yarin)?\\s*(?:à|a|at|saat)?\\s*(\\d{1,2})\\s*(?:h|:|\\.)\\s*(\\d{2})?\\s*$").find(lower) ?: return null
        val title = m.groupValues[1].trim().ifBlank { "Rendez-vous" }
        val dayWord = m.groupValues[2]
        val dayOffset = if (dayWord in setOf("demain", "tomorrow", "yarin", "yarın")) 1 else 0
        val hour = m.groupValues[3].toIntOrNull() ?: return null
        val minute = m.groupValues[4].toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return EventSpec(title, dayOffset, hour, minute)
    }

    private fun langCode(raw: String): String? {
        val key = stripAccents(raw.lowercase(Locale.ROOT)).trim()
        val aliases = mapOf(
            "francais" to "fr", "french" to "fr", "fransizca" to "fr", "fr" to "fr",
            "anglais" to "en", "english" to "en", "ingilizce" to "en", "en" to "en",
            "turc" to "tr", "turkish" to "tr", "turkce" to "tr", "tr" to "tr",
            "espagnol" to "es", "spanish" to "es", "ispanyolca" to "es",
            "allemand" to "de", "german" to "de", "almanca" to "de",
            "italien" to "it", "italian" to "it", "italyanca" to "it",
            "portugais" to "pt", "portuguese" to "pt",
            "russe" to "ru", "russian" to "ru", "rusca" to "ru",
            "arabe" to "ar", "arabic" to "ar", "arapca" to "ar",
            "chinois" to "zh", "chinese" to "zh", "cince" to "zh",
            "japonais" to "ja", "japanese" to "ja", "japonca" to "ja",
            "coreen" to "ko", "korean" to "ko", "korece" to "ko",
            "hindi" to "hi", "latin" to "la",
            "azeri" to "az", "azerbaijani" to "az", "azerbaycanca" to "az", "azerbaycan" to "az",
            "kazakh" to "kk", "kazakca" to "kk", "kazak" to "kk",
            "ouzbek" to "uz", "uzbek" to "uz", "ozbekce" to "uz",
            "turkmene" to "tk", "turkmen" to "tk", "turkmence" to "tk",
            "kirghize" to "ky", "kyrgyz" to "ky", "kirgizca" to "ky",
            "tatar" to "tt", "tatarça" to "tt", "tatarca" to "tt",
            "bachkir" to "ba", "bashkir" to "ba",
            "ouighour" to "ug", "uighur" to "ug", "uyghur" to "ug",
            "yakoute" to "sah", "yakut" to "sah", "sakha" to "sah",
            "gagaouze" to "gag", "gagauz" to "gag",
            "karakalpak" to "kaa", "karakalpake" to "kaa"
        )
        aliases[key]?.let { return it }
        if (Translator.LANGUAGES.containsKey(key)) return key
        for ((code, name) in Translator.LANGUAGES) {
            if (stripAccents(name.lowercase(Locale.ROOT)) == key) return code
        }
        return null
    }

    /** Retrouve le nom et le numéro d'un contact (ou accepte directement un numéro). */
    private suspend fun resolveMessageRecipient(app: Context, target: String): Pair<String, String>? {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return null
        val digits = trimmed.filter { it.isDigit() }
        val looksLikeNumber = digits.length >= 6 &&
            trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '.' || it == '-' || it == '(' || it == ')' }
        if (looksLikeNumber) return trimmed to trimmed
        val contacts = runCatching {
            com.harputoglu.orhun.data.repository.ContactRepository(app).searchContacts(trimmed)
        }.getOrDefault(emptyList())
        val found = contacts.firstOrNull { !it.phoneNumber.isNullOrBlank() } ?: return null
        return found.name to found.phoneNumber.orEmpty()
    }

    private fun gateMessage(context: Context, prefs: UserPreferences, decision: InternetDecision): String = when (decision) {
        InternetDecision.BLOCKED_INCOGNITO -> if (IncognitoManager.isChildRestricted(prefs)) context.getString(R.string.cmd_blocked_child) else context.getString(R.string.web_incognito_blocked)
        InternetDecision.BLOCKED_OFFLINE -> context.getString(R.string.web_offline)
        InternetDecision.NEED_CONSENT -> context.getString(R.string.web_need_consent)
        InternetDecision.ALLOWED -> ""
    }

    private fun formatTemp(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1_000_000_000L -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.US, "%.0f KB", bytes / 1_000.0)
        else -> "$bytes B"
    }

    // ---------- Aides applications tierces ----------

    /** Contrôle incognito, profil enfant et permission par application avant une action tierce. */
    private suspend fun gatePackage(
        context: Context,
        prefs: UserPreferences,
        pkg: String?,
        label: String?
    ): String? {
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        if (IncognitoManager.isChildRestricted(prefs)) return context.getString(R.string.cmd_blocked_child)
        if (pkg.isNullOrBlank() || pkg == context.packageName || pkg == "android") return null
        val safeLabel = label?.takeIf { it.isNotBlank() } ?: packageLabel(context, pkg)
        if (AppPermissionGate.isBankingApp(pkg, safeLabel)) return context.getString(R.string.cmd_app_bank_blocked, safeLabel)
        return when (AppPermissionGate.getDecision(pkg)) {
            UserPreferences.PERMISSION_DENY -> context.getString(R.string.cmd_app_denied, safeLabel)
            UserPreferences.PERMISSION_ONCE -> {
                AppPermissionGate.consumeOnce(pkg)
                null
            }
            UserPreferences.PERMISSION_ALLOW -> null
            else -> context.getString(R.string.cmd_app_ask, safeLabel)
        }
    }

    private fun packageLabel(context: Context, pkg: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg

    /** Paquet qui traite une intention VIEW (navigateur, cartes…), ou null si inconnu. */
    private fun resolveViewPackage(context: Context, uri: String): String? = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    }.getOrNull()?.takeIf { it.isNotBlank() && it != "android" }

    /** Paquet e-mail probable (Gmail si installé, sinon application qui traite mailto:). */
    private fun resolveEmailPackage(context: Context): String? {
        if (SystemController.isPackageInstalled(context, "com.google.android.gm")) return "com.google.android.gm"
        return runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:test@example.com"))
            context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        }.getOrNull()?.takeIf { it.isNotBlank() && it != "android" && it != context.packageName }
    }

    /** Adresse e-mail directe ou cherchée dans les contacts (nom ou partie du nom). */
    private fun resolveEmailAddress(context: Context, recipient: String): String? {
        val clean = recipient.trim().trim('<', '>', '"', '\'')
        if (clean.isEmpty()) return null
        if (AppIntents.isValidEmail(clean)) return clean
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val want = stripAccents(clean.lowercase(Locale.ROOT))
        if (want.isEmpty()) return null
        var exact: String? = null
        var partial: String? = null
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Email.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Email.ADDRESS,
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                val addrIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
                if (addrIdx < 0) return@use
                var rows = 0
                while (c.moveToNext() && rows < 4000) {
                    rows++
                    val address = c.getString(addrIdx)?.trim().orEmpty()
                    if (address.isEmpty()) continue
                    val name = if (nameIdx >= 0) {
                        stripAccents(c.getString(nameIdx).orEmpty().lowercase(Locale.ROOT))
                    } else ""
                    if (name == want) {
                        exact = address
                        break
                    }
                    if (partial == null && want.length >= 3 && name.isNotEmpty() &&
                        (name.contains(want) || want.contains(name))
                    ) {
                        partial = address
                    }
                }
            }
        }
        return exact ?: partial
    }

    // ---------- Aides : profil Enfant, envoi automatique, liens précis ----------

    internal fun childFilterMessage(lang: String): String = pick(
        lang,
        "Ce sujet n’est pas autorisé dans le profil Enfant.",
        "This topic is not allowed in the Child profile.",
        "Bu konu Çocuk profilinde izinli değil."
    )

    private fun childRestrictedMessage(lang: String): String = pick(
        lang,
        "Cette commande est limitée dans le profil Enfant.",
        "This command is restricted in the Child profile.",
        "Bu komut Çocuk profilinde sınırlandırılmıştır."
    )

    private fun permissionLabel(decision: String, lang: String): String = when (decision) {
        UserPreferences.PERMISSION_ALLOW -> pick(lang, "autorisée", "allowed", "izinli")
        UserPreferences.PERMISSION_DENY -> pick(lang, "refusée", "denied", "reddedildi")
        UserPreferences.PERMISSION_ONCE -> pick(lang, "une seule fois", "once", "bir kez")
        else -> pick(lang, "à demander", "ask", "sorulacak")
    }

    private fun childAllowsCustomAction(spec: String): Boolean {
        val idx = spec.indexOf(':')
        val key = (if (idx >= 0) spec.substring(0, idx) else spec).trim().lowercase(Locale.ROOT)
        val allowed = setOf(
            "notify", "notification", "speak", "say", "note", "translate", "traduire", "traduis",
            "read", "read_aloud", "lire", "reminder", "rappel", "theme", "clipboard", "copy", "copier", "copie"
        )
        return key in allowed
    }

    /** Paquet à ouvrir pour l'envoi automatique (WhatsApp Business accepté s'il est seul installé). */
    private fun autoPackage(context: Context, appId: String): String? {
        val base = PreferredApps.packageFor(appId) ?: return null
        if (appId == PreferredApps.WHATSAPP) {
            return when {
                SystemController.isPackageInstalled(context, "com.whatsapp") -> "com.whatsapp"
                SystemController.isPackageInstalled(context, "com.whatsapp.w4b") -> "com.whatsapp.w4b"
                else -> null
            }
        }
        return if (SystemController.isPackageInstalled(context, base)) base else null
    }

    private suspend fun handleMediaLink(
        context: Context,
        prefs: UserPreferences,
        link: FinishAppsMedia.MediaLink
    ): String {
        val lang = prefs.uiLanguage
        if (!IncognitoManager.allowsAppControl(prefs)) return blockedAppControl(context, prefs)
        if (link.target == PreciseAppCommand.Target.YOUTUBE) {
            val candidates = YouTubeApps.candidates(InstalledApps.launchable(context))
            if (candidates.size > 1) {
                YouTubeApps.storePending(
                    prefs.activeProfileId, candidates,
                    YouTubeApps.PendingAction(
                        kind = YouTubeApps.PendingKind.MEDIA,
                        uri = link.uri,
                        webFallback = link.webFallback,
                        linkKind = link.kind
                    )
                )
                return YouTubeApps.question(lang, candidates)
            }
            if (candidates.size == 1) {
                val chosen = candidates.first()
                val gate = gatePackage(context, prefs, chosen.packageName, chosen.label)
                if (gate != null) return gate
                val opened = YouTubeApps.openMedia(context, chosen.packageName, link.uri, link.webFallback)
                if (!opened) return "${chosen.label} : ${context.getString(R.string.cmd_open_failed)}"
                ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "${chosen.label} : ${link.kind} ${link.uri}")
                return pick(
                    lang,
                    "Média précis ouvert dans ${chosen.label} (${link.kind}).",
                    "Exact media opened in ${chosen.label} (${link.kind}).",
                    "${chosen.label} içinde tam medya açıldı (${link.kind})."
                )
            }
        }
        val isYoutube = link.target == PreciseAppCommand.Target.YOUTUBE
        val pkg = if (isYoutube) "com.google.android.youtube" else "com.spotify.music"
        val label = if (isYoutube) "YouTube" else "Spotify"
        if (AppPermissionGate.isBankingApp(pkg, label)) return context.getString(R.string.cmd_app_bank_blocked, label)
        when (AppPermissionGate.getDecision(pkg)) {
            UserPreferences.PERMISSION_DENY -> return context.getString(R.string.cmd_app_denied, label)
            UserPreferences.PERMISSION_ONCE -> AppPermissionGate.consumeOnce(pkg)
            UserPreferences.PERMISSION_ALLOW -> Unit
            else -> return context.getString(R.string.cmd_app_ask, label)
        }
        val opened = if (isYoutube) {
            SystemController.openYouTubeMedia(context, link.uri, link.webFallback)
        } else {
            SystemController.openSpotifyMedia(context, link.uri, link.webFallback)
        }
        if (!opened) return "$label : ${context.getString(R.string.cmd_open_failed)}"
        ActionLogger.log(context, prefs, ActionLogger.TYPE_APP_CONTROL, "$label : ${link.kind} ${link.uri}")
        return pick(
            lang,
            "Média précis ouvert dans $label (${link.kind}).",
            "Exact media opened in $label (${link.kind}).",
            "$label içinde tam medya açıldı (${link.kind})."
        )
    }
}
