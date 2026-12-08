#!/usr/bin/env bash
# Tries to download the Robolectric SDK jars into a local Maven repo, then runs Gradle.
# Maven Central often answers those jars with HTTP 429. A failed prefetch is skipped
# so Gradle can use its cache, and the Gradle command itself still retries four times.
set -euo pipefail

prefetch_robolectric_sdks() {
  local dest_root="build/robolectric-prefetch/org/robolectric/android-all-instrumented"
  local base="https://repo.maven.apache.org/maven2/org/robolectric/android-all-instrumented"
  local versions=(
    "9-robolectric-4913185-2-i7"
    "13-robolectric-9030017-i7"
    "14-robolectric-10818077-i7"
    "15-robolectric-12650502-i7"
  )
  mkdir -p "$dest_root"
  local ver dir jar pom
  for ver in "${versions[@]}"; do
    dir="$dest_root/$ver"
    mkdir -p "$dir"
    jar="$dir/android-all-instrumented-$ver.jar"
    if [ ! -s "$jar" ]; then
      echo "Downloading Robolectric SDK $ver"
      # A rate limit must not fail the job. Gradle still has its own cache and retries.
      # No curl --retry: Maven Central's Retry-After on HTTP 429 is hours, and curl waits it out.
      if ! curl --fail --location --connect-timeout 10 --max-time 30 \
        -o "$jar.partial" "$base/$ver/android-all-instrumented-$ver.jar"; then
        rm -f "$jar.partial"
        echo "Could not prefetch $ver; Gradle will resolve it."
        continue
      fi
      mv "$jar.partial" "$jar"
    fi
    pom="$dir/android-all-instrumented-$ver.pom"
    if [ -s "$jar" ] && [ ! -s "$pom" ]; then
      cat > "$pom" << EOF
<?xml version="1.0" encoding="UTF-8"?>
<project>
  <modelVersion>4.0.0</modelVersion>
  <groupId>org.robolectric</groupId>
  <artifactId>android-all-instrumented</artifactId>
  <version>$ver</version>
</project>
EOF
    fi
  done
}

prefetch_robolectric_sdks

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
