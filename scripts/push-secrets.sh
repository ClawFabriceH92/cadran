#!/usr/bin/env bash
# Pousse les 4 secrets du keystore Cadran vers le dépôt GitHub (repo public requis).
set -euo pipefail
REPO="${1:-ClawFabriceH92/cadran}"
KS=/root/.secrets/keystores-android/cadran-release.keystore
ENVF=/root/.secrets/keystores-android/cadran-keystore.env
# shellcheck disable=SC1090
set -a; . "$ENVF"; set +a
gh secret set CADRAN_KEYSTORE_B64 --repo "$REPO" --body "$(base64 -w0 "$KS")"
gh secret set CADRAN_KEYSTORE_PASSWORD --repo "$REPO" --body "${CADRAN_KEYSTORE_PASSWORD:?}"
gh secret set CADRAN_KEY_PASSWORD --repo "$REPO" --body "${CADRAN_KEY_PASSWORD:-$CADRAN_KEYSTORE_PASSWORD}"
gh secret set CADRAN_KEY_ALIAS --repo "$REPO" --body "${CADRAN_KEY_ALIAS:-cadran}"
echo "Secrets poussés vers $REPO"
