<p align="center"><img src="docs/images/logo.svg" width="120" alt="The Dark Fiber icon: the cross-section of a cable with twelve coloured fibres. One of them is still dark."></p>

<h1 align="center">Dark Fiber</h1>

<p align="center">An Android app that teaches system design, from the memory of one machine<br>to running services on several continents. You decide first, then you are told.</p>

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
  <img src="docs/images/now.png" width="24%" alt="The Now screen: the next lesson in large type, and a plan for the 25 minutes you have">
  <img src="docs/images/cable.png" width="24%" alt="The Cable screen: twelve coloured fibres hang in the dark, lit as far as you have learned">
  <img src="docs/images/question.png" width="24%" alt="A lesson that stopped at a question, now answered, with a reason under each option">
  <img src="docs/images/bench.png" width="24%" alt="The bench: a system of six blocks under load, with rate, latency and errors below">
</p>

Dark fiber is cable that is already in the ground and has never been lit. The app lays out the whole field as such a cable: twelve strands, in the colours and order that real fibre cables use. What you have learned glows, and it dims if you stop using it.

It works offline. There is no account, no advertising and no tracking, and the app does not ask for internet access.

## Contents

- [Install](#install)
- [How it teaches](#how-it-teaches)
- [What is inside](#what-is-inside)
- [What you learn](#what-you-learn)
- [Covise](#covise)
- [Know before you trust it](#know-before-you-trust-it)
- [Build it yourself](#build-it-yourself)
- [Contribute](#contribute)
- [License](#license)

## Install

1. On a phone or tablet with Android 8.0 or newer, open the [latest release](https://github.com/Omdeepb69/dark-fiber/releases/latest) and download `dark-fiber-<version>.apk`.
2. Open the file. Android asks once whether you allow installs from this source.

From a computer: `adb install dark-fiber-<version>.apk`. The release also has a `SHA256SUMS` file to compare the download with.

New versions install over the old one and keep your progress. Under **You** you can back up everything as one text file.

## How it teaches

**You answer before you read on.** A lesson stops at each question, and what follows stays hidden until you commit to an answer. Wrong options are mistakes that sensible engineers make, and each one says what is wrong with it.

**You break things.** The bench draws a system from real building blocks and puts it under load. Crash a replica, pause a database, raise the traffic, and watch which part gives out first.

**You write the algorithms.** An LRU cache, consistent hashing, a token bucket, Raft's vote. The code runs and is checked on the phone.

**It keeps four kinds of knowing apart.** You may remember what a quorum is and still be unable to run one when a machine dies. Recall, Reason, Build and Operate are measured separately for each idea, and fade with time.

**It plans for the time you have.** Say 10, 25, 45 or 90 minutes. The app mixes questions you are about to forget with new lessons, code and missions, and says why it chose each one. Repetition is scheduled with [FSRS](https://github.com/open-spaced-repetition).

<p align="center"><img src="docs/images/simulations.png" width="100%" alt="Four simulations: a retry storm that outlives its outage, keys on a hash ring, a Raft cluster electing a leader, and tail latency across a hundred servers"></p>

<p align="center"><sub>Four of the 30 simulations inside lessons: a retry storm, consistent hashing, Raft, and tail latency.</sub></p>

## What is inside

| | |
|---|---|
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

## Covise

[Covise](https://github.com/Omdeepb69/CoVise) is a system design studio for VS Code: you draw a system, and it generates, runs and benchmarks the real one. Dark Fiber is its companion for the phone.

- A strand of lessons takes you from your first drawing to breaking a running system, and also says where Covise stops and what to use instead.
- The bench uses the 21 blocks of Covise 0.1.4 and applies those of its design rules that fit.
- A design from the bench is a real `system.yaml`. Share it, open it in VS Code, and run it with real containers.

You do not need Covise to use the app.

## Know before you trust it

- **The bench is a model.** It shows which part gives out first and why. Its numbers are not a benchmark of your hardware. The assumptions are listed in the app under More.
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

The app is Kotlin and Jetpack Compose, with no other libraries at runtime than AndroidX and Kotlin's own. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains the parts and the decisions behind them.

### Release a new version

1. Change `versionName` in `app/build.gradle.kts`.
2. Describe what is new in `docs/releases/v<version>.md`. This is optional.
3. Commit, and push a tag with the same number: `git tag v1.1.0 && git push origin main v1.1.0`

GitHub then runs all tests, uses the app on two emulated phones, builds and signs the APK, and publishes it with its checksum.

## Contribute

All lessons are plain text in [`app/src/main/assets/content`](app/src/main/assets/content). [docs/CONTENT.md](docs/CONTENT.md) shows the format and the rules, and `./gradlew :app:testDebugUnitTest` finds broken links, unknown sources and code that does not run.

## License

[MIT](LICENSE). The typefaces Archivo, Literata and M PLUS Code Latin are included under the SIL Open Font License; see [docs/licenses](docs/licenses).
