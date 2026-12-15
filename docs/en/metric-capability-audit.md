> **English** | [../zh/metric-capability-audit.md](../zh/metric-capability-audit.md)

# Capability Audit - What Every Measure Can Say in Every Language

> **Question**: of the 105 measure ids of the core, is there one that cannot mean the same
> thing in one of the nine languages - either because the language has no such thing, or
> because the tool cannot see it?

> **Method**: the registry of the core was read and every one of its 109 calculators was
> read with it, so that the model fact each measure rests on is known. The nine frontends
> were then run over the three programs of the audit and over five little programs that
> hold one fact each, and the facts of their models were measured. Every one of the 105 ids
> was then given a verdict in each of the nine languages.

> **The result**: **945 cells** - 105 measures x 9 languages. **864 are full**, **34 are
> degraded**, **47 do not apply** and **none is unreliable**. The measures that do not apply
> are facts of the languages and nothing is wrong with them. The measures that are degraded
> are gaps of the tool, and they are the answer to the question of this document.

## 1. What was audited

| | |
|---|---|
| Measures in the registry | **109 calculators, 105 distinct ids** |
| Languages | Java, Python, C/C++, TypeScript, JavaScript, ArkTS, Kotlin, Go, Rust |
| Cells | **945** (105 measures x 9 languages) |
| Full | **864** |
| Degraded | **34** |
| Not applicable | **47** |
| Unreliable | **0** |
| Programs | the cross program, the shapes program and the reach program of the audit - the third one holds the twelve measures that the two other programs never reach - and five little programs that hold one fact each |
| The matrix lives in | `MetricCapabilityAuditTest` of the module `arch-analyzer-audit` |

The three verdicts mean this:

| Verdict | What it means | What it is worth |
|---|---|---|
| **full** | the language has the thing the measure counts, and the frontend reads it the way the measure is written | the number can be compared with the number of another language |
| **degraded** | the language has the thing, but the tool cannot see all of it: the measure computes and it is too small, or it never leaves zero | the number is there and it does not mean what it says |
| **not applicable** | the language has no such thing, so the measure has no meaning there | the number is zero and it means nothing; no rule of that language may use it |
| **unreliable** | the language has the thing, but the frontend resolves a fact wrongly, so the number is not the number the measure describes | the number is there and it is wrong |

The difference between the last three is the important one. A measure that does not apply is
a fact of the language and nothing is wrong: Java has no global variable, so the three
measures of the global data have no object to count, and that is the end of it. A measure
that is degraded is a gap of the tool: JavaScript does not state the type of a receiver, so
the measure of the coupling is zero on every type of JavaScript - and a zero that is the
sign of a broken measure looks like a clean bill of health.

## 2. The summary, per language

| Language | Full | Degraded | Not applicable | Unreliable | What the degraded ones are |
|---|---|---|---|---|---|
| Java | 99 | 0 | 6 | 0 | - |
| Python | 101 | 0 | 4 | 0 | - |
| C/C++ | 102 | 0 | 3 | 0 | - |
| TypeScript | **105** | 0 | 0 | 0 | - |
| JavaScript | 65 | **34** | 6 | 0 | the family of the coupling, of the foreign data and of the packages of the project, because the type of a receiver cannot be inferred |
| ArkTS | **105** | 0 | 0 | 0 | - |
| Kotlin | 103 | 0 | 2 | 0 | - |
| Go | 91 | 0 | 14 | 0 | - |
| Rust | 93 | 0 | 12 | 0 | - |

**Python holds every measure that its language has a use for**: the global data of Python is
read with the parse tree and not with a text scan (D86), the read of a field of an ancestor
goes through the call of super (D87) and the chains of the calls are found in the syntax
tree (D88). The four measures that Python has no use for are the interface, the enumeration,
the structure and the export mark.

**TypeScript and ArkTS are the two languages in which every one of the 105 measures means
what it says.** They have an interface, an enumeration, a structure (a type alias), an
export mark, a static member, a global variable, an import and a type for every parameter,
and the frontend of the TypeScript compiler reads all of them. The seven other languages
have the measures that their language has no use for, and JavaScript has thirty-four that
are degraded; what every language loses is written down below.

## 3. The matrix

| Measure | java | python | cxx | typescript | javascript | arkts | kotlin | go | rust |
|---|---|---|---|---|---|---|---|---|---|
| `NOM` | full | full | full | full | full | full | full | full | full |
| `NOA` | full | full | full | full | full | full | full | full | full |
| `NOPUBM` | full | full | full | full | full | full | full | full | full |
| `NOM_ACC` | full | full | full | full | full | full | full | full | full |
| `NOM_NONACC` | full | full | full | full | full | full | full | full | full |
| `WMC` | full | full | full | full | full | full | full | full | full |
| `WMC_SUB` | full | full | full | full | full | full | full | full | full |
| `CYCLO` | full | full | full | full | full | full | full | full | full |
| `WOC` | full | full | full | full | full | full | full | full | full |
| `LOC` | full | full | full | full | full | full | full | full | full |
| `NOC` | full | full | full | full | full | full | full | full | full |
| `NOC_TREE` | full | full | full | full | full | full | full | full | full |
| `TCC` | full | full | full | full | full | full | full | full | full |
| `LCC` | full | full | full | full | full | full | full | full | full |
| `ATFD` | full | full | full | full | degraded | full | full | full | full |
| `FDP` | full | full | full | full | degraded | full | full | full | full |
| `LAA` | full | full | full | full | degraded | full | full | full | full |
| `CBO` | full | full | full | full | degraded | full | full | full | full |
| `FANOUT` | full | full | full | full | degraded | full | full | full | full |
| `FANIN` | full | full | full | full | degraded | full | full | full | full |
| `CALLERS` | full | full | full | full | degraded | full | full | full | full |
| `AFD` | full | full | full | full | degraded | full | full | full | full |
| `ATFD_MAX` | full | full | full | full | degraded | full | full | full | full |
| `FDP_MAX` | full | full | full | full | degraded | full | full | full | full |
| `LAA_MIN` | full | full | full | full | degraded | full | full | full | full |
| `IF` | full | full | full | full | degraded | full | full | full | full |
| `CE` | full | full | full | full | degraded | full | full | full | full |
| `CA` | full | full | full | full | degraded | full | full | full | full |
| `MAX_DEP_IF` | full | full | full | full | degraded | full | full | full | full |
| `A` | full | full | full | full | not applicable | full | full | full | full |
| `DIT` | full | full | full | full | full | full | full | not applicable | not applicable |
| `ANCESTORS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `DESCENDANT_RATIO` | full | full | full | full | full | full | full | not applicable | not applicable |
| `NDD` | full | full | full | full | full | full | full | not applicable | not applicable |
| `HIT` | full | full | full | full | full | full | full | not applicable | not applicable |
| `AVG_NDD` | full | full | full | full | full | full | full | not applicable | not applicable |
| `AVG_HIT` | full | full | full | full | full | full | full | not applicable | not applicable |
| `IS_INTERFACE` | full | not applicable | not applicable | full | not applicable | full | full | full | full |
| `IS_ABSTRACT` | full | full | full | full | not applicable | full | full | full | full |
| `IS_ENUM` | full | not applicable | full | full | not applicable | full | full | not applicable | full |
| `IS_STRUCT` | not applicable | not applicable | full | full | not applicable | full | not applicable | full | full |
| `IS_EXPORTED` | not applicable | not applicable | not applicable | full | full | full | not applicable | full | full |
| `UNUSED_IMPORTS` | full | full | not applicable | full | full | full | full | not applicable | full |
| `GAGD` | not applicable | full | full | full | full | full | full | full | full |
| `GLOBAL_ACCESSES` | not applicable | full | full | full | full | full | full | full | full |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | not applicable | full | full | full | full | full | full | full | full |
| `NPARAM` | full | full | full | full | full | full | full | full | full |
| `NLOC` | full | full | full | full | full | full | full | full | full |
| `MAX_LOC` | full | full | full | full | full | full | full | full | full |
| `AVG_LOC` | full | full | full | full | full | full | full | full | full |
| `MAX_CYCLO` | full | full | full | full | full | full | full | full | full |
| `AVG_CYCLO` | full | full | full | full | full | full | full | full | full |
| `MAX_NESTING` | full | full | full | full | full | full | full | full | full |
| `NSTATIC` | full | full | full | full | full | full | full | not applicable | not applicable |
| `NSTATIC_FIELDS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `RFC` | full | full | full | full | degraded | full | full | full | full |
| `NOO` | full | full | full | full | full | full | full | full | full |
| `NOO_SUPERCLASS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `NOI` | full | full | full | full | full | full | full | full | full |
| `NNEW` | full | full | full | full | full | full | full | full | full |
| `INHERITED_USED` | full | full | full | full | full | full | full | not applicable | not applicable |
| `INHERITED_OPS_USED` | full | full | full | full | full | full | full | full | full |
| `ATTR` | full | full | full | full | degraded | full | full | full | full |
| `ACCESSED_TYPES` | full | full | full | full | degraded | full | full | full | full |
| `CPFD` | full | full | full | full | degraded | full | full | full | full |
| `DELEGATIONS` | full | full | full | full | degraded | full | full | full | full |
| `DUP_LINES` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES_LOCAL` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES_SIBLING` | full | full | full | full | full | full | full | full | full |
| `DUP_RATIO` | full | full | full | full | full | full | full | full | full |
| `CHAIN_LENGTH` | full | full | full | full | full | full | full | full | full |
| `ATFD_W` | full | full | full | full | degraded | full | full | full | full |
| `CLIENT_CLASSES` | full | full | full | full | degraded | full | full | full | full |
| `INDIRECT_DEPS` | full | full | full | full | degraded | full | full | full | full |
| `UNUSED_MEMBERS` | full | full | full | full | degraded | full | full | full | full |
| `RECURSIVE` | full | full | full | full | degraded | full | full | full | full |
| `AFFECTED_CALLERS` | full | full | full | full | degraded | full | full | full | full |
| `SHARED_ATTRIBUTES` | full | full | full | full | degraded | full | full | full | full |
| `INHERITED_FIELDS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `CM_PAIRS` | full | full | full | full | full | full | full | full | full |
| `CM` | full | full | full | full | full | full | full | full | full |
| `NCM` | full | full | full | full | full | full | full | full | full |
| `LCOM` | full | full | full | full | full | full | full | full | full |
| `LCOM_H` | full | full | full | full | full | full | full | full | full |
| `D` | full | full | full | full | degraded | full | full | full | full |
| `MIF` | full | full | full | full | degraded | full | full | full | full |
| `PACKAGE_LOC` | full | full | full | full | full | full | full | full | full |
| `PACKAGE_CYCLO` | full | full | full | full | full | full | full | full | full |
| `CLUMP_PARAMS` | full | full | full | full | degraded | full | full | full | full |
| `SYS_TYPES` | full | full | full | full | full | full | full | full | full |
| `SYS_PACKAGES` | full | full | full | full | full | full | full | full | full |
| `SYS_METHODS` | full | full | full | full | full | full | full | full | full |
| `SYS_FREE_FUNCTIONS` | not applicable | full | full | full | full | full | full | full | full |
| `SYS_GLOBALS` | full | full | full | full | full | full | full | full | full |
| `SYS_LOC` | full | full | full | full | full | full | full | full | full |
| `SYS_NLOC` | full | full | full | full | full | full | full | full | full |
| `SYS_COMPLEXITY` | full | full | full | full | full | full | full | full | full |
| `SYS_AVG_COMPLEXITY` | full | full | full | full | full | full | full | full | full |
| `SYS_ABSTRACTNESS` | full | full | full | full | not applicable | full | full | full | full |
| `SYS_AVG_FANOUT` | full | full | full | full | degraded | full | full | full | full |
| `SYS_CALLS` | full | full | full | full | degraded | full | full | full | full |
| `SYS_DUPLICATION` | full | full | full | full | full | full | full | full | full |
| `SYS_TYPE_DEPS` | full | full | full | full | degraded | full | full | full | full |
| `SYS_PACKAGE_DEPS` | full | full | full | full | degraded | full | full | full | full |
| `NPA` | full | full | full | full | full | full | full | full | full |
## 4. The measures that do not apply

| Measure | Languages | The fact of the language |
|---|---|---|
| `IS_INTERFACE` | Python, C/C++, JavaScript | the language has no interface syntax |
| `IS_ENUM` | Python, JavaScript, Go | Python has a class that derives from the enumeration of the standard library, Go has a type of an integer, JavaScript has an object of constants |
| `IS_STRUCT` | Java, Python, JavaScript, Kotlin | the language has no keyword that declares a structure |
| `IS_ABSTRACT` | JavaScript | the language has no abstract class |
| `IS_EXPORTED` | Java, Python, C/C++, Kotlin | the language has no keyword that declares a type exported to the other modules |
| `NSTATIC`, `NSTATIC_FIELDS` | Go, Rust | the language has no static member; the static of the module of Rust is a global variable and is counted as one |
| `UNUSED_IMPORTS` | C/C++, Go | C/C++ has an include and not an import, and Go refuses an unused import at compile time |
| `GAGD`, `GLOBAL_ACCESSES`, `CROSS_PACKAGE_GLOBAL_ACCESSES` | Java | a field at file scope is not legal Java |
| `DIT`, `ANCESTORS`, `NDD`, `HIT`, `AVG_NDD`, `AVG_HIT`, `DESCENDANT_RATIO` | Go, Rust | the language has no class inheritance; what Go and Rust have is a contract, and the contract family is measured |
| `NOO_SUPERCLASS` | Go, Rust | the language has no superclass at all |
| `INHERITED_USED`, `INHERITED_FIELDS` | Go, Rust | the ancestor of the language is a contract, and a contract holds no field |
| `A`, `SYS_ABSTRACTNESS` | JavaScript | the language has no abstract class |
| `SYS_FREE_FUNCTIONS` | Java | Java has no function at the scope of the module |

**These 47 cells are not gaps.** They are the facts of the languages, and the rule files
of the nine frontends already respect them: the rule of the unnecessary coupling is not in
the rule set of C/C++ and of Go, the rule of the global data is not in the rule set of Java,
and the criterion of the hierarchy of Go and of Rust looks at the contract instead of the
class.

## 5. The measures that are degraded

These 34 cells are the gaps of the tool. The language has the thing, and the tool does not
see all of it. Every one of them is in JavaScript.

| Measures | Language | What the tool cannot see | The measurement |
|---|---|---|---|
| `CBO`, `FANOUT`, `FANIN`, `RFC`, `CALLERS`, `CLIENT_CLASSES`, `INDIRECT_DEPS`, `AFFECTED_CALLERS`, `UNUSED_MEMBERS`, `RECURSIVE`, `DELEGATIONS`, `SYS_CALLS`, `SYS_AVG_FANOUT` | JavaScript | the receiver of a call is not known, so the call is not resolved | the shapes program: the eight other languages resolve **5** calls, JavaScript resolves **3** |
| `ATFD`, `FDP`, `LAA`, `AFD`, `ATFD_MAX`, `FDP_MAX`, `LAA_MIN`, `ATFD_W`, `ATTR`, `ACCESSED_TYPES`, `CPFD`, `SHARED_ATTRIBUTES` | JavaScript | the provider of the data is not known, so the data is not attributed to a type | the coupling of the type `App` of the shapes program is **0** in JavaScript and **2** in the other eight |
| `IF`, `CE`, `CA`, `MAX_DEP_IF`, `MIF`, `D`, `SYS_TYPE_DEPS`, `SYS_PACKAGE_DEPS` | JavaScript | the edges of the packages are drawn from the calls and from the references, and both are missing | the package of the core has **0** outgoing edge in JavaScript and **1** in the other eight |
| `CLUMP_PARAMS` | JavaScript | a parameter carries no type without an annotation, so the groups of parameters that travel together cannot be seen | the types of the parameters are read in the eight other languages and are not read in JavaScript |

The JavaScript row is the one that is already on record (**D72**): a JavaScript project
whose types are not written down is measured with a coupling that says nothing. It is also
the only language that is degraded today.

**The three rows that the first run of this audit found are gone.** They were the structure
and the export mark of Go, the export mark of Rust and the `use` declarations of Rust, and
they are written down in the gap list as **D81**, **D82** and **D83**. What they had in
common is worth keeping: they were measures that no rule of the language used, so nothing
broke while they were wrong. A measure that is dead is a measure that nobody notices is
dead, and that is exactly why the audit has to be written down.

### 5.1 The measures that are unreliable

**There is none.** The first run of the audit found one: the global accesses of Python were
read by a text scan of the body of the member, and the scan took an attribute of the own type
for a read of the global variable of the same name, while the read that a `global` declaration
writes down was missed. It was written down as **D86**.

**This was the one defect that the audit found in a frontend that was considered complete.**
The scan is the same one that the frontend of Go had until D40 replaced it with a walk of the
parse tree. The one of Python is now a walk of the parse tree as well: the scope of the member
is collected with the `ast` module of CPython, the `global` declaration says that the name
**is** the global, and an attribute of the own type is never a global. The regression test is
`PythonGlobalScopeTest`.

## 6. The blind spots of the audit itself

The audit compares the 105 measures across the nine languages on three programs. Such a
comparison is only as good as the programs: **a measure that never leaves zero is compared
at zero**, and a change in it would not turn the build red.

| Language | Measures that the three programs never reach | Of them: the language has no use for the measure |
|---|---|---|
| Java | 10 | 6 |
| Python | 9 | 4 |
| C/C++ | 5 | 3 |
| TypeScript | 4 | 0 |
| JavaScript | 16 | 6 |
| ArkTS | 3 | 0 |
| Kotlin | 4 | 2 |
| Go | 13 | 13 |
| Rust | 13 | 12 |

**The third program of the audit - the reach program - was written for the twelve measures
that no language of the audit reached.** It holds a call made on the result of another call,
three members that take the same group of parameter types, a type that takes its data from a
type of another package, a type that reads a global variable of another package, two types
that write the same lines, two types that share a supertype and write the same lines, a
member that reads a field of an ancestor, a static member, an attribute that three types read
and a function at the scope of the module - and it is written in all nine languages. Its
table has twelve rows and nine languages, and the test that holds it is
`ReachMetricAuditTest`.

**No measure is left unreached by every language of the audit.** What is left is per
language, and the test of the audit writes it down measure by measure. Much of it is a
fact of the language rather than a hole: thirteen of the fourteen measures that Go has no
use for are never reached in Go, and twelve of the thirteen that Rust has no use for are
never reached in Rust. The rest are blind spots of the programs rather than of the
languages: TypeScript and ArkTS never reach a structure, an accessor, an override of a
superclass and an import that nothing uses, because no program of the audit holds them,
and JavaScript never reaches the nine measures of the coupling, because the type of a
receiver is not known there.

## 7. What is missing

| | Gap | Where it is written down |
|---|---|---|
| 1 | **The coupling of a JavaScript project whose types are not written down says nothing.** The whole family of the coupling reads zero, and the zero looks like a clean bill of health. | **D72** (on record) |

**Nothing else is open.** The first run of this audit found six gaps and the second run
found three more, and all nine of them are fixed:

| Gap | What it was | Where it is written down |
|---|---|---|
| The export mark of a type is read by the TypeScript family alone | Go writes an exported type with a capital letter and Rust writes it with `pub`; neither frontend read the mark of a type, so `IS_EXPORTED` was zero on every type of the two languages | **D81** |
| The structure of Go is registered as a class | the frontend of Go registered every type that is not an interface as a class, so `IS_STRUCT` never fired in Go although Go has the keyword | **D82** |
| The `use` declarations of Rust are not recorded | the frontend of Rust recorded none of them, so `UNUSED_IMPORTS` was zero on every type of Rust and the rule of the unnecessary coupling could not exist there | **D83** |
| Rust has no sample of the cross program | the family of the coupling of Rust - the foreign data, the parameter types, the return types - was compared with no other language at all | **D84** |
| Twelve measures are compared across the nine languages only at the value zero | they were not broken, but the audit did not check them, so they could drift without the build noticing | **D85** |
| The global data of Python is measured wrongly | the three measures of the global data read a text scan of the body of the member, and the scan took an attribute of the own type for a read of the global variable of the same name | **D86** |
| The read of a field of an ancestor through `super` is missed in Python | `super().field` was not an access at all, so `INHERITED_USED` was zero on every member of every Python program | **D87** |
| The chains of the calls are found by a guess in Python and in C/C++ | the chain of Python was guessed from the text of the body and the chain of C/C++ was built from an identity of the cursor that is not unique, so both could be wrong or missing | **D88** |
| An attribute of a class of Python is not read as an attribute | the owner of an attribute was only a local variable, so `Tally.calls` was read as nothing at all | **D89** |

**What the nine have in common**: every one of them is a fact that the frontend of a
language could read and did not read. The export mark is a word that is already read for the
members of the type, the structure of Go is the keyword that is already read for the name of
the type, and the `use` declaration of Rust is a list that the parser already hands over. The
three of the second run are the same kind of thing: the call of super, the receiver of a call
and the owner of an attribute are all written down in the program.

## 8. How the matrix is kept honest

The matrix of this document is not written by hand twice: the test of the module
`arch-analyzer-audit` holds it, and it compares the matrix of the documentation with the
matrix of the test, so that the two cannot drift apart.

| Check | What it holds |
|---|---|
| every measure of the registry has a verdict in every language | a measure that is added to the core later and that is not classified fails the build |
| the numbers of the verdicts are the ones this document writes down | 99/0/6, 101/0/4, 102/0/3, 105/0/0, 65/34/6, 105/0/0, 103/0/2, 91/0/14, 93/0/12 |
| the language that has no global variable holds none | Java holds no package level variable, the other eight hold at least one |
| the languages that have no class inheritance hold no edge of the hierarchy of the classes | Go and Rust hold none, the other seven hold at least one |
| the language that cannot resolve the receiver resolves fewer calls | JavaScript resolves 3 calls of the shapes program, the seven other languages resolve 5 |
| the structure of Go is registered as a structure of the model | the kind of the type `Holder` of Go is `STRUCT` |
| the export mark of a type is read by every language that has one | `Holder` is exported in TypeScript, in Go and in Rust, and it is not exported in Java |
| the enumeration of Python is a class of the model | the kind of the type `Color` of Python is `CLASS` |
| the imports of Java and the `use` declarations of Rust are recorded | the Java sample records the import that nothing uses, and so does the Rust sample with its two `use` declarations |
| the measures that the programs of the audit never exercise are the ones it writes down | 10, 9, 5, 4, 16, 3, 4, 13 and 13 measures, and no measure that no language reaches |
| the documentation of the audit holds the matrix of the test | the 945 cells of this document are compared with the 945 cells of the test |

**What this audit does not say**: it says nothing about whether a number is *right*. The
truth of the numbers is the business of the other two audits of the module - the one that
compares the nine frontends with one another and the one that counts the truth of the
shapes program by hand - and of the truth of the rules. This document says what a number
can mean, and that is a different question.
