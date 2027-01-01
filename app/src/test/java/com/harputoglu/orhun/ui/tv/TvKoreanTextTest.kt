package com.harputoglu.orhun.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class TvKoreanTextTest {

    private val wj = JA_WORD_JOINER.toString()

    @Test
    fun nonKoreanTextIsUnchanged() {
        assertEquals("Lire, créer et rechercher vos notes", protectKoreanWords("Lire, créer et rechercher vos notes"))
        assertEquals("Orhun", protectKoreanWords("Orhun"))
        assertEquals("", protectKoreanWords(""))
    }

    @Test
    fun koreanWordsStayWholeAndSpacesRemainBreakPoints() {
        assertEquals(
            "로${wj}컬 모${wj}델${wj}과 대${wj}화 및 관${wj}리",
            protectKoreanWords("로컬 모델과 대화 및 관리")
        )
        assertEquals(
            "시${wj}나${wj}리${wj}오, 명${wj}령 및 알${wj}림",
            protectKoreanWords("시나리오, 명령 및 알림")
        )
    }

    @Test
    fun koreanParticlesAndNoteTitlesStayWhole() {
        assertEquals(
            "O${wj}r${wj}h${wj}u${wj}n${wj}과 대${wj}화",
            protectKoreanWords("Orhun과 대화")
        )
        assertEquals(
            "이${wj}스${wj}탄${wj}불 가${wj}족 여${wj}행${wj}을 위${wj}한 상${wj}세 준${wj}비 계${wj}획",
            protectKoreanWords("이스탄불 가족 여행을 위한 상세 준비 계획")
        )
    }

    @Test
    fun protectCardWordsHandlesKoreanAndJapanese() {
        assertEquals(
            "관${wj}리",
            protectCardWords("관리")
        )
        assertEquals(
            "作${wj}成",
            protectCardWords("作成")
        )
    }
}
