package com.harputoglu.orhun.ui.overlay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.AvatarCatalog

/**
 * Etat partage entre le service d'overlay et l'interface Compose du robot.
 */
object RobotState {
    var sizeDp by mutableStateOf(120)
        private set
    var opacity by mutableStateOf(1f)
        private set
    var imagePath by mutableStateOf<String?>(null)
        private set
    /** Avatar intégré du profil actif (utilisé quand aucune image n'est importée). */
    var avatarId by mutableStateOf(AvatarCatalog.DEFAULT_ID)
        private set
    /** Mode incognito : overlay discret avec bordure rouge. */
    var incognito by mutableStateOf(false)
        private set
    /** Vrai pendant que l'IA réfléchit (runes tournantes). */
    var thinking by mutableStateOf(false)
        private set

    fun updateThinking(value: Boolean) {
        thinking = value
    }

    var menuOpen by mutableStateOf(false)
    var inputOpen by mutableStateOf(false)
    var inputText by mutableStateOf("")
    /** Réponse d'Orhun affichée dans sa bulle pendant la discussion. */
    var statusMessage by mutableStateOf<String?>(null)
    /** Texte dit par l'utilisateur, affiché dans sa bulle pendant la discussion. */
    var userMessage by mutableStateOf<String?>(null)
    /** Nombre de caractères de la réponse déjà écrits dans la bulle (Int.MAX_VALUE = tout le texte). */
    var writtenChars by mutableIntStateOf(Int.MAX_VALUE)
    /** Vrai quand le robot demande l'accord avant d'utiliser l'IA en ligne. */
    var consentOpen by mutableStateOf(false)
        private set
    /** Vrai si le texte d'accord vient du mode « Demander à chaque fois ». */
    var consentAskMode by mutableStateOf(false)
        private set

    fun showConsent(askMode: Boolean) {
        menuOpen = false
        inputOpen = false
        consentAskMode = askMode
        consentOpen = true
    }

    fun hideConsent() {
        consentOpen = false
    }

    fun loadFrom(prefs: UserPreferences) {
        sizeDp = UserPreferences.effectiveRobotSizeDp(prefs.robotSize, prefs.robotSizeDp)
        opacity = prefs.robotOpacity
        imagePath = prefs.robotImagePath
        avatarId = AvatarCatalog.normalize(prefs.aiAvatar)
        incognito = prefs.incognito
    }

    fun closePanels() {
        menuOpen = false
        inputOpen = false
    }

    /** Ferme les bulles de la discussion en cours. */
    fun dismissDialogue() {
        userMessage = null
        statusMessage = null
        writtenChars = Int.MAX_VALUE
        thinking = false
    }

    fun reset() {
        menuOpen = false
        inputOpen = false
        inputText = ""
        consentOpen = false
        consentAskMode = false
        dismissDialogue()
    }
}
