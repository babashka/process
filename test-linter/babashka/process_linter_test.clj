(ns babashka.process-linter-test
  (:require
   [clj-kondo.core :as clj-kondo]
   [clojure.test :refer [are deftest is testing]]))

(defn- lint [code]
  (->> (with-in-str (str "(ns user (:require [babashka.process :as p]))\n" code)
         (clj-kondo/run! {:lint ["-"] :cache false}))
       :findings
       (filter #(= "babashka.process" (namespace (:type %))))
       (sort-by (juxt :row :col))
       (mapv (juxt (comp keyword name :type) :level :col))))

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

(deftest legacy-syntax-test
  (are [code col] (= [[:legacy-syntax :warning col]] (lint code))
    "(p/process [\"git\" \"status\"])" 12
    "(p/process [\"git\" \"status\"] {:dir \"src\"})" 12
    "(p/process \"git status\" {:dir \"src\"})" 25
    "(p/process cmd {:dir \"src\"})" 16
    "(p/process prev \"cat\" {:out :string})" 23
    "(p/process nil [\"cat\"] {:out :string})" 16
    "(-> (p/process \"ls\") (p/process [\"cat\"] {:out :string}))" 33))

(deftest misplaced-argument-test
  (are [code col] (= [[:misplaced-argument :error col]] (lint code))
    "(p/process \"git\" \"status\" {:dir \"src\"})" 27
    "(p/process \"git\" {:dir \"src\"} \"status\")" 18
    "(p/process prev \"git\" \"status\" {:dir \"src\"})" 32
    "(p/process {:dir \"src\"} \"git\" {:out :string})" 31
    "(p/process {:dir \"src\"} [\"git\" \"status\"])" 25
    "(-> (p/process \"ls\") (p/process {:out :string} [\"cat\"]))" 48)
  (testing "a legacy command vector with options in third position"
    (is (= [[:legacy-syntax :warning 12] [:misplaced-argument :error 20]]
           (lint "(p/process [\"git\"] {:dir \"src\"} \"status\")")))))

(deftest linted-functions-test
  (are [f] (= [[:legacy-syntax :warning]]
              (mapv pop (lint (str "(p/" f " [\"ls\"])"))))
    "process" "shell" "sh" "pb" "exec"))
