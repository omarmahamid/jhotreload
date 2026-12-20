#!/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-$HOME/.sdkman/candidates/java/25.0.4-oracle}"
BUILD="$ROOT/build"
ASM_VERSION=9.9.1
ASM="$ROOT/lib/asm-$ASM_VERSION.jar:$ROOT/lib/asm-tree-$ASM_VERSION.jar"

mkdir -p "$ROOT/lib"
for ARTIFACT in asm asm-tree asm-commons; do
	JAR="$ROOT/lib/$ARTIFACT-$ASM_VERSION.jar"
	if [ ! -f "$JAR" ]; then
		curl -fsSL -o "$JAR" "https://repo1.maven.org/maven2/org/ow2/asm/$ARTIFACT/$ASM_VERSION/$ARTIFACT-$ASM_VERSION.jar"
	fi
done

rm -rf "$BUILD/agent" "$BUILD/agent-relocated" "$BUILD/tools"
mkdir -p "$BUILD/agent" "$BUILD/agent-relocated" "$BUILD/tools"

"$JDK/bin/javac" --release 17 -Xlint:all -cp "$ASM" -d "$BUILD/agent" "$ROOT"/agent/src/hotreload/*.java
(cd "$BUILD/agent" && "$JDK/bin/jar" xf "$ROOT/lib/asm-$ASM_VERSION.jar" && "$JDK/bin/jar" xf "$ROOT/lib/asm-tree-$ASM_VERSION.jar" && rm -rf META-INF module-info.class)

"$JDK/bin/javac" -cp "$ASM:$ROOT/lib/asm-commons-$ASM_VERSION.jar" -d "$BUILD/tools" "$ROOT/tools/RelocateAsm.java"
"$JDK/bin/java" -cp "$BUILD/tools:$ASM:$ROOT/lib/asm-commons-$ASM_VERSION.jar" RelocateAsm "$BUILD/agent" "$BUILD/agent-relocated"

printf 'Premain-Class: hotreload.Agent\n' > "$BUILD/manifest"
"$JDK/bin/jar" cfm "$BUILD/hotreload-agent.jar" "$BUILD/manifest" -C "$BUILD/agent-relocated" .
