> [../en/cpp-frontend-guide.md](../en/cpp-frontend-guide.md) | **中文**

# C/C++ 前端实现记录（arch-analyzer-cxx）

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
    │   ├── java/io/github/maijunsec/archanalyzer/cxx/
    │   │   ├── ClangFrontend.java     # SourceFrontend 实现：遍历 → 模型投影 → 边解析
    │   │   ├── ClangLibrary.java      # libclang 动态库的四级查找
    │   │   ├── LibClang.java          # FFM 绑定（本仓库最难的一块，见第 3 节）
    │   │   ├── CursorKind.java        # CXCursorKind 编号表（实测）
    │   │   ├── CxxModelBuilder.java   # 游标 → 中间模型投影
    │   │   └── CompileDatabase.java   # compile_commands.json 读取与参数清洗
    │   └── resources/
    │       ├── rules/cxx-flaws.yml    # 36 条 C++ 判据
    │       └── META-INF/services/io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend
    └── test/
        ├── java/io/github/maijunsec/archanalyzer/cxx/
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
| BinaryOperator(114) | 圈复杂度 | 仅 `&&` / `\|\|` 计数 |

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
| 圈复杂度 | 1 + if/for/foreach/while/do/catch/try/三元 + switch 的**标签数** + `&&`/`\|\|` | 1 + if/for/range-for/while/do/catch/try/三元 + **每个 case/default** + `&&`/`\|\|` |
| 嵌套深度 | 控制结构层数（catch 算 try 的同一层） | 同左（**不把 CompoundStmt 计入**） |
| LOC | 成员首行到末行 | 同左 |
| NLOC | 成员范围内**带代码的行数**（去空行与注释） | 同左（实现下沉为 core 的 `SourceLines.countCodeLines`） |
| NPARAM | 参数类型列表长度 | 同左 |
| 归属判定 | provider == 宿主类型 或 provider 是其祖先 | 同左 |

> 嵌套深度最初把 `CompoundStmt` 也算一层，导致同样 4 层 if 在 C++ 侧算成 10、
> Java 侧算成 4。**跨语言一致性测试就是为了钉死这类口径漂移**。

---

## 7. C++ 规则集与 Java 的差异

`rules/cxx-flaws.yml` 共 **36 条**（类型级 21 + 方法级 8 + 包级 7），核心同样是 **36** 条。
两者**不是一一对应**：

| 规则 | 核心的判据 | C++ 的判据 | 原因 |
|---|---|---|---|
| `DATA_CLASS` | `noa>=3 && nom_acc>=4 && nom_nonacc<=2` | `noa>=3 && nom_nonacc<=2 && wmc_sub<=3` | C++ 的属性通常是公开的，所以判据取的是 inFusion 表述里「大量 public 属性」那一支；访问器现在是认的（只读写本类一个字段且不做其他事的成员） |
| `UNDERUTILIZED_INTERFACE` | `is_interface==1 && fanin==0` | `is_abstract==1 && fanin==0 && nom>=1` | C++ 没有 interface，看抽象类 |
| `UNNECESSARY_COUPLING` | 有这条规则 | **没有**这条规则 | C 与 C++ 没有可以被判定为没用的 import；没人用的头文件是构建的味道，不是设计的味道 |
| `GLOBAL_DATA_ACCESS` | **没有**这条规则 | 有这条规则 | 读了别的包的全局变量的类型是设计上的一处耦合，正是 inFusion 那一族里「全局数据的全局访问」那种味道 |

其余 32 条同名同判据，因为 Lanza 的判据与语言无关。**级别**也与核心一致，但那些**升档的档位没有带过来**：
核心会抬高大类、复杂函数、数据团、畸变层次、羡慕、长函数与长参数表，还给上帝类加了一个 `CRITICAL` 档；
C++ 的规则集这些档都没有，数据类的档也不看访问器。那些档是按 Java 的数标定的，而 C 与 C++ 的数不是 Java 的数。

架构层另外产出 `CYCLIC_DEPENDENCIES`（结构判定，不走规则），
因此工具可检出的**缺陷种类共 37 种**，超过 inFusion 的 24 种。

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
17. **类型的包是第一个提到它的那个文件所在的目录**：类型按文件的顺序登记，第一个提到某个类型的文件拥有它 ——
    而且**前置声明也算提到**，所以一个只写了 `class Right;` 的头文件已经把那个类型认到自己目录下了。
    因此被两个目录提到的类型属于前端先读到的那个目录，这些包的 CE、CA 与 IF 对它是偏的。

---

## 9. 运行

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      '<jackson/snakeyaml 等依赖>'
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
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
| 规则集可求值 | ✅ | `CxxRulesTest`：36 条规则的条件与严重度带全部可求值 |
| 端到端 | ✅ | `CxxAnalysisTest`：模型 → 112 个度量 → 缺陷 → QDI |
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
