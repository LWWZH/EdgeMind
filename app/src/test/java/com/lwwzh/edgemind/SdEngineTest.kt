package com.lwwzh.edgemind

import com.lwwzh.edgemind.core.inference.SdGenerationRequest
import com.lwwzh.edgemind.core.inference.SdSampler
import com.lwwzh.edgemind.core.models.SdCatalogModel
import com.lwwzh.edgemind.core.models.SdFileEntry
import com.lwwzh.edgemind.core.models.SdFileRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SdEngineTest {

    @Test
    fun normalized_snapsDimensionsToMultipleOf64() {
        val request = SdGenerationRequest(prompt = "cat", width = 500, height = 700).normalized()
        assertEquals(512, request.width)
        assertEquals(704, request.height)
    }

    @Test
    fun normalized_clampsOutOfRangeValuesAndTrims() {
        val request = SdGenerationRequest(
            prompt = "  a castle  ",
            negativePrompt = "  blurry ",
            width = 4096,
            height = 16,
            steps = 500,
            cfgScale = 99f,
        ).normalized()
        assertEquals("a castle", request.prompt)
        assertEquals("blurry", request.negativePrompt)
        assertEquals(SdGenerationRequest.MAX_WIDTH, request.width)
        assertEquals(SdGenerationRequest.MIN_HEIGHT, request.height)
        assertEquals(SdGenerationRequest.MAX_STEPS, request.steps)
        assertEquals(SdGenerationRequest.MAX_CFG, request.cfgScale)
    }

    @Test
    fun normalized_clampsLowValues() {
        val request = SdGenerationRequest(
            prompt = "cat",
            steps = 0,
            cfgScale = -3f,
        ).normalized()
        assertEquals(SdGenerationRequest.MIN_STEPS, request.steps)
        assertEquals(SdGenerationRequest.MIN_CFG, request.cfgScale)
    }

    @Test
    fun sampler_fromWireMatchesAndFallsBackToAuto() {
        assertEquals(SdSampler.EULER_A, SdSampler.fromWire("euler_a"))
        assertEquals(SdSampler.DPM_PP_2M, SdSampler.fromWire(" DPM++2M "))
        assertEquals(SdSampler.AUTO, SdSampler.fromWire(null))
        assertEquals(SdSampler.AUTO, SdSampler.fromWire("nonsense"))
    }

    @Test
    fun catalogPackage_completenessNeedsEveryFile() {
        val catalog = SdCatalogModel(
            id = "test-pack",
            title = "Test pack",
            family = "Test",
            descriptionRes = R.string.app_name,
            files = listOf(
                SdFileEntry("model.safetensors", "https://example.com/m", 10L, SdFileRole.MODEL),
                SdFileEntry("vae.safetensors", "https://example.com/v", 5L, SdFileRole.VAE),
            ),
            license = "test",
        )
        assertEquals("model.safetensors", catalog.primaryFileName)
        assertEquals(15L, catalog.totalSizeBytes)
        assertFalse(catalog.isPackageComplete(setOf("model.safetensors")))
        assertTrue(
            catalog.isPackageComplete(setOf("model.safetensors", "vae.safetensors"))
        )
    }

    @Test
    fun catalogPackage_primaryIsDiffusionModelForSplitPackages() {
        val catalog = SdCatalogModel(
            id = "test-split",
            title = "Test split",
            family = "Test",
            descriptionRes = R.string.app_name,
            files = listOf(
                SdFileEntry("clip_l.safetensors", "https://example.com/l", 1L, SdFileRole.CLIP_L),
                SdFileEntry("diffusion.gguf", "https://example.com/d", 1L, SdFileRole.DIFFUSION_MODEL),
            ),
            license = "test",
        )
        assertEquals("diffusion.gguf", catalog.primaryFileName)
    }
}
