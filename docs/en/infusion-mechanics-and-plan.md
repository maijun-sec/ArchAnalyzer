> **English** | [../zh/infusion-mechanics-and-plan.md](../zh/infusion-mechanics-and-plan.md)

inFusion Mechanics Analysis and Implementation Plan for an In-House Java Architecture Analysis Tool

> Research scope: limited to inFusion and its directly related ecosystem (vendor, sister products, FAMIX foundation, academic papers, detection criteria).
> Goal: provide directly actionable, mechanism-level evidence and an implementation design for "building an in-house Java architecture analysis tool".
> Research date: 2026-12-11. All conclusions are tagged with an evidence strength (see Chapter 11).

---

## 1. Conclusion summary

The essence of inFusion is not "a metrics tool" but **a three-stage reasoning engine that translates metric values into design flaws and then translates design flaws into quality conclusions**. Its technical core consists of three pillars:

1. **The FAMIX intermediate model**: it first parses C/C++/Java source code into a language-agnostic object-oriented model (FAMIX); all metrics are computed on that model rather than on the syntax tree. This is the fundamental reason why it can support three languages at the same time and export MSE for external tools such as CodeCity to consume.
2. **Detection Strategy**: it formalises "good design principles" (such as DRY, LoD, SAP) as **metrics-based boolean decision rules**, so that "violating a principle" becomes automatically and quantitatively decidable. This is the core contribution of Marinescu's academic work, and also the fundamental divide between inFusion and "rule-list-style" tools such as PMD/SonarQube.
3. **Factor-Strategy quality model + QDI**: defects are classified by "design property" (Size&Complexity, Encapsulation, Coupling, Cohesion, Hierarchies), then mapped onto "quality attributes" (understandability, changeability, reusability, testability), and finally aggregated into a single scalar **QDI (Quality Deficit Index)** plus a version normalised by KLOC.

For an in-house tool, the most directly inheritable part is the **architectural layering** of the first two: parsing decoupled from metrics, metrics decoupled from decisions, decisions decoupled from aggregation. The part that most needs to be **avoided** is its publicly criticised aspect — thresholds come from empirical baselines rather than being project-adaptive, which makes the false-positive rate fluctuate wildly across projects (see the third-party evaluation data in Section 10.3).

---

## 2. Vendor, product lineage and product positioning

### 2.1 Vendor and team

inFusion is commercialised by **Intooitus Software** (<https://intooitus.com>), with **Radu Marinescu** and **Adrian Trifu** as the core authors — both are core scholars in the field of software metrics and design quality research (Trifu's KIT doctoral dissertation used inFusion-like tools as its experimental vehicle). Radu Marinescu is later associated with **Archiware** (<https://www.archiware.com/blog/>), whose technical blog covers inFusion and its successor product line (P5 / Pure).

The same company has another product line **completely unrelated to code analysis**: **ImFusion Suite** (a medical imaging SDK, documented at <https://docs.imfusion.com>). Chinese technical blogs often paste this medical imaging SDK's public-demos repository together with the "ImFusion SDK" wording when introducing inFusion; this is **information crosstalk**, not an inFusion SDK. If an in-house tool needs embedding capabilities, do not expect a public "inFusion SDK" to exist.

### 2.2 Product matrix

| Product | Positioning | Key capabilities |
|---|---|---|
| **inFusion** | Full-scale architecture and design quality assessment | 60+ metrics, detection of 24 classes of design flaw, the metrics pyramid, polymetric views, subsystem-level architecture analysis, CodeCity MSE export, defect→refactoring recommendations |
| **inCode (Helium)** | Lightweight, developer-oriented | 50+ metrics, 10+ anti-pattern detections, three metrics-driven visualisations (Package Map / Inheritance Map / Class Map), deep Java-side and Eclipse IDE integration |
| **inFamix** | Headless command-line front-end | <code>inFamix -lang (cpp\|java\|c) -path &lt;project&gt; -mse &lt;out.mse&gt;</code>, responsible only for "source code → FAMIX model (MSE serialisation)" |

### 2.3 Official positioning statement (verbatim quote)

> "inFusion puts you in full control of **architecture and design quality**."
>
> "Instead of swamping the user with endless and unscalable lists of metrics, inFusion aggregates metrics, visualizations and other static analysis techniques, to produce **intuitive insights, semantics-rich interpretations and matching refactoring recommendations**, which identify and address **inadequate underlying design decisions**."

Two keywords deserve to be taken apart:

- **metrics-based, not metrics-centered** (the official title verbatim): the tool uses metrics as the **decision criterion**, but delivers **design conclusions**. This determines that the product's main interface is not a table of indicators but a defect view + a quality view.
- Covers **C / C++ / Java**, supports both object-oriented and procedural styles, and claims to handle systems at the **million-line** scale.

---

## 3. Core conceptual model: five ascending layers

All of inFusion's value proposition rests on a strict layered semantic chain. This chain is the part an in-house tool **must replicate exactly**.

~~~text
┌─ Quality Attributes ────────────────────────────────────────    ┐
│  Understandability · Modifiability · Reusability · Testability  │
└───────────────┬──────────────────────────────────────────────   ┘
                │  the mapping (with the weights)
┌───────────────▼──────────────────────────────────────────────   ┐
│  Quality Model (Factor-Strategy)                                │
│  Principles → Rules → Heuristics                                │
└───────────────┬──────────────────────────────────────────────   ┘
                │  Detection Strategy
┌───────────────▼──────────────────────────────────────────────   ┐
│  Design Flaw (24 kinds)                                         │
│  e.g. God Class / Feature Envy / SAP Breaker / Cyclic Deps      │
└───────────────┬──────────────────────────────────────────────   ┘
                │  the thresholds of the measures
┌───────────────▼──────────────────────────────────────────────   ┐
│  Code Metrics (60+)                                             │
│  WMC · TCC · ATFD · FDP · LAA · NDD · HIT · IF · …              │
└───────────────┬──────────────────────────────────────────────   ┘
                │  the modelling
┌───────────────▼──────────────────────────────────────────────   ┐
│  the FAMIX intermediate model (a language-neutral OO model)     │
└───────────────────────────────────────────────────────────────  ┘
~~~

### 3.1 Semantics of each layer

**Metrics** — objective parameters derived directly from source code, for example LOC, a method's fan-in and fan-out, instability factor IF, number of abstract classes NOAC, number of classes NOC, the depth levels of function call chains. **Metrics themselves contain no judgement**, only facts.

**Design Flaw** — the "bad smells" corresponding to Fowler's *Refactoring* and Riel's *Object-Oriented Design Heuristics*. Each flaw is **a joint decision condition over a set of metrics**, for example God Class simultaneously requires "takes data from several unrelated classes" + "the sum of method cyclomatic complexity exceeds a threshold" + "cohesion below 1/3".

**Design Property** — the superordinate classification of flaws, an intermediate layer between "flaw" and "quality attribute". Chinese materials give 6 items: **size and complexity, encapsulation, coupling, cohesion, inheritance, testability**; other materials give 5 items (without Testing). The coexistence of both versions shows that this classification was adjusted during product evolution — an in-house implementation should make it a **configurable data-driven mapping rather than a hard-coded enumeration**.

**Quality Model** — focuses on "maintainability", decomposing quality into 4 quality attributes: **Understandability, Changeability, Reusability, Testability**. Note that inFusion explicitly discusses only **internal quality**, i.e. architecture and design quality, and does not involve external quality or process quality.

**QDI (Quality Deficit Index)** — see Chapter 8.

---

## 4. Factor-Strategy quality model and detection strategies

### 4.1 Definition of a Detection Strategy

The mechanism proposed by Marinescu in ICSM 2004 "Detection strategies: metrics-based rules for detecting design flaws", abstract quoted verbatim:

> "This work proposes a novel mechanism — called detection strategy — for formulating metrics-based rules that capture deviations from good design principles and heuristics, and defined such detection strategies for capturing around ten important flaws of object-oriented design found in the literature."

The complete structure of a "detection strategy" contains four elements:

| Element | Meaning | Example (God Class) |
|---|---|---|
| **Type of entity under analysis** | Class / method / package / module / subsystem | Class |
| **Metric preconditions** | The metrics taking part in the decision and their computation scope | WMC, TCC, ATFD, FDP |
| **Thresholds and combination logic** | The threshold of each metric + boolean combination (AND / OR / NOT) | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 |
| **Severity** | Degree of violation → impact | See Section 8.3 |

### 4.2 Why a "strategy" rather than a "rule"

Traditional tools (PMD, Checkstyle) write **single-metric threshold rules**: raise an alarm when LOC > 1000. The problem with this formulation is that multi-metric semantics are discarded and thresholds lack justification. The three improvements of the detection strategy:

1. Only a **multi-metric conjunction** expresses one design semantic (low cohesion ≠ god class; "accesses much external data" + "high complexity" must hold at the same time).
2. **Thresholds have a provenance**: the FEW = 5 and VERY_HIGH = 47 given by Lanza & Marinescu in *Object-Oriented Metrics in Practice* (Springer, 2006) come from statistical distributions over a large number of open-source projects, not from guesswork.
3. **Severity becomes continuous**: distinguishing "just over the line" from "grossly over the line" is the precondition for QDI being able to become a scalar.

### 4.3 Relationship with the Factor-Strategy model

Marinescu & Ratiu proposed in WCRE 2004 "Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model":

> "the novel Factor-Strategy model ... relates explicitly the quality of a design to its conformance with a set of essential principles, rules and heuristics. This model is based on a novel mechanism, called detection strategy, that raises the abstraction level in dealing with metrics."

Meaning of the names: **Factor** = quality factor (principle/rule/heuristic, such as DRY, LoD, SAP, single responsibility); **Strategy** = detection strategy (translating a Factor into a decidable condition). The bridge between the two is exactly the detection strategy.

### 4.4 Factor list (decidable design principles)

The rule base of an in-house tool should be organised as "Factor → Detection Strategy" rather than "Flaw → threshold". The Factors identifiable in the inFusion system, and their corresponding defects:

| Factor (principle) | Meaning | Corresponding defects |
|---|---|---|
| DRY (don't repeat yourself) | Uniqueness | Significant Internal / External / Sibling Duplication |
| LoD (Law of Demeter) | Minimal coupling, encapsulation boundary | Feature Envy, Message Chains, Intensive Coupling |
| SRP (single responsibility) | One abstraction, one responsibility | God Class, God Module, Schizophrenic Class / Module, Blob Class / Module |
| Encapsulation | Data and operations encapsulated together | Data Class, Data Module, Refused Parent Bequest, Underutilized Interface |
| SAP (stable abstraction principle) | Abstractness matches stability | SAP Breaker |
| SDP (stable dependency principle) | Dependencies flow towards the stable side | Unstable Dependencies |
| Acyclic | The dependency graph is acyclic | Cyclic Dependencies |
| High Cohesion / Low Coupling | High cohesion, low coupling | Feature Envy, Intensive Coupling, God Class |
| Proper Inheritance | Sensible inheritance relationships | Distorted Hierarchy, Tradition Breaker, Refused Parent Bequest |

---

## 5. Complete list of the 24 classes of design flaw

The following list and its numbering come from a third-party complete transcription of the inFusion product help documentation (inFusion Hydrogen, Version 1.8.0). All 24 entries correspond one to one, and they are the asset of **highest direct implementation value** in this research.

| # | Defect name | Level | Chinese name | Core criterion (implementable form) |
|---|---|---|---|---|
| 1 | Blob Class | Class | Bloated class | Large size + high cyclomatic complexity + deep nesting; usually several hundred LOC or more |
| 2 | Blob Module | Module | Bloated module | Same as Blob Class, but long parameter lists are normal in procedural languages, so the criterion differs slightly |
| 3 | Cyclic Dependencies | Subsystem/Package | Cyclic dependency | Find cycles on the dependency graph (Tarjan SCC / Johnson cycle enumeration) |
| 4 | Data Class | Class | Data class | Lightweight class + many getters/setters or public attributes + low complexity + frequently referenced |
| 5 | Data Clumps | Method | Data clump | The same group of parameters (3~4) recurs in many method signatures |
| 6 | Data Module | Module | Data module | Exposes too much data + implements too little itself + too low complexity |
| 7 | Distorted Hierarchy | Class | Distorted hierarchy | Inheritance too narrow/too deep (research points out that the human brain struggles to remember >6 levels) + overly fine layering |
| 8 | Feature Envy | Method | Feature envy | ATFD high ∧ LAA/LDA < 1/3 ∧ FDP few |
| 9 | God Class | Class | God class | CPFD many ∧ WOC > 65 ∧ TCC < 1/3 |
| 10 | God Module | Module | God module | Same as God Class (module granularity) |
| 11 | Intensive Coupling | Method | Intensive coupling | The method calls a large number of external methods, and those external methods concentrate in a few classes |
| 12 | Message Chains | Method | Message chain | The method consecutively accesses the data access interfaces (getter chains) of several classes |
| 13 | Refused Parent Bequest | Class | Refused parent bequest | The subclass does not use the members/methods provided by the parent class |
| 14 | SAP Breaker | Package/Class | Breaks the stable abstraction principle | The relation between abstractness A and stability I violates the main sequence |
| 15 | Schizophrenic Class | Class | Schizophrenic class | Low cohesion ∧ defines many interfaces ∧ used by different clients |
| 16 | Schizophrenic Module | Module | Schizophrenic module | Same as above (module granularity) |
| 17 | Shotgun Surgery | Method | Shotgun surgery | The "bottleneck method": high complexity + references many external methods + is called by many methods |
| 18 | Significant External Duplication | Package/System | Significant external duplication | Duplicated fragments across packages/modules |
| 19 | Significant Internal Duplication | Class/Module | Significant internal duplication | High duplication among the methods inside a class/module |
| 20 | Significant Sibling Duplication | Inheritance hierarchy | Significant sibling duplication | High duplication between sibling classes of the same inheritance hierarchy |
| 21 | Tradition Breaker | Class | Tradition breaker | The subclass overrides a parent method, or uses non-public inheritance |
| 22 | Underutilized Interface | Module | Underutilised interface | The interface/global functions are exposed outward but largely unused by other modules |
| 23 | Unnecessary Coupling | File | Unnecessary coupling | A dependency is introduced but not actually used (in the C++ case: unnecessary header files) |
| 24 | Unstable Dependencies | Subsystem | Unstable dependency | IF_A < IF_B, but A depends on B (the dependency flows towards the more unstable side) |

### 5.1 Organisation by level (the key point for implementation)

inFusion's defect view is presented **grouped by entity level**, which has direct reference value for the report structure of an in-house tool:

~~~text
Subsystem level (Subsystem) -> Cyclic Dependencies, Unstable Dependencies, SAP Breakers
File level      (File)        -> Unnecessary Coupling
Class level    (Class)       -> God Class, Data Class, Blob Class, Schizophrenic Class,
                         Refused Parent Bequest, Tradition Breaker, Distorted Hierarchy
Module level   (Module)      -> God Module, Data Module, Blob Module, Schizophrenic Module,
                         Underutilized Interface, Significant Sibling Duplication
Function level (Function)    -> Feature Envy, Data Clumps, Message Chains, Intensive Coupling,
                         Shotgun Surgery, Blob Operation,
                         Significant Internal / External Duplication
~~~

> Note: Underutilized Interface and Unnecessary Coupling mainly target C/C++ in the original documentation (global functions are exposed by default, header file inclusion); their Java equivalents are "an interface is exposed but no implementation uses it" and "an unused import". This is where an in-house Java tool **must redefine the semantics** — copying the C rules verbatim would produce a flood of false positives.

---

## 6. Precise forms of the key detection criteria

The following formulas come from Lanza & Marinescu's *Object-Oriented Metrics in Practice* and from a transcription of the inFusion help documentation; they are directly encodable.

### 6.1 God Class

The inFusion help documentation (v1.8.0) version:

| Metric | Meaning | Threshold |
|---|---|---|
| **CPFD** (Capsules Providing Foreign Data) | Obtains data from several **unrelated** classes (modules) | Several |
| **WOC** (Weighted Operation Count) | The sum of the cyclomatic complexity of all methods in the class | **> 65** |
| **TCC** (Tight Capsule Cohesion) | Number of directly related method pairs / total number of possible method pairs | **< 1/3** |

Only when all three hold **simultaneously** is it judged a god class.

The classic equivalent form of Lanza & Marinescu (adopted by both iPlasma and inFusion):

~~~text
GodClass(C) ⟺ WMC ≥ VERY_HIGH (47)
             ∧ ATFD > FEW (5)
             ∧ TCC < 1/3
~~~

> Two sets of thresholds coexisting (WOC>65 vs WMC≥47) shows that the vendor performed self-calibration. **An in-house implementation should externalise all thresholds as configuration items**, and provide two defaults: an "academic baseline" and a "project-adaptive" one.

### 6.2 Feature Envy

~~~text
FeatureEnvy(m) ⟺ FDP ≤ FEW (5)
               ∧ ATFD > FEW (5)
               ∧ LAA < 1/3
~~~

- **ATFD** (Access To Foreign Data): the number of **foreign attributes** accessed by the method (its own attributes excluded; different variants differ on whether "the same attribute accessed several times" is de-duplicated)
- **LAA / LDA** (Locality of Attribute Accesses / Locality of Data Accesses): the number of accesses to own attributes / the number of accesses to all attributes
- **FDP** (Foreign Data Providers): the number of **distinct classes** providing foreign data

The original text of Lanza & Marinescu emphasises: **the very same metric combination is applied with exactly the same rule in inFusion and in iPlasma** (threshold FEW=5).

### 6.3 Cohesion TCC / LCC

~~~text
TCC(C) = |{ (m1,m2) : m1 != m2, m1 and m2 are directly related }| / |{ (m1,m2) : m1 != m2 }|

directly related = the two methods access a common instance variable
LCC    = directly related = they share an instance variable or they call each other
denominator = the total number of the possible method pairs n(n-1)/2
~~~

> Source note on the formula: the LCOM series of Hitz & Montazeri gives this "graph-theoretic" cohesion definition; modern implementations (such as Qualimetrix's LCOM4) use **connected components** counting (LCOM4 = number of connected components, a value of 1 means high cohesion). Both scopes exist; an in-house tool should **support both and label the scope**, otherwise cross-tool comparison is meaningless.

### 6.4 Complexity and coupling

| Metric | Definition |
|---|---|
| **CYCLO** | 1 + the number of decision points (if / case / && / \|\| / catch / loop / ternary) |
| **WMC** | The sum of CYCLO over all methods of a class |
| **CBO** | The number of other types/classes it is coupled to |
| **NOM / NOA / NOPUBM** | Number of methods / number of attributes / number of public methods |
| **LOC** | The sum of the code lines of all methods within a class |

### 6.5 Inheritance-related

| Metric | Definition | inFusion industry-standard range |
|---|---|---|
| **DIT** | The depth of the inheritance tree | — |
| **NDD** | The number of direct subclasses (Number of Direct Descendants) | **0.2 ~ 0.6** (average inheritance width) |
| **HIT** | The height of the inheritance tree (averaged over several trees) | **0.1 ~ 0.3** (average inheritance depth) |

The direction of NDD/HIT is explicitly stated: **use inheritance sparingly; when using it, control depth and width**.

### 6.6 The architectural trio (SAP / SDP / acyclicity)

~~~text
Ce(P) = the number of the outgoing dependencies of the package P (it depends on others)
Ca(P) = the number of the incoming dependencies of the package P (others depend on it)
IF(P) = Ce / (Ce + Ca)          // the Instability Factor
A(P)  = the abstract types / all the types   // Abstractness
D(P)  = |A(P) + IF(P) - 1|       // the distance from the main sequence
~~~

- **SAP Breaker**: a stable package (low IF) should be abstract (high A), an unstable package should be concrete (low A). Violating the main sequence is reported.
- **Unstable Dependencies**: if package P depends on package Q and IF(P) < IF(Q) (the more stable P depends on the less stable Q), SDP is violated.
- **Cyclic Dependencies**: find cycles on the dependency graph at the **package/subsystem granularity**.

> The inFusion documentation words the Unstable Dependencies rule like this: "a subsystem whose value requires depending on a subsystem that is more stable than itself, **at least equally stable**, and violating this principle is an unstable dependency" — note "at least equally stable", i.e. IF(P) ≤ IF(Q) is a violation, while IF(P) < IF(Q) is a **strict violation**. The implementation must distinguish these two grades.

---

## 7. The metric system: Overview Pyramid

### 7.1 Structure

The Overview Pyramid (proposed by Lanza & Marinescu, built into inFusion) characterises a system from three angles: **size and complexity, coupling, inheritance**.

~~~text
                        NDD  (the average inheritance width)
                        HIT  (the average inheritance depth)
        ┌───────────────────────────────────      ┐
        │            NOP (the packages)           │
        │  ┌─────────────────────────────┐        │
        │  │        NOC (the classes)      │  │──→ NOM ──→ CALL (the calls / the fan-in)
        │  │  ┌───────────────────────┐  │  │                 FOUT (the called types / the fan-out)
        │  │  │    NOM (the methods)    │  │      │
        │  │  │  ┌─────────────────┐  │  │        │
        │  │  │  │   LOC (the lines) │  │         │
        │  │  │  │   CYCLO (the complexity) │  │  │
        │  │  │  └─────────────────┘  │  │        │
        │  │  └───────────────────────┘  │        │
        │  └─────────────────────────────┘        │
        └───────────────────────────────────      ┘
~~~

### 7.2 The ratios on the steps (slope values)

| Position | Ratio | Meaning |
|---|---|---|
| Left of NOP | NOC / NOP | Average number of classes per package (**package granularity**) |
| Left of NOC | NOM / NOC | Average number of methods per class (**class granularity**) |
| Left of NOM | LOC / NOM | Average number of lines per method (**method granularity**) |
| Left of LOC | CYCLO / LOC | Average cyclomatic complexity per line |
| Right of NOM | CALL / NOM | **Coupling density** (coupling intensity) |
| Right of NOM | FOUT / NOM | **Coupling dispersion** (coupling dispersion) |

### 7.3 Important details of the counting scope

- **CALL** (Number of Operation Calls) = the number of method calls, **several calls to the same called method within the same method are counted only once**.
- **FOUT** (Number of Called Classes) = the number of called classes, **calling several methods of the same class within the same method is counted only once**.

These two "de-duplication" scopes directly determine the values of coupling density/dispersion, and **must be replicated exactly**, otherwise the numbers cannot be compared with inFusion's.

### 7.4 Colour semantics

- **Red**: on the high side (above the upper bound of the industry-standard range)
- **Blue**: on the low side (below the lower bound)
- **Green**: normal (inside the range)

The industry-standard ranges come from "statistics over a large number of open-source projects". Two confirmed ones: **NDD 0.2–0.6, HIT 0.1–0.3**.

### 7.5 How to read it

> "The numbers indicate the ratios; the colors indicate where the ratios fit into the industry-standard ranges (derived from numerous open source projects). Each ratio is either green (close to average range), blue (close to low range), or red (close to high range)."

The key point is that **both the red and blue ends carry meaning**: a low NDD is not good (insufficient level of abstraction), and a high NDD is not good either (the inheritance tree is too wide). This is the common mistake an in-house tool must avoid when presenting indicators — **one must not mark "the higher the worse" only**.

## 8. The QDI computation model

### 8.1 Definition and formula

~~~text
the total QDI = Σ_over_flawTypes ( the number of the defects × the impact of that kind of defect )
the normalized QDI = 1000 × ( the total QDI / the total number of the lines of code )
~~~

- The total QDI is **proportional to the size of the system**; the absolute value itself does not indicate good or bad.
- The normalised QDI is **the weighted average per thousand lines**, it is the metric that is **comparable across projects**, and **the smaller the better**.

### 8.2 A worked example (from a real report screenshot)

| Item | Value |
|---|---|
| Total lines of code (including comments and blanks) | 116,895 |
| Total QDI | 24,634 |
| Normalised QDI | 210.7 |
| Number of God Class occurrences | 11 |
| Impact of a single God Class | 340 |
| Overall impact of God Class | 11 × 340 = 3,740 |

Check: 1000 × 24634 / 116895 = 210.72 ✓

### 8.3 The nature of the impact

The three columns in the interface are: **defect category | number of occurrences | impact of a single defect | overall impact**.

Therefore the aggregation unit of QDI is "the total impact of a certain class of defect", and the impact encodes two things at once:

1. The **severity** of that defect instance (by how much it exceeds the threshold)
2. The **weight** of that defect type in the quality model

The inFusion mapping table is described as "viewable inside inFusion, and also findable in the relevant publications" — that is, **the weight table is exportable from the product**. An in-house tool must model the weight table **explicitly as a configuration file** (see Section 12.8).

### 8.4 Two pitfalls that must be noted

1. **The LOC scope**: inFusion's LOC **includes comments and blank lines** (the original documentation explicitly points out "it arguably should not be so, but for some reason inFusion does not compute it that way"). This is a known scope bias, which makes the normalised QDI too small. An in-house tool should **output two denominators: LOC (including comments and blanks) and NLOC (effective code lines)**, and give the QDI for each.
2. **QDI is a scalar**: it compresses 24 defects of different semantics and different severity into one number, so it **is only suitable for trend tracking, not for locating problems**. The product interface therefore presents QDI side by side with the defect view, rather than letting QDI carry the interaction on its own.

---

## 9. The visualisation system

inFusion's visualisations fall into two categories, both of which are directly relevant to the design of an in-house tool's deliverables.

### 9.1 Polymetric views

A **multi-dimensional mapping + layout** method originating from the CodeCrawler / CodeCity school: entities are placed as nodes on a plane, with **several visual channels** — node size, colour, position — each encoding a different metric.

Available metrics (inFamix/FAMIX level, confirmed list):

- Class level: LOC, NOA (number of attributes), NOM (number of methods), NOPUBM (number of public methods), WMC, CBO
- Class-level ratios: LOC/NOM (average method length), WMC/LOC (average complexity per line)
- Package level: NOC (classes including those in sub-packages)

Reference implementation: <https://github.com/softvis/class-polymetrics> (a D3.js implementation, with an MSE parser grammar mse/mse.pegjs, generated by PEG.js).

### 9.2 CodeCity interoperability

inFusion has a built-in function to export MSE (Model Serialization Format), exporting the FAMIX model in a form consumable by CodeCity. This is **the direct benefit of FAMIX serving as an intermediate model**: any FAMIX-based downstream tool (CodeCity, polymetric views, external metric scripts) can reuse the same analysis result.

> The lesson for an in-house tool: **the analysis result should have a standard serialisation format decoupled from the tool's internal model**, so that visualisation, reporting, CI integration and third-party extensions all consume the same artefact instead of each recomputing it.

### 9.3 The three metric views of inCode (reference for the lightweight product form)

- **Package Map**: the distribution of classes within packages
- **Inheritance Map**: the class inheritance hierarchy
- **Class Map**: the internal structure of a class and its interactions with other classes

---

## 10. Reverse inference of inFusion's own implementation mechanism

> This chapter is an **inference** based on public material, with the strength of the evidence of each item marked.

### 10.1 The analysis pipeline (inference, high confidence)

~~~text
the source tree
  │  1. the language frontends: Java -> the JDT AST; C/C++ -> their own parsers
  ▼
the AST / the syntax tree
  │  2. the semantic resolution: the type bindings, the resolution of the inheritance, the binding of the call sites
  ▼
the FAMIX model (Type/Class/Method/Field/Attribute/Package
  │         + the Access/Call/Refer/Inheritance relations)
  │  3. the measure engine: 60+ measures, computed on the model (not on the syntax tree)
  ▼
the measure store (the value of every measure for every entity)
  │  4. the detection strategy engine: the boolean decision over several measures + the thresholds
  ▼
the instances of the design flaws (with the severity)
  │  5. the mapping of the quality model: a defect -> a design property -> a quality attribute (with the weights)
  ▼
the QDI (the total + the normalized) + the defect view + the measure pyramid + the polymorphism view
~~~

**Evidence**:

- The FAMIX step is directly confirmed by the CLI of inFamix (-lang / -path / -mse) and by the FAMIX/MSE ecosystem.
- "Metrics are computed on the model rather than on the syntax tree" is directly deduced from the design purpose of FAMIX being a language-agnostic model.
- The detection strategy and quality model steps are directly confirmed by the ICSM 2004 / WCRE 2004 papers and by the product's marketing text.

### 10.2 The FAMIX meta-model (confirmed structure)

FAMIX comes from the MOOSE reverse-engineering environment of the SCG lab at the University of Bern, and is a **language-agnostic object-oriented meta-model**.

Core entities:

- FAMIXType / FAMIXClass
- FAMIXBehaviouralEntity (base class), FAMIXMethod, FAMIXAttribute (fields)
- FAMIXStructuralEntity (base class)
- namespaces / packages

Core associations (from the explicit definitions in the MOOSE query documentation):

- FAMIXAttribute.parentType ← the type declaring the attribute (**containment** relation)
- FAMIXAccess.accessor (**source**: the behavioural entity initiating the access) → FAMIXAccess.variable (**target**: the accessed variable)
- FAMIXAccess is reachable bidirectionally from both sides, FAMIXBehaviouralEntity.accesses and FAMIXStructuralEntity.incomingAccesses

> This source / target / container triple semantics is the basis of the FAMIX query language. If an in-house tool adopts a similar lightweight intermediate model, it **must explicitly distinguish the three kinds of edges "access" (Access), "call" (Call) and "reference" (Refer)** — because ATFD / FDP / LAA / TCC / FANIN / FANOUT all depend on that distinction. This is the place in the whole implementation that is easiest to get wrong and hardest to repair afterwards.

### 10.3 The problems exposed by third-party evaluation (confirmed)

The paper "On the evaluation of code smells and detection tools" (JSERD) compares the behaviour of **inFusion, JDeodorant, PMD and JSpIRIT** on God Class, God Method and Feature Envy:

> "On MobileMedia, for instance, the average recall varies from **0 to 58%** and the average precision from **0 to 100%**, while for Health Watcher the variations are 0 to 100% and 0 to 85%, respectively. The overall agreement between tools varies from 83 to 98%."

**This is the most important negative piece of evidence in this research**: even for a commercially available tool backed by academic work, metrics-based rules with fixed thresholds exhibit precision/recall swinging from 0 to 100% across different projects.

Root cause analysis (inference, high confidence):

1. The thresholds come from **cross-project statistical baselines**, and are unrelated to the domain, size or style of the project under analysis.
2. Concepts such as "god class" **have no single ground truth** — the decision rules of different tools are inherently different; the 83~98% agreement between tools is high only in the sense of "not wildly different".
3. The **absolute value of QDI is therefore not comparable across projects** (only the vertical trend within the same project is reliable).

**The countermeasures of an in-house tool must be implemented at the architectural level** (see Section 12.10 "Threshold baseline engineering").

---

## 11. Evidence strength and known blind spots

| Conclusion | Evidence strength | Explanation |
|---|---|---|
| The names, numbering and level attribution of the 24 classes of design flaw | **High** | Three independent Chinese transcriptions corroborate each other, and they state the source is the inFusion help documentation v1.8.0 |
| The God Class criterion (WOC>65 ∧ TCC<1/3 ∧ CPFD) | **High** | Help documentation transcription + bidirectional confirmation by the Lanza&Marinescu classic form |
| The Feature Envy criterion (FDP≤5 ∧ ATFD>5 ∧ LAA<1/3) | **High** | Help documentation transcription + an independent technical blog stating explicitly that "iPlasma and inFusion adopt the above rule" |
| The IF formula of Unstable Dependencies | **High** | The help documentation states in so many words IF = Ce / (Ce + Ca) |
| The QDI formula and the 210.7 worked example | **High** | Two independent sources give the same worked example and the numbers are self-consistent |
| The structure of the metrics pyramid and the CALL/FOUT de-duplication scope | **High** | Two independent sources agree |
| NDD 0.2–0.6, HIT 0.1–0.3 | **High** | Two independent sources agree |
| 4 quality attributes, 5 or 6 design properties | **Medium** | The sources disagree on 5 vs 6 items |
| The **specific numeric thresholds** of each defect (Blob, Data Class, Refused Parent Bequest, Shotgun Surgery, the Duplication series, etc.) | **Low** | In the original help documentation these thresholds are given as **screenshot images**, so the mirror sites cannot extract text |
| The **weight table** of defect → design property → quality attribute and the internal formula of impact | **Low** | Explicitly kept inside the commercial product, never published |
| inFusion's internal implementation (module division, language front-end selection, whether JDT is used) | **Inference** | Inferred from the FAMIX ecosystem and industry practice |

**Action recommendation for the in-house team**: the "low" and "inference" items above are precisely the **differentiation opportunity** of an in-house tool versus the commercial product — making this table public, transparent and configurable is itself product value.

## 12. The in-house Java architecture analysis tool: detailed implementation plan

### 12.1 Positioning and differentiation

Do not build "another PMD", and do not try to replicate inFusion's UI 1:1. The recommended positioning:

> **A Java-oriented design quality analysis engine with architecture as its main thread**:
>
> 1. Inherit inFusion's **three-stage reasoning architecture** (metrics → detection strategies → quality conclusions), but
> 2. Make the thresholds **adaptive** (project baseline + quantiles + learnable) rather than fixed empirical values;
> 3. Make the detection rules **externalisable, auditable and customisable by the team** (YAML/DSL);
> 4. Make the architectural layer (module/package graph, layering rules, architecture conformance) a first-class citizen rather than a subsidiary view;
> 5. The conclusions **must be drill-down**: every defect gives the concrete metric values that triggered it and the threshold decision process.

### 12.2 Overall architecture (layering + one-way data flow)

~~~text
┌──────────────────────────────────────────────────────────────────                             ┐
│ L7  delivery     the CLI · the Maven/Gradle plugin · the CI gate · the HTML/JSON report       │
├──────────────────────────────────────────────────────────────────                             ┤
│ L6  presentation  the measure pyramid · the dependency graph · the polymorphism view          │
├──────────────────────────────────────────────────────────────────                             ┤
│ L5  aggregation   the quality model mapping · the weights · the QDI · the trend baseline      │
├──────────────────────────────────────────────────────────────────                             ┤
│ L4  decision      the detection strategy engine (the thresholds · the boolean · the severity) │
│                  the rule store (an external YAML · versioned · reviewable)                   │
├──────────────────────────────────────────────────────────────────                             ┤
│ L3  measures      the measure calculators (60+) · the cache · the incremental recomputation   │
├──────────────────────────────────────────────────────────────────                             ┤
│ L2  model         the FAMIX style model (language-neutral) · the index · the graph structure  │
├──────────────────────────────────────────────────────────────────                             ┤
│ L1  parsing       the parsing of the sources (JavaParser/JDT) · the symbols · the bytecode    │
└──────────────────────────────────────────────────────────────────                             ┘
~~~

**Key design constraints (each one comes directly from inFusion's experience):**

| Constraint | Reason |
|---|---|
| L1 is only responsible for "building the model" and **makes no decision at all** | Switching the front-end (JavaParser→JDT) does not affect the upper layers; multiple languages can reuse L2–L6 |
| The L2 model must be **language-agnostic** (no concrete types such as JavaClass appear) | This is the foundation of inFusion's support for C/C++/Java, and also the precondition for supporting Kotlin/Scala in future |
| L2 must distinguish the **four kinds of edges ACCESS / CALL / REFER / INHERIT** | ATFD/FDP/LAA/TCC/FANIN/FANOUT all depend on this distinction (Section 10.2) |
| L3 depends only on the **interface** of L2, not on the concrete implementation | Test doubles can be used; metrics can be unit-tested |
| L4 rules **must not be hard-coded in the code**, they must be externalised | Thresholds must be adjustable per project, reviewable in code review, and evolvable |
| The L5 weight table is **explicitly configured**, not hard-coded | inFusion hides the weights inside the product, which is its unauditable aspect |
| L2–L6 all consume the same model snapshot **read-only** | It allows reuse across several analyses and avoids repeated parsing |

### 12.3 The core data model (L2)

~~~java
package io.github.maijunsec.archanalyzer.model;

/** The root of the language-neutral model. */
public final class SystemModel {
    private final String name;
    private final List<TypeNode> types;
    private final List<PackageNode> packages;
    private final List<Relation> relations;   // the four kinds of edge live here
    private final Index index;                // the index by the FQN, by the simple name and by the kind of relation

    public Optional<TypeNode> typeByFqn(String fqn);
    public List<TypeNode> types();
    public List<Relation> relationsFrom(ModelEntity e, RelationKind kind);
    public List<PackageNode> packages();
}

/** A language-neutral model entity. */
public sealed interface ModelEntity
        permits TypeNode, PackageNode, BehaviouralNode, StructuralNode {
    String fqn();
    String simpleName();
    PackageNode owningPackage();
    String sourceFile();
    int startLine();
    int endLine();
}

/** A type: a class, an interface, an enum, an annotation, a record. */
public final class TypeNode implements ModelEntity {
    private final String fqn;
    private final TypeKind kind;        // CLASS, INTERFACE, ENUM, ANNOTATION, RECORD
    private final boolean isAbstract;
    private final List<BehaviouralNode> members = new ArrayList<>();
    private final List<StructuralNode> fields = new ArrayList<>();
    private final List<TypeNode> superTypes = new ArrayList<>();
    private final List<TypeNode> subTypes   = new ArrayList<>();
    private final PackageNode owner;
}

/** A behavioural entity: a method, a constructor. */
public final class BehaviouralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final int cyclomaticComplexity;
    private final int loc, nloc;
    private final Set<String> accessesOwnFields     = new HashSet<>();
    private final Set<String> accessesForeignFields = new HashSet<>();
    private final Set<String> calledMethods = new HashSet<>();
    private final Set<String> calledTypes   = new HashSet<>();
    private final List<String> parameterTypes;
}

/** A structural entity: a field, an attribute. */
public final class StructuralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final boolean isStatic;
    private final Set<String> accessors = new HashSet<>();   // the methods that access it
}

/** A package node (the carrier of the architecture layer). */
public final class PackageNode implements ModelEntity {
    private final String fqn;
    private final PackageNode parent;
    private final List<PackageNode> children = new ArrayList<>();
    private final List<TypeNode> directTypes = new ArrayList<>();
    private final Map<PackageNode, Set<PackageNode>> outgoing = new HashMap<>();
    private final Map<PackageNode, Set<PackageNode>> incoming = new HashMap<>();
}

/** A relation edge: the four kinds have to stay strictly apart. */
public enum RelationKind { ACCESS, CALL, REFER, INHERIT }

public record Relation(RelationKind kind, ModelEntity source, ModelEntity target) { }
~~~

> **The choice of granularity for architecture analysis** is the most critical product decision of this tool. It is recommended to support **two levels of view**:
>
> - **Package view**: Java packages (derived from the source directories)
> - **Module view**: Maven/Gradle modules (derived from the build files), modelled as **first-class concepts**
>
> Cross-module dependencies are where the real architecture battleground lies; analysing by package alone would miss the real boundary erosion.

### 12.4 Implementation of the L1 parsing layer

**Comparison of technology choices:**

| Option | Advantages | Disadvantages | Recommendation |
|---|---|---|---|
| **JavaParser** (javaparser-core + symbol-solver) | Pure Java, no OSGi, modern API, simple Maven coordinates | Occasional deviations in edge cases of generics/complex type binding | ✅ **Default recommendation** |
| **Eclipse JDT** (org.eclipse.jdt.core) | Most authoritative Java semantics, consistent with the IDE | Heavy OSGi dependency, cumbersome to configure on the command line | Use as an **optional back-end** (--backend=jdt) to validate JavaParser deviations |
| **ClassGraph** (bytecode) | Extremely fast, no source needed, extremely accurate dependency relations | Cannot obtain method bodies, so TCC/ATFD/LAA cannot be computed | Use as a **supplementary/validation source for the dependency graph** |
| **ASM** | Fastest, zero dependencies | Bytecode only | Only if extreme performance scenarios require it |

**The recommended hybrid strategy (the most robust in engineering terms):**

~~~text
the sources (JavaParser + SymbolSolver)
   │  -> the types, the inheritance, the members, the method bodies, the AST
   ▼
the FAMIX model -- the measures / the design flaws
   ▲
   │  (optional) the bytecode (ClassGraph)
   └─→ the cross-check of the dependencies (it finds the dynamic references and the reflections the sources do not show)
~~~

**Key implementation points of the parser:**

~~~java
public interface SourceFrontend {
    SystemModel parse(ParseRequest request);
}

public record ParseRequest(
    List<Path> sourceRoots,
    List<Path> classpath,
    Path moduleDescriptor,    // pom.xml / build.gradle, for the module view
    Set<String> excludes,
    int maxProblems
) { }

public final class JavaParserFrontend implements SourceFrontend {

    private final SymbolSolver solver;

    public JavaParserFrontend(JavaSymbolSolverConfig config) {
        this.solver = SymbolSolver.newInstance(config);
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        ParserConfiguration cfg = new ParserConfiguration()
                .setSymbolResolver(solver)
                .setLanguageLevel(LanguageLevel.JAVA_21)
                .setAttributeComments(false);

        SourceRoot root = new SourceRoot(cfg);
        request.sourceRoots().forEach(root::add);
        ParseResult<CompilationUnit> result = root.parse();

        // the compilation errors are collected but the processing goes on - the architecture analysis must not fail as a whole because a few files do not compile
        result.getProblems().stream()
              .filter(p -> p.getSeverity() == ERROR)
              .limit(50)
              .forEach(p -> log.warn("parse problem: {}", p.getMessage()));

        ModelBuilder builder = new ModelBuilder();
        result.getResult().orElseThrow().forEach(cu -> builder.visit(cu));
        return builder.build();
    }
}
~~~

**The key responsibilities of ModelBuilder** (translating the AST into the L2 model, the stage where errors are most easily made):

~~~java
final class ModelBuilder {
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final List<Relation> relations = new ArrayList<>();

    SystemModel build() {
        // 1. the first pass: the type skeleton (so that a superclass or an interface exists before its children)
        // 2. the second pass: the members (the methods and the fields)
        // 3. the third pass: the relations (the inheritance, the calls, the accesses, the references)
        //    - it has to be a pass of its own, otherwise the forward references are lost
    }
}
~~~

**The concrete rules for relation extraction (these directly decide whether all subsequent metrics are correct):**

~~~java
// the ACCESS edges: the difference between "it accesses its own field" and "it accesses a foreign field"
// - this is the root of the correctness of the ATFD, of the LAA and of the TCC
if (fieldAccess.getScope() instanceof ThisExpr
        || isFieldOfEnclosingClass(fieldAccess, currentType)) {
    method.accessesOwnFields().add(fieldName);
} else {
    method.accessesForeignFields().add(fieldName);
    relations.add(new Relation(ACCESS, method, fieldNode));
}

// the CALL edges: they are bound to the type the called method lives in
Optional<ResolvedMethodDeclaration> target = methodCall.resolve();
if (target.isPresent()) {
    String targetFqn = target.get().getQualifiedName();
    method.calledMethods().add(targetFqn);
    method.calledTypes().add(enclosingTypeOf(targetFqn));
    relations.add(new Relation(CALL, method, behaviourNodeOf(targetFqn)));
} else {
    // it cannot be resolved (a dynamic dispatch, a reflection, a missing dependency) -> it goes into the unresolved set,
    // it must not be dropped silently: this is an important measure of the resolution completeness and it has to be disclosed in the report
    unresolvedCalls.add(methodCall.getNameAsString());
}

// the INHERIT edges
for (ClassOrInterfaceType t : classDecl.getExtendedTypes()) {
    types.get(fqnOf(t)).ifPresent(p ->
        relations.add(new Relation(INHERIT, currentType, p)));
}
~~~

> **A "parse completeness" metric must be established**: parse success rate = number of bound calls / total call sites, the list of unresolved types, the ignored packages. inFusion does not expose this dimension publicly, but it is the key to establishing trust for an in-house tool — users need to know how complete the model the conclusions are based on.

### 12.5 Implementation of the L3 metrics layer

~~~java
public interface MetricCalculator<E extends ModelEntity, T extends Number> {
    String id();                 // "ATFD", "TCC", "WMC" ...
    MetricScope scope();         // CLASS, METHOD, PACKAGE, MODULE, SYSTEM
    T compute(E entity, MetricContext ctx);
}

/** An index that is built once, so that there is no O(n^2). */
public final class MetricContext {
    private final Map<ModelEntity, Map<String, Number>> cache = new IdentityHashMap<>();
    private final Map<String, List<TypeNode>> bySimpleName;
    private final Map<TypeNode, List<BehaviouralNode>> methodsByType;
    private final Map<TypeNode, List<StructuralNode>> fieldsByType;
    private final Map<TypeNode, TypeNode> superTypeOf;      // the transitive closure
    private final Map<TypeNode, List<TypeNode>> directSubTypes;

    public <E extends ModelEntity, T extends Number> T cached(
            E e, String metricId, Supplier<T> supplier) {
        return (T) cache.computeIfAbsent(e, k -> new HashMap<>())
                        .computeIfAbsent(metricId, id -> supplier.get());
    }
}

/** TCC: the number of the directly related method pairs / the number of the possible method pairs. Directly related = they share an instance variable. */
public final class TccCalculator implements MetricCalculator<TypeNode, Double> {
    @Override public String id() { return "TCC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }

    @Override
    public Double compute(TypeNode type, MetricContext ctx) {
        List<BehaviouralNode> methods = instanceMethods(type);  // the static methods and the constructors are left out
        int n = methods.size();
        if (n < 2) return 1.0;                       // the convention: fewer than two methods counts as fully cohesive
        int related = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (!Collections.disjoint(
                        methods.get(i).accessesOwnFields(),
                        methods.get(j).accessesOwnFields())) {
                    related++;
                }
            }
        }
        return (double) related / (n * (n - 1) / 2);
    }
}

/** ATFD: the number of the foreign attributes that are accessed. */
public final class AtfdCalculator implements MetricCalculator<BehaviouralNode, Integer> {
    @Override public String id() { return "ATFD"; }
    @Override public MetricScope scope() { return MetricScope.METHOD; }

    @Override
    public Integer compute(BehaviouralNode method, MetricContext ctx) {
        Set<String> foreign = method.accessesForeignFields();
        // the definition has to stay the one of the rule store, see section 12.10
        return foreign.size();
    }
}

/** WMC: the sum of the CYCLO of all the methods of the class. */
public final class WmcCalculator implements MetricCalculator<TypeNode, Integer> {
    @Override public String id() { return "WMC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }
    @Override public Integer compute(TypeNode type, MetricContext ctx) {
        return type.members().stream()
                   .mapToInt(BehaviouralNode::cyclomaticComplexity)
                   .sum();
    }
}

/** IF (the Instability Factor) = Ce / (Ca + Ce). */
public final class InstabilityCalculator
        implements MetricCalculator<PackageNode, Double> {
    @Override public String id() { return "IF"; }
    @Override public MetricScope scope() { return MetricScope.PACKAGE; }

    @Override
    public Double compute(PackageNode pkg, MetricContext ctx) {
        int ce = pkg.outgoing().size();     // the outgoing dependencies
        int ca = pkg.incoming().size();     // the incoming dependencies
        int total = ca + ce;
        return total == 0 ? 0.0 : (double) ce / total;
    }
}
~~~

**The computation of CYCLO** (it must be made clear which decision points are counted — this directly affects every decision that depends on CYCLO):

~~~java
public final class CyclomaticComplexityVisitor extends VoidVisitorAdapter<Void> {

    private int complexity = 1;   // the baseline of 1

    @Override public void visit(IfStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForEachStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(WhileStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(DoStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(SwitchStmt n, Void arg) {
        complexity += n.getEntries().size();     // note: the definition in the fall-through case
        super.visit(n, arg);
    }
    @Override public void visit(ConditionalExpr n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(BinaryExpr n, Void arg) {
        if (n.getOperator() == BinaryExpr.Operator.AND
         || n.getOperator() == BinaryExpr.Operator.OR) {
            complexity++;                          // a short circuit operator counts once each
        }
        super.visit(n, arg);
    }
    @Override public void visit(CatchClause n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(TryStmt n, Void arg) { complexity++; super.visit(n, arg); }
}
~~~

**The metrics pyramid ratios**: not computed separately, but derived directly from the atomic metrics, guaranteeing consistency.

~~~java
public final class PyramidMetrics {
    public static final double classesPerPackage(long nop, long noc) {
        return nop == 0 ? 0 : (double) noc / nop;
    }
    public static final double methodsPerClass(long noc, long nom) {
        return noc == 0 ? 0 : (double) nom / noc;
    }
    public static final double locPerMethod(long nom, long loc) {
        return nom == 0 ? 0 : (double) loc / nom;
    }
    public static final double complexityDensity(long loc, long cyclo) {
        return loc == 0 ? 0 : (double) cyclo / loc;
    }
    public static final double couplingIntensity(long nom, long call) {
        return nom == 0 ? 0 : (double) call / nom;
    }
    public static final double couplingDispersion(long nom, long fout) {
        return nom == 0 ? 0 : (double) fout / nom;
    }
}
~~~

> **The de-duplication scope of CALL / FOUT must replicate inFusion**: CALL = several calls to the same called method within one method are counted only once; FOUT = calling several methods of the same class within one method is counted only once. Therefore CALL/FOUT should be aggregated and de-duplicated at the **method level** first and only then summed upwards — the number of call sites must not be accumulated directly.

### 12.6 Implementation of the L4 detection strategy engine (the core differentiation module)

**Design goal: the rules are entirely external, reviewable and tunable; the engine only evaluates.**

**Rule file format (YAML):**

~~~yaml
version: 1
strategy: god-class
flawId: GOD_CLASS
name: God Class
scope: CLASS
designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
qualityAttributes: [MAINTAINABILITY]
refactoringAdvice: Split the responsibilities, extract the inner classes (Extract Class) and move the unrelated data accesses out
severity:
  weight: 1.0            # the weight of that kind of defect in the quality model
  bands:                 # the grading of the severity: continuous, not boolean
    - { when: "wmc >= 47 and atfd > 5 and tcc < 0.333", severity: MEDIUM }
    - { when: "wmc >= 100 and atfd > 10 and tcc < 0.2", severity: HIGH }
    - { when: "wmc >= 200 and atfd > 20 and tcc < 0.1", severity: CRITICAL }
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"      # 47
    - "atfd > ${threshold.few}"            # 5
    - "tcc < ${threshold.tightCohesion}"  # 0.333
  baseline: ACADEMIC        # ACADEMIC | PROJECT_ADAPTIVE
~~~

**The thresholds are externalised into a separate baseline file:**

~~~yaml
# baselines/academic.yml -- a replica of Lanza & Marinescu and of the inFusion help documentation
FEW: 5
VERY_HIGH: 47
TIGHT_COHESION: 1.0/3
WOC_GOD_CLASS: 65
ATFD_FEATURE_ENVY: 5
LAA_FEATURE_ENVY: 1.0/3
CYCLOMATIC_HIGH: 10
LOC_BLOB_CLASS: 1000
DEPTH_HIERARCHY_MAX: 6
ND_RANGE: [0.2, 0.6]
HIT_RANGE: [0.1, 0.3]
~~~

**The expression evaluator** (do not use a scripting engine; safety and portability are both better this way):

~~~java
public interface ConditionEvaluator {
    boolean evaluate(Expression expr, EvaluationContext ctx);
    double  evaluateNumeric(Expression expr, EvaluationContext ctx);
}

public final class MetricExpressionParser implements ConditionEvaluator {
    // a recursive descent parser -> the AST -> the evaluation
    // it supports: the name of a measure, a ${baseline.ref} reference, a numeric or a boolean literal,
    //       the comparisons (>,>=,<,<=,==,!=), the logic (all/any/not), the parentheses
    // the name of a measure is read from the EvaluationContext when it is evaluated; a name that is not registered -> an error, not a silent 0
}
~~~

**The continuous design of the severity grading** — this is the point where the in-house tool improves on inFusion. inFusion's impact is a black box; an in-house tool should provide an **explainable** severity:

~~~java
public record FlawInstance(
    String flawId,
    String name,
    ModelEntity entity,
    String location,       // the file and the line
    Severity severity,
    double score,          // the continuous severity, used for the QDI aggregation
    Map<String, Object> evidence,  // the actual values of the measures that triggered it
    List<RuleDecision> trace,      // the decision (the truth of every condition and its actual value)
    String advice
) { }

public record RuleDecision(
    String condition,
    boolean passed,
    String actualValue,
    String threshold
) { }
~~~

> The trace field is extremely important: it allows every warning to answer "why am I being reported". This is the key to turning "unexplainable metric alarms" into "auditable architectural verdicts", and also the precondition for a CI gate being accepted by the team.

**The main flow of the engine:**

~~~java
public final class DetectionEngine {
    private final RuleRegistry registry;
    private final MetricContext ctx;

    public List<FlawInstance> detect(SystemModel model) {
        List<FlawInstance> results = new ArrayList<>();
        for (Rule rule : registry.rules()) {
            for (ModelEntity entity : model.entitiesOfScope(rule.scope())) {
                EvaluationContext ec = EvaluationContext.of(entity, ctx, baseline);
                if (!rule.condition().test(ec)) continue;
                double score = rule.severityModel().score(ec);
                results.add(FlawInstance.from(rule, entity, ec, score));
            }
        }
        return results;
    }
}
~~~

### 12.7 Implementation mapping of the 24 classes of defect in the Java context

This is **the most important point of difference between the in-house tool and inFusion** — the C rules must not be copied as they are; the Java semantics must be redefined.

| # | Defect | Key points of the Java implementation | Source of the threshold |
|---|---|---|---|
| 3 | Cyclic Dependencies | Find cycles on the **package graph** and on the **module graph** separately (Tarjan SCC; report when the SCC size > 1 or there is a self-loop) | Structural decision, no threshold |
| 24 | Unstable Dependencies | Compare IF: violating it means the depending side has IF ≤ the depended-upon side; distinguish "violation" (>) from "severe violation"(>>) | Structural decision |
| 14 | SAP Breaker | Compute A and IF, decide abs(A + IF − 1) > tol and the direction is wrong (stable yet concrete / unstable yet abstract) | tol configurable, default 0.3 |
| 4 | Data Class | getter+setter ≥ threshold ∧ number of business-logic methods ≈ 0 ∧ high number of references | Must be defined by us (PMD uses 3 getters) |
| 5 | Data Clumps | Do **frequent itemset mining** over the parameters of all methods (support ≥ 3, itemset size 2~4) | Support threshold |
| 6 | Data Module | There is no module concept in Java → **mapped to "a package with only constants/static fields and no behaviour"** | Self-defined |
| 7 | Distorted Hierarchy | Inheritance depth > 6 **or** the number of subclasses of some class > threshold | The 6 levels have a research basis |
| 8 | Feature Envy | FDP ≤ 5 ∧ ATFD > 5 ∧ LAA < 1/3 (**note that the LAA count must include indirect accesses through getters**) | Lanza&Marinescu |
| 9 | God Class | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 | Lanza&Marinescu |
| 11 | Intensive Coupling | The number of external types called by the method > threshold ∧ concentrated in a few types | Self-defined |
| 12 | Message Chains | Resolve getter chains along the call chain, chain length > 3 | Self-defined |
| 13 | Refused Parent Bequest | Among the parent methods inherited by the subclass, the proportion that is **neither used nor overridden** > threshold | Self-defined |
| 15 | Schizophrenic Class | Low cohesion ∧ number of implemented interfaces > threshold ∧ referenced by several different packages | Self-defined |
| 17 | Shotgun Surgery | Bottleneck method: number of callers > threshold ∧ number of external methods called > threshold ∧ CYCLO > threshold | Self-defined |
| 18/19/20 | The three types of Duplication | Internal (within the same type) / External (across packages) / Sibling (same parent class) | Clone detection must be implemented |
| 21 | Tradition Breaker | The subclass overrides a parent method and the parent method is not abstract | Self-defined |
| 22 | Underutilized Interface | The interface has **no implementation class used** within the project (Java-ised: from "global functions are exposed" to "the interface has no consumer") | Must be redefined |
| 23 | Unnecessary Coupling | **Unused imports** (Java-ised: from "unused header files" to "unused imports") | Direct correspondence, zero cost |
| 1/2/10/16 | Blob/God Module/Schizophrenic Module | A Java module = a Maven module; aggregate classes/methods per module and then apply the class-level rules | **All four of them are implemented at the granularity of the package** - the module of inFusion is read as the package of the model, and `GOD_MODULE`, `BLOB_MODULE`, `DATA_MODULE` and `SCHIZOPHRENIC_MODULE` read the size, the data, the behaviour and the dependencies of that package (D217) |
| — | **Blob Operation** | Method CYCLO > threshold ∧ LOC > threshold | Self-defined |

**Implementation advice for clone detection** (the basis of the three types of Duplication):

~~~text
1. the normalisation: the comments, the blank space and the names of the variables are unified -> a stream of tokens
2. the fingerprint: a sliding window over the stream of tokens (50 tokens, say) -> SimHash / MinHash
3. the clustering: the buckets of LSH + the filtering by similarity
4. the classification:
   - the two fragments belong to one type -> Internal Duplication
   - they belong to different types but to the same package -> External Duplication
   - they belong to different types and they have a common supertype -> Sibling Duplication
~~~

**The reading of "external" is declared by this tool.** The summary table of this section
(the row 18) gives the scope *Package/System* and the content *duplicated fragments across
packages/modules*, while the classification above writes *different types but to the same
package*. The two do not agree, and the gap list writes the row down as **B10**. **This tool
follows the summary table**: the rule `SIGNIFICANT_EXTERNAL_DUPLICATION` reads
`dup_lines_package >= 10`, and the measure `DUP_LINES_PACKAGE` counts the code lines of a
package that lie in a block that **another package** writes as well. The deviation is
declared in the Metric Definitions, section 10 (the row 20).

For a large scale it is recommended to do type-level preprocessing first (skip generated code, skip test code), and to chunk large files.

### 12.8 The L5 quality model and QDI

**The mapping table of defect → design property → quality attribute (externalised configuration):**

~~~yaml
# quality-model.yml
designProperties:
  SIZE_COMPLEXITY:
    label: Size and complexity
    qualityAttributes: [UNDERSTANDABILITY, MAINTAINABILITY]
  ENCAPSULATION:
    label: Encapsulation
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COUPLING:
    label: Coupling
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COHESION:
    label: Cohesion
    qualityAttributes: [MAINTAINABILITY, UNDERSTANDABILITY]
  HIERARCHIES:
    label: Hierarchies
    qualityAttributes: [REUSABILITY, MAINTAINABILITY]
  TESTABILITY:
    label: Testability
    qualityAttributes: [TESTABILITY, UNDERSTANDABILITY]

qualityAttributes:
  UNDERSTANDABILITY: { label: Understandability, weight: 0.20 }
  MAINTAINABILITY:  { label: Maintainability, weight: 0.40 }
  REUSABILITY:     { label: Reusability, weight: 0.25 }
  TESTABILITY:     { label: Testability, weight: 0.15 }

flawWeights:                # the weight of every kind of defect in the QDI
  GOD_CLASS: 1.0
  DATA_CLASS: 0.6
  CYCLIC_DEPENDENCIES: 1.2   # a defect of the architecture layer weighs more
  SAP_BREAKER: 1.0
  UNSTABLE_DEPENDENCIES: 0.8
  REFUSED_PARENT_BEQUEST: 0.5
~~~

**QDI computation:**

~~~java
public final class QdiCalculator {

    public record QdiResult(
        double total,
        double normalizedPerKloc,
        double normalizedPerKlocEffective,
        Map<String, Double> byFlawType,
        Map<String, Double> byDesignProperty,
        Map<String, Double> byQualityAttribute
    ) { }

    public QdiResult compute(SystemModel model, List<FlawInstance> flaws,
                             long locIncludingComments, long effectiveLoc) {
        // 1. the instances of a defect -> the aggregation by the kind of defect (Σ the number of the times × the impact)
        Map<String, Double> byFlaw = new LinkedHashMap<>();
        for (FlawInstance f : flaws) {
            double w = flawWeight(f.flawId());
            byFlaw.merge(f.flawId(), f.score() * w, Double::sum);
        }
        double total = byFlaw.values().stream().mapToDouble(Double::doubleValue).sum();

        // 2. the kind of the defect -> the design property -> the quality attribute, weighted step by step
        Map<String, Double> byProperty = aggregateBy(byFlaw, flaw -> propertyOf(flaw.flawId()));
        Map<String, Double> byAttribute = aggregateBy(byProperty, property -> attributesOf(property));

        // 3. the normalisation: both definitions of LOC are written out
        double norm = locIncludingComments == 0 ? 0
                    : 1000.0 * total / locIncludingComments;
        double normEff = effectiveLoc == 0 ? 0
                    : 1000.0 * total / effectiveLoc;
        return new QdiResult(total, norm, normEff, byFlaw, byProperty, byAttribute);
    }
}
~~~

**The correct use of QDI (this must be spelled out in the reports and documentation):**

- ✅ Used for **trend tracking across versions of the same project** (a falling QDI = improved design quality)
- ✅ Used for **rough comparison between projects under the same baseline** (the same baseline is required)
- ❌ Not used for comparison across languages/domains
- ❌ Not used as the sole gate metric — **a rising QDI is not necessarily bad** (e.g. code growth caused by a new feature), it must be read together with the defect details

### 12.9 Architecture-level analysis (the main battleground of this tool)

inFusion places architecture analysis inside the "subsystem-level defects" (cyclic dependencies, unstable dependencies, SAP Breaker). An in-house tool should upgrade it into an **independent first-class module**.

#### 12.9.1 Building the dependency graph

~~~java
public final class DependencyGraphBuilder {

    public Graph<PackageNode> build(SystemModel model, RelationFilter filter) {
        Graph<PackageNode> g = GraphBuilder.directed().build();
        for (PackageNode p : model.packages()) {
            g.addNode(p);
        }
        for (Relation r : model.relations()) {
            if (!filter.accepts(r)) continue;
            PackageNode from = r.source().owningPackage();
            PackageNode to   = r.target().owningPackage();
            if (from == null || to == null || from.equals(to)) continue;
            g.addEdge(from, to);
        }
        return g;
    }
}
~~~

> The edge type decides whether it counts towards coupling: INHERIT → counted (inheritance is coupling too); CALL / ACCESS / REFER → counted; edges internal to the same package → ignored.

#### 12.9.2 Cyclic dependency detection

~~~java
public final class CycleDetector {
    /** Tarjan SCC: one traversal gives all the strongly connected components. */
    public List<List<PackageNode>> stronglyConnectedComponents(Graph<PackageNode> g) { ... }

    /** The smallest cycle is extracted (the algorithm of Johnson) so that a readable path of the cycle can be given. */
    public List<List<PackageNode>> minimalCycles(Graph<PackageNode> g) { ... }

    /** The cost of the escape of a cycle: how hard it is to pull a package out of the cycle. */
    public int cycleBreakingCost(List<PackageNode> cycle, Graph<PackageNode> g) { ... }
}
~~~

**The report should not merely list the cycles but should say "how to break them"**: for each cycle, list the external in-degree/out-degree of every package in that cycle, point out that **the package with the lowest coupling is the best break point**, and give the concrete origin of the dependency edge (which method of which class called it) — the latter is the concretisation of inFusion's "drill-down to cause" idea.

#### 12.9.3 The architecture rule engine (layering constraints)

This is a capability that ArchUnit / Structure101 already have, but **an in-house tool should unify it with design flaw detection in the same model and the same report**:

~~~java
public interface ArchitectureRule {
    String id();
    String description();
    List<Violation> check(ArchitectureModel model);
}

public final class LayeredArchitectureRule implements ArchitectureRule {
    private final List<Layer> layers;   // ordered: an upper layer may depend on a lower one, never the other way round

    @Override public List<Violation> check(ArchitectureModel model) {
        List<Violation> out = new ArrayList<>();
        for (PackageNode p : model.packages()) {
            int li = layerIndexOf(p);
            for (PackageNode dep : model.dependenciesOf(p)) {
                int lj = layerIndexOf(dep);
                if (lj >= 0 && li >= 0 && lj > li) {
                    out.add(Violation.of(this, p, dep,
                        "the layer %s depends on the lower layer %s, the layering constraint is broken".formatted(layerOf(p), layerOf(dep))));
                }
            }
        }
        return out;
    }
}
~~~

**Layering of the rule sources**:

- **Built-in generic rules**: layering constraints (the UI→Service→DAO direction), a common layer must not depend on business layers, acyclicity, common utility packages must not be depended upon in reverse
- **Project-specific rules**: YAML defines the layers and the allowed dependency matrix
- **Sharing the same model with the design flaws**: therefore the same package can appear simultaneously in the "architecture violation" view and the "design flaw" view — **this is exactly the integration that inFusion lacks**

#### 12.9.4 Architecture conformance (Architecture Conformance)

Referring to Trifu's architecture refactoring idea and the SADF (Software Architecture Dependency Fitness) notion: **take the difference between the "expected architecture" and the "actual architecture"**.

~~~java
public record ExpectedDependency(String from, String to, int maxCardinality) { }

public final class ConformanceEvaluator {
    /**
     * The conformity = the share of the actual dependencies that meet the expectation (weighted by the weight and by the cardinality).
     * The violations are divided into:
     *   MISSING   - it is expected but it is not there (the architecture was not implemented)
     *   UNWANTED  - it is there but it is not expected (the architecture is eroding, the most dangerous case)
     *   OVERUSED  - it is there but the cardinality is over the limit (the coupling is too strong)
     */
    public ConformanceReport evaluate(ArchitectureModel actual,
                                      List<ExpectedDependency> expected) { ... }
}
~~~

> UNWANTED (architecture erosion) should be the highest-priority warning — it means that the design intent and the implementation have diverged, which neither the metrics alone nor the bad smells alone can detect.

#### 12.9.5 Architecture hotspot analysis

~~~text
the architecture hotspots = the entities at the top of the dependency graph by (the number of the dependents × the cyclomatic complexity)
~~~

This is the classic approach of overlaying the two dimensions "coupling" and "complexity", and it quickly locates the high-risk nodes that are "both complex and widely depended upon" — refactoring such nodes yields the greatest benefit.

### 12.10 Threshold baseline engineering (the key differentiation)

The evaluation data of Section 10.3 proves that fixed thresholds necessarily misfire across projects. The threshold layer must therefore be made into **three layers**:

~~~text
the first layer: the academic baseline (the default, it ships with the tool)
    it comes from Lanza & Marinescu, from the help documentation of inFusion and from the survey of the literature
    -> the result stays comparable with what the academia says

the second layer: the project-adaptive baseline (it is recommended to turn it on by default)
    the quantiles are computed on the project under analysis itself:
      HIGH = P90(P75)
      LOW  = P10(P25)
    -> it adapts itself to the size and to the style of the project

the third layer: the historical baseline (the team accumulates it on its own)
    the team archives the distribution of the measures on every commit, and that forms a trend
    -> it recognises that this class got worse than last month
~~~

**The implementation of the adaptive baseline:**

~~~java
public final class AdaptiveBaseline {
    /**
     * @param values   all the values that a measure takes in the project under analysis
     * @param fallback the academic baseline, to which it falls back when there are too few samples
     */
    public static Double quantile(List<Double> values, double q, Double fallback) {
        if (values.size() < MIN_SAMPLES) return fallback;   // too few samples, the academic baseline is used
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int idx = (int) Math.round(q * (sorted.size() - 1));
        return sorted.get(idx);
    }
}
~~~

**Threshold references in rules must support multiple sources:**

~~~yaml
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"        # adaptive
    - "atfd > ${threshold.few}"
    - "tcc < ${threshold.tightCohesion}"
thresholdResolution:
  veryHigh:      { adaptive: { metric: WMC, quantile: 0.90 }, fallback: 47 }
  few:           { adaptive: { metric: ATFD, quantile: 0.90 }, fallback: 5 }
  tightCohesion: { adaptive: { metric: TCC, quantile: 0.10 }, fallback: 0.333 }
~~~

**The source of the currently effective thresholds must be shown explicitly to the user**, for example in the report header:

~~~text
the source of the thresholds: PROJECT_ADAPTIVE (on the distribution of the 1,284 classes of this project)
  WMC  P90 = 47  (the academic baseline 47)
  ATFD P90 = 5   (the academic baseline 5)
  TCC  P10 = 0.33 (the academic baseline 0.333)
~~~

**Hybrid mode strategy**: most rules use the adaptive baseline, but **structural decisions (cyclic dependencies, the distance to the SAP main sequence) keep deterministic thresholds**, because they do not depend on a distribution.

### 12.11 The L6 presentation layer

**Report deliverables:**

| Artefact | Content | Purpose |
|---|---|---|
| report.html | Interactive single-page report: QDI overview + defect table + drill-down + architecture graph | Human review |
| report.json | Complete structured results (model summary + metrics + defects + evidence) | Machine consumption / secondary analysis |
| metrics.json | All metrics (per entity, per metric) | Trend archiving, baseline accumulation |
| architecture.dot / .mmd | Dependency graph (Graphviz / Mermaid) | Documentation, PR comments |
| sarif | SARIF 2.1.0 | GitHub Code Scanning / IDE integration |

**The SARIF output is the key to CI integration**, natively supported by GitHub Advanced Security:

~~~java
public final class SarifWriter {
    public String write(List<FlawInstance> flaws) {
        SarifReport report = new SarifReport()
            .version("2.1.0")
            .tool("arch-analyzer", version)
            .rules(flaws.stream().map(this::ruleOf).distinct().toList())
            .results(flaws.stream().map(this::resultOf).toList());
        return report.toJson();
    }
}
~~~

**The "drill-down" design of the report** (the core interaction idea of inFusion, worth inheriting in full):

~~~text
a row of the defect list
  └─ it opens up ->
      ├─ the trace of the trigger: WMC=142 ≥ 47 ✓ / ATFD=11 > 5 ✓ / TCC=0.21 < 0.333 ✓
      ├─ the related entities: the other classes of the same kind with a high WMC, the superclasses, the foreign classes that are involved
      ├─ the suggested refactoring: Extract Class / Move Method / Move Field
      └─ the history: the curve of the measures of that entity over the last N commits
~~~

**The mapping table of recommended refactorings** (from Fowler's *Refactoring* and the "suggested modification" column of the inFusion help documentation):

| Defect | Recommended refactoring |
|---|---|
| God Class | Extract Class, Move Method, Move Field, Inline Class |
| Feature Envy | Move Method, Move Field |
| Data Class | Move Method, Move Behavior, Introduce Collection |
| Data Clumps | Extract Parameter Object, Introduce Parameter Object |
| Message Chains | Hide Delegate, Extract Method + Move Method |
| Shotgun Surgery | Move Method, Move Field, Inline Class |
| Refused Parent Bequest | Redivide the inheritance relationships (split the unused members into other classes) |
| Distorted Hierarchy | Reduce the depth, increase the width |
| Cyclic Dependencies | Extract a common abstraction, adjust the dependency direction |
| SAP Breaker | Extract an interface, raise the abstractness |

### 12.12 The L7 delivery layer

**The CLI form:**

~~~bash
# the full analysis, it writes the report
arch-analyzer analyze --source src/main/java --module-pom pom.xml --out build/arch-report

# the threshold strategy is given
arch-analyzer analyze -s src --baseline adaptive --out report/

# only the architecture rules, without the design flaws
arch-analyzer architecture -s src --rules architecture/rules.yml --out arch/

# the CI gate mode: the exit code is not 0 when a threshold is crossed
arch-analyzer analyze -s src --fail-on HIGH --max-qdi 200

# the comparison with the baseline of the last time, only the new findings are reported
arch-analyzer analyze -s src --baseline-file build/arch-baseline.json --report-only-new
~~~

**Pragmatic advice on the CI gate**: using QDI directly as the gate is very easily distorted by the reverse optimisation of "lowering QDI in order to pass the gate". The recommended gate rules:

~~~text
the conditions the gate passes on:
  1. the number of the new HIGH/CRITICAL defects == 0
  2. the deterioration of the normalised QDI against the baseline branch < the threshold
  3. the number of the new UNWANTED dependencies of the architecture == 0
~~~

**The Maven plugin form** (letting Java teams plug in at zero cost):

~~~xml
<plugin>
  <groupId>io.github.maijunsec.archanalyzer</groupId>
  <artifactId>arch-analyzer-maven-plugin</artifactId>
  <version>1.0.0</version>
  <executions>
    <execution>
      <goals><goal>analyze</goal></goals>
      <configuration>
        <baseline>project-adaptive</baseline>
        <failOnSeverity>HIGH</failOnSeverity>
        <rules>${project.basedir}/arch-rules.yml</rules>
      </configuration>
    </execution>
  </executions>
</plugin>
~~~

### 12.13 Performance and scale

inFusion claims to support systems at the million-line scale. The realistic goal for an in-house tool:

| Scale | Target time | Key technique |
|---|---|---|
| 10,000 lines | < 3 s | Single-pass parsing |
| 100,000 lines | < 30 s | Incremental parsing + index cache + parallel streams |
| 1,000,000 lines | < 5 min | File-level parallelism, incremental metric computation, result caching |

**The key optimisations:**

1. **Parallelised parsing**: parse the AST in parallel sharded by package, and serialise the model merge stage (there are few merge conflicts).
2. **Build the index once**: the metrics layer shares one set of indexes, avoiding repeated traversals.
3. **Cross-run cache**: cache "file → partial model" keyed by the file content hash plus the tool version, and re-parse only the changed files on a change. **This is the key to reaching the 1,000,000 line target**.
4. **Incremental metric update**: type-level metrics (within a class) can be fully recomputed locally; package-level metrics (coupling, cycles) need the affected subgraph to be recomputed — use a **reverse dependency index** to locate the affected set.
5. **Use SCC for cycle detection instead of enumerating all cycles**: Tarjan O(V+E); Johnson is only invoked when a concrete cycle path is needed.
6. **Pre-filtering for clone detection**: skip generated-sources, skip test code (configurable), skip chunking of overly long files.

~~~java
// the core of the incremental run: the reverse dependency index locates the affected packages
public final class AffectedSetCalculator {
    public Set<PackageNode> affectedBy(Set<PackageNode> changed,
                                        ArchitectureModel model) {
        Set<PackageNode> result = new HashSet<>(changed);
        Deque<PackageNode> queue = new ArrayDeque<>(changed);
        while (!queue.isEmpty()) {
            PackageNode p = queue.poll();
            for (PackageNode dependent : model.dependentsOf(p)) {
                if (result.add(dependent)) queue.add(dependent);
            }
        }
        return result;
    }
}
~~~

### 12.14 Phased milestones

| Phase | Goal | Deliverable | Acceptance criterion |
|---|---|---|---|
| **M0 foundation** | Modelling capability | L1+L2: JavaParser front-end, FAMIX model, relation extraction, indexes | Can produce a complete model for a sample project of 100 classes; the parse completeness metric is visible |
| **M1 metrics** | Metric correctness | L3: 40+ metrics + unit tests | Every metric has a unit test with a **hand-computed example**; the values are cross-checked against inFusion/inCode on the same open-source project (scope differences are allowed but must be annotated) |
| **M2 defects** | Decision capability | L4: rule engine + 20 detection strategies | Rules are externalised YAML; every rule has positive/negative tests; the trace is explainable |
| **M3 architecture** | The main architectural battleground | Architecture module: dependency graph, cycle detection, IF/SAP, layering rules, conformance | The correctness of cycle detection is verified with known cyclic/acyclic samples; it can give a break-point recommendation |
| **M4 aggregation** | Quality conclusion | L5: quality model + QDI | QDI is cross-checked against inFusion on the same project, and the deviation can be attributed to scope differences |
| **M5 delivery** | Usable | L7: CLI, HTML report, SARIF, Maven plugin | Runs through on a real project; the CI integration is validated by a real PR |
| **M6 intelligence** | Differentiation | Adaptive baseline, trend analysis, false-positive feedback loop | The QDI trend is stable over several runs on the same project; the false-positive rate is measurable and decreases |

**Recommended resource allocation**: M0–M2 are the difficult part (model correctness determines everything), taking about 60% of the workload; M3–M5 are engineering effort, about 30%; M6 is differentiation, about 10%.

### 12.15 Risks and countermeasures

| Risk | Severity | Countermeasure |
|---|---|---|
| The metric scope is inconsistent with inFusion, making the values incomparable | High | Write a scope document defining every metric; provide a "comparison mode"; guarantee internal consistency first |
| Threshold false positives cause the team to resist the tool | High | Enable the adaptive baseline by default; support baseline freezing and suppression; severity grading avoids one-size-fits-all |
| Reflection/dynamic proxies cause dependencies to be missed | High | Bytecode cross-validation; the parse completeness metric; an explicit report of the unresolved list |
| JDT and JavaParser semantics diverge under generics/annotation processors | Medium | Two back-ends selectable; key metrics cross-verified with bytecode |
| Clone detection performance | Medium | SimHash + LSH; skip generated code; tiered (coarse filter first, then exact computation) |
| Incremental cache consistency | Medium | The cache key contains the tool version + file hash + dependency hash; provide a --no-cache escape switch |
| Report information overload | Medium | Inherit inFusion's "metrics-based, not metrics-centered" principle: **show only the defects and the conclusions by default**, with the full metrics folded into a secondary view |

---

## 13. References

### 13.1 Primary sources (product and technology)

- Intooitus, **inFusion product page** — positioning, 60+ metrics, polymetric views, CodeCity interoperability: <https://www.intooitus.com/products/infusion/>
- Intooitus, **inCode (Helium) product page** — lightweight product form, the three metric views, 50+ metrics, Eclipse integration: <https://intooitus.com/products/incode/>
- **inFamix CLI** usage (-lang / -path / -mse): <https://github.com/softvis/class-polymetrics>
- Archiware technical blog (associated with Radu Marinescu): <https://www.archiware.com/blog/>
- **MOOSE / FAMIX meta-model and query documentation** (University of Bern SCG): <https://moosequery.ferlicot.fr/devdocumentation.html>
- FAMIX XMI support technical report (SCG, 2001): <https://scg.unibe.ch/assets/archive/projects/Schl01a.pdf>
- Polymetric Views open-source implementation (softvis, 2013): <https://github.com/softvis/class-polymetrics>

### 13.2 Academic papers (the theoretical origin of inFusion)

| Literature | Venue | Its role for this tool |
|---|---|---|
| Marinescu, R. **Measurement and Quality in Object-Oriented Design** (doctoral dissertation) | TUM, 2002/2005 | The complete exposition of the Factor-Strategy quality model |
| Marinescu, R. **Detection strategies: metrics-based rules for detecting design flaws** | ICSM 2004, pp. 350–359 | **The original definition of the detection strategy mechanism**, the theoretical basis of the rule engine |
| Marinescu, R.; Ratiu, D. **Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model** | WCRE 2004, pp. 192–201 | The relationship between the quality model and the detection strategy |
| Marinescu, R. **Assessment / Assessing the quality of object-oriented designs** | Journal of Object Technology, 2006 | The journal-level exposition of the quality model |
| **iPlasma: An Integrated Platform for Quality Assessment of Object-Oriented Design** | Marinescu et al. | The predecessor and same-origin implementation of inFusion, an important reference for metric scopes |
| Lanza, M.; Marinescu, R. **Object-Oriented Metrics in Practice** | Springer, 2006 | **The authoritative criteria and threshold sources for God Class / Feature Envy** (FEW=5, VERY_HIGH=47); the original proposal of the Overview Pyramid |
| Mihancea, P.; Marinescu, R. **Towards the optimization of automatic detection of design flaws in object-oriented software systems** | EvoSM 2005 | **The threshold methodology** (the academic basis of the adaptive baseline) |
| Trifu, A. **Towards automated restructuring of object oriented systems** (doctoral dissertation) | KIT, 2008, DOI 10.5445/KSP/1000009204 | The end-to-end methodology from defect diagnosis to refactoring advice |
| Lanza, M.; Wettel, R. **CodeCity / polymetric views** | The soft visualisation series | The methodological source of the visualisation design |
| **On the evaluation of code smells and detection tools** | JSERD | **The cross-evaluation of inFusion / JDeodorant / PMD / JSpIRIT**: empirical evidence of the precision/recall fluctuation of fixed-threshold tools |

### 13.3 Chinese secondary sources (transcriptions of the inFusion help documentation, including threshold details)

- **"InFusion: the analysis of the error types"** (the complete transcription of the inFusion help documentation v1.8.0 "Hydrogen", containing the characteristics and suggested modifications of 23 defects): <https://www.cnblogs.com/Leo_wl/p/3493231.html>
- **"The software design measure tool inFusion (I): the basic concepts"**: <https://blog.csdn.net/aitangyong/article/details/50206419>
- **"The software design measure tool inFusion (II): how to read the measure results"** (the QDI worked example, how to read the metrics pyramid): <https://blog.csdn.net/aitangyong/article/details/50250967>
- **"infusion: the explanation of the data of the measure pyramid"** (the pyramid values and reasonable ranges): <https://www.cnblogs.com/zhouLee/p/4736865.html>
- **"An introduction to infusion"** (the list of 24 defects and their level attribution): <https://wanghenshui.github.io/2018/09/14/infusion.html>
- **"The recognition of six kinds of code smell"** (the criteria of Lanza & Marinescu and their adoption by iPlasma/inFusion): <http://blog.csdn.net/lovelion/article/details/18943893>
- **"JSF Component Libraries – Quality is more than zero bugs"** (the complete English description of the inFusion quality model and QDI, and the analysis results of three real projects): <https://www.javacodegeeks.com/2012/08/jsf-component-libraries-quality-is-more.html>

### 13.4 Reference tools in the Java ecosystem (architecture rule layer)

- ArchUnit (bytecode import + Java DSL rules): <https://www.archunit.org>
- jQAssistant (graph database + Cypher cross-component analysis)
- Structure101 (architecture visualisation and dependency rules)

> These three solve the "architecture rules" problem, which overlaps with Section 12.9 of this plan; but they **do not cover** design flaw detection and quality model aggregation — the differentiation of the in-house tool should be built on this dividing line.

---

## 14. One-page quick reference

~~~text
┌─ inFusion = a three stage reasoning engine: the measures -> the detection strategies -> the quality conclusions ─── ┐
│                                                                                                                     │
│  the measure layer (60+)  WMC TCC ATFD FDP LAA NDD HIT IF CBO CYCLO …                                               │
│       ↓ the detection strategies (a boolean combination of several measures + the thresholds + the severity)        │
│  the defect layer (24)   GodClass FeatureEnvy DataClass SAPBreaker                                                  │
│               CyclicDeps UnstableDeps RefusedParentBequest …                                                        │
│       ↓ the quality model (the design property -> the quality attribute, with the weights)                          │
│  the quality layer (4)    Understandability Modifiability Reusability Testability                                   │
│       ↓ the weighted aggregation                                                                                    │
│  QDI = Σ(the number of the times × the impact)   the normalised QDI = 1000 × the total QDI / LOC                    │
└────────────────────────────────────────────────────────────────────                                                 ┘

the three rules of the in-house tool:
  1. the parsing and the modelling, the measures and the decision are three decoupled layers, a language-neutral intermediate model is the base
  2. the rules and the thresholds are all external and reviewable; the thresholds are adaptive by default and not fixed
  3. every conclusion has to be drillable - it gives the actual measure values that triggered it and the decision
~~~
