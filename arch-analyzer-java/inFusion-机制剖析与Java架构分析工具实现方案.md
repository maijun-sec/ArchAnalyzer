# inFusion 机制剖析与自研 Java 架构分析工具实现方案 / inFusion Mechanics Analysis and Implementation Plan for an In-House Java Architecture Analysis Tool

> 中文在前，英文在后。文中所有数字都取自代码与实测报告，不取自记忆。
> Chinese first, English after. Every number in this document comes from the code and from measured reports.

---

# 第一部分 · 中文

> 调研范围：仅限 inFusion 及其直接关联体系（厂商、姊妹产品、FAMIX 底座、学术论文、检测判据）。
> 目标：为"自研一个 Java 架构分析工具"提供可直接落地的机制级依据与实现设计。
> 调研时间：2026-12-11。全部结论按证据强度标注（见第 11 章）。

---

## 1. 结论摘要

inFusion 的本质不是"度量工具"，而是**一套把度量值翻译成设计缺陷、再把设计缺陷翻译成质量结论的三段式推理引擎**。它的技术核心由三根柱子构成：

1. **FAMIX 中间模型**：先把 C/C++/Java 源码解析成一个与语言无关的面向对象模型（FAMIX），所有度量都在这个模型上计算，而不是在语法树上计算。这是它能同时支持三种语言、并能导出 MSE 供 CodeCity 等外部工具消费的根本原因。
2. **Detection Strategy（检测策略）**：把"好的设计原则"（如 DRY、LoD、SAP）形式化为**基于度量的布尔判定规则**，使"违反原则"这件事可以被自动、量化地判定。这是 Marinescu 学术工作的核心贡献，也是 inFusion 与 PMD/SonarQube 这类"规则清单式"工具的根本分野。
3. **Factor-Strategy 质量模型 + QDI**：缺陷按"设计属性"（Size&Complexity、Encapsulation、Coupling、Cohesion、Hierarchies）归类，再映射到"质量属性"（可理解性、可变更性、可重用性、可测试性），最终汇总为单一标量 **QDI（Quality Deficit Index）** 及按 KLOC 归一化的版本。

对自研工具而言，最值得直接继承的是前两者的**架构分层**：解析与度量解耦、度量与判定解耦、判定与聚合解耦。最需要**避免**的是它公开被诟病的部分——阈值来自经验基线而非项目自适应，导致误报率在不同项目间剧烈波动（见第 10.3 节的第三方评测数据）。

---

## 2. 厂商、产品谱系与产品定位

### 2.1 厂商与团队

inFusion 由 **Intooitus Software**（<https://intooitus.com>）商业化，核心作者为 **Radu Marinescu** 与 **Adrian Trifu**——两人均为软件度量与设计质量研究领域的核心学者（Trifu 的 KIT 博士论文即以 inFusion 类工具为实验载体）。Radu Marinescu 后续关联 **Archiware**（<https://www.archiware.com/blog/>），其技术博客覆盖 inFusion 及其后继产品线（P5 / Pure）。

同一公司另有一条**与代码分析完全无关**的产品线：**ImFusion Suite**（医学影像 SDK，文档在 <https://docs.imfusion.com>）。中文技术博客在介绍 inFusion 时常把这套医学影像 SDK 的 public-demos 仓库与 "ImFusion SDK" 字样一并贴出，属于**资料串扰**，不是 inFusion 的 SDK。自研工具若需要嵌入能力，不要指望存在一个公开的 "inFusion SDK"。

### 2.2 产品矩阵

| 产品 | 定位 | 关键能力 |
|---|---|---|
| **inFusion** | 全量架构与设计质量评估 | 60+ 度量、24 类设计缺陷检测、度量金字塔、多态视图（polymetric views）、子系统级架构分析、CodeCity MSE 导出、缺陷→重构建议 |
| **inCode (Helium)** | 轻量、面向开发者 | 50+ 度量、10+ 反模式检测、三种度量驱动可视化（Package Map / Inheritance Map / Class Map）、Java 侧与 Eclipse IDE 深度集成 |
| **inFamix** | 无头（headless）命令行前置 | <code>inFamix -lang (cpp|java|c) -path &lt;project&gt; -mse &lt;out.mse&gt;</code>，只负责"源码 → FAMIX 模型（MSE 序列化）" |

### 2.3 官方定位语（逐字引用）

> "inFusion puts you in full control of **architecture and design quality**."
>
> "Instead of swamping the user with endless and unscalable lists of metrics, inFusion aggregates metrics, visualizations and other static analysis techniques, to produce **intuitive insights, semantics-rich interpretations and matching refactoring recommendations**, which identify and address **inadequate underlying design decisions**."

两个关键词值得单独拆解：

- **metrics-based, not metrics-centered**（官方标题原文）：工具以度量为**判定依据**，但以**设计结论**为交付物。这决定了产品的主界面不是指标表格，而是缺陷视图 + 质量视图。
- 覆盖 **C / C++ / Java**，同时支持面向对象与面向过程风格，宣称可处理**百万行级**系统。

---

## 3. 核心概念模型：五层递进

inFusion 的全部价值主张建立在一个严格的分层语义链上。这条链是自研工具**必须原样复刻**的部分。

~~~text
┌─ 质量属性 Quality Attributes ────────────────────────────────┐
│  可理解性 · 可变更性 · 可重用性 · 可测试性                      │
└───────────────┬──────────────────────────────────────────────┘
                │  映射（带权重）
┌───────────────▼──────────────────────────────────────────────┐
│  质量模型 Quality Model (Factor-Strategy)                     │
│  原则 Principles → 规则 Rules → 启发式 Heuristics              │
└───────────────┬──────────────────────────────────────────────┘
                │  检测策略 Detection Strategy
┌───────────────▼──────────────────────────────────────────────┐
│  设计缺陷 Design Flaw (24 类)                                  │
│  例：God Class / Feature Envy / SAP Breaker / Cyclic Deps      │
└───────────────┬──────────────────────────────────────────────┘
                │  度量阈值
┌───────────────▼──────────────────────────────────────────────┐
│  代码度量 Metrics (60+)                                        │
│  WMC · TCC · ATFD · FDP · LAA · NDD · HIT · IF · …              │
└───────────────┬──────────────────────────────────────────────┘
                │  建模
┌───────────────▼──────────────────────────────────────────────┐
│  FAMIX 中间模型（语言无关的 OO 模型）                            │
└───────────────────────────────────────────────────────────────┘
~~~

### 3.1 各层语义

**Metrics（度量）**——从源码直接导出的客观参数，例如 LOC、方法的扇入扇出、不稳定因子 IF、抽象类个数 NOAC、类个数 NOC、函数调用深度层次。**度量本身不含判断**，只含事实。

**Design Flaw（设计缺陷）**——对应 Fowler《Refactoring》与 Riel《Object-Oriented Design Heuristics》中的"坏味道"。每个缺陷是**一组度量的联合判定条件**，例如 God Class 同时要求"从多个不相关类取数"+"方法圈复杂度总和超阈值"+"内聚度低于 1/3"。

**Design Property（设计属性）**——缺陷的上位归类，是介于"缺陷"与"质量属性"之间的中间层。中文资料给出 6 项：**规模与复杂度、封装性、耦合、内聚性、继承性、测试性**；另有资料给出 5 项（不含 Testing）。两种说法并存，说明该分类在产品演进中调整过——自研实现应把它做成**可配置的数据驱动映射，而非硬编码枚举**。

**Quality Model（质量模型）**——聚焦"可维护性"，把质量分解为 4 个质量属性：**可理解性 (Understandability)、可变更性/可扩展性 (Changeability)、可重用性 (Reusability)、可测试性 (Testability)**。注意 inFusion 明确只谈**内部质量**（internal quality），即架构与设计质量，不涉及外部质量与过程质量。

**QDI（Quality Deficit Index）**——见第 8 章。

---

## 4. Factor-Strategy 质量模型与检测策略

### 4.1 检测策略（Detection Strategy）的定义

Marinescu 在 ICSM 2004《Detection strategies: metrics-based rules for detecting design flaws》中提出的机制，摘要原文：

> "This work proposes a novel mechanism — called detection strategy — for formulating metrics-based rules that capture deviations from good design principles and heuristics, and defined such detection strategies for capturing around ten important flaws of object-oriented design found in the literature."

一次"检测策略"的完整结构包含四要素：

| 要素 | 含义 | 例（God Class） |
|---|---|---|
| **被检实体类型** | 类 / 方法 / 包 / 模块 / 子系统 | Class |
| **度量前置条件** | 参与判定的度量及其计算口径 | WMC、TCC、ATFD、FDP |
| **阈值与组合逻辑** | 各度量的阈值 + 布尔组合（AND / OR / NOT） | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 |
| **严重度（Severity）** | 违反程度 → 影响度 | 见第 8.3 节 |

### 4.2 为什么是"策略"而不是"规则"

传统工具（PMD、Checkstyle）写的是**单指标阈值规则**：LOC > 1000 报警。这种写法的问题是多指标语义被丢弃，且阈值缺乏依据。检测策略的三个改进：

1. **多指标联合**才表达一个设计语义（内聚低 ≠ 上帝类，必须同时"访问外部数据多"+"复杂度高"）。
2. **阈值有出处**：Lanza & Marinescu 在《Object-Oriented Metrics in Practice》（Springer, 2006）中给出的 FEW = 5、VERY_HIGH = 47 来自对大量开源项目的统计分布，而非拍脑袋。
3. **严重度连续化**：区分"刚刚越线"与"严重超标"，这是 QDI 能够成为标量的前提。

### 4.3 与 Factor-Strategy 模型的关系

Marinescu & Ratiu 在 WCRE 2004《Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model》中提出：

> "the novel Factor-Strategy model ... relates explicitly the quality of a design to its conformance with a set of essential principles, rules and heuristics. This model is based on a novel mechanism, called detection strategy, that raises the abstraction level in dealing with metrics."

命名含义：**Factor** = 质量因子（原则/规则/启发式，如 DRY、LoD、SAP、单一职责）；**Strategy** = 检测策略（把 Factor 翻译成可判定条件）。二者的桥就是检测策略。

### 4.4 Factor 清单（可判定的设计原则）

自研工具的规则库应当以"Factor → Detection Strategy"组织，而非"Flaw → 阈值"组织。inFusion 体系中可识别的 Factor 及其对应缺陷：

| Factor（原则） | 语义 | 对应缺陷 |
|---|---|---|
| DRY（不要重复自己） | 唯一性 | Significant Internal / External / Sibling Duplication |
| LoD（迪米特法则） | 最小耦合、封装边界 | Feature Envy、Message Chains、Intensive Coupling |
| SRP（单一职责） | 一个抽象一个职责 | God Class、God Module、Schizophrenic Class / Module、Blob Class / Module |
| Encapsulation | 数据与操作同封装 | Data Class、Data Module、Refused Parent Bequest、Underutilized Interface |
| SAP（稳定抽象原则） | 抽象度与稳定度匹配 | SAP Breaker |
| SDP（稳定依赖原则） | 依赖流向稳定的一侧 | Unstable Dependencies |
| Acyclic（无环） | 依赖图无环 | Cyclic Dependencies |
| High Cohesion / Low Coupling | 内聚高、耦合低 | Feature Envy、Intensive Coupling、God Class |
| Proper Inheritance | 继承关系合理 | Distorted Hierarchy、Tradition Breaker、Refused Parent Bequest |

---

## 5. 24 类设计缺陷全清单

以下清单及编号来自对 inFusion 产品帮助文档（inFusion Hydrogen, Version 1.8.0）的第三方完整转录，24 条一一对应，是本调研中**最有直接实现价值**的资产。

| # | 缺陷名称 | 层级 | 中文 | 核心判据（可实现形式） |
|---|---|---|---|---|
| 1 | Blob Class | 类 | 臃肿类 | 体量大 + 圈复杂度高 + 嵌套深；通常 LOC 数百以上 |
| 2 | Blob Module | 模块 | 臃肿模块 | 同 Blob Class，但长参数列表在过程式语言中属正常，故判定略有差异 |
| 3 | Cyclic Dependencies | 子系统/包 | 循环依赖 | 在依赖图上找环（Tarjan SCC / Johnson 环枚举） |
| 4 | Data Class | 类 | 数据类 | 轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 被高频引用 |
| 5 | Data Clumps | 方法 | 数据泥团 | 相同参数组（3~4 个）在多个方法签名中反复出现 |
| 6 | Data Module | 模块 | 数据模块 | 对外暴露数据过多 + 自身实现功能过少 + 复杂度过低 |
| 7 | Distorted Hierarchy | 类 | 扭曲层次 | 继承过窄/过深（研究指出人脑难记 >6 层）+ 分层过细 |
| 8 | Feature Envy | 方法 | 特性依恋 | ATFD 高 ∧ LAA/LDA < 1/3 ∧ FDP 少 |
| 9 | God Class | 类 | 上帝类 | CPFD 多 ∧ WOC > 65 ∧ TCC < 1/3 |
| 10 | God Module | 模块 | 上帝模块 | 同 God Class（模块粒度） |
| 11 | Intensive Coupling | 方法 | 过度耦合 | 方法调用大量外部方法，且这些外部方法集中于少数几个类 |
| 12 | Message Chains | 方法 | 消息链 | 方法连续访问多个类的数据访问接口（getter 链） |
| 13 | Refused Parent Bequest | 类 | 被拒绝的遗赠 | 子类不使用父类提供的成员/方法 |
| 14 | SAP Breaker | 包/类 | 破坏稳定抽象原则 | 抽象度 A 与稳定度 I 的关系违反主序列 |
| 15 | Schizophrenic Class | 类 | 精神分裂的类 | 低内聚 ∧ 定义大量接口 ∧ 被不同 client 使用 |
| 16 | Schizophrenic Module | 模块 | 精神分裂的模块 | 同上（模块粒度） |
| 17 | Shotgun Surgery | 方法 | 霰弹式修改 | "瓶颈方法"：高复杂度 + 引用大量外部方法 + 被众多方法调用 |
| 18 | Significant External Duplication | 包/系统 | 显著外部重复 | 跨包/模块的重复片段 |
| 19 | Significant Internal Duplication | 类/模块 | 显著内部重复 | 类/模块内部方法的重复度高 |
| 20 | Significant Sibling Duplication | 继承层次 | 显著家族重复 | 同一继承层次的兄弟类之间重复度高 |
| 21 | Tradition Breaker | 类 | 传统破坏者 | 子类重写父类方法，或使用非公用继承 |
| 22 | Underutilized Interface | 模块 | 未充分利用的接口 | 接口/全局函数对外暴露但大量未被其他模块使用 |
| 23 | Unnecessary Coupling | 文件 | 不必要的耦合 | 引入依赖但未实际使用（C++ 场景：不必要的头文件） |
| 24 | Unstable Dependencies | 子系统 | 不稳定依赖 | IF_A < IF_B，但 A 依赖 B（依赖流向更不稳定的一侧） |

### 5.1 按层级的组织（实现上的关键）

inFusion 的缺陷视图是**按实体层级分组**呈现的，这对自研工具的报告结构有直接借鉴意义：

~~~text
子系统级 (Subsystem)   → Cyclic Dependencies, Unstable Dependencies, SAP Breakers
文件级   (File)        → Unnecessary Coupling
类级     (Class)       → God Class, Data Class, Blob Class, Schizophrenic Class,
                         Refused Parent Bequest, Tradition Breaker, Distorted Hierarchy
模块级   (Module)      → God Module, Data Module, Blob Module, Schizophrenic Module,
                         Underutilized Interface, Significant Sibling Duplication
方法级   (Function)    → Feature Envy, Data Clumps, Message Chains, Intensive Coupling,
                         Shotgun Surgery, Blob Operation,
                         Significant Internal / External Duplication
~~~

> 注：Underutilized Interface 与 Unnecessary Coupling 在原始文档中主要针对 C/C++（全局函数默认外露、头文件包含），在 Java 语境下的等价物是"接口暴露但无实现方使用"与"import 未使用"。这是自研 Java 工具必须**重新定义语义**的地方——照搬 C 规则会大量误报。

---

## 6. 关键检测判据的精确形式

以下公式来自 Lanza & Marinescu《Object-Oriented Metrics in Practice》与 inFusion 帮助文档转录，是可直接编码的。

### 6.1 God Class

inFusion 帮助文档（v1.8.0）版本：

| 指标 | 含义 | 阈值 |
|---|---|---|
| **CPFD** (Capsules Providing Foreign Data) | 从多个**不相关**的类（模块）中获取数据 | 多个 |
| **WOC** (Weighted Operation Count) | 类中所有方法圈复杂度之和 | **> 65** |
| **TCC** (Tight Capsule Cohesion) | 直接相关方法对数 / 可能方法对总数 | **< 1/3** |

三者**同时满足**才判定为上帝类。

Lanza & Marinescu 的经典等价形式（iPlasma 与 inFusion 均采用）：

~~~text
GodClass(C) ⟺ WMC ≥ VERY_HIGH (47)
             ∧ ATFD > FEW (5)
             ∧ TCC < 1/3
~~~

> 两套阈值并存（WOC>65 vs WMC≥47）说明厂商做了自校准。**自研实现应把阈值全部外置为配置项**，并提供"学术基线"与"项目自适应"两套默认。

### 6.2 Feature Envy

~~~text
FeatureEnvy(m) ⟺ FDP ≤ FEW (5)
               ∧ ATFD > FEW (5)
               ∧ LAA < 1/3
~~~

- **ATFD**（Access To Foreign Data）：方法访问的**外部属性**个数（不含自身属性；不同变体对"同一属性被多次访问"是否去重有差异）
- **LAA / LDA**（Locality of Attribute Accesses / Locality of Data Accesses）：自身属性访问数 / 全部属性访问数
- **FDP**（Foreign Data Providers）：提供外部数据的**不同类**个数

Lanza & Marinescu 原文强调：**同一份度量组合，在 inFusion 与 iPlasma 中采用完全相同的规则**（阈值 FEW=5）。

### 6.3 内聚度 TCC / LCC

~~~text
TCC(C) = |{ (m1,m2) : m1 ≠ m2, m1 与 m2 直接相关 }| / |{ (m1,m2) : m1 ≠ m2 }|

直接相关 = 两个方法访问了共同的实例变量
LCC    = 直接相关 = 共享实例变量 或 相互调用方法
分母   = 可能的方法对总数 n(n-1)/2
~~~

> 公式来源说明：Hitz & Montazeri 的 LCOM 系列给出该"图论式"内聚定义；现代实现（如 Qualimetrix 的 LCOM4）采用**图连通分量**计数（LCOM4 = 连通分量数，值 = 1 表示高内聚）。两种口径都存在，自研工具应**同时支持并标注口径**，否则跨工具对比无效。

### 6.4 复杂性与耦合

| 指标 | 定义 |
|---|---|
| **CYCLO** | 1 + 判定点数量（if / case / && / || / catch / 循环 / 三元） |
| **WMC** | 类中所有方法 CYCLO 之和 |
| **CBO** | 与之耦合的其他类型/类个数 |
| **NOM / NOA / NOPUBM** | 方法数 / 属性数 / public 方法数 |
| **LOC** | 类内所有方法代码行之和 |

### 6.5 继承相关

| 指标 | 定义 | inFusion 行业标准区间 |
|---|---|---|
| **DIT** | 继承树深度 | — |
| **NDD** | 直接子类数（Number of Direct Descendants） | **0.2 ~ 0.6**（平均继承宽度） |
| **HIT** | 继承树高度（多棵树取平均） | **0.1 ~ 0.3**（平均继承深度） |

NDD/HIT 的导向被明确表述为：**少用继承；用继承时控制深度与宽度**。

### 6.6 架构层三件套（SAP / SDP / 无环）

~~~text
Ce(P) = 包 P 的出向依赖数（依赖别人）
Ca(P) = 包 P 的入向依赖数（被别人依赖）
IF(P) = Ce / (Ce + Ca)          // Instability Factor，不稳定因子
A(P)  = 抽象类型数 / 全部类型数   // Abstractness
D(P)  = |A(P) + IF(P) - 1|       // 距主序列的距离
~~~

- **SAP Breaker**：稳定（IF 低）的包应该是抽象的（A 高），不稳定的包应该是具体的（A 低）。违反主序列即报。
- **Unstable Dependencies**：若包 P 依赖包 Q，且 IF(P) < IF(Q)（P 更稳定却依赖了更不稳定的 Q），违反 SDP。
- **Cyclic Dependencies**：在**包/子系统粒度**的依赖图上找环。

> inFusion 文档对 Unstable Dependencies 的原话是"值子系统需要依赖比其更为稳定的子系统，**至少是同样稳定**，违反该原则则为不稳定的依赖"——注意"至少同样稳定"，即 IF(P) ≤ IF(Q) 即为违反，IF(P) < IF(Q) 为**严格违反**。实现时必须区分这两档。

---

## 7. 度量体系：Overview Pyramid

### 7.1 结构

Overview Pyramid（Lanza & Marinescu 提出，inFusion 内置）从三个角度刻画系统：**规模与复杂度、耦合、继承**。

~~~text
                        NDD  (平均继承宽度)
                        HIT  (平均继承深度)
        ┌───────────────────────────────────┐
        │            NOP (包数)             │
        │  ┌─────────────────────────────┐  │
        │  │        NOC (类数)            │  │──→ NOM ──→ CALL (调用次数/扇入)
        │  │  ┌───────────────────────┐  │  │                 FOUT (被调类数/扇出)
        │  │  │    NOM (方法数)       │  │  │
        │  │  │  ┌─────────────────┐  │  │  │
        │  │  │  │   LOC (代码行)  │  │  │
        │  │  │  │   CYCLO (复杂度)│  │  │
        │  │  │  └─────────────────┘  │  │  │
        │  │  └───────────────────────┘  │  │
        │  └─────────────────────────────┘  │
        └───────────────────────────────────┘
~~~

### 7.2 阶梯上的比值（斜坡值）

| 位置 | 比值 | 含义 |
|---|---|---|
| NOP 左 | NOC / NOP | 平均每包类数（**包粒度**） |
| NOC 左 | NOM / NOC | 平均每类方法数（**类粒度**） |
| NOM 左 | LOC / NOM | 平均每方法行数（**方法粒度**） |
| LOC 左 | CYCLO / LOC | 平均每行圈复杂度 |
| NOM 右 | CALL / NOM | **耦合密度**（coupling intensity） |
| NOM 右 | FOUT / NOM | **耦合散度**（coupling dispersion） |

### 7.3 计数口径的重要细节

- **CALL**（Number of Operation Calls）= 方法调用次数，**同一方法内对同一被调方法多次调用只计一次**。
- **FOUT**（Number of Called Classes）= 被调用类次数，**同一方法内调用同一个类的多个方法只计一次**。

这两个"去重"口径直接决定耦合密度/散度的数值，**必须严格复刻**，否则与 inFusion 的数值无法对比。

### 7.4 颜色语义

- **红**：偏高（超出行业标准区间上界）
- **蓝**：偏低（低于下界）
- **绿**：正常（落在区间内）

行业标准区间来自"对大量开源项目的统计"。已确认的两个：**NDD 0.2–0.6、HIT 0.1–0.3**。

### 7.5 读法

> "The numbers indicate the ratios; the colors indicate where the ratios fit into the industry-standard ranges (derived from numerous open source projects). Each ratio is either green (close to average range), blue (close to low range), or red (close to high range)."

关键在**红蓝两端都有含义**：NDD 偏低不是好事（抽象层次不足），NDD 偏高也不是好事（继承树过宽）。这是自研工具在呈现指标时必须避免的常见错误——**不能只标"越高越差"**。

## 8. QDI 计算模型

### 8.1 定义与公式

~~~text
总 QDI     = Σ_over_flawTypes ( 缺陷数量 × 该类缺陷的影响度 )
归一化 QDI = 1000 × ( 总 QDI / 总代码行数 )
~~~

- 总 QDI **与系统规模成正比**，绝对值本身不代表好坏。
- 归一化 QDI 是**每千行的加权平均值**，是**可跨项目比较**的指标，**越小越好**。

### 8.2 实例（来自真实报告截图）

| 项 | 值 |
|---|---|
| 总代码行数（含注释与空白） | 116,895 |
| 总 QDI | 24,634 |
| 归一化 QDI | 210.7 |
| God Class 出现次数 | 11 |
| God Class 单个影响度 | 340 |
| God Class 总体影响度 | 11 × 340 = 3,740 |

校验：1000 × 24634 / 116895 = 210.72 ✓

### 8.3 影响度（impact）的性质

界面上三列分别是：**缺陷分类 | 出现次数 | 单个缺陷影响度 | 总体影响度**。

因此 QDI 的聚合单元是"某类缺陷的总影响"，影响度同时编码了两件事：

1. 该缺陷实例的**严重程度**（超阈值多少）
2. 该缺陷类型在质量模型中的**权重**

inFusion 的映射表被描述为"可以在 inFusion 内部查看到，也可以在相关出版物中查到"——即**权重表是产品内可导出的**。自研工具必须把权重表**显式建模为配置文件**（见 12.8 节）。

### 8.4 两个必须注意的陷阱

1. **LOC 口径**：inFusion 的 LOC **包含注释与空白行**（原文档明确指出"按道理说不该如此，但不知为何 inFusion 不这么算"）。这是已知的口径偏差，会使归一化 QDI 偏小。自研工具应**同时输出 LOC（含注释空白）与 NLOC（有效代码行）两套分母**，并给出各自的 QDI。
2. **QDI 是标量**：它把 24 种不同语义、不同严重度的缺陷压成一个数，**只适合做趋势跟踪，不适合做定位**。产品界面因此把 QDI 与缺陷视图并列呈现，而不是让 QDI 单独承担交互。

---

## 9. 可视化体系

inFusion 的可视化分两类，对自研工具的交付物设计有直接参考价值。

### 9.1 多态视图（Polymetric Views）

源自 CodeCrawler / CodeCity 学派的**多维映射 + 布局**方法：在平面上排布实体节点，用节点尺寸、颜色、位置等**多个视觉通道**分别编码不同的度量。

可用度量（inFamix/FAMIX 层级，已确认清单）：

- 类级：LOC、NOA（属性数）、NOM（方法数）、NOPUBM（public 方法数）、WMC、CBO
- 类级比值：LOC/NOM（平均方法长度）、WMC/LOC（平均每行复杂度）
- 包级：NOC（含子包中的类）

参考实现：<https://github.com/softvis/class-polymetrics>（D3.js 实现，含 MSE 解析器语法 mse/mse.pegjs，PEG.js 生成）。

### 9.2 CodeCity 互操作

inFusion 内置导出 MSE（Model Serialization Format）的功能，把 FAMIX 模型导出为 CodeCity 可消费的形式。这是 **FAMIX 作为中间模型的直接收益**：任何基于 FAMIX 的下游工具（CodeCity、多态视图、外部度量脚本）都能复用同一份分析结果。

> 对自研工具的启示：**分析结果应有一份与工具内部模型解耦的标准序列化格式**，让可视化、报告、CI 集成、第三方扩展都消费同一份产物，而不是各自重算。

### 9.3 inCode 的三种度量视图（轻量产品形态参考）

- **Package Map**：包内类分布
- **Inheritance Map**：类继承层次
- **Class Map**：类内部结构及其与其他类的交互

---

## 10. inFusion 自身实现机制的逆向推断

> 本章为基于公开资料的**推断**，逐条标注依据强度。

### 10.1 分析流水线（推断，高置信）

~~~text
源码树
  │  ① 语言前端：Java→JDT AST；C/C++→各自解析器
  ▼
AST / 语法树
  │  ② 语义消解：类型绑定、继承解析、调用点绑定
  ▼
FAMIX 模型（Type/Class/Method/Field/Attribute/Package
  │         + Access/Call/Refer/Inheritance 关联）
  │  ③ 度量引擎：60+ 度量，基于模型计算（不基于语法树）
  ▼
度量库（每实体每度量的数值）
  │  ④ 检测策略引擎：多度量布尔判定 + 阈值
  ▼
设计缺陷实例（含严重度）
  │  ⑤ 质量模型映射：缺陷 → 设计属性 → 质量属性（带权重）
  ▼
QDI（总量 + 归一化） + 缺陷视图 + 度量金字塔 + 多态视图
~~~

**依据**：

- FAMIX 步骤由 inFamix 的 CLI（-lang / -path / -mse）与 FAMIX/MSE 生态直接证实。
- "度量在模型上计算而非语法树上"由 FAMIX 作为语言无关模型这一设计目的直接推得。
- 检测策略与质量模型步骤由 ICSM 2004 / WCRE 2004 论文与产品宣传语直接证实。

### 10.2 FAMIX 元模型（已证实结构）

FAMIX 出自伯尔尼大学 SCG 实验室的 MOOSE 逆向工程环境，是一个**语言无关的面向对象元模型**。

核心实体：

- FAMIXType / FAMIXClass
- FAMIXBehaviouralEntity（基类）、FAMIXMethod、FAMIXAttribute（字段）
- FAMIXStructuralEntity（基类）
- 命名空间 / 包

核心关联（来自 MOOSE 查询文档中的显式定义）：

- FAMIXAttribute.parentType ← 声明该属性的类型（**containment** 关系）
- FAMIXAccess.accessor（**source**：发起访问的行为实体）→ FAMIXAccess.variable（**target**：被访问变量）
- FAMIXAccess 在 FAMIXBehaviouralEntity.accesses 与 FAMIXStructuralEntity.incomingAccesses 两侧双向可达

> 这套 source / target / container 三元组语义是 FAMIX 查询语言的基础。自研工具若采用类似的轻量中间模型，**必须显式区分"访问"(Access) 与"调用"(Call) 与"引用"(Refer) 三种边**——因为 ATFD / FDP / LAA / TCC / FANIN / FANOUT 全部依赖这些边的区分。这是整个实现中最容易做错、也最难事后补救的地方。

### 10.3 已被第三方评测暴露的问题（已证实）

论文《On the evaluation of code smells and detection tools》（JSERD）对比了 **inFusion、JDeodorant、PMD、JSpIRIT** 在 God Class、God Method、Feature Envy 上的表现：

> "On MobileMedia, for instance, the average recall varies from **0 to 58%** and the average precision from **0 to 100%**, while for Health Watcher the variations are 0 to 100% and 0 to 85%, respectively. The overall agreement between tools varies from 83 to 98%."

**这是本调研中最重要的负面证据**：即使是有学术背书的商业工具，基于固定阈值的度量规则在不同项目上的查准/查全率也会出现从 0 到 100% 的巨大波动。

根因分析（推断，高置信）：

1. 阈值来自**跨项目的统计基线**，与被测项目的领域、规模、风格无关。
2. "上帝类"这类概念**没有唯一真值**，不同工具的判定规则本就不同——工具间一致率 83~98% 是在"差得不多"的意义上高。
3. QDI 的**绝对数值因此不可跨项目比较**（只有同项目的纵向趋势可靠）。

**自研工具的对策必须在架构层面落实**（详见 12.10 节"阈值基线工程"）。

---

## 11. 证据强度与已知盲区

| 结论 | 证据强度 | 说明 |
|---|---|---|
| 24 类设计缺陷的名称、编号、层级归属 | **高** | 三处独立中文转录互相印证，且注明来源为 inFusion 帮助文档 v1.8.0 |
| God Class 判据（WOC>65 ∧ TCC<1/3 ∧ CPFD） | **高** | 帮助文档转录 + Lanza&Marinescu 经典式双向印证 |
| Feature Envy 判据（FDP≤5 ∧ ATFD>5 ∧ LAA<1/3） | **高** | 帮助文档转录 + 独立技术博客明确说明"iPlasma 和 inFusion 采用上述规则" |
| Unstable Dependencies 的 IF 公式 | **高** | 帮助文档原文明写 IF = Ce / (Ce + Ca) |
| QDI 公式与 210.7 算例 | **高** | 两个独立来源给出同一算例且数值自洽 |
| 度量金字塔结构与 CALL/FOUT 去重口径 | **高** | 两个独立来源一致 |
| NDD 0.2–0.6、HIT 0.1–0.3 | **高** | 两个独立来源一致 |
| 质量属性 4 项、设计属性 5 或 6 项 | **中** | 来源之间存在 5/6 项分歧 |
| 各缺陷的**具体数值阈值**（Blob、Data Class、Refused Parent Bequest、Shotgun Surgery、Duplication 系列等） | **低** | 原始帮助文档中这些阈值以**截图图片**形式给出，镜像站无法提取文本 |
| 缺陷 → 设计属性 → 质量属性的**权重表**与 impact 内部公式 | **低** | 明确存放于商业产品内部，未公开 |
| inFusion 内部实现（模块划分、语言前端选型、是否用 JDT） | **推断** | 基于 FAMIX 生态与行业惯例推断 |

**给自研团队的行动建议**：上述"低"与"推断"项，正是自研工具相对商业工具的**差异化机会点**——把这张表做公开、透明、可配置，本身就是产品价值。

## 12. 自研 Java 架构分析工具：详细实现方案

### 12.1 定位与差异化

不要做"另一个 PMD"，也不要试图 1:1 复刻 inFusion 的 UI。建议定位：

> **面向 Java 的、以架构为主线的设计质量分析引擎**：
>
> 1. 继承 inFusion 的**三段式推理架构**（度量 → 检测策略 → 质量结论），但
> 2. 阈值**自适应**（项目基线 + 分位数 + 可学习），而非固定经验值；
> 3. 检测规则**可外置、可审计、可由团队自定义**（YAML/DSL）；
> 4. 架构层（模块/包图、分层规则、架构符合性）为一等公民，而非附属视图；
> 5. 结论**必须可下钻**：每个缺陷给出触发它的具体度量值与阈值判定过程。

### 12.2 总体架构（分层 + 单向数据流）

~~~text
┌──────────────────────────────────────────────────────────────────┐
│ L7  交付层   CLI · Maven/Gradle 插件 · CI 门禁 · HTML/JSON 报告   │
├──────────────────────────────────────────────────────────────────┤
│ L6  呈现层   度量金字塔 · 架构依赖图 · 多态视图 · 缺陷下钻面板    │
├──────────────────────────────────────────────────────────────────┤
│ L5  聚合层   质量模型映射 · 权重表 · QDI(总量/归一化) · 趋势基线  │
├──────────────────────────────────────────────────────────────────┤
│ L4  判定层   检测策略引擎（阈值求值 · 布尔组合 · 严重度分级）    │
│               规则库（外置 YAML · 版本化 · 可审查）               │
├──────────────────────────────────────────────────────────────────┤
│ L3  度量层   度量计算器（60+）· 缓存 · 增量重算                 │
├──────────────────────────────────────────────────────────────────┤
│ L2  模型层   FAMIX 风格中间模型（语言无关）· 索引 · 图结构       │
├──────────────────────────────────────────────────────────────────┤
│ L1  解析层   源码解析（JavaParser/JDT）· 符号消解 · 字节码补充   │
└──────────────────────────────────────────────────────────────────┘
~~~

**关键设计约束（每条都直接来自 inFusion 的经验）：**

| 约束 | 理由 |
|---|---|
| L1 只负责"建模型"，**不做任何判定** | 换前端（JavaParser→JDT）不影响上层；多语言可复用 L2–L6 |
| L2 模型必须**语言无关**（不出现 JavaClass 等具体类型） | 这是 inFusion 支持 C/C++/Java 的基础；也是未来支持 Kotlin/Scala 的前提 |
| L2 必须区分 **ACCESS / CALL / REFER / INHERIT** 四类边 | ATFD/FDP/LAA/TCC/FANIN/FANOUT 全部依赖此区分（第 10.2 节） |
| L3 只依赖 L2 的**接口**，不依赖具体实现 | 可用测试替身；度量可单测 |
| L4 规则**不写死在代码里**，必须外置 | 阈值要能按项目调整、要能被 code review、要能演进 |
| L5 权重表**显式配置**，不硬编码 | inFusion 把权重藏在产品内，是其不可审计之处 |
| L2–L6 全部**只读**地消费同一份模型快照 | 允许多次分析复用，避免重复解析 |

### 12.3 核心数据模型（L2）

~~~java
package io.archanalyzer.model;

/** 语言无关的模型根。 */
public final class SystemModel {
    private final String name;
    private final List<TypeNode> types;
    private final List<PackageNode> packages;
    private final List<Relation> relations;   // 统一存放四类边
    private final Index index;                // 按 FQN / 简单名 / 关系类型的索引

    public Optional<TypeNode> typeByFqn(String fqn);
    public List<TypeNode> types();
    public List<Relation> relationsFrom(ModelEntity e, RelationKind kind);
    public List<PackageNode> packages();
}

/** 语言无关的模型实体。 */
public sealed interface ModelEntity
        permits TypeNode, PackageNode, BehaviouralNode, StructuralNode {
    String fqn();
    String simpleName();
    PackageNode owningPackage();
    String sourceFile();
    int startLine();
    int endLine();
}

/** 类型：类、接口、枚举、注解、记录。 */
public final class TypeNode implements ModelEntity {
    private final String fqn;
    private final TypeKind kind;        // CLASS, INTERFACE, ENUM, ANNOTATION, RECORD
    private final boolean isAbstract;
    private final List<BehaviouralNode> members = new ArrayList<>();
    private final List<StructuralNode> fields = new ArrayList<>();
    private final List<TypeNode> superTypes = new ArrayList<>();
    private final List<TypeNode> subTypes   = new ArrayList<>();
    private final PackageNode owner;
}

/** 行为实体：方法、构造器。 */
public final class BehaviouralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final int cyclomaticComplexity;
    private final int loc, nloc;
    private final Set<String> accessesOwnFields     = new HashSet<>();
    private final Set<String> accessesForeignFields = new HashSet<>();
    private final Set<String> calledMethods = new HashSet<>();
    private final Set<String> calledTypes   = new HashSet<>();
    private final List<String> parameterTypes;
}

/** 结构实体：字段、属性。 */
public final class StructuralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final boolean isStatic;
    private final Set<String> accessors = new HashSet<>();   // 哪些方法访问了它
}

/** 包节点（架构层的载体）。 */
public final class PackageNode implements ModelEntity {
    private final String fqn;
    private final PackageNode parent;
    private final List<PackageNode> children = new ArrayList<>();
    private final List<TypeNode> directTypes = new ArrayList<>();
    private final Map<PackageNode, Set<PackageNode>> outgoing = new HashMap<>();
    private final Map<PackageNode, Set<PackageNode>> incoming = new HashMap<>();
}

/** 关系边：四类必须严格分开。 */
public enum RelationKind { ACCESS, CALL, REFER, INHERIT }

public record Relation(RelationKind kind, ModelEntity source, ModelEntity target) { }
~~~

> **架构分析的粒度选择**是本工具最关键的产品决策。建议支持**两级视图**：
>
> - **包视图**：Java package（源自源码目录）
> - **模块视图**：Maven/Gradle module（源自构建文件），作为**一等概念**建模
>
> 跨模块依赖才是架构的主战场，仅按 package 分析会漏掉真正的边界侵蚀。

### 12.4 L1 解析层实现

**技术选型对比：**

| 方案 | 优点 | 缺点 | 建议 |
|---|---|---|---|
| **JavaParser**（javaparser-core + symbol-solver） | 纯 Java、零 OSGi、API 现代、Maven 坐标简单 | 泛型/复杂类型绑定的边缘案例偶有偏差 | ✅ **默认推荐** |
| **Eclipse JDT**（org.eclipse.jdt.core） | Java 语义最权威、与 IDE 一致 | OSGi 依赖重，命令行下配置繁琐 | 作为**可选后端**（--backend=jdt），用于校验 JavaParser 的偏差 |
| **ClassGraph**（字节码） | 极快、无需源码、依赖关系极准 | 拿不到方法体，做不了 TCC/ATFD/LAA | 作为**依赖图的补充/校验源** |
| **ASM** | 最快、零依赖 | 只到字节码 | 仅在极端性能场景需要 |

**建议的混合策略（工程上最稳）：**

~~~text
源码 (JavaParser + SymbolSolver)
   │  → 类型、继承、成员、方法体、AST
   ▼
FAMIX 模型 ── 度量 / 设计缺陷
   ▲
   │  （可选）字节码 (ClassGraph)
   └─→ 依赖关系交叉校验（发现源码未见的动态引用/反射）
~~~

**解析器实现要点：**

~~~java
public interface SourceFrontend {
    SystemModel parse(ParseRequest request);
}

public record ParseRequest(
    List<Path> sourceRoots,
    List<Path> classpath,
    Path moduleDescriptor,     // pom.xml / build.gradle，用于模块视图
    Set<String> excludes,
    int maxProblems
) { }

public final class JavaParserFrontend implements SourceFrontend {

    private final SymbolSolver solver;

    public JavaParserFrontend(JavaSymbolSolverConfig config) {
        this.solver = SymbolSolver.newInstance(config);
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        ParserConfiguration cfg = new ParserConfiguration()
                .setSymbolResolver(solver)
                .setLanguageLevel(LanguageLevel.JAVA_21)
                .setAttributeComments(false);

        SourceRoot root = new SourceRoot(cfg);
        request.sourceRoots().forEach(root::add);
        ParseResult<CompilationUnit> result = root.parse();

        // 收集编译错误但继续处理——架构分析不应因个别文件编译不过而全盘失败
        result.getProblems().stream()
              .filter(p -> p.getSeverity() == ERROR)
              .limit(50)
              .forEach(p -> log.warn("parse problem: {}", p.getMessage()));

        ModelBuilder builder = new ModelBuilder();
        result.getResult().orElseThrow().forEach(cu -> builder.visit(cu));
        return builder.build();
    }
}
~~~

**ModelBuilder 的关键职责**（把 AST 翻译成 L2 模型，这是最容易出错的环节）：

~~~java
final class ModelBuilder {
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final List<Relation> relations = new ArrayList<>();

    SystemModel build() {
        // 1. 第一遍：建类型骨架（保证父类/接口先于子类存在）
        // 2. 第二遍：建成员（方法/字段）
        // 3. 第三遍：解析关系（继承/调用/访问/引用）
        //    —— 必须独立成第三遍，否则前向引用会丢失
    }
}
~~~

**关系提取的具体规则（直接决定后续所有度量是否正确）：**

~~~java
// ACCESS 边：区分"访问自身字段"与"访问外部字段"
// —— 这是 ATFD / LAA / TCC 正确性的根源
if (fieldAccess.getScope() instanceof ThisExpr
        || isFieldOfEnclosingClass(fieldAccess, currentType)) {
    method.accessesOwnFields().add(fieldName);
} else {
    method.accessesForeignFields().add(fieldName);
    relations.add(new Relation(ACCESS, method, fieldNode));
}

// CALL 边：绑定到被调方法所在类型
Optional<ResolvedMethodDeclaration> target = methodCall.resolve();
if (target.isPresent()) {
    String targetFqn = target.get().getQualifiedName();
    method.calledMethods().add(targetFqn);
    method.calledTypes().add(enclosingTypeOf(targetFqn));
    relations.add(new Relation(CALL, method, behaviourNodeOf(targetFqn)));
} else {
    // 无法解析（动态分发/反射/缺依赖）→ 记入 unresolved 集合，
    // 不要静默丢弃：这是"解析完整度"的重要指标，应在报告中披露
    unresolvedCalls.add(methodCall.getNameAsString());
}

// INHERIT 边
for (ClassOrInterfaceType t : classDecl.getExtendedTypes()) {
    types.get(fqnOf(t)).ifPresent(p ->
        relations.add(new Relation(INHERIT, currentType, p)));
}
~~~

> **必须建立"解析完整度"指标**：解析成功率 = 已绑定调用数 / 总调用点数、未解析类型列表、被忽略的包。inFusion 没有公开这一维度，但这是自研工具建立信任的关键——用户需要知道结论建立在多完整的模型上。

### 12.5 L3 度量层实现

~~~java
public interface MetricCalculator<E extends ModelEntity, T extends Number> {
    String id();                 // "ATFD", "TCC", "WMC" ...
    MetricScope scope();         // CLASS, METHOD, PACKAGE, MODULE, SYSTEM
    T compute(E entity, MetricContext ctx);
}

/** 一次性索引，避免 O(n^2)。 */
public final class MetricContext {
    private final Map<ModelEntity, Map<String, Number>> cache = new IdentityHashMap<>();
    private final Map<String, List<TypeNode>> bySimpleName;
    private final Map<TypeNode, List<BehaviouralNode>> methodsByType;
    private final Map<TypeNode, List<StructuralNode>> fieldsByType;
    private final Map<TypeNode, TypeNode> superTypeOf;      // 传递闭包
    private final Map<TypeNode, List<TypeNode>> directSubTypes;

    public <E extends ModelEntity, T extends Number> T cached(
            E e, String metricId, Supplier<T> supplier) {
        return (T) cache.computeIfAbsent(e, k -> new HashMap<>())
                        .computeIfAbsent(metricId, id -> supplier.get());
    }
}

/** TCC：直接相关方法对数 / 可能方法对数。直接相关 = 共享实例变量。 */
public final class TccCalculator implements MetricCalculator<TypeNode, Double> {
    @Override public String id() { return "TCC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }

    @Override
    public Double compute(TypeNode type, MetricContext ctx) {
        List<BehaviouralNode> methods = instanceMethods(type);  // 排除 static/构造器
        int n = methods.size();
        if (n < 2) return 1.0;                       // 约定：不足2个方法视为完全内聚
        int related = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (!Collections.disjoint(
                        methods.get(i).accessesOwnFields(),
                        methods.get(j).accessesOwnFields())) {
                    related++;
                }
            }
        }
        return (double) related / (n * (n - 1) / 2);
    }
}

/** ATFD：访问的外部属性个数。 */
public final class AtfdCalculator implements MetricCalculator<BehaviouralNode, Integer> {
    @Override public String id() { return "ATFD"; }
    @Override public MetricScope scope() { return MetricScope.METHOD; }

    @Override
    public Integer compute(BehaviouralNode method, MetricContext ctx) {
        Set<String> foreign = method.accessesForeignFields();
        // 口径必须与规则库配置保持一致，见 12.10 节
        return foreign.size();
    }
}

/** WMC：类中所有方法 CYCLO 之和。 */
public final class WmcCalculator implements MetricCalculator<TypeNode, Integer> {
    @Override public String id() { return "WMC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }
    @Override public Integer compute(TypeNode type, MetricContext ctx) {
        return type.members().stream()
                   .mapToInt(BehaviouralNode::cyclomaticComplexity)
                   .sum();
    }
}

/** IF（不稳定因子）= Ce / (Ca + Ce)。 */
public final class InstabilityCalculator
        implements MetricCalculator<PackageNode, Double> {
    @Override public String id() { return "IF"; }
    @Override public MetricScope scope() { return MetricScope.PACKAGE; }

    @Override
    public Double compute(PackageNode pkg, MetricContext ctx) {
        int ce = pkg.outgoing().size();     // 出向依赖
        int ca = pkg.incoming().size();     // 入向依赖
        int total = ca + ce;
        return total == 0 ? 0.0 : (double) ce / total;
    }
}
~~~

**CYCLO 的计算**（需明确计入哪些判定点——这直接影响所有依赖 CYCLO 的判定）：

~~~java
public final class CyclomaticComplexityVisitor extends VoidVisitorAdapter<Void> {

    private int complexity = 1;   // 基线 1

    @Override public void visit(IfStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForEachStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(WhileStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(DoStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(SwitchStmt n, Void arg) {
        complexity += n.getEntries().size();     // 注意：fall-through 场景的口径
        super.visit(n, arg);
    }
    @Override public void visit(ConditionalExpr n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(BinaryExpr n, Void arg) {
        if (n.getOperator() == BinaryExpr.Operator.AND
         || n.getOperator() == BinaryExpr.Operator.OR) {
            complexity++;                          // 短路运算符各计一次
        }
        super.visit(n, arg);
    }
    @Override public void visit(CatchClause n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(TryStmt n, Void arg) { complexity++; super.visit(n, arg); }
}
~~~

**度量金字塔比值**：不单独计算，直接由原子度量派生，保证一致性。

~~~java
public final class PyramidMetrics {
    public static final double classesPerPackage(long nop, long noc) {
        return nop == 0 ? 0 : (double) noc / nop;
    }
    public static final double methodsPerClass(long noc, long nom) {
        return noc == 0 ? 0 : (double) nom / noc;
    }
    public static final double locPerMethod(long nom, long loc) {
        return nom == 0 ? 0 : (double) loc / nom;
    }
    public static final double complexityDensity(long loc, long cyclo) {
        return loc == 0 ? 0 : (double) cyclo / loc;
    }
    public static final double couplingIntensity(long nom, long call) {
        return nom == 0 ? 0 : (double) call / nom;
    }
    public static final double couplingDispersion(long nom, long fout) {
        return nom == 0 ? 0 : (double) fout / nom;
    }
}
~~~

> **CALL / FOUT 的去重口径必须复刻 inFusion**：CALL = 一个方法内对同一被调方法多次调用只计一次；FOUT = 一个方法内调用同一类的多个方法只计一次。因此 CALL/FOUT 应在**方法级**先聚合去重，再向上求和——不能直接累加调用点数量。

### 12.6 L4 检测策略引擎（核心差异化模块）

**设计目标：规则完全外置、可审查、可调参；引擎只做求值。**

**规则文件格式（YAML）：**

~~~yaml
version: 1
strategy: god-class
flawId: GOD_CLASS
name: 上帝类
scope: CLASS
designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
qualityAttributes: [MAINTAINABILITY]
refactoringAdvice: 拆分职责，提取内部类（Extract Class），把不相关的数据访问移出
severity:
  weight: 1.0            # 该缺陷类型在质量模型中的权重
  bands:                 # 严重度分级：连续化而非布尔
    - { when: "wmc >= 47 and atfd > 5 and tcc < 0.333", severity: MEDIUM }
    - { when: "wmc >= 100 and atfd > 10 and tcc < 0.2", severity: HIGH }
    - { when: "wmc >= 200 and atfd > 20 and tcc < 0.1", severity: CRITICAL }
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"      # 47
    - "atfd > ${threshold.few}"            # 5
    - "tcc < ${threshold.tightCohesion}"  # 0.333
  baseline: ACADEMIC        # ACADEMIC | PROJECT_ADAPTIVE
~~~

**阈值外置到独立的 baseline 文件：**

~~~yaml
# baselines/academic.yml —— 复刻 Lanza & Marinescu 与 inFusion 帮助文档
FEW: 5
VERY_HIGH: 47
TIGHT_COHESION: 1.0/3
WOC_GOD_CLASS: 65
ATFD_FEATURE_ENVY: 5
LAA_FEATURE_ENVY: 1.0/3
CYCLOMATIC_HIGH: 10
LOC_BLOB_CLASS: 1000
DEPTH_HIERARCHY_MAX: 6
ND_RANGE: [0.2, 0.6]
HIT_RANGE: [0.1, 0.3]
~~~

**表达式求值器**（不要用脚本引擎，安全性与可移植性都更好）：

~~~java
public interface ConditionEvaluator {
    boolean evaluate(Expression expr, EvaluationContext ctx);
    double  evaluateNumeric(Expression expr, EvaluationContext ctx);
}

public final class MetricExpressionParser implements ConditionEvaluator {
    // 递归下降解析 → AST → 求值
    // 支持: 指标名、${baseline.ref} 引用、数值/布尔字面量、
    //       比较(>,>=,<,<=,==,!=)、逻辑(all/any/not)、括号
    // 指标名在求值时从 EvaluationContext 取值；未注册的指标名 → 报错而非静默 0
}
~~~

**严重度分级的连续化设计**——这是自研工具相对 inFusion 的改进点。inFusion 的 impact 是黑盒；自研工具应给出**可解释**的严重度：

~~~java
public record FlawInstance(
    String flawId,
    String name,
    ModelEntity entity,
    String location,        // 文件:行
    Severity severity,
    double score,           // 连续严重度，用于 QDI 聚合
    Map<String, Object> evidence,   // 触发的度量实际值
    List<RuleDecision> trace,       // 判定过程（每个条件的真假与实际值）
    String advice
) { }

public record RuleDecision(
    String condition,
    boolean passed,
    String actualValue,
    String threshold
) { }
~~~

> trace 字段极其重要：它让每个告警都可以回答"为什么报我"。这是把"不可解释的指标告警"变成"可审查的架构判决"的关键，也是 CI 门禁能被团队接受的前提。

**引擎主流程：**

~~~java
public final class DetectionEngine {
    private final RuleRegistry registry;
    private final MetricContext ctx;

    public List<FlawInstance> detect(SystemModel model) {
        List<FlawInstance> results = new ArrayList<>();
        for (Rule rule : registry.rules()) {
            for (ModelEntity entity : model.entitiesOfScope(rule.scope())) {
                EvaluationContext ec = EvaluationContext.of(entity, ctx, baseline);
                if (!rule.condition().test(ec)) continue;
                double score = rule.severityModel().score(ec);
                results.add(FlawInstance.from(rule, entity, ec, score));
            }
        }
        return results;
    }
}
~~~

### 12.7 24 类缺陷在 Java 语境下的实现映射

这是**自研工具与 inFusion 最重要的差异点**——不能照搬 C 规则，必须重新定义 Java 语义。

| # | 缺陷 | Java 实现要点 | 阈值来源 |
|---|---|---|---|
| 3 | Cyclic Dependencies | 在**包图**与**模块图**上分别找环（Tarjan SCC，SCC 大小>1 或自环即报） | 结构判定，无阈值 |
| 24 | Unstable Dependencies | 比较 IF：依赖方 IF ≤ 被依赖方 IF 即违反；区分"违反"(>)与"严重违反"(>>) | 结构判定 |
| 14 | SAP Breaker | 计算 A 与 IF，判 abs(A + IF − 1) > tol 且方向性错误（稳定却具体 / 不稳定却抽象） | tol 可配，默认 0.3 |
| 4 | Data Class | getter+setter ≥ 阈值 ∧ 业务逻辑方法数 ≈ 0 ∧ 被引用次数高 | 需自定（PMD 用 3 个 getter） |
| 5 | Data Clumps | 对所有方法参数做**频繁项集挖掘**（支持度 ≥ 3，项集大小 2~4） | 支持度阈值 |
| 6 | Data Module | Java 中无模块概念 → **映射为"只有常量/静态字段无行为的包"** | 自定 |
| 7 | Distorted Hierarchy | 继承深度 > 6 **或** 某类子类数 > 阈值 | 6 层有研究依据 |
| 8 | Feature Envy | FDP ≤ 5 ∧ ATFD > 5 ∧ LAA < 1/3（**注意 LAA 统计需含通过 getter 的间接访问**） | Lanza&Marinescu |
| 9 | God Class | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 | Lanza&Marinescu |
| 11 | Intensive Coupling | 方法调用的外部类型数 > 阈值 ∧ 集中在少数类型 | 自定 |
| 12 | Message Chains | 沿调用链解析 getter 链，链长 > 3 | 自定 |
| 13 | Refused Parent Bequest | 子类继承的父类方法中，**未被使用且未被覆盖**的比例 > 阈值 | 自定 |
| 15 | Schizophrenic Class | 低内聚 ∧ 实现接口数 > 阈值 ∧ 被多个不同包引用 | 自定 |
| 17 | Shotgun Surgery | 瓶颈方法：被调用数 > 阈值 ∧ 调用外部方法数 > 阈值 ∧ CYCLO > 阈值 | 自定 |
| 18/19/20 | Duplication 三型 | 内部（同类型内）/ 外部（跨包）/ 兄弟（同父类） | 需实现克隆检测 |
| 21 | Tradition Breaker | 子类重写父类方法且父类方法非抽象 | 自定 |
| 22 | Underutilized Interface | 接口在项目内**无任何实现类被使用**（Java 化：从"全局函数外露"改为"接口无消费者"） | 需重新定义 |
| 23 | Unnecessary Coupling | **未使用的 import**（Java 化：从"未使用头文件"改为"未使用 import"） | 直接对应，零成本 |
| 1/2/10/16 | Blob/God Module/Schizophrenic Module | Java 模块 = Maven module；按模块聚合类/方法后套用类级规则 | 聚合后复用 |
| — | **Blob Operation** | 方法 CYCLO > 阈值 ∧ LOC > 阈值 | 自定 |

**克隆检测实现建议**（Duplication 三型的基础）：

~~~text
1. 规范化：去注释、去空白、统一变量名 → token 流
2. 指纹：对 token 流做滑动窗口（如 50 token）→ SimHash / MinHash
3. 聚类：LSH 分桶 + 相似度过滤
4. 归类：
   - 两个片段同属一个类型 → Internal Duplication
   - 属不同类型但同包 → External Duplication
   - 属不同类型且有共同父类 → Sibling Duplication
~~~

规模较大时建议先做类型级预处理（跳过生成代码、跳过测试代码），并对大文件分块。

### 12.8 L5 质量模型与 QDI

**缺陷 → 设计属性 → 质量属性的映射表（外置配置）：**

~~~yaml
# quality-model.yml
designProperties:
  SIZE_COMPLEXITY:
    label: 规模与复杂度
    qualityAttributes: [UNDERSTANDABILITY, MAINTAINABILITY]
  ENCAPSULATION:
    label: 封装性
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COUPLING:
    label: 耦合
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COHESION:
    label: 内聚性
    qualityAttributes: [MAINTAINABILITY, UNDERSTANDABILITY]
  HIERARCHIES:
    label: 继承性
    qualityAttributes: [REUSABILITY, MAINTAINABILITY]
  TESTABILITY:
    label: 可测试性
    qualityAttributes: [TESTABILITY, UNDERSTANDABILITY]

qualityAttributes:
  UNDERSTANDABILITY: { label: 可理解性, weight: 0.20 }
  MAINTAINABILITY:  { label: 可维护性, weight: 0.40 }
  REUSABILITY:     { label: 可重用性, weight: 0.25 }
  TESTABILITY:     { label: 可测试性, weight: 0.15 }

flawWeights:                # 缺陷类型在 QDI 中的权重
  GOD_CLASS: 1.0
  DATA_CLASS: 0.6
  CYCLIC_DEPENDENCIES: 1.2   # 架构级缺陷权重更高
  SAP_BREAKER: 1.0
  UNSTABLE_DEPENDENCIES: 0.8
  REFUSED_PARENT_BEQUEST: 0.5
~~~

**QDI 计算：**

~~~java
public final class QdiCalculator {

    public record QdiResult(
        double total,
        double normalizedPerKloc,
        double normalizedPerKlocEffective,
        Map<String, Double> byFlawType,
        Map<String, Double> byDesignProperty,
        Map<String, Double> byQualityAttribute
    ) { }

    public QdiResult compute(SystemModel model, List<FlawInstance> flaws,
                             long locIncludingComments, long effectiveLoc) {
        // 1. 缺陷实例 → 缺陷类型聚合（Σ 次数 × 影响度）
        Map<String, Double> byFlaw = new LinkedHashMap<>();
        for (FlawInstance f : flaws) {
            double w = flawWeight(f.flawId());
            byFlaw.merge(f.flawId(), f.score() * w, Double::sum);
        }
        double total = byFlaw.values().stream().mapToDouble(Double::doubleValue).sum();

        // 2. 缺陷类型 → 设计属性 → 质量属性，逐级加权
        Map<String, Double> byProperty = aggregateBy(byFlaw, flaw -> propertyOf(flaw.flawId()));
        Map<String, Double> byAttribute = aggregateBy(byProperty, property -> attributesOf(property));

        // 3. 归一化：两种 LOC 口径都输出
        double norm = locIncludingComments == 0 ? 0
                    : 1000.0 * total / locIncludingComments;
        double normEff = effectiveLoc == 0 ? 0
                    : 1000.0 * total / effectiveLoc;
        return new QdiResult(total, norm, normEff, byFlaw, byProperty, byAttribute);
    }
}
~~~

**QDI 的正确用法（在报告与文档中必须写清楚）：**

- ✅ 用于**同一项目跨版本的趋势跟踪**（QDI 下降 = 设计质量改善）
- ✅ 用于**同一基线下的项目间粗略比较**（需同 baseline）
- ❌ 不用于跨语言/跨领域比较
- ❌ 不作为唯一门禁指标——**QDI 上升未必是坏事**（例如新功能导致代码量增长），必须结合缺陷明细

### 12.9 架构层分析（本工具的主战场）

inFusion 把架构分析放在"子系统级缺陷"里（循环依赖、不稳定依赖、SAP Breaker）。自研工具应把它升级为**独立的一等模块**。

#### 12.9.1 依赖图构建

~~~java
public final class DependencyGraphBuilder {

    public Graph<PackageNode> build(SystemModel model, RelationFilter filter) {
        Graph<PackageNode> g = GraphBuilder.directed().build();
        for (PackageNode p : model.packages()) {
            g.addNode(p);
        }
        for (Relation r : model.relations()) {
            if (!filter.accepts(r)) continue;
            PackageNode from = r.source().owningPackage();
            PackageNode to   = r.target().owningPackage();
            if (from == null || to == null || from.equals(to)) continue;
            g.addEdge(from, to);
        }
        return g;
    }
}
~~~

> 边类型决定是否计入耦合：INHERIT → 计入（继承也是耦合）；CALL / ACCESS / REFER → 计入；同包内部边 → 忽略。

#### 12.9.2 循环依赖检测

~~~java
public final class CycleDetector {
    /** Tarjan SCC：一次遍历得到所有强连通分量。 */
    public List<List<PackageNode>> stronglyConnectedComponents(Graph<PackageNode> g) { ... }

    /** 提取最小环（Johnson 算法）以便给出可读的环路径。 */
    public List<List<PackageNode>> minimalCycles(Graph<PackageNode> g) { ... }

    /** 环的"逃逸成本"：把包从环中抽出的难度。 */
    public int cycleBreakingCost(List<PackageNode> cycle, Graph<PackageNode> g) { ... }
}
~~~

**报告不应只列环，而应给出"如何打破"**：对每个环，列出每个包在该环中的外部入度/出度，指出**耦合度最低的包是最佳打断点**，并给出依赖边的具体来源（哪个类的哪个方法调用了它）——后者是 inFusion 的 "drill-down to cause" 思想的具体化。

#### 12.9.3 架构规则引擎（分层约束）

这是 ArchUnit / Structure101 已有的能力，但**自研工具应把它与设计缺陷检测统一在同一套模型与报告里**：

~~~java
public interface ArchitectureRule {
    String id();
    String description();
    List<Violation> check(ArchitectureModel model);
}

public final class LayeredArchitectureRule implements ArchitectureRule {
    private final List<Layer> layers;   // 有序：上层可依赖下层，不可反向

    @Override public List<Violation> check(ArchitectureModel model) {
        List<Violation> out = new ArrayList<>();
        for (PackageNode p : model.packages()) {
            int li = layerIndexOf(p);
            for (PackageNode dep : model.dependenciesOf(p)) {
                int lj = layerIndexOf(dep);
                if (lj >= 0 && li >= 0 && lj > li) {
                    out.add(Violation.of(this, p, dep,
                        "层 %s 依赖了下层 %s，违反分层约束".formatted(layerOf(p), layerOf(dep))));
                }
            }
        }
        return out;
    }
}
~~~

**规则来源分层**：

- **内置通用规则**：分层约束（UI→Service→DAO 方向）、公共层不得依赖业务层、无环、公共工具包不得被反向依赖
- **项目自定义规则**：YAML 定义层与允许依赖矩阵
- **与设计缺陷共享同一模型**：因此同一个包可以同时出现在"架构违规"和"设计缺陷"两个视图中——**这正是 inFusion 缺乏的整合度**

#### 12.9.4 架构符合性（Architecture Conformance）

参考 Trifu 的架构重构思路与 SADF（Software Architecture Dependency Fitness）思想：**把"期望架构"与"实际架构"做差**。

~~~java
public record ExpectedDependency(String from, String to, int maxCardinality) { }

public final class ConformanceEvaluator {
    /**
     * 符合度 = 实际依赖中符合预期的比例（按权重/基数加权）。
     * 违反项分为：
     *   MISSING   — 期望有但实际没有（架构未实现）
     *   UNWANTED  — 实际有但期望没有（架构侵蚀，最危险）
     *   OVERUSED  — 存在但基数超限（耦合过强）
     */
    public ConformanceReport evaluate(ArchitectureModel actual,
                                      List<ExpectedDependency> expected) { ... }
}
~~~

> UNWANTED（架构侵蚀）应当是最高优先级告警——它意味着设计意图与实现已经分叉，而单看度量或单看坏味道都发现不了。

#### 12.9.5 架构热点分析

~~~text
架构热点 = 依赖图中 (被依赖数 × 圈复杂度) 排名靠前的实体
~~~

这是把"耦合度"与"复杂度"两个维度叠加的经典做法，能快速定位"既复杂又被广泛依赖"的高风险节点——这类节点的重构收益最大。

### 12.10 阈值基线工程（关键差异化）

第 10.3 节的评测数据证明：固定阈值必然导致跨项目失准。因此阈值层必须做成**三层**：

~~~text
第 1 层：学术基线（默认，随工具发布）
    来自 Lanza & Marinescu / inFusion 帮助文档 / 文献综述
    → 保证结果可与学术界对话

第 2 层：项目自适应基线（推荐默认开启）
    在被测项目自身上计算分位数：
      HIGH = P90(P75)
      LOW  = P10(P25)
    → 自动适配项目规模与风格

第 3 层：历史基线（团队自积累）
    团队每次提交时存档度量分布，形成趋势
    → 识别"这个类比上个月更差了"
~~~

**自适应基线的实现：**

~~~java
public final class AdaptiveBaseline {
    /**
     * @param values   被测项目中某度量的全部取值
     * @param fallback 无足够样本时回退到学术基线
     */
    public static Double quantile(List<Double> values, double q, Double fallback) {
        if (values.size() < MIN_SAMPLES) return fallback;   // 样本不足用学术基线
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int idx = (int) Math.round(q * (sorted.size() - 1));
        return sorted.get(idx);
    }
}
~~~

**规则中的阈值引用要支持多来源：**

~~~yaml
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"        # 自适应
    - "atfd > ${threshold.few}"
    - "tcc < ${threshold.tightCohesion}"
thresholdResolution:
  veryHigh:      { adaptive: { metric: WMC,  quantile: 0.90 }, fallback: 47 }
  few:           { adaptive: { metric: ATFD, quantile: 0.90 }, fallback: 5 }
  tightCohesion: { adaptive: { metric: TCC,  quantile: 0.10 }, fallback: 0.333 }
~~~

**必须向用户明示当前生效的阈值来源**，例如报告头部显示：

~~~text
阈值来源：PROJECT_ADAPTIVE (基于本项目 1,284 个类的分布)
  WMC  P90 = 47  (学术基线 47)
  ATFD P90 = 5   (学术基线 5)
  TCC  P10 = 0.33 (学术基线 0.333)
~~~

**混合模式策略**：多数规则用自适应，但**结构性判定（循环依赖、SAP 主序列距离）保持确定性阈值**，因为它们不依赖分布。

### 12.11 L6 呈现层

**报告产出物：**

| 产物 | 内容 | 用途 |
|---|---|---|
| report.html | 交互式单页报告：QDI 概览 + 缺陷表 + 下钻 + 架构图 | 人工审阅 |
| report.json | 完整结构化结果（模型摘要 + 度量 + 缺陷 + 证据） | 机器消费 / 二次分析 |
| metrics.json | 全量度量（每实体每度量） | 趋势存档、基线积累 |
| architecture.dot / .mmd | 依赖图（Graphviz / Mermaid） | 文档、PR 评论 |
| sarif | SARIF 2.1.0 | GitHub Code Scanning / IDE 集成 |

**SARIF 输出是 CI 集成的关键**，GitHub Advanced Security 原生支持：

~~~java
public final class SarifWriter {
    public String write(List<FlawInstance> flaws) {
        SarifReport report = new SarifReport()
            .version("2.1.0")
            .tool("arch-analyzer", version)
            .rules(flaws.stream().map(this::ruleOf).distinct().toList())
            .results(flaws.stream().map(this::resultOf).toList());
        return report.toJson();
    }
}
~~~

**报告的"下钻"设计**（inFusion 的核心交互思想，值得完整继承）：

~~~text
缺陷列表行
  └─ 展开 →
      ├─ 触发条件 trace：WMC=142 ≥ 47 ✓ / ATFD=11 > 5 ✓ / TCC=0.21 < 0.333 ✓
      ├─ 相关实体：同类中其他高 WMC 类、超类、涉及的外部类
      ├─ 建议重构：Extract Class / Move Method / Move Field
      └─ 历史：该实体在最近 N 次提交中的度量变化曲线
~~~

**建议重构的映射表**（来自 Fowler《Refactoring》与 inFusion 帮助文档的"修改建议"列）：

| 缺陷 | 建议重构 |
|---|---|
| God Class | Extract Class、Move Method、Move Field、Inline Class |
| Feature Envy | Move Method、Move Field |
| Data Class | Move Method、Move Behavior、Introduce Collection |
| Data Clumps | Extract Parameter Object、Introduce Parameter Object |
| Message Chains | Hide Delegate、Extract Method + Move Method |
| Shotgun Surgery | Move Method、Move Field、Inline Class |
| Refused Parent Bequest | 重新划分继承关系（把不用的成员拆到别的类） |
| Distorted Hierarchy | 减少深度、增加宽度 |
| Cyclic Dependencies | 抽取公共抽象、调整依赖方向 |
| SAP Breaker | 抽取接口、提升抽象度 |

### 12.12 L7 交付层

**CLI 形态：**

~~~bash
# 全量分析，输出报告
arch-analyzer analyze --source src/main/java --module-pom pom.xml --out build/arch-report

# 指定阈值策略
arch-analyzer analyze -s src --baseline adaptive --out report/

# 只跑架构规则，不跑设计缺陷
arch-analyzer architecture -s src --rules architecture/rules.yml --out arch/

# CI 门禁模式：超阈值退出码非 0
arch-analyzer analyze -s src --fail-on HIGH --max-qdi 200

# 与上次基线对比，只报新增
arch-analyzer analyze -s src --baseline-file build/arch-baseline.json --report-only-new
~~~

**CI 门禁的务实建议**：直接用 QDI 做门禁极易被"为了过门禁而降 QDI"的反向优化扭曲。推荐门禁规则：

~~~text
门禁通过条件：
  ① 新增 HIGH/CRITICAL 缺陷数 == 0
  ② 归一化 QDI 相比基线分支的恶化幅度 < 阈值
  ③ 新增的架构 UNWANTED 依赖数 == 0
~~~

**Maven 插件形态**（让 Java 团队零成本接入）：

~~~xml
<plugin>
  <groupId>io.archanalyzer</groupId>
  <artifactId>arch-analyzer-maven-plugin</artifactId>
  <version>1.0.0</version>
  <executions>
    <execution>
      <goals><goal>analyze</goal></goals>
      <configuration>
        <baseline>project-adaptive</baseline>
        <failOnSeverity>HIGH</failOnSeverity>
        <rules>${project.basedir}/arch-rules.yml</rules>
      </configuration>
    </execution>
  </executions>
</plugin>
~~~

### 12.13 性能与规模化

inFusion 宣称支持百万行级系统。自研工具的现实目标：

| 规模 | 目标耗时 | 关键技术 |
|---|---|---|
| 1 万行 | < 3 s | 单遍解析 |
| 10 万行 | < 30 s | 增量解析 + 索引缓存 + 并行流 |
| 100 万行 | < 5 min | 文件级并行、度量增量计算、结果缓存 |

**关键优化：**

1. **解析并行化**：按包分片并行解析 AST，模型合并阶段串行（合并冲突少）。
2. **索引一次性构建**：度量层共享同一套索引，避免重复遍历。
3. **跨运行缓存**：以文件内容哈希 + 工具版本为键缓存"文件 → 局部模型"，变更时只重解析变更文件。**这是达成 100 万行目标的关键**。
4. **度量增量更新**：类型级度量（类内）完全可局部重算；包级度量（耦合、环）需重算受影响子图——用**反向依赖索引**定位受影响集合。
5. **环检测用 SCC 而非枚举所有环**：Tarjan O(V+E)；只有在需要给出具体环路径时才调用 Johnson。
6. **克隆检测前置过滤**：跳过 generated-sources、测试代码（可配置）、跳过超长文件分块。

~~~java
// 增量的核心：反向依赖索引定位受影响包
public final class AffectedSetCalculator {
    public Set<PackageNode> affectedBy(Set<PackageNode> changed,
                                        ArchitectureModel model) {
        Set<PackageNode> result = new HashSet<>(changed);
        Deque<PackageNode> queue = new ArrayDeque<>(changed);
        while (!queue.isEmpty()) {
            PackageNode p = queue.poll();
            for (PackageNode dependent : model.dependentsOf(p)) {
                if (result.add(dependent)) queue.add(dependent);
            }
        }
        return result;
    }
}
~~~

### 12.14 分阶段里程碑

| 阶段 | 目标 | 交付物 | 验收标准 |
|---|---|---|---|
| **M0 地基** | 建模能力 | L1+L2：JavaParser 前端、FAMIX 模型、关系提取、索引 | 能对 100 个类的样例项目产出完整模型；解析完整度指标可见 |
| **M1 度量** | 度量正确性 | L3：40+ 度量 + 单元测试 | 每个度量有**手算样例**的单元测试；与 inFusion/inCode 在同一开源项目上的数值对照（允许口径差异但需标注） |
| **M2 缺陷** | 判定能力 | L4：规则引擎 + 20 条检测策略 | 规则外置 YAML；每条规则有正例/反例测试；trace 可解释 |
| **M3 架构** | 架构主战场 | 架构模块：依赖图、环检测、IF/SAP、分层规则、符合性 | 环检测正确性用已知环形/无环样例验证；能给出打断建议 |
| **M4 聚合** | 质量结论 | L5：质量模型 + QDI | QDI 与 inFusion 同一项目对照，偏差可归因到口径差异 |
| **M5 交付** | 可用 | L7：CLI、HTML 报告、SARIF、Maven 插件 | 在真实项目上跑通；CI 集成被一个真实 PR 验证 |
| **M6 智能化** | 差异化 | 自适应基线、趋势分析、误报反馈闭环 | 同项目多次运行 QDI 趋势稳定；误报率可度量并下降 |

**建议的资源配比**：M0–M2 是难点（模型正确性决定一切），占工作量约 60%；M3–M5 是工程量，约 30%；M6 是差异化，约 10%。

### 12.15 风险与对策

| 风险 | 严重度 | 对策 |
|---|---|---|
| 度量口径与 inFusion 不一致，导致数值无法对比 | 高 | 明确定义每个度量的口径文档；提供"对照模式"；优先保证内部一致性 |
| 阈值误报导致团队抵触 | 高 | 自适应基线默认开启；支持 baseline 冻结与抑制；严重度分级避免一刀切 |
| 反射/动态代理导致依赖漏判 | 高 | 字节码交叉校验；解析完整度指标；未解析清单显式报告 |
| 泛型/注解处理器下 JDT 与 JavaParser 语义偏差 | 中 | 双后端可选；关键度量用字节码交叉验证 |
| 克隆检测性能 | 中 | SimHash + LSH；跳过生成代码；分级（先粗筛再精算） |
| 增量缓存一致性 | 中 | 缓存键含工具版本 + 文件哈希 + 依赖哈希；提供 --no-cache 逃生开关 |
| 报告信息过载 | 中 | 继承 inFusion 的"metrics-based, not metrics-centered"原则：**默认只展示缺陷与结论**，全量度量折叠在二级视图 |

---

## 13. 参考资料

### 13.1 一手资料（产品与技术）

- Intooitus, **inFusion 产品页** — 定位、60+ 度量、多态视图、CodeCity 互操作：<https://www.intooitus.com/products/infusion/>
- Intooitus, **inCode (Helium) 产品页** — 轻量产品形态、三种度量视图、50+ 度量、Eclipse 集成：<https://intooitus.com/products/incode/>
- **inFamix CLI** 用法（-lang / -path / -mse）：<https://github.com/softvis/class-polymetrics>
- Archiware 技术博客（Radu Marinescu 关联）：<https://www.archiware.com/blog/>
- **MOOSE / FAMIX 元模型与查询文档**（伯尔尼大学 SCG）：<https://moosequery.ferlicot.fr/devdocumentation.html>
- FAMIX XMI 支持技术报告（SCG, 2001）：<https://scg.unibe.ch/assets/archive/projects/Schl01a.pdf>
- Polymetric Views 开源实现（softvis, 2013）：<https://github.com/softvis/class-polymetrics>

### 13.2 学术论文（inFusion 的理论来源）

| 文献 | 出处 | 对本工具的作用 |
|---|---|---|
| Marinescu, R. **Measurement and Quality in Object-Oriented Design**（博士论文） | TUM, 2002/2005 | Factor-Strategy 质量模型的完整论述 |
| Marinescu, R. **Detection strategies: metrics-based rules for detecting design flaws** | ICSM 2004, pp. 350–359 | **检测策略机制的原始定义**，规则引擎的理论依据 |
| Marinescu, R.; Ratiu, D. **Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model** | WCRE 2004, pp. 192–201 | 质量模型与检测策略的关系 |
| Marinescu, R. **Assessment / Assessing the quality of object-oriented designs** | Journal of Object Technology, 2006 | 质量模型的期刊级阐述 |
| **iPlasma: An Integrated Platform for Quality Assessment of Object-Oriented Design** | Marinescu 等 | inFusion 前身与同源实现，指标口径的重要参照 |
| Lanza, M.; Marinescu, R. **Object-Oriented Metrics in Practice** | Springer, 2006 | **God Class / Feature Envy 的权威判据与阈值来源**（FEW=5, VERY_HIGH=47）；Overview Pyramid 原始提出 |
| Mihancea, P.; Marinescu, R. **Towards the optimization of automatic detection of design flaws in object-oriented software systems** | EvoSM 2005 | **阈值方法论**（自适应基线的学术依据） |
| Trifu, A. **Towards automated restructuring of object oriented systems**（博士论文） | KIT, 2008, DOI 10.5445/KSP/1000009204 | 缺陷诊断 → 重构建议的端到端方法论 |
| Lanza, M.; Wettel, R. **CodeCity / 多态视图** | 软可视化系列 | 可视化设计的方法论来源 |
| **On the evaluation of code smells and detection tools** | JSERD | **inFusion / JDeodorant / PMD / JSpIRIT 横向评测**：固定阈值工具的准召波动实证 |

### 13.3 中文二次资料（inFusion 帮助文档转录，含阈值细节）

- **《InFusion 错误类型分析》**（inFusion 帮助文档 v1.8.0 "Hydrogen" 的完整转录，含 23 条缺陷的特征与修改建议）：<https://www.cnblogs.com/Leo_wl/p/3493231.html>
- **《软件设计度量工具 inFusion（一）：基本概念》**：<https://blog.csdn.net/aitangyong/article/details/50206419>
- **《软件设计度量工具 inFusion（二）：看懂度量结果》**（QDI 算例、度量金字塔解读）：<https://blog.csdn.net/aitangyong/article/details/50250967>
- **《infusion 度量金字塔数据解释》**（金字塔数值与合理区间）：<https://www.cnblogs.com/zhouLee/p/4736865.html>
- **《infusion 介绍》**（24 条缺陷清单与层级划分）：<https://wanghenshui.github.io/2018/09/14/infusion.html>
- **《六种代码味道识别》**（Lanza & Marinescu 判据与 iPlasma/inFusion 采用情况）：<http://blog.csdn.net/lovelion/article/details/18943893>
- **《JSF Component Libraries – Quality is more than zero bugs》**（inFusion 质量模型与 QDI 的完整英文描述、三个真实项目的分析结果）：<https://www.javacodegeeks.com/2012/08/jsf-component-libraries-quality-is-more.html>

### 13.4 Java 生态参照工具（架构规则层）

- ArchUnit（字节码导入 + Java DSL 规则）：<https://www.archunit.org>
- jQAssistant（图数据库 + Cypher 跨构件分析）
- Structure101（架构可视化与依赖规则）

> 这三者解决的是"架构规则"问题，与本方案第 12.9 节重叠；但它们**不覆盖**设计缺陷检测与质量模型聚合——自研工具的差异化应建立在这条分界线上。

---

## 14. 一页速查

~~~text
┌─ inFusion = 度量 → 检测策略 → 质量结论 的三段式推理引擎 ─────────┐
│                                                                    │
│  度量层(60+)  WMC TCC ATFD FDP LAA NDD HIT IF CBO CYCLO …        │
│       ↓ 检测策略（多度量布尔联合 + 阈值 + 严重度）                  │
│  缺陷层(24)   GodClass FeatureEnvy DataClass SAPBreaker           │
│               CyclicDeps UnstableDeps RefusedParentBequest …      │
│       ↓ 质量模型（设计属性 → 质量属性，带权重）                     │
│  质量层(4)    可理解性 可变更性 可重用性 可测试性                   │
│       ↓ 加权聚合                                                    │
│  QDI = Σ(次数×影响度)   归一化QDI = 1000 × 总QDI / LOC           │
└────────────────────────────────────────────────────────────────────┘

自研工具三条铁律：
  ① 解析/建模 与 度量 与 判定 三层解耦，语言无关的中间模型打底
  ② 规则与阈值全部外置、可审查；阈值默认自适应而非固定
  ③ 每个结论必须可下钻——给出触发它的实际度量值与判定过程
~~~

---

# 第二部分 · English

> Research scope: limited to inFusion and its directly related ecosystem (vendor, sister products, FAMIX foundation, academic papers, detection criteria).
> Goal: provide directly actionable, mechanism-level evidence and an implementation design for "building an in-house Java architecture analysis tool".
> Research date: 2026-12-11. All conclusions are tagged with an evidence strength (see Chapter 11).

---

## 1. Conclusion summary

The essence of inFusion is not "a metrics tool" but **a three-stage reasoning engine that translates metric values into design flaws and then translates design flaws into quality conclusions**. Its technical core consists of three pillars:

1. **The FAMIX intermediate model**: it first parses C/C++/Java source code into a language-agnostic object-oriented model (FAMIX); all metrics are computed on that model rather than on the syntax tree. This is the fundamental reason why it can support three languages at the same time and export MSE for external tools such as CodeCity to consume.
2. **Detection Strategy**: it formalises "good design principles" (such as DRY, LoD, SAP) as **metrics-based boolean decision rules**, so that "violating a principle" becomes automatically and quantitatively decidable. This is the core contribution of Marinescu's academic work, and also the fundamental divide between inFusion and "rule-list-style" tools such as PMD/SonarQube.
3. **Factor-Strategy quality model + QDI**: defects are classified by "design property" (Size&Complexity, Encapsulation, Coupling, Cohesion, Hierarchies), then mapped onto "quality attributes" (understandability, changeability, reusability, testability), and finally aggregated into a single scalar **QDI (Quality Deficit Index)** plus a version normalised by KLOC.

For an in-house tool, the most directly inheritable part is the **architectural layering** of the first two: parsing decoupled from metrics, metrics decoupled from decisions, decisions decoupled from aggregation. The part that most needs to be **avoided** is its publicly criticised aspect — thresholds come from empirical baselines rather than being project-adaptive, which makes the false-positive rate fluctuate wildly across projects (see the third-party evaluation data in Section 10.3).

---

## 2. Vendor, product lineage and product positioning

### 2.1 Vendor and team

inFusion is commercialised by **Intooitus Software** (<https://intooitus.com>), with **Radu Marinescu** and **Adrian Trifu** as the core authors — both are core scholars in the field of software metrics and design quality research (Trifu's KIT doctoral dissertation used inFusion-like tools as its experimental vehicle). Radu Marinescu is later associated with **Archiware** (<https://www.archiware.com/blog/>), whose technical blog covers inFusion and its successor product line (P5 / Pure).

The same company has another product line **completely unrelated to code analysis**: **ImFusion Suite** (a medical imaging SDK, documented at <https://docs.imfusion.com>). Chinese technical blogs often paste this medical imaging SDK's public-demos repository together with the "ImFusion SDK" wording when introducing inFusion; this is **information crosstalk**, not an inFusion SDK. If an in-house tool needs embedding capabilities, do not expect a public "inFusion SDK" to exist.

### 2.2 Product matrix

| Product | Positioning | Key capabilities |
|---|---|---|
| **inFusion** | Full-scale architecture and design quality assessment | 60+ metrics, detection of 24 classes of design flaw, the metrics pyramid, polymetric views, subsystem-level architecture analysis, CodeCity MSE export, defect→refactoring recommendations |
| **inCode (Helium)** | Lightweight, developer-oriented | 50+ metrics, 10+ anti-pattern detections, three metrics-driven visualisations (Package Map / Inheritance Map / Class Map), deep Java-side and Eclipse IDE integration |
| **inFamix** | Headless command-line front-end | <code>inFamix -lang (cpp|java|c) -path &lt;project&gt; -mse &lt;out.mse&gt;</code>, responsible only for "source code → FAMIX model (MSE serialisation)" |

### 2.3 Official positioning statement (verbatim quote)

> "inFusion puts you in full control of **architecture and design quality**."
>
> "Instead of swamping the user with endless and unscalable lists of metrics, inFusion aggregates metrics, visualizations and other static analysis techniques, to produce **intuitive insights, semantics-rich interpretations and matching refactoring recommendations**, which identify and address **inadequate underlying design decisions**."

Two keywords deserve to be taken apart:

- **metrics-based, not metrics-centered** (the official title verbatim): the tool uses metrics as the **decision criterion**, but delivers **design conclusions**. This determines that the product's main interface is not a table of indicators but a defect view + a quality view.
- Covers **C / C++ / Java**, supports both object-oriented and procedural styles, and claims to handle systems at the **million-line** scale.

---

## 3. Core conceptual model: five ascending layers

All of inFusion's value proposition rests on a strict layered semantic chain. This chain is the part an in-house tool **must replicate exactly**.

~~~text
┌─ 质量属性 Quality Attributes ────────────────────────────────┐
│  可理解性 · 可变更性 · 可重用性 · 可测试性                      │
└───────────────┬──────────────────────────────────────────────┘
                │  映射（带权重）
┌───────────────▼──────────────────────────────────────────────┐
│  质量模型 Quality Model (Factor-Strategy)                     │
│  原则 Principles → 规则 Rules → 启发式 Heuristics              │
└───────────────┬──────────────────────────────────────────────┘
                │  检测策略 Detection Strategy
┌───────────────▼──────────────────────────────────────────────┐
│  设计缺陷 Design Flaw (24 类)                                  │
│  例：God Class / Feature Envy / SAP Breaker / Cyclic Deps      │
└───────────────┬──────────────────────────────────────────────┘
                │  度量阈值
┌───────────────▼──────────────────────────────────────────────┐
│  代码度量 Metrics (60+)                                        │
│  WMC · TCC · ATFD · FDP · LAA · NDD · HIT · IF · …              │
└───────────────┬──────────────────────────────────────────────┘
                │  建模
┌───────────────▼──────────────────────────────────────────────┐
│  FAMIX 中间模型（语言无关的 OO 模型）                            │
└───────────────────────────────────────────────────────────────┘
~~~

### 3.1 Semantics of each layer

**Metrics** — objective parameters derived directly from source code, for example LOC, a method's fan-in and fan-out, instability factor IF, number of abstract classes NOAC, number of classes NOC, the depth levels of function call chains. **Metrics themselves contain no judgement**, only facts.

**Design Flaw** — the "bad smells" corresponding to Fowler's *Refactoring* and Riel's *Object-Oriented Design Heuristics*. Each flaw is **a joint decision condition over a set of metrics**, for example God Class simultaneously requires "takes data from several unrelated classes" + "the sum of method cyclomatic complexity exceeds a threshold" + "cohesion below 1/3".

**Design Property** — the superordinate classification of flaws, an intermediate layer between "flaw" and "quality attribute". Chinese materials give 6 items: **size and complexity, encapsulation, coupling, cohesion, inheritance, testability**; other materials give 5 items (without Testing). The coexistence of both versions shows that this classification was adjusted during product evolution — an in-house implementation should make it a **configurable data-driven mapping rather than a hard-coded enumeration**.

**Quality Model** — focuses on "maintainability", decomposing quality into 4 quality attributes: **Understandability, Changeability, Reusability, Testability**. Note that inFusion explicitly discusses only **internal quality**, i.e. architecture and design quality, and does not involve external quality or process quality.

**QDI (Quality Deficit Index)** — see Chapter 8.

---

## 4. Factor-Strategy quality model and detection strategies

### 4.1 Definition of a Detection Strategy

The mechanism proposed by Marinescu in ICSM 2004 "Detection strategies: metrics-based rules for detecting design flaws", abstract quoted verbatim:

> "This work proposes a novel mechanism — called detection strategy — for formulating metrics-based rules that capture deviations from good design principles and heuristics, and defined such detection strategies for capturing around ten important flaws of object-oriented design found in the literature."

The complete structure of a "detection strategy" contains four elements:

| Element | Meaning | Example (God Class) |
|---|---|---|
| **Type of entity under analysis** | Class / method / package / module / subsystem | Class |
| **Metric preconditions** | The metrics taking part in the decision and their computation scope | WMC、TCC、ATFD、FDP |
| **Thresholds and combination logic** | The threshold of each metric + boolean combination (AND / OR / NOT) | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 |
| **Severity** | Degree of violation → impact | See Section 8.3 |

### 4.2 Why a "strategy" rather than a "rule"

Traditional tools (PMD, Checkstyle) write **single-metric threshold rules**: raise an alarm when LOC > 1000. The problem with this formulation is that multi-metric semantics are discarded and thresholds lack justification. The three improvements of the detection strategy:

1. Only a **multi-metric conjunction** expresses one design semantic (low cohesion ≠ god class; "accesses much external data" + "high complexity" must hold at the same time).
2. **Thresholds have a provenance**: the FEW = 5 and VERY_HIGH = 47 given by Lanza & Marinescu in *Object-Oriented Metrics in Practice* (Springer, 2006) come from statistical distributions over a large number of open-source projects, not from guesswork.
3. **Severity becomes continuous**: distinguishing "just over the line" from "grossly over the line" is the precondition for QDI being able to become a scalar.

### 4.3 Relationship with the Factor-Strategy model

Marinescu & Ratiu proposed in WCRE 2004 "Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model":

> "the novel Factor-Strategy model ... relates explicitly the quality of a design to its conformance with a set of essential principles, rules and heuristics. This model is based on a novel mechanism, called detection strategy, that raises the abstraction level in dealing with metrics."

Meaning of the names: **Factor** = quality factor (principle/rule/heuristic, such as DRY, LoD, SAP, single responsibility); **Strategy** = detection strategy (translating a Factor into a decidable condition). The bridge between the two is exactly the detection strategy.

### 4.4 Factor list (decidable design principles)

The rule base of an in-house tool should be organised as "Factor → Detection Strategy" rather than "Flaw → threshold". The Factors identifiable in the inFusion system, and their corresponding defects:

| Factor (principle) | Meaning | Corresponding defects |
|---|---|---|
| DRY (don't repeat yourself) | Uniqueness | Significant Internal / External / Sibling Duplication |
| LoD (Law of Demeter) | Minimal coupling, encapsulation boundary | Feature Envy、Message Chains、Intensive Coupling |
| SRP (single responsibility) | One abstraction, one responsibility | God Class、God Module、Schizophrenic Class / Module、Blob Class / Module |
| Encapsulation | Data and operations encapsulated together | Data Class、Data Module、Refused Parent Bequest、Underutilized Interface |
| SAP (stable abstraction principle) | Abstractness matches stability | SAP Breaker |
| SDP (stable dependency principle) | Dependencies flow towards the stable side | Unstable Dependencies |
| Acyclic | The dependency graph is acyclic | Cyclic Dependencies |
| High Cohesion / Low Coupling | High cohesion, low coupling | Feature Envy、Intensive Coupling、God Class |
| Proper Inheritance | Sensible inheritance relationships | Distorted Hierarchy、Tradition Breaker、Refused Parent Bequest |

---

## 5. Complete list of the 24 classes of design flaw

The following list and its numbering come from a third-party complete transcription of the inFusion product help documentation (inFusion Hydrogen, Version 1.8.0). All 24 entries correspond one to one, and they are the asset of **highest direct implementation value** in this research.

| # | Defect name | Level | Chinese name | Core criterion (implementable form) |
|---|---|---|---|---|
| 1 | Blob Class | Class | Bloated class | Large size + high cyclomatic complexity + deep nesting; usually several hundred LOC or more |
| 2 | Blob Module | Module | Bloated module | Same as Blob Class, but long parameter lists are normal in procedural languages, so the criterion differs slightly |
| 3 | Cyclic Dependencies | Subsystem/Package | Cyclic dependency | Find cycles on the dependency graph (Tarjan SCC / Johnson cycle enumeration) |
| 4 | Data Class | Class | Data class | Lightweight class + many getters/setters or public attributes + low complexity + frequently referenced |
| 5 | Data Clumps | Method | Data clump | The same group of parameters (3~4) recurs in many method signatures |
| 6 | Data Module | Module | Data module | Exposes too much data + implements too little itself + too low complexity |
| 7 | Distorted Hierarchy | Class | Distorted hierarchy | Inheritance too narrow/too deep (research points out that the human brain struggles to remember >6 levels) + overly fine layering |
| 8 | Feature Envy | Method | Feature envy | ATFD high ∧ LAA/LDA < 1/3 ∧ FDP few |
| 9 | God Class | Class | God class | CPFD many ∧ WOC > 65 ∧ TCC < 1/3 |
| 10 | God Module | Module | God module | Same as God Class (module granularity) |
| 11 | Intensive Coupling | Method | Intensive coupling | The method calls a large number of external methods, and those external methods concentrate in a few classes |
| 12 | Message Chains | Method | Message chain | The method consecutively accesses the data access interfaces (getter chains) of several classes |
| 13 | Refused Parent Bequest | Class | Refused parent bequest | The subclass does not use the members/methods provided by the parent class |
| 14 | SAP Breaker | Package/Class | Breaks the stable abstraction principle | The relation between abstractness A and stability I violates the main sequence |
| 15 | Schizophrenic Class | Class | Schizophrenic class | Low cohesion ∧ defines many interfaces ∧ used by different clients |
| 16 | Schizophrenic Module | Module | Schizophrenic module | Same as above (module granularity) |
| 17 | Shotgun Surgery | Method | Shotgun surgery | The "bottleneck method": high complexity + references many external methods + is called by many methods |
| 18 | Significant External Duplication | Package/System | Significant external duplication | Duplicated fragments across packages/modules |
| 19 | Significant Internal Duplication | Class/Module | Significant internal duplication | High duplication among the methods inside a class/module |
| 20 | Significant Sibling Duplication | Inheritance hierarchy | Significant sibling duplication | High duplication between sibling classes of the same inheritance hierarchy |
| 21 | Tradition Breaker | Class | Tradition breaker | The subclass overrides a parent method, or uses non-public inheritance |
| 22 | Underutilized Interface | Module | Underutilised interface | The interface/global functions are exposed outward but largely unused by other modules |
| 23 | Unnecessary Coupling | File | Unnecessary coupling | A dependency is introduced but not actually used (in the C++ case: unnecessary header files) |
| 24 | Unstable Dependencies | Subsystem | Unstable dependency | IF_A < IF_B, but A depends on B (the dependency flows towards the more unstable side) |

### 5.1 Organisation by level (the key point for implementation)

inFusion's defect view is presented **grouped by entity level**, which has direct reference value for the report structure of an in-house tool:

~~~text
子系统级 (Subsystem)   → Cyclic Dependencies, Unstable Dependencies, SAP Breakers
文件级   (File)        → Unnecessary Coupling
类级     (Class)       → God Class, Data Class, Blob Class, Schizophrenic Class,
                         Refused Parent Bequest, Tradition Breaker, Distorted Hierarchy
模块级   (Module)      → God Module, Data Module, Blob Module, Schizophrenic Module,
                         Underutilized Interface, Significant Sibling Duplication
方法级   (Function)    → Feature Envy, Data Clumps, Message Chains, Intensive Coupling,
                         Shotgun Surgery, Blob Operation,
                         Significant Internal / External Duplication
~~~

> Note: Underutilized Interface and Unnecessary Coupling mainly target C/C++ in the original documentation (global functions are exposed by default, header file inclusion); their Java equivalents are "an interface is exposed but no implementation uses it" and "an unused import". This is where an in-house Java tool **must redefine the semantics** — copying the C rules verbatim would produce a flood of false positives.

---

## 6. Precise forms of the key detection criteria

The following formulas come from Lanza & Marinescu's *Object-Oriented Metrics in Practice* and from a transcription of the inFusion help documentation; they are directly encodable.

### 6.1 God Class

The inFusion help documentation (v1.8.0) version:

| Metric | Meaning | Threshold |
|---|---|---|
| **CPFD** (Capsules Providing Foreign Data) | Obtains data from several **unrelated** classes (modules) | Several |
| **WOC** (Weighted Operation Count) | The sum of the cyclomatic complexity of all methods in the class | **> 65** |
| **TCC** (Tight Capsule Cohesion) | Number of directly related method pairs / total number of possible method pairs | **< 1/3** |

Only when all three hold **simultaneously** is it judged a god class.

The classic equivalent form of Lanza & Marinescu (adopted by both iPlasma and inFusion):

~~~text
GodClass(C) ⟺ WMC ≥ VERY_HIGH (47)
             ∧ ATFD > FEW (5)
             ∧ TCC < 1/3
~~~

> Two sets of thresholds coexisting (WOC>65 vs WMC≥47) shows that the vendor performed self-calibration. **An in-house implementation should externalise all thresholds as configuration items**, and provide two defaults: an "academic baseline" and a "project-adaptive" one.

### 6.2 Feature Envy

~~~text
FeatureEnvy(m) ⟺ FDP ≤ FEW (5)
               ∧ ATFD > FEW (5)
               ∧ LAA < 1/3
~~~

- **ATFD** (Access To Foreign Data): the number of **foreign attributes** accessed by the method (its own attributes excluded; different variants differ on whether "the same attribute accessed several times" is de-duplicated)
- **LAA / LDA** (Locality of Attribute Accesses / Locality of Data Accesses): the number of accesses to own attributes / the number of accesses to all attributes
- **FDP** (Foreign Data Providers): the number of **distinct classes** providing foreign data

The original text of Lanza & Marinescu emphasises: **the very same metric combination is applied with exactly the same rule in inFusion and in iPlasma** (threshold FEW=5).

### 6.3 Cohesion TCC / LCC

~~~text
TCC(C) = |{ (m1,m2) : m1 ≠ m2, m1 与 m2 直接相关 }| / |{ (m1,m2) : m1 ≠ m2 }|

直接相关 = 两个方法访问了共同的实例变量
LCC    = 直接相关 = 共享实例变量 或 相互调用方法
分母   = 可能的方法对总数 n(n-1)/2
~~~

> Source note on the formula: the LCOM series of Hitz & Montazeri gives this "graph-theoretic" cohesion definition; modern implementations (such as Qualimetrix's LCOM4) use **connected components** counting (LCOM4 = number of connected components, a value of 1 means high cohesion). Both scopes exist; an in-house tool should **support both and label the scope**, otherwise cross-tool comparison is meaningless.

### 6.4 Complexity and coupling

| Metric | Definition |
|---|---|
| **CYCLO** | 1 + the number of decision points (if / case / && / || / catch / loop / ternary) |
| **WMC** | The sum of CYCLO over all methods of a class |
| **CBO** | The number of other types/classes it is coupled to |
| **NOM / NOA / NOPUBM** | Number of methods / number of attributes / number of public methods |
| **LOC** | The sum of the code lines of all methods within a class |

### 6.5 Inheritance-related

| Metric | Definition | inFusion industry-standard range |
|---|---|---|
| **DIT** | The depth of the inheritance tree | — |
| **NDD** | The number of direct subclasses (Number of Direct Descendants) | **0.2 ~ 0.6** (average inheritance width) |
| **HIT** | The height of the inheritance tree (averaged over several trees) | **0.1 ~ 0.3** (average inheritance depth) |

The direction of NDD/HIT is explicitly stated: **use inheritance sparingly; when using it, control depth and width**.

### 6.6 The architectural trio (SAP / SDP / acyclicity)

~~~text
Ce(P) = 包 P 的出向依赖数（依赖别人）
Ca(P) = 包 P 的入向依赖数（被别人依赖）
IF(P) = Ce / (Ce + Ca)          // Instability Factor，不稳定因子
A(P)  = 抽象类型数 / 全部类型数   // Abstractness
D(P)  = |A(P) + IF(P) - 1|       // 距主序列的距离
~~~

- **SAP Breaker**: a stable package (low IF) should be abstract (high A), an unstable package should be concrete (low A). Violating the main sequence is reported.
- **Unstable Dependencies**: if package P depends on package Q and IF(P) < IF(Q) (the more stable P depends on the less stable Q), SDP is violated.
- **Cyclic Dependencies**: find cycles on the dependency graph at the **package/subsystem granularity**.

> The inFusion documentation words the Unstable Dependencies rule like this: "a subsystem whose value requires depending on a subsystem that is more stable than itself, **at least equally stable**, and violating this principle is an unstable dependency" — note "at least equally stable", i.e. IF(P) ≤ IF(Q) is a violation, while IF(P) < IF(Q) is a **strict violation**. The implementation must distinguish these two grades.

---

## 7. The metric system: Overview Pyramid

### 7.1 Structure

The Overview Pyramid (proposed by Lanza & Marinescu, built into inFusion) characterises a system from three angles: **size and complexity, coupling, inheritance**.

~~~text
                        NDD  (平均继承宽度)
                        HIT  (平均继承深度)
        ┌───────────────────────────────────┐
        │            NOP (包数)             │
        │  ┌─────────────────────────────┐  │
        │  │        NOC (类数)            │  │──→ NOM ──→ CALL (调用次数/扇入)
        │  │  ┌───────────────────────┐  │  │                 FOUT (被调类数/扇出)
        │  │  │    NOM (方法数)       │  │  │
        │  │  │  ┌─────────────────┐  │  │  │
        │  │  │  │   LOC (代码行)  │  │  │
        │  │  │  │   CYCLO (复杂度)│  │  │
        │  │  │  └─────────────────┘  │  │  │
        │  │  └───────────────────────┘  │  │
        │  └─────────────────────────────┘  │
        └───────────────────────────────────┘
~~~

### 7.2 The ratios on the steps (slope values)

| Position | Ratio | Meaning |
|---|---|---|
| Left of NOP | NOC / NOP | Average number of classes per package (**package granularity**) |
| Left of NOC | NOM / NOC | Average number of methods per class (**class granularity**) |
| Left of NOM | LOC / NOM | Average number of lines per method (**method granularity**) |
| Left of LOC | CYCLO / LOC | Average cyclomatic complexity per line |
| Right of NOM | CALL / NOM | **Coupling density** (coupling intensity) |
| Right of NOM | FOUT / NOM | **Coupling dispersion** (coupling dispersion) |

### 7.3 Important details of the counting scope

- **CALL** (Number of Operation Calls) = the number of method calls, **several calls to the same called method within the same method are counted only once**.
- **FOUT** (Number of Called Classes) = the number of called classes, **calling several methods of the same class within the same method is counted only once**.

These two "de-duplication" scopes directly determine the values of coupling density/dispersion, and **must be replicated exactly**, otherwise the numbers cannot be compared with inFusion's.

### 7.4 Colour semantics

- **Red**: on the high side (above the upper bound of the industry-standard range)
- **Blue**: on the low side (below the lower bound)
- **Green**: normal (inside the range)

The industry-standard ranges come from "statistics over a large number of open-source projects". Two confirmed ones: **NDD 0.2–0.6, HIT 0.1–0.3**.

### 7.5 How to read it

> "The numbers indicate the ratios; the colors indicate where the ratios fit into the industry-standard ranges (derived from numerous open source projects). Each ratio is either green (close to average range), blue (close to low range), or red (close to high range)."

The key point is that **both the red and blue ends carry meaning**: a low NDD is not good (insufficient level of abstraction), and a high NDD is not good either (the inheritance tree is too wide). This is the common mistake an in-house tool must avoid when presenting indicators — **one must not mark "the higher the worse" only**.

## 8. The QDI computation model

### 8.1 Definition and formula

~~~text
总 QDI     = Σ_over_flawTypes ( 缺陷数量 × 该类缺陷的影响度 )
归一化 QDI = 1000 × ( 总 QDI / 总代码行数 )
~~~

- The total QDI is **proportional to the size of the system**; the absolute value itself does not indicate good or bad.
- The normalised QDI is **the weighted average per thousand lines**, it is the metric that is **comparable across projects**, and **the smaller the better**.

### 8.2 A worked example (from a real report screenshot)

| Item | Value |
|---|---|
| Total lines of code (including comments and blanks) | 116,895 |
| Total QDI | 24,634 |
| Normalised QDI | 210.7 |
| Number of God Class occurrences | 11 |
| Impact of a single God Class | 340 |
| Overall impact of God Class | 11 × 340 = 3,740 |

Check: 1000 × 24634 / 116895 = 210.72 ✓

### 8.3 The nature of the impact

The three columns in the interface are: **defect category | number of occurrences | impact of a single defect | overall impact**.

Therefore the aggregation unit of QDI is "the total impact of a certain class of defect", and the impact encodes two things at once:

1. The **severity** of that defect instance (by how much it exceeds the threshold)
2. The **weight** of that defect type in the quality model

The inFusion mapping table is described as "viewable inside inFusion, and also findable in the relevant publications" — that is, **the weight table is exportable from the product**. An in-house tool must model the weight table **explicitly as a configuration file** (see Section 12.8).

### 8.4 Two pitfalls that must be noted

1. **The LOC scope**: inFusion's LOC **includes comments and blank lines** (the original documentation explicitly points out "it arguably should not be so, but for some reason inFusion does not compute it that way"). This is a known scope bias, which makes the normalised QDI too small. An in-house tool should **output two denominators: LOC (including comments and blanks) and NLOC (effective code lines)**, and give the QDI for each.
2. **QDI is a scalar**: it compresses 24 defects of different semantics and different severity into one number, so it **is only suitable for trend tracking, not for locating problems**. The product interface therefore presents QDI side by side with the defect view, rather than letting QDI carry the interaction on its own.

---

## 9. The visualisation system

inFusion's visualisations fall into two categories, both of which are directly relevant to the design of an in-house tool's deliverables.

### 9.1 Polymetric views

A **multi-dimensional mapping + layout** method originating from the CodeCrawler / CodeCity school: entities are placed as nodes on a plane, with **several visual channels** — node size, colour, position — each encoding a different metric.

Available metrics (inFamix/FAMIX level, confirmed list):

- Class level: LOC, NOA (number of attributes), NOM (number of methods), NOPUBM (number of public methods), WMC, CBO
- Class-level ratios: LOC/NOM (average method length), WMC/LOC (average complexity per line)
- Package level: NOC (classes including those in sub-packages)

Reference implementation: <https://github.com/softvis/class-polymetrics> (a D3.js implementation, with an MSE parser grammar mse/mse.pegjs, generated by PEG.js).

### 9.2 CodeCity interoperability

inFusion has a built-in function to export MSE (Model Serialization Format), exporting the FAMIX model in a form consumable by CodeCity. This is **the direct benefit of FAMIX serving as an intermediate model**: any FAMIX-based downstream tool (CodeCity, polymetric views, external metric scripts) can reuse the same analysis result.

> The lesson for an in-house tool: **the analysis result should have a standard serialisation format decoupled from the tool's internal model**, so that visualisation, reporting, CI integration and third-party extensions all consume the same artefact instead of each recomputing it.

### 9.3 The three metric views of inCode (reference for the lightweight product form)

- **Package Map**: the distribution of classes within packages
- **Inheritance Map**: the class inheritance hierarchy
- **Class Map**: the internal structure of a class and its interactions with other classes

---

## 10. Reverse inference of inFusion's own implementation mechanism

> This chapter is an **inference** based on public material, with the strength of the evidence of each item marked.

### 10.1 The analysis pipeline (inference, high confidence)

~~~text
源码树
  │  ① 语言前端：Java→JDT AST；C/C++→各自解析器
  ▼
AST / 语法树
  │  ② 语义消解：类型绑定、继承解析、调用点绑定
  ▼
FAMIX 模型（Type/Class/Method/Field/Attribute/Package
  │         + Access/Call/Refer/Inheritance 关联）
  │  ③ 度量引擎：60+ 度量，基于模型计算（不基于语法树）
  ▼
度量库（每实体每度量的数值）
  │  ④ 检测策略引擎：多度量布尔判定 + 阈值
  ▼
设计缺陷实例（含严重度）
  │  ⑤ 质量模型映射：缺陷 → 设计属性 → 质量属性（带权重）
  ▼
QDI（总量 + 归一化） + 缺陷视图 + 度量金字塔 + 多态视图
~~~

**Evidence**:

- The FAMIX step is directly confirmed by the CLI of inFamix (-lang / -path / -mse) and by the FAMIX/MSE ecosystem.
- "Metrics are computed on the model rather than on the syntax tree" is directly deduced from the design purpose of FAMIX being a language-agnostic model.
- The detection strategy and quality model steps are directly confirmed by the ICSM 2004 / WCRE 2004 papers and by the product's marketing text.

### 10.2 The FAMIX meta-model (confirmed structure)

FAMIX comes from the MOOSE reverse-engineering environment of the SCG lab at the University of Bern, and is a **language-agnostic object-oriented meta-model**.

Core entities:

- FAMIXType / FAMIXClass
- FAMIXBehaviouralEntity (base class), FAMIXMethod, FAMIXAttribute (fields)
- FAMIXStructuralEntity (base class)
- namespaces / packages

Core associations (from the explicit definitions in the MOOSE query documentation):

- FAMIXAttribute.parentType ← the type declaring the attribute (**containment** relation)
- FAMIXAccess.accessor (**source**: the behavioural entity initiating the access) → FAMIXAccess.variable (**target**: the accessed variable)
- FAMIXAccess is reachable bidirectionally from both sides, FAMIXBehaviouralEntity.accesses and FAMIXStructuralEntity.incomingAccesses

> This source / target / container triple semantics is the basis of the FAMIX query language. If an in-house tool adopts a similar lightweight intermediate model, it **must explicitly distinguish the three kinds of edges "access" (Access), "call" (Call) and "reference" (Refer)** — because ATFD / FDP / LAA / TCC / FANIN / FANOUT all depend on that distinction. This is the place in the whole implementation that is easiest to get wrong and hardest to repair afterwards.

### 10.3 The problems exposed by third-party evaluation (confirmed)

The paper "On the evaluation of code smells and detection tools" (JSERD) compares the behaviour of **inFusion, JDeodorant, PMD and JSpIRIT** on God Class, God Method and Feature Envy:

> "On MobileMedia, for instance, the average recall varies from **0 to 58%** and the average precision from **0 to 100%**, while for Health Watcher the variations are 0 to 100% and 0 to 85%, respectively. The overall agreement between tools varies from 83 to 98%."

**This is the most important negative piece of evidence in this research**: even for a commercially available tool backed by academic work, metrics-based rules with fixed thresholds exhibit precision/recall swinging from 0 to 100% across different projects.

Root cause analysis (inference, high confidence):

1. The thresholds come from **cross-project statistical baselines**, and are unrelated to the domain, size or style of the project under analysis.
2. Concepts such as "god class" **have no single ground truth** — the decision rules of different tools are inherently different; the 83~98% agreement between tools is high only in the sense of "not wildly different".
3. The **absolute value of QDI is therefore not comparable across projects** (only the vertical trend within the same project is reliable).

**The countermeasures of an in-house tool must be implemented at the architectural level** (see Section 12.10 "Threshold baseline engineering").

---

## 11. Evidence strength and known blind spots

| Conclusion | Evidence strength | Explanation |
|---|---|---|
| The names, numbering and level attribution of the 24 classes of design flaw | **High** | Three independent Chinese transcriptions corroborate each other, and they state the source is the inFusion help documentation v1.8.0 |
| The God Class criterion (WOC>65 ∧ TCC<1/3 ∧ CPFD) | **High** | Help documentation transcription + bidirectional confirmation by the Lanza&Marinescu classic form |
| The Feature Envy criterion (FDP≤5 ∧ ATFD>5 ∧ LAA<1/3) | **High** | Help documentation transcription + an independent technical blog stating explicitly that "iPlasma and inFusion adopt the above rule" |
| The IF formula of Unstable Dependencies | **High** | The help documentation states in so many words IF = Ce / (Ce + Ca) |
| The QDI formula and the 210.7 worked example | **High** | Two independent sources give the same worked example and the numbers are self-consistent |
| The structure of the metrics pyramid and the CALL/FOUT de-duplication scope | **High** | Two independent sources agree |
| NDD 0.2–0.6, HIT 0.1–0.3 | **High** | Two independent sources agree |
| 4 quality attributes, 5 or 6 design properties | **Medium** | The sources disagree on 5 vs 6 items |
| The **specific numeric thresholds** of each defect (Blob, Data Class, Refused Parent Bequest, Shotgun Surgery, the Duplication series, etc.) | **Low** | In the original help documentation these thresholds are given as **screenshot images**, so the mirror sites cannot extract text |
| The **weight table** of defect → design property → quality attribute and the internal formula of impact | **Low** | Explicitly kept inside the commercial product, never published |
| inFusion's internal implementation (module division, language front-end selection, whether JDT is used) | **Inference** | Inferred from the FAMIX ecosystem and industry practice |

**Action recommendation for the in-house team**: the "low" and "inference" items above are precisely the **differentiation opportunity** of an in-house tool versus the commercial product — making this table public, transparent and configurable is itself product value.

## 12. The in-house Java architecture analysis tool: detailed implementation plan

### 12.1 Positioning and differentiation

Do not build "another PMD", and do not try to replicate inFusion's UI 1:1. The recommended positioning:

> **A Java-oriented design quality analysis engine with architecture as its main thread**:
>
> 1. Inherit inFusion's **three-stage reasoning architecture** (metrics → detection strategies → quality conclusions), but
> 2. Make the thresholds **adaptive** (project baseline + quantiles + learnable) rather than fixed empirical values;
> 3. Make the detection rules **externalisable, auditable and customisable by the team** (YAML/DSL);
> 4. Make the architectural layer (module/package graph, layering rules, architecture conformance) a first-class citizen rather than a subsidiary view;
> 5. The conclusions **must be drill-down**: every defect gives the concrete metric values that triggered it and the threshold decision process.

### 12.2 Overall architecture (layering + one-way data flow)

~~~text
┌──────────────────────────────────────────────────────────────────┐
│ L7  交付层   CLI · Maven/Gradle 插件 · CI 门禁 · HTML/JSON 报告   │
├──────────────────────────────────────────────────────────────────┤
│ L6  呈现层   度量金字塔 · 架构依赖图 · 多态视图 · 缺陷下钻面板    │
├──────────────────────────────────────────────────────────────────┤
│ L5  聚合层   质量模型映射 · 权重表 · QDI(总量/归一化) · 趋势基线  │
├──────────────────────────────────────────────────────────────────┤
│ L4  判定层   检测策略引擎（阈值求值 · 布尔组合 · 严重度分级）    │
│               规则库（外置 YAML · 版本化 · 可审查）               │
├──────────────────────────────────────────────────────────────────┤
│ L3  度量层   度量计算器（60+）· 缓存 · 增量重算                 │
├──────────────────────────────────────────────────────────────────┤
│ L2  模型层   FAMIX 风格中间模型（语言无关）· 索引 · 图结构       │
├──────────────────────────────────────────────────────────────────┤
│ L1  解析层   源码解析（JavaParser/JDT）· 符号消解 · 字节码补充   │
└──────────────────────────────────────────────────────────────────┘
~~~

**Key design constraints (each one comes directly from inFusion's experience):**

| Constraint | Reason |
|---|---|
| L1 is only responsible for "building the model" and **makes no decision at all** | Switching the front-end (JavaParser→JDT) does not affect the upper layers; multiple languages can reuse L2–L6 |
| The L2 model must be **language-agnostic** (no concrete types such as JavaClass appear) | This is the foundation of inFusion's support for C/C++/Java, and also the precondition for supporting Kotlin/Scala in future |
| L2 must distinguish the **four kinds of edges ACCESS / CALL / REFER / INHERIT** | ATFD/FDP/LAA/TCC/FANIN/FANOUT all depend on this distinction (Section 10.2) |
| L3 depends only on the **interface** of L2, not on the concrete implementation | Test doubles can be used; metrics can be unit-tested |
| L4 rules **must not be hard-coded in the code**, they must be externalised | Thresholds must be adjustable per project, reviewable in code review, and evolvable |
| The L5 weight table is **explicitly configured**, not hard-coded | inFusion hides the weights inside the product, which is its unauditable aspect |
| L2–L6 all consume the same model snapshot **read-only** | It allows reuse across several analyses and avoids repeated parsing |

### 12.3 The core data model (L2)

~~~java
package io.archanalyzer.model;

/** 语言无关的模型根。 */
public final class SystemModel {
    private final String name;
    private final List<TypeNode> types;
    private final List<PackageNode> packages;
    private final List<Relation> relations;   // 统一存放四类边
    private final Index index;                // 按 FQN / 简单名 / 关系类型的索引

    public Optional<TypeNode> typeByFqn(String fqn);
    public List<TypeNode> types();
    public List<Relation> relationsFrom(ModelEntity e, RelationKind kind);
    public List<PackageNode> packages();
}

/** 语言无关的模型实体。 */
public sealed interface ModelEntity
        permits TypeNode, PackageNode, BehaviouralNode, StructuralNode {
    String fqn();
    String simpleName();
    PackageNode owningPackage();
    String sourceFile();
    int startLine();
    int endLine();
}

/** 类型：类、接口、枚举、注解、记录。 */
public final class TypeNode implements ModelEntity {
    private final String fqn;
    private final TypeKind kind;        // CLASS, INTERFACE, ENUM, ANNOTATION, RECORD
    private final boolean isAbstract;
    private final List<BehaviouralNode> members = new ArrayList<>();
    private final List<StructuralNode> fields = new ArrayList<>();
    private final List<TypeNode> superTypes = new ArrayList<>();
    private final List<TypeNode> subTypes   = new ArrayList<>();
    private final PackageNode owner;
}

/** 行为实体：方法、构造器。 */
public final class BehaviouralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final int cyclomaticComplexity;
    private final int loc, nloc;
    private final Set<String> accessesOwnFields     = new HashSet<>();
    private final Set<String> accessesForeignFields = new HashSet<>();
    private final Set<String> calledMethods = new HashSet<>();
    private final Set<String> calledTypes   = new HashSet<>();
    private final List<String> parameterTypes;
}

/** 结构实体：字段、属性。 */
public final class StructuralNode implements ModelEntity {
    private final String fqn;
    private final TypeNode owner;
    private final String name;
    private final boolean isStatic;
    private final Set<String> accessors = new HashSet<>();   // 哪些方法访问了它
}

/** 包节点（架构层的载体）。 */
public final class PackageNode implements ModelEntity {
    private final String fqn;
    private final PackageNode parent;
    private final List<PackageNode> children = new ArrayList<>();
    private final List<TypeNode> directTypes = new ArrayList<>();
    private final Map<PackageNode, Set<PackageNode>> outgoing = new HashMap<>();
    private final Map<PackageNode, Set<PackageNode>> incoming = new HashMap<>();
}

/** 关系边：四类必须严格分开。 */
public enum RelationKind { ACCESS, CALL, REFER, INHERIT }

public record Relation(RelationKind kind, ModelEntity source, ModelEntity target) { }
~~~

> **The choice of granularity for architecture analysis** is the most critical product decision of this tool. It is recommended to support **two levels of view**:
>
> - **Package view**: Java packages (derived from the source directories)
> - **Module view**: Maven/Gradle modules (derived from the build files), modelled as **first-class concepts**
>
> Cross-module dependencies are where the real architecture battleground lies; analysing by package alone would miss the real boundary erosion.

### 12.4 Implementation of the L1 parsing layer

**Comparison of technology choices:**

| Option | Advantages | Disadvantages | Recommendation |
|---|---|---|---|
| **JavaParser** (javaparser-core + symbol-solver) | Pure Java, no OSGi, modern API, simple Maven coordinates | Occasional deviations in edge cases of generics/complex type binding | ✅ **Default recommendation** |
| **Eclipse JDT** (org.eclipse.jdt.core) | Most authoritative Java semantics, consistent with the IDE | Heavy OSGi dependency, cumbersome to configure on the command line | Use as an **optional back-end** (--backend=jdt) to validate JavaParser deviations |
| **ClassGraph** (bytecode) | Extremely fast, no source needed, extremely accurate dependency relations | Cannot obtain method bodies, so TCC/ATFD/LAA cannot be computed | Use as a **supplementary/validation source for the dependency graph** |
| **ASM** | Fastest, zero dependencies | Bytecode only | Only if extreme performance scenarios require it |

**The recommended hybrid strategy (the most robust in engineering terms):**

~~~text
源码 (JavaParser + SymbolSolver)
   │  → 类型、继承、成员、方法体、AST
   ▼
FAMIX 模型 ── 度量 / 设计缺陷
   ▲
   │  （可选）字节码 (ClassGraph)
   └─→ 依赖关系交叉校验（发现源码未见的动态引用/反射）
~~~

**Key implementation points of the parser:**

~~~java
public interface SourceFrontend {
    SystemModel parse(ParseRequest request);
}

public record ParseRequest(
    List<Path> sourceRoots,
    List<Path> classpath,
    Path moduleDescriptor,     // pom.xml / build.gradle，用于模块视图
    Set<String> excludes,
    int maxProblems
) { }

public final class JavaParserFrontend implements SourceFrontend {

    private final SymbolSolver solver;

    public JavaParserFrontend(JavaSymbolSolverConfig config) {
        this.solver = SymbolSolver.newInstance(config);
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        ParserConfiguration cfg = new ParserConfiguration()
                .setSymbolResolver(solver)
                .setLanguageLevel(LanguageLevel.JAVA_21)
                .setAttributeComments(false);

        SourceRoot root = new SourceRoot(cfg);
        request.sourceRoots().forEach(root::add);
        ParseResult<CompilationUnit> result = root.parse();

        // 收集编译错误但继续处理——架构分析不应因个别文件编译不过而全盘失败
        result.getProblems().stream()
              .filter(p -> p.getSeverity() == ERROR)
              .limit(50)
              .forEach(p -> log.warn("parse problem: {}", p.getMessage()));

        ModelBuilder builder = new ModelBuilder();
        result.getResult().orElseThrow().forEach(cu -> builder.visit(cu));
        return builder.build();
    }
}
~~~

**The key responsibilities of ModelBuilder** (translating the AST into the L2 model, the stage where errors are most easily made):

~~~java
final class ModelBuilder {
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final List<Relation> relations = new ArrayList<>();

    SystemModel build() {
        // 1. 第一遍：建类型骨架（保证父类/接口先于子类存在）
        // 2. 第二遍：建成员（方法/字段）
        // 3. 第三遍：解析关系（继承/调用/访问/引用）
        //    —— 必须独立成第三遍，否则前向引用会丢失
    }
}
~~~

**The concrete rules for relation extraction (these directly decide whether all subsequent metrics are correct):**

~~~java
// ACCESS 边：区分"访问自身字段"与"访问外部字段"
// —— 这是 ATFD / LAA / TCC 正确性的根源
if (fieldAccess.getScope() instanceof ThisExpr
        || isFieldOfEnclosingClass(fieldAccess, currentType)) {
    method.accessesOwnFields().add(fieldName);
} else {
    method.accessesForeignFields().add(fieldName);
    relations.add(new Relation(ACCESS, method, fieldNode));
}

// CALL 边：绑定到被调方法所在类型
Optional<ResolvedMethodDeclaration> target = methodCall.resolve();
if (target.isPresent()) {
    String targetFqn = target.get().getQualifiedName();
    method.calledMethods().add(targetFqn);
    method.calledTypes().add(enclosingTypeOf(targetFqn));
    relations.add(new Relation(CALL, method, behaviourNodeOf(targetFqn)));
} else {
    // 无法解析（动态分发/反射/缺依赖）→ 记入 unresolved 集合，
    // 不要静默丢弃：这是"解析完整度"的重要指标，应在报告中披露
    unresolvedCalls.add(methodCall.getNameAsString());
}

// INHERIT 边
for (ClassOrInterfaceType t : classDecl.getExtendedTypes()) {
    types.get(fqnOf(t)).ifPresent(p ->
        relations.add(new Relation(INHERIT, currentType, p)));
}
~~~

> **A "parse completeness" metric must be established**: parse success rate = number of bound calls / total call sites, the list of unresolved types, the ignored packages. inFusion does not expose this dimension publicly, but it is the key to establishing trust for an in-house tool — users need to know how complete the model the conclusions are based on.

### 12.5 Implementation of the L3 metrics layer

~~~java
public interface MetricCalculator<E extends ModelEntity, T extends Number> {
    String id();                 // "ATFD", "TCC", "WMC" ...
    MetricScope scope();         // CLASS, METHOD, PACKAGE, MODULE, SYSTEM
    T compute(E entity, MetricContext ctx);
}

/** 一次性索引，避免 O(n^2)。 */
public final class MetricContext {
    private final Map<ModelEntity, Map<String, Number>> cache = new IdentityHashMap<>();
    private final Map<String, List<TypeNode>> bySimpleName;
    private final Map<TypeNode, List<BehaviouralNode>> methodsByType;
    private final Map<TypeNode, List<StructuralNode>> fieldsByType;
    private final Map<TypeNode, TypeNode> superTypeOf;      // 传递闭包
    private final Map<TypeNode, List<TypeNode>> directSubTypes;

    public <E extends ModelEntity, T extends Number> T cached(
            E e, String metricId, Supplier<T> supplier) {
        return (T) cache.computeIfAbsent(e, k -> new HashMap<>())
                        .computeIfAbsent(metricId, id -> supplier.get());
    }
}

/** TCC：直接相关方法对数 / 可能方法对数。直接相关 = 共享实例变量。 */
public final class TccCalculator implements MetricCalculator<TypeNode, Double> {
    @Override public String id() { return "TCC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }

    @Override
    public Double compute(TypeNode type, MetricContext ctx) {
        List<BehaviouralNode> methods = instanceMethods(type);  // 排除 static/构造器
        int n = methods.size();
        if (n < 2) return 1.0;                       // 约定：不足2个方法视为完全内聚
        int related = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (!Collections.disjoint(
                        methods.get(i).accessesOwnFields(),
                        methods.get(j).accessesOwnFields())) {
                    related++;
                }
            }
        }
        return (double) related / (n * (n - 1) / 2);
    }
}

/** ATFD：访问的外部属性个数。 */
public final class AtfdCalculator implements MetricCalculator<BehaviouralNode, Integer> {
    @Override public String id() { return "ATFD"; }
    @Override public MetricScope scope() { return MetricScope.METHOD; }

    @Override
    public Integer compute(BehaviouralNode method, MetricContext ctx) {
        Set<String> foreign = method.accessesForeignFields();
        // 口径必须与规则库配置保持一致，见 12.10 节
        return foreign.size();
    }
}

/** WMC：类中所有方法 CYCLO 之和。 */
public final class WmcCalculator implements MetricCalculator<TypeNode, Integer> {
    @Override public String id() { return "WMC"; }
    @Override public MetricScope scope() { return MetricScope.CLASS; }
    @Override public Integer compute(TypeNode type, MetricContext ctx) {
        return type.members().stream()
                   .mapToInt(BehaviouralNode::cyclomaticComplexity)
                   .sum();
    }
}

/** IF（不稳定因子）= Ce / (Ca + Ce)。 */
public final class InstabilityCalculator
        implements MetricCalculator<PackageNode, Double> {
    @Override public String id() { return "IF"; }
    @Override public MetricScope scope() { return MetricScope.PACKAGE; }

    @Override
    public Double compute(PackageNode pkg, MetricContext ctx) {
        int ce = pkg.outgoing().size();     // 出向依赖
        int ca = pkg.incoming().size();     // 入向依赖
        int total = ca + ce;
        return total == 0 ? 0.0 : (double) ce / total;
    }
}
~~~

**The computation of CYCLO** (it must be made clear which decision points are counted — this directly affects every decision that depends on CYCLO):

~~~java
public final class CyclomaticComplexityVisitor extends VoidVisitorAdapter<Void> {

    private int complexity = 1;   // 基线 1

    @Override public void visit(IfStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForEachStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(WhileStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(DoStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(SwitchStmt n, Void arg) {
        complexity += n.getEntries().size();     // 注意：fall-through 场景的口径
        super.visit(n, arg);
    }
    @Override public void visit(ConditionalExpr n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(BinaryExpr n, Void arg) {
        if (n.getOperator() == BinaryExpr.Operator.AND
         || n.getOperator() == BinaryExpr.Operator.OR) {
            complexity++;                          // 短路运算符各计一次
        }
        super.visit(n, arg);
    }
    @Override public void visit(CatchClause n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(TryStmt n, Void arg) { complexity++; super.visit(n, arg); }
}
~~~

**The metrics pyramid ratios**: not computed separately, but derived directly from the atomic metrics, guaranteeing consistency.

~~~java
public final class PyramidMetrics {
    public static final double classesPerPackage(long nop, long noc) {
        return nop == 0 ? 0 : (double) noc / nop;
    }
    public static final double methodsPerClass(long noc, long nom) {
        return noc == 0 ? 0 : (double) nom / noc;
    }
    public static final double locPerMethod(long nom, long loc) {
        return nom == 0 ? 0 : (double) loc / nom;
    }
    public static final double complexityDensity(long loc, long cyclo) {
        return loc == 0 ? 0 : (double) cyclo / loc;
    }
    public static final double couplingIntensity(long nom, long call) {
        return nom == 0 ? 0 : (double) call / nom;
    }
    public static final double couplingDispersion(long nom, long fout) {
        return nom == 0 ? 0 : (double) fout / nom;
    }
}
~~~

> **The de-duplication scope of CALL / FOUT must replicate inFusion**: CALL = several calls to the same called method within one method are counted only once; FOUT = calling several methods of the same class within one method is counted only once. Therefore CALL/FOUT should be aggregated and de-duplicated at the **method level** first and only then summed upwards — the number of call sites must not be accumulated directly.

### 12.6 Implementation of the L4 detection strategy engine (the core differentiation module)

**Design goal: the rules are entirely external, reviewable and tunable; the engine only evaluates.**

**Rule file format (YAML):**

~~~yaml
version: 1
strategy: god-class
flawId: GOD_CLASS
name: 上帝类
scope: CLASS
designProperties: [COHESION, COUPLING, SIZE_COMPLEXITY]
qualityAttributes: [MAINTAINABILITY]
refactoringAdvice: 拆分职责，提取内部类（Extract Class），把不相关的数据访问移出
severity:
  weight: 1.0            # 该缺陷类型在质量模型中的权重
  bands:                 # 严重度分级：连续化而非布尔
    - { when: "wmc >= 47 and atfd > 5 and tcc < 0.333", severity: MEDIUM }
    - { when: "wmc >= 100 and atfd > 10 and tcc < 0.2", severity: HIGH }
    - { when: "wmc >= 200 and atfd > 20 and tcc < 0.1", severity: CRITICAL }
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"      # 47
    - "atfd > ${threshold.few}"            # 5
    - "tcc < ${threshold.tightCohesion}"  # 0.333
  baseline: ACADEMIC        # ACADEMIC | PROJECT_ADAPTIVE
~~~

**The thresholds are externalised into a separate baseline file:**

~~~yaml
# baselines/academic.yml —— 复刻 Lanza & Marinescu 与 inFusion 帮助文档
FEW: 5
VERY_HIGH: 47
TIGHT_COHESION: 1.0/3
WOC_GOD_CLASS: 65
ATFD_FEATURE_ENVY: 5
LAA_FEATURE_ENVY: 1.0/3
CYCLOMATIC_HIGH: 10
LOC_BLOB_CLASS: 1000
DEPTH_HIERARCHY_MAX: 6
ND_RANGE: [0.2, 0.6]
HIT_RANGE: [0.1, 0.3]
~~~

**The expression evaluator** (do not use a scripting engine; safety and portability are both better this way):

~~~java
public interface ConditionEvaluator {
    boolean evaluate(Expression expr, EvaluationContext ctx);
    double  evaluateNumeric(Expression expr, EvaluationContext ctx);
}

public final class MetricExpressionParser implements ConditionEvaluator {
    // 递归下降解析 → AST → 求值
    // 支持: 指标名、${baseline.ref} 引用、数值/布尔字面量、
    //       比较(>,>=,<,<=,==,!=)、逻辑(all/any/not)、括号
    // 指标名在求值时从 EvaluationContext 取值；未注册的指标名 → 报错而非静默 0
}
~~~

**The continuous design of the severity grading** — this is the point where the in-house tool improves on inFusion. inFusion's impact is a black box; an in-house tool should provide an **explainable** severity:

~~~java
public record FlawInstance(
    String flawId,
    String name,
    ModelEntity entity,
    String location,        // 文件:行
    Severity severity,
    double score,           // 连续严重度，用于 QDI 聚合
    Map<String, Object> evidence,   // 触发的度量实际值
    List<RuleDecision> trace,       // 判定过程（每个条件的真假与实际值）
    String advice
) { }

public record RuleDecision(
    String condition,
    boolean passed,
    String actualValue,
    String threshold
) { }
~~~

> The trace field is extremely important: it allows every warning to answer "why am I being reported". This is the key to turning "unexplainable metric alarms" into "auditable architectural verdicts", and also the precondition for a CI gate being accepted by the team.

**The main flow of the engine:**

~~~java
public final class DetectionEngine {
    private final RuleRegistry registry;
    private final MetricContext ctx;

    public List<FlawInstance> detect(SystemModel model) {
        List<FlawInstance> results = new ArrayList<>();
        for (Rule rule : registry.rules()) {
            for (ModelEntity entity : model.entitiesOfScope(rule.scope())) {
                EvaluationContext ec = EvaluationContext.of(entity, ctx, baseline);
                if (!rule.condition().test(ec)) continue;
                double score = rule.severityModel().score(ec);
                results.add(FlawInstance.from(rule, entity, ec, score));
            }
        }
        return results;
    }
}
~~~

### 12.7 Implementation mapping of the 24 classes of defect in the Java context

This is **the most important point of difference between the in-house tool and inFusion** — the C rules must not be copied as they are; the Java semantics must be redefined.

| # | Defect | Key points of the Java implementation | Source of the threshold |
|---|---|---|---|
| 3 | Cyclic Dependencies | Find cycles on the **package graph** and on the **module graph** separately (Tarjan SCC; report when the SCC size > 1 or there is a self-loop) | Structural decision, no threshold |
| 24 | Unstable Dependencies | Compare IF: violating it means the depending side has IF ≤ the depended-upon side; distinguish "violation" (>) from "severe violation"(>>) | Structural decision |
| 14 | SAP Breaker | Compute A and IF, decide abs(A + IF − 1) > tol and the direction is wrong (stable yet concrete / unstable yet abstract) | tol configurable, default 0.3 |
| 4 | Data Class | getter+setter ≥ threshold ∧ number of business-logic methods ≈ 0 ∧ high number of references | Must be defined by us (PMD uses 3 getters) |
| 5 | Data Clumps | Do **frequent itemset mining** over the parameters of all methods (support ≥ 3, itemset size 2~4) | Support threshold |
| 6 | Data Module | There is no module concept in Java → **mapped to "a package with only constants/static fields and no behaviour"** | Self-defined |
| 7 | Distorted Hierarchy | Inheritance depth > 6 **or** the number of subclasses of some class > threshold | The 6 levels have a research basis |
| 8 | Feature Envy | FDP ≤ 5 ∧ ATFD > 5 ∧ LAA < 1/3 (**note that the LAA count must include indirect accesses through getters**) | Lanza&Marinescu |
| 9 | God Class | WMC ≥ 47 ∧ ATFD > 5 ∧ TCC < 1/3 | Lanza&Marinescu |
| 11 | Intensive Coupling | The number of external types called by the method > threshold ∧ concentrated in a few types | Self-defined |
| 12 | Message Chains | Resolve getter chains along the call chain, chain length > 3 | Self-defined |
| 13 | Refused Parent Bequest | Among the parent methods inherited by the subclass, the proportion that is **neither used nor overridden** > threshold | Self-defined |
| 15 | Schizophrenic Class | Low cohesion ∧ number of implemented interfaces > threshold ∧ referenced by several different packages | Self-defined |
| 17 | Shotgun Surgery | Bottleneck method: number of callers > threshold ∧ number of external methods called > threshold ∧ CYCLO > threshold | Self-defined |
| 18/19/20 | The three types of Duplication | Internal (within the same type) / External (across packages) / Sibling (same parent class) | Clone detection must be implemented |
| 21 | Tradition Breaker | The subclass overrides a parent method and the parent method is not abstract | Self-defined |
| 22 | Underutilized Interface | The interface has **no implementation class used** within the project (Java-ised: from "global functions are exposed" to "the interface has no consumer") | Must be redefined |
| 23 | Unnecessary Coupling | **Unused imports** (Java-ised: from "unused header files" to "unused imports") | Direct correspondence, zero cost |
| 1/2/10/16 | Blob/God Module/Schizophrenic Module | A Java module = a Maven module; aggregate classes/methods per module and then apply the class-level rules | Reused after aggregation |
| — | **Blob Operation** | Method CYCLO > threshold ∧ LOC > threshold | Self-defined |

**Implementation advice for clone detection** (the basis of the three types of Duplication):

~~~text
1. 规范化：去注释、去空白、统一变量名 → token 流
2. 指纹：对 token 流做滑动窗口（如 50 token）→ SimHash / MinHash
3. 聚类：LSH 分桶 + 相似度过滤
4. 归类：
   - 两个片段同属一个类型 → Internal Duplication
   - 属不同类型但同包 → External Duplication
   - 属不同类型且有共同父类 → Sibling Duplication
~~~

For a large scale it is recommended to do type-level preprocessing first (skip generated code, skip test code), and to chunk large files.

### 12.8 The L5 quality model and QDI

**The mapping table of defect → design property → quality attribute (externalised configuration):**

~~~yaml
# quality-model.yml
designProperties:
  SIZE_COMPLEXITY:
    label: 规模与复杂度
    qualityAttributes: [UNDERSTANDABILITY, MAINTAINABILITY]
  ENCAPSULATION:
    label: 封装性
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COUPLING:
    label: 耦合
    qualityAttributes: [MAINTAINABILITY, REUSABILITY]
  COHESION:
    label: 内聚性
    qualityAttributes: [MAINTAINABILITY, UNDERSTANDABILITY]
  HIERARCHIES:
    label: 继承性
    qualityAttributes: [REUSABILITY, MAINTAINABILITY]
  TESTABILITY:
    label: 可测试性
    qualityAttributes: [TESTABILITY, UNDERSTANDABILITY]

qualityAttributes:
  UNDERSTANDABILITY: { label: 可理解性, weight: 0.20 }
  MAINTAINABILITY:  { label: 可维护性, weight: 0.40 }
  REUSABILITY:     { label: 可重用性, weight: 0.25 }
  TESTABILITY:     { label: 可测试性, weight: 0.15 }

flawWeights:                # 缺陷类型在 QDI 中的权重
  GOD_CLASS: 1.0
  DATA_CLASS: 0.6
  CYCLIC_DEPENDENCIES: 1.2   # 架构级缺陷权重更高
  SAP_BREAKER: 1.0
  UNSTABLE_DEPENDENCIES: 0.8
  REFUSED_PARENT_BEQUEST: 0.5
~~~

**QDI computation:**

~~~java
public final class QdiCalculator {

    public record QdiResult(
        double total,
        double normalizedPerKloc,
        double normalizedPerKlocEffective,
        Map<String, Double> byFlawType,
        Map<String, Double> byDesignProperty,
        Map<String, Double> byQualityAttribute
    ) { }

    public QdiResult compute(SystemModel model, List<FlawInstance> flaws,
                             long locIncludingComments, long effectiveLoc) {
        // 1. 缺陷实例 → 缺陷类型聚合（Σ 次数 × 影响度）
        Map<String, Double> byFlaw = new LinkedHashMap<>();
        for (FlawInstance f : flaws) {
            double w = flawWeight(f.flawId());
            byFlaw.merge(f.flawId(), f.score() * w, Double::sum);
        }
        double total = byFlaw.values().stream().mapToDouble(Double::doubleValue).sum();

        // 2. 缺陷类型 → 设计属性 → 质量属性，逐级加权
        Map<String, Double> byProperty = aggregateBy(byFlaw, flaw -> propertyOf(flaw.flawId()));
        Map<String, Double> byAttribute = aggregateBy(byProperty, property -> attributesOf(property));

        // 3. 归一化：两种 LOC 口径都输出
        double norm = locIncludingComments == 0 ? 0
                    : 1000.0 * total / locIncludingComments;
        double normEff = effectiveLoc == 0 ? 0
                    : 1000.0 * total / effectiveLoc;
        return new QdiResult(total, norm, normEff, byFlaw, byProperty, byAttribute);
    }
}
~~~

**The correct use of QDI (this must be spelled out in the reports and documentation):**

- ✅ Used for **trend tracking across versions of the same project** (a falling QDI = improved design quality)
- ✅ Used for **rough comparison between projects under the same baseline** (the same baseline is required)
- ❌ Not used for comparison across languages/domains
- ❌ Not used as the sole gate metric — **a rising QDI is not necessarily bad** (e.g. code growth caused by a new feature), it must be read together with the defect details

### 12.9 Architecture-level analysis (the main battleground of this tool)

inFusion places architecture analysis inside the "subsystem-level defects" (cyclic dependencies, unstable dependencies, SAP Breaker). An in-house tool should upgrade it into an **independent first-class module**.

#### 12.9.1 Building the dependency graph

~~~java
public final class DependencyGraphBuilder {

    public Graph<PackageNode> build(SystemModel model, RelationFilter filter) {
        Graph<PackageNode> g = GraphBuilder.directed().build();
        for (PackageNode p : model.packages()) {
            g.addNode(p);
        }
        for (Relation r : model.relations()) {
            if (!filter.accepts(r)) continue;
            PackageNode from = r.source().owningPackage();
            PackageNode to   = r.target().owningPackage();
            if (from == null || to == null || from.equals(to)) continue;
            g.addEdge(from, to);
        }
        return g;
    }
}
~~~

> The edge type decides whether it counts towards coupling: INHERIT → counted (inheritance is coupling too); CALL / ACCESS / REFER → counted; edges internal to the same package → ignored.

#### 12.9.2 Cyclic dependency detection

~~~java
public final class CycleDetector {
    /** Tarjan SCC：一次遍历得到所有强连通分量。 */
    public List<List<PackageNode>> stronglyConnectedComponents(Graph<PackageNode> g) { ... }

    /** 提取最小环（Johnson 算法）以便给出可读的环路径。 */
    public List<List<PackageNode>> minimalCycles(Graph<PackageNode> g) { ... }

    /** 环的"逃逸成本"：把包从环中抽出的难度。 */
    public int cycleBreakingCost(List<PackageNode> cycle, Graph<PackageNode> g) { ... }
}
~~~

**The report should not merely list the cycles but should say "how to break them"**: for each cycle, list the external in-degree/out-degree of every package in that cycle, point out that **the package with the lowest coupling is the best break point**, and give the concrete origin of the dependency edge (which method of which class called it) — the latter is the concretisation of inFusion's "drill-down to cause" idea.

#### 12.9.3 The architecture rule engine (layering constraints)

This is a capability that ArchUnit / Structure101 already have, but **an in-house tool should unify it with design flaw detection in the same model and the same report**:

~~~java
public interface ArchitectureRule {
    String id();
    String description();
    List<Violation> check(ArchitectureModel model);
}

public final class LayeredArchitectureRule implements ArchitectureRule {
    private final List<Layer> layers;   // 有序：上层可依赖下层，不可反向

    @Override public List<Violation> check(ArchitectureModel model) {
        List<Violation> out = new ArrayList<>();
        for (PackageNode p : model.packages()) {
            int li = layerIndexOf(p);
            for (PackageNode dep : model.dependenciesOf(p)) {
                int lj = layerIndexOf(dep);
                if (lj >= 0 && li >= 0 && lj > li) {
                    out.add(Violation.of(this, p, dep,
                        "层 %s 依赖了下层 %s，违反分层约束".formatted(layerOf(p), layerOf(dep))));
                }
            }
        }
        return out;
    }
}
~~~

**Layering of the rule sources**:

- **Built-in generic rules**: layering constraints (the UI→Service→DAO direction), a common layer must not depend on business layers, acyclicity, common utility packages must not be depended upon in reverse
- **Project-specific rules**: YAML defines the layers and the allowed dependency matrix
- **Sharing the same model with the design flaws**: therefore the same package can appear simultaneously in the "architecture violation" view and the "design flaw" view — **this is exactly the integration that inFusion lacks**

#### 12.9.4 Architecture conformance (Architecture Conformance)

Referring to Trifu's architecture refactoring idea and the SADF (Software Architecture Dependency Fitness) notion: **take the difference between the "expected architecture" and the "actual architecture"**.

~~~java
public record ExpectedDependency(String from, String to, int maxCardinality) { }

public final class ConformanceEvaluator {
    /**
     * 符合度 = 实际依赖中符合预期的比例（按权重/基数加权）。
     * 违反项分为：
     *   MISSING   — 期望有但实际没有（架构未实现）
     *   UNWANTED  — 实际有但期望没有（架构侵蚀，最危险）
     *   OVERUSED  — 存在但基数超限（耦合过强）
     */
    public ConformanceReport evaluate(ArchitectureModel actual,
                                      List<ExpectedDependency> expected) { ... }
}
~~~

> UNWANTED (architecture erosion) should be the highest-priority warning — it means that the design intent and the implementation have diverged, which neither the metrics alone nor the bad smells alone can detect.

#### 12.9.5 Architecture hotspot analysis

~~~text
架构热点 = 依赖图中 (被依赖数 × 圈复杂度) 排名靠前的实体
~~~

This is the classic approach of overlaying the two dimensions "coupling" and "complexity", and it quickly locates the high-risk nodes that are "both complex and widely depended upon" — refactoring such nodes yields the greatest benefit.

### 12.10 Threshold baseline engineering (the key differentiation)

The evaluation data of Section 10.3 proves that fixed thresholds necessarily misfire across projects. The threshold layer must therefore be made into **three layers**:

~~~text
第 1 层：学术基线（默认，随工具发布）
    来自 Lanza & Marinescu / inFusion 帮助文档 / 文献综述
    → 保证结果可与学术界对话

第 2 层：项目自适应基线（推荐默认开启）
    在被测项目自身上计算分位数：
      HIGH = P90(P75)
      LOW  = P10(P25)
    → 自动适配项目规模与风格

第 3 层：历史基线（团队自积累）
    团队每次提交时存档度量分布，形成趋势
    → 识别"这个类比上个月更差了"
~~~

**The implementation of the adaptive baseline:**

~~~java
public final class AdaptiveBaseline {
    /**
     * @param values   被测项目中某度量的全部取值
     * @param fallback 无足够样本时回退到学术基线
     */
    public static Double quantile(List<Double> values, double q, Double fallback) {
        if (values.size() < MIN_SAMPLES) return fallback;   // 样本不足用学术基线
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int idx = (int) Math.round(q * (sorted.size() - 1));
        return sorted.get(idx);
    }
}
~~~

**Threshold references in rules must support multiple sources:**

~~~yaml
condition:
  all:
    - "wmc >= ${threshold.veryHigh}"        # 自适应
    - "atfd > ${threshold.few}"
    - "tcc < ${threshold.tightCohesion}"
thresholdResolution:
  veryHigh:      { adaptive: { metric: WMC,  quantile: 0.90 }, fallback: 47 }
  few:           { adaptive: { metric: ATFD, quantile: 0.90 }, fallback: 5 }
  tightCohesion: { adaptive: { metric: TCC,  quantile: 0.10 }, fallback: 0.333 }
~~~

**The source of the currently effective thresholds must be shown explicitly to the user**, for example in the report header:

~~~text
阈值来源：PROJECT_ADAPTIVE (基于本项目 1,284 个类的分布)
  WMC  P90 = 47  (学术基线 47)
  ATFD P90 = 5   (学术基线 5)
  TCC  P10 = 0.33 (学术基线 0.333)
~~~

**Hybrid mode strategy**: most rules use the adaptive baseline, but **structural decisions (cyclic dependencies, the distance to the SAP main sequence) keep deterministic thresholds**, because they do not depend on a distribution.

### 12.11 The L6 presentation layer

**Report deliverables:**

| Artefact | Content | Purpose |
|---|---|---|
| report.html | Interactive single-page report: QDI overview + defect table + drill-down + architecture graph | Human review |
| report.json | Complete structured results (model summary + metrics + defects + evidence) | Machine consumption / secondary analysis |
| metrics.json | All metrics (per entity, per metric) | Trend archiving, baseline accumulation |
| architecture.dot / .mmd | Dependency graph (Graphviz / Mermaid) | Documentation, PR comments |
| sarif | SARIF 2.1.0 | GitHub Code Scanning / IDE integration |

**The SARIF output is the key to CI integration**, natively supported by GitHub Advanced Security:

~~~java
public final class SarifWriter {
    public String write(List<FlawInstance> flaws) {
        SarifReport report = new SarifReport()
            .version("2.1.0")
            .tool("arch-analyzer", version)
            .rules(flaws.stream().map(this::ruleOf).distinct().toList())
            .results(flaws.stream().map(this::resultOf).toList());
        return report.toJson();
    }
}
~~~

**The "drill-down" design of the report** (the core interaction idea of inFusion, worth inheriting in full):

~~~text
缺陷列表行
  └─ 展开 →
      ├─ 触发条件 trace：WMC=142 ≥ 47 ✓ / ATFD=11 > 5 ✓ / TCC=0.21 < 0.333 ✓
      ├─ 相关实体：同类中其他高 WMC 类、超类、涉及的外部类
      ├─ 建议重构：Extract Class / Move Method / Move Field
      └─ 历史：该实体在最近 N 次提交中的度量变化曲线
~~~

**The mapping table of recommended refactorings** (from Fowler's *Refactoring* and the "suggested modification" column of the inFusion help documentation):

| Defect | Recommended refactoring |
|---|---|
| God Class | Extract Class、Move Method、Move Field、Inline Class |
| Feature Envy | Move Method、Move Field |
| Data Class | Move Method、Move Behavior、Introduce Collection |
| Data Clumps | Extract Parameter Object、Introduce Parameter Object |
| Message Chains | Hide Delegate、Extract Method + Move Method |
| Shotgun Surgery | Move Method、Move Field、Inline Class |
| Refused Parent Bequest | Redivide the inheritance relationships (split the unused members into other classes) |
| Distorted Hierarchy | Reduce the depth, increase the width |
| Cyclic Dependencies | Extract a common abstraction, adjust the dependency direction |
| SAP Breaker | Extract an interface, raise the abstractness |

### 12.12 The L7 delivery layer

**The CLI form:**

~~~bash
# 全量分析，输出报告
arch-analyzer analyze --source src/main/java --module-pom pom.xml --out build/arch-report

# 指定阈值策略
arch-analyzer analyze -s src --baseline adaptive --out report/

# 只跑架构规则，不跑设计缺陷
arch-analyzer architecture -s src --rules architecture/rules.yml --out arch/

# CI 门禁模式：超阈值退出码非 0
arch-analyzer analyze -s src --fail-on HIGH --max-qdi 200

# 与上次基线对比，只报新增
arch-analyzer analyze -s src --baseline-file build/arch-baseline.json --report-only-new
~~~

**Pragmatic advice on the CI gate**: using QDI directly as the gate is very easily distorted by the reverse optimisation of "lowering QDI in order to pass the gate". The recommended gate rules:

~~~text
门禁通过条件：
  ① 新增 HIGH/CRITICAL 缺陷数 == 0
  ② 归一化 QDI 相比基线分支的恶化幅度 < 阈值
  ③ 新增的架构 UNWANTED 依赖数 == 0
~~~

**The Maven plugin form** (letting Java teams plug in at zero cost):

~~~xml
<plugin>
  <groupId>io.archanalyzer</groupId>
  <artifactId>arch-analyzer-maven-plugin</artifactId>
  <version>1.0.0</version>
  <executions>
    <execution>
      <goals><goal>analyze</goal></goals>
      <configuration>
        <baseline>project-adaptive</baseline>
        <failOnSeverity>HIGH</failOnSeverity>
        <rules>${project.basedir}/arch-rules.yml</rules>
      </configuration>
    </execution>
  </executions>
</plugin>
~~~

### 12.13 Performance and scale

inFusion claims to support systems at the million-line scale. The realistic goal for an in-house tool:

| Scale | Target time | Key technique |
|---|---|---|
| 10,000 lines | < 3 s | Single-pass parsing |
| 100,000 lines | < 30 s | Incremental parsing + index cache + parallel streams |
| 1,000,000 lines | < 5 min | File-level parallelism, incremental metric computation, result caching |

**The key optimisations:**

1. **Parallelised parsing**: parse the AST in parallel sharded by package, and serialise the model merge stage (there are few merge conflicts).
2. **Build the index once**: the metrics layer shares one set of indexes, avoiding repeated traversals.
3. **Cross-run cache**: cache "file → partial model" keyed by the file content hash plus the tool version, and re-parse only the changed files on a change. **This is the key to reaching the 1,000,000 line target**.
4. **Incremental metric update**: type-level metrics (within a class) can be fully recomputed locally; package-level metrics (coupling, cycles) need the affected subgraph to be recomputed — use a **reverse dependency index** to locate the affected set.
5. **Use SCC for cycle detection instead of enumerating all cycles**: Tarjan O(V+E); Johnson is only invoked when a concrete cycle path is needed.
6. **Pre-filtering for clone detection**: skip generated-sources, skip test code (configurable), skip chunking of overly long files.

~~~java
// 增量的核心：反向依赖索引定位受影响包
public final class AffectedSetCalculator {
    public Set<PackageNode> affectedBy(Set<PackageNode> changed,
                                        ArchitectureModel model) {
        Set<PackageNode> result = new HashSet<>(changed);
        Deque<PackageNode> queue = new ArrayDeque<>(changed);
        while (!queue.isEmpty()) {
            PackageNode p = queue.poll();
            for (PackageNode dependent : model.dependentsOf(p)) {
                if (result.add(dependent)) queue.add(dependent);
            }
        }
        return result;
    }
}
~~~

### 12.14 Phased milestones

| Phase | Goal | Deliverable | Acceptance criterion |
|---|---|---|---|
| **M0 foundation** | Modelling capability | L1+L2: JavaParser front-end, FAMIX model, relation extraction, indexes | Can produce a complete model for a sample project of 100 classes; the parse completeness metric is visible |
| **M1 metrics** | Metric correctness | L3: 40+ metrics + unit tests | Every metric has a unit test with a **hand-computed example**; the values are cross-checked against inFusion/inCode on the same open-source project (scope differences are allowed but must be annotated) |
| **M2 defects** | Decision capability | L4: rule engine + 20 detection strategies | Rules are externalised YAML; every rule has positive/negative tests; the trace is explainable |
| **M3 architecture** | The main architectural battleground | Architecture module: dependency graph, cycle detection, IF/SAP, layering rules, conformance | The correctness of cycle detection is verified with known cyclic/acyclic samples; it can give a break-point recommendation |
| **M4 aggregation** | Quality conclusion | L5: quality model + QDI | QDI is cross-checked against inFusion on the same project, and the deviation can be attributed to scope differences |
| **M5 delivery** | Usable | L7: CLI, HTML report, SARIF, Maven plugin | Runs through on a real project; the CI integration is validated by a real PR |
| **M6 intelligence** | Differentiation | Adaptive baseline, trend analysis, false-positive feedback loop | The QDI trend is stable over several runs on the same project; the false-positive rate is measurable and decreases |

**Recommended resource allocation**: M0–M2 are the difficult part (model correctness determines everything), taking about 60% of the workload; M3–M5 are engineering effort, about 30%; M6 is differentiation, about 10%.

### 12.15 Risks and countermeasures

| Risk | Severity | Countermeasure |
|---|---|---|
| The metric scope is inconsistent with inFusion, making the values incomparable | High | Write a scope document defining every metric; provide a "comparison mode"; guarantee internal consistency first |
| Threshold false positives cause the team to resist the tool | High | Enable the adaptive baseline by default; support baseline freezing and suppression; severity grading avoids one-size-fits-all |
| Reflection/dynamic proxies cause dependencies to be missed | High | Bytecode cross-validation; the parse completeness metric; an explicit report of the unresolved list |
| JDT and JavaParser semantics diverge under generics/annotation processors | Medium | Two back-ends selectable; key metrics cross-verified with bytecode |
| Clone detection performance | Medium | SimHash + LSH; skip generated code; tiered (coarse filter first, then exact computation) |
| Incremental cache consistency | Medium | The cache key contains the tool version + file hash + dependency hash; provide a --no-cache escape switch |
| Report information overload | Medium | Inherit inFusion's "metrics-based, not metrics-centered" principle: **show only the defects and the conclusions by default**, with the full metrics folded into a secondary view |

---

## 13. References

### 13.1 Primary sources (product and technology)

- Intooitus, **inFusion product page** — positioning, 60+ metrics, polymetric views, CodeCity interoperability: <https://www.intooitus.com/products/infusion/>
- Intooitus, **inCode (Helium) product page** — lightweight product form, the three metric views, 50+ metrics, Eclipse integration: <https://intooitus.com/products/incode/>
- **inFamix CLI** usage (-lang / -path / -mse): <https://github.com/softvis/class-polymetrics>
- Archiware technical blog (associated with Radu Marinescu): <https://www.archiware.com/blog/>
- **MOOSE / FAMIX meta-model and query documentation** (University of Bern SCG): <https://moosequery.ferlicot.fr/devdocumentation.html>
- FAMIX XMI support technical report (SCG, 2001): <https://scg.unibe.ch/assets/archive/projects/Schl01a.pdf>
- Polymetric Views open-source implementation (softvis, 2013): <https://github.com/softvis/class-polymetrics>

### 13.2 Academic papers (the theoretical origin of inFusion)

| Literature | Venue | Its role for this tool |
|---|---|---|
| Marinescu, R. **Measurement and Quality in Object-Oriented Design** (doctoral dissertation) | TUM, 2002/2005 | The complete exposition of the Factor-Strategy quality model |
| Marinescu, R. **Detection strategies: metrics-based rules for detecting design flaws** | ICSM 2004, pp. 350–359 | **The original definition of the detection strategy mechanism**, the theoretical basis of the rule engine |
| Marinescu, R.; Ratiu, D. **Quantifying the Quality of Object-Oriented Design: The Factor-Strategy Model** | WCRE 2004, pp. 192–201 | The relationship between the quality model and the detection strategy |
| Marinescu, R. **Assessment / Assessing the quality of object-oriented designs** | Journal of Object Technology, 2006 | The journal-level exposition of the quality model |
| **iPlasma: An Integrated Platform for Quality Assessment of Object-Oriented Design** | Marinescu et al. | The predecessor and same-origin implementation of inFusion, an important reference for metric scopes |
| Lanza, M.; Marinescu, R. **Object-Oriented Metrics in Practice** | Springer, 2006 | **The authoritative criteria and threshold sources for God Class / Feature Envy** (FEW=5, VERY_HIGH=47); the original proposal of the Overview Pyramid |
| Mihancea, P.; Marinescu, R. **Towards the optimization of automatic detection of design flaws in object-oriented software systems** | EvoSM 2005 | **The threshold methodology** (the academic basis of the adaptive baseline) |
| Trifu, A. **Towards automated restructuring of object oriented systems** (doctoral dissertation) | KIT, 2008, DOI 10.5445/KSP/1000009204 | The end-to-end methodology from defect diagnosis to refactoring advice |
| Lanza, M.; Wettel, R. **CodeCity / polymetric views** | The soft visualisation series | The methodological source of the visualisation design |
| **On the evaluation of code smells and detection tools** | JSERD | **The cross-evaluation of inFusion / JDeodorant / PMD / JSpIRIT**: empirical evidence of the precision/recall fluctuation of fixed-threshold tools |

### 13.3 Chinese secondary sources (transcriptions of the inFusion help documentation, including threshold details)

- **《InFusion 错误类型分析》** (the complete transcription of the inFusion help documentation v1.8.0 "Hydrogen", containing the characteristics and suggested modifications of 23 defects): <https://www.cnblogs.com/Leo_wl/p/3493231.html>
- **《软件设计度量工具 inFusion（一）：基本概念》**: <https://blog.csdn.net/aitangyong/article/details/50206419>
- **《软件设计度量工具 inFusion（二）：看懂度量结果》** (the QDI worked example, how to read the metrics pyramid): <https://blog.csdn.net/aitangyong/article/details/50250967>
- **《infusion 度量金字塔数据解释》** (the pyramid values and reasonable ranges): <https://www.cnblogs.com/zhouLee/p/4736865.html>
- **《infusion 介绍》** (the list of 24 defects and their level attribution): <https://wanghenshui.github.io/2018/09/14/infusion.html>
- **《六种代码味道识别》** (the criteria of Lanza & Marinescu and their adoption by iPlasma/inFusion): <http://blog.csdn.net/lovelion/article/details/18943893>
- **《JSF Component Libraries – Quality is more than zero bugs》** (the complete English description of the inFusion quality model and QDI, and the analysis results of three real projects): <https://www.javacodegeeks.com/2012/08/jsf-component-libraries-quality-is-more.html>

### 13.4 Reference tools in the Java ecosystem (architecture rule layer)

- ArchUnit (bytecode import + Java DSL rules): <https://www.archunit.org>
- jQAssistant (graph database + Cypher cross-component analysis)
- Structure101 (architecture visualisation and dependency rules)

> These three solve the "architecture rules" problem, which overlaps with Section 12.9 of this plan; but they **do not cover** design flaw detection and quality model aggregation — the differentiation of the in-house tool should be built on this dividing line.

---

## 14. One-page quick reference

~~~text
┌─ inFusion = 度量 → 检测策略 → 质量结论 的三段式推理引擎 ─────────┐
│                                                                    │
│  度量层(60+)  WMC TCC ATFD FDP LAA NDD HIT IF CBO CYCLO …        │
│       ↓ 检测策略（多度量布尔联合 + 阈值 + 严重度）                  │
│  缺陷层(24)   GodClass FeatureEnvy DataClass SAPBreaker           │
│               CyclicDeps UnstableDeps RefusedParentBequest …      │
│       ↓ 质量模型（设计属性 → 质量属性，带权重）                     │
│  质量层(4)    可理解性 可变更性 可重用性 可测试性                   │
│       ↓ 加权聚合                                                    │
│  QDI = Σ(次数×影响度)   归一化QDI = 1000 × 总QDI / LOC           │
└────────────────────────────────────────────────────────────────────┘

自研工具三条铁律：
  ① 解析/建模 与 度量 与 判定 三层解耦，语言无关的中间模型打底
  ② 规则与阈值全部外置、可审查；阈值默认自适应而非固定
  ③ 每个结论必须可下钻——给出触发它的实际度量值与判定过程
~~~


