> **English** | [../../zh/design/03-smell-design.md](../../zh/design/03-smell-design.md)

Code Smell Design Report

## 1. Overall design

### 1.1 In one sentence

**A code smell is not a piece of code, it is a Boolean criterion that can be confirmed, reviewed and changed.**
Every smell is:

```
criterion (a Boolean expression) + severity + weight + advice + design properties + optional severity bands
```

No threshold is hard coded; every threshold lives in a YAML file. The question "who set this
threshold and why" is therefore a question that can be argued about in a pull request.

### 1.2 The numbers

| | Count | Note |
|---|---|---|
| Code smells | **38** | 37 rules + 1 structural flaw of the architecture layer (cyclic dependencies) |
| Rule sets | 9 | three in the core (class / method / package) + one per frontend |
| Rules per set | Java 36 / C/C++ 36 / Python 37 / TypeScript 37 / JavaScript 37 / ArkTS 37 / Kotlin 36 / Go 35 / Rust 36 | Go is two rules shorter (see §4.3); the four criteria that read a module are in every rule set, so the sets differ only by the rules the language does not have |

> inFusion knows 24 smells; this tool has one more. A cyclic dependency is a structural flaw in
> inFusion too, but here it is listed next to the 37 rules and enters the same QDI.

### 1.3 The layers

```
rule engine (core)
  ├─ picks the entities by scope: TYPE / METHOD / PACKAGE
  ├─ evaluates the Boolean expression (numeric comparison and arithmetic only)
  ├─ result: FlawInstance (rule id / name / location / severity / score / degree / evidence / decision trace / advice)
  └─ architecture layer: a cycle in the package graph (CYCLIC_DEPENDENCIES) is not a rule, but enters the QDI as well
```

The **decision trace** is the most important part of this design: every flaw carries its own
criterion, the actual value and the threshold, and the report drills down to each sub-condition.
That is the technical condition for "this can be argued about".

## 2. The 37 rules

The criterion column shows the **Java rule set** (the baseline of the core); the differences of the
other eight languages are in §4.

| id | Name | Scope | Baseline criterion (Java) | Severity | Weight | Advice | Design properties | Source | Source of the numbers |
|---|---|---|---|---|---|---|---|---|---|
| `GOD_CLASS` | God Class | TYPE | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | MEDIUM | 1.0 | Split the responsibilities (Extract Class) and move the unrelated data accesses out | [COHESION, COUPLING, SIZE_COMPLEXITY] | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); God Class of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, FEW=5, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006) |
| `GOD_CLASS_INFUSION` | God Class (inFusion form) | TYPE | `woc > ${WOC_GOD_CLASS} and tcc < ${TIGHT_COHESION} and cpfd >= ${CPFD_MANY}` | MEDIUM | 1.0 | Split this type by responsibility (Extract Class) and separate the unrelated data accesses | [COHESION, COUPLING, SIZE_COMPLEXITY] | God Class of the inFusion help documentation v1.8.0 (many CPFD AND WOC > 65 AND TCC < 1/3); the mechanism analysis points out that two sets of criteria live side by side and that each is calibrated on its own | Tool documentation (baselines/academic-baseline.yml): WOC_GOD_CLASS=65, TIGHT_COHESION=0.333 (both from the inFusion help documentation), CPFD_MANY=3 (the documentation only says 'many', the number is the choice of this tool) |
| `BLOB_CLASS` | Blob Class | TYPE | `loc > ${LOC_BLOB_CLASS} and cyclo > 100` | MEDIUM | 0.7 | Split the class by responsibility, or extract the big method into a method of its own | [SIZE_COMPLEXITY] | Blob Class of the inFusion help documentation v1.8.0 (a large body + a high cyclomatic complexity + deep nesting) | Academic baseline (baselines/academic-baseline.yml): LOC_BLOB_CLASS=1000; the threshold of the cyclomatic complexity is calibrated by this tool |
| `DATA_CLASS` | Data Class | TYPE | `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | LOW | 0.4 | Move the behaviour into the data class, or replace it with a Record | [ENCAPSULATION] | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `SCHIZOPHRENIC_CLASS` | Schizophrenic Class | TYPE | `tcc < 0.2 and nif > 1 and client_classes > 2` | MEDIUM | 0.8 | Split the different responsibilities into other classes | [COHESION, COUPLING] | Schizophrenic Class of the inFusion help documentation v1.8.0 (a low cohesion + many interfaces + different clients use it) | Calibrated by this tool (inFusion gives no number): the cohesion under 0.2, more than one contract and more than two client types |
| `DISTORTED_HIERARCHY` | Distorted Hierarchy | TYPE | `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | MEDIUM | 0.6 | Reduce the depth of the inheritance and widen the hierarchy | [HIERARCHIES] | Distorted Hierarchy of the inFusion help documentation v1.8.0 (an inheritance that is too narrow or too deep) | Academic baseline (baselines/academic-baseline.yml): DEPTH_HIERARCHY_MAX=6 (research says that a human mind does not hold more than six levels); the width of ten direct subclasses is calibrated by this tool (the documentation of inFusion says 'too narrow' and gives no number) |
| `UNDERUTILIZED_INTERFACE` | Underutilized Interface | TYPE | `is_interface == 1 and fanin == 0 and nom >= 1` | LOW | 0.3 | An interface that no outside code uses should not be provided in advance | [ENCAPSULATION] | Underutilized Interface of the inFusion help documentation v1.8.0 (it is exposed but hardly any other module uses it) | Calibrated by this tool (inFusion gives no number) |
| `EXCESSIVE_COUPLING` | Excessive Coupling | TYPE | `cbo > 20` | MEDIUM | 0.7 | Introduce a layer of abstraction, extract the operation that is depended on and encapsulate it | [COUPLING] | Intensive Coupling of the inFusion help documentation v1.8.0 (it calls many external methods and they are concentrated in a few classes) | Calibrated by this tool (inFusion gives no number) |
| `DATA_CLUMPS` | Data Clumps | TYPE | `clump_params >= 2` | MEDIUM | 0.8 | Extract the parameters that appear as a group into an object (Extract Class) and let them become a type | [COUPLING, ENCAPSULATION] | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Data Clumps; Fowler, Refactoring: Data Clumps | Academic baseline: an item set size of 2 to 4 and a support of at least 3; this tool is calibrated on 'in how many members the same group of parameters appears' |
| `REFUSED_BEQUEST` | Refused Bequest | TYPE | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | MEDIUM | 0.9 | The child does not use the state and the behaviour of the parent; use composition or an interface instead | [HIERARCHIES, COHESION] | Refused Parent Bequest of the inFusion help documentation v1.8.0; Fowler, Refactoring: Refused Bequest | Calibrated by this tool: more than half of the inherited members are neither used nor overridden (inFusion gives no number) |
| `TRADITION_BREAKER` | Tradition Breaker | TYPE | `noo_superclass >= 1 and nnew == 0` | LOW | 0.4 | The child only overrides the behaviour of the parent and contributes nothing of its own; the inheritance has to be designed again | [HIERARCHIES] | Tradition Breaker of the inFusion help documentation v1.8.0; Fowler, Refactoring | Calibrated by this tool (inFusion gives no number) |
| `MIDDLE_MAN` | Middle Man | TYPE | `nom >= 2 and delegations >= nom - 1` | LOW | 0.4 | This class only forwards; delete it and let the callers depend on the real provider | [COHESION] | Fowler, Refactoring: Middle Man (almost every method forwards to another class) | Calibrated by this tool (Fowler gives no number) |
| `UTILITY_CLASS` | Utility Class | TYPE | `nom >= 3 and nstatic == nom and noa == 0` | LOW | 0.3 | A class of nothing but static members and no state is hard to replace; it should carry a real responsibility | [COHESION] | The class level form of Utility Function of Fowler, Refactoring; the PMD rule UseUtilityClass | Calibrated by this tool (neither Fowler nor PMD gives a number) |
| `DUPLICATED_CODE` | Duplicated Code | TYPE | `dup_lines >= 10` | MEDIUM | 0.9 | Extract the common part (Extract Method / Extract Class) | [SIZE_COMPLEXITY, COHESION] | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Duplicated Code; the three kinds of duplication (inside, across and between siblings) of the inFusion help documentation v1.8.0; Fowler, Refactoring: Duplicated Code | Calibrated by this tool: a duplicated block is a normalised block of five consecutive lines |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | Significant Internal Duplication | TYPE | `dup_lines_local >= 10` | MEDIUM | 0.8 | Extract the part that the class writes twice (Extract Method), so that it is written once | [SIZE_COMPLEXITY, COHESION] | Significant Internal Duplication of the inFusion help documentation v1.8.0 (the code that is written twice inside one class); Duplicated Code of Lanza & Marinescu 2006 | Calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised block of five consecutive lines, the threshold is ten lines) |
| `SIGNIFICANT_SIBLING_DUPLICATION` | Significant Sibling Duplication | TYPE | `dup_lines_sibling >= 10` | MEDIUM | 0.8 | Lift the part that the two siblings write twice into the common parent class (Pull Up), or extract it into a shared helper type | [SIZE_COMPLEXITY, COHESION, HIERARCHIES] | One of the three kinds of duplication of the inFusion help documentation v1.8.0 (Significant Sibling Duplication); Duplicated Code of Lanza & Marinescu 2006 (the duplication across classes) | Calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised block of five consecutive lines, the threshold is ten lines); the reading of 'siblings' (sharing one direct supertype) is defined by this tool |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | Significant External Duplication | PACKAGE | `dup_lines_package >= 10` | MEDIUM | 0.8 | Extract the block that two packages write twice (Extract Method / Extract Class), or move it into a shared helper | [SIZE_COMPLEXITY, COHESION] | Significant External Duplication of the inFusion help documentation v1.8.0 (the code that two packages write twice); Duplicated Code of Lanza & Marinescu 2006 | Calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised block of five consecutive lines, the threshold is ten lines); the reading of 'external' (the block is written in two different packages) is defined by this tool |
| `GOD_MODULE` | God Module | PACKAGE | `package_cyclo >= 470` | MEDIUM | 1.0 | Split the module into modules of one responsibility each | [SIZE_COMPLEXITY] | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), read at the granularity of the module: a module that carries the behaviour of ten god classes; God Module of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, and the module carries ten of them; the reading of the module is the package of the model, and it is defined by this tool |
| `BLOB_MODULE` | Blob Module | PACKAGE | `package_loc > ${LOC_BLOB_CLASS} and package_cyclo > 100` | MEDIUM | 0.7 | Split the module into modules of one responsibility each, and move the big part of it into a module of its own | [SIZE_COMPLEXITY] | Blob Class of the inFusion help documentation v1.8.0 (a large body + a high cyclomatic complexity), read at the granularity of the module | Academic baseline (baselines/academic-baseline.yml): LOC_BLOB_CLASS=1000; the threshold of the complexity is the one of the criterion of the class |
| `DATA_MODULE` | Data Module | PACKAGE | `package_attributes >= 3 and package_methods == 0` | LOW | 0.4 | Move the data into the type that owns it, or let the module carry the behaviour with it | [ENCAPSULATION] | Data Module of the inFusion help documentation v1.8.0 (exposes too much data + implements too little itself + too low complexity), read at the granularity of the module | The threshold of the data class of PMD (three attributes) at the granularity of the module; the reading of the module is the package of the model - a package that holds constants and no behaviour - and it is defined by this tool |
| `SCHIZOPHRENIC_MODULE` | Schizophrenic Module | PACKAGE | `ca >= 5 and ce >= 5` | MEDIUM | 0.8 | Split the module into modules of one responsibility each, so that the callers and the callees are not held by one module | [COUPLING, COHESION] | Schizophrenic Module of the inFusion help documentation v1.8.0 (a module that many other modules use and that depends on many other modules as well), read at the granularity of the package | Calibrated by this tool: the criterion of inFusion (many modules on both sides) reads the module, and the model holds no module, so the number of the modules that use the package is the number of the packages that depend on it and the number of the modules it uses is the number of the packages it depends on. Five packages on both sides is the smallest number that does not fire on every leaf of a directory shaped project |
| `DIVERGENT_CHANGE` | Divergent Change | TYPE | `nom >= 8 and client_classes >= 5` | MEDIUM | 0.8 | Split the class by responsibility, or give the needs of the different clients to different collaborators | [COHESION, SIZE_COMPLEXITY] | Fowler, Refactoring: Divergent Change (one class changes for different reasons and in different ways) | Calibrated by this tool (Fowler gives no number) |
| `SPECULATIVE_GENERALITY` | Speculative Generality | TYPE | `nom >= 8 and unused_members >= 5` | LOW | 0.4 | Delete the members that nobody calls and keep the ones that are really called | [SIZE_COMPLEXITY] | Fowler, Refactoring: Speculative Generality (an abstraction kept for a requirement that will never come) | Calibrated by this tool (Fowler gives no number) |
| `SHOTGUN_SURGERY` | Shotgun Surgery | TYPE | `shared_attributes >= 2 and noa >= 3` | MEDIUM | 0.9 | Gather the data that has to change together in one place, or use a callback or an event to gather the points of change | [COUPLING, COHESION] | Fowler, Refactoring: Shotgun Surgery; Shotgun Surgery of the inFusion help documentation v1.8.0 | Calibrated by this tool (inFusion gives no number) |
| `EXPOSED_STATE` | Exposed State | TYPE | `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` | MEDIUM | 0.6 | Keep the state behind accessors, or make the type an immutable record of its values | [ENCAPSULATION] | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for Java on the public API of the JDK 25: the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 3 (it reports 5 of the 2 778 types). The shape of the criterion (every attribute public, at most two methods, no interface and no enum) is the one of the candidate of the gap list: the properties of an interface are a promise and the constants of an enum are not state |
| `UNNECESSARY_COUPLING` | Unnecessary Coupling | TYPE | `unused_imports >= 1` | LOW | 0.3 | Delete the imports that nothing uses | [COUPLING] | Unnecessary Coupling of the inFusion help documentation v1.8.0 (the file imports a class that it does not use) | A structural criterion, no threshold |
| `GLOBAL_DATA_ACCESS` | Global Data Access | TYPE | `cross_package_global_accesses >= 1` | MEDIUM | 0.4 | Put the global variable into the module that owns it; do not read it from another package | [COUPLING] | The GAGD family of the inFusion help documentation v1.8.0 (Global Access of Global Data) | A structural criterion, no threshold |
| `FEATURE_ENVY` | Feature Envy | METHOD | `fdp <= ${FEW} and atfd > ${FEW} and laa < ${TIGHT_COHESION}` | MEDIUM | 1.0 | Move the method into the class it accesses the most (Move Method / Move Field) | [COUPLING, COHESION] | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Feature Envy (inFusion and iPlasma use the same criterion) | Academic baseline (baselines/academic-baseline.yml): FEW=5, LAA=1/3 (Lanza & Marinescu 2006) |
| `INTENSIVE_COUPLING` | Intensive Coupling | METHOD | `external_calls > 10 and external_types <= 3` | MEDIUM | 0.8 | Extract the external dependencies and abstract them into the providing class | [COUPLING] | Intensive Coupling of the inFusion help documentation v1.8.0 | Calibrated by this tool: more than ten external calls that concentrate in at most three types (inFusion gives no number) |
| `LONG_METHOD` | Long Method | METHOD | `loc > 80` | LOW | 0.4 | Extract the method (Extract Method) | [SIZE_COMPLEXITY] | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `BLOB_OPERATION` | Blob Operation | METHOD | `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | MEDIUM | 0.8 | Extract the method (Extract Method), or split it into steps that each do one thing | [SIZE_COMPLEXITY] | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 40 lines is calibrated by this tool (half of the 80 lines at which a method of this language counts as long, so that the blob operation is found before the single limits are reached) |
| `COMPLEX_METHOD` | Complex Method | METHOD | `cyclo > 20` | LOW | 0.4 | Extract the method (Extract Method), or rewrite it with a simpler control structure | [SIZE_COMPLEXITY] | The cyclomatic complexity CYCLO of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); the PMD rule CyclomaticComplexity | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10; this tool takes the stricter one |
| `LONG_PARAMETER_LIST` | Long Parameter List | METHOD | `nparam > 5` | LOW | 0.4 | Pack the parameters into an object (Introduce Parameter Object) | [COUPLING, ENCAPSULATION] | Fowler, Refactoring: Long Parameter List; Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) | Calibrated by this tool (neither Fowler nor the literature gives a number) |
| `MESSAGE_CHAINS` | Message Chains | METHOD | `chain_length >= 5` | MEDIUM | 0.8 | Shorten the chain of calls and let the object in the middle provide the service that is really needed | [COUPLING, ENCAPSULATION] | Fowler, Refactoring: Message Chains; Message Chains of the inFusion help documentation v1.8.0 | Academic baseline: a chain length > 3; this tool takes 5 |
| `DEEP_NESTING` | Deep Nesting | METHOD | `max_nesting >= 4` | MEDIUM | 0.7 | Lower the nesting with guard clauses or by extracting a method (Replace Nested Conditional with Guard Clause) | [SIZE_COMPLEXITY, COHESION] | The deep nesting of the Blob Class criterion of the inFusion help documentation v1.8.0; Fowler, Refactoring: Long Method | Calibrated by this tool per language |
| `SAP_BREAKER` | SAP Breaker | PACKAGE | `ce + ca > 0 and abs(a + if - 1) > 0.3` | MEDIUM | 1.0 | A stable package should be abstract; extract an interface to raise its abstraction | [COUPLING, ENCAPSULATION] | The Stable Abstraction Principle (SAP) of Martin, Design Principles and Code Packages (1979); SAP Breaker of the inFusion help documentation v1.8.0 | Academic baseline: the tolerance 0.3 (inFusion help documentation v1.8.0) |
| `UNSTABLE_DEPENDENCIES` | Unstable Dependencies | PACKAGE | `ce + ca > 0 and if <= max_dep_if` | MEDIUM | 0.5 | Check the hierarchy of the dependencies; a stable package should not depend on an unstable one | [COUPLING] | The Stable Dependencies Principle (SDP) of Martin, Design Principles and Code Packages (1979); Unstable Dependencies of the inFusion help documentation v1.8.0 | A structural criterion, no threshold |

## 3. Severity bands

A severity band grades the same rule at a different degree: hitting the base criterion gives the
default severity of the rule, satisfying a band promotes it. The `score` of a band is the
continuous number that enters the QDI.

The band says **how bad** a defect of a kind is. The **degree** of a finding says **how
much worse this instance is than the one that only just passed the threshold**: it is the
share of the threshold that the deciding value went past it by, and the impact of the
finding is the score of its band raised by that share. A method of 90 lines against a
threshold of 80 has a degree of 0.125, and a method of 160 lines against the same
threshold has a degree of 1.0, so the second one weighs twice what the first one weighs.
The degree stops at 1.0, so one enormous measure cannot carry the quality index of a
whole system. The reading of "how much" is **defined by this tool**: inFusion keeps the
formula of its impact inside the product.

| Rule | Promotion condition | Severity | Score |
|---|---|---|---|
| `GOD_CLASS` \| `wmc >= 100 and atfd_max > 10 and tcc < 0.2` \| HIGH | 3.0 | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); God Class of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, FEW=5, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006) |
| `GOD_CLASS` \| `wmc >= 200 and atfd_max > 20 and tcc < 0.1` \| CRITICAL | 4.0 | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); God Class of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, FEW=5, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006) |
| `BLOB_CLASS` \| `loc > 2000 and cyclo > 200` \| HIGH | 3.0 | Blob Class of the inFusion help documentation v1.8.0 (a large body + a high cyclomatic complexity + deep nesting) | Academic baseline (baselines/academic-baseline.yml): LOC_BLOB_CLASS=1000; the threshold of the cyclomatic complexity is calibrated by this tool |
| `DATA_CLASS` \| `noa >= 10 and nom_acc >= 8 and nom_nonacc <= 1 and wmc_sub <= 2` \| MEDIUM | 2.0 | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `DISTORTED_HIERARCHY` \| `dit > 10` \| HIGH | 3.0 | Distorted Hierarchy of the inFusion help documentation v1.8.0 (an inheritance that is too narrow or too deep) | Academic baseline (baselines/academic-baseline.yml): DEPTH_HIERARCHY_MAX=6 (research says that a human mind does not hold more than six levels) |
| `DATA_CLUMPS` \| `clump_params >= 4` \| HIGH | 3.0 | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Data Clumps; Fowler, Refactoring: Data Clumps | Academic baseline: an item set size of 2 to 4 and a support of at least 3; this tool is calibrated on 'in how many members the same group of parameters appears' |
| `DUPLICATED_CODE` \| `dup_lines >= 20 and dup_ratio >= 0.3` \| MEDIUM | 2.0 | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Duplicated Code; the three kinds of duplication (inside, across and between siblings) of the inFusion help documentation v1.8.0; Fowler, Refactoring: Duplicated Code | Calibrated by this tool: a duplicated block is a normalised block of five consecutive lines |
| `DUPLICATED_CODE` \| `dup_lines >= 40 and dup_ratio >= 0.4` \| HIGH | 3.0 | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Duplicated Code; the three kinds of duplication (inside, across and between siblings) of the inFusion help documentation v1.8.0; Fowler, Refactoring: Duplicated Code | Calibrated by this tool: a duplicated block is a normalised block of five consecutive lines |
| `SIGNIFICANT_INTERNAL_DUPLICATION` \| `dup_lines_local >= 20` \| HIGH | 3.0 | Significant Internal Duplication of the inFusion help documentation v1.8.0 (the code that is written twice inside one class); Duplicated Code of Lanza & Marinescu 2006 | Calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised block of five consecutive lines, the threshold is ten lines) |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` \| `dup_lines_package >= 20` \| HIGH | 3.0 | Significant External Duplication of the inFusion help documentation v1.8.0 (the code that two packages write twice); Duplicated Code of Lanza & Marinescu 2006 | Calibrated by this tool: the same definition as DUPLICATED_CODE (a duplicated block is a normalised block of five consecutive lines, the threshold is ten lines) |
| `DIVERGENT_CHANGE` \| `nom >= 15 and client_classes >= 12` \| HIGH | 3.0 | Fowler, Refactoring: Divergent Change (one class changes for different reasons and in different ways) | Calibrated by this tool (Fowler gives no number) |
| `FEATURE_ENVY` \| `atfd > 15 and laa < 0.2` \| HIGH | 3.0 | Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006), Feature Envy (inFusion and iPlasma use the same criterion) | Academic baseline (baselines/academic-baseline.yml): FEW=5, LAA=1/3 (Lanza & Marinescu 2006) |
| `LONG_METHOD` \| `loc > 150` \| MEDIUM | 2.0 | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `LONG_METHOD` \| `loc > 300` \| HIGH | 3.0 | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `BLOB_OPERATION` \| `cyclo > 20 and loc > 80` \| HIGH | 3.0 | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 80 lines is the limit at which a method of this language counts as long |
| `COMPLEX_METHOD` \| `cyclo > 40` \| MEDIUM | 2.0 | The cyclomatic complexity CYCLO of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); the PMD rule CyclomaticComplexity | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10; this tool takes the stricter one |
| `COMPLEX_METHOD` \| `cyclo > 80` \| HIGH | 3.0 | The cyclomatic complexity CYCLO of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); the PMD rule CyclomaticComplexity | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10; this tool takes the stricter one |
| `LONG_PARAMETER_LIST` \| `nparam > 8` \| MEDIUM | 2.0 | Fowler, Refactoring: Long Parameter List; Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) | Calibrated by this tool (neither Fowler nor the literature gives a number) |
| `MESSAGE_CHAINS` \| `chain_length >= 7` \| HIGH | 3.0 | Fowler, Refactoring: Message Chains; Message Chains of the inFusion help documentation v1.8.0 | Academic baseline: a chain length > 3; this tool takes 5 |
| `SAP_BREAKER` \| `abs(a + if - 1) > 0.5` \| HIGH | 3.0 | The Stable Abstraction Principle (SAP) of Martin, Design Principles and Code Packages (1979); SAP Breaker of the inFusion help documentation v1.8.0 | Academic baseline: the tolerance 0.3 (inFusion help documentation v1.8.0) |
| `UNSTABLE_DEPENDENCIES` \| `if < max_dep_if` \| HIGH | 3.0 | The Stable Dependencies Principle (SDP) of Martin, Design Principles and Code Packages (1979); Unstable Dependencies of the inFusion help documentation v1.8.0 | A structural criterion, no threshold |

## 4. The differences between languages

### 4.1 At a glance

Of the 37 rules, **21 have exactly the same criterion in all nine languages**, 12 differ because
the semantics of the language differ, and 4 are not held by all nine of them (one of them is "not applicable to Go and to Rust, therefore deleted", one is "not applicable to Go and to C/C++", one is "not applicable to Java", and one is "not applicable to Kotlin, because the compiler of Kotlin writes an accessor for every property").

The four criteria that read a module - `GOD_MODULE`, `BLOB_MODULE`, `DATA_MODULE` and `SCHIZOPHRENIC_MODULE` - are the same in all nine languages: the module of the criteria of inFusion is read as the package of the model, and that reading does not depend on the language. A test of the audit module holds it (`ModuleCriteriaConsistencyTest`): it reads the rule set of every frontend of the product and compares the four criteria, their weights and their severity bands.

| Rule | Language | Criterion |
|---|---|---|
| `GOD_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Go / Rust \| `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); God Class of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, FEW=5, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006) |
| `GOD_CLASS` \| Kotlin \| `wmc >= ${VERY_HIGH} and afd > 2 and tcc < ${TIGHT_COHESION}` | The God Class criterion of Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006); God Class of the inFusion help documentation v1.8.0 | Academic baseline (baselines/academic-baseline.yml): VERY_HIGH=47, TIGHT_COHESION=1/3 (Lanza & Marinescu 2006); **the threshold of `afd` is calibrated for Kotlin as 2**: the compiler writes an accessor for every attribute, the accessor is a member of the class and AFD divides by the number of the members, so the accessors dilute the average |
| `DATA_CLASS` \| Java / TypeScript \| `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `DATA_CLASS` \| C/C++ / Python / Go / Rust \| `noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `DATA_CLASS` \| JavaScript \| `noa >= 3 and nom_acc >= 2 and nom_nonacc <= 2 and wmc_sub <= 3` | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `DATA_CLASS` \| ArkTS \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 1 and wmc_sub <= 3` | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `DATA_CLASS` \| Kotlin \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | Data Class of the inFusion help documentation v1.8.0 (a light class + many getters and setters or public attributes + a low complexity + many references) | The threshold of 3 for the getters follows the DataClass rule of PMD; the rest is calibrated by this tool per language |
| `SCHIZOPHRENIC_CLASS` \| Java / C/C++ / Python / TypeScript / ArkTS / Kotlin / Go / Rust \| `tcc < 0.2 and nif > 1 and client_classes > 2` | Schizophrenic Class of the inFusion help documentation v1.8.0 (a low cohesion + many interfaces + different clients use it) | Calibrated by this tool (inFusion gives no number): the cohesion under 0.2, more than one contract and more than two client types |
| `SCHIZOPHRENIC_CLASS` \| JavaScript \| `tcc < 0.2 and client_classes > 2` | Schizophrenic Class of the inFusion help documentation v1.8.0 (a low cohesion + many interfaces + different clients use it); JavaScript has no interface and no abstract class, so the number of the contracts of the criterion is zero there and the criterion is read without it | Calibrated by this tool (inFusion gives no number): the cohesion under 0.2 and more than two client types |
| `DISTORTED_HIERARCHY` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | Distorted Hierarchy of the inFusion help documentation v1.8.0 (an inheritance that is too narrow or too deep) | Academic baseline (baselines/academic-baseline.yml): DEPTH_HIERARCHY_MAX=6 (research says that a human mind does not hold more than six levels); the width of ten direct subclasses is calibrated by this tool (the documentation of inFusion says 'too narrow' and gives no number) |
| `DISTORTED_HIERARCHY` \| Go / Rust \| `dit > 2 or ndd > 10` | Distorted Hierarchy of the inFusion help documentation v1.8.0 (an inheritance that is too narrow or too deep) | Academic baseline (baselines/academic-baseline.yml): DEPTH_HIERARCHY_MAX=6 (research says that a human mind does not hold more than six levels); the width of ten direct subclasses is calibrated by this tool (the documentation of inFusion says 'too narrow' and gives no number) |
| `UNDERUTILIZED_INTERFACE` \| Java / TypeScript / ArkTS / Kotlin / Go / Rust \| `is_interface == 1 and fanin == 0 and nom >= 1` | Underutilized Interface of the inFusion help documentation v1.8.0 (it is exposed but hardly any other module uses it) | Calibrated by this tool (inFusion gives no number) |
| `UNDERUTILIZED_INTERFACE` \| JavaScript \| `is_exported == 1 and fanin == 0 and nom >= 1` | Underutilized Interface of the inFusion help documentation v1.8.0 (it is exposed but hardly any other module uses it); JavaScript has no interface syntax, so the criterion falls on the **exported types** | Calibrated by this tool (inFusion gives no number); "is exported" is a fact that the frontend fills in (it reads the `export` modifier), see §4.4 |
| `UNDERUTILIZED_INTERFACE` \| C/C++ / Python \| `is_abstract == 1 and fanin == 0 and nom >= 1` | Underutilized Interface of the inFusion help documentation v1.8.0 (it is exposed but hardly any other module uses it) | Calibrated by this tool (inFusion gives no number) |
| `REFUSED_BEQUEST` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | Refused Parent Bequest of the inFusion help documentation v1.8.0; Fowler, Refactoring: Refused Bequest | Calibrated by this tool: more than half of the inherited members are neither used nor overridden (inFusion gives no number) |
| `REFUSED_BEQUEST` \| Go / Rust \| `— (not applicable to this language)` | Refused Parent Bequest of the inFusion help documentation v1.8.0; Fowler, Refactoring: Refused Bequest | Calibrated by this tool (inFusion gives no number) |
| `TRADITION_BREAKER` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `noo_superclass >= 1 and nnew == 0` | Tradition Breaker of the inFusion help documentation v1.8.0; Fowler, Refactoring | Calibrated by this tool (inFusion gives no number) |
| `TRADITION_BREAKER` \| Go / Rust \| `is_interface == 1 and noi >= 1 and nnew == 0` | Tradition Breaker of the inFusion help documentation v1.8.0; Fowler, Refactoring | Calibrated by this tool (inFusion gives no number) |
| `UTILITY_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `nom >= 3 and nstatic == nom and noa == 0` | The class level form of Utility Function of Fowler, Refactoring; the PMD rule UseUtilityClass | Calibrated by this tool (neither Fowler nor PMD gives a number) |
| `UTILITY_CLASS` \| Go / Rust \| `nom >= 3 and noa == 0` | The class level form of Utility Function of Fowler, Refactoring; the PMD rule UseUtilityClass | Calibrated by this tool (neither Fowler nor PMD gives a number) |
| `LONG_METHOD` \| Java / C/C++ / TypeScript / JavaScript / Kotlin \| `loc > 80` | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `LONG_METHOD` \| Python / Go / Rust \| `loc > 70` | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `LONG_METHOD` \| ArkTS \| `loc > 120` | Fowler, Refactoring: Long Method | Calibrated by this tool on the width of a line of the language |
| `BLOB_OPERATION` \| Java / C/C++ / TypeScript / JavaScript / Kotlin \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 40 lines is calibrated by this tool (half of the 80 lines at which a method of this language counts as long, so that the blob operation is found before the single limits are reached) |
| `BLOB_OPERATION` \| Python / Go / Rust \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 35` | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 35 lines is calibrated by this tool (half of the 70 lines at which a method of this language counts as long, so that the blob operation is found before the single limits are reached) |
| `BLOB_OPERATION` \| ArkTS \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 60` | Blob Operation of the inFusion help documentation v1.8.0 (a method that is long and complicated at the same time) | Academic baseline (baselines/academic-baseline.yml): CYCLOMATIC_HIGH=10 (the high band of the cyclomatic complexity of Lanza & Marinescu 2006); the length of 60 lines is calibrated by this tool (half of the 120 lines at which a method of this language counts as long, so that the blob operation is found before the single limits are reached) |
| `LONG_PARAMETER_LIST` \| Java / C/C++ / TypeScript / JavaScript / ArkTS \| `nparam > 5` | Fowler, Refactoring: Long Parameter List; Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) | Calibrated by this tool (neither Fowler nor the literature gives a number) |
| `LONG_PARAMETER_LIST` \| Python / Kotlin / Go / Rust \| `nparam > 4` | Fowler, Refactoring: Long Parameter List; Lanza & Marinescu, Object-Oriented Metrics in Practice (Springer, 2006) | Calibrated by this tool (neither Fowler nor the literature gives a number) |
| `DEEP_NESTING` \| Java / C/C++ / TypeScript / JavaScript / ArkTS / Kotlin \| `max_nesting >= 4` | The deep nesting of the Blob Class criterion of the inFusion help documentation v1.8.0; Fowler, Refactoring: Long Method | Calibrated by this tool per language |
| `DEEP_NESTING` \| Python / Go / Rust \| `max_nesting >= 3` | The deep nesting of the Blob Class criterion of the inFusion help documentation v1.8.0; Fowler, Refactoring: Long Method | Calibrated by this tool per language |
| `UNNECESSARY_COUPLING` \| Java / Python / Kotlin / TypeScript / JavaScript / ArkTS / Rust \| `unused_imports >= 1` | Unnecessary Coupling of the inFusion help documentation v1.8.0 (the file imports a class that it does not use) | A structural criterion, no threshold |
| `UNNECESSARY_COUPLING` \| Go / C/C++ \| `— (not applicable to this language)` | Unnecessary Coupling of the inFusion help documentation v1.8.0 (the file imports a class that it does not use) | A structural criterion, no threshold |
| `GLOBAL_DATA_ACCESS` \| Python / Kotlin / TypeScript / JavaScript / ArkTS / Go / C/C++ / Rust \| `cross_package_global_accesses >= 1` | The GAGD family of the inFusion help documentation v1.8.0 (Global Access of Global Data) | A structural criterion, no threshold |
| `GLOBAL_DATA_ACCESS` \| Java \| `— (not applicable to this language)` | The GAGD family of the inFusion help documentation v1.8.0 (Global Access of Global Data) | A structural criterion, no threshold |
| `EXPOSED_STATE` \| Java / C/C++ / Rust \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the public API of the JDK 25, the fmt library 10.2.1 and the serde crate 1.0.210): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 3 (Java 5 of 2 778; C/C++ 17 of 1 618; Rust 2 of 123) |
| `EXPOSED_STATE` \| Kotlin \| `is_interface == 0 and is_enum == 0 and noa == npa and nom_nonacc <= 2 and npa >= 5` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for Kotlin on the standard library of Kotlin 2.0.21: the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 5 (Kotlin 12 of 660). The criterion of Kotlin counts the members that are not accessors, for the compiler writes the accessor of every property |
| `EXPOSED_STATE` \| Go \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 5` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the gin framework 1.10.0): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 5 (Go 2 of 143) |
| `EXPOSED_STATE` \| Python \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 6` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the standard library of Python 3.15): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 6 (Python 173 of 9 220) |
| `EXPOSED_STATE` \| JavaScript \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 7` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the lib directory of npm): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 7 (JavaScript 1 of 82) |
| `EXPOSED_STATE` \| TypeScript \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 9` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the zod library 3.23.8): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 9 (TypeScript 8 of 471) |
| `EXPOSED_STATE` \| ArkTS \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 10` | The exposed state of the Data Class family of the inFusion help documentation v1.8.0: a type that hands out every attribute it has instead of keeping it and offering accessors for it | Calibrated by this tool for each of these languages on a real project of the language (the samples of the applications of OpenHarmony): the smallest number of public attributes at which the criterion reports at most two percent of the types of that project is 10 (ArkTS 13 of 918) |

### 4.2 Why each one differs

1. **`DATA_CLASS`** — the criterion relies on `nom_acc` (the number of accessors) to tell a data class
   from a class with behaviour. Java and TypeScript have a stable accessor convention
   (`getX` / `setX` / `isX`), so `nom_acc >= 4` is required; JavaScript has no such convention
   (fields are usually read directly as `obj.x`), so the accessor count is lower and the threshold
   drops to `nom_acc >= 2`; ArkTS rewrites `struct` into a class, which yields more fields and less
   behaviour, hence `nom_acc >= 3 and nom_nonacc <= 1`; in Kotlin a `val` / `var` property is not a
   method accessor and `data class` is an explicit data class, so `nom_acc >= 3`; a C++ attribute is usually public, so the criterion takes the "many public attributes" branch of the inFusion wording and has no `nom_acc` term - the C/C++ accessors are recognised now (a member that only reads or writes one field of its own type and does nothing else), but the criterion does not use them; the accessors of Python are its `@property`, and the criterion there also looks at the state and at the behaviour.
2. **`DEEP_NESTING`** — Python and Go reach a nesting depth of 3 more easily (indented syntax,
   chained `if`), so the threshold drops from 4 to 3, otherwise every ordinary file would be reported.
   Rust counts the `if`, the `if let`, the `match`, the `while`, the `while let`, the `for` and the
   `loop`, and it uses the same threshold of 3.
3. **`DISTORTED_HIERARCHY`** — in Go an inheritance edge only means an embedded interface, so the
   hierarchy is shallow by nature; `dit > ${DEPTH_HIERARCHY_MAX}` could never fire there, hence `dit > 2`.
   Rust has no tree of the classes at all (a trait is a promise and not an ancestor), so the depth of a
   type is one there as well; it keeps the threshold of Go and its criterion reads the tree of the
   promises alone.
4. **`LONG_METHOD`** — the indented layout of Python and Go packs more statements per line, so the
   threshold drops from 80 to 70; the declarative UI syntax of ArkTS is naturally long, so the
   threshold rises to 120. Rust indents with four spaces as well, so it uses the threshold of 70.
5. **`LONG_PARAMETER_LIST`** — Python, Kotlin and Go pass parameters by keyword all the time, so the
   threshold drops from 5 to 4. Rust uses four parameters as well.
6. **`REFUSED_BEQUEST`** — Go and Rust have no implementation inheritance, so the rule is **deleted**
   (§4.3).
7. **`TRADITION_BREAKER`** — in Go nothing overrides a method of a parent (an embedded interface is
   not an override), so `is_interface == 1 and noi >= 1` (an interface that only forwards another
   interface) replaces `noo_superclass >= 1`; Rust reads it the same way, for a trait is a promise and not
   an ancestor; the other seven languages use `noo_superclass` and not `noo`, because implementing an
   interface is not inheriting behaviour.
8. **`UNDERUTILIZED_INTERFACE`** — C/C++ and Python have no Java-style interface, so they use
   `is_abstract == 1`; JavaScript has no interface either, so it uses the **exported types**
   (`is_exported == 1`, see §4.4); the other six use `is_interface == 1`.
9. **`UTILITY_CLASS`** — package level functions of Go belong to no type, so "all methods are
   static" cannot hold; Go keeps `nom >= 3 and noa == 0`. Rust has no static methods either and its free
   functions belong to no type, so it keeps the same criterion.
10. **`UNNECESSARY_COUPLING`** — an unused import in Go is a compile error and C/C++ uses `#include` rather than an import, so there is no "unnecessary coupling" in those two languages and the rule does not apply there. In Rust an unused `use` declaration is a **warning** and the code still compiles, and the frontend of Rust reads the use declarations and tells the names that nothing of the file mentions - so the rule **does** apply to Rust, and it is in its rule set.
11. **`GLOBAL_DATA_ACCESS`** — Java has **no global variables**: a field at file scope is not legal Java, and a static field of a class is an attribute of that class (which the model holds already). The rule is therefore not in the rule set of Java.
12. **`GOD_CLASS`** — the `afd` threshold of Kotlin drops from 5 to 2: the compiler writes an accessor
    for every property, an accessor is a member of the class, and the AFD divides by the number of the
    members, so the accessors dilute the average; the other eight languages use `${FEW}` (=5).
    **This one was not written down in this section** — it was found while the rule files were checked
    one by one in this round (the `afd` threshold of Kotlin differs from the one of the other eight
    languages), and it is added now.
13. **`BLOB_OPERATION`** — the length of a blob operation is half of the limit at which a method of the
    language counts as long (40 lines for Java, 35 for Python and Go, 60 for ArkTS), so that the method
    that is long **and** complicated is found before the single limits of the long method and of the
    complex method are reached.
14. **`SCHIZOPHRENIC_CLASS`** — the criterion of inFusion has three clauses: a low cohesion **and**
    many interfaces **and** different clients use it. The rule reads all three of them:
    `tcc < 0.2 and nif > 1 and client_classes > 2`. `NIF` is the measure of the contracts a type
    fulfils (an interface, an annotation or an abstract class among its direct parents) and
    `CLIENT_CLASSES` is the number of the different types that call it. **JavaScript reads the
    criterion without the middle clause** (`tcc < 0.2 and client_classes > 2`): the language has no
    interface and no abstract class, so its number of contracts is zero there and the clause would
    make the rule unsatisfiable. The consequence is written down: a type of JavaScript with a low
    cohesion that three clients use is reported there, and in the other eight languages it is
    reported only if it fulfils more than one contract as well.

15. **`EXPOSED_STATE`** — the criterion is the same in all nine languages except for the number of
    public attributes it asks for: `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2
    and npa >= N`. The number is calibrated per language on a real project of that language (the
    Metric Definitions document, section 12.7): it is the smallest number at which the criterion
    reports at most two percent of the types of that project. The three languages that hide their
    state best (Java, C/C++ and Rust) ask for three public attributes, Go and Kotlin for five,
    Python for six, JavaScript for seven, TypeScript for nine and ArkTS for ten - the components
    of ArkTS are written as a tree of public properties, so a type of that language needs more of
    them before its state counts as exposed. The interfaces and the enums are left out everywhere:
    the properties of an interface are a promise and the constants of an enum cannot be written.
    Kotlin is the one language where the criterion differs in its shape as well: the compiler writes
    the accessor of every property, so a type whose properties are all public holds as many accessors
    as it has attributes and the count of the methods would never be below the count of the attributes;
    the criterion of Kotlin therefore counts the members that are not accessors (`nom_nonacc`).
### 4.3 Why Go has two rules less, and Rust and Kotlin one: `REFUSED_BEQUEST`, `UNNECESSARY_COUPLING` and `DATA_MODULE`

Go has no implementation inheritance: a type cannot extend the implementation of another type.
An `INHERIT` edge in Go only means an embedded interface, or the **implicit satisfaction of an interface**
(the method sets match, so the interface is satisfied - the frontend records that as an inheritance edge as
well, because that is what the source says):

```go
type Reader interface { Read(p []byte) (int, error) }
type FileReader struct{ f *os.File }   // does not extend Reader, it contains its method
```

Such code cannot "refuse an inheritance": it inherits no state and has nothing to override. Keeping
the rule would make it a rule that can never fire. The Go rule set therefore has **35 rules**, not 37.
Deleting a rule that does not apply and writing down the reason is more honest than keeping a dead rule.

Rust is the same in the first part: a trait is a promise and not an ancestor, so there is no parent
state to refuse either, and the `REFUSED_BEQUEST` is not in the rule set of Rust for the same reason.
That is why Rust has **36 rules** and not 37.

Kotlin has no data module. The criterion of the data module wants a package that exposes three
attributes and that carries no behaviour of its own (`package_attributes >= 3 and package_methods == 0`),
but the compiler of Kotlin writes the accessor of every property: a package that holds three
properties holds three accessor methods as well, and the constructor it writes is a member too. The
criterion therefore cannot hold in Kotlin - **measured**: a package of three properties holds three
methods, and the standard library of Kotlin (75 packages) is reported by the criterion **0** times.
A rule that can never fire is not kept: `DATA_MODULE` is not in the rule set of Kotlin, and that is
why Kotlin has **36 rules** and not 37.

The second rule is a different story. An unused import in Go is a compile error, so there is nothing
to find there, and C/C++ uses `#include` rather than an import: the rule does not apply to those two
languages. In Rust an unused `use` declaration is a **warning** and the code still compiles, and the
frontend of Rust reads the use declarations and tells the names that nothing of the file mentions -
so the rule **does** apply to Rust, and it is in its rule set.
**How the metric layer reads those edges**: only the edges whose two ends belong to the same family count as
an inheritance (two classes, or two contracts) - a struct that satisfies an interface keeps a promise and does
not inherit, so a struct is not a descendant of the interface it satisfies (see section 4 and item 31 of
section 11 of the Metric Definitions).

### 4.4 JavaScript's `UNDERUTILIZED_INTERFACE`: the export takes the place of the interface

JavaScript has **no interface syntax**: in `ts_model.js` the value `kind === 'INTERFACE'` only
holds when `ts.isInterfaceDeclaration` is true, and a `.js` file can never contain an interface
declaration. `is_interface` is therefore **structurally zero** in JavaScript, and the rule could
never fire there.

The criterion now is:

```
is_exported == 1 and fanin == 0 and nom >= 1
```

Whether a type is exposed is a **fact that the frontend fills**: the model contract went to
`archanalyzer.model.v4`, a type holds an `exported` now, and the three frontends of the TypeScript
family fill it (the other five do not fill it, so the measure is 0 there): the **export modifier**
(`export class X`) and the **export statement at the bottom of the file** (`export { X }`,
`export default X`) both count - when the declaration carries no modifier, the statement is the
only place where the exposure shows. The criterion therefore falls on the types that are **exported and that no module depends
on** - which is the "exposed but hardly used" of the inFusion help documentation in JavaScript.

**The criterion is bound to the scope of the analysis**: "no module depends on it" means that
**nothing inside the analysed scope** depends on it. An exported type that another project uses
counts as unused in the analysis of a single project - the same limit as `UNUSED_MEMBERS` (see the
Metric Definitions, §11, item 4).

## 5. The criterion language

The language has **no script engine**: it does numeric comparison and arithmetic only. It cannot call
methods, cannot touch files and cannot loop.

| Syntax | Meaning |
|---|---|
| `a > 5`, `a >= 5`, `a == 5`, `a != 5` | comparison |
| ``and` / `or` / `not`` | Boolean composition (parentheses may group) |
| ``+ - * /`` | arithmetic |
| ``abs(x)`, `min(a,b)`, `max(a,b)`` | built-in functions (whitelist) |
| ``few`, `very_high`` | constants defined inside the rule (`variables:` section) |

## 6. The shape of a rule file

```yaml
rules:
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
```

| Field | Required | Meaning |
|---|---|---|
| `id` | yes | the unique identifier of the rule, used by the report and by the QDI |
| `name` | yes | the Chinese and English name |
| `scope` | yes | `TYPE` / `METHOD` / `PACKAGE`, decides on which entities the rule runs |
| `condition` | yes | the criterion; a hit produces one flaw |
| `severity` | yes | the default severity (`LOW` / `MEDIUM` / `HIGH` / `CRITICAL`) |
| `weight` | yes | the weight that enters the QDI |
| `designProperties` | yes | the design properties the flaw affects, used to aggregate the QDI by property |
| `advice` | yes | the repair advice, shown in the report |
| `severityBands` | no | the promotion conditions; the first matching band wins, from the top |

## 7. From a flaw to the QDI

```
score of one flaw = (score of the matching severity band, or the rank of the default severity) × (1 + the degree of the finding) × weight of the rule
QDI total                   = Σ flaw score × flaw weight of the quality model (1.0 by default)
QDI per thousand lines      = 1000 × QDI total / LOC   (the lines of code, the comments and the blank lines included)
QDI per thousand effective lines = 1000 × QDI total / NLOC   (the lines of code that carry code)
```

The **degree** of a finding is the share of the threshold that the value which decided it
went past it by, and it is between 0 and 1. It is read from the comparisons of the rule
that hold: a comparison that says the value is too large wins over one that says it is
too small, an equality carries no degree, and a threshold of zero has no share to
compute. The score of a finding is therefore the score of its band raised by that share,
and the report shows the degree next to the score.

The ranks of `Severity` are `LOW=1`, `MEDIUM=2`, `HIGH=3`, `CRITICAL=4`.
Every flaw also carries its `designProperties`, which are mapped to the quality attributes
(understandability, maintainability, reusability, testability), so the report can say where the
quality debt of a project sits.

inFusion divides the index by the lines of code, and its line count includes the comments and the blank
lines, so the index it publishes is the smaller of the two. The mechanism analysis asks for both
denominators to be written out, because the difference between them is the amount of the commentary and
it changes the comparison between two projects: the JSON report holds `normalizedPerKloc` and
`normalizedPerKlocEffective` next to `totalLoc` and `totalEffectiveLoc`, and the
page shows both figures as cards of their own.

The report also says what one defect of a kind is worth. inFusion shows three columns per kind of defect:
the number of the defects, what one of them is worth and what they are worth together, and the JSON
report holds them in the `byFlawImpact` section. The worth of one defect is the mean of the
instances of the kind, because the instances can carry different severities; when a kind has a single
severity band, which is the usual case, the mean is the worth of one defect.

## 8. Measured hits per language

The table below is the measured result of the eight sample projects (the total number of flaws per
sample is in the *Language Frontend Design Report*).

| Smell | Java | C/C++ | Python | TypeScript | JavaScript | ArkTS | Kotlin | Go | Total |
|---|---|---|---|---|---|---|---|---|---|
| `BLOB_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `BLOB_OPERATION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 |
| `COMPLEX_METHOD` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 |
| `CYCLIC_DEPENDENCIES` | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 |
| `DATA_CLASS` | 3 | 0 | 4 | 1 | 2 | 1 | 4 | 8 | 23 |
| `DATA_CLUMPS` | 0 | 0 | 2 | 4 | 0 | 0 | 5 | 0 | 11 |
| `DEEP_NESTING` | 0 | 0 | 1 | 1 | 0 | 0 | 1 | 1 | 4 |
| `DISTORTED_HIERARCHY` | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 1 | 3 |
| `DIVERGENT_CHANGE` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `DUPLICATED_CODE` | 0 | 0 | 0 | 2 | 0 | 0 | 2 | 2 | 6 |
| `EXCESSIVE_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `FEATURE_ENVY` | 8 | 0 | 9 | 11 | 6 | 1 | 4 | 2 | 41 |
| `GLOBAL_DATA_ACCESS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `GOD_CLASS` | 1 | 0 | 1 | 1 | 0 | 0 | 1 | 1 | 5 |
| `GOD_CLASS_INFUSION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `INTENSIVE_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `LONG_METHOD` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `LONG_PARAMETER_LIST` | 0 | 0 | 1 | 1 | 1 | 0 | 1 | 2 | 6 |
| `MESSAGE_CHAINS` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `MIDDLE_MAN` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `REFUSED_BEQUEST` | 0 | 0 | 0 | 0 | 1 | 0 | 2 | 0 | 3 |
| `SAP_BREAKER` | 1 | 0 | 1 | 1 | 0 | 1 | 6 | 0 | 10 |
| `SCHIZOPHRENIC_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `SHOTGUN_SURGERY` | 0 | 0 | 0 | 1 | 0 | 0 | 2 | 1 | 4 |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | 0 | 0 | 0 | 2 | 0 | 0 | 2 | 0 | 4 |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | 0 | 0 | 1 | 1 | 0 | 0 | 1 | 0 | 3 |
| `SIGNIFICANT_SIBLING_DUPLICATION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `SPECULATIVE_GENERALITY` | 1 | 0 | 1 | 1 | 0 | 0 | 1 | 0 | 4 |
| `TRADITION_BREAKER` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 3 | 4 |
| `UNDERUTILIZED_INTERFACE` | 1 | 0 | 0 | 0 | 3 | 0 | 1 | 1 | 6 |
| `UNNECESSARY_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `UNSTABLE_DEPENDENCIES` | 2 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 3 |
| `UTILITY_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 |
| **Total** | 18 | 0 | 21 | 27 | 13 | 3 | 43 | 25 | 150 |

> What this round changed for `REFUSED_BEQUEST`: the criterion is now the **share** of the
> inherited members that are neither used nor overridden, and not a yes-or-no answer. The
> Kotlin sample therefore fires twice and not once: the `Repeater` of the sample inherits
> three members of its parent, replaces one of them and refuses the other two - a share of
> two thirds - and the old criterion, which wanted a child that uses none of what it
> inherits, stayed quiet on it. The JavaScript sample fires once, and the six samples that
> hold no inheritance at all stay at zero.
>
> Note: the numbers of this table were **checked one by one against the reports that the current
> code writes** (`build/report-<lang>.json`), and the sum of every column was checked against the
> number of the findings of the same report. The table holds the **hits alone**: the source of every
> smell and the source of its numbers are in §2, and the criterion of every language is in §4.1.
>
> What this round changed: the two rules that were added fire on the samples -
> `SIGNIFICANT_INTERNAL_DUPLICATION` three times (Python 1, TypeScript 1, Kotlin 1) and
> `BLOB_OPERATION` once (Go 1). The width branch of the `DISTORTED_HIERARCHY` (ten direct
> subclasses) adds no hit here: no class of the eight samples has ten of them. The row of the
> `COMPLEX_METHOD` was **wrong before** - it read ArkTS 1 and Go 2 and carried no total; the
> measured row is ArkTS 1, Go 1 and a total of 2.
>
> What this round changed for `SIGNIFICANT_EXTERNAL_DUPLICATION`: the rule reads the code
> lines that **two packages** write the same way. It fires on the rule samples of every
> language - twice on those of Java, of TypeScript, of JavaScript, of ArkTS, of Kotlin and of
> Go, and four times on those of Python, of C/C++ and of Rust (there the packages of the
> groups of the coupling and of the methods write the same block as well) - and on two of the
> eight sample projects: the `billing` package and the `shop` package of the TypeScript
> sample and of the Kotlin sample, two findings each.
>
> What this round changed for `SCHIZOPHRENIC_CLASS`: the criterion of inFusion has three
> clauses (a low cohesion, many interfaces and different clients), and the rule now reads
> all three of them. It therefore fires on **none** of the eight sample projects: the two
> hits of the old criterion (Kotlin 1, Go 1) were on the god classes of the two samples,
> which have a low cohesion and a high coupling but fulfil no contract at all, and the
> criterion of inFusion does not call them schizophrenic. The truth samples of the rule
> report one in every one of the nine languages.
>
> Note: Rust has no column here: the Rust module has no sample project with true positives of its
> own (see the *Language Frontend Design Report* §2.9), so there is nothing to measure there.
>
> Note: the C/C++ sample holds one class and three members, so it has almost no structure that a
> rule could hit. Zero is the normal outcome there, not a sign that the frontend is broken.
>
> Note: the eight main samples hold no global variable, so `GLOBAL_DATA_ACCESS` is at zero there.
> On the samples that were written for it (the `globals` / `globalsample` / `jglobalsample`
> directories of the frontends) the measured hits are: ArkTS 1, C/C++ 1, Go 1, Kotlin 3, Python 1,
> TypeScript 1, JavaScript 1; Java has no global variables and does not apply.

## 9. How to add or change a rule

1. Add one entry under `rules:` in the matching rule file;
2. The `id` must not collide with an existing rule; the `scope` decides where it is evaluated;
3. The criterion may only use **metric ids that are registered for the scope of the rule**;
4. If it applies to several languages, add one entry to **every frontend rule set**, change the
   threshold where the language differs and write the reason inside the file;
5. If it does not apply to a language (the concept does not exist there), **delete it** and write down
   the reason: do not keep a rule that can never fire;
6. Add an assertion to the rule test of the frontend, so that a change of the criterion lands in the
   tests;
7. Add a row to §9 of [`../metric-definitions.md`](../metric-definitions.md) (rule / scope / criterion / source of the threshold).

## 10. Known trade-offs

1. **Some thresholds come from engineering experience**, not from the literature. The rules with a
   source are listed in the "source" column of §2; the others are marked "tool strategy".
2. **The criterion of `DATA_CLUMPS` was changed**: the old implementation ("the number of parameters
   that belong to a global clump set") fired almost always, because a type such as `String` enters the
   set everywhere. The ubiquitous types are now excluded, the threshold is raised, and the metric
   became "the number of parameter groups that appear together".
3. **The threshold of `MESSAGE_CHAINS` is one step stricter than the literature** (the literature uses
   NSD ≥ 4, this tool uses 5), in order to suppress the noise of short chains.
4. **The languages do not share thresholds**: they share the model and the metrics, nothing else.
5. **`CYCLIC_DEPENDENCIES` is not a rule**: it is a structural flaw produced by the architecture layer,
   and its threshold (the minimum length of a cycle) lives in `architecture.yml`.

## 11. The accuracy of the rules against a known answer

A rule that is wrong has to be found out. The truth of a rule is the set of the entities it has to
report, and a corpus whose defects are known gives that truth a body: the corpus of the calibration
is written by `SeededCorpus` in the `audit` module, and every defect of it was planted on purpose.

| What the corpus holds | Number |
|---|---|
| The packages of the corpus | 39 |
| The planted defects | 50 |
| The rules of the Java rule set | 35 |
| The rules that report the planted defect and nothing else | 35 |
| The false positives | 0 |
| The false negatives | 0 |

The reading of the corpus:

- one defect per package, and the packages do not depend on each other, so a rule that reports an
  entity of a package that holds no defect of its own is wrong;
- the names of the local variables of the packages are of a different length each, because the
  signature of a line of code keeps the length of its identifiers: two packages whose variables have
  the same length would write blocks that look the same, and the duplication criteria would find them
  in each other;
- the six packages of the package scope are the only ones that depend on each other, because the
  criteria of that scope (the stable abstractions principle, the stable dependencies principle and the
  external duplication) are about the dependencies between the packages.

The measurement (`AccuracyCalibrationTest`) runs the rules of the frontend over the corpus and compares
the findings with the truth. The assertion is strict in both directions: a rule that reports an entity
the truth does not name is a false positive and fails the test, and a defect the truth names and that
no rule reports is a false negative and fails the test as well. A rule that no defect of the corpus
reaches is named apart, so that a rule that was never measured cannot be reported as exact.

The rule `GLOBAL_DATA_ACCESS` of this tool needs a global variable and Java has none (a static
field belongs to its type, not to the program), so it is measured on a corpus of Python: two modules,
one of them reading the global of the other.

The measurement was checked to be a measurement: taking one truth entry away makes the test fail (a
false positive), weakening one planted defect makes it fail as well (a false negative), and the files
are restored byte for byte afterwards.

**What this does not say**: the corpus measures the rules of the Java rule set. The criteria of the
other eight languages differ where the language differs (section 4), and those criteria are not
calibrated against a known answer yet. The accuracy of the *measures* is a different question again:
it is answered by the accuracy audit of the `audit` command, not by this corpus.

