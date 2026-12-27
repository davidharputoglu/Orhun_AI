package com.harputoglu.orhun.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HfSearchTest {

    private val lowRamPhone = DeviceProfile(4000, 1800, 10_000, 8, listOf("arm64-v8a"))

    @Test
    fun parsesAllGgufVariantsWithTrafficLightLevels() {
        val json = """
            {
              "tags": ["license:apache-2.0"],
              "siblings": [
                {"rfilename": "mmproj-model-f16.gguf", "size": 10000000},
                {"rfilename": "model-00001-of-00002.gguf", "size": 500000000},
                {"rfilename": "Mistral-7B-Q8_0.gguf", "size": 800000000},
                {"rfilename": "Mistral-7B-Q4_K_M.gguf", "size": 398000000},
                {"rfilename": "Mistral-7B-F16.gguf", "size": 4000000000}
              ]
            }
        """.trimIndent()
        val repo = HfSearch.parseRepo(json, "TheBloke/Mistral-7B-GGUF", lowRamPhone)
        assertNotNull(repo)
        repo!!
        assertEquals("apache-2.0", repo.license)
        // mmproj et fichier découpé ignorés ; tri par couleur puis par taille.
        assertEquals(
            listOf("Mistral-7B-Q4_K_M.gguf", "Mistral-7B-Q8_0.gguf", "Mistral-7B-F16.gguf"),
            repo.variants.map { it.file.name }
        )
        val green = repo.variants[0]
        val orange = repo.variants[1]
        val red = repo.variants[2]
        assertEquals(FitLevel.GOOD, green.level)
        assertEquals(Fit.COMPATIBLE, green.fit)
        assertEquals(FitLevel.LIMITED, orange.level)
        assertEquals(FitLevel.TOO_BIG, red.level)
        assertEquals(Fit.RAM_INSUFFICIENT, red.fit)
        assertEquals(green, repo.best)
        // Chaque variante a un identifiant, un fichier local et une URL distincts.
        assertEquals(3, repo.variants.map { it.model.id }.toSet().size)
        assertEquals(3, repo.variants.map { it.model.fileName }.toSet().size)
        assertTrue(green.model.id.startsWith("hf:TheBloke/Mistral-7B-GGUF#"))
        assertTrue(green.model.url.endsWith("/TheBloke/Mistral-7B-GGUF/resolve/main/Mistral-7B-Q4_K_M.gguf"))
        assertTrue(orange.model.url.endsWith("/Mistral-7B-Q8_0.gguf"))
    }

    @Test
    fun rejectsMissingOrNonFreeLicenseAndEmptyRepos() {
        assertNull(HfSearch.parseRepo("""{"tags":[],"siblings":[{"rfilename":"a.gguf","size":1}]}""", "x/y", lowRamPhone))
        assertNull(HfSearch.parseRepo("""{"tags":["license:llama3"],"siblings":[{"rfilename":"a.gguf","size":1}]}""", "x/y", lowRamPhone))
        assertNull(HfSearch.parseRepo("""{"tags":["license:mit"],"siblings":[{"rfilename":"README.md","size":10}]}""", "x/y", lowRamPhone))
    }
}
