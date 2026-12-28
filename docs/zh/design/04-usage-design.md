> [../../en/design/04-usage-design.md](../../en/design/04-usage-design.md) | **中文**

# 使用方式设计报告

## 1. 三种使用方式

| 方式 | 入口 | 适合 | 依赖 |
|---|---|---|---|
| **命令行** | `io.github.maijunsec.archanalyzer.core.cli.Main` | CI 门禁、人工评审、批量跑 | 需要把前端 jar 放进 classpath |
| **作为库** | `Analyzer` / `FrontendRegistry` / `RuleLoader` | 自定义工具、插入自己的平台、单元测试 | 需要写 Java 代码 |
| **模型契约** | `archanalyzer.model.v5` | 进程外前端、异语言前端、长期存档 | `dump-model` 写出，`analyze --model` 读入 |

三者用的是**同一套东西**：输入是源码，输出是报告；区别只在中间多了一层契约。

## 2. 命令行

### 2.1 四条命令

```
io.github.maijunsec.archanalyzer.core.cli.Main analyze      分析源码或模型，写出报告
io.github.maijunsec.archanalyzer.core.cli.Main audit        核查这份报告的数字能不能信
io.github.maijunsec.archanalyzer.core.cli.Main dump-model  把模型写成语言无关的 JSON
io.github.maijunsec.archanalyzer.core.cli.Main frontends   列出已注册的前端
```

`frontends` 的实际输出（本机实测）：

```
Registered frontends:
  cxx -> C/C++ (libclang)
  java -> Java
  python -> Python (CPython ast)
  typescript -> TypeScript (TypeScript compiler)
  javascript -> JavaScript (TypeScript compiler)
  arkts -> ArkTS (ArkTS compiler)
  kotlin -> Kotlin (Kotlin compiler)
  go -> Go (ANTLR grammar)
```

> 某个前端缺少依赖时，它不会把其它前端拉下来：注册表逐个加载，
> 坏掉的只记在 `could not be loaded` 下面。这条规则应当是命令行的设计约束。

### 2.2 `analyze` 的选项

| 选项 | 说明 |
|---|---|
| `-s`, `--source <dir>` | 源码根目录（与 `--model` 互斥） |
| `-o`, `--output <file>` | JSON 报告输出路径 |
| `--html <file>` | HTML 报告输出路径（自包含单页） |
| `--lang <id>` | 强制使用某个前端（`java` / `cxx` / `python` / `typescript` / `javascript` / `arkts` / `kotlin` / `go`） |
| `--model <file>` | 分析一个模型文件（与 `--source` 互斥） |
| `--rules <file>` | 使用自定义规则文件；同目录下的 `architecture.yml` 会一并读取 |
| `--compile-commands <file>` | 读取 CMake 生成的 `compile_commands.json`（C/C++ 前端） |
| `--exclude <path>` | 跳过这个路径片段（可重复） |
| `--fail-on-high` | 检出 HIGH / CRITICAL 时退出码为 1（CI 门禁） |
| `--baseline <x>` | 阈值基线：`academic`（默认）、`adaptive`（按项目自身分位数）、或基线 YAML 文件路径 |
| `--quality-model <file>` | 质量模型文件：设计属性到质量属性的映射与各属性权重；默认用工具自带的 `quality-model.yml` |
| `--save-snapshot <file>` | 把本次运行写成快照（历史基线） |
| `--snapshot <file>` | 与上一次快照对比 |
| `--only-new` | 只报快照里没有的缺陷（需要 `--snapshot`） |
| `--probe <n>` | 核查时每个度量看多少个实体（用来量「这个度量依赖哪类引用」），0 表示跳过 |

**默认排除的目录**（不用一个一个地去排除）：

```
target build out dist obj node_modules __pycache__ .venv venv .tox
.mypy_cache .pytest_cache .ruff_cache .cache .next .nuxt .gradle
.idea .vscode .git .svn .hg cmake-build-debug cmake-build-release
```

原因很简单：这些目录里是源码的**拷贝**。看它们会导致同一个类被算两次，
而且两份拷贝会被判成“重复代码”。

### 2.3 退出码

| 退出码 | 含义 |
|---|---|
| `0` | 正常结束（可能有缺陷，但没有达到门禁阈值） |
| `1` | 分析失败（异常），或带 `--fail-on-high` 且检出了 HIGH / CRITICAL |
| `2` | 用法错误（少必需参数、选项不识别、没有可用前端） |

### 2.4 命令行打印出什么

```
=== ArchAnalyzer summary ===
Packages: 3   Types: 8   Methods: 75   LOC: 233
Model completeness: 100.0% resolved (0 unresolved of 253)
QDI: total=38.05  normalized=163.32 per KLOC
Thresholds: academic (14 constants)

Detected flaws:
  1. [MEDIUM  ] 特性依恋 (Feature Envy)                        ...\sample\com\example\app\GodClass.java:155
       [ok] fdp <= 5.0 (actual fdp=2, threshold 5)
       [ok] atfd > 5.0 (actual atfd=9, threshold 5)
       [ok] laa < 0.333 (actual laa=0, threshold 0.333)
```

每一条缺陷都带判定轨迹：哪一个子条件没过、实际值是多少、阈值是多少。

阈值来自基线文件（`baselines/academic-baseline.yml`）。`Thresholds:` 那一行写明本次生效的
是哪一套基线；JSON 报告的 `thresholdBaseline` 段与 HTML 报告的「阈值来源 / Threshold Source」
一节，给出每个阈值的值与它的出处。质量模型同样来自文件（`quality/quality-model.yml`）：
`Quality model:` 那一行写明本次生效的是哪一个模型，JSON 报告的 `qualityModel` 段与 HTML 报告的
「质量模型 / Quality Model」一节，给出设计属性到质量属性的映射、各属性的权重，以及文件来自哪里。换成 `--baseline adaptive` 时，三个分布型阈值会换成被测
项目自身的分位数（VERY_HIGH 取 WMC 的 P90、FEW 取类级 ATFD 的 P90、TIGHT_COHESION 取
TCC 的 P10，样本不足时回退到学术基线），其余阈值不变。

### 2.5 典型用法

```powershell
# 构建
$env:M2_HOME='D:\development\apache-maven-3.10.3'
$env:JAVA_HOME='D:\development\jdk-25.0.2'
$env:PATH="$env:M2_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
& "$env:M2_HOME\bin\mvn.cmd" -B install          # 必须在根 pom.xml 上跑

# 分析一个 Java 工程（JSON + HTML）
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java -o build/report.json --html build/report.html

# 分析一个有编译数据库的 C++ 工程
java --enable-native-access=ALL-UNNAMED -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s cpp-src --lang cxx --compile-commands build/compile_commands.json -o build/report-cxx.json

# 把模型存成契约文件，供异语言前端使用
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main dump-model -s src/main/java --lang java -o build/model.json

# 分析一个模型（规则按模型里的语言取）
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze --model build/model.json -o build/r.json --html build/r.html
```

> **注意**：必须在根 `pom.xml` 上跑 maven。在子模块目录里跑，只会构建那一个模块。

### 2.6 准确性核查：这些数字能不能信

`analyze` 回答「代码里有什么问题」，`audit` 回答另一个问题：**这些数字本身可不可信**。
一个分析报告里的数字有两类来源：前端从源码里量出来的（行数、复杂度），
和度量引擎从模型里算出来的。后者只和模型一样好，而模型只和「找到的引用」一样好。

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main audit `
     -s src/main/java --lang java -o build/accuracy.json --html build/accuracy.html
```

核查给出三张表：

| 表 | 内容 | 回答的问题 |
|---|---|---|
| **解析准确性** | 五类引用（类型引用 / 属性访问 / 方法调用 / 继承 / 全局数据访问）各自的总数、已解析数、未解析数与解析率 | 符号解析准不准 |
| **未解析引用清单** | 每一处没找到的引用：文件、行号、名字、原因 | 没解析出来的地方在哪、为什么 |
| **度量可计算性** | 每个度量的作用域、实体数、可算个数、覆盖率、零值数、最小 / 中位 / 最大值 | 哪些指标算得出来、哪些是空的 |

第四件事是**把「度量依赖哪类引用」量出来**，而不是写死：核查会把模型按类别重建一次，
把某一类引用从模型里拿掉，再看每个度量的值变没变；变了，就说明这个度量读的是这一类引用。
因此这张表不会和实现走偏 —— 改了实现，表自己会变。

结论只有三种，且不带任何自造的阈值：

| 结论 | 含义 |
|---|---|
| `COMPLETE` | 度量依赖的每一类引用都统计过，而且都解析成功 |
| `INCOMPLETE` | 有引用没解析出来，或者有度量依赖的引用类别前端根本没统计；清单里点名是哪几类 |
| `UNMEASURED` | 前端根本没找过引用，完整度无从判断 |

**核查不改任何阈值，也不产生任何缺陷**。它只是把「结论建立在多完整的模型上」摆到台面上。

其中要分清的是：**「前端没统计过这一类引用」和「这一类引用都解析成功了」不是一回事。**
度量依赖某一类引用，而前端从来没统计过它，那么这些数字算得出来，却没人说得清它们所依据的
引用解析得好不好 —— 解析率是空的，不是 100%。核查把这种度量单独列在
`unmeasuredDependencies` 里，结论也相应地不是 `COMPLETE`。

## 3. 报告怎么被消费

### 3.1 JSON 报告的九个节

| 节 | 内容 | 谁用 |
|---|---|---|
| `system` | 系统名称 | 人 |
| `modelCompleteness` | 总引用数 / 未解析数 / 完整度比例，另有按引用类别分的解析率 | 门禁（完整度低于阈值就不可信） |
| `pyramid` | 包 / 类 / 方法 / 行数 / 平均复杂度等 | 人 |
| `relations` | 五类边的原始证据 | 工具 |
| `packages` | 包级的耦合、不稳定度、偏离主序列的距离 | 工具 |
| `qdi` | 质量债务指数（总值、每 KLOC 归一值、按缺陷 / 属性分组） | 门禁 |
| `flawCounts` | 按缺陷种类的计数 | 门禁 |
| `flaws` | 缺陷明细（含证据、判定轨迹、建议） | 人 / 工具 |
| `metrics` | 每个实体的全部度量值 | 工具 |

同一份数据的两种视角：JSON 给机器，HTML 给人。HTML 是自包含的（样式、脚本、数据全部内联），双击即可打开。

### 3.2 QDI 怎么读

```
QDI total      = Σ (缺陷分数 × 质量模型权重)
QDI normalized = 1000 × QDI total / LOC
```

`normalized` 才是可比的数：项目大小不同时，总量不可比，每 KLOC 的债务才可比。

## 4. CI 门禁

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java -o build/report.json --fail-on-high
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }   # 有 HIGH / CRITICAL 就失败
```

推荐的门禁策略：

| 门禁 | 怎么做 | 适合 |
|---|---|---|
| **严重度门禁** | `--fail-on-high` | 已有设计规范、不能出现新的 HIGH |
| **质量债务门禁** | 读 JSON 的 `qdi.normalized`，超过阈值就失败 | 项目有长期趋势、要看下降而不是绝对值 |
| **完整度门禁** | `modelCompleteness.resolutionRatio` 低于阈值就失败 | 规模快、前端新加的语言前端 |
| **回归对比** | 两次报告做 diff（用 `dump-model` + `analyze --model` 得到可比的模型） | 重构期间的设计漂移 |
| **新增缺陷门禁** | `--save-snapshot` 存档 → `--snapshot` + `--only-new` + `--fail-on HIGH` | 有历史基线、只关心这次改动有没有变坏 |

快照门禁的完整写法（机制分析推荐的三条门禁里的第一条）：

```powershell
# 每次提交把这次的快照存下来
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s src/main/java --lang java `
     --save-snapshot build/arch-snapshot.json -o build/report.json
# 只看比上次多了什么；有新的 HIGH / CRITICAL 就失败
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze -s src/main/java --lang java `
     --snapshot build/arch-snapshot.json --only-new --fail-on HIGH
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
```

> `modelCompleteness` 很重要：它判断的是“这份报告可信不可信”。
> 完整度 100% 意味着每一个引用都在模型里找到了。

> **各语言的「缺口」含义不完全一样**：TypeScript / Kotlin 只把「本文件期望存在、工程里却没有的类型」记为缺口，
> Java 用符号求解结果判定，Go 用包限定符判定，C/C++ 用外部类型名单判定；
> **Python 无法区分「第三方包里的类型」与「工程内缺失的类型」，因此推不出类型的 owner 一律不算缺口** ——
> 它的完整度读作「没有已知的缺口」，而不是「每一个引用都解析成功」。跨语言比较这个数字时要注意。

## 5. 作为库嵌入

五个类够用了：

| 类 | 作用 |
|---|---|
| `FrontendRegistry` | 找前端（`find` / `resolve` / `all` / `describe`） |
| `SourceFrontend` | 前端 SPI：`languageId` / `displayName` / `parse` / `defaultRules` / `commentStyle` |
| `Analyzer` | 跑完整流水线：度量 → 规则 → 架构层 → QDI |
| `RuleLoader` | 读规则（从文件或从 classpath 资源） |
| `ModelImporter` / `ModelExporter` | 模型与 JSON 契约之间转换 |

```java
SourceFrontend frontend = FrontendRegistry.find("java").orElseThrow();

SystemModel model = frontend.parse(
        ParseRequest.ofSources(List.of(Path.of("src/main/java"))));

List<Rule> rules = frontend.defaultRules();          // 这口语言自带的规则集
AnalysisResult result = new Analyzer(
        rules,
        QualityModel.defaults(),
        Analyzer.defaultMetrics(),
        ArchitectureConfig.defaults())
    .analyze(model);

new ReportWriter().write(result, Path.of("build/report.json"));
new HtmlReportWriter().write(result, Path.of("build/report.html"));

for (FlawInstance flaw : result.flaws()) {
    if (flaw.severity().rank() >= 3) {
        System.out.println(flaw.name() + " @ " + flaw.location());
    }
}
```

还可以直接用自己的规则集：

```java
List<Rule> rules = RuleLoader.load(Path.of("team-flaws.yml"));
ArchitectureConfig config = ArchitectureConfig.load(Path.of("architecture.yml"));
```

## 6. 模型契约 `archanalyzer.model.v5`

契约的权威定义在 `core/model/ModelJson.java`，这里的 record 就是 JSON 的字段。

| 字段 | 含义 |
|---|---|
| `version` | 契约版本（当前 `4`） |
| `name` | 系统名 |
| `language` | 语言 id，决定用哪份规则集 |
| `commentStyle` | 注释风格（决定怎么数行、怎么计 NLOC） |
| `packages` | 包：子包、行、自由函数与全局变量 |
| `types` | 类型：属性、成员、父类名、大小、**是否对外导出**，以及**未使用的 import**（可选，缺省即没有） |
| `relations` | 五类边：ACCESS / CALL / REFER / INHERIT / GLOBAL_ACCESS |
| `references` | 引用的解析情况（完整度的分子、分母） |

**两个关键设计**：

1. **类型层级与「自有数据」不在契约里**。契约只给父类的**名字**，层级在加载时派生；
   「自有数据」也在加载时沿继承链判定。这样所有前端对同一段代码产出同一个模型。
2. **往返无损**。八种语言均做过验证：`dump-model` 写出的 JSON 再用 `analyze --model` 分析，
   与直接分析的结果逐项相同（各节 + 缺陷清单）。

## 7. 每种语言的环境要求

| 语言 | 外部依赖 | 查找顺序 | 缺丏时的表现 |
|---|---|---|---|
| Java | 无（java-parser 已打包） | — | — |
| C/C++ | **libclang** | 系统属性 `archanalyzer.libclang` → 环境变量 `ARCHANALYZER_LIBCLANG` → `tools/libclang/`（工作目录或其任一父目录）→ 系统库名 | 前端报错，其它前端不受影响 |
| Python | **CPython 3** | 系统属性 `archanalyzer.python` → 环境变量 `ARCHANALYZER_PYTHON` → PATH 上的 `python` → `python3` | 同上（每个候选都会探测版本，避开 Windows 的 `python3` 应用别名） |
| TypeScript / JavaScript / ArkTS | **node**（编译器随前端 jar 走；ArkTS 随 jar 走的是它自己的 ArkTS 编译器） | 系统属性 `archanalyzer.node` → 环境变量 `ARCHANALYZER_NODE` → PATH 上的 `node` → `nodejs` | 同上 |
| Kotlin | 无（kotlin-compiler-embeddable 已打包） | — | — |
| Go | 无（文法随前端一起打包） | — | — |

> TypeScript 前端不需要 npm，也不需要联网：编译器以 webjar 形式随 Maven 进来并打进前端 jar，
> 前端在运行时把它解包成 node 模块。**只需要 node 本身**。

## 8. 扩展

### 8.1 新增一种语言

1. 新建一个 Maven 模块，依赖 `arch-analyzer-core`；
2. 实现 `SourceFrontend`：`languageId` / `displayName` / `parse` / `defaultRules` / `commentStyle`；
3. 把模型投影到语言无关的模型上（包 / 类 / 属性 / 成员 / 五类边）；
4. 写一份规则集 `resources/rules/<lang>-flaws.yml`；
5. 在 `src/main/resources/META-INF/services/io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend` 里注册它；
6. 在根 `pom.xml` 的 `<modules>` 里加上模块；
7. 写测试：前端测试 + 模型往返测试 + 规则测试 + 跨语言一致性测试。

core、CLI、报告层**零改动**。

**代价**：两种形态可选。若语言有官方编译器且它能给出类型（TypeScript / ArkTS / Kotlin 的做法），
就把它嵌进来（形态 A）；若编译器是进程外的工具（像 Python 的 `ast`、Go 的语法包），
就用进程外前端 + 模型契约（形态 B）。

### 8.2 新增或调整一条规则

见《坏味道设计报告》§9。一句话：阈值改在 YAML 里，不动代码。

### 8.3 用自己的阈值

```powershell
java -cp $cp io.github.maijunsec.archanalyzer.core.cli.Main analyze `
     -s src/main/java --lang java --rules team/flaws.yml `
     -o build/report.json
```

`--rules` 指向的文件里的规则会**替代**前端自带的规则集；
同目录下的 `architecture.yml`（如果有）会一并被读取，用来设定架构层的阈值。

## 9. 故障排查

| 现象 | 原因 | 处理 |
|---|---|---|
| `No frontend available. Registered: ...` | 缺少前端 jar，或 `--lang` 写错 | `frontends` 命令看已注册的前端；确认 classpath 里有它的 jar |
| `could not be loaded` 出现在 `frontends` 输出里 | 前端缺依赖（如 libclang 找不到） | 按上表设置环境变量；其它语言不受影响 |
| `no usable Python interpreter was found` | 本机没有 Python 3 | 设 `ARCHANALYZER_PYTHON` 指向解释器 |
| `libclang could not be loaded` | libclang 不在路径上 | 设 `ARCHANALYZER_LIBCLANG` 或把 `tools/libclang/` 放到工作目录上层 |
| 类型全部是 `any`（TS 前端） | 编译器的 `lib.*.d.ts` 没解包 | 确认前端 jar 里的 webjar 完整（本仓库的 typescript webjar 含 107 个 `lib/lib.*.d.ts`） |
| `Model completeness` 低于 100% | 引用了工程内不存在的类型 | 看 JSON 的 `modelCompleteness`；检查本前端的解析器是否正确 |
| C/C++ 缺少标准库类型 | 本机没有 C 编译器，头文件找不到 | 提供 `compile_commands.json`（`--compile-commands`）：编译数据库登记的翻译单元带着 include 路径，**头文件按包含它的翻译单元的编译参数解析**，标准库因此找得到 |

## 10. 容量与性能

实测（本仓库自身的 Java 源码，共 94 个包 / 995 个类 / 6 374 个成员 / 73 846 行）：

| 指标 | 值 |
|---|---|
| 分析耗时 | 见 `build/full-build.log` 与 `build/cli-self-repo.log` |
| 模型完整度 | 100%（64 846 个引用，0 个未解析） |
| 检出缺陷 | 1 704 条，覆盖 37 种坏味道 |
| QDI | 4 101.75，每千行 55.54 条（每千行有效代码 61.19 条） |

完整度 100% 意味着 64 846 次引用全都落到了模型里的实体上。之前唯一没落上去的那一次 —— 默认包样例里的
`Helper`（该文件没有包声明，符号求解器没有根可以落）—— 现在解析得到了：不声明包的文件，它的求解器根就是持有它的目录（D16 补齐了源根，而默认包的那个文件没有包名；见 G32）。

**真实工程上的容量**（本机 Python 3.15 标准库 `Lib/`，2678 个 `.py` 文件、源码约 107.6 万行）：

| 指标 | 值 |
|---|---|
| 语料规模 | 2678 个文件 / 约 107.6 万行源码 |
| 模型规模 | 173 个包 / 15,410 个类型 / 72 456 个成员 / 6,395 个自由函数 / 790 439 行代码 |
| 分析耗时 | 508 秒（仅分析，`-Xmx6g`，JDK 25.0.2），约 0.19 秒一个文件 |
| 模型完整度 | 99.95%（372 856 个引用，202 个未解析） |
| 检出缺陷 | 23 911 条，覆盖 37 种坏味道 |
| QDI | 53591.29，每千行 67.8 条（每千行有效代码 79.09 条） |

这个 99.94% 是解析器今天在整库上能达到的水平：类型引用与全局访问的解析率都是 100%，
调用 99.96%、属性 99.91%。剩下的 211 条引用大多指向分析范围之外
（C 实现的函数、第三方包、运行期注入的对象）。

第一次跑这份语料是**跑不完的**：解析器跟着两个互相调用的变量绕圈，栈用光。
修好之后整库分析一次 508 秒（含这次运行的报告，见《度量口径》§12.1 与 §11 第 32–40 条）。

**C 工程上的容量**（Zig 0.17.1 工具链带着的 musl 的 C 库 —— `src/`、`include/` 与 `arch/x86_64/`，
1386 个文件、1060 个编译单元与 303 个头文件）：

| 指标 | 值 |
|---|---|
| 语料规模 | 1386 个文件 / 1060 个编译单元 |
| 模型规模 | 56 个包 / 821 个类型 / 3,667 个成员 / 55,671 行代码 |
| 分析耗时 | 290 秒（仅分析，`-Xmx6g`，JDK 25.0.2），约 0.21 秒一个文件 |
| 模型完整度 | 100%（15,962 个引用，0 个未解析） |
| 检出缺陷 | 1,475 条，覆盖 16 种坏味道 |
| QDI | 2898.33，每千行 52.08 条 |

这个库是用一份写着构建的 include 路径的编译数据库读的：C 的库的头文件是靠着构建的标志找到的，
而不是靠着目录的布局。一处缺口也没有了：15,962 次引用全都落到了模型里的实体上。

**Rust 工程的容量**（Rust 注册表里的 18 个 crate，取自 static.crates.io —— libc、syn、serde、regex、clap、
itertools、quote、toml、memchr、log、bitflags、anyhow、smallvec、once_cell、heck、thiserror 与 futures ——
544 个文件、258 488 行源码）：

| 指标 | 值 |
|---|---|
| 语料规模 | 18 个 crate / 544 个文件 / 258 488 行源码 |
| 模型规模 | 715 个包 / 5 635 个类型 / 6 808 个方法 / 1 884 个自由函数 / 69 030 行代码 |
| 分析耗时 | 134 秒（仅分析，`-Xmx6g`，JDK 25.0.2），约 0.25 秒一个文件 |
| 模型完整度 | 99.9%（80 302 个引用，83 个未解析） |
| 检出缺陷 | 5 021 条，覆盖 31 种坏味道 |
| QDI | 9178.95，每千行 132.97 条 |

这些 crate 不用构建就能读：Rust 的前端读每个文件的源码，跟踪 `use` 声明绑定的名字 —— 名字指的是它所代表的东西，绑定的链一直跟到链尾 —— 把类型别名（`type c_int = i32;`）读成它们所代表的类型，读宏调用的体所持有的那些声明 —— 去掉宏写在体里的那些标记之后读的 —— 读函数体里声明的那些声明 —— 它们属于持有那个函数的模块 —— 带着承诺所属的模块读承诺的那个 trait —— `impl fmt::Display` —— 并让模块的绑定决定一个名字的来处 —— 模块绑定到别的 crate 的名字就是那个 crate 的名字。完整度是引用的 99.9%，剩下的缺口是宏用自己的一张表声明的分隔符类型，标准库和别的 crate 的那些名字，以及别的 crate 的那些类型的属性。

**系统的调用索引。** 有五个度量问的是同一个关于整个系统的问题：调用这个类型的成员的成员有多少、
调用这个类型的类型有多少、这个类型里没人调用的成员有多少、这个类型耦合了多少个类型、以及调用这个
成员的调用点有多少（`AFFECTED_CALLERS`、`CLIENT_CLASSES`、`UNUSED_MEMBERS`、`CBO`、`CALLERS`）。它们
每一个都要搜一遍整个系统，而这个搜索要为系统里的每一个类型和每一个成员各做一遍：在 15410 个类型与
78 851 个成员的语料上，那是几千万次搜索。现在整个系统的调用者索引只建一次
（`MetricContext.callersByCallee`），这五个度量读它。数字不动 —— 索引回答的就是搜索回答的那个问题，
同一份语料的两次运行写出的报告逐字段相同 —— 而语料的耗时从 707 秒降到 508 秒。

---
