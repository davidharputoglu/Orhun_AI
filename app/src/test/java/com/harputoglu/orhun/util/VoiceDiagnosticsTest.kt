package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceDiagnosticsTest {

    @Test
    fun encodeDecodeKeepsRawTextEngineAndModelLanguage() {
        val original = VoiceDiagnosticRecord(
            rawText = "ouvre WhatsApp s'il te plaît",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "vosk-model-small-fr-0.22",
            source = VoiceDiagnostics.SOURCE_QUICK,
            error = "",
            timestamp = 1_700_000_000_000L
        )

        val decoded = VoiceDiagnostics.decode(VoiceDiagnostics.encode(original))

        assertEquals(original, decoded)
    }

    @Test
    fun encodeDecodeKeepsEmptyTextAndError() {
        val original = VoiceDiagnosticRecord(
            rawText = "",
            engine = VoiceDiagnostics.ENGINE_ANDROID,
            modelLanguage = "fr-FR",
            modelName = "Android",
            source = VoiceDiagnostics.SOURCE_TEST,
            error = "Reconnaissance vocale impossible",
            timestamp = 42L
        )

        val decoded = VoiceDiagnostics.decode(VoiceDiagnostics.encode(original))

        assertEquals(original, decoded)
    }

    @Test
    fun decodeRejectsInvalidJson() {
        assertNull(VoiceDiagnostics.decode("not json"))
    }
}
