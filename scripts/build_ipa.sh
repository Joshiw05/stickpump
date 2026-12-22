#!/usr/bin/env bash
# Baut iosApp/Stickpump-unsigned.ipa (nur unter macOS). AltStore signiert sie beim Installieren mit der Apple-ID des Nutzers.
set -euo pipefail
cd "$(dirname "$0")/../iosApp"
APP_VERSION=$(grep -m1 versionName ../app/build.gradle.kts | grep -oE '[0-9]+\.[0-9]+\.[0-9]+')
export APP_VERSION
xcodegen generate
xcodebuild -project Stickpump.xcodeproj -scheme Stickpump -configuration Release -sdk iphoneos \
  -destination 'generic/platform=iOS' -derivedDataPath build CODE_SIGNING_ALLOWED=NO -quiet
rm -rf Payload && mkdir Payload
cp -R build/Build/Products/Release-iphoneos/Stickpump.app Payload/
# Ohne echte Signatur. Die Rechte müssen aber in der App stehen, AltStore übernimmt sie von dort und vergleicht sie mit der Quelle.
codesign --force --sign - --entitlements Stickpump.entitlements Payload/Stickpump.app
codesign -d --entitlements - Payload/Stickpump.app 2>/dev/null | grep -a com.apple.developer.healthkit
rm -f Stickpump-unsigned.ipa
zip -qry Stickpump-unsigned.ipa Payload
