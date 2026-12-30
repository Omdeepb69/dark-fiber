<p align="center"><img src="docs/images/logo.svg" width="120" alt="The Dark Fiber icon: the cross-section of a cable with twelve coloured fibres. One of them is still dark."></p>

<h1 align="center">Dark Fiber</h1>

<p align="center">A handbook for <a href="https://github.com/Omdeepb69/CoVise">Covise</a> and for system design, on Android.<br>Read what a block does, connect it to others, press Run, and follow a request through the system.</p>

<p align="center">
  <a href="https://github.com/Omdeepb69/dark-fiber/releases/latest"><b>Download the APK</b></a> ·
  <a href="#what-you-learn">Curriculum</a> ·
  <a href="docs/ARCHITECTURE.md">How it is built</a> ·
  <a href="docs/CONTENT.md">Writing content</a>
</p>

<p align="center">
  <a href="https://github.com/Omdeepb69/dark-fiber/actions/workflows/check.yml"><img src="https://github.com/Omdeepb69/dark-fiber/actions/workflows/check.yml/badge.svg" alt="Check"></a>
  <a href="https://github.com/Omdeepb69/dark-fiber/releases/latest"><img src="https://img.shields.io/github/v/release/Omdeepb69/dark-fiber" alt="Latest release"></a>
</p>

<p align="center">
  <img src="docs/images/handbook.png" width="24%" alt="The first page asks: can the FastAPI service call Apache Kafka? Both names can be changed, and the answer stands below">
  <img src="docs/images/node.png" width="24%" alt="The page of the background worker: what it does, what it takes in and what it gives back">
  <img src="docs/images/canvas.png" width="24%" alt="Covise's canvas on a phone, with a running system: request rates and times stand on every block and connection">
  <img src="docs/images/follow.png" width="24%" alt="One request, step by step: the gateway is lit, and a sentence below says what happens there">
</p>

It works offline. There is no account, no advertising and no tracking, and the app does not ask for internet access.

## Contents

- [Install](#install)
- [The handbook](#the-handbook)
- [The canvas](#the-canvas)
- [How the theory teaches](#how-the-theory-teaches)
- [What is inside](#what-is-inside)
- [What you learn](#what-you-learn)
- [Know before you trust it](#know-before-you-trust-it)
- [Build it yourself](#build-it-yourself)
- [Contribute](#contribute)
- [License](#license)

## Install

1. On a phone or tablet with Android 8.0 or newer, open the [latest release](https://github.com/Omdeepb69/dark-fiber/releases/latest) and download `dark-fiber-<version>.apk`.
2. Open the file. Android asks once whether you allow installs from this source.

From a computer: `adb install dark-fiber-<version>.apk`. The release also has a `SHA256SUMS` file to compare the download with.

New versions install over the old one and keep your progress. Under **You** you can back up everything as one text file.

The canvas needs Android System WebView 111 or newer. Phones get it through the app store.

## The handbook

Nothing in it is locked.

- **Every block has a page.** What it is for, what it takes in, what it gives back, who can connect to it, what it can connect to, what Covise writes for it, every setting, what goes wrong, and when to leave it out. Then a few questions.
- **Any two blocks can be asked about.** All 441 pairs have an answer. For the 82 that can be drawn, you see what travels between them, the generated code, the settings of the connection, and what happens when the other side stops. For the others you see why not, and what to put in between.
- **Every tool of Covise has a page**, from drawing to the AI agent, with all 37 checks of the design review.
- **Your first system** is a project from an empty canvas to real containers, with three accidents on the way. The outputs in it come from a real run. The app checks your drawing, or a `system.yaml` from your computer.

<p align="center">
  <img src="docs/images/joined.png" width="24%" alt="FastAPI service and PostgreSQL: what travels, what happens when the database stops, and the code Covise writes">
  <img src="docs/images/unjoined.png" width="24%" alt="The gateway cannot call the database. The page suggests what to put between them">
  <img src="docs/images/inside.png" width="24%" alt="Inside the database while the system runs: its rows and its open connections">
  <img src="docs/images/break.png" width="24%" alt="Breaking the system: crash, stop, pause, delay or loss">
</p>

## The canvas

It is Covise's own: the same code draws it, decides which connections are allowed, runs the design review, generates the files and shows the live numbers. The app adds a layout for a phone, and a simulator in place of Docker.

- Drag blocks in, and drag from one to another. The blocks that can be reached light up, and a refused connection says why.
- Run it. Requests move through the drawing. Send one yourself and follow it step by step, or let traffic run.
- Look inside any block while it works: rows, keys, queues, partitions, sockets, connections in use.
- Crash, stop or pause a block, slow a connection down, and see who notices.
- Measure how much the design takes, and compare that with Covise's prediction.
- Take Covise's challenges, or one of its interview questions.
- Read every file Covise would generate. Share the design as `system.yaml`, open it in VS Code, and run it with real containers.

## How the theory teaches

Behind the handbook is a course on the whole field, laid out as a cable with twelve strands. What you have learned glows, and it dims if you stop using it.

**You answer before you read on.** A lesson stops at each question, and what follows stays hidden until you commit to an answer. Wrong options are mistakes that sensible engineers make, and each one says what is wrong with it.

**You break things.** A mission gives you a system that is about to fail, a goal, and real load. Crash a replica, pause a database, raise the traffic, and watch which part gives out first.

**You write the algorithms.** An LRU cache, consistent hashing, a token bucket, Raft's vote. The code runs and is checked on the phone.

**It keeps four kinds of knowing apart.** You may remember what a quorum is and still be unable to run one when a machine dies. Recall, Reason, Build and Operate are measured separately for each idea, and fade with time.

**It plans for the time you have.** Say 10, 25, 45 or 90 minutes. The app mixes questions you are about to forget with new lessons, code and missions, and says why it chose each one. Repetition is scheduled with [FSRS](https://github.com/open-spaced-repetition).

<p align="center">
  <img src="docs/images/theory.png" width="24%" alt="The Theory screen: twelve coloured fibres hang in the dark, lit as far as you have learned">
  <img src="docs/images/question.png" width="24%" alt="A lesson that stopped at a question, now answered, with a reason under each option">
</p>

<p align="center"><img src="docs/images/simulations.png" width="100%" alt="Four simulations: a retry storm that outlives its outage, keys on a hash ring, a Raft cluster electing a leader, and tail latency across a hundred servers"></p>

<p align="center"><sub>Four of the 30 simulations inside lessons: a retry storm, consistent hashing, Raft, and tail latency.</sub></p>

## What is inside

| | |
|---|---|
| **21 blocks, 82 connections** | A page for each, tried out on the canvas |
| **13 pages on Covise's tools** | From drawing to the AI agent |
| **79 lessons** | 12 strands, about ten minutes each |
| **38 research papers** | From Lamport's clocks (1978) to serving language models. The problem, what people did before, the idea, assumptions, limits, exercises and a link to the paper |
| **16 real systems** | A feed, video, chat, payments, a CDN and more. You choose first, then see what the engineers did and why |
| **9 outages** | From published post-mortems. You are on call while the clock runs |
| **31 interview questions** | From "type an address, press Enter" to staff level, with follow-ups and what a strong answer covers |
| **41 coding tasks** | Run and checked on the phone, with hints and a solution |
| **15 missions** | A system that is about to fail, a goal, and real load |
| **22 kinds of estimate** | New numbers each time |
| **30 simulations** | B-trees, cache eviction, isolation levels, congestion control, CRDTs, error budgets … |
| **154 ideas** | Each linked to the ideas it builds on, and searchable |

<p align="center">
  <img src="docs/images/paper.png" width="24%" alt="The Raft paper, taken apart: the idea in a few lines, then who leads">
  <img src="docs/images/outage.png" width="24%" alt="An outage: GitHub's 43 seconds in October 2018, with a diagram that changes step by step">
  <img src="docs/images/code.png" width="24%" alt="An LRU cache written in Python in the app's editor">
  <img src="docs/images/mission.png" width="24%" alt="A mission passed: the design kept its error rate and latency while a replica was down">
</p>

## What you learn

| Strand | | Includes |
|---|---|---|
| 🔵 1 | One machine | Memory and latency, scheduling, durable writes, event loops, Amdahl's law |
| 🟠 2 | The wire | Distance, TCP, congestion control, DNS, HTTP, TLS, load balancing |
| 🟢 3 | Covise | Drawing a system, running it, tracing, reviewing, benchmarking and breaking it |
| 🟤 4 | Storage engines | B-trees, write-ahead logs, LSM trees, isolation, query plans, choosing a database, search and vectors |
| 🩶 5 | Load | Queueing, percentiles, races, connection pools, scaling out, estimation |
| ⚪ 6 | Contracts | API design, idempotency, webhooks and sockets, rate limits, identity, security |
| 🔴 7 | Failure | Timeouts, retries, circuit breakers, tail latency, redundancy, chaos testing |
| ⚫ 8 | Copies | Caching and invalidation, replicas, CDNs, read models, Bloom filters and sketches |
| 🟡 9 | Messages | Queues, delivery guarantees, logs, the outbox, events, stream processing |
| 🟣 10 | Agreement | Clocks, consistency, CAP, quorums, Raft, leases and fencing, gossip and CRDTs |
| 🩷 11 | Splitting | Sharding, consistent hashing, distributed transactions, ids, geographic data |
| 🩵 12 | Production | Objectives, observability, rollouts, Kubernetes, regions, cost, serving language models, post-mortems |

New to all this? Start at the first lesson. Not new? **Find my level** asks a few questions for each strand and lights what you already know.

<p align="center">
  <img src="docs/images/papers.png" width="24%" alt="The papers on a timeline from 1978, with what builds on what">
  <img src="docs/images/interview.png" width="24%" alt="An interview that grows from one server to a million users">
  <img src="docs/images/knowledge.png" width="24%" alt="What you hold: signal for each strand and for each kind of knowing">
  <img src="docs/images/dark.png" width="24%" alt="A lesson in dark mode">
</p>

## Know before you trust it

- **The running system is simulated.** A phone has no Docker. The simulator reads the files that Covise generates, and follows their routes, pools, timeouts, limits, queues and retries. The speeds are assumed, so compare designs with each other and do not read the numbers as benchmarks.
- **Some routes on the canvas are examples.** Covise's starter code does not use MongoDB, Elasticsearch, Cassandra, Qdrant or a read replica. The app adds routes that do, and marks them as examples.
- **It follows Covise 0.1.4 and what comes right after it.** Three blocks, Elasticsearch, Cassandra and Qdrant, may be newer than the Covise you have installed.
- **The Python is a subset**, made for this app: no files, no network, no `async`, `with` or `match`. An endless loop is stopped.
- **The interview questions are original practice.** None is presented as leaked. Four follow Covise's own interview mode, and are marked.
- **Sources are cited where they are used.** Lessons say whether something is established, a rule of thumb or disputed. If you find a mistake, please [open an issue](https://github.com/Omdeepb69/dark-fiber/issues) with a source.
- **Review intervals use FSRS 4.5 with its default weights.** They are not fitted to you.
- **Tested on emulated phones** with Android 8 and Android 15 before every release, the second with large text.

## Build it yourself

You need JDK 17 or newer and the Android SDK with platform 36. Put `sdk.dir=/path/to/Android/Sdk` into `local.properties`, or set `ANDROID_HOME`.

```
./gradlew :app:assembleRelease       # the APK lands in app/build/outputs/apk/release
./gradlew :app:testDebugUnitTest     # content, learner, Python, simulations, screens, whole flows
./gradlew :app:lintDebug             # calls that older Android versions do not have
python3 tools/tasks.py               # every coding task's solution in real Python
python3 tools/device.py out          # uses the installed app on an emulator. Erases its progress
```

Without a key in `signing/`, your build is signed with your own debug key. Android then refuses to install it over a downloaded release, so uninstall that first. Back up your progress before you do.

The app is Kotlin and Jetpack Compose. The canvas is a web page inside the app, made from Covise's source and the TypeScript in [`studio`](studio). The finished bundle is part of this repository, so you only need `node studio/build.mjs` and a checkout of Covise when you change it. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains the parts and the decisions behind them.

### Release a new version

1. Change `versionName` in `app/build.gradle.kts`.
2. Describe what is new in `docs/releases/v<version>.md`. This is optional.
3. Commit, and push a tag with the same number: `git tag v1.1.0 && git push origin main v1.1.0`

GitHub then runs all tests, uses the app on two emulated phones, builds and signs the APK, and publishes it with its checksum.

## Contribute

All lessons are plain text in [`app/src/main/assets/content`](app/src/main/assets/content). [docs/CONTENT.md](docs/CONTENT.md) shows the format and the rules, and `./gradlew :app:testDebugUnitTest` finds broken links, unknown sources and code that does not run.

## License

[MIT](LICENSE). The typefaces Archivo, Literata and M PLUS Code Latin are included under the SIL Open Font License; see [docs/licenses](docs/licenses). The canvas contains Covise and the packages it uses, all under MIT or ISC licences; they are listed in [licences.txt](app/src/main/assets/studio/licences.txt).
