# Autoresearch: JSON decode performance

## Objective
Optimize JSON decoding throughput in jsonista, measured by `scripts/bench-target.sh`. The target benchmark returns decode throughput in ops/s, so higher is better. Preserve correctness by ensuring the full test suite passes with `lein do clean, test`.

## Metrics
- **Primary**: `ops_per_s` (ops/s, higher is better)
- **Secondary**: benchmark wall time, test suite status

## How to Run
`./autoresearch.sh` — runs the decode benchmark repeatedly, reports the median as `METRIC ops_per_s=<number>`.

## Files in Scope
- `src/java/jsonista/jackson/PersistentHashMapDeserializer.java` — Clojure map deserializer used on decode path
- `src/java/jsonista/jackson/PersistentVectorDeserializer.java` — Clojure vector deserializer used on decode path
- `src/java/jsonista/jackson/HashMapDeserializer.java` — Java map deserializer used by fast mapper paths
- `src/java/jsonista/jackson/ArrayListDeserializer.java` — Java list deserializer used by fast mapper paths
- `src/clj/jsonista/core.clj` — mapper/module wiring and read API
- `test/jsonista/jmh.clj` — benchmark definitions if benchmark instrumentation needs adjustment
- `scripts/bench-target.sh` — existing target benchmark command
- `autoresearch.sh` — benchmark harness for autoresearch
- `autoresearch.checks.sh` — correctness checks

## Off Limits
- Public API behavior
- Dependency versions
- Unrelated encode-path changes unless required for decode optimization
- Documentation unrelated to autoresearch bookkeeping

## Constraints
- Keep JSON decoding semantics unchanged
- `scripts/bench-target.sh` is the primary benchmark
- `lein do clean, test` must pass for any kept change
- No new dependencies

## What's Been Tried
- Baseline median (3 runs): `13244.35 ops/s`.
- Initial source review suggests the hot path is in the custom Jackson deserializers for persistent maps/vectors and possibly mapper configuration overhead.
- Attempted to contextualize and cache value deserializers in `TaggedValueOrPersistentVectorDeserializer` / `ArrayListDeserializer`; benchmark regressed and was discarded.
- Attempted to restructure tagged-vector decode to avoid transient-vector setup before checking the first element; benchmark regressed and was discarded.
- **Win:** `PersistentHashMapDeserializer` now uses a small-map fast path: collect key/value pairs into an array and return `PersistentArrayMap.createAsIfByAssoc(...)`, falling back to transient `PersistentHashMap` only for larger objects. Raising the cutoff from 8 to 16 entries improved results further, which fits the benchmark's many nested objects with sub-16 field counts.
- A dynamic exact-capacity array strategy for common small-map sizes looked good in one run but lost on follow-up reruns; discarded to avoid overfitting.
- **Win:** Switching the `PersistentHashMapDeserializer` object loop to `JsonParser.nextFieldName()` shaved a bit more overhead off field iteration while preserving the existing small-map fast path.
- **Win:** `TaggedValueOrPersistentVectorDeserializer` now has a cheaper untagged-array path: it checks the first token before considering tagged decoding, buffers up to 16 values in a plain array, and only falls back to transient vector construction for larger arrays. This helps the benchmark's ordinary `results` array without changing tagged-value semantics.
- **Win:** For the common default-string-key case, `PersistentHashMapDeserializer` now reuses the field name string directly instead of routing it through Jackson's String key deserializer. This is a small but measurable improvement on the benchmark's plain-string JSON object keys.
- **Win:** Contextualizing `TaggedValueOrPersistentVectorDeserializer` and reusing the resolved value deserializer turned out to help once combined with the newer array fast path. Earlier contextualization experiments were on different code and regressed; in the current implementation, removing the repeated resolver lookup improved throughput on repeated runs.
- CPU profiling of the benchmark workload shows `PersistentHashMapDeserializer.deserialize` still dominates, with `PersistentArrayMap.equalKey` / `String.equals` visible underneath. That pointed specifically at duplicate-key handling in `PersistentArrayMap.createAsIfByAssoc(...)` as a remaining hot area.
- **Win:** For the common string-key path, `PersistentHashMapDeserializer` now tracks seen keys with a `HashSet` while filling the small-map buffer and, when no duplicates were present, constructs `PersistentArrayMap` directly instead of calling `createAsIfByAssoc(...)`. This preserves duplicate-key semantics by falling back to `createAsIfByAssoc` when needed, and profiling-backed it removed a major hotspot.
- **Win:** A hybrid duplicate-tracking strategy worked even better: only allocate/populate the `HashSet` once a small map reaches 5 entries. That avoids `HashMap.put` overhead for the many 2–4 field objects in the benchmark while still bypassing `createAsIfByAssoc`'s duplicate scan for larger small maps.
- **Win:** Small string-key maps of size 0–4 now use hand-written duplicate checks and construct `PersistentArrayMap` directly when unique, instead of paying `createAsIfByAssoc(...)`'s generic duplicate-scan path. This fits the benchmark's many tiny nested objects and improves throughput again.
- **Win:** After the tiny-map specialization, re-tuning the `HashSet` threshold paid off: delaying duplicate tracking until 7 entries reduced `HashSet.add` overhead enough to beat the previous 5-entry threshold. Profiling-guided thresholds can change as surrounding costs shift.
- **Win:** Pushing that threshold one step further to 8 entries improved throughput again on repeated runs. The current shape of the workload appears to favor direct `PersistentArrayMap` construction for 7-field objects, with `HashSet`-based duplicate tracking kicking in only from 8 fields onward.
- Follow-up correctness review found that the 8-entry threshold version needed explicit duplicate handling for 5–7 field string-key maps; otherwise duplicate-key semantics could drift because those sizes skipped both the `HashSet` tracking path and `createAsIfByAssoc(...)`.
- **Win:** Added regression tests for duplicate keys and manual duplicate checks for 5–7 field string-key maps. This restores correctness while keeping most of the tiny/small-map speedup intact.
- A small extra win came from using direct reference comparisons for 2–4 field string-key duplicate checks. Follow-up validation with a custom `JsonFactory` that disables field-name canonicalization still passed, so this appears safe for Jackson's field-name handling in this library.
- **Win:** Replacing `HashSet` with a tiny fixed-size open-addressed `String[]` set for 8–15 field string-key duplicate tracking improved throughput further. It preserves `String.equals` semantics for duplicate detection but avoids `HashMap.put`/node overhead on the hot path.
- **Win:** After that change, pushing the duplicate-tracking threshold from 8 to 9 entries helped again: 8-field string-key maps now use a one-shot duplicate scan at the end, while the custom open-addressed set only kicks in for 9–15 field maps. That reduced duplicate-tracking overhead enough to improve repeated runs.
- Follow-up correctness review found another edge case in the custom open-addressed set path: duplicates among the seeded keys (before the threshold-triggering insert) were not being marked. Added regression tests for 9-field and 12-field duplicate-key objects and fixed the seeding loop to record duplicates discovered while populating the set.
