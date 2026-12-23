> **English** | [../zh/language-frontend-roadmap.md](../zh/language-frontend-roadmap.md)

Language Frontend Roadmap

## 1. Where we are now

| Language | Frontend written in | Parser | Rule set | Status |
|---|---|---|---|---|
| Java | Java | java-parser (with symbol solving) | core's 36 rules | ✅ |
| C/C++ | Java | libclang.dll (FFM binding) | `cxx-flaws.yml` 36 rules | ✅ |
| Python | Java + Python script | the `ast` module built into CPython | `python-flaws.yml` 37 rules | ✅ |
| TypeScript | Java launcher + JavaScript projection script | TypeScript compiler (webjar, bundled into the jar) | `typescript-flaws.yml` 37 rules | ✅ |
| JavaScript | same as above (same script, different mode) | same as above, the inferred types of `allowJs` + `checkJs`, and the type of a parameter that nobody described from the call sites that fill it | `javascript-flaws.yml` 37 rules | ✅ |
| ArkTS | same as above | same as above, the types taken after the `struct` rewrite | `arkts-flaws.yml` 37 rules | ✅ |
| Kotlin | Java (shape A) | embedded `kotlin-compiler-embeddable` 2.5.0 | `kotlin-flaws.yml` 36 rules | ✅ |
| Go | Java (shape A) | the ANTLR Go grammar vendored in this repository (pure Java, with the Go 1.18 type parameters, BSD-3) | `go-flaws.yml` 35 rules | ✅ |
| Rust | Java (shape B) | the ANTLR Rust grammar vendored in this repository (pure Java, MIT, with five local patches) | `rust-flaws.yml` 36 rules | ✅ |

All nine frontends share the same set of metrics, the same detection strategies and the same quality model; everything that differs between languages lives in the externalised YAML files.
The **projection scripts of TypeScript / JavaScript / ArkTS are pure JavaScript**,
which makes them the three frontends that are not written for the JVM; Kotlin and Go are shape A (the frontend itself is Java,
but it uses the authoritative parser of its own language).

## 2. Frontends do not have to be written in the same language

This is the common premise of all language support. Of the eight frontends today, five have their launcher written in Java
(Java / C/C++ / Python / Kotlin / Go), while the projection scripts of TypeScript, JavaScript and ArkTS are
**pure JavaScript** ——
**the core only recognises the intermediate model; it does not care which language the frontend is written in to produce it.**

There are therefore two shapes of frontend:

| Shape | Where the frontend runs | How it reaches the core | Suitable languages |
|---|---|---|---|
| **A: in-JVM frontend** | same process | implements core's `SourceFrontend` SPI | Java, C++ (libclang is called directly through FFM) |
| **B: out-of-process frontend** | separate process | writes **a language-neutral model JSON**, the core only deserializes it | any language: TypeScript/Node, Kotlin, Go, Python… |

Shape B is not a new invention —— the Python frontend is already a prototype of it:
`ast_dump.py` (written in Python) extracts the facts into JSON and the Java side only does the projection.
But it is **two-stage** today: the frontend outputs the "parser facts" and the Java side translates them into the model.
Every new language means one more Java-side projector; the burden on Java has not really been taken away.

### 2.1 The contract: the language-neutral intermediate model (`archanalyzer.model.v5`) —— implemented

For shape B to hold, the contract has to reach down to the model layer: the external frontend produces the model directly and the core loads it directly.

**Implementation (already in place in core)**:

| Class | Role |
|---|---|
| `core/model/ModelJson.java` | **the single authority of the schema**: the records inside it are the fields of the JSON |
| `core/model/ModelImporter.java` | JSON → `SystemModel` (including the own-data decision and the rebuild of the inheritance graph) |
| `core/model/ModelExporter.java` | `SystemModel` → JSON (used for cross-checking and regression) |
| `core/frontend/SourceFrontend.commentStyle()` | a new default method on the SPI: the frontend declares the comment style of its own language |

**The two paired commands of the CLI**:

# write the model that a frontend sees (the Java frontend can write it too, to compare with a frontend of another language)
arch-analyzer dump-model -s <the source directory> --lang java -o model.json
# core reads a model and writes the report
arch-analyzer analyze --model model.json -o report.json --html report.html

When `analyze --model` is given without `--lang`, the language is taken from the `language` field of the model,
and the rules are provided by the frontend of that language (the frontend only provides rules, it does not take part in parsing).

**schema** (authoritative in `ModelJson.java`; the field names correspond one to one):

{
  "version": 1,
  "name": "sample",
  "language": "typescript",
  "commentStyle": "C_LIKE",
  "packages": [
    {"fqn": "com.example.app", "simpleName": "app", "kind": "PACKAGE", "parent": null,
     "sourceFile": "", "startLine": 0, "endLine": 0,
     "attributes": [], "members": []}
  ],
  "types": [
    {
      "fqn": "com.example.app.Processor",
      "simpleName": "Processor",
      "kind": "CLASS",
      "isAbstract": false,
      "packageFqn": "com.example.app",
      "sourceFile": "src/Processor.ts",
      "startLine": 1, "endLine": 200,
      "supertypes": ["com.example.base.Base"],
      "unusedImports": [],
      "attributes": [
        {"fqn": "com.example.app.Processor.state", "simpleName": "state",
         "ownerFqn": "com.example.app.Processor", "packageFqn": "com.example.app",
         "sourceFile": "src/Processor.ts", "startLine": 10, "endLine": 10,
         "isStatic": false, "typeFqn": "java.lang.String", "accessors": []}
      ],
      "members": [
        {
          "fqn": "com.example.app.Processor.run(2)",
          "simpleName": "run",
          "ownerFqn": "com.example.app.Processor",
          "packageFqn": "com.example.app",
          "sourceFile": "src/Processor.ts",
          "startLine": 20, "endLine": 160,
          "complexity": 3, "loc": 120, "nloc": 90, "maxNesting": 2,
          "isConstructor": false, "isStatic": false, "isPublic": true, "isAccessor": false,
          "parameterTypes": ["com.example.data.Order", "com.example.data.Customer"],
          "dataAccesses": [
            {"provider": "com.example.data.Order", "attribute": "total", "viaAccessor": false}
          ],
          "calledMethods": ["com.example.app.Processor.help(0)"],
          "calledTypes": ["com.example.app.Processor"],
          "referencedTypes": ["com.example.data.Order"],
          "callChains": [["help"]],
          "sourceLineHashes": ["h1", "h2"]
        }
      ]
    }
  ],
  "relations": [
    {"kind": "ACCESS", "from": "com.example.app.Processor.run(2)", "to": "com.example.data.Order.total"},
    {"kind": "CALL", "from": "com.example.app.Processor.run(2)", "to": "com.example.app.Processor.help(0)"},
    {"kind": "REFER", "from": "com.example.app.Processor.run(2)", "to": "com.example.data.Order"},
    {"kind": "INHERIT", "from": "com.example.app.Processor", "to": "com.example.base.Base"}
  ],
  "references": {"total": 12, "unresolved": 1}
}

Key points:

- **The five kinds of edge (ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS) are produced by the frontend**. The coupling, cohesion,
  package dependency and cycle detection of the core all rely on these edges —— the audit has already proved that once the metrics layer stops reading the edges, five chains are distorted at the same time.
- **`kind` reuses core's `TypeKind` / `PackageNode.Kind` / `RelationKind`**, there is no second vocabulary.
- **`commentStyle` travels with the model**: the C family recognises `//` and `/* */`, Python recognises `#`.
  If the comments are recognised wrongly, the NLOC and the duplicate-code detection are wrong with them.
- **The line numbers must be supplied**: duplicate code relies on line hashes, the hotspot ranking relies on line numbers.
- **The member fqn carries the parameter count**: `pkg.Type.name(arity)`. The core uses it to tell the overloads apart.
- **The `parent` of a package must appear before its child packages** (the importer builds the packages in order).
- **"own data or foreign data" is decided by the importer**: the frontend only fills in `provider`/`attribute`/`viaAccessor` faithfully,
  and the importer decides along the inheritance relation, so every language has the same notion of "its own data".
- `references` is given by the frontend: only the frontend knows how many references it looked for.

### 2.2 What this contract has already paid for, and what is left

**Already paid for**:

1. the core has an entry point that loads from model JSON (`ModelImporter`) and the reverse exporter (`ModelExporter`);
2. NLOC, line hashes, cyclomatic complexity and nesting depth are **all produced by the frontend** —— the core does not need to understand the comment rules and the grammar of every language, as long as the frontend gives them faithfully;
3. the existing Java frontend **does not have to** be rewritten to produce JSON (shape A still builds the model directly),
   the two roads coexist; `ModelJsonRoundTripTest` proves with a real sample project that after "build model → write JSON → read it back" **every metric value of every entity and every defect stays unchanged**,
   the cross-language consistency test measures the frontends of two languages with the same ruler.

**Still left**:

- the contract version number will change (the `version` field is right there in the document), so the frontends have to recognise the version rather than the field order;
- the model written by an external frontend has a "model completeness" that depends on its own parsing quality,
  and the core can only report the numbers faithfully (`references` is given by the frontend);
- the contract has no "parse warnings" section for the moment (expressions that cannot be parsed, unused imports, etc.),
  adding one is a matter of adding an optional field, which does not affect the existing frontends.

### 2.3 Type strategy: use the types when there are types, do not force it

Every language has a different parsing capability, so the type information has to be **taken case by case**, one size does not fit all:

| Situation | What is done | Example |
|---|---|---|
| The official compiler carries a type checker | **use the real types the compiler gives**, no syntactic inference | TypeScript, ArkTS |
| The compiler handles it but the language itself has no types | turn on `allowJs` + `checkJs` and take the inferred types | JavaScript |
| Only a syntax parser is possible | infer at the syntax level, what cannot be inferred is **skipped, never guessed** | Go (the tree-sitter route) |

There are two reasons. One is **accuracy**: syntactic inference can only handle simple shapes such as "a one-level attribute chain" or "an annotated parameter";
when it meets an inherited field, a generic or an aliased import, it guesses wrong or misses it;
while the real types come from the checker, so the inherited fields and the cross-file references are computed accurately.
The other reason is **honesty**: a language whose types cannot be obtained degrades that layer and says so clearly in the report,
instead of taking the guessed types for facts.

What this strategy demands of the implementation is: **the type resolution must be a replaceable layer**.
Swapping the parser only swaps that layer; the model, the metrics and the rules do not change —— this is also the precondition for opening up the shapes of frontend.

### 2.4 The TypeScript frontend: the first implementation of shape B (in place)

Once the contract was written, the first frontend implemented against it was TypeScript. It proves that
"frontends do not have to be developed in the same language" is not a slogan:

| Stage | What is used | Explanation |
|---|---|---|
| Parsing | TypeScript compiler 6.0.3 | it comes in as a Maven webjar (`org.webjars.npm:typescript:6.0.3`) together with the dependencies, **no npm and no network needed** |
| Projection | `ts_model.js` (pure JavaScript) | it uses the AST of the official compiler and produces the JSON of `archanalyzer.model.v5` directly |
| Loading | core's `ModelImporter` | the Java side **writes no projector**, it only deserializes |
| Launching | `TypeScriptInterpreter` | it unpacks the compiler into a temporary directory, runs the script with node, and merges the results of several roots |

Key points:

- **The compiler is bundled into the frontend jar** (4.4 MB), so the sentence "putting the frontend jar on the classpath is enough" still holds;
- **The types are taken from the type checker of the compiler** (`ts.Program` + `TypeChecker`), not from syntactic inference:
  the inherited fields, the cross-file references and the aliased imports are all computed accurately. The provider of a data access points to **the type that declares the attribute**,
  and the core then decides it to be "own data" along the inheritance chain, so an inherited access does not inflate the ATFD;
- **The language libraries (`lib.*.d.ts`) are unpacked with the frontend as well**: without them the checker would treat everything as `any`,
  and the type resolution would be wasted;
- **The external types do not count towards references**: only "imported by relative path but absent from the project" counts as unresolved,
  so the model completeness of the sample project is 100% (48 references, 0 unresolved);
- **A package is a directory**: the directory structure is mapped onto packages, and the source root itself is the **parent package** of the top-level directory (the contract requires the parent packages to appear before the child packages);
- **On Windows `ProcessBuilder` eats the double quotes of the command line**, so the exclusion list goes through the environment variable
  `ARCHANALYZER_EXCLUDES` (the third command-line argument still takes precedence);
- **Several roots**: the script reads one root at a time, the Java side runs root by root and then merges them (the packages are reordered with the parents first, the relations are de-duplicated, the reference counts are added up).

---

## 3. Language support checklist

| Language | Suffixes | Parser (verified usable) | Frontend written in | Remarks |
|---|---|---|---|---|
| **JavaScript** | `.js` `.mjs` `.cjs` | **Maven `org.webjars.npm:typescript:6.0.3`** (`allowJs` + `checkJs`, **there are inferred types**); npm `tree-sitter-javascript` 0.25.0; Maven `io.github.bonede:tree-sitter-javascript:0.23.1` | Node / TypeScript | the compiler route comes first: it shares the skeleton with TypeScript and JS also gets the inferred types |
| **TypeScript** | `.ts` `.tsx` | **Maven `org.webjars.npm:typescript:6.0.3`** (the official compiler, bundled into the frontend jar, no npm needed); npm `typescript` 7.0.2; npm `tree-sitter-typescript` 0.23.2 | Node / TypeScript | ✅ implemented, see §2.4. With the official compiler: **the real types of the type checker**, inheritance, cross-file and aliased imports are all computed accurately |
| **ArkTS** | `.ets` `.ts` | same as TypeScript (the compiler carries a type checker, **the type information is used directly**) | Node / TypeScript | ArkTS is a superset of TS, but the `struct` keyword is not legal TS —— a lightweight rewrite has to be done before the parsing (`struct` → `class`), or the official ArkTS toolchain is used instead |
| **Kotlin** | `.kt` `.kts` | Maven `org.jetbrains.kotlin:kotlin-compiler-embeddable` **2.5.0** (a pure JVM jar, the PSI can be called directly) | Kotlin (Gradle) or Java (embed the compiler jar) | this machine has no kotlinc / gradle → **do shape A first** (write the frontend in Java and embed the official compiler), shape B waits until the toolchain is in place. The compiler jar is large, the first download needs the network |
| **Go** | `.go` | npm `tree-sitter-go` 0.25.0; Maven `org.reploop:go-parser` 0.20 (the Java-side AST generated by ANTLR) | Node / TypeScript or Java | this machine has no Go, and its AppLocker forbids running downloaded EXE files → **the route "Go frontend + precompiled binary" is impossible**, only the source parser is an option |

Alternatives (the grammar packages are on Central as well and can be added at any time):
`io.github.bonede:tree-sitter-rust:0.23.1`, `tree-sitter-c-sharp:0.23.1`, `tree-sitter-php:0.23.11`.

### 3.1 Notes on the local environment

- `npm` **is installed but not on the PATH**: `D:\development\nodejs\npm.cmd` (npm 10.9.0).
  The npm registry **is reachable** (ping takes about 0.9 seconds).
  —— **but the TypeScript frontend does not use it**: the compiler comes as a Maven webjar and travels with the frontend jar.
  The JavaScript frontend of the next round does not need npm either.
- Node v22.12.0 is on the PATH.
- Maven Central is reachable; all the maven commands of this repository use the offline mode `mvn -o`.
- **Availability of the Maven artifacts (verified on 2026-12-12 on the maven-metadata of Central)**:
  `org.webjars.npm:typescript` latest **6.0.3** (already in the local `.m2`, 4.42 MB, already bundled into the frontend jar);
  `org.jetbrains.kotlin:kotlin-compiler-embeddable` latest **2.5.0** (**not on this machine, needs a download**);
  `org.reploop:go-parser` latest **0.20** (**not on this machine, needs a download**);
  `io.github.bonede:tree-sitter-javascript` latest **0.25.0** and
  `io.github.bonede:tree-sitter-typescript` latest **0.23.2** (**not on this machine, need a download**).
  The three artifacts that carry `tree-sitter` are JNI wrappers and have to load the native libraries ——
  the local AppLocker blocks the downloaded executables, **whether the native libraries are let through is not verified**.
- This machine **does not have**: Go, Rust, .NET, kotlinc, tsc. Nor a C compiler,
  and AppLocker/WDAC forbid running downloaded EXE files —— so every "precompiled frontend binary" route is
  impossible to verify on this machine; the only option is "source parser + shape A/B".

## 4. What has to be delivered for every new language

Doing a language completely means more than "being able to parse it":

1. **Frontend**: source → projection onto the intermediate model (all five kinds of edge present).
2. **Rule set**: one `<lang>-flaws.yml`, with the 36 rules of the core as the baseline; only the thresholds are changed where the language genuinely differs
   (indentation depth, parameter count, accessor conventions). **A language without a rule set only produces metrics, not defects.**
3. **Cross-language consistency test**: the two language versions of the same piece of code must be equal one by one on complexity / nesting / parameter count / attribute count /
   type weight (the way the existing `CrossLanguageConsistencyTest` does it).
4. **Sample project**: one set of true positives + one set of true negatives —— without true-negative samples there is no way to prove that the rules do not fire falsely.
5. **Rule evaluability test**: the condition and the severity band of every rule must be evaluable (the way the existing `CxxRulesTest` does it).

## 5. Suggested order

> **This round does not stop after each single one**: the four frontends JavaScript, ArkTS, Kotlin and Go advance in parallel,
> each of them first reaching one round of "it runs + it has a rule set + it has tests + it has samples",
> the deep optimisation is left for later. The type strategy follows §2.3 —— where there is a type checker the real types are used, where there is none it falls back to the syntax level.

| Order | Language | Reason | Main risk |
|---|---|---|---|
| 1 | **TypeScript** ✅ | the official compiler is at hand, there is both a syntax tree and type information; the largest ecosystem, used by the most people | the rules for the type information and for "inside the project / outside the project" have to be spelled out (**done**: the external types do not count towards references, the types that cannot be inferred are skipped and never guessed) |
| 2 | **JavaScript** | it shares one frontend skeleton with TS (the same TS code, with the allowJs switch), the marginal cost is the lowest | many dynamic features, the origin of an attribute is hard to decide |
| 3 | **ArkTS** | it reuses the TS frontend, only a syntactic rewrite and a rule set are missing | the boundaries of `struct` / the decorators / the ArkUI DSL have to be tried one by one (the DSL of the tree is read now; the chain of its attributes is not parsed by the compiler that travels with the repository) |
| 4 | **Kotlin** | the official compiler is a JVM jar, the PSI can be called directly, the precision is the highest | this machine lacks the Kotlin toolchain, so do shape A first; the data class of Kotlin is isomorphic to a record, the model has to be able to express it |
| 5 | **Go** | the tree-sitter grammar is good enough, but Go has no accessor convention and no inheritance (only interface embedding), so the metric definitions have to be defined separately | the "interface embedding" of Go differs from the inheritance of Java, the metrics of the inheritance family have to be redefined |

## 6. Risks

- **The ceiling of the dynamic languages**: the attributes of JS/Python can be rewritten at any time, static analysis can only give "most probably".
  The tool has to say this clearly in the report instead of pretending to be certain.
- **The rule set is the bulk of the work**, not the parser. The thresholds of the 36 rules have to be recalibrated for every language
  (see §12 of `metric-definitions.md` for the method: measure the distribution on the code base of the target language itself).
- **The model contract must not be changed casually once it is fixed**: `archanalyzer.model.v5` will be depended on by several frontends,
  so it should first be written into the document and frozen, and only then the frontends are written.
- **ArkTS / Kotlin / Go have different comment and formatting habits**, so the NLOC and the duplicate-code thresholds have to be calibrated separately.

---

## 7. The audit and the design reports of this round

After all eight frontends ran through, this round did an **independent read-only audit** (a verifier subagent) plus one self-check,
the conclusions and the fix records are below; the four design reports are the real product of this round.

### 7.1 The conclusions of the audit (fixed)

| # | Level | Finding | Handling |
|---|---|---|---|
| 1 | P0 | Python recorded the "owner whose type cannot be inferred" as a model gap, the completeness was knocked down to 0%, and that access disappeared from ATFD/FDP/LAA | Fixed: an owner whose type cannot be inferred is **skipped, never guessed** —— no edge is built and no gap is recorded; the definition is written into `metric-definitions.md` §11.17 |
| 2 | P0 | `ModelExporter.export()` dropped `language` / `commentStyle`, the model written by the public API could not be analysed any more | Fixed: the model carries the language and the comment style itself (`SystemModel.setLanguage`), both the importer and the exporter keep them; the round-trip test gained the assertion |
| 3 | P1 | Go changed the criterion of `TRADITION_BREAKER` (`noi` replaces `noo`) but it was not written into the deviation table | Fixed: it is written into `metric-definitions.md` §10 deviation 13, and the wording of the rule file and of the tests was made accurate |
| 4 | P1 | Java has no true-negative samples, yet the README says "one set of true positives + one set of true negatives" | Fixed: `src/test/resources/clean/` and the assertion "clean code is not reported" were added |
| 5 | P1 | `metric-definitions.md` misses the `CLUMP_PARAMS` row, and "four sample projects" is out of date | Fixed: the row and the numbers were filled in |
| 6 | P1 | The actual coverage of the cross-language consistency test is narrower than the README states (for LOC/NLOC only Kotlin and C/C++ are compared) | Fixed: the README was rewritten according to the measurement, and it states that the coupling family has not yet been compared across the languages |
| 7 | P1 | Java loses the inheritance edges when "the source root directory and the package layout disagree" (the solver cannot find the superclass) | Fixed: when the solver fails, the model falls back to a lookup by "qualified name → same package → the only type of that name in the whole project"; the completeness of the self-analysis is back to 100% |
| 8 | P0 | **The standard library base classes of C/C++ were wrongly recorded as model gaps** —— the template base classes (`public std::vector<int>`) and the alias base classes (`using E = std::exception`) were both recorded as unresolved, the completeness fell from 100% to 50% / 33%, and the inheritance edges were lost; the defect has nothing to do with the standard library, an alias base class that lies purely inside the project is hit as well | Fixed: the lookup of the base classes now uses the **canonical type names** of libclang (the aliases expanded, naturally fully qualified); a base class that carries a `::` qualifier but cannot be found is judged to be outside the project, it counts neither towards the references nor as an edge; the definition is written into `metric-definitions.md` §11.21 |
| 9 | P0 | **C/C++ registered the standard library types into the model** —— the `std` namespace became a package in the model and was reported as an SAP Breaker false positive, CBO / FANOUT / FANIN were polluted by the standard library | Fixed: the types whose qualified name starts with `std::` (together with libc++'s `std::__1`) are skipped already in the collection phase, no type is registered, no edge is built and no reference is counted |
| 10 | P0 | **The real standard library makes the C/C++ analysis too slow to be usable** —— a single-file project that only does `#include <exception>` took more than 280 seconds to model without finishing (`g++` parses the same file in 0 seconds, what is slow is the FFI collection of the frontend) | Fixed: the collection phase no longer walks the whole cursor subtree of the standard library; the same file now finishes in **1 second** |
| 11 | P0 | **In `compile_commands.json` a `-I` written together with the path makes the whole analysis crash** —— `CompileDatabase.clean()` calls `Path.of()` for every argument, and on Windows it throws `InvalidPathException`; the tools such as CMake generate exactly that concatenated form | Fixed: the source file comparison is only done for the arguments that "do not start with `-` and can build a path"; the concatenated form and the separated form now give the same result |
| 12 | P2 | Python / C++ have no model round-trip test | Fixed: Python got `PythonModelRoundTripTest` (D7), and C/C++ had `CxxModelRoundTripTest` already |
| 13 | P1 | the type of the result of a call does not propagate in Go, so `a.M().Field` breaks at the call and the ATFD / FDP of these places are too small | Fixed: the frontend records the declared result of every function and of every method, and a field read along the chain reaches the type of the result; `GoChainTypeTest`, 3 cases |
| 14 | P1 | the type of the result of a call does not propagate in Python, so the read of `product.price` after `product = build_product(...)` breaks at the call and the ATFD / FDP of these places are too small | Fixed: the type of a local variable is the **return type that the callee declares** (`-> T`); the signatures are linked before the bodies, so a caller that stands before the callee is no problem; a name without a receiver reaches the module level, and two module level functions that carry it are not told apart; `PythonReturnTypeTest`, 3 cases, and `PythonAmbiguousReturnTypeTest`, 3 cases |
| 15 | P1 | a parameter of Python that carries no annotation has no type, so the read on it in the body is invisible and the ATFD / FDP of that member are too small | Fixed: the parameter is typed by the **call sites** - the object the caller hands over says what the parameter holds; when the call sites disagree, nothing is guessed. The frontend links the signatures, then the calls, then the types of the parameters, and the bodies last. `PythonGivenParameterTypeTest`, 4 cases |
| 16 | P1 | **A `type` alias of TypeScript and ArkTS disappeared entirely** - the alias neither reached the model nor was reported as a gap, so the DTO of a project that defines it with `type X = {…}` did not exist at all, the NOC was too small, the fan in and fan out lost edges and the coupling measures saw a smaller world than the code | Fixed: an alias that **writes the type out** (an object type, a union, a collection, a mapped type) is the name of that type and is registered as a `STRUCT` type node (the properties of the shape are its attributes, the types it names are its couplings); an alias that **names a type that is named elsewhere** is **expanded**, the way a typedef of C is expanded, so one thing has one name in the model. The name of an alias is the name of a type, so an import of it is no longer reported as an unused import. **The contract does not have to be extended.** `TypeScriptTypeAliasTest` / `ArkTSTypeAliasTest`, 4 cases each |
| 17 | P1 | **the interface that a class implements was counted as one of its ancestors** - the edge of an `implements` (of Java, TypeScript and ArkTS, and of the implicit satisfaction of Go) was not told apart from the edge of an `extends`, so the measures of the inheritance family counted the interface into the inheritance tree: the DIT and the number of the ancestors of a class that implements an interface were inflated by it, and the NDD and the height of the subtree of the interface counted the implementer as a subclass - while the implementer **inherits nothing from the interface** (an interface carries no state to inherit), and REFUSED_BEQUEST was reported on it as well | Fixed: the **model keeps the edge** (the interface is a parent type of the class and the INHERIT edge is there - that is what the source says), and the **metric layer judges by the hierarchy edge**: the edge counts when the two ends belong to the same family (class to class, contract to contract), while a class to an interface is the keeping of a promise. The tree of the classes and the tree of the contracts are therefore two trees of their own, and the measures always count the one the type belongs to. **The coupling is not lost**: `CBO` / `FANIN` still count the interface, and `NOO` / `NOI` / `NNEW` still count the operations of the interface. The definition is written into `metric-definitions.md` §4 and item 31 of §11. `HierarchyMetricsTest`, 5 cases, `TypeScriptContractsTest` / `ArkTSContractsTest`, 5 cases each |
| 18 | P1 | **four Python parsing defects that only a real project shows** - two variables that call each other sent the resolver in a circle until the stack ran out (StackOverflowError, the analysis of the whole library failed outright); a path of nothing but dots (`...`) is empty after the split, and the first segment was read out of it (IndexOutOfBoundsException); a replaced operation was taken for an ambiguity and dropped; the attributes that every object has (`__class__` and the rest) were counted as gaps | Fixed: the guard runs through the whole chain (a name that comes back stops the walk, and a type that is **not known** is skipped, never guessed); a path that does not split says nothing; the class itself comes first, and the base classes are looked at level by level only when the class does not declare the operation (the first level that declares it is the one that counts, and a base further up that carries the same name is overridden by that one); the attributes of the data model of Python are recognised. On the real project (the standard library of Python 3.15, 2678 files / about 1 076 000 lines of source) the completeness of the model went from 66.19% to 66.93%, and on the self-contained package `Lib/asyncio` the resolution of the calls went from 80.20% to 95.62%. `PythonRecursiveTypeTest`, 4 cases, `PythonOverrideTest`, 2 cases |
| 19 | P1 | **the adaptive baseline took a bound of zero for a calibration** - when the quantile is 0, the criteria `x <= 0` and `x < 0` can never hold: the rule is not tuned, it is switched off, and the report says nothing about it | Fixed: **a bound of zero is not a calibration**. The adaptive layer keeps the academic value when the computed bound is 0, and the report says why (it says so when there are too few samples as well). On the real project (the standard library of Python 3.15) that kept two rules alive (`FEATURE_ENVY`, 51 findings, `GOD_CLASS_INFUSION`, 8). One new case in `BaselineTest` |
| 20 | P1 | **Python read a builtin container as the type of its elements** - `list[Item]` names the list of the standard library and not `Item`: the element type is what the list **holds**, not what the object **is**. The frontend read it as the element, so an attribute that holds a list was typed as a type of the project, a call on the container (`items.append(item)`) became a call against the project, and `-> list[Item]` became "returns an Item" | Fixed: the builtin containers (`list`, `dict`, `set`, `frozenset`, `tuple`, `bytearray`) are read as themselves - the reading the Java frontend has for a `List<Order>` all along; **the element type is not lost**: a subscript (`products[0].sku`) still reaches the element and is still the data access the coupling measures are computed from. `PythonBuiltinTypeTest`, 3 cases |
| 21 | P1 | **Python looked the exceptions of the language for in the project** - Python 3.15 keeps its exceptions in the interpreter (`Exception` and `ValueError` have no Python source), so `class MyError(ValueError)` was reported as a gap when the project had no type of that name - and when it had one, that class was taken for the exception | Fixed: the whole exception hierarchy of Python 3.15 is a list of the builtin bases, so it is neither counted nor reported; **a name that the module declares or imports is still a type of the project**. `PythonBuiltinTypeTest` |
| 22 | P1 | **A module level alias of Python broke the inheritance chain** - after `Alias = Base`, the base class of `class ThroughAlias(Alias)` was not found (the facts carried no value), the methods of the base class were lost with it, and every call to one of them was a gap | Fixed: the facts of a module level assignment carry what the module assigns to the name, and the frontend follows the alias where the module that binds it stands; the walk ends when it comes back to a name it has already been. `PythonTypeAliasTest`, 2 cases |
| 23 | P1 | **Python counted a method that the class hands on as a missing attribute** - `self.callback` reads the bound method and the source looks the same as the read of an attribute, so the frontend looked for the name among the attributes, did not find it, and reported a gap - although the class holds the name | Fixed: a name that the class, or one of its bases, holds as a member is a member of the class, so its absence from the attributes is not a gap; the reference is counted and resolved, and it is not an access of data - a method is not data. Measured on the real project: the attribute gaps of the asyncio subset went from 125 to 9. `PythonMemberReferenceTest`, 1 case |
| 24 | P1 | **Python counted a call on an attribute that holds a callable as a missing method** - `self.on_done()` calls what the attribute holds, and the source looks the same as the call of a method; the frontend looked for the name among the methods only, did not find it, and reported a gap - although the class holds the attribute | Fixed: the attributes take part in the lookup too, so it is not a missing method; the reference is counted and resolved, and it is **recorded as a data access** (the attribute really is read, otherwise it would look unused). Measured on the real project: the call gaps of the asyncio subset went from 22 down to 3. `PythonCallbackNameTest`, 1 case |
| 25 | P1 | **Python counted a member that the class leaves to the derived classes as a gap** - `self.acquire()` in a mixin calls the member of the class that uses the mixin, and the `self._selector` that a base class reads is held by a derived class; the frontend looked for the name in the class that was written only and reported a gap | Fixed: the classes that derive from it are looked at as well, so the reference is counted and resolved, but **no edge is drawn** (the frontend cannot say which of them holds the member, and a wrong edge is worse than none). `PythonMixinNameTest`, 1 case |
| 26 | P1 | **Python counted the attributes of an exception of the language as missing attributes** - `self.args` comes from `BaseException`, the language writes it and not the project; the frontend did not find it among the attributes and reported a gap | Fixed: the frontend knows which classes derive from an exception of the language (the exception system is already among the builtin base classes), so the attributes of an exception (`args`, `with_traceback`, `add_note`) belong to the language. `PythonExceptionAttributeTest`, 1 case |
| 27 | P1 | **The members of a class of JavaScript were recorded at the package level** - JavaScript has no access control: what the language knows is where a declaration stands, and not who may read it; the frontend returned the package level for the whole dialect, so the members of a class were all recorded as something that only their own file may see, and the `NPA` was zero on every type of JavaScript | Fixed: **a member of a class is public** (the language hides nothing), a field behind a hash stays private (the one access control the language has), and **a declaration at the file scope stays at the package level** (the language binds it to that file). Measured on a real project (the `lib/` directory of npm, 111 files): the `NPA` of the 82 types went from 0 to 305, and the exposed-state criterion went from 0 hits to 29 (35.4%). `JavaScriptVisibilityTest`, 5 cases |
| 28 | P1 | **The field of an anonymous class was counted as a gap** - an anonymous class of Java has no name of its own, and the symbol solver cannot give it one either: it reports the **type that stands around it** as the type that declares the field. The frontend then looked for the name among the attributes of that type, did not find it, and reported a gap - although the name is right there, written in the body of the anonymous class the access stands in | Fixed: the frontend looks at the anonymous class bodies that enclose the access (from the innermost one outwards), and a name that one of them declares is no gap - the reference is counted and resolved, but **no edge is drawn** (the model holds no owner for an anonymous class, and a wrong edge is worse than no edge). Measured on a real project (the `java.util` package of the JDK 25, 369 files / about 101 000 lines of code): the unresolved references went from 729 to 493 and the completeness from 99.03% to **99.34%**; 236 of them were of that kind. `JavaAnonymousClassTest`, 2 cases |
| 29 | P1 | **The measures had no absolute truth** - of the 636 tests of the repository, only 32 metric ids carried an absolute assertion and **73 carried none at all**; the cross-language test asserts that two languages agree, so a set of frontends that is *consistently* wrong passes it as well - whether the numbers are right rested on "the same number is in two places", not on "this number is this number" | Fixed: the core engine works on a hand-built model and gives **each of the 106 metric ids a hand-computed expectation**, and the meta test `everyMeasureHasAValueCountedByHand` turns "a metric that is added without one" into a failing build; each of the eight frontends reads a sample small enough to be counted with a pencil and asserts the complexity, the nesting depth, LOC/NLOC, the visibility, the decision about an accessor and the coupling family as absolute values (the `MetricGroundTruthTest` family, 96 cases). Nine disagreements showed up while they were written, and every one of them was **a mistake of the hand computation and not of the implementation** - the implementation agrees with the definitions |
| 30 | P1 | **The report was only checked for one language** - the command line ran over the small sample of Java and the 51 numbers of its report were compared with the truth; the report of the other seven frontends was never compared with anything - and the report is where the numbers reach the reader. A key written under the wrong entity leaves the model right and the report wrong, and that error is invisible in the report itself | Fixed: the command line now runs over the small sample of **all eight frontends**, and **eight places** of the report are compared with the truth that was counted by hand: the set of the entities, the table of the measures, the pyramid, the relations, the packages, the completeness of the model, the quality index and the findings. Measured: **1206 numbers** and **84 entity keys** in all, and the name of every measure of an entity as well; the findings are compared with their evidence and the trace of the criterion, so that a criterion that fires for the wrong reason shows up here too. One disagreement showed up while the truth was written, and it was **a mistake of the hand computation and not of the implementation** (the NPA of the shop of the JavaScript sample was given as 1, the implementation gives 2: the language states no access level, so both attributes are public). **Rust joined this layer later** (`RustReportGroundTruthTest`, 3 cases): the command line runs over the crate of two modules and the eight places of the report are compared with the truth that was counted by hand - **32** entities, **561** numbers and the **2** findings. Writing that truth found two defects of the core, both of one kind: a measure that looked at the members of the types and not at the free functions of the packages (the duplicated code of the system and the callers of a member). Measured: **1767 numbers** and **116 entity keys** in all. See the Metric Definitions, section 15 |
| 31 | P1 | **The rules had no ground truth of their own** - the measures have a truth that was counted by hand (§14) and the report has one for all eight languages (§15), but **the criteria themselves were never checked**: nothing said that a rule fires when it should and stays quiet when it should. A rule that never fires shortens the list of the findings, and the report looks perfectly well formed - that error cannot be seen in the report | Fixed: **every rule** of the rule set of Java fires once on a sample of its own - **38 rules** (21 of the type scope, 8 of the method scope, 8 of the package scope and 1 of the architecture layer), **59 sample files**, **eight sample roots**; the **set** of the findings is compared and not only the list of the rules (one finding too many or too few turns the test red), and the level, the score and every number of the evidence are compared as well. Measured: **81 findings**, every one of them matched at the first try. Writing this truth also showed that the frontend of Java reported the problems of the parser only when a file could not be read at all; a file that was understood in part was passed by in silence, so the model held half of its types and the report said nothing - the problems are reported in every case now (`JavaParseProblemTest`, one case; taking the fix back turns the test red, putting it back turns it green). This layer covers the **direction of the precision**; the recall is still unknown (that is still F3). See the Metric Definitions, section 16 |
| 32 | P1 | **The truth of the rules was only the truth of Java** - item 31 gave the rule layer its truth, but that was the truth of **Java**; the other seven frontends read the facts in their own way, and a criterion that reads one number wrong leaves a report that looks perfectly well formed - the findings are one too many or one too few, and nothing else shows it | Fixed (TypeScript): the same design and the same eight groups of samples written once more in TypeScript - **77 sample files**, **39 rules** and **81 findings** (`TypeScriptRuleGroundTruthTest`, 9 cases). **Three of them differ from Java**: the chain of calls counts the **reading of a field** as a link as well (the same code is a chain of 7 and HIGH in TypeScript, and a chain of 6 and MEDIUM in Java); the coupling counts the **return type** as well (`number` is a type reference, and the `int` of Java is boxed into an `Integer` - one higher either way); and a package that holds **no type of its own** and that another package depends on breaks the stable abstraction principle as well. See the Metric Definitions, section 17. **Fixed (JavaScript)**: the same eight groups of samples written once more in JavaScript - **75 sample files**, **39 rules** and **90 findings** (`JavaScriptRuleGroundTruthTest`, 9 cases). The rule sets of the two dialects differ in **four** places, and three of them are written down: the criterion of the underutilized type is the **export** and not the interface (JavaScript has no interface at all, so every type that a file hands out and that nobody uses is reported), and the criterion of the data class asks for **two** accessors and not for four. Three findings more than in TypeScript: the type of the sample of the unused import is reported as well, and the package of the capsules breaks the stable abstraction principle, because the language has no abstract class. See the Metric Definitions, section 18. **Fixed (Python)**: the same eight groups of samples written once more in Python - **76 sample files**, **39 rules** and **103 findings** (`PythonRuleGroundTruthTest`, 9 cases). The rule set of Python differs from the one of the core in **five** places, and all of them are written down: the criterion of the long parameter list is one step tighter (`nparam > 4`), the criterion of the long method is one step tighter (`loc > 70`), the criterion of the deep nesting is one step tighter (`max_nesting >= 3`), the criterion of the underutilized abstraction looks at the **abstract classes** (Python has no interface at all), and the criterion of the data class looks at the **state and the behaviour** (Python has no getters and setters, so a class that carries attributes and a constructor is a data class). **Twenty-four findings more than in TypeScript**: the seventeen members of the god class and the client of it take five parameters each and are long parameter lists, the bag of the envy sample and the three types of the intensive sample are data classes, and the package of the capsules breaks the stable abstraction principle, because the language has no abstract class. See the Metric Definitions, section 19. **Fixed (C and C++)**: the same eight groups of samples written once more in C and C++ - **51 sample files**, **38 rules** and **88 findings** (`CxxRuleGroundTruthTest`, 9 cases). The rule set of C and C++ differs from the rule set of the **core** in the rule about the unnecessary coupling (a C or C++ program has no import that could be unused, and what it has instead is the rule about the global data) and in the band of the data class (it asks for no accessors), and it differs from the rule set of **Python** in three more: the criterion of the long method is one step looser (`loc > 80`), the criterion of the deep nesting is one step looser (`max_nesting >= 4`) and the criterion of the long parameter list is one step looser (`nparam > 5`) - the core agrees with C and C++ in those three. The group of the coupling holds **eighteen findings less** than in Python for that reason. Writing this truth also pinned down **four facts of the language** that the report rests on and that no other language shows: the package of a type is the directory of the **first file that names it** (and a forward declaration names it as well), so the samples of the packages and of the architecture are built around that fact - the package that is depended upon is named first, and the two halves of a cycle are wired together in a third directory; the size of a type is the **sum of the lines of its members** and not the span of its declaration; a chain of calls that is written on one line is **broken after its second link**, for the parser gives every call of a line its own identity; and the duplicated block of a member holds the line that declares it and the lines of its body, and not the closing brace. See the Metric Definitions, section 20 |
| 33 | P1 | **The truth of the rules was still missing for two frontends** - item 32 gave the rule layer its truth for TypeScript, JavaScript, Python and C and C++, but the two frontends that were left had none of their own, and a criterion that reads one number wrong leaves a report that looks perfectly well formed - the findings are one too many or one too few, and nothing else shows it | Fixed (ArkTS): the same eight groups of samples written once more in ArkTS - **77 sample files**, **39 rules** and **81 findings** (`ArkTSRuleGroundTruthTest`, 9 cases). The rule set of ArkTS is the one of TypeScript with **three** changes, and all of them are written down: the criterion of the long method is one step looser (`loc > 120`), the criterion of the data class asks for **three** accessors and not for four, and the band of the data class asks for **six** accessors and not for eight. The findings are one for one the ones the same code produces in TypeScript. The samples are read with the official compiler of ArkTS, and it reports **no diagnostic** on any of the 65 files. Writing this truth also pinned down that the members of a component have **no role yet** - the `build()` of a component and its lifecycle methods are ordinary members as far as the model is concerned - so the truth of the plain classes and interfaces is written down and the truth of the components is still open. See the Metric Definitions, section 21. **What is left**: the two frontends that are still open are Kotlin and Go |
| 34 | P1 | **The truth of the rules was still missing for one frontend** - item 33 gave the rule layer its truth for ArkTS as well, but Go still had none of its own, and a criterion that reads one number wrong leaves a report that looks perfectly well formed - the findings are one too many or one too few, and nothing else shows it | Fixed (Kotlin): the same eight groups of samples written once more in Kotlin - **77 sample files**, **38 rules** and **107 findings** (`KotlinRuleGroundTruthTest`, 9 cases). The rule set of Kotlin differs from the one of the **core** in **four** places, and all of them are written down: the criterion of the long parameter list is one step tighter (`nparam > 4`), the criterion of the god class asks for **three** attributes of foreign data instead of five, the criterion of the data class asks for **three** accessors and not for four, and the band of the data class asks for **eight** attributes and **six** accessors instead of ten and eight. **Thirty findings more than in TypeScript**, and the three rules that differ in the number of them say why: the seventeen members of the god class and the client of it take five parameters each and are long parameter lists - **eighteen** more, because five parameters are a long list in Kotlin and are not one in TypeScript; the five classes that carry attributes and little else are data classes - **five** more, because the compiler writes the accessor of a property; and the eight classes that forward a single method are middle men, while the class that forwards one in TypeScript is not a middle man any more - **seven** more, because the compiler writes a constructor for every class and the constructor is a member. Writing this truth also pinned down **six facts of the language** that the report rests on: the compiler writes a constructor for every class and the constructor is a member; the compiler writes the accessor of a property and the accessor is a member; the members of a companion object belong to the companion object; the constructor of the language is a call like any other; the chain of calls is built of the calls alone; and the complexity of a type counts the constructor. See the Metric Definitions, section 22. **What is left**: the one frontend that is still open is Go |
| 35 | P1 | **The truth of the rules was still missing for one frontend** - item 34 gave the rule layer its truth for Kotlin as well, but Go still had none of its own, and a criterion that reads one number wrong leaves a report that looks perfectly well formed - the findings are one too many or one too few, and nothing else shows it | Fixed (Go): the same eight groups of samples written once more in Go - **68 sample files**, **37 rules** and **109 findings** (`GoRuleGroundTruthTest`, 9 cases). The rule set of Go differs from the one of the **core** in **seven** places, and all of them are written down: the criterion of the data class asks for no accessors (Go has no convention of getters), the criterion of the deep nesting is one step tighter (`max_nesting >= 3`), the criterion of the distorted hierarchy asks for a depth of three (`dit > 2`), the criterion of the long method is one step tighter (`loc > 70`), the criterion of the long parameter list is one step tighter (`nparam > 4`), the criterion of the tradition breaker looks at the interfaces (`is_interface == 1 and noi >= 1 and nnew == 0`), and the criterion of the utility class asks for no static members (Go has no static members at all). Two rules of the core are not carried over - the refused bequest and the unnecessary coupling - and one is brought in that the core does not carry: the global data. Writing this truth also pinned down **twelve facts of the language** that the report rests on: the package of a type is the directory it stands in; the members of a type are its methods and its attributes are its fields; the constructor that the convention of the language writes (`NewXxx`) is a free function of the package and not a member of the type; the accessor is decided on the body of the member and not on its name; the methods of an interface are the members of the interface; the hierarchy of Go is the embedding of an interface, so two types that embed the same interface are its siblings and the embedding of a struct is an attribute and not an edge; the receiver of a method is not a parameter of it; the reduced line of a member keeps the length of every identifier; the chain of calls is built of the calls alone; the coupling counts the type of the return value as well; the size of a type is the sum of the lines of its members; and a package that holds no type of its own breaks the stable abstraction principle as well. **What is left**: the rule layer now has a truth for all eight frontends; the **recall** - the findings a real project should have and does not have - is still unknown, and that is still F3. See the Metric Definitions, section 23 |
| 36 | P1 | **The cyclomatic complexity was not the same number in the eight languages** - the metric definitions say that a `try` block is not a decision point of its own and that all eight frontends agree on this, but the TypeScript family counted the `try` block and the `switch` statement of its own and Kotlin counted the `try` block, so the same code came out with a complexity of 3 in Java and of 5 in TypeScript - and the measure feeds the weight of a type, so the difference reached the god class rule and the complex function rule | Fixed: the TypeScript family tells the nesting of a body apart from its decision points (the `switch` and the `try` open a level of nesting and are not decision points) and Kotlin leaves the `try` out of its decision points; the eight frontends now hold a test of their own that says so - `JavaDecisionTest`, `CxxDecisionTest`, `TypeScriptDecisionTest`, `JavaScriptDecisionTest`, `ArkTSDecisionTest`, `PythonDecisionTest`, `KotlinDecisionTest` and `GoDecisionTest`, 27 cases over the same code in the eight languages - and the measured numbers are the same in all of them. See the Metric Definitions, section 0.3 and the gap list, D70 |
| 37 | P1 | **Every measure was checked in every language, and one of them was wrong** - of the 105 measure ids, 54 carried an absolute expectation on a real sample of every frontend and the rest only on the hand-built model of the core - a model that a frontend can fill in wrongly without anyone noticing. Nothing compared the whole set of the measures across the nine frontends | Fixed: the module `arch-analyzer-audit` reads the cross-language program in all nine languages and writes down the value of **every** measure of **every** entity of it - **217 cells, 1953 numbers** - and its test compares that table with what the nine frontends produce, checks that every measure of the registry is in the table (so a measure that is added later fails the build until it is in it), and computes every measure in every language, so that none of them throws or returns a value that is not a number. The audit found **one real defect**: the accessors that the compiler writes for a property in Kotlin recorded no access to the property, so the cohesion of a Kotlin type was computed from fewer relations than the cohesion of the same type in the other eight languages - the tight cohesion of the sample was 1/15 in Kotlin and 1/1 elsewhere. That is fixed, and the numbers of the ground truth of the Kotlin module are counted by hand again. The audit also recorded the **facts of the languages** that the table shows: the constructor is a member in four languages, the attributes of an instance are public in three, the compiler writes an accessor for every property in Kotlin, the namespace stands above the file in C++, and **JavaScript cannot bind the receiver of a call whose type the compiler cannot infer**, so the whole family of the coupling read zero there - a fact of the language and not a defect, now written down (D10). The receiver is found now as well (D224), so the coupling of JavaScript is the coupling of the eight other languages. See the Metric Audit. |
| 38 | P1 | **The audit program was too small to say anything about the measures it did not exercise** - the inheritance family, the enumerations, the globals and the duplicated code were zero in every language of the first program, and a comparison of zeros cannot tell a frontend that computes a measure wrongly from one that computes it rightly. The sample of the audit module was written in nine languages, but it held two types and a collaborator | Fixed: the audit module holds a **second** program now, the shapes, written in all nine languages - a hierarchy of three types, a contract and the type that keeps it, an enumeration, the counter of the module, a recursion, two members with the same body and a call across the packages. Its table holds **807 cells and 7193 numbers** over seventeen entities, with the same four guards (the value of every measure of every entity in every language, every measure of the registry in the table, the number of the cells that differ from Java pinned per language, and every measure of every entity computed so that none of them throws or returns a value that is not a number), and the truth of the Java program is counted by hand in `ShapesGroundTruthTest`: ten types, ten members, forty two lines, five calls, one decision, a hierarchy of three levels, a contract, an enumeration, a copy of seven lines and a call across the packages. The second program found **two real defects**: the four frontends that could not resolve a call to an inherited member (D73) and the library base classes that Python and the TypeScript family counted as gaps in the model (D74). The number of the gaps of the program is zero in all nine languages now. See the Metric Audit, sections 3.3 and 3.4 |
| 39 | P1 | **Rust is not supported at all** - the tool reads eight languages and Rust is the language of the systems that the analysis is asked for the most | **Fixed.** The route was measured, the model of Rust was decided before the frontend was written, and the frontend exists: the module `arch-analyzer-rust`, the ninth frontend of the tool. The ANTLR grammar of `grammars-v4` was vendored and measured over **28 real crates, 586 files and 185,272 lines**: it reads **92.7 %** of the files with the six patches that are written down in the grammar itself, and the eight constructs it cannot read (the keyword metavariables of `macro_rules!`, the associated type bounds of Rust 1.79 and the rest) are counted and reported as gaps of the model instead of being hidden. The two decisions Rust forces on the model are written down in the metric definitions, chapter 24: an `impl` block is not a type, and a trait is a promise and not an ancestor. Rust is the **ninth column** of the table of the audit (807 cells, 74 of them different from the column of Java, each one explained), the abilities no other language has (the promise and the value of a promise, the generic type, the lifetime, the macro, the `match`) are covered by `RustFeatureGroundTruthTest`, and the rules have a truth of their own (`RustRuleGroundTruthTest`, 9 cases, 56 sample files, 36 rules and **111 findings**). **Every rule of the rule set of Rust fires on a sample of its own**. Two of them needed work that no other language needed: the chain of the calls (the frontend kept none, so `MESSAGE_CHAINS` could never fire) and the edge of a promise that extends a promise (the model kept none, so `TRADITION_BREAKER` and `DISTORTED_HIERARCHY` could never fire). Both are closed. |

| 40 | P1 | **A mixed ArkTS project lost the half of it that was written in TypeScript** - the frontend of ArkTS read the files of the language only, so a project that writes part of its code in ".ts" lost whole packages and whole types | **Fixed.** The frontend reads the files of both extensions now, and a relative import is resolved to a ".ets" file or to a ".ts" file, in the order of the compiler of ArkTS; a declaration file (".d.ts") is left out, for it states a shape without writing it. The regression test is `ArkTSMixedProjectTest` (4 cases); with the fix turned off 2 of the 4 fail (D207) |

| 41 | P1 | **The configuration of a TypeScript project was never read** - the compiler options were hard coded, so an import that carried an alias of the "paths" of the tsconfig.json named nothing: no type, no call, no coupling, and no gap either | **Fixed.** The script reads the tsconfig.json of the project with the compiler itself and feeds `baseUrl`, `paths` and `jsx` into the options of the compiler, and it resolves the aliases the same way for the facts of the imports. The regression test is `TypeScriptPathAliasTest` (4 cases); with the fix turned off 3 of the 4 fail (D208) |

| 42 | P1 | **A JSX element was not a call** - the markup of React is not a call expression, but it is a call: the element `<OrderCard order={order} />` builds the component OrderCard, and the walk of the body knew only the call shapes it knew | **Fixed.** The walk of the body knows the JSX element and reads it as a call to the component it names: a tag that names a type of the project builds that type, a tag that names a member of the project calls that member. The regression test is `TypeScriptJsxTest` (4 cases); with the fix turned off 2 of the 4 fail (D209) |

| 43 | P1 | **The modules of the language were read in one spelling only** - a project that is written in CommonJS hands its types out with `module.exports` and reaches the modules it needs with a call of `require`, and a barrel hands out the names of another module with an export declaration that names it; the extractor read only `ImportDeclaration`, so the types of a CommonJS project were not exposed, the criterion of the underutilised interface could never fire on them, and the relative `require` of a JavaScript project never reached the `.js` file it names | **Fixed.** Every spelling of an import of the language is read now: a call of `require` is an import with the names it binds, `module.exports` and `exports.Name` are the ways a file hands a name out (so the type it hands out is exposed), `import x = require(...)` is an import, a name that a `require` binds and nothing uses is an unused import, and an `ExportDeclaration` with a module specifier is an import of the module behind the barrel. Measured on a real project (an npm library, 109 files): the exposed types go from **0** to **78** of the 82, the underutilised abstraction goes from 0 findings to **59**, and the findings go from **202** to **261**. The regression test is `TypeScriptCommonJsTest` (7 cases); with the fix turned off 3 of the 7 fail (D210) |

| 44 | P1 | **A JavaScript project reported gaps that the language does not have** - three kinds of them: the property that every object of the language carries (`constructor`) was looked for among the attributes of the type and was not found; a property that holds a function (`this.#handler`) is a **member** of the class, and it was looked for among the attributes as well; and a name that a binding pattern binds (`const { bold } = this.library`) was taken for a declaration of the project, so the call of it was recorded as a call of the project. A gap that the language does not have is a lie about the project | Fixed: the properties that the language gives to every object belong to the language, so the read of one is counted and resolved; a name that the class (or one of the classes it inherits from) holds as a **member** is a member of the class, so its absence among the attributes is not a gap - the reference is counted and resolved and **no edge is drawn** (a member is not data); and a name that a binding pattern binds is a name of the body and not a declaration of the project, the way a parameter and a variable are, so such a call is **not counted at all**. Measured on a real project (an npm library, 109 files): the unresolved references go from **52** to **14** and the completeness of the model goes from **0.9733** to **0.9927**; the types, the exposed types, the edges, the findings and the QDI of the project do not move. The regression test is `JavaScriptFalseGapTest` (3 cases); with the implementation broken all 3 fail (D212). **What is left**: a module that hands out a function (D213), a member that the derived classes hold (D214) and the base class of a CommonJS module that the importer binds under another name (D215) |

| 45 | P1 | **Two members of a JavaScript project are not where the reading of them looks for them** - a module that hands out a function with `module.exports = async (npm, opts) => { ... }` holds a function that has no name of its own, so the model held no member for it, and the call of the name that the importer binds it under landed on nothing; and a class may leave a member to the classes that derive from it (`this.exec(args)` in the base of the commands, where every concrete command declares `exec`), so the frontend looked for it in the class that was written only. Both were reported as gaps of the model | Fixed: the module holds the function all the same, so the model holds it as a **member of the package** the module belongs to, under the name of the module itself, and the binding of the `require` is kept, so the call of the name reaches it and the coupling is drawn; the classes that derive from a type are indexed once and looked at as well, so the member is found - and **no edge is drawn** for it, for the frontend cannot say which of them holds it, and a wrong edge is worse than none. Measured on a real project (an npm library, 109 files): the unresolved references go from **14** to **1** (the one that is left is a gap of the source itself), the completeness of the model goes from **0.9927** to **0.9995**, the edges go from 1 350 to **1 384**, the findings go from 261 to **262** and the QDI goes from 537.54 to **539.49**. The regression test is `JavaScriptReachedMemberTest` (2 cases); with the implementation broken both fail (D213, D214). **What is left**: the package graph of the dialect still follows the relations of the model, so a module that nobody uses is still no edge of it (D211) |

| 46 | P1 | **The package graph of the script dialects did not follow their imports** - an import is a dependency of the module that writes it on the module it names, whether the body of the module calls a member of it or not, but the graph of the packages followed the relations of the model alone, and a module that nobody uses holds no member and states no relation: a barrel was invisible to the package measures | **Fixed.** The contract of the model goes to `archanalyzer.model.v5` and a package carries the **packages it imports** (`imports`); the two scripts of the dialect write them down and the importer turns them into the edges of the package graph, so the graph follows the imports and not only the members that are called. The frontend of ArkTS read only the `import` statement, so the `export { A } from './x'` spelling of a barrel was no import at all: it is read as an import now as well. Measured on a real project (an npm library, 109 files): the efferent coupling of the root package goes from 1 to **2** and its instability from 0.25 to **0.4**, the afferent coupling of `cli` goes from 1 to **2** and its instability from 0.667 to **0.5**, and the quality index of the project goes from 539.49 to **542.56**. The regression tests are `TypeScriptPackageImportTest` (2 cases) and `ArkTSPackageImportTest` (2 cases); with the change reverted the case of the barrel fails in both modules (D211) |


### 7.2 Known but not fixed (written here, not hidden)

| # | Level | Finding | Decision |
|---|---|---|---|
| 1 | P1 | `ATFD_W` can only produce the accessor-side weight in Java / Kotlin, in the other five languages it is always `2 × ATFD` | no rule uses this metric, the defect detection is not affected; it is written into the known limitations first, filling it in means changing the accessor recognition of five frontends |
| 2 | P1 | The `UNDERUTILIZED_INTERFACE` of JavaScript never fires (JS has no interface syntax) | **Fixed this round**: the contract of the model goes to `archanalyzer.model.v4`, a type holds a new fact - whether it is exported (the measure `IS_EXPORTED`) - and the three frontends of the TypeScript family read the `export` modifier and the `export { Name }` statement at the bottom of a file to fill it; the criterion of JavaScript therefore became `is_exported == 1 and fanin == 0 and nom >= 1`, and it fires 3 times on the sample |
| 3 | P2 | The "own data" decision of Go does not follow the inheritance chain (the core convention does) | it does not lead to wrong results, and the ground truth of the rules of Go says why: the hierarchy of Go is the embedding of an interface and an interface carries no fields, and the embedding of a struct stays an attribute and draws no inheritance edge (D38), so there is no state to follow in the first place. It stays as it is |
| 5 | P2 | The "gap decision" is six different implementations in six frontends | the **decision** cannot be one decision: what counts as a gap depends on what the language can know (TypeScript / Kotlin use the set of types the file expects, Go uses the package qualifier, Java uses the solver result, C/C++ uses an external-type list, Python records a gap only when the owner is known to be a project type), and that is a fact about the languages. **The half that could be unified is unified**: the *wording* of a gap follows from the *kind* of the reference and lives in one place in the core (`GapReason`), the frontends report the kind, the place and the name, so the same gap reads the same in all eight languages, and the gaps are counted per kind, so the comparison across languages is between like and like. The six criteria are written down in `metric-definitions.md` §0.5 and §11.18 |
| 6 | P1 | **The model is the floor everything else stands on —— one fact is still missing from it** | **A1 is closed this round**: the contract goes to v3 with a new kind of edge (`GLOBAL_ACCESS`, which says which member reads which global variable), the seven frontends that have global variables record it, and the family GAGD (`GAGD`, `GLOBAL_ACCESSES`, `CROSS_PACKAGE_GLOBAL_ACCESSES`) and the criterion `GLOBAL_DATA_ACCESS` are computed from it. **A2 stays**: the criterion of the exposed state cannot be added as it stands (`NPA` is computable, but the same threshold means different things in different languages). It was measured on the real project this round as well: the same criterion (`npa >= 3 and noa == npa and nom <= 2`) fires on 626 of the 9220 types of the standard library of Python 3.15 (6.79%), so the verdict does not change. Both are written into the A section of `gap-list.md` |
| 7 | P1 | **The measurement of the exposed state quoted the old metric ids** | Fixed: it was re-measured with `npa` and `noa`, and the numbers are given by the current code |
| 8 | P2 | **C/C++ excludes the external types only by the `std::` qualified-name prefix** —— the implementation-detail namespaces of libstdc++ (`__gnu_cxx` / `__cxxabiv1`) and the types of the third-party headers pulled in via `-I` still get into the model | **Fixed this round**: the cursor carries the path of the file it stands in, and a type that is declared outside the project does not enter the model any more. Measured on the real libstdc++: 4 packages / 33 types go down to 2 packages / 1 type, and the project with a third-party header goes from 2 types / a completeness of 75% to 1 type / 100% |

### 7.3 The four design reports

| Dimension | Document |
|---|---|
| By language | [`design/01-language-frontend-design.md`](design/01-language-frontend-design.md) |
| By metric | [`design/02-metric-design.md`](design/02-metric-design.md) |
| By code smell | [`design/03-smell-design.md`](design/03-smell-design.md) |
| By usage | [`design/04-usage-design.md`](design/04-usage-design.md) |

All four are **Chinese first, English after**, and every number inside them is taken from the code and from the measured reports.

## 8. The accuracy audit: can these numbers be taken

Once the eight languages run, the next question is whether the numbers in the model can be taken.
The core therefore has an `audit` subcommand:
`arch-analyzer audit -s <source directory> --lang java -o accuracy.json --html accuracy.html`

It reports three sets of figures, **reports no defect at all, and changes no threshold**:

1. **The resolution of every kind of reference** - the type references, the attribute accesses, the method calls and the inheritance, one kind after another.
   Which measures rest on which kind of reference is **measured**: a kind of reference is taken out of the model, the model is recomputed, and the measures whose value changes are the ones that read it.
2. **The list of the references that were not found** - the file, the line, the name and the reason, up to 500 of them.
3. **How computable every measure is** - the number of the entities it could be computed for, the number of zeros, the smallest / middle / largest value.

The verdict has three states: `COMPLETE`, `INCOMPLETE` and `UNMEASURED`.
The last one answers the question "the frontend never counted this kind of reference at all" -
which is a different thing from "it was looked for and not found", and the two must not be mixed up.
All eight frontends now **declare** which kinds of reference they count, which is what makes that sentence meaningful.

The audit found a gap of its own: seven of the eight frontends counted only some of the kinds,
so the resolution of the attribute accesses and of the calls was never measured. All eight count all four now.

**A real gap was found by the audit as well**: 5 of the 429 references of the Kotlin sample did not resolve,
because the default constructor that the compiler generates implicitly was not modelled. It is modelled now (the definition is in the Metric Definitions, section 11.14),
and all eight languages are COMPLETE in the audit.

## 9. The ninth language: Rust

Rust was evaluated first and built second. The evaluation is in `rust-support.md`, and it
decided two things before a line of the frontend was written:

- **an `impl` block is not a type** - its members belong to the type it is of, and the trait
  implementation draws the edge between the type and the trait;
- **a trait is a promise and not a superclass** - the model holds it as a type of the kind
  `INTERFACE`, the core keeps the promises out of the tree of the classes, and the
  inheritance family of Rust therefore counts the traits alone.

The parser was decided by a measurement, not by a preference: the ANTLR grammar of
`grammars-v4` was vendored, generated and run over **586 files of 28 real crates**
(185,272 lines), and it reads **86.9 %** of them clean as it is and **92.7 %** with six
mechanical patches. The patches are in the grammar of the module and each one is written
down in the file itself.

What was delivered:

| Deliverable | Where |
|---|---|
| the frontend | the module `arch-analyzer-rust`: the model builder, the type reader, the resolver, the complexity counter |
| the rule set | `rust-flaws.yml`, the 36 rules of the core with the thresholds and the conditions that Rust changes |
| the metric definitions | the chapter 24 of the metric definitions |
| the cross-language test | the ninth column of the table of the audit: 807 cells, 74 of them different from Java, every difference a fact of Rust |
| the truth of the model | `RustModelGroundTruthTest`, the truth of the resolver and `RustFeatureGroundTruthTest`, the truth of the abilities that the other languages do not have |
| the truth of the rules | `RustRuleGroundTruthTest`: the samples of the rules and the findings they must produce |

The limits are the limits of the parser and they are written down: the grammar reads 92.7 %
of the files of the 28 crates and no file is lost to a parse failure, and the syntax of Rust 2024
is not read. The route of tree-sitter stays open for the day a project needs it.
