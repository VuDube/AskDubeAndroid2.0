package com.askdube

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.forensics.ForensicAuditEngine
import com.askdube.core.rag.CitationValidator
import com.askdube.core.rag.VerifiedCitation
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.storage.S3CompatibleStorageProvider
import com.askdube.core.storage.S3ProviderConfig
import com.askdube.core.storage.LocalEncryptedVaultStorageProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.SecureRandom
import java.util.Date
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(application = RobolectricTestApplication::class, sdk = [35])
class ForensicsAndCryptoTest {

    private lateinit var context: Context
    private lateinit var db: AskDubeDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AskDubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun forensicAuditEngine_runsAll9StagesAndDetectsContradictionsAdmissionsAndZar() = runBlocking {
        val now = 1_700_000_000_000L
        db.matterDao().upsertMatter(
            MatterEntity(id = "m1", name = "Acme v Sithole", reference = "MAT-9", type = "CIVIL", createdAt = now, updatedAt = now)
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "d1", matterId = "m1", title = "Demand", fileName = "demand.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 300, sha256Hash = "1111aaaa",
                createdAt = now, updatedAt = now
            )
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "d2", matterId = "m1", title = "Response", fileName = "response.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 300, sha256Hash = "2222bbbb",
                createdAt = now, updatedAt = now
            )
        )
        db.documentDao().insertChunks(
            listOf(
                DocumentChunkEntity(
                    chunkId = "c1", documentId = "d1", documentTitle = "demand.txt", matterId = "m1",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 2, headingPath = "Sec 1",
                    content = "On 2024-03-15 the Defendant must pay R 50000.00 under Prescription Act 68 of 1969.",
                    sha256Hash = "1111aaaa", ocrDerived = false, createdAt = now
                ),
                DocumentChunkEntity(
                    chunkId = "c2", documentId = "d2", documentTitle = "response.txt", matterId = "m1",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 2, headingPath = "Sec 1",
                    content = "WITHOUT PREJUDICE: On 2024-04-20 Respondent admits R 25000.00 paid while denying balance in Smith v Jones [2021] ZASCA 42.",
                    sha256Hash = "2222bbbb", ocrDerived = false, createdAt = now
                )
            )
        )

        val engine = ForensicAuditEngine(db.documentDao(), db.matterDao(), db.forensicDao(), db.draftingAndResearchDao())
        val summary = engine.runDeterministicAudit(
            matterId = "m1",
            auditName = "Unit Audit",
            selectedDocumentIds = setOf("d1", "d2"),
            includeChronology = true,
            includeFinancials = true,
            includeObligations = true,
            includeContradictions = true
        )

        assertEquals(2, summary.documentsScanned)
        assertEquals(9, summary.workflowStepsRecorded)
        assertTrue(summary.chronologyEventsAdded >= 2)
        assertTrue(summary.financialEntriesAdded >= 2)
        assertTrue(summary.obligationsAdded >= 1)
        assertTrue(summary.admissionsAdded >= 1)
        assertTrue(summary.authoritiesAdded >= 2)
        assertTrue(summary.contradictionsFlagged >= 1)

        val steps = db.draftingAndResearchDao().observeWorkflowSteps(summary.workflowRunId).first()
        assertEquals(9, steps.size)

        val admissions = db.forensicDao().observeAdmissionsDenials("m1").first()
        assertTrue(admissions.any { it.withoutPrejudiceFlag })
    }

    @Test
    fun forensicAuditEngine_rejectsCrossMatterDocumentBeforeWritingWorkflow() = runBlocking {
        val now = 1_700_000_000_000L
        db.matterDao().upsertMatter(
            MatterEntity(id = "m1", name = "Matter One", reference = "M1", type = "CIVIL", createdAt = now, updatedAt = now)
        )
        db.matterDao().upsertMatter(
            MatterEntity(id = "m2", name = "Matter Two", reference = "M2", type = "CIVIL", createdAt = now, updatedAt = now)
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "private-d2", matterId = "m2", title = "Other Matter",
                fileName = "other-matter.txt", mimeType = "text/plain", extension = "txt",
                sizeBytes = 20, sha256Hash = "a".repeat(64), createdAt = now, updatedAt = now
            )
        )

        val engine = ForensicAuditEngine(db.documentDao(), db.matterDao(), db.forensicDao(), db.draftingAndResearchDao())
        val result = runCatching {
            engine.runDeterministicAudit(
                matterId = "m1",
                auditName = "Isolation Test",
                selectedDocumentIds = setOf("private-d2"),
                includeChronology = true,
                includeFinancials = true,
                includeObligations = true,
                includeContradictions = true
            )
        }

        assertTrue(result.isFailure)
        assertTrue(db.draftingAndResearchDao().getWorkflowRunsForMatter("m1").isEmpty())
        assertTrue(db.forensicDao().observeEvidence("m1").first().isEmpty())
    }

    @Test
    fun forensicAuditEngine_repeatedIdenticalRunIsIdempotent() = runBlocking {
        val now = 1_700_000_000_000L
        db.matterDao().upsertMatter(
            MatterEntity(id = "m1", name = "Idempotent Matter", reference = "M1", type = "CIVIL", createdAt = now, updatedAt = now)
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "d1", matterId = "m1", title = "Evidence", fileName = "evidence.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 100,
                sha256Hash = "a".repeat(64), createdAt = now, updatedAt = now
            )
        )
        db.documentDao().insertChunks(
            listOf(DocumentChunkEntity(
                chunkId = "c1", documentId = "d1", documentTitle = "evidence.txt", matterId = "m1",
                chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 1, headingPath = "Body",
                content = "On 2024-03-15 the Respondent must pay R 500.00 under Prescription Act 68 of 1969.",
                sha256Hash = "b".repeat(64), ocrDerived = false, createdAt = now
            ))
        )
        val engine = ForensicAuditEngine(db.documentDao(), db.matterDao(), db.forensicDao(), db.draftingAndResearchDao())
        suspend fun runAudit() = engine.runDeterministicAudit(
            matterId = "m1", auditName = "Repeatable Audit", selectedDocumentIds = setOf("d1"),
            includeChronology = true, includeFinancials = true, includeObligations = true, includeContradictions = true
        )

        val first = runAudit()
        val chronologyCount = db.forensicDao().observeChronology("m1").first().size
        val evidenceCount = db.forensicDao().observeEvidence("m1").first().size
        val second = runAudit()

        assertEquals(first.workflowRunId, second.workflowRunId)
        assertEquals(chronologyCount, db.forensicDao().observeChronology("m1").first().size)
        assertEquals(evidenceCount, db.forensicDao().observeEvidence("m1").first().size)
        assertEquals(1, db.draftingAndResearchDao().getWorkflowRunsForMatter("m1").size)
    }
    @Test
    fun forensicAuditEngine_invalidCalendarDatesAreNeverReplacedWithCurrentDate() {
        val engine = ForensicAuditEngine(db.documentDao(), db.matterDao(), db.forensicDao(), db.draftingAndResearchDao())
        assertTrue(engine.extractDateSignal("The event occurred on 2024-02-31.") == null)
        assertTrue(engine.extractDateSignal("The event occurred on 31 February 2024.") == null)
        assertTrue(engine.extractDateSignal("The event occurred on 2024-02-29.") != null)
        assertTrue(engine.extractDateSignal("The event occurred on 29 February 2024.") != null)
    }

    @Test
    fun legalAuthoritySourceLocator_neverInventsPageZeroOrBlockZero() {
        val unknownPage = DocumentChunkEntity(
            chunkId = "unknown-page",
            documentId = "source-document",
            documentTitle = "affidavit.pdf",
            matterId = "matter-1",
            chunkIndex = 0,
            pageNumber = 0,
            paragraphStart = 0,
            paragraphEnd = 0,
            headingPath = "",
            content = "Prescription Act 68 of 1969",
            sha256Hash = "a".repeat(64),
            ocrDerived = false,
            createdAt = 1L
        )
        assertEquals(
            "Referenced in affidavit.pdf (page locator unavailable; extracted block locator unavailable)",
            com.askdube.core.forensics.legalAuthoritySourceLocator(unknownPage)
        )

        val knownPage = unknownPage.copy(pageNumber = 3, paragraphStart = 4, paragraphEnd = 6)
        assertEquals(
            "Referenced in affidavit.pdf (p.3; extracted blocks 4-6)",
            com.askdube.core.forensics.legalAuthoritySourceLocator(knownPage)
        )
    }

    @Test
    fun citationValidator_rejectsBlankExcerptAndWeakHashPrefix() = runBlocking {
        val hash = "a".repeat(64)
        val chunk = DocumentChunkEntity(
            chunkId = "citation-chunk",
            documentId = "citation-document",
            documentTitle = "Verified source",
            matterId = "citation-matter",
            chunkIndex = 0,
            pageNumber = 1,
            paragraphStart = 1,
            paragraphEnd = 1,
            headingPath = "Section 1",
            content = "The respondent must pay the outstanding amount by the agreed due date.",
            sha256Hash = hash,
            ocrDerived = false,
            createdAt = 1L
        )
        db.documentDao().insertChunks(listOf(chunk))

        val candidates = listOf(
            VerifiedCitation(
                chunkId = chunk.chunkId,
                documentId = chunk.documentId,
                documentTitle = chunk.documentTitle,
                pageNumber = 1,
                paragraphRange = "extracted block 1",
                quoteExcerpt = "",
                sha256Prefix = hash.take(12),
                ocrDerived = false,
                verifiedInLocalStore = false
            ),
            VerifiedCitation(
                chunkId = chunk.chunkId,
                documentId = chunk.documentId,
                documentTitle = chunk.documentTitle,
                pageNumber = 1,
                paragraphRange = "extracted block 1",
                quoteExcerpt = "The respondent must pay the outstanding amount by the agreed due date.",
                sha256Prefix = "",
                ocrDerived = false,
                verifiedInLocalStore = false
            ),
            VerifiedCitation(
                chunkId = chunk.chunkId,
                documentId = chunk.documentId,
                documentTitle = chunk.documentTitle,
                pageNumber = 1,
                paragraphRange = "extracted block 1",
                quoteExcerpt = "The respondent must pay the outstanding amount by the agreed due date.",
                sha256Prefix = hash.take(12),
                ocrDerived = false,
                verifiedInLocalStore = false
            )
        )

        val validated = CitationValidator.validateAgainstStore(candidates, db.documentDao())
        assertFalse(validated[0].verifiedInLocalStore)
        assertFalse(validated[1].verifiedInLocalStore)
        assertTrue(validated[2].verifiedInLocalStore)
    }

    @Test
    fun envelopeEncryption_roundTripsAndRejectsTampering() {
        val rawKek = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val kek = SecretKeySpec(rawKek, "AES")
        val secret = "Confidential South African Affidavit Text".toByteArray(Charsets.UTF_8)

        val encrypted = KeystoreCryptoManager.encryptEnvelope(secret, kek).getOrThrow()
        assertEquals('A'.code.toByte(), encrypted[0])
        assertEquals('K'.code.toByte(), encrypted[1])
        assertEquals('D'.code.toByte(), encrypted[2])
        assertEquals('1'.code.toByte(), encrypted[3])

        val decrypted = KeystoreCryptoManager.decryptEnvelope(encrypted, kek).getOrThrow()
        assertTrue(secret.contentEquals(decrypted))

        val tampered = encrypted.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
        assertTrue(KeystoreCryptoManager.decryptEnvelope(tampered, kek).isFailure)

        // Reject malformed framing before reading attacker-controlled lengths.
        assertTrue(KeystoreCryptoManager.decryptEnvelope(encrypted.copyOf(20), kek).isFailure)

        val invalidWrapIvLength = encrypted.copyOf().also { it[4] = 11 }
        assertTrue(KeystoreCryptoManager.decryptEnvelope(invalidWrapIvLength, kek).isFailure)

        val invalidWrappedDekLength = encrypted.copyOf().also {
            it[17] = 0
            it[18] = 47
        }
        assertTrue(KeystoreCryptoManager.decryptEnvelope(invalidWrappedDekLength, kek).isFailure)

        val invalidDataIvLength = encrypted.copyOf().also { it[67] = 11 }
        assertTrue(KeystoreCryptoManager.decryptEnvelope(invalidDataIvLength, kek).isFailure)
    }

    @Test
    fun localVaultRejectsPathTraversalForReadAndDelete() {
        runBlocking {
            val outsideVaultFile = File(context.filesDir, "outside-vault-test.txt")
            outsideVaultFile.writeText("confidential sentinel")

            try {
                val provider = LocalEncryptedVaultStorageProvider(context)
                val traversalKey = "../outside-vault-test.txt"

                assertTrue(provider.downloadAndDecryptObject(traversalKey).isFailure)
                assertTrue(provider.deleteRemoteObject(traversalKey).isFailure)
                assertTrue(outsideVaultFile.exists())
                assertEquals("confidential sentinel", outsideVaultFile.readText())
            } finally {
                outsideVaultFile.delete()
            }
        }
    }

    @Test
    fun s3Signer_producesValidAwsV4HeadersAndOpaqueObjectKey() {
        val provider = S3CompatibleStorageProvider(
            S3ProviderConfig(
                providerId = "amazon_s3",
                endpoint = "https://s3.af-south-1.amazonaws.com",
                region = "af-south-1",
                bucket = "askdube-vault",
                accessKeyId = "TESTACCESSKEY00000000",
                secretAccessKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY"
            )
        )
        val opaqueKey = provider.buildOpaqueObjectKey("Sensitive Client Name Pty Ltd")
        assertFalse(opaqueKey.contains("Sensitive"))
        assertTrue(opaqueKey.endsWith(".akd1"))

        val headers = provider.signAwsV4(
            method = "GET",
            fullUrl = "https://s3.af-south-1.amazonaws.com/askdube-vault?list-type=2",
            payloadHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            dateOverride = Date(1_700_000_000_000L)
        )
        val auth = headers["Authorization"].orEmpty()
        assertTrue(auth.startsWith("AWS4-HMAC-SHA256 Credential=TESTACCESSKEY00000000/"))
        assertTrue(auth.contains("/af-south-1/s3/aws4_request"))
        assertTrue(headers.containsKey("x-amz-date"))
        assertTrue(headers.containsKey("x-amz-content-sha256"))
    }
}
