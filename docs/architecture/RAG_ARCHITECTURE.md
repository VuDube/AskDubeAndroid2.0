# Retrieval Architecture

**Current status: local lexical retrieval; no neural generation.**

- Documents are extracted and chunked with matter/document identity, page/paragraph/heading metadata, OCR provenance and SHA-256.
- The Room virtual table currently uses FTS4. The controlling product brief specifies FTS5; this is an outstanding deviation.
- No validated vector embedding store or semantic reranker is present.
- Citation validation requires matching chunk/document identity, a valid 64-character stored SHA-256, a matching 12–64 character hexadecimal prefix and the complete normalised 12–500 character excerpt.
- The prompt manifest declares system prompts, policies, schemas and skills. The loader hashes the manifest but does not verify every asset checksum or enforce every declared schema.
- Skill descriptors are not proof of end-to-end execution.

The current pipeline is not a complete neural RAG system. See [RAG and forensics](RAG_AND_FORENSICS.md).
