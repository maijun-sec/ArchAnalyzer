> **English** | [../zh/metric-definitions.md](../zh/metric-definitions.md)

Metric Definitions

> Every metric states three things here: **what exactly it counts**, **which paper it comes from** and **which verifiable differences this implementation has from the paper**.
> There is only one purpose: so that every conclusion can be audited, questioned and reproduced on another implementation.

Statistical basis: the metric registry of the core holds **117 metric calculators and 113 distinct metric ids**
(method scope 15 / package scope 15 / system scope 15 / type scope 70;
the ids `cyclo`, `loc`, `nloc` and `max_nesting` belong to the method scope and to the type scope at the same time).
All the thresholds are written in `resources/rules/*.yml`; no number is hard-coded in the code.

---

## 0. General principles

### 0.1 The five kinds of edge in the model

The frontend records five kinds of relation while it parses the sources; the metric layer **only reads the edges of the model** and never computes them a second time out of the member collections:

| Edge | Meaning | Shape |
|---|---|---|
| `CALL` | one member calls another member | member → member |
| `REFER` | an entity names a type in its signature or in its body | member / type → type |
| `INHERIT` | one type extends another type | type → type |
| `ACCESS` | a member reads or writes an attribute of another type | member → attribute |
| `GLOBAL_ACCESS` | a member reads or writes a **global variable**, one that belongs to no type | member → global variable |

> **Audit note**: the CBO, FANIN, FANOUT, the package level CE/CA/IF/D and the cycle detection of the old implementation **do not read these edges**.
> The edges did enter the model, yet the metric layer only looked at the collections of members, so the fact that "a signature names a type of another package" was completely invisible to the coupling metrics.
> Now `MetricContext` builds the index once and the five metric chains share it; one change repairs five distortions at the same time.

> **An inheritance edge and a hierarchy edge are not the same thing**: the `INHERIT` edge of the model records **what the source says** -
> the `implements` of Java, the `implements` of TypeScript and ArkTS and the implicit satisfaction of Go
> are all recorded as inheritance edges. The metric layer treats only the **hierarchy edge** as an inheritance:
> the edge counts when the two ends belong to the same family - two classes, or two contracts. The edge between
> a class and an interface is the keeping of a promise and not an inheritance: the class has to provide the
> operations of the interface, but it inherits nothing from it (an interface carries no state to inherit),
> and it is not one of its ancestors. The tree of the classes and the tree of the contracts are therefore two
> trees of their own, and the measures of the inheritance family always count the one the type belongs to.
> The criterion is implemented once in the core (`MetricContext.isHierarchyEdge`) and holds for all eight
> languages.

### 0.2 What counts as an "attribute" and as an "access"

* **Attribute** = a `StructuralNode` of the model: the fields of Java, the enum constants (an enum constant is an implicit static field), the member variables of C/C++, the class attributes and the `self.x` instance attributes of Python.
* **a state that a JavaScript class puts into itself in its constructor is an attribute of the class** - a JavaScript class may declare its state as a field of the class or as an assignment to `this` in its constructor, and the second way is the ordinary one in a lot of code. The frontend reads the assignments of the bodies and records the state they put into the class, and the compiler is asked about the values: the type of the state is the type of the value. Two assignments that agree keep the type and two that do not agree leave the state without one, for nothing says which of the two it holds. **Only an assignment puts a value into the state**: a comparison and a logical operation read it, so `this.ready && other` does not make a state called `ready`; an assignment that changes the state in place says that the state is there, but not what it holds. It is written down in the gap list as D95.
* **Access** is recorded as `providerType#attribute`:
  * reading the field of another object directly → recorded as an **access to foreign data** (foreign);
  * reading the state of another object through a getter → also recorded as an access to foreign data, but a separate collection of the accesses "via an accessor" is kept as well;
  * reading the state of the own class (including its ancestors) → recorded as an **access to own data** (own).
* **the accessor that the compiler writes for a property reads that property** - in Kotlin the compiler writes a getter and a setter for every property, and both of them reach the data of their own type, the same way a getter that is written down does. Without this the cohesion of a Kotlin type was computed from fewer relations than the cohesion of the same type in the other languages: the tight cohesion of the cross-language sample was 1/15 in Kotlin and 1/1 in the other seven. It is written down in the gap list as D71.
* This normalisation is the key to comparability across languages: `order.getTotal()` in Java, `order.total` in C++ and `order.total` in Python all mean "reading one attribute of another object", so ATFD/LAA can be compared across languages.

### 0.3 Cyclomatic complexity

Each frontend counts the decision points with the syntax of its own language: `if`, `while`, `for`, `case`, `catch`, `&&`, `||` and the ternary expression.
**A `try` block is not a decision point of its own**: the catch clauses beside it are the alternatives to the block, so it is the catch that is counted and not the try.
**A `switch` statement is not a decision point of its own** either: its cases are the decision points, and the statement itself only opens a level of nesting.
All eight frontends agree on this, and every one of them holds a test of its own that says so: `JavaDecisionTest`, `CxxDecisionTest`, `TypeScriptDecisionTest`, `JavaScriptDecisionTest`, `ArkTSDecisionTest`, `PythonDecisionTest`, `KotlinDecisionTest` and `GoDecisionTest`, 27 cases in all, written over the same code in the eight languages.
The agreement was not always there: the TypeScript family counted the try block and the switch statement of its own, and Kotlin counted the try block, so the same code came out with a different complexity in three of the eight languages. It is written down in the gap list, D70.
In Python `elif` counts as one decision and does not deepen the nesting; **a `with` opens a block of its own and deepens the nesting** (the body of it runs under the guard of the context manager); an `and/or` chain counts `len(values)-1` short-circuit operands.
Three constructs count on their own: the safe call operator of Kotlin is a branch on the receiver, the elvis operator is the conditional expression of the language, and the nullish coalescing operator of TypeScript is a short circuit.
ArkTS allows only one catch clause beside a try, so its sample of the catch clauses holds one catch and a complexity of three.

### 0.4 Free functions and global variables

Much of the code of C/C++ and of Python belongs to no type at all. Free functions and global variables therefore enter the model (attached to a package),
`SYS_METHODS`/`SYS_FREE_FUNCTIONS`/`SYS_GLOBALS` count them,
and the package level LOC/complexity counts them as well — otherwise the size of a C/C++ project would be reported as a fraction of its real size.

### 0.5 Model completeness

`modelCompleteness.resolutionRatio` = **the references that resolve to an entity of the model / the total number of the references looked up**.
A reference that points at the JDK, at a third-party library or at the Python standard library **counts neither as resolved nor as unresolved**: it was never supposed to be in the model, so it is not a gap.
Only "a type of the project is referenced while the model does not hold it" counts as unresolved.

The composition of the denominator is now **the same in all eight frontends**: type reference, attribute access, method call and inheritance are all counted, and every kind is reported on its own.
**The access to global data is the fifth kind**: the six frontends that have global variables count it, and Java, which has none, declares the four (see §0.8).
The completeness of the sample projects is measured, not assumed: **the sample of every one of the eight languages is at 100%**.
The Kotlin sample used to have 5 of its 429 references unresolved, the default constructor that the compiler generates implicitly; it enters the model now (see §11.14).

**The decision whether a reference is a gap (unresolved) differs per frontend as well**: only "a type of the project is referenced while the model does not hold it" is a gap.
TypeScript / Kotlin decide with "the set of types the file is expected to hold", Go with the package qualifier, Java with the result of the symbol solving,
C/C++ with "**in which file the type is declared**"; Python cannot tell "a type of a third-party package" from "a type missing inside the project",
so **an owner whose type cannot be inferred never counts as a gap** (see §11.16).

The rule for C/C++ is this: **a type that is declared in a file outside the project directory** (such as `std::exception`) belongs to a library outside the project,
so it counts neither as resolved nor as unresolved; **a type that the project declares and the model does not hold** is a real gap.
The types of the standard library do not enter the model either — they are declared in the headers of the standard library —
so "derived from `std::exception`" produces neither an inheritance edge nor a gap (see §11.21).

### 0.6 The five facts the model gained

The version of the model contract is `archanalyzer.model.v5`; a file of version 1, of version 2, of version 3 or of version 4 is still read, and a visibility that the file does not state is derived from what it does state.
A file of version 2 holds no edge of the accesses to global data, so the model read from it simply does not know them;
a file of version 3 holds no fact of the export of a type, so the types it holds are read as types that are not exposed.
Compared with version 1, the model records five facts more:

| Fact | Where it is recorded | Who fills it | What it is used for |
|---|---|---|---|
| **Visibility** | the `visibility` of the members and of the attributes (PUBLIC / PROTECTED / PACKAGE / PRIVATE) | the frontend | the one measure `NPA`; the precondition of the encapsulation criteria |
| **Returned type** | the `returnTypeFqn` of a member | the frontend | the coupling between a member and the type it returns; an audit can read directly which type a method returns |
| **Unused imports** | the `unusedImports` of a type (a list of simple names) | the frontend | the measure `UNUSED_IMPORTS`; the criterion `UNNECESSARY_COUPLING` (see §0.7) |
| **The accesses to global data** | the `GLOBAL_ACCESS` edges of the model (who reads which global variable) | the frontend | the measures of the family GAGD; the criterion `GLOBAL_DATA_ACCESS` (see §0.8) |
| **The export of a type** | the `exported` of a type | the frontend (TypeScript / JavaScript / ArkTS read the `export` modifier, and the `export { Name }` and `export default Name` statements at the bottom of a file) | the measure `IS_EXPORTED`; the form of the criterion `UNDERUTILIZED_INTERFACE` in JavaScript (see §11, item 17) |

The visibility is decided by the **frontend**, because only the frontend knows the access rules of the language it reads:

| Language | How it is decided |
|---|---|
| Java | the four levels `public` / `protected` / package private / `private` |
| Go | a name that starts with a capital letter is exported (public), every other name is private |
| Kotlin | `public` / `internal` / `protected` / `private`; `internal` is recorded as the package level |
| Python | the naming convention of PEP 8: a name that starts with `__` is private, a name that starts with `_` is internal, the rest is public; a special name such as `__init__` stays public |
| C / C++ | the access specifier that libclang reports (public / protected / private); C has no access levels, so everything is recorded at the package level |
| TypeScript / ArkTS | the modifiers that the type checker reports; **a declaration that states no modifier is public, because that is the default of the language** |
| JavaScript | no access levels at all: **a member of a class is read from everywhere the class is read, so it is public** (a field behind a hash stays private); **a declaration at the file scope is bound to that file, so it is recorded at the package level** |

The returned type is filled in by the frontend as well: only the frontend sees the type as the code wrote it.
Once it is there, a REFER edge joins the member to the type it returns, and the denominator of the coupling measures comes closer to the dependencies that the source really writes down.

The **types of the parameters** are filled in by the frontend as well, and they are written in a list
**in the order of the signature** (the `parameterTypes` of a member). The **length of that list is the
number of the parameters** (`NPARAM` reads it), so **the entry of a parameter whose type is not known is
null**: the name of a parameter is not a type, and an empty string is not a type either. **A type of the
project is recorded by its qualified name** (the way the other seven frontends write it), and a type the
project does not know is recorded the way the source writes it — so that the types of the parameters of the
whole project are written the same way and the pairs of them can be compared. The **parameters
that travel together** (the measure `CLUMP_PARAMS` and the criterion `DATA_CLUMPS`) count only the
parameters **whose type is written down** — a parameter whose type is unknown is no part of a group,
otherwise "three classes that all take (order, customer), two parameters without a type" would be reported
as a clump of data, although the source says nothing at all about what those parameters are.

### 0.7 The unused imports: the fact behind Unnecessary Coupling

The **Unnecessary Coupling** of the inFusion help documentation v1.8.0 says that a file imports a class it never uses.
An import claims a dependency that does not exist: it hides where a type comes from, and it breaks when somebody moves the type.

**What the model records is a fact only the frontend knows**: the `unusedImports` of a type holds the **simple names** (`Map`, `os`, `debounce`), not the qualified paths.
Only the frontend can read an import statement, and only the frontend can say which names the file mentions.

**How "not used" is decided**:

1. An import binds a **name**; that name counts as unused when it does not appear **on a word boundary** anywhere in the **body of the file** (the import statements left out).
2. The body is read from the **text of the file**, not from the syntax tree: a name that is only mentioned in a comment counts as **used**. Missing a finding is better than reporting a wrong one.
3. A **wildcard import** (`import a.*`, `from m import *`, `import * as ns`) binds names that cannot be enumerated, so it is **not judged**.
4. A **static import** (`import a.b.C.member`) binds a member whose use cannot be decided here, so it is **not judged**.
5. The imports belong to the **type that owns the file**: the type whose name is the name of the file, otherwise the first type the file declares. A file that declares no type (a Python module of functions, a plain TypeScript script) has nowhere to put the fact, so **nothing is reported**.

**The languages one by one**:

| Language | How an import is written | The name it binds | What is judged |
|---|---|---|---|
| Java | `import java.util.List;` | `List` | a static import is not judged |
| Kotlin | `import a.b.C` / `import a.b.C as D` | `C` / `D` | a wildcard or a static import is not judged |
| Python | `import a.b` / `import a.b as c` / `from m import x` | `a` / `c` / `x` | only **top level** imports are judged; `from __future__ import ...` is not judged; a file with no class reports nothing |
| TypeScript / JavaScript | `import X from 'm'` / `import { a as b } from 'm'` | `X` / `b` | `import * as ns` is not judged; `import type` is judged as usual |
| ArkTS | as TypeScript | | as TypeScript |
| Go | no import statement | — | **does not apply**: an unused import in Go is a compile error |
| C / C++ | `#include`, not an import | — | **does not apply** |

**The criterion**: `UNNECESSARY_COUPLING` (TYPE scope, `unused_imports >= 1`) - a **structural decision, no threshold**: one unused import is one finding.
Severity LOW, weight 0.3, design property COUPLING.

### 0.8 The accesses to the global data: the fact behind the GAGD family

A **global variable** is a variable that **belongs to no type**: it stands at file scope in a package
(the globals of C/C++ and of Python, the package level `var` of Go, the file level variables of
TypeScript and of Kotlin). The model attaches it to the **package**: its FQN is "the FQN of the package
+ `.` + the name of the variable", and its owner is null.

What the model records is **who reads which global variable**: an edge of the kind `GLOBAL_ACCESS`,
from the member to the global variable.

**Why a kind of its own**: the key of a data access is "provider type # attribute", and the provider of a
global variable is a **package**. A package that was counted as if it were a type would pollute FDP and
the other coupling measures, so the accesses to global data are an edge of their own, and no coupling
measure reads them.

**How an access is judged**:

1. The name of the global variable appears in the body of the member as a whole word -> one access. The
   text is the **text of the file**, so a mention in a comment counts as an access (better one too many
   than one too few).
2. A **local variable or a parameter** of the member that carries the same name hides the global -> no access.
3. Two globals of the project that share a name: the source cannot say which one is read -> neither counts.
4. The body of a member = the lines of its file from the start line of the member to its end line.

**Per language**:

| Language | How a global variable is written | Judged |
|---|---|---|
| Python | a module level assignment | matched by name; a local variable or a parameter of the same name hides it |
| Kotlin | a file level `val` / `var` | the same |
| TypeScript / JavaScript | a module level `const` / `let` / `var` | **decided with the symbol resolution of the compiler** (more precise): a local of the same name does not hide it, a comment or a string is not an access, and two globals of the same name are not confused |
| ArkTS | the same as TypeScript | matched by name, but the identifiers are taken with the scanner of the compiler, so a comment or a string is not an access |
| Go | a package level `var` / `const` | matched by name; a name declared in the member (a parameter, a local, a range variable) hides it |
| C / C++ | a variable of file scope | matched by name; a local variable or a parameter hides it |
| Java | **there are no global variables** | **not applicable**: a field at file scope is not legal Java; a static field of a class is an attribute of that class, and the model holds it already |

> **The two ways have to be told apart**: TypeScript and JavaScript decide with the symbol resolution of the
> compiler, the other five languages match **by name**. On a project where a local variable of the same name
> hides a global, or where two packages hold a global of the same name, the two ways do not give the same
> numbers - the resolution is more precise, the name match is more conservative.

**The criterion**: `GLOBAL_DATA_ACCESS` (TYPE scope, `cross_package_global_accesses >= 1`) -
a **structural decision, no threshold**: one type that reads a global variable **of another package** is
one finding. Severity MEDIUM, weight 0.4, design property COUPLING. The rule is not in the rule set of
Java, which has no global variables.

---



## 1. The SIZE family (type scope)

| id | Definition | Source | Deviation |
|---|---|---|---|
| `NOM` | the number of the members declared by a type | Lanza & Marinescu 2006 | the constructors are included; the module functions of Python do not sit on a type |
| `NOA` | the number of the attributes declared by a type | Lanza & Marinescu 2006 | the enum constants count as attributes |
| `NOPUBM` | the number of public methods | the inFusion help documentation v1.8.0 (the defect prediction literature calls it NPM) | Python has no access modifiers; its visibility follows the naming convention of PEP 8, so a member whose name starts with an underscore does not count as public (see §0.6) |
| `NOM_ACC` | the number of accessor members | Lanza & Marinescu 2006 | the recognition of the accessors is the job of the frontend: Java recognises get/set/is/has and the no-argument method of the same name; Python recognises `@property`; C/C++ recognises a member that only reads or writes one field of its own type and does nothing else, either under a get/set/is/has name or under the name of the field it hands out |
| `NOM_NONACC` | the number of the non-accessor members | Lanza & Marinescu 2006 | ditto |
| `NPA` | the number of the public attributes | the NPA of the defect prediction literature (the Lanza & Marinescu 2006 catalogue calls it NOPA) | the visibility is decided by the frontend, see §0.6 |
| `WMC` | the sum of the cyclomatic complexity of the members | Chidamber & Kemerer 1994 | the static methods and the constructors are included |
| `WMC_SUB` | the sum of the complexity without the accessors | Lanza & Marinescu 2006 (the WMC_sub of the God Class criterion) | ditto |
| `WOC` | a second name for the same value as `WMC` | Lanza & Marinescu 2006 (God Class uses WMC + DIT) | **this implementation gives only half of the WMC**: the DIT term is not added |
| `CYCLO` | the sum of the cyclomatic complexity at type level | McCabe 1976 | the same value as `WMC`; both names are given |



## 2. The COHESION family (type scope)

| id | Definition | Source | Deviation |
|---|---|---|---|
| `TCC` | the pairs of members that share an instance variable / all the pairs of members | Lanza & Marinescu 2006 | the denominator is the number of the instance methods that take part in the analysis (no statics, no constructors). The accessor that the compiler writes for a property in Kotlin reaches the property it serves, so it takes part in the pairs like any other member |
| `LCC` | the relations of TCC plus "call each other" and "read the attributes of the type of the other" | Lanza & Marinescu 2006 | the old implementation counted only the first two, so the LCC was systematically too low; this implementation completes the third relation, the uses relation |
| `CM_PAIRS` | the number of the directly related pairs of members | Lanza & Marinescu 2006 (the CM family) | — |
| `CM` | the number of the members related to at least one other member | Lanza & Marinescu 2006 (CM) | — |
| `NCM` | the number of the members related to nobody | Lanza & Marinescu 2006 (NCM) | — |
| `LCOM` | 1 − LCC | defined by this tool (explicitly marked as such) | **not** the LCOM of Hitz-Montazeri and **not** the LCOM\* of Briand; to avoid misleading, `LCOM_H` is given as well |
| `LCOM_H` | NCM / the number of the members that take part in the analysis | Hitz & Montazeri 1996 | the same source as `NCM`, only normalised |

> **Definition correction record**: the old implementation called the "number of the related pairs" CM and the "number of the cohesive members" NCM, which is **exactly the opposite** of the naming of Lanza; the two have been swapped in this round.



## 3. The COUPLING family

| id | Scope | Definition | Source | Deviation |
|---|---|---|---|---|
| `ATFD` | method | the number of the foreign attributes accessed | Lanza & Marinescu 2006 | reading a field directly and reading it through a getter have the same weight |
| `ATFD_W` | method | the weighted ATFD: a direct field read counts 2, a read through an accessor counts 1 | defined by this tool (the weighted form); the measure itself from Hitz & Montazeri 1998 / Lanza & Marinescu 2006 | **the weights are a convention of this tool**: 2 for a direct access, 1 for an accessor. **Checked this round**: the attribution used before (Berg & Zazworka 2012, HITZ/METRIC) is in neither of the two bibliographic indexes that could be reached (Crossref and Springer Link, with a working control query), and the initial of the author does not match the record that can be found, so that attribution is withdrawn; no rule uses this measure |
| `FDP` | method | the number of the types that provide the foreign attributes | Lanza & Marinescu 2006 | — |
| `LAA` | method | the number of the own attributes / the number of all the attributes accessed | Lanza & Marinescu 2006 | "own" includes the attributes of the ancestors |
| `ATFD_MAX` / `FDP_MAX` / `LAA_MIN` | type | the aggregation of the method level metrics | Lanza & Marinescu 2006 | `LAA_MIN` takes the minimum only among the methods that touch at least one attribute |
| `CBO` | type | the bidirectional coupling: the types called ∪ the types named in a signature ∪ the types inherited ∪ the types whose data is read ∪ the types that call the methods of this type | Chidamber & Kemerer 1994 | **"named in the signature of somebody else" is not counted**: otherwise an enum used everywhere would get a coupling of 100+, and that is usage, not coupling; the question "how many use me" is carried by `FANIN` |
| `FANOUT` | type | the number of the types this type depends on | Chidamber & Kemerer 1994 | the outgoing edges have the same definition as in the CBO (REFER included) |
| `FANIN` | type | the number of the types that depend on this type | Chidamber & Kemerer 1994 | the REFER and the INHERIT are counted: otherwise an interface that appears only in the signature of others would be mistaken for something nobody uses |
| `AFD` | type | ΣATFD / the number of the members that take part in the analysis | Lanza & Marinescu 2006 (the God Class criterion) | the denominator is now the number of the instance methods, not of all the members |
| `CALLERS` | method | the number of the **distinct methods** that call this method | defined by this tool | the meaning is a "high fan-in bottleneck", **not** the shotgun surgery; the latter is the type level `SHARED_ATTRIBUTES`; the free functions are behavioural entities as well, so a free function that calls a member is one of its callers |
| `EXTERNAL_CALLS` | method | the number of the **external methods** the method calls: the callee is declared by a type of the project and is not a member of the type of the method itself | defined by this tool; the measure behind the Intensive Coupling of the inFusion help documentation v1.8.0 | a free function is not external, and a call that the frontend could not resolve is not counted at all |
| `EXTERNAL_TYPES` | method | the number of the types the external calls concentrate in | defined by this tool; the second half of the criterion of the inFusion help documentation v1.8.0 | the types of the standard library are not types of the project, so their calls are not counted either |
| `UNUSED_IMPORTS` | type | the number of the imports of the file that nothing uses | the inFusion help documentation v1.8.0 (the fact behind Unnecessary Coupling) | only the frontend can decide it, the definition is in §0.7; it does not apply to Go and to C/C++ |
| `GAGD` | type | the number of the **distinct global variables** the members access | the inFusion help documentation v1.8.0, GAGD (Global Access of Global Data) | only the frontend can decide it, the definition is in §0.8; it does not apply to Java (it has no global variables) |
| `GLOBAL_ACCESSES` | method | the number of the distinct global variables a member accesses | defined by this tool | the definition is in §0.8; it does not apply to Java |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | type | the number of the global variables **of another package** the members access | defined by this tool | the fact behind the criterion `GLOBAL_DATA_ACCESS`; the definition is in §0.8 |

> The accesses to global data (the family GAGD) belong to the coupling family as well: they say how much a
> type depends on the global state of the system.



## 4. The INHERITANCE family

| id | Scope | Definition | Source | Deviation |
|---|---|---|---|---|
| `DIT` | type | the **depth of the longest path** to the root of the inheritance tree (the root is 1) | Chidamber & Kemerer 1994 (the depth definition) | the old implementation took the number of the ancestors; the number of the ancestors is stored separately as `ANCESTORS` |
| `ANCESTORS` | type | the number of all the ancestors (transitive) | defined by this tool | — |
| `NDD` | type | the number of the direct subclasses | Chidamber & Kemerer 1994 | the transitive closure is not taken |
| `HIT` | type | the height of the subtree | Chidamber & Kemerer 1994 | — |
| `AVG_NDD` | package | the average number of the direct subclasses of the types of the package | the metric pyramid of inFusion | the old implementation was the ratio of the transitive descendants; that ratio is stored separately as `DESCENDANT_RATIO` |
| `AVG_HIT` | package | the average of the height of the inheritance tree of the types of the package | the metric pyramid of inFusion | the old implementation took "the height of the forest of the roots inside the package" and had a random degenerate branch; it has been removed |
| `DESCENDANT_RATIO` | package | the share of the transitive descendants of the types of the package in the number of the types of the package | defined by this tool | — |

**The "inheritance" of this family is the hierarchy edge** (the criterion is in section 0.1): the tree of the
classes and the tree of the contracts are two trees of their own, and the family always counts the one the
type belongs to. **The coupling is not lost**: the dependence between a class and an interface still counts
(`CBO` / `FANIN`), and a type that implements an interface still counts as replacing the operations of that
interface (`NOO` / `NOI` / `NNEW`, see the deviation 15 of section 10) - so on one and the same type
`ANCESTORS` is one smaller while `NOI` still counts the operations of the interface: one says "what does it
inherit", the other says "what does it replace".



## 5. The shape family

| id | Scope | Definition | Source | Deviation |
|---|---|---|---|---|
| `LOC` | method / type | the number of the physical lines the member spans | — | the declaration line and the line of the closing brace are included |
| `NLOC` | method / type | the number of the lines that carry code (no blank lines, no comments) | — | the method level, the type level and the system level are **unified** on one and the same definition (the nloc counted by the frontend) |
| `MAX_LOC` / `AVG_LOC` / `MAX_CYCLO` / `AVG_CYCLO` | type | the extremes and the averages of the member metrics | — | — |
| `MAX_NESTING` | method / type | the maximum nesting depth of the control structures | Lanza & Marinescu 2006 | the nesting depth is computed by each frontend from the syntax |
| `NPARAM` | method | the number of the parameters | — | — |
| `NSTATIC` | type | the number of the static members | — | — |
| `NSTATIC_FIELDS` | type | the number of the static attributes | defined by this tool | it completes what the "utility class" criterion needs from the static state |
| `IS_EXPORTED` | type | whether the type is exposed to the other modules (1 or 0) | defined by this tool | the three frontends of the TypeScript family and the frontend of Rust fill it (they read the `export` modifier and the `pub` keyword); it is always 0 in the other languages |
| `IS_INTERFACE` / `IS_ABSTRACT` / `IS_ENUM` / `IS_STRUCT` | type | the marker of the kind of the type | — | Python decides that a class is abstract by "it has abstract methods" |
| `CLUMP_PARAMS` | type | the number of the parameter groups that occur together (the same group of parameters appears at the same time in the signature of a member) | Lanza & Marinescu 2006 (Data Clumps) | the ubiquitous types are excluded; the threshold is "≥3 owners"; the details are in §9 |



## 6. The relation family and the cross-procedural family (type scope, unless noted)

| id | Definition | Source | Deviation |
|---|---|---|---|
| `RFC` | the number of the distinct methods the member calls | Chidamber & Kemerer 1994 | — |
| `NOO` | the number of the operations that override an operation of an ancestor | Chidamber & Kemerer 1994 | **matched by the signature (name + number of parameters)**, not by the name any more; the constructors are not counted |
| `NOO_SUPERCLASS` | the number of the operations that override an operation of a **superclass** (an implemented interface does not count) | Chidamber & Kemerer 1994 (it exists for the criterion of the tradition breaker) | it looks only at the supertypes that are not interfaces: an interface carries a contract and not an implementation, so a type that implements an interface inherits no behaviour |
| `NIF` | the number of the **contracts the type fulfils**: the direct supertypes that are abstractions (an interface, an annotation or an abstract type) | the inFusion help documentation v1.8.0 (the number of the implemented interfaces of the criterion of the schizophrenic class) | the reading is defined by this tool: the abstract class counts as a contract in the languages that have no interface (C/C++ and Python), and JavaScript has neither an interface nor an abstract class, so the count is zero there |
| `NOI` | the number of the inherited operations | Chidamber & Kemerer 1994 | the constructors of the ancestors are not counted; the overloads are not folded any more |
| `NNEW` | the number of the new operations | Lanza & Marinescu 2006 | the constructors are not counted (the old implementation took a constructor for a new operation, so TRADITION_BREAKER almost never fired) |
| `INHERITED_USED` | the number of the **inherited attributes** that are used | the Refused Bequest criterion | only data is counted; the operations have an `INHERITED_OPS_USED` of their own |
| `INHERITED_OPS_USED` | the number of the **inherited operations** that are used (overridden or called) | the Refused Bequest criterion | it is kept apart from the attributes, because "having read the state of the parent" and "having used the contract of the parent" are two different questions |
| `INHERITED_FIELDS` | the number of the inheritable attributes | the Refused Bequest criterion | it lets the criterion decide that "the parent class really has state" |
| `INHERITED_MEMBERS` | the number of the **inherited members** of the type: the attributes and the operations of its parent classes | the Refused Bequest criterion of the inFusion help documentation v1.8.0 (the share of the inherited members that are neither used nor overridden) | a contract is not counted: an interface carries a promise and not an implementation, so there is nothing in it to inherit (deviation 17); the reading of "the inherited members" is defined by this tool |
| `INHERITED_REFUSED` | the number of the inherited members that the type **neither uses nor overrides** | the Refused Bequest criterion of the inFusion help documentation v1.8.0 | an inherited attribute is used when a member of the type reads or writes it, an inherited operation is used when the type replaces it or calls it; the criterion reads the share of the two measures, and the reading of "used" is defined by this tool |
| `ATTR` | the number of the distinct attributes accessed (own + foreign) | defined by this tool | — |
| `ACCESSED_TYPES` | the number of the types the accessed attributes belong to (own excluded) | defined by this tool | the inheritance relations are not included |
| `CPFD` | the number of the **unrelated types** the members take data from (in another package and not an ancestor) | the inFusion help documentation v1.8.0 (the CPFD of the God Class criterion) | the reading of "unrelated" and the threshold 3 are both defined by this tool, see the deviation 16 of §10 |
| `DELEGATIONS` | the number of the members that call one single method and touch no data at all | Fowler 1999 (Middle Man) | — |
| `DUP_LINES` | the number of the code lines that fall into a **duplicated block across types** | Lanza & Marinescu 2006 (Duplicated Code) | the criterion is a normalised block of **5 consecutive lines**, not a single line; the single line definition would be dominated by noise lines such as `"}`|
| `DUP_LINES_LOCAL` | the number of the code lines that fall into a **duplicated block inside the same type** | defined by this tool | the copy and paste inside a class and the copy and paste across the classes are reported apart |
| `DUP_LINES_SIBLING` | the number of the code lines that fall into a **duplicated block with a sibling type** (siblings are two types that share a direct supertype) | the sibling duplication of the inFusion help documentation v1.8.0 (Significant Sibling Duplication); **the counting and the reading of "sibling" are defined by this tool** | the three kinds of duplication are reported apart: inside a type, across types and between siblings |
| `DUP_RATIO` | `DUP_LINES` / the NLOC of the type | defined by this tool | the denominator is the number of the code lines, not the number of the deduplicated signatures |
| `CHAIN_LENGTH` | method scope: the length of the longest chain of calls | Lanza & Marinescu 2006 (NSD) | the length of the chain = the number of the calls on the chain, the same definition as the NSD of the paper; the threshold is 5, one notch stricter than the baseline 4 of the paper (see §9) |
| `CLIENT_CLASSES` | the number of the distinct types that call the members of this type | Lanza & Marinescu 2006 (Divergent Change) | it serves as a proxy for "how many kinds of clients there are" |
| `INDIRECT_DEPS` | the number of the types reachable along the dependencies (transitive closure) | defined by this tool | it is a cross-procedural coupling metric; the CBO and the FANOUT are both first order |
| `UNUSED_MEMBERS` | the number of the members that nobody calls, that override no ancestor and that are not accessors | Fowler 1999 (Speculative Generality) | an override and an accessor do not count as "nobody uses it" |
| `RECURSIVE` | method scope: whether it calls itself | defined by this tool | the recursion is the starting point of a cycle in the call graph |
| `AFFECTED_CALLERS` | the number of the members that call the members of this type | defined by this tool | "how many places have to be touched when this changes" |
| `SHARED_ATTRIBUTES` | the number of the attributes read by ≥3 external types | Fowler 1999 (Shotgun Surgery) | a type level criterion; the "change one place and many places move" in the sense of Fowler |



## 7. The package shape family

| id | Definition | Source | Deviation |
|---|---|---|---|
| `CE` | the number of the packages this package depends on | Martin 1994 | the edges come from the four kinds of relation (call / signature / inheritance / data); the old implementation took them from the cross-package calls only |
| `CA` | the number of the packages that depend on this package | Martin 1994 | ditto |
| `IF` | CE / (CA + CE) | Martin 1994 | — |
| `D` | \|A + IF − 1\| | Martin 1994 | the distance from the main sequence |
| `A` | the share of the abstract types in the types of the package | Martin 1994 | — |
| `MAX_DEP_IF` | the largest IF among the packages depended upon (−1 when there is no dependency) | defined by this tool | the −1 keeps "if ≤ threshold" from firing on an isolated package |
| `MIF` | (CE + CA) / (the number of the types + CE + CA) | defined by this tool | **there is no source that can be checked; settled**: a third round of searching (Crossref, Springer Link and arXiv, with a working control query) still found no citable text. Written with the factor of Robert C. Martin (1994), `I = Ce / (Ce + CA)`, the measure of this tool is `1 / (1 + types / (CE + CA))`, so it is the instability written for a package instead of a type. The abbreviation is ambiguous as well: the MOOD metrics of Abreu and colleagues use `MIF` for the Method Inheritance Factor, which is a different measure. It is declared as defined by the tool |
| `NOC` / `NOC_TREE` | the number of the types in the package / the number of the types including the sub-packages | Henry & Kafura 1981 | — |
| `PACKAGE_LOC` / `PACKAGE_CYCLO` | the sum of the lines and of the complexity of the types of the package (the free functions included) | defined by this tool | the attribute declaration lines are not included |
| `PACKAGE_ATTRIBUTES` | the number of the fields of the types of the package (the global variables included) | defined by this tool | the data half of a module: what the package holds |
| `PACKAGE_METHODS` | the number of the methods of the types of the package (the free functions included) | defined by this tool | the behaviour half of a module: what the package does |
| `DUP_LINES_PACKAGE` | the number of the code lines of the package that are copied in **another package** | the external duplication of the inFusion help documentation v1.8.0; **the reading of "external" is defined by this tool** | the block has to be written in two different packages; a copy that stays inside one package is the duplication of the types of that package and is counted there |
| `AVG_NDD` / `AVG_HIT` / `DESCENDANT_RATIO` | see §4 | — | — |



## 8. The system family

| id | Definition | Source | Deviation |
|---|---|---|---|
| `SYS_TYPES` / `SYS_PACKAGES` | the number of the types / the number of the packages | — | — |
| `SYS_METHODS` / `SYS_FREE_FUNCTIONS` / `SYS_GLOBALS` | the number of the behavioural entities / the number of the free functions / the number of the global variables | — | the free functions are listed apart, so that the size of a C/C++ project is not underestimated |
| `SYS_LOC` / `SYS_NLOC` | the number of the physical lines / the number of the code lines | — | the same definition as the method level and the type level NLOC |
| `SYS_COMPLEXITY` / `SYS_AVG_COMPLEXITY` | the total / the average of the cyclomatic complexity | — | — |
| `SYS_CALLS` / `SYS_AVG_FANOUT` | the number of the calls after the deduplication / the number of the called types per behavioural entity | — | the same name as the type level `FANOUT` but a different meaning; tell them apart |
| `SYS_ABSTRACTNESS` | the share of the abstract types | — | — |
| `SYS_DUPLICATION` | the duplicated block code lines / all the code lines | Lanza & Marinescu 2006 | the block definition (5 consecutive lines), not the single line definition; the free functions of the packages are code of the system, so the owner of a free function is its package and a block that is written in two owners (two types, or two packages) is a copy |
| `SYS_TYPE_DEPS` | the number of the edges of the type graph | — | the edges come from the four kinds of relation of the model (inheritance included) |
| `SYS_PACKAGE_DEPS` | the number of the edges of the package graph | — | the edges come from the four kinds of relation |

---



## 9. The code smell criteria at a glance (37 rules + 1 rule at the architecture layer)

All the thresholds live in the YAML; the criteria and the source of the thresholds are listed below.

| Rule | Scope | Criterion | Source of the threshold |
|---|---|---|---|
| GOD_CLASS | TYPE | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu 2006 (VERY_HIGH=47, FEW=5, TCC<1/3) |
| GOD_CLASS_INFUSION | TYPE | `woc > ${WOC_GOD_CLASS} and tcc < ${TIGHT_COHESION} and cpfd >= ${CPFD_MANY}` | the God Class of the inFusion help documentation v1.8.0 (WOC>65, TCC<1/3, CPFD many; the number 3 of the CPFD is defined by this tool) |
| BLOB_CLASS | TYPE | `loc > ${LOC_BLOB_CLASS} and cyclo > 100` | tool strategy |
| DATA_CLASS | TYPE | `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | tool strategy |
| SCHIZOPHRENIC_CLASS | TYPE | `tcc < 0.2 and nif > 1 and client_classes > 2` (JavaScript uses `tcc < 0.2 and client_classes > 2`: the language has no interface and no abstract class, so the number of the contracts of the criterion is zero there) | tool strategy |
| DISTORTED_HIERARCHY | TYPE | `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | tool strategy (the interval of inFusion is 5–7; the width of ten direct subclasses is calibrated by this tool) |
| UNDERUTILIZED_INTERFACE | TYPE | `is_interface == 1 and fanin == 0 and nom >= 1` (JavaScript uses `is_exported == 1 and fanin == 0 and nom >= 1`; C/C++ and Python use `is_abstract == 1`) | tool strategy |
| EXCESSIVE_COUPLING | TYPE | `cbo > 20` | the threshold in common use in Briand 1996 |
| DATA_CLUMPS | TYPE | `clump_params >= 2` | tool strategy (the parameter group definition, see below) |
| REFUSED_BEQUEST | TYPE | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | Lanza & Marinescu 2006 |
| TRADITION_BREAKER | TYPE | `noo_superclass >= 1 and nnew == 0` | Lanza & Marinescu 2006 (only the overrides of the superclasses are counted, see deviation 15) |
| MIDDLE_MAN | TYPE | `nom >= 2 and delegations >= nom - 1` | Fowler 1999 |
| UTILITY_CLASS | TYPE | `nom >= 3 and nstatic == nom and noa == 0` | Fowler 1999 |
| DUPLICATED_CODE | TYPE | `dup_lines >= 10` | Lanza & Marinescu 2006 (block length ≥5 lines; this implementation raises "how many lines are duplicated in one place" to 10 lines to suppress the noise) |
| SIGNIFICANT_SIBLING_DUPLICATION | TYPE | `dup_lines_sibling >= 10` | the sibling duplication of the inFusion help documentation v1.8.0 (block length ≥5 lines; the threshold is the one of `DUPLICATED_CODE`) |
| SIGNIFICANT_INTERNAL_DUPLICATION | TYPE | `dup_lines_local >= 10` | the internal duplication of the inFusion help documentation v1.8.0 (the code that is written twice inside one type); the same definition as `DUPLICATED_CODE` (block length ≥5 lines; the threshold is 10 lines) |
| DIVERGENT_CHANGE | TYPE | `nom >= 8 and client_classes >= 5` | Lanza & Marinescu 2006 |
| SPECULATIVE_GENERALITY | TYPE | `nom >= 8 and unused_members >= 5` | Fowler 1999 |
| SHOTGUN_SURGERY | TYPE | `shared_attributes >= 2 and noa >= 3` | Fowler 1999 |
| EXPOSED_STATE | TYPE | `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` (Kotlin counts the members that are not accessors: `nom_nonacc <= 2`; the number of the public attributes follows the language: Java, C/C++ and Rust 3, Kotlin and Go 5, Python 6, JavaScript 7, TypeScript 9, ArkTS 10) | the exposed state of the Data Class family of the inFusion help documentation v1.8.0; the threshold is calibrated by this tool on nine real projects - the smallest number of public attributes at which the criterion reports at most two percent of the types of the project (section 12.7) |
| UNNECESSARY_COUPLING | TYPE | `unused_imports >= 1` | the inFusion help documentation v1.8.0, Unnecessary Coupling (a structural decision, no threshold) |
| GLOBAL_DATA_ACCESS | TYPE | `cross_package_global_accesses >= 1` | the inFusion help documentation v1.8.0, the family GAGD (a structural decision, no threshold) |
| FEATURE_ENVY | METHOD | `fdp <= ${FEW} and atfd > ${FEW} and laa < ${TIGHT_COHESION}` | Lanza & Marinescu 2006 (FEW=5) |
| INTENSIVE_COUPLING | METHOD | `external_calls > 10 and external_types <= 3` | the criterion of the inFusion help documentation v1.8.0: the method calls a large number of external methods and those calls concentrate in a few types; inFusion gives no number, so the two numbers are calibrated by this tool |
| LONG_METHOD | METHOD | `loc > 80` | tool strategy |
| BLOB_OPERATION | METHOD | `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | the high band of the cyclomatic complexity of Lanza & Marinescu 2006 (CYCLOMATIC_HIGH=10); the length is calibrated by this tool (half of the 80 lines at which a method of this language counts as long) |
| COMPLEX_METHOD | METHOD | `cyclo > 20` | tool strategy |
| LONG_PARAMETER_LIST | METHOD | `nparam > 5` | tool strategy |
| MESSAGE_CHAINS | METHOD | `chain_length >= 5` | Lanza & Marinescu 2006 has an NSD ≥ 4; the length of the chain has the same definition as the NSD, this implementation takes 5 (one notch stricter) |
| DEEP_NESTING | METHOD | `max_nesting >= 4` | tool strategy |
| SAP_BREAKER | PACKAGE | `ce + ca > 0 and abs(a + if - 1) > 0.3` | the deviation from the main sequence of Martin 1994 |
| UNSTABLE_DEPENDENCIES | PACKAGE | `ce + ca > 0 and if <= max_dep_if` | Martin 1994 |
| SIGNIFICANT_EXTERNAL_DUPLICATION | PACKAGE | `dup_lines_package >= 10` | the external duplication of the inFusion help documentation v1.8.0 (the code that two packages write twice); the same definition as `DUPLICATED_CODE` (block length >=5 lines; the threshold is 10 lines); the reading of "external" (the block is written in two packages) is defined by this tool |
| GOD_MODULE | PACKAGE | `package_cyclo >= 470` | the anchor is the threshold of the god class of the academic baseline (VERY_HIGH=47): a module that carries the behaviour of ten god classes; the reading of the module is the package of the model, and it is defined by this tool |
| BLOB_MODULE | PACKAGE | `package_loc > ${LOC_BLOB_CLASS} and package_cyclo > 100` | the blob class of the inFusion help documentation v1.8.0, read at the granularity of the module (LOC_BLOB_CLASS=1000) |
| DATA_MODULE | PACKAGE | `package_attributes >= 3 and package_methods == 0` | the data module of the inFusion help documentation v1.8.0, read at the granularity of the module; the threshold of the attributes is the one of the data class of PMD (three) |
| SCHIZOPHRENIC_MODULE | PACKAGE | `ca >= 5 and ce >= 5` | the schizophrenic module of the inFusion help documentation v1.8.0 (a module that many other modules use and that depends on many other modules as well), read at the granularity of the package; calibrated by this tool: the criterion of inFusion (many modules on both sides) reads the module and the model holds no module, so the number of the modules that use the package is the number of the packages that depend on it and the number of the modules it uses is the number of the packages it depends on; five packages on both sides is the smallest number that does not fire on every leaf of a directory shaped project (section 12.8) |
| CYCLIC_DEPENDENCIES | architecture layer | the cycles in the package graph | the architecture configuration `architecture.yml` (minimum cycle length 2) |

### The criterion of the data clump (DATA_CLUMPS)

The old implementation, "the number of the parameters that belong to the global clump set", almost always fired: a type such as `String`, which is everywhere, entered the set as well.
Now:

1. the ubiquitous types are excluded (the strings, the primitive types and their boxes, the common collections, the common exceptions);
2. the threshold goes from "≥2 owners" to "≥3 owners";
3. the metric becomes **the number of the parameter groups that occur together**: a type takes part in a clump only if it carries **at the same time** a whole group of parameters in the signature of some member.

---



## 10. The declaration of the deviations from the literature

These are **deliberate** deviations; they are written here so that they can be audited:

| # | Deviation | Reason |
|---|---|---|
| 1 | `LCOM` = 1 − LCC, not the LCOM of Hitz-Montazeri and not the LCOM\* of Briand | the historical name is already public; `LCOM_H` carries the definition of the paper |
| 2 | `WOC` equals WMC only, the DIT is not added | the God Class criterion of Lanza uses WMC + DIT; the criterion of this implementation uses WMC |
| 3 | `MIF` has no source that can be checked | it is declared as defined by the tool. **Settled this round**: a third round of searching (Crossref, Springer Link and arXiv, each with a control query that returned results, so the negative is meaningful) still found no citable text; the relation to the instability of Martin 1994 is `1 / (1 + types / (CE + CA))`, and the Method Inheritance Factor of MOOD carries the same abbreviation for a different measure. The item is no longer "waiting to be looked for" but **settled**: there is no source that can be checked, the measure is declared as defined by the tool, and the clash of the abbreviation stands written in this table |
| 4 | the weights of `ATFD_W` (2 for a direct access / 1 for an accessor) have no source that can be checked | they are declared as defined by this tool. **Settled this round**: the attribution used before (Berg & Zazworka 2012, HITZ/METRIC) is in neither of the two bibliographic indexes that could be reached (Crossref and Springer Link, with a working control query), the initial of the author does not match the record that can be found (it is N. Zazworka), and the two documents of this repository described that one source in two different ways ("HITZ/METRIC" and "HIT-MEP metric"), so the attribution is withdrawn; the weights are a **convention of this tool**: 2 for a direct access, 1 for an accessor |
| 5 | the threshold of `CHAIN_LENGTH` is one notch stricter than the baseline of the paper | the length of the chain counts "the number of the calls on the chain" and has the same definition as the NSD of the paper; the threshold is 5 rather than 4, to suppress the noise of the short chains |
| 6 | the thresholds of `COMPLEX_METHOD` / `LONG_METHOD` are stricter or looser than the ones of the paper | tool strategy; the values follow the experience of the projects |
| 7 | `SYS_AVG_FANOUT` (per behavioural entity) and the type level `FANOUT` (per type) have the same name but a different meaning | the historical name; renaming it would break the contract of the existing reports |
| 8 | `PACKAGE_LOC` / `PACKAGE_CYCLO` do not contain the attribute declaration lines | the definition is aligned with the member level LOC |
| 9 | `DUP_LINES` distinguishes the cross-type block from the same-type block | Lanza speaks of the cross-type case only; the copy and paste inside a class has an id of its own |
| 10 | the enum constants count as attributes; the module functions of Python do not count as part of a type | a language difference; it is written in the rule file of each language |
| 11 | the components of a Java record count as attributes and the accessors generated by the compiler count as methods | they cannot be seen in the sources, but they do exist; without modelling them a record has no state, and the code that reads a record would not count as an access to foreign data |
| 12 | the types of TypeScript come from the type checker of the compiler, but **what cannot be inferred is skipped, not guessed**; the types of the external libraries and the keyword types do not count as references | better to count too few references than to mistake an external type for a type of the project — otherwise the "model completeness" would be distorted. **Measured**: a type of the project that is used **without an import** is still found — the type checker gives the **declaration** of the symbol (which type in which file), and the model links it by that declaration instead of guessing it by the name; two files that are scripts (no import and no export at the top level) share the global scope, and a type of one may be used by the other. The regression tests are `TypeScriptScriptScopeTest` (3 cases) and `ArkTSScriptScopeTest` (1 case). The price falls on **JavaScript**, which has no annotation to read and whose types rely on inference |
| 13 | the criterion of `TRADITION_BREAKER` in Go is `is_interface == 1 and noi >= 1 and nnew == 0`, while in the other seven languages it is `noo_superclass >= 1 and nnew == 0` | Go has no method overriding, the embedding of an interface is its only form of inheritance, and "embedding the interface of somebody else and writing nothing oneself" is the Go version of the "tradition breaker" - so the criterion of Go looks at the interfaces only: a concrete type that implements an interface and has no method of its own is not a tradition breaker, it is the most ordinary way of writing Go. The price: a flaw of the same name is not the same thing in Go and in the other languages, so the sets of the hits cannot be compared directly across languages |
| 14 | the whole `REFUSED_BEQUEST` rule does not apply in Go and in Rust and has been removed from their rule sets (Go has 35 rules and Rust 36 instead of 37) | an embedded interface carries no state and a trait is a promise and not an ancestor, so there is no state of a parent class to "refuse". Rather than keeping a rule that never fires, it is better to state the reason and to remove it |
| 15 | the `TRADITION_BREAKER` of the other seven languages counts only the overrides of a **superclass** (`noo_superclass`) and not the ones of an interface | the criterion of the literature is "inherits from **a class**, only overrides the methods of the parent and adds nothing of its own". A type that implements an interface does replace the methods of that interface, but an interface carries a contract and not an implementation, so it inherits no behaviour at all. The price: `NOO` still counts the methods of an interface as overridden operations, as the literature does, so `NOO` and `NOO_SUPERCLASS` differ on a type that implements an interface |
| 16 | the reading of "unrelated" of `CPFD` is "in another package and not an ancestor", and its threshold is 3 | the inFusion help documentation v1.8.0 says only "CPFD many" and "takes data from several **unrelated** classes"; it gives neither a definition nor a number. This tool reads "unrelated" as "from another package and not an ancestor" and takes 3; both are marked as defined by this tool in the rule and in the baseline. The price: CPFD is comparable across the languages (the decision of "the same package" depends on the definition of a package of each frontend), but it is not the same concept as the "unrelated" of the literature |
| 17 | **the inheritance family treats only the hierarchy edge as an inheritance**: the edge between a class and an interface (`implements`) is not an inheritance edge, and the tree of the classes and the tree of the contracts are two trees of their own | the `DIT` and the inheritance tree of the literature count the **implemented interface** as well (the DIT of Chidamber & Kemerer 1994 is the depth to the root of the inheritance tree, so a class that implements an interface has a depth of at least 2). This tool holds that an interface carries a contract and not an implementation, and that a class which implements an interface inherits nothing from it (an interface carries no state to inherit), so that edge is the keeping of a promise and not an inheritance. The price: the `DIT` / `ANCESTORS` / `NDD` / `HIT` of the same code differ from the reading of the literature (they are smaller here); the figures of the literature are still kept in `NOO` / `NOI` / `NNEW`, where what is counted is "which operations were replaced", and the interface really was replaced. The criteria that use these measures (`DISTORTED_HIERARCHY` / `REFUSED_BEQUEST`) are therefore read in the convention of this tool |
| 18 | **the refused bequest is a share of the inherited members, and the threshold of the share is a half** | the inFusion help documentation v1.8.0 gives the criterion of the refused parent bequest as "the share of the inherited members that are neither used nor overridden" and gives no number for it. The reading of "the inherited members" (the attributes and the operations of the parent classes, the contract apart - deviation 17) and the threshold of a half are **defined by this tool**. The price: the criterion fires on a child that refuses a part of what it inherits and not only on a child that uses none of it, so its set of hits is wider than the set of the hits of the reading of Lanza & Marinescu, where the child has to use none of the inherited memberson the standard library of Python 3.15 the criterion fires on 6 354 of the 9 220 types (68.92%) where the old one fired on 1 864 (20.22%): the test suite of the library is two thirds of the corpus, and a test class inherits the API of the class it tests and uses none of it; outside the `test` package the rule fires on 1 662 types (18.03% of all the types), and on the Java sources of this repository on 8 of the 964 types (0.83%). |
| 19 | the two measures `EXTERNAL_CALLS` and `EXTERNAL_TYPES` have no source in the literature | they are defined by this tool. The wording of the inFusion help documentation v1.8.0 ("the method calls a large number of external methods, and those external methods concentrate in a few classes") is the source of the criterion, and inFusion gives no number, so the two numbers (more than ten external calls, at most three types) are calibrated by this tool. The price: the reading of "external" is the reading of this tool - the callee is declared by a type of the project and is not a member of the type of the method itself; a free function is not external, and a call that the frontend could not resolve is not counted at all, so a language whose frontends resolve fewer calls reports fewer external calls |
| 20 | **the reading of "external" of `DUP_LINES_PACKAGE` is "the block is written in two different packages"** | the inFusion help documentation v1.8.0 gives the significant external duplication the scope "package/system" and the content "duplicated fragments across packages/modules", but it gives neither a definition of "external" nor a number. **The reading and the threshold (ten lines) are defined by this tool.** The price: a copy that stays inside one package is not an external duplication - that one is the duplication of the types of that package, and `DUPLICATED_CODE` reports it - so the rule reports the two packages that copy each other and not the copy inside a package. The block has the same definition as `DUPLICATED_CODE` (a normalised run of five lines) |
| 21 | **the threshold of the exposed state follows the language, and the criterion of Kotlin counts the members that are not accessors** | the inFusion help documentation v1.8.0 gives the criterion of the exposed state but no number: a type that hands out every attribute it has instead of keeping it and offering accessors for it. The number of the public attributes is calibrated by this tool on a real project of every language - it is the smallest number at which the criterion reports at most two percent of the types of that project (section 12.7) - and the criterion of Kotlin counts the members that are not accessors, for the compiler writes the accessor of every property. Cost: the same code is not reported in the same way in the languages whose convention of accessors differs (a Java class with twelve public attributes is reported, a Kotlin class with the same twelve properties is not, for its accessors are twelve methods) |
| 22 | the `DATA_MODULE` rule does not apply in Kotlin and the `UNNECESSARY_COUPLING` rule does not apply in Go and in C/C++ (Kotlin has 36 rules and C/C++ 36 instead of 37) | the compiler of Kotlin writes an accessor for every property, so a package that holds three attributes holds three methods as well and the criterion (`package_attributes >= 3 and package_methods == 0`) can never hold - **measured**: the standard library of Kotlin (75 packages) is reported by the criterion 0 times. An unused import is a compile error in Go, and C/C++ has no import at all but a `#include`. A rule that can never fire is not kept |


---



## 11. Known limitations

1. **Only the literal names of the dynamic attributes of Python are visible** — `setattr(obj, "total", 3)` and `getattr(obj, "total")` are in the model now: when the name of the attribute is a literal that the source spells out, it is a fact - an attribute written on the receiver becomes an instance attribute of the class, and a read or a write becomes a data access (a write on another object becomes a data access of that type), and an attribute that is created at run time is not a gap in the model either. **An attribute whose name is not a literal (`setattr(obj, name, v)`) stays invisible**: the source does not say which attribute it is, and a guess would be worse than nothing. **The dictionary style attributes (`obj.__dict__["x"]`) are visible now**: the dictionary is the one of the attributes of the instance, so a literal name points at the attribute of the object - the same thing as `obj.x` (the regression test is `PythonDictStyleAttributeTest`).
2. **The same-named methods of Python are told apart by the number of arguments** — the call site carries the number of arguments, and the member is found by name **and** arity: a call that passes one argument cannot be a call of a method that takes two. An override (a class that overrides a method of its base) is the usual case, and the call lands on the override; when the number of arguments still leaves more than one candidate, the link is not made (better to miss a link than to make a wrong one).
3. **The recognition of the comments follows a style per language** — the C family recognises `//` and `/* */`, Python recognises `#` (`CommentStyle`). A `#` inside a string is taken for the start of a comment; this is a known small deviation.
4. **The scope of the analysis decides what "nobody uses it" means** — `UNUSED_MEMBERS` counts the members that "nobody calls within the scope of this analysis". When only one module is analysed, a public API used across the modules counts as unused.
5. **The denominator of the model completeness differs per frontend** — the C/C++ frontend counts the type references only; the Java frontend also counts the field accesses and the method calls it can resolve;
   the Python frontend counts the type references, the attribute accesses and the calls. The failures of resolution in a method level chain of calls never count in the completeness.
6. **The implicit accessors of a record have no source** — they are generated by the compiler, the model holds them, but they have no source line,
   so they take no part in the duplicated code criterion and they do not appear in the line numbers.
7. **The build artefacts are not analysed by default** — the directories `target/`, `build/`, `node_modules/`, `__pycache__/`, `.git/`
   and the like are skipped: they are copies of the sources. When the generated code is placed outside these directories, exclude it explicitly with `--exclude`.
8. **The TypeScript frontend uses the real types of the compiler** — the types given by `ts.Program` + `TypeChecker`,
   so the inherited fields, the cross-file references and the aliased imports are all counted correctly; the provider of a data access points to
   **the type that declares the attribute**, and the core then decides along the inheritance chain that it is "own data", so an inherited access does not inflate the ATFD.
   What still cannot be inferred (an unannotated `any`, a dynamic subscript, a dynamic member of a union type) is **skipped, not guessed**.
   A type of the project that is used **without an import** is still found: the compiler gives the declaration of the
   symbol and the model links it by that declaration (the regression tests are `TypeScriptScriptScopeTest` and
   `ArkTSScriptScopeTest`) - the price falls on **JavaScript**, which has no annotation to read.
   The types of the external libraries and the keyword types **do not count as references at all**: only "imported by a relative path but absent from the project"
   counts as unresolved, so the model completeness of the sample project is 100% (230 references, 0 unresolved).
9. **The TypeScript frontend requires node on the machine** — the compiler travels with the frontend jar (no npm needed, no network),
   but running the projection script needs node: either on the PATH or pointed at by `ARCHANALYZER_NODE`.
10. **Go has no implementation inheritance** — the only hierarchy of Go is the **embedding of an interface**. The metrics of the inheritance family measure in Go
   the depth and the width of the interface embedding (DIT / NDD / HIT / ANCESTORS),
   and the whole `REFUSED_BEQUEST` rule does not apply; it has been removed from the rule set of Go (the types of Go do not inherit the state of a parent class,
   so there is nothing to "refuse"). **The model holds two things**: the embedding of an interface and the
   **implicit satisfaction of an interface** (the method sets match, so the interface is satisfied) - both are
   recorded as an INHERIT edge. The second one is a structural relation that the compiler does not write down,
   but it is what the source says (that type really has those methods).
   **The metric layer treats only the edges of the same family as an inheritance** (item 31 of this section): a
   struct is **not** a descendant of the interface it satisfies, and that interface is **not** one of its ancestors.
11. **The cross-expression inference of Go is in place** — the chain no longer breaks at a call: the frontend records the result of every function
   and of every method, so `a.M().Field` and `r := f(); r.Field` both reach the fields of the result, and a method that an embedding promotes
   is followed to the type that declares it. The ATFD / FDP of these places are no longer too small.
   Every type that is written in the sources (field, parameter, return value, type assertion, composite literal, `make`/`new`) is parsed.
12. **The UI tree of ArkTS is in the model now** - the builder calls of the declarative DSL of ArkUI (`Column() { Text('x') }`)
   **enter the model as calls of a free function of the package that writes the tree**: the names of the builders are in a list of
   the script, a name that the project declares itself is a name of the project and not a builder, and a builder has no lines of
   its own, for the framework writes it and not the project. **Measured on the sample of the frontend**: the references go from 41
   to 47 (the calls of the members from 2 to 8) and the edges from 39 to 44 (the calls from 2 to 7); the members of the system go
   from 20 to 23, the free functions from 2 to 5 and the complexity from 24 to 27, while the lines, the types, the packages and
   the findings stay the same. **What stays**: the coupling of a type does not count the builders (`CBO`, `FANOUT` and
   `EXTERNAL_CALLS` are unchanged, for a call of a free function is not the operation of a type), and the tree with chained
   attributes (`Column() { ... }.justifyContent(...)`) is not read at all by the compiler that travels with the repository (D218).
   ArkTS accepts the `.ets` and the `.ts` suffix, so a project that mixes the two is read as a whole.
13. **The types of JavaScript rest on inference** — the parameters of the callbacks are `any`,
   they do not count as references; a union type, a generic instance and an index signature have no single symbol and are not parsed as a type of the project.
   **The state that a class puts into itself in its constructor is in the model now**, with the type of the value that is put into it (D95), so a class that declares its state that way holds attributes and the members of it read them.
   What stays: a state that is never assigned a value keeps no type either.
14. **The types of Kotlin come from the analysis API of the compiler** — the types given by `BindingContext` are the most accurate,
   and when they are not available the fallback is the explicit type annotation (declared in the same file → in the same package → explicit import → star import → the only name of that kind in the whole project),
   and when that is not available either, it is skipped, not guessed. The types of the standard library do not count as references.
   All 429 references of the sample are resolved (100%).
   The **default constructor that the compiler generates implicitly is modelled now**: a class that declares no
   constructor at all holds a no-argument constructor member in the model (named `Type(0)`, `isConstructor=true`,
   with no lines and no source line hashes, so the size and the lines of the class do not change).
   The 5 calls to it used to count as gaps, the sample stood at 98.8% and the audit said INCOMPLETE;
   the verdict is COMPLETE now. The Java side still models only the explicitly declared constructors, but the
   symbol solver of Java resolves a constructor call, so the **completeness** of the two languages agrees while
   the **number of members** of the model does not.
15. **Only Java and Kotlin can produce the accessor side weight of `ATFD_W`** — the decision "read through an accessor" is only set by Java (the `getX`/`setX`/`isX` naming)
   and by Kotlin (the attribute access given by the compiler); the TypeScript family only recognises the `getX()`/`setX()` naming,
   and Python / C/C++ / Go are always judged a "direct access". Hence `ATFD_W` is always equal to `2 × ATFD` in the last five languages and is **not comparable across languages**.
   No rule uses `ATFD_W`, so the detection of the flaws is not affected; only this single number of the report is.
16. **The "owner whose type cannot be inferred" of Python does not count as a gap** — in Python, no type written means no type: a parameter without an annotation, an undeclared attribute,
   a chain of calls that cannot be parsed; the frontend **skips** them all and builds neither an edge nor a gap. Otherwise every unannotated parameter would be reported as
   a "missing type" and the model completeness would be driven to 0%.
   **An owner that is known to be a type of the project is a different case**: such an attribute access or call was
   **looked for and not found**, so it is recorded as unresolved, with the file, the line, the name and the reason.
   The reason has to be worded correctly: it may come from a third-party library and it may really be missing,
   so it says "the attribute is not one of the attributes of the project", not "this attribute does not exist":
   the first sentence says what the model does not hold, the second says what the code does not have.
   The price: the completeness of Python is now a **measured ratio** (146 references, 0 unresolved in the sample),
   and not "there is no known gap".
17. **The `UNDERUTILIZED_INTERFACE` of JavaScript has another marker** — JavaScript has no interface syntax, so `is_interface` is structurally always 0 and the criterion falls on the **exported types** there: `is_exported == 1 and fanin == 0 and nom >= 1`, which is "exported and that no module depends on". Whether a type is exported is a fact that the frontend fills (it reads the `export` modifier, and the `export { Name }` and `export default Name` statements at the bottom of a file); the three frontends of the TypeScript family fill it and it is always 0 in the other five languages. **What is not covered yet**: the re-export across files (`export { X } from './other'`) and the barrel file (`export * from './other'`) - those statements point at another file and this tool does not follow them, so whether a type is exported is decided by the file it is **declared in**. **The criterion is bound to the scope of the analysis**: "no module depends on it" means that **nothing inside the analysed scope** depends on it - an exported type that another project uses counts as unused in the analysis of a single project (the same limit as `UNUSED_MEMBERS`, see item 4).
18. **The decision whether a reference is a gap differs per frontend** — the composition of the denominator differs (see §0.5) and **the decision on the numerator differs too**:
   TypeScript / Kotlin use "the set of types the file is expected to hold", Go uses the package qualifier, Java uses the result of the symbol solving,
   C/C++ uses the list of the external types, and Python only records a gap when it can be sure that the owner is a type of the project.
   This has to be remembered whenever the "model completeness" is compared across languages.
   **What was unified this round is the half that could be**: the *wording* of a gap is no longer written by each frontend.
   The reason follows from the *kind* of the reference, and the wording lives in one place in the core (`GapReason`: one
   sentence each for a type, an attribute, a member and a supertype). A frontend reports the kind, the place and the name,
   and the core writes the sentence when the model is read. A missing attribute therefore reads the same in a Java project
   and in a Go one, and the report can compare the same kind of gap across the languages.
   **What still differs per frontend is the decision**: what counts as a gap still depends on what the language can know -
   that is a fact about the languages and not a choice of the tool, and the six criteria above are it. The gaps are
   **counted per kind** (see §0.5), so the comparison is between like and like.
19. **A Java project has to organise its directories by the package name** — the Java frontend finds the parent classes and the references with the symbol solver;
   when the directory structure and the `package` declaration disagree (a flat directory with `package com.example;`, for instance), the solver finds no parent class of the same package.
   **Fixed this round**: after the parse, the frontend puts the **root of every package path** into the solver — as many levels up as the package has parts — and so both shapes of a directory that does not follow its package name work now: the layout of a build with more than one module (`arch-analyzer-*/src/{main,test}/java`) and the one of the test samples (`src/test/resources/<name>/`).
   Measured: the unresolved references of the self analysis of this repository fell from 50 to **1** (29 667 references, a completeness of 100%), and the one that is left is the `Helper` of the sample of the default package: the file declares no package, so the solver has no package to look in.
   **The inheritance edge still has a fallback layer**: when the solver fails, it looks in the model by "qualified name → same package → the only type of that name in the whole project",
   so the inheritance is no longer lost (measured: with a flat directory and `package probe;` the completeness came back from 50% to 100%).
   **The default package is not affected by this**: the solver gives a type of the default package its simple name, while the model names it after the package it is in (`(default).Helper`),
   and the frontend lines the two names up before it looks a type up, so the calls, the accesses and the references of the default package do enter the model (regression test `JavaDefaultPackageTest`).
20. **The types of the standard library of C/C++ do not enter the model** — the types of the standard library (the qualified names that begin with `std::`, including the inline namespace
   `std::__1` of libc++) are skipped at the stage of the cursor collection: no type is registered, no inheritance edge is built, no reference is counted.
   The classes derived from `std::exception`, `std::vector<int>` and `using E = std::exception` (an aliased base class)
   produce **no gap in the model**, and the completeness is still 100%.
   Measured (before the fix): the direct base class and the aliased base class were recorded as gaps (a completeness of 33%–50%), and the standard library package `std` was reported with
   a false positive of SAP Breaker; after the fix the 8 variants are all at 100%, 0 unresolved, and no false positive.
   **The criterion is now "does the declaring file lie inside the project"**: the cursor carries the path of the file it stands in
   (`clang_getPresumedLocation`; `clang_getFileName` faults in the vendored DLL, see the C++ Frontend Implementation Notes, section 3.4),
   and **a type declared in a file outside the project does not enter the model**; the `std::` name rule stays as a companion
   and as the fallback when the path is unknown. The project is the source roots **plus the directory that holds the compile database**.
   Measured (after the fix): a real libstdc++ project (MinGW GCC 15.2.0, `#include <cxxabi.h>`) goes from 4 packages / 33 types
   to 2 packages / 1 type, with the project's own facts (4 members / 11 LOC / QDI 3.00) unchanged;
   a project with a third-party header pulled in with `-I` goes from 2 types / a completeness of 75% to 1 type / **100%** (5 references, 0 unresolved).
   The 32 foreign types that left the model are `__cxxabiv1::*` (21), `__gnu_cxx::recursive_init_error`
   and the C runtime structs `lconv`, `localeinfo_struct`, `threadlocaleinfostruct`, `threadmbcinfostruct`,
   `max_align_t` and `tagLC_ID`.
21. **The `compile_commands.json` of C/C++ now accepts relative paths** — a relative path is resolved against **the directory that holds the database**
   (the same for the `file` and for the `directory`), and the source file argument is recognised even when it is relative and left out of the compiler arguments;
   before, it was resolved against the CWD of the process, it could not be removed, libclang took the source file for an argument and the parsing failed at once (0 types / 0 references).
   The other, older constraint: `-I` **written together with the path** (`-ID:/path`) is supported now, but historically it threw
   an `InvalidPathException` on Windows and crashed the whole analysis — the two forms now give the same result.

22. **The unused imports are only judged in the languages that have import statements** — an unused import in Go is a compile error,
   and C/C++ uses `#include`, not an import, so `UNUSED_IMPORTS` is always 0 in those two languages and the rule never fires there.
   Moreover, **a file that declares no type reports nothing** (a Python module of functions, a plain TypeScript script):
   the imports belong to the type that owns the file, and without a type there is nowhere to put the fact.
   A wildcard import and a static import are never judged (see §0.7).

23. **The accesses to global data are matched by name** — the frontend cannot tell which global variable a
   member reads, so it looks at whether the **text of the file** mentions the name: a mention in a comment
   or in a docstring counts as an access (better one too many than one too few); a **local variable or a
   parameter** of the member that carries the same name hides the global (no access); and two globals of the
   project that share a name cannot be told apart, so neither of them counts.
   **TypeScript and JavaScript are the exception**: they decide with the **symbol resolution** of the
   compiler, which is more precise (a local does not hide it, a comment or a string is not an access, two
   globals of the same name are not confused), so on a project with a shadowing local or with globals of the
   same name the numbers of these two languages differ from the numbers of the other five.
   **Java has no global variables** as well (a field at file scope is not legal Java), so the family GAGD is
   always 0 there and the rule set of Java does not hold `GLOBAL_DATA_ACCESS`.

24. **The audit masks one kind of reference at a time, and a dependency it cannot mask stays unwritten** — the way §13.3 works is
   "take one kind of reference out and see whether the number moves". When two kinds hold up the same number
   (a package whose dependency comes from a call and from a type reference at the same time), taking out either one
   leaves the number where it was, so the measure is written down as resting on no kind of reference at all.
   This is a miss and not a wrong entry: it never counts a kind that is not read, it only leaves a few dependencies unwritten.

25. **The templates of C and C++ enter the model, and their bodies come back with the instantiation** — a
   class template is a type, a function template is a member, a member template belongs to the type that holds it
   and a variadic template is a member as well; an explicitly specialized class template **stands on its own as a
   type** (named by its arguments, such as `Box<bool>`) and does not collapse into the template that it specializes.
   **A template parameter is not a type of the project**: it is a formal parameter of the template, and a
   reference that names it **is not a gap** (every `T` used to be counted as an unresolved type reference,
   which drove the completeness of a project that uses templates to 0%).
   **The body of a template is visible in two places**: when a header is parsed **as a translation
   unit of its own**, the tree of the cursors of libclang holds the statements of the body of a member of a
   pattern right away; when the template is only instantiated implicitly **where it is used**, that parse
   holds the declaration of the member and none of the statements of its body. **The frontend therefore
   parses a file a second time**: the explicit instantiations that the
   project writes itself, together with the arguments that its own code uses, are added at the end of the file,
   the file is parsed again, the bodies come back, the statements, the state reads and the calls inside a
   template enter the model and **the measures inside a template are no longer too small**. The second parse
   **does not lose a body that was already seen**: the parse that holds more cursors is the one that is kept.
   When the added
   instantiations clash with an explicit specialisation of the source, that parse is dropped and the model is
   the one that the first parse gives. **A template is told apart from a class from a struct**: the cursor of a
   template is a class template in both cases, but the kind of the declaration that the template stands for says
   which of the two it is. **The members of an instantiation are not in the model**: libclang hands out the member
   of the pattern, the instantiation itself is a shell, and its code is the code of the pattern, which the model
   holds once.

26. **The constructors that the C and C++ compiler generates are not members of the model** — the default
   constructor, the copy constructor and the move constructor are written by the language in place of the
   programmer, and the model does not hold them. A **call to one of them therefore counts as resolved** as a
   call that reaches a type of the project (the same decision that the symbol solver of the Java side makes for
   a constructor call), but the call **does not point at a member of the model**, so it draws no coupling edge
   on the level of the members. A constructor that is written down is an ordinary member as before.

27. **The result of a call in Python takes the type that the callee declares** — a local variable that carries no
    annotation is typed by the **return type that the callee declares** when its value is a call:
    `product = build_product(1.5)` holds a `Product` when `build_product` says `-> Product`, and `product.price`
    is then a data access of that `Product`, so the coupling of the caller is no longer too small.
    **A name without a receiver reaches the module level**: a method of a class needs its receiver in Python
    (`self.`), so only the functions of the modules are candidates; when two of them carry that name, the name
    does not tell them apart, so nothing is guessed (a link that is missed is better than a link that is wrong)
    and the read that hangs on that result is skipped. A caller that stands
    **before** the callee is no problem either: the frontend **links every signature first and every body
    afterwards**, so all the return types are known before a body is read (regression tests `PythonReturnTypeTest`
    and `PythonAmbiguousReturnTypeTest`).
    **The price is that only a return type that is written down counts** — a method of a third party package
    declares nothing, so the type of its result stays unknown, and the accesses and the calls that hang on it
    are skipped as before (the same discipline as item 16).

28. **The type of a parameter of Python comes from the call sites** — Python writes no type when the source
    does not say one, and a member that takes an order without saying so has no type for it. The callers
    know: the caller hands over an object of a type, and that is what the parameter holds. The frontend
    therefore types a parameter by the arguments the call sites pass for it: the `order` of
    `service.price_of(order)` is an `Order`, so the parameter of `price_of` is an `Order`, and the
    `order.total` of the body is a data access of that `Order` — the coupling of the member is no longer
    too small (regression test `PythonGivenParameterTypeTest`).
    **When the call sites disagree, nothing is guessed**: a parameter that receives two different types is
    left without a type, for nothing says which one of them it holds (a link that is missed is better than
    a link that is wrong). **Only a type of the project counts**: an object of a third party package is not
    a type of the model. The order of the frontend follows: **the signatures first, then the calls, then
    the types of the parameters, and the bodies last** — the types are therefore all known before a body is
    read.
    **The price is that the inference is one level deep**: when the argument that is handed over is itself a
    parameter without a type, that level does not hold; and a keyword argument (`f(order=product)`) does not
    take part (it binds a parameter by its name, and the facts hold the positional arguments only).

29. **The sibling duplication is a rule of its own** — the inFusion help documentation names three kinds of
    duplication: **inside a type**, **across types** and **between siblings**. The third one is the code that
    belongs in the parent and is written below it twice, once in each of the two siblings. The tool therefore
    computes one more measure, `DUP_LINES_SIBLING` (per type): the number of lines that are written twice with
    a **sibling type**. **The reading of "sibling" is defined by this tool**: two types are siblings when they
    **share a direct supertype** — the parent may be a class or an interface (Go has only the embedding of an
    interface as its hierarchy, so the siblings of Go are the types that share an embedded interface); when the
    parent is a class the advice is to pull the code up into it, and when it is an interface the advice is to
    extract a shared helper. **The threshold is the one of `DUPLICATED_CODE`** (10 lines).
    The regression test is `SiblingDuplicationTest`: with the inference reverted 2 of the 4 cases fail.

30. **A type alias of TypeScript and ArkTS is judged by "who gave the type its name"** — when the alias
    **writes the type out** (an object type, a union, a collection, a mapped type), the alias is the name
    of that type: it is registered as a `STRUCT` type of the model, the properties of the shape are its
    attributes and the types it names are its couplings (REFER edges). When the alias **names a type that
    is named elsewhere** (a class, an interface, another alias, a type of the language, a type of a
    library), it is **expanded** into that type, the same way a typedef of C is expanded, and it does not
    make a second type of the same thing — one thing has one name in the model. **The name of an alias is
    the name of a type**: an import of an alias is an import of a type (it is no longer reported as an
    unused import) and a reference to an alias is resolved to the type it stands for. The criterion lives
    in the frontends (`aliasNamesAType` in `ts_model.js` and `arkts_model.js`) and **the contract did not
    change** for it (the alias needed no new fact of the contract): the type of an alias is an ordinary type node whose kind is `STRUCT`.
    The regression tests are `TypeScriptTypeAliasTest` and `ArkTSTypeAliasTest`: 4 cases each, and with
    the criterion broken 3 of the 4 fail and the fourth errors out.

31. **The interface that a class implements is not one of its ancestors** — a class that implements an
    interface **is not one of its ancestors**: the class has to provide the operations of the interface,
    but it **inherits nothing from it** — an interface carries no state to inherit, and the class is not a
    descendant of the interface. The measures of the inheritance family therefore judge by the **hierarchy
    edge**: the edge counts when the two ends belong to the same family (two classes, or two contracts), and
    the edge between a class and an interface is the keeping of a promise. The tree of the classes and the
    tree of the contracts are two trees of their own, and the measures always count the one the type belongs
    to. **The model still keeps the promise** (the interface is a parent type of the class and the `INHERIT`
    edge is there), because that is what the source says; it is the **measure** that decides not to treat it
    as an inheritance. **The coupling is not lost**: the dependence between a class and an interface still
    counts (`CBO` / `FANIN`), and a type that implements an interface still counts as replacing the
    operations of that interface (`NOO` / `NOI` / `NNEW`, see the deviation 15 of section 10), so on one and
    the same type `ANCESTORS` is one smaller while `NOI` still counts the operations of the interface.
    **The reading of Go therefore became more honest** (item 10 of this section): the Go frontend records the
    implicit satisfaction of an interface as an `INHERIT` edge, and after the change a struct is no longer a
    descendant of the interface it satisfies, and that interface is no longer one of its ancestors.
    The regression tests are `HierarchyMetricsTest` (5 cases), `TypeScriptContractsTest` and
    `ArkTSContractsTest` (5 cases each); with the change reverted 4 of the 5 core cases fail, and 3 of the 5
    cases of TypeScript and of ArkTS fail.
32. **Two Python parsing defects that a real project exposed** — what the sample projects cannot
    show, a real project shows at once: the **standard library of Python 3.15** on this machine
    (2678 files / about 1 076 000 lines) made the analysis **fail outright** before the fix.
    **The first one is an endless recursion that ran the stack out**: the resolver follows the calls
    while it looks for the type of a variable (`ownerOfVariable → ownerFromReturnType → findCallee
    → resolveOwnerOf → resolvePath → ownerOfVariable`), and **the call part of that chain had no
    guard at all** - the set of the names on the way only covered the variable part. Two variables
    that call each other (`first = second.build()` and `second = first.make()`) therefore sent the
    resolver in a circle until the stack ran out. The guard now runs through the whole chain: a name
    that comes back stops the walk. **The second one is a path that is nothing but dots**: `...`
    (the Ellipsis of Python) is empty after the split, and the first segment was read out of it. A
    path that does not split says nothing.
    The regression test is `PythonRecursiveTypeTest` (4 cases); with the fix reverted all four
    report an error (StackOverflowError / IndexOutOfBounds).
    **The price**: the type of such a pair of variables is **not known** (it is skipped, never
    guessed), so the reads on them are not counted as data accesses - the same discipline as
    "what cannot be inferred is skipped".
33. **A replaced operation is not an ambiguity** — the resolver that looks for a method collected the
    methods of the class and the methods of its base into one list of candidates and gave up when the
    list held two of the same name and the same arity (the discipline of "a wrong link is worse than
    no link"). But a class that replaces the operation of its base does not make an ambiguity, it makes
    a **replacement**: the call goes to the operation of the class. On a real project that one is worth
    a lot: `close`, `is_closed` and `create_future` are declared by a base and replaced by a class all
    over the standard library, and every one of those calls was dropped and counted as a gap.
    The **class itself comes first** now: when it declares the operation, that is the one; when it does
    not, the base classes are looked at **level by level**, and the first level that declares it is the
    one that counts (a base further up is replaced by that one and is not a second candidate).
    **The attributes that every object has** (`__class__` and the rest) are not gaps either: the
    language writes them, not the project - the same discipline as "what cannot be inferred is
    skipped".
    The regression test is `PythonOverrideTest` (2 cases); with the fix reverted both fail (the call
    lands on an empty set, two gaps are reported).
34. **A builtin container is not the type of its elements** — `list[Item]` names the list of the
    standard library: the element type is what the list **holds**, not what the object **is**. The
    frontend read it as the element, so an attribute that holds a list was typed as a type of the
    project, a call on the container (`items.append(item)`) became a call against the project, and
    `-> list[Item]` became "returns an Item". The builtin containers (`list`, `dict`, `set`,
    `frozenset`, `tuple`, `bytearray`) are read as themselves now - the reading the Java frontend
    has for a `List<Order>` all along.
    **The element type is not lost**: a subscript (`products[0].sku`) still reaches the element and
    is still the data access that the coupling measures are computed from.
    The regression test is `PythonBuiltinTypeTest` (3 cases); with the fix reverted 2 of the 3 fail.
35. **The exceptions of the language are not types of the project** — Python 3.15 keeps its
    exceptions in the interpreter (`Exception` and `ValueError` have no Python source), so
    `class MyError(ValueError)` was reported as a gap when the project had no type of that name -
    and when it had one, that class was taken for the exception.
    The whole exception hierarchy of Python 3.15 is a list of the builtin bases now: it is neither
    counted nor reported. **A name that the module binds itself is still a type of the project**
    (a class of that name, or an import of one).
    The regression test is `PythonBuiltinTypeTest`; with the fix reverted the sample counts three
    inheritance references where it should count one.
36. **A module level alias is the type it stands for** — `Alias = Base` makes `Alias` another
    name of `Base`, and `class ThroughAlias(Alias)` derives from `Base`. The facts of a module
    level assignment carried no value, so the frontend could not resolve it: the base class was
    reported as a gap, the methods of the base class were lost with it, and every call to one of
    them was a gap. The facts of a module level assignment carry what the module assigns to the
    name now, and the frontend follows the alias to the type; **the walk ends when the alias comes
    back to a name it has already been** (two names that stand for each other say nothing).
    The regression test is `PythonTypeAliasTest` (2 cases); with the extractor reverted both fail.
37. **A method that the class hands on is not a missing attribute** — Python does not tell an
    attribute from a method at the place of the access: `self.callback` reads the bound method
    and hands it on, and the source looks the same as the read of an attribute. The frontend
    looked for the name among the attributes, did not find it, and reported a gap - although the
    class holds the name.
    A name that the class, or one of its bases, holds as a member is no longer a gap: the
    reference is counted and resolved, and it is **not an access of data** - a method is not data.
    On a real project that is worth a lot: the attribute gaps of the asyncio subset went from 125
    to 9.
    The regression test is `PythonMemberReferenceTest` (1 case).
38. **A call on an attribute that holds a callable is not a missing method** — Python does not tell a
    method from an attribute that holds one at the place of the call: `self.on_done()` calls what
    the attribute holds, and the source looks the same as the call of a method. The frontend looked
    for the name among the methods only, did not find it, and reported a gap - although the class
    holds the attribute.
    The attributes take part in the lookup now: the reference is counted and resolved, and it is
    **recorded as a data access** - the attribute really is read, and without the record it would
    look unused.
    On a real project that is worth a lot: the call gaps of the asyncio subset went from 22 to 3.
    The regression test is `PythonCallbackNameTest` (1 case).
39. **A member that the class leaves to the derived classes is not a gap** — `self.acquire()` in a
    mixin calls the member of **the class that uses the mixin**, and the `self._selector` that a
    base class reads is held by a derived class: the frontend looked for the name in the class that
    was written only, did not find it, and reported a gap - although the project holds the member in
    the class that derives from it.
    The classes that derive from it are looked at as well now: the reference is counted and
    resolved, but **no edge is drawn** - the frontend cannot say which of them holds the member,
    and a wrong edge is worse than no edge.
    The regression test is `PythonMixinNameTest` (1 case).
40. **The attributes of an exception of the language are not missing attributes** — `self.args`
    comes from `BaseException`: the language writes it and not the project, and the frontend did
    not find it among the attributes, so it reported a gap.
    The frontend knows which classes derive from an exception of the language (the exception system
    is already among the builtin base classes, see item 35), so the attributes of an exception
    (`args`, `with_traceback`, `add_note`) belong to the language.
    The regression test is `PythonExceptionAttributeTest` (1 case).
41. **The members of a class of JavaScript are not at the package level** — JavaScript has no access
    control: what the language knows is where a declaration **stands**, and not **who may read it**.
    A member of a class is read from everywhere, so it is recorded as public; a field behind a hash
    stays private.
    Before the fix the frontend recorded everything of JavaScript at the package level - so `NPA` (the
    number of the public attributes) was **zero on every type of JavaScript**, and the measure of the
    encapsulation read the opposite of the truth.
    The members of a class are recorded as public now, and a declaration at the file scope stays at
    the package level, because the language binds it to that file.
    On a real project: the `NPA` of the 82 types of the `lib/` directory of npm went from 0 to the
    real numbers.
    The regression test is `JavaScriptVisibilityTest` (5 cases): after the rollback 3 of them fail
    (`NPA` expected 3, was 0).
42. **The field of an anonymous class is not a gap** — an anonymous class of Java has no name of its
    own, and the symbol solver cannot give it one either: it reports the **type that stands around
    it** as the type that declares the field. The frontend then looked for the name among the
    attributes of that type, did not find it, and reported a gap - although the name is right there,
    written in the body of the anonymous class the access stands in.
    Measured on a real project (the `java.util` package of the JDK 25, 369 files / about 101 000
    lines of code): all 236 unresolved attribute references were of that kind; there are none of
    them now, the unresolved references went from 729 to 493, and the completeness of the model
    from 99.03% to **99.34%** (the 493 that are left are the types of the standard library that
    the package does not hold).
    The reference is counted and resolved, but **no edge is drawn** - the model holds no owner for
    an anonymous class, and a wrong edge is worse than no edge.
    The regression test is `JavaAnonymousClassTest` (2 cases): with the fix reverted the sample
    reports two unresolved references.
43. **A base class of another module is not a gap of the model** - Python has no resolver that names the
    types of the libraries, so the import statement of the module is the evidence that a name comes from
    another module. The name of a base class may carry the module it comes from (`abc.ABC`), and the import
    of that module says which module it is: a module of the project is a module the model holds, and a base
    class of it that the model does not hold is a gap in it. The type arguments of a generic base class are
    stripped (`Generic[RT, CT]` names the generic type and not the type of its first argument), and a name
    that stands for another name of the module (`Base = MutableMapping`) is followed to the name behind it.
    Measured on a real project (the `site-packages` directory of Python 3.15, 626 modules): the inheritance
    references went from 937 with 108 unresolved to 820 with 17, and the completeness of the model from
    94.98% to **95.29%**.
    The regression test is `PythonBaseClassTest` (4 cases).
44. **A call made on a module of the project is a call of the model** - a call may be made on a
    module: `Image.new(...)` calls the function `new` of the module `Image`, and
    `ImagePalette.ImagePalette(...)` builds the class `ImagePalette` of that module. The frontend
    looked for the member among the types of the project only, so the name of a module was a name
    the model did not hold and the call was counted as a gap - and the name of a module is also the
    name of a class in many a project, so the class was taken for the module and the member was
    looked for in the class, where it is not.
    The import that binds the name of the receiver says which module it is, and the module of a
    package says what the package binds the name to: the module of that name (`from . import
    helpers`) or a name of it (`from .helpers import Tile`). A module may also bind a name to a
    value that holds a callable (`no_deps = partial(...)`), and the call on it is a call of the
    project all the same - the model holds the value, so the name is not missing from it.
    Measured on a real project (the `site-packages` directory of Python 3.15, 626 modules): the
    method calls went from 7 611 with 729 unresolved (90.42%) to 7 874 with 493 (93.74%), and the
    completeness of the model from 95.29% to **96.12%**.
    The regression test is `PythonModuleCallTest` (6 cases).
45. **A call without a receiver that builds a class of the project is a call of the model** - a name
    without a receiver reaches the module level in Python: it is a function of the module, or a
    class of the project that the call builds, as `Order(...)` is. The name of a class is the name
    of its constructor in the language, and the model holds the constructor under the name
    `__init__`, so the name of the class found no member and the call was not counted at all: the
    coupling of the caller said nothing about the class it builds.
    The class is the one the module declares or the one it imports, and a name that a member of the
    project carries is not the name of a class - the call was looked for among the members first.
    Measured on the same project: the method calls went from 7 874 to **9 635**, the calls of the
    model from 5 978 to **6 723** and the references to the types from 3 942 to **4 995**, and the
    completeness of the model from 96.12% to **96.33%**.
    The regression test is `PythonModuleCallTest` (6 cases).
46. **A member that a class inherits from a base class the model does not hold is not a gap of the
    model** - a class of the project may derive from a class of the standard library or of a package
    outside the project (`class Bag(dict)`), and the model holds the project and not the library: the
    members of that base class are not part of it. The frontend looked for the member among the
    members of the class alone, so `bag.get("a")` - the method `get` of the dictionary - was a name
    the model does not hold, and the call was counted as a gap. The model does not miss that member:
    it never held the base class.
    The frontend marks the classes whose ancestor the model does not hold - a base class of the
    standard library or of a package outside the project, and the classes that derive from them,
    directly or through another class. A member that such a class does not declare is not counted at
    all: the frontend cannot say whether the base class holds it, so it draws no edge, and it does
    not count the reference as resolved either. A class the model holds whole is not touched by this.
    Measured on the same project: the method calls went from 9 635 with 493 unresolved (94.88%) to
    **9 489 with 347** (96.34%), the attribute accesses from 15 787 with 662 unresolved (95.81%) to
    **15 543 with 418** (97.31%), the references of the model from 31 945 to **31 555** with the
    resolved ones unchanged at 30 773, and the completeness of the model from 96.33% to **97.52%**.
    The regression test is `PythonUnheldAncestorTest` (4 cases).
47. **A class whose base class the model does not hold has an ancestor the model does not hold** - the
    base class of a class may name a class that no model can hold, and the class of a compiled extension is
    the commonest case: `from lxml import etree` binds the name of a module that has no file of its own,
    and `class BaseOxmlElement(etree.ElementBase)` derives from a class that no model holds. The frontend
    reported the base class as a gap of the model, and that was right - the model does not hold that
    class. But the members the class inherits were reported as gaps as well, and that was wrong: the
    model does not hold the base class, so it cannot miss the members of it.
    Every class whose base class the model does not hold has an ancestor the model does not hold now -
    the base class of the standard library, of a package outside the project, and the class of a compiled
    extension alike. The members such a class inherits are not counted at all: the frontend cannot say
    whether the base class holds them, so it draws no edge, and it does not count the reference as
    resolved either. **The base class itself is still a gap**: the model does not hold it, and the sample
    says where the name stands.
    Measured on the same project: the method calls went from 9 489 with 347 unresolved (96.34%) to
    **9 370 with 228** (97.57%), the attribute accesses from 15 543 with 418 unresolved (97.31%) to
    **15 489 with 364** (97.65%), the references of the model from 31 555 to **31 382** with the resolved
    ones unchanged at 30 773, and the completeness of the model from 97.52% to **98.06%**.
    The regression test is `PythonUnheldBaseTest` (4 cases).
48. **The type an annotation names is not the type of the project that carries the same name** - a
    module binds a name by an import, and the import says which module the name comes from:
    `from typing import Any` binds the name of a type of the standard library. The frontend looked
    for the name among the types of the project, so a project that has a type of the same name -
    the module `typing_extensions` of the standard library has one - was taken for the type the
    annotation names. The reads and the calls on that parameter were then counted against that
    class, and the class holds no such members, so the model was made to have gaps it does not have.
    The frontend reads the import of the annotation now: when the name of the annotation is bound by
    an import of a module that is outside the project, it names no type of the project, and the type
    of the parameter is **not known**. The reads and the calls that hang on it are not counted, the
    way the ones whose owner is unknown are not counted. A name that is not the name of a type - the
    ellipsis `...` - says nothing about a type, and the frontend leaves it alone.
    Measured on the same project: the method calls went from 9 370 with 228 unresolved (97.57%) to
    **9 318 with 178** (98.09%), the attribute accesses from 15 489 with 364 unresolved (97.65%) to
    **15 391 with 327** (97.88%), the references of the model from 31 382 to **31 232**, and the
    completeness of the model from 98.06% to **98.33%**. The resolved ones are 63 fewer as well: those
    reads were counted against the type of the same name, and the receiver is not that type.
    The regression test is `PythonForeignAnnotationTest` (2 cases).
49. **A call of `__new__` builds an object of the class** - Python has two constructors: `__new__` builds
    the object and `__init__` initializes it. The model holds the constructor of a class under the name
    `__init__`, and the frontend looked for the member `__new__` among the members of the class: it is
    not there, so `cls.__new__(cls)` was counted as a gap. The model does not miss that call: the class
    is in the model, and the call builds an object of it.
    A call of `__new__` is a call that builds an object of the class now: the reference is counted and
    resolved, the edge reaches the constructor that the model holds, and the class is one of the types
    the caller depends on.
    Measured on the same project: the method calls went from 9 318 with 178 unresolved (98.09%) to
    **9 318 with 166** (98.22%) - the calls are the same number, and 12 of them are resolved now - the
    calls of the model went from 6 720 to **6 731**, the references to the types from 4 995 to **5 007**,
    and the completeness of the model from 98.33% to **98.37%**.
    The regression test is `PythonConstructorCallTest` (2 cases).
50. **A relative import in the root package names a module of it** - the path of a package is the path
    of the directory it lives in, and the root package is the root of the analysis: its path is empty.
    The frontend climbed one package for every dot of the import, and the root package has no package
    above it, so the path came out as nothing and the import named no module. The calls on the modules
    of the project were then neither calls of the model nor gaps of it: they were gone from the model.
    The root package is a package like any other now: a relative import in it names a module of it, the
    import binds the name, and the calls on that module are the calls of the model.
    Measured on the `PIL` package of Python 3.15, analysed as the root of the analysis (115 files): the
    method calls that were not resolved went from 268 to **35**, and the gaps of the model from 391 to
    **158**.
    The regression test is `PythonRootImportTest` (1 case).
51. **The qualified name of a function of a module carries the module it lives in** - the package is the
    directory the modules live in, and two modules of it may declare a function of the same name with
    the same number of parameters: thirty of the modules of `PIL` declare a function `_save`. The
    qualified name of such a function was its bare name, so the model held one of the two and not the
    other: the one that was registered first, and the other was gone from the model. Its body was never
    read either, so the calls and the accesses of that body were not in the model.
    The qualified name of a function of a module carries the path of the module now
    (`PIL.ImageFile::_save(4)`), the model holds every one of them, and a call without a receiver
    reaches the function of the module of the caller: the module level of Python comes first.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the free functions of the
    model went from 1 737 to **1 875**, the method calls from 9 318 to **9 537**, the attribute accesses
    from 15 391 to **15 682** and the references to the types from 3 389 to **3 455**.
    The regression test is `PythonModuleMemberTest` (6 cases).
52. **The qualified name of a global variable carries the module it lives in** - the global variables of
    the modules are the fields of their package, and the qualified name of one of them was the name of
    the package and the name of the variable. Two modules of the same package that declare a variable of
    the same name shared one name, so the model held one of them, and the name of a variable of a module
    collided with the name of a class of the same package as well.
    The qualified name of a global variable carries the path of the module now
    (`typing_extensions::Protocol`), the model holds every one of them, and a body reads the global
    variable of its own module.
    Measured on the same project: the global variables of the model went from 1 894 to **2 228**, and the
    reads of a global from 2 314 to **2 576** with this change alone - the ones that were not counted at
    all, because the name of the variable stood in two modules, are counted now. The two changes
    together took the completeness of the model from 98.37% to **98.43%**.
    The regression test is `PythonModuleMemberTest` (6 cases).
53. **A read of a member of a module reaches the member the module holds** - the receiver of the read
    named a module of the project: `helper.LIMIT` reads a global variable of the module `helper`, and
    `helper.Widget` reads a class of it. The read was looked up among the attributes of a type, and the
    frontend knew no type of the receiver, so the read was counted as a gap in the model - or was not
    counted at all. A module that carries the name of a class made it worse: `PIL/ImageFile.py` declares
    the class `ImageFile`, so `ImageFile.LOAD_TRUNCATED_IMAGES` was read as an attribute of that class,
    and the class declares no such attribute.
    A read of a global variable of a module is a read of global data, and a read of a class of it is a
    reference to that type now. The module wins over the class of the same name, because the import
    binds the name to the module.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the model
    went from 98.43% to **98.74%** and the gaps from 505 to **408**; the reads of a global went from
    2 700 to **2 793**, the references to the types from 3 455 to **3 594**, the accesses to the global
    data from 2 700 to **2 793** and the edges of the model that point at a type from 5 106 to **5 157**.
    The regression test is `PythonModuleAttributeTest` (4 cases).
54. **A read of a name that the module level binds by an import is not a gap** - the module level of
    Python binds a name by an assignment and by an import. The model holds the assignments - the global
    variables of the package - and the classes of the module, but not the bindings that the imports make:
    `from . import _imaging as core` binds the name `core`, and what it binds may be a module, a class, a
    name of the standard library or a compiled extension. The read of such a name was counted as a gap in
    the model, and the model does not miss it: it holds no member of the module under that name, because
    there is none.
    Such a read is not counted now, the way the frontend does not count a member that a class inherits from
    a base class the model does not hold. A name that the module binds by nothing is still a gap, for the
    model does not hold it.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the model
    went from 98.74% to **98.84%** and the gaps from 408 to **376**; the attribute reads went from
    15 585 to **15 553** and the ones that were not resolved from 244 to **212**. Every one of the 32 reads
    that are gone read the name `core` that the module `PIL/Image.py` binds by the import
    `from . import _imaging as core`.
    The regression test is `PythonModuleImportTest` (4 cases).
55. **A name that several classes of the project share is resolved by the module that writes it** -
    two modules may declare classes of the same name, as `pip` declares `Requirement` in three of its
    modules. The name alone does not tell them apart, and the frontend took the first class it found: the
    annotations of `pip/_internal/req/constructors.py` pointed at
    `pip._internal.resolution.resolvelib.Requirement`, and the reads of the object that `Requirement(...)`
    builds - `req.url`, `req.marker`, `req.extras` - were looked up among the attributes of that class,
    which holds none of them. The base classes were no better: the classes of `docx/oxml/text/` inherited
    from `docx.opc.BaseOxmlElement` instead of the `docx.oxml.BaseOxmlElement` they are written with.
    The module that writes the name says which class the name means now: the class the module declares
    itself, or the class an import binds the name to. A qualified name says it too - `Image.Image` is the
    class `Image` of the module `Image`. A name that says nothing about a class points at no class at
    all: the frontend draws no edge and counts no reference, for a wrong edge is worse than no edge.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the model
    went from 98.84% to **98.95%** and the gaps from 376 to **341**; the edges of the model went from
    24 457 to **24 533**, 153 of them new and they reach the class the import names, and 77 gone and they
    reached a class of another module. The 41 reads and calls that are no longer gaps are the ones that
    reached the class the import names.
    The regression test is `PythonDuplicateNameTest` (4 cases).
56. **A read of an attribute that a class answers at run time is a data access of that class** -
    a class that defines `__getattr__` answers every name that is asked of it: the attributes it holds at
    run time are not written down in the source, and the model holds none of them. The frontend looked for
    the name among the attributes of the class, found none, and counted the read as a gap in the model -
    and the model does not miss it: the class holds the attribute, the source does not say which one. The
    read is a data access of the class now, the way the read of an attribute that is written by its name
    is: the model holds no field for it, its absence is not a gap in the model, and the dependency on the
    type that holds the data is real all the same.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the model
    went from 98.95% to **99.00%** and the gaps from 341 to **324**; the attribute reads went from
    15 551 to **15 561** and the ones that were not resolved from 172 to **155**. Every one of the 17
    reads that are gone read a name of the Cython module: the compiled source of `lxml` names the types of
    that module in its annotations - `i: cython.Py_ssize_t` - and the module binds the name `cython` to
    the stand-in it writes when the module is not there, a class that answers every name.
    The regression test is `PythonDynamicAttributeClassTest` (3 cases).
57. **An annotation that names a type of another module names no type of the project** -
    a module binds a name by an import, and the import says which module the name comes from:
    `from typing import Any` binds the name of a type of the standard library, and the model does not
    hold it. A project that has a type of the same name - the module `typing_extensions` has one -
    must not be taken for the type the annotation names. The type of an attribute, of a global
    variable and of a signature is the type the annotation names, or none. A module of the project
    may be imported under the name it is installed under - `from pip._internal.req import Order`
    names the module `_internal.req` of the project when the project is the package `pip` - and such
    a module is a module of the project, not one outside it.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the
    model went from 99.00% to **99.15%** and the gaps from 324 to **272**; the references of the
    model went from 32 340 to **31 839**, the references to the types from 3 589 to **3 145**, the
    attribute accesses from 15 561 to **15 532** with the ones that were not resolved from 155 to
    **131**, and the method calls from 9 579 to **9 551** with the ones that were not resolved from
    152 to **124**. The edges of the model went from 24 533 to **24 173**: the 360 edges that
    reached the class of the project that carries the name of a type of the standard library are
    gone, and no edge is new.
    The regression test is `PythonForeignAnnotationTypeTest` (5 cases).
58. **Two classes of the same name in one package are two classes** -
    a package of Python is a directory, and two modules of it may declare classes of the same name:
    the name of the package does not tell them apart, the name of the module does. A class whose name
    more than one class of its package carries is named by the module it is declared in -
    "PIL.BlpImagePlugin.Format" and "PIL.FtexImagePlugin.Format" - and the classes that are alone in
    their package keep the name they had.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the project declares 1 489
    classes and 10 of them are not alone in their package, so the model held 1 479 classes and the
    measures of the one were the sum of the two - "PIL.Format" held the three attributes of the two and
    "rich.Stack" the two members of the stack of the frames and the eight attributes of the stack of
    the traceback. The model holds 1 489 classes now, the edges reach the class the code means, and the
    gaps went from 272 to 273: the one that is new is an honest one, for the model knows now that the
    element of the list is a class of the traceback and that class holds no member `append`.
    The regression test is `PythonCollidingClassTest` (4 cases).
59. **A container that typing names is a container, and not the type of what it holds** -
    Python writes a container in two ways: `list[Order]` names the list of the language, and
    `List[Order]` names the same list through the module `typing`. The frontend knew the first way and
    not the second: it took what stood in the bracket for the type of the annotation, so the variable
    that holds the list was taken for the object of an order, and the members of the container were
    looked up in that object.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): 16 reads and calls were
    such gaps - 12 calls and 4 reads - and every one of them in the package `pip` that vendors
    `rich`, the `append` of the table of `rich/table.py` among them. The completeness of the model
    went from 99.14% to 99.19% and the gaps fell from 273 to 257, and the 48 edges that reached a class
    the annotation named only as the element of a container are gone.
    The name of `typing` is the name of a container only when it comes from `typing`: a project that
    declares a class of the name `List` and does not import it from `typing` says something else.
    The regression test is `PythonTypingContainerTest` (3 cases).
60. **A read of a member of an ancestor through super is a read of that member** -
    `super().label` reads a member of an ancestor, and the source does not name the
    ancestor: the name is looked up among the members of the ancestors. A property is a
    member of the class and not an attribute of it, and the frontend looked the name up
    among the attributes alone, so every such read was a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the corpus holds
    32 reads of an ancestor through `super`, and all 32 were gaps - the `user_data_dir` of
    the base class of `platformdirs` among them. The completeness of the model went from
    99.19% to 99.29% and the gaps fell from 257 to 225, and no edge of the model moved: a
    member is not data, so the read of a property is not an access of data.
    The regression test is `PythonSuperAccessTest` (3 cases).
61. **An alias of a module is the alias of the module that writes it** -
    `CT = TypeVar('CT')` binds the name `CT` of the module that writes it, and the
    frontend kept the aliases of the project in one table and took the first one of
    that name: the alias of a module of one package was taken for the alias of a
    module of another. The module an import binds the name to, or the module that
    writes the name itself, says which alias it is; a name that no module of the
    project binds to an alias points at no alias at all.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.29% to 99.38% and the gaps fell from 225
    to 198, and the 5 gaps that are new are the ones of the next item.
    The regression test is `PythonAliasScopeTest` (2 cases).
62. **A generic of the project names the class of the project** -
    `ResolutionImpossible[Requirement, Candidate]` names the class
    `ResolutionImpossible` and not the type of its first argument, and the frontend
    took what stood in the bracket for the type of the annotation: the object the
    variable holds was an object of a type variable, and the members of the class
    were looked for in it. The name in front of the bracket is the class, when the
    module declares a class of that name, or when an import binds the name to a
    class of a module of the project. The names of `typing` keep saying what they
    say: `Optional[Order]` names the order and `List[Order]` names the list.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.38% to 99.41% and the gaps fell from 198
    to 186, and the edges that are new reach the class the code means.
    The regression test is `PythonGenericClassTest` (3 cases).
63. **A name that an import binds to a module outside the project names no class of
    the project** -
    `from io import BytesIO` binds the name to a class of the standard library, and
    `RT = TypeVar("RT")` binds it to a type variable. The frontend took the only class
    of the project that carried the same simple name, and the object was then an
    object of that class: the members of the class of the standard library were looked
    for in the class of the project, and their absence was counted as a gap in the
    model. The name stands for what the import binds it to, and the class of the
    project that carries the same simple name is a different class.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.41% to 99.47% and the gaps fell from 186 to
    168, and the 213 edges that are gone reached the wrong classes.
    The regression test is `PythonForeignNameTest` (4 cases).
64. **A qualified name names a class of the project only when it names a module of the
    project** -
    `httplib.HTTPSConnection` says which module the class comes from, and the import that
    binds the name says which module that is. The name of a module is not a module:
    `from .compat import httplib` binds the name "httplib", and the module that holds the
    name says what the name stands for - the module `http.client` of the standard library,
    in this case. The frontend took the path of the name for the path of a module and found
    the class of the project that carries the same simple name under it: the class of
    `distlib` was made to derive from itself, and the members it inherits from the class of
    the standard library were counted as gaps in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.47% to 99.50% and the gaps fell from 168 to 156,
    with no new gap and no edge gone.
    The regression test is `PythonQualifierNameTest` (4 cases).
65. **A member that a mixin reads may be the member of an ancestor of a class that
    derives from it** -
    A mixin names no base class at all: `class HtmlMixin` stands on its own, and the
    classes that use it name a base class as well: `class HtmlElement(HtmlMixin,
    etree.ElementBase)`. The members the mixin reads on the receiver are the ones of
    that base class, and the frontend looked for them among the members of the mixin
    alone, found none, and counted the access as a gap in the model. The model holds the
    project and not the compiled extension, so it misses neither the base class nor the
    member.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.50% to 99.58% and the gaps fell from 156 to
    131, with no new gap and no edge gone.
    The regression test is `PythonMixinAncestorTest` (5 cases).
66. **A relative import names a module of the project only when the project holds it** -
    A relative import names a module of the package the file lives in, and the package is a part of the
    project - but the package may hold a module that is no source: a compiled extension of it. "from
    ._imagingft import Font" names the class of the extension "PIL._imagingft", and the frontend took the
    name for the class of the project that carries the same simple name: the class "Font" of
    "PIL/ImageDraw2.py". The attribute that the annotation declares was given that type, and the members
    read on it were counted as gaps in the model - and the model holds no member of the extension.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the model
    went from 99.58% to 99.62% and the gaps fell from 131 to 120, with no new gap and the one wrong edge
    gone.
    The regression test is `PythonRelativeImportTest` (4 cases).
67. **A variable that holds the result of a chain of calls holds what the last call returns** -
    "get_default_environment().get_distribution(name)" holds what "get_distribution" returns, and
    not what "get_default_environment" returns. The frontend took the name in front of the first
    parenthesis and asked what it returns, so the variable was given the type of the receiver of
    the last call, and the members read on it were counted as gaps in the model - and the model
    holds the type the last call returns.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of the
    model went from 99.62% to 99.64% and the gaps fell from 120 to 112, with no new gap and no edge
    gone.
    The regression test is `PythonCallChainTypeTest` (3 cases).
68. **A call of an attribute that the language writes is not a gap in the model** -
    "self.__class__(...)" builds an object of the class of the receiver, and
    "self.__getattribute__(\"name\")" reads an attribute the way the language does it. The
    frontend looked the name up among the members of the class, found none, and counted the
    call as a gap - and the project writes neither of them, so the model holds no member of
    them.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of
    the model went from 99.64% to 99.66% and the gaps fell from 112 to 107, with no new gap and
    no edge gone; the four calls of the class of the receiver reach the constructor of that
    class.
    The regression test is `PythonBuiltinCallTest` (3 cases).
69. **A qualified name names a class of the project only when its qualifier names a module of the project** -
    "typing.TypeVar" is the factory of a type variable of the standard library, and the class of
    the project that carries the same simple name - the backport "typing_extensions.TypeVar" - is
    a different class. The frontend fell back to the simple name when it found no module of the
    project under the qualifier, so the writes on the type variable and the calls on the object of
    the class of the standard library were counted as gaps in the model - and the model holds
    neither the type variable nor the class of the standard library.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the completeness of
    the model went from 99.66% to 99.73% and the gaps fell from 107 to 84, with no new gap; 58
    wrong edges are gone and no edge is new.
    The regression test is `PythonForeignQualifierTest` (3 cases).
70. **The constructor called on a class of the project reaches the constructor of that class** -
    "Marker.__new__(Marker)" builds an object of the class of the marker, and the model holds the
    constructor of that class under the name "__init__". The frontend looked the name up among the
    members of the class, found none, and counted the call as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the gap of
    "packaging" is gone; the round measured this fix and the one below together, and the
    completeness of the model went from 99.73% to 99.77% while the gaps fell from 84 to 73, with
    no new gap and no edge gone.
    The regression test is `PythonConstructorOnClassTest` (2 cases).
71. **The name a module binds by an import stands for what the import binds** -
    "from .wait import wait_for_read" binds the name "wait_for_read" to the function that the
    module "wait" declares, and the call "util.wait_for_read(socket)" reaches that function. An
    import that names a module outside the project binds the name to something the model holds no
    member of, and the call is not a call of the model at all.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): ten calls are no
    longer gaps of the model - the round measured this fix and the one above together, and the
    completeness of the model went from 99.73% to 99.77% while the gaps fell from 84 to 73, with
    no new gap and no edge gone.
    The regression test is `PythonModuleReexportTest` (2 cases).
72. **A member that two paths of the inheritance reach is one member and not two** -
    "class Cmd(Left, Right)" reaches the member of the base of "Left" and of
    the base of "Right", and those are the same base when the two share it.
    The frontend collected the member once for each of the paths, and the call
    was then made on two members of the same name: the call could not be told
    from another one, and it was counted as a gap in the model - and the model
    holds the member.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.77% to 99.81% and the gaps fell from
    73 to 60, with no new gap; the five calls of the member of the base are
    gone, and they reach the base now.
    The regression test is `PythonDiamondInheritanceTest` (2 cases).
73. **The call of a name that the class answers at run time is not a gap in the
    model** -
    a class that defines "__getattr__" answers every name that is asked of it,
    and the model holds no member of it. The read of such a name was not
    counted as a gap, and the call of it was.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    three calls of the distribution are gone; the reference is counted and
    resolved, and no edge is drawn, because the frontend cannot say which
    member the class answers with.
    The regression test is `PythonDynamicCallTest` (2 cases).
74. **A container of typing names a container of the standard library and not
    the type of its element** -
    "List[Order]" names the list of the standard library, and
    "Iterable[Order]" names the iterable of it. The name in front of the type
    arguments names no class of the project, and the element type is what the
    container holds and not the type of the object.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    completeness of the model went from 99.77% to 99.81% and the gaps fell from
    73 to 60, with no new gap; the two calls on the container are gone, and the
    107 references to the classes that the annotations name as the element of a
    container are not counted any more, the way the element of a "List[Order]"
    was not counted.
    The regression test is `PythonTypingAbstractTest` (2 cases).
75. **The name in front of the type arguments names the class that the import
    binds it to** -
    "from shop.models import Order as Purchase" binds the name "Purchase" to
    the class "Order", and "Purchase[Line]" names that class. The frontend
    looked the name up by its simple name, found no class of that name, and
    took the type argument for the type.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    call of the resolver is gone, and it reaches the member that the class of
    the import declares.
    The regression test is `PythonAliasedGenericTest` (2 cases).
76. **The receiver of a call may be the result of a call** -
    "Auth()(request)" calls the object that the call of "Auth" built, and the
    member that is called on it is the one the language writes on every object,
    "__call__". The value holds what that member returns.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    two calls on the request are gone, and they reach the member of the
    request.
    The regression test is `PythonCallOfCallTest` (2 cases).
77. **A parameter that a method names "cls" shadows the class** -
    `def register(self, cls: type[VersionControl])` holds a class in "cls", and
    "cls.name" reads the member of that class. The frontend took "cls" for the class
    that holds the method, looked for the member in it, did not find it, and counted
    the read as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules): the
    three reads of the name of the class are gone, and they reach the member of the
    class of the parameter.
    The regression test is `PythonClsParameterTest` (3 cases).
78. **A name that an import binds to a value of a module is not a class of the
    project** -
    "from shop.tokens import Token" binds the name "Token" to the value that
    the module holds under that name, and the value is an object and not a
    class. The frontend looked the name up among the classes of the project
    and took the one that carries the same simple name, so the member that
    is read on the value was looked for in the wrong class.
    The frontend follows the import to the value now, and reads the type the
    value holds: the annotation of the value says it, and the value itself
    may say it as well.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    the five reads of the attribute of the value are gone, and the wrong
    edges to the classes that carry the same simple name are gone with them.
    The regression test is `PythonImportedValueTest` (3 cases).
79. **The first link of a chain of calls may be the receiver of the member** -
    "self.add_paragraph().add_run()" starts on the receiver of the member:
    the class of the member is the type of that receiver, and the chain
    walks on from there. The frontend read the receiver of the chain as a
    call and asked what it returns, so the member that is called on the
    result was looked for in the wrong class.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    the call on the run that the paragraph returned is gone, and it reaches
    the member of the class that the chain returns.
    The regression test is `PythonChainReceiverTest` (2 cases).
80. **The constructor gives the attribute the parameter only when it gives it
    the parameter** -
    "self.image = Image.core.display(mode, size)" holds a drawing of the
    compiled extension, and the parameter "image" says nothing about it. The
    frontend took the type of the parameter for the type of the attribute,
    so the members that were called on the attribute were looked for in the
    class of the parameter and were not found there.
    The frontend reads the value that the constructor writes now: a value
    that may be the parameter - a name, or a choice between names -
    describes the attribute, and a value that is a call, a read of an
    attribute or a literal gives the attribute something else, which keeps
    no type. The attribute that the constructor gives the parameter to is
    the one the parameter describes, whatever the name of the attribute is.
    Two writes of the same attribute that do not agree leave it without a
    type, the way two assignments that do not agree do in JavaScript.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    the thirteen calls that were gaps of that kind are gone, none is new,
    and the model holds 351 edges more.
    The regression test is `PythonConstructorValueTest` (6 cases).
81. **The type of a variable is not narrowed by an `isinstance` check** -
    "if not isinstance(adapter, CacheControlAdapter): return" leaves the
    adapter a `CacheControlAdapter`, and the attributes that the class
    holds are the ones that are read after the check. The frontend does not
    narrow: the type of the variable is the one that the assignment gives
    it, and the attributes that the check names are looked for in that
    class.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    five reads of the `pip` package are gaps of that kind, and the model
    holds the attributes they read.
    This one is fixed: the frontend narrows the type of the variable to the
    class that the guard names - in the body of the guard, in the code that
    follows a guard that leaves the function, and in the `else` of a chain
    of guards, where the type that is left is the one that the annotation
    minus the guards leaves. The name that the guard names may be bound by
    an import to a class of the project, and the frontend follows the import
    to that class.
    Measured on the same corpus: the gaps of the whole site-packages fell
    from 38 to **29** and the ones of the `pip` package alone from 24 to
    **12**, with none new in either.
    The regression test is `PythonGuardNarrowingTest` (6 cases).
82. **The attribute that a `hasattr` check says the object has was counted
    as a gap of the model** -
    "if hasattr(im, 'toUtf8'): im.toUtf8()" says that the object has the
    attribute at run time, whatever its type is. The frontend looked for
    the member in the class that the annotation names first, did not find
    it there, and counted the call as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one call is a gap of that kind, the `toUtf8` that `PIL` calls on the
    image it was given.
    This one is fixed: the guard says that the attribute is there at run
    time, the reference is counted and resolved, and no edge is drawn - the
    frontend cannot say which member the object answers with, and a wrong
    edge is worse than no edge.
    The regression test is `PythonGuardNarrowingTest` (6 cases).
83. **The module that an import names was not found when the project is the
    package itself** -
    the import "from pip._vendor.resolvelib import Resolver as RLResolver"
    names the module "_vendor.resolvelib" of a project whose root is the
    package "pip" itself, and the frontend looked the module up by the
    path of the import. The same import was resolved in the scope of the
    whole site-packages and not in the scope of the `pip` package alone.
    Measured on the `pip` package of the `site-packages` directory of
    Python 3.15 as a single package: one call is a gap of that kind, the
    `resolve` that `pip` calls on the resolver of the resolvelib it
    vendored.
    This one is fixed: the longest path of the project that the path of the
    import ends with is the module it names, the way it is everywhere else.
    The regression test is `PythonGuardNarrowingTest` (6 cases).

84. **The member that the body of a class declares under a condition was
    not a member of the class** -
    the body of a class may hold its members under a condition - "if
    sys.version_info < (3, 11):" says *when* the member is there, and not
    *whether* it is. The frontend read the statements of the class body as
    they stand, so the member was not in the model, and the call of it was
    counted as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one call is a gap of that kind, the `_check_single_param` that the
    extension of the typing of `typing_extensions` calls on itself.
    This one is fixed: the frontend reads the body of a class with the
    conditions in it, and the members that an `if`, a `for`, a `while`, a
    `with` or a `try` holds belong to the class.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
85. **The attribute that the project writes on an object was not held by
    the class of that object** -
    Python creates an attribute when the code writes it:
    `sess.cache_controller = adapter.controller` gives the class of the
    session the attribute `cache_controller` at run time, and the class
    holds it all the same. The frontend looked for the attribute in the
    class of the object, did not find it there, and counted the access as
    a gap in the model - and the model does not miss it: the class holds
    the attribute, because the project writes it.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    three accesses are gaps of that kind, the two `cache_controller` that
    the downloader reads on the session of the requests it makes and the
    `from_cache` that the adapter of the cache writes on the response.
    This one is fixed: a write of an attribute on an object of a type of
    the project gives the type the attribute, and the writes are linked
    before the reads, so that a read that stands in another member of the
    project finds the attribute that the write created.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
86. **The name that a loop binds to a literal did not say which
    attribute is written** -
    Python writes an attribute whose name the source does not spell out:
    `setattr(self, name, value)` writes the attribute that the name
    stands for, and a loop that binds the name to a literal writes the
    names down: `for name, default in [("spaces", " "), ("tabs", "\t")]:`.
    The frontend did not read the loops of the body, so the attribute was
    not in the model, and the read of it was counted as a gap in the
    model - and the model does not miss it: the class holds the attribute,
    because the loop writes it.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    two reads are gaps of that kind, the two `spaces` that the filter of
    the spaces of the highlighter of `pygments` reads on itself.
    This one is fixed: the frontend reads the loops of a body before it
    walks it, and a name that a loop binds to a literal names every
    attribute that the literal stands for.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
87. **The chain of a call did not go on behind the call** -
    a call may be followed by the attributes of its result:
    `finder.find_best_candidate("pip").best_candidate` holds what the
    attribute `best_candidate` of the result holds, and not what the call
    returns. The frontend took the name in front of the parenthesis,
    asked what the call returns, and gave the variable that type - so the
    read of the attribute behind the call was looked up in the wrong
    class, and its absence was counted as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one read is a gap of that kind, the `version` that the check of the
    version of `pip` reads on the candidate that the finder of the package
    found.
    This one is fixed: the chain walks on behind the call, and a chain
    that ends on an attribute that the class does not hold keeps the type
    of the call.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
88. **The import that the body of a member holds was not read** -
    an import inside a function binds a name in that body: "from . import
    Image" binds the name "Image" to the module "PIL.Image", and the name
    is not the class that carries the same name. The frontend read the
    imports of the module only, so the name was looked for in the module
    and in the classes of the project - and the class "Image" was found
    instead of the module, and the read of a member of the module was
    counted as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one read is a gap of that kind, the `Resampling` that the filter of the
    images of `PIL` reads on the module of the images.
    This one is fixed: the frontend reads the imports of the body of a
    member, and the name they bind is looked up there first - the import of
    the body binds the name in the body, and the import of the module binds
    it in the module.
    The regression test is `PythonLocalScopeTest` (3 cases).
89. **The metaclass of a class was not a base of the class** -
    a class may name the metaclass that builds it, and the metaclass is a
    base of the class in the type system of Python:
    "issubclass(Foo, Meta)" is true. The frontend did not know the
    metaclass, so the attributes that the methods of the metaclass write
    on the class were not in the model, and the read of one of them was
    counted as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    two reads are gaps of that kind, the two `_tokens` that the lexer of
    `pygments` reads on itself.
    This one is fixed: the frontend reads the metaclass that a class names
    and holds it as a base of the class, so the attributes that the methods
    of the metaclass write on the class are found through it. A metaclass
    of another project is not part of the model, and the frontend does not
    hold the instances of the class to be unknown because of it: the
    metaclass holds the members of the class object and not the members of
    its instances.
    The regression test is `PythonLocalScopeTest` (3 cases).
90. **The base class that stands for a class of the language was not known** -
    a module may bind a name to a class of the language: "UnpackValueError =
    ValueError" binds the name to the exception of the language, and a class
    that derives from the alias derives from it. The frontend looked for the
    name among the types of the project, did not find it there, and counted
    the base class as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one inheritance reference is a gap of that kind, the `UnpackValueError`
    of the exceptions of `msgpack`.
    This one is fixed: the frontend follows the name that the module binds, and
    a base class that stands for a class of the language is neither counted
    nor recorded as a gap.
    The regression test is `PythonForeignBaseTest` (5 cases).
91. **The base class that a factory of another module builds was not known** -
    a base class may be built by a call: "namedtuple(\"Row\", \"name count\")"
    is the class that the call returns. The frontend looked for the base among
    the types of the project, did not find it there, and counted it as a gap
    in the model - and the class comes from a module that is not part of the
    project.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    two inheritance references are gaps of that kind, the
    `namedtuple('ExtType', 'code data')` of `msgpack` and the
    `typing.NamedTuple('Url', ...)` of `urllib3`.
    This one is fixed: the callee says where the class comes from, and a
    callee of another module builds a class of that module.
    The regression test is `PythonForeignBaseTest` (5 cases).
92. **The metaclass of a class of another module was not known** -
    the metaclass of a class is a class as well: "type(X)" is the metaclass
    of the class X. The frontend looked for the base among the types of the
    project, did not find it there, and counted it as a gap in the model.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one inheritance reference is a gap of that kind, the
    `type(typing.Protocol)` of `typing_extensions`.
    This one is fixed: the metaclass of a class of another module is a class
    of another module, and the base class is known to be outside the project
    before the frontend looks for it.
    The regression test is `PythonForeignBaseTest` (5 cases).
93. **The type that a guard gives the object was not the type of the value
    that was written to an attribute** -
    a guard says what the object it tests is: "isinstance(image, Dib)" says
    that the image is a bitmap. The frontend looked for the type of the
    attribute in the parameter of the constructor, and the parameter may
    hold more than one type - "image: Image.Image | Dib" is an image or a
    bitmap, and the frontend took the first of them. The call of a member
    that only the bitmap has was then counted as a gap in the model, and the
    model does not miss it: the attribute holds what the value holds.
    Measured on the `site-packages` directory of Python 3.15 (626 modules):
    one call is a gap of that kind, the `draw` that the window of the
    images of `PIL` calls on its image.
    This one is fixed: the type that the guard gives the object is the type
    of the value that is written to the attribute, and the guard reaches
    the code that follows the "if" when the two branches agree - the body
    of the "if" gives the name a value of the narrowed type, and the "else"
    gives it the narrowed type.
    The regression test is `PythonNarrowedWriteTest` (3 cases).
94. **A call without a receiver reached a method of a class** -
    a name without a receiver reaches the module level in Python: a method of
    a class needs its receiver, and a builtin of the language shares its name
    with a method of the project often enough. The frontend looked for the
    name among the members of the project and took every member that carried
    it, the methods of the classes among them.
    Measured on the standard library of Python 3.15 (1384 modules): 2056
    wrong edges are gone - the call of "main(0)" of "__hello__" reached the
    method "print" of "TracebackException", and the call of "_osx_support"
    reached the method "list" of "POP3" - and 226 right ones are new, the
    calls that are made on the result of another call.
    This one is fixed: a call without a receiver reaches the module level of
    Python, and the receiver of a call that is made on the result of another
    call is kept and walked.
    The regression test is `PythonReceiverScopeTest` (6 cases).
95. **An alias of one module was taken for a name of another** -
    a module may bind a name to a type, and the frontend followed the name
    when it looked for a type. It looked among the modules of the package the
    name was written in when the module that writes the name was not known,
    and every module of the top level of Python shares the package "_root".
    Measured on the standard library of Python 3.15 (1384 modules): the local
    "a" of "cmd.py" and of "pdb.py" became the class "POP3" of "poplib.py",
    13 gaps are gone and 17 inheritance edges are new.
    This one is fixed: the module that binds the name says what the name
    stands for, and a name that the module does not bind stands for nothing.
    The regression test is `PythonReceiverScopeTest` (6 cases).
96. **A star import was looked up as the name "*"** -
    "from posix import *" binds every name of the module "posix", and the
    fact extractor recorded the import as an import of the name "*". The
    frontend looked for the name the code writes in the module and did not
    find it there, and counted the call as a gap of the model.
    Measured on the standard library of Python 3.15 (1384 modules): 80
    modules hold such an import, and the gaps fell from 1548 to 390.
    This one is fixed: the star import binds every name of the module it
    names, and a module outside the project binds the name to something the
    model holds no member of - the same principle as the base class of
    another module.
    The regression test is `PythonReceiverScopeTest` (6 cases).
97. **A qualified name reached the class that carries the text behind its
    last dot** -
    a name may carry the module it comes from in front of it, and the
    frontend looked for the class among the types of the project by the
    simple name of the last segment. So "io.BytesIO" - the class of the C
    module "_io" - reached the class "BytesIO" of the module "_pyio", the
    pure-Python implementation of another module.
    Measured on the standard library of Python 3.15 (1384 modules): 78 wrong
    edges are gone and one right edge is new, the read of the "root" of the
    class "Path" of "zipfile._path".
    This one is fixed: the name resolves through the module it names - the
    class that module declares, or the class that module imports and hands
    on - and a name that is no name of a type names no type.
    The regression test is `PythonReceiverScopeTest` (6 cases).
98. **The first import that binds a name was taken for the one that holds
    it** -
    a module may bind the same name by two imports, and the last one holds
    it at run time. The frontend took the first one: the module "warnings"
    imports the pure-Python implementation of the warnings first and the C
    one afterwards, and every call of "warnings.warn" was linked to the
    pure-Python one, which is a different function.
    Measured on the standard library of Python 3.15 (1384 modules): 110
    wrong edges are gone and 6 right ones are new.
    This one is fixed: the last import that binds the name is the one that
    holds it.
    The regression test is `PythonReceiverScopeTest` (6 cases).
99. **A class that names its attributes in its slots held none of them** -
    a class may declare its attributes in `__slots__`, and the names of
    the slots are the attributes it holds. The fact extractor recorded the
    assignment as an attribute of the class under the name `__slots__`, and
    the names of the slots were attributes of no class at all, so every
    read of a slot was a gap of the model.
    Measured on the standard library of Python 3.15 (1384 modules): 34
    attribute gaps are gone, 31 of them in `uuid.py` alone.
    This one is fixed: the slots of a class are the attributes it holds, and
    the slots the interpreter adds itself - `__dict__` and `__weakref__` -
    are no attributes of the class.
    The regression test is `PythonBaseScopeTest` (8 cases).
100. **A base class that a star import binds was looked up by its simple
    name** -
    a star import binds every name of the module it names, and a base class
    that one of those names stands for is a class of that module. The
    frontend looked for the name among the classes of the project, found
    none, and counted the base class as a gap.
    Measured on the standard library of Python 3.15 (1384 modules): 5 gaps
    are gone and 2 wrong edges are gone - the inheritance of `_Traces` and
    of `Traceback` of `tracemalloc.py` reached the class `Sequence` of
    another module.
    This one is fixed: the base class is the class of the module the star
    import names, and a class of a module outside the project is no class of
    the project.
    The regression test is `PythonBaseScopeTest` (8 cases).
101. **A base class written with its module in front of it reached no class
    at all** -
    a name may carry the module it comes from in front of it, and the class
    it names is the class of that module - the class the module declares,
    the class the module imports and hands on, or the class the module binds
    the name to under another name.
    Measured on the standard library of Python 3.15 (1384 modules): 26 gaps
    are gone and 5 right edges are new.
    This one is fixed: the name resolves through the module it names, and a
    class of a module outside the project is no class of the project.
    The regression test is `PythonBaseScopeTest` (8 cases).
102. **A member that a mixin leaves to the class that uses it was a gap of
    the model** -
    a class may get a member from a base class it names, and the class that
    uses a mixin names another base class as well. The frontend looked for
    the member in the class that reads it and in the classes that derive
    from it, but not in the other base class those classes name.
    Measured on the standard library of Python 3.15 (1384 modules): 71 gaps
    are gone - 45 attribute reads and 26 calls.
    This one is fixed: the members of a class are the members it declares
    and the members its bases declare.
    The regression test is `PythonBaseScopeTest` (8 cases).
103. **Eight exceptions of the language were no exceptions of the
    language** -
    the list of the exceptions of Python that the frontend holds was the one
    of an older version of it, and `IndexError`, `KeyboardInterrupt`,
    `SystemExit`, `GeneratorExit`, `EncodingWarning`,
    `ImportCycleError`, `PythonFinalizationError` and `WindowsError`
    were not in it. A class that derives from one of them derives from a
    type that no model of a project holds, and the frontend counted the
    base class as a gap.
    Measured on the standard library of Python 3.15 (1384 modules): the gap
    of `IllegalMonthError` of `calendar.py` is gone.
    This one is fixed: the list holds every exception of the language.
    The regression test is `PythonBaseScopeTest` (8 cases).
104. **A qualified name that names an alias of a class reached no class at
    all** -
    a module may bind a name to a class of its own, and the name is then
    another name of that class. The frontend looked for the class the
    qualified name names among the classes of the project and found none.
    Measured on the standard library of Python 3.15 (1384 modules): the gap
    of `futures._PyFuture` is gone and 16 right edges are new.
    This one is fixed: the qualified name resolves through the module it
    names, and the module may bind the name to a class of the project under
    another name.
    The regression test is `PythonBaseScopeTest` (8 cases).
105. **A name that a module binds to several classes was taken for one of
    them** -
    a module may bind a name to a class in a branch that the platform
    decides, and the frontend took the first class it found. The model
    linked the code to a class that does not run on the platform of the
    analysis.
    Measured on the standard library of Python 3.15 (1384 modules): 10
    wrong edges are gone - the selector of macOS, the event loop policy of
    Windows and the class of `imaplib.py` that two branches bind.
    This one is fixed: a name that a module binds to several classes says
    nothing about a class, and the frontend may not pick one of them at
    random.
    The regression test is `PythonBaseScopeTest` (8 cases).
106. **The name that an import binds was taken for the name it was written
    with** -
    an import may bind a name to another name: "from email import
    _header_value_parser as parser" binds the name "parser" to the name
    "_header_value_parser" of the module "email", and "import parser_mod as
    parser" binds the name "parser" to the module "parser_mod". The
    frontend looked the name up by the name it was written with, so the
    member the name stands for was not found and the call reached nothing
    at all.
    The module of a receiver comes from the import alone, too: the rest of
    the receiver names the members of that module, and the path of the
    whole receiver must not be looked up as a path - "sys.platform" names
    the member "platform" of the module "sys", and not the module
    "platform" of the project.
    Measured on the standard library of Python 3.15 (1384 modules): 30
    gaps are gone - 13 calls of `email/headerregistry.py`, 11 calls of
    `sys.platform.startswith(...)` in 6 modules and 6 reads of
    `timezone.utc` in 3 modules - and 115 right edges are new.
    This one is fixed: the name an import binds stands for the name the
    import gives it, and the receiver of a call names a module and then
    the members of that module.
    The regression test is `PythonImportAliasTest` (7 cases).
107. **A module may give an attribute to a class of its own, and the
    attribute was not in the model** -
    a module may write "IPv4Address._constants = _IPv4Constants", and the
    attribute "_constants" belongs to the class "IPv4Address" from that
    moment on. The fact extractor did not read the assignment, so every
    read of "self._constants" was a gap of the model.
    Measured on the standard library of Python 3.15 (1384 modules): 16
    attribute gaps are gone - the reads of "self._constants" in
    `ipaddress.py` - and 33 right edges are new.
    This one is fixed: the assignment of the module gives the attribute to
    the class of its own, and the value of the assignment says what the
    attribute holds.
    What stays: a method of a base class reads the attribute of the class
    that derives from it - the class "_BaseAddress" reads "self._constants"
    and the class "IPv4Address" is the one that declares the attribute -
    and the model reads the attribute of the base class, so the read of
    "self._constants._private_networks_exceptions" in `ipaddress.py` is
    a gap of the model.
    The regression test is `PythonImportAliasTest` (7 cases).
108. **A member of an ancestor the model does not hold was a gap of the
    model** -
    "super().minimum_version" reads a member of the base class, and the
    base class is one the model does not hold - the compiled extension of
    the standard library. The model does not miss the member, and the read
    was counted as a gap all the same.
    Measured on the standard library of Python 3.15 (1384 modules): 17
    gaps are gone - 14 in `ssl.py`, 2 in `socket.py` and one in
    `importlib/metadata/_collections.py`.
    This one is fixed: a class that has an ancestor the model does not
    hold leaves the name to that ancestor, so the name is not counted as a
    gap - the same principle as the base class of another module (D96) and
    as the member a class inherits from a base class the model does not
    hold (D99).
    The regression test is `PythonImportAliasTest` (7 cases).
109. **A module that copies the names of another module into itself at run
    time hands them on, and the model does not see it** -
    the module "multiprocessing" writes "globals().update((name,
    getattr(context._default_context, name)) for name in __all__)", so the
    name "Process" of the module is the attribute "Process" of the class
    "DefaultContext" of the module "multiprocessing/context.py" at run
    time. The model held the assignment of the module and not the names it
    copies: the methods of the object were found, and the attributes that
    hold a class were not, so the call of the name reached nothing.
    Measured on the standard library of Python 3.15 with its test suite
    (2052 modules): 27 gaps are of this kind - the calls of
    "multiprocessing.Process(...)" in "test/_test_multiprocessing.py" and in
    "test/_test_venv_multiprocessing.py".
    The frontend looks the name up among the attributes of the object as
    well, and an attribute that holds a class says that the call of the
    name builds an object of it.
    Measured on the same project: the gaps of the corpus fall from
    2704 to 2677, the references go from 333802 to
    333802, and the edges of the model go from 229565 to
    229590.
    The regression test is `PythonReexportedAttributeTest` (3 cases).
110. **The attribute behind a call was lost, and the variable was given the
    type of the call** -
    a value may reach an attribute of the result of a call:
    "t = get_theme(force_color=True).difflib" holds what the attribute
    "difflib" of the theme holds, and not what the call returns. The
    frontend took the name in front of the parenthesis, asked what the
    call returns and gave the variable the type of the theme - so the read
    of "t.reset" was looked up in the theme, which does not hold it.
    Measured on the standard library of Python 3.15 (1384 modules): 46
    gaps are of this kind - 16 in "unittest/runner.py", 14 in
    "pickletools.py", 12 in "difflib.py" and 4 in "asyncio/__main__.py".
    The chain of a call holds what the attribute behind the call holds:
    the call is resolved as the call of a function of the project, and
    the attribute behind it is read on what it returns.
    The regression test is `PythonChainAttributeTest` (7 cases).
111. **A loop over the literal of a class writes attributes whose names the
    source writes down, and the model held no field for them** -
    a class may hold the names it works with in a literal -
    "ATTRS = ['action', 'type', 'const']" - and a method may go over that
    literal: "for attr in self.ATTRS: setattr(self, attr, attrs[attr])".
    The frontend followed a literal only when it stood in the loop itself,
    so the model held no field for "const" or "callback" and every read of
    one of them was a gap of the model.
    Measured on the standard library of Python 3.15 (1384 modules): 31
    gaps are of this kind - 23 in "optparse.py" and 8 in
    "profiling/sampling/gecko_collector.py".
    A loop over the literal that the class holds binds a name to every one
    of the names the literal holds, and the attribute that the body writes
    by that name is an attribute of the class.
    The regression test is `PythonChainAttributeTest` (7 cases).
112. **The instance that a factory method builds holds the attributes that
    are written on it, and the model held no field for them** -
    a method may build the instance of its class and keep it in a local:
    "obj = super().__new__(cls)" builds an object of the class, and
    "obj._key = key" writes an attribute of that object. The method
    "__new__" builds the object that it hands back, and that object is an
    instance of the class as well. The frontend recorded the attributes
    written on "self" and on "cls" only.
    Measured on the standard library of Python 3.15 (1384 modules): 8 gaps
    are of this kind - the reads of "self._key", "self._file_repr" and
    "self._from_cache" in "zoneinfo/_zoneinfo.py".
    A local that holds an instance of the class holds it by a call of
    "super().__new__(...)" or because the method "__new__" hands it back,
    and the attributes written on it are the instance attributes of the
    class.
    The regression test is `PythonChainAttributeTest` (7 cases).
113. **A helper of the module gives an attribute to a class of the module at
    run time, and the model held no field for it** -
    a module may hand a class of its own to a helper that gives the class
    an attribute: "xml/dom/minidom.py" writes
    "defproperty(Attr, \"localName\", doc=...)", and the helper does
    "setattr(cls, name, property(getter, setter, doc=doc))". The attribute
    is a class attribute, and the class holds it all the same.
    Measured on the standard library of Python 3.15 (1384 modules): 10 gaps
    are of this kind - the 8 reads of "self.localName" and the 2 reads of
    "attr.isId" in "xml/dom/minidom.py".
    A helper that gives an attribute to one of its parameters says which
    parameter is the class and which one names the attribute, and a call of
    that helper with a class of the module and with the name of the
    attribute gives the class the attribute. The helper may live in another
    module of the project.
    The regression test is `PythonHelperAttributeTest` (4 cases).
114. **A class that takes its constructor from a function of the module holds
    the attributes that the function writes on the object it builds** -
    a class may take its constructor from a function of the module:
    "functools.py" writes "partialmethod.__new__ = _partial_new", and the
    function does "self = object.__new__(cls)" and then "self.func = func".
    Those attributes are the instance attributes of the class.
    Measured on the standard library of Python 3.15 (1384 modules): 8 gaps
    are of this kind - 5 in "functools.py", 2 in "inspect.py" and one in
    "asyncio/format_helpers.py".
    The function that a class takes as its constructor builds the object of
    that class, and the attributes that it writes on the object are the
    instance attributes of the class.
    The regression test is `PythonHelperAttributeTest` (4 cases).
115. **A class inherits the attributes of its whole chain of bases, and the
    frontend looked in the class and in its direct base only** -
    a class inherits the attributes of its ancestors, and not only the ones
    of its direct base: the class `Leaf` of a hierarchy of three levels
    holds the attribute that the class at the bottom declares.
    Measured on the standard library of Python 3.15 (1384 modules): no gap
    is of this kind - every hierarchy of the standard library that is read
    from the bottom is two levels deep.
    The walk goes up the whole chain of the bases, and it stops where two
    classes name each other. The gaps of that corpus stay at 85 and the
    edges at 41 724.
    The regression test is `PythonInheritedFieldTest` (2 cases).
116. **A module may bind its globals under the names that a literal holds,
    and the model held no global of that name** -
    "hashlib.py" writes "for __func_name in __always_supported:
    globals()[__func_name] = __get_hash(__func_name)", and the names of
    the algorithms are written down in the literal "__always_supported".
    Measured on the standard library of Python 3.15 (1384 modules): 8 call
    gaps are of this kind - the calls of "hashlib.md5(...)" in
    "antigravity.py" and in "poplib.py", the calls of "hashlib.md5(...)" and
    "hashlib.sha1(...)" in "uuid.py", and the four calls in
    "urllib/request.py".
    A module that binds a global under a name of a literal holds a global
    for every name of the literal. The 8 gaps are gone and no edge is new:
    the global holds a value and not a member, so the model counts the
    reference and draws no edge.
    The regression test is `PythonNamedGlobalTest` (2 cases).
117. **The factory of the standard library builds a class, and the frontend
    read the whole call as the name of a base class** -
    a class may take the class that the factory builds as its base:
    "class Point(namedtuple('Point', 'x y'))", and a module may bind that
    class to a name: "Record = namedtuple('Record', 'name value')".
    Measured on the standard library of Python 3.15 (1384 modules): 9 gaps
    are of this kind - the bases of the classes "TestResults" of
    "doctest.py", "uname_result" of "platform.py", "_ASN1Object" of
    "ssl.py", "TokenInfo" of "tokenize.py", "_DefragResultBase",
    "_SplitResultBase" and "_ParseResultBase" of "urllib/parse.py", and the
    bases of the classes "_ExceptionTableEntry" and "Instruction" of
    "dis.py".
    The factory builds a class that derives from "tuple" and that holds the
    attributes it names, and the model holds both. The 9 gaps are gone and
    31 right edges are new - the reads of the attributes that the factory
    names. No edge is gone.
    The regression test is `PythonNamedTupleTest` (4 cases).
118. **A base class that is written as an expression was a gap of the
    model** -
    a base class may be written as an expression: "class Model(type(Meta))"
    or "class Chosen(Meta if flag else object)". The model holds no name
    for such a base, and the absence of the class from the model is not a
    gap in it.
    Measured on the standard library of Python 3.15 (1384 modules): 10 gaps
    are of this kind - the 7 bases that the factory of the standard library
    builds, the 2 bases of "ctypes/_endian.py" that are written as
    "type(Structure)" and "type(Union)", and the base of
    "GzipDecodedResponse" of "xmlrpc/client.py" that is written as
    "gzip.GzipFile if gzip else object".
    Such a base is an ancestor the model does not hold, and the members of
    that ancestor are not part of the model, so their absence from it is not
    a gap in it. The 10 gaps are gone and no edge is new.
    The regression test is `PythonExpressionBaseTest` (2 cases).
119. **An assignment that binds several names at once declared none of them** -
    an assignment may bind more than one name: "S, T = ' \t'" binds the names
    "S" and "T", and the class that holds the assignment holds an attribute
    for each of them.
    Measured on the standard library of Python 3.15 (1384 modules): 2 gaps are
    of this kind - the reads of "Whitespace.S" and "Whitespace.T" in
    "tabnanny.py".
    An assignment that binds several names at once declares each of them, and
    the class holds an attribute for each. The 2 gaps are gone and 2 right
    edges are new - the reads of the two attributes. No edge is gone.
    The regression test is `PythonTupleAssignTest` (2 cases).
120. **An enum of the standard library holds the attributes that the
    machinery of the enum gives it** -
    the machinery of the "enum" module gives every enum the name and the
    value of its members, and it gives the class the maps that hold them:
    "member.value", "member.name", "self._name_" and
    "cls._value2member_map_". The source does not write those names down.
    Measured on the standard library of Python 3.15 (1384 modules): 6 gaps are
    of this kind - the reads of "flags.value" in "re/__init__.py", of
    "code.value" in "http/server.py", of "self._name_" in "http/__init__.py"
    and of "cls._value2member_map_" and "word.value" in "pstats.py".
    A class is an enum when it derives from one of the bases of the "enum"
    module, as "class Status(IntEnum)" does, or when a decorator builds it as
    one, as "@simple(IntEnum)" does. The 6 gaps are gone and no edge is new:
    the machinery writes those attributes at run time, so the model counts
    the reference and draws no edge.
    The regression test is `PythonEnumAttributeTest` (2 cases).
121. **An assignment that binds several names at once declares no global
    variable of the module** -
    the module level of Python binds the globals of the module, and an
    assignment that binds several names at once declares each of them:
    "KEEP, CONFORM, STRICT = 0, 1, 2" in "enum.py" declares three globals of
    the module.
    Measured on the standard library of Python 3.15 (1384 modules): the model
    holds 46 globals less than it should, and the reads of them are not
    counted.
    This one is not fixed yet. The tool reads a global that the module of the
    body does not hold as the one global of that name in the whole project,
    and the globals of those assignments make that rule draw edges to names
    that stand for something else: the read of "dump" in "ast.py" would reach
    the global "dump" of "pickle.py", where "dump" is a function. A wrong
    edge is worse than no edge, so the globals of those assignments are not
    in the model yet.
122. **A class that another class declares was not in the model** -
    a class may declare another class inside it: "class Order: class
    Line: ..." makes "Line" a class of the project, and the name of the
    class carries the name of the class that declares it.
    Measured on the standard library of Python 3.15 (1384 modules): 6 gaps
    are of this kind - the calls of "self._Local()" in
    "asyncio/events.py", of "_BaseDefaultEventLoopPolicy._Local()" in the
    same module, of "self.fake_code(...)" and of "self.fake_frame(...)" and
    the read of "Profile.fake_frame" in "profile.py", and of
    "self._Info()" in "weakref.py".
    A class that another class declares is a class of the project, and the
    body of a class sees the classes it declares, so "class BulkLine(Line)"
    derives from the class "Line" that the body of "Order" declares. The 6
    gaps are gone, the edges go from 41 757 to 41 876 and 119 right edges are
    new - the nested classes with their members, and the inheritance of
    "IMAP4.abort" and of "IMAP4.readonly" among them. No edge is gone.
    The regression test is `PythonNestedClassTest` (4 cases).
123. **A class that derives from the named tuple of typing had no base in
    the model** -
    "class Pair(typing.NamedTuple):" builds a class that derives from
    "tuple" and holds the attributes that the body of the class declares.
    The frontend read the base as the name of a class of the module
    "typing", and the model holds no such class.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is
    of this kind - the base "typing.NamedTuple" of the class "Pair" in
    "importlib/metadata/_collections.py".
    A base that is the named tuple of typing is the tuple of the language. The
    1 gap is gone and no edge is new: the tuple is a type of the language and
    not a type of the project.
    The regression test is `PythonNamedTupleBaseTest` (2 cases).
124. **Every object holds a state of its own, and the model held no member
    for it** -
    Python 3.11 gave every object a state that the language reads when it
    pickles it, and the name of it - "__getstate__" - belongs to the
    language and not to the project.
    Measured on the standard library of Python 3.15 (1384 modules): 2 gaps
    are of this kind - the calls of "self.__getstate__()" in
    "_pydatetime.py" and in "_weakrefset.py".
    The name belongs to the language, and the model does not miss it. The 2
    gaps are gone and no edge is new.
    The regression test is `PythonObjectStateTest` (2 cases).
125. **A name of the builtins of the language was read as the global variable
    of another module** -
    the tool reads a global that the module of the body does not hold as the
    one global of that name in the whole project. When the name is one of the
    builtins of the language - "repr", "dict", "str", "list" - the body
    reads the builtin and not the global variable of another module.
    Measured on the standard library of Python 3.15 (1384 modules): 1396
    wrong edges - the global "str" of "curses/textpad.py" (658 of them), the
    global "list" and the global "dict" of
    "multiprocessing/dummy/__init__.py" (302 and 148), the global "repr" of
    "reprlib.py" (148), the global "open" of "tarfile.py" (108) and the
    global "BlockingIOError" of "_pyio.py" (30) were the only globals of
    those names in the corpus.
    A name of the builtins of the language is never the global variable of
    another module, unless the module of the body binds the name by an import.
    The 1396 edges are gone and no edge is new; the gaps stay at 48 and the
    completeness ratio stays at 0.9991.
    The regression test is `PythonBuiltinGlobalTest` (2 cases).
126. **The deque of the standard library was not a container of the language** -
    the tool knew the list and the dictionary of the standard library, and not
    the deque: the annotation `deque[Event]` named the class `Event` of the
    project, and the calls on the deque were calls of a member that the class
    does not have.
    Measured on the standard library of Python 3.15 (1384 modules): 2 gaps
    are of this kind - the call of `self.events.popleft()` and the call of
    `self.events.append(event)` in `_pyrepl/base_eventqueue.py`.
    The deque is a container of the standard library, and `deque[Event]` names the
    deque and not the class `Event`. The 2 gaps are gone, and the edge that
    is gone is a wrong one - the reference of the queue of the events to the
    class `Event`, which the queue does not hold. No edge is new and no gap is
    new.
    The regression test is `PythonDequeContainerTest` (2 cases).
127. **A star import that hands the name on was not followed** -
    `from sqlite3.dbapi2 import *` binds every name of the module
    `sqlite3.dbapi2`, and that module binds them by a star import of its own -
    `from _sqlite3 import *`. The tool followed one link of the chain only.
    Measured on the standard library of Python 3.15 (1384 modules): 3 gaps
    are of this kind - the call of `sqlite3.complete_statement(source)` and the
    call of `sqlite3.connect(args.filename, isolation_level=None)` in
    `sqlite3/__main__.py` and the call of
    `sqlite3.connect(uri, autocommit=True, uri=True)` in `dbm/sqlite3.py`.
    A star import hands the name on to the star imports of the module it names,
    and a name that the chain binds outside the project is not a member of the
    model. The 3 gaps are gone and no edge is new.
    The regression test is `PythonStarImportTest` (2 cases).
128. **A class that has an ancestor the model does not hold was missing the
    members of that ancestor** -
    the class `RawIOBase` of the module `io` derives from the type
    `_io._RawIOBase` of the standard library, and the members it does not
    declare are the members of that ancestor. The rule that says so was applied
    to the calls that a body makes on its own class, and not to the calls that
    it makes on the class of another module.
    Measured on the standard library of Python 3.15 (1384 modules): 4 gaps
    are of this kind - the call of `io.RawIOBase.__init__(self)` and the call of
    `io.RawIOBase.close(self)` in `socket.py`, the call of
    `io.BufferedIOBase.readline(self, limit)` in `zipfile/__init__.py` and the
    call of `_streams.BaseStream.writelines(self, seq)` in `bz2.py`.
    The member may be the one of the ancestor, and the model does not miss it:
    the call is not counted and no edge is drawn. The 4 gaps are gone
    and no edge is new.
    The regression test is `PythonUnheldBaseCallTest` (2 cases).
129. **The binding of a module was looked for among the classes of the project alone** -
    a module binds names of its own: `Flags = re.compile(...)` binds the name
    `Flags` to the pattern of the standard library, and `Assist = Helper()` binds
    it to the object of the class `Helper`. The frontend did not look at that
    binding, and it took the class of the project that carries the same simple
    name - a different class, whose members the call does not reach.
    Measured on the standard library of Python 3.15 (1384 modules): 6 gaps are of
    this kind - the call of `Flags.match(resp)` in `imaplib.py`, the call of
    `help.help(arg, is_cli=True)` in `pydoc.py`, and the four bases
    `BaseListProxy`, `_BaseDictProxy`, `_BaseSetProxy` and `BasePoolProxy` of
    the classes of `multiprocessing/managers.py`, which the module builds at run
    time with `MakeProxyType`.
    The binding of the module comes first, and a name that the module binds to a
    value the model holds no type for stands outside the model. A base class of
    that name is a class the model does not hold. The 6 gaps are gone, the
    completeness ratio goes from 0.9993 to 0.9995 and the edges go from 40 479 to
    40 481 - the two edges that are new are right ones: the call of
    `help.help(...)` reaches the method `help` of the class `Helper` of the
    module `pydoc`. No edge is gone. On the same corpus as the `site-packages`
    directory: the gaps stay at 14 and the edges go from 22 926 to 22 951, the 25
    edges that are new being right ones.
    The regression test is `PythonModuleBindingTest` (3 cases).
130. **The value of a descriptor was taken for the descriptor itself** -
    a class may keep a descriptor as the value of one of its attributes:
    `pattern = _TemplatePattern` makes the attribute hold the pattern that the
    `__get__` of the descriptor builds, and not the descriptor. The frontend took
    the type of the attribute for the type of its value, and the call on the
    attribute was a call of a member that the descriptor does not have.
    Measured on the standard library of Python 3.15 (1384 modules): 5 gaps are of
    this kind - the calls of `self.pattern.sub(...)` and of
    `self.pattern.finditer(...)` in `string/__init__.py` and the call of
    `pattern.finditer(self._fmt)` in `logging/__init__.py`.
    The value of an attribute that holds a descriptor is whatever the `__get__` of
    the descriptor returns, and the model holds no type for it. The 5 gaps are
    gone, no edge is gone and no edge is new.
    The regression test is `PythonDescriptorTest` (2 cases).
129. **The members that a module hands on to itself were not in the model** -
    a module may hand the members of an object on to its own namespace:
    `globals().update((name, getattr(context._default_context, name)) for name
    in __all__)` binds the name of every member of the default context to the
    package `multiprocessing`. The frontend looked for the name among the
    members that the module declares alone, found none, and counted the call
    as a gap in the model.
    Measured on the standard library of Python 3.15 (1384 modules): 5 gaps are
    of this kind - the calls of `multiprocessing.get_start_method()` and of
    `multiprocessing.get_context('forkserver')` in `compileall.py`, and the
    calls of `mp.Pipe(duplex=False)`, of `mp.get_context("spawn")` and of
    `mp.get_context()` in `concurrent/futures/process.py`.
    The module holds the members it hands on, and the call of such a name
    reaches the member of the object. The 5 gaps are gone, the completeness
    ratio goes from 0.9995 to 0.9996 and the edges go from 40 481 to 40 488 -
    the seven edges that are new are right ones: the calls of
    `get_start_method` and of `get_context` reach the methods of the class
    `DefaultContext` of the module `multiprocessing.context`, the call of
    `Pipe` reaches the method of the class `BaseContext`, and the three
    callers depend on those classes. No edge is gone. On the same corpus as the
    `site-packages` directory: the gaps stay at 14 and the edges stay at 22 951.
    The regression test is `PythonReexportMemberTest` (2 cases).
131. **The attribute that a guard of `hasattr` creates was not in the model** -
    a guard of the builtin `hasattr` that says the opposite is often the way an
    attribute comes into being: the body of the guard writes it, and the code
    that follows the guard finds it there.
    Measured on the standard library of Python 3.15 (1384 modules): 3 gaps are
    of this kind - the reads of `obj.indent` in `pyclbr.py` (lines 304, 308
    and 310).
    The guard that says the opposite creates the attribute, and the model holds
    no field for it: its absence from the model is not a gap in it. The 3 gaps
    are gone.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
132. **A class that called a method of an ancestor it did not name was a gap of
    the model** -
    "super().init(...)" calls the method of the base class, and when the source
    names no base class at all, the call reaches an ancestor that the model does
    not hold: the class is a mixin that is put together with another class at
    run time.
    Measured on the standard library of Python 3.15 (1384 modules): 5 gaps are
    of this kind - the read of `self.name` in `email/headerregistry.py` (line
    391) and the four reads of `self._parse_tree` in the same module (lines
    472, 473, 494 and 516).
    The members of an ancestor the model does not hold are not part of the
    model, and their absence from it is not a gap in it. The 5 gaps are gone.
    The regression test is `PythonUnheldMixinTest` (2 cases).
133. **An import in the body of a class was not a member of the class** -
    "from email.iterators import walk" binds the name "walk" in the class, and
    the call of it reaches the member of the module the import names.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the call of `self.walk()` in `email/message.py` (line 971).
    The class holds the name as an attribute of its own. The 1 gap is gone.
    The regression test is `PythonClassImportTest` (2 cases).
134. **A name that a star import binds was taken for a class of the project** -
    "from _lzma import *" binds the name "LZMADecompressor" in the module
    "lzma", and the class it stands for is a class of the C module "_lzma"; the
    class "LZMADecompressor" of the module "zipfile" is a different class.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the read of `decomp.unused_data` in `lzma.py` (line 361).
    Every name a star import binds stands for the member of the module it
    names, and a module outside the project holds none of them. The 1 gap is
    gone.
    The regression test is `PythonForeignBindingTest` (6 cases).
135. **The import of a fallback replaced the import that holds the name** -
    "try: from a import X except ImportError: from b import X" binds the name
    only from the second import when the first one fails.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the read of `self.STATEMENT_FAILED` in `asyncio/__main__.py`
    (line 84), where the class of the console comes from the import of the try
    branch and the model looked for the attribute in the class of the fallback.
    The import of the try branch is the one that holds the name, and the
    fallback stands behind it. The 1 gap is gone.
136. **The name of an except clause held nothing** -
    "except ValueError as error" binds the name "error" to an exception of that
    type, and the frontend gave the name the type of the value it was given
    afterwards.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the read of `e.__traceback__` in `multiprocessing/pool.py`
    (line 128).
    The name of an except clause holds the exception of the clause, and the
    exception of the language is not part of the model. The 1 gap is gone.
    The regression test is `PythonExceptionBindingTest` (3 cases).
137. **The `cls` of a descriptor was taken for the class that declares it** -
    the `cls` of the `__get__` of a descriptor is the class that holds the
    descriptor, and the model does not know which class it is.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the call of `cls._compile_pattern()` in `string/__init__.py`
    (line 60).
    The call reaches a member of a class the model does not hold, and the model
    does not miss it. The 1 gap is gone.
    The regression test is `PythonDescriptorHolderTest` (4 cases).
138. **The name that took an element out of a container held nothing** -
    "te, e = queue.pop()" binds the name "te" to the first element of the tuple
    and the name "e" to the second one.
    Measured on the standard library of Python 3.15 (1384 modules): 2 gaps are
    of this kind - the reads of `self.exceptions` in `traceback.py` (lines
    1412 and 1413).
    The elements of a literal are written down, and the name that takes one of
    them out of the container holds it. The 2 gaps are gone.
    The regression test is `PythonDescriptorHolderTest` (4 cases).
139. **An attribute that a decorator creates at run time was a gap of the
    model** -
    "setattr(self, '_saved_' + method.__name__, args)" writes an attribute whose
    name the source does not write down, and the class that the decorator
    decorates holds it at run time.
    Measured on the standard library of Python 3.15 (1384 modules): 2 gaps are
    of this kind - the reads of `self._saved___init__` in
    `zipfile/_path/__init__.py` (line 94).
    The model holds no field for an attribute that is created at run time, and
    its absence from the model is not a gap in it. The 2 gaps are gone.
    The regression test is `PythonRuntimeAttributeTest` (5 cases).
140. **A class that the machinery of the enum creates was taken for a class
    of the project** -
    "_IntFlag._convert_('Options', __name__, ...)" binds the name "Options" to
    a class that the source does not write down.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the read of `Options.OP_NO_SSLv3` in `ssl.py` (line 558).
    The class that the machinery creates is bound in the module that asks for
    it, and the class of the project that carries the same simple name is a
    different class. The 1 gap is gone.
    The regression test is `PythonForeignBindingTest` (6 cases).
141. **A name that an import binds to a module outside the project was taken
    for a class of the project** -
    an import of a module that the project does not hold binds a name to that
    module, and not to a class of the project that carries the same simple
    name.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is of
    this kind - the call of `time.time()` in `urllib/robotparser.py` (line
    55).
    The import says which module the name comes from, and a module outside the
    project is not part of the model. The 1 gap is gone.
    The regression test is `PythonForeignBindingTest` (6 cases).
142. **The type of an attribute is the type of the value it is written with** -
    an attribute takes the type of the value that is written into it, and a
    name that carries a module is resolved through the module it names.
    Measured on the standard library of Python 3.15 (1384 modules): 12 gaps
    are of this kind - the four in `tarfile.py` (the calls of
    `self.cmp.decompress(...)` and the reads of `self.cmp.unconsumed_tail`
    and `self.cmp.needs_input`) and the eight in `zipfile/__init__.py` (the
    calls of `self.fp.seek(...)` and of `self.fp.truncate(...)` and the read
    of `self.fp.seekable`).
    The attribute takes the type of the value it is written with, the name
    that carries a module is resolved through that module, and an attribute
    that several places write with values of different types has no type at
    all. The 12 gaps are gone.
    The regression tests are `PythonWriteTypeTest` (2 cases),
    `PythonQualifiedNameTest` (2 cases) and `PythonFieldTypeTest` (2 cases).
143. **The attributes that the language writes on an exception are the ones
    of the language** -
    the language writes the traceback of an exception on it when it is
    raised, and the exception it was raised from and the one it was raised
    in the context of: `__traceback__`, `__cause__`, `__context__` and
    `__suppress_context__`. They come from `BaseException` and not from the
    project, so no class of a project has to declare them.
    The frontend reads them from the exception they are read on, and the
    read is a reference to that exception. With the rule off, the four reads
    of the sample are not counted at all.
    The regression test is `PythonExceptionLanguageAttributeTest` (2 cases).
144. **The name that an import binds under another name is the member it
    binds** -
    "from ._queues import create as create_queue" binds the name
    "create_queue" to the member "create" of the module it names.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is
    of this kind - the call of `interpreters.create_queue(maxsize)` in
    `concurrent/futures/interpreter.py` (line 64).
    The member is looked up under the name the import binds it to. The 1 gap
    is gone.
    The regression test is `PythonAliasedImportTest` (2 cases).
145. **A chain of calls that says nothing about a type keeps the type of
    the class it stands in** -
    "history = self.get_reader().history" holds what the attribute of the
    result of the call holds, and the source does not say what the call
    returns. The frontend keeps the type it had before the chain, and the
    member the chain reaches is looked up in the class the method stands in.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is
    of this kind - the call of `history.append(line)` in
    `_pyrepl/readline.py` (line 472).
    The chain gives the type up when it says nothing about a type: the name
    holds nothing, and the call made on it reaches nothing that the model
    holds. The type of the call is not kept in its place - a wrong edge is
    worse than no edge.
    Measured on the same project: the gaps of the corpus fall from 9 to 8,
    the references fall from 64 066 to 64 065, the completeness ratio stays
    at 0.9999, and the edges of the model stay at 49 649.
    The regression test is `PythonChainTypeTest` (3 cases).
146. **A class attribute that the derived classes replace keeps the type of
    the first assignment** -
    `_BaseNetwork._constants = _BaseConstants` gives the class the class of
    the constants, and the classes that derive from it put a class of their
    own there. The member the base class read belongs to the class of the
    derived one.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is
    of this kind - the read of `self._constants._private_networks_exceptions`
    in `ipaddress.py` (line 1084).
    The frontend knows that the attribute of the base class is the one of the
    derived one: the class that derives from the class the attribute stands
    in replaces it with a class of its own, and the member the base class
    reads is the one that class holds.
    Measured on the same project: the gaps of the corpus fall from
    6 to 5, the references go from 64071
    to 64071, and the edges of the model go from 49648 to
    49648.
    The regression test is `PythonReplacedAttributeTest` (3 cases).
147. **A write through a receiver is not written down on the type of the
    receiver** -
    "self._policy._now = self._now = int(time.time())" writes the attribute
    on the object that "self._policy" holds, and the frontend writes the
    plain target down and not the one that names the receiver.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap is
    of this kind - the read of `self._now` in `http/cookiejar.py` (line
    1146).
    **This is still open**: the write through a receiver is a fact about
    another class, and the frontend writes the fields of a class down while
    it reads the body of that class.
148. **A base class that a star import binds to another name of a class was not
    resolved** -
    a module may bind a name to a class of itself: "Pen = Turtle" makes "Pen" another
    name of the class "Turtle", and a star import binds every name of the module it
    names. The frontend looked among the classes that the module declares, found
    none, and counted the base class as a gap of the model.
    Measured on the standard library of Python 3.15 with the directories idlelib,
    tkinter, turtledemo, ensurepip and pydoc_data: 1 gap is of this kind - the base
    class "Pen" of "class CurvesTurtle(Pen)" in "turtledemo/fractalcurves.py"
    (line 14).
    The name is followed to the class behind it, and the base class is recorded as
    the class it names.
    The regression test is `PythonAliasedBaseTest` (3 cases).
149. **A name that an import binds to a module outside the project was taken
    for a class of the project that carries the same name** -
    an import binds a name to a module, and the module may be one that the
    project does not hold: "import time" binds the name "time" to a module
    of the language, and the project may hold a class that carries the same
    simple name. The frontend looked among the classes of the project first,
    took the class, and counted the call made on the module as a gap of the
    model.
    Measured on the standard library of Python 3.15 with the directories
    idlelib, tkinter, turtledemo, ensurepip and pydoc_data: 1 gap is of this
    kind - the call of "time.sleep(i)" in "idlelib/pyshell.py" (line 460).
    The import that binds the name says what the name stands for, and a star
    import binds only the names that no other import binds.
    The regression test is `PythonForeignModuleNameTest` (3 cases).
150. **A call that is made on an element of a container is counted as a gap
    of the model** -
    a subscript reaches into the data that an object holds, and the member of
    the element it reaches is not a member of the object:
    "self['menu'].delete(0, 'end')" calls "delete" on the element that the
    key "menu" holds. The model holds no type for that element, and its
    absence is not a gap in it. The frontend looked the member up in the
    class the subscript stands in, found nothing there, and counted the call
    as a gap of the model.
    Measured on the standard library of Python 3.15 with the directories
    idlelib, tkinter, turtledemo, ensurepip and pydoc_data: 2 gaps are of
    this kind - the calls of "delete" and "add_command" in
    "idlelib/dynoption.py" (lines 25 and 27).
    The call that is made on an element of a container is a call on the data
    that the object holds: the reference is counted and resolved, and the
    dependency on the class that holds the data is recorded as one.
    Measured on the same project: the gaps of the corpus fall from
    8 to 6, the references go from 64 065
    to 64 071, and the edges of the model go from 49 649 to
    49 648.
    The regression test is `PythonSubscriptCallTest` (3 cases).
151. **A write in the body of a guard that says the object does not have the
    attribute was taken for a reach into data that the object holds at run
    time** -
    "if not hasattr(idleConf, 'blink_off_time'):" is the way an attribute
    comes into being, and the body of the guard writes it. The frontend
    marked that write as a reach into data that the object holds at run
    time, so the class of the object held no attribute.
    Measured on the standard library of Python 3.15 with the directories
    idlelib, tkinter, turtledemo, ensurepip and pydoc_data: 1 gap is of
    this kind - the read of "idleConf.blink_off_time" in
    "idlelib/editor.py" (line 833).
    The frontend reads a guard of the opposite sense as what it says: the
    attribute is not there, the write in the body of the guard gives it to
    the class of the object, and the class holds it.
    Measured on the same project: the gaps of the corpus fall from
    5 to 4, the references go from 64071
    to 64071, and the edges of the model go from 49648 to
    49650.
    The regression test is `PythonNegatedGuardTest` (3 cases).
152. **An assignment that binds several names at once declared none of them as a global
    variable of the module** -
    "STRICT, CONFORM, EJECT, KEEP = FlagBoundary" binds four names at once, and
    the module level of Python binds the globals of the module: the four names are
    four globals of the module. The fact extractor read only the targets that are a
    plain name, so the model held no global for them, and a read of one of them did
    not reach the global of the module that owns it - it was counted against the
    global of another module that carries the same name.
    Measured on the standard library of Python 3.15 (1384 modules): the model holds
    32 globals less than it should, and the reads of them reach the
    wrong module - the read of "Callable" in "_collections_abc.py" reaches the
    global "Callable" of "typing.py", and 71 of the wrong edges of that corpus
    reach a global of "typing.py".
    An assignment that binds several names at once declares each of the names it
    binds, and the module holds a global for each of them. The rule that reads a
    global across the modules asks first what the name stands for. A name that the
    module of the body binds itself - a global variable, a class or a function of
    it - stands for that, and a name that an import binds to a class, to a function
    or to a module of the project stands for that member. Only a global variable of
    another module is the global state of that module, and a read of it is a reach
    into that state.
    Measured on the same project: the model holds 32 globals more
    (3602 before the fix of this round, 3634 after it), 342 wrong
    edges are gone, 38 right edges are new, and the findings of the
    rule of the global data access fall from 131 to 75.
    The regression test is `PythonSeveralNamesTest` (5 cases).
153. **A write through a receiver was not written down on the type of the
    receiver** -
    `self._policy._now = self._now = int(time.time())` writes the attribute
    `_now` on the object that `self._policy` holds. The frontend wrote the
    plain target down and not the one that names the receiver, so the class
    of the policy held no attribute `_now`, and the class that reads it read
    an attribute the model does not hold.
    Measured on the standard library of Python 3.15 (1384 modules): 1 gap of
    this kind - the read of `self._now` in `http/cookiejar.py` (line 1146).
    The type of the receiver is the type of the attribute that holds it, and
    the constructor that builds an object of the project for a parameter gives
    the attribute that holds it that type: `if policy is None: policy =
    DefaultCookiePolicy()` gives the attribute `_policy` the class
    `DefaultCookiePolicy`. The write through the receiver is written down on
    the type of the receiver.
    That type is the one the constructor builds, and the caller may hand
    another object to the constructor: a member that the class does not
    declare may be a member of that other object, and the model holds no
    member of it, so its absence is not a gap in the model.
    A call builds an object of a class, and a call of a function builds none:
    the name of the call is looked for in the module that declares it and in
    the module that an import binds it to, and a name that reaches no class of
    the project builds no object of it.
    Measured on the same project: the gaps fall from 1 to
    0, the completeness ratio stays at 1.0, the
    references go from 52 749 to 52 791, and the edges
    of the model go from 40 907 to 40 951.
    The regression tests are `PythonReceiverWriteTest` (5 cases) and
    `PythonBuiltTypeTest` (3 cases).
---

154. **A name that the module reaches no class by was taken for a class of
    another module that carries the same name** -
    a call builds an object of a class, and the class is a class of the
    project only when the module reaches it: the module declares it
    itself, an import binds the name to it, a global of the module names
    it, or a star import hands it on. The name may stand for something
    else - a local variable of the body, as `_` does in a method that
    binds it to a helper of its own - and the class of another module
    that carries the same simple name is a different class. The frontend
    looked among the classes of the whole project, took the one that
    carried the name, and the members the code reads on the object were
    looked up in that class: the member was not there, and the call was
    counted as a gap of the model.
    Measured on the standard library of Python 3.15 with its test suite
    (2052 modules): 86 gaps of this kind - the calls of
    `capitalize`, `endswith`, `find`, `index` and `join` on the texts
    of `test/test_bigmem.py`, where the name `_` stands for the helper
    that the body binds it to and the class `_` of
    `test/pyclbr_input.py` is a different class.
    The class that a call builds is a class the module reaches, and the
    module the name comes from may be a package that hands the name on:
    the class that the package takes from its own module is the class
    the call builds all the same. The body of the member reaches a class
    as well: an import in the body of the method binds the name there,
    and the class it names is the one the call builds. A name that
    neither the module nor the body reaches a class by names no class of
    the project, and the model holds no member of it: its absence is not
    a gap in the model.
    Measured on the same project: the gaps fall from 2 675 to
    1 973, the references go from 330 416 to 328 295,
    and the edges of the model go from 225 381 to 224 614.
    The regression test is `PythonReachedClassTest` (9 cases).
155. **A `with` opened no block, so the nesting of a body was too small** - a `with` is a
    level of nesting in Python: the body of it runs under the guard of the context
    manager, and its block is a block like the block of an `if` or of a `for`. The
    extractor walked no `ast.With` and no `ast.AsyncWith`, so the nesting of a body
    that holds one was one level too small, and the measures that read the nesting
    (`MAX_NESTING`, `DEEP_NESTING`, `BLOB_CLASS`, `GOD_CLASS`) were too small with it.
    A `with` opens a block now, and its body is a level of nesting. The convention of
    this document follows it: section 0.3 says that a `with` deepens the nesting in
    Python.
    The regression test is `PythonControlFlowTest` (4 cases): with the fix reverted
    4 of the 4 cases fail.
156. **An `await` was no decision point, so the complexity of a coroutine was too small** -
    the flow of the body waits at an `await`, and the way out of it depends on what
    it waits for: it is a decision point like the branch of an `if`. The facts carried
    the `async` flag of a member, but the frontend never read it, and an `await` was
    no decision point at all.
    An `await` is a decision point now, and the `async` flag of the facts decides
    that the awaits of a body count: the frontend counts the await of a member that
    the facts call async, and a member that is not one may not await anything.
    The regression test is `PythonControlFlowTest` (4 cases).
157. **The body of a lambda was the complexity of the member that holds it** - a lambda
    is a callable of its own: the body of it belongs to the lambda and not to the
    flow of the member that holds it. The extractor walked the body of a lambda
    inline into the enclosing member, so every branch of the lambda counted as a
    branch of the member, and the complexity of the member was too big with it.
    The decisions and the blocks of the body of a lambda do not add to the complexity
    and to the nesting of the member that holds it now, and the calls and the
    accesses of the body are still recorded: no edge is lost.
    The lambda is still not a member of its own: the contract has no place for an
    anonymous member yet (see the gap list).
    The regression test is `PythonControlFlowTest` (4 cases).
158. **A name that the module binds outside of an assignment was no global of the
    module** - a module binds a name in more shapes than an assignment: a loop binds
    the name it goes over (`for line in lines:`), a `with` binds the name of the
    file it opens (`with open(path) as handle:`), an `except` clause binds the name
    of the exception it caught (`except ValueError as error:`), a walrus binds the
    name it gives (`if (found := search(text)):`) and an augmented assignment binds
    the name it adds to (`total += 1`). Only an `ast.Assign` or an `ast.AnnAssign`
    with a single `ast.Name` target became a global, so the model held no global
    for the other names, and the code that read such a name read a global that the
    model did not hold.
    Every name that the module binds at module scope is a global of the module now.
    The scope rules of the language are followed: the name of a comprehension
    belongs to the comprehension, and the body of a lambda is a scope of its own.
    The regression test is `PythonModuleStateTest` (6 cases): with the fix reverted
    5 of the 6 cases fail.
159. **An augmented assignment added to no class attribute** - an augmented
    assignment writes the attribute it names: `counter += 1` in a class body is an
    attribute of the class, and `Reader.read_count += 1` in a module gives the
    attribute to the class of the module. The extractor read neither: the scan of
    the class body knew the assignments and not the augmented ones, and a module
    that added to an attribute of a class of its own was not seen either.
    An augmented assignment is read now, in the class body and in the module.
    The regression test is `PythonControlFlowTest` (4 cases).


## 12. Threshold calibration record

The thresholds of this round were not guessed: they were fixed after the measured distribution on the Java sources of the tool itself (244 types / 1244 members / about 10 000 lines).

The self analysis of this repository is now **503 types / 3458 members / 33 806 lines**.
It reports the completeness of the model as well: **100% (1 unresolved of 33 278 references)**.
That one is the `Helper` of the sample of the default package
(`src/test/resources/defaultpkg/Sample.java`): the file declares no package, so the symbol solver has
no package to look in and cannot name the type. **Analysed on its own, every sample is at 100%.**
This figure was invisible before, because the Java frontend did not count the type references at all;
now it counts them and the gap is named. The round filled in the **source roots of the symbol solver**
(every root under which a package lives goes into the solver), and the unresolved references fell from
50 to 1: neither the layout of a build with more than one module (`arch-analyzer-*/src/{main,test}/java`)
nor the one of the test samples (`src/test/resources/<name>/`) is a gap any more.

The calibration has not been redone on the current source. **This round puts it on a real project
for the first time** (§12.1).

| Rule | Old threshold | New threshold | Basis |
|---|---|---|---|
| DUPLICATED_CODE | `dup_ratio >= 0.3 and dup_lines >= 5` | `dup_lines >= 10` | under the old definition 33 of 235 types fired, mostly coincidental blocks of 5–8 lines; under the new definition there are 20, and what they hit is the real large copy between the frontends |
| DIVERGENT_CHANGE | `nom >= 6 and client_classes >= 4` | `nom >= 8 and client_classes >= 5` | 10 → 7 hits, and what they hit are the model centre classes |
| SPECULATIVE_GENERALITY | `nom >= 5 and unused_members >= 3` | `nom >= 8 and unused_members >= 5` | 28 → 15 hits; and the accessors and the overrides are excluded from "nobody uses it" |
| SHOTGUN_SURGERY | method level `callers >= 3 and atfd > 5 and cyclo > 10` | type level `shared_attributes >= 2 and noa >= 3` | the old condition measured a "high fan-in bottleneck", which is not the same thing as the shotgun surgery of Fowler |
| EXCESSIVE_COUPLING | `cbo > 30` | `cbo > 20` | the dimension of the CBO changed after the "named by others" was removed, so it was reset with the threshold in common use in Briand |
| MESSAGE_CHAINS | `chain_length >= 4` | `chain_length >= 5` | the length of the chain has the same definition as the NSD of the paper (both count the calls), and the threshold of 5 is there to suppress the noise of the short chains in this repository |
| REFUSED_BEQUEST | `dit >= 1 and noa > 0 and inherited_used == 0` | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | the old form `dit >= 1` is always true and the `noa` looks at the fields of the subclass itself, so almost every class fired; the criterion is now the share of the inherited members that are neither used nor overridden and its threshold is a half (deviation 18) |

Before and after the calibration, the number of the hits of the whole rule set in this repository went from 300+ down to 174 (the code tree at the time of the calibration); the noisy rules (the message chains, the duplicated code, the speculative generality) each fell by thirty to fifty percent,
while the real flaws (the copy between the three frontends, the divergent change of the model centre classes) still all fire.

After the calibration the model became finer in three places: **the components and the implicit accessors of a Java record entered the model**,
**the directories of the build artefacts no longer take part in the analysis**, and **the language neutral model contract entered the core**. The self analysis of this repository now gives 759 flaws:
14 of them come from the new rule `UNNECESSARY_COUPLING` (13 unused imports in the sources of the tool itself, one in the new sample);
the increase of `FEATURE_ENVY` (14 → 42) and of `DATA_CLASS` (3 → 20) comes from the state of a record being visible for the first time,
and not from a failing threshold; `CYCLIC_DEPENDENCIES` has also been detected in this repository for the first time
(`core.architecture` ↔ `core.detection`).
After the round of this capability filling there are 759, seventy-five more than the 684 of the calibration:
the **new edges** that the finer model brings (the imports, the subscripts, the accessors, the generic arguments,
the operators and the initialisers of Kotlin, the embedding and the interface satisfaction of Go) make the
smells of the coupled classes fire more often, and the narrowing of the criterion of `TRADITION_BREAKER`
took 103 false positives away (an implemented interface is no longer read as inherited behaviour).

The growth that followed is all **a bigger code tree**, not a looser threshold — not one number of the thresholds has been touched since the self calibration:

| State of the code tree | Types | Members | Lines | Flaws |
|---|---|---|---|---|
| at the time of the calibration | 244 | 1244 | about 10 000 | 174 |
| plus the record components + the exclusion of the build artefacts | 241 | 1390 | about 10 400 | 238 |
| plus the model contract (`core/model/Model*.java`) | 254 | 1498 | 11 079 | 263 |
| plus the TypeScript frontend (with its tests and the cross-language samples) | 262 | 1564 | 12 023 | 301 |
| plus the rework of the type checker of the TypeScript frontend | 263 | 1573 | 12 119 | 306 |
| plus the four frontends JavaScript / ArkTS / Kotlin / Go | 317 | 2050 | 17 634 | 447 |
| plus the Java true negative samples and the fallback resolution of the inheritance edges in the model | 320 | 2064 | 17 780 | 449 |
| plus the fact of the unused imports and the external type decision of C/C++ | 381 | 2623 | 24 515 | 620 |
| plus the accesses to the global data (the `GLOBAL_ACCESS` edge of model v3 and the family GAGD) | 396 | 2774 | 26 327 | 672 |
| plus the templates of C/C++ and the constructors that the compilers write (Kotlin, C/C++) | 398 | 2798 | 26 639 | 673 |
| plus the second parse that brings the bodies of the C/C++ templates back | 399 | 2824 | 27 107 | 682 |
| plus the flags of the including translation unit for the headers of C/C++ and the guard of the call chain against a cycle | 401 | 2834 | 27 356 | 684 |
| plus the capability filling of this round (26 places in eight languages) and the narrowing of the criterion of `TRADITION_BREAKER` | 451 | 3123 | 30 304 | 764 |
| plus the quality model in a file of its own (`quality-model.yml`) and the inference across a call of Go | 455 | 3164 | 30 804 | 775 |
| plus the historical baseline (the snapshot and the comparison) and the matching by arity of the same-named methods of Python | 463 | 3225 | 31 426 | 799 |
| plus the second set of thresholds of the god class (the measure CPFD and the rule of the inFusion form) | 465 | 3238 | 31 555 | 815 |
| plus the dynamic attributes of Python (the literal names of `setattr`, `getattr` and `delattr` enter the model) | 466 | 3246 | 31 609 | 815 |
| plus the fact "whether it is exported" (contract v4, the measure `IS_EXPORTED`) and the new criterion of JavaScript | 470 | 3260 | 31 708 | 817 |
| plus a project type that is used without an import being linked by its declaration, and the dictionary style attributes of Python | 473 | 3272 | 31 816 | 826 |
| plus the wording of a gap in one place of the core (`GapReason`), and the two measures whose source could not be checked declared as defined by the tool | 475 | 3277 | 31 859 | 826 |
| plus the result of a call in Python taking the type that the callee declares (the signatures are linked before the bodies) | 477 | 3289 | 31 996 | 826 |
| plus the name of a parameter no longer being taken for a type (an unannotated parameter is empty) and the version of the contract being the same everywhere | 481 | 3304 | 32 125 | 829 |
| plus a parameter of Python without an annotation being typed by the call sites | 482 | 3314 | 32 279 | 831 |
| plus the sibling duplication (the measure `DUP_LINES_SIBLING` and the rule `SIGNIFICANT_SIBLING_DUPLICATION`) | 484 | 3328 | 32 436 | 851 |
| plus the `type` alias of TypeScript and ArkTS entering the model (two regression tests, 4 cases each) | 486 | 3342 | 32 572 | 855 |
| plus the hierarchy edge that says that an implemented interface is not an ancestor (decided once in the core) and the transitive closure of `DESCENDANT_RATIO` | 490 | 3384 | 32 953 | 868 |
| plus the four repairs of the Python resolver (the guard against the cycle, the replaced operation, the attributes of the data model, the path of nothing but dots) and the zero bound of the adaptive baseline | 492 | 3399 | 33 103 | 869 |
| plus the four repairs that make the Python frontend read the names right (the builtin containers, the builtin exception system, the module level type aliases, the methods of a class) | 497 | 3426 | 33 422 | 874 |
| plus the three repairs of the third round of the same work (the attribute that holds a callable, the member the class leaves to the derived classes, the attributes of an exception) | 500 | 3440 | 33 588 | 874 |
| plus the visibility of JavaScript read right (a member of a class is public, a declaration at the file scope is at the package level) and the measurement on the `lib/` directory of npm | 501 | 3451 | 33 695 | 877 |
| plus the field of an anonymous class of Java no longer counted as a gap (the solver cannot name an anonymous class) and the measurement on the `java.util` of the JDK | 503 | 3458 | 33 806 | 879 |

(The fourth row is a controlled measurement made with `--exclude arch-analyzer-typescript`, not an estimate.)
The self analysis report can be reproduced with the following command:

```powershell
& "$env:JAVA_HOME\bin\java.exe" -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
  -s D:\workspace\ArchAnalyzer --lang java `
  -o build\self-repo.json --html build\self-repo.html
```

### 12.1 Calibrating on a real project: the standard library of Python 3.15

Until this round the thresholds had only been calibrated on the **Java sources of the tool itself**
(see `gap-list.md`, F2). This round puts the calibration on a **real project** for the first
time: the standard library of Python 3.15 on this machine (`Lib/`, 2678 `.py` files, about
1 076 000 lines of source). It is not a toy: the model of the code of today holds **173
packages / 9 220 types / 60 055 members / 5 812 free functions / 804 825 lines of code** -
the resolver of today names more types than the one of the round that measured the corpus
the first time, and the model grew with it.

**The tool was repaired before it was calibrated.** The first pass over the whole library did not
finish - the resolver followed two variables that call each other in a circle until the stack ran
out (§11, item 32). After the repair the analysis of the whole library finished in **452.3
seconds** (`-Xmx6g`, JDK 25.0.2), but that pass exposed two more subtle defects: a replaced
operation was taken for an ambiguity and dropped, and an attribute that every object has
(`__class__` and the rest) was counted as a gap (§11, item 33). After all four repairs the whole
library was analysed again, and the two runs can be compared item by item:

| Completeness | Before the repair | After the repair | Change |
|---|---|---|---|
| references in total | 377 599 | 377 602 | +3 |
| unresolved | 127 667 | 124 887 | −2 780 |
| **completeness** | **66.19%** | **66.93%** | **+0.74 percentage points** |

The difference sits almost entirely in the calls and the attributes:

| Kind | Before the repair | After the repair |
|---|---|---|
| TYPE type reference | 784 / 784 = 100% | 784 / 784 = 100% |
| GLOBAL global access | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT inheritance | 8 311 / 9 007 = 92.27% | 8 311 / 9 007 = 92.27% |
| FIELD attribute access | 61 460 / 75 285 = 81.64% | 62 107 / 75 288 = 82.49% |
| CALL method call | 70 077 / 183 223 = 38.25% | 72 213 / 183 223 = 39.41% |

The CALL kind of the whole library is at 39% because most of the calls of a whole library point
**outside the scope of the analysis** (the functions that C implements, the packages of third
parties, the objects that are injected at run time). That is the ceiling of a dynamic language
like Python, not a fault of the resolver. To see what the resolver itself can do, the same
machine measured **one self-contained package** as a controlled pair (the same corpus, the same
machine, only the state of the code differs):

| The asyncio subset | Before the repair | After the repair |
|---|---|---|
| references in total | 3 660 | 3 660 |
| unresolved | 324 | 198 |
| completeness | 91.15% | 94.59% |
| CALL | 567 / 707 = 80.20% | 676 / 707 = 95.62% |
| FIELD | 2 252 / 2 415 = 93.25% | 2 269 / 2 415 = 93.95% |
| INHERIT | 80 / 101 = 79.21% | 80 / 101 = 79.21% |

**The resolution of the calls went from 80.20% to 95.62%** - that is what the repair of "a
replaced operation is not an ambiguity" bought.

**The second round: the same corpus found six more defects.** After the four repairs of the first
round, the same corpus was analysed again, and what it showed was still a class of **names read the
wrong way** - and every one of them is the most ordinary way of writing the thing:

| The writing | What was read the wrong way |
|---|---|
| `list[Item]` | the element type was taken for the type of the object itself (the list is of the standard library, the element is what the list **holds**) |
| `class MyError(ValueError)` | the exceptions of the language were looked for in the project (Python 3.15 keeps its exceptions in the interpreter, so they have no Python source) |
| `class ThroughAlias(Alias)` | the target of a module level alias was not in the facts, and the base class was lost with its methods |
| `self.callback` | a method that the class hands on was counted as a missing attribute (it reads the bound method) |

Measured after the six repairs (the same corpus, the same machine, only the state of the code
differs):

| The asyncio subset | After the first round | After this round |
|---|---|---|
| references in total | 3 660 | 3 643 |
| unresolved | 198 | **41** |
| completeness | 94.59% | **98.87%** |
| CALL | 676 / 707 = 95.62% | 680 / 702 = 96.87% |
| FIELD | 2 269 / 2 415 = 93.95% | 2 406 / 2 415 = 99.63% |
| INHERIT | 80 / 101 = 79.21% | 81 / 91 = 89.01% |

The 41 that are left divide cleanly: **9 attributes, 22 calls, 10 inheritance edges**. The ten
inheritance edges are `Enum`, `InteractiveConsole`, `Thread` and `threading.local` - classes
that live **outside** the asyncio subset and are in the model when the whole library is analysed.
The nine attributes are attributes that really cannot be read (most of them are added at run time),
and the 22 calls point outside the scope of the analysis for the most part.

The whole library moved with it (the size of the model did not change in that round: 173 packages / 7891 types /
58 029 members / 5096 free functions / 789 603 lines of code; the analysis of the whole library
finished in **438 seconds**):

| Completeness | After the first round | After this round |
|---|---|---|
| references in total | 377 602 | 377 475 |
| unresolved | 124 887 | **120 663** |
| **completeness** | **66.93%** | **68.03%** |

| Kind | After the first round | After this round |
|---|---|---|
| TYPE type reference | 784 / 784 = 100% | 771 / 771 = 100% |
| GLOBAL global access | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT inheritance | 8 311 / 9 007 = 92.27% | 8 455 / 8 785 = 96.24% |
| FIELD attribute access | 62 107 / 75 288 = 82.49% | 66 013 / 75 355 = 87.60% |
| CALL method call | 72 213 / 183 223 = 39.41% | 72 273 / 183 264 = 39.44% |

The 127 fewer references are **fewer by right**: a container annotation (`list[Item]`) is no
longer a type reference - the element type is not the type of the object itself. The inheritance
went from 92.27% to 96.24% because the exceptions of the language are no longer looked for in the
project, and the attributes from 82.49% to 87.60% because a method that the class hands on is no
longer counted as a missing attribute.

**The third round: the same corpus showed a defect for the third time, and it is still a name read
the wrong way.** After the six repairs of the two first rounds, the same corpus was analysed again,
and the unresolved references that are left are still **three writings of the same name**:

| The writing | What was read the wrong way |
|---|---|
| `self.on_done()` | the attribute holds a callable and the source looks the same as the call of a method - it was counted as a missing method |
| `self.acquire()` in a mixin | the call is made on the member of **the class that uses the mixin**, and of course the mixin does not hold it |
| `self.args` | it comes from `BaseException`: the language writes it and not the project |

Measured after the three repairs (the same corpus, the same machine, only the state of the code
differs):

| The asyncio subset | After the second round | After this round |
|---|---|---|
| references in total | 3 643 | 3 643 |
| unresolved | 41 | **15** |
| completeness | 98.87% | **99.59%** |
| CALL | 680 / 702 = 96.87% | 699 / 702 = 99.57% |
| FIELD | 2 406 / 2 415 = 99.63% | 2 413 / 2 415 = 99.92% |
| INHERIT | 81 / 91 = 89.01% | 81 / 91 = 89.01% |

The 15 that are left divide even more cleanly: **10 inheritance edges, 3 calls, 2 attributes**. The
ten inheritance edges are `Enum`, `InteractiveConsole`, `Thread` and `threading.local` - classes
that live **outside** the asyncio subset and are in the model when the whole library is analysed.
The three calls are `write` and `showtraceback` (the methods of `code.InteractiveConsole`) and
`_Local` (a nested class); the two attributes are `compile` and `STATEMENT_FAILED` of the `code`
module.

The whole library moved with it (the size of the model did not change: 173 packages / 7891 types /
58 029 members / 5096 free functions / 789 603 lines of code):

| Completeness | After the second round | After this round |
|---|---|---|
| references in total | 377 475 | 377 475 |
| unresolved | 120 663 | **110 847** |
| **completeness** | **68.03%** | **70.63%** |

| Kind | After the second round | After this round |
|---|---|---|
| TYPE type reference | 771 / 771 = 100% | 771 / 771 = 100% |
| GLOBAL global access | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT inheritance | 8 455 / 8 785 = 96.24% | 8 455 / 8 785 = 96.24% |
| FIELD attribute access | 66 013 / 75 355 = 87.60% | 69 754 / 75 355 = 92.57% |
| CALL method call | 72 273 / 183 264 = 39.44% | 78 348 / 183 264 = 42.75% |

The number of references did not change at all, while the attributes went from 87.60% to 92.57% and
the calls from 39.44% to 42.75%: this round neither counted one reference too many nor one too few,
and **every one of the "resolved" is one that was reported as a gap before**.

**The fourth round: this one the corpus did not show, the capability audit did.** The audit of the
frontends named five constructs of Python that the extractor did not read (D221): a `with` opened no
block, an `await` was no decision point, the body of a lambda was walked inline into the member that
holds it, a name that the module binds outside of an assignment was no global of the module, and an
augmented assignment added to no class attribute. The same corpus was measured twice on the same
machine, with the fix turned off and with the fix on - the only difference is the state of the code:

| The whole library | With the fix off | With the fix on |
|---|---|---|
| references in total | 328 295 | 328 356 |
| unresolved | 1 973 | **1 972** |
| completeness | 99.40% | **99.40%** |
| findings | 19 245 | **20 509** |
| QDI | 42 503.63 (52.81 per thousand lines) | **44 517.2 (55.31 per thousand lines)** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 4 101 / 4 101 = 100% | 4 103 / 4 103 = 100% |
| GLOBAL global access | 20 939 / 20 939 = 100% | 20 999 / 20 999 = 100% |
| INHERIT inheritance | 8 594 / 8 612 = 99.79% | 8 594 / 8 611 = 99.80% |
| FIELD attribute access | 77 754 / 78 513 = 99.03% | 77 754 / 78 513 = 99.03% |
| CALL method call | 214 934 / 216 130 = 99.45% | 214 934 / 216 130 = 99.45% |

The **60 new global references** are the globals that the module binds outside of an assignment: the
name of a loop, of a `with`, of an `except` clause and of a walrus are globals of the module now, and
the code that reads them reaches them. The **1 264 new findings** are the deep nesting (2 060 →
3 316) - a `with` is a level of nesting in Python, and the bodies that hold one were one level too
small before - and five findings more of `GLOBAL_DATA_ACCESS`, `BLOB_OPERATION`, `BLOB_CLASS` and
`SCHIZOPHRENIC_MODULE`. The **asyncio subset** did not move at all (3 759 references, 2 unresolved,
99.95%): it binds no name of a module outside of an assignment.

### 12.2 The hit rate of the academic baseline on a real project

The thresholds are no longer looked at only in the self analysis. This is what every constant of
the academic baseline does on this corpus, measured again with the code of today: the model holds
9 220 types, 60 055 members and 173 packages, and its completeness is 99.40% (1 972 unresolved
references of 328 356).

| Threshold | What it is measured over | Hits | Share |
|---|---|---|---|
| `wmc >= 47` (`VERY_HIGH`) | 9 220 types | 434 | 4.71% |
| `woc > 65` (`WOC_GOD_CLASS`) | 9 220 types | 274 | 2.97% |
| `tcc < 0.333` (`TIGHT_COHESION`) | 9 220 types | 3 490 | 37.85% |
| `cpfd >= 3` (`CPFD_MANY`) | 9 220 types | 67 | 0.73% |
| `loc > 1000` (`LOC_BLOB_CLASS`) | 9 220 types | 92 | 1.00% |
| `dit > 6` (`DEPTH_HIERARCHY_MAX`) | 9 220 types | 28 | 0.30% |
| `atfd > 5` (`FEW`) | 60 055 methods | 117 | 0.19% |
| `laa < 0.333` (`LAA_FEATURE_ENVY`) | 60 055 methods | 2 505 | 4.17% |
| `cyclo > 10` (`CYCLOMATIC_HIGH`) | 60 055 methods | 937 | 1.56% |

(`ATFD_FEATURE_ENVY` is the same number as `FEW` (5) and `LAA_FEATURE_ENVY` is the same number as
`TIGHT_COHESION` (0.333), so each of the two is written down once.)

The distributions were measured as well:

| Measure | p50 | p90 | p95 | p99 | Largest |
|---|---|---|---|---|---|
| WMC | 3 | 26 | 45 | 121 | 797 |
| ATFD | 0 | 0 | 1 | 3 | 41 |
| TCC | 1 | 1 | 1 | 1 | 1 |
| LOC | 13 | 188 | 335.05 | 993.25 | 5 320 |
| CYCLO | 1 | 4 | 6 | 13 | 119 |
| NPARAM | 0 | 2 | 3 | 5 | 26 |
| DIT | 2 | 3 | 4 | 6 | 9 |
| CPFD | 0 | 0 | 1 | 2 | 10 |

### 12.3 The hit rate of the 37 rules on a real project

How often a rule fires on a real project is the most direct evidence of whether its threshold
fits. The 37 rules of Python on this corpus (the denominator is the number of the entities in the
scope of the rule):

| Rule | Scope | Hits | Denominator | Share |
|---|---|---|---|---|
| REFUSED_BEQUEST | TYPE | 6 354 | 9 220 | 68.92% |
| DEEP_NESTING | METHOD | 3 316 | 60 055 | 5.52% |
| SPECULATIVE_GENERALITY | TYPE | 1 598 | 9 220 | 17.33% |
| GLOBAL_DATA_ACCESS | TYPE | 1 345 | 9 220 | 14.59% |
| EXPOSED_STATE | TYPE | 171 | 9 220 | 1.85% |
| SIGNIFICANT_INTERNAL_DUPLICATION | TYPE | 1 035 | 9 220 | 11.23% |
| TRADITION_BREAKER | TYPE | 883 | 9 220 | 9.58% |
| LONG_PARAMETER_LIST | METHOD | 879 | 60 055 | 1.46% |
| LONG_METHOD | METHOD | 868 | 60 055 | 1.45% |
| BLOB_OPERATION | METHOD | 797 | 60 055 | 1.33% |
| DATA_CLASS | TYPE | 654 | 9 220 | 7.09% |
| DUPLICATED_CODE | TYPE | 634 | 9 220 | 6.88% |
| MIDDLE_MAN | TYPE | 475 | 9 220 | 5.15% |
| SIGNIFICANT_SIBLING_DUPLICATION | TYPE | 413 | 9 220 | 4.48% |
| COMPLEX_METHOD | METHOD | 187 | 60 055 | 0.31% |
| DIVERGENT_CHANGE | TYPE | 142 | 9 220 | 1.54% |
| FEATURE_ENVY | METHOD | 103 | 60 055 | 0.17% |
| DISTORTED_HIERARCHY | TYPE | 91 | 9 220 | 0.99% |
| SAP_BREAKER | PACKAGE | 67 | 173 | 38.73% |
| BLOB_CLASS | TYPE | 62 | 9 220 | 0.67% |
| SHOTGUN_SURGERY | TYPE | 58 | 9 220 | 0.63% |
| SIGNIFICANT_EXTERNAL_DUPLICATION | PACKAGE | 56 | 173 | 32.37% |
| EXCESSIVE_COUPLING | TYPE | 51 | 9 220 | 0.55% |
| UNNECESSARY_COUPLING | TYPE | 46 | 9 220 | 0.50% |
| UNSTABLE_DEPENDENCIES | PACKAGE | 41 | 173 | 23.70% |
| BLOB_MODULE | PACKAGE | 66 | 173 | 38.15% |
| GOD_MODULE | PACKAGE | 38 | 173 | 21.97% |
| SCHIZOPHRENIC_MODULE | PACKAGE | 28 | 173 | 16.18% |
| DATA_MODULE | PACKAGE | 6 | 173 | 3.47% |
| INTENSIVE_COUPLING | METHOD | 16 | 60 055 | 0.03% |
| GOD_CLASS_INFUSION | TYPE | 12 | 9 220 | 0.13% |
| UNDERUTILIZED_INTERFACE | TYPE | 9 | 9 220 | 0.10% |
| UTILITY_CLASS | TYPE | 2 | 9 220 | 0.02% |
| DATA_CLUMPS | TYPE | 1 | 9 220 | 0.01% |
| MESSAGE_CHAINS | METHOD | 1 | 60 055 | 0.00% |
| SCHIZOPHRENIC_CLASS | TYPE | 1 | 9 220 | 0.01% |
| GOD_CLASS | TYPE | 0 | 9 220 | 0.00% |

(`CYCLIC_DEPENDENCIES` comes from the rule set of the core and is not in the rule file of
Python: it fires once on this corpus.)

The criterion of the intensive coupling changed in this round, and the table above is the
measurement of the change: the old criterion counted the foreign **data** of a method
(`atfd > 10 and fdp <= 3`), and it fired 17 times on this corpus;
the new one counts the external **methods** a method calls and the types they concentrate in
(`external_calls > 10 and external_types <= 3`), and it fires 16 times.
The two sets do not find the same things: the old one found the methods that read a lot of
state of a few types, and the new one finds the methods that call a lot of the operations of
a few types - the methods that call a lot of operations and read nothing are the ones that
the old criterion missed.

The criterion of the refused bequest changed in this round, and the table above is the measurement of the change: the old criterion fired 1 864 times on this corpus (20.22% of the types) and the new one fires 6 354 times (68.92%). The two criteria do not find the same things: the old one wanted a child that uses none of what it inherits, and the new one finds the child that refuses more than half of it - the classes that inherit only operations, which the old criterion could not see at all, are among the hits now.

Two things are to be read out of this table. First, **the noisiest rule is the refused bequest, and it is loud because of the corpus rather than because of the criterion**: it reaches 68.92% of the types, while the second one, `GLOBAL_DATA_ACCESS`, reaches 14.59% because the module-level global variables of the standard library are many (the resolution of the GLOBAL kind of reference is 100%, it misses none). The reason for the size of the first number is the composition of the corpus: **the test suite of the library is two thirds of its types** (6 318 of the 9 220), and a test class inherits the API of the class it tests and uses almost none of it - `test.test_pathlib.WindowsPathTest` inherits 346 members, the whole API of `pathlib.Path` and of the base class of the test, and refuses every one of them. **Outside the `test` package the rule fires on 1 662 types (18.03% of all the types)**, and on the Java sources of this repository it fires on 8 of the 964 types (0.83%): the rule is quiet on the code that is written to be used and loud on the code that is written to be inherited.

Second, **one rule does not fire at all on this real project**: `GOD_CLASS` (the form of Lanza: WMC, AFD and TCC at the same time). It does fire in the self analysis of this repository (`GOD_CLASS` 3 times), so it is not a dead rule - it is simply **hard to meet in the way Python is written**. It is written down here so that a reader of a report knows that "nothing was reported" does not mean "nothing is wrong". The corpus holds **20 509 findings of 37 kinds** in total, the QDI is **44 517.2** and **55.31** per thousand lines (64.43 per thousand effective lines) (the same ruler on this repository gives 3 944.6 / 54.23 - the standard library is quieter, because its module boundaries are clearer than the ones of this repository).

### 12.4 The third layer of thresholds on a real project: the adaptive baseline found a defect of its own

The third layer of thresholds (the adaptive baseline) had never been run against a real project.
This round ran it, and **it found a defect of its own**.

The adaptive layer replaces three thresholds with the quantiles of the project under analysis:
`VERY_HIGH` from the 90th percentile of WMC, `FEW` from the 90th percentile of the class level
ATFD_MAX, `TIGHT_COHESION` from the 10th percentile of TCC (9220 types as the sample, 30 types as
the threshold of the sample size). On this corpus:

| Constant | Academic baseline | What the adaptive layer computed | Verdict |
|---|---|---|---|
| `VERY_HIGH` | 47 | 26 (the P90 of WMC) | taken |
| `FEW` | 5 | **1** (the P90 of the class level ATFD_MAX: 1 018 of the 9 220 types read foreign data) | taken |
| `TIGHT_COHESION` | 0.333 | **0** (the P10 of TCC: 10% of the types have a cohesion of 0) | a zero bound |

**A bound of zero is not a calibration.** The measures these thresholds are compared with are never
negative, so a bound of zero makes every criterion that uses it unsatisfiable: the rule is not
tuned, it is switched off - and the report said nothing about it. On this corpus the adaptive
layer made two rules disappear without a sound:

| | Academic baseline | Adaptive baseline (before the fix) |
|---|---|---|
| `FEATURE_ENVY` | 103 | **0** |
| `GOD_CLASS_INFUSION` | 12 | **0** |
| findings in total | 14 390 | 14 275 (115 fewer, two kinds fewer) |
| QDI | 16 032.8 (19.92 per thousand lines) | 15 802.8 (19.64 per thousand lines) |

The two QDI figures and the two counts of findings of this table were measured before the degree was added to the score of a finding (the round that wrote the degree into the impact) and before the criterion of the refused bequest became a share (this round); the ruler of §12.3 is the current one.

**A bound of zero now keeps the academic value, and the report says why** (and it says so when
there are too few samples as well). On the same corpus after the repair:

| Constant | Value | What the report says |
|---|---|---|
| `FEW` | 1 | the P90 of ATFD_MAX = 1 (the academic baseline is 5) |
| `VERY_HIGH` | 26 | the P90 of WMC = 26 (the academic baseline is 47) |
| `TIGHT_COHESION` | 0.333 | the P10 of TCC = 0 → a zero bound … the academic value 0.333 is used |

The bound of `FEW` is 1 and not 0: **1 018 of the 9 220 types read foreign data**, 395 of them
because they read a global of their module (the globals of a module are in the model) and the rest
because they read the data of another type. The findings are **21 115 of 38 kinds** on that ruler,
and the academic baseline gives **20 509 of 37 kinds** on the same corpus: the adaptive layer fires
**606 findings more** and one kind more, and the kind is `GOD_CLASS` (14 findings) - the criterion
of Lanza wants the WMC, the AFD and the TCC at the same time, and with the bound of `FEW` at 1 it
can hold where the academic bound of 5 held it back. `FEATURE_ENVY` fires **695** times instead of
103, for the same reason. Taking `VERY_HIGH` from 47 down to 26 changed no finding at all: the
criterion that reads it is held back by the AFD and not by the WMC - a fact about where a criterion
is blocked says as much about thresholds as the number of findings does. The QDI of the adaptive run
is **47 031.33** against the **44 517.2** of the academic baseline.

### 12.5 Calibrating on a real project: JavaScript (the `lib/` directory of npm)

The standard library of Python showed the defects of the Python frontend (§12.1). This round
changes the language: the **`lib/` directory of npm** on this machine (111 files, 109 of them
`.js`, 427 516 bytes) - the implementation of npm itself, and not a sample. The model holds
**82 types / 372 attributes**.

Before the analysis one thing was checked first: **whether the measure is alive at all**. The
candidate of the exposed-state criterion (A2, `npa >= 3 and noa == npa and nom <= 2`) fires on
**none** of the types of this corpus, while it fires on 6.74% of the types of the standard
library of Python. Two readings are possible: the code of npm is better encapsulated, or **the
measure is dead on JavaScript**.

The measurement says the second: **the `NPA` of JavaScript was zero on every one of the 82
types**. The reason is in the frontend: JavaScript has no access control, and the frontend
returned the package level for the whole dialect, so **the members of a class were all recorded
as something that only their own file may see**. The measure read the opposite of the truth (the
defect itself is recorded as D68 in `gap-list.md`).

After the fix, the same corpus compared with itself (same machine, only the state of the code
changed):

| Measure | Before | After |
|---|---|---|
| the `NPA` of all the types | 0 | **305** |
| the `NOPUBM` of all the types | 0 | **301** |
| the types with `NOA == NPA` | 2 / 82 | **70 / 82** |
| the median of the `NPA` | 0 | **4** |
| the largest `NPA` | 0 | **8** |
| the exposed-state criterion | 0 / 82 | **29 / 82 (35.4%)** |
| the completeness of the model | 58.37% (811 unresolved of 1948 references) | 58.37% (unchanged) |
| the quality deficit QDI | 203.9 (19.08 per thousand lines) | 203.9 (19.08 per thousand lines) (unchanged) |

**The part that did not move is the evidence as well**: the completeness, the number of the
defects and the quality deficit did not move at all - this round changed the **visibility** and
not the resolution. The `NPA` went from 0 to 305: the measure read a real number on JavaScript for
the first time.

**The same corpus, measured again.** The numbers of the table above are the ones of the round that
measured them, and two of them have moved since: the completeness of the corpus is **62.73%** (726
unresolved of 1 948 references) with the code of today, because the rounds after this one resolved
85 of the references that this measurement left open, and the quality deficit is **142.9** (13.37
per thousand lines), because the rule sets and the findings changed. The state of a class that
puts it into itself in its constructor was not in the model at all (D95), and it is now:

| Measure | Before the state of the class was in the model | After |
|---|---|---|
| the number of the attributes | 372 | **404** |
| the `NPA` of all the types | 305 | **337** |
| the largest `NPA` | 8 | **12** |
| the exposed-state criterion | 29 / 82 | **30 / 82** |
| the completeness of the model | 62.73% (726 unresolved of 1948 references) | **97.33% (52 unresolved)** |
| the findings | 114 | **86** |
| the quality deficit QDI | 142.9 (13.37 per thousand lines) | **96.7 (9.05 per thousand lines)** |

**Twenty-eight findings less, and they are the false ones.** A class that hands its state to a
subclass now *reads* that state, so the rule about the refused bequest stops firing on 26 of the
31 places it fired on; a class that carries state is not a middle man any more, so that rule
stops firing on 3 of its 7; and the rule about the shotgun surgery finds one place more, for the
fields are in the model now and the rule can see them. The completeness of the model of a
JavaScript project was **62.73%** and is now **97.33%**: the 697 unresolved field references were
the reads of the fields of the classes that declare their state in their constructor.

The conclusion of A2 therefore does not change, but its reason is harder: **a threshold per
language is still needed**, and JavaScript is not "clean" - the criterion simply never came alive
there. After the fix it fires on 35.4% of the types of the `lib/` directory of npm, which makes
it a false-positive machine there as well, exactly like the 8 of 32 types of the Go sample.

### 12.6 Calibrating on a real project: Java (the `java.util` package of the JDK 25)

The third corpus: the **`java.util` package of the JDK 25 itself** (369 `.java` files out of
`src.zip`, about 9.6 MB, 101 268 lines of code). That is not a sample, it is some of the most
reviewed Java code there is.
The analysis took **57.3 seconds**; the model holds **11 packages / 1195 types / 11 441 members /
102 036 lines**, and the completeness of the model is **100% (0 unresolved of 77 892
references)**: every reference of this corpus is resolved now.

The **same ruler** (the candidate criterion `npa >= 3 and noa == npa and nom <= 2`) on this corpus:

| Measure | Value |
|---|---|
| the types with `NOA == NPA` | 421 / 1195 (35.2%) |
| the types with `NPA >= 3` | 24 (2.0%) |
| **the criterion fires** | **9 / 1195 (0.75%)** |
| the types that fire with `NOM == 0 / 1 / 2` | 8 / 1 / 0 |
| the median and the largest `NPA` | 0 / 50 |

**Three real corpora, three languages, one ruler**:

| Corpus | Language | Types | `NOA == NPA` | The criterion fires | `npa >= 5` | `npa >= 8` |
|---|---|---|---|---|---|---|
| the standard library of Python 3.15 | Python | 9 220 | 88.6% | **6.74%** (621) | 2.47% (228) | 0.64% (59) |
| the `java.util` of the JDK 25 | Java | 1 195 | 35.2% | **0.75%** (9) | 0.17% (2) | 0.00% |
| the `lib/` of npm | JavaScript | 82 | 85.4% | **35.37%** (29) | 10.98% (9) | 0.00% |

This is the **hard evidence** for the conclusion of A2: the same criterion gives 0.75%, 6.74%
and 35.37% on three languages - two orders of magnitude apart. **A cross-language threshold is
not "inaccurate", it is "meaningless"**: the code of Python keeps its state in attributes (the
naming convention of PEP 8 does not tell them apart), the code of the JDK hides its state behind
private fields, and the JavaScript of npm has no "private" at all (only the `#` prefix), so the
same sentence - "more than three public attributes" - says three different things in three
languages.

The sensitivity of the threshold was measured as well (`nom <= 2` fixed, only the lower bound of
`npa` moves):

| The lower bound of `npa` | the standard library of Python | the `java.util` of the JDK | the `lib/` of npm |
|---|---|---|---|
| 3 | 6.74% | 0.75% | 35.37% |
| 4 | 3.84% | 0.42% | 18.29% |
| 5 | 2.47% | 0.17% | 10.98% |
| 6 | 1.85% | 0.00% | 1.22% |
| 8 | 0.64% | 0.00% | 0.00% |
| 10 | 0.46% | 0.00% | 0.00% |

**No lower bound puts the three languages in the same band** - that is not a problem that a
**The fifth round: the constructs of Java that the capability audit named.** The audit of the
frontends named six constructs of Java that the frontend did not read (D222): a method reference
(`Type::method`) is a call site without a call expression and was never visited, the compact
constructor of a record is a node type of its own, an initializer block is a member that is
neither a field nor a method nor a constructor, the pattern of an `instanceof` narrows a value
without producing a reference, and the resource of a try block is closed by a `close()` that the
source never writes out. The same corpus was measured twice on the same machine, with the fix
turned off and with the fix on - the only difference is the state of the code:

| The whole package | With the fix off | With the fix on |
|---|---|---|
| members of the model | 11 390 | **11 441** |
| edges of the model | 48 736 | **49 116** |
| references in total | 74 811 | **75 723** |
| unresolved | 493 | 496 |
| completeness | 99.34% | 99.34% |
| findings | 2 874 | **2 871** |
| QDI | 6 723.65 (66.39 per thousand lines) | **6 726.93 (65.93 per thousand lines)** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 29 008 / 29 495 = 98.35% | 29 346 / 29 836 = 98.36% |
| FIELD attribute access | 25 086 / 25 086 = 100% | 25 421 / 25 421 = 100% |
| CALL method call | 19 100 / 19 100 = 100% | 19 336 / 19 336 = 100% |
| INHERIT inheritance | 1 124 / 1 130 = 99.47% | 1 124 / 1 130 = 99.47% |

The **51 new members** are the initializer blocks: they are members of their type now, so the size
and the complexity of a class count the code of its static maps. The **380 new edges** are the
calls of the method references, the closes of the try blocks and the references of the narrowed
types. The **912 new references** are the same things seen from the resolution side. The findings
went **down** by three: a class that calls one member more than before is no longer a middle man
(MIDDLE_MAN 38 to 35) and no longer a tradition breaker (TRADITION_BREAKER 244 to 241), while the
initializer blocks that are large enough to be a smell are found (LONG_METHOD 101 to 102,
INTENSIVE_COUPLING 2 to 3, DIVERGENT_CHANGE 92 to 93). The QDI rose by 3.28 while its share per
thousand lines **fell** from 66.39 to 65.93: the initializer blocks add 768 lines to the model, and
the denominator grew faster than the numerator.

The figures of the paragraph above are the ones of the round that measured them: the same corpus
measures 74 811 references today with the fix turned off, and not the 74 821 of that round - the
frontend changes of the rounds between moved the count by ten references.

**The sixth round: the identity of a member.** The identity of a member was the name plus the number of its parameters, so every overload of one name and one arity was one member: the calls of such a set all landed on the member that was registered last, and the call that the solver reports as an ambiguity was lost altogether. The name of a member carries the types of its parameters now, and the overload a call reaches is decided by the types of the arguments. The same corpus was measured twice on the same machine, with the fix turned off and with the fix on:

| The whole package | With the fix off | With the fix on |
|---|---|---|
| members of the model | 11 441 | **11 441** |
| edges of the model | 49 116 | **49 310** |
| references in total | 75 723 | **77 927** |
| unresolved | 496 | 496 |
| completeness | 99.34% | **99.36%** |
| findings | 2 871 | **2 871** |
| QDI | 6726.93 (65.93 per thousand lines) | **6734.94 (66.01 per thousand lines)** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 29 346 / 29 836 = 98.36% | 30 448 / 30 938 = 98.42% |
| FIELD attribute access | 25 421 / 25 421 = 100% | 25 421 / 25 421 = 100% |
| CALL method call | 19 336 / 19 336 = 100% | 20 438 / 20 438 = 100% |
| INHERIT inheritance | 1 124 / 1 130 = 99.47% | 1 124 / 1 130 = 99.47% |

The **194 new edges** are the calls that the ambiguity used to swallow: the symbol solver reports a call that fits two overloads as an ambiguity, and the frontend drops it; the arguments of the call say which overload it is, so the call is an edge now. The **2 204 new references** are the same calls seen from the resolution side (1 102 of them) and the type references they carry with them (1 102 more). The findings did not move as a number - 2 871 before and 2 871 after - but their composition did: the duplication criteria find fewer copies (DUPLICATED_CODE 280 to 272) and more internal duplication (SIGNIFICANT_INTERNAL_DUPLICATION 117 to 121), the speculative generality rises with the members that are used now (95 to 99), and the divergent change rises with the classes that reach one more type (93 to 94).

The measurement was repeated three times: the references, the findings and the QDI are the same in every run, and three edges out of 49 310 still differ - the calls whose arguments fit more than one overload. Before the round the model held **538 members whose name collided** (286 names); it holds none now.

**The seventh round: the receiver that nobody hands over.** A JavaScript source writes no type for a parameter, and the type of a parameter was taken from the call sites that fill it: a method that nobody calls has no call site, so its parameters had no type and the calls that its body makes on them were lost. The type of a parameter comes from the members that are called on it now, when no call site fills it - only the types that the file can name are candidates, and only one candidate may survive. The shapes program of the audit is the same program in nine languages, and the column of JavaScript was the column that differed from Java the most in the two measures that count the calls a method makes:

| The shapes program | With the fix off | With the fix on |
|---|---|---|
| `EXTERNAL_CALLS` of `App.use` in JavaScript | 0 | **2** |
| `EXTERNAL_TYPES` of `App.use` in JavaScript | 0 | **2** |
| the calls of the model in JavaScript | 3 | **5** |
| the measures that differ from Java in JavaScript | 69 | **49** |

The eight other languages read 2 on the two measures, and JavaScript reads 2 as well now. The twenty measures that moved follow from the two calls that were lost: the coupling of `App` (`CBO` 0 to 2, `FANOUT` 0 to 2, `RFC` 0 to 2, `INDIRECT_DEPS` 0 to 2), the fan in and the callers of the two types that are called (`Contract` and `Counter`: `CBO` 0 to 1, `FANIN` 0 to 1 and 1 to 2, `CLIENT_CLASSES` 0 to 1, `AFFECTED_CALLERS` 0 to 1, and `UNUSED_MEMBERS` 1 to 0 - the members that are used now are not unused), the calls of the model (3 to 5) and the type dependencies of the system (3 to 5).

The same real project was measured twice on the same machine with the fix turned off and with the fix on (an npm library, 109 files):

| The whole project | With the fix off | With the fix on |
|---|---|---|
| members of the model | 500 | 500 |
| edges of the model | 1 384 | 1 384 |
| references in total | 1 958 | **1 960** |
| unresolved | 1 | 1 |
| completeness | 99.95% | 99.95% |
| findings | 266 | 266 |
| QDI | 560.03 (51.48 per thousand lines) | 560.03 (51.48 per thousand lines) |

That project moves little: its methods are called, so the type of their parameters was known already. The two references that are new belong to the parameters that nobody fills - and the fact that **no edge and no finding moves** is the point of the round: a receiver is only taken when one type of the file can hold it, so a receiver that is guessed wrongly would have added edges and findings.

threshold solves, it is a problem of the meaning: what `NPA` means depends on the language, so
the criterion has to be **calibrated per language**, and it takes the **known right answers** (F3)
to say which band is "too much exposed state".

**The eighth round: the optional chain and the names that a destructuring binds.** Two constructs of
TypeScript and JavaScript were not read at all. The **optional chain** `?.` stops the path when the
receiver is null or undefined, so `a?.b()` runs only when `a` is there - it opens a path of its own,
the same way the `??` operator does - but it was not a decision point, so the complexity of a member
that uses it was too small. A **destructuring** (`const { first, second } = source`) binds several
names at once, and the frontend accepted only a declaration whose name was an identifier, so the whole
declaration was skipped: the names it binds were nowhere in the model - neither the globals of the
file scope nor their type, and the accesses that the members reading them make were lost as well.

The same real project was measured twice on the same machine with the fix turned off and with the fix
on (an npm library, 109 files):

| The whole project | With the fix off | With the fix on |
|---|---|---|
| the complexity of all the members | 4 223 | **4 304** |
| the members whose complexity moved | - | **35** |
| edges of the model | 1 384 | **1 385** |
| the global references | 117 | **118** |
| references in total | 1 960 | **1 961** |
| unresolved | 1 | 1 |
| completeness | 99.95% | 99.95% |
| findings | 266 | **268** |
| QDI | 560.03 (51.48 per thousand lines) | **564.17** (51.86 per thousand lines) |

The 81 decision points that the optional chain adds are the paths that the source really opens: a
member that reads `a?.b` reads it only when `a` is there, and a complexity that does not count that
path says the member has one way to go when it has two. The two findings that are new and the four
points of the QDI come from the destructuring: the names that it binds are globals of the file scope
now, and the member that reads them reaches them.

**The ninth round: the same two constructs in ArkTS.** ArkTS is a branch of TypeScript, and its
extractor is a script of its own, so the two constructs that the round before closed for
TypeScript and JavaScript were still open in it: the optional chain was not a decision
point, and a destructuring bound no name at all. The corpus of the round is a **TypeScript**
one this time - the sources of rxjs (251 files), which the frontend of ArkTS reads because
it reads `.ts` files as well as `.ets` files. The same corpus was measured with the fix
turned off and with the fix on, on the same machine, with the only difference being the
state of the code:

| The whole project, read by the frontend of ArkTS | With the fix off | With the fix on |
|---|---|---|
| the complexity of all the members | 1 585 | **1 648** |
| the members whose complexity moved | - | **35** |
| edges of the model | 1 957 | **1 971** |
| the global references | 72 | **86** |
| references in total | 2 301 | **2 315** |
| unresolved | 112 | 112 |
| findings | 120 | 120 |
| QDI | 252.68 | **253.66** |

The findings do not move: the fourteen global references that are new are the names that a
destructuring binds, and no criterion of the corpus counts them. The complexity of 35 members
does move, and every one of those members has a path that the source opens and that the
measure did not count.

The same corpus read by the frontend of TypeScript moves as well, and by more: the references
go from 2 807 to **2 811**, the edges from 2 427 to **2 431**, the findings from 134 to **137**,
the QDI from 273.99 to **282.53** (37.95 to 39.14 per thousand lines) and the complexity of all
the members from 1 799 to **1 886** (45 members move).

**The tenth round: the data class of Python.** A data class is a class that the decorator of
the standard library builds: the annotated names of the class body are the attributes of
its instances, and the decorator builds the constructor that takes them. The frontend read
the names of the class body as the attributes of the class itself and modelled no
constructor at all, so the number of the attributes, the number of the attributes that
belong to the class, the number of the members and the types of the parameters of the
constructor were all wrong.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier
rounds measured - and it was measured twice on the same machine, with the only difference
being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | 9 220 |
| the members of the model | 65 867 | **65 960** |
| the attributes of the types | 15 936 | 15 936 |
| the attributes that belong to the class | 7 508 | **6 967** |
| the complexity of all the members | 215 411 | **215 597** |
| edges of the model | 224 674 | **224 946** |
| the type references | 4 103 | **4 159** |
| references in total | 328 356 | **328 412** |
| unresolved | 1 972 | 1 972 |
| findings | 20 509 | **20 566** |
| the exposed state criterion | 173 | **171** |
| QDI | 44 517.20 | **44 581.17** |

The members that are new are the constructors that the decorator builds (93 of them), and
the attributes that move are the 541 fields that the decorator makes the attributes of the
instances. The exposed state criterion reports two types less, for a data class holds one
method more than it did (the constructor that the decorator builds) and the criterion wants
a type with at most two methods. The threshold of the language is still 6, and the
calibration of the section 12.7 is the one of today.

**The eleventh round: the type annotations of Python.** An annotation may be written as a string
(order: "Order"), may name several types at once (Union[Order, Customer]) and may name a
type variable (T = TypeVar("T", bound=Order)). The frontend read the annotation as one name
and took the first argument of a subscript: the annotation that was written as a string named
no type at all, the union named the order and not the customer, and the type variable named the
variable and not the type it is bound to. The types that an annotation names are the
dependencies of the code that carries it, so the coupling of a type and the completeness of the
model were both short.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier
rounds measured - and it was measured twice on the same machine, with the only difference
being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 15 936 | **15 936** |
| the attributes that belong to the class | 6 967 | **6 967** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 224 946 | **225 296** |
| the type references | 4 159 | **4 617** |
| references in total | 328 412 | **328 887** |
| unresolved | 1 972 | 1 972 |
| findings | 20 566 | **20 567** |
| the exposed state criterion | 171 | **171** |
| QDI | 44581.17 | **44586.03** |

The **458 new type references** are the types that the annotations name besides the first one:
the second type of a union, the type arguments of a subscript, and the type that a type variable
is bound to. The **350 new edges** are the same dependencies seen from the model, and the lines
of the code do not move: an annotation names a type, it does not write one.

The **gaps of the model do not move either**: the type that an annotation names is a type of the
project, and the member that the annotation names is a member of the model already, so the
completeness of the model stays at **99.40**.

The corpus found a defect in the first version of the fix, and the defect was fixed in the same
round. The quotes of an annotation were stripped in `cleanAnnotation`, and the resolver uses that
helper to look up every name it meets - the name of an expression as well. The receiver of the
call `'a'.format()` is a string, and the first version of the fix took it for the class `a` of the
project whenever the project holds a class of that name: the standard library holds one (`class a`
of `pyclbr_input.py`, `class K` of `picklecommon.py`), and the member that the string itself holds
was then reported as missing from the model. The quotes are now stripped where an annotation is
read (`resolveProjectType`, `PythonResolver.java:4880-4963`) and not where a name of an expression
is looked up; the regression test `aLiteralThatIsAReceiverIsNotAType` (1 case) fails with the
defect and is green without it.

**The twelfth round: the name `Self` in Python.** A class may write that a member holds or returns the class
itself: `def copy(self) -> Self` says that the copy is an object of the class that holds the method (PEP 673).
The frontend read the annotation as the name of a type: the name comes from `typing`, and the name `Self` names
no type there, so the annotation named nothing at all - the method returned nothing, and the member that holds
the object had no type.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured -
and it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 15 936 | **15 936** |
| the attributes that belong to the class | 6 967 | **6 967** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 225 296 | **225 331** |
| the type references | 4 617 | **4 642** |
| references in total | 328 887 | **328 968** |
| unresolved | 1 972 | 1 972 |
| findings | 20 567 | **20 568** |
| the exposed state criterion | 171 | **171** |
| QDI | 44586.03 | **44587.83** |

The **25 new type references** are the classes that the name stands for: every member of the corpus that
returns its own class says so now, and the type of what it returns is a fact of the model. The **81 new
references** are the same truth seen from the members that read the object that comes back: a read of a field of
that object is a read of the data of the class, and a call on it is a call on it. The **35 new edges** are
the same dependencies seen from the model, and the lines of the code do not move: the name says what a member
returns, it does not write one.

**The gaps of the model do not move**: the class that the name stands for is a class of the project, and the
member that holds the annotation is a member of the model already, so the completeness of the model stays at
**99.40**.

The name is read where the annotation stands, and that is why the order of the checks matters. A name that comes
from a module outside the project names no type of the project - and the name `Self` comes from `typing` - but
the name says the class that holds the annotation, and there the class is known. The frontend asks for that class
before it decides that the annotation names a type of another module (`selfType`, `PythonResolver.java:4445-4464`;
`resolveProjectType`, `:4901-5019`), and the class body is the place where the name has a meaning: the attribute
of a class and the parameter of its constructor are read with the class that holds them.

**The thirteenth round: the attribute that the class never writes.** A class may read an attribute that it never
writes: the machinery of a framework, a helper that builds the class, or a base class that the model does not hold
writes it at run time. The frontend made a field only of the attributes that the source writes, so the read of
such an attribute was reported as a gap of the model, although the class holds the attribute all the same: the
number of the attributes of the types was too small, and the completeness of the model was too low.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and
it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 15 936 | **16 016** |
| the attributes that belong to the class | 6 967 | **6 967** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 225 331 | **225 592** |
| the type references | 4 642 | **4 642** |
| references in total | 328 968 | **328 968** |
| unresolved | 1 972 | 1 610 |
| findings | 20 568 | **20 566** |
| the exposed state criterion | 171 | **171** |
| QDI | 44587.83 | **44585.39** |

The **362 gaps that are closed** are the reads of the attributes that the class never writes: the model holds
them now, and the read is the read of the attribute of the class. The **80 new attributes** are the same
thing seen from the classes: the number of the attributes of the types grows by that much, and the lines of the
code do not move - an attribute that is read and never written is written by something the source does not show.

**The gaps that are left are not the gaps of the own class**: the read of an attribute of another object is still
a gap of the model, and the completeness of the model stays at **99.51**.

The read of an attribute of the own class is the one that the class holds all the same, so the frontend reads it
there and there it creates the attribute (`readsOwnAttribute`, `PythonFrontend.java:2008-2029`, `:2054-2076`). The
read of an attribute of another object is another thing: the model holds no such attribute, and the frontend says
that the name is not one of the attributes of the project and not that anything is wrong.

**The fourteenth round: the typed dictionary of the standard library.** Python has a dictionary
that carries the types of its keys: `class Movie(TypedDict)` is a dictionary at run time, and the annotated
names of its body are the keys it holds. The frontend did not read it: the fields of such a class were recorded
as static class attributes, and the base of the class was looked up in the project, where the class
`typing.TypedDict` is not a class at all - the standard library builds it with a factory - so the base was
reported as a gap of the model, and the number of the attributes that belong to the class was too large.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and
it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 16 016 | **16 016** |
| the attributes that belong to the class | 6 967 | **6 944** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 225 592 | **225 592** |
| the type references | 4 642 | **4 642** |
| references in total | 328 968 | **328 967** |
| unresolved | 1 610 | 1 609 |
| findings | 20 566 | **20 566** |
| the exposed state criterion | 171 | **171** |
| QDI | 44585.39 | **44585.39** |

The **one gap that is closed** is the base of a typed dictionary: the class derives from the dictionary of
the language, and a base class that the model does not hold is not a gap in it. The **-23
attributes that belong to the class** are the same thing seen from the classes: the fields of a typed dictionary
are the attributes of its instances and not the attributes of the class itself, so the number of the attributes
that belong to the class drops by that much, while the number of the attributes of the types stays where it was.

The lines of the code do not move: a typed dictionary has no constructor of its own, and the factory of the
standard library builds the class.

**The fifteenth round: the name that a body binds.** A body binds the names it uses: a loop binds the name of
its target, a comprehension binds the name of its generator, and a lambda binds the names of its parameters. The
extractor read the body of the loop and the body of the comprehension and the body of the lambda, but it read
neither the target of the loop nor the target of the generator, and it recorded neither the parameters of the
lambda: the names the body binds were not in the scope of the member that holds the body. The frontend looked such a
name up among the classes of the project, and a class of the project that carries the same simple name is a
different class: the call of a member that the class does not hold was reported as a gap of the model, and the
member that the class does hold was linked to a body that does not reach it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 16 016 | **16 016** |
| the attributes that belong to the class | 6 944 | **6 944** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 225 592 | **225 521** |
| the type references | 4 642 | **4 642** |
| references in total | 328 967 | **328 765** |
| unresolved | 1 609 | 1 574 |
| findings | 20 566 | **20 564** |
| the exposed state criterion | 171 | **171** |
| QDI | 44585.39 | **44577.39** |

The **35 gaps that are closed** are the calls and the reads that a body makes on a name of its own: the model
holds no type for such a name, and a call that reaches nothing the model holds is a limit of the language and not a
gap in the model. The **71 edges that are gone** are the wrong ones: the member of a class that the project
holds was linked to a body that does not reach it, and the read of an attribute of the class was an access of that
attribute.

The lines of the code do not move: a body binds a name, and the name is a name of the body.

**The sixteenth round: the name that a definition binds.** A body may declare a class or a function of its own, and
the declaration binds its name in the body that holds it: "class Inner: ..." binds the name "Inner" there, and so
does "def helper(): ...". The extractor read the body of a member and walked past the definition that the body
declares: the name that the definition binds was not in the scope of the body. The frontend looked such a name up
among the classes of the project, and a class of the project that carries the same simple name is a different class:
the member that the body holds was reported as a gap of the model, and the member that the class of the project holds
was linked to a body that does not reach it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **65 960** |
| the attributes of the types | 16 016 | **15 996** |
| the attributes that belong to the class | 6 944 | **6 944** |
| the complexity of all the members | 215 597 | **215 597** |
| edges of the model | 225 521 | **225 365** |
| the type references | 4 642 | **4 642** |
| references in total | 328 765 | **327 897** |
| unresolved | 1 574 | 1 210 |
| findings | 20 564 | **20 559** |
| the exposed state criterion | 171 | **171** |
| QDI | 44577.39 | **44555.19** |

The **364 gaps that are closed** are the calls and the reads that a body makes on the name of a definition of
its own: the model holds no type for that name, and a call that reaches nothing the model holds is a limit of the
language and not a gap in the model. **The references that fall away with them** are of the same kind: a reference
that reaches nothing the model holds is not a reference of the model. The **156 edges that are gone** are the
wrong ones: the member of a class of the project was linked to a body that does not reach it, and the reference to
the class was a reference to a class that the body does not reach.

The lines of the code do not move: a definition binds a name, and the name is a name of the body.

**The seventeenth round: the definition that a body declares is a member.** A body may declare a function of its
own, and the declaration is a member of the model: the name of that member carries the name of the member that
holds it, so the definition "add_line" of the body of "total" is the member "total.add_line" of the class. The
extractor read the body of a member and walked past the definition that the body declares, so the body of the
definition was never walked: the calls, the reads and the decisions of it were nowhere in the model. The standard
library of Python 3.15 holds **7 621** definitions of that kind, and their bodies carry **16 758** calls: the model
held none of those bodies, so none of those calls was in the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **9 220** |
| the members of the model | 65 960 | **73 616** |
| the attributes of the types | 15 996 | **16 007** |
| the attributes that belong to the class | 6 944 | **6 944** |
| the complexity of all the members | 215 597 | **238 560** |
| the lines of code | 804 825 | **803 985** |
| edges of the model | 225 365 | **233 934** |
| the type references | 4 642 | **4 804** |
| references in total | 327 897 | **341 503** |
| unresolved | 1 210 | 1 275 |
| findings | 20 559 | **21 157** |
| the exposed state criterion | 171 | **170** |
| QDI | 44555.19 | **46393.34** |

The **members of the model** grow by the definitions that the bodies declare: every definition of a body is a member
now, and the name of that member carries the name of the member that holds it. The **complexity** grows with them:
the decisions of a definition are counted once, in the definition and not in the member that holds it. The
**references** grow by the calls and the reads that the bodies of the definitions make: they were nowhere in the
model before, and they are references of the model now.

The **lines of the code** fall by **840**: the lines of a definition belong to the definition and not to the member
that holds it, so every line is counted once - and a body may declare a definition of the same name twice, and the
model holds one member of that name, so the lines of the one it does not hold are in no member.

The **1 210 gaps that were there before are untouched**: the 65 that are new are the gaps of the bodies that
the round made visible - they stand inside a definition - and they are the same share as the gaps of the rest of
the corpus (65 of the 13 606 new references, against 1 210 of the 327 897 that were there before).

**The eighteenth round: the class that a body declares is a type.** A body may declare a class of its own, and the
declaration is a type of the model: the name of that type carries the name of the member that holds it, so the class
"Line" that the body of "total" declares is the type "Order.total.Line". The extractor walked past the class that a
body declares, so the class was nowhere in the model: the members of it, the calls of them and the complexity of them
were all lost. The standard library of Python 3.15 holds **6 486** classes of that kind, and their bodies carry
**4 941** methods and **4 038** calls: the model held none of them, so none of those calls was in the model.
The model holds **6 190** of them as types: the source holds **6 486** classes in the body of a function and
**36** more in a class that a body declares, and **332** of them carry a name that another class of the same body
carries, which the model holds as one type.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 9 220 | **15 410** |
| the members of the model | 73 616 | **78 851** |
| the attributes of the types | 16 007 | **20 325** |
| the attributes that belong to the class | 6 944 | **9 517** |
| the complexity of all the members | 238 560 | **250 562** |
| the lines of code | 803 985 | **790 439** |
| edges of the model | 233 934 | **247 864** |
| the type references | 4 804 | **12 203** |
| references in total | 341 503 | **362 879** |
| unresolved | 1 275 | 1 762 |
| findings | 21 157 | **23 814** |
| the exposed state criterion | 170 | **200** |
| QDI | 46393.34 | **53480.62** |

The **types of the model** grow by the classes that the bodies declare: every class of a body is a type now, and the
name of that type carries the name of the member that holds it. The **members** grow with them, because the methods of
such a class are members of it. The **references** grow by the calls and the reads that the bodies of those methods
make: they were nowhere in the model before, and they are references of the model now.

The **lines of the code** fall by **13 546**: the lines of a class belong to the class and not to the member that
holds it. A type carries no lines of its own, so the lines of a class body that no member of it holds are
counted nowhere — the same as for every other class of the project. Before this round those lines were counted
as the lines of the function that held the class, and they were not the lines of that function. The class bodies
of the standard library span **27 225** lines, their methods hold **13 885** of them, and **13 340** lines are the
bodies themselves.

**The nineteenth round: the base class of a class that a body declares is a name of that body.** A class that a body
declares may derive from another class, and the base class it names is a name of that body: the body may declare the
class itself, and the name may be a local variable of the body. The frontend looked the base class up among the classes
of the project, so a base class that the body binds - a parameter of the body, or a variable that the body holds - was
reported as a gap of the model, although the model holds no class for a local variable of a body.

The standard library of Python 3.15 holds **6 486** classes that a body declares, and their **4 359** bases are:
**3 172** of them are a plain name - **1 737** are a builtin of the language, **832** are a class that the same body
declares, **94** are a class of the module, **130** are a name that the body binds, and **379** name something else -
**658** are written with a module in front of them, **170** with the receiver, and **359** as an expression.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 325 | **20 319** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 247 864 | **247 869** |
| the type references | 12 203 | **12 203** |
| references in total | 362 879 | **362 737** |
| unresolved | 1 762 | 1 613 |
| findings | 23 814 | **23 791** |
| the exposed state criterion | 200 | **200** |
| QDI | 53480.62 | **53268.55** |

The **gaps** fall by **149**: 103 of them are the bases that the body binds - a name that a body binds is a local
variable of that body, and the model holds no class for it, so its absence from the model is not a gap in it - and 46 of
them are the calls and the reads that the bodies of the nested functions make.

The **path of a member** is a fact of the extractor now (`ast_dump.py:1344-1350`): the name of the class that owns the
member comes first, so the definition "helper" of the body of "run" of the class "Order" is the member
"Order.run.helper". The frontend had read the path from the name of the member and the name of its class, and a
member that the body of another member declares carried the wrong path: the class that the body of a nested function
declares was nowhere in the body that declares it, and the call of it was a gap of the model.

The **inheritance edges** fall by **19**: 363 of them are gone and 344 are new. 343 of the edges that are gone pointed
to the class of the project that carries the same name - in another module in 321 of them and in the same module in 22 -
and the class that the same body declares is a different class: those edges are now the edges to the class that the body
declares. 20 of them are gone without an edge in their place: the base is a name that the body binds, and the class of
the project that carries such a name is a different class as well. One edge stands where there was none.

**The twentieth round: the receiver of a call is the class that declares the method only when the method binds it.** A
method binds its receiver: the first parameter of the method is the receiver, and the class that declares the method
is the type of it. A method that binds no receiver - "def run(helper, value)" - leaves the name "self" free: the name
belongs to the body that holds the method, and the object it stands for is the one of that body. The frontend read the
receiver as the class that declares the method all the same, so the call of the free name was a gap of the model, and
the call of a name that the body binds was linked to a member of a class that does not hold it.

The standard library of Python 3.15 holds **1 229** gaps of the calls, and **90** of them stand in a method that binds
no receiver. The other **1 139** stand in a method that binds its receiver, and they are a different thing: the class
that holds them is a class that the standard library builds at run time ("type(name, (Mixin, TestCase), {...})"), so the
model does not hold it, and the member that the call names is a member of a class that the model holds elsewhere.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 319 | **20 318** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 247 869 | **247 949** |
| the type references | 12 203 | **12 203** |
| references in total | 362 737 | **362 768** |
| unresolved | 1 613 | 1 582 |
| findings | 23 791 | **23 801** |
| the exposed state criterion | 200 | **200** |
| QDI | 53268.55 | **53273.15** |

The **gaps** fall by **31** and the **references** rise by **31**: the calls whose receiver was a free name now reach
the member that the body holds, and the chain of a name is walked from the type of the scope, so a call whose owner
the frontend could not tell before is counted now.

The **scope of a member** is the member that holds its body: a class that a body declares stands in the body of that
member, and a definition that a body declares stands in it as well (`scopeOf`, PythonResolver.java:5078-5108). The
scope is found by the path the member stands at in the module (`pathOf`, :607-615), and the member that holds a class
that a body declares is held by the resolver (`indexHolders`, :516-546). The scope of a member that binds a receiver
is the class that declares it, and the scope of a member that binds none is the scope of the member that holds it
(`scopeType`, :5027-5053). The body of a class of the module is held by the module, and the model cannot say what the
free names of the module stand for.

The **call edges** go from 112 708 to **112 749**: 43 of them are new, and they are the calls of a class that a body
declares - the class "X" that the body of "test_store_attr_type_cache" declares calls the "assertEqual" of the class
the test derives from, and the model holds it now. 2 of them are gone, and they were the wrong edges: the class
"PersPickler" that the body of "dumps" declares holds the method "persistent_id(subself, obj)", which binds no
receiver, and the call of the free name "self.persistent_id" was linked to the method of the class itself - the class
called itself, and it does not.

The **attributes of the types** fall by **1**: the attribute that a method that binds no receiver writes on the
receiver is an attribute of the class of the scope now, and the class of the scope may hold it already.

**The twenty-first round: a class that is built at run time is put together with the classes it derives
from.** A class may be built at run time - "type(name, (Mixin, TestCase), {...})" or "types.new_class(name,
bases)" - and the class that comes out of it inherits from the classes the call names. The model holds no type for
such a class, so a call that its body makes named a member that no type of the model holds: the call was a gap of
the model.

The standard library of Python 3.15 holds **1 229** gaps of the calls, and **1 139** of them stand in a class that
is built at run time. The class of the mixin is a class of the project, and the class of the test that the mixin
is put together with is a class of the project as well, but the class that comes out of the call is neither: the
model holds no type for it, and the call "self.assertEqual(...)" of its body named a member that the model holds
elsewhere.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it
was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 318 | **20 318** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 247 949 | **248 826** |
| the type references | 12 203 | **12 203** |
| references in total | 362 768 | **362 852** |
| unresolved | 1 582 | 849 |
| findings | 23 801 | **23 801** |
| the exposed state criterion | 200 | **200** |
| QDI | 53273.15 | **53272.95** |

The **gaps** fall by **733** and the **references** rise by **84**: the calls that the classes that are built at run
time make reach the members of the classes they are put together with, and the extractor records the value that a
loop binds (`ast_dump.py:1697-1710`), so the receiver of a call on such a variable is a type of the project now
and the call is counted where the frontend could not place it before.

The **classes that are put together at run time** are held by the resolver beside the class itself
(`addRuntimeSibling`, PythonResolver.java:6891-6899). The frontend reads the tuple of the bases off the call that
builds the class (`linkRuntimeClasses`, PythonFrontend.java:1775-1831), the name of a base is looked up in the body
that binds it (`runtimeBases`, :1891-1939; `runtimeBase`, :1941-2011), and the value that a parameter holds when
the call site says nothing is a fact of the extractor now (`ast_dump.py:1348`, `:1355`), so
"def specialize(base=TestCase)" says what it says. The calls that a module makes are facts as well
(`ast_dump.py:3411`), for the call that builds the class often stands in a module and not in a member. A member is
looked up in the ancestors of the class that is put together (`runtimeAncestors`, PythonResolver.java:6909-6913;
`runtimeMembers`, :6952-6958).

The **call edges** go from 112 749 to **113 285**: 536 of them are new, and every one of them stands to a member of
"unittest.TestCase" - "assertEqual" 201 times, "assertRaises" 75, "assertIs" 53, "assertTrue" 28, "assertIsNone" 22,
"assertFalse" 18, "assertIn" and "assertNotIn" 16 each, "assertHasAttr" 16, "subTest" 15, "addCleanup" 9, "skipTest" 9,
"assertIsInstance" 9 and "fail" 6. The classes that hold them are the ones the standard library puts the mixins
together with: "test.test_importlib.FactoryTests" 73 of them, "test.test_concurrent_futures.ProcessPoolExecutorTest"
39, "PEP3147Tests" 29 and "AnyDBMTestCase" 28. **Not one edge of the corpus is gone**, and the 341 new reference
edges stand to "unittest.TestCase" as well.

**The twenty-second round: the class that is built at run time carries its ancestors, and the tuple of the
bases is read place by place.** A class may be built at run time - "type(name, (Mixin, TestCase), {...})" or
"types.new_class(name, bases)" - and the class that comes out of it inherits from the classes the call names.
Two things were still wrong about it, and the standard library showed both of them.

The first one is the ancestors. The class that comes out of the call has the bases in its method resolution
order, and the ancestors of a base are in it as well: a mixin that derives from another mixin has that
ancestor in the method resolution order of the class that comes out of the call. The resolver held the classes
that are put together with each other beside the class itself, so the body of the ancestor reached nothing.
The standard library of Python 3.15 holds **97** calls of such a body, and every one of them was a gap of the
model.

The second one is the tuple of the bases. The bases are written as a tuple, and every place of the tuple holds
one class. A helper that is called with several classes gives its parameter one class at a time, and those
classes are the bases of classes that are built one after the other: they are not the bases of one class, and
they are not put together with each other. A body may write a name down more than once as well: the helper of
the standard library that builds the class of the tests writes "base = unittest.TestCase" down and writes
"base = base[kind]" down as well, and the frontend that reads only the last value holds no class for the
second place of the tuple. The frontend read the tuple as one list of classes and put every one of them
together with every other one, so the classes of one place were put together with each other: the model held
relations that are not there. The validator of the abstract methods of "test/test_collections.py" is called
with seventeen different classes, and the model held **272** relations between the seventeen of them.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured -
and it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 318 | **20 318** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 248 826 | **248 998** |
| the type references | 12 203 | **12 203** |
| references in total | 362 852 | **362 868** |
| unresolved | 849 | 752 |
| findings | 23 801 | **23 801** |
| the exposed state criterion | 200 | **200** |
| QDI | 53272.95 | **53272.95** |

The **gaps** fall by **97** and the **references** rise by **16**: the calls that the ancestors of the mixins
make now reach the members of the class the mixin is put together with. Every one of the 97 gaps is a call of
a body of the tests of the standard library, and not one gap of the corpus is new.

The **ancestors** carry the relation with them ("addRuntimeSibling", PythonResolver.java:6896-6925): the
classes that are put together at run time are put together with the ancestors of the class as well, for the
class that comes out of the call has them in its method resolution order.

The **tuple of the bases** is read place by place ("linkRuntimeClasses", PythonFrontend.java:1790-1851;
`runtimeBases`, :1907-1946; `combine`, :1950-1987; `runtimeBase`, :1998-2069;
`parameterValues`, :2120-2166): the classes that may stand in the same place are the alternatives of
that place, and the classes of two places are put together with each other. A name that the body writes down
more than once is read every time ("writtenValues", :2071-2118), and the helper of the standard library holds
the class of the tests in the second place of the tuple again.

The **edges of the calls** go from 113 285 to **113 383**: 98 of them are new, and every one of them stands to
a member of "unittest.TestCase" - "assertEqual" 26 times, "assertRaises" 22, "assertIsNone" 9, "assertGreater"
7, "skipTest" 5, "assertIn" 5, "assertIsNotNone" 4, "assertHasAttr" 4, "assertIsSubclass" 3, "assertIs" 2,
"addCleanup" 2, "assertWarns" 2, and one each of "__init__", "addClassCleanup", "assertFalse",
"assertIsInstance", "assertTrue" and "enterContext". The reference edges go from 57 833 to **57 907**. **Not
one edge of the corpus is gone**, and the one wrong edge that the flat reading of the tuple had drawn - the
call "f.close()" of the test of the standard library standing to the "close" of the class "Coroutine", which
is no relation of any two classes of the corpus - is gone as well.

**The twenty-third round: the metadata that the data model of Python writes on the objects was a gap of the model.** The interpreter writes metadata on the objects: the annotations, the slots, the weak reference and the abstract methods of a class, the type parameters and the bases the class was built with, the code, the globals, the defaults and the closure of a function, and the code and the frame of a generator. The project does not write them down, so the model holds no attribute for them, and the frontend reported every reading of them as a gap of the model.

The standard library of Python 3.15 holds **281** gaps of the attributes, and **106** of them are of this kind: the metadata of a class in **79** of them ("__annotations__" 20, "__type_params__" 15, "__abstractmethods__" 12, "__slots__" 9, "__weakref__" 9, "__parameters__" 6, "__static_attributes__" 6, "__orig_bases__" 2), the metadata of a function in **21** ("__code__" 4, "__globals__" 4, "__objclass__" 4, "__defaults__" 3, "__kwdefaults__" 3, "__closure__" 2, "__func__" 1) and the metadata of a generator in **6** ("gi_code" 2, "gi_frame" 2, "cr_frame" 2).

There is one fact of the language behind these numbers. A reading of an attribute is a gap only when the frontend knows what the owner is: a body that reads "Shape.__annotations__" knows the owner, for "Shape" is a class of the project, and a body that reads "given.__code__" knows nothing about "given" unless the call site hands over an object of the project. The sample of the regression test says so: the helper of the sample is called with an object of the project ("read(callback)"), and the reading of a helper that nobody calls is no gap at all - not because the model holds the attribute, but because the frontend never learned what the owner is.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 318 | **20 310** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 248 998 | **248 989** |
| the type references | 12 203 | **12 203** |
| references in total | 362 868 | **362 987** |
| unresolved | 752 | 646 |
| findings | 23 801 | **23 806** |
| the exposed state criterion | 200 | **200** |
| QDI | 53272.95 | **53291.47** |

The **gaps** fall by **106** and the **references** rise by **119**: the reading of the metadata of the language is a reference now, and it is counted as resolved. The gaps of the attributes go from 281 to **175**, and the probe that names every gap of the corpus says the same thing: **104** places are closed and not one gap is new. (The two counts differ because the probe names a place by the kind, the file, the line and the symbol, and two gaps of "pydoc.py" stand on one line each.)

The **edges of the attributes** go from 45 583 to **45 574**: the nine that are gone are the ones that stood to the metadata of the language - the annotations of a class, the type parameters of a class, the code and the state of a generator and the annotation of a function - and not one is new. The **attributes of the types** fall by **8**: seven types held an attribute that the model had made for them, for the class read its own metadata and the frontend made a field for it so that the access could stand on something. The language writes that metadata, so the model holds no field for it now, and the access stands on the type itself.

The **findings** go from 23 801 to **23 806**: the data classes are 999 and not 1000, the feature envy is 128 and not 121, and the middle men are 487 and not 488.

The **fix** is three sets in the resolver ("CLASS_ATTRIBUTES", PythonResolver.java:6664; "FUNCTION_ATTRIBUTES", :6686; "GENERATOR_ATTRIBUTES", :6698) and one line in "isBuiltinAttributeOf" (:6743): the attributes that the language writes are answered as the attributes that were known before were answered. The regression test is PythonDataModelAttributeTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The twenty-fourth round: the members that a decorator copies onto the class it decorates were no members of that class.** A decorator may copy the members of a class onto the class it decorates: "add_configure_tests(StandardOptionsTests)" writes the members of the class it names onto the class it decorates. The class that is decorated holds those members at run time, and the body of a member that is copied runs on the class that is decorated: the member it calls is the one of that class, and the model held no member for it.

The standard library of Python 3.15 holds **368** gaps of the calls, and **154** of them are of this kind: the name "create" 64 times, "checkParam" 19, "checkColorParam" 15, "checkPixelsParam" 10, "checkInvalidParam" 7, "assertEqual" 5, "checkBooleanParam" 5, "checkEnumParam" 5, "checkReliefParam" 5, "checkImageParam" 4, "checkIntegerParam" 4, "checkParams" 4, "checkCommandParam" 3, "checkVariableParam" 2, "assertIsInstance" 1 and "checkCursorParam" 1. The mixins of the tests of tkinter are the ones that are copied: "test/test_tkinter/widget_tests.py" holds the class "PixelOptionsTests" and the class "StandardOptionsTests", and their bodies call "self.create()" and "self.checkParam(...)" - the members of the class that holds the tests, and not of the mixin.

There is one fact of the language behind the numbers, and it is the reason why the frontend cannot know it on its own. A decorator is a function that is given the class it decorates, and it may do whatever it likes with it. The frontend cannot say what a decorator does unless the body of the decorator says it: the body of "add_configure_tests" writes a member that it reads from the class it is given onto the class the decorator is given, and the frontend reads that much of the body.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code:

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 310 | **20 310** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 248 989 | **249 118** |
| the type references | 12 203 | **12 203** |
| references in total | 362 987 | **362 987** |
| unresolved | 646 | 492 |
| findings | 23 806 | **23 807** |
| the exposed state criterion | 200 | **200** |
| QDI | 53291.47 | **53292.48** |

The **gaps** fall by **154** and the **references** stay the same: the calls that the bodies of the mixins make were references of the model that the model held no member for, and they are references the model holds now. The probe that names every gap of the corpus says the same thing: **154** places are closed and not one gap is new.

The **edges of the calls** go from 113 383 to **113 450**: the 67 that are new stand from the bodies of the mixins to the members of the class that holds them, and not one edge of the corpus is gone. The other 87 gaps that are closed draw no edge: several classes hold the member, and the frontend cannot say which one the call reaches - a wrong edge is worse than no edge.

The **fix** is two facts of the extractor and one step of the frontend: the calls that the decorators of a class are ("decorator_calls", ast_dump.py:1195) and the parameter whose members a function copies onto the object it is given ("copies_members", :1217), and the frontend that puts the class that a decorator names together with the class the decorator decorates ("linkCopiedClasses", PythonFrontend.java:1843; "linkCopiedClass", :1882; "decoratorFunction", PythonResolver.java:991). The regression test is PythonCopiedMemberTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The twenty-fifth round: the metadata that the machinery of the standard library writes on a class was a gap of the model.** The decorator of the data classes writes the fields of the class and the parameters of it on it, and it writes the names of the fields that the pattern matching of the language uses on it. The factory of the typed dictionaries writes the keys that are required and the keys that are optional on it, and the marker of typing writes its marker on the class it decorates. The project writes none of them down, so the model held no attribute for them, and every read of one of them was a gap of the model.

The standard library of Python 3.15 holds **175** gaps of the attributes, and **22** of them are of this kind: the names of the pattern matching "__match_args__" 5 times, the keys of the typed dictionary "__total__" 3, "__optional_keys__" 3 and "__required_keys__" 3, the marker of typing "__no_type_check__" 3, the parameters of the data class "__dataclass_params__" 2, the map of the members of the enum "__members__" 2, and the fields of the data class "__dataclass_fields__" 1.

There are facts of the language behind the numbers. The decorator of the data classes builds the class at run time and writes what it built on it: "__dataclass_fields__" holds the fields of the class and "__dataclass_params__" holds the parameters the decorator was given. It writes the names of the fields that the pattern matching of the language uses ("__match_args__") as well, unless it is told not to ("@dataclass(match_args=False)"), and then the class holds none of them. The factory of the typed dictionaries builds the class as well, and writes on it the keys that are required ("__required_keys__"), the keys that are optional ("__optional_keys__") and whether every key is required ("__total__"). The marker of typing ("@no_type_check") writes its marker ("__no_type_check__") on the class it decorates and on the members of it. The machinery of the enum writes the map of the members of the class ("__members__") on it.

One rule holds all of them: the lookup of an attribute walks the classes that the class derives from, so a class that derives from a class of that kind holds the metadata of it all the same. The base class may be written with the type arguments of the generic type - "class B(A[int])" derives from the class "A" - and the class it names is the one the metadata comes from. A class that a body declares is a class of the project all the same, and the frontend looks for it among the classes of the body that holds it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 310 | **20 310** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 118 | **249 118** |
| the type references | 12 203 | **12 203** |
| references in total | 362 987 | **363 052** |
| unresolved | 492 | **470** |
| findings | 23 807 | **23 814** |
| the exposed state criterion | 200 | **200** |
| QDI | 53292.48 | **53314.44** |

The **gaps** fall by **22** and the **references** go from 362 987 to **363 052**. The 22 reads of the metadata that were gaps are references the model holds now. The other 65 were not counted at all before: a class that has an ancestor the model does not hold may have the attribute of that ancestor, so the frontend said nothing about the read - and the machinery writes the metadata on the class itself, so the frontend knows better now and counts the read as one it resolved. The probe that names every gap of the corpus says the same thing: **22** places are closed and not one gap is new.

The **edges** of the model stay at 249 118: not one edge of the corpus is gone and not one is new. The machinery writes the metadata on the class at run time, and the model holds no attribute for it, so the reads of it draw no edge. They are recorded as the data accesses they are all the same, and that is what moves the findings: the envy of a method goes from 128 to **134** and the coupling from 134 to **135**.

The **fix** is four facts of the extractor and one step of the frontend: the kind of every class ("dataClass", "typedDict", "matchArgs" and "noTypeCheck", ast_dump.py:1228; "disables_match_args", :990; "is_no_type_check", :1011), and the frontend that marks the classes of those kinds and the classes that derive from them ("linkMachineryTypes", PythonFrontend.java:922; "baseTypeOf", :996; "markDataClassType", PythonResolver.java:6868; "markTypedDictType", :6892; "markMatchArgType", :6913; "markNoTypeCheckType", :6938). The regression test is PythonMachineryMetadataTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The twenty-sixth round: the class that the source reaches through another class was no class of the model.** A class may declare another class inside itself, and a class that takes such a class as its base names it through the class that declares it: "class Order(Holder.Inner)". The model held no class for the name, and the base of the class was a gap of the model. A class may also be built at run time, and the class that comes out of it holds the attributes of the classes it is put together with: the mixin holds the attribute "executor_type", and the body of the class that is put together with the mixin reads it. The model held the attribute of the mixin, but the body of the class reached nothing, and the read was a gap of the model.

The standard library of Python 3.15 holds **470** gaps, and **32** of them are of this kind: the base class that is named through the class that declares it "Test.LoggingTestCase" 11 times, and the attribute of a class that is put together with another class at run time "executor_type" 21 times.

There are facts of the language behind the numbers. A class that declares a class inside itself makes that class a class of the project, and the name of the class carries the name of the class that declares it: the model holds it under the name "Outer.Inner", and a class that takes it as its base reaches it. A class that is built at run time - "type(name, (Mixin, TestCase), {...})" - has the bases in its method resolution order, and the class that comes out of it holds the attributes of the mixin it is put together with: the body of the class of the tests reads "self.executor_type", and the mixin holds it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 310 | **20 301** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 118 | **249 152** |
| the type references | 12 203 | **12 203** |
| references in total | 363 052 | **363 085** |
| unresolved | 470 | **438** |
| findings | 23 814 | **23 838** |
| the exposed state criterion | 200 | **200** |
| QDI | 53314.44 | **53362.12** |

The **gaps** fall by **32** and the **references** go from 363 052 to **363 085**. The 32 bases and reads that were gaps are references the model holds now. The probe that names every gap of the corpus says the same thing: **32** places are closed and not one gap is new.

The **edges** of the model go from 249 118 to **249 152**. The 26 edges that are gone stood at attributes that the model had made up for the class itself - the attribute "executor" of the class of the tests of the standard library is the attribute of the mixin, and the attribute "OPTIONS" of the class of the tests of tkinter is the attribute of the class it is put together with - and the 26 edges that are new stand at the attribute where it is declared. The 34 edges that are new besides those are the ones the class that another class declares brings with it: 11 of them are the inheritance of that class ("Foo -> Test.LoggingTestCase"), 18 of them are the calls that the chain of the base reaches ("unittest.TestCase.run", "unittest.TestCase.fail" and "unittest.TestCase.subTest") and 5 of them are the references to the base class.

The **fix** is two lookups of the resolver and two steps of the frontend: the base class that is named through the class that declares it ("nestedBaseType", PythonResolver.java:3923), the attribute of the classes that a class is put together with at run time ("runtimeFields", :7357), and the frontend that counts such a reference and draws no edge for it (PythonFrontend.java:2922 and :3299). The regression test is PythonIndirectClassTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The twenty-seventh round: the attributes that a factory gives to the class it builds at run time were gaps of the model.** A factory may build a class at run time and give it attributes: "setattr(cls, name, value)" does that, and the names of the attributes are the names of the keyword arguments that reach the factory: "test_both(Order, __import__=util.__import__)" gives the class the attribute "__import__". The class that the factory builds a class from holds those attributes at run time, and the body of that class reads them: the mixin calls "self.__import__()", and the class that is built from it holds the attribute. The model held no attribute for the name, and every call of it was a gap of the model.

The standard library of Python 3.15 holds **438** gaps, and **79** of them are of this kind: the attribute "__import__" **62** times, "InspectLoaderSubclass" **6** times, "ExecutionLoaderSubclass" **4** times, "SourceOnlyLoaderMock" **3** times, "machinery" twice, "LockType" once and "loader_mock" once.

There are facts of the language behind the numbers. A keyword argument names the parameter it stands for, and a parameter that takes a dictionary of keyword arguments holds every key that the call sites name: "def test_both(cls, **kwargs)" holds the keys of the "kwargs" of every call site. A call that unpacks a dictionary passes every key of it, so the keys travel down the chain of the calls: "test_both" passes them to "split_frozen", and "split_frozen" passes them to "specialize_class", which sets them on the class it builds with "setattr(specialized, attr, value)". The class that is built comes before its bases in the method resolution order, so the body of a base reaches the attributes of the class that is built from it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 301 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 152 | **248 949** |
| the type references | 12 203 | **12 203** |
| references in total | 363 085 | **363 124** |
| unresolved | 438 | **359** |
| findings | 23 838 | **23 842** |
| the exposed state criterion | 200 | **200** |
| QDI | 53362.12 | **53365.32** |

The **gaps** fall by **79** and the **references** go from 363 085 to **363 124**. The 79 calls and reads that were gaps are references the model holds now. The probe that names every gap of the corpus says the same thing: **79** places are closed and not one gap is new - the 62 calls of "__import__", the 6 of "InspectLoaderSubclass", the 4 of "ExecutionLoaderSubclass", the 3 of "SourceOnlyLoaderMock", the 2 reads of "machinery", the 1 of "LockType" and the 1 of "loader_mock".

The **edges** of the model go from 249 152 to **248 949**. The 203 edges that are gone are all of them the accesses to the 49 attributes that the model had made up for the classes that read them - "util", "machinery", "init", "importlib", "InspectLoaderSubclass" and "ExecutionLoaderSubclass" - and those attributes belong to the class that is built at run time, not to the class that was written. Not one edge of the corpus is added, and not one other edge is gone. The **attributes** of the types go from 20 301 to **20 252**: the model invents 49 fewer attributes. The findings go from 23 838 to **23 842**, and the four that are new are four findings of the middle man.

The **fix** is two facts of the extractor, one of the signature and two steps of the frontend: the names of the keyword arguments of a call and the names of the dictionaries it unpacks ("keyword_names_of" and "unpacked_names_of", ast_dump.py:148 and :160), the flag that says that a parameter takes a dictionary of keyword arguments ("kwargs", :1646), the frontend that follows the chain of the calls that pass the dictionary on ("runtimeAttributes", PythonFrontend.java:2149; "keywordNames", :2282), the resolver that records the attributes on the classes that the class built at run time comes from ("addRuntimeAttributes", PythonResolver.java:7414; "hasRuntimeAttribute", :7454), and the frontend that counts such a reference and draws no edge for it (PythonFrontend.java:3162 and :3551). The regression test is PythonFactoryClassTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The twenty-eighth round: a name that stands for a module of the project named no class of the model.** A module may bind a name to a module of the project: "ET = import_fresh_module('xml.etree.ElementTree')" binds the name "ET" to the module "xml.etree.ElementTree", and the name "ET.Element" names the class "Element" of that module. The value that a name is bound to may be the name of another one, and a body that declares a name global binds it to the value it gives it: "global ET" makes the name a name of the module. The model held no class for the base class, and the base class was a gap of the model.

The standard library of Python 3.15 holds **359** gaps, and **30** of them are of this kind: the base class "ET.Element" **12** times, "ET.TreeBuilder" **4** times, "c_coll.OrderedDict" **4** times, "py_coll.OrderedDict" **4** times, "ET.XMLParser" **3** times, "c_functools.partial" once, "py_functools.cached_property" once and "py_functools.partial" once.

There are facts of the language behind the numbers. A call may take the name of a module and return it: "import_fresh_module('xml.etree.ElementTree')" returns the module "xml.etree.ElementTree", and the name that holds it stands for that module. A name of a module is bound by an assignment, and the value it is given may be the name of another one, so the names are followed until one of them reaches a module. A body that declares a name global binds a name of the module, and the value it gives the name is a value of the module. The name in front of a class names the class of the module that the name stands for, and the value that the name holds says which module it is.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 248 949 | **249 326** |
| the type references | 12 203 | **12 208** |
| references in total | 363 124 | **363 566** |
| unresolved | 359 | **329** |
| findings | 23 842 | **23 875** |
| the exposed state criterion | 200 | **200** |
| QDI | 53365.32 | **53478.75** |

The **gaps** fall by **30** and the **references** go from 363 124 to **363 566**. The 30 base classes that were gaps are references the model holds now. The probe that names every gap of the corpus says the same thing: **30** places are closed and not one gap is new - the 12 base classes of "ET.Element", the 4 of "ET.TreeBuilder", the 4 of "c_coll.OrderedDict", the 4 of "py_coll.OrderedDict", the 3 of "ET.XMLParser" and the 3 of the classes of functools.

The **edges** of the model go from 248 949 to **249 326**. The 379 edges that are new are the 30 base classes that the model holds now and the calls and the reads that reach the members they inherit: the classes of the tests of xml.etree derive from the class "Element" of the standard library now, and their bodies reach the members of it ("xml.etree.Element.append", "xml.etree.Element.find", "xml.etree.Element.clear" and the rest of them). The 2 edges that are gone are the call that the method "makeelement" of the class "Element" makes on its own class: a class that derives from it declares a member of the name "__class__", and the model cannot say which of the classes that derive from it holds the member, so it counts the reference and draws no edge. The **findings** go from 23 842 to **23 875**: the 28 findings of the refused bequest, the 3 of the divergent change and the 3 of the other three kinds are the classes that hold the ancestors they were written with, and one finding of the speculative generality is gone.

The **fix** is two facts of the extractor, two components of the contract and two lookups of the resolver: the name of the module that a call returns when the call takes the name of a module ("module_of_call", ast_dump.py:182), the names that a body declares global with the values it gives them ("globalWrites", :1727), the component that carries the name of the module ("module", PythonFacts.java:504 and :520), the frontend that gives the resolver every value that the names of a file are bound to ("nameBindings", PythonFrontend.java:483), the resolver that follows the values until it reaches one that names a module of the project ("moduleOfName", PythonResolver.java:2979), and the name of the module in front of a class ("qualifierOf", :3075). The method that the language writes on every object since Python 3.11 is not a gap either ("__setstate__", :6878). The regression test is PythonModuleAliasTest (3 cases); with the fix reverted all 3 of them fail, and with the fix all 3 are green.

**The twenty-ninth round: the name that a module hands on to another one named no member of the model.** A module may hand a name on: "from .inner import *" binds every name of the module "inner" to the module of the package, and the module "inner" may bind the name by an import of its own - "from base import compute" - or by a value - "compute = base.compute". The call of the name that is handed on reaches the member it names, and the model held no member for it: the call was a gap of the model.

The standard library of Python 3.15 holds **329** gaps, and **18** of them are of this kind: the call "compare_digest" **8** times, "isfuture" **8** times, "Binary" once and "GenericAlias" once.

There are facts of the language behind the numbers. A star import binds every name of the module it names, and the module it names may bind the name by an import of its own, and the name then stands for what that import binds. A module that binds a name to a value says that the name stands for a value of the project, and the call of such a name is a call of the project all the same. The answer that the hand-off gives has to survive the hand-off: the model holds the value, and the name is not missing from it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 326 | **249 326** |
| the type references | 12 208 | **12 208** |
| references in total | 363 566 | **363 566** |
| unresolved | 329 | **311** |
| findings | 23 875 | **23 875** |
| the exposed state criterion | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

The **gaps** fall by **18** and nothing else moves. The probe that names every gap of the corpus says the same thing: **18** places are closed and not one gap is new - the 8 calls of "compare_digest", the 8 of "isfuture", the 1 of "Binary" and the 1 of "GenericAlias". The calls that are closed reach a value of the project and not a member of it, so the **edges** stay at **249 326**, the **references** stay at **363 566** and the **findings** stay at **23 875**.

The **fix** is the answer of a module that binds a name ("ImportedMember", PythonResolver.java:2133), the question that a star import asks the module it names ("starredMember", :2259), and the frontend that counts the call of a name that ends on a value of the project (PythonFrontend.java:3768). The regression test is PythonModuleHandOffTest (3 cases); with the fix reverted all 3 of them fail, and with the fix all 3 are green.

**The thirtieth round: the function of a module that a body reads named no member of the model.** The members of a module are its global variables and its classes, and a body may read a function of it as well: "shlex.quote" reads the function "quote" of the module "shlex", and the model holds the function. The name of the receiver may be the name of a class of the module too - the module "lexer" holds the class "lexer" - and then the name of the receiver names the class and not the module: the import binds the name to the module, and the module wins. The model held no member for the name, and the read was a gap of the model.

The standard library of Python 3.15 holds **311** gaps, and **7** of them are of this kind: the read of "quote" **7** times.

There are facts of the language behind the numbers. A module holds functions besides its classes and its global variables, and a body may read a function of a module to pass it on: "self.assertRaises(TypeError, shlex.quote, 42)" reads it. The name of a receiver is bound by an import to a module, and a class of the project that carries the same simple name is a different class. A function is not data: the read of one is a reference and not an access, as the read of a method of a class is.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 326 | **249 326** |
| the type references | 12 208 | **12 208** |
| references in total | 363 566 | **365 809** |
| unresolved | 311 | **304** |
| findings | 23 875 | **23 875** |
| the exposed state criterion | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

The **gaps** fall by **7**. The probe that names every gap of the corpus says the same thing: **7** places are closed and not one gap is new - the 7 reads of "quote". The **references** go from 363 566 to **365 809**: the model counts 2 243 more references, the reads of the functions of the modules that it could not see before, and the 7 reads that were gaps are references it holds now. The **edges** stay at **249 326** and the **findings** stay at **23 875**: a function is not data, so the read of one is a reference and not an access, and the dependency graph of the model does not move.

The **fix** is the lookup of the functions of a module ("functionOfModule", PythonResolver.java:1681) and the access path that asks for them ("recordModuleAccess", PythonFrontend.java:3332). The regression test is PythonModuleFunctionReadTest (3 cases); with the fix reverted 2 of them fail, and with the fix all 3 are green.

**The thirty-first round: the base class that names a builtin type of the language was a gap of the model.** Python writes its builtins into the interpreter: there is no Python source for "dict" or "frozenset". The names of the builtins that Python 3.15 added - "frozendict" and "sentinel" - are names of the language, and a class may derive from them: "class FrozenDict(frozendict)". The model knew the names and not that they are types, and every base class of that kind was a gap.

The standard library of Python 3.15 holds **304** gaps, and **10** of them are of this kind: the base class "frozendict" **9** times and "sentinel" once.

There are facts of the language behind the numbers. A base class that names a type of the standard library is of the standard library and not of the project, and the model holds no type for it: the base class is not a gap. The types of the language are the ones the interpreter writes into itself, and Python 3.15 wrote two more of them into it: "frozendict" and "sentinel". The names were known as names of the language, and a name of the language that is a type says that a base class that carries it is of the standard library.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the code: the column on the left is the code of the round before, the column on the right is the code of this round.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 326 | **249 326** |
| the type references | 12 208 | **12 208** |
| references in total | 365 809 | **365 799** |
| unresolved | 304 | **294** |
| findings | 23 875 | **23 875** |
| the exposed state criterion | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

The **gaps** fall by **10**. The probe that names every gap of the corpus says the same thing: **10** places are closed and not one gap is new - the 9 base classes of "frozendict" and the 1 of "sentinel". The **references** go from 365 809 to **365 799**: the ten base classes that named a type of the standard library are counted neither as resolved nor as unresolved, for the model holds no type for them. The **edges** stay at **249 326** and the **findings** stay at **23 875**.

The **fix** is the list of the types of the language, which gains the two names that Python 3.15 added ("builtinTypes", PythonResolver.java:274). The regression test is PythonBuiltinBaseTypeTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.

**The thirty-second round: the base class that an import in the body of a member binds was a gap of the model.** A body may import a name: "from typing import Protocol" inside the body of a member binds the name "Protocol" to the class "Protocol" of the module "typing". A class that the body declares may take that class as its base: "class P(Protocol): ...". The module the class lives in binds no name of its own, and the base class was a gap of the model.

The standard library of Python 3.15 holds **294** gaps, and **7** of them are of this kind: the base class "Protocol" **4** times, "Protocol[T]" once and "BufferedReader" once, and the call that the base class reaches once.

There are facts of the language behind the numbers. An import in the body of a member binds a name in that body, and the name stands for the class that the import names. The base class of a class that a body declares is a name of that body, and the model looked for it among the classes of the module only - so the name that the body binds by an import was a gap of the model. The body that declares the class knows the import, and the import says which class the name is: "from typing import Protocol" binds the name "Protocol" to the class "Protocol" of the module "typing", and no other class of the project carries that name in that place.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 326 | **249 334** |
| the type references | 12 208 | **12 208** |
| references in total | 365 799 | **365 799** |
| unresolved | 294 | **287** |
| findings | 23 875 | **23 880** |
| the exposed state criterion | 200 | **200** |
| QDI | 53478.75 | **53496.75** |

The **gaps** fall by **7**. The probe that names every gap of the corpus says the same thing: **7** places are closed and not one gap is new - the 6 base classes that an import of the body binds and the 1 call that reaches the class they name. The **edges** go from 249 326 to **249 334**: the classes that take a base class have an ancestor now, and the ancestor is an edge of the model. The **findings** go from 23 875 to **23 880**: five more classes refuse the bequest of their ancestor, because the model knows the ancestor now. The **references in total** stay at **365 799**: the base classes that were gaps become resolved references, and the references that were resolved stay.

The **fix** is the index of the imports that the bodies hold ("bodyImports", PythonFrontend.java:489) and the lookup that follows such an import to the class it binds ("bodyImportedType", PythonResolver.java:832). The regression test is PythonBodyImportBaseTest (3 cases); with the fix reverted 2 of them fail, and with the fix all 3 are green.

**The thirty-third round: the type of an attribute that a name of the same simple name shadows was a gap of the model.** Two modules may declare classes of the same name, and the name of the package does not tell them apart: the name of the module does. A module that imports a name says which of them it means - "from idlelib.undo import UndoDelegator" binds the name "UndoDelegator" to the class of the module "idlelib.undo" - and the type of an attribute that the module writes is the class that the import binds the name to.

The standard library of Python 3.15 holds **287** gaps, and **30** of them are of this kind: the attribute "pointer" **3** times, the calls "tag_add" **3** times, the attributes "saved", "can_merge", "get_stack" and "set_break" **2** times each, the calls "get_saved" and "set_saved" **2** times each, and the ten attributes and the two calls once each.

There are facts of the language behind the numbers. Two modules of a package may declare classes of the same name, and the name of the package does not tell them apart: the name of the module does. The module that writes the name says which one it means - an import binds the name to the class of the module it names, and the class that the module declares itself is the class that the name means in it. The type of an attribute was looked up among the classes of the project by the simple name alone, and a name that more than one class carries was given one of them at random: the class of another module, which is a different class. The attribute was then held to be of that other class, and the members of the class that the import names were gaps of the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 246** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 334 | **249 565** |
| the type references | 12 208 | **12 314** |
| references in total | 365 799 | **366 119** |
| unresolved | 287 | **257** |
| findings | 23 880 | **23 879** |
| the exposed state criterion | 200 | **200** |
| QDI | 53496.75 | **53497.89** |

The **gaps** fall by **30**. The probe that names every gap of the corpus says the same thing: **30** places are closed and not one gap is new - the 21 attributes and the 9 calls that reach the class the import names. The **edges** go from 249 334 to **249 565**: the attributes that the wrong class held now belong to the class that the import names, and the calls that reach them are edges of the model. The **references in total** go from 365 799 to **366 119**: the references that were resolved onto the wrong class are resolved onto the right one now, and the writes that reach the right class are references of their own. The **attributes** go from 20 252 to **20 246**: six attributes that the model had put on the wrong class are gone, for the class that the import names declares them itself. The **findings** go from 23 880 to **23 879**: two classes are data classes no longer, and one class couples more.

The **fix** is the lookup of the class that a module means by a plain name ("resolveBuiltClass", PythonResolver.java:1476), which the type of an attribute now goes through ("resolveProjectType", PythonResolver.java:5873). The regression test is PythonAmbiguousAttributeTypeTest (3 cases); with the fix reverted all 3 of them fail, and with the fix all 3 are green.

**The thirty-fourth round: the class that a body declares was no class of the model in the body of a class it declares.** A body may declare a class, and the body of a method of that class may name it: the body of "build" declares the class "Product", and the constructor of "Product" writes "Product.ready = False". The name stands for the class that the body which holds the class declares - the body of a member of a class closes over the names that the bodies that hold it bind.

The standard library of Python 3.15 holds **257** gaps, and **19** of them are of this kind: the attribute "value" **12** times, "deleted" **3** times, and the attributes "container", "inits", "dels" and "_global_ref" once each.

There are facts of the language behind the numbers. A body binds the names it uses, and the body of a member of a class closes over the names that the bodies that hold it bind: the class that the body of "build" declares is a name that the body of a method of that class reads. The name was looked up among the classes of the project by the simple name alone, and it was found either nowhere or in a class of another module that carries the same simple name - a different class. The attribute was a gap of the model then, and the edge that was drawn for it was a wrong one.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 246 | **20 243** |
| the attributes that belong to the class | 9 517 | **9 517** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 249 565 | **250 786** |
| the type references | 12 314 | **13 652** |
| references in total | 366 119 | **367 582** |
| unresolved | 257 | **240** |
| findings | 23 879 | **23 879** |
| the exposed state criterion | 200 | **200** |
| QDI | 53497.89 | **53493.51** |

The **gaps** fall by **17**. The probe that names every gap of the corpus says the same thing: **19** places are closed and **2** gaps are new - the attribute "value" **12** times, "deleted" **3** times and the attributes "container", "inits", "dels" and "_global_ref" once each are closed, and the attribute "attribute" of the class "Class" of "test_opcache.py" is new: that attribute is a property of the metaclass, the metaclass is written in C, and the model holds no metaclass at all. The class of the body is known now, so the gap is said out loud. The **edges** go from 249 565 to **250 786**: the attributes that the wrong class held - or that no class held - now belong to the class that the body declares. The **type references** go from 12 314 to **13 652** and the **references in total** go from 366 119 to **367 582**: the references that name a class of the body name a type now. The **attributes** go from 20 246 to **20 243**: three attributes that the model had put on a class of another module are gone. The **findings** stay at **23 879**: one flaw is gone and another one is there.

The **fix** is the lookup of the class that a body that holds the member declares ("enclosingLocalClass", PythonResolver.java:752), which the name of a class now goes through ("resolveTypeName", :4490). The names that the machinery of the type writes on the class object - "__base__" and "__bases__" - are attributes of the language and not of the project ("CLASS_ATTRIBUTES", :7070). The regression test is PythonBodyBindingTest (2 cases); with the fix reverted one of them fails, and with the fix both are green.
**The thirty-fifth round: the type alias that a class body declares was no attribute of the model.** A body may declare a type alias: "type Alias = dict" binds the name "Alias" to a type of the language. A class body is such a body, and the alias it declares is an attribute of the class: the class holds the name "Alias", and a body that reads "Holder.Alias" reads an attribute of the class.

The standard library of Python 3.15 holds **240** gaps, and **9** of them are of this kind: the attribute "TA1" **5** times, the attribute "Alias" **3** times and the attribute "U" once.

There are facts of the language behind the numbers. A body binds the names it uses, and the statement that declares a type alias binds a name the way any other statement of a body does. A class body is a body, and the alias it declares is an attribute of the class - the class holds the name, and a body that reads the name reads an attribute of the class. The extractor did not know the statement, so the class held no such attribute, and every read of one was a gap of the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 243 | **20 249** |
| the attributes that belong to the class | 9 517 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 250 786 | **250 793** |
| the type references | 13 652 | **13 652** |
| references in total | 367 582 | **367 585** |
| unresolved | 240 | **231** |
| findings | 23 879 | **23 879** |
| the exposed state criterion | 200 | **200** |
| QDI | 53493.51 | **53493.51** |

The **gaps** fall by **9**. The probe that names every gap of the corpus says the same thing: **9** places are closed and not one gap is new - the attributes "TA1" **5** times, "Alias" **3** times and "U" once. The **edges** go from 250 786 to **250 793**: the reads that reach an alias are accesses of the model. The **references in total** go from 367 582 to **367 585**. The **attributes** go from 20 243 to **20 249**: the aliases that the class bodies declare are attributes of the classes. The **findings** stay at **23 879**.

The **fix** is the statement that declares a type alias ("TYPE_ALIAS", ast_dump.py:49) and the class body that writes the name it binds down as an attribute of the class ("dump_class", ast_dump.py:1206). The regression test is PythonTypeAliasMemberTest (2 cases); with the fix reverted both of them fail, and with the fix both are green.
**The thirty-sixth round: what a member hands back was neither kept nor doubted.** A member says in its body what it returns: "return self" returns an object of the class that declares the member, "return Order()" returns an order, and "return self.inner()" returns what the member "inner" returns. The extractor did not keep that value, so the model held no type for the answer of such a member, and every read on the result of the call was looked up in no type at all.

The standard library of Python 3.15 holds **231** gaps, and **4** of them are of this kind: the attribute "__builtins__" of "annotationlib.py", the attribute "name" of "configparser.py", the attribute "a" of "test_call.py" and the attribute "widget" of "tree.py".

There are facts of the language behind the numbers. A body hands back the value of its return statement, and that value is what the call of the member hands back. A member may hand back the value of another member, and the model holds the members it knows. A member may hand back the object it was given, and the type of a parameter comes from the call sites - and a call site is a guess, for a caller may hand another object all the same. And a member may be made out of another one: "partial(spawn, \"-m\", \"asyncio\")" is the member "spawn" with some of its arguments given already, and a call of it is a call of "spawn".

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 249 | **20 252** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 250 793 | **253 234** |
| the type references | 13 652 | **15 025** |
| references in total | 367 585 | **372 167** |
| unresolved | 231 | **227** |
| findings | 23 879 | **23 902** |
| the exposed state criterion | 200 | **200** |
| QDI | 53493.51 | **53570.9** |

The **gaps** fall by **4**. The probe that names every gap of the corpus says the same thing: **4** places are closed and not one gap is new - the attributes "__builtins__" of "annotationlib.py", "name" of "configparser.py", "a" of "test_call.py" and "widget" of "tree.py". The **edges** go from 250 793 to **253 234**: the reads that reach the answer of a call are accesses of the model. The **references in total** go from 367 585 to **372 167**. The **type references** go from 13 652 to **15 025**: the answer of a call has a type now, and the read on it is a reference of that type. The **attributes** go from 20 249 to **20 252**. The **findings** go from 23 879 to **23 902**.

The **fix** is the value that a body returns ("returnsValue", ast_dump.py:1786) and the resolver that turns it into the type of the answer ("resolveReturnValue", PythonResolver.java:6527), the partial that holds the function it wraps ("partialTarget", PythonResolver.java:6853), the guess that the call sites give to a parameter ("guessedParameters", PythonResolver.java:737) and the lookup of the inherited members that walks the bases layer by layer ("collectInheritedMethods", PythonResolver.java:7405). The regression tests are PythonReturnValueTest (2 cases), PythonPartialTest (1 case) and PythonGuessedParameterTest (1 case); with the fix reverted all 4 of them fail, and with the fix all 4 are green.
**The thirty-seventh round: the name that a module binds to a partial was taken for the class of the partial.** A module may bind a name to a partial of the standard library: "spawn_asyncio_repl = partial(spawn_repl, \"-m\", \"asyncio\", custom=True)" binds the name to a partial that calls "spawn_repl". The name names an object of the library, and the call of the partial is the call of the function that it wraps.

The standard library of Python 3.15 holds **227** gaps, and **11** of them are of this kind: the attribute "stdin" **7** times and the attribute "returncode" **4** times, all of them in "test_repl.py".

There are facts of the language behind the numbers. A partial of the standard library is an object of the library, and the name that a module binds to it names that object - not a class of the project. The call of the partial is the call of the function that it wraps, and the answer of that function says what the call holds. The model looked the name up among the classes of the project, and the class of the partial was there, for the model holds the class "partial" of the module "functools": the call built an object of that class, and the reads on the result of the call were looked up in it.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 252** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 253 234 | **253 243** |
| the type references | 15 025 | **15 025** |
| references in total | 372 167 | **372 170** |
| unresolved | 227 | **216** |
| findings | 23 902 | **23 902** |
| the exposed state criterion | 200 | **200** |
| QDI | 53570.9 | **53570.9** |

The **gaps** fall by **11**. The probe that names every gap of the corpus says the same thing: **11** places are closed and not one gap is new - the attributes "stdin" **7** times and "returncode" **4** times, all of them in "test_repl.py". The **edges** go from 253 234 to **253 243**: the reads that reach the answer of the call are accesses of the model. The **references in total** go from 372 167 to **372 170**. The **type references** stay at **15 025**. The **attributes** stay at **20 252**. The **findings** stay at **23 902**.

The **fix** is the name that a module binds to a partial of the standard library naming no class of the project ("partialOf", PythonResolver.java:6904; "reachedClass", :1768). The regression test is PythonPartialCallTest (1 case); with the fix reverted it fails, and with the fix it is green.
**The thirty-eighth round: the slots that a class writes as a mapping were no attributes of the class.** A class declares the attributes it holds in its slots: "__slots__ = ('int', 'is_safe')" declares the attributes "int" and "is_safe", and it may declare them as a mapping as well: "__slots__ = {'power': 'measured in kilowatts', 'distance': 'measured in kilometers'}" declares the attributes "power" and "distance" and holds their docstrings.

The standard library of Python 3.15 holds **216** gaps, and **2** of them are of this kind: the attribute "power" of "test_inspect.py" and the attribute "distance" of the same file.

There are facts of the language behind the numbers. The slots of a class are the attributes that the class holds, and the language lets the source write them as a tuple, as a list or as a mapping. The extractor knew the tuple and the list, and not the mapping, so the class held no such attribute, and the read of one was a gap of the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 252 | **20 258** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 253 243 | **253 246** |
| the type references | 15 025 | **15 025** |
| references in total | 372 170 | **372 171** |
| unresolved | 216 | **214** |
| findings | 23 902 | **23 904** |
| the exposed state criterion | 200 | **200** |
| QDI | 53570.9 | **53571.77** |

The **gaps** fall by **2**. The probe that names every gap of the corpus says the same thing: **2** places are closed and not one gap is new - the attributes "power" and "distance" of "test_inspect.py". The **edges** go from 253 243 to **253 246**: the reads that reach a slot are accesses of the model. The **references in total** go from 372 170 to **372 171**. The **type references** stay at **15 025**. The **attributes** go from 20 252 to **20 258**: the slots that the mappings declare are attributes of the classes. The **findings** go from 23 902 to **23 904**: a class that holds nothing but attributes is a data class.

The **fix** is the mapping that declares the slots ("slots_of", ast_dump.py:875). The regression test is PythonSlotsMappingTest (1 case); with the fix reverted it fails, and with the fix it is green.

**The thirty-ninth round: a method that was called on an object that a call built was called on nothing.** A call of a class builds an object of that class, and the method that is called on the object is a method of that class: "doctest.DocTestRunner(verbose=False).run(test)" calls the method "run" of the class "DocTestRunner".

The standard library of Python 3.15 holds **214** gaps, and **3** of them are of this kind: the attributes "failed", "attempted" and "skipped" of "test_doctest.py".

There are facts of the language behind the numbers. A call of a class is a call that builds an object of that class, and the member that is called on the object is a member of the class. The extractor read the receiver of such a call as a function of the project and not as a class of it, so the chain held no type, the variable that holds the answer of the call was left without a type, and the reads on it were a gap of the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 258 | **20 258** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 253 246 | **253 397** |
| the type references | 15 025 | **15 074** |
| references in total | 372 171 | **372 373** |
| unresolved | 214 | **211** |
| findings | 23 904 | **23 906** |
| the exposed state criterion | 200 | **200** |
| QDI | 53571.77 | **53578.35** |

The **gaps** fall by **3**. The probe that names every gap of the corpus says the same thing: **3** places are closed and not one gap is new - the attributes "failed", "attempted" and "skipped" of "test_doctest.py". The **edges** go from 253 246 to **253 397**: the calls that reach the answer of the call on the object that a call built are edges of the model. The **references in total** go from 372 171 to **372 373**. The **type references** go from 15 025 to **15 074**. The **attributes** stay at **20 258**. The **findings** go from 23 904 to **23 906**.

The **fix** is the receiver of a chain that is a call being a class of the project ("typeOfChainReceiver", PythonResolver.java:7030), the answer of a method being the value that its body returns ("resolveReturnValue", PythonResolver.java:6546; "typeOfCall", :6615) and the default of a parameter being what the parameter holds when the call site says nothing ("linkFieldTypes", PythonFrontend.java:1455). The regression test is PythonBuiltCallTest (1 case); with the fix reverted it fails, and with the fix it is green.

**The fortieth round: the type that the call sites give to a parameter did not reach the parameter it is handed on to.** A call site says what the parameter it fills holds, and a member may hand that parameter on to another member: "setup(opener)" gives the parameter "opener" the type of the holder, and "mock.add_parent(opener)" gives the parameter "parent" of "add_parent" the same type.

The standard library of Python 3.15 holds **211** gaps, and the model holds **372 605** references with the fix and **372 373** without it.

There are facts of the language behind the numbers. A call site says what the parameter it fills holds, and the member that is called needs to know it. The extractor gathered the types of all the call sites before the parameters had their types, so a parameter that received another parameter handed its type on, and the member on the other side of that hand-over knew nothing about the object it was given.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 258 | **20 260** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 253 397 | **253 470** |
| the type references | 15 074 | **15 074** |
| references in total | 372 373 | **372 605** |
| unresolved | 211 | **211** |
| findings | 23 906 | **23 910** |
| the exposed state criterion | 200 | **200** |
| QDI | 53578.35 | **53589.84** |

The **gaps** stay at **211** and not one gap is new. The **edges** go from 253 397 to **253 470**: the calls and the reads that reach the object that a parameter handed over are edges of the model. The **references in total** go from 372 373 to **372 605**. The **type references** stay at **15 074**. The **attributes** go from 20 258 to **20 260**: the attribute that a member writes on the object it is given is an attribute of the type of that object. The **findings** go from 23 906 to **23 910**. The analysis takes **525** seconds instead of 441: the types are gathered again until they do not grow, and the gathering is the costly part of it.

The **fix** is the call sites being kept so that the types may be gathered again ("GivenSite", PythonFrontend.java:3985; "recordGivenTypes", :4014), and the types being gathered and applied again until they do not grow ("linkMembers", :1930). The regression test is PythonGivenParameterTest (1 case); with the fix reverted it fails, and with the fix it is green.
**The forty-first round: the attribute that a member gives to its parameter was no attribute of the type that the parameter holds.** A member that writes a parameter to an attribute of the receiver says what the attribute holds: "self.parent = parent" gives the attribute "parent" what the parameter holds, and a write that reaches through the attribute lands on the type that the attribute holds: "self.parent.calls = []" writes an attribute of the opener, and the opener holds it all the same.

The standard library of Python 3.15 holds **202** gaps, and the model holds **372 856** references with the fix and **372 605** without it.

There are facts of the language behind the numbers. A member may be any member of a class, and the constructor is only one of them. The frontend looked for the type of an attribute in the constructor alone, so a member that is not the constructor said nothing about the attributes of the class. The attribute then held no type, and the write that reached through it had no type to land on: the attribute that the opener does not hold was a gap of the model.

The corpus of the round is the **standard library of Python 3.15** - the corpus the earlier rounds measured - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole project, read by the frontend of Python | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 15 410 | **15 410** |
| the members of the model | 78 851 | **78 851** |
| the attributes of the types | 20 260 | **20 261** |
| the attributes that belong to the class | 9 523 | **9 523** |
| the complexity of all the members | 250 562 | **250 562** |
| the lines of code | 790 439 | **790 439** |
| edges of the model | 253 470 | **253 660** |
| the type references | 15 074 | **15 222** |
| references in total | 372 605 | **372 856** |
| unresolved | 211 | **202** |
| findings | 23 910 | **23 911** |
| the exposed state criterion | 200 | **200** |
| QDI | 53589.84 | **53591.29** |

The **gaps** go from 211 to **202**: the nine attributes "calls" that the opener of "test_urllib2.py" holds are no longer gaps of the model, and not one gap is new. The **edges** go from 253 470 to **253 660**: the writes that reach through an attribute are edges of the model. The **references in total** go from 372 605 to **372 856**. The **type references** go from 15 074 to **15 222**: an attribute that holds a type of the project is a type reference of the class that holds it. The **attributes** go from 20 260 to **20 261**. The **findings** go from 23 910 to **23 911**. The analysis takes **508** seconds instead of 525: the attributes know their types before the bodies are read, and the lookups that have to walk the chain of the attributes are shorter.

The **fix** is every member of a class being looked at and not the constructor alone ("linkHeldAttributes", PythonFrontend.java:2006), and the type that the call sites give to a parameter being the type of the attribute that the member writes it to. Two members that give the same attribute different types say nothing about it, and the attribute keeps no type. The regression test is PythonHeldAttributeTest (1 case); with the fix reverted it fails, and with the fix it is green.
**The forty-second round: the file that names no variable.** Java 22 lets a loop and a catch name no variable at all: "for (int _ : values)" and "catch (NumberFormatException _)" write the name of the variable as an underscore. The parser of the frontend read Java 21, where the underscore is a keyword that may not be used, and it refused those files. "ResourceBundle.java" and "ZipFile.java" of the `java.util` of the JDK 25 were lost, and every type they name - the types of the project as well as the types of the standard library - was a reference that the model could not resolve. The same corpus was measured twice on the same machine, with the only difference being the state of the fix:

| The whole package | With the fix off | With the fix on |
|---|---|---|
| members of the model | 11 441 | **11 441** |
| edges of the model | 49 310 | **50 440** |
| references in total | 77 927 | **77 892** |
| unresolved | 496 | **0** |
| completeness | 99.36% | **100%** |
| findings | 2 871 | **2 885** |
| QDI | 6 734.94 (66.01 per thousand lines) | **6 784.44 (66.49 per thousand lines)** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 30 448 / 30 938 = 98.42% | 30 511 / 30 511 = 100% |
| FIELD attribute access | 25 421 / 25 421 = 100% | 26 004 / 26 004 = 100% |
| CALL method call | 20 438 / 20 438 = 100% | 20 253 / 20 253 = 100% |
| INHERIT inheritance | 1 124 / 1 130 = 99.47% | 1 124 / 1 124 = 100% |

The **496 gaps** are gone: the two files are read whole, and the references they carry are resolved. The **1 130 new edges** are the calls and the accesses of the bodies that were lost with the files. The **references in total** went down by 35: the half-read files produced references that the whole files do not have. The **lines of code** went from 101 268 to **102 036**: the bodies of the two files are in the model now. The **findings** went up by fourteen - more code is read, and more code has smells. The QDI rose by 49.50, and its share per thousand lines rose from 66.01 to 66.49.

The **fix** is the parser of the frontend reading the newest Java the parser knows ("buildParserConfiguration", JavaParserFrontend.java:246): a file that names no variable is a file of the project again. The regression test is JavaUnnamedVariableTest (1 case); with the fix reverted it fails, and with the fix it is green.
**The forty-third round: the name of a type of C carries its keyword.** C writes the name of a structure as "struct point", the name of a union as "union shape_value" and the name of an enumeration as "enum shape_kind". The keyword says which kind of type a name is, and not which type it is, and the model knows a type by its name alone. The frontend looked the type up under the name as it was written: the name of every structure of a C project was looked for under the name "struct", and no type carries that name. Every reference to a structure was a gap in the model.

The corpus of the round is the **C library of musl** - the library that the Zig 0.17.1 toolchain ships, read the way the build of `x86_64-linux-musl` reads it: `src/`, `include/`, `arch/x86_64/` and `arch/generic/`, 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 3 983 | **5 204** |
| the type references | 2 911 | **3 149** |
| references in total | 10 569 | **10 807** |
| unresolved | 3 466 | **1 383** |
| completeness | 67.21% | **87.20%** |
| findings | 1 440 | **1 443** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 815.59 | **2 813.42** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 418 / 2 911 = 14.36% | 2 739 / 3 149 = 86.98% |
| FIELD attribute access | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL method call | 0 / 29 = 0% | 0 / 29 = 0% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **2 083 type gaps** are gone: the name of a structure is the name of the structure, and the frontend finds the type that it names. The **references in total** go from 10 569 to **10 807**: the references that the frontend used to leave out - the ones to a type that it did not look for at all - are counted now, for the frontend finds the type before it asks whether the type is outside the project. The **1 221 new edges** are the dependencies that those references carry. The **findings** go up by three: more types are known now, and the rules that weigh a coupling weigh it better when the types they weigh are found. The analysis takes 296 seconds instead of 280.

The **fix** is the keyword being taken off the name before the type is looked for ("withoutTypeKeyword", ClangFrontend.java:3160). The regression test is CxxStructTypeTest (3 cases); with the fix reverted 2 of the 3 fail, and with the fix the module is green.
**The forty-fourth round: the call to a function of the file.** A function of a file has no owner: the translation unit is the file, and the name of a file is not the name of a type. The frontend took the spelling of the translation unit for the owner of the call, and the spelling of a translation unit is the path of the file. The call was then looked for under a name that begins with a path, and no member of the model carries such a name. The call was neither a relation of the model nor a reference that the frontend counted.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers as the round before - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 5 204 | **8 981** |
| the type references | 3 149 | **3 149** |
| references in total | 10 807 | **16 678** |
| unresolved | 1 383 | **1 743** |
| completeness | 87.20% | **89.55%** |
| findings | 1 443 | **1 466** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 813.42 | **2 868.61** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 739 / 3 149 = 86.98% | 2 739 / 3 149 = 86.98% |
| FIELD attribute access | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL method call | 0 / 29 = 0% | 5 511 / 5 900 = 93.41% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **5 871 calls** that the frontend used to skip are counted now: the call of a file to a function of the file is a call of the project. The **3 777 new edges** are the relations of the kind CALL that those calls carry - there was not one such relation before - and the call graph of the library is in the model. The **gaps** go from 1 383 to **1 743**, for the frontend looks for the callee of every call now, and **389** of the calls name a function that the project declares and the model does not hold. The **findings** go from 1 443 to **1 466**: the rules that weigh a coupling weigh it better when the calls are in the model, and the smells of the unstable dependencies go from 14 to **24**.

The **fix** is the translation unit no longer being the owner of a call ("describe", ClangFrontend.java:672) and the calls to the functions that are not members of a type being counted ("linkReferences", ClangFrontend.java:2969). The regression test is CxxFreeFunctionCallTest (3 cases); with the fix reverted all 3 fail, and with the fix the module is green.

**The forty-fifth round: the name of a type of C carries the qualifier that stands in front of it.** C writes the complex type of a floating point type as "_Complex double" and the imaginary type of one as "_Imaginary float". The qualifier says which kind of type a name is, and not which type it is, and the model knows a type by its name alone. The frontend took the name of the type as it was written, cut it at the first space, and looked the type up under the name "_Complex" - a name that no type carries. Every reference to a complex value was a gap in the model, and the C library of musl held **112** of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 8 981 | **8 981** |
| the type references | 3 149 | **3 037** |
| references in total | 16 678 | **16 566** |
| unresolved | 1 743 | **1 631** |
| completeness | 89.55% | **90.15%** |
| findings | 1 466 | **1 466** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 868.61 | **2 868.61** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 739 / 3 149 = 86.98% | 2 739 / 3 037 = 90.19% |
| FIELD attribute access | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL method call | 5 511 / 5 900 = 93.41% | 5 511 / 5 900 = 93.41% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **112 references** that the frontend used to miss are counted now: the qualifier is not part of the name of a type, and the type that a complex value holds is the type that the qualifier stands in front of. The **edges** stay at **8 981** and the **findings** stay at **1 466**: the types that were missing are the standard types of C, and the model holds them already - what was missing was the reference that names them. The **gaps** go from 1 743 to **1 631** and the **completeness** of the model goes from 89.55% to **90.15%**.

The **fix** is the qualifier being taken off the name of a type before the type is looked for ("withoutTypeQualifier", ClangFrontend.java:3245). The regression test is CxxComplexTypeTest (1 case); with the fix reverted it fails, and with the fix the module is green.

**The forty-sixth round: the name that a type of C is written under may be another name for a type.** C writes "wint_t" for "unsigned int", "pid_t" for "int" and "Point" for "struct point". The name that stands in front of a type is not a type of its own: the type behind it is the one that the model knows. The frontend took the name as it was written and looked the type up under it, so every name that stands for another type was looked for under a name that no type carries. The type that a member returns is the type that the model reads as its return type, so every such member left the model without one, and every reference to such a name was a gap in the model.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 8 981 | **8 981** |
| the type references | 3 037 | **2 897** |
| references in total | 16 566 | **16 426** |
| unresolved | 1 631 | **1 437** |
| completeness | 90.15% | **91.25%** |
| findings | 1 466 | **1 466** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 868.61 | **2 868.61** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 739 / 3 037 = 90.19% | 2 793 / 2 897 = 96.41% |
| FIELD attribute access | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL method call | 5 511 / 5 900 = 93.41% | 5 511 / 5 900 = 93.41% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **194 gaps** are gone, and the two kinds of name that stood for another type are told apart. **54** of them name a type of the project - "Point" stands for "struct point" - and the reference finds that type now. **140** of them name a type of the library that the project builds against - "wint_t" stands for "unsigned int" - and the frontend does not look for those among the types of the project, so they are neither references of the model nor gaps in it: the references in total go from 16 566 to **16 426**. The **edges** stay at **8 981** and the **findings** stay at **1 466**: the types that the names stand for are the types that the model held already, and the coupling of the project does not move.

The **fix** is the type that a member returns being the type that the name stands for ("resultTypeSpellingOf", ClangFrontend.java:876). The regression test is CxxTypedefTest (2 cases); with the fix reverted both fail, and with the fix the module is green.

**The forty-seventh round: a reference that is read before the declaration it names was a gap in the model.** The model of a C project was built while the files were read, and the files were read in the order of their names. A file that reads an attribute of a structure that a header later in the walk declares found nothing: the attribute was not in the model yet, and the read of it was a gap. The same held for every other kind of reference: a call to a function that a later file declares, a type that a later header names. The gap depended on where a file stood in the tree and not on what the file says.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 8 981 | **9 340** |
| the type references | 2 897 | **2 897** |
| references in total | 16 426 | **16 426** |
| unresolved | 1 437 | **527** |
| completeness | 91.25% | **96.79%** |
| findings | 1 466 | **1 478** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 868.61 | **2 903.79** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 897 = 96.41% | 2 793 / 2 897 = 96.41% |
| FIELD attribute access | 5 577 / 6 521 = 85.52% | 6 310 / 6 521 = 96.76% |
| CALL method call | 5 511 / 5 900 = 93.41% | 5 688 / 5 900 = 96.41% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **910 gaps** are gone: **733** of them were attribute accesses and **177** of them were calls. The **359 new edges** are the relations that those references carry - **255** accesses and **104** calls - and the coupling of the library is in the model now. The **findings** go from 1 466 to **1 478**: the rules that weigh a coupling weigh it better when the accesses and the calls are in the model, and the envy of the state goes from 158 to **171**.

The **fix** is the model being built in two passes ("parse", ClangFrontend.java:394): every type and every member of every file is registered first, and the references are linked afterwards. The regression test is CxxHeaderFieldTest (3 cases); with the fix reverted one of the 3 fails, and with the fix the module is green.

**The forty-eighth round: a name that the compiler provides was a gap in the model.** The compiler builds a number of functions into the program, and it gives them a name that begins with "__builtin_": "__builtin_va_start" and "__builtin_expect" among them. No file of a project declares them, and the parser reports them at the place where they are used, as if the file that used them had declared them. The type that carries the arguments of a function that is written with a variable number of them belongs to the compiler as well, and no file declares it at all: the parser names it "struct __va_list_tag[1]" and the model looks for a type under that name. The frontend looked for both of them among the names of the project, found nothing, and called every such reference a gap: the C library of musl held **148** calls and **104** type references of this kind, and **252** of the **527** gaps it had were of this kind.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **845** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 340 | **9 340** |
| the type references | 2 897 | **2 793** |
| references in total | 16 426 | **16 174** |
| unresolved | 527 | **275** |
| completeness | 96.79% | **98.30%** |
| findings | 1 478 | **1 478** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 903.79 | **2 903.79** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 897 = 96.41% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 310 / 6 521 = 96.76% | 6 310 / 6 521 = 96.76% |
| CALL method call | 5 688 / 5 900 = 96.41% | 5 688 / 5 752 = 98.89% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **252 gaps** are gone: **148** of them were calls to the functions of the compiler and **104** of them were references to the types of the compiler. The references of the compiler are not counted at all now: they are neither resolved nor unresolved, for the model of a project does not hold them and never will. The **edges** stay at **9 340**: a call into the compiler carries no relation of the model, and the **1 478 findings** and the **QDI of 2 903.79** stay as they were. The analysis takes 288 seconds instead of 291.

The **fix** is a call to a function whose name begins with "__builtin_" being a call into the compiler ("isCompilerFunction", ClangFrontend.java:3388), and a type that no file declares being a type of the language or of the compiler ("isExternalTypeReference", ClangFrontend.java:3409). The regression test is CxxCompilerBuiltinTest (3 cases); with the fix reverted 2 of the 3 fail, and with the fix the module is green.

**The forty-ninth round: an aggregate without a name was named by the path the build reached the file by.** The parser calls an aggregate that has no name of its own - an unnamed union or an unnamed structure - after the file it stands in and the line it stands on, and the path it writes is the path the build reached the file by. A C library keeps a header twice: once in the directory of the sources, where a wrapper includes the real one, and once in the directory of the headers. The build reaches the real header by one path and the frontend reads it on its own by another one, and the same aggregate is then two types in the model: the one that holds the members, and the one that the references find. Every read of a member of such an aggregate was a gap in the model: the C library of musl held **59** of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 845 | **821** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 340 | **9 378** |
| the type references | 2 793 | **2 793** |
| references in total | 16 174 | **16 174** |
| unresolved | 275 | **216** |
| completeness | 98.30% | **98.66%** |
| findings | 1 478 | **1 475** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 903.79 | **2 897.53** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 310 / 6 521 = 96.76% | 6 369 / 6 521 = 97.67% |
| CALL method call | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **59 gaps** are gone: every one of them was a read of a member of an aggregate that has no name of its own. The **24 types** that the model does not hold any more are the second copy of an aggregate that the build reached by two paths, and the **38 new edges** are the accesses that those reads carry. The **findings** go from 1 478 to **1 475** and the QDI from 2 903.79 to **2 897.53**. The analysis takes 292 seconds instead of 288: the name of every aggregate without a name is now built from the path that names the file, and the path of every cursor is read twice.

The **fix** is the name of an aggregate without a name not depending on the path the build reached the file by ("canonicalAggregateName", ClangFrontend.java:2699): the file is named by the path that names it everywhere else, and the aggregate by the position it stands at. The regression test is CxxAggregateNameTest (3 cases); with the fix reverted 2 of the 3 fail, and with the fix the module is green.

**The fiftieth round: a member that a library outside the project declares was a gap in the model.** A header of a project may name a type whose declaration lies in a file outside of the project: the header of the library that the project builds against. The model holds the type, for a file of the project names it, but it does not hold the members of that type, for the file that declares them is not one of the files of the project. The C library of musl is read that way: `struct timespec` is declared in a header of the library that the corpus does not contain, and a header of the corpus names it without declaring it, so the model holds a `timespec` that has no members at all. Every read of `tv_sec` or of `tv_nsec` was then a gap in the model: the C library of musl held **65** of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 821 | **821** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 378 | **9 378** |
| the type references | 2 793 | **2 793** |
| references in total | 16 174 | **16 109** |
| unresolved | 216 | **151** |
| completeness | 98.66% | **99.06%** |
| findings | 1 475 | **1 475** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 369 / 6 521 = 96.76% | 6 369 / 6 456 = 98.65% |
| CALL method call | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **65 gaps** are gone: every one of them was a read of a member that a file outside the project declares. The **65 references** that go with them are gone as well, for the read of a member of a library is neither a reference that was resolved nor a gap in the model. The types of the model, its edges, its findings and its QDI do not move at all, and the analysis takes 292 seconds as before.

The **fix** is the access to a member carrying the file that declares it, and a member that a file outside the project declares not being a gap in the model ("isExternalMember", ClangFrontend.java:3510). The regression test is CxxExternalMemberTest (2 cases); with the fix reverted 1 of the 2 fails, and with the fix the module is green.

**The fifty-first round: a read of a local variable was a gap in the model.** The parser reports the name of the function that holds a local variable as the name of the owner of that variable, for the variable belongs to the function. The name of a function is not the name of a type, but when a type of the project is called the same as the function, the read of the local variable was looked for among the attributes of that type and was a gap in the model. The C library of musl holds such pairs: the structure `match` and the function `match` of the file that matches a file name, the structure `statx` and the function `statx` of the file that reads the state of a file, the structure `if_nameindex` and the function of the same name, and the structure `statvfs` and the function of the same name. Every read of a local variable of those functions was a gap in the model: the C library of musl held **83** of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 821 | **821** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 378 | **9 378** |
| the type references | 2 793 | **2 793** |
| references in total | 16 109 | **16 026** |
| unresolved | 151 | **68** |
| completeness | 99.06% | **99.58%** |
| findings | 1 475 | **1 475** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 369 / 6 456 = 98.65% | 6 369 / 6 373 = 99.94% |
| CALL method call | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **83 gaps** are gone: every one of them was a read of a local variable of a function that has the name of a type of the project. The **83 references** that go with them are gone as well, for the read of a local variable is neither a reference that was resolved nor a gap in the model. The types of the model, its edges, its findings and its QDI do not move at all. The analysis takes 309 seconds instead of 292: the reading of a local variable is read on its own now, and the machine was busy with the push of the round before it.

The **fix** is the access to a member keeping the kind of the declaration that holds it, and a variable that a function holds not being an attribute of a type. The regression test is CxxLocalVariableTest (2 cases); with the fix reverted 1 of the 2 fails, and with the fix the module is green.

**The fifty-second round: a call through a pointer was a gap in the model.** The parser reports the name that a call names, and the name of a call through a pointer is the name of a variable, of a parameter or of a member that holds the pointer. The frontend looked for that name among the members of the project, found nothing and called the call a gap in the model. The C library of musl holds such calls in many places: the file operations of the library go through the pointers that the structure of a file holds (write, read, seek and close), the search of a table goes through a pointer that a parameter holds (cmp, compar) and the walk of a tree through another one (action), and the threads of the library go through the pointers that their own functions hold (func, fn, cb, callback, prepare, parent, child, start, init, notify). Every one of them was a gap in the model: the C library of musl held **64** of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 821 | **821** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 378 | **9 372** |
| the type references | 2 793 | **2 793** |
| references in total | 16 026 | **15 962** |
| unresolved | 68 | **4** |
| completeness | 99.58% | **99.97%** |
| findings | 1 475 | **1 475** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 369 / 6 373 = 99.94% | 6 369 / 6 373 = 99.94% |
| CALL method call | 5 688 / 5 752 = 98.89% | 5 688 / 5 688 = 100% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **64 gaps** are gone: every one of them was a call through a pointer. The **64 references** that go with them are gone as well, for a call through a pointer names no member of the project: it is neither a reference that was resolved nor a gap in the model. The **6 edges** that go with them are gone too: they were the edges of the calls that named no member. The types of the model, its findings and its QDI do not move at all, and the analysis takes 297 seconds instead of 309.

The **fix** is the call keeping the kind of the declaration that it names, and a callee that is not a function not being a call to a member of the project. The regression test is CxxFunctionPointerCallTest (2 cases); with the fix reverted 1 of the 2 fails, and with the fix the module is green.

**The fifty-third round: the owner of an attribute was not the type that declares it.** The name of a declaration may change with the macros of the build: `include/signal.h` of the C library of musl defines `__ucontext` as `ucontext`, so the structure that `arch/x86_64/bits/signal.h` declares is called `__ucontext` when that header is read on its own and `ucontext` when the file that includes it is read. The model held both of them, and the one that the read of an attribute names is the one that has no members: the attributes of the structure are in the reading that has the declaration of the file. The C library of musl held **4** gaps of this kind: the reads of `uc_mcontext` and of `uc_sigmask` in `src/thread/pthread_cancel.c`.

The place where a declaration stands does not change with the macros of the build, and it is what tells one declaration from another. The file that holds it is named in one way as well. The build reaches a header through an include path of its own, and the parser hands out the path in the spelling of that path (`arch/x86_64\bits/signal.h`), while the same header read on its own carries the spelling of the file system (`arch/x86_64/bits/signal.h`). The two spellings name one file, and the frontend held them apart: the place of the declaration of the owner was in the model twice, and the read of an attribute found neither of them.

The corpus of the round is the **C library of musl** again - the same 1386 files, 1060 translation units and 303 headers - and it was measured twice on the same machine, with the only difference being the state of the fix.

| The whole library | With the fix off | With the fix on |
|---|---|---|
| the types of the model | 821 | **821** |
| the members of the model | 3 667 | **3 667** |
| the attributes of the types | 3 319 | **3 319** |
| the complexity of all the members | 10 662 | **10 662** |
| the lines of code | 55 671 | **55 671** |
| the packages of the model | 56 | **56** |
| edges of the model | 9 372 | **9 374** |
| the type references | 2 793 | **2 793** |
| references in total | 15 962 | **15 962** |
| unresolved | 4 | **0** |
| completeness | 99.97% | **100%** |
| findings | 1 475 | **1 475** |
| the exposed state criterion | 64 | **64** |
| QDI | 2 897.53 | **2 898.33** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD attribute access | 6 369 / 6 373 = 99.94% | 6 373 / 6 373 = 100% |
| CALL method call | 5 688 / 5 688 = 100% | 5 688 / 5 688 = 100% |
| GLOBAL global access | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

The **4 gaps** are gone: every one of them was the read of an attribute whose owner was named by a declaration that the macros of the build had renamed. The **references** do not move: a read that was a gap becomes a read that was resolved, and the count of the references of the model is the same. The **2 edges** that are new are the reads of the two attributes of the structure of the context of a signal, and the **0.80 points** of the QDI that are new are the state of those two reads: the score of a defect follows the state of the model, while the findings themselves do not move at all - 1 475 before and 1 475 after, of the same kinds. The analysis takes 290 seconds instead of 297.

**The fix** is the owner of an attribute being looked up by the place where it is declared, with the name of the owner as the fallback, and the path of a file being written in one way before it is used as a key. The regression test is CxxRenamedDeclarationTest (2 cases); with the fix reverted 1 of the 2 fails, and with the fix the module is green.

**The fifty-fourth round: the Rust registry.** The corpus of the round is new: **18 crates of the Rust registry**, taken from static.crates.io (libc, syn, serde, regex, clap, itertools, quote, toml, memchr, log, bitflags, anyhow, smallvec, once_cell, heck, thiserror and futures - 544 files and 258 488 lines of source). The frontend of Rust reads the source of every file and follows the names that the `use` declarations bind; there is no build to run and no compilation database to read.

**The name that a declaration writes was a gap in the model.** The frontend looked for the type that a name names among the types of the project, and the names that the source itself declares were not among them: the type parameter of a function and the type parameter of an implementation were not declared at all, and every mention of one was a gap. The names that a `use` declaration brings in from another module were gaps as well, and so were the types that are written with a module the project does not hold (`std::fmt::Formatter`). The corpus held **50 608** gaps, and **3 973** of them were of this kind.

**A blanket implementation was another type's member.** A name that the model does not hold was looked for by its name alone, and an implementation of a type parameter (`impl<T> Trait for T`) found a type named `T` in another crate: the members of the implementation were hung on a type of another crate, and **36** of them were in the wrong place. The members of such an implementation belong to no type, and they are the functions of the module that implements them.

The same corpus was measured twice on the same machine, with the only difference being the state of the fix.

| The whole corpus | With the fix off | With the fix on |
|---|---|---|
| the packages of the model | 715 | **715** |
| the types of the model | 711 | **711** |
| the methods of the model | 5 388 | **5 413** |
| the free functions of the model | 1 813 | **1 884** |
| the lines of code | 55 952 | **56 087** |
| the complexity of all the members | 9 972 | **9 999** |
| the calls of the model | 13 014 | **13 057** |
| edges of the model | 6 756 | **7 053** |
| references in total | 59 016 | **55 745** |
| unresolved | 50 608 | **46 635** |
| completeness | 14.25% | **16.34%** |
| findings | 1 343 | **1 341** |
| QDI | 2 988.73 | **2 942.80** |

| Kind | With the fix off | With the fix on |
|---|---|---|
| TYPE type reference | 1 589 / 52 030 = 3.05% | 1 454 / 47 922 = 3.03% |
| FIELD attribute access | 2 056 / 2 083 = 98.70% | 2 056 / 2 083 = 98.70% |
| CALL method call | 4 326 / 4 326 = 100% | 5 198 / 5 198 = 100% |
| INHERIT inheritance | 256 / 396 = 64.65% | 221 / 361 = 61.22% |
| GLOBAL global access | 181 / 181 = 100% | 181 / 181 = 100% |

The **3 973 gaps** are gone: every one of them was the mention of a name that the source declares itself or a name that the source brings in from elsewhere. The **3 271 references** that go with them are gone as well, for a name of that kind is neither a reference that was resolved nor a gap in the model. The **450 calls** that are new are the calls of the members of the blanket implementations, which the model holds as the functions of their module now, and the **36 members** that were hung on a type of another crate are in the right place. The findings go from 1 343 to **1 341** and the QDI from 2 988.73 to **2 942.80**, for the members that were counted in the wrong place are counted in the right one now.

The **fix** is the type parameters of a function and of an implementation being declared, the names that a `use` declaration binds and the types that are written with a module the project does not hold not being gaps, and the members of an implementation of a type parameter belonging to the module. The regression test is RustOutsideTypeTest (2 cases); with the fix reverted 1 of the 2 fails, and with the fix the module is green.

**What the round leaves open.** The completeness of the model of the corpus is **16.34%**, and the reason is a kind of type that the frontend does not read: a **type alias** (`type c_int = i32;`) is a type of the project, and the model holds no type for it. The `libc` crate is written that way from top to bottom, and its aliases are the bulk of the gaps that are left.

**The fifty-fifth round: the paths of Rust.** The corpus is the Rust registry of the round before, and the round is about the way Rust writes a path. Rust writes the way into its own tree with three words: `crate` names the root of the crate, `self` names the module the name is used in, and `super` names the module above it. The frontend looked for a module of that name among the modules of the project, and there is none: a type that is written with one of them was neither resolved nor a gap - it was lost.

**The name that a path names is very often a name that another declaration binds.** `pub use crate::error::Error;` in the crate root makes `crate::Error` the type that lives in the `error` module, and the frontend held no binding: it could not follow the name to the module that holds the type. The same holds for the names that a `use` declaration imports, and a name that a module brings in from elsewhere shadows a module of the project of the same name: `use core::fmt::{self, Debug};` makes `fmt` the module of the standard library and not the module `fmt` of the crate, and the frontend read the local one - so `fmt::Formatter` was a gap of the model although it is a type of the standard library.

**The fix** is the root of every crate being known (the file the crate is built from), a path that starts with `crate`, `self` or `super` being resolved to a module of the project, and a use declaration binding a name to a path: the model follows the binding to the module that holds the type, and a binding that stands for a module of another crate or of the standard library is not a gap. The regression test is RustCratePathTest (2 cases); with the fix reverted 2 of the 2 fail, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 1 454 / 47 922 = 3.03% | 1 598 / 50 035 = 3.19% |
| FIELD attribute access | 2 056 / 2 083 = 98.7% | 2 097 / 2 124 = 98.73% |
| CALL method call | 5 198 / 5 198 = 100.0% | 5 327 / 5 327 = 100.0% |
| INHERIT inheritance | 221 / 361 = 61.22% | 220 / 224 = 98.21% |
| GLOBAL global access | 181 / 181 = 100.0% | 183 / 183 = 100.0% |
| the completeness of the model | 16.34% (55 745 references, 46 635 unresolved) | 16.28% (57 893 references, 48 468 unresolved) |
| the edges of the model | 7 053 | 7 348 |
| the members of the model | 7 297 | 7 327 |

The **1 833 gaps** that are new are the references that the model used to drop: it sees now the paths and the bindings it could not read, and it reports the ones it cannot hold. The **136 inheritance gaps** that are gone are the promises that a path names - `impl fmt::Display for X` reaches the promise of the standard library now, and not the promise of a module of the project that carries the same name. The **295 edges** that are new are the dependencies of the names that the `use` declarations bind, and the **144 type references** that are resolved are the ones that a path or a binding names. The **30 members** that are new are the members of the implementations whose owner a name binds: the `impl Error` of the crate root of *anyhow* had no owner at all, and its 25 methods were not in the model. The findings go from 1 341 to **1 342** and the QDI from 2 942.80 to **2 961.62**.

**What the round leaves open.** The gaps of the corpus are **48 468**, and the biggest group among them is a kind of type that the frontend does not read: a **type alias** (`type c_int = i32;`) is a type of the project, and the model holds no type for it. The `libc` crate is written that way from top to bottom, and its aliases are the bulk of the gaps that are left.

**The fifty-sixth round: the aliases of Rust.** The corpus is the Rust registry of the round before, and the
round is about the second name that Rust gives to a type. A declaration of the form `type c_int = i32;`
declares a name of the project, and every type that is written with that name writes a type of the project.
The frontend did not read the declaration at all: the name was not in the model, so every reference to it was
a gap of the model, and the type the name stands for was not a dependency of the model either. The registry
holds **2 796** alias declarations in the 18 crates of the corpus.

**The fix** is the alias being registered as a type of the project with the kind ALIAS, the type parameters
it declares being declared, and the type it stands for being recorded as a reference: the edge between the
alias and the type is a dependency of the project. A value whose type is an alias is a value of the type the
alias stands for, so a call made on such a value reaches the member of that type. The regression test is
RustTypeAliasTest (4 cases); with the fix reverted 4 of the 4 fail, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 1 598 / 50 035 = 3.19% | 10 929 / 50 433 = 21.67% |
| FIELD attribute access | 2 097 / 2 124 = 98.73% | 2 097 / 2 124 = 98.73% |
| CALL method call | 5 327 / 5 327 = 100.0% | 5 741 / 5 741 = 100.0% |
| INHERIT inheritance | 220 / 224 = 98.21% | 244 / 248 = 98.39% |
| GLOBAL global access | 183 / 183 = 100.0% | 183 / 183 = 100.0% |
| the completeness of the model | 16.28% (57 893 references, 48 468 unresolved) | 32.68% (58 729 references, 39 535 unresolved) |
| the edges of the model | 7 348 | 8 438 |
| the members of the model | 7 327 | 7 362 |

The **8 933 gaps** that are gone are the references to the names that the aliases declare: an alias is a type of
the project now, and the code that writes the name writes a type of the project. The **1 090 new edges** are
the dependencies of the aliases on the types they stand for, and the **414 calls that are resolved now** are
the calls that are made on a value whose type is an alias: they reach the member of the type the alias stands
for. The types of the model go from 711 to **2 871**, because the aliases are types, and the members go from
7 327 to **7 362**: the implementations whose owner is an alias had no owner at all before, and their members
were left out of the model. The findings go from 1 342 to **1 409** and the QDI from 2961.62 to **3259.09: the model holds 2 160 types and 35 members more, and every type and every member of the model is a candidate for the rules.

**What the round leaves open.** The gaps of the corpus are **39 535**, and the samples of the audit say what they are. The biggest group is the
absolute path of Rust: `::c_int` names the type of the crate root, the frontend reads the path as the name
alone, and *libc* declares `c_int` in thirteen platform modules, so the name alone cannot tell the types apart.
The second group is the types that a macro invocation declares: the AST of *syn* is written
`ast_enum_of_structs! { ... }`, and the frontend reads no macro.

**The fifty-seventh round: the scope of a name in Rust.** The corpus is the Rust registry of the round before, and
the round is about the places a name can be used in. Rust writes a module inside another one, and the items of the
outer module are in scope in the inner one: a name that the crate root declares is used in a module of the crate
without a path, and the name stands for the one the nearest module that declares it holds.

**The frontend looked for the name in the module it was used in**, and in the whole project when one type carried
it; the modules above were not among the places it looked. The *libc* crate declares `c_int` in thirteen platform
modules and writes `::c_int` in the modules of the platform, and the name could not tell the types apart: 264 of
the 500 samples of the audit were names of that shape.

**The fix** is the lookup of a name walking up the modules that hold it - the module itself first, and then the
module above it, up to the root of the crate - and a name that a use declaration binds being bound by the nearest
module that binds it, in the module and in the ones above it. The regression test is RustScopeTest (1 case); with
the fix reverted the case fails, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 10 929 / 50 433 = 21.67% | 47 112 / 50 773 = 92.79% |
| FIELD attribute access | 2 097 / 2 124 = 98.73% | 2 099 / 2 126 = 98.73% |
| CALL method call | 5 741 / 5 741 = 100.0% | 5 674 / 5 674 = 100.0% |
| INHERIT inheritance | 244 / 248 = 98.39% | 247 / 251 = 98.41% |
| GLOBAL global access | 183 / 183 = 100.0% | 183 / 183 = 100.0% |
| the completeness of the model | 32.68% (58 729 references, 39 535 unresolved) | 93.74% (59 007 references, 3 692 unresolved) |
| the edges of the model | 8 438 | 9 322 |
| the members of the model | 7 362 | 7 370 |

The **35 843 gaps** that are gone are the references to the names that the outer modules declare: a name of the
crate root is used in a module of the crate without a path, and the model follows the modules that hold the name
now. The **884 new edges** are the dependencies of those names - the alias `__u64` of *libc* reaches the type of
the module above it, for instance. The calls that are resolved go from 5 741 to **5 674**: the type of the receiver
of a call is known more often now, and a call that reaches no member of the type of its receiver is not a coupling
the model counts - 67 of the calls it counted before were reaching a member of another type by the coincidence of
their name. The members of the model go from 7 362 to **7 370**. The findings go from 1 409 to **1 420** and the QDI from 3259.09 to **3279.57**.

**What the round leaves open.** The gaps of the corpus are **3 692**, and the samples of the audit say what they are. The biggest group is the types
that a macro invocation declares: the AST of *syn* is written `ast_enum_of_structs! { ... }`, and the frontend
reads no macro. The second group is the absolute path of Rust: `::c_void` names the type of the crate root, and
the crate root of *libc* hands its types out with a glob (`pub use unix::*;`) that the frontend does not follow.

**The fifty-eighth round: the declarations a macro block holds in Rust.** The corpus is the Rust registry of the round before,
and the round is about the declarations a module holds in another place than the module itself. Rust writes a declaration
in two ways: outside of a macro, and inside the body of a macro invocation.

**The frontend read no macro at all**, and a glob import handed out no name. The body of an invocation may hold the
declarations of the module that holds it - the *libc* crate writes its platform modules and the re-exports of their
names in the body of a `cfg_if!` block, and *syn* writes the types of its syntax tree in the body of a macro - and
363 of the 500 samples of the audit were the types that the macros of *syn* declare. The crate root of *libc* holds the
names of its platform modules only through a glob, and writes `::c_void` and `::FILE` in the modules of the platform:
80 of the 500 samples were names of that shape.

**The fix** is the body of a macro invocation being read with the grammar of the language - the items it holds are the
declarations of the module that holds the invocation, and the body of a block that takes a shape of its own holds a
block for every platform, and the blocks are read one by one - and a glob import handing out the names of the module it
names, every name being bound in the module that holds the import and standing for the thing it stands for in the
module that declares it. The regression test is RustGlobTest (2 cases); with the fix reverted the cases fail, and with
the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 47 112 / 50 773 = 92.79% | 64 211 / 64 679 = 99.28% |
| FIELD attribute access | 2 099 / 2 126 = 98.73% | 5 770 / 5 799 = 99.5% |
| CALL method call | 5 674 / 5 674 = 100.0% | 7 844 / 7 844 = 100.0% |
| INHERIT inheritance | 247 / 251 = 98.41% | 647 / 651 = 99.39% |
| GLOBAL global access | 183 / 183 = 100.0% | 207 / 207 = 100.0% |
| the completeness of the model | 93.74% (59 007 references, 3 692 unresolved) | 99.37% (79 180 references, 501 unresolved) |
| the edges of the model | 9 322 | 23 444 |
| the members of the model | 7 370 | 8 522 |

The **3 191 gaps** that are gone are the references to the names that the bodies of the macro invocations hold: the types that the macros of *syn* declare, and the names that the platform modules of *libc* hand out with a glob. The **14 122 new edges** are the dependencies of those names, and the types of the model go from 2 871 to **5 532** - the bodies declare 2 661 types that the model did not hold, and 1 152 members. The references in total go from 59 007 to **79 180**, the type references that are resolved from 47 112 to **64 211**, and the calls that are resolved from 5 674 to **7 844**. The findings go from 1 420 to **4 942**: the rules see the members of a crate that the model did not hold at all. The findings go from 1 420 to **4 942** and the QDI from 3279.57 to **9011.59**.

**What the round leaves open.** The gaps of the corpus are **501**, and the samples of the audit say what they are. The biggest group is the variants of the syntax tree enumerations of *syn*: the AST of *syn* is a tree of enumerations, and the frontend reads the name of a variant - `Expr::Ident` - as the name of a type. The second group is the names that a use declaration binds at the root of the crate: *libc* writes `use {c_long, register_t};`, and the names of such a declaration stand for the names of the crate root. The third group are the types of the standard library that the model of the project does not miss - `Display`, `Debug`, `Cow`, `PhantomData` - and the function pointer types that the reader reads as a name of their own.

**The fifty-ninth round: the names a use declaration binds in Rust.** The corpus is the Rust registry of the round before,
and the round is about the names that a `use` declaration binds. A `use` declaration binds a name to the thing it names.

**The frontend stopped at the binding.** A path of one segment names a thing in the scope the name is used in, and the lookup
of the name did not walk up the modules that hold it; the chain of the bindings was not followed, so a name that comes from
another crate in the end was counted as a gap; and the path a name stands for was thrown away when it named a module of
another crate. The *libc* crate writes `use {c_long, register_t};` in the module of a platform, and the names of such a
declaration stand for the names of the crate root: 32 of the 500 samples of the audit were names of that shape.

**The fix** is a path of one segment naming a thing in the scope - the lookup of the name walking up the modules that hold
it - the chain of the bindings being followed until it ends, a name whose chain ends in a module that is not one of the
project being a name of another crate and not a gap, and the path a name stands for being written as an absolute path. The
regression test is RustBindingTest (3 cases); with the fix reverted the cases fail, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 64 211 / 64 679 = 99.28% | 64 243 / 64 605 = 99.44% |
| FIELD attribute access | 5 770 / 5 799 = 99.5% | 5 770 / 5 799 = 99.5% |
| CALL method call | 7 844 / 7 844 = 100.0% | 7 844 / 7 844 = 100.0% |
| INHERIT inheritance | 647 / 651 = 99.39% | 645 / 649 = 99.38% |
| GLOBAL global access | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| the completeness of the model | 99.37% (79 180 references, 501 unresolved) | 99.5% (79 104 references, 395 unresolved) |
| the edges of the model | 23 444 | 23 444 |
| the members of the model | 8 522 | 8 522 |

The **106 gaps** that are gone are the references to the names that a `use` declaration binds: the names of the crate root that a declaration of one segment stands for, and the names that another crate brings in through a chain of bindings. The gaps of the corpus are **395**, and the samples of the audit say what they are. The biggest group is the types of the syntax tree of *syn*: the AST of *syn* is a tree of enumerations, and the macro that declares them writes a marker of its own after the name of every type - `pub struct ExprRange #full { ... }` - and the body of the macro could not be read, so every one of those types was a gap of the model: **285** of the 395 samples. The second group is the function pointer types, that the reader reads as a name of their own - `FnOnce() -> T` is the trait of the prelude, read as a type of the project: **41** samples. Then come the attributes of the types of other crates (**29** samples) and the supertypes of another crate (**4** samples). The findings go from 4 942 to **4 942** and the QDI from 9011.59 to **9008.1**.

**What the round leaves open.** The round leaves the types that a macro declares with a marker of its own - `pub struct ExprRange #full { ... }` - unread, and the function pointer types - `FnOnce() -> T` - read as the names of types of their own. The first is a body that takes a shape of its own, like the body of a `cfg_if!` block, and the second is a name that is written with an argument list after it.

**The sixtieth round: the markers a macro writes in Rust.** The corpus is the Rust registry of the round before,
and the round is about the shape of the body of a macro invocation, and about the name of a type that is written
with a list of arguments.

**A macro may write a marker of its own.** The *syn* crate writes `#full` behind the name of every type of its
syntax tree - `pub struct ExprRange #full { ... }` - and the grammar of the language knows no such marker, so the
body of the invocation could not be read and every type the macro declares was a gap of the model: 243 of the 395
samples of the audit were names of that shape. A type that is written with a list of arguments - a function
pointer - is named by the trait that stands in front of the list, and the reader read the whole thing as a name of
its own: 41 of the 395 samples were names of that shape.

**The fix** is the body of an invocation being read without the markers it holds - a hash that stands in front of a
name is a marker, and the name behind it tells the model nothing - and the name of a type that is written with a
list of arguments being the part that stands in front of the list. The regression test is RustMarkerTest (2 cases);
with the fix reverted the cases fail, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 64 243 / 64 605 = 99.44% | 64 583 / 64 653 = 99.89% |
| FIELD attribute access | 5 770 / 5 799 = 99.5% | 6 505 / 6 534 = 99.56% |
| CALL method call | 7 844 / 7 844 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT inheritance | 645 / 649 = 99.38% | 716 / 720 = 99.44% |
| GLOBAL global access | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| the completeness of the model | 99.5% (79 104 references, 395 unresolved) | 99.87% (80 202 references, 103 unresolved) |
| the edges of the model | 23 444 | 24 679 |
| the members of the model | 8 522 | 8 692 |

The **292 gaps** that are gone are the references to the types that the macros of *syn* declare with a marker of their own - the 25 types of the syntax tree that are written `pub struct ExprRange #full { ... }` - and the references to the function pointer types, that are named by the trait that stands in front of the list of their arguments. The gaps of the corpus are **103**, and the samples of the audit say what they are. The biggest group is the punctuation of *syn*: the crate declares the types of its delimiters - `token::Paren`, `token::Brace` and `token::Bracket` - in a table of its own, that the grammar of the language cannot read: **35** of the 103 samples. The same number of samples are the names of the standard library and of the other crates - `Display`, `Error`, `Regex` - that the model of the project does not hold. Then come the attributes of the types of other crates (**29** samples) and the supertypes of another crate (**4** samples). The findings go from 4 942 to **4 998** and the QDI from 9008.1 to **9154.72**.

**What the round leaves open.** The round leaves three things open. The delimiter types of *syn* - `token::Paren`, `token::Brace` and `token::Bracket` - are declared in a table of the macro's own, that the grammar of the language cannot read. A promise is written with the module it belongs to - `impl fmt::Display` - and the module is dropped, so that the name of a trait of the standard library looks like the name of a type of the project. And the attributes of the types of the other crates are still gaps.

**The sixty-first round: the declarations in the body of a function in Rust.** The corpus is the Rust registry of the round
before, and the round is about the declarations that stand in the body of a function.

**A declaration in the body of a function was no declaration at all.** Rust writes a declaration in the body of a function
as well: a structure, an enumeration, or a name that a use declaration binds. The *smallvec* crate declares
`struct DropOnPanic<T> { ... }` in the body of one of its methods, the *log* crate declares `struct Get<'a, K, V> { ... }` in
the body of one of its functions, and the frontend read the body of a function as a body and nothing more: 11 of the 103
samples of the audit were names of that shape.

**The fix** is the declarations that stand in the body of a function being the declarations of the module that holds the
function: a structure that the body declares is a type of the module, and a name that a use declaration in the body binds is
bound in the module. The regression test is RustLocalTest (2 cases); with the fix reverted the cases fail, and with the fix
the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 64 583 / 64 653 = 99.89% | 64 703 / 64 762 = 99.91% |
| FIELD attribute access | 6 505 / 6 534 = 99.56% | 6 505 / 6 534 = 99.56% |
| CALL method call | 8 088 / 8 088 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT inheritance | 716 / 720 = 99.44% | 716 / 720 = 99.44% |
| GLOBAL global access | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| the completeness of the model | 99.87% (80 202 references, 103 unresolved) | 99.89% (80 311 references, 92 unresolved) |
| the edges of the model | 24 679 | 24 748 |
| the members of the model | 8 692 | 8 692 |

The **11 gaps** that are gone are the references to the names that the bodies of the functions declare: the structures that the *smallvec* crate declares in the body of one of its methods, and the structures that the *log* and the *itertools* crates declare in the body of one of their functions. The gaps of the corpus are **92**, and the samples of the audit say what they are. The biggest group is the punctuation of *syn*: the crate declares the types of its delimiters - `token::Paren`, `token::Brace` and `token::Bracket` - in a table of its own, that the grammar of the language cannot read: **35** of the 92 samples. Then come the names of the standard library and of the other crates - `Display`, `Error`, `Regex` - among them the promises that are written with the module they belong to: **24** samples. Then come the attributes of the types of the other crates (**29** samples) and the supertypes of another crate (**4** samples). The findings go from 4 998 to **5 021** and the QDI from 9154.72 to **9178.95**.

**What the round leaves open.** The round leaves the names of the standard library and of the other crates - `Display`, `Error`, `Regex` - that the frontend cannot tell from the names of the project: a promise is written with the module it belongs to - `impl fmt::Display` - and the module is dropped, so that the name of a trait of the standard library looks like the name of a type of the project. The delimiter types of *syn* are declared in a table of the macro's own, and the attributes of the types of the other crates are still gaps.

**The sixty-second round: the module of a promise and the binding of a name in Rust.** The corpus is the Rust registry of the round
before, and the round is about the module a promise is written in, and about the binding that decides where a name comes from.

**A promise dropped the module it belongs to.** A promise names the trait whose members a value carries, and the trait is written with
the module it belongs to: `impl fmt::Display`, `impl std::error::Error`. The frontend dropped that module, and the name of a trait
of the standard library looked like the name of a type of the project: 9 of the 92 samples of the audit were names of that shape. And
a name that is written with a module of the project may be bound by a use declaration of that module to a name of another crate -
`inner::PhantomData`, where the module binds `PhantomData` to `core::marker::PhantomData` - and the frontend read the module of the
path and stopped there.

**The fix** is the promise keeping the module it is written in, and the binding of the module deciding where a name comes from: a name
that the module binds to another crate is a name of that crate, and not a type of the project. The regression tests are RustPromiseTest
(1 case) and RustBoundTest (1 case); with the fix reverted the cases fail, and with the fix the module is green.

| Measure | Before the fix | After the fix |
|---|---|---|
| TYPE type reference | 64 703 / 64 762 = 99.91% | 64 703 / 64 753 = 99.92% |
| FIELD attribute access | 6 505 / 6 534 = 99.56% | 6 505 / 6 534 = 99.56% |
| CALL method call | 8 088 / 8 088 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT inheritance | 716 / 720 = 99.44% | 716 / 720 = 99.44% |
| GLOBAL global access | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| the completeness of the model | 99.89% (80 311 references, 92 unresolved) | 99.9% (80 302 references, 83 unresolved) |
| the edges of the model | 24 748 | 24 748 |
| the members of the model | 8 692 | 8 692 |

The **9 gaps** that are gone are the references to the traits of the standard library that are written with the module they belong to: `fmt::Display` in the *bitflags* crate and in the *toml* crate, `fmt::Debug` and `std::error::Error` in the *log* crate. The gaps of the corpus are **83**, and the samples of the audit say what they are. The biggest group is the punctuation of *syn*: the crate declares the types of its delimiters - `token::Paren`, `token::Brace` and `token::Bracket` - in a table of its own, that the grammar of the language cannot read: **35** of the 83 samples. Then come the names of the standard library and of the other crates - `Unstructured`, `Iter`, `Regex`, `Frame` - among them the names that are written with the crate they belong to as the first segment of their path: **15** samples. Then come the attributes of the types of the other crates (**29** samples) and the supertypes of another crate (**4** samples). The findings go from 5 021 to **5 021** and the QDI from 9178.95 to **9178.95**.

**What the round leaves open.** The round leaves the delimiter types of *syn* - `token::Paren`, `token::Brace` and `token::Bracket` - that are declared in a table of the macro's own, that the grammar of the language cannot read. The names of the standard library and of the other crates that are written with the crate they belong to as the first segment of their path - `arbitrary::Unstructured`, `backtrace::Frame` - are names of another crate, and the frontend has to tell them from the names of the project. The attributes of the types of the other crates are still gaps, and so are the supertypes of another crate.

### 12.7 Calibrating the exposed state on nine real projects: one threshold per language

The section 12.6 ends with the evidence that one criterion with one threshold says nothing in
nine languages. This section is the answer: the criterion is a rule of all nine languages now
(`EXPOSED_STATE`), and **every language has its own threshold**, measured on a real
project of that language.

**The method.** The threshold of a language is **the smallest number of public attributes at
which the criterion reports at most two percent of the types of a real project of that
language**. The two percent are the budget of the false positives: the criterion may report
that share of the types of a real project at the most, and the threshold is the smallest
bound that keeps it there. A bound of three is the least that counts, because three public
attributes are the least that the candidate of the gap list called state.

**The shape of the criterion** is the one of the candidate of the gap list - every attribute
public, at most two methods - with three exceptions that the measurement forced:

* **the interfaces are left out**: the properties of an interface are a promise and not the
  state of an object, and an interface that hands out its properties hands out nothing.
* **the enums are left out**: the constants of an enum are singletons that cannot be written,
  and ten of the eleven candidates of `java.util` were enums.
* **Kotlin counts the members that are not accessors**: the compiler writes the accessor of
  every property, so a Kotlin type that hands out five properties has five members as well and
  the criterion of at most two members would never hold - the rule of Kotlin asks for at most
  two members that are not accessors.

**The nine corpora** are real projects and not samples: the public API of the JDK 25 (the
`java.util`, `java.lang`, `java.io`, `java.nio`, `java.net`, `java.time`, `java.text` and
`java.math` packages, 1 409 files), the standard library of Kotlin 2.0.21, the gin framework 1.10.0,
the standard library of Python 3.15, the zod library 3.23.8, the `lib/` directory of npm, the samples of
the applications of OpenHarmony, the serde crate 1.0.210 and the fmt library 10.2.1.

| Language | Corpus | Types | The types that match the shape | The threshold | Reported | The share |
|---|---|---|---|---|---|---|
| Java | the public API of the JDK 25 | 2 778 | 9 | 3 | 5 | 0.18% |
| Kotlin | the standard library of Kotlin 2.0.21 | 660 | 225 | 5 | 12 | 1.82% |
| C/C++ | the fmt library 10.2.1 | 1 618 | 107 | 3 | 17 | 1.05% |
| Rust | the serde crate 1.0.210 | 123 | 5 | 3 | 2 | 1.63% |
| Go | the gin framework 1.10.0 | 143 | 59 | 5 | 2 | 1.40% |
| Python | the standard library of Python 3.15 | 9 220 | 2 162 | 6 | 171 | 1.85% |
| JavaScript | the `lib/` directory of npm | 82 | 37 | 7 | 1 | 1.22% |
| TypeScript | the zod library 3.23.8 | 471 | 241 | 9 | 8 | 1.70% |
| ArkTS | the samples of the applications of OpenHarmony | 918 | 264 | 10 | 13 | 1.42% |

**The same ruler, before and after**:

| Language | the single threshold of 3 | the threshold of the language |
|---|---|---|
| Java | 0.18% | 0.18% |
| Kotlin | 5.30% | 1.82% |
| C/C++ | 1.05% | 1.05% |
| Rust | 1.63% | 1.63% |
| Go | 6.99% | 1.40% |
| Python | 6.74% | 1.85% |
| JavaScript | 36.59% | 1.22% |
| TypeScript | 21.66% | 1.70% |
| ArkTS | 15.14% | 1.42% |

**The band is one band now**: the criterion reports between 0.18% and 1.85% of the types of
the nine projects, where the single threshold of 3 reported between 0.18% and 36.59% - two
orders of magnitude apart. The threshold of a language says how many public attributes a
class of that language may hand out before its state counts as exposed, and the number
differs for every language because the idioms differ: the code of the JDK hides its state
behind private fields, the code of Python keeps its state in attributes, and the components
of ArkTS are written as a tree of public properties.

**Two of the nine corpora say something about themselves.** The standard library of Kotlin
is written by a compiler that writes the accessor of every property, so the criterion of
Kotlin counts the members that are not accessors: 225 of its 660 types match the shape, and
the rule reports the 12 of them that hand out five properties or more (1.82%). Kotlin is the
language that needed a shape of its own. The JavaScript
of npm reports one type of 82 - the criterion is not the false-positive machine it was with
the single threshold of 3 (30 of 82).

**What the rule costs.** The criterion reads three measures that the model holds already
(`NPA`, `NOA` and `NOM` - `NOM_NONACC` in Kotlin, where the accessor of a property is a
member as well) and two facts that the frontends record already (whether the type is an
interface and whether it is an enum), so it costs nothing at run time. Its severity band
doubles the threshold of the language, so a type that hands out twice as much state is
reported as a severe one.

**The defect is planted.** The seeded corpus of the accuracy audit (F3) holds a type that
hands out three public attributes and does nothing else, and the truth says that the rule
has to report it; the type of the shotgun surgery hands out its attributes as well, so the
truth names that one too. The calibration of the rules over the corpus is 44 planted
defects, 44 found, 0 false positives and 0 misses.

**The C++ corpus needed a repair of its own.** The analysis of the fmt library ended in a
stack overflow: the frontend of C and C++ walked the tree of the expressions of a call
without a guard against the cycles that the identity of a cursor can create (two cursors of
the same kind, with the same name and on the same lines, share one identity, and a cursor
may then be found among its own children). The walk now remembers the cursors it has been
through and stops at a depth of 200, and the library is analysed to the end.



### 12.8 Calibrating the module criteria at the granularity of the package

The four module defects of inFusion - God Module, Blob Module, Data Module and Schizophrenic
Module - need a module. The model of this tool has no module: **the module of inFusion is read
as the package of the model**, and the reading is defined by this tool (the mechanism analysis
maps a Java module to a Maven module and aggregates the classes of it; this tool aggregates the
types of a package instead, which is the granularity the model already has).

Two measures of the package scope carry the two halves of a module: `PACKAGE_ATTRIBUTES` (what
the package holds) and `PACKAGE_METHODS` (what the package does), and two more carry the sides
of the dependency: `CA` (the packages that depend on it) and `CE` (the packages it depends on).
Four criteria read them at the granularity of the package:

| Criterion | What it says | The numbers |
|---|---|---|
| `GOD_MODULE` | the package carries the behaviour of ten god classes | `package_cyclo >= 470` |
| `BLOB_MODULE` | the package is large and complicated at the same time | `package_loc > 1000 and package_cyclo > 100` |
| `DATA_MODULE` | the package holds data and no behaviour | `package_attributes >= 3 and package_methods == 0` |
| `SCHIZOPHRENIC_MODULE` | the package is used by many packages and uses many packages | `ca >= 5 and ce >= 5` |

The numbers were measured on nine real projects. The denominator is the number of the packages of
the project:

| Project | Packages | God Module | Blob Module | Data Module | Schizophrenic Module |
|---|---|---|---|---|---|
| this repository (Java) | 94 | 12 (12.77%) | 16 (17.02%) | 2 (2.13%) | 6 (6.38%) |
| the standard library of Python 3.15 | 173 | 38 (21.97%) | 66 (38.15%) | 6 (3.47%) | 28 (16.18%) |
| fmt (C/C++) | 52 | 4 (7.69%) | 5 (9.62%) | 3 (5.77%) | 2 (3.85%) |
| zod (TypeScript) | 13 | 2 (15.38%) | 2 (15.38%) | 0 (0.00%) | 0 (0.00%) |
| the `lib/` directory of npm (JavaScript) | 4 | 2 (50.00%) | 2 (50.00%) | 0 (0.00%) | 0 (0.00%) |
| the OpenHarmony samples (ArkTS) | 2468 | 1 (0.04%) | 6 (0.24%) | 14 (0.57%) | 520 (21.07%) |
| the Kotlin standard library | 75 | 4 (5.33%) | 4 (5.33%) | 0 (0.00%) | 9 (12.00%) |
| gin (Go) | 7 | 1 (14.29%) | 2 (28.57%) | 1 (14.29%) | 0 (0.00%) |
| serde (Rust) | 33 | 0 (0.00%) | 1 (3.03%) | 0 (0.00%) | 3 (9.09%) |

Four things are to be read out of this table.

First, **the god module is loud where the packages are big and quiet where they are small**: it
fires on 21.97% of the packages of the standard library of Python and on none of the 33 packages
of serde, whose packages are the modules of one crate. The threshold is the anchor of the class level criterion (VERY_HIGH = 47,
ten god classes), so it is the size of the package that decides, not its shape.

Second, **the data module is rare, and it is rare for a reason**: a package that holds constants
and no behaviour at all is rare in a language that has classes. The packages it found are the
packages of the test data of the standard library of Python (`test.test_import.data.package3`),
the package of the constants of a Bluetooth sample of ArkTS and the `json` package of gin. A
package that holds data *and* behaviour is not a data module - it is a normal package. **In Kotlin
it cannot be found at all**: the compiler writes an accessor for every property, so a package that
holds three attributes holds three methods as well and the criterion can never hold - the rule is
not in the rule set of Kotlin.

Third, **the schizophrenic module is the loudest of the four on a directory shaped project**: it
fires on 21.07% of the packages of the OpenHarmony samples, because a package of a sample
application is used by the packages around it and uses them as well. The criterion counts
packages, and a project that is shaped as a directory tree has many packages with five callers
and five callees. On a project that is shaped as a library it is quieter: 16.18% of the packages
of the standard library of Python, 12.00% of the ones of the Kotlin standard library, 9.09% of
the ones of serde.

Fourth, **the four criteria are in the rule set of every frontend now** (the gap list writes it
down as D216): they are the same criteria in the nine rule sets, and a test of the audit module
holds that (`ModuleCriteriaConsistencyTest`). The measures they read are computed by all nine
frontends as well.

The regression test of the criteria is `AccuracyCalibrationTest` of the audit module: the corpus
holds a planted defect of every kind (a god module of 48 types, a blob module of 14 types and a
data module of five constants), and the criteria find all of them without reporting one finding
that is not planted (50 planted defects, 50 found, 0 wrong, 0 missed, 36 rules measured).

## 13. The accuracy audit: can these numbers be taken

There are two kinds of numbers in an analysis report: the ones the frontend measured from the
source text, and the ones the metric engine derived from the model. The second kind is only as
good as the model, and the model is only as good as the references that were resolved. The
`audit` command puts that on the table.

### 13.1 The five kinds of reference

The references a frontend looks for come in five kinds. They are resolved in different ways and
they fail in different ways, and a ratio that mixes them says nothing:

| Kind | What it is | What it leaves in the model |
|---|---|---|
| **type reference** | the name of a type written in a signature, in a field type or in a local variable type | the REFER edges, the type of an attribute, the types of the parameters |
| **attribute access** | one read or one write of an attribute | the ACCESS edges, the data accesses of the members |
| **method call** | one call of a member | the CALL edges, the called methods and the called types of the members |
| **inheritance** | a supertype | the INHERIT edges, the supertypes of the types |
| **global access** | one read or one write of a global variable | the GLOBAL_ACCESS edges |

The eight frontends look for the **same** references now: type reference, attribute access, method
call and inheritance are all counted, and the six frontends that have global variables count the
**access to global data** as well (Java, which has none, declares the four). The kinds are still
resolved in different ways and fail in different ways, so the "model completeness" ratio is still not
comparable across languages -
it takes the audit to tell them apart before that becomes visible:

| Frontend | The kinds of reference it counts |
|---|---|
| Java | type reference, attribute access, method call, inheritance |
| C/C++ | type reference, attribute access, method call, inheritance, global access |
| Python | type reference, attribute access, method call, inheritance, global access |
| Go | type reference, attribute access, method call, inheritance, global access |
| Kotlin | type reference, attribute access, method call, inheritance, global access |
| TypeScript / JavaScript / ArkTS | type reference, attribute access, method call, inheritance, global access |

"Counted" is not "found": the frontend **declares** which kinds it looks for, so that "it looked
and found nothing" and "it never looked" are two different things - the first one is not a gap,
the second one means that the measures resting on it cannot be vouched for.

### 13.2 The three tables

| Table | Content |
|---|---|
| Resolution | the total, the resolved, the unresolved and the ratio of every kind of reference |
| The unresolved references | every reference that was not found: the file, the line, the name and the reason, grouped by file |
| The applicability of the measures | the scope, the number of entities, how many could be computed, how many could not, the number of zeros, the coverage and the smallest / middle / largest value of every measure |

The two counts of the last table are the part of "is it accurate" that the tool can answer today:
a measure that cannot be computed does not say that the code is clean, it says that the model does
not hold what the measure needs.

### 13.3 The kinds of reference a measure rests on are measured

A kind of reference is taken out of the model (the model is rebuilt without the edges and the
facts that kind produced) and every measure is computed again: the measures whose value changes
are the ones that read that kind. The table therefore **cannot drift away from the
implementation** - change the implementation and the table follows.

The two models are built **the same way**: the one that is measured and the ones that are masked
are both read back from the contract. That is not a detail: a model that a frontend built holds
things the contract does not write down (the package dependency edges a frontend links itself, for
one), and comparing it with a model that was read back from the contract does not measure the
masking - it measures the difference between two ways of building a model. Every kind of reference
would then look like it was depended upon. With both models built the same way, the only variable
between them is the kind that was taken out.

The method has a limit of sensitivity: **when two kinds of reference hold up the same number,
neither of them can be seen.** A package whose dependency comes from a call and from a type
reference at the same time keeps depending on the other package when either one of them is taken
out, so the number does not move and both entries stay empty - the table then says that the
measure rests on no kind of reference at all, while it does rest on one. Such a miss is
conservative: it never counts a kind that is not read, it only leaves a few dependencies unwritten.

"Is ATFD reliable" now has an answer: it rests on the attribute accesses, and the resolution of
the attribute accesses is how far it can be trusted.

### 13.4 The verdict has three states

| State | Meaning |
|---|---|
| `COMPLETE` | every kind of reference the measures rest on was counted, and every one of them was found |
| `INCOMPLETE` | some references were not found, or a kind the measures rest on was never counted; the findings name them |
| `UNMEASURED` | the frontend looked for no reference at all, so nothing can be said |

None of them carries an invented percentage: **the audit changes no threshold and produces no
defect**.

### 13.5 "Not counted" is not "resolved"

One thing has to be kept apart: **a frontend that never counted a kind of reference and a
kind of reference that was resolved entirely are two different things.**

Suppose a measure rests on the accesses of the attributes, and the frontend counts the
references of the types only and never the accesses of the attributes. The number of the
measure can still be computed - the facts are in the model - but nobody can say how well
the accesses behind it were resolved: the rate is empty, not 100%.

The audit names that case apart:

| Where | What |
|---|---|
| the `unmeasuredDependencies` of every measure | the kinds of reference the measure rests on that the frontend never counted |
| the `unmeasured` section at the top of the report | the kinds that were not counted and how many measures they touch |
| the verdict | as long as a kind a measure rests on was not counted, the verdict is not `COMPLETE` but `INCOMPLETE`, and it names the kinds |

The gain is that such a case **cannot hide**: a frontend that counts one kind of
reference less is found by the audit at once, instead of letting the report quietly hand
out a beautiful looking 100%.



## 14. The absolute ground truth: the measures checked on small samples

The section above asks whether the model is complete. This one asks the question that comes
before it: **are the numbers right**? A metric engine can get a formula wrong while the model is
complete, and a frontend can count a file wrongly, and neither error is **visible** in a report:
the numbers agree with each other, they are just not the numbers of the code.

### 14.1 There was no absolute truth before

When this round started, only 32 of the 105 metric ids carried an absolute assertion among the
636 tests of the repository, and **73 carried none at all**. The cross-language consistency test
asserts that "the same number of two languages is equal", so a set of frontends that is
**consistently** wrong passes it as well. Whether the numbers are right rested on "the same number
is in two places", not on "this number is this number".

### 14.2 Two layers of checking

| Layer | What it checks | Where the truth comes from | Coverage |
|---|---|---|---|
| the core metric engine | the formulas | the test writes the facts of the model down, the expectation is **computed by hand** from the definitions of this document | **all 106 metric ids** |
| the frontends | the counts | one small sample whose every number can be counted with a pencil | **10 to 11 cases per frontend, all eight** |

The core layer works on a hand-built model: every fact of the model (how many members, how many
attributes, how many related pairs, how many calls, how many packages) is written down by the
test, and the expectation is **computed by hand** from the definitions of sections 0 to 8 - never
copied from the output of the implementation. The meta test `everyMeasureHasAValueCountedByHand`
compares the metric registry with the set of checked metrics, and `missing` has to be empty -
**a metric that is added without a truth value fails the build from now on**.

The frontend layer reads a small sample of each language: Java is
`com/example/truth/Shop.java`, TypeScript is `truth/shop.ts`, Python is `truth/shop/models.py`,
Kotlin is `com/example/truth/models.kt`, Go is `truth/shop/models.go`, C++ is
`truth/shop/models.cpp`, ArkTS is `truth/shop.ets` and JavaScript is `jtruth/shop.js`. The
samples are a few dozen lines on purpose, and the comment of every member says the number it is
to get. What the tests assert is not "the report holds these measures" but the **facts**:
the complexity, the nesting depth, LOC/NLOC, the visibility, the decision about an accessor, the
coupling (ATFD / FDP / LAA / CBO / FANOUT / FANIN), and the package and system families.

### 14.3 The truth was computed, not copied

Every expectation was **computed by hand** from the definitions of this document. Nine
disagreements showed up in this round, and every one of them was **a mistake of the hand
computation, not of the implementation**:

| # | Where the hand computation was wrong | What the definition says |
|---|---|---|
| 1 | CM was taken to follow the calls | CM follows the **tight cohesion** (the shared attributes only): CM=2, NCM=1, LCOM_H=0.5 |
| 2 | a package that nobody depends on was given an in-degree of 1 | the in-degree is 0, IF=0.0, D=1.0, MIF=2/3 |
| 3 | a type of the coupling model was put in the wrong package | the wrong package moves the CALLERS and the INDIRECT_DEPS with it |
| 4 | `add` of the Java sample was given three parameters | it takes two |
| 5 | `CLIENT_CLASSES(goods)` of the Java sample was given 1 | 0: reading an attribute is not **calling** a member |
| 6 | `price` of the TypeScript sample was given sixteen lines | thirteen; the LOC of a type counts the **members** only, 22 and not 25 |
| 7 | `NOPUBM` of the TypeScript sample was given 3 | 4: the static `add` is public as well |
| 8 | the number of attributes of the Python sample was given as 3 | the shop holds two instance attributes and one class attribute |
| 9 | the Kotlin sample was put in the source root | the packages of Kotlin are built from the **directory**, not from the `package` statement |

Those nine are exactly what this kind of checking is for: **the implementation agrees with the
definitions**. Where the hand computation was wrong, the implementation did not follow it; where
it was right, the implementation matched it every time. In other words, the 106 ids and the eight
frontends now have an anchor that **cannot drift**: the moment the implementation changes, the
test turns red.

### 14.4 The facts of the languages that were pinned down on the way

The small samples also turned facts that used to live only in the implementation into assertions:

- **Kotlin**: the accessors the compiler writes for a property (`getX` / `setX`) are **members of
  the class**, the implicit constructor is a member as well and **has no lines of its own**
  (LOC=0); a function whose name looks like a getter (`getOpen`) is **not** an accessor - only a
  property is one.
- **Go**: the visibility has two levels and not four, and it is decided by the case of the first
  letter; the constructor is the **package level** member that the `NewXxx` convention names, and
  it does not belong to the type; an accessor is decided on the **body** of the member, not on its
  name.
- **C++**: an accessor is a member that either carries a conventional name (`getX` / `setX` /
  `isX` / `hasX`) or hands out an attribute of its own type under the name of that attribute; a
  constructor is never an accessor.
- **JavaScript**: the members of a class have **no** access level and are all PUBLIC, so both
  attributes are public and the NPA is 2 and not 1.
- **Python**: the visibility is decided by the number of underscores (`__x` private, `_x` of the
  module, the rest public), `__init__` is a constructor and a member, and a decorator is **not**
  counted in the lines of the member.

### 14.5 The numbers of the report are right as well

A right model does not make a right report: the report is another projection, and it writes the
measure of every entity into a table. A key written wrong or an entity written wrong leaves the
table consistent and wrong - the model is right and the report is not, and nothing in the report
shows it. The command line is therefore run over the small sample, and the **51 numbers** of the
report - of the type, of the member, of the package and of the system - are compared with the
truth that was counted by hand. That is a test as well, and it turns red like the others
(`JavaReportGroundTruthTest`).



## 15. The absolute ground truth of the report: nine languages, eight places

The section above pins the truth on the **measures**: every fact of the model has an
expectation that was computed by hand. This one pins the truth on the **report**: every
number of the table a reader actually sees is right.

### 15.1 The report is the third place that can be wrong

An analysis goes through three projections: **source -> model -> measures -> report**.
The section above covers the first two (the frontend that reads the sources, the engine
that computes the measures); the third one was uncovered: the report is another writer,
and it writes the measure of every entity into a table. **A key written wrong or an
entity written wrong leaves the table consistent** - the model is right and the report is
not - and that error is **invisible** in the report: the reader sees a column of
reasonable figures.

### 15.2 The eight places that are checked

A report holds more than the table of the measures. The command line runs over the small
sample of every one of the nine frontends, and eight places of the report are compared
with the truth that was counted by hand:

| Place | What is compared | How it can be wrong as well |
|---|---|---|
| the set of the entities | which entities the report holds | one written too many or too few, a type written as a member |
| the table of the measures | every measure of every entity | the figure of A written under the name of B |
| the pyramid | classes, members, lines, complexity and their ratios | the aggregates and the measures do not come from the same source |
| the relations | the reference edges, the deduplicated edges, the edges by kind | an edge written wrong or left out |
| the packages | the list of the packages, the types, the free functions, the globals | the reading of a package (directory / package name) differs |
| the completeness of the model | the references in all, the references by kind, the unresolved ones | the frontend counts one kind of reference less |
| the quality index | the total, the one per thousand lines, the share per smell and per property | the weighting and the normalisation |
| the findings | the id of the smell, the entity, the level, the score, the evidence, the trace of the criterion | the criterion fires for the wrong reason |

### 15.3 The nine languages side by side

| Language | Sample | Entities | Packages | References | Findings | Numbers compared |
|---|---|---|---|---|---|---|
| Java | `truth/com/example/truth/*.java` | 9 | 1 | 9 | none | 134 |
| TypeScript | `truth/*.ts` | 9 | 1 | 9 | none | 138 |
| JavaScript | `jtruth/*.js` | 9 | 1 | 9 | 1 (underutilized interface) | 152 |
| ArkTS | `truth/*.ets` | 9 | 1 | 9 | none | 138 |
| Kotlin | `truth/com/example/truth/models.kt` | 19 | 4 | 9 | 1 (data class) | 164 |
| Go | `truth/shop/models.go` | 8 | 1 | 12 | 1 (data class) | 153 |
| C++ | `truth/shop/models.cpp` | 10 | 1 | 9 | 1 (data class) | 160 |
| Python | `truth/shop/models.py` | 11 | 1 | 17 | 1 (data class) | 167 |
| Rust | `rust/simple/*.rs` | 32 | 2 | 16 | 2 (data class, SAP breaker) | 561 |

**1767 numbers** and **116 entity keys** in all, and the name of every measure of an
entity is compared as well.

### 15.4 The facts that were pinned down on the way

- **A reference is counted per occurrence, a relation per deduplicated pair** of source
  and target: in the Java sample `closed = closed + 1` reads it and writes it, so that
  is **two references and one edge**. Java therefore holds 9 references and 8 edges,
  Python 17 and 16.
- **The packages of Kotlin are built from the directory**: the sample sits in four
  directories, so the report holds **four packages**, three of which hold no type of
  their own; `SYS_PACKAGES=4` and `classesPerPackage=0.5`.
- **The fields of a Go struct are not members**: the goods holds three attributes and
  **no member**, its LOC is 0; the constructor `NewShop` belongs to the package and is
  a **free function**.
- **The constructor of C++ is a member**: the shop therefore holds five members and not
  four.
- **The attributes Python writes in the constructor are attributes as well**: the shop
  holds five of them and three of them are public.
- **JavaScript states no access level**: both attributes are public and the NPA is 2 and
- **Rust binds a unit struct to the local variable that holds it**: `let one = ReaderOne;` names a
  type and not a value, and the frontend binds the type of the unit struct to the variable, so the
  calls made on it are resolved. It is the only name that is bound this way, for the grammar of Rust
  reads a type and a value the same way.
  not 1.

### 15.5 The disagreements of the truth

Only **one** disagreement showed up while this truth was written: the NPA of the shop of
the JavaScript sample was computed as 1, and the implementation gives 2. It is **a
mistake of the hand computation and not of the implementation** - JavaScript states no
access level, so both attributes are public (a fact the section 14.4 already writes
down; the hand computation took the value of TypeScript this time). The other 1205
numbers matched at the first try.

The truth of **Rust** was written in this round, and it found **one** disagreement as well - and
this one was **a defect of the implementation and not a mistake of the hand computation**: the number
of the callers of a member did not count the free functions of the packages, so the free function of
the other module that the crate root calls had no caller at all (C5). The same truth found a second
defect of the same kind: the share of the code of the system that is written more than once counted
the free functions in its denominator and not in its numerator (C4). Both are fixed. The third
finding was a mistake of the hand computation: the number of the subclasses of the promise of Rust
is zero and not one, for the edge between a class and a promise is the keeping of a promise and not
an inheritance (section 24.2).

This layer brings the table the reader sees into the range of what can be proved:
**right measures do not make a right report, and a wrong report cannot be seen in the
report** - this layer has an anchor now as well, and it turns red like the others.



## 16. The absolute ground truth of the rules: every rule fires on a sample of its own

The section above pins the truth on the **measures**, the one before it on the
**report**. This one pins it on the **rules**: every rule fires once on a sample
of its own, and the set of the findings is **exactly equal** to the truth that was
counted by hand.

### 16.1 The rules are the fourth place that can be wrong

The fourth projection of an analysis is **rules -> findings**: a criterion reads
the model, and every criterion that holds writes a finding down. Nobody covered
this one yet. It has two kinds of error:

- **the criterion is written wrong**: the condition itself is wrong (a threshold,
  a comparison, a scope).
- **the criterion reads wrong**: the measure the condition reads holds another
  number than the one it should.

The first kind shows up partly in the findings themselves (a criterion that does
not hold writes nothing down, and the list is one entry short); the second kind
**cannot be seen at all** - a rule that never fires, or that fires on the wrong
entity, leaves a report that looks perfectly well formed. And a rule is
**silent**: a rule that never fires shortens the list of the findings and leaves
no trace that it was supposed to fire.

### 16.2 The eight groups of samples

Every sample holds one kind of code, and the comment of every file writes down
the numbers the criterion is read from. The command line runs over each of the
sample roots, and the findings are compared with the truth that was counted by
hand:

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 15 | 23 |
| `hierarchy/` | the family of the inheritance | 3 | 5 |
| `method/` | the method scope | 9 | 9 |
| `coupling/` | the family of the coupling | 9 | 27 |
| `packages/` | the package scope | 3 | 6 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a class of more than a thousand lines | 5 | 5 |

**81 findings** and **38 rules** in all (21 of the type scope, 8 of the method
scope, 8 of the package scope and 1 of the architecture layer), and every rule
fired on a sample of its own. The samples are **59 files** (plus two broken files
for the parse problems). The column counts the rules of the group, so a rule that
appears in three groups is counted three times; **37 is the deduplicated number**.

### 16.3 The set is compared, not "contains at least"

The truth asserts **equality**: one finding too many or too few turns the test
red. The level, the score and every number of the evidence are compared as well.

The score follows **score = weight × the coefficient of the level**
(LOW 1 / MEDIUM 2 / HIGH 3); the cyclic dependency of the architecture layer is
the one exception: **score = the score of the configuration + the size of the
cycle x 0.1** (a cycle of two packages is 3.2).

### 16.4 The criteria overlap, and that is a fact and not a bug

- The members of a god class are **also** a feature envy: they read ten foreign
  attributes and nothing of their own class, so `atfd = 10 > 5` and
  `laa = 0 < 1/3`.
- A class that couples 21 classes is **also** a schizophrenic class:
  `cbo = 22 > 10` and `tcc = 0 < 0.2`.
- Both packages of a cycle are **also** unstable: their `IF` is the same as the
  largest `IF` of the package they depend on.
- The comment of every sample therefore writes down why one class fires more
  than one rule.

### 16.5 The facts that were pinned down on the way

- **`DELEGATIONS`**: the members that call **exactly one** external method and
  **touch no data** at all. A parameter is not data, a field is - so a member
  that only forwards counts, and a member that reads a field of its own does not.
- **`CLUMP_PARAMS`**: a clump is a pair of parameter types that appears in the
  signatures of **at least three different owners**, and the common types
  (`String`, `Integer`, `List`, ...) are no clump - the samples therefore use
  types of their own.
- **`DUP_LINES`**: a duplicated block is **five consecutive lines of the same
  shape**, and the threshold is **ten lines** - two classes of a few lines do not
  count as the copy of one another.
- **`A` and `IF` of a package**: `IF = CE/(CA+CE)` and `A` is the share of
  the abstract classes; the two packages of the cycle hold one concrete class
  each and depend on one another once, so `A = 0` and `IF = 0.5`.
- **`nom >= 2` of `MIDDLE_MAN`**: a class of one member does not fire - a
  forwarding method that reads a field of its own is not a delegation, and the
  number of the delegations is 0.

### 16.6 A defect of the frontend that this truth found

While this truth was written, it showed that **the frontend of Java reported the
problems of the parser only when the file could not be read at all**; a file that
was understood in part was passed by in silence. The consequence: the model
holds half of the types of that file and the report says nothing - the report
describes a **smaller program** than the one that was analysed. The problems are
reported in every case now (`JavaParseProblemTest`, one case: taking the fix
back turns the test red, putting it back turns it green).

The **80 findings of this layer matched at the first try**, no disagreement showed
up.

What this layer covers has to be said plainly: it covers the **direction of the
precision** - a criterion that holds does fire, and the numbers of its evidence
are right. The **recall** (the findings a real project should have and does not
have) is still unknown, and that is still F3: what is missing is a corpus with
the known right answers.



## 17. The ground truth of the rules: TypeScript

The section above pins the truth on the rules of **Java**. This one pins it on
the rules of **TypeScript**: the same design, the same eight groups of
samples, another language.

### 17.1 Why it has to be done again

The criteria are written in the YAML files and the eight frontends share the
same ones, but **every frontend reads the facts in its own way**. The same
criterion can read another number in another language: not the same attribute,
not the same link of a chain, not the same set of coupled types. And a
criterion that reads wrong leaves a report that looks perfectly well formed -
the findings are one too many or one too few, and nothing else shows it. So
this layer has to be done **once per language**.

### 17.2 The size

Eight groups of samples, **77 sample files**, **39 rules** (22 of the type
scope, 8 of the method scope, 8 of the package scope and 1 of the architecture
layer) and **81 findings** (76 plus the five of the big class that the test
writes itself) - one for one the same as in Java.

### 17.3 The three places where it differs from Java

These three are not defects, they are **facts of the language**, and they are
written down so that a reader of a report knows them:

1. **The chain of calls is one link longer**: the chain of TypeScript counts
   the **reading of a field** as a link as well (the `this.leaf` of
   `this.leaf.next()` is one), while Java and Python count the **method
   calls** only. The same piece of code is a chain of 6 in Java (MEDIUM) and
   a chain of 7 in TypeScript - and the criterion carries a
   `chain_length >= 7`, so the level goes from MEDIUM to HIGH.
2. **The coupling counts one more type**: the return type `number` of
   TypeScript is a type reference, so the number of the coupled types is one
   higher than the number of the types the class talks to; the `int` of Java
   is boxed into an `Integer`, which is one higher as well. So `Excessive` is
   22 (21 targets and `number`) and `Schizophrenic` is 12 (11 and `number`).
3. **An empty package breaks the stable abstraction principle as well**: a
   package that holds no type of its own and that another package depends on
   has `A = 0` and `IF = 0`, so `|A + IF - 1| = 1 > 0.3`. The package that
   holds the global variable of the samples is such a package.

### 17.4 The facts that were pinned down on the way

- **The packages of TypeScript are the directories**: the root of the analysis
  is called `_root` and its subdirectories are called `dup`, `stable` and so
  on - **not** `_root.dup`.
- **An interface** is recorded as `is_interface = 1` (the same as in Java).
- **An unused import** belongs to the type that declares the file; a file
  that declares no type has nowhere to keep the fact, so it reports nothing.
- **A static member** counts in `nom` and in `nstatic`.
- **An attribute** (a private one as well) counts in `noa`, and only a public
  one counts in `npa`.
- **A global variable** (a module level `export const`) belongs to the
  **package**; a type that reads the global of another package has
  `cross_package_global_accesses` of one.
- **Duplicated code**: the signature of a line of TypeScript is normalised
  like the one of Java (the length of the identifiers and the punctuation),
  so the same two pieces of code give the same `dup_lines` in both languages
  (10 and 11).
- **The configuration of the project is read**: the `tsconfig.json` that
  belongs to the root of the analysis - the nearest one above it - is read
  with the compiler itself, and its `baseUrl`, `paths` and `jsx` are the
  options of the compiler. An import that carries an alias is therefore the
  import of a file of the project, and the type it names is a type of the
  project. **What the configuration does not decide**: the files that are
  read are the files the script collects, and the `include` and the
  `exclude` of the configuration do not narrow them - the excludes of the
  command line are the ones that do.
- **An element of the markup is a call**: the element `<Card order={order} />`
  calls the component it names. A tag that names a **type** of the project builds
  that type: the constructor of the type is called, and the type is a dependency of
  the member that holds the element. A tag that names a **member** of the project
  calls that member. **What the markup does not say**: the type of the element
  itself is not known - it is the type that the framework gives it - so a call on
  the element, `card.render()`, is not resolved.
- **The modules of the language are read in every spelling**: a call of `require`
  is an import of the module it names, and the names it binds are the names of
  that module; `module.exports` (and `exports.Name`) is the way a file hands a
  name out, so the type it hands out is **exposed** (`is_exported = 1`); an
  `export { A } from './x'` is an import of the module it names, with the names
  it hands out. A name that a `require` binds and that nothing uses is an
  **unused import**, the way an import of the ES modules that nothing uses is.
  **What the language does not say**: a file that hands nothing out holds no
  exposed type, and the import of a module of a library says nothing about the
  project.

- **A JavaScript project holds no gap that the language does not have**: the property that
  every object of the language carries (`constructor`) belongs to the language and not to
  the model of a project, a property that holds a function is a **member** of the class
  and not an attribute (so its absence among the attributes is not a gap), and a name that
  a binding pattern binds (`const { bold } = this.library`) is a name of the body and not a
  declaration of the project - such a call is not counted at all, for the frontend cannot
  say what it calls. **What the language does not say**: which of the derived classes holds
  a member that the base class reads (D214), and what a module that hands out a function
  with `module.exports = async (...) => { ... }` is called (D213).

- **A member is not always where the reading of it looks for it**: a module that
  hands out a function with `module.exports = async (npm, opts) => { ... }`
  holds a function that has no name of its own, so the model holds it as a
  **member of the package** the module belongs to, under the name of the module
  itself, and the binding of the `require` that imports it is what carries the
  call to it; and a class may leave a member to the classes that derive from
  it, so the derived classes are looked at as well. **What the frontend does
  not say**: which of the derived classes holds the member, so **no edge is
  drawn** for it - a wrong edge is worse than no edge.

- **The package graph follows the imports**: an import is a dependency of the module
  that writes it on the module it names, whether the body of the module calls a member
  of it or not, so a package carries the **packages it imports** (`imports`) and the
  graph of the packages is built from them and not only from the relations of the
  model. A barrel that nobody uses holds no member and states no relation, and it is
  visible to the package measures all the same. **What the contract says**: the
  version of the contract is `archanalyzer.model.v5`, and a file of an older version is
  still read - the imports of such a file are empty, so the graph of the packages of a
  model that was written before follows the relations alone.

### 17.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that
holds does fire, and the numbers of its evidence are right. The **recall** is
still unknown, and that is still F3.



## 18. The ground truth of the rules: JavaScript

The section above pins the truth on the rules of **TypeScript**. This one pins it on the
rules of **JavaScript**: the same design, the same eight groups of samples, the third
language of the family that the compiler of TypeScript reads.

### 18.1 Why it has to be done again

The two dialects share the compiler, but not the rule set: the file
`javascript-flaws.yml` has its own criteria, and **a criterion that reads another number
in another language leaves a report that looks perfectly well formed** - the findings are
one too many or one too few, and nothing else shows it. The rules of the two dialects
differ in **four** places only - the data class, the exposed state, the schizophrenic class
and the underutilized interface - and three of them are written down below (the threshold
of the exposed state is a calibration, section 12.7).

### 18.2 The size

Eight groups of samples, **75 sample files**, **39 rules** (22 of the type scope, 8 of the
method scope, 8 of the package scope and 1 of the architecture layer) and **90 findings**
(78 of the seven groups, the seven of the split group and the five of the big class that the
test writes itself) - nine more than in TypeScript: the three of the dialect are written
down below, and the six that the split group adds are a fact of the language - it has no
abstract type, so the five packages of the sample and the centre break the stable
abstraction principle as well.

### 18.3 The six places where it differs from TypeScript

These six are not defects, they are **facts of the language**, and they are written down
so that a reader of a report knows them:

1. **The criterion of the underutilized type is the export and not the interface**:
   JavaScript has no interface at all, so the criterion of TypeScript
   (`is_interface == 1`) would never fire. The criterion of JavaScript is
   `is_exported == 1 and fanin == 0 and nom >= 1`: **every type that a file hands out
   and that nobody uses is reported**. The type of the sample of the unused import is
   one of them - it is exported, because the import of the other file names it, and
   nothing depends on it.
2. **The criterion of the data class asks for two accessors and not for four**: a type
   with two or three accessors is reported in JavaScript and not in TypeScript. The
   sample holds four of them, and both dialects report it.
3. **The package of the capsules breaks the stable abstraction principle**: the language
   has **no abstract class**, so the five capsules of the god class are concrete there,
   and a package that is depended upon and holds nothing abstract is the violation of
   the principle. In TypeScript the same package holds five abstract classes and is not
   reported.
4. **The types are inferred, not written down**: a parameter without a type is an `any`
   and counts as **no reference at all**. Every parameter of the samples that has to be
   known therefore carries its type in the documentation of the compiler
   (`@param {Name} name`), and a type of the project that is used without an import is
   still found - the compiler gives the declaration of the symbol, and the model links
   it by that declaration.

5. **The criterion of the schizophrenic class does not read the contracts**: the criterion
   of TypeScript is `tcc < 0.2 and nif > 1 and client_classes > 2` and the criterion of
   JavaScript is `tcc < 0.2 and client_classes > 2` - the language has no interface and
   no abstract class, so the number of the contracts is zero there and that clause could
   never hold. The target of the divergence is therefore reported in JavaScript and is not
   reported in TypeScript, for it does not fulfil more than one contract.

6. **The split group is six findings heavier than in TypeScript**: the criterion of the
   stable abstraction principle reads the abstract classes, and the language has none at
   all, so the five packages of the sample and the centre break the principle as well.
   The criterion of the schizophrenic module itself fires once, as it does in TypeScript.

### 18.4 The facts that were pinned down on the way

- **The packages of JavaScript are the directories**, like in TypeScript: the root of
  the analysis is called `_root` and its subdirectories are called `dup`, `stable`
  and so on - **not** `_root.dup`.
- **A member of a class is public**: JavaScript states no access level, so every
  member of a class is visible to everyone, and only a declaration that stands at the
  file scope is visible to the package alone.
- **A static member** counts in `nom` and in `nstatic`, like in TypeScript.
- **An attribute** counts in `noa`, and only a public one counts in `npa`.
- **An unused import** belongs to the type that declares the file; a file that declares
  no type has nowhere to keep the fact, so it reports nothing.
- **A global variable** (a module level `export const`) belongs to the **package**; a
  type that reads the global of another package has `cross_package_global_accesses` of
  one.
- **Duplicated code**: the signature of a line of JavaScript is normalised like the one
  of TypeScript, so the same two pieces of code give the same `dup_lines` in both
  languages (10 and 11).

### 18.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.



## 19. The ground truth of the rules: Python

The section above pins the truth on the rules of **JavaScript**. This one pins it on the
rules of **Python**: the same design, the same eight groups of samples, and the first
language of the family whose parser is the parser of the language itself.

### 19.1 Why it has to be done again

The rule set of Python is a file of its own, `python-flaws.yml`, and it differs from the
rule set of the core in **five** places. A criterion that reads another number in another
language leaves a report that looks perfectly well formed: the findings are one too many
or one too few, and nothing else shows it. The five places are written down below.

### 19.2 The size

Eight groups of samples, **76 sample files**, **39 rules** (22 of the type scope, 8 of
the method scope, 8 of the package scope and 1 of the architecture layer) and **103
findings** (98 of the eight groups and the five of the big class that the test writes
itself).

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 15 | 24 |
| `hierarchy/` | the family of the inheritance | 3 | 5 |
| `method/` | the method scope | 10 | 10 |
| `coupling/` | the family of the coupling | 10 | 45 |
| `packages/` | the package scope | 3 | 6 |
| `globals/` | the global data of another package | 2 | 2 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a class of more than a thousand lines | 5 | 5 |

**102 findings** and **38 rules** in all, and every rule fired on a sample of its own. The
column counts the rules of the group, so a rule that appears in three groups is counted
three times; **38 is the deduplicated number**.

### 19.3 The five places where it differs from the core

These five are not defects, they are **facts of the language**, and they are written down
so that a reader of a report knows them:

1. **The criterion of the long parameter list is one step tighter**: `nparam > 4` and not
   `nparam > 5`. Python has keyword arguments and default values, and a signature that
   needs them is a smell in itself, so five parameters are already a long list. The
   seventeen members of the god class and the client of it take five parameters each, so
   **eighteen findings** appear here that do not appear in TypeScript.
2. **The criterion of the long method is one step tighter**: `loc > 70` and not
   `loc > 80`. Python writes one statement per line, so seventy lines are already long.
3. **The criterion of the deep nesting is one step tighter**: `max_nesting >= 3` and not
   `max_nesting >= 4`. The indentation of Python makes three levels of nesting already
   hard to read.
4. **The criterion of the underutilized abstraction looks at the abstract classes**:
   Python has no interface at all, so the criterion of the core (`is_interface == 1`)
   would never fire. The criterion of Python is `is_abstract == 1`, and a class is
   abstract when one of its methods carries the decorator `abstractmethod`.
5. **The criterion of the data class looks at the state and at the behaviour**: Python
   has no convention of getters and setters, so a class that carries attributes and a
   constructor is a data class. The bag of the envy sample and the three types of the
   intensive sample are therefore reported in Python and not in TypeScript - **four
   findings** more.

### 19.4 The facts that were pinned down on the way

- **The packages of Python are the directories**, like in TypeScript and in JavaScript:
  the root of the analysis is called `_root` and its subdirectories are called `dup`,
  `stable` and so on - **not** `_root.dup`.
- **The constructor is a member**: `__init__` counts in `nom` and in `wmc`, and the
  cohesion leaves it out - it looks at the members that are neither static nor
  constructors.
- **`self` is not a parameter**: the number of the parameters of a member does not count
  it, so `def total(self, bag)` has one parameter and not two.
- **A property is an accessor** (`@property`), and a **static member** (`@staticmethod`)
  counts in `nstatic`.
- **An attribute written in the class body counts in `noa`**, and so does one that is
  written on `self`; the visibility follows the name: `_name` is protected and `__name`
  is private.
- **The decorator is not part of the body of the member**, so it is not part of its
  length either.
- **A global variable** (a module level assignment) belongs to the **package**; a type
  that reads the global of another package has `cross_package_global_accesses` of one.
- **The types are inferred**: a parameter without an annotation is an unknown object and
  counts as **no reference at all**. Every parameter of the samples that has to be known
  therefore carries its annotation.
- **Duplicated code**: the documentation of a member is a line of code in Python, so the
  block that the two siblings write is **twelve** lines long and not eleven, and the share
  of the duplication of the sibling is 1.0.
- **Python has no abstract class**: a class is abstract when one of its methods carries the
  decorator `abstractmethod`, and the five capsules of the god class carry none of it. The
  package of the capsules is therefore **concrete**, and a package that is depended upon
  and holds nothing abstract breaks the stable abstraction principle - one finding that
  TypeScript does not have, because its capsules are abstract classes there.
- **The chain of calls counts the method calls only**, like in Java: the reading of a
  field is not a link of the chain. The sample of Python therefore holds six calls of
  `next` and one of `value` to reach a chain of seven, while the same six calls are a
  chain of six in Java and a chain of seven in TypeScript - the reading of the field is a
  link there.
- **The parameters of the god class are five**, and the type of the parameter is the
  type of the sample of the capsules: the criterion of the data clump needs a group of
  two, and the five parameters of the seventeen members are one group, so the god class
  is not reported as a data clump.
- **A base class of another module is not a gap of the model**: the import statement of the module is the
  evidence that a name comes from another module, and the name of a base class may carry the module it comes
  from (`abc.ABC`). The type arguments of a generic base class are stripped (`Generic[RT, CT]` names the
  generic type, and not the type of its first argument), and a name that stands for another name of the module
  (`Base = MutableMapping`) is followed to the name behind it. A base class of the project that is written with
  its module in front of it (`class OfProject(models.Base)`) is the class of that module, and not a class that
  happens to have the same simple name.
- **A call may be made on a module of the project**: `Image.new(...)` calls the function `new` of
  the module `Image`, and `ImagePalette.ImagePalette(...)` builds the class `ImagePalette` of that
  module. The import that binds the name of the receiver says which module it is, and the module of
  a package says what the package binds the name to: the module of that name or a name of it.
- **A call without a receiver may build a class of the project**: `Order(...)` builds the class
  `Order` of the module, and the name of a class is the name of its constructor in the language.
- **A member that a class inherits from a base class the model does not hold is not a gap of the
  model**: the model holds the project and not the standard library, so the members of a base class
  like `dict` are not part of it, and their absence from it is not a gap. A class that derives from
  such a base class, directly or through another class, has the same members to account for.
- **A class whose base class the model does not hold has an ancestor the model does not hold**: the model
  holds the project and not the compiled extensions of it, so the class of an extension is not part of
  the model, and the members a class inherits from it are not gaps of the model either.
- **The type an annotation names is not the type of the project that carries the same name**: the import
  that binds the name says which module it comes from, and a module outside the project is not part of
  the model. A parameter whose annotation names such a type holds an object of an unknown type, and
  the reads and the calls on it say nothing about the model.
- **A call of `__new__` builds an object of the class**: the language has two constructors, and the model
  holds the one that initializes the object under the name `__init__`.
- **A relative import in the root package names a module of it**: the root package is a package like any
  other, and the modules of a project that is a package of its own stand next to its `__init__.py`.
- **The members that a module holds carry the module in their qualified name**: a free function is named
  `module::name(arity)` and a global variable `module::name`, because two modules of a package may hold
  a member of the same name.
- **A call without a receiver reaches the function of the module of the caller**: the module level of
  Python comes first, and the number of arguments only decides between the functions of that module.
- **A read of a member of a module reaches the member the module holds**: a global variable of the module
  is read as global data, and a class of it is read as a reference to that type.
- **A read of a name that the module level binds by an import is not a gap**: the model holds the
  assignments and the classes of a module, not the bindings that its imports make.
- **A name that several classes of the project share is resolved by the module that writes
  it**: the class the module declares itself, or the class an import binds the name to; a qualified name
  says it too. A name that says nothing about a class points at no class at all.
- **An annotation that names a type of another module names no type of the project**: the import that
  binds the name says which module the name comes from, and a module of the project that is imported
  under the name it is installed under is a module of the project all the same.
- **Two classes of the same name in one package are two classes**: the name of the package does not
  tell them apart, the name of the module does, and a class that is not alone in its package carries
  the module it is declared in.
- **A read of an attribute that a class answers at run time is a data access of that class**: a class
  that defines `__getattr__` answers every name that is asked of it, and the attributes it holds at run
  time are not written down in the source. The model holds no field for them, and their absence is not a
  gap in the model.
- **A container that typing names is a container, and not the type of what it holds**: `List[Order]`
  names the list of the standard library, the way `list[Order]` does, and the type it holds is the
  element type. A name of `typing` is the name of a container only when it comes from `typing`.
- **A read of a member of an ancestor through super is a read of that member**: the name is
  looked up among the members of the ancestors and not among the attributes alone, for a
  property is a member of the class and not an attribute of it.
- **An alias of a module is the alias of the module that writes it**: the module an
  import binds the name to, or the module that writes the name itself, says which
  alias it is; a name that no module of the project binds to an alias points at no
  alias at all.
- **A generic of the project names the class of the project**: the name in front of
  the bracket is the class, when the module declares a class of that name, or when
  an import binds the name to a class of a module of the project; the names of
  `typing` keep saying what they say.
- **A name that an import binds to a module outside the project names no class of the
  project**: the class of the project that carries the same simple name is a different
  class; a name that a module binds to a module of the project may still be the class
  of that module, and so may a name that no import binds at all.
- **The name in front of a class names a module only when it names one**: the import
  that binds the name says what the name stands for, and the module that holds the name
  says what that one stands for. `from .compat import httplib` binds the name "httplib",
  and the module `compat` binds it to the module `http.client` of the standard library:
  `httplib.HTTPSConnection` names the class of the standard library, and not the class
  of the project that carries the same simple name.
- **An import binds a name to a name**: `from . import types as t` binds the name "t" to
  the module "types" of the package, and `import a.b as c` binds the name "c" to the
  module "a.b". The facts of an import say which form the import has, for the name of a
  module is a module and the name of a name is not.
- **A member that a mixin reads may be the member of a base class its subclasses name**:
  a mixin names no base class at all, and the classes that use it name one as well, so
  the members the mixin reads on the receiver are the ones of that base class. When one
  of the classes that derive from the mixin has an ancestor the model does not hold, the
  access is not counted: the model holds neither the ancestor nor the member.
- **A relative import names a module of the project only when the project holds it**: the
  package the file lives in may hold a module that is no source - a compiled extension
  of it - and the name such an import binds stands for that extension, of which the
  model holds no member.
- **A variable that holds the result of a chain of calls holds what the last call returns**:
  the receiver of the last call is resolved first, and the member the last call names is
  looked up in it; the type of the first call of the chain is the type of the receiver, and
  not the type of the value.
- **A call of an attribute that the language writes is not a call of the model**: the language
  writes a few attributes on every object - "self.__class__(...)" builds an object of the class
  of the receiver, and "self.__getattribute__(\"name\")" reads an attribute the way the
  language does it. The project writes none of them, so the model holds no member of them:
  the call of the class of the receiver reaches the constructor of that class, and the call of
  the machinery of the language is neither resolved nor a gap.

- **A qualified name names a class of the project only when its qualifier names a module of the
  project**: the name in front of a class says which module the class comes from, and a module
  outside the project holds no class of the project - the class of the project that carries the
  same simple name is a different class.
- **The constructor called on a class of the project reaches the constructor of that class**:
  "Marker.__new__(Marker)" builds an object of the class of the marker, and the model holds the
  constructor of that class under the name "__init__".
- **The name a module binds by an import stands for what the import binds**: the module
  "urllib3/util/__init__.py" writes "from .wait import wait_for_read", so the call
  "util.wait_for_read(socket)" reaches the function that the module "wait" declares.

- **A member that two paths of the inheritance reach is one member**: the classes of a
  diamond share a base, and the member of that base is one member and not one
  for each of the paths.
- **A class that answers every name at run time**: the class that defines
  "__getattr__" answers every name, and the model holds no member of it - the
  read of such a name is not a gap and neither is the call of it.
- **A container of typing names a container of the standard library**: the
  abstract containers of typing - "Iterable", "Sequence", "Mapping" - name
  containers of the standard library all the same, and the name in front of the
  type arguments names no class of the project.
- **The name in front of the type arguments names the class that the import
  binds it to**: the import may bind a name to a class under another name, and
  the class may be declared by the module the import names or taken from
  another module.
- **The receiver of a call may be the result of a call**: the member that is
  called on it is the one the language writes on every object, "__call__", and
  the value holds what that member returns.
- **A parameter that a method names "cls" shadows the class**: the parameter
  takes the place of the class, and its annotation says what it is; a method that
  takes no parameter of that name keeps the class.
- **A name that an import binds to a value of a module is not a class of the
  project**: the import says what the name is, and a value is not a class;
  the read then reaches the class that the value holds.
- **The first link of a chain of calls may be the receiver of the member**:
  the class of the member is the type of the receiver, and the chain walks
  on from there.
- **The constructor gives the attribute the parameter only when it gives it
  the parameter**: a value that may be the parameter - a name, or a choice
  between names - describes the attribute, and a value that is a call or a
  read of an attribute gives the attribute something else, which keeps no
  type.
- **A guard says what the object it tests is**: an `isinstance` check narrows
  the type of the variable - in the body of the guard, in the code that
  follows a guard that leaves the function, and in the `else` of a chain of
  guards, where the type that is left is the one the annotation minus the
  guards leaves - and a `hasattr` check says that the attribute is there at
  run time, whatever the type of the object is.
- **The body of a class may hold its members under a condition**: the
  condition says *when* the member is there, and not *whether* it is, and
  the member belongs to the class all the same.
- **A write of an attribute creates the attribute**: the class of the object
  holds the attribute that the project writes on it, and the model holds
  the class, so it has to hold the attribute as well.
- **A name that a loop binds to a literal says which attribute is written**:
  the loop writes the attribute of every literal that the name stands for.
- **A chain goes on behind its last call**: the chain holds what the
  attribute behind the call holds, and not what the call returns.
- **An import inside a body binds a name in that body**: the name stands for
  what the import binds, and not for the class that carries the same name.
- **The metaclass of a class is a base of the class**: the attributes that
  the methods of the metaclass write on the class belong to the class.
- **A base class may stand for a class of the language**: the module binds
  the name to it, and the class that derives from the alias derives from it.
- **A base class may be built by a call**: the callee says where the class
  comes from, and a callee of another module builds a class of that module.
- **The metaclass of a class is a class as well**: "type(X)" is the metaclass
  of the class X, and the metaclass of a class of another module is a class
  of another module.
- **The type that a guard gives the object is the type of the value that is
  written to an attribute**: the attribute holds what the value holds, and
  the guard says what the value is.
- **A call without a receiver reaches the module level of Python**: a method
  of a class needs its receiver, and a builtin of the language - "list",
  "print", "stat" - shares its name with a method of the project often
  enough; the name reaches the functions of the modules and not the methods
  of the classes.
- **A module may bind the same name by two imports, and the last one holds
  it**: the module "warnings" of the standard library imports the
  pure-Python implementation of the warnings first and the C one afterwards,
  so "warnings.warn" is the function of the C module at run time.
- **A star import binds every name of the module it names**: "from posix
  import *" binds the names of the module "posix", and the name that the
  code writes after it is one of them - the model holds no member of the
  module "posix", and the absence of the name is not a gap in the model.
- **The slots of a class are the attributes it holds**: a class may declare its
  attributes in `__slots__`, and every name of the slots is an attribute of the
  class; the slots the interpreter adds itself - `__dict__` and `__weakref__` - are
  no attributes of the class.
- **A base class is the class the name of the base class stands for**: a star import
  binds every name of the module it names, and a qualified name resolves through
  the module it names - the class that module declares, the class that module
  imports and hands on, and the class that module binds the name to under another
  name. A class of a module outside the project is no class of the project, and
  its absence from the model is not a gap in it.
- **The members of a class are the members it declares and the members its bases
  declare**: a mixin leaves the member to the class that uses it, and that class
  names another base class as well - the attribute the mixin reads on the receiver
  is the one of that base class.
- **A name that a module binds to several classes says nothing about a class**: the
  module "selectors" binds the name "DefaultSelector" to the class of the selector
  of the platform, and the frontend may not pick one of them at random - a wrong
  edge is worse than no edge.
- **The name an import binds stands for the name the import gives it**: "from email
  import _header_value_parser as parser" binds the name "parser" to the name
  "_header_value_parser" of the module "email", and the member the name names is
  the one of that name and not the one of the name as it was written.
- **The module of a receiver comes from the import alone**: the rest of the receiver
  names the members of that module, and the path of the whole receiver is not a
  path - "sys.platform" names the member "platform" of the module "sys", and not
  the module "platform" of the project.
- **A module may give an attribute to a class of its own**: "IPv4Address._constants =
  _IPv4Constants" gives the attribute "_constants" to the class "IPv4Address", and
  the value of the assignment says what the attribute holds.
- **A class that has an ancestor the model does not hold leaves the name to that
  ancestor**: "super().minimum_version" may be the member of the compiled extension
  that the model does not hold, and the model does not miss it.
- **The chain of a call holds what the attribute behind the call holds**: "t = get_theme(...).
  difflib" holds the attribute "difflib" of the theme and not what the call returns, and a
  chain that is read in place ("Codec().decode") reads the attribute of the object that the
  call builds.
- **A loop over the literal of a class binds a name to every name the literal holds**: "for attr
  in self.ATTRS: setattr(self, attr, value)" writes the attributes that the literal of the class
  names, and the source writes those names down.
- **A local that holds an instance of the class holds the attributes written on it**: "obj =
  super().__new__(cls)" builds an object of the class, and the method "__new__" hands back the
  object it built, so the attributes written on that local are instance attributes of the class.
- **A helper of the module may give an attribute to a class of the module**:
  "defproperty(cls, name, doc)" gives the attribute "name" to the class
  "cls", and the module calls it with a class of its own and with the name
  of the attribute.
- **A class may take its constructor from a function of the module**:
  "partialmethod.__new__ = _partial_new" makes that function the
  constructor of the class, and the attributes that it writes on the object
  it builds are the instance attributes of the class.
- **A class inherits the attributes of its whole chain of bases**: the walk goes up the whole
  chain of the bases, and not only to the direct base of the class.
- **A module may bind its globals under the names that a literal holds**: "globals()[name] =
  value" binds the global that stands for the name, and the names are written down in a
  literal that a loop of the module goes over.
- **The factory of the standard library builds a class that derives from tuple**: the class it
  builds holds the attributes that the factory names, and the class that takes it as its base
  holds them all the same.
- **A base class that is written as an expression is an ancestor the model does not hold**: the
  model holds no name for "type(Meta)" or for "Meta if flag else object", and the absence of
  such a class from the model is not a gap in it.
- **An assignment that binds several names at once declares each of them**: "S, T = ' \t'" binds
  the names "S" and "T", and the class that holds the assignment holds an attribute for each.
- **An enum of the standard library holds the attributes that the machinery of the enum gives
  it**: "member.value", "member.name" and "self._name_" are written down by the machinery of the
  "enum" module and not by the source, and the frontend reads them on a class that is an enum.
- **The globals of an assignment that binds several names at once are not in the model yet**: the
  rule that reads a global across the modules would draw edges to the names that stand for a member
  of another module, and a wrong edge is worse than no edge.
- **A class that another class declares is a class of the project**: `class Order: class Line: ...`
  makes `Line` a class, and the name of the class carries the name of the class that declares it.
- **The body of a class sees the classes it declares**: `class BulkLine(Line)` derives from the class
  `Line` that the body of `Order` declares.
- **The named tuple of typing is the tuple of the language**: `class Pair(typing.NamedTuple):` builds a
  class that derives from `tuple` and holds the attributes that its body declares.
- **Every object holds a state of its own**: `self.__getstate__()` is a call of the language, and the
  name of it belongs to the language and not to the project.
- **A name of the builtins of the language is not a global of another module**: the rule that reads a
  global across the modules draws no edge when the name is one of the builtins of Python and the module
  of the body does not bind it by an import.
- **The deque of the standard library is a container, and not the type of what it holds**:
  `deque[Event]` names the deque of the standard library, the way `list[Order]`
  does, and the type it holds is the element type.
- **A star import hands the name on to the star imports of the module it names**: the
  name stands for what the import at the end of the chain binds, and a name that
  the chain binds outside the project is not a member of the model.
- **A call on the class of another module may be a call on a member the model does not
  hold**: a class that has an ancestor the model does not hold holds the members of
  that ancestor, and the model does not miss them.
- **The binding of a module comes before the class of the project that carries the
  same name**: a module binds a name of its own - `Flags = re.compile(...)` binds
  it to a value of the standard library - and the class of the project that carries
  the same simple name is a different class. A name that the module binds to a
  value the model holds no type for stands outside the model, and a base class of
  that name is a class the model does not hold.
- **The value of an attribute that holds a descriptor is what the descriptor
  builds**: a class that declares `__get__` is a descriptor, and the value of the
  attribute is whatever its `__get__` returns. The model holds no type for that
  value, and the call on it says nothing about the model.
- **The members that a module hands on to itself are members of the module**: a module
  may hand the members of an object on to its own namespace - "globals().update((name,
  getattr(context._default_context, name)) for name in __all__)" - and the call of such a
  name reaches the member of the object.
### 19.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.



## 20. The ground truth of the rules: C and C++

The section above pins the truth on the rules of **Python**. This one pins it on the
rules of **C and C++**: the same design and the same eight groups of samples, written
in a language whose frontend reads the files with a parser of its own, whose packages
are the directories of the project and whose types carry no namespace of their own.

### 20.1 Why it has to be done again

The rule set of C and C++ is a file of its own, `cxx-flaws.yml`, and it differs from
the rule set of the other frontends in **five** places. A criterion that reads another
number in another language leaves a report that looks perfectly well formed: the
findings are one too many or one too few, and nothing else shows it. The five places
are written down below.

### 20.2 The size

Eight groups of samples, **51 sample files**, **38 rules** (21 of the type scope, 8 of
the method scope, 8 of the package scope and 1 of the architecture layer) and **88
findings** (83 of the eight groups and the five of the big class that the test writes
itself).

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 14 | 27 |
| `hierarchy/` | the family of the inheritance | 3 | 5 |
| `method/` | the method scope | 10 | 10 |
| `coupling/` | the family of the coupling | 10 | 28 |
| `packages/` | the package scope | 3 | 5 |
| `globals/` | the global data of another package | 2 | 2 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a class of more than a thousand lines | 5 | 5 |

**87 findings** and **37 rules** in all, and every rule fired on a sample of its own.
The column counts the rules of the group, so a rule that appears in three groups is
counted three times; **37 is the deduplicated number**.

**The two samples of the duplication of C and C++ write the same lines.** The sample
`simple/dup` and the sample `simple/sibling` were made to use the same names and the same
operations, so that the copy that crosses the packages is a copy of the same text: the rule
`SIGNIFICANT_EXTERNAL_DUPLICATION` reports both packages (22 lines each, HIGH), and the two
classes of the `dup` sample are reported as duplicated code as well (11 lines each). That is
why the simple group of this table holds four findings more than it held: the two of the new
rule and the two of the duplicated code, which the old sample did not have.

### 20.3 The five places where it differs from the other rule sets

These five are not defects, they are **facts of the language**, and they are written down
so that a reader of a report knows them. They are not measured against one rule set:
the first and the fifth are the differences from the rule set of the **core**, and the
second, the third and the fourth are the differences from **Python** - the core and C
and C++ share the criterion of those three.

1. **The rule about the unnecessary coupling is not carried over**: the rule set of
   Python and of the three dialects of the web carries `UNNECESSARY_COUPLING`, and the
   rule set of C and C++ does not. A C or C++ program has no import that could be
   unused, for a header that nothing uses is a smell of the build and not of the
   design. What it has instead is `GLOBAL_DATA_ACCESS`, and the rule set of C and C++
   carries that one where the core carries `UNNECESSARY_COUPLING`.
2. **The criterion of the long method is one step looser**: `loc > 80` and not
   `loc > 70`, which is the criterion of Python - the core asks for the same as C and
   C++ here. The line of C and C++ is wide and its braces take a line of their own,
   so eighty lines are already long.
3. **The criterion of the deep nesting is one step looser**: `max_nesting >= 4` and
   not `max_nesting >= 3`, which is the criterion of Python - the core asks for the
   same as C and C++ here. The braces of C and C++ are written on lines of their own,
   so three levels of nesting do not yet crowd the page.
4. **The criterion of the long parameter list is one step looser**: `nparam > 5` and
   not `nparam > 4`, which is the criterion of Python - the core asks for the same as
   C and C++ here. The seventeen members of the god class and the client of it take
   five parameters each, so they are **not** reported here, while they are reported in
   Python.
5. **The criterion of the data class raises the level without the accessors**: the
   band of the core asks for `nom_acc >= 8` as well, and the band of C and C++ does
   not. A C or C++ attribute is usually public, so the criterion of the data class
   takes the "many public attributes" branch of the inFusion wording rather than the
   "many getters" one.

Two more places are shared by all the frontends that are not the core, and they are
written down here as well: the criterion of the data class has **no clause about the
accessors** (`noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3`), and the criterion of
the underutilized abstraction looks at the **abstract classes** (`is_abstract == 1`)
because C and C++ have no interface of their own that would hold the promise.

### 20.4 The facts that were pinned down on the way

- **The name of a type is its plain name**: `GodClass` and not `god.GodClass`, for C
  and C++ have no package of their own. The name of a member holds the number of its
  parameters: `Chained::length(0)`.
- **The package of a type is the directory of the first file that names it**, and the
  files are read in the order of their paths. The samples of the packages and of the
  architecture are built around that fact: the package that is depended upon is
  named first (`core`, `mid`, `top`, `user1`), and the two halves of a cycle are
  wired together in a third directory (`wiring`), for the half that is read first
  must not name the other one. A forward declaration names a type as well, so a
  header that only says `class Right;` already claims the type for its own
  directory.
- **The size of a type is the sum of the lines of its members** and not the span of
  its declaration: the class of a hundred members of sixteen lines holds **1600**
  lines. The size of a member is the span of its declaration, the closing brace
  included.
- **A chain of calls is broken after its second link when it is written on one
  line**, for the parser gives every call of a line its own identity. The chain of
  the sample is therefore written on seven lines, and it is a chain of seven.
- **The duplicated block of a member holds the line that declares it and the lines
  of its body**; the closing brace is counted in the size of the member but not in
  the block. The block of ten lines of the sample is therefore **eleven** lines long,
  and the share of the duplication of the sibling is 11/12 and not 1.0.
- **The constructor that the language writes for a type is a call like any other**,
  so a member that builds a type of another package calls two methods and is no pure
  delegation: the middle package of the sample of the packages has two delegations
  and not three.
- **A const reference cannot call a method that is not const**, and a temporary
  cannot be bound to a reference that is not const: the samples that call a method of
  another type therefore hand the object over as a plain reference, and the samples
  that only read a field keep the const one.
- **A package that holds no type of its own and that another package depends on
  breaks the stable abstraction principle**: the package of the global variable and
  the package of the capsules are both reported, for they are concrete and they are
  stable.
- **The type of a parameter is a reference even when the parameter is a value**, so
  the coupling of the god class counts the five capsules of the other package, and
  the package of the capsules is the one that is depended upon.

### 20.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.



## 21. The ground truth of the rules: ArkTS

The section above pins the truth on the rules of **C and C++**. This one pins it on
the rules of **ArkTS**: the same design and the same eight groups of samples,
written in a language whose frontend reads the files with the official compiler of
ArkTS, whose packages are the directories of the project and whose types may be
written as components.

### 21.1 Why it has to be done again

The rule set of ArkTS is a file of its own, `arkts-flaws.yml`, and it is the one
that is the closest to the rule set of TypeScript: it differs from it in **three**
places only. A criterion that reads another number in another language leaves a
report that looks perfectly well formed: the findings are one too many or one too
few, and nothing else shows it. The three places are written down below.

### 21.2 The size

Eight groups of samples, **77 sample files**, **39 rules** (22 of the type scope,
8 of the method scope, 8 of the package scope and 1 of the architecture layer) and
**81 findings** (76 of the eight groups and the five of the big class that the test writes itself) -
one for one the same as in TypeScript.

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 15 | 22 |
| `hierarchy/` | the family of the inheritance | 3 | 5 |
| `method/` | the method scope | 8 | 8 |
| `coupling/` | the family of the coupling | 9 | 27 |
| `packages/` | the package scope | 3 | 6 |
| `globals/` | the global data of another package | 2 | 2 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a class of more than a thousand lines | 5 | 5 |

**80 findings** and **38 rules** in all, and every rule fired on a sample of its own.
The column counts the rules of the group, so a rule that appears in three groups is
counted three times; **38 is the deduplicated number**.

### 21.3 The three places where it differs from TypeScript

These three are not defects, they are **facts of the language**, and they are written
down so that a reader of a report knows them:

1. **The criterion of the long method is one step looser**: `loc > 120` and not
   `loc > 80`. The description of a user interface is long by nature, for it is a
   tree of components and a tree is written one line per node. The sample of the
   long method therefore holds sixty statements and is **124** lines long, where the
   one of TypeScript holds forty-five and is **94** lines long.
2. **The criterion of the data class asks for three accessors**: `nom_acc >= 3` and
   not `nom_acc >= 4`, and it allows **one** ordinary member (`nom_nonacc <= 1`)
   where the one of TypeScript allows two. A component that carries state and builds
   its interface holds one member that is not an accessor, and the criterion allows
   exactly that one.
3. **The band of the data class asks for six accessors**: `nom_acc >= 6` and not
   `nom_acc >= 8`, so the level of the data class is raised a step earlier in ArkTS
   than in TypeScript.

The two facts that TypeScript shows as well are the same here, and they are written
down in the section 17: the chain of calls counts the reading of a field as a link
as well (the chain of the sample is 7, and the level goes from MEDIUM to HIGH), and
the coupling counts the type of the return value as well (the excessive class is 22
and the schizophrenic class is 12).

### 21.4 The facts that were pinned down on the way

- **The packages of ArkTS are the directories**, and the root of the analysis is
  called `_root` - the same as in TypeScript.
- **The samples are read with the official compiler of ArkTS**, and the compiler
  reports **no diagnostic** on any of the 59 files: a sample that the compiler
  rejects would teach the rules nothing.
- **A component is a type as well**: the `struct` of ArkTS is rewritten to `class`
  before the parser sees it, so a component is measured like any other type.
- **The members of a component have no role yet**: the `build()` of a component and
  its lifecycle methods are ordinary members as far as the model is concerned, for
  the contract has no place for them (this is an open gap of the frontend, see the
  Frontend Capability Audit, section 3.5). The rule layer of ArkTS therefore knows
  nothing about the shape of a component, and the truth written here is the truth of
  the plain classes and interfaces - the truth of the components is still open.
- **A project of ArkTS may hold TypeScript files as well**: the language of
  OpenHarmony is a branch of TypeScript, and a mixed project writes part of its
  code in ".ts". The frontend reads the files of both extensions, and a relative
  import is resolved to a ".ets" file or to a ".ts" file, in the order of the
  compiler of ArkTS. A declaration file (".d.ts") states a shape without writing
  it, so it is left out.
- **The chain of calls and the coupling are read the way TypeScript reads them**,
  for the two frontends share their skeleton.

### 21.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.



## 22. The ground truth of the rules: Kotlin

The section above pins the truth on the rules of **ArkTS**. This one pins it on
the rules of **Kotlin**: the same design and the same eight groups of samples,
written in a language whose frontend reads the files with the compiler of
Kotlin, whose packages are the directories of the project and whose types carry
the constructor that the compiler writes for them.

### 22.1 Why it has to be done again

The rule set of Kotlin is a file of its own, `kotlin-flaws.yml`, and it differs
from the rule set of the core in **four** places. A criterion that reads another
number in another language leaves a report that looks perfectly well formed: the
findings are one too many or one too few, and nothing else shows it. The four
places are written down below.

### 22.2 The size

Eight groups of samples, **77 sample files**, **38 rules** (22 of the type scope,
8 of the method scope, 7 of the package scope and 1 of the architecture layer)
and **107 findings** (102 plus the five of the big class that the test writes
itself).

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 14 | 28 |
| `hierarchy/` | the family of the inheritance | 3 | 5 |
| `method/` | the method scope | 10 | 10 |
| `coupling/` | the family of the coupling | 9 | 43 |
| `packages/` | the package scope | 3 | 8 |
| `globals/` | the global data of another package | 2 | 2 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a class of more than a thousand lines | 5 | 5 |

**106 findings** and **37 rules** in all, and every rule fired on a sample of its own.
The column counts the rules of the group, so a rule that appears in three groups is
counted three times; **37 is the deduplicated number**.

### 22.3 The four places where it differs from the core

These four are not defects, they are **facts of the language**, and they are written
down so that a reader of a report knows them:

1. **The criterion of the long parameter list is one step tighter**: `nparam > 4`
   and not `nparam > 5`. Five parameters are already a long list in Kotlin, so
   the seventeen members of the god class and the client of it are reported and
   are not reported in the other frontends.
2. **The criterion of the god class asks for three attributes of foreign data**:
   `afd > 2` and not `afd > 5`. A Kotlin class reads the state of another
   class more easily than a Java one, for its properties are public and it calls
   them directly.
3. **The criterion of the data class asks for three accessors**: `nom_acc >= 3`
   and not `nom_acc >= 4`. The compiler writes the accessor of a property, so
   three attributes are three accessors, and the class that holds nothing but
   attributes is a data class in Kotlin and is not one in Java.
4. **The band of the data class asks for eight attributes and six accessors**:
   `noa >= 8 and nom_acc >= 6` and not `noa >= 10 and nom_acc >= 8`, so the
   level of the data class is raised a step earlier in Kotlin than in the core.

The chain of calls and the coupling are read the way the core reads them, and the
two facts that TypeScript shows as well are the same here: the coupling counts the
type of the return value as well (the excessive class is 22 and the schizophrenic
class is 12), and a package that holds no type of its own and that another package
depends on breaks the stable abstraction principle as well.

### 22.4 The facts that were pinned down on the way

- **The packages of Kotlin are the directories**, and the root of the analysis is
  called `_root`. The package of a file is the directory it stands in and not
  the `package` line it carries, so the two have to agree.
- **The compiler writes a constructor for every class**, and the constructor is a
  member of it: a class with one forwarding method has two members, and the
  middle man rule holds for it.
- **The compiler writes the accessor of a property**, and the accessor is a member
  of the class: three attributes are three accessors, so the class that carries
  nothing but attributes is a data class.
- **The members of a companion object belong to the companion object** and not to
  the class that holds it, so the utility class of the samples is reported on the
  companion and the class that holds it holds a constructor and nothing else.
- **The constructor that the language writes is a call like any other**, so a
  member that builds a type of another package and calls a method of it calls two
  methods and is no pure delegation: the unstable package of the samples is not a
  middle man in Kotlin, while the three clients of the stable one are.
- **The chain of calls is built of the calls alone**, for the reading of a property
  is not a call: the chain of the sample is 6, where the same code is a chain of 7
  in TypeScript, and the level stays MEDIUM where the one of TypeScript goes to
  HIGH.
- **The complexity of a type counts the constructor**: the big class that the test
  writes holds a complexity of 401 and not 400, for the constructor of the
  language decides once. The size of a type is the sum of the lines of its
  members, and the constructor holds no lines of its own, so the same class holds
  1300 lines.
- **An interface and an object have no constructor**, so the interface of the
  samples has one member and not two.

### 22.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.



## 23. The ground truth of the rules: Go

The section above pins the truth on the rules of **Kotlin**. This one pins it on the
rules of **Go**: the same design and the same eight groups of samples, written in a
language whose packages are the directories of the project, whose types inherit
nothing at all and whose hierarchy is the embedding of an interface.

### 23.1 Why it has to be done again

The rule set of Go is a file of its own, `go-flaws.yml`, and it differs from the rule
set of the core in **seven** places - more than any other frontend. A criterion that
reads another number in another language leaves a report that looks perfectly well
formed: the findings are one too many or one too few, and nothing else shows it. The
seven places are written down below.

### 23.2 The size

Eight groups of samples, **68 sample files**, **37 rules** (36 of the rule set of the
frontend and 1 of the architecture layer) and **109 findings** (103 
plus the six of the big type that the test writes itself).

| Sample root | Rules | Rules in this group | Findings |
|---|---|---|---|
| `simple/` | the simple criteria of the type scope | 13 | 24 |
| `hierarchy/` | the family of the inheritance | 3 | 4 |
| `method/` | the method scope | 11 | 14 |
| `coupling/` | the family of the coupling | 13 | 48 |
| `packages/` | the package scope | 2 | 5 |
| `globals/` | the global data of another package | 2 | 2 |
| `architecture/` | the architecture layer + the package criteria on the same two packages | 3 | 5 |
| `split/` | the schizophrenic module | 1 | 1 |
| blob (written by the test) | a type of more than a thousand lines | 6 | 6 |

**108 findings** and **36 rules** in all, and every rule fired on a sample of its own.
The third column counts the rules of the group, so a rule that appears in three groups
is counted three times; **36 is the deduplicated number**.

### 23.3 The seven places where it differs from the core

These seven are not defects, they are **facts of the language**, and they are written
down so that a reader of a report knows them:

1. **The criterion of the data class asks for no accessors**: `noa >= 3 and nom_nonacc
   <= 2 and wmc_sub <= 3` and not `nom_acc >= 4` as well. Go has no convention of
   getters, so the type that carries nothing but attributes is a data class in Go and
   is not one in Java.
2. **The criterion of the deep nesting is one step tighter**: `max_nesting >= 3` and
   not `max_nesting >= 4`. Go indents with tabs, so three levels of nesting are
   already hard to read.
3. **The criterion of the distorted hierarchy asks for a depth of three**: `dit > 2`
   and not `dit > ${DEPTH_HIERARCHY_MAX}`. Go has no class inheritance, so the
   hierarchy of Go is the embedding of an interface and three levels of it are already
   hard to read.
4. **The criterion of the long method is one step tighter**: `loc > 70` and not
   `loc > 80`, for Go indents with tabs and a line of it is wide.
5. **The criterion of the long parameter list is one step tighter**: `nparam > 4` and
   not `nparam > 5`, so the seventeen members of the god class are reported and are
   not reported in the other frontends.
6. **The criterion of the tradition breaker looks at the interfaces**:
   `is_interface == 1 and noi >= 1 and nnew == 0` and not `noo_superclass >= 1 and
   nnew == 0`. A concrete type that implements an interface and adds nothing of its
   own is not a tradition breaker, it is the most ordinary way to write Go.
7. **The criterion of the utility class asks for no static members**:
   `nom >= 3 and noa == 0` and not `nom >= 3 and nstatic == nom and noa == 0`. Go has
   no static members at all, so every type that holds only methods is a utility class.

Two rules of the core are **not carried over**: the rule about the refused bequest
(Go has no inheritance, so there is no bequest to refuse) and the rule about the
unnecessary coupling (an import that Go does not use is a mistake of the compiler and
not a smell of the design). One rule is **brought in** that the core does not carry:
the rule about the global data, for a global variable of another package is a real
coupling in Go.

The **severity and the weight** of every rule are the ones of the core - measured, and
the difference is zero. The **bands** are fewer: only three rules of Go keep a band of
their own (the god class, the duplicated code and the message chains), the other
twenty-four carry the severity of the rule itself.

### 23.4 The facts that were pinned down on the way

- **The package of a type is the directory it stands in**, so the samples of the
  packages and of the architecture are built as directories, and the package that is
  depended upon is named by the directory it stands in.
- **The members of a type are its methods and its attributes are its fields**: a
  struct with three fields and no method holds three attributes and no member.
- **The constructor that the convention of the language writes (`NewXxx`) is a free
  function of the package** and not a member of the type, so it is not counted in the
  members of it and it does not make a type a utility class.
- **The accessor is decided on the body of the member** and not on its name, for Go
  has no convention of getters: a member that reads the fields of its own type, that
  calls nothing, that writes nothing and that decides nothing is an accessor.
- **The methods of an interface are the members of the interface**, and the interface
  is a type of its own.
- **The hierarchy of Go is the embedding of an interface**: a type that embeds an
  interface is a child of it, so the depth of a type is the number of the interfaces
  it embeds on the way to the root, and **two types that embed the same interface are
  its siblings** - the two siblings of the sample are reported as a significant
  sibling duplication. **The embedding of a struct is an attribute of it and not an
  edge**, so the depth of such a chain stays one and the rule about the distorted
  hierarchy stays quiet there.
- **The receiver of a method is not a parameter of it**, so a method of five
  parameters is a method of five parameters and is a long parameter list in Go.
- **The reduced line of a member keeps the length of every identifier**, so two names
  of the same length are the same after the reduction and two names of another length
  are not: the two siblings of the sample are named with names of the same length on
  purpose, so the line that declares the member belongs to the duplicated block and
  the member holds eleven duplicated lines, while the two members of the copier are
  named differently, so the line that declares them does not and each of them holds
  nine - eighteen of the twenty-two lines of the two members.
- **The chain of calls is built of the calls alone**, for the reading of an attribute
  is not a call: the chain of the sample is 6.
- **The coupling counts the type of the return value as well**, so the excessive type
  is 22 and the schizophrenic type is 12.
- **The size of a type is the sum of the lines of its members**, so the big type that
  the test writes holds 1500 lines and a complexity of 500.
- **A package that holds no type of its own and that another package depends on
  breaks the stable abstraction principle** as well, so the packages of the samples
  are reported for it.

### 23.5 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.




## 24. Rust: the facts of the language

The Rust frontend is the ninth one. It parses Rust with a pure Java grammar - the one
of the `antlr/grammars-v4` project, with five local patches - and it projects the
result onto the same model as the eight other frontends. Everything that follows is
a **fact of the language** and not a decision of the frontend: the frontend reads
what the source says and it does not guess.

### 24.1 The impl block is not a type

Rust writes the members of a type in an `impl` block, and the block itself is not a
type: it is the way a type is written. The model of the frontend therefore holds the
members of an `impl` block in the type the block is of:

- `impl Point { fn norm(&self) -> f64 }` puts `norm` in `Point`;
- `impl Startable for Point { fn start(&self) }` puts `start` in `Point` as well, and
  it draws the edge between `Point` and `Startable`;
- `trait Startable { fn start(&self); }` puts `start` in `Startable`, because a trait
  holds the members it promises.

The consequence is visible in the measures: a type of Rust has no nested type, and the
members of a type are the members of its `impl` blocks. A type that has two `impl`
blocks - one for the members that take a value and one for the associated functions -
holds all of them, and the arity of a member does not count the receiver:
`fn value(&self)` is a member of zero parameters and `fn fact(n: i32)` is a member of
one parameter.

### 24.2 A trait is a promise and not a superclass

A trait states what a type has to do and not what it has. The model holds it as a type
of the kind `INTERFACE`, and the core keeps the promises out of the tree of the
classes: `MetricContext.isHierarchyEdge` counts the edge between two types only when
the two of them are of the same family - two classes or two contracts.

The numbers of the inheritance family on Rust are therefore fixed by the language:

| Measure | Value on a Rust type | Why |
|---|---|---|
| `DIT` | 1 | Rust has no class inheritance at all, so no type has an ancestor |
| `ANCESTORS` | 0 | the same |
| `NDD` | 0 | the same |
| `HIT` | 0 | the same |
| `NOO_SUPERCLASS` | 0 | a trait is not a superclass |
| `NOI` | the number of the members the traits promise | the promise is kept, and the members of the promise are counted |
| `NOO` | the number of the members of the type that keep a promise | the members of the trait implementation replace the members of the trait |
| `NNEW` | the number of the members of the type that are in no trait | the members the type writes of its own |

The rule set of Rust reads the tree of the promises and not the tree of the classes:
the distorted hierarchy asks for a depth of more than two and fires on a promise tree
of three levels, and the tradition breaker looks at the promises alone - a promise
that extends a promise and writes nothing of its own is the Rust version of it. The
rule that **cannot fire on Rust** is the **refused bequest**: Rust has no inheritance
at all, so the rule is not in its rule set, and the truth of the rules asserts that
it stays quiet.

### 24.3 The generics are ordinary types and the lifetimes are not types

A generic type is a type of the model and its name is the name it is written with:
`struct Stack<T>` is the type `Stack`, and the model holds no type called `T` and no
type called `Stack<T>`. The names of the type parameters are remembered as the known
names of the package, so a reference to one of them is never a type the model is
missing.

A lifetime is not a type at all: `struct Holder<'a>` names the time of a borrow and
not a type, and the model holds no type for it. The lifetime disappears from the
signature of the member, and the parameter types of a member hold the types of the
values and not the times of the borrows.

### 24.4 The macros are members of their module

A `macro_rules!` definition is a member of the module that holds it, and it is called
like one. The **body of a macro is read** as it is written: the patches of the grammar gave
it the repetition operator of the macros and the tilde of their patterns, so the lexer
stops on neither of them. The **members that stand inside the body are not measured**:
the grammar reads the body as a tree of tokens and not as a list of members, so the
functions of a macro are not in the model. The macro itself is there, with its name and
with its size, and the size keeps the number of its lines.

### 24.5 The variables of a module are the globals

A `static` or a `const` that stands at the scope of a module belongs to no type and is
a global variable of the model, the same way a variable of the scope of a package is
one in Go. A member that reads or writes it draws a `GLOBAL_ACCESS` edge, and the
family of the global data counts it.

### 24.6 The decision points of Rust

The complexity is one plus the number of the decision points, with the same rule as
the eight other frontends:

| Construct | Decision points |
|---|---|
| `if` | 1 |
| `else if` | 1 (the condition of an `else if` is a condition of its own) |
| `else` | 0 (it is the branch that is left when the others are not taken) |
| `if let` | 1 |
| `match` | the number of the arms (the match itself decides nothing, the arms do) |
| `while`, `while let`, `for`, `loop` | 1 each |
| `&&`, `\|\|` | 1 each (they are short circuits) |
| `?` | 0 (it propagates an error, it does not branch) |

### 24.7 The accessors are decided on the body

Rust has no convention of getters, so the frontend does not guess from the name: a
member that reads the data of its own type, that calls nothing, that reads no data of
another type, that takes no branch and that writes nothing of its own type is an
accessor, the same way it is in C, in C++ and in Go. A member that is written
`fn value(&self) -> i32 { self.seed }` is an accessor in Rust, and it is not one in
Java, where `getSeed()` is one by its name.

**The writes are recorded.** The frontend reads the assignments of a body and notes the
ones that write the state of the type that holds the member, so a member that writes
what it reads - `fn add(&mut self, amount: i32) { self.total = self.total + amount; }` -
is not a reader of that state. Without that, every member that touches the state of its
own type would be counted as an accessor of it, and the count of the accessors of a Rust
project would say nothing.

### 24.8 The visibility

Rust has three levels and the model has three:

| Written in Rust | Visibility in the model |
|---|---|
| `pub` | `PUBLIC` |
| `pub(crate)`, `pub(super)`, `pub(in path)` | `PACKAGE` |
| nothing | `PRIVATE` |

A member of a trait implementation that is written without `pub` is private, and the
members of a trait that are written without `pub` are private to the trait: a promise
does not open its operations to the world.

### 24.9 The ninth column of the audit of the shapes

The shapes program - a hierarchy of three types, a contract and the type that keeps
it, an enumeration, the counter of the module, a recursion, two members with the same
body and a call across the modules - is written in Rust as well, and the table of the
audit holds **807 cells** for the nine languages. **74** of them differ from the
column of Java, and every one of them is a fact of Rust:

| The measure | Java | Rust | The fact of the language |
|---|---|---|---|
| `SYS_PACKAGES` | 2 | 4 | Rust has a crate root and a module above the two modules of the program |
| `SYS_GLOBALS` | 0 | 1 | the counter of the module is a `static` in Rust and a static attribute of a type in Java |
| `SYS_LOC`, `SYS_NLOC` | 42 | 44 | the body of the counter of Rust writes the global in an `unsafe` block |
| `SYS_ABSTRACTNESS` | 0.2 | 0.1 | Java has an abstract class and Rust has not |
| `pkg:core` `A` | 0.222 | 0.111 | the same: the trait is the only abstract type of the program |
| `pkg:core` `D`, `DESCENDANT_RATIO`, `AVG_NDD`, `AVG_HIT` | differ | differ | the tree of the types of Rust is empty, for Rust has no inheritance |
| `pkg:core` `PACKAGE_LOC` | 39 | 41 | the `unsafe` block of the counter writes two lines more than the body of Java |
| `type:Base` `IS_ABSTRACT` | 1 | 0 | Rust has no abstract class |
| `type:*` `IS_STRUCT` | 0 | 1 | the types of Rust are structures |
| `type:*` `IS_EXPORTED` | 0 | 1 | every type of Rust is exported, and Java has no export |
| `type:Middle`, `type:Leaf` `DIT` | 2, 3 | 1, 1 | Rust has no class inheritance: the middle holds the base and the leaf holds the middle |
| `type:Middle`, `type:Leaf` `ANCESTORS`, `NOI` | 1, 2 | 0, 0 | the same: the parent is a field and not a supertype |
| `type:Base`, `type:Middle` `NDD`, `HIT` | 1, 2 / 1, 1 | 0, 0 / 0, 0 | the same: the tree of the types of Rust is empty |
| `type:Middle`, `type:Leaf` `DELEGATIONS` | 1, 1 | 0, 0 | the call on the parent is a delegation in Java and a call on a field in Rust |
| `type:Middle`, `type:Leaf` `INHERITED_FIELDS`, `INHERITED_OPS_USED` | 1, 1 | 0, 0 | Rust inherits nothing: the field that holds the parent is an own attribute |
| `type:Middle`, `type:Leaf` `NOA`, `ATTR` | 0 | 1 | the field that holds the other type is an attribute of the type |
| `type:Middle` `NIF` | 1 | 0 | the base of the hierarchy is an abstract class in Java and a plain structure in Rust, so the middle fulfils no contract there |
| `type:Color` `NOA`, `NSTATIC_FIELDS`, `NPA` | 3 | 0 | the variants of a Rust enumeration are not attributes of the model, while the constants of a Java enumeration are implicit static fields |
| `type:Counter` `NOA`, `NSTATIC_FIELDS`, `ATTR` | 1 | 0 | the counter of the module is a global and not an attribute of the type |
| `type:Counter` `NPA` | 1 | 0 | the same |
| `type:Counter` `GAGD` | 0 | 1 | the same: the member that writes the global breaks the rule of the global data |
| `type:Counter` `LOC`, `NLOC`, `MAX_LOC`, `AVG_LOC` | 4 | 6 | the `unsafe` block of Rust |
| `method:Counter.bump` `LOC`, `NLOC` | 4 | 6 | the `unsafe` block of Rust |
| `method:Counter.bump` `GLOBAL_ACCESSES` | 0 | 1 | the member writes the global of the module |
| `type:Base` `NOM_ACC`, `NOM_NONACC`, `WMC_SUB` | 0, 1, 1 | 1, 0, 0 | the accessor of Rust is decided on the body and not on the name |
| `type:ContractImpl` `NOPUBM` | 1 | 0 | the member of a trait implementation is private unless it is written `pub` |

The number of the gaps of the program is **zero** in Rust as well: the promise of the
contract is reached through the value of the promise, the member of the base is
reached through the field that holds it, and the counter of the module is reached
through its name.

### 24.10 The same thing has to be said again

This layer still covers the **direction of the precision**: a criterion that holds does
fire, and the numbers of its evidence are right. The **recall** is still unknown, and
that is still F3.


### 24.11 The truth of the rules of Rust

The measures have their truth, the report has its own, and the **rules** need a third one:
a criterion that fires when it should and stays quiet when it should. A rule that never
fires shortens the list of the findings, and the report looks perfectly well formed
either way.

`RustRuleGroundTruthTest` writes that truth for Rust: the same **eight groups of
samples** the other frontends use - the simple kinds, the hierarchies, the methods, the
coupling, the packages, the global data, the architecture and the split module - written in
Rust as well.
The test compares the **set** of the findings and not only the list of the rules, so a
finding too many or too few turns the test red, and it compares the level, the score and
every number of the evidence of every finding.

| | |
|---|---|
| The sample files | **56** Rust files under `arch-analyzer-rust/src/test/resources/rrules/` |
| The rules of the rule set | **36** |
| The findings | **111** |
| The test cases | **9** (one per group) |

**Every rule of the rule set of Rust fires on a sample of its own**. Two of them read
the tree of the promises, and the samples of the hierarchies show it: the chain of four
promises gives the depths 1, 2, 3 and 4, so the distorted hierarchy reports the third
promise and the fourth one, and the child promise that takes the promise of its parent
over and writes nothing of its own is reported by the tradition breaker. The chains of
calls are read as well: the sample of the chains walks six calls, the chain is six long,
and the rule of the message chains reports it.

Writing this truth also pinned down **eleven facts of the language** that the report
rests on: a module is a package of the model; a trait is a promise and not an ancestor,
so the tree of the classes of Rust is empty and the tree of the promises is the tree of
the traits; the members of an implementation belong to the type it is of, and the members
of a trait definition are the members of the trait; a type that holds another type holds
it as a field, so that is a composition and not an inheritance; the receiver of a member
is not a parameter; the name of a member is bound to a call by its name and its number of
parameters; the generics are ordinary types and a lifetime is not a type at all; the
decision points are the branches, and the question mark of Rust propagates an error
without branching; the visibility of a declaration is what it says; the chain of calls is
built of the calls alone, so the reading of a field is not a link of it; and the macros
are members of their module, while the body of a macro is blanked out before the parser
sees it.
### 24.12 The truth of the report of Rust

The measures have their truth, the rules have theirs, and the **report** needs a third one: the
report is where the numbers reach the reader, and a number that lands under the wrong key leaves the
model right and the report wrong - an error that is invisible in the report itself.

`RustReportGroundTruthTest` writes that truth for Rust: the command line runs over the sample of
the frontend - the crate of two modules - and the **eight places** of the report are compared with the
truth that was counted by hand from the source of the sample: the set of the entities, the table of
the measures, the pyramid, the relations, the packages, the completeness of the model, the quality
index and the findings with their evidence and the trace of their criterion.

| | |
|---|---|
| The entities of the report | **32** (5 types, 24 members, 2 packages and the system) |
| The numbers compared | **561** |
| The findings | **2** (the data class of the point, the SAP breaker of the other module) |
| The test cases | **3** |

The frontend holds the second truth as well: `RustModelRoundTripTest` writes the model of the sample,
reads it back through the language-neutral form of the core and compares every measure of every
entity, the kind of every type, the export mark and the edges of the model.

Writing the truth of the report pinned down **four facts of the language** that the numbers of this
sample rest on: the variants of an enumeration are not the attributes of the model, so the
enumeration of the sample holds no attribute at all; the promise is not an ancestor of the type that
keeps it, so the depth of every type of Rust is one and the number of its subclasses is zero; the
free functions of the modules are the members of the packages, and the seventeen of them are the free
functions of the system; and a unit struct is a type and not a value, so `let one = ReaderOne;`
binds the type of the unit struct to the variable and the calls made on it are resolved.


