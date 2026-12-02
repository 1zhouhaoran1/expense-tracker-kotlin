# Project record

This record documents the decisions, their reasons, and the state of each
toolchain component for this example project. Entries are organised by the
teaching week in which each part of the work belongs.

> **Note for assessors using this as an example:** this repository was produced
> as a worked example in a single working session, so the entries below are a
> consolidated record rather than contemporaneous week-by-week updates. The
> brief requires a live weekly record for a real submission; that property
> cannot be created retrospectively. See the final section for the consequence
> and the recommended practice.

## Week 2 — Repository and branching model

- **Decision:** Git with a `main`-is-green policy and `feature/*`, `test/*`,
  `build/*` and `docs/*` branches merged through pull requests. Reason: the
  brief assesses whether a reviewer can follow the history; a single
  end-of-project upload would be undocumented. Six pull requests are recorded
  in this repository and each was merged with a merge commit.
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
- **Issue:** the development environment had no preinstalled JDK; a portable
  JDK 21 was used for local verification. A lab machine only needs JDK 21 and
  network access on the first build.
- **State:** reproducible clean-clone build verified. The wrapper's
  `distributionUrl` points at the official `services.gradle.org` address;
  `README.md` explains the mirror fallback for restricted networks.

## Week 4 — Domain model, CLI and persistence

- **Decision:** `Money` stores integer cents. Reason: exact decimal arithmetic
  for currency; `Double` would introduce rounding errors.
- **Decision:** categories modelled as a tree (`CategoryTree`), monthly
  aggregation as a sorted `TreeMap` index (`MonthlyIndex`). Reason: these
  support descendant filtering, parent roll-up and range queries without
  repeated full scans.
- **Decision:** persistence uses an escaped pipe-delimited format with atomic
  writes. Reason: no extra runtime dependency, and a crash cannot leave a
  half-written data file.
- **State:** working CLI with `add`, `list`, `report`, `category`, `categories`
  and `help`.

## Week 5 — Tests, coverage and static analysis

- **Decision:** 41 JUnit 5 tests covering money arithmetic, both data
  structures, persistence round-trips, CLI parsing and ledger behaviour.
- **Result:** 72.9% instruction coverage, above the 60% gate.
- **Decision:** detekt with `maxIssues: 0`; four rule families disabled or
  adjusted, each with a recorded justification in `detekt.yml` and the README.
  Reason: the brief requires findings to be triaged and suppressions justified.
- **Bug found and fixed:** `totalsByCategory` originally walked descendants,
  so spending in a child category was not rolled up into its parent. Added
  `CategoryTree.lineageOf` and switched the aggregation to walk ancestors.
- **Bug found and fixed:** `CategoryStore.load` inserted categories in file
  order; because save writes alphabetically, `dining|food` appeared before
  `food` and became a root, breaking parent filtering. Rewrote the loader to
  insert ancestors first and added a regression test.
- **State:** `./gradlew detekt` reports 0 findings; `./gradlew build` green.

## Week 6 — Submission and demonstration

- **Deliverables:** PDF exported from `README.md`, repository URL, tag `v1.0.0`
  and the matching GitHub Release.
- **Demonstration plan (10 minutes):**
  1. Show the branching model, the seven merged PRs and the commit history (2 min).
  2. Run `./gradlew build` from a clean clone (3 min).
  3. Run `add`, `list` and `report` live, showing persisted data (3 min).
  4. Show the JaCoCo and detekt reports and explain the suppressions (2 min).
- **State:** ready for submission and demonstration.

## Update pass — hardening (v1.1.0)

- **Method:** after fixing two bugs in Week 5, the same *classes* of defect
  were audited across the whole codebase rather than stopping at the two
  instances: persistence-format ambiguity and unhandled error paths.
- **Bug found and fixed:** `CategoryStore` wrote `name|parent` lines without
  escaping, while `ExpenseStore` escaped its fields. A category name
  containing `|` was silently split into name and parent on reload. The
  escape/split logic is now a shared `FieldCodec` used by both stores, so the
  format cannot drift between them. Regression tests cover `|`, `\` and
  newline in names.
- **Bug found and fixed:** `category --parent <unknown>` leaked a domain
  `IllegalArgumentException` through `Main` as "Unexpected error" (exit 1).
  `Ledger.addCategory` now translates it into a `CliException` (exit 2) with
  an actionable message, consistent with the other validation paths.
- **Bug found and fixed:** date/month strings were validated only in the CLI
  parser; direct `Ledger` callers hit raw `DateTimeParseException`s. The
  service now rejects them with CLI-style messages at its own boundary.
- **Result:** 46 tests (5 new regression tests), 74.7% instruction coverage,
  detekt 0 findings, `./gradlew clean build` green. Merged through PR #7 and
  tagged `v1.1.0`.

## Known limitation of this example

The brief states that a project record written after the work is finished does
not satisfy the weekly-record requirement. Because this example was produced
in one session, that condition cannot be met retrospectively. For a real
submission the record must be created at the start of the project and appended
to in each teaching week, with each update committed as it happens. This file
shows the expected content and structure but should not be read as evidence of
contemporaneous weekly updates.
