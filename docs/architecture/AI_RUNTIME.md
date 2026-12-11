# On-Device AI Runtime Architecture (`Qwen3-0.6B` / Cactus)

## 1. Runtime Contract & Truthfulness Rule
`LocalInferenceManager` manages the lifecycle of `Qwen3-0.6B` (`approxSizeBytes = 450_000_000L`, `minRamBytes = 1_200_000_000L`, context window `2048` tokens).

Per `AGENTS.md §2.3 & §11`:
- `CactusNativeBridge.isNativeLibraryBundled()` explicitly probes `System.loadLibrary("cactus")`.
- The app **never** claims Cactus neural inference is active when `libcactus.so` is absent or when the Q4 model artifact has not been downloaded, SHA-256 verified, and loaded into RAM.
- When neural synthesis is unavailable, `executeLocalAnalysis` runs local SQLite FTS4 retrieval + prompt-injection sanitization + South African legal structure rules and clearly labels the execution badge:
  `Local FTS4 Retrieval (...) • Neural model not active`.

## 2. 4 GB Physical RAM Governor (Redmi 15C Baseline)
- Maximum **1** generative model loaded at a time.
- RAM check blocks `initialiseModel()` when `availableRamBytes < 1_200_000_000L` (`INSUFFICIENT_RESOURCES`).
- `AskDubeApplication.onTrimMemory()` automatically triggers `inferenceManager.unloadModel()` on `TRIM_MEMORY_RUNNING_CRITICAL`, `TRIM_MEMORY_COMPLETE`, or `TRIM_MEMORY_MODERATE` without clearing user drafts or matter data.
- Supports resumable HTTP `Range` downloads (`.part` file), pause/resume, SHA-256 verification, RAM unload, and artifact deletion.
