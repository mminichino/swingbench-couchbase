#!/usr/bin/env bash
# Forward all CLI args to a Swingbench Gradle JavaExec task via --args.
# Usage: ./bin/charbench -c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
TASK="${1:?task name required}"
shift
exec ./gradlew "$TASK" --console=plain --args="$*"
