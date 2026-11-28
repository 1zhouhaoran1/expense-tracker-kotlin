# Changelog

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
