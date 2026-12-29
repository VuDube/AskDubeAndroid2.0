#!/usr/bin/env python3
"""Fail-closed production gate for the exact local Cactus/Qwen3 Android runtime."""
from __future__ import annotations

import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/java/com/askdube/core/ai/LocalInferenceEngine.kt"
NATIVE = ROOT / "app/src/main/jniLibs/arm64-v8a/libcactus_engine.so"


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

    if not NATIVE.is_file() or NATIVE.stat().st_size < 1024:
        errors.append("The production ARM64 libcactus_engine.so is missing or implausibly small.")
    else:
        header = NATIVE.read_bytes()[:20]
        if len(header) < 20 or header[:4] != b"\x7fELF":
            errors.append("libcactus_engine.so is not a valid ELF shared library.")
        elif header[4] != 2 or struct.unpack("<H", header[18:20])[0] != 183:
            errors.append("libcactus_engine.so must be ELF64 AArch64 (EM_AARCH64=183).")

    if errors:
        for error in errors:
            fail(error)
        return 1

    print("PASS: pinned Cactus adapter, validated INT4 model artifact, SHA-256 and ARM64 ELF library are present.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
