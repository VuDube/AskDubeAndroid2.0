# Security Incident Response & Data Compromise Playbook

1. **Suspected Device Loss / Unauthorised Physical Access:**
   - Rotate S3/R2/B2 access keys and revoke OAuth drive tokens at the respective provider consoles.
   - Re-issue WebAuthn passkeys on the replacement device and revoke stale credentials in the Cloudflare Research Gateway KV/DO registry.
2. **POPIA Section 22 Security Compromise Assessment:**
   - Review local `AuditEventEntity` records (exportable via **More > Reports & Exports**) to determine whether confidential client files left the device or whether encrypted cloud blobs (`AKD1`) were affected without key exposure.
   - Notify the Information Regulator (South Africa) and affected data subjects as soon as reasonably possible if unencrypted personal information was compromised.
3. **Suspected Signing Key Exposure:**
   - If a release signing key is ever compromised, rotate the keystore immediately via Google Play App Signing upgrade key procedures (do not reuse compromised credentials).
