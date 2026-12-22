# AI Technology Evaluation: Learnova

## 1. On-Device Language Model Runtime
- **Candidate:** LiteRT-LM (MediaPipe / Edge LLM) / llama.cpp Android JNI.
- **Why Learnova Needs It:** Enables fully offline, private academic tutoring without cloud dependency.
- **Android Compatibility:** API 24+ with ARM64 architecture requirement.
- **Memory Requirements:** ~1.2 GB to 2.4 GB RAM depending on quantization (Q4_K_M / INT4).
- **Recommendation:** Integrate LiteRT-LM Kotlin API for quantized models (Gemma / Needle3) with NPU hardware acceleration.

## 2. Embedding & Semantic Retrieval
- **Candidate:** BGE-Micro / ONNX Runtime Mobile.
- **Why Learnova Needs It:** Sub-millisecond semantic search across academic documents and slide notes.
- **Memory Requirements:** ~210 MB RAM.
- **Recommendation:** BGE-Micro-Embeddings combined with SQLite FTS5 / BM25 for hybrid retrieval.

## 3. Document Extraction & OCR
- **Candidate:** Apache PDFBox Android / Android PdfRenderer + ML Kit Text Recognition.
- **Why Learnova Needs It:** Extracting text from imported lecture PDFs and scanned notes.
- **Recommendation:** Use built-in `PdfRenderer` for text extraction combined with ML Kit Vision for scanned image pages.

## 4. Cloud AI Fallback
- **Candidate:** Google GenAI SDK (Gemini API via Firebase AI Logic).
- **Why Learnova Needs It:** Optional cloud power for complex diagram analysis when requested by the user.
- **Constraint:** Must be strictly opt-in with explicit user consent.
