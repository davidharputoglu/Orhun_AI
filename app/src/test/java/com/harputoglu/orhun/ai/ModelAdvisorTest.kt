package com.harputoglu.orhun.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAdvisorTest {

    private fun model(id: String, sizeMb: Long) = ModelInfo(
        id = id,
        displayName = id,
        fileName = "$id.gguf",
        url = "https://example.invalid/$id.gguf",
        sizeBytes = sizeMb * 1_000_000L,
        nCtx = 4096,
        recommended = false,
        license = "Apache-2.0"
    )

    private val armPhone = DeviceProfile(4000, 1800, 10_000, 8, listOf("arm64-v8a"))
    private val bigPhone = DeviceProfile(8000, 3500, 20_000, 8, listOf("arm64-v8a"))
    private val smallStorage = DeviceProfile(8000, 3500, 700, 8, listOf("arm64-v8a"))
    private val oldPhone = DeviceProfile(2000, 800, 8_000, 4, listOf("armeabi-v7a"))

    @Test
    fun fourGbPhoneRecommendsSmallestModel() {
        val models = listOf(model("small", 398), model("medium", 986), model("large", 4373))
        val ranked = ModelAdvisor.rank(armPhone, models)
        assertEquals(Fit.RECOMMENDED, ranked.first { it.first.id == "small" }.second)
        assertEquals(Fit.COMPATIBLE, ranked.first { it.first.id == "medium" }.second)
        assertEquals(Fit.RAM_INSUFFICIENT, ranked.first { it.first.id == "large" }.second)
    }

    @Test
    fun lowRamPhoneAutoChoosesQwen05BWhenInstalled() {
        val small = model(ModelAdvisor.LOW_RAM_MODEL_ID, 398)
        val medium = model("qwen2.5-1.5b", 986)
        assertEquals(small, ModelAdvisor.preferredInstalled(armPhone, listOf(medium, small)))
        assertEquals(medium, ModelAdvisor.preferredInstalled(armPhone, listOf(medium)))
    }

    @Test
    fun lowRamPhoneWarnsOnlyForQwen15B() {
        val small = model(ModelAdvisor.LOW_RAM_MODEL_ID, 398)
        val heavy = model(ModelAdvisor.HEAVY_LOW_RAM_MODEL_ID, 986)
        assertTrue(ModelAdvisor.shouldSuggestLightModel(armPhone, heavy))
        assertFalse(ModelAdvisor.shouldSuggestLightModel(armPhone, small))
        assertFalse(ModelAdvisor.shouldSuggestLightModel(bigPhone, heavy))
        assertFalse(ModelAdvisor.shouldSuggestLightModel(armPhone, null))
    }

    @Test
    fun slowLocalModelDetectedOnLowRam() {
        val small = model(ModelAdvisor.LOW_RAM_MODEL_ID, 398)
        val heavy = model(ModelAdvisor.HEAVY_LOW_RAM_MODEL_ID, 986)
        assertTrue(ModelAdvisor.isSlowOnDevice(armPhone, heavy))
        assertFalse(ModelAdvisor.isSlowOnDevice(armPhone, small))
        assertFalse(ModelAdvisor.isSlowOnDevice(bigPhone, heavy))
        assertFalse(ModelAdvisor.isSlowOnDevice(armPhone, null))
    }

    @Test
    fun highRamPhoneKeepsManualChoice() {
        val small = model(ModelAdvisor.LOW_RAM_MODEL_ID, 398)
        val large = model("large", 4373)
        assertNull(ModelAdvisor.preferredInstalled(bigPhone, listOf(small, large)))
    }

    @Test
    fun eightGbPhoneRecommendsLargeModel() {
        val models = listOf(model("small", 398), model("medium", 986), model("large", 4373))
        val ranked = ModelAdvisor.rank(bigPhone, models)
        assertEquals(Fit.RECOMMENDED, ranked.first { it.first.id == "large" }.second)
        assertEquals(Fit.COMPATIBLE, ranked.first { it.first.id == "small" }.second)
    }

    @Test
    fun insufficientStorageIsReported() {
        val ranked = ModelAdvisor.rank(smallStorage, listOf(model("small", 398), model("medium", 986)))
        assertEquals(Fit.RECOMMENDED, ranked.first { it.first.id == "small" }.second)
        assertEquals(Fit.STORAGE_INSUFFICIENT, ranked.first { it.first.id == "medium" }.second)
    }

    @Test
    fun oldPhoneCanStillRunSmallModel() {
        // 2000 Mo de RAM -> limite = 800 * 100 / 135 = 592 Mo
        val ranked = ModelAdvisor.rank(oldPhone, listOf(model("small", 398), model("medium", 986)))
        assertEquals(Fit.RECOMMENDED, ranked.first { it.first.id == "small" }.second)
        assertEquals(Fit.RAM_INSUFFICIENT, ranked.first { it.first.id == "medium" }.second)
    }

    @Test
    fun unsupportedCpuRejectsAllModels() {
        val noArm = DeviceProfile(8000, 4000, 20_000, 8, listOf("x86", "mips"))
        assertEquals(Fit.UNSUPPORTED_CPU, ModelAdvisor.fit(noArm, 100_000_000L))
        assertTrue(ModelAdvisor.rank(noArm, listOf(model("small", 398))).all { it.second == Fit.UNSUPPORTED_CPU })
    }

    @Test
    fun trafficLightLevelsForDownloadableModels() {
        val small = model(ModelAdvisor.LOW_RAM_MODEL_ID, 398)
        val medium = model(ModelAdvisor.HEAVY_LOW_RAM_MODEL_ID, 986)
        val large = model("mistral-7b", 4373)
        // 4 Go : le petit est vert, le 1.5B est lent donc orange, le 7B est trop gros donc rouge.
        assertEquals(FitLevel.GOOD, ModelAdvisor.level(armPhone, small))
        assertEquals(FitLevel.LIMITED, ModelAdvisor.level(armPhone, medium))
        assertEquals(FitLevel.TOO_BIG, ModelAdvisor.level(armPhone, large))
        // 8 Go : le 7B tient avec de la marge, tout est vert.
        assertEquals(FitLevel.GOOD, ModelAdvisor.level(bigPhone, large))
    }

    @Test
    fun tightStorageIsOrangeAndInsufficientStorageIsRed() {
        val small = model("small", 398)
        val medium = model("medium", 986)
        assertEquals(FitLevel.LIMITED, ModelAdvisor.level(smallStorage, small))
        assertEquals(FitLevel.TOO_BIG, ModelAdvisor.level(smallStorage, medium))
    }

    @Test
    fun pickGgufFilePrefersQ4KMAndFiltersUnusable() {
        val files = listOf(
            GgufFile("mmproj-model-f16.gguf", 10_000_000L),
            GgufFile("model-00001-of-00002.gguf", 500_000_000L),
            GgufFile("model-Q8_0.gguf", 900_000_000L),
            GgufFile("model-Q4_K_M.gguf", 398_000_000L)
        )
        assertEquals("model-Q4_K_M.gguf", ModelAdvisor.pickGgufFile(files, 1_000_000_000L)?.name)
        // Trop gros pour l'appareil : rien n'est choisi.
        assertNull(ModelAdvisor.pickGgufFile(files, 100_000_000L))
        // Sans Q4_K_M on prend la quantification suivante disponible.
        val withoutQ4 = files.filter { it.name != "model-Q4_K_M.gguf" }
        assertEquals("model-Q8_0.gguf", ModelAdvisor.pickGgufFile(withoutQ4, 1_000_000_000L)?.name)
    }
}
