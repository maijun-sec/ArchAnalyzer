> **English** | [../zh/metric-capability-audit.md](../zh/metric-capability-audit.md)

# Capability Audit - What Every Measure Can Say in Every Language

> **Question**: of the 113 measure ids of the core, is there one that cannot mean the same
> thing in one of the nine languages - either because the language has no such thing, or
> because the tool cannot see it?

> **Method**: the registry of the core was read and every one of its 115 calculators was
> read with it, so that the model fact each measure rests on is known. The nine frontends
> were then run over the three programs of the audit and over five little programs that
> hold one fact each, and the facts of their models were measured. Every one of the 113 ids
> was then given a verdict in each of the nine languages.

> **The result**: **1017 cells** - 113 measures x 9 languages. **964 are full**, **none is
> degraded**, **53 do not apply** and **none is unreliable**.
> The measures that do not apply are facts of the languages and nothing is wrong with them.
> The thirty-four cells that were degraded once were the ones of JavaScript, and they rest
> on the type of a receiver - a type that the call sites of a program now tell, and that the
> members that are called on a parameter tell as well when no call site fills it. The two
> cells that were degraded last are full too: a JavaScript source writes no type for a
> parameter, so the receiver of a call is known from the members that are called on it, and
> the method that nobody calls has its external calls as well - the shapes program of the
> audit reads 2 there where the eight other languages read 2.

## 1. What was audited

| | |
|---|---|
| Measures in the registry | **117 calculators, 113 distinct ids** |
| Languages | Java, Python, C/C++, TypeScript, JavaScript, ArkTS, Kotlin, Go, Rust |
| Cells | **1017** (113 measures x 9 languages) |
| Full | **964** |
| Degraded | **0** |
| Not applicable | **53** |
| Unreliable | **0** |
| Programs | the cross program, the shapes program, the reach program and the facets program of the audit - the third one holds the thirteen measures that the two other programs never reach, and the fourth one holds the facets that the three other programs never reach - and five little programs that hold one fact each |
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
that is degraded is a gap of the tool: a language that does not state the type of a receiver
leaves the measure of the coupling too small, and a number that is too small looks like a
clean bill of health. **No measure is degraded now**: the last two cells were the ones of
JavaScript, and the frontend reads the receiver of a call even when nobody hands the
parameter over.

## 2. The summary, per language

| Language | Full | Degraded | Not applicable | Unreliable | What the degraded ones are |
|---|---|---|---|---|---|
| Java | 106 | 0 | 7 | 0 | - |
| Python | 109 | 0 | 4 | 0 | - |
| C/C++ | 110 | 0 | 3 | 0 | - |
| TypeScript | **113** | 0 | 0 | 0 | - |
| JavaScript | 106 | 0 | 7 | 0 | - |
| ArkTS | **113** | 0 | 0 | 0 | - |
| Kotlin | 111 | 0 | 2 | 0 | - |
| Go | 97 | 0 | 16 | 0 | - |
| Rust | 99 | 0 | 14 | 0 | - |

**Python holds every measure that its language has a use for**: the global data of Python is
read with the parse tree and not with a text scan (D86), the read of a field of an ancestor
goes through the call of super (D87) and the chains of the calls are found in the syntax
tree (D88). The four measures that Python has no use for are the interface, the enumeration,
the structure and the export mark.

**TypeScript and ArkTS are the two languages in which every one of the 113 measures means
what it says.** They have an interface, an enumeration, a structure (a type alias), an
export mark, a static member, a global variable, an import and a type for every parameter,
and the frontend of the TypeScript compiler reads all of them. The seven other languages
have the measures that their language has no use for, and **JavaScript takes the type of a
parameter from the call sites that fill it**, so the thirty-four cells of the coupling that
were degraded are full as well; what every language loses is written down below.

**JavaScript has no degraded measure any more**: a JavaScript source writes no type for a
parameter, so the receiver of a call is known from the call sites that fill the parameter -
and, when no call site fills it, from the members that are called on it. The shapes program
of the audit calls `App.use` from nowhere, and the two external calls of that method are
counted all the same: JavaScript reads 2 where the eight other languages read 2. The
measures of the coupling keep their verdict of full, for the programs of the audit hand the
receiver over - the facets program reads the same coupling in JavaScript as in Java.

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
| `ATFD` | full | full | full | full | full | full | full | full | full |
| `FDP` | full | full | full | full | full | full | full | full | full |
| `LAA` | full | full | full | full | full | full | full | full | full |
| `CBO` | full | full | full | full | full | full | full | full | full |
| `FANOUT` | full | full | full | full | full | full | full | full | full |
| `FANIN` | full | full | full | full | full | full | full | full | full |
| `CALLERS` | full | full | full | full | full | full | full | full | full |
| `EXTERNAL_CALLS` | full | full | full | full | full | full | full | full | full |
| `EXTERNAL_TYPES` | full | full | full | full | full | full | full | full | full |
| `AFD` | full | full | full | full | full | full | full | full | full |
| `ATFD_MAX` | full | full | full | full | full | full | full | full | full |
| `FDP_MAX` | full | full | full | full | full | full | full | full | full |
| `LAA_MIN` | full | full | full | full | full | full | full | full | full |
| `IF` | full | full | full | full | full | full | full | full | full |
| `CE` | full | full | full | full | full | full | full | full | full |
| `CA` | full | full | full | full | full | full | full | full | full |
| `MAX_DEP_IF` | full | full | full | full | full | full | full | full | full |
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
| `RFC` | full | full | full | full | full | full | full | full | full |
| `NOO` | full | full | full | full | full | full | full | full | full |
| `NOO_SUPERCLASS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `NIF` | full | full | full | full | not applicable | full | full | full | full |
| `NOI` | full | full | full | full | full | full | full | full | full |
| `NNEW` | full | full | full | full | full | full | full | full | full |
| `INHERITED_USED` | full | full | full | full | full | full | full | not applicable | not applicable |
| `INHERITED_OPS_USED` | full | full | full | full | full | full | full | full | full |
| `ATTR` | full | full | full | full | full | full | full | full | full |
| `ACCESSED_TYPES` | full | full | full | full | full | full | full | full | full |
| `CPFD` | full | full | full | full | full | full | full | full | full |
| `DELEGATIONS` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES_LOCAL` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES_SIBLING` | full | full | full | full | full | full | full | full | full |
| `DUP_LINES_PACKAGE` | full | full | full | full | full | full | full | full | full |
| `DUP_RATIO` | full | full | full | full | full | full | full | full | full |
| `CHAIN_LENGTH` | full | full | full | full | full | full | full | full | full |
| `ATFD_W` | full | full | full | full | full | full | full | full | full |
| `CLIENT_CLASSES` | full | full | full | full | full | full | full | full | full |
| `INDIRECT_DEPS` | full | full | full | full | full | full | full | full | full |
| `UNUSED_MEMBERS` | full | full | full | full | full | full | full | full | full |
| `RECURSIVE` | full | full | full | full | full | full | full | full | full |
| `AFFECTED_CALLERS` | full | full | full | full | full | full | full | full | full |
| `SHARED_ATTRIBUTES` | full | full | full | full | full | full | full | full | full |
| `INHERITED_FIELDS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `INHERITED_MEMBERS` | full | full | full | full | full | full | full | not applicable | not applicable |
| `INHERITED_REFUSED` | full | full | full | full | full | full | full | not applicable | not applicable |
| `CM_PAIRS` | full | full | full | full | full | full | full | full | full |
| `CM` | full | full | full | full | full | full | full | full | full |
| `NCM` | full | full | full | full | full | full | full | full | full |
| `LCOM` | full | full | full | full | full | full | full | full | full |
| `LCOM_H` | full | full | full | full | full | full | full | full | full |
| `D` | full | full | full | full | full | full | full | full | full |
| `MIF` | full | full | full | full | full | full | full | full | full |
| `PACKAGE_LOC` | full | full | full | full | full | full | full | full | full |
| `PACKAGE_CYCLO` | full | full | full | full | full | full | full | full | full |
| `PACKAGE_ATTRIBUTES` | full | full | full | full | full | full | full | full | full |
| `PACKAGE_METHODS` | full | full | full | full | full | full | full | full | full |
| `CLUMP_PARAMS` | full | full | full | full | full | full | full | full | full |
| `SYS_TYPES` | full | full | full | full | full | full | full | full | full |
| `SYS_PACKAGES` | full | full | full | full | full | full | full | full | full |
| `SYS_METHODS` | full | full | full | full | full | full | full | full | full |
| `SYS_FREE_FUNCTIONS` | not applicable | full | full | full | full | full | full | full | full |
| `SYS_GLOBALS` | not applicable | full | full | full | full | full | full | full | full |
| `SYS_LOC` | full | full | full | full | full | full | full | full | full |
| `SYS_NLOC` | full | full | full | full | full | full | full | full | full |
| `SYS_COMPLEXITY` | full | full | full | full | full | full | full | full | full |
| `SYS_AVG_COMPLEXITY` | full | full | full | full | full | full | full | full | full |
| `SYS_ABSTRACTNESS` | full | full | full | full | not applicable | full | full | full | full |
| `SYS_AVG_FANOUT` | full | full | full | full | full | full | full | full | full |
| `SYS_CALLS` | full | full | full | full | full | full | full | full | full |
| `SYS_DUPLICATION` | full | full | full | full | full | full | full | full | full |
| `SYS_TYPE_DEPS` | full | full | full | full | full | full | full | full | full |
| `SYS_PACKAGE_DEPS` | full | full | full | full | full | full | full | full | full |
| `NPA` | full | full | full | full | full | full | full | full | full |
## 4. The measures that do not apply

| Measure | Languages | The fact of the language |
|---|---|---|
| `IS_INTERFACE` | Python, C/C++, JavaScript | the language has no interface syntax |
| `IS_ENUM` | Python, JavaScript, Go | Python has a class that derives from the enumeration of the standard library, Go has a type of an integer, JavaScript has an object of constants |
| `IS_STRUCT` | Java, Python, JavaScript, Kotlin | the language has no keyword that declares a structure |
| `IS_ABSTRACT` | JavaScript | the language has no abstract class |
| `NIF` | JavaScript | the language has neither an interface nor an abstract class, so it has no contract to fulfil |
| `IS_EXPORTED` | Java, Python, C/C++, Kotlin | the language has no keyword that declares a type exported to the other modules |
| `NSTATIC`, `NSTATIC_FIELDS` | Go, Rust | the language has no static member; the static of the module of Rust is a global variable and is counted as one |
| `UNUSED_IMPORTS` | C/C++, Go | C/C++ has an include and not an import, and Go refuses an unused import at compile time |
| `GAGD`, `GLOBAL_ACCESSES`, `CROSS_PACKAGE_GLOBAL_ACCESSES`, `SYS_GLOBALS` | Java | a field at file scope is not legal Java |
| `DIT`, `ANCESTORS`, `NDD`, `HIT`, `AVG_NDD`, `AVG_HIT`, `DESCENDANT_RATIO` | Go, Rust | the language has no class inheritance; what Go and Rust have is a contract, and the contract family is measured |
| `NOO_SUPERCLASS` | Go, Rust | the language has no superclass at all |
| `INHERITED_USED`, `INHERITED_FIELDS` | Go, Rust | the ancestor of the language is a contract, and a contract holds no field |
| `INHERITED_MEMBERS`, `INHERITED_REFUSED` | Go, Rust | the ancestor of the language is a contract, and a contract holds no member to inherit |
| `A`, `SYS_ABSTRACTNESS` | JavaScript | the language has no abstract class |
| `SYS_FREE_FUNCTIONS` | Java | Java has no function at the scope of the module |

**These 53 cells are not gaps.** They are the facts of the languages, and the rule files
of the nine frontends already respect them: the rule of the unnecessary coupling is not in
the rule set of C/C++ and of Go, the rule of the global data is not in the rule set of Java,
and the criterion of the hierarchy of Go and of Rust looks at the contract instead of the
class.

## 5. The measures that are degraded

**There is none.** The thirty-four cells that were degraded belonged to JavaScript, and they
are the cells that rest on the type of a receiver. A JavaScript source writes no type for
a parameter, so the compiler knows nothing about it - and the tool used to know nothing
either, so the whole family of the coupling read zero on every type of every JavaScript
project. The frontend asks the **call sites** now what they fill the parameter with: the
caller hands over a value, the compiler knows the type of that value, and the parameter
takes it. The gap was written down as **D72**, and it is closed this round. The **two cells
that were degraded last** - the external calls and the external types of a method that
nobody calls - are closed as well: the type of such a parameter comes from the members that
are called on it, and the receiver of the call is found. The gap was written down as
**D224**, and it is closed this round.

The evidence is the **facets program** of the audit, the fourth one: its JavaScript
version writes no type down at all, and its coupling is the coupling of the same program in
Java. The three readers of the program read three attributes of a type of the other
package, so the measure of the foreign data is three and the measure of the providers is
one in every language of the audit, JavaScript included.

**What is left of the limit**: a parameter that nobody describes, that no call site fills
and on which no member is called is still a parameter without a type. That is the same
limit that a TypeScript program has when it writes no annotation, and it is a fact of the
language and not a gap of the tool.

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

The audit compares the 113 measures across the nine languages on four programs. Such a
comparison is only as good as the programs: **a measure that never leaves zero is compared
at zero**, and a change in it would not turn the build red.

| Language | Measures that the four programs never reach | Of them: the language has no use for the measure |
|---|---|---|
| Java | 7 | 7 |
| Python | 5 | 4 |
| C/C++ | 4 | 3 |
| TypeScript | 0 | 0 |
| JavaScript | 7 | 7 |
| ArkTS | 0 | 0 |
| Kotlin | 2 | 2 |
| Go | 15 | 15 |
| Rust | 13 | 13 |

**The third program of the audit - the reach program - was written for the twelve measures
that no language of the audit reached, and it holds a thirteenth one now: the lines that
two packages write the same way.** It holds a call made on the result of another call,
three members that take the same group of parameter types, a type that takes its data from a
type of another package, a type that reads a global variable of another package, two types
that write the same lines, two types that share a supertype and write the same lines, a
member that reads a field of an ancestor, a static member, an attribute that three types read, a function at the scope of the
module and a block of lines that two packages write the same way - and it is written in all
nine languages. Its table has thirteen rows and nine languages, and the test that holds it is
`ReachMetricAuditTest`.

**The fourth program of the audit - the facets program - was written for the facets that
the three other programs never reached.** It holds an accessor, a member that a type
overrides, an import that nothing uses, a type that is abstract in the language that has
abstract classes, a type that is an alias in the language that has type aliases, a type
whose data the other package reads through a parameter and three types that take the same
pair of parameters - and it is written in all nine languages. Its table has eleven rows and
nine languages, and the test that holds it is `FacetsMetricAuditTest`.

**Almost every measure that a language never reaches is one that the language has no use for.** Two of them are not: the number of the contracts in Python and the structure in C/C++ - the language has abstract classes and the language has the keyword of a structure, but none of the four programs of the audit holds a type that keeps a contract or a structure.
That is the first time the audit says so for all nine languages at once: the blind spots of
the programs are gone, and what is left is the fact of the languages. Go has no class
inheritance and no static member, and Rust has no class inheritance either; the seven
measures that JavaScript has no use for are the interface, the enumeration, the structure,
the abstract class and the number of the contracts. Two of the measures that Go and Rust have no use for do reach a
value all the same - the depth of the hierarchy counts the type itself, so it stands at
one - and the audit compares them like that.

## 7. What is missing

| | Gap | Where it is written down |
|---|---|---|
| - | - | - |

**Nothing is open.** The first run of this audit found six gaps, the second run found three
more and the third run found three again, and all twelve of them are fixed:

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
| The coupling of a JavaScript project whose types are not written down says nothing | the type of a receiver was not known, so the whole family of the coupling read zero and the zero looked like a clean bill of health; the frontend takes the type of a parameter from the call sites that fill it now | **D72** |
| The three programs of the audit never reached the accessor, the overridden member, the unused import, the abstract class, the type alias and the collaborator that is read through a parameter | the measures of the facets were compared across the nine languages at zero, so they could drift without the build noticing; the fourth program of the audit holds them now | **D90** |
| The reader of the data of its own type is never marked in Rust | the resolver finishes a member when it reads the member that follows it, and the last member of the sources has no follower, so it was never marked | **D91** |
| The number of the global variables of the system is judged full in Java | Java has no global variable, so the measure has no object to count and stands at zero in every program of the audit; the audit compared it with the other languages at zero | **D92** |

**What the twelve have in common**: every one of them is a fact that the frontend of a
language could read and did not read, or a fact that the audit did not check. The export mark is a word that is already read for the
members of the type, the structure of Go is the keyword that is already read for the name of
the type, and the `use` declaration of Rust is a list that the parser already hands over. The
three of the second run are the same kind of thing: the call of super, the receiver of a call
and the owner of an attribute are all written down in the program. The three of the third run
are the same kind of thing once more: the type that a parameter holds is written down by the
caller that fills it, the body of the last member of a Rust program is known when the
resolver decides that the member is an accessor, and the number of the global variables of a
Java project is zero because Java has no global variable.

## 8. How the matrix is kept honest

The matrix of this document is not written by hand twice: the test of the module
`arch-analyzer-audit` holds it, and it compares the matrix of the documentation with the
matrix of the test, so that the two cannot drift apart.

| Check | What it holds |
|---|---|
| every measure of the registry has a verdict in every language | a measure that is added to the core later and that is not classified fails the build |
| the numbers of the verdicts are the ones this document writes down | 106/0/7, 109/0/4, 110/0/3, 113/0/0, 104/2/7, 113/0/0, 111/0/2, 97/0/16, 99/0/14 |
| the language that has no global variable holds none | Java holds no package level variable, the other eight hold at least one |
| the languages that have no class inheritance hold no edge of the hierarchy of the classes | Go and Rust hold none, the other seven hold at least one |
| the coupling of the JavaScript program that writes no type down is the coupling of the Java program | the facets program of the audit: the three measures of the coupling of a type are the same in JavaScript and in Java |
| the structure of Go is registered as a structure of the model | the kind of the type `Holder` of Go is `STRUCT` |
| the export mark of a type is read by every language that has one | `Holder` is exported in TypeScript, in Go and in Rust, and it is not exported in Java |
| the enumeration of Python is a class of the model | the kind of the type `Color` of Python is `CLASS` |
| the imports of Java and the `use` declarations of Rust are recorded | the Java sample records the import that nothing uses, and so does the Rust sample with its two `use` declarations |
| the measures that the programs of the audit never exercise are the ones it writes down | 7, 5, 4, 0, 7, 0, 2, 15 and 13 measures, and no measure that no language reaches |
| the documentation of the audit holds the matrix of the test | the 1017 cells of this document are compared with the 1017 cells of the test |

**What this audit does not say**: it says nothing about whether a number is *right*. The
truth of the numbers is the business of the other two audits of the module - the one that
compares the nine frontends with one another and the one that counts the truth of the
shapes program by hand - and of the truth of the rules. This document says what a number
can mean, and that is a different question.
