#!/usr/bin/env bash
# Re-runs Gradle when Maven Central rate-limits a Robolectric SDK jar.
# Other failures stop immediately. Four attempts, with a longer pause each time.
set -euo pipefail

log="$(mktemp)"
for attempt in 1 2 3 4; do
  if sh ./gradlew "$@" 2>&1 | tee "$log"; then
    exit 0
  fi
  if ! grep -Eq "MavenArtifactFetcher|Too Many Requests|Could not download android-all" "$log"; then
    exit 1
  fi
  if [ "$attempt" -eq 4 ]; then
    echo "Robolectric SDK jar download stayed rate-limited."
    exit 1
  fi
  wait=$((attempt * 60))
  echo "Robolectric SDK jar download was rate-limited; retrying in ${wait}s (attempt ${attempt})."
  sleep "$wait"
done
