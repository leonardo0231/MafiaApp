#!/usr/bin/env bash
set -euo pipefail
: "${CERT_SHA256:?Set the expected signing certificate SHA-256}"
expected=$(echo "$CERT_SHA256" | tr -d ':' | tr 'A-F' 'a-f')
[[ $expected =~ ^[a-f0-9]{64}$ ]]
tool="$RUNNER_TEMP/bundletool.jar"
curl -fsSL --retry 3 https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar -o "$tool"
echo "a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29  $tool" | sha256sum -c -
if [[ -f sefr.apk ]]; then
  apksigner verify --verbose --print-certs sefr.apk > "$RUNNER_TEMP/apk-cert"
  grep -Fx "Signer #1 certificate SHA-256 digest: $expected" "$RUNNER_TEMP/apk-cert"
  [[ $(apkanalyzer manifest application-id sefr.apk) == ir.saate.sefr ]]
  [[ $(apkanalyzer manifest version-name sefr.apk) == "$VERSION_NAME" ]]
  [[ $(apkanalyzer manifest version-code sefr.apk) == "$VERSION_CODE" ]]
fi
jarsigner -verify -verbose -certs sefr.aab > "$RUNNER_TEMP/signature"
grep -F 'jar verified.' "$RUNNER_TEMP/signature"
if grep -qi 'unsigned entries' "$RUNNER_TEMP/signature"; then exit 1; fi
keytool -printcert -jarfile sefr.aab | tr -d ':' | tr 'A-F' 'a-f' | grep -F "$expected"
java -jar "$tool" validate --bundle=sefr.aab
attr() { java -jar "$tool" dump manifest --bundle=sefr.aab --xpath="/manifest/@$1"; }
[[ $(attr package) == ir.saate.sefr ]]
[[ $(attr android:versionCode) == "$VERSION_CODE" ]]
[[ $(attr android:versionName) == "$VERSION_NAME" ]]
