> [../en/metric-audit.md](../en/metric-audit.md) | **中文**

# 度量审计 —— 每个度量、每种语言

> **问题**：核心里的 113 个度量 id，有没有哪一个在九个前端中的某一个里算不出来，或者没人核对？
>
> **方法**：把核心的注册表读出来，把九个前端各自拿同一个程序（用各自的语言写）跑一遍，把这个程序每个实体的每个度量在九种语言下的值都记下来。
> 结果是一张 217 格、1953 个数的表，而且它住在代码里：模块 `arch-analyzer-audit` 放着这个程序和那张表，
> 以及把它和九个前端的实际输出逐格比对的测试。

## 1. 审计了什么

| | |
|---|---|
| 注册表里的度量 | **117 个计算器，113 个不重复 id** |
| 度量的作用域 | METHOD 15 / PACKAGE 15 / SYSTEM 15 / TYPE 70 |
| 前端 | Java、C/C++、Python、TypeScript、JavaScript、ArkTS、Kotlin、Go、Rust |
| 程序 | 仓库里的跨语言样例，用九种语言各写一遍 |
| 参与比对的实体 | 系统、包、两个类型和它们三个方法（7 个实体） |
| 格数 | **217**（每个实体上适用的每一个度量） |
| 数字个数 | **1953**（217 格 x 9 种语言） |
| 第二个程序 | **形状**程序：三层继承、一个契约和实现它的类型、一个枚举、模块的计数器、一个递归、两个同体成员、一次跨包调用 —— 同样写成九种语言 |
| 第二个程序的实体 | 系统、核心包、十个类型和它们六个方法（17 个实体） |
| 第二个程序的格数 | **807** |
| 第二个程序的数字个数 | **7193**（807 格 x 9 种语言，其中 70 个是空的，因为 JavaScript 的程序里没有枚举） |
| 第三个程序 | **reach** 程序：在另一个调用的结果上再调用、总在一起走的一组参数类型、从另一个包的类型取数据的类型、读了另一个包全局变量的类型、写着同样行的两个类型、读了祖先字段的成员、静态成员、被三个类型读的属性、模块作用域上的函数 —— 同样写成九种语言 |
| 第三个程序的格数 | **14**（另两个程序从未触及的那十四个度量） |
| 第三个程序的数字个数 | **126**（14 格 x 9 种语言） |
| 第四个程序 | **facets** 程序：一个带访问器的类型、一个基类和覆盖它成员的类型、状态被另一个包读的类型、一起出行的那一对参数中的第二个类型、在有抽象类的语言里是抽象类的类型、在有类型别名的语言里是别名的类型、读同样那一对参数的三个读者，以及给它们填参数的调用者 —— 同样写成九种语言 |
| 第四个程序的格数 | **11**（另三个程序从未触及的那些度量） |
| 第四个程序的数字个数 | **99**（11 格 x 9 种语言） |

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
| 有没有哪个度量是某个前端算不出来的？ | **没有。** 113 个 id 在九种语言里、对每个适用作用域的实体都算得出来。 |
| 有没有哪个度量抛异常，或者返回值不是一个数？ | **没有。** 1953 个数里没有一个是 `NaN`、无穷或缺失。 |
| 九种语言一致吗？ | **217 格里有 156 格在九种语言下完全相同。** 其余 61 格有差别，每一处都是语言的事实。 |
| 有没有哪个度量从来没有跟别的语言比对过，因此会悄悄漂移？ | **没有。** 那张表住在 `arch-analyzer-audit` 模块的测试里；以后往核心里加一个度量而没进表，构建就会失败。 |
| 每个度量在每一种语言里是不是同一个意思？ | **不是，而且写下来了。** 能力审计给 1017 格各下一个判定——964 格完整、没有一格退化、53 格不适用、没有一格不可靠——判定由测试跟文档逐格比对（`metric-capability-audit.md`）。 |
| 会不会有一个度量算出的数不是它说的那个数？ | **一格也不会。** 第一次审计找到过三格：Python 的全局数据三个度量是照着成员正文的文本扫出来的，而这次扫描把自己类型的属性当成了同名全局变量的读（D86）。Python 的全局数据现在是从语法树读的，第二次审计没有再找到别的。 |

跟 Java 那一列不同的格数：

| 语言 | 跟 Java 不同的格数 | 原因 |
|---|---|---|
| Go | **6** | Go 里不导出的成员用小写字母开头，所以公开成员数是 0；Go 的类型是导出的结构体，而 Java 的类型不是导出的类 |
| C/C++ | **2** | C++ 在文件之上还有一层命名空间，所以系统里有两个包；结构体的状态是公开的，所以公开属性数是 1 |
| TypeScript | **34** | 构造函数是写出来的，因此是成员；类型是导出的；实例的属性是公开的 |
| ArkTS | **37** | 同 TypeScript，另外 ArkTS 的类型是结构体 |
| Python | **38** | 构造函数是写出来的，因此是成员；实例的属性是公开的；函数体没有大括号 |
| Kotlin | **47** | 编译器为每个属性写出访问器，访问器是成员 |
| JavaScript | **35** | 程序里没有填参数的调用，接收者的类型因此取自它上面被调用的那些成员；这个程序的耦合与别的语言一样 |
| Rust | **5** | 文件是包之上的模块，所以系统里有两个包；Rust 的类型是导出的结构体，而 Java 的类型不是导出的类 |

## 3. 审计查出的事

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

这次修复不改 Kotlin 的规则层：模块里那批样例仍然是同样的 102 条发现。修的是「被低估」，不是「多报」。

### 3.2 JavaScript 藏起了整族耦合度量 —— 已修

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
缺口清单把它记为 **D72**。

现在前端去问**调用点**：调用方递过来一个值，编译器知道那个值的类型，参数就取它：

```javascript
const helper = new Helper();
app.run(helper);          // run 的参数拿着一个 Helper
```

两个调用点递来两种类型的参数就没有类型——代码里没有说它拿着哪一个。前端不猜：猜会凭空造出代码里没有的耦合。

实测：审计的 facets 程序的 JavaScript 版一个类型也没写，它的耦合与同一程序的 Java 版相同——
外来数据的度量是 3、外来数据提供者的度量是 1，两边一样；参数成团的度量与共享属性的度量也一样。
facets 程序那张表的 JavaScript 那一列，与 Java 那一列一格都不差。回归测试是 `JavaScriptCallSiteInferenceTest`（4 例）。

### 3.3 四个前端解析不了对继承成员的调用 —— 已修

TypeScript 家族和 Kotlin 只在「写出这次调用的类型」和「文件所在的包」里找被调用的成员，别处就不找了。
于是基类声明的成员，在派生它的类调用它的时候找不到：

```typescript
class Middle extends Base {
    twice(): number {
        return this.value() * 2;   // `value` 声明在 Base 里
    }
}
```

在形状程序上实测：TypeScript、JavaScript、ArkTS 的模型里有两次调用没解析出来（`value` 和 `twice`），
Kotlin 的模型里有一次（`value`），每一次都被记成模型里的一个缺口。后果会波及整族耦合度量 ——
`FANOUT`、`CBO`、`RFC`、`CLIENT_CLASSES`、`AFFECTED_CALLERS` 都被低估，模型的完整度也掉了。

现在这几个前端在找被调用的成员时，会沿着基类链往上走，和它们本来就在为属性和访问器走链的做法一样。
八个模型现在对形状程序持有同样的五次调用，每一个模型的缺口数都是 0。

Kotlin 这边还有第二个原因，是编译器的事实：编译器交出来的是继承成员的 **fake override**（假重写），
带着它的是**派生**它的类，而不是**声明**它的类。于是 `Middle` 里的 `value()` 被记成了对 `Middle.value` 的调用，
而模型里没有这个成员。现在解析器也沿着基类链往上走，留下真正声明这个成员的那个类。

样例本身还要多写一个词：Kotlin 的类默认是封闭的，要被继承的类必须写成 `open`。审计的样例里写了，
编译器对它没有报任何错。

### 3.4 Python 把标准库的枚举记成了模型里的缺口 —— 已修

Python 没有枚举类型：枚举是派生自 `enum.Enum` 的类。前端到模型里找这个基类，没找到，
就把这个名字记成一条模型没能解析的引用。Java 前端不是这么做的：解器能说出名字、而模型里没有的类型，
属于某个库，它不在模型里并不是模型的缺口。

现在 Python 前端守的是同一条规矩：模块 import 进来的基类来自另一个模块，而项目之外的模块不在模型里。
TypeScript 家族也得了同一条规矩：编译器认识、而声明在项目之外的父类型，是某个库的类型，不是缺口。
审计的程序在 TypeScript 里没有库里的父类型，所以那个程序的数字在那里没变 —— 规矩写下来，
是因为下一个有库父类型的程序不会再把它记成缺口。

实测：形状程序的缺口数从 1（Python）和 2（TypeScript、JavaScript、ArkTS，即 3.3 里那两次调用）
降到 **九种语言全是 0**。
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
| 接收者的类型从填参数的调用点取 | JavaScript | 只要有调用填参数，耦合这一族就是同一个程序在写类型的语言里的耦合 |

第二个程序又添了这些事实：

| 事实 | 语言 | 影响哪些度量 |
|---|---|---|
| 枚举是语言的一种类型 | Java、TypeScript、ArkTS、Kotlin、C/C++ | `IS_ENUM` |
| 枚举是派生自标准库那个枚举的类 | Python | `IS_ENUM` 是 0，类里没有成员 |
| 枚举是整数的类型 | Go | `IS_ENUM` 是 0，三个颜色是常量 |
| 枚举是常量的对象，不是类型 | JavaScript | 程序里是九个类型而不是十个，颜色那一整列是空的 |
| 模块的状态是拥有它的那个类型的静态属性 | Java | 系统里没有全局量，计数器里有一个属性 |
| 模块的状态是模块里的变量 | Python、C/C++、TypeScript、JavaScript、ArkTS、Kotlin | 系统里有一个全局量 |
| 模块里的常量也是全局量 | Go | 系统里有四个全局量而不是一个 |
| 契约是接口 | Java、TypeScript、ArkTS、Kotlin、Go | `IS_INTERFACE` |
| 契约是抽象类 | C/C++ | `IS_INTERFACE` 是 0，`IS_ABSTRACT` 是 1 |
| 契约是普通的类 | Python、JavaScript | `IS_INTERFACE` 是 0，`IS_ABSTRACT` 是 0 |
| 兑现契约的那个类型兑现了它 | Java、C/C++、TypeScript、ArkTS、Kotlin、Go、Rust | `NIF` 是 1 |
| 层级的基类是抽象类 | Java、TypeScript、ArkTS、Kotlin | `IS_ABSTRACT` 是 1，中间那个兑现了基类的契约：它的 `NIF` 是 1 |
| 析构函数是写出来的，因此是成员 | C/C++ | 比别的语言多两个成员 |
| 要被继承的类要写成 `open` | Kotlin | 这是样例的事实，不是度量的事实 |
| 类型是结构体 | Rust | `IS_STRUCT` |
| 根本没有类继承 | Rust | `DIT` 是 1，`ANCESTORS`、`NDD` 与 `HIT` 是 0 |
| 契约是 trait，而 trait 是承诺 | Rust | `IS_INTERFACE`，而类的树仍然是空的 |
| 模块的状态是模块的 `static` | Rust | 系统里有一个全局量，写它的成员画出一条全局量访问 |
| 枚举的变体不是属性 | Rust | 枚举不持有属性 |
| 访问器看函数体决定 | Rust | Java 没有的 `NOM_ACC` 在 Rust 上是 1 |
| trait 实现里的成员不写 `pub` 就是私有的 | Rust | `NOPUBM` |
| 计数器的函数体在 `unsafe` 块里写全局量 | Rust | `LOC`、`NLOC` |

第四个程序又添了这些事实：

| 事实 | 语言 | 影响哪些度量 |
|---|---|---|
| 程序里没有没人用的 import | C/C++、Go | `UNUSED_IMPORTS` 是 0 |
| 类型根本没有类继承 | Go、Rust | `NOO_SUPERCLASS` 不适用 |
| 类是抽象的 | Python | `IS_ABSTRACT` 是 1 |
| 类型是别名而不是类 | TypeScript、ArkTS | `IS_STRUCT` 是 1 |
| 类型是结构体 | Go、Rust | `IS_STRUCT` 是 1 |
| 两个类型兑现同一个承诺、写着同样的行 | Rust | `DUP_LINES_SIBLING` 是 6 |

## 5. 表格

每一行是程序里七个实体之一的度量。Java 那一列是手算出来的真值，其余各列是其他语言的行为，
和 Java 那一列的每一处差别都对应上表的一条语言事实。

第二个程序有它自己的一张表，而且更大：**807 格、7193 个数**，覆盖十七个实体。它在同一个模块里，
在 `ShapesMetricAuditTest` 里，读法一样。第二个程序跟 Java 那一列不同的格数：

| 语言 | 跟 Java 不同的格数 | 原因 |
|---|---|---|
| TypeScript | **20** | 枚举是导出的，计数器是模块里的变量 |
| ArkTS | **20** | 同 TypeScript |
| Go | **70** | Go 没有类继承，所以层级这一族的度量读出零，可继承的成员也没有；枚举是整数的类型；常量是全局量；类型是导出的结构体，而 Java 的类型不是导出的类 |
| C/C++ | **72** | 命名空间在文件之上，析构函数是成员，枚举是语言的一种类型；析构函数也是子类的可继承成员 |
| JavaScript | **68** | 枚举根本不是类型，参数没有类型，成员是导出的；那里的契约是一个类，所以兑现它的类继承了它的成员；而包图跟着 import 走，所以系统的包依赖数与核心包的内向耦合与 Java 相同 |
| Python | **84** | 构造函数是写出来的，枚举是标准库的类，契约是类，实例的属性是公开的，模块的全局变量被读到了；契约是类，所以兑现它的类继承了它的成员 |
| Kotlin | **96** | 编译器为每个属性写出访问器、为每个类型写出构造器，访问器是成员；它们也是子类的可继承成员 |
| Rust | **74** | Rust 没有类继承，类型是导出的结构体，模块的状态是 `static`，访问器看函数体决定，trait 实现里的成员是私有的；可继承的成员读出零 |

第三个程序 —— reach 程序 —— 有它自己的一张表：**14 格、126 个数**，覆盖另两个程序从未触及的那十四个度量。
它在 `ReachMetricAuditTest` 里，每一格在九种语言下都相同。

第四个程序 —— facets 程序 —— 也有一张自己的表：**11 格、99 个数**，覆盖另三个程序从未触及的那些方面。
它在 `FacetsMetricAuditTest` 里，这个程序跟 Java 那一列不同的格数是：

| 语言 | 跟 Java 不同的格数 | 原因 |
|---|---|---|
| Go | **3** | Go 里没有没人用的 import，Go 没有类继承，Go 的类型是结构体 |
| Rust | **3** | Rust 没有类继承，Rust 的类型是结构体，兑现同一个承诺的两个类型写着同样的行 |
| Python | **1** | 类在 Python 里是抽象的 |
| C/C++ | **1** | C 与 C++ 没有 import |
| TypeScript | **1** | 类型是别名而不是类 |
| ArkTS | **1** | 类型是别名而不是类 |
| Java、JavaScript、Kotlin | **0** | - |

第一个程序的表格，逐格如下：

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

## 6. 这张表怎么保持可信

模块 `arch-analyzer-audit` 放着九种语言写的程序，以及把那张表和九个前端的输出逐格比对的测试。测试有四个用例，第二个程序在 `ShapesMetricAuditTest` 里有同样的四个，第三个程序——reach 程序，放着另两个程序从未触及的那十四个度量——在 `ReachMetricAuditTest` 里有它自己的四个，
第四个程序——facets 程序，放着另三个程序从未触及的那些方面——在 `FacetsMetricAuditTest` 里有它自己的四个：

1. **程序里的每个度量在每种语言下的值都等于表里的值** —— 1953 个数逐个比；
2. **注册表里的每个度量都在表里** —— 以后往核心里加的度量没进表，构建就失败；
3. **跟 Java 不同的度量就是审计写下来的那些** —— 每种语言不同的格数被钉住，前端的行为一变，文档就得跟着改；
4. **任何一种语言里都没有度量缺失** —— 注册表里的每个度量都在每种语言的每个实体上算一遍，每个值都得是数。

因此整个核对链条是：

| 层次 | 钉住了什么 |
|---|---|
| 核心 | 手工搭的模型，**113 个 id 每一个**都有一个手算的期望值（`MetricGroundTruthTest`） |
| 每个前端 | 一个小到能手算的样例，对规模、形态、内聚、耦合、继承这些度量给绝对期望值（各模块的 `MetricGroundTruthTest`） |
| 九个前端合起来 | 本文的三张表：**注册表里的每个度量，在每种语言下**，三个程序（`arch-analyzer-audit`） |
| 第二个程序 | 形状程序在 Java 里的手算真值（`ShapesGroundTruthTest`）：十个类型、十个成员、四十二行、五次调用、一个判定、三层继承、一个契约、一个枚举、七行的复制、一次跨包调用 |
| 第三个程序 | reach 程序的真值：在另一个调用的结果上再调用、总在一起走的一组参数类型、从另一个包的类型取数据的类型、读了另一个包全局变量的类型、写着同样行的两个类型、有同一个父类型且写着同样行的两个类型、读了祖先字段的成员、静态成员、被三个类型读的属性、模块作用域上的函数（`ReachMetricAuditTest`） |
| 脚本型前端的包图 | 一个包的 import 是模型的事实（契约 v5），而 shapes 程序的真值说：系统的包依赖数与核心包的内向耦合，在 JavaScript 里与另外八种语言相同 —— 这个程序与 Java 不同的格数从 70 降到 **68**（D211） |


## 7. 还剩下什么

| | |
|---|---|
| 某个语言里算不出来的度量 | 没有 |
| 从没跟别的语言比对过的度量 | 没有：113 个全部比过 |
| 跟手算数字比对过的度量 | 113 个全部在核心的手工模型上比过，其中 52 到 54 个在八个前端各自的真实样例上又比了一遍 |
| 类型没写下来的 JavaScript 项目的耦合 | **已补上。** 参数的类型从填它的调用点取，facets 程序的 JavaScript 耦合与同一程序的 Java 耦合相同（D72） |
| 能说出规则集漏了多少发现的语料 | 仍然缺（F3） |
| 这个样例没有碰到的度量 —— 继承族、枚举、全局量、重复代码 | **已补上。** 审计的第二个程序 —— 形状 —— 有三层继承、一个契约、一个枚举、模块的计数器、一个递归和七行的复制，写成八种语言：**807 格、7193 个数**跨语言比对，Java 程序里的真值在 `ShapesGroundTruthTest` 里手算。第三个程序放着另两个程序从未触及的那十四个度量，第四个程序放着另三个程序从未触及的那些方面 |
| Rust 前端 | **已补上。** 路线量过了（Rust 的 ANTLR 文法读得懂 28 个真实 crate 里 92.7 % 的文件，六处补丁写在文档里），Rust 逼出来的两个决定写进了度量口径（§24），前端存在，Rust 是第二个程序那张表的第九列 |
| 九种语言里度量的能力 | **已补上。** 第三次审计问每一个度量在九种语言里能表示什么意思，给 1017 格各下一个判定：964 格完整、没有一格退化、53 格不适用、没有一格不可靠。矩阵住在模块的测试里并与文档逐格比对，两者不会走岔。它找到的欠缺是 **D81 到 D86**，第二遍又找到 **D87 到 D89**，第三遍找到 **D90 到 D92**，十二个都已修完（`metric-capability-audit.md`） |
