# Changelog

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
