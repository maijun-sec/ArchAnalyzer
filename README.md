# ArchAnalyzer：架构与设计质量分析器 / ArchAnalyzer: An Architecture and Design Quality Analyzer

> 中文在前，英文在后。文中所有数字都取自代码与实测报告，不取自记忆。
> Chinese first, English after. Every number in this document comes from the code and from measured reports.

---

# 第一部分 · 中文

# ArchAnalyzer

面向多语言的**架构与设计质量分析器**。核心思路来自 inFusion：
把「好的设计原则」形式化为**基于度量的布尔判定规则**，让设计缺陷可以被自动、量化、可下钻地检出。

当前状态：**Java、C/C++、Python、TypeScript、JavaScript、ArkTS、Kotlin 与 Go 八个前端都已跑通**，共用同一套度量、判定与质量模型。

| | 数量 | 说明 |
|---|---|---|
| 度量 | **109 个度量计算器**（105 个不重复的度量 id） | SIZE / COHESION / COUPLING / INHERITANCE / 形态 / 关系 / 跨过程 / 包形态 / 系统级 / 可见性 |
| 坏味道 | **30 种**（29 条规则 + 架构层的循环依赖） | 超过 inFusion 的 24 种 |
| 语言前端 | Java（java-parser）、C/C++（libclang）、Python（CPython ast）、TypeScript / JavaScript（TS 编译器）、ArkTS（ArkTS 官方编译器）、Kotlin（Kotlin 编译器）、Go（内置 ANTLR 文法，含 Go 1.18 泛型） | 平级、主代码互不引用，只共享 core（仅测试域互相依赖） |
| 报告 | JSON（机器契约）+ HTML（自包含评审页） | 同一份数据的两种看法 |
| 测试 | 772 个 | core 151 / java 55 / cxx 75 / python 102 / typescript 148 / arkts 76 / kotlin 81 / go 84（含跨语言一致性核对、模型往返无损核对、105 个指标 id 的绝对真值核对、八种语言报告层的 1206 个数与 Java / TypeScript 两门语言 29 条规则在 134 条发现上的逐条核对） |

> **度量口径**：每个度量的定义、文献出处与有意为之的偏差，写在
> [`docs/度量口径.md`](docs/度量口径.md)。阈值标定过程也记在同一份文档里。
> 每个度量与每条坏味道的**出处**逐条列在 [`docs/度量依据.md`](docs/度量依据.md) 里。

---

## 1. 目录结构

`@
ArchAnalyzer/
├── pom.xml                        # parent aggregator（聚合 + 统一依赖版本）
├── arch-analyzer-core/            # 语言无关核心（不含任何具体语言的代码）
│   ├── model/                     #   FAMIX 式中间模型
│   ├── frontend/                  #   SourceFrontend SPI + ServiceLoader 发现
│   ├── metrics/                   #   度量引擎与 109 个度量计算器（105 个不重复 id）
│   ├── detection/                 #   表达式语言、规则加载、判定引擎
│   ├── quality/                   #   质量模型与 QDI
│   ├── architecture/              #   包图、循环依赖
│   ├── analysis/                  #   流水线编排
│   ├── cli/                       #   命令行入口（语言无关）
│   ├── report/                    #   JSON 与 HTML 报告写出
│   ├── src/main/resources/rules/     #   ★ Java 规则与阈值全部外置为 YAML
│   └── src/main/resources/baselines/ #   ★ 阈值基线文件（学术基线 + 项目自适应基线）
├── arch-analyzer-java/            # Java 前端（java-parser）
│   ├── src/test/resources/sample/ #   样例工程（真阳性一组）
│   └── src/test/resources/clean/  #   真阴性样例（干净的代码必须不被报）
├── arch-analyzer-cxx/             # C/C++ 前端（libclang，FFM 绑定）
│   └── src/main/resources/rules/  #   ★ C++ 专属规则集（27 条）
├── arch-analyzer-python/          # Python 前端（CPython 自带 ast）
│   └── src/main/resources/rules/  #   ★ Python 专属规则集（28 条）
├── arch-analyzer-typescript/      # TypeScript / JavaScript 前端（TS 编译器，第一个进程外前端）
│   └── src/main/resources/rules/  #   ★ 两份专属规则集（各 28 条）
├── arch-analyzer-arkts/           # ArkTS 前端（ArkTS 官方编译器，独立模块）
│   └── src/main/resources/rules/  #   ★ ArkTS 专属规则集（28 条）
├── arch-analyzer-kotlin/          # Kotlin 前端（嵌入 Kotlin 编译器，形态 A）
│   └── src/main/resources/rules/  #   ★ Kotlin 专属规则集（28 条）
├── arch-analyzer-go/              # Go 前端（内置 ANTLR 文法，形态 A，含 Go 1.18 泛型）
│   └── src/main/resources/rules/  #   ★ Go 专属规则集（26 条）
├── tools/libclang/                #   libclang 18.1.1（win_amd64），不入库；目录为空时回落到系统 libclang
├── docs/
│   ├── C++前端接入指南.md          #   C++ 前端的实现记录与实测 ABI 结论
│   ├── 语言前端路线图.md            #   ★ 下一轮语言支持清单与前端形态契约
│   ├── 度量口径.md                  #   ★ 每个度量的口径、文献出处与偏差声明
│   ├── 度量依据.md                  #   ★ 出处台账：每个度量与每条坏味道的出处（三档）
│   ├── gap-list.md                  #   ★ 欠缺清单：还差什么、卡在哪、代价多少
│   └── design/                     #   ★ 四份设计报告（每个一份，中英双语）
│       ├── 01-语言前端设计报告.md    #   按语言：八种语言各一节 + 横向对照
│       ├── 02-指标设计报告.md        #   按指标：109 个计算器、105 个 id、四种作用域
│       ├── 03-坏味道设计报告.md      #   按坏味道：29 条规则 + 架构层 1 条 + 跨语言差异
│       └── 04-使用方式设计报告.md    #   按使用方式：CLI / 库 / CI / 契约 / 环境要求
└── build/                         # 构建产物与报告输出
`@

**新增一种语言 = 新增一个模块 + 一个 SPI 注册文件**。core、CLI、报告层零改动。

---

## 2. 分层与依赖方向

`@
   ┌─────────────────────────────────────────────────────────┐
   │  语言前端层   java / cxx / python / ts / js / ets       │
   │               kotlin / go                               │
   │  职责：源码 → 中间模型投影。不算度量、不做判定。           │
   └───────────────────────────┬─────────────────────────────┘
                               │
   ┌───────────────────────────▼─────────────────────────────┐
   │  核心层   arch-analyzer-core                           │
   │                                                          │
   │   model/       FAMIX 中间模型（Type/Method/Field +      │
   │                ACCESS/CALL/REFER/INHERIT 四类边）        │
   │   metrics/     109 个度量（SIZE / COHESION / COUPLING /  │
   │                INHERITANCE / 形态 / 关系 / 包形态 / 系统）        │
   │   detection/   规则表达式语言 + 规则加载 + 判定引擎       │
   │   quality/     质量模型 + QDI                            │
   │   architecture/ 包依赖图 + 循环依赖                     │
   └─────────────────────────────────────────────────────────┘
                               │
   ┌───────────────────────────▼─────────────────────────────┐
   │  规则与阈值   resources/rules/*.yml（可审查、可版本化）   │
   │  每个前端自带一份，语言相关的判据差异留在规则文件里        │
   └─────────────────────────────────────────────────────────┘
`@

---

## 3. 构建与运行

`@powershell
# 构建（含全部单元测试）
$env:M2_HOME='D:\development\apache-maven-3.10.3'
$env:JAVA_HOME='D:\development\jdk-25.0.2'
$env:PATH="$env:M2_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
Set-Location 'D:\workspace\ArchAnalyzer'
& "$env:M2_HOME\bin\mvn.cmd" -B install
`@

CLI 入口在 core 里（语言无关），把前端 jar 放进 classpath 即可：

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-java\target\arch-analyzer-java-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-python\target\arch-analyzer-python-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-typescript\target\arch-analyzer-typescript-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-arkts\target\arch-analyzer-arkts-0.1.0-SNAPSHOT.jar;' +
      '<jackson / snakeyaml 等依赖>'

# C++ 工程（同时产出 JSON 与 HTML）
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx -o build\report-cxx.json --html build\report-cxx.html

# 有编译数据库的工程：按各文件自己的编译参数解析
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx --compile-commands build\compile_commands.json `
     -o build\report-cxx.json

# Java 工程
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\report-java.json

# Python 工程（前端会调用本机的 CPython 解释器来解析源码）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <python 源码目录> --lang python -o build\report-python.json

# TypeScript 工程（编译器随前端 jar 一起走，前端会解包后用 node 跑）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <ts 源码目录> --lang typescript -o build\report-typescript.json

# 查看已注册的前端
java -cp $cp io.archanalyzer.core.cli.Main frontends

# 把一个前端看到的模型写成语言无关的 JSON（异语言前端写的是同一种格式）
java -cp $cp io.archanalyzer.core.cli.Main dump-model `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\model.json

# 直接分析一个模型（规则按模型里的语言取）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     --model build\model.json -o build\report.json --html build\report.html

# 准确性核查：符号解析准不准、没解析出来的地方在哪、哪些度量靠得住
java -cp $cp io.archanalyzer.core.cli.Main audit `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\accuracy.json --html build\accuracy.html
`@

CLI 选项：

| 选项 | 说明 |
|---|---|
| `-s, --source <dir>` | 源码根目录（必填） |
| `-o, --output <file>` | JSON 报告输出路径（机器可读契约） |
| `--html <file>` | HTML 报告输出路径（自包含单页，可直接打开） |
| `--rules <file>` | 使用自定义规则文件；同目录下的 `architecture.yml` 会被一并读取 |
| `--lang <id>` | 强制使用某个前端（`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`） |
| `--compile-commands <file>` | 读取 CMake 生成的 `compile_commands.json`，按各文件自己的编译参数解析 |
| `--exclude <path>` | 跳过这个路径片段（可重复）。构建产物目录（`target` / `build` / `out` / `dist` / `node_modules` / `__pycache__` / `.git` 等）默认已排除 |
| `--model <file>` | 分析一个模型文件（由异语言前端写出的 `archanalyzer.model.v4`） |
| `--fail-on-high` | 检出 HIGH/CRITICAL 时退出码为 1（用于 CI） |
| `--fail-on <severity>` | 按严重度设门禁：`HIGH` / `CRITICAL` / `MEDIUM` / `LOW` / `ANY`（不区分大小写）；`HIGH` 含 CRITICAL，与 `--fail-on-high` 同义 |
| `--max-findings <n>` | 缺陷数大于 n 时退出码为 1；0 表示有缺陷就失败 |
| `--architecture-only` | 只跑架构层（`architecture.yml` 的结构性规则），不报设计缺陷 |
| `--baseline <x>` | 阈值基线：`academic`（默认，学术基线）、`adaptive`（按被测项目自身的分位数）、或一个基线 YAML 文件的路径 |
| `--quality-model <file>` | 质量模型文件：设计属性到质量属性的映射与各属性权重；默认用工具自带的 `quality-model.yml` |
| `--save-snapshot <file>` | 把本次运行写成快照（历史基线：缺陷清单、当时生效的阈值、QDI、项目规模） |
| `--snapshot <file>` | 与上一次快照对比 |
| `--only-new` | 只报快照里没有的缺陷（需要 `--snapshot`；配合 `--fail-on HIGH` 就是机制分析推荐的 CI 门禁） |
| `--probe <n>` | 准确性核查时每个度量看多少个实体（用来量「这个度量依赖哪类引用」），0 表示跳过 |

### 两份报告，一份数据

| | JSON（`-o`） | HTML（`--html`） |
|---|---|---|
| 用途 | 机器可读契约：CI 门禁、回归对比、外部工具消费 | 人读的评审页：总览、金字塔、质量、缺陷清单、热点、依赖、度量 |
| 内容 | `system` / `modelCompleteness` / `thresholdBaseline` / `qualityModel` / `pyramid` / `relations` / `packages` / `qdi` / `flaws` / `metrics` | 同一份数据的分节呈现，每条缺陷可下钻到「条件 / 实际值 / 阈值」 |
| 依赖 | 无 | 无（样式、脚本、数据全部内联，双击即可打开） |

---

## 4. 规则文件（阈值全部外置）

| 文件 | 条数 | 覆盖的缺陷 |
|---|---|---|
| `core rules/class-flaws.yml` | 19 | God Class、God Class（inFusion 口径）、Blob Class、Data Class、Schizophrenic Class、Distorted Hierarchy、Unnecessary Coupling、Underutilized Interface、Excessive Coupling、Data Clumps、Refused Bequest、Tradition Breaker、Middle Man、Utility Class、Duplicated Code、Significant Sibling Duplication、Divergent Change、Speculative Generality、Shotgun Surgery |
| `core rules/method-flaws.yml` | 7 | Feature Envy、Intensive Coupling、Long Method、Complex Method、Long Parameter List、Message Chains、Deep Nesting |
| `core rules/package-flaws.yml` | 2 | SAP Breaker、Unstable Dependencies |
| `cxx rules/cxx-flaws.yml` | 28 | 与上面一一对应，判据按 C/C++ 语义调整 |
| `python rules/python-flaws.yml` | 29 | 与上面一一对应，判据按 Python 语义调整（缩进、参数、属性） |
| `typescript rules/typescript-flaws.yml` | 29 | 与上面一一对应，判据按 TypeScript 语义调整（属性访问、类成员） |
| `typescript rules/javascript-flaws.yml` | 29 | 与上面一一对应，判据按 JavaScript 语义调整（无接口、无访问器惯例） |
| `arkts rules/arkts-flaws.yml` | 29 | 与上面一一对应，判据按 ArkTS 语义调整（`build()` 是 UI 构建方法） |
| `kotlin rules/kotlin-flaws.yml` | 29 | 与上面一一对应，判据按 Kotlin 语义调整（`val`/`var`、`data class`） |
| `go rules/go-flaws.yml` | 27 | 与上面一一对应；Go 没有实现继承，`REFUSED_BEQUEST` 不适用而删除，其余按 Go 语义改判据 |
| `core rules/architecture.yml` | — | 架构层（结构判定）的阈值 |

阈值住在基线文件里，规则按名字引用它：

| 文件 | 说明 |
|---|---|
| `core baselines/academic-baseline.yml` | 学术基线（**10 个**常量）：FEW=5、VERY_HIGH=47、TIGHT_COHESION=0.333、WOC_GOD_CLASS=65、ATFD_FEATURE_ENVY=5、LAA_FEATURE_ENY=0.333、CYCLOMATIC_HIGH=10、LOC_BLOB_CLASS=1000、DEPTH_HIERARCHY_MAX=6、CPFD_MANY=3；每个常量都写明出处 |

规则里的 `${VERY_HIGH}` 在读规则文件时就替换成数字 —— 引用一个谁也没定义过的常量是错误，
不是零。命令行用 `--baseline academic|adaptive|<file>` 选基线：`adaptive` 把三个阈值换成
被测项目自身的分位数（VERY_HIGH 取 WMC 的 P90、FEW 取类级 ATFD 的 P90、TIGHT_COHESION 取
TCC 的 P10；样本不足时回退到学术基线）。报告头部会写明本次生效的是哪一套阈值，以及每个
阈值的出处。

第三层是团队自己积累的**历史基线**：每次运行用 `--save-snapshot` 存一份快照（缺陷清单、
当时生效的阈值、QDI、项目规模），下一次运行用 `--snapshot` 与它比，`--only-new` 只报新增
的缺陷 —— 配合 `--fail-on HIGH` 就是机制分析推荐的 CI 门禁。快照里记着阈值，所以两次运行
的阈值不同时，比较会明说「差异不只是代码的变化」。

一条规则的完整形态：

`@yaml
- id: GOD_CLASS
  name: 上帝类 (God Class)
  scope: TYPE
  condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"
  severity: MEDIUM
  weight: 1.0
  designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
  advice: 拆分职责 (Extract Class)，将不相关的数据访问移出
  severityBands:
    - when: "wmc >= 100 and atfd_max > 10 and tcc < 0.2"
      severity: HIGH
      score: 3.0
`@

条件表达式语言（**无脚本引擎**，只做数值比较与算术）：

| 语法 | 说明 |
|---|---|
| `a > 5`、`a >= 5`、`a == 5`、`a != 5` | 比较 |
| `and` / `or` / `not` | 布尔组合，括号可分组 |
| `+ - * /` | 算术 |
| `abs(x)`、`min(a,b)`、`max(a,b)` | 内置函数（白名单） |
| `few`、`very_high` | 规则内定义的常量（`variables:` 段） |
| `${VERY_HIGH}` | 基线文件里的阈值常量（`baselines/academic-baseline.yml`），读规则文件时替换成数字 |

---

## 5. 关键设计决策

1. **数据访问统一建模为 `providerType#attribute`**。
   Java 中外部数据通常经 getter 访问，若只统计直接字段访问，ATFD 会恒为 0，
   Feature Envy 与 God Class 全部失效。因此字段读与 getter 调用被建模为同一种边。
2. **CBO 是双向的**。只统计出向调用会把「只被调用、不调用别人」的数据类误判为零耦合。
3. **类级聚合度量显式命名**：`afd`（平均外部属性访问）、`atfd_max`、`laa_min`、
   `nom_acc`、`wmc_sub`，避免把方法级度量直接套到类上造成口径混淆。
4. **孤立包不参与 SAP 判定**。`ce + ca > 0` 是守卫条件：一个无人依赖的包没有稳定性可违反。
5. **同一 id 可存在于多个作用域**。`cyclo` 在方法级是自身复杂度、在类级是求和，
   规则按自身作用域自动取对应实现。
6. **每个前端自带规则集**（`SourceFrontend.defaultRules()`）。
   度量与判定引擎是同一套，语言差异全部落在外置的 YAML 里。
7. **跨语言一致性由测试保证**。同一段代码的 Java 版与 C++ / Python / TypeScript / Kotlin / Go / ArkTS 版，
   复杂度 / 嵌套深度 / 参数个数 / 属性个数 / 成员个数必须逐一相等
   （`CrossLanguageConsistencyTest`）；Kotlin 与 C/C++ 的测试另外比较 LOC / NLOC。
   这个测试在开发中抓出过 Java 前端「从未登记参数类型」的真实缺陷。
   **耦合族也已纳入跨语言对照**（调用关系条数、FANOUT / FANIN / CBO / AFD / ATFD / FDP / LAA）：
   每对样例都带一个协作者，样例调用它并读它的状态，耦合因此是模型里的事实而不是一个只能相信的数。
   **每个度量还有自己的绝对真值**：核心引擎的手工模型给 105 个指标 id 各配一个手算的期望值，
   元测试 `everyMeasureHasAValueCountedByHand` 让「新增指标而不配真值」变成构建失败；
   八个前端各读一个小到能用铅笔核对的样例，把复杂度、嵌套深度、LOC/NLOC、可见性、
   访问器判定与耦合族断言成绝对值（`MetricGroundTruthTest` 系列，共 96 例）。
8. **libclang 绑定用 FFM 而不是 JNA**，并对 CXDiagnostic 的 ABI 差异做运行期探测，
   详见 [`docs/C++前端接入指南.md`](docs/C++前端接入指南.md)。
9. **成员的名字带参数个数**（`Shape::area(0)`、`Customer.getName(0)`）。
   C++ 与 Java 都允许同名重载，只用名字无法定位被调用的那一个。
   调用边因此必须按「名字 + 元数」匹配，兜底时按限定名唯一匹配。
   —— 开发中正是这一点让 Java 侧的调用边恒为 0，`CALLERS`（散弹式修改）指标形同虚设。
10. **不属于任何类型的代码挂在包上**。C/C++ 的大量代码是自由函数与全局变量，
    它们不属于任何类，但属于这个包。包是唯一能承载它们的容器；
    若无处安放，这些代码会从度量、规则与报告中整体消失。
11. **同一实体被多个翻译单元报告时取大者，不取并集**。
    头文件里的声明与源文件里的定义是同一个成员的两份报告：
    尺寸取大，行哈希取长的一份，参数整组替换。
    取并集会让 NLOC 与重复代码率虚高。
12. **模型里同时存四类关系边**（ACCESS / CALL / REFER / INHERIT），
    它们是耦合与内聚度量的证据，报告的 `relations` 小节把边本身也暴露出来。
13. **度量层只读模型里的边**。审计发现旧实现的 CBO、FANIN、FANOUT、包级 CE/CA/IF/D
    与循环依赖检测都不读这些边，于是「签名里写着一个别包的类型」对耦合完全不可见。
    现在 `MetricContext` 建一次索引，五条链路共用 —— 修一处，五处同时变准。
14. **CBO 算「我依赖谁 + 谁调用我」，不算「谁在签名里写了我」**。
    后者会让一个到处被用的枚举拿到上百的耦合度；「有多少人在用我」由 FANIN 承担。
15. **重复代码按连续块判，不按单行判**。单行口径会被 `"}` 这种噪声行主导，
    几乎每个类都被判成重复。现在以连续 5 行为一块，跨类型与同类型分别计数。
16. **跨语言只共享模型，不共享阈值**。Java / C/C++ / Python / TypeScript 各自的 YAML 里，
    只有语言确实不同的地方才改阈值（缩进深度、参数个数、访问器约定）。
17. **Python 前端走「调用权威解析器」路线**：前端调用本机 CPython 的 `ast` 模块
    把事实抽成 JSON，Java 侧只做投影。与 C/C++ 前端依赖 libclang.dll 同构 ——
    前端依赖语言运行时，而不是自带一个近似解析器。
18. **record 的组件与隐式访问器都进模型**。Java 的 record 组件是它的状态，
    编译器生成的访问器是可以被调用的方法。不建模的话，record 在模型里没有状态，
    读它的代码不算「访问了别人的数据」，ATFD 会系统性偏低。
    代价是 record 会被 DATA_CLASS 判据命中 —— 这与本工具对 C/C++ 的 `struct`
    的处理是一致的（值对象就是数据类）。
19. **构建产物默认不参与分析**。`target/`、`build/`、`node_modules/`、`__pycache__/`、
    `.git/` 这些目录里是源码的拷贝，不看它们，否则同一个类会被算两遍，
    拷贝之间还会被当成「重复代码」。需要保留的地方用 `--exclude` 显式加回来。
20. **前端不必用同一种语言实现**。核心只认中间模型，不认前端用什么语言产出它。
    因此有两条路：**JVM 内前端**（实现 `SourceFrontend`）与**进程外前端**
    （任意语言实现，输出语言无关的模型 JSON `archanalyzer.model.v4`）。
    契约已经实现：`ModelJson`（schema）、`ModelImporter`、`ModelExporter`，
    外加成对的 CLI 命令 `dump-model` 与 `analyze --model`。
    往返无损由 `ModelJsonRoundTripTest` 用真实样例工程盯着：
    模型写成 JSON 再读回来，每个实体的每个度量值与每条缺陷都不变。
    详见 [`docs/语言前端路线图.md`](docs/语言前端路线图.md)。
21. **TypeScript 前端是第一个「进程外」前端**。它不写在 JVM 里：Java 侧只负责
    解包 TypeScript 编译器、用 node 跑投影脚本、把产出的模型 JSON 读回来。
    投影脚本是纯 JavaScript，直接用官方 TypeScript 编译器的**类型检查器**
    （`ts.Program` + `TypeChecker`）取类型，不靠正则或近似猜测。
    语言库（`lib.*.d.ts`）也随前端一起解包 —— 缺了它们，检查器会把一切都当成 `any`。
    编译器以 webjar 形式随 Maven 依赖进来并打进前端 jar，
    **不需要 npm，也不联网**；只有 node 本身是运行前提（`ARCHANALYZER_NODE` 可覆盖）。
22. **类型信息能用就用，不强求**。带类型检查器的语言（TypeScript、ArkTS，
    以及用 `allowJs` + `checkJs` 的 JavaScript）一律走**编译器给的真实类型**，
    不用语法推断去猜；没有类型检查器的语言（Go 的 tree-sitter 路线等）就退到语法级，
    推不出的跳过、不猜。因此前端的类型解析是**可替换的一层**：
    换解析器只换这一层，模型与规则不动。
23. **两种前端形态并存，各按语言选**。TypeScript / JavaScript / ArkTS 走**进程外**
    （投影脚本是 JavaScript，用 TS 编译器）；Java / C/C++ / Python / Kotlin / Go 走
    **JVM 内**。前者证明前端不必用同一种语言写，后者证明形态 A 仍然成立 ——
    两边产出的模型是同一种，度量与规则因此完全共用。
24. **缺依赖的前端不许拖垮命令行**。前端靠 `ServiceLoader` 发现，一个前端缺依赖
    会让它的类加载失败 —— 如果不处理，**所有**语言都会跟着不可用。
    因此注册表逐个加载前端，坏掉的只被记下来并报出来，其余照常工作。
25. **模型记的是事实，度量是事实之上的函数**。契约 v2 多记两类事实：**可见性**
    （成员与属性的 `visibility`）与**返回类型**（成员的 `returnTypeFqn`）。
    两者都由前端填写，因为只有前端知道这门语言的访问规则与类型写法。
26. **准确性核查是一条独立的命令**。`audit` 回答的是「这些数字能不能信」，不是「代码好不好」：
    四类引用（类型引用 / 属性访问 / 方法调用 / 继承）各自的解析率、没解析出来的引用清单（带文件、行号、
    名字与原因），以及每个度量的可计算性与它依赖哪几类引用。
    **依赖不是写死的，是量出来的**：把某一类引用从模型里拿掉，值变了的度量就是依赖这一类引用的度量，
    因此这张表不会和实现走偏。
    **「没统计」不等于「解析成功」**：度量依赖某一类引用，而前端从来没统计过它，
    那这些数字虽然算得出来，却没人说得清它们所依据的引用解析得好不好 ——
    解析率是空的，不是 100%。核查把这种度量单独列出来（`unmeasuredDependencies`），
    结论也就不可能是 `COMPLETE`。
    核查不改任何阈值，也不产生任何缺陷。
    可见性让 `NPA`（公开属性数）这个度量成立；
    返回类型让「这个方法返回什么」在模型里看得见，成员与返回类型之间的耦合也进了边集。
    各语言的判定方式写在 [`docs/度量口径.md`](docs/度量口径.md) §0.6。

---

## 6. 路线图

| 里程碑 | 内容 | 状态 |
|---|---|---|
| M0 | 多模块骨架、SPI、报告契约 | ✅ |
| M1 | FAMIX 中间模型 + 度量引擎 + 单元测试 | ✅ |
| M2 | 判定引擎 + 规则外置 + Java 前端端到端 | ✅ |
| M3 | **C/C++ 前端（libclang）+ 双前端一致性核对 + 度量/规则扩充到 68/24**（M5 起已扩到 108/28） | ✅ |
| M4 | HTML 报告、增量分析、IDE 集成、项目自适应阈值 | HTML ✅ / 其余 ⏳ |
| M5 | **指标准确性审计与修正 + Python 前端（CPython ast）** | ✅ |
| M6 | **前端形态放开（进程外前端 + 语言无关模型契约）+ JS / TS / ArkTS / Kotlin / Go 前端** | 全部 ✅（契约 + 五个新前端），见 [`docs/语言前端路线图.md`](docs/语言前端路线图.md) |

---

## 7. 当前已知限制

- C/C++ 的模板按声明与实例化建模：模板体在两处可见 —— 头文件**单独作为翻译单元解析**时，
  libclang 直接给出模式（pattern）成员体里的语句；模板只在**使用处**被隐式实例化时，那一遍解析只给出成员声明，
  **前端因此做第二遍解析** —— 把工程自己写下的显式实例化连同代码里用到的实参补到文件末尾再解析一遍，
  模板内部的语句、状态读写与调用都进模型，第二遍解析不会把已经看见的模板体弄丢；
  **头文件按包含它的翻译单元的编译参数解析**，编译数据库里的 include 路径与宏因此不丢，标准库头文件找得到；
  宏展开按 FQN 归并；
- 阈值以学术基线为起点（Lanza & Marinescu：FEW=5、VERY_HIGH=47、TCC<1/3、LAA<1/3），
  并在本仓库自身的 1 万行 Java 上做过一轮标定（见 `docs/度量口径.md` §12）；
  **这一轮第一次在真实工程上标定**（本机 Python 3.15 标准库：2678 个文件 / 约 107.6 万行源码），
  每条阈值与每条规则的命中率都写在同一份文档的 §12.2 与 §12.3 里；
  跨项目的查准率仍未做大规模校准；
- C/C++ 的访问器是认的 —— 只读写本类一个字段、此外什么都不做的成员算访问器，`NOM_ACC` 与 `WMC_SUB` 因此对 C/C++ 有意义；
- Python 的动态属性只有字面量名看得见（`setattr`/`getattr`/`delattr` 的属性名是字面量时进模型，名字是变量时仍然看不见；字典式属性 `obj.__dict__["x"]` 也进模型）；
- TypeScript 前端用编译器的**真实类型**：继承来的字段、跨文件引用、别名导入
  都能算准。仍推不出的（未标注的 `any`、动态下标、联合类型的动态成员）**跳过、不猜**；
  因此一个**没有导入**就使用的工程内类型不再按名字串联 —— 这是「不猜」的代价，不是缺陷；
- TypeScript 前端要求本机有 node（在 PATH 上，或用 `ARCHANALYZER_NODE` 指定）；
- Go 没有实现继承：INHERIT 边只表示接口嵌入，继承族度量量的因此是接口嵌入的深度与宽度；
  `REFUSED_BEQUEST` 在 Go 上不适用，已从 Go 的规则集里删除（26 条而非 27 条）；
- Go 不做跨表达式推断（`x := f()` 的类型不推），调用结果类型不传播，
  这些位置的 ATFD / FDP 偏小；
- ArkTS 的 UI 树不可见：ArkUI 声明式 DSL 里的构建调用既不是类型也不是成员，不进模型 ——
  官方编译器把它们解析得干干净净（实测 0 个语法诊断），但 UI 节点没有度量；
- JavaScript 的类型靠推断：没有 JSDoc 的字段、回调参数都是 `any`，不计引用；
- **JavaScript 的 `UNDERUTILIZED_INTERFACE` 换了标记**：JS 没有接口语法，判据落在**导出的类型**上（`is_exported == 1 and fanin == 0 and nom >= 1`），而「没有模块依赖它」说的是分析范围内没有依赖；
  规则保留在规则集里以便八种语言逐条对齐，原因写在规则文件与测试里；
- **`ATFD_W` 跨语言不可比**：只有 Java 与 Kotlin 能识别「经访问器读」，
  其余五种语言恒判为直访（`ATFD_W = 2 × ATFD`）。没有任何规则使用这个度量，缺陷判定不受影响；
- **Python 的「推不出类型的 owner」不算模型缺口**：owner 已知是工程内类型时，
  属性访问与调用是「真的找了、没找到」，记为未解析并给出文件、行号、名字与原因；
  owner 推不出来时则跳过，既不建边也不记缺口；
- Java 项目要**按包名组织目录**：目录结构与 `package` 声明不一致时，符号求解器找不到同包父类，
  继承边会丢失（实测：扁平目录下完整度 50%，按包组织则 100%）；
- **C/C++ 的标准库类型不进模型**：限定名以 `std::` 开头的类型在采集阶段就跳过，
  派生自标准库基类（含别名基类、模板基类）**不产生模型缺口**，标准库包也不会被报 SAP Breaker 假阳性；
  但 libstdc++ 的实现细节命名空间（`__gnu_cxx` / `__cxxabiv1`）与通过 `-I` 引入的第三方头文件类型仍会进模型；
- **C/C++ 的 `compile_commands.json` 源文件必须写绝对路径**：相对路径剔不掉，libclang 解析失败（0 类型）；
  `-I` 与路径连写（`-ID:/path`）现在也支持了；
- SARIF 报告未做（JSON + HTML 已覆盖 CI 与评审两个场景）；
- 本机没有 C 编译器，标准库头文件（`<cmath>`、`<vector>` 等）找不到，
  涉及标准库类型的代码会缺类型；真实工程应提供 `compile_commands.json`。

---

## 8. 文档

| 文档 | 内容 |
|---|---|
| [`docs/度量口径.md`](docs/度量口径.md) | 每个度量的口径、文献出处、有意为之的偏差，以及阈值标定记录 |
| [`docs/度量依据.md`](docs/度量依据.md) | 出处台账：105 个度量 id 与 29 条坏味道规则逐条指到文献、工具帮助文档或坏味道目录，并区分「文献 / 派生 / 本工具自定义」三档 |
| [`docs/gap-list.md`](docs/gap-list.md) | 欠缺清单：还差什么、卡在哪、代价多少，按模型 / 规则 / 度量 / 前端 / 引擎 / 测试 / 文档七类列出 |
| [`docs/design/01-语言前端设计报告.md`](docs/design/01-语言前端设计报告.md) | 按语言：八种语言各一节（形态、解析器、类型策略、样例数字、已知限制）+ 横向对照 + 新增一种语言的代价 |
| [`docs/design/02-指标设计报告.md`](docs/design/02-指标设计报告.md) | 按指标：109 个计算器 / 105 个 id / 四种作用域、完整指标表、同一 id 的多作用域、恒为 0 的指标 |
| [`docs/design/03-坏味道设计报告.md`](docs/design/03-坏味道设计报告.md) | 按坏味道：30 种的逐条判据与严重度带、12 条有跨语言差异的规则、表达式语言、QDI 算法 |
| [`docs/design/04-使用方式设计报告.md`](docs/design/04-使用方式设计报告.md) | 按使用方式：命令行、库嵌入、CI 门禁、模型契约、环境要求、扩展步骤、故障排查 |
| [`docs/C++前端接入指南.md`](docs/C++前端接入指南.md) | C++ 前端的实现记录与实测 ABI 结论 |
| [`docs/语言前端路线图.md`](docs/语言前端路线图.md) | 下一轮语言支持清单（JS / TS / ArkTS / Kotlin / Go）、前端形态与模型契约、顺序与风险 |
| `arch-analyzer-java/inFusion-机制剖析与Java架构分析工具实现方案.md` | inFusion 三段式推理引擎的完整机制剖析、24 类缺陷的判据与阈值来源、Java 语境下的实现映射表 |

---

## 9. 协议

本仓库的代码以 **MIT** 协议发布，每个源文件的头部都带着同一段协议声明，
正文见 [`LICENSE`](LICENSE)。Go 前端内置的 ANTLR 文法（`arch-analyzer-go/src/main/antlr4/`）
来自 antlr/grammars-v4 的 `golang/`，遵循它自己的 BSD-3 协议，声明保留在文法文件头部。

---

# Part Two · English

# ArchAnalyzer

A **architecture and design quality analyzer** for multiple languages. The core idea comes from inFusion:
turn "good design principles" into **metric-based boolean decision rules**, so that design flaws can be found automatically, quantitatively and with drill-down.

Current state: **all eight frontends — Java, C/C++, Python, TypeScript, JavaScript, ArkTS, Kotlin and Go — are working**, sharing one single set of metrics, decisions and quality model.

| | Count | Description |
|---|---|---|
| Metrics | **109 metric calculators** (105 distinct metric ids) | SIZE / COHESION / COUPLING / INHERITANCE / shape / relations / cross-procedural / package shape / system level / visibility |
| Bad smells | **30 kinds** (29 rules + the architectural cycle dependency) | more than inFusion's 24 kinds |
| Language frontends | Java (java-parser), C/C++ (libclang), Python (CPython ast), TypeScript / JavaScript (TS compiler), ArkTS (the official ArkTS compiler), Kotlin (Kotlin compiler), Go (a vendored ANTLR grammar, Go 1.18 generics included) | peers, the main code of one never references another, they only share the core (only the test domain depends on each other) |
| Reports | JSON (machine contract) + HTML (self-contained review page) | two views of the same data |
| Tests | 772 | core 151 / java 55 / cxx 75 / python 102 / typescript 148 / arkts 76 / kotlin 81 / go 84 (including the cross-language consistency checks, the model round-trip losslessness checks, the absolute ground truth of all 105 metric ids, the 1206 numbers of the report of all eight languages and the 134 findings of the 29 rules in Java and TypeScript) |

> **Metric definitions**: the definition of every metric, its literature source and the deviations made on purpose are written in
> [`docs/度量口径.md`](docs/度量口径.md). The threshold calibration process is recorded in the same document.

---

## 1. Directory layout

`@
ArchAnalyzer/
├── pom.xml                        # parent aggregator (aggregates + pins the dependency versions)
├── arch-analyzer-core/            # the language-neutral core (no code of any concrete language)
│   ├── model/                     #   the FAMIX-style intermediate model
│   ├── frontend/                  #   the SourceFrontend SPI + the ServiceLoader discovery
│   ├── metrics/                   #   the metric engine with 109 metric calculators (105 distinct ids)
│   ├── detection/                 #   the expression language, the rule loader, the detection engine
│   ├── quality/                   #   the quality model and the QDI
│   ├── architecture/              #   the package graph, the cyclic dependencies
│   ├── analysis/                  #   the pipeline
│   ├── cli/                       #   the command line entry point (language-neutral)
│   ├── report/                    #   the JSON and HTML report writers
│   ├── src/main/resources/rules/     #   ★ the Java rules and their thresholds are externalised as YAML
│   └── src/main/resources/baselines/ #   ★ the threshold baseline files (academic and project adaptive)
├── arch-analyzer-java/            # the Java frontend (java-parser)
│   ├── src/test/resources/sample/ #   the sample project (one set of true positives)
│   └── src/test/resources/clean/  #   the true-negative samples (clean code must not be reported)
├── arch-analyzer-cxx/             # the C/C++ frontend (libclang, FFM binding)
│   └── src/main/resources/rules/  #   ★ the C++ rule set (28 rules)
├── arch-analyzer-python/          # the Python frontend (the ast of the CPython that is installed)
│   └── src/main/resources/rules/  #   ★ the Python rule set (29 rules)
├── arch-analyzer-typescript/      # the TypeScript / JavaScript frontend (the TS compiler, the first out-of-process frontend)
│   └── src/main/resources/rules/  #   ★ two rule sets of their own (29 rules each)
├── arch-analyzer-arkts/           # the ArkTS frontend (the official ArkTS compiler, a module of its own)
│   └── src/main/resources/rules/  #   ★ the ArkTS rule set (29 rules)
├── arch-analyzer-kotlin/          # the Kotlin frontend (the Kotlin compiler embedded, shape A)
│   └── src/main/resources/rules/  #   ★ the Kotlin rule set (29 rules)
├── arch-analyzer-go/              # the Go frontend (a vendored ANTLR grammar, shape A, Go 1.18 generics included)
│   └── src/main/resources/rules/  #   ★ the Go rule set (27 rules)
├── tools/libclang/                #   libclang 18.1.1 (win_amd64), not in the repository; the system libclang is used when the directory is empty
├── tools/arkts-compiler/          #   the bundled ArkTS compiler (@ohos/typescript 4.2.3-r2)
├── docs/
│   ├── C++前端接入指南.md          #   the implementation notes of the C++ frontend and its measured ABI results
│   ├── 语言前端路线图.md            #   ★ the list of the languages of the next round and the contract of the frontend shapes
│   ├── 度量口径.md                  #   ★ the definition of every metric, its literature source and its deviations
│   ├── 度量依据.md                  #   ★ the provenance ledger: the source of every measure and of every bad smell
│   ├── gap-list.md                  #   ★ the gap list: what is still missing, what blocks it and what it costs
│   └── design/                     #   ★ the four design reports (one each, bilingual)
│       ├── 01-语言前端设计报告.md    #   by language: one section per language + the comparison
│       ├── 02-指标设计报告.md        #   by metric: 109 calculators, 105 ids, four scopes
│       ├── 03-坏味道设计报告.md      #   by smell: 29 rules + 1 at the architecture layer + the differences between the languages
│       └── 04-使用方式设计报告.md    #   by use: CLI / library / CI / contract / environment
└── build/                         # the build output and the reports
`@

**Adding one language = adding one module + one SPI registration file**. The core, the CLI and the report layer need no change at all.

---

## 2. Layers and dependency direction

`@
   ┌─────────────────────────────────────────────────────────┐
   │  语言前端层   java / cxx / python / ts / js / ets       │
   │               kotlin / go                               │
   │  职责：源码 → 中间模型投影。不算度量、不做判定。           │
   └───────────────────────────┬─────────────────────────────┘
                               │
   ┌───────────────────────────▼─────────────────────────────┐
   │  核心层   arch-analyzer-core                           │
   │                                                          │
   │   model/       FAMIX 中间模型（Type/Method/Field +      │
   │                ACCESS/CALL/REFER/INHERIT 四类边）        │
   │   metrics/     109 个度量（SIZE / COHESION / COUPLING /  │
   │                INHERITANCE / 形态 / 关系 / 包形态 / 系统）        │
   │   detection/   规则表达式语言 + 规则加载 + 判定引擎       │
   │   quality/     质量模型 + QDI                            │
   │   architecture/ 包依赖图 + 循环依赖                     │
   └─────────────────────────────────────────────────────────┘
                               │
   ┌───────────────────────────▼─────────────────────────────┐
   │  规则与阈值   resources/rules/*.yml（可审查、可版本化）   │
   │  每个前端自带一份，语言相关的判据差异留在规则文件里        │
   └─────────────────────────────────────────────────────────┘
`@

---

## 3. Build and run

`@powershell
# 构建（含全部单元测试）
$env:M2_HOME='D:\development\apache-maven-3.10.3'
$env:JAVA_HOME='D:\development\jdk-25.0.2'
$env:PATH="$env:M2_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
Set-Location 'D:\workspace\ArchAnalyzer'
& "$env:M2_HOME\bin\mvn.cmd" -B install
`@

The CLI entry point lives in the core (language neutral); just put the frontend jar on the classpath:

`@powershell
$cp = 'arch-analyzer-core\target\arch-analyzer-core-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-cxx\target\arch-analyzer-cxx-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-java\target\arch-analyzer-java-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-python\target\arch-analyzer-python-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-typescript\target\arch-analyzer-typescript-0.1.0-SNAPSHOT.jar;' +
      'arch-analyzer-arkts\target\arch-analyzer-arkts-0.1.0-SNAPSHOT.jar;' +
      '<jackson / snakeyaml 等依赖>'

# C++ 工程（同时产出 JSON 与 HTML）
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx -o build\report-cxx.json --html build\report-cxx.html

# 有编译数据库的工程：按各文件自己的编译参数解析
java --enable-native-access=ALL-UNNAMED -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx --compile-commands build\compile_commands.json `
     -o build\report-cxx.json

# Java 工程
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\report-java.json

# Python 工程（前端会调用本机的 CPython 解释器来解析源码）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <python 源码目录> --lang python -o build\report-python.json

# TypeScript 工程（编译器随前端 jar 一起走，前端会解包后用 node 跑）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     -s <ts 源码目录> --lang typescript -o build\report-typescript.json

# 查看已注册的前端
java -cp $cp io.archanalyzer.core.cli.Main frontends

# 把一个前端看到的模型写成语言无关的 JSON（异语言前端写的是同一种格式）
java -cp $cp io.archanalyzer.core.cli.Main dump-model `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\model.json

# 直接分析一个模型（规则按模型里的语言取）
java -cp $cp io.archanalyzer.core.cli.Main analyze `
     --model build\model.json -o build\report.json --html build\report.html

# 准确性核查：符号解析准不准、没解析出来的地方在哪、哪些度量靠得住
java -cp $cp io.archanalyzer.core.cli.Main audit `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\accuracy.json --html build\accuracy.html
`@

CLI options:

| Option | Description |
|---|---|
| `-s, --source <dir>` | source root directory (required) |
| `-o, --output <file>` | JSON report output path (the machine-readable contract) |
| `--html <file>` | HTML report output path (self-contained single page, can be opened directly) |
| `--rules <file>` | use a custom rule file; the `architecture.yml` in the same directory is read as well |
| `--lang <id>` | force the use of a given frontend (`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`) |
| `--compile-commands <file>` | read the `compile_commands.json` generated by CMake and parse every file with its own compile arguments |
| `--exclude <path>` | skip this path fragment (repeatable). Build output directories (`target` / `build` / `out` / `dist` / `node_modules` / `__pycache__` / `.git` etc.) are excluded by default |
| `--model <file>` | analyze a model file (the `archanalyzer.model.v4` written by a frontend of another language) |
| `--fail-on-high` | exit code 1 when HIGH/CRITICAL is detected (for CI) |
| `--fail-on <severity>` | gate on the severity: `HIGH` / `CRITICAL` / `MEDIUM` / `LOW` / `ANY` (case insensitive); `HIGH` includes CRITICAL and means the same as `--fail-on-high` |
| `--max-findings <n>` | exit code 1 when the number of findings is greater than n; 0 fails on any finding |
| `--architecture-only` | run the architecture layer only (the structural rules of `architecture.yml`), no design flaws |
| `--baseline <x>` | the threshold baseline: `academic` (the default), `adaptive` (the quantiles of the project under analysis), or the path of a baseline YAML file |
| `--quality-model <file>` | the quality model file: the mapping of the design properties onto the quality attributes and the weight of every attribute; the tool ships with a `quality-model.yml` |
| `--save-snapshot <file>` | write the snapshot of this run (the historical baseline: the findings, the thresholds, the QDI, the size of the project) |
| `--snapshot <file>` | compare this run with the snapshot of an earlier one |
| `--only-new` | report only the findings the snapshot does not know (needs `--snapshot`; with `--fail-on HIGH` it is the CI gate the mechanism analysis recommends) |
| `--probe <n>` | how many entities per measure the accuracy audit looks at while measuring what a measure depends on; 0 skips it |

### Two reports, one dataset

| | JSON (`-o`) | HTML (`--html`) |
|---|---|---|
| Purpose | machine-readable contract: CI gating, regression comparison, consumption by external tools | a review page for humans: overview, pyramid, quality, flaw list, hotspots, dependencies, metrics |
| Content | `system` / `modelCompleteness` / `thresholdBaseline` / `qualityModel` / `pyramid` / `relations` / `packages` / `qdi` / `flaws` / `metrics` | the same data presented section by section, every flaw can be drilled down to "condition / actual value / threshold" |
| Dependencies | none | none (styles, scripts and data are all inlined, a double click opens it) |

---

## 4. Rule files (all thresholds externalised)

| File | Count | Covered defects |
|---|---|---|
| `core rules/class-flaws.yml` | 19 | God Class, God Class (inFusion form), Blob Class, Data Class, Schizophrenic Class, Distorted Hierarchy, Unnecessary Coupling, Underutilized Interface, Excessive Coupling, Data Clumps, Refused Bequest, Tradition Breaker, Middle Man, Utility Class, Duplicated Code, Significant Sibling Duplication, Divergent Change, Speculative Generality, Shotgun Surgery |
| `core rules/method-flaws.yml` | 7 | Feature Envy, Intensive Coupling, Long Method, Complex Method, Long Parameter List, Message Chains, Deep Nesting |
| `core rules/package-flaws.yml` | 2 | SAP Breaker, Unstable Dependencies |
| `cxx rules/cxx-flaws.yml` | 28 | one to one with the above, the criteria are adjusted to C/C++ semantics |
| `python rules/python-flaws.yml` | 29 | one to one with the above, the criteria are adjusted to Python semantics (indentation, parameters, attributes) |
| `typescript rules/typescript-flaws.yml` | 29 | one to one with the above, the criteria are adjusted to TypeScript semantics (attribute access, class members) |
| `typescript rules/javascript-flaws.yml` | 29 | one to one with the above, the criteria are adjusted to JavaScript semantics (no interfaces, no accessor conventions) |
| `arkts rules/arkts-flaws.yml` | 29 | one to one with the above, the criteria are adjusted to ArkTS semantics (`build()` is the UI building method) |
| `kotlin rules/kotlin-flaws.yml` | 29 | one to one with the above, the criteria are adjusted to Kotlin semantics (`val`/`var`, `data class`) |
| `go rules/go-flaws.yml` | 27 | one to one with the above; Go has no implementation inheritance, so `REFUSED_BEQUEST` does not apply and was deleted, the remaining criteria are adjusted to Go semantics |
| `core rules/architecture.yml` | — | the thresholds of the architecture layer (structural decisions) |

The thresholds live in a baseline file, and the rules refer to them by name:

| File | What it holds |
|---|---|
| `core baselines/academic-baseline.yml` | the academic baseline (**10 constants**): FEW=5, VERY_HIGH=47, TIGHT_COHESION=0.333, WOC_GOD_CLASS=65, ATFD_FEATURE_ENVY=5, LAA_FEATURE_ENVY=0.333, CYCLOMATIC_HIGH=10, LOC_BLOB_CLASS=1000, DEPTH_HIERARCHY_MAX=6, CPFD_MANY=3; every constant says where it comes from |

A `${VERY_HIGH}` in a rule is replaced by the number while the rule file is read - a
reference to a constant that nobody defined is an error, not a zero. The command line
picks the baseline with `--baseline academic|adaptive|<file>`: `adaptive` replaces three
thresholds with the quantiles of the project under analysis (VERY_HIGH from the 90th
percentile of WMC, FEW from the 90th percentile of the class-level ATFD, TIGHT_COHESION
from the 10th percentile of TCC; the academic baseline is the fallback when there are too
few values). The head of the report says which thresholds were in effect and where each
of them comes from.

The third layer is the **historical baseline** a team accumulates itself: every run writes
a snapshot of itself with `--save-snapshot` (the findings, the thresholds that produced
them, the QDI, the size of the project), the next run compares with it through
`--snapshot`, and `--only-new` reports only the findings that are new - together with
`--fail-on HIGH` that is the CI gate the mechanism analysis recommends. The thresholds
travel with the snapshot, so a comparison of two runs that were judged against different
thresholds says so instead of pretending that the difference is a change of the code.

The full shape of one rule:

`@yaml
- id: GOD_CLASS
  name: 上帝类 (God Class)
  scope: TYPE
  condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"
  severity: MEDIUM
  weight: 1.0
  designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
  advice: 拆分职责 (Extract Class)，将不相关的数据访问移出
  severityBands:
    - when: "wmc >= 100 and atfd_max > 10 and tcc < 0.2"
      severity: HIGH
      score: 3.0
`@

The condition expression language (**no script engine**, it only does numeric comparison and arithmetic):

| Syntax | Description |
|---|---|
| `a > 5`, `a >= 5`, `a == 5`, `a != 5` | comparison |
| `and` / `or` / `not` | boolean combination, parentheses can group |
| `+ - * /` | arithmetic |
| `abs(x)`, `min(a,b)`, `max(a,b)` | built-in functions (a whitelist) |
| `few`, `very_high` | constants defined inside the rule (the `variables:` section) |
| `${VERY_HIGH}` | a threshold constant of the baseline file (`baselines/academic-baseline.yml`), replaced by its number while the rule file is read |

---

## 5. Key design decisions

1. **Data access is modelled uniformly as `providerType#attribute`**.
   In Java, foreign data is usually reached through a getter; if only direct field accesses were counted, ATFD would always be 0,
   and Feature Envy and God Class would lose all their power. Field reads and getter calls are therefore modelled as the same kind of edge.
2. **CBO is bidirectional**. Counting only outgoing calls would wrongly judge a data class that is only called and calls nobody as having zero coupling.
3. **The class-level aggregate metrics are explicitly named**: `afd` (average foreign attribute access), `atfd_max`, `laa_min`,
   `nom_acc`, `wmc_sub`, which avoids the confusion of applying method-level metrics directly to a class.
4. **Isolated packages do not take part in the SAP decision**. `ce + ca > 0` is the guard condition: a package that nobody depends on has no stability that could be violated.
5. **The same id may exist in several scopes**. `cyclo` is its own complexity at method level and a sum at class level;
   the rules automatically take the matching implementation according to their own scope.
6. **Every frontend ships its own rule set** (`SourceFrontend.defaultRules()`).
   The metrics and the decision engine are the same set; all language differences live in the externalised YAML.
7. **Cross-language consistency is guaranteed by tests**. The Java version of the same piece of code and its
   C++ / Python / TypeScript / Kotlin / Go / ArkTS version must be equal one by one in complexity / nesting depth / parameter count / attribute count / member count
   (`CrossLanguageConsistencyTest`); the Kotlin and C/C++ tests additionally compare LOC / NLOC.
   This test caught a real defect of the Java frontend during development, namely that it "never registered parameter types".
   **The coupling family is compared across the languages as well** (the number of call relations, FANOUT / FANIN / CBO / AFD / ATFD / FDP / LAA):
   each pair of samples carries a collaborator that the sample calls into and whose state it reads, so the coupling is a fact of the model rather than a number that has to be taken on trust.
   **Every measure has an absolute truth of its own**: the hand-built model of the core engine carries a
   hand-computed expectation for each of the 105 metric ids, and the meta test
   `everyMeasureHasAValueCountedByHand` turns "a metric that is added without one" into a failing build;
   each of the eight frontends reads a sample small enough to be counted with a pencil and asserts the
   complexity, the nesting depth, LOC/NLOC, the visibility, the decision about an accessor and the
   coupling family as absolute values (the `MetricGroundTruthTest` family, 96 cases in all).
8. **The libclang binding uses FFM instead of JNA** and probes the ABI differences of CXDiagnostic at run time,
   see [`docs/C++前端接入指南.md`](docs/C++前端接入指南.md).
9. **The name of a member carries its parameter count** (`Shape::area(0)`, `Customer.getName(0)`).
   Both C++ and Java allow same-named overloads, so the name alone cannot locate the one that is called.
   Call edges must therefore be matched by "name + arity", with a fallback on a unique match of the qualified name.
   —— In development it was exactly this point that made the call edges on the Java side always 0, so the `CALLERS` (shotgun surgery) metric was useless.
10. **The code that belongs to no type hangs on the package**. A large amount of C/C++ code is free functions and global variables,
    they belong to no class but they do belong to this package. The package is the only container able to carry them;
    if there is nowhere to put them, such code disappears completely from the metrics, the rules and the reports.
11. **When the same entity is reported by several translation units the larger one wins, not the union**.
    The declaration in the header and the definition in the source file are two reports of the same member:
    the size takes the larger, the line hash takes the longer one, the parameters are replaced as a whole set.
    Taking the union would inflate NLOC and the duplicated code rate.
12. **The model also stores the four kinds of relation edge** (ACCESS / CALL / REFER / INHERIT),
    they are the evidence of the coupling and cohesion metrics, and the `relations` section of the report exposes the edges themselves.
13. **The metric layer only reads the edges of the model**. The audit found that the old implementations of CBO, FANIN, FANOUT, the package level CE/CA/IF/D
    and the cycle dependency detection do not read these edges, so "a type of another package written in a signature" is completely invisible to coupling.
    Now `MetricContext` builds one index and five chains share it —— fix one place, five places become more accurate at the same time.
14. **CBO counts "whom I depend on + who calls me", not "who writes me in a signature"**.
    The latter would give a widely used enum a coupling of hundreds; "how many use me" is the job of FANIN.
15. **Duplicated code is judged by consecutive blocks, not by single lines**. The single-line measure is dominated by noise lines such as `"}"`,
    so almost every class is judged duplicated. Now a block is 5 consecutive lines, the cross-type and the same-type cases are counted separately.
16. **Across languages only the model is shared, not the thresholds**. In the YAML of Java / C/C++ / Python / TypeScript,
    only the places where the language really differs change the threshold (indentation depth, parameter count, accessor conventions).
17. **The Python frontend takes the "call the authoritative parser" route**: the frontend calls the `ast` module of the local CPython
    to extract the facts as JSON, the Java side only projects them. This is isomorphic to the C/C++ frontend depending on libclang.dll ——
    the frontend depends on the language runtime instead of carrying an approximate parser of its own.
18. **The components of a record and its implicit accessors both enter the model**. The components of a Java record are its state,
    the accessors generated by the compiler are methods that can be called. Without modelling them a record has no state in the model,
    the code that reads it does not count as "accessing somebody else's data", and ATFD is systematically too low.
    The price is that a record is hit by the DATA_CLASS criterion —— this is consistent with how this tool treats `struct`
    in C/C++ (a value object is a data class).
19. **The build output does not take part in the analysis by default**. The directories `target/`, `build/`, `node_modules/`, `__pycache__/`,
    `.git/` hold copies of the sources; not looking at them means the same class would be counted twice,
    and the copies would be treated as "duplicated code". Where something has to be kept, use `--exclude` to add it back explicitly.
20. **The frontends need not be implemented in the same language**. The core only knows the intermediate model and does not care which language
    the frontend that produces it is written in. There are therefore two routes: an **in-JVM frontend** (implements `SourceFrontend`) and an **out-of-process frontend**
    (implemented in any language, writing the language-neutral model JSON `archanalyzer.model.v4`).
    The contract is already implemented: `ModelJson` (the schema), `ModelImporter`, `ModelExporter`,
    plus the paired CLI commands `dump-model` and `analyze --model`.
    The lossless round trip is watched over by `ModelJsonRoundTripTest` with real sample projects:
    the model is written as JSON and read back, and every metric value of every entity and every flaw stays unchanged.
    See [`docs/语言前端路线图.md`](docs/语言前端路线图.md).
21. **The TypeScript frontend is the first "out-of-process" frontend**. It is not written in the JVM: the Java side only
    unpacks the TypeScript compiler, runs the projection script with node and reads back the produced model JSON.
    The projection script is pure JavaScript and takes the types directly from the **type checker** of the official TypeScript compiler
    (`ts.Program` + `TypeChecker`), without regexes or approximate guessing.
    The language libraries (`lib.*.d.ts`) are unpacked together with the frontend —— without them the checker treats everything as `any`.
    The compiler comes in as a webjar through the Maven dependencies and is packed into the frontend jar,
    so **no npm and no network access are needed**; only node itself is a prerequisite at run time (`ARCHANALYZER_NODE` can override it).
22. **Use the type information when it is available, never force it**. The languages with a type checker (TypeScript, ArkTS,
    and JavaScript with `allowJs` + `checkJs`) always take **the real types given by the compiler**, they never guess with syntactic inference;
    the languages without a type checker (the tree-sitter route of Go and the like) fall back to the syntactic level,
    and whatever cannot be inferred is skipped, never guessed. The type resolution of the frontend is therefore **a replaceable layer**:
    changing the parser changes only this layer, the model and the rules stay untouched.
23. **Both frontend shapes coexist, every language picks its own**. TypeScript / JavaScript / ArkTS go **out-of-process**
    (the projection script is JavaScript and uses the TS compiler); Java / C/C++ / Python / Kotlin / Go go
    **in-JVM**. The former proves that the frontends need not be written in the same language, the latter proves that shape A still holds ——
    the models produced on both sides are the same one, so the metrics and the rules are shared outright.
24. **A frontend with missing dependencies must not bring the command line down**. The frontends are discovered through `ServiceLoader`, and a frontend
    with missing dependencies makes its class loading fail —— if that is not handled, **every** language would become unavailable with it.
    The registry therefore loads the frontends one by one, a broken one is only recorded and reported, and the rest keep working.
25. **The model records facts, the metrics are functions of those facts**. The contract v2 records two facts more: the **visibility**
    (the `visibility` of the members and of the attributes) and the **returned type** (the `returnTypeFqn` of a member).
    Both are filled in by the frontend, because only the frontend knows the access rules of the language and the way the code writes its types.
26. **The accuracy audit is a command of its own**. `audit` answers "can these numbers be taken", not "is the code good":
    the resolution of the four kinds of reference (type reference / attribute access / method call / inheritance),
    the list of the references that were not found (with the file, the line, the name and the reason),
    and the applicability of every measure together with the kinds of reference it rests on.
    **The dependencies are measured, not declared**: a measure whose value changes when a kind of reference is
    taken out of the model is a measure that reads that kind, so the table cannot drift away from the implementation.
    **"Not counted" is not "resolved"**: when a measure rests on a kind of reference that the frontend never
    counted, its numbers can still be computed, but nothing says how well the references behind them were
    resolved - the rate is empty, not 100%. The audit names those measures apart
    (`unmeasuredDependencies`), and the verdict cannot be `COMPLETE` while any of them exists.
    The audit changes no threshold and produces no defect.
    The visibility is what makes the measure `NPA` (the public attributes) possible;
    the returned type makes it visible in the model what a method gives back, and it puts the coupling between a member and the type it returns into the edges.
    The rule of every language is in [`docs/度量口径.md`](docs/度量口径.md) §0.6.

---

## 6. Roadmap

| Milestone | Content | Status |
|---|---|---|
| M0 | multi-module skeleton, SPI, report contract | ✅ |
| M1 | FAMIX intermediate model + metric engine + unit tests | ✅ |
| M2 | decision engine + externalised rules + Java frontend end to end | ✅ |
| M3 | **C/C++ frontend (libclang) + two-frontend consistency checking + metrics/rules extended to 68/24** (from M5 on they are extended to 100/26) | ✅ |
| M4 | HTML report, incremental analysis, IDE integration, project-adaptive thresholds | HTML ✅ / the rest ⏳ |
| M5 | **accuracy audit and correction of the metrics + Python frontend (CPython ast)** | ✅ |
| M6 | **the frontend shapes are opened up (out-of-process frontend + language-neutral model contract) + JS / TS / ArkTS / Kotlin / Go frontends** | all ✅ (the contract + five new frontends), see [`docs/语言前端路线图.md`](docs/语言前端路线图.md) |

---

## 7. Currently known limitations

- The templates of C/C++ are modelled by their declaration and by their instantiation: the body of a template is visible in two places - when a header is parsed **as a translation unit of its own**, libclang holds the statements of the body of a member of a pattern right away; when the template is only instantiated implicitly **where it is used**, that parse holds the declaration of the member, and **the frontend parses a file a second time** for that - it adds the explicit instantiations that the project writes itself, together with the arguments that its own code uses, at the end of the file and parses the file again, so the statements, the state reads and the calls inside a template enter the model, and the second parse does not lose a body that was already seen; **a header is parsed with the flags of the translation unit that includes it**, so the include paths and the macros of the compile database are not lost and the standard library headers are found; the macro expansions are merged by FQN;
- The thresholds start from the academic baseline (Lanza & Marinescu: FEW=5, VERY_HIGH=47, TCC<1/3, LAA<1/3),
  and one round of calibration was done on the 1 ten-thousand lines of Java of this repository itself (see `docs/度量口径.md` §12);
  **this round calibrated on a real project for the first time** (the standard library of Python 3.15 on this machine: 2678 files / about 1 076 000 lines of source),
  and the hit rate of every threshold and of every rule is written down in §12.2 and §12.3 of the same document;
  the precision across projects has still not been calibrated on a large scale;
- The accessors of C/C++ are recognised: a member that only reads or writes one field of its own type and does nothing else is an accessor, so `NOM_ACC` and `WMC_SUB` say something for C and C++;
- Only the literal names of the dynamic attributes of Python are visible (`setattr`, `getattr` and `delattr` with a literal name are in the model; a name that is a variable stays invisible; the dictionary style attributes `obj.__dict__["x"]` are in the model as well);
- The TypeScript frontend uses the **real types** of the compiler: the inherited fields, the cross-file references and the alias imports
  are all computed accurately. What still cannot be inferred (an unannotated `any`, a dynamic subscript, a dynamic member of a union type) is **skipped, never guessed**;
  therefore a project-internal type that is used **without an import** is no longer linked by name —— that is the price of "never guessing", not a defect;
- The TypeScript frontend requires node on this machine (on the PATH, or pointed at by `ARCHANALYZER_NODE`);
- Go has no implementation inheritance: an INHERIT edge only means an interface embedding, so the inheritance family of metrics measures the depth and the width of the interface embedding;
  `REFUSED_BEQUEST` does not apply to Go and has been deleted from the rule set of Go (27 rules instead of 29);
- Go does no cross-expression inference (the type of `x := f()` is not inferred), the type of a call result is not propagated,
  and the ATFD / FDP of these places are too small;
- The UI tree of ArkTS is invisible: the builder calls of the declarative ArkUI DSL are neither types nor members, so they do not enter the model —
  the official compiler parses them cleanly (measured: 0 syntactic diagnostics), but the UI nodes have no metrics;
- The types of JavaScript rely on inference: the fields without JSDoc and the callback parameters are all `any` and are not counted as references;
- **the `UNDERUTILIZED_INTERFACE` of JavaScript has another marker**: JS has no interface syntax, so the criterion falls on the **exported types** (`is_exported == 1 and fanin == 0 and nom >= 1`), and "no module depends on it" means that nothing inside the analysed scope does;
  the rule is kept in the rule set so that the eight languages can be aligned rule by rule, the reason is written in the rule file and in the tests;
- **`ATFD_W` is not comparable across languages**: only Java and Kotlin can recognise "read through an accessor",
  the other five languages always judge it as a direct access (`ATFD_W = 2 × ATFD`). No rule uses this metric, the flaw decisions are not affected;
- **A Python "owner whose type cannot be inferred" is not a gap of the model**: when the owner is known to be a type of the project,
  an attribute access or a call was looked for and not found, so it is recorded as unresolved, with the file, the line, the name and the reason;
  when the owner cannot be inferred the frontend skips it and builds neither an edge nor a gap;
- A Java project has to **organise its directories by package name**: when the directory structure does not match the `package` declaration, the symbol solver cannot find the superclass of the same package,
  and the inheritance edges are lost (measured: 50% completeness with a flat directory, 100% when it is organised by package);
- **The standard library types of C/C++ do not enter the model**: the types whose qualified name starts with `std::` are skipped already in the collection phase,
  and the types derived from a standard library base class (including an aliased base class and a template base class) **produce no gap of the model**, so the standard library package is not reported as a false positive of SAP Breaker;
  but the implementation detail namespaces of libstdc++ (`__gnu_cxx` / `__cxxabiv1`) and the types of the third party headers brought in with `-I` still enter the model;
- **The source files of `compile_commands.json` of C/C++ must use absolute paths**: a relative path cannot be removed, libclang fails to parse it (0 types);
  `-I` written together with the path (`-ID:/path`) is supported as well now;
- The SARIF report is not done (JSON + HTML already cover the two scenarios of CI and review);
- This machine has no C compiler, the standard library headers (`<cmath>`, `<vector>` etc.) are not found,
  and the code that mentions standard library types loses its types; a real project should provide `compile_commands.json`.

---

## 8. Documentation

| Document | Content |
|---|---|
| [`docs/度量口径.md`](docs/度量口径.md) | the definition of every metric, its literature source, the deviations made on purpose, and the threshold calibration record |
| [`docs/度量依据.md`](docs/度量依据.md) | the provenance ledger: every one of the 105 measure ids and of the 29 bad smell rules points at a paper, at the help documentation of a tool or at a catalogue of smells, sorted into the three grades literature / derived / defined by this tool |
| [`docs/gap-list.md`](docs/gap-list.md) | the gap list: what is still missing, what blocks it and what it costs, in the seven areas model / rules / metrics / frontends / engine / tests / documentation |
| [`docs/design/01-语言前端设计报告.md`](docs/design/01-语言前端设计报告.md) | by language: one section for each of the eight languages (shape, parser, type strategy, sample numbers, known limits) + the side-by-side comparison + the cost of adding a language |
| [`docs/design/02-指标设计报告.md`](docs/design/02-指标设计报告.md) | by metric: 109 calculators / 105 ids / four scopes, the complete metric table, one id in several scopes, the metrics that are always 0 |
| [`docs/design/03-坏味道设计报告.md`](docs/design/03-坏味道设计报告.md) | by bad smell: the criterion and the severity band of each of the 30 kinds, the twelve cross-language differences, the dead rules, the expression language, the QDI algorithm |
| [`docs/design/04-使用方式设计报告.md`](docs/design/04-使用方式设计报告.md) | by usage: command line, library embedding, CI gating, model contract, environment requirements, extension steps, troubleshooting |
| [`docs/C++前端接入指南.md`](docs/C++前端接入指南.md) | the implementation record of the C++ frontend and the measured ABI conclusions |
| [`docs/语言前端路线图.md`](docs/语言前端路线图.md) | the list of languages of the next round (JS / TS / ArkTS / Kotlin / Go), the frontend shapes and the model contract, the order and the risks |
| `arch-analyzer-java/inFusion-机制剖析与Java架构分析工具实现方案.md` | the complete mechanism analysis of the three-stage reasoning engine of inFusion, the criteria and the threshold sources of the 24 kinds of defect, the implementation mapping table in the Java context |

---

## 9. Licence

The code of this repository is published under the **MIT** licence; every source file
carries the same notice at its head, the text itself is in [`LICENSE`](LICENSE).
The ANTLR grammar vendored by the Go frontend (`arch-analyzer-go/src/main/antlr4/`)
comes from the `golang/` grammar of antlr/grammars-v4 and keeps its own BSD-3 notice
at the head of the grammar files.
