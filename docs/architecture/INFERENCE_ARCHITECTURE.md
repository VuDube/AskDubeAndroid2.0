# Inference Architecture

**Current status: neural inference is not implemented.**

The repository contains Cactus lifecycle/probe scaffolding but no bundled Cactus Android native library or complete Kotlin binding. The Qwen3 descriptor has no validated Cactus-compatible artifact URL, immutable revision or SHA-256. `artifactValidated=false`; model download is disabled in both code and UI.

The current response path uses local FTS4 retrieval, prompt-injection screening, citation checks and deterministic legal-structure rules. It must not be described as LLM generation, autonomous reasoning or neural streaming.

Activation gates: pin and review the Cactus Android SDK; build/package native libraries for supported ABIs; validate exact model format, revision, licence, size and SHA-256; implement real generation/cancellation/streaming/context limits; add offline legal-quality, memory, thermal and battery benchmarks; complete Redmi 15C acceptance.

See [AI runtime](AI_RUNTIME.md).
