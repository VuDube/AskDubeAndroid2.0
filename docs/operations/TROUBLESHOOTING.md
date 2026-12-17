# Troubleshooting

- **Encrypted workspace fails to unlock:** do not clear app data, uninstall or reset Android Keystore. Preserve database/vault files and the original device; portable recovery is not implemented.
- **Document import fails:** reselect through the system picker. Durable WorkManager import requires a persistable read grant. Check job state and available storage; transient I/O failures may retry.
- **Research returns HTTP 503:** expected fail-closed state while `RESEARCH_GATEWAY_ENABLED` is unset. Do not enable before authentication, distributed quotas and privacy controls pass.
- **Passkey verification returns HTTP 501:** passkey authentication is deliberately unavailable pending a real WebAuthn relying party.
- **Qwen/Cactus download unavailable:** intentional; no verified Cactus-compatible artifact/runtime exists. Do not rename a generic GGUF file as a Cactus artifact.
- **CI fails:** inspect the exact run, job, test report and emulator logcat artifacts. A passing gateway job is not a passing Android build.
