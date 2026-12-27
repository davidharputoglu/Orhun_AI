package com.harputoglu.orhun.ai

/**
 * Accès JNI au moteur llama.cpp (bibliothèque native libllama.so).
 */
object LlmNative {
    interface TokenCallback {
        /** Appelé depuis un thread natif avec un morceau de texte en UTF-8. */
        fun onToken(bytes: ByteArray)
    }

    init {
        System.loadLibrary("orhun")
    }

    external fun nativeInit(modelPath: String, nCtx: Int, nThreads: Int): Long

    external fun nativeFree(handle: Long)

    external fun nativeModelDesc(handle: Long): String

    /** Construit la consigne complète (chat template du modèle) en UTF-8. */
    external fun nativeChatPrompt(
        handle: Long,
        roles: Array<String>,
        contents: Array<String>,
        addAssistant: Boolean
    ): ByteArray

    /**
     * Génère du texte à partir de [prompt].
     * Retourne le nombre de jetons générés, ou un code négatif
     * (-1 jetonisation, -2 contexte plein, -3 erreur de décodage, -4 annulé).
     */
    external fun nativeGenerate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        generationId: Long,
        callback: TokenCallback
    ): Int

    /** Annule uniquement la génération identifiée par [generationId]. */
    external fun nativeCancel(generationId: Long)
}
