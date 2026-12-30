#!/usr/bin/env python3
"""Fail-closed production gate for the exact local Cactus/Qwen3 Android runtime."""
from __future__ import annotations

import hashlib
import json
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/java/com/askdube/core/ai/LocalInferenceEngine.kt"
NATIVE = ROOT / "app/src/main/jniLibs/arm64-v8a/libcactus_engine.so"
BUILD_METADATA = NATIVE.parent / "cactus-engine-build.json"


def fail(message: str) -> None:
    print(f"RELEASE BLOCKED: {message}", file=sys.stderr)


def main() -> int:
    errors: list[str] = []
    if not SOURCE.is_file():
        errors.append(f"Missing inference source: {SOURCE.relative_to(ROOT)}")
        source = ""
    else:
        source = SOURCE.read_text(encoding="utf-8")

    bridge = re.search(r"object\s+CactusNativeBridge\s*\{(?P<body>.*?)\n\}", source, re.S)
    if not bridge or not re.search(
        r"const\s+val\s+isInferenceAdapterIntegrated\s*:\s*Boolean\s*=\s*true\b",
        bridge.group("body") if bridge else "",
    ):
        errors.append("CactusNativeBridge must contain a reviewed, integrated adapter flag set to true.")

    revision = weight_version = digest = runtime_name = None
    descriptor = re.search(r"data\s+class\s+ModelDescriptor\s*\((?P<body>.*?)\n\)", source, re.S)
    body = descriptor.group("body") if descriptor else ""
    if not descriptor:
        errors.append("ModelDescriptor declaration was not found.")
    else:
        def field(pattern: str) -> str | None:
            match = re.search(pattern, body)
            return match.group(1) if match else None

        revision = field(r'pinnedRevision\s*:\s*String\s*=\s*"([^"]+)"')
        quantisation = field(r'quantisation\s*:\s*String\s*=\s*"([^"]+)"')
        size = field(r'approxSizeBytes\s*:\s*Long\s*=\s*(\d+)')
        weight_version = field(r'weightVersion\s*:\s*String\s*=\s*"([^"]+)"')
        runtime_name = field(r'runtimeName\s*:\s*String\s*=\s*"([^"]+)"')
        url = field(r'defaultSourceUrl\s*:\s*String\s*=\s*"([^"]*)"')
        digest = field(r'expectedSha256\s*:\s*String\?\s*=\s*"([^"]+)"')
        validated = field(r'artifactValidated\s*:\s*Boolean\s*=\s*(true|false)')

        if not revision or not re.fullmatch(r"[0-9a-fA-F]{7,40}", revision):
            errors.append("Model revision must be an immutable verified commit identifier (7–40 hexadecimal characters).")
        if not quantisation or "INT4" not in quantisation.upper():
            errors.append("The selected model artifact must explicitly identify the required INT4 quantisation.")
        if not size or int(size) <= 0:
            errors.append("The exact model artifact byte size must be pinned and positive.")
        if not url or not url.startswith("https://") or not revision or f"/resolve/{revision}/" not in url:
            errors.append("The exact model artifact must have an HTTPS URL pinned to the same immutable model revision.")
        if not digest or not re.fullmatch(r"[0-9a-fA-F]{64}", digest):
            errors.append("The exact model artifact must have a pinned 64-character SHA-256 digest.")
        if validated != "true":
            errors.append("ModelDescriptor.artifactValidated must be true only after compatibility and integrity proof.")
        if not weight_version or not re.fullmatch(r"\d+\.\d+", weight_version):
            errors.append("The exact Cactus model weight version must be pinned (for example 1.14).")

    if not NATIVE.is_file() or NATIVE.stat().st_size < 1024:
        errors.append("The production ARM64 libcactus_engine.so is missing or implausibly small.")
    else:
        header = NATIVE.read_bytes()[:20]
        if len(header) < 20 or header[:4] != b"\x7fELF":
            errors.append("libcactus_engine.so is not a valid ELF shared library.")
        elif header[4] != 2 or struct.unpack("<H", header[18:20])[0] != 183:
            errors.append("libcactus_engine.so must be ELF64 AArch64 (EM_AARCH64=183).")

    if not BUILD_METADATA.is_file():
        errors.append("Pinned Cactus engine build metadata is missing beside libcactus_engine.so.")
    else:
        try:
            metadata = json.loads(BUILD_METADATA.read_text(encoding="utf-8"))
            runtime_version = metadata.get("engineVersion", "")
            source_commit = metadata.get("sourceCommit", "")
            build_command = metadata.get("buildCommand", "")
            abi = metadata.get("abi", "")
            library_sha = metadata.get("librarySha256", "")
            if not re.fullmatch(r"\d+\.\d+\.\d+", runtime_version):
                errors.append("Cactus engineVersion must be pinned as exact semantic version X.Y.Z.")
            elif not runtime_name or runtime_version not in runtime_name:
                errors.append("Cactus build metadata engineVersion must match the runtime version declared in ModelDescriptor.")
            # Engine package semver and model weight-format version are separate
            # version namespaces. Never compare e.g. engine 2.2.2 numerically with
            # a Hugging Face weight tag 1.14. Require an exact, test-backed pairing.
            compatibility = metadata.get("modelCompatibility")
            if not isinstance(compatibility, dict):
                errors.append("Cactus build metadata must contain a modelCompatibility proof object.")
            else:
                if compatibility.get("modelRevision") != revision:
                    errors.append("Cactus compatibility proof modelRevision does not match the pinned model commit.")
                if compatibility.get("weightVersion") != weight_version:
                    errors.append("Cactus compatibility proof weightVersion does not exactly match ModelDescriptor.")
                if str(compatibility.get("artifactSha256", "")).lower() != str(digest or "").lower():
                    errors.append("Cactus compatibility proof artifact SHA-256 does not match the pinned archive.")
                if compatibility.get("loadTestPassed") is not True:
                    errors.append("The exact pinned model must pass a real native load test.")
                if compatibility.get("generateTestPassed") is not True:
                    errors.append("The exact pinned model must pass a real native text-generation test.")
                if compatibility.get("offlineInferencePassed") is not True:
                    errors.append("The exact pinned model must pass inference with network access disabled.")
                if compatibility.get("deviceModel") != "Redmi 15C 4G":
                    errors.append("Model compatibility must be demonstrated on the target Redmi 15C 4G.")
                report_path = compatibility.get("testReportPath", "")
                report_sha = compatibility.get("testReportSha256", "")
                if not isinstance(report_path, str) or not report_path:
                    errors.append("A repository-stored Redmi 15C model compatibility report path is required.")
                else:
                    report_file = (ROOT / report_path).resolve()
                    if not report_file.is_relative_to(ROOT) or not report_file.is_file():
                        errors.append("The Redmi 15C model compatibility report is missing or outside the repository.")
                    else:
                        actual_report_sha = hashlib.sha256(report_file.read_bytes()).hexdigest()
                        if not re.fullmatch(r"[0-9a-fA-F]{64}", str(report_sha)):
                            errors.append("The Redmi 15C model compatibility report SHA-256 is missing or invalid.")
                        elif actual_report_sha.lower() != report_sha.lower():
                            errors.append("The Redmi 15C model compatibility report SHA-256 does not match.")
                        try:
                            report = json.loads(report_file.read_text(encoding="utf-8"))
                            if report.get("modelRevision") != revision:
                                errors.append("The device report model revision does not match the pinned model.")
                            if report.get("weightVersion") != weight_version:
                                errors.append("The device report weight version does not match the pinned model.")
                            if str(report.get("artifactSha256", "")).lower() != str(digest or "").lower():
                                errors.append("The device report model archive SHA-256 does not match.")
                            if report.get("deviceModel") != "Redmi 15C 4G" or report.get("abi") != "arm64-v8a":
                                errors.append("The device report does not identify the target Redmi 15C ARM64 device.")
                            if report.get("loadTest") != "passed" or report.get("generateTest") != "passed":
                                errors.append("The device report does not record successful model load and generation.")
                            if report.get("offlineInference") != "passed":
                                errors.append("The device report does not prove inference succeeds without network access.")
                        except (OSError, json.JSONDecodeError, AttributeError) as exc:
                            errors.append(f"The Redmi 15C model compatibility report is invalid: {exc}")
            if not re.fullmatch(r"[0-9a-fA-F]{40}", source_commit):
                errors.append("Cactus sourceCommit must be a full 40-character Git commit SHA.")
            if build_command != "cactus build --android":
                errors.append("Cactus native library must be built using the documented Android build command.")
            if abi != "arm64-v8a":
                errors.append("Cactus build metadata ABI must be arm64-v8a.")
            if not re.fullmatch(r"[0-9a-fA-F]{64}", library_sha):
                errors.append("Cactus build metadata must include the native library SHA-256.")
            elif NATIVE.is_file():
                actual_library_sha = hashlib.sha256(NATIVE.read_bytes()).hexdigest()
                if actual_library_sha.lower() != library_sha.lower():
                    errors.append("Cactus build metadata SHA-256 does not match libcactus_engine.so.")
        except (OSError, json.JSONDecodeError, TypeError, AttributeError) as exc:
            errors.append(f"Cactus engine build metadata is invalid: {exc}")

    if errors:
        for error in errors:
            fail(error)
        return 1

    print("PASS: pinned Cactus adapter, validated INT4 model artifact, SHA-256 and ARM64 ELF library are present.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
