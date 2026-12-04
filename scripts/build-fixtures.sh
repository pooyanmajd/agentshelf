#!/usr/bin/env bash
set -euo pipefail
umask 077
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
out="$root/backend/data/fixtures"
mkdir -p "$out"
keystore="$root/backend/data/fixture-signer.jks"
wrong_keystore="$root/backend/data/wrong-fixture-signer.jks"
password='agentshelf-local-fixture'
if [[ ! -f "$keystore" ]]; then
  keytool -genkeypair -keystore "$keystore" -storepass "$password" -keypass "$password" \
    -alias fixture -keyalg RSA -keysize 2048 -validity 3650 \
    -dname 'CN=AgentShelf Disposable Fixture, O=Local Test Only, C=GB'
fi
if [[ ! -f "$wrong_keystore" ]]; then
  keytool -genkeypair -keystore "$wrong_keystore" -storepass "$password" -keypass "$password" \
    -alias fixture -keyalg RSA -keysize 2048 -validity 3650 \
    -dname 'CN=Wrong Disposable Fixture, O=Local Test Only, C=GB'
fi
chmod 600 "$keystore" "$wrong_keystore"
build() {
  local version_code="$1" version_name="$2" signer="$3" destination="$4"
  ./scripts/build-fixture-apk.sh "$version_code" "$version_name" "$signer" "$out/$destination"
}
build 1 1.0 "$keystore" shelf-notes-v1.apk
build 2 2.0 "$wrong_keystore" shelf-notes-v2-wrong-signer.apk
build 2 2.0 "$keystore" shelf-notes-v2.apk
echo "Fixture APKs written to $out"
