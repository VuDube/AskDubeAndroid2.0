package com.askdube

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.ai.ModelDescriptor
import com.askdube.core.ai.ModelLifecycleState
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.security.BiometricCapability
import com.askdube.core.security.KeystoreStatus
import com.askdube.ui.screens.AppLockOverlayScreen
import com.askdube.ui.screens.OnboardingFlowScreen
import com.askdube.ui.theme.AskDubeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = RobolectricTestApplication::class, sdk = [35], qualifiers = "w411dp-h915dp")
class AskDubeUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboardingFlow_advancesThroughAll5StepsAndCompletes() {
        var completed = false
        val telemetry = DeviceTelemetrySnapshot(
            deviceModel = "Xiaomi Redmi 15C 4G",
            androidVersion = "15",
            apiLevel = 35,
            supportedAbis = listOf("arm64-v8a"),
            isArm64Supported = true,
            totalRamBytes = 4_000_000_000L,
            availableRamBytes = 1_800_000_000L,
            isLowMemory = false,
            availableStorageBytes = 16_000_000_000L,
            totalStorageBytes = 128_000_000_000L,
            isNetworkAvailable = false
        )
        val keystore = KeystoreStatus(keystoreAvailable = true, masterKeyExists = true, algorithm = "AES-256-GCM")
        val inference = InferenceStatusSnapshot(
            lifecycleState = ModelLifecycleState.NOT_INSTALLED,
            descriptor = ModelDescriptor(),
            artifactPresentOnDisk = false,
            artifactSha256 = null,
            cactusNativeLoaded = false,
            statusDetail = "Not installed",
            lastUpdatedAt = 1L
        )

        composeRule.setContent {
            AskDubeTheme {
                OnboardingFlowScreen(
                    telemetry = telemetry,
                    keystoreStatus = keystore,
                    biometricCapability = BiometricCapability.AVAILABLE,
                    inferenceStatus = inference,
                    biometricEnabled = false,
                    recoveryConfirmed = false,
                    onToggleBiometric = {},
                    onConfirmRecovery = {},
                    onComplete = { completed = true }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_get_started_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Privacy & Data Handling").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Device Compatibility Check").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Local Security & Recovery").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_open_app_button").performScrollTo().performClick()

        assertTrue(completed)
    }

    @Test
    fun appLockOverlay_invokesUnlockCallback() {
        var unlocked = false
        composeRule.setContent {
            AskDubeTheme {
                AppLockOverlayScreen(errorText = null, onRequestUnlock = { unlocked = true })
            }
        }
        composeRule.onNodeWithTag("unlock_workspace_button").assertIsDisplayed().performClick()
        assertTrue(unlocked)
    }
}
