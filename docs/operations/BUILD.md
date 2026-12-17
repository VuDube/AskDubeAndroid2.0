# Build and Test

Debug validation:
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

The last command requires a configured emulator/device. SQLCipher and AKD1 instrumentation must pass before encryption is accepted.

Gateway tests:
```bash
cd backend/research-gateway
node --experimental-strip-types --test test/gateway.test.mjs
```

Release tasks fail unless persistent signing inputs are configured. The release workflow currently builds a signed APK, not an AAB. See [Acceptance Report](../testing/ACCEPTANCE_REPORT.md).
