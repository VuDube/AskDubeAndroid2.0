package com.askdube.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.askdube.R
import com.askdube.core.ai.InferenceStatusSnapshot
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.DeviceTelemetrySnapshot
import com.askdube.core.security.BiometricCapability
import com.askdube.core.security.KeystoreStatus
import com.askdube.ui.components.BadgeTone
import com.askdube.ui.components.PrimaryNavyButton
import com.askdube.ui.components.SecondaryOutlinedButton
import com.askdube.ui.components.StatusBadge
import com.askdube.ui.theme.PrimaryNavy
import com.askdube.ui.theme.WarmGold

@Composable
fun OnboardingFlowScreen(
    telemetry: DeviceTelemetrySnapshot,
    keystoreStatus: KeystoreStatus,
    biometricCapability: BiometricCapability,
    inferenceStatus: InferenceStatusSnapshot,
    biometricEnabled: Boolean,
    recoveryConfirmed: Boolean,
    onToggleBiometric: (Boolean) -> Unit,
    onConfirmRecovery: (Boolean) -> Unit,
    onComplete: (practitionerName: String) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var practitionerName by remember { mutableStateOf("") }
    var showTechnicalDetails by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (step + 1) / 5f },
                    modifier = Modifier.fillMaxWidth(),
                    color = PrimaryNavy,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                when (step) {
                    0 -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PrimaryNavy),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_askdube_splash),
                                        contentDescription = "AskDube emblem",
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "AskDube",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "South African Legal Intelligence",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WarmGold
                                        )
                                    }
                                }
                                Image(
                                    painter = painterResource(id = R.drawable.img_legal_workspace_hero),
                                    contentDescription = "Legal research workspace",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }

                        Text(
                            text = "Privacy-First Litigation & Legal Research",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Built for South African criminal and civil practice. Manage matters, index documents locally, run forensic chronologies and ZAR reconciliations, and draft structured legal work products on your device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = practitionerName,
                            onValueChange = { practitionerName = it },
                            label = { Text("Practitioner / Profile Name (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        PrimaryNavyButton(
                            text = "Get Started",
                            onClick = { step = 1 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_get_started_button")
                        )
                        SecondaryOutlinedButton(
                            text = "Learn About Privacy & Data Handling",
                            onClick = { step = 1 },
                            icon = Icons.Default.PrivacyTip,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    1 -> {
                        Text("Privacy & Data Handling", style = MaterialTheme.typography.headlineMedium)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("• Confidential matter documents remain stored locally on your device by default.")
                                Text("• Local retrieval, forensic scans, and drafting operate offline with zero external AI uploads.")
                                Text("• Online legal research is disabled by default and separates de-identified legal queries from local matters.")
                                Text("• Cloud storage providers (Drive, OneDrive, Dropbox, S3) are optional and inactive until explicitly configured.")
                                Text("• AI and automated outputs require practitioner review before filing or reliance.")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryOutlinedButton(
                                text = "Back",
                                onClick = { step = 0 },
                                modifier = Modifier.weight(1f)
                            )
                            PrimaryNavyButton(
                                text = "Continue",
                                onClick = { step = 2 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_continue_button")
                            )
                        }
                    }

                    2 -> {
                        Text("Device Compatibility Check", style = MaterialTheme.typography.headlineMedium)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Architecture", fontWeight = FontWeight.SemiBold)
                                    StatusBadge(
                                        label = if (telemetry.isArm64Supported) "ARM64 Supported" else "Non-ARM64",
                                        tone = if (telemetry.isArm64Supported) BadgeTone.SUCCESS else BadgeTone.WARNING
                                    )
                                }
                                Text("Device: ${telemetry.deviceModel}")
                                Text("Android: ${telemetry.androidVersion} (API ${telemetry.apiLevel})")
                                Text("Physical RAM: ${DateTimeUtils.formatBytes(telemetry.totalRamBytes)} (${DateTimeUtils.formatBytes(telemetry.availableRamBytes)} free)")
                                Text("Internal Storage Free: ${DateTimeUtils.formatBytes(telemetry.availableStorageBytes)}")

                                TextButton(onClick = { showTechnicalDetails = !showTechnicalDetails }) {
                                    Text(if (showTechnicalDetails) "Hide Technical Details" else "View Technical Details")
                                }
                                if (showTechnicalDetails) {
                                    Text(
                                        text = "ABIs: ${telemetry.supportedAbis.joinToString()}\nKeystore: ${keystoreStatus.algorithm}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryOutlinedButton("Back", onClick = { step = 1 }, modifier = Modifier.weight(1f))
                            PrimaryNavyButton(
                                "Continue",
                                onClick = { step = 3 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_continue_button")
                            )
                        }
                    }

                    3 -> {
                        Text("Local Security & Recovery", style = MaterialTheme.typography.headlineMedium)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Device Biometric / PIN Lock", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = when (biometricCapability) {
                                                BiometricCapability.AVAILABLE -> "Protects local app access using device biometrics or PIN."
                                                BiometricCapability.NONE_ENROLLED -> "No screen lock/biometrics enrolled on this device."
                                                else -> "Biometric prompt unavailable on this hardware."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = biometricEnabled,
                                        onCheckedChange = onToggleBiometric,
                                        enabled = biometricCapability == BiometricCapability.AVAILABLE,
                                        modifier = Modifier.testTag("biometric_setup_switch")
                                    )
                                }
                                StatusBadge(
                                    label = if (keystoreStatus.masterKeyExists) "Android Keystore AES-256 Key Ready" else "Keystore Pending",
                                    tone = if (keystoreStatus.masterKeyExists) BadgeTone.SUCCESS else BadgeTone.WARNING,
                                    iconOverride = Icons.Default.Security
                                )
                                Text(
                                    text = "Recovery Warning: Local Keystore keys are bound to this device. Without an external encrypted backup, losing this handset makes local vault files unrecoverable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("I understand local recovery limits", modifier = Modifier.weight(1f))
                                    Switch(checked = recoveryConfirmed, onCheckedChange = onConfirmRecovery)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryOutlinedButton("Back", onClick = { step = 2 }, modifier = Modifier.weight(1f))
                            PrimaryNavyButton(
                                "Continue",
                                onClick = { step = 4 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_continue_button")
                            )
                        }
                    }

                    4 -> {
                        Text("On-Device AI Model & Readiness", style = MaterialTheme.typography.headlineMedium)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Memory, contentDescription = null, tint = PrimaryNavy)
                                    Text(inferenceStatus.descriptor.modelId, style = MaterialTheme.typography.titleMedium)
                                }
                                Text("Runtime: ${inferenceStatus.descriptor.runtimeName}", style = MaterialTheme.typography.bodySmall)
                                Text("Quantisation: ${inferenceStatus.descriptor.quantisation}", style = MaterialTheme.typography.bodySmall)
                                Text("Approx Size: ${DateTimeUtils.formatBytes(inferenceStatus.descriptor.approxSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                                Text("Licence: ${inferenceStatus.descriptor.licence}", style = MaterialTheme.typography.bodySmall)
                                StatusBadge(
                                    label = inferenceStatus.lifecycleState.name.replace("_", " "),
                                    tone = if (inferenceStatus.artifactPresentOnDisk) BadgeTone.SUCCESS else BadgeTone.INFO
                                )
                                Text(
                                    text = inferenceStatus.statusDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryNavy)
                                    Text("Workspace Ready", fontWeight = FontWeight.SemiBold)
                                }
                                Text("You can enter AskDube immediately. Local matters, document FTS4 search, forensic extraction, and legal drafting work offline right away.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryOutlinedButton("Back", onClick = { step = 3 }, modifier = Modifier.weight(1f))
                            PrimaryNavyButton(
                                text = "Open AskDube",
                                onClick = { onComplete(practitionerName) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_open_app_button")
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun AppLockOverlayScreen(
    errorText: String?,
    onRequestUnlock: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryNavy)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_askdube_splash),
                contentDescription = "AskDube emblem",
                modifier = Modifier.size(72.dp)
            )
            Text(
                text = "AskDube Locked",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Text(
                text = "Authenticate with your device biometric or screen-lock credential to access confidential legal matters.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            if (!errorText.isNullOrBlank()) {
                StatusBadge(label = errorText, tone = BadgeTone.ERROR, iconOverride = Icons.Default.Lock)
            }
            PrimaryNavyButton(
                text = "Unlock Workspace",
                onClick = onRequestUnlock,
                icon = Icons.Default.Fingerprint,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("unlock_workspace_button")
            )
        }
    }
}
