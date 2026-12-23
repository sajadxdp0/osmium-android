#!/usr/bin/env bash
# Run in fdroidserver's isolated build VM, with fdroiddata's pinned source libraries.
set -euo pipefail
export ABI=${1:?Android ABI required}
export SRCLIB_DIR
SRCLIB_DIR=$(realpath "${2:?Path to fdroidserver srclibs required}")
root=$(realpath "$(dirname "$0")/..")
export ANDROID_SDK="$ANDROID_HOME" ANDROID_NDK="${3:?Gecko NDK path required}"
# Gradle configures the optional remote publisher even for publishToMavenLocal.
export MAVEN_REPO_URL="file://$SRCLIB_DIR/maven"
export PATH="$HOME/.cargo/bin:$PATH"
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export MOZ_BUILD_DATE=20261218144139

# Run outside Osmium so rustup follows Fennec's toolchain until Gecko is built.
cd "$SRCLIB_DIR/MozFennecComponents"
# This checkout also builds Firefox's full application stack. Stop once its
# single-ABI GeckoView and microG artifacts have been published locally.
sed '/^pushd "\$android_components"/,$d' build.sh > build-gecko.sh
bash prebuild.sh
bash build-gecko.sh

shopt -s nullglob
poms=("$HOME"/.m2/repository/org/mozilla/geckoview/geckoview*/*/*.pom)
if (( ${#poms[@]} != 1 )); then
    echo 'Expected exactly one locally built GeckoView module' >&2
    exit 1
fi
version_dir=$(dirname "${poms[0]}")
module=$(basename "$(dirname "$version_dir")")
cd "$root"
printf '\nosmiumGecko=%s:%s\n' "$module" "$(basename "$version_dir")" >> gradle.properties
cargo install --locked --version 4.1.2 cargo-ndk
