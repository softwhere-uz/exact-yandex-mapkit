#!/bin/sh
# A quick check of the iOS sources on a Mac, without building an Exact app: it builds the ExactYandexMapKitIOS Swift
# package for the simulator (which downloads Yandex's archive, checks its checksum and compiles the map code against
# MapKit), then typechecks apple/YandexMapModule.swift against Exact's package seam and that package. It takes a few
# minutes where an app build takes much longer.
#
# usage: sh apple/typecheck.sh <exact-checkout>     (needs Xcode; the example's EAS build runs it first)
set -eu

here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exact=${1:?usage: sh apple/typecheck.sh <exact-checkout>}
seam="$exact/host/apple/modules/ExactPackage.swift"
[ -f "$seam" ] || { echo "no Exact package seam at $seam" >&2; exit 2; }

arch=$(uname -m)
[ "$arch" = "x86_64" ] || arch=arm64
target="$arch-apple-ios17.0-simulator"
sdk=$(xcrun --sdk iphonesimulator --show-sdk-path)
work=${TYPECHECK_DIR:-$(mktemp -d)}
mkdir -p "$work"

echo "== building the ExactYandexMapKitIOS Swift package for $target"
rm -rf "$work/spm"
mkdir -p "$work/spm"
cp "$here/ExactYandexMapKitIOS/Package.swift" "$work/spm/"
cp -R "$here/ExactYandexMapKitIOS/Sources" "$work/spm/"
spm() { (cd "$work/spm" && env -u SDKROOT swift build --build-system native --triple "$target" --sdk "$sdk" -c debug "$@"); }
spm
bin=$(spm --show-bin-path)
framework=$(find "$work/spm/.build" -path '*ios-*simulator/YandexMapsMobile.framework' -type d | head -1)
[ -n "$framework" ] || { echo "no simulator YandexMapsMobile.framework under $work/spm/.build" >&2; exit 1; }

echo "== typechecking apple/YandexMapModule.swift against Exact's seam"
xcrun --sdk iphonesimulator swiftc -target "$target" -parse-as-library -swift-version 5 -module-name ExactPackage \
  -emit-module -emit-module-path "$work/ExactPackage.swiftmodule" "$seam"
xcrun --sdk iphonesimulator swiftc -target "$target" -parse-as-library -swift-version 5 -module-name ExactPkgCheck \
  -D SWIFT_PACKAGE -typecheck -I "$work" -I "$bin" -I "$bin/Modules" -F "$(dirname "$framework")" "$here/YandexMapModule.swift"
echo "== the iOS sources compile"
