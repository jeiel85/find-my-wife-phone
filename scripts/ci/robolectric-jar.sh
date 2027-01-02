#!/usr/bin/env bash
# Puts Robolectric's Android jar (sdk 34, robolectric.properties) in ~/.m2, where the tests look first.
# Used by ci.yml and play-release.yml, after actions/cache.
set -euo pipefail
v=14-robolectric-10818077-i7; f=android-all-instrumented-$v.jar
d=~/.m2/repository/org/robolectric/android-all-instrumented/$v
[ -f "$d/$f" ] && exit 0
mkdir -p "$d" && cd "$d"
path=org/robolectric/android-all-instrumented/$v/$f
get() { curl -fsSL --connect-timeout 15 --speed-limit 100000 --speed-time 20 --max-time "$1" -o "$2" "$3"; }
for try in 1 2 3; do
  # Maven Central, then Google's mirror of it. The checksum always comes from Central.
  for from in https://repo1.maven.org/maven2 https://maven-central.storage-download.googleapis.com/maven2; do
    get 240 "$f.part" "$from/$path" || continue
    curl -fsSL --retry 5 --retry-all-errors --max-time 60 "https://repo1.maven.org/maven2/$path.sha512" | cut -c1-128 > sum || continue
    echo "$(cat sum)  $f.part" | sha512sum -c - && mv "$f.part" "$f" && exit 0
  done
done
exit 1
