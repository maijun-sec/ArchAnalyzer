> **English** | [../zh/metric-audit.md](../zh/metric-audit.md)

# Metric Audit - Every Measure, Every Language

> **Question**: of the 113 measure ids of the core, is there one that is not computed, or not
> checked, in one of the nine frontends?
>
> **Method**: the registry of the core was read, the nine frontends were run over the same
> program in their own language, and the value of every measure of every entity of that program
> was written down for each of the nine languages. The result is a table of 217 cells and 1953
> numbers, and it lives in the code: the module `arch-analyzer-audit` holds the program and the
> test that compares the table with what the nine frontends produce.

## 1. What was audited

| | |
|---|---|
| Measures in the registry | **117 calculators, 113 distinct ids** |
| Scope of the measures | METHOD 15 / PACKAGE 15 / SYSTEM 15 / TYPE 70 |
| Frontends | Java, C/C++, Python, TypeScript, JavaScript, ArkTS, Kotlin, Go, Rust |
| Program | the cross-language sample of the repository, written in all nine languages |
| Entities compared | the system, the package, the two types and three of their methods (7 entities) |
| Cells | **217** (every measure that applies to one of the seven entities) |
| Numbers | **1953** (217 cells x 9 languages) |
| Second program | the **shapes** program: a hierarchy of three types, a contract and the type that keeps it, an enumeration, the counter of the module, a recursion, two members with the same body and a call across the packages - written in all nine languages as well |
| Entities of the second program | the system, the package of the core, ten types and six of their members (17 entities) |
| Cells of the second program | **807** |
| Numbers of the second program | **7193** (807 cells x 9 languages, of which 70 are empty because JavaScript has no enumeration in the program) |
| Third program | the **reach** program: a call made on the result of another call, a group of parameter types that travel together, a type that takes its data from a type of another package, a type that reads a global variable of another package, two types that write the same lines, a member that reads a field of an ancestor, a static member and a function at the scope of the module - written in all nine languages as well |
| Cells of the third program | **14** (the fourteen measures that the two other programs never reach) |
| Numbers of the third program | **126** (14 cells x 9 languages) |
| Fourth program | the **facets** program: a type with an accessor, a base type and the type that overrides its member, a type whose data the other package reads, the second type of a pair of parameters that travel together, a type that is abstract in the language that has abstract classes, a type that is an alias in the language that has type aliases, three readers that take the same pair and the caller that fills their parameters - written in all nine languages as well |
| Cells of the fourth program | **11** (the measures of the facets that the three other programs never reach) |
| Numbers of the fourth program | **99** (11 cells x 9 languages) |

The program is small on purpose. It holds two types, a collaborator, a decision inside a
decision, a read of the state of the collaborator and a write to the state of its own type:

```java
public class Sample {
    private int counter;
    private int other;

    public int run(Helper helper, int first, int second, int third) {
        int result = 0;
        if (first > 0) {
            if (second > 0) {
                result = first + second;
            } else {
                result = first - second;
            }
        } else {
            result = 0;
        }
        result = result + counter;
        result = result + helper.add(third);
        result = result + helper.total;
        return result;
    }

    public void step() {
        counter = counter + 1;
    }
}

class Helper {
    int total;

    public int add(int amount) {
        total = total + amount;
        return total;
    }
}
```

## 2. The result

| Question | Answer |
|---|---|
| Is there a measure that one of the nine frontends does not compute? | **No.** Every one of the 113 ids computes in every one of the nine languages, on every entity of the right scope. |
| Is there a measure that throws, or that returns a value that is not a number? | **No.** Not one of the 1953 numbers is `NaN`, infinite or missing. |
| Do the nine languages agree? | **156 of the 217 cells are the same in all nine languages.** The other 61 differ, and every one of them is a fact of the language. |
| Is a measure that is never compared with another language able to drift? | **No.** The table lives in the test of the module `arch-analyzer-audit`, and a measure that is added to the core later fails the build until it is in the table. |
| Does every measure mean the same thing in every language? | **No, and it is written down.** The capability audit gives a verdict for each of the 972 cells - 919 full, no degraded cell at all, 53 not applicable and none unreliable - and the verdict is compared with the documentation by the test (`metric-capability-audit.md`). |
| Can a measure compute a number that does not mean what it says? | **No cell can.** The first run of the audit found three that could - the three measures of the global data of Python, which were computed from a text scan of the body of the member and took an attribute of the own type for a read of the global variable of the same name (D86). The global data of Python is read from the parse tree now, and the second run of the audit found no other. |

The counts of the cells that differ from the column of Java:

| Language | Cells that differ from Java | Why |
|---|---|---|
| Go | **6** | Go writes a member that is not exported with a small letter, so the number of the public members is zero; and a type of Go is a structure that is exported, where Java has a class that is not |
| C/C++ | **2** | C++ has a namespace above the file, so the system holds two packages; the state of a structure is public, so the number of the public attributes is one |
| TypeScript | **34** | the constructor is written down and is a member; the types are exported; the attributes of an instance are public |
| ArkTS | **37** | as TypeScript, and the type of ArkTS is a structure |
| Python | **38** | the constructor is written down and is a member; the attributes of an instance are public; a body has no braces |
| Kotlin | **47** | the compiler writes an accessor for every property, and the accessor is a member |
| JavaScript | **35** | the program holds no call that fills the parameter, so the type of the receiver comes from the members that are called on it; the coupling of the program is the coupling of the other languages |
| Rust | **5** | the file is a module above the package, so the system holds two packages; and a type of Rust is a structure that is exported, where Java has a class that is not |

## 3. The findings of the audit

### 3.1 The accessors of Kotlin did not reach the property they serve - fixed

The Kotlin frontend registers the accessor that the compiler writes for a property as a member of
the type, and it marks it as an accessor. It did **not** record that the accessor reads the
property it serves. The consequence is not a small one: the cohesion measures count the pairs
of members that reach the same attribute of their own type, and the accessors reached none.

On the cross-language sample, the tight cohesion of the type `Sample` was **1/15 = 0.067** in
Kotlin and **1/1 = 1.0** in the seven other languages. The Kotlin type has six members that the
cohesion looks at, and the six of them had exactly one pair in common, because only the pair
`price` and `readOpen` read the same attribute. The other three members are the accessors of the
two properties, and they read nothing at all.

The frontend now records the access of the property on the accessor it writes, the same way a
getter that is written down records it. The tight and the loose cohesion of the type `Sample`
are **7/15 = 0.467** now, the pairs that share an attribute are seven instead of one, and every
member of the type is cohesive.

Measured on the ground-truth sample of the Kotlin module, where the numbers are counted by hand:

| Measure | Before | After |
|---|---|---|
| `TCC` | 1/15 | **6/15** |
| `LCC` | 1/15 | **6/15** |
| `CM_PAIRS` | 1 | **6** |
| `CM` | 2 | **6** |
| `NCM` | 4 | **0** |
| `LCOM` | 1 - 1/15 | **1 - 6/15** |
| `LCOM_H` | 4/6 | **0** |

The rule layer of Kotlin is not changed by the fix: the same 102 findings come out of the samples
of the module. The fix removes an understatement, not a finding.

### 3.2 JavaScript hid the whole family of the coupling - fixed

The TypeScript family reads the receiver of a call and of a field through the type checker of the
compiler. In TypeScript and ArkTS the parameter carries the type in an annotation, so the
receiver is known. In JavaScript there is no annotation, and a parameter that the compiler
cannot infer has the type `any`:

```javascript
run(helper, first, second, third) {
    result = result + helper.add(third);   // the receiver is `any`
    result = result + helper.total;        // the receiver is `any`
}
```

Measured: with the type of the parameter written in a JSDoc comment, the call is resolved and
the model holds the edge `CALL Sample.run(4) -> Helper.add(1)`. Without it, the model held no
call, no access and no reference to the collaborator, and the whole family of the coupling
(`CBO`, `FANOUT`, `FANIN`, `RFC`, `ATFD`, `FDP`, `AFD`, `LAA`, `ACCESSED_TYPES`,
`AFFECTED_CALLERS`, `CLIENT_CLASSES`, `INDIRECT_DEPS`, `CALLERS`, `UNUSED_MEMBERS`) read zero.
The gap list records it as **D72**.

The frontend now asks the **call sites** what they fill the parameter with. A caller hands
over a value, the compiler knows the type of that value, and the parameter takes it:

```javascript
const helper = new Helper();
app.run(helper);          // the parameter of run holds a Helper
```

A parameter that two call sites fill with two different types keeps no type, because nothing
says which one it holds: the frontend does not guess, and a guess would invent couplings that
the code does not have.

Measured: the facets program of the audit writes no type down at all in its JavaScript
version, and its coupling is the coupling of the same program in Java - the measure of the
foreign data is three and the measure of the providers is one in both, and the measure of the
clump of parameters and the measure of the shared attributes are the same as well. The
JavaScript column of the table of the facets program is the column that differs from Java in
nothing at all. The regression test is `JavaScriptCallSiteInferenceTest` (4 cases).

### 3.3 Four frontends could not resolve a call to an inherited member - fixed

The TypeScript family and Kotlin looked for the member of a call in the type that writes the
call and in the package of the file, and nowhere else. A member that a base class declares is
therefore not found when a class that derives from it calls it:

```typescript
class Middle extends Base {
    twice(): number {
        return this.value() * 2;   // `value` is declared in Base
    }
}
```

Measured on the shapes program: the model of TypeScript, JavaScript and ArkTS held two calls
that were not resolved (`value` and `twice`), the model of Kotlin held one (`value`), and
every one of them was counted as a gap in the model. The consequence reaches the whole family
of the coupling - `FANOUT`, `CBO`, `RFC`, `CLIENT_CLASSES` and `AFFECTED_CALLERS` were low -
and the completeness of the model fell.

The frontends now walk the chain of the base classes when they look for the member of a call,
the same way they already walked it for an attribute and for an accessor. The eight models
hold the same five calls for the shapes program now, and the number of the gaps of every one
of them is zero.

The Kotlin case had a second cause, and it is a fact of the compiler: the compiler hands the
**fake override** of an inherited member, and the type that holds it is the class that derives
from it and not the class that declares it. The call `value()` inside `Middle` was recorded as
a call to `Middle.value` - a member the model does not hold. The resolver walks the chain of
the base classes as well and keeps the class that declares the member.

The sample of Kotlin needed a word more: a class of Kotlin is closed, so a class that is
inherited has to be written `open`. The sample of the audit says so, and the compiler reports
no error on it.

### 3.4 Python counted the enumeration of the standard library as a gap in the model - fixed

Python has no enumeration type: an enumeration is a class that derives from `enum.Enum`. The
frontend looked for the base class in the model, did not find it there, and counted the name as
a reference that the model does not resolve. The Java frontend does not do that: a type that
the solver names and that the model does not hold belongs to a library, and its absence from
the model is not a gap in it.

The Python frontend now holds the same rule: a base class that the module imports comes from
another module, and a module outside the project is not part of the model. The TypeScript
family got the same rule: a supertype that the compiler knows and that is declared outside of
the project is a type of a library, and not a gap. The program of the audit has no supertype
of a library in TypeScript, so the number of that program does not change there - the rule is
written down because the next program that has one will not count it as a gap.

Measured: the number of the gaps of the shapes program went from one (Python) and two
(TypeScript, JavaScript and ArkTS, the two calls of 3.3) to **zero in all nine languages**.
## 4. The facts of the languages that the table records

| Fact | Languages | What it changes |
|---|---|---|
| The constructor is written down and is a member | Python, TypeScript, JavaScript, ArkTS | `NOM`, `NOM_NONACC`, `NOPUBM`, `WMC`, `WOC`, `CYCLO`, `AVG_CYCLO`, `AVG_LOC`, `SYS_METHODS`, `SYS_COMPLEXITY` |
| The attributes of an instance are public | Python, JavaScript, ArkTS | `NPA` |
| The type is exported | TypeScript, JavaScript, ArkTS | `IS_EXPORTED` |
| The type is a structure | ArkTS | `IS_STRUCT` |
| The compiler writes an accessor for every property | Kotlin | `NOM`, `NOM_ACC`, `NCM`, `TCC`, `LCC`, `LCOM`, `NNEW`, `WMC`, `WOC` and every measure that counts the members |
| The property of another type is reached through its accessor | Kotlin | `ATFD_W` (one instead of two) |
| The namespace stands above the file | C/C++ | `SYS_PACKAGES` |
| The state of a structure is public | C/C++ | `NPA` |
| A member that is not exported is written with a small letter | Go | `NOPUBM` |
| A body has no braces | Python | `LOC`, `NLOC` |
| The type of the receiver is taken from the call sites that fill the parameter | JavaScript | the family of the coupling is the coupling of the same program in a language that writes its types down, as soon as a call fills the parameter |

The second program adds these facts:

| Fact | Languages | What it changes |
|---|---|---|
| The enumeration is a type of the language | Java, TypeScript, ArkTS, Kotlin, C/C++ | `IS_ENUM` |
| The enumeration is a class that derives from the one of the standard library | Python | `IS_ENUM` is zero and the class has no member |
| The enumeration is a type of an integer | Go | `IS_ENUM` is zero and the three colours are constants |
| The enumeration is an object of constants and not a type | JavaScript | the program holds nine types and not ten, and the whole column of the colour is empty |
| The state of the module is a static attribute of the type that owns it | Java | the system holds no global and the counter holds an attribute |
| The state of the module is a variable of the module | Python, C/C++, TypeScript, JavaScript, ArkTS, Kotlin | the system holds one global |
| The constants of the module are globals as well | Go | the system holds four globals and not one |
| The contract is an interface | Java, TypeScript, ArkTS, Kotlin, Go | `IS_INTERFACE` |
| The contract is an abstract class | C/C++ | `IS_INTERFACE` is zero and `IS_ABSTRACT` is one |
| The contract is a plain class | Python, JavaScript | `IS_INTERFACE` is zero and `IS_ABSTRACT` is zero |
| The type that keeps the contract fulfils it | Java, C/C++, TypeScript, ArkTS, Kotlin, Go, Rust | `NIF` is one |
| The base of the hierarchy is an abstract class | Java, TypeScript, ArkTS, Kotlin | `IS_ABSTRACT` is one, and the middle fulfils the contract of the base: its `NIF` is one |
| The destructor is written down and is a member | C/C++ | two members more than the others |
| The class that is inherited is written `open` | Kotlin | a fact of the sample, not of the measure |
| The type is a structure | Rust | `IS_STRUCT` |
| There is no class inheritance at all | Rust | `DIT` is one, `ANCESTORS`, `NDD` and `HIT` are zero |
| The contract is a trait, and a trait is a promise | Rust | `IS_INTERFACE`, and the tree of the classes stays empty |
| The state of the module is a `static` of the module | Rust | the system holds one global, and the member that writes it draws a global access |
| The variants of an enumeration are not attributes | Rust | the enumeration holds no attribute |
| The accessor is decided on the body of the member | Rust | `NOM_ACC` is one where Java has none |
| The member of a trait implementation is private unless it is written `pub` | Rust | `NOPUBM` |
| The body of the counter writes the global in an `unsafe` block | Rust | `LOC`, `NLOC` |

The fourth program adds these facts:

| Fact | Languages | What it changes |
|---|---|---|
| A program has no import that nothing uses | C/C++, Go | `UNUSED_IMPORTS` is zero |
| A type has no class inheritance at all | Go, Rust | `NOO_SUPERCLASS` does not apply |
| A class is abstract | Python | `IS_ABSTRACT` is one |
| A type is an alias and not a class | TypeScript, ArkTS | `IS_STRUCT` is one |
| A type is a structure | Go, Rust | `IS_STRUCT` is one |
| Two types keep the same promise and write the same lines | Rust | `DUP_LINES_SIBLING` is six |

## 5. The table

The cells are the measures of the seven entities of the program. The column of Java is the truth
counted by hand; the other columns are the behaviour of the other languages, and every
difference from the column of Java is one of the facts of the table above.

The second program has a table of its own, and it is the bigger one: **807 cells and 7193
numbers**, over seventeen entities. It lives in the same module, in
`ShapesMetricAuditTest`, and it is read the same way. The counts of the cells of that second
program that differ from the column of Java:

| Language | Cells that differ from Java | Why |
|---|---|---|
| TypeScript | **20** | the enumeration is exported and the counter is a variable of the module |
| ArkTS | **20** | as TypeScript |
| Go | **70** | Go has no class inheritance, so the measures of the hierarchy read zero and the inherited members are none; the enumeration is a type of an integer; the constants are globals; and the types are structures that are exported, where Java has classes that are not |
| C/C++ | **72** | the namespace stands above the file, the destructor is a member and the enumeration is a type of the language; the destructor is an inherited member of the child class as well |
| JavaScript | **68** | the enumeration is not a type at all, the parameters carry no type and the members are exported; the contract of the program is a class there, so the class that keeps it inherits its members; and the package graph follows the imports, so the package dependencies of the system and the afferent coupling of the core are the same as in Java |
| Python | **84** | the constructor is written down, the enumeration is a class of the standard library, the contract is a class, the attributes of an instance are public, and the global variable of the module is read; the contract is a class, so the class that keeps it inherits its members |
| Kotlin | **96** | the compiler writes an accessor for every property and a constructor for every type, and the accessors are members; they are inherited members of the child class as well |
| Rust | **74** | Rust has no class inheritance, its types are structures that are exported, the state of the module is a `static`, the accessor is decided on the body and the member of a trait implementation is private; the inherited members read zero |

The third program - the reach program - has a table of its own: **14 cells and 126 numbers**,
over the fourteen measures that the two other programs never reach. It lives in
`ReachMetricAuditTest`, and every one of its cells is the same in all nine languages.

The fourth program - the facets program - has a table of its own as well: **11 cells and 99
numbers**, over the facets that the three other programs never reach. It lives in
`FacetsMetricAuditTest`, and the counts of the cells of that program that differ from the
column of Java are:

| Language | Cells that differ from Java | Why |
|---|---|---|
| Go | **3** | Go has no import that nothing uses, Go has no class inheritance and a type of Go is a structure |
| Rust | **3** | Rust has no class inheritance, a type of Rust is a structure and two types that keep the same promise write the same lines |
| Python | **1** | a class is abstract in Python |
| C/C++ | **1** | C and C++ have no import |
| TypeScript | **1** | a type is an alias and not a class |
| ArkTS | **1** | a type is an alias and not a class |
| Java, JavaScript, Kotlin | **0** | - |

The table of the first program, cell by cell:

| Entity | Measure | java | python | cxx | typescript | javascript | arkts | kotlin | go | rust |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| system | SYS_ABSTRACTNESS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_AVG_COMPLEXITY | 1.6667 | 1.4 | 1.6667 | 1.4 | 1.4 | 1.4 | 1.1818 | 1.6667 | 1.6667 |
| system | SYS_AVG_FANOUT | 0.3333 | 0.2 | 0.3333 | 0.2 | 0.2 | 0.2 | 0.0909 | 0.3333 | 0.3333 |
| system | SYS_CALLS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| system | SYS_COMPLEXITY | 5 | 7 | 5 | 7 | 7 | 7 | 13 | 5 | 5 |
| system | SYS_DUPLICATION | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_FREE_FUNCTIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_GLOBALS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_LOC | 23 | 23 | 23 | 30 | 30 | 30 | 36 | 23 | 23 |
| system | SYS_METHODS | 3 | 5 | 3 | 5 | 5 | 5 | 11 | 3 | 3 |
| system | SYS_NLOC | 23 | 23 | 23 | 30 | 30 | 30 | 36 | 23 | 23 |
| system | SYS_PACKAGES | 1 | 1 | 2 | 1 | 1 | 1 | 1 | 1 | 2 |
| system | SYS_PACKAGE_DEPS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_TYPES | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| system | SYS_TYPE_DEPS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| pkg | A | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | AVG_HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | AVG_NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | CA | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | CE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | D | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| pkg | DESCENDANT_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | DUP_LINES_PACKAGE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | IF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | MAX_DEP_IF | -1 | -1 | -1 | -1 | -1 | -1 | -1 | -1 | -1 |
| pkg | MIF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | NOC | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| pkg | NOC_TREE | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| pkg | PACKAGE_ATTRIBUTES | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| pkg | PACKAGE_CYCLO | 5 | 7 | 5 | 7 | 7 | 7 | 13 | 5 | 5 |
| pkg | PACKAGE_METHODS | 3 | 5 | 3 | 5 | 5 | 5 | 11 | 3 | 3 |
| pkg | PACKAGE_LOC | 23 | 23 | 23 | 30 | 30 | 30 | 36 | 23 | 23 |
| type:Sample | ACCESSED_TYPES | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | AFD | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.1667 | 0.5 | 0.5 |
| type:Sample | AFFECTED_CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | ANCESTORS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | ATFD_MAX | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | ATTR | 2 | 3 | 2 | 3 | 3 | 3 | 3 | 2 | 2 |
| type:Sample | AVG_CYCLO | 2 | 1.6667 | 2 | 1.6667 | 1.6667 | 1.6667 | 1.2857 | 2 | 2 |
| type:Sample | AVG_LOC | 9.5 | 6 | 9.5 | 7.6667 | 7.6667 | 7.6667 | 3.8571 | 9.5 | 9.5 |
| type:Sample | CBO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | CLIENT_CLASSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CLUMP_PARAMS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CM | 2 | 2 | 2 | 2 | 2 | 2 | 6 | 2 | 2 |
| type:Sample | CM_PAIRS | 1 | 1 | 1 | 1 | 1 | 1 | 7 | 1 | 1 |
| type:Sample | CPFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CROSS_PACKAGE_GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CYCLO | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 | 4 |
| type:Sample | DELEGATIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DIT | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | DUP_LINES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_LINES_LOCAL | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_LINES_SIBLING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | FANIN | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | FANOUT | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | FDP_MAX | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | GAGD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INDIRECT_DEPS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | INHERITED_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_MEMBERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_REFUSED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_OPS_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_ABSTRACT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_ENUM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_EXPORTED | 0 | 0 | 0 | 1 | 1 | 1 | 0 | 1 | 1 |
| type:Sample | IS_INTERFACE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_STRUCT | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | 1 |
| type:Sample | LAA_MIN | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 |
| type:Sample | LCC | 1 | 1 | 1 | 1 | 1 | 1 | 0.4667 | 1 | 1 |
| type:Sample | LCOM | 0 | 0 | 0 | 0 | 0 | 0 | 0.5333 | 0 | 0 |
| type:Sample | LCOM_H | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | LOC | 19 | 18 | 19 | 23 | 23 | 23 | 27 | 19 | 19 |
| type:Sample | MAX_CYCLO | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| type:Sample | MAX_LOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 | 16 |
| type:Sample | MAX_NESTING | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | NCM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NLOC | 19 | 18 | 19 | 23 | 23 | 23 | 27 | 19 | 19 |
| type:Sample | NNEW | 2 | 2 | 2 | 2 | 2 | 2 | 6 | 2 | 2 |
| type:Sample | NOA | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | NOI | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOM | 2 | 3 | 2 | 3 | 3 | 3 | 7 | 2 | 2 |
| type:Sample | NOM_ACC | 0 | 0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 |
| type:Sample | NOM_NONACC | 2 | 3 | 2 | 3 | 3 | 3 | 3 | 2 | 2 |
| type:Sample | NOO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOO_SUPERCLASS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOPUBM | 2 | 3 | 2 | 3 | 3 | 3 | 7 | 0 | 2 |
| type:Sample | NPA | 0 | 2 | 0 | 0 | 2 | 2 | 0 | 0 | 0 |
| type:Sample | NSTATIC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NSTATIC_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | RFC | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | SHARED_ATTRIBUTES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | TCC | 1 | 1 | 1 | 1 | 1 | 1 | 0.4667 | 1 | 1 |
| type:Sample | UNUSED_IMPORTS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | UNUSED_MEMBERS | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | WMC | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 | 4 |
| type:Sample | WMC_SUB | 4 | 5 | 4 | 5 | 5 | 5 | 5 | 4 | 4 |
| type:Sample | WOC | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 | 4 |
| type:Sample | NIF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | ACCESSED_TYPES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | AFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | AFFECTED_CALLERS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | ANCESTORS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | ATFD_MAX | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | ATTR | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | AVG_CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | AVG_LOC | 4 | 2.5 | 4 | 3.5 | 3.5 | 3.5 | 2.25 | 4 | 4 |
| type:Helper | CBO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | CLIENT_CLASSES | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | CLUMP_PARAMS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CM | 0 | 0 | 0 | 0 | 0 | 0 | 3 | 0 | 0 |
| type:Helper | CM_PAIRS | 0 | 0 | 0 | 0 | 0 | 0 | 3 | 0 | 0 |
| type:Helper | CPFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CROSS_PACKAGE_GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CYCLO | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 | 1 |
| type:Helper | DELEGATIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DIT | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | DUP_LINES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_LINES_LOCAL | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_LINES_SIBLING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | FANIN | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | FANOUT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | FDP_MAX | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | GAGD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INDIRECT_DEPS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_MEMBERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_REFUSED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_OPS_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_ABSTRACT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_ENUM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_EXPORTED | 0 | 0 | 0 | 1 | 1 | 1 | 0 | 1 | 1 |
| type:Helper | IS_INTERFACE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_STRUCT | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | 1 |
| type:Helper | LAA_MIN | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | LCC | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | LCOM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | LCOM_H | 1 | 1 | 1 | 1 | 1 | 1 | 0 | 1 | 1 |
| type:Helper | LOC | 4 | 5 | 4 | 7 | 7 | 7 | 9 | 4 | 4 |
| type:Helper | MAX_CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | MAX_LOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 | 4 |
| type:Helper | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NCM | 1 | 1 | 1 | 1 | 1 | 1 | 0 | 1 | 1 |
| type:Helper | NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NLOC | 4 | 5 | 4 | 7 | 7 | 7 | 9 | 4 | 4 |
| type:Helper | NNEW | 1 | 1 | 1 | 1 | 1 | 1 | 3 | 1 | 1 |
| type:Helper | NOA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | NOI | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOM | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 | 1 |
| type:Helper | NOM_ACC | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 0 | 0 |
| type:Helper | NOM_NONACC | 1 | 2 | 1 | 2 | 2 | 2 | 2 | 1 | 1 |
| type:Helper | NOO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOO_SUPERCLASS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOPUBM | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 0 | 1 |
| type:Helper | NPA | 0 | 1 | 1 | 1 | 1 | 1 | 1 | 0 | 0 |
| type:Helper | NSTATIC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NSTATIC_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | RFC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | SHARED_ATTRIBUTES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | TCC | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | UNUSED_IMPORTS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | UNUSED_MEMBERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | WMC | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 | 1 |
| type:Helper | WMC_SUB | 1 | 2 | 1 | 2 | 2 | 2 | 2 | 1 | 1 |
| type:Helper | WOC | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 | 1 |
| type:Helper | NIF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | ATFD | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.run | ATFD_W | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 2 | 2 |
| method:Sample.run | CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | CYCLO | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.run | FDP | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.run | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | LAA | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 | 0.5 |
| method:Sample.run | LOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 | 16 |
| method:Sample.run | MAX_NESTING | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| method:Sample.run | NLOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 | 16 |
| method:Sample.run | NPARAM | 4 | 4 | 4 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Sample.run | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | EXTERNAL_CALLS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.run | EXTERNAL_TYPES | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.step | ATFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | ATFD_W | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.step | FDP | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | LAA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.step | LOC | 3 | 2 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.step | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | NLOC | 3 | 2 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.step | NPARAM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | EXTERNAL_CALLS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | EXTERNAL_TYPES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | ATFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | ATFD_W | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | CALLERS | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | FDP | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | LAA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | LOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Helper.add | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | NLOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Helper.add | NPARAM | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | EXTERNAL_CALLS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | EXTERNAL_TYPES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

## 6. How the table is kept honest

The module `arch-analyzer-audit` holds the program in all nine languages and the test that
compares the table with what the nine frontends produce. The test has four cases, the second
program has the same four in `ShapesMetricAuditTest`, and the third program - the reach
program, which holds the fourteen measures that the two other programs never reach - has its own
four in `ReachMetricAuditTest`, and the fourth program - the facets program, which holds the
facets that the three other programs never reach - has its own four in `FacetsMetricAuditTest`:

1. **every measure of the program has the value of the table in every language** - the 1953
   numbers are compared one by one;
2. **every measure of the registry is in the table** - a measure that is added to the core
   later and is not in the table fails the build;
3. **the measures that differ from Java are the ones the audit writes down** - the number of the
   cells that differ per language is pinned, so a frontend that starts or stops differing has
   to be written down here;
4. **no measure of the program is missing in any language** - every measure of the registry is
   computed for every entity of every language, and every value is a number.

The chain of the verification is therefore:

| Level | What it holds |
|---|---|
| The core | a hand-built model with an expectation counted by hand for **every one of the 113 ids** (`MetricGroundTruthTest`) |
| Every frontend | a sample small enough to be counted with a pencil, with an absolute expectation for the measures of the size, the shape, the cohesion, the coupling and the inheritance (`MetricGroundTruthTest` of the module) |
| All nine frontends together | the tables of this document: **every measure of the registry, in every language**, over three programs (`arch-analyzer-audit`) |
| The second program | the truth of the shapes program in Java, counted by hand (`ShapesGroundTruthTest`): ten types, ten members, forty two lines, five calls, one decision, a hierarchy of three levels, a contract, an enumeration, a copy of seven lines and a call across the packages |
| The third program | the truth of the reach program: a chain of calls, a group of parameter types that travel together, a type that takes its data from a type of another package, a type that reads a global variable of another package, two types that write the same lines, two types that share a supertype and write the same lines, a member that reads a field of an ancestor, a static member, an attribute that three types read and a function at the scope of the module (`ReachMetricAuditTest`) |
| The package graph of the script dialects | the imports of a package are a fact of the model (contract v5), and the truth of the shapes program says that the package dependencies of the system and the afferent coupling of the core are the same in JavaScript as in the other eight languages - the cells of the shapes program that differ from Java go from 70 to **68** (D211) |


## 7. What is left

| | |
|---|---|
| A measure that is never computed in a language | none |
| A measure whose value is checked against another language | none: all 113 |
| A measure whose value is checked against a hand-counted number | all 113, on the model of the core, and 52 to 54 of them again on a real sample of each of the eight frontends |
| The coupling of a JavaScript project whose types are not written down | **closed.** The type of the parameter is taken from the call sites that fill it, and the coupling of the facets program of JavaScript is the coupling of the same program in Java (D72) |
| The corpus that says how many findings a rule set misses | still missing (F3) |
| The measures that the sample does not exercise - the inheritance family, the enumerations, the globals, the duplicated code | **closed.** The second program of the audit - the shapes - holds a hierarchy of three levels, a contract, an enumeration, the counter of the module, a recursion and a copy of seven lines, and it is written in all nine languages: **807 cells and 7193 numbers** are compared across the languages, and the truth of the Java program is counted by hand in `ShapesGroundTruthTest`. The third program holds the fourteen measures that the two other programs never reach, and the fourth one the facets that the three other programs never reach |
| The Rust frontend | **closed.** The route was measured (the ANTLR grammar of Rust reads 92.7 % of the files of 28 real crates, with the six patches that are written down), the two decisions that Rust forces on the model are written down in the metric definitions (chapter 24), the frontend exists, and Rust is the ninth column of the table of the second program |
| The capability of the measures in the nine languages | **closed.** A third audit asks what every one of the 113 measures can mean in each of the nine languages and gives a verdict for each of the **1017 cells**: 964 are full, none is degraded, 53 do not apply and none is unreliable. The matrix lives in the test of the module and is compared with the documentation, so the two cannot drift apart. The gaps it found are **D81 to D86**, the second run of it found **D87 to D89** and the third run found **D90 to D92**; all twelve of them are fixed (`metric-capability-audit.md`) |
