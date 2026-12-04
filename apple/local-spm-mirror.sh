#!/bin/sh
# Serves apple/ExactYandexMapKitIOS to SwiftPM from a local git repository, standing in for its public home.
#
# The Swift package is published at SPM_URL (0.2.0 and 0.3.0), so apps do not need this script. It is how each
# published revision is made (push the --print work tree's commit with its tag; never move a tag), and it serves an
# unpublished change locally before that.
#
# Exact takes a Swift package only by an https URL and an exact version (app.json's and exact.json's
# `swiftPackages`), and it pins the package's git revision in the app's Package.resolved. The Swift package in
# ExactYandexMapKitIOS/ is meant to live at SPM_URL below, tagged SPM_VERSION. Until it is published there, this
# script builds that repository locally and tells git to fetch the URL from it (`url.<local>.insteadOf`), so SwiftPM
# resolves, locks and builds exactly as it would against the published repository, and Package.resolved keeps the
# public URL.
#
# The commit is made with a fixed author, committer, date and message, so its hash depends only on the package's
# files. The same files give the same revision on every machine, which is what Package.resolved pins. Publishing
# the same files the same way (this script's work tree, pushed with its tag) keeps that revision.
#
# usage:
#   sh apple/local-spm-mirror.sh            build the repository and add the git rewrite to the global git config
#   sh apple/local-spm-mirror.sh --print    build the repository and print its revision, without touching git config
#   sh apple/local-spm-mirror.sh --remove   remove the git rewrite again
#
# The repository goes to $SPM_MIRROR_DIR (default ~/.cache/exact-yandex-mapkit).
set -eu

SPM_URL="https://github.com/softwhere-uz/exact-yandex-mapkit-ios.git"
SPM_VERSION="0.3.1"

here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
source_dir="$here/ExactYandexMapKitIOS"
mirror_root="${SPM_MIRROR_DIR:-$HOME/.cache/exact-yandex-mapkit}"
bare="$mirror_root/exact-yandex-mapkit-ios.git"
local_url="file://$bare"

if [ "${1:-}" = "--remove" ]; then
  git config --global --unset-all "url.$local_url.insteadOf" || true
  echo "removed the git rewrite for $SPM_URL"
  exit 0
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/tree"
# Only the package's own files: its manifest and its sources, never a .build or .swiftpm left by a local build.
cp "$source_dir/Package.swift" "$work/tree/Package.swift"
cp -R "$source_dir/Sources" "$work/tree/Sources"
find "$work/tree" -type d -exec chmod 755 {} +
find "$work/tree" -type f -exec chmod 644 {} +

export GIT_AUTHOR_NAME="softwhere.uz" GIT_AUTHOR_EMAIL="kamuranbek1998@gmail.com" GIT_AUTHOR_DATE="2026-11-22T00:00:00Z"
export GIT_COMMITTER_NAME="$GIT_AUTHOR_NAME" GIT_COMMITTER_EMAIL="$GIT_AUTHOR_EMAIL" GIT_COMMITTER_DATE="$GIT_AUTHOR_DATE"
g() { git -C "$work/tree" -c core.autocrlf=false -c core.fileMode=true -c commit.gpgsign=false -c tag.gpgsign=false "$@"; }
g init -q
g add -A
g commit -q -m "exact-yandex-mapkit-ios $SPM_VERSION"
g tag "$SPM_VERSION"
revision=$(g rev-parse HEAD)

mkdir -p "$mirror_root"
rm -rf "$bare"
git clone -q --bare "$work/tree" "$bare"

if [ "${1:-}" != "--print" ]; then
  git config --global --unset-all "url.$local_url.insteadOf" 2>/dev/null || true
  git config --global --add "url.$local_url.insteadOf" "$SPM_URL"
  echo "git now fetches $SPM_URL from $bare"
fi
echo "$SPM_URL $SPM_VERSION $revision"
