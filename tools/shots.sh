#!/bin/sh
# Renders screens: tools/shots.sh <folder> <names> <test...>, for example: tools/shots.sh /tmp/s now,lab fresh dark
cd "$(dirname "$0")/.." || exit 1; o=$1; n=$2; shift 2; t=; for x in "$@"; do t="$t --tests *ShotsTest.$x"; done
[ "$n" = all ] && n=; SHOTS=$o ONLY=$n ./gradlew --offline -q :app:testDebugUnitTest $t 2>&1 | grep -E '^e: |FAILED|Exception|Error|BUILD' | head -30
