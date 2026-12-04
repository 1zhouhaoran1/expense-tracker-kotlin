# Changelog

## v1.4.0

Weekly update (week of 2026-11-30, third increment): the iceberg audit moved
from single-process data integrity to **concurrent processes**. The class
targeted: lost updates when two CLI processes load, modify and save the same
data directory — atomic writes prevent torn files but not one process silently
overwriting another's change. Reproduced against v1.3.0 first (8 parallel adds,
all exit 0, only 2 expenses and 2 of 8 new categories persisted) and re-verified
after the fix (8/8 preserved).

### Added

- `DataLock`: a directory-level mutex held for the whole load-modify-save cycle
  of every data-touching command. It uses the atomic CREATE_NEW semantics of
  `Files.createFile` on a `.lock` sentinel, records the owner's pid and process
  start time, and reclaims locks left by dead processes (or reused pids) so a
  crash cannot wedge the directory.
- `EXPENSE_LOCK_WAIT_MS` environment variable (default 10000) controlling how
  long a command waits for the mutex before failing with a "busy" message
  (exit 1).
- Cross-process integration tests that launch real JVMs against a shared data
  directory, plus in-process tests of the CLI entry point.

### Changed

- `Main` gained a testable `run(args): Int` seam returning the exit code instead
  of calling `System.exit`; `main` is now a thin wrapper. `help` no longer
  creates the data directory.
- Measured platform behaviour rather than assuming it: on OpenJDK 21 /
  Windows 11, `FileChannel.lock` exclusive locks did not exclude a second
  process (verified with a controlled two-JVM probe), so the mutex does not
  rely on them.
- Test suite grows from 66 to 79 tests; instruction coverage 76.9% -> 81.7%.
- Project version 1.4.0.

## v1.3.0

Weekly update (week of 2026-11-30, second increment): the iceberg audit moved
from user input to persisted data. The class targeted: **silent
reinterpretation of corrupt or ambiguous data files** — the stores used to
"repair" bad files quietly instead of failing loudly. Each defect was
reproduced against v1.2.0 first and re-verified after the fix.

### Fixed

- Category parent cycles (e.g. `a|b` + `b|a`, including self-parents) are
  rejected on load. Previously the cycle was silently broken by promoting one
  node to root (exit 0).
- Category records referencing an unknown parent are rejected. Previously the
  link silently vanished and the category became a root (exit 0).
- Duplicate category records are rejected with the line number. Previously
  the last record silently won, rewriting the hierarchy.
- Duplicate expense ids are rejected with the line number. Previously reports
  double-counted the duplicates and `delete --id <full-id>` failed with a
  nonsensical "ambiguous prefix" error.
- Store loading now happens inside the CLI error boundary: a corrupt data
  file produces a clean one-line `Data file error: ...` message (exit 1)
  instead of a raw stack trace.

### Changed

- `CategoryStore.load` validates the whole file (duplicates, unknown parents,
  cycles) before building the tree; the insertion helper lost its defensive
  fallbacks because invalid data can no longer reach it.
- Exit-code taxonomy: 2 = user-input error, 1 = data-file integrity or
  unexpected error.
- Test suite grows from 61 to 66 tests; instruction coverage 76.9%.
- Project version 1.3.0.

## v1.2.0

Weekly update (week of 2026-11-30): a second iceberg audit targeted the class
of "silent wrong answers" — inputs that produced plausible-looking but wrong
output with exit code 0. Every fix was reproduced against v1.1.0 first and
re-verified after the fix; each has a regression test.

### Added

- `delete --id <id-or-unique-prefix>` subcommand: removes an expense, updates
  the monthly index and persists atomically. `list` now shows the first 8
  characters of each id so a prefix can be copied from the listing.
- `MonthlyIndex.remove`, which drops a month bucket when its last expense is
  removed, keeping the index consistent with the store.

### Fixed

- Unknown category filters (`list --category fod`, `report --category fod`)
  now fail with an actionable error (exit 2) instead of silently returning an
  empty list / zero total (exit 0). Category filters are also case-normalised.
- Monetary arithmetic is exact: `+`, `-`, `*` and `ofMajorUnits` throw on
  overflow instead of wrapping. Previously two maximum-range amounts produced
  a wrapped report total of CNY 9.98 with exit 0; the Ledger now reports
  "Total exceeds the supported amount range" (exit 2).
- `Money.toDecimalString` renders `Long.MIN_VALUE` correctly; the previous
  `abs`-based rendering produced a malformed string at that extreme.
- Out-of-range amounts in `Money.parse` get an actionable message instead of
  a bare "Overflow".
- A reversed `--from`/`--to` range passed directly to the Ledger service is
  rejected with a CLI-style error instead of leaking an
  `IllegalArgumentException` (the same service-boundary class fixed for
  date/month formats in v1.1.0, missed there).

### Changed

- Project version aligned with the tag (`1.2.0`); it had drifted at `1.0.0`.
- Stateless date/month parsers moved to file level in `Ledger.kt`, resolving
  detekt's `TooManyFunctions` by simplification rather than a threshold raise.
- Test suite grows from 46 to 61 tests; instruction coverage 74.7% -> 76.5%.

## v1.1.0

Hardening pass: an audit for issues of the same class as the two bugs fixed
in v1.0.0 (traversal direction, load-order dependence) found and fixed three
more, each with a regression test.

### Fixed

- Category names containing `|`, `\` or newlines are now escaped on save and
  unescaped on load. Previously such a name was silently split into a
  name/parent pair on reload, corrupting the hierarchy.
- `category --parent <unknown>` now reports an actionable CLI error (exit 2)
  instead of leaking a domain `IllegalArgumentException` as "Unexpected error"
  (exit 1).
- Invalid dates and months passed to the Ledger service are rejected with
  CLI-style messages even when the caller bypasses the argument parser.

### Changed

- The escape/split logic is extracted into a shared `FieldCodec` used by both
  stores, so the persistence format cannot drift between them.
- Test suite grows from 41 to 46 tests; instruction coverage 72.9% -> 74.7%.

## v1.0.0

Initial release of the individual assignment.

### Added

- Kotlin CLI expense tracker with `add`, `list`, `report`, `category`,
  `categories` and `help` subcommands
- Integer-cent `Money` type, immutable `Expense` domain model
- `CategoryTree` (hierarchy with descendant/ancestor traversal) and
  `MonthlyIndex` (sorted map with range queries)
- Atomic file persistence with escaped delimiters
- Gradle wrapper, pinned dependency versions and JaCoCo coverage gate
- 41 JUnit 5 tests and detekt static analysis with documented suppressions
- README, branching model, project record and demonstration script

### Fixed

- Category roll-up now attributes child-category spend to parent categories
  by walking the ancestor lineage rather than descendants
- Category hierarchy loading is now independent of record order, so children
  listed before their parents are attached correctly
