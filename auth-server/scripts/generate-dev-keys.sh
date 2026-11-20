#!/usr/bin/env bash
# Generates an RSA key pair that the auth server signs tokens with during local development.
#
#   scripts/generate-dev-keys.sh [key-id] [--force]
#
# The key id defaults to dev-1. The keys go to auth-server/.local/keys/<key-id>.pem and <key-id>.pub.pem, which are
# gitignored. Production gets its keys from a secret store. To rotate, see "Rotating the signing key" in the README.
set -euo pipefail

key_id=dev-1
force=false
for arg in "$@"; do
  case "$arg" in
    --force) force=true ;;
    -*) echo "Unknown option: $arg" >&2; exit 1 ;;
    *) key_id=$arg ;;
  esac
done

if [[ ! "$key_id" =~ ^[A-Za-z0-9._-]+$ ]]; then
  echo "A key id may only contain letters, digits, dots, dashes and underscores." >&2
  exit 1
fi

cd "$(dirname "$0")/.."
mkdir -p .local/keys
private_key=".local/keys/$key_id.pem"
public_key=".local/keys/$key_id.pub.pem"

if [[ -f "$private_key" && "$force" != true ]]; then
  echo "Key $key_id already exists in auth-server/.local/keys/. Use --force to replace it."
  echo "Replacing it makes every token signed with the old key invalid. Restart the api too, because it caches"
  echo "keys by id and won't fetch a new key that has an id it already knows."
  exit 0
fi

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$private_key"
openssl rsa -in "$private_key" -pubout -out "$public_key"
echo "Created auth-server/$private_key and $public_key"
