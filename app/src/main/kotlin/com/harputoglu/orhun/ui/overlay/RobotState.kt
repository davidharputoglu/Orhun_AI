package com.harputoglu.orhun.ui.overlay

import androidx.compose.runtime.getValue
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

    var menuOpen by mutableStateOf(false)
    var inputOpen by mutableStateOf(false)
    var inputText by mutableStateOf("")
    var statusMessage by mutableStateOf<String?>(null)

    fun loadFrom(prefs: UserPreferences) {
        sizeDp = when (prefs.robotSize) {
            UserPreferences.ROBOT_SMALL -> 80
            UserPreferences.ROBOT_LARGE -> 160
            else -> 120
        }
        opacity = prefs.robotOpacity
        imagePath = prefs.robotImagePath
        avatarId = AvatarCatalog.normalize(prefs.aiAvatar)
    }

    fun closePanels() {
        menuOpen = false
        inputOpen = false
    }

    fun reset() {
        menuOpen = false
        inputOpen = false
        inputText = ""
        statusMessage = null
    }
}
