# AskDube Cloud Vault — Key Recovery and Portability Security Decision

Status: Blocking design requirement before cross-device cloud restore.

## Problem

The current AKD1 encryption helper can wrap a per-object data-encryption key using Android Keystore or an explicitly supplied key-encryption key. When the implicit Android Keystore master key is used, the encrypted object is tied to that installation/device key. Uploading that envelope to a cloud drive does not make it decryptable on a replacement device.

## Required design

Separate document encryption from device key protection:

- Vault key: random 256-bit secret shared only with authorised AskDube devices through a verified recovery process.
- Device wrapping key: non-exportable Android Keystore key unique to each device.
- Recovery wrapping: portable, user-controlled recovery factor wraps the vault key using a versioned KDF and authenticated encryption.
- Object DEK: fresh random 256-bit key per document, used for AES-256-GCM.
- Object envelope: wraps each object DEK with the vault key and authenticates format/version/document integrity metadata.

The provider receives only the resulting ciphertext envelope and opaque object name.

## Required safeguards

1. Never derive the vault key directly from a short PIN.
2. Use a reviewed password KDF with calibrated parameters and a random per-vault salt; document algorithm and version.
3. Bind format version, vault identifier and key version as AEAD associated data.
4. Verify recovery on a second device/test installation before enabling remote backup.
5. Support vault-key rotation by rewrapping object DEKs where the envelope format permits.
6. Revoke lost devices by removing their wrapped vault-key grants and rotating the vault key as required.
7. Keep recovery secrets out of logs, analytics, clipboard history where avoidable, and ordinary preferences.
8. Explain that losing all recovery factors may make cloud ciphertext permanently inaccessible.
9. Do not claim end-to-end encryption or zero-knowledge until network inspection and complete key-flow review prove it.

## Migration requirement

The current local vault and document-ingestion paths must be migrated transactionally. Existing device-wrapped objects must remain readable on the originating installation until migration is verified. Do not delete originals or replace database references before ciphertext, hashes and metadata are validated.

## Release gate

Cloud restore to a new device remains disabled until key generation and recovery tests pass; wrong-secret and tampered-envelope tests fail closed; process death during enrollment is recoverable; key rotation and device revocation are tested; a second-device restore succeeds; and security review signs off the protocol.
