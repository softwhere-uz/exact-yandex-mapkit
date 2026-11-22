#!/bin/sh
# Launches the built simulator app on the EAS worker's own iOS Simulator and keeps what it shows: two screenshots,
# the app's log lines and any crash report. It answers "does the app start and draw" on the build machine, without a
# remote simulator session. It never fails the build; read the archive it writes.
#
# usage: sh .ci/smoke-ios-simulator.sh <path/to/App.app> <bundle-id> <out.tar.gz>
set -u
app=$1 bundle=$2 out=$3
dir=$(mktemp -d)/smoke
mkdir -p "$dir"
exe=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$app/Info.plist")
udid=$(xcrun simctl list devices available -j | bun -e '
  const j = JSON.parse(await Bun.stdin.text());
  const all = Object.entries(j.devices).filter(([rt]) => rt.includes("iOS")).flatMap(([rt, ds]) => ds.map((d) => ({ ...d, rt })));
  const pick = all.filter((d) => /^iPhone \d+ Pro$/.test(d.name)).sort((a, b) => b.rt.localeCompare(a.rt))[0] ?? all.find((d) => d.name.startsWith("iPhone"));
  console.log(pick ? pick.udid : "");')
echo "smoke: simulator $udid, app $exe"
[ -n "$udid" ] || { echo "smoke: no iPhone simulator" | tee "$dir/result.txt"; tar -czf "$out" -C "$(dirname "$dir")" smoke; exit 0; }
xcrun simctl boot "$udid" 2>/dev/null
xcrun simctl bootstatus "$udid" -b >/dev/null
xcrun simctl install "$udid" "$app"
xcrun simctl spawn "$udid" log stream --level debug --style compact --predicate "process == \"$exe\"" > "$dir/app.log" 2>&1 &
logger=$!
sleep 2
touch "$dir/.started"
xcrun simctl launch "$udid" "$bundle" > "$dir/launch.txt" 2>&1
sleep 20
xcrun simctl io "$udid" screenshot "$dir/after-20s.png" >/dev/null 2>&1
sleep 20
xcrun simctl io "$udid" screenshot "$dir/after-40s.png" >/dev/null 2>&1
if xcrun simctl spawn "$udid" launchctl list | grep -q "UIKitApplication:$bundle"; then echo "running after 40s" > "$dir/result.txt"; else echo "NOT running after 40s" > "$dir/result.txt"; fi
kill "$logger" 2>/dev/null
find "$HOME/Library/Logs/DiagnosticReports" -name "$exe*" -newer "$dir/.started" -exec cp {} "$dir/" \; 2>/dev/null
cat "$dir/result.txt" "$dir/launch.txt"
grep -i -E "yandex|exact|error|fault" "$dir/app.log" | head -60
for f in "$dir"/*.ips; do [ -f "$f" ] && head -c 6000 "$f"; done
tar -czf "$out" -C "$(dirname "$dir")" smoke
exit 0
