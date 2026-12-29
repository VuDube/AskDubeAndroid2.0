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
import com.askdube.core.update.validateUpdateManifestEndpoint
import com.askdube.core.update.validateUpdateDownloadEndpoint
import java.net.URI
import com.askdube.core.ai.validateModelDownloadResponse
import com.askdube.core.ai.shouldRecheckModelDownloadNetworkPolicy
import com.askdube.core.ai.MODEL_DOWNLOAD_POLICY_RECHECK_INTERVAL_BYTES
import com.askdube.core.storage.isValidS3Endpoint
import com.askdube.core.storage.isValidS3ObjectKey
import com.askdube.core.storage.encodeS3QueryValue
import com.askdube.core.storage.readBoundedS3ListResponse
import java.io.ByteArrayInputStream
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
    fun updateManifestEndpoint_requiresExactHttpsGatewayPathAndNoQuery() {
        val valid = validateUpdateManifestEndpoint("https://updates.example.com/v1/updates/latest")
        assertEquals("updates.example.com", valid.host)
        val invalid = listOf(
            "http://updates.example.com/v1/updates/latest",
            "https://updates.example.com/other/v1/updates/latest",
            "https://updates.example.com/v1/updates/latest?redirect=https://attacker.example",
            "https://user@updates.example.com/v1/updates/latest",
            "https://updates.example.com:8443/v1/updates/latest",
            "https://updates.example.com/v1/updates/latest#fragment"
        )
        invalid.forEach { value ->
            assertTrue("Expected endpoint rejection: $value", runCatching {
                validateUpdateManifestEndpoint(value)
            }.isFailure)
        }
    }

    @Test
    fun updateDownloadEndpoint_isRestrictedToSameGatewayAndExactRoute() {
        val manifest = URI("https://updates.example.com/v1/updates/latest")
        val valid = validateUpdateDownloadEndpoint("https://updates.example.com/v1/updates/apk", manifest)
        assertEquals("/v1/updates/apk", valid.path)
        val invalid = listOf(
            "http://updates.example.com/v1/updates/apk",
            "https://other.example.com/v1/updates/apk",
            "https://updates.example.com/v1/updates/apk?url=https://attacker.example",
            "https://updates.example.com/v1/updates/other",
            "https://user@updates.example.com/v1/updates/apk",
            "https://updates.example.com:8443/v1/updates/apk",
            "https://updates.example.com/v1/updates/apk#fragment"
        )
        invalid.forEach { value ->
            assertTrue("Expected download URL rejection: $value", runCatching {
                validateUpdateDownloadEndpoint(value, manifest)
            }.isFailure)
        }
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
    fun modelDownloadResponse_acceptsFullResponseAndRestartsWhenRangeIsIgnored() {
        val plan = validateModelDownloadResponse(200, 40L, null, 100L, 100L)
        assertFalse(plan.appendToPartialFile)
        assertEquals(0L, plan.startingBytes)
        assertEquals(100L, plan.totalBytes)
    }

    @Test
    fun modelDownloadResponse_acceptsOnlyExactResumeRange() {
        val plan = validateModelDownloadResponse(206, 40L, "bytes 40-99/100", 60L, 100L)
        assertTrue(plan.appendToPartialFile)
        assertEquals(40L, plan.startingBytes)
        assertEquals(60L, plan.responseBytes)
        assertEquals(100L, plan.totalBytes)
    }

    @Test
    fun modelDownloadResponse_rejectsMismatchedOrUnsolicitedPartialRanges() {
        val invalid = listOf(
            Triple(0L, "bytes 0-99/100", 100L),
            Triple(40L, "bytes 39-99/100", 61L),
            Triple(40L, "bytes 40-98/100", 59L),
            Triple(40L, "bytes 40-99/101", 60L),
            Triple(40L, "bytes 40-99/100", 59L)
        )
        invalid.forEach { (existing, range, length) ->
            assertTrue(
                runCatching {
                    validateModelDownloadResponse(206, existing, range, length, 100L)
                }.isFailure
            )
        }
    }

    @Test
    fun modelDownloadNetworkPolicy_isRecheckedAtBoundedIntervals() {
        val interval = MODEL_DOWNLOAD_POLICY_RECHECK_INTERVAL_BYTES
        assertFalse(shouldRecheckModelDownloadNetworkPolicy(0L, 0L))
        assertFalse(shouldRecheckModelDownloadNetworkPolicy(interval - 1L, 0L))
        assertTrue(shouldRecheckModelDownloadNetworkPolicy(interval, 0L))
        assertTrue(shouldRecheckModelDownloadNetworkPolicy(interval * 2L, interval))
        assertTrue(shouldRecheckModelDownloadNetworkPolicy(0L, interval))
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
    fun s3EndpointValidation_requiresHttpsAndRejectsCredentialOrQueryInjection() {
        assertTrue(isValidS3Endpoint("https://s3.af-south-1.amazonaws.com"))
        assertTrue(isValidS3Endpoint("HTTPS://storage.example.invalid:9000/minio"))
        assertFalse(isValidS3Endpoint("http://s3.af-south-1.amazonaws.com"))
        assertFalse(isValidS3Endpoint("https:///missing-host"))
        assertFalse(isValidS3Endpoint("https://user:password@storage.example.invalid"))
        assertFalse(isValidS3Endpoint("https://storage.example.invalid?redirect=https://attacker.invalid"))
        assertFalse(isValidS3Endpoint("https://storage.example.invalid#fragment"))
    }

    @Test
    fun s3ListResponse_isBoundedBeforeParsing() {
        assertEquals("1234", readBoundedS3ListResponse(ByteArrayInputStream("1234".toByteArray()), maxBytes = 4))
        assertTrue(runCatching {
            readBoundedS3ListResponse(ByteArrayInputStream("12345".toByteArray()), maxBytes = 4)
        }.isFailure)
    }

    @Test
    fun s3ListPrefix_isEncodedAsSingleQueryComponent() {
        assertEquals("matter%2Fprivate%20files%2Bfinal%3F%26%3D", encodeS3QueryValue("matter/private files+final?&="))
        assertEquals("~user", encodeS3QueryValue("~user"))
        assertEquals("%2A", encodeS3QueryValue("*"))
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
