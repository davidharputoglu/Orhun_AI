package com.harputoglu.orhun.ui.tv

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Vérifie les règles de taille des titres des cartes TV : une ligne entre
 * 24 et 18 sp, puis plusieurs lignes sans césure, puis la césure seulement si
 * nécessaire, toujours sans ellipse.
 */
@RunWith(AndroidJUnit4::class)
class TvCardTitleMeasureDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val measurer = TextMeasurer(
        defaultFontFamilyResolver = createFontFamilyResolver(context),
        defaultDensity = Density(2f, 1f),
        defaultLayoutDirection = LayoutDirection.Ltr,
        cacheSize = 8
    )
    private val baseStyle = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        lineBreak = LineBreak.Paragraph,
        hyphens = Hyphens.Auto,
        localeList = LocaleList("fr")
    )
    private val cardWidthPx = 350f.toInt()

    private fun fit(
        text: String,
        widthPx: Int = cardWidthPx,
        lineLimit: Int = 3,
        locale: String = "fr"
    ) = measureTvTitle(
        measurer,
        text,
        baseStyle.copy(localeList = LocaleList(locale)),
        widthPx,
        lineLimit
    )

    @Test
    fun shortTitleStaysOnOneLineAt24Sp() {
        val fit = fit("Notes")
        assertEquals(TV_TITLE_MAX_SP, fit.fontSize.value, 0.01f)
        assertEquals(1, fit.maxLines)
        assertFalse(fit.softWrap)
        assertFalse(fit.hyphenate)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun singleWordTitleStaysOnOneLineDownTo18Sp() {
        val fit = fit("Automatisierung")
        assertTrue("Taille entre 18 et 24 sp", fit.fontSize.value in TV_TITLE_COMFORT_SP..TV_TITLE_MAX_SP)
        assertTrue("Le titre rétrécit sous 24 sp", fit.fontSize.value < TV_TITLE_MAX_SP)
        assertEquals(1, fit.maxLines)
        assertFalse(fit.softWrap)
        assertFalse(fit.hyphenate)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun longMultiWordTitleWrapsOnTwoLinesWithoutHyphenation() {
        val fit = fit("Abilita la navigazione in incognito", widthPx = 532)
        assertTrue("Taille entre 18 et 24 sp", fit.fontSize.value in TV_TITLE_COMFORT_SP..TV_TITLE_MAX_SP)
        assertEquals(2, fit.maxLines)
        assertTrue(fit.softWrap)
        assertFalse(fit.hyphenate)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun longWordUsesHyphenationOnlyAsLastResort() {
        val fit = fit("anticonstitutionnellement")
        assertTrue("Taille entre 18 et 24 sp", fit.fontSize.value in TV_TITLE_COMFORT_SP..TV_TITLE_MAX_SP)
        assertTrue(fit.hyphenate)
        assertTrue(fit.softWrap)
        assertTrue("Deux ou trois lignes", fit.maxLines in 2..3)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun russianSingleWordTitleStaysReadableOnTwoLines() {
        val fit = fit("Редактирование", widthPx = 333, locale = "ru")
        assertEquals(TV_TITLE_MAX_SP, fit.fontSize.value, 0.01f)
        assertTrue("Au moins deux lignes pour garder 24 sp", fit.maxLines >= 2)
        assertTrue(fit.softWrap)
        assertTrue("Césure pour le mot long", fit.hyphenate)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun italianLongTitleUsesLargeSizeWithOneExtraLine() {
        val fit = fit(
            "Abilita la navigazione in incognito",
            widthPx = 350,
            lineLimit = 2,
            locale = "it"
        )
        assertEquals(TV_TITLE_MAX_SP, fit.fontSize.value, 0.01f)
        assertEquals(3, fit.maxLines)
        assertFalse(fit.hyphenate)
        assertTrue(fit.softWrap)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun japaneseLongTitleUsesLargeSizeWithOneExtraLine() {
        val protectedText = protectCardWords("シークレットモードを有効にする")
        val fit = fit(protectedText, widthPx = 350, lineLimit = 2, locale = "ja")
        assertEquals(TV_TITLE_MAX_SP, fit.fontSize.value, 0.01f)
        assertEquals(3, fit.maxLines)
        assertFalse(fit.hyphenate)
        assertTrue(fit.softWrap)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }

    @Test
    fun veryLongTitleKeepsFullTextAt18SpWithoutEllipsis() {
        val fit = fit("notes importantes à relire avant de partir en voyage avec toute la famille et les amis")
        assertEquals(TV_TITLE_COMFORT_SP, fit.fontSize.value, 0.01f)
        assertTrue("Plus de 3 lignes pour garder le texte entier", fit.maxLines > 3)
        assertTrue(fit.softWrap)
        assertEquals(TextOverflow.Clip, fit.overflow)
    }
}
