# Incident Response

Development-stage procedure only; no SOC, pager, incident alerting or automated revocation integration is verified.

## Suspected credential/repository exposure
1. Restrict repository access after confirming the owner's intended visibility.
2. Revoke affected GitHub PATs, Cloudflare tokens, provider API keys and OAuth refresh tokens at their issuing services.
3. Preserve commit SHAs, workflow run IDs, audit logs and timestamps. Removing a secret from the current tree does not remove it from Git history.
4. Scan all branches and history, rotate affected credentials, rebuild from reviewed code and verify release signing identity.
5. Do not casually replace the Android app signing key; that can break update compatibility.

## Suspected client-data exposure
Disable remote research/cloud routes, preserve device/log evidence, identify affected matters and recipients, and follow the practice's Information Officer, client-notification, regulator and professional-confidentiality procedures.

## Vault/key failure
Do not clear app data, uninstall or reset Android Keystore. Preserve database/vault files and the original device. Portable recovery is not implemented; Keystore-key loss may be unrecoverable.

A named incident owner, contact tree, notification matrix and recovery drill must be approved before production.
