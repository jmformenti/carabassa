#!/usr/bin/env bash
# patufet e2e hook: stops the application started by e2e-up.sh; it never fails
# https://github.com/jmformenti/patufet/blob/main/docs/e2e.md
cd "$(dirname "${BASH_SOURCE[0]}")/../.." || exit 0
./run_dev.sh --stop || true
exit 0
