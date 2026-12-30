# How it is built

Kotlin and Jetpack Compose (foundation and ui only, no Material), and one web page for the canvas. One activity, no services, no permissions, no network.

`app/src/main/java/dev/darkfiber/`

| File | What it does |
|---|---|
| `core/Content.kt` | Parses the text files in `assets/content` into a `Library` |
| `core/Learner.kt` | What you know, when a question returns, what comes next |
| `core/PyParse.kt`, `core/Py.kt` | The Python subset, with a limit on steps |
| `core/Design.kt` | Reads and writes Covise's `system.yaml`, and Covise's design rules that apply here |
| `core/Book.kt` | Which block can call which, what to say about any two, and what the canvas opens with |
| `core/Bench.kt` | A discrete-event simulation of a design under load and faults |
| `core/SimLogic.kt` | The logic behind the small simulations in lessons |
| `ui/BookUi.kt`, `ui/Studio.kt` | The handbook, and the canvas in its web view |
| `ui/` | The other screens. `State.kt` holds the app's state, `Theme.kt` the strands and type |

`core` does not use Android, so its tests run on any JVM in seconds.

## The canvas

`studio/` is TypeScript, bundled by `node studio/build.mjs` together with Covise's own source into `app/src/main/assets/studio`. The build changes four of Covise's files on the way, for a drawing that runs from top to bottom and for the tabs of the phone. It stops when one of the places it changes is no longer there.

| File | What it does |
|---|---|
| `src/world.ts` | The simulated system: replicas, pools, breakers, queues, partitions, sagas, sockets. It reads its rules from the generated files |
| `src/routes.ts` | Finds the routes in the generated code |
| `src/session.ts` | Feeds the simulation into Covise's live store, tells the story of one request, measures and grades |
| `src/inside.ts` | What is in each block right now |
| `src/pairs.ts` | A small design around every allowed connection, run healthy and broken. `node run.mjs pairs.ts <links.tsv>` writes the data for the handbook |
| `src/host.ts`, `src/phone.tsx`, `src/parts.tsx` | What VS Code does on the computer, and the phone's own controls |
| `src/shell.ts` | What the page and the app say to each other |
| `test.ts`, `walk.mjs` | Behaviour of the simulation, and the page used by touch in a real browser |

The page is served to the web view under an address that does not exist, straight from the app. It cannot load anything else.

## Decisions

**The simulator is checked against real containers.** The first project was run with Docker. There a dead copy of a service costs a few visitors a 504 after two seconds, because the gateway only asks for the list of copies every five. The simulator did better than that at first, and was corrected.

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
