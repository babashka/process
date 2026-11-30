(ns build
  (:require
   [clojure.string :as str]
   [clojure.tools.build.api :as b]
   [utils]))

(def lib 'babashka/process)
(def version (utils/format-version))
(def class-dir "target/classes")
(def basis (b/create-basis {:project "deps.edn"}))
(def jar-file (format "target/%s-%s.jar" (name lib) version))

(defn clean [_]
  (b/delete {:path "target"}))

(defn jar [_]
  (clean nil)
  (b/write-pom {:class-dir class-dir
                :lib lib
                :version version
                :basis basis
                :src-dirs ["src"]
                :scm {:url "https://github.com/babashka/process"
                      :connection "scm:git:git://github.com/babashka/process.git"
                      :developerConnection "scm:git:ssh://git@github.com/babashka/process.git"
                      :tag (format "v%s" version)}
                :pom-data
                [[:description "Clojure library for shelling out / spawning subprocesses"]
                 [:url "https://github.com/babashka/process"]
                 [:licenses
                  [:license
                   [:name "EPL-1.0"]
                   [:url "https://www.eclipse.org/legal/epl-1.0/"]]]]})
  (b/copy-dir {:src-dirs ["src" "resources"]
               :target-dir class-dir})
  (b/jar {:class-dir class-dir
          :jar-file jar-file}))

(defn install [_]
  (jar nil)
  (b/install {:basis basis
              :lib lib
              :version version
              :jar-file jar-file
              :class-dir class-dir}))

(defn deploy [opts]
  (jar nil)
  (try ((requiring-resolve 'babashka.deps-deploy/deploy)
        (merge {:installer :remote
                :artifact jar-file
                :pom-file (b/pom-path {:lib lib :class-dir class-dir})}
               opts))
       (catch Exception e
         (if-not (str/includes? (ex-message e) "redeploying non-snapshots is not allowed")
           (throw e)
           (println "This release was already deployed."))))
  opts)
