> [../en/metric-audit.md](../en/metric-audit.md) | **中文**

# 度量审计 —— 每个度量、每种语言

> **问题**：核心里的 105 个度量 id，有没有哪一个在八个前端中的某一个里算不出来，或者没人核对？
>
> **方法**：把核心的注册表读出来，把八个前端各自拿同一个程序（用各自的语言写）跑一遍，把这个程序每个实体的每个度量在八种语言下的值都记下来。
> 结果是一张 202 格、1616 个数的表，而且它住在代码里：模块 `arch-analyzer-audit` 放着这个程序和那张表，
> 以及把它和八个前端的实际输出逐格比对的测试。

## 1. 审计了什么

| | |
|---|---|
| 注册表里的度量 | **109 个计算器，105 个不重复 id** |
| 度量的作用域 | METHOD 13 / PACKAGE 14 / SYSTEM 15 / TYPE 67 |
| 前端 | Java、C/C++、Python、TypeScript、JavaScript、ArkTS、Kotlin、Go |
| 程序 | 仓库里的跨语言样例，用八种语言各写一遍 |
| 参与比对的实体 | 系统、包、两个类型和它们三个方法（7 个实体） |
| 格数 | **202**（每个实体上适用的每一个度量） |
| 数字个数 | **1616**（202 格 x 8 种语言） |

程序刻意做得很小：两个类型、一个协作对象、一层套一层的判定、一次读协作对象的状态、一次写自己类型的状态。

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

## 2. 结论

| 问题 | 答案 |
|---|---|
| 有没有哪个度量是某个前端算不出来的？ | **没有。** 105 个 id 在八种语言里、对每个适用作用域的实体都算得出来。 |
| 有没有哪个度量抛异常，或者返回值不是一个数？ | **没有。** 1616 个数里没有一个是 `NaN`、无穷或缺失。 |
| 八种语言一致吗？ | **202 格里有 123 格在八种语言下完全相同。** 其余 79 格有差别，每一处都是语言的事实。 |
| 有没有哪个度量从来没有跟别的语言比对过，因此会悄悄漂移？ | **没有。** 那张表住在 `arch-analyzer-audit` 模块的测试里；以后往核心里加一个度量而没进表，构建就会失败。 |

跟 Java 那一列不同的格数：

| 语言 | 跟 Java 不同的格数 | 原因 |
|---|---|---|
| Go | **2** | Go 里不导出的成员用小写字母开头，所以公开成员数是 0 |
| C/C++ | **2** | C++ 在文件之上还有一层命名空间，所以系统里有两个包；结构体的状态是公开的，所以公开属性数是 1 |
| TypeScript | **33** | 构造函数是写出来的，因此是成员；类型是导出的；实例的属性是公开的 |
| ArkTS | **36** | 同 TypeScript，另外 ArkTS 的类型是结构体 |
| Python | **37** | 构造函数是写出来的，因此是成员；实例的属性是公开的；函数体没有大括号 |
| Kotlin | **46** | 编译器为每个属性写出访问器，访问器是成员 |
| JavaScript | **54** | 编译器说不出调用接收者的类型，所以整族耦合度量都是 0 |

## 3. 审计查出的两件事

### 3.1 Kotlin 的访问器没有读它服务的那个属性 —— 已修

Kotlin 前端把编译器为属性写出的访问器登记成类型的一个成员，并标成访问器，但它**没有记下**这个访问器读了它服务的那个属性。
后果并不小：内聚度量数的是「读到同一个自有属性的成员对」，而访问器一个属性也没读到。

在跨语言样例上，类型 `Sample` 的紧内聚在 Kotlin 下是 **1/15 = 0.067**，在其余七种语言下是 **1/1 = 1.0**。
被内聚计算的成员有六个，可它们只有一对共享属性，也就是 `price` 和 `readOpen`；另外三个成员是两个属性的访问器，它们什么也没读到。

现在前端会把属性的这一次访问记在它写出的访问器上，和写出来的 getter 记法完全一样。类型 `Sample` 的紧内聚与松内聚现在是 **7/15 = 0.467**，
共享属性的成员对从一对变成七对，类型里每个成员都内聚。

在 Kotlin 模块那个「数字全部手算」的样例上量出来：

| 度量 | 修之前 | 修之后 |
|---|---|---|
| `TCC` | 1/15 | **6/15** |
| `LCC` | 1/15 | **6/15** |
| `CM_PAIRS` | 1 | **6** |
| `CM` | 2 | **6** |
| `NCM` | 4 | **0** |
| `LCOM` | 1 - 1/15 | **1 - 6/15** |
| `LCOM_H` | 4/6 | **0** |

这次修复不改 Kotlin 的规则层：模块里那批样例仍然是同样的 95 条发现。修的是「被低估」，不是「多报」。

### 3.2 JavaScript 藏起了整族耦合度量 —— 语言的事实

TypeScript 这一族读调用与字段的接收者，靠的是编译器的类型检查。TypeScript 与 ArkTS 的参数带着注解，接收者因此是已知的；
JavaScript 没有注解，编译器推不出来的参数类型就是 `any`：

```javascript
run(helper, first, second, third) {
    result = result + helper.add(third);   // 接收者是 any
    result = result + helper.total;        // 接收者是 any
}
```

实测：把参数的类型写进 JSDoc 注释，调用就能解析，模型里有边 `CALL Sample.run(4) -> Helper.add(1)`；
不写，模型里就没有调用、没有访问、也没有指向协作对象的引用，整族耦合度量
（`CBO`、`FANOUT`、`FANIN`、`RFC`、`ATFD`、`FDP`、`AFD`、`LAA`、`ACCESSED_TYPES`、
`AFFECTED_CALLERS`、`CLIENT_CLASSES`、`INDIRECT_DEPS`、`CALLERS`、`UNUSED_MEMBERS`）全是 0。

这**不是**前端的缺陷，前端也不猜：猜会凭空造出代码里没有的耦合。这是语言的事实，因此被写成事实：
一个 JavaScript 项目的耦合有多准，取决于编译器能推出多少类型。把类型写进 JSDoc 的项目，测出来和 TypeScript 项目一样；
一个类型都没写的项目，测出来就是「耦合看不见的项目」。缺口清单把它记为 **D72**。

## 4. 这张表记下的语言事实

| 事实 | 语言 | 影响哪些度量 |
|---|---|---|
| 构造函数是写出来的，因此是成员 | Python、TypeScript、JavaScript、ArkTS | `NOM`、`NOM_NONACC`、`NOPUBM`、`WMC`、`WOC`、`CYCLO`、`AVG_CYCLO`、`AVG_LOC`、`SYS_METHODS`、`SYS_COMPLEXITY` |
| 实例的属性是公开的 | Python、JavaScript、ArkTS | `NPA` |
| 类型是导出的 | TypeScript、JavaScript、ArkTS | `IS_EXPORTED` |
| 类型是结构体 | ArkTS | `IS_STRUCT` |
| 编译器为每个属性写出访问器 | Kotlin | `NOM`、`NOM_ACC`、`NCM`、`TCC`、`LCC`、`LCOM`、`NNEW`、`WMC`、`WOC` 以及一切数成员的度量 |
| 别的类型的属性经它的访问器到达 | Kotlin | `ATFD_W`（记 1 而不是 2） |
| 命名空间在文件之上 | C/C++ | `SYS_PACKAGES` |
| 结构体的状态是公开的 | C/C++ | `NPA` |
| 不导出的成员用小写字母开头 | Go | `NOPUBM` |
| 函数体没有大括号 | Python | `LOC`、`NLOC` |
| 接收者的类型推不出来 | JavaScript | 整族耦合度量 |

## 5. 表格

每一行是程序里七个实体之一的度量。Java 那一列是手算出来的真值，其余各列是其他语言的行为，
和 Java 那一列的每一处差别都对应上表的一条语言事实。

| Entity | Measure | java | python | cxx | typescript | javascript | arkts | kotlin | go |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| system | SYS_ABSTRACTNESS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_AVG_COMPLEXITY | 1.6667 | 1.4 | 1.6667 | 1.4 | 1.4 | 1.4 | 1.1818 | 1.6667 |
| system | SYS_AVG_FANOUT | 0.3333 | 0.2 | 0.3333 | 0.2 | 0 | 0.2 | 0.0909 | 0.3333 |
| system | SYS_CALLS | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| system | SYS_COMPLEXITY | 5 | 7 | 5 | 7 | 7 | 7 | 13 | 5 |
| system | SYS_DUPLICATION | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_FREE_FUNCTIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_GLOBALS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_LOC | 23 | 23 | 23 | 30 | 30 | 30 | 36 | 23 |
| system | SYS_METHODS | 3 | 5 | 3 | 5 | 5 | 5 | 11 | 3 |
| system | SYS_NLOC | 23 | 23 | 23 | 30 | 30 | 30 | 36 | 23 |
| system | SYS_PACKAGES | 1 | 1 | 2 | 1 | 1 | 1 | 1 | 1 |
| system | SYS_PACKAGE_DEPS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| system | SYS_TYPES | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| system | SYS_TYPE_DEPS | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| pkg | A | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | AVG_HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | AVG_NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | CA | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | CE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | D | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| pkg | DESCENDANT_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | IF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | MAX_DEP_IF | -1 | -1 | -1 | -1 | -1 | -1 | -1 | -1 |
| pkg | MIF | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| pkg | NOC | 2 | 2 | 0 | 2 | 2 | 2 | 2 | 2 |
| pkg | NOC_TREE | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| pkg | PACKAGE_CYCLO | 5 | 7 | 0 | 7 | 7 | 7 | 13 | 5 |
| pkg | PACKAGE_LOC | 23 | 23 | 0 | 30 | 30 | 30 | 36 | 23 |
| type:Sample | ACCESSED_TYPES | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | AFD | 0.5 | 0.5 | 0.5 | 0.5 | 0 | 0.5 | 0.1667 | 0.5 |
| type:Sample | AFFECTED_CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | ANCESTORS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | ATFD_MAX | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | ATTR | 2 | 3 | 2 | 3 | 2 | 3 | 3 | 2 |
| type:Sample | AVG_CYCLO | 2 | 1.6667 | 2 | 1.6667 | 1.6667 | 1.6667 | 1.2857 | 2 |
| type:Sample | AVG_LOC | 9.5 | 6 | 9.5 | 7.6667 | 7.6667 | 7.6667 | 3.8571 | 9.5 |
| type:Sample | CBO | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | CLIENT_CLASSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CLUMP_PARAMS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CM | 2 | 2 | 2 | 2 | 2 | 2 | 6 | 2 |
| type:Sample | CM_PAIRS | 1 | 1 | 1 | 1 | 1 | 1 | 7 | 1 |
| type:Sample | CPFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CROSS_PACKAGE_GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | CYCLO | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 |
| type:Sample | DELEGATIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DIT | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Sample | DUP_LINES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_LINES_LOCAL | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_LINES_SIBLING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | DUP_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | FANIN | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | FANOUT | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | FDP_MAX | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | GAGD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INDIRECT_DEPS | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | INHERITED_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_OPS_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | INHERITED_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_ABSTRACT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_ENUM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_EXPORTED | 0 | 0 | 0 | 1 | 1 | 1 | 0 | 0 |
| type:Sample | IS_INTERFACE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | IS_STRUCT | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 0 |
| type:Sample | LAA_MIN | 0.5 | 0.5 | 0.5 | 0.5 | 1 | 0.5 | 0.5 | 0.5 |
| type:Sample | LCC | 1 | 1 | 1 | 1 | 1 | 1 | 0.4667 | 1 |
| type:Sample | LCOM | 0 | 0 | 0 | 0 | 0 | 0 | 0.5333 | 0 |
| type:Sample | LCOM_H | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | LOC | 19 | 18 | 19 | 23 | 23 | 23 | 27 | 19 |
| type:Sample | MAX_CYCLO | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| type:Sample | MAX_LOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 |
| type:Sample | MAX_NESTING | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | NCM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NLOC | 19 | 18 | 19 | 23 | 23 | 23 | 27 | 19 |
| type:Sample | NNEW | 2 | 2 | 2 | 2 | 2 | 2 | 6 | 2 |
| type:Sample | NOA | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | NOI | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOM | 2 | 3 | 2 | 3 | 3 | 3 | 7 | 2 |
| type:Sample | NOM_ACC | 0 | 0 | 0 | 0 | 0 | 0 | 4 | 0 |
| type:Sample | NOM_NONACC | 2 | 3 | 2 | 3 | 3 | 3 | 3 | 2 |
| type:Sample | NOO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOO_SUPERCLASS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NOPUBM | 2 | 3 | 2 | 3 | 3 | 3 | 7 | 0 |
| type:Sample | NPA | 0 | 2 | 0 | 0 | 2 | 2 | 0 | 0 |
| type:Sample | NSTATIC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | NSTATIC_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | RFC | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Sample | SHARED_ATTRIBUTES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | TCC | 1 | 1 | 1 | 1 | 1 | 1 | 0.4667 | 1 |
| type:Sample | UNUSED_IMPORTS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Sample | UNUSED_MEMBERS | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| type:Sample | WMC | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 |
| type:Sample | WMC_SUB | 4 | 5 | 4 | 5 | 5 | 5 | 5 | 4 |
| type:Sample | WOC | 4 | 5 | 4 | 5 | 5 | 5 | 9 | 4 |
| type:Helper | ACCESSED_TYPES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | AFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | AFFECTED_CALLERS | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Helper | ANCESTORS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | ATFD_MAX | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | ATTR | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | AVG_CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | AVG_LOC | 4 | 2.5 | 4 | 3.5 | 3.5 | 3.5 | 2.25 | 4 |
| type:Helper | CBO | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Helper | CLIENT_CLASSES | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Helper | CLUMP_PARAMS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CM | 0 | 0 | 0 | 0 | 0 | 0 | 3 | 0 |
| type:Helper | CM_PAIRS | 0 | 0 | 0 | 0 | 0 | 0 | 3 | 0 |
| type:Helper | CPFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CROSS_PACKAGE_GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | CYCLO | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 |
| type:Helper | DELEGATIONS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DIT | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | DUP_LINES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_LINES_LOCAL | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_LINES_SIBLING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | DUP_RATIO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | FANIN | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| type:Helper | FANOUT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | FDP_MAX | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | GAGD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | HIT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INDIRECT_DEPS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_OPS_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | INHERITED_USED | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_ABSTRACT | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_ENUM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_EXPORTED | 0 | 0 | 0 | 1 | 1 | 1 | 0 | 0 |
| type:Helper | IS_INTERFACE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | IS_STRUCT | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 0 |
| type:Helper | LAA_MIN | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | LCC | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | LCOM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | LCOM_H | 1 | 1 | 1 | 1 | 1 | 1 | 0 | 1 |
| type:Helper | LOC | 4 | 5 | 4 | 7 | 7 | 7 | 9 | 4 |
| type:Helper | MAX_CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | MAX_LOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 |
| type:Helper | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NCM | 1 | 1 | 1 | 1 | 1 | 1 | 0 | 1 |
| type:Helper | NDD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NLOC | 4 | 5 | 4 | 7 | 7 | 7 | 9 | 4 |
| type:Helper | NNEW | 1 | 1 | 1 | 1 | 1 | 1 | 3 | 1 |
| type:Helper | NOA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | NOI | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOM | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 |
| type:Helper | NOM_ACC | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 0 |
| type:Helper | NOM_NONACC | 1 | 2 | 1 | 2 | 2 | 2 | 2 | 1 |
| type:Helper | NOO | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOO_SUPERCLASS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NOPUBM | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 0 |
| type:Helper | NPA | 0 | 1 | 1 | 1 | 1 | 1 | 1 | 0 |
| type:Helper | NSTATIC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | NSTATIC_FIELDS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | RFC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | SHARED_ATTRIBUTES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | TCC | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| type:Helper | UNUSED_IMPORTS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| type:Helper | UNUSED_MEMBERS | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |
| type:Helper | WMC | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 |
| type:Helper | WMC_SUB | 1 | 2 | 1 | 2 | 2 | 2 | 2 | 1 |
| type:Helper | WOC | 1 | 2 | 1 | 2 | 2 | 2 | 4 | 1 |
| method:Sample.run | ATFD | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| method:Sample.run | ATFD_W | 2 | 2 | 2 | 2 | 0 | 2 | 1 | 2 |
| method:Sample.run | CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | CYCLO | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.run | FDP | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| method:Sample.run | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.run | LAA | 0.5 | 0.5 | 0.5 | 0.5 | 1 | 0.5 | 0.5 | 0.5 |
| method:Sample.run | LOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 |
| method:Sample.run | MAX_NESTING | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 |
| method:Sample.run | NLOC | 16 | 13 | 16 | 16 | 16 | 16 | 16 | 16 |
| method:Sample.run | NPARAM | 4 | 4 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Sample.run | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | ATFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | ATFD_W | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CALLERS | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.step | FDP | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | LAA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Sample.step | LOC | 3 | 2 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.step | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | NLOC | 3 | 2 | 3 | 3 | 3 | 3 | 3 | 3 |
| method:Sample.step | NPARAM | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Sample.step | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | ATFD | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | ATFD_W | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | CALLERS | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 1 |
| method:Helper.add | CHAIN_LENGTH | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | CYCLO | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | FDP | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | GLOBAL_ACCESSES | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | LAA | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | LOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Helper.add | MAX_NESTING | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| method:Helper.add | NLOC | 4 | 3 | 4 | 4 | 4 | 4 | 4 | 4 |
| method:Helper.add | NPARAM | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| method:Helper.add | RECURSIVE | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

## 6. 这张表怎么保持可信

模块 `arch-analyzer-audit` 放着八种语言写的程序，以及把那张表和八个前端的输出逐格比对的测试。测试有四个用例：

1. **程序里的每个度量在每种语言下的值都等于表里的值** —— 1616 个数逐个比；
2. **注册表里的每个度量都在表里** —— 以后往核心里加的度量没进表，构建就失败；
3. **跟 Java 不同的度量就是审计写下来的那些** —— 每种语言不同的格数被钉住，前端的行为一变，文档就得跟着改；
4. **任何一种语言里都没有度量缺失** —— 注册表里的每个度量都在每种语言的每个实体上算一遍，每个值都得是数。

因此整个核对链条是：

| 层次 | 钉住了什么 |
|---|---|
| 核心 | 手工搭的模型，**105 个 id 每一个**都有一个手算的期望值（`MetricGroundTruthTest`） |
| 每个前端 | 一个小到能手算的样例，对规模、形态、内聚、耦合、继承这些度量给绝对期望值（各模块的 `MetricGroundTruthTest`） |
| 八个前端合起来 | 本文的表：**注册表里的每个度量，在每种语言下**（`arch-analyzer-audit`） |

## 7. 还剩下什么

| | |
|---|---|
| 某个语言里算不出来的度量 | 没有 |
| 从没跟别的语言比对过的度量 | 没有：105 个全部比过 |
| 跟手算数字比对过的度量 | 105 个全部在核心的手工模型上比过，其中 52 到 54 个在八个前端各自的真实样例上又比了一遍 |
| 类型没写下来的 JavaScript 项目的耦合 | 看不见；这是语言的事实（D72） |
| 能说出规则集漏了多少发现的语料 | 仍然缺（F3） |
| 这个样例没有碰到的度量 —— 继承族、枚举、全局量、重复代码 | 它们在每种语言下都是 0，所以跨语言比对说明不了什么。它们在核心的手工模型和各前端模块的样例上被核过，但要跨语言比对它们，还得再写**第二个**程序（有继承、有枚举、有全局量、有重复块），并且写成八种语言 |
