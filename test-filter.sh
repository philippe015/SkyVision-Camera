#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
javac -encoding UTF-8 -d "$build" app/src/main/java/fr/skyvision/camera/SkyFilter.java tests/SkyFilterTest.java
java -cp "$build" SkyFilterTest
