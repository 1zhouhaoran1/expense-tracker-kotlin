# Project record

A weekly record of decisions, task allocation and the state of each toolchain
component, as required by section 5 of the brief. Entries are added as work
happens, not written up after completion.

## Week 2 — Repository and branching model

- **Decision:** Git with a `main`-is-green policy and `feature/*` branches
  merged through pull requests. Reason: the brief assesses whether a reviewer
  can follow the history; a linear single-commit upload would be undocumented.
- **Decision:** Domain chosen = expense tracker with categories and monthly
  totals. Reason: it naturally exercises a category hierarchy and a monthly
  aggregation index, satisfying the "two non-trivial data structures" rule.
- **State:** branching model documented in `BRANCHING.md`.

## Week 3 — Build baseline

- **Decision:** Gradle 8.10.2 with the wrapper committed; Kotlin 2.1.20,
  JUnit 5.11.4 and detekt 1.23.8 pinned in `gradle/libs.versions.toml`.
  Reason: `./gradlew build` must succeed from a clean clone on a lab machine,
  and unpinned versions would make that non-reproducible.
- **Decision:** JaCoCo 0.8.12 with a 60% instruction-coverage gate attached to
  `check`. Reason: coverage should be a build condition, not a manual report.
- **Issue:** the environment used for development has no preinstalled JDK; a
  portable JDK 21 was downloaded and `JAVA_HOME` set for local verification.
  The lab machine only needs a JDK 21 and network access on first build.
- **State:** reproducible clean-clone build verified.

## Week 4 — Domain model, CLI and persistence

- **Decision:** `Money` stores integer cents. Reason: exact decimal arithmetic
  for currency; `Double` would introduce rounding errors.
- **Decision:** categories modelled as a tree (`CategoryTree`), monthly
  aggregation as a sorted `TreeMap` index (`MonthlyIndex`). Reason: these answer
  descendant filtering, parent roll-up and range queries efficiently — a flat
  list would require repeated full scans.
- **Decision:** persistence uses an escaped pipe-delimited format with atomic
  writes. Reason: no extra runtime dependency, and a crash cannot leave a
  half-written data file.
- **State:** working CLI with `add`, `list`, `report`, `category`, `categories`,
  `help`.

## Week 5 — Tests, coverage and static analysis

- **Decision:** 41 JUnit 5 tests covering money arithmetic, both data
  structures, persistence round-trips, CLI parsing and ledger behaviour.
- **Result:** 72.9% instruction coverage, above the 60% gate.
- **Decision:** detekt with `maxIssues: 0`; four rule families disabled or
  adjusted, each with a recorded justification in `detekt.yml` and the README.
  Reason: the brief requires findings to be triaged and suppressions justified.
- **Bug found and fixed:** `totalsByCategory` originally walked *descendants*,
  so spending in a child category was not rolled up into its parent. Added
  `CategoryTree.lineageOf` and switched the aggregation to walk ancestors.
- **Bug found and fixed:** `CategoryStore.load` inserted categories in file
  order; because save writes alphabetically, `dining|food` appeared before
  `food` and became a root, breaking parent filtering. Rewrote the loader to
  insert ancestors first and added a regression test.
- **State:** `./gradlew detekt` reports 0 findings; `./gradlew build` green.

## Week 6 — Submission and demonstration

- **Deliverables:** PDF exported from `README.md`, repository URL, tag `v1.0.0`.
- **Demonstration plan (10 minutes):**
  1. Show the branching model and walk the commit history (2 min).
  2. Run `./gradlew build` from a clean clone (3 min).
  3. Run `add`, `list` and `report` live, showing persisted data (3 min).
  4. Show the JaCoCo and detekt reports and explain the suppressions (2 min).
- **State:** ready for submission.
