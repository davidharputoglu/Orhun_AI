package com.harputoglu.orhun.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VoskEngineLayoutTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun touch(dir: File, name: String): File {
        val f = File(dir, name)
        f.parentFile?.mkdirs()
        f.writeText("x")
        return f
    }

    @Test
    fun acceptsRecentLayout() {
        val dir = temp.newFolder("fr")
        File(dir, "am").mkdirs()
        File(dir, "conf").mkdirs()
        touch(dir, "am/final.mdl")
        touch(dir, "conf/mfcc.conf")
        touch(dir, "graph/Gr.fst")
        assertTrue(VoskEngine.isValidModelDir(dir))
    }

    @Test
    fun acceptsFlatTurkishLayout() {
        val dir = temp.newFolder("tr")
        touch(dir, "final.mdl")
        touch(dir, "mfcc.conf")
        touch(dir, "Gr.fst")
        touch(dir, "HCLr.fst")
        assertTrue(VoskEngine.isValidModelDir(dir))
    }

    @Test
    fun rejectsIncompleteOrMissingDirectory() {
        val dir = temp.newFolder("bad")
        touch(dir, "README")
        assertFalse(VoskEngine.isValidModelDir(dir))
        assertFalse(VoskEngine.isValidModelDir(File(temp.root, "absent")))
    }
}
