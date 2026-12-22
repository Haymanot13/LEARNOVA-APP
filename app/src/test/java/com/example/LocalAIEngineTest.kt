package com.example

import com.example.ai.runtime.InferenceStatus
import com.example.ai.runtime.LocalModelConfig
import com.example.ai.runtime.StandardLocalAIEngine
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalAIEngineTest {

    @Test
    fun testEngineLifecycleAndGeneration() = runTest {
        val engine = StandardLocalAIEngine()
        assertTrue(engine.getStatus() is InferenceStatus.Idle)

        val config = LocalModelConfig(modelId = "needle3-default", modelPath = "/data/local/needle3.cact")
        val initialized = engine.initialize(config)
        assertTrue(initialized)
        assertTrue(engine.getStatus() is InferenceStatus.Ready)

        val response = engine.generate("Explain AVL tree rotations", "context")
        assertTrue(response.contains("AVL"))

        engine.release()
        assertTrue(engine.getStatus() is InferenceStatus.Released)
    }

    @Test
    fun testEngineStreaming() = runTest {
        val engine = StandardLocalAIEngine()
        engine.initialize(LocalModelConfig("needle3-default", "path"))

        val emissions = engine.generateStream("Explain AVL tree rotations", "context").toList()
        assertTrue(emissions.isNotEmpty())
        assertTrue(emissions.last().contains("AVL"))
    }
}
