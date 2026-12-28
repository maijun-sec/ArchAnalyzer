> [../../README.md](../../README.md) | **中文**

# ArchAnalyzer：架构与设计质量分析器

# ArchAnalyzer

面向多语言的**架构与设计质量分析器**。核心思路来自 inFusion：
把「好的设计原则」形式化为**基于度量的布尔判定规则**，让设计缺陷可以被自动、量化、可下钻地检出。

当前状态：**九种前端都已跑通 —— Java、C/C++、Python、TypeScript、JavaScript、ArkTS、Kotlin、Go 与 Rust**，共用同一套度量、判定与质量模型。

| | 数量 | 说明 |
|---|---|---|
| 度量 | **117 个度量计算器**（113 个不重复的度量 id） | SIZE / COHESION / COUPLING / INHERITANCE / 形态 / 关系 / 跨过程 / 包形态 / 系统级 / 可见性 |
| 坏味道 | **38 种**（37 条规则 + 架构层的循环依赖） | 超过 inFusion 的 24 种 |
| 语言前端 | Java（java-parser）、C/C++（libclang）、Python（CPython ast）、TypeScript / JavaScript（TS 编译器）、ArkTS（ArkTS 官方编译器）、Kotlin（Kotlin 编译器）、Go（内置 ANTLR 文法，含 Go 1.18 泛型）、Rust（内置 ANTLR 文法，含 trait、宏与泛型） | 平级、主代码互不引用，只共享 core（仅测试域互相依赖） |
| 报告 | JSON（机器契约）+ HTML（自包含评审页）+ 依赖地图、城市图与继承关系图（各独立一页） | 同一份数据的五种看法 |
| 测试 | 1732 个 | core 395 / java 77 / cxx 109 / python 506 / typescript 217 / arkts 110 / kotlin 99 / go 100 / rust 71 / audit 48（含跨语言一致性核对、模型往返无损核对、113 个指标 id 的绝对真值核对、第一个程序的 113 个度量 id 在九种语言下的逐格取值表（217 格、1953 个数）、第二个程序在九种语言下的同一张表（807 格、7193 个数）、第三个程序——reach 程序，放着另两个程序从未触及的那十四个度量——在九种语言下的同一张表、第四个程序——facets 程序，放着另三个程序从未触及的那些方面——在九种语言下的同一张表、第二个程序的手算真值、九种语言报告层的 1767 个数、Java / TypeScript / JavaScript / Python / C/C++ / ArkTS / Kotlin / Go 八门语言的规则样例在 740 条发现上的逐条核对、Rust 的 36 条规则在 111 条发现上的逐条核对、八种语言里钉住复杂度判定点的 27 例，以及 113 个度量在九种语言里的能力矩阵——1017 格，每一格一个判定与它的依据，以及规则对照一份植入缺陷语料的标定——40 个包里的 50 个缺陷，Java 规则集的 36 条规则查准率与查全率各为 100%） |

> **度量口径**：每个度量的定义、文献出处与有意为之的偏差，写在
> [`metric-definitions.md`](metric-definitions.md)。阈值标定过程也记在同一份文档里。
> 每个度量与每条坏味道的**出处**逐条列在 [`metric-provenance.md`](metric-provenance.md) 里。

---

## 1. 目录结构

`@
ArchAnalyzer/
├── pom.xml                        # parent aggregator（聚合 + 统一依赖版本）
├── arch-analyzer-core/            # 语言无关核心（不含任何具体语言的代码）
│   ├── model/                     #   FAMIX 式中间模型
│   ├── frontend/                  #   SourceFrontend SPI + ServiceLoader 发现
│   ├── metrics/                   #   度量引擎与 117 个度量计算器（113 个不重复 id）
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
│   └── src/main/resources/rules/  #   ★ C++ 专属规则集（36 条）
├── arch-analyzer-python/          # Python 前端（CPython 自带 ast）
│   └── src/main/resources/rules/  #   ★ Python 专属规则集（37 条）
├── arch-analyzer-typescript/      # TypeScript / JavaScript 前端（TS 编译器，第一个进程外前端）
│   └── src/main/resources/rules/  #   ★ 两份专属规则集（各 37 条）
├── arch-analyzer-arkts/           # ArkTS 前端（ArkTS 官方编译器，独立模块）
│   └── src/main/resources/rules/  #   ★ ArkTS 专属规则集（37 条）
├── arch-analyzer-kotlin/          # Kotlin 前端（嵌入 Kotlin 编译器，形态 A）
│   └── src/main/resources/rules/  #   ★ Kotlin 专属规则集（36 条）
├── arch-analyzer-go/              # Go 前端（内置 ANTLR 文法，形态 A，含 Go 1.18 泛型）
│   └── src/main/resources/rules/  #   ★ Go 专属规则集（35 条）
├── arch-analyzer-rust/            # Rust 前端（内置 ANTLR 文法，形态 B：含 trait、宏、泛型与生命周期）
│   └── src/main/resources/rules/  #   ★ Rust 专属规则集（36 条）
├── arch-analyzer-audit/           # 度量审计模块（没有产品：九种语言写的四个程序，和它们在九种语言下的每个度量的取值表）
├── tools/libclang/                #   libclang 18.1.1（win_amd64），不入库；目录为空时回落到系统 libclang
├── tools/arkts-compiler/          #   内置的 ArkTS 编译器（@ohos/typescript 4.2.3-r2）
├── docs/
│   ├── en/                          #   ★ 英文文档（本仓库的默认语言）
│   │   ├── metric-definitions.md    #   ★ 每个度量的口径、文献出处与偏差声明
│   │   ├── metric-provenance.md    #   ★ 出处台账：每个度量与每条坏味道的出处（三档）
│   │   ├── gap-list.md             #   ★ 欠缺清单：还差什么、卡在哪、代价多少
│   │   ├── language-frontend-roadmap.md  #   ★ 下一轮语言支持清单与前端形态契约
│   │   ├── frontend-capability-audit.md  #   ★ 九种语言前端能力审计
│   │   ├── cpp-frontend-guide.md   #   C/C++ 前端的实现记录与实测 ABI 结论
│   │   ├── rust-support.md          #   ★ Rust 支持：评估、实作、真值与极限
│   │   ├── infusion-mechanics-and-plan.md  #   inFusion 机制剖析与实现方案
│   │   └── design/                 #   ★ 四份设计报告
│   │       ├── 01-language-frontend-design.md  #   按语言：九种语言各一节 + 横向对照
│   │       ├── 02-metric-design.md  #   按指标：117 个计算器、113 个 id、四种作用域
│   │       ├── 03-smell-design.md  #   按坏味道：37 条规则 + 架构层 1 条 + 跨语言差异
│   │       └── 04-usage-design.md  #   按使用方式：CLI / 库 / CI / 契约 / 环境要求
│   └── zh/                          #   中文文档（同名文件，中文正文）
│       ├── README.md               #   中文 README（英文版是仓库根目录的 README.md）
│       ├── metric-definitions.md
│       ├── metric-provenance.md
│       ├── gap-list.md
│       ├── language-frontend-roadmap.md
│       ├── frontend-capability-audit.md
│       ├── cpp-frontend-guide.md
│       ├── rust-support.md
│       ├── infusion-mechanics-and-plan.md
│       └── design/                 #   四份设计报告（中文）
│           ├── 01-language-frontend-design.md
│           ├── 02-metric-design.md
│           ├── 03-smell-design.md
│           └── 04-usage-design.md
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
   │   metrics/     117 个度量（SIZE / COHESION / COUPLING /  │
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
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx -o build\report-cxx.json --html build\report-cxx.html

# 有编译数据库的工程：按各文件自己的编译参数解析
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <cpp 源码目录> --lang cxx --compile-commands build\compile_commands.json `
     -o build\report-cxx.json

# Java 工程
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\report-java.json

# 依赖地图（单独一页，同一轮的报告会链过去）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --deps-html build\deps-java.html

# 系统的城市图（单独一页，同一轮的报告会链过去）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --city build\city-java.html

# 同一张城市图，通道绑定到读者挑的度量上：楼高是它类型的复杂度，颜色也是复杂度
# （绑的不是缺陷时，颜色按这个值在城市里所在的四分位来读）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --city build\city-java.html --city-height CYCLO --city-color CYCLO --city-order LOC

# 系统的继承关系图（单独一页，同一轮的报告会链过去）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\report-java.json --html build\report-java.html --inheritance build\inheritance-java.html

# Python 工程（前端会调用本机的 CPython 解释器来解析源码）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <python 源码目录> --lang python -o build\report-python.json

# TypeScript 工程（编译器随前端 jar 一起走，前端会解包后用 node 跑）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <ts 源码目录> --lang typescript -o build\report-typescript.json

# 跨多种语言的系统：一次运行量完整个系统
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s <装着各语言源码的目录> --lang java,typescript `
     -o build\report-polyglot.json --html build\report-polyglot.html

# 查看已注册的前端
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main frontends

# 把一个前端看到的模型写成语言无关的 JSON（异语言前端写的是同一种格式）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main dump-model `
     -s arch-analyzer-java\src\test\resources\sample --lang java -o build\model.json

# 直接分析一个模型（规则按模型里的语言取）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     --model build\model.json -o build\report.json --html build\report.html

# 这一轮运行的模型，写成 FAMIX 元模型的 MSE 格式（inFamix 写它，多度量视图读它）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s arch-analyzer-java\src\test\resources\sample --lang java --mse build\model.mse

# 准确性核查：符号解析准不准、没解析出来的地方在哪、哪些度量靠得住
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main audit `
     -s arch-analyzer-java\src\test\resources\sample --lang java `
     -o build\accuracy.json --html build\accuracy.html
`@

CLI 选项：

| 选项 | 说明 |
|---|---|
| `-s, --source <dir>` | 源码根目录（必填） |
| `-o, --output <file>` | JSON 报告输出路径（机器可读契约） |
| `--html <file>` | HTML 报告输出路径（自包含单页，可直接打开） |
| `--deps-html <file>` | 依赖地图输出路径：自包含的一页，画出依赖图；同一轮的报告会链过去 |
| `--deps-level <x>` | 依赖地图画在哪一层：`package`（默认）、`type`、`service` 或 `container`；后两层是项目声明出来的那张架构 |
| `--city <file>` | 系统的城市图（单独一页）：包是街区、类型是楼，楼高是它持有的代码行数、颜色是它的缺陷数 |
| `--city-level <x>` | 城市图画在哪一层：`package`（默认）把类型放进街区，`type` 把类型的成员放进去 |
| `--city-height <measure>` | 楼高绑定的度量：默认 `LOC`；运行里类型层的任意度量都能写，`members` 与 `defects` 也一并给出 |
| `--city-width <measure>` | 楼宽绑定的度量：默认 `members` |
| `--city-color <measure>` | 楼颜色绑定的度量：默认 `defects`；绑的是别的度量时，按它在城市里取值所在的四分位来读 |
| `--city-order <measure>` | 街区里建筑先后顺序的度量：默认 `LOC`；最大的楼先画，剩下的并成一块 |
| `--inheritance <file>` | 系统的继承关系图（单独一页）：类型是图上的盒子，图的一行就是继承树的一层，实线是继承，虚线是类守的承诺 |
| `--mse <file>` | 这一轮运行的模型，写成 FAMIX 元模型的 MSE 格式：inFamix 写的就是它，多度量视图读的就是它，那个家族的工具因此能读这一轮的模型 |
| `--query <text>` | 问一个问题并打印答案：`edge ...` 问依赖，`entity ...` 问实体与它们的度量 |
| `--query-output <file>` | 把问题的答案写成 JSON，好让构建来读 |
| `--impact <range>` | 一次改动的波及范围：要读的 commit 区间，例如 `HEAD~3..HEAD`；报告会点名这次改动波及的实体，以及它走多远 |
| `--rules <file>` | 使用自定义规则文件；同目录下的 `architecture.yml` 会被一并读取 |
| `--lang <ids>` | 强制使用某个前端（`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`）；用逗号分隔写上多个 id，就是一次运行量一个跨多种语言的系统：各语言的模型并成一个模型，每种语言拿到自己的命名空间，一种语言的规则只作用在那种语言的实体上 |
| `--compile-commands <file>` | 读取 CMake 生成的 `compile_commands.json`，按各文件自己的编译参数解析 |
| `--exclude <path>` | 跳过这个路径片段（可重复）。构建产物目录（`target` / `build` / `out` / `dist` / `node_modules` / `__pycache__` / `.git` 等）默认已排除 |
| `--model <file>` | 分析一个模型文件（由异语言前端写出的 `archanalyzer.model.v5`） |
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

### 一次运行覆盖多种语言

跨多种语言的系统是一个系统，所以一次运行就该一次把它量完。
`--lang java,typescript` 把两种语言的源码都读进来，把两个模型并成一个模型，
一次分析整个系统：一份金字塔、一个质量指数、一份报告、一组缺陷。
两种语言可能把包和类型取成同一个名字，而一个模型里放着两个同名的类型就两个都量不准，
所以每种语言都拿到自己的命名空间——TypeScript 样例里那个 `core.Service` 类型，
在合并后的模型里读作 `typescript.core.Service`。规则走的是同一条线：判据的阈值跟着
写这条规则的那种语言的惯例走，所以一种语言的规则只作用在那种语言的实体上。

在仓库的样例上实测（Java 8 个类型、TypeScript 8 个类型）：一次运行的包、类型、成员、
代码行数、复杂度与缺陷条数都是两次运行之和，而系统的质量指数是一个数
（每千行 172.63），不是两个（163.32 与 178.77）。

### 模型写成 MSE 格式

MSE 是 FAMIX 元模型的格式：一个系统的模型写成一串节点，每个节点带着它所代表的那个
实体的度量。inFamix 写的就是这个格式，多度量视图读的就是这个格式，所以
`--mse <file>` 把这一轮运行的模型交给那个家族的工具。

文件里有模型的语言、模型里每个包的一个命名空间与一个包、每个文件一个文件锚点、
每个类型一个类、每个成员一个方法、每个字段一个属性、类型之间的继承、数据访问与
调用。写进去的度量是格式的读者认识的那几个：类层是 `CBO`、`NOA`、`NOM`、
`NOPUBM`、`DIT`、`LCC`、`LCOM`、`CPFD`、`RFC`、`TCC`、`WOC`，方法层是 `LOC`、
`CYCLO`、`ATFD`、`MAXNESTING`、`NOPAR`。运行里没有的度量宁可不写，也不猜。

包里的自由函数不属于任何类型，而格式的读者要求每个方法都属于一个类，所以有自由
函数的包会得到一个自己的类，自由函数就是这个类的成员。

在仓库的样例上实测：Java 样例的文件里有 8 个类、75 个方法、233 行代码、124 点复杂度
——与同一轮报告里的数字一致。格式自己的解析器（多度量视图的 PEG 文法）读得了这个
文件：349 个节点，同样的 8 个类、同样的包、同样的文件。跨两种语言的系统的文件里
两种语言的类都在，每个包的名字前面都带着语言（`java::com::example::app` 与
`typescript::ts::shop`）。

### 五种看法，一份数据

| | JSON（`-o`） | HTML（`--html`） | 依赖地图（`--deps-html`） | 城市图（`--city`） | 继承关系图（`--inheritance`） |
|---|---|---|---|---|---|
| 用途 | 机器可读契约：CI 门禁、回归对比、外部工具消费 | 人读的评审页：总览、金字塔、质量、缺陷清单、热点、依赖、度量 | 架构的形状：分层画出的依赖图，带循环与枢纽 | 一眼看到各部分的大小与质量：包是街区，类型是楼 | 类型的形状：类的树与契约的树，以及把它们连起来的承诺 |
| 内容 | `system` / `modelCompleteness` / `thresholdBaseline` / `qualityModel` / `pyramid` / `relations` / `packages` / `qdi` / `flaws` / `metrics` | 同一份数据的分节呈现，每条缺陷可下钻到「条件 / 实际值 / 阈值」；依赖按包对一行，每一行都能打开依赖地图上的这一对 | 同一批边，画出来：移动与缩放、搜索、按类型过滤、聚焦一个节点或一对，以及导出成 Mermaid 图 | 楼的高度、宽度与颜色是读者绑到通道上的度量（默认是 `LOC`、`members` 与缺陷数），街区之间的路是模型里的依赖；页面列出它给出的度量与它绑定的度量 | 类型是盒子、继承是线：图的一行就是树的一层，实线是继承、虚线是承诺，图下的表点名每个类型的深度、子类、承诺与后代 |
| 依赖 | 无 | 无（样式、脚本、数据全部内联，双击即可打开） | 无（图在服务端算好，页面自带） | 无（图在服务端算好，页面自带） | 无（图在服务端算好，页面自带） |

质量指数用两个行数归一化：含注释与空行的代码行数，以及真正承载代码的行数。inFusion 只公布第一个，
机制分析要求两个都写出来，所以 JSON 报告里 `normalizedPerKloc` 与
`normalizedPerKlocEffective` 并排放在 `totalLoc` 与 `totalEffectiveLoc` 旁边，
页面上两者都列出来。报告还会说清某一种缺陷单个值多少：缺陷数、单个的值、这一类的总值。

---

## 4. 规则文件（阈值全部外置）

| 文件 | 条数 | 覆盖的缺陷 |
|---|---|---|
| `core rules/class-flaws.yml` | 21 | God Class、God Class（inFusion 口径）、Blob Class、Data Class、Schizophrenic Class、Distorted Hierarchy、Unnecessary Coupling、Underutilized Interface、Excessive Coupling、Data Clumps、Refused Bequest、Tradition Breaker、Middle Man、Utility Class、Duplicated Code、Significant Sibling Duplication、Significant Internal Duplication、Divergent Change、Speculative Generality、Shotgun Surgery、Exposed State |
| `core rules/method-flaws.yml` | 8 | Feature Envy、Intensive Coupling、Long Method、Blob Operation、Complex Method、Long Parameter List、Message Chains、Deep Nesting |
| `core rules/package-flaws.yml` | 6 | SAP Breaker、Unstable Dependencies、Significant External Duplication、God Module、Blob Module、Data Module |
| `cxx rules/cxx-flaws.yml` | 32 | 与上面一一对应，判据按 C/C++ 语义调整 |
| `python rules/python-flaws.yml` | 33 | 与上面一一对应，判据按 Python 语义调整（缩进、参数、属性） |
| `typescript rules/typescript-flaws.yml` | 33 | 与上面一一对应，判据按 TypeScript 语义调整（属性访问、类成员） |
| `typescript rules/javascript-flaws.yml` | 33 | 与上面一一对应，判据按 JavaScript 语义调整（无接口、无访问器惯例） |
| `arkts rules/arkts-flaws.yml` | 33 | 与上面一一对应，判据按 ArkTS 语义调整（`build()` 是 UI 构建方法） |
| `kotlin rules/kotlin-flaws.yml` | 33 | 与上面一一对应，判据按 Kotlin 语义调整（`val`/`var`、`data class`） |
| `go rules/go-flaws.yml` | 31 | 与上面一一对应；Go 没有实现继承，`REFUSED_BEQUEST` 不适用而删除，其余按 Go 语义改判据 |
| `rust rules/rust-flaws.yml` | 32 | 与上面一一对应；Rust 没有类继承，`REFUSED_BEQUEST` 不适用而删除，其余按 Rust 语义改判据 |
| `core rules/architecture.yml` | — | 架构层（结构判定）的阈值 |

阈值住在基线文件里，规则按名字引用它：

| 文件 | 说明 |
|---|---|
| `core baselines/academic-baseline.yml` | 学术基线（**14 个**常量）：FEW=5、VERY_HIGH=47、TIGHT_COHESION=0.333、WOC_GOD_CLASS=65、ATFD_FEATURE_ENVY=5、LAA_FEATURE_ENVY=0.333、CYCLOMATIC_HIGH=10、LOC_BLOB_CLASS=1000、DEPTH_HIERARCHY_MAX=6、CPFD_MANY=3，以及两个继承比率行业区间的四个端点（ND_RANGE_LOW=0.2、ND_RANGE_HIGH=0.6、HIT_RANGE_LOW=0.1、HIT_RANGE_HIGH=0.3）；每个常量都写明出处 |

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
   **每个度量还有自己的绝对真值**：核心引擎的手工模型给 113 个指标 id 各配一个手算的期望值，
   元测试 `everyMeasureHasAValueCountedByHand` 让「新增指标而不配真值」变成构建失败；
   八个前端各读一个小到能用铅笔核对的样例，把复杂度、嵌套深度、LOC/NLOC、可见性、
   访问器判定与耦合族断言成绝对值（`MetricGroundTruthTest` 系列，共 96 例）。
8. **libclang 绑定用 FFM 而不是 JNA**，并对 CXDiagnostic 的 ABI 差异做运行期探测，
   详见 [`cpp-frontend-guide.md`](cpp-frontend-guide.md)。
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
    （任意语言实现，输出语言无关的模型 JSON `archanalyzer.model.v5`）。
    契约已经实现：`ModelJson`（schema）、`ModelImporter`、`ModelExporter`，
    外加成对的 CLI 命令 `dump-model` 与 `analyze --model`。
    往返无损由 `ModelJsonRoundTripTest` 用真实样例工程盯着：
    模型写成 JSON 再读回来，每个实体的每个度量值与每条缺陷都不变。
    详见 [`language-frontend-roadmap.md`](language-frontend-roadmap.md)。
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
    各语言的判定方式写在 [`metric-definitions.md`](metric-definitions.md) §0.6。

---

## 6. 路线图

| 里程碑 | 内容 | 状态 |
|---|---|---|
| M0 | 多模块骨架、SPI、报告契约 | ✅ |
| M1 | FAMIX 中间模型 + 度量引擎 + 单元测试 | ✅ |
| M2 | 判定引擎 + 规则外置 + Java 前端端到端 | ✅ |
| M3 | **C/C++ 前端（libclang）+ 双前端一致性核对 + 度量/规则扩充到 68/24**（M5 起已扩到 100/26） | ✅ |
| M4 | HTML 报告、增量分析、IDE 集成、项目自适应阈值 | HTML ✅ / 其余 ⏳ |
| M5 | **指标准确性审计与修正 + Python 前端（CPython ast）** | ✅ |
| M6 | **前端形态放开（进程外前端 + 语言无关模型契约）+ JS / TS / ArkTS / Kotlin / Go 前端** | 全部 ✅（契约 + 五个新前端），见 [`language-frontend-roadmap.md`](language-frontend-roadmap.md) |

---

## 7. 当前已知限制

- C/C++ 的模板按声明与实例化建模：模板体在两处可见 —— 头文件**单独作为翻译单元解析**时，
  libclang 直接给出模式（pattern）成员体里的语句；模板只在**使用处**被隐式实例化时，那一遍解析只给出成员声明，
  **前端因此做第二遍解析** —— 把工程自己写下的显式实例化连同代码里用到的实参补到文件末尾再解析一遍，
  模板内部的语句、状态读写与调用都进模型，第二遍解析不会把已经看见的模板体弄丢；
  **头文件按包含它的翻译单元的编译参数解析**，编译数据库里的 include 路径与宏因此不丢，标准库头文件找得到；
  宏展开按 FQN 归并；
- 阈值以学术基线为起点（Lanza & Marinescu：FEW=5、VERY_HIGH=47、TCC<1/3、LAA<1/3），
  并在本仓库自身的 1 万行 Java 上做过一轮标定（见 `metric-definitions.md` §12）；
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
  `REFUSED_BEQUEST` 在 Go 上不适用，已从 Go 的规则集里删除（31 条而非 36 条）；
- Go 不做跨表达式推断（`x := f()` 的类型不推），调用结果类型不传播，
  这些位置的 ATFD / FDP 偏小；
- ArkTS 的 UI 树已经进模型：ArkUI 声明式 DSL 里的构建调用作为写树那个包的一个自由函数进模型，
  工程的名字压过框架的名字；仍然留下的是：类型的耦合不算 builder，而带属性链的树随本仓库走的编译器读不了；
- JavaScript 的类型靠推断：没有 JSDoc 的字段、回调参数都是 `any`，不计引用；
- **JavaScript 的 `UNDERUTILIZED_INTERFACE` 换了标记**：JS 没有接口语法，判据落在**导出的类型**上（`is_exported == 1 and fanin == 0 and nom >= 1`），而「没有模块依赖它」说的是分析范围内没有依赖；
  规则保留在规则集里以便九种语言逐条对齐，原因写在规则文件与测试里；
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
| [`metric-definitions.md`](metric-definitions.md) | 每个度量的口径、文献出处、有意为之的偏差，以及阈值标定记录 |
| [`metric-provenance.md`](metric-provenance.md) | 出处台账：113 个度量 id 与 36 条坏味道规则逐条指到文献、工具帮助文档或坏味道目录，并区分「文献 / 派生 / 本工具自定义」三档 |
| [`gap-list.md`](gap-list.md) | 欠缺清单：还差什么、卡在哪、代价多少，按模型 / 规则 / 度量 / 前端 / 引擎 / 测试 / 文档七类列出 |
| [`design/01-language-frontend-design.md`](design/01-language-frontend-design.md) | 按语言：九种语言各一节（形态、解析器、类型策略、样例数字、已知限制）+ 横向对照 + 新增一种语言的代价 |
| [`design/02-metric-design.md`](design/02-metric-design.md) | 按指标：117 个计算器 / 113 个 id / 四种作用域、完整指标表、同一 id 的多作用域、恒为 0 的指标 |
| [`design/03-smell-design.md`](design/03-smell-design.md) | 按坏味道：33 种的逐条判据与严重度带、13 条有跨语言差异的规则、表达式语言、QDI 算法 |
| [`design/04-usage-design.md`](design/04-usage-design.md) | 按使用方式：命令行、库嵌入、CI 门禁、模型契约、环境要求、扩展步骤、故障排查 |
| [`cpp-frontend-guide.md`](cpp-frontend-guide.md) | C++ 前端的实现记录与实测 ABI 结论 |
| [`frontend-capability-audit.md`](frontend-capability-audit.md) | 九种语言前端能力审计：每种语言能测什么、测不了什么、为什么 |
| [`metric-capability-audit.md`](metric-capability-audit.md) | 度量能力审计：113 个度量在九种语言里各自能表示什么意思——1017 格，每一格一个判定——以及它查出的欠缺 |
| [`metric-audit.md`](metric-audit.md) | 度量审计：113 个度量 id 逐格取值（第一个程序 217 格、1953 个数，第二个程序 807 格、7193 个数，第三个程序的十四个度量与第四个程序的十一个度量，都写成九种语言），以及审计查出的事 |
| [`rust-support.md`](rust-support.md) | Rust 支持：三个文法选项的评估、文法在 28 个真实 crate 上的实测、Rust 逼出来的两个模型决定、做出来的东西、规则的真值与极限 |
| [`language-frontend-roadmap.md`](language-frontend-roadmap.md) | 下一轮语言支持清单（JS / TS / ArkTS / Kotlin / Go）、前端形态与模型契约、顺序与风险 |
| [`infusion-mechanics-and-plan.md`](infusion-mechanics-and-plan.md) | inFusion 三段式推理引擎的完整机制剖析、24 类缺陷的判据与阈值来源、Java 语境下的实现映射表 |
| [`archguard-benchmark.md`](archguard-benchmark.md) | 与 ArchGuard 的对标：Thoughtworks 那个平台做了什么、本工具没做什么、查出的十个差距，以及关掉其中四个的依赖地图与关掉第五个的依赖边表 |

---

## 9. 协议

本仓库的代码以 **MIT** 协议发布，每个源文件的头部都带着同一段协议声明，
正文见 [`LICENSE`](../../LICENSE)。Go 前端内置的 ANTLR 文法（`arch-analyzer-go/src/main/antlr4/`）
来自 antlr/grammars-v4 的 `golang/`，遵循它自己的 BSD-3 协议，声明保留在文法文件头部。Rust 前端内置的 ANTLR 文法（`arch-analyzer-rust/src/main/antlr4/`）
来自同一个收集的 `rust/` 文法，遵循它自己的 MIT 协议，声明保留在文法文件头部；五处本地补丁写在文件自己里。

---
