import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val releaseKeystorePath: String? = System.getenv("RELEASE_KEYSTORE_PATH")
val releaseKeystorePassword: String? = System.getenv("RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("RELEASE_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("RELEASE_KEY_PASSWORD")
val updateManifestUrl = System.getenv("ASKDUBE_UPDATE_MANIFEST_URL")?.trim().orEmpty()
val escapedUpdateManifestUrl = updateManifestUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val releaseCertSha256 = System.getenv("ASKDUBE_RELEASE_CERT_SHA256")?.replace(":", "")?.uppercase().orEmpty()
val escapedReleaseCertSha256 = releaseCertSha256.replace("\\", "\\\\").replace("\"", "\\\"")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseKeystorePath).exists()

val promptAssetsDirectory = layout.projectDirectory.dir("src/main/assets/prompts")
val generatedPromptIntegrityDirectory = layout.buildDirectory.dir("generated/promptIntegrity")

val generatePromptIntegrity by tasks.registering {
    inputs.dir(promptAssetsDirectory)
    outputs.file(generatedPromptIntegrityDirectory.map { it.file("prompts/asset-integrity.sha256") })

    doLast {
        val sourceRoot = promptAssetsDirectory.asFile
        val entries = sourceRoot.walkTopDown()
            .filter { it.isFile && it.name != "asset-integrity.sha256" }
            .sortedBy { it.relativeTo(sourceRoot).invariantSeparatorsPath }
            .map { file ->
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(file.readBytes())
                    .joinToString("") { byte: Byte -> "%02x".format(byte) }
                "$digest  ${file.relativeTo(sourceRoot).invariantSeparatorsPath}"
            }
            .toList()

        check(entries.isNotEmpty()) { "The required prompt asset directory is empty." }
        val output = generatedPromptIntegrityDirectory.get()
            .file("prompts/asset-integrity.sha256")
            .asFile
        output.parentFile.mkdirs()
        output.writeText(entries.joinToString(separator = "\n", postfix = "\n"), Charsets.UTF_8)
    }
}

val releaseBuildRequested = gradle.startParameter.taskNames.any { taskName ->
    taskName.contains("release", ignoreCase = true)
}
if (releaseBuildRequested && !hasReleaseSigning) {
    throw GradleException(
        "Release signing is mandatory. Configure the persistent release keystore and all signing environment variables; unsigned release builds are refused."
    )
}

android {
    namespace = "com.askdube"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.askdube.legalza"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("ASKDUBE_VERSION_CODE")?.toIntOrNull()) ?: 1
        versionName = System.getenv("ASKDUBE_VERSION_NAME") ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${escapedUpdateManifestUrl}\"")
        buildConfigField("String", "RELEASE_CERT_SHA256", "\"${escapedReleaseCertSha256}\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Use Android Gradle Plugin's generated local debug signing config.
        // CI must not depend on a committed or externally provisioned debug keystore.
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

android.sourceSets.getByName("main").assets.srcDir(generatedPromptIntegrityDirectory)
tasks.named("preBuild").configure { dependsOn(generatePromptIntegrity) }

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.mlkit.text.recognition)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.room3.runtime)
    kspAndroidTest(libs.androidx.room3.compiler)
    androidTestImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
