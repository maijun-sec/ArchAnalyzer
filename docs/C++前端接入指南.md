# C/C++ 前端实现记录（arch-analyzer-cxx） / C/C++ Frontend Implementation Notes (arch-analyzer-cxx)

> 中文在前，英文在后。文中所有数字都取自代码与实测报告，不取自记忆。
> Chinese first, English after. Every number in this document comes from the code and from measured reports.

---

# 第一部分 · 中文

> 这份文档记录 **已经落地并跑通** 的实现，包括实测出来的 libclang ABI 结论。
> 与 Java 前端**完全平级**：只做「源码 → FAMIX 中间模型」的投影，
> 度量、判定、质量全部复用 core，一行判定逻辑都没有重复实现。

---

## 1. 契约

`@java
public interface SourceFrontend {
    String languageId();               // "cxx"
    String displayName();              // "C/C++ (libclang)"
    SystemModel parse(ParseRequest request);
    default List<Rule> defaultRules(); // 该语言自带的规则集
}
`@

`defaultRules()` 是后加的：每个前端模块自带一份规则 YAML，CLI 默认加载前端的那一份，
因此 **C++ 用 C++ 的判据、Java 用 Java 的判据**，而度量与判定引擎始终是同一套。

| 字段 | Java 前端 | C/C++ 前端 |
|---|---|---|
| `sourceRoots` | 源码根目录 | 源码根目录 |
| `classpath` | jar / class 目录 | 头文件搜索路径（`-I`） |
| `compileDatabase` | null | `compile_commands.json` 的路径 |
| `moduleDescriptor` | null | CMake/Make 目标名 |
| `excludes` | 排除片段 | 排除片段 |

**硬约束（已遵守）**：前端只引用 core 的 `model` / `frontend` / `detection`（规则加载），
**不引用** `metrics` / `quality`。前端不做任何判定，只把语言事实翻译成模型事实。

---

## 2. 模块骨架（实际文件）

`@
arch-analyzer-cxx/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/io/archanalyzer/cxx/
    │   │   ├── ClangFrontend.java     # SourceFrontend 实现：遍历 → 模型投影 → 边解析
    │   │   ├── ClangLibrary.java      # libclang 动态库的四级查找
    │   │   ├── LibClang.java          # FFM 绑定（本仓库最难的一块，见第 3 节）
    │   │   ├── CursorKind.java        # CXCursorKind 编号表（实测）
    │   │   ├── CxxModelBuilder.java   # 游标 → 中间模型投影
    │   │   └── CompileDatabase.java   # compile_commands.json 读取与参数清洗
    │   └── resources/
    │       ├── rules/cxx-flaws.yml    # 26 条 C++ 判据
    │       └── META-INF/services/io.archanalyzer.core.frontend.SourceFrontend
    └── test/
        ├── java/io/archanalyzer/cxx/
        │   ├── CxxFrontendTest.java                 # 前端模型
        │   ├── CxxAnalysisTest.java                 # 端到端：模型 → 度量 → 缺陷
        │   ├── CxxMultiFileTest.java                # 跨 TU 归并 / 自由函数 / 五类边
        │   ├── CxxRulesTest.java                    # 规则集可求值性
        │   └── CrossLanguageConsistencyTest.java    # 与 Java 前端逐项对数
        └── resources/
            ├── project/legacy.cpp                   # C++ 样例工程
            ├── sample/hello.cpp                     # 最小解析样例（CxxFrontendTest 的输入）
            ├── multi/                               # 跨文件样例（头 + 两个源文件）
            │   ├── include/shapes.h
            │   └── src/{shapes.cpp,main.cpp}
            └── cross/{Sample.java,Sample.cpp}       # 跨语言等价样例
`@

---

## 3. libclang 接入：为什么用 FFM 而不是 JNA

原计划是 JNA。**实测否掉了** —— JNA 在 MSVC x64 上的结构体返回与回调约定不可靠
（做了 6 组实验：结构体返回被破坏、visitor 回调不触发）。
最终改用 **JDK 22+ 的 `java.lang.foreign`（FFM）**：它按平台 ABI 精确描述调用约定，
结构体按值传/按值返由运行时处理，不需要手工猜。

`@powershell
maven.compiler.release = 22      # FFM 在 22 才是 final API
`@

### 3.1 结构体布局（实测）

| 结构 | 字段 | 字节 |
|---|---|---|
| `CXCursor` | kind(4)+xdata(4) + data[3] | 32（4 个 word） |
| `CXType` | kind(4)+pad + data[2] | 24（3 个 word） |
| `CXString` | data + private_flags | 16（2 个 word） |
| `CXSourceLocation` | ptr_data[2] + int_data | 24（3 个 word） |
| `CXSourceRange` | ptr_data[2] + int_data | 24（3 个 word） |

FFM 要求结构体成员对齐一致，而 `ValueLayout.ADDRESS` 是无界的、不能作成员，
所以**所有成员一律用 `ValueLayout.JAVA_LONG`（8 字节 word）描述**，读的时候再解码。

### 3.2 FFM 使用上的几个硬事实（踩过的坑）

| 事实 | 结论 |
|---|---|
| 结构体**按值传参**（>8 字节）在 x64 上就是「传指针」 | FFM 传指针即可 |
| 结构体**按值返回** | 用 FFM 的 sret：handle 类型会多出第一个 `SegmentAllocator` 参数 → 必须 `invokeWithArguments(arena, args...)` |
| `ValueLayout.ADDRESS.varHandle()` 的坐标是**字节偏移** | 参数数组改用 `JAVA_LONG` 序列，`set(JAVA_LONG, i*8, addr)` |
| `invokeExact(Object[])` 对 handle 类型要求精确 | 句柄参数类型不匹配会抛 `WrongMethodTypeException`，改用 `invokeWithArguments` |
| `MemorySegment.ofAddress(addr).toArray(...)` 读 C 字符串 | 零长度 segment → 返回空数组；必须 `reinterpret(1MB)` 后逐字节读 |
| **游标只能在 visitor 回调内使用** | 回调结束后 libclang 会释放/复用游标，回调外使用直接崩 JVM |
| 指针的读取 | 用 `JAVA_LONG` 读地址，不要用 `ADDRESS` varHandle 取小偏移 |

### 3.3 本 DLL 的 ABI 偏差：CXDiagnostic 是指针，不是结构体

上游头文件把 `CXDiagnostic` 定义成 `{void* ptr_data[2]; unsigned int int_data}`（24 字节）。
**本仓库内置的 libclang 18.1.1（win_amd64）却按 8 字节指针传递。** 按结构体绑定会怎样？

1. FFM 认为要 sret，于是多传了一个隐藏指针 → **实参整体右移一位**；
2. 原生函数把 `CXTranslationUnit` 读成了那个隐藏指针；
3. 它在「假的 TU」里读 `diagnostics` 向量 → 读到全零 → 判定为空 → 返回全零结构体；
4. 随后 `clang_getDiagnosticSeverity` 拿到空指针解引用 → **进程级 access violation**。

实测判定过程（用「预填 0xAA 的返回缓冲区」做探针）：

- 缓冲区**没有被写入** → 说明原生函数根本没有用它约定的 sret 通道；
- 把返回类型改成 8 字节后，拿到 `0x1c8b056f020`，回传给 `clang_getDiagnosticSeverity`
  得到 `severity = 3`，`clang_getDiagnosticSpelling` 得到
  `use of undeclared identifier 'undefinedCall'` —— 完全正确。

**解决方案**：`LibClang` 内置**运行期能力探测** —— 首次读诊断时，先按「结构体」约定调用一次
（缓冲区预填 0xAA，且背后留 8 KB 零区，避免原生函数越界读）：

- 缓冲区被写入 → 该构建遵循上游头文件 → 走结构体通道；
- 缓冲区未被写入 → 该构建用指针 → 走指针通道。

两种通道都能正确读出 severity / message / **file** / line / column，**换任何 libclang 版本都不用改代码**。

诊断带着**它自己所在的那个文件**（用 `clang_getPresumedLocation` 读，与游标所在文件同一套办法）：
头文件里的错误是在解析包含它的 .cpp 时被报出来的，报的是**头文件**，不是被解析的那个文件 ——
行号与列号本来就属于头文件。诊断落在哪个文件由解析器说了算，前端不再替它改写。

### 3.4 不能用的接口（本 DLL 上必崩）

| 接口 | 现象 | 规避 |
|---|---|---|
| `clang_getFileName` | libclang 内部 access violation | 改用 **`clang_getPresumedLocation`** 拿游标所在文件的路径（`CXString` 的输出缓冲区是 **16 字节**，不是 8） |
| `clang_getFileContents` | 同上 | 文件内容直接用 Java NIO 读 |
| `clang_getDiagnostic`（按结构体绑定） | 参数错位 → 崩溃 | 见 3.3 的运行期探测 |
| `clang_getTypeKind` | **不存在于导出表** | 类型 kind 就是 `CXType` 的第一个 word |
| `clang_getSpellingLineNumber` | **不存在于导出表** | 行号用 `clang_getExpansionLocation` |

> 教训：绑定前**先核对 PE 导出表**，不要凭记忆写符号名。
> 本仓库的导出表快照在 `build/libclang-exports.txt`（408 个符号）。

### 3.5 游标 kind 用编号，不用拼写

`clang_getCursorKindSpelling` 对基类说明符返回的是 **"C++ base class specifier"** 而不是
`CXXBaseSpecifier`，而且 `CXXForRangeStmt` / `CXXConversion` 与旧版名字也不一致。
拼写不是稳定标识符，所以 `CursorKind.java` 存的是**实测编号**：

| 编号 | 含义 | 编号 | 含义 |
|---|---|---|---|
| 2 | StructDecl | 21 | CXXMethod |
| 3 | UnionDecl | 22 | Namespace |
| 4 | ClassDecl | 24 | CXXConstructor |
| 5 | EnumDecl | 25 | CXXDestructor |
| 6 | FieldDecl | 26 | CXXConversion |
| 8 | FunctionDecl | 31 | ClassTemplate |
| 27 | **TemplateTypeParameter** | 30 | **FunctionTemplate** |
| 28 | **NonTypeTemplateParameter** | 32 | **ClassTemplatePartialSpecialization** |
| 9 | VarDecl | 39 | CXXAccessSpecifier |
| 10 | ParmDecl | 43 | TypeRef |
| 101 | DeclRefExpr | 44 | **CXXBaseSpecifier** |
| 102 | MemberRefExpr | 103 | CallExpr |
| 114 | BinaryOperator | 116 | ConditionalOperator |
| 202 | CompoundStmt | 203 | CaseStmt |
| 204 | DefaultStmt | 205 | IfStmt |
| 206 | SwitchStmt | 207 | WhileStmt |
| 208 | DoStmt | 209 | ForStmt |
| 223 | CXXCatchStmt | 224 | CXXTryStmt |
| 225 | CXXForRangeStmt | 350 | TranslationUnit |

> 注：这套编号与上游头文件的编号**并不一致**（上游 ClassDecl=1、StructDecl=2…，
> 实测 StructDecl=2、ClassDecl=4）。因此**必须以本机实测为准**，换 libclang 版本要重跑
> kind 探针。绑定里已经不再依赖任何 kind 拼写。

---

## 4. compile_commands.json

`CompileDatabase` 的处理：

1. **优先 `arguments` 数组**，没有才回退 `command` 字符串按 shell 规则切词；
2. 去掉 `-c` / `-o <file>` / `-MF <file>` / `-MD` 等与「只解析」无关的开关；
3. **按文件去重**（同一个头文件可能在多个 TU 里出现）；
4. 文件不在数据库里 → 回退到按扩展名的默认 flag（`.c` → `-xc -std=c11`，
   其余 → `-xc++ -std=c++17`）；
5. **相对路径按编译数据库所在目录解析**（`file` 与 `directory` 都是），
   源文件参数写成相对路径时也能被认出来并从编译参数里剔除。

---

## 5. AST → 中间模型映射

| 游标 kind（编号） | 核心模型 | 说明 |
|---|---|---|
| Namespace(22) | `PackageNode(Kind.NAMESPACE)` | FQN 用 `::` |
| ClassDecl(4) / StructDecl(2) / UnionDecl(3) / EnumDecl(5) / ClassTemplate(31) | `TypeNode` | `TypeKind.CLASS/STRUCT/UNION/ENUM` |
| CXXMethod(21) / CXXConstructor(24) / CXXDestructor(25) / CXXConversion(26) / FunctionDecl(8) | `BehaviouralNode` | 构造函数 `isConstructor=true` |
| FieldDecl(6) | `StructuralNode` | `isStatic` 记录静态成员 |
| VarDecl(9)（命名空间/文件作用域） | `StructuralNode` | 全局变量 |
| ParmDecl(10) | 记进 `BehaviouralNode.parameterTypes()` | NPARAM / DATA_CLUMPS 的输入 |
| CXXBaseSpecifier(44) | `INHERIT` 边 | 基类名取「去掉 class/struct 关键字的类型名」 |
| MemberRefExpr(102) | `ACCESS` 边 | 字段读 |
| CallExpr(103) | `CALL` 边 | 函数调用 |
| BinaryOperator(114) | 圈复杂度 | 仅 `&&` / `||` 计数 |

FQN 规则：**用 `::` 连接，不带前导 `::`**（例如 `legacy::Record`、
`legacy::Processor::run(6)`）。方法名后缀带参数个数，与 Java 侧一致。

> **类内声明与类外定义合并**：`void Processor::stepOne() {...}` 与类内的声明是同一个 FQN，
> 取跨度最大者（通常是类外定义）作为实体，访问权限取首个非零值。
> 游标身份用复合键 `kind|spelling|start|end|data[0]` ——
> 只用 `data[0]` 会冲突，因为一个函数体内所有语句的 `data[0]` 都指向同一个函数节点。

### 5.1 两阶段建模：为什么必须先登记全部类型

C/C++ 的一个翻译单元会看到被 `#include` 的头文件。同一个类因此被多个 TU 各报告一次。
早期实现把每个 TU 独立建成模型，后果有两个：

- 同一个类型被登记多次 → 按「类」计数的度量虚高；
- 后登记的覆盖先登记的 → 头文件里的**声明**（1 行）把源文件里的**定义**（3 行）顶掉，
  `build/multi` 样例的 LOC 从 20 行掉到 5 行。

现在的做法是**两阶段建模**：

| 阶段 | 处理对象 | 目的 |
|---|---|---|
| 1. `registerTypes` | **所有** TU 的全部类型游标（含被 include 的头文件） | 先确定「谁是谁」 |
| 2. `registerMembers` | **只有主文件**的游标 | 成员只在它真正被写下的地方登记一次 |

第 1 阶段让跨文件的 owner 可解析：`void Processor::stepOne()` 的定义在 .cpp，
类在 .h，类型若没先登记，这个定义就找不到主人。
第 2 阶段保证成员不被重复登记：头文件里的声明在「解析头文件本身」时登记一次，
源文件里的定义在「解析源文件」时登记一次 —— 两者 FQN 相同，由 core 的合并规则收敛成一个。

### 5.2 合并规则：取大者，不取并集

同一实体的多份报告如何收敛，是跨语言一致性的关键。
**规则：尺寸取大者，事实取并集，签名整组替换。**

| 字段 | 规则 | 理由 |
|---|---|---|
| `loc` / `nloc` / `cyclomaticComplexity` | 取 max | 声明与定义不重叠，大的那份才是真实体量 |
| `sourceLineHashes`（NLOC 与重复代码的输入） | **取更长的一份** | 取并集会把「声明 1 行 + 定义 3 行」算成 4 行，NLOC 比 LOC 还大 |
| `parameterTypes` | **整组替换**（保留更长的一份） | 取并集会让 `Circle::Circle(1)` 的参数个数变成 2 |
| `accessesOwnData` / `calledMethods` / `referencedTypes` | 取并集 | 事实的累积 |

> 这三条曾经各是一个真 bug：NLOC 比 LOC 大、构造函数的元数翻倍、重复代码率虚高。
> 回归保护见 `CxxMultiFileTest`。

### 5.3 五类边：ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS

模型的边不只是「调用」。每一类边都是某一族度量的证据：

| 边 | 何时产生 | 谁在消费 |
|---|---|---|
| `ACCESS` | 读写了另一个类型的字段 | ATFD / FDP / LAA |
| `CALL` | 调用了某个成员 | FANIN / FANOUT / CALLERS |
| `REFER` | 在签名、字段类型、局部变量里**提到了某个类型** | CBO / 类型级耦合 |
| `INHERIT` | 继承 | DIT / NDD / HIT |

C++ 侧的 `REFER` 边有三个来源：

1. `TypeRef(43)` 游标：局部变量与参数的类型引用；
2. 函数的返回类型（`clang_getCursorResultType`）；
3. 字段的类型（记进 `StructuralNode.typeFqn`）。

**调用边必须按「名字 + 元数」匹配。** C++ 允许重载，只用名字定位不到被调用的那一个；
本模型的方法名带元数（`Shape::area(0)`），因此前端额外抓取了被调用声明的参数个数
（`clang_Cursor_getNumArguments`），拼出同样的 FQN 才能连上。
兜底时按限定名唯一匹配，并记在目标的真实 FQN 上 ——
这样 `CALLERS`（散弹式修改）才找得到调用者。

> 同一个坑在 Java 侧也踩过：`ResolvedMethodDeclaration.getQualifiedName()` 不带元数，
> 于是 Java 的调用边恒为 0，`CALLERS` 指标形同虚设。现已两处都按元数匹配。

### 5.4 不属于任何类型的代码

C/C++ 有大量代码不属于任何类：自由函数、命名空间里的函数、全局变量。
它们必须有一个容器，否则会从度量、规则与报告里整体消失。

| 实体 | 容器 | 理由 |
|---|---|---|
| 自由函数 / 命名空间函数 | `PackageNode.members()` | 它属于文件或命名空间，不属于类型 |
| 全局变量 | `PackageNode.fields()` | 同上 |

包是唯一能承载它们的容器。core 侧相应地把「方法作用域」的实体集合扩展为
「类型的成员 + 包的自由函数」，金字塔多出一个 `freeFunctions` 计数，
系统级度量多出 `SYS_FREE_FUNCTIONS` 与 `SYS_GLOBALS`。

---

## 6. 度量口径（与 Java 前端严格对齐）

| 概念 | Java | C/C++ |
|---|---|---|
| 圈复杂度 | 1 + if/for/foreach/while/do/catch/try/三元 + switch 的**标签数** + `&&`/`||` | 1 + if/for/range-for/while/do/catch/try/三元 + **每个 case/default** + `&&`/`||` |
| 嵌套深度 | 控制结构层数（catch 算 try 的同一层） | 同左（**不把 CompoundStmt 计入**） |
| LOC | 成员首行到末行 | 同左 |
| NLOC | 成员范围内**带代码的行数**（去空行与注释） | 同左（实现下沉为 core 的 `SourceLines.countCodeLines`） |
| NPARAM | 参数类型列表长度 | 同左 |
| 归属判定 | provider == 宿主类型 或 provider 是其祖先 | 同左 |

> 嵌套深度最初把 `CompoundStmt` 也算一层，导致同样 4 层 if 在 C++ 侧算成 10、
> Java 侧算成 4。**跨语言一致性测试就是为了钉死这类口径漂移**。

---

## 7. C++ 规则集与 Java 的差异

`rules/cxx-flaws.yml` 共 **26 条**（与 Java 的 26 条一一对应，判据按语言调整）：

| 规则 | Java 判据 | C++ 判据 | 原因 |
|---|---|---|---|
| `DATA_CLASS` | `noa>=3 && nom_acc>=4 && nom_nonacc<=2` | `noa>=3 && nom_nonacc<=2 && wmc_sub<=3` | C++ 的属性通常是公开的，所以判据取的是 inFusion 表述里「大量 public 属性」那一支；访问器现在是认的（只读写本类一个字段且不做其他事的成员） |
| `UNDERUTILIZED_INTERFACE` | `is_interface==1 && fanin==0` | `is_abstract==1 && fanin==0 && nom>=1` | C++ 没有 interface，看抽象类 |
| 其余 23 条 | 同名同判据 | 同 | Lanza 判据与语言无关 |

架构层另外产出 `CYCLIC_DEPENDENCIES`（结构判定，不走规则），
因此工具可检出的**缺陷种类共 26 种**，超过 inFusion 的 24 种。

---

## 8. 已知限制

本轮修正、并用回归测试固定下来的语义（因此不再算限制）：**语言取自实际用于解析的 `-x` 标志**
（`.h` 头文件不再被当作 C，头文件里成员的可见性因此正确）；**枚举常量是所属枚举的 public 属性**，
读它是数据访问；**静态数据成员是该类型的静态属性**；**没有名字的匿名聚合体不建模**，
其成员归到最近的具名外层类型（此前落到包级，变成「全局变量」）；
**`try` 块不计判定点**（`catch` 计，与《度量口径》的成文口径一致）。

1. **模板按声明建模**：模板类是一个类型，模板函数是成员，成员模板挂它所在的类型，
   可变参数模板也是成员；**显式特化**（`template <> class Box<bool>`）**另立一个类型**，
   名字带上实参（`Box<bool>`），不与被特化的模板塌成一个；**隐式实例化**
   （`Box<int> b;`）只是引用那个模板，不另立类型。
   **模板参数是形式参数，不是工程内的类型**，指名它的引用**不算缺口**
   （此前每个 `T` 都被记成未解析的类型引用，含模板的工程完整度会被打到 0%）。
   **模板体在两处可见**：头文件**单独作为翻译单元解析**时，libclang 的游标树直接给出
   模式（pattern）成员体里的语句；模板只在**使用处**被隐式实例化时，那一遍解析只给出
   模式的成员声明。**前端因此做第二遍解析**：把工程自己写下的显式实例化、
   连同代码里用到的实参，补到文件末尾再解析一遍，模板体就回来了，
   模板内部的语句、状态读写与调用都进模型，**模板内的度量不再偏小**。
   第二遍解析**不会把已经看见的模板体弄丢**：两遍的游标数比较，游标多的那遍留下。
   补出来的实例化若与源码里的显式特化冲突，那一遍解析会被丢弃，模型退回第一遍的结果。
   **模板是 class 还是 struct 分得清**（`clang_getTemplateCursorKind` 给出模式声明的 kind）；
   **实例化本身的成员不在模型里** —— 它只是个壳，代码就是模式的代码。
2. **宏展开**后的形态按 FQN 归并。
3. 本机 **AppLocker 阻止运行下载的 EXE**，所以 `clang -Xclang -ast-dump=json`
   这条路走不通（这也是选择 libclang 的原因之一）。
4. **工程外的类型不进模型**。判据是**声明该类型的文件在不在工程里**：游标带着它所在文件的路径
   （`clang_getPresumedLocation`），声明在工程目录之外的类型在采集阶段就被跳过：
   不登记类型、不建继承边、不计引用。工程 = 源码根目录 **+ 编译数据库所在目录**。
   标准库与通过 `-I` 引入的第三方头文件都在工程之外，因此派生自标准库基类的类
   **不产生模型缺口**（含别名基类与模板基类）。`std::` 前缀规则保留为并行判据与兜底。
5. **`compile_commands.json` 现在接受相对路径**：相对路径按**编译数据库所在目录**解析，
   源文件参数也能被认出来并从编译参数里剔除（此前按进程 CWD 解析，剔不掉 →
   libclang 把源文件当成编译参数 → 解析失败：0 类型 / 0 引用）。
   `-I` 与路径连写（`-ID:/path`）与分离写法现在结果一致。
6. **头文件里的成员只在「解析该头文件本身」时登记**。
   两阶段建模的第 2 阶段只处理主文件的游标：被 include 的头文件只用来确定类型身份，
   它的声明不登记为成员。因此若头文件不在扫描根下，它里面的纯声明
   （有声明无定义）不会出现在模型中；定义仍在 .cpp 里，代码量是准的。
   **头文件按「包含它的翻译单元」的编译参数解析**：编译数据库只登记 .cpp 这样的翻译单元，
   头文件不在其中；此前头文件按扩展名给默认参数（`-xc++ -std=c++17`）解析，
   **编译数据库里的 include 路径与宏因此丢失**，标准库头文件找不到
   （`'string' file not found`），那一遍解析降级，模板体、状态读写与调用全部消失。
   **现在前端先把编译数据库里登记的翻译单元解析一遍**，用 `clang_getInclusions`
   取出每个翻译单元包含了哪些文件，**再把头文件按包含它的那个翻译单元的编译参数解析**
   （include 路径、目标、宏都跟着走；语言显式补 `-xc++`，因为编译器按扩展名把 `.h` 当 C）。
   实测（含标准库的真实工程）：修好后 **0 条 clang 错误**，`Item::add` 的复杂度 2、规模 8 行、
   体内对 `Item::combine` 的调用与对 `Item#value_`/`Item#weight_` 的状态读全部进模型；
   修好前同一工程的头文件解析降级，复杂度塌成 1、规模 1 行、状态读 0 条。
7. **游标所在文件的路径靠 `clang_getPresumedLocation`**。`clang_getFileName` 在本 DLL 上必崩，
   但 `clang_getPresumedLocation` 能给出同一个名字（注意 `CXString` 的输出缓冲区是 16 字节）。
   声明类型的文件取自**规范类型**的声明，因此别名指向的文件也算。
8. **真实标准库的解析耗时**：本机 CLion 自带 MinGW GCC 15.2.0 的完整 libstdc++。
   修复前，一个只 `#include <exception>` 的单文件工程建模**超过 280 秒仍未完成**
   （`g++ -fsyntax-only` 同一文件只要 0 秒 —— 慢的是前端的 FFI 采集，不是 libclang 解析）；
   修复后**同样的文件 1 秒完成**。原因是采集阶段不再遍历标准库的整棵游标子树。
   真实 STL 下模型里不再有 libstdc++ 内部命名空间的类型（见第 4 条）：实测 33 个类型降到 1 个。
9. **lambda 不是成员**，闭包没有自己的游标：它的分支被算在宿主成员上，它的访问与调用也按行区间归属。
   **复杂度按行区间统计，而不是按游标子树**，所以方法里的局部类或嵌套 lambda 被数两遍
   （内层成员一次、外层成员一次）。Java 前端是走树的。
10. **`friend` 不可见**：友元函数不是成员，但它读的私有字段算成**别人的**数据 ——
    ATFD/FDP/LAA 偏大，FEATURE_ENVY 与 INTENSIVE_COUPLING 因此误报。
11. **宏与预处理分支不可见**：前端没有宏游标，宏生成的代码归属到展开点，宏自身的 LOC 不计；
    `#ifdef` 未选中的那一侧不在 LOC/NLOC 与复杂度里 —— 工具报的是**一种编译配置**的复杂度。
12. **间接调用（函数指针）**：被调者是变量、owner 未知，既不算已解析也不算缺口，RFC 偏大。
13. **virtual / override / final 未建模**：NOC 按名字加元数算，同元数的**隐藏**方法会被算成重写。
14. **嵌套在类型里的类型拿到的是目录包**，而不是外层类型的包（CE、CA、IF 因此偏差）。
15. **C 的 `typedef struct {…} Foo;`**：名字为空的记录被跳过，该类型的一切度量都没有。
16. **默认按 C++17 解析**：concepts、modules、协程需要 `-std=c++20`，或一份写明它的编译数据库。

---

## 9. 运行

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      '<jackson/snakeyaml 等依赖>'
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-cxx\src\test\resources\project --lang cxx -o build\report-cxx.json
`@

libclang 的查找顺序（四级）：
`archanalyzer.libclang` 系统属性 → `ARCHANALYZER_LIBCLANG` 环境变量 →
从当前目录向上找 `tools/libclang/` → 裸文件名交给系统加载器。

> `--enable-native-access=ALL-UNNAMED`：JDK 24+ 对 FFM 的受限方法会告警，
> 加上它就没有告警了。

---

## 10. 验收结果

| 项 | 状态 | 证据 |
|---|---|---|
| `frontends` 能列出 `cxx` | ✅ | SPI 注册文件 |
| 解析真实 C++ 工程，模型非空 | ✅ | `legacy.cpp` → 4 类型 / 2 包 / 19 方法 |
| 缺陷可检出且数值可手算复核 | ✅ | 检出 5 条：过深嵌套、数据类、过长参数列表、通用性、传统破坏者，每条带 trace |
| 与 Java 前端同一算法数值一致 | ✅ | `CrossLanguageConsistencyTest`：复杂度/LOC/NLOC/嵌套/参数/属性/类型权重逐项相等 |
| 每个度量至少一个手算样例 | ✅ | `ExtendedMetricsTest`（10 个用例，覆盖 30 个新度量） |
| 规则集可求值 | ✅ | `CxxRulesTest`：25 条规则的条件与严重度带全部可求值 |
| 端到端 | ✅ | `CxxAnalysisTest`：模型 → 100 个度量 → 缺陷 → QDI |
| 跨 TU 归并 | ✅ | `CxxMultiFileTest`：头文件声明与源文件定义收敛成一个成员（LOC 取定义，不取并集） |
| 自由函数与全局变量入模 | ✅ | `CxxMultiFileTest`：`total(2)`、`main(0)` 进入模型与度量，金字塔 freeFunctions=2 |
| 五类边齐全 | ✅ | `CxxMultiFileTest` + 报告 `relations` 小节：ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS |
| 模型完整度真实 | ✅ | 20 处类型引用全部解析，0 未解析；标准库类型不计入未解析 |
| 系统级度量 | ✅ | 15 个 `SYS_*` 指标（规模、复杂度、抽象度、重复率、依赖边） |
| HTML 报告 | ✅ | `HtmlReportWriter`：自包含单页，样式/脚本/数据内联，可下钻到阈值 |

`CrossLanguageConsistencyTest` 用同一段代码的 Java 版与 C++ 版
（`src/test/resources/cross/Sample.java` 与 `Sample.cpp`），
逐项断言复杂度、长度、代码行数、嵌套深度、参数个数、属性个数、类型权重相等。
**这个测试在开发中真的抓到过一个 bug**：Java 前端从未登记参数类型，
导致 Java 侧的「过长参数列表」与「数据泥团」规则永远不会触发。

---

# Part Two · English

> This document records the implementation that **has landed and runs end to end**, including the libclang ABI conclusions measured on this machine.
> It sits on **exactly the same level as the Java frontend**: it only performs the projection "source → FAMIX intermediate model";
> metrics, detection and quality all reuse core, and not a single line of detection logic is implemented twice.

---

## 1. The contract

`@java
public interface SourceFrontend {
    String languageId();               // "cxx"
    String displayName();              // "C/C++ (libclang)"
    SystemModel parse(ParseRequest request);
    default List<Rule> defaultRules(); // 该语言自带的规则集
}
`@

`defaultRules()` was added later: every frontend module carries its own rules YAML and the CLI loads the frontend's own one by default, so **C++ uses the C++ criteria and Java uses the Java criteria**, while the metrics and detection engine stays the same single set in every case.

| Field | Java frontend | C/C++ frontend |
|---|---|---|
| `sourceRoots` | source root directories | source root directories |
| `classpath` | jar / class directories | header search path (`-I`) |
| `compileDatabase` | null | the path of `compile_commands.json` |
| `moduleDescriptor` | null | the CMake/Make target name |
| `excludes` | exclusion fragments | exclusion fragments |

**Hard constraints (already respected)**: the frontend only references core's `model` / `frontend` / `detection` (rule loading) and **does not reference** `metrics` / `quality`. The frontend performs no detection at all; it only translates language facts into model facts.

---

## 2. Module skeleton (actual files)

`@
arch-analyzer-cxx/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/io/archanalyzer/cxx/
    │   │   ├── ClangFrontend.java     # SourceFrontend 实现：遍历 → 模型投影 → 边解析
    │   │   ├── ClangLibrary.java      # libclang 动态库的四级查找
    │   │   ├── LibClang.java          # FFM 绑定（本仓库最难的一块，见第 3 节）
    │   │   ├── CursorKind.java        # CXCursorKind 编号表（实测）
    │   │   ├── CxxModelBuilder.java   # 游标 → 中间模型投影
    │   │   └── CompileDatabase.java   # compile_commands.json 读取与参数清洗
    │   └── resources/
    │       ├── rules/cxx-flaws.yml    # 26 条 C++ 判据
    │       └── META-INF/services/io.archanalyzer.core.frontend.SourceFrontend
    └── test/
        ├── java/io/archanalyzer/cxx/
        │   ├── CxxFrontendTest.java                 # 前端模型
        │   ├── CxxAnalysisTest.java                 # 端到端：模型 → 度量 → 缺陷
        │   ├── CxxMultiFileTest.java                # 跨 TU 归并 / 自由函数 / 五类边
        │   ├── CxxRulesTest.java                    # 规则集可求值性
        │   └── CrossLanguageConsistencyTest.java    # 与 Java 前端逐项对数
        └── resources/
            ├── project/legacy.cpp                   # C++ 样例工程
            ├── sample/hello.cpp                     # 最小解析样例（CxxFrontendTest 的输入）
            ├── multi/                               # 跨文件样例（头 + 两个源文件）
            │   ├── include/shapes.h
            │   └── src/{shapes.cpp,main.cpp}
            └── cross/{Sample.java,Sample.cpp}       # 跨语言等价样例
`@

---

## 3. libclang integration: why FFM and not JNA

JNA was the original plan. **Measurement killed it** — JNA's struct return and callback conventions are unreliable on MSVC x64
(6 experiments were run: struct returns got corrupted, visitor callbacks never fired).
In the end we switched to **`java.lang.foreign` of JDK 22+ (FFM)**: it describes the calling conventions precisely according to the platform ABI,
and structs passed by value and returned by value are handled by the runtime, so nothing has to be guessed by hand.

`@powershell
maven.compiler.release = 22      # FFM 在 22 才是 final API
`@

### 3.1 Struct layouts (measured)

| Struct | Fields | Bytes |
|---|---|---|
| `CXCursor` | kind(4)+xdata(4) + data[3] | 32 (4 words) |
| `CXType` | kind(4)+pad + data[2] | 24 (3 words) |
| `CXString` | data + private_flags | 16 (2 words) |
| `CXSourceLocation` | ptr_data[2] + int_data | 24 (3 words) |
| `CXSourceRange` | ptr_data[2] + int_data | 24 (3 words) |

FFM requires the alignment of the struct members to be consistent, and `ValueLayout.ADDRESS` is unbounded and cannot be used as a member,
so **every member is described with `ValueLayout.JAVA_LONG` (8-byte word)** and is decoded when it is read.

### 3.2 A few hard facts about using FFM (the pitfalls we hit)

| Fact | Conclusion |
|---|---|
| A struct **passed by value** (>8 bytes) is really "pass a pointer" on x64 | passing a pointer is enough for FFM |
| A struct **returned by value** | use FFM's sret: a handle type gets a first `SegmentAllocator` parameter → `invokeWithArguments(arena, args...)` is mandatory |
| The coordinates of `ValueLayout.ADDRESS.varHandle()` are **byte offsets** | the argument array switches to a `JAVA_LONG` sequence, `set(JAVA_LONG, i*8, addr)` |
| `invokeExact(Object[])` demands exact types for handle types | a mismatched handle argument type throws `WrongMethodTypeException`, use `invokeWithArguments` instead |
| `MemorySegment.ofAddress(addr).toArray(...)` reads a C string | a zero-length segment → returns an empty array; `reinterpret(1MB)` is required and the bytes are then read one by one |
| **A cursor may only be used inside the visitor callback** | once the callback returns libclang frees/reuses the cursor; using it outside the callback crashes the JVM |
| Reading a pointer | read the address with `JAVA_LONG`; do not use an `ADDRESS` varHandle for a small offset |

### 3.3 The ABI deviation of this DLL: CXDiagnostic is a pointer, not a struct

The upstream header defines `CXDiagnostic` as `{void* ptr_data[2]; unsigned int int_data}` (24 bytes).
**The libclang 18.1.1 (win_amd64) bundled in this repository passes it as an 8-byte pointer instead.** What happens if it is bound as a struct?

1. FFM thinks an sret is required, so it passes one extra hidden pointer → **every actual argument shifts one slot to the right**;
2. the native function reads the hidden pointer as the `CXTranslationUnit`;
3. it reads the `diagnostics` vector in the "fake TU" → reads all zeros → decides it is empty → returns an all-zero struct;
4. then `clang_getDiagnosticSeverity` dereferences a null pointer → **a process-level access violation**.

The measured decision process (using a "return buffer pre-filled with 0xAA" as the probe):

- the buffer **was not written** → the native function never used the sret channel it had agreed on;
- after changing the return type to 8 bytes we get `0x1c8b056f020`; handing it back to `clang_getDiagnosticSeverity`
  yields `severity = 3`, and `clang_getDiagnosticSpelling` yields
  `use of undeclared identifier 'undefinedCall'` —— completely correct.

**Solution**: `LibClang` has a built-in **runtime capability probe** —— the first time the diagnostics are read, it calls once following the "struct" convention
(the buffer is pre-filled with 0xAA and has an 8 KB zero region behind it so that the native function cannot read out of bounds):

- the buffer is written → this build follows the upstream header → take the struct channel;
- the buffer is not written → this build uses a pointer → take the pointer channel.

Both channels read severity / message / **file** / line / column correctly, and **switching to any libclang version requires no code change**.

A diagnostic carries **the file it stands in** (read with `clang_getPresumedLocation`, the same way as the file of a cursor):
the error of a header is reported when the .cpp that includes it is parsed, and it names **the header** and not the file that was parsed ——
the line and the column belong to the header. Which file a diagnostic stands in is the parser's word, and the frontend does not rewrite it.

### 3.4 Interfaces that cannot be used (they crash on this DLL)

| Interface | Symptom | Workaround |
|---|---|---|
| `clang_getFileName` | access violation inside libclang | use **`clang_getPresumedLocation`** to get the path of the file the cursor stands in (the output buffer of `CXString` is **16 bytes**, not 8) |
| `clang_getFileContents` | same | read the file contents directly with Java NIO |
| `clang_getDiagnostic` (bound as a struct) | the arguments shift out of place → crash | see the runtime probe of 3.3 |
| `clang_getTypeKind` | **not present in the export table** | the type kind is simply the first word of `CXType` |
| `clang_getSpellingLineNumber` | **not present in the export table** | use `clang_getExpansionLocation` for the line number |

> Lesson: **check the PE export table first** before binding; do not write symbol names from memory.
> The export table snapshot of this repository is in `build/libclang-exports.txt` (408 symbols).

### 3.5 Cursor kinds use numbers, not spellings

`clang_getCursorKindSpelling` returns **"C++ base class specifier"** for a base specifier instead of
`CXXBaseSpecifier`, and `CXXForRangeStmt` / `CXXConversion` also differ from the older names.
A spelling is not a stable identifier, so `CursorKind.java` stores the **measured numbers**:

| Number | Meaning | Number | Meaning |
|---|---|---|---|
| 2 | StructDecl | 21 | CXXMethod |
| 3 | UnionDecl | 22 | Namespace |
| 4 | ClassDecl | 24 | CXXConstructor |
| 5 | EnumDecl | 25 | CXXDestructor |
| 6 | FieldDecl | 26 | CXXConversion |
| 8 | FunctionDecl | 31 | ClassTemplate |
| 27 | **TemplateTypeParameter** | 30 | **FunctionTemplate** |
| 28 | **NonTypeTemplateParameter** | 32 | **ClassTemplatePartialSpecialization** |
| 9 | VarDecl | 39 | CXXAccessSpecifier |
| 10 | ParmDecl | 43 | TypeRef |
| 101 | DeclRefExpr | 44 | **CXXBaseSpecifier** |
| 102 | MemberRefExpr | 103 | CallExpr |
| 114 | BinaryOperator | 116 | ConditionalOperator |
| 202 | CompoundStmt | 203 | CaseStmt |
| 204 | DefaultStmt | 205 | IfStmt |
| 206 | SwitchStmt | 207 | WhileStmt |
| 208 | DoStmt | 209 | ForStmt |
| 223 | CXXCatchStmt | 224 | CXXTryStmt |
| 225 | CXXForRangeStmt | 350 | TranslationUnit |

> Note: this set of numbers **does not match** the numbers in the upstream header (upstream ClassDecl=1, StructDecl=2…,
> measured StructDecl=2, ClassDecl=4). Therefore the **measurements on this machine are authoritative**, and when the libclang
> version changes the kind probe has to be rerun. The binding no longer depends on any kind spelling.

---

## 4. compile_commands.json

The handling in `CompileDatabase`:

1. **prefer the `arguments` array**, and only when it is absent fall back to the `command` string and split it into words by shell rules;
2. drop `-c` / `-o <file>` / `-MF <file>` / `-MD` and the other switches that are irrelevant to "parse only";
3. **deduplicate by file** (the same header may show up in several translation units);
4. if the file is not in the database → fall back to the default flag for its extension (`.c` → `-xc -std=c11`,
   everything else → `-xc++ -std=c++17`);
5. **a relative path is resolved against the directory that holds the database** (the same for the `file` and for the `directory`),
   and a source file argument written as a relative path is recognised and left out of the compile arguments.

---

## 5. AST → intermediate model mapping

| Cursor kind (number) | Core model | Explanation |
|---|---|---|
| Namespace(22) | `PackageNode(Kind.NAMESPACE)` | the FQN uses `::` |
| ClassDecl(4) / StructDecl(2) / UnionDecl(3) / EnumDecl(5) / ClassTemplate(31) | `TypeNode` | `TypeKind.CLASS/STRUCT/UNION/ENUM` |
| CXXMethod(21) / CXXConstructor(24) / CXXDestructor(25) / CXXConversion(26) / FunctionDecl(8) | `BehaviouralNode` | the constructor carries `isConstructor=true` |
| FieldDecl(6) | `StructuralNode` | `isStatic` records the static member |
| VarDecl(9) (namespace / file scope) | `StructuralNode` | global variable |
| ParmDecl(10) | recorded in `BehaviouralNode.parameterTypes()` | the input of NPARAM / DATA_CLUMPS |
| CXXBaseSpecifier(44) | `INHERIT` edge | the base class name is "the type name without the class/struct keyword" |
| MemberRefExpr(102) | `ACCESS` edge | field read |
| CallExpr(103) | `CALL` edge | function call |
| BinaryOperator(114) | cyclomatic complexity | only `&&` / `||` are counted |

FQN rule: **join with `::`, without a leading `::`** (for example `legacy::Record`,
`legacy::Processor::run(6)`). The method name carries the parameter count as a suffix, the same as on the Java side.

> **Merging an in-class declaration with an out-of-class definition**: `void Processor::stepOne() {...}` and the declaration inside the class are the same FQN;
> the one with the largest span (usually the out-of-class definition) is taken as the entity, and the access modifier is the first non-zero value.
> The cursor identity uses the composite key `kind|spelling|start|end|data[0]` ——
> using only `data[0]` collides, because inside one function body every statement's `data[0]` points at the same function node.

### 5.1 Two-phase modelling: why all types must be registered first

A translation unit of C/C++ sees the headers that are `#include`d. The same class is therefore reported once by each of several translation units.
The early implementation built a separate model for every translation unit, with two consequences:

- the same type is registered several times → the metrics counted per "class" are inflated;
- the later registration overwrites the earlier one → the **declaration** in the header (1 line) overrides the **definition** in the source file (3 lines),
  and the LOC of the `build/multi` sample drops from 20 lines to 5 lines.

The current approach is **two-phase modelling**:

| Phase | What it processes | Purpose |
|---|---|---|
| 1. `registerTypes` | the type cursors of **all** translation units (including the included headers) | first decide "who is who" |
| 2. `registerMembers` | the cursors of **the main file only** | a member is registered once, where it was really written down |

Phase 1 makes the owner across files resolvable: the definition of `void Processor::stepOne()` is in the .cpp and the class is in the .h;
if the type is not registered first, this definition cannot find its owner.
Phase 2 guarantees that a member is not registered twice: the declaration in the header is registered once when "that header itself is parsed",
and the definition in the source file is registered once when "the source file is parsed" —— they share the same FQN, and core's merge rules collapse them into one.

### 5.2 Merge rules: take the larger one, not the union

How the several reports of one entity converge is the key to cross-language consistency.
**Rule: take the larger size, take the union of the facts, replace the signature as a whole.**

| Field | Rule | Reason |
|---|---|---|
| `loc` / `nloc` / `cyclomaticComplexity` | take the max | the declaration and the definition do not overlap; the larger one is the real size |
| `sourceLineHashes` (the input of NLOC and of duplicated code) | **take the longer one** | taking the union would count "declaration 1 line + definition 3 lines" as 4 lines, making NLOC larger than LOC |
| `parameterTypes` | **replace the whole set** (keep the longer one) | taking the union would turn the parameter count of `Circle::Circle(1)` into 2 |
| `accessesOwnData` / `calledMethods` / `referencedTypes` | take the union | the accumulation of facts |

> These three rules were each a real bug once: NLOC larger than LOC, the arity of a constructor doubled, and an inflated duplicated-code rate.
> The regression protection is `CxxMultiFileTest`.

### 5.3 The five kinds of edge: ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS

The edges of the model are not only "calls". Every kind of edge is the evidence for one family of metrics:

| Edge | When it is produced | Who consumes it |
|---|---|---|
| `ACCESS` | it reads or writes a field of another type | ATFD / FDP / LAA |
| `CALL` | it calls a member | FANIN / FANOUT / CALLERS |
| `REFER` | it **mentions a type** in a signature, a field type or a local variable | CBO / type-level coupling |
| `INHERIT` | inheritance | DIT / NDD / HIT |

The `REFER` edges on the C++ side have three sources:

1. the `TypeRef(43)` cursor: the type references of local variables and parameters;
2. the return type of a function (`clang_getCursorResultType`);
3. the type of a field (recorded in `StructuralNode.typeFqn`).

**Call edges must be matched by "name + arity".** C++ allows overloading, so the name alone cannot locate the callee;
the method names of this model carry the arity (`Shape::area(0)`), so the frontend additionally captures the parameter count of the
called declaration (`clang_Cursor_getNumArguments`) and assembles the same FQN in order to connect them.
As a fallback it matches on the unique qualified name and records it on the real FQN of the target ——
that is how `CALLERS` (shotgun surgery) can find the callers.

> The same pitfall was hit on the Java side as well: `ResolvedMethodDeclaration.getQualifiedName()` carries no arity,
> so Java's call edges were constantly 0 and the `CALLERS` metric was meaningless. Both sides now match by arity.

### 5.4 Code that belongs to no type at all

C/C++ has a lot of code that belongs to no class: free functions, functions in namespaces, global variables.
They need a container, otherwise they disappear completely from the metrics, the rules and the reports.

| Entity | Container | Reason |
|---|---|---|
| free function / namespace function | `PackageNode.members()` | it belongs to the file or to the namespace, not to a type |
| global variable | `PackageNode.fields()` | same |

The package is the only container able to carry them. On the core side the entity set of the "method scope" is correspondingly
extended to "the members of a type + the free functions of a package", the pyramid gains one more `freeFunctions` count,
and the system-level metrics gain `SYS_FREE_FUNCTIONS` and `SYS_GLOBALS`.

---

## 6. Metric definitions (strictly aligned with the Java frontend)

| Concept | Java | C/C++ |
|---|---|---|
| cyclomatic complexity | 1 + if/for/foreach/while/do/catch/try/ternary + the **number of labels** of switch + `&&`/`||` | 1 + if/for/range-for/while/do/catch/try/ternary + **each case/default** + `&&`/`||` |
| nesting depth | the number of control structure levels (catch counts as the same level as try) | same on the left (**CompoundStmt is not counted**) |
| LOC | from the first line of the member to the last line | same on the left |
| NLOC | the number of **lines with code** inside the member's range (blank lines and comments removed) | same on the left (the implementation is pushed down into core's `SourceLines.countCodeLines`) |
| NPARAM | the length of the parameter type list | same on the left |
| ownership decision | provider == the host type, or the provider is one of its ancestors | same on the left |

> Nesting depth originally counted `CompoundStmt` as one more level, which made the same 4-level if come out as 10 on the C++ side
> and 4 on the Java side. **The cross-language consistency test exists to nail down this kind of definitional drift.**

---

## 7. How the C++ rule set differs from Java's

`rules/cxx-flaws.yml` has **26 rules** in total (they correspond one to one to Java's 26 rules, with the criteria adjusted per language):

| Rule | Java criterion | C++ criterion | Reason |
|---|---|---|---|
| `DATA_CLASS` | `noa>=3 && nom_acc>=4 && nom_nonacc<=2` | `noa>=3 && nom_nonacc<=2 && wmc_sub<=3` | a C++ attribute is usually public, so the criterion takes the "many public attributes" branch of the inFusion wording; the accessors are recognised now (a member that only reads or writes one field of its own type and does nothing else) |
| `UNDERUTILIZED_INTERFACE` | `is_interface==1 && fanin==0` | `is_abstract==1 && fanin==0 && nom>=1` | C++ has no interface, so look at the abstract classes |
| the remaining 23 rules | same name, same criterion | same | Lanza's criteria are language independent |

The architecture layer additionally produces `CYCLIC_DEPENDENCIES` (a structural decision, it does not go through the rule set),
so the tool can detect **26 kinds of defect in total**, more than the 24 of inFusion.

---

## 8. Known limitations

The semantics that this round corrected and that a regression test now holds (and that are therefore no longer limitations):
**the language comes from the `-x` flag that was really used for the parse** (a `.h` header is no longer read as C, so the visibility of the members of a header is right);
**a constant of an enumeration is a public attribute of its enum**, and the read of one is a data access;
**a static data member is a static attribute of its type**;
**an aggregate without a name is not modelled**, and its members belong to the nearest named type that holds it (before, they fell to the package and became global variables);
**a `try` block is not a decision point** (the catch clause is, which is the written convention of the metric definitions).

1. **Templates are modelled by their declaration**: a class template is a type, a function template is a member,
   a member template hangs on the type that holds it and a variadic template is a member as well;
   an **explicit specialisation** (`template <> class Box<bool>`) **stands on its own as a type**, named by its
   arguments (`Box<bool>`), and does not collapse into the template that it specialises; an **implicit
   instantiation** (`Box<int> b;`) only refers to that template and does not stand on its own.
   **A template parameter is a formal parameter and not a type of the project**, so a reference that names it
   **is not a gap** (every `T` used to be counted as an unresolved type reference, which drove the completeness
   of a project that uses templates to 0%).
   **The body of a template is visible in two places**: when a header is parsed **as a translation unit
   of its own**, the tree of the cursors of libclang holds the statements of the body of a member of a pattern
   right away; when the template is only instantiated implicitly **where it is used**, that parse holds the
   declaration of the member and none of the statements of its body. **The frontend therefore parses a file a
   second time**: the explicit instantiations that the
   project writes itself, together with the arguments that its own code uses, are added at the end of the file,
   the file is parsed again, the bodies come back, the statements, the state reads and the calls inside a
   template enter the model and **the measures inside a template are no longer too small**. The second parse
   **does not lose a body that was already seen**: the parse that holds more cursors is the one that is kept.
   When the added
   instantiations clash with an explicit specialisation of the source, that parse is dropped and the model is
   the one that the first parse gives. **A template is told apart from a class from a struct**
   (`clang_getTemplateCursorKind` hands out the kind of the declaration that it stands for); **the members of an
   instantiation are not in the model** - it is a shell, and its code is the code of the pattern.
2. The shapes after **macro expansion** are merged by FQN.
3. On this machine **AppLocker blocks the execution of downloaded EXE files**, so the route through `clang -Xclang -ast-dump=json`
   does not work (this is also one of the reasons for choosing libclang).
4. **The types outside the project do not enter the model**. The criterion is **whether the file that declares the type lies inside the project**:
   the cursor carries the path of the file it stands in (`clang_getPresumedLocation`), and the types declared in a file outside the
   project directory are skipped at the cursor collection stage: no type is registered, no inheritance edge is built, no reference is
   counted. The project is the source roots **plus the directory that holds the compile database**. The standard library and the
   third-party headers pulled in with `-I` are both outside the project, so a class derived from a standard library base class
   **produces no model gap** (this includes alias base classes and template base classes). The `std::` name rule stays as a
   companion and as the fallback.
5. **`compile_commands.json` now accepts relative paths**: a relative path is resolved against **the directory that holds the database**,
   and the source file argument is recognised and left out of the compile arguments (before, it was resolved against the process CWD
   and could not be stripped → libclang took the source file for a compile argument → the parsing failed: 0 types / 0 references).
   `-I` written together with the path (`-ID:/path`) and written separately now give the same result.
6. **The members in a header are only registered when "that header itself is parsed"**. Phase 2 of the two-phase modelling only
   processes the cursors of the main file: an included header is only used to determine the identity of the types, and its
   declarations are not registered as members. Therefore, if the header is not under the scan root, the pure declarations inside it
   (a declaration without a definition) do not appear in the model; the definition is still in the .cpp, so the amount of code is accurate.
   **A header is parsed with the flags of the translation unit that includes it**: a compile database names the translation units
   of a build and a header is not one of them. Before, a header was parsed with the default flags of its extension
   (`-xc++ -std=c++17`), so **the include paths and the macros of the compile database were lost**, the standard library
   headers were not found (`'string' file not found`), that parse degraded and the bodies of the templates, the state
   reads and the calls were all gone. **The frontend parses the translation units that the database names first**, takes
   the files that every one of them includes with `clang_getInclusions`, and **parses a header with the flags of the
   translation unit that includes it** (the include paths, the target and the macros go with it; the language is told
   explicitly with `-xc++`, for the compiler reads a `.h` file as C). Measured on a real project that includes the
   standard library: **no clang error at all** after the fix, and the complexity of `Item::add` is 2, its size is 8
   lines, the call it makes to `Item::combine` and the state it reads in `Item#value_` and `Item#weight_` are all in
   the model; before the fix the header of the same project degraded, the complexity fell to 1, the size to 1 line and
   the state reads to none.
7. **The path of the file a cursor stands in comes from `clang_getPresumedLocation`**. `clang_getFileName` always crashes on this DLL,
   but `clang_getPresumedLocation` gives the same name by another route (the output buffer of `CXString` is 16 bytes).
   The file that declares a type is taken from the declaration of the **canonical** type, so an alias names the file of the type it stands for.
8. **Parsing time with the real standard library**: this machine's CLion ships the complete libstdc++ of MinGW GCC 15.2.0.
   Before the fix, modelling a single-file project that only does `#include <exception>` took **more than 280 seconds and still
   did not finish** (`g++ -fsyntax-only` on the same file takes 0 seconds —— what is slow is the FFI collection of the frontend,
   not the parsing of libclang); after the fix, **the same file completes in 1 second**. The reason is that the collection stage no
   longer walks the entire cursor subtree of the standard library. Under a real STL the model no longer contains the types of the
   libstdc++ internal namespaces (see item 4 above): measured, 33 types go down to 1.
9. **A lambda is not a member**, and a closure has no cursor of its own: its branches are counted in the host member, and
   its accesses and calls are attributed by line range. **The complexity is counted by line range and not over the cursor
   subtree**, so a local class or a nested lambda inside a method is counted twice - once for the inner member and once for
   the outer one. The Java frontend walks the tree.
10. **`friend` is invisible**: a friend function is not a member, but the private fields it reads count as **somebody else's**
    data - ATFD, FDP and LAA are too large, and FEATURE_ENVY and INTENSIVE_COUPLING report false positives.
11. **The macros and the preprocessor branches are invisible**: the frontend has no macro cursor, so the code a macro expands
    to belongs to the expansion site and the LOC of the macro itself is never counted; the side of an `#ifdef` that the
    build did not choose is not in the LOC, the NLOC or the complexity - the tool reports the complexity of **one build
    configuration**.
12. **An indirect call through a function pointer**: the callee is a variable and its owner is unknown, so the call is
    neither resolved nor counted as a gap, and the RFC is too large.
13. **virtual, override and final are not modelled**: NOC is computed by name and arity, so a method that *hides* a base
    method of the same arity counts as an override.
14. **A type nested in a type gets the package of the directory**, and not the package of the type that holds it, so CE,
    CA and IF are off.
15. **The C idiom `typedef struct {…} Foo;`**: a record whose name is empty is skipped, and every measure of that type is
    missing.
16. **C++17 is the default**: concepts, modules and coroutines need `-std=c++20`, or a compile database that says so.

---

## 9. Running it

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      '<jackson/snakeyaml 等依赖>'
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-cxx\src\test\resources\project --lang cxx -o build\report-cxx.json
`@

The lookup order for libclang (four levels):
the `archanalyzer.libclang` system property → the `ARCHANALYZER_LIBCLANG` environment variable →
searching upward from the current directory for `tools/libclang/` → handing the bare file name to the system loader.

> `--enable-native-access=ALL-UNNAMED`: JDK 24+ warns about the restricted methods of FFM;
> with this flag there are no warnings.

---

## 10. Acceptance results

| Item | Status | Evidence |
|---|---|---|
| `frontends` can list `cxx` | ✅ | the SPI registration file |
| parsing a real C++ project yields a non-empty model | ✅ | `legacy.cpp` → 4 types / 2 packages / 19 methods |
| the defects are detectable and their values can be checked by hand | ✅ | 5 detected: too deep nesting, data class, too long parameter list, lack of generality, traditional breaker, each with a trace |
| the values agree with the Java frontend for the same algorithm | ✅ | `CrossLanguageConsistencyTest`: complexity/LOC/NLOC/nesting/parameters/attributes/type weight are equal item by item |
| every metric has at least one hand-computed sample | ✅ | `ExtendedMetricsTest` (10 cases, covering 30 new metrics) |
| the rule set is evaluable | ✅ | `CxxRulesTest`: the conditions and the severity bands of all 26 rules are evaluable |
| end to end | ✅ | `CxxAnalysisTest`: model → 105 metrics → defects → QDI |
| merging across translation units | ✅ | `CxxMultiFileTest`: the declaration in the header and the definition in the source file converge into one member (LOC takes the definition, not the union) |
| free functions and global variables enter the model | ✅ | `CxxMultiFileTest`: `total(2)` and `main(0)` enter the model and the metrics, pyramid freeFunctions=2 |
| all five kinds of edge are present | ✅ | `CxxMultiFileTest` + the `relations` section of the report: ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS |
| the model completeness is real | ✅ | the kinds of reference are counted and reported one by one (the `project` sample: 19 type references, 34 attribute accesses, 0 method calls, 1 inheritance - 54 in all, 0 unresolved); standard library types do not count as unresolved |
| system-level metrics | ✅ | 15 `SYS_*` indicators (size, complexity, abstraction, duplicated-code rate, dependency edges) |
| HTML report | ✅ | `HtmlReportWriter`: a self-contained single page, styles/scripts/data inlined, drillable down to the threshold |

`CrossLanguageConsistencyTest` takes the Java version and the C++ version of the same piece of code
(`src/test/resources/cross/Sample.java` and `Sample.cpp`),
and asserts item by item that complexity, length, lines of code, nesting depth, parameter count, attribute count and type weight are equal.
**This test really caught a bug during development**: the Java frontend never registered the parameter types,
so the "too long parameter list" and "data clump" rules on the Java side could never fire.
