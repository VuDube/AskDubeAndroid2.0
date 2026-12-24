package com.askdube

import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.DraftEntity
import com.askdube.core.database.DraftingAndResearchDao
import com.askdube.core.database.MatterEntity
import com.askdube.core.drafting.DraftQaAnalyzer
import com.askdube.core.drafting.LegalTemplateCatalog
import com.askdube.core.research.LegalResearchService
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.storage.OAuthCloudDriveAdapter
import com.askdube.core.storage.OAuthDriveConfig
import com.askdube.core.storage.S3CompatibleStorageProvider
import com.askdube.core.storage.S3ProviderConfig
import com.askdube.core.update.AppUpdateManager
import com.askdube.core.storage.isValidS3ObjectKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking

class AskDubeCoreUnitTest {

    private fun fakeDraftingAndResearchDao(): DraftingAndResearchDao =
        Proxy.newProxyInstance(
            DraftingAndResearchDao::class.java.classLoader,
            arrayOf(DraftingAndResearchDao::class.java)
        ) { _, _, _ -> null } as DraftingAndResearchDao

    @Test
    fun offlineOnlyNetworkPolicy_failsClosedWhenEnabled() {
        assertFalse(NetworkAccessPolicy.allowsNetwork(offlineOnlyMode = true))
        assertTrue(NetworkAccessPolicy.allowsNetwork(offlineOnlyMode = false))
    }

    @Test
    fun updateDownloadNetworkPolicy_isRecheckedAtBoundedIntervalsAndOnCounterRegression() {
        val interval = AppUpdateManager.NETWORK_POLICY_RECHECK_INTERVAL_BYTES
        assertFalse(AppUpdateManager.shouldRecheckNetworkPolicy(0L, 0L))
        assertFalse(AppUpdateManager.shouldRecheckNetworkPolicy(interval - 1L, 0L))
        assertTrue(AppUpdateManager.shouldRecheckNetworkPolicy(interval, 0L))
        assertTrue(AppUpdateManager.shouldRecheckNetworkPolicy(interval * 2L, interval))
        assertTrue(AppUpdateManager.shouldRecheckNetworkPolicy(0L, interval))
    }

    @Test
    fun s3Provider_deniesRemoteOperationsWhenNetworkPolicyIsNotInjected() = runBlocking {
        val provider = S3CompatibleStorageProvider(
            S3ProviderConfig(
                providerId = "test_s3",
                endpoint = "https://example.invalid",
                region = "af-south-1",
                bucket = "test",
                accessKeyId = "test",
                secretAccessKey = "test"
            )
        )

        val result = provider.verifyConnection()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Remote cloud storage is blocked") == true)
    }

    @Test
    fun s3ObjectKeyValidation_acceptsOnlyAskDubeOpaqueKeys() {
        assertTrue(isValidS3ObjectKey("askdube/012345abcdef/123e4567-e89b-12d3-a456-426614174000.akd1"))
        assertTrue(isValidS3ObjectKey("askdube/unassigned/123e4567-e89b-12d3-a456-426614174000.akd1"))
        assertFalse(isValidS3ObjectKey("../secrets"))
        assertFalse(isValidS3ObjectKey("askdube/../../secrets.akd1"))
        assertFalse(isValidS3ObjectKey("https://attacker.invalid/object.akd1"))
        assertFalse(isValidS3ObjectKey("askdube/012345abcdef/object.akd1?delete=true"))
        assertFalse(isValidS3ObjectKey("askdube/012345abcdef/123e4567e89b12d3a456426614174000.akd1"))
        assertFalse(isValidS3ObjectKey("askdube/012345abcdef/123e4567-e89b-12d3-a456-42661417400z.akd1"))
    }
    @Test
    fun oauthProvider_deniesRemoteOperationsWhenNetworkPolicyIsNotInjected() = runBlocking {
        val provider = OAuthCloudDriveAdapter(
            OAuthDriveConfig(
                providerId = "google_drive",
                clientId = "public-client",
                accessToken = "test-token"
            )
        )

        val result = provider.verifyConnection()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("OAuth cloud access is blocked") == true)
    }

    @Test
    fun researchQueryDeidentification_redactsSouthAfricanPii() {
        val service = LegalResearchService(fakeDraftingAndResearchDao())
        val raw = "Prescription of debt for ID 9001015009087, email client@example.co.za, tel 0821234567, case 14235/2024"
        val report = service.inspectAndDeidentifyQuery(raw)

        assertFalse(report.deidentifiedQuery.contains("9001015009087"))
        assertFalse(report.deidentifiedQuery.contains("client@example.co.za"))
        assertFalse(report.deidentifiedQuery.contains("0821234567"))
        assertFalse(report.deidentifiedQuery.contains("14235/2024"))
        assertTrue(report.deidentifiedQuery.contains("[ID_REDACTED]"))
        assertTrue(report.deidentifiedQuery.contains("[EMAIL_REDACTED]"))
        assertTrue(report.deidentifiedQuery.contains("[PHONE_REDACTED]"))
        assertTrue(report.deidentifiedQuery.contains("[CASE_NO_REDACTED]"))
        assertEquals(4, report.detectedEntities.size)
    }

    @Test
    fun researchQueryDeidentification_leavesCleanLegalQueryIntact() {
        val service = LegalResearchService(fakeDraftingAndResearchDao())
        val raw = "Prescription Act 68 of 1969 section 11(d) interruption"
        val report = service.inspectAndDeidentifyQuery(raw)

        assertEquals(raw, report.deidentifiedQuery)
        assertTrue(report.detectedEntities.isEmpty())
    }

    @Test
    fun draftQaAnalyzer_detectsUnresolvedPlaceholdersAndMissingCourt() {
        val draft = DraftEntity(
            id = "d1",
            matterId = "m1",
            title = "Founding Affidavit",
            documentType = "Founding Affidavit",
            forumOrCourt = "",
            caseNumber = "",
            bodyMarkdown = "I, [INSERT DEPONENT FULL NAME], state [STATE FACTS].",
            createdAt = 1L,
            updatedAt = 1L
        )

        val qa = DraftQaAnalyzer.analyze(draft)
        assertEquals(2, qa.placeholderCount)
        assertTrue(qa.missingForumOrCaseNumber)
        assertFalse(qa.isReadyForApproval)
        assertTrue(qa.unverifiedWarnings.size >= 3)
    }

    @Test
    fun draftQaAnalyzer_marksFinalisedDraftReadyForApproval() {
        val draft = DraftEntity(
            id = "d2",
            matterId = "m1",
            title = "Founding Affidavit",
            documentType = "Founding Affidavit",
            forumOrCourt = "High Court of South Africa, Gauteng Division, Pretoria",
            caseNumber = "1234/2026",
            bodyMarkdown = "I, Thabo Dube, depose that the capital sum of R 15 000.00 remains unpaid.",
            createdAt = 1L,
            updatedAt = 1L
        )

        val qa = DraftQaAnalyzer.analyze(draft)
        assertEquals(0, qa.placeholderCount)
        assertFalse(qa.missingForumOrCaseNumber)
        assertTrue(qa.isReadyForApproval)
    }

    @Test
    fun templateCatalogInstantiation_populatesMatterMetadata() {
        val template = LegalTemplateCatalog.templates.first { it.id == "founding_affidavit" }
        val matter = MatterEntity(
            id = "m1",
            name = "Mokoena v Acme Logistics",
            reference = "AD-2026-014",
            type = "CIVIL",
            courtOrForum = "High Court GP Pretoria",
            caseNumber = "9912/2026",
            createdAt = 1L,
            updatedAt = 1L
        )

        val text = LegalTemplateCatalog.instantiate(template, matter)
        assertTrue(text.contains("High Court GP Pretoria"))
        assertTrue(text.contains("9912/2026"))
    }

    @Test
    fun sha256AndFormattingUtilities_produceExpectedValues() {
        val hash = KeystoreCryptoManager.sha256("askdube".toByteArray(Charsets.UTF_8))
        assertEquals(64, hash.length)
        assertEquals(
            "e9b41e4619ee54f0502492e3dd272d8e0aaf1ef20540e4a2d5ffde05d86e170d",
            hash
        )
        assertEquals("512 B", DateTimeUtils.formatBytes(512))
        assertEquals("2.0 KB", DateTimeUtils.formatBytes(2048))
        val zarFormatted = DateTimeUtils.formatZar(BigDecimal("12500.50"))
        assertTrue(zarFormatted.contains("R"))
        assertTrue(zarFormatted.contains("12") && zarFormatted.contains("500"))
    }
}
