> **English** | [docs/zh/README.md](docs/zh/README.md)

ArchAnalyzer: An Architecture and Design Quality Analyzer

# ArchAnalyzer

A **architecture and design quality analyzer** for multiple languages. The core idea comes from inFusion:
turn "good design principles" into **metric-based boolean decision rules**, so that design flaws can be found automatically, quantitatively and with drill-down.

Current state: **all nine frontends — Java, C/C++, Python, TypeScript, JavaScript, ArkTS, Kotlin, Go and Rust — are working**, sharing one single set of metrics, decisions and quality model.

| | Count | Description |
|---|---|---|
| Metrics | **117 metric calculators** (113 distinct metric ids) | SIZE / COHESION / COUPLING / INHERITANCE / shape / relations / cross-procedural / package shape / system level / visibility |
| Bad smells | **38 kinds** (37 rules + the architectural cycle dependency) | more than inFusion's 24 kinds |
| Language frontends | Java (java-parser), C/C++ (libclang), Python (CPython ast), TypeScript / JavaScript (TS compiler), ArkTS (the official ArkTS compiler), Kotlin (Kotlin compiler), Go (a vendored ANTLR grammar, Go 1.18 generics included), Rust (a vendored ANTLR grammar, the traits, the macros and the generics included) | peers, the main code of one never references another, they only share the core (only the test domain depends on each other) |
| Reports | JSON (machine contract) + HTML (self-contained review page) + the dependency map, the city and the inheritance (a page each of its own) | five views of the same data |
| Tests | 1750 | core 395 / java 77 / cxx 111 / python 506 / typescript 217 / arkts 110 / kotlin 99 / go 100 / rust 87 / audit 48 (including the cross-language consistency checks, the model round-trip losslessness checks, the absolute ground truth of all 113 metric ids, the table of all 113 metric ids in all nine languages over the first program - 217 cells and 1953 numbers - over the second one - 807 cells and 7193 numbers - and over the third one, the reach program, which holds the fourteen measures that the two other programs never reach, and over the fourth one, the facets program, which holds the facets that the three other programs never reach - the hand-counted truth of the second program, the 1767 numbers of the report of all nine languages, the 740 findings of the rule samples of Java, TypeScript, JavaScript, Python, C/C++, ArkTS, Kotlin and Go, the 111 findings of the 36 rules of Rust, the 27 cases that pin the decision points of the complexity in all eight languages, and the capability matrix of the 113 measures in the nine languages - 1017 cells, every cell with a verdict and with the facts that justify it, and the calibration of the rules against a corpus of planted defects - 50 defects in 40 packages, the 36 rules of the Java rule set at a precision and a recall of 100% each) |

> **Metric definitions**: the definition of every metric, its literature source and the deviations made on purpose are written in
> [`docs/en/metric-definitions.md`](docs/en/metric-definitions.md). The threshold calibration process is recorded in the same document.

---

## 1. Directory layout

`@
ArchAnalyzer/
├── pom.xml                        # parent aggregator (aggregates + pins the dependency versions)
├── arch-analyzer-core/            # the language-neutral core (no code of any concrete language)
│   ├── model/                     #   the FAMIX-style intermediate model
│   ├── frontend/                  #   the SourceFrontend SPI + the ServiceLoader discovery
│   ├── metrics/                   #   the metric engine with 117 metric calculators (113 distinct ids)
│   ├── detection/                 #   the expression language, the rule loader, the detection engine
│   ├── quality/                   #   the quality model and the QDI
│   ├── architecture/              #   the package graph, the cyclic dependencies
│   ├── analysis/                  #   the pipeline
│   ├── cli/                       #   the command line entry point (language-neutral)
│   ├── report/                    #   the JSON and HTML report writers
│   ├── src/main/resources/rules/     #   ★ the Java rules and their thresholds are externalised as YAML
│   └── src/main/resources/baselines/ #   ★ the threshold baseline files (academic and project adaptive)
├── arch-analyzer-java/            # the Java frontend (java-parser)
│   ├── src/test/resources/sample/ #   the sample project (one set of true positives)
│   └── src/test/resources/clean/  #   the true-negative samples (clean code must not be reported)
├── arch-analyzer-cxx/             # the C/C++ frontend (libclang, FFM binding)
│   └── src/main/resources/rules/  #   ★ the C++ rule set (36 rules)
├── arch-analyzer-python/          # the Python frontend (the ast of the CPython that is installed)
│   └── src/main/resources/rules/  #   ★ the Python rule set (37 rules)
├── arch-analyzer-typescript/      # the TypeScript / JavaScript frontend (the TS compiler, the first out-of-process frontend)
│   └── src/main/resources/rules/  #   ★ two rule sets of their own (37 rules each)
├── arch-analyzer-arkts/           # the ArkTS frontend (the official ArkTS compiler, a module of its own)
│   └── src/main/resources/rules/  #   ★ the ArkTS rule set (37 rules)
├── arch-analyzer-kotlin/          # the Kotlin frontend (the Kotlin compiler embedded, shape A)
│   └── src/main/resources/rules/  #   ★ the Kotlin rule set (36 rules)
├── arch-analyzer-go/              # the Go frontend (a vendored ANTLR grammar, shape A, Go 1.18 generics included)
│   └── src/main/resources/rules/  #   ★ the Go rule set (35 rules)
├── arch-analyzer-rust/            # the Rust frontend (a vendored ANTLR grammar, shape B: the traits, the macros, the generics and the lifetimes included)
│   └── src/main/resources/rules/  #   ★ the Rust rule set (36 rules)
├── arch-analyzer-audit/           # the audit of the measures (no product: four programs in all nine languages and the table of every measure of every entity of them in all nine of them)
├── tools/libclang/                #   libclang 18.1.1 (win_amd64), not in the repository; the system libclang is used when the directory is empty
├── tools/arkts-compiler/          #   the bundled ArkTS compiler (@ohos/typescript 4.2.3-r2)
├── docs/
│   ├── en/                          #   ★ the English documents (the default language of this repository)
│   │   ├── metric-definitions.md    #   ★ the definition of every metric, its literature source and its deviations
│   │   ├── metric-provenance.md    #   ★ the provenance ledger: the source of every measure and of every bad smell
│   │   ├── gap-list.md             #   ★ the gap list: what is still missing, what blocks it and what it costs
│   │   ├── language-frontend-roadmap.md  #   ★ the languages of the next round and the contract of the frontend shapes
│   │   ├── frontend-capability-audit.md  #   ★ the audit of the frontend capability of the nine languages
│   │   ├── cpp-frontend-guide.md   #   the implementation notes of the C++ frontend and its measured ABI results
│   │   ├── rust-support.md          #   ★ the Rust support: the evaluation, the work, the truth and the limits
│   │   ├── infusion-mechanics-and-plan.md  #   the mechanism analysis of inFusion and the implementation plan
│   │   └── design/                 #   ★ the four design reports
│   │       ├── 01-language-frontend-design.md  #   by language: one section per language + the comparison
│   │       ├── 02-metric-design.md  #   by metric: 117 calculators, 113 ids, four scopes
│   │       ├── 03-smell-design.md  #   by smell: 37 rules + 1 at the architecture layer + the differences between the languages
│   │       └── 04-usage-design.md  #   by use: CLI / library / CI / contract / environment
│   └── zh/                          #   the Chinese documents (the same file names, the Chinese text)
│       ├── README.md               #   the Chinese readme (the English one is the root README.md)
│       ├── metric-definitions.md
│       ├── metric-provenance.md
│       ├── gap-list.md
│       ├── language-frontend-roadmap.md
│       ├── frontend-capability-audit.md
│       ├── cpp-frontend-guide.md
│       ├── infusion-mechanics-and-plan.md
│       └── design/                 #   the four design reports (Chinese)
│           ├── 01-language-frontend-design.md
│           ├── 02-metric-design.md
│           ├── 03-smell-design.md
│           └── 04-usage-design.md
└── build/                         # the build output and the reports
`@

**Adding one language = adding one module + one SPI registration file**. The core, the CLI and the report layer need no change at all.

---

## 2. Layers and dependency direction

`@
   ┌─────────────────────────────────────────────────────────                                                        ┐
   │  language frontends   java / cxx / python / ts / js / ets                                                       │
   │               kotlin / go                                                                                       │
   │  Responsibility: source -> the intermediate model; no measure, no decision.                                     │
   └───────────────────────────┬─────────────────────────────                                                        ┘
                                                                                                                     │
   ┌───────────────────────────▼─────────────────────────────                                                        ┐
   │  core layer   arch-analyzer-core                                                                                │
   │                                                                                                                 │
   │   model/       the FAMIX model (Type/Method/Field +                                                             │
   │                ACCESS/CALL/REFER/INHERIT edges)                                                                 │
   │   metrics/     117 measures (SIZE / COHESION / COUPLING /                                                       │
   │                INHERITANCE / shape / relation / package / system)                                               │
   │   detection/   the rule language + the rule loading + the engine                                                │
   │   quality/     the quality model + QDI                                                                          │
   │   architecture/ the package dependency graph + the cycles                                                       │
   └─────────────────────────────────────────────────────────                                                        ┘
                                                                                                                     │
   ┌───────────────────────────▼─────────────────────────────                                                        ┐
   │  rules and thresholds   resources/rules/*.yml (reviewable)                                                      │
   │  every frontend has its own; the language-specific criteria stay in the rule file                               │
   └─────────────────────────────────────────────────────────                                                        ┘
`@

---

## 3. Build and run

`@powershell
# build (with all the unit tests)
$env:M2_HOME='D:\development\apache-maven-3.10.3'
$env:JAVA_HOME='D:\development\jdk-25.0.2'
$env:PATH="$env:M2_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
Set-Location 'D:\workspace\ArchAnalyzer'
& "$env:M2_HOME\bin\mvn.cmd" -B install
`@

The CLI entry point lives in the core (language neutral); just put the frontend jar on the classpath:

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-java\target\arch-analyzer-java-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-python\target\arch-analyzer-python-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-typescript\target\arch-analyzer-typescript-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-arkts\target\arch-analyzer-arkts-0.1.0-SNAPSHOT.jar;' +
      '<jackson / snakeyaml and the other dependencies>'

# a C++ project (it produces the JSON and the HTML)
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <the C++ source directory> --lang cxx -o build\report-cxx.json --html build\report-cxx.html

# a project that has a compilation database: every file is parsed with its own compile flags
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <the C++ source directory> --lang cxx --compile-commands build\compile_commands.json `
     -o build\report-cxx.json

# a Java project
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\report-java.json

# the dependency map as a page of its own (the report of the run links to it)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --deps-html build\deps-java.html

# the city of the system as a page of its own (the report of the run links to it)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --city build\city-java.html

# the same city with the measures of the reader on the channels: the height of a building is the
# complexity of its type, the colour is the complexity as well (a measure other than the defects
# is read in the four quarters of the values it takes in the city)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --city build\city-java.html --city-height CYCLO --city-color CYCLO --city-order LOC

# the inheritance of the system as a page of its own (the report of the run links to it)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --inheritance build\inheritance-java.html

# a Python project (the frontend calls the CPython interpreter of this machine to parse the sources)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <the Python source directory> --lang python -o build\report-python.json

# a TypeScript project (the compiler travels with the jar of the frontend; the frontend unpacks it and runs it with node)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <the TypeScript source directory> --lang typescript -o build\report-typescript.json

# a system that spans several languages: one run measures the whole of it
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <the directory that holds the sources of every language> --lang java,typescript `
     -o build\report-polyglot.json --html build\report-polyglot.html

# list the registered frontends
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main frontends

# write the model that a frontend sees as a language-neutral JSON (a frontend of another language writes the same format)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main dump-model `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\model.json

# analyze a model directly (the rules follow the language of the model)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     --model build\model.json -o build\report.json --html build\report.html

# the model of the run in the MSE format of the FAMIX metamodel (inFamix writes it, the polymetric views read it)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s arch-analyzer-java\src\test\resources\sample --lang java --mse build\model.mse

# the accuracy audit: how far the symbol resolution went, where it did not go, which measures rest on what
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main audit `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\accuracy.json --html build\accuracy.html
`@

CLI options:

| Option | Description |
|---|---|
| `-s, --source <dir>` | source root directory (required) |
| `-o, --output <file>` | JSON report output path (the machine-readable contract) |
| `--html <file>` | HTML report output path (self-contained single page, can be opened directly) |
| `--deps-html <file>` | dependency map output path: a self-contained page that draws the dependency graph; the report of the same run links to it |
| `--deps-level <x>` | the level the dependency map is drawn on: `package` (the default), `type`, `service` or `container`; the last two are the architecture the project declares |
| `--city <file>` | the city of the system as a page of its own: the packages are the districts, the types are the buildings, the height of a building is the lines of code it holds and its colour is the number of the defects in it |
| `--city-level <x>` | the level the city is drawn on: `package` (the default) puts the types in the districts, `type` puts the members of the types in them |
| `--city-height <measure>` | the measure the height of a building is bound to: `LOC` by default; any measure of the run of the type can be named, and `members` and `defects` are offered as well |
| `--city-width <measure>` | the measure the width of a building is bound to: `members` by default |
| `--city-color <measure>` | the measure the colour of a building is bound to: `defects` by default; a measure other than the defects is read in the four quarters of the values it takes in the city |
| `--city-order <measure>` | the measure that orders the buildings of a district: `LOC` by default; the biggest buildings are shown first and the rest is summed up into one block |
| `--inheritance <file>` | the inheritance of the system as a page of its own: the types are the boxes, the rows of the drawing are the depths of the inheritance tree, a solid line is an inheritance and a dashed line is a promise that a class keeps |
| `--mse <file>` | the model of the run in the MSE format of the FAMIX metamodel: the format inFamix writes and the polymetric views read, so that a tool of that family can open the model of this run |
| `--query <text>` | ask a question about the analysis and print the answer: `edge ...` asks about the dependencies, `entity ...` asks about the entities and their measures |
| `--query-output <file>` | write the answer of the question as JSON, so that a build can read it |
| `--impact <range>` | the reach of a change: the range of commits to read, for example `HEAD~3..HEAD`; the report names the entities the change reaches and how far it travels |
| `--rules <file>` | use a custom rule file; the `architecture.yml` in the same directory is read as well |
| `--lang <ids>` | force the use of a given frontend (`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`); several ids separated by commas make one run measure a system that spans several languages: the models of the languages are merged into one model, every language gets a namespace of its own, and the rules of a language are applied to the entities of that language only |
| `--compile-commands <file>` | read the `compile_commands.json` generated by CMake and parse every file with its own compile arguments |
| `--exclude <path>` | skip this path fragment (repeatable). Build output directories (`target` / `build` / `out` / `dist` / `node_modules` / `__pycache__` / `.git` etc.) are excluded by default |
| `--model <file>` | analyze a model file (the `archanalyzer.model.v5` written by a frontend of another language) |
| `--fail-on-high` | exit code 1 when HIGH/CRITICAL is detected (for CI) |
| `--fail-on <severity>` | gate on the severity: `HIGH` / `CRITICAL` / `MEDIUM` / `LOW` / `ANY` (case insensitive); `HIGH` includes CRITICAL and means the same as `--fail-on-high` |
| `--max-findings <n>` | exit code 1 when the number of findings is greater than n; 0 fails on any finding |
| `--architecture-only` | run the architecture layer only (the structural rules of `architecture.yml`), no design flaws |
| `--baseline <x>` | the threshold baseline: `academic` (the default), `adaptive` (the quantiles of the project under analysis), or the path of a baseline YAML file |
| `--quality-model <file>` | the quality model file: the mapping of the design properties onto the quality attributes and the weight of every attribute; the tool ships with a `quality-model.yml` |
| `--save-snapshot <file>` | write the snapshot of this run (the historical baseline: the findings, the thresholds, the QDI, the size of the project) |
| `--snapshot <file>` | compare this run with the snapshot of an earlier one |
| `--only-new` | report only the findings the snapshot does not know (needs `--snapshot`; with `--fail-on HIGH` it is the CI gate the mechanism analysis recommends) |
| `--probe <n>` | how many entities per measure the accuracy audit looks at while measuring what a measure depends on; 0 skips it |

### One run over several languages

A system that spans several languages is one system, so one run measures it as one.
`--lang java,typescript` reads the sources of both languages, merges the two models
into one model and analyses the whole of it at once: one pyramid, one quality index,
one report, one set of findings. Two languages may name their packages and their
types the same way, and a model that holds two types of the same name measures
neither of them, so every language gets a namespace of its own - the type
`core.Service` of the TypeScript sample reads `typescript.core.Service` in the
merged model. The rules follow the same line: the thresholds of a criterion follow
the conventions of the language the rule was written for, so the rules of a language
are applied to the entities of that language only.

Measured on the samples of the repository (8 types of Java and 8 types of TypeScript):
the packages, the types, the members, the lines of code, the complexity and the
findings of the one run are the sums of the two runs, and the quality index of the
system is one number (172.63 per thousand lines) instead of two (163.32 and 178.77).

### The model in the MSE format

MSE is the format of the FAMIX metamodel: the model of a system as a list of nodes,
and every node holding the measures of the entity it stands for. It is the format
inFamix writes and the format the polymetric views read, so `--mse <file>` hands the
model of the run to a tool of that family.

The file holds the language of the model, a namespace and a package for every package
of the model, a file anchor for every file, a class for every type, a method for every
member, an attribute for every field, the inheritance of the types, the data accesses
and the calls. The measures are the ones the readers of the format know: `CBO`, `NOA`,
`NOM`, `NOPUBM`, `DIT`, `LCC`, `LCOM`, `CPFD`, `RFC`, `TCC` and `WOC` for a class,
and `LOC`, `CYCLO`, `ATFD`, `MAXNESTING` and `NOPAR` for a method. A measure the run does not hold
is left out rather than guessed.

The free functions of a package belong to no type, and the readers of the format need
every method to belong to one, so a package that holds free functions gets a class of
its own and the free functions are the members of that class.

Measured on the samples of the repository: the file of the Java sample holds 8 classes,
75 methods, 233 lines of code and 124 of complexity - the numbers the report of the same
run holds. The parser of the format itself (the PEG grammar of the polymetric views)
reads the file: 349 nodes, the same 8 classes, the same packages and the same files. A file
of a system that spans two languages holds the classes of both, and the name of every
package carries the language in front of it (`java::com::example::app` and
`typescript::ts::shop`).

### Five views, one dataset

| | JSON (`-o`) | HTML (`--html`) | The dependency map (`--deps-html`) | The city (`--city`) | The inheritance (`--inheritance`) |
|---|---|---|---|---|---|
| Purpose | machine-readable contract: CI gating, regression comparison, consumption by external tools | a review page for humans: overview, pyramid, quality, flaw list, hotspots, dependencies, metrics | the shape of the architecture: the dependency graph, drawn in layers, with the cycles and the hubs | the size and the quality of the parts at a glance: the packages are the districts, the types are the buildings | the shape of the types: the tree of the classes and the tree of the contracts, and the promises that join them |
| Content | `system` / `modelCompleteness` / `thresholdBaseline` / `qualityModel` / `pyramid` / `relations` / `packages` / `qdi` / `flaws` / `metrics` | the same data presented section by section, every flaw can be drilled down to "condition / actual value / threshold"; the dependencies are one row per pair of packages, and every row opens the dependency map on that pair | the same edges, drawn: move and zoom, search, filter by kind, focus on one node or on one pair, and the export as a Mermaid diagram | the height, the width and the colour of a building are the measures the reader binds to the channels (`LOC`, `members` and the defects by default), and the roads between the districts are the dependencies of the model; the page names the measures it offers and the measures it is bound to | the types as boxes and the inheritance as lines: a row of the drawing is a depth of the tree, a solid line is an inheritance and a dashed line a promise, and the table below the drawing names the depth, the children, the promises and the descendants of every type |
| Dependencies | none | none (styles, scripts and data are all inlined, a double click opens it) | none (the drawing is computed on the server and the page carries it) | none (the drawing is computed on the server and the page carries it) | none (the drawing is computed on the server and the page carries it) |

The quality index is normalised by two line counts: the lines of code, the comments and the blank lines
included, and the lines of code that carry code. inFusion publishes only the first one and the mechanism
analysis asks for both, so the JSON report holds `normalizedPerKloc` and
`normalizedPerKlocEffective` next to `totalLoc` and `totalEffectiveLoc`, and the
page shows both. The report also says what one defect of a kind is worth: the number of the defects, the
worth of one of them and the worth of all of them.

---

## 4. Rule files (all thresholds externalised)

| File | Count | Covered defects |
|---|---|---|
| `core rules/class-flaws.yml` | 21 | God Class, God Class (inFusion form), Blob Class, Data Class, Schizophrenic Class, Distorted Hierarchy, Unnecessary Coupling, Underutilized Interface, Excessive Coupling, Data Clumps, Refused Bequest, Tradition Breaker, Middle Man, Utility Class, Duplicated Code, Significant Sibling Duplication, Significant Internal Duplication, Divergent Change, Speculative Generality, Shotgun Surgery, Exposed State |
| `core rules/method-flaws.yml` | 8 | Feature Envy, Intensive Coupling, Long Method, Blob Operation, Complex Method, Long Parameter List, Message Chains, Deep Nesting |
| `core rules/package-flaws.yml` | 6 | SAP Breaker, Unstable Dependencies, Significant External Duplication, God Module, Blob Module, Data Module |
| `cxx rules/cxx-flaws.yml` | 32 | one to one with the above, the criteria are adjusted to C/C++ semantics |
| `python rules/python-flaws.yml` | 33 | one to one with the above, the criteria are adjusted to Python semantics (indentation, parameters, attributes) |
| `typescript rules/typescript-flaws.yml` | 33 | one to one with the above, the criteria are adjusted to TypeScript semantics (attribute access, class members) |
| `typescript rules/javascript-flaws.yml` | 33 | one to one with the above, the criteria are adjusted to JavaScript semantics (no interfaces, no accessor conventions) |
| `arkts rules/arkts-flaws.yml` | 33 | one to one with the above, the criteria are adjusted to ArkTS semantics (`build()` is the UI building method) |
| `kotlin rules/kotlin-flaws.yml` | 33 | one to one with the above, the criteria are adjusted to Kotlin semantics (`val`/`var`, `data class`) |
| `go rules/go-flaws.yml` | 31 | one to one with the above; Go has no implementation inheritance, so `REFUSED_BEQUEST` does not apply and was deleted, the remaining criteria are adjusted to Go semantics |
| `rust rules/rust-flaws.yml` | 32 | one to one with the above; Rust has no class inheritance, so `REFUSED_BEQUEST` does not apply and was deleted, the remaining criteria are adjusted to Rust semantics |
| `core rules/architecture.yml` | — | the thresholds of the architecture layer (structural decisions) |

The thresholds live in a baseline file, and the rules refer to them by name:

| File | What it holds |
|---|---|
| `core baselines/academic-baseline.yml` | the academic baseline (**14 constants**): FEW=5, VERY_HIGH=47, TIGHT_COHESION=0.333, WOC_GOD_CLASS=65, ATFD_FEATURE_ENVY=5, LAA_FEATURE_ENVY=0.333, CYCLOMATIC_HIGH=10, LOC_BLOB_CLASS=1000, DEPTH_HIERARCHY_MAX=6, CPFD_MANY=3, and the four ends of the two industry ranges of the inheritance ratios (ND_RANGE_LOW=0.2, ND_RANGE_HIGH=0.6, HIT_RANGE_LOW=0.1, HIT_RANGE_HIGH=0.3); every constant says where it comes from |

A `${VERY_HIGH}` in a rule is replaced by the number while the rule file is read - a
reference to a constant that nobody defined is an error, not a zero. The command line
picks the baseline with `--baseline academic|adaptive|<file>`: `adaptive` replaces three
thresholds with the quantiles of the project under analysis (VERY_HIGH from the 90th
percentile of WMC, FEW from the 90th percentile of the class-level ATFD, TIGHT_COHESION
from the 10th percentile of TCC; the academic baseline is the fallback when there are too
few values). The head of the report says which thresholds were in effect and where each
of them comes from.

The third layer is the **historical baseline** a team accumulates itself: every run writes
a snapshot of itself with `--save-snapshot` (the findings, the thresholds that produced
them, the QDI, the size of the project), the next run compares with it through
`--snapshot`, and `--only-new` reports only the findings that are new - together with
`--fail-on HIGH` that is the CI gate the mechanism analysis recommends. The thresholds
travel with the snapshot, so a comparison of two runs that were judged against different
thresholds says so instead of pretending that the difference is a change of the code.

The full shape of one rule:

`@yaml
- id: GOD_CLASS
  name: God Class
  scope: TYPE
  condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"
  severity: MEDIUM
  weight: 1.0
  designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
  advice: Split the responsibilities (Extract Class) and move the unrelated data accesses out
  severityBands:
    - when: "wmc >= 100 and atfd_max > 10 and tcc < 0.2"
      severity: HIGH
      score: 3.0
`@

The condition expression language (**no script engine**, it only does numeric comparison and arithmetic):

| Syntax | Description |
|---|---|
| `a > 5`, `a >= 5`, `a == 5`, `a != 5` | comparison |
| `and` / `or` / `not` | boolean combination, parentheses can group |
| `+ - * /` | arithmetic |
| `abs(x)`, `min(a,b)`, `max(a,b)` | built-in functions (a whitelist) |
| `few`, `very_high` | constants defined inside the rule (the `variables:` section) |
| `${VERY_HIGH}` | a threshold constant of the baseline file (`baselines/academic-baseline.yml`), replaced by its number while the rule file is read |

---

## 5. Key design decisions

1. **Data access is modelled uniformly as `providerType#attribute`**.
   In Java, foreign data is usually reached through a getter; if only direct field accesses were counted, ATFD would always be 0,
   and Feature Envy and God Class would lose all their power. Field reads and getter calls are therefore modelled as the same kind of edge.
2. **CBO is bidirectional**. Counting only outgoing calls would wrongly judge a data class that is only called and calls nobody as having zero coupling.
3. **The class-level aggregate metrics are explicitly named**: `afd` (average foreign attribute access), `atfd_max`, `laa_min`,
   `nom_acc`, `wmc_sub`, which avoids the confusion of applying method-level metrics directly to a class.
4. **Isolated packages do not take part in the SAP decision**. `ce + ca > 0` is the guard condition: a package that nobody depends on has no stability that could be violated.
5. **The same id may exist in several scopes**. `cyclo` is its own complexity at method level and a sum at class level;
   the rules automatically take the matching implementation according to their own scope.
6. **Every frontend ships its own rule set** (`SourceFrontend.defaultRules()`).
   The metrics and the decision engine are the same set; all language differences live in the externalised YAML.
7. **Cross-language consistency is guaranteed by tests**. The Java version of the same piece of code and its
   C++ / Python / TypeScript / Kotlin / Go / ArkTS version must be equal one by one in complexity / nesting depth / parameter count / attribute count / member count
   (`CrossLanguageConsistencyTest`); the Kotlin and C/C++ tests additionally compare LOC / NLOC.
   This test caught a real defect of the Java frontend during development, namely that it "never registered parameter types".
   **The coupling family is compared across the languages as well** (the number of call relations, FANOUT / FANIN / CBO / AFD / ATFD / FDP / LAA):
   each pair of samples carries a collaborator that the sample calls into and whose state it reads, so the coupling is a fact of the model rather than a number that has to be taken on trust.
   **Every measure has an absolute truth of its own**: the hand-built model of the core engine carries a
   hand-computed expectation for each of the 113 metric ids, and the meta test
   `everyMeasureHasAValueCountedByHand` turns "a metric that is added without one" into a failing build;
   each of the eight frontends reads a sample small enough to be counted with a pencil and asserts the
   complexity, the nesting depth, LOC/NLOC, the visibility, the decision about an accessor and the
   coupling family as absolute values (the `MetricGroundTruthTest` family, 96 cases in all).
8. **The libclang binding uses FFM instead of JNA** and probes the ABI differences of CXDiagnostic at run time,
   see [`docs/en/cpp-frontend-guide.md`](docs/en/cpp-frontend-guide.md).
9. **The name of a member carries its parameter count** (`Shape::area(0)`, `Customer.getName(0)`).
   Both C++ and Java allow same-named overloads, so the name alone cannot locate the one that is called.
   Call edges must therefore be matched by "name + arity", with a fallback on a unique match of the qualified name.
   —— In development it was exactly this point that made the call edges on the Java side always 0, so the `CALLERS` (shotgun surgery) metric was useless.
10. **The code that belongs to no type hangs on the package**. A large amount of C/C++ code is free functions and global variables,
    they belong to no class but they do belong to this package. The package is the only container able to carry them;
    if there is nowhere to put them, such code disappears completely from the metrics, the rules and the reports.
11. **When the same entity is reported by several translation units the larger one wins, not the union**.
    The declaration in the header and the definition in the source file are two reports of the same member:
    the size takes the larger, the line hash takes the longer one, the parameters are replaced as a whole set.
    Taking the union would inflate NLOC and the duplicated code rate.
12. **The model also stores the four kinds of relation edge** (ACCESS / CALL / REFER / INHERIT),
    they are the evidence of the coupling and cohesion metrics, and the `relations` section of the report exposes the edges themselves.
13. **The metric layer only reads the edges of the model**. The audit found that the old implementations of CBO, FANIN, FANOUT, the package level CE/CA/IF/D
    and the cycle dependency detection do not read these edges, so "a type of another package written in a signature" is completely invisible to coupling.
    Now `MetricContext` builds one index and five chains share it —— fix one place, five places become more accurate at the same time.
14. **CBO counts "whom I depend on + who calls me", not "who writes me in a signature"**.
    The latter would give a widely used enum a coupling of hundreds; "how many use me" is the job of FANIN.
15. **Duplicated code is judged by consecutive blocks, not by single lines**. The single-line measure is dominated by noise lines such as `"}"`,
    so almost every class is judged duplicated. Now a block is 5 consecutive lines, the cross-type and the same-type cases are counted separately.
16. **Across languages only the model is shared, not the thresholds**. In the YAML of Java / C/C++ / Python / TypeScript,
    only the places where the language really differs change the threshold (indentation depth, parameter count, accessor conventions).
17. **The Python frontend takes the "call the authoritative parser" route**: the frontend calls the `ast` module of the local CPython
    to extract the facts as JSON, the Java side only projects them. This is isomorphic to the C/C++ frontend depending on libclang.dll ——
    the frontend depends on the language runtime instead of carrying an approximate parser of its own.
18. **The components of a record and its implicit accessors both enter the model**. The components of a Java record are its state,
    the accessors generated by the compiler are methods that can be called. Without modelling them a record has no state in the model,
    the code that reads it does not count as "accessing somebody else's data", and ATFD is systematically too low.
    The price is that a record is hit by the DATA_CLASS criterion —— this is consistent with how this tool treats `struct`
    in C/C++ (a value object is a data class).
19. **The build output does not take part in the analysis by default**. The directories `target/`, `build/`, `node_modules/`, `__pycache__/`,
    `.git/` hold copies of the sources; not looking at them means the same class would be counted twice,
    and the copies would be treated as "duplicated code". Where something has to be kept, use `--exclude` to add it back explicitly.
20. **The frontends need not be implemented in the same language**. The core only knows the intermediate model and does not care which language
    the frontend that produces it is written in. There are therefore two routes: an **in-JVM frontend** (implements `SourceFrontend`) and an **out-of-process frontend**
    (implemented in any language, writing the language-neutral model JSON `archanalyzer.model.v5`).
    The contract is already implemented: `ModelJson` (the schema), `ModelImporter`, `ModelExporter`,
    plus the paired CLI commands `dump-model` and `analyze --model`.
    The lossless round trip is watched over by `ModelJsonRoundTripTest` with real sample projects:
    the model is written as JSON and read back, and every metric value of every entity and every flaw stays unchanged.
    See [`docs/en/language-frontend-roadmap.md`](docs/en/language-frontend-roadmap.md).
21. **The TypeScript frontend is the first "out-of-process" frontend**. It is not written in the JVM: the Java side only
    unpacks the TypeScript compiler, runs the projection script with node and reads back the produced model JSON.
    The projection script is pure JavaScript and takes the types directly from the **type checker** of the official TypeScript compiler
    (`ts.Program` + `TypeChecker`), without regexes or approximate guessing.
    The language libraries (`lib.*.d.ts`) are unpacked together with the frontend —— without them the checker treats everything as `any`.
    The compiler comes in as a webjar through the Maven dependencies and is packed into the frontend jar,
    so **no npm and no network access are needed**; only node itself is a prerequisite at run time (`ARCHANALYZER_NODE` can override it).
22. **Use the type information when it is available, never force it**. The languages with a type checker (TypeScript, ArkTS,
    and JavaScript with `allowJs` + `checkJs`) always take **the real types given by the compiler**, they never guess with syntactic inference;
    the languages without a type checker (the tree-sitter route of Go and the like) fall back to the syntactic level,
    and whatever cannot be inferred is skipped, never guessed. The type resolution of the frontend is therefore **a replaceable layer**:
    changing the parser changes only this layer, the model and the rules stay untouched.
23. **Both frontend shapes coexist, every language picks its own**. TypeScript / JavaScript / ArkTS go **out-of-process**
    (the projection script is JavaScript and uses the TS compiler); Java / C/C++ / Python / Kotlin / Go go
    **in-JVM**. The former proves that the frontends need not be written in the same language, the latter proves that shape A still holds ——
    the models produced on both sides are the same one, so the metrics and the rules are shared outright.
24. **A frontend with missing dependencies must not bring the command line down**. The frontends are discovered through `ServiceLoader`, and a frontend
    with missing dependencies makes its class loading fail —— if that is not handled, **every** language would become unavailable with it.
    The registry therefore loads the frontends one by one, a broken one is only recorded and reported, and the rest keep working.
25. **The model records facts, the metrics are functions of those facts**. The contract v2 records two facts more: the **visibility**
    (the `visibility` of the members and of the attributes) and the **returned type** (the `returnTypeFqn` of a member).
    Both are filled in by the frontend, because only the frontend knows the access rules of the language and the way the code writes its types.
26. **The accuracy audit is a command of its own**. `audit` answers "can these numbers be taken", not "is the code good":
    the resolution of the four kinds of reference (type reference / attribute access / method call / inheritance),
    the list of the references that were not found (with the file, the line, the name and the reason),
    and the applicability of every measure together with the kinds of reference it rests on.
    **The dependencies are measured, not declared**: a measure whose value changes when a kind of reference is
    taken out of the model is a measure that reads that kind, so the table cannot drift away from the implementation.
    **"Not counted" is not "resolved"**: when a measure rests on a kind of reference that the frontend never
    counted, its numbers can still be computed, but nothing says how well the references behind them were
    resolved - the rate is empty, not 100%. The audit names those measures apart
    (`unmeasuredDependencies`), and the verdict cannot be `COMPLETE` while any of them exists.
    The audit changes no threshold and produces no defect.
    The visibility is what makes the measure `NPA` (the public attributes) possible;
    the returned type makes it visible in the model what a method gives back, and it puts the coupling between a member and the type it returns into the edges.
    The rule of every language is in [`docs/en/metric-definitions.md`](docs/en/metric-definitions.md) §0.6.

---

## 6. Roadmap

| Milestone | Content | Status |
|---|---|---|
| M0 | multi-module skeleton, SPI, report contract | ✅ |
| M1 | FAMIX intermediate model + metric engine + unit tests | ✅ |
| M2 | decision engine + externalised rules + Java frontend end to end | ✅ |
| M3 | **C/C++ frontend (libclang) + two-frontend consistency checking + metrics/rules extended to 68/24** (from M5 on they are extended to 100/26) | ✅ |
| M4 | HTML report, incremental analysis, IDE integration, project-adaptive thresholds | HTML ✅ / the rest ⏳ |
| M5 | **accuracy audit and correction of the metrics + Python frontend (CPython ast)** | ✅ |
| M6 | **the frontend shapes are opened up (out-of-process frontend + language-neutral model contract) + JS / TS / ArkTS / Kotlin / Go frontends** | all ✅ (the contract + five new frontends), see [`docs/en/language-frontend-roadmap.md`](docs/en/language-frontend-roadmap.md) |

---

## 7. Currently known limitations

- The templates of C/C++ are modelled by their declaration and by their instantiation: the body of a template is visible in two places - when a header is parsed **as a translation unit of its own**, libclang holds the statements of the body of a member of a pattern right away; when the template is only instantiated implicitly **where it is used**, that parse holds the declaration of the member, and **the frontend parses a file a second time** for that - it adds the explicit instantiations that the project writes itself, together with the arguments that its own code uses, at the end of the file and parses the file again, so the statements, the state reads and the calls inside a template enter the model, and the second parse does not lose a body that was already seen; **a header is parsed with the flags of the translation unit that includes it**, so the include paths and the macros of the compile database are not lost and the standard library headers are found; the macro expansions are merged by FQN;
- The thresholds start from the academic baseline (Lanza & Marinescu: FEW=5, VERY_HIGH=47, TCC<1/3, LAA<1/3),
  and one round of calibration was done on the 1 ten-thousand lines of Java of this repository itself (see `docs/en/metric-definitions.md` §12);
  **this round calibrated on a real project for the first time** (the standard library of Python 3.15 on this machine: 2678 files / about 1 076 000 lines of source),
  and the hit rate of every threshold and of every rule is written down in §12.2 and §12.3 of the same document;
  the precision across projects has still not been calibrated on a large scale;
- The accessors of C/C++ are recognised: a member that only reads or writes one field of its own type and does nothing else is an accessor, so `NOM_ACC` and `WMC_SUB` say something for C and C++;
- Only the literal names of the dynamic attributes of Python are visible (`setattr`, `getattr` and `delattr` with a literal name are in the model; a name that is a variable stays invisible; the dictionary style attributes `obj.__dict__["x"]` are in the model as well);
- The TypeScript frontend uses the **real types** of the compiler: the inherited fields, the cross-file references and the alias imports
  are all computed accurately. What still cannot be inferred (an unannotated `any`, a dynamic subscript, a dynamic member of a union type) is **skipped, never guessed**;
  therefore a project-internal type that is used **without an import** is no longer linked by name —— that is the price of "never guessing", not a defect;
- The TypeScript frontend requires node on this machine (on the PATH, or pointed at by `ARCHANALYZER_NODE`);
- Go has no implementation inheritance: an INHERIT edge only means an interface embedding, so the inheritance family of metrics measures the depth and the width of the interface embedding;
  `REFUSED_BEQUEST` does not apply to Go and has been deleted from the rule set of Go (35 rules instead of 37);
- Go does no cross-expression inference (the type of `x := f()` is not inferred), the type of a call result is not propagated,
  and the ATFD / FDP of these places are too small;
- The UI tree of ArkTS is in the model now: the builder calls of the declarative ArkUI DSL enter it as calls of a free function of
  the package that writes the tree, and the name of the project wins over the name of the framework; what stays is that the coupling
  of a type does not count the builders, and that the tree with chained attributes is not read by the compiler that travels with the repository;
- The types of JavaScript rely on inference: the fields without JSDoc and the callback parameters are all `any` and are not counted as references;
- **the `UNDERUTILIZED_INTERFACE` of JavaScript has another marker**: JS has no interface syntax, so the criterion falls on the **exported types** (`is_exported == 1 and fanin == 0 and nom >= 1`), and "no module depends on it" means that nothing inside the analysed scope does;
  the rule is kept in the rule set so that the nine languages can be aligned rule by rule, the reason is written in the rule file and in the tests;
- **`ATFD_W` is not comparable across languages**: only Java and Kotlin can recognise "read through an accessor",
  the other five languages always judge it as a direct access (`ATFD_W = 2 × ATFD`). No rule uses this metric, the flaw decisions are not affected;
- **A Python "owner whose type cannot be inferred" is not a gap of the model**: when the owner is known to be a type of the project,
  an attribute access or a call was looked for and not found, so it is recorded as unresolved, with the file, the line, the name and the reason;
  when the owner cannot be inferred the frontend skips it and builds neither an edge nor a gap;
- A Java project has to **organise its directories by package name**: when the directory structure does not match the `package` declaration, the symbol solver cannot find the superclass of the same package,
  and the inheritance edges are lost (measured: 50% completeness with a flat directory, 100% when it is organised by package);
- **The standard library types of C/C++ do not enter the model**: the types whose qualified name starts with `std::` are skipped already in the collection phase,
  and the types derived from a standard library base class (including an aliased base class and a template base class) **produce no gap of the model**, so the standard library package is not reported as a false positive of SAP Breaker;
  but the implementation detail namespaces of libstdc++ (`__gnu_cxx` / `__cxxabiv1`) and the types of the third party headers brought in with `-I` still enter the model;
- **The source files of `compile_commands.json` of C/C++ must use absolute paths**: a relative path cannot be removed, libclang fails to parse it (0 types);
  `-I` written together with the path (`-ID:/path`) is supported as well now;
- The SARIF report is not done (JSON + HTML already cover the two scenarios of CI and review);
- This machine has no C compiler, the standard library headers (`<cmath>`, `<vector>` etc.) are not found,
  and the code that mentions standard library types loses its types; a real project should provide `compile_commands.json`.

---

## 8. Documentation

Every document exists in two languages: the English one in [`docs/en/`](docs/en/), the Chinese one in
[`docs/zh/`](docs/zh/). The file names are identical, so the switch is one link, and every document carries the
switch at its head. English is the default (this README is the English one, the Chinese readme is
[`docs/zh/README.md`](docs/zh/README.md)).

| Document | Content |
|---|---|
| [`docs/en/metric-definitions.md`](docs/en/metric-definitions.md) | the definition of every metric, its literature source, the deviations made on purpose, and the threshold calibration record |
| [`docs/en/metric-provenance.md`](docs/en/metric-provenance.md) | the provenance ledger: every one of the 113 measure ids and of the 36 bad smell rules points at a paper, at the help documentation of a tool or at a catalogue of smells, sorted into the three grades literature / derived / defined by this tool |
| [`docs/en/gap-list.md`](docs/en/gap-list.md) | the gap list: what is still missing, what blocks it and what it costs, in the seven areas model / rules / metrics / frontends / engine / tests / documentation |
| [`docs/en/design/01-language-frontend-design.md`](docs/en/design/01-language-frontend-design.md) | by language: one section for each of the nine languages (shape, parser, type strategy, sample numbers, known limits) + the side-by-side comparison + the cost of adding a language |
| [`docs/en/design/02-metric-design.md`](docs/en/design/02-metric-design.md) | by metric: 117 calculators / 113 ids / four scopes, the complete metric table, one id in several scopes, the metrics that are always 0 |
| [`docs/en/design/03-smell-design.md`](docs/en/design/03-smell-design.md) | by bad smell: the criterion and the severity band of each of the 36 kinds, the thirteen cross-language differences, the dead rules, the expression language, the QDI algorithm |
| [`docs/en/design/04-usage-design.md`](docs/en/design/04-usage-design.md) | by usage: command line, library embedding, CI gating, model contract, environment requirements, extension steps, troubleshooting |
| [`docs/en/cpp-frontend-guide.md`](docs/en/cpp-frontend-guide.md) | the implementation record of the C++ frontend and the measured ABI conclusions |
| [`docs/en/frontend-capability-audit.md`](docs/en/frontend-capability-audit.md) | the audit of the frontend capability of the nine languages: what every language can measure, what it cannot, and why |
| [`docs/en/metric-audit.md`](docs/en/metric-audit.md) | the audit of the measures: every one of the 113 measure ids in every language, cell by cell - 217 cells and 1953 numbers for the first program, 807 cells and 7193 numbers for the second one, the fourteen measures of the third one and the eleven measures of the fourth one, all of them written in all nine languages - and the findings it produced |
| [`docs/en/metric-capability-audit.md`](docs/en/metric-capability-audit.md) | the capability audit of the measures: what each of the 108 measures can mean in each of the nine languages - 972 cells, a verdict for every cell - and the gaps it found | 
| [`docs/en/rust-support.md`](docs/en/rust-support.md) | the Rust support: the evaluation of the three parser options, the measurement of the grammar over 28 real crates, the two decisions Rust forces on the model, what was built, the truth of its rules and the limits of the parser |
| [`docs/en/language-frontend-roadmap.md`](docs/en/language-frontend-roadmap.md) | the list of the languages of the rounds (JS / TS / ArkTS / Kotlin / Go / Rust), the frontend shapes and the model contract, the order and the risks |
| [`docs/en/infusion-mechanics-and-plan.md`](docs/en/infusion-mechanics-and-plan.md) | the complete mechanism analysis of the three-stage reasoning engine of inFusion, the criteria and the threshold sources of the 24 kinds of defect, the implementation mapping table in the Java context |
| [`docs/en/archguard-benchmark.md`](docs/en/archguard-benchmark.md) | the benchmark against ArchGuard: what the platform of Thoughtworks does, what this tool does not do, the ten gaps that were found, the dependency map that closed four of them and the table of the dependencies that closed a fifth |

---

## 9. Licence

The code of this repository is published under the **MIT** licence; every source file
carries the same notice at its head, the text itself is in [`LICENSE`](LICENSE).
The ANTLR grammar vendored by the Go frontend (`arch-analyzer-go/src/main/antlr4/`)
comes from the `golang/` grammar of antlr/grammars-v4 and keeps its own BSD-3 notice
at the head of the grammar files. The ANTLR grammar vendored by the Rust frontend
(`arch-analyzer-rust/src/main/antlr4/`) comes from the `rust/` grammar of the same
collection and keeps its own MIT notice at the head of the grammar files; the five local
patches are written down in the files themselves.
