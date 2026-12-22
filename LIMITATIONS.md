# LEARNOVA — Technical Limitations & Constraints

1. **Hardware Requirements for Full On-Device LLM**: Running large language model weights locally (e.g. Needle3 1.8 GB) requires an Arm64 device with at least 4 GB of RAM (8 GB recommended for multimodal vision). Low-memory devices automatically fall back to **Notes Only** lexical retrieval mode.
2. **Encrypted Storage**: Documents and vector chunks are stored in local sandboxed Room databases (`learnova_academic_vault.db`) protected by Android OS app-sandbox file permissions.
3. **OCR Limitations**: PDF pages with little or no extractable text are rendered and processed by bundled on-device ML Kit Latin OCR. Accuracy depends on scan quality; handwriting, very small text, and non-Latin scripts such as Amharic may not be recognized. If OCR returns no text, the page remains imported but cannot contribute searchable study text.
