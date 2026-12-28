> [../en/metric-definitions.md](../en/metric-definitions.md) | **中文**

# 度量口径

> 每个度量在这里写清三件事：**它到底数的是什么**、**它出自哪一篇文献**、**本实现与文献有哪些可查的差别**。
> 目的只有一个：任何一个结论都能被审查、被质疑、在别的实现上被复现。

统计口径：core 的度量注册表里有 **117 个度量计算器、113 个不重复的度量 id**
（方法作用域 15 / 包作用域 15 / 系统作用域 15 / 类型作用域 70；
其中 `cyclo`、`loc`、`nloc`、`max_nesting` 这 4 个 id 同时属于方法与类型两个作用域）。
所有阈值都写在 `resources/rules/*.yml` 里，代码里不写死数字。

---

## 0. 总则

### 0.1 模型里的五类边

前端在解析源码时记录五类关系，度量层**只读模型里的边**，不再从成员集合里另算一遍：

| 边 | 含义 | 形态 |
|---|---|---|
| `CALL` | 一个成员调用了另一个成员 | 成员 → 成员 |
| `REFER` | 一个实体在签名或体里点名了一个类型 | 成员 / 类型 → 类型 |
| `INHERIT` | 一个类型继承另一个类型 | 类型 → 类型 |
| `ACCESS` | 一个成员读了或写了别的类型的属性 | 成员 → 属性 |
| `GLOBAL_ACCESS` | 一个成员读了或写了**全局变量**（不属于任何类型的变量） | 成员 → 全局变量 |

> **审计记录**：旧实现的 CBO、FANIN、FANOUT、包级 CE/CA/IF/D 与循环依赖检测**都不读这些边**。
> 边虽然进了模型，指标层却只看成员的集合，于是「签名里写着一个别包的类型」这件事对耦合度量完全不可见。
> 现在统一由 `MetricContext` 建索引、五条链路共用，一次改动同时修好五处失真。

> **继承边与层次边不是一回事**：模型里的 `INHERIT` 边记的是**源码说的话** ——
> Java 的 `implements`、TypeScript 与 ArkTS 的 `implements`、Go 的隐式满足接口，
> 都记成继承边。**度量层只把「层次边」当继承**：两端的类型**同族**时才算 ——
> 两个类之间，或两个契约之间。类与接口之间的边是**守约**不是继承：
> 类必须提供接口的操作，但它不从接口继承任何东西（接口没有状态可继承），
> 类也不是接口的祖先。因此**类的树与契约的树是两棵独立的树**，
> 继承族度量量的永远是类型所属的那一棵。这条判据在 core 里统一实现
> （`MetricContext.isHierarchyEdge`），八种语言都成立。

### 0.2 什么算「属性」「访问」

* **属性（attribute）**＝模型里的 `StructuralNode`：Java 的字段、枚举常量（枚举常量是隐式静态字段）、C/C++ 的成员变量、Python 的类属性与 `self.x` 实例属性。
* **JavaScript 的类在构造器里赋给自己的状态，算类的属性** —— JavaScript 的类可以用字段声明自己的状态，也可以用构造器里对 `this` 的赋值来声明，后者在很多代码里才是常见写法。前端读各成员函数体里的赋值，把它们放进类里的状态记成类的属性，并向编译器问那些放进去的值的类型：状态的类型就是那个值的类型。两次赋值一致就保住类型，不一致就没有类型——源码没说它装的是哪一个。**只有赋值才把值放进状态**：比较与逻辑运算只是读它，`this.ready && other` 不会造出一个叫 `ready` 的状态；在原地改状态说明状态在那里，却没说它装什么。缺口清单记为 D95。
* **访问（access）** 记录为 `providerType#attribute`：
  * 直接读别人的字段 → 记为**外部数据访问**（foreign）；
  * 通过 getter 读别人的状态 → 同样记为外部数据访问，但另存一份「经访问器」的集合；
  * 读本类（含祖先）的状态 → 记为**自身数据访问**（own）。
* **编译器为属性写出的访问器会读那个属性** —— Kotlin 里编译器为每个属性写出 getter 与 setter，两者都触及本类型的数据，和写出来的 getter 一样。没有这条，Kotlin 类型的内聚就是按比别的语言更少的关系算出来的：跨语言样例的紧内聚在 Kotlin 下是 1/15，在其余七种语言下是 1/1。缺口清单记为 D71。
* 这个归一化是跨语言可比的关键：Java 里 `order.getTotal()` 与 C++ 里 `order.total`、Python 里 `order.total` 都是「读别人的一个属性」，ATFD/LAA 因而可以跨语言比较。

### 0.3 圈复杂度

各前端用各自语言的语法数判定点：`if`、`while`、`for`、`case`、`catch`、`&&`、`||`、三元表达式。
**`try` 块本身不是判定点**：与它并列的 `catch` 子句才是这个块的替代路径，数的是 `catch` 而不是 `try`。
**`switch` 语句本身也不是判定点**：它的各个分支才是判定点，语句本身只开一层嵌套。
八种前端在这一点上是一致的，而且每一种都自带一个测试说明这一点：
`JavaDecisionTest`、`CxxDecisionTest`、`TypeScriptDecisionTest`、`JavaScriptDecisionTest`、
`ArkTSDecisionTest`、`PythonDecisionTest`、`KotlinDecisionTest`、`GoDecisionTest`，
合计 **27 例**，写的是八种语言里同一份代码。
这份一致不是一直都在：TypeScript 家族把 `try` 块与 `switch` 语句本身也算成了判定点，
Kotlin 把 `try` 块算成了判定点，于是同一份代码在八种语言里有三种算出不同的复杂度。
这件事写在欠缺清单的 D70 条。
Python 的 `elif` 只记一次判定、不加深嵌套；**`with` 自己开一个块、加深一层嵌套**（它的体跑在上下文管理器的守护之下）；`and/or` 链按 `len(values)-1` 记短路操作数。
有三个构造单独计数：Kotlin 的安全调用运算符是对接收者的一次分支，
Elvis 运算符是这门语言的条件表达式，TypeScript 的空值合并运算符算一次短路。
ArkTS 的一个 `try` 旁边只允许一个 `catch` 子句，所以它的 catch 样例只有一个 catch，复杂度是 3。

### 0.4 自由函数与全局变量

C/C++ 与 Python 的大量代码不在任何类型里。自由函数与全局变量因此进模型（挂在包上），
`SYS_METHODS`/`SYS_FREE_FUNCTIONS`/`SYS_GLOBALS` 会计入它们，
包级 LOC/复杂度也计入它们 —— 否则 C/C++ 工程的规模会被报成实际规模的一个零头。

### 0.5 模型完整度

`modelCompleteness.resolutionRatio` ＝ **能解析到模型内实体的引用 / 被查找的引用总数**。
指向 JDK、第三方库、Python 标准库的引用**既不算已解析也不算未解析**：它们本来就不该在模型里，不算缺口。
只有「引用了工程内的类型、而模型里没有它」才计为未解析。

分母的成分**八个前端已经一致**：类型引用、属性访问、方法调用、继承，四类都数，每一类单独报解析率。
**全局数据访问是第五类**：有全局变量的六个前端都数它，Java 没有全局变量，因此它声明的是四类（见 §0.8）。
样例工程的完整度是量出来的，不是猜出来的：**八个语言的样例现在都是 100%**。
Kotlin 样例此前有 5 次没解析出来，是编译器隐式生成的默认构造器没有建模；它现在进模型了（见 §11.14）。

**缺口（未解析）的判定同样按前端而异**：只有「引用了工程内的类型、而模型里没有它」才算缺口。
TypeScript / Kotlin 用「本文件期望存在的类型集合」判定，Go 用包限定符判定，Java 用符号求解结果判定，
C/C++ 用「**类型声明在哪个文件**」判定；Python 无法区分「第三方包里的类型」与「工程内缺失的类型」，
因此**推不出类型的 owner 一律不算缺口**（见 §11.16）。

C/C++ 这一条的口径是：**声明在工程目录之外的文件里的类型**（如 `std::exception`）属于工程外的库，
既不计已解析也不计未解析；**工程自己声明、模型里却没有**的类型查不到才是真缺口。
标准库的类型本身也不进模型 —— 它们声明在标准库的头文件里，
因此「派生自 `std::exception`」不产生继承边，也不产生缺口（见 §11.21）。

### 0.6 模型新记的五类事实

模型契约的版本是 `archanalyzer.model.v5`；v1、v2、v3 与 v4 的文件仍然可读：缺失的可见性按已声明的事实推导，
v2 的文件里没有全局数据访问的边（模型因此只是不知道这些访问），v3 的文件里没有「是否对外导出」的事实
（模型因此认为那些类型都没有导出）。
相对 v1，模型多记五类事实：

| 事实 | 记在哪 | 谁来填 | 用来算什么 |
|---|---|---|---|
| **可见性** | 成员与属性的 `visibility`（PUBLIC / PROTECTED / PACKAGE / PRIVATE） | 前端 | `NPA` 一个度量；封装性判据的前置条件 |
| **返回类型** | 成员的 `returnTypeFqn` | 前端 | 成员与其返回类型之间的耦合；审计时能直接看见「这个方法返回什么」 |
| **未使用的 import** | 类型的 `unusedImports`（简单名的列表） | 前端 | `UNUSED_IMPORTS` 度量；`UNNECESSARY_COUPLING` 判据（见 §0.7） |
| **全局数据访问** | 模型里 `GLOBAL_ACCESS` 边（谁读了哪个全局变量） | 前端 | `GAGD` 度量族；`GLOBAL_DATA_ACCESS` 判据（见 §0.8） |
| **是否导出** | 类型的 `exported` | 前端（TypeScript / JavaScript / ArkTS 读 `export` 修饰符，也读文件末尾的 `export { Name }` 与 `export default Name`） | `IS_EXPORTED` 度量；`UNDERUTILIZED_INTERFACE` 判据在 JavaScript 里的形态（见 §11 第 17 条） |

可见性由**前端**判定，因为只有前端知道这门语言的访问规则：

| 语言 | 判定方式 |
|---|---|
| Java | `public` / `protected` / 包私有 / `private` 四档 |
| Go | 首字母大写即导出（公开），否则私有 |
| Kotlin | `public` / `internal` / `protected` / `private`；`internal` 记为包级 |
| Python | PEP 8 的命名约定：`__` 前缀为私有、`_` 前缀为内部、其余为公开；`__init__` 这类双下划线特殊名仍算公开 |
| C / C++ | libclang 给出的访问说明符（public / protected / private）；C 没有访问级别，一律记为包级 |
| TypeScript / ArkTS | 类型检查器给出的修饰符；**没有修饰符时按语言默认记为公开** |
| JavaScript | 没有访问级别：**类里的成员谁都能读到，记为公开**（`#` 开头的私有字段仍是私有）；**文件作用域的声明绑在那个文件里，记为包级** |

返回类型同样由前端填写：只有前端看得见源码里的类型写法。
它填进去之后，成员与返回类型之间会有一条 REFER 边，耦合度量的分母因此更贴近源码里真实写下的依赖。

**参数的类型**也是前端填的，写在一张**按签名顺序**的表里（成员的 `parameterTypes`）。
这张表的**长度就是参数的个数**（`NPARAM` 读它），所以**类型写不出来的那一项是空**：
参数的名字不是类型，空字符串也不是类型。**工程内的类型按限定名记**（与其余七种前端一样），
写不出来的类型按源码的写法记 —— 这样全工程的参数类型是同一套写法，成组的参数才比得起来。
**成组的参数**（`CLUMP_PARAMS` 度量与 `DATA_CLUMPS` 判据）
只认**写着类型**的参数 —— 类型未知的参数不进组，否则「三个类都有 (order, customer) 这两个没写类型的参数」
会被报成数据泥团，而源码里根本没说这些参数是什么类型。

### 0.7 未使用的 import：Unnecessary Coupling 的事实

inFusion 帮助文档 v1.8.0 的 **Unnecessary Coupling** 说的是「文件 import 了它没有用到的类」。
一个 import 声明的是一条**并不存在的依赖**：它遮住了类型是从哪里来的，类型一挪位置它就断了。

**模型里记的是前端才知道的事实**：类型的 `unusedImports` 存的是**简单名**（`Map`、`os`、`debounce`），不是限定路径。
只有前端读得懂 import 语句，也只有它说得清文件里到底提到了哪些名字。

**「没有用到」怎么判定**：

1. import 绑定的是一个**名字**；这个名字在**文件正文**（剔除 import 语句之后）里一次也没有按**词边界**出现，就算没有用到。
2. 正文读的是**文件原文**，不是语法树：名字只出现在注释里也算**用到了**。宁可漏报，不误报。
3. **通配 import**（`import a.*`、`from m import *`、`import * as ns`）绑定的名字枚举不出来，**不判定**。
4. **静态 import**（`import a.b.C.member`）绑定的是成员，用没用得在这里判不了，**不判定**。
5. import 归属于**拥有这个文件的那个类型**：与文件名同名的类型优先，否则取文件里的第一个类型；
   文件里没有类型（Python 只有函数的模块、TypeScript 的纯脚本文件）就无处安放，**不报**。

**各语言的情况**：

| 语言 | import 的写法 | 绑定的名字 | 判定 |
|---|---|---|---|
| Java | `import java.util.List;` | `List` | 静态 import 不判定 |
| Kotlin | `import a.b.C` / `import a.b.C as D` | `C` / `D` | 通配与静态 import 不判定 |
| Python | `import a.b` / `import a.b as c` / `from m import x` | `a` / `c` / `x` | 只判**顶层** import；`from __future__ import ...` 不判定；文件里没有类就不报 |
| TypeScript / JavaScript | `import X from 'm'` / `import { a as b } from 'm'` | `X` / `b` | `import * as ns` 不判定；`import type` 照常判定 |
| ArkTS | 同 TypeScript | | 同 TypeScript |
| Go | 没有 import 概念 | — | **不适用**：Go 的未使用 import 是编译错误 |
| C / C++ | 用 `#include`，不是 import | — | **不适用** |

**判据**：`UNNECESSARY_COUPLING`（TYPE 作用域，`unused_imports >= 1`）—— **结构判定，没有阈值**：有一个没被用到的 import 就是一条。
严重度 LOW，权重 0.3，设计属性 COUPLING。

### 0.8 全局数据访问：GAGD 族的事实

**全局变量**＝**不属于任何类型**的变量：它站在包的文件作用域上（C/C++ 与 Python 的全局变量、
Go 的包级 `var`、TypeScript 与 Kotlin 的文件级变量）。模型里它挂在**包**上，
FQN 是「包 FQN + `.` + 变量名」，`owner()` 为 null。

**模型记的是「谁读了哪个全局变量」**：一条 `GLOBAL_ACCESS` 边，从成员指向全局变量。

**为什么单开一类边**：数据访问的键是「提供者类型 # 属性」，而全局变量的提供者是**包**；
若把它算进 `ACCESS`，FDP 会把一个包当成一个类型来数，耦合度量就被污染了。
因此全局访问自成一族，耦合度量一条也不读它。

**访问怎么判定**：

1. 成员体内出现全局变量的**名字**（按**词边界**）就算一次访问；读的是**文件原文**，注释里提到也算访问（宁可多报，不漏报）。
2. 成员里的**局部变量或参数**与全局变量同名时，局部变量遮住了它，**不算**访问。
3. 工程里有**两个同名**的全局变量时，源码分不清读的是哪一个，**两个都不算**。
4. 成员体 = 成员所在文件里，从成员起始行到结束行的那几行。

**各语言的情况**：

| 语言 | 全局变量的写法 | 判定 |
|---|---|---|
| Python | 模块级赋值 | 按名字匹配；同名局部变量或参数会遮住它 |
| Kotlin | 文件级 `val` / `var` | 同上 |
| TypeScript / JavaScript | 模块级 `const` / `let` / `var` | **用编译器的符号解析判定**（更精确）：同名局部不遮蔽、注释与字符串不算、同名全局不混淆 |
| ArkTS | 同 TypeScript | 按名字匹配，但用编译器的扫描器取标识符，注释与字符串不算 |
| Go | 包级 `var` / `const` | 按名字匹配；成员里声明的同名名字（参数、局部、range 变量）会遮住它 |
| C / C++ | 文件作用域的变量 | 按名字匹配；局部变量与参数会遮住它 |
| Java | **没有全局变量** | **不适用**：文件作用域的字段不是合法的 Java；类的静态字段是那个类的属性，模型里本来就有 |

> **两种口径的差别要说清楚**：TypeScript 与 JavaScript 用编译器的符号解析判定，其余五种语言按**名字**匹配。
> 在「同名局部变量遮住了全局变量」或「两个包各有同名全局变量」的工程上，两种口径的数字不会完全一致 ——
> 符号解析更准，按名字匹配更保守。文档里的数字都注明了是哪一种。

**判据**：`GLOBAL_DATA_ACCESS`（TYPE 作用域，`cross_package_global_accesses >= 1`）——
**结构判定，没有阈值**：一个类型读了**别的包**的全局变量就是一条。
严重度 MEDIUM，权重 0.4，设计属性 COUPLING。Java 的规则集里没有这条规则（它没有全局变量）。

---



## 1. SIZE 族（类型作用域）

| id | 口径 | 出处 | 偏差 |
|---|---|---|---|
| `NOM` | 类型声明的成员数 | Lanza & Marinescu 2006 | 含构造器；Python 的模块函数不在类型上 |
| `NOA` | 类型声明的属性数 | Lanza & Marinescu 2006 | 枚举常量计入属性 |
| `NOPUBM` | public 方法数 | inFusion 帮助文档 v1.8.0（缺陷预测文献中亦作 NPM） | Python 无访问修饰符，可见性按 PEP 8 的命名约定判定：以 `_` 开头的成员不算公开（见 §0.6） |
| `NOM_ACC` | 访问器成员数 | Lanza & Marinescu 2006 | 访问器识别由前端负责：Java 认 get/set/is/has 与同名无参方法；Python 认 `@property`；C/C++ 认只读写本类一个字段、此外什么都不做的成员：get/set/is/has 命名的，或以它交出的字段命名的（尾下划线写法） |
| `NOM_NONACC` | 非访问器成员数 | Lanza & Marinescu 2006 | 同上 |
| `NPA` | 公开属性数 | 缺陷预测文献的 NPA（Lanza & Marinescu 2006 的目录中作 NOPA） | 可见性由前端判定，口径见 §0.6 |
| `WMC` | 各成员圈复杂度之和 | Chidamber & Kemerer 1994 | 含静态方法与构造器 |
| `WMC_SUB` | 去掉访问器后的复杂度之和 | Lanza & Marinescu 2006（God Class 判据的 WMC_sub） | 同上 |
| `WOC` | 与 `WMC` 同值的第二个名字 | Lanza & Marinescu 2006（God Class 用 WOC = WMC + DIT） | **本实现只给了 WMC 一半**：未加 DIT 项 |
| `CYCLO` | 类型级圈复杂度之和 | McCabe 1976 | 与 `WMC` 同值，两个名字都给出 |



## 2. COHESION 族（类型作用域）

| id | 口径 | 出处 | 偏差 |
|---|---|---|---|
| `TCC` | 共享实例变量的成员对 / 全部成员对 | Lanza & Marinescu 2006 | 分母是参与分析的实例方法数（去静态、去构造器）。Kotlin 里编译器为属性写出的访问器会读到它服务的那个属性，因此它和别的成员一样参与配对 |
| `LCC` | 在 TCC 的关系上再加「互相调用」与「互读对方类型的属性」 | Lanza & Marinescu 2006 | 旧实现只算前两种，LCC 系统性偏低；本实现补齐第三种 uses 关系 |
| `CM_PAIRS` | 直接相关的成员对数 | Lanza & Marinescu 2006（CM 家族） | — |
| `CM` | 与至少一个其他成员相关的成员数 | Lanza & Marinescu 2006（CM） | — |
| `NCM` | 与谁都不相关的成员数 | Lanza & Marinescu 2006（NCM） | — |
| `LCOM` | 1 − LCC | 本工具自定义（明确标注） | **不是** Hitz-Montazeri 的 LCOM，也**不是** Briand 的 LCOM\*；为免误导另给 `LCOM_H` |
| `LCOM_H` | NCM / 参与分析的成员数 | Hitz & Montazeri 1996 | 与 `NCM` 同源，只是归一化 |

> **口径修正记录**：旧实现把「相关对数」叫 CM、把「有内聚的成员数」叫 NCM，与 Lanza 的命名**正好相反**，本轮已互换。



## 3. COUPLING 族

| id | 作用域 | 口径 | 出处 | 偏差 |
|---|---|---|---|---|
| `ATFD` | 方法 | 访问到的外部属性数 | Lanza & Marinescu 2006 | 直接读字段与经 getter 读同权 |
| `ATFD_W` | 方法 | 加权 ATFD：直接读字段记 2，经访问器记 1 | 本工具自定义（加权形式）；度量本身见 Hitz & Montazeri 1998 / Lanza & Marinescu 2006 | **权重是本工具的约定**：直访 2 / 访问器 1。**本轮核实**：此前引用的 Berg & Zazworka 2012（HITZ/METRIC）在 Crossref 与 Springer Link 两个文献索引里都查不到（对照检索有效），作者首字母也与可查记录不符，因此该引用撤下；无任何规则使用此度量 |
| `FDP` | 方法 | 提供外部属性的类型数 | Lanza & Marinescu 2006 | — |
| `LAA` | 方法 | 自身属性数 / 访问到的全部属性数 | Lanza & Marinescu 2006 | 「自身」含祖先的属性 |
| `ATFD_MAX` / `FDP_MAX` / `LAA_MIN` | 类型 | 方法级指标的聚合 | Lanza & Marinescu 2006 | `LAA_MIN` 只在至少碰过一个属性的方法里取最小值 |
| `CBO` | 类型 | 双向耦合：调用的类型 ∪ 签名点名的类型 ∪ 继承的类型 ∪ 读了其数据的类型 ∪ 调用了本类型方法的类型 | Chidamber & Kemerer 1994 | **不计入「在别人签名里被点名」**：否则一个到处被用的枚举会得到 100+ 的耦合度，那是使用不是耦合；「有多少人在用我」由 `FANIN` 承担 |
| `FANOUT` | 类型 | 本类型依赖的类型数 | Chidamber & Kemerer 1994 | 与 CBO 的出边口径一致（含 REFER） |
| `FANIN` | 类型 | 依赖本类型的类型数 | Chidamber & Kemerer 1994 | 计入 REFER 与 INHERIT：否则只出现在别人签名里的接口会被误判成没人用 |
| `AFD` | 类型 | ΣATFD / 参与分析的成员数 | Lanza & Marinescu 2006（God Class 判据） | 分母改为实例方法数，不再是全部成员 |
| `CALLERS` | 方法 | 调用本方法的**不同方法**数 | 本工具自定义 | 语义是「高扇入瓶颈」，**不是**霰弹式修改；后者见类型级 `SHARED_ATTRIBUTES`；自由函数也是行为实体，调用成员的自由函数就是它的调用者之一 |
| `UNUSED_IMPORTS` | 类型 | 文件里没有被用到的 import 数 | inFusion 帮助文档 v1.8.0（Unnecessary Coupling 所依据的事实） | 只有前端能判定，口径见 §0.7；Go 与 C/C++ 不适用 |
| `GAGD` | 类型 | 成员读到的**不同全局变量**数 | inFusion 帮助文档 v1.8.0 GAGD（Global Access of Global Data） | 只有前端能判定，口径见 §0.8；Java 不适用（没有全局变量） |
| `GLOBAL_ACCESSES` | 方法 | 成员读到的不同全局变量数 | 本工具自定义 | 口径见 §0.8；Java 不适用 |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | 类型 | 成员读到的**别的包**的全局变量数 | 本工具自定义 | `GLOBAL_DATA_ACCESS` 判据所依据的事实；口径见 §0.8 |
| `EXTERNAL_CALLS` | 方法 | 方法调用的**外部方法**数：被调用者由工程内的某个类型声明，且不是方法自身所属类型的成员 | 本工具自定义；inFusion 帮助文档 v1.8.0 的 Intensive Coupling 所依据的度量 | 自由函数不算外部方法；前端没能解析出来的调用一律不计入 |
| `EXTERNAL_TYPES` | 方法 | 外部调用所集中的类型数 | 本工具自定义；inFusion 帮助文档 v1.8.0 该判据的后半句 | 标准库的类型不是工程的类型，它们的调用同样不计入 |

> 全局数据访问（GAGD 族）也归在耦合族里：它说的是一个类型与系统全局状态之间的依赖。



## 4. INHERITANCE 族

| id | 作用域 | 口径 | 出处 | 偏差 |
|---|---|---|---|---|
| `DIT` | 类型 | 到继承树根的**最长路径深度**（根为 1） | Chidamber & Kemerer 1994（深度口径） | 旧实现取的是祖先总数；祖先总数另存 `ANCESTORS` |
| `ANCESTORS` | 类型 | 全部祖先数（传递） | 本工具自定义 | — |
| `NDD` | 类型 | 直接子类数 | Chidamber & Kemerer 1994 | 不取传递闭包 |
| `HIT` | 类型 | 子树高度 | Chidamber & Kemerer 1994 | — |
| `AVG_NDD` | 包 | 包内各类型直接子类数的均值 | inFusion 指标金字塔 | 旧实现是传递后代比值；传递比值另存 `DESCENDANT_RATIO` |
| `AVG_HIT` | 包 | 包内各类型自身继承树高度的平均 | inFusion 指标金字塔 | 旧实现取「包内 root 的森林高度」，且有一个随机退化分支，已删 |
| `DESCENDANT_RATIO` | 包 | 包内类型的传递后代占包内类型数的比 | 本工具自定义 | — |

**族内的「继承」是层次边**（判据见 §0.1）：类的树与契约的树是两棵独立的树，
本族度量量的永远是类型所属的那一棵。**耦合没有丢**：类与接口之间的依赖仍然算
（`CBO` / `FANIN`），实现接口的类型仍然算「替换了接口的操作」
（`NOO` / `NOI` / `NNEW`，见 §10 偏差 15）—— 所以同一个类型上
`ANCESTORS` 少了一个接口，`NOI` 却仍然数着那个接口的操作：
一个说「它继承了什么」，另一个说「它替换了什么」。



## 5. 形态族

| id | 作用域 | 口径 | 出处 | 偏差 |
|---|---|---|---|---|
| `LOC` | 方法 / 类型 | 成员跨的物理行数 | — | 含声明行与闭合花括号行 |
| `NLOC` | 方法 / 类型 | 承载代码的行数（去空行、去注释） | — | 方法级、类型级、系统级三处**统一**为同一个口径（前端统计的 nloc） |
| `MAX_LOC` / `AVG_LOC` / `MAX_CYCLO` / `AVG_CYCLO` | 类型 | 成员指标的极值与均值 | — | — |
| `MAX_NESTING` | 方法 / 类型 | 控制结构的最大嵌套深度 | Lanza & Marinescu 2006 | 嵌套深度由各前端按语法计算 |
| `NPARAM` | 方法 | 参数个数 | — | — |
| `NSTATIC` | 类型 | 静态成员数 | — | — |
| `NSTATIC_FIELDS` | 类型 | 静态属性数 | 本工具自定义 | 补齐「工具类」判据对静态状态的需要 |
| `IS_INTERFACE` / `IS_ABSTRACT` / `IS_ENUM` / `IS_STRUCT` | 类型 | 类型种别的标记 | — | Python 用「有抽象方法」判定抽象类 |
| `IS_EXPORTED` | 类型 | 是否对外导出（1 / 0） | 本工具自定义 | TypeScript / JavaScript / ArkTS 三个前端与 Rust 前端填它（读 `export` 修饰符与 `pub` 关键字），其余语言恒为 0 |
| `CLUMP_PARAMS` | 类型 | 成组出现的参数组数（同一组参数在某个成员的签名里同时出现） | Lanza & Marinescu 2006（Data Clumps） | 排除普遍类型；门槛为「≥3 个 owner」；细节见 §9 |



## 6. 关系族与跨过程族（类型作用域，除注明者）

| id | 口径 | 出处 | 偏差 |
|---|---|---|---|
| `RFC` | 成员调用到的不同方法数 | Chidamber & Kemerer 1994 | — |
| `NOO` | 重写了祖先操作的操作数 | Chidamber & Kemerer 1994 | **按签名（名字+参数个数）匹配**，不再按名字；构造器不计入 |
| `NOO_SUPERCLASS` | 重写了**父类**操作的操作数（实现接口不算） | Chidamber & Kemerer 1994（为传统破坏者判据而设） | 只看父类型里**不是接口**的那些：接口只带契约、不带实现，实现接口的类型并没有继承任何行为 |
| `NIF` | 类型履行的**契约数**：直接父类型里那些抽象体（接口、注解或抽象类）的个数 | inFusion 帮助文档 v1.8.0（精神分裂类判据里「实现的接口数」） | 口径由本工具定义：没有接口的语言（C/C++ 与 Python）把抽象基类当契约，JavaScript 既没有接口也没有抽象类，所以那里的计数恒为 0 |
| `NOI` | 继承来的操作数 | Chidamber & Kemerer 1994 | 祖先的构造器不计入；重载不再被折叠 |
| `NNEW` | 新增的操作数 | Lanza & Marinescu 2006 | 构造器不计入（旧实现把构造器当新操作，TRADITION_BREAKER 因此几乎永不触发） |
| `INHERITED_USED` | 用到的**继承属性**数 | Refused Bequest 判据 | 只算数据；操作另用 `INHERITED_OPS_USED` |
| `INHERITED_OPS_USED` | 用到的**继承操作**数（重写或调用） | Refused Bequest 判据 | 与属性分开，因为「读了父类状态」与「用了父类契约」是两个问题 |
| `INHERITED_FIELDS` | 可继承的属性数 | Refused Bequest 判据 | 供判据判断「父类确实有状态」 |
| `INHERITED_MEMBERS` | 类型**可继承的成员**数：父类的属性与操作 | inFusion 帮助文档 v1.8.0 的 Refused Parent Bequest 判据（既没被使用也没被重写的继承成员所占的比例） | 契约不算在内：接口带的是承诺而不是实现，它里面没有可继承的东西（见偏差 17）；「继承成员」的读法由本工具定义 |
| `INHERITED_REFUSED` | 类型**既没被使用也没被重写**的继承成员数 | inFusion 帮助文档 v1.8.0 的 Refused Parent Bequest 判据 | 继承来的属性被类型成员读过或写过就算被使用，继承来的操作被替换或被调用就算被使用；判据读的是这两个度量的比例，「使用」的口径由本工具定义 |
| `ATTR` | 访问到的不同属性数（自身 + 外部） | 本工具自定义 | — |
| `ACCESSED_TYPES` | 访问到的属性所属的类型数（去自身） | 本工具自定义 | 不含继承关系 |
| `CPFD` | 成员获取数据的**不相关类型**数（不在同包、且不是祖先） | inFusion 帮助文档 v1.8.0（God Class 判据的 CPFD） | 「不相关」的读法与阈值 3 都是本工具自定，见 §10 偏差 16 |
| `DELEGATIONS` | 只调用一个方法且不碰任何数据的成员数 | Fowler 1999（Middle Man） | — |
| `DUP_LINES` | 落在**跨类型重复块**里的代码行数 | Lanza & Marinescu 2006（Duplicated Code） | 判据是**连续 5 行**的规范化块，不是单行；单行口径会被 `"}` 这类噪声行主导 |
| `DUP_LINES_LOCAL` | 落在**同类型内重复块**里的代码行数 | 本工具自定义 | 类内复制粘贴与跨类复制粘贴分开报 |
| `DUP_LINES_SIBLING` | 落在**与兄弟类型重复的块**里的代码行数（兄弟 = 共享同一个直接父类型的两个类型） | inFusion 帮助文档 v1.8.0 兄弟重复（Significant Sibling Duplication）；**计数口径与「兄弟」的读法是本工具自定** | 三型重复分开报：类内、跨类、兄弟 |
| `DUP_RATIO` | `DUP_LINES` / 类型 NLOC | 本工具自定义 | 分母是代码行数，不是去重后的签名数 |
| `CHAIN_LENGTH` | 方法作用域：最长调用链长度 | Lanza & Marinescu 2006（NSD） | 链长 = 链上的调用数，与文献的 NSD 同口径；阈值取 5，比文献基线 4 严一档（见 §9） |
| `CLIENT_CLASSES` | 调用本类型成员的不同类型数 | Lanza & Marinescu 2006（Divergent Change） | 作为「有多少种客户端」的代理指标 |
| `INDIRECT_DEPS` | 沿依赖可达的类型数（传递闭包） | 本工具自定义 | 跨过程耦合的度量，CBO/FANOUT 都是一阶的 |
| `UNUSED_MEMBERS` | 没人调用、又不重写祖先、又不是访问器的成员数 | Fowler 1999（Speculative Generality） | 重写与访问器不算「没人用」 |
| `RECURSIVE` | 方法作用域：是否自调用 | 本工具自定义 | 递归是调用图里环的起点 |
| `AFFECTED_CALLERS` | 调用本类型成员的成员数 | 本工具自定义 | 「改这里要动几处」 |
| `SHARED_ATTRIBUTES` | 被 ≥3 个外部类型读取的属性数 | Fowler 1999（Shotgun Surgery） | 类型级判据；Fowler 意义上的「改一处要动多处」 |



## 7. 包形态族

| id | 口径 | 出处 | 偏差 |
|---|---|---|---|
| `CE` | 本包依赖的包数 | Martin 1994 | 边来自四类关系（调用/签名/继承/数据），旧实现只来自跨包调用 |
| `CA` | 依赖本包的包数 | Martin 1994 | 同上 |
| `IF` | CE / (CA + CE) | Martin 1994 | — |
| `D` | \|A + IF − 1\| | Martin 1994 | 偏离主序列的距离 |
| `A` | 抽象类型占包内类型的比 | Martin 1994 | — |
| `MAX_DEP_IF` | 依赖的包中最大的 IF（无依赖时为 −1） | 本工具自定义 | −1 使「if ≤ 阈值」在孤立包上不触发 |
| `MIF` | (CE + CA) / (类型数 + CE + CA) | 本工具自定义 | **没有可核到的出处，已定案**：第三轮检索（Crossref、Springer Link、arXiv，对照检索均有效）仍未找到可引用的原文。按 Martin 1994 的 `I = Ce / (Ce + CA)` 写，本度量等于 `1 / (1 + 类型数 / (CE + CA))`，即「按包归一化的不稳定度」；另 MOOD 家族里 `MIF` 指 Method Inheritance Factor，缩写有歧义。按工具自定义声明 |
| `NOC` / `NOC_TREE` | 包内类型数 / 含子包的类型数 | Henry & Kafura 1981 | — |
| `PACKAGE_LOC` / `PACKAGE_CYCLO` | 包内类型的行数与复杂度之和（含自由函数） | 本工具自定义 | 不含属性声明行 |
| `PACKAGE_ATTRIBUTES` | 包内各类型的字段数（含全局变量） | 本工具自定义 | 模块的「数据」那一半：包里持有什么 |
| `PACKAGE_METHODS` | 包内各类型的方法数（含自由函数） | 本工具自定义 | 模块的「行为」那一半：包做什么 |
| `DUP_LINES_PACKAGE` | 落在**另一个包也写了的重复块**里的本包代码行数 | inFusion 帮助文档 v1.8.0 外部重复（Significant External Duplication）；**「外部」的读法是本工具自定** | 重复块必须写在两个不同的包里；留在同一个包里的复制是那些类型自己的重复，由 `DUPLICATED_CODE` 报 |
| `AVG_NDD` / `AVG_HIT` / `DESCENDANT_RATIO` | 见 §4 | — | — |



## 8. 系统族

| id | 口径 | 出处 | 偏差 |
|---|---|---|---|
| `SYS_TYPES` / `SYS_PACKAGES` | 类型数 / 包数 | — | — |
| `SYS_METHODS` / `SYS_FREE_FUNCTIONS` / `SYS_GLOBALS` | 行为体数 / 自由函数数 / 全局变量数 | — | 自由函数单列，避免 C/C++ 工程规模被低估 |
| `SYS_LOC` / `SYS_NLOC` | 物理行数 / 代码行数 | — | 与方法级、类型级 NLOC 同口径 |
| `SYS_COMPLEXITY` / `SYS_AVG_COMPLEXITY` | 圈复杂度总量 / 均值 | — | — |
| `SYS_CALLS` / `SYS_AVG_FANOUT` | 去重后的调用数 / 每行为体的被调类型数 | — | 与类型级 `FANOUT` 同名异义，注意区分 |
| `SYS_ABSTRACTNESS` | 抽象类型占比 | — | — |
| `SYS_DUPLICATION` | 重复块代码行 / 全部代码行 | Lanza & Marinescu 2006 | 块口径（连续 5 行），不是单行口径；包的自由函数也是系统的代码，自由函数的主人就是它的包，写在两个主人（两个类型或两个包）手里的块算复制 |
| `SYS_TYPE_DEPS` | 类型图的边数 | — | 边来自模型的四类关系（含继承） |
| `SYS_PACKAGE_DEPS` | 包图的边数 | — | 边来自四类关系 |

---



## 9. 坏味道判定一览（37 条规则 + 架构层 1 条）

阈值全部在 YAML 里；下面列出判定式与阈值出处。

| 规则 | 作用域 | 判定式 | 阈值出处 |
|---|---|---|---|
| GOD_CLASS | TYPE | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu 2006（VERY_HIGH=47, FEW=5, TCC<1/3） |
| GOD_CLASS_INFUSION | TYPE | `woc > ${WOC_GOD_CLASS} and tcc < ${TIGHT_COHESION} and cpfd >= ${CPFD_MANY}` | inFusion 帮助文档 v1.8.0 God Class（WOC>65、TCC<1/3、CPFD 多；CPFD 的数字 3 是本工具自定） |
| BLOB_CLASS | TYPE | `loc > ${LOC_BLOB_CLASS} and cyclo > 100` | 工具策略 |
| DATA_CLASS | TYPE | `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | 工具策略 |
| SCHIZOPHRENIC_CLASS | TYPE | `tcc < 0.2 and nif > 1 and client_classes > 2`（JavaScript 用 `tcc < 0.2 and client_classes > 2`：该语言没有接口也没有抽象类，判据里的契约数恒为 0） | 工具策略 |
| DISTORTED_HIERARCHY | TYPE | `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | 工具策略（inFusion 区间为 5–7；十个直接子类的宽度由本工具标定） |
| UNDERUTILIZED_INTERFACE | TYPE | `is_interface == 1 and fanin == 0 and nom >= 1`（JavaScript 用 `is_exported == 1 and fanin == 0 and nom >= 1`；C/C++ 与 Python 用 `is_abstract == 1`） | 工具策略 |
| EXCESSIVE_COUPLING | TYPE | `cbo > 20` | Briand 1996 的常用阈值 |
| DATA_CLUMPS | TYPE | `clump_params >= 2` | 工具策略（参数组口径，见下） |
| REFUSED_BEQUEST | TYPE | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | Lanza & Marinescu 2006 |
| TRADITION_BREAKER | TYPE | `noo_superclass >= 1 and nnew == 0` | Lanza & Marinescu 2006（只算父类的覆盖，见偏差 15） |
| MIDDLE_MAN | TYPE | `nom >= 2 and delegations >= nom - 1` | Fowler 1999 |
| UTILITY_CLASS | TYPE | `nom >= 3 and nstatic == nom and noa == 0` | Fowler 1999 |
| DUPLICATED_CODE | TYPE | `dup_lines >= 10` | Lanza & Marinescu 2006（块长 ≥5 行；本实现把「一处重复多少行」提到 10 行以压住噪声） |
| SIGNIFICANT_SIBLING_DUPLICATION | TYPE | `dup_lines_sibling >= 10` | inFusion 帮助文档 v1.8.0 兄弟重复（块长 ≥5 行；阈值与 `DUPLICATED_CODE` 同口径） |
| SIGNIFICANT_INTERNAL_DUPLICATION | TYPE | `dup_lines_local >= 10` | inFusion 帮助文档 v1.8.0 类内重复（一个类型内部被写了两遍的代码）；与 `DUPLICATED_CODE` 同口径（块长 ≥5 行；阈值 10 行） |
| DIVERGENT_CHANGE | TYPE | `nom >= 8 and client_classes >= 5` | Lanza & Marinescu 2006 |
| SPECULATIVE_GENERALITY | TYPE | `nom >= 8 and unused_members >= 5` | Fowler 1999 |
| SHOTGUN_SURGERY | TYPE | `shared_attributes >= 2 and noa >= 3` | Fowler 1999 |
| EXPOSED_STATE | TYPE | `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` （Kotlin 计的是非访问器的成员：`nom_nonacc <= 2`；公开属性的个数跟着语言走：Java、C/C++、Rust 为 3，Kotlin、Go 为 5，Python 为 6，JavaScript 为 7，TypeScript 为 9，ArkTS 为 10） | inFusion 帮助文档 v1.8.0 数据类氏里的暴露状态；阈值由本工具在九个真实工程上标定—— 判据在该工程的类型量中报出的比例不超过两百分之一时，公开属性的最小个数（第 12.7 节） |
| UNNECESSARY_COUPLING | TYPE | `unused_imports >= 1` | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（结构判定，无阈值） |
| GLOBAL_DATA_ACCESS | TYPE | `cross_package_global_accesses >= 1` | inFusion 帮助文档 v1.8.0 GAGD 族（结构判定，无阈值） |
| FEATURE_ENVY | METHOD | `fdp <= ${FEW} and atfd > ${FEW} and laa < ${TIGHT_COHESION}` | Lanza & Marinescu 2006（FEW=5） |
| INTENSIVE_COUPLING | METHOD | `external_calls > 10 and external_types <= 3` | inFusion 帮助文档 v1.8.0 的判据：方法调用大量外部方法，且这些调用集中在少数几个类型里；inFusion 未给数值，故两个数字由本工具标定 |
| LONG_METHOD | METHOD | `loc > 80` | 工具策略 |
| BLOB_OPERATION | METHOD | `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | Lanza & Marinescu 2006 的圈复杂度高带（CYCLOMATIC_HIGH=10）；长度由本工具标定（该语言「长方法」上限 80 行的一半） |
| COMPLEX_METHOD | METHOD | `cyclo > 20` | 工具策略 |
| LONG_PARAMETER_LIST | METHOD | `nparam > 5` | 工具策略 |
| MESSAGE_CHAINS | METHOD | `chain_length >= 5` | Lanza & Marinescu 2006 的 NSD ≥ 4；链长与 NSD 同口径，本实现取 5（严一档） |
| DEEP_NESTING | METHOD | `max_nesting >= 4` | 工具策略 |
| SAP_BREAKER | PACKAGE | `ce + ca > 0 and abs(a + if - 1) > 0.3` | Martin 1994 的偏离主序列 |
| UNSTABLE_DEPENDENCIES | PACKAGE | `ce + ca > 0 and if <= max_dep_if` | Martin 1994 |
| SIGNIFICANT_EXTERNAL_DUPLICATION | PACKAGE | `dup_lines_package >= 10` | inFusion 帮助文档 v1.8.0 外部重复（两个包写了两遍的代码）；与 `DUPLICATED_CODE` 同口径（块长 ≥5 行；阈值 10 行）；「外部」的读法（重复块写在两个包里）是本工具自定 |
| GOD_MODULE | PACKAGE | `package_cyclo >= 470` | 锚点是学术基线里上帝类的阈值（VERY_HIGH=47）：一个模块背着十个上帝类的行为；「模块」的读法是模型里的包，由本工具定义 |
| BLOB_MODULE | PACKAGE | `package_loc > ${LOC_BLOB_CLASS} and package_cyclo > 100` | inFusion 帮助文档 v1.8.0 的臃肿类（体量大 + 圈复杂度高），在模块的粒度上读（LOC_BLOB_CLASS=1000） |
| DATA_MODULE | PACKAGE | `package_attributes >= 3 and package_methods == 0` | inFusion 帮助文档 v1.8.0 的数据模块，在模块的粒度上读；属性的阈值取自 PMD 的数据类（三个） |
| `SCHIZOPHRENIC_MODULE` | PACKAGE | `ca >= 5 and ce >= 5` | inFusion 帮助文档 v1.8.0 的分裂模块（被很多模块使用、又依赖着很多模块的模块），在包的粒度上读；由本工具标定：inFusion 的判据（两边都是很多模块）读的是模块，而模型里没有模块，所以「使用这个包的模块数」就是依赖它的包数，「它用的模块数」就是它依赖的包数；两边都取五个包，是不会在目录形工程的每个叶子上都打出来的最小数字（见《度量口径》§12.8） |
| CYCLIC_DEPENDENCIES | 架构层 | 包图中的环 | 架构配置 `architecture.yml`（最小环长 2） |

### 参数泥团（DATA_CLUMPS）的口径

旧实现「属于全局泥团集合的参数个数」几乎必然触发：`String` 这种到处都有的类型也会进集合。
现在：

1. 排除普遍类型（字符串、基本类型与装箱、常见集合、常见异常）；
2. 门槛从「≥2 个 owner」提到「≥3 个 owner」；
3. 度量改成**成组出现的参数组数**：一个类型只有在某个成员的签名里**同时**带上一整组参数，才算参与了这个泥团。

---



## 10. 与文献的偏差声明

这些是**有意为之**的偏差，写在这里以便审查：

| # | 偏差 | 原因 |
|---|---|---|
| 1 | `LCOM` = 1 − LCC，不是 Hitz-Montazeri 的 LCOM，也不是 Briand 的 LCOM\* | 历史命名已对外；另给 `LCOM_H` 承载文献口径 |
| 2 | `WOC` 只等于 WMC，未加 DIT | Lanza 的 God Class 判据用 WMC + DIT；本实现的判据用的是 WMC |
| 3 | `MIF` 没有可核到的出处 | 按工具自定义声明。**本轮定案**：第三轮检索（Crossref、Springer Link、arXiv，对照检索均有效）仍找不到可引用的原文；与 Martin 1994 的不稳定度 `I` 的关系是 `1 / (1 + 类型数 / (CE + CA))`，而 MOOD 的 Method Inheritance Factor 与本度量同缩写、不同度量。此项不再是「待查」，而是**定案**：没有可核到的出处，按工具自定义声明，缩写冲突写在本表里 |
| 4 | `ATFD_W` 的权重（直访 2 / 访问器 1）没有可核到的出处 | 按工具自定义声明。**本轮定案**：此前引用的 Berg & Zazworka 2012（HITZ/METRIC）在 Crossref 与 Springer Link 两个索引里都查不到（对照检索有效），作者首字母与可查记录不符（可查记录是 N. Zazworka），本仓两份文档对同一来源的写法也不一致（「HITZ/METRIC」与「HIT-MEP metric」），因此该引用撤下；权重是**本工具自己的约定**：直访 2 / 访问器 1 |
| 5 | `CHAIN_LENGTH` 的阈值比文献基线严一档 | 链长按「链上的调用数」记，与文献的 NSD 同口径；阈值取 5 而非 4，是为了压掉短链噪声 |
| 6 | `COMPLEX_METHOD` / `LONG_METHOD` 的阈值严于或宽于文献 | 工具策略，按工程经验取值 |
| 7 | `SYS_AVG_FANOUT`（每行为体）与类型级 `FANOUT`（每类型）同名异义 | 历史命名，改名会破坏既有报告契约 |
| 8 | `PACKAGE_LOC` / `PACKAGE_CYCLO` 不含属性声明行 | 口径与成员级 LOC 对齐 |
| 9 | `DUP_LINES` 区分跨类型与同类型两块 | Lanza 只说跨类型；类内复制粘贴单列一个 id |
| 10 | 枚举常量计入属性；Python 的模块函数不计入类型 | 语言差异，写在各自的规则文件里 |
| 11 | Java 的 record 组件计入属性、编译器生成的访问器计入方法 | 源码里看不见它们，但它们确实存在；不建模则 record 没有状态，读 record 的代码不算访问外部数据 |
| 12 | TypeScript 的类型由编译器的类型检查器给出，但**推不出的就跳过、不猜**；外部库类型与关键字类型不计入 references | 宁可少算引用，也不把外部类型误算成工程内类型 —— 否则「模型完整度」会失真。**实测**：没有 import 的工程内类型**仍然找得到** —— 类型检查器给出符号的**声明位置**（哪个文件里的哪个类型），模型按声明位置把它接上，不靠名字猜；两个「脚本」文件（顶层既无 import 也无 export）共享全局作用域，一个文件里的类型另一个文件可以直接用。回归测试 `TypeScriptScriptScopeTest`（3 例）、`ArkTSScriptScopeTest`（1 例）。代价落在 **JavaScript** 上：那里没有注解可读，类型只能靠推断 |
| 13 | Go 的 `TRADITION_BREAKER` 判据是 `is_interface == 1 and noi >= 1 and nnew == 0`，其余七种语言是 `noo_superclass >= 1 and nnew == 0` | Go 没有方法重写，接口嵌入是它唯一的继承形态，「只嵌入别人的接口、自己不写任何东西」才是 Go 版的「传统破坏者」——所以 Go 的判据只看接口：一个实现了接口却没有自己方法的具体类型不是传统破坏者，而是 Go 里最普通的写法。代价：同名缺陷在 Go 与其他语言之间不是同一件事，跨语言比较时不能直接对比命中集合 |
| 14 | Go 与 Rust 的 `REFUSED_BEQUEST` 整条不适用，已从它们的规则集里删除（Go 35 条、Rust 36 条，而非 37 条） | 嵌入的接口不带状态，trait 是承诺而不是父类，同样没有父类状态可以「拒绝」。与其留一条永不命中的规则，不如写明理由并删掉 |
| 15 | 其余七种语言的 `TRADITION_BREAKER` 只算**父类**的覆盖（`noo_superclass`），实现接口不算 | 文献的判据是「继承自**一个类**、只重写父类的方法而不新增任何东西」。实现接口的类型虽然重写了接口的方法，但接口只带契约、不带实现，它并没有继承任何行为。代价：`NOO` 仍按文献把接口的方法算作被重写的操作，所以 `NOO` 与 `NOO_SUPERCLASS` 在实现接口的类型上不相等 |
| 16 | `CPFD` 的「不相关」读作「不在同包、且不是祖先」，阈值取 3 | inFusion 帮助文档 v1.8.0 只说「CPFD 多」「从多个**不相关**的类中获取数据」，既没有给定义也没有给数字。本工具把「不相关」读作「来自另一个包且不是祖先」，阈值取 3，两处都在规则与基线里写明是本工具自定。代价：CPFD 跨语言可比（同包与否取决于各前端对「包」的定义），但它与文献的「不相关」不是同一个概念 |
| 17 | **继承族只把「层次边」当继承**：类与接口之间的边（`implements`）不算继承边，类的树与契约的树是两棵独立的树 | 文献的 `DIT` 与继承树把**实现的接口**也算进继承树（Chidamber & Kemerer 1994 的 DIT 是「到继承树根的深度」，实现接口的类深度至少为 2）。本工具认为接口只带契约、不带实现，类实现接口并不从接口继承任何东西（接口没有状态可继承），所以那条边是**守约**而不是继承。代价：同一段代码上的 `DIT` / `ANCESTORS` / `NDD` / `HIT` 与文献口径不同（本工具更小）；文献口径在 `NOO` / `NOI` / `NNEW` 上仍然保留 —— 那里数的是「替换了哪些操作」，而接口确实被替换了。规则里用到这些度量的判据（`DISTORTED_HIERARCHY` / `REFUSED_BEQUEST`）因此按本工具的口径读 |
| 18 | **被拒绝的继承是继承成员所占的比例，比例的阈值取一半** | inFusion 帮助文档 v1.8.0 把 Refused Parent Bequest 的判据写成「既没被使用也没被重写的继承成员所占的比例」，但没有给出数字。「继承成员」的读法（父类的属性与操作，契约不算——见偏差 17）与一半这个阈值都是**本工具定义的**。代价：判据会在「拒绝了一部分继承」的子类上触发，而不只是在「完全不用继承」的子类上触发，因此它的命中集合比 Lanza & Marinescu 的读法（子类一个继承成员都不用）更宽：在 Python 3.15 标准库上，新判据命中 9 220 个类型里的 6 354 个（68.92%），旧判据命中 1 864 个（20.22%）—— 标准库的测试套件占了语料三分之二的类型，而测试类继承被测类的 API、一个都不用；在 `test` 包之外规则命中 1 662 个类型（占全部类型的 18.03%），在本仓库的 Java 源码上命中 964 个类型里的 8 个（0.83%）。 |
| 19 | `EXTERNAL_CALLS` 与 `EXTERNAL_TYPES` 两个度量在文献里没有对应物 | 按工具自定义声明。inFusion 帮助文档 v1.8.0 的措辞（"the method calls a large number of external methods, and those external methods concentrate in a few classes"）是判据的出处，inFusion 未给数字，故两个数字（超过十次外部调用、集中在至多三个类型里）由本工具标定。代价：「外部」的读法是本工具的读法 —— 被调用者由工程内的类型声明，且不是方法自身所属类型的成员；自由函数不算外部方法，前端没能解析出来的调用一律不计入，因此解析调用较少的前端报出的外部调用也较少 |
| 20 | **`DUP_LINES_PACKAGE` 的「外部」读法是「重复块写在两个不同的包里」** | inFusion 帮助文档 v1.8.0 把 Significant External Duplication 的作用域写成「包/系统」、内容写成「跨包/模块的重复片段」，但既没有给出「外部」的定义，也没有给出数字。**读法与阈值（十行）都是本工具定义的。** 代价：留在同一个包里的复制不算外部重复 —— 那是那些类型自己的重复，由 `DUPLICATED_CODE` 报 —— 所以这条规则报的是互相抄的两个包，而不是包内的复制。重复块与 `DUPLICATED_CODE` 同口径（连续 5 行的规范化块） |
| 21 | **暴露状态的阈值跟着语言走，Kotlin 的判据计的是非访问器的成员** | inFusion 帮助文档 v1.8.0 给了暴露状态的判据却没给数字：一个把自己的属性全部交出去、而不自己保管并提供访问器的类型。公开属性的个数由本工具在每种语言的一个真实工程上标定 —— 判据在该工程的类型量中报出的比例不超过两百分之一时的公开属性的最小个数（第 12.7 节）；Kotlin 的判据计的是非访问器的成员，因为编译器会给每个属性写访问器。代价：同一段代码在访问器惯例不同的语言里报出的方式不同（Java 的一个有十二个公开属性的类会被报出来，Kotlin 的一个拥有同样十二个属性的类不会 —— 它的访问器就是十二个方法） |
| 22 | `DATA_MODULE` 在 Kotlin 上不适用，`UNNECESSARY_COUPLING` 在 Go 与 C/C++ 上不适用（Kotlin 36 条、C/C++ 36 条，而非 37 条） | Kotlin 的编译器为每个属性写访问器，所以一个持有三个属性的包也持有三个方法，判据（`package_attributes >= 3 and package_methods == 0`）在那里永远不成立 —— **实测**：Kotlin 标准库（75 个包）被这条判据报出 0 次。Go 里未使用的 import 是编译错误，C/C++ 用的是 `#include` 而不是 import。永不命中的规则不留着 |


---



## 11. 已知限制

1. **Python 的动态属性只有字面量名看得见** —— `setattr(obj, "total", 3)` 与 `getattr(obj, "total")` 现在进模型：属性名是源码写下来的字面量时它就是一条事实 —— 写在接收者上的记成该类的实例属性，读写记成数据访问（写在别的对象上的记成对那个类型的数据访问），运行期才创建、模型里没有字段的属性也不算缺口。**属性名不是字面量时（`setattr(obj, name, v)`）仍然看不见**：源码没有说清是哪个属性，猜比不猜更糟。**字典式属性（`obj.__dict__["x"]`）现在看得见**：那正是实例的属性字典，字面量名指向对象的那个属性，与 `obj.x` 是同一件事（回归测试 `PythonDictStyleAttributeTest`）。
2. **Python 的同名方法按实参个数区分** —— 调用点带上实参个数，成员按名字**和**元数一起找：传一个参数的调用不可能是两个参数的成员。覆盖（子类重写父类方法）是常见情形，调用落到重写的方法上；当元数仍留下多于一个候选时仍然不链接（宁可漏链不错链）。
3. **注释识别按语言分风格** —— C 系语言认 `//` 与 `/* */`，Python 认 `#`（`CommentStyle`）。字符串里的 `#` 会被当成注释开始，这是一个已知的小偏差。
4. **分析范围决定「没人用」的含义** —— `UNUSED_MEMBERS` 数的是「在本次分析范围内没人调用」。只分析一个模块时，跨模块的公开 API 会被算成没人用。
5. **模型完整度的分母按前端而异** —— C/C++ 前端只统计类型引用；Java 前端还统计字段访问与可解析的方法调用；
   Python 前端统计类型引用、属性访问与调用。方法级调用链的解析失败一律不计入完整度。
6. **record 的隐式访问器没有源码** —— 它们由编译器生成，模型里有它们，但它们没有源码行，
   因此不参与重复代码判定，也不出现在行号里。
7. **构建产物默认不分析** —— `target/`、`build/`、`node_modules/`、`__pycache__/`、`.git/`
   等目录被跳过：它们是源码的拷贝。生成代码放在这些目录之外时，用 `--exclude` 显式排除。
8. **TypeScript 前端用编译器的真实类型** —— `ts.Program` + `TypeChecker` 给出的类型，
   所以继承来的字段、跨文件引用、别名导入都算得准；数据访问的 provider 指向
   **声明该属性的类型**，core 再按继承链把它判成「自有数据」，继承访问不会虚增 ATFD。
   仍推不出的（未标注的 `any`、动态下标、联合类型的动态成员）**跳过、不猜**。
   **没有 import 的工程内类型仍然找得到**：编译器给出符号的声明位置，模型按它把类型接上
   （回归测试 `TypeScriptScriptScopeTest` / `ArkTSScriptScopeTest`）—— 代价落在 **JavaScript** 上，
   那里没有注解可读，类型只能靠推断。
   外部库类型与关键字类型**完全不计入** references：只有「相对路径导入但工程里没有」
   才算未解析，所以样例工程的模型完整度是 100%（230 次引用，0 未解析）。
9. **TypeScript 前端要求本机有 node** —— 编译器随前端 jar 一起走（不需要 npm、不联网），
   但跑投影脚本需要 node：在 PATH 上，或用 `ARCHANALYZER_NODE` 指定。
10. **Go 没有实现继承** —— Go 里的层次只有**接口嵌入**。继承族度量在 Go 上量的
   是接口嵌入的深度与宽度（DIT / NDD / HIT / ANCESTORS），
   `REFUSED_BEQUEST` 整条不适用，已从 Go 的规则集里删除（Go 的类型不继承父类状态，
   无从「拒绝」）。**模型里记着两件事**：接口嵌入，以及**隐式满足接口**
   （方法集对上就算满足）—— 都记成 `INHERIT` 边。后者是结构化的、编译器不写出来的
   关系，但它是源码说的（那个类型确实有那些方法）。
   **度量层只把同族的边当继承**（§11 第 31 条）：一个结构体**不是**它满足的那个
   接口的后代，那个接口也**不是**它的祖先。
11. **Go 的跨表达式推断已补上** —— 调用结果不再断链：前端记录每个函数与每个方法的
   返回类型，`a.M().Field` 与 `r := f(); r.Field` 都能到达结果的字段，被嵌入提升的方法
   会跟到声明它的类型，所以这些位置的 ATFD / FDP 不再偏小。
   源码里写出来的类型（字段、参数、返回值、类型断言、复合字面量、`make`/`new`）全部解析。
12. **ArkTS 的 UI 树进模型了** —— ArkUI 声明式 DSL（`Column() { Text('x') }`）里的构建调用
   **作为写树那个包的一个自由函数进模型**：builder 的名字在脚本的一份清单里，工程自己声明的名字是工程的名字而不是 builder，
   而 builder 没有自己的行，因为框架写它、工程不写。**前端样例实测**：引用从 41 变成 47（成员调用从 2 变成 8），边从 39 变成 44
   （调用从 2 变成 7）；系统的成员从 20 变成 23，自由函数从 2 变成 5，复杂度从 24 变成 27，而行数、类型、包和发现都没变。
   **仍然留下的**：类型的耦合不算 builder（`CBO`、`FANOUT`、`EXTERNAL_CALLS` 都没变，因为对自由函数的调用不是某个类型的操作），
   而带属性链的树（`Column() { ... }.justifyContent(...)`）随本仓库走的编译器根本没读（D218）。
   ArkTS 收 `.ets` 与 `.ts` 两种后缀，混合工程整体读入。
13. **JavaScript 的类型靠推断** —— 回调参数都是 `any`，
   不计引用；联合类型、泛型实例、索引签名没有单一 symbol，不解析为工程内类型。
   **类在构造器里赋给自己的状态现在进模型了**，类型就是放进去的那个值的类型（D95）：这样声明状态的类有属性，类的成员也读它。
   剩下的：一个从来没有被赋过值的字段同样没有类型。
14. **Kotlin 的类型来自编译器的分析 API** —— `BindingContext` 给出的类型最准，
   拿不到就退到显式类型标注（同文件声明 → 同包 → 显式 import → star import → 全项目唯一同名），
   再拿不到就跳过、不猜。标准库类型不计引用。样例的 429 次引用**全部解析出来（100%）**。
   **编译器隐式生成的默认构造器现在建模了**：一个没有声明任何构造器的类，模型里有一个无参构造器成员
   （名字是 `类型名(0)`，`isConstructor=true`，行数与源码行哈希为空，因此不改变类的规模与行数）。
   此前这 5 次调用算成缺口，样例停在 98.8%，核查判定为 INCOMPLETE；现在判定为 COMPLETE。
   Java 侧仍只建模显式声明的构造器，但 Java 的符号求解器能解析构造器调用，
   因此两门语言的**完整度**一致，**模型里的成员数**不一致。
15. **`ATFD_W` 只有 Java 与 Kotlin 能产生访问器侧的权重** —— 「经访问器读」这一判定只有 Java（`getX`/`setX`/`isX` 命名法）
   与 Kotlin（编译器给出的属性访问）会置位；TypeScript 家族只认 `getX()`/`setX()` 命名法，
   Python / C/C++ / Go 恒判为「直访」。因此 `ATFD_W` 在后五种语言里恒等于 `2 × ATFD`，**跨语言不可比**。
   没有任何规则使用 `ATFD_W`，所以缺陷判定不受影响，受影响的只有报告里的这一个数值。
16. **Python 的「推不出类型的 owner」不算缺口** —— Python 不写类型就没有类型：注解为空的参数、未声明的属性、
   解析不了的调用链，frontend 一律**跳过**，既不建边也不记缺口。否则每一个未标注的参数都会被报成
   「缺失的类型」，模型完整度会被打到 0%。
   **owner 已知是工程内的类型时就不一样了**：这种属性访问与调用是**真的找了、没找到**，
   于是记为未解析，并给出文件、行号、名字与原因。理由要写准：它可能来自第三方库，也可能真的缺失，
   所以写的是「the attribute is not one of the attributes of the project」，不是「这个属性不存在」——
   前一句说的是模型里没有，后一句说的是代码里没有。
   代价：Python 的完整度现在是**量出来的比例**（样例 146 次引用，0 次未解析），
   而不是「没有已知的缺口」。
17. **JavaScript 的 `UNDERUTILIZED_INTERFACE` 换了标记** —— JavaScript 没有接口语法，`is_interface` 结构性恒为 0，所以这条判据在 JavaScript 里落在**导出的类型**上：`is_exported == 1 and fanin == 0 and nom >= 1`，也就是「导出了却没有模块依赖它」。「是否导出」是前端填的事实（读 `export` 修饰符，也读文件末尾的 `export { Name }` 与 `export default Name`），TypeScript / JavaScript / ArkTS 三个前端填它，其余五种语言恒为 0。**还没覆盖的**：跨文件再导出（`export { X } from './other'`）与 barrel 文件（`export * from './other'`）—— 那两条语句指向别的文件，本工具不跟着走，类型是否导出以它**声明所在的那个文件**为准。**这条判据受分析范围限制**：「没有模块依赖它」说的是**本次分析的范围内**没有依赖 —— 一个被别的工程用着的导出类型，在单工程分析里同样算「没人用」（与 `UNUSED_MEMBERS` 的限制是同一条，见第 4 条）。
18. **缺口的判定按前端而异，但缺口的说法只有一套** —— 分母的成分不同（见 §0.5），**分子的判定也不同**：
   TypeScript / Kotlin 用「本文件期望存在的类型集合」，Go 用包限定符，Java 用符号求解结果，
   C/C++ 用外部类型名单，Python 只在能确定 owner 是工程内类型时才记缺口。
   跨语言比较「模型完整度」时必须记住这一点。
   **本轮统一的是能统一的那一半**：缺口**怎么写**不再由各前端自己措辞。理由由引用的**种类**决定，
   措辞集中在 core 的一处（`GapReason`：类型 / 属性 / 成员 / 父类型各一句），前端只报「种类、位置、名字」，
   读模型时由 core 按种类给出那句话。于是同一处缺口在 Java 工程与 Go 工程里读起来是同一句话，
   报告里也能按语言比较同一类缺口。
   **仍然按前端而异的是判定**：什么情况算缺口，仍取决于这门语言能知道什么 —— 那是语言的事实，不是工具的选择，
   上面六种口径就是它。缺口的**计数**按种类分开报（见 §0.5），所以跨语言比的是同类比同类。
19. **Java 项目要按包名组织目录** —— Java 前端靠符号求解器找父类与引用；
   目录结构与 `package` 声明不一致时（如扁平目录 + `package com.example;`），求解器找不到同包的父类。
   **本轮已修**：前端在解析之后把**每个包路径的根目录**加进求解器 ——
   包声明有几个部分，目录就往上退几层 —— 于是多模块布局（`arch-analyzer-*/src/{main,test}/java`）
   与测试样例（`src/test/resources/<样例名>/`）这两种「目录不跟随包名」的形状都能解析。
   实测：仓库自分析的未解析引用从 50 次降到 **1 次**（29 667 次引用，完整度 100%），
   剩下的那 1 次是默认包样例里的 `Helper` —— 该文件没有包声明，求解器没有包可以落。
   **继承边还有一层回退**：求解器失败时按「限定名 → 同包 → 全项目唯一的同名类型」在模型里找，
   因此继承不再丢失（实测：扁平目录 + `package probe;` 时完整度从 50% 回到 100%）。
   **默认包不受这一条影响**：求解器给默认包里的类型只有简单名，模型给的是带包名的名字（`(default).Helper`），
   前端在查找前把两个名字对上，所以默认包里的调用、访问与引用都进模型（回归测试 `JavaDefaultPackageTest`）。
20. **C/C++ 的标准库类型不进模型** —— 标准库的类型（限定名以 `std::` 开头，含 libc++ 的内联命名空间
   `std::__1`）在游标采集阶段就被跳过：不登记类型、不建继承边、不计引用。
   派生自 `std::exception`、`std::vector<int>`、`using E = std::exception`（别名基类）
   的类**不产生模型缺口**，完整度仍是 100%。
   实测（修复前）：直接基类与别名基类会被记成缺口（完整度 33%～50%），且标准库包 `std` 会被报
   SAP Breaker 假阳性；修复后 8 个变体全部 100%、0 未解析、无假阳性。
   **判定依据是「声明文件在不在工程里」**：游标现在带着它所在文件的路径（`clang_getPresumedLocation`，
   本 DLL 的 `clang_getFileName` 会崩，见《C++ 前端接入指南》§3.4），**声明在工程目录之外的类型不进模型**；
   `std::` 前缀规则保留为并行判据，也是路径拿不到时的兜底。
   工程 = 源码根目录 **+ 编译数据库所在目录**。
   实测（修复后）：真实 libstdc++（MinGW GCC 15.2.0，`#include <cxxabi.h>`）的模型从 4 包 / 33 类型
   降到 2 包 / 1 类型，工程自己的事实（4 成员 / 11 行 / QDI 3.00）一字未变；
   带第三方头文件（`-I`）的工程从 2 类型 / 完整度 75% 降到 1 类型 / **100%**（5 次引用 0 未解析）。
   离开模型的 32 个外部类型是 `__cxxabiv1::*`（21 个）、`__gnu_cxx::recursive_init_error`
   与 C 运行时的 `lconv`、`localeinfo_struct`、`threadlocaleinfostruct`、`threadmbcinfostruct`、
   `max_align_t`、`tagLC_ID`。
21. **C/C++ 的 `compile_commands.json` 现在接受相对路径** —— 相对路径按**编译数据库所在目录**解析
   （`file` 与 `directory` 都是），源文件参数即使写成相对路径也能被认出来并从编译参数里剔除；
   此前它按进程 CWD 解析，剔不掉，libclang 把源文件当成参数，解析直接失败（0 类型 / 0 引用）。
   另有一条老约束：`-I` 与路径**连写**（`-ID:/path`）现在也支持，但历史上会在 Windows 上抛
   `InvalidPathException` 让整个分析崩溃 —— 两种写法现在结果一致。

22. **未使用的 import 只在有 import 概念的语言里判定** —— Go 的未使用 import 是编译错误，C/C++ 用的是 `#include` 不是 import，
   这两种语言里 `UNUSED_IMPORTS` 恒为 0，规则不会命中。
   另外，**文件里没有类型就不报**（Python 只有函数的模块、TypeScript 的纯脚本文件）：
   import 属于「拥有这个文件的那个类型」，没有类型就没有地方安放这个事实。
   通配 import 与静态 import 一律不判定（见 §0.7）。

23. **全局数据访问靠名字匹配** —— 前端不知道成员到底读了哪个全局变量，只能看**文件原文**里有没有出现这个名字：
   注释与文档字符串里提到也算访问（宁可多报，不漏报）；成员里的**同名局部变量或参数**会遮住它（不算访问）；
   工程里有**两个同名**的全局变量时源码分不清，两个都不算。
   **TypeScript 与 JavaScript 例外**：它们用编译器的**符号解析**判定，更精确（局部不遮蔽、注释与字符串不算、
   同名全局不混淆），因此这两门语言与其余五种语言的数字在有遮蔽或有同名全局的工程上不会完全一致。
   另外 **Java 没有全局变量**（文件作用域的字段不是合法的 Java），GAGD 族在 Java 上恒为 0，
   Java 的规则集里也没有 `GLOBAL_DATA_ACCESS` 这条规则。

24. **核查一次只遮一类引用，遮不出来的依赖就写不上去** —— §13.3 的办法是「拿掉一类引用，看数字变没变」。
   两类引用一起撑着同一个数字时（比如一个包的依赖同时来自一次调用和一个类型引用），
   拿掉任何一类，那个数字都不变，于是这个度量在表里被写成「不依赖任何一类引用」。
   这是漏报而不是错报：它不会把不该依赖的类别算进来，只会让依赖关系少写几笔。

25. **C/C++ 的模板进模型，模板体要等实例化才回来** —— 模板类是一个类型，模板函数是成员，
    成员模板属于它所在的类型，可变参数模板也是成员；显式特化的类模板**另立一个类型**
    （名字带上实参，如 `Box<bool>`），不会和被特化的那个模板塌成一个。
    **模板参数不是工程内的类型**：它是模板的形式参数，指名它的引用**不算缺口**
    （此前每一个 `T` 都被记成未解析的类型引用，含模板的工程完整度会被打到 0%）。
    **模板体在两处可见**：头文件**单独作为翻译单元解析**时，libclang 的游标树直接给出
    模式（pattern）成员体里的语句；模板只在**使用处**被隐式实例化时，那一遍解析只给出
    模式的成员声明。**前端因此做第二遍解析**：把工程自己写下的显式实例化、
    连同代码里用到的实参，补到文件末尾再解析一遍，模板体就回来了，
    模板内部的语句、状态读写与调用都进模型，**模板内的度量不再偏小**。
    第二遍解析**不会把已经看见的模板体弄丢**：两遍的游标数比较，游标多的那遍留下。
    补出来的实例化若与源码里的显式特化冲突，那一遍解析会被丢弃，模型退回第一遍的结果。
    **模板是 class 还是 struct 分得清**：libclang 的模板游标两样都是 `ClassTemplate`，
    但它给出的模式（pattern）声明的 kind 说明了它是哪一个。
    **实例化本身的成员不在模型里**：libclang 交出的是模式的成员，实例化自己只是个壳，
    它的代码就是模式的代码，模型里留着那一份。

26. **C/C++ 编译器生成的构造器不是模型里的成员** —— 默认构造器、拷贝构造器与移动构造器
    都是语言替程序员写出来的，模型里没有它们。因此**对它们的调用按「调用了工程内的类型」算已解析**
    （与 Java 侧用符号求解器判定构造器调用的做法一致），但这条调用**不指向模型里的成员**，
    所以不产生成员级的耦合边。显式写出来的构造器仍然是普通的成员。

27. **Python 的调用结果按被调用方的声明定型** —— 局部变量没有注解时，它的值是调用表达式就按
    **被调用方声明的返回类型**定型：`product = build_product(1.5)` 在 `build_product` 写着 `-> Product` 时
    就是一个 `Product`，于是 `product.price` 记成对 `Product` 的数据访问，调用方的耦合不再偏小。
    **不带接收者的名字只到模块级**：Python 里类的方法必须带接收者（`self.`），所以候选只有模块级函数；
    项目里有两个同名的模块级函数时，名字分不清它们，就不猜（宁可漏链不错链），挂在这个结果上的读也就跳过。
    调用方排在被调用方之前也没有关系：前端**先链接所有签名，再链接所有函数体**，
    返回类型因此在读函数体之前已经齐了（回归测试 `PythonReturnTypeTest` 与 `PythonAmbiguousReturnTypeTest`）。
    **代价**：只有**写下来**的返回类型算数 —— 第三方库的方法没有声明，它的调用结果仍然推不出类型，
    那一段访问与调用照旧被跳过（与本条第 16 条同一条纪律）。

28. **Python 的参数类型由调用点给出** —— Python 不写类型就没有类型：一个成员收下一个对象
    而没有说它是什么类型时，**调用方知道** —— 它交出去的就是那个类型的对象。
    前端因此**按调用点给参数定型**：`service.price_of(order)` 里的 `order` 是 `Order`，
    `price_of` 的参数就是 `Order`，函数体里 `order.total` 于是记成对 `Order` 的数据访问，
    这个成员的耦合不再偏小（回归测试 `PythonGivenParameterTypeTest`）。
    **调用点不一致时不猜**：同一个参数在两处收到不同的类型，就没有任何东西说明它是哪一个，
    参数保持没有类型（宁可漏链不错链）。**只有工程内的类型算数**：第三方库的对象不是模型里的类型。
    前端的顺序也跟着变：**先链接签名、再链接调用、再定型参数、最后链接函数体** ——
    参数的类型因此在读函数体之前已经齐了。
    **代价**：推断只看一层 —— 交给调用方的那个参数本身没有类型时，这一层就不成立；
    关键字实参（`f(order=product)`）不参与（它按名字绑定参数，而事实里只记了位置实参）。

29. **兄弟重复单独成一条** —— inFusion 帮助文档把重复分成三型：**类内**、**跨类**、
    **兄弟**。第三型是「本该写在父类里、却在两个兄弟下面各写了一遍」的代码。
    工具因此多算一个度量 `DUP_LINES_SIBLING`（类型级）：与**兄弟类型**写重的行数。
    **「兄弟」的读法是本工具自定的**：两个类型**共享同一个直接父类型**就是兄弟 ——
    父类型是类还是接口都算数（Go 只有接口嵌入这一种层次，所以 Go 的兄弟是共享同一个
    嵌入接口的类型）；共享的是类时，建议是上提到父类，共享的是接口时，建议是抽成
    一个共享的辅助类型。**阈值与 `DUPLICATED_CODE` 同口径**（10 行）。
    回归测试 `SiblingDuplicationTest`：回退后 4 例中 2 例失败。

30. **TypeScript / ArkTS 的类型别名按「谁给它起的名字」判定** —— 别名**自己写出形状**
    （对象类型、联合、集合、映射类型）时，别名就是那个类型的名字：它注册成模型里的
    `STRUCT` 类型，对象的属性是它的属性，别名所列的类型是它的耦合（REFER 边）。别名
    **按名字指向别处已有的类型**（类、接口、另一个别名、语言的类型、库的类型）时
    **展开**成那个类型，与 C 的 `typedef` 同一口径，不产生第二个类型 —— 同一个东西在
    模型里只有一个名字。**别名的名字是类型的名字**：导入别名是导入一个类型（不再被
    报成未使用的导入），引用别名解析到它所指的那个类型。判据在前端
    （`ts_model.js` / `arkts_model.js` 的 `aliasNamesAType`），**契约没有变**（仍是
    v4 之后）：别名的类型就是普通的类型节点，kind 是 `STRUCT`。
    回归测试 `TypeScriptTypeAliasTest` / `ArkTSTypeAliasTest`：各 4 例，回退后 4 例中
    3 例失败、1 例报错。

31. **类实现的接口不是它的祖先** —— 一个类实现的接口**不是它的祖先**：类必须提供
    接口的操作，但它**不从接口继承任何东西** —— 接口没有状态可继承，类也不是接口的后代。
    继承族度量因此按**层次边**判定：**两端同族**（两个类之间、两个契约之间）才算继承边，
    类与接口之间的边是**守约**。类的树与契约的树是两棵独立的树，度量量的永远是
    类型所属的那一棵。**模型仍然记着这个承诺**（接口是那个类的父类型，`INHERIT` 边在），
    因为那是源码说的话；是**度量**决定不把它当继承。
    **耦合没有丢**：类与接口之间的依赖仍然算（`CBO` / `FANIN`），
    实现接口的类型仍然算「替换了接口的操作」（`NOO` / `NOI` / `NNEW`，见 §10 偏差 15），
    所以同一个类型上 `ANCESTORS` 少了一个接口，`NOI` 却仍然数着那个接口的操作。
    **Go 的口径因此更准了**（§11 第 10 条）：Go 前端把「隐式满足接口」记成 `INHERIT` 边，
    改判之后，一个结构体不再是自己满足的那个接口的后代，那个接口也不再是它的祖先。
    回归测试：`HierarchyMetricsTest`（5 例）、`TypeScriptContractsTest` 与
    `ArkTSContractsTest`（各 5 例）；回退后 core 5 例中 4 例失败，
    TypeScript 与 ArkTS 各 5 例中 3 例失败。
32. **真实工程上暴露的两个 Python 解析缺陷** —— 样例工程照不出来的问题，
    在真实工程上就露出来了：本机上的 **Python 3.15 标准库**（2678 个文件 /
    约 107 万行）在修复前**分析直接失败**。
    **一是无限递归爆栈**：解析器找变量的类型时会顺着调用走
    （`ownerOfVariable → ownerFromReturnType → findCallee → resolveOwnerOf →
    resolvePath → ownerOfVariable`），而**调用这一段完全没有守卫** ——
    「访问中」的名字集合只在变量这一段生效。两个互相调用的变量
    （`first = second.build()` 与 `second = first.make()`）因此让解析器
    绕圈，直到栈溢出。守卫现在贯穿整条链：名字重复就走不动了。
    **二是一个只有点号的路径**：`...`（Python 的 Ellipsis）切分之后是空的，
    取第一个段就越界。路径切不开就当它什么也没说。
    回归测试 `PythonRecursiveTypeTest`（4 例）：回退后 4 例全部报错
    （StackOverflowError / IndexOutOfBounds）。
    **代价**：互相调用的那一对变量的类型**不知道**（跳过、不猜），
    读在它们身上的数据访问因此不计 —— 与「推不出的就跳过」同一纪律。
33. **被重写的方法不是「歧义」** —— 解析器找方法时把「类自己的方法」与「基类的方法」
    收进同一个候选表，看到两个同名同元数的候选就放弃（宁可漏链不错链的纪律）。
    但子类重写父类的方法**不是歧义**，是**替换**：调用落到的正是子类那个方法。
    真实工程上这一条的影响很大：标准库里的 `close`、`is_closed`、`create_future`
    都是基类声明、子类重写的，那些调用全部被丢掉并记成了缺口。
    现在**先看类自己**：类声明了就用它；类没声明才**逐层**往基类找，
    找到最近的那一层就停（更上面的那一层是被替换掉的，不是第二个候选）。
    **每个对象都有的属性**（`__class__` 这些）也不再是缺口：那是语言写的，
    不是工程写的 —— 与「推不出的就跳过」同一纪律。
    回归测试 `PythonOverrideTest`（2 例）：回退后 2 例都失败
    （调用落到空集、报出两个缺口）。
34. **内建容器不是它的元素类型** —— `list[Item]` 说的是标准库的列表：元素类型是列表
    **装着什么**，不是那个对象**是什么**。前端按元素类型读，于是持有列表的属性被定型成
    工程类型，容器上的调用（`items.append(item)`）变成对工程的调用，`-> list[Item]`
    变成「返回 Item」。现在内建容器（`list`/`dict`/`set`/`frozenset`/`tuple`/`bytearray`）
    读成容器本身 —— 与 Java 前端读 `List<Order>` 的口径一致。
    **元素类型不丢**：下标访问（`products[0].sku`）仍按元素类型算数据访问，
    耦合度量照旧读得到元素。
    回归测试 `PythonBuiltinTypeTest`（3 例）：回退后 3 例中 2 例失败。
35. **语言的异常体系不是工程类型** —— Python 3.15 的异常没有 Python 源码
    （`Exception`、`ValueError` 都在解释器里），`class MyError(ValueError)` 找不到
    工程内的同名类型就被记成缺口；工程里真有一个同名类时，它被当成了那个类。
    现在 Python 3.15 的完整异常体系是内建基类的名单：既不计引用，也不记缺口。
    **模块自己绑定了同名时仍算工程类型**（声明了同名的 class，或 import 了同名）。
    回归测试 `PythonBuiltinTypeTest`：回退后样例数出三个继承引用而不是一个。
36. **模块级类型别名是它指向的那个类型** —— `Alias = Base` 让 `Alias` 成为 `Base` 的
    另一个名字，而 `class ThroughAlias(Alias)` 继承的是 `Base`。模块级赋值的事实里
    没有「赋了什么」，前端因此无从解析：基类被记成缺口，基类的方法也跟着丢，
    每个对基类方法的调用都是缺口。现在赋值的事实里记下右侧的文本，前端顺着别名
    找到类型；**别名成环时停手**（两个名字互指说明不了任何类型）。
    回归测试 `PythonTypeAliasTest`（2 例）：回退抽取器后 2 例全失败。
37. **类交出去的方法不是缺失属性** —— Python 在访问的位置上分不出属性和方法：
    `self.callback` 读的是绑定方法并把它交出去，源码和读属性一模一样。前端在属性里
    找不到这个名字，就报成缺口 —— 尽管类里明明有这个名字。
    现在类（含基类）以该名字持有成员就不是缺口：引用照记（算已解析），
    但**不算数据访问** —— 方法不是数据。
    真实工程上的影响很大：asyncio 子集的属性缺口从 125 降到 9。
    回归测试 `PythonMemberReferenceTest`（1 例）。
38. **持有可调用对象的属性上的调用不是缺失方法** —— Python 在调用的位置上分不出方法和
    「装着可调用对象的属性」：`self.on_done()` 调的是属性里放着的东西，源码和调方法一模一样。
    前端只在方法里找这个名字，找不到就报成缺口 —— 尽管类里明明有这个属性。
    现在属性也参与查找：引用照记（算已解析），并且**记成一次数据访问** ——
    属性确实被读了，不记的话它会被当成没人用。
    真实工程上的影响：asyncio 子集的调用缺口从 22 降到 3。
    回归测试 `PythonCallbackNameTest`（1 例）。
39. **类留给派生类的成员不是缺口** —— 混入类里的 `self.acquire()` 调的是**使用混入的那个类**的成员，
    基类里读的 `self._selector` 也是派生类持有的：前端只在「写下来的那个类」里找名字，
    找不到就报缺口 —— 尽管工程里在派生类里是有这个成员的。
    现在也看派生类：引用照记（算已解析），但**不画边** ——
    说不清是哪个派生类持有它，而错的边比没有边更糟。
    回归测试 `PythonMixinNameTest`（1 例）。
40. **异常的语言属性不是缺失属性** —— `self.args` 来自 `BaseException`：是语言写的，不是工程写的，
    前端在属性里找不到，就报成缺口。
    前端知道哪些类是异常的派生类（异常体系已经进了内建基类集合，见第 35 条），
    异常的属性（`args`、`with_traceback`、`add_note`）算语言自己的。
    回归测试 `PythonExceptionAttributeTest`（1 例）。
41. **JavaScript 的类成员不是包级** —— JavaScript 没有访问控制：语言知道的是声明**待在哪里**，
    不是**谁能读到它**。类里的成员谁都能读到，因此记为公开；`#` 开头的私有字段仍是私有的。
    修复前，前端把 JavaScript 的一切都记成包级 —— 于是 `NPA`（公开属性数）在 JavaScript 上
    **恒为 0**，封装度量读成了「什么都没暴露」，与事实正好相反。
    现在类里的成员记为公开，文件作用域的声明仍记为包级（语言把它们绑在那个文件里）。
    真实工程上的影响：npm 的 `lib/` 目录里 82 个类型的 `NPA` 全部由 0 变成真实值。
    回归测试 `JavaScriptVisibilityTest`（5 例）：回退后 3 例失败（`NPA` 期望 3，实际 0）。
42. **匿名类的字段不是缺口** —— Java 的匿名类没有自己的名字，符号求解器也给不出一个：
    它把**包住它的那个类型**报成声明该字段的类型。前端于是到那个类型的属性里找这个名字，
    找不到，就报成缺口 —— 尽管名字就在那儿，写在访问所处的那个匿名类的体里。
    真实工程实测（JDK 25 的 `java.util`，369 个文件 / 10.1 万行）：236 处未解析的属性引用
    **全是**这一类；修完之后这一类为 0，未解析引用从 729 降到 493，
    完整度从 99.03% 提到 **99.34%**（剩下的 493 处都是子集之外的标准库类型）。
    引用照记（算已解析），但**不画边** —— 模型里没有匿名类的归属，错的边比没有边更糟。
    回归测试 `JavaAnonymousClassTest`（2 例）：回退后样例报出 2 处未解析。
43. **另一个模块的基类不是模型的缺口** —— Python 没有能给库里的类型命名的解析器，于是模块的 import 语句
    就是「这个名字来自另一个模块」的证据。基类的名字可能带着它来自的模块（`abc.ABC`），而那个模块的 import
    说明了它是哪一个模块：项目里的模块是模型持有的模块，而模型没有持有的、属于它的基类才是模型里的缺口。
    泛型基类的类型实参被剥掉（`Generic[RT, CT]` 说的是那个泛型类型，不是它第一个实参的类型），
    而代表模块里另一个名字的名字（`Base = MutableMapping`）会被跟到它背后的那个名字。
    真实工程实测（Python 3.15 的 `site-packages` 目录，626 个模块）：继承引用从 937 条、108 条没解析变成
    820 条、17 条没解析，模型完整度从 94.98% 提到 **95.29%**。
    回归测试 `PythonBaseClassTest`（4 例）。
44. **作用在项目模块上的调用是模型的调用** —— 调用可以作用在模块上：`Image.new(...)` 调的是模块 `Image` 的
    函数 `new`，`ImagePalette.ImagePalette(...)` 造的是那个模块里的类 `ImagePalette`。前端从前只在项目的类型里
    找成员，于是模块的名字成了模型不持有的名字，这条调用被记成缺口；而模块的名字在很多项目里又和类的名字
    相同，类就被当成了模块，成员到类里去找，当然找不到。
    绑定接收者名字的 import 说明它是哪个模块，而包的模块说明这个包把名字绑到了什么：同名模块本身
    （`from . import helpers`），还是它里面的一个名字（`from .helpers import Tile`）。模块还可以把名字绑到
    一个持有可调用对象的值上（`no_deps = partial(...)`），这样的调用同样是项目里的调用 —— 值在模型里，
    这个名字就不是模型缺的东西。
    真实工程实测（Python 3.15 的 `site-packages` 目录，626 个模块）：方法调用从 7 611 条、729 条没解析
    （90.42%）变成 7 874 条、493 条没解析（93.74%），模型完整度从 95.29% 提到 **96.12%**。
    回归测试 `PythonModuleCallTest`（6 例）。
45. **没有接收者、却造出项目类的调用是模型的调用** —— Python 里没有接收者的名字到模块层：它要么是模块的
    函数，要么是调用要造的项目里的类，`Order(...)` 就是后者。类的名字在语言里就是它的构造器的名字，
    而模型把构造器记在 `__init__` 这个名字下，于是类的名字找不到任何成员，这条调用干脆没被计数：
    调用方的耦合因此对它要造的那个类只字不提。
    这个类是模块自己声明的，或者是模块 import 进来的；而项目里若有成员带着这个名字，它就不是类的名字
    —— 这次查找先在成员里做过。
    同一语料实测：方法调用从 7 874 条变成 **9 635** 条，模型里的调用从 5 978 条变成 **6 723** 条，
    对类型的引用从 3 942 条变成 **4 995** 条，模型完整度从 96.12% 提到 **96.33%**。
    回归测试 `PythonModuleCallTest`（6 例）。
46. **类从模型不持有的基类继承来的成员不是模型的缺口** —— 项目的类可能派生自标准库或项目外包的类
    （`class Bag(dict)`），而模型持有的是工程，不是库：那个基类的成员不在模型里。前端从前只在类自己的
    成员里找这个名字，于是 `bag.get("a")`（字典的方法 `get`）成了模型不持有的名字，这条调用被记成缺口。
    模型并不缺这个成员：它从来就没有持有那个基类。
    前端现在标出那些祖先模型不持有的类 —— 基类是标准库或项目外包的类，以及直接或间接派生自它们的类。
    这样的类自己没有声明的成员**干脆不计数**：前端说不清基类有没有它，所以不画边，也不把这条引用算成已解析。
    模型完整持有的类不受影响。
    同一语料实测：方法调用从 9 635 条、493 条没解析（94.88%）变成 **9 489 条、347 条**（96.34%），
    属性访问从 15 787 条、662 条没解析（95.81%）变成 **15 543 条、418 条**（97.31%），
    模型的引用从 31 945 条变成 **31 555** 条，而已解析的那部分仍是 30 773 条，
    模型完整度从 96.33% 提到 **97.52%**。
    回归测试 `PythonUnheldAncestorTest`（4 例）。
47. **基类模型不持有的类，有一个模型不持有的祖先** —— 一个类的基类可能指向任何模型都装不下的类，编译扩展里的
    类就是常见的一种：`from lxml import etree` 绑定的那个模块没有自己的文件，而
    `class BaseOxmlElement(etree.ElementBase)` 派生自一个模型装不下的类。前端把基类记成模型的缺口，
    这是对的 —— 模型确实没有那个类。可是派生类继承来的成员也被记成了缺口，而这是错的：模型没有那个
    基类，也就无从缺少它的成员。
    现在，每一个基类模型不持有的类都有了一个模型不持有的祖先 —— 标准库的基类、项目外包的基类与编译扩展里的
    类都一样。这样的类继承来的成员**干脆不计数**：前端说不清基类有没有它们，所以不画边，也不把这条引用
    算成已解析。**基类本身仍然是缺口**：模型没有它，样例说明那个名字立在哪里。
    同一语料实测：方法调用从 9 489 条、347 条没解析（96.34%）变成 **9 370 条、228 条**（97.57%），
    属性访问从 15 543 条、418 条没解析（97.31%）变成 **15 489 条、364 条**（97.65%），
    模型的引用从 31 555 条变成 **31 382** 条，而已解析的那部分仍是 30 773 条，
    模型完整度从 97.52% 提到 **98.06%**。
    回归测试 `PythonUnheldBaseTest`（4 例）。
48. **注解指向的类型不是工程里同名的那个类型** —— 模块用 import 绑住一个名字，而 import 说明这个名字来自哪个
    模块：`from typing import Any` 绑的是标准库里 `Any` 这个类型。前端从前只在工程的类型里找这个名字，
    于是工程里恰好有一个同名的类型时（标准库的 `typing_extensions` 模块就有一个），它就被当成了注解指的
    那个类型。那个参数上的读取与调用于是被算到了那个类的头上，而那个类里根本没有那些成员，
    于是模型被凭空造出了它并没有的缺口。
    现在前端会读注解的 import：注解写的名字若是被另一个模块的 import 绑住的，而那个模块在工程之外，
    那么它指的就不是工程里的类型，那个参数的类型**说不清**。挂在它上面的读取与调用都不计数，
    与「所有者未知」的既有处理一致。不是类型名字的名字（省略号 `...`）什么类型都说不清，前端不管它。
    同一语料实测：方法调用从 9 370 条、228 条没解析（97.57%）变成 **9 318 条、178 条**（98.09%），
    属性访问从 15 489 条、364 条没解析（97.65%）变成 **15 391 条、327 条**（97.88%），
    模型的引用从 31 382 条变成 **31 232** 条，模型完整度从 98.06% 提到 **98.33%**。
    已解析的那部分也少了 63 条：那些读取原先被算到了那个同名的类头上，而接收者本来就不是它。
    回归测试 `PythonForeignAnnotationTest`（2 例）。
49. **调 `__new__` 就是造出那个类的对象** —— Python 有两个构造器：`__new__` 造出对象，`__init__` 初始化它。
    模型把类的构造器记在 `__init__` 这个名字下，而前端在类的成员里找 `__new__` —— 那里没有它，于是
    `cls.__new__(cls)` 被记成了缺口。模型并不缺这次调用：那个类在模型里，而这次调用造的是它的对象。
    现在调 `__new__` 就是造出那个类的对象：这次引用照记、算已解析，那条边落到模型持有的构造器上，
    而那个类也是调用方依赖的类型之一。
    同一语料实测：方法调用从 9 318 条、178 条没解析（98.09%）变成 **9 318 条、166 条**（98.22%）——
    调用还是那么多，其中 12 条解析了 —— 模型里的调用从 6 720 条变成 **6 731** 条，指向类型的引用从
    4 995 条变成 **5 007** 条，模型完整度从 98.33% 提到 **98.37%**。
    回归测试 `PythonConstructorCallTest`（2 例）。
50. **根包里的相对 import 指名它的一个模块** —— 包的路径就是它所在目录的路径，而根包就是分析的根：
    它的路径是空的。前端按 import 上的每个点往上爬一层包，而根包上面没有包，于是路径算出来是空的，
    这个 import 没有指名任何模块。于是作用在项目模块上的调用既不是模型的调用，也不是模型的缺口 ——
    它们从模型里消失了。
    现在根包也是包：它里面的相对 import 指名它的一个模块，那个 import 绑住名字，于是作用在那个模块上的
    调用就是模型的调用。
    同一语料实测（Python 3.15 的 `PIL` 包，当作分析的根来分析，115 个文件）：没解析的方法调用从 268 条
    变成 **35 条**，模型的缺口从 391 条变成 **158 条**。
    回归测试 `PythonRootImportTest`（1 例）。
51. **模块级函数的限定名带着它所在的那个模块** —— 包就是模块所在的目录，而同一个包里的两个模块可能声明
    同名、参数个数也一样的函数：`PIL` 有三十个模块都声明了一个叫 `_save` 的函数。这类函数的限定名
    原先就是它的裸名，于是模型只能装下其中一个 —— 先注册的那个 —— 另一个从模型里消失了。它的函数体
    也没被读过，于是那个函数体里的调用与访问也不在模型里。
    现在模块级函数的限定名带着它所在模块的路径（`PIL.ImageFile::_save(4)`），模型把它们全都装下；
    而没有接收者的调用落到调用方所在模块的那个函数上 —— Python 的模块层先于其他一切。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型里的自由函数从 1 737 条变成
    **1 875** 条，方法调用从 9 318 条变成 **9 537** 条，属性访问从 15 391 条变成 **15 682** 条，
    指向类型的引用从 3 389 条变成 **3 455** 条。
    回归测试 `PythonModuleMemberTest`（6 例）。
52. **模块级全局变量的限定名带着它所在的那个模块** —— 模块的全局变量是包的字段，而它的限定名原先是
    包的名字加上变量的名字：同一个包里的两个模块声明了同名的变量，就共用了一个名字，模型只能装下
    其中一个；模块级变量的名字还会跟同一个包里某个类的名字撞上 —— `typing_extensions` 里既有类
    `Protocol`，又有同名的变量 —— 模型里于是只剩一个实体。读这种变量的函数体干脆没被计数：
    前端分不清它读的是哪一个。
    现在模块级全局变量的限定名带着它所在模块的路径（`typing_extensions::Protocol`），模型把它们
    全都装下，变量的名字也不再跟类的名字撞上。函数体读的是自己所在模块的那个全局变量：
    Python 的模块层先于其他一切，两个声明了同名变量的模块靠模块分得开。
    同一语料实测：模型里的全局变量从 1 894 条变成 **2 228** 条，对全局变量的读取从 2 314 条变成
    **2 576** 条 —— 这一条是只上这一处改动时量的；两处都上时是 **2 700** 条，因为第 51 条放回模型的
    那些函数体也读它们模块里的全局变量。
    回归测试 `PythonModuleMemberTest`（6 例）。
53. **读模块的成员落到模块持有的那个成员上** —— 读取的接收者是工程里的一个模块：`helper.LIMIT` 读的是模块
    `helper` 的全局变量，`helper.Widget` 读的是它的一个类。这次读取是到类型的属性里去找的，而前端
    并不知道接收者是哪个类型，于是这次读取被算成了模型的缺口 —— 或者干脆没被计数。模块的名字跟某个
    类的名字撞上时更糟：`PIL/ImageFile.py` 里声明了类 `ImageFile`，`ImageFile.LOAD_TRUNCATED_IMAGES`
    就被当成了那个类的属性，而那个类并没有声明这个属性。
    现在读模块的全局变量就是读全局数据，读模块的类就是对那个类型的引用。模块赢过同名的类，
    因为 import 把这个名字绑给了模块。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 98.43% 提到
    **98.74%**，缺口从 505 条降到 **408** 条；对全局变量的读取从 2 700 条变成 **2 793** 条，
    指向类型的引用从 3 455 条变成 **3 594** 条，对全局数据的访问从 2 700 条变成 **2 793** 条，
    模型里指向类型的边从 5 106 条变成 **5 157** 条。
    回归测试 `PythonModuleAttributeTest`（4 例）。
54. **读模块层用 import 绑住的名字不是缺口** —— Python 的模块层用赋值、也用 import 绑名字。模型装着赋值
    （包的全局变量）和模块的类，却不装着 import 做的那些绑定：`from . import _imaging as core` 把名字
    `core` 绑住，它绑住的东西可能是模块、可能是类、可能是标准库里的名字，也可能是编译扩展。于是读这种
    名字被算成了模型的缺口，而模型并不缺它：那个名字下面模型没有任何成员，因为它本来就没有。
    现在这种读取不被计数，这跟「类从模型不持有的基类继承来的成员」是同一个判断。模块什么也没绑的名字
    仍然是缺口：模型不持有它。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 98.74% 提到
    **98.84%**，缺口从 408 条降到 **376** 条；属性读取从 15 585 条变成 **15 553** 条，没解析的从
    244 条变成 **212** 条。少掉的那 32 次读取，读的都是模块 `PIL/Image.py` 用
    `from . import _imaging as core` 绑住的那个名字 `core`。
    回归测试 `PythonModuleImportTest`（4 例）。
55. **工程里多个类共用的名字由写下它的模块来定** —— 两个模块可以声明同名的类，`pip` 就在三个
    模块里各声明了一个 `Requirement`。光看名字分不出是哪一个，而前端拿的是它找到的第一个类：
    `pip/_internal/req/constructors.py` 的注解指向了 `pip._internal.resolution.resolvelib.Requirement`，
    而 `Requirement(...)` 建出来的对象上的读取 —— `req.url`、`req.marker`、`req.extras` —— 就到那个类
    的属性里去找，那儿一个也没有。基类也一样：`docx/oxml/text/` 里的类继承的是
    `docx.opc.BaseOxmlElement`，而不是它们写着的 `docx.oxml.BaseOxmlElement`。
    现在写下名字的模块说了算：模块自己声明的那个类，或者 import 把名字绑到的那个模块里的类。限定名也
    说了算：`Image.Image` 是模块 `Image` 里的类 `Image`。说不清是哪个类的名字就不指向任何类：前端不画
    边，也不计数这条引用 —— 错的边比没有边更糟。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 98.84% 提到
    **98.95%**，缺口从 376 条降到 **341** 条；模型里的边从 24 457 条变成 **24 533** 条，新增的 153 条都
    落在 import 指明的那个类上，消失的 77 条原先都落在别的模块的类上。那 41 次不再算缺口的读取和调用，
    落到的正是 import 指明的那个类。
    回归测试 `PythonDuplicateNameTest`（4 例）。
56. **读一个类在运行时才回答的属性，是那个类的一次数据访问** —— 定义了 `__getattr__` 的类对问它的每个
    名字都答得上来：它在运行时持有的属性没有写在源码里，模型里一个也没有。前端到那个类的属性里去找
    这个名字，没找到，于是把这次读取算成了模型的缺口 —— 而模型并不缺它：那个类持有这个属性，只是源码
    没说是哪一个。于是这次读取成了那个类的一次数据访问，跟「读一个用名字写下来的属性」一样处理：模型不为
    它存字段，它不在模型里并不是模型的缺口，而对持有这个数据的类型的依赖依然是真实的。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 98.95% 提到
    **99.00%**，缺口从 341 条降到 **324** 条；属性读取从 15 551 条变成 **15 561** 条，没解析的从
    172 条变成 **155** 条。少掉的那 17 次读取，读的都是 Cython 模块里的一个名字：`lxml` 的编译源码在
    注解里写着那个模块的类型 —— `i: cython.Py_ssize_t` —— 而模块把名字 `cython` 绑到了它在那个模块不在
    时写的替身，一个答得出每个名字的类。
    回归测试 `PythonDynamicAttributeClassTest`（3 例）。
57. **注解指着外面模块的一个类型，就不指着工程的任何类型** —— 模块用 import 绑名字，import 说明
    这个名字来自哪个模块：`from typing import Any` 绑住的是标准库里一个类型的名字，而模型不持有
    它。工程里有一个同名的类 —— 标准库的 `typing_extensions` 就有一个 —— 不能被当成了注解指着的那个
    类型。属性、全局变量和签名的类型，就是注解指着的那个类型，或者没有。工程的模块也可能用它安装
    时的名字被 import —— 工程就是 `pip` 这个包时，`from pip._internal.req import Order` 指的是工程的
    模块 `_internal.req` —— 这样的模块是工程的模块，不是外面的模块。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.00% 提到
    **99.15%**，缺口从 324 条降到 **272** 条；模型的引用从 32 340 条变成 **31 839** 条，指向类型的
    引用从 3 589 条变成 **3 145** 条，属性读取从 15 561 条变成 **15 532** 条、没解析的从 155 条变成
    **131** 条，方法调用从 9 579 条变成 **9 551** 条、没解析的从 152 条变成 **124** 条。模型里的边从
    24 533 条变成 **24 173** 条：指向工程里那些顶着标准库类型名字的类的 360 条边消失了，没有新边。
    回归测试 `PythonForeignAnnotationTypeTest`（5 例）。
58. **一个包里的两个同名类就是两个类** —— Python 的包就是一个目录，而它的两个模块可以声明同名的
    类：包的名字分不出它们，模块的名字分得出。名字被包里不止一个类占着的类，用它声明所在的模块命名 ——
    `PIL.BlpImagePlugin.Format` 和 `PIL.FtexImagePlugin.Format` —— 而包里独一份的类还是它原来的名字。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：工程声明了 1 489 个类，其中 10 个在
    自己的包里不是独一份，于是模型里只有 1 479 个类，而那一个类的度量是两者的和 —— `PIL.Format` 装着两个
    类的三个属性，`rich.Stack` 装着帧的栈的两个成员和回溯的栈的八个属性。现在模型里装着 1 489 个类，边落到
    代码指的类上，缺口从 272 条变成 273 条：新出现的那一条是诚实的，因为模型现在知道列表的元素是回溯里的
    那个类，而那个类没有 `append` 这个成员。
    回归测试 `PythonCollidingClassTest`（4 例）。
59. **typing 指名的容器是容器，不是它装着的东西的类型** —— Python 写容器有两种写法：
    `list[Order]` 指语言自带的列表，`List[Order]` 通过 `typing` 指同一个列表。前端认得前一种，
    认不得后一种：它把方括号里的东西当成了注解的类型，于是装着列表的变量被当成了一个订单对象，
    容器的成员就去那个对象里找。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：16 次读取和调用是这种缺口 ——
    12 次调用、4 次读取 —— 而且全在 vendored 了 `rich` 的 `pip` 这个包里，`rich/table.py` 的表格的
    `append` 就在其中。模型完整度从 99.14% 提到 99.19%，缺口从 273 条降到 257 条，指向那些注解只当作
    容器元素提到的类的 48 条边也消失了。
    typing 的名字只有来自 typing 时才是容器的名字：工程自己声明了一个叫 `List` 的类、又没有从
    typing import 它，说的是另一件事。
    回归测试 `PythonTypingContainerTest`（3 例）。
60. **通过 super 读祖先的成员，就是读那个成员** —— `super().label` 读的是祖先的一个成员，
    而源码并没有点名那个祖先，所以名字要到祖先的成员里去找。property 是类的成员而不是它的属性，
    而前端只在属性里找，于是每一次这样的读取都是模型的缺口。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：语料里有 32 次通过 `super`
    读祖先的读取，32 次全是缺口 —— `platformdirs` 的基类的 `user_data_dir` 就在其中。模型完整度
    从 99.19% 提到 99.29%，缺口从 257 条降到 225 条，而模型里的每一条边都没动：成员不是数据，
    所以读一个 property 不是对数据的访问。
    回归测试 `PythonSuperAccessTest`（3 例）。
61. **模块的别名是写下它的那个模块的别名** —— `CT = TypeVar('CT')` 把 `CT` 这个名字绑在写下它的那个模块上，
    而前端把工程的别名放在一张表里，取的是同名的第一个：一个包的模块的别名被当成了另一个包的模块的别名。
    import 把名字绑到的那个模块，或者写下名字的模块自己，说明它是哪个别名；工程的任何模块都没有绑上别名的名字，
    就不指向任何别名。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.29% 提到 99.38%，
    缺口从 225 条降到 198 条，新长出来的 5 条缺口就是下一条解释的那几条。
    回归测试 `PythonAliasScopeTest`（2 例）。
62. **工程的泛型说的是工程的那个类** —— `ResolutionImpossible[Requirement, Candidate]` 说的是类
    `ResolutionImpossible`，不是它第一个实参的类型，而前端把方括号里的东西当成了注解的类型：那个变量手里
    拿着的是一件类型变量的对象，类里的成员就到它里面去找。括号前面的名字就是那个类 —— 模块自己声明了同名的类，
    或者 import 把名字绑到了工程内一个模块的类。typing 的名字仍然说它们说的：`Optional[Order]` 说的是那个订单，
    `List[Order]` 说的是那个列表。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.38% 提到 99.41%，
    缺口从 198 条降到 186 条，新长出来的边到的是代码指着的那个类。
    回归测试 `PythonGenericClassTest`（3 例）。
63. **import 绑到工程之外的模块上的名字，不指着工程的任何类** ——
    `from io import BytesIO` 把名字绑到标准库的一个类上，`RT = TypeVar("RT")` 把它绑到一个类型变量上。
    而前端拿的是工程里唯一那个同名的类，于是那个对象就成了那个类的对象：标准库那个类的成员被到
    工程的类里去找，找不到，就被算成了模型的缺口。名字指的是 import 绑给它的那个东西，而工程里
    同名的那个类是另一个类。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.41% 提到 99.47%，
    缺口从 186 条降到 168 条，消失的 213 条边到的都是错的类。
    回归测试 `PythonForeignNameTest`（4 例）。
64. **带模块前缀的名字只有指着工程的一个模块时，才指着工程的类** ——
    `httplib.HTTPSConnection` 说明这个类来自哪个模块，而把名字绑住的 import 说明那个模块是哪一个。
    可模块的名字不是模块：`from .compat import httplib` 绑住的是名字 "httplib"，而持有这个名字的
    模块说明这个名字是什么 —— 这里就是标准库的模块 `http.client`。前端却把这个名字的路径当成了
    模块的路径，于是在它下面找到了工程里同名的那个类：`distlib` 那个类被做成了派生自它自己，
    而它从标准库那个类继承来的成员被算成了模型的缺口。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.47% 提到 99.50%，
    缺口从 168 条降到 156 条，没有新缺口，也没有边消失。
    回归测试 `PythonQualifierNameTest`（4 例）。
65. **mixin 读到的成员，可能是它的派生类的祖先的成员** ——
    mixin 不点任何基类：`class HtmlMixin` 自己立着，而用它的类还点了另一个基类：
    `class HtmlElement(HtmlMixin, etree.ElementBase)`。mixin 在接收者上读到的成员是那个基类的
    成员，而前端只在 mixin 自己的成员里找它们，没找到，于是把这次访问算成了模型的缺口。模型持有
    的是工程，不是那个编译扩展：基类和成员两样它都不缺。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.50% 提到 99.58%，
    缺口从 156 条降到 131 条，没有新缺口，也没有边消失。
    回归测试 `PythonMixinAncestorTest`（5 例）。
66. **相对 import 只有在工程确实持有那个模块时，才指着工程的一个模块** ——
    相对 import 指的是文件所在包里的一个模块，而那个包是工程的一部分 —— 可包里也可能有根本不是源码的
    模块：包的编译扩展。`from ._imagingft import Font` 说的是扩展 `PIL._imagingft` 的类，而前端却把这个
    名字当成了工程里同名的那个类：`PIL/ImageDraw2.py` 的类 `Font`。注解声明的那个属性于是拿到了那个类型，
    在它上面读到的成员被算成了模型的缺口 —— 而模型不持有那个扩展的任何成员。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.58% 提到 99.62%，
    缺口从 131 条降到 120 条，没有新缺口，那条错的边也消失了。
    回归测试 `PythonRelativeImportTest`（4 例）。
67. **拿着链式调用结果的变量，拿的是链上最后一次调用返回的东西** ——
    `get_default_environment().get_distribution(name)` 拿的是 `get_distribution` 返回的东西，而不是
    `get_default_environment` 返回的东西。前端却取了第一个括号前面的名字去问它返回什么，于是那个变量
    拿到了最后一次调用的接收者的类型，而在它上面读到的成员被算成了模型的缺口 —— 而模型持有链上最后
    一次调用返回的那个类型。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.62% 提到 99.64%，
    缺口从 120 条降到 112 条，没有新缺口，也没有边消失。
    回归测试 `PythonCallChainTypeTest`（3 例）。
68. **调用语言自己写的属性，不是模型的缺口** ——
    `self.__class__(...)` 造一个接收者的类的对象，`self.__getattribute__("name")` 按语言的办法读一个属性。
    前端到类的成员里去找那个名字，没找到，就把这次调用算成了缺口 —— 而项目两个都没写，模型也不持有
    它们的任何成员。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.64% 提到 99.66%，
    缺口从 112 条降到 107 条，没有新缺口，也没有边消失；四次调用接收者的类时，到达的是那个类的构造器。
    回归测试 `PythonBuiltinCallTest`（3 例）。
69. **限定名只有当限定部分指着工程的模块时，才指着工程的类** ——
    `typing.TypeVar` 是标准库里类型变量的工厂，而工程里同名的那个类 —— 后备实现
    `typing_extensions.TypeVar` —— 是另一个类。前端在限定部分下面找不到工程的模块时回退到了简单名，
    于是写在类型变量上的那些写入、作用在标准库那个类的对象上的那些调用都被算成了模型的缺口 ——
    而模型既不持有那个类型变量，也不持有标准库的那个类。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.66% 提到 99.73%，
    缺口从 107 条降到 84 条，没有新缺口；消失 58 条错边，没有新边。
    回归测试 `PythonForeignQualifierTest`（3 例）。
70. **在工程的类上调用的构造器，到达那个类的构造器** ——
    `Marker.__new__(Marker)` 造一个标记类的对象，而模型以 `__init__` 这个名字持有那个类的构造器。
    前端到类的成员里去找那个名字，没找到，就把这次调用算成了缺口。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：`packaging` 的那条缺口没了；
    本轮把这一处修法和下一处一起测了，模型完整度从 99.73% 提到 99.77%，缺口从 84 条降到 73 条，
    没有新缺口，也没有边消失。
    回归测试 `PythonConstructorOnClassTest`（2 例）。
71. **模块用 import 绑住的名字，说的就是 import 绑住的东西** ——
    `from .wait import wait_for_read` 把名字 `wait_for_read` 绑到模块 `wait` 声明的那个函数上，
    于是 `util.wait_for_read(socket)` 这次调用到达的就是那个函数。import 指名的是工程之外的模块时，
    它绑住的名字说的是模型不持有其任何成员的东西，于是那次调用根本不是对模型的调用。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：十次调用不再是模型的缺口 ——
    本轮把这一处修法和上一处一起测了，模型完整度从 99.73% 提到 99.77%，缺口从 84 条降到 73 条，
    没有新缺口，也没有边消失。
    回归测试 `PythonModuleReexportTest`（2 例）。
72. **继承有两条路都到达的成员，是一个成员而不是两个** ——
    `class Cmd(Left, Right)` 到达的是 `Left` 的基类的成员和 `Right` 的基类的成员，而那两个基类
    共用一个时就是同一个基类。前端对每一条路各收集了一次那个成员，于是那次调用落在了两个同名的
    成员上：它没法和另一个调用区分开，就被算成了模型的缺口 —— 而模型持有那个成员。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.77% 提到 99.81%，
    缺口从 73 条降到 60 条，没有新缺口；那个基类成员的 5 次调用没了，而它们现在到达那个基类。
    回归测试 `PythonDiamondInheritanceTest`（2 例）。
73. **调用类在运行期才回答的名字，不是模型的缺口** ——
    定义了 `__getattr__` 的类会回答问它的每一个名字，而模型不持有它的任何成员。这种名字的读取
    本来就不算缺口，而这种名字的调用却是。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：那个发行版上的 3 次调用没了；
    这次引用被计数、被算作已解析，也不画边 —— 前端说不出这个类回答的是哪个成员。
    回归测试 `PythonDynamicCallTest`（2 例）。
74. **typing 的容器说的是标准库的容器，不是它元素的类型** ——
    `List[Order]` 说的是标准库的列表，`Iterable[Order]` 说的是它的可迭代对象。类型实参前面的名字
    不指着工程的任何类，而元素类型是容器装着的东西，不是那个对象的类型。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：模型完整度从 99.77% 提到 99.81%，
    缺口从 73 条降到 60 条，没有新缺口；那个容器上的 2 次调用没了，而那 107 条指向注解当作容器元素
    指出的类的引用不再计数 —— 和 `List[Order]` 的元素本来就不计数一样。
    回归测试 `PythonTypingAbstractTest`（2 例）。
75. **类型实参前面的名字，说的是 import 绑给它的那个类** ——
    `from shop.models import Order as Purchase` 把名字 `Purchase` 绑到类 `Order`，而
    `Purchase[Line]` 说的就是那个类。前端按简单名去找那个名字，没找到工程里同名的类，于是把类型
    实参当成了类型。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：解析器上的那次调用没了，
    而它到达了 import 指名的那个类所声明的成员。
    回归测试 `PythonAliasedGenericTest`（2 例）。
76. **调用的接收者可以是另一个调用的结果** ——
    `Auth()(request)` 调用的是 `Auth` 那个调用造出来的对象，而在它上面被调用的成员是语言写在每个
    对象上的那个，`__call__`。那个值拿的是它返回的东西。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：request 上的 2 次调用没了，
    而它们到达了 request 的那个成员。
    回归测试 `PythonCallOfCallTest`（2 例）。
77. **方法里叫 "cls" 的那个参数，顶掉了那个类** ——
    `def register(self, cls: type[VersionControl])` 把一个类拿在 "cls" 里，
    而 "cls.name" 读的是那个类的成员。前端把 "cls" 当成了持有这个方法的类，在它里面
    找那个成员，没找到，于是把这次读取算成了模型的缺口。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：读类名的那
    3 次读取没了，而它们到达了参数那个类的成员。
    回归测试 `PythonClsParameterTest`（3 例）。
78. **import 绑到工程内模块的某个值上的名字，不是工程的类** ——
    `from shop.tokens import Token` 把名字 "Token" 绑到模块以这个名字持有的值上，
    而那个值是一个对象，不是一个类。前端到工程的类里去找那个名字，拿走了唯一同名的那个
    类，于是值上被读的成员就到错的类里去找了。
    前端现在沿着 import 找到那个值，读出它拿着的类型：值的注解说明它是什么，值本身也
    可能说明它。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：值的成员的那
    5 次读取没了，通向同名类的错边也跟着没了。
    回归测试 `PythonImportedValueTest`（3 例）。
79. **调用链的第一环可以是成员自己的接收者** ——
    `self.add_paragraph().add_run()` 从成员自己的接收者开始：那个接收者的类就是
    链上那个类型，链从那里继续走。前端把链的接收者读成了一个调用，去问它返回什么，
    于是结果上被调用的成员就到错的类里去找了。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：在段落返回的
    run 上的那次调用没了，而它到达了链返回的那个类的成员。
    回归测试 `PythonChainReceiverTest`（2 例）。
80. **构造器只有在把参数交给属性的时候，才把参数交给属性** ——
    `self.image = Image.core.display(mode, size)` 拿的是编译扩展的一份绘图，
    参数 "image" 对它什么也没说。前端把参数的类型当成了属性的类型，于是属性上
    被调用的成员就到参数的类里去找，没找到。
    前端现在读构造器写的那个值了：可能是参数的值 —— 一个名字，或者名字之间的
    选择 —— 描述了那个属性；而是调用、是属性的读取、是字面量的值，给属性的是
    别的东西，属性就没有类型。构造器把参数交给哪个属性，参数就描述哪个属性，
    不管那个属性叫什么名字。
    同一个属性两次不同的写不一致时，它就没有类型，和 JavaScript 里两次赋值
    不一致时一样。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：那十三次
    这种缺口没了，没有新出现，模型多了 351 条边。
    回归测试 `PythonConstructorValueTest`（6 例）。
81. **变量的类型没有被 `isinstance` 检查收窄** ——
    `if not isinstance(adapter, CacheControlAdapter): return` 之后那个 adapter
    还是一个 `CacheControlAdapter`，检查之后读的成员就是那个类持有的成员。前端
    不收窄：变量的类型就是赋值给它的那个类型，检查点名的那些属性到那个类里去找。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：`pip` 那个
    包里有五次读取是这种缺口，而模型持有它们读的那些属性。
    这一条已修：前端把变量的类型收窄成检查点名的那个类 —— 在检查的函数体里，在
    离开函数的那个检查之后的代码里，以及在一串检查的 `else` 里，那里用的是注解
    减去那些检查之后剩下的类型。检查点名的那个名字可能由一个 import 绑到工程的
    某个类上，前端就沿着 import 找到那个类。
    同一份语料再测一遍：整个 site-packages 的缺口从 38 条降到 **29** 条，`pip` 那
    个包单独的缺口从 24 条降到 **12** 条，两边都没有新出现。
    回归测试是 `PythonGuardNarrowingTest`（6 例）。
82. **`hasattr` 检查说对象有的那个属性，被当成了模型的缺口** ——
    `if hasattr(im, 'toUtf8'): im.toUtf8()` 说的是对象在运行期有这个属性，不管它
    是什么类型。前端到注解先说的那个类里去找那个成员，没找到，这次调用就被算成了
    模型的缺口。
    同一语料实测（Python 3.15 的 `site-packages` 目录，626 个模块）：有一次调用是
    这种缺口，就是 `PIL` 在它拿到的图像上调的 `toUtf8`。
    这一条已修：检查说出这个属性在运行期是有的，于是引用被数出来并算作已解析，
    但不画边 —— 前端说不清这个对象答的是哪个成员，而错边比没有边更糟。
    回归测试是 `PythonGuardNarrowingTest`（6 例）。
83. **当工程本身就是那个包的时候，import 点名的那个模块没有找到** ——
    import `from pip._vendor.resolvelib import Resolver as RLResolver` 点名的是
    "工程根本身就是 `pip` 这个包"时候的 "_vendor.resolvelib" 模块，而前端是按
    import 的路径去找那个模块的。同一个 import 在整个 site-packages 的范围里解析
    了，在 `pip` 那一个包的范围里却没有。
    同一语料当成一个包来看（Python 3.15 的 `site-packages` 目录里的 `pip` 包）：
    有一次调用是这种缺口，就是 `pip` 在它内置的那份 resolvelib 的 resolver 上调的
    `resolve`。
    这一条已修：import 的路径以之结尾的最长的工程路径就是它点名的模块，跟在别处
    一样。回归测试是 `PythonGuardNarrowingTest`（6 例）。

84. **类体里带条件声明的那个成员，不是这个类的成员** ——
    类体可以把成员放在条件下面 —— "if sys.version_info < (3, 11):" 说的是这个
    成员*什么时候*在，而不是它*在不在*。前端把类体的语句照原样读，于是那个成员
    不在模型里，对它的调用就被算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 次调用是这种
    缺口，`typing_extensions` 这个 typing 的扩展在它自己上调的
    `_check_single_param`。
    这一条已修：前端读带条件的类体，被 `if`、`for`、`while`、`with` 或 `try`
    挡着的成员属于这个类。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
85. **工程写在某个对象上的那个属性，不在那个对象的类上** ——
    Python 在代码写它的时候就把属性造出来了：`sess.cache_controller =
    adapter.controller` 在运行期给了 session 的那个类一个叫 "cache_controller"
    的属性，而那个类照样持有它。前端到那个对象的类里去找这个属性，没找到，这次
    访问就被算成了模型的缺口 —— 而模型并不缺它：这个类持有这个属性，因为工程
    写了它。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：3 次访问是这种
    缺口，下载器在它发请求用的 session 上读的两次 `cache_controller`，以及缓存的
    适配器写在响应上的 `from_cache`。
    这一条已修：把属性写在工程的一个类型上的对象上，就给了这个类型那个属性；
    而且写先于读接上，立在工程另一个成员里的读取也能找到写造出来的那个属性。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
86. **循环绑定的那个字面量名字，没有说出写的是哪个属性** ——
    Python 可以写一个源码没有拼出来的属性：`setattr(self, name, value)` 写的是
    那个名字所代表的属性；而循环把这个名字绑到字面量上时，源码把那些名字写下
    来了：`for name, default in [("spaces", " "), ("tabs", "\t")]:`。前端没有读
    函数体里的循环，于是那个属性不在模型里，对它的读取就被算成了模型的缺口 ——
    而模型并不缺它：这个类持有这个属性，因为那个循环写了它。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：2 次读取是这种
    缺口，`pygments` 这个高亮器的空格过滤器在它自己上读的两次 `spaces`。
    这一条已修：前端在走一个函数体之前先读它里面的循环，而一个被循环绑到字面量
    上的名字点出那个字面量所代表的每一个属性。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
87. **调用的链条没有接着调用往后走** ——
    一个调用的后面可以跟着它的结果的属性：`finder.find_best_candidate("pip").
    best_candidate` 拿的是结果的 "best_candidate" 属性所拿的东西，而不是调用
    返回的东西。前端取了括号前面的名字，问了那个调用返回什么，然后把那个类型
    给了这个变量 —— 于是调用后面那个属性的读取被放到了错的类里去找，它的缺席就
    被算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 次读取是这种
    缺口，`pip` 那个版本检查在包的查找器找到的候选上读的 `version`。
    这一条已修：链条接着调用往后走；链条结束在一个类并不持有的属性上时，保留
    调用的类型。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
88. **函数体里那个 import 没有被读** ——
    函数里面的 import 在那个函数体里绑定一个名字：`from . import Image` 把
    "Image" 这个名字绑到 `PIL.Image` 这个模块上，而它不是同名的那个类。前端
    只读模块自己的 import，于是那个名字是在模块和工程的类里找的 —— 找到的是
    `Image` 这个类而不是那个模块，于是读那个模块的成员就被算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 次读取是这种
    缺口，`PIL` 的图像过滤器在图像那个模块上读的 `Resampling`。
    这一条已修：前端读一个成员的函数体里的 import，而它们绑定的名字先在那里
    找 —— 函数体里的 import 在函数体里绑定名字，模块里的 import 在模块里绑定
    名字。
    回归测试是 `PythonLocalScopeTest`（3 例）。
89. **类的元类不是这个类的基类** ——
    一个类可以点名造它的那个元类，而在 Python 的类型系统里元类是类的基类：
    `issubclass(Foo, Meta)` 是真的。前端不知道那个元类，于是元类的方法写在类上
    的那些属性不在模型里，对它们的读取就被算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：2 次读取是这种
    缺口，`pygments` 的词法器在它自己上读的两次 `_tokens`。
    这一条已修：前端读一个类点名的那个元类，并把它作为那个类的基类持有，于是
    元类的方法写在类上的那些属性就通过它找到了。别的工程的元类不在模型里，而
    前端不因为它就认为这个类的实例是不知道的：元类持有的是类对象的成员，而不
    是它的实例的成员。
    回归测试是 `PythonLocalScopeTest`（3 例）。
90. **指着语言里那个类的基类不被认识** ——
    一个模块可以绑定一个语言里的类：`UnpackValueError = ValueError` 把那个
    名字绑到语言的异常上，而从那个别名派生的类从它派生。前端在工程的类里找
    那个名字，没有找到，于是把那个基类算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 条继承
    引用是这种缺口，`msgpack` 的那些异常里的 `UnpackValueError`。
    这一条已修：前端顺着模块绑定的那个名字走，而一个指着语言里那个类的基类
    既不被计数，也不被记成缺口。
    回归测试是 `PythonForeignBaseTest`（5 例）。
91. **由别的模块的工厂造出来的基类不被认识** ——
    基类可以由一次调用造出来：`namedtuple("Row", "name count")` 是那次调用
    返回的类。前端在工程的类里找那个基类，没有找到，于是把它算成了模型的
    缺口 —— 而那个类来自一个不在工程里的模块。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：2 条继承
    引用是这种缺口，`msgpack` 的 `namedtuple('ExtType', 'code data')` 与
    `urllib3` 的 `typing.NamedTuple('Url', ...)`。
    这一条已修：被调用者说的是那个类从哪里来，而别的模块的被调用者造出的是
    那个模块的类。
    回归测试是 `PythonForeignBaseTest`（5 例）。
92. **别的模块里那个类的元类不被认识** ——
    一个类的元类也是类：`type(X)` 是那个类 X 的元类。前端在工程的类里找
    那个基类，没有找到，于是把它算成了模型的缺口。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 条继承
    引用是这种缺口，`typing_extensions` 的 `type(typing.Protocol)`。
    这一条已修：别的模块里那个类的元类是别的模块里的一个类，于是这个基类在
    前端去找之前就知道了它在工程之外。
    回归测试是 `PythonForeignBaseTest`（5 例）。
93. **守卫给的那个对象的类型不是被写进属性的那个值的类型** ——
    守卫说出它测试的那个对象是什么：`isinstance(image, Dib)` 说出那个图像是
    一张位图。前端在构造器的参数里找属性的类型，而那个参数可能拿着不止
    一种类型 —— `image: Image.Image | Dib` 是一个图像或者一张位图，而前端
    取了第一个。于是只有位图才有的那个成员的调用被算成了模型的缺口，而模型
    并不缺它：属性拿着那个值拿着的东西。
    在 Python 3.15 的 `site-packages` 目录（626 个模块）上实测：1 次调用是
    这种缺口，`PIL` 的图像窗口在它的图像上调的 `draw`。
    这一条已修：守卫给的那个对象的类型就是被写进属性的那个值的类型，而守卫
    在两条分支一致的时候到达 "if" 之后的代码 —— "if" 的函数体给那个名字一个
    收窄类型的值，而 "else" 给它那个收窄的类型。
    回归测试是 `PythonNarrowedWriteTest`（3 例）。
94. **没有接收者的调用落到了某个类的方法上** ——
    在 Python 里，没有接收者的名字到达的是模块层：类的方法需要它的接收者，而语言的
    内建又常常和工程里某个方法同名。前端在工程的成员里找那个名字，把所有带这个名字
    的成员都当候选，其中就有类的方法。
    在 Python 3.15 的标准库（1384 个模块）上实测：2056 条错边没了 —— `__hello__` 的
    `main(0)` 落到了 `TracebackException` 的方法 `print` 上，`_osx_support` 的
    调用落到了 `POP3` 的方法 `list` 上 —— 新增 226 条对边，都是建在另一个调用的
    结果上的调用。
    这一条已修：没有接收者的调用到达的是 Python 的模块层，而建在另一个调用的结果上
    的调用，它的接收者被留着并且被顺着走。
    回归测试是 `PythonReceiverScopeTest`（6 例）。
95. **一个模块的别名被当成了另一个模块的名字** ——
    一个模块可以把一个名字绑到一个类型上，前端找类型时会顺着那个名字走。当写下那个
    名字的模块不知道时，它到名字所在的那个包的各个模块里去找，而 Python 顶层的所有
    模块都共用 `_root` 这个包。
    在 Python 3.15 的标准库（1384 个模块）上实测：`cmd.py` 和 `pdb.py` 里的局部
    `a` 成了 `poplib.py` 的类 `POP3`，13 条缺口没了，新增 17 条继承边。
    这一条已修：绑定那个名字的模块说出那个名字是什么，而模块没有绑定的名字什么也
    不是。
    回归测试是 `PythonReceiverScopeTest`（6 例）。
96. **星号导入被当成了名字 `*` 去找** ——
    `from posix import *` 绑定的是模块 `posix` 的全部名字，而事实提取器把这个导入
    记成了名字 `*` 的导入。前端到模块里找代码写的那个名字，没有找到，于是把那次
    调用算成了模型的缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：80 个模块有这样的导入，缺口从
    1548 条降到 390 条。
    这一条已修：星号导入绑定的是它所指模块的全部名字，而工程之外的模块把那个名字
    绑到模型拿不出成员的东西上 —— 这条原则和别的模块的基类一样。
    回归测试是 `PythonReceiverScopeTest`（6 例）。
97. **带模块前缀的名字落到了带着最后一段那段文字的类上** ——
    一个名字可能把它来自的模块写在前面，而前端是按最后一段的简单名在工程的类型里
    找那个类的。于是 `io.BytesIO` —— C 模块 `_io` 的那个类 —— 落到了模块 `_pyio`
    的类 `BytesIO` 上，也就是另一个模块的纯 Python 实现。
    在 Python 3.15 的标准库（1384 个模块）上实测：78 条错边没了，新增 1 条对边 ——
    `zipfile._path` 的类 `Path` 的 `root` 的读取。
    这一条已修：那个名字顺着它所指模块解析 —— 那个模块声明的类，或者那个模块导入
    并转手出去的类 —— 而根本不是类型名的名字什么类型也不指。
    回归测试是 `PythonReceiverScopeTest`（6 例）。
98. **绑定一个名字的第一个导入被当成了真正拿着它的那个** ——
    一个模块可以用两个导入绑同一个名字，而运行的时候拿着它的是最后一个。前端取的
    是第一个：标准库的模块 `warnings` 先导入 warnings 的纯 Python 实现，之后再导入
    C 那个，于是对 `warnings.warn` 的每一次调用都连到了纯 Python 的那个上，那是另一
    个函数。
    在 Python 3.15 的标准库（1384 个模块）上实测：110 条错边没了，新增 6 条对边。
    这一条已修：绑定那个名字的最后一个导入才是拿着它的那个。
    回归测试是 `PythonReceiverScopeTest`（6 例）。
99. **用槽声明属性的类一个属性也没有** ——
    类可以用 `__slots__` 声明自己的属性，而槽里的那些名字就是它持有的属性。事实
    抽取器把这条赋值记成了类上一个叫 `__slots__` 的属性，槽里的名字不是任何类的
    属性，于是每一次读槽的读取都是模型里的一个缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：34 条属性缺口没了，仅 `uuid.py`
    一个文件就少了 31 条。
    这一条已修：类的槽就是它持有的属性，而解释器自己加的那两个槽不是这个类的属性。
    回归测试是 `PythonBaseScopeTest`（8 例）。
100. **星号导入绑定的基类按简单名去找了** ——
    星号导入绑定它所指模块的每个名字，而一个这样的名字所指的基类就是那个模块的
    类。前端在工程的类里找那个名字，没有找到，于是把这条基类记成了模型里的一个
    缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：5 条缺口没了，2 条错边没了 ——
    `tracemalloc.py` 的类 `_Traces` 与类 `Traceback` 的继承落到了另一个模块的类
    `Sequence` 上。
    这一条已修：基类就是星号导入所指模块的类，而工程之外的模块的类不是工程的类。
    回归测试是 `PythonBaseScopeTest`（8 例）。
101. **带着模块前缀写的基类什么类也没落到** ——
    一个名字可能把它来自的模块写在前面，而它指的是那个模块的类：那个模块声明的
    类，那个模块导入并转手出去的类，或者那个模块用另一个名字绑定的类。
    在 Python 3.15 的标准库（1384 个模块）上实测：26 条缺口没了，新增 5 条对边。
    这一条已修：那个名字顺着它所指模块解析，而工程之外的模块的类不是工程的类。
    回归测试是 `PythonBaseScopeTest`（8 例）。
102. **mixin 留给使用它的类的成员被当成了模型里的缺口** ——
    类可以从它点名的基类那里得到一个成员，而使用 mixin 的那个类还点名了另一个
    基类。前端在读它的类里、在从它派生的类里找那个成员，却不在那些类另外点名的
    那个基类里找。
    在 Python 3.15 的标准库（1384 个模块）上实测：71 条缺口没了 —— 45 条属性读取
    与 26 条调用。
    这一条已修：一个类的成员是它声明的成员加上它的基类声明的成员。
    回归测试是 `PythonBaseScopeTest`（8 例）。
103. **八种语言的异常不算语言的异常** ——
    前端手里那份语言的异常清单是旧版本的，`IndexError`、`KeyboardInterrupt`、
    `SystemExit`、`GeneratorExit`、`EncodingWarning`、`ImportCycleError`、
    `PythonFinalizationError` 与 `WindowsError` 都不在里面。从它们之一继承的类
    继承的是一个任何工程的模型都装不下的类型，而前端把这条基类记成了缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：`calendar.py` 的类
    `IllegalMonthError` 的那条缺口没了。
    这一条已修：清单里每一个语言的异常都在。
    回归测试是 `PythonBaseScopeTest`（8 例）。
104. **指向一个类的别名的限定名什么类也没落到** ——
    模块可以把自己的一个名字绑到它自己的一个类上，而那个名字就是那个类的另一个
    名字。前端在工程的类里找这个限定名指的那个类，没有找到。
    在 Python 3.15 的标准库（1384 个模块）上实测：`futures._PyFuture` 的那条缺口
    没了，新增 16 条对边。
    这一条已修：那个限定名顺着它所指模块解析，而那个模块可以用另一个名字绑到
    这个工程的类上。
    回归测试是 `PythonBaseScopeTest`（8 例）。
105. **一个模块用好几个类绑定的名字被当成了其中一个** ——
    模块可以在平台决定的那个分支上把一个名字绑到一个类，而前端取了它找到的第一个，
    于是模型把代码连到了一个在分析所用平台上根本不会跑的类上。
    在 Python 3.15 的标准库（1384 个模块）上实测：10 条错边没了 —— macOS 的选择器、
    Windows 的事件循环策略，以及 `imaplib.py` 里两个分支各绑一个类的那个名字。
    这一条已修：一个模块用好几个类绑定的名字什么类也不指，而前端不能随手挑一个。
    回归测试是 `PythonBaseScopeTest`（8 例）。
106. **导入绑定的那个名字被当成了它写出来的那个名字** ——
    导入可以把一个名字绑到另一个名字上：`from email import
    _header_value_parser as parser` 把名字 `parser` 绑到模块 `email` 的名字
    `_header_value_parser` 上，`import parser_mod as parser` 把名字 `parser` 绑到
    模块 `parser_mod` 上。前端按写出来的那个名字去找，于是那个名字指的成员没找到，
    调用哪儿也没到。
    接收者的模块也只由导入给出：接收者的其余部分是那个模块的成员，整个接收者的
    路径不能当成路径去查 —— `sys.platform` 指的是模块 `sys` 的成员 `platform`，
    而不是工程里的模块 `platform`。
    在 Python 3.15 的标准库（1384 个模块）上实测：30 条缺口没了 ——
    `email/headerregistry.py` 里的 13 处调用、6 个模块里 11 处
    `sys.platform.startswith(...)` 的调用，以及 3 个模块里 6 处 `timezone.utc`
    的读取 —— 新增 115 条对边。
    这一条已修：导入绑定的那个名字指的是导入给它的那个名字，而调用的接收者先指一个
    模块，再指那个模块的成员。
    回归测试是 `PythonImportAliasTest`（7 例）。
107. **模块可以给自己的类一个属性，而那个属性不在模型里** ——
    模块可以写 `IPv4Address._constants = _IPv4Constants`，从那一刻起属性
    `_constants` 就属于类 `IPv4Address`。事实提取器没有读这条赋值，于是每一次
    `self._constants` 的读取都是模型里的缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：16 条属性缺口没了 ——
    `ipaddress.py` 里那些 `self._constants` 的读取 —— 新增 33 条对边。
    这一条已修：模块的赋值把属性给它自己的类，而赋值的那个值说的是属性装着什么。
    仍然留着：基类的方法读的是派生类的属性 —— 类 `_BaseAddress` 读
    `self._constants`，而声明这个属性的是类 `IPv4Address` —— 模型读的是基类的
    属性，于是 `ipaddress.py` 里 `self._constants._private_networks_exceptions`
    的读取是模型里的缺口。
    回归测试是 `PythonImportAliasTest`（7 例）。
108. **模型没有持有的祖先的成员被当成了模型里的缺口** ——
    `super().minimum_version` 读的是基类的成员，而那个基类是模型没有持有的 ——
    标准库的编译扩展。模型并没有漏掉那个成员，可那次读取还是被当成了缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：17 条缺口没了 ——
    `ssl.py` 里的 14 条、`socket.py` 里的 2 条，以及
    `importlib/metadata/_collections.py` 里的一条。
    这一条已修：模型没有持有的祖先的类把那个名字留给那个祖先，于是那个名字不被
    当成缺口 —— 与别的模块的基类（D96）和类从模型没有持有的基类继承来的成员
    （D99）是同一条原则。
    回归测试是 `PythonImportAliasTest`（7 例）。
109. **模块在运行期把另一个模块的名字抄到自己身上，而模型看不见** ——
    模块 `multiprocessing` 写的是
    `globals().update((name, getattr(context._default_context, name)) for name in __all__)`，
    于是模块的名字 `Process` 在运行期是模块 `multiprocessing/context.py` 的类
    `DefaultContext` 的属性 `Process`。模型拿着模块的赋值，却拿不到它抄过来的那些
    名字：这个对象的方法找到了，而那些拿着类的属性没有找到，于是对那个名字的
    调用哪儿也没到。
    在 Python 3.15 的标准库连它的测试套件上实测（2052 个模块）：这一类的缺口
    有 27 条 —— `test/_test_multiprocessing.py` 与
    `test/_test_venv_multiprocessing.py` 里对 `multiprocessing.Process(...)`
    的调用。
    前端也会到这个对象的属性里去找那个名字，而一个拿着类的属性说明对那个
    名字的调用是造出那个类的对象。
    同一份语料再测一遍：那份语料的缺口从 2704 条降到
    2677 条，引用从 333802 条变成 333802 条，
    模型的边从 229565 条变成 229590 条。
    回归测试是 `PythonReexportedAttributeTest`（3 例）。
110. **调用后面的属性丢了，变量拿到的是调用的类型** ——
    一个值可以取到一次调用的结果的属性：
    `t = get_theme(force_color=True).difflib` 拿住的是主题的 `difflib`
    属性，而不是这次调用返回的东西。前端取走括号前面的名字，问它返回
    什么，然后把变量判成主题的类型 —— 于是 `t.reset` 的读取在主题里找，
    主题并没有这个属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 46 条
    —— `unittest/runner.py` 里的 16 条、`pickletools.py` 里的 14 条、
    `difflib.py` 里的 12 条、`asyncio/__main__.py` 里的 4 条。
    一条调用的链拿住的是调用后面那个属性所拿住的东西：那次调用按工程里
    的函数来解析，它后面的属性在它返回的东西上读。
    回归测试是 `PythonChainAttributeTest`（7 例）。
111. **类上的字面量被循环走过，写下的属性模型里却没有** ——
    类可以把它用的名字放在一个字面量里 —— `ATTRS = ['action', 'type',
    'const']` —— 方法可以走过那个字面量：
    `for attr in self.ATTRS: setattr(self, attr, attrs[attr])`。前端只在
    字面量本身写在循环里的时候才跟着它走，于是模型里没有 `const` 与
    `callback` 的字段，每一次读它们都是模型里的缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 31 条
    —— `optparse.py` 里的 23 条、`profiling/sampling/gecko_collector.py`
    里的 8 条。
    走过类上那个字面量的循环，把一个名字绑到字面量里的每一个名字上，
    于是身体按那个名字写的属性就是类的属性。
    回归测试是 `PythonChainAttributeTest`（7 例）。
112. **工厂方法造出的实例拿住写在它上面的属性，模型里却没有那些字段** ——
    方法可以造出自己那个类的实例并把它放在一个局部变量里：
    `obj = super().__new__(cls)` 造出的是这个类的对象，而
    `obj._key = key` 写的是那个对象的一个属性。方法 `__new__` 造的是它
    交出去的那个对象，那个对象同样是这个类的实例。前端只记下写在
    `self` 与 `cls` 上的属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 8 条
    —— `zoneinfo/_zoneinfo.py` 里 `self._key`、`self._file_repr` 与
    `self._from_cache` 的读取。
    拿住实例的局部变量，是靠 `super().__new__(...)` 那次调用拿住它的，
    或者靠方法 `__new__` 把它交出来 —— 写在它上面的属性就是这个类的
    实例属性。
    回归测试是 `PythonChainAttributeTest`（7 例）。
113. **模块的辅助函数在运行期给模块自己的类一个属性，而模型里没有那个字段** ——
    模块可以把自己那个类交给一个辅助函数，让它给这个类一个属性：
    `xml/dom/minidom.py` 写的是 `defproperty(Attr, "localName", doc=...)`，
    而那个辅助函数做的是
    `setattr(cls, name, property(getter, setter, doc=doc))`。那个属性是类属性，
    类照样拿住它。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 10 条 ——
    `xml/dom/minidom.py` 里 `self.localName` 的 8 处读取，以及 `attr.isId`
    的 2 处读取。
    把属性给到自己某个参数上的辅助函数说明了哪个参数是类、哪个参数是属性
    的名字，于是用模块自己的类和属性的名字调用它，就给了那个类那个属性。
    那个辅助函数可以住在工程的另一个模块里。
    回归测试是 `PythonHelperAttributeTest`（4 例）。
114. **从模块的函数取构造器的类，拿住那个函数写在它造出的对象上的属性** ——
    类可以从模块的函数取自己的构造器：`functools.py` 写的是
    `partialmethod.__new__ = _partial_new`，那个函数做的是
    `self = object.__new__(cls)`，接着 `self.func = func`。
    那些属性是这个类的实例属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 8 条 ——
    `functools.py` 里的 5 条、`inspect.py` 里的 2 条，以及
    `asyncio/format_helpers.py` 里的一条。
    类取作构造器的那个函数造的是那个类的对象，而它写在那个对象上的属性
    就是这个类的实例属性。
    回归测试是 `PythonHelperAttributeTest`（4 例）。
115. **类继承的是整条基类链的属性，而前端只看类与它的直接基类** ——
    类继承的是祖先的属性，不只是直接基类的：三层继承里最下面那个类 `Leaf`
    拿住最底下那个类声明的属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口一条也没有 ——
    标准库里凡是自下而上被读取的继承关系都只有两层。
    查找沿着整条基类链往上走，走到两个类互相指向对方时停住。那份语料的缺口
    仍然是 85 条，边仍然是 41 724 条。
    回归测试是 `PythonInheritedFieldTest`（2 例）。
116. **模块可以按字面量里的名字绑定自己的全局变量，而模型里没有那个名字的全局变量** ——
    `hashlib.py` 写的是 `for __func_name in __always_supported:
    globals()[__func_name] = __get_hash(__func_name)`，而那些算法的名字写在
    字面量 `__always_supported` 里。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的调用缺口有 8 条 ——
    `antigravity.py` 与 `poplib.py` 里 `hashlib.md5(...)` 的调用、
    `uuid.py` 里 `hashlib.md5(...)` 与 `hashlib.sha1(...)` 的调用，以及
    `urllib/request.py` 里的四处调用。
    按字面量里的名字绑定全局变量的模块，为字面量里的每一个名字持有一个全局
    变量。那 8 条缺口没了，也没有新增边：全局变量拿住的是一个值而不是一个成员，
    于是模型计下这次引用，不画边。
    回归测试是 `PythonNamedGlobalTest`（2 例）。
117. **标准库的工厂造出一个类，而前端把整个调用当成了基类的名字** ——
    类可以把工厂造出的那个类当作自己的基类：
    `class Point(namedtuple('Point', 'x y'))`；模块也可以把那个类绑到一个名字
    上：`Record = namedtuple('Record', 'name value')`。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 9 条 ——
    `doctest.py` 的类 `TestResults`、`platform.py` 的类 `uname_result`、
    `ssl.py` 的类 `_ASN1Object`、`tokenize.py` 的类 `TokenInfo`、
    `urllib/parse.py` 的类 `_DefragResultBase`、`_SplitResultBase` 与
    `_ParseResultBase` 的基类，以及 `dis.py` 的类 `_ExceptionTableEntry` 与
    `Instruction` 的基类。
    那个工厂造出的类派生自 `tuple`，并拿住它点名的那些属性，模型两样都拿住。
    那 9 条缺口没了，新增 31 条正确的边 —— 那些被点名的属性的读取。没有边消失。
    回归测试是 `PythonNamedTupleTest`（4 例）。
118. **写成表达式的基类是模型里的缺口** ——
    基类可以写成表达式：`class Model(type(Meta))` 或
    `class Chosen(Meta if flag else object)`。模型里没有这样一个基类的名字，
    而那个类不在模型里并不是模型的缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 10 条 ——
    标准库那个工厂造出的 7 个基类、`ctypes/_endian.py` 里写成
    `type(Structure)` 与 `type(Union)` 的两个基类，以及
    `xmlrpc/client.py` 里类 `GzipDecodedResponse` 那个写成
    `gzip.GzipFile if gzip else object` 的基类。
    写成表达式的基类是模型没有持有的祖先，而那个祖先的成员不在模型里，于是
    它们不在模型里并不是模型的缺口。那 10 条缺口没了，也没有新增边。
    回归测试是 `PythonExpressionBaseTest`（2 例）。
119. **一次绑定好几个名字的赋值，一个名字也没有声明** ——
    一次赋值可以绑好几个名字：`S, T = ' \t'` 把名字 "S" 与 "T" 绑上，而
    写着那次赋值的类为每一个名字持有一个属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 2 条 ——
    `tabnanny.py` 里 `Whitespace.S` 与 `Whitespace.T` 的读取。
    一次绑定好几个名字的赋值把每一个名字都声明了，类为每一个名字持有一个
    属性。那 2 条缺口没了，新增 2 条正确的边 —— 那两个属性的读取。没有边
    消失。
    回归测试是 `PythonTupleAssignTest`（2 例）。
120. **标准库的枚举拿住枚举机制给它的那些属性** ——
    `enum` 模块的机制给每个枚举它的成员的名字与值，也给那个类装着它们的
    那些映射：`member.value`、`member.name`、`self._name_` 与
    `cls._value2member_map_`。源码没有把那些名字写下来。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 6 条 ——
    `re/__init__.py` 里 `flags.value` 的读取、`http/server.py` 里
    `code.value` 的读取、`http/__init__.py` 里 `self._name_` 的读取，
    以及 `pstats.py` 里 `cls._value2member_map_` 与 `word.value` 的读取。
    一个类派生自 `enum` 模块的某个基类（`class Status(IntEnum)` 就是
    这样），或者被一个装饰器造成那样的枚举（`@simple(IntEnum)` 就是这样），
    它就是枚举。那 6 条缺口没了，也没有新增边：那些属性是机制在运行期写下
    的，于是模型计下这次引用，不画边。
    回归测试是 `PythonEnumAttributeTest`（2 例）。
121. **一次绑定好几个名字的赋值，没有声明模块的全局变量** ——
    Python 的模块层绑定模块的全局变量，而一次绑定好几个名字的赋值把每一个
    名字都声明了：`enum.py` 里的
    `KEEP, CONFORM, STRICT = 0, 1, 2` 声明模块的三个全局变量。
    在 Python 3.15 的标准库（1384 个模块）上实测：模型比它该有的少拿住
    46 个全局变量，对它们的读取也没有被计数。
    这一条还没修。工具把模块的身体没有的那个全局变量读成整个工程里同名的
    唯一一个，而那些赋值的全局变量会让这条规矩画到那些名字其实指的是别的
    东西的边上：`ast.py` 里对 `dump` 的读取会到 `pickle.py` 的全局变量
    `dump`，而那里 `dump` 是一个函数。错边比没有边更糟，所以那些赋值的
    全局变量还没有进模型。
122. **一个类里面声明的另一个类没有进模型** ——
    一个类可以在自己的里面声明另一个类：`class Order: class Line: ...`
    让 `Line` 成为工程的类，而那个类的名字带着声明它的那个类的名字。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 6 条 ——
    `asyncio/events.py` 里 `self._Local()` 的调用、同一模块里
    `_BaseDefaultEventLoopPolicy._Local()` 的调用、`profile.py` 里
    `self.fake_code(...)` 与 `self.fake_frame(...)` 的调用以及
    `Profile.fake_frame` 的读取，以及 `weakref.py` 里 `self._Info()` 的调用。
    一个类里面声明的另一个类是工程的类；类体看得见它自己声明的那些类，
    于是 `class BulkLine(Line)` 派生自 `Order` 的类体声明的那个类 `Line`。
    那 6 条缺口没了，边从 41 757 条变成 41 876 条，新增 119 条正确的边 ——
    那些嵌套类与它们的成员，其中就有 `IMAP4.abort` 与 `IMAP4.readonly` 的
    继承。没有边消失。
    回归测试是 `PythonNestedClassTest`（4 例）。
123. **派生自 typing 的具名元组的那个类，模型里没有它的基类** ——
    `class Pair(typing.NamedTuple):` 造出一个派生自 `tuple`、并拿住类体声明的
    那些属性的类。前端把那个基类读成模块 `typing` 的一个类的名字，而模型里
    没有这样的类。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `importlib/metadata/_collections.py` 里类 `Pair` 的基类 `typing.NamedTuple`。
    是 typing 的具名元组的那个基类就是语言里的元组。那 1 条缺口没了，也
    没有新增边 —— 元组是语言的类型，不是工程的类型。
    回归测试是 `PythonNamedTupleBaseTest`（2 例）。
124. **每个对象都拿住一份它自己的状态，而模型里没有它的成员** ——
    Python 3.11 给每个对象一份状态，语言在封送它的时候读的就是那份状态，
    而它的名字 —— `__getstate__` —— 属于语言，不属于工程。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 2 条 ——
    `_pydatetime.py` 与 `_weakrefset.py` 里 `self.__getstate__()` 的调用。
    那个名字属于语言，模型并没有漏掉它。那 2 条缺口没了，也没有新增边。
    回归测试是 `PythonObjectStateTest`（2 例）。
125. **语言内建的名字被读成了别的模块的全局变量** ——
    工具把模块的身体没有的那个全局变量读成整个工程里同名的唯一一个。而当那个
    名字是语言内建的名字时 —— `repr`、`dict`、`str`、`list` —— 身体读的是那个
    内建，不是别的模块的全局变量。
    在 Python 3.15 的标准库（1384 个模块）上实测：1396 条错边 ——
    `curses/textpad.py` 的全局变量 `str`（658 条）、
    `multiprocessing/dummy/__init__.py` 的全局变量 `list` 与 `dict`
    （302 条与 148 条）、`reprlib.py` 的全局变量 `repr`（148 条）、
    `tarfile.py` 的全局变量 `open`（108 条）以及 `_pyio.py` 的全局变量
    `BlockingIOError`（30 条）是这份语料里那些名字仅有的全局变量。
    语言内建的名字永远不是别的模块的全局变量 —— 除非身体所在的模块用一次
    导入绑定了那个名字。那 1396 条边没了，也没有新增边；缺口仍然是 48 条，
    完整度仍然是 0.9991。
    回归测试是 `PythonBuiltinGlobalTest`（2 例）。
126. **标准库的双端队列不是语言的容器** ——
    工具知道标准库的列表与字典，却不知道双端队列：注解 `deque[Event]` 点的是
    工程里的类 `Event`，而双端队列上的那些调用成了调用一个那个类没有的成员。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 2 条 ——
    `_pyrepl/base_eventqueue.py` 里 `self.events.popleft()` 的调用与
    `self.events.append(event)` 的调用。
    双端队列是标准库的容器，`deque[Event]` 点的是那个双端队列而不是类 `Event`。
    那 2 条缺口没了，而消失的那条边是错边 —— 事件队列对类 `Event` 的引用，
    队列并不持有它。没有新增边，也没有新增缺口。
    回归测试是 `PythonDequeContainerTest`（2 例）。
127. **转手把名字交出去的星号导入，没有跟着走下去** ——
    `from sqlite3.dbapi2 import *` 绑定模块 `sqlite3.dbapi2` 的每一个名字，
    而那个模块又是用它自己的星号导入绑定的 —— `from _sqlite3 import *`。
    工具只跟着这条链走了一步。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 3 条 ——
    `sqlite3/__main__.py` 里 `sqlite3.complete_statement(source)` 的调用与
    `sqlite3.connect(args.filename, isolation_level=None)` 的调用，以及
    `dbm/sqlite3.py` 里 `sqlite3.connect(uri, autocommit=True, uri=True)` 的调用。
    星号导入把名字交给它点名的那个模块的星号导入，而这条链在工程之外绑定的
    名字不是模型的成员。那 3 条缺口没了，也没有新增边。
    回归测试是 `PythonStarImportTest`（2 例）。
128. **有一个模型不持有的祖先的类，缺了那个祖先的成员** ——
    模块 `io` 的类 `RawIOBase` 派生自标准库的类型 `_io._RawIOBase`，它自己没有
    声明的那些成员就是那个祖先的成员。说清这件事的规矩只用在身体对自己那个
    类的调用上，没有用在身体对别的模块的类的调用上。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 4 条 ——
    `socket.py` 里 `io.RawIOBase.__init__(self)` 的调用与
    `io.RawIOBase.close(self)` 的调用，`zipfile/__init__.py` 里
    `io.BufferedIOBase.readline(self, limit)` 的调用，以及 `bz2.py` 里
    `_streams.BaseStream.writelines(self, seq)` 的调用。
    那个成员可能是祖先的，而模型并不缺它：这次调用不计数，也不画边。那
    4 条缺口没了，也没有新增边。
    回归测试是 `PythonUnheldBaseCallTest`（2 例）。
129. **模块的绑定只在工程的类里找** ——
    模块自己绑定名字：`Flags = re.compile(...)` 把名字 `Flags` 绑到标准库的
    那个模式上，`Assist = Helper()` 把它绑到类 `Helper` 的对象上。前端没有看
    这个绑定，而是拿了工程里带着同样简名的那个类 —— 那是另一个类，那次调用到不了
    它的成员。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 6 条 ——
    `imaplib.py` 里 `Flags.match(resp)` 的调用、`pydoc.py` 里
    `help.help(arg, is_cli=True)` 的调用，以及 `multiprocessing/managers.py` 里
    那些类的四个基类 `BaseListProxy`、`_BaseDictProxy`、`_BaseSetProxy` 与
    `BasePoolProxy` —— 那个模块用 `MakeProxyType` 在运行时把它们造出来。
    模块的绑定排在前面，而模块绑到模型没有类型的值上的名字代表模型之外的东西。
    那样的基类是模型不持有的类。那 6 条缺口没了，完整度从 0.9993 变成 0.9995，
    边从 40 479 条变成 40 481 条 —— 新增的那两条边都是对的：`help.help(...)` 的
    调用走到了模块 `pydoc` 的类 `Helper` 的方法 `help`。没有边消失。同一份
    语料当成 `site-packages` 目录来看：缺口仍然是 14 条，边从 22 926 条变成
    22 951 条，新增的那 25 条边也都是对的。
    回归测试是 `PythonModuleBindingTest`（3 例）。
130. **描述符的值被当成了描述符本身** ——
    一个类可以把一个描述符拿住当成自己某个属性的值：
    `pattern = _TemplatePattern` 让那个属性拿住描述符的 `__get__` 造出来的模式，
    而不是描述符。前端把属性的类型当成了它那个值的类型，于是属性上的那次调用
    成了调用一个那个描述符没有的成员。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 5 条 ——
    `string/__init__.py` 里 `self.pattern.sub(...)` 与
    `self.pattern.finditer(...)` 的调用，以及 `logging/__init__.py` 里
    `pattern.finditer(self._fmt)` 的调用。
    拿住描述符的那个属性的值是描述符的 `__get__` 返回的东西，而模型没有那个值
    的类型。那 5 条缺口没了，没有边消失，也没有新增边。
    回归测试是 `PythonDescriptorTest`（2 例）。
129. **模块交给自己的那些成员没有进模型** ——
    模块可以把一个对象的成员交给自己的命名空间：
    `globals().update((name, getattr(context._default_context, name)) for name
    in __all__)` 把默认上下文每一个成员的名字绑定到包 `multiprocessing` 上。
    前端在模块自己声明的那些成员里找那个名字，没有找到，于是把那次调用算成了
    模型里的缺口。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 5 条 ——
    `compileall.py` 里 `multiprocessing.get_start_method()` 与
    `multiprocessing.get_context('forkserver')` 的调用，以及
    `concurrent/futures/process.py` 里 `mp.Pipe(duplex=False)`、
    `mp.get_context("spawn")` 与 `mp.get_context()` 的调用。
    模块拿住它交出去的那些成员，而那样的名字的调用走到了那个对象的成员上。
    那 5 条缺口没了，完整度从 0.9995 变成 0.9996，边从 40 481 条变成
    40 488 条 —— 新增的那七条边都是对的：`get_start_method` 与
    `get_context` 的调用走到了模块 `multiprocessing.context` 的类
    `DefaultContext` 的方法上，`Pipe` 的调用走到了类 `BaseContext` 的方法上，
    而那三个调用者依赖那两个类。没有边消失。同一份语料当成 `site-packages`
    目录来看：缺口仍然是 14 条，边仍然是 22 951 条。
    回归测试是 `PythonReexportMemberTest`（2 例）。
131. **hasattr 守卫造出来的那个属性没进模型** ——
    说反话的 `hasattr` 守卫常常正是那个属性诞生的方式：守卫的身体把它写出来，
    守卫之后的代码就把它找着了。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 3 条 ——
    `pyclbr.py` 里对 `obj.indent` 的读（第 304、308、310 行）。
    说反话的守卫造出那个属性，而模型没有为它留字段：模型里没有它并不是模型里的
    缺口。那 3 条缺口没了。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
132. **调用了没有写出来的祖先的方法的类，被算成了模型里的缺口** ——
    "super().init(...)" 调的是基类的方法；源码一个基类都没写的时候，那次调用到
    的是模型不持有的祖先，这个类是一个在运行时跟另一个类拼起来的 mixin。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 5 条 ——
    `email/headerregistry.py` 里对 `self.name` 的读（第 391 行）与同一模块里
    对 `self._parse_tree` 的四次读（第 472、473、494、516 行）。
    模型不持有的祖先的成员不在模型里，而模型里没有它们并不是模型里的缺口。那 5 条
    缺口没了。
    回归测试是 `PythonUnheldMixinTest`（2 例）。
133. **类体里的导入没有算成类的成员** ——
    "from email.iterators import walk" 把名字 "walk" 绑在类上，对它的调用到的是
    那次导入点名的模块的成员。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `email/message.py` 里 `self.walk()` 的调用（第 971 行）。
    这个类把那个名字当成自己的属性拿住。那 1 条缺口没了。
    回归测试是 `PythonClassImportTest`（2 例）。
134. **星号导入绑定的名字被当成了工程里的类** ——
    "from _lzma import *" 在模块 "lzma" 里绑上名字 "LZMADecompressor"，它代表的
    是 C 模块 "_lzma" 的一个类；模块 "zipfile" 的类 "LZMADecompressor" 是另一个
    类。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `lzma.py` 里对 `decomp.unused_data` 的读（第 361 行）。
    星号导入绑的每一个名字都代表它点名的模块的成员，而工程之外的模块一个成员也
    没有。那 1 条缺口没了。
    回归测试是 `PythonForeignBindingTest`（6 例）。
135. **兜底的那次导入顶掉了真正持有名字的那次导入** ——
    "try: from a import X except ImportError: from b import X" 里，第二次导入只
    在前一次失败的时候才持有那个名字。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `asyncio/__main__.py` 里对 `self.STATEMENT_FAILED` 的读（第 84 行）：那个
    控制台类来自 try 分支的那次导入，而模型到兜底的那个类里去找那个属性。
    持有名字的是 try 分支的那次导入，兜底的那次站在它后面。那 1 条缺口没了。
136. **except 子句的名字什么都没有** ——
    "except ValueError as error" 把名字 "error" 绑到那种类型的异常上，而前端给
    这个名字的是后来给它的那个值的类型。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `multiprocessing/pool.py` 里对 `e.__traceback__` 的读（第 128 行）。
    except 子句的名字拿住子句的那个异常，而语言的异常不在模型里。那 1 条缺口没了。
    回归测试是 `PythonExceptionBindingTest`（3 例）。
137. **描述符的 `cls` 被当成了声明它的那个类** ——
    描述符的 `__get__` 里的 `cls` 是拿住这个描述符的那个类，模型不知道它是哪
    个。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `string/__init__.py` 里 `cls._compile_pattern()` 的调用（第 60 行）。
    那次调用到的是模型不持有的一个类的成员，而模型并不缺它。那 1 条缺口没了。
    回归测试是 `PythonDescriptorHolderTest`（4 例）。
138. **从容器里取出元素的那个名字什么都没有** ——
    "te, e = queue.pop()" 把名字 "te" 绑到元组的第一个元素上，把名字 "e" 绑到第
    二个上。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 2 条 ——
    `traceback.py` 里对 `self.exceptions` 的读（第 1412、1413 行）。
    字面量的元素是写下来的，而从容器里取出其中一个的那个名字拿住它。那 2 条缺口
    没了。
    回归测试是 `PythonDescriptorHolderTest`（4 例）。
139. **装饰器在运行时造出来的属性成了模型里的缺口** ——
    "setattr(self, '_saved_' + method.__name__, args)" 写下一个名字是算出来的属
    性，被装饰的那个类在运行时拿住它。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 2 条 ——
    `zipfile/_path/__init__.py` 里对 `self._saved___init__` 的读（第 94 行）。
    模型没有为运行时造出来的属性留字段，而模型里没有它并不是模型里的缺口。那 2 条
    缺口没了。
    回归测试是 `PythonRuntimeAttributeTest`（5 例）。
140. **枚举机制造出来的那个类被当成了工程里的类** ——
    "_IntFlag._convert_('Options', __name__, ...)" 把名字 "Options" 绑到一个源码
    没有写下来的类上。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `ssl.py` 里对 `Options.OP_NO_SSLv3` 的读（第 558 行）。
    机制造出来的那个类绑在要它的那个模块上，而工程里带着同样简名的那个类是另一个
    类。那 1 条缺口没了。
    回归测试是 `PythonForeignBindingTest`（6 例）。
141. **导入绑到工程之外的模块上的那个名字，被当成了工程里的类** ——
    一次导入工程并不持有的模块，把名字绑到那个模块上，而不是绑到工程里带着同样
    简名的那个类上。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `urllib/robotparser.py` 里 `time.time()` 的调用（第 55 行）。
    导入说明那个名字来自哪个模块，而工程之外的模块不在模型里。那 1 条缺口没了。
    回归测试是 `PythonForeignBindingTest`（6 例）。
142. **属性的类型就是写进它的那个值的类型** ——
    属性拿住写进它的那个值的类型，而带着模块的名字顺着它点名的那个模块解析。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 12 条 ——
    `tarfile.py` 里的 4 条（`self.cmp.decompress(...)` 的调用与对
    `self.cmp.unconsumed_tail`、`self.cmp.needs_input` 的读）与
    `zipfile/__init__.py` 里的 8 条（`self.fp.seek(...)` 与
    `self.fp.truncate(...)` 的调用与对 `self.fp.seekable` 的读）。
    属性拿住写进它的那个值的类型，带着模块的名字顺着那个模块解析，而几处
    写进的值类型不一样的属性根本没有类型。那 12 条缺口没了。
    回归测试是 `PythonWriteTypeTest`（2 例）、`PythonQualifiedNameTest`
    （2 例）与 `PythonFieldTypeTest`（2 例）。
143. **语言写在异常上的那些属性是语言自己的** ——
    语言在异常被抛出的时候把它的 traceback 写在它上面，还把它是从哪个
    异常抛出来的、在哪个异常的上下文里抛出来的写上去：`__traceback__`、
    `__cause__`、`__context__` 与 `__suppress_context__`。它们来自
    `BaseException` 而不是工程，工程里没有一个类需要声明它们。
    前端从被读的那个异常上读它们，而那次读是对那个异常的一次引用。把这条
    规矩关掉，样例里的那四次读根本不被计数。
    回归测试是 `PythonExceptionLanguageAttributeTest`（2 例）。
144. **导入绑成另一个名字的那个名字就是它绑的那个成员** ——
    "from ._queues import create as create_queue" 把名字 "create_queue"
    绑到它点名的那个模块的成员 "create" 上。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `concurrent/futures/interpreter.py` 里 `interpreters.create_queue(maxsize)`
    的调用（第 64 行）。
    那个成员按导入绑它的那个名字去找。那 1 条缺口没了。
    回归测试是 `PythonAliasedImportTest`（2 例）。
145. **说不出类型的调用链，留下了它所在的那个类的类型** ——
    "history = self.get_reader().history" 拿住那次调用的结果上的那个属性，
    而源码没有说那次调用返回什么。前端留住链之前的那个类型，而链到的那个
    成员就到方法所在的那个类里去找。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `_pyrepl/readline.py` 里 `history.append(line)` 的调用（第 472 行）。
    链说不清类型的时候就把类型放弃：那个名字什么也不拿住，在它上面做的
    调用也就到不了模型持有的任何东西。那次调用的类型不被留在原地 ——
    错的边比没有边更糟。
    同一份语料再测一遍：那份语料的缺口从 9 条降到 8 条，引用从 64 066 条变成
    64 065 条，完整度仍然是 0.9999，模型的边仍然是 49 649 条。
    回归测试是 `PythonChainTypeTest`（3 例）。
146. **派生类换掉了的类属性，留着第一次赋值时的类型** ——
    `_BaseNetwork._constants = _BaseConstants` 让这个类拿住那些常量的那个
    类，而派生它的那些类在那里放上自己那个类。基类读的那个成员属于派生
    那个的类。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `ipaddress.py` 里对 `self._constants._private_networks_exceptions` 的读
    （第 1084 行）。
    前端知道基类的那个属性其实是派生那个的：派生自那个拿着它的类的那些类
    把它换成了自己那个类，而基类读的那个成员是那个类拿住的。
    同一份语料再测一遍：那份语料的缺口从 6 条降到
    5 条，引用从 64071 条变成 64071 条，
    模型的边从 49648 条变成 49648 条。
    回归测试是 `PythonReplacedAttributeTest`（3 例）。
147. **经过接收者的写，没有写在接收者的类型上** ——
    "self._policy._now = self._now = int(time.time())" 把属性写在
    "self._policy" 拿住的那个对象上，而前端写下的是那个直接的目标，不是
    那个指出接收者的目标。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `http/cookiejar.py` 里对 `self._now` 的读（第 1146 行）。
    **这一条还开着**：经过接收者的写是关于另一个类的事实，而前端是在读
    那个类的身体的时候写下它的字段的。
148. **星号导入绑到的、另一个名字所指的类，那个基类没有被解析出来** ——
    一个模块可以把自己的一个类绑到另一个名字上："Pen = Turtle" 让 "Pen" 成为类
    "Turtle" 的另一个名字，而星号导入把它点名的模块的每一个名字都绑上。前端在那个
    模块自己声明的那些类里找，没有找到，于是把那个基类算成了模型里的缺口。
    在 Python 3.15 的标准库上实测（加上 idlelib、tkinter、turtledemo、ensurepip 与
    pydoc_data 这几个目录）：这一类的缺口有 1 条 —— "turtledemo/fractalcurves.py" 里
    "class CurvesTurtle(Pen)" 的基类 "Pen"（第 14 行）。
    那个名字跟到它背后的类上，而那个基类记成它指名的那个类。
    回归测试是 `PythonAliasedBaseTest`（3 例）。
149. **导入绑到工程之外的模块上的那个名字，被当成了工程里带着同样简名的那个类** ——
    一次导入把名字绑到某个模块上，而那个模块可能是工程并不持有的："import time"
    把名字 "time" 绑到语言的一个模块上，而工程里可能有一个带着同样简名的类。
    前端先在工程的类里找，拿到了那个类，于是把对模块的那次调用算成了模型里的缺口。
    在 Python 3.15 的标准库上实测（加上 idlelib、tkinter、turtledemo、ensurepip 与
    pydoc_data 这几个目录）：这一类的缺口有 1 条 —— "idlelib/pyshell.py" 里
    "time.sleep(i)" 的调用（第 460 行）。
    绑住那个名字的导入说明那个名字代表什么，而星号导入只绑那些没有别的导入绑住的名字。
    回归测试是 `PythonForeignModuleNameTest`（3 例）。
150. **在容器的元素上做的调用，被算成了模型里的缺口** ——
    下标伸进一个对象拿住的数据里，而它够到的那个元素的成员并不是那个
    对象的成员："self['menu'].delete(0, 'end')" 调的是键 "menu" 拿住的
    那个元素上的 "delete"。模型不持有那个元素的类型，而模型并不缺它。
    前端到那个下标所在的类里找那个成员，没有找到，于是把这次调用算成了
    模型里的缺口。
    在 Python 3.15 的标准库上实测（加上 idlelib、tkinter、turtledemo、
    ensurepip 与 pydoc_data 这几个目录）：这一类的缺口有 2 条 ——
    "idlelib/dynoption.py" 里 "delete" 与 "add_command" 的调用（第 25 行
    与第 27 行）。
    在容器的元素上做的调用是对那个对象拿住的数据的调用：那次引用被计数、
    被解析，而对那个拿住数据的类的依赖也记成一条。
    同一份语料再测一遍：那份语料的缺口从 8 条降到
    6 条，引用从 64 065 条变成 64 071 条，
    模型的边从 49 649 条变成 49 648 条。
    回归测试是 `PythonSubscriptCallTest`（3 例）。
151. **守卫说对象没有那个属性，而守卫体里的那次写被当成了伸手进对象在运行时就有的数据** ——
    `if not hasattr(idleConf, 'blink_off_time'):` 正是那个属性诞生的方式，
    守卫体里把它写下去。前端把那次写标成了伸手进对象在运行时就有的数据，
    于是那个对象的类没有属性。
    在 Python 3.15 的标准库上实测（加上 idlelib、tkinter、turtledemo、
    ensurepip 与 pydoc_data 这几个目录）：这一类的缺口有 1 条 ——
    `idlelib/editor.py` 里对 `idleConf.blink_off_time` 的读（第 833 行）。
    前端按守卫说的话来读一个说反话的守卫：那个属性不在那儿，守卫体里的
    那次写把它给了那个对象的类，而这个类拿住了它。
    同一份语料再测一遍：那份语料的缺口从 5 条降到
    4 条，引用从 64071 条变成 64071 条，
    模型的边从 49648 条变成 49650 条。
    回归测试是 `PythonNegatedGuardTest`（3 例）。
152. **一次绑定好几个名字的赋值，一个全局变量也没有声明** ——
    `STRICT, CONFORM, EJECT, KEEP = FlagBoundary` 一次绑上四个名字，而 Python 的模块层绑定模块的全局变量：
    那四个名字就是模块的四个全局变量。事实抽取器只读那些是单纯名字的目标，于是模型里没有它们的全局变量，
    而对其中之一的读也到不了拥有它的那个模块的全局变量上 —— 它被记到了别的模块里同名的全局变量上。
    在 Python 3.15 的标准库（1384 个模块）上实测：模型比它该有的少拿住 32 个全局变量，而对它们的读取到错了模块：
    `_collections_abc.py` 里对 "Callable" 的读到了 `typing.py` 的全局变量 "Callable"，
    那份语料的错边里有 71 条到的是 `typing.py` 的全局变量。
    一次绑定好几个名字的赋值把每一个名字都声明了，模块为每一个名字持有一个全局变量。跨模块读全局变量的那条规矩先问那个名字指的是什么。
    模块的身体自己绑定的名字 —— 它自己的全局变量、类或函数 —— 指的是那个东西；导入绑到别的模块的类、函数或
    工程里的模块上的名字，指向那个成员。只有别的模块的全局变量才是那个模块的全局状态，对它的读才是伸进那份状态。
    同一份语料再测一遍：模型多拿住 32 个全局变量（本轮的修法之前 3602 个，之后 3634 个），
    342 条错边没了，38 条正确的边新增，全局数据访问那条规则的发现从 131 条降到 75 条。
    回归测试是 `PythonSeveralNamesTest`（5 例）。
153. **经过一个接收者的写，没有写在接收者的类型上** ——
    `self._policy._now = self._now = int(time.time())` 把属性 `_now` 写在
    `self._policy` 拿住的那个对象上。前端写下了那个直接的目标，没有写下那个
    指出接收者的目标，于是那个策略的类没有属性 `_now`，而读它的那个类读的是
    一个模型并不持有的属性。
    在 Python 3.15 的标准库（1384 个模块）上实测：这一类的缺口有 1 条 ——
    `http/cookiejar.py` 里对 `self._now` 的读（第 1146 行）。
    接收者的类型就是拿住它的那个属性的类型，而构造器为某个参数造出的工程里的
    对象，把那个类型给了拿住它的那个属性：`if policy is None: policy =
    DefaultCookiePolicy()` 把属性 `_policy` 的类型定成类 `DefaultCookiePolicy`。
    经过接收者的那次写于是写在接收者的类型上。
    那个类型是构造器造出来的那个类型，而调用者可能给构造器另一个对象，所以那个
    类没有声明的成员也许是那个另一个对象的成员，而模型不持有它的
    成员，所以它的缺席不是模型里的缺口。
    一次调用造出的是一个类的对象，而一次对函数的调用不造：调用的名字
    只在声明它的那个模块里和导入把它绑定的那个模块里找，而一个拿住
    不到工程里的类的名字不造出工程里的对象。
    在同一份语料上再测一遍：缺口从 1 条降到 0 条，
    完整度仍然是 1.0，引用从 52 749 条变成 52 791 条，模型的边
    从 40 907 条变成 40 951 条。
    回归测试是 `PythonReceiverWriteTest`（5 例）和 `PythonBuiltTypeTest`（3 例）。
---

154. **模块拿不到类的那个名字，被当成了别的模块里带着同样简名的那个类** ——
    一次调用造出的是一个类的对象，而这个类只有在模块拿得到它的时候才是
    工程里的类：模块自己声明它、一次导入把那个名字绑到它、模块的一个全局
    变量指着它，或者星号导入把它交出来。那个名字也许指的是别的东西 ——
    方法体里绑到自己的帮手上的那个局部变量 `_` 就是这样 —— 而别的模块里
    带着同样简名的那个类是另一个类。前端在整个工程的类里找，拿到了带着那个
    名字的那个类，于是代码在这个对象上读的成员就到这个类里去找：那个成员
    不在那儿，而这次调用被算成了模型里的缺口。
    在 Python 3.15 的标准库连上它的测试套件（2052 个模块）上实测：这一类的
    缺口有 86 条 —— `test/test_bigmem.py` 里那些文本上的
    `capitalize`、`endswith`、`find`、`index` 与 `join` 调用，那里的名字
    `_` 指的是方法体绑给它的那个帮手，而 `test/pyclbr_input.py` 的类
    `_` 是另一个类。
    一次调用造出的那个类，是模块拿得到的那个类，而名字来自的那个模块可能
    是一个把名字交出来的包：那个包从它自己的模块里拿到的那个类，仍然就是
    这次调用造出来的那个类。成员的方法体也拿得到一个类：方法体里的那次导入
    把那个名字绑在那里，而它指名的那个类就是这次调用造出来的那个类。模块
    和方法体都拿不到类的那个名字，指的不是工程里的任何类，而模型不持有它的
    成员：模型并不缺它。
    在同一份语料上再测一遍：缺口从 2 675 条降到 1 973 条，
    引用从 330 416 条变成 328 295 条，模型的边从
    225 381 条变成 224 614 条。
    回归测试是 `PythonReachedClassTest`（9 例）。
155. **`with` 不开块，函数体的嵌套层数偏小** —— 在 Python 里 `with` 是一层嵌套：它的体跑在上下文管理器的守护之下，
    它的块跟 `if`、`for` 的块一样是块。抽取器不遍历 `ast.With` 与 `ast.AsyncWith`，于是含着它的函数体
    少算一层嵌套，读嵌套的那些度量（`MAX_NESTING`、`DEEP_NESTING`、`BLOB_CLASS`、`GOD_CLASS`）因此偏小。
    现在 `with` 自己开一个块，它的体是嵌套的一层。本文的口径跟着它走：§0.3 写着 Python 的 `with` 加深嵌套。
    回归测试是 `PythonControlFlowTest`（4 例）：回退后 4 例全部失败。
156. **`await` 不是判定点，协程的复杂度偏小** —— 函数体在 `await` 那里等着，往下走要看它等的是什么：它跟 `if`
    的分支一样是一个判定点。事实里带着成员的 `async` 标志，而前端从不读它，`await` 干脆不是判定点。
    现在 `await` 是判定点，事实里的 `async` 标志决定 await 计入：前端只算事实说是协程的那个成员的 await，
    而不是协程的成员本来就不该 await。回归测试是 `PythonControlFlowTest`（4 例）。
157. **lambda 的体算成了持有它的成员的复杂度** —— lambda 是它自己的可调用体：它的体属于 lambda，不属于持有它的
    那个成员的流程。抽取器把 lambda 的体内联进外层成员遍历，于是 lambda 里的每个分支都算成成员的分支，
    成员的复杂度因此偏大。
    现在 lambda 的体里的判定点与块不计入持有它的成员的复杂度与嵌套层数，而它的调用与访问照记：一条边也不丢。
    lambda 本身仍然不是自己的成员：契约里还没有匿名成员的位置（见缺口清单）。
    回归测试是 `PythonControlFlowTest`（4 例）。
158. **模块在赋值之外绑定的那个名字不是模块的全局** —— 模块绑名字的写法不止赋值：循环绑它走过的名字
    （`for line in lines:`），`with` 绑它打开的那个文件的名字（`with open(path) as handle:`），`except`
    子句绑它抓住的那个异常的名字（`except ValueError as error:`），海象表达式绑它给的那个名字
    （`if (found := search(text)):`），增强赋值绑它加到的那个名字（`total += 1`）。只有 `ast.Assign` 或
    `ast.AnnAssign` 的单个 `ast.Name` 目标成为全局，于是模型里没有那些名字的全局，而读这种名字的代码读到的
    是一个模型并不持有的全局变量。
    现在模块作用域里绑定的每个名字都是模块的全局。语言的作用域规则照做：推导式的名字属于推导式，
    lambda 的体是它自己的作用域。回归测试是 `PythonModuleStateTest`（6 例）：回退后 6 例中 5 例失败。
159. **增强赋值没有加到类属性上** —— 增强赋值写的就是它点名的那个属性：类体里的 `counter += 1` 是类的属性，
    模块里的 `Reader.read_count += 1` 把属性给自己的类。抽取器两处都没读：类体的扫描认得赋值而不认增强赋值，
    模块给自己的类加属性也没被看见。
    现在增强赋值在类体里和模块里都被读出来。回归测试是 `PythonControlFlowTest`（4 例）。


## 12. 阈值标定记录

本轮阈值不是拍脑袋定的，是在本工具自身的 Java 源码上实测分布后定的。
**标定当时的快照是 244 个类型 / 1244 个成员 / 约 10 000 行**；源码此后继续增长，
本工具对自身做一次自分析是 503 个类型 / 3458 个成员 / 33 806 行。
自分析现在也报完整度：**100%（33 278 次引用里 1 次未解析）**。
那 1 次落在默认包的样例上（`src/test/resources/defaultpkg/Sample.java` 里的 `Helper`）——
该文件没有包声明，符号求解器没有包可以落，那个类型就无从命名。**单独分析每一个样例则是 100%**。
这条数字以前看不到，因为 Java 前端根本不统计类型引用；现在它被数出来了，缺口也就被点了名。
本轮把**符号求解器的源根**补上之后（每个包路径的根目录都加进求解器），未解析的引用从 50 次降到 1 次：
多模块布局的 `arch-analyzer-*/src/{main,test}/java` 与测试样例的 `src/test/resources/<样例名>/`
这两种「目录不跟随包名」的形状都不再是缺口。
标定尚未在当前源码上重做。**这一轮第一次把它放到真实工程上做**（见 §12.1）：

| 规则 | 旧阈值 | 新阈值 | 依据 |
|---|---|---|---|
| DUPLICATED_CODE | `dup_ratio >= 0.3 and dup_lines >= 5` | `dup_lines >= 10` | 旧口径下 33/235 个类型命中，多为 5～8 行的巧合块；新口径 20 个，命中的是几个前端之间真实的大段复制 |
| DIVERGENT_CHANGE | `nom >= 6 and client_classes >= 4` | `nom >= 8 and client_classes >= 5` | 10 → 7 个命中，命中的都是模型中心类 |
| SPECULATIVE_GENERALITY | `nom >= 5 and unused_members >= 3` | `nom >= 8 and unused_members >= 5` | 28 → 15 个命中；并把访问器与重写排除在「没人用」之外 |
| SHOTGUN_SURGERY | 方法级 `callers >= 3 and atfd > 5 and cyclo > 10` | 类型级 `shared_attributes >= 2 and noa >= 3` | 旧条件测的是「高扇入瓶颈」，与 Fowler 的霰弹式修改不是一回事 |
| EXCESSIVE_COUPLING | `cbo > 30` | `cbo > 20` | CBO 去掉「被别人点名」后量纲变了，按 Briand 的常用阈值重定 |
| MESSAGE_CHAINS | `chain_length >= 4` | `chain_length >= 5` | 链长与文献的 NSD 同口径（都数调用数），阈值取 5 是为了压掉本仓库上的短链噪声 |
| REFUSED_BEQUEST | `dit >= 1 and noa > 0 and inherited_used == 0` | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | 旧式的 `dit >= 1` 恒真、`noa` 看的是子类自己的字段，几乎每个类都会命中；判据现在是「既没被使用也没被重写的继承成员」所占的比例，阈值取一半（见偏差 18） |

标定前后，整套规则在本仓库上的命中数从 300+ 降到 174（标定当时的代码树），噪声项（消息链、重复代码、通用性）各降三到五成，
而真实缺陷（三套前端之间的复制、模型中心类的发散修改）仍然全部命中。

标定之后模型又变细了三处：**Java 的 record 组件与隐式访问器进了模型**，
**构建产物目录不再参与分析**，**语言无关的模型契约进了 core**。
当前对本仓库自分析为 759 条缺陷：
其中 14 条来自本轮新增的 `UNNECESSARY_COUPLING`（13 条是工具自身源码里没被用到的 import，1 条在新加的样例里）；
`FEATURE_ENVY`（14 → 42）与 `DATA_CLASS`（3 → 20）的增加来自 record 的状态第一次可见，
不是阈值失效；`CYCLIC_DEPENDENCIES` 也第一次在本仓库里被检出
（`core.architecture` ↔ `core.detection`）。
本轮（能力补齐）之后是 759 条，比标定后的 684 条多 75 条：模型变细带来的**新边**
（import、下标、访问器、泛型、Kotlin 的运算符与初始化块、Go 的嵌入与接口满足）
让耦合类的坏味道多命中，而 `TRADITION_BREAKER` 的判据收窄又拿掉了 103 条误报
（接口实现不再算「继承行为」），一增一减之后是 759。

之后的增长都是**代码树变大**，不是阈值松了 —— 阈值自标定以来一个数都没动过：

| 代码树状态 | 类型 | 成员 | 行 | 缺陷 |
|---|---|---|---|---|
| 标定当时 | 244 | 1244 | 约 10 000 | 174 |
| 加 record 组件 + 排除构建产物 | 241 | 1390 | 约 10 400 | 238 |
| 再加模型契约（`core/model/Model*.java`） | 254 | 1498 | 11 079 | 263 |
| 再加 TypeScript 前端（含其测试与跨语言样例） | 262 | 1564 | 12 023 | 301 |
| 再加 TypeScript 前端的类型检查器改造 | 263 | 1573 | 12 119 | 306 |
| 再加 JavaScript / ArkTS / Kotlin / Go 四个前端 | 317 | 2050 | 17 634 | 447 |
| 再加 Java 真阴性样例与继承边的模型回退解析 | 320 | 2064 | 17 780 | 449 |
| 再加未使用的 import 事实与 C/C++ 外部类型判定 | 381 | 2623 | 24 515 | 620 |
| 再加全局数据访问（模型 v3 的 `GLOBAL_ACCESS` 边与 GAGD 族） | 396 | 2774 | 26 327 | 672 |
| 再加 C/C++ 的模板支持与 Kotlin、C/C++ 的隐式构造器 | 398 | 2798 | 26 639 | 673 |
| 再加 C/C++ 模板体的第二遍解析 | 399 | 2824 | 27 107 | 682 |
| 再加 C/C++ 头文件的编译参数继承与调用链的环保护 | 401 | 2834 | 27 356 | 684 |
| 再加本轮的能力补齐（八种语言共 26 处）与 `TRADITION_BREAKER` 判据的收窄 | 451 | 3123 | 30 304 | 764 |
| 再加质量模型外置（`quality-model.yml`）与 Go 的跨调用推断 | 455 | 3164 | 30 804 | 775 |
| 再加历史基线（快照与对比）与 Python 同名方法的元数匹配 | 463 | 3225 | 31 426 | 799 |
| 再加上帝类的第二套阈值（CPFD 度量与 inFusion 口径的规则） | 465 | 3238 | 31 555 | 815 |
| 再加上 Python 的动态属性（`setattr`/`getattr`/`delattr` 的字面量名进模型） | 466 | 3246 | 31 609 | 815 |
| 再加上「是否导出」这个事实（模型 v4、`IS_EXPORTED` 度量）与 JavaScript 的新判据 | 470 | 3260 | 31 708 | 817 |
| 再加上没有 import 的工程内类型按声明位置接上，与 Python 的字典式属性进模型 | 473 | 3272 | 31 816 | 826 |
| 再加上缺口的说法统一到 core 的一处（`GapReason`），两个核不到出处的度量改按工具自定义声明 | 475 | 3277 | 31 859 | 826 |
| 再加上 Python 的调用结果按被调用方的声明定型（签名先链接、函数体后链接） | 477 | 3289 | 31 996 | 826 |
| 再加上参数名不再当类型（未注解的参数写空）与契约版本的统一 | 481 | 3304 | 32 125 | 829 |
| 再加上 Python 未注解的参数由调用点定型 | 482 | 3314 | 32 279 | 831 |
| 再加上兄弟重复（`DUP_LINES_SIBLING` 度量与 `SIGNIFICANT_SIBLING_DUPLICATION` 规则） | 484 | 3328 | 32 436 | 851 |
| 再加上 TypeScript / ArkTS 的 `type` 别名进模型（两套回归测试，各 4 例） | 486 | 3342 | 32 572 | 855 |
| 再加上「接口不是祖先」的层次边判据（core 侧统一判定）与 `DESCENDANT_RATIO` 的传递闭包 | 490 | 3384 | 32 953 | 868 |
| 再加上 Python 解析器的四项修复（递归守卫、重写方法、内建属性、路径守卫）与自适应基线的零界守卫 | 492 | 3399 | 33 103 | 869 |
| 再加上 Python 前端把「名字」读对的四项修复（内建容器、内建异常体系、模块级类型别名、类的方法引用） | 497 | 3426 | 33 422 | 874 |
| 再加上 Python 前端把「名字」读对的第三轮三项修复（持有可调用对象的属性、类留给派生类的成员、异常的语言属性） | 500 | 3440 | 33 588 | 874 |
| 再加上 JavaScript 的可见性读对（类里的成员记为公开，文件作用域的声明记为包级）与 npm `lib/` 上的实测 | 501 | 3451 | 33 695 | 877 |
| 再加上 Java 的匿名类字段不再被当成缺口（求解器给不出匿名类的名字）与 JDK `java.util` 上的实测 | 503 | 3458 | 33 806 | 879 |

（第四行是用 `--exclude arch-analyzer-typescript` 做的对照实测，不是估算。）
自分析报告可用下面这条命令复现：

```powershell
& "$env:JAVA_HOME\bin\java.exe" -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
  -s D:\workspace\ArchAnalyzer --lang java `
  -o build\self-repo.json --html build\self-repo.html
```

### 12.1 在真实工程上标定：Python 3.15 标准库

到这一轮为止，阈值只在**本工具自己的 Java 源码**上标定过（见 `gap-list.md` F2）。
这一轮第一次把标定放到**真实工程**上：本机的 Python 3.15 标准库（`Lib/`，2678 个 `.py` 文件，
源码约 107.6 万行）。它不是玩具工程：模型里是 **173 个包 / 9220 个类型 / 60 055 个成员 /
5812 个自由函数 / 804 825 行代码**——今天的解析器认出的类型比当初第一次
测量这份语料时多，模型也跟着长大了。

**先修工具，再标定。** 第一遍整库分析没有跑完——解析器跟着两个互相调用的变量绕圈，
栈用光（§11 第 32 条）。修好之后整库分析用 **452.3 秒**跑完（`-Xmx6g`，JDK 25.0.2），
但那一遍还暴露出两个更隐蔽的缺陷：被重写的方法被当成「歧义」而丢掉，
`__class__` 这类每个对象都有的属性被记成缺口（§11 第 33 条）。
四项修复全部落地之后重跑整库，两次的结果可以逐项对照：

| 完整度 | 修复前 | 修复后 | 变化 |
|---|---|---|---|
| 引用总数 | 377 599 | 377 602 | +3 |
| 未解析 | 127 667 | 124 887 | −2 780 |
| **完整度** | **66.19%** | **66.93%** | **+0.74 个百分点** |

差别几乎全在「调用」和「属性」上：

| 类别 | 修复前 | 修复后 |
|---|---|---|
| TYPE 类型引用 | 784 / 784 = 100% | 784 / 784 = 100% |
| GLOBAL 全局访问 | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT 继承 | 8 311 / 9 007 = 92.27% | 8 311 / 9 007 = 92.27% |
| FIELD 属性访问 | 61 460 / 75 285 = 81.64% | 62 107 / 75 288 = 82.49% |
| CALL 方法调用 | 70 077 / 183 223 = 38.25% | 72 213 / 183 223 = 39.41% |

整库的 CALL 只有 39%，是因为整库里的调用大多指向**分析范围之外**（C 实现的函数、第三方包、
运行期注入的对象）——这是 Python 这门动态语言的天花板，不是解析器的错。
为了看清解析器本身的能力，同一台机器上对**一个自洽的包**做了对照实测
（同一份语料、同一台机器，只是代码状态不同）：

| asyncio 子集 | 修复前 | 修复后 |
|---|---|---|
| 引用总数 | 3 660 | 3 660 |
| 未解析 | 324 | 198 |
| 完整度 | 91.15% | 94.59% |
| CALL | 567 / 707 = 80.20% | 676 / 707 = 95.62% |
| FIELD | 2 252 / 2 415 = 93.25% | 2 269 / 2 415 = 93.95% |
| INHERIT | 80 / 101 = 79.21% | 80 / 101 = 79.21% |

**调用解析率从 80.20% 提到 95.62%**——「重写的方法不是歧义」修掉的就是这一段。

**第二轮：同一份语料又照出六个缺陷。** 上一轮的四个修复落地之后，同一份语料再跑一遍，
暴露出来的还是**名字读错**这一类问题，而且每一处都是工程里最常见的写法：

| 写法 | 读错的地方 |
|---|---|
| `list[Item]` | 元素类型当成了对象自己的类型（列表是标准库的，元素是列表**装着什么**） |
| `class MyError(ValueError)` | 语言的异常体系被拿到工程里去找（Python 3.15 的异常没有 Python 源码） |
| `class ThroughAlias(Alias)` | 模块级别名的目标没进事实，基类连同它的方法一起丢 |
| `self.callback` | 类交出去的方法被当成了缺失属性（读的是绑定方法） |

六处修完之后的实测（同一份语料、同一台机器、只改代码状态）：

| asyncio 子集 | 上一轮之后 | 这一轮之后 |
|---|---|---|
| 引用总数 | 3 660 | 3 643 |
| 未解析 | 198 | **41** |
| 完整度 | 94.59% | **98.87%** |
| CALL | 676 / 707 = 95.62% | 680 / 702 = 96.87% |
| FIELD | 2 269 / 2 415 = 93.95% | 2 406 / 2 415 = 99.63% |
| INHERIT | 80 / 101 = 79.21% | 81 / 91 = 89.01% |

剩下的 41 处未解析分得很清楚：**属性 9 处、调用 22 处、继承 10 处**。继承那 10 处是
`Enum`、`InteractiveConsole`、`Thread`、`threading.local` —— 这些类在 asyncio 这个子集
**之外**，整库分析时它们都在模型里。属性那 9 处是真正读不出来的属性（大多是运行期才
补上的），调用那 22 处大多指向分析范围之外。

整库的结果也跟着动了（那一轮的模型规模没有变：173 个包 / 7891 个类型 / 58 029 个成员 /
5096 个自由函数 / 789 603 行代码；整库分析用 **438 秒**跑完）：

| 完整度 | 第一轮之后 | 第二轮之后 |
|---|---|---|
| 引用总数 | 377 602 | 377 475 |
| 未解析 | 124 887 | **120 663** |
| **完整度** | **66.93%** | **68.03%** |

| 类别 | 第一轮之后 | 第二轮之后 |
|---|---|---|
| TYPE 类型引用 | 784 / 784 = 100% | 771 / 771 = 100% |
| GLOBAL 全局访问 | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT 继承 | 8 311 / 9 007 = 92.27% | 8 455 / 8 785 = 96.24% |
| FIELD 属性访问 | 62 107 / 75 288 = 82.49% | 66 013 / 75 355 = 87.60% |
| CALL 方法调用 | 72 213 / 183 223 = 39.41% | 72 273 / 183 264 = 39.44% |

引用总数少了 127 条，是**该少的**：容器注解（`list[Item]`）不再算类型引用 —— 元素类型不是
那个对象自己的类型。继承从 92.27% 提到 96.24%，是因为语言的异常体系不再被拿到工程里去找；
属性从 82.49% 提到 87.60%，是因为类交出去的方法不再被当成了缺失属性。

**第三轮：同一份语料第三次照出缺陷，仍然是名字读错。** 前两轮的六处修完之后，同一份语料再跑一遍，
剩下的未解析还是**同一个名字的三种写法**：

| 写法 | 读错的地方 |
|---|---|
| `self.on_done()` | 属性里放着可调用对象，源码和调方法一模一样 → 被当成了缺失方法 |
| 混入类里的 `self.acquire()` | 调的是**使用混入的那个类**的成员 → 在混入类里当然找不到 |
| `self.args` | 来自 `BaseException`，是语言写的，不是工程写的 |

三处修完之后的实测（同一份语料、同一台机器、只改代码状态）：

| asyncio 子集 | 第二轮之后 | 第三轮之后 |
|---|---|---|
| 引用总数 | 3 643 | 3 643 |
| 未解析 | 41 | **15** |
| 完整度 | 98.87% | **99.59%** |
| CALL | 680 / 702 = 96.87% | 699 / 702 = 99.57% |
| FIELD | 2 406 / 2 415 = 99.63% | 2 413 / 2 415 = 99.92% |
| INHERIT | 81 / 91 = 89.01% | 81 / 91 = 89.01% |

剩下的 15 处分得更清楚：**继承 10 处、调用 3 处、属性 2 处**。继承那 10 处是 `Enum`、
`InteractiveConsole`、`Thread`、`threading.local` —— 这些类在 asyncio 这个子集**之外**，
整库分析时它们都在模型里。调用那 3 处是 `write` 与 `showtraceback`（`code.InteractiveConsole`
的方法）与 `_Local`（嵌套类）；属性那 2 处是 `code` 模块的 `compile` 与 `STATEMENT_FAILED`。

整库的结果也跟着动了（模型规模没有变：173 个包 / 7891 个类型 / 58 029 个成员 /
5096 个自由函数 / 789 603 行代码）：

| 完整度 | 第二轮之后 | 第三轮之后 |
|---|---|---|
| 引用总数 | 377 475 | 377 475 |
| 未解析 | 120 663 | **110 847** |
| **完整度** | **68.03%** | **70.63%** |

| 类别 | 第二轮之后 | 第三轮之后 |
|---|---|---|
| TYPE 类型引用 | 771 / 771 = 100% | 771 / 771 = 100% |
| GLOBAL 全局访问 | 109 300 / 109 300 = 100% | 109 300 / 109 300 = 100% |
| INHERIT 继承 | 8 455 / 8 785 = 96.24% | 8 455 / 8 785 = 96.24% |
| FIELD 属性访问 | 66 013 / 75 355 = 87.60% | 69 754 / 75 355 = 92.57% |
| CALL 方法调用 | 72 273 / 183 264 = 39.44% | 78 348 / 183 264 = 42.75% |

引用总数一个没变，而属性从 87.60% 提到 92.57%、调用从 39.44% 提到 42.75%：这一轮既没有多算
也没有少算任何一次引用，**每一处「已解析」都是原来被误报成缺口的那些**。

**第四轮：这一轮不是语料照出来的，是能力审计照出来的。** 前端能力审计点名了抽取器没有读的五种 Python
构造（D221）：`with` 不开块、`await` 不是判定点、lambda 的体被内联进持有它的成员、模块在赋值之外绑定的
名字不是模块的全局、增强赋值没有加到类属性上。同一份语料在同一台机器上测了两次——关掉修法与打开修法，
唯一的差别是代码的状态：

| 整份语料 | 关掉修法 | 打开修法 |
|---|---|---|
| 引用总数 | 328 295 | 328 356 |
| 未解析 | 1 973 | **1 972** |
| 完整度 | 99.40% | **99.40%** |
| 缺陷条数 | 19 245 | **20 509** |
| QDI | 42 503.63（每千行 52.81） | **44 517.2（每千行 55.31）** |

| 类别 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 4 101 / 4 101 = 100% | 4 103 / 4 103 = 100% |
| GLOBAL 全局访问 | 20 939 / 20 939 = 100% | 20 999 / 20 999 = 100% |
| INHERIT 继承 | 8 594 / 8 612 = 99.79% | 8 594 / 8 611 = 99.80% |
| FIELD 属性访问 | 77 754 / 78 513 = 99.03% | 77 754 / 78 513 = 99.03% |
| CALL 方法调用 | 214 934 / 216 130 = 99.45% | 214 934 / 216 130 = 99.45% |

**多出来的 60 处全局引用**是模块在赋值之外绑定的那些全局变量：循环的名字、`with` 的名字、`except` 子句的
名字与海象表达式的名字现在都是模块的全局变量，读它们的代码也就够得着了。**多出来的 1 264 条缺陷**是深嵌套
（2 060 → 3 316）——`with` 在 Python 里是一层嵌套，含着它的函数体此前少算了一层——外加 `GLOBAL_DATA_ACCESS`、
`BLOB_OPERATION`、`BLOB_CLASS` 与 `SCHIZOPHRENIC_MODULE` 各多出一条。**asyncio 子集一点没动**（3 759 条引用、
2 条未解析、99.95%）：它在模块层没有绑定赋值之外的名字。

### 12.2 学术基线在真实工程上的命中率

阈值不再只在自分析上看过一眼。学术基线里的每一条常量在这份语料上是什么表现——
用今天的代码重测：模型里是 9220 个类型、60 055 个成员、173 个包，
完整度 99.40%（328 356 条引用里未解析 1972 条）：

| 阈值 | 量的范围 | 命中 | 占比 |
|---|---|---|---|
| `wmc >= 47`（`VERY_HIGH`） | 9 220 个类型 | 434 | 4.71% |
| `woc > 65`（`WOC_GOD_CLASS`） | 9 220 个类型 | 274 | 2.97% |
| `tcc < 0.333`（`TIGHT_COHESION`） | 9 220 个类型 | 3 490 | 37.85% |
| `cpfd >= 3`（`CPFD_MANY`） | 9 220 个类型 | 67 | 0.73% |
| `loc > 1000`（`LOC_BLOB_CLASS`） | 9 220 个类型 | 92 | 1.00% |
| `dit > 6`（`DEPTH_HIERARCHY_MAX`） | 9 220 个类型 | 28 | 0.30% |
| `atfd > 5`（`FEW`） | 60 055 个方法 | 117 | 0.19% |
| `laa < 0.333`（`LAA_FEATURE_ENVY`） | 60 055 个方法 | 2 505 | 4.17% |
| `cyclo > 10`（`CYCLOMATIC_HIGH`） | 60 055 个方法 | 937 | 1.56% |

（`ATFD_FEATURE_ENVY` 与 `FEW` 是同一个数 5，`LAA_FEATURE_ENVY` 与 `TIGHT_COHESION`
是同一个数 0.333，所以两行只写一次。）

分布本身也一并量了：

| 度量 | p50 | p90 | p95 | p99 | 最大 |
|---|---|---|---|---|---|
| WMC | 3 | 26 | 45 | 121 | 797 |
| ATFD | 0 | 0 | 1 | 3 | 41 |
| TCC | 1 | 1 | 1 | 1 | 1 |
| LOC | 13 | 188 | 335.05 | 993.25 | 5 320 |
| CYCLO | 1 | 4 | 6 | 13 | 119 |
| NPARAM | 0 | 2 | 3 | 5 | 26 |
| DIT | 2 | 3 | 4 | 6 | 9 |
| CPFD | 0 | 0 | 1 | 2 | 10 |

### 12.3 37 条规则在真实工程上的命中率

一条规则在真实工程上打多少，是阈值合不合适最直接的证据。
Python 的 37 条规则在这份语料上的命中（分母是规则作用域里的实体数）：

| 规则 | 作用域 | 命中 | 分母 | 占比 |
|---|---|---|---|---|
| REFUSED_BEQUEST | TYPE | 6 354 | 9 220 | 68.92% |
| DEEP_NESTING | METHOD | 3 316 | 60 055 | 5.52% |
| SPECULATIVE_GENERALITY | TYPE | 1 598 | 9 220 | 17.33% |
| GLOBAL_DATA_ACCESS | TYPE | 1 345 | 9 220 | 14.59% |
| EXPOSED_STATE | TYPE | 171 | 9 220 | 1.85% |
| SIGNIFICANT_INTERNAL_DUPLICATION | TYPE | 1 035 | 9 220 | 11.23% |
| TRADITION_BREAKER | TYPE | 883 | 9 220 | 9.58% |
| LONG_PARAMETER_LIST | METHOD | 879 | 60 055 | 1.46% |
| LONG_METHOD | METHOD | 868 | 60 055 | 1.45% |
| BLOB_OPERATION | METHOD | 797 | 60 055 | 1.33% |
| DATA_CLASS | TYPE | 654 | 9 220 | 7.09% |
| DUPLICATED_CODE | TYPE | 634 | 9 220 | 6.88% |
| MIDDLE_MAN | TYPE | 475 | 9 220 | 5.15% |
| SIGNIFICANT_SIBLING_DUPLICATION | TYPE | 413 | 9 220 | 4.48% |
| COMPLEX_METHOD | METHOD | 187 | 60 055 | 0.31% |
| DIVERGENT_CHANGE | TYPE | 142 | 9 220 | 1.54% |
| FEATURE_ENVY | METHOD | 103 | 60 055 | 0.17% |
| DISTORTED_HIERARCHY | TYPE | 91 | 9 220 | 0.99% |
| SAP_BREAKER | PACKAGE | 67 | 173 | 38.73% |
| BLOB_CLASS | TYPE | 62 | 9 220 | 0.67% |
| SHOTGUN_SURGERY | TYPE | 58 | 9 220 | 0.63% |
| SIGNIFICANT_EXTERNAL_DUPLICATION | PACKAGE | 56 | 173 | 32.37% |
| EXCESSIVE_COUPLING | TYPE | 51 | 9 220 | 0.55% |
| UNNECESSARY_COUPLING | TYPE | 46 | 9 220 | 0.50% |
| UNSTABLE_DEPENDENCIES | PACKAGE | 41 | 173 | 23.70% |
| BLOB_MODULE | PACKAGE | 66 | 173 | 38.15% |
| GOD_MODULE | PACKAGE | 38 | 173 | 21.97% |
| SCHIZOPHRENIC_MODULE | PACKAGE | 28 | 173 | 16.18% |
| DATA_MODULE | PACKAGE | 6 | 173 | 3.47% |
| INTENSIVE_COUPLING | METHOD | 16 | 60 055 | 0.03% |
| GOD_CLASS_INFUSION | TYPE | 12 | 9 220 | 0.13% |
| UNDERUTILIZED_INTERFACE | TYPE | 9 | 9 220 | 0.10% |
| UTILITY_CLASS | TYPE | 2 | 9 220 | 0.02% |
| DATA_CLUMPS | TYPE | 1 | 9 220 | 0.01% |
| MESSAGE_CHAINS | METHOD | 1 | 60 055 | 0.00% |
| SCHIZOPHRENIC_CLASS | TYPE | 1 | 9 220 | 0.01% |
| GOD_CLASS | TYPE | 0 | 9 220 | 0.00% |

（`CYCLIC_DEPENDENCIES` 来自 core 的规则集，不在 Python 的规则文件里：它在这份语料上命中 1 次。）

本轮改了过度紧密耦合这条判据，上面的表就是这次改动的测量：旧判据数的是方法的**外部数据**
（`atfd > 10 and fdp <= 3`），在这份语料上命中 17 次；新判据数的是方法调用的**外部方法**
以及这些调用集中的类型（`external_calls > 10 and external_types <= 3`），命中 16 次。
两条判据找到的不是同一批东西：旧判据找到的是「读了很多外部状态、且外部状态集中在少数几个类型里」的方法，
新判据找到的是「调用了很多外部方法、且这些调用集中在少数几个类型里」的方法 —— 那些调用很多、却什么外部
数据也不读的方法，正是旧判据看不见的那一批。

本轮改了被拒绝的继承这条判据，上面的表就是这次改动的测量：旧判据在这份语料上命中 1 864 条（20.22%），新判据命中 6 354 条（68.92%）。两条判据找到的不是同一批东西：旧判据要的是「什么都没用的子类」，新判据找的是「拒绝了自己继承的一半以上的子类」——只继承操作的类，旧判据根本看不见，现在它们也在命中里面。

这张表要读出两件事。

一是**最吵的规则是被拒绝的继承，而它吵是因为语料，不是因为判据**：它打到 68.92% 的类型，第二吵的 `GLOBAL_DATA_ACCESS` 打到 14.59%，是因为标准库的模块级全局变量本来就多（`GLOBAL` 这一类引用的解析率是 100%，它一个都没漏）。第一个数字这么大的原因是语料的构成：**标准库自己的测试套件占了它三分之二的类型**（9 220 个里的 6 318 个），而测试类继承被测类的 API、几乎一个都不用——`test.test_pathlib.WindowsPathTest` 继承了 346 个成员（`pathlib.Path` 的整套 API 加上测试基类的），一个都没用。**在 `test` 包之外，这条规则命中 1 662 个类型（占全部类型的 18.03%）**，在本仓库的 Java 源码上命中 964 个类型里的 8 个（0.83%）：规则对「写给人用的代码」是安静的，对「写给继承用的代码」是吵闹的。

二是**有一条规则在这份真实工程上完全打不出**：`GOD_CLASS`（Lanza 口径：WMC、AFD、TCC 三条同时满足）。它在本仓库的自分析里是打出来的（`GOD_CLASS` 3 次），所以不是死规则，只是**在 Python 的写法下很难成立**——这一点写在这里，是为了让读报告的人知道「没报」不等于「没问题」。整份语料上共 **20 509 条缺陷、37 种**，QDI **44 517.2**、每千行 **55.31** 条（每千行有效代码 64.43 条）（同一把尺子量本仓库是 3 944.6 / 54.23，量标准库反而更安静——因为标准库的模块边界比本仓库清楚）。

### 12.4 第三层阈值在真实工程上的表现：自适应基线照出了自己的一个缺陷

第三层阈值（自适应基线）此前从没在真实工程上跑过。本轮跑了，**它照出了自己的一个缺陷**。

自适应层把三条阈值换成被分析工程的分位数：`VERY_HIGH` 取 WMC 的 P90，`FEW` 取类级 ATFD_MAX 的 P90，
`TIGHT_COHESION` 取 TCC 的 P10（样本 9220 个类型，门槛是 30 个类型）。在这份语料上：

| 常量 | 学术基线 | 自适应算出的值 | 结论 |
|---|---|---|---|
| `VERY_HIGH` | 47 | 26（WMC 的 P90） | 采用了 |
| `FEW` | 5 | **1**（类级 ATFD_MAX 的 P90：9 220 个类型里的 1 018 个读外部数据） | 采用了 |
| `TIGHT_COHESION` | 0.333 | **0**（TCC 的 P10：10% 的类型内聚为 0） | 零界 |

**零界不是标定。** 被比较的度量永远不是负数，所以界取 0 时，判据里的 `x <= 0` 与 `x < 0`
永远不成立：规则不是被调准，而是被关掉——而且报告不吭声。在这份语料上，
自适应层就这样让两条规则一声不响地消失：

| | 学术基线 | 自适应基线（修之前） |
|---|---|---|
| `FEATURE_ENVY` | 103 | **0** |
| `GOD_CLASS_INFUSION` | 12 | **0** |
| 缺陷总数 | 14 390 | 14 275（少 115 条，少 2 种） |
| QDI | 16 032.8（每千行 19.92） | 15 802.8（每千行 19.64） |

本表里两个 QDI 与两个缺陷条数是在「影响度」写进缺陷分数之前（写出影响度的那一轮之前）、以及在被拒绝的继承这条判据改成比例之前（本轮之前）测的；§12.3 用的是现在的尺子。

**零界现在改用学术基线，并在报告里写明为什么**（样本不足时也写明）。修好之后同一份语料上：

| 常量 | 值 | 报告里写的 |
|---|---|---|
| `FEW` | 1 | ATFD_MAX 的 P90 = 1（学术基线是 5） |
| `VERY_HIGH` | 26 | WMC 的 P90 = 26（学术基线 47） |
| `TIGHT_COHESION` | 0.333 | TCC 的 P10 = 0 → 零界……改用学术基线 0.333 |

`FEW` 的界是 1 而不是 0：**9 220 个类型里的 1 018 个读外部数据**，其中 395 个读的是自己模块的全局变量（模块的全局变量在模型里），其余读的是别的类型的数据。那把尺子上的缺陷是 **21 115 条、38 种**，而学术基线在同一份语料上是 **20 509 条、37 种**：自适应层多打出 **606 条**、多一种，多出来的那一种是 `GOD_CLASS`（14 条）—— Lanza 口径的判据要 WMC、AFD、TCC 同时成立，`FEW` 的界取 1 时它能成立，而学术基线的界取 5 时它被挡住。`FEATURE_ENVY` 从 103 条变成 695 条，同一个原因。`VERY_HIGH` 从 47 降到 26 没有改变任何一条告警：读它的判据卡在 AFD 上，而不是卡在 WMC 上——这条卡在哪里的事实，也说明「阈值」从来不等于「一条告警」。自适应跑法的 QDI 是 **47 031.33**，学术基线在同一份语料上是 **44 517.2**。

### 12.5 在真实工程上标定：JavaScript（npm 的 lib 目录）

Python 的标准库照出了 Python 前端的缺陷（§12.1）。这一轮换一门语言：
**本机 npm 的 `lib/` 目录**（111 个文件，其中 109 个 `.js`，42.8 万字节）——
这是 npm 自己的实现代码，不是样例。模型里是 **82 个类型 / 372 个属性**。

分析之前先查了一件事：**这个度量本身是不是活的**。A2 的暴露状态判据
（`npa >= 3 and noa == npa and nom <= 2`）在这份语料上**一个都不命中**，
而 Python 标准库上命中 6.74%。两种可能：npm 的代码封装得更好，
或者**这个度量在 JavaScript 上是死的**。

实测是后者：**JavaScript 的 `NPA` 在 82 个类型上恒为 0**。原因在前端：
JavaScript 没有访问控制，而前端对整个 JavaScript 方言一律返回包级，
于是**类里的成员全都记成了「只有本文件看得见」**。度量读成了「什么都没暴露」，
与事实正好相反（缺陷本身记在 `gap-list.md` 的 D68）。

修复之后同一份语料的对照（同一台机器、只改代码状态）：

| 度量 | 修复前 | 修复后 |
|---|---|---|
| 类型的 `NPA` 合计 | 0 | **305** |
| 类型的 `NOPUBM` 合计 | 0 | **301** |
| `NOA == NPA` 的类型数 | 2 / 82 | **70 / 82** |
| `NPA` 中位数 | 0 | **4** |
| `NPA` 最大值 | 0 | **8** |
| 暴露状态判据命中 | 0 / 82 | **29 / 82（35.4%）** |
| 模型完整度 | 58.37%（1948 次引用里 811 次未解析） | 58.37%（未动） |
| 质量缺陷 QDI | 203.9（每千行 19.08） | 203.9（每千行 19.08）（未动） |

**没动的部分也是证据**：完整度、缺陷数与质量缺陷一个都没变 —— 这一轮改的是**可见性**，
不是解析。`NPA` 从 0 变成 305，是这个度量第一次在 JavaScript 上读出真实值。

**同一份语料，再测一遍。** 上表里的数字是当初那一轮测出来的，其中两个后来动过：
用今天的代码，这份语料的完整度是 **62.73%**（1948 次引用里 726 次未解析），
因为那一轮之后的几轮又解析掉了 85 次当时没解析的引用；质量缺陷是 **142.9**（每千行 13.37），
因为规则集与发现变了。而「类在构造器里赋给自己的状态」当时根本没有进模型（D95），现在进了：

| 度量 | 状态进模型之前 | 之后 |
|---|---|---|
| 属性数 | 372 | **404** |
| 类型的 `NPA` 合计 | 305 | **337** |
| `NPA` 最大值 | 8 | **12** |
| 暴露状态判据命中 | 29 / 82 | **30 / 82** |
| 模型完整度 | 62.73%（1948 次引用里 726 次未解析） | **97.33%（52 次未解析）** |
| 发现数 | 114 | **86** |
| 质量缺陷 QDI | 142.9（每千行 13.37） | **96.7（每千行 9.05）** |

**少了二十八条发现，而且少的是误报。** 一个把状态交给子类的类现在**读**那个状态，
于是「拒绝继承」那条规则在它原先命中的 31 处里停了 26 处；一个带状态的类不再算中间人，
那条规则在 7 处里停了 3 处；而「霰弹式修改」那条规则多找到一处——字段进模型了，规则看得见了。
JavaScript 工程的模型完整度从 **62.73%** 变成 **97.33%**：那 697 次没解析的字段引用，
正是那些在构造器里声明状态的类对自己字段的读取。

于是 A2 的结论方向没变，理由却更硬了：**逐语言的阈值仍然要**，
而且 JavaScript 不是「干净」，而是「判据在它上面从来就没活过」。
修好之后它在 npm 的 `lib/` 上命中 35.4%，和 Go 样例的 8/32 一样是误报机器。

### 12.6 在真实工程上标定：Java（JDK 25 的 java.util）

第三份语料：**JDK 25 自己**的 `java.util`（`src.zip` 里 369 个 `.java` 文件，约 9.6 MB，
101 268 行代码）。这不是样例，是被审阅得最多的 Java 代码之一。
分析用 **57.3 秒**跑完，模型里是 **11 个包 / 1195 个类型 / 11 441 个成员 / 102 036 行**，
完整度 **100%（77 892 次引用里 0 次未解析）**：这份语料的每一次引用现在都解析了。

**同一把尺子**（候选判据 `npa >= 3 and noa == npa and nom <= 2`）量在这份语料上：

| 指标 | 值 |
|---|---|
| `NOA == NPA` 的类型 | 421 / 1195（35.2%） |
| `NPA >= 3` 的类型 | 24（2.0%） |
| **判据命中** | **9 / 1195（0.75%）** |
| 命中的类型里 `NOM == 0 / 1 / 2` | 8 / 1 / 0 |
| `NPA` 中位数 / 最大值 | 0 / 50 |

**三份真实语料、三种语言，同一把尺子**：

| 语料 | 语言 | 类型数 | `NOA == NPA` | 判据命中 | `npa >= 5` | `npa >= 8` |
|---|---|---|---|---|---|---|
| Python 3.15 标准库 | Python | 9 220 | 88.6% | **6.74%**（621） | 2.47%（228） | 0.64%（59） |
| JDK 25 `java.util` | Java | 1 195 | 35.2% | **0.75%**（9） | 0.17%（2） | 0.00% |
| npm `lib/` | JavaScript | 82 | 85.4% | **35.37%**（29） | 10.98%（9） | 0.00% |

这就是 A2 的结论的**硬证据**：同一判据在三种语言上给出 0.75%、6.74%、35.37% ——
差了两个数量级。**一个跨语言的阈值不是「不准」，是「没有意义」**：Python 的代码把状态
放在属性里（PEP 8 的命名约定不区分），JDK 的代码把状态藏在私有字段后面，而 npm 的
JavaScript 里根本没有「私有」这回事（只有 `#` 前缀那一种），于是同一句「公开属性超过三个」
在三种语言里说的是三件事。

阈值敏感度也照着量了（`nom <= 2` 不变，只动 `npa` 的下界）：

| `npa` 下界 | Python 标准库 | JDK `java.util` | npm `lib/` |
|---|---|---|---|
| 3 | 6.74% | 0.75% | 35.37% |
| 4 | 3.84% | 0.42% | 18.29% |
| 5 | 2.47% | 0.17% | 10.98% |
| 6 | 1.85% | 0.00% | 1.22% |
| 8 | 0.64% | 0.00% | 0.00% |
| 10 | 0.46% | 0.00% | 0.00% |

**没有一个下界能让三种语言同时落在同一档** —— 这不是调阈值能解决的问题，是口径问题：
**第五轮：这一轮是能力审计点名的 Java 构造。** 审计点出 Java 的六条构造前端没有读（D222）：
方法引用（`Type::method`）是没有调用表达式的调用点，从不访问；record 的紧凑构造器是独立节点
类型；初始化块是既不是字段、也不是方法、也不是构造器的成员；`instanceof` 的模式把值收窄，
却不产生引用；try 块的资源由一次源码从不写出来的 `close()` 关闭。同一份语料在同一台机器上
测两次，唯一的差别是代码的状态：

| 整个包 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的成员 | 11 390 | **11 441** |
| 模型里的边 | 48 736 | **49 116** |
| 引用总数 | 74 811 | **75 723** |
| 未解析 | 493 | 496 |
| 完整度 | 99.34% | 99.34% |
| 发现 | 2 874 | **2 871** |
| QDI | 6 723.65（每千行 66.39） | **6 726.93（每千行 65.93）** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 29 008 / 29 495 = 98.35% | 29 346 / 29 836 = 98.36% |
| FIELD 属性访问 | 25 086 / 25 086 = 100% | 25 421 / 25 421 = 100% |
| CALL 方法调用 | 19 100 / 19 100 = 100% | 19 336 / 19 336 = 100% |
| INHERIT 继承 | 1 124 / 1 130 = 99.47% | 1 124 / 1 130 = 99.47% |

多出来的 **51 个成员**是初始化块：它们现在是类型的成员，于是类的规模与复杂度把静态表的代码
算进去了。多出来的 **380 条边**是方法引用的调用、try 块的关闭，以及被收窄类型的引用边。多出来
的 **912 次引用**是同一批东西从解引用那一侧看的样子。发现反而**少了**三条：多调了一个成员的类
不再是中间人（MIDDLE_MAN 38 → 35），也不再是传统破坏者（TRADITION_BREAKER 244 → 241）；而大到
算味道的初始化块被找到了（LONG_METHOD 101 → 102、INTENSIVE_COUPLING 2 → 3、DIVERGENT_CHANGE
92 → 93）。QDI 涨了 3.28，而它每千行的份额从 66.39 **降到** 65.93：初始化块给模型加了 768 行，
分母涨得比分子快。

上面那段里的数字是写下它的那一轮测的：同一份语料今天关掉修法测是 74 811 次引用，而不是那一轮的
74 821 次 —— 中间几轮的前端改动把计数挪动了十次引用。

**第六轮：这一轮是成员的身份。** 成员的身份曾只是「名字 + 参数个数」，于是同名的同元数重载共用一个身份：这一组里的调用都落在最后注册的那个成员上，而求解器报成歧义的调用整个丢掉。成员的名字现在带着参数的类型，一次调用落到哪个重载由实参的类型决定。同一份语料在同一台机器上测两次，唯一的差别是代码的状态：

| 整个包 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的成员 | 11 441 | **11 441** |
| 模型里的边 | 49 116 | **49 310** |
| 引用总数 | 75 723 | **77 927** |
| 未解析 | 496 | 496 |
| 完整度 | 99.34% | **99.36%** |
| 发现 | 2 871 | **2 871** |
| QDI | 6726.93（每千行 65.93） | **6734.94（每千行 66.01）** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 29 346 / 29 836 = 98.36% | 30 448 / 30 938 = 98.42% |
| FIELD 属性访问 | 25 421 / 25 421 = 100% | 25 421 / 25 421 = 100% |
| CALL 方法调用 | 19 336 / 19 336 = 100% | 20 438 / 20 438 = 100% |
| INHERIT 继承 | 1 124 / 1 130 = 99.47% | 1 124 / 1 130 = 99.47% |

多出来的 **194 条边**是那些被歧义吞掉的调用：求解器把同时适配两个重载的调用报成歧义，前端就把它丢掉；实参的类型说清是哪个重载，于是这次调用成了边。多出来的 **2 204 次引用**是同一批调用从解引用那一侧看的样子（其中 1 102 次），以及它们带上的类型引用（另 1 102 次）。发现的总数没有动 —— 关掉修法 2 871 条，打开修法还是 **2 871 条** —— 但构成动了：重复类的判据找到的副本少了（DUPLICATED_CODE 280 → 272）、类内重复多了（SIGNIFICANT_INTERNAL_DUPLICATION 117 → 121），投机性泛型随着用起来的成员一起涨（95 → 99），发散变化随着多到达一个类型的类一起涨（93 → 94）。

测量连做了三次：引用、发现与 QDI 每次都一样，49 310 条边里仍有 3 条不同 —— 那些实参同时适配多个重载的调用。本轮之前模型里有 **538 个成员的名字撞了**（286 个名字），现在一个也没有。

**第七轮：没人递过来的接收者。** JavaScript 源码不写参数的类型，参数的类型于是取自填充它的调用点：没有人调用的方法没有调用点，它的参数就没有类型，它体里对这些参数发出的调用也就丢了。没有调用点填充参数时，参数的类型现在取自它上面被调用的那些成员 —— 候选只有这个文件能叫得出的那些类型，而且只能活下一个。审计的 shapes 程序是同一个程序的九种语言，而 JavaScript 那一列在「数一个方法发出了多少调用」的两个度量上，与 Java 那一列差得最多：

| shapes 程序 | 关掉修法 | 打开修法 |
|---|---|---|
| JavaScript 里 `App.use` 的 `EXTERNAL_CALLS` | 0 | **2** |
| JavaScript 里 `App.use` 的 `EXTERNAL_TYPES` | 0 | **2** |
| JavaScript 里模型的调用数 | 3 | **5** |
| JavaScript 里与 Java 不同的度量数 | 69 | **49** |

另外八种语言在这两个度量上读到 2，JavaScript 现在也读到 2。动了的那二十个度量都是从丢掉的两次调用跟出来的：`App` 的耦合（`CBO` 0 → 2、`FANOUT` 0 → 2、`RFC` 0 → 2、`INDIRECT_DEPS` 0 → 2）、被调用到的两个类型的扇入与调用者（`Contract` 与 `Counter`：`CBO` 0 → 1、`FANIN` 0 → 1 与 1 → 2、`CLIENT_CLASSES` 0 → 1、`AFFECTED_CALLERS` 0 → 1，以及 `UNUSED_MEMBERS` 1 → 0 —— 用起来的成员不再是未使用的成员）、模型的调用数（3 → 5）与系统的类型依赖数（3 → 5）。

同一个真实工程在同一台机器上测两次，唯一的差别是修法的开关（一个 npm 库，109 个文件）：

| 整个工程 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的成员 | 500 | 500 |
| 模型的边 | 1 384 | 1 384 |
| 引用总数 | 1 958 | **1 960** |
| 未解析 | 1 | 1 |
| 完整度 | 99.95% | 99.95% |
| 发现 | 266 | 266 |
| QDI | 560.03（每千行 51.48） | 560.03（每千行 51.48） |

这个工程动得不多：它的方法都有人调用，参数的类型早就知道了。多出来的那两次引用属于没人填充的参数 —— 而**没有一条边、也没有一条发现动**，正是这一轮要说明的：接收者只在「这个文件里只有一个类型装得下它」的时候才取，猜错的接收者会添出边与发现。

`NPA` 的含义随语言而变，判据必须**按语言标定**，而且要有**已知的正确答案**（F3）
才能说哪一档才算「暴露太多」。

**第八轮：可选链与解构绑定的那些名字。** TypeScript 与 JavaScript 有两个构造根本没有被读。**可选链**
`?.` 在接收者是 null 或 undefined 时停下，所以 `a?.b()` 只有在 `a` 在的时候才跑 —— 它自己开了一条
路径，与 `??` 运算符一样 —— 但它不是决策点，于是用了它的成员的复杂度偏小。**解构**
（`const { first, second } = source`）一次绑好几个名字，而前端只接受名字是标识符的声明，于是整个
声明被跳过：它绑定的那些名字在模型里一个也没有 —— 既不是文件作用域的全局变量，也没有类型，读它们
的成员的那些访问也就丢了。

同一个真实工程在同一台机器上测两次，唯一的差别是修法的开关（一个 npm 库，109 个文件）：

| 整个工程 | 关掉修法 | 打开修法 |
|---|---|---|
| 全体成员的复杂度之和 | 4 223 | **4 304** |
| 复杂度动了的成员数 | - | **35** |
| 模型的边 | 1 384 | **1 385** |
| 全局引用 | 117 | **118** |
| 引用总数 | 1 960 | **1 961** |
| 未解析 | 1 | 1 |
| 完整度 | 99.95% | 99.95% |
| 发现 | 266 | **268** |
| QDI | 560.03（每千行 51.48） | **564.17**（每千行 51.86） |

可选链添上的那 81 个决策点就是源码真正开出来的那些路径：读 `a?.b` 的成员只有在 `a` 在的时候才读
它，而不数这条路径的复杂度，等于说这个成员只有一条路可走，而它有两条。多出来的那两条发现与 QDI 的
那四点来自解构：它绑定的那些名字现在是文件作用域的全局变量，读它们的成员够得着它们。

**第九轮：同样这两个构造，在 ArkTS 里。** ArkTS 是 TypeScript 的一个分支，而它的抽取器是
另一个脚本，于是上一轮为 TypeScript 与 JavaScript 修掉的那两个构造，在它那里仍然是开的：可选链
不是决策点，解构也不绑定任何名字。这一轮的语料是一份 **TypeScript** 的语料 —— rxjs 的源码
（251 个文件），ArkTS 的前端也读它，因为这门前端读 `.ts` 文件，也读 `.ets` 文件。同一个语料在
同一台机器上测两次，唯一的差别是修法的开关：

| 整个工程，由 ArkTS 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 全体成员的复杂度之和 | 1 585 | **1 648** |
| 复杂度动了的成员数 | - | **35** |
| 模型的边 | 1 957 | **1 971** |
| 全局引用 | 72 | **86** |
| 引用总数 | 2 301 | **2 315** |
| 未解析 | 112 | 112 |
| 发现 | 120 | 120 |
| QDI | 252.68 | **253.66** |

发现一条也没动：多出来的那十四次全局引用是解构绑定的那些名字，而这份语料里没有哪条判据数它们。
35 个成员的复杂度动了，而每一个这样的成员都有源码开出来、而度量没有数的那条路径。

同一份语料由 TypeScript 的前端读，动静更大：引用从 2 807 条变成 **2 811** 条，边从 2 427 条变成
**2 431** 条，发现从 134 条变成 **137** 条，QDI 从 273.99 变成 **282.53**（每千行 37.95 → 39.14），
全体成员的复杂度从 1 799 变成 **1 886**（45 个成员动了）。

**第十轮：Python 的数据类。** 数据类是标准库的装饰器搭出来的类：类体里带注解的名字是它实例的
属性，装饰器还生成一个接收这些字段的构造器。前端把类体里的名字读成类自己的属性，构造器则根本没有
建模，于是属性的个数、属于类的属性的个数、成员的个数、以及构造器参数的类型全都是错的。

这一轮的语料是 **Python 3.15 标准库** —— 前面几轮量过的那份语料 —— 同一台机器上量两次，唯一的差别是
修法的开关：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | 9 220 |
| 模型里的成员 | 65 867 | **65 960** |
| 类型的属性 | 15 936 | 15 936 |
| 属于类的属性 | 7 508 | **6 967** |
| 全体成员的复杂度之和 | 215 411 | **215 597** |
| 模型的边 | 224 674 | **224 946** |
| 类型引用 | 4 103 | **4 159** |
| 引用总数 | 328 356 | **328 412** |
| 未解析 | 1 972 | 1 972 |
| 发现 | 20 509 | **20 566** |
| 暴露状态判据 | 173 | **171** |
| QDI | 44 517.20 | **44 581.17** |

多出来的成员就是装饰器生成的那些构造器（93 个），而动了的属性就是装饰器变成实例属性的那 541 个字段。
暴露状态判据少报了两个类型：数据类比原先多了一个方法（装饰器生成的那个构造器），而这条判据要的是
方法不超过两个的类型。这门语言的阈值仍然是 6，§12.7 的标定就是今天的这一份。

**第十一轮：Python 的类型注解。** 注解可以写成字符串（order: "Order"），可以一次指几个类型
（Union[Order, Customer]），也可以指一个类型变量（T = TypeVar("T", bound=Order)）。前端把
注解读成一个名字，并且只取下标的第一个实参：带引号的注解一个类型也没指，联合类型指着订单而不是
客户，类型变量指着变量而不是它所绑定的那个类型。注解提到的那些类型是持有它的代码的依赖，于是类型
的耦合与模型的完备度都偏小。

这一轮的语料是 **Python 3.15 标准库** —— 前面几轮量过的那份语料 —— 同一台机器上量两次，唯一的差别
是修法的开关：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 15 936 | **15 936** |
| 属于类的属性 | 6 967 | **6 967** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 224 946 | **225 296** |
| 类型引用 | 4 159 | **4 617** |
| 引用总数 | 328 412 | **328 887** |
| 未解析 | 1 972 | 1 972 |
| 发现 | 20 566 | **20 567** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44581.17 | **44586.03** |

多出来的 **458 条类型引用**是注解除第一个之外提到的那些类型：联合类型的第二个、下标的类型实参，
以及类型变量所绑定的那个类型。多出来的 **350 条边**是同一批依赖在模型里的样子。代码的行数不动 ——
注解指着一个类型，它并不写出一个类型。

**模型的缺口也没有动**：注解指着的是工程里的一个类型，而它指着的那个成员本来就在模型里，于是模型
的完备度仍是 **99.40**。

语料在修法的第一版里发现了一个缺陷，本轮把它也修掉了。注解的引号原本是在 `cleanAnnotation` 里
剥掉的，而解析器用这个辅助方法去查它遇见的**每一个**名字 —— 表达式里的名字也一样。调用
`'a'.format()` 的接收者是一个字符串，而修法的第一版在工程里恰好有一个同名类时把它当成了那个类
（标准库里就有：`pyclbr_input.py` 的 `class a`、`picklecommon.py` 的 `class K`），于是这个字符串
自己持有的成员被报成了模型里缺失的成员。现在引号只在读注解的地方剥（`resolveProjectType`，
`PythonResolver.java:4880-4963`），在查表达式里的名字时不剥；回归用例
`aLiteralThatIsAReceiverIsNotAType`（1 例）带着缺陷时失败，不带缺陷时通过。

**第十二轮：Python 里的名字 `Self`。** 类可以写明某个成员持有或返回的就是这个类自己：
`def copy(self) -> Self` 说那份副本就是持有这个方法的类的对象（PEP 673）。前端把注解读成类型的名字：这个名字
来自 `typing`，而 `Self` 在那里并不是一个类型，于是这个注解什么也没指 —— 方法返回的东西是空的，持有那个
对象的成员也没有类型。

这一轮的语料是 **Python 3.15 标准库** —— 前面几轮量过的那份语料 —— 同一台机器上量两次，唯一的差别是
修法的开关：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 15 936 | **15 936** |
| 属于类的属性 | 6 967 | **6 967** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 225 296 | **225 331** |
| 类型引用 | 4 617 | **4 642** |
| 引用总数 | 328 887 | **328 968** |
| 未解析 | 1 972 | 1 972 |
| 发现 | 20 567 | **20 568** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44586.03 | **44587.83** |

多出来的 **25 条类型引用**是那个名字所指的那些类：语料里每个返回自己那个类的成员现在都写明了这一点，
返回的东西是什么类型成了模型里的事实。多出来的 **81 条引用**是同一件事从读那个返回值的成员那一侧看：
那个对象的字段的读是这个类的数据的读，它身上的调用也是对它的调用。多出来的 **35 条边**是同一批依赖
在模型里的样子。代码的行数不动 —— 名字说的是成员返回什么，它并不写出一个成员。

**模型的缺口也没有动**：那个名字指的是工程里的一个类，而持有注解的那个成员本来就在模型里，于是模型的完备度
仍是 **99.40**。

名字是在注解所在的地方读的，所以检查的顺序要紧。来自工程之外的模块的名字指着工程里的类型 —— 而 `Self` 来自
`typing` —— 但那个名字说的是持有它的那个类，而那里这个类是知道的。前端在断定注解指着别的模块的类型之前就
问这个类（`selfType`，`PythonResolver.java:4445-4464`；`resolveProjectType`，`:4901-5019`），而类体正是这个
名字有意义的地方：类的属性与它的构造器的参数，都是拿着持有它们的那个类去读的。

**第十三轮：类读却从不写的那个属性。** 类可以读一个它从不写的属性：框架的机制、造出这个类的帮手、模型没有
持有的基类在运行期写下它。前端只把源码写过的那些属性做成字段，于是读这样的属性被报成模型的缺口 —— 尽管类
照样持有它 —— 于是类型的属性数偏小，模型的完备度也偏小。

这一轮的语料是 **Python 3.15 标准库** —— 前面几轮量过的那份语料 —— 同一台机器上量两次，唯一的差别是修法
的开关：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 15 936 | **16 016** |
| 属于类的属性 | 6 967 | **6 967** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 225 331 | **225 592** |
| 类型引用 | 4 642 | **4 642** |
| 引用总数 | 328 968 | **328 968** |
| 未解析 | 1 972 | 1 610 |
| 发现 | 20 568 | **20 566** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44587.83 | **44585.39** |

关掉的 **362 处缺口**是那些类读却从不写的属性的读：模型现在持有它们了，那次读就是这个类的属性的读。
多出来的 **80 个属性**是同一件事从类那一侧看：类型的属性数多了这么多，而代码的行数不动 —— 读却
从不写的那个属性是源码没有写出来的东西写下的。

**剩下的缺口不是自己那个类的缺口**：别的对象的属性的读仍然是模型的缺口，而模型的完备度仍是 **99.51**。

自己那个类的属性的读是类照样持有的那一个，于是前端在那里读它，并在那里造出那个属性（`readsOwnAttribute`，
`PythonFrontend.java:2008-2029`，`:2054-2076`）。别的对象的属性的读是另一件事：模型没有那样的属性，前端只说
这个名字不是工程的属性，而不说有什么地方不对。

**第十四轮：标准库里的 typed dictionary。** Python 有一种字典带着它的键的类型：
`class Movie(TypedDict)` 在运行期就是一个字典，类体里带注解的名字就是它装的键。前端没有读它：这样的类的字段
被记成静态类属性，类的基类则去工程里找 —— 而 `typing.TypedDict` 根本不是一个类（标准库是用工厂造出它的）——
于是基类被报成模型的一处缺口，属于类的属性数也偏大。

本轮的语料是 **Python 3.15 标准库** —— 与前几轮同一份语料 —— 在同一台机器上量了两次，两次之间唯一的差别是
代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 16 016 | **16 016** |
| 属于类的属性 | 6 967 | **6 944** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 225 592 | **225 592** |
| 类型引用 | 4 642 | **4 642** |
| 引用总数 | 328 968 | **328 967** |
| 未解析 | 1 610 | 1 609 |
| 发现 | 20 566 | **20 566** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44585.39 | **44585.39** |

**关掉的 1 处缺口**是 typed dictionary 的基类：类派生自语言里那个字典，而模型没有持有的基类不是模型
的缺口。**少了的 -23 个属于类的属性**是同一件事从类这一侧看的样子：typed dictionary 的字段是它实例
的属性，不是类自己的属性，于是属于类的属性数少了这么多，而类型的属性数不变。

代码的行数不动：typed dictionary 没有自己的构造器，标准库的工厂造出这个类。

**第十五轮：体绑定的那个名字。** 一个体绑定它用到的名字：循环绑定它的目标的名字，推导式绑定它的生成器的
名字，lambda 绑定它的参数的名字。抽取器走了循环的体、走了推导式的体、也走了 lambda 的体，却既不走循环的目标，也不
走生成器的目标，更不记下 lambda 的参数 —— 于是体绑定的那些名字不在持有这个体的成员的作用域里。前端于是去工程里的
类里找这样一个名字 —— 而工程里同名的类是另一个类：调用一个类没有的成员被报成模型的缺口，而类确实有的成员却被连到
够不到它的体上。

本轮的语料是 **Python 3.15 标准库** —— 与前几轮同一份语料 —— 在同一台机器上量了两次，两次之间唯一的差别是代码
的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 16 016 | **16 016** |
| 属于类的属性 | 6 944 | **6 944** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 225 592 | **225 521** |
| 类型引用 | 4 642 | **4 642** |
| 引用总数 | 328 967 | **328 765** |
| 未解析 | 1 609 | 1 574 |
| 发现 | 20 566 | **20 564** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44585.39 | **44577.39** |

**关掉的 35 处缺口**是体对自己的名字发起的调用与读：模型没有这样的名字的类型，而够不到模型所持之物的
调用是语言的一个限制，不是模型的缺口。**少掉的 71 条边**是错边：工程里有的那个类的成员被连到够不到它的体
上，而对那个类的属性的读被记成了对那个属性的访问。

代码的行数不动：一个体绑定一个名字，那个名字是体的一个名字。

**第十六轮：定义绑定的那个名字。** 一个体可以声明自己的类或函数，而声明把它的名字绑在持有它的那个体里：
「class Inner: ...」把名字「Inner」绑在那里，「def helper(): ...」也一样。抽取器读一个成员的体，却走过体里声明的
那个定义：定义绑定的那个名字不在这个体的作用域里。前端于是去工程里的类里找这样一个名字 —— 而工程里同名的类是
另一个类：体持有的成员被报成模型的缺口，而工程里那个类持有的成员却被连到够不到它的体上。

本轮的语料是 **Python 3.15 标准库** —— 与前几轮同一份语料 —— 在同一台机器上量了两次，两次之间唯一的差别是代码
的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **65 960** |
| 类型的属性 | 16 016 | **15 996** |
| 属于类的属性 | 6 944 | **6 944** |
| 全体成员的复杂度之和 | 215 597 | **215 597** |
| 模型的边 | 225 521 | **225 365** |
| 类型引用 | 4 642 | **4 642** |
| 引用总数 | 328 765 | **327 897** |
| 未解析 | 1 574 | 1 210 |
| 发现 | 20 564 | **20 559** |
| 暴露状态判据 | 171 | **171** |
| QDI | 44577.39 | **44555.19** |

**关掉的 364 处缺口**是体对自己的定义所绑定的名字发起的调用与读：模型没有这样的名字的类型，而够不到模型
所持之物的调用是语言的一个限制，不是模型的缺口。**跟着一同少掉的引用**也是这一类：够不到模型所持之物的引用不是
模型的引用。**少掉的 156 条边**是错边：工程里那个类的成员被连到够不到它的体上，而对那个类的引用成了对一个
体够不到的类的引用。

代码的行数不动：一个定义绑定一个名字，那个名字是体的一个名字。

**第十七轮：体声明的那个定义是成员。** 一个体可以声明自己的函数，而那个声明就是模型里的一个成员：这个成员的名字带着持有它的那个成员的名字，
所以体 "total" 里声明的定义 "add_line" 是类里的成员 "total.add_line"。抽取器读一个成员的体时越过了体声明的那个定义，于是定义的体从未被遍历：
它里面的调用、读取和判定点在模型里全都不存在。Python 3.15 的标准库里有 **7 621** 个这样的定义，它们的体里有 **16 758** 个调用：
模型一个体都不持有，于是那些调用一个也不在模型里。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **9 220** |
| 模型里的成员 | 65 960 | **73 616** |
| 类型的属性 | 15 996 | **16 007** |
| 属于类的属性 | 6 944 | **6 944** |
| 全体成员的复杂度之和 | 215 597 | **238 560** |
| 代码行数 | 804 825 | **803 985** |
| 模型的边 | 225 365 | **233 934** |
| 类型引用 | 4 642 | **4 804** |
| 引用总数 | 327 897 | **341 503** |
| 未解析 | 1 210 | 1 275 |
| 发现 | 20 559 | **21 157** |
| 暴露状态判据 | 171 | **170** |
| QDI | 44555.19 | **46393.34** |

**模型里的成员**因为体声明的那些定义而变多：体里的每个定义现在都是一个成员，而那个成员的名字带着持有它的成员的名字。
**复杂度**跟着它们一起变多：一个定义的判定点只数一次，在定义里数，不在持有它的那个成员里数。
**引用**因为那些定义的体里做出的调用和读取而变多：它们此前不在模型里，现在它们是模型的引用。

**代码的行数**少了 **840** 行：一个定义的行属于这个定义，而不属于持有它的那个成员，所以每一行只数一次 —— 而一个体可以把同名的一个定义声明两次，
模型只持有那个名字的一个成员，于是它不持有的那一个的行不属于任何成员。

此前那 **1 210** 处缺口一处未动：新增的 65 处是本轮才看得见的那些体的缺口 —— 它们都在一个定义里面 —— 而且占比与语料里其余的缺口一样
（13 606 条新引用里有 65 处，此前 327 897 条里有 1 210 处）。

**第十八轮：体声明的那个类是类型。** 一个体可以声明自己的类，而那个声明就是模型里的一个类型：那个类型的名字带着持有它的成员的名字，
所以体 "total" 里声明的类 "Line" 是类型 "Order.total.Line"。抽取器读一个成员的体时越过了体声明的那个类，于是那个类在模型里全都不存在：
它的成员、它们的调用和它们的复杂度全都丢了。Python 3.15 的标准库里有 **6 486** 个这样的类，它们的体里有
**4 941** 个方法和 **4 038** 个调用：模型一个都不持有，于是那些调用一个也不在模型里。
模型把它们中的 **6 190** 个持有为类型：源码在函数的体里有 **6 486** 个这样的类，在体声明的类里还有 **36** 个，
其中 **332** 个与同一个体里的另一个类同名，模型只把它们持有一个类型。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 9 220 | **15 410** |
| 模型里的成员 | 73 616 | **78 851** |
| 类型的属性 | 16 007 | **20 325** |
| 属于类的属性 | 6 944 | **9 517** |
| 全体成员的复杂度之和 | 238 560 | **250 562** |
| 代码行数 | 803 985 | **790 439** |
| 模型的边 | 233 934 | **247 864** |
| 类型引用 | 4 804 | **12 203** |
| 引用总数 | 341 503 | **362 879** |
| 未解析 | 1 275 | 1 762 |
| 发现 | 21 157 | **23 814** |
| 暴露状态判据 | 170 | **200** |
| QDI | 46393.34 | **53480.62** |

**模型里的类型**因为体声明的那些类而变多：体里的每个类现在都是一个类型，而那个类型的名字带着持有它的成员的名字。
**成员**跟着它们一起变多，因为这样的类的那些方法是它的成员。
**引用**因为那些方法的体里做出的调用和读取而变多：它们此前不在模型里，现在它们是模型的引用。

**代码的行数**少了 **13 546** 行：一个类的行属于这个类，而不属于持有它的那个成员。类型自己不带行，
所以一个类体里没有任何成员持有的那些行哪儿也不计数 —— 工程里别的每一个类都是这样。这一轮之前，
这些行被算成持有那个类的那个函数的行，可它们不是那个函数的行。标准库里这些类体一共跨 **27 225** 行，
它们的成员持有其中 **13 885** 行，**13 340** 行是类体自己的行。

**第十九轮：体声明的类的基类是那个体的名字。** 体声明的类可以再从另一个类派生，而它写下的基类名是那个体的名字：
那个体可以自己声明那个类，那个名字也可能是那个体的局部变量。前端到工程的类里去找那个基类，于是那个体绑定的基类 ——
那个体的参数、或者那个体持有的变量 —— 被报成模型的缺口，可模型本就不为体的一个局部变量持有类型。

Python 3.15 的标准库里有 **6 486** 个体声明的类，它们的 **4 359** 个基类是：**3 172** 个是光秃秃的名字 ——
**1 737** 个是语言的内置类型，**832** 个是同一个体声明的类，**94** 个是模块的类，**130** 个是那个体绑定的名字，
**379** 个指别的东西 —— 另有 **658** 个写着模块的前缀，**170** 个写着接收者，**359** 个写成表达式。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 325 | **20 319** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 247 864 | **247 869** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 879 | **362 737** |
| 未解析 | 1 762 | 1 613 |
| 发现 | 23 814 | **23 791** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53480.62 | **53268.55** |

**缺口**少了 **149** 处：其中 103 处是体绑定的那些基类 —— 体绑定的名字是那个体的局部变量，模型不为它持有类型，
所以它不在模型里并不是模型的缺口 —— 另 46 处是嵌套函数的体里做出的调用与读取。

**成员的路径**现在是抽取器的一条事实（`ast_dump.py:1344-1350`）：拥有它的类的名字在前，所以体 "run" 里声明的
定义 "helper" 是成员 "Order.run.helper"。前端原先从成员的名字和它所属类的名字推出那条路径，于是被另一个成员的体
声明的成员带着错的路径：嵌套函数的体声明的类在声明它的那个体里哪儿也不存在，对它的调用是模型的缺口。

**继承边**少了 **19** 条：其中 363 条没了、344 条新的。没了的那 363 条里，有 343 条原先指向工程里同名的那个类 ——
其中 321 条在别的模块里、22 条在同一个模块里 —— 而同一个体声明的那个类是另一个类：这 343 条现在指向的正是那个体声明的类。
另 20 条没了却没有新的边顶上：那是体绑定的名字做的基类，而工程里同名的那个类是另一个类。还有一条边是原先没有、现在才有的。

**第二十轮：调用的接收者只有在方法绑定它的时候才是声明那个方法的类。** 方法会绑定它的接收者：方法的第一个
参数就是接收者，而声明那个方法的类就是它的类型。不绑定接收者的方法 —— 「def run(helper, value)」—— 把名字「self」
留成了自由名：那个名字属于持有这个方法的体，它所指的对象就是那个体的对象。前端却仍然把接收者读成声明那个方法的
类，于是自由名的调用被报成模型的缺口，而体绑定的那个名字的调用被连到了那个类并不持有的成员上。

Python 3.15 的标准库里有 **1 229** 处调用的缺口，其中 **90** 处站在不绑定接收者的方法里。另外 **1 139** 处站在绑定
接收者的方法里，那是另一回事：持有它们的类是标准库在运行期建出来的类（「type(name, (Mixin, TestCase), {...})」），
模型不持有它，而调用点到的那个成员是模型在别处持有的一个类的成员。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的
差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 319 | **20 318** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 247 869 | **247 949** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 737 | **362 768** |
| 未解析 | 1 613 | 1 582 |
| 发现 | 23 791 | **23 801** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53268.55 | **53273.15** |

**缺口**少了 **31** 处，**引用**多了 **31** 条：接收者是自由名的那些调用现在够到了那个体持有的成员，而名字的那条
链是从作用域的类型走起来的，于是此前前端说不出主人是谁的那些调用现在被数上了。

**成员的作用域**就是持有它那个体的成员：体声明的类站在那个成员的体里，体声明的定义也一样（`scopeOf`，
PythonResolver.java:5078-5108）。作用域是按成员在模块里所处的路径找到的（`pathOf`，:607-615），而持有体声明的
那个类的成员由解析器收着（`indexHolders`，:516-546）。绑定接收者的成员的作用域是声明它的那个类，不绑定接收者的
成员的作用域是持有它的那个成员的作用域（`scopeType`，:5027-5053）。模块的类的体由模块持有，而模型说不出模块的
自由名指的是什么。

**调用的边**从 112 708 变成 **112 749**：其中 43 条是新的，它们是体声明的那些类的调用 —— 体
"test_store_attr_type_cache" 声明的类 "X" 调用着那个测试所派生的类的 "assertEqual"，模型现在持有它了。另有 2 条
没了，那是走错的边：体 "dumps" 声明的类 "PersPickler" 持有方法 "persistent_id(subself, obj)"，它不绑定接收者，
而自由名 "self.persistent_id" 的调用被连到了那个类自己的方法上 —— 那个类调用了自己，可它并不调用自己。

**类型的属性**少了 **1** 个：不绑定接收者的方法写在接收者上的那个属性，现在是作用域的那个类的属性了，而作用域的
那个类可能已经持有它。

**第二十一轮：运行期建出来的类与它派生的那些类组装到一起。** 类可以在运行期建出来 —— 「type(name, (Mixin,
TestCase), {...})」或者「types.new_class(name, bases)」—— 建出来的那个类继承自这次调用点名的那些类。模型不为这样的
类持有类型，于是它的体里做出的调用点名的成员没有任何模型里的类型持有：那个调用是模型的缺口。

Python 3.15 的标准库里有 **1 229** 处调用的缺口，其中 **1 139** 处站在运行期建出来的类里。mixin 的类是工程里的类，
跟这个 mixin 组装到一起的那个测试的类也是工程里的类，可是这次调用建出来的那个类两者都不是：模型不为它持有类型，
而它的体里的调用「self.assertEqual(...)」点名的成员，模型是在别处持有的。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的
差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 318 | **20 318** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 247 949 | **248 826** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 768 | **362 852** |
| 未解析 | 1 582 | 849 |
| 发现 | 23 801 | **23 801** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53273.15 | **53272.95** |

**缺口**少了 **733** 处，**引用**多了 **84** 条：运行期建出来的那些类做出的调用，现在够到了跟它们组装到一起的那些
类的成员；而抽取器把循环绑定的那个值记成事实（`ast_dump.py:1697-1710`），于是那种变量上的调用的接收者现在是
工程里的一个类型，此前前端说不出主人是谁的那些调用现在被数上了。

**运行期组装到一起的那些类**由解析器收在那个类旁边（`addRuntimeSibling`，PythonResolver.java:6891-6899）。
前端从建类的那次调用上读出基类的元组（`linkRuntimeClasses`，PythonFrontend.java:1775-1831），基类的名字到绑定
它的那个体里去找（`runtimeBases`，:1891-1939；`runtimeBase`，:1941-2011），参数在调用点不说时所持的值现在
是抽取器的一条事实了（`ast_dump.py:1348`、`:1355`），于是「def specialize(base=TestCase)」说的是它说的事。
模块自己做出的调用也是事实（`ast_dump.py:3411`），因为建类的那次调用常常站在模块里而不是成员里。成员到组装到
一起的那个类的祖先里去找（`runtimeAncestors`，PythonResolver.java:6909-6913；`runtimeMembers`，
:6952-6958）。

**调用的边**从 112 749 变成 **113 285**：其中 536 条是新的，而且每一条都指向「unittest.TestCase」的一个成员 ——
「assertEqual」201 次、「assertRaises」75 次、「assertIs」53 次、「assertTrue」28 次、「assertIsNone」22 次、
「assertFalse」18 次、「assertIn」与「assertNotIn」各 16 次、「assertHasAttr」16 次、「subTest」15 次、
「addCleanup」9 次、「skipTest」9 次、「assertIsInstance」9 次、「fail」6 次。持有它们的是标准库组装 mixin 时用到的那
几个类：「test.test_importlib.FactoryTests」73 条、「test.test_concurrent_futures.ProcessPoolExecutorTest」39 条、
「PEP3147Tests」29 条、「AnyDBMTestCase」28 条。**语料里没有一条边没了**，新添的 341 条引用边也都指向
「unittest.TestCase」。

**第二十二轮：运行期建出来的那个类带着它的祖先，基类的元组是按槽位读的。** 类可以在运行期建出来 —— 「type(name,
(Mixin, TestCase), {...})」或者「types.new_class(name, bases)」—— 建出来的那个类继承自这次调用点名的那些类。关于它还有两件事
是错的，而标准库把两件事都露了出来。

第一件是祖先。建出来的那个类的方法解析顺序里站着那些基类，基类的祖先也在里面：从另一个 mixin 派生的那个 mixin，它的祖先也在
建出来的那个类的方法解析顺序里。解析器把互相组装到一起的那些类收在那个类旁边，于是那个祖先的体什么也够不到。Python 3.15 的
标准库里有 **97** 处这样一个体里做出的调用，此前每一处都是模型的缺口。

第二件是基类的元组。基类写成一个元组，元组的每个槽位上站着一个类。一个被用好几个类调用的辅助函数，一次给它的参数一个类，
那些类是先后建出来的那些类的基类：它们不是同一个类的基类，它们也不该互相组装到一起。体还可以把同一个名字写下好几遍：标准库
里那个建出测试的类的辅助函数把「base = unittest.TestCase」写下，又把「base = base[kind]」也写下，而只读最后一个值的前端，
对元组的第二个槽位什么也没读到。前端把那个元组当成一张类的清单读，把清单里的每一个类都跟其余每一个类组装到一起，于是同一个
槽位上的那些类被互相组装到了一起：模型持有并不存在的关系。「test/test_collections.py」里那个校验抽象方法的函数被用十七个不同
的类调用，模型于是持有那十七个类之间的 **272** 组关系。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码
的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 318 | **20 318** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 248 826 | **248 998** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 852 | **362 868** |
| 未解析 | 849 | 752 |
| 发现 | 23 801 | **23 801** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53272.95 | **53272.95** |

**缺口**少了 **97** 处，**引用**多了 **16** 条：mixin 的祖先们做出的调用，现在够到了跟这个 mixin 组装到一起的那个类的成员。
这 97 处缺口全是标准库的测试里的体做出的调用，而语料里没有一处新缺口。

**祖先**把关系带在身上（`addRuntimeSibling`，PythonResolver.java:6896-6925）：运行期组装到一起的那些类，跟那个类的祖先
也组装到一起，因为建出来的那个类的方法解析顺序里站着它们。

**基类的元组**是按槽位读的（`linkRuntimeClasses`，PythonFrontend.java:1790-1851；`runtimeBases`，:1907-1946；
`combine`，:1950-1987；`runtimeBase`，:1998-2069；`parameterValues`，:2120-2166）：可能站在同一个槽位上的那些类是
那个槽位的候选，站在两个槽位上的那些类组装到一起。体把同一个名字写下好几遍时，每一个值都被读到（`writtenValues`，
:2071-2118），标准库那个辅助函数在元组的第二个槽位上又拿回了测试的那个类。

**调用的边**从 113 285 变成 **113 383**：其中 98 条是新的，而且每一条都指向「unittest.TestCase」的一个成员 —— 「assertEqual」26 次、
「assertRaises」22 次、「assertIsNone」9 次、「assertGreater」7 次、「skipTest」5 次、「assertIn」5 次、「assertIsNotNone」4 次、
「assertHasAttr」4 次、「assertIsSubclass」3 次、「assertIs」2 次、「addCleanup」2 次、「assertWarns」2 次，以及
「__init__」「addClassCleanup」「assertFalse」「assertIsInstance」「assertTrue」「enterContext」各 1 次。引用的边从 57 833 变成
**57 907**。**语料里没有一条边没了**，而平铺读那个元组时画错的那一条边 —— 标准库的测试里那次「f.close()」的调用站在了类
「Coroutine」的「close」上，而语料里没有哪两个类有那关系 —— 也没了。

**第二十三轮：Python 的数据模型写在对象上的那些元数据被当成了模型的缺口。** 解释器会把元数据写在对象上：类上的注解、槽位、弱引用与抽象方法，类的类型参数与它建起来时的基类，函数上的代码、全局、缺省值与闭包，以及生成器上的代码与帧。这些都不是工程自己写下的，于是模型不为它们持有属性，而前端把它们被读到的每一处都报成了模型的缺口。

Python 3.15 的标准库里有 **281** 处属性的缺口，其中 **106** 处是这一类：类的元数据 **79** 处（「__annotations__」20、「__type_params__」15、「__abstractmethods__」12、「__slots__」9、「__weakref__」9、「__parameters__」6、「__static_attributes__」6、「__orig_bases__」2），函数的元数据 **21** 处（「__code__」4、「__globals__」4、「__objclass__」4、「__defaults__」3、「__kwdefaults__」3、「__closure__」2、「__func__」1），生成器的元数据 **6** 处（「gi_code」2、「gi_frame」2、「cr_frame」2）。

这些数字的背后有一个语言的事实。读一个属性只有在前端知道它的主人是谁时才算是缺口：体里读「Shape.__annotations__」知道主人，因为「Shape」是工程里的类；体里读「given.__code__」则对「given」一无所知，除非调用点递给它一个工程里的对象。回归测试的样例说的正是这件事：样例里那个辅助函数是被工程里的对象调用的（「read(callback)」），而没人调用的那个辅助函数读的属性根本不是缺口 —— 不是因为模型持有那个属性，而是因为前端从来不知道它的主人是谁。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 318 | **20 310** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 248 998 | **248 989** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 868 | **362 987** |
| 未解析 | 752 | 646 |
| 发现 | 23 801 | **23 806** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53272.95 | **53291.47** |

**缺口**少了 **106** 处，**引用**多了 **119** 条：读语言的元数据现在算一条引用，而且算作已解析。属性的缺口从 281 变成 **175**，而那个点名了整份语料每一处缺口的探针说的也是同一件事：**104** 个位置被合上，而一处新缺口也没有。（两个数不一样，是因为探针按「种类、文件、行、名字」点名一个位置，而「pydoc.py」里有两处缺口各自站在同一行上。）

**属性的边**从 45 583 变成 **45 574**：少掉的那 9 条正是站在语言的元数据上的 —— 类的注解、类的类型参数、生成器的代码与状态、函数的注解 —— 而一条新的也没有。**类型的属性**少了 **8** 个：有七个类型原本持有一个模型替它造出来的属性 —— 类读自己的元数据时，前端造了一个字段出来，好让那次访问有东西可站；那些元数据是语言写下的，于是模型现在不为它们持有字段，而那次访问站在类型本身。

**发现**从 23 801 变成 **23 806**：`DATA_CLASS` 是 999 而不是 1000，`FEATURE_ENVY` 是 128 而不是 121，`MIDDLE_MAN` 是 487 而不是 488。

**修法**是解析器里的三份清单（「CLASS_ATTRIBUTES」，PythonResolver.java:6664；「FUNCTION_ATTRIBUTES」，:6686；「GENERATOR_ATTRIBUTES」，:6698）与 `isBuiltinAttributeOf`（:6743）里的一行：语言写下的那些属性，像此前已知的那些属性一样被回答。回归测试是 PythonDataModelAttributeTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第二十四轮：装饰器复制到它装饰的那个类上的成员原本不是那个类的成员。** 装饰器可以把一个类的成员复制到它装饰的那个类上：「add_configure_tests(StandardOptionsTests)」把它点名的那个类的成员写进它装饰的那个类。被装饰的那个类在运行期持有那些成员，而被复制的那个成员的体跑在被装饰的那个类上：它调用的那个成员就是那个类的成员，而模型不为它持有任何成员。

Python 3.15 的标准库里有 **368** 处调用的缺口，其中 **154** 处是这一类：名字「create」64 次、「checkParam」19 次、「checkColorParam」15 次、「checkPixelsParam」10 次、「checkInvalidParam」7 次、「assertEqual」5 次、「checkBooleanParam」5 次、「checkEnumParam」5 次、「checkReliefParam」5 次、「checkImageParam」4 次、「checkIntegerParam」4 次、「checkParams」4 次、「checkCommandParam」3 次、「checkVariableParam」2 次、「assertIsInstance」1 次、「checkCursorParam」1 次。被复制的是 tkinter 的测试的那些 mixin：「test/test_tkinter/widget_tests.py」里站着类「PixelOptionsTests」与类「StandardOptionsTests」，它们的体调用「self.create()」与「self.checkParam(...)」—— 那是持有测试的那个类的成员，而不是 mixin 的成员。

这些数字的背后有一个语言的事实，也正是前端自己猜不出来的原因。装饰器是一个函数，它拿到它装饰的那个类，它可以对那个类做任何事。前端说不出一个装饰器做什么，除非那个装饰器的体说出它：「add_configure_tests」的体把它拿到的那个类的一个成员写进装饰器拿到的那个类上，而前端从那个体里读出的就是这些。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 310 | **20 310** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 248 989 | **249 118** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 987 | **362 987** |
| 未解析 | 646 | 492 |
| 发现 | 23 806 | **23 807** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53291.47 | **53292.48** |

**缺口**少了 **154** 处，而**引用**没有变：那些 mixin 的体做出的调用本来就是模型的引用，只是模型不为它们持有成员；现在模型持有它们了。那个点名了整份语料每一处缺口的探针说的也是同一件事：**154** 个位置被合上，而一处新缺口也没有。

**调用的边**从 113 383 变成 **113 450**：新添的 67 条从那些 mixin 的体指向持有它们的类的成员，而语料里没有一条边没了。其余合上的 87 处缺口没有画边：好几个类都持有那个成员，前端说不出那次调用够到的是哪一个 —— 走错的边比没有边更糟。

**修法**是抽取器的两条事实与前端的一步：类的装饰器是哪些调用（「decorator_calls」，ast_dump.py:1195），以及一个函数把哪个参数的成员复制到它拿到的那个对象上（「copies_members」，:1217）；而前端把装饰器点名的那个类跟装饰器装饰的那个类组装到一起（「linkCopiedClasses」，PythonFrontend.java:1843；「linkCopiedClass」，:1882；「decoratorFunction」，PythonResolver.java:991）。回归测试是 PythonCopiedMemberTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第二十五轮：标准库的机制写在类上的那些元数据被当成了模型的缺口。** 数据类的装饰器把类的字段与它的参数写在它上面，还把模式匹配用的那些字段名写在它上面；类型字典的工厂把必填的键与可选的键写在它上面；typing 的标记把它自己的标记写在它装饰的那个类上。这些都不是工程自己写下的，于是模型不为它们持有属性，而前端把它们被读到的这件事报成了模型的缺口。

Python 3.15 的标准库里有 **175** 处属性的缺口，其中 **22** 处是这一类：模式匹配的名字「__match_args__」5 次，类型字典的键「__total__」3 次、「__optional_keys__」3 次、「__required_keys__」3 次，typing 的标记「__no_type_check__」3 次，数据类的参数「__dataclass_params__」2 次，枚举成员的映射「__members__」2 次，数据类的字段「__dataclass_fields__」1 次。

这些数字的背后是语言的事实。数据类的装饰器在运行期把那个类建出来，并把它建出来的东西写在它上面：「__dataclass_fields__」装着类的字段，「__dataclass_params__」装着装饰器拿到的那些参数。它还把模式匹配用的那些字段名（「__match_args__」）写在上面 —— 除非它被告知不要写（「@dataclass(match_args=False)」），那时这个类一个也没有。类型字典的工厂同样在运行期把那个类建出来，并把必填的键（「__required_keys__」）、可选的键（「__optional_keys__」）与是不是每个键都必填（「__total__」）写在它上面。typing 的标记（「@no_type_check」）把它自己的标记（「__no_type_check__」）写在它装饰的那个类上，也写在那个类的成员上。枚举的机制把类的成员映射（「__members__」）写在它上面。

有一条规则把这些全串起来：属性的查找会走过这个类所派生的那些类，所以一个从那一类的类派生出来的类同样持有那些元数据。基类可以带着泛型类型的类型参数写出来 —— 「class B(A[int])」派生的是那个类「A」—— 而它点名的那个类就是元数据的来处。一个体里声明的类同样是工程的类，前端在持有那个体的那些类里找它。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 310 | **20 310** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 118 | **249 118** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 362 987 | **363 052** |
| 未解析 | 492 | **470** |
| 发现 | 23 807 | **23 814** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53292.48 | **53314.44** |

**缺口**少了 **22** 处，而**引用**从 362 987 变成 **363 052**。那 22 处读元数据的缺口，现在模型持有它们了。另外 65 处以前根本没有被计数：一个持有模型没有的祖先的类，那个属性可能是那个祖先的，所以前端对那次读什么也没说 —— 而机制是把那些元数据写在这个类自己身上的，所以前端现在知道得更多，把那次读记成一条它解析出来的引用。那个点名了整份语料每一处缺口的探针说的也是同一件事：**22** 个位置被合上，而一处新缺口也没有。

**模型的边**仍然是 249 118：语料里没有一条边没了，也没有一条新添。机制是在运行期把那些元数据写在类上的，而模型不为它们持有属性，所以对它们的读不画边。它们被记成它们本来的样子 —— 数据访问 —— 而那正是发现数字动起来的原因：方法的环境嫉妒从 128 变成 **134**，耦合从 134 变成 **135**。

**修法**是抽取器的四条事实与前端的一步：每个类的种类（「dataClass」「typedDict」「matchArgs」「noTypeCheck」，ast_dump.py:1228；「disables_match_args」，:990；「is_no_type_check」，:1011）；而前端把这些种类的类与从它们派生的类标记出来（「linkMachineryTypes」，PythonFrontend.java:922；「baseTypeOf」，:996；「markDataClassType」，PythonResolver.java:6868；「markTypedDictType」，:6892；「markMatchArgType」，:6913；「markNoTypeCheckType」，:6938）。回归测试是 PythonMachineryMetadataTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第二十六轮：源码拐弯指到的那个类原本不是模型里的类。** 类可以在另一个类里声明出来，而拿这样的类当基类的那个类是通过声明它的那个类来点名它的：「class Order(Holder.Inner)」。模型里没有这个名字的类，于是那个类的基类成了模型的缺口。类也可以在运行期建出来，而建出来的那个类持有跟它组装到一起的那些类的属性：mixin 持有属性「executor_type」，跟这个 mixin 组装到一起的那个类的体去读它。模型里持有 mixin 的属性，但那个类的体什么也够不到，于是那次读成了模型的缺口。

Python 3.15 的标准库里有 **470** 处缺口，其中 **32** 处是这一类：通过声明它的那个类点名的基类「Test.LoggingTestCase」11 次，以及在运行期跟另一个类组装到一起的那个类的属性「executor_type」21 次。

这些数字的背后是语言的事实。一个类在里面声明出来的那个类同样是工程的类，而那个类的名字带着声明它的那个类的名字：模型把它收在「Outer.Inner」这个名字下，拿它当基类的那个类够得到它。在运行期建出来的那个类 ——「type(name, (Mixin, TestCase), {...})」—— 的方法解析顺序里站着那些基类，于是它持有跟它组装到一起的那个 mixin 的属性：测试那个类的体去读「self.executor_type」，而 mixin 持有它。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 310 | **20 301** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 118 | **249 152** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 363 052 | **363 085** |
| 未解析 | 470 | **438** |
| 发现 | 23 814 | **23 838** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53314.44 | **53362.12** |

**缺口**少了 **32** 处，而**引用**从 363 052 变成 **363 085**。那 32 处基类与读，都是模型现在持有的引用。那个点名了整份语料每一处缺口的探针说的也是同一件事：**32** 个位置被合上，而一处新缺口也没有。

**模型的边**从 249 118 变成 **249 152**。少掉的那 26 条边站在模型替那个类自己造出来的属性上 —— 标准库的测试那个类的属性「executor」是那个 mixin 的属性，tkinter 的测试那个类的属性「OPTIONS」是跟它组装到一起的那个类的属性 —— 而新添的那 26 条边站在属性真正被声明的地方。除此之外新添的 34 条边是那个「另一个类所声明的类」带来的：其中 11 条是那个类的继承（「Foo -> Test.LoggingTestCase」），18 条是基类那条链够得到的调用（「unittest.TestCase.run」「unittest.TestCase.fail」与「unittest.TestCase.subTest」），5 条是对那个基类的引用。

**修法**是解析器的两次查找与前端的两步：通过声明它的那个类点名的那个基类（「nestedBaseType」，PythonResolver.java:3923），在运行期跟一个类组装到一起的那些类的属性（「runtimeFields」，:7357），以及前端把那样的引用记成已解析的引用却不画边（PythonFrontend.java:2922 与 :3299）。回归测试是 PythonIndirectClassTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第二十七轮：工厂在运行期给建出来的那个类的那些属性原本是模型的缺口。** 工厂可以在运行期建出一个类并给它属性：「setattr(cls, name, value)」就是这么做的，而那些属性的名字就是传到工厂这里的关键字参数的名字：「test_both(Order, __import__=util.__import__)」给那个类属性「__import__」。工厂是从哪个类建出另一个类的，被建出来的那个类就在运行期持有那些属性，而那个类的体去读它们：mixin 去调「self.__import__()」，而从它建出来的那个类持有那个属性。模型里没有这个名字的属性，于是对它每一次调用都是模型的缺口。

Python 3.15 的标准库里有 **438** 处缺口，其中 **79** 处是这一类：属性「__import__」**62** 次，「InspectLoaderSubclass」**6** 次，「ExecutionLoaderSubclass」**4** 次，「SourceOnlyLoaderMock」**3** 次，「machinery」两次，「LockType」一次与「loader_mock」一次。

这些数字的背后是语言的事实。一个关键字参数点着它所站的那个参数，而一个收关键字参数字典的参数持有调用点起的每一个键：「def test_both(cls, **kwargs)」持有每一次调用点的「kwargs」的键。一个解包字典的调用把它每一个键都传下去，于是那些键顺着调用链往下走：「test_both」把它们传给「split_frozen」，「split_frozen」再把它们传给「specialize_class」，后者用「setattr(specialized, attr, value)」把它们写在自己建出来的那个类上。在运行期建出来的那个类在方法解析顺序里站在它的基类前面，于是基类的体够得到从它建出来的那个类的那些属性。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 301 | **20 252** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 152 | **248 949** |
| 类型引用 | 12 203 | **12 203** |
| 引用总数 | 363 085 | **363 124** |
| 未解析 | 438 | **359** |
| 发现 | 23 838 | **23 842** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53362.12 | **53365.32** |

**缺口**少了 **79** 处，而**引用**从 363 085 变成 **363 124**。那 79 处调用与读，都是模型现在持有的引用。那个点名了整份语料每一处缺口的探针说的也是同一件事：**79** 个位置被合上，而一处新缺口也没有 —— 那 62 处对「__import__」的调用、6 处对「InspectLoaderSubclass」的调用、4 处对「ExecutionLoaderSubclass」的调用、3 处对「SourceOnlyLoaderMock」的调用、2 处对「machinery」的读、1 处对「LockType」的调用与 1 处对「loader_mock」的调用。

**模型的边**从 249 152 变成 **248 949**。少掉的那 203 条边全都是对那 49 个属性的读 —— 模型替那些读它们的类造出来的「util」「machinery」「init」「importlib」「InspectLoaderSubclass」与「ExecutionLoaderSubclass」—— 而那些属性属于在运行期建出来的那个类，不属于被写下来的那个类。语料里没有一条边是新添的，也没有别的边没了。**类型的属性**从 20 301 变成 **20 252**：模型少造了 49 个属性。发现从 23 838 变成 **23 842**，新添的四条是四条中间人的发现。

**修法**是抽取器的两条事实、签名上的一条与前端的两步：一次调用的关键字参数的名字与它解包的那些字典的名字（「keyword_names_of」与「unpacked_names_of」，ast_dump.py:148 与 :160），说得出一个参数收的是关键字参数字典的那个标志（「kwargs」，:1646），顺着把那个字典一路传下去的调用链走的前端（「runtimeAttributes」，PythonFrontend.java:2149；「keywordNames」，:2282），把那些属性记在运行期建出来的那个类所来自的那些类上的解析器（「addRuntimeAttributes」，PythonResolver.java:7414；「hasRuntimeAttribute」，:7454），以及把那样的引用记成已解析的引用却不画边的前端（PythonFrontend.java:3162 与 :3551）。回归测试是 PythonFactoryClassTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第二十八轮：指向工程里某个模块的那个名字原本指不到模型里的类。** 模块可以把一个名字绑到工程里的模块上：「ET = import_fresh_module('xml.etree.ElementTree')」把名字「ET」绑到模块「xml.etree.ElementTree」上，而名字「ET.Element」点名的就是那个模块里的类「Element」。一个名字被绑到的值可以是另一个名字，而声明了 global 的函数体会把它给出的值绑到那个名字上：「global ET」让那个名字成为模块的名字。模型里没有这个名字的类，于是那个基类成了模型的缺口。

Python 3.15 的标准库里有 **359** 处缺口，其中 **30** 处是这一类：基类「ET.Element」**12** 次，「ET.TreeBuilder」**4** 次，「c_coll.OrderedDict」**4** 次，「py_coll.OrderedDict」**4** 次，「ET.XMLParser」**3** 次，「c_functools.partial」一次，「py_functools.cached_property」一次与「py_functools.partial」一次。

这些数字的背后是语言的事实。一个调用可以把模块的名字收下再把它还回来：「import_fresh_module('xml.etree.ElementTree')」还回来的是模块「xml.etree.ElementTree」，而拿着它的那个名字就代表那个模块。模块的名字是由一次赋值绑上的，而它被给到的值可以是另一个名字，于是这些名字一路跟着走，直到有一个走到模块为止。声明了 global 的函数体绑的是模块的一个名字，而它给那个名字的值就是模块的一个值。类前面的那个名字点名的就是那个名字所代表的模块里的类，而那个名字拿着的值说的是它是哪个模块。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型里的类型 | 15 410 | **15 410** |
| 模型里的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的属性 | 9 517 | **9 517** |
| 全体成员的复杂度之和 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 248 949 | **249 326** |
| 类型引用 | 12 203 | **12 208** |
| 引用总数 | 363 124 | **363 566** |
| 未解析 | 359 | **329** |
| 发现 | 23 842 | **23 875** |
| 暴露状态判据 | 200 | **200** |
| QDI | 53365.32 | **53478.75** |

**缺口**少了 **30** 处，而**引用**从 363 124 变成 **363 566**。那 30 处基类，都是模型现在持有的引用。那个点名了整份语料每一处缺口的探针说的也是同一件事：**30** 个位置被合上，而一处新缺口也没有 —— 那 12 处以「ET.Element」为基类的类、4 处以「ET.TreeBuilder」为基类的类、4 处以「c_coll.OrderedDict」为基类的类、4 处以「py_coll.OrderedDict」为基类的类、3 处以「ET.XMLParser」为基类的类，以及 functools 里的那 3 处。

**模型的边**从 248 949 变成 **249 326**。新添的那 379 条边是模型现在持有的那 30 个基类，以及够到它们继承来的成员的调用与读：xml.etree 的那些测试用的类现在从标准库的类「Element」派生，而它们的体够得到它的那些成员（「xml.etree.Element.append」「xml.etree.Element.find」「xml.etree.Element.clear」以及其余的）。少掉的那 2 条边是类「Element」的方法「makeelement」对它自己那个类的调用：从它派生的一个类声明了名字是「__class__」的成员，而模型说不上是派生它的那些类里的哪一个持有那个成员，于是那次引用被记成已解析的引用，却不画边。**发现**从 23 842 变成 **23 875**：被拒绝的继承那 28 条、可分性变更那 3 条与另外三种各 1 条，都是那些持有它们被写下来时那些祖先的类，而推测性的通用性少了一条。

**修法**是抽取器的两条事实、契约上的两个组件与解析器的两次查找：一次调用的第一个参数是模块名时它还回来的那个模块的名字（「module_of_call」，ast_dump.py:182），函数体声明为 global 的那些名字与它给它们的值（「globalWrites」，:1727），带着模块名字的那个组件（「module」，PythonFacts.java:504 与 :520），把一个文件里的每个名字被绑到的值都交给解析器的前端（「nameBindings」，PythonFrontend.java:483），顺着这些值一直走到指向工程里模块的那个值为止的解析器（「moduleOfName」，PythonResolver.java:2979），以及类前面的那个模块的名字（「qualifierOf」，:3075）。Python 3.11 起语言写在每个对象上的那个方法也不是缺口了（「__setstate__」，:6878）。回归测试是 PythonModuleAliasTest（3 例）；回退修法后 3 例都失败，打开修法后 3 例全绿。

**第二十九轮：模块转手交出去的那个名字原本指不到模型里的成员。** 模块可以把一个名字转手交出去：「from .inner import *」把模块「inner」的每个名字绑到包的那个模块上，而模块「inner」可以自己用一次 import 绑住那个名字 ——「from base import compute」—— 或者用一个值绑住它 ——「compute = base.compute」。被转手交出去的名字的那次调用指得到它点名的成员，而模型里没有这个成员：那次调用是模型的缺口。

Python 3.15 的标准库里有 **329** 处缺口，其中 **18** 处是这一类：调用「compare_digest」**8** 次，「isfuture」**8** 次，「Binary」一次与「GenericAlias」一次。

这些数字的背后是语言的事实。一次 star import 绑住它点名的那个模块的每个名字，而那个模块可以自己用一次 import 绑住那个名字，于是那个名字就代表那次 import 绑住的东西。把一个名字绑到值上的模块说得出那个名字站在工程里的一个值上，而对这样一个名字的调用仍然是工程里的一次调用。转手给出的答案必须活过那次转手：模型持有那个值，而那个名字并不缺失于它。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 326 | **249 326** |
| 类型的引用 | 12 208 | **12 208** |
| 引用总数 | 363 566 | **363 566** |
| 缺口 | 329 | **311** |
| 发现 | 23 875 | **23 875** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

**缺口**少了 **18** 处，而别的什么都没动。那个点名了整份语料每一处缺口的探针说的也是同一件事：**18** 个位置被合上，而一处新缺口也没有 —— 那 8 处对「compare_digest」的调用、8 处对「isfuture」的调用、1 处对「Binary」的调用与 1 处对「GenericAlias」的调用。被合上的那些调用够到的是工程里的一个值，而不是工程里的一个成员，于是**边**仍是 **249 326**，**引用**仍是 **363 566**，**发现**仍是 **23 875**。

**修法**是模块绑住一个名字时给出的那个答案（「ImportedMember」，PythonResolver.java:2133），一次 star import 向它点名的那个模块提出的那个问题（「starredMember」，:2259），以及把一个最终站在工程里的值上的名字的那次调用记成已解析的引用的前端（PythonFrontend.java:3768）。回归测试是 PythonModuleHandOffTest（3 例）；回退修法后 3 例都失败，打开修法后 3 例全绿。

**第三十轮：模块里被函数体读到的那个函数原本指不到模型里的成员。** 模块的成员是它的全局变量与它的类，而函数体也可以读到它的函数：「shlex.quote」读到模块「shlex」的函数「quote」，而模型持有那个函数。接收者的名字也可能与模块里那个类的名字一样 —— 模块「lexer」里就有着类「lexer」—— 这时接收者的名字指的是那个类而不是那个模块：import 把名字绑到模块上，而模块赢。模型里没有这个名字的成员，于是那次读成了模型的缺口。

Python 3.15 的标准库里有 **311** 处缺口，其中 **7** 处是这一类：对「quote」的读 **7** 次。

这些数字的背后是语言的事实。模块除了类与全局变量还持有函数，而函数体可以读到模块的一个函数再把它传下去：「self.assertRaises(TypeError, shlex.quote, 42)」读到了它。接收者的名字由 import 绑到模块上，而工程里那个带着同样简单名字的类是另一个类。函数不是数据：对它的读是一次引用而不是一次访问，与读一个类的方法时一样。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 326 | **249 326** |
| 类型的引用 | 12 208 | **12 208** |
| 引用总数 | 363 566 | **365 809** |
| 缺口 | 311 | **304** |
| 发现 | 23 875 | **23 875** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

**缺口**少了 **7** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**7** 个位置被合上，而一处新缺口也没有 —— 那 7 处对「quote」的读。**引用**从 363 566 变成 **365 809**：模型多数了 2 243 次引用 —— 那些它此前看不见的、对模块里那些函数的读 —— 而那 7 处曾是缺口的读，是模型现在持有的引用。**边**仍是 **249 326**，**发现**仍是 **23 875**：函数不是数据，于是对它的读是一次引用而不是一次访问，模型的依赖图不动。

**修法**是模块的函数的那次查找（「functionOfModule」，PythonResolver.java:1681）与向它要函数的读的路径（「recordModuleAccess」，PythonFrontend.java:3332）。回归测试是 PythonModuleFunctionReadTest（3 例）；回退修法后 2 例失败，打开修法后 3 例全绿。

**第三十一轮：点名内建类型的那个基类原本是模型的缺口。** Python 把它的内建写进解释器里：「dict」与「frozenset」没有 Python 源码。Python 3.15 新增的那些内建的名字 ——「frozendict」与「sentinel」—— 是语言的名字，而一个类可以从它们派生：「class FrozenDict(frozendict)」。模型知道这些名字，却不知道它们是类型，于是这一类的基类全都是缺口。

Python 3.15 的标准库里有 **304** 处缺口，其中 **10** 处是这一类：基类「frozendict」**9** 次与「sentinel」一次。

这些数字的背后是语言的事实。点名标准库里的那个类型的基类属于标准库而不属于工程，而模型里没有它的类型：那个基类不是缺口。语言的类型就是解释器写进自己身上的那些，而 Python 3.15 又往里写了两个：「frozendict」与「sentinel」。那些名字作为语言的名字是已知的，而一个作为类型的语言名字说的是：带着它的那个基类属于标准库。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是上一轮的代码，右边那一列是本轮的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 326 | **249 326** |
| 类型的引用 | 12 208 | **12 208** |
| 引用总数 | 365 809 | **365 799** |
| 缺口 | 304 | **294** |
| 发现 | 23 875 | **23 875** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53478.75 | **53478.75** |

**缺口**少了 **10** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**10** 个位置被合上，而一处新缺口也没有 —— 那 9 处以「frozendict」为基类的类与 1 处以「sentinel」为基类的类。**引用**从 365 809 变成 **365 799**：那十个点着标准库里的类型的基类既不算已解析的引用也不算未解析的引用，因为模型里没有它们的类型。**边**仍是 **249 326**，**发现**仍是 **23 875**。

**修法**是语言的类型的那张表，它多了 Python 3.15 新增的那两个名字（「builtinTypes」，PythonResolver.java:274）。回归测试是 PythonBuiltinBaseTypeTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。

**第三十二轮：成员体里的 import 绑定的那个基类原本是模型的缺口。** 一个体可以 import 一个名字：在方法体里写「from typing import Protocol」，就把名字「Protocol」绑到模块「typing」的类「Protocol」上。这个体声明的类可以从那个类派生：「class P(Protocol): ...」。这个类所在的模块自己没有绑定任何名字，于是那个基类就是模型的缺口。

Python 3.15 的标准库里有 **294** 处缺口，其中 **7** 处是这一类：基类「Protocol」**4** 次、「Protocol[T]」一次与「BufferedReader」一次，另有一次是基类所指向的类上的调用。

这些数字的背后是语言的事实。成员体里的 import 把名字绑在这个体里，而这个名字说的是 import 所指名的那个类。体声明的类的基类是这个体的一个名字，而模型只到模块的类里去找它 —— 于是这个体用 import 绑定的那个名字就是模型的缺口。声明这个类的体知道那个 import，而 import 说的是哪个类：「from typing import Protocol」把名字「Protocol」绑到模块「typing」的类「Protocol」上，工程里没有别的类在那个位置上带着这个名字。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 326 | **249 334** |
| 类型的引用 | 12 208 | **12 208** |
| 引用总数 | 365 799 | **365 799** |
| 缺口 | 294 | **287** |
| 发现 | 23 875 | **23 880** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53478.75 | **53496.75** |

**缺口**少了 **7** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**7** 个位置被合上，而一处新缺口也没有 —— 那 6 个由体里的 import 绑定的基类，与那 1 个到达它们所指名的那个类的调用。**边**从 249 326 变成 **249 334**：那些有基类的类现在有了一个祖先，而那个祖先是模型的一条边。**发现**从 23 875 变成 **23 880**：多出五个类拒绝了它们祖先的遗产，因为模型现在知道那个祖先了。**引用总数**仍是 **365 799**：原先是缺口的那几个基类变成了已解析的引用，而原先已解析的那些引用不变。

**修法**是各个体所持有的 import 的那张索引（「bodyImports」，PythonFrontend.java:489），与顺着这样的 import 找到它所绑定的那个类的那次查找（「bodyImportedType」，PythonResolver.java:832）。回归测试是 PythonBodyImportBaseTest（3 例）；回退修法后 2 例失败，打开修法后 3 例全绿。

**第三十三轮：被同名遮住的属性的类型原本是模型的缺口。** 两个模块可以声明同名的类，而包的名字分不开它们：模块的名字可以。import 一个名字的模块说的是它指哪一个 ——「from idlelib.undo import UndoDelegator」把名字「UndoDelegator」绑到模块「idlelib.undo」的类上 —— 而模块写下的那个属性的类型，就是那个 import 绑定的类。

Python 3.15 的标准库里有 **287** 处缺口，其中 **30** 处是这一类：属性「pointer」**3** 次、调用「tag_add」**3** 次，属性「saved」「can_merge」「get_stack」「set_break」各 **2** 次，调用「get_saved」「set_saved」各 **2** 次，另有十个属性与两个调用各一次。

这些数字的背后是语言的事实。一个包里的两个模块可以声明同名的类，而包的名字分不开它们：模块的名字可以。写下这个名字的模块说的是它指哪一个 —— import 把名字绑到它所指名的那个模块的类上，而模块自己声明的那个类就是这个模块里这个名字所说的类。属性的类型原先只在工程的类里按简单名去找，而工程里带着同一个名字的多个类被随手给了其中一个：另一个模块的类，而那是另一个类。于是那个属性被当成了那另一个类的对象，而 import 所指名的那个类的成员就成了模型的缺口。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 246** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 334 | **249 565** |
| 类型的引用 | 12 208 | **12 314** |
| 引用总数 | 365 799 | **366 119** |
| 缺口 | 287 | **257** |
| 发现 | 23 880 | **23 879** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53496.75 | **53497.89** |

**缺口**少了 **30** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**30** 个位置被合上，而一处新缺口也没有 —— 那 21 个属性与 9 个到达 import 所指名的那个类的调用。**边**从 249 334 变成 **249 565**：原先记在那个错的类上的属性，现在记在 import 所指名的那个类上，而到达它们的调用是模型的一条边。**引用总数**从 365 799 变成 **366 119**：原先落在那个错的类上的引用，现在落在对的类上，而写到那个对的类上的写，本身也是一条引用。**属性**从 20 252 变成 **20 246**：模型原先放在那个错的类上的六个属性没有了，因为 import 所指名的那个类自己就声明了它们。**发现**从 23 880 变成 **23 879**：两个类不再是数据类了，一个类的耦合更多了。

**修法**是模块用一个普通名字指的是哪一个类的那次查找（「resolveBuiltClass」，PythonResolver.java:1476），属性的类型现在走这条查找（「resolveProjectType」，PythonResolver.java:5873）。回归测试是 PythonAmbiguousAttributeTypeTest（3 例）；回退修法后 3 例都失败，打开修法后 3 例全绿。

**第三十四轮：体声明的那个类，在它声明的类的体里原本不是模型里的类。** 一个体可以声明一个类，而那个类的某个方法的体可以点名它：「build」的体声明了类「Product」，而「Product」的构造器写下「Product.ready = False」。这个名字指的是持有那个类的那个体所声明的类 —— 类的成员的体闭包在持有它的那些体所绑定的名字上。

Python 3.15 的标准库里有 **257** 处缺口，其中 **19** 处是这一类：属性「value」**12** 次、「deleted」**3** 次，属性「container」「inits」「dels」「_global_ref」各一次。

这些数字的背后是语言的事实。一个体绑定它用到的那些名字，而类的成员的体闭包在持有它的那些体所绑定的名字上：「build」的体声明的那个类，是那个类的某个方法的体读到的名字。那个名字原先只在工程的类里按简单名去找，于是它要么什么也没找到，要么落进了另一个模块的带着同一个简单名的类里 —— 那是另一个类。于是那个属性是模型的缺口，而为它画出来的那条边是错的。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 246 | **20 243** |
| 属于类的那些属性 | 9 517 | **9 517** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 249 565 | **250 786** |
| 类型的引用 | 12 314 | **13 652** |
| 引用总数 | 366 119 | **367 582** |
| 缺口 | 257 | **240** |
| 发现 | 23 879 | **23 879** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53497.89 | **53493.51** |

**缺口**少了 **17** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**19** 个位置被合上，另有 **2** 处缺口是新的 —— 属性「value」**12** 次、「deleted」**3** 次，属性「container」「inits」「dels」「_global_ref」各一次被合上，而「test_opcache.py」里类「Class」的属性「attribute」是新的：那个属性是元类的 property，而那个元类是用 C 写的，模型里根本没有它。体声明的类现在知道了，于是这处缺口被说了出来。**边**从 249 565 变成 **250 786**：原先记在那个错的类上、或是哪个类也没记上的那些属性，现在记在体所声明的那个类上。**类型的引用**从 12 314 变成 **13 652**，**引用总数**从 366 119 变成 **367 582**：那些指着一个类的引用，现在指着一个类型。**属性**从 20 246 变成 **20 243**：模型原先放在别的模块的类上的三个属性没有了。**发现**仍是 **23 879**：一处缺陷没有了，另一处缺陷冒出来了。

**修法**是持有该成员的那个体所声明的类的查找（「enclosingLocalClass」，PythonResolver.java:752），类的名字现在走这条查找（「resolveTypeName」，:4490）。类型机制写在类对象上的那些名字 ——「__base__」与「__bases__」—— 是语言的属性而不是工程的属性（「CLASS_ATTRIBUTES」，:7070）。回归测试是 PythonBodyBindingTest（2 例）；回退修法后 1 例失败，打开修法后 2 例全绿。
**第三十五轮：体声明的类型别名原本不是模型里的属性。** 一个体可以声明一个类型别名：「type Alias = dict」把名字「Alias」绑到语言的一个类型上。类的体就是这样一种体，而它声明的别名是类的属性：类持有名字「Alias」，而读到「Holder.Alias」的体读的是类的属性。

Python 3.15 的标准库里有 **240** 处缺口，其中 **9** 处是这一类：属性「TA1」**5** 次、属性「Alias」**3** 次，属性「U」一次。

这些数字的背后是语言的事实。一个体绑定它用到的那些名字，而声明类型别名的那个语句也像体里的任何语句那样绑定一个名字。类的体是一种体，它声明的别名就是类的属性 —— 类持有那个名字，而读到那个名字的体读的是类的属性。抽取器不认识这个语句，于是类里没有这样的属性，而每一次读到它都是模型的缺口。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 243 | **20 249** |
| 属于类的那些属性 | 9 517 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 250 786 | **250 793** |
| 类型的引用 | 13 652 | **13 652** |
| 引用总数 | 367 582 | **367 585** |
| 缺口 | 240 | **231** |
| 发现 | 23 879 | **23 879** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53493.51 | **53493.51** |

**缺口**少了 **9** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**9** 个位置被合上，而一处新缺口也没有 —— 属性「TA1」**5** 次、「Alias」**3** 次，属性「U」一次。**边**从 250 786 变成 **250 793**：读到别名的那些读是模型的一次访问。**引用总数**从 367 582 变成 **367 585**。**属性**从 20 243 变成 **20 249**：类的体声明的那些别名是那些类的属性。**发现**仍是 **23 879**。

**修法**是声明类型别名的那个语句（「TYPE_ALIAS」，ast_dump.py:49），与把它绑定的名字写成声明它的那个类的属性的那个类体（「dump_class」，ast_dump.py:1206）。回归测试是 PythonTypeAliasMemberTest（2 例）；回退修法后 2 例都失败，打开修法后 2 例全绿。
**第三十六轮：成员交还的东西既没有被留下，也没有被怀疑。** 一个成员在体里写下它交还的是什么：「return self」交还的是声明它的那个类的对象，「return Order()」交还的是一个订单，「return self.inner()」交还的是成员「inner」交还的东西。抽取器没有把那个值留下来，于是模型里没有这样的成员的答案的类型，而对调用结果的每一次读都落不到任何类型上。

Python 3.15 的标准库里有 **231** 处缺口，其中 **4** 处是这一类：属性「__builtins__」（annotationlib.py）、属性「name」（configparser.py）、属性「a」（test_call.py），属性「widget」（tree.py）。

这些数字的背后是语言的事实。一个体交还它的 return 语句里的那个值，而那个值就是成员的调用交还的。一个成员可以交还另一个成员的值，而模型持有它认识的那些成员。一个成员可以交还递给它的那个对象，而参数的类型来自调用点 —— 而调用点只是一个猜测，因为调用方可能递进来别的对象。另外，一个成员可以是另一个成员做出来的：「partial(spawn, "-m", "asyncio")」就是成员「spawn」先把几个参数给好了，于是对它的调用就是对「spawn」的调用。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 249 | **20 252** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 250 793 | **253 234** |
| 类型的引用 | 13 652 | **15 025** |
| 引用总数 | 367 585 | **372 167** |
| 缺口 | 231 | **227** |
| 发现 | 23 879 | **23 902** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53493.51 | **53570.9** |

**缺口**少了 **4** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**4** 个位置被合上，而一处新缺口也没有 —— 属性「__builtins__」（annotationlib.py）、「name」（configparser.py）、「a」（test_call.py），属性「widget」（tree.py）。**边**从 250 793 变成 **253 234**：读到调用答案的那些读是模型的一次访问。**引用总数**从 367 585 变成 **372 167**。**类型引用**从 13 652 变成 **15 025**：调用的答案现在有类型了，而对它的读就是那个类型的一次引用。**属性**从 20 249 变成 **20 252**。**发现**从 23 879 变成 **23 902**。

**修法**是体交还的那个值（「returnsValue」，ast_dump.py:1786）与把它变成答案的类型那个解析器（「resolveReturnValue」，PythonResolver.java:6527）、持有它包着的那个函数的 partial（「partialTarget」，PythonResolver.java:6853）、调用点给参数的那个猜测（「guessedParameters」，PythonResolver.java:737），以及按层走基类查找继承成员的查找（「collectInheritedMethods」，PythonResolver.java:7405）。回归测试是 PythonReturnValueTest（2 例）、PythonPartialTest（1 例）与 PythonGuessedParameterTest（1 例）；回退修法后 4 例都失败，打开修法后 4 例全绿。
**第三十七轮：模块绑给 partial 的那个名字，被当成了 partial 的那个类。** 一个模块可以把一个名字绑到标准库的 partial 上：「spawn_asyncio_repl = partial(spawn_repl, \"-m\", \"asyncio\", custom=True)」把名字绑到一个调用「spawn_repl」的 partial 上。那个名字指的是库里的一个对象，而对 partial 的调用就是对它包着的那个函数的调用。

Python 3.15 的标准库里有 **227** 处缺口，其中 **11** 处是这一类：属性「stdin」**7** 次、属性「returncode」**4** 次，全都在「test_repl.py」里。

这些数字的背后是语言的事实。标准库的 partial 是库里的一个对象，而模块绑给它的那个名字指的就是那个对象 —— 而不是工程里的一个类。对 partial 的调用就是对它包着的那个函数的调用，而那个函数的答案说明调用交还的是什么。模型到工程的类里去找那个名字，而 partial 的那个类就在那里，因为模型持有模块「functools」的类「partial」：于是那次调用建出了那个类的对象，而对调用结果的读都落到了它身上。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 252** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 253 234 | **253 243** |
| 类型的引用 | 15 025 | **15 025** |
| 引用总数 | 372 167 | **372 170** |
| 缺口 | 227 | **216** |
| 发现 | 23 902 | **23 902** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53570.9 | **53570.9** |

**缺口**少了 **11** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**11** 个位置被合上，而一处新缺口也没有 —— 属性「stdin」**7** 次、属性「returncode」**4** 次，全都在「test_repl.py」里。**边**从 253 234 变成 **253 243**：读到调用答案的那些读是模型的一次访问。**引用总数**从 372 167 变成 **372 170**。**类型引用**仍是 **15 025**。**属性**仍是 **20 252**。**发现**仍是 **23 902**。

**修法**是模块绑给标准库的 partial 的那个名字不再是工程里的类（「partialOf」，PythonResolver.java:6904；「reachedClass」，:1768）。回归测试是 PythonPartialCallTest（1 例）；回退修法后它失败，打开修法后它全绿。
**第三十八轮：类用映射写下的那些槽，原本不是类的属性。** 一个类用槽声明它持有的属性：「__slots__ = ('int', 'is_safe')」声明属性「int」与「is_safe」，而它也可以用映射来声明：「__slots__ = {'power': 'measured in kilowatts', 'distance': 'measured in kilometers'}」声明属性「power」与「distance」，并持有它们的文档字符串。

Python 3.15 的标准库里有 **216** 处缺口，其中 **2** 处是这一类：属性「power」与属性「distance」，都在「test_inspect.py」里。

这些数字的背后是语言的事实。类的槽就是类持有的那些属性，而语言让源码可以把它写成元组、写成列表，或写成映射。抽取器认识元组与列表，却不认识那个映射，于是类里没有这样的属性，而读到它就是模型的缺口。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 252 | **20 258** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 253 243 | **253 246** |
| 类型的引用 | 15 025 | **15 025** |
| 引用总数 | 372 170 | **372 171** |
| 缺口 | 216 | **214** |
| 发现 | 23 902 | **23 904** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53570.9 | **53571.77** |

**缺口**少了 **2** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**2** 个位置被合上，而一处新缺口也没有 —— 属性「power」与属性「distance」，都在「test_inspect.py」里。**边**从 253 243 变成 **253 246**：读到槽的那些读是模型的一次访问。**引用总数**从 372 170 变成 **372 171**。**类型引用**仍是 **15 025**。**属性**从 20 252 变成 **20 258**：那些映射声明的槽是那些类的属性。**发现**从 23 902 变成 **23 904**：一个只持有属性的类就是数据类。

**修法**是声明槽的那个映射（「slots_of」，ast_dump.py:875）。回归测试是 PythonSlotsMappingTest（1 例）；回退修法后它失败，打开修法后它全绿。

**第三十九轮：建出来的对象身上的方法，原本什么都没被调用。** 对一个类的调用建出的是那个类的对象，而建出来的对象身上的方法就是那个类的方法：「doctest.DocTestRunner(verbose=False).run(test)」调的是类「DocTestRunner」的方法「run」。

Python 3.15 的标准库里有 **214** 处缺口，其中 **3** 处是这一类：属性「failed」、属性「attempted」与属性「skipped」，都在「test_doctest.py」里。

这些数字的背后是语言的事实。对一个类的调用是一次建出那个类的对象的调用，而建出来的对象身上的成员就是那个类的成员。抽取器把这样一个调用的接收者读成了工程里的函数，而不是工程里的类，于是那条链没有类型，持有调用答案的变量就没有类型，而读到它就是模型的缺口。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 258 | **20 258** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 253 246 | **253 397** |
| 类型的引用 | 15 025 | **15 074** |
| 引用总数 | 372 171 | **372 373** |
| 缺口 | 214 | **211** |
| 发现 | 23 904 | **23 906** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53571.77 | **53578.35** |

**缺口**少了 **3** 处。那个点名了整份语料每一处缺口的探针说的也是同一件事：**3** 个位置被合上，而一处新缺口也没有 —— 属性「failed」、属性「attempted」与属性「skipped」，都在「test_doctest.py」里。**边**从 253 246 变成 **253 397**：建出来的对象身上的调用到达了调用答案的那些调用是模型的边。**引用总数**从 372 171 变成 **372 373**。**类型引用**从 15 025 变成 **15 074**。**属性**仍是 **20 258**。**发现**从 23 904 变成 **23 906**。

**修法**是一条链上的接收者若是一次调用，它可以是工程里的类（「typeOfChainReceiver」，PythonResolver.java:7030），方法的答案就是它的方法体返回的值（「resolveReturnValue」，PythonResolver.java:6546；「typeOfCall」，:6615），而参数的默认值说明调用点没有说话时参数持有什么（「linkFieldTypes」，PythonFrontend.java:1455）。回归测试是 PythonBuiltCallTest（1 例）；回退修法后它失败，打开修法后它全绿。

**第四十轮：调用点给参数的类型，原本没有传到它转手交出去的那个参数。** 调用点说明它填的那个参数持有什么，而一个成员可以把这个参数再交给另一个成员：「setup(opener)」让参数「opener」持有持有者的类型，「mock.add_parent(opener)」又让「add_parent」的参数「parent」持有同一个类型。

Python 3.15 的标准库里有 **211** 处缺口；打开修法后模型持有 **372 605** 次引用，关掉修法时只有 **372 373** 次。

这些数字的背后是语言的事实。调用点说明它填的那个参数持有什么，而被调用的成员需要知道它。抽取器在参数拿到类型之前就把所有调用点的类型收齐了，于是接收了另一个参数转手交来的类型的那个成员，对传给它的对象一无所知。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 258 | **20 260** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 253 397 | **253 470** |
| 类型的引用 | 15 074 | **15 074** |
| 引用总数 | 372 373 | **372 605** |
| 缺口 | 211 | **211** |
| 发现 | 23 906 | **23 910** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53578.35 | **53589.84** |

**缺口**仍是 **211** 处，而一处新缺口也没有。**边**从 253 397 变成 **253 470**：那些到达「参数转手交出去的对象」的调用与读是模型的边。**引用总数**从 372 373 变成 **372 605**。**类型引用**仍是 **15 074**。**属性**从 20 258 变成 **20 260**：成员写在它收到的那个对象上的属性，是那个对象的类型的属性。**发现**从 23 906 变成 **23 910**。分析耗时从 441 秒变成 **525** 秒：那些类型要被再收一次、再用一次，直到不再增长，而收类型正是其中最费时的一步。

**修法**是调用点被留下来，好让那些类型能被再收一次（「GivenSite」，PythonFrontend.java:3985；「recordGivenTypes」，:4014），而那些类型会被再收一次、再用一次，直到不再增长为止（「linkMembers」，:1930）。回归测试是 PythonGivenParameterTest（1 例）；回退修法后它失败，打开修法后它全绿。
**第四十一轮：成员交给参数的属性，原本不是那个参数所持有的类型的属性。** 一个成员把参数写到接收者的属性上，就说明了那个属性持有什么：「self.parent = parent」让属性「parent」持有参数所持有的东西，而穿过那个属性的写落在那个属性所持有的类型上：「self.parent.calls = []」写的是那个开启器的一个属性，而开启器照样持有它。

Python 3.15 的标准库里有 **202** 处缺口；打开修法后模型持有 **372 856** 次引用，关掉修法时只有 **372 605** 次。

这些数字的背后是语言的事实。成员可以是类里的任何一个成员，而构造函数只是其中一个。前端只在构造函数里找属性的类型，于是不是构造函数的成员对类的属性一言不发。那个属性于是没有类型，穿过它的写也就没有类型可以落：开启器并不持有的那个属性就是模型的缺口。

本轮的语料仍然是 **Python 3.15 的标准库** —— 与前几轮测的是同一份语料 —— 在同一台机器上测了两次，两次之间唯一的差别是代码的状态：左边那一列是关掉修法的代码，右边那一列是打开修法的代码。

| 整个工程，由 Python 的前端读入 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 15 410 | **15 410** |
| 模型的成员 | 78 851 | **78 851** |
| 类型的属性 | 20 260 | **20 261** |
| 属于类的那些属性 | 9 523 | **9 523** |
| 所有成员的复杂度 | 250 562 | **250 562** |
| 代码行数 | 790 439 | **790 439** |
| 模型的边 | 253 470 | **253 660** |
| 类型的引用 | 15 074 | **15 222** |
| 引用总数 | 372 605 | **372 856** |
| 缺口 | 211 | **202** |
| 发现 | 23 910 | **23 911** |
| 暴露状态的判据 | 200 | **200** |
| QDI | 53589.84 | **53591.29** |

**缺口**从 211 变成 **202**：「test_urllib2.py」里那个开启器所持有的九个属性「calls」不再是模型的缺口，而一处新缺口也没有。**边**从 253 470 变成 **253 660**：穿过属性的那些写是模型的边。**引用总数**从 372 605 变成 **372 856**。**类型引用**从 15 074 变成 **15 222**：持有工程里的类型的属性，是持有它的那个类的类型引用。**属性**从 20 260 变成 **20 261**。**发现**从 23 910 变成 **23 911**。分析耗时从 525 秒变成 **508** 秒：那些属性在方法体被读之前就知道自己的类型，而那些不得不沿着属性的链走的查找就短了一些。

**修法**是看遍一个类的每个成员，而不只看构造函数（「linkHeldAttributes」，PythonFrontend.java:2006），而调用点给参数的那个类型就是成员把它写到的那个属性的类型。两个成员给同一个属性不同的类型时什么也说明不了，那个属性就没有类型。回归测试是 PythonHeldAttributeTest（1 例）；回退修法后它失败，打开修法后它全绿。
**第四十二轮：不写变量名的那个文件。** Java 22 允许循环与 catch 一个变量都不写：「for (int _ : values)」与「catch (NumberFormatException _)」把变量名写成下划线。前端的解析器读的是 Java 21，而那里下划线是不能用的关键字，于是它拒绝了这些文件。JDK 25 的 `java.util` 里的「ResourceBundle.java」与「ZipFile.java」整体丢失，而它们写下的每一个类型 —— 工程里的类型与标准库里的类型 alike —— 都是模型无法解析的一次引用。同一份语料在同一台机器上测了两次，两次之间唯一的差别是代码的状态：

| 整个包 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的成员 | 11 441 | **11 441** |
| 模型的边 | 49 310 | **50 440** |
| 引用总数 | 77 927 | **77 892** |
| 未解析 | 496 | **0** |
| 完整度 | 99.36% | **100%** |
| 发现 | 2 871 | **2 885** |
| QDI | 6 734.94（每千行 66.01 条） | **6 784.44（每千行 66.49 条）** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 30 448 / 30 938 = 98.42% | 30 511 / 30 511 = 100% |
| FIELD 属性访问 | 25 421 / 25 421 = 100% | 26 004 / 26 004 = 100% |
| CALL 方法调用 | 20 438 / 20 438 = 100% | 20 253 / 20 253 = 100% |
| INHERIT 继承 | 1 124 / 1 130 = 99.47% | 1 124 / 1 124 = 100% |

那 **496** 处缺口没有了：那两个文件被整个读进来，它们带着的引用也都解析了。多出来的 **1 130** 条边是那两个随文件一起丢掉的方法体里的调用与访问。**引用总数**少了 35：只读了一半的文件产生了一些整个文件并没有的引用。**代码行数**从 101 268 变成 **102 036**：那两个文件的方法体现在模型里了。**发现**多了十四条 —— 读进来的代码更多，而更多代码里有更多坏味道。QDI 涨了 49.50，它每一千行的份额从 66.01 涨到 66.49。

**修法**是前端的解析器读它所知道的最新那个 Java（「buildParserConfiguration」，JavaParserFrontend.java:246）：不写变量名的文件又是工程的里的文件了。回归测试是 JavaUnnamedVariableTest（1 例）；回退修法后它失败，打开修法后它全绿。
**第四十三轮：C 里类型的名字带着挡在它前面的关键字。** C 把结构的名字写成「struct point」，把联合的名字写成「union shape_value」，把枚举的名字写成「enum shape_kind」。关键字说的是这个名字是哪一种类型，而不是它是哪一个类型，而模型只按名字认一个类型。前端照着写下来的名字去找那个类型：C 工程里每一个结构的名字都是在「struct」这个名字下面找的，而没有哪个类型叫这个名字。于是每一次引用结构都是模型里的一处缺口。

本轮的语料是 **musl 的 C 库** —— Zig 0.17.1 工具链带着的那一个，按 `x86_64-linux-musl` 的构建来读：`src/`、`include/`、`arch/x86_64/` 与 `arch/generic/`，1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 3 983 | **5 204** |
| 类型的引用 | 2 911 | **3 149** |
| 引用总数 | 10 569 | **10 807** |
| 未解析 | 3 466 | **1 383** |
| 完整度 | 67.21% | **87.20%** |
| 发现 | 1 440 | **1 443** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 815.59 | **2 813.42** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 418 / 2 911 = 14.36% | 2 739 / 3 149 = 86.98% |
| FIELD 属性访问 | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL 方法调用 | 0 / 29 = 0% | 0 / 29 = 0% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

那 **2 083** 处类型缺口没有了：结构的名字就是那个结构的名字，而前端找得到它写下的那个类型。**引用总数**从 10 569 变成 **10 807**：前端原先根本不去找的那些引用 —— 那些指向一个它压根没找过的类型的引用 —— 现在被数进去了，因为前端先找到那个类型，再问那个类型是不是在工程之外。多出来的 **1 221** 条边是那些引用带着的依赖。**发现**多了三条：知道的类型更多了，而称量耦合的那些规则，在它们称量的那些类型被找到之后，称得更准。分析耗时从 280 秒变成 296 秒。

**修法**是找那个类型之前先把关键字从名字上取下来（「withoutTypeKeyword」，ClangFrontend.java:3160）。回归测试是 CxxStructTypeTest（3 例）；回退修法后 3 例中有 2 例失败，打开修法后模块全绿。
**第四十四轮：对文件里那个函数的调用。** 文件里的函数没有归属：编译单元就是那个文件，而文件的名字不是类型的名字。前端把编译单元的拼写当成了这次调用的归属，而编译单元的拼写是文件的路径。于是那次调用是在一个以路径开头的名字下面找的，而模型的成员里没有哪个带着这样的名字。那次调用既不是模型的一条关系，也不是前端数过的引用。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 5 204 | **8 981** |
| 类型的引用 | 3 149 | **3 149** |
| 引用总数 | 10 807 | **16 678** |
| 未解析 | 1 383 | **1 743** |
| 完整度 | 87.20% | **89.55%** |
| 发现 | 1 443 | **1 466** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 813.42 | **2 868.61** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 739 / 3 149 = 86.98% | 2 739 / 3 149 = 86.98% |
| FIELD 属性访问 | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL 方法调用 | 0 / 29 = 0% | 5 511 / 5 900 = 93.41% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

前端原先跳过的 **5 871** 次调用现在被数了下来：文件对文件里那个函数的调用就是工程的一次调用。多出来的 **3 777** 条边是那些调用带着的调用关系 —— 此前一条这样的关系也没有 —— 这个库的调用图进了模型。**缺口**从 1 383 变成 **1 743**，因为前端现在去找每一次调用的被调者，而其中 **389** 次调用点名的函数是工程里声明而模型里没有的。**发现**从 1 443 变成 **1 466**：称量耦合的那些规则，在调用进了模型之后称得更准，而不稳定依赖那些坏味道从 14 变成 **24**。

**修法**是编译单元不再是一次调用的归属（「describe」，ClangFrontend.java:672），以及那些不是类型成员的函数的调用被数了下来（「linkReferences」，ClangFrontend.java:2969）。回归测试是 CxxFreeFunctionCallTest（3 例）；回退修法后 3 例全部失败，打开修法后模块全绿。

**第四十五轮：C 里类型的名字带着挡在它前面的限定符。** C 把浮点类型的复数类型写成「_Complex double」，把它的虚数类型写成「_Imaginary float」。限定符说的是这个名字是哪一种类型，而不是它是哪一个类型，而模型只按名字认一个类型。前端照着写下来的名字取了那个名字，在第一个空格处把它截断，于是那次查找是在「_Complex」这个名字下面做的 —— 没有哪个类型叫这个名字。于是每一次引用一个复数都是模型里的一处缺口，musl 的 C 库里有 **112** 处。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 8 981 | **8 981** |
| 类型的引用 | 3 149 | **3 037** |
| 引用总数 | 16 678 | **16 566** |
| 未解析 | 1 743 | **1 631** |
| 完整度 | 89.55% | **90.15%** |
| 发现 | 1 466 | **1 466** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 868.61 | **2 868.61** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 739 / 3 149 = 86.98% | 2 739 / 3 037 = 90.19% |
| FIELD 属性访问 | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL 方法调用 | 5 511 / 5 900 = 93.41% | 5 511 / 5 900 = 93.41% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

前端原先漏掉的 **112** 次引用现在被数了下来：限定符不是类型名字的一部分，而一个复数装着的那个类型，就是限定符挡在它前面的那个类型。**边**仍是 **8 981**，**发现**仍是 **1 466**：原先缺的那些类型是 C 的标准类型，模型里本来就有它们 —— 缺的是指着它们的那次引用。**缺口**从 1 743 变成 **1 631**，模型**完整度**从 89.55% 变成 **90.15%**。

**修法**是在找那个类型之前先把限定符从类型的名字上取下来（「withoutTypeQualifier」，ClangFrontend.java:3245）。回归测试是 CxxComplexTypeTest（1 例）；回退修法后它失败，打开修法后模块全绿。

**第四十六轮：C 里类型的名字，写下来的那个名字可能是另一个类型。** C 把「unsigned int」写成「wint_t」，把「int」写成「pid_t」，把「struct point」写成「Point」。挡在一个类型前面的那个名字不是类型自己的：它背后的那个类型才是模型认识的类型。前端照着写下来的名字去找那个类型，于是每一个替另一个类型站着的名字，都是在模型里没有谁带着的那个名字下面找的。成员返回的类型是模型当作它的返回类型读的那个类型，于是每一个这样的成员在模型里都没有返回类型，而每一次引用这样的名字都是模型里的一处缺口。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 8 981 | **8 981** |
| 类型的引用 | 3 037 | **2 897** |
| 引用总数 | 16 566 | **16 426** |
| 未解析 | 1 631 | **1 437** |
| 完整度 | 90.15% | **91.25%** |
| 发现 | 1 466 | **1 466** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 868.61 | **2 868.61** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 739 / 3 037 = 90.19% | 2 793 / 2 897 = 96.41% |
| FIELD 属性访问 | 5 577 / 6 521 = 85.52% | 5 577 / 6 521 = 85.52% |
| CALL 方法调用 | 5 511 / 5 900 = 93.41% | 5 511 / 5 900 = 93.41% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**194** 处缺口没有了，而替另一个类型站着的名字分成了两种。其中 **54** 处指着工程里的类型 ——「Point」站的是「struct point」—— 那次引用现在找得到那个类型。另外 **140** 处指着工程所依赖的那个库里的类型 ——「wint_t」站的是「unsigned int」—— 前端不在工程的类型里找它们，于是它们既不是模型的引用，也不是模型的缺口：引用总数从 16 566 变成 **16 426**。**边**仍是 **8 981**，**发现**仍是 **1 466**：那些名字背后的类型本来就是模型里已经有的类型，工程的耦合没有动。

**修法**是成员返回的类型就是那个名字所代表的那个类型（「resultTypeSpellingOf」，ClangFrontend.java:876）。回归测试是 CxxTypedefTest（2 例）；回退修法后 2 例全部失败，打开修法后模块全绿。

**第四十七轮：在被它指名的声明被读进来之前读到的引用，原本是模型里的一处缺口。** C 工程的模型是读着文件建起来的，而文件是按名字的顺序读的。于是一个读某个结构的属性的文件，如果那个结构是由往后才读到的头文件声明的，它什么也没找到：那个属性那时还不在模型里，于是那次读就是一处缺口。其余每一种引用也是这样：一次调用往后才声明的函数，一个往后才读到的头文件点名的类型。那处缺口取决于文件在目录树里的位置，而不取决于文件写了什么。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 8 981 | **9 340** |
| 类型的引用 | 2 897 | **2 897** |
| 引用总数 | 16 426 | **16 426** |
| 未解析 | 1 437 | **527** |
| 完整度 | 91.25% | **96.79%** |
| 发现 | 1 466 | **1 478** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 868.61 | **2 903.79** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 897 = 96.41% | 2 793 / 2 897 = 96.41% |
| FIELD 属性访问 | 5 577 / 6 521 = 85.52% | 6 310 / 6 521 = 96.76% |
| CALL 方法调用 | 5 511 / 5 900 = 93.41% | 5 688 / 5 900 = 96.41% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**910** 处缺口没有了：其中 **733** 处是属性访问，**177** 处是调用。多出来的 **359** 条边是那些引用带着的关系 —— **255** 条访问与 **104** 条调用 —— 这个库的耦合进了模型。**发现**从 1 466 变成 **1 478**：称量耦合的那些规则，在访问与调用进了模型之后称得更准，而对状态的嫉妒从 158 变成 **171**。

**修法**是模型两趟建起来（「parse」，ClangFrontend.java:394）：每个文件的每一个类型与每一个成员先注册下来，引用随后才连上去。回归测试是 CxxHeaderFieldTest（3 例）；回退修法后 3 例中有 1 例失败，打开修法后模块全绿。

**第四十八轮：编译器自己给的名字，原本是模型里的一处缺口。** 编译器把一批函数直接编进程序里，并且给它们起一个以「__builtin_」开头的名字：「__builtin_va_start」与「__builtin_expect」就在其中。工程的任何文件都没有声明它们，而解析器是在用到它们的地方报出它们的，仿佛用到它们的那个文件声明了它们一样。那个装着「参数个数不定」的函数之参数的类型同样是编译器的东西，而且没有任何文件声明它：解析器把它写成「struct __va_list_tag[1]」，模型就在这个名字下面找那个类型。前端在工程的名字里找这两样东西，什么也没找到，于是每一次这样的引用都被算成一处缺口：musl 的 C 库里有 **148** 处调用与 **104** 处类型引用是这个样子，而它那 **527** 处缺口里的 **252** 处是这个样子。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **845** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 340 | **9 340** |
| 类型的引用 | 2 897 | **2 793** |
| 引用总数 | 16 426 | **16 174** |
| 未解析 | 527 | **275** |
| 完整度 | 96.79% | **98.30%** |
| 发现 | 1 478 | **1 478** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 903.79 | **2 903.79** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 897 = 96.41% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 310 / 6 521 = 96.76% | 6 310 / 6 521 = 96.76% |
| CALL 方法调用 | 5 688 / 5 900 = 96.41% | 5 688 / 5 752 = 98.89% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**252** 处缺口没有了：其中 **148** 处是对编译器的函数的调用，**104** 处是对编译器的类型的引用。编译器的东西现在根本不被数下来：它们既不是已解析的，也不是未解析的，因为工程的模型不装它们，也永远不会装。**边**仍是 **9 340**：调进编译器里的调用不带着模型的关系，**1 478** 条发现与 **2 903.79** 的 QDI 都与之前一样。分析耗时从 291 秒变成 288 秒。

**修法**是对一个名字以「__builtin_」开头的函数的调用算作调进编译器里的（「isCompilerFunction」，ClangFrontend.java:3388），以及把没有任何文件声明的类型算作语言或编译器的类型（「isExternalTypeReference」，ClangFrontend.java:3409）。回归测试是 CxxCompilerBuiltinTest（3 例）；回退修法后 3 例中有 2 例失败，打开修法后模块全绿。

**第四十九轮：没有名字的聚合体，原本是按构建走到那个文件的路径命名的。** 解析器给一个自己没有名字的聚合体 —— 一个没有名字的联合，或者一个没有名字的结构 —— 起的是它所在文件与所在行的名字，而它写下的路径是构建走到那个文件时用的路径。一个 C 库把同一个头文件放了两份：一份在源码的目录里，那儿有一个包装头文件包着真的那个；另一份在头文件的目录里。构建用一条路径走到真的那个头文件，而前端自己读它时用的是另一条路径，于是同一个聚合体在模型里成了两个类型：一个是装着那些成员的那个，另一个是引用找着的那个。于是每一次读这种聚合体的成员都是模型里的一处缺口：musl 的 C 库里有 **59** 处是这个样子。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 845 | **821** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 340 | **9 378** |
| 类型的引用 | 2 793 | **2 793** |
| 引用总数 | 16 174 | **16 174** |
| 未解析 | 275 | **216** |
| 完整度 | 98.30% | **98.66%** |
| 发现 | 1 478 | **1 475** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 903.79 | **2 897.53** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 310 / 6 521 = 96.76% | 6 369 / 6 521 = 97.67% |
| CALL 方法调用 | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**59** 处缺口没有了：每一处都是读一个没有名字的聚合体的成员。模型不再装着的 **24** 个类型，是那些构建用两条路径走到的同一个聚合体的第二份拷贝，而多出来的 **38** 条边是那些读带着的关系。**发现**从 1 478 变成 **1 475**，QDI 从 2 903.79 变成 **2 897.53**。分析耗时从 288 秒变成 292 秒：现在每一个没有名字的聚合体的名字都是从指着那个文件的路径建起来的，而每个游标的路径要读两遍。

**修法**是没有名字的聚合体的名字不依赖构建走到那个文件的路径（「canonicalAggregateName」，ClangFrontend.java:2699）：文件用的是在别处也指着它的那个路径，而聚合体用的是它所在的位置。回归测试是 CxxAggregateNameTest（3 例）；回退修法后 3 例中有 2 例失败，打开修法后模块全绿。

**第五十轮：由工程之外的库声明的成员，原本是模型里的一处缺口。** 工程的头文件可以提到一个声明在工程之外的文件里的类型：工程所构建的那个库的头文件。模型装着那个类型，因为工程里有一个文件提到了它；模型却没有装着那个类型的成员，因为声明那些成员的文件不是工程的那些文件之一。musl 的 C 库就是这样被读的：`struct timespec` 声明在语料没有的那份库的头文件里，而语料里的一个头文件提到了它却没有声明它，于是模型里有一个一个成员也没有的 `timespec`。于是每一次读 `tv_sec` 或 `tv_nsec` 都是模型里的一处缺口：musl 的 C 库里有 **65** 处是这个样子。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 821 | **821** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 378 | **9 378** |
| 类型的引用 | 2 793 | **2 793** |
| 引用总数 | 16 174 | **16 109** |
| 未解析 | 216 | **151** |
| 完整度 | 98.66% | **99.06%** |
| 发现 | 1 475 | **1 475** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 369 / 6 521 = 96.76% | 6 369 / 6 456 = 98.65% |
| CALL 方法调用 | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**65** 处缺口没有了：每一处都是读一个由工程之外的文件声明的成员。跟着它们的 **65** 处引用也没有了，因为读一个库的成员既不是一处解析了的引用，也不是模型里的缺口。模型的类型、边、发现与 QDI 都不动，分析耗时仍是 292 秒。

**修法**是一次属性访问带着声明那个成员的文件，而由工程之外的文件声明的成员不是模型里的缺口（「isExternalMember」，ClangFrontend.java:3510）。回归测试是 CxxExternalMemberTest（2 例）；回退修法后 2 例中有 1 例失败，打开修法后模块全绿。

**第五十一轮：读一个局部变量，原本是模型里的一处缺口。** 解析器把持有局部变量的那个函数的名字写成变量属主的名字，因为变量属于那个函数。函数的名字不是类型的名字，可是当工程里有一个类型与那个函数同名时，读那个局部变量就被放到了那个类型的属性里去找，于是成了模型里的一处缺口。musl 的 C 库里有这样的对子：匹配文件名的那个文件里的结构 `match` 与函数 `match`、读文件状态的那个文件里的结构 `statx` 与函数 `statx`、以及结构 `if_nameindex` 与同名函数、结构 `statvfs` 与同名函数。于是这些函数里每一次读局部变量都是模型里的一处缺口：musl 的 C 库里有 **83** 处是这个样子。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 821 | **821** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 378 | **9 378** |
| 类型的引用 | 2 793 | **2 793** |
| 引用总数 | 16 109 | **16 026** |
| 未解析 | 151 | **68** |
| 完整度 | 99.06% | **99.58%** |
| 发现 | 1 475 | **1 475** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 369 / 6 456 = 98.65% | 6 369 / 6 373 = 99.94% |
| CALL 方法调用 | 5 688 / 5 752 = 98.89% | 5 688 / 5 752 = 98.89% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**83** 处缺口没有了：每一处都是读一个局部变量，而那个函数与工程里的一个类型同名。跟着它们的 **83** 处引用也没有了，因为读一个局部变量既不是一处解析了的引用，也不是模型里的缺口。模型的类型、边、发现与 QDI 都不动。分析耗时从 292 秒变成 309 秒：现在读一个局部变量要单独读一遍，而这一轮之前的那台机器还在推送上一轮的结果。

**修法**是一次属性访问带着持有它的那个声明的种类，而由函数持有的变量不是一个类型的属性。回归测试是 CxxLocalVariableTest（2 例）；回退修法后 2 例中有 1 例失败，打开修法后模块全绿。

**第五十二轮：经由指针的调用，原本是模型里的一处缺口。** 解析器报出一次调用所点的名字，而经由指针的调用所点的名字是一个变量、一个参数，或一个持有指针的成员。前端在工程的成员里找那个名字，没有找到，于是把这次调用算成模型里的一处缺口。musl 的 C 库里有许多这样的调用：库的文件操作走的是文件结构里存着的那些函数指针（write、read、seek 与 close），在表里搜索时走的是参数里存着的指针（cmp、compar），树的遍历走的是另一个（action），而库的线程走的是它们自己的函数里存着的那些指针（func、fn、cb、callback、prepare、parent、child、start、init、notify）。每一处都是模型里的缺口：musl 的 C 库里有 **64** 处是这个样子。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 821 | **821** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 378 | **9 372** |
| 类型的引用 | 2 793 | **2 793** |
| 引用总数 | 16 026 | **15 962** |
| 未解析 | 68 | **4** |
| 完整度 | 99.58% | **99.97%** |
| 发现 | 1 475 | **1 475** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 897.53 | **2 897.53** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 369 / 6 373 = 99.94% | 6 369 / 6 373 = 99.94% |
| CALL 方法调用 | 5 688 / 5 752 = 98.89% | 5 688 / 5 688 = 100% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**64** 处缺口没有了：每一处都是经由指针的调用。跟着它们的 **64** 处引用也没有了，因为经由指针的调用不点工程的任何成员：它既不是一处解析了的引用，也不是模型里的缺口。跟着它们的 **6** 条边也没有了：那是那些不点任何成员的调用所带的关系。模型的类型、发现与 QDI 都不动，分析耗时从 309 秒变成 297 秒。

**修法**是一次调用带着它所点的那个声明的种类，而被调用者若不是一个函数，就不是对工程成员的一次调用。回归测试是 CxxFunctionPointerCallTest（2 例）；回退修法后 2 例中有 1 例失败，打开修法后模块全绿。

**第五十三轮：属性的属主原本不是声明它的那个类型。** 声明的名字会随着构建的宏而变：musl 的 C 库的 `include/signal.h` 把 `__ucontext` 定义成 `ucontext`，于是 `arch/x86_64/bits/signal.h` 声明的那个结构，在单独读这个头文件时叫 `__ucontext`，在读包含它的那个文件时叫 `ucontext`。模型里两个都有，而属性读取所点的那个正是没有成员的那个：这个结构的属性在带着文件自身声明的那一份读法里。musl 的 C 库里有 **4** 处缺口是这个样子：`src/thread/pthread_cancel.c` 里对 `uc_mcontext` 与 `uc_sigmask` 的读取。

声明所在的位置不会随着构建的宏而变，而它正是把一个声明与另一个声明分开的依据。放着它的文件也只有一种写法。构建通过自己的包含路径到达一个头文件，解析器给出的路径就是那条包含路径的写法（`arch/x86_64\bits/signal.h`），同一个头文件单独读时带的是文件系统的写法（`arch/x86_64/bits/signal.h`）。两种写法说的是同一个文件，而前端把它们分开了：属主的声明位置在模型里存了两份，属性读取一份也没找到。

本轮的语料还是 **musl 的 C 库** —— 与上一轮同样的 1386 个文件、1060 个编译单元与 303 个头文件 —— 在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个库 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的类型 | 821 | **821** |
| 模型的成员 | 3 667 | **3 667** |
| 类型的属性 | 3 319 | **3 319** |
| 所有成员的复杂度 | 10 662 | **10 662** |
| 代码行数 | 55 671 | **55 671** |
| 模型的包 | 56 | **56** |
| 模型的边 | 9 372 | **9 374** |
| 类型的引用 | 2 793 | **2 793** |
| 引用总数 | 15 962 | **15 962** |
| 未解析 | 4 | **0** |
| 完整度 | 99.97% | **100%** |
| 发现 | 1 475 | **1 475** |
| 暴露状态的判据 | 64 | **64** |
| QDI | 2 897.53 | **2 898.33** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 2 793 / 2 793 = 100% | 2 793 / 2 793 = 100% |
| FIELD 属性访问 | 6 369 / 6 373 = 99.94% | 6 373 / 6 373 = 100% |
| CALL 方法调用 | 5 688 / 5 688 = 100% | 5 688 / 5 688 = 100% |
| GLOBAL 全局访问 | 1 108 / 1 108 = 100% | 1 108 / 1 108 = 100% |

**4** 处缺口没有了：每一处都是对某个属性的读取，而那个属性的属主是一个被构建的宏改过名的声明。**引用**不动：原本是缺口的读取变成了解析成功的读取，模型里引用的总数不变。新增的 **2** 条边是对信号上下文那个结构的两个属性的读取，QDI 新增的 **0.80** 分就是这两处读取的状态：缺陷的分数跟着模型的状态走，而发现本身一点没动 —— 修法前 1 475 条，修法后 1 475 条，种类也一样。分析耗时从 297 秒变成 290 秒。

**修法**是属性的属主按它声明所在的位置来查，属主的名字作为兜底，以及文件的路径在当作键之前先写成一种写法。回归测试是 CxxRenamedDeclarationTest（2 例）；回退修法后 2 例中有 1 例失败，打开修法后模块全绿。

**第五十四轮：Rust 的注册表。** 本轮的语料是新的：**Rust 注册表里的 18 个 crate**，取自 static.crates.io（libc、syn、serde、regex、clap、itertools、quote、toml、memchr、log、bitflags、anyhow、smallvec、once_cell、heck、thiserror 与 futures —— 544 个文件、258 488 行源码）。Rust 的前端读每个文件的源码，并跟着 `use` 声明绑定的名字走：没有构建要跑，也没有编译数据库要读。

**声明自己写下的名字，原本是模型里的缺口。** 前端在工程的类型里找一个名字所指的类型，而源码自己声明的那些名字不在其中：函数的类型参数与实现的类型参数根本没有被声明，于是提到它们的每一处都是缺口。`use` 声明从别的模块带进来的名字也是缺口，写着工程并不持有的模块的类型（`std::fmt::Formatter`）同样如此。语料里有 **50 608** 处缺口，其中 **3 973** 处是这个样子。

**一个泛型实现，原本是别的类型的成员。** 模型没有持有的名字原先也只按名字去找，而一个对类型参数的实现（`impl<T> Trait for T`）在另一个 crate 里找到了一个叫 `T` 的类型：这个实现的成员被挂在了另一个 crate 的类型上，其中 **36** 个成员放错了地方。这样的实现的成员不属于任何类型，它们是实现它们的模块的函数。

同一份语料在同一台机器上测了两遍，唯一的区别是修法的状态。

| 整个语料 | 关掉修法 | 打开修法 |
|---|---|---|
| 模型的包 | 715 | **715** |
| 模型的类型 | 711 | **711** |
| 模型的方法 | 5 388 | **5 413** |
| 模型的自由函数 | 1 813 | **1 884** |
| 代码行数 | 55 952 | **56 087** |
| 所有成员的复杂度 | 9 972 | **9 999** |
| 模型的调用 | 13 014 | **13 057** |
| 模型的边 | 6 756 | **7 053** |
| 引用总数 | 59 016 | **55 745** |
| 未解析 | 50 608 | **46 635** |
| 完整度 | 14.25% | **16.34%** |
| 发现 | 1 343 | **1 341** |
| QDI | 2 988.73 | **2 942.80** |

| 种类 | 关掉修法 | 打开修法 |
|---|---|---|
| TYPE 类型引用 | 1 589 / 52 030 = 3.05% | 1 454 / 47 922 = 3.03% |
| FIELD 属性访问 | 2 056 / 2 083 = 98.70% | 2 056 / 2 083 = 98.70% |
| CALL 方法调用 | 4 326 / 4 326 = 100% | 5 198 / 5 198 = 100% |
| INHERIT 继承 | 256 / 396 = 64.65% | 221 / 361 = 61.22% |
| GLOBAL 全局访问 | 181 / 181 = 100% | 181 / 181 = 100% |

**3 973** 处缺口没有了：每一处都是提到一个源码自己声明的名字，或一个源码从别处带进来的名字。跟着它们的 **3 271** 处引用也没有了，因为这样的名字既不是一处解析了的引用，也不是模型里的缺口。新增的 **450** 处调用是泛型实现那些成员的调用，模型现在把它们当作所在模块的函数持有，而那 **36** 个原先挂在别的 crate 的类型上的成员回到了它们该在的地方。发现从 1 343 变成 **1 341**，QDI 从 2 988.73 变成 **2 942.80**：原先放错地方的成员，现在在放对的地方被计数。

**修法**是：函数的类型参数与实现的类型参数被声明；`use` 声明绑定的名字与写着工程并不持有的模块的类型都不算缺口；对类型参数的实现，其成员属于实现它们的模块。回归测试是 RustOutsideTypeTest（2 例）；回退修法后 2 例中有 1 例失败，打开修法后模块全绿。

**本轮留下的口子。** 语料的模型完整度是 **16.34%**，原因是一种前端还不读的类型：**类型别名**（`type c_int = i32;`）也是工程的一个类型，而模型没有为它持有任何类型。`libc` 这个 crate 从头到尾都是这么写的，它的别名就是剩下那些缺口的大头。

**第五十五轮：Rust 的路径。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是 Rust 写路径的方式。Rust 用三个词写进自己的树里：`crate` 指的是 crate 的根，`self` 指的是用这个名字的模块，`super` 指的是它上面的那个模块。前端在工程的模块里找这个名字，而并没有这样的模块：于是写着这三个词的类型既没被解析，也不是缺口 —— 它丢了。

**路径所指的名字，常常是另一个声明绑定的名字。** crate 根上的 `pub use crate::error::Error;` 让 `crate::Error` 指的是住在 `error` 模块里的那个类型，而前端手里没有任何绑定：它没法顺着名字走到持有那个类型的模块。`use` 声明导入的名字同样如此。从别处带进来的名字还会遮住工程里同名的模块：`use core::fmt::{self, Debug};` 让 `fmt` 指的是标准库的模块，而不是 crate 里的 `fmt` 模块，而前端读的是本地那一个 —— 于是 `fmt::Formatter` 成了模型里的缺口，尽管它是标准库的一个类型。

**修法**是每个 crate 的根都知道了（crate 从哪个文件构建出来），以 `crate`、`self` 或 `super` 开头的路径被解析成工程的一个模块，以及 `use` 声明把一个名字绑到一条路径上：模型顺着这条绑定走到持有那个类型的模块，而指着别的 crate 或标准库的模块的绑定不是缺口。回归测试是 RustCratePathTest（2 例）；回退修法后 2 例全败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 1 454 / 47 922 = 3.03% | 1 598 / 50 035 = 3.19% |
| FIELD 属性访问 | 2 056 / 2 083 = 98.7% | 2 097 / 2 124 = 98.73% |
| CALL 方法调用 | 5 198 / 5 198 = 100.0% | 5 327 / 5 327 = 100.0% |
| INHERIT 继承 | 221 / 361 = 61.22% | 220 / 224 = 98.21% |
| GLOBAL 全局访问 | 181 / 181 = 100.0% | 183 / 183 = 100.0% |
| 模型完整度 | 16.34%（55 745 个引用，46 635 个未解析） | 16.28%（57 893 个引用，48 468 个未解析） |
| 模型的边 | 7 053 | 7 348 |
| 模型的成员 | 7 297 | 7 327 |

多出来的 **1 833 处缺口**是模型原先丢掉的那些引用：它现在看得见自己读不出的那些路径与绑定，并把握不住的那些报出来。少掉的 **136 处继承缺口**是路径所指的那些承诺 —— `impl fmt::Display for X` 现在够得着标准库的那个承诺，而不是工程里同名的那个模块的承诺。 多出来的 **295 条边**是 `use` 声明绑定的那些名字带来的依赖，而被解析的类型引用多了 **144** 处，它们是路径或绑定所指的那些名字。模型里多出来的 **30** 个成员是属主由一个绑定名字决定的那些实现的成员：*anyhow* 的 crate 根上的 `impl Error` 原先根本没有属主，它那 25 个方法都不在模型里。发现从 1 341 变成 **1 342**，QDI 从 2942.80 变成 **2961.62**。

**本轮留下的口子。** 语料的缺口是 **48 468**，其中最大的一组是一种前端还不读的类型：**类型别名**（`type c_int = i32;`）也是工程的一个类型，而模型没有为它持有任何类型。`libc` 这个 crate 从头到尾都是这么写的，它的别名就是剩下那些缺口的大头。

**第五十六轮：Rust 的别名。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是 Rust 给类型起的第二个名字。
`type c_int = i32;` 这样的声明声明了工程的一个名字，而凡是用这个名字写的类型，写的就是工程的类型。
前端根本没有读这条声明：这个名字不在模型里，于是用到它的每一处引用都是模型的一个缺口，而它所代表的
那个类型也不是模型的一条依赖。语料的 18 个 crate 里有 **2 796** 处别名声明。

**修法**是别名被注册成工程的一个类型（类别是 ALIAS）、它声明的类型参数被声明出来，以及它所代表的
那个类型被记成一条引用：别名与那个类型之间的边是工程的一条依赖。类型是别名的值也就是那个类型的值，
于是这样的值上的调用够得着那个类型的成员。回归测试是 RustTypeAliasTest（4 例）；回退修法后 4 例全败，
打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 1 598 / 50 035 = 3.19% | 10 929 / 50 433 = 21.67% |
| FIELD 属性访问 | 2 097 / 2 124 = 98.73% | 2 097 / 2 124 = 98.73% |
| CALL 方法调用 | 5 327 / 5 327 = 100.0% | 5 741 / 5 741 = 100.0% |
| INHERIT 继承 | 220 / 224 = 98.21% | 244 / 248 = 98.39% |
| GLOBAL 全局访问 | 183 / 183 = 100.0% | 183 / 183 = 100.0% |
| 模型完整度 | 16.28%（57 893 个引用，48 468 个未解析） | 32.68%（58 729 个引用，39 535 个未解析） |
| 模型的边 | 7 348 | 8 438 |
| 模型的成员 | 7 327 | 7 362 |

少掉的 **8 933 处缺口**是那些引用别名的名字的引用：别名现在是工程的类型，而写着那个名字的代码写的也是工程的
类型。多出来的 **1 090 条边**是别名对它所代表的那个类型的依赖，而**多解析出来的 414 处调用**是那些在类型是别名
的值上的调用：它们够得着别名所代表的那个类型的成员。模型的类型从 711 变成 **2 871**，因为别名就是类型；成员从
7 327 变成 **7 362**：属主是别名的那些实现原先根本没有属主，它们的成员也不在模型里。 发现从 1 342 变成 **1 409**，QDI 从 2961.62 变成 **3259.09**：模型里多了 2 160 个类型与 35 个成员，而模型里的每一个类型与每一个成员都是规则要判的对象。

**本轮留下的口子。** 语料的缺口是 **39 535**，审计的样例说出了它们是什么。最大的一组是 Rust 的绝对路径：`::c_int` 指的是 crate 根的
那个类型，而前端把这条路径只读成名字，而 `libc` 在十三个平台模块里各声明了一个 `c_int`，于是光凭名字分不出这些
类型。第二组是宏调用声明的类型：*syn* 的语法树是 `ast_enum_of_structs! { ... }` 写出来的，而前端不读宏。

**第五十七轮：Rust 里名字的作用域。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是一个名字能在哪些地方用。Rust 把一个模块
写在另一个模块里面，而外层模块的项在内层模块里是可见的：crate 根声明的名字，在 crate 的模块里不用写路径就能用到，
而这个名字指的是最近声明它的那个模块所持有的那个。

**前端在用它的那个模块里找这个名字**，也在整个工程里找那个只有它带的名字；上面的那些模块不在它找的地方之列。
`libc` 这个 crate 在十三个平台模块里各声明了一个 `c_int`，又在平台的模块里写着 `::c_int`，而这个名字分不出这些类型：
审计的 500 个样例里有 264 个是这种形状的名字。

**修法**是名字的查找顺着持有它的模块往上走 —— 先是它所在的模块，然后是它上面的那个模块，一直到 crate 的根 ——
以及一个 `use` 声明绑定的名字由最近绑定它的那个模块绑定，在这个模块里和它上面的那些模块里都是。回归测试是
RustScopeTest（1 例）；回退修法后该例失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 10 929 / 50 433 = 21.67% | 47 112 / 50 773 = 92.79% |
| FIELD 属性访问 | 2 097 / 2 124 = 98.73% | 2 099 / 2 126 = 98.73% |
| CALL 方法调用 | 5 741 / 5 741 = 100.0% | 5 674 / 5 674 = 100.0% |
| INHERIT 继承 | 244 / 248 = 98.39% | 247 / 251 = 98.41% |
| GLOBAL 全局访问 | 183 / 183 = 100.0% | 183 / 183 = 100.0% |
| 模型完整度 | 32.68%（58 729 个引用，39 535 个未解析） | 93.74%（59 007 个引用，3 692 个未解析） |
| 模型的边 | 8 438 | 9 322 |
| 模型的成员 | 7 362 | 7 370 |

少掉的 **35 843 处缺口**是那些引用外层模块所声明的名字的引用：crate 根的名字在 crate 的模块里不用写路径就能用到，
而模型现在顺着持有这个名字的模块往上走了。多出来的 **884 条边**是这些名字带来的依赖 —— 比如 `libc` 的别名
`__u64` 够得着它上面那个模块里的类型。被解析的调用从 5 741 变成 **5 674**：调用的接收者的类型现在更多地知道了，
而一个够不着它的接收者类型的成员的调用不是模型要数的耦合 —— 之前数的 67 处调用是靠着名字的巧合够到了另一个类型的
成员。模型的成员从 7 362 变成 **7 370**。 发现从 1 409 变成 **1 420**，QDI 从 3259.09 变成 **3279.57**。

**本轮留下的口子。** 语料的缺口是 **3 692**，审计的样例说出了它们是什么。最大的一组是宏调用声明的类型：*syn* 的语法树是
`ast_enum_of_structs! { ... }` 写出来的，而前端不读宏。第二组是 Rust 的绝对路径：`::c_void` 指的是 crate 根的
那个类型，而 `libc` 的 crate 根用通配（`pub use unix::*;`）把它的类型交出来，而前端不跟着通配走。

**第五十八轮：Rust 里宏块持有的声明。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是一个模块在别处持有的声明。Rust 有两种
写法来写声明：写在宏外面，以及写在宏调用的体里面。

**前端一个宏也不读**，通配的重导出也不交出名字。调用的体可能持有那个模块的声明 —— `libc` 这个 crate 把它的平台模块和
它们名字的重导出写在 `cfg_if!` 块的体里，`syn` 把它的语法树的类型写在一个宏的体里 —— 审计的 500 个样例里有 363 个是
`syn` 的宏声明的类型。`libc` 的 crate 根只是靠一个通配才持有它那些平台模块的名字，又在平台的模块里写着 `::c_void` 和
`::FILE`：500 个样例里有 80 个是这种形状的名字。

**修法**是宏调用的体用语言的文法读出来 —— 它持有的那些项就是持有这个调用的那个模块的声明，而一个自己带形状的块为每个
平台持有一个块，这些块被一个个读出来 —— 以及通配的重导出交出它所指模块的名字，每个名字绑定在持有它的那个模块里，
指的是声明它的那个模块里它所代表的东西。回归测试是 RustGlobTest（2 例）；回退修法后这些例子失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 47 112 / 50 773 = 92.79% | 64 211 / 64 679 = 99.28% |
| FIELD 属性访问 | 2 099 / 2 126 = 98.73% | 5 770 / 5 799 = 99.5% |
| CALL 方法调用 | 5 674 / 5 674 = 100.0% | 7 844 / 7 844 = 100.0% |
| INHERIT 继承 | 247 / 251 = 98.41% | 647 / 651 = 99.39% |
| GLOBAL 全局访问 | 183 / 183 = 100.0% | 207 / 207 = 100.0% |
| 模型完整度 | 93.74%（59 007 个引用，3 692 个未解析） | 99.37%（79 180 个引用，501 个未解析） |
| 模型的边 | 9 322 | 23 444 |
| 模型的成员 | 7 370 | 8 522 |

消失的 **3 191 个缺口**是对宏调用的体所持有的那些名字的引用：`syn` 的宏声明的类型，以及 `libc` 的平台模块用通配交出来的那些名字。新增的 **14 122 条边**是那些名字的依赖，模型的类型从 2 871 变成 **5 532** —— 那些体声明了模型原本没有持有的 2 661 个类型和 1 152 个成员。引用总数从 59 007 变成 **79 180**，被解析的类型引用从 47 112 变成 **64 211**，被解析的调用从 5 674 变成 **7 844**。发现从 1 420 变成 **4 942**：那些规则现在看得见模型原本完全没有持有的成员。 发现从 1 420 变成 **4 942**，QDI 从 3279.57 变成 **9011.59**。

**本轮留下的口子。** 语料的缺口是 **501**，审计的样例说明了它们是什么。最大的一组是 `syn` 的语法树枚举的变体：`syn` 的 AST 是一棵枚举的树，而前端把变体的名字 —— `Expr::Ident` —— 读成了一个类型的名字。第二组是一个 `use` 声明在 crate 的根上绑定的那些名字：`libc` 写着 `use {c_long, register_t};`，而这样一个声明的名字指的是 crate 根的名字。第三组是标准库的那些类型 —— `Display`、`Debug`、`Cow`、`PhantomData` —— 以及读取器读成了自己名字的函数指针类型。

**第五十九轮：Rust 里 `use` 声明绑定的名字。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是 `use` 声明绑定的那些名字。`use` 声明
把一个名字绑定到它所指的东西上。

**前端停在绑定这一步。** 只有一段的路径指的是名字所在作用域里的东西，而名字的查找没有沿着持有它的那些模块往上走；绑定的链
也没有跟到底，于是最后来自别的 crate 的名字被算成了缺口；而名字所指的路径在指向别的 crate 的模块时被直接扔掉。`libc` 这个
crate 在平台的模块里写着 `use {c_long, register_t};`，这样一个声明的名字指的是 crate 根的名字：审计的 500 个样例里有 32 个
是这种形状的名字。

**修法**是只有一段的路径指的是作用域里的东西 —— 名字的查找沿着持有它的那些模块往上走 —— 绑定的链一直跟到链尾，链尾落在
一个不属于工程的模块上的名字是别的 crate 的名字而不是缺口，以及名字所指的路径被写成绝对路径。回归测试是 RustBindingTest
（3 例）；回退修法后这些例子失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 64 211 / 64 679 = 99.28% | 64 243 / 64 605 = 99.44% |
| FIELD 属性访问 | 5 770 / 5 799 = 99.5% | 5 770 / 5 799 = 99.5% |
| CALL 方法调用 | 7 844 / 7 844 = 100.0% | 7 844 / 7 844 = 100.0% |
| INHERIT 继承 | 647 / 651 = 99.39% | 645 / 649 = 99.38% |
| GLOBAL 全局访问 | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| 模型完整度 | 99.37%（79 180 个引用，501 个未解析） | 99.5%（79 104 个引用，395 个未解析） |
| 模型的边 | 23 444 | 23 444 |
| 模型的成员 | 8 522 | 8 522 |

消失的 **106 个缺口**是对 `use` 声明绑定的那些名字的引用：一段路径的声明所代表的 crate 根的名字，以及别的 crate 通过一串绑定带进来的名字。语料的缺口是 **395**，审计的样例说明了它们是什么。最大的一组是 `syn` 的语法树的那些类型：`syn` 的 AST 是一棵枚举的树，而声明它们的宏在每一个类型的名字后面写着自己的标记 —— `pub struct ExprRange #full { ... }` —— 于是宏的体读不出来，那些类型每一个都是模型的缺口：395 个样例里有 **285** 个。第二组是函数指针类型，读取器把它们读成了自己名字 —— `FnOnce() -> T` 是 prelude 里的那个 trait，却被读成了工程的类型：41 个样例。然后是别的 crate 的那些类型的属性（29 个样例）和别的 crate 的父类型（4 个样例）。 发现从 4 942 变成 **4 942**，QDI 从 9011.59 变成 **9008.1**。

**本轮留下的口子。** 本轮留下的是宏用自己的一套标记声明的那些类型 —— `pub struct ExprRange #full { ... }` —— 没有读出来，以及函数指针类型 —— `FnOnce() -> T` —— 被读成了自己名字的类型。前者是一个自己带形状的体，就像 `cfg_if!` 块的体那样；后者是一个后面跟着参数列表的名字。

**第六十轮：Rust 里宏写下的标记。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是宏调用的体的形状，以及带着参数列表
写出来的类型的名字。

**宏可以写自己的标记。** `syn` 这个 crate 在它的语法树的每一个类型的名字后面都写着 `#full` —— `pub struct ExprRange
#full { ... }` —— 而语言的文法不认识这样的标记，于是调用的体读不出来，宏声明的每一个类型都是模型的缺口：审计的 395
个样例里有 243 个是这种形状的名字。带着参数列表写出来的类型 —— 一个函数指针 —— 是由站在列表前面的那个 trait 命名的，
而读取器把整个东西读成了自己名字的名字：395 个样例里有 41 个是这种形状的名字。

**修法**是调用的体在去掉它所持有的标记之后读出来 —— 站在名字前面的井号是标记，而它后面的名字对模型什么也不说 ——
以及带着参数列表写出来的类型的名字就是站在列表前面的那一部分。回归测试是 RustMarkerTest（2 例）；回退修法后这些
例子失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 64 243 / 64 605 = 99.44% | 64 583 / 64 653 = 99.89% |
| FIELD 属性访问 | 5 770 / 5 799 = 99.5% | 6 505 / 6 534 = 99.56% |
| CALL 方法调用 | 7 844 / 7 844 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT 继承 | 645 / 649 = 99.38% | 716 / 720 = 99.44% |
| GLOBAL 全局访问 | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| 模型完整度 | 99.5%（79 104 个引用，395 个未解析） | 99.87%（80 202 个引用，103 个未解析） |
| 模型的边 | 23 444 | 24 679 |
| 模型的成员 | 8 522 | 8 692 |

消失的 **292 个缺口**是对 `syn` 的宏用自己的标记声明的那些类型的引用 —— 那些写成 `pub struct ExprRange #full { ... }` 的 25 个语法树的类型 —— 以及对函数指针类型的引用，它们是由站在参数列表前面的那个 trait 命名的。语料的缺口是 **103**，审计的样例说明了它们是什么。最大的一组是 `syn` 的标点符号：这个 crate 用自己的一张表声明它的分隔符的类型 —— `token::Paren`、`token::Brace` 和 `token::Bracket` —— 而那张表是语言的文法读不出来的：103 个样例里有 **35** 个。同样多的是标准库和别的 crate 的那些名字 —— `Display`、`Error`、`Regex` —— 工程的模型没有持有它们。然后是别的 crate 的那些类型的属性（29 个样例）和别的 crate 的父类型（4 个样例）。 发现从 4 942 变成 **4 998**，QDI 从 9008.1 变成 **9154.72**。

**本轮留下的口子。** 本轮留下三件事。`syn` 的分隔符类型 —— `token::Paren`、`token::Brace` 和 `token::Bracket` —— 是宏用自己的一张表声明的，语言的文法读不出来。承诺是带着它所属的模块写出来的 —— `impl fmt::Display` —— 而那个模块被丢掉了，于是标准库的一个 trait 的名字看起来像是工程里的一个类型的名字。还有别的 crate 的那些类型的属性，仍然是缺口。

**第六十一轮：Rust 里函数体中的声明。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是写在函数体里的那些声明。

**函数体里的声明原本什么也不是。** Rust 也会把声明写在函数体里：一个结构、一个枚举，或者一个 `use` 声明绑定的名字。
`smallvec` 这个 crate 在它一个方法体里写着 `struct DropOnPanic<T> { ... }`，`log` 这个 crate 在它一个函数体里写着
`struct Get<'a, K, V> { ... }`，而前端把函数体读成一个体，此外什么也不读：审计的 103 个样例里有 11 个是这种形状的名字。

**修法**是写在函数体里的那些声明是持有那个函数的模块的声明：体里声明的结构是那个模块的类型，体里的 `use` 声明绑定的
名字绑定在那个模块里。回归测试是 RustLocalTest（2 例）；回退修法后这些例子失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 64 583 / 64 653 = 99.89% | 64 703 / 64 762 = 99.91% |
| FIELD 属性访问 | 6 505 / 6 534 = 99.56% | 6 505 / 6 534 = 99.56% |
| CALL 方法调用 | 8 088 / 8 088 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT 继承 | 716 / 720 = 99.44% | 716 / 720 = 99.44% |
| GLOBAL 全局访问 | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| 模型完整度 | 99.87%（80 202 个引用，103 个未解析） | 99.89%（80 311 个引用，92 个未解析） |
| 模型的边 | 24 679 | 24 748 |
| 模型的成员 | 8 692 | 8 692 |

消失的 **11 个缺口**是对函数体里声明的那些名字的引用：`smallvec` 这个 crate 在它一个方法体里声明的那些结构，以及 `log` 和 `itertools` 这两个 crate 在它们一个函数体里声明的那些结构。语料的缺口是 **92**，审计的样例说明了它们是什么。最大的一组是 `syn` 的标点符号：这个 crate 用自己的一张表声明它的分隔符的类型 —— `token::Paren`、`token::Brace` 和 `token::Bracket` —— 而那张表是语言的文法读不出来的：92 个样例里有 **35** 个。然后是标准库和别的 crate 的那些名字 —— `Display`、`Error`、`Regex` —— 其中有带着所属模块写出来的那些承诺：24 个样例。再往后是别的 crate 的那些类型的属性（29 个样例）和别的 crate 的父类型（4 个样例）。 发现从 4 998 变成 **5 021**，QDI 从 9154.72 变成 **9178.95**。

**本轮留下的口子。** 本轮留下的是标准库和别的 crate 的那些名字 —— `Display`、`Error`、`Regex` —— 前端分不清它们和工程里的名字：承诺是带着它所属的模块写出来的 —— `impl fmt::Display` —— 而那个模块被丢掉了，于是标准库的一个 trait 的名字看起来像是工程里的一个类型的名字。`syn` 的分隔符类型是宏用自己的一张表声明的，而别的 crate 的那些类型的属性仍然是缺口。

**第六十二轮：Rust 里承诺的模块与名字的绑定。** 语料还是上一轮的 Rust 注册表，而这一轮讲的是承诺写出来时带着的那个模块，以及决定一个名字来处的那个绑定。

**承诺丢了它所属的模块。** 承诺说的是一个值所携带的那些成员属于哪个 trait，而那个 trait 是带着它所属的模块写出来的：`impl fmt::Display`、`impl std::error::Error`。前端把那个模块丢掉了，于是标准库的一个 trait 的名字看起来像是工程里的一个类型的名字：审计的 92 个样例里有 9 个是这种形状的名字。而一个带着工程的模块写出来的名字，可能是那个模块的 `use` 声明绑定的另一个 crate 的名字 —— `inner::PhantomData`，那个模块把 `PhantomData` 绑定到 `core::marker::PhantomData` —— 前端读到路径里的模块就停在那里。

**修法**是承诺带着它写出来的那个模块，而模块的绑定决定一个名字的来处：模块绑定到另一个 crate 的名字就是那个 crate 的名字，而不是工程里的一个类型。回归测试是 RustPromiseTest（1 例）与 RustBoundTest（1 例）；回退修法后这些例子失败，打开修法后模块全绿。

| 指标 | 修法之前 | 修法之后 |
|---|---|---|
| TYPE 类型引用 | 64 703 / 64 762 = 99.91% | 64 703 / 64 753 = 99.92% |
| FIELD 属性访问 | 6 505 / 6 534 = 99.56% | 6 505 / 6 534 = 99.56% |
| CALL 方法调用 | 8 088 / 8 088 = 100.0% | 8 088 / 8 088 = 100.0% |
| INHERIT 继承 | 716 / 720 = 99.44% | 716 / 720 = 99.44% |
| GLOBAL 全局访问 | 207 / 207 = 100.0% | 207 / 207 = 100.0% |
| 模型完整度 | 99.89%（80 311 个引用，92 个未解析） | 99.9%（80 302 个引用，83 个未解析） |
| 模型的边 | 24 748 | 24 748 |
| 模型的成员 | 8 692 | 8 692 |

消失的 **9 个缺口**是对标准库的那些 trait 的引用，而这些 trait 是带着它们所属的模块写出来的：`bitflags` 这个 crate 与 `toml` 这个 crate 里的 `fmt::Display`，以及 `log` 这个 crate 里的 `fmt::Debug` 与 `std::error::Error`。语料的缺口是 **83**，审计的样例说明了它们是什么。最大的一组是 `syn` 的标点符号：这个 crate 用自己的一张表声明它的分隔符的类型 —— `token::Paren`、`token::Brace` 和 `token::Bracket` —— 而那张表是语言的文法读不出来的：83 个样例里有 **35** 个。然后是标准库和别的 crate 的那些名字 —— `Unstructured`、`Iter`、`Regex`、`Frame` —— 其中有带着它们所属的 crate 作为路径第一段写出来的那些名字：15 个样例。再往后是别的 crate 的那些类型的属性（29 个样例）和别的 crate 的父类型（4 个样例）。 发现从 5 021 变成 **5 021**，QDI 从 9178.95 变成 **9178.95**。

**本轮留下的口子。** 本轮留下的是 `syn` 的那些分隔符类型 —— `token::Paren`、`token::Brace` 和 `token::Bracket` —— 它们是宏用自己的一张表声明的，而那张表是语言的文法读不出来的。标准库和别的 crate 的那些带着它们所属的 crate 作为路径第一段写出来的名字 —— `arbitrary::Unstructured`、`backtrace::Frame` —— 是别的 crate 的名字，前端得把它们和工程里的名字分开。别的 crate 的那些类型的属性仍然是缺口，别的 crate 的父类型也是。

### 12.7 在九个真实工程上标定暴露状态：一种语言一个阈值

§12.6 的结尾是「一个判据配一个阈值，在九种语言里什么也不算」这份证据。本节是答案：这条判据
现在是九种语言都有的规则（`EXPOSED_STATE`），**每种语言有自己的阈值**，各自在一种语言的真实
工程上量出来。

**标定方法。** 一种语言的阈值是**该语言一个真实工程里，让这条判据报出的类型不超过百分之二的
最小公开属性个数**。百分之二是误报的预算：这条判据在一个真实工程上最多只能报出这个比例的类
型，阈值就是还能守住这个比例的最小界。三个是最小的界 —— 三个公开属性是缺口清单里的候选判据
所说的「状态」的最低门槛。

**判据的形状**仍是缺口清单里候选的形状 —— 属性全部公开、方法不超过两个 —— 外加三处实测逼出来
的例外：

- **接口不算**：接口的属性是承诺，不是对象的状态；一个把属性交出去的接口什么也没交出去。
- **枚举不算**：枚举的常量是不能被改写的单例，而 `java.util` 的十一个候选里有十个是枚举。
- **Kotlin 数的是不是访问器的成员**：编译器会给每个属性写出访问器，所以一个交出五个属性的 Kotlin 类型
  也有五个成员，「方法不超过两个」这条判据在 Kotlin 上永远不成立 —— Kotlin 的规则要的是「不是访问器的成员
  不超过两个」。

**九个语料**都是真实工程而不是样例：JDK 25 的公开 API（`java.util`、`java.lang`、`java.io`、
`java.nio`、`java.net`、`java.time`、`java.text` 与 `java.math` 这八个包，1 409 个文件）、Kotlin 2.0.21
标准库、gin 框架 1.10.0、Python 3.15 标准库、zod 库 3.23.8、npm 的 `lib/` 目录、OpenHarmony 的
应用样例、serde crate 1.0.210 与 fmt 库 10.2.1。

| 语言 | 语料 | 类型数 | 符合形状的类型数 | 阈值 | 报出 | 占比 |
|---|---|---|---|---|---|---|
| Java | JDK 25 的公开 API | 2 778 | 9 | 3 | 5 | 0.18% |
| Kotlin | Kotlin 2.0.21 标准库 | 660 | 225 | 5 | 12 | 1.82% |
| C/C++ | fmt 库 10.2.1 | 1 618 | 107 | 3 | 17 | 1.05% |
| Rust | serde crate 1.0.210 | 123 | 5 | 3 | 2 | 1.63% |
| Go | gin 框架 1.10.0 | 143 | 59 | 5 | 2 | 1.40% |
| Python | Python 3.15 标准库 | 9 220 | 2 162 | 6 | 171 | 1.85% |
| JavaScript | npm 的 `lib/` 目录 | 82 | 37 | 7 | 1 | 1.22% |
| TypeScript | zod 库 3.23.8 | 471 | 241 | 9 | 8 | 1.70% |
| ArkTS | OpenHarmony 的应用样例 | 918 | 264 | 10 | 13 | 1.42% |

**同一把尺，标定前后**：

| 语言 | 单一阈值 3 | 该语言的阈值 |
|---|---|---|
| Java | 0.18% | 0.18% |
| Kotlin | 5.30% | 1.82% |
| C/C++ | 1.05% | 1.05% |
| Rust | 1.63% | 1.63% |
| Go | 6.99% | 1.40% |
| Python | 6.74% | 1.85% |
| JavaScript | 36.59% | 1.22% |
| TypeScript | 21.66% | 1.70% |
| ArkTS | 15.14% | 1.42% |

**现在是一个区间了**：这条判据在九个工程上命中的类型占比是 0.18% 到 1.85%，而单一阈值 3 是
0.18% 到 36.59% —— 两个数量级的差距没有了。一种语言的阈值说的是「这种语言的一个类可以交出
多少个公开属性之后，它的状态才算暴露」，而每个语言的数字都不同，因为习惯不同：JDK 的代码把
状态藏在私有字段后面，Python 的代码把状态放在属性里，ArkTS 的组件则写成一棵公开属性的树。

**九个语料里有两个说的是它们自己的事**。Kotlin 标准库是编译器给每个属性都写出访问器写成的，
所以 Kotlin 的判据数的是不是访问器的成员：660 个类型里有 225 个符合形状，规则报出其中交出五个及以上
属性的 12 个（1.82%）—— Kotlin 是唯一需要一条自己形状的语言。npm 的 JavaScript 在
82 个类型里报出一个 —— 它不再是单一阈值 3 时那台误报机器（那时是 82 个里的 30 个）。

**这条规则的代价**。判据读的是模型里已经有的三个度量（`NPA`、`NOA` 与 `NOM` —— Kotlin 上是
`NOM_NONACC`，因为属性的访问器也算一个成员）和前端已经记下的
两个事实（这个类型是不是接口、是不是枚举），所以运行时不花任何代价。严重度带把该语言的阈值
翻一倍，因此交出两倍状态的类型会被报成严重的那一级。

**缺陷是种进去的**。准确率审计的种子语料（F3）里有一个交出三个公开属性、什么也不做的类型，
真值说这条规则必须报它；shotgun surgery 那个类型同样把属性交了出去，所以真值也点了它。规则
在语料上的标定是种下 44 个缺陷、找到 44 个、误报 0 个、漏报 0 个。

**C++ 那个语料自己先要修一处**。分析 fmt 库时以栈溢出结束：C 与 C++ 的前端在表达式树上往下
找调用时，没有防住游标身份可能带来的环（两个同类、同名、同一行的游标共用一个身份，于是游标
可以在自己的子游标里出现）。现在这段遍历会记住走过的游标，并在深度 200 处停下，于是这个库被
分析到了最后。



### 12.8 模块族判据在包粒度上的标定

inFusion 的四类模块缺陷 —— God Module、Blob Module、Data Module、Schizophrenic Module —— 都需要「模块」这个概念。本工具的模型里没有模块：**inFusion 的模块在这里读作模型里的包**，这个读法由本工具定义（机制分析把 Java 的模块对应到 Maven 模块、并把它的类聚合起来；本工具聚合的是一个包里的类型，这正是模型本来就有的粒度）。

包级作用域里的两个度量承载了模块的两半：`PACKAGE_ATTRIBUTES`（包里持有什么）与 `PACKAGE_METHODS`（包做什么），另外两个度量承载了依赖的两边：`CA`（依赖它的包）与 `CE`（它依赖的包）。四条判据在包的粒度上读它们：

| 判据 | 它说的是 | 数值 |
|---|---|---|
| `GOD_MODULE` | 这个包背着十个上帝类的行为 | `package_cyclo >= 470` |
| `BLOB_MODULE` | 这个包又大又复杂 | `package_loc > 1000 and package_cyclo > 100` |
| `DATA_MODULE` | 这个包只有数据、没有行为 | `package_attributes >= 3 and package_methods == 0` |
| `SCHIZOPHRENIC_MODULE` | 这个包被很多包使用、又使用着很多包 | `ca >= 5 and ce >= 5` |

数值是在九个真实工程上实测的，分母是工程的包数：

| 工程 | 包数 | God Module | Blob Module | Data Module | Schizophrenic Module |
|---|---|---|---|---|---|
| 本仓自身（Java） | 94 | 12（12.77%） | 16（17.02%） | 2（2.13%） | 6（6.38%） |
| Python 3.15 标准库 | 173 | 38（21.97%） | 66（38.15%） | 6（3.47%） | 28（16.18%） |
| fmt（C/C++） | 52 | 4（7.69%） | 5（9.62%） | 3（5.77%） | 2（3.85%） |
| zod（TypeScript） | 13 | 2（15.38%） | 2（15.38%） | 0（0.00%） | 0（0.00%） |
| npm 的 `lib/` 目录（JavaScript） | 4 | 2（50.00%） | 2（50.00%） | 0（0.00%） | 0（0.00%） |
| OpenHarmony 样例（ArkTS） | 2468 | 1（0.04%） | 6（0.24%） | 14（0.57%） | 520（21.07%） |
| Kotlin 标准库 | 75 | 4（5.33%） | 4（5.33%） | 0（0.00%） | 9（12.00%） |
| gin（Go） | 7 | 1（14.29%） | 2（28.57%） | 1（14.29%） | 0（0.00%） |
| serde（Rust） | 33 | 0（0.00%） | 1（3.03%） | 0（0.00%） | 3（9.09%） |

这张表里有四件事要读出来。

一是**上帝模块在包大的工程里吵、在包小的工程里静**：它在 Python 标准库的 21.97% 的包上打出来，在 serde 的 33 个包里一个也没有 —— 那 33 个包是一个 crate 的模块。阈值取自类级判据的锚点（VERY_HIGH = 47，十个上帝类），所以决定它的是包的大小，不是包的形状。

二是**数据模块很少，而且少得有道理**：在有类的语言里，一个只有常量、一点行为都没有的包本来就少。它找到的是 Python 标准库的测试数据目录（`test.test_import.data.package3`）、ArkTS 一个蓝牙样例的常量包，以及 gin 的 `json` 包。一个既持数据**又**有行为的包不是数据模块 —— 它是个正常的包。**在 Kotlin 里它根本找不到**：编译器为每个属性写一个访问器，所以一个持有三个属性的包也持有三个方法，判据在那里不可能成立 —— 这条规则不在 Kotlin 的规则集里。

三是**分裂模块是四条里在目录形工程上最响的一条**：它在 OpenHarmony 样例的 21.07% 的包上打出来，因为样例应用的一个包被周围的包使用、又使用着它们。判据数的是包，而一个树形成目录树的工程里很多包同时有五个调用方与五个被调用方。在像库那样的工程上它安静一些：Python 标准库的包的 16.18%、Kotlin 标准库的 12.00%、serde 的 9.09%。

四是**这四条判据现在在每一个前端的规则集里**（缺口清单把它写成 D216）：九份规则集里是同一条判据，audit 模块的一个测试把它守住（`ModuleCriteriaConsistencyTest`）。它们读的度量也是九种前端都算。

判据的回归测试是 audit 模块的 `AccuracyCalibrationTest`：语料里种下了每一类缺陷（48 个类型的上帝模块、14 个类型的臃肿模块、5 个常量的数据模块），判据把它们全找了出来，也没有报出一条不是种下去的缺陷（种下 50 条、找到 50 条、错报 0 条、漏报 0 条，量了 36 条规则）。

## 13. 准确性核查：这些数字能不能信

一个分析报告里的数字有两类来源：前端从源码里量出来的，和度量引擎从模型里算出来的。
后者只和模型一样好，而模型只和「找到的引用」一样好。`audit` 命令把这件事摆到台面上。

### 13.1 五类引用

前端找的引用分五类，它们的解析方式不同、失败方式也不同，混在一起的比例说明不了问题：

| 类别 | 它是什么 | 模型里留下什么 |
|---|---|---|
| **类型引用** | 签名、字段类型、局部变量类型里写下的类型名 | REFER 边、属性的类型、参数的类型 |
| **属性访问** | 对某个属性的一次读或写 | ACCESS 边、成员的数据访问 |
| **方法调用** | 对某个成员的一次调用 | CALL 边、成员的被调用方法与被调用类型 |
| **继承** | 父类 / 接口 | INHERIT 边、类型的父类 |
| **全局数据访问** | 对某个全局变量的一次读或写 | GLOBAL_ACCESS 边 |

八个前端现在找的是**同一批**引用：类型引用、属性访问、方法调用、继承，四类都数，
有全局变量的六个前端还数**全局数据访问**这一类（Java 没有全局变量，它声明的是四类）。
但这几类的解析方式不同、失败的方式也不同，所以「模型完整度」这个比例仍然不能跨语言直接比 ——
`audit` 把它们分开报之后，这一点才看得见：

| 前端 | 统计的引用类别 |
|---|---|
| Java | 类型引用、属性访问、方法调用、继承 |
| C/C++ | 类型引用、属性访问、方法调用、继承、全局数据访问 |
| Python | 类型引用、属性访问、方法调用、继承、全局数据访问 |
| Go | 类型引用、属性访问、方法调用、继承、全局数据访问 |
| Kotlin | 类型引用、属性访问、方法调用、继承、全局数据访问 |
| TypeScript / JavaScript / ArkTS | 类型引用、属性访问、方法调用、继承、全局数据访问 |

「都数」不等于「都找齐」：前端**声明**自己找哪几类，于是「找过但一个都没有」与
「压根没找」在核查里是两回事 —— 前者不是缺口，后者说明依赖它的度量没法被担保。

### 13.2 三张表

| 表 | 内容 |
|---|---|
| 解析准确性 | 每一类引用的总数、已解析数、未解析数、解析率 |
| 未解析引用清单 | 每一处没找到的引用：文件、行号、名字、原因；并按文件分组 |
| 度量可计算性 | 每个度量的作用域、实体数、可算个数、不可算个数、零值数、覆盖率、最小 / 中位 / 最大值 |

「可算个数」与「不可算个数」这一栏是本工具目前唯一能回答的**准不准**问题的一部分：
一个算不出来的度量，它给出 0 不是「代码干净」，而是「模型里没有它需要的东西」。

### 13.3 度量依赖哪几类引用，是量出来的

把某一类引用从模型里拿掉（重建模型时去掉这一类引用产生的边与事实），再算一遍每个度量：
值变了的，就是依赖这一类引用的度量。这张表**不可能和实现走偏** —— 改了实现，表自己会变。

两个模型是**用同一条路造出来的**：被测的那个和被遮罩的那些，都从契约文件读回来。
这一点是必须的：前端造出来的模型里还带着契约不写的东西（比如前端自己连出来的包依赖边），
拿它去比一个从契约读回来的模型，差出来的就不是「遮罩带来的变化」，而是「两条路造出来的差异」，
于是每一类引用都会假装自己被依赖。改成同源之后，两个模型之间唯一的变量就是被拿走的那一类。

于是「ATFD 靠不靠谱」有了答案：它依赖属性访问，属性访问的解析率是多少，它就有多少可信。

这个办法有它的灵敏度上限：**两类引用一起撑着同一个数字时，谁都测不出来。**
比如一个包的依赖同时来自一次调用和一个类型引用，遮掉任何一类，这个包还是依赖着对方，
数字不变，于是表里两栏都是空的 —— 结论成了「这个度量不依赖任何一类引用」，而它其实依赖。
这种漏报是保守的：它不会把不该依赖的类别算进来，只会让依赖关系少写几笔。

### 13.4 结论只有三种

| 结论 | 含义 |
|---|---|
| `COMPLETE` | 度量依赖的每一类引用都统计过，而且都解析成功 |
| `INCOMPLETE` | 有引用没解析出来，或者有度量依赖的引用类别前端根本没统计；清单里点名是哪几类 |
| `UNMEASURED` | 前端根本没找过引用，完整度无从判断 |

不带任何自造的百分比门槛：**核查不改任何阈值，也不产生任何缺陷**。

### 13.5 「没统计」不等于「解析成功」

有一件事必须分开说：**前端压根没统计某一类引用，和这一类引用全都解析成功，是两回事。**

假设某个度量依赖属性访问，而前端只统计类型引用、从来不统计属性访问，
那么这个度量的数字是算得出来的（模型里的事实都在），但没人说得清它所依据的那些
属性访问解析得好不好 —— 解析率是空的，不是 100%。

核查把这种情况单独标出来：

| 位置 | 内容 |
|---|---|
| 每个度量的 `unmeasuredDependencies` | 这个度量依赖的、前端没统计的引用类别 |
| 报告顶部的 `unmeasured` 节 | 哪些类别没统计，以及有多少个度量受它们影响 |
| 结论 | 只要有度量依赖的类别没统计，结论就不是 `COMPLETE`，而是 `INCOMPLETE`，并点名是哪几类 |

这样做的好处是：这类问题**藏不住**。前端少统计一类引用，核查立刻会发现，
而不是让报告安安静静地给出一个看起来很漂亮的 100%。



## 14. 绝对真值：小样例上的指标校验

上一节问的是「模型完整吗」。这一节问的是更前面的问题：**算出来的数字对不对**。
度量引擎可能在模型完整的前提下把公式写错，前端也可能在读文件时把数数错，
而这两种错在报告里都**看不出来**：数字彼此自洽，只是不是代码的数字。

### 14.1 此前没有绝对真值

本轮开始时，全仓 636 个测试里只有 32 个指标 id 带绝对值断言，**73 个一个都没有**；
跨语言一致性测试断言的是「两种语言的同一个数相等」，所以只要所有前端**一致地**算错，
它照样全绿。数字准不准，靠的是「同一个数在两个地方相等」，而不是「这个数就是这个数」。

### 14.2 两层校验

| 层 | 校验什么 | 真值从哪来 | 覆盖 |
|---|---|---|---|
| 核心指标引擎 | 公式 | 测试显式写出模型事实，期望值按本文档的口径**手算** | **106 个指标 id 全覆盖** |
| 各语言前端 | 读数 | 一个小样例，样例里每个数字都能用铅笔数出来 | **8 个前端各 10–11 例** |

核心层用手工构造的模型：模型里的每个事实（几个成员、几个属性、几对成员相关、
几处调用、几个包）都由测试自己写出来，期望值按第 0 至第 8 节的口径**手算**，不抄实现输出。
元测试 `everyMeasureHasAValueCountedByHand` 把指标注册表与已校验集合对比，
`missing` 必须为空 —— **今后新增指标而不配真值，构建就失败**。

前端层用各语言自己的小样例：Java 是 `com/example/truth/Shop.java`，TypeScript 是
`truth/shop.ts`，Python 是 `truth/shop/models.py`，Kotlin 是 `com/example/truth/models.kt`，
Go 是 `truth/shop/models.go`，C++ 是 `truth/shop/models.cpp`，ArkTS 是 `truth/shop.ets`，
JavaScript 是 `jtruth/shop.js`。样例刻意只有几十行，注释里直接写出每个成员应得的数字。
断言的不是「报告里出现了这些指标」，而是**事实**：复杂度、嵌套深度、LOC/NLOC、
可见性、访问器判定、耦合（ATFD / FDP / LAA / CBO / FANOUT / FANIN）与包族、系统族。

### 14.3 真值是手算的，不是抄的

期望值一律**按文档口径手算**。本轮共出现 9 处不符，逐条判定下来**全部是手算有误、
实现无误**：

| # | 手算错在哪 | 口径是什么 |
|---|---|---|
| 1 | 把 CM 算成「调用关系」 | CM 走**紧内聚**（只算共享属性），CM=2、NCM=1、LCOM_H=0.5 |
| 2 | 以为无人依赖的包入度是 1 | 入度 0、IF=0.0、D=1.0、MIF=2/3 |
| 3 | 把耦合模型里的 X 放进了另一个包 | 放错包会连累 CALLERS 与 INDIRECT_DEPS 两个数 |
| 4 | Java 样例里 `add` 算成 3 个参数 | 2 个 |
| 5 | Java 样例里 `CLIENT_CLASSES(goods)` 算成 1 | 0：只**读**属性不叫**调用** |
| 6 | TypeScript 样例里 `price` 算成 16 行 | 13 行；类型级 LOC 只算**成员**，22 而不是 25 |
| 7 | TypeScript 样例里 `NOPUBM` 算成 3 | 4：静态的 `add` 也是 public |
| 8 | Python 样例里属性个数算成 3 | Shop 有 2 个实例属性加 1 个类属性 |
| 9 | Kotlin 样例放在源根下 | Kotlin 的包按**目录**建，不按 `package` 声明建 |

这 9 处正是这套校验要证明的事：**实现与口径是相符的**。手算错的地方，实现没有跟着错；
手算对的地方，实现全部对上。换句话说，现在这 106 个 id 与 8 个前端都有了一个
**错不了的锚点**：实现一旦漂移，测试立刻变红。

### 14.4 顺带钉住的语言事实

小样例还把几条「以前只存在于实现里」的事实写成了断言：

- **Kotlin**：编译器为属性合成的访问器（`getX` / `setX`）是**类的成员**，
  隐式构造器也是成员且**自己没有行数**（LOC=0）；函数名像 getter（`getOpen`）
  **不算**访问器，只有属性才算。
- **Go**：可见性按首字母大写与否分两档，不分四档；构造器是 `NewXxx` 约定下的**包级**成员，
  不属于类型；访问器靠**函数体**判定，不靠名字。
- **C++**：访问器既看惯用名（`getX` / `setX` / `isX` / `hasX`），
  也看「是否以自己属性的名字交出那个属性」；构造函数永远不是访问器。
- **JavaScript**：类里的成员**没有**访问级别，一律 PUBLIC，所以两个属性都是 public，
  NPA 是 2 而不是 1。
- **Python**：可见性由下划线个数决定（`__x` 私有、`_x` 模块内、其余 public），
  `__init__` 是构造器也是成员，装饰器**不计入**成员的行数。

### 14.5 报告里的数也是对的

模型对了不等于报告对了：报告是另一个投影，它把每个实体的每个度量写进一张表。
键写错了、实体写错了，表里的数依旧自洽 —— 而模型是对的，报告是错的，
这种错在报告里看不出来。命令线因此被跑在小样例上，报告里的 **51 个数**
（类型、方法、包、系统四个实体）与手算的真值逐条比对，这同样是一条会变红的测试
（`JavaReportGroundTruthTest`）。



## 15. 报告层的绝对真值：九种语言 × 八处

第 14 节把真值钉在**指标**上：模型里的每个事实都有手算的期望值。
这一节把真值钉在**报告**上：用户真正读到的那张表，每个数都对得上。

### 15.1 报告是第三个可能被写错的地方

一次分析要经过三道投影：**源码 → 模型 → 度量 → 报告**。
第 14 节管住了前两道（读源码的前端、算度量的引擎），第三道此前没人管：
报告是另一个写出器，它把每个实体的每个度量写进一张表，
**键写错了、实体写错了、表里的数依旧自洽** —— 模型是对的，报告是错的，
而这种错在报告里**看不出来**：读者只会看到一列合理的数字。

### 15.2 校验的八处

报告不止有度量表。九种语言的小样例被命令行各跑一次，
报告的八处逐一与手算的真值比对：

| 处 | 比什么 | 为什么它也会错 |
|---|---|---|
| 实体键集合 | 报告里究竟有哪些实体 | 多写一个、少写一个，或把类型写成方法 |
| 度量表 | 每个实体的每个度量 | 把 A 的数写到 B 名下 |
| 金字塔 | 类数、方法数、行数、复杂度与它们的比值 | 聚合口径与度量口径不同源 |
| 关系 | 引用边、去重后的边、按种类分的边 | 边写错或漏写 |
| 包 | 包的清单、类型、自由函数、全局变量 | 包的口径（目录 / 包名）不同 |
| 模型完整度 | 引用总数、按种类的引用数、未解析数 | 前端漏数一类引用 |
| 质量指数 | 总分、每千行、按坏味道与属性的分摊 | 加权与归一 |
| 缺陷 | 缺陷 id、实体、级别、分值、证据、判定轨迹 | 判定条件与证据对不上 |

### 15.3 九种语言的对照

| 语言 | 样例 | 实体 | 包 | 引用 | 缺陷 | 比对的数 |
|---|---|---|---|---|---|---|
| Java | `truth/com/example/truth/*.java` | 9 | 1 | 9 | 无 | 134 |
| TypeScript | `truth/*.ts` | 9 | 1 | 9 | 无 | 138 |
| JavaScript | `jtruth/*.js` | 9 | 1 | 9 | 1（未充分利用的接口） | 152 |
| ArkTS | `truth/*.ets` | 9 | 1 | 9 | 无 | 138 |
| Kotlin | `truth/com/example/truth/models.kt` | 19 | 4 | 9 | 1（数据类） | 164 |
| Go | `truth/shop/models.go` | 8 | 1 | 12 | 1（数据类） | 153 |
| C++ | `truth/shop/models.cpp` | 10 | 1 | 9 | 1（数据类） | 160 |
| Python | `truth/shop/models.py` | 11 | 1 | 17 | 1（数据类） | 167 |
| Rust | `rust/simple/*.rs` | 32 | 2 | 16 | 2（数据类、SAP 破坏者） | 561 |

合计 **1767 个数**、**116 个实体键**，此外每个实体的度量键名也在比对之内。

### 15.4 顺带钉住的事实

- **引用按出现次数计，关系按去重后的（来源, 目标）对计**：Java 样例里
  `closed = closed + 1` 读了又写，所以是 **2 条引用、1 条边**。
  于是 Java 是 9 条引用、8 条边；Python 是 17 条、16 条。
- **Kotlin 的包按目录建**：样例落在四个目录里，于是报告里有 **4 个包**，
  其中三个没有自己的类型；`SYS_PACKAGES=4`、`classesPerPackage=0.5`。
- **Go 的结构体字段不是成员**：货物有三个属性、**0 个成员**，LOC 是 0；
  构造器 `NewShop` 属于包，是**自由函数**。
- **C++ 的构造器是成员**：店铺因此有 5 个成员而不是 4 个。
- **Python 写在构造器里的属性也算属性**：店铺有 5 个属性、3 个是 public。
- **JavaScript 没有访问级别**：两个属性都是 public，NPA 是 2 而不是 1。
- **Rust 把单元结构体绑给持有它的那个局部变量**：`let one = ReaderOne;` 写的是一个类型，
  不是一个值，前端因此把单元结构体的类型绑给这个变量，在它上面的调用解析得出来。
  只有这一种名字这样绑，因为 Rust 的文法把类型和值读成同一个形状。

### 15.5 出现的不符

写出这层真值时只出现 **1 处**不符：JavaScript 样例里店铺的 NPA 手算成 1，
实现给的是 2。判定下来**是手算有误、实现无误** —— JavaScript 的类成员没有访问级别，
两个属性都是 public（第 14.4 节已经写下这条事实，本轮手算时抄了 TypeScript 的值）。
其余 1205 个数一次就对上。

**Rust** 的真值是本轮写的，它也找出 **1 处**不符 —— 而这一处**是实现的缺陷、不是手算有误**：
「被谁调用」没有算包的自由函数，于是另一个模块里那个被 crate 根调用的自由函数一个调用者也没有（C5）。
同一层真值还找出同一类的第二个缺陷：系统里「写了两遍的代码占多少」在分母里算了自由函数、
在分子里没算（C4）。两处都已修。第三处是手算有误：Rust 的 promise 的子类个数是 0 而不是 1，
因为类与承诺之间的边是守约而不是继承（见 24.2 节）。

这一层把「读者看到的表」也纳入了可证明的范围：
**指标算对了不代表报告写对了，而报告写错了在报告里看不出来** ——
现在这一层也有了一个会变红的锚点。



## 16. 规则层的绝对真值：每条规则在自己的样例上触发一次

第 14 节把真值钉在**指标**上，第 15 节钉在**报告**上。这一节钉在**规则**上：
每一条规则在自己的样例上触发一次，报出来的缺陷集合与手算的真值**完全相等**。

### 16.1 规则是第四个可能被写错的地方

一次分析的第四道投影是 **规则 → 缺陷**：判据从模型里取数，命中就写下一条缺陷。
这一道此前没人管。它有两类错：

- **判据写错**：条件表达式本身不对（阈值、比较符、作用域）。
- **判据读错**：条件里的那个度量读到了别的数。

第一类会被「缺陷条目」部分暴露（判据不成立就不报，条目就少一条）；
第二类**完全看不出来** —— 规则不触发，或者在不该触发的实体上触发，
报告都「看起来正常」。而且规则是**静默**的：一个永远不触发的规则，
在报告里只是让缺陷列表短了一点，没有任何迹象说明它本该触发。

### 16.2 校验的八组样例

每个样例只放一种代码，样例的注释里直接写出判据要读的那些数。
命令行在每个样例根目录上跑一次，缺陷集合与手算真值比对：

| 样例根目录 | 规则 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 15 | 23 |
| `hierarchy/` | 继承族 | 3 | 5 |
| `method/` | 方法级 | 9 | 9 |
| `coupling/` | 耦合族 | 9 | 27 |
| `packages/` | 包级 | 3 | 6 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类 | 5 | 5 |

合计 **81 条发现**、**38 条规则**（21 条类型级 + 8 条方法级 + 8 条包级 + 1 条架构层），
每条规则都在自己的样例上触发过。样例文件 **59 个**（另有两个给解析问题用的坏文件）。
表里「本组里的规则数」是按组数的，所以同一条规则在几个组里出现就算几次；
**37 是去重之后的数**。

### 16.3 比对的是「精确集合」，不是「至少包含」

真值断言的是**完全相等**：多一条或少一条都会红。
级别、分值、证据里的每个数也逐条比对。

分值的规律是 **score = weight × 严重级系数**（LOW 1 / MEDIUM 2 / HIGH 3）；
架构层的循环依赖是唯一的例外：**score = 配置分 + 环长 × 0.1**（两个包的环是 3.2）。

### 16.4 判据会重叠，这是事实不是 bug

- 上帝类的成员必然**也是**特性依恋：读十个外来属性、不读自己类的任何东西，
  于是 `atfd = 10 > 5` 且 `laa = 0 < 1/3`。
- 耦合 21 个类的类必然**也是**精神分裂的类：`cbo = 22 > 10` 且 `tcc = 0 < 0.2`。
- 环里的两个包必然**都**不稳定：它们的 `IF` 与依赖包的最大 `IF` 相等。
- 所以样例的注释里写明了「同一个类为什么命中好几条规则」。

### 16.5 顺带钉住的事实

- **`DELEGATIONS`**：调用**恰好一个**外部方法、且**不碰任何数据**的成员数。
  参数不算数据，字段算 —— 所以纯转发的成员算委托，读写自己字段的成员不算。
- **`CLUMP_PARAMS`**：团是在 **≥3 个不同 owner** 的签名里共同出现的参数类型对，
  而且常见类型（`String`、`Integer`、`List`…）不算团 —— 所以样例用的是自定义类型。
- **`DUP_LINES`**：重复块是**连续 5 行形状相同**，而阈值是 **10 行** ——
  两个只有几行的类不会互相算重复。
- **包级的 `A` 与 `IF`**：`IF = CE/(CA+CE)`，`A` 是抽象类占比；
  环里的两个包各有一个具体类、各依赖对方一次，所以 `A = 0`、`IF = 0.5`。
- **`MIDDLE_MAN` 的 `nom >= 2`**：类里只有一个成员时不触发 ——
  转发方法读了自己的字段时，它不是「委托」，委托数是 0。

### 16.6 这层真值顺带修掉的一个前端缺陷

写这层真值时发现：**Java 前端只在整个文件解析失败时才上报解析问题**，
文件只读懂一半时一声不吭。后果是：模型里少了那个文件的一半类型，
而报告不吭声 —— 报告描述的是一个**比实际更小的程序**。
现在**解析问题一律上报**（`JavaParseProblemTest` 1 例：
回退修复则测试红，恢复则绿）。

这层真值的 **80 条发现一次就对上**，没有出现不符。

要说清楚这一层管的是什么：它管的是**查准方向** —— 判据成立时它确实会报，
证据里的数确实是对的。**查全率**（真实工程里该报而没报的）仍然未知，
那还是 F3：缺的是「已知正确答案」的语料。



## 17. 规则层的真值：TypeScript

第 16 节把真值钉在 **Java** 的规则上。这一节把它钉在 **TypeScript** 上：
同样的设计，同样的八组样例，另一门语言。

### 17.1 为什么还要再来一遍

规则判据写在 YAML 里，八种前端共用同一套判据，但**每种前端读事实的方式不同**。
同一条判据在另一种语言里读到的数可能不是同一个数：读到的属性不是同一个属性、
链上的环不是同一环、耦合的类型不是同一批。
而判据一旦读错，报告看上去完全正常 —— 缺陷要么多了一条，要么少了一条，
没有别的迹象。所以这一层要**每种语言各来一遍**。

### 17.2 规模

八组样例、**77 个样例文件**、**39 条规则**（类型级 22 + 方法级 8 + 包级 8 + 架构层 1），
**81 条发现**（76 条 + 测试内生成的大类的 5 条），与 Java 的一一对应。

### 17.3 三处与 Java 不同的地方

这三处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道：

1. **链长多一环**：TypeScript 的链长把**属性读取**也算作一环
   （`this.leaf.next()` 里的 `this.leaf` 是一环），而 Java 与 Python
   只数**方法调用**。同一段代码在 Java 是 6 环（MEDIUM），在 TypeScript 是
   7 环 —— 判据带一条 `chain_length >= 7`，于是级别从 MEDIUM 变成 HIGH。
2. **耦合数多一个**：TypeScript 的返回类型 `number` 是一个类型引用，
   所以耦合数比「它交谈的类型数」多一；Java 的 `int` 被装箱成 `Integer`，
   也是多一。于是 `Excessive` 是 22（21 个目标 + `number`），
   `Schizophrenic` 是 12（11 个 + `number`）。
3. **空包也违反稳定抽象原则**：一个自己没有任何类型、却被别的包依赖的包，
   `A = 0`、`IF = 0`，于是 `|A + IF - 1| = 1 > 0.3`。样例里放全局常量的
   `source` 包就是这样。

### 17.4 顺带钉住的事实

- **TypeScript 的包就是目录**：分析根目录叫 `_root`，它的子目录是
  `dup`、`stable` 这样单独的名字，**不是** `_root.dup`。
- **接口**记为 `is_interface = 1`（与 Java 相同）。
- **未用的 import** 记在**声明这个文件的类型**名下；一个文件里没有任何类型时，
  这个事实没有地方放，于是不报。
- **静态成员**同时计入 `nom` 与 `nstatic`。
- **属性**（私有的也算）计入 `noa`，只有公开的计入 `npa`。
- **全局变量**（模块级的 `export const`）挂在**包**上；读了别的包的全局变量，
  `cross_package_global_accesses` 就是 1。
- **重复代码**：TypeScript 的行签名与 Java 一样按「标识符长度 + 标点」归一，
  所以同样的两段代码在两种语言里得到同样的 `dup_lines`（10 与 11）。
- **工程的配置会被读**：属于分析根目录的 `tsconfig.json`（往上最近的那一个）
  由编译器自己读，它的 `baseUrl`、`paths`、`jsx` 就是编译器的选项。于是带别名的
  import 是工程里某个文件的 import，它指名的类型也是工程里的类型。
  **配置不决定的事**：读哪些文件由脚本自己收集，配置里的 `include` 与 `exclude`
  不缩小这个集合 —— 真正缩小它的是命令行上的排除项。
- **标记里的元素就是一次调用**：元素 `<Card order={order} />` 调用它所指的组件。
  标签指向工程里的**类型**就是构造那个类型：调用它的构造器，而该类型是持有这个
  元素的成员的依赖。标签指向工程里的**成员**就是调用那个成员。**标记不说的东西**：
  元素自身的类型是不知道的 —— 那是框架给它的类型 —— 所以对元素本身的调用
  （`card.render()`）不解析。
- **这门语言的模块按每一种写法都被读了**：`require` 的调用就是对它所指模块的
  import，它绑定的名字就是那个模块里的名字；`module.exports`（以及 `exports.Name`）
  是文件交出名字的方式，所以它交出的类型是**已暴露**的（`is_exported = 1`）；
  `export { A } from './x'` 是对它所指模块的 import，带着它交出的名字。`require`
  绑定了却没人用的名字是**未使用的 import**，与 ES 模块里没人用的 import 一样。
  **语言不说的东西**：什么都不交出的文件不持有已暴露的类型，而对库里某个模块的
  import 不说明工程里的任何事。

- **JavaScript 工程没有语言本身没有的缺口**：语言给每个对象都带的属性（`constructor`）属于
  语言，而不属于工程的模型；持有函数的属性是类的**成员**，不是属性（所以它不在属性里并不是
  缺口）；绑定模式绑定的名字（`const { bold } = this.library`）是函数体里的名字，而不是工程的
  声明 —— 这样的调用根本不计数，因为前端说不清它调用的是谁。**语言不说的东西**：基类读的成员
  由哪一个派生类持有（D214），以及一个用 `module.exports = async (...) => { ... }` 交出函数的
  模块交出的那个函数叫什么（D213）。

- **成员不一定在读它的地方找的那个位置**：用 `module.exports = async (npm, opts) => { ... }`
  交出函数的模块，持有一个没有自己名字的函数，所以模型把它记成**模块所属那个包的成员**，
  用的是模块自己的名字，而把它引进来的那个 `require` 的绑定，正是把调用带过去的那个东西；
  此外，一个类可以把成员留给派生自它的那些类，所以派生类也一起找。**前端不说的东西**：
  是哪一个派生类持有那个成员，所以**不画边** —— 错的边比没有边更糟。

- **包图跟着 import 走**：一次 import 就是写它的模块对它所指模块的依赖，不管模块的函数体
  有没有调用它的成员，所以一个包带着**它 import 了哪些包**（`imports`），包图由它们建起来，
  而不只是由模型的边建起来。没人用的 barrel 不持有成员，也不产生任何关系，而它在包度量里
  照样看得见。**契约说的**：契约的版本是 `archanalyzer.model.v5`，旧版本的文件仍然可读 ——
  这样的文件里 imports 是空的，所以一份在之前写出的模型，它的包图仍然只跟着关系走。

### 17.5 同样的话要说一遍

这一层管的仍然是**查准方向**：判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。

---



## 18. 规则层的真值：JavaScript

上一节把真值钉在 **TypeScript** 的规则上。这一节把它钉在 **JavaScript** 上：
同样的设计，同样的八组样例，用 TypeScript 编译器读取的这一族语言里的第三门。

### 18.1 为什么还要再来一遍

两个方言共用同一个编译器，但不共用同一套规则：`javascript-flaws.yml` 有自己的判据，
而**同一判据在另一门语言里读出另一个数，会留下一份看起来完美无缺的报告** ——
发现多一条或少一条，别的什么都看不出来。所以这一层**每种语言都要做一遍**。

两个方言的规则只在**四处**不同 —— 数据类、暴露状态、精神分裂的类与未充分利用的接口 —— 其中三处写在下面（暴露状态的阈值是标定出来的，见《度量口径》§12.7）。

### 18.2 规模

八组样例、**75 个样例文件**、**39 条规则**（22 条类型作用域、8 条方法作用域、
8 条包作用域，外加架构层的 1 条），**90 条发现**（七组里的 78 条、分裂模块这一组的 7 条，加上测试自己写出的
那个大类的 5 条）—— 比 TypeScript 多九条：方言带来的三条写在下面，分裂模块带来的六条是
语言事实 —— 这门语言没有抽象类型，于是样例里的五个包与中心包也都违反了稳定抽象原则。

### 18.3 与 TypeScript 不同的六处

这六处不是缺陷，是**语言的事实**，写下来是为了让看报告的人知道：

1. **未充分利用类型的判据看的是导出，不是接口**：JavaScript 根本没有接口，
   TypeScript 的判据（`is_interface == 1`）永远不会触发。JavaScript 的判据是
   `is_exported == 1 and fanin == 0 and nom >= 1`：**文件交出去而没人用的类型都会被报出来**。
   未导入样例里的那个类型就是其中之一 —— 它必须导出，因为另一个文件的导入语句点名了它，
   而没有任何东西依赖它。
2. **数据类的判据要两个访问器，不是四个**：有两个或三个访问器的类型在 JavaScript 里会被报出来，
   在 TypeScript 里不会。样例里有四个，两种方言都会报它。
3. **胶囊所在的包违反了稳定抽象原则**：这门语言**没有抽象类**，所以上帝类的五个胶囊在那里是具体的，
   而一个被别人依赖、里面却没有抽象之物的包正是对这条原则的违反。在 TypeScript 里同一个包
   装着五个抽象类，不会被报出来。
4. **类型是推断出来的，不是写下来的**：没有类型的参数是 `any`，**一条引用都不算**。
   因此样例里凡是必须知道的参数，都在编译器的文档里写明了类型（`@param {Name} name`）；
   而项目内不写导入就使用的类型仍然找得到 —— 编译器给出符号的声明，模型按声明把它连起来。

5. **精神分裂的类的判据不读契约**：TypeScript 的判据是 `tcc < 0.2 and nif > 1 and client_classes > 2`，
   JavaScript 的判据是 `tcc < 0.2 and client_classes > 2` —— 这门语言没有接口也没有抽象类，
   契约数恒为 0，那一段永远不会成立。所以发散的那个目标在 JavaScript 里被报出来，在 TypeScript 里
   没有 —— 它兑现的契约不超过一个。

6. **分裂模块这一组比 TypeScript 多六条发现**：稳定抽象原则的判据读的是抽象类，
   而这门语言根本没有抽象类，于是样例里的五个包与中心包也都违反了这条原则。
   分裂模块自己的判据仍然只触发一次，和 TypeScript 一样。

### 18.4 顺带钉住的事实

- **JavaScript 的包按目录建**，和 TypeScript 一样：分析根目录叫 `_root`，
  它的子目录叫 `dup`、`stable` 等等 —— **不是** `_root.dup`。
- **类的成员是公开的**：JavaScript 不写访问级别，类里的每个成员对所有人可见，
  只有站在文件作用域上的声明才只对本包可见。
- **静态成员**和 TypeScript 一样，计入 `nom` 和 `nstatic`。
- **属性**计入 `noa`，只有公开的属性计入 `npa`。
- **未使用的导入**属于声明这个文件的类型；没有声明任何类型的文件无处存放这个事实，因此它不报。
- **全局变量**（模块层的 `export const`）属于**包**；读了另一个包的全局变量的类型，
  其 `cross_package_global_accesses` 为一。
- **重复代码**：JavaScript 一行的签名和 TypeScript 一样被归一化，
  所以同样的两段代码在两种语言里给出同样的 `dup_lines`（10 和 11）。

### 18.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。



## 19. 规则的地面真值：Python

上一节把真值钉在了 **JavaScript** 的规则上。这一节把它钉在 **Python** 的规则上：
同样的设计，同样八组样例，也是这个家族里第一个用语言自己的解析器的前端。

### 19.1 为什么还要再做一遍

Python 的规则集是独立的一份文件 `python-flaws.yml`，它与核心的规则集在**五处**不同。
一条判据在另一种语言里读到了另一个数，留下的报告看上去依然完全正常：发现多一条或少一条，
别的什么都看不出来。这五处写在下面。

### 19.2 规模

八组样例、**76 个样例文件**、**39 条规则**（类型级 22 + 方法级 8 + 包级 8 + 架构层 1），
**103 条发现**（八组里的 98 条，加上测试自己写出的那个大类的 5 条）。

| 样例根 | 规则族 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 15 | 24 |
| `hierarchy/` | 继承这一族 | 3 | 5 |
| `method/` | 方法级 | 10 | 10 |
| `coupling/` | 耦合这一族 | 10 | 45 |
| `packages/` | 包级 | 3 | 6 |
| `globals/` | 别的包的全局数据 | 2 | 2 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类 | 5 | 5 |

合计 **103 条发现**、**39 条规则**，每条规则都在自己的样例上触发过。表里「本组里的规则数」
是按组数的，所以同一条规则在几个组里出现就算几次；**38 是去重后的数**。

### 19.3 与核心不同的五处

这五处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道：

1. **长参数表的判据紧一档**：`nparam > 4`，不是 `nparam > 5`。Python 有关键字参数和默认值，
   而一份需要它们的签名本身就是味道，所以五个参数已经算长。上帝类的十七个成员和调用它的
   客户端各带五个参数，因此这里比 TypeScript **多出十八条发现**。
2. **长函数的判据紧一档**：`loc > 70`，不是 `loc > 80`。Python 一行一条语句，七十行已经算长。
3. **深嵌套的判据紧一档**：`max_nesting >= 3`，不是 `max_nesting >= 4`。Python 用缩进表示层级，
   三层嵌套已经难读。
4. **未充分利用抽象的判据看的是抽象类**：Python 根本没有接口，核心的判据（`is_interface == 1`）
   永远不会触发。Python 的判据是 `is_abstract == 1`，而一个类在某个方法带 `abstractmethod`
   装饰器时才算抽象。
5. **数据类的判据看状态也看行为**：Python 没有 getter/setter 的约定，所以一个只带属性和构造函数的
   类就是数据类。羡慕样例里的那个包和密集样例里的三个类型因此在 Python 里被报出来，在 TypeScript 里
   没有 —— **多出四条发现**。

### 19.4 顺带钉住的事实

- **Python 的包按目录建**，和 TypeScript、JavaScript 一样：分析根目录叫 `_root`，
  它的子目录叫 `dup`、`stable` 等等 —— **不是** `_root.dup`。
- **构造函数就是一个成员**：`__init__` 计入 `nom` 和 `wmc`，而内聚不看它 —— 内聚看的是
  既不是静态也不是构造函数的那些成员。
- **`self` 不是参数**：成员的参数个数不算它，所以 `def total(self, bag)` 是一个参数，不是两个。
- **property 是访问器**（`@property`），**静态成员**（`@staticmethod`）计入 `nstatic`。
- **写在类体里的属性计入 `noa`**，写在 `self` 上的也一样；可见性看名字：`_name` 是 protected，
  `__name` 是 private。
- **装饰器不属于成员体**，所以也不属于它的长度。
- **全局变量**（模块层的赋值）属于**包**；读了另一个包的全局变量的类型，
  其 `cross_package_global_accesses` 为一。
- **类型是推断出来的**：没有注解的参数是一个说不清的对象，**一条引用都不算**。
  因此样例里凡是必须知道的参数都写了注解。
- **重复代码**：Python 里成员的文档字符串是一行代码，所以两个兄弟类写的那块是**十二**行，不是十一行，
  兄弟重复的占比是 1.0。
- **Python 没有抽象类**：一个类在某个方法带 `abstractmethod` 装饰器时才算抽象，而上帝类的五个胶囊
  一个也没带。于是胶囊所在的包是**具体的**，而一个被依赖、又没有抽象成员的包违反了稳定抽象原则
  —— 这条发现在 TypeScript 里没有，因为那里的胶囊是抽象类。
- **调用链只数方法调用**，和 Java 一样：读一个字段不算链上的一环。因此 Python 的样例要写六次
  `next` 加一次 `value` 才到七环，同样六次调用在 Java 里是六环，在 TypeScript 里是七环 —— 那里读字段
  也算一环。
- **上帝类的参数是五个**，参数的类型就是胶囊样例里的那些类型：数据团的判据要两两成组，而十七个成员
  的这五个参数只是一组，所以上帝类不会被报成数据团。
- **另一个模块的基类不是模型的缺口**：模块的 import 语句就是「这个名字来自另一个模块」的证据，
  而基类的名字可能带着它来自的模块（`abc.ABC`）。泛型基类的类型实参被剥掉（`Generic[RT, CT]` 说的是
  那个泛型类型，不是它第一个实参的类型），而代表模块里另一个名字的名字（`Base = MutableMapping`）
  会被跟到它背后的那个名字。带着模块写的项目自己的基类（`class OfProject(models.Base)`）是那个模块里的
  那个类，而不是碰巧同名的另一个类。
- **调用可以作用在项目的模块上**：`Image.new(...)` 调的是模块 `Image` 的函数 `new`，
  `ImagePalette.ImagePalette(...)` 造的是那个模块里的类 `ImagePalette`。绑定接收者名字的 import 说明它是
  哪个模块，而包的模块说明这个包把名字绑到了同名模块本身，还是它里面的一个名字。
- **没有接收者的调用可以造出项目的类**：`Order(...)` 造的是模块里的类 `Order`，而类的名字在语言里
  就是它的构造器的名字。
- **类从模型不持有的基类继承来的成员不是模型的缺口**：模型持有的是工程，不是标准库，于是 `dict` 这样的
  基类的成员不在模型里，它们不在模型里并不是模型的缺口。直接或间接派生自这样基类的类，同样要交代这些成员。
- **基类模型不持有的类，有一个模型不持有的祖先**：模型持有的是工程，不是工程的编译扩展，于是扩展里的类不在
  模型里，从它继承来的成员也不是模型的缺口。
- **注解指向的类型不是工程里同名的那个类型**：绑住那个名字的 import 说明它来自哪个模块，而工程之外的模块不在
  模型里。注解指着这样一个类型的参数，手里拿着的是一个类型说不清的对象，它上面的读取与调用对模型什么也说明不了。
- **调 `__new__` 就是造出那个类的对象**：语言有两个构造器，而模型把初始化对象的那个记在 `__init__` 这个名字下。
- **根包里的相对 import 指名它的一个模块**：根包也是包，而自己就是一个包的工程，它的模块就摆在它的
  `__init__.py` 旁边。
- **模块持有的成员，限定名里带着那个模块**：自由函数叫 `module::name(arity)`，全局变量叫
  `module::name`，因为同一个包里的两个模块可能持有同名的成员。
- **没有接收者的调用落到调用方所在模块的那个函数上**：Python 的模块层先于其他一切，
  参数个数只在那个模块的函数之间做决断。
- **读模块的成员落到模块持有的那个成员上**：模块的全局变量是当全局数据读的，模块的类是对那个类型的引用。
- **读模块层用 import 绑住的名字不是缺口**：模型装着模块的赋值和它的类，不装着它的 import 做的那些绑定。
- **工程里多个类共用的名字由写下它的模块来定**：模块自己声明的那个类，或者 import 把名字绑到的
  那个模块里的类；限定名也这么说。说不清是哪个类的名字，就不指向任何类。
- **注解指着外面模块的一个类型，就不指着工程的任何类型**：绑住名字的 import 说明它来自哪个模块，而工程里
  那个用安装时的名字被 import 的模块，也还是工程的模块。
- **一个包里的两个同名类就是两个类**：包的名字分不出它们，模块的名字分得出，而在自己的包里不是独一份的
  类，就带着它声明所在的模块。
- **读一个类在运行时才回答的属性，是那个类的一次数据访问**：定义了 `__getattr__` 的类对问它的每个名字
  都答得上来，而它在运行时持有的属性没有写在源码里。模型里没有它的字段，它不在模型里并不是模型的
  缺口。
- **typing 指名的容器是容器，不是它装着的东西的类型**：`List[Order]` 指标准库的列表，跟 `list[Order]`
  一样，而它装着的类型是元素类型。typing 的名字只有来自 typing 时才是容器的名字。
- **通过 super 读祖先的成员，就是读那个成员**：名字要到祖先的成员里去找，而不只看属性，
  因为 property 是类的成员而不是它的属性。
- **模块的别名是写下它的那个模块的别名**：import 把名字绑到的那个模块，或者写下名字的模块自己，
  说明它是哪个别名；工程的任何模块都没有绑上别名的名字，就不指向任何别名。
- **工程的泛型说的是工程的那个类**：括号前面的名字就是那个类 —— 模块自己声明了同名的类，
  或者 import 把名字绑到了工程内一个模块的类；typing 的名字仍然说它们说的。
- **import 绑到工程之外的模块上的名字，不指着工程的任何类**：工程里同名的那个类是另一个类；
  而模块绑到工程内模块上的名字仍然可以是那个模块的类，没有任何 import 绑住的名字也一样。
- **类前面的名字只有真的指着模块时，才指着模块**：把名字绑住的 import 说明这个名字是什么，
  而持有这个名字的模块说明那个东西是什么。`from .compat import httplib` 绑住的是名字 "httplib"，
  而模块 `compat` 把它绑到标准库的模块 `http.client` 上：`httplib.HTTPSConnection` 说的是
  标准库的那个类，而不是工程里同名的那个类。
- **import 把名字绑到一个名字上**：`from . import types as t` 把名字 "t" 绑到包里的模块 "types" 上，
  而 `import a.b as c` 把名字 "c" 绑到模块 "a.b" 上。import 的事实说明了它是哪一种写法，
  因为模块的名字是模块，而名字的名字不是。
- **mixin 读到的成员，可能是它的派生类点名的那个基类的成员**：mixin 不点任何基类，而用它的类
  还点了另一个，于是 mixin 在接收者上读到的成员是那个基类的成员。当派生自 mixin 的某个类有一个
  模型不持有的祖先时，这次访问不计数 —— 那个祖先和那个成员，模型两样都不持有。
- **相对 import 只有在工程确实持有那个模块时，才指着工程的一个模块**：文件所在的包可能有根本不是源码的
  模块 —— 包的编译扩展 —— 而这样的 import 绑住的名字说的是那个扩展，模型不持有它的任何成员。
- **拿着链式调用结果的变量，拿的是链上最后一次调用返回的东西**：先解析最后一次调用的接收者，再在它
  里面找最后一次调用点名的那个成员；链上第一次调用的类型是接收者的类型，而不是这个值的类型。
- **调用语言自己写的属性，不是对模型的调用**：语言在每个对象上都写了几个属性 —— `self.__class__(...)`
  造一个接收者的类的对象，`self.__getattribute__("name")` 按语言的办法读一个属性。项目一个都没写，
  所以模型也不持有它们的任何成员：调用接收者的类时到达的是那个类的构造器，调用语言那套机制则既不
  算解析成功，也不算缺口。

- **限定名只有当限定部分指着工程的模块时，才指着工程的类**：类前面的名字说明这个类来自哪个模块，
  而工程之外的模块不持有工程的任何类 —— 工程里同名的那个类是另一个类。
- **在工程的类上调用的构造器，到达那个类的构造器**：`Marker.__new__(Marker)` 造一个标记类的对象，
  而模型以 `__init__` 这个名字持有那个类的构造器。
- **模块用 import 绑住的名字，说的就是 import 绑住的东西**：模块 `urllib3/util/__init__.py` 写的是
  `from .wait import wait_for_read`，于是 `util.wait_for_read(socket)` 这次调用到达的就是模块 `wait`
  声明的那个函数。

- **继承有两条路都到达的成员，是一个成员**：菱形继承的那些类共用一个基类，而那个基类的
  成员是一个成员，不是每条路各一个。
- **在运行期回答每一个名字的类**：定义了 `__getattr__` 的类回答每一个名字，而模型不持有它的任何
  成员 —— 这种名字的读取不是缺口，这种名字的调用也不是。
- **typing 的容器说的是标准库的容器**：typing 的那些抽象容器 —— `Iterable`、`Sequence`、`Mapping`
  —— 同样说的是标准库的容器，而类型实参前面的名字不指着工程的任何类。
- **类型实参前面的名字，说的是 import 绑给它的那个类**：import 可以把名字绑到另一个名字的类上，
  而那个类可能是 import 指名的模块自己声明的，也可能是从另一个模块取来的。
- **调用的接收者可以是另一个调用的结果**：在它上面被调用的成员是语言写在每个对象上的那个，
  `__call__`，而那个值拿的是它返回的东西。
- **方法里叫 "cls" 的那个参数，顶掉了那个类**：参数顶掉了那个类，而它的注解说明
  它是什么；没有叫这个名字的参数的方法仍然说的是那个类。
- **import 绑到工程内模块的某个值上的名字，不是工程的类**：import 说明这个名字是什么，
  而值不是类；读取于是到达值拿着的那个类。
- **调用链的第一环可以是成员自己的接收者**：那个接收者的类就是链上那个类型，链从那里
  继续走。
- **构造器只有在把参数交给属性的时候，才把参数交给属性**：可能是参数的值 —— 一个名字，
  或者名字之间的选择 —— 描述了那个属性；而是调用、是属性的读取的值，给属性的是别的
  东西，属性就没有类型。
- **检查说出它测试的那个对象是什么**：`isinstance` 检查收窄变量的类型 —— 在检查的
  函数体里、在离开函数的那个检查之后的代码里，以及在一串检查的 `else` 里，那里用的是
  注解减去那些检查之后剩下的类型；`hasattr` 检查则说出这个属性在运行期是有的，不管
  那个对象是什么类型。
- **类体可以把成员放在条件下面**：条件说的是这个成员*什么时候*在，而不是它*在不
  在*，而这个成员照样属于这个类。
- **写一个属性就把属性造出来了**：工程把属性写在对象上，那个对象的类就持有这个
  属性；模型持有那个类，所以它也得持有那个属性。
- **循环绑到字面量上的名字说出写的是哪个属性**：那个循环写下它所代表的每一个
  字面量对应的属性。
- **链条接着它最后一个调用往后走**：链条拿的是调用后面那个属性所拿的东西，而不是
  调用返回的东西。
- **函数体里的 import 在那个函数体里绑定名字**：那个名字代表 import 绑的东西，
  而不是同名的那个类。
- **类的元类是类的基类**：元类的方法写在类上的那些属性属于这个类。
- **基类可以指着语言里的一个类**：模块把那个名字绑到它身上，而从那个
  别名派生的类从它派生。
- **基类可以由一次调用造出来**：被调用者说的是那个类从哪里来，而别的模块的
  被调用者造出的是那个模块的类。
- **一个类的元类也是类**：`type(X)` 是那个类 X 的元类，而别的模块里那个类
  的元类是别的模块里的一个类。
- **守卫给的那个对象的类型就是被写进属性的那个值的类型**：属性拿着
  那个值拿着的东西，而守卫说出那个值是什么。
- **没有接收者的调用到达的是 Python 的模块层**：类的方法需要它的接收者，
  而语言的内建 —— `list`、`print`、`stat` —— 又常常和工程里某个方法同名；
  那个名字到达的是模块的函数，而不是类的方法。
- **一个模块可以用两个导入绑同一个名字，而拿着它的是最后一个**：标准库的模块
  `warnings` 先导入 warnings 的纯 Python 实现，之后再导入 C 那个，所以运行的时候
  `warnings.warn` 是 C 模块里的那个函数。
- **星号导入绑定的是它所指模块的全部名字**：`from posix import *` 绑定的是模块
  `posix` 的那些名字，代码随后写的那个名字就是其中之一 —— 模型里没有模块
  `posix` 的成员，而那个名字不在模型里并不是模型的缺口。
- **类的槽就是它持有的属性**：类可以用 `__slots__` 声明自己的属性，槽里的每个名字
  都是这个类的属性；解释器自己加的那两个槽 —— `__dict__` 与 `__weakref__` ——
  不是这个类的属性。
- **基类就是基类那个名字所指的类**：星号导入绑定它所指模块的每个名字，而限定名
  顺着它所指模块解析 —— 那个模块声明的类，那个模块导入并转手出去的类，以及那个
  模块用另一个名字绑定的类。工程之外的模块的类不是工程的类，它在模型里的缺失不是
  模型里的缺口。
- **一个类的成员是它声明的成员加上它的基类声明的成员**：mixin 把那个成员留给使用
  它的类，而那个类还点名了另一个基类 —— mixin 在接收者上读的那个属性就是那个基类
  的属性。
- **一个模块用好几个类绑定的名字什么类也不指**：模块 `selectors` 把名字
  `DefaultSelector` 绑到平台那个选择器的类上，而前端不能随手挑一个 —— 错边比
  没有边更糟。
- **导入绑定的那个名字指的是导入给它的那个名字**：`from email import
  _header_value_parser as parser` 把名字 `parser` 绑到模块 `email` 的名字
  `_header_value_parser` 上，而那个名字指的成员是那个名字的成员，不是写出来的
  那个名字的成员。
- **接收者的模块只由导入给出**：接收者的其余部分是那个模块的成员，整个接收者的
  路径不是一条路径 —— `sys.platform` 指的是模块 `sys` 的成员 `platform`，
  不是工程里的模块 `platform`。
- **模块可以给自己的类一个属性**：`IPv4Address._constants = _IPv4Constants` 把
  属性 `_constants` 给类 `IPv4Address`，而赋值的那个值说的是属性装着什么。
- **模型没有持有的祖先的类把那个名字留给那个祖先**：`super().minimum_version`
  可能是模型没有持有的那个编译扩展的成员，而模型并没有漏掉它。
- **一条调用的链拿住的是调用后面那个属性所拿住的东西**：`t = get_theme(...).difflib` 拿住的是
  主题的 `difflib` 属性，而不是这次调用返回的东西；就地读的链（`Codec().decode`）读的是
  那次调用造出的对象的属性。
- **走过类上那个字面量的循环，把一个名字绑到字面量里的每一个名字上**：
  `for attr in self.ATTRS: setattr(self, attr, value)` 写的是类上那个字面量点名的那些
  属性，而源码把那些名字写下来了。
- **拿住实例的局部变量拿住写在它上面的那些属性**：`obj = super().__new__(cls)` 造出的是
  这个类的对象，而方法 `__new__` 交出去的是它造出的那个对象，于是写在那个局部变量上的
  属性就是这个类的实例属性。
- **模块的辅助函数可以给模块自己的类一个属性**：
  `defproperty(cls, name, doc)` 把属性 `name` 给类 `cls`，而模块用它自己的
  类和属性的名字调用它。
- **类可以从模块的函数取自己的构造器**：`partialmethod.__new__ = _partial_new`
  让那个函数成为这个类的构造器，而它写在它造出的对象上的属性就是这个类的
  实例属性。
- **类继承的是整条基类链的属性**：查找沿着整条基类链往上走，而不只是走到类的直接基类。
- **模块可以按字面量里的名字绑定自己的全局变量**：`globals()[name] = value` 绑定的是那个名字对应的全局变量，而那些名字写在模块的循环走过的一个字面量里。
- **标准库的工厂造出的类派生自 tuple**：它拿住工厂点名的那些属性，而把它当作基类的类照样拿住它们。
- **写成表达式的基类是模型没有持有的祖先**：模型里没有 `type(Meta)` 与 `Meta if flag else object` 这样的名字，而这样的类不在模型里并不是模型的缺口。
- **一次绑定好几个名字的赋值把每一个名字都声明了**：`S, T = ' \t'` 把名字 "S" 与 "T" 绑上，而写着那次赋值的类为每一个名字持有一个属性。
- **标准库的枚举拿住枚举机制给它的那些属性**：`member.value`、`member.name` 与 `self._name_` 是 `enum` 模块的机制写下的、不是源码写下的，而前端在枚举那个类上读它们。
- **一次绑定好几个名字的赋值的那些全局变量还没有进模型**：跨模块读全局变量的那条规矩会画到那些名字其实指的是别的模块的一个成员的边上，而错边比没有边更糟。
- **一个类里面声明的另一个类是工程的类**：`class Order: class Line: ...` 让 `Line`
  成为一个类，而那个类的名字带着声明它的那个类的名字。
- **类体看得见它自己声明的那些类**：`class BulkLine(Line)` 派生自 `Order` 的类体
  声明的那个类 `Line`。
- **typing 的具名元组就是语言里的元组**：`class Pair(typing.NamedTuple):` 造出一个
  派生自 `tuple`、并拿住类体声明的那些属性的类。
- **每个对象都拿住一份它自己的状态**：`self.__getstate__()` 是语言的调用，而那个
  名字属于语言，不属于工程。
- **语言内建的名字不是别的模块的全局变量**：跨模块读全局变量的那条规矩在名字是 Python 的内建、
  而身体所在的模块没有用导入绑定它的时候不画边。
- **标准库的双端队列是容器，而不是它装着的东西的类型**：`deque[Event]` 点的是标准库的
  双端队列，与 `list[Order]` 一样，而它装着的那个类型是元素类型。
- **星号导入把名字交给它点名的那个模块的星号导入**：那个名字代表这条链尽头那次导入
  绑定的东西，而这条链在工程之外绑定的名字不是模型的成员。
- **对别的模块的类的调用，可能是对模型没有持有的成员的调用**：有一个模型不持有的祖先的
  类拿住那个祖先的成员，而模型并不缺它们。
- **模块的绑定比工程里同名的那个类靠前**：模块自己绑定名字 ——
  `Flags = re.compile(...)` 把它绑到标准库的一个值上 —— 而工程里带着同样简名的
  那个类是另一个类。模块绑到模型没有类型的值上的名字代表模型之外的东西，而
  这样的基类是模型不持有的类。
- **拿住描述符的那个属性的值是描述符造出来的**：声明了 `__get__` 的类是描述符，
  而那个属性的值是它的 `__get__` 返回的东西。模型没有那个值的类型，而在它上面
  的调用对模型什么也没说。
- **模块交给自己的那些成员就是模块的成员**：模块可以把一个对象的成员交给自己的
  命名空间 —— "globals().update((name, getattr(context._default_context, name)) for
  name in __all__)" —— 而那样的名字的调用走到了那个对象的成员上。
### 19.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。



## 20. 规则的地面真值：C 与 C++

上一节把真值钉在了 **Python** 的规则上。这一节把它钉在 **C 与 C++** 的规则上：
同样的设计，同样八组样例，写在一种前端用自己的解析器读文件、包就是工程目录、
而类型本身不带命名空间的语言里。

### 20.1 为什么还要再做一遍

C 与 C++ 的规则集是独立的一份文件 `cxx-flaws.yml`，它与其它前端的规则集在**五处**不同。
一条判据在另一种语言里读到了另一个数，留下的报告看上去依然完全正常：发现多一条或少一条，
别的什么都看不出来。这五处写在下面。

### 20.2 规模

八组样例、**51 个样例文件**、**38 条规则**（类型级 21 + 方法级 8 + 包级 8 + 架构层 1），
**88 条发现**（八组里的 83 条，加上测试自己写出的那个大类的 5 条）。

| 样例根 | 规则族 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 14 | 27 |
| `hierarchy/` | 继承这一族 | 3 | 5 |
| `method/` | 方法级 | 10 | 10 |
| `coupling/` | 耦合这一族 | 10 | 28 |
| `packages/` | 包级 | 3 | 5 |
| `globals/` | 别的包的全局数据 | 2 | 2 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类 | 5 | 5 |

合计 **88 条发现**、**38 条规则**，每条规则都在自己的样例上触发过。表里「本组里的规则数」
是按组数的，所以同一条规则在几个组里出现就算几次；**37 是去重后的数**。

**C 与 C++ 的两个重复样例现在写着同样的行。** 样例 `simple/dup` 与样例 `simple/sibling` 用了同样的
名字与同样的运算，于是跨包的复制是同一段文本的复制：规则 `SIGNIFICANT_EXTERNAL_DUPLICATION` 报出
两个包（各 22 行，HIGH），`dup` 样例里的两个类也被报成重复代码（各 11 行）。这就是这张表的 simple
组比原来多四条发现的原因：新增规则的两条，以及旧样例没有的重复代码的两条。

### 20.3 与其它规则集不同的五处

这五处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道。它们不是拿同一个规则集比的：
第一条与第五条是与**核心**的差别，第二条、第三条与第四条是与 **Python** 的差别 —— 这三处的判据，
核心与 C 与 C++ 是一样的。

1. **不必要耦合那条规则没有带过来**：Python 与三个 Web 方言的规则集都带 `UNNECESSARY_COUPLING`，
   C 与 C++ 的规则集没有。C 与 C++ 没有可以被判定为没用的 import —— 没人用的头文件是构建的味道，
   不是设计的味道。它有的是 `GLOBAL_DATA_ACCESS`，所以核心里 `UNNECESSARY_COUPLING` 的位置，
   在 C 与 C++ 的规则集里是 `GLOBAL_DATA_ACCESS`。
2. **长函数的判据松一档**：`loc > 80`，不是 `loc > 70` —— `loc > 70` 是 Python 的判据，这一条核心
   与 C 与 C++ 一样。C 与 C++ 的一行很宽，大括号自己占一行，所以八十行已经算长。
3. **深嵌套的判据松一档**：`max_nesting >= 4`，不是 `max_nesting >= 3` —— `max_nesting >= 3`
   是 Python 的判据，这一条核心与 C 与 C++ 一样。C 与 C++ 用大括号表示层级，三层嵌套还没有把版面挤满。
4. **长参数表的判据松一档**：`nparam > 5`，不是 `nparam > 4` —— `nparam > 4` 是 Python 的判据，
   这一条核心与 C 与 C++ 一样。上帝类的十七个成员和调用它的客户端各带五个参数，
   因此在这里**不会**被报出来，而在 Python 里会被报出来。
5. **数据类的判据升级时不看访问器**：核心的档要求 `nom_acc >= 8`，C 与 C++ 的档不要求。
   C 与 C++ 的属性通常都是公开的，所以数据类走的是 inFusion 措辞里「很多公开属性」那一支，
   而不是「很多 getter」那一支。

另外两处是所有非核心前端都一样的，也一并写在这里：数据类的判据**没有访问器这一项**
（`noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3`），未充分利用抽象的判据看的是**抽象类**
（`is_abstract == 1`），因为 C 与 C++ 根本没有自己的接口来承载这个承诺。

### 20.4 顺带钉住的事实

- **类型的名字就是它的本名**：`GodClass`，不是 `god.GodClass`，因为 C 与 C++ 没有自己的包。
  成员的名字带着它的参数个数：`Chained::length(0)`。
- **类型的包是第一个提到它的那个文件所在的目录**，而文件按路径的字符串顺序读。包样例和架构样例
  都是围绕这个事实设计的：被依赖的那个包排在前面（`core`、`mid`、`top`、`user1`），环的两半
  在第三个目录（`wiring`）里接起来 —— 先读到的那一半不能提到另一半。**前置声明也算提到**，
  所以一个只写了 `class Right;` 的头文件已经把那个类型认到自己目录下了。
- **一个类型的大小是它各个成员的行的总和**，不是它声明所占的跨度：一百个成员、每个十六行的大类
  是 **1600** 行。成员的大小是它声明的跨度，**含**收尾的那个大括号。
- **调用链写在一行时，第二环之后就断了**，因为解析器给同一行里的每个调用各自的身份。
  因此样例里的链写在七行上，它是七环。
- **成员那块重复代码含声明它的那一行和它函数体的那些行**；收尾的大括号计入成员的大小，却不计入那一块。
  所以样例里那十行是**十一**行，兄弟重复的占比是 11/12，不是 1.0。
- **语言替类型写出来的构造函数也是一个调用**，所以一个先构造出别的包的类型、再调它的成员，
  调了两个方法，就不算纯粹的转发：包样例里的中间包是两次转发，不是三次。
- **const 引用不能调用不是 const 的方法**，临时量也不能绑到不是 const 的引用上：所以调用别的类型的方法的
  那些样例把对象按普通引用交出去，而只读字段的那些样例仍然用 const。
- **一个自己没有类型、却被别的包依赖的包会违反稳定抽象原则**：全局变量所在的包和胶囊所在的包都被报出来，
  因为它们是具体的，而且是稳定的。
- **参数的类型就算按值传也是一条引用**，所以上帝类的耦合把那五个在别的包里的胶囊算了进去，
  而胶囊所在的包就是被依赖的那个包。

### 20.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。



## 21. 规则的地面真值：ArkTS

上一节把真值钉在了 **C 与 C++** 的规则上。这一节把它钉在 **ArkTS** 的规则上：
同样的设计，同样八组样例，写在一种前端用 ArkTS 官方编译器读文件、包就是工程目录、
而类型还可以写成组件的语言里。

### 21.1 为什么还要再做一遍

ArkTS 的规则集是独立的一份文件 `arkts-flaws.yml`，它离 TypeScript 的规则集最近：
只差**三处**。一条判据在另一种语言里读到了另一个数，留下的报告看上去依然完全正常：
发现多一条或少一条，别的什么都看不出来。这三处写在下面。

### 21.2 规模

八组样例、**77 个样例文件**、**39 条规则**（类型级 22 + 方法级 8 + 包级 8 + 架构层 1），
**81 条发现**（八组里的 76 条，加上测试自己写出的那个大类的 5 条）——与 TypeScript 一一对应。

| 样例根 | 规则族 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 15 | 22 |
| `hierarchy/` | 继承这一族 | 3 | 5 |
| `method/` | 方法级 | 8 | 8 |
| `coupling/` | 耦合这一族 | 9 | 27 |
| `packages/` | 包级 | 3 | 6 |
| `globals/` | 别的包的全局数据 | 2 | 2 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类 | 5 | 5 |

合计 **81 条发现**、**39 条规则**，每条规则都在自己的样例上触发过。表里「本组里的规则数」
是按组数的，所以同一条规则在几个组里出现就算几次；**38 是去重后的数**。

### 21.3 与 TypeScript 不同的三处

这三处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道：

1. **长函数的判据松一档**：`loc > 120`，不是 `loc > 80`。界面描述天生就长，
   因为它是一棵组件树，而树是一行一个节点写的。所以长函数样例里是六十条语句、
   **124** 行，而 TypeScript 的同一个样例是四十五条语句、**94** 行。
2. **数据类的判据只要三个访问器**：`nom_acc >= 3`，不是 `nom_acc >= 4`，
   而且只允许**一个**普通成员（`nom_nonacc <= 1`），TypeScript 允许两个。
   一个带状态又要搭出界面的组件，有一个成员不是访问器，判据恰好允许这一个。
3. **数据类升档的档只要六个访问器**：`nom_acc >= 6`，不是 `nom_acc >= 8`，
   所以数据类的级别在 ArkTS 里比在 TypeScript 里早升一档。

TypeScript 有的那两个事实这里也一样，写在第 17 节里：调用链把读字段也算作一环
（样例里的链是 7，级别从 MEDIUM 升到 HIGH），耦合把返回值的类型也算进去
（过耦合的类是 22，精神分裂的类是 12）。

### 21.4 顺带钉住的事实

- **ArkTS 的包就是目录**，分析的根叫 `_root` —— 与 TypeScript 一样。
- **样例是用 ArkTS 官方编译器读的**，编译器在这 59 个文件上**一条诊断都没有报**：
  被编译器拒收的样例教不了规则任何东西。
- **组件也是类型**：ArkTS 的 `struct` 在交给解析器之前被改写成 `class`，
  所以组件和其它类型一样被度量。
- **组件的成员还没有角色**：`build()` 与生命周期方法在模型里就是普通成员，
  因为契约里没有它们的位置（这是前端还没关掉的缺口，见《前端能力审计》第 3.5 节）。
  所以 ArkTS 的规则层还不懂组件长什么样：这里写下的真值是普通类与接口的真值，
  组件的真值仍然开着。
- **ArkTS 的工程里也可以有 TypeScript 文件**：OpenHarmony 的语言是 TypeScript 的分支，
  混合工程会把部分代码写成 `.ts`。前端读这两种扩展名的文件，相对 import 按编译器
  自己的顺序解析到 `.ets` 文件或 `.ts` 文件。声明文件（`.d.ts`）只写出形状、不写实现，
  所以不读。
- **调用链与耦合的读法与 TypeScript 一样**，因为这两个前端共用同一副骨架。

### 21.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。



## 22. 规则的地面真值：Kotlin

上一节把真值钉在了 **ArkTS** 的规则上。这一节把它钉在 **Kotlin** 的规则上：
同样的设计，同样八组样例，写在一种前端用 Kotlin 编译器读文件、包就是工程目录、
而类型带着编译器替它写出来的构造函数的语言里。

### 22.1 为什么还要再做一遍

Kotlin 的规则集是独立的一份文件 `kotlin-flaws.yml`，它与核心的规则集差**四处**。
一条判据在另一种语言里读到了另一个数，留下的报告看上去依然完全正常：发现多一条或少一条，
别的什么都看不出来。这四处写在下面。

### 22.2 规模

八组样例、**77 个样例文件**、**38 条规则**（类型级 22 + 方法级 8 + 包级 7 + 架构层 1），
**107 条发现**（八组里的 102 条，加上测试自己写出的那个大类的 5 条）。

| 样例根 | 规则族 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 14 | 28 |
| `hierarchy/` | 继承这一族 | 3 | 5 |
| `method/` | 方法级 | 10 | 10 |
| `coupling/` | 耦合这一族 | 9 | 43 |
| `packages/` | 包级 | 3 | 8 |
| `globals/` | 别的包的全局数据 | 2 | 2 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类 | 5 | 5 |

合计 **107 条发现**、**38 条规则**，每条规则都在自己的样例上触发过。表里「本组里的规则数」
是按组数的，所以同一条规则在几个组里出现就算几次；**37 是去重后的数**。

### 22.3 与核心不同的四处

这四处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道：

1. **长参数表的判据紧一档**：`nparam > 4`，不是 `nparam > 5`。五个参数在 Kotlin 里
   已经算长，所以上帝类的十七个成员和调用它的客户端都被报出来，而在其它前端里不被报出来。
2. **上帝类的判据只要三份外来数据**：`afd > 2`，不是 `afd > 5`。Kotlin 的类更容易读到
   别的类的状态，因为它的属性是公开的，调用方直接就能读。
3. **数据类的判据只要三个访问器**：`nom_acc >= 3`，不是 `nom_acc >= 4`。编译器替属性写出
   访问器，所以三个属性就是三个访问器：只带属性的类在 Kotlin 里是数据类，在 Java 里不是。
4. **数据类升档的档只要八个属性和六个访问器**：`noa >= 8 and nom_acc >= 6`，
   而不是 `noa >= 10 and nom_acc >= 8`，所以数据类的级别在 Kotlin 里比在核心里早升一档。

调用链与耦合的读法与核心一样，TypeScript 有的那两个事实这里也一样：耦合把返回值的类型
也算进去（过耦合的类是 22，精神分裂的类是 12），**自己没有任何类型的包**被别的包依赖时
也违反稳定抽象原则。

### 22.4 顺带钉住的事实

- **Kotlin 的包就是目录**，分析的根叫 `_root`。一个文件的包是它所在的目录，
  不是它自己写的那行 `package`，所以两者必须一致。
- **编译器替每一个类写出构造函数**，而构造函数是它的成员：一个只有转发方法的类有两个成员，
  中间人那条规则因此对它成立。
- **编译器替属性写出访问器**，而访问器是类的成员：三个属性就是三个访问器，
  所以只带属性的类是数据类。
- **伴生对象的成员属于伴生对象自己**，不属于持有它的类：样例里的工具类被报在伴生对象上，
  而持有它的那个类只有一个构造函数，别无他物。
- **语言替类型写出来的构造函数也是一个调用**，所以一个先构造出别的包的类型、再调它的成员，
  调了两个方法，就不算纯粹的转发：样例里那个不稳定的包在 Kotlin 里不是中间人，
  而依赖稳定包的那三个客户端是。
- **调用链只用调用搭起来**，因为读属性不是调用：样例里的链是 6，同一段代码在 TypeScript 里
  是 7，级别留在 MEDIUM，而在 TypeScript 里升到 HIGH。
- **一个类型的复杂度要算上构造函数**：测试写出的那个大类的复杂度是 401，不是 400，
  因为语言写的那个构造函数也做了一次决定。类型的大小是各个成员的行的总和，
  而构造函数没有自己的行，所以同一个类是 1300 行。
- **接口与 object 没有构造函数**，所以样例里那个接口只有一个成员，不是两个。

### 22.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。



## 23. 规则的地面真值：Go

上一节把真值钉在了 **Kotlin** 的规则上。这一节把它钉在 **Go** 的规则上：同样的设计、同样的八组样例，
写在一门「包就是工程目录、类型什么都不继承、层级就是接口嵌入」的语言上。

### 23.1 为什么还要再做一遍

Go 的规则集是独立的一份文件 `go-flaws.yml`，它与核心的规则集差**七处** —— 比任何一门前端都多。
一条判据在另一种语言里读了另一个数，留下的报告看上去完全正常：发现要么多一条、要么少一条，没有别的迹象。
这七处写在下面。

### 23.2 规模

八组样例、**68 个样例文件**、**37 条规则**（前端规则集 36 条 + 架构层 1 条），
**109 条发现**（八组里的 103 条，加上测试自己写出的那个大类型的 6 条）。

| 样例根 | 规则族 | 本组里的规则数 | 发现数 |
|---|---|---|---|
| `simple/` | 类型级的简单判据 | 13 | 24 |
| `hierarchy/` | 继承这一族 | 3 | 4 |
| `method/` | 方法级 | 11 | 14 |
| `coupling/` | 耦合这一族 | 13 | 48 |
| `packages/` | 包级 | 2 | 5 |
| `globals/` | 别的包的全局数据 | 2 | 2 |
| `architecture/` | 架构层 + 同两个包上的包级判据 | 3 | 5 |
| `split/` | 分裂模块 | 1 | 1 |
| blob（测试内生成） | 超过一千行的大类型 | 6 | 6 |

合计 **109 条发现**、**37 条规则**，每条规则都在自己的样例上触发过。表里「本组里的规则数」
是按组数的，所以同一条规则在几个组里出现就算几次；**36 是去重后的数**。

### 23.3 与核心不同的七处

这七处不是缺陷，是**语言事实**，写在这里是为了让读报告的人知道：

1. **数据类的判据不要访问器**：`noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3`，
   不再要求 `nom_acc >= 4`。Go 没有 getter 的约定，所以只带属性的类型在 Go 里是数据类，
   在 Java 里不是。
2. **深嵌套的判据紧一档**：`max_nesting >= 3`，不是 `max_nesting >= 4`。
   Go 用制表符缩进，三层嵌套已经不好读。
3. **扭曲层级的判据只要三层的深度**：`dit > 2`，不是 `dit > ${DEPTH_HIERARCHY_MAX}`。
   Go 没有类继承，Go 的层级就是接口的嵌入，三层就已经不好读。
4. **长函数的判据紧一档**：`loc > 70`，不是 `loc > 80` —— Go 用制表符缩进，它的一行更宽。
5. **长参数表的判据紧一档**：`nparam > 4`，不是 `nparam > 5`，所以上帝类的十七个成员
   会被报出来，在别的前端里不被报出来。
6. **传统破坏者的判据看接口**：`is_interface == 1 and noi >= 1 and nnew == 0`，
   不是 `noo_superclass >= 1 and nnew == 0`。一个实现了接口却没有自己方法的具体类型
   不是传统破坏者，它只是 Go 最普通的写法。
7. **工具类的判据不要静态成员**：`nom >= 3 and noa == 0`，
   不是 `nom >= 3 and nstatic == nom and noa == 0`。Go 根本没有静态成员，
   所以每个只带方法的类型都是工具类。

核心的两条规则**没有带过来**：拒绝继承那条（Go 没有继承，也就没有可拒绝的继承），
以及不必要耦合那条（Go 里没被用到的 import 是编译器的错误，不是设计的坏味道）。
核心没有的一条规则**带了过来**：全局数据那条 —— 别的包的全局变量在 Go 里是真的耦合。

每条规则的**严重度与权重**与核心完全一致 —— 实测差异为 0。**档位**少一些：
Go 只有三条规则保留了自己的档（上帝类、重复代码与消息链），其余二十四条用规则自身的严重度。

### 23.4 顺带钉住的事实

- **类型的包就是它所在的目录**，所以包样例与架构样例都按目录搭出来，
  被依赖的那个包由它所在的目录命名。
- **类型的成员是它的方法，属性是它的字段**：三个字段、零个方法的结构体有三个属性、零个成员。
- **语言约定的构造器（`NewXxx`）是包级的自由函数**，不是类型的成员，
  所以它不计入类型的成员，也不会让一个类型成为工具类。
- **访问器看的是成员的方法体**，不是它的名字 —— Go 没有 getter 的约定：
  只读自己类型的字段、不调用、不写、不分支的成员就是访问器。
- **接口的方法是接口的成员**，接口本身是一个类型。
- **Go 的层级就是接口的嵌入**：内嵌了接口的类型是它的子类型，
  所以类型的深度是它一路到根内嵌的接口个数，而**内嵌同一个接口的两个类型是兄弟** ——
  样例里的那两个兄弟因此被报成显著兄弟重复。**内嵌结构体只是它的属性，不是边**，
  所以这样的链深度恒为 1，扭曲层级那条规则在那里保持沉默。
- **方法的接收者不算它的参数**，所以五个参数的方法就是五个参数的方法，在 Go 里是长参数表。
- **成员那一行的归约结果保留每个标识符的长度**，所以等长的两个名字归约后相同、
  不等长的就不同：样例里的两个兄弟刻意用等长的名字，于是声明成员的那一行也属于重复块，
  那个成员有十一行重复；而复制粘贴样例里的两个成员名字不等长，声明它们的那一行不属于重复块，
  两个成员各有九行 —— 两个成员的二十二行里的十八行。
- **调用链只用调用搭起来**，因为读属性不是调用：样例里的链是 6。
- **耦合把返回值的类型也算进去**，所以耦合过度的那个类型是 22、精神分裂的那个是 12。
- **类型的大小是各个成员的行的总和**，所以测试写出的那个大类型是 1500 行、复杂度 500。
- **自己没有任何类型的包**被别的包依赖时也违反稳定抽象原则，所以样例里的那几个包被报了出来。

### 23.5 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。





## 24. Rust：语言的事实

Rust 前端是第九个前端。它用一个纯 Java 的文法解析 Rust —— `antlr/grammars-v4` 项目的文法，
外加五处本地的补丁 —— 再把结果投影到与其余八个前端相同的模型上。下面写的都是**语言的事实**，
而不是前端的决定：前端只读源文件写下的东西，不猜。

### 24.1 impl 块不是类型

Rust 把一个类型的成员写在 `impl` 块里，而这个块本身不是类型：它只是写一个类型的办法。
因此前端的模型把 `impl` 块里的成员放进这个块所属的类型里：

- `impl Point { fn norm(&self) -> f64 }` 把 `norm` 放进 `Point`；
- `impl Startable for Point { fn start(&self) }` 同样把 `start` 放进 `Point`，并画出 `Point`
  与 `Startable` 之间的那条边；
- `trait Startable { fn start(&self); }` 把 `start` 放进 `Startable`，因为 trait 持有它承诺的成员。

这一点在度量上看得见：Rust 的类型没有嵌套类型，一个类型的成员就是它的各个 `impl` 块的成员。
一个类型有两个 `impl` 块 —— 一个放带接收者的成员，一个放关联函数 —— 它就把它们全收下，
而成员的元数不数接收者：`fn value(&self)` 是零个参数的成员，`fn fact(n: i32)` 是一个参数的成员。

### 24.2 trait 是承诺，不是父类

trait 写的是类型**必须做什么**，而不是它**拥有什么**。模型把它当作 `INTERFACE` 类的类型，
而核心把承诺挡在类的树之外：`MetricContext.isHierarchyEdge` 只在两个类型同属一族时才算那条边 ——
两个类，或者两个契约。

于是 Rust 上继承族的数字由语言本身定死：

| 度量 | Rust 类型的值 | 为什么 |
|---|---|---|
| `DIT` | 1 | Rust 根本没有类继承，没有类型有祖先 |
| `ANCESTORS` | 0 | 同上 |
| `NDD` | 0 | 同上 |
| `HIT` | 0 | 同上 |
| `NOO_SUPERCLASS` | 0 | trait 不是父类 |
| `NOI` | trait 承诺的成员个数 | 承诺被兑现了，承诺里的成员要算 |
| `NOO` | 类型里兑现承诺的成员个数 | trait 实现里的成员替换掉 trait 里的成员 |
| `NNEW` | 不在任何 trait 里的自有成员个数 | 类型自己写的成员 |

Rust 的规则集读的是承诺的树，而不是类的树：畸形的继承要求深度大于二，于是在一棵三层的承诺树上
触发；传统的破坏者只看承诺 —— 一个扩展了另一个承诺、却什么都不写的承诺，就是它在 Rust 里的样子。
**在 Rust 上不可能触发的是被拒绝的遗赠**：Rust 根本没有继承，这条规则不在它的规则集里，规则层的
真值断言它保持沉默。

### 24.3 泛型是普通类型，生命周期不是类型

泛型类型就是模型里的一个类型，它的名字就是写下来的那个名字：`struct Stack<T>` 是类型 `Stack`，
模型里既没有叫 `T` 的类型，也没有叫 `Stack<T>` 的类型。类型参数的名字被记成包里已知的名字，
所以对它们的引用永远不是模型缺掉的类型。

生命周期根本不是类型：`struct Holder<'a>` 说的是一次借用的时间，不是类型，模型也不为它留位置。
生命周期从成员的签名里消失，成员的参数类型里装的是值的类型，不是借用的时间。

### 24.4 宏是模块的成员

`macro_rules!` 定义是它所在模块的成员，也像成员一样被调用。**宏的正文照原样被读**：
文法的补丁给了它宏的重复运算符和宏模式里的波浪号，词法分析器在两者上面都不会停住。
**站在宏正文里的成员不被度量**：文法把正文读成一棵记号树而不是一列成员，
所以宏里的函数不在模型里。宏本身在模型里，带着它的名字和它的规模，而规模保住了它的行数。

### 24.5 模块里的变量就是全局量

站在模块作用域上的 `static` 或 `const` 不属于任何类型，是模型里的全局变量，
和 Go 里包作用域上的变量是同一回事。读它或写它的成员画出一条 `GLOBAL_ACCESS` 边，
全局数据这一族就数它。

### 24.6 Rust 的判定点

复杂度是一个加判定点的个数，规则与其余八个前端一致：

| 写法 | 判定点 |
|---|---|
| `if` | 1 |
| `else if` | 1（`else if` 的条件是它自己的条件） |
| `else` | 0（它是其余分支都没走时留下的那个分支） |
| `if let` | 1 |
| `match` | 分支的个数（`match` 本身不决定什么，决定的是分支） |
| `while`、`while let`、`for`、`loop` | 各 1 |
| `&&`、`\|\|` | 各 1（它们是短路运算） |
| `?` | 0（它传播错误，它不分支） |

### 24.7 访问器看函数体决定

Rust 没有 getter 的约定，所以前端不按名字猜：一个读了本类型的数据、不调用任何东西、
不读别的类型的数据、不走任何分支、也不写本类型的数据的成员是访问器 —— 和 C、C++、Go 一样。
写成 `fn value(&self) -> i32 { self.seed }` 的成员在 Rust 里是访问器，在 Java 里不是，
因为 Java 里的 `getSeed()` 是靠名字成为访问器的。

**写入是记下来的。** 前端读函数体里的赋值，记下那些写了持有它的那个类型的状态的赋值，
于是「写了又读回」的成员 —— `fn add(&mut self, amount: i32) { self.total = self.total + amount; }` ——
不是那个状态的读取者。不记的话，每一个碰到自己类型的状态的成员都会被算成它的访问器，
Rust 项目的访问器数就什么也不说了。

### 24.8 可见性

Rust 有三级，模型也有三级：

| Rust 里写的 | 模型里的可见性 |
|---|---|
| `pub` | `PUBLIC` |
| `pub(crate)`、`pub(super)`、`pub(in path)` | `PACKAGE` |
| 什么都不写 | `PRIVATE` |

trait 实现里不写 `pub` 的成员是私有的，trait 里不写 `pub` 的成员对世界也是私有的：
一个承诺不把它的操作开放给所有人。

### 24.9 审计表里的第九列

shapes 程序 —— 三层的类型、一个契约与兑现它的类型、一个枚举、模块的计数器、一次递归、
两个函数体相同的成员，以及一次跨模块的调用 —— 也用 Rust 写了一遍，审计表因此有**九种语言**的
**807 个格子**。其中 **74** 个与 Java 那一列不同，每一个都是 Rust 的事实：

| 度量 | Java | Rust | 语言的事实 |
|---|---|---|---|
| `SYS_PACKAGES` | 2 | 4 | Rust 有 crate 根模块，程序的两个模块之上还有一层 |
| `SYS_GLOBALS` | 0 | 1 | Rust 的模块计数器是 `static`，Java 的是某个类型的静态属性 |
| `SYS_LOC`、`SYS_NLOC` | 42 | 44 | Rust 的计数器在 `unsafe` 块里写全局量 |
| `SYS_ABSTRACTNESS` | 0.2 | 0.1 | Java 有抽象类，Rust 没有 |
| `pkg:core` 的 `A` | 0.222 | 0.111 | 同上：trait 是程序里唯一的抽象类型 |
| `pkg:core` 的 `D`、`DESCENDANT_RATIO`、`AVG_NDD`、`AVG_HIT` | 不同 | 不同 | Rust 的类型树是空的，因为 Rust 没有继承 |
| `pkg:core` 的 `PACKAGE_LOC` | 39 | 41 | Rust 计数器的 `unsafe` 块比 Java 的函数体多写两行 |
| `type:Base` 的 `IS_ABSTRACT` | 1 | 0 | Rust 没有抽象类 |
| `type:*` 的 `IS_STRUCT` | 0 | 1 | Rust 的类型是结构体 |
| `type:*` 的 `IS_EXPORTED` | 0 | 1 | Rust 的每个类型都是导出的，而 Java 没有导出这一说 |
| `type:Middle`、`type:Leaf` 的 `DIT` | 2、3 | 1、1 | Rust 没有类继承：中间那个持有基类，叶子那个持有中间那个 |
| `type:Middle`、`type:Leaf` 的 `ANCESTORS`、`NOI` | 1、2 | 0、0 | 同上：父类型是字段，不是父类型 |
| `type:Base`、`type:Middle` 的 `NDD`、`HIT` | 1、2 / 1、1 | 0、0 / 0、0 | 同上：Rust 的类型树是空的 |
| `type:Middle`、`type:Leaf` 的 `DELEGATIONS` | 1、1 | 0、0 | Java 里对父类型的调用是委派，Rust 里是对字段的调用 |
| `type:Middle`、`type:Leaf` 的 `INHERITED_FIELDS`、`INHERITED_OPS_USED` | 1、1 | 0、0 | Rust 什么都不继承：持有父类型的那个字段是自己的属性 |
| `type:Middle`、`type:Leaf` 的 `NOA`、`ATTR` | 0 | 1 | 持有另一个类型的字段是该类型的属性 |
| `type:Middle` 的 `NIF` | 1 | 0 | 层级的基类在 Java 里是抽象类，在 Rust 里是普通结构体，所以中间那个在那里没有履行的契约 |
| `type:Color` 的 `NOA`、`NSTATIC_FIELDS`、`NPA` | 3 | 0 | Rust 枚举的变体不是模型里的属性，而 Java 枚举的常量是隐式的静态字段 |
| `type:Counter` 的 `NOA`、`NSTATIC_FIELDS`、`ATTR` | 1 | 0 | 模块的计数器是全局量，不是类型的属性 |
| `type:Counter` 的 `NPA` | 1 | 0 | 同上 |
| `type:Counter` 的 `GAGD` | 0 | 1 | 同上：写全局量的成员违反全局数据这条规则 |
| `type:Counter` 的 `LOC`、`NLOC`、`MAX_LOC`、`AVG_LOC` | 4 | 6 | Rust 的 `unsafe` 块 |
| `method:Counter.bump` 的 `LOC`、`NLOC` | 4 | 6 | Rust 的 `unsafe` 块 |
| `method:Counter.bump` 的 `GLOBAL_ACCESSES` | 0 | 1 | 这个成员写了模块的全局量 |
| `type:Base` 的 `NOM_ACC`、`NOM_NONACC`、`WMC_SUB` | 0、1、1 | 1、0、0 | Rust 的访问器看函数体决定，不看名字 |
| `type:ContractImpl` 的 `NOPUBM` | 1 | 0 | trait 实现里的成员不写 `pub` 就是私有的 |

程序的缺口数在 Rust 上也是 **0**：契约的承诺通过承诺的值被找到，基类的成员通过持有它的字段被找到，
模块的计数器通过它的名字被找到。

### 24.10 同样的话还要再说一遍

这一层仍然管的是**查准方向** —— 判据成立时它确实会报，证据里的数确实是对的。
**查全率**仍然未知，那还是 F3。


### 24.11 Rust 的规则真值

度量有自己的真值，报告有自己的真值，而**规则**需要第三份：判据该报时确实报、
不该报时确实不报。一条永远不触发的规则只会让发现列表变短，而报告看上去两种情况都完全正常。

`RustRuleGroundTruthTest` 为 Rust 写下这份真值：其余前端用的那**八组样例** —— 简单的那几类、
层级、方法、耦合、包、全局数据、架构与分裂模块 —— 也用 Rust 写了一遍。测试比对的是发现的**集合**而不只是规则的
列表，所以多一条或少一条发现都会让测试变红；每一处发现的等级、分数与证据里的每一个数也要对上。

| | |
|---|---|
| 样例文件 | `arch-analyzer-rust/src/test/resources/rrules/` 下的 **56** 个 Rust 文件 |
| 规则集里的规则 | **36** 条 |
| 发现 | **111** 条 |
| 测试用例 | **9** 例（一组一例） |

**Rust 规则集里的每一条规则都在自己的样例上触发**。 其中两条读的是承诺之树，层级的样例说明了这一点：
四个承诺的链给出深度 1、2、3、4，于是畸形的继承报出第三个承诺与第四个承诺；而那个兑现了父承诺却不写
自己东西的子承诺，被传统的破坏者报出。调用链也被读到了：调用链的样例走了六个调用，那条链长六，
消息链那条规则报出了它。

写这层真值还钉住了**十一条语言事实**，报告就立在它们上面：模块是模型里的一个包；trait 是承诺而不是祖先，
于是 Rust 的类之树是空的，而承诺之树就是 trait 之树；实现块里的成员属于它实现的那个类型，
trait 定义里的成员是 trait 的成员；一个类型持有另一个类型时持有的是一个字段，所以那是组合而不是继承；
成员的接收者不是参数；成员的调用按名字与参数个数绑定；泛型就是普通类型，而生命周期根本不是类型；
判定点是分支，而 Rust 的问号传播错误时并不分支；声明的可见性就是它写的那样；调用链只由调用搭起来，
所以读字段不是链上的一环；宏是它所在模块的成员，而宏体在交给解析器之前就被清空了。
### 24.12 Rust 的报告真值

指标有自己的真值，规则有自己的，**报告**还需要第三样：报告是数字到达读者那里的地方，
而一个落到错键上的数字会让模型是对的、报告是错的 —— 这种错在报告里看不出来。

`RustReportGroundTruthTest` 为 Rust 写下这层真值：命令行在前端的样例（两个模块的 crate）上跑一遍，
报告的**八处**与从样例源码手算出来的真值逐项比对：实体键集合、度量表、金字塔、关系、包、
模型完整度、质量指数，以及带证据与判定轨迹的缺陷。

| | |
|---|---|
| 报告里的实体 | **32**（5 个类型、24 个成员、2 个包与系统） |
| 比对的数 | **561** |
| 缺陷 | **2**（点的数据类、另一个模块的 SAP 破坏者） |
| 用例数 | **3** |

前端还持有第二层真值：`RustModelRoundTripTest` 写出样例的模型，经核心的语言中立形式读回来，
把每个实体的每个度量、每个类型的种类、导出标记与模型的边逐项对比。

写下报告这层真值还钉住了**四条语言事实**，这个样例的数字就立在它们上面：枚举的变体不是模型里的
属性，于是样例里的枚举一个属性也没有；承诺不是守住它的那个类型的祖先，于是 Rust 的每个类型的
深度都是 1、子类个数都是 0；模块里的自由函数是包的成员，那 17 个就是系统的自由函数；单元结构体
是类型而不是值，于是 `let one = ReaderOne;` 把单元结构体的类型绑给这个变量，在它上面的调用
解析得出来。


