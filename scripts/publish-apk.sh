#!/usr/bin/env bash
# Builds the signed release APK and replaces the file on the "latest" GitHub release.
# The README download link (…/releases/latest/download/PawnBook.apk) never changes, it just serves the newest file.
#
# Needs on this machine: keystore.properties (signing key), JDK 17, and `gh` logged in as KalyanMuppala.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO="KalyanMuppala/pawnbook"
OWNER_LOGIN="KalyanMuppala"

[ -f keystore.properties ] || { echo "publish-apk: no keystore.properties here, can't sign. Skipping."; exit 1; }

# Always publish as the personal account, whichever gh account happens to be active.
GH_TOKEN="$(gh auth token --user "$OWNER_LOGIN" 2>/dev/null)" || { echo "publish-apk: gh is not logged in as $OWNER_LOGIN"; exit 1; }
export GH_TOKEN
[ "$(gh api user -q .login)" = "$OWNER_LOGIN" ] || { echo "publish-apk: wrong GitHub account, refusing to publish"; exit 1; }

# Gradle needs JDK 17.
if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"17'; then
  for j in /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home /usr/lib/jvm/java-17-openjdk-amd64; do
    [ -d "$j" ] && export JAVA_HOME="$j" && break
  done
fi
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.net.preferIPv4Stack=true"

COUNT="$(git rev-list --count HEAD)"
SHA="$(git rev-parse --short HEAD)"
VERSION="2.0.$COUNT"   # 2.0 = redesign + messages + AI. versionCode = commit count, so every build updates the previous install

echo "publish-apk: building PawnBook $VERSION ($SHA)…"
./gradlew --console=plain -q :app:testGithubDebugUnitTest :app:assembleGithubRelease -PversionName="$VERSION" -PversionCode="$COUNT"

mkdir -p build/dist
cp app/build/outputs/apk/github/release/app-github-release.apk build/dist/PawnBook.apk
# Read by the app's "Check for updates".
SUBJECT="$(git log -1 --format=%s | sed 's/"/\\"/g')"
printf '{"versionCode": %s, "versionName": "%s", "notes": "%s"}\n' "$COUNT" "$VERSION" "$SUBJECT" > build/dist/version.json

NOTES="Built from commit $SHA on $(date -u +'%Y-%m-%d %H:%M UTC'). Version $VERSION.

Open this file on an Android phone, allow *Install unknown apps* when asked, then tap Install."

if gh release view latest -R "$REPO" >/dev/null 2>&1; then
  gh release edit latest -R "$REPO" --title "PawnBook (latest) $VERSION" --notes "$NOTES" >/dev/null
else
  gh release create latest -R "$REPO" --target main --latest --title "PawnBook (latest) $VERSION" --notes "$NOTES" >/dev/null
fi
gh release upload latest build/dist/PawnBook.apk build/dist/version.json -R "$REPO" --clobber

echo "publish-apk: done → https://github.com/$REPO/releases/latest/download/PawnBook.apk"
