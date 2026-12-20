#!/bin/bash
set -euo pipefail

if [ $# -lt 2 ] || [ $# -gt 3 ]; then
	echo "usage: $0 <pid> <classes directory>[:<classes directory>...] [<log file>]"
	exit 2
fi

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-$HOME/.sdkman/candidates/java/25.0.4-oracle}"
AGENT="$ROOT/build/jhotreload-agent.jar"

if [ ! -f "$AGENT" ]; then
	JDK="$JDK" "$ROOT/build-agent.sh"
fi

"$JDK/bin/java" -cp "$AGENT" jhotreload.Attach "$@"
