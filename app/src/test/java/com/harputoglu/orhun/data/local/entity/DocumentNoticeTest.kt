package com.harputoglu.orhun.data.local.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentNoticeTest {

    @Test
    fun writerNoticeDefaultsToEmptyAndSurvivesCopy() {
        val doc = DocumentEntity(title = "Rapport", content = "Un début court")
        assertEquals("", doc.writerNotice)

        val saved = doc.copy(id = 1L, writerNotice = "Le document est plus court que demandé.")
        assertEquals("Le document est plus court que demandé.", saved.writerNotice)

        val edited = saved.copy(content = "Un texte modifié", updatedAt = 2L)
        assertEquals("Le document est plus court que demandé.", edited.writerNotice)
    }
}
