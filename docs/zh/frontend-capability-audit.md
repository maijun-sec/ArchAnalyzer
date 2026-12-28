> [../en/frontend-capability-audit.md](../en/frontend-capability-audit.md) | **中文**

# 前端能力审计清单

本文是**审计表**：把每种语言的语法特性摊开，写清「要测出来就得解析到什么」，
再和当前的实现逐条对照，列出所有不足的地方。表里的每一行都是一个可核对的事实，
不是印象；「当前实现」一列给的是文件与行号，「状态」一列写的是实测的结果。

> 口径：文档里的数字与结论一律以运行时实测为准（同《度量口径》的规矩）。
> 审计的每一行都写明**缺口的性质**：
> - **前端缺口**：模型契约装得下，只是前端没解析出来 —— 改前端即可；
> - **契约缺口**：模型契约本身没有这个位置 —— 要先改 core 的契约，再改前端。

---

## 0. 审计方法

1. **语法特性**：按语言把「对设计度量有意义的语法」列全，分七组：
   类型与成员声明 / 控制流与分支 / 表达式与调用 / 继承与多态 / 泛型与模板 / 数据载体 / 该语言独有的东西。
2. **AST 构造**：每条语法特性写成「前端必须认得出什么节点」——
   一个分支节点、一个调用节点、一个字段访问节点、一个带体的声明节点、一个类型引用节点……
   度量是从模型算的，模型是从 AST 投影出来的，所以这一列是特性与度量之间的桥。
3. **当前实现**：给出文件与行号；拿不准的地方写明「看过哪里、为什么拿不准」，不猜。
4. **缺口**：特性 / 需要的 AST 构造 / 今天怎么做（行号） / 影响哪些度量与规则 / 严重度 / 修法一句话。

严重度按「对度量与规则的影响」定，不按实现难度定：

| 严重度 | 含义 |
|---|---|
| 高 | 度量算错了，或规则会误报/漏报（结论层面不可信） |
| 中 | 度量偏小或偏大，或某个规则对该语言失效（结论可用但要打折） |
| 低 | 表达力不够（模型里少一层信息），不影响已有度量 |

审计的产出：九个前端的缺口表（§3），跨语言的共性缺口（§4），
按严重度分阶段的补齐顺序（§5），以及本轮已经补齐并验证的部分（§6）。

---

## 1. 模型契约：上限在哪里

九个前端把各自的语言投影到同一份 core 契约上。契约能装什么，前端就最多能做什么；
装不下的东西，再好的前端也表达不了。审计里先看这一层。

| 契约位置 | 能装什么 | 来源 |
|---|---|---|
| 包 | 名字、父子、包间出向/入向依赖 | `arch-analyzer-core/src/main/java/io/github/maijunsec/archanalyzer/core/model/PackageNode.java` |
| 类型 | 名字、种类（class/interface/enum/struct/record/annotation）、是否抽象、**是否导出**、基类与子类 | `model/TypeNode.java` |
| 成员（行为） | 圈复杂度、LOC/NLOC、参数类型、是否构造器/静态、可见性、是否访问器、读到的数据、调用到的方法/类型、引用到的类型、最大嵌套深度、调用链、源码行哈希、返回类型 | `model/BehaviouralNode.java` |
| 字段（结构） | 名字、所属类型、静态、类型、可见性、访问它的访问器 | `model/StructuralNode.java` |
| 关系 | `ACCESS` / `CALL` / `REFER` / `INHERIT` / `GLOBAL_ACCESS` | `model/RelationKind.java` |
| 引用统计 | `TYPE` / `FIELD` / `CALL` / `INHERIT` / `GLOBAL` 四类 | `model/ReferenceKind.java` |

**契约装不下、因而任何前端都表达不了的**（这一类是契约缺口）：

- 泛型实参与类型参数（模板、`List<T>`、`Box<T>` 的 T 是谁）；
- 枚举成员与常量（除“枚举常量当属性”这一条已被各前端约定俗成的做法外，枚举成员本身没有位置）；
- 重载（同一个名字的多份声明，只有一份被建模）；
- 属性（getter/setter 之外的那层状态）；
- 异常与错误处理（抛出的类型、捕获的类型）；
- 闭包/函数值（lambda、函数指针、函数式接口的实现）；
- 成员的角色（ArkTS 的 `build()` 与生命周期方法、Java 的 `main`、Kotlin 的 `init` 块）；
- 装饰器 / 注解作为模型事实（Java 的 `@Override`、ArkTS 的 `@Component`、TS 的 `@Injectable`）；
- 局部变量（只有类型会进模型，变量本身不建模）。

> 结论：**泛型与枚举不是前端缺口，是契约缺口**。前端能解析出它们，但模型里没有位置放，
> 只能退化成「按名字归并」（C++ 侧把 `Box<bool>` 另立为一个类型，就是这个限制下的做法）。
> 要真正表达泛型，要先动 core 的契约。

---

## 2. 度量对 AST 的依赖

每条度量都只读模型里的几个字段，因此**它需要的 AST 事实是固定的**。
审计时按这张表反查：某个度量在某语言上算不准，一定是「它要的那条 AST 事实」没被解析出来。

| 度量 | 从模型读什么 | 因此需要的 AST 事实 |
|---|---|---|
| CYCLO（圈复杂度） | 成员.圈复杂度 | 每个分支构造一个决策点（if/else 的每个分支、每个 case、每个循环、条件运算符、&&/\|\| 的每个操作数、catch） |
| LOC / NLOC | 成员.LOC/NLOC | 成员体的起止行与非空行 |
| MAX_NESTING | 成员.最大嵌套深度 | 每个会开嵌套的控制结构 |
| WMC / NOM | 成员.圈复杂度、方法数 | 方法的个数与每个方法的圈复杂度 |
| ATFD / AFD | 成员读到的外部字段 | 字段访问节点，且要能分辨「读的是自己类型的字段」还是「读的是别人的字段」 |
| FDP / LAA | 成员读到的字段、访问到的类型 | 字段访问节点与类型引用节点 |
| CBO / FANOUT | 成员调用的方法与类型 | 调用节点（被调者是谁、属于谁） |
| RFC / CALLERS | 成员调用的方法、方法被谁调用 | 调用节点，双向都要 |
| DIT / ANCESTORS / NDD / HIT | 类型的基类与子类 | 继承边（解析时就要知道哪个类 extends/implements 哪个） |
| NOC / NOC_TREE | 包的类型与继承树 | 类型归属与继承边 |
| NPARAM | 成员.参数类型 | 参数声明节点及其类型 |
| UNUSED_MEMBERS | 被调用的方法集合 | 调用节点 |
| GLOBAL_ACCESSES | 全局访问边 | 包级/文件级变量的读写节点 |
| CLUMP_PARAMS | 参数类型的集合 | 参数类型（哪怕类型相同也要能按类型归并） |
| LCOM / CM / NCM | 成员之间与外部的连接 | 调用边与字段访问边 |
| MESSAGE_CHAINS | 成员.调用链 | 嵌套调用的结构（a().b().c()） |
| INHERITED_FIELDS / INHERITED_USED / INHERITED_OPS_USED | 基类的成员与用到它们的成员 | 继承边 + 成员级的字段访问与调用 |
| DELEGATIONS | 成员调用的方法 | 调用节点 |

**这张表的用法**：审计某种语言时，逐行问「这条度量在这门语言上准不准，
不准的话是哪条 AST 事实没拿到」；答案就是缺口表里的一行。

---

## 3. 各语言缺口表

下面八张表是审计的产出。每张表的最后一行是「低严重度缺口」的汇总，
低严重度不影响已有度量的数值，只影响表达力，因此不逐条列出行号。

### 3.1 Java（`arch-analyzer-java`，26 条）

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| 嵌套类 / 内部类 | 成员类型声明要进入**解引用**这一遍 | 类型与成员都注册了（`JavaParserFrontend.java:379-380, :544-545`），但解引用只遍历 `unit.getTypes()`（`:709-711`），且只遍历 `getMethods()`（`:761`） | 内部类零 CALL/ACCESS/REFER/INHERIT 边；ATFD、FDP、LAA、TCC、LCC、CBO、RFC、包图全失真 | 高 | 在 `:761` 那一遍里递归 `nestedTypes(declaration)`，与 `registerMembersOf` 的做法一致；✅ 已修（`JavaModernSyntaxTest`，4 例） |
| 构造器体 | 构造器体要像方法体一样被解引用 | 构造器注册为成员（`:522-541`）却从不被解引用 | CALL 图、CBO/FANOUT、RFC、`DELEGATIONS`→MIDDLE_MAN、NNEW/NOO、包依赖 | 高 | 把 `declaration.getConstructors()` 加进 `:739` 的循环；✅ 已修（`JavaModernSyntaxTest`，4 例） |
| switch **表达式** | `SwitchExpr` 节点（与 `SwitchStmt` **是不同类**） | `CyclomaticComplexityVisitor` 只重写了 `visit(SwitchStmt)`（`:46`） | 每一条 arm 零决策点 → CYCLO/WMC 系统性偏低 → COMPLEX_METHOD、BLOB_CLASS、GOD_CLASS | 高 | 补一个 `visit(SwitchExpr)`，与 `:46-55` 镜像；✅ 已修（`JavaModernSyntaxTest`，4 例） |
| 对象创建 `new X()` | 对象创建节点 → 构造器调用 + 对被创建类型的依赖 | `resolveBody` 只扫 `FieldAccessExpr`/`NameExpr`/`MethodCallExpr`（`:753/:780/:807`） | `new Order()` 既不是调用也不是类型引用 → CBO、FANOUT、RFC、CALLERS、CLIENT_CLASSES、包环全部漏 | 高 | 解析 `ObjectCreationExpr` → `ResolvedConstructorDeclaration`，记成 CALL；✅ 已修（`JavaModernSyntaxTest`，4 例） |
| 局部变量声明 | 变量声明表达式 → 其类型是一次类型引用 | 没有扫 `VariableDeclarationExpr` | `Order o = new Order();` 不产生 REFER 边，局部类型耦合丢失 | 高 | 扫 `VariableDeclarationExpr`，用 `recordTypeReference`（`:1014`）记下声明的类型；✅ 已修（`JavaModernSyntaxTest`，4 例） |
| 方法引用 `Type::method` | 方法引用节点（没有调用表达式，但有调用点） | 现在读了（`JavaParserFrontend.java:1168-1171`、`:1220-1266`）：引用被解析，记成对它所指成员的调用，而声明该成员的类型是持有它的那个成员的依赖。**构造器引用**（`Type::new`）符号求解器根本解析不了，于是解析被构造的类型，再在它里面找构造器（`:1269-1309`）；构造器的参数个数取自该引用所代表的那个函数（`:1311-1333`） | CALLERS 少算、`UNUSED_MEMBERS` 多算 → SPECULATIVE_GENERALITY 误报 | 高 | ✅ 已修（`JavaConstructsTest`，8 例）：方法引用是对被引用成员的调用、也是对声明它的类型的依赖；构造器引用是对该类型构造器的调用、也是对该类型的依赖 |
| lambda | 带参数表与体的 lambda 节点 | 体被遍历（所以调用记在宿主方法上，`:807`），但 **lambda 的参数不是方法的参数**，lambda 也不是成员 | NPARAM→LONG_PARAMETER_LIST、CLUMP_PARAMS、CYCLO（lambda 体膨胀宿主）、UNUSED_MEMBERS | 中 | 把 lambda 参数另记，或把 lambda 建模成独立成员 |
| record 的紧凑构造器 | `CompactConstructorDeclaration`（独立节点类型） | 现在读了（`JavaParserFrontend.java:731-763`）：紧凑构造器注册成该 record 的构造器，参数就是 record 的组件，其方法体像方法体一样被解引用 | NOC、NNEW、NOM、构造器级 LOC/复杂度 | 中 | ✅ 已修（`JavaConstructsTest`，8 例）：带校验的 record 现在有构造器成员 |
| record 的合成访问器 | 组件 → 字段 + 访问器 | 组件变成字段（`:451`）**又**变成访问器（`:462`） | 每个 4 组件以上的 record 都命中 DATA_CLASS（`class-flaws.yml`：noa≥3, nom_acc≥4），而该规则自己的建议正是「用 Record 替代」 | 中 | 要么让 `TypeKind.RECORD` 豁免 DATA_CLASS，要么撤掉那条建议 |
| 枚举常量带类体 | 枚举常量 + 它的类体 | 只注册常量本身为静态 PUBLIC 字段（`:428-438`）；`getClassBody()` 从不读 | NOM、WMC、LOC、行为专属枚举的耦合 | 中 | 把常量的类体注册成嵌套类型（或至少注册它的方法） |
| 匿名类 / 局部类 | 对象创建节点上的匿名类体；块内的局部类型声明 | 从不访问；**而且符号求解器给不出匿名类的名字** —— 它把包住它的那个类型报成声明该字段的类型，于是前端到那个类型的属性里找这个名字，找不到就报成**假缺口** | 整类行为不可见：LOC/NLOC、WMC、耦合、NOO/NNEW；再加上匿名类的每个字段访问都是一处假缺口 | 高 | **假缺口已修**：前端去看包住访问的匿名类体（从里到外），名字在那儿就不是缺口 —— 引用照记算已解析，但**不画边**（模型里没有匿名类的归属，错的边比没有边更糟）。**匿名类本身仍然不进模型**：类型数、它的方法与复杂度仍然看不到。回归测试 `JavaAnonymousClassTest` 2 例；回退后样例报出 2 处缺口。真实工程实测（JDK 25 的 `java.util`，369 个文件 / 10.1 万行）：未解析引用 729 → 493，完整度 99.03% → **99.34%** |
| static / 实例初始化块 | 初始化器声明节点（既不是字段也不是方法也不是构造器） | 现在读了（`JavaParserFrontend.java:688-729`）：初始化块注册成自成一体的成员，名字是 `static_initializer` 与 `instance_initializer`（同一类型有两块同类时编号），其方法体像方法体一样被解引用（`:998-1007`） | 初始化块（常是很大的静态表）的代码不可见 → LOC、WMC、BLOB_CLASS | 中 | ✅ 已修（`JavaConstructsTest`，8 例）：在 JDK 25 的 `java.util` 语料上，模型现在多出 **51 个初始化块** |
| 模式 switch 的 `when` 守卫 | switch 条目上的守卫表达式 | **这一行过期了**：守卫从复杂度访问器写出来那天起就被计数（`CyclomaticComplexityVisitor.java:90-103` —— 带守卫的条目自成一个决策，模式 arm 还加上它的标签） | CYCLO、WMC、COMPLEX_METHOD | 中 | ✅ 已修（`JavaConstructsTest`，8 例）：带守卫的模式 switch 的 arm 算两个决策。语言只允许模式标签带守卫，JavaParser 在任何语言级别上都守这条规则 —— 常量标签后的守卫是解析错误，连文件一起丢 |
| `try` 被当成决策点 | — | `CCV:42` 给 try 加 1，`CCV:41` 给每个 catch 加 1 → 一个 try 配两个 catch 是 3。而仓库自己的《度量口径》只列 catch 不列 try | CYCLO/WMC 相对成文口径偏高 → COMPLEX_METHOD、GOD_CLASS、BLOB_CLASS 的阈值整体偏移 | 中 | ✅ 已修：去掉 `visit(TryStmt)` 的自增 —— 其余前端（Python、Kotlin、TS、ArkTS）与成文口径都只数 catch，不数 try |
| 注解 | 声明上的注解节点、成员值、元注解 | **整个 Java 模块没有任何 `AnnotationExpr` 处理**；只建模了注解**类型**（`kindOf` `:404-405`） | `@Override` 不能用来判重写（NOO/NNEW/TRADITION_BREAKER 退化为名字+元数匹配，`:490-491`）；DTO/实体等标注不可见 | 中 | 读声明与成员上的注解名，暴露成少量事实（如 `isOverride`、`isEntity`） |
| sealed 类型 / permits | 许可子类型列表 | `getPermittedTypes()` 从不调用（`:702-708` 只读 extended/implemented）；INHERIT 边仍从子类侧存在 | 无法校验穷尽匹配；sealed 层次被当成普通层次 | 中 | 读许可列表，把 sealed 性记成类型事实 |
| 泛型类型参数 | 类型/方法上的类型参数表 | `getTypeParameters()` 从不调用；类型变量作参数类型被跳过（`resolved.isTypeVariable()`，`:1029-1034`） | `class Box<T>` 看起来不依赖任何东西 | 中 | 记录类型参数及其边界 |
| try-with-resources | try 节点内的资源声明 | 在 try 块里**声明**的资源的**类型**早就是一次引用了（`VariableDeclarationExpr` 的扫描够得到资源）；缺的是**关闭** —— 源码从不写出来的那次调用：现在读了（`JavaParserFrontend.java:1193-1198`、`:1388-1432`），记成对资源类型 `close()` 的调用 | CYCLO、CBO/REFER | 中 | ✅ 已修（`JavaConstructsTest`，8 例）：try 块的资源由这个块关闭，那次关闭是一次调用 |
| `instanceof` 模式绑定 | 带可选模式的实例of 表达式 | 现在读了（`JavaParserFrontend.java:1174-1180`、`:1364-1386`）：模式把值收窄到的那个类型被记成引用。**switch arm 的模式**同样收窄值，也一并读了（`:1182-1191`） | REFER/CBO | 中 | ✅ 已修（`JavaConstructsTest`，8 例）：被收窄的类型是持有该模式的成员的依赖 |
| 同名的重载 | 成员身份 = `name(paramCount)` | **这一行说窄了**：身份是「名字 + 参数个数」，所以**同一个名字、同一个元数**的每一个重载都撞名 —— 不只是差在 varargs 或泛型上的那些。FQN 现在是 `name(parameterTypes)`（`JavaParserFrontend.java:1683-1690`），类型取自符号求解器；可变参数用 `...` 标记（`:1681`）；指到某个重载的调用落在那个重载上（`:1707-1758`） | CALL 边丢失或落在错的重载上 → CALLERS、UNUSED_MEMBERS、耦合，以及没被到达的那个成员的度量 | **高** | ✅ 已修（`JavaOverloadIdentityTest`，5 例）：在 JDK 25 的 `java.util` 语料上，本轮之前模型里有 **538 个成员的名字撞了**（286 个名字），本轮之后**一个也没有** |
| 低严重度（19 条） | 通配符与类型实参、varargs 标志、文本块的物理行计数、基本类型与包装类型、接口常量、注解默认值、装箱、`is/has` 访问器不要求字段存在 | | | 低 | 逐条见 §3.1 附录 |

### 3.2 Python（`arch-analyzer-python`，37 条）

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| 推导式 / 生成器表达式 | `ast.ListComp/SetComp/DictComp/GeneratorExp` + `ast.comprehension.ifs` | 抽取器遍历 `node.generators`，从每个 `ast.comprehension` 读条件（`ast_dump.py:1446-1463`）→ 推导式是函数体的一部分，文件不会丢 | 全部度量（该文件消失）：WMC、CYCLO、LOC、CBO、ATFD，以及文件里每一个类型与成员 | 高 | ✅ 已修：遍历 `node.generators`，从每个 `ast.comprehension` 读 `ifs`；回归测试 `PythonModernSyntaxTest`（3 例） |
| `match` / `case` | `ast.Match` + `ast.match_case`（**没有 `lineno`**） | `ast.Match` 是 walk 的一个分支（`ast_dump.py:1403-1418`），case 的行号取自 `line_of_case`（`ast_dump.py:2041`），guard 也被遍历 → 整个文件不会丢 | 同上；而且原本就写好的「每个 case 一个决策点」成了死代码 | 高 | ✅ 已修：case 的行号取 `case.pattern.lineno`，退回 `case.body[0].lineno`（`line_of_case`）；回归测试 `PythonModernSyntaxTest`（3 例） |
| import 不是事实 | `ast.Import`、`ast.ImportFrom`、`ast.alias` | 完全没有采集；包依赖只由 `member.calledTypes()` 推导（`PythonFrontend.java:1332-1353`），未使用的 import 走文本启发式（`:527-632`） | CYCLIC_DEPENDENCIES、SAP_BREAKER、UNSTABLE_DEPENDENCIES 失效；CBO、AFD、GOD_CLASS 偏小 | 高 | 给 `PythonFacts.SourceFile` 加 `imports`，采集后转成包边与 REFER；✅ 已修（`PythonImportDependenciesTest`，5 例） |
| 嵌套函数 / 闭包 / lambda | 函数体里的 `ast.FunctionDef` / `ast.ClassDef` / `ast.Lambda` | 体声明的定义现在就是模型里的成员：这个成员的名字带着持有它的成员的名字，所以体 "total" 里声明的定义 "add_line" 是类里的成员 "total.add_line"（`ast_dump.py:1377-1386`，定义的转储，以及它闭包住的作用域 `:1275` 与 `:1217`）。定义的体是它自己的体：它的调用、读取和判定点都是它自己的，它闭包住持有它的那个体绑定的那些名字（`ast_dump.py:2969-2983`）。**体声明的类现在也是模型里的类型**：那个类型的名字带着持有它的成员的名字，所以体 "total" 里声明的类 "Line" 是类型 "Order.total.Line"（`ast_dump.py:964-966` 与 `:1381`），而它的名字在声明它的那个体里就代表那个类型（`PythonResolver.java:496-533`）。**lambda 不一样**：它的体被遍历，但它自己的判定点与块**不计入**持有它的成员的复杂度与嵌套层数（`ast_dump.py:1786-1800`），它的调用与访问照样被记录 | WMC, NOM, CYCLO, WMC_SUB, DEEP_NESTING, MESSAGE_CHAINS, CBO, DATA_CLASS, SPECULATIVE_GENERALITY | 高 | **嵌套定义已修**（`PythonNestedMemberTest`，6 例），**体声明的类也已修**（`PythonLocalClassTest`，9 例）：这个定义是模型的成员，它的体是它自己的体，它闭包住持有它的那个体的那些名字，它的行属于它而不属于持有它的那个成员，而体声明的类是模型里的类型，那个类型的名字带着持有它的成员的名字。**lambda 仍然不是它自己的成员** |
| 体声明的类的基类 | 体声明的 `ast.ClassDef` 的 `bases` | 基类是声明那个类的体的一个名字：那个体可以自己声明那个类，所以同一个体声明的类就是它派生的那个类；那个名字也可能是那个体的局部变量 —— 模型不为体的一个局部变量持有类型，所以那个基类不在模型里并不是模型的缺口。成员的路径现在是抽取器的一条事实，于是嵌套函数的体声明的类在声明它的那个体里找得到 | INHERIT, NDD, NIF, HIT, AVG_NDD, AVG_HIT, DISTORTED_HIERARCHY, REFUSED_BEQUEST | 高 | **已修**：基类在声明那个类的体里找（`PythonFrontend.java:1096-1112`），体声明的那些类由持有它们的成员收着（`PythonResolver.java:546-556`），体绑定的那些名字也由它们收着（`PythonResolver.java:571-581`）；成员的路径是抽取器的一条事实（`ast_dump.py:1344-1350`、`:1164-1165`）；回归测试是 `PythonLocalClassTest`（12 例） |
| 下标访问 `obj[k]` | `ast.Subscript`（`value`、`slice`） | `walk` 里没有 `ast.Subscript` 分支（落到 `:508`）→ 无访问、无调用 | ATFD、FDP、LAA、FEATURE_ENVY、INTENSIVE_COUPLING、GOD_CLASS(afd)、SHARED_ATTRIBUTES —— **方向性错误**（报告得比实际少） | 高 | 处理 `ast.Subscript`：把容器属性记成访问，并遍历 `value`/`slice`；✅ 已修（`PythonSubscriptAccessTest`，3 例） |
| 动态属性 `setattr(o, "x", v)` | `ast.Call(func=ast.Name("setattr"/"getattr"/"delattr"))` + 字面量属性名 | `walk` 里没有这样的分支 → 属性不进模型、访问不建边 | NOA、ATFD、FDP、LAA、FEATURE_ENVY、INTENSIVE_COUPLING —— **方向性错误**（报告得比实际少） | 高 | 识别这三个内置函数：名字是字面量时，写在接收者上的记成该类的实例属性，读写记成数据访问；✅ 已修（`PythonDynamicAttributeTest`，4 例）。字典式属性 `obj.__dict__["x"]` 同样进模型：✅ 已修（`PythonDictStyleAttributeTest`，4 例） |
| 模块级状态的其它写法 | `ast.AugAssign`、元组目标、`ast.For.target`、`ast.withitem.optional_vars`、`ast.ExceptHandler.name`、`ast.NamedExpr.target` | 模块作用域里绑定的每个名字都是全局：赋值（`ast_dump.py:585-600`）、循环的名字、`with` 的名字、`except` 子句的名字、海象表达式的名字（`module_bindings`，`ast_dump.py:2796-2841`）；推导式的名字属于推导式，不属于模块 | GLOBAL_DATA_ACCESS、CROSS_PACKAGE_GLOBAL_ACCESSES、GAGD、GLOBAL_ACCESSES | 高 | ✅ 已修：模块作用域里每一个 `ast.Name(Store)` 都被收集（`collect_module_bindings`，`ast_dump.py:644-666`）；回归测试 `PythonModuleStateTest`（6 例） |
| 体绑定的那些名字 | `ast.For.target`、`ast.comprehension.target`、`ast.Lambda` 的参数 | 抽取器走循环的体、走推导式的体、也走 lambda 的体，却既不走循环的目标，也不走生成器的目标，更不记下 lambda 的参数：体绑定的那些名字不在持有这个体的成员的作用域里。前端去工程里的类里找一个不是局部变量的名字（`PythonResolver.java:4698-4720`），而工程里同名的类是另一个类 —— 于是调用一个类没有的成员被报成模型的缺口，而类确实有的成员却被连到够不到它的体上 | 模型的完备度、CALL 与 ACCESS 边、CBO、FANOUT | 高 | ✅ 已修：抽取器走循环的目标（`ast_dump.py:1515`）、走生成器的目标（`:1639`）、并记下 lambda 的参数（`:1670`，辅助方法 `parameters_of_lambda` 在 `:1452-1469`），它们绑定的名字就是持有它们的成员的局部变量；回归测试是 `PythonLoopScopeTest`（5 例） |
| 定义绑定的那个名字 | 体里的 `ast.ClassDef`、`ast.FunctionDef` | 抽取器读一个成员的体，却走过体里声明的那个定义（`ast_dump.py:1475-1491`）：定义绑定的那个名字不在这个体的作用域里。前端去工程里的类里找一个不是局部变量的名字（`PythonResolver.java:4698-4720`），而工程里同名的类是另一个类 —— 于是体持有的成员被报成模型的缺口，而工程里那个类持有的成员却被连到够不到它的体上 | 模型的完备度、CALL 与 REFER 边 | 高 | ✅ 已修：抽取器把体里声明的定义所绑定的名字记成这个体的局部变量（`ast_dump.py:1485-1490`），前端不再去工程里的类里找它；回归测试是 `PythonNestedDefinitionTest`（4 例） |
| dataclass / NamedTuple / TypedDict | `ast.ClassDef.decorator_list`、`bases`、`ast.AnnAssign` | 标准库的 named tuple **已经建模**（`named_tuple_fields`，`ast_dump.py:405-435`）：字段成为实例属性，类派生自 `tuple`（`ast_dump.py:1038-1071`）。`dataclass` **现在也建模了**：抽取器读标准库的装饰器（`is_data_class`，`ast_dump.py:796-837`），类体里带注解的名字成为该类实例的属性（`ast_dump.py:969-987`），装饰器生成的构造器是类的成员（`generated_constructor`，`ast_dump.py:850-889`）。`TypedDict` **现在也建模了**：抽取器读它写下的那个名字（`is_typed_dict_base`，`ast_dump.py:927-941`），类体里带注解的名字成为该类实例的属性（`ast_dump.py:964`、`:1011`），类派生自 `dict`（`ast_dump.py:1086-1091`）—— 运行期它就是语言里的那个字典 | 每个数据类的 NOA、NSTATIC_FIELDS、NOM、WMC 都不对，DATA_CLUMPS 也没有构造器可读 | 高 | ✅ 已修：named tuple、数据类与 typed dictionary 都建模了 —— 数据类与 typed dictionary 的字段是它实例的属性，数据类装饰器生成的构造器是类的成员，typed dictionary 的基类是语言里的那个字典（**已修**，`PythonDataClassTest` 4 例，`PythonTypedDictTest` 4 例） |
| `super()` 调用 | `ast.Call(func=ast.Attribute(value=ast.Call(func=Name('super'))))` | 抽取器把经过 `super` 调用的访问标出来，前端在类型的祖先里找这个名字 | INHERITED_OPS_USED、REFUSED_BEAST、TRADITION_BREAKER、NOC、INHERITED_USED | - | **已修**：经过 `super()` 读祖先的字段被记成这个成员对自己数据的读（D87）；回归测试是 `ReachMetricAuditTest`（4 例） |
| Enum / Protocol / ABC 等框架基类 | `ast.ClassDef.bases` 里的框架基类 | `isBuiltinBase`（`PythonResolver.java:2086-2112`）认得数据模型的类型、内建容器与语言的异常体系，但不认 `Enum`、`ABC`、`Protocol`、`Generic` → 这样的基类仍去工程里找（`PythonFrontend.java:925-940`）；带模块前缀的基类（`abc.ABC`）由 import 决定（`PythonResolver.java:2296-2320`）。枚举走另一条路：抽取器标出类（`is_enum_class`，`ast_dump.py:892-910`），前端标出类型（`PythonFrontend.java:920-925`），枚举的成员因此在模型里 | INHERIT 完备度、DIT、ANCESTORS、UNDERUTILIZED_INTERFACE、DISTORTED_HIERARCHY | 中 | **枚举已修**（事实里认得）；其余还要：把 `ABC`、`Protocol`、`Generic`、`TypedDict` 加进内建基类集合 |
| 元类 `metaclass=ABCMeta` | `ast.ClassDef.keywords` | 元类被读出来（`metaclass_name`，`ast_dump.py:1008-1017`），前端把它接成类的基类（`linkMetaclass`，`PythonFrontend.java:1030-1050`），元类给类的成员因此在模型里；`isAbstract`（`PythonFrontend.java:351-361`）仍只看装饰器名里有没有 "abstract" | IS_ABSTRACT、UNDERUTILIZED_INTERFACE、SYS_ABSTRACTNESS | 中 | ✅ 已修：`ClassDef.keywords` 被读出来，元类接成类的基类；类的装饰器仍决定它是否抽象 |
| `with` / `async with` | `ast.With`、`ast.AsyncWith` | `with` 是 walk 的一个分支（`ast_dump.py:1355-1370`）：它自己开一个块，体是嵌套的一层 | MAX_NESTING、DEEP_NESTING、BLOB_CLASS、GOD_CLASS | 中 | ✅ 已修：`with` 开一个块（Python 里它确实是嵌套层）；回归测试 `PythonControlFlowTest`（4 例） |
| lambda | `ast.Lambda` | 不是成员；但体不再**内联进外层方法**：它自己的判定点与块不计入持有它的成员的复杂度与嵌套层数（`ast_dump.py:1465-1481`），调用与访问照记 | CYCLO、WMC、NOM、MESSAGE_CHAINS、COMPLEX_METHOD | 中 | ✅ 已修：lambda 的体从外层成员的复杂度与嵌套层数里剔除（`PythonControlFlowTest`，4 例）；lambda 本身仍然不是成员 |
| `async` / `await` | `ast.AsyncFunctionDef`、`ast.Await` | `async` 标志在事实里（`ast_dump.py:1114`）而且 **Java 侧会读**（`complexityOf`，`PythonFrontend.java:526-543`）：await 是协程的判定点，只有事实说是协程的成员才计入。**`await` 是判定点**（`ast_dump.py:1420-1425`） | CYCLO、COMPLEX_METHOD、WMC | 中 | ✅ 已修：`async` 标志被用上，`await` 是判定点；回归测试 `PythonControlFlowTest`（4 例） |
| 全局读是文本扫描出来的 | `ast.Name(Load)` 解析到模块全局 | 全局读改由语法树读出：成员的作用域用 CPython 的 `ast` 模块收集，`global` 声明说明这个名字**就是**那个全局变量，自己类型的属性永远不是全局变量——文本扫描没有了 | GLOBAL_DATA_ACCESS、CROSS_PACKAGE_GLOBAL_ACCESSES、GAGD | - | **已修**（D86）；回归测试是 `PythonGlobalScopeTest`（4 例） |
| 类型注解 | `ast.Constant` 注解、`ast.Subscript` 注解、`ast.ClassDef.type_params` | 现在读了：写成字符串的注解被解引号（`unquote`，`PythonResolver.java:4419-4443`），注解提到的每个名字都被收齐（`annotationTypeNames`，`:4466-4485`），其中指着工程类型的那几个记成持有它的那个成员的引用（`resolveAdditionalTypes`，`:5021-5108`；`PythonFrontend.java:1729-1781`），类型变量就是它所绑定的那个类型（`typeVariableTarget`，`:4313-4356`），而 `Self` 就是持有它的那个类（`selfType`，`:4445-4464`）。引号只在读注解的地方剥（`resolveProjectType`，`:4901-5019`），在查表达式里的名字时不剥：调用 `'a'.format()` 的接收者是一个字符串，不是工程里的类 `a` | CBO、DATA_CLUMPS、REFER 完备度、COUPLED_TYPES | 中 | ✅ 已修（`PythonAnnotationTest` 7 例）：写成字符串的注解指着他所持的那个类型，联合类型指着他提到的每一个类型，下标指着他里面那些类型，类型变量指着它所绑定的那个类型，`Self` 指着持有它的那个类，而作为接收者的字面量不是类型 |
| 调用元数 | `ast.Call.args`/`keywords` | `PythonFacts.Call` 没有元数（`PythonFacts.java:173-178`）；`findMethod` 拒绝歧义名 → 同名方法的调用被丢掉 | CBO、CALLERS、UNUSED_MEMBERS、SPECULATIVE_GENERALITY、SHARED_ATTRIBUTES | 中 | ✅ 已修：`Call` 事实里记下实参个数（`ast_dump.py` 的 `argument_count`），成员按名字**和**元数一起找；覆盖（子类重写父类方法）时调用落到重写的方法上，元数仍歧义时仍然不链接。回归测试 `PythonOverloadArityTest`（2 例） |
| 同名同元数的模块级函数 | — | 模块级函数的限定名带着模块路径（`methodFqn`，`PythonFrontend.java:343-349`），两个模块可以各有同名同元数的函数 | NOM、WMC、CYCLO、调用边、FREE_FUNCTION 计数 | 中 | ✅ 已修：自由函数的 FQN 带着模块路径；回归测试 `PythonModuleMemberTest`（样例里两个模块同名） |
| 未注解的参数 | `ast.arg.annotation == null` | 参数的**名字**曾被当成类型 | DATA_CLUMPS（比较的是名字不是类型）、函数体里对该参数的读看不见 | 中 | ✅ 已修：参数类型表保持签名的元数，类型写不出来的那一项是**空**（名字不是类型）；core 的成组判定只认写着类型的参数。**类型由调用点给出**：调用点一致时，未注解的参数按调用方交出去的对象定型。回归测试 `PythonParameterTypeTest`（3 例）、`UnknownParameterTypeTest`（3 例）、`PythonGivenParameterTypeTest`（4 例） |
| 嵌套类 | 类体里的 `ast.ClassDef` | 嵌套类作为自己的类型 dump，名字带限定（`ast_dump.py:961-980`） | 全部类型级度量（NOM、NOA、WMC、TCC、CBO、DIT） | 中 | ✅ 已修：嵌套类作为自己的类型 dump，名字带限定；回归测试 `PythonNestedClassTest` |
| 类级 `AugAssign`；只读属性 | 类体里的 `ast.AugAssign`；`self` 上的 `ast.Attribute(Load)` | 增强赋值被读出来了：类体里的增强赋值是类属性（`ast_dump.py:879-890`），模块给自己的类加属性（`Reader.read_count += 1`）也把属性给到那个类（`ast_dump.py:632-642`）。只读属性现在也被读出来了：类读却从不写的那个属性是运行期造出来的 —— 框架的机制、造出这个类的帮手、模型没有持有的基类 —— 而类照样持有它，模型也得持有它（`readsOwnAttribute`，`PythonFrontend.java:2008-2029`，`:2054-2076`） | NOA、DATA_CLASS、INHERITED_FIELDS、REFUSED_BEST、完备度 | 中 | ✅ 已修（`PythonReadOnlyAttributeTest`，2 例）：类读却从不写的那个属性是类的属性，而别的对象的那个属性仍然是模型的缺口 |
| 互相调用的两个变量 | 两个变量各自的值是一次调用，而这次调用的接收者又是另一个变量 | 解析器找变量的类型时会顺着调用走（`ownerOfVariable → ownerFromReturnType → findCallee → resolveOwnerOf → resolvePath → ownerOfVariable`），而**调用这一段没有守卫** ——「访问中」的名字集合只在变量这一段生效 | **分析直接失败**（StackOverflowError）：真实工程（Python 3.15 标准库）里就有这样一对变量，样例工程太小，照不出来 | 高 | ✅ 已修：守卫贯穿整条链（名字重复就走不动），互相调用的那一对变量的类型**不知道**（跳过、不猜）。回归测试 `PythonRecursiveTypeTest`（4 例），回退后 4 例全部报错 |
| 只有点号的路径（`...`） | `ast.Constant` 的 Ellipsis | `resolvePath` 直接取切分之后的第一个段，而 `...` 切分之后是空的 | **分析直接失败**（IndexOutOfBoundsException） | 高 | ✅ 已修：切不开的路径当作什么也没说 |
| `list[X]` 被读成元素类型 | 下标注解（`list[Item]`） | `cleanAnnotation` 取下标的**第一个**实参 → `list[Item]` 变成 `Item`：字段被定型成工程类型，`items.append(item)` 变成对工程的调用，`-> list[Item]` 变成「返回 Item」 | 完备度（FIELD/CALL/TYPE 缺口）、耦合度量把列表的属性当成元素的属性 | 高 | ✅ 已修：内建容器（`list`/`dict`/`set`/`frozenset`/`tuple`/`bytearray`）读成容器本身；**元素类型不丢** —— 下标访问（`products[0].sku`）仍按元素类型算数据访问，与 Java 前端读 `List<Order>` 的口径一致。回归测试 `PythonBuiltinTypeTest`（3 例） |
| 内建异常体系被当成工程类型 | `ast.ClassDef.bases` 里的 `Exception` 族 | `isBuiltinBase` 只认 `object` 与几个容器 → `class MyError(ValueError)` 去找工程里的 `ValueError`，找不到就报成**未解析的 INHERIT 引用** | INHERIT 完备度、DIT、ANCESTORS、DISTORTED_HIERARCHY | 高 | ✅ 已修：Python 3.15 的完整异常体系进内建基类集合（3.15 的异常没有 Python 源码）；**模块自己声明或 import 了同名 → 仍算工程类型**。回归测试 `PythonBuiltinTypeTest` |
| 模块级类型别名打断继承链 | `ast.Assign`（`Alias = Base`） | 模块级赋值的事实里没有「赋了什么」→ 别名无从解析 → 基类报成缺口，基类的方法也一起丢 | INHERIT 完备度、继承族度量、耦合度量偏小 | 高 | ✅ 已修：模块级赋值的事实里记下右侧文本，前端顺着别名找类型；别名成环时停手（两个名字互指说明不了类型）。回归测试 `PythonTypeAliasTest`（2 例） |
| 类的方法被当成缺失属性 | `ast.Attribute` 的读，名字其实是方法名 | `self.callback` 读的是绑定方法，源码和读属性一模一样 → 前端在属性里找不到 → 报成 FIELD 缺口 | 完备度（FIELD 缺口）、ATFD/FDP/LAA | 高 | ✅ 已修：类里（含基类）以该名字持有成员 → 不是缺失属性；引用照记，方法不是数据，不算数据访问。回归测试 `PythonMemberReferenceTest` |
| 调用落在「持有可调用对象的属性」上 | `self.on_done()` —— 属性里放着可调用对象 | 前端只在方法里找名字 → 找不到就报成 CALL 缺口，而类里明明有这个属性 | 完备度（CALL 缺口）、ATFD/FDP/LAA、UNUSED_MEMBERS（属性会被当成没人用） | 高 | ✅ 已修：属性也参与查找；引用照记，并**记成一次数据访问**（属性确实被读了，否则它会被当成没人用）。回归测试 `PythonCallbackNameTest`（1 例） |
| 类把成员留给派生类 | 混入类里的 `self.acquire()`；基类里读的 `self._selector` | 前端只在「写下来的那个类」里找名字 → 找不到就报缺口，而工程里在派生类里是有这个成员的 | 完备度（CALL/FIELD 缺口） | 高 | ✅ 已修：也看派生类；引用照记，**但不画边**（说不清是哪个派生类持有它，错的边比没有边更糟）。回归测试 `PythonMixinNameTest`（1 例） |
| 异常的语言属性 | `self.args`（来自 `BaseException`） | 前端在属性里找不到 → 报成 FIELD 缺口，而这个名字是语言写的 | 完备度（FIELD 缺口） | 中 | ✅ 已修：前端知道哪些类是异常的派生类（异常体系已经进了内建基类集合），异常的属性（`args`/`with_traceback`/`add_note`）算语言自己的。回归测试 `PythonExceptionAttributeTest`（1 例） |
| 低严重度（9 条） | `assert`/`raise` 不算分支、property 是方法不是属性、调用形态的装饰器名用 unparse 结果、dunder 方法、`__slots__`/`__all__`、可变默认参数、名字改写（`_Class__x`）、`global`/`nonlocal` | | | 低 | 逐条见 §3.2 附录 |

> **已确认处理正确、不算缺口的项**：`elif` 是决策但不是嵌套层（`ast_dump.py:311`）；`try` 开块且每个 `except` 是决策（`:358-376`）；短路按运算符计（`:399-409`）；条件表达式是决策（`:392-397`）；`for`/`while` 的 `else` 不算决策；`@staticmethod` 去掉接收者；`@classmethod` 保留 `cls`；`__init__` 是构造器。

### 3.3 C++（`arch-analyzer-cxx`，21 条）

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| C 还是 C++ 由扩展名决定 | 解析实际使用的语言（`-x c++` vs `-x c`） | `C_EXTENSIONS={".c",".h"}`（`ClangFrontend.java:167`），`isCpp()`（`:3197-3202`）按被解析文件判断，而 `-x` 标志其实来自**拥有它的 TU**（`:1538`）→ C++ 项目的 `.h` 被按 C++ 解析却标成 C | NPA、可见性度量、DATA_CLASS 的「多 public 属性」分支、SHOTGUN_SURGERY 的 noa、UNDERUTILIZED_INTERFACE | 高 | ✅ 已修：语言取自解析时实际用的 `-x` 标志，而不是扩展名 |
| 枚举常量不是状态 | `CXCursor_EnumConstantDecl` → 枚举的一个属性 | `ENUM_CONSTANT_DECL` 在 `CursorKind.java:51` 声明了却从不使用；只有 `FIELD_DECL` 与文件作用域变量成为属性（`:1256-1280`），读常量时因为 kind 不是 `FIELD_DECL` 被丢掉（`:2864-2868`） | NOA、NPA、ATFD、LAA、FDP、DATA_CLASS | 高 | ✅ 已修：把 `ENUM_CONSTANT_DECL` 当作所属枚举的 public 属性，并在访问循环里接受它（Java 前端已是这个做法） |
| 匿名 struct/union 的成员变成包级「全局」 | 父级是匿名聚合体时的字段 → 归到**外层具名类型** | 匿名 union 的名字是空的 → 不注册为类型（`:1086`）→ 字段的父级不是类型 → `owner == null` → 变成包属性（`CxxModelBuilder.java:126-129`）→ `globalsOf`（`:2082-2092`）把它收成全局变量 → `linkGlobalAccesses`（`:2047-2070`）报成全局访问 | GLOBAL_DATA_ACCESS 误报、类的 NOA/NPA、包属性、GAGD 族 | 高 | ✅ 已修：父级是匿名聚合体时，把字段归给最近的具名外层类型 |
| 静态数据成员被丢掉 | 语义父级是记录的 `CXCursor_VarDecl` | 属性循环只收 `FIELD_DECL` 与文件作用域变量（`:1259`）；类的静态数据成员是 `VAR_DECL` → 两者都不是 → 丢弃；`cursorIsStatic` 只对方法与 `FIELD_DECL` 读（`:647-650`） | NOA、NSTATIC_FIELDS（`MethodShapeMetrics.java:217-229`）、UTILITY_CLASS 的 `noa == 0` 分支误报 | 高 | ✅ 已修：接受语义父级是类型的 `VAR_DECL`，作为该类型的静态属性 |
| lambda 不是成员 | 闭包游标（`CXCursor_LambdaExpr`）→ 一个自带复杂度/调用/访问的成员 | 没有 lambda 这类游标（`CursorKind.java`）；访问器只认类型/命名空间/基类（`:408-465`），于是继续递归；成员体是按**源码行区间**定位的（`enclosingMethod` `:2551-2569`），复杂度按行区间内的所有游标计（`:2610-2647`） | CYCLO/WMC、ATFD/FDP/LAA、MESSAGE_CHAINS、NOM、SYS_FREE_FUNCTIONS | 高 | 把 lambda 建模成外层类型的成员，并按**游标子树**而不是行区间算复杂度 |
| 复杂度按行区间算，不是按游标子树 | 方法的游标子树 | 复杂度循环扫所有落在方法行区间内的游标（`:2632-2669`）→ 方法里的局部类或嵌套 lambda 被**数两遍**（内层成员一次、外层成员一次）。Java 前端是走树的（`CyclomaticComplexityVisitor.java:58-86`） | CYCLO、WMC、BLOB_CLASS、COMPLEX_METHOD、DEEP_NESTING | 中高 | 按游标子树算复杂度 |
| `friend` 不可见 | `CXCursor_FriendDecl` → 「这个成员可以碰这个类型的私有状态」 | 没有 friend 这类游标；友元函数不是成员，但它读的私有字段是普通字段访问（`:1305-1313` → `:2864-2888`）→ 算成**别人的**数据（`CxxModelBuilder.java:202-216`，`isOwn` `:252-255`） | ATFD、FDP、LAA → FEATURE_ENVY、INTENSIVE_COUPLING 误报 | 中 | 记录友元关系，把友元的访问算成被友元类型的自有数据 |
| 宏与预处理分支 | 宏定义/展开与包含指令游标 | 没有宏/包含这类游标；访问器忽略它们（`:430-487`）；包含关系只为找头文件的编译参数而读（`LibClang.java:624-642`） | LOC/NLOC、CYCLO、重复代码、准确性核查 —— 工具报的是**一种编译配置**的复杂度 | 中 | 记录宏定义/展开与包含指令，让宏生成的代码与包含边可归因 |
| 间接调用（函数指针） | 被调者是函数指针变量的调用 | 调用记到**变量**头上（`:1275-1282`）；owner 类型未知 → 既不算已解析也不算缺口（`:2713-2752`），名字落进 `calledMethods` | RFC、MESSAGE_CHAINS、完备度核查 | 中 | 标记间接调用，并在 RFC 里排除或按正确的理由标为未解析 |
| virtual / override / final 没建模 | `clang_CXXMethod_isVirtual`（`LibClang.java:164,785-791` 已绑定但**从未调用**） | NOC 按名字+元数算（`RelationShapeMetrics.java:72-125`，`BehaviouralNode.java:448-450`）→ 同元数的**隐藏**方法算成重写，非虚方法也算 | NOO/NNEW/NOI → TRADITION_BREAKER | 中 | 把虚标志传进模型，同元数的非虚方法不计入 NOO/NNEW |
| 嵌套类拿到错的包 | 嵌套在类型里的类型的包 | `packageOf` 只处理 `NAMESPACE` 父级（`:2524-2543`）→ 类里的类退回目录包，而 FQN 又是按外层类拼的（`:1067-1078`、`:2503-2521`） | 包度量（CE、CA、IF）、SAP_BREAKER、UNSTABLE_DEPENDENCIES | 中 | 通过外层类型解析嵌套类型的包 |
| C 的 `typedef struct {…} Foo;` | 名字为空但 typedef 给了名字的记录 | 名字为空的类型被跳过（`:1064`） | 该类型的一切度量 | 中 | 跳过之前先用 `clang_getTypedefNameForAnonDecl` 解析名字 |
| 默认不是 C++20 | concepts、requires、modules、协程 | 默认标志是 `-xc++ -std=c++17` / `-xc -std=c11`（`CompileDatabase.java:281-290`）；concepts 没有对应游标 | 全部（没有编译数据库的 C++20 代码库） | 中 | 默认改成 `-std=c++20` 并补 concept 游标 |
| 低严重度（8 条） | `const`/`volatile` 成员、作用域枚举与枚举基类型、可变参数、聚合初始化、包含边不建模、`noexcept`/`constexpr`/`inline`/`explicit`、`goto`/标签、VLA 与 K&R 定义 | | | 低 | 逐条见 §3.3 附录 |

> **测试资源的覆盖缺口**：`arch-analyzer-cxx/src/test/resources` 里 `switch`/`case`、`try`/`catch`、三元、`&&`/`||`、lambda、enum、union、匿名聚合体、`operator` 重载、转换运算符、`friend`、`typedef`/`using`、`#define`/`#if`、多重继承、位域、函数指针、`noexcept`、`constexpr`、`goto`、VLA **一次都没出现**。上面几条高严重度缺口之所以能长期存在，原因就在这里。

### 3.4 TypeScript / JavaScript（`arch-analyzer-typescript`，19 条）

TypeScript 与 JavaScript 共用同一个提取器（`ts_model.js`），规则阈值不同。

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| `type` 别名 | `TypeAliasDeclaration`、`TypeLiteralNode` | 已处理：`collectStatements` 读 `TypeAliasDeclaration` 并交给 `addAlias`（`ts_model.js:1242-1243`）；`declaresType` 也认得别名的名字就是类型的名字（`:870-874`） | 别名不是类型 → NOC 少算、扇入扇出丢边、UNDERUTILIZED_INTERFACE 与 DATA_CLUMPS 看到的世界比代码小；只通过别名命名的类型整个消失 | 高 | ✅ 已修：别名的两种情形都定了 —— 别名**自己写出形状**（对象类型、联合、集合、映射类型）时，别名就是那个类型的名字，注册成 `STRUCT` 类型节点：对象的属性就是它的属性，别名所列的类型就是它的耦合；别名**按名字指向别处已有的类型**（类、接口、另一个别名、语言的类型、库的类型）时，按 C 的 `typedef` 那样**展开**，不产生第二个类型。别名的名字是类型的名字，所以 `declaresType` 也认它，导入别名不再被报成未使用的导入。回归测试 `TypeScriptTypeAliasTest` 4 例；改坏实现后 4 例中 3 例失败、1 例报错 |
| 重载与抽象/接口签名 | `MethodDeclaration` 的 `body === undefined` vs 有体 | 成员 FQN 是 `Type.name(arity)`（`ts_model.js:1725`）；`addMember` 把签名并入带实现的那份成员，一个重载集的签名仍算一个成员（`:1726-1745`） | 重载集**保留的是签名、丢掉的是实现**：LOC、NLOC、CYCLO/WMC、ATFD/LAA/FDP、CALL/ACCESS 全部丢失 → LONG_METHOD、COMPLEX_METHOD、FEATURE_ENVY、GOD_CLASS 全部偏低 | 高 | ✅ 已修：同名同元数时保留**有体**的那份，签名并入它（自由函数的重载同样处理） |
| CommonJS 的 `require` / `module.exports` / `export =` / `import =` | `ImportEqualsDeclaration`、`require` 的 `CallExpression`、`module.exports` 赋值 | `collectImports` 读 import 声明、`export ... from` 声明、`import x = require(...)` 声明，以及变量声明里的 `require` 调用（`ts_model.js:655-700`）；`requireCall` 认得 `require` 的调用（`:809-821`），`requiredPairs` 认得它绑定的名字（`:833-852`） | 全部耦合：CBO、扇入扇出、CE/CA/IF、EXCESSIVE_COUPLING、SAP_BREAKER、UNSTABLE_DEPENDENCIES、包环 —— **整个 JS 方言**在 CommonJS 项目上失效 | 高 | ✅ 已修：脚本现在读这门语言的 CommonJS 写法 —— `require` 的调用就是对它所指模块的一次 import，带着它绑定的名字；`module.exports`（以及 `exports.Name`）是文件交出名字的方式，所以它交出的类型是**已暴露**的，「未被充分利用的接口」判据在它上面能触发。`resolveModule` 知道这门方言的后缀名，所以 JavaScript 工程里相对的 `require` 能找到它指名的 `.js` 文件，而那个模块背后并不持有的名字成了模型的一处缺口，不再是什么都没有。回归测试 `TypeScriptCommonJsTest`（7 例）；改坏实现后 7 例中 3 例失败 |
| 再导出 / barrel 文件 | `ExportDeclaration`（`export * from`、`export {a as b} from`） | 已处理：带模块说明符的 `ExportDeclaration` 被读成对它所指模块的一次 import，带着它交出的名字（`ts_model.js:659-666`） | 包 CE/CA/IF、REFER、包环、SAP_BREAKER、UNSTABLE_DEPENDENCIES | 高 | ✅ 已修：带模块说明符的 `ExportDeclaration` 被读成对它所指模块的一次 import，带着它交出的名字：barrel 触到了它背后的模块，而它交出的名字就是那个模块里的名字（`export { A as B }` 把 A 以 B 的名字交出去）。边本来就是编译器画出来的；缺的是 import 这个事实，以及随之而来的「barrel 背后的模块并不持有那些名字」的记账。**还剩下的**：没人用的 barrel 的依赖仍然不是包图的边 —— 这门方言的包图跟着模型的边走，而一个不持有成员的 barrel 不产生任何边（D211） |
| `tsconfig.json` 从不读 | `ts.readConfigFile` / `ts.parseJsonConfigFileContent` | 已处理：`readProjectConfig` 用编译器自己读工程的 `tsconfig.json`（`ts_model.js:243-262`），编译器的选项由它构造（`:191-201`、`:320`、`:422`），`resolveModule` 也会试工程配置里的别名候选（`:887-900`、`:936-945`） | 路径别名（`@app/core/...`）的 import 全部不可解 → REFER/CALL 边缺失、扇入扇出错、包环检测失效、完备度算错 | 高 | ✅ 已修：脚本用编译器自己读工程的 `tsconfig.json`（分析根目录往上最近的那一个，`ts.readConfigFile` 与 `ts.parseJsonConfigFileContent`，`ts_model.js:233`），把 `baseUrl`、`paths`、`jsx` 喂给编译器的选项（`ts_model.js:181`），于是编译器能解析带别名的 import。脚本对 import 的事实也用同一套别名规则解析（`ts_model.js:729`）。回归测试 `TypeScriptPathAliasTest`（4 例）；把修法关掉后 4 例中 3 例失败 |
| JSX 组件不是调用 | `JsxSelfClosingElement` / `JsxElement` | 已处理：体遍历现在也认 JSX 元素与自闭合元素（`ts_model.js:2848-2850`），`handleJsx` 读它所指组件与元素的属性（`:2946-2960`） | React 代码库里 `<OrderCard order={order} />` 不产生 CALL 边 → CBO、CLIENT_CLASSES、UNUSED_MEMBERS、MESSAGE_CHAINS、FEATURE_ENVY 都在空图上算 | 高 | ✅ 已修：体遍历现在也认 JSX 元素（`ts_model.js:2461`），并把它读成对它所指组件的一次调用（`ts_model.js:2546`）—— 标签指向工程里的**类型**就是构造该类型，于是调用它的构造器，该类型是持有该元素的成员的依赖；标签指向工程里的**成员**就是调用该成员。回归测试 `TypeScriptJsxTest`（4 例）；把修法关掉后 4 例中 2 例失败 |
| 私有 `#` 字段 | `PropertyDeclaration` 的 `PrivateIdentifier` 名字 | 已处理：`propertyName` 接受私有标识符（`ts_model.js:1592-1601`），`visibilityOf` 给名字是私有标识符的成员语言里的可见性（`:4070-4078`） | NOA、TCC/LCC（私有状态不可见 → 内聚看起来不对）、ATFD/LAA、准确率报告里的假缺口 | 中 | ✅ 已修：接受 `PrivateIdentifier` 作为属性名，并解析成 owner 的属性（`#` 字段按语言是 private，级别也一并改正） |
| JavaScript 的可见性 | 修饰符（JavaScript 没有）与声明所在的**作用域** | 已处理：`visibilityOf` 给类里的成员公开可见性，给文件作用域的声明包级可见性，因为这门方言没有访问级别（`ts_model.js:4070-4081`） | `NPA`（公开属性数）在 JavaScript 上**恒为 0**，`NOPUBM` 同为 0 → 封装度量读反，任何用到 `NPA` 的判据在 JavaScript 上都是死的 | 高 | ✅ 已修：JavaScript 没有访问控制，**类里的成员记为公开**（`#` 开头的私有字段仍是私有），**文件作用域的声明仍记为包级**（语言把它们绑在那个文件里）。回归测试 `JavaScriptVisibilityTest` 5 例；回退后 3 例失败（`NPA` 期望 3、实际 0） |
| 持有函数的属性被当成值读 | 带着这个名字的成员，沿着继承链去找 | 已处理：初始化式是箭头函数或函数表达式的属性注册成类的成员（`ts_model.js:1496-1510`），读这样一个名字被判定为它本来的成员（`:3234-3242`） | 模型的完整度下降，准确性报告在类明明持有这个名字的地方报出一处模型缺口 | 高 | **已修**：类（或它继承的类）以**成员**的身份持有的名字就是类的成员，所以它不在属性里并不是缺口；引用被计数并判定为已解析，而且**不画边**（成员不是数据），这与 Python 前端读「以名字持有的方法」的做法一致 |
| 每个对象都有的属性 | JavaScript 每个对象都带的 `constructor` | 已处理：语言给每个对象的属性是已知的（`ts_model.js:88-92`），读它被判定为语言的属性，而不是模型的缺口（`:3250-3256`） | 模型的完整度下降，准确性报告在语言自己写下的名字上报出一处模型缺口 | 中 | **已修**：语言给每个对象的属性属于语言，而不属于工程的模型，所以读它被计数、判定为已解析，也不报缺口 |
| 绑定模式绑定的名字 | `ObjectBindingPattern` 与 `ArrayBindingPattern`——代替某个值的属性的名字 | 已处理：绑定元素是函数体里的名字，而不是工程的声明，与参数和变量一样（`ts_model.js:3370-3379`） | 调用一个由库交出来的名字，被记成对工程的调用，准确性报告在没有缺口的地方报出一处模型缺口 | 高 | **已修**：绑定模式绑定的名字是函数体里的名字，而不是工程的声明，与参数和变量一样；这样的调用**根本不计数**，因为前端说不清它调用的是谁 |
| 解构 | `ObjectBindingPattern`、`ArrayBindingPattern` | 已处理：名字是绑定模式的声明被逐个名字地遍历，它绑定的每个名字都注册成文件作用域的变量，类型取自编译器（`ts_model.js:1263-1319`、`:1953-1995`、`:2417-2430`） | 全局变量/GLOBAL_DATA_ACCESS、NOA、包属性、参数类型（data clumps） | 中 | **已修**（`TypeScriptDestructuringTest`，5 例）：解构绑定的名字是文件作用域的变量，编译器知道每个名字的类型，读它们的成员也就够得着它们 —— 把修法关掉后 5 例中 4 例失败，说「解构本身不是一条路径」的那一例仍然通过 |
| 对象字面量 | `ObjectLiteralExpression` | 全文件没有 `isObjectLiteralExpression` | DATA_CLASS（匿名数据类）、字面量状态上的 ATFD/LAA、DATA_CLUMPS、DUPLICATED_CODE | 中 | 把对象字面量当匿名类型（至少把成员计进去） |
| `implements` 当成继承 | `HeritageClause.token`（`ImplementsKeyword` vs `ExtendsKeyword`） | 所有 heritage 子句都变成父类型（`:736-743`）→ INHERIT 边（`:2258-2260`） | DIT/HIT/NDD、DISTORTED_HIERARCHY、REFUSED_BEQUEST（`implements` 边把 DIT 灌大） | 中 | ✅ 已定案：**模型照记**（接口就是那个类的父类型，`INHERIT` 边在 —— 那是源码说的话），**度量层按「层次边」判**：两端同族才算继承（类↔类、契约↔契约），类↔接口是**守约**不是继承，接口因此不是实现者的祖先。**耦合没丢**：`CBO` / `FANIN` 仍然算接口，`NOO` / `NOI` / `NNEW` 仍然数着接口的操作。回归测试 `TypeScriptContractsTest`（5 例） |
| 可选链 `?.` 不算分支 | `questionDotToken` | 已处理：带 `questionDotToken` 的节点就是一个决策点，与短路运算符一样（`ts_model.js:4034-4073`） | CYCLO/WMC、COMPLEX_METHOD、BLOB_CLASS、GOD_CLASS —— 与已被计数的 `??` 不一致 | 中 | **已修**（`TypeScriptOptionalChainTest`，4 例）：链到一个可能不在的接收者上，就是自己开了一条路径 —— 把修法关掉后 4 例中 2 例失败，说「一直在的接收者不开路径」的那两例仍然通过 |
| 没有人递过来的接收者 | 调用的接收者的类型，当参数不带类型时 | 现在读了（`ts_model.js:2406-2460`、`:2499-2590`）：参数的类型取自填充它的调用点；没有调用点填充它时，**参数上被调用的那些成员**说明它装的是什么 —— 候选只有这个文件能叫得出的那些类型，而且只能活下一个 | `EXTERNAL_CALLS`、`EXTERNAL_TYPES` —— 数「方法发出了多少调用」的两个度量在 JavaScript 上偏小，Intensive Coupling 的判据读的就是它们 | 高 | **已修**（`JavaScriptReceiverInferenceTest`，4 例）：审计的 shapes 程序在 JavaScript 上读到 **2** 次外部调用（原先是 0），与另外八种语言一样；JavaScript 那一列在 **20** 个度量上与 Java 那一列一致 |
| 低严重度（7 条） | 环境声明污染模型、装饰器被忽略、元素访问 `a[0]` 没有一等处理、泛型类型参数、接口成员被算作行为、映射/条件/字面量类型、枚举成员没有值、`satisfies` 与非空断言 | | | 低 | 逐条见 §3.4 附录 |

### 3.5 ArkTS（`arch-analyzer-arkts`，17 条）

ArkTS 的编译器是 TypeScript 4.2.3 的 ArkTS 分支（`tools/arkts-compiler/lib/typescript.js`）：`.ets` 走 `ScriptKind.ETS`，`.ts` 走 `ScriptKind.TS`，两种文件编译器都读。

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| `type` 别名整体失踪 | `TypeAliasDeclaration` → 类型节点 | 已处理：`collectStatements` 读 `TypeAliasDeclaration` 并交给 `addAlias`（`arkts_model.js:1046-1047`）；`declaresType` 也认得别名的名字（`:709-713`） | CBO/FDP/REFER 全缺；用 `type X = {…}` 定义 DTO 的工程里这个 DTO 不存在 | 高 | ✅ 已修：与 TypeScript 同一口径 —— 别名自己写出形状时注册成 `STRUCT` 类型节点，按名字指向别处时展开；`declaresType` 同步认得别名。回归测试 `ArkTSTypeAliasTest` 4 例；改坏实现后 4 例中 3 例失败、1 例报错 |
| 解析诊断被忽略 | `sourceFile.parseDiagnostics` | 已处理：解析诊断在解析之后立刻读出来（`arkts_model.js:477-478`）；诊断全是 ArkUI 那种语法的文件保留，另一种语法错误的文件不进模型（`:491-500`） | 完备率会显示「100% 解析成功」而实际有文件没读懂 —— 这是**错的度量** | 高 | 解析后检查 `parseDiagnostics`，逐文件写 stderr 并把该文件标为未解析、不进模型；✅ 已修（`ArkTSBrokenFileTest`，3 例） |
| getter/setter 被改名 | 成员名要跟调用名一致 | 已处理：访问器保留它服务的属性名，同一个属性的 getter 与 setter 靠参数个数与 `isAccessor` 标记区分（`arkts_model.js:1355-1362`） | CALL 边丢失、RFC 偏小、UNUSED_MEMBERS 偏大、**伪未解析引用**污染完备率 | 高 | 保留原名，用 `isAccessor` 区分（`accessorAttribute()` `:1524` 已能按 `get/set` 前缀识别）；✅ 已修（`ArkTSAccessorTest`，4 例） |
| 生命周期方法与 `build()` 无角色 | 成员的「角色」字段 | 一律当普通方法（`:910-917`）；模型也没有角色概念 | `DATA_CLASS`（`nom_nonacc<=1`）在含 `aboutToAppear` 的组件上漏报；`build()` 的 ArkUI 树又虚增 WMC | 高（**契约缺口**） | 模型加 `MemberKind{BUILD,LIFECYCLE,NORMAL}`，规则改用排除 build 后的计数 |
| 闭包体并入外层成员 | 独立行为实体 | `measure()`（`:2474-2496`）递归进入箭头函数体，`addMember()`（`:1075-1082`）用外层成员的行区间算 NLOC | ArkUI 的 `build()` 几乎必然含 `ForEach/LazyForEach` 回调 → `build()` 的 CYCLO/LOC 系统性高估 → COMPLEX_METHOD、LONG_METHOD 误报、WMC 虚高 | 中 | 为闭包建独立 `BehaviouralNode`，并从父成员复杂度里扣掉 |
| 消息链 `a.b.c()` | 链长要含非调用前缀 | 已处理：`chainOf` 遇到非调用的属性访问也继续上溯（`arkts_model.js:2632-2658`），长度 1 的链仍被滤掉（`:2102-2103`） | CHAIN_LENGTH 系统性偏小 → MESSAGE_CHAINS 漏报 | 中 | `chainOf` 遇到非调用的属性访问也继续上溯；✅ 已修（`ArkTSChainTest`，2 例） |
| 泛型类型实参 | 类型实参要进 REFER | 已处理：`resolveTypeNames` 收集每一个解析成功的候选，并把它们全部加进引用类型（`arkts_model.js:1810-1833`） | `Box<Order>` 只耦合到 `Box`，CBO 漏计 `Order` | 中 | 收集全部候选并全部 `addReferenced`；✅ 已修（`ArkTSGenericTest`，2 例） |
| 装饰器 | 模型的注解位 | 装饰器被采集（`arkts_model.js:1298`），白名单里有 `ComponentV2`（`:132-138`），但模型的 DTO 仍没有字段放它们（`ModelJson.java:138-150`、`:198-221`）—— 注解位仍是**未闭合的契约缺口** | 规则无法区分组件与状态字段；白名单缺 `ComponentV2` → `@ComponentV2` 打出**伪告警**（`:2796`） | 中（**契约缺口**） | `TypeDto`/`MemberDto` 加 `decorators`；白名单补 `ComponentV2`；✅ 白名单已补 `ComponentV2`（`ArkTSComponentV2Test`，2 例），注解位仍是契约缺口 |
| `.ts` 文件 | 前端应读混合工程 | 已处理：ArkTS 的源文件是名字以 `.ets` 或 `.ts` 结尾的文件（`arkts_model.js:69-77`），声明文件（`.d.ts`）不读（`:406-419`） | 整包/整类型缺失 → NOC/LOC 偏小 | 中 | ✅ 已修：前端现在读这门语言的两种扩展名 —— `ArkTSFrontend.java:103` 认 `.ets` 与 `.ts`，脚本走同样的两种扩展名（`arkts_model.js:376`），相对 import 按编译器自己的顺序解析到 `.ets` 文件或 `.ts` 文件（`arkts_model.js:609`）。声明文件（`.d.ts`）不读 —— 它只写出形状，不写实现。回归测试 `ArkTSMixedProjectTest`（4 例）；把修法关掉后 4 例中 2 例失败 |
| 可选链 `?.` 不算分支 | `questionDotToken` | 已处理：带 `questionDotToken` 的节点就是一个决策点，与短路运算符一样（`arkts_model.js:3286-3312`） | CYCLO/WMC、COMPLEX_METHOD、BLOB_CLASS、GOD_CLASS —— 与已被计数的 `??` 不一致 | 低 | **已修**（`ArkTSOptionalChainTest`，2 例）：链到一个可能不在的接收者上，就是自己开了一条路径 —— 把修法关掉后 2 例中 1 例失败，说「一直在的接收者不开路径」的那一例仍然通过 |
| 文件级解构变量 | `ObjectBindingPattern` 与 `ArrayBindingPattern` | 已处理：名字是绑定模式的声明被逐个名字地遍历，它绑定的每个名字都注册成文件作用域的变量，类型取自编译器（`arkts_model.js:1059-1067`、`:1091-1122`、`:1615-1656`、`:1891-1905`） | 全局变量/GLOBAL_DATA_ACCESS、NOA、包属性、参数类型（data clumps） | 低 | **已修**（`ArkTSDestructuringTest`，4 例）：解构绑定的名字是文件作用域的变量，编译器知道每个名字的类型，读它们的成员也就够得着它们 —— 把修法关掉后 4 例中 3 例失败，说「解构本身不是一条路径」的那一例仍然通过 |
| 低严重度（7 条） | 类型级 `typeof`/`import()`、重载签名、索引签名与调用签名、计算属性名、`??=`/`&&=`/`\|\|=`、标签模板、无类型声明文件的 import 归属、`namespace A.B.C` | | | 低 | 逐条见 §3.5 附录 |

### 3.6 Kotlin（`arch-analyzer-kotlin`，31 条）

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| 运算符重载与中缀调用 | 运算符调用是 `KtBinaryExpression`，不是 `KtCallExpression` | `resolveBody`（`KotlinFrontend.java:1190-1252`）只看 `KtCallExpression` → `a + b` 与 `a plusExtra 2` **零 CALL 边** | 两个重载 `plus` 的类型看起来毫不相干；同时该函数**又**被算成未使用的成员 → SPECULATIVE_GENERALITY 会建议删掉承载领域概念的方法 | 高 | 把二元运算符映射到声明的 `operator fun`（用 `BindingContext` 或按接收者类型按名字找）并发出 CALL；✅ 已修（`KotlinOperatorTest`，3 例） |
| lambda 里的外部数据访问 | lambda 体自己的绑定上下文 | `KotlinResolver.resolveProperty`（`KotlinResolver.java:362-382`）只查根 `BindingContext` → 编译器把「参数类型由推断得出」的 lambda 放在另一个切片里，查不到 → 静默跳过 | `items.map { it.id }` 与 `items.map { item -> item.id }` **没有** `Item.id` 的 ACCESS 边，而写明类型的 lambda 有 → ATFD/FDP/LAA 系统性偏低 → FEATURE_ENVY、INTENSIVE_COUPLING、GOD_CLASS 的 afd 漏报 | 高 | 向编译器要每个 lambda 体的绑定上下文；或从集合元素类型推出接收者；✅ 已修（`KotlinLambdaAccessTest`，3 例） |
| `init` 块 | `KtAnonymousInitializer` 要进成员解引用循环 | `resolveTypeReferences`（`KotlinFrontend.java:1079-1092`）枚举 property/function/构造器/嵌套类，**没有初始化器** → `init { service.start() }` 零 CALL 零 ACCESS | 构建期产生的耦合不在模型里 → 一个急切装配五个协作者的类看起来是解耦的 | 高 | 把 `KtAnonymousInitializer` 加进成员解引用循环；✅ 已修（`KotlinConstructionTest`，3 例） |
| 属性初始化器与委托属性 | `KtProperty.getInitializer()`、`getDelegateExpression()` | `resolvePropertySignature`（`:1157-1161`）确实去解析初始化器，但 `memberOf` 对属性返回 null（`:1536-1552`）→ **死代码**；`by lazy { … }` 的委托体从未被读 | CALL、ACCESS、CBO、ATFD | 高 | 给属性一个成员（或挂到构造器上），并解析初始化器与委托体；✅ 已修（`KotlinConstructionTest`，3 例） |
| 枚举条目被注册三次 | `KtEnumEntry` 要排除在嵌套类型扫描之外 | 条目同时是常量字段（`:633-641`）、嵌套类型（`:485-492`）→ 还带一个**假构造器** `Color.RED(0)` | NOC、类型计数、DISTORTED_HIERARCHY、NOO/NNEW、nom 全被虚高 | 高 | 在 `registerNestedType` 里跳过 `KtEnumEntry`；✅ 已修（`KotlinEnumTest`，4 例） |
| sealed 类 | `KtClass.isSealed()` | sealed 类是 `CLASS` 且**不是抽象**（`:547-559`），`writesTheImplicitConstructor`（`:726-731`）还给它一个可实例化的构造器 | `is_abstract` 错 → SAP_BREAKER、UNSTABLE_DEPENDENCIES；DISTORTED_HIERARCHY | 高 | `isSealed()` 当作抽象，并排除隐式构造器；✅ 已修（`KotlinSealedClassTest`，3 例） |
| 带 `init` 块的类的 LOC | 初始化器的行区间 | 没有主构造器时构造器跨**整个类**（`:671-724`）→ 一个 9 行的类得到 `loc=9` 的构造器，而类的 LOC 又把它加了一遍 | LOC、NLOC → BLOB_CLASS、LONG_METHOD、DUPLICATED_CODE | 高 | 把构造器的范围限定在 `init` 块上（与有主构造器时一致）；✅ 已修（`KotlinConstructorLocTest`，2 例） |
| 类体属性的隐式访问器 | `KtProperty` 在类体里 | 只为**主构造器**的组件合成 `getX`/`setX`（`:843-863`）；类体属性除非写了 getter 否则没有（`:816-825`） | 同一个 Kotlin 形状，写在构造器里还是写在类体里，评分不同 → DATA_CLASS、GOD_CLASS、MIDDLE_MAN 受影响 | 高 | 为每个类体属性合成访问器（编译器就是这么做的）；✅ 已修（`KotlinPropertyAccessorTest`，2 例） |
| data class 的生成成员 | 不在 PSI 里 —— 必须合成 | `copy`/`equals`/`hashCode`/`toString`/`componentN` 缺失 | NOM、WMC、unused_members、SPECULATIVE_GENERALITY | 中 | 合成并标记为生成成员，或把该类型标成 record |
| 扩展函数 / 扩展属性 | `KtNamedFunction.getReceiverTypeReference()` | 注册成**包成员** → 接收者类型的 NOM/WMC/CBO/DIT 看不到它们 | NOM、WMC、CBO、FANOUT、DATA_CLUMPS | 中 | 归到接收者类型（或加一份接收者视角） |
| 顶层函数与属性 | `KtFile.getDeclarations()` | 不属于任何类型（`:975-1021`）；顶层属性变成包级全局 | 所有类型作用域的规则（UTILITY_CLASS、GOD_CLASS、DATA_CLUMPS）看不到它们 | 中 | 给文件一个「文件外观」类型，或把规则也放到包作用域 |
| companion object | `KtObjectDeclaration.isCompanion()` | 是独立的嵌套类型（`:485-492`）→ 外层类的 NOM/WMC 不含伴生对象的成员 | NOM、WMC、UTILITY_CLASS（`nstatic == nom`） | 中 | 把伴生成员并进外层类型，或用显式关系连上 |
| object 声明（单例） | `KtObjectDeclaration` | 建模成类，但成员**不是静态的**（`:622-630`），也没有 `INSTANCE` 字段 | NSTATIC → UTILITY_CLASS；NOA | 中 | 成员标成静态，补上单例字段 |
| `inner` 类 | `KtClass.isInner()` | 隐式的外层接收者没建模：`Outer.Inner(0)` 元数是 0，也没有 Outer→Inner 的耦合 | NPARAM、CBO、FANOUT | 中 | 把外层实例当隐式参数，并加依赖边 |
| 匿名对象表达式 | `KtObjectLiteralExpression` | 从不注册：`object : Runnable { … }` 没有类型、没有成员、没有 INHERIT 边 | NOC、INHERIT、DIT、NOO | 中 | 把对象字面量注册成匿名嵌套类型 |
| value / inline 类 | `KtClass.isValue()` / `isInline()` | 当普通类（`:522-545`）→ 单个底层值变成带访问器的组件 | NOM、NOM_ACC → DATA_CLASS、MIDDLE_MAN | 中 | 给 value class 单独一种 kind |
| `typealias` | `KtTypeAlias` | 不是 `KtClassOrObject` → `registerTypes` 从不注册它（`KotlinFrontend.java:322-329`）；现在注册了，种类是 `ALIAS`，别名指向的那个类型的边也记下来了 | 类型计数、NOC、UNNECESSARY_COUPLING、refer 计数 | 中 | ✅ 已修（`KotlinTypeAliasTest`，3 例） |
| 泛型与型变 | `KtTypeParameter`、`KtVariance` | 类型参数没建模；泛型只跟随**第一个**类型实参（`KotlinResolver.java:227-235`） | 类型引用、CBO、refer 完备度 | 中 | 建模类型参数并跟随全部实参 |
| 可调用引用 | `KtCallableReferenceExpression` | 不是 `KtCallExpression` → `::register` **零 CALL** | CALL 边、unused_members | 中 | 解析可调用引用指向的成员 |
| setter 访问器的元数 | `KtPropertyAccessor` | 元数由 `accessor.getName()` 推导（`:865-892`），PSI 对标准 `set(value)` 返回 null → 成员叫 `setWithSetter(0)` 而不是 `(1)` | NPARAM、成员 FQN、按元数匹配的调用解析 | 中 | 用 `accessor.getValueParameters().size()` / `isSetter()` |
| 枚举的内置成员 | 枚举上的 `KtProperty`/`KtFunction` | 没建模 → `name` 被报成**未解析引用** | 完备度、核查噪声 | 中 | 把标准库枚举成员按「不是工程类型」处理 |
| 安全调用的接收者 | `KtSafeQualifiedExpression` | `KotlinResolver.receiverOf` 只认 `KtDotQualifiedExpression`（`:411-421`）→ `a?.b()` 的接收者类型是 null | 调用的接收者类型、ATFD/FDP | 中 | 把 `KtSafeQualifiedExpression` 也当接收者 |
| `when` 的主题、守卫、穷尽性 | `KtWhenExpression.getSubjectExpression()`、`getGuard()` | 主题类型不记录；带守卫的条目只算 1，而 Java 的 switch 把守卫单独算（`CyclomaticComplexityVisitor.java:95-97`） | CYCLO 跨语言一致性、sealed 层次的设计事实 | 中 | 记录主题类型；守卫算额外的路径 |
| 低严重度（6 条） | 顶层 `const val`、`!!` 与 `is`/`!is`、协程与 `suspend`、带标签的循环与返回、解构/局部函数/局部类、默认与命名参数 | | | 低 | 逐条见 §3.6 附录 |

### 3.7 Go（`arch-analyzer-go`，20 条）

| 语法特性 | 需要的 AST 构造 | 当前实现 | 影响 | 严重度 | 修法 |
|---|---|---|---|---|---|
| 泛型 / 类型参数 | `TypeDefContext.typeParameters()`（类型与别名声明）、`FunctionDeclContext.typeParameters()`（泛型函数）；类型实参在 `Type_Context.typeArgs()` 与 `OperandContext.typeArgs()` 上 | 旧解析器（`org.reploop:go-parser` 0.20）**根本没有类型参数**：`type Stack[T any] struct{}` 被读成「数组长度 = 表达式 `T any`」，类型变成 `[]struct{…}` 且字段全丢；`func Map[T,U any](…)` 的元数变 0；`func (s *Stack[T]) Push(v T)` 的方法被误命名成 `p.Stack.T(0)`，并造出 2 条假未解析 FIELD | 该文件的**全部**度量（类型、成员、LOC/NLOC、WMC）—— 不是不准，是**不在** | 高 | ✅ 已修：改用仓库内置的带类型参数的 ANTLR 文法（`arch-analyzer-go/src/main/antlr4/`，取自 antlr/grammars-v4 的 `golang/`，BSD-3，上游声明保留在文法头部）；类型名不带类型实参（`Stack[int]` 的类型名是 `Stack`），类型参数不产生未解析引用，泛型实例化按被调用函数的声明结果定型；回归测试 `GoGenericTest`（7 例）；去掉实例化定型后 7 例中 1 例失败 |
| 结构体嵌入与方法提升 | `EmbeddedFieldContext`；提升集合 = 被嵌入类型的 `MethodDeclContext` | 嵌入的结构体只变成一个普通属性（`GoFrontend.java:544-546`、`:552`）；只解析**一层**的被提升字段（`GoResolver.java:768-784`），被提升的**方法**解析不了：`UnresolvedReference[kind=CALL … probe.Outer.Get(0)]` | CBO、FANOUT/FANIN、消息链、NOC/NOA、完备率、EXCESSIVE_COUPLING、MESSAGE_CHAINS —— 而且准确率核查会把它报成「缺口」 | 高 | 注册时把被嵌入类型的成员并进外层类型的方法集合；✅ 已修（`GoEmbeddingTest`，5 例） |
| 隐式的接口满足 | `MethodSpecContext` 与 `MethodDeclContext` 的集合比较 | **完全没有实现**（`arch-analyzer-go/src/main` 里 grep `implement\|satisf` 零命中） | 接口的扇入为 0 → UNDERUTILIZED_INTERFACE 误报；CBO、包抽象度 | 高 | 注册后比对每个接口的方法集合与具体类型，记录「实现」边；✅ 已修（`GoInterfaceSatisfactionTest`，4 例） |
| `&T{}` / `new(T)` 初始化的局部变量 | `ExpressionContext.AMPERSAND()`；`new(T)` 作为实参 | `explicitTypeOf`（`GoResolver.java:846-868`）对一元表达式和任何调用都返回 null → 局部变量没有类型 | `x := &Outer{}` 是 Go **最常见**的取值写法，于是 `probe6.UseAddr(0)` **零引用、零访问、零调用**；ATFD、FDP、LAA、AFD、CBO、FANOUT 同时偏低 → FEATURE_ENVY、INTENSIVE_COUPLING、GOD_CLASS、EXCESSIVE_COUPLING 变成漏报 | 高 | 让 `explicitTypeOf` 认识「取地址的复合字面量」与 `new(T)`；✅ 已修（`GoLocalTypeTest`，4 例） |
| 全局访问靠文本扫描 | 体的标识符记号 | `GlobalAccessScanner.mentioned` 扫**原始源码行**（`GoFrontend.java:274`，core `GlobalAccessScanner.java:61-91`）→ 只在注释或字符串里出现的全局名也算读：`GLOBAL_ACCESS probe6.Report(0) -> probe6.Budget` | GAGD、GLOBAL_ACCESSES、CROSS_PACKAGE_GLOBAL_ACCESSES、GLOBAL_DATA_ACCESS —— Go 的日志与文档注释天天提常量的名字，**误报是常态** | 高 | 扫 AST 的标识符记号，剥掉注释与字符串字面量；✅ 已修（`GoGlobalMentionTest`，3 例） |
| 接口的方法集继承 | 被嵌入接口的元素（`interfaceType.typeElement()` → `typeTerm()` → `type_()`）+ `methodSpec` 列表 | 嵌入被画成 INHERIT（`GoFrontend.java:593-615`），但被嵌入接口的**方法没有被继承**：嵌入 `Base` 的 `Derived` 的 `members=[]` | NOM、WMC、NOC、TRADITION_BREAKER、DISTORTED_HIERARCHY、UNDERUTILIZED_INTERFACE、DIVERGENT_CHANGE | 中 | 把被嵌入接口的方法集合并进外层接口 |
| 类型 switch 的分支类型 | `TypeSwitchCaseContext.typeList()` | 守卫变量有类型（`:265`），但**分支类型不发 REFER** | CBO、FANOUT、EXCESSIVE_COUPLING、SCHIZOPHRENIC_CLASS | 中 | 对类型列表里的每个类型都记一次类型引用 |
| 多类型分支 | `typeList()` 整个列表 | 只读 `type_(0)`（`GoResolver.java:287`）→ `case *A, *B:` 的变量被定型成 `*A` | ATFD、FDP、LAA、CBO | 中 | 用整个分支列表定型 |
| 可变参数与调用 | `ParameterDeclContext.ELLIPSIS()`、`ArgumentsContext.expressionList()` | `arity()` 把可变参数当 1（`GoFrontend.java:823-832`），而匹配是**精确元数**（`GoModelBuilder.java:218-252`）→ `o.Sum(1,2,3)` 未解析，而 `o.Sum(4)` 反而绑到 `Sum(1)` | CALL 边、FANIN/FANOUT、CBO、消息链、完备率 | 中 | 标记可变参数，匹配时用 `arity >= n-1` |
| 多返回值 / 具名返回值 | `ResultContext{type_ \| parameters}` | `readResult` 只留**第一个**结果类型（`GoTypeReader.java:218-233`） | CBO、FANOUT、EXCESSIVE_COUPLING | 中 | 读全部结果类型并各记一次引用；把结果元数暴露给模型 |
| `defer` / `go` | `DeferStmtContext`、`GoStmtContext` | `visit`（`GoResolver.java:201-273`）里没有分支 → 调用被当成**普通调用** | CBO、FANOUT、EXCESSIVE_COUPLING、消息链、UNNECESSARY_COUPLING —— 延迟清理与协程启动和同步调用分不开 | 中 | 单独分派这两种语句，并给调用打标记 |
| `select` 与接收变量 | `CommClauseContext`、`RecvStmtContext{identifierList, DECLARE_ASSIGN}` | select 被遍历、每个子句加复杂度（`GoComplexity.java:82-83`），但**被接收的变量从没声明** → 类型未知，通道元素类型（`GoTypeRef.Kind.CHAN.element()`）闲置 | ATFD、FDP、LAA、复杂度 | 中 | 用通道的元素类型声明接收变量 |
| 接口方法算作行为成员 | `MethodSpecContext` | 注册时复杂度 1、**loc 0、nloc 0**（`GoFrontend.java:583-585`） | WMC、NOM、NLOC、MAX_LOC、GOD_CLASS、UTILITY_CLASS、DIVERGENT_CHANGE、SPECULATIVE_GENERALITY | 中 | 把接口方法标成声明（不计入 WMC 与实例方法集） |
| 包级变量/常量没有类型引用 | `VarSpecContext.type_()`、`ConstSpecContext.type_()` | `registerPackageVariable`（`GoFrontend.java:746-756`）把类型存进 builder，却从不调 `recordFieldType` → 工程类型的全局不产生 REFER | 包的 CBO/FANOUT、EXCESSIVE_COUPLING | 中低 | 包级变量与有类型的常量走同一条 `recordFieldType` |
| import 不是依赖 | `SourceFileContext.importDecl()` | 从不读（`GoFrontend.java:399`、`:405`）→ `UNUSED_IMPORTS`（`ImportMetrics.java:51-56`）恒为 0 | CE/CA、SAP_BREAKER、UNSTABLE_DEPENDENCIES、包图 | 中低 | 解析 `importDecl` 并记录包边与未使用的 import；✅ 包边已修（`GoImportTest`，2 例）；未使用 import 在 Go 里是编译错误，**故意不报** |
| 低严重度（5 条） | 方法值/方法表达式、`goto`/标签、`else if` 链多算复杂度、闭包不是成员、`ConversionContext` 未处理 | | | 低 | 逐条见 §3.7 附录 |

> **待定（需要所有者拍板的设计问题，不是 bug）**：结构体嵌入到底算不算继承边？
> `rules/go-flaws.yml` 的文件头说只有**接口**嵌入「承载另一个类型的行为」，但同一句话又说「在结构体里或另一个接口里」，
> 而实现只注册了接口到接口的嵌入（`GoFrontend.java:587-592`）。这是口径问题，本清单不替所有者决定。
>
> **本轮已定**：结构体嵌入**仍然是属性、不建继承边**（提升出来的方法集合不依赖这个决定）；
> 只有接口到接口的嵌入是 INHERIT，另外**隐式满足接口**现在也记成 INHERIT（与 Java 的 `implements` 同一种关系）。
> **本轮再定**：度量层按**层次边**判继承 —— 两端同族才算继承边，**结构体满足接口是「守约」不是继承**，
> 所以一个结构体不是它满足的那个接口的后代，那个接口也不是它的祖先（见《度量口径》§11 第 31 条）。

---

### 3.8 Rust（`arch-analyzer-rust`，13 条）

| 语法特征 | 需要的 AST 结构 | 当前实现 | 影响 | 严重度 | 一句话修法 |
|---|---|---|---|---|---|
| trait 是承诺而不是祖先 | 文法的 `trait_` 规则与实现的 `traitImpl` | trait 是模型里 `INTERFACE` 类的类型（`RustFrontend.registerTrait`），trait 实现画出一条 INHERIT 边（`RustFrontend.recordTraitImplementation`）；核心把承诺挡在类之树之外（`MetricContext.isHierarchyEdge`），于是 Rust 的类之树是空的 | Rust 每个类型的 `DIT`、`ANCESTORS`、`NDD`、`HIT`、`NOI`、`NOO`、`NOO_SUPERCLASS` 与 `NNEW`，以及规则 `TRADITION_BREAKER` 与 `DISTORTED_HIERARCHY` | 高 | **已修**：两个决定写在《度量口径》§24.2，它们的真值在 `RustFeatureGroundTruthTest` 里 |
| 兑现了另一个承诺的承诺 | 文法的 `trait_` 规则里的 `typeParamBounds` | trait 的上界原来**没有**被读：兑现了另一个承诺的那个承诺对模型来说是未知的，于是 trait 继承不到任何操作（`NOI` 是 0），trait 的每个成员都算新成员（`NNEW`） | trait 的 `NOI`、`NOO` 与 `NNEW`，规则 `TRADITION_BREAKER` 与 `DISTORTED_HIERARCHY` | 高 | **已修**：上界被读出来，并画成两个承诺之间的那条边（`RustFrontend.recordSupertraits`）；这条边是承诺之树的边，不是类之树的边 |
| 泛型类型 | 类型与函数的 `genericParams` | 类型实参不进入类型名（`Stack<i32>` 就是类型 `Stack`），类型参数是包里已知的名字，所以它从不产生未解析的引用 | 泛型类型的成员、`LOC`、`NLOC` 与 `WMC` | 中 | **已修**：前端为每个类型与每个函数声明类型参数 |
| 生命周期 | 参数与类型的 `lifetime` | 生命周期根本不是类型：它名的是借用的时间，被读成不是类型，所以它从不产生未解析的引用 | 没有 | 低 | **按决定已修**：《度量口径》§24.3 |
| 宏 | 文法的 `macroRulesDefinition` 规则 | 宏体在词法分析之前就被抹掉（`RustFrontend.blankMacroBodies`），因为宏语言的 `~` 不是文法里的记号；宏本身是它模块的成员，也像成员一样被调用 | 宏体的复杂度、`NLOC` 与重复代码 | 中 | **就文法能做的都做了**：宏是成员、对它的调用是调用；宏体不被读，工具把这一点写明了（Rust 支持文档 §6） |
| `use` 声明 | 文法的 `useDeclaration` 规则 | use 的路径被读出来（`RustFrontend.recordUse`），它给出包之间的依赖，因为一个模块可能用另一个模块却不指名它的任何类型 | 包图、`SAP_BREAKER` 与 `UNSTABLE_DEPENDENCIES` | 高 | **已修**：指名本工程模块的 use 就是一条依赖，`crate`、`self` 与 `super` 这三个前缀也被读出来 |
| 调用的结果 | 函数的 `functionReturnType` 与 `methodCallExpression` 的接收者 | 被调用者写下的返回类型被记下来（`RustFrontend.registerFunction`），于是链下一个调用的接收者有了类型，而调用链也像 Java 与 Go 前端那样被保存下来 | 链上的 CALL 边、`CHAIN_LENGTH`、规则 `MESSAGE_CHAINS` | 高 | **已修**：`RustChainGroundTruthTest`（4 例） |
| 空白实现（`impl<T> Trait for T`） | `traitImpl` 规则的 `type_` | 这是语言的事实而不是某一个类型的事实：它被记成一个 trait，而没有任何类型被给了那条边 | trait 的 fan in、`UNDERUTILIZED_INTERFACE` | 中 | 按决定：《度量口径》§24.2 |
| 没有写下类型的值（`let x = f();`） | `let` 语句的类型 | 局部变量的类型未知，前端不猜，与 Go 前端一样 | 值是一个调用的地方，`ATFD`、`FDP`、`LAA`、`CBO` 与 `FANOUT` 偏小 | 中 | 与 Go 同样的限制：源码里没写类型 |
| 语言的文法 | 内置 ANTLR 文法的规则 | `grammars-v4` 的文法是 Rust v1.60、2018 版的；打上 Rust 支持文档里的六处补丁之后，它读得懂 **92.7 %** 的文件（28 个真实 crate） | 每个解析不了的文件的每一个度量 | 高 | tree-sitter 这条路留着；解析不了的文件被报成模型的缺口，工具不把它藏起来 |
| Rust 2024 的语法 | 文法的规则 | `gen` 块、1.88 的 let 链与 async 闭包不在文法里 | 每个解析不了的文件的每一个度量 | 高 | 与上一行同样 |
| 低严重度（2 条） | 闭包、trait 的运算符 | | | 低 | 逐条列在 §3.8 的附录里 |

## 4. 跨语言共性缺口

把八张表叠在一起看，有几类缺口在多数语言上同时出现。它们比单个语言的缺口更值得优先修，
因为一次改动能同时改善多种语言的结论。

| 共性缺口 | 出现于 | 根因 | 一句话修法 |
|---|---|---|---|
| **闭包/函数值不是成员** | Python、C++、TypeScript、ArkTS、Kotlin、Go | 模型的成员身份是「类型 + 名字 + 元数」，没有匿名成员的位置；前端普遍把闭包体并进宿主成员 | 先定契约（匿名成员如何命名与归属），再逐语言把闭包提成成员 |
| **调用点的形态认不全** | Java（`new X()`、`::method`）、Python（下标）、Kotlin（运算符、`::`）、TypeScript/ArkTS（JSX、CommonJS）、Go（`&T{}`） | 每种语言的「调用」不只是一种表达式节点，各前端只认自己最熟悉的那几种 | 每种语言列一张「调用形态 → 调用节点」的表，前端逐条实现 |
| **全局/包级状态靠文本扫描** | Go、TypeScript（Python 已修，它的全局读自 D86 起从语法树读出） | 早期为了跨语言一致性选了文本扫描，代价是注释与字符串里的名字也算 | 改成从 AST 取标识符记号，保留同一套遮蔽规则以维持跨语言一致性 |
| **import/包含不总是事实** | Python、Go、TypeScript/ArkTS（部分） | 包依赖有的语言从调用推导、有的从 import 推导 | 统一成「import 是事实、调用是事实」，两者都进包图 |
| **重载被压平** | TypeScript、ArkTS、Kotlin —— **Java 已修**：成员身份带着参数的类型 | 成员身份是「名字 + 元数」 | 要么给成员名加类型指纹，要么在契约里承认「一个成员多份声明」 |
| **接口/抽象的成员算作行为** | Go（loc 0、nloc 0）、Kotlin（隐式访问器）、TypeScript（接口签名） | 编译器生成的成员与声明不是实现，前端分不清 | 成员加一个「声明/实现」标记，WMC 与实例方法集排除声明 |
| **枚举成员的地位不一致** | Java（当属性，正确）、C++（丢弃）、Kotlin（被注册三次）、TypeScript/ArkTS（当属性但无值） | 各语言枚举的 AST 形态不同 | 统一：枚举常量 = 所属枚举的 public 属性；不再另立类型 |
| **泛型与类型实参无处安放** | 九种语言都有 | 模型没有类型实参的位置 | 契约缺口：先扩契约，否则只能按名字归并 |
| **成员角色不建模** | ArkTS（`build()`）、Kotlin（`init`）、Java（`main`）、Python（`__init__` 之外的模块级函数） | 模型只有「方法」 | 契约缺口：加成员角色 |
| **注解/装饰器不建模** | Java、ArkTS、TypeScript | DTO 里没有位置 | 契约缺口：加一个注解列表字段 |

---

## 5. 补齐顺序

按「对结论的影响 × 改动成本」排，分四阶段。前一阶段完成并核验后再动下一阶段。

### 第 0 阶段：静默丢数据（已经做完）

| 项 | 语言 | 状态 |
|---|---|---|
| 推导式让整个文件消失 | Python | ✅ 已修 + 回归测试 |
| `match`/`case` 让整个文件消失 | Python | ✅ 已修 + 回归测试 |
| 嵌套类与构造器从不被解引用 | Java | ✅ 已修 + 回归测试 |
| switch 表达式零决策点 | Java | ✅ 已修 + 回归测试 |
| `new X()` 不产生调用边 | Java | ✅ 已修 + 回归测试 |
| 局部变量类型不产生引用 | Java | ✅ 已修 + 回归测试 |
| `try` 被多算成决策点（成文口径只数 catch） | Java | ✅ 已修 |

### 第 1 阶段：度量算错的高严重度缺口（进行中）

| 项 | 语言 | 状态 |
|---|---|---|
| `.h` 头文件被按 C 标记，可见性全错 | C++ | ✅ 已修 |
| 枚举常量不是状态 | C++ | ✅ 已修 |
| 静态数据成员被丢掉 | C++ | ✅ 已修 |
| 匿名 struct/union 的成员变成包级全局 | C++ | ✅ 已修 |
| import 不是事实，包图几乎为空 | Python | ✅ 已修 |
| 下标访问不是数据访问 | Python | ✅ 已修 |
| 互相调用的两个变量让解析器绕圈到栈用光；只有点号的路径切分后为空 | Python | ✅ 已修（`PythonRecursiveTypeTest` 4 例） |
| 被重写的方法被当成「歧义」而丢掉；每个对象都有的属性被记成缺口 | Python | ✅ 已修（`PythonOverrideTest` 2 例） |
| `list[X]` 被读成它的元素类型 | Python | ✅ 已修（`PythonBuiltinTypeTest` 3 例） |
| 语言的异常体系被拿到工程里去找 | Python | ✅ 已修（`PythonBuiltinTypeTest`） |
| 模块级类型别名打断继承链 | Python | ✅ 已修（`PythonTypeAliasTest` 2 例） |
| 类交出去的方法被记成缺失属性 | Python | ✅ 已修（`PythonMemberReferenceTest` 1 例） |
| 调用「持有可调用对象的属性」被记成缺失方法 | Python | ✅ 已修（`PythonCallbackNameTest` 1 例） |
| 类留给派生类的成员被记成缺口 | Python | ✅ 已修（`PythonMixinNameTest` 1 例） |
| 异常的语言属性被记成缺失属性 | Python | ✅ 已修（`PythonExceptionAttributeTest` 1 例） |
| 模块作用域里绑定的名字不是全局 | Python | ✅ 已修（`PythonModuleStateTest` 6 例） |
| `with` 不开块，函数体的嵌套层数偏小 | Python | ✅ 已修（`PythonControlFlowTest` 4 例） |
| `await` 不是判定点，协程的复杂度偏小 | Python | ✅ 已修（同上） |
| lambda 的体算成持有它的成员的复杂度 | Python | ✅ 已修（同上） |
| 增强赋值没有加到类属性上 | Python | ✅ 已修（同上） |
| 数据类的字段是类自己的属性，装饰器生成的构造器在模型里一个也没有 | Python | ✅ 已修 （`PythonDataClassTest` 4 例）：数据类类体里带注解的名字是它实例的属性，装饰器生成的构造器是类的成员 |
| 注解只指它提到的第一个类型，写成字符串的注解一个类型也不指 | Python | ✅ 已修（`PythonAnnotationTest` 7 例）：注解提到的每个类型都是持有它的那个成员的依赖，类型变量指着它所绑定的那个类型，`Self` 指着持有它的那个类，而作为接收者的字面量不是类型 |
| 重载集丢掉实现 | TypeScript / JavaScript | ✅ 已修 |
| 私有 `#` 字段不可见 | TypeScript / JavaScript | ✅ 已修 |
| 类成员被记成包级，`NPA` 在 JavaScript 上恒为 0 | JavaScript | ✅ 已修（`JavaScriptVisibilityTest` 5 例） |
| 匿名类的字段被记成缺口（求解器把包住它的类型报成声明者） | Java | ✅ 已修（`JavaAnonymousClassTest` 2 例）；**匿名类本身仍不进模型** |
| `type` 别名整体失踪 | TypeScript / ArkTS | ✅ 已修（`TypeScriptTypeAliasTest` / `ArkTSTypeAliasTest`，各 4 例；**契约不需要扩展**） |
| getter/setter 被改名，调用边断裂 | ArkTS | ✅ 已修 |
| 解析诊断被忽略，坏文件能拖垮整轮 | ArkTS | ✅ 已修 |
| 运算符重载与中缀调用不可见 | Kotlin | ✅ 已修 |
| lambda 里的外部数据访问丢失 | Kotlin | ✅ 已修 |
| `init` 块与属性初始化器不可见 | Kotlin | ✅ 已修 |
| 枚举条目被注册三次 | Kotlin | ✅ 已修 |
| sealed 类不是抽象 | Kotlin | ✅ 已修 |
| 类体属性没有隐式访问器 | Kotlin | ✅ 已修 |
| 类型别名不是模型里的类型 | Kotlin | ✅ 已修 |
| 泛型连语法都解析不了 | Go | ✅ 已修（换用仓库内置的带类型参数的 ANTLR 文法，`GoGenericTest` 7 例） |
| 结构体嵌入的提升方法不可见 | Go | ✅ 已修（`GoEmbeddingTest` 5 例） |
| 隐式接口满足不可见 | Go | ✅ 已修（`GoInterfaceSatisfactionTest` 4 例） |
| `&T{}` / `new(T)` 的局部变量没有类型 | Go | ✅ 已修（`GoLocalTypeTest` 4 例） |
| 全局访问靠文本扫描 | Go | ✅ 已修（`GoGlobalMentionTest` 3 例） |
| 调用结果类型不传播，`a.M().Field` 在调用处断开 | Go | ✅ 已修（`GoChainTypeTest` 3 例） |
| 全局读改成从语法树读出：成员的作用域用 CPython 的 `ast` 模块收集，`global` 声明说明这个名字**就是**那个全局变量，自己类型的属性永远不是全局变量——文本扫描没有了 | Python | ✅ 已修（D86；`PythonGlobalScopeTest` 4 例） |
| 经过 `super()` 读祖先的字段是一次访问：抽取器把它标出来，前端在类型的祖先里找这个名字 | Python | ✅ 已修（D87；`ReachMetricAuditTest` 4 例） |
| 调用链在语法树里找：调用的结果是另一个调用的接收者时，它是一条长度为二的链，猜链的文本扫描没有了 | Python | ✅ 已修（D88；`ReachMetricAuditTest` 4 例） |
| 类的属性被读成属性：归属者的名字不是局部变量时，它被当作包里一个类型的名字去找 | Python | ✅ 已修（D89；`ReachMetricAuditTest` 4 例） |
| 游标身份带上列而不只是行，于是一行里的嵌套表达式不再拿到包着它的表达式的身份，往下找调用的那一步会穿过 `UnexposedExpr` | C/C++ | ✅ 已修（D88；`ReachMetricAuditTest` 4 例） |
| 类型的导出标记被读出：大写字母开头就是导出的，`struct` 注册成结构体而不是类 | Go | ✅ 已修（D81、D82；`GoExportTest` 2 例） |
| 类型的导出标记被读出：不带括号的 `pub` 就是导出的，没人使用的 `use` 声明被记下来 | Rust | ✅ 已修（D81、D83；`RustExportTest` 3 例） |
| 没人递过来的接收者没有类型，于是那个方法的调用没有被计数 | JavaScript | ✅ 已修（`JavaScriptReceiverInferenceTest` 4 例）：没有调用点填充参数时，参数的类型取自它上面被调用的那些成员；审计的 shapes 程序在 JavaScript 上读到 2 次外部调用，与另外八种语言一样 |
| 解构一个名字也不绑定，于是它拆开的那些名字在模型里一个也没有 | TypeScript / JavaScript | ✅ 已修（`TypeScriptDestructuringTest` 5 例）：绑定模式绑定的每个名字都是文件作用域的变量，类型取自编译器，读它们的成员也就够得着它们 |
| 解构一个名字也不绑定，于是它拆开的那些名字在模型里一个也没有 | ArkTS | ✅ 已修（`ArkTSDestructuringTest` 4 例）：绑定模式绑定的每个名字都是文件作用域的变量，类型取自编译器，读它们的成员也就够得着它们 |
| 可选链 `?.` 不开路径，于是用了它的成员的复杂度偏小 | ArkTS | ✅ 已修（`ArkTSOptionalChainTest` 2 例）：可选链就是一个决策点，与 `??` 运算符一样 |
| 可选链 `?.` 不开路径，于是用了它的成员的复杂度偏小 | TypeScript / JavaScript | ✅ 已修（`TypeScriptOptionalChainTest` 4 例）：可选链就是一个决策点，与 `??` 运算符一样 |

### 第 2 阶段：契约缺口（要先改 core 的契约）

1. **成员角色**：`BUILD` / `LIFECYCLE` / `INIT` / `DECLARATION` / `NORMAL`（ArkTS、Kotlin、Go、TypeScript 都要）。
2. **注解与装饰器**：`TypeDto` / `MemberDto` 加注解列表（Java、ArkTS、TypeScript）。
3. **类型别名**：别名是一种类型，还是「指向某个类型的边」？—— TypeScript / ArkTS **已定，且契约不需要扩展**：自己写出形状的别名**就是那个类型的名字**（`STRUCT`），按名字指向别处的别名**展开**（同 C 的 `typedef`）；Kotlin **现在也定了，契约多出一个种类**：Kotlin 的 `typealias` 是模型里的一个类型，种类是 `ALIAS`，别名指向的那个类型的边也记下来了
4. **重载**：成员身份要不要带参数类型指纹？（Java、TypeScript、ArkTS、Kotlin）
5. **闭包**：匿名成员如何命名、如何归属到类型？
6. **泛型实参**：`Box<Order>` 里的 `Order` 放在哪里？

### 第 3 阶段：表达力（低严重度）

逐语言的低严重度清单见各语言附录；多数只在某条规则上留痕迹，不影响总体结论。

---

## 6. 本轮已经补齐的部分

> 这一节记录**实测过**的补齐，不是计划。每一条都有回归测试和测试运行输出为证。

| 语言 | 补齐了什么 | 回归测试 | 实测 |
|---|---|---|---|
| Python | 推导式的条件改从 `ast.comprehension.ifs` 读 | `PythonModernSyntaxTest`（3 例） | 无修复时 1 failure + 2 errors；修复后全绿 |
| Python | `match`/`case` 的行号改从 `case.pattern.lineno` 取，并新增 `line_of_case` | 同上 | 同上 |
| Python | import 成为事实，包依赖直接由 import 建边；未使用 import 的判定改由事实驱动，删掉那段死的文本解析器 | `PythonImportDependenciesTest`（5 例） | 无修复时 5 failures；修复后 50 例全绿 |
| Python | 下标访问成为数据访问：容器属性记成访问，容器里的数据记到持有它的类型上 | `PythonSubscriptAccessTest`（3 例） | 无修复时 3 例中 2 例失败；修复后全绿 |
| Python | 同名方法按实参个数区分：调用落到重写的方法上，不再是模型缺口 | `PythonOverloadArityTest`（2 例） | 无修复时 2 例中 2 例失败（调用被丢掉、记成 1 处未解析）；修复后 52 例全绿 |
| Python | 动态属性进模型：`setattr`/`getattr`/`delattr` 的字面量属性名记成实例属性与数据访问 | `PythonDynamicAttributeTest`（4 例） | 无修复时 4 例中 3 例失败；修复后 56 例全绿 |
| Python | 字典式属性进模型：`order.__dict__["total"]` 记成该对象的属性访问（与 `order.total` 同一件事），不再产生 6 条假缺口 | `PythonDictStyleAttributeTest`（4 例） | 回退后 4 例全失败；恢复后 60 例全绿 |
| Python | 未注解的参数不再拿名字当类型：参数类型表保持签名的元数，类型写不出来的那一项是空（名字不是类型） | `PythonParameterTypeTest`（3 例）、`UnknownParameterTypeTest`（3 例） | 回退后 3 例中 2 例失败；实测：三个类仅因同名未注解参数被报成数据泥团（clump_params=3），修复后归零 |
| Python | 未注解的参数由**调用点**定型：调用方交出去的对象说明了参数是什么类型，函数体里对该参数的读因此是对该类型的数据访问 | `PythonGivenParameterTypeTest`（4 例） | 回退后 4 例中 2 例失败；恢复后 73 例全绿 |
| Python | 调用结果的类型由被调用方的声明给出：局部变量 `product = build_product(...)` 在 `build_product` 写着 `-> Product` 时就是 `Product`，读它的字段因此算成对该类型的数据访问（签名先链接、函数体后链接，调用方排在前面也没有关系）；不带接收者的名字只到模块级，两个同名模块级函数就不猜 | `PythonReturnTypeTest`（3 例）、`PythonAmbiguousReturnTypeTest`（3 例） | 回退后 3 例中 2 例失败；同名改为「猜第一个」时另 3 例中 1 例失败；恢复后 66 例全绿 |
| Python | 互相调用的两个变量不再让解析器转圈：守卫贯穿整条链，名字重复就走不动（那一对变量的类型**不知道**，跳过、不猜） | `PythonRecursiveTypeTest`（4 例） | 回退后 4 例全部报错（StackOverflowError / IndexOutOfBounds）；恢复后 79 例全绿 |
| Python | 子类重写父类方法不再算歧义：类自己先查，类没有声明才逐层往基类找；每个对象都有的属性（`__class__` 等）不再算缺口 | `PythonOverrideTest`（2 例） | 回退后 2 例全失败（调用落在空集上、2 处缺口）；恢复后 79 例全绿 |
| Python | `list[X]` 读成标准库容器而不是元素类型：属性不再被定型成元素，容器上的调用不再是缺口；**元素类型不丢**（下标访问仍按元素类型算数据访问） | `PythonBuiltinTypeTest`（3 例） | 回退后 3 例中 2 例失败；恢复后 82 例全绿 |
| Python | 内建异常体系算语言自己的基类，不再报缺口；模块自己声明或 import 了同名则仍算工程类型 | 同上 | 同上 |
| Python | 模块级类型别名顺着找类型：`Alias = Base` 让 `class ThroughAlias(Alias)` 真的继承 `Base`，基类的方法也回来了 | `PythonTypeAliasTest`（2 例） | 回退抽取器后 2 例全失败（基类是缺口、方法调用落空）；恢复后 84 例全绿 |
| Python | 类以该名字持有的方法不再是缺失属性：`self.callback` 读的是绑定方法，类里有这个名字就不是缺口 | `PythonMemberReferenceTest`（1 例） | 回退后样例报出缺口；恢复后 85 例全绿 |
| Python | 调用「持有可调用对象的属性」不再是缺失方法：`self.on_done()` 调的是属性里放着的东西，类里有这个属性就不是缺口；属性被读了，所以**记成一次数据访问** | `PythonCallbackNameTest`（1 例） | 回退后样例报出 1 处未解析；恢复后全绿 |
| Python | 类留给派生类的成员不再是缺口：混入类里的 `self.acquire()` 在派生类里是有成员的；引用照记，但**不画边** | `PythonMixinNameTest`（1 例） | 回退后样例报出 2 处未解析；恢复后全绿 |
| Python | 异常的语言属性不再是缺失属性：`self.args` 来自 `BaseException`，前端知道哪些类是异常的派生类 | `PythonExceptionAttributeTest`（1 例） | 回退后样例报出 1 处未解析；恢复后全绿 |
| Python | `with` 自己开一个块：它的体跑在上下文管理器的守护之下，它就是一层嵌套 | `PythonControlFlowTest`（4 例） | 回退后 4 例全部失败；修复后全绿 |
| Python | `await` 是判定点，事实里的 `async` 标志决定 await 计入协程 | 同上 | 同上 |
| Python | lambda 的体是它自己的可调用体：它的判定点与块不计入持有它的成员的复杂度与嵌套层数，它的调用与访问照记 | 同上 | 同上 |
| Python | 增强赋值加到的类属性就是类的属性：类体里的 `read_count += 1` 与模块里的 `Reader.read_count += 1` | 同上 | 同上 |
| Python | 模块在赋值之外绑定的每个名字都是模块的全局：循环的名字、`with` 的名字、`except` 子句的名字与海象表达式的名字 | `PythonModuleStateTest`（6 例） | 回退后 6 例中 5 例失败（推导式的名字修复前后都不是全局）；修复后全绿 |
| Python | 数据类的字段是它实例的属性，标准库的装饰器生成的构造器是类的成员：抽取器读那个装饰器，类体里带注解的名字成为实例的属性，构造器为每个字段收一个参数，参数的类型取自字段 | `PythonDataClassTest`（4 例） | 无修复时 4 例中 2 例失败 —— 说「字段是实例的属性」与「构造器是成员」的那两例失败，说「普通类保留自己的属性」的那两例仍然通过；修复后全绿。实测（Python 3.15 标准库）：模型里的成员从 65 867 条变成 **65 960** 条，类型的属性从 15 936 条变成 **15 936** 条，属于类的属性从 7 508 条变成 **6 967** 条，全体成员的复杂度从 215 411 变成 **215 597**，引用从 328 356 条变成 **328 412** 条，边从 224 674 条变成 **224 946** 条，发现从 20 509 条变成 **20 566** 条，QDI 从 44 517.20 变成 **44 581.17** |
| Python | 注解提到的每个类型都是持有它的那个成员的依赖：写成字符串的注解被解引号，联合类型与下标指着他提到的每一个类型，类型变量指着它所绑定的那个类型，而 `Self` 指着持有它的那个类 | PythonAnnotationTest（7 例） | 把本轮的修法关掉后 7 例中 1 例失败 —— 说「`Self` 指着持有它的那个类」的那一例失败，其余六例仍然通过；修复后全绿。实测（Python 3.15 标准库）：类型引用从 4 617 条变成 **4 642** 条，引用总数从 328 887 条变成 **328 968** 条，边从 225 296 条变成 **225 331** 条，发现从 20 567 条变成 **20 568** 条，QDI 从 44586.03 变成 **44587.83** |
| Python | 类读却从不写的那个属性是类的属性：它是运行期造出来的 —— 框架的机制、造出这个类的帮手、模型没有持有的基类 —— 而类照样持有它 | PythonReadOnlyAttributeTest（2 例） | 把本轮的修法关掉后 2 例全失败 —— 说「那个属性是类的属性」与说「别的对象的那个属性仍然是缺口」的两例都失败；修复后全绿。实测（Python 3.15 标准库）：缺口从 1 972 条变成 **1 610** 条，类型的属性从 15 936 条变成 **16 016** 条，边从 225 331 条变成 **225 592** 条，发现从 20 568 条变成 **20 566** 条，QDI 从 44587.83 变成 **44585.39** |
| Python | typed dictionary 按它运行期的样子建模：类的字段是它实例的属性，类的基类是语言里那个字典 | `PythonTypedDictTest`（4 例） | 把本轮的修法关掉后 4 例中 1 例失败 —— 说「字典的键是类的属性」的那一例失败，其余三例仍然通过；修复后全绿。实测（Python 3.15 标准库）：缺口从 1 610 条变成 **1 609** 条，引用总数从 328 968 条变成 **328 967** 条，属于类的属性从 6 967 条变成 **6 944** 条，发现从 @@CNFF@@ |
| Python | 体绑定的那个名字是持有这个体的成员的局部变量：它不再去工程里的类里找，于是调用一个类没有的成员不再是缺口，而类确实有的成员也不再被连到够不到它的体上 | `PythonLoopScopeTest`（5 例） | 把本轮的修法关掉后 5 例全失败 —— 说「缺口没了」的两例、说「错边没了」的两例与说「lambda 绑定的名字在作用域里」的那一例都失败；修复后全绿。实测（Python 3.15 标准库）：缺口从 1 609 条变成 **1 574** 条，边从 225 592 条变成 **225 521** 条，引用总数从 328 967 条变成 **328 765** 条，发现从 20 566 条变成 **20 564** 条 |
| Python | 定义绑定的那个名字是持有它的那个体的局部变量：它不再去工程里的类里找，于是体持有的成员不再是缺口，而工程里那个类持有的成员也不再被连到够不到它的体上 | `PythonNestedDefinitionTest`（4 例） | 把本轮的修法关掉后 4 例中有 3 例失败 —— 说「缺口没了」的那例、说「错边没了」的那例与说「体绑定的名字不是模型的引用」的那例都失败；修复后全绿。实测（Python 3.15 标准库）：缺口从 1 574 条变成 **1 210** 条，边从 225 521 条变成 **225 365** 条，引用总数从 328 765 条变成 **327 897** 条，发现从 20 564 条变成 **20 559** 条 |
| Python | 体声明的那个定义是持有它的那个成员的成员：定义的体是它自己的体，它闭包住持有它的那个体绑定的那些名字，它的行属于它 | `PythonNestedMemberTest`（6 例） | 关掉修法：6 例里 5 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：成员从 65 960 变成 **73 616**，引用总数从 327 897 变成 **341 503**，边从 225 365 变成 **233 934**，发现从 20 559 变成 **21 157** |
| Python | 体声明的类是模型里的类型：那个类型的名字带着持有它的成员的名字，而它的名字在声明它的那个体里就代表那个类型 | `PythonLocalClassTest`（9 例） | 关掉修法：9 例里 7 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：类型从 9 220 变成 **15 410**，成员从 73 616 变成 **78 851**，引用总数从 341 503 变成 **362 879**，边从 233 934 变成 **247 864**，发现从 21 157 变成 **23 814** |
| Python | 体声明的类的基类是那个体的名字：同一个体声明的类就是它派生的那个类，而体绑定的名字不是模型里的类型 | `PythonLocalClassTest`（12 例） | 关掉修法：12 例里 1 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 1 762 变成 **1 613**，边从 247 864 变成 **247 869**，引用总数从 362 879 变成 **362 737**，发现从 23 814 变成 **23 791** |
| Python | 调用的接收者只有在方法绑定它的时候才是声明那个方法的类：不绑定接收者的方法把名字「self」留成自由名，而那个名字属于持有这个方法的体 | `PythonFreeReceiverTest`（5 例） | 关掉修法：5 例里 3 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 1 613 变成 **1 582**，边从 247 869 变成 **247 949**，引用总数从 362 737 变成 **362 768**，发现从 23 791 变成 **23 801** |
| Python | 运行期建出来的类与它派生的那些类组装到一起：mixin 的体里调用的那个成员，属于跟这个 mixin 组装到一起的那个类 | `PythonRuntimeClassTest`（4 例） | 关掉修法：4 例里 3 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 1 582 变成 **849**，边从 247 949 变成 **248 826**，引用总数从 362 768 变成 **362 852**，发现仍是 23 801 条 |
| Python | 运行期建出来的类带着跟它组装到一起的那个类的祖先：那个祖先的体里调用的那个成员，属于跟它组装到一起的那个类 | `PythonRuntimeClassTest`（5 例） | 关掉修法：5 例里 3 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 849 变成 **752**，边从 248 826 变成 **248 998**，引用总数从 362 852 变成 **362 868**，发现仍是 23 801 条 |
| Python | 运行期建出来的那个类的基类元组是按槽位读的：可能站在同一个槽位上的那些类不互相组装到一起，而体把同一个名字写下好几遍时每一个值都被读到 | `PythonRuntimeBasesTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口仍是 752 处，边从 248 999 变成 **248 998**，语料里画错的那一条边没了 |
| Python | 语言的数据模型写在对象上的那些元数据不是模型的缺口：解释器写下类的注解、类型参数与弱引用，函数的代码、全局与闭包，以及生成器的代码与帧 | `PythonDataModelAttributeTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 752 变成 **646**，引用总数从 362 868 变成 **362 987**，边从 248 998 变成 **248 989**，发现从 23 801 变成 **23 806** |
| Python | 装饰器复制到它装饰的那个类上的成员就是那个类的成员：被复制的那个成员的体跑在被装饰的那个类上 | `PythonCopiedMemberTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 646 变成 **492**，边从 248 989 变成 **249 118**，引用总数仍是 362 987，发现从 23 806 变成 **23 807** |
| Python | 标准库的机制写在类上的那些元数据就是那个类的元数据：数据类的字段与参数、模式匹配的名字、类型字典的键与 typing 的标记 | `PythonMachineryMetadataTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 492 变成 **470**，边从 249 118 变成 **249 118**，引用总数从 362 987 变成 **363 052**，发现从 23 807 变成 **23 814** |
| Python | 源码拐弯指到的那个类就是工程里的类：另一个类在里面声明出来的那个类，以及在运行期跟一个类组装到一起的那些类的属性 | `PythonIndirectClassTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 470 变成 **438**，边从 249 118 变成 **249 152**，引用总数从 363 052 变成 **363 085**，发现从 23 814 变成 **23 838** |
| Python | 工厂在运行期给建出来的那个类的那些属性属于从它建出来的那个类：那个类去读「self.__import__()」，而从它建出来的那个类在运行期持有那个属性 | `PythonFactoryClassTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 438 变成 **359**，边从 249 152 变成 **248 949**，引用总数从 363 085 变成 **363 124**，发现从 23 838 变成 **23 842** |
| Python | 模块转手交出去的那个名字指得到它点名的成员：一次 star import 绑住它点名的那个模块的每个名字，而那个模块可以自己用一次 import 或用一个值绑住那个名字 | `PythonModuleHandOffTest`（3 例） | 关掉修法：3 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 329 变成 **311**，边仍是 **249 326**，引用总数仍是 **363 566**，发现仍是 **23 875** |
| Python | 模块里被函数体读到的那个函数指得到模型持有的成员：「shlex.quote」读到模块「shlex」的函数「quote」，而接收者的名字指的是模块，不是同名的那个类 | `PythonModuleFunctionReadTest`（3 例） | 关掉修法：3 例中 2 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 311 变成 **304**，边仍是 **249 326**，引用总数从 363 566 变成 **365 809**，发现仍是 **23 875** |
| Python | 点名内建类型的那个基类不是缺口：「class FrozenDict(frozendict)」从 Python 3.15 的一个类型派生，而模型里没有它的类型 | `PythonBuiltinBaseTypeTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 304 变成 **294**，边仍是 **249 326**，引用总数从 365 809 变成 **365 799**，发现仍是 **23 875** |
| Python | 成员体里的 import 绑定的那个基类到达 import 所指名的那个类：在方法体里写「from typing import Protocol」，就把名字「Protocol」绑到模块「typing」的类「Protocol」上，而这个体声明的类可以从那个类派生 | `PythonBodyImportBaseTest`（3 例） | 关掉修法：3 例中有 2 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 294 变成 **287**，边从 249 326 变成 **249 334**，引用总数仍是 **365 799**，发现从 23 875 变成 **23 880** |
| Python | 被同名遮住的属性的类型是 import 绑定的那个类：「from idlelib.undo import UndoDelegator」把名字绑到模块「idlelib.undo」的类上，而模块写下的那个属性持有的是那个类的对象 | `PythonAmbiguousAttributeTypeTest`（3 例） | 关掉修法：3 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 287 变成 **257**，边从 249 334 变成 **249 565**，引用总数从 365 799 变成 **366 119**，发现从 23 880 变成 **23 879** |
| Python | 体声明的那个类到达它声明的类的体：「build」的体声明了类「Product」，而「Product」的构造器写下「Product.ready = False」—— 类的成员的体闭包在持有它的那些体所绑定的名字上 | `PythonBodyBindingTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 257 变成 **240**，边从 249 565 变成 **250 786**，引用总数从 366 119 变成 **367 582**，发现仍是 **23 879** |
| Python | 体声明的类型别名是那个类的属性：类的体里写「type Alias = dict」就把名字「Alias」绑上，而类持有它 | `PythonTypeAliasMemberTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 240 变成 **231**，边从 250 786 变成 **250 793**，引用总数从 367 582 变成 **367 585**，发现仍是 **23 879** |
| Python | 成员交还的东西就是它的体交还的东西：「return self」交还的是声明它的那个类的对象，而对调用结果的读就是那个对象上的读；调用点给参数的类型是猜测，而读一个猜测的类型并不持有的属性不再是缺口；partial 持有它包着的那个函数 | `PythonReturnValueTest`（2 例）、`PythonPartialTest`（1 例）、`PythonGuessedParameterTest`（1 例） | 关掉修法：4 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 231 变成 **227**，边从 250 793 变成 **253 234**，引用总数从 367 585 变成 **372 167**，类型引用从 13 652 变成 **15 025**，发现从 23 879 变成 **23 902** |
| Python | 模块绑给 partial 的那个名字不是工程里的类：「spawn_asyncio_repl = partial(spawn_repl, ...)」把名字绑到库里的一个 partial 上，而对 partial 的调用就是对它包着的那个函数的调用 | `PythonPartialCallTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 227 变成 **216**，边从 253 234 变成 **253 243**，引用总数从 372 167 变成 **372 170**，发现仍是 **23 902** |
| Python | 类用映射写下的那些槽是类的属性：「__slots__ = {'power': 'measured in kilowatts'}」声明属性「power」，并持有它的文档字符串 | `PythonSlotsMappingTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 216 变成 **214**，边从 253 243 变成 **253 246**，引用总数从 372 170 变成 **372 171**，属性从 20 252 变成 **20 258**，发现从 23 902 变成 **23 904** |
| Python | 建出来的对象身上的方法是那次调用所建的类的方法：「DocTestRunner(verbose=False).run(test)」调的是类「DocTestRunner」的方法「run」 | `PythonBuiltCallTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 214 变成 **211**，边从 253 246 变成 **253 397**，引用总数从 372 171 变成 **372 373**，类型引用从 15 025 变成 **15 074**，发现从 23 904 变成 **23 906** |
| Python | 调用点给参数的类型会传到它转手交出去的那个参数：「setup(opener)」让参数「opener」持有持有者的类型，「mock.add_parent(opener)」又让参数「parent」持有同一个类型 | `PythonGivenParameterTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口仍是 **211** 处，而一处新缺口也没有，边从 253 397 变成 **253 470**，引用总数从 372 373 变成 **372 605**，属性从 20 258 变成 **20 260**，发现从 23 906 变成 **23 910**，分析耗时从 441 秒变成 525 秒 |
| Python | 成员把参数交给接收者的属性：「self.parent = parent」让属性「parent」持有参数的类型，而穿过那个属性的写 ——「self.parent.calls = []」—— 落在那个属性所持有的类型上 | `PythonHeldAttributeTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 211 变成 **202**，而一处新缺口也没有，边从 253 470 变成 **253 660**，引用总数从 372 605 变成 **372 856**，类型引用从 15 074 变成 **15 222**，属性从 20 260 变成 **20 261**，发现从 23 910 变成 **23 911**，分析耗时从 525 秒变成 508 秒 |

| Python | 指向工程里某个模块的那个名字点名的就是那个模块里的类：「ET.Element」是模块「xml.etree.ElementTree」里的类「Element」，而这个名字可以是声明了 global 的函数体绑到模块上的 | `PythonModuleAliasTest`（3 例） | 关掉修法：3 例都失败；打开修法：全绿；在 Python 3.15 标准库上实测：缺口从 359 变成 **329**，边从 248 949 变成 **249 326**，引用总数从 363 124 变成 **363 566**，发现从 23 842 变成 **23 875** |
| Java | 嵌套类型的成员进入解引用这一遍 | `JavaModernSyntaxTest`（4 例） | 无修复时 4 failures；修复后全绿 |
| Java | 构造器体进入解引用 | 同上 | 同上 |
| Java | `new X()` 记成对构造器的调用 + 对被创建类型的依赖 | 同上 | 同上 |
| Java | 局部变量的声明类型记成类型引用 | 同上 | 同上 |
| Java | switch **表达式**的每个 arm 算一个决策点；模式 switch 的守卫也算 | 同上 | 同上 |
| Java | `try` 不再被当成决策点，与《度量口径》的成文口径一致 | 现有测试全绿（样本里没有 try/catch，数值不受影响） | 25 例全绿 |
| Java | 符号求解器的源根补齐：每个包路径的根目录都加进求解器，多模块布局下的类型引用不再算缺口 | `JavaPackageLayoutTest`（3 例） | 回退后 31 例中 2 failures；恢复后 31 例全绿 |
| C++ | `try` 不再被当成决策点（catch 仍是），与成文口径及其余五种语言一致 | `CxxDecisionTest`（3 例，新夹具覆盖 try/catch、switch、三元与短路） | 无修复时 4 ≠ 5；修复后全绿 |
| C++ | 语言取自解析时实际用的 `-x` 标志，`.h` 头文件不再是 C | `CxxFeaturesTest`（5 例） | 无修复时 5 failures；修复后 58 例全绿 |
| C++ | 枚举常量成为所属枚举的 public 属性，读它是数据访问 | 同上 | 同上 |
| C++ | 静态数据成员成为该类型的静态属性 | 同上 | 同上 |
| C++ | 匿名聚合体不再建模，其成员归到最近的具名外层类型 | 同上 | 同上 |
| TypeScript / JavaScript | 重载集保留**有实现**的那一份，签名并入其中 | `TypeScriptOverloadTest`（5 例）、`TypeScriptPrivateFieldTest`（3 例）、`JavaScriptPrivateFieldTest`（3 例） | 无修复时 11 例中 9 例失败；修复后 81 例全绿 |
| TypeScript / JavaScript | 私有 `#` 字段成为属性，读写都是访问边 | 同上 | 同上 |
| TypeScript / JavaScript | JavaScript 的类成员记为公开（`#` 开头的私有字段仍是私有），文件作用域的声明仍记为包级：`NPA` 不再恒为 0 | `JavaScriptVisibilityTest`（5 例） | 回退后 5 例中 3 例失败（`NPA` 期望 3、实际 0）；恢复后 112 例全绿 |
| Java | 匿名类的字段不再是假缺口：符号求解器给不出匿名类的名字，就把包住它的类型报成声明者，前端在外层类型里找不到这个名字，于是报成缺口 | `JavaAnonymousClassTest`（2 例） | 回退后样例报出 2 处未解析；恢复后全绿 |
| TypeScript / JavaScript | getter/setter 保留原名，读落到 getter、写落到 setter，调用边恢复（与 ArkTS 是同一处缺陷） | `TypeScriptAccessorTest`（4 例） | 回退后 89 例中 5 failures + 1 error；恢复后 89 例全绿 |
| TypeScript / JavaScript | 消息链把非调用的属性访问也算进链长 | `TypeScriptChainTest`（2 例） | 回退后 89 例中 2 failures；恢复后全绿 |
| TypeScript / JavaScript / ArkTS | 「是否导出」成为模型事实（契约 v4）：`export` 修饰符与文件末尾的 `export { Name }` 语句都进模型，度量 `IS_EXPORTED` 成立，JavaScript 的 `UNDERUTILIZED_INTERFACE` 不再是死规则 | `JavaScriptUnderutilizedInterfaceTest`（3 例）、`ExportStatementTest`（2 例）、`ArkTSExportStatementTest`（1 例） | 回退后 3 例中 2 例失败；恢复后全绿 |
| TypeScript / ArkTS | 没有 import 的工程内类型**按声明位置**接上：类型检查器知道符号声明在哪个文件，模型不靠名字猜（两个「脚本」文件共享全局作用域） | `TypeScriptScriptScopeTest`（3 例）、`ArkTSScriptScopeTest`（1 例） | 实测：类型在模型里、参数类型指向它、REFER 边画出来 |
| TypeScript / JavaScript | 泛型类型实参全部进入 REFER（`Box<Order>` 同时耦合到两个类型） | `TypeScriptGenericTest`（2 例） | 回退后 89 例中 2 failures；恢复后全绿 |
| ArkTS | 解析诊断被逐文件报告（文件名 + 行号），坏文件不进模型、也不拖垮整轮分析 | `ArkTSBrokenFileTest`（3 例） | 无修复时 3 例中 2 例失败；修复后 49 例全绿 |
| ArkTS | getter/setter 保留原名，读落到 getter、写落到 setter，调用边恢复 | `ArkTSAccessorTest`（4 例） | 无修复时 4 failures；修复后全绿 |
| ArkTS | 消息链把非调用的属性访问也算进链长 | `ArkTSChainTest`（2 例） | 无修复时 2 failures；修复后全绿 |
| ArkTS | 泛型类型实参全部进入 REFER（`Box<Order>` 同时耦合到两个类型） | `ArkTSGenericTest`（2 例） | 无修复时 2 failures；修复后全绿 |
| ArkTS | ArkUI 装饰器白名单补上 `ComponentV2`、`Local`、`Event`、`Monitor`，不再打出伪告警 | `ArkTSComponentV2Test`（3 例） | 回退白名单后 3 例中 2 例失败；恢复后 50 例全绿 |
| Go | `&T{}` / `new(T)` 构造出的局部变量有了类型，字段读与方法调用都落到位 | `GoLocalTypeTest`（4 例） | 无修复时 4 例中 3 例失败；修复后 60 例全绿 |
| Go | 结构体嵌入的方法被提升，调用落到**声明该方法**的那个类型上 | `GoEmbeddingTest`（5 例） | 无修复时 5 例中 2 例失败；修复后全绿 |
| Go | 隐式满足接口被记成 INHERIT 关系（与 Java 的 `implements` 同一种关系） | `GoInterfaceSatisfactionTest`（4 例） | 无修复时 4 failures；修复后全绿 |
| Go | 全局访问改从语法树取名字，注释与字符串里的名字不再算读 | `GoGlobalMentionTest`（3 例） | 无修复时 3 例中 2 例失败；修复后全绿 |
| Go | import 成为包依赖边（SAP_BREAKER / UNSTABLE_DEPENDENCIES 的依据） | `GoImportTest`（2 例） | 无修复时 2 failures；修复后全绿 |
| Go | `TRADITION_BREAKER` 收窄到接口：一个实现了接口却没有自己方法的具体类型不是传统破坏者 | `GoRulesTest`（判据断言） | 判据由 `noi >= 1 and nnew == 0` 改为 `is_interface == 1 and noi >= 1 and nnew == 0` |
| Go | 调用结果类型向前端点传播：`a.M().Field` 与 `r := f(); r.Field` 都能到达结果的字段，被嵌入提升的方法跟到声明它的类型 | `GoChainTypeTest`（3 例） | 回退后 70 例中 2 failures；恢复后 70 例全绿 |
| Kotlin | 运算符重载与中缀调用进入调用图（`a + b` 落到声明的 `operator fun`） | `KotlinOperatorTest`（3 例） | 无修复时 3 例中 2 例失败；修复后 68 例全绿 |
| Kotlin | lambda 体里的外部数据访问被记成 ACCESS | `KotlinLambdaAccessTest`（3 例） | 无修复时 3 failures；修复后全绿 |
| Kotlin | `init` 块、属性初始化器与委托属性进入解引用 | `KotlinConstructionTest`（3 例） | 无修复时 3 failures；修复后全绿 |
| Kotlin | 枚举条目只作为常量，不再被注册成类型 | `KotlinEnumTest`（4 例） | 无修复时 4 例中 1 例失败；修复后全绿 |
| Kotlin | sealed 类是抽象，且没有隐式构造器 | `KotlinSealedClassTest`（3 例） | 无修复时 3 例中 2 例失败；修复后全绿 |
| Kotlin | 带 `init` 块的类，构造器的 LOC 不再是整个类 | `KotlinConstructorLocTest`（2 例） | 无修复时 2 failures；修复后全绿 |
| Kotlin | 类体属性的隐式访问器被合成（与主构造器组件一致） | `KotlinPropertyAccessorTest`（2 例） | 无修复时 2 failures；修复后全绿 |
| Kotlin | 类型别名以 `ALIAS` 这个种类注册成模型里的类型，别名指向的那个类型的边也记下来了 | `KotlinTypeAliasTest`（3 例） | 无修复时 2 failures + 1 error；修复后全绿 |
| core（影响全部九种语言） | 新增 `NOO_SUPERCLASS` 指标；`TRADITION_BREAKER` 只算**父类**的覆盖，接口实现不再算「继承行为」 | `JavaTraditionBreakerTest`（3 例） | 回退判据后 1 failure（`Polite` 被误报）；恢复后 28 例全绿 |
| core（影响全部九种语言） | 缺口的**说法**统一到 core 的一处：理由由引用的**种类**决定（`GapReason`：类型 / 属性 / 成员 / 父类型各一句），前端只报「种类、位置、名字」，同一处缺口在九种语言里读起来是同一句话 | `GapReasonTest`（3 例） | 回退后 3 例中 2 例失败；恢复后全绿 |
| TypeScript / JavaScript | CommonJS 这门语言的写法被读了：`require` 的调用就是对它所指模块的一次 import，`module.exports` 与 `exports.Name` 是文件交出名字的方式（所以它交出的类型是**已暴露**的），`import x = require(...)` 是一次 import，`require` 绑定而没人用的名字是未使用的 import，再导出是对 barrel 背后模块的一次 import | `TypeScriptCommonJsTest`（7 例） | 无修复时 7 例中 3 例失败；修复后全绿。真实工程实测（一个 npm 库，109 个文件）：已暴露的类型从 **0** 个变成工程所持 82 个里的 **78** 个，「未被充分利用的接口」从 0 条涨到 **59** 条，工程的发现从 **202** 条变成 **261** 条；工程其余判据一条没动 |
| TypeScript / JavaScript | 交出函数的模块把它记成所属那个包的成员，而一个类留给派生类的成员，在读它的那个类里也找得到 | `JavaScriptReachedMemberTest`（2 例） | 无修复时 2 例全失败；修复后全绿。真实工程实测（一个 npm 库，109 个文件）：未解析的引用从 **14** 条降到 **1** 条（剩下那一条是源码本身的缺口），模型的完整度从 **0.9927** 升到 **0.9995**；边从 1 350 条变成 **1 384** 条，发现从 261 条变成 **262** 条，QDI 从 537.54 变成 **539.49** |
| TypeScript / JavaScript | 没人递过来的接收者也能解析：参数的类型取自它上面被调用的那些成员，而候选只有这个文件能叫得出的那些类型 | `JavaScriptReceiverInferenceTest`（4 例） | 无修复时 4 例中 2 例失败 —— 说「接收者找得到」的那两例失败，说「接收者不猜」的那两例仍然通过；修复后全绿。审计的 shapes 程序在 JavaScript 上读到 2 次外部调用（原先是 0），JavaScript 那一列在 20 个度量上与 Java 那一列一致 |
| ArkTS | ArkUI DSL 的 builder 调用进模型：前端认得 builder 的名字，调用其中之一就是写树那个包的一个自由函数，工程的名字压过框架的名字 | `ArkTSBuilderTest`（4 例） | 回退修复后：样例里 47 个引用变回 41、44 条边变回 39，builder 的调用既不是边也不是缺口；恢复后：引用 47、边 44，全套测试全绿 |
| Java | 方法引用是一次调用：`Type::method` 被解析，记成对它所指成员的调用，而声明该成员的类型是持有它的那个成员的依赖；构造器引用（`Type::new`）通过被构造的类型解析 | `JavaConstructsTest`（8 例） | 回退后 8 例中 7 例失败；恢复后全绿 |
| Java | record 的紧凑构造器就是一个构造器：它以 record 的组件为参数注册，其方法体被解引用 | 同上 | 同上 |
| Java | 初始化块自成一体的成员：static 块与实例块都注册，其方法体被解引用 | 同上 | 同上 |
| Java | `instanceof` 的模式与 switch arm 的模式都是依赖：模式把值收窄到的那个类型是一次引用 | 同上 | 同上 |
| Java | try 块的资源由这个块关闭：源码从不写出来的那次关闭，是对资源类型 `close()` 的调用 | 同上 | 同上 |
| Java | 模式 switch 的守卫自成一个决策 —— 审计表的那一行过期了，代码从复杂度访问器写出来那天起就在数它 | 同上 | 这一例在两种状态下都通过：守卫在本轮之前就已被计数，过期的是审计表的那一行 |
| Java | 成员身份带着参数的类型：同名的同元数方法是两个自成一体的成员，指到其中一个的调用落在那个成员上 | `JavaOverloadIdentityTest`（5 例） | 回退后：5 例全部失败；恢复后全绿。在 JDK 25 的 `java.util` 语料上：名字撞车的成员从 **538** 个（286 个名字）变成 **0** 个 |
| Java | 一次调用落到哪个重载，由实参的类型决定，而不是由符号求解器看候选的顺序决定：求解器报成歧义的调用由前端解出来，调用图不再随运行漂移 | 同上 | 同一语料连测三次：引用（77 927）、发现（2 871）与 QDI（6 734.94）每次都一样；49 310 条边里仍有 3 条不同，是那些实参同时适配多个重载的调用 |
| Java | 前端的解析器读它所知道的最新那个 Java，于是一个不写变量名的文件 ——「for (int _ : values)」—— 是工程的里的文件，而不是一个连同它写下的每一个类型一起丢失的文件 | `JavaUnnamedVariableTest`（1 例） | 关掉修法：该例失败；打开修法：全绿；在 JDK 25 的 `java.util` 上实测：缺口从 **496** 变成 **0**，模型完整度从 99.36% 变成 **100%**，边从 49 310 变成 **50 440**，引用总数从 77 927 变成 **77 892**，代码行数从 101 268 变成 **102 036**，发现从 2 871 变成 **2 885**，QDI 从 6 734.94 变成 **6 784.44** |
| TypeScript / JavaScript | 可选链是一个决策点：链到一个可能不在的接收者上，就是自己开了一条路径，与 `??` 运算符一样 | `TypeScriptOptionalChainTest`（4 例） | 无修复时 4 例中 2 例失败 —— 说「可选链开一条路径」的那两例失败，说「一直在的接收者不开路径」的那两例仍然通过；修复后全绿 |
| ArkTS | 可选链是一个决策点：链到一个可能不在的接收者上，就是自己开了一条路径，与 `??` 运算符一样 | `ArkTSOptionalChainTest`（2 例） | 无修复时 2 例中 1 例失败 —— 说「可选链开一条路径」的那一例失败，说「一直在的接收者不开路径」的那一例仍然通过；修复后全绿 |
| ArkTS | 解构绑定的是好几个名字，每一个都是文件作用域里的一个名字：前端遍历绑定模式，用编译器给出的类型注册每个被绑定的名字，于是读那些名字的成员够得着它们 | `ArkTSDestructuringTest`（4 例） | 无修复时 4 例中 3 例失败 —— 说「名字被绑定了」的那三例失败，说「解构本身不开路径」的那一例仍然通过；修复后全绿。真实工程实测（rxjs，251 个 TypeScript 文件，由 ArkTS 的前端读）：全局引用从 **72** 条变成 **86** 条，边从 1 957 条变成 **1 971** 条，发现仍是 **120** 条，QDI 从 252.68 变成 **253.66**；全体成员的复杂度从 1 585 变成 **1 648**（35 个成员动了） |
| TypeScript / JavaScript | 解构绑定的是好几个名字，每一个都是文件作用域里的一个名字：前端遍历绑定模式，用编译器给出的类型注册每个被绑定的名字，于是读那些名字的成员够得着它们 | `TypeScriptDestructuringTest`（5 例） | 无修复时 5 例中 4 例失败 —— 说「名字被绑定了」的那四例失败，说「解构本身不开路径」的那一例仍然通过；修复后全绿。真实工程实测（一个 npm 库，109 个文件）：全局引用从 **117** 条变成 **118** 条，边从 1 384 条变成 **1 385** 条，发现从 266 条变成 **268** 条，QDI 从 560.03 变成 **564.17** |
| C/C++ | C 里类型的名字带着挡在它前面的关键字：「struct point」说的就是那个叫「point」的结构，而前端在找那个类型之前先把关键字从名字上取下来，于是引用结构的引用找得到它写下的那个类型 | `CxxStructTypeTest`（3 例） | 关掉修法：3 例中有 2 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **3 466** 变成 **1 383**，类型引用从 2 911 里 2 493 未解析变成 **3 149 里 410**，边从 3 983 变成 **5 204**，引用总数从 10 569 变成 **10 807**，模型完整度从 67.21% 变成 **87.20%**，分析耗时从 280 秒变成 296 秒 |
| C/C++ | 编译单元不再是一次调用的归属，于是对文件里那个函数的调用是按函数的名字本身去找的，而且被数了下来：C 工程的调用图进了模型 | `CxxFreeFunctionCallTest`（3 例） | 关掉修法：3 例全部失败；打开修法：全绿。在 musl 的 C 库上实测：调用引用从 29 里一个都没找到变成 **5 900 里 5 511**，边从 5 204 变成 **8 981**，其中调用关系从 0 变成 **3 777**，引用总数从 10 807 变成 **16 678**，模型完整度从 87.20% 变成 **89.55%**，分析耗时从 296 秒变成 301 秒 |
| C/C++ | C 里类型的名字，写下来的那个名字可能是另一个类型：「Point」站的是「struct point」，而前端是按那个名字所代表的类型去找的，于是返回那个名字的成员返回的是它写下的那个类型 | `CxxTypedefTest`（2 例） | 关掉修法：2 例全部失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **1 631** 变成 **1 437**，类型引用从 3 037 里 298 未解析变成 **2 897 里 104**，引用总数从 16 566 变成 **16 426**，模型完整度从 90.15% 变成 **91.25%**，边仍是 **8 981**，发现仍是 **1 466**，QDI 仍是 **2 868.61**，分析耗时从 283 秒变成 301 秒 |
| C/C++ | 模型是两趟建起来的：每一个类型与每一个成员先注册下来，引用随后才连上去，于是被它指名的声明还没被读进来时读到的引用也一样找得到，模型不再依赖文件的顺序 | `CxxHeaderFieldTest`（3 例） | 关掉修法：3 例中有 1 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **1 437** 变成 **527**，属性访问从 6 521 里 944 未解析变成 **6 521 里 211**，调用从 5 900 里 389 未解析变成 **5 900 里 212**，模型完整度从 91.25% 变成 **96.79%**，边从 8 981 变成 **9 340**，发现从 1 466 变成 **1 478**，QDI 从 2 868.61 变成 **2 903.79**，分析耗时从 301 秒变成 291 秒 |
| C/C++ | 编译器自己给的名字不是工程里的名字：对一个名字以「__builtin_」开头的函数的调用是调进编译器里的，而没有任何文件声明的类型是语言或编译器的类型，工程的文件谁也装不下它 | `CxxCompilerBuiltinTest`（3 例） | 关掉修法：3 例中有 2 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **527** 变成 **275**，类型引用从 2 897 里 104 未解析变成 **2 793 里 0**，调用从 5 900 里 212 未解析变成 **5 752 里 64**，引用总数从 16 426 变成 **16 174**，模型完整度从 96.79% 变成 **98.30%**，边仍是 **9 340**，发现仍是 **1 478**，QDI 仍是 **2 903.79**，分析耗时从 291 秒变成 288 秒 |
| C/C++ | 没有名字的聚合体是按它所在的位置命名的，而不按构建走到那个文件的路径，于是同一个聚合体在模型里是一个类型，而它装的成员就是引用找着的那些成员 | `CxxAggregateNameTest`（3 例） | 关掉修法：3 例中有 2 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **275** 变成 **216**，属性访问从 6 521 里 211 未解析变成 **6 521 里 152**，模型的类型从 845 变成 **821**，边从 9 340 变成 **9 378**，引用总数仍是 **16 174**，模型完整度从 98.30% 变成 **98.66%**，发现从 1 478 变成 **1 475**，QDI 从 2 903.79 变成 **2 897.53**，分析耗时从 288 秒变成 292 秒 |
| C/C++ | 由工程之外的库声明的成员是那个库的成员，而不是模型里的缺口，因为声明它的文件不是工程的那些文件之一 | `CxxExternalMemberTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **216** 变成 **151**，属性访问从 6 521 里 152 未解析变成 **6 456 里 87**，引用总数从 16 174 变成 **16 109**，模型完整度从 98.66% 变成 **99.06%**，而模型的类型、边、发现与 QDI 都不动 |
| C/C++ | 读一个局部变量是读函数的状态，而不是读一个类型的属性，因为函数的名字不是类型的名字 | `CxxLocalVariableTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **151** 变成 **68**，属性访问从 6 456 里 87 未解析变成 **6 373 里 4**，引用总数从 16 109 变成 **16 026**，模型完整度从 99.06% 变成 **99.58%**，而模型的类型、边、发现与 QDI 都不动 |
| C/C++ | 经由指针的调用不点工程的任何成员，因为被调用者是一个变量、一个参数，或一个持有函数指针的成员 | `CxxFunctionPointerCallTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **68** 变成 **4**，调用从 5 752 里 64 未解析变成 **5 688 里 0**，引用总数从 16 026 变成 **15 962**，边从 9 378 变成 **9 372**，模型完整度从 99.58% 变成 **99.97%**，而模型的类型、发现与 QDI 都不动 |
| C/C++ | 属性的属主是声明它的那个类型，而声明的位置是它所在的文件与行，文件只有一种写法 | `CxxRenamedDeclarationTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **4** 变成 **0**，属性访问从 6 373 里 6 369 解析变成 **6 373 里 6 373**，模型完整度从 99.97% 变成 **100%**，边从 9 372 变成 **9 374**，QDI 从 2 897.53 变成 **2 898.33**，而模型的类型、引用、发现与暴露状态都不动 |
| Rust | 函数的类型参数与实现的类型参数被声明，`use` 声明绑定的名字与写着工程并不持有的模块的类型都不是缺口，而对类型参数的实现，其成员属于实现它们的模块 | `RustOutsideTypeTest`（2 例） | 关掉修法：2 例中有 1 例失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：缺口从 **50 608** 变成 **46 635**，模型完整度从 14.25% 变成 **16.34%**，类型引用从 52 030 变成 **47 922**，边从 6 756 变成 **7 053**，发现从 1 343 变成 **1 341**，QDI 从 2 988.73 变成 **2 942.80**，而模型的方法从 5 388 变成 **5 413**，自由函数多了 71 个 |
| Rust | 写着工程自己的路径够得着工程的类型：`crate`、`self` 与 `super` 指的是工程的一个模块，`use` 声明把一个名字绑到一条路径上，模型顺着这条绑定走到持有那个类型的模块 | `RustCratePathTest`（2 例） | 关掉修法：2 例全败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **7 053** 变成 **7 348**，被解析的类型引用从 **1 454** 变成 **1 598**，被解析的调用从 **5 198** 变成 **5 327**，模型的成员从 **7 297** 变成 **7 327**，引用总数从 **55 745** 变成 **57 893**，缺口从 **46 635** 变成 **48 468**（模型现在看得见它原先丢掉的那些引用，而握不住的是类型别名），模型完整度从 16.34% 变成 **16.28%**，发现从 1 341 变成 **1 342**，QDI 从 2942.8 变成 **2961.62** |
| Rust | 类型别名是工程的类型：它声明的名字被模型持有，它所代表的类型是别名的一条依赖，而类型是别名的值也就是它所代表的那个类型的值 | `RustTypeAliasTest`（4 例） | 关掉修法：4 例全败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **7 348** 变成 **8 438**，被解析的类型引用从 **1 598** 变成 **10 929**，被解析的调用从 **5 327** 变成 **5 741**，模型的成员从 **7 327** 变成 **7 362**，引用总数从 **57 893** 变成 **58 729**，模型的类型从 **711** 变成 **2 871**，缺口从 **48 468** 变成 **39 535**，模型完整度从 16.28% 变成 **32.68%**，发现从 1 342 变成 **1 409**，QDI 从 2961.62 变成 **3259.09** |
| Rust | 外层模块的名字在内层模块里是可见的：名字的查找顺着持有它的模块往上走，而一个 `use` 声明绑定的名字由最近绑定它的那个模块绑定 | `RustScopeTest`（1 例） | 关掉修法：该例失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **8 438** 变成 **9 322**，被解析的类型引用从 **10 929** 变成 **47 112**，被解析的调用从 **5 741** 变成 **5 674**，模型的成员从 **7 362** 变成 **7 370**，引用总数从 **58 729** 变成 **59 007**，缺口从 **39 535** 变成 **3 692**，模型完整度从 32.68% 变成 **93.74%**，发现从 1 409 变成 **1 420**，QDI 从 3259.09 变成 **3279.57** |
| Rust | 宏块持有那个模块的声明，通配交出它所指模块的名字：宏调用的体用语言的文法读出来，通配的重导出把它所指模块的名字绑定在持有它的那个模块里 | `RustGlobTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **9 322** 变成 **23 444**，被解析的类型引用从 **47 112** 变成 **64 211**，被解析的调用从 **5 674** 变成 **7 844**，模型的成员从 **7 370** 变成 **8 522**，引用总数从 **59 007** 变成 **79 180**，缺口从 **3 692** 变成 **501**，模型完整度从 93.74% 变成 **99.37%**，发现从 1 420 变成 **4 942**，QDI 从 3279.57 变成 **9011.59** |
| Rust | `use` 声明绑定一个名字，而那个名字指的是它所代表的东西：只有一段的路径指的是名字所在作用域里的东西，绑定的链一直跟到链尾，名字所指的路径被写成绝对路径 | `RustBindingTest`（3 例） | 关掉修法：3 例都失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **23 444** 变成 **23 444**，被解析的类型引用从 **64 211** 变成 **64 243**，被解析的调用从 **7 844** 变成 **7 844**，模型的成员从 **8 522** 变成 **8 522**，引用总数从 **79 180** 变成 **79 104**，缺口从 **501** 变成 **395**，模型完整度从 99.37% 变成 **99.5%**，发现从 4 942 变成 **4 942**，QDI 从 9011.59 变成 **9008.1** |
| Rust | 宏可以在调用的体里写自己的标记，带着参数列表写出来的类型由站在列表前面的那一部分命名 | `RustMarkerTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **23 444** 变成 **24 679**，被解析的类型引用从 **64 243** 变成 **64 583**，被解析的调用从 **7 844** 变成 **8 088**，模型的成员从 **8 522** 变成 **8 692**，引用总数从 **79 104** 变成 **80 202**，缺口从 **395** 变成 **103**，模型完整度从 99.5% 变成 **99.87%**，发现从 4 942 变成 **4 998**，QDI 从 9008.1 变成 **9154.72** |
| Rust | 写在函数体里的声明是持有那个函数的模块的声明：体里声明的结构是那个模块的类型，体里的 `use` 声明绑定的名字绑定在那个模块里 | `RustLocalTest`（2 例） | 关掉修法：2 例都失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：边从 **24 679** 变成 **24 748**，被解析的类型引用从 **64 583** 变成 **64 703**，被解析的调用从 **8 088** 变成 **8 088**，模型的成员从 **8 692** 变成 **8 692**，引用总数从 **80 202** 变成 **80 311**，缺口从 **103** 变成 **92**，模型完整度从 99.87% 变成 **99.89%**，发现从 4 998 变成 **5 021**，QDI 从 9154.72 变成 **9178.95** |
| Rust | 承诺带着它写出来的那个模块，而模块的绑定决定一个名字的来处：模块绑定到另一个 crate 的名字就是那个 crate 的名字，而不是工程里的一个类型 | `RustPromiseTest`（1 例）与 `RustBoundTest`（1 例） | 关掉修法：2 例都失败；打开修法：全绿。在 Rust 注册表上实测（18 个 crate，544 个文件）：类型引用的总数从 **64 762** 变成 **64 753**，被解析的类型引用从 **64 703** 变成 **64 703**，被解析的调用从 **8 088** 变成 **8 088**，边从 **24 748** 变成 **24 748**，模型的成员从 **8 692** 变成 **8 692**，引用总数从 **80 311** 变成 **80 302**，缺口从 **92** 变成 **83**，模型完整度从 99.89% 变成 **99.9%**，发现从 5 021 变成 **5 021**，QDI 从 9178.95 变成 **9178.95** |
| C/C++ | C 里类型的名字带着挡在它前面的限定符：「_Complex double」说的就是那个叫「double」的类型，而前端在找那个类型之前先把限定符从名字上取下来，于是引用复数的引用找得到它写下的那个类型 | `CxxComplexTypeTest`（1 例） | 关掉修法：该例失败；打开修法：全绿。在 musl 的 C 库上实测：缺口从 **1 743** 变成 **1 631**，类型引用从 3 149 里 410 未解析变成 **3 037 里 298**，引用总数从 16 678 变成 **16 566**，模型完整度从 89.55% 变成 **90.15%**，边仍是 **8 981**，发现仍是 **1 466**，QDI 仍是 **2 868.61**，分析耗时从 301 秒变成 283 秒 |


Java 样本的引用数因此从 TYPE 106 / FIELD 68 / CALL 79 变成 **TYPE 111 / FIELD 72 / CALL 83**，
逐条可解释：构造器体多出 4 条属性访问（`GodClass` 3 条、`Money` 1 条），
`new Money(...)` 三处与 `new OrderProcessor()` 一处共 4 次创建算成调用，
类型引用多了 5 条（`Money` 3 + `OrderProcessor` 1 + 局部变量 `processor` 1）。

### 6.1 一条规则判据的收窄：`TRADITION_BREAKER`

Java 自分析时 `TRADITION_BREAKER` 从 3 条涨到 **106 条**。逐条核查后的结论是：
**106 条里有 102 条是「实现 `MetricCalculator` 接口」的嵌套类**。

两件事叠在一起：

1. **模型变细是真的**。嵌套类型的 `extends`/`implements` 现在被正确解引用了
   （第 0 阶段的修复带来的结果），INHERIT 边从 16 条涨到 133 条 —— 这部分是正信号。
2. **规则口径太宽**。接口只带契约、不带实现，一个「实现了接口且没写别的」的类型
   并没有继承任何行为，但旧判据 `noo >= 1 and nnew == 0` 会把它算成「传统破坏者」。
   任何正常的接口实现都会命中，规则因此几乎没有信号。

所以给 core 加了一个指标 `NOO_SUPERCLASS`（只数**父类**的覆盖，`NOO` 本身按文献
保持不变），并把七种语言的判据改成 `noo_superclass >= 1 and nnew == 0`。
收窄之后，同一次自分析里这条规则命中 **3 条**：`com.example.tradition.Echo`（回归测试
自己的夹具）、`JavaScriptFrontend` 与 `TypeScriptFrontend` —— 三条都是真正的类继承。
Go 保留《度量口径》§10 偏差 13 里已经写明的 `is_interface == 1 and noi >= 1 and nnew == 0`
（Go 的「传统破坏者」是「只转发了别的接口的接口」）。

---
