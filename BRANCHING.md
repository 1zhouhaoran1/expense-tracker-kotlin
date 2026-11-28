# Branching model

`main` is the integration branch. It must always be green: `./gradlew build`
passes on it at every commit. Nobody commits directly to `main`.

## Flow

1. Start a branch from an up-to-date `main`:
   `git switch -c feature/<short-name>`
2. Make small, focused commits. Each commit message explains *why*, not just
   *what*.
3. Before opening a pull request, run `./gradlew build` locally.
4. Open a pull request into `main`. The PR description states the change and
   the evidence (tests, coverage, analysis output).
5. After review and a green build, merge the PR into `main`.

## Naming

- `feature/*` — new functionality
- `test/*` — test-only changes
- `build/*` — build/toolchain configuration
- `docs/*` — documentation

## What is recorded

- Commit history tells the story of the work in the order it happened.
- Pull request discussions capture review decisions.
- `PROJECT_RECORD.md` records weekly state and decisions.

## Rule against retrofitting

Creating commits or pull requests after the fact to *simulate* a workflow is
an academic-integrity breach under the brief (section 10). The history in this
repository reflects the real sequence of work performed; it is not fabricated.
