#!/bin/sh
# Compiles the pure-Kotlin core and its tests without Gradle, then runs the named test classes in parallel.
# Usage: tools/core.sh [-n] PyTest ContentTest ...   (-n: do not recompile)
cd "$(dirname "$0")/.." || exit 1
G=~/.gradle/caches/modules-2/files-2.1; j() { find $G/$1 -name '*.jar' | grep -v sources | head -1; }
STD=$(j org.jetbrains.kotlin/kotlin-stdlib/2.2.10); T="$(j junit/junit/4.13.2):$(j org.hamcrest/hamcrest-core/1.3)"; O=build/core
if [ "$1" = -n ]; then shift; else
  K="$(j org.jetbrains.kotlin/kotlin-compiler-embeddable/2.2.10):$STD:$(j org.jetbrains.kotlin/kotlin-script-runtime/2.2.10):$(find $G/org.jetbrains.kotlin/kotlin-reflect -name '*.jar' | grep -v sources | head -1):$(find $G/org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm -name '*.jar' | grep -v sources | sort | tail -1):$(find $G/org.jetbrains.intellij.deps -name 'trove4j*.jar' | head -1):$(find $G/org.jetbrains/annotations -name '*.jar' | grep -v sources | head -1)"
  mkdir -p $O; java -Xmx900m -XX:+UseSerialGC -cp "$K" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 17 -cp "$STD:$T" -d $O app/src/main/java/dev/darkfiber/core app/src/test/java/dev/darkfiber/core 2>&1 | grep -v '^warning' ; fi
for c in "$@"; do java -Xmx700m -Xss4m -Droot="$PWD" -cp "$O:$STD:$T" org.junit.runner.JUnitCore dev.darkfiber.core.$c 2>&1 | grep -vE '^\s+at |^$|^JUnit' & done; wait
