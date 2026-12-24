#!/usr/bin/env bash
# Direct JUnit runner for Lista Robolectric tests — for sandboxes where a
# Gradle daemon gets OOM-killed (small-memory boxes). Bypasses Gradle entirely.
#
# Usage:  bash scripts/run-tests-direct.sh [TestClass ...]
# Default: all five test classes. Requires prior compile of main+test classes
# (any successful `gradle :app:compileDebugUnitTestJavaWithJavac` run).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/app"
cd "$APP"

MAIN="$APP/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
TEST="$APP/build/intermediates/javac/debugUnitTest/compileDebugUnitTestJavaWithJavac/classes"
[ -d "$MAIN" ] && [ -d "$TEST" ] || { echo "compile classes missing — run gradle compile first"; exit 1; }

JARS=$(find "$HOME/.gradle/caches/modules-2/files-2.1" -name '*.jar' \
  | grep -v -- '-sources' | grep -v -- '-javadoc' \
  | grep -E 'junit/junit/4.13.2|hamcrest-core/1.3|org.robolectric|guava/33|failureaccess|listenablefuture|org.ow2.asm|javax.inject|javax.annotation-api|jsr305|conscrypt|org.bouncycastle' \
  | tr '\n' ':')
MON=$(find "$HOME/.gradle/caches/8.9/transforms" -name 'monitor-1.7.2-*.jar' | tr '\n' ':')
PDF=$(find "$HOME/.gradle/caches/8.9/transforms" -path '*pdfbox*' -name 'classes.jar' | head -1)
PDF2=$(find "$HOME/.gradle/caches/8.9/transforms" -name 'pdfbox-android-2.0.27.0-api.jar' | head -1)
A13=$(find "$HOME/.m2/repository/org/robolectric/android-all-instrumented/13-robolectric-9030017-i7" -name '*.jar' | head -1)
CFG="$APP/build/intermediates/unit_test_config_directory/debugUnitTest/generateDebugUnitTestConfig/out"
RES="$APP/src/test/resources"

CP="$MAIN:$TEST:${JARS}${MON}${PDF}:${PDF2}:${A13}:${CFG}:${RES}"
OPENS="--add-opens java.base/java.io=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED"
OPENS="$OPENS --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.lang.invoke=ALL-UNNAMED"
OPENS="$OPENS --add-opens java.base/java.net=ALL-UNNAMED --add-opens java.base/java.nio=ALL-UNNAMED"
OPENS="$OPENS --add-opens java.base/java.util.concurrent.atomic=ALL-UNNAMED --add-opens java.base/sun.nio.ch=ALL-UNNAMED"
OPENS="$OPENS --add-opens java.base/java.text=ALL-UNNAMED"

if [ "$#" -gt 0 ]; then
  CLASSES="$*"
else
  CLASSES="app.lista.reader.ListaTtsStartTest app.lista.reader.ListaBackupTest"
  CLASSES="$CLASSES app.lista.reader.ListaPdfTest app.lista.reader.ListaTranscriptTest"
  CLASSES="$CLASSES app.lista.reader.ListaFlowTest"
  CLASSES="$CLASSES app.lista.reader.ListaSynthTextTest"
fi
# shellcheck disable=SC2086
exec env MALLOC_ARENA_MAX=2 java -Xmx400m $OPENS -Djava.awt.headless=true \
  -cp "$CP" org.junit.runner.JUnitCore $CLASSES
