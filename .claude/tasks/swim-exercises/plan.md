# swim-exercises

- Type: feat · Branch: `feat/swim-exercises` · Base: `d46d461` · Started: 2026-12-01
- Status: IMPLEMENTING

## Request
"Rather than just weight and cardio, I want to add swim as well to support swim workouts. It should have number of times, and intervals 1:40 for example."

Planning answers:
- Each swim exercise has a distance per rep in **yards** (e.g. 10 × 100 yd @ 1:40).
- Logged as **one entry**, like cardio: a target line + one checkbox, with editable "did" count and interval.
- Each swim block is its own exercise row in the routine ("Warmup freestyle", "Freestyle kick", ...). No nested blocks.

## Behaviour
- Routine editor: a third kind chip **Swim** next to Weights and Cardio. A swim exercise has three steppers: **Count** (reps, ±1, min 0), **Yards** (per rep, ±25, min 0) and **Interval** (time, ±5 s, typed as `1:40` or bare minutes `2`). Switching to Swim sets target sets to 1. A locked (read-only) swim row reads `Swim · 10 × 100 yd @ 1:40`.
- Target text: `10 × 100 yd @ 1:40`. Zero yards is left out (`10 @ 1:40`); zero interval is left out (`10 × 100 yd`).
- Session screen: a swim exercise shows `Target: 10 × 100 yd @ 1:40` with a checkbox, then a **Did count** stepper and a **Did interval** stepper. Placeholders show the target. No add/remove set.
- Checking an empty swim entry fills count and interval from the target. Values already entered are kept. Clearing a field sets it back to "not logged".
- Did text (Finish, History): `9 @ 1:45`, with `—` for a missing part; `—` if nothing is logged.
- Finish screen "Next time" for swim: Count, Yards and Interval steppers. Save writes them to the exercise; sets stay 1. "Checked" / "Not checked" like cardio.
- History detail shows swim via the shared SetText (target once, did per entry).
- Existing data is untouched: weights and cardio exercises get zero swim values.

## Approach
- `ExerciseKind` gains `SWIM`. A new `domain/model/Swim.kt` object holds the swim steps and formatting (`YARDS_STEP = 25`, `INTERVAL_STEP_SEC = 5`, `normalizeYards`, `formatYardsWithUnit`, `formatTarget`). Interval parsing and field text reuse `Cardio.parseTime` / `Cardio.formatTimeField` / `Cardio.formatTime` (they round-trip while typing).
- Swim count reuses the existing `targetReps` (exercise, set) and `reps` (set, logged). New fields: exercise `targetIntervalSec`, `targetYards`; session set `targetIntervalSec`, `targetYards`, `intervalSec` (nullable, logged). Yards are only a target (not logged per session).
- Schema v5: `MIGRATION_4_5` with plain `ADD COLUMN`s (defaults 0, `intervalSec` nullable), exported `5.json`, migration test 4→5.
- Repository: swim is a single entry like cardio (start creates 1 set; addSet/removeSet rejected; finish keeps targetSets). New `SessionRepository.updateSetInterval`, `LoggedField.INTERVAL`, `NextTarget.intervalSec/yards`.
- UI: editor, session and finish screens and their ViewModels get swim branches mirroring cardio.

## Out of scope
- Meters / pool-length settings, per-rep logging, nested blocks, stroke type field (use the exercise name), swim in the seed file.

## Acceptance criteria
- [ ] `ExerciseKind.SWIM` exists; `Swim` formatting matches the Behaviour examples (unit tests).
- [ ] Schema v5 with `MIGRATION_4_5`, `5.json` committed, migration test builds a real v4 DB and checks data survives with zero swim defaults.
- [ ] Routine repository saves and loads swim targets; swim always has targetSets 1.
- [ ] Starting a session copies swim targets into one entry; checking fills count + interval; interval update/clear works; add/remove set rejected for swim; finish writes swim next targets.
- [ ] Editor, Session and Finish ViewModels handle swim (Turbine tests); screens render swim controls.
- [ ] Gate green; no existing test weakened.

## Tasks
| # | Task | Depends on |
|---|------|-----------|
| 01 | Swim domain model and text | n/a |
| 02 | Schema v5, entities, mappers, routine repository | 01 |
| 03 | Session repository swim support | 02 |
| 04 | Routine editor swim | 03 |
| 05 | Session screen swim | 03 |
| 06 | Finish screen swim | 03 |

## CLAUDE.md changes
Opening paragraph mentions weights, cardio and swim exercises. Data rules: swim yards are whole yards and intervals whole seconds; their formatting lives in `domain/model/Swim`.
