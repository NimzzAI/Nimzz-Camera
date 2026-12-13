#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

MODE="local"
PUSH_SECRETS="yes"
for arg in "$@"; do
  case "$arg" in
    --ci) MODE="ci"; PUSH_SECRETS="no" ;;
    --no-gh) PUSH_SECRETS="no" ;;
    -h|--help)
      echo "Usage: bash scripts/setup-keys.sh [--no-gh] [--ci]"
      echo "  (default)  generate keys/ and upload GitHub secrets with gh when it is logged in"
      echo "  --no-gh    only generate files, never touch GitHub"
      echo "  --ci       used by the release workflow"
      exit 0
      ;;
    *) echo "Unknown option: $arg" >&2; exit 1 ;;
  esac
done

if ! command -v keytool >/dev/null 2>&1; then
  echo "keytool not found. Install a JDK (17 or newer) and run this script again." >&2
  exit 1
fi

random_secret() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 64 | tr -dc 'A-Za-z0-9' | head -c 28
  else
    LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 28
  fi
}

b64_file() {
  base64 < "$1" | tr -d '\n'
}

generate_release_key() {
  local dir="$1"
  mkdir -p "$dir"
  local store_pass
  store_pass="$(random_secret)"
  rm -f "$dir/my-upload-key.jks"
  keytool -genkeypair \
    -storetype PKCS12 \
    -keystore "$dir/my-upload-key.jks" \
    -alias upload \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$store_pass" -keypass "$store_pass" \
    -dname "CN=Nimzz, OU=Nimzz Camera, O=Nimzz, C=ID" >/dev/null 2>&1
  {
    echo "STORE_PASSWORD=$store_pass"
    echo "KEY_PASSWORD=$store_pass"
    echo "KEY_ALIAS=upload"
  } > "$dir/keystore.env"
  chmod 600 "$dir/keystore.env" "$dir/my-upload-key.jks" 2>/dev/null || true
}

if [ "$MODE" = "ci" ]; then
  if [ -n "${RELEASE_KEYSTORE_BASE64:-}" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
    echo "$RELEASE_KEYSTORE_BASE64" | base64 -d > "$ROOT/my-upload-key.jks"
    SOURCE="repository secrets"
    KS_STORE_PASSWORD="$STORE_PASSWORD"
    KS_KEY_PASSWORD="$KEY_PASSWORD"
  else
    AUTO_DIR="$ROOT/.autokeys"
    if [ ! -f "$AUTO_DIR/my-upload-key.jks" ] || [ ! -f "$AUTO_DIR/keystore.env" ]; then
      generate_release_key "$AUTO_DIR"
      SOURCE="newly generated key"
    else
      SOURCE="cached generated key"
    fi
    cp "$AUTO_DIR/my-upload-key.jks" "$ROOT/my-upload-key.jks"
    KS_STORE_PASSWORD="$(grep '^STORE_PASSWORD=' "$AUTO_DIR/keystore.env" | cut -d= -f2-)"
    KS_KEY_PASSWORD="$(grep '^KEY_PASSWORD=' "$AUTO_DIR/keystore.env" | cut -d= -f2-)"
    echo "::warning::No release secrets found. Signing with an automatically generated key (${SOURCE}). Run scripts/setup-keys.sh once to create a permanent key."
  fi
  if [ -n "${GITHUB_ENV:-}" ]; then
    echo "::add-mask::$KS_STORE_PASSWORD"
    echo "::add-mask::$KS_KEY_PASSWORD"
    {
      echo "KEYSTORE_PATH=$ROOT/my-upload-key.jks"
      echo "STORE_PASSWORD=$KS_STORE_PASSWORD"
      echo "KEY_PASSWORD=$KS_KEY_PASSWORD"
      echo "SIGNING_SOURCE=$SOURCE"
    } >> "$GITHUB_ENV"
  fi
  echo "Signing key ready from: $SOURCE"
  exit 0
fi

KEYS_DIR="$ROOT/keys"
if [ -f "$KEYS_DIR/my-upload-key.jks" ] && [ -f "$KEYS_DIR/keystore.env" ]; then
  echo "Existing release key found in keys/, reusing it."
else
  echo "Generating release key (alias: upload)..."
  generate_release_key "$KEYS_DIR"
fi

STORE_PASSWORD_VALUE="$(grep '^STORE_PASSWORD=' "$KEYS_DIR/keystore.env" | cut -d= -f2-)"
KEY_PASSWORD_VALUE="$(grep '^KEY_PASSWORD=' "$KEYS_DIR/keystore.env" | cut -d= -f2-)"
KEYSTORE_B64="$(b64_file "$KEYS_DIR/my-upload-key.jks")"
printf '%s' "$KEYSTORE_B64" > "$KEYS_DIR/my-upload-key.jks.base64"

cat > "$KEYS_DIR/github-secrets.txt" <<SECRETS
Paste these into GitHub: Settings > Secrets and variables > Actions > New repository secret

RELEASE_KEYSTORE_BASE64 = (full content of keys/my-upload-key.jks.base64)
STORE_PASSWORD          = $STORE_PASSWORD_VALUE
KEY_PASSWORD            = $KEY_PASSWORD_VALUE
SECRETS
chmod 600 "$KEYS_DIR/github-secrets.txt" "$KEYS_DIR/my-upload-key.jks.base64" 2>/dev/null || true

if [ ! -f "$ROOT/debug.keystore" ]; then
  echo "Generating debug keystore..."
  keytool -genkeypair \
    -storetype PKCS12 \
    -keystore "$ROOT/debug.keystore" \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

pushed="no"
if [ "$PUSH_SECRETS" = "yes" ] && command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  if gh repo view >/dev/null 2>&1; then
    echo "Uploading secrets to $(gh repo view --json nameWithOwner -q .nameWithOwner) ..."
    printf '%s' "$KEYSTORE_B64" | gh secret set RELEASE_KEYSTORE_BASE64
    printf '%s' "$STORE_PASSWORD_VALUE" | gh secret set STORE_PASSWORD
    printf '%s' "$KEY_PASSWORD_VALUE" | gh secret set KEY_PASSWORD
    pushed="yes"
  fi
fi

echo
echo "Done."
echo "  keys/my-upload-key.jks        release keystore (alias: upload)"
echo "  keys/keystore.env             STORE_PASSWORD / KEY_PASSWORD for local builds"
echo "  keys/my-upload-key.jks.base64 value for RELEASE_KEYSTORE_BASE64"
echo "  keys/github-secrets.txt       all three secret values in one place"
echo "  debug.keystore                debug signing key"
echo
if [ "$pushed" = "yes" ]; then
  echo "GitHub secrets were uploaded automatically. Push a tag like v1.0.0 to build a signed release."
else
  echo "GitHub CLI is not logged in, so nothing was uploaded. Copy the three values from keys/github-secrets.txt into your repository secrets."
fi
echo
echo "Back up the keys/ folder somewhere safe. If you lose this keystore you cannot update the app signed with it."
echo "Local release build: set -a; source keys/keystore.env; set +a; KEYSTORE_PATH=\$PWD/keys/my-upload-key.jks ./gradlew assembleRelease"
