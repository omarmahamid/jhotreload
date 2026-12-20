#!/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-$HOME/.sdkman/candidates/java/25.0.4-oracle}"
BUILD="$ROOT/build"
LOG="$BUILD/run.log"

compile_into_the_watched_directories() {
	rm -rf "$BUILD/stage"
	mkdir -p "$BUILD/stage" "$BUILD/classes/demo" "$BUILD/more-classes/demo"
	"$JDK/bin/javac" -d "$BUILD/stage" "$@"
	for FILE in "$BUILD/stage"/demo/*.class; do
		case "$(basename "$FILE")" in
			Level*|Point*) cp "$FILE" "$BUILD/more-classes/demo/" ;;
			*) cp "$FILE" "$BUILD/classes/demo/" ;;
		esac
	done
}

rm -rf "$BUILD/classes" "$BUILD/more-classes"
JDK="$JDK" "$ROOT/build-agent.sh"

: > "$LOG"
compile_into_the_watched_directories --release 17 "$ROOT"/demo/v1/demo/*.java

"$JDK/bin/java" "-javaagent:$BUILD/jhotreload-agent.jar=watch=$BUILD/classes:$BUILD/more-classes:$BUILD/a-directory-that-does-not-exist" \
	-cp "$BUILD/classes:$BUILD/more-classes" demo.App >> "$LOG" 2>&1 &
APP=$!
trap 'kill $APP 2>/dev/null || true' EXIT

sleep 2
echo "--- recompiling v2 over the running JVM (pid $APP)" >> "$LOG"
compile_into_the_watched_directories "$ROOT"/demo/v2/demo/*.java
sleep 3
echo "--- recompiling v3, which changes what a loaded constructor passes to super(...)" >> "$LOG"
compile_into_the_watched_directories $(ls "$ROOT"/demo/v2/demo/*.java | grep -v GoldBadge) "$ROOT/demo/v3/demo/GoldBadge.java"
sleep 2
echo "--- recompiling v4, which adds an enum constant" >> "$LOG"
compile_into_the_watched_directories $(ls "$ROOT"/demo/v2/demo/*.java | grep -v -e GoldBadge -e Level) "$ROOT/demo/v3/demo/GoldBadge.java" "$ROOT/demo/v4/demo/Level.java"
sleep 2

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

expect '^counter v2 first ticks=[0-9]+ history=1 created=\[LATE\]$' 'added fields run their initializers on an object built before the reload'
expect '^counter v2 LATE ticks=12 history=1 created=\[LATE\]$' 'a changed constructor body and an added constructor that calls this(...) run for new objects'
expect '^badge v2 tin shiny=false \| badge v2 ACE\*\*\* shiny=true$' 'added constructors chained through super(...) of two classes build a new object'
expect '^holder v2 14$' 'an added constructor of an inner class sees its outer object'
expect '^shape v2 area=4\.0 unit=mm label=shape:square 2\.0$' 'interface default body, added default method and added abstract method are live'
expect '^level v2 v2-HIGH weight=10$' 'enum method body and added enum method are live (second watched directory)'
expect '^point v2 1,2! sum=3 Point\[x=1, y=2\]$' 'record method body and added record method are live'

expect '^fresh badge v2 made now shiny=false$' 'a loaded constructor builds new objects before its super(...) arguments change'
expect '^fresh badge v2 made now through the v3 super call shiny=false v3$' 'changed super(...) arguments of a loaded constructor apply to new objects'
expect '^\[jhotreload\] REFUSED demo\.Level needs restart: enum constants changed from \[LOW, HIGH\] to \[LOW, MEDIUM, HIGH\]$' 'a change the JVM cannot take is refused with its reason'
if grep -q 'v4-' "$LOG"; then
	echo "FAIL  part of the refused change went live"
	FAILED=1
else
	echo "PASS  nothing of the refused change went live"
fi
if sed -n '/recompiling v4/,$p' "$LOG" | grep -Eq '^counter v2 first ticks='; then
	echo "PASS  the application kept running on v2 after the refusal"
else
	echo "FAIL  the application stopped answering after the refusal"
	FAILED=1
fi

TICKS_BEFORE=$(grep -E '^counter v1 first' "$LOG" | tail -1 | sed -E 's/.*ticks=([0-9]+).*/\1/')
TICKS_AFTER=$(grep -E '^counter v2 first' "$LOG" | head -1 | sed -E 's/.*ticks=([0-9]+) .*/\1/')
if [ -n "$TICKS_BEFORE" ] && [ -n "$TICKS_AFTER" ] && [ "$TICKS_AFTER" -eq $((TICKS_BEFORE + 2)) ]; then
	echo "PASS  the added field's initial value was used on the old object (ticks $TICKS_BEFORE -> $TICKS_AFTER, step 2)"
else
	echo "FAIL  the old counter did not advance by the added step (before='$TICKS_BEFORE' after='$TICKS_AFTER')"
	FAILED=1
fi

BEFORE=$(grep -E '^v1 hello ada' "$LOG" | tail -1 | sed -E 's/.*greetings=([0-9]+).*/\1/')
AFTER=$(grep -E '^v2 hello ada' "$LOG" | head -1 | sed -E 's/.*greetings=([0-9]+) .*/\1/')
if [ -n "$BEFORE" ] && [ -n "$AFTER" ] && [ "$AFTER" -eq $((BEFORE + 1)) ]; then
	echo "PASS  object state survived the reload (greetings $BEFORE -> $AFTER, same instance)"
else
	echo "FAIL  object state did not carry over (before='$BEFORE' after='$AFTER')"
	FAILED=1
fi

for CASE in "$ROOT"/demo/same-as-plain/*/; do
	NAME="$(basename "$CASE")"
	OUT="$BUILD/same-as-plain/$NAME"
	rm -rf "$OUT"
	mkdir -p "$OUT/classes"
	if ! "$JDK/bin/javac" -nowarn -d "$OUT/classes" "$CASE"t/*.java 2> "$OUT/javac.log"; then
		echo "SKIP  $NAME does not compile on this JDK"
		continue
	fi
	"$JDK/bin/java" -cp "$OUT/classes" t.Main > "$OUT/plain.out" 2>&1 || true
	"$JDK/bin/java" "-javaagent:$BUILD/jhotreload-agent.jar=watch=$OUT/classes" -cp "$OUT/classes" t.Main 2>&1 \
		| grep -v '^\[jhotreload\]' > "$OUT/agent.out" || true
	if cmp -s "$OUT/plain.out" "$OUT/agent.out"; then
		echo "PASS  $NAME behaves as it does without the agent"
	else
		echo "FAIL  $NAME behaves differently under the agent"
		diff "$OUT/plain.out" "$OUT/agent.out" | head -6
		FAILED=1
	fi
done

ORDER="$BUILD/constructor-order"
rm -rf "$ORDER"
mkdir -p "$ORDER/classes" "$ORDER/expected" "$ORDER/stage"
if "$JDK/bin/javac" -nowarn -d "$ORDER/classes" "$ROOT"/demo/constructor-order/v1/t/*.java 2> "$ORDER/javac.log" \
	&& "$JDK/bin/javac" -nowarn -d "$ORDER/expected" "$ROOT"/demo/constructor-order/v2/t/*.java 2>> "$ORDER/javac.log"; then
	"$JDK/bin/java" -cp "$ORDER/expected" t.Main > "$ORDER/expected.out" 2>&1 &
	EXPECTED=$!
	sleep 1
	kill $EXPECTED 2>/dev/null || true
	wait $EXPECTED 2>/dev/null || true
	"$JDK/bin/java" "-javaagent:$BUILD/jhotreload-agent.jar=watch=$ORDER/classes" -cp "$ORDER/classes" t.Main > "$ORDER/reloaded.out" 2>&1 &
	RELOADED=$!
	sleep 1.5
	"$JDK/bin/javac" -nowarn -d "$ORDER/stage" "$ROOT"/demo/constructor-order/v2/t/*.java
	cp -R "$ORDER/stage/." "$ORDER/classes/"
	sleep 2.5
	kill $RELOADED 2>/dev/null || true
	wait $RELOADED 2>/dev/null || true
	if [ -s "$ORDER/expected.out" ] && [ "$(head -1 "$ORDER/expected.out")" = "$(grep -v '^\[jhotreload\]' "$ORDER/reloaded.out" | tail -1)" ]; then
		echo "PASS  reloaded constructors assign and pass what the same code does without the agent"
	else
		echo "FAIL  reloaded constructors differ from plain Java (expected '$(head -1 "$ORDER/expected.out")' got '$(grep -v '^\[jhotreload\]' "$ORDER/reloaded.out" | tail -1)')"
		FAILED=1
	fi
else
	echo "SKIP  constructor-order does not compile on this JDK"
fi

ATTACHED="$BUILD/attached.log"
: > "$ATTACHED"
rm -rf "$BUILD/classes" "$BUILD/more-classes"
compile_into_the_watched_directories --release 17 "$ROOT"/demo/v1/demo/*.java
"$JDK/bin/java" -cp "$BUILD/classes:$BUILD/more-classes" demo.App >> "$ATTACHED" 2>&1 &
APP=$!
trap 'kill $APP 2>/dev/null || true' EXIT
sleep 2
JDK="$JDK" "$ROOT/attach.sh" "$APP" "$BUILD/classes:$BUILD/more-classes" > "$BUILD/attach.out" 2>&1 || cat "$BUILD/attach.out"
sleep 1
compile_into_the_watched_directories "$ROOT"/demo/v2/demo/*.java
sleep 3
ALIVE=no
if kill -0 $APP 2>/dev/null; then
	ALIVE=yes
fi
kill $APP 2>/dev/null || true
trap - EXIT
wait $APP 2>/dev/null || true

expect_after_attaching() {
	if grep -Eq "$1" "$ATTACHED"; then
		echo "PASS  attached to a running JVM: $2"
	else
		echo "FAIL  attached to a running JVM: $2   (no line matches: $1)"
		FAILED=1
	fi
}

if [ "$ALIVE" = yes ]; then
	echo "PASS  attached to a running JVM: it kept running"
else
	echo "FAIL  attached to a running JVM: the JVM died"
	FAILED=1
fi
expect_after_attaching '^v1 hello ada greetings=1$' 'it started without the agent'
expect_after_attaching 'classes that were already loaded are now reloadable$' 'loaded classes became reloadable'
expect_after_attaching '^v2 hello ada greetings=[0-9]+ style=plain before=\[ada! shouts=1/1\] ' 'methods, fields and lambdas added later are live and keep state'
expect_after_attaching '^counter v2 first ticks=[0-9]+ history=1 created=\[LATE\]$' 'added fields run their initializers on an old object'
expect_after_attaching '^counter v2 LATE ticks=12 history=1 created=\[LATE\]$' 'constructor bodies and added constructors are live'
expect_after_attaching '^badge v2 tin shiny=false \| badge v2 ACE\*\*\* shiny=true$' 'constructors chained through super(...) are live'
expect_after_attaching '^shape v2 area=4\.0 unit=mm label=shape:square 2\.0$' 'interface changes are live'
expect_after_attaching '^level v2 v2-HIGH weight=10$' 'enum changes are live'
expect_after_attaching '^point v2 1,2! sum=3 Point\[x=1, y=2\]$' 'record changes are live'
exit $FAILED
