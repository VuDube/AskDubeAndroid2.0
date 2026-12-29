# Inference Architecture

**Current status: neural inference is not implemented.**

The application contains Cactus lifecycle/probe scaffolding only. No Cactus native ARM64 library is bundled, no complete Kotlin/JNI inference adapter is integrated, and the model descriptor has no validated artifact URL, immutable revision, quantisation identifier or SHA-256. `artifactValidated=false`; model download and model initialisation remain disabled. The current JNI loader name is `cactus_engine`, which would resolve to `libcactus_engine.so`; this filename is an expected packaging name, not evidence that the library is present.

## Compatibility research (reviewed 28 December 2026)

- The current [Cactus Compute repository](https://github.com/cactus-compute/cactus) publishes an Apache-2.0 repository licence, but the exact native engine release, Android SDK/AAR, bundled runtime binaries and model artifact must each be checked for their own redistribution terms before packaging.
- [Cactus issue #795](https://github.com/cactus-compute/engine/issues/795) remains open and reports a weight-format incompatibility for the specific published Android AAR `com.cactuscompute:cactus-android:1.4.3-beta` with then-current Cactus Hugging Face CACT quantized weights. This finding is scoped to that AAR/weight pairing; it does not prove that every newer SDK or a source-built JNI integration is incompatible. Do not pin that AAR without a confirmed compatible release/model pair.
- The [Cactus-Compute/Qwen3-0.6B-cq model repository](https://huggingface.co/Cactus-Compute/Qwen3-0.6B-cq/tree/main) lists a 1.18 GB repository and an `L4.zip` file of 371 MB. The `L4` label is not, by itself, proof of compatibility with GGUF Q4_0 or the requested Q4 runtime format. No artifact from that repository is currently pinned or validated in AskDube.

## Current local response path

The current response path uses local FTS5 retrieval, prompt-injection screening, local citation checks and deterministic legal-workflow templates. It must not be described as LLM generation, autonomous legal reasoning or neural streaming. When the model is unavailable, the UI explicitly labels the result as retrieval/template output and the app has no automatic remote-AI fallback.

## Activation gates

1. Pin the exact supported Cactus Android SDK/native engine release and its source/binary licences.
2. Build and package the native library for the supported Android ABI(s), then verify the packaged library name and checksum.
3. Select the exact Qwen3-0.6B artifact and immutable revision; document its actual quantisation format, licence, size, SHA-256 and runtime compatibility.
4. Implement and test model initialisation, streaming generation, cancellation, unload, context limits and failure handling through the real SDK/JNI API.
5. Verify offline operation and absence of remote inference fallback.
6. Benchmark cold start, generation latency/tokens per second, peak physical RAM, thermal behaviour, battery and repeated-session stability on the Redmi 15C 4G (4 GB physical RAM, Helio G81-Ultra, ARM64-v8a).

Until these gates pass, inference remains unavailable and no model download is offered.

See [AI runtime](AI_RUNTIME.md).
