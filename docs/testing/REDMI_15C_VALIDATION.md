# Redmi 15C 4G Physical Device Validation Baseline

## Target Hardware Specification (`AGENTS.md §7`)
- **Device:** Redmi 15C 4G
- **Physical RAM:** 4 GB (virtual RAM expansion MUST NOT be assumed in architecture)
- **SoC:** MediaTek Helio G81-Ultra
- **ABI:** ARM64-v8a

## Validation Matrix Status
| Metric / Benchmark | Target / Threshold | Observed Result |
|---|---|---|
| Cold & warm launch time | Smooth first frame via Android SplashScreen API | **Not yet executed — pending physical handset** |
| Peak process memory during PDF + FTS4 indexing | No OOM on 4 GB physical RAM | **Not yet executed — pending physical handset** |
| Model load (`Qwen3-0.6B` quantised) & `onTrimMemory` unload | Enforce measured free-physical-RAM guard + deterministic native unload | **Not yet executed — pending physical handset**. The source currently probes `libcactus_engine.so` (`System.loadLibrary("cactus_engine")`), but the inference adapter is explicitly not integrated, and the exact Cactus-compatible model revision/quantisation is unresolved. A successful library load would not prove model inference. |
| Streaming tokens/sec & thermal stability | Sustained thermal stability without ANR | **Not yet executed — pending physical handset** |
| SAF import + 9-Stage Forensic Audit latency | Responsive progress indicator & WorkManager durability | **Not yet executed — pending physical handset** |

*Per `AGENTS.md §2.3 & §8.1`, benchmarks are never fabricated or inferred from other devices.*
