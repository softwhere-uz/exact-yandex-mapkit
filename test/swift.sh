#!/bin/sh
# apple/ExactYandexMapKitIOS/Sources/ExactYandexMapKitIOS/PinLook.swift (the pin look's arithmetic, Foundation only)
# compiled with the host's Swift toolchain (Linux or macOS) and run with test/swift/main.swift. The rest of the iOS
# half needs UIKit and MapKit: apple/typecheck.sh on a Mac, or the example's EAS build.
#
# usage: sh test/swift.sh            SWIFT_TEST_OUT sets the work directory (default: test/.swift-out)
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=${SWIFT_TEST_OUT:-$here/test/.swift-out}
rm -rf "$out"; mkdir -p "$out"
swiftc -O -module-name PinLookTest -o "$out/pin-look-test" \
  "$here/apple/ExactYandexMapKitIOS/Sources/ExactYandexMapKitIOS/PinLook.swift" "$here/test/swift/main.swift"
status=0; "$out/pin-look-test" || status=$?
rm -rf "$out"
exit $status
