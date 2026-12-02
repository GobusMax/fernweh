#!/usr/bin/env bash
# Publishes main as a GitHub pre-release with the arm64 release APK, at the end of each step and
# feedback round. It first pushes main here and in the Ridge Light engine (../ridge_light, or
# $RIDGELIGHT_DIR), so the release's sources are public and it can be built again (GPL).
#
# Usage: scripts/publish-release.sh <tag> <title> <notes-file>
#   e.g. scripts/publish-release.sh v0.1.0-dev.6 "M1 step 6: sun and shade" notes.md
# Needs gh, logged in (gh auth login), and JDK 21 (JAVA_HOME, default below).
set -euo pipefail

die() { echo "publish-release: $*" >&2; exit 1; }

[[ $# -eq 3 ]] || die "usage: $0 <tag> <title> <notes-file>"
tag=$1 title=$2 notes=$3
[[ $tag =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?$ ]] || die "tag '$tag' is not like v0.1.0-dev.6"
[[ -s $notes ]] || die "notes file '$notes' is missing or empty"
notes=$(realpath "$notes")

root=$(git rev-parse --show-toplevel)
engine=$(realpath "${RIDGELIGHT_DIR:-$root/../ridge_light}")
cd "$root"

command -v gh >/dev/null || die "gh is not installed (sudo pacman -S github-cli)"
gh auth status >/dev/null 2>&1 || die "gh is not logged in (gh auth login)"

for repo in "$root" "$engine"; do
    [[ $(git -C "$repo" branch --show-current) == main ]] || die "$repo is not on main"
    [[ -z $(git -C "$repo" status --porcelain) ]] || die "$repo has uncommitted changes"
done

if git rev-parse -q --verify "refs/tags/$tag" >/dev/null; then
    [[ $(git rev-parse "$tag^{commit}") == $(git rev-parse HEAD) ]] || die "tag $tag exists on another commit"
fi
if gh release view "$tag" >/dev/null 2>&1; then die "release $tag exists already"; fi

# Build before anything leaves the computer: a failing build publishes nothing.
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}
./gradlew --quiet :androidApp:assembleRelease
assets=$(mktemp -d)
asset="$assets/fernweh-${tag#v}-arm64-v8a.apk"
cp androidApp/build/outputs/apk/release/androidApp-arm64-v8a-release.apk "$asset"

engine_sha=$(git -C "$engine" rev-parse HEAD)
engine_url=$(cd "$engine" && gh repo view --json url -q .url)
{
    cat "$notes"
    printf '\n\n---\nBuilt from %s with the Ridge Light engine at [%s](%s/commit/%s). ' \
        "$(git rev-parse --short HEAD)" "${engine_sha:0:7}" "$engine_url" "$engine_sha"
    printf 'Development build: signed with a development key, not for distribution.\n'
} >"$assets/notes.md"

git -C "$engine" push origin main
git push origin main
git rev-parse -q --verify "refs/tags/$tag" >/dev/null || git tag -a "$tag" -m "$title"
git push origin "refs/tags/$tag"
gh release create "$tag" "$asset" --verify-tag --prerelease --title "$title" --notes-file "$assets/notes.md"
gh release view "$tag" --json url -q .url
