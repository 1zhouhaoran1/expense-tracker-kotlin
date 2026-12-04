#!/usr/bin/env bash
# Ten-minute demonstration script for Assignment 1.
# Run from the repository root with a JDK 21 available.
set -euo pipefail

echo "=== 1. Clean build (compiles, tests, coverage gate, detekt) ==="
./gradlew clean build --no-daemon

echo
echo "=== 2. Categories (nested hierarchy) ==="
./gradlew -q run --args="categories"

echo
echo "=== 3. Add expenses in child categories ==="
./gradlew -q run --args="add --amount 45.60 --category groceries --description 'weekly shop' --date 2026-11-03"
./gradlew -q run --args="add --amount 18.00 --category dining --description 'lunch' --date 2026-11-15"
./gradlew -q run --args="add --amount 6.50 --category transport --description 'bus pass' --date 2026-11-20"

echo
echo "=== 4. List and report ==="
./gradlew -q run --args="list --month 2026-11"
./gradlew -q run --args="report --month 2026-11"
./gradlew -q run --args="report --from 2026-11 --to 2026-11 --category food"

echo
echo "=== 5. Correcting a mistake: delete by id prefix, and explicit errors ==="
MISTAKE=$(./gradlew -q run --args="add --amount 99.99 --category dining --description 'mistake' --date 2026-11-21")
echo "$MISTAKE"
ID=$(echo "$MISTAKE" | sed -n 's/^Added expense \([^ ]*\) .*/\1/p')
./gradlew -q run --args="delete --id ${ID:0:8}"
./gradlew -q run --args="report --month 2026-11"
echo "A mistyped category filter is rejected, not silently empty (expected exit 2):"
# Use the installed launcher, not 'gradlew run': Gradle wraps a non-zero app
# exit code into its own BUILD FAILED (exit 1), which would misreport the
# application's actual exit code.
./gradlew -q installDist
build/install/expense-tracker/bin/expense-tracker list --category fod || echo "exit=$? (expected 2)"

echo
echo "=== 6. Concurrent writes are serialised (no lost updates) ==="
BEFORE=$(build/install/expense-tracker/bin/expense-tracker report --month 2026-11 | sed -n 's/^Expenses: //p')
for i in 1 2 3 4; do
  build/install/expense-tracker/bin/expense-tracker add --amount 2.50 --category dining --description "parallel-$i" --date 2026-11-22 &
done
wait
AFTER=$(build/install/expense-tracker/bin/expense-tracker report --month 2026-11 | sed -n 's/^Expenses: //p')
echo "expenses before=$BEFORE after=$AFTER (expected after = before + 4)"
[ "$AFTER" -eq "$((BEFORE + 4))" ] && echo "concurrency check OK"

echo
echo "=== 7. Reports ==="
echo "Tests:   build/reports/tests/test/index.html"
echo "Coverage: build/reports/jacoco/test/html/index.html"
echo "Analysis: build/reports/detekt/index.html"
