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

The previously referenced standalone `cactus-compute/cactus-kotlin` repository is archived (read-only since 24 July 2026). Do not use its old Maven AAR (`com.cactuscompute:cactus:1.4.1-beta`) as the production dependency.

The current Cactus documentation describes a source-based Android integration split across two maintained repositories:

- `cactus-compute/engine` provides the Cactus Engine native runtime and the `cactus build --android` build route.
- `cactus-compute/cactus` provides the maintained raw Kotlin bindings under `bindings/kotlin/`, including `Cactus.kt` and `CactusCallbacks.kt`.
- The Android native output is `libcactus_engine.so`, copied to `app/src/main/jniLibs/arm64-v8a/`.
- The Kotlin bridge uses the `com.cactus.CactusJNI` JNI surface and maps to the C FFI. Documented entry points include `nativeInit`, `nativeComplete`, and `nativeDestroy`; the higher-level Kotlin API includes `cactusInit`, `cactusComplete`, and `cactusDestroy`.

The native build repository, Kotlin binding source and model bundle must be pinned as one tested compatibility set. Do not combine an arbitrary Kotlin source revision with a different native engine revision.

The source probe now targets Android's load name `cactus_engine`. That only confirms that the shared library can be loaded; it does not prove that the Kotlin binding's JNI symbols match, that a model loads, or that inference works.

The archived standalone wrapper has a public issue reporting a model-weight/runtime mismatch for an older Android AAR. The maintained engine's compatibility documentation separately explains that breaking weight-format changes require matching model weight tags. The correct rule is to select the latest model weight tag that is not newer than the pinned engine runtime. The older AAR issue is a warning, not proof that the current source-based engine is affected.

The current engine documentation describes a pre-built runtime bundle as CQ weights plus a serialized graph and manifest. `cactus_init()` loads the model directory. Do not assume a loose weight ZIP is a complete runtime bundle.


### Qwen3-0.6B artifact candidates

The official `Cactus-Compute/Qwen3-0.6B` model repository has an Apache-2.0 model card. Its v1.7 model revision records an INT4 ZIP of 296,900,320 bytes with SHA-256:

`ef9d2f367f26a4fcdbf60f6e83d471ab8a5a53686c9b9bbdb815718f52c89f28`

It also records an INT8 ZIP of 601,636,673 bytes. This is a concrete candidate artifact record, but it is **not yet approved for deployment**: its exact compatibility with the pinned Android engine revision, expected directory layout, serialized graph and current runtime manifest has not been demonstrated.

The separate `Cactus-Compute/Qwen3-0.6B-cq` repository contains multiple level archives. Its `L4.zip` candidate is 371 MB with SHA-256 `fbe3d139b76257ef7ce06f31d140a8cc5d6334103b773820ee305fb59f922886`. The repository currently has no model card, and its public file listing does not establish that `L4` means four-bit quantisation or that the ZIP is a complete runtime bundle. Treat it only as a pinned candidate for inspection; do not select it by assumption.

### Maintained Cactus capabilities

- Cactus Engine is the local generation runtime.
- Needle 3 is a separate small on-device tool-calling/structured-extraction model.
- Whistle is a separate speech-recognition model.
- Mirage is a separate vision model.

These capabilities have distinct model weights and resource costs. They must not all be loaded concurrently or represented as part of the primary Qwen3 generator. Each requires a pinned model/runtime pair, explicit application role, licence and integrity review, and device-specific memory tests.

### Local-only enforcement

Cactus supports hybrid/cloud handoff. AskDube must explicitly disable it:

- Set the completion option `auto_handoff` to `false` where supported by the pinned binding.
- Do not call `cactus auth` or store a Cactus Cloud credential in the app.
- Do not set a cloud fallback provider or confidence-triggered handoff.
- Verify the response metadata reports `cloud_handoff=false`.
- Test inference with network access disabled and monitor network egress.

References:
- https://github.com/cactus-compute/engine
- https://github.com/cactus-compute/engine/blob/main/docs/finetuning.md
- https://github.com/cactus-compute/engine/blob/main/docs/cactus_engine.md
- https://github.com/cactus-compute/engine/blob/main/docs/compatibility.md
- https://github.com/cactus-compute/engine/issues/795
- https://github.com/cactus-compute/cactus-kotlin
- https://huggingface.co/Cactus-Compute/Qwen3-0.6B
- https://huggingface.co/Cactus-Compute/Qwen3-0.6B-cq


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

## 7.1 Model download integrity hardening

The model-download scaffold validates HTTP resume responses rather than blindly appending bytes:

- HTTP 200 restarts from byte zero if a server ignores Range; Content-Length must match the pinned size when supplied.
- HTTP 206 is accepted only for a requested non-zero offset and only when Content-Range begins at the exact partial-file length, ends at the pinned final byte, declares the pinned total size and agrees with Content-Length when supplied.
- Unsolicited partial responses, offset mismatches, truncated ranges, oversized data and total-size mismatches are rejected.
- Network permission is re-read at bounded 1 MiB transfer intervals and before checksum verification.
- The completed transfer must match the exact pinned size and SHA-256 before installation. A failed install rename is surfaced instead of ignored.

This hardens the future artifact path; it does not approve a model bundle or enable downloads. The model descriptor remains unvalidated and the native inference adapter remains disabled.

## 8. Release gate

Cactus/Qwen3 remains **BLOCKED** until all of the following are true:

1. A pinned Cactus Engine revision builds reproducibly for ARM64.
2. The exact Qwen3-0.6B Cactus bundle is licensed, pinned and checksum-verified.
3. The exact runtime/bundle pair loads and generates on the target ABI.
4. The native adapter streams and cancels safely.
5. Network-disabled tests prove confidential inference stays local.
6. The Redmi 15C passes memory, thermal, battery and stability acceptance.

Until then, the UI must truthfully label the neural model as unavailable and may expose only the existing deterministic retrieval workflow as such.
