# On-Device AI Runtime Architecture — Qwen3-0.6B / Cactus

**Acceptance status: NOT IMPLEMENTED.** This document records the approved target and the current compatibility research. It is not evidence that neural inference works.

## 1. Product and device contract

- Primary model target: Qwen3-0.6B.
- Target device: Redmi 15C 4G, 4 GB physical RAM, MediaTek Helio G81-Ultra, ARM64-v8a.
- Primary runtime direction: maintained Cactus Engine native Android build, subject to exact revision and artifact compatibility proof.
- Confidential matter inference must remain local. No cloud handoff, remote LLM fallback, or silent network inference is permitted.
- Needle, Whistle and Mirage are separate Cactus capabilities; they must not be assumed to be interchangeable with the primary Qwen3 generator or activated without a documented role and resource test.

## 2. Existing application state

`LocalInferenceManager` currently contains lifecycle and model-download scaffolding, but no verified native inference adapter.

- `CactusNativeBridge.isInferenceAdapterIntegrated` is deliberately `false`.
- The current branch does not bundle a verified Cactus native engine or Kotlin adapter.
- The model revision, exact artifact format, quantisation, licence review, file size and SHA-256 are unresolved.
- Model download remains fail-closed because the descriptor is not validated.
- The current analysis path uses local FTS4 retrieval, prompt-injection screening and deterministic legal-structure rules. It is not neural generation.
- The 1.2 GB available-memory threshold is preliminary and has not been calibrated on the Redmi 15C.

Do not change the adapter flag or report `READY` until actual model initialisation and a successful local completion have been demonstrated.

## 3. Cactus integration research update — 2026-12-19

The previously referenced `cactus-compute/cactus-kotlin` repository is archived (read-only since 24 July 2026). Its README documents the older `com.cactuscompute:cactus:1.4.1-beta` library. Do not select that archived wrapper as the production integration without an explicit compatibility and maintenance decision.

A public issue against the published `cactus-android` AAR 1.4.3-beta reports a mismatch between the shipped runtime and currently published Cactus weight tensor formats. The issue was open at the time of this review. This report is a compatibility warning, not proof that every later engine build is affected.

The maintained `cactus-compute/engine` repository documents an Android source-build route:

- `cactus build --android`
- output: `libcactus_engine.so` and a static library
- C FFI entry points include `cactus_init`, `cactus_complete` and `cactus_destroy`
- the Android example uses a model directory and a JSON chat-message payload

The current engine's documented Android shared-library name is `libcactus_engine.so`, so the source probe now targets the corresponding Android load name `cactus_engine`. That probe only confirms that the shared library can be loaded; it does not prove API compatibility, model initialisation or inference. A pinned, tested native adapter is still required.

Research references:
- https://github.com/cactus-compute/engine
- https://github.com/cactus-compute/engine/blob/main/docs/finetuning.md
- https://github.com/cactus-compute/engine/blob/main/docs/cactus_engine.md
- https://github.com/cactus-compute/cactus-kotlin
- https://github.com/cactus-compute/engine/issues/795

## 4. Required runtime decision and compatibility manifest

Before implementation, pin and record:

| Field | Required evidence |
|---|---|
| Engine repository | Official Cactus Engine source |
| Engine revision | Immutable full Git commit SHA |
| Build toolchain | Exact NDK, CMake, compiler and Android API |
| ABI | ARM64-v8a shared library |
| Library | Built and inspected `libcactus_engine.so` |
| C API | Header and ABI signatures from the pinned revision |
| Model repository | Exact official Cactus/Qwen3 repository |
| Model revision | Immutable model commit SHA |
| Bundle | Exact Cactus runtime bundle, not an assumed GGUF or generic INT4 file |
| Quantisation | Exact CQ/Q format declared by the bundle |
| Licence | Runtime and exact model-artifact licence review |
| Artifact integrity | SHA-256 for every downloaded file and manifest |
| Compatibility | Successful load and generation on ARM64 using the pinned pair |

Do not assume GGUF Q4_0, Cactus INT4, and Cactus CQ4 are interchangeable. Do not use a model bundle built for a different runtime revision.

## 5. Required native adapter

Implement a narrow JNI/Kotlin adapter over the pinned C API. It must provide:

- native library initialisation and version reporting;
- model directory validation and authenticated manifest verification;
- model initialisation with a non-null handle;
- local-only completion with explicit cloud handoff disabled;
- streaming token delivery;
- cancellation with safe native lifetime management;
- deterministic model destruction and resource release;
- structured native error reporting;
- no network access during inference;
- no confidential prompt or matter content in telemetry or logs.

Do not infer success from `System.loadLibrary`, model-file existence or a non-null status flag. A successful inference acceptance test must verify a real generated response from the selected local model with networking disabled.

## 6. Resource governor

- At most one substantial generative model resident at a time.
- Sequential OCR, embedding and generation workloads unless physical measurements justify otherwise.
- Lazy load and explicit unload.
- Bounded context, passage count and output tokens.
- Cancellation must not free native resources while a native call is still using them.
- Preserve drafts and user work under memory pressure.
- No virtual-RAM expansion assumptions.
- No remote fallback when local inference fails.

## 7. Physical-device acceptance

Record device build, OS version, available storage, engine commit, model revision, artifact hashes and test corpus.

Measure:

- model bundle size and installation time;
- initialisation time and time to first token;
- sustained tokens per second;
- peak PSS and native heap;
- memory after unload;
- cancellation latency;
- battery and thermal behaviour;
- repeated-generation stability;
- crash and ANR behaviour;
- offline inference with network access disabled.

The app shell must remain usable while the model is absent, downloading, initialising or unavailable. The model must not delay the initial Compose shell.

## 8. Release gate

Cactus/Qwen3 remains **BLOCKED** until all of the following are true:

1. A pinned Cactus Engine revision builds reproducibly for ARM64.
2. The exact Qwen3-0.6B Cactus bundle is licensed, pinned and checksum-verified.
3. The exact runtime/bundle pair loads and generates on the target ABI.
4. The native adapter streams and cancels safely.
5. Network-disabled tests prove confidential inference stays local.
6. The Redmi 15C passes memory, thermal, battery and stability acceptance.

Until then, the UI must truthfully label the neural model as unavailable and may expose only the existing deterministic retrieval workflow as such.
