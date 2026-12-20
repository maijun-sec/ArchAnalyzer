> **English** | [../zh/frontend-capability-audit.md](../zh/frontend-capability-audit.md)

Frontend Capability Audit (Nine Languages)

> This document is an **audit table**. It lays out the syntax features of every
> supported language, states what has to be parsed in order to measure them, and
> compares that against what the implementation does today. Every row is a fact
> that can be checked, not an impression: the column Current implementation
> gives the file and the line, and the column Status gives the measured result.

> Conventions: every number and every conclusion in this document is the one that
> was measured at runtime, the same rule as the metric definitions document. Each
> row states the **nature of the gap**:
> - **Frontend gap**: the model contract can hold it, the frontend just does not
>   parse it - change the frontend;
> - **Contract gap**: the model contract has no place for it - change the core
>   contract first, then the frontend.

---

## 0. Method

1. **Syntax features**: for every language, the syntax that matters to design
   measures is listed in full, in seven groups: type and member declarations /
   control flow and branches / expressions and calls / inheritance and
   polymorphism / generics and templates / data carriers / what is specific to
   that language.
2. **AST construct**: each feature is written as what the frontend has to
   recognise - a branch node, a call node, a field access node, a declaration
   with a body, a type reference node. The measures are computed from the
   model, and the model is projected from the AST, so this column is the
   bridge between a feature and a measure.
3. **Current implementation**: file and line. Where something could not be
   settled, the entry says which files were read and why it could not be
   settled. Nothing is guessed.
4. **Gap**: feature / needed AST construct / what happens today (line) / which
   measures and rules are affected / severity / fix in one line.

Severity is decided by the **effect on the measures and the rules**, never by
the difficulty of the change:

| Severity | Meaning |
|---|---|
| High | a measure computes the wrong value, or a rule fires wrongly or misses a real problem - the conclusion cannot be trusted |
| Medium | a measure is systematically too small or too large, or a rule does not work for that language - the conclusion holds but has to be discounted |
| Low | not enough expressive power - one layer of information is missing, the existing measures are unaffected |

The output of the audit: the gap tables of the nine frontends
(section 3), the gaps that are common to several languages (section 4), the
order in which they are closed (section 5), and what has already been closed
and verified in this round (section 6).

---

## 1. The model contract: where the ceiling is

The nine frontends project their language onto one shared core contract. What
the contract can hold is what the frontends can express; what it cannot hold
no frontend can express, however good it is. That layer comes first.

| Where in the contract | What it can hold | Source |
|---|---|---|
| Package | name, parent, outgoing and incoming dependencies between packages | `arch-analyzer-core/src/main/java/io/archanalyzer/core/model/PackageNode.java` |
| Type | name, kind (class/interface/enum/struct/record/annotation), whether it is abstract, **whether it is exported**, base types and subtypes | `model/TypeNode.java` |
| Member (behaviour) | cyclomatic complexity, LOC/NLOC, parameter types, is-constructor, is-static, visibility, is-accessor, data it reads, methods and types it calls, types it references, maximum nesting depth, call chains, source line hashes, return type | `model/BehaviouralNode.java` |
| Field (structure) | name, owning type, static, type, visibility, the accessor that reads it | `model/StructuralNode.java` |
| Relations | `ACCESS` / `CALL` / `REFER` / `INHERIT` / `GLOBAL_ACCESS` | `model/RelationKind.java` |
| Reference counts | four kinds: `TYPE` / `FIELD` / `CALL` / `INHERIT` / `GLOBAL` | `model/ReferenceKind.java` |

**What the contract cannot hold, and therefore what no frontend can express**
(these are contract gaps):

- generic type arguments and type parameters - who is the T of `List<T>` or
  `Box<T>`;
- the members of an enum and its constants (apart from the convention that has
  by now settled across the frontends, that an enum constant is an attribute);
- overloads - only one of several declarations of the same name is modelled;
- properties - the layer of state that is not a getter or a setter;
- exceptions and error handling - the type that is thrown, the type that is
  caught;
- closures and function values - lambdas, function pointers, the
  implementation of a functional interface;
- the role of a member - the `build()` of an ArkTS component, the lifecycle
  methods of ArkTS, the `main` of Java, the `init` block of Kotlin;
- annotations and decorators as facts of the model - the `@Override` of Java,
  the `@Component` of ArkTS, the `@Injectable` of TypeScript;
- local variables - only their types reach the model, the variables
  themselves are not modelled.

> Conclusion: **generics and enums are not frontend gaps, they are contract
> gaps**. A frontend can parse them, but the model has nowhere to put them, so
> they degrade into merging by name - the C++ frontend giving `Box<bool>` a type
> of its own is what that limitation leads to. Expressing generics properly
> means changing the core contract first.

---

## 2. What the measures need from the AST

Every measure reads a handful of fields of the model, so **the AST facts it
needs are fixed**. The audit reads this table backwards: when a measure is
inaccurate for a language, the AST fact it needs was not parsed.

| Measure | What it reads from the model | The AST facts it therefore needs |
|---|---|---|
| CYCLO (cyclomatic complexity) | member complexity | one decision point per branching construct (every branch of an if/else, every case, every loop, the conditional operator, every operand of && and \|\|, every catch) |
| LOC / NLOC | member LOC/NLOC | the first and last line of the body and the lines of code in it |
| MAX_NESTING | member maximum nesting depth | every construct that opens a nesting level |
| WMC / NOM | member complexity, number of methods | how many methods there are and the complexity of each |
| ATFD / AFD | the foreign fields a member reads | field access nodes, and the ability to tell a field of its own type from a field of somebody else's |
| FDP / LAA | the fields a member reads, the types it touches | field access nodes and type reference nodes |
| CBO / FANOUT | the methods and types a member calls | call nodes - who is called, and whose it is |
| RFC / CALLERS | the methods a member calls, who calls it | call nodes, in both directions |
| DIT / ANCESTORS / NDD / HIT | the base types and subtypes of a type | inheritance edges - the parser has to know which class extends or implements which |
| NOC / NOC_TREE | the types of a package and the inheritance tree | type ownership and inheritance edges |
| NPARAM | member parameter types | parameter declaration nodes and their types |
| UNUSED_MEMBERS | the set of called methods | call nodes |
| GLOBAL_ACCESSES | global access edges | read and write nodes of package and file level variables |
| CLUMP_PARAMS | the set of parameter types | parameter types - they have to be comparable by type even when they are equal |
| LCOM / CM / NCM | the connections between members and to the outside | call edges and field access edges |
| MESSAGE_CHAINS | the call chains of a member | the structure of nested calls (a().b().c()) |
| INHERITED_FIELDS / INHERITED_USED / INHERITED_OPS_USED | the members of a base type and the members that use them | inheritance edges plus member level field accesses and calls |
| DELEGATIONS | the methods a member calls | call nodes |

**How to use this table**: for a language, ask row by row whether the measure
is right for it, and when it is not, which AST fact was missing. The answer is
one row of a gap table.

---

## 3. The gap tables of the languages

Below are the eight tables the audit produced. The last row of each table
summarises the low severity gaps: they do not change the value of an existing
measure, only what the model can express, so they are not listed row by row.

### 3.1 Java (`arch-analyzer-java`, 26 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| Nested and inner classes | a member type declaration has to reach the **reference resolution** pass | The types and the members are registered (`JavaParserFrontend.java:379-380, :544-545`), but the resolution walks only `unit.getTypes()` (`:709-711`) and only `getMethods()` (`:761`) | an inner class contributes zero CALL, ACCESS, REFER and INHERIT edges; ATFD, FDP, LAA, TCC, LCC, CBO, RFC and the package graph are all distorted | High | recurse into `nestedTypes(declaration)` in the loop at `:761`, the way `registerMembersOf` does; **done** (`JavaModernSyntaxTest`, 4 cases) |
| Constructor bodies | a constructor body resolved like a method body | The constructor is registered as a member (`:522-541`) but never resolved - the loop at `:739` only walks `getMethods()` | the call graph, CBO/FANOUT, RFC, `DELEGATIONS` to MIDDLE_MAN, NNEW/NOO, package dependencies | High | add `declaration.getConstructors()` to the loop at `:739`; **done** (`JavaModernSyntaxTest`, 4 cases) |
| switch **expressions** | the `SwitchExpr` node, which is a **different class** from `SwitchStmt` | `CyclomaticComplexityVisitor` overrides `visit(SwitchStmt)` (`:46`) but not `SwitchExpr` | every arm of a switch expression is zero decision points - CYCLO and WMC are systematically low, which moves COMPLEX_METHOD, BLOB_CLASS and GOD_CLASS | High | add a `visit(SwitchExpr)` that mirrors `:46-55`; **done** (`JavaModernSyntaxTest`, 4 cases) |
| Object creation `new X()` | an object creation node - a call to the constructor plus a dependency on the type that is created | `resolveBody` only sweeps `FieldAccessExpr`, `NameExpr` and `MethodCallExpr` (`:753`, `:780`, `:807`) | `new Order()` is neither a call nor a type reference - CBO, FANOUT, RFC, CALLERS, CLIENT_CLASSES and package cycles all miss it | High | resolve `ObjectCreationExpr` to its `ResolvedConstructorDeclaration` and record it as a call; **done** (`JavaModernSyntaxTest`, 4 cases) |
| Local variable declarations | a variable declaration expression - its type is a type reference | `VariableDeclarationExpr` is never swept | `Order o = new Order();` produces no REFER edge and the coupling of the local type is lost | High | sweep `VariableDeclarationExpr` and record the declared type with `recordTypeReference` (`:1014`); **done** (`JavaModernSyntaxTest`, 4 cases) |
| Method references `Type::method` | a method reference node - a call site without a call expression | Never visited; `CallChainExtractor` only walks `MethodCallExpr` (`:41`) | CALLERS is undercounted and UNUSED_MEMBERS overcounted, which makes SPECULATIVE_GENERALITY report false positives | High | resolve `MethodReferenceExpr` and record it as a call to the referenced member |
| Lambdas | a lambda node with its own parameter list and body | The body is traversed, so the calls land on the host method (`:807`), but the **parameters of a lambda are not the parameters of the method**, and the lambda is not a member | NPARAM and LONG_PARAMETER_LIST, CLUMP_PARAMS, CYCLO (the body of a lambda inflates the host), UNUSED_MEMBERS | Medium | record the parameters of a lambda separately, or model the lambda as a member of its own |
| The compact constructor of a record | `CompactConstructorDeclaration`, a distinct node type | Never read; `getConstructors()` does not return it, so a record with validation has **no constructor member** | NOC, NNEW, NOM, the LOC and complexity of the constructor | Medium | walk `RecordDeclaration.getCompactConstructors()` and register each one |
| The synthetic accessors of a record | a component becomes a field and an accessor | A component becomes a field (`:451`) **and** an accessor (`:462`) | every record with four or more components satisfies DATA_CLASS (`class-flaws.yml`: noa>=3, nom_acc>=4), while the advice of that very rule says to replace the class with a record | Medium | either exempt `TypeKind.RECORD` from DATA_CLASS, or drop the advice |
| Enum constants with a class body | an enum constant and its class body | Only the constant itself is registered as a static PUBLIC field (`:428-438`); `getClassBody()` is never read | NOM, WMC, LOC, the coupling of a behaviour specific enum | Medium | register the class body of the constant as a nested type, or at least its methods |
| Anonymous and local classes | the anonymous class body of an object creation node; a local type declaration in a block | Never visited; and **the symbol solver cannot give an anonymous class a name** - it reports the type that stands around it as the type that declares the field, so the frontend looked for the name among the attributes of that type, did not find it and reported a **false gap** | whole classes of behaviour are invisible: LOC/NLOC, WMC, coupling, NOO/NNEW; and every field access of an anonymous class is a false gap | High | **the false gaps are fixed**: the frontend looks at the anonymous class bodies that enclose the access (from the innermost one outwards), and a name that one of them declares is no gap - the reference is counted and resolved, but **no edge is drawn** (the model holds no owner for an anonymous class, and a wrong edge is worse than no edge). **The anonymous class itself is still not in the model**: the type count, its methods and its complexity are still invisible. The regression test is `JavaAnonymousClassTest`, 2 cases; with the fix reverted the sample reports two gaps. Measured on a real project (the `java.util` package of the JDK 25, 369 files / about 101 000 lines of code): the unresolved references went from 729 to 493, and the completeness from 99.03% to **99.34%** |
| Static and instance initializer blocks | an initializer declaration - a member of a type that is neither a field nor a method nor a constructor | Not in `getFields()`, `getMethods()` or `getConstructors()` | the code of an initializer block - often a large static map - is invisible: LOC, NLOC, WMC, the LOC of a class and BLOB_CLASS | Medium | walk `declaration.getMembers()` for `InitializerDeclaration` |
| The guard of a pattern switch | the guard expression of a switch entry | Never read, so the guard is zero decision points and only the labels of the arm count (`:48`) | CYCLO, WMC, COMPLEX_METHOD | Medium | add the guard to the contribution of the entry |
| `try` counted as a decision point | - | `CCV:42` adds one for the try and `CCV:41` adds one per catch, so a try with two catches costs three - while the metric definitions of this repository list catch and not try | CYCLO and WMC are above the written convention, which shifts the thresholds of COMPLEX_METHOD, GOD_CLASS and BLOB_CLASS | Medium | done: the increment of `visit(TryStmt)` is gone - the other frontends (Python, Kotlin, TS, ArkTS) and the written convention count catch and not try |
| Annotations | an annotation node on a declaration, member values, meta annotations | **The Java module has no `AnnotationExpr` handling at all**; only the annotation *type* is modelled (`kindOf` `:404-405`) | `@Override` cannot be used to detect an override (NOO/NNEW/TRADITION_BREAKER fall back to matching name and arity, `:490-491`); DTO and entity stereotypes are invisible | Medium | read the annotation names of declarations and members and expose a few as facts, such as `isOverride` and `isEntity` |
| Sealed types and permits | the list of permitted subtypes and the sealed and non-sealed modifiers | `getPermittedTypes()` is never called (`:702-708` reads only extended and implemented); the INHERIT edge still exists from the subclass side | an exhaustive match cannot be validated, and a sealed hierarchy is modelled as an ordinary one | Medium | read the permitted list and record the sealedness as a fact of the type |
| Generic type parameters | the type parameter list of a type or a method | `getTypeParameters()` is never called, and a type variable as a parameter type is skipped (`resolved.isTypeVariable()`, `:1029-1034`) | `class Box<T>` looks like it depends on nothing | Medium | record the type parameters and their bounds |
| try-with-resources | the resource declarations inside the try node | Treated as an ordinary try: the types of the resources produce no reference and `close()` counts only when it is written out | CYCLO, the CBO and REFER of the resource type | Medium | record the resource types and the implicit `close()` call |
| The binding of an `instanceof` pattern | an instance of expression with an optional pattern | `InstanceOfExpr` is never visited and the narrowed type produces no type reference | REFER and CBO for the narrowed type | Medium | record the type of the pattern as a reference |
| Overloads that differ only by varargs or generics | the identity of a member is `name(paramCount)` | The FQN is `name(paramCount)` (`:512-513`), so `f(String)` and `f(String...)` collide; `findByQualifiedName` returns null when the name is ambiguous (`JavaModelBuilder.java:232-246`) | the CALL edge is lost - CALLERS, UNUSED_MEMBERS, coupling | Medium | give the member name a parameter type fingerprint, or keep the whole descriptor |
| Low severity (19 gaps) | wildcards and type arguments, the varargs flag, the physical line count of text blocks, primitives and their wrappers, interface constants, the default value of an annotation, boxing, the `is` and `has` accessors that do not require the field to exist | | | Low | listed row by row in the appendix of section 3.1 |

### 3.2 Python (`arch-analyzer-python`, 37 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| Comprehensions and generator expressions | `ast.ListComp/SetComp/DictComp/GeneratorExp` plus `ast.comprehension.ifs` | `ast_dump.py:412` reads `node.ifs`, but a comprehension node has only `elt` and `generators` - an AttributeError turns **the whole file** into an error entry | every measure (the file disappears): WMC, CYCLO, LOC, CBO, ATFD, and every type and member in it | High | walk `node.generators` and read `ifs` from each `ast.comprehension` |
| `match` and `case` | `ast.Match` plus `ast.match_case`, which has **no `lineno`** | `ast_dump.py:387` uses `case.lineno` - an AttributeError, and the whole file is lost | the same, and the intended decision per case is unreachable code | High | take the line from `case.pattern.lineno`, or fall back to `case.body[0].lineno` |
| Imports are not facts | `ast.Import`, `ast.ImportFrom`, `ast.alias` | Not collected at all; the package dependencies come only from `member.calledTypes()` (`PythonFrontend.java:1332-1353`) and unused imports are found by text (`:527-632`) | CYCLIC_DEPENDENCIES, SAP_BREAKER and UNSTABLE_DEPENDENCIES fail; CBO, AFD and GOD_CLASS are too small | High | add an `imports` list to `PythonFacts.SourceFile` and turn each import into a package edge and a REFER; **done** (`PythonImportDependenciesTest`, 5 cases) |
| Nested functions, closures and lambdas | an `ast.FunctionDef` or `ast.Lambda` inside a body | `ast_dump.py:304-307` returns at once on a definition: the inner body is never walked and the inner function is never a member; the call to it is recorded but has no owner (`PythonFrontend.java:1162-1179`) | WMC, NOM, CYCLO, WMC_SUB, DEEP_NESTING, MESSAGE_CHAINS, CBO, DATA_CLASS, SPECULATIVE_GENERALITY | High | give `dump_callable` a scope stack and dump a nested definition as a member of the enclosing member |
| Subscript access `obj[k]` | `ast.Subscript` with `value` and `slice` | `walk` has no `ast.Subscript` branch, so it falls through to `:508` - no access and no call | ATFD, FDP, LAA, FEATURE_ENVY, INTENSIVE_COUPLING, GOD_CLASS (afd), SHARED_ATTRIBUTES - the metric moves in the **wrong direction** | High | handle `ast.Subscript`: record the container attribute as an access and walk `value` and `slice`; **done** (`PythonSubscriptAccessTest`, 3 cases) |
| Dynamic attributes `setattr(o, "x", v)` | `ast.Call` whose function is an `ast.Name` of `setattr`, `getattr` or `delattr`, plus a literal attribute name | `walk` has no such branch, so the attribute does not enter the model and the access builds no edge | NOA, ATFD, FDP, LAA, FEATURE_ENVY, INTENSIVE_COUPLING - the metric moves in the **wrong direction** | High | recognise the three builtins: when the name is a literal, a write on the receiver is recorded as an instance attribute of the class, and a read or a write is recorded as a data access; **done** (`PythonDynamicAttributeTest`, 4 cases). The dictionary style attribute `obj.__dict__["x"]` enters the model as well: **done** (`PythonDictStyleAttributeTest`, 4 cases) |
| The other shapes of module level state | `ast.AugAssign`, tuple targets, `ast.For.target`, `ast.withitem.optional_vars`, `ast.ExceptHandler.name`, `ast.NamedExpr.target` | Only an `ast.Assign` or `ast.AnnAssign` with a single `ast.Name` target becomes a global (`ast_dump.py:107-126`) | GLOBAL_DATA_ACCESS, CROSS_PACKAGE_GLOBAL_ACCESSES, the GAGD family, GLOBAL_ACCESSES | High | collect every `ast.Name(Store)` at module scope |
| dataclass, NamedTuple and TypedDict | `ast.ClassDef.decorator_list`, `bases`, `ast.AnnAssign` | The fields are recorded as **static class attributes** (`ast_dump.py:138,152`); the generated `__init__` is not modelled; the kind stays `CLASS` (`PythonFrontend.java:173`) | DATA_CLASS, NOA, NSTATIC_FIELDS, NOM, WMC, IS_STRUCT and IS_ENUM are always 0 | High | record the fields of a dataclass as instance attributes and synthesise the generated `__init__` |
| `super()` calls | `ast.Call` whose function is an attribute of a `super()` call | the extractor marks the access that goes through a call of `super`, and the frontend looks the name up in the ancestors of the type | INHERITED_OPS_USED, REFUSED_BEAST, TRADITION_BREAKER, NOC, INHERITED_USED | - | **done**: the read of a field of an ancestor through `super()` is recorded as a read of the own data of the member (D87); the regression test is `ReachMetricAuditTest` (4 cases) |
| Framework base classes: Enum, Protocol, ABC | the framework base names in `ast.ClassDef.bases` | `isBuiltinBase` (`PythonResolver.java:236-238`) does not know them, so they are looked up in the project and reported as **unresolved INHERIT references** (`PythonFrontend.java:888-893`) | the completeness of INHERIT, DIT, ANCESTORS, UNDERUTILIZED_INTERFACE, DISTORTED_HIERARCHY | Medium | add `Enum`, `ABC`, `Protocol`, `NamedTuple`, `TypedDict` and `Generic` to the set of builtin bases |
| A metaclass such as `metaclass=ABCMeta` | `ast.ClassDef.keywords` | Never read (`ast_dump.py:169-176`); `isAbstract` only sees whether a decorator name contains abstract (`PythonFrontend.java:302-311`) | IS_ABSTRACT, UNDERUTILIZED_INTERFACE, SYS_ABSTRACTNESS | Medium | read `ClassDef.keywords` and treat `ABCMeta` as abstract |
| `with` and `async with` | `ast.With`, `ast.AsyncWith` | Not a case in `walk`, so no block is opened (`:508`) | MAX_NESTING, DEEP_NESTING, BLOB_CLASS, GOD_CLASS | Medium | add a `with` block - in Python it really is a nesting level |
| Lambdas | `ast.Lambda` | Not a member; the body is walked **inline into the enclosing method** (`:508`) | CYCLO, WMC, NOM, MESSAGE_CHAINS, COMPLEX_METHOD | Medium | treat a lambda as an anonymous member of the enclosing scope, or at least keep its body out of the complexity of the enclosing member |
| `async` and `await` | `ast.AsyncFunctionDef`, `ast.Await` | The `async` flag is in the facts (`ast_dump.py:233`) but the **Java side never reads it**; `await` is not a decision | CYCLO, COMPLEX_METHOD, WMC | Medium | use the `async` flag and count `await` as a decision point |
| Global reads found by a text scan | an `ast.Name(Load)` that resolves to a module global | the reads are taken from the parse tree: the scope of the member is collected with the `ast` module of CPython, a `global` declaration says that the name **is** the global, and an attribute of the own type is never a global - the text scan is gone | GLOBAL_DATA_ACCESS, CROSS_PACKAGE_GLOBAL_ACCESSES, GAGD | - | **done** (D86); the regression test is `PythonGlobalScopeTest` (4 cases) |
| Type hints | `ast.Constant` annotations, `ast.Subscript` annotations, `ast.ClassDef.type_params` | `cleanAnnotation` (`PythonResolver.java:289-323`) takes the **first** argument of a subscript (`dict[str, Order]` becomes `str`), does not unquote, and ignores `TypeVar` and `Self` | CBO, DATA_CLUMPS, the completeness of REFER, COUPLED_TYPES | Medium | unquote the string annotations, keep **all** the arguments of a subscript and resolve a `TypeVar` to its bound |
| The arity of a call | `ast.Call.args` and `keywords` | `PythonFacts.Call` has no arity (`PythonFacts.java:173-178`) and `findMethod` refuses an ambiguous name, so a call to one of two same named methods is dropped | CBO, CALLERS, UNUSED_MEMBERS, SPECULATIVE_GENERALITY, SHARED_ATTRIBUTES | Medium | **done**: the `Call` fact carries the number of arguments (`argument_count` in `ast_dump.py`) and the member is found by name **and** arity; with an override (a class that overrides a method of its base) the call lands on the override, and when the arity is still ambiguous the link is still not made. The regression test is `PythonOverloadArityTest` (2 cases) |
| Two module level functions with the same name and arity | - | The second is **dropped with a warning** (`PythonFrontend.java:338-348`) | NOM, WMC, CYCLO, call edges, the FREE_FUNCTION counts | Medium | qualify the FQN of a free function with the module path instead of the bare name |
| Unannotated parameters | `ast.arg.annotation == null` | The **name** of the parameter was used as its type | DATA_CLUMPS compares names instead of types, the read on the parameter in the body is invisible | Medium | ✅ fixed: the list of the parameter types keeps the arity of the signature, and the entry of a parameter whose type is not known is **null** (a name is not a type); the core counts only the parameters whose type is written down when it looks for the pairs that travel together. **The type comes from the call sites**: when the call sites agree, a parameter without an annotation is typed by the object the caller hands over. Regression tests `PythonParameterTypeTest` (3 cases), `UnknownParameterTypeTest` (3 cases), `PythonGivenParameterTypeTest` (4 cases) |
| Nested classes | an `ast.ClassDef` inside a class body | Never reported (`ast_dump.py:130-176` scans only the direct body) | every type level measure: NOM, NOA, WMC, TCC, CBO, DIT | Medium | dump nested classes as types of their own, with a qualified name |
| Class level `AugAssign` and read only attributes | an `ast.AugAssign` in a class body; an `ast.Attribute(Load)` on `self` | `ast_dump.py:133-157` misses `AugAssign`, and only **written** instance attributes become fields (`:488-499`), so a read only attribute turns into an unresolved FIELD gap (`PythonFrontend.java:1116-1121`) | NOA, DATA_CLASS, INHERITED_FIELDS, REFUSED_BEST, completeness | Medium | add `ast.AugAssign` to the class attribute scan and record a read only `self.x` as a field too |
| Two variables that call each other | two variables whose value is a call, and the receiver of that call is another variable | the resolver follows the calls while it looks for the type of a variable (`ownerOfVariable → ownerFromReturnType → findCallee → resolveOwnerOf → resolvePath → ownerOfVariable`), and **the call part of that chain has no guard** - the set of the names on the way covers the variable part only | **the analysis fails outright** (StackOverflowError): a real project (the standard library of Python 3.15) holds such a pair, the sample projects are too small to show it | High | done: the guard runs through the whole chain (a name that comes back stops the walk), and the type of such a pair of variables is **not known** (skipped, never guessed). The regression test is `PythonRecursiveTypeTest` (4 cases); with the fix reverted all four report an error |
| A path that is nothing but dots (`...`) | the Ellipsis of `ast.Constant` | `resolvePath` reads the first segment of the split right away, and the split of `...` is empty | **the analysis fails outright** (IndexOutOfBoundsException) | High | done: a path that does not split says nothing |
| A container read as the type of its elements | a subscript annotation (`list[Item]`) | `cleanAnnotation` takes the **first** argument of a subscript, so `list[Item]` becomes `Item`: the attribute is typed as a type of the project, `items.append(item)` becomes a call against the project, and `-> list[Item]` becomes "returns an Item" | the completeness (the FIELD, CALL and TYPE gaps), and the coupling measures read the attributes of a list as if the list were an item | High | **done**: the builtin containers (`list`, `dict`, `set`, `frozenset`, `tuple`, `bytearray`) are read as themselves; **the element type is not lost** - a subscript (`products[0].sku`) still reaches the element and is still the data access that the coupling measures are computed from, which is the reading the Java frontend has for a `List<Order>`. The regression test is `PythonBuiltinTypeTest` (3 cases) |
| The exceptions of the language taken for types of the project | a base of the `Exception` family in `ast.ClassDef.bases` | `isBuiltinBase` knew only `object` and a few containers, so `class MyError(ValueError)` looked for a `ValueError` in the project and, not finding one, reported an **unresolved INHERIT reference** | the completeness of INHERIT, DIT, ANCESTORS, DISTORTED_HIERARCHY | High | **done**: the whole exception hierarchy of Python 3.15 is a list of the builtin bases (Python 3.15 keeps its exceptions in the interpreter, so there is no Python source for them); **a name that the module declares or imports is still a type of the project**. The regression test is `PythonBuiltinTypeTest` |
| A module level alias broke the inheritance chain | `ast.Assign` (`Alias = Base`) | The facts of a module level assignment carried no value, so the alias could not be resolved: the base class was reported as a gap, and the methods of the base class were lost with it | the completeness of INHERIT, the measures of the inheritance family, a coupling that is too small | High | **done**: the facts of a module level assignment carry what the module assigns to the name, and the frontend follows the alias where the module that binds it stands; the walk ends when it comes back to a name it has already been - two names that stand for each other say nothing about a type. The regression test is `PythonTypeAliasTest` (2 cases) |
| A method of the class counted as a missing attribute | the read of an `ast.Attribute` whose name is a method | `self.callback` reads the bound method, and the source looks the same as the read of an attribute, so the frontend looked for the name among the attributes, failed, and reported a FIELD gap | the completeness (the FIELD gaps), ATFD, FDP, LAA | High | **done**: a name that the class, or one of its bases, holds as a member is a member of the class, and its absence from the attributes is not a gap in the model; the reference is counted and resolved, and it is not an access of data - a method is not data. The regression test is `PythonMemberReferenceTest` |
| The call lands on an attribute that holds a callable | `self.on_done()`, an attribute that holds a callable | The frontend looked for the name among the methods only, failed, and reported a CALL gap, although the class holds the attribute | the completeness (the CALL gaps), ATFD, FDP, LAA, UNUSED_MEMBERS (the attribute looks unused) | High | ✅ fixed: the attributes take part in the lookup too; the reference is counted and **recorded as a data access** (the attribute really is read, otherwise it would look unused). Regression test `PythonCallbackNameTest` (1 case) |
| The class leaves the member to the derived classes | `self.acquire()` in a mixin; the `self._selector` that a base class reads | The frontend looked for the name in the class that was written only, failed, and reported a gap, although the project holds the member in the class that derives from it | the completeness (the CALL and FIELD gaps) | High | ✅ fixed: the classes that derive from it are looked at as well; the reference is counted, but **no edge is drawn** (the frontend cannot say which of them holds the member, and a wrong edge is worse than none). Regression test `PythonMixinNameTest` (1 case) |
| The attributes of an exception of the language | `self.args`, which comes from `BaseException` | The frontend did not find the name among the attributes and reported a FIELD gap, although the language writes the name | the completeness (the FIELD gaps) | Medium | ✅ fixed: the frontend knows which classes derive from an exception of the language (the exception system is already among the builtin base classes), so the attributes of an exception (`args`, `with_traceback`, `add_note`) belong to the language. Regression test `PythonExceptionAttributeTest` (1 case) |
| Low severity (9 gaps) | `assert` and `raise` are not branches, a property is a method and not an attribute, the name of a call shaped decorator comes from the unparsed call, the dunder methods, `__slots__` and `__all__`, mutable default arguments, name mangling (`_Class__x`), `global` and `nonlocal` | | | Low | listed row by row in the appendix of section 3.2 |

> **Confirmed correct, and therefore not gaps**: an `elif` is a decision but not a
> nesting level (`ast_dump.py:311`); a `try` opens a block and every `except` is a
> decision (`:358-376`); a short circuit counts per operator (`:399-409`); a
> conditional expression is a decision (`:392-397`); the `else` of a `for` or a
> `while` is not a decision; `@staticmethod` removes the receiver; `@classmethod`
> keeps `cls`; `__init__` is the constructor.

### 3.3 C++ (`arch-analyzer-cxx`, 21 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| Whether it is C or C++ decided by the extension | the language actually used for the parse (`-x c++` against `-x c`) | `C_EXTENSIONS={`.c`,`.h`}` (`ClangFrontend.java:167`) and `isCpp()` (`:3197-3202`) decide from the file that is parsed, while the `-x` flag comes from the **owning translation unit** (`:1538`) - so a `.h` of a C++ project is parsed as C++ but marked as C | NPA, the visibility measures, the many public attributes branch of DATA_CLASS, the noa of SHOTGUN_SURGERY, UNDERUTILIZED_INTERFACE | High | done: take the language from the `-x` flag that was really used, not from the extension |
| The constants of an enum are not state | `CXCursor_EnumConstantDecl` as an attribute of the enum | `ENUM_CONSTANT_DECL` is declared in `CursorKind.java:51` and never used; only `FIELD_DECL` and file scope variables become attributes (`:1256-1280`), and a read of a constant is dropped because the kind is not `FIELD_DECL` (`:2864-2868`) | NOA, NPA, ATFD, LAA, FDP, DATA_CLASS | High | done: accept `ENUM_CONSTANT_DECL` wherever `FIELD_DECL` is accepted today, as a public attribute of its enum - the Java frontend already does this |
| The members of an anonymous struct or union become package globals | a field whose parent is an unnamed aggregate belongs to the **nearest named enclosing type** | An anonymous union has a blank name, so it is not registered as a type (`:1086`); the parent of its fields is therefore not a type, `owner == null`, and they become package attributes (`CxxModelBuilder.java:126-129`); `globalsOf` (`:2082-2092`) then collects them as global variables and `linkGlobalAccesses` (`:2047-2070`) reports the reads as global accesses | false positives of GLOBAL_DATA_ACCESS, the NOA and NPA of the class, package attributes, the GAGD family | High | done: when the parent of a field is an unnamed aggregate, attribute it to the nearest named enclosing type |
| Static data members are dropped | a `CXCursor_VarDecl` whose semantic parent is a record | The attribute loop accepts only `FIELD_DECL` and file scope variables (`:1259`); a static data member of a class is a `VAR_DECL`, so it is neither and is dropped; `cursorIsStatic` is only read for methods and `FIELD_DECL` (`:647-650`) | NOA, NSTATIC_FIELDS (`MethodShapeMetrics.java:217-229`), the `noa == 0` branch of UTILITY_CLASS fires on classes that do have state | High | done: accept a `VAR_DECL` whose semantic parent is a type as a static attribute of that type |
| Lambdas are not members | a closure cursor (`CXCursor_LambdaExpr`) as a member with its own complexity, calls and accesses | There is no lambda kind (`CursorKind.java`); the visitor recognises only type, namespace and base specifier kinds (`:408-465`) and recurses; the body of a member is located by **source range** (`enclosingMethod` `:2551-2569`) and the complexity counts every decision cursor inside that range (`:2610-2647`) | CYCLO and WMC, ATFD/FDP/LAA, MESSAGE_CHAINS, NOM, SYS_FREE_FUNCTIONS | High | model a lambda as a member of the enclosing type and compute the complexity over the **cursor subtree** instead of the line range |
| Complexity computed by line range instead of by cursor subtree | the cursor subtree of the method | The complexity loop sweeps every cursor of the file that falls inside the range of the method (`:2632-2669`), so a local class or a nested lambda inside a method is counted **twice** - once for the inner member and once for the outer one. The Java frontend walks the tree (`CyclomaticComplexityVisitor.java:58-86`) | CYCLO, WMC, BLOB_CLASS, COMPLEX_METHOD, DEEP_NESTING | Medium-high | compute the complexity by walking the cursor subtree of the method |
| `friend` is invisible | `CXCursor_FriendDecl` as a relation - this member may touch the private state of that type | There is no friend kind; the friend function is not a member, but the private fields it reads are ordinary field accesses (`:1305-1313` to `:2864-2888`), so they count as **foreign** data (`CxxModelBuilder.java:202-216`, `isOwn` `:252-255`) | ATFD, FDP, LAA, and false positives of FEATURE_ENVY and INTENSIVE_COUPLING | Medium | record the friend relation and count the accesses of the friend as own data of the befriended type |
| Macros and preprocessor branches | macro definition and expansion cursors and inclusion directive cursors | There are no macro or inclusion kinds; the visitor ignores them (`:430-487`); the inclusions are only read to find the compile flags of a header (`LibClang.java:624-642`) | LOC and NLOC, CYCLO, duplicated code, the accuracy audit - the tool reports the complexity of **one** build configuration | Medium | record the macro definitions and expansions and the inclusion directives so that macro generated code and include edges can be attributed |
| Indirect calls through function pointers | a call whose callee is a variable of function pointer type | The call is recorded with the **variable** as its target (`:1275-1282`); the owner type is unknown, so the call is neither resolved nor counted as a gap (`:2713-2752`) and the name lands in `calledMethods` | RFC, MESSAGE_CHAINS, the completeness audit | Medium | flag the indirect calls and keep them out of RFC, or mark them unresolved with the right reason |
| virtual, override and final not modelled | `clang_CXXMethod_isVirtual`, bound at `LibClang.java:164,785-791` but **never called** | NOC is computed by name and arity (`RelationShapeMetrics.java:72-125`, `BehaviouralNode.java:448-450`), so a C++ method that *hides* a base method of the same arity counts as an override | NOO, NNEW, NOI, and TRADITION_BREAKER | Medium | pass the virtual flag into the model and keep the non virtual methods of the same arity out of NOO and NNEW |
| Nested classes get the wrong package | the package of a type that is nested in a type | `packageOf` only handles a `NAMESPACE` parent (`:2524-2543`), so a class nested in a class falls back to the directory package, while its FQN is built through the outer class (`:1067-1078`, `:2503-2521`) | the package measures (CE, CA, IF), SAP_BREAKER, UNSTABLE_DEPENDENCIES | Medium | resolve the package of a nested type through the package of its enclosing type |
| The C idiom `typedef struct {…} Foo;` | a record whose spelling is empty but whose typedef gives it a name | Types with a blank spelling are skipped (`:1064`) | everything about that type | Medium | resolve the name of an unnamed record with `clang_getTypedefNameForAnonDecl` before skipping it |
| The default is not C++20 | concepts, requires, modules, coroutines | The default flags are `-xc++ -std=c++17` and `-xc -std=c11` (`CompileDatabase.java:281-290`), and there is no concept kind | everything, for a C++20 codebase without a compile database | Medium | default to `-std=c++20` and add the concept kinds |
| Low severity (8 gaps) | `const` and `volatile` members, scoped enums and the base type of an enum, variadic parameters, aggregate initialisation, include edges not recorded, `noexcept`, `constexpr`, `inline` and `explicit`, `goto` and labels, VLAs and K&R definitions | | | Low | listed row by row in the appendix of section 3.3 |

> **The gap in the test resources**: in `arch-analyzer-cxx/src/test/resources` the
> tokens `switch`, `case`, `try`, `catch`, `enum`, `union`, `lambda`, `operator`,
> `friend`, `typedef`, `using`, `#define` and `#if` appear **zero times**. That
> is why the high severity gaps above could stay in the code for so long.

### 3.4 TypeScript and JavaScript (`arch-analyzer-typescript`, 18 gaps)

TypeScript and JavaScript share one extractor (`ts_model.js`); only the
thresholds of the rules differ.

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| A `type` alias | `TypeAliasDeclaration`, `TypeLiteralNode` | Not handled at all: `collectStatements` knows class, interface, enum, namespace, function and variable (`ts_model.js:703-738`), and the whole file has zero hits for `isTypeAliasDeclaration` | the alias is not a type - NOC is too small, the fan in and fan out lose edges, UNDERUTILIZED_INTERFACE and DATA_CLUMPS see a smaller world than the code, and a type that is only named through an alias disappears entirely | High | **done**: both cases of the alias are decided - when the alias **writes the type out** (an object type, a union, a collection, a mapped type), the alias is the name of that type and is registered as a `STRUCT` type node: the properties of the shape are its attributes and the types it names are its couplings; when the alias **names a type that is named elsewhere** (a class, an interface, another alias, a type of the language, a type of a library), it is **expanded**, the way a typedef of C is expanded, and it does not make a second type of the same thing. The name of an alias is the name of a type, so `declaresType` knows it too and an import of an alias is no longer reported as an unused import. The regression test is `TypeScriptTypeAliasTest`, 4 cases; with the implementation broken, 3 of the 4 fail and the fourth errors out |
| Overloads and abstract or interface signatures | a `MethodDeclaration` with `body === undefined` against one with a body | The member FQN is `Type.name(arity)`, `addMember` keeps the **first** declaration with that FQN and drops the rest with a warning (`:886-896`), and the complexity is only measured `if (node.body)` (`:936-940`) | the overload set **keeps the signature and loses the implementation**: LOC, NLOC, CYCLO and WMC, ATFD/LAA/FDP, the CALL and ACCESS relations - all of it, so LONG_METHOD, COMPLEX_METHOD, FEATURE_ENVY and GOD_CLASS are all too low | High | done: when several declarations share one name and arity, keep the one **with a body** and fold the signatures into it - an overload set of a free function is treated the same way |
| CommonJS `require`, `module.exports`, `export =` and `import =` | `ImportEqualsDeclaration`, a `CallExpression` of `require`, an assignment to `module.exports` | Only `ImportDeclaration` is read (`:509-538`); `resolveModule` tries only `.ts`, `.tsx` and `index.ts` (`:562-574`); the call of `require` has no target member, so no edge is drawn | every kind of coupling: CBO, the fan in and fan out, CE/CA/IF, EXCESSIVE_COUPLING, SAP_BREAKER, UNSTABLE_DEPENDENCIES, package cycles - the whole JavaScript dialect fails on a CommonJS project | High | resolve `require("./x")` and `import x = require("./x")` like the relative ES imports |
| Re-exports and barrel files | `ExportDeclaration` (`export * from`, `export {a as b} from`) | Not handled (`:509-538`, `:654-689`) | the package measures CE, CA and IF, REFER, package cycles, SAP_BREAKER, UNSTABLE_DEPENDENCIES | High | treat an `ExportDeclaration` with a module specifier as an import of the exported names |
| `tsconfig.json` is never read | `ts.readConfigFile` and `ts.parseJsonConfigFileContent` | The compiler options were hard coded (`ts_model.js:181-193`) and the whole file never mentioned tsconfig | every alias based import was unresolvable, so the REFER and CALL edges were missing, the fan in and fan out were wrong, the cycle detection failed and the accounting of the unresolved references was wrong | High | **done**: the script reads the `tsconfig.json` of the project - the nearest one above the root of the analysis - with the compiler itself (`ts.readConfigFile` and `ts.parseJsonConfigFileContent`, `ts_model.js:233`), and feeds `baseUrl`, `paths` and `jsx` into the options of the compiler (`ts_model.js:181`), so the compiler resolves an import that carries an alias. The script resolves the aliases the same way for the facts of the imports (`ts_model.js:729`). The regression test is `TypeScriptPathAliasTest` (4 cases); with the fix turned off 3 of the 4 fail |
| A JSX component is not a call | `JsxSelfClosingElement` and `JsxElement` | The body walk recognised only `NewExpression`, `AsExpression`, `CallExpression` and `PropertyAccessExpression` (`:1668-1698`); a JSX element is **not** a `CallExpression` | in a React codebase `<OrderCard order={order} />` produces no CALL edge, no client relation and no chain, so CBO, CLIENT_CLASSES, UNUSED_MEMBERS, message chains and feature envy are computed over an empty graph | High | **done**: the walk of the body knows the JSX element as well (`ts_model.js:2461`) and reads it as a call to the component it names (`ts_model.js:2546`) - a tag that names a **type** of the project builds that type, so the constructor of the type is called and the type is a dependency of the member; a tag that names a **member** of the project calls that member. The regression test is `TypeScriptJsxTest` (4 cases); with the fix turned off 2 of the 4 fail |
| Private `#` fields | a `PropertyDeclaration` whose name is a `PrivateIdentifier` | `propertyName()` accepts only an identifier, a string or a numeric literal (`:846-855`), so the attribute is never created; the body still reads `this.#x`, the lookup fails and an **unresolved FIELD reference** is recorded (`:1826-1836`) | NOA, TCC and LCC (the private state is invisible, so the cohesion looks wrong), ATFD and LAA, false gaps in the accuracy report | Medium | done: accept `PrivateIdentifier` as a property name and resolve it as an attribute of its owner - a `#` field is private by the language, and its level was corrected as well |
| The visibility of JavaScript | the modifiers (JavaScript has none) and the **scope** a declaration stands in | `visibilityOf()` returns the package level for the whole JavaScript dialect (`ts_model.js:2926-2928`) | `NPA` (the number of the public attributes) is **zero on every type of JavaScript**, and `NOPUBM` is zero as well, so the measure of the encapsulation reads the opposite of the truth and every criterion that rests on `NPA` is dead on JavaScript | High | done: JavaScript has no access control, so **a member of a class is recorded as public** (a field behind a hash stays private) and **a declaration at the file scope stays at the package level**, because the language binds it to that file. The regression test is `JavaScriptVisibilityTest`, 5 cases; with the fix reverted 3 of them fail (`NPA` expected 3, was 0) |
| Destructuring | `ObjectBindingPattern` and `ArrayBindingPattern` | Only `ts.isIdentifier(declaration.name)` is accepted (`:677-679`), so the whole declaration is skipped | the globals and GLOBAL_DATA_ACCESS, NOA, the package attributes, the parameter types and the data clumps | Medium | walk the binding pattern and register every bound name with its type |
| Object literals | `ObjectLiteralExpression` | No handling anywhere in the file | DATA_CLASS (anonymous data classes), ATFD and LAA on literal state, DATA_CLUMPS, DUPLICATED_CODE | Medium | treat an object literal as an anonymous type with attributes, or at least count its members |
| `implements` treated as inheritance | the token of the `HeritageClause` | Every heritage clause becomes a supertype (`:736-743`), and the INHERIT edge follows (`:2258-2260`) | DIT, HIT and NDD, DISTORTED_HIERARCHY, REFUSED_BEST - an `implements` edge inflates DIT and the ancestor counts | Medium | settled: the **model keeps the edge** (the interface is a parent type of the class and the INHERIT edge is there - that is what the source says), and the **metric layer judges by the hierarchy edge**: the edge counts when the two ends belong to the same family (class to class, contract to contract), while a class to an interface is the keeping of a promise and not an inheritance, so the interface is not an ancestor of the class that implements it. **The coupling is not lost**: `CBO` / `FANIN` still count the interface, and `NOO` / `NOI` / `NNEW` still count the operations of the interface. The regression test is `TypeScriptContractsTest` (5 cases) |
| The optional chain `?.` is not a branch | the `questionDotToken` | `isShortCircuit` covers only `&&`, `\|\|` and `??` (`:2336-2340`) | CYCLO and WMC, COMPLEX_METHOD, BLOB_CLASS, GOD_CLASS - inconsistent with `??`, which **is** counted | Medium | count `QuestionDotToken` as a branch, or write the convention down |
| A receiver that nobody hands over | the type of the receiver of a call, when the parameter carries no type | The type of a parameter of a JavaScript source is taken from the call sites that fill it, so a method that nobody calls has no known receiver: the call edge is never built | `EXTERNAL_CALLS`, `EXTERNAL_TYPES` - the two measures that count the calls a method makes are too small in JavaScript, and the criterion of the Intensive Coupling reads them | High | open: the receiver has to be resolved through the type of the object the call site passes, and a method that nobody calls has no receiver at all - the shapes program of the audit reads 0 external calls in JavaScript where the eight other languages read 2 |
| Low severity (7 gaps) | ambient declarations pollute the model, decorators are ignored, element access `a[0]` has no first class handling, generic type parameters, interface members counted as behaviour, mapped and conditional and literal types, enum members without a value, `satisfies` and the non null assertion | | | Low | listed row by row in the appendix of section 3.4 |

### 3.5 ArkTS (`arch-analyzer-arkts`, 17 gaps)

The ArkTS compiler is an ArkTS branch of TypeScript 4.2.3
(`tools/arkts-compiler/lib/typescript.js`): a `.ets` file uses
`ScriptKind.ETS` and a `.ts` file uses `ScriptKind.TS`, so the compiler
reads both.

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| A `type` alias disappears entirely | `TypeAliasDeclaration` as a type node | `collectStatements` (`arkts_model.js:824-864`) has no such branch - the whole file has zero hits - and `declaresType` (`:564-590`) does not know it either, so the alias neither reaches the model nor is reported as a gap: it vanishes **silently** | CBO, FDP and REFER are all missing; in a project that defines its DTOs with `type X = {…}` the DTO does not exist | High | **done**: the same criterion as TypeScript - an alias that writes the type out is registered as a `STRUCT` type node and an alias that names a type that is named elsewhere is expanded; `declaresType` knows the alias as well. The regression test is `ArkTSTypeAliasTest`, 4 cases; with the implementation broken, 3 of the 4 fail and the fourth errors out |
| The parse diagnostics are ignored | `sourceFile.parseDiagnostics` | Never checked (nothing after `:407`); the header of the script (`:49-54`) promises that a bad file only writes to stderr and the rest carries on, and that is not implemented; if `createSourceFile` throws, `ArkTSInterpreter.java:379` exits with a non zero code and **the analysis of the whole root fails** | the completeness ratio shows 100 percent resolved while a file was never understood - a **wrong** measure and not a conservative one | High | check `parseDiagnostics` after the parse, write the file and the line to stderr, mark the file as unresolved and keep it out of the model; **done** (`ArkTSBrokenFileTest`, 3 cases) |
| getter and setter are renamed | the name of a member has to match the name of the call | A getter and a setter are renamed to `get` plus the capitalised name and `set` plus the capitalised name (`:934`, `:943`), while the call site writes `obj.size`, so `findCallTarget` (`:1714-1744`) can never find it | the CALL edges are lost, RFC is too small, UNUSED_MEMBERS too large, and **false unresolved references** pollute the completeness ratio | High | keep the original name and tell an accessor apart with `isAccessor` - `accessorAttribute()` (`:1524`) already recognises the get and set prefixes; **done** (`ArkTSAccessorTest`, 4 cases) |
| The lifecycle methods and `build()` have no role | a role for a member | They are all ordinary methods (`:910-917`), and the model has no notion of a role either | DATA_CLASS (`nom_nonacc<=1`) misses a component that has an `aboutToAppear`, while the ArkUI tree of `build()` inflates the WMC | High (**contract gap**) | add `MemberKind{BUILD,LIFECYCLE,NORMAL}` to the model and let the rules count the members without build |
| The body of a closure is merged into the outer member | an independent behavioural entity | `measure()` (`:2474-2496`) recurses into the body of an arrow function and `addMember()` (`:1075-1082`) computes the NLOC from the line range of the outer member | the `build()` of an ArkUI component nearly always holds a `ForEach` or `LazyForEach` callback, so the CYCLO and the LOC of `build()` are systematically too high - COMPLEX_METHOD and LONG_METHOD report false positives and the WMC is inflated | Medium | give the closure its own `BehaviouralNode` and subtract its complexity from the parent |
| The message chain `a.b.c()` | the length of the chain has to include a prefix that is not a call | `chainOf()` (`:1916-1937`) only goes further up when the head of the chain is a `CallExpression`, and `:1642` filters out the chains of length 1 | CHAIN_LENGTH is systematically too small and MESSAGE_CHAINS reports too little | Medium | let `chainOf` go further up when it meets a property access that is not a call; **done** (`ArkTSChainTest`, 2 cases) |
| Generic type arguments | the type arguments have to reach REFER | `resolveTypeNames()` (`:1356-1396`) puts only the **first** type that resolves into `member.referencedTypes` (`:1370-1374`) | `Box<Order>` couples only to `Box` and CBO misses `Order` | Medium | collect every candidate and add them all as referenced; **done** (`ArkTSGenericTest`, 2 cases) |
| Decorators | a place for the annotations in the model | They are collected (`:867-868`) but the DTO has no field for them (`ModelJson.java:130-141`) | the rules cannot tell a component from a state field, and the white list misses `ComponentV2`, so `@ComponentV2` produces a **false warning** (`:2796`) | Medium (**contract gap**) | add a list of decorators to `TypeDto` and `MemberDto`, and add `ComponentV2` to the white list; the white list now holds `ComponentV2` (**done**, `ArkTSComponentV2Test`, 2 cases), the place for the annotations is still a contract gap |
| `.ts` files | the frontend should read a mixed project | Only `.ets` was recognised (`ArkTSFrontend.java:103`, `arkts_model.js:77`) | whole packages and whole types were missing, so NOC and LOC were too small | Medium | **done**: the frontend reads the two extensions of the language - `ArkTSFrontend.java:103` takes `.ets` and `.ts`, the script walks the same two extensions (`arkts_model.js:376`) and resolves a relative import to a `.ets` file or to a `.ts` file, in the order of the compiler of ArkTS (`arkts_model.js:609`). A declaration file (`.d.ts`) is left out, for it states a shape without writing it. The regression test is `ArkTSMixedProjectTest` (4 cases); with the fix turned off 2 of the 4 fail |
| Low severity (9 gaps) | the type level `typeof` and `import()`, overload signatures, index and call signatures, computed property names, `??=`, `&&=` and `\|\|=`, the optional chain, tagged templates, file level destructuring variables, the import ownership of a file without a type declaration, `namespace A.B.C` | | | Low | listed row by row in the appendix of section 3.5 |

### 3.6 Kotlin (`arch-analyzer-kotlin`, 31 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| Operator overloading and infix calls | an operator call is a `KtBinaryExpression`, not a `KtCallExpression` | `resolveBody` (`KotlinFrontend.java:1190-1252`) only looks at `KtCallExpression`, so `a + b` and `a plusExtra 2` produce **zero CALL edges** | the two types that overload `plus` look uncoupled, and at the same time the function is counted as an unused member, so SPECULATIVE_GENERALITY recommends deleting the very method that carries the domain concept | High | map the binary operator to the declared `operator fun` - through the `BindingContext` of the operator reference or by a name lookup on the receiver type - and emit a CALL relation; **done** (`KotlinOperatorTest`, 3 cases) |
| Foreign data reached inside a lambda | the binding context of the body of the lambda | `KotlinResolver.resolveProperty` (`KotlinResolver.java:362-382`) queries only the root `BindingContext`; the compiler binds the references of a lambda whose parameter type is inferred in a separate slice, so the lookup returns nothing and `resolveBody` skips the access | `items.map { it.id }` and `items.map { item -> item.id }` produce **no** ACCESS relation for `Item.id`, while `items.map { item: Item -> item.id }` does - ATFD, FDP and LAA are systematically too low, so FEATURE_ENVY, INTENSIVE_COUPLING and the afd half of GOD_CLASS become false negatives | High | ask the compiler for the binding context of each lambda body, or recover the declared type of the receiver from the element type of the collection; **done** (`KotlinLambdaAccessTest`, 3 cases) |
| `init` blocks | `KtAnonymousInitializer` in the loop that resolves the members | `resolveTypeReferences` (`KotlinFrontend.java:1079-1092`) enumerates properties, functions, secondary constructors and nested classes but **not the initializers**, so `init { service.start() }` contributes no CALL and no ACCESS | the coupling a class creates while it is being built is missing from the model, so a class that eagerly wires five collaborators looks decoupled | High | add `KtAnonymousInitializer` to the loop that resolves the members; **done** (`KotlinConstructionTest`, 3 cases) |
| Property initialisers and delegated properties | `KtProperty.getInitializer()` and `getDelegateExpression()` | `resolvePropertySignature` (`:1157-1161`) does try to resolve the initialiser, but `memberOf` returns null for every `KtProperty` (`:1536-1552`), so the code is **dead**; a `by lazy { … }` delegate is never even looked at | CALL, ACCESS, CBO, ATFD | High | give the property a member, or attach it to the constructor, and resolve the body of the initialiser and of the delegate; **done** (`KotlinConstructionTest`, 3 cases) |
| An enum entry is registered three times | `KtEnumEntry` has to be excluded from the scan for nested types | The entry is a constant field (`:633-641`), a **nested type** (`:485-492`), and that type gets a **bogus constructor** `Color.RED(0)` | NOC, the type count, DISTORTED_HIERARCHY, NOO and NNEW, nom | High | skip `KtEnumEntry` in `registerNestedType` and keep it only as a constant; **done** (`KotlinEnumTest`, 4 cases) |
| Sealed classes | `KtClass.isSealed()` | A sealed class is a `CLASS` and **not abstract** (`:547-559`), and `writesTheImplicitConstructor` (`:726-731`) still gives it an instantiable constructor | `is_abstract` is wrong, which feeds SAP_BREAKER and UNSTABLE_DEPENDENCIES, and DISTORTED_HIERARCHY | High | treat `isSealed()` as abstract and keep it out of the implicit constructor; **done** (`KotlinSealedClassTest`, 3 cases) |
| The LOC of a class that has `init` blocks | the line range of the initializers | When there is no primary constructor the constructor spans the **whole class** (`:671-724`), so a class of nine lines yields a constructor with `loc=9`, and the LOC of the class counts it again | LOC and NLOC, and through them BLOB_CLASS, LONG_METHOD and DUPLICATED_CODE | High | bound the constructor to the `init` blocks, the way it is done when a primary constructor exists; **done** (`KotlinConstructorLocTest`, 2 cases) |
| The implicit accessors of the properties in a class body | a `KtProperty` in the class body | The accessors are synthesised only for the components of the **primary constructor** (`:843-863`); a property in the body gets none unless the getter is written out (`:816-825`) | the same Kotlin shape is scored differently depending on whether the properties were written in the constructor or in the body - DATA_CLASS, GOD_CLASS and MIDDLE_MAN are affected | High | synthesise the implicit accessor members for every property of a class body, as the compiler does; **done** (`KotlinPropertyAccessorTest`, 2 cases) |
| The generated members of a data class | not in the PSI - they have to be synthesised | `copy`, `equals`, `hashCode`, `toString` and `componentN` are missing | NOM, WMC, unused_members, SPECULATIVE_GENERALITY | Medium | synthesise them and mark them as generated, or mark the type as a record with a known member set |
| Extension functions and properties | `KtNamedFunction.getReceiverTypeReference()` | They are registered as **package members**, so the NOM, WMC, CBO and DIT of the receiver type never see them | NOM, WMC, CBO, FANOUT of the receiver, DATA_CLUMPS | Medium | attribute the extensions to the receiver type, or add a second view scoped to the receiver |
| Top level functions and properties | `KtFile.getDeclarations()` | They belong to no type (`:975-1021`), and a top level property becomes a package global | every type scoped rule - UTILITY_CLASS, GOD_CLASS, DATA_CLUMPS - cannot see them | Medium | give the file a file facade type, or scope the rules to packages as well |
| Companion objects | `KtObjectDeclaration.isCompanion()` | It is a separate nested type (`:485-492`), so the NOM and the WMC of the outer class exclude the members of the companion | NOM, WMC, UTILITY_CLASS (`nstatic == nom`) | Medium | fold the members of the companion into the outer type, or link them with an explicit relation |
| Object declarations (singletons) | `KtObjectDeclaration` | Modelled as a class whose members are **not** static (`:622-630`), and without an `INSTANCE` field | NSTATIC and therefore UTILITY_CLASS, NOA | Medium | mark the members of an object static and add the singleton field |
| `inner` classes | `KtClass.isInner()` | The implicit outer receiver is not modelled: `Outer.Inner(0)` has an arity of 0 and there is no coupling from Outer to Inner | NPARAM, CBO, FANOUT | Medium | add the outer instance as an implicit parameter and a dependency edge |
| Anonymous object expressions | `KtObjectLiteralExpression` | Never registered: `object : Runnable { … }` yields no type, no member and no INHERIT edge | NOC, INHERIT, DIT, NOO | Medium | register the object literals as anonymous nested types |
| Value and inline classes | `KtClass.isValue()` and `isInline()` | Treated as ordinary classes (`:522-545`), so the single underlying value becomes a component **with** an accessor | NOM, NOM_ACC, and through them DATA_CLASS and MIDDLE_MAN | Medium | give value classes their own kind and drop the component and accessor treatment |
| `typealias` | `KtTypeAlias` | It is not a `KtClassOrObject`, so it is never registered; a reference to the alias resolves to the aliased type, so the name of the alias is lost | the type count, NOC, UNNECESSARY_COUPLING, the refer counts | Medium | register the alias, or record the edge from the alias to its target |
| Generics and variance | `KtTypeParameter` and `KtVariance` | The type parameters are not modelled and only the **first** type argument of a generic is followed (`KotlinResolver.java:227-235`) | the type references, CBO, the completeness of refer | Medium | model the type parameters and follow every type argument |
| Callable references | `KtCallableReferenceExpression` | It is not a `KtCallExpression`, so `::register` produces **no CALL** | the CALL edges, unused_members | Medium | resolve a callable reference to the member it names |
| The arity of a setter accessor | `KtPropertyAccessor` | The number of parameters comes from `accessor.getName()` (`:865-892`), and the PSI returns null for a standard `set(value)`, so the member is `setWithSetter(0)` and not `(1)` | NPARAM, the FQN of the member, the resolution of calls by arity | Medium | use `accessor.getValueParameters().size()` and `isSetter()` |
| The built-in members of an enum | a `KtProperty` or `KtFunction` of the enum | Not modelled, so `name` is reported as an **unresolved reference** | the completeness of the references, noise in the audit | Medium | treat the members of the standard library enum as not a project type |
| The receiver of a safe call | `KtSafeQualifiedExpression` | `KotlinResolver.receiverOf` only recognises `KtDotQualifiedExpression` (`KotlinResolver.java:433-443`), so the receiver type of `a?.b()` is null | the receiver type of a call, ATFD and FDP through it | Medium | accept `KtSafeQualifiedExpression` as a receiver too |
| The subject, the guards and the exhaustiveness of a `when` | `KtWhenExpression.getSubjectExpression()` and `getGuard()` | The type of the subject is not recorded, and a guarded entry counts one while the switch of Java counts the guard separately (`CyclomaticComplexityVisitor.java:95-97`) | CYCLO parity across languages, design facts of a sealed hierarchy | Medium | record the type of the subject and count the guards as extra paths |
| Low severity (6 gaps) | a top level `const val`, `!!` and `is` and `!is`, coroutines and `suspend`, labelled loops and returns, destructuring and local functions and local classes, default and named arguments | | | Low | listed row by row in the appendix of section 3.6 |

### 3.7 Go (`arch-analyzer-go`, 20 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| Generics and type parameters | `TypeDefContext.typeParameters()` for a type or an alias, `FunctionDeclContext.typeParameters()` for a generic function; the type arguments sit on `Type_Context.typeArgs()` and `OperandContext.typeArgs()` | The old parser (`org.reploop:go-parser` 0.20) **has no type parameters at all**: `type Stack[T any] struct{}` was read as an array whose length is the expression `T any`, so the type became `[]struct{...}` and every field was lost; `func Map[T,U any](...)` had arity 0; `func (s *Stack[T]) Push(v T)` was named `p.Stack.T(0)` and produced two false unresolved FIELD references | **every** measure of that file: the types, the members, LOC and NLOC, WMC | High | **done**: the frontend now parses with the ANTLR grammar that carries the type parameters, vendored into `arch-analyzer-go/src/main/antlr4/` (taken from the `golang/` grammar of antlr/grammars-v4, BSD-3, the upstream notice is kept at the head of the grammar); the type arguments never become part of the name of the type (`Stack[int]` is the type `Stack`), a type parameter never produces an unresolved reference, and a generic instantiation is typed by the declared result of the function it calls; the regression test is `GoGenericTest` (7 cases); removing the typing of the instantiation makes one of the seven fail |
| Struct embedding and the promotion of methods | `EmbeddedFieldContext`; the promoted set is the `MethodDeclContext` of the embedded type | The embedded struct becomes a plain attribute (`GoFrontend.java:544-546`, `:552`); only the promoted **fields** are resolved, one level deep (`GoResolver.java:768-784`), and a promoted **method** is not resolved at all: `UnresolvedReference[kind=CALL … probe.Outer.Get(0)]` | CBO, FANOUT and FANIN, message chains, NOC and NOA, the completeness ratio, EXCESSIVE_COUPLING, MESSAGE_CHAINS - and the accuracy audit reports it as a missing reference | High | copy the members of the embedded type into the method set of the outer type at registration; **done** (`GoEmbeddingTest`, 5 cases) |
| The implicit satisfaction of an interface | a set comparison of `MethodSpecContext` against `MethodDeclContext` | Not implemented at all - grepping `implement` and `satisf` over `arch-analyzer-go/src/main` gives zero hits | the fan in of an interface, UNDERUTILIZED_INTERFACE (false positives), CBO, the abstractness of a package | High | after the registration, match the method set of every interface against each concrete type and record an implements edge; **done** (`GoInterfaceSatisfactionTest`, 4 cases) |
| A local variable initialised with `&T{}` or `new(T)` | `ExpressionContext.AMPERSAND()`; `new(T)` as arguments | `explicitTypeOf` returns null for a unary expression and for any call (`GoResolver.java:846-868`), so the local has no type: `probe6.UseAddr(0)` has **no** references, no accesses and no calls at all | `x := &Outer{}` is **the** idiomatic way of obtaining a value in Go, and it is exactly the shape the type inference refuses; ATFD, FDP, LAA, AFD, CBO and FANOUT are all too low, which makes FEATURE_ENVY, INTENSIVE_COUPLING, GOD_CLASS and EXCESSIVE_COUPLING false negatives | High | teach `explicitTypeOf` the address of a composite literal and the `new(T)` conversion; **done** (`GoLocalTypeTest`, 4 cases) |
| Global access detected by a text scan | the identifier tokens of the body | `GlobalAccessScanner.mentioned` scans the **raw source lines** (`GoFrontend.java:274`, core `GlobalAccessScanner.java:61-91`), so a global named only in a comment or a string literal counts as read: `GLOBAL_ACCESS probe6.Report(0) -> probe6.Budget` | GAGD, GLOBAL_ACCESSES, CROSS_PACKAGE_GLOBAL_ACCESSES, GLOBAL_DATA_ACCESS - Go code mentions constants by name in log messages and doc comments all the time, so a false positive is the normal case | High | scan the identifier tokens of the AST instead of the raw text, and strip the comments and the string literals; **done** (`GoGlobalMentionTest`, 3 cases) |
| The method set of an embedded interface | the elements of the embedded interface (`interfaceType.typeElement()` -> `typeTerm()` -> `type_()`) and its `methodSpec` list | The embedding is drawn as INHERIT (`GoFrontend.java:593-615`) but the **methods are not inherited**: the `Derived` that embeds `Base` has `members=[]` | NOM, WMC, NOC, TRADITION_BREAKER, DISTORTED_HIERARCHY, UNDERUTILIZED_INTERFACE, DIVERGENT_CHANGE | Medium | merge the method set of the embedded interface into the interface that embeds it |
| The types of a type switch case | `TypeSwitchCaseContext.typeList()` | The guard variable is typed (`:265`) but **no REFER is emitted for the case types** | CBO, FANOUT, EXCESSIVE_COUPLING, SCHIZOPHRENIC_CLASS | Medium | call `recordTypeReference` for every type of the list |
| A case with several types | the whole `typeList()` | Only `type_(0)` is read (`GoResolver.java:287`), so in `case *A, *B:` the variable is typed `*A` | ATFD, FDP, LAA, CBO | Medium | type the guard variable against the whole list |
| Variadic parameters and calls | `ParameterDeclContext.ELLIPSIS()` and `ArgumentsContext.expressionList()` | `arity()` counts the variadic parameter as one (`GoFrontend.java:823-832`) while the match is on the **exact** arity (`GoModelBuilder.java:218-252`): `o.Sum(1,2,3)` is unresolved and `o.Sum(4)` accidentally binds to `Sum(1)` | the CALL edges, FANIN and FANOUT, CBO, message chains, the completeness ratio | Medium | mark the variadic parameters and match a call when `arity >= n-1` |
| Several or named results | `ResultContext{type_ or parameters}` | `readResult` keeps only the **first** result type (`GoTypeReader.java:218-233`) | CBO, FANOUT, EXCESSIVE_COUPLING | Medium | read every result type and record a reference for each, and expose the arity of the result |
| `defer` and `go` | `DeferStmtContext` and `GoStmtContext` | There is no case in `visit` (`GoResolver.java:201-273`), so the call is walked generically and recorded as an **ordinary** CALL | CBO, FANOUT, EXCESSIVE_COUPLING, message chains, UNNECESSARY_COUPLING - a deferred clean up and a goroutine start are indistinguishable from a synchronous call | Medium | dispatch `DeferStmtContext` and `GoStmtContext` and flag those calls |
| `select` and the bound receive variable | `CommClauseContext` and `RecvStmtContext{identifierList, DECLARE_ASSIGN}` | The select is walked and each clause adds complexity (`GoComplexity.java:82-83`), but the **received variable is never declared**, so its type is unknown and the element type of the channel (`GoTypeRef.Kind.CHAN.element()`) is unused | ATFD, FDP, LAA, the complexity | Medium | declare the receive variable with the element type of the channel |
| The methods of an interface counted as behaviour | `MethodSpecContext` | Registered with a complexity of 1 and **loc 0, nloc 0** (`GoFrontend.java:583-585`) | WMC, NOM, NLOC, MAX_LOC, GOD_CLASS, UTILITY_CLASS, DIVERGENT_CHANGE, SPECULATIVE_GENERALITY | Medium | mark the interface methods as declarations and keep them out of WMC and out of the instance method set |
| A package level var or const has no type reference | `VarSpecContext.type_()` and `ConstSpecContext.type_()` | `registerPackageVariable` (`GoFrontend.java:746-756`) stores the type in the builder but never calls `recordFieldType`, so a global of a project type produces **no** REFER | the CBO and FANOUT of the package, EXCESSIVE_COUPLING | Medium-low | run the same `recordFieldType` path for the package level variables and the typed constants |
| Imports are not dependencies | `SourceFileContext.importDecl()` | Never read (`GoFrontend.java:399`, `:405`), so `UNUSED_IMPORTS` (`ImportMetrics.java:51-56`) is always 0 for Go | CE and CA, SAP_BREAKER, UNSTABLE_DEPENDENCIES, the package graph | Medium-low | parse `importDecl` and record the package edges and the unused imports; the edges are **done** (`GoImportTest`, 2 cases), the unused imports are deliberately not reported because an unused import is a compile error in Go |
| Low severity (5 gaps) | a method value or method expression, `goto` and labels, an `else if` chain that counts too much complexity, closures that are not members, the unhandled `ConversionContext` | | | Low | listed row by row in the appendix of section 3.7 |

> **An open question for the owner, not a bug**: should the embedding of a struct
> be an inheritance edge or stay an attribute? The header of `rules/go-flaws.yml`
> argues that only the embedding of an **interface** carries the behaviour of
> another type, but the same sentence says in a struct or in another interface,
> while the implementation only registers the interface to interface embedding
> (`GoFrontend.java:587-592`). This document does not decide it.
>
> **It is decided in this round**: the embedding of a struct **stays an attribute and
> draws no inheritance edge** (the set of the promoted methods does not depend on that
> decision); only the interface to interface embedding is an INHERIT, and the
> **implicit satisfaction of an interface** is now an INHERIT as well (the same one
> as the `implements` of Java).
> **Decided once more in this round**: the metric layer judges an inheritance by the **hierarchy edge** -
> the edge counts when the two ends belong to the same family, and **a struct that satisfies an interface
> keeps a promise and does not inherit**, so a struct is not a descendant of the interface it satisfies,
> and that interface is not one of its ancestors (see item 31 of section 11 of the Metric Definitions).

---

### 3.8 Rust (`arch-analyzer-rust`, 13 gaps)

| Syntax feature | Needed AST construct | Current implementation | Affected | Severity | Fix |
|---|---|---|---|---|---|
| The traits are promises and not ancestors | the `trait_` rule of the grammar and the `traitImpl` of an implementation | A trait is a type of the model with the kind `INTERFACE` (`RustFrontend.registerTrait`) and the implementation of a trait draws an INHERIT edge (`RustFrontend.recordTraitImplementation`); the core keeps the promises out of the tree of the classes (`MetricContext.isHierarchyEdge`), so the tree of the classes of Rust is empty | `DIT`, `ANCESTORS`, `NDD`, `HIT`, `NOI`, `NOO`, `NOO_SUPERCLASS` and `NNEW` of every type of Rust, and the rules `TRADITION_BREAKER` and `DISTORTED_HIERARCHY` | High | **done**: the two decisions are written down in the metric definitions, section 24.2, and the truth of them is in `RustFeatureGroundTruthTest` |
| A promise that extends a promise | the `typeParamBounds` of the `trait_` rule | The bound of the trait was **not** read: the promise a promise extends was unknown to the model, so a trait inherited no operation of it (`NOI` was 0) and every member of a trait counted as a new member (`NNEW`) | `NOI`, `NOO` and `NNEW` of a trait, the rules `TRADITION_BREAKER` and `DISTORTED_HIERARCHY` | High | **done**: the bound is read and drawn as the edge between the two promises (`RustFrontend.recordSupertraits`); the edge is an edge of the tree of the promises and not of the tree of the classes |
| The generic types | the `genericParams` of a type and of a function | The type arguments never become part of the name of the type (`Stack<i32>` is the type `Stack`) and a type parameter is a known name of the package, so it never produces an unresolved reference | the members of a generic type, `LOC`, `NLOC` and `WMC` | Medium | **done**: the frontend declares the type parameters of every type and of every function |
| The lifetimes | the `lifetime` of a parameter and of a type | A lifetime is not a type at all: it names the time of a borrow, and it is read as no type, so it never produces an unresolved reference | nothing | Low | **done by the decision**: the metric definitions, section 24.3 |
| The macros | the `macroRulesDefinition` rule of the grammar | The body of a macro is blanked out before the lexer sees it (`RustFrontend.blankMacroBodies`), because the `~` of the macro language is not a token of the grammar; the macro itself is a member of its module and it is called like one | the complexity, the NLOC and the duplicated code of the body of a macro | Medium | **done as far as the grammar allows**: the macro is a member and its call is a call; the body is not read and the tool says so (the rust support document, section 6) |
| The `use` declarations | the `useDeclaration` rule of the grammar | The path of a use is read (`RustFrontend.recordUse`) and it gives the dependency between the packages, because a module may well use another one and name none of its types | the package graph, `SAP_BREAKER` and `UNSTABLE_DEPENDENCIES` | High | **done**: a use that names a module of the project is a dependency, and the `crate`, `self` and `super` prefixes are read |
| The result of a call | the `functionReturnType` of a function and the receiver of a `methodCallExpression` | The declared result of the callee is recorded (`RustFrontend.registerFunction`), so the receiver of the next call of a chain has a type, and the chains of calls are recorded the way the Java and the Go frontends record them | the CALL edges of a chain, `CHAIN_LENGTH`, the rule `MESSAGE_CHAINS` | High | **done**: `RustChainGroundTruthTest` (4 cases) |
| A blanket implementation (`impl<T> Trait for T`) | the `type_` of the `traitImpl` rule | It is a fact about the language and not about one type: it is recorded as a trait and no type is given the edge | the fan in of the trait, `UNDERUTILIZED_INTERFACE` | Medium | by the decision: the metric definitions, section 24.2 |
| A value whose type is not written down (`let x = f();`) | the type of the `let` statement | The type of the local is unknown and the frontend does not guess it, exactly as the Go frontend does | `ATFD`, `FDP`, `LAA`, `CBO` and `FANOUT` are too low where the value is a call | Medium | the same limitation as Go: the source does not write the type down |
| The grammar of the language | the rules of the vendored ANTLR grammar | The grammar of `grammars-v4` is the one of Rust v1.60 and of the edition of 2018; with the six patches of the rust support document it reads **92.7 %** of the files of 28 real crates | every measure of a file that does not parse | High | the tree-sitter route stays open; a file that does not parse is reported as a gap of the model and is not hidden |
| The syntax of Rust 2024 | the rules of the grammar | The `gen` blocks, the let chains of 1.88 and the async closures are not in the grammar | every measure of a file that does not parse | High | the same as the row above |
| Low severity (2 gaps) | a closure, the operators of the traits | | | Low | listed row by row in the appendix of section 3.8 |

## 4. The gaps that are common to several languages

Putting the eight tables side by side, a few kinds of gap show up in most of the
languages. They deserve priority over a single language gap, because one change
improves the conclusion of several languages at once.

| Common gap | Present in | Root cause | Fix in one line |
|---|---|---|---|
| **A closure is not a member** | Python, C++, TypeScript, ArkTS, Kotlin, Go, Rust | the identity of a member is type plus name plus arity, and there is no place for an anonymous member; the frontends fold the body of the closure into the host member | decide the contract first - how an anonymous member is named and owned - and then lift the closure into a member, language by language |
| **The shapes of a call site are not all recognised** | Java (`new X()`, `::method`), Python (subscript), Kotlin (operators, `::`), TypeScript and ArkTS (JSX, CommonJS), Go (`&T{}`) | a call is not one expression node per language, and every frontend only recognises the few it knows best | write down a table of call shapes per language and implement every row |
| **Global and package level state is found by a text scan** | Go, TypeScript - Python is done, its reads come from the parse tree since D86 | the text scan was chosen early for cross language consistency, and it counts a name that appears in a comment | take the identifier tokens from the AST and keep the same shadowing rule, so that the cross language behaviour stays the same |
| **Imports and inclusions are not always facts** | Python, Go, TypeScript and ArkTS (in part) | the package dependencies come from the calls in one language and from the imports in another | settle on imports as facts and calls as facts, and let both feed the package graph |
| **Overloads are flattened** | Java, TypeScript, ArkTS, Kotlin | the identity of a member is the name plus the arity | either give the member name a fingerprint of the parameter types, or let the contract admit that one member has several declarations |
| **The members of an interface or an abstract type count as behaviour** | Go (loc 0, nloc 0), Kotlin (the implicit accessors), TypeScript (the interface signatures) | the frontend cannot tell a declaration from an implementation | add a declaration or implementation marker to a member, and keep the declarations out of WMC and out of the instance method set |
| **The status of an enum member is not the same everywhere** | Java (an attribute, correct), C++ (dropped), Kotlin (registered three times), TypeScript and ArkTS (an attribute but without a value) | the AST shape of an enum differs per language | settle it: an enum constant is a public attribute of its enum, and it is never a type of its own |
| **Generic arguments have nowhere to go** | all nine languages | the model has no place for a type argument | a contract gap: extend the contract first, otherwise merge by name |
| **The role of a member is not modelled** | ArkTS (`build()`), Kotlin (`init`), Java (`main`), the module level functions of Python | the model only has methods | a contract gap: add a role to a member |
| **Annotations and decorators are not modelled** | Java, ArkTS, TypeScript | the DTO has no place for them | a contract gap: add a list of annotations to the DTO |

---

## 5. The order in which the gaps are closed

Sorted by the effect on the conclusion times the cost of the change, in four
stages. A stage is finished and verified before the next one starts.

### Stage 0: data that disappears silently (done)

| Item | Language | Status |
|---|---|---|
| A comprehension made the whole file disappear | Python | done, with a regression test |
| `match` and `case` made the whole file disappear | Python | done, with a regression test |
| Nested classes and constructors were never resolved | Java | done, with a regression test |
| A switch expression counted no decision point | Java | done, with a regression test |
| `new X()` produced no call edge | Java | done, with a regression test |
| The type of a local variable produced no reference | Java | done, with a regression test |
| `try` counted as a decision point although the written convention counts catch only | Java | done |

### Stage 1: the high severity gaps where a measure is wrong (running)

| Item | Language | Status |
|---|---|---|
| A `.h` header marked as C, so the visibility is wrong | C++ | done |
| The constants of an enum are not state | C++ | done |
| Static data members are dropped | C++ | done |
| The members of an anonymous struct or union become package globals | C++ | done |
| Imports are not facts, so the package graph is nearly empty | Python | done |
| A subscript is not a data access | Python | done |
| Two variables that call each other sent the resolver in a circle until the stack ran out; a path of nothing but dots is empty after the split | Python | done (`PythonRecursiveTypeTest`, 4 cases) |
| A replaced operation was taken for an ambiguity and dropped; the attributes that every object has were counted as gaps | Python | done (`PythonOverrideTest`, 2 cases) |
| `list[X]` was read as the type of its elements | Python | done (`PythonBuiltinTypeTest`, 3 cases) |
| The exceptions of the language were looked for in the project | Python | done (`PythonBuiltinTypeTest`) |
| A module level alias broke the inheritance chain | Python | done (`PythonTypeAliasTest`, 2 cases) |
| A method that the class hands on was counted as a missing attribute | Python | done (`PythonMemberReferenceTest`, 1 case) |
| A call on an attribute that holds a callable was counted as a missing method | Python | done (`PythonCallbackNameTest`, 1 case) |
| A member that the class leaves to the derived classes was counted as a gap | Python | done (`PythonMixinNameTest`, 1 case) |
| The attributes of an exception of the language were counted as missing attributes | Python | done (`PythonExceptionAttributeTest`, 1 case) |
| An overload set loses the implementation | TypeScript and JavaScript | done |
| A private `#` field is invisible | TypeScript and JavaScript | done |
| The members of a class are recorded at the package level, so the `NPA` is zero on every type of JavaScript | JavaScript | done (`JavaScriptVisibilityTest`, 5 cases) |
| The field of an anonymous class is counted as a gap (the solver reports the type around it as the declarer) | Java | done (`JavaAnonymousClassTest`, 2 cases); **the anonymous class itself is still not in the model** |
| A `type` alias disappears entirely | TypeScript and ArkTS | **done** (`TypeScriptTypeAliasTest` / `ArkTSTypeAliasTest`, 4 cases each; **the contract does not have to be extended**) |
| A renamed getter or setter breaks the call edges | ArkTS | done |
| The parse diagnostics are ignored, so a bad file can take the whole round down | ArkTS | done |
| Operator overloading and infix calls are invisible | Kotlin | done |
| Foreign data reached inside a lambda is lost | Kotlin | done |
| `init` blocks and property initialisers are invisible | Kotlin | done |
| An enum entry is registered three times | Kotlin | done |
| A sealed class is not abstract | Kotlin | done |
| A property in a class body has no implicit accessor | Kotlin | done |
| Generics cannot even be parsed | Go | **done** (the frontend parses with a vendored ANTLR grammar that carries the type parameters, `GoGenericTest`, 7 cases) |
| The promoted methods of an embedded struct are invisible | Go | **done** (`GoEmbeddingTest`, 5 cases) |
| The implicit satisfaction of an interface is invisible | Go | **done** (`GoInterfaceSatisfactionTest`, 4 cases) |
| A local variable initialised with `&T{}` or `new(T)` has no type | Go | **done** (`GoLocalTypeTest`, 4 cases) |
| Global access found by a text scan | Go | **done** (`GoGlobalMentionTest`, 3 cases) |
| The type of the result of a call does not propagate, so `a.M().Field` breaks at the call | Go | **done** (`GoChainTypeTest`, 3 cases) |
| A receiver that nobody hands over has no type, so the calls of that method are not counted | JavaScript | **open** (the two measures that count the calls a method makes are too small: the shapes program of the audit reads 0 external calls in JavaScript where the eight other languages read 2) |

### Stage 2: the contract gaps (the core contract comes first)

1. **The role of a member**: `BUILD`, `LIFECYCLE`, `INIT`, `DECLARATION`, `NORMAL`
   - needed by ArkTS, Kotlin, Go and TypeScript.
2. **Annotations and decorators**: a list of them on `TypeDto` and `MemberDto` -
   needed by Java, ArkTS and TypeScript.
3. **Type aliases**: is an alias a type of its own, or an edge to the type it
   points at? - TypeScript and ArkTS are **decided, and the contract does not have to be
   extended**: an alias that writes the type out **is the name of that type** (`STRUCT`),
   and an alias that names a type that is named elsewhere is **expanded** (the way a
   typedef of C is expanded); the `typealias` of Kotlin is still open.
4. **Overloads**: does the identity of a member carry a fingerprint of the
   parameter types? - needed by Java, TypeScript, ArkTS and Kotlin.
5. **Closures**: how is an anonymous member named, and who owns it?
6. **Generic arguments**: where does the `Order` of `Box<Order>` go?

### Stage 3: expressive power (low severity)

The low severity list of each language is in the appendix of its section. Most
of them only leave a trace in one rule and do not change the overall conclusion.

---

## 6. What has been closed in this round

> This section records what has been closed **and measured**, not what is
> planned. Every row has a regression test and a test run behind it.

| Language | What was closed | Regression test | Measured |
|---|---|---|---|
| Python | the conditions of a comprehension are read from `ast.comprehension.ifs` | `PythonModernSyntaxTest` (3 cases) | without the fix: 1 failure and 2 errors; with the fix: green |
| Python | the line of a `match` case comes from `case.pattern.lineno`, with a new `line_of_case` | the same | the same |
| Python | an import is a fact, the package dependencies are built from the imports directly, and the unused imports are decided from the facts - the dead text parser is gone | `PythonImportDependenciesTest` (5 cases) | without the fix: 5 failures; with the fix: 50 cases green |
| Python | a subscript is a data access: the container attribute is an access, and the data inside the container belongs to the type that holds it | `PythonSubscriptAccessTest` (3 cases) | without the fix: 2 of the 3 cases fail; with the fix: green |
| Python | the same-named methods are told apart by the number of arguments: the call lands on the override and is no longer a gap of the model | `PythonOverloadArityTest` (2 cases) | without the fix: both cases fail (the call is dropped and counted as one unresolved reference); with the fix: 52 cases green |
| Python | the dynamic attributes enter the model: the literal names of `setattr`, `getattr` and `delattr` become instance attributes and data accesses | `PythonDynamicAttributeTest` (4 cases) | without the fix: 3 of the 4 cases fail; with the fix: 56 cases green |
| Python | the dictionary style attributes enter the model: `order.__dict__["total"]` becomes an attribute access of that object (the same thing as `order.total`) and the six false gaps are gone | `PythonDictStyleAttributeTest` (4 cases) | with the fix reverted: all four cases fail; with the fix: 60 cases green |
| Python | an unannotated parameter is no longer taken for a type: the list of the parameter types keeps the arity of the signature, and the entry of a parameter whose type is not known is null | `PythonParameterTypeTest` (3 cases), `UnknownParameterTypeTest` (3 cases) | with the fix reverted: 2 of the 3 cases fail; measured: three classes were reported as a clump of data (clump_params=3) only because their unannotated parameters carry the same names, and the three findings are gone after the fix |
| Python | an unannotated parameter is typed by the **call sites**: the object the caller hands over says what the parameter holds, and the read on the parameter in the body is a data access of that type | `PythonGivenParameterTypeTest` (4 cases) | with the fix reverted: 2 of the 4 cases fail; with the fix: 73 cases green |
| Python | the result of a call takes the type that the callee declares: a local variable `product = build_product(...)` holds a `Product` when `build_product` says `-> Product`, so the read of its field is a data access of that type (the signatures are linked before the bodies, so a caller that stands first is no problem); a name without a receiver reaches the module level, so two module level functions that carry it are not told apart | `PythonReturnTypeTest` (3 cases), `PythonAmbiguousReturnTypeTest` (3 cases) | with the link reverted: 2 of the 3 cases fail; with the ambiguous name guessed instead of skipped: 1 of the 3 cases fails; with the fix: 66 cases green |
| Python | two variables that call each other no longer send the resolver in a circle: the guard runs through the whole chain, and a name that comes back stops the walk (the type of such a pair is **not known**, skipped, never guessed) | `PythonRecursiveTypeTest` (4 cases) | with the fix reverted all four report an error (StackOverflowError / IndexOutOfBounds); with it restored all 79 cases pass |
| Python | a replaced operation is no longer an ambiguity: the class itself comes first, and the bases are looked at level by level only when the class does not declare it; the attributes that every object has (`__class__` and the rest) are no longer gaps | `PythonOverrideTest` (2 cases) | with the fix reverted both fail (the call lands on an empty set, two gaps are reported); with it restored all 79 cases pass |
| Python | `list[X]` is read as the container of the standard library and not as its element type: the attribute is no longer typed as the element, a call on the container is no longer a gap, and **the element type is not lost** (a subscript is still the data access of the element) | `PythonBuiltinTypeTest` (3 cases) | with the fix reverted 2 of the 3 fail; with it restored all 82 cases pass |
| Python | the exceptions of the language are the base classes of the language and are no longer reported as gaps; a name that the module declares or imports is still a type of the project | the same | the same |
| Python | a module level alias is followed to the type it stands for: `class ThroughAlias(Alias)` really derives from `Base`, and the methods of the base class are back | `PythonTypeAliasTest` (2 cases) | with the extractor reverted both fail (the base class is a gap, the call to the method of the base class reaches nothing); with it restored all 84 cases pass |
| Python | a method that the class holds under a name is no longer a missing attribute: `self.callback` reads the bound method, and the class holds the name | `PythonMemberReferenceTest` (1 case) | with the fix reverted the sample reports a gap; with it restored all 85 cases pass |
| Python | a call on an attribute that holds a callable is no longer a missing method: `self.on_done()` calls what the attribute holds, and the class holds the attribute; the attribute is read, so it is **recorded as a data access** | `PythonCallbackNameTest` (1 case) | with the fix reverted the sample reports one unresolved reference; with it restored all are green |
| Python | a member that the class leaves to the derived classes is no longer a gap: `self.acquire()` in a mixin is held by the class that derives from it; the reference is counted, but **no edge is drawn** | `PythonMixinNameTest` (1 case) | with the fix reverted the sample reports two unresolved references; with it restored all are green |
| Python | the attributes of an exception of the language are no longer missing attributes: `self.args` comes from `BaseException`, and the frontend knows which classes derive from an exception | `PythonExceptionAttributeTest` (1 case) | with the fix reverted the sample reports one unresolved reference; with it restored all are green |
| Java | the members of a nested type reach the reference resolution pass | `JavaModernSyntaxTest` (4 cases) | without the fix: 4 failures; with the fix: green |
| Java | the body of a constructor is resolved | the same | the same |
| Java | `new X()` is recorded as a call to the constructor and as a dependency on the type | the same | the same |
| Java | the declared type of a local variable is recorded as a type reference | the same | the same |
| Java | every arm of a switch **expression** is a decision point, and the guard of a pattern switch is one too | the same | the same |
| Java | `try` is no longer a decision point, in line with the written convention of the metric definitions | the existing tests stay green - the samples hold no try or catch, so no number moves | 25 cases green |
| Java | the source roots of the symbol solver are filled in: every root under which a package lives goes into the solver, so the type references of a build with more than one module are no longer gaps | `JavaPackageLayoutTest` (3 cases) | with the fix reverted: 2 failures of the 31 cases; with the fix: 31 cases green |
| C++ | `try` is no longer a decision point (catch still is), in line with the written convention and the other five languages | `CxxDecisionTest` (3 cases; a new fixture covers try/catch, switch, the ternary and the short circuit) | without the fix: 4 becomes 5; with the fix: green |
| C++ | the language comes from the `-x` flag that was really used, so a `.h` header is no longer C | `CxxFeaturesTest` (5 cases) | without the fix: 5 failures; with the fix: 58 cases green |
| C++ | the constants of an enum are public attributes of the enum, and the read of one is a data access | the same | the same |
| C++ | a static data member is a static attribute of its type | the same | the same |
| C++ | an aggregate without a name is not modelled, and its members belong to the nearest named type that holds it | the same | the same |
| TypeScript and JavaScript | an overload set keeps the declaration **that has a body**, and the signatures are folded into it | `TypeScriptOverloadTest` (5 cases), `TypeScriptPrivateFieldTest` (3 cases), `JavaScriptPrivateFieldTest` (3 cases) | without the fix: 9 of the 11 new cases fail; with the fix: 81 cases green |
| TypeScript and JavaScript | a private `#` field is an attribute, and reading and writing it are access edges | the same | the same |
| TypeScript and JavaScript | the members of a class of JavaScript are recorded as public (a field behind a hash stays private) and a declaration at the file scope stays at the package level, so `NPA` is no longer zero on every type | `JavaScriptVisibilityTest` (5 cases) | with the fix reverted 3 of the 5 fail (`NPA` expected 3, was 0); with it restored all 112 cases are green |
| Java | the field of an anonymous class is no longer a false gap: the symbol solver cannot give an anonymous class a name and reports the type around it as the declarer, so the frontend looked for the name among the attributes of that type, did not find it and reported a gap | `JavaAnonymousClassTest` (2 cases) | with the fix reverted the sample reports two unresolved references; with it restored all are green |
| TypeScript and JavaScript | a getter and a setter keep their name, a read reaches the getter and a write reaches the setter, and the call edges come back (it is the same defect as the one of ArkTS) | `TypeScriptAccessorTest` (4 cases) | with the fix reverted: 5 failures and 1 error of the 89 cases; with the fix: 89 cases green |
| TypeScript and JavaScript | the message chain counts the property accesses that are not calls | `TypeScriptChainTest` (2 cases) | with the fix reverted: 2 failures of the 89 cases; with the fix: green |
| TypeScript, JavaScript and ArkTS | "whether it is exported" became a fact of the model (contract v4): the `export` modifier and the `export { Name }` statement at the bottom of a file enter the model, the measure `IS_EXPORTED` exists and the `UNDERUTILIZED_INTERFACE` of JavaScript is no longer a dead rule | `JavaScriptUnderutilizedInterfaceTest` (3 cases), `ExportStatementTest` (2 cases), `ArkTSExportStatementTest` (1 case) | with the fix reverted: 2 failures of the 3 cases; with the fix: green |
| TypeScript and ArkTS | A type of the project that is used **without an import** is linked **by its declaration**: the type checker knows the file the symbol is declared in, so the model does not guess it by the name (two script files share the global scope) | `TypeScriptScriptScopeTest` (3 cases), `ArkTSScriptScopeTest` (1 case) | measured: the type is in the model, the parameter points at it and the REFER edge is drawn |
| TypeScript and JavaScript | every generic type argument reaches REFER (`Box<Order>` couples to both types) | `TypeScriptGenericTest` (2 cases) | with the fix reverted: 2 failures of the 89 cases; with the fix: green |
| ArkTS | the parse diagnostics are reported file by file (the name and the line), and a bad file stays out of the model and does not take the whole round down | `ArkTSBrokenFileTest` (3 cases) | without the fix: 2 of the 3 cases fail; with the fix: 49 cases green |
| ArkTS | a getter and a setter keep their name, a read reaches the getter and a write reaches the setter, and the call edges come back | `ArkTSAccessorTest` (4 cases) | without the fix: 4 failures; with the fix: green |
| ArkTS | the message chain counts the property accesses that are not calls | `ArkTSChainTest` (2 cases) | without the fix: 2 failures; with the fix: green |
| ArkTS | every generic type argument reaches REFER (`Box<Order>` couples to both types) | `ArkTSGenericTest` (2 cases) | without the fix: 2 failures; with the fix: green |
| ArkTS | the white list of the ArkUI decorators holds `ComponentV2`, `Local`, `Event` and `Monitor`, so the false warning is gone | `ArkTSComponentV2Test` (3 cases) | with the white list reverted: 2 of the 3 cases fail; with the fix: 50 cases green |
| Go | a local built with `&T{}` or `new(T)` has a type, and the read of a field and the call of a method land on it | `GoLocalTypeTest` (4 cases) | without the fix: 3 of the 4 cases fail; with the fix: 60 cases green |
| Go | the methods of an embedded struct are promoted, and the call lands on the type that **declares** the method | `GoEmbeddingTest` (5 cases) | without the fix: 2 of the 5 cases fail; with the fix: green |
| Go | the implicit satisfaction of an interface is recorded as an INHERIT relation (the same one as the `implements` of Java) | `GoInterfaceSatisfactionTest` (4 cases) | without the fix: 4 failures; with the fix: green |
| Go | the global accesses are read from the parse tree, so a name that only appears in a comment or in a string is no longer a read | `GoGlobalMentionTest` (3 cases) | without the fix: 2 of the 3 cases fail; with the fix: green |
| all languages | the **wording** of a gap is one place in the core: the reason follows from the *kind* of the reference (`GapReason`: one sentence each for a type, an attribute, a member and a supertype), the frontends report the kind, the place and the name, and the same gap reads the same in all nine languages | `GapReasonTest` (3 cases) | with the fix reverted: 2 of the 3 cases fail; with the fix: green |
| Go | an import is a package dependency edge (the basis of SAP_BREAKER and UNSTABLE_DEPENDENCIES) | `GoImportTest` (2 cases) | without the fix: 2 failures; with the fix: green |
| Go | `TRADITION_BREAKER` is narrowed to the interfaces: a concrete type that implements an interface and has no method of its own is not a tradition breaker | `GoRulesTest` (the pinned criterion) | the criterion went from `noi >= 1 and nnew == 0` to `is_interface == 1 and noi >= 1 and nnew == 0` |
| Go | the type of the result of a call propagates: `a.M().Field` and `r := f(); r.Field` both reach the fields of the result, and a method that an embedding promotes is followed to the type that declares it | `GoChainTypeTest` (3 cases) | without the fix: 2 of the 70 cases fail; with the fix: 70 cases green |
| Kotlin | operator overloading and infix calls reach the call graph (`a + b` lands on the declared `operator fun`) | `KotlinOperatorTest` (3 cases) | without the fix: 2 of the 3 cases fail; with the fix: 68 cases green |
| Kotlin | the foreign data reached inside a lambda is recorded as an ACCESS | `KotlinLambdaAccessTest` (3 cases) | without the fix: 3 failures; with the fix: green |
| Kotlin | the `init` blocks, the property initialisers and the delegated properties reach the resolution | `KotlinConstructionTest` (3 cases) | without the fix: 3 failures; with the fix: green |
| Kotlin | an enum entry is a constant only and is no longer registered as a type | `KotlinEnumTest` (4 cases) | without the fix: 1 of the 4 cases fails; with the fix: green |
| Kotlin | a sealed class is abstract and has no implicit constructor | `KotlinSealedClassTest` (3 cases) | without the fix: 2 of the 3 cases fail; with the fix: green |
| Kotlin | the LOC of the constructor of a class with `init` blocks is no longer the LOC of the class | `KotlinConstructorLocTest` (2 cases) | without the fix: 2 failures; with the fix: green |
| Kotlin | the implicit accessors of the properties in a class body are synthesised (as the ones of the components of a primary constructor) | `KotlinPropertyAccessorTest` (2 cases) | without the fix: 2 failures; with the fix: green |
| Python | the global reads come from the parse tree: the scope of the member is collected with the `ast` module of CPython, a `global` declaration says that the name **is** the global, and an attribute of the own type is never a global - the text scan is gone | `PythonGlobalScopeTest` (4 cases) | with the fix reverted the sample holds a false GLOBAL_ACCESS edge and no edge at all for the `global` declaration; with the fix the measures of the global data of Python are right |
| Python | the read of a field of an ancestor through `super()` is a read: the extractor marks it and the frontend looks the name up in the ancestors of the type | `ReachMetricAuditTest` (4 cases) | with the fix reverted `INHERITED_USED` is 0 in the reach program; with the fix it is 1 in all nine languages |
| Python | the chain of the calls is found in the syntax tree: a call whose result is the receiver of another call is a chain of two, and the text scan that guessed it is gone | `ReachMetricAuditTest` (4 cases) | with the fix reverted the chain of the reach program is one or none; with the fix it is two in all nine languages |
| Python | an attribute of a class is read as an attribute: when the name of the owner is not a local variable, it is looked up as the name of a type of the package | `ReachMetricAuditTest` (4 cases) | with the fix reverted the read of the class attribute `calls` is not in the model; with the fix it is |
| C/C++ | the identity of a cursor holds the columns and not only its lines, so a nested expression on one line no longer gets the identity of the expression around it, and the search for the call below goes through the `UnexposedExpr` | `ReachMetricAuditTest` (4 cases) | with the fix reverted the chain of the reach program is not found; with the fix it is two, like in the other eight languages |
| Go | the export mark of a type is read: a name that starts with a capital letter is exported, and a `struct` is registered as a structure and not as a class | `GoExportTest` (2 cases) | with the fix reverted the mark of the model is `false` for an exported type and the kind is `CLASS`; with the fix they are `true` and `STRUCT` |
| Rust | the export mark of a type is read: `pub` without brackets exports it, and the `use` declarations that nothing uses are recorded | `RustExportTest` (3 cases) | with the fix reverted the mark of the model is `false` for an exported type and no `use` declaration is recorded; with the fix they are `true` and recorded |
| core (it reaches all nine languages) | a new metric `NOO_SUPERCLASS`; `TRADITION_BREAKER` counts only the overrides of a **superclass**, so an implemented interface is no longer read as inherited behaviour | `JavaTraditionBreakerTest` (3 cases) | with the criterion reverted: 1 failure (`Polite` is reported); with the fix: 28 cases green |

The reference counts of the Java sample therefore go from TYPE 106, FIELD 68 and
CALL 79 to **TYPE 111, FIELD 72 and CALL 83**, and every step is explained: the
constructor bodies add four field accesses (three in `GodClass` and one in
`Money`), the three `new Money(...)` and the one `new OrderProcessor()` count as
four calls, and the type references grow by five (three for `Money`, one for
`OrderProcessor` and one for the local variable `processor`).

### 6.1 The narrowing of one criterion: `TRADITION_BREAKER`

In the analysis of the repository itself, `TRADITION_BREAKER` went from 3
findings to **106**. The finding by finding check says: **102 of the 106 are the
nested classes that implement the `MetricCalculator` interface**.

Two things came together:

1. **The model really did get finer.** The `extends` and `implements` of a nested
   type are now resolved correctly (the result of the fixes of stage 0), and the
   INHERIT edges went from 16 to 133 - that part is a true signal.
2. **The criterion was too wide.** An interface carries a contract and not an
   implementation, so a type that implements an interface and writes nothing else
   inherits no behaviour at all, but the old criterion
   `noo >= 1 and nnew == 0` counted it as a tradition breaker. Every ordinary
   implementation of an interface would hit it, and the rule had almost no signal.

So the core got a metric `NOO_SUPERCLASS` (it counts only the overrides of a
**superclass**, while `NOO` itself stays as the literature has it), and the
criterion of the seven languages became
`noo_superclass >= 1 and nnew == 0`. After the narrowing the rule fires **3
times** in the same self-analysis: `com.example.tradition.Echo` (the fixture of
the regression test itself), `JavaScriptFrontend` and `TypeScriptFrontend` - and
all three are a real class inheritance. Go keeps the
`is_interface == 1 and noi >= 1 and nnew == 0` that deviation 13 of the metric
definitions already records (the Go tradition breaker is an interface that only forwards
another interface).

---
