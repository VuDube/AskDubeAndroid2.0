#!/usr/bin/env bash
set -euo pipefail

# AskDube Automated Release Keystore Generator
# Generates a single persistent PKCS12 4096-bit RSA release keystore for
# applicationId com.aistudio.askdube.legalza and registers/prints GitHub Actions Secrets
# WITHOUT ever committing private keys or passwords into git.

OUT_DIR="${1:-./signing-artifacts}"
KEYSTORE_FILE="${OUT_DIR}/askdube-release.p12"
KEY_ALIAS="${RELEASE_KEY_ALIAS:-askdube-release}"
VALIDITY_DAYS="${VALIDITY_DAYS:-9125}" # 25 years

mkdir -p "${OUT_DIR}"
chmod 700 "${OUT_DIR}"

if [[ -f "${KEYSTORE_FILE}" ]]; then
  echo "ERROR: ${KEYSTORE_FILE} already exists. Refusing to overwrite an existing signing key!"
  echo "Reusing the exact same keystore preserves Android update compatibility for com.aistudio.askdube.legalza."
  exit 1
fi

KEYSTORE_PASS="${RELEASE_KEYSTORE_PASSWORD:-$(openssl rand -hex 32)}"
KEY_PASS="${RELEASE_KEY_PASSWORD:-${KEYSTORE_PASS}}"
if [[ "${KEY_PASS}" != "${KEYSTORE_PASS}" ]]; then
  echo "ERROR: PKCS12 signing keys use the keystore password for the private-key entry; set RELEASE_KEY_PASSWORD equal to RELEASE_KEYSTORE_PASSWORD."
  exit 1
fi

keytool -genkeypair \
  -v \
  -storetype PKCS12 \
  -keystore "${KEYSTORE_FILE}" \
  -storepass "${KEYSTORE_PASS}" \
  -alias "${KEY_ALIAS}" \
  -keypass "${KEY_PASS}" \
  -keyalg RSA \
  -keysize 4096 \
  -sigalg SHA256withRSA \
  -validity "${VALIDITY_DAYS}" \
  -dname "CN=AskDube Legal Workspace, OU=Engineering, O=AskDube, L=Johannesburg, ST=Gauteng, C=ZA"

B64_FILE="${OUT_DIR}/askdube-release.p12.base64"
base64 -w 0 "${KEYSTORE_FILE}" > "${B64_FILE}"

FINGERPRINT_SHA256=$(keytool -list -v -keystore "${KEYSTORE_FILE}" -storepass "${KEYSTORE_PASS}" -alias "${KEY_ALIAS}" \
  | awk '/SHA256:/{print $2; exit}')

echo "=================================================================="
echo "AskDube Release Keystore Generated Successfully"
echo "Application ID:       com.aistudio.askdube.legalza"
echo "Keystore Path:        ${KEYSTORE_FILE}"
echo "Key Alias:            ${KEY_ALIAS}"
echo "SHA-256 Fingerprint:  ${FINGERPRINT_SHA256}"
echo "=================================================================="
echo "IMPORTANT: NEVER commit ${KEYSTORE_FILE} or passwords into Git."
echo "Upload the secrets to GitHub Actions using GitHub CLI:"
echo "  gh secret set RELEASE_KEYSTORE_BASE64 < \"${B64_FILE}\""
echo "  gh secret set RELEASE_KEYSTORE_PASSWORD --body \"<REDACTED_SEE_ENV>\""
echo "  gh secret set RELEASE_KEY_ALIAS --body \"${KEY_ALIAS}\""
echo "  gh secret set RELEASE_KEY_PASSWORD --body \"<REDACTED_SEE_ENV>\""

if command -v gh >/dev/null 2>&1 && [[ "${AUTO_UPLOAD_GH_SECRETS:-false}" == "true" ]]; then
  echo "Uploading signing secrets to GitHub Repository Secrets via gh CLI..."
  gh secret set RELEASE_KEYSTORE_BASE64 < "${B64_FILE}"
  printf '%s' "${KEYSTORE_PASS}" | gh secret set RELEASE_KEYSTORE_PASSWORD
  printf '%s' "${KEY_ALIAS}" | gh secret set RELEASE_KEY_ALIAS
  printf '%s' "${KEY_PASS}" | gh secret set RELEASE_KEY_PASSWORD
  echo "GitHub Secrets registered successfully."
else
  cat > "${OUT_DIR}/secrets-summary.txt" <<EOF
RELEASE_KEY_ALIAS=${KEY_ALIAS}
RELEASE_KEYSTORE_PASSWORD=${KEYSTORE_PASS}
RELEASE_KEY_PASSWORD=${KEY_PASS}
SHA256_CERT_FINGERPRINT=${FINGERPRINT_SHA256}
EOF
  chmod 600 "${OUT_DIR}/secrets-summary.txt"
  echo "Saved one-time credentials locally in ${OUT_DIR}/secrets-summary.txt (gitignored). Store in password manager & delete after setting GitHub Secrets."
fi
