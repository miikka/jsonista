#!/usr/bin/env bash
set -euo pipefail
lein do clean, test >/tmp/jsonista-autoresearch-checks.log 2>&1 || {
  tail -80 /tmp/jsonista-autoresearch-checks.log
  exit 1
}
