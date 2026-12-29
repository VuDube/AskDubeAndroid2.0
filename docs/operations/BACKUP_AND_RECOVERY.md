# Backup and Recovery

Android application backup is disabled. Room is configured for SQLCipher with a passphrase wrapped by Android Keystore. New originals are AKD1 encrypted with per-object data keys wrapped by Android Keystore. The key hierarchy is device-bound.

Portable recovery, cross-device restore, key rotation and revocation are not implemented. Cloud sync fails closed and must not be treated as a backup.

**Critical:** loss/reset of the Android Keystore master key can make the encrypted database and document originals unrecoverable. Do not clear app data or reset the device while diagnosing an unlock failure.

Before production, implement and test user-controlled recovery, rotation, revocation, second-device restore, process-death/reinstall scenarios and documented loss cases. Keep cloud backup disabled for confidential documents until acceptance.
