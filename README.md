# Expense Tracker — Assignment 1 (Individual)

A command-line expense tracker written in Kotlin, delivered through a
professional toolchain: a Git repository with a documented branching model, a
reproducible Gradle build, a test suite with coverage, and static analysis.

This repository is submitted for **Software Development Tools**, NUIST–SETU
Joint Programme, Continuous Assessment Brief 2026–2027, Assignment 1.

## Purpose

The application records personal expenses and reports on them. It supports
nested categories, monthly and date-range summaries, and persists all data to
disk. It is deliberately small in domain scope so that the toolchain and the
decisions behind it remain the centre of the assessment.

### Features

- `add` — record an expense with amount, category, description and optional date
- `list` — list expenses, optionally filtered by month and/or category
- `report` — total spend, with per-category breakdown, for a month or a range
- `delete` — remove an expense by full id or unique id prefix
- `category` / `categories` — add and list categories, including a parent hierarchy
- Input validation and explicit, actionable error messages (unknown category
  filters and out-of-range totals are errors, never silent empty results)
- Atomic file persistence (a temporary file is written then moved into place)

## Build and run

### Prerequisites

- A JDK 21 (the Gradle wrapper downloads Gradle 8.10.2 automatically)
- Internet access on first build, to fetch Gradle and Maven dependencies

### Build from a clean clone

```bash
./gradlew build          # compile, test, coverage verification, detekt
```

On Windows use `gradlew.bat build`. If `services.gradle.org` is unreachable,
edit `gradle/wrapper/gradle-wrapper.properties` and point `distributionUrl` at
a reachable Gradle 8.10.2 binary distribution; the pinned version stays the same.

### Run

```bash
./gradlew run --args="help"
./gradlew run --args="add --amount 12.34 --category groceries --description 'weekly shop' --date 2026-11-28"
./gradlew run --args="list --month 2026-11"
./gradlew run --args="delete --id 4bdef801"   # id or unique prefix, as shown by list
./gradlew run --args="report --from 2026-01 --to 2026-03"
./gradlew run --args="category --name pets --parent other"
./gradlew run --args="categories"
```

Data is stored under `./data`. Override with the `EXPENSE_DATA_DIR`
environment variable (used by tests to stay isolated).

### Useful verification tasks

```bash
./gradlew test                       # 66 JUnit 5 tests
./gradlew jacocoTestReport           # HTML + XML coverage report
./gradlew jacocoTestCoverageVerification  # enforces >= 60% instruction coverage
./gradlew detekt                     # static analysis
```

Reports are written to `build/reports/tests/test/index.html`,
`build/reports/jacoco/test/html/index.html` and `build/reports/detekt/index.html`.

## Architecture note

```
com.nuiust.setu.expenses
├── Main.kt              CLI entry point, dispatch and rendering
├── Ledger.kt            application service coordinating the layers
├── domain/              Money (integer cents), Expense (immutable value)
├── structure/           CategoryTree, MonthlyIndex  ← the two data structures
├── storage/             ExpenseStore, CategoryStore (atomic writes)
└── cli/                 CommandParser (explicit parsing + validation)
```

**Why these data structures?**

1. `CategoryTree` models the nested category hierarchy. It supports descendant
   traversal (`withDescendants`) for filtering a parent's expenses, ancestor
   lineage (`lineageOf`) for rolling child spend up into parents, and depth
   lookup. A flat list could not answer these questions without repeated scans.
2. `MonthlyIndex` is a `TreeMap<YearMonth, List<Expense>>`. The sorted keys give
   ordered month iteration and an inclusive `subMap` range query, so a report
   over a date range visits only the months involved instead of every expense.
   `remove` keeps the index consistent when an expense is deleted, dropping a
   month bucket once its last expense is gone.

**Money** is stored as integer cents rather than `Double` to avoid binary
floating-point rounding errors — `0.10 + 0.20` is exactly `0.30`. Arithmetic
is exact in the other direction too: an operation that would overflow the
64-bit cent range throws instead of silently wrapping, and the Ledger surfaces
that as an actionable CLI error rather than a plausible-looking wrong total.

**Persistence** uses a small explicit pipe-delimited format with escaping,
written atomically via a temp file plus `ATOMIC_MOVE`. Loading validates the
file first: duplicate records, unknown parent references, parent cycles and
duplicate expense ids are rejected with line-oriented messages, so corrupt
data fails loudly (`Data file error: ...`, exit 1) instead of being silently
reinterpreted. Exit codes: 2 = user-input error, 1 = data-file or unexpected
error. No build outputs, data files or credentials are committed; `.gitignore`
enforces this.

## Test and analysis results

Measured on JDK 21 / Gradle 8.10.2 (see `build/reports` for full output):

| Check | Result |
|---|---|
| `./gradlew test` | 66 tests, all passing |
| JaCoCo instruction coverage | 76.9% (gate: ≥ 60%) |
| `./gradlew detekt` | 0 findings |
| `./gradlew build` | SUCCESS from a clean clone |

Coverage focuses on domain logic, both data structures, persistence round-trips
and CLI parsing. The CLI rendering layer and the `main` entry point are the
main untested portions, which is a deliberate trade-off: they are thin and
their behaviour is exercised manually in the demonstration.

### Static analysis — suppressions and justification

The brief requires a note on any suppression and why it was justified.
`config/detekt/detekt.yml` carries these decisions:

- **`Wrapping`, `ArgumentListWrapping`, `MultiLineIfElse` disabled** — the
  project follows the official Kotlin code style, which allows multi-line calls
  with grouped arguments and short single-line `if/else` expressions. ktlint's
  wrapping rules conflict with the IDE formatter; `MaximumLineLength` (120)
  still caps line length.
- **`CyclomaticComplexMethod` threshold raised to 20** — `Main.execute` is a
  flat dispatcher whose branches are independent UI renderings; splitting it
  would add indirection without reducing real complexity.
- **`@Suppress("ThrowsCount")` on four validation helpers** — these raise
  several distinct, specific `CliException`s to give users actionable messages.
  Merging them purely to satisfy a count threshold would obscure validation.
- **`MagicNumber`, `ReturnCount`, `TooGenericExceptionCaught`, etc. disabled** —
  these are stylistic defaults that do not reflect defects in this codebase.

No finding is suppressed without a reason; detekt runs with `maxIssues: 0`.

## Reflection: what the toolchain changed

- **Gradle wrapper + pinned versions** made the build reproducible. Getting
  `./gradlew build` green from a clean clone forced every dependency and plugin
  version to be declared explicitly in `gradle/libs.versions.toml`.
- **JaCoCo as a build task with a verification gate** changed how tests were
  written: coverage stopped being a vanity metric and became a condition that
  `build` must satisfy, so gaps in domain and parsing logic had to be closed.
- **detekt in `check`** caught style and complexity issues while the code was
  fresh. Where a rule conflicted with the chosen style, the decision was
  recorded rather than silently ignored.
- **Atomic writes** in the persistence layer came from treating data integrity
  as a build concern, not an afterthought.
- **Git branches and PRs** made each change reviewable and kept the commit
  history readable as a narrative of the work.

## Branching model

See [BRANCHING.md](BRANCHING.md). In short: `main` is always green; each piece
of work happens on a `feature/*` branch and is merged through a pull request
after `./gradlew build` passes.

## Project record

See [PROJECT_RECORD.md](PROJECT_RECORD.md) for dated decisions, task
allocation and the state of each toolchain component.

## References

Documentation and tools used:

- Kotlin language documentation and Gradle documentation
- JUnit 5, JaCoCo and detekt documentation

## Submission contents

- GitHub repository: https://github.com/1zhouhaoran1/expense-tracker-kotlin
- Assessed tag: `v1.3.0` — https://github.com/1zhouhaoran1/expense-tracker-kotlin/tree/v1.3.0
- Release: https://github.com/1zhouhaoran1/expense-tracker-kotlin/releases/tag/v1.3.0
- This PDF report, exported from the repository documentation
