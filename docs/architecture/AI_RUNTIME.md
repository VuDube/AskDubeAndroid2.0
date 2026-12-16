# On-Device AI Runtime Architecture (`Qwen3-0.6B` / Cactus)

## 1. Runtime Contract & Truthfulness Rule
`LocalInferenceManager` contains lifecycle scaffolding for `Qwen3-0.6B` (context-window target `2048` tokens; preliminary RAM threshold `1_200_000_000L`). The exact Cactus-compatible model revision, artifact format, quantisation, licence and SHA-256 digest are not pinned. The descriptor reports size `0` until validated.

Per `AGENTS.md §2.3 & §11`:
- `CactusNativeBridge.isNativeLibraryBundled()` explicitly probes `System.loadLibrary("cactus")`.
- The app **never** claims Cactus neural inference is active when `libcactus.so` is absent or when a validated model artifact has not been authenticated and loaded. The current branch has no bundled Cactus JNI library/Kotlin binding and no verified model artifact.
- The current `executeLocalAnalysis` path does not invoke Cactus completion. It runs local SQLite FTS4 retrieval, prompt-injection screening and deterministic South African legal-structure rules; it clearly labels the execution badge:
  `Local FTS4 Retrieval (...) • Neural model not active`.

## 2. 4 GB Physical RAM Governor (Redmi 15C Baseline)
- Maximum **1** generative model loaded at a time.
- RAM check blocks `initialiseModel()` when `availableRamBytes < 1_200_000_000L` (`INSUFFICIENT_RESOURCES`).
- `AskDubeApplication.onTrimMemory()` automatically triggers `inferenceManager.unloadModel()` on `TRIM_MEMORY_RUNNING_CRITICAL`, `TRIM_MEMORY_COMPLETE`, or `TRIM_MEMORY_MODERATE` without clearing user drafts or matter data.
- The generic downloader contains HTTP `Range`/`.part` handling, pause/resume and SHA-256 verification code, but `downloadModel()` now fails closed because `artifactValidated=false`, the source URL is blank and no expected digest is pinned. The download UI is disabled. No model download/install is currently accepted as functional.


## 3. Current acceptance status

- Cactus Android v1.14 native library and Kotlin binding: **not integrated**.
- Qwen3 Cactus-compatible artifact, exact revision, format, licence review and SHA-256: **not validated or pinned**.
- Real local neural generation/streaming: **not implemented**; current answers are deterministic rule-based output over FTS4 retrieval.
- Redmi 15C 4G 4 GB performance, memory, thermal and battery measurements: **not performed**.
- Do not enable model download or describe neural inference as available until all above gates pass.
