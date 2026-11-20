#!/usr/bin/env bash
# Generates the RSA key pair that the auth server signs tokens with during local development.
# The keys go to auth-server/.local/keys/, which is gitignored. Production gets its key from a secret store.
set -euo pipefail

cd "$(dirname "$0")/.."
mkdir -p .local/keys

if [[ -f .local/keys/signing-key.pem && "${1:-}" != "--force" ]]; then
  echo "Keys already exist in auth-server/.local/keys/. Use --force to replace them."
  echo "Replacing them makes every token signed with the old key invalid."
  exit 0
fi

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .local/keys/signing-key.pem
openssl rsa -in .local/keys/signing-key.pem -pubout -out .local/keys/signing-key.pub.pem
echo "Created auth-server/.local/keys/signing-key.pem and signing-key.pub.pem"
