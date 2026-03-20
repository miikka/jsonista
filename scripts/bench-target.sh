#!/usr/bin/env bash

set -euo pipefail
lein jmh '{:file "benchmarks.edn", :type :quick, :format :pprint, :select :decode}' | tail +2 | bb '(-> (first *input*) (get-in [:score 0]))'
