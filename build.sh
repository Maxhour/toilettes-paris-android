#!/usr/bin/env bash
#
# Build de l'APK « Toilettes Paris » SANS Gradle ni Android Studio :
#   aapt2 (manifest + ressources + assets) -> ecj (Java) -> d8 (DEX)
#   -> zipalign -> apksigner (keystore debug local).
#
# Prérequis : tools/android-sdk (platforms;android-35, build-tools;35.0.0)
#             et tools/ecj.jar — voir README.md pour l'installation.
#
set -euo pipefail
cd "$(dirname "$0")"

SDK="tools/android-sdk"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"
ECJ="tools/ecj.jar"
BUILD="build"
APP="app/src/main"
MIN_SDK=23
TARGET_SDK=34

for f in "$BT/aapt2" "$BT/d8" "$BT/apksigner" "$BT/zipalign" "$ANDROID_JAR" "$ECJ"; do
  [ -f "$f" ] || { echo "Manquant : $f (voir README.md § Installation des outils)"; exit 1; }
done

# 0. Synchronise l'application web (dossier voisin) dans les assets.
WEB_DIST="../toilettes-paris/dist/toilettes-paris.html"
if [ -f "$WEB_DIST" ]; then
  mkdir -p "$APP/assets/www"
  cp "$WEB_DIST" "$APP/assets/www/index.html"
  echo "→ Assets web synchronisés depuis $WEB_DIST"
else
  echo "!! $WEB_DIST introuvable — assets existants conservés"
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex"

# 1. Manifest + ressources + assets → APK non signé.
RES_ARGS=()
if [ -d "$APP/res" ]; then
  "$BT/aapt2" compile --dir "$APP/res" -o "$BUILD/res.zip"
  RES_ARGS+=("$BUILD/res.zip")
fi
"$BT/aapt2" link -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  -A "$APP/assets" \
  "${RES_ARGS[@]}" \
  --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK"
echo "→ aapt2 link OK"

# 2. Compilation Java avec ecj (aucun JDK requis, simple JRE suffit).
#    Cible Java 8 (compatible DEX min-api 23).
find "$APP/java" -name '*.java' > "$BUILD/sources.txt"
java -jar "$ECJ" -1.8 -proc:none -nowarn \
  -cp "$ANDROID_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"
echo "→ ecj OK"

# 3. classes → classes.dex (d8).
CLASSES_JAR="$(pwd)/$BUILD/classes.jar"
( cd "$BUILD/classes" && zip -q -r "$CLASSES_JAR" . )
"$BT/d8" --lib "$ANDROID_JAR" --min-api "$MIN_SDK" \
  --output "$BUILD/dex" "$CLASSES_JAR"
echo "→ d8 OK"

# 4. classes.dex dans l'APK (stocké non compressé), puis alignement.
cp "$BUILD/dex/classes.dex" "$BUILD/classes.dex"
( cd "$BUILD" && zip -0 -q unsigned.apk classes.dex && rm classes.dex )
"$BT/zipalign" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
echo "→ zipalign OK"

# 5. Signature (keystore debug local, généré au premier build).
if [ ! -f tools/debug.keystore ]; then
  keytool -genkeypair -keystore tools/debug.keystore \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=ToilettesParis Debug, O=local, C=FR" > /dev/null 2>&1
fi
mkdir -p dist
"$BT/apksigner" sign --ks tools/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out dist/toilettes-paris.apk "$BUILD/aligned.apk"
"$BT/apksigner" verify dist/toilettes-paris.apk
echo "→ signature vérifiée"

SIZE=$(du -h dist/toilettes-paris.apk | cut -f1)
echo ""
echo "✔ APK : dist/toilettes-paris.apk ($SIZE)"
echo "  Install : adb install -r dist/toilettes-paris.apk"
