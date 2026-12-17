(ns babashka.process-linter-test
  (:require
   [clj-kondo.core :as clj-kondo]
   [clojure.test :refer [are deftest]]))

(defn- findings [code]
  (->> (with-in-str (str "(ns user (:require [babashka.process :as p]))\n" code)
         (clj-kondo/run! {:lint ["-"] :cache false}))
       :findings
       (filter #(= "babashka.process" (namespace (:type %))))
       (sort-by (juxt :row :col))))

(defn- lint [code]
  (mapv (juxt (comp keyword name :type) :level :col) (findings code)))

(deftest recommended-syntax-test
  (are [code] (= [] (lint code))
    "(p/process {:dir \"src\"} \"git\" \"status\")"
    "(p/shell \"git status\")"
    "(p/shell)"
    "(p/process {:cmd [\"git\" \"status\"]})"
    "(p/process cmd)"
    "(apply p/process {:dir \"src\"} cmd)"
    "(p/process (p/process \"ls\") {:out :string} \"grep\" \"clj\")"
    "(-> (p/process \"ls\") (p/process {:out :string} \"grep\" \"clj\") deref :out)"
    "(-> (p/process \"ls\") (p/process {:cmd [\"cat\"]}))"
    "(p/shell \"clojure\" \"-Sdeps\" {:deps {}} \"-M\")"
    "(p/shell \"bb\" \"foo\" [1 2])"))

(deftest map-after-non-vector-command-is-ignored-test
  (are [code] (= [] (lint code))
    "(p/process \"git status\" {:dir \"src\"})"
    "(p/process cmd {:dir \"src\"})"
    "(p/process prev \"cat\" {:out :string})"
    "(p/process \"git\" \"status\" {:dir \"src\"})"
    "(p/process {:out :string} \"bb\" \"run.clj\" {:dir \"src\"})"))

(deftest legacy-syntax-test
  (are [code col] (= [[:legacy-syntax :warning col]] (lint code))
    "(p/process [\"git\" \"status\"])" 12
    "(p/process [\"git\" \"status\"] {:dir \"src\"})" 12
    "(p/process prev [\"cat\"] {:out :string})" 17
    "(p/process nil [\"cat\"] {:out :string})" 16
    "(-> (p/process \"ls\") (p/process [\"cat\"] {:out :string}))" 33))

(deftest vector-after-non-literal-argument-test
  (are [code] (= ["Pass the command as separate strings, not as a vector."]
                 (map :message (findings code)))
    "(p/process opts [\"git\" \"status\"])"
    "(p/process prev [\"cat\"])"
    "(-> (p/process \"ls\") (p/process [\"cat\"]))"))

(deftest misplaced-argument-test
  (are [code col] (= [[:misplaced-argument :error col]] (lint code))
    "(p/process {:dir \"src\"} [\"git\" \"status\"])" 25
    "(p/process prev {:out :string} [\"cat\"])" 32
    "(-> (p/process \"ls\") (p/process {:out :string} [\"cat\"]))" 48))

(deftest linted-functions-test
  (are [f] (= [[:legacy-syntax :warning]]
              (mapv pop (lint (str "(p/" f " [\"ls\"])"))))
    "process" "shell" "sh" "pb" "exec"))
