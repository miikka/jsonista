(set! *warn-on-reflection* false)

(require '[cheshire.core :as cheshire]
         '[criterium.core :as cc]
         '[jsonista.json-perf-test :as perf])

(let [data (cheshire/parse-string (slurp "dev-resources/json100k.json"))
      _ (assert (= data (-> data perf/->json perf/<-json)))
      output (with-out-str
               (cc/quick-bench
                 (-> data perf/->json perf/<-json)))
      match (re-find #"Execution time mean\s+:\s+([0-9]+(?:[.,][0-9]+)?)\s+([^\s]+)" output)]
  (when-not match
    (throw (ex-info "Could not parse benchmark output" {:output output})))
  (let [[_ raw-value unit] match
        value (Double/parseDouble (.replace ^String raw-value "," "."))
        micros (* value
                  (case unit
                    "ns" 0.001
                    "µs" 1.0
                    "us" 1.0
                    "ms" 1000.0
                    "s" 1000000.0
                    (throw (ex-info "Unknown benchmark unit" {:unit unit :output output}))))]
    (println micros)))
