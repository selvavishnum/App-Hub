#!/bin/bash
# Builds the APK with the Ubuntu packages aapt, apksigner, zipalign, dalvik-exchange, libandroid-23-java.
set -euo pipefail
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
[ -f test.keystore ] || { echo "test.keystore is missing: an update needs the same key"; exit 1; }
build() { # module, code package, versionCode, versionName, apk, name on the phone (optional)
  local out=build/$1; rm -rf "$out" && mkdir -p "$out/gen" "$out/classes"
  # The old aapt does not know the attribute enableOnBackInvokedCallback (API 33): it is left out here.
  sed -e "s/<manifest /<manifest package=\"$2\" /" -e '/enableOnBackInvokedCallback/d' "$1/src/main/AndroidManifest.xml" > "$out/AndroidManifest.xml"
  aapt package -f -m -J "$out/gen" -M "$out/AndroidManifest.xml" -S "$1/src/main/res" -I "$SDK" \
    --min-sdk-version 26 --target-sdk-version 36 --version-code "$3" --version-name "$4" ${6:+--rename-manifest-package "$6"} -F "$out/raw.apk"
  mkdir -p build/stubs; javac -nowarn -source 8 -target 8 -bootclasspath "$SDK" -d build/stubs $(find stubs -name "*.java")
  javac -nowarn -cp build/stubs -source 8 -target 8 -bootclasspath "$SDK" -encoding UTF-8 -d "$out/classes" $(find "$out/gen" "$1/src/main/java" -name '*.java')
  dalvik-exchange --dex --min-sdk-version=26 --output="$out/classes.dex" "$out/classes"
  (cd "$out" && aapt add raw.apk classes.dex > /dev/null)
  zipalign -f 4 "$out/raw.apk" "$out/aligned.apk"
  apksigner sign --ks test.keystore --ks-pass pass:android --out "$5" "$out/aligned.apk"
}
build app com.tulsigroups.apphub 11 5.6 AppHub.apk com.appshub.app
echo done
