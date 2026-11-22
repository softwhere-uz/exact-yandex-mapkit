#!/bin/sh
# Prepares an EAS macOS worker to build this example with Exact (docs/reference.md, "Native CI preparation"),
# adapted to the iOS Simulator: it fetches Exact at EXACT_REF, installs Exact's pinned Rust toolchain with the
# simulator's target, the Hermes bundles for that target, and every crate Exact's lock names.
set -eu
export EXACT="$PWD/../../exact"
mkdir -p "$EXACT"
git -C "$EXACT" init -q
git -C "$EXACT" remote add origin https://github.com/expo/exact.git 2>/dev/null || true
git -C "$EXACT" fetch -q --depth 1 origin "$EXACT_REF"
git -C "$EXACT" checkout -q --detach FETCH_HEAD
bun install --frozen-lockfile --cwd "$EXACT"
if ! command -v rustup >/dev/null; then
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs -o /tmp/exact-rustup.sh
  sh /tmp/exact-rustup.sh -y --profile minimal --default-toolchain none --no-modify-path
fi
export PATH="${CARGO_HOME:-$HOME/.cargo}/bin:$PATH"
pin=$(bun -e 'console.log(Bun.TOML.parse(await Bun.file(process.env.EXACT + "/rust-toolchain.toml").text()).toolchain.channel)')
case "${1:-ios-simulator}" in
  ios-simulator) triple=aarch64-apple-ios-sim ;;
  ios) triple=aarch64-apple-ios ;;
  *) exit 2 ;;
esac
rustup toolchain install "$pin" --profile minimal --target "$triple"
cargo +"$pin" run --locked --manifest-path "$EXACT/vendor/ibex/crates/hermes-lean-sys-installer/Cargo.toml" -- --target "$triple"
cargo +"$pin" fetch --locked --manifest-path "$EXACT/Cargo.toml"
if command -v set-env >/dev/null; then
  set-env EXACT "$EXACT"
  set-env PATH "$PATH"
fi
