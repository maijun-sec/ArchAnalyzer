> **English** | [../../zh/design/01-language-frontend-design.md](../../zh/design/01-language-frontend-design.md)

Language Frontend Design Report

## 1. Overall design

The core of ArchAnalyzer is **language neutral**: it only knows the intermediate model (a FAMIX-style graph of types, attributes and members plus five kinds of edge) and never asks which language the frontend that produced it is written in. Two shapes of frontend therefore coexist:

| Shape | Where the frontend runs | How it reaches the core | Produces |
|---|---|---|---|
| **A · in-JVM frontend** | same process | implements core's `SourceFrontend` SPI | builds the model directly |
| **B · out-of-process frontend** | separate process | writes the language-neutral model JSON `archanalyzer.model.v5` | core deserializes it |

Both shapes produce **the same model**, so the metrics, the detection strategies and the quality model are shared outright. Everything that differs between languages lives in two places: the frontend (how the sources are read) and the externalised YAML rule set (thresholds and criteria).

### 1.1 The contract

`core/model/ModelJson.java` is the single authority of the `archanalyzer.model.v5` schema:

| Class | Role |
|---|---|
| `ModelJson` | the only authority of the schema; its records *are* the JSON fields |
| `ModelImporter` | JSON → `SystemModel`; derives the inheritance graph and decides own data versus foreign data along the inheritance chain |
| `ModelExporter` | `SystemModel` → JSON, for cross-checking and regression |

The five kinds of edge — **ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS** — are produced by the frontend. Coupling, cohesion, package dependencies and cycle detection are all computed from them.

The contract v2 records two facts more than v1: the **visibility** of the members and of the attributes (`visibility`) and the **returned type** of a member (`returnTypeFqn`); v3 adds the **accesses to the global data** (the edges `GLOBAL_ACCESS`), v4 adds **whether a type is exposed to the other modules** (`exported`), and v5 adds **the packages a package imports** (`imports`).
They are filled in by the frontend, because only the frontend knows the access rules of the language and the way the code writes its types;
the rule of every language is in the *Metric Definitions* §0.6, and a file of version 1 is still read, with a missing visibility derived from what the file does state.

### 1.2 The rule sets

Every frontend ships an externalised YAML file (`resources/rules/<lang>-flaws.yml`). The rules are isomorphic to the ones of the core: the 32 that the two have in common, and the three module criteria of the core are not in the frontends yet - they are calibrated on their own corpora first; **only the places where the language genuinely differs change the criterion** (see the *Bad Smell Design Report*).

### 1.3 The type strategy

| Situation | What is done | Example |
|---|---|---|
| The official compiler carries a type checker | **use the real types the compiler gives** | TypeScript, ArkTS, Kotlin |
| The compiler handles it but the language has no types | turn on `allowJs` + `checkJs` and take the inferred types | JavaScript |
| Only a syntax parser is available | infer syntactically; what cannot be inferred is **skipped, never guessed** | Go |

## 2. The nine languages

> The known limitations at the end of each section are a **summary**. The **gap table** that lays out the
> syntax of every language and compares it with the implementation, one row at a time, is in the
> frontend capability audit (`../frontend-capability-audit.md`) section 3: the gaps of the nine languages sorted by
> severity, the gaps that are common to several of them in section 4, the order in which they are closed
> in section 5, and what has **already been closed and verified** in section 6.

### 2.1 Java

| Item | Content |
|---|---|
| Shape | A (in-JVM) |
| Parser | java-parser 3.28.2, with symbol solving |
| Types | explicit annotations plus symbol solving; the components of a record and the accessors the compiler generates are both part of the model |
| Packages | the Java packages |
| Membership | members hang on their type; constructors are named by arity (`ctor(3)`) |
| Rules | the 35 rules of the core |
| Sample | 3 packages / 8 types / 75 members / 233 lines / 266 references / 18 flaws, completeness 100% |

**Known limits**: same-named overloads are told apart by name plus arity.
**The names of the types of the default package have to be reconciled**: the symbol solver gives a type of the default package its simple name only (`Helper`), while the model names it after the package it is in (`(default).Helper`); the frontend lines the two names up before every lookup, or the types of the default package are taken for types of a library and every relation is lost.

### 2.2 C / C++

| Item | Content |
|---|---|
| Shape | A |
| Parser | libclang 18.1.1 (vendored in `tools/libclang`), bound with FFM, not JNA |
| Types | the types libclang reports |
| Packages | directories |
| Membership | members hang on their type; free functions and global variables **hang on the package**; when one entity is reported several times the larger measurement wins |
| Templates | **a class template is a type**, a function template is a member, a member template hangs on the type that holds it and a variadic template is a member as well; **an explicitly specialized class template stands on its own as a type** (named by its arguments, such as `Box<bool>`); **a template parameter is a formal parameter and not a type of the project**, so a reference that names it is not a gap |
| Rules | `cxx-flaws.yml`, **32** |
| Sample | 2 packages / 2 types / 6 members / 19 lines / 11 references / 0 flaws, completeness 100% |

**Known limits**: the accessors are recognised: a member that only reads or writes one field of its own type and does nothing else is an accessor, either under a get/set/is/has name or under the name of the field it hands out, so `NOM_ACC` and `WMC_SUB` say something for C and C++; this machine has no C compiler, so the standard library headers are missing and code that mentions them loses its types.
**The body of a template is visible in two places**: when a header is parsed **as a translation unit of its own**, the tree of the cursors of libclang holds the statements of the body of a member of a pattern right away; when the template is only instantiated implicitly **where it is used**, that parse holds the declaration of the member and none of the statements of its body; **the frontend therefore parses a file a second time** - it adds the explicit instantiations that the project writes itself, together with the arguments that its own code uses, at the end of the file and parses the file again, the bodies come back, the statements, the state reads and the calls inside a template enter the model and **the measures inside a template are no longer too small**; the second parse **does not lose a body that was already seen** (the parse that holds more cursors is kept); a template **is told apart from a class from a struct** (`clang_getTemplateCursorKind`); the members of an instantiation are not in the model, it is a shell.
**A header is parsed with the flags of the translation unit that includes it**: a compile database names the translation units of a build and a header is not one of them. Before, a header was parsed with the default flags of its extension, so **the include paths and the macros of the compile database were lost**, the standard library headers were not found, that parse degraded and the bodies of the templates and the state reads were all gone. The frontend **parses the translation units that the database names first**, takes the files that every one of them includes with `clang_getInclusions`, and **parses a header with the flags of the translation unit that includes it** (the include paths, the target and the macros go with it; the language is told explicitly with `-xc++`, for the compiler reads a `.h` file as C). Measured on a real project that includes the standard library: **no clang error at all**, and the complexity, the size, the calls and the state reads of the bodies of the templates are all in the model.
**The cursors of a call chain can form a cycle of their own**: the identity of a cursor is built from its kind, its name, its lines and the cursor number of libclang, and two cursors may end up with the same identity, so that a cursor is found among its own children. The walk of a call chain therefore **remembers the cursors it walked**, and a cycle ends the chain instead of lasting forever.
**The constructors that the compiler generates are not members of the model**: the default constructor, the copy constructor and the move constructor are written by the language in place of the programmer; **a call to one of them counts as resolved** (the same decision that the symbol solver of the Java side makes for a constructor call), but it does not point at a member of the model, so it draws no coupling edge on the level of the members.

### 2.3 Python

| Item | Content |
|---|---|
| Shape | A (a Java launcher plus a CPython `ast` script: the facts are extracted as JSON and projected) |
| Parser | the `ast` module of the local CPython |
| Types | annotations and `ast`; references to standard library objects are not gaps, and **an owner whose type cannot be inferred is not a gap either** (Python cannot tell a type of a third party package from a type of the project that is missing) |
| Packages | directories |
| Membership | methods hang on their class; module functions and module variables hang on the package |
| Rules | `python-flaws.yml`, **33** (indentation depth, parameter count and accessors differ) |
| Sample | 3 packages / 6 types / 23 members / 261 lines / 148 references / 21 flaws, completeness 100% |

**Known limits**: only the literal names of the dynamic attributes are visible (`setattr`, `getattr` and `delattr` with a literal name are in the model; a name that is a variable is not; the dictionary style attributes `obj.__dict__["x"]` are in the model as well); same-named overloads cannot be told apart, so a link is rather missed than guessed wrong.
**The type of the result of a call is the one the callee declares** (`-> T`): the frontend **links every signature first and every body afterwards**, so a caller that stands before the callee is no problem; a name without a receiver reaches the module level (a method of a class needs `self.` in Python), and two module level functions that carry it are not told apart (nothing is guessed).
**The type of a parameter comes from the call sites**: the object the caller hands over says what the parameter holds, so a parameter has a type when the call sites agree, and the read on it in the body is a data access of that type; when they disagree, nothing is guessed.

### 2.4 TypeScript

| Item | Content |
|---|---|
| Shape | **B** (the first out-of-process frontend) |
| Parser | the TypeScript compiler 6.0.3, as a Maven web jar packed into the frontend jar — no npm, no network |
| Types | **the real types of `ts.Program` + `TypeChecker`**: inherited fields, cross-file references and aliased imports all come out right |
| Packages | directories; the source root is the **parent** of the top level directory, because the contract requires a parent package before its children |
| Membership | members hang on their type; top level functions and global variables hang on the package |
| Rules | `typescript-flaws.yml`, **33** |
| Sample | 4 packages / 8 types / 39 members / 354 lines / 230 references / 25 flaws, completeness 100% |

**Known limits**: the language libraries (`lib.*.d.ts`) have to be unpacked as well — without them the checker degrades everything to `any`; node must be on the machine (`ARCHANALYZER_NODE` overrides it).

### 2.5 JavaScript

| Item | Content |
|---|---|
| Shape | B (**the same script as TypeScript**, switched by a mode argument) |
| Parser | the same, with `allowJs` + `checkJs` |
| Types | **the inferred types of `checkJs`** — the sources carry no TypeScript annotation, only JSDoc and inference |
| Packages | directories |
| Rules | `javascript-flaws.yml`, **33** |
| Sample | 3 packages / 8 types / 32 members / 215 lines / 136 references / 13 flaws, completeness 100% |

**Known limits**: a field without JSDoc and without an initial value, and the parameter of a callback, are `any` and are not counted as references; **JavaScript has no interface, so the criterion of `UNDERUTILIZED_INTERFACE` falls on the exported types** (`is_exported == 1 and fanin == 0 and nom >= 1`, see section 4.4 of the *Bad Smell Design Report*) — "exposed but hardly used" is "exported and that no module depends on it" in JavaScript.

### 2.6 ArkTS

| Item | Content |
|---|---|
| Shape | B (**a module of its own, `arch-analyzer-arkts`**, with a script of its own, `arkts_model.js`) |
| Parser | **the official ArkTS compiler `@ohos/typescript` 4.2.3-r2** (the OpenHarmony fork of TypeScript 4.2.3, with the ETS paradigm, the OH module system and the ArkTS linter), bundled with the repository under `tools/arkts-compiler` |
| Types | the real types the compiler gives; a `struct` is **a first-class syntax node of the compiler** (`SyntaxKind.StructDeclaration`) |
| Packages | directories |
| Rules | `arkts-flaws.yml`, **33** |
| Sample | 5 packages / 7 types / 20 members / 81 lines / 41 references / 3 flaws, completeness 100% |

**Known limits**: the builder calls of the declarative ArkUI DSL (`Column() { Text('x') }`) **are in the model now** - they enter it as calls of a free function of the package that writes the tree, the frontend knows the names of the builders, and the name of the project wins over the name of the framework; **what stays**: the coupling of a type does not count the builders (`CBO`, `FANOUT` and `EXTERNAL_CALLS` are unchanged), and the tree with chained attributes (`Column() { ... }.justifyContent(...)`) is not read at all by the compiler that travels with the repository; a decorated variable always counts as an attribute.

### 2.7 Kotlin

| Item | Content |
|---|---|
| Shape | A (embeds `kotlin-compiler-embeddable` 2.5.0, a pure JVM jar — no kotlinc needed) |
| Parser | Kotlin PSI **and the analysis API (`BindingContext`)** |
| Types | **the analysis API is the most accurate**; when it has nothing, the explicit annotation is read (same file → same package → explicit import → star import → the only same-named type in the project); when that has nothing either, it is skipped and never guessed |
| Packages | directories (the Kotlin `package` declaration is only an index key for resolving names) |
| Membership | members hang on their type; the components of a `data class` become attributes, together with the accessors the compiler generates |
| Rules | `kotlin-flaws.yml`, **33** |
| Sample | 8 packages / 43 types / 170 members / 625 lines / 430 references / 41 flaws, completeness 100% |

**Known limits**: types that only exist in a `.class` file are invisible. **The default constructor that the compiler generates implicitly is modelled now**: a class that declares no constructor at all holds a no-argument constructor member in the model (`Type(0)`, `isConstructor=true`, with no lines and no source line hashes, so the size of the class does not change); the 5 calls to it used to count as gaps, the sample stood at 98.8% and the audit said INCOMPLETE, and the verdict is COMPLETE now. The Java side still models only the explicitly declared constructors (the symbol solver of Java resolves a constructor call, so the **completeness** of the two agrees).

### 2.8 Go

| Item | Content |
|---|---|
| Shape | A (the ANTLR Go grammar vendored in this repository, pure Java, with the Go 1.18 type parameters, BSD-3) |
| Parser | the vendored grammar with `antlr4-runtime` 4.13.2 (generated at build time by `antlr4-maven-plugin`) — **no Go toolchain needed**, and this machine has none |
| Types | **every type the sources write down is resolved** (fields, parameters, return values, type assertions, composite literals, `make`/`new`, embedded interfaces); **there is no type checker, so no general inference across expressions**, but the **result of a call** does propagate: the frontend records the declared result of the callee, so `a.M().Field` and `r := f(); r.Field` both reach the fields of the result |
| Packages | the `package` clause; two packages with the same name in different directories are told apart as `<directory>.<package>` |
| Membership | a method with a receiver hangs on its type; package level functions and variables hang on the package |
| Rules | `go-flaws.yml`, **31** (see below) |
| Sample | 5 packages / 32 types / 40 members / 263 lines / 199 references / 26 flaws, completeness 100% |

**Known limits**: Go **has no implementation inheritance**; an INHERIT edge only means an embedded interface, so the metrics of the inheritance family measure the depth and the width of interface embedding; `REFUSED_BEQUEST` does not exist at all and was removed; the implementation relation of an interface is structurally implicit and is not turned into an INHERIT edge. The type of the result of a call **does** propagate (the frontend records the declared result of the callee), so `a.M().Field` no longer breaks at the call; apart from that there is still no general inference across expressions.

### 2.9 Rust

| Item | Content |
|---|---|
| Shape | B (the ANTLR Rust grammar vendored in this repository, pure Java, with the traits, the macros, the generics and the lifetimes, MIT) |
| Parser | the vendored grammar with `antlr4-runtime` 4.13.2 (generated at build time by `antlr4-maven-plugin`) - **no Rust toolchain needed**, and this machine has none |
| Types | **every type the sources write down is resolved** (the fields, the parameters, the results, the type arguments, the trait bounds); **there is no type checker, so no general inference across expressions**, but the **result of a call** does propagate: the frontend records the declared result of the callee, so the receiver of the next call of a chain has a type and the chains of the calls are recorded |
| Packages | the `mod` declarations; a file is not a module (`foo.rs` and `foo/mod.rs` are the same module), and the `use` declarations are the dependencies between the packages |
| Membership | a method of an `impl` block hangs on the type the block is of, a method of a `trait` hangs on the trait, a function of a module hangs on the package, and a macro hangs on the package as well |
| Rules | `rust-flaws.yml`, **32** (see below) |
| Sample | the cross-language program of the audit: 4 packages / 10 types / 10 members / 44 lines / 14 references (0 unresolved) / 1 flaw; the Rust module has no sample project with true positives of its own, for its samples are the truth of the abilities and the truth of the rules |

**Known limits**: Rust **has no class inheritance**: the tree of the classes is empty and the tree of the promises (the traits) is the one that has a depth; `REFUSED_BEQUEST` does not exist at all, for a trait brings no state and there is no parent state to refuse. The grammar of `grammars-v4` is the one of Rust v1.60 and of the edition of 2018, and it reads 92.7 % of the files of 28 real crates with the six patches that are written down in the grammar files themselves, and no file is lost to a parse failure. The body of a macro is read, and the members that stand in it are not measured. A type parameter is a known name of the package and a lifetime is not a type at all. The type of a value that the sources do not write down is unknown, and the frontend does not guess it.

## 3. Side by side

| Language | Shape | Parser | Source of types | Rules | Sample: pkg/type/member/line | References (unresolved) | Flaws |
|---|---|---|---|---|---|---|---|
| Java | A | java-parser 3.28.2 | annotations + symbol solving | 33 | 3 / 8 / 75 / 233 | 266 (0) | 18 |
| C/C++ | A | libclang 18.1.1 | libclang | 33 | 2 / 2 / 6 / 19 | 11 (0) | 0 |
| Python | A | CPython `ast` | annotations + `ast` | 34 | 3 / 6 / 23 / 261 | 148 (0) | 21 |
| TypeScript | B | TS compiler 6.0.3 | **TypeChecker** | 34 | 4 / 8 / 39 / 354 | 230 (0) | 25 |
| JavaScript | B | TS compiler 6.0.3 | **checkJs inference** | 34 | 3 / 8 / 32 / 215 | 136 (0) | 13 |
| ArkTS | B | the ArkTS compiler `@ohos/typescript` 4.2.3-r2 | **TypeChecker** | 34 | 5 / 7 / 20 / 81 | 41 (0) | 3 |
| Kotlin | A | kotlin-compiler-embeddable 2.5.0 | **analysis API** | 34 | 8 / 43 / 170 / 625 | 430 (0) | 41 |
| Go | A | the vendored ANTLR grammar (generics included) | the types the sources write | **32** | 5 / 32 / 40 / 263 | 199 (0) | 26 |
| Rust | B | the vendored ANTLR grammar (the traits, the macros, the generics) | the types the sources write | **33** | 4 / 10 / 10 / 44 | 14 (0) | 1 |

The nine languages look for the same references now (type reference, attribute access, method call and inheritance are all counted), and **the completeness of the sample of every one of the nine languages is 100%**: the Kotlin sample had 5 unresolved references, the default constructor that the compiler generates implicitly, and it enters the model now (see §11.14 of `../metric-definitions.md`).
A type of an external library never counts as a reference, and only a name the project should hold and does not is a gap.

## 4. What a new language costs

1. **A frontend**: sources → model, with all five kinds of edge.
2. **A rule set**: one `<lang>-flaws.yml`, 32 rules as the baseline, changed only where the language genuinely differs.
3. **A cross-language consistency test**: the same code in two languages must produce the same complexity, nesting, parameter count, attribute count and type weight.
4. **A sample project**: true positives and true negatives — without a true negative there is no proof that the rules do not cry wolf.
5. **A rule evaluability test**: the condition and the severity bands of every rule must be evaluable.

The core, the CLI and the report writers change **not at all**.
