#!/usr/bin/env bash
# Builds a test APK the way the release was made: the released APK with the second screen's classes (classes6.dex) rebuilt from this source.
# Native code and assets stay as released, so changes to cpp/ or assets/ are NOT picked up.
# Needs: ANDROID_JAR, KEYSTORE (a debug keystore: alias androiddebugkey, password android), javac, mvn, zip, zipalign, apksigner, and D8 (or dx).
set -euo pipefail
: "${ANDROID_JAR:?}" "${KEYSTORE:?}"
root=$(cd "$(dirname "$0")/.." && pwd)
work=${WORK:-$root/draft/patch}
src=$root/runtime/android/app/src/main/java
rm -rf "$work/dex" "$work/jars" "$work/classes" "$work/test" "$work/out" "$work/new"
mkdir -p "$work"/{dex,jars,classes,test,out,new}

base=$work/base-0.30.4.apk
[ -f "$base" ] || curl -sSfL -o "$base" https://github.com/Hargels/elden-DS/releases/download/v0.30.4/Elden-DS.apk
echo "6e51ef46bf487893c20535a83b7889538827a4b93679edcfca5880433efeb625  $base" | sha256sum -c -

mvn -q -B -f "$root/ci/pom.xml" dependency:copy-dependencies -DoutputDirectory="$work/dex2jar"
unzip -q "$base" 'classes*.dex' -d "$work/dex"
for d in "$work"/dex/*.dex; do
  [ "$(basename "$d")" = classes6.dex ] && continue   # the part being rebuilt
  java -cp "$work/dex2jar/*" com.googlecode.dex2jar.tools.Dex2jarCmd -f -o "$work/jars/$(basename "$d" .dex).jar" "$d"
done
libs=$(printf '%s:' "$work"/jars/*.jar)

javac -nowarn -encoding utf-8 --release 8 -classpath "$ANDROID_JAR:${libs%:}" -sourcepath "" -d "$work/classes" "$src"/dev/nxnative/android/Thor*.java

javac -nowarn -encoding utf-8 -classpath "$work/classes" -d "$work/test" "$root/ci/ThorItemsTest.java"
java -cp "$work/test:$work/classes" dev.nxnative.android.ThorItemsTest "$work/test"

if [ -n "${D8:-}" ]; then
  find "$work/classes" -name '*.class' -print0 | xargs -0 "$D8" --release --min-api 31 --lib "$ANDROID_JAR" $(printf -- '--classpath %s ' "$work"/jars/*.jar) --output "$work/new"
  mv "$work/new/classes.dex" "$work/new/classes6.dex"
else
  dalvik-exchange --dex --min-sdk-version=26 --output="$work/new/classes6.dex" "$work/classes"
fi

cp "$base" "$work/out/unaligned.apk"
zip -q -d "$work/out/unaligned.apk" classes6.dex 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/*.MF' || zip -q -d "$work/out/unaligned.apk" classes6.dex
(cd "$work/new" && zip -q "$work/out/unaligned.apk" classes6.dex)
zipalign -f -p 4 "$work/out/unaligned.apk" "$work/out/Elden-DS-item-map.apk"
rm "$work/out/unaligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --ks-key-alias androiddebugkey "$work/out/Elden-DS-item-map.apk"
apksigner verify "$work/out/Elden-DS-item-map.apk"
echo "Built $work/out/Elden-DS-item-map.apk"
