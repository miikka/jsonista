#!/usr/bin/env bash
set -euo pipefail

if ! command -v python3 >/dev/null 2>&1; then
  echo "python3 is required" >&2
  exit 1
fi

run_bench() {
  local out
  out="$(./scripts/bench-target.sh)"
  printf '%s\n' "$out"
}

values=()
for _ in 1 2 3; do
  values+=("$(run_bench)")
done

median="$({ printf '%s\n' "${values[@]}" | sort -n; } | sed -n '2p')"
printf 'METRIC ops_per_s=%s\n' "$median"
