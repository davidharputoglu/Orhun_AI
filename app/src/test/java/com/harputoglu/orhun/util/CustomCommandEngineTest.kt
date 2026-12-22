package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomCommandEngineTest {

    @Test
    fun normalizeRemovesAccentsAndPunctuation() {
        assertEquals("ete a cote", CustomCommandEngine.normalize("Été, à côté !"))
    }

    @Test
    fun normalizeHandlesTurkishCharacters() {
        assertEquals("isik ac", CustomCommandEngine.normalize("Işık aç"))
        assertEquals("carsamba gunu", CustomCommandEngine.normalize("Çarşamba günü?"))
    }

    @Test
    fun exactMatchIgnoresCaseAndAccents() {
        val cmds = listOf(10L to "Allume la lumière")
        val m = CustomCommandEngine.match("allume la lumiere !", cmds)
        assertEquals(10L, m?.commandId)
        assertEquals("", m?.action)
    }

    @Test
    fun multiplePhrasesForOneCommand() {
        val cmds = listOf(11L to "bonjour; salut | coucou")
        assertEquals(11L, CustomCommandEngine.match("Salut !", cmds)?.commandId)
        assertEquals(11L, CustomCommandEngine.match("coucou", cmds)?.commandId)
        assertNull(CustomCommandEngine.match("bonsoir", cmds))
    }

    @Test
    fun wildcardCapturesRemainderAndFormatsAction() {
        val cmds = listOf(12L to "dis a *")
        val m = CustomCommandEngine.match("Dis à Marie bonjour", cmds)
        assertEquals(12L, m?.commandId)
        assertEquals("marie bonjour", m?.action)
        assertEquals("speak:marie bonjour", CustomCommandEngine.formatAction("speak:%s", m!!.action))
        assertNull(CustomCommandEngine.match("dis", cmds))
    }

    @Test
    fun wildcardWithoutRemainderMatches() {
        val cmds = listOf(13L to "note *")
        val m = CustomCommandEngine.match("note", cmds)
        assertEquals(13L, m?.commandId)
        assertEquals("", m?.action)
    }

    @Test
    fun longerPhraseWins() {
        val cmds = listOf(1L to "ouvre *", 2L to "ouvre youtube")
        assertEquals(2L, CustomCommandEngine.match("ouvre youtube", cmds)?.commandId)
        assertEquals(1L, CustomCommandEngine.match("ouvre spotify", cmds)?.commandId)
    }

    @Test
    fun emptyInputNeverMatches() {
        val cmds = listOf(1L to "*")
        assertNull(CustomCommandEngine.match("   ", cmds))
        assertNull(CustomCommandEngine.match("", cmds))
    }

    @Test
    fun exportImportRoundTrip() {
        val list = listOf(
            "allume la lampe; éteins la lampe" to "notify:Lampe",
            "dis a *" to "speak:%s",
            "dr \"bonjour\"" to "speak:Bonjour"
        )
        val text = CustomCommandEngine.exportCommands(list)
        assertEquals(list, CustomCommandEngine.parseImport(text))
    }

    @Test
    fun parseImportIgnoresBlankCommentsAndInvalidLines() {
        val parsed = CustomCommandEngine.parseImport("\n# commentaire\nlampe;notify:ok\ninvalide\n;action\n\"non ferme;notify:x\n")
        assertEquals(listOf("lampe" to "notify:ok"), parsed)
    }

    @Test
    fun variablesAreReplacedInAction() {
        val action = "speak:{texte} ({langue}) %s {text} {language}"
        assertEquals(
            "speak:bonjour (fr) bonjour bonjour fr",
            CustomCommandEngine.formatAction(action, "bonjour", "bonjour", "fr")
        )
        // Deux arguments : le comportement d'origine est conservé et {texte} reçoit aussi le texte capturé.
        assertEquals("note:salut salut", CustomCommandEngine.formatAction("note:%s {texte}", "salut"))
        assertEquals("notify:ok", CustomCommandEngine.formatAction("notify:ok", ""))
    }

    @Test
    fun wildcardMatchFeedsVariables() {
        val cmds = listOf(20L to "traduis en *")
        val m = CustomCommandEngine.match("Traduis en bonjour tout le monde", cmds)
        assertEquals(20L, m?.commandId)
        assertEquals("bonjour tout le monde", m?.action)
        assertEquals(
            "translate:bonjour tout le monde",
            CustomCommandEngine.formatAction("translate:{texte}", m!!.action, m.action, "fr")
        )
    }

    @Test
    fun phrasesSplitsBothSeparators() {
        assertEquals(listOf("a", "b", "c"), CustomCommandEngine.phrases(" a ; b | c "))
    }
}
