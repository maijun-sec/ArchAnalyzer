> **English** | [../zh/cpp-frontend-guide.md](../zh/cpp-frontend-guide.md)

C/C++ Frontend Implementation Notes (arch-analyzer-cxx)

> This document records the implementation that **has landed and runs end to end**, including the libclang ABI conclusions measured on this machine.
> It sits on **exactly the same level as the Java frontend**: it only performs the projection "source → FAMIX intermediate model";
> metrics, detection and quality all reuse core, and not a single line of detection logic is implemented twice.

---

## 1. The contract

`@java
public interface SourceFrontend {
    String languageId();               // "cxx"
    String displayName();              // "C/C++ (libclang)"
    SystemModel parse(ParseRequest request);
    default List<Rule> defaultRules(); // the rule set that ships with this language
}
`@

`defaultRules()` was added later: every frontend module carries its own rules YAML and the CLI loads the frontend's own one by default, so **C++ uses the C++ criteria and Java uses the Java criteria**, while the metrics and detection engine stays the same single set in every case.

| Field | Java frontend | C/C++ frontend |
|---|---|---|
| `sourceRoots` | source root directories | source root directories |
| `classpath` | jar / class directories | header search path (`-I`) |
| `compileDatabase` | null | the path of `compile_commands.json` |
| `moduleDescriptor` | null | the CMake/Make target name |
| `excludes` | exclusion fragments | exclusion fragments |

**Hard constraints (already respected)**: the frontend only references core's `model` / `frontend` / `detection` (rule loading) and **does not reference** `metrics` / `quality`. The frontend performs no detection at all; it only translates language facts into model facts.

---

## 2. Module skeleton (actual files)

`@
arch-analyzer-cxx/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/io/github/maijunsec/archanalyzer/cxx/
    │   │   ├── ClangFrontend.java     # the SourceFrontend implementation: traversal -> model projection -> edge resolution
    │   │   ├── ClangLibrary.java      # the four-level search of the libclang dynamic library
    │   │   ├── LibClang.java          # the FFM bindings (the hardest part of this repository, see section 3)
    │   │   ├── CursorKind.java        # the table of the CXCursorKind numbers (measured)
    │   │   ├── CxxModelBuilder.java   # cursor -> intermediate model projection
    │   │   └── CompileDatabase.java   # the reading of compile_commands.json and the cleaning of the flags
    │   └── resources/
    │       ├── rules/cxx-flaws.yml    # the 26 criteria of C++
    │       └── META-INF/services/io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend
    └── test/
        ├── java/io/github/maijunsec/archanalyzer/cxx/
        │   ├── CxxFrontendTest.java                 # the frontend model
        │   ├── CxxAnalysisTest.java                 # end to end: model -> measures -> defects
        │   ├── CxxMultiFileTest.java                # the merging across the TUs / the free functions / the five kinds of edge
        │   ├── CxxRulesTest.java                    # the evaluability of the rule set
        │   └── CrossLanguageConsistencyTest.java    # the item by item comparison with the Java frontend
        └── resources/
            ├── project/legacy.cpp                   # the C++ sample project
            ├── sample/hello.cpp                     # the smallest parsing sample (the input of CxxFrontendTest)
            ├── multi/                               # a cross-file sample (a header + two source files)
            │   ├── include/shapes.h
            │   └── src/{shapes.cpp,main.cpp}
            └── cross/{Sample.java,Sample.cpp}       # the equivalent samples of two languages
`@

---

## 3. libclang integration: why FFM and not JNA

JNA was the original plan. **Measurement killed it** — JNA's struct return and callback conventions are unreliable on MSVC x64
(6 experiments were run: struct returns got corrupted, visitor callbacks never fired).
In the end we switched to **`java.lang.foreign` of JDK 22+ (FFM)**: it describes the calling conventions precisely according to the platform ABI,
and structs passed by value and returned by value are handled by the runtime, so nothing has to be guessed by hand.

`@powershell
maven.compiler.release = 22      # FFM is only a final API from 22 on
`@

### 3.1 Struct layouts (measured)

| Struct | Fields | Bytes |
|---|---|---|
| `CXCursor` | kind(4)+xdata(4) + data[3] | 32 (4 words) |
| `CXType` | kind(4)+pad + data[2] | 24 (3 words) |
| `CXString` | data + private_flags | 16 (2 words) |
| `CXSourceLocation` | ptr_data[2] + int_data | 24 (3 words) |
| `CXSourceRange` | ptr_data[2] + int_data | 24 (3 words) |

FFM requires the alignment of the struct members to be consistent, and `ValueLayout.ADDRESS` is unbounded and cannot be used as a member,
so **every member is described with `ValueLayout.JAVA_LONG` (8-byte word)** and is decoded when it is read.

### 3.2 A few hard facts about using FFM (the pitfalls we hit)

| Fact | Conclusion |
|---|---|
| A struct **passed by value** (>8 bytes) is really "pass a pointer" on x64 | passing a pointer is enough for FFM |
| A struct **returned by value** | use FFM's sret: a handle type gets a first `SegmentAllocator` parameter → `invokeWithArguments(arena, args...)` is mandatory |
| The coordinates of `ValueLayout.ADDRESS.varHandle()` are **byte offsets** | the argument array switches to a `JAVA_LONG` sequence, `set(JAVA_LONG, i*8, addr)` |
| `invokeExact(Object[])` demands exact types for handle types | a mismatched handle argument type throws `WrongMethodTypeException`, use `invokeWithArguments` instead |
| `MemorySegment.ofAddress(addr).toArray(...)` reads a C string | a zero-length segment → returns an empty array; `reinterpret(1MB)` is required and the bytes are then read one by one |
| **A cursor may only be used inside the visitor callback** | once the callback returns libclang frees/reuses the cursor; using it outside the callback crashes the JVM |
| Reading a pointer | read the address with `JAVA_LONG`; do not use an `ADDRESS` varHandle for a small offset |

### 3.3 The ABI deviation of this DLL: CXDiagnostic is a pointer, not a struct

The upstream header defines `CXDiagnostic` as `{void* ptr_data[2]; unsigned int int_data}` (24 bytes).
**The libclang 18.1.1 (win_amd64) bundled in this repository passes it as an 8-byte pointer instead.** What happens if it is bound as a struct?

1. FFM thinks an sret is required, so it passes one extra hidden pointer → **every actual argument shifts one slot to the right**;
2. the native function reads the hidden pointer as the `CXTranslationUnit`;
3. it reads the `diagnostics` vector in the "fake TU" → reads all zeros → decides it is empty → returns an all-zero struct;
4. then `clang_getDiagnosticSeverity` dereferences a null pointer → **a process-level access violation**.

The measured decision process (using a "return buffer pre-filled with 0xAA" as the probe):

- the buffer **was not written** → the native function never used the sret channel it had agreed on;
- after changing the return type to 8 bytes we get `0x1c8b056f020`; handing it back to `clang_getDiagnosticSeverity`
  yields `severity = 3`, and `clang_getDiagnosticSpelling` yields
  `use of undeclared identifier 'undefinedCall'` —— completely correct.

**Solution**: `LibClang` has a built-in **runtime capability probe** —— the first time the diagnostics are read, it calls once following the "struct" convention
(the buffer is pre-filled with 0xAA and has an 8 KB zero region behind it so that the native function cannot read out of bounds):

- the buffer is written → this build follows the upstream header → take the struct channel;
- the buffer is not written → this build uses a pointer → take the pointer channel.

Both channels read severity / message / **file** / line / column correctly, and **switching to any libclang version requires no code change**.

A diagnostic carries **the file it stands in** (read with `clang_getPresumedLocation`, the same way as the file of a cursor):
the error of a header is reported when the .cpp that includes it is parsed, and it names **the header** and not the file that was parsed ——
the line and the column belong to the header. Which file a diagnostic stands in is the parser's word, and the frontend does not rewrite it.

### 3.4 Interfaces that cannot be used (they crash on this DLL)

| Interface | Symptom | Workaround |
|---|---|---|
| `clang_getFileName` | access violation inside libclang | use **`clang_getPresumedLocation`** to get the path of the file the cursor stands in (the output buffer of `CXString` is **16 bytes**, not 8) |
| `clang_getFileContents` | same | read the file contents directly with Java NIO |
| `clang_getDiagnostic` (bound as a struct) | the arguments shift out of place → crash | see the runtime probe of 3.3 |
| `clang_getTypeKind` | **not present in the export table** | the type kind is simply the first word of `CXType` |
| `clang_getSpellingLineNumber` | **not present in the export table** | use `clang_getExpansionLocation` for the line number |

> Lesson: **check the PE export table first** before binding; do not write symbol names from memory.
> The export table snapshot of this repository is in `build/libclang-exports.txt` (408 symbols).

### 3.5 Cursor kinds use numbers, not spellings

`clang_getCursorKindSpelling` returns **"C++ base class specifier"** for a base specifier instead of
`CXXBaseSpecifier`, and `CXXForRangeStmt` / `CXXConversion` also differ from the older names.
A spelling is not a stable identifier, so `CursorKind.java` stores the **measured numbers**:

| Number | Meaning | Number | Meaning |
|---|---|---|---|
| 2 | StructDecl | 21 | CXXMethod |
| 3 | UnionDecl | 22 | Namespace |
| 4 | ClassDecl | 24 | CXXConstructor |
| 5 | EnumDecl | 25 | CXXDestructor |
| 6 | FieldDecl | 26 | CXXConversion |
| 8 | FunctionDecl | 31 | ClassTemplate |
| 27 | **TemplateTypeParameter** | 30 | **FunctionTemplate** |
| 28 | **NonTypeTemplateParameter** | 32 | **ClassTemplatePartialSpecialization** |
| 9 | VarDecl | 39 | CXXAccessSpecifier |
| 10 | ParmDecl | 43 | TypeRef |
| 101 | DeclRefExpr | 44 | **CXXBaseSpecifier** |
| 102 | MemberRefExpr | 103 | CallExpr |
| 114 | BinaryOperator | 116 | ConditionalOperator |
| 202 | CompoundStmt | 203 | CaseStmt |
| 204 | DefaultStmt | 205 | IfStmt |
| 206 | SwitchStmt | 207 | WhileStmt |
| 208 | DoStmt | 209 | ForStmt |
| 223 | CXXCatchStmt | 224 | CXXTryStmt |
| 225 | CXXForRangeStmt | 350 | TranslationUnit |

> Note: this set of numbers **does not match** the numbers in the upstream header (upstream ClassDecl=1, StructDecl=2…,
> measured StructDecl=2, ClassDecl=4). Therefore the **measurements on this machine are authoritative**, and when the libclang
> version changes the kind probe has to be rerun. The binding no longer depends on any kind spelling.

---

## 4. compile_commands.json

The handling in `CompileDatabase`:

1. **prefer the `arguments` array**, and only when it is absent fall back to the `command` string and split it into words by shell rules;
2. drop `-c` / `-o <file>` / `-MF <file>` / `-MD` and the other switches that are irrelevant to "parse only";
3. **deduplicate by file** (the same header may show up in several translation units);
4. if the file is not in the database → fall back to the default flag for its extension (`.c` → `-xc -std=c11`,
   everything else → `-xc++ -std=c++17`);
5. **a relative path is resolved against the directory that holds the database** (the same for the `file` and for the `directory`),
   and a source file argument written as a relative path is recognised and left out of the compile arguments.

---

## 5. AST → intermediate model mapping

| Cursor kind (number) | Core model | Explanation |
|---|---|---|
| Namespace(22) | `PackageNode(Kind.NAMESPACE)` | the FQN uses `::` |
| ClassDecl(4) / StructDecl(2) / UnionDecl(3) / EnumDecl(5) / ClassTemplate(31) | `TypeNode` | `TypeKind.CLASS/STRUCT/UNION/ENUM` |
| CXXMethod(21) / CXXConstructor(24) / CXXDestructor(25) / CXXConversion(26) / FunctionDecl(8) | `BehaviouralNode` | the constructor carries `isConstructor=true` |
| FieldDecl(6) | `StructuralNode` | `isStatic` records the static member |
| VarDecl(9) (namespace / file scope) | `StructuralNode` | global variable |
| ParmDecl(10) | recorded in `BehaviouralNode.parameterTypes()` | the input of NPARAM / DATA_CLUMPS |
| CXXBaseSpecifier(44) | `INHERIT` edge | the base class name is "the type name without the class/struct keyword" |
| MemberRefExpr(102) | `ACCESS` edge | field read |
| CallExpr(103) | `CALL` edge | function call |
| BinaryOperator(114) | cyclomatic complexity | only `&&` / `\|\|` are counted |

FQN rule: **join with `::`, without a leading `::`** (for example `legacy::Record`,
`legacy::Processor::run(6)`). The method name carries the parameter count as a suffix, the same as on the Java side.

> **Merging an in-class declaration with an out-of-class definition**: `void Processor::stepOne() {...}` and the declaration inside the class are the same FQN;
> the one with the largest span (usually the out-of-class definition) is taken as the entity, and the access modifier is the first non-zero value.
> The cursor identity uses the composite key `kind|spelling|start|end|data[0]` ——
> using only `data[0]` collides, because inside one function body every statement's `data[0]` points at the same function node.

### 5.1 Two-phase modelling: why all types must be registered first

A translation unit of C/C++ sees the headers that are `#include`d. The same class is therefore reported once by each of several translation units.
The early implementation built a separate model for every translation unit, with two consequences:

- the same type is registered several times → the metrics counted per "class" are inflated;
- the later registration overwrites the earlier one → the **declaration** in the header (1 line) overrides the **definition** in the source file (3 lines),
  and the LOC of the `build/multi` sample drops from 20 lines to 5 lines.

The current approach is **two-phase modelling**:

| Phase | What it processes | Purpose |
|---|---|---|
| 1. `registerTypes` | the type cursors of **all** translation units (including the included headers) | first decide "who is who" |
| 2. `registerMembers` | the cursors of **the main file only** | a member is registered once, where it was really written down |

Phase 1 makes the owner across files resolvable: the definition of `void Processor::stepOne()` is in the .cpp and the class is in the .h;
if the type is not registered first, this definition cannot find its owner.
Phase 2 guarantees that a member is not registered twice: the declaration in the header is registered once when "that header itself is parsed",
and the definition in the source file is registered once when "the source file is parsed" —— they share the same FQN, and core's merge rules collapse them into one.

### 5.2 Merge rules: take the larger one, not the union

How the several reports of one entity converge is the key to cross-language consistency.
**Rule: take the larger size, take the union of the facts, replace the signature as a whole.**

| Field | Rule | Reason |
|---|---|---|
| `loc` / `nloc` / `cyclomaticComplexity` | take the max | the declaration and the definition do not overlap; the larger one is the real size |
| `sourceLineHashes` (the input of NLOC and of duplicated code) | **take the longer one** | taking the union would count "declaration 1 line + definition 3 lines" as 4 lines, making NLOC larger than LOC |
| `parameterTypes` | **replace the whole set** (keep the longer one) | taking the union would turn the parameter count of `Circle::Circle(1)` into 2 |
| `accessesOwnData` / `calledMethods` / `referencedTypes` | take the union | the accumulation of facts |

> These three rules were each a real bug once: NLOC larger than LOC, the arity of a constructor doubled, and an inflated duplicated-code rate.
> The regression protection is `CxxMultiFileTest`.

### 5.3 The five kinds of edge: ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS

The edges of the model are not only "calls". Every kind of edge is the evidence for one family of metrics:

| Edge | When it is produced | Who consumes it |
|---|---|---|
| `ACCESS` | it reads or writes a field of another type | ATFD / FDP / LAA |
| `CALL` | it calls a member | FANIN / FANOUT / CALLERS |
| `REFER` | it **mentions a type** in a signature, a field type or a local variable | CBO / type-level coupling |
| `INHERIT` | inheritance | DIT / NDD / HIT |

The `REFER` edges on the C++ side have three sources:

1. the `TypeRef(43)` cursor: the type references of local variables and parameters;
2. the return type of a function (`clang_getCursorResultType`);
3. the type of a field (recorded in `StructuralNode.typeFqn`).

**Call edges must be matched by "name + arity".** C++ allows overloading, so the name alone cannot locate the callee;
the method names of this model carry the arity (`Shape::area(0)`), so the frontend additionally captures the parameter count of the
called declaration (`clang_Cursor_getNumArguments`) and assembles the same FQN in order to connect them.
As a fallback it matches on the unique qualified name and records it on the real FQN of the target ——
that is how `CALLERS` (shotgun surgery) can find the callers.

> The same pitfall was hit on the Java side as well: `ResolvedMethodDeclaration.getQualifiedName()` carries no arity,
> so Java's call edges were constantly 0 and the `CALLERS` metric was meaningless. Both sides now match by arity.

### 5.4 Code that belongs to no type at all

C/C++ has a lot of code that belongs to no class: free functions, functions in namespaces, global variables.
They need a container, otherwise they disappear completely from the metrics, the rules and the reports.

| Entity | Container | Reason |
|---|---|---|
| free function / namespace function | `PackageNode.members()` | it belongs to the file or to the namespace, not to a type |
| global variable | `PackageNode.fields()` | same |

The package is the only container able to carry them. On the core side the entity set of the "method scope" is correspondingly
extended to "the members of a type + the free functions of a package", the pyramid gains one more `freeFunctions` count,
and the system-level metrics gain `SYS_FREE_FUNCTIONS` and `SYS_GLOBALS`.

---

## 6. Metric definitions (strictly aligned with the Java frontend)

| Concept | Java | C/C++ |
|---|---|---|
| cyclomatic complexity | 1 + if/for/foreach/while/do/catch/try/ternary + the **number of labels** of switch + `&&`/`\|\|` | 1 + if/for/range-for/while/do/catch/try/ternary + **each case/default** + `&&`/`\|\|` |
| nesting depth | the number of control structure levels (catch counts as the same level as try) | same on the left (**CompoundStmt is not counted**) |
| LOC | from the first line of the member to the last line | same on the left |
| NLOC | the number of **lines with code** inside the member's range (blank lines and comments removed) | same on the left (the implementation is pushed down into core's `SourceLines.countCodeLines`) |
| NPARAM | the length of the parameter type list | same on the left |
| ownership decision | provider == the host type, or the provider is one of its ancestors | same on the left |

> Nesting depth originally counted `CompoundStmt` as one more level, which made the same 4-level if come out as 10 on the C++ side
> and 4 on the Java side. **The cross-language consistency test exists to nail down this kind of definitional drift.**

---

## 7. How the C++ rule set differs from Java's

`rules/cxx-flaws.yml` has **36 rules** in total (21 of the type scope, 8 of the method scope and
7 of the package scope), and the core has **36** as well. They do **not** correspond one to
one:

| Rule | The criterion of the core | The criterion of C/C++ | Reason |
|---|---|---|---|
| `DATA_CLASS` | `noa>=3 && nom_acc>=4 && nom_nonacc<=2` | `noa>=3 && nom_nonacc<=2 && wmc_sub<=3` | a C++ attribute is usually public, so the criterion takes the "many public attributes" branch of the inFusion wording; the accessors are recognised now (a member that only reads or writes one field of its own type and does nothing else) |
| `UNDERUTILIZED_INTERFACE` | `is_interface==1 && fanin==0` | `is_abstract==1 && fanin==0 && nom>=1` | C++ has no interface, so look at the abstract classes |
| `UNNECESSARY_COUPLING` | the rule is there | the rule is **not** there | a C or C++ program has no import that could be unused; a header that nothing uses is a smell of the build and not of the design |
| `GLOBAL_DATA_ACCESS` | the rule is **not** there | the rule is there | a type that reads a global variable of another package is a coupling of the design, and it is the kind of smell the inFusion family calls *global access of global data* |

The remaining 32 rules have the same name and the same criterion, for Lanza's criteria are
language independent. The **levels** are the levels of the core as well, but the **bands** that
raise them are not carried over: the core raises the blob class, the complex function, the data
clump, the distorted hierarchy, the feature envy, the long function and the long parameter list,
and it adds a `CRITICAL` band to the god class; the rule set of C and C++ has none of them, and
the band of the data class asks for no accessors. Those bands are calibrated on the numbers of
Java, and the numbers of C and C++ are not the numbers of Java.

The architecture layer additionally produces `CYCLIC_DEPENDENCIES` (a structural decision, it does not go through the rule set),
so the tool can detect **37 kinds of defect in total**, more than the 24 of inFusion.

---

## 8. Known limitations

The semantics that this round corrected and that a regression test now holds (and that are therefore no longer limitations):
**the language comes from the `-x` flag that was really used for the parse** (a `.h` header is no longer read as C, so the visibility of the members of a header is right);
**a constant of an enumeration is a public attribute of its enum**, and the read of one is a data access;
**a static data member is a static attribute of its type**;
**an aggregate without a name is not modelled**, and its members belong to the nearest named type that holds it (before, they fell to the package and became global variables);
**a `try` block is not a decision point** (the catch clause is, which is the written convention of the metric definitions).

1. **Templates are modelled by their declaration**: a class template is a type, a function template is a member,
   a member template hangs on the type that holds it and a variadic template is a member as well;
   an **explicit specialisation** (`template <> class Box<bool>`) **stands on its own as a type**, named by its
   arguments (`Box<bool>`), and does not collapse into the template that it specialises; an **implicit
   instantiation** (`Box<int> b;`) only refers to that template and does not stand on its own.
   **A template parameter is a formal parameter and not a type of the project**, so a reference that names it
   **is not a gap** (every `T` used to be counted as an unresolved type reference, which drove the completeness
   of a project that uses templates to 0%).
   **The body of a template is visible in two places**: when a header is parsed **as a translation unit
   of its own**, the tree of the cursors of libclang holds the statements of the body of a member of a pattern
   right away; when the template is only instantiated implicitly **where it is used**, that parse holds the
   declaration of the member and none of the statements of its body. **The frontend therefore parses a file a
   second time**: the explicit instantiations that the
   project writes itself, together with the arguments that its own code uses, are added at the end of the file,
   the file is parsed again, the bodies come back, the statements, the state reads and the calls inside a
   template enter the model and **the measures inside a template are no longer too small**. The second parse
   **does not lose a body that was already seen**: the parse that holds more cursors is the one that is kept.
   When the added
   instantiations clash with an explicit specialisation of the source, that parse is dropped and the model is
   the one that the first parse gives. **A template is told apart from a class from a struct**
   (`clang_getTemplateCursorKind` hands out the kind of the declaration that it stands for); **the members of an
   instantiation are not in the model** - it is a shell, and its code is the code of the pattern.
2. The shapes after **macro expansion** are merged by FQN.
3. On this machine **AppLocker blocks the execution of downloaded EXE files**, so the route through `clang -Xclang -ast-dump=json`
   does not work (this is also one of the reasons for choosing libclang).
4. **The types outside the project do not enter the model**. The criterion is **whether the file that declares the type lies inside the project**:
   the cursor carries the path of the file it stands in (`clang_getPresumedLocation`), and the types declared in a file outside the
   project directory are skipped at the cursor collection stage: no type is registered, no inheritance edge is built, no reference is
   counted. The project is the source roots **plus the directory that holds the compile database**. The standard library and the
   third-party headers pulled in with `-I` are both outside the project, so a class derived from a standard library base class
   **produces no model gap** (this includes alias base classes and template base classes). The `std::` name rule stays as a
   companion and as the fallback.
5. **`compile_commands.json` now accepts relative paths**: a relative path is resolved against **the directory that holds the database**,
   and the source file argument is recognised and left out of the compile arguments (before, it was resolved against the process CWD
   and could not be stripped → libclang took the source file for a compile argument → the parsing failed: 0 types / 0 references).
   `-I` written together with the path (`-ID:/path`) and written separately now give the same result.
6. **The members in a header are only registered when "that header itself is parsed"**. Phase 2 of the two-phase modelling only
   processes the cursors of the main file: an included header is only used to determine the identity of the types, and its
   declarations are not registered as members. Therefore, if the header is not under the scan root, the pure declarations inside it
   (a declaration without a definition) do not appear in the model; the definition is still in the .cpp, so the amount of code is accurate.
   **A header is parsed with the flags of the translation unit that includes it**: a compile database names the translation units
   of a build and a header is not one of them. Before, a header was parsed with the default flags of its extension
   (`-xc++ -std=c++17`), so **the include paths and the macros of the compile database were lost**, the standard library
   headers were not found (`'string' file not found`), that parse degraded and the bodies of the templates, the state
   reads and the calls were all gone. **The frontend parses the translation units that the database names first**, takes
   the files that every one of them includes with `clang_getInclusions`, and **parses a header with the flags of the
   translation unit that includes it** (the include paths, the target and the macros go with it; the language is told
   explicitly with `-xc++`, for the compiler reads a `.h` file as C). Measured on a real project that includes the
   standard library: **no clang error at all** after the fix, and the complexity of `Item::add` is 2, its size is 8
   lines, the call it makes to `Item::combine` and the state it reads in `Item#value_` and `Item#weight_` are all in
   the model; before the fix the header of the same project degraded, the complexity fell to 1, the size to 1 line and
   the state reads to none.
7. **The path of the file a cursor stands in comes from `clang_getPresumedLocation`**. `clang_getFileName` always crashes on this DLL,
   but `clang_getPresumedLocation` gives the same name by another route (the output buffer of `CXString` is 16 bytes).
   The file that declares a type is taken from the declaration of the **canonical** type, so an alias names the file of the type it stands for.
8. **Parsing time with the real standard library**: this machine's CLion ships the complete libstdc++ of MinGW GCC 15.2.0.
   Before the fix, modelling a single-file project that only does `#include <exception>` took **more than 280 seconds and still
   did not finish** (`g++ -fsyntax-only` on the same file takes 0 seconds —— what is slow is the FFI collection of the frontend,
   not the parsing of libclang); after the fix, **the same file completes in 1 second**. The reason is that the collection stage no
   longer walks the entire cursor subtree of the standard library. Under a real STL the model no longer contains the types of the
   libstdc++ internal namespaces (see item 4 above): measured, 33 types go down to 1.
9. **A lambda is not a member**, and a closure has no cursor of its own: its branches are counted in the host member, and
   its accesses and calls are attributed by line range. **The complexity is counted by line range and not over the cursor
   subtree**, so a local class or a nested lambda inside a method is counted twice - once for the inner member and once for
   the outer one. The Java frontend walks the tree.
10. **`friend` is invisible**: a friend function is not a member, but the private fields it reads count as **somebody else's**
    data - ATFD, FDP and LAA are too large, and FEATURE_ENVY and INTENSIVE_COUPLING report false positives.
11. **The macros and the preprocessor branches are invisible**: the frontend has no macro cursor, so the code a macro expands
    to belongs to the expansion site and the LOC of the macro itself is never counted; the side of an `#ifdef` that the
    build did not choose is not in the LOC, the NLOC or the complexity - the tool reports the complexity of **one build
    configuration**.
12. **An indirect call through a function pointer**: the callee is a variable and its owner is unknown, so the call is
    neither resolved nor counted as a gap, and the RFC is too large.
13. **virtual, override and final are not modelled**: NOC is computed by name and arity, so a method that *hides* a base
    method of the same arity counts as an override.
14. **A type nested in a type gets the package of the directory**, and not the package of the type that holds it, so CE,
    CA and IF are off.
15. **The C idiom `typedef struct {…} Foo;`**: a record whose name is empty is skipped, and every measure of that type is
    missing.
16. **C++17 is the default**: concepts, modules and coroutines need `-std=c++20`, or a compile database that says so.
17. **The package of a type is the directory of the file that names it first**: the types are registered in the order of the
    files, and the first file that names a type owns it - and a **forward declaration names it as well**, so a header that only
    says `class Right;` claims the type for its own directory. A type that two directories name therefore belongs to the
    directory the frontend reads first, and the CE, the CA and the IF of the packages are off for it.

---

## 9. Running it

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      '<jackson/snakeyaml and the other dependencies>'
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-cxx\src\test\resources\project --lang cxx -o build\report-cxx.json
`@

The lookup order for libclang (four levels):
the `archanalyzer.libclang` system property → the `ARCHANALYZER_LIBCLANG` environment variable →
searching upward from the current directory for `tools/libclang/` → handing the bare file name to the system loader.

> `--enable-native-access=ALL-UNNAMED`: JDK 24+ warns about the restricted methods of FFM;
> with this flag there are no warnings.

---

## 10. Acceptance results

| Item | Status | Evidence |
|---|---|---|
| `frontends` can list `cxx` | ✅ | the SPI registration file |
| parsing a real C++ project yields a non-empty model | ✅ | `legacy.cpp` → 4 types / 2 packages / 19 methods |
| the defects are detectable and their values can be checked by hand | ✅ | 5 detected: too deep nesting, data class, too long parameter list, lack of generality, traditional breaker, each with a trace |
| the values agree with the Java frontend for the same algorithm | ✅ | `CrossLanguageConsistencyTest`: complexity/LOC/NLOC/nesting/parameters/attributes/type weight are equal item by item |
| every metric has at least one hand-computed sample | ✅ | `ExtendedMetricsTest` (10 cases, covering 30 new metrics) |
| the rule set is evaluable | ✅ | `CxxRulesTest`: the conditions and the severity bands of all 36 rules are evaluable |
| end to end | ✅ | `CxxAnalysisTest`: model → 112 metrics → defects → QDI |
| merging across translation units | ✅ | `CxxMultiFileTest`: the declaration in the header and the definition in the source file converge into one member (LOC takes the definition, not the union) |
| free functions and global variables enter the model | ✅ | `CxxMultiFileTest`: `total(2)` and `main(0)` enter the model and the metrics, pyramid freeFunctions=2 |
| all five kinds of edge are present | ✅ | `CxxMultiFileTest` + the `relations` section of the report: ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS |
| the model completeness is real | ✅ | the kinds of reference are counted and reported one by one (the `project` sample: 19 type references, 34 attribute accesses, 0 method calls, 1 inheritance - 54 in all, 0 unresolved); standard library types do not count as unresolved |
| system-level metrics | ✅ | 15 `SYS_*` indicators (size, complexity, abstraction, duplicated-code rate, dependency edges) |
| HTML report | ✅ | `HtmlReportWriter`: a self-contained single page, styles/scripts/data inlined, drillable down to the threshold |

`CrossLanguageConsistencyTest` takes the Java version and the C++ version of the same piece of code
(`src/test/resources/cross/Sample.java` and `Sample.cpp`),
and asserts item by item that complexity, length, lines of code, nesting depth, parameter count, attribute count and type weight are equal.
**This test really caught a bug during development**: the Java frontend never registered the parameter types,
so the "too long parameter list" and "data clump" rules on the Java side could never fire.
