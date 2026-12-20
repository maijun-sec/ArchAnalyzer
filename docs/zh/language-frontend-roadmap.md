> [../en/language-frontend-roadmap.md](../en/language-frontend-roadmap.md) | **中文**

# 语言前端路线图

> 本文是下一轮语言支持的**工作清单**：每个语言用什么解析器、前端写成什么语言、
> 要交付哪些东西、按什么顺序做。所有版本号都是在本机核实过的，不是回忆。

## 1. 现在到哪了

| 语言 | 前端用什么写 | 解析器 | 规则集 | 状态 |
|---|---|---|---|---|
| Java | Java | java-parser（含符号求解） | core 的 32 条 | ✅ |
| C/C++ | Java | libclang.dll（FFM 绑定） | `cxx-flaws.yml` 32 条 | ✅ |
| Python | Java + Python 脚本 | CPython 自带的 `ast` | `python-flaws.yml` 33 条 | ✅ |
| TypeScript | Java 启动器 + JavaScript 投影脚本 | TypeScript 编译器（webjar，随 jar 打包） | `typescript-flaws.yml` 33 条 | ✅ |
| JavaScript | 同上（同一份脚本，模式不同） | 同上，`allowJs` + `checkJs` 的推断类型，以及没人描述过的参数由填它的调用点给出类型 | `javascript-flaws.yml` 33 条 | ✅ |
| ArkTS | 同上 | 同上，`struct` 改写后取类型 | `arkts-flaws.yml` 33 条 | ✅ |
| Kotlin | Java（形态 A） | 嵌入 `kotlin-compiler-embeddable` 2.5.0 | `kotlin-flaws.yml` 33 条 | ✅ |
| Go | Java（形态 A） | 仓库内置的 ANTLR Go 文法（纯 Java，含 Go 1.18 类型参数，BSD-3） | `go-flaws.yml` 31 条 | ✅ |
| Rust | Java（形态 B） | 仓库内置的 ANTLR Rust 文法（纯 Java，MIT，含五处本地补丁） | `rust-flaws.yml` 32 条 | ✅ |

八个前端共用同一套度量、判定与质量模型；语言差异全部落在外置的 YAML 里。
其中 TypeScript / JavaScript / ArkTS 的**投影脚本是纯 JavaScript**，
是三个不写在 JVM 里的前端；Kotlin 与 Go 是形态 A（前端本身是 Java，
但用的是各自语言的权威解析器）。

## 2. 前端不必用同一种语言实现

这一条是所有语言支持的共同前提。现在八个前端里，五个的启动器是 Java 写的
（Java / C/C++ / Python / Kotlin / Go），而 TypeScript、JavaScript 与 ArkTS 的
投影脚本是**纯 JavaScript** ——
**核心只认「中间模型」，不认前端用什么语言产出它。**

于是有两种前端形态：

| 形态 | 前端跑在哪 | 怎么接进核心 | 适合的语言 |
|---|---|---|---|
| **A：JVM 内前端** | 同进程 | 实现 core 的 `SourceFrontend` SPI | Java、C++（libclang 用 FFM 直接调） |
| **B：进程外前端** | 独立进程 | 输出**语言无关的模型 JSON**，core 只做反序列化 | 任何语言：TypeScript/Node、Kotlin、Go、Python… |

形态 B 不是新发明 —— Python 前端已经是这个形态的雏形：
`ast_dump.py`（Python 写的）把事实抽成 JSON，Java 侧只做投影。
但它现在是**两段式**的：前端输出「解析器事实」，Java 侧再翻译成模型。
每加一种语言就要多写一个 Java 侧投影器，Java 的负担没有真正去掉。

### 2.1 契约：语言无关的中间模型（`archanalyzer.model.v4`）—— 已实现

形态 B 要成立，契约必须提到模型层：外部前端直接产出模型，core 直接装载。

**实现（core 里已落地）**：

| 类 | 作用 |
|---|---|
| `core/model/ModelJson.java` | **schema 的唯一权威**：里面的 record 就是 JSON 的字段 |
| `core/model/ModelImporter.java` | JSON → `SystemModel`（含「自有数据」的判定与继承图重建） |
| `core/model/ModelExporter.java` | `SystemModel` → JSON（用来对数与回归） |
| `core/frontend/SourceFrontend.commentStyle()` | SPI 新增的默认方法：前端声明自己语言的注释风格 |

**CLI 上成对的两条命令**：

```powershell
# 把一个前端看到的模型写出来（Java 前端也能写，用来和异语言前端对数）
arch-analyzer dump-model -s <源码目录> --lang java -o model.json
# core 读一个模型并出报告
arch-analyzer analyze --model model.json -o report.json --html report.html
```

`analyze --model` 不带 `--lang` 时，语言取自模型里的 `language` 字段，
规则由该语言的前端提供（前端只提供规则，不参与解析）。

**schema**（以 `ModelJson.java` 为准，字段名逐字对应）：

```json
{
  "version": 1,
  "name": "sample",
  "language": "typescript",
  "commentStyle": "C_LIKE",
  "packages": [
    {"fqn": "com.example.app", "simpleName": "app", "kind": "PACKAGE", "parent": null,
     "sourceFile": "", "startLine": 0, "endLine": 0,
     "attributes": [], "members": []}
  ],
  "types": [
    {
      "fqn": "com.example.app.Processor",
      "simpleName": "Processor",
      "kind": "CLASS",
      "isAbstract": false,
      "packageFqn": "com.example.app",
      "sourceFile": "src/Processor.ts",
      "startLine": 1, "endLine": 200,
      "supertypes": ["com.example.base.Base"],
      "unusedImports": [],
      "attributes": [
        {"fqn": "com.example.app.Processor.state", "simpleName": "state",
         "ownerFqn": "com.example.app.Processor", "packageFqn": "com.example.app",
         "sourceFile": "src/Processor.ts", "startLine": 10, "endLine": 10,
         "isStatic": false, "typeFqn": "java.lang.String", "accessors": []}
      ],
      "members": [
        {
          "fqn": "com.example.app.Processor.run(2)",
          "simpleName": "run",
          "ownerFqn": "com.example.app.Processor",
          "packageFqn": "com.example.app",
          "sourceFile": "src/Processor.ts",
          "startLine": 20, "endLine": 160,
          "complexity": 3, "loc": 120, "nloc": 90, "maxNesting": 2,
          "isConstructor": false, "isStatic": false, "isPublic": true, "isAccessor": false,
          "parameterTypes": ["com.example.data.Order", "com.example.data.Customer"],
          "dataAccesses": [
            {"provider": "com.example.data.Order", "attribute": "total", "viaAccessor": false}
          ],
          "calledMethods": ["com.example.app.Processor.help(0)"],
          "calledTypes": ["com.example.app.Processor"],
          "referencedTypes": ["com.example.data.Order"],
          "callChains": [["help"]],
          "sourceLineHashes": ["h1", "h2"]
        }
      ]
    }
  ],
  "relations": [
    {"kind": "ACCESS", "from": "com.example.app.Processor.run(2)", "to": "com.example.data.Order.total"},
    {"kind": "CALL", "from": "com.example.app.Processor.run(2)", "to": "com.example.app.Processor.help(0)"},
    {"kind": "REFER", "from": "com.example.app.Processor.run(2)", "to": "com.example.data.Order"},
    {"kind": "INHERIT", "from": "com.example.app.Processor", "to": "com.example.base.Base"}
  ],
  "references": {"total": 12, "unresolved": 1}
}
```

要点：

- **五类边（ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS）由前端负责产出**。core 的耦合、内聚、
  包依赖与循环检测全靠这些边 —— 审计已经证明，指标层一旦不读边，五条链路同时失真。
- **`kind` 复用 core 的 `TypeKind` / `PackageNode.Kind` / `RelationKind`**，不做第二套词汇。
- **`commentStyle` 随模型走**：C 系认 `//`、`/* */`，Python 认 `#`。
  注释识别错了，NLOC 与重复代码判定就跟着错。
- **行号必须给**：重复代码靠行哈希，热点排序靠行号。
- **成员 fqn 带参数个数**：`pkg.Type.name(元数)`。core 靠它区分重载。
- **包的 `parent` 必须先于子包出现**（导入器按顺序建包）。
- **「自有数据还是外部数据」由导入器判断**：前端只如实填 `provider`/`attribute`/`viaAccessor`，
  导入器按继承关系判定，于是各语言对「自己的数据」是同一套口径。
- `references` 由前端给出：只有前端知道自己找了多少次引用。

### 2.2 这条契约付掉了什么，还剩什么

**已经付掉**：

1. core 有「从模型 JSON 装载」的入口（`ModelImporter`）与反向的导出器（`ModelExporter`）；
2. NLOC、行哈希、圈复杂度、嵌套深度**全部由前端产出** —— core 不需要懂每种语言的
   注释规则与语法，只要前端如实给；
3. 现有 Java 前端**不必**改写成 JSON 产出（形态 A 仍然直接建模型），
   两条路并存；`ModelJsonRoundTripTest` 用真实样例工程证明
   「建模型 → 写 JSON → 读回来」之后**每个实体的每个度量值与每条缺陷都不变**，
   跨语言一致性测试用同一把尺子量两种语言的前端。

**还剩**：

- 契约版本号会变（`version` 字段就在文档里），前端要认版本而不是认字段顺序；
- 外部前端写出的模型，其「模型完整度」取决于它自己的解析质量，
  core 只能如实报数（`references` 由前端给）；
- 契约里没有「解析告警」段（无法解析的表达式等），想加就是加一个可选字段，不影响已有前端。
  **未使用的 import 已经这样加了**：它是类型上的可选字段 `unusedImports`，不写就是没有，
  旧文件照读。

### 2.3 类型策略：能用类型就用，不强求

每个语言的解析能力不一样，因此类型信息要**分情况取**，不能一刀切：

| 情形 | 做法 | 例子 |
|---|---|---|
| 官方编译器带类型检查器 | **用编译器给的真实类型**，不走语法推断 | TypeScript、ArkTS |
| 编译器能处理但语言本身无类型 | 开 `allowJs` + `checkJs`，拿推断类型 | JavaScript |
| 只能做语法解析 | 语法级推断，推不出的**跳过、不猜** | Go（tree-sitter 路线） |

理由有两条。一条是**准**：语法推断只能处理「一层属性链、带注解的参数」这种简单形状，
遇到继承来的字段、泛型、别名导入就会猜错或漏掉；
而真实类型是从检查器拿的，继承字段和跨文件引用都算得准。
另一条是**诚实**：拿不到类型的语言就把这一层降级，并在报告里说清楚，
而不是把猜出来的类型当事实。

这条策略对实现的要求是：**类型解析必须是可替换的一层**。
换解析器只换这一层，模型、度量与规则不动 —— 这也是前端形态能放开的前提。

### 2.4 TypeScript 前端：形态 B 的第一个实现（已落地）

契约写完之后，第一个按契约实现的前端就是 TypeScript。它证明了
「前端不必用同一种语言开发」不是一句口号：

| 环节 | 用什么 | 说明 |
|---|---|---|
| 解析 | TypeScript 编译器 6.0.3 | 以 Maven webjar（`org.webjars.npm:typescript:6.0.3`）随依赖进来，**不需要 npm、不联网** |
| 投影 | `ts_model.js`（纯 JavaScript） | 用官方编译器的 AST，直接产出 `archanalyzer.model.v4` 的 JSON |
| 装载 | core 的 `ModelImporter` | Java 侧**不写投影器**，只做反序列化 |
| 启动 | `TypeScriptInterpreter` | 解包编译器到临时目录、用 node 跑脚本、合并多根的结果 |

要点：

- **编译器打进前端 jar**（4.4 MB），所以「把前端 jar 放进 classpath 即可」这句话仍然成立；
- **类型取自编译器的类型检查器**（`ts.Program` + `TypeChecker`），不是语法推断：
  继承来的字段、跨文件引用、别名导入都算得准。数据访问的 provider 指向**声明该属性的类型**，
  core 再按继承链把它判成「自有数据」，所以继承访问不会虚增 ATFD；
- **语言库（`lib.*.d.ts`）也随前端解包**：缺了它们，检查器会把一切都当成 `any`，
  类型解析就白做了；
- **外部类型不计入 references**：只有「相对路径导入但工程里没有」才算未解析，
  因此样例工程的模型完整度是 100%（48 次引用，0 未解析）；
- **包即目录**：目录结构映射成包，源根本身是顶层目录的**父包**（契约要求父包先于子包出现）；
- **Windows 上 `ProcessBuilder` 会吃掉命令行里的双引号**，所以排除项改走环境变量
  `ARCHANALYZER_EXCLUDES`（命令行第三参数仍优先）；
- **多根**：脚本一次只读一个根，Java 侧逐根跑再合并（包重排父在前、关系去重、引用计数相加）。

---

## 3. 语言支持清单

| 语言 | 后缀 | 解析器（已核实可用） | 前端用什么写 | 备注 |
|---|---|---|---|---|
| **JavaScript** | `.js` `.mjs` `.cjs` | **Maven `org.webjars.npm:typescript:6.0.3`**（`allowJs` + `checkJs`，**有推断类型**）；npm `tree-sitter-javascript` 0.25.0；Maven `io.github.bonede:tree-sitter-javascript:0.23.1` | Node / TypeScript | 首选编译器路线：与 TypeScript 共用骨架，JS 也能拿到推断类型 |
| **TypeScript** | `.ts` `.tsx` | **Maven `org.webjars.npm:typescript:6.0.3`**（官方编译器，随前端 jar 打包，不需 npm）；npm `typescript` 7.0.2；npm `tree-sitter-typescript` 0.23.2 | Node / TypeScript | ✅ 已实现，见 §2.4。用官方编译器：**类型检查器的真实类型**，继承、跨文件、别名导入都算得准 |
| **ArkTS** | `.ets` `.ts` | 同 TypeScript（编译器带类型检查器，**类型信息直接用**） | Node / TypeScript | ArkTS 是 TS 的超集，但 `struct` 关键字不是合法 TS —— 需要在解析前做一次轻量改写（`struct` → `class`），或改用官方 ArkTS 工具链 |
| **Kotlin** | `.kt` `.kts` | Maven `org.jetbrains.kotlin:kotlin-compiler-embeddable` **2.5.0**（纯 JVM jar，可直接调 PSI） | Kotlin（Gradle）或 Java（嵌入编译器 jar） | 本机没有 kotlinc / gradle → **先做形态 A**（Java 写前端、嵌入官方编译器），形态 B 等工具链就位。编译器 jar 很大，第一次要用网络取 |
| **Go** | `.go` | npm `tree-sitter-go` 0.25.0；Maven `org.reploop:go-parser` 0.20（ANTLR 生成的 Java 侧 AST） | Node / TypeScript 或 Java | 本机没有 Go，且本机 AppLocker 禁止运行下载的 EXE → **不能走「Go 前端 + 预编译二进制」**，只能走源码解析器 |

备选（语法包同样在 Central 上，随时可加）：
`io.github.bonede:tree-sitter-rust:0.23.1`、`tree-sitter-c-sharp:0.23.1`、`tree-sitter-php:0.23.11`。

### 3.1 本机环境备忘

- `npm` **装着但不在 PATH**：`D:\development\nodejs\npm.cmd`（npm 10.9.0）。
  npm registry **可达**（ping 约 0.9 秒）。
  —— **但 TypeScript 前端并没有用到它**：编译器走 Maven webjar，随前端 jar 一起走。
  下一轮的 JavaScript 前端同样不需要 npm。
- Node v22.12.0 在 PATH。
- Maven Central 可达；本仓库所有 maven 命令都用 `mvn -o` 离线模式。
- **Maven 构件的可用性（2026-12-12 在 Central 的 maven-metadata 上核实）**：
  `org.webjars.npm:typescript` 最新 **6.0.3**（已在本机 `.m2`，4.42 MB，已打进前端 jar）；
  `org.jetbrains.kotlin:kotlin-compiler-embeddable` 最新 **2.5.0**（**本机没有，需下载**）；
  `org.reploop:go-parser` 最新 **0.20**（**本机没有，需下载**）；
  `io.github.bonede:tree-sitter-javascript` 最新 **0.25.0**、
  `io.github.bonede:tree-sitter-typescript` 最新 **0.23.2**（**本机没有，需下载**）。
  三个带 `tree-sitter` 的构件是 JNI 封装，要加载原生库 ——
  本机 AppLocker 拦下载的可执行文件，**原生库是否放行未验证**。
- 本机 **没有**：Go、Rust、.NET、kotlinc、tsc。也没有 C 编译器，
  且 AppLocker/WDAC 禁止运行下载的 EXE —— 所以任何「预编译前端二进制」的路子在
  这台机器上都验证不了，只能选「源码解析器 + 形态 A/B」。

## 4. 每加一种语言要交付什么

一个语言做完整，不只是「能解析」：

1. **前端**：源码 → 中间模型投影（五类边齐全）。
2. **规则集**：一份 `<lang>-flaws.yml`，32 条为基准，只有语言确实不同的地方才改阈值
   （缩进深度、参数个数、访问器约定）。**没有规则集的语言只出度量，不出缺陷。**
3. **跨语言一致性测试**：同一段代码的两种语言版本，复杂度 / 嵌套 / 参数数 / 属性数 /
   类型权重必须逐一相等（现有 `CrossLanguageConsistencyTest` 的做法）。
4. **样例工程**：真阳性 + 真阴性各一组 —— 没有真阴性样例，就无法证明规则没有乱报。
5. **规则可求值性测试**：每条规则的条件与严重度带都能求值（现有 `CxxRulesTest` 的做法）。

## 5. 建议顺序

> **本轮不一轮一轮停**：JavaScript、ArkTS、Kotlin、Go 四个前端并行推进，
> 每个都先做到「跑得通 + 有规则集 + 有测试 + 有样例」的一轮，
> 深度优化留到后面。类型策略按 §2.3 执行 —— 有类型检查器的用真实类型，没有的退到语法级。

| 顺序 | 语言 | 理由 | 主要风险 |
|---|---|---|---|
| 1 | **TypeScript** ✅ | 官方编译器现成，语法树与类型信息都有；生态最大，用的人最多 | 类型信息与「工程内/工程外」的判定规则要写清楚（**已做**：外部类型不计入 references，推不出的类型跳过不猜） |
| 2 | **JavaScript** | 与 TS 共用一套前端骨架（同一份 TS 代码，allowJs 开关），边际成本最低 | 动态特性多，属性来源难判定 |
| 3 | **ArkTS** | 复用 TS 前端，只差一次语法改写与一套规则 | `struct`/装饰器/ArkUI DSL 的边界要逐个试 |
| 4 | **Kotlin** | 官方编译器是 JVM jar，能直接调 PSI，精度最高 | 本机缺 Kotlin 工具链，先做形态 A；Kotlin 的 data class 与 record 同构，模型要能表达 |
| 5 | **Go** | tree-sitter 语法够用，但 Go 没有访问器惯例、没有继承（只有接口嵌入），度量口径要另定 | Go 的「接口嵌入」与 Java 的继承不同，继承族度量要重新定义口径 |

## 6. 风险

- **动态语言的天花板**：JS/Python 的属性可以随时被改写，静态分析只能给出「大概率」。
  工具要在报告里说清楚这一点，而不是假装确定。
- **规则集是工作量的大头**，不是解析器。每个语言 33 条规则的阈值要重新标定
  （方法参照 `metric-definitions.md` §12：在目标语言自己的代码库上实测分布）。
- **模型契约一旦定下就不能随便改**：`archanalyzer.model.v4` 会被多个前端依赖，
  应当先把它写进文档并冻结，再开始写前端。
- **ArkTS / Kotlin / Go 的注释与格式化习惯不同**，NLOC 与重复代码阈值要分别标定。

---

## 7. 本轮审计与设计报告

八个前端都跑通之后，本轮做了一次**独立只读审计**（verifier 子代理）+ 一次自查，
结论与修复记录在下面；四份设计报告是这一轮的正产物。

### 7.1 审计结论（已修）

| # | 级别 | 发现 | 处理 |
|---|---|---|---|
| 1 | P0 | Python 把「推不出类型的 owner」记成模型缺口，完整度被打到 0%，且该访问在 ATFD/FDP/LAA 里消失 | 已修：推不出的 owner 一律**跳过、不猜**，既不建边也不记缺口；口径写进 `metric-definitions.md` §11.17 |
| 2 | P0 | `ModelExporter.export()` 丢掉 `language` / `commentStyle`，公共 API 写出的模型无法再分析 | 已修：模型自己带着语言与注释风格（`SystemModel.setLanguage`），导入器与导出器都保留；往返测试补上断言 |
| 3 | P1 | Go 的 `TRADITION_BREAKER` 换判据（`noi` 取代 `noo`）却没写进偏差表 | 已修：写进 `metric-definitions.md` §10 偏差 13，规则文件与测试的措辞也改准确了 |
| 4 | P1 | Java 没有真阴性样例，README 却写着「真阳性 + 真阴性各一组」 | 已修：补 `src/test/resources/clean/` 与「干净代码不被报」的断言 |
| 5 | P1 | `metric-definitions.md` 漏了 `CLUMP_PARAMS` 一行、「四个样例工程」已过时 | 已修：补行、补数字 |
| 6 | P1 | 跨语言一致性测试的实际覆盖面比 README 写的窄（LOC/NLOC 只有 Kotlin 与 C/C++ 比） | 已修：README 按实测改写，并写明耦合族尚未跨语言对照 |
| 7 | P1 | Java 的继承边在「源码根目录与包布局不一致」时丢失（求解器找不到父类） | 已修：求解器失败时按「限定名 → 同包 → 全项目唯一的同名类型」在模型里回退查找；自分析完整度回到 100% |
| 8 | P0 | **C/C++ 的标准库基类被误记成模型缺口** —— 模板基类（`public std::vector<int>`）与别名基类（`using E = std::exception`）都记成未解析，完整度从 100% 掉到 50% / 33%，继承边丢失；该缺陷与标准库无关，纯工程内的别名基类同样中招 | 已修：改用 libclang 的**规范类型名**（展开别名、天然全限定）查找基类；带 `::` 限定却查不到的基类判为工程外，既不计引用也不建边；口径写进 `metric-definitions.md` §11.21 |
| 9 | P0 | **C/C++ 把标准库类型登记进了模型** —— `std` 命名空间成了模型里的包并被报 SAP Breaker 假阳性，CBO / FANOUT / FANIN 被标准库污染 | 已修：限定名以 `std::` 开头的类型（连同 libc++ 的 `std::__1`）在采集阶段就跳过，不登记类型、不建边、不计引用 |
| 10 | P0 | **真实标准库让 C/C++ 分析慢到不可用** —— 一个只 `#include <exception>` 的单文件工程建模超过 280 秒未完成（`g++` 解析同一文件只要 0 秒，慢的是前端的 FFI 采集） | 已修：采集阶段不再遍历标准库的整棵游标子树；同样的文件现在 **1 秒**完成 |
| 11 | P0 | **`compile_commands.json` 里 `-I` 与路径连写会让整个分析崩溃** —— `CompileDatabase.clean()` 对每个参数调 `Path.of()`，Windows 上抛 `InvalidPathException`；CMake 等工具生成的正是连写形式 | 已修：只对「不以 `-` 开头且能构造路径」的参数做源文件比对；连写与分离写法现在结果一致 |
| 12 | P2 | Python / C++ 没有模型往返测试 | 已修：Python 补上 `PythonModelRoundTripTest`（D7），C/C++ 的 `CxxModelRoundTripTest` 本来就有 |
| 13 | P1 | Go 的调用结果类型不传播，`a.M().Field` 在调用处断开，ATFD / FDP 偏小 | 已修：前端记录每个函数与方法的声明返回值，调用链上的字段读得到达结果的类型；`GoChainTypeTest` 3 例 |
| 14 | P1 | Python 的调用结果类型不传播，`product = build_product(...)` 之后读 `product.price` 在调用处断开，ATFD / FDP 偏小 | 已修：局部变量的类型按**被调用方声明的返回类型**给出（`-> T`），签名先链接、函数体后链接，调用方排在被调用方之前也没有关系；不带接收者的名字只到模块级，两个同名模块级函数不猜；`PythonReturnTypeTest` 3 例、`PythonAmbiguousReturnTypeTest` 3 例 |
| 15 | P1 | Python 未注解的参数没有类型，函数体里对该参数的读看不见，ATFD / FDP 偏小 | 已修：参数按**调用点**定型 —— 调用方交出去的对象说明了参数是什么类型；调用点不一致时不猜。前端的顺序变成「签名 → 调用 → 参数定型 → 函数体」。`PythonGivenParameterTypeTest` 4 例 |
| 16 | P1 | **TypeScript / ArkTS 的 `type` 别名整体失踪** —— 别名既不进模型、也不报缺口，用 `type X = {…}` 定义 DTO 的工程里那个 DTO 根本不存在，NOC 少算、扇入扇出丢边、耦合度量看到的世界比代码小 | 已修：别名**自己写出形状**（对象类型、联合、集合、映射类型）时，它就是那个类型的名字，注册成 `STRUCT` 类型节点（对象的属性即其属性，别名所列的类型即其耦合）；别名**按名字指向别处已有的类型**时按 C 的 `typedef` 那样**展开**，同一个东西在模型里只有一个名字。别名的名字是类型的名字，导入别名不再被报成未使用的导入。**契约不需要扩展**。`TypeScriptTypeAliasTest` / `ArkTSTypeAliasTest` 各 4 例 |
| 17 | P1 | **类实现的接口被算成了它的祖先** —— `implements` 的边（Java / TypeScript / ArkTS，以及 Go 的隐式满足接口）与 `extends` 的边在模型里没有分别，继承族度量于是把接口算进了继承树：一个实现接口的类，DIT 与祖先数被接口灌大；接口的 NDD 与子树高度把实现者算成了子类 —— 而实现者其实**不继承接口的任何东西**（接口没有状态可继承），REFUSED_BEQUEST 也会因此误报 | 已修：**模型照记**（接口就是那个类的父类型，`INHERIT` 边在 —— 那是源码说的话），**度量层按「层次边」判**：两端同族（类↔类、契约↔契约）才算继承边，类↔接口是**守约**。类的树与契约的树因此是两棵独立的树，度量量的永远是类型所属的那一棵。**耦合没丢**：`CBO` / `FANIN` 仍算接口，`NOO` / `NOI` / `NNEW` 仍数着接口的操作。口径写进 `metric-definitions.md` §4 与 §11 第 31 条。`HierarchyMetricsTest` 5 例、`TypeScriptContractsTest` / `ArkTSContractsTest` 各 5 例 |
| 18 | P1 | **真实工程上的四个 Python 解析缺陷，样例工程照不出来** —— 两个互相调用的变量让解析器绕圈到栈用光（StackOverflowError，整库分析直接失败）；只有点号的路径（`...`）切分之后是空的，第一个段被读出来（IndexOutOfBoundsException）；被重写的方法被当成「歧义」而丢掉；每个对象都有的属性（`__class__` 等）被记成缺口 | 已修：守卫贯穿整条链（名字重复就走不动，类型**不知道**就跳过、不猜）；切不开的路径当作什么也没说；类自己先查，类没声明才**逐层**往基类找（第一个声明它的那层即停，更上层被替换不算第二候选）；Python 数据模型的属性表认下内建属性。真实工程（Python 3.15 标准库，2678 个文件 / 约 107.6 万行）上完整度从 66.19% 提到 66.93%，自洽的子包 `Lib/asyncio` 上调用解析率从 80.20% 提到 95.62%。`PythonRecursiveTypeTest` 4 例、`PythonOverrideTest` 2 例 |
| 19 | P1 | **自适应基线把零界当标定用** —— 分位数落在 0 时，判据里的 `x <= 0` / `x < 0` 永远不成立：规则不是被调准，而是被关掉，而且报告不吭声 | 已修：**零界不是标定**。自适应层在算出的界为 0 时改用学术基线，并在报告里写明为什么（样本不足时也写明）。真实工程（Python 3.15 标准库）上这一条保住了两条规则（`FEATURE_ENVY` 51 条、`GOD_CLASS_INFUSION` 8 条）。`BaselineTest` 新增 1 例 |
| 20 | P1 | **Python 把内建容器读成了它的元素类型** —— `list[Item]` 说的是标准库的列表，不是 `Item`：元素类型是列表**装着什么**，不是那个对象**是什么**。前端按元素类型读，于是持有列表的属性被定型成工程类型，容器上的调用（`items.append(item)`）变成对工程的调用，`-> list[Item]` 变成「返回 Item」 | 已修：内建容器（`list`/`dict`/`set`/`frozenset`/`tuple`/`bytearray`）读成容器本身 —— 与 Java 前端读 `List<Order>` 的口径一致；**元素类型不丢**：下标访问（`products[0].sku]` 仍按元素类型算数据访问，耦合度量照旧读得到元素。`PythonBuiltinTypeTest` 3 例 |
| 21 | P1 | **Python 把语言的异常体系当成工程类型去找** —— Python 3.15 的异常没有 Python 源码（`Exception`、`ValueError` 都在解释器里），`class MyError(ValueError)` 找不到工程内的同名类型就被记成缺口；而工程里真有一个同名类时，它被当成了那个类 | 已修：Python 3.15 的完整异常体系进内建基类集合，既不计引用也不记缺口；**模块自己声明或 import 了同名 → 仍算工程类型**。`PythonBuiltinTypeTest` |
| 22 | P1 | **Python 的模块级类型别名打断继承链** —— `Alias = Base` 之后，`class ThroughAlias(Alias)` 的基类找不到（事实里没有「赋了什么」），基类的方法也跟着丢，于是每个对基类方法的调用都是缺口 | 已修：模块级赋值的事实里记下右侧文本，前端顺着别名找类型；别名成环时停手（两个名字互指说明不了类型）。`PythonTypeAliasTest` 2 例 |
| 23 | P1 | **Python 把类交出去的方法记成缺失属性** —— `self.callback` 读的是绑定方法，源码和读属性一模一样；前端在属性里找不到这个名字，就报成缺口，尽管类里明明有这个名字 | 已修：类（含基类）以该名字持有成员 → 不是缺失属性；引用照记，方法不是数据，不算数据访问。真实工程实测：asyncio 子集的属性缺口从 125 降到 9。`PythonMemberReferenceTest` 1 例 |
| 24 | P1 | **Python 把「持有可调用对象的属性」上的调用记成缺失方法** —— `self.on_done()` 调的是属性里放着的东西，源码和调方法一模一样；前端只在方法里找名字，找不到就报缺口，尽管类里明明有这个属性 | 已修：属性也参与查找 → 不是缺失方法；引用照记，并且**记成一次数据访问**（属性确实被读了，否则它会被当成没人用）。真实工程实测：asyncio 子集的调用缺口从 22 降到 3。`PythonCallbackNameTest` 1 例 |
| 25 | P1 | **Python 把「类留给派生类的成员」记成缺口** —— 混入类里的 `self.acquire()` 调的是使用混入的那个类的成员，基类里读的 `self._selector` 也是派生类持有的；前端只在写下来的那个类里找名字，就报了缺口 | 已修：也看派生类 → 引用照记并算已解析，但**不画边**（说不清是哪个派生类持有它，错的边比没有边更糟）。`PythonMixinNameTest` 1 例 |
| 26 | P1 | **Python 把异常的语言属性记成缺失属性** —— `self.args` 来自 `BaseException`，是语言写的，不是工程写的；前端在属性里找不到，就报了缺口 | 已修：前端知道哪些类是异常的派生类（异常体系已经进了内建基类集合），异常的属性（`args`/`with_traceback`/`add_note`）算语言自己的。`PythonExceptionAttributeTest` 1 例 |
| 27 | P1 | **JavaScript 的类成员被记成包级** —— JavaScript 没有访问控制：语言知道的是声明待在哪里，不是谁能读到它；前端却对整个 JavaScript 方言一律返回包级，于是类里的成员全都记成了「只有本文件看得见」，`NPA` 在 JavaScript 上恒为 0 | 已修：**类里的成员记为公开**（语言不藏任何东西），`#` 开头的私有字段仍是私有的（语言唯一的访问控制），**文件作用域的声明仍记为包级**（语言把它绑在那个文件里）。真实工程实测（npm 的 `lib/` 目录，111 个文件）：82 个类型的 `NPA` 从 0 变成 305，暴露状态判据从 0 个命中变成 29 个（35.4%）。`JavaScriptVisibilityTest` 5 例 |
| 28 | P1 | **匿名类的字段被记成缺口** —— Java 的匿名类没有自己的名字，符号求解器也给不出一个：它把**包住它的那个类型**报成声明该字段的类型。前端于是到那个类型的属性里找这个名字，找不到，就报成缺口 —— 尽管名字就在那儿，写在访问所处的那个匿名类的体里 | 已修：前端去看包住访问的匿名类体（从里到外），名字在那儿就不是缺口 —— 引用照记算已解析，但**不画边**（模型里没有匿名类的归属，错的边比没有边更糟）。真实工程实测（JDK 25 的 `java.util`，369 个文件 / 10.1 万行）：未解析引用 729 → 493，完整度 99.03% → **99.34%**，其中 236 处是这一类。`JavaAnonymousClassTest` 2 例 |
| 29 | P1 | **度量没有绝对真值** —— 全仓 636 个测试里只有 32 个指标 id 带绝对值断言，**73 个一个都没有**；跨语言一致性测试断言的是「两种语言的同一个数相等」，所以只要所有前端**一致地**算错，它照样全绿 —— 数字准不准，靠的是「同一个数在两个地方相等」，而不是「这个数就是这个数」 | 已修：核心引擎用手工构造的模型给 **106 个指标 id 各配一个手算的期望值**，元测试 `everyMeasureHasAValueCountedByHand` 让「新增指标而不配真值」变成构建失败；八个前端各读一个小到能用铅笔核对的样例，把复杂度、嵌套深度、LOC/NLOC、可见性、访问器判定与耦合族断言成绝对值（`MetricGroundTruthTest` 系列，96 例）。书写过程中出现 9 处不符，逐条判定**全部是手算有误、实现无误**，即实现与口径相符 |
| 30 | P1 | **报告层只在一种语言上核对过** —— 命令行跑在 Java 的小样例上，把报告里的 51 个数与真值比对；另外七种前端的报告从未与任何东西比对过 —— 而报告正是数字到达读者的地方。把一个键写到了另一个实体名下，模型是对的、报告是错的，这种错在报告里看不出来 | 已修：命令行现在跑在**八个前端**各自的小样例上，报告的**八处**与手算真值比对：实体键集合、度量表、金字塔、关系、包、模型完整度、质量指数与缺陷。实测合计 **1206 个数**、**84 个实体键**，外加每个实体的度量键名；缺陷连同证据与判定轨迹一起比对，判定条件与证据对不上时同样会在这里露出来。写出真值时出现 1 处不符，逐条判定**是手算有误、实现无误**（JavaScript 样例里店铺的 NPA 手算成 1，实现给 2：该语言不写访问级别，两个属性都是 public）。 **Rust 后来也补上了这一层**（`RustReportGroundTruthTest`，3 例）：命令行在两个模块的 crate 上跑一遍，报告的八处与手算真值比对 —— **32** 个实体、**561** 个数与 **2** 条缺陷。写下这层真值找出核心的两个缺陷，是同一类：只看类型的成员、没看包的自由函数（系统的重复代码与成员的被调用数）。实测合计 **1767 个数**、**116 个实体键**。见《度量口径》§15 |
| 31 | P1 | **规则层没有自己的真值** —— 指标有手算真值（§14）、报告有八语言真值（§15），但**判据本身从没被核对过**：没有东西能说明一条规则该报的时候报、不该报的时候不报。一条永远不触发的规则，在报告里只是让缺陷列表短了一点，报告看上去完全正常 —— 这种错在报告里看不出来 | 已修：Java 规则集里的**每一条规则**都在自己的样例上触发一次 —— **33 条规则**（类型级 21 + 方法级 8 + 包级 3 + 架构层 1）、**47 个样例文件**、**七个样例根目录**；比对的是**精确集合**（多一条或少一条都红），级别、分值与证据里的每个数也逐条比对。实测 **76 条发现**，一次全部对上。写这层真值还查出 Java 前端只在**整个文件解析失败**时才上报解析问题，部分读懂的文件一声不吭 —— 模型里少了那个文件的一半类型，而报告不吭声；现在**解析问题一律上报**（`JavaParseProblemTest` 1 例，回退修复则红、恢复则绿）。这层管的是**查准方向**，查全率仍然未知（还是 F3）。见《度量口径》§16 |
| 32 | P1 | **规则层的真值只有 Java 有** —— 第 31 条把规则层的真值补上了，但那是 **Java** 的真值；其余七种前端各读各的事实，判据读错一个数，报告看上去完全正常 —— 缺陷要么多一条、要么少一条，没有别的迹象 | 已修（TypeScript）：同样的设计、同样的七组样例在 TypeScript 上再写一遍 —— **65 个样例文件**、**34 条规则**、**76 条发现**（`TypeScriptRuleGroundTruthTest` 8 例）。**三处与 Java 不同**：链长把**属性读取**也算作一环（同一段代码在 TypeScript 是 7 环、HIGH，在 Java 是 6 环、MEDIUM）；耦合把**返回类型**也算进去（`number` 是一个类型引用，Java 的 `int` 装箱成 `Integer`，都是多一）；**自己没有任何类型的包**被别的包依赖时也违反稳定抽象原则。见《度量口径》§17。**已修（JavaScript）**：同样的七组样例在 JavaScript 上再写一遍 —— **63 个样例文件**、**34 条规则**、**79 条发现**（`JavaScriptRuleGroundTruthTest` 8 例）。两个方言的规则集只差**两处**，都写了下来：未充分利用类型的判据看的是**导出**而不是接口（JavaScript 根本没有接口，文件交出去而没人用的类型都会被报出来），数据类的判据要**两个**访问器而不是四个。比 TypeScript 多两条发现：未导入样例里的那个类型也被报了出来，胶囊所在的包违反了稳定抽象原则（这门语言没有抽象类）。见《度量口径》§18。**已修（Python）**：同样的七组样例在 Python 上再写一遍 —— **64 个样例文件**、**34 条规则**、**99 条发现**（`PythonRuleGroundTruthTest` 8 例）。Python 的规则集与核心的规则集差**五处**，都写了下来：长参数表的判据紧一档（`nparam > 4`）、长函数的判据紧一档（`loc > 70`）、深嵌套的判据紧一档（`max_nesting >= 3`）、未充分利用抽象的判据看的是**抽象类**（Python 根本没有接口）、数据类的判据看的是**状态与行为**（Python 没有 getter/setter 的约定，只带属性和构造函数的类就是数据类）。比 TypeScript **多二十四条发现**：上帝类的十七个成员和调用它的客户端各带五个参数，都是长参数表；羡慕样例里的那个包和密集样例里的三个类型都是数据类；胶囊所在的包违反了稳定抽象原则（这门语言没有抽象类）。见《度量口径》§19。**已修（C 与 C++）**：同样的七组样例在 C 与 C++ 上再写一遍 —— **39 个样例文件**、**33 条规则**、**83 条发现**（`CxxRuleGroundTruthTest` 8 例）。C 与 C++ 的规则集与**核心**差两处（不必要耦合那条规则没有带过来 —— C 与 C++ 没有可以被判定为没用的 import，它有的是全局数据那条规则；数据类的档不看访问器），与 **Python** 差三处（长函数的判据松一档（`loc > 80`）、深嵌套的判据松一档（`max_nesting >= 4`）、长参数表的判据松一档（`nparam > 5`）—— 这三处核心与 C 与 C++ 一样），都写了下来。因此耦合那一组比 Python **少十八条发现**。写这层真值还钉住了**四条别的语言没有的语言事实**：类型的包是**第一个提到它的那个文件**所在的目录（前置声明也算提到），所以包样例与架构样例都围绕这个事实设计 —— 被依赖的那个包排在前面，环的两半在第三个目录里接起来；类型的大小是**各个成员的行的总和**，不是它声明的跨度；写在一行的调用链**第二环之后就断了**，因为解析器给同一行里的每个调用各自的身份；成员那块重复代码含声明它的那一行和函数体的那些行，**不含**收尾的大括号。见《度量口径》§20 |
| 33 | P1 | **规则层的真值还差两种前端** —— 第 32 条把 TypeScript、JavaScript、Python 与 C/C++ 的规则层真值补上了，但剩下的两种前端还没有自己的真值；判据读错一个数，留下的报告看上去完全正常 —— 缺陷要么多一条、要么少一条，没有别的迹象 | 已修（ArkTS）：同样的七组样例在 ArkTS 上再写一遍 —— **65 个样例文件**、**34 条规则**、**76 条发现**（`ArkTSRuleGroundTruthTest` 8 例）。ArkTS 的规则集是 TypeScript 的规则集改**三处**，都写了下来：长函数的判据松一档（`loc > 120`）、数据类的判据要**三个**访问器而不是四个、数据类升档的档要**六个**访问器而不是八个。发现与同一份代码在 TypeScript 里的发现一一对应。样例是用 ArkTS 官方编译器读的，65 个文件上它**一条诊断都没有报**。写这层真值还钉住了一条事实：组件的成员**还没有角色**（`build()` 与生命周期方法在模型里就是普通成员），所以普通类与接口的真值写下来了，组件的真值仍然开着。见《度量口径》§21。**还剩**：Kotlin 与 Go |
| 34 | P1 | **规则层的真值还差一种前端** —— 第 33 条把 ArkTS 的规则层真值也补上了，但 Go 仍然没有自己的真值；判据读错一个数，留下的报告看上去完全正常 —— 缺陷要么多一条、要么少一条，没有别的迹象 | 已修（Kotlin）：同样的七组样例在 Kotlin 上再写一遍 —— **65 个样例文件**、**34 条规则**、**104 条发现**（`KotlinRuleGroundTruthTest` 8 例）。Kotlin 的规则集与**核心**的规则集差**四处**，都写了下来：长参数表的判据紧一档（`nparam > 4`）、上帝类的判据只要三个外来数据的属性（核心是五个）、数据类的判据只要三个访问器（核心是四个）、数据类升档的档只要八个属性和六个访问器（核心是十个和八个）。比 TypeScript 多三十条发现，数量不同的三条规则各自说明了原因：上帝类的十七个成员和调用它的客户端各带五个参数，都是长参数表（多十八条，因为五个参数在 Kotlin 里是长参数表，在 TypeScript 里不是）；五个只带属性的类都是数据类（多五条，因为编译器会给属性写访问器）；八个只转发一个方法的类都是中间人，而 TypeScript 里转发方法的那个类不再是中间人（多七条，因为编译器会给每个类写构造函数，而这个构造函数是一个成员）。写这层真值还钉住了**六条语言事实**：编译器给每个类写构造函数，这个构造函数是一个成员；编译器给属性写访问器，这个访问器是一个成员；伴生对象的成员属于伴生对象；语言写的构造函数也是一次调用；调用链只用调用搭起来；类型的复杂度算上构造函数。见《度量口径》§22。**还剩下**：还开着的前端只有 Go 一种 |
| 35 | P1 | **规则层的真值还差一种前端** —— 第 34 条把 Kotlin 的规则层真值也补上了，但 Go 仍然没有自己的真值；判据读错一个数，留下的报告看上去完全正常 —— 缺陷要么多一条、要么少一条，没有别的迹象 | 已修（Go）：同样的七组样例在 Go 上再写一遍 —— **56 个样例文件**、**32 条规则**、**103 条发现**（`GoRuleGroundTruthTest` 8 例）。Go 的规则集与**核心**的规则集差**七处**，都写了下来：数据类的判据不要访问器（Go 没有 getter 的约定）、深嵌套的判据紧一档（`max_nesting >= 3`）、扭曲层级的判据只要三层的深度（`dit > 2`）、长函数的判据紧一档（`loc > 70`）、长参数表的判据紧一档（`nparam > 4`）、传统破坏者的判据看接口（`is_interface == 1 and noi >= 1 and nnew == 0`）、工具类的判据不要静态成员（Go 根本没有静态成员）。核心的两条规则没有带过来（拒绝继承与不必要耦合），核心没有的一条带了过来（全局数据）。写这层真值还钉住了**十二条语言事实**：类型的包就是它所在的目录；类型的成员是方法、属性是字段；语言约定的构造器（`NewXxx`）是包级的自由函数而不是成员；访问器看方法体而不是名字；接口的方法是接口的成员；Go 的层级是接口的嵌入，所以内嵌同一个接口的两个类型是兄弟，而内嵌结构体只是属性不是边；方法的接收者不算参数；成员那一行的归约保留每个标识符的长度；调用链只用调用搭起来；耦合把返回值的类型也算进去；类型的大小是各个成员的行的总和；自己没有任何类型的包被别的包依赖时也违反稳定抽象原则。**还剩下**：规则层现在八种前端都有真值了；**查全率** —— 真实工程该有却没有的发现 —— 仍然未知，那还是 F3。见《度量口径》§23 |
| 36 | P1 | **圈复杂度在八种语言里不是同一个数** —— 度量口径写着「`try` 块本身不是判定点」且「八种前端一致」，而 TypeScript 家族把 `try` 块与 `switch` 语句本身也算成了判定点、Kotlin 把 `try` 块算成了判定点，于是同一份代码在 Java 里是 3、在 TypeScript 里是 5；这个度量又喂给类型的权重，于是差别一路传到了上帝类那条规则与复杂函数那条规则 | 已修：TypeScript 家族把嵌套层级与判定点拆开（`switch` 与 `try` 开一层嵌套，但不是判定点），Kotlin 不再把 `try` 算成判定点；八种前端现在各带一个自己的测试说明这一点 —— `JavaDecisionTest`、`CxxDecisionTest`、`TypeScriptDecisionTest`、`JavaScriptDecisionTest`、`ArkTSDecisionTest`、`PythonDecisionTest`、`KotlinDecisionTest`、`GoDecisionTest`，八种语言同一份代码合计 27 例 —— 实测数字在八种语言里完全一致。见《度量口径》§0.3 与欠缺清单 D70 条 |
| 37 | P1 | **每个度量都在每种语言里被查了一遍，查出一个真缺陷** —— 105 个度量 id 里有 54 个在每个前端的真实样例上带着绝对期望值，其余的只在核心那个手工模型上验过；而手工模型即使被前端填错，也没人会发现。九种前端之间更没有把整套度量拿来互相比对过 | 已修复：模块 `arch-analyzer-audit` 用九种语言读同一个跨语言程序，把它的**每一个**实体的**每一个**度量的值都记下来 —— **208 格、1872 个数** —— 它的测试把这张表和九个前端的实际输出逐格比对，核对注册表里的每个度量都在表里（以后加的度量没进表，构建就失败），并把每个度量在每种语言里都算一遍，确保没有一个抛异常或者返回一个不是数的值。审计查出**一个真缺陷**：Kotlin 里编译器为属性写出的访问器没有记下对属性的访问，于是 Kotlin 类型的内聚是按比其余七种语言更少的关系算出来的 —— 样例的紧内聚在 Kotlin 下是 1/15，在其余语言下是 1/1。已修，Kotlin 模块的真值数字也重新手算了一遍。审计还记下了表里那些**语言的事实**：构造函数在四种语言里是成员，实例的属性在三种语言里是公开的，编译器在 Kotlin 里为每个属性写出访问器，命名空间在 C++ 里站在文件之上，而 **JavaScript 绑不上「编译器推不出类型的接收者」**，所以整族耦合度量在那里是 0 —— 这是语言的事实而不是缺陷，现在写下来了（D10）。详见《度量审计》 |
| 38 | P1 | **审计的程序太小，说不了它没碰到的那些度量** —— 继承族、枚举、全局量、重复代码在第一个程序的每种语言下都是 0，而 0 之间的比对分不出「算错了的前端」和「算对了的前端」。审计模块的样例虽然写成了九种语言，但里面只有两个类型和一个协作对象 | 已修复：审计模块现在有**第二个**程序 —— 形状 —— 写成九种语言：三层继承、一个契约和实现它的类型、一个枚举、模块的计数器、一个递归、两个同体成员、一次跨包调用。它的表有 **807 格、7193 个数**，覆盖十七个实体，守着同样的四条（每种语言里每个实体的每个度量都要等于表里的值、注册表里的每个度量都要在表里、每种语言跟 Java 不同的格数要钉住、每个度量都要算一遍且没有一个抛异常或者返回不是数的值），Java 程序里的真值在 `ShapesGroundTruthTest` 里手算：十个类型、十个成员、四十二行、五次调用、一个判定、三层继承、一个契约、一个枚举、七行的复制、一次跨包调用。第二个程序查出**两个真缺陷**：四个前端解析不了对继承成员的调用（D73），以及 Python 和 TypeScript 家族把库里的基类记成了模型里的缺口（D74）。现在这个程序的缺口数在九种语言下都是 0。见《度量审计》§3.3、§3.4 |
| 39 | P1 | **Rust 完全没支持** —— 工具读八种语言，而 Rust 恰恰是那些最常被要求做分析的系统的语言 | **已修。** 路线量过了，Rust 的模型口径在写前端之前就定下来了，前端也已经存在：模块 `arch-analyzer-rust`，本工具的第九个前端。`grammars-v4` 的 ANTLR 文法被内置进来，并在 **28 个真实 crate、586 个文件、185,272 行** 上量过：打上那六处写在文法文件里的补丁之后，它读得懂 **92.7 %** 的文件；它读不懂的那些写法（`macro_rules!` 的关键字元变量、Rust 1.79 的关联类型上界等等）被数出来、被报成模型的缺口，而不是被藏起来。Rust 逼出来的两个决定写进了度量口径的第 24 章：`impl` 块不是一个类型，trait 是承诺而不是祖先。Rust 是审计表里的**第九列**（807 格，其中 74 格与 Java 那一列不同，每一格都有解释），别的语言没有的那些能力（承诺与承诺的值、泛型类型、生命周期、宏、`match`）由 `RustFeatureGroundTruthTest` 守着，规则也有自己的真值（`RustRuleGroundTruthTest`，8 例、44 个样例文件、32 条规则、**106 条发现**）。**Rust 规则集里的每一条规则都在自己的样例上触发。** 其中两条要补别的语言不用补的东西：调用链（前端一条也不保存，`MESSAGE_CHAINS` 于是永远不触发）与兑现了另一个承诺的承诺那条边（模型里没有，`TRADITION_BREAKER` 与 `DISTORTED_HIERARCHY` 于是永远不触发）。两处都已补上。 |

| 40 | P1 | **混合的 ArkTS 工程里写成 TypeScript 的那一半整体丢失** —— ArkTS 的前端只读这门语言的文件，于是把部分代码写成 `.ts` 的工程丢了整包与整类型 | **已修。** 前端现在读两种扩展名的文件，相对 import 按编译器自己的顺序解析到 `.ets` 文件或 `.ts` 文件；声明文件（`.d.ts`）只写出形状、不写实现，所以不读。回归测试 `ArkTSMixedProjectTest`（4 例）；把修法关掉后 4 例中 2 例失败（D207） |

| 41 | P1 | **TypeScript 工程的配置从来没被读过** —— 编译器的选项写死，于是带着 `tsconfig.json` 的「paths」别名的 import 指不到任何东西：没有类型、没有调用、没有耦合，也没有缺口 | **已修。** 脚本用编译器自己读工程的 `tsconfig.json`，把 `baseUrl`、`paths`、`jsx` 喂给编译器的选项，import 的事实也用同一套别名规则解析。回归测试 `TypeScriptPathAliasTest`（4 例）；把修法关掉后 4 例中 3 例失败（D208） |

| 42 | P1 | **JSX 元素不是调用** —— React 的标记不是调用表达式，但它就是一次调用：元素 `<OrderCard order={order} />` 构造了组件 OrderCard，而体遍历只认自己会的那几种调用形态 | **已修。** 体遍历现在认 JSX 元素，并把它读成对它所指组件的一次调用：标签指向工程里的类型就是构造那个类型，标签指向工程里的成员就是调用那个成员。回归测试 `TypeScriptJsxTest`（4 例）；把修法关掉后 4 例中 2 例失败（D209） |

| 43 | P1 | **这门语言的模块只按一种写法读** —— 写成 CommonJS 的工程用 `module.exports` 交出自己的类型、用一次 `require` 调用够到它需要的模块，barrel 则用带模块说明符的导出声明交出另一个模块的名字；提取器只读 `ImportDeclaration`，于是 CommonJS 工程里的类型没有暴露，「未被充分利用的接口」判据在它们身上永远触发不了，JavaScript 工程里相对的 `require` 也从来找不到它指名的 `.js` 文件 | **已修。** 这门语言 import 的每一种写法都被读了：`require` 的调用是一次 import，带着它绑定的名字；`module.exports` 与 `exports.Name` 是文件交出名字的方式（所以它交出的类型是已暴露的）；`import x = require(...)` 是一次 import；`require` 绑定而没人用的名字是未使用的 import；带模块说明符的 `ExportDeclaration` 是对 barrel 背后模块的一次 import。真实工程实测（一个 npm 库，109 个文件）：已暴露的类型从 **0** 个变成 82 个里的 **78** 个，「未被充分利用的接口」从 0 条涨到 **59** 条，发现从 **202** 条变成 **261** 条。回归测试 `TypeScriptCommonJsTest`（7 例）；把修法关掉后 7 例中 3 例失败（D210） |

| 44 | P1 | **JavaScript 工程报出了语言本身没有的缺口** —— 有三类：语言给每个对象都带的属性（`constructor`）被在该类型的属性里找了一圈，没找到；持有函数的属性（`this.#handler`）是类的**成员**，它也被当成属性找了；绑定模式绑定的名字（`const { bold } = this.library`）被当成了工程里的声明，于是对它的调用被记成对工程的调用。语言没有的缺口是对工程的一句谎话 | **已修。** 语言给每个对象的属性属于语言，所以读它被计数并判定为已解析；类（或它继承的类）以**成员**的身份持有的名字就是类的成员，所以它不在属性里并不是缺口 —— 引用被计数并判定为已解析，而且**不画边**（成员不是数据）；绑定模式绑定的名字是函数体里的名字，而不是工程的声明，与参数和变量一样，所以这样的调用**根本不计数**。真实工程实测（一个 npm 库，109 个文件）：未解析的引用从 **52** 条降到 **14** 条，模型的完整度从 **0.9733** 升到 **0.9927**；工程的类型、已暴露的类型、边、发现与 QDI 一条没动。回归测试 `JavaScriptFalseGapTest`（3 例）；把实现关掉后 3 例全失败（D212）。**还剩下的**：交出函数的模块（D213）、派生类持有的成员（D214），以及导入方换名绑定的 CommonJS 模块的基类（D215） |

### 7.2 已知而未修（写在这里，不藏着）

| # | 级别 | 发现 | 决定 |
|---|---|---|---|
| 1 | P1 | `ATFD_W` 只有 Java / Kotlin 能产生访问器侧的权重，其余五种语言恒为 `2 × ATFD` | 没有任何规则使用这个度量，缺陷判定不受影响；先写进已知限制，补齐要改五个前端的访问器识别 |
| 2 | P1 | JavaScript 的 `UNDERUTILIZED_INTERFACE` 恒不命中（JS 没有接口语法） | **本轮已修**：模型契约升到 `archanalyzer.model.v4`，类型多了一个「是否导出」的事实（度量 `IS_EXPORTED`），TypeScript / JavaScript / ArkTS 三个前端读 `export` 修饰符与文件末尾的 `export { Name }` 语句填它；JavaScript 的判据因此改成 `is_exported == 1 and fanin == 0 and nom >= 1`，样例上实测命中 3 条 |
| 3 | P2 | Go 的「自有数据」判定不走继承链（core 约定走） | 不致错，而 Go 的规则层真值给出了原因：Go 的层级就是接口的嵌入，而接口不带字段；结构体的嵌入仍然只是属性、不画继承边（D38），所以根本没有状态可跟。维持现状 |
| 5 | P2 | 「缺口判定」在六种前端里是六种实现 | **判定本身统一不了** —— 什么算缺口取决于这门语言能知道什么（TypeScript / Kotlin 用文件期望的类型集合，Go 用包限定符，Java 用符号求解结果，C/C++ 用外部类型名单，Python 只在 owner 已知是工程内类型时才记），那是语言的事实。**能统一的一半已统一**：缺口的**措辞**由引用的**种类**决定，集中在 core 的 `GapReason` 一处，前端只报「种类、位置、名字」，于是同一处缺口在八种语言里读起来是同一句话，缺口按种类分开计数，跨语言比的是同类比同类。六种口径写在 `metric-definitions.md` §0.5 与 §11.18 |
| 6 | P1 | **模型是所有东西的地基 —— 它还缺一件事实** | **A1 本轮已修**：契约升到 v3，多了一类边（`GLOBAL_ACCESS`，说清哪个成员读了哪个全局变量），有全局变量的七个前端都记录它，GAGD 族（`GAGD`、`GLOBAL_ACCESSES`、`CROSS_PACKAGE_GLOBAL_ACCESSES`）与判据 `GLOBAL_DATA_ACCESS` 都从它算出来。**A2 仍在**：暴露状态的判据在现状下加不了（`NPA` 算得出来，但同一个阈值在不同语言里含义不同）。本轮在真实工程上复测过：同一判据（`npa >= 3 and noa == npa and nom <= 2`）在 Python 3.15 标准库的 9220 个类型里命中 626 个（6.79%），结论不变。两件都写进了 `gap-list.md` 的 A 节 |
| 7 | P1 | **暴露状态的测量用的是旧的度量 id** | 已修：改用 `npa` 与 `noa` 重新实测，数字按当前代码给出 |
| 8 | P2 | **C/C++ 只按 `std::` 限定名前缀排除外部类型** —— libstdc++ 的实现细节命名空间（`__gnu_cxx` / `__cxxabiv1`）与通过 `-I` 引入的第三方头文件类型仍会进模型 | **本轮已修**：游标带上了它所在文件的路径，**声明在工程之外的类型不再进模型**。真实 libstdc++ 实测：4 包 / 33 类型降到 2 包 / 1 类型；带第三方头文件的工程从 2 类型 / 完整度 75% 降到 1 类型 / 100% |

### 7.3 四份设计报告

| 维度 | 文档 |
|---|---|
| 按语言 | [`design/01-language-frontend-design.md`](design/01-language-frontend-design.md) |
| 按指标 | [`design/02-metric-design.md`](design/02-metric-design.md) |
| 按坏味道 | [`design/03-smell-design.md`](design/03-smell-design.md) |
| 按使用方式 | [`design/04-usage-design.md`](design/04-usage-design.md) |

四份都是**中文在前、英文在后**，里面的数字全部取自代码与实测报告。

## 8. 准确性核查：这些数字能不能信

八种语言都跑通之后，下一个问题是**模型里的数字能不能信**。为此 core 加了 `audit` 子命令：
`arch-analyzer audit -s <源码目录> --lang java -o accuracy.json --html accuracy.html`

它报三组数字，**一条缺陷都不报，也不改任何阈值**：

1. **每一类引用的解析率** —— 类型引用、属性访问、方法调用、继承，四类分开报。
   「哪个度量依赖哪一类引用」是**实测**的：把某一类引用从模型里拿掉重算，值变了的度量就是依赖它的度量。
2. **没解析出来的引用清单** —— 文件、行号、名字、原因，上限 500 条。
3. **每个度量的可计算性** —— 算得出来的实体数、值为零的个数、最小 / 中位 / 最大值。

结论只有三种：`COMPLETE`、`INCOMPLETE`、`UNMEASURED`。
最后一种专门回答「前端根本没统计这一类引用」—— 它与「找了、没找到」是两回事，不能混。
八个前端现在都**声明**自己统计了哪几类引用，这句话才有意义。

这套核查当场查出了它自己的缺口：八个前端里有七个只统计了部分类别，
于是属性访问与方法调用的解析率从来没有被量过。现在八种语言四类都数。

**一个真实的缺口也是核查查出来的**：Kotlin 样例此前 429 次引用里有 5 次没解析，
因为编译器隐式生成的默认构造器没有建模（口径见《度量口径》§11.14）。它现在进模型了，
八个语言在核查里都是 COMPLETE。


---

## 9. 第九种语言：Rust

Rust 先评估，后动手。评估写在 `rust-support.md` 里，它在前端写第一行代码之前就定下两件事：

- **`impl` 块不是一个类型** —— 它的成员属于它所实现的那个类型，trait 实现画出类型与 trait 之间的那条边；
- **trait 是承诺，不是父类** —— 模型把它当作 `INTERFACE` 类的类型，核心把承诺挡在类的树之外，
  因此 Rust 的继承族只数 trait。

解析器是量出来的，不是选出来的：`grammars-v4` 的 ANTLR 文法被 vendored、生成，
跑过 **28 个真实 crate 的 586 个文件**（185,272 行），原样读对 **86.9 %** 的文件，
打上六处机械补丁之后是 **92.7 %**。补丁就在模块的文法里，每一处都写在文件里。

交付的东西：

| 交付物 | 在哪里 |
|---|---|
| 前端 | 模块 `arch-analyzer-rust`：模型构建器、类型读取器、解析器、复杂度计数器 |
| 规则集 | `rust-flaws.yml`，核心的 32 条规则，配上 Rust 改掉的阈值与判据 |
| 度量口径 | 《度量口径》的 §24 |
| 跨语言测试 | 审计表里的第九列：807 格，其中 74 格与 Java 不同，每一个都是 Rust 的事实 |
| 模型的真值 | `RustModelGroundTruthTest`、解析器的真值，以及别的语言没有的那些 Rust 能力的真值 `RustFeatureGroundTruthTest` |
| 规则的真值 | `RustRuleGroundTruthTest`：规则的样例，以及它们必须报出的发现 |

极限是解析器的极限，而且写在明处：文法读得懂那 28 个 crate 里 92.7 % 的文件，而且没有文件因为解析失败而丢掉，
Rust 2024 的语法不被读。tree-sitter 这条路留着，等某个项目需要它时再走。
