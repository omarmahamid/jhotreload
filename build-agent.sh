#!/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-$HOME/.sdkman/candidates/java/25.0.4-oracle}"
BUILD="$ROOT/build"
ASM_VERSION=9.9.1
ASM="$ROOT/lib/asm-$ASM_VERSION.jar:$ROOT/lib/asm-tree-$ASM_VERSION.jar:$ROOT/lib/asm-analysis-$ASM_VERSION.jar"

mkdir -p "$ROOT/lib"
for ARTIFACT in asm asm-tree asm-analysis asm-commons; do
	JAR="$ROOT/lib/$ARTIFACT-$ASM_VERSION.jar"
	if [ ! -f "$JAR" ]; then
		curl -fsSL -o "$JAR" "https://repo1.maven.org/maven2/org/ow2/asm/$ARTIFACT/$ASM_VERSION/$ARTIFACT-$ASM_VERSION.jar"
	fi
done

rm -rf "$BUILD/agent" "$BUILD/agent-relocated" "$BUILD/tools"
mkdir -p "$BUILD/agent" "$BUILD/agent-relocated" "$BUILD/tools"

"$JDK/bin/javac" --release 17 -Xlint:all -cp "$ASM" -d "$BUILD/agent" "$ROOT"/agent/src/jhotreload/*.java
for BUNDLED in asm asm-tree asm-analysis; do
	(cd "$BUILD/agent" && "$JDK/bin/jar" xf "$ROOT/lib/$BUNDLED-$ASM_VERSION.jar")
done
rm -rf "$BUILD/agent/META-INF" "$BUILD/agent/module-info.class"

"$JDK/bin/javac" -cp "$ASM:$ROOT/lib/asm-commons-$ASM_VERSION.jar" -d "$BUILD/tools" "$ROOT/tools/RelocateAsm.java"
"$JDK/bin/java" -cp "$BUILD/tools:$ASM:$ROOT/lib/asm-commons-$ASM_VERSION.jar" RelocateAsm "$BUILD/agent" "$BUILD/agent-relocated"

printf 'Premain-Class: jhotreload.Agent\nAgent-Class: jhotreload.Agent\nCan-Retransform-Classes: true\n' > "$BUILD/manifest"
"$JDK/bin/jar" cfm "$BUILD/jhotreload-agent.jar.new" "$BUILD/manifest" -C "$BUILD/agent-relocated" .
mv -f "$BUILD/jhotreload-agent.jar.new" "$BUILD/jhotreload-agent.jar"
