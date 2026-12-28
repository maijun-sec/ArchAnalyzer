> **English** | [../../zh/design/04-usage-design.md](../../zh/design/04-usage-design.md)

Usage Design Report

## 1. Three ways to use it

| Way | Entry point | Fits | Requires |
|---|---|---|---|
| **Command line** | `io.github.maijunsec.archanalyzer.core.cli.Main` | CI gates, human review, batch runs | the frontend jars on the classpath |
| **As a library** | `Analyzer` / `FrontendRegistry` / `RuleLoader` | a custom tool, a platform integration, a unit test | writing Java code |
| **Model contract** | `archanalyzer.model.v5` | a frontend outside the JVM, a frontend in another language, an archive | `dump-model` writes it, `analyze --model` reads it |

All three consume the **same thing**: sources in, a report out. The difference is one contract in the
middle.

## 2. The command line

### 2.1 The three commands

```
io.github.maijunsec.archanalyzer.core.cli.Main analyze      analyze sources or a model, write the reports
io.github.maijunsec.archanalyzer.core.cli.Main audit        audit how far the numbers of a run can be trusted
io.github.maijunsec.archanalyzer.core.cli.Main dump-model  write the model as language-neutral JSON
io.github.maijunsec.archanalyzer.core.cli.Main frontends   list the registered frontends
```

The measured output of `frontends` on this machine:

```
Registered frontends:
  cxx -> C/C++ (libclang)
  java -> Java
  python -> Python (CPython ast)
  typescript -> TypeScript (TypeScript compiler)
  javascript -> JavaScript (TypeScript compiler)
  arkts -> ArkTS (ArkTS compiler)
  kotlin -> Kotlin (Kotlin compiler)
  go -> Go (ANTLR grammar)
```

> A frontend whose dependency is missing does not take the others down: the registry loads every
> frontend on its own, and a broken one is only listed under `could not be loaded`. That rule is a
> design constraint of the command line, not a nicety.

### 2.2 The options of `analyze`

| Option | Meaning |
|---|---|
| `-s`, `--source <dir>` | the source root (mutually exclusive with `--model`) |
| `-o`, `--output <file>` | where the JSON report is written |
| `--html <file>` | where the HTML report is written (self-contained single page) |
| `--lang <id>` | force a frontend (`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`) |
| `--model <file>` | analyze a model file (mutually exclusive with `--source`) |
| `--rules <file>` | use a custom rule file; the `architecture.yml` next to it is read as well |
| `--compile-commands <file>` | read the `compile_commands.json` produced by CMake (C/C++ frontend) |
| `--exclude <path>` | skip this path fragment (repeatable) |
| `--fail-on-high` | exit with code 1 when a HIGH or CRITICAL flaw is found (CI gate) |
| `--baseline <x>` | the threshold baseline: `academic` (the default), `adaptive` (the quantiles of the project), or the path of a baseline YAML file |
| `--quality-model <file>` | the quality model file: the mapping of the design properties onto the quality attributes and the weight of every attribute; the tool ships with a `quality-model.yml` |
| `--save-snapshot <file>` | write the snapshot of this run (the historical baseline) |
| `--snapshot <file>` | compare this run with the snapshot of an earlier one |
| `--only-new` | report only the findings the snapshot does not know (needs `--snapshot`) |
| `--probe <n>` | how many entities per measure the audit looks at while measuring what a measure depends on; 0 skips it |

**The directories that are skipped by default** (no need to exclude them one by one):

```
target build out dist obj node_modules __pycache__ .venv venv .tox
.mypy_cache .pytest_cache .ruff_cache .cache .next .nuxt .gradle
.idea .vscode .git .svn .hg cmake-build-debug cmake-build-release
```

The reason is simple: those directories hold **copies** of the sources. Looking at them counts the
same class twice and reports the two copies as duplicated code.

### 2.3 The exit codes

| Code | Meaning |
|---|---|
| `0` | finished normally (there may be flaws, but the gate threshold was not reached) |
| `1` | the analysis failed (an exception), or `--fail-on-high` was given and a HIGH / CRITICAL flaw was found |
| `2` | usage error (a missing argument, an unknown option, no usable frontend) |

### 2.4 What the command prints

```
=== ArchAnalyzer summary ===
Packages: 3   Types: 8   Methods: 75   LOC: 233
Model completeness: 100.0% resolved (0 unresolved of 253)
QDI: total=38.05  normalized=163.32 per KLOC
Thresholds: academic (14 constants)

Detected flaws:
  1. [MEDIUM  ] Feature Envy                        ...\sample\com\example\app\GodClass.java:155
       [ok] fdp <= 5.0 (actual fdp=2, threshold 5)
       [ok] atfd > 5.0 (actual atfd=9, threshold 5)
       [ok] laa < 0.333 (actual laa=0, threshold 0.333)
```

Every flaw carries its decision trace: which sub-condition failed, what the actual value was and
what the threshold was.

The thresholds come from the baseline file (`baselines/academic-baseline.yml`). The
`Thresholds:` line says which baseline was in effect; the `thresholdBaseline` section of
the JSON report and the "Threshold Source" section of the HTML report give the
value of every threshold and where it comes from. With `--baseline adaptive` the three
distribution shaped thresholds are taken from the quantiles of the project under analysis
(VERY_HIGH from the 90th percentile of WMC, FEW from the 90th percentile of the class-level
ATFD, TIGHT_COHESION from the 10th percentile of TCC; the academic baseline is the
fallback when there are too few values), and every other threshold stays where it is.

### 2.5 A typical session

```powershell
# build
$env:M2_HOME='D:\development\apache-maven-3.10.3'
$env:JAVA_HOME='D:\development\jdk-25.0.2'
$env:PATH="$env:M2_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
& "$env:M2_HOME\bin\mvn.cmd" -B install          # run it on the root pom.xml

# analyze a Java project (JSON + HTML)
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java -o build/report.json --html build/report.html

# analyze a C++ project that has a compilation database
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s cpp-src --lang cxx --compile-commands build/compile_commands.json -o build/report-cxx.json

# store the model as a contract file for a frontend in another language
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main dump-model -s src/main/java --lang java -o build/model.json

# analyze a model (the rules follow the language of the model)
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze --model build/model.json -o build/r.json --html build/r.html
```

> **Note**: maven must be run on the root `pom.xml`. Running it inside a module builds only that
> module.

### 2.6 The accuracy audit: can these numbers be taken

`analyze` answers "what is wrong with the code". `audit` answers a different question:
**can the numbers themselves be taken**. There are two kinds of numbers in a report: the ones the
frontend measured from the source text (lines, complexity), and the ones the metric engine derived
from the model. The second kind is only as good as the model, and the model is only as good as the
references that were resolved.

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main audit `
     -s src/main/java --lang java -o build/accuracy.json --html build/accuracy.html
```

The audit gives three tables:

| Table | Content | The question it answers |
|---|---|---|
| **Resolution** | the total, the resolved, the unresolved and the ratio of each of the five kinds of reference (type reference / attribute access / method call / inheritance / global access) | is the symbol resolution accurate |
| **The unresolved references** | every reference that was not found: the file, the line, the name and the reason | where it went wrong and why |
| **The applicability of the measures** | the scope, the number of entities, how many could be computed, the coverage, the number of zeros and the smallest / middle / largest value of every measure | which measures can be computed at all |

A fourth thing is **measured rather than declared**: which kinds of reference a measure rests on.
The audit rebuilds the model once per kind, takes that kind out of it and looks at whether the value
of every measure changes; if it does, the measure reads that kind. The table therefore cannot drift
away from the implementation —— change the implementation and the table follows.

The verdict has three states, and none of them carries an invented threshold:

| State | Meaning |
|---|---|
| `COMPLETE` | every kind of reference the measures rest on was counted, and every one of them was found |
| `INCOMPLETE` | some references were not found, or a kind the measures rest on was never counted; the findings name them |
| `UNMEASURED` | the frontend looked for no reference at all, so nothing can be said |

**The audit changes no threshold and produces no defect.** It only puts "how complete is the model
the conclusions rest on" on the table.

## 3. How the report is consumed

### 3.1 The nine sections of the JSON report

| Section | Content | Used by |
|---|---|---|
| `system` | the name of the system | people |
| `modelCompleteness` | total references / unresolved / resolution ratio, plus the resolution per kind of reference | the gate (a low ratio means the report cannot be trusted) |
| `pyramid` | packages / types / methods / lines / average complexity | people |
| `relations` | the raw evidence of the five kinds of edges | tools |
| `packages` | coupling, instability and the distance from the main sequence per package | tools |
| `qdi` | the quality deficit (total, per KLOC, grouped by flaw and by property) | the gate |
| `flawCounts` | how many flaws of each kind | the gate |
| `flaws` | the flaws themselves (with evidence, decision trace and advice) | people and tools |
| `metrics` | the value of every metric for every entity | tools |

Two views of the same data: JSON for the machine, HTML for the person. The HTML page is
self-contained (styles, scripts and data are inlined), so it opens with a double click.

### 3.2 How to read the QDI

```
QDI total      = Σ (flaw score × the weight of the quality model)
QDI normalized = 1000 × QDI total / LOC
```

Only the normalized value is comparable: the total grows with the size of the project, the debt per
KLOC does not.

## 4. The CI gate

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java -o build/report.json --fail-on-high
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }   # a HIGH or CRITICAL flaw fails the build
```

Four gate strategies that are worth combining:

| Gate | How | Fits |
|---|---|---|
| **Severity gate** | `--fail-on-high` | a team with a design standard, where no new HIGH may appear |
| **Quality debt gate** | read `qdi.normalized` from the JSON and fail above a threshold | a project with a long term trend, where the debt must not grow |
| **Completeness gate** | fail when `modelCompleteness.resolutionRatio` is below a threshold | a fast moving project, or a new language frontend |
| **Regression diff** | diff two reports (use `dump-model` + `analyze --model` to get a comparable model) | a refactoring, where the design must not drift |
| **New flaw gate** | `--save-snapshot` to archive → `--snapshot` + `--only-new` + `--fail-on HIGH` | a team with a historical baseline, where only the change of this commit matters |

The snapshot gate in full (the first of the three gates the mechanism analysis recommends):

```powershell
# archive the snapshot of every run
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s src/main/java --lang java `
     --save-snapshot build/arch-snapshot.json -o build/report.json
# only what is new since then; a new HIGH or CRITICAL fails the build
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s src/main/java --lang java `
     --snapshot build/arch-snapshot.json --only-new --fail-on HIGH
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
```

> `modelCompleteness` matters: it answers "can this report be trusted". A completeness of 100%
> means that every reference was resolved to an entity of the model.

> **The meaning of a gap is not the same in every language**: TypeScript and Kotlin count a gap only
> when the file expects a type that the project does not hold, Java uses the result of the symbol
> solver, Go uses the package qualifier and C/C++ uses a list of external types. **Python cannot tell
> a type of a third party package from a type of the project that is missing, so an owner whose type
> it cannot infer is never counted as a gap**: its completeness reads as "no known gap" rather than
> "every reference was resolved". Keep that in mind when the number is compared across languages.

## 5. Embedding it as a library

Five classes are enough:

| Class | Role |
|---|---|
| `FrontendRegistry` | find a frontend (`find` / `resolve` / `all` / `describe`) |
| `SourceFrontend` | the frontend SPI: `languageId` / `displayName` / `parse` / `defaultRules` / `commentStyle` |
| `Analyzer` | runs the whole pipeline: metrics → rules → architecture layer → QDI |
| `RuleLoader` | reads the rules (from a file or from a classpath resource) |
| `ModelImporter` / `ModelExporter` | converts between the model and the JSON contract |

```java
SourceFrontend frontend = FrontendRegistry.find("java").orElseThrow();

SystemModel model = frontend.parse(
        ParseRequest.ofSources(List.of(Path.of("src/main/java"))));

List<Rule> rules = frontend.defaultRules();          // the rule set of this language
AnalysisResult result = new Analyzer(
        rules,
        QualityModel.defaults(),
        Analyzer.defaultMetrics(),
        ArchitectureConfig.defaults())
    .analyze(model);

new ReportWriter().write(result, Path.of("build/report.json"));
new HtmlReportWriter().write(result, Path.of("build/report.html"));

for (FlawInstance flaw : result.flaws()) {
    if (flaw.severity().rank() >= 3) {
        System.out.println(flaw.name() + " @ " + flaw.location());
    }
}
```

A custom rule set works the same way:

```java
List<Rule> rules = RuleLoader.load(Path.of("team-flaws.yml"));
ArchitectureConfig config = ArchitectureConfig.load(Path.of("architecture.yml"));
```

## 6. The model contract `archanalyzer.model.v5`

The authority of the contract is `core/model/ModelJson.java`: the records there are the fields of the
JSON.

| Field | Meaning |
|---|---|
| `version` | the version of the contract (currently `4`) |
| `name` | the name of the system |
| `language` | the language id, which decides the rule set |
| `commentStyle` | the comment syntax (decides how lines are counted and how NLOC is computed) |
| `packages` | packages: their parent, their lines, their free functions and their global variables |
| `types` | types: attributes, members, the names of their supertypes, their sizes, **whether they are exposed to the other modules**, and the **unused imports** (optional, absent means none) |
| `relations` | the five kinds of edges: ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS |
| `references` | how the references resolved (the numerator and the denominator of the completeness) |

**Two design decisions worth knowing**:

1. **Neither the type hierarchy nor the "own data" is in the contract.** The contract only gives the
   **names** of the supertypes, and the hierarchy is derived when the model is loaded; the "own data"
   of a member is decided along the inheritance chain at load time as well. That way every frontend
   produces the same model for the same code.
2. **The round trip is lossless.** All eight languages are verified: the JSON written by `dump-model`
   and analyzed again with `analyze --model` gives exactly the same result as the direct analysis,
   section by section and flaw by flaw.

## 7. The environment each language needs

| Language | External dependency | Lookup order | When it is missing |
|---|---|---|---|
| Java | none (java-parser is bundled) | — | — |
| C/C++ | **libclang** | system property `archanalyzer.libclang` → environment variable `ARCHANALYZER_LIBCLANG` → `tools/libclang/` (the working directory or any parent of it) → the plain library name | the frontend reports the error, the other frontends keep working |
| Python | **CPython 3** | system property `archanalyzer.python` → environment variable `ARCHANALYZER_PYTHON` → `python` on the path → `python3` | the same (every candidate is probed for its version, which skips the Windows `python3` app alias) |
| TypeScript / JavaScript / ArkTS | **node** (the compiler travels with the frontend jar; what travels with the ArkTS frontend is the ArkTS compiler of its own) | system property `archanalyzer.node` → environment variable `ARCHANALYZER_NODE` → `node` on the path → `nodejs` | the same |
| Kotlin | none (kotlin-compiler-embeddable is bundled) | — | — |
| Go | none (the grammar travels with the frontend) | — | — |

> The TypeScript frontend needs neither npm nor a network: the compiler comes as a webjar with the
> Maven dependencies and is shaded into the frontend jar, and the frontend unpacks it as a node module
> at run time. **Only node itself is required.**

## 8. Extension

### 8.1 Adding a language

1. Create a Maven module that depends on `arch-analyzer-core`;
2. Implement `SourceFrontend`: `languageId` / `displayName` / `parse` / `defaultRules` / `commentStyle`;
3. Project the sources onto the language-neutral model (packages / types / attributes / members / the
   five kinds of edges);
4. Write a rule set `resources/rules/<lang>-flaws.yml`;
5. Register it in `src/main/resources/META-INF/services/io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend`;
6. Add the module to the `<modules>` of the root `pom.xml`;
7. Write the tests: frontend test, model round trip test, rule test and a cross-language consistency
   test.

The core, the CLI and the report layer need **no change at all**.

**The price**: two shapes are available. If the language has an official compiler that can give types
(what TypeScript, ArkTS and Kotlin do), embed it (shape A). If the compiler is a tool outside the JVM
(like the `ast` of Python or the grammar package of Go), use a frontend outside the JVM plus the model
contract (shape B).

### 8.2 Adding or changing a rule

See §9 of the *Code Smell Design Report*. In one sentence: the thresholds change in the YAML, the
code does not.

### 8.3 Using your own thresholds

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java --rules team/flaws.yml `
     -o build/report.json
```

The rules in the file that `--rules` points at **replace** the rule set that comes with the frontend;
the `architecture.yml` in the same directory (if there is one) is read as well, to set the thresholds of the architecture layer.

## 9. Troubleshooting

| Symptom | Cause | What to do |
|---|---|---|
| `No frontend available. Registered: ...` | the frontend jar is missing, or `--lang` is wrong | the `frontends` command shows the registered frontends; make sure its jar is on the classpath |
| `could not be loaded` shows up in the output of `frontends` | the frontend misses a dependency (libclang cannot be found for instance) | set the environment variable as the table above says; the other languages are not affected |
| `no usable Python interpreter was found` | there is no Python 3 on the machine | point `ARCHANALYZER_PYTHON` at the interpreter |
| `libclang could not be loaded` | libclang is not on the path | set `ARCHANALYZER_LIBCLANG`, or put `tools/libclang/` above the working directory |
| every type is `any` (the TS frontend) | the `lib.*.d.ts` of the compiler were not unpacked | make sure the webjar in the frontend jar is complete (the typescript webjar of this repository holds 107 `lib/lib.*.d.ts`) |
| `Model completeness` is below 100% | a type of the project does not exist | look at the `modelCompleteness` of the JSON; check whether the parser of this frontend is right |
| C/C++ misses the types of the standard library | there is no C compiler on the machine, the headers cannot be found | supply a `compile_commands.json` (`--compile-commands`): the translation units that the database names carry the include paths, and **a header is parsed with the flags of the translation unit that includes it**, so the standard library is found |

## 10. Capacity and performance

Measured (the Java sources of this repository, 94 packages / 995 classes / 6 374 members / 73 846 lines):

| Measure | Value |
|---|---|
| the time of the analysis | see `build/full-build.log` and `build/cli-self-repo.log` |
| the completeness of the model | 100% (64 846 references, 0 unresolved) |
| the defects found | 1 704, covering 37 kinds of code smell |
| the QDI | 4 101.75, 55.54 per thousand lines (61.19 per thousand effective lines) |

A completeness of 100% means that every one of the 64 846 references landed on an entity of the model.
The one that did not land on it before — the `Helper` of the sample of the default package, which declares
no package, so the symbol solver had no root to look in — lands on the model now: the root of the solver of
a file that declares no package is the directory that holds it (D16 filled the roots in, but the file of the
default package had none; see G32).

**The capacity on a real project** (the standard library of Python 3.15 on this machine, `Lib/`,
2678 `.py` files, about 1 076 000 lines of source):

| Measure | Value |
|---|---|
| the size of the corpus | 2678 files / about 1 076 000 lines of source |
| the size of the model | 173 packages / 15 410 types / 72 456 members / 6 395 free functions / 790 439 lines of code |
| the time of the analysis | 508 seconds for the analysis alone (`-Xmx6g`, JDK 25.0.2), about 0.19 seconds per file |
| the completeness of the model | 99.95% (372 856 references, 202 unresolved) |
| the defects found | 23 911, covering 37 kinds of code smell |
| the QDI | 53591.29, 67.8 per thousand lines (79.09 per thousand effective lines) |

That 99.94% is what the resolver reaches on the whole library now: the type references and the
global accesses are at 100%, the calls at 99.96% and the attributes at 99.91%. The 211 that are
left point outside the scope of the analysis (the functions that C implements, the packages of
third parties, the objects that are injected at run time).

The first pass over this corpus **did not finish**: the resolver followed two variables that call
each other in a circle until the stack ran out. After the repair one pass over the whole library
takes 508 seconds with the report of the run (see the Metric Definitions, §12.1 and §11, items 32 to 40).

**The capacity on a C project** (the C library of musl that the Zig 0.17.1 toolchain ships - `src/`,
`include/` and `arch/x86_64/`, 1386 files, 1060 translation units and 303 headers):

| Measure | Value |
|---|---|
| the size of the corpus | 1386 files / 1060 translation units |
| the size of the model | 56 packages / 821 types / 3 667 members / 55 671 lines of code |
| the time of the analysis | 290 seconds for the analysis alone (`-Xmx6g`, JDK 25.0.2), about 0.21 seconds per file |
| the completeness of the model | 100% (15 962 references, 0 unresolved) |
| the defects found | 1 475, covering 16 kinds of code smell |
| the QDI | 2 898.33, 52.08 per thousand lines |

The library is read with a compile database that names the include paths of the build: the headers of a C
library are reached through the flags of the build and not through the layout of the directories. No
reference is left: every one of the 15 962 lands on an entity of the model.

**The capacity on a Rust project** (18 crates of the Rust registry, taken from static.crates.io - libc, syn,
serde, regex, clap, itertools, quote, toml, memchr, log, bitflags, anyhow, smallvec, once_cell, heck,
thiserror and futures - 544 files and 258 488 lines of source):

| Measure | Value |
|---|---|
| the size of the corpus | 18 crates / 544 files / 258 488 lines of source |
| the size of the model | 715 packages / 5 635 types / 6 808 methods / 1 884 free functions / 69 030 lines of code |
| the time of the analysis | 134 seconds for the analysis alone (`-Xmx6g`, JDK 25.0.2), about 0.25 seconds per file |
| the completeness of the model | 99.9% (80 302 references, 83 unresolved) |
| the defects found | 5 021, covering 31 kinds of code smell |
| the QDI | 9178.95, 132.97 per thousand lines |

The crates are read without a build: the frontend of Rust reads the source of every file, follows the names that the `use` declarations bind - a name stands for the thing it stands for, and the chain of the bindings is followed until it ends - reads the type aliases (`type c_int = i32;`) as the types they are, reads the declarations that the body of a macro invocation holds - the body without the markers the macro writes in it - reads the declarations that stand in the body of a function - they belong to the module that holds the function - reads the trait of a promise with the module the trait is written in - `impl fmt::Display` - and lets the binding of a module decide where a name comes from - a name that the module binds to another crate is a name of that crate. The completeness is 99.9% of the references, and the gaps that are left are the delimiter types that a macro declares in a table of its own, the names of the standard library and of the other crates, and the attributes of the types of the other crates.

**The call index of the system.** Five measures ask the same question of the whole system: how many
members call a member of this type, how many types call this type, how many members of this type
nobody calls, how many types this type is coupled to, and how many places call this member
(`AFFECTED_CALLERS`, `CLIENT_CLASSES`, `UNUSED_MEMBERS`, `CBO`, `CALLERS`). Each of them searched the
whole system, and the search was repeated for every type and for every member of the system: over a
corpus of 15 410 types and 78 851 members that is tens of millions of searches. The index of the
callers of each member is built once now (`MetricContext.callersByCallee`), and the five measures
read it. The numbers do not move - the index answers the question the search answered, and the two
runs of the same corpus wrote the same report field by field - and the analysis of the corpus takes
508 seconds now, against the 707 seconds of the same measurement before the index.
