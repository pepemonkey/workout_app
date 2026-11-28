# Workout tracker: agent instructions

`SPEC.md` is the source of truth. Read it in full before every milestone. Never edit it.
`PROGRESS.md` is your log. Create it if missing, and read it at the start of every run.

You run unattended. Nobody will answer questions mid-run.

## One milestone per run

You are told which milestone to build (M0 to M4, defined in SPEC.md → Milestones). Build that milestone only.

1. Record the base: `git rev-parse HEAD`. You will pass it to the reviewer.
2. Implement the milestone exactly as SPEC.md describes. Nothing from later milestones, and nothing outside Scope.
3. Gate: `./gradlew assembleDebug test` must pass. Fix failures until it does.
4. Commit with the subject `M<n>: <milestone title>`, e.g. `M1: Data layer`.
5. Review: invoke the `spec-reviewer` subagent with the milestone id and the base SHA.
6. If the verdict is BLOCKING, fix every blocking item, re-run the gate, commit as `M<n>: review fixes`, and review again. Allow at most 3 review rounds.
7. When the verdict is PASS, update PROGRESS.md and commit it, then stop.

## When stuck

- **Spec unclear:** choose the most conservative reading that is consistent with SPEC.md. Log it under "Decisions" in PROGRESS.md and keep going.
- **Blocked:** if you need a dependency not listed in Tech stack, the spec contradicts itself in a way that matters, or the reviewer still reports BLOCKING after 3 rounds, do this:
  1. Write `NEEDS_HUMAN.md`, saying what is blocked, why, and the options you see.
  2. Commit it.
  3. Stop.

## Never

- Edit `SPEC.md` or anything under `.claude/`
- Add a dependency that isn't in SPEC.md → Tech stack
- Skip, `@Ignore`, delete or weaken a test to make the gate pass
- Add the `INTERNET` permission, or any network code
- Use `git push`, rewrite history (`rebase`, `reset --hard`, `commit --amend` on earlier milestones), or force anything
- Use destructive Room migrations

## PROGRESS.md format

```
## M<n>: <title>: done <date>
- Commits: <short shas>
- Review rounds: <count>; final verdict PASS
- Decisions: <spec readings you chose, or "none">
- Non-blocking reviewer notes: <list, or "none">
```

## Commands

- Build: `./gradlew assembleDebug`
- Unit tests: `./gradlew test`
- Do not run `installDebug` or anything that needs a device or emulator. Manual testing happens later in Android Studio.
