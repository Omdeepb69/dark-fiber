#!/bin/sh
# Compiles the app and prints only errors.
cd "$(dirname "$0")/.." && ./gradlew --offline -q :app:compileDebugKotlin 2>&1 | grep -E '^e:|FAILED' | sed 's|file:///.*/dev/darkfiber/||' | cut -c1-260 | head -${1:-50}
