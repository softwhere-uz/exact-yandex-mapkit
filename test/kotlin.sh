#!/bin/sh
# The Android half without Gradle or a device, with the Kotlin compiler an Exact Android build has already put in
# Gradle's cache:
# 1. android/PinLook.kt (the pin look's arithmetic) runs on a plain JVM with test/kotlin/PinLookTest.kt.
# 2. Every android/*.kt compiles against android.jar, Yandex MapKit's classes (from the cached maps.mobile AAR) and
#    test/kotlin/ExactSeam.kt, the part of Exact's package seam the package uses. Nothing is run there; the drawing
#    and the map are checked on a device (test/checklist.md).
#
# usage: sh test/kotlin.sh
#   KOTLIN_VERSION overrides the compiler version looked for (default: newest cached); ANDROID_JAR the android.jar
#   (default: the newest platform under $ANDROID_HOME); KOTLIN_TEST_OUT the work directory (default: test/.kotlin-out).
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cache=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1
jar() { # group artifact [version]
  dir="$cache/$1/$2"
  [ -d "$dir" ] || { echo "no $1:$2 in $cache (build any Exact Android app once)" >&2; exit 2; }
  v=${3:-$(ls "$dir" | sort -V | tail -1)}
  find "$dir/$v" -name "$2-$v.jar" | head -1
}
kv=${KOTLIN_VERSION:-$(ls "$cache/org.jetbrains.kotlin/kotlin-compiler-embeddable" | sort -V | tail -1)}
stdlib=$(jar org.jetbrains.kotlin kotlin-stdlib "$kv")
cp="$(jar org.jetbrains.kotlin kotlin-compiler-embeddable "$kv"):$stdlib:$(jar org.jetbrains.kotlin kotlin-script-runtime "$kv")"
cp="$cp:$(jar org.jetbrains.kotlin kotlin-reflect "$kv"):$(jar org.jetbrains.kotlin kotlin-daemon-embeddable "$kv")"
cp="$cp:$(jar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm):$(jar org.jetbrains annotations 13.0)"
out=${KOTLIN_TEST_OUT:-$here/test/.kotlin-out}
rm -rf "$out"; mkdir -p "$out/logic" "$out/android"
kotlinc() { java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect "$@" 2>&1 || true; }

kotlinc -classpath "$stdlib" -d "$out/logic" "$here/android/PinLook.kt" "$here/test/kotlin/PinLookTest.kt"
[ -f "$out/logic/PinLookTestKt.class" ] || { echo "FAIL kotlin: PinLook.kt did not compile" >&2; exit 1; }
status=0; java -cp "$out/logic:$stdlib" PinLookTestKt || status=$?

sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
android=${ANDROID_JAR:-$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)/android.jar}
aar=$(find "$cache/com.yandex.android/maps.mobile" -name 'maps.mobile-*.aar' | sort -V | tail -1)
[ -f "$android" ] && [ -n "$aar" ] || { echo "no android.jar ($android) or MapKit AAR in $cache" >&2; exit 2; }
(cd "$out" && unzip -oq "$aar" classes.jar && mv classes.jar mapkit.jar)
kotlinc -classpath "$stdlib:$android:$out/mapkit.jar" -d "$out/android" "$here"/android/*.kt "$here/test/kotlin/ExactSeam.kt"
if [ -f "$out/android/uz/softwhere/exactyandexmapkit/MarkerIcons.class" ] &&
   [ -f "$out/android/uz/softwhere/exactyandexmapkit/YandexMapModule.class" ]; then
  echo "PASS kotlin android/*.kt compile against android.jar, $(basename "$aar") and Exact's seam"
else
  echo "FAIL kotlin: android/*.kt did not compile"; status=1
fi
rm -rf "$out"
exit $status
