package com.example

import com.example.ai.router.ExecutionTarget
import com.example.ai.router.HybridAIRouter
import com.example.model.CloudProviderConfig
import com.example.model.InferenceMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivacyAndRouterTest {

    @Test
    fun testHybridRouterLocalModeNeverSendsToCloud() {
        val router = HybridAIRouter(
            defaultMode = InferenceMode.ON_DEVICE,
            cloudConfig = CloudProviderConfig(apiKey = "secret-key"),
            isLocalModelAvailable = true,
            allowCloudFallback = true,
            hasCloudConsent = true
        )

        val target = router.routeQuery(true)
        assertEquals(ExecutionTarget.LOCAL_RUNTIME, target)
    }

    @Test
    fun testHybridRouterNotesOnlyMode() {
        val router = HybridAIRouter(
            defaultMode = InferenceMode.NOTES_ONLY,
            cloudConfig = CloudProviderConfig(),
            isLocalModelAvailable = true,
            allowCloudFallback = false,
            hasCloudConsent = false
        )

        val target = router.routeQuery(true)
        assertEquals(ExecutionTarget.NOTES_ONLY_FALLBACK, target)
    }
}
