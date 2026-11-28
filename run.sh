#!/usr/bin/env bash
# Runs M0-M4 unattended, one fresh Claude Code session per milestone.
# Re-running skips milestones that are already committed.
# Optional: export NTFY_TOPIC=<your topic> to get a push notification when it stops.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p .agent-logs

notify() {
  echo ">> $1"
  if [ -n "${NTFY_TOPIC:-}" ]; then
    curl -fsS -d "$1" "https://ntfy.sh/$NTFY_TOPIC" >/dev/null || true
  fi
}

done_already() { git log --format=%s | grep -q "^$1: "; }

milestones="M0 M1 M2 M3 M4"

[ -f SPEC.md ] || { echo "SPEC.md missing"; exit 1; }

for m in $milestones; do
  if done_already "$m"; then echo "$m already done, skipping"; continue; fi
  [ -f NEEDS_HUMAN.md ] && { notify "Blocked: see NEEDS_HUMAN.md"; exit 1; }

  echo "=== $m ==="
  claude -p "Build milestone $m. Follow CLAUDE.md exactly: implement, pass the gate, commit, get a PASS from the spec-reviewer subagent, update PROGRESS.md." \
    --permission-mode acceptEdits \
    2>&1 | tee ".agent-logs/$m.log"

  if [ -f NEEDS_HUMAN.md ]; then notify "$m blocked: see NEEDS_HUMAN.md"; exit 1; fi
  if ! done_already "$m"; then notify "$m did not finish: see .agent-logs/$m.log"; exit 1; fi
  if ! ./gradlew assembleDebug test --console=plain -q >/dev/null 2>&1; then
    notify "$m committed but the gate fails: check it"; exit 1
  fi
  notify "$m done"
done

notify "v0 finished: all milestones done"
