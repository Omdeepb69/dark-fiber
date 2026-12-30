# How it is built

Kotlin and Jetpack Compose (foundation and ui only, no Material). One activity, no services, no permissions, no network.

`app/src/main/java/dev/darkfiber/`

| File | What it does |
|---|---|
| `core/Content.kt` | Parses the text files in `assets/content` into a `Library` |
| `core/Learner.kt` | What you know, when a question returns, what comes next |
| `core/PyParse.kt`, `core/Py.kt` | The Python subset, with a limit on steps |
| `core/Design.kt` | Reads and writes Covise's `system.yaml`, and Covise's design rules that apply here |
| `core/Bench.kt` | A discrete-event simulation of a design under load and faults |
| `core/SimLogic.kt` | The logic behind the small simulations in lessons |
| `ui/` | Screens. `State.kt` holds the app's state, `Theme.kt` the strands and type |

`core` does not use Android, so its tests run on any JVM in seconds.

## Decisions

**Progress is a log.** Every answer is one line added to a file. What you know is computed from it at the start. Backups are that file, and two of them can be merged without conflict.

**Four signals for each idea.** An answer from memory says little about whether you can run the thing. Recall, Reason, Build and Operate are kept apart, and fade with time.

**Reading stops at questions.** What follows a question stays hidden until you have answered. The options are shown in an order that depends only on the question.

**The bench is compared with Covise.** `tools/check-yaml.mts` puts every starting design and solution through Covise's own parser and rules.

## Tests

| Command | What it checks |
|---|---|
| `tools/core.sh PyTest ContentTest LearnerTest SimTest BenchTest` | The core, all content, every mission's solution, a learner who finishes everything |
| `tools/ui.sh '*FlowTest*'` | The app used by tapping and typing |
| `tools/shots.sh <folder> all light dark small tablet landscape` | Pictures of all screens |
| `tools/device.py out` | The installed app on an emulator or phone: reading, typing, rotating, restarting, random taps |
| `tools/tasks.py` | All solutions, in real Python, against the same checks |
| `tools/options.py 1.35` | Questions whose right option gives itself away by its length |
