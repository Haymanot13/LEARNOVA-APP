# Known Issues & Limitations: Learnova

1. **Simulated Model Downloads:** `ModelManager` currently uses coroutine delays to simulate model downloads. Actual HTTP file downloading and checksum verification need implementation in Phase 3.
2. **Hardcoded Inference Responses:** `Needle3Runtime` currently returns static AVL tree essays for prompts. Real LiteRT-LM runtime integration is required to generate contextual answers.
3. **Memory Limits on Low-End Devices:** Running on-device LLMs (1.8 GB weights) requires devices with at least 3 GB to 4 GB of available RAM. Devices with < 2 GB RAM will require smaller quantized models (Needle3-Mini) or cloud fallback.
4. **Debug Keystore Requirement:** Building debug variants requires a valid debug keystore (generated locally).
