#!/bin/bash
set -euo pipefail

stdout_file=$(mktemp)
stderr_file=$(mktemp)
trap 'rm -f "$stdout_file" "$stderr_file"' EXIT

if ! lein with-profile default,dev,perf trampoline run -m clojure.main scripts/jsonista-encode-decode-perf.clj >"$stdout_file" 2>"$stderr_file"; then
  cat "$stderr_file" >&2
  exit 1
fi

filtered_stderr=$(grep -v '^Reflection warning,' "$stderr_file" || true)
if [[ -n "$filtered_stderr" ]]; then
  printf '%s\n' "$filtered_stderr" >&2
  exit 1
fi

tr -d '\n' <"$stdout_file"
printf '\n'
