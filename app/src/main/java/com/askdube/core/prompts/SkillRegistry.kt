package com.askdube.core.prompts

import android.content.Context
import com.askdube.core.database.CloudProviderEntity
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PromptFileRef(
    val id: String,
    val path: String,
    val version: String
)

@Serializable
data class SkillDescriptor(
    val skillId: String,
    val slug: String = "",
    val name: String,
    val purpose: String,
    val version: String,
    val status: String = "Active",
    val executionEngine: String = "Deterministic",
    val requiredInputs: String,
    val expectedOutput: String,
    val schemaId: String = "",
    val safetyRequirements: String = "",
    val sourceRequirements: String = "",
    val failureBehavior: String = "",
    val changeHistory: List<String> = emptyList()
)

@Serializable
data class PromptPackManifest(
    val packId: String,
    val version: String,
    val jurisdiction: String,
    val updatedAtUtc: String = "",
    val systemPrompts: List<PromptFileRef> = emptyList(),
    val policies: List<PromptFileRef> = emptyList(),
    val schemas: List<PromptFileRef> = emptyList(),
    val skills: List<SkillDescriptor> = emptyList()
)

data class LoadedPromptPack(
    val manifest: PromptPackManifest,
    val manifestSha256: String,
    val systemPromptText: String,
    val loadedFromAssets: Boolean
)

object SkillRegistry {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedPack: LoadedPromptPack? = null

    @Volatile
    private var loadFailure: String? = null

    fun loadFromAssets(context: Context): LoadedPromptPack {
        cachedPack?.let { return it }
        return synchronized(this) {
            cachedPack?.let { return it }
            try {
                val integrity = readIntegrityManifest(context)
                val manifestBytes = readVerifiedAsset(context, integrity, "manifest.json")
                val manifestRaw = manifestBytes.toString(Charsets.UTF_8)
                val manifest = json.decodeFromString<PromptPackManifest>(manifestRaw)

                require(manifest.packId == "askdube-za-legal-core") {
                    "Unexpected prompt pack identity."
                }
                require(manifest.jurisdiction == "Republic of South Africa") {
                    "The prompt pack jurisdiction does not match AskDube's configured jurisdiction."
                }
                require(manifest.version.isNotBlank()) { "The prompt pack version is missing." }
                require(manifest.systemPrompts.isNotEmpty() && manifest.policies.isNotEmpty()) {
                    "Required system prompts or policies are missing."
                }
                require(manifest.schemas.isNotEmpty() && manifest.skills.isNotEmpty()) {
                    "Required schemas or skill descriptors are missing."
                }
                require(manifest.skills.map { it.skillId }.distinct().size == manifest.skills.size) {
                    "Duplicate skill identifiers were found."
                }

                val refs = manifest.systemPrompts + manifest.policies + manifest.schemas
                require(refs.all { it.id.isNotBlank() && it.path.isNotBlank() && it.version.isNotBlank() }) {
                    "A prompt asset reference is incomplete."
                }
                require(refs.map { it.path }.distinct().size == refs.size) {
                    "Duplicate prompt asset paths were found."
                }

                val verifiedText = refs.associate { ref ->
                    val bytes = readVerifiedAsset(context, integrity, ref.path)
                    ref.path to bytes.toString(Charsets.UTF_8)
                }

                manifest.schemas.forEach { ref ->
                    json.parseToJsonElement(verifiedText.getValue(ref.path))
                }
                val schemaIds = manifest.schemas.map { it.id }.toSet()
                require(manifest.skills.all { it.schemaId.isNotBlank() && it.schemaId in schemaIds }) {
                    "A skill references a missing or unversioned output schema."
                }

                val systemPromptText = (manifest.systemPrompts + manifest.policies)
                    .joinToString(separator = "\n\n") { ref -> verifiedText.getValue(ref.path) }
                    .trim()
                require(systemPromptText.isNotBlank()) { "The verified system prompt is empty." }

                val loaded = LoadedPromptPack(
                    manifest = manifest.copy(skills = manifest.skills.map(::markExecutionUnverified)),
                    manifestSha256 = KeystoreCryptoManager.sha256(manifestBytes),
                    systemPromptText = systemPromptText,
                    loadedFromAssets = true
                )
                cachedPack = loaded
                loadFailure = null
                loaded
            } catch (failure: Exception) {
                loadFailure = "Prompt pack unavailable — integrity verification failed"
                throw IllegalStateException(
                    "AskDube's required prompt pack failed integrity verification. No fallback prompt or skill registry will be used.",
                    failure
                )
            }
        }
    }

    private fun readIntegrityManifest(context: Context): Map<String, String> {
        val raw = context.assets.open("prompts/asset-integrity.sha256")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val hashes = linkedMapOf<String, String>()
        raw.lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val separator = line.indexOf("  ")
                require(separator == 64) { "Malformed prompt integrity manifest entry." }
                val hash = line.substring(0, separator)
                val path = line.substring(separator + 2)
                require(hash.matches(Regex("(?i)^[a-f0-9]{64}$"))) {
                    "Malformed prompt asset SHA-256."
                }
                validateAssetPath(path)
                require(hashes.put(path, hash.lowercase()) == null) {
                    "Duplicate prompt integrity manifest path."
                }
            }
        require(hashes.isNotEmpty() && "manifest.json" in hashes) {
            "Prompt integrity manifest is empty or does not cover manifest.json."
        }
        return hashes
    }

    private fun readVerifiedAsset(
        context: Context,
        integrity: Map<String, String>,
        relativePath: String
    ): ByteArray {
        validateAssetPath(relativePath)
        val expectedHash = integrity[relativePath]
            ?: error("Prompt asset is not covered by the integrity manifest: $relativePath")
        val bytes = context.assets.open("prompts/$relativePath").use { it.readBytes() }
        val actualHash = KeystoreCryptoManager.sha256(bytes)
        check(actualHash.equals(expectedHash, ignoreCase = true)) {
            "Prompt asset SHA-256 mismatch: $relativePath"
        }
        return bytes
    }

    private fun validateAssetPath(path: String) {
        require(
            path.isNotBlank() &&
                !path.startsWith("/") &&
                !path.contains("..") &&
                !path.contains('\\\\')
        ) { "Invalid prompt asset path." }
    }

    fun parseManifestJson(rawJson: String): PromptPackManifest = json.decodeFromString(rawJson)

    val skills: List<SkillDescriptor>
        get() = cachedPack?.manifest?.skills.orEmpty()

    private fun markExecutionUnverified(skill: SkillDescriptor): SkillDescriptor =
        skill.copy(status = "Declared — execution not independently verified")

    fun currentPackVersion(): String = cachedPack?.manifest?.version ?: "unavailable"

    fun currentPackHash(): String = cachedPack?.manifestSha256 ?: "unavailable"

    fun currentPackSummary(): String = cachedPack?.let {
        "Pack ${it.manifest.version} • SHA ${it.manifestSha256.take(10)}"
    } ?: loadFailure ?: "Prompt pack not loaded"

    val defaultCloudProviders: List<CloudProviderEntity> = listOf(
        CloudProviderEntity(
            providerId = "google_drive",
            displayName = "Google Drive",
            category = "Cloud Drive (OAuth 2.0 PKCE)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Google Cloud OAuth 2.0 client ID configuration and Drive API v3 consent before live sync."
        ),
        CloudProviderEntity(
            providerId = "onedrive",
            displayName = "Microsoft OneDrive",
            category = "Cloud Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Azure App Registration (Entra ID) and Graph Files.ReadWrite scope."
        ),
        CloudProviderEntity(
            providerId = "sharepoint",
            displayName = "SharePoint Document Libraries",
            category = "Enterprise Drive (Microsoft Graph)",
            connectionStatus = "Not configured",
            limitationNote = "Requires organisational Microsoft Graph Sites.ReadWrite.All / tenant consent."
        ),
        CloudProviderEntity(
            providerId = "dropbox",
            displayName = "Dropbox",
            category = "Cloud Drive (OAuth PKCE)",
            connectionStatus = "Not configured",
            limitationNote = "Requires Dropbox App Key (public PKCE client, no embedded secret)."
        ),
        CloudProviderEntity(
            providerId = "amazon_s3",
            displayName = "Amazon S3",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure bucket, region, and short-lived credentials; client-side AES-256-GCM encryption applied prior to upload."
        ),
        CloudProviderEntity(
            providerId = "cloudflare_r2",
            displayName = "Cloudflare R2",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure R2 HTTPS endpoint, auto/region, bucket, and scoped R2 API token."
        ),
        CloudProviderEntity(
            providerId = "backblaze_b2",
            displayName = "Backblaze B2",
            category = "S3-Compatible Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure B2 S3-compatible endpoint, region, bucket, and application key."
        ),
        CloudProviderEntity(
            providerId = "minio_custom",
            displayName = "MinIO / Custom S3",
            category = "Self-Hosted S3 Object Storage",
            connectionStatus = "Not configured",
            limitationNote = "Configure self-hosted HTTPS endpoint, region, bucket, and access credentials."
        )
    )
}
