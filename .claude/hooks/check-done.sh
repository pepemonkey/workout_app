#!/usr/bin/env bash
# Stop hook: Claude can't finish a turn while the build or unit tests fail.
# After 5 blocked stops in a row it lets Claude stop, so a stuck run can't loop forever.
set -u
cat >/dev/null  # hook input JSON (unused)
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0

[ -x ./gradlew ] || exit 0  # nothing to check before the project exists

counter=.claude/hooks/.stop-blocks

if out=$(./gradlew assembleDebug test --console=plain -q 2>&1); then
  rm -f "$counter"
  exit 0
fi

n=$(( $(cat "$counter" 2>/dev/null || echo 0) + 1 ))
echo "$n" > "$counter"

if [ "$n" -gt 5 ]; then
  rm -f "$counter"
  exit 0  # give up; run.sh sees the failing gate and stops
fi

{
  echo "The gate failed (./gradlew assembleDebug test), so you can't stop yet. Fix it. Last 60 lines:"
  echo "$out" | tail -n 60
} >&2
exit 2
