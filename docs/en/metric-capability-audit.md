> **English** | [../zh/metric-capability-audit.md](../zh/metric-capability-audit.md)

# Capability Audit - What Every Measure Can Say in Every Language

> **Question**: of the 105 measure ids of the core, is there one that cannot mean the same
> thing in one of the nine languages - either because the language has no such thing, or
> because the tool cannot see it?

> **Method**: the registry of the core was read and every one of its 109 calculators was
> read with it, so that the model fact each measure rests on is known. The nine frontends
> were then run over the program of the audit and over five little programs that hold one
> fact each, and the facts of their models were measured. Every one of the 105 ids was
> then given a verdict in each of the nine languages.

> **The result**: **945 cells** - 105 measures x 9 languages. **857 are full**, **38 are
> degraded**, **47 do not apply** and **3 are unreliable**. The measures that do not apply are facts of the
> languages and nothing is wrong with them. The measures that are degraded are gaps of the
> tool, and they are the answer to the question of this document.

## 1. What was audited

| | |
|---|---|
| Measures in the registry | **109 calculators, 105 distinct ids** |
| Languages | Java, Python, C/C++, TypeScript, JavaScript, ArkTS, Kotlin, Go, Rust |
| Cells | **945** (105 measures x 9 languages) |
| Full | **857** |
| Degraded | **38** |
| Not applicable | **47** |
| Unreliable | **3** |
| Programs | the cross program and the shapes program of the audit, and five little programs that hold one fact each |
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
that is degraded is a gap of the tool: Go writes an exported type with a capital letter and
the tool does not read the mark, so the measure of the export is zero on every type of Go -
and a zero that is the sign of a broken measure looks like a clean bill of health.

## 2. The summary, per language

| Language | Full | Degraded | Not applicable | Unreliable | What the degraded ones are |
|---|---|---|---|---|---|
| Java | 99 | 0 | 6 | 0 | - |
| Python | 98 | 0 | 4 | **3** | - |
| C/C++ | 102 | 0 | 3 | 0 | - |
| TypeScript | **105** | 0 | 0 | 0 | - |
| JavaScript | 65 | **34** | 6 | 0 | the family of the coupling, of the foreign data and of the packages of the project, because the type of a receiver cannot be inferred |
| ArkTS | **105** | 0 | 0 | 0 | - |
| Kotlin | 103 | 0 | 2 | 0 | - |
| Go | 89 | **2** | 14 | 0 | the structure and the export mark of a type |
| Rust | 91 | **2** | 12 | 0 | the export mark of a type and the imports that nothing uses |

**Python is the one language whose global data is measured wrongly**: the three measures of
the global data of Python read a text scan of the body of the member, and the scan takes an
attribute of the own type for a read of the global variable of the same name (D86).

**TypeScript and ArkTS are the two languages in which every one of the 105 measures means
what it says.** They have an interface, an enumeration, a structure (a type alias), an
export mark, a static member, a global variable, an import and a type for every parameter,
and the frontend of the TypeScript compiler reads all of them. The seven other languages
lose something, and what they lose is written down below.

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
| `IS_STRUCT` | not applicable | not applicable | full | full | not applicable | full | not applicable | degraded | full |
| `IS_EXPORTED` | not applicable | not applicable | not applicable | full | full | full | not applicable | degraded | degraded |
| `UNUSED_IMPORTS` | full | full | not applicable | full | full | full | full | not applicable | degraded |
| `GAGD` | not applicable | unreliable | full | full | full | full | full | full | full |
| `GLOBAL_ACCESSES` | not applicable | unreliable | full | full | full | full | full | full | full |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | not applicable | unreliable | full | full | full | full | full | full | full |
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

These 38 cells are the gaps of the tool. The language has the thing, and the tool does not
see all of it.

| Measures | Language | What the tool cannot see | The measurement |
|---|---|---|---|
| `CBO`, `FANOUT`, `FANIN`, `RFC`, `CALLERS`, `CLIENT_CLASSES`, `INDIRECT_DEPS`, `AFFECTED_CALLERS`, `UNUSED_MEMBERS`, `RECURSIVE`, `DELEGATIONS`, `SYS_CALLS`, `SYS_AVG_FANOUT` | JavaScript | the receiver of a call is not known, so the call is not resolved | the shapes program: the eight other languages resolve **5** calls, JavaScript resolves **3** |
| `ATFD`, `FDP`, `LAA`, `AFD`, `ATFD_MAX`, `FDP_MAX`, `LAA_MIN`, `ATFD_W`, `ATTR`, `ACCESSED_TYPES`, `CPFD`, `SHARED_ATTRIBUTES` | JavaScript | the provider of the data is not known, so the data is not attributed to a type | the coupling of the type `App` of the shapes program is **0** in JavaScript and **2** in the other eight |
| `IF`, `CE`, `CA`, `MAX_DEP_IF`, `MIF`, `D`, `SYS_TYPE_DEPS`, `SYS_PACKAGE_DEPS` | JavaScript | the edges of the packages are drawn from the calls and from the references, and both are missing | the package of the core has **0** outgoing edge in JavaScript and **1** in the other eight |
| `CLUMP_PARAMS` | JavaScript | a parameter carries no type without an annotation, so the groups of parameters that travel together cannot be seen | the types of the parameters are read in the eight other languages and are not read in JavaScript |
| `IS_STRUCT` | Go | the structure is registered as a class of the model | the kind of the type `Holder` of Go is `CLASS` and not `STRUCT` |
| `IS_EXPORTED` | Go, Rust | the export mark of a type is not read: Go writes it with a capital letter and Rust writes it with `pub` | the type `Holder` is exported in Go and in Rust, and the mark of the model is **false** in both |
| `UNUSED_IMPORTS` | Rust | the `use` declarations are not recorded | a sample with two `use` declarations that nothing uses records **none** of them, while the same sample in Java records the import that nothing uses |

The JavaScript row is the one that is already on record (**D72**): a JavaScript project
whose types are not written down is measured with a coupling that says nothing. The other
three are new, and they are written down in the gap list as **D81**, **D82** and **D83**.

**What the three new ones have in common**: they are measures that no rule of the
language uses today, so nothing breaks while they are wrong - `IS_STRUCT` is read by no
rule at all, `IS_EXPORTED` is read by the rule of JavaScript alone, and the rule of the
unnecessary coupling is not in the rule set of Rust. A measure that is dead is a measure
that nobody notices is dead, and that is exactly why the audit has to be written down.

### 5.1 The three measures that are unreliable

| Measure | Language | What the frontend gets wrong | The measurement |
|---|---|---|---|
| `GAGD`, `GLOBAL_ACCESSES`, `CROSS_PACKAGE_GLOBAL_ACCESSES` | Python | the global accesses are found by a text scan of the body of the member: an attribute of the own type is taken for a read of the global variable of the same name, and the read that a `global` declaration writes down is missed | a file of nine lines that holds a module level `total = 0` and a class `Helper` with an attribute `total` holds **both** `ACCESS Helper.add -> Helper.total` and `GLOBAL_ACCESS Helper.add -> total` - the second one is wrong. The member of the shapes program that declares `global total` and writes it is not recorded as a global access at all. |

**This is the one defect that the audit found in a frontend that was considered complete.** The
scan is the same one that the frontend of Go had until D40 replaced it with a walk of the parse
tree; the one of Python is still there. It is written down as **D86**.

## 6. The blind spots of the audit itself

The audit compares the 105 measures across the nine languages on two programs. Such a
comparison is only as good as the programs: **a measure that never leaves zero is compared
at zero**, and a change in it would not turn the build red.

| Language | Measures that the two programs never reach | Of them: the language has no use for the measure |
|---|---|---|
| Java | 20 | 6 |
| Python | 23 | 4 |
| C/C++ | 18 | 3 |
| TypeScript | 17 | 0 |
| JavaScript | 32 | 6 |
| ArkTS | 16 | 0 |
| Kotlin | 16 | 2 |
| Go | 25 | 13 |
| Rust | 33 | 11 |

**Twelve of the measures are never reached by any language of the audit**:

| Measure | What it needs |
|---|---|
| `CHAIN_LENGTH` | a call made on the result of another call |
| `CLUMP_PARAMS` | three members that take the same group of parameter types |
| `CPFD` | a type that takes its data from a type of another package |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | a type that reads a global variable of another package |
| `DUP_LINES` | two types that write the same lines |
| `DUP_LINES_SIBLING` | two types that share a supertype and write the same lines |
| `DUP_RATIO` | the same, as a share of the type |
| `INHERITED_USED` | a member that reads a field of an ancestor |
| `NSTATIC` | a static member |
| `SHARED_ATTRIBUTES` | an attribute that three types read |
| `SYS_DUPLICATION` | the same, as a share of the system |
| `SYS_FREE_FUNCTIONS` | a function at the scope of the module |
| `UNUSED_IMPORTS` | an import that nothing uses |

**These twelve are not broken measures.** The facts they need are in the models of the nine
languages: the line signatures of the members (10 of 10 in Java, 12 of 12 in C/C++, 10 of 10
in Rust), the types of the parameters (two members of ten carry them in every language),
the globals of the packages (one in each of the eight languages that has them) and the
chain of calls (the extractor of the chain is in the frontend of every one of the nine, and
it was read one by one for this audit). What the twelve are is **measures that the audit
does not check**, and a measure that the audit does not check is a measure that may drift.
It is written down as **D85**.

## 7. What is missing

| | Gap | Where it is written down |
|---|---|---|
| 1 | **The export mark of a type is read by the TypeScript family alone.** Go writes an exported type with a capital letter and Rust writes it with `pub`; neither frontend reads the mark of a type, so `IS_EXPORTED` is zero on every type of the two languages, while the members of the two languages do carry their visibility. | **D81** |
| 2 | **The structure of Go is registered as a class.** C/C++, TypeScript, ArkTS and Rust tell a structure from a class; the frontend of Go does not, so `IS_STRUCT` never fires in Go although Go has the keyword. | **D82** |
| 3 | **The `use` declarations of Rust are not recorded.** Rust has the import of a module, the compiler warns about the ones that are not used, and the frontend of Rust records none of them - so `UNUSED_IMPORTS` is zero on every type of Rust and the rule of the unnecessary coupling cannot exist there. | **D83** |
| 4 | **Twelve measures are compared across the nine languages only at the value zero.** They are not broken, but the audit does not check them, so they may drift without the build noticing. | **D85** |
| 5 | **Rust has no sample of the cross program.** The family of the coupling of Rust - the foreign data, the parameter types, the return types - is therefore compared with no other language; the shapes program does not hold a foreign data access at all. | **D85** |
| 6 | **The coupling of a JavaScript project whose types are not written down says nothing.** The whole family of the coupling reads zero, and the zero looks like a clean bill of health. | **D72** (on record) |
| 7 | **The global data of Python is measured wrongly.** The three measures of the global data read a text scan of the body of the member, and the scan takes an attribute of the own type for a read of the global variable of the same name. | **D86** |

**The order of the work.** The three first are cheap and they are defects of a frontend:
the export mark is a word that is already read for the members of the type, the structure of
Go is the keyword that is already read for the name of the type, and the `use` declaration
of Rust is a list that the parser already hands over. The fourth is the one that keeps the
audit honest in the long run: a third program that holds the twelve features would close
it. The fifth is a sample of one program in one language. The seventh is the defect that the
audit found: the global data of Python is read from the text of the body, and the fix is the
walk of the parse tree that the frontend of Go has had since D40.

## 8. How the matrix is kept honest

The matrix of this document is not written by hand twice: the test of the module
`arch-analyzer-audit` holds it, and it compares the matrix of the documentation with the
matrix of the test, so that the two cannot drift apart.

| Check | What it holds |
|---|---|
| every measure of the registry has a verdict in every language | a measure that is added to the core later and that is not classified fails the build |
| the numbers of the verdicts are the ones this document writes down | 99/0/6, 101/0/4, 102/0/3, 105/0/0, 65/34/6, 105/0/0, 103/0/2, 89/2/14, 91/2/12 |
| the language that has no global variable holds none | Java holds no package level variable, the other eight hold at least one |
| the languages that have no class inheritance hold no edge of the hierarchy of the classes | Go and Rust hold none, the other seven hold at least one |
| the language that cannot resolve the receiver resolves fewer calls | JavaScript resolves 3 calls of the shapes program, the seven other languages resolve 5 |
| the structure of Go is registered as a class of the model | the kind of the type `Holder` of Go is `CLASS` |
| the export mark of a type is read by the TypeScript family alone | `Holder` is exported in TypeScript and in none of Java, Go and Rust |
| the enumeration of Python is a class of the model | the kind of the type `Color` of Python is `CLASS` |
| the imports of Java are recorded and the `use` declarations of Rust are not | the Java sample records the import that nothing uses, the Rust sample records neither of its two `use` declarations |
| the measures that the programs of the audit never exercise are the ones it writes down | 20, 23, 18, 17, 32, 16, 16, 25 and 33 measures, and the twelve that no language reaches |
| the documentation of the audit holds the matrix of the test | the 945 cells of this document are compared with the 945 cells of the test |

**What this audit does not say**: it says nothing about whether a number is *right*. The
truth of the numbers is the business of the other two audits of the module - the one that
compares the nine frontends with one another and the one that counts the truth of the
shapes program by hand - and of the truth of the rules. This document says what a number
can mean, and that is a different question.
