# Development Setup

Required: Android Studio, Android SDK 36/build tools, JDK 21, repository Gradle wrapper (Gradle 9.3.1), Git and Node.js 22.18 for gateway tests. Android module minSdk is 26.

```bash
git clone https://github.com/VuDube/AskDubeAndroid2.0.git
cd AskDubeAndroid2.0
./gradlew --version
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
cd backend/research-gateway
npm install
node --experimental-strip-types --test test/gateway.test.mjs
```

There is no `package-lock.json`, so gateway dependency installation is not fully reproducible. Never commit local secrets. Release builds require the persistent signing keystore and signing environment variables; Cloudflare deployment requires separate credentials.
