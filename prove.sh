#!/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-$HOME/.sdkman/candidates/java/25.0.4-oracle}"
BUILD="$ROOT/build"
LOG="$BUILD/run.log"

rm -rf "$BUILD/classes"
mkdir -p "$BUILD/classes"
JDK="$JDK" "$ROOT/build-agent.sh"

"$JDK/bin/javac" -d "$BUILD/classes" "$ROOT"/demo/v1/demo/*.java

"$JDK/bin/java" "-javaagent:$BUILD/hotreload-agent.jar=watch=$BUILD/classes" \
	-cp "$BUILD/classes" demo.App > "$LOG" 2>&1 &
APP=$!
trap 'kill $APP 2>/dev/null || true' EXIT

sleep 2
echo "--- recompiling v2 over the running JVM (pid $APP)" >> "$LOG"
"$JDK/bin/javac" -d "$BUILD/classes" "$ROOT"/demo/v2/demo/*.java
sleep 3

if ! kill -0 $APP 2>/dev/null; then
	cat "$LOG"
	echo "FAILED: the JVM died"
	exit 1
fi
kill $APP
trap - EXIT
wait $APP 2>/dev/null || true

cat "$LOG"
echo "==="
"$JDK/bin/java" -version 2>&1 | head -1

expect() {
	if grep -Eq "$1" "$LOG"; then
		echo "PASS  $2"
	else
		echo "FAIL  $2   (no line matches: $1)"
		FAILED=1
	fi
}

FAILED=0
expect '^v1 hello ada greetings=1$' 'v1 code ran first'
expect '^v2 hello ada greetings=[0-9]+ style=plain before=null \| \[ada! shouts=1/1\] #reloaded$' 'added method, instance field, static field, lambda and new class are live'
expect '^v2 hello ada greetings=[0-9]+ style=plain before=\[ada! shouts=1/1\] ' 'added object field keeps its value between calls'
expect '^V2 HELLO GRACE GREETINGS=[0-9]+ STYLE=LOUD BEFORE=NULL \| \[GRACE! SHOUTS=1/2\] #reloaded$' 'subclass overrides of an added and an existing method are live'

BEFORE=$(grep -E '^v1 hello ada' "$LOG" | tail -1 | sed -E 's/.*greetings=([0-9]+).*/\1/')
AFTER=$(grep -E '^v2 hello ada' "$LOG" | head -1 | sed -E 's/.*greetings=([0-9]+) .*/\1/')
if [ -n "$BEFORE" ] && [ -n "$AFTER" ] && [ "$AFTER" -eq $((BEFORE + 1)) ]; then
	echo "PASS  object state survived the reload (greetings $BEFORE -> $AFTER, same instance)"
else
	echo "FAIL  object state did not carry over (before='$BEFORE' after='$AFTER')"
	FAILED=1
fi
exit $FAILED
