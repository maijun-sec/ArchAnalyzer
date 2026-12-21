> [../../en/design/03-smell-design.md](../../en/design/03-smell-design.md) | **中文**

# 坏味道设计报告

## 1. 总体设计

### 1.1 一句话

**坏味道不是代码里的一段若干，而是一条可以被确认、被校验、被改写的布尔判定式。**

每一条坏味道都是：

```
判定式（一个布尔表达式）+ 严重度 + 权重 + 建议 + 设计属性 + 可选的严重度带
```

阈值一概不写在代码里，全部在 YAML 里。因此“阈值谁设定的、为什么这个值”是一个可以在 pull request 里讨论的问题。

### 1.2 数量

| | 数量 | 说明 |
|---|---|---|
| 坏味道 | **38 种** | 37 条规则 + 1 条架构层缺陷（包循环依赖） |
| 规则集 | 9 份 | core 三份（class / method / package）+ 每个前端一份 |
| 每份规则集的条数 | Java 36 / C/C++ 36 / Python 37 / TypeScript 37 / JavaScript 37 / ArkTS 37 / Kotlin 36 / Go 35 / Rust 36 | Go 少两条（见 §4.3）；读模块的四条判据在每一份规则集里，因此各份规则集的差别只来自这门语言没有的那些规则 |

> inFusion 有 24 种坏味道，本工具多一条：包循环依赖在 inFusion 里是一类结构性缺陷，在这里与其它 37 条并列，计入同一个 QDI。

### 1.3 层级

```
规则引擎（core）
  ├─ 按作用域选实体：TYPE / METHOD / PACKAGE
  ├─ 评估布尔表达式（只做数值比较与算术）
  ├─ 结果：FlawInstance（规则 id / 名字 / 位置 / 严重度 / 分数 / 影响度 / 证据 / 判定轨迹 / 建议）
  └─ 架构层：包图的环（CYCLIC_DEPENDENCIES）不走规则，但同样计入 QDI
```

**判定轨迹**（trace）是这个设计里最重要的一件事：
每一条缺陷都带着它自己的判定式、实际值与阈值，报告里可以下钻到每一个子条件。
这是“可以被讨论”的技术条件。

## 2. 37 条规则清单

判定式一栏给的是 **Java 规则集**（core 的基准）；其余八种语言的差异见 §4。

| id | 名字 | 作用域 | 基准判定式（Java） | 严重度 | 权重 | 建议 | 设计属性 | 出处 | 阈值出处 |
|---|---|---|---|---|---|---|---|---|---|
| `GOD_CLASS` | 上帝类 (God Class) | TYPE | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | MEDIUM | 1.0 | 拆分职责 (Extract Class)，将不相关的数据访问移出 | [COHESION, COUPLING, SIZE_COMPLEXITY] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS_INFUSION` | 上帝类（inFusion 口径）(God Class, inFusion form) | TYPE | `woc > ${WOC_GOD_CLASS} and tcc < ${TIGHT_COHESION} and cpfd >= ${CPFD_MANY}` | MEDIUM | 1.0 | 按职责拆分这个类型（Extract Class），把不相关的数据访问分开 | [COHESION, COUPLING, SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 God Class（CPFD 多 ∧ WOC > 65 ∧ TCC < 1/3）；机制分析指出两套判据并存、各自标定 | 工具文档（baselines/academic-baseline.yml）：WOC_GOD_CLASS=65、TIGHT_COHESION=0.333（均出自 inFusion 帮助文档）、CPFD_MANY=3（帮助文档只写「多」，数值是本工具自定） |
| `BLOB_CLASS` | 臃肿类 (Blob Class) | TYPE | `loc > ${LOC_BLOB_CLASS} and cyclo > 100` | MEDIUM | 0.7 | 按职责拆分类，或将大方法提取为独立方法 | [SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 Blob Class（体量大 + 圈复杂度高 + 嵌套深） | 学术基线（baselines/academic-baseline.yml）：LOC_BLOB_CLASS=1000；圈复杂度阈值由本工具标定 |
| `DATA_CLASS` | 数据类 (Data Class) | TYPE | `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | LOW | 0.4 | 将行为移入数据类，或用 Record 替代 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `SCHIZOPHRENIC_CLASS` | 精神分裂的类 (Schizophrenic Class) | TYPE | `tcc < 0.2 and nif > 1 and client_classes > 2` | MEDIUM | 0.8 | 将不同职责分割到其他类中 | [COHESION, COUPLING] | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用） | 本工具标定（inFusion 未给出数值）：内聚低于 0.2、兑现的契约多于一个、client 类型多于两个 |
| `DISTORTED_HIERARCHY` | 扭曲的层次 (Distorted Hierarchy) | TYPE | `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | MEDIUM | 0.6 | 减少继承深度并增加层次宽度 | [HIERARCHIES] | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层）；十个直接子类的宽度由本工具标定（inFusion 帮助文档只说「过窄」，没有给数值） |
| `UNDERUTILIZED_INTERFACE` | 未充分利用的接口 (Underutilized Interface) | TYPE | `is_interface == 1 and fanin == 0 and nom >= 1` | LOW | 0.3 | 未被外部使用的接口不应预先提供 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `EXCESSIVE_COUPLING` | 过度耦合 (Excessive Coupling) | TYPE | `cbo > 20` | MEDIUM | 0.7 | 引入抽象层，提取并封装被依赖的操作 | [COUPLING] | inFusion 帮助文档 v1.8.0 Intensive Coupling（调用大量外部方法，且集中于少数几个类） | 本工具标定（inFusion 未给出数值） |
| `DATA_CLUMPS` | 数据泥团 (Data Clumps) | TYPE | `clump_params >= 2` | MEDIUM | 0.8 | 将成组出现的参数提取为对象 (Extract Class)，让它们成为一个类型 | [COUPLING, ENCAPSULATION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Data Clumps；Fowler《Refactoring》 Data Clumps | 学术基线：项集大小 2~4、支持度 ≥3；本工具按「同一组参数出现于几个成员」标定 |
| `REFUSED_BEQUEST` | 被拒绝的继承 (Refused Bequest) | TYPE | `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | MEDIUM | 0.9 | 子类并未使用父类的状态与行为，应改用组合或接口 | [HIERARCHIES, COHESION] | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定：被继承的成员里超过一半既没被使用也没被重写（inFusion 未给出数值） |
| `TRADITION_BREAKER` | 传统破坏者 (Tradition Breaker) | TYPE | `noo_superclass >= 1 and nnew == 0` | LOW | 0.4 | 子类只重写父类行为却没有贡献任何新东西，应重新设计继承关系 | [HIERARCHIES] | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `MIDDLE_MAN` | 中间人 (Middle Man) | TYPE | `nom >= 2 and delegations >= nom - 1` | LOW | 0.4 | 此类只做转发，应删除它并让调用方直接依赖真正的提供方 | [COHESION] | Fowler《Refactoring》 Middle Man（几乎全部方法都转交给另一个类） | 本工具标定（Fowler 未给出数值） |
| `UTILITY_CLASS` | 工具类 (Utility Class) | TYPE | `nom >= 3 and nstatic == nom and noa == 0` | LOW | 0.3 | 全部为静态成员且没有状态的类难以被替换，应改为真正的职责 | [COHESION] | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `DUPLICATED_CODE` | 重复代码 (Duplicated Code) | TYPE | `dup_lines >= 10` | MEDIUM | 0.9 | 抽取公共部分 (Extract Method / Extract Class) | [SIZE_COMPLEXITY, COHESION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | 类内显著重复 (Significant Internal Duplication) | TYPE | `dup_lines_local >= 10` | MEDIUM | 0.8 | 抽取类中被写了两遍的部分 (Extract Method)，让它只写一遍 | [SIZE_COMPLEXITY, COHESION] | inFusion 帮助文档 v1.8.0 Significant Internal Duplication（一个类内部被写了两遍的代码）；Lanza & Marinescu 2006 Duplicated Code | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行） |
| `SIGNIFICANT_SIBLING_DUPLICATION` | 显著兄弟重复 (Significant Sibling Duplication) | TYPE | `dup_lines_sibling >= 10` | MEDIUM | 0.8 | 把两个兄弟写重的部分上提到共同的父类 (Pull Up)，或抽取为共享的辅助类型 | [SIZE_COMPLEXITY, COHESION, HIERARCHIES] | inFusion 帮助文档 v1.8.0 三型重复之一（兄弟重复 Significant Sibling Duplication）；Lanza & Marinescu 2006 Duplicated Code（跨类重复） | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「兄弟」的读法（共享同一个直接父类型）是本工具自定 |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | 跨包显著重复 (Significant External Duplication) | PACKAGE | `dup_lines_package >= 10` | MEDIUM | 0.8 | 抽取两个包写重了的那块 (Extract Method / Extract Class)，或把它移进共享的辅助类型 | [SIZE_COMPLEXITY, COHESION] | inFusion 帮助文档 v1.8.0 Significant External Duplication（两个包写着同样的代码）；Lanza & Marinescu 2006 Duplicated Code | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「外部」的读法（同一个块被两个不同的包写出）由本工具定义 |
| `GOD_MODULE` | 上帝模块 (God Module) | PACKAGE | `package_cyclo >= 470` | MEDIUM | 1.0 | 把模块拆成各负一责的模块 | [SIZE_COMPLEXITY] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 的上帝类判据，在模块的粒度上读：一个模块背着十个上帝类的行为；inFusion 帮助文档 v1.8.0 God Module | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47，模块背着十个；「模块」的读法是模型里的包，由本工具定义 |
| `BLOB_MODULE` | 臃肿模块 (Blob Module) | PACKAGE | `package_loc > ${LOC_BLOB_CLASS} and package_cyclo > 100` | MEDIUM | 0.7 | 把模块拆成各负一责的模块，并把大块的部分搬进独立模块 | [SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 Blob Class（体量大 + 圈复杂度高），在模块的粒度上读 | 学术基线（baselines/academic-baseline.yml）：LOC_BLOB_CLASS=1000；复杂度阈值取自类级判据 |
| `DATA_MODULE` | 数据模块 (Data Module) | PACKAGE | `package_attributes >= 3 and package_methods == 0` | LOW | 0.4 | 把数据搬进拥有它的类型，或者让模块把行为带上 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Data Module（暴露太多数据 + 自己实现太少），在模块的粒度上读 | 属性的阈值取自 PMD 的数据类（三个），在模块的粒度上；「模块」的读法是模型里的包 —— 一个只有常量、没有行为的包 —— 由本工具定义 |
| `SCHIZOPHRENIC_MODULE` | 分裂模块 (Schizophrenic Module) | PACKAGE | `ca >= 5 and ce >= 5` | MEDIUM | 0.8 | 把模块拆成各负一责的模块，让调用方与被调用方不由同一个模块扛着 | [COUPLING, COHESION] | inFusion 帮助文档 v1.8.0 的分裂模块（被很多模块使用、又依赖着很多模块的模块），在包的粒度上读 | 由本工具标定：inFusion 的判据（两边都是很多模块）读的是模块，而模型里没有模块，所以「使用这个包的模块数」就是依赖它的包数，「它用的模块数」就是它依赖的包数。两边都取五个包，是不会在目录形工程的每个叶子上都打出来的最小数字 |
| `DIVERGENT_CHANGE` | 发散式修改 (Divergent Change) | TYPE | `nom >= 8 and client_classes >= 5` | MEDIUM | 0.8 | 按职责拆分类，或把不同客户端的需求交给不同的协作者 | [COHESION, SIZE_COMPLEXITY] | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `SPECULATIVE_GENERALITY` | 夸夸其谈的通用性 (Speculative Generality) | TYPE | `nom >= 8 and unused_members >= 5` | LOW | 0.4 | 删除没有人使用的成员，只保留真正被调用到的那些 | [SIZE_COMPLEXITY] | Fowler《Refactoring》 Speculative Generality（为永远不会出现的需求预留的抽象） | 本工具标定（Fowler 未给出数值） |
| `SHOTGUN_SURGERY` | 霰弹式修改 (Shotgun Surgery) | TYPE | `shared_attributes >= 2 and noa >= 3` | MEDIUM | 0.9 | 把需要一起修改的数据收拢到一个地方，或改用回调/事件把改动点集中起来 | [COUPLING, COHESION] | Fowler《Refactoring》 Shotgun Surgery；inFusion 帮助文档 v1.8.0 Shotgun Surgery | 本工具标定（inFusion 未给出数值） |
| `EXPOSED_STATE` | 暴露状态 (Exposed State) | TYPE | `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` | MEDIUM | 0.6 | 把状态藏在访问器后面，或把类型换成不可变的记录 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为 Java 标定（依据 JDK 25 的公开 API）：该语言一个真实工程里，让这条判据报出的类型不超过百分之二的最小公开属性个数是 3（报出 2 778 个类型里的 5 个）。判据的形状（属性全部公开、方法不超过两个、不含接口与枚举）仍是缺口清单里候选的形状：接口的属性是承诺，枚举的常量不是状态 |
| `UNNECESSARY_COUPLING` | 多余耦合 (Unnecessary Coupling) | TYPE | `unused_imports >= 1` | LOW | 0.3 | 删除没有被用到的 import | [COUPLING] | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` | 全局数据访问 (Global Data Access) | TYPE | `cross_package_global_accesses >= 1` | MEDIUM | 0.4 | 把全局变量收进它所属的模块，不要从别的包直接读它 | [COUPLING] | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `FEATURE_ENVY` | 特性依恋 (Feature Envy) | METHOD | `fdp <= ${FEW} and atfd > ${FEW} and laa < ${TIGHT_COHESION}` | MEDIUM | 1.0 | 将方法移动到它最常访问的类中 (Move Method / Move Field) | [COUPLING, COHESION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线（baselines/academic-baseline.yml）：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `INTENSIVE_COUPLING` | 过度紧密耦合 (Intensive Coupling) | METHOD | `external_calls > 10 and external_types <= 3` | MEDIUM | 0.8 | 将外部依赖提取并抽象到提供方类中 | [COUPLING] | inFusion 帮助文档 v1.8.0 Intensive Coupling | 本工具标定：超过十次外部调用，且集中在至多三个类型里（inFusion 未给出数值） |
| `LONG_METHOD` | 过长方法 (Long Method) | METHOD | `loc > 80` | LOW | 0.4 | 提取方法 (Extract Method) | [SIZE_COMPLEXITY] | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `BLOB_OPERATION` | 臃肿操作 (Blob Operation) | METHOD | `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | MEDIUM | 0.8 | 提取方法 (Extract Method)，或拆成每一步只做一件事的若干步 | [SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；40 行是本工具标定（长方法上限 80 行的一半，这样臃肿操作先于两个单值规则被找到） |
| `COMPLEX_METHOD` | 复杂方法 (Complex Method) | METHOD | `cyclo > 20` | LOW | 0.4 | 提取方法 (Extract Method)，或用更简单的控制结构重写 | [SIZE_COMPLEXITY] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `LONG_PARAMETER_LIST` | 过长参数列表 (Long Parameter List) | METHOD | `nparam > 5` | LOW | 0.4 | 将参数打包为对象 (Introduce Parameter Object) | [COUPLING, ENCAPSULATION] | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` | 过长的消息链 (Message Chains) | METHOD | `chain_length >= 5` | MEDIUM | 0.8 | 缩短调用链，让中间对象提供真正需要的服务 | [COUPLING, ENCAPSULATION] | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `DEEP_NESTING` | 过深的嵌套 (Deep Nesting) | METHOD | `max_nesting >= 4` | MEDIUM | 0.7 | 用卫语句或提取方法降低嵌套层次 (Replace Nested Conditional with Guard Clause) | [SIZE_COMPLEXITY, COHESION] | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `SAP_BREAKER` | 破坏稳定抽象原则 (SAP Breaker) | PACKAGE | `ce + ca > 0 and abs(a + if - 1) > 0.3` | MEDIUM | 1.0 | 稳定的包应当是抽象的，抽取接口以提升抽象度 | [COUPLING, ENCAPSULATION] | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `UNSTABLE_DEPENDENCIES` | 不稳定依赖 (Unstable Dependencies) | PACKAGE | `ce + ca > 0 and if <= max_dep_if` | MEDIUM | 0.5 | 检查依赖层次，稳定的包不应依赖不稳定的包 | [COUPLING] | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |

## 3. 严重度带

严重度带是“同一条规则、不同程度”的分级：基准判据命中就是规则的默认严重度，
满足带条件时升级。带里的 `score` 是进入 QDI 的连续分。

严重度带说的是“这类缺陷有多严重”，**影响度**说的是“这一条比刚好越过阈值的那一条严重多少”：
它是决定判定的那个值越过阈值的比例，缺陷的影响度就是所在带的分数乘以（1 + 这个比例）。
阈值 80 的长方法判据下，90 行的方法影响度是 0.125，160 行的方法是 1.0，后者是前者的两倍。
影响度封顶在 1.0，所以一个巨大的度量撑不起整个项目的质量指数。“有多严重”的具体口径**由本工具定义**：
inFusion 把影响度的内部公式留在了产品里。

| 规则 | 升级条件 | 严重度 | 分数 |
|---|---|---|---|
| `GOD_CLASS` \| `wmc >= 100 and atfd_max > 10 and tcc < 0.2` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS` \| `wmc >= 200 and atfd_max > 20 and tcc < 0.1` \| CRITICAL | 4.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `BLOB_CLASS` \| `loc > 2000 and cyclo > 200` \| HIGH | 3.0 | inFusion 帮助文档 v1.8.0 Blob Class（体量大 + 圈复杂度高 + 嵌套深） | 学术基线（baselines/academic-baseline.yml）：LOC_BLOB_CLASS=1000；圈复杂度阈值由本工具标定 |
| `DATA_CLASS` \| `noa >= 10 and nom_acc >= 8 and nom_nonacc <= 1 and wmc_sub <= 2` \| MEDIUM | 2.0 | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DISTORTED_HIERARCHY` \| `dit > 10` \| HIGH | 3.0 | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `DATA_CLUMPS` \| `clump_params >= 4` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Data Clumps；Fowler《Refactoring》 Data Clumps | 学术基线：项集大小 2~4、支持度 ≥3；本工具按「同一组参数出现于几个成员」标定 |
| `DUPLICATED_CODE` \| `dup_lines >= 20 and dup_ratio >= 0.3` \| MEDIUM | 2.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `DUPLICATED_CODE` \| `dup_lines >= 40 and dup_ratio >= 0.4` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `SIGNIFICANT_INTERNAL_DUPLICATION` \| `dup_lines_local >= 20` \| HIGH | 3.0 | inFusion 帮助文档 v1.8.0 Significant Internal Duplication（一个类内部被写了两遍的代码）；Lanza & Marinescu 2006 Duplicated Code | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行） |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` \| `dup_lines_package >= 20` \| HIGH | 3.0 | inFusion 帮助文档 v1.8.0 Significant External Duplication（两个包写着同样的代码）；Lanza & Marinescu 2006 Duplicated Code | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行） |
| `DIVERGENT_CHANGE` \| `nom >= 15 and client_classes >= 12` \| HIGH | 3.0 | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `FEATURE_ENVY` \| `atfd > 15 and laa < 0.2` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线（baselines/academic-baseline.yml）：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `LONG_METHOD` \| `loc > 150` \| MEDIUM | 2.0 | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| `loc > 300` \| HIGH | 3.0 | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `BLOB_OPERATION` \| `cyclo > 20 and loc > 80` \| HIGH | 3.0 | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；80 行是该语言「长方法」的上限 |
| `COMPLEX_METHOD` \| `cyclo > 40` \| MEDIUM | 2.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `COMPLEX_METHOD` \| `cyclo > 80` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `LONG_PARAMETER_LIST` \| `nparam > 8` \| MEDIUM | 2.0 | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` \| `chain_length >= 7` \| HIGH | 3.0 | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `SAP_BREAKER` \| `abs(a + if - 1) > 0.5` \| HIGH | 3.0 | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `UNSTABLE_DEPENDENCIES` \| `if < max_dep_if` \| HIGH | 3.0 | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |

## 4. 跨语言差异

### 4.1 差异总览

37 条规则里，**21 条在九种语言中判据完全一致**，12 条因语言语义不同而改了判据，另有 4 条不在全部九种语言里（一条是“Go 与 Rust 不适用、直接删除”，一条是“Go 与 C/C++ 不适用”，一条是“Java 不适用”，一条是“Kotlin 不适用，因为 Kotlin 的编译器为每个属性都写访问器”）。

读模块的四条判据 —— `GOD_MODULE`、`BLOB_MODULE`、`DATA_MODULE` 与 `SCHIZOPHRENIC_MODULE` —— 在九种语言里是同一条：inFusion 判据里的模块在这里读作模型里的包，而这个读法不依赖语言。audit 模块的一个测试把它守住（`ModuleCriteriaConsistencyTest`）：它读出产品里每个前端的规则集，比对这四条判据、它们的权重与它们的严重度带。

| 规则 | 语言 | 判定式 |
|---|---|---|
| `GOD_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Go / Rust \| `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS` \| Kotlin \| `wmc >= ${VERY_HIGH} and afd > 2 and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、TIGHT_COHESION=1/3（Lanza & Marinescu 2006）；**`afd` 阈值按 Kotlin 标定为 2**：编译器为每个属性写一个访问器，访问器是类的成员，而 AFD 以成员数为分母，访问器会把平均值摊薄 |
| `DATA_CLASS` \| Java / TypeScript \| `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| C/C++ / Python / Go / Rust \| `noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| JavaScript \| `noa >= 3 and nom_acc >= 2 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| ArkTS \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 1 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| Kotlin \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `SCHIZOPHRENIC_CLASS` \| Java / C/C++ / Python / TypeScript / ArkTS / Kotlin / Go / Rust \| `tcc < 0.2 and nif > 1 and client_classes > 2` | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用） | 本工具标定（inFusion 未给出数值）：内聚低于 0.2、兑现的契约多于一个、client 类型多于两个 |
| `SCHIZOPHRENIC_CLASS` \| JavaScript \| `tcc < 0.2 and client_classes > 2` | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用）；JavaScript 没有接口也没有抽象类，判据里的契约数恒为 0，那一段不读 | 本工具标定（inFusion 未给出数值）：内聚低于 0.2、client 类型多于两个 |
| `DISTORTED_HIERARCHY` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `dit > ${DEPTH_HIERARCHY_MAX} or ndd > 10` | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层）；十个直接子类的宽度由本工具标定（inFusion 帮助文档只说「过窄」，没有给数值） |
| `DISTORTED_HIERARCHY` \| Go / Rust \| `dit > 2 or ndd > 10` | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层）；十个直接子类的宽度由本工具标定（inFusion 帮助文档只说「过窄」，没有给数值） |
| `UNDERUTILIZED_INTERFACE` \| Java / TypeScript / ArkTS / Kotlin / Go / Rust \| `is_interface == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `UNDERUTILIZED_INTERFACE` \| JavaScript \| `is_exported == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用）；JavaScript 没有接口语法，判据落在**导出的类型**上 | 本工具标定（inFusion 未给出数值）；「是否导出」是前端填的事实（读 `export` 修饰符），见 §4.4 |
| `UNDERUTILIZED_INTERFACE` \| C/C++ / Python \| `is_abstract == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `REFUSED_BEQUEST` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `ancestors >= 1 and inherited_members > 0 and inherited_refused / inherited_members > 0.5` | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定：被继承的成员里超过一半既没被使用也没被重写（inFusion 未给出数值） |
| `REFUSED_BEQUEST` \| Go / Rust \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `noo_superclass >= 1 and nnew == 0` | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` \| Go / Rust \| `is_interface == 1 and noi >= 1 and nnew == 0` | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `UTILITY_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `nom >= 3 and nstatic == nom and noa == 0` | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `UTILITY_CLASS` \| Go / Rust \| `nom >= 3 and noa == 0` | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `LONG_METHOD` \| Java / C/C++ / TypeScript / JavaScript / Kotlin \| `loc > 80` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| Python / Go / Rust \| `loc > 70` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| ArkTS \| `loc > 120` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `BLOB_OPERATION` \| Java / C/C++ / TypeScript / JavaScript / Kotlin \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 40` | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；40 行是本工具标定（长方法上限 80 行的一半，这样臃肿操作先于两个单值规则被找到） |
| `BLOB_OPERATION` \| Python / Go / Rust \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 35` | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；35 行是本工具标定（长方法上限 70 行的一半，这样臃肿操作先于两个单值规则被找到） |
| `BLOB_OPERATION` \| ArkTS \| `cyclo > ${CYCLOMATIC_HIGH} and loc > 60` | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；60 行是本工具标定（长方法上限 120 行的一半，这样臃肿操作先于两个单值规则被找到） |
| `LONG_PARAMETER_LIST` \| Java / C/C++ / TypeScript / JavaScript / ArkTS \| `nparam > 5` | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `LONG_PARAMETER_LIST` \| Python / Kotlin / Go / Rust \| `nparam > 4` | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `DEEP_NESTING` \| Java / C/C++ / TypeScript / JavaScript / ArkTS / Kotlin \| `max_nesting >= 4` | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `DEEP_NESTING` \| Python / Go / Rust \| `max_nesting >= 3` | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `UNNECESSARY_COUPLING` \| Java / Python / Kotlin / TypeScript / JavaScript / ArkTS / Rust \| `unused_imports >= 1` | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `UNNECESSARY_COUPLING` \| Go / C/C++ \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` \| Python / Kotlin / TypeScript / JavaScript / ArkTS / Go / C/C++ / Rust \| `cross_package_global_accesses >= 1` | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` \| Java \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `EXPOSED_STATE` \| Java / C/C++ / Rust \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 3` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（JDK 25 的公开 API、fmt 库 10.2.1、serde crate 1.0.210）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 3（Java 报出 2 778 个里的 5 个；C/C++ 报出 1 618 个里的 17 个；Rust 报出 123 个里的 2 个） |
| `EXPOSED_STATE` \| Kotlin \| `is_interface == 0 and is_enum == 0 and noa == npa and nom_nonacc <= 2 and npa >= 5` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为 Kotlin 在 Kotlin 2.0.21 标准库上标定：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 5（Kotlin 报出 660 个里的 12 个）。Kotlin 的判据计的是非访问器的成员，因为编译器会给每个属性写访问器 |
| `EXPOSED_STATE` \| Go \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 5` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（gin 框架 1.10.0）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 5（Go 报出 143 个里的 2 个） |
| `EXPOSED_STATE` \| Python \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 6` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（Python 3.15 标准库）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 6（Python 报出 9 220 个里的 173 个） |
| `EXPOSED_STATE` \| JavaScript \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 7` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（npm 的 lib/ 目录）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 7（JavaScript 报出 82 个里的 1 个） |
| `EXPOSED_STATE` \| TypeScript \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 9` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（zod 库 3.23.8）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 9（TypeScript 报出 471 个里的 8 个） |
| `EXPOSED_STATE` \| ArkTS \| `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= 10` | inFusion 帮助文档 v1.8.0 Data Class 一族的暴露状态：类型把它的每一个属性都交了出去，而不是把状态留住并提供访问器 | 本工具为这几种语言各自在该语言的一种真实工程上标定（OpenHarmony 的应用样例）：该工程里让这条判据报出的类型不超过百分之二的最小公开属性个数是 10（ArkTS 报出 918 个里的 13 个） |

### 4.2 每条差异的理由

1. **`DATA_CLASS`** —— 判据靠 `nom_acc`（访问器数）区分“数据类”与“有行为的类”。
   Java / TypeScript 的访问器惯例完整（`getX` / `setX` / `isX`），所以要求 `nom_acc >= 4`；
   JavaScript 的访问器惯例不稳（常用 `obj.x` 直接访问字段），访问器数量偏少，阈值降到 `nom_acc >= 2`；
   ArkTS 的 `struct` 被改写成类，字段更多、行为更少，改用 `nom_acc >= 3 and nom_nonacc <= 1`；
   Kotlin 的 `val` / `var` 属性不是方法访问器，`data class` 是明确的数据类，故 `nom_acc >= 3`；
   C/C++ 的属性通常是公开的，所以判据取的是 inFusion 表述里「大量 public 属性」那一支，判据里没有 `nom_acc` 这一项 —— C/C++ 的访问器现在也认了（只读写本类一个字段、此外什么都不做的成员），但判据不用它；Python 的访问器是 `@property`，判据同样按状态与行为来判。
2. **`DEEP_NESTING`** —— Python 与 Go 的嵌套深度更容易到 3（包裹表达式、多分叉的 `if`），阈值从 4 降到 3，否则每个不样的层嵌套都报。
   Rust 计入的是 `if`、`if let`、`match`、`while`、`while let`、`for` 与 `loop`，它用同样的阈值 3。
3. **`DISTORTED_HIERARCHY`** —— Go 的继承只表示接口嵌入，层次天然浅；`dit > ${DEPTH_HIERARCHY_MAX}` 在 Go 上几乎不可能命中，故改为 `dit > 2`。
   Rust 根本没有类的树（trait 是承诺而不是父类），类型的深度也是 1，因此它的判据同样不可能命中；它沿用 Go 的阈值。
4. **`LONG_METHOD`** —— Python / Go 的缩进式排版让「行数」更密，阈值从 80 降到 70；ArkTS 的 UI 声明式写法自然就长，阈值提到 120。Rust 同样缩进四个空格，它用 70。
5. **`LONG_PARAMETER_LIST`** —— Python / Kotlin / Go 常用关键字参数传货，阈值从 5 降到 4。Rust 也是 4 个参数。
6. **`REFUSED_BEQUEST`** —— Go 与 Rust 都无实现继承，**删除**（详见 §4.3）。
7. **`TRADITION_BREAKER`** —— Go 没有“覆盖了父类的方法”这个事（接口嵌入不算覆盖），故用 `is_interface == 1 and noi >= 1`（一个只转发了别的接口的接口）代替 `noo_superclass >= 1`；Rust 同样这样读，因为 trait 是承诺而不是祖先；其余七种语言用 `noo_superclass` 而不是 `noo`，因为实现接口不等于继承行为。
8. **`UNDERUTILIZED_INTERFACE`** —— C/C++ 与 Python 没有 Java 式的 interface，改用 `is_abstract == 1`；JavaScript 也没有 interface，改用**导出的类型**（`is_exported == 1`，见 §4.4）；其余六种用 `is_interface == 1`。
9. **`UTILITY_CLASS`** —— Go 的包级函数不属于任何类，“全是静态方法”的判据无法成立，故 Go 只保留 `nom >= 3 and noa == 0`。Rust 也没有静态方法，自由函数不属于任何类型，它用同样的判据。
10. **`UNNECESSARY_COUPLING`** —— Go 的未使用 import 是编译错误，C/C++ 用的是 `#include` 不是 import，这两种语言里没有「多余耦合」这件事，规则不适用。Rust 里未使用的 `use` 声明只是一个**警告**，代码照样能编译，而且前端读 use 声明、把文件里没有再提到的名字标出来 —— 所以这条规则**在 Rust 上适用**，它在 Rust 的规则集里。
11. **`GLOBAL_DATA_ACCESS`** —— Java **没有全局变量**：文件作用域的字段不是合法的 Java，类的静态字段是那个类的属性（模型里本来就有）。所以这条规则不在 Java 的规则集里。
12. **`GOD_CLASS`** —— Kotlin 的 `afd` 阈值从 5 降到 2：编译器为每个属性写一个访问器，
    访问器是类的成员，而 AFD 以成员数为分母，访问器会把平均值摊薄；其余八种语言用 `${FEW}`（=5）。
    **这一条此前没有写进本节** —— 本轮逐条核对规则文件时发现（Kotlin 的 `afd` 阈值与其余八种语言不同），本轮补上。
13. **`BLOB_OPERATION`** —— 臃肿操作的长度取该语言「长方法」上限的一半（Java / C/C++ / TypeScript / JavaScript / Kotlin 40 行，Python / Go / Rust 35 行，ArkTS 60 行），这样又长**又**复杂的方法会先于长方法与复杂方法两个单值规则被找到。
14. **`SCHIZOPHRENIC_CLASS`** —— inFusion 的判据有三段：低内聚 **且** 定义大量接口 **且** 被不同的
    client 使用。规则现在把三段都读进来：`tcc < 0.2 and nif > 1 and client_classes > 2`。
    `NIF` 是一个类型兑现的契约数（直接父类型里的接口、注解或抽象类），`CLIENT_CLASSES` 是调用它的
    不同类型数。**JavaScript 少读中间那一段**（`tcc < 0.2 and client_classes > 2`）：该语言没有接口
    也没有抽象类，契约数恒为 0，那一段会让规则永远无法命中。后果写在这里：JavaScript 里一个内聚
    低、被三个 client 使用的类型会被报出来，而其余八种语言里，它还必须兑现一个以上的契约才会被报。

15. **`EXPOSED_STATE`** —— 九种语言的判据形状相同，只有公开属性的个数不同：
    `is_interface == 0 and is_enum == 0 and noa == npa and nom <= 2 and npa >= N`。这个数字按语言
    在该语言的一种真实工程上标定（《度量口径》§12.7）：取该工程里让这条判据报出的类型不超过
    百分之二的最小值。藏状态最好的三种语言（Java、C/C++ 与 Rust）要三个公开属性，Go 与 Kotlin
    要五个，Python 要六个，JavaScript 要七个，TypeScript 要九个，ArkTS 要十个 —— ArkTS 的组件
    写成一棵公开属性的树，所以那种语言的类型要交出更多才算暴露状态。接口与枚举在九种语言里都
    不算：接口的属性是承诺，枚举的常量写不了。
    Kotlin 是唯一一种判据形状也不同的语言：编译器会给每个属性写访问器，
    所以属性全部公开的类型持有的访问器数与它的属性数一样多，方法数永远不会少于属性数；
    所以 Kotlin 的判据计的是非访问器的成员（`nom_nonacc`）。
### 4.3 Go 为什么少两条、Rust 与 Kotlin 为什么各少一条：`REFUSED_BEQUEST`、`UNNECESSARY_COUPLING` 与 `DATA_MODULE`

Go 的类型系统没有“实现继承”：一个类不能继承另一个类的实现。
Go 里的 `INHERIT` 边只表示“接口嵌入”，以及**隐式满足接口**（方法集对上就算满足 ——
前端把这件事也记成继承边，因为源码确实那么说）：

```go
type Reader interface { Read(p []byte) (int, error) }
type FileReader struct{ f *os.File }   // 不继承 Reader，而是包含它的方法
```

这样的代码不可能“拒绝继承”——它没有继承任何状态，也没有需要重写什么。
若硬把这条规则留下来，它就会是一条**永远不会命中的死规则**。
因此 Go 的规则集是 **35 条**，而不是 37 条。
删除一条不适用的规则、并把理由写进文档，比“保留一条不可能命中的规则”更实在。

Rust 在这一点上与 Go 相同：trait 是承诺而不是父类，同样没有可以“拒绝”的父状态，
所以 `REFUSED_BEQUEST` 也不在 Rust 的规则集里 —— Rust 的规则集是 **36 条**，而不是 37 条。

Kotlin 没有数据模块。数据模块的判据要一个交出三个属性、而自己不带任何行为的包
（`package_attributes >= 3 and package_methods == 0`），但 Kotlin 的编译器为每个属性写访问器：
一个持有三个属性的包也持有三个访问器方法，它写出的构造函数还算一个成员。
于是这条判据在 Kotlin 上不可能成立 —— **实测**：一个持有三个属性的包持有三个方法，
Kotlin 标准库（75 个包）被这条判据报出 **0** 次。
永不命中的规则不留着：`DATA_MODULE` 不在 Kotlin 的规则集里 —— 这就是 Kotlin **36 条**而不是 37 条的原因。

另一条规则的情况不同。Go 里未使用的 import 是编译错误，根本不存在；C/C++ 用的是 `#include`
而不是 import —— 这两种语言里没有「多余耦合」这件事，规则不适用。
Rust 里未使用的 `use` 声明只是一个**警告**，代码照样能编译；Rust 前端读 use 声明，
并把文件里没有再提到的那些名字标出来 —— 所以这条规则**在 Rust 上适用**，它在 Rust 的规则集里。
**度量层怎么读这些边**：`INHERIT` 边里只有**两端同族**的才算继承边（两个类之间，或两个契约之间）——
结构体满足接口是“守约”，不是继承，所以一个结构体不是它满足的那个接口的后代
（见《度量口径》§4 与 §11 第 31 条）。

### 4.4 JavaScript 的 `UNDERUTILIZED_INTERFACE`：用「导出」代替「接口」

JavaScript 里**没有接口语法**：`ts_model.js` 里的 `kind === 'INTERFACE'` 只有在 `ts.isInterfaceDeclaration` 为真时才成立，
而 `.js` 文件里不可能有接口声明。因此 `is_interface` 在 JavaScript 中**结构性恒为 0**，
这条规则以前在 JavaScript 上**永远不会命中**。

现在的判据是：

```
is_exported == 1 and fanin == 0 and nom >= 1
```

「是否导出」是**前端填的事实**：模型契约升到 `archanalyzer.model.v4`，类型多了一个 `exported`，
TypeScript / JavaScript / ArkTS 三个前端把它填上（其余五种语言暂不填，度量为 0）：
**`export` 修饰符**（`export class X`）与**文件末尾的导出语句**（`export { X }`、`export default X`）
两种写法都算数 —— 声明上没有修饰符时，导出语句就是暴露的唯一地方。
判据因此落在「**导出了却没有模块依赖它**」的类型上 —— 这正是 inFusion 帮助文档那句
「对外暴露但大量未被其他模块使用」在 JavaScript 上的样子。

**这条判据受分析范围限制**：「没有模块依赖它」说的是**本次分析的范围内**没有依赖。
一个被别的工程用着的导出类型，在单工程分析里同样算「没人用」——
这与 `UNUSED_MEMBERS` 的限制是同一条（见《度量口径》§11 第 4 条）。

## 5. 判定表达式语言

这个语言**没有脚本引擎**，只做数值比较与算术。它不能调用方法、不能访问文件、不能循环。

| 语法 | 说明 |
|---|---|
| `a > 5`, `a >= 5`, `a == 5`, `a != 5` | 比较 |
| ``and` / `or` / `not`` | 布尔组合（括号可分组） |
| ``+ - * /`` | 算术 |
| ``abs(x)`、`min(a,b)`、`max(a,b)`` | 内置函数（白名单） |
| ``few`、`very_high`` | 规则内定义的常量（`variables:` 段） |

## 6. 规则文件的形态

```yaml
rules:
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
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `id` | 是 | 规则的唯一标识，报告与 QDI 都用它 |
| `name` | 是 | 中英文名称 |
| `scope` | 是 | `TYPE` / `METHOD` / `PACKAGE`，决定在哪些实体上判定 |
| `condition` | 是 | 判定式；命中则产生一条缺陷 |
| `severity` | 是 | 默认严重度（`LOW` / `MEDIUM` / `HIGH` / `CRITICAL`） |
| `weight` | 是 | 进入 QDI 的权重 |
| `designProperties` | 是 | 缺陷影响的设计属性，用于按属性聚合 QDI |
| `advice` | 是 | 修复建议，写在报告里 |
| `severityBands` | 否 | 升级条件；从上到下取第一个命中的带 |

## 7. 缺陷怎么变成 QDI

```
单条缺陷的分数 = (严重度带的 score，或默认严重度的 rank) × (1 + 该缺陷的影响度) × 规则 weight
QDI total            = Σ 缺陷分数 × 质量模型里的缺陷权重（默认 1.0）
QDI 每千行代码       = 1000 × QDI total / LOC   （含注释与空行的代码行数）
QDI 每千有效行       = 1000 × QDI total / NLOC  （真正承载代码的行数）
```

缺陷的**影响度**是决定它的那个值越过阈值的比例，落在 0 与 1 之间。它从规则里成立的比较中读出：
说“值太大了”的比较优先于说“值太小了”的比较，等号不带影响度，阈值为 0 时没有比例可算。
因此一条缺陷的分数就是它所在带的分数乘以（1 + 影响度），报告把影响度和分数一起写出来。

`Severity` 的 rank：`LOW=1`、`MEDIUM=2`、`HIGH=3`、`CRITICAL=4`。
每条缺陷还带着 `designProperties`，它们映射到质量属性（如可理解性、可维护性、可复用性、可测试性），
因此报告能给出“这个项目的质量债务分布在哪里”。

inFusion 的指数除以代码行数，而它的行数含注释与空行，所以它公布的指数是两个数里较小的那个。机制分析
要求把两个分母都写出来：它们的差就是注释的量，而它会改变两个项目之间的比较。JSON 报告里
`normalizedPerKloc` 与 `normalizedPerKlocEffective` 并排放在 `totalLoc` 与
`totalEffectiveLoc` 旁边，页面上两者各占一张卡片。

报告还会说清某一种缺陷单个值多少。inFusion 对每一类缺陷给三列：缺陷数、单个的值、这一类的总值，
JSON 报告把它们放在 `byFlawImpact` 一节里。单个的值取该类各实例的均值，因为同一类的实例
可能带不同的严重度；当某一类只有一个严重度带（通常如此）时，均值就是单个缺陷的值。

## 8. 各语言的实测命中

下表是八个样例工程的实测结果（每个样例工程的缺陷总数见《语言前端设计报告》）。

| 坏味道 | Java | C/C++ | Python | TypeScript | JavaScript | ArkTS | Kotlin | Go | 合计 |
|---|---|---|---|---|---|---|---|---|---|
| `BLOB_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `BLOB_OPERATION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 |
| `COMPLEX_METHOD` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 |
| `CYCLIC_DEPENDENCIES` | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 |
| `DATA_CLASS` | 3 | 0 | 4 | 1 | 2 | 1 | 4 | 8 | 23 |
| `DATA_CLUMPS` | 0 | 0 | 2 | 4 | 0 | 0 | 5 | 0 | 11 |
| `DEEP_NESTING` | 0 | 0 | 1 | 1 | 0 | 0 | 1 | 1 | 4 |
| `DISTORTED_HIERARCHY` | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 1 | 3 |
| `DIVERGENT_CHANGE` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `DUPLICATED_CODE` | 0 | 0 | 0 | 2 | 0 | 0 | 2 | 2 | 6 |
| `EXCESSIVE_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `FEATURE_ENVY` | 8 | 0 | 9 | 11 | 6 | 1 | 4 | 2 | 41 |
| `GLOBAL_DATA_ACCESS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `GOD_CLASS` | 1 | 0 | 1 | 1 | 0 | 0 | 1 | 1 | 5 |
| `GOD_CLASS_INFUSION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `INTENSIVE_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `LONG_METHOD` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `LONG_PARAMETER_LIST` | 0 | 0 | 1 | 1 | 1 | 0 | 1 | 2 | 6 |
| `MESSAGE_CHAINS` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `MIDDLE_MAN` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 |
| `REFUSED_BEQUEST` | 0 | 0 | 0 | 0 | 1 | 0 | 2 | 0 | 3 |
| `SAP_BREAKER` | 1 | 0 | 1 | 1 | 0 | 1 | 6 | 0 | 10 |
| `SCHIZOPHRENIC_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `SHOTGUN_SURGERY` | 0 | 0 | 0 | 1 | 0 | 0 | 2 | 1 | 4 |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | 0 | 0 | 0 | 2 | 0 | 0 | 2 | 0 | 4 |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | 0 | 0 | 1 | 1 | 0 | 0 | 1 | 0 | 3 |
| `SIGNIFICANT_SIBLING_DUPLICATION` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `SPECULATIVE_GENERALITY` | 1 | 0 | 1 | 1 | 0 | 0 | 1 | 0 | 4 |
| `TRADITION_BREAKER` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 3 | 4 |
| `UNDERUTILIZED_INTERFACE` | 1 | 0 | 0 | 0 | 3 | 0 | 1 | 1 | 6 |
| `UNNECESSARY_COUPLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `UNSTABLE_DEPENDENCIES` | 2 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 3 |
| `UTILITY_CLASS` | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 |
| **合计** | 18 | 0 | 21 | 27 | 13 | 3 | 43 | 25 | 150 |

> 本轮 `REFUSED_BEQUEST` 的变化：判据改成**被继承成员里既没被使用也没被重写的那一份**，
> 不再是是非题。Kotlin 样例因此命中两条而不是一条：样例里的 `Repeater` 继承了父类的三个成员，
> 替换了其中一个、拒绝了另外两个（占比三分之二），而旧判据要求「一个什么都没用的子类」，
> 在它身上是安静的。JavaScript 样例命中一条，其余六个没有继承的样例仍然是零。
>
> 注：本表的数字是**逐条按当前代码重生成的报告核对过的**（`build/report-<lang>.json`），
> 每一列的合计也与同一份报告的缺陷条数对过。本表只放**命中数**：每种坏味道的出处与阈值出处见 §2，
> 各语言的判定式见 §4.1。
>
> 本轮的变化：新增的两条规则在样例上命中了 —— `SIGNIFICANT_INTERNAL_DUPLICATION` 3 条
> （Python 1、TypeScript 1、Kotlin 1），`BLOB_OPERATION` 1 条（Go 1）。
> `DISTORTED_HIERARCHY` 的宽度支（十个直接子类）在这些样例上没有增加命中：
> 八个样例里没有哪个类有十个直接子类。`COMPLEX_METHOD` 那一行**此前是错的** ——
> 它写的是 ArkTS 1、Go 2 且没有合计；实测是 ArkTS 1、Go 1，合计 2 条。
>
> 本轮 `SIGNIFICANT_EXTERNAL_DUPLICATION` 的变化：这条规则读的是**两个包**写着一样的那些代码行。
> 它在九种语言的规则样例上都命中：Java、TypeScript、JavaScript、ArkTS、Kotlin、Go 各两条，
> Python、C/C++、Rust 各四条（那三种语言里，耦合组与方法组的包也写着同一个块）—— 并且在八个
> 样例工程中的两个上命中：TypeScript 样例与 Kotlin 样例的 `billing` 包与 `shop` 包，各两条。
>
> 本轮 `SCHIZOPHRENIC_CLASS` 的变化：inFusion 的判据有三段（低内聚、定义大量接口、
> 被不同 client 使用），规则现在把三段都读进来，所以它在**八个样例工程上一个都不
> 命中**：旧判据的两处命中（Kotlin 1、Go 1）落在两个样例工程的上帝类上 —— 它们内聚
> 低、耦合高，却一个契约也不兑现，inFusion 的判据不认为它们是精神分裂的类。规则的
> 真值样例在九种语言上各报出一条。
>
> 注：Rust 在本表里没有一列：Rust 模块自己没有带真阳性的样例工程（见《语言前端设计报告》§2.9），
> 没有可测量的对象。
>
> 注：C/C++ 样例工程只有 1 个类、3 个成员，几乎没有可以命中的结构，所以为 0 条是正常的，不是前端不能用。
>
> 注：八个主样例里没有全局变量，所以 `GLOBAL_DATA_ACCESS` 在它们上面是 0 条。
> 专门为它写的样例（各前端的 `globals` / `globalsample` / `jglobalsample` 目录）上实测命中：
> ArkTS 1 条、C/C++ 1 条、Go 1 条、Kotlin 3 条、Python 1 条、TypeScript 1 条、JavaScript 1 条；
> Java 没有全局变量，不适用。

## 9. 新增或调整一条规则

1. 在相应的规则 YAML 里加一条 `rules:` 条目；
2. `id` 与已有规则不重名；`scope` 决定它在哪里判定；
3. 判定式里只能用**该作用域下已注册的度量 id**；
4. 若适用于多种语言，在**每个前端的规则集**里各加一条，判据不同就改阈值并在文件里写下理由；
5. 若不适用于某种语言（概念在该语言里不存在），**删掉它**并写明理由，不要留一条永远不命中的规则；
6. 在前端的规则测试里加一个断言，让判定式的变化落到测试里；
7. 在 [`../metric-definitions.md`](../metric-definitions.md) §9 补一行（规则 / 作用域 / 判定式 / 阈值出处）。

## 10. 已知取舍

1. **阈值为工程经验取值**，并非全部有文献依据。有出处的列在 §2 的「出处」列，没有的写「工具策略」。
2. **`DATA_CLUMPS` 的口径改过**：旧实现「属于全局泥团集合的参数个数」几乎必然触发（`String` 这种到处都有的类型也会进集合）；
   现在排除普遍类型、拉高门槛、并把度量改成「成组出现的参数组数」。
3. **`MESSAGE_CHAINS` 的阈值比文献基线严一档**（文献 NSD ≥ 4，本工具取 5），是为了压掉短链噪声。
4. **跨语言不共享阈值**：只共享模型与度量。
5. **`CYCLIC_DEPENDENCIES` 不是规则**：它是架构层直接产生的结构性缺陷，它的阈值（最小环长）在 `architecture.yml` 里。

---

## 11. 规则对照已知答案的准确度

一条判错的规则得被找出来。规则的真值是它该报出的实体集合，而一份缺陷已知的语料让这份真值有了实体：
标定用的语料由 `audit` 模块里的 `SeededCorpus` 写出，它里面的每个缺陷都是有意种下的。

| 语料里有什么 | 数量 |
|---|---|
| 语料的包数 | 39 |
| 植入的缺陷数 | 50 |
| Java 规则集的规则数 | 35 |
| 恰好只报出被植入那个缺陷的规则数 | 35 |
| 误报数 | 0 |
| 漏报数 | 0 |

这份语料的读法：

- 一包一个缺陷，各包之间互不依赖，因此报出了某个「本身没有缺陷」的包里实体的规则一定是错的；
- 各包局部变量的名字长度各不相同，因为一行代码的签名保留了标识符的长度：两个变量名等长的包会写出看起来一样的块，
  重复判据就会在彼此身上找到它；
- 包作用域的六个包是唯一互相依赖的一组，因为那个作用域的判据（稳定抽象原则、稳定依赖原则与外部重复）讲的就是包之间的依赖。

标定（`AccuracyCalibrationTest`）把前端的规则跑在语料上，再把发现与真值逐条比对。断言在两个方向上都是严格的：
规则报出真值没有命名的实体就是误报，测试失败；真值命名的缺陷没有规则报出就是漏报，测试同样失败。
语料够不到的规则被单独点名，因此没被测过的规则不会被当成「精确」报出来。

本工具的 `GLOBAL_DATA_ACCESS` 规则需要全局变量，而 Java 没有全局变量（静态字段属于它的类型，不属于整个程序），
所以它在一份 Python 语料上标定：两个模块，其中一个读另一个的全局变量。

这次标定被验证过确实是一次测量：拿走一条真值，测试失败（多报），把一个植入缺陷改弱，测试同样失败（漏报），还后 文件按字节恢复。

**它没有说的事情**：这份语料量的是 Java 规则集里的规则。另外八种语言在语言本身不同的地方判据也不同（§4），
那些判据还没有对照已知答案标定过。**度量**的准确度又是另一个问题：它由 `audit` 命令的准确性审计回答，而不是由这份语料回答。

