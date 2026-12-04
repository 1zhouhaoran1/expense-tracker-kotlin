# Project record

This record documents the decisions, their reasons, and the state of each
toolchain component for this example project. Entries are organised by the
teaching week in which each part of the work belongs.

> **Note for assessors using this as an example:** the initial build (Weeks
> 2–6) was produced as a worked example in a single working session, so those
> entries are a consolidated record rather than contemporaneous week-by-week
> updates; that property cannot be created retrospectively. From the week of
> 2026-11-30 the record is maintained as live weekly updates (v1.1.0–v1.4.0),
> committed as the work happens. See the final section for details.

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
  1. Show the branching model, the merged pull requests and the commit history (2 min).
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

## Weekly update — week of 2026-11-30 (v1.2.0, committed 2026-12-03)

This entry is a live weekly increment: the audit, fixes, tests and this record
were produced and committed within this week (PR #8), unlike the consolidated
Weeks 2–6 entries above. The v1.1.0 hardening pass was merged earlier in the
same week (PR #7).

- **Method:** the iceberg rule applied to a new class — "silent wrong answers":
  inputs that yield plausible but incorrect output with exit code 0. Each
  candidate was convicted by a reproduction experiment against v1.1.0 before
  any code was changed.
- **Bug found and fixed:** `list`/`report --category <typo>` returned an empty
  result with exit 0, indistinguishable from genuinely having no spend. The
  Ledger now rejects unknown category filters with an actionable error and
  normalises case.
- **Bug found and fixed:** `Money` arithmetic used unchecked Long operations.
  Reproduction: two expenses of 92233720368547758.07 produced a report total
  of CNY 9.98 (wrapped). Arithmetic is now exact (`Math.*Exact`), overflow is
  translated to a CLI error at the Ledger boundary, and `toDecimalString` no
  longer mis-renders `Long.MIN_VALUE`.
- **Bug found and fixed:** a reversed month range passed directly to
  `Ledger.report` leaked `IllegalArgumentException` (exit 1) — the same
  service-boundary class fixed for date/month formats in v1.1.0, missed there.
- **Feature decision:** `delete --id` accepts a full id or a unique prefix;
  ambiguous prefixes are rejected with the match count. Reason: recording
  mistakes previously required hand-editing the data file. `MonthlyIndex`
  gained `remove` so the index cannot drift from the store; empty month
  buckets are dropped.
- **Build hygiene:** project version aligned to 1.2.0 (had drifted at 1.0.0);
  detekt `TooManyFunctions` on Ledger resolved by moving stateless parsers to
  file level, not by raising the threshold.
- **Result:** 61 tests (15 new), 76.5% instruction coverage, detekt 0 findings,
  `./gradlew clean build` green. Post-fix verification re-ran the original
  reproductions: all now exit 2 with actionable messages; delete was verified
  across separate processes, including the persisted data file.

## Weekly update — week of 2026-11-30 (v1.3.0, second increment, committed 2026-12-03)

A second live weekly increment in the same week, committed as the work
happens (PR #10). The audit moved one layer down: from user input (v1.2.0) to
the persisted data itself.

- **Method:** iceberg rule, class = "silent reinterpretation of corrupt data".
  Four reproduction experiments against v1.2.0 convicted the defects before
  any code changed: a parent cycle loaded with exit 0 and was silently broken;
  an unknown parent reference silently became a root; duplicate category
  records were last-wins; duplicate expense ids double-counted reports
  (10.00 + 90.00 = 100.00, exit 0) and made delete-by-full-id report an
  "ambiguous prefix".
- **Decision:** loading validates the entire file before building any
  structure — duplicates, unknown parent references and cycles (including
  self-parents) are rejected with messages naming the record and line.
  Reason: for financial data, a silently "repaired" file is worse than a loud
  failure; the user must know the file diverges from what the program uses.
- **Decision:** exit-code taxonomy — 2 for user-input errors (CliException),
  1 for data-file integrity failures (IOException, "Data file error: ...")
  and unexpected errors. Store construction moved inside Main's error
  boundary after post-fix verification caught a raw stack trace escaping it.
- **Simplification:** with validation up front, `insertWithParents` lost its
  visiting-set and safe-parent fallbacks — defensive code for states that can
  no longer occur was deleted, not kept "just in case".
- **Result:** 66 tests (5 new), 76.9% instruction coverage, detekt 0 findings,
  `./gradlew clean build` green. Post-fix re-runs: all four corrupt-file
  experiments now exit 1 with a one-line message naming the problem; the
  normal flow and the order-independent-load regression remain green.

## Weekly update — week of 2026-11-30 (v1.4.0, third increment, committed 2026-12-03)

A third live weekly increment in the same week (PR #11). The audit moved from
single-process data integrity (v1.3.0) to concurrent processes sharing one data
directory.

- **Method:** iceberg rule, class = "lost updates across processes".
  Reproduction against v1.3.0: eight parallel `add` processes, all exit 0, only
  2 of 8 expenses and 2 of 8 new categories persisted — silent data loss.
  Atomic writes prevent torn files but do not serialise the load-modify-save
  cycle.
- **Decision:** every data-touching command holds a directory mutex for its
  whole cycle. Reason: the lost-update window spans load and save, so locking
  only the save would not close it.
- **Finding (measured, not assumed):** a controlled two-JVM probe showed that
  `FileChannel.lock` exclusive locks on this platform (OpenJDK 21, Windows 11)
  did NOT exclude a second process, while `Files.createFile` (CREATE_NEW) did.
  The mutex therefore uses an atomic sentinel file, not NIO file locks.
- **Decision:** the lock file records the owner's pid and process start time;
  locks from dead processes (or reused pids) are reclaimed immediately and
  unparseable locks age out, so a crash cannot permanently wedge the directory.
- **Simplification/testability:** `Main` gained a `run(args): Int` seam so the
  exit-code contract and lock wiring are assertable in-process; `help` no
  longer creates the data directory. Coverage rose because the entry point is
  now tested rather than only exercised manually.
- **Result:** 79 tests (13 new, including cross-process integration tests),
  81.7% instruction coverage, detekt 0 findings, `./gradlew clean build` green.
  Post-fix re-run of the original reproduction: 8/8 expenses and 17/17
  categories preserved, all exit 0.

## Known limitation of this example

The brief states that a project record written after the work is finished does
not satisfy the weekly-record requirement. The initial build of this example
was produced in one session, so the Weeks 2–6 entries cannot meet that
condition retrospectively; they show the expected content and structure only.

From the week of 2026-11-30 the record is live: the v1.1.0 hardening pass
(PR #7), the v1.2.0 weekly update (PRs #8–#9), the v1.3.0 weekly update
(PR #10) and the v1.4.0 weekly update (PR #11) were audited, fixed, documented
and committed within that week, and the commit history corroborates the dates.
For a real submission the record must be created at the start of the project
and appended to in each teaching week, with each update committed as it
happens — as the weekly-update entries here demonstrate.
