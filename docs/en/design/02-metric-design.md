> **English** | [../../zh/design/02-metric-design.md](../../zh/design/02-metric-design.md)

Metrics Design Report

## 1. Overall design

### 1.1 In one sentence

**The metric layer reads the model, never the sources.** A frontend projects the sources onto a
language-neutral intermediate model (types / attributes / members plus five kinds of edges), and the
metric layer computes 110 metrics on that model. Every language difference lives in the frontend and
in the externalised rule files: **the metric layer is blind to the language.**
That boundary is the foundation of the multi-language design: a new language never requires a
single metric to be rewritten.

### 1.2 The four scopes

Every calculator declares its scope, and the scope decides which ids a rule may reference.

| Scope | Calculators | Meaning | A typical criterion |
|---|---|---|---|
| `TYPE` | 70 | one type (class / interface / struct) | `wmc >= 47 and afd > 5 and tcc < 0.333` |
| `METHOD` | 15 | one behavioural entity (method / function / free function) | `atfd > 5 and laa < 0.333` |
| `PACKAGE` | 15 | one package (directory / namespace) | `ce + ca > 0 and abs(a + if - 1) > 0.3` |
| `SYSTEM` | 15 | the whole system | none (reported, never judged) |

In total **117 metric calculators and 113 distinct metric ids**.
The id count is lower because **one id may exist in several scopes**: the engine picks the variant
that matches the scope of the rule, so a method rule may say `cyclo > 20` and a class rule may say the
same thing about the sum.

### 1.3 Thirteen implementation groups

| Implementation class | Theme | Calculators |
|---|---|---|
| `SizeMetrics` | Size | 13 |
| `CohesionMetrics` | Cohesion | 7 |
| `CouplingMetrics` | Coupling | 16 |
| `InheritanceMetrics` | Inheritance | 7 |
| `MethodShapeMetrics` | Method shape | 12 |
| `RelationShapeMetrics` | Relations | 20 |
| `CrossProceduralMetrics` | Cross-procedural | 9 |
| `PackageShapeMetrics` | Package shape | 6 |
| `SystemShapeMetrics` | System | 15 |
| `TypeMetrics` | Type markers | 5 |
| `VisibilityMetrics` | Visibility | 1 |
| `ImportMetrics` | Import | 1 |
| `GlobalDataMetrics` | Coupling | 3 |

### 1.4 Where the evidence comes from

The metrics never rescan the member collections; **they read the edges of the model**.

| Edge | Meaning | Produced by |
|---|---|---|
| `CALL` | a member calls a member | the frontend |
| `REFER` | an entity names a type in a signature or in its body | the frontend |
| `INHERIT` | a type extends a type | the frontend |
| `ACCESS` | a member reads or writes an attribute of another type | the frontend |
| `GLOBAL_ACCESS` | a member reads or writes a global variable | the frontend |

`MetricContext` builds the index once per analysis and five metric chains share it.
Fixing one place fixes five at once: that was the main conclusion of the accuracy audit.

## 2. The complete metric list (117 calculators)

The table follows the implementation groups. The **definition** column is the javadoc of the
calculator, taken from the code; the Chinese edition of this table lives in the first part and
carries the literature source and the deliberate deviations.

| Group | id | Scope | Definition | Implementation |
|---|---|---|---|---|
| Size | `NOM` | TYPE | Number of methods declared by a type. | `SizeMetrics.Nom` |
| Size | `NOA` | TYPE | Number of fields declared by a type. | `SizeMetrics.Noa` |
| Size | `NOPUBM` | TYPE | Number of public methods declared by a type. | `SizeMetrics.NoPubM` |
| Size | `NOM_ACC` | TYPE | Number of accessor members, that is, members that only read or write one attribute of their own class. | `SizeMetrics.NomAccessor` |
| Size | `NOM_NONACC` | TYPE | Number of members that carry real behaviour rather than attribute plumbing. | `SizeMetrics.NomNonAccessor` |
| Size | `WMC` | TYPE | Weighted Method Count: the sum of the cyclomatic complexity of all methods. This is the "WOC" figure that inFusion reports for God Class detection. | `SizeMetrics.Wmc` |
| Size | `WMC_SUB` | TYPE | Weighted method count over the members that carry real behaviour.  Plain WMC counts a getter as a method with complexity one, which makes a value object with many attributes look busy. This variant looks past the accessors, which is ... | `SizeMetrics.WmcNonAccessor` |
| Size | `CYCLO` | TYPE | Total cyclomatic complexity of a type's methods. | `SizeMetrics.Cyclo` |
| Size | `WOC` | TYPE | The Weighted Operation Count: the sum of the complexity of the members.  It is the same number as the class level cyclomatic complexity, and it carries the name that Lanza and Marinescu give it. The name WMC is used by Chidamber and ... | `SizeMetrics.Woc` |
| Size | `CYCLO` | METHOD | The cyclomatic complexity of one method.  Shares its id with the type-level sum on purpose: a rule picks the variant that matches the scope it runs at, so a method rule can say {@code cyclo > 20} and a class rule can say the same thing ... | `SizeMetrics.MethodCyclo` |
| Size | `LOC` | TYPE | Total lines of code of a type's methods. | `SizeMetrics.Loc` |
| Size | `NOC` | PACKAGE | Number of types declared in a package. | `SizeMetrics.Noc` |
| Size | `NOC_TREE` | PACKAGE | Number of types in a package including nested packages. | `SizeMetrics.NocTree` |
| Cohesion | `TCC` | TYPE | Tight Class Cohesion: related method pairs divided by all possible pairs. | `CohesionMetrics.Tcc` |
| Cohesion | `LCC` | TYPE | Loose Class Cohesion: as TCC but method calls also count as a relation. | `CohesionMetrics.Lcc` |
| Cohesion | `CM_PAIRS` | TYPE | The number of directly related pairs of members.  Two members are related when they access at least one common attribute of their own type. The count is the numerator of the tight class cohesion. | `CohesionMetrics.CohesivePairs` |
| Cohesion | `CM` | TYPE | The number of cohesive members.  A member is cohesive when it is related to at least one other member of the same type. This is the CM of Lanza and Marinescu. | `CohesionMetrics.CohesiveMembers` |
| Cohesion | `NCM` | TYPE | The number of non-cohesive members.  A member is non-cohesive when it is related to no other member of the same type. This is the NCM of Lanza and Marinescu, and it is the numerator of the lack of cohesion. | `CohesionMetrics.NonCohesiveMembers` |
| Cohesion | `LCOM` | TYPE | The lack of cohesion: one minus the loose class cohesion.  It reads as a number between zero and one; the closer to one, the less the members of a type have to do with each other. This is the variant that follows from the loose class ... | `CohesionMetrics.LackOfCohesion` |
| Cohesion | `LCOM_H` | TYPE | The lack of cohesion in methods, the version of Hitz and Montazeri.  It is the share of the members of a type that are related to no other member. It is the metric that the classic criterion of the "low cohesion" smell is built on, and ... | `CohesionMetrics.LackOfCohesionH` |
| Coupling | `ATFD` | METHOD | Access To Foreign Data: number of distinct foreign attributes accessed. | `CouplingMetrics.Atfd` |
| Coupling | `FDP` | METHOD | Foreign Data Providers: number of distinct classes providing foreign data. | `CouplingMetrics.Fdp` |
| Coupling | `LAA` | METHOD | Locality of Attribute Accesses: own attributes accessed divided by all attributes accessed. Returns 1.0 when the method touches no attribute at all. | `CouplingMetrics.Laa` |
| Coupling | `CBO` | TYPE | Coupling Between Objects: number of distinct other types coupled to.  The count is bidirectional. A class that is only ever called - a value object, a DTO - is coupled to its callers just as much as a class that calls out is coupled to ... | `CouplingMetrics.Cbo` |
| Coupling | `FANOUT` | TYPE | Fan-out: number of distinct types whose methods this type calls. | `CouplingMetrics.FanOut` |
| Coupling | `FANIN` | TYPE | Fan-in: number of distinct types that call this type's methods.  Computed from the call graph rather than from a reverse index, because the number of types in a project is far smaller than the number of methods and this keeps the metric ... | `CouplingMetrics.FanIn` |
| Coupling | `CALLERS` | METHOD | The number of distinct methods that call this method.  A method that is called from many places is a bottleneck: changing it ripples through the system, which is what the Shotgun Surgery criterion looks for. | `CouplingMetrics.Callers` |
| Coupling \| `UNUSED_IMPORTS` | TYPE | The number of the imports of the file that nothing uses. | the fact behind Unnecessary Coupling of the inFusion help documentation v1.8.0 | `ImportMetrics.UnusedImports` |
| Coupling \| `GAGD` | TYPE | The number of the distinct global variables the members access. | the inFusion help documentation v1.8.0, GAGD (Global Access of Global Data) (the definition is in the Metric Definitions, section 0.8; it does not apply to Java) | `GlobalDataMetrics.Gagd` |
| Coupling \| `GLOBAL_ACCESSES` | METHOD | The number of the distinct global variables a member accesses. | defined by this tool (the definition is in the Metric Definitions, section 0.8; it does not apply to Java) | `GlobalDataMetrics.GlobalAccesses` |
| Coupling \| `CROSS_PACKAGE_GLOBAL_ACCESSES` | TYPE | The number of the global variables of another package the members access. | defined by this tool; the fact behind the criterion `GLOBAL_DATA_ACCESS` (the definition is in the Metric Definitions, section 0.8) | `GlobalDataMetrics.CrossPackageGlobalAccesses` |
| Coupling | `AFD` | TYPE | Average number of foreign attributes accessed per method.  This is the class-level form of ATFD that the God Class criterion uses: a God Class reaches into foreign data from method after method, not only from one unlucky method. | `CouplingMetrics.Afd` |
| Coupling | `ATFD_MAX` | TYPE | The largest ATFD among the type's methods. | `CouplingMetrics.AtfdMax` |
| Coupling | `FDP_MAX` | TYPE | The largest FDP among the type's methods. | `CouplingMetrics.FdpMax` |
| Coupling | `LAA_MIN` | TYPE | The lowest LAA among the methods that touch at least one attribute.  Methods that touch no attribute are ignored: they cannot make a class less cohesive, and including them would drag the minimum towards one. | `CouplingMetrics.LaaMin` |
| Coupling | `IF` | PACKAGE | Instability Factor: Ce / (Ca + Ce) at package level. | `CouplingMetrics.Instability` |
| Coupling | `CE` | PACKAGE | Efferent coupling: the number of packages this package depends on. | `CouplingMetrics.EfferentCoupling` |
| Coupling | `CA` | PACKAGE | Afferent coupling: the number of packages that depend on this package. | `CouplingMetrics.AfferentCoupling` |
| Coupling | `MAX_DEP_IF` | PACKAGE | The highest instability among the packages this package depends on.  Returns -1 when the package has no dependencies at all, so that a rule such as "if &lt;= max_dep_if" does not fire on an isolated package. | `CouplingMetrics.MaxDependencyInstability` |
| Coupling | `A` | PACKAGE | Abstractness: the share of abstract types in a package. | `CouplingMetrics.Abstractness` |
| Inheritance | `DIT` | TYPE | Depth of Inheritance Tree: how deep the type sits in the inheritance tree.  The depth is the length of the longest path from the type to a root, so a type without a parent has a depth of one. This is the measure that the distorted ... | `InheritanceMetrics.Dit` |
| Inheritance | `ANCESTORS` | TYPE | The number of ancestors of a type, on every path. Only the hierarchy edges count: implementing an interface is not an inheritance. | `InheritanceMetrics.Ancestors` |
| Inheritance | `DESCENDANT_RATIO` | PACKAGE | The share of the transitive descendants of the types of a package in the number of the types of the package. | `InheritanceMetrics.DescendantRatio` |
| Inheritance | `NDD` | TYPE | Number of Direct Descendants: how many types directly extend this one. Only the hierarchy edges count. | `InheritanceMetrics.Ndd` |
| Inheritance | `HIT` | TYPE | Height of Inheritance Tree: the depth of the subtree rooted at this type. Only the hierarchy edges count. | `InheritanceMetrics.Hit` |
| Inheritance | `AVG_NDD` | PACKAGE | Average inheritance width: the average number of direct descendants of the types of a package.  This is the package level NDD that inFusion shows at the top of the metrics pyramid: a package whose classes all have many children is a ... | `InheritanceMetrics.AvgNdd` |
| Inheritance | `AVG_HIT` | PACKAGE | Average inheritance height: the mean depth of the inheritance trees rooted in the package. | `InheritanceMetrics.AvgHit` |
| Method shape | `NPARAM` | METHOD | The number of parameters of a member. | `MethodShapeMetrics.Nparam` |
| Method shape | `LOC` | METHOD | The number of lines of one member. | `MethodShapeMetrics.Loc` |
| Method shape | `NLOC` | METHOD | The number of code lines of one member.  The blanks and the comments do not count, and the count is the same in every language, because every frontend counts the code lines of a member in the same way. | `MethodShapeMetrics.Nloc` |
| Method shape | `NLOC` | TYPE | The number of code lines of all the members of a type. | `MethodShapeMetrics.TypeNloc` |
| Method shape | `MAX_LOC` | TYPE | The number of lines of the longest member of a type. | `MethodShapeMetrics.MaxLoc` |
| Method shape | `AVG_LOC` | TYPE | The average number of lines of the members of a type. | `MethodShapeMetrics.AvgLoc` |
| Method shape | `MAX_CYCLO` | TYPE | The complexity of the most complex member of a type. | `MethodShapeMetrics.MaxCyclo` |
| Method shape | `AVG_CYCLO` | TYPE | The average complexity of the members of a type. | `MethodShapeMetrics.AvgCyclo` |
| Method shape | `MAX_NESTING` | TYPE | The deepest nesting of the members of a type. | `MethodShapeMetrics.MaxNesting` |
| Method shape | `MAX_NESTING` | METHOD | The deepest nesting of one member. | `MethodShapeMetrics.MethodNesting` |
| Method shape | `NSTATIC` | TYPE | The number of static members of a type. | `MethodShapeMetrics.StaticMembers` |
| Method shape | `NSTATIC_FIELDS` | TYPE | The number of static fields of a type.  The static fields are the state a type shares with everybody, and a type that carries nothing else is a utility class rather than a class with a responsibility. | `MethodShapeMetrics.StaticFields` |
| Relations | `RFC` | TYPE | The response for class: the number of distinct methods that the members of a type call. | `RelationShapeMetrics.Rfc` |
| Relations | `NOO` | TYPE | The number of overridden operations: the members of a type that replace a member of one of its supertypes. | `RelationShapeMetrics.Noo` |
| Relations | `NOO_SUPERCLASS` | TYPE | The number of the operations that override an operation of a **superclass**: an implemented interface does not count. | `RelationShapeMetrics.NooSuperclass` |
| Relations | `NIF` | TYPE | The number of the **contracts the type fulfils**: the direct supertypes that are abstractions (an interface, an annotation or an abstract type). | `RelationShapeMetrics.Nif` |
| Relations | `NOI` | TYPE | The number of inherited operations. | `RelationShapeMetrics.Noi` |
| Relations | `NNEW` | TYPE | The number of new operations: the members of a type that do not exist in any of its supertypes. | `RelationShapeMetrics.Nnew` |
| Relations | `INHERITED_USED` | TYPE | The number of inherited attributes that the members of a type use.  A type that inherits a lot and uses nothing of it refuses the inheritance it asks for. | `RelationShapeMetrics.InheritedUsed` |
| Relations | `INHERITED_OPS_USED` | TYPE | The number of inherited operations that the type uses.  An operation of an ancestor is used when the type replaces it or when it calls it. It is counted apart from the inherited attributes, because the two answer different questions: a ... | `RelationShapeMetrics.InheritedOperationsUsed` |
| Relations | `ATTR` | TYPE | The number of distinct attributes that the members of a type access. | `RelationShapeMetrics.Attributes` |
| Relations | `ACCESSED_TYPES` | TYPE | The number of distinct types that the members of a type access. | `RelationShapeMetrics.AccessedTypes` |
| Relations | `CPFD` | TYPE | The number of the **unrelated types** the members take data from (in another package and not an ancestor). | `RelationShapeMetrics.CapsulesProvidingForeignData` |
| Relations | `DELEGATIONS` | TYPE | The number of members that only pass their work on.  A member that calls exactly one method of another type and touches no data is a pure delegation. | `RelationShapeMetrics.Delegations` |
| Relations | `DUP_LINES` | TYPE | The number of code lines of a type that belong to a duplicated block.  A block is a run of five consecutive lines whose normalized shapes are the same. Judging the duplication on blocks and not on single lines is what makes the number ... | `RelationShapeMetrics.DuplicatedLines` |
| Relations | `DUP_LINES_LOCAL` | TYPE | The number of code lines of a type that are copied inside the type.  The duplicated code criterion of Lanza and Marinescu judges the code that two classes share. A copy inside one class is the same smell, and it is counted apart so that ... | `RelationShapeMetrics.DuplicatedLinesLocal` |
| Relations | `DUP_LINES_SIBLING` | TYPE | The number of code lines of a type that are copied in one of its siblings.  Two types are siblings when they share a direct supertype, so the code that belongs in the parent is written below it twice. | `RelationShapeMetrics.DuplicatedLinesSibling` |
| Relations | `DUP_RATIO` | TYPE | The share of the code lines of a type that belong to a duplicated block.  The denominator is the number of code lines of the type, so the number reads as "how much of this class was written twice". | `RelationShapeMetrics.DuplicationRatio` |
| Relations | `CHAIN_LENGTH` | METHOD | The length of the longest chain of calls of a member.  A chain is a call on the result of another call, as in {@code a.b().c()}. The longer the chain, the more of the structure of the code the caller has to know. | `RelationShapeMetrics.ChainLength` |
| Relations | `INHERITED_FIELDS` | TYPE | The number of attributes that the type could inherit.  It is the size of the state that the ancestors of the type carry. A type that has an ancestor with state and uses none of it is the case that the refused bequest criterion describes. | `RelationShapeMetrics.InheritedFields` |
| Relations | `INHERITED_MEMBERS` | TYPE | The number of the **inherited members** of the type: the attributes and the operations of its parent classes.  A contract is not counted - an interface carries a promise and not an implementation, so there is nothing in it to inherit. | `RelationShapeMetrics.InheritedMembers` |
| Relations | `INHERITED_REFUSED` | TYPE | The number of the inherited members that the type **neither uses nor overrides**.  An inherited attribute is used when a member of the type reads or writes it, an inherited operation is used when the type replaces it or calls it. | `RelationShapeMetrics.InheritedRefused` |
| Cross-procedural | `ATFD_W` | METHOD | The weighted Access To Foreign Data.  The plain ATFD counts the foreign attributes a method reads. The weighted variant counts them by how the data was reached, by the convention of this tool: touching the field of another object directly ... | `CrossProceduralMetrics.AtfdWeighted` |
| Cross-procedural | `CLIENT_CLASSES` | TYPE | The number of types that call the members of a type.  It is the number of clients of a type, the measure Lanza and Marinescu use for the divergent change criterion: a type that is used by many different clients is a type that has to be ... | `CrossProceduralMetrics.ClientClasses` |
| Cross-procedural | `INDIRECT_DEPS` | TYPE | The number of types that a type depends on besides its own members.  The dependencies are followed through the types they depend on, so the count is the size of the part of the system that the type can reach. A type with many direct ... | `CrossProceduralMetrics.IndirectDependencies` |
| Cross-procedural | `UNUSED_MEMBERS` | TYPE | The number of members of a type that nobody calls.  A member that no other type calls is a promise the system makes and nobody keeps. Several of them together are the speculative generality criterion: the type carries more than its ... | `CrossProceduralMetrics.UnusedMembers` |
| Cross-procedural | `RECURSIVE` | METHOD | Whether a member calls itself.  A recursive member is not wrong by itself, but it is the place where a cycle in the call graph starts, and a cycle that was meant to be recursive is the place where an endless loop starts. | `CrossProceduralMetrics.Recursive` |
| Cross-procedural | `AFFECTED_CALLERS` | TYPE | The number of members of the system that call a member.  It is the type level counterpart of the number of callers: how many places in the system would have to be looked at when the member changes. | `CrossProceduralMetrics.AffectedCallers` |
| Cross-procedural | `SHARED_ATTRIBUTES` | TYPE | The number of attributes of a type that are read by many other types.  An attribute that three different types reach into is a change hotspot: changing it means changing all of them, which is exactly the scattered change that the ... | `CrossProceduralMetrics.SharedAttributes` |
| Cross-procedural | `EXTERNAL_CALLS` | METHOD | The number of the external methods a method calls.  A call is external when the callee is declared by a type of the project and is not a member of the type of the method itself: a free function is not external, and a call that the frontend could not resolve is not counted at all.  The measure is defined by this tool, and it is the measure behind the Intensive Coupling of the inFusion help documentation v1.8.0. | `CrossProceduralMetrics.ExternalCalls` |
| Cross-procedural | `EXTERNAL_TYPES` | METHOD | The number of the types the external calls concentrate in.  It is the second half of the criterion of the Intensive Coupling: many external calls that sit in a few classes.  The measure is defined by this tool, and it is the second half of the criterion of the inFusion help documentation v1.8.0. | `CrossProceduralMetrics.ExternalTypes` |
| Package shape | `D` | PACKAGE | The distance from the main sequence of the package hierarchy.  The main sequence is the line where the abstractness and the instability of a package add up to one. A package far from that line is either too concrete or too dependent. | `PackageShapeMetrics.Distance` |
| Package shape | `MIF` | PACKAGE | The modified instability factor: the share of the dependencies of a package that reaches the packages outside of it. | `PackageShapeMetrics.ModifiedInstability` |
| Package shape | `PACKAGE_LOC` | PACKAGE | The number of lines of code of a package. | `PackageShapeMetrics.PackageLoc` |
| Package shape | `PACKAGE_CYCLO` | PACKAGE | The total complexity of the members of a package. | `PackageShapeMetrics.PackageCyclo` |
| Package shape | `DUP_LINES_PACKAGE` | PACKAGE | The number of the code lines of the package that another package writes the same way.  A block of five normalised lines that two packages write is the external duplication; a copy that stays inside one package is the duplication of the types of that package and is counted there. | `PackageShapeMetrics.DuplicatedLinesPackage` |
| Package shape | `CLUMP_PARAMS` | TYPE | The number of parameters of a type that travel together.  Two parameters that always appear together in the signatures of several types form a clump of data. A type that passes such a clump around carries data that belongs together ... | `PackageShapeMetrics.ClumpParameters` |
| System | `SYS_TYPES` | SYSTEM | The number of types of the system. | `SystemShapeMetrics.Types` |
| System | `SYS_PACKAGES` | SYSTEM | The number of packages of the system. | `SystemShapeMetrics.Packages` |
| System | `SYS_METHODS` | SYSTEM | The number of behavioural entities: the members and the free functions. | `SystemShapeMetrics.Methods` |
| System | `SYS_FREE_FUNCTIONS` | SYSTEM | The number of free functions, the ones that belong to no type. | `SystemShapeMetrics.FreeFunctions` |
| System | `SYS_GLOBALS` | SYSTEM | The number of global variables.  A variable that belongs to no type is a variable that every part of the program may read and write. A project that holds many of them holds state that nothing owns. | `SystemShapeMetrics.Globals` |
| System | `SYS_LOC` | SYSTEM | The number of lines of code of the system. | `SystemShapeMetrics.Loc` |
| System | `SYS_NLOC` | SYSTEM | The number of lines of code that are not blank and not comments. | `SystemShapeMetrics.Nloc` |
| System | `SYS_COMPLEXITY` | SYSTEM | The total cyclomatic complexity of the system. | `SystemShapeMetrics.Complexity` |
| System | `SYS_AVG_COMPLEXITY` | SYSTEM | The average complexity of a behavioural entity. | `SystemShapeMetrics.AverageComplexity` |
| System | `SYS_ABSTRACTNESS` | SYSTEM | The share of the types of the system that are abstract.  It is the abstractness of the system, the counterpart of the instability of a package. | `SystemShapeMetrics.Abstractness` |
| System | `SYS_AVG_FANOUT` | SYSTEM | The average number of types that a behavioural entity depends on. | `SystemShapeMetrics.AverageFanOut` |
| System | `SYS_CALLS` | SYSTEM | The number of calls that the members of the system make. | `SystemShapeMetrics.Calls` |
| System | `SYS_DUPLICATION` | SYSTEM | The share of the code of the system that is written more than once.  The lines are compared by their normalised shape, so two copies of the same code count as one duplicated line. | `SystemShapeMetrics.Duplication` |
| System | `SYS_TYPE_DEPS` | SYSTEM | The number of pairs of types that depend on each other.  It is the size of the type graph of the system, and it is what tells a system of many small independent types apart from a system of few types that know each other all too well. | `SystemShapeMetrics.TypeDependencies` |
| System | `SYS_PACKAGE_DEPS` | SYSTEM | The number of dependencies between the packages of the system. | `SystemShapeMetrics.PackageDependencies` |
| Type markers | `IS_INTERFACE` | TYPE | 1 when the type is an interface, 0 otherwise. | `TypeMetrics.IsInterface` |
| Type markers | `IS_ABSTRACT` | TYPE | 1 when the type is abstract, 0 otherwise. | `TypeMetrics.IsAbstract` |
| Type markers | `IS_ENUM` | TYPE | 1 when the type is an enumeration, 0 otherwise. | `TypeMetrics.IsEnum` |
| Type markers | `IS_STRUCT` | TYPE | 1 when the type is a structure or a union, 0 otherwise.  C and C++ code has no accessors by convention, so a structure with only attributes is the counterpart of the Java data class. | `TypeMetrics.IsStruct` |
| Type markers | `IS_EXPORTED` | TYPE | 1 when the type is exposed to the other modules, 0 otherwise.  The three frontends of the TypeScript family read the `export` modifier and fill it; the other five languages leave it at 0. | `TypeMetrics.IsExported` |
| Visibility | `NPA` | TYPE | Number of public attributes of a type. The visibility is decided by the frontend. | `VisibilityMetrics.Npa` |

## 3. One id, several scopes

| id | Scope | Meaning |
|---|---|---|
| `CYCLO` | TYPE / METHOD | type: sum of the cyclomatic complexity of the members; method: the cyclomatic complexity of this member |
| `LOC` | TYPE / METHOD | type: sum of the physical lines of the members; method: the physical lines of this member |
| `MAX_NESTING` | TYPE / METHOD | type: the deepest nesting of the members; method: the deepest nesting of this member |
| `NLOC` | METHOD / TYPE | method: the code lines of this member; type: the sum of the code lines of the members |

## 4. Metrics that are structurally zero in a language

| Language | Metrics that are structurally zero | Why |
|---|---|---|
| Java | `IS_STRUCT`, `IS_EXPORTED` | Java has no struct or union; the visibility of Java is expressed by the `public` modifier, and this tool does not fold that into an export marker |
| C/C++ | `IS_INTERFACE`, `IS_EXPORTED` | C++ has no Java-style interface; the abstractness is `IS_ABSTRACT` (libclang's `clang_CXXRecord_isAbstract`); C/C++ uses `#include`, not import; C/C++ has no `export` statement |
| Python | `IS_INTERFACE`, `IS_ENUM`, `IS_STRUCT`, `IS_EXPORTED` | Python has no interface and no struct; a subclass of `enum.Enum` is an ordinary class in the frontend; Python has no `export` statement |
| TypeScript | `IS_STRUCT` | TypeScript has no struct |
| JavaScript | `IS_INTERFACE`, `IS_ABSTRACT`, `IS_ENUM`, `IS_STRUCT`, `NIF` | JS has no interface, abstract, enum or struct syntax, and it has no contract to fulfil |
| ArkTS | (none) | ArkTS recognises interface, abstract, enum and struct |
| Kotlin | `IS_STRUCT`, `IS_EXPORTED` | Kotlin has no struct; Kotlin has no `export` statement |
| Go | `IS_ENUM` | Go has no enum; an unused import in Go is a compile error |

> **Note**: Go and Rust read the export mark of a type as well - the capital letter of Go and
> the `pub` of Rust - so the marker is filled in in five of the nine languages, and it is
> structurally zero in the four that have no such concept (Java, Python, C/C++ and Kotlin). The
> marker serves the criterion `UNDERUTILIZED_INTERFACE` of JavaScript, see section 0.6 and
> section 11, item 17 of the Metric Definitions.

**Consequence for the rules**: a rule is dead only when **all** of its criteria sit on metrics that
are structurally zero. In this repository there is **no** such rule any more: the JavaScript
`UNDERUTILIZED_INTERFACE` used to sit on the structurally always zero `is_interface` (a dead rule),
and it now sits on `is_exported`; see section 4.4 of the code smell design report.

## 5. Metric coverage in the sample projects

For every metric id, the number of entities on which it was computed with a non-zero value, taken
from the measured reports of the eight sample projects. `0` means the metric was zero everywhere in
that language's sample, which mostly means the sample holds no such construct. Only the ids that
live in a single scope are listed; the ids with several scopes are in section 3.
**The table was recomputed from the reports**: 104 ids x 8 languages, cell by cell (the system
scope holds one entity, so it reads 1/1). It was recomputed again this round, because the
sample projects were changed in the rounds after the first recomputation.

| id | java | cxx | python | typescript | javascript | arkts | kotlin | go |
|---|---|---|---|---|---|---|---|---|
| `A` | 1/3 | 0 | 0 | 0 | 0 | 0 | 1/8 | 2/5 |
| `ACCESSED_TYPES` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 3/7 | 9/43 | 5/32 |
| `AFD` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `AFFECTED_CALLERS` | 5/8 | 1/2 | 2/6 | 2/8 | 2/8 | 2/7 | 11/43 | 9/32 |
| `ANCESTORS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 11/43 | 3/32 |
| `ATFD` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `ATFD_MAX` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `ATFD_W` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `ATTR` | 6/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 28/43 | 9/32 |
| `AVG_CYCLO` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `AVG_HIT` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `AVG_LOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 34/43 | 9/32 |
| `AVG_NDD` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `CA` | 2/3 | 0 | 1/3 | 1/4 | 0 | 1/5 | 5/8 | 0 |
| `CALLERS` | 27/75 | 1/6 | 1/23 | 3/39 | 1/32 | 2/20 | 24/170 | 8/40 |
| `CBO` | 6/8 | 0 | 4/6 | 7/8 | 6/8 | 5/7 | 29/43 | 18/32 |
| `CE` | 2/3 | 0 | 2/3 | 2/4 | 0 | 2/5 | 6/8 | 0 |
| `CHAIN_LENGTH` | 10/75 | 0 | 0 | 6/39 | 3/32 | 2/20 | 1/170 | 0 |
| `CLIENT_CLASSES` | 4/8 | 0 | 1/6 | 2/8 | 1/8 | 2/7 | 10/43 | 7/32 |
| `CLUMP_PARAMS` | 3/8 | 0 | 4/6 | 6/8 | 0 | 0 | 7/43 | 0 |
| `CM` | 5/8 | 1/2 | 0 | 2/8 | 2/8 | 3/7 | 14/43 | 3/32 |
| `CM_PAIRS` | 5/8 | 1/2 | 0 | 2/8 | 2/8 | 3/7 | 14/43 | 3/32 |
| `CPFD` | 2/8 | 0 | 0 | 1/8 | 0 | 1/7 | 4/43 | 0 |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `D` | 3/3 | 2/2 | 1/3 | 2/4 | 3/3 | 3/5 | 7/8 | 5/5 |
| `DELEGATIONS` | 1/8 | 1/2 | 0 | 0 | 0 | 1/7 | 2/43 | 1/32 |
| `DESCENDANT_RATIO` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `DIT` | 8/8 | 2/2 | 6/6 | 8/8 | 8/8 | 7/7 | 43/43 | 32/32 |
| `DUP_LINES` | 0 | 0 | 0 | 2/8 | 0 | 0 | 2/43 | 2/32 |
| `DUP_LINES_LOCAL` | 0 | 0 | 1/6 | 1/8 | 0 | 0 | 1/43 | 0 |
| `DUP_LINES_SIBLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `DUP_RATIO` | 0 | 0 | 0 | 2/8 | 0 | 0 | 2/43 | 2/32 |
| `FANIN` | 4/8 | 0 | 3/6 | 4/8 | 4/8 | 3/7 | 29/43 | 17/32 |
| `FANOUT` | 3/8 | 0 | 4/6 | 6/8 | 5/8 | 4/7 | 16/43 | 7/32 |
| `FDP` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `FDP_MAX` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `GAGD` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 3/32 |
| `GLOBAL_ACCESSES` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 3/40 |
| `HIT` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 9/43 | 3/32 |
| `IF` | 2/3 | 0 | 2/3 | 2/4 | 0 | 2/5 | 6/8 | 0 |
| `INDIRECT_DEPS` | 3/8 | 0 | 4/6 | 6/8 | 5/8 | 5/7 | 28/43 | 14/32 |
| `INHERITED_FIELDS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_MEMBERS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_REFUSED` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_OPS_USED` | 0 | 0 | 0 | 0 | 0 | 1/7 | 2/43 | 2/32 |
| `INHERITED_USED` | 0 | 0 | 0 | 0 | 0 | 1/7 | 0 | 0 |
| `IS_ABSTRACT` | 1/8 | 0 | 0 | 0 | 0 | 0 | 3/43 | 12/32 |
| `IS_ENUM` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `IS_INTERFACE` | 1/8 | 0 | 0 | 0 | 0 | 0 | 2/43 | 12/32 |
| `IS_STRUCT` | 0 | 1/2 | 0 | 0 | 0 | 3/7 | 0 | 20/32 |
| `IS_EXPORTED` | 0 | 0 | 0 | 8/8 | 6/8 | 4/7 | 0 | 32/32 |
| `LAA` | 71/75 | 6/6 | 23/23 | 37/39 | 30/32 | 18/20 | 151/170 | 30/40 |
| `LAA_MIN` | 6/8 | 2/2 | 6/6 | 6/8 | 7/8 | 6/7 | 36/43 | 28/32 |
| `LCC` | 6/8 | 2/2 | 3/6 | 4/8 | 4/8 | 4/7 | 30/43 | 28/32 |
| `LCOM` | 6/8 | 1/2 | 3/6 | 6/8 | 5/8 | 5/7 | 22/43 | 6/32 |
| `LCOM_H` | 4/8 | 1/2 | 6/6 | 8/8 | 7/8 | 6/7 | 24/43 | 16/32 |
| `MAX_CYCLO` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `MAX_DEP_IF` | 2/3 | 0 | 0 | 0 | 0 | 0 | 3/8 | 0 |
| `MAX_LOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 34/43 | 9/32 |
| `MIF` | 2/3 | 0 | 3/3 | 3/4 | 0 | 3/5 | 7/8 | 0 |
| `NCM` | 4/8 | 1/2 | 6/6 | 8/8 | 7/8 | 6/7 | 24/43 | 16/32 |
| `NDD` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 9/43 | 3/32 |
| `NIF` | 0 | 0 | 0 | 0 | 0 | 0 | 3/43 | 5/32 |
| `NNEW` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 33/43 | 17/32 |
| `NOA` | 6/8 | 2/2 | 6/6 | 8/8 | 8/8 | 7/7 | 25/43 | 19/32 |
| `NOC` | 3/3 | 2/2 | 2/3 | 3/4 | 2/3 | 3/5 | 8/8 | 5/5 |
| `NOC_TREE` | 3/3 | 2/2 | 2/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `NOI` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 3/43 | 5/32 |
| `NOM` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `NOM_ACC` | 5/8 | 1/2 | 2/6 | 3/8 | 4/8 | 1/7 | 25/43 | 3/32 |
| `NOM_NONACC` | 6/8 | 1/2 | 6/6 | 8/8 | 7/8 | 7/7 | 42/43 | 17/32 |
| `NOO` | 0 | 0 | 0 | 0 | 0 | 1/7 | 2/43 | 2/32 |
| `NOO_SUPERCLASS` | 0 | 0 | 0 | 0 | 0 | 1/7 | 1/43 | 0 |
| `NOPUBM` | 7/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `NPA` | 0 | 0 | 6/6 | 6/8 | 8/8 | 7/7 | 14/43 | 13/32 |
| `NPARAM` | 44/75 | 3/6 | 17/23 | 23/39 | 16/32 | 6/20 | 77/170 | 32/40 |
| `NSTATIC` | 1/8 | 0 | 0 | 0 | 0 | 0 | 1/43 | 0 |
| `NSTATIC_FIELDS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `PACKAGE_CYCLO` | 3/3 | 2/2 | 3/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `PACKAGE_LOC` | 3/3 | 2/2 | 3/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `RECURSIVE` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `RFC` | 4/8 | 1/2 | 1/6 | 2/8 | 1/8 | 2/7 | 12/43 | 4/32 |
| `SHARED_ATTRIBUTES` | 0 | 0 | 1/6 | 2/8 | 0 | 0 | 2/43 | 1/32 |
| `SYS_ABSTRACTNESS` | 1/1 | 0 | 0 | 0 | 0 | 0 | 1/1 | 1/1 |
| `SYS_AVG_COMPLEXITY` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_AVG_FANOUT` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_CALLS` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_COMPLEXITY` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_DUPLICATION` | 0 | 0 | 0 | 1/1 | 0 | 0 | 1/1 | 1/1 |
| `SYS_FREE_FUNCTIONS` | 0 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_GLOBALS` | 0 | 0 | 0 | 0 | 0 | 0 | 1/1 | 1/1 |
| `SYS_LOC` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_METHODS` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_NLOC` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_PACKAGES` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_PACKAGE_DEPS` | 1/1 | 0 | 1/1 | 1/1 | 0 | 1/1 | 1/1 | 0 |
| `SYS_TYPES` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_TYPE_DEPS` | 1/1 | 0 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `TCC` | 6/8 | 2/2 | 3/6 | 4/8 | 4/8 | 4/7 | 29/43 | 27/32 |
| `UNUSED_IMPORTS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `UNUSED_MEMBERS` | 6/8 | 1/2 | 5/6 | 6/8 | 4/8 | 7/7 | 18/43 | 11/32 |
| `WMC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `WMC_SUB` | 6/8 | 1/2 | 6/6 | 8/8 | 7/8 | 7/7 | 42/43 | 17/32 |
| `WOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |

## 6. The contract between metrics and rules

- A metric is a **pure function**: `MetricCalculator<Scope, T>` reads the model, never writes it;
- An id may only appear in a rule when it is **registered for the scope of that rule**; the rule
  loader rejects the rule instead of silently skipping the criterion at run time;
- **No threshold is hard coded**: every threshold lives in `resources/rules/*.yml`;
- Severity bands use the same expression language, with one extra `when` clause.

## 7. How to add a metric

1. Add a `MetricCalculator` inner class to the matching file in `core/metrics/impl/`:
   declare `id()`, `scope()` and `compute()`, and write the javadoc (the javadoc is the source of
   this document);
2. Register it in `core/analysis/Analyzer.defaultMetrics()`;
3. If it takes part in a criterion, use its id in a rule file;
4. Add assertions to the tests in `core/metrics/`;
5. Add a row to [`../metric-definitions.md`](../metric-definitions.md): definition, source and deviation are all mandatory;
6. If the metric cannot hold in some language, change the criterion in that language's rule set and
   write down the reason inside the rule file.

## 8. Traps (for whoever comes next)

1. **`WMC` and `WOC` carry the same value.** In the literature `WMC` is the method count and `WOC` the
   weighted one; this tool follows Lanza & Marinescu, so `WMC` is the sum of the complexities and
   `WOC` is a second name for it. `WOC` does **not** add the DIT term.
2. **`LCOM` is not the LCOM of Hitz and Montazeri**, it is `1 − LCC`. The literature version is `LCOM_H`.
3. **`CBO` is bidirectional** but does **not** count "being named in someone else's signature": that is
   usage, not coupling. `FANIN` carries that question.
4. **`FANIN` / `FANOUT` and `SYS_AVG_FANOUT` share a name but not a meaning**: the first two count per
   type, the last one per behavioural entity.
5. **`ATFD` counts a direct field read and a read through a getter alike**; only `ATFD_W` weights them
   (direct 2, through an accessor 1; **the weights are a convention of this tool and have no source that
   could be checked**, see C3).
6. **`DUP_LINES` judges blocks of five consecutive lines**, not single lines: a single line criterion
   would be dominated by noise lines such as `}`.
7. **`NLOC` has the same meaning at the method, type and system level**, and every frontend must agree.
8. **`LAA_MIN` only looks at the methods that touch at least one attribute**, otherwise the methods
   that return 1.0 would drag the minimum up.
9. **There is no source that can be checked for `MIF`; the item is settled**; it is declared as
   a tool-specific metric. Its relation to the instability of Martin 1994 is `1/(1+types/(CE+CA))` (see C2).
10. **`SHARED_ATTRIBUTES` is the type level shotgun surgery**; `CALLERS` is the method level high fan-in
    bottleneck. They are not the same thing.
11. **The inheritance family measures the hierarchy edge**: the interface that a class implements is **not one
    of its ancestors** - the edge between a class and an interface is the keeping of a promise and not an
    inheritance. The edge counts when the two ends belong to the same family (two classes, or two contracts),
    and the tree of the classes and the tree of the contracts are two trees of their own. **The coupling is
    not lost**: `CBO` / `FANIN` still count that interface, and `NOO` / `NOI` / `NNEW` still count the
    operations of the interface (that is "replacing", not "inheriting"). See section 4 and item 31 of section
    11 of the Metric Definitions.
