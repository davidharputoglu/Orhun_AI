package com.harputoglu.orhun.ai

import com.harputoglu.orhun.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AiErrorsTest {
    @Test
    fun preferredFailureKeepsUsefulCause() {
        val key = GenerateResult("", GenerateResult.ERROR_ONLINE_KEY)
        val timeout = GenerateResult("", GenerateResult.ERROR_TIMEOUT)
        val genericLocal = GenerateResult("", GenerateResult.ERROR_LOCAL)
        val memory = GenerateResult("", GenerateResult.ERROR_MEMORY)
        val load = GenerateResult("", GenerateResult.ERROR_LOCAL_LOAD)
        val onlineGeneric = GenerateResult("", GenerateResult.ERROR_ONLINE)

        assertEquals(key, AiErrors.preferredFailure(key, timeout))
        assertEquals(key, AiErrors.preferredFailure(key, genericLocal))
        assertEquals(load, AiErrors.preferredFailure(key, load))
        assertEquals(timeout, AiErrors.preferredFailure(onlineGeneric, timeout))
        assertEquals(memory, AiErrors.preferredFailure(onlineGeneric, memory))
        assertEquals(onlineGeneric, AiErrors.preferredFailure(onlineGeneric, genericLocal))
    }

    @Test
    fun messageResCoversMainCauses() {
        assertEquals(R.string.ai_error_timeout, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_TIMEOUT)))
        assertEquals(R.string.ai_error_memory, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_MEMORY)))
        assertEquals(R.string.ai_error_online_network, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_NETWORK)))
        assertEquals(R.string.finsearch_online_failed, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE)))
        assertEquals(R.string.ai_error_online_key, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_KEY)))
        assertEquals(R.string.ai_error_online_quota, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_QUOTA)))
        assertEquals(R.string.ai_error_online_network, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_NETWORK)))
        assertEquals(R.string.ai_error_online_config, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_CONFIG)))
        assertEquals(R.string.ai_error_online_server, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_SERVER)))
        assertEquals(R.string.ai_cancelled, AiErrors.messageRes(GenerateResult("", cancelled = true)))
        assertEquals(R.string.ai_error_load, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_LOCAL_LOAD)))
        assertEquals(R.string.ai_error_native, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_LOCAL_NATIVE)))
        assertEquals(R.string.ai_error_online_empty, AiErrors.messageRes(GenerateResult("", GenerateResult.ERROR_ONLINE_EMPTY)))
    }

    @Test
    fun incompatibleNativeLibraryReportsNativeCause() {
        val native = GenerateResult("", GenerateResult.ERROR_LOCAL_NATIVE)
        val generic = GenerateResult("", GenerateResult.ERROR_LOCAL)

        assertEquals(GenerateResult.ERROR_LOCAL_NATIVE, classifyLocalFailure(UnsatisfiedLinkError("dlopen failed: library not found")))
        assertEquals(GenerateResult.ERROR_LOCAL_NATIVE, classifyLocalFailure(ExceptionInInitializerError(UnsatisfiedLinkError())))
        assertEquals(GenerateResult.ERROR_MEMORY, classifyLocalFailure(OutOfMemoryError()))
        assertEquals(GenerateResult.ERROR_LOCAL, classifyLocalFailure(IllegalStateException()))
        assertEquals(R.string.ai_error_native, AiErrors.messageRes(native))
        assertEquals(native, AiErrors.preferredFailure(GenerateResult("", GenerateResult.ERROR_ONLINE), native))
        assertEquals(native, AiErrors.preferredFailure(null, native))
        assertEquals(R.string.ai_error_native, AiErrors.messageRes(GenerateResult("", classifyLocalFailure(UnsatisfiedLinkError()))))
        assertEquals(R.string.ai_error_generic, AiErrors.messageRes(generic))
    }
}
