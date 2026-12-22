package com.example.ai.router

import com.example.model.CloudProviderConfig
import com.example.model.InferenceMode

enum class ExecutionTarget {
    LOCAL_RUNTIME,
    CLOUD_PROVIDER,
    NOTES_ONLY_FALLBACK
}

class HybridAIRouter(
    private val defaultMode: InferenceMode,
    private val cloudConfig: CloudProviderConfig,
    private val isLocalModelAvailable: Boolean,
    private val allowCloudFallback: Boolean,
    private val hasCloudConsent: Boolean
) {
    fun routeQuery(isDocumentQuery: Boolean): ExecutionTarget {
        return when (defaultMode) {
            InferenceMode.NOTES_ONLY -> ExecutionTarget.NOTES_ONLY_FALLBACK
            InferenceMode.ON_DEVICE -> {
                if (isLocalModelAvailable) ExecutionTarget.LOCAL_RUNTIME
                else if (allowCloudFallback && hasCloudConsent && cloudConfig.apiKey.isNotBlank()) ExecutionTarget.CLOUD_PROVIDER
                else ExecutionTarget.NOTES_ONLY_FALLBACK
            }
            InferenceMode.CLOUD -> {
                if (cloudConfig.apiKey.isNotBlank() && hasCloudConsent) ExecutionTarget.CLOUD_PROVIDER
                else if (isLocalModelAvailable) ExecutionTarget.LOCAL_RUNTIME
                else ExecutionTarget.NOTES_ONLY_FALLBACK
            }
        }
    }
}
