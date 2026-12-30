# Redmi 15C physical-device release gate

The signed release workflow now requires a physical-device job before it can publish the APK. The job runs only on a trusted Windows self-hosted GitHub Actions runner labelled `redmi15c`. This is necessary because GitHub-hosted runners do not have access to the owner's USB-connected handset.

## One-time setup

1. On the Windows PC connected to the Xiaomi Redmi 15C 4G, install Android SDK Platform Tools and ensure `adb.exe` is on the system PATH.
2. On the phone, enable Developer options and USB debugging. Connect the phone by USB, unlock it, accept the computer's RSA debugging prompt, and verify that `adb devices -l` shows exactly one device in state `device`.
3. In GitHub, open **VuDube/AskDubeAndroid2.0 → Settings → Actions → Runners → New self-hosted runner**.
4. Choose **Windows** and **x64**. Follow GitHub's page-specific download and registration commands on that PC. Do not paste the one-time runner registration token into chat or commit it.
5. During runner configuration, add the custom label `redmi15c` (retain the standard `self-hosted`, `Windows`, and `X64` labels).
6. Keep the runner online and the phone connected/unlocked when a production release workflow is dispatched.

## What the physical gate verifies

- Exactly one authorised USB device is attached.
- Device identity matches Redmi 15C / model code `25078RA3EA`.
- ABI is `arm64-v8a`.
- Physical RAM is read from Linux `/proc/meminfo: MemTotal`; zRAM/virtual RAM is explicitly excluded.
- The candidate APK's SHA-256 matches `SHA256SUMS.txt`.
- The exact production-signed APK is installed with `adb install -r`; the workflow never uninstalls the app or clears app data. A signing mismatch fails safely.
- AskDube's main Activity starts, the process remains alive, process PSS is recorded, and app-process logcat is checked for fatal exceptions, OOM and ANR markers.
- A bounded device acceptance report is uploaded as a workflow artifact. Raw logcat is not uploaded.

## Important limits

This physical smoke test does not prove neural inference. Production release is separately blocked until `scripts/verify_release_readiness.py` confirms a pinned, SHA-256-verified Cactus INT4 model, an integrated adapter and a valid ARM64 native library. Once that runtime is implemented, add a real on-device load/generate/cancel/unload test to this physical gate before changing the readiness contract.

If the phone is not connected or the runner is offline, the device job remains queued or fails; the publish job cannot run. Do not remove this gate to force a release.
