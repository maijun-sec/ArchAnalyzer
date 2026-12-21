> **English** | [../zh/metric-provenance.md](../zh/metric-provenance.md)

The Provenance Ledger of the Measures and the Bad Smells

> **One rule of iron: this tool invents neither a measure nor a bad smell.**
> Every measure and every bad smell must point at a source that a reader can look up:
> the help documentation of a tool, a paper, or a catalogue of smells. A thing that
> points nowhere is not a measure, it is something this tool made up: it is either
> withdrawn, or it is declared as defined by this tool, and then it may only support
> criteria that have a source of their own.

This ledger is the account of that rule. It lists the source of every one of the 113
measure ids and of the 36 bad smell rules, and it sorts the sources into three grades,
so that it is visible at a glance which measures were learned, which were derived and
which were written here.

## 1. The three grades of a source

| Grade | What it means | How it may be used |
|---|---|---|
| **Literature** | it comes from the help documentation of a tool, from a paper or from a catalogue of smells, and the name and the definition match | it may serve as a measure of a criterion |
| **Derived** | it is an extreme, an average, a share or a ratio computed from a measure of the literature, and it is no new concept of its own | it may serve as a measure of a criterion, and it has to say what it is derived from |
| **Defined by this tool** | this tool invented it so that a criterion could be carried out | **it may only support criteria that have a source of their own**; it may never be a criterion on its own |

The source of a bad smell and the source of its numbers are two things and they are
recorded apart: the source of the smell says that the flaw is real, and the source of
the numbers says how much of it there has to be before it is reported. The academic
baselines (FEW=5, VERY_HIGH=47, TIGHT_COHESION=1/3, DEPTH_HIERARCHY_MAX=6,
CYCLOMATIC_HIGH=10, LOC_BLOB_CLASS=1000) and the thresholds that a tool calibrates
for itself are told apart in the rule files.

### 1.1 The thresholds live in a baseline file

The numbers of the academic baseline now live in one file instead of being scattered
over ten rule files:

    arch-analyzer-core/src/main/resources/baselines/academic-baseline.yml

A rule no longer writes the number down; it refers to it by name:

    condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"

The reference is resolved while the rule file is read, so the engine only ever sees
numbers. A reference to a constant that nobody defined is an error, not a zero.

| Constant | Value | Source |
|---|---|---|
| `FEW` | 5 | Lanza & Marinescu 2006 |
| `VERY_HIGH` | 47 | Lanza & Marinescu 2006 |
| `TIGHT_COHESION` | 0.333 | Lanza & Marinescu 2006 (one third, written as 0.333 so that the rule set keeps its behaviour) |
| `DEPTH_HIERARCHY_MAX` | 6 | the limit of an inheritance depth a human can hold |
| `LOC_BLOB_CLASS` | 1000 | Blob Class of the inFusion help documentation v1.8.0 |
| `CYCLOMATIC_HIGH` | 10 | the high band of the cyclomatic complexity of Lanza & Marinescu 2006 |
| `WOC_GOD_CLASS` | 65 | God Class of the inFusion help documentation v1.8.0 |
| `CPFD_MANY` | 3 | the God Class criterion of the inFusion help documentation v1.8.0 says "CPFD many" and gives no number; **this number is defined by this tool** |
| `ATFD_FEATURE_ENVY` | 5 | the same number as `FEW`, named after the criterion that uses it |
| `LAA_FEATURE_ENVY` | 0.333 | the same number as `TIGHT_COHESION`, named after the criterion that uses it |

The mechanism analysis names `ND_RANGE` and `HIT_RANGE` as well. No rule of this tool
uses them - they belong to the normal distance and the hit rate criteria - so they are
not in the file: a number nobody can read is not written down.

There is a second layer, the **project-adaptive baseline** (`--baseline adaptive`). It
replaces three thresholds with the quantiles of the project under analysis: VERY_HIGH
from the 90th percentile of WMC, FEW from the 90th percentile of the class-level ATFD,
and TIGHT_COHESION from the 10th percentile of TCC; when there are too few values it
falls back to the academic baseline. The analysis gives the rule ("not enough samples,
fall back") but not the number of samples, so this tool takes 30 and writes it in the
`minSamples` key of the baseline file - that one is this tool's own choice. Every other
threshold keeps its academic value, because those are structural judgements and do not
depend on how the project happens to be shaped.

The third layer is the **historical baseline**, the one a team accumulates itself.
`--save-snapshot <file>` writes the snapshot of a run (the findings, the thresholds that
produced them, the quality deficit and the size of the project), `--snapshot <file>` compares
a run with an earlier one, and `--only-new` reports only the findings the snapshot does not
know. The thresholds travel with the snapshot, so a comparison between two runs that were
judged against different thresholds says so instead of pretending that the difference is a
change of the code. This is the layer the mechanism analysis asks for in section 12.10
("archive the distribution of the measures on every commit, so that a trend appears"): the
tool stores and compares, the trend is the team's.

### 1.2 The figures of the audit are not criteria

The `audit` command gives three groups of figures: the resolution of every kind of reference,
the list of the references that were not found, and the applicability of every measure together
with the kinds of reference it rests on. **None of them is a measure**: none of them takes part in
a criterion and none of them produces a defect. They answer "can the numbers of this report be
taken", not "is there something wrong with the code".

In the three grades above, they are:

| Figure | Grade | What it is |
|---|---|---|
| the resolution of one kind of reference | **defined by this tool** | it is the ratio "the references that were found / the references that were looked for", not a measure of the literature; it only says whether the model is complete |
| the list of the unresolved references | **a fact** | every line is a reference the frontend really did not find, not a computed number |
| the applicability of a measure (coverage / zeros / min, median, max) | **a fact** | all of them are numbers the model already holds: how many could be computed, how many were zero, the range of the values |
| the kinds of reference a measure rests on | **measured** | a measure whose value changes when a kind of reference is taken out of the model is a measure that reads that kind |

They do not go into a rule file, so they need no threshold either: the verdict of the audit has
three states - "every kind was found" / "these kinds were not" / "nothing was looked for" - and
none of them carries an invented percentage.

## 2. The measures: the source of every id

| id | Group | Source | Grade |
|---|---|---|---|


| `NOM` | Size | Lanza & Marinescu 2006 | literature |
| `NOA` | Size | Lanza & Marinescu 2006 | literature |
| `NOPUBM` | Size | the public method count of the inFusion help documentation v1.8.0 (the defect prediction literature calls it NPM) | literature |
| `NOM_ACC` | Size | Lanza & Marinescu 2006 | literature |
| `NOM_NONACC` | Size | Lanza & Marinescu 2006 | literature |
| `WMC` | Size | Chidamber & Kemerer 1994 | literature |
| `WMC_SUB` | Size | Lanza & Marinescu 2006 (the WMC_sub of the God Class criterion) | literature |
| `CYCLO` | Size | McCabe 1976 | literature |
| `WOC` | Size | Lanza & Marinescu 2006 (the WOC of God Class, WMC + DIT) | literature |
| `LOC` | Size | the Overview Pyramid of inFusion (proposed by Lanza & Marinescu 2006) | literature |
| `NOC` | Size | Henry & Kafura 1981 (the number of classes of a package) | literature |
| `NOC_TREE` | Size | Henry & Kafura 1981 (the number of classes of a package) | literature |
| `TCC` | Cohesion | Lanza & Marinescu 2006 | literature |
| `LCC` | Cohesion | Lanza & Marinescu 2006 | literature |
| `CM_PAIRS` | Cohesion | Lanza & Marinescu 2006 (the CM family) | literature |
| `CM` | Cohesion | Lanza & Marinescu 2006 (CM) | literature |
| `NCM` | Cohesion | Lanza & Marinescu 2006 (NCM) | literature |
| `LCOM` | Cohesion | Lanza & Marinescu 2006 (the LCOM of the 1 - LCC flavour) | derived |
| `LCOM_H` | Cohesion | Hitz & Montazeri 1996 | literature |
| `ATFD` | Coupling | Lanza & Marinescu 2006 | literature |
| `FDP` | Coupling | Lanza & Marinescu 2006 | literature |
| `LAA` | Coupling | Lanza & Marinescu 2006 | literature |
| `CBO` | Coupling | Chidamber & Kemerer 1994 | literature |
| `FANOUT` | Coupling | Chidamber & Kemerer 1994 | literature |
| `FANIN` | Coupling | Chidamber & Kemerer 1994 | literature |
| `CALLERS` | Coupling | defined by this tool | defined by this tool |
| `EXTERNAL_CALLS` | Coupling | the number of the external methods a method calls (the definition is in the Metric Definitions, section 3); the wording of the criterion is the Intensive Coupling of the inFusion help documentation v1.8.0 | defined by this tool |
| `EXTERNAL_TYPES` | Coupling | the number of the types the external calls concentrate in (the definition is in the Metric Definitions, section 3); the wording of the criterion is the Intensive Coupling of the inFusion help documentation v1.8.0 | defined by this tool |
| `UNUSED_IMPORTS` | Coupling | the fact behind Unnecessary Coupling of the inFusion help documentation v1.8.0 (the counting is defined in the Metric Definitions, section 0.7) | literature |
| `GAGD` | Coupling | the inFusion help documentation v1.8.0, GAGD (Global Access of Global Data): the number of the distinct global variables a type accesses (the definition is in the Metric Definitions, section 0.8) | literature |
| `GLOBAL_ACCESSES` | Coupling | the number of the distinct global variables a member accesses (the definition is in the Metric Definitions, section 0.8) | defined by this tool |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | Coupling | the number of the global variables of another package a type accesses (the definition is in the Metric Definitions, section 0.8); the fact behind the criterion `GLOBAL_DATA_ACCESS` | defined by this tool |
| `AFD` | Coupling | Lanza & Marinescu 2006 (the God Class criterion) | literature |
| `ATFD_MAX` | Coupling | Lanza & Marinescu 2006 | literature |
| `FDP_MAX` | Coupling | Lanza & Marinescu 2006 | literature |
| `LAA_MIN` | Coupling | Lanza & Marinescu 2006 | literature |
| `IF` | Coupling | Martin 1994 | literature |
| `CE` | Coupling | Martin 1994 | literature |
| `CA` | Coupling | Martin 1994 | literature |
| `MAX_DEP_IF` | Coupling | derived from IF | derived |
| `A` | Coupling | Martin 1994 | literature |
| `DIT` | Inheritance | Chidamber & Kemerer 1994 (the depth flavour) | literature |
| `ANCESTORS` | Inheritance | defined by this tool | defined by this tool |
| `DESCENDANT_RATIO` | Inheritance | defined by this tool | defined by this tool |
| `NDD` | Inheritance | Chidamber & Kemerer 1994 | literature |
| `HIT` | Inheritance | Chidamber & Kemerer 1994 | literature |
| `AVG_NDD` | Inheritance | the Overview Pyramid of inFusion (the average inheritance width) | literature |
| `AVG_HIT` | Inheritance | the Overview Pyramid of inFusion (the average inheritance height) | literature |
| `NPARAM` | Method shape | Lanza & Marinescu 2006 | literature |
| `NLOC` | Method shape | derived from LOC (the blank lines and the comments removed) | derived |
| `MAX_LOC` | Method shape | derived from LOC | derived |
| `AVG_LOC` | Method shape | derived from LOC | derived |
| `MAX_CYCLO` | Method shape | derived from CYCLO (McCabe 1976) | derived |
| `AVG_CYCLO` | Method shape | derived from CYCLO (McCabe 1976) | derived |
| `MAX_NESTING` | Method shape | Lanza & Marinescu 2006 | literature |
| `NSTATIC` | Method shape | defined by this tool | defined by this tool |
| `NSTATIC_FIELDS` | Method shape | defined by this tool | defined by this tool |
| `RFC` | Relations | Chidamber & Kemerer 1994 | literature |
| `NOO` | Relations | Chidamber & Kemerer 1994 | literature |
| `NOO_SUPERCLASS` | Relations | Chidamber & Kemerer 1994 | defined by this tool (it counts the overrides of a **superclass** only, an implemented interface does not count) |
| `NIF` | Relations | the number of the implemented interfaces of the criterion of the schizophrenic class of the inFusion help documentation v1.8.0 | literature (the measure itself; the reading that counts an abstract class as a contract is defined by this tool) |
| `NOI` | Relations | Chidamber & Kemerer 1994 | literature |
| `NNEW` | Relations | Lanza & Marinescu 2006 | literature |
| `INHERITED_USED` | Relations | the criterion of Refused Bequest | literature |
| `INHERITED_OPS_USED` | Relations | the criterion of Refused Bequest | literature |
| `ATTR` | Relations | defined by this tool | defined by this tool |
| `ACCESSED_TYPES` | Relations | defined by this tool | defined by this tool |
| `CPFD` | Relations | the God Class criterion of the inFusion help documentation v1.8.0 (CPFD: the capsules that provide the foreign data); **the reading of "unrelated" and the threshold 3 are defined by this tool** | literature (the measure itself; the definition and the number are defined by this tool) |
| `DELEGATIONS` | Relations | Fowler 1999 (Middle Man) | literature |
| `DUP_LINES` | Relations | Lanza & Marinescu 2006 (Duplicated Code) | literature |
| `DUP_LINES_LOCAL` | Relations | defined by this tool | defined by this tool |
| `DUP_LINES_SIBLING` | Relations | the fact the sibling duplication of the inFusion help documentation v1.8.0 (Significant Sibling Duplication) is written over; **the counting and the reading of "sibling" are defined by this tool** | literature (the flaw itself; the definition is defined by this tool) |
| `DUP_RATIO` | Relations | defined by this tool | defined by this tool |
| `CHAIN_LENGTH` | Relations | Lanza & Marinescu 2006 (NSD) | literature |
| `INHERITED_FIELDS` | Relations | the criterion of Refused Bequest | literature |
| `INHERITED_MEMBERS` | Relations | the Refused Parent Bequest criterion of the inFusion help documentation v1.8.0 (the inherited members the share is taken of); **the reading of "the inherited members" is defined by this tool** | literature (the measure itself; the reading is defined by this tool) |
| `INHERITED_REFUSED` | Relations | the Refused Parent Bequest criterion of the inFusion help documentation v1.8.0 (the members that are neither used nor overridden); **the reading of "used" is defined by this tool** | literature (the measure itself; the reading is defined by this tool) |
| `ATFD_W` | Cross-procedural | defined by this tool (the weighted form); the measure itself from Hitz & Montazeri 1998; **the weights (direct 2 / accessor 1) are a convention of this tool and have no source that can be checked** (checked this round: neither Crossref nor Springer Link holds the attribution used before, Berg & Zazworka 2012) | defined by this tool (the weighted form) |
| `CLIENT_CLASSES` | Cross-procedural | Lanza & Marinescu 2006 (Divergent Change) | literature |
| `INDIRECT_DEPS` | Cross-procedural | defined by this tool | defined by this tool |
| `UNUSED_MEMBERS` | Cross-procedural | Fowler 1999 (Speculative Generality) | literature |
| `RECURSIVE` | Cross-procedural | defined by this tool | defined by this tool |
| `AFFECTED_CALLERS` | Cross-procedural | defined by this tool | defined by this tool |
| `SHARED_ATTRIBUTES` | Cross-procedural | Fowler 1999 (Shotgun Surgery) | literature |
| `D` | Package shape | the distance from the main sequence of Martin, Agile Software Development (2002) | literature |
| `MIF` | Package shape | defined by this tool (**there is no source that can be checked; settled**; with the factor of Martin 1994, `I = Ce/(Ce+CA)`, the measure of this tool is `1/(1+types/(CE+CA))`) | defined by this tool |
| `PACKAGE_LOC` | Package shape | defined by this tool | defined by this tool |
| `PACKAGE_CYCLO` | Package shape | defined by this tool | defined by this tool |
| `DUP_LINES_PACKAGE` | Package shape | defined by this tool | defined by this tool |
| `CLUMP_PARAMS` | Package shape | Lanza & Marinescu 2006 (Data Clumps) | literature |
| `SYS_TYPES` | System | derived from the class and package counts of the Overview Pyramid | derived |
| `SYS_PACKAGES` | System | derived from the package count of the Overview Pyramid | derived |
| `SYS_METHODS` | System | derived from the method count of the Overview Pyramid | derived |
| `SYS_FREE_FUNCTIONS` | System | derived from the method count of the Overview Pyramid (the free functions on their own) | derived |
| `SYS_GLOBALS` | System | derived from the method count of the Overview Pyramid (the global variables on their own) | derived |
| `SYS_LOC` | System | derived from the line count of the Overview Pyramid | derived |
| `SYS_NLOC` | System | derived from NLOC | derived |
| `SYS_COMPLEXITY` | System | derived from the total complexity of the Overview Pyramid | derived |
| `SYS_AVG_COMPLEXITY` | System | derived from the average complexity of the Overview Pyramid | derived |
| `SYS_ABSTRACTNESS` | System | derived from the share of the abstract types of the Overview Pyramid | derived |
| `SYS_AVG_FANOUT` | System | derived from the fan out of the Overview Pyramid | derived |
| `SYS_CALLS` | System | derived from the call count of the Overview Pyramid | derived |
| `SYS_DUPLICATION` | System | Lanza & Marinescu 2006 | literature |
| `SYS_TYPE_DEPS` | System | derived from the relations of the model | derived |
| `SYS_PACKAGE_DEPS` | System | derived from the relations of the model | derived |
| `IS_INTERFACE` | Type markers | a marker of the kind of a type (a structural predicate, not a measure) | derived |
| `IS_ABSTRACT` | Type markers | a marker of the kind of a type (a structural predicate, not a measure) | derived |
| `IS_ENUM` | Type markers | a marker of the kind of a type (a structural predicate, not a measure) | derived |
| `IS_STRUCT` | Type markers | a marker of the kind of a type (a structural predicate, not a measure) | derived |
| `IS_EXPORTED` | Type markers | whether the type is exposed to the other modules (1 or 0; the frontend reads the `export` modifier, see the Metric Definitions section 0.6) | defined by this tool |
| `NPA` | Visibility | the NPA of the defect prediction literature (the number of public attributes; the Lanza & Marinescu 2006 catalogue calls it NOPA) | literature |

### 2.1 The nineteen measures this tool defines: one by one

The measures of the table above that are declared as defined by this tool come in two
kinds: the ones that are only **intermediate quantities for a criterion that has a source**
(`GLOBAL_ACCESSES`, `CROSS_PACKAGE_GLOBAL_ACCESSES`, `NOO_SUPERCLASS`, `IS_EXPORTED`), which
by definition cannot be a criterion on their own, and the ones that **can be assessed on their
own**, nineteen of them. The question of gap-list C1 is about the latter: whether each of them
can be replaced by a measure that has a name in the literature. **They were assessed one by one
this round, and the answer is that almost none of them has a traceable counterpart**: only two
or three have a nearest neighbour, and the neighbour does not count the same thing. The table
below reads the **implementation** (from the code), not an impression.

| Measure | What the implementation counts | Nearest named measure | The difference | Verdict |
|---|---|---|---|---|
| `CALLERS` | the number of distinct **methods** that call this method | the type level fan in `FANIN` (Chidamber & Kemerer 1994) counts **types** | a different granularity: the fan in is per type, this one is per method | no named measure; it is the fan in on the level of the method |
| `EXTERNAL_CALLS` | the number of the **external methods** a method calls: the callee is declared by a type of the project and is not a member of the type of the method itself | none (the coupling family of the literature counts the data a method reads, not the calls it makes) | the literature has no measure of the calls a method makes | no named measure; it is the measure behind the Intensive Coupling of the inFusion help documentation v1.8.0 |
| `EXTERNAL_TYPES` | the number of the types the external calls concentrate in | none (the fan out of the literature counts the types a **type** depends on, not the types a method calls) | the literature has no measure of the concentration of the calls | no named measure; it is the second half of the criterion of the inFusion help documentation v1.8.0 |
| `ANCESTORS` | the **number of the ancestors** of a type, on every path (only the **hierarchy edges** count - implementing an interface is not an inheritance, see section 4 of the Metric Definitions) | `DIT` (Chidamber & Kemerer 1994) counts the **depth** | the depth and the count are not the same number | no named measure that could be traced |
| `DESCENDANT_RATIO` | the share of the **transitive descendants** of the types of a package in the number of the types of the package | `DIT`/`NDD`/`HIT` of the inheritance family | those are per type, this one is per package | no named measure; it is the shape of the hierarchy at the level of the package |
| `NSTATIC` | the number of **static members** of a type (methods and fields) | `DSM` (Chidamber & Kemerer 1994, the number of static methods) | DSM counts the static methods only, this one counts the static fields as well | `NSTATIC` = DSM + the number of the static fields |
| `NSTATIC_FIELDS` | the number of **static fields** of a type | none (DSM is about the methods) | — | no named measure; it is the state a type shares with everybody |
| `ATTR` | the number of **distinct attributes the members of a type access** (own and foreign) | `NOA` (Chidamber & Kemerer 1994) counts the **declared** attributes | "how many are declared" and "how many are touched" are not the same | no named measure; it is the data surface of a type |
| `ACCESSED_TYPES` | the number of types the **data of the members** comes from, itself removed | `FDP` (Lanza & Marinescu 2006) counts the providers of the foreign data of a **method** | FDP is per method and foreign data only, this one is per type and includes the own data | no named measure; it is the union of the FDPs of the members |
| `DUP_LINES_LOCAL` | the number of lines copied **inside** the type | Fowler 1999 "Duplicated Code" is a smell, not a measure | — | no named measure |
| `DUP_RATIO` | the duplicated lines / the NLOC of the members | none | — | no named measure |
| `INDIRECT_DEPS` | the size of the **transitive closure** of the dependencies | the transitive closure of the dependency graph | no member of the family gave that number a name | no named measure |
| `RECURSIVE` | whether a member **calls itself** | none (the `CYCLIC_DEPENDENCIES` of the architecture layer is a cycle of packages) | — | no named measure |
| `AFFECTED_CALLERS` | the number of members of the system that call a member of this type | none that could be traced | the granularity is the mirror of `CALLERS` | no named measure; it is `CALLERS` on the level of the type |
| `MIF` | (CE + CA) / (the number of the types + CE + CA) | the instability `I` of Martin 1994 | this measure is `1/(1+types/(CE+CA))`, see C2 | defined by this tool (no source that can be checked; settled) |
| `ATFD_W` | the weighted ATFD: a direct field read counts 2, a read through an accessor counts 1 | `ATFD` (Lanza & Marinescu 2006) counts the foreign attributes | the weighted form has no named measure and **the weights (2 / 1) have no source that can be checked**, see C3 | no named measure; it is the weighted variant of `ATFD`, the weights are declared as defined by this tool |
| `PACKAGE_LOC` | the sum of the lines of the members of a package (the free functions included) | none (the literature has the LOC of a type) | another level | the **sum of measures that have a name** (the sum of the LOC) |
| `PACKAGE_CYCLO` | the sum of the complexity of the members of a package | none (the literature has the complexity of a type) | another level | the **sum of measures that have a name** (the sum of the complexity) |
| `DUP_LINES_PACKAGE` | the number of the code lines of a package that are copied in **another** package | none (the duplication family of the literature counts the code that two types share, at the level of the type) | the literature has no measure of the duplication at the level of the package | no named measure; it is the measure behind the Significant External Duplication of the inFusion help documentation v1.8.0 |

**The verdict**: fifteen of the nineteen have no traceable counterpart in the literature (of them
`ATFD_W` is the weighted variant of `ATFD` and its weights have no source that can be checked),
two are the sum of a measure that has a name on another level (`PACKAGE_LOC`, `PACKAGE_CYCLO`), one
differs from a measure of the literature by one field (`NSTATIC` = DSM + the static fields),
and one has no source that can be checked (`MIF`). They therefore **stay declared as defined by this
tool**, and they are still only allowed to support **criteria that have a source of their
own** - that rule is written into the rule files and into the Metric Definitions of this
repository.


## 3. The bad smells: the source of every rule and of its numbers

> The criteria of the table below were **checked one by one against the rule files**: the 37 rules of
> section 2 of the code smell design report, the 36 rules of section 9 of the Metric Definitions and
> the cross-language criteria of section 4.1 of the code smell design report (41 rows, **135 "rule x
> language" pairs**) are **the same** as the rule files of the nine rule sets - the criteria of 130 of
> the pairs are word for word the ones of the rule files, and the other five are the "does not apply to
> this language" rows that the document writes down (Go and Rust have no implementation inheritance;
> Go and C/C++ have no unused import; Java has no global variable).

| Rule | Name | Source | Source of the numbers |
|---|---|---|---|
| `GOD_CLASS` | God Class | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) (the God Class criterion); God Class of the inFusion help documentation v1.8.0 | academic baseline: VERY_HIGH=47, FEW=5, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006) |
| `GOD_CLASS_INFUSION` | God Class, inFusion form | the God Class of the inFusion help documentation v1.8.0 (CPFD many and WOC > 65 and TCC < 1/3); the mechanism analysis states that both forms exist and that both are calibrated | tool documentation: WOC_GOD_CLASS=65 and TIGHT_COHESION=0.333 (both from the inFusion help documentation), CPFD_MANY=3 (the documentation only says "many", **the number is defined by this tool**) |
| `BLOB_CLASS` | Blob Class | Blob Class of the inFusion help documentation v1.8.0 (a large body, a high complexity, a deep nesting) | academic baseline: LOC_BLOB_CLASS=1000; the complexity threshold is calibrated by this tool |
| `DATA_CLASS` | Data Class | Data Class of the inFusion help documentation v1.8.0 (a light class with many getters and setters or public attributes, a low complexity and many references) | the getter threshold follows the 3 of PMD DataClass; the rest is calibrated per language by this tool |
| `SCHIZOPHRENIC_CLASS` | Schizophrenic Class | Schizophrenic Class of the inFusion help documentation v1.8.0 (a low cohesion, many interfaces and many different clients) | calibrated by this tool (inFusion gives no number): the cohesion under 0.2, more than one contract and more than two client types; JavaScript reads the criterion without the contracts, for the language has no interface and no abstract class |
| `DISTORTED_HIERARCHY` | Distorted Hierarchy | Distorted Hierarchy of the inFusion help documentation v1.8.0 (a hierarchy that is too narrow or too deep) | academic baseline: DEPTH_HIERARCHY_MAX=6 (the research says that a human mind remembers no more than six levels) |
| `UNDERUTILIZED_INTERFACE` | Underutilized Interface | Underutilized Interface of the inFusion help documentation v1.8.0 (exposed, but hardly used by the other modules) | calibrated by this tool (inFusion gives no number); the criterion of JavaScript falls on the **exported types** (`is_exported == 1 and fanin == 0 and nom >= 1`), C/C++ and Python use `is_abstract == 1`, the other five use `is_interface == 1` |
| `EXCESSIVE_COUPLING` | Excessive Coupling | Intensive Coupling of the inFusion help documentation v1.8.0 (many calls to foreign methods, and those methods sit in few classes) | calibrated by this tool (inFusion gives no number) |
| `DATA_CLUMPS` | Data Clumps | Data Clumps of Lanza & Marinescu 2006; Data Clumps of Fowler, Refactoring | academic baseline: an item set of 2 to 4 with a support of 3 or more; this tool counts how many members carry the same group of parameters |
| `REFUSED_BEQUEST` | Refused Bequest | Refused Parent Bequest of the inFusion help documentation v1.8.0; Refused Bequest of Fowler, Refactoring | calibrated by this tool (inFusion gives no number) |
| `TRADITION_BREAKER` | Tradition Breaker | Tradition Breaker of the inFusion help documentation v1.8.0; Fowler, Refactoring | calibrated by this tool (inFusion gives no number) |
| `MIDDLE_MAN` | Middle Man | Middle Man of Fowler, Refactoring (a class that delegates nearly every method to another one) | calibrated by this tool (Fowler gives no number) |
| `UTILITY_CLASS` | Utility Class | the class level form of the Utility Function of Fowler, Refactoring; the rule UseUtilityClass of PMD | calibrated by this tool (neither Fowler nor PMD gives a number) |
| `DUPLICATED_CODE` | Duplicated Code | Duplicated Code of Lanza & Marinescu 2006; the three kinds of duplication of the inFusion help documentation v1.8.0; Duplicated Code of Fowler, Refactoring | calibrated by this tool: a duplicated block is a normalised run of 5 lines |
| `SIGNIFICANT_SIBLING_DUPLICATION` | Significant Sibling Duplication | the sibling duplication (Significant Sibling Duplication), one of the three kinds of duplication of the inFusion help documentation v1.8.0; Duplicated Code of Lanza & Marinescu 2006 (the duplication across types) | calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised run of 5 lines, the threshold is 10 lines); the reading of "sibling" (two types that share a direct supertype) is defined by this tool |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | Significant Internal Duplication | the internal duplication (Significant Internal Duplication) of the inFusion help documentation v1.8.0 (the code that is written twice inside one type); Duplicated Code of Lanza & Marinescu 2006 | calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised run of 5 lines, the threshold is 10 lines) |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | Significant External Duplication | the external duplication (Significant External Duplication), one of the three kinds of duplication of the inFusion help documentation v1.8.0 (the code that two packages write twice); Duplicated Code of Lanza & Marinescu 2006 (the duplication across packages) | calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised run of 5 lines, the threshold is 10 lines); the reading of "external" (the block is written in two different packages) is defined by this tool |
| `DIVERGENT_CHANGE` | Divergent Change | Divergent Change of Fowler, Refactoring (one class changes in different ways for different reasons) | calibrated by this tool (Fowler gives no number) |
| `SPECULATIVE_GENERALITY` | Speculative Generality | Speculative Generality of Fowler, Refactoring (an abstraction that is kept for a need that never comes) | calibrated by this tool (Fowler gives no number) |
| `SHOTGUN_SURGERY` | Shotgun Surgery | Shotgun Surgery of Fowler, Refactoring; Shotgun Surgery of the inFusion help documentation v1.8.0 | calibrated by this tool (inFusion gives no number) |
| `UNNECESSARY_COUPLING` | Unnecessary Coupling | Unnecessary Coupling of the inFusion help documentation v1.8.0 (the file imports a class it never uses) | a structural decision, no threshold: one unused import is one finding |
| `GLOBAL_DATA_ACCESS` | Global Data Access | the inFusion help documentation v1.8.0, the family GAGD (Global Access of Global Data): a type reads a global variable of another package | a structural decision, no threshold: one access is one finding |
| `FEATURE_ENVY` | Feature Envy | Feature Envy of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) (inFusion and iPlasma apply the very same criterion) | academic baseline: FEW=5, LAA=1/3 (Lanza & Marinescu 2006) |
| `INTENSIVE_COUPLING` | Intensive Coupling | Intensive Coupling of the inFusion help documentation v1.8.0 | calibrated by this tool: more than ten external calls that concentrate in at most three types (inFusion gives no number) |
| `LONG_METHOD` | Long Method | Long Method of Fowler, Refactoring | calibrated per language by this tool, after the line width of the language |
| `BLOB_OPERATION` | Blob Operation | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | academic baseline: CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 40 lines is calibrated by this tool (half of the 80 lines at which a method of this language counts as long) |
| `COMPLEX_METHOD` | Complex Method | the cyclomatic complexity CYCLO of Lanza & Marinescu 2006; the rule CyclomaticComplexity of PMD | academic baseline: CYCLOMATIC_HIGH=10; this tool takes one band stricter |
| `LONG_PARAMETER_LIST` | Long Parameter List | Long Parameter List of Fowler, Refactoring; Lanza & Marinescu 2006 | calibrated by this tool (neither Fowler nor the literature gives a number) |
| `MESSAGE_CHAINS` | Message Chains | Message Chains of Fowler, Refactoring; Message Chains of the inFusion help documentation v1.8.0 | academic baseline: a chain longer than 3; this tool takes 5 |
| `DEEP_NESTING` | Deep Nesting | the deep nesting of the Blob Class criterion of the inFusion help documentation v1.8.0; Long Method of Fowler, Refactoring | calibrated per language by this tool |
| `SAP_BREAKER` | SAP Breaker | the Stable Abstraction Principle of Martin, Design Principles and Code Packages (1979); SAP Breaker of the inFusion help documentation v1.8.0 | academic baseline: a tolerance of 0.3 (the inFusion help documentation v1.8.0) |
| `UNSTABLE_DEPENDENCIES` | Unstable Dependencies | the Stable Dependencies Principle of Martin, Design Principles and Code Packages (1979); Unstable Dependencies of the inFusion help documentation v1.8.0 | a structural decision, no threshold |
| `GOD_MODULE` | God Module | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), read at the granularity of the module; God Module of the inFusion help documentation v1.8.0 | academic baseline: VERY_HIGH=47, and the module carries ten of them; the reading of the module is the package of the model, and it is defined by this tool |
| `BLOB_MODULE` | Blob Module | Blob Class of the inFusion help documentation v1.8.0 (a large body, a high complexity), read at the granularity of the module | academic baseline: LOC_BLOB_CLASS=1000; the threshold of the complexity is the one of the criterion of the class |
| `DATA_MODULE` | Data Module | Data Module of the inFusion help documentation v1.8.0 (exposes too much data, implements too little itself), read at the granularity of the module | the threshold of the attributes follows the 3 of PMD DataClass; the reading of the module is the package of the model - a package that holds constants and no behaviour - and it is defined by this tool |

## 4. The corrections of this round

| Action | Object | Why |
|---|---|---|
| **Withdrawn** | `NOAP` (the number of the non-public attributes) | no literature holds this measure; it is only the arithmetic difference of `NOA` and `NPA`, and this tool does not add a measure that is nothing but another measure subtracted |
| **Renamed** | `AP` to `NPA` | the name of the literature is NPA (the number of the public attributes), and the Lanza & Marinescu 2006 catalogue calls it NOPA; the old `AP` and the attribution to Lanza & Marinescu were both written by this tool |
| **Source filled** | `D` | the source cell was empty; it is now the distance from the main sequence of Martin, Agile Software Development (2002) |
| **Sources filled** | 28 measures with an empty source | `LOC`, `NLOC`, `MAX_*`, `AVG_*` and `SYS_*` are derived from the measures of the pyramid; `NPARAM` belongs to Lanza & Marinescu 2006; `IS_*` are structural predicates; `NSTATIC` is declared as defined by this tool |
| **Source filled** | `LCOM` | it was marked as defined by this tool; it is the flavour of `1 - LCC`, so its source is Lanza & Marinescu 2006 |
| **Carried along** | 37 rules in 9 rule sets (327 rule instances) | the rule files gained the two fields `source` and `thresholdSource`, and the JSON and the HTML report show them, so that every finding says where it stands |
| **Added** | the measure `CPFD` and the rule `GOD_CLASS_INFUSION` (8 rule files) | the mechanism analysis states that the God Class criterion of the inFusion form (CPFD many and WOC > 65 and TCC < 1/3) and the one of Lanza exist side by side and are calibrated separately. With the measure `CPFD` and the second set of thresholds, the two forms become two rules, and a team can keep only one of them in its own rule file. The reading of "unrelated" and the threshold 3 of the CPFD are defined by this tool, and both say so |

## 5. References

- **The help documentation of inFusion v1.8.0 (Hydrogen)** —— the 24 design flaws and the thresholds
- **Lanza, M.; Marinescu, R."Object-Oriented Metrics in Practice"** (Springer, 2006) —— the criteria of God Class and Feature Envy with FEW=5 and VERY_HIGH=47; the original of the Overview Pyramid
- **Chidamber, N.; Kemerer, C.** *A metrics suite for object-oriented design*, IEEE TSE, 1994 —— WMC, CBO, DIT, NOC, RFC, NOO, NOI and the rest
- **Hitz, M.; Montazeri, B.** *Measuring the quality of object-oriented software*, 1996 —— the graph-theoretic flavour of the LCOM
- **McCabe, T.** *A complexity measure*, IEEE TSE, 1976 —— the cyclomatic complexity
- **Martin, R. C."Agile Software Development: Principles, Patterns, and Practices"** (Prentice Hall, 2002) —— the distance from the main sequence D; and "Design Principles and Code Packages"(1979) for the SAP and the SDP
- **Fowler, M."Refactoring: Improving the Design of Existing Code"** (Addison-Wesley) —— the catalogue of smells
- **Riel, A."Object-Oriented Design Heuristics"** (Addison-Wesley, 1996)
- **(withdrawn) Berg, R.; Zazworka, M.** *Towards a framework for measuring the effectiveness of the HIT-MEP metric*, 2012 —— it was the recorded origin of the weighted ATFD; neither Crossref nor Springer Link holds it (the control query of both returned results), the initial of the author does not match the record that can be found (**N.** Zazworka), so the attribution is withdrawn and `ATFD_W` is declared as defined by this tool
- **Henry, S.; Kafura, D.** *Using structured decomposition to facilitate modeling and analysis*, IEEE TSE, 1981
- **Rebro, D.; Rossi, B.; Chren, S.** *Source Code Metrics for Software Defects Prediction*, 2023 —— the definition and the use of NPA and NPM
- **Marinescu, R.** *Detection strategies: metrics-based rules for detecting design flaws*, ICSM 2004 —— the original definition of a detection strategy
