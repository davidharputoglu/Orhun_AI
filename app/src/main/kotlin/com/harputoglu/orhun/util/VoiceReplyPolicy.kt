package com.harputoglu.orhun.util

/** Règle de lecture à voix haute des réponses de l'assistant. */
object VoiceReplyPolicy {
    /**
     * Une demande faite à la voix est toujours lue à voix haute, même si l'option
     * « Lire les réponses » est désactivée. Sinon l'option décide.
     */
    fun shouldSpeak(fromVoice: Boolean, speakReplies: Boolean): Boolean = fromVoice || speakReplies
}
