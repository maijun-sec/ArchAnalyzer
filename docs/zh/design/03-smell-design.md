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
| 坏味道 | **30 种** | 29 条规则 + 1 条架构层缺陷（包循环依赖） |
| 规则集 | 9 份 | core 三份（class / method / package）+ 每个前端一份 |
| 每份规则集的条数 | 28 / 28 / 29 / 29 / 29 / 29 / 29 / 27 | Go 少两条、C/C++ 少一条（见 §4.3） |

> inFusion 有 24 种坏味道，本工具多一条：包循环依赖在 inFusion 里是一类结构性缺陷，在这里与其它 29 条并列，计入同一个 QDI。

### 1.3 层级

```
规则引擎（core）
  ├─ 按作用域选实体：TYPE / METHOD / PACKAGE
  ├─ 评估布尔表达式（只做数值比较与算术）
  ├─ 结果：FlawInstance（规则 id / 名字 / 位置 / 严重度 / 分数 / 证据 / 判定轨迹 / 建议）
  └─ 架构层：包图的环（CYCLIC_DEPENDENCIES）不走规则，但同样计入 QDI
```

**判定轨迹**（trace）是这个设计里最重要的一件事：
每一条缺陷都带着它自己的判定式、实际值与阈值，报告里可以下钻到每一个子条件。
这是“可以被讨论”的技术条件。

## 2. 29 条规则清单

判定式一栏给的是 **Java 规则集**（core 的基准）；其余七种语言的差异见 §4。

| id | 名字 | 作用域 | 基准判定式（Java） | 严重度 | 权重 | 建议 | 设计属性 | 出处 | 阈值出处 |
|---|---|---|---|---|---|---|---|---|---|
| `GOD_CLASS` | 上帝类 (God Class) | TYPE | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | MEDIUM | 1.0 | 拆分职责 (Extract Class)，将不相关的数据访问移出 | [COHESION, COUPLING, SIZE_COMPLEXITY] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS_INFUSION` | 上帝类（inFusion 口径）(God Class, inFusion form) | TYPE | `woc > ${WOC_GOD_CLASS} and tcc < ${TIGHT_COHESION} and cpfd >= ${CPFD_MANY}` | MEDIUM | 1.0 | 按职责拆分这个类型（Extract Class），把不相关的数据访问分开 | [COHESION, COUPLING, SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 God Class（CPFD 多 ∧ WOC > 65 ∧ TCC < 1/3）；机制分析指出两套判据并存、各自标定 | 工具文档（baselines/academic-baseline.yml）：WOC_GOD_CLASS=65、TIGHT_COHESION=0.333（均出自 inFusion 帮助文档）、CPFD_MANY=3（帮助文档只写「多」，数值是本工具自定） |
| `BLOB_CLASS` | 臃肿类 (Blob Class) | TYPE | `loc > ${LOC_BLOB_CLASS} and cyclo > 100` | MEDIUM | 0.7 | 按职责拆分类，或将大方法提取为独立方法 | [SIZE_COMPLEXITY] | inFusion 帮助文档 v1.8.0 Blob Class（体量大 + 圈复杂度高 + 嵌套深） | 学术基线（baselines/academic-baseline.yml）：LOC_BLOB_CLASS=1000；圈复杂度阈值由本工具标定 |
| `DATA_CLASS` | 数据类 (Data Class) | TYPE | `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | LOW | 0.4 | 将行为移入数据类，或用 Record 替代 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `SCHIZOPHRENIC_CLASS` | 精神分裂的类 (Schizophrenic Class) | TYPE | `tcc < 0.2 and cbo > 10` | MEDIUM | 0.8 | 将不同职责分割到其他类中 | [COHESION, COUPLING] | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用） | 本工具标定（inFusion 未给出数值） |
| `DISTORTED_HIERARCHY` | 扭曲的层次 (Distorted Hierarchy) | TYPE | `dit > ${DEPTH_HIERARCHY_MAX}` | MEDIUM | 0.6 | 减少继承深度并增加层次宽度 | [HIERARCHIES] | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `UNDERUTILIZED_INTERFACE` | 未充分利用的接口 (Underutilized Interface) | TYPE | `is_interface == 1 and fanin == 0 and nom >= 1` | LOW | 0.3 | 未被外部使用的接口不应预先提供 | [ENCAPSULATION] | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `EXCESSIVE_COUPLING` | 过度耦合 (Excessive Coupling) | TYPE | `cbo > 20` | MEDIUM | 0.7 | 引入抽象层，提取并封装被依赖的操作 | [COUPLING] | inFusion 帮助文档 v1.8.0 Intensive Coupling（调用大量外部方法，且集中于少数几个类） | 本工具标定（inFusion 未给出数值） |
| `DATA_CLUMPS` | 数据泥团 (Data Clumps) | TYPE | `clump_params >= 2` | MEDIUM | 0.8 | 将成组出现的参数提取为对象 (Extract Class)，让它们成为一个类型 | [COUPLING, ENCAPSULATION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Data Clumps；Fowler《Refactoring》 Data Clumps | 学术基线：项集大小 2~4、支持度 ≥3；本工具按「同一组参数出现于几个成员」标定 |
| `REFUSED_BEQUEST` | 被拒绝的继承 (Refused Bequest) | TYPE | `ancestors >= 1 and inherited_fields > 0 and inherited_used == 0 and inherited_ops_used == 0` | MEDIUM | 0.9 | 子类并未使用父类的状态，应改用组合或接口 | [HIERARCHIES, COHESION] | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` | 传统破坏者 (Tradition Breaker) | TYPE | `noo_superclass >= 1 and nnew == 0` | LOW | 0.4 | 子类只重写父类行为却没有贡献任何新东西，应重新设计继承关系 | [HIERARCHIES] | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `MIDDLE_MAN` | 中间人 (Middle Man) | TYPE | `nom >= 2 and delegations >= nom - 1` | LOW | 0.4 | 此类只做转发，应删除它并让调用方直接依赖真正的提供方 | [COHESION] | Fowler《Refactoring》 Middle Man（几乎全部方法都转交给另一个类） | 本工具标定（Fowler 未给出数值） |
| `UTILITY_CLASS` | 工具类 (Utility Class) | TYPE | `nom >= 3 and nstatic == nom and noa == 0` | LOW | 0.3 | 全部为静态成员且没有状态的类难以被替换，应改为真正的职责 | [COHESION] | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `DUPLICATED_CODE` | 重复代码 (Duplicated Code) | TYPE | `dup_lines >= 10` | MEDIUM | 0.9 | 抽取公共部分 (Extract Method / Extract Class) | [SIZE_COMPLEXITY, COHESION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `SIGNIFICANT_SIBLING_DUPLICATION` | 显著兄弟重复 (Significant Sibling Duplication) | TYPE | `dup_lines_sibling >= 10` | MEDIUM | 0.8 | 把两个兄弟写重的部分上提到共同的父类 (Pull Up)，或抽取为共享的辅助类型 | [SIZE_COMPLEXITY, COHESION, HIERARCHIES] | inFusion 帮助文档 v1.8.0 三型重复之一（兄弟重复 Significant Sibling Duplication）；Lanza & Marinescu 2006 Duplicated Code（跨类重复） | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「兄弟」的读法（共享同一个直接父类型）是本工具自定 |
| `DIVERGENT_CHANGE` | 发散式修改 (Divergent Change) | TYPE | `nom >= 8 and client_classes >= 5` | MEDIUM | 0.8 | 按职责拆分类，或把不同客户端的需求交给不同的协作者 | [COHESION, SIZE_COMPLEXITY] | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `SPECULATIVE_GENERALITY` | 夸夸其谈的通用性 (Speculative Generality) | TYPE | `nom >= 8 and unused_members >= 5` | LOW | 0.4 | 删除没有人使用的成员，只保留真正被调用到的那些 | [SIZE_COMPLEXITY] | Fowler《Refactoring》 Speculative Generality（为永远不会出现的需求预留的抽象） | 本工具标定（Fowler 未给出数值） |
| `SHOTGUN_SURGERY` | 霰弹式修改 (Shotgun Surgery) | TYPE | `shared_attributes >= 2 and noa >= 3` | MEDIUM | 0.9 | 把需要一起修改的数据收拢到一个地方，或改用回调/事件把改动点集中起来 | [COUPLING, COHESION] | Fowler《Refactoring》 Shotgun Surgery；inFusion 帮助文档 v1.8.0 Shotgun Surgery | 本工具标定（inFusion 未给出数值） |
| `UNNECESSARY_COUPLING` | 多余耦合 (Unnecessary Coupling) | TYPE | `unused_imports >= 1` | LOW | 0.3 | 删除没有被用到的 import | [COUPLING] | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` | 全局数据访问 (Global Data Access) | TYPE | `cross_package_global_accesses >= 1` | MEDIUM | 0.4 | 把全局变量收进它所属的模块，不要从别的包直接读它 | [COUPLING] | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `FEATURE_ENVY` | 特性依恋 (Feature Envy) | METHOD | `fdp <= ${FEW} and atfd > ${FEW} and laa < ${TIGHT_COHESION}` | MEDIUM | 1.0 | 将方法移动到它最常访问的类中 (Move Method / Move Field) | [COUPLING, COHESION] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线（baselines/academic-baseline.yml）：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `INTENSIVE_COUPLING` | 过度紧密耦合 (Intensive Coupling) | METHOD | `atfd > 10 and fdp <= 3` | MEDIUM | 0.8 | 将外部依赖提取并抽象到提供方类中 | [COUPLING] | inFusion 帮助文档 v1.8.0 Intensive Coupling | 本工具标定（inFusion 未给出数值） |
| `LONG_METHOD` | 过长方法 (Long Method) | METHOD | `loc > 80` | LOW | 0.4 | 提取方法 (Extract Method) | [SIZE_COMPLEXITY] | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `COMPLEX_METHOD` | 复杂方法 (Complex Method) | METHOD | `cyclo > 20` | LOW | 0.4 | 提取方法 (Extract Method)，或用更简单的控制结构重写 | [SIZE_COMPLEXITY] | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `LONG_PARAMETER_LIST` | 过长参数列表 (Long Parameter List) | METHOD | `nparam > 5` | LOW | 0.4 | 将参数打包为对象 (Introduce Parameter Object) | [COUPLING, ENCAPSULATION] | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` | 过长的消息链 (Message Chains) | METHOD | `chain_length >= 5` | MEDIUM | 0.8 | 缩短调用链，让中间对象提供真正需要的服务 | [COUPLING, ENCAPSULATION] | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `DEEP_NESTING` | 过深的嵌套 (Deep Nesting) | METHOD | `max_nesting >= 4` | MEDIUM | 0.7 | 用卫语句或提取方法降低嵌套层次 (Replace Nested Conditional with Guard Clause) | [SIZE_COMPLEXITY, COHESION] | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `SAP_BREAKER` | 破坏稳定抽象原则 (SAP Breaker) | PACKAGE | `ce + ca > 0 and abs(a + if - 1) > 0.3` | MEDIUM | 1.0 | 稳定的包应当是抽象的，抽取接口以提升抽象度 | [COUPLING, ENCAPSULATION] | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `UNSTABLE_DEPENDENCIES` | 不稳定依赖 (Unstable Dependencies) | PACKAGE | `ce + ca > 0 and if <= max_dep_if` | MEDIUM | 0.5 | 检查依赖层次，稳定的包不应依赖不稳定的包 | [COUPLING] | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |

## 3. 严重度带

严重度带是“同一条规则、不同程度”的分级：基准判据命中就是规则的默认严重度，
满足带条件时升级。带里的 `score` 是进入 QDI 的连续分。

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
| `DIVERGENT_CHANGE` \| `nom >= 15 and client_classes >= 12` \| HIGH | 3.0 | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `FEATURE_ENVY` \| `atfd > 15 and laa < 0.2` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线（baselines/academic-baseline.yml）：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `LONG_METHOD` \| `loc > 150` \| MEDIUM | 2.0 | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| `loc > 300` \| HIGH | 3.0 | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `COMPLEX_METHOD` \| `cyclo > 40` \| MEDIUM | 2.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `COMPLEX_METHOD` \| `cyclo > 80` \| HIGH | 3.0 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `LONG_PARAMETER_LIST` \| `nparam > 8` \| MEDIUM | 2.0 | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` \| `chain_length >= 7` \| HIGH | 3.0 | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `SAP_BREAKER` \| `abs(a + if - 1) > 0.5` \| HIGH | 3.0 | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `UNSTABLE_DEPENDENCIES` \| `if < max_dep_if` \| HIGH | 3.0 | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |

## 4. 跨语言差异

### 4.1 差异总览

29 条规则里，**17 条在八种语言中判据完全一致**，9 条因语言语义不同而改了判据，另有 3 条不在全部八种语言里（一条是“Go 不适用、直接删除”，一条是“Go 与 C/C++ 不适用”，一条是“Java 不适用”）。

| 规则 | 语言 | 判定式 |
|---|---|---|
| `GOD_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Go \| `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS` \| Kotlin \| `wmc >= ${VERY_HIGH} and afd > 2 and tcc < ${TIGHT_COHESION}` | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、TIGHT_COHESION=1/3（Lanza & Marinescu 2006）；**`afd` 阈值按 Kotlin 标定为 2**：编译器为每个属性写一个访问器，访问器是类的成员，而 AFD 以成员数为分母，访问器会把平均值摊薄 |
| `DATA_CLASS` \| Java / TypeScript \| `noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| C/C++ / Python / Go \| `noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| JavaScript \| `noa >= 3 and nom_acc >= 2 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| ArkTS \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 1 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLASS` \| Kotlin \| `noa >= 3 and nom_acc >= 3 and nom_nonacc <= 2 and wmc_sub <= 3` | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DISTORTED_HIERARCHY` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `dit > ${DEPTH_HIERARCHY_MAX}` | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `DISTORTED_HIERARCHY` \| Go \| `dit > 2` | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `UNDERUTILIZED_INTERFACE` \| Java / TypeScript / ArkTS / Kotlin / Go \| `is_interface == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `UNDERUTILIZED_INTERFACE` \| JavaScript \| `is_exported == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用）；JavaScript 没有接口语法，判据落在**导出的类型**上 | 本工具标定（inFusion 未给出数值）；「是否导出」是前端填的事实（读 `export` 修饰符），见 §4.4 |
| `UNDERUTILIZED_INTERFACE` \| C/C++ / Python \| `is_abstract == 1 and fanin == 0 and nom >= 1` | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `REFUSED_BEQUEST` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `ancestors >= 1 and inherited_fields > 0 and inherited_used == 0 and inherited_ops_used == 0` | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `REFUSED_BEQUEST` \| Go \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `noo_superclass >= 1 and nnew == 0` | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` \| Go \| `is_interface == 1 and noi >= 1 and nnew == 0` | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `UTILITY_CLASS` \| Java / C/C++ / Python / TypeScript / JavaScript / ArkTS / Kotlin \| `nom >= 3 and nstatic == nom and noa == 0` | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `UTILITY_CLASS` \| Go \| `nom >= 3 and noa == 0` | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `LONG_METHOD` \| Java / C/C++ / TypeScript / JavaScript / Kotlin \| `loc > 80` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| Python / Go \| `loc > 70` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_METHOD` \| ArkTS \| `loc > 120` | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_PARAMETER_LIST` \| Java / C/C++ / TypeScript / JavaScript / ArkTS \| `nparam > 5` | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `LONG_PARAMETER_LIST` \| Python / Kotlin / Go \| `nparam > 4` | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `DEEP_NESTING` \| Java / C/C++ / TypeScript / JavaScript / ArkTS / Kotlin \| `max_nesting >= 4` | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `DEEP_NESTING` \| Python / Go \| `max_nesting >= 3` | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `UNNECESSARY_COUPLING` \| Java / Python / Kotlin / TypeScript / JavaScript / ArkTS \| `unused_imports >= 1` | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `UNNECESSARY_COUPLING` \| Go / C/C++ \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` \| Python / Kotlin / TypeScript / JavaScript / ArkTS / Go / C/C++ \| `cross_package_global_accesses >= 1` | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `GLOBAL_DATA_ACCESS` \| Java \| `—（该语言不适用）` | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |

### 4.2 每条差异的理由

1. **`DATA_CLASS`** —— 判据靠 `nom_acc`（访问器数）区分“数据类”与“有行为的类”。
   Java / TypeScript 的访问器惯例完整（`getX` / `setX` / `isX`），所以要求 `nom_acc >= 4`；
   JavaScript 的访问器惯例不稳（常用 `obj.x` 直接访问字段），访问器数量偏少，阈值降到 `nom_acc >= 2`；
   ArkTS 的 `struct` 被改写成类，字段更多、行为更少，改用 `nom_acc >= 3 and nom_nonacc <= 1`；
   Kotlin 的 `val` / `var` 属性不是方法访问器，`data class` 是明确的数据类，故 `nom_acc >= 3`；
   C/C++ 的属性通常是公开的，所以判据取的是 inFusion 表述里「大量 public 属性」那一支，判据里没有 `nom_acc` 这一项 —— C/C++ 的访问器现在也认了（只读写本类一个字段、此外什么都不做的成员），但判据不用它；Python 的访问器是 `@property`，判据同样按状态与行为来判。
2. **`DEEP_NESTING`** —— Python 与 Go 的嵌套深度更容易到 3（包裹表达式、多分叉的 `if`），阈值从 4 降到 3，否则每个不样的层嵌套都报。
3. **`DISTORTED_HIERARCHY`** —— Go 的继承只表示接口嵌入，层次天然浅；`dit > ${DEPTH_HIERARCHY_MAX}` 在 Go 上几乎不可能命中，故改为 `dit > 2`。
4. **`LONG_METHOD`** —— Python / Go 的缩进式排版让「行数」更密，阈值从 80 降到 70；ArkTS 的 UI 声明式写法自然就长，阈值提到 120。
5. **`LONG_PARAMETER_LIST`** —— Python / Kotlin / Go 常用关键字参数传货，阈值从 5 降到 4。
6. **`REFUSED_BEQUEST`** —— Go 无实现继承，**删除**（详见 §4.3）。
7. **`TRADITION_BREAKER`** —— Go 没有“覆盖了父类的方法”这个事（接口嵌入不算覆盖），故用 `is_interface == 1 and noi >= 1`（一个只转发了别的接口的接口）代替 `noo_superclass >= 1`；其余七种语言用 `noo_superclass` 而不是 `noo`，因为实现接口不等于继承行为。
8. **`UNDERUTILIZED_INTERFACE`** —— C/C++ 与 Python 没有 Java 式的 interface，改用 `is_abstract == 1`；JavaScript 也没有 interface，改用**导出的类型**（`is_exported == 1`，见 §4.4）；其余五种用 `is_interface == 1`。
9. **`UTILITY_CLASS`** —— Go 的包级函数不属于任何类，“全是静态方法”的判据无法成立，故 Go 只保留 `nom >= 3 and noa == 0`。
10. **`UNNECESSARY_COUPLING`** —— Go 的未使用 import 是编译错误，C/C++ 用的是 `#include` 不是 import，这两种语言里没有「多余耦合」这件事，规则不适用。
11. **`GLOBAL_DATA_ACCESS`** —— Java **没有全局变量**：文件作用域的字段不是合法的 Java，类的静态字段是那个类的属性（模型里本来就有）。所以这条规则不在 Java 的规则集里。
12. **`GOD_CLASS`** —— Kotlin 的 `afd` 阈值从 5 降到 2：编译器为每个属性写一个访问器，
    访问器是类的成员，而 AFD 以成员数为分母，访问器会把平均值摊薄；其余七种语言用 `${FEW}`（=5）。
    **这一条此前没有写进本节** —— 本轮逐条核对规则文件时发现（Kotlin 的 `afd` 阈值与其余七种语言不同），本轮补上。

### 4.3 Go 为什么少一条：`REFUSED_BEQUEST`

Go 的类型系统没有“实现继承”：一个类不能继承另一个类的实现。
Go 里的 `INHERIT` 边只表示“接口嵌入”，以及**隐式满足接口**（方法集对上就算满足 ——
前端把这件事也记成继承边，因为源码确实那么说）：

```go
type Reader interface { Read(p []byte) (int, error) }
type FileReader struct{ f *os.File }   // 不继承 Reader，而是包含它的方法
```

这样的代码不可能“拒绝继承”——它没有继承任何状态，也没有需要重写什么。
若硬把这条规则留下来，它就会是一条**永远不会命中的死规则**。
因此 Go 的规则集是 **27 条**，而不是 29 条。
删除一条不适用的规则、并把理由写进文档，比“保留一条不可能命中的规则”更实在。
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
单条缺陷的分数 = (严重度带的 score，或默认严重度的 rank) × 规则 weight
QDI total            = Σ 缺陷分数 × 质量模型里的缺陷权重（默认 1.0）
QDI 每千行代码       = 1000 × QDI total / LOC   （含注释与空行的代码行数）
QDI 每千有效行       = 1000 × QDI total / NLOC  （真正承载代码的行数）
```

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
| `COMPLEX_METHOD` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线（baselines/academic-baseline.yml）：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `CYCLIC_DEPENDENCIES` | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 |
| `DATA_CLASS` \| 3 \| 0 | 4 | 1 | 2 | 1 | 4 | 8 | 23 | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `DATA_CLUMPS` \| 0 \| 0 | 2 | 4 | 0 | 0 | 5 | 0 | 11 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Data Clumps；Fowler《Refactoring》 Data Clumps | 学术基线：项集大小 2~4、支持度 ≥3；本工具按「同一组参数出现于几个成员」标定 |
| `DEEP_NESTING` \| 0 \| 0 | 1 | 1 | 0 | 0 | 1 | 1 | 4 | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `DISTORTED_HIERARCHY` \| 0 \| 0 | 0 | 0 | 0 | 0 | 2 | 1 | 3 | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线（baselines/academic-baseline.yml）：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `DIVERGENT_CHANGE` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `DUPLICATED_CODE` \| 0 \| 0 | 0 | 2 | 0 | 0 | 2 | 2 | 6 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `FEATURE_ENVY` \| 8 \| 0 | 9 | 11 | 6 | 1 | 4 | 2 | 41 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线（baselines/academic-baseline.yml）：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS` \| 1 \| 0 | 1 | 1 | 0 | 0 | 1 | 1 | 5 | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线（baselines/academic-baseline.yml）：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GLOBAL_DATA_ACCESS` \| 0 \| 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data） | 结构判定，无阈值 |
| `INTENSIVE_COUPLING` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 | inFusion 帮助文档 v1.8.0 Intensive Coupling | 本工具标定（inFusion 未给出数值） |
| `LONG_METHOD` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `LONG_PARAMETER_LIST` \| 0 \| 0 | 1 | 1 | 1 | 0 | 1 | 2 | 6 | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `MIDDLE_MAN` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 0 | 1 | Fowler《Refactoring》 Middle Man（几乎全部方法都转交给另一个类） | 本工具标定（Fowler 未给出数值） |
| `REFUSED_BEQUEST` \| 0 \| 0 | 0 | 0 | 1 | 0 | 1 | 0 | 2 | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `SAP_BREAKER` \| 1 \| 0 | 1 | 1 | 0 | 1 | 6 | 0 | 10 | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `SCHIZOPHRENIC_CLASS` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用） | 本工具标定（inFusion 未给出数值） |
| `SHOTGUN_SURGERY` \| 0 \| 0 | 0 | 1 | 0 | 0 | 2 | 1 | 4 | Fowler《Refactoring》 Shotgun Surgery；inFusion 帮助文档 v1.8.0 Shotgun Surgery | 本工具标定（inFusion 未给出数值） |
| `SIGNIFICANT_SIBLING_DUPLICATION` \| 0 \| 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | inFusion 帮助文档 v1.8.0 三型重复之一（兄弟重复 Significant Sibling Duplication）；Lanza & Marinescu 2006 Duplicated Code（跨类重复） | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「兄弟」的读法（共享同一个直接父类型）是本工具自定 |
| `SPECULATIVE_GENERALITY` \| 1 \| 0 | 1 | 1 | 0 | 0 | 1 | 0 | 4 | Fowler《Refactoring》 Speculative Generality（为永远不会出现的需求预留的抽象） | 本工具标定（Fowler 未给出数值） |
| `TRADITION_BREAKER` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 3 | 4 | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `UNDERUTILIZED_INTERFACE` \| 1 \| 0 | 0 | 0 | 3 | 0 | 1 | 1 | 6 | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值） |
| `UNNECESSARY_COUPLING` \| 0 \| 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值 |
| `UNSTABLE_DEPENDENCIES` \| 2 \| 0 | 0 | 0 | 0 | 0 | 1 | 0 | 3 | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |
| `UTILITY_CLASS` \| 0 \| 0 | 0 | 0 | 0 | 0 | 1 | 1 | 2 | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| **合计** | **18** | **0** | **20** | **24** | **13** | **3** | **41** | **26** | **145** |

> 注：本表的数字是**逐条按当前代码重生成的报告核对过的**（`build/report-<lang>.json`）。两处变化：
> JavaScript 的 `UNDERUTILIZED_INTERFACE` 从 0 条变成 **3 条**（§4.4 的「导出」标记生效了）；
> Kotlin 的 `SAP_BREAKER` 从 5 条变成 **6 条** —— 这是上一轮遗留的**陈旧数字**，本轮按实测改正。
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
