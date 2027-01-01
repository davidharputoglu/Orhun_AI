package com.harputoglu.orhun.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class TvJapaneseTextTest {

    private val wj = JA_WORD_JOINER.toString()

    @Test
    fun nonJapaneseTextIsUnchanged() {
        val text = "Lire, créer et rechercher vos notes"
        assertEquals(text, protectJapaneseWords(text))
        assertEquals("Orhun", protectJapaneseWords("Orhun"))
        assertEquals("", protectJapaneseWords(""))
    }

    @Test
    fun wordsAndLongVowelMarkStayTogether() {
        assertEquals("作${wj}成", protectJapaneseWords("作成"))
        assertEquals(
            "シ${wj}ー${wj}ク${wj}レ${wj}ッ${wj}ト${wj}モ${wj}ー${wj}ド",
            protectJapaneseWords("シークレットモード")
        )
        assertEquals(
            "コ${wj}マ${wj}ン${wj}ド",
            protectJapaneseWords("コマンド")
        )
        assertEquals(
            "リ${wj}マ${wj}イ${wj}ン${wj}ダ${wj}ー",
            protectJapaneseWords("リマインダー")
        )
    }

    @Test
    fun punctuationStaysWithPreviousWordAndCanBreakAfter() {
        assertEquals(
            "シ${wj}ナ${wj}リ${wj}オ${wj}、コ${wj}マ${wj}ン${wj}ド${wj}、リ${wj}マ${wj}イ${wj}ン${wj}ダ${wj}ー",
            protectJapaneseWords("シナリオ、コマンド、リマインダー")
        )
        assertEquals(
            "ノ${wj}ー${wj}トの閲${wj}覧${wj}・作${wj}成${wj}・検${wj}索",
            protectJapaneseWords("ノートの閲覧・作成・検索")
        )
    }

    @Test
    fun particleAndVerbStayWithKanjiWord() {
        assertEquals(
            "手${wj}紙${wj}、メ${wj}ー${wj}ル${wj}、文${wj}書${wj}を${wj}作${wj}成",
            protectJapaneseWords("手紙、メール、文書を作成")
        )
        assertEquals(
            "音${wj}声ア${wj}シ${wj}ス${wj}タ${wj}ン${wj}トとロ${wj}ー${wj}カ${wj}ル${wj}コ${wj}マ${wj}ン${wj}ド",
            protectJapaneseWords("音声アシスタントとローカルコマンド")
        )
    }
}
