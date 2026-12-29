package com.harputoglu.orhun.util

/** Commandes média envoyées par les boutons Lecture/Pause du panneau Volume Orhun. */
object VolumePanelMedia {
    const val ACTION_PLAY = "PLAY"
    const val ACTION_PAUSE = "PAUSE"

    /** Action média comprise par OrhunNotificationListener selon le bouton choisi. */
    fun action(play: Boolean): String = if (play) ACTION_PLAY else ACTION_PAUSE
}
