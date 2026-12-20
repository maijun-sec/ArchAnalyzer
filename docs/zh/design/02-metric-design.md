> [../../en/design/02-metric-design.md](../../en/design/02-metric-design.md) | **中文**

# 指标设计报告

## 1. 总体设计

### 1.1 一句话

**度量层只读模型，不读源码。** 前端把源码投影成语言无关的中间模型（类型 / 属性 / 成员 + 五类边），
度量层在这个模型上算 110 个指标。语言差异全部落在前端与外置的规则文件里，**度量层对语言完全无感**。
这条边界是整个多语言设计的地基：换一种语言不需要重写任何一个度量。

### 1.2 四种作用域

每个度量计算器都声明自己属于哪个作用域，规则条件里能引用哪些 id 由作用域决定。

| 作用域 | 计算器数 | 说明 | 规则的典型判据 |
|---|---|---|---|
| `TYPE` | 70 | 面向一个类型（类 / 接口 / 结构体） | `wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}` |
| `METHOD` | 15 | 面向一个行为实体（方法 / 函数 / 自由函数） | `atfd > 5 and laa < 0.333` |
| `PACKAGE` | 15 | 面向一个包（目录 / 命名空间） | `ce + ca > 0 and abs(a + if - 1) > 0.3` |
| `SYSTEM` | 15 | 面向整个系统 | 无（只进报告，不进判定） |

合计 **117 个度量计算器、113 个不重复的度量 id**。
id 少于计算器，是因为**同一个 id 可以存在于多个作用域**：规则按自身作用域自动取对应实现，
因此方法级规则可以写 `cyclo > 20`，类型级规则可以写同样的 `cyclo > 20`，两边说的不是一回事。

### 1.3 十三个实现分组

度量计算器按主题分住在十三个实现类里（`core/metrics/impl/`）：

| 实现类 | 主题 | 计算器数 |
|---|---|---|
| `SizeMetrics` | SIZE 族 | 13 |
| `CohesionMetrics` | COHESION 族 | 7 |
| `CouplingMetrics` | COUPLING 族 | 16 |
| `InheritanceMetrics` | INHERITANCE 族 | 7 |
| `MethodShapeMetrics` | 形态族 | 12 |
| `RelationShapeMetrics` | 关系族 | 20 |
| `CrossProceduralMetrics` | 跨过程族 | 9 |
| `PackageShapeMetrics` | 包形态族 | 6 |
| `SystemShapeMetrics` | 系统族 | 15 |
| `TypeMetrics` | 类型标记族 | 5 |
| `VisibilityMetrics` | 可见性族 | 1 |
| `ImportMetrics` | 导入族 | 1 |
| `GlobalDataMetrics` | COUPLING 族 | 3 |

### 1.4 证据从哪来：模型里的五类边

度量不重新扫描成员集合，**只读模型里的边**。

| 边 | 含义 | 谁产出 |
|---|---|---|
| `CALL` | 成员调用成员 | 前端 |
| `REFER` | 实体在签名或体里点名了一个类型 | 前端 |
| `INHERIT` | 类型继承类型 | 前端 |
| `ACCESS` | 成员读了或写了别的类型的属性 | 前端 |
| `GLOBAL_ACCESS` | 成员读了或写了某个全局变量 | 前端 |

`MetricContext` 在分析开始时建一次索引，五条度量链路共用。
修一处，五处同时变准 —— 这是 2025 年那次指标准确性审计的核心结论。

## 2. 完整指标清单（117 个计算器）

下表按实现分组排列。**口径**一栏来自 [`../metric-definitions.md`](../metric-definitions.md)，
**出处**是文献来源，**偏差**是本实现有意为之、与文献不同的地方。

| 分组 | id | 作用域 | 口径 | 出处 | 偏差 | 实现类 |
|---|---|---|---|---|---|---|
| SIZE 族 | `NOM` | TYPE | 类型声明的成员数 | Lanza & Marinescu 2006 | 含构造器；Python 的模块函数不在类型上 | `SizeMetrics.Nom` |
| SIZE 族 | `NOA` | TYPE | 类型声明的属性数 | Lanza & Marinescu 2006 | 枚举常量计入属性 | `SizeMetrics.Noa` |
| SIZE 族 | `NOPUBM` | TYPE | public 方法数 | inFusion 帮助文档 v1.8.0（缺陷预测文献中亦作 NPM） | Python 无访问修饰符，该值恒等于 `NOM` | `SizeMetrics.NoPubM` |
| SIZE 族 | `NOM_ACC` | TYPE | 访问器成员数 | Lanza & Marinescu 2006 | 访问器识别由前端负责：Java 认 get/set/is/has 与同名无参方法；Python 认 ``property`；**C/C++ 目前不识别**（见 §11） | `SizeMetrics.NomAccessor` |
| SIZE 族 | `NOM_NONACC` | TYPE | 非访问器成员数 | Lanza & Marinescu 2006 | 同上 | `SizeMetrics.NomNonAccessor` |
| SIZE 族 | `WMC` | TYPE | 各成员圈复杂度之和 | Chidamber & Kemerer 1994 | 含静态方法与构造器 | `SizeMetrics.Wmc` |
| SIZE 族 | `WMC_SUB` | TYPE | 去掉访问器后的复杂度之和 | Lanza & Marinescu 2006（God Class 判据的 WMC_sub） | 同上 | `SizeMetrics.WmcNonAccessor` |
| SIZE 族 | `CYCLO` | TYPE | 类型级圈复杂度之和 | McCabe 1976 | 与 `WMC` 同值，两个名字都给出 | `SizeMetrics.Cyclo` |
| SIZE 族 | `WOC` | TYPE | 与 `WMC` 同值的第二个名字 | Lanza & Marinescu 2006（God Class 用的 WOC = WMC + DIT） | **本实现只给了 WMC 一半**：未加 DIT 项 | `SizeMetrics.Woc` |
| SIZE 族 | `CYCLO` | METHOD | 类型级圈复杂度之和 | McCabe 1976 | 与 `WMC` 同值，两个名字都给出 | `SizeMetrics.MethodCyclo` |
| SIZE 族 | `LOC` | TYPE | 成员跨的物理行数 | inFusion 指标金字塔（Lanza & Marinescu 2006 提出） | 含声明行与闭合花括号行 | `SizeMetrics.Loc` |
| SIZE 族 | `NOC` | PACKAGE | 包内类型数 / 含子包的类型数 | Henry & Kafura 1981（包内类数） | — | `SizeMetrics.Noc` |
| SIZE 族 | `NOC_TREE` | PACKAGE | 包内类型数 / 含子包的类型数 | Henry & Kafura 1981（包内类数） | — | `SizeMetrics.NocTree` |
| COHESION 族 | `TCC` | TYPE | 共享实例变量的成员对 / 全部成员对 | Lanza & Marinescu 2006 | 分母是参与分析的实例方法数（去静态、去构造器） | `CohesionMetrics.Tcc` |
| COHESION 族 | `LCC` | TYPE | 在 TCC 的关系上再加「互相调用」与「互读对方类型的属性」 | Lanza & Marinescu 2006 | 旧实现只算前两种，LCC 系统性偏低；本实现补齐第三种 uses 关系 | `CohesionMetrics.Lcc` |
| COHESION 族 | `CM_PAIRS` | TYPE | 直接相关的成员对数 | Lanza & Marinescu 2006（CM 家族） | — | `CohesionMetrics.CohesivePairs` |
| COHESION 族 | `CM` | TYPE | 与至少一个其他成员相关的成员数 | Lanza & Marinescu 2006（CM） | — | `CohesionMetrics.CohesiveMembers` |
| COHESION 族 | `NCM` | TYPE | 与谁都不相关的成员数 | Lanza & Marinescu 2006（NCM） | — | `CohesionMetrics.NonCohesiveMembers` |
| COHESION 族 | `LCOM` | TYPE | 1 − LCC | Lanza & Marinescu 2006（LCOM = 1 − LCC 口径） | **不是** Hitz-Montazeri 的 LCOM，也**不是** Briand 的 LCOM\*；为免误导另给 `LCOM_H` | `CohesionMetrics.LackOfCohesion` |
| COHESION 族 | `LCOM_H` | TYPE | NCM / 参与分析的成员数 | Hitz & Montazeri 1996 | 与 `NCM` 同源，只是归一化 | `CohesionMetrics.LackOfCohesionH` |
| COUPLING 族 | `ATFD` | METHOD | 访问到的外部属性数 | Lanza & Marinescu 2006 | 直接读字段与经 getter 读同权 | `CouplingMetrics.Atfd` |
| COUPLING 族 | `FDP` | METHOD | 提供外部属性的类型数 | Lanza & Marinescu 2006 | — | `CouplingMetrics.Fdp` |
| COUPLING 族 | `LAA` | METHOD | 自身属性数 / 访问到的全部属性数 | Lanza & Marinescu 2006 | 「自身」含祖先的属性 | `CouplingMetrics.Laa` |
| COUPLING 族 | `CBO` | TYPE | 双向耦合：调用的类型 ∪ 签名点名的类型 ∪ 继承的类型 ∪ 读了其数据的类型 ∪ 调用了本类型方法的类型 | Chidamber & Kemerer 1994 | **不计入「在别人签名里被点名」**：否则一个到处被用的枚举会得到 100+ 的耦合度，那是使用不是耦合；「有多少人在用我」由 `FANIN` 承担 | `CouplingMetrics.Cbo` |
| COUPLING 族 | `FANOUT` | TYPE | 本类型依赖的类型数 | Chidamber & Kemerer 1994 | 与 CBO 的出边口径一致（含 REFER） | `CouplingMetrics.FanOut` |
| COUPLING 族 | `FANIN` | TYPE | 依赖本类型的类型数 | Chidamber & Kemerer 1994 | 计入 REFER 与 INHERIT：否则只出现在别人签名里的接口会被误判成没人用 | `CouplingMetrics.FanIn` |
| COUPLING 族 | `CALLERS` | METHOD | 调用本方法的**不同方法**数 | 本工具自定义 | 语义是「高扇入瓶颈」，**不是**霰弹式修改；后者见类型级 `SHARED_ATTRIBUTES` | `CouplingMetrics.Callers` |
| COUPLING 族 | `UNUSED_IMPORTS` | TYPE | 文件里没有被用到的 import 数 | inFusion 帮助文档 v1.8.0 Unnecessary Coupling 所依据的事实 | 判定口径见《度量口径》§0.7；Go 与 C/C++ 不适用 | `ImportMetrics.UnusedImports` |
| COUPLING 族 | `GAGD` | TYPE | 成员读到的不同全局变量数 | inFusion 帮助文档 v1.8.0 GAGD（Global Access of Global Data） | 判定口径见《度量口径》§0.8；Java 不适用 | `GlobalDataMetrics.Gagd` |
| COUPLING 族 | `GLOBAL_ACCESSES` | METHOD | 成员读到的不同全局变量数 | 本工具自定义 | 判定口径见《度量口径》§0.8；Java 不适用 | `GlobalDataMetrics.GlobalAccesses` |
| COUPLING 族 | `CROSS_PACKAGE_GLOBAL_ACCESSES` | TYPE | 成员读到的、属于别的包的全局变量数 | 本工具自定义 | `GLOBAL_DATA_ACCESS` 判据所依据的事实；判定口径见《度量口径》§0.8 | `GlobalDataMetrics.CrossPackageGlobalAccesses` |
| COUPLING 族 | `AFD` | TYPE | ΣATFD / 参与分析的成员数 | Lanza & Marinescu 2006（God Class 判据） | 分母改为实例方法数，不再是全部成员 | `CouplingMetrics.Afd` |
| COUPLING 族 | `ATFD_MAX` | TYPE | 方法级指标的聚合 | Lanza & Marinescu 2006 | `LAA_MIN` 只在至少碰过一个属性的方法里取最小值 | `CouplingMetrics.AtfdMax` |
| COUPLING 族 | `FDP_MAX` | TYPE | 方法级指标的聚合 | Lanza & Marinescu 2006 | `LAA_MIN` 只在至少碰过一个属性的方法里取最小值 | `CouplingMetrics.FdpMax` |
| COUPLING 族 | `LAA_MIN` | TYPE | 方法级指标的聚合 | Lanza & Marinescu 2006 | `LAA_MIN` 只在至少碰过一个属性的方法里取最小值 | `CouplingMetrics.LaaMin` |
| COUPLING 族 | `IF` | PACKAGE | CE / (CA + CE) | Martin 1994 | — | `CouplingMetrics.Instability` |
| COUPLING 族 | `CE` | PACKAGE | 本包依赖的包数 | Martin 1994 | 边来自四类关系（调用/签名/继承/数据），旧实现只来自跨包调用 | `CouplingMetrics.EfferentCoupling` |
| COUPLING 族 | `CA` | PACKAGE | 依赖本包的包数 | Martin 1994 | 同上 | `CouplingMetrics.AfferentCoupling` |
| COUPLING 族 | `MAX_DEP_IF` | PACKAGE | 依赖的包中最大的 IF（无依赖时为 −1） | 派生自 IF | −1 使「if ≤ 阈值」在孤立包上不触发 | `CouplingMetrics.MaxDependencyInstability` |
| COUPLING 族 | `A` | PACKAGE | 抽象类型占包内类型的比 | Martin 1994 | — | `CouplingMetrics.Abstractness` |
| INHERITANCE 族 | `DIT` | TYPE | 到继承树根的**最长路径深度**（根为 1） | Chidamber & Kemerer 1994（深度口径） | 旧实现取的是祖先总数；祖先总数另存 `ANCESTORS`。**只走层次边**：实现接口不算继承（见 §8 第 11 条） | `InheritanceMetrics.Dit` |
| INHERITANCE 族 | `ANCESTORS` | TYPE | 全部祖先数（传递） | 本工具自定义 | 只算层次边：实现接口不算继承 | `InheritanceMetrics.Ancestors` |
| INHERITANCE 族 | `DESCENDANT_RATIO` | PACKAGE | 包内类型的传递后代占包内类型数的比 | 本工具自定义 | 传递闭包；只走层次边 | `InheritanceMetrics.DescendantRatio` |
| INHERITANCE 族 | `NDD` | TYPE | 直接子类数 | Chidamber & Kemerer 1994 | 不取传递闭包；只算层次边 | `InheritanceMetrics.Ndd` |
| INHERITANCE 族 | `HIT` | TYPE | 子树高度 | Chidamber & Kemerer 1994 | 只算层次边 | `InheritanceMetrics.Hit` |
| INHERITANCE 族 | `AVG_NDD` | PACKAGE | 包内各类型直接子类数的均值 | inFusion 指标金字塔（平均继承宽度） | 旧实现是传递后代比值；传递比值另存 `DESCENDANT_RATIO` | `InheritanceMetrics.AvgNdd` |
| INHERITANCE 族 | `AVG_HIT` | PACKAGE | 包内各类型自身继承树高度的平均 | inFusion 指标金字塔（平均继承深度） | 旧实现取「包内 root 的森林高度」，且有一个随机退化分支，已删 | `InheritanceMetrics.AvgHit` |
| 形态族 | `NPARAM` | METHOD | 参数个数 | Lanza & Marinescu 2006 | — | `MethodShapeMetrics.Nparam` |
| 形态族 | `LOC` | METHOD | 成员跨的物理行数 | inFusion 指标金字塔（Lanza & Marinescu 2006 提出） | 含声明行与闭合花括号行 | `MethodShapeMetrics.Loc` |
| 形态族 | `NLOC` | METHOD | 承载代码的行数（去空行、去注释） | 派生自 LOC（去掉空行与注释） | 方法级、类型级、系统级三处**统一**为同一个口径（前端统计的 nloc） | `MethodShapeMetrics.Nloc` |
| 形态族 | `NLOC` | TYPE | 承载代码的行数（去空行、去注释） | 派生自 LOC（去掉空行与注释） | 方法级、类型级、系统级三处**统一**为同一个口径（前端统计的 nloc） | `MethodShapeMetrics.TypeNloc` |
| 形态族 | `MAX_LOC` | TYPE | 成员指标的极值与均值 | 派生自 LOC | — | `MethodShapeMetrics.MaxLoc` |
| 形态族 | `AVG_LOC` | TYPE | 成员指标的极值与均值 | 派生自 LOC | — | `MethodShapeMetrics.AvgLoc` |
| 形态族 | `MAX_CYCLO` | TYPE | 成员指标的极值与均值 | 派生自 CYCLO（McCabe 1976） | — | `MethodShapeMetrics.MaxCyclo` |
| 形态族 | `AVG_CYCLO` | TYPE | 成员指标的极值与均值 | 派生自 CYCLO（McCabe 1976） | — | `MethodShapeMetrics.AvgCyclo` |
| 形态族 | `MAX_NESTING` | TYPE | 控制结构的最大嵌套深度 | Lanza & Marinescu 2006 | 嵌套深度由各前端按语法计算 | `MethodShapeMetrics.MaxNesting` |
| 形态族 | `MAX_NESTING` | METHOD | 控制结构的最大嵌套深度 | Lanza & Marinescu 2006 | 嵌套深度由各前端按语法计算 | `MethodShapeMetrics.MethodNesting` |
| 形态族 | `NSTATIC` | TYPE | 静态成员数 | 本工具自定义 | — | `MethodShapeMetrics.StaticMembers` |
| 形态族 | `NSTATIC_FIELDS` | TYPE | 静态属性数 | 本工具自定义 | 补齐「工具类」判据对静态状态的需要 | `MethodShapeMetrics.StaticFields` |
| 关系族 | `RFC` | TYPE | 成员调用到的不同方法数 | Chidamber & Kemerer 1994 | — | `RelationShapeMetrics.Rfc` |
| 关系族 | `NOO` | TYPE | 重写了祖先操作的操作数 | Chidamber & Kemerer 1994 | **按签名（名字+参数个数）匹配**，不再按名字；构造器不计入 | `RelationShapeMetrics.Noo` |
| 关系族 | `NOO_SUPERCLASS` | TYPE | 重写了**父类**操作的操作数 | Chidamber & Kemerer 1994（为传统破坏者判据而设） | 只看父类型里不是接口的那些：实现接口的类型并没有继承任何行为 | `RelationShapeMetrics.NooSuperclass` |
| 关系族 | `NIF` | TYPE | 类型履行的**契约数**：直接父类型里那些抽象体（接口、注解或抽象类）的个数 | inFusion 帮助文档 v1.8.0（精神分裂类判据里「实现的接口数」） | 口径由本工具定义：没有接口的语言把抽象基类当契约，JavaScript 既没有接口也没有抽象类，所以那里的计数恒为 0 | `RelationShapeMetrics.Nif` |
| 关系族 | `NOI` | TYPE | 继承来的操作数 | Chidamber & Kemerer 1994 | 祖先的构造器不计入；重载不再被折叠 | `RelationShapeMetrics.Noi` |
| 关系族 | `NNEW` | TYPE | 新增的操作数 | Lanza & Marinescu 2006 | 构造器不计入（旧实现把构造器当新操作，TRADITION_BREAKER 因此几乎永不触发） | `RelationShapeMetrics.Nnew` |
| 关系族 | `INHERITED_USED` | TYPE | 用到的**继承属性**数 | Refused Bequest 判据 | 只算数据；操作另用 `INHERITED_OPS_USED` | `RelationShapeMetrics.InheritedUsed` |
| 关系族 | `INHERITED_OPS_USED` | TYPE | 用到的**继承操作**数（重写或调用） | Refused Bequest 判据 | 与属性分开，因为「读了父类状态」与「用了父类契约」是两个问题 | `RelationShapeMetrics.InheritedOperationsUsed` |
| 关系族 | `ATTR` | TYPE | 访问到的不同属性数（自身 + 外部） | 本工具自定义 | — | `RelationShapeMetrics.Attributes` |
| 关系族 | `ACCESSED_TYPES` | TYPE | 访问到的属性所属的类型数（去自身） | 本工具自定义 | 不含继承关系 | `RelationShapeMetrics.AccessedTypes` |
| 关系族 | `CPFD` | TYPE | 成员获取数据的**不相关类型**数（不在同包、且不是祖先） | inFusion 帮助文档 v1.8.0（God Class 判据的 CPFD） | 「不相关」的读法与阈值 3 都是本工具自定（见《度量口径》§10 偏差 16） | `RelationShapeMetrics.CapsulesProvidingForeignData` |
| 关系族 | `DELEGATIONS` | TYPE | 只调用一个方法且不碰任何数据的成员数 | Fowler 1999（Middle Man） | — | `RelationShapeMetrics.Delegations` |
| 关系族 | `DUP_LINES` | TYPE | 落在**跨类型重复块**里的代码行数 | Lanza & Marinescu 2006（Duplicated Code） | 判据是**连续 5 行**的规范化块，不是单行；单行口径会被 `"}` 这类噪声行主导 | `RelationShapeMetrics.DuplicatedLines` |
| 关系族 | `DUP_LINES_LOCAL` | TYPE | 落在**同类型内重复块**里的代码行数 | 本工具自定义 | 类内复制粘贴与跨类复制粘贴分开报 | `RelationShapeMetrics.DuplicatedLinesLocal` |
| 关系族 | `DUP_LINES_SIBLING` | TYPE | 落在**与兄弟类型重复的块**里的代码行数（兄弟 = 共享同一个直接父类型的两个类型） | inFusion 帮助文档 v1.8.0 兄弟重复（Significant Sibling Duplication）；**计数口径与「兄弟」的读法是本工具自定** | 三型重复分开报：类内、跨类、兄弟 | `RelationShapeMetrics.DuplicatedLinesSibling` |
| 关系族 | `DUP_RATIO` | TYPE | `DUP_LINES` / 类型 NLOC | 本工具自定义 | 分母是代码行数，不是去重后的签名数 | `RelationShapeMetrics.DuplicationRatio` |
| 关系族 | `CHAIN_LENGTH` | METHOD | 方法作用域：最长调用链长度 | Lanza & Marinescu 2006（NSD） | 链长 = 链上的调用数，与文献的 NSD 同口径；阈值取 5，比文献基线 4 严一档（见 §9） | `RelationShapeMetrics.ChainLength` |
| 关系族 | `INHERITED_FIELDS` | TYPE | 可继承的属性数 | Refused Bequest 判据 | 供判据判断「父类确实有状态」 | `RelationShapeMetrics.InheritedFields` |
| 关系族 | `INHERITED_MEMBERS` | TYPE | 类型**可继承的成员**数：父类的属性与操作 | inFusion 帮助文档 v1.8.0（被拒绝的继承判据） | 契约不算在内：接口带的是承诺而不是实现，它里面没有可继承的东西（见 §10 偏差 17） | `RelationShapeMetrics.InheritedMembers` |
| 关系族 | `INHERITED_REFUSED` | TYPE | 类型**既没被使用也没被重写**的继承成员数 | inFusion 帮助文档 v1.8.0（被拒绝的继承判据） | 「使用」的口径由本工具定义：继承来的属性被读过或写过就算被使用，继承来的操作被替换或被调用就算被使用 | `RelationShapeMetrics.InheritedRefused` |
| 跨过程族 | `ATFD_W` | METHOD | 加权 ATFD：直接读字段记 2，经访问器记 1 | 本工具自定义（加权形式）；度量本身见 Hitz & Montazeri 1998 | **权重是本工具的约定**，没有可核到的出处（本轮核实：Crossref 与 Springer Link 都查不到此前引用的 Berg & Zazworka 2012），取直访 2 / 访问器 1 | `CrossProceduralMetrics.AtfdWeighted` |
| 跨过程族 | `CLIENT_CLASSES` | TYPE | 调用本类型成员的不同类型数 | Lanza & Marinescu 2006（Divergent Change） | 作为「有多少种客户端」的代理指标 | `CrossProceduralMetrics.ClientClasses` |
| 跨过程族 | `INDIRECT_DEPS` | TYPE | 沿依赖可达的类型数（传递闭包） | 本工具自定义 | 跨过程耦合的度量，CBO/FANOUT 都是一阶的 | `CrossProceduralMetrics.IndirectDependencies` |
| 跨过程族 | `UNUSED_MEMBERS` | TYPE | 没人调用、又不重写祖先、又不是访问器的成员数 | Fowler 1999（Speculative Generality） | 重写与访问器不算「没人用」 | `CrossProceduralMetrics.UnusedMembers` |
| 跨过程族 | `RECURSIVE` | METHOD | 方法作用域：是否自调用 | 本工具自定义 | 递归是调用图里环的起点 | `CrossProceduralMetrics.Recursive` |
| 跨过程族 | `AFFECTED_CALLERS` | TYPE | 调用本类型成员的成员数 | 本工具自定义 | 「改这里要动几处」 | `CrossProceduralMetrics.AffectedCallers` |
| 跨过程族 | `SHARED_ATTRIBUTES` | TYPE | 被 ≥3 个外部类型读取的属性数 | Fowler 1999（Shotgun Surgery） | 类型级判据；Fowler 意义上的「改一处要动多处」 | `CrossProceduralMetrics.SharedAttributes` |
| 跨过程族 | `EXTERNAL_CALLS` | METHOD | 方法调用的外部方法数。被调用者由工程内的类型声明、且不是方法自身所属类型的成员时，这一调用才算外部：自由函数不算外部，前端没能解析出来的调用一律不计入 | 本工具自定义；inFusion 帮助文档 v1.8.0 的 Intensive Coupling 所依据的度量 | 计数口径与数字均由本工具定义 | `CrossProceduralMetrics.ExternalCalls` |
| 跨过程族 | `EXTERNAL_TYPES` | METHOD | 外部调用所集中的类型数。它是 Intensive Coupling 判据的后半句：大量外部调用集中在少数几个类型里 | 本工具自定义；inFusion 帮助文档 v1.8.0 该判据的后半句 | 计数口径与数字均由本工具定义 | `CrossProceduralMetrics.ExternalTypes` |
| 包形态族 | `D` | PACKAGE | The distance from the main sequence of the package hierarchy.  The main sequence is the line where the abstractness and the instability of a package add up to one. A package far from that line is either too concrete or too dependent. | Martin《Agile Software Development》(2002) 的主序列距离（Distance from the Main Sequence） |  | `PackageShapeMetrics.Distance` |
| 包形态族 | `MIF` | PACKAGE | (CE + CA) / (类型数 + CE + CA) | 本工具自定义（**没有可核到的出处，已定案**） | 按 Martin 1994 的 `I = Ce/(Ce+CA)` 写，本度量等于 `1/(1+类型数/(CE+CA))`，即按包归一化的不稳定度；MOOD 的 `MIF`（Method Inheritance Factor）同缩写不同度量。按工具自定义声明 | `PackageShapeMetrics.ModifiedInstability` |
| 包形态族 | `PACKAGE_LOC` | PACKAGE | 包内成员的代码行数（含自由函数） | 本工具自定义 | 不含属性声明行 | `PackageShapeMetrics.PackageLoc` |
| 包形态族 | `PACKAGE_CYCLO` | PACKAGE | 包内成员的复杂度之和 | 本工具自定义 | 不含属性声明行 | `PackageShapeMetrics.PackageCyclo` |
| 包形态族 | `DUP_LINES_PACKAGE` | PACKAGE | 本包代码行中被**另一个包**也写出同样一块的那些行数 | 本工具自定义 | 「外部」的读法（同一个块被两个不同的包写出）由本工具定义；留在一个包内部的复制算该包类型的重复 | `PackageShapeMetrics.DuplicatedLinesPackage` |
| 包形态族 | `CLUMP_PARAMS` | TYPE | 成组出现的参数组数（同一组参数在某个成员的签名里同时出现） | Lanza & Marinescu 2006（Data Clumps） | 排除普遍类型；门槛为「≥3 个 owner」；细节见 §9 | `PackageShapeMetrics.ClumpParameters` |
| 系统族 | `SYS_TYPES` | SYSTEM | 类型数 / 包数 | 派生自 Overview Pyramid 的类数与包数 | — | `SystemShapeMetrics.Types` |
| 系统族 | `SYS_PACKAGES` | SYSTEM | 类型数 / 包数 | 派生自 Overview Pyramid 的包数 | — | `SystemShapeMetrics.Packages` |
| 系统族 | `SYS_METHODS` | SYSTEM | 行为体数 / 自由函数数 / 全局变量数 | 派生自 Overview Pyramid 的方法数 | 自由函数单列，避免 C/C++ 工程规模被低估 | `SystemShapeMetrics.Methods` |
| 系统族 | `SYS_FREE_FUNCTIONS` | SYSTEM | 行为体数 / 自由函数数 / 全局变量数 | 派生自 Overview Pyramid 的方法数（自由函数单列） | 自由函数单列，避免 C/C++ 工程规模被低估 | `SystemShapeMetrics.FreeFunctions` |
| 系统族 | `SYS_GLOBALS` | SYSTEM | 行为体数 / 自由函数数 / 全局变量数 | 派生自 Overview Pyramid 的方法数（全局变量单列） | 自由函数单列，避免 C/C++ 工程规模被低估 | `SystemShapeMetrics.Globals` |
| 系统族 | `SYS_LOC` | SYSTEM | 物理行数 / 代码行数 | 派生自 Overview Pyramid 的代码行数 | 与方法级、类型级 NLOC 同口径 | `SystemShapeMetrics.Loc` |
| 系统族 | `SYS_NLOC` | SYSTEM | 物理行数 / 代码行数 | 派生自 NLOC | 与方法级、类型级 NLOC 同口径 | `SystemShapeMetrics.Nloc` |
| 系统族 | `SYS_COMPLEXITY` | SYSTEM | 圈复杂度总量 / 均值 | 派生自 Overview Pyramid 的圈复杂度总量 | — | `SystemShapeMetrics.Complexity` |
| 系统族 | `SYS_AVG_COMPLEXITY` | SYSTEM | 圈复杂度总量 / 均值 | 派生自 Overview Pyramid 的圈复杂度均值 | — | `SystemShapeMetrics.AverageComplexity` |
| 系统族 | `SYS_ABSTRACTNESS` | SYSTEM | 抽象类型占比 | 派生自 Overview Pyramid 的抽象类型占比 | — | `SystemShapeMetrics.Abstractness` |
| 系统族 | `SYS_AVG_FANOUT` | SYSTEM | 去重后的调用数 / 每行为体的被调类型数 | 派生自 Overview Pyramid 的扇出 | 与类型级 `FANOUT` 同名异义，注意区分 | `SystemShapeMetrics.AverageFanOut` |
| 系统族 | `SYS_CALLS` | SYSTEM | 去重后的调用数 / 每行为体的被调类型数 | 派生自 Overview Pyramid 的调用数 | 与类型级 `FANOUT` 同名异义，注意区分 | `SystemShapeMetrics.Calls` |
| 系统族 | `SYS_DUPLICATION` | SYSTEM | 重复块代码行 / 全部代码行 | Lanza & Marinescu 2006 | 块口径（连续 5 行），不是单行口径 | `SystemShapeMetrics.Duplication` |
| 系统族 | `SYS_TYPE_DEPS` | SYSTEM | 类型图的边数 | 派生自模型的依赖关系 | 边来自模型的四类关系（含继承） | `SystemShapeMetrics.TypeDependencies` |
| 系统族 | `SYS_PACKAGE_DEPS` | SYSTEM | 包图的边数 | 派生自模型的依赖关系 | 边来自四类关系 | `SystemShapeMetrics.PackageDependencies` |
| 类型标记族 | `IS_INTERFACE` | TYPE | 类型种别的标记 | 类型种别标记（结构性谓词，不是度量） | Python 用「有抽象方法」判定抽象类 | `TypeMetrics.IsInterface` |
| 类型标记族 | `IS_ABSTRACT` | TYPE | 类型种别的标记 | 类型种别标记（结构性谓词，不是度量） | Python 用「有抽象方法」判定抽象类 | `TypeMetrics.IsAbstract` |
| 类型标记族 | `IS_ENUM` | TYPE | 类型种别的标记 | 类型种别标记（结构性谓词，不是度量） | Python 用「有抽象方法」判定抽象类 | `TypeMetrics.IsEnum` |
| 类型标记族 | `IS_STRUCT` | TYPE | 类型种别的标记 | 类型种别标记（结构性谓词，不是度量） | Python 用「有抽象方法」判定抽象类 | `TypeMetrics.IsStruct` |
| 类型标记族 | `IS_EXPORTED` | TYPE | 是否对外导出（1 / 0） | 前端事实 | TypeScript / JavaScript / ArkTS 读 `export` 修饰符，Go 读首字母大写，Rust 读 `pub`；其余四种语言恒为 0 | `TypeMetrics.IsExported` |
| 可见性族 | `NPA` | TYPE | 公开属性数 | 缺陷预测文献的 NPA（公开属性数；Lanza & Marinescu 2006 的目录中作 NOPA） | 可见性由前端判定，见《度量口径》§0.6 | `VisibilityMetrics.Npa` |

> `CLUMP_PARAMS` 的口径细节见《度量口径》§9「参数泥团」一节：
> 一个类型只有在某个成员的签名里**同时**带上一整组参数，才算参与了这个泥团。

## 3. 一个 id，多个作用域

| id | 作用域 | 说明 |
|---|---|---|
| `CYCLO` | TYPE / METHOD | 类型级：成员的圈复杂度之和；方法级：这一个成员自己的圈复杂度 |
| `LOC` | TYPE / METHOD | 类型级：类所有成员的物理行数之和；方法级：这一个成员的物理行数 |
| `MAX_NESTING` | TYPE / METHOD | 类型级：成员的最深嵌套；方法级：这一个成员的最深嵌套 |
| `NLOC` | METHOD / TYPE | 方法级：这一个成员的代码行数；类型级：类所有成员的代码行数之和 |

**为什么重要**：规则条件里的 id 是按作用域解析的。
`LOC` 在类型级是「类型所有成员的行数之和」，在方法级是「这一个成员的行数」；
`CYCLO` 同理。写规则时不需要、也不应该写作用域限定符 —— 引擎会自己挑对的那个。

## 4. 哪些度量在某语言里恒为 0

语言没有的概念，对应的度量就恒为 0 —— 这是**结构性的**，不是实现缺陷。
下表按「该语言里这个概念是否存在」判定，与样例工程大小无关。

| 语言 | 结构上恒为 0 的度量 | 原因 |
|---|---|---|
| Java | `IS_STRUCT`、`IS_EXPORTED` | Java 没有 struct / union 概念；Java 的「对外可见」由 `public` 修饰符表达，本工具不把它折成「导出」标记 |
| C/C++ | `IS_INTERFACE`、`IS_EXPORTED` | C++ 没有 Java 式的 interface；抽象性用 `IS_ABSTRACT`（libclang 的 `clang_CXXRecord_isAbstract`）；C/C++ 用 `#include`，不是 import；C/C++ 没有 `export` 语句 |
| Python | `IS_INTERFACE`、`IS_ENUM`、`IS_STRUCT`、`IS_EXPORTED` | Python 没有 interface / struct；`enum.Enum` 的子类在前端里就是普通类；Python 没有 `export` 语句 |
| TypeScript | `IS_STRUCT` | TypeScript 没有 struct |
| JavaScript | `IS_INTERFACE`、`IS_ABSTRACT`、`IS_ENUM`、`IS_STRUCT`、`NIF` | JS 里没有 interface / abstract / enum / struct 语法，也没有可以履行的契约 |
| ArkTS | （无） | ArkTS 的 interface、abstract、enum、struct 都能识别 |
| Kotlin | `IS_STRUCT`、`IS_EXPORTED` | Kotlin 没有 struct；Kotlin 没有 `export` 语句 |
| Go | `IS_ENUM` | Go 没有枚举；Go 的未使用 import 是编译错误 |

> **注意**：Go 与 Rust 也读类型的导出标记——Go 读首字母大写，Rust 读 `pub`——于是这个标记在九种
> 语言里的五种被填上，在没有这个概念的四种语言（Java、Python、C/C++ 与 Kotlin）里结构性恒为 0。
> 这个标记服务 JavaScript 的 `UNDERUTILIZED_INTERFACE` 判据，见《度量口径》§0.6 与 §11 第 17 条。

**对规则的影响**：只有当一条规则的**全部**判据都落在恒为 0 的度量上时，它才是死规则。
本仓库现在**没有**这样的规则：JavaScript 的 `UNDERUTILIZED_INTERFACE` 原来落在结构性恒为 0 的
`is_interface` 上（一条死规则），这一轮改落在 `is_exported` 上，详见《坏味道设计报告》§4.4。

## 5. 样例工程里各度量的实际取值

下面是从八个样例工程的实测报告里统计出来的：**每个度量 id 在多少个实体上被算出过非零值**（只列只有一种作用域的 id，多作用域的 id 见 §3）。
`0` 表示该度量在该语言的报告里恒为 0（多为样例里没有对应构造，不等于该语言不支持）。
**这张表是按报告重算出来的**：104 个 id × 8 种语言，逐格核对过（系统作用域只有一个实体，所以写的是 1/1）。
这一轮又重算了一遍——样例工程在第一次重算之后的那些轮次里改过。

| id | java | cxx | python | typescript | javascript | arkts | kotlin | go |
|---|---|---|---|---|---|---|---|---|
| `A` | 1/3 | 0 | 0 | 0 | 0 | 0 | 1/8 | 2/5 |
| `ACCESSED_TYPES` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 3/7 | 9/43 | 5/32 |
| `AFD` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `AFFECTED_CALLERS` | 5/8 | 1/2 | 2/6 | 2/8 | 2/8 | 2/7 | 11/43 | 9/32 |
| `ANCESTORS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 11/43 | 3/32 |
| `ATFD` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `ATFD_MAX` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `ATFD_W` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `ATTR` | 6/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 28/43 | 9/32 |
| `AVG_CYCLO` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `AVG_HIT` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `AVG_LOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 34/43 | 9/32 |
| `AVG_NDD` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `CA` | 2/3 | 0 | 1/3 | 1/4 | 0 | 1/5 | 5/8 | 0 |
| `CALLERS` | 27/75 | 1/6 | 1/23 | 3/39 | 1/32 | 2/20 | 24/170 | 8/40 |
| `CBO` | 6/8 | 0 | 4/6 | 7/8 | 6/8 | 5/7 | 29/43 | 18/32 |
| `CE` | 2/3 | 0 | 2/3 | 2/4 | 0 | 2/5 | 6/8 | 0 |
| `CHAIN_LENGTH` | 10/75 | 0 | 0 | 6/39 | 3/32 | 2/20 | 1/170 | 0 |
| `CLIENT_CLASSES` | 4/8 | 0 | 1/6 | 2/8 | 1/8 | 2/7 | 10/43 | 7/32 |
| `CLUMP_PARAMS` | 3/8 | 0 | 4/6 | 6/8 | 0 | 0 | 7/43 | 0 |
| `CM` | 5/8 | 1/2 | 0 | 2/8 | 2/8 | 3/7 | 14/43 | 3/32 |
| `CM_PAIRS` | 5/8 | 1/2 | 0 | 2/8 | 2/8 | 3/7 | 14/43 | 3/32 |
| `CPFD` | 2/8 | 0 | 0 | 1/8 | 0 | 1/7 | 4/43 | 0 |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `D` | 3/3 | 2/2 | 1/3 | 2/4 | 3/3 | 3/5 | 7/8 | 5/5 |
| `DELEGATIONS` | 1/8 | 1/2 | 0 | 0 | 0 | 1/7 | 2/43 | 1/32 |
| `DESCENDANT_RATIO` | 0 | 0 | 0 | 0 | 1/3 | 1/5 | 2/8 | 1/5 |
| `DIT` | 8/8 | 2/2 | 6/6 | 8/8 | 8/8 | 7/7 | 43/43 | 32/32 |
| `DUP_LINES` | 0 | 0 | 0 | 2/8 | 0 | 0 | 2/43 | 2/32 |
| `DUP_LINES_LOCAL` | 0 | 0 | 1/6 | 1/8 | 0 | 0 | 1/43 | 0 |
| `DUP_LINES_SIBLING` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `DUP_RATIO` | 0 | 0 | 0 | 2/8 | 0 | 0 | 2/43 | 2/32 |
| `FANIN` | 4/8 | 0 | 3/6 | 4/8 | 4/8 | 3/7 | 29/43 | 17/32 |
| `FANOUT` | 3/8 | 0 | 4/6 | 6/8 | 5/8 | 4/7 | 16/43 | 7/32 |
| `FDP` | 12/75 | 0 | 10/23 | 18/39 | 10/32 | 3/20 | 31/170 | 14/40 |
| `FDP_MAX` | 2/8 | 0 | 3/6 | 5/8 | 3/8 | 2/7 | 9/43 | 5/32 |
| `GAGD` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 3/32 |
| `GLOBAL_ACCESSES` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 3/40 |
| `HIT` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 9/43 | 3/32 |
| `IF` | 2/3 | 0 | 2/3 | 2/4 | 0 | 2/5 | 6/8 | 0 |
| `INDIRECT_DEPS` | 3/8 | 0 | 4/6 | 6/8 | 5/8 | 5/7 | 28/43 | 14/32 |
| `INHERITED_FIELDS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_MEMBERS` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_REFUSED` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 2/43 | 0 |
| `INHERITED_OPS_USED` | 0 | 0 | 0 | 0 | 0 | 1/7 | 2/43 | 2/32 |
| `INHERITED_USED` | 0 | 0 | 0 | 0 | 0 | 1/7 | 0 | 0 |
| `IS_ABSTRACT` | 1/8 | 0 | 0 | 0 | 0 | 0 | 3/43 | 12/32 |
| `IS_ENUM` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `IS_INTERFACE` | 1/8 | 0 | 0 | 0 | 0 | 0 | 2/43 | 12/32 |
| `IS_STRUCT` | 0 | 1/2 | 0 | 0 | 0 | 3/7 | 0 | 20/32 |
| `IS_EXPORTED` | 0 | 0 | 0 | 8/8 | 6/8 | 4/7 | 0 | 32/32 |
| `LAA` | 71/75 | 6/6 | 23/23 | 37/39 | 30/32 | 18/20 | 151/170 | 30/40 |
| `LAA_MIN` | 6/8 | 2/2 | 6/6 | 6/8 | 7/8 | 6/7 | 36/43 | 28/32 |
| `LCC` | 6/8 | 2/2 | 3/6 | 4/8 | 4/8 | 4/7 | 30/43 | 28/32 |
| `LCOM` | 6/8 | 1/2 | 3/6 | 6/8 | 5/8 | 5/7 | 22/43 | 6/32 |
| `LCOM_H` | 4/8 | 1/2 | 6/6 | 8/8 | 7/8 | 6/7 | 24/43 | 16/32 |
| `MAX_CYCLO` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `MAX_DEP_IF` | 2/3 | 0 | 0 | 0 | 0 | 0 | 3/8 | 0 |
| `MAX_LOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 34/43 | 9/32 |
| `MIF` | 2/3 | 0 | 3/3 | 3/4 | 0 | 3/5 | 7/8 | 0 |
| `NCM` | 4/8 | 1/2 | 6/6 | 8/8 | 7/8 | 6/7 | 24/43 | 16/32 |
| `NDD` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 9/43 | 3/32 |
| `NIF` | 0 | 0 | 0 | 0 | 0 | 0 | 3/43 | 5/32 |
| `NNEW` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 33/43 | 17/32 |
| `NOA` | 6/8 | 2/2 | 6/6 | 8/8 | 8/8 | 7/7 | 25/43 | 19/32 |
| `NOC` | 3/3 | 2/2 | 2/3 | 3/4 | 2/3 | 3/5 | 8/8 | 5/5 |
| `NOC_TREE` | 3/3 | 2/2 | 2/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `NOI` | 0 | 0 | 0 | 0 | 1/8 | 1/7 | 3/43 | 5/32 |
| `NOM` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `NOM_ACC` | 5/8 | 1/2 | 2/6 | 3/8 | 4/8 | 1/7 | 25/43 | 3/32 |
| `NOM_NONACC` | 6/8 | 1/2 | 6/6 | 8/8 | 7/8 | 7/7 | 42/43 | 17/32 |
| `NOO` | 0 | 0 | 0 | 0 | 0 | 1/7 | 2/43 | 2/32 |
| `NOO_SUPERCLASS` | 0 | 0 | 0 | 0 | 0 | 1/7 | 1/43 | 0 |
| `NOPUBM` | 7/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `NPA` | 0 | 0 | 6/6 | 6/8 | 8/8 | 7/7 | 14/43 | 13/32 |
| `NPARAM` | 44/75 | 3/6 | 17/23 | 23/39 | 16/32 | 6/20 | 77/170 | 32/40 |
| `NSTATIC` | 1/8 | 0 | 0 | 0 | 0 | 0 | 1/43 | 0 |
| `NSTATIC_FIELDS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `PACKAGE_CYCLO` | 3/3 | 2/2 | 3/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `PACKAGE_LOC` | 3/3 | 2/2 | 3/3 | 4/4 | 3/3 | 4/5 | 8/8 | 5/5 |
| `RECURSIVE` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `RFC` | 4/8 | 1/2 | 1/6 | 2/8 | 1/8 | 2/7 | 12/43 | 4/32 |
| `SHARED_ATTRIBUTES` | 0 | 0 | 1/6 | 2/8 | 0 | 0 | 2/43 | 1/32 |
| `SYS_ABSTRACTNESS` | 1/1 | 0 | 0 | 0 | 0 | 0 | 1/1 | 1/1 |
| `SYS_AVG_COMPLEXITY` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_AVG_FANOUT` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_CALLS` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_COMPLEXITY` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_DUPLICATION` | 0 | 0 | 0 | 1/1 | 0 | 0 | 1/1 | 1/1 |
| `SYS_FREE_FUNCTIONS` | 0 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_GLOBALS` | 0 | 0 | 0 | 0 | 0 | 0 | 1/1 | 1/1 |
| `SYS_LOC` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_METHODS` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_NLOC` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_PACKAGES` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_PACKAGE_DEPS` | 1/1 | 0 | 1/1 | 1/1 | 0 | 1/1 | 1/1 | 0 |
| `SYS_TYPES` | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `SYS_TYPE_DEPS` | 1/1 | 0 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 | 1/1 |
| `TCC` | 6/8 | 2/2 | 3/6 | 4/8 | 4/8 | 4/7 | 29/43 | 27/32 |
| `UNUSED_IMPORTS` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `UNUSED_MEMBERS` | 6/8 | 1/2 | 5/6 | 6/8 | 4/8 | 7/7 | 18/43 | 11/32 |
| `WMC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
| `WMC_SUB` | 6/8 | 1/2 | 6/6 | 8/8 | 7/8 | 7/7 | 42/43 | 17/32 |
| `WOC` | 8/8 | 1/2 | 6/6 | 8/8 | 8/8 | 7/7 | 42/43 | 18/32 |
## 6. 度量与规则的关系

- 度量是**纯函数**：`MetricCalculator<Scope, T>` 只读模型，不写模型，不抛业务异常；
- 规则条件里能出现的 id，必须是**在该规则作用域下已注册**的度量；否则引擎在装载规则时就报错，而不是在运行期静默跳过；
- 阈值**不写死在代码里**，全部在 `resources/rules/*.yml`；
- 规则的严重度带（severity band）用同一套表达式语言，只是多写一个 `when` 条件。

## 7. 新增一个度量的步骤

1. 在 `core/metrics/impl/` 的对应实现类里加一个 `MetricCalculator` 内部类：
   声明 `id()`、`scope()`、`compute()`，并写清 javadoc（javadoc 是报告与本文档的来源）；
2. 在 `core/analysis/Analyzer.defaultMetrics()` 里注册它；
3. 若它要参与判定，在规则 YAML 里用它的 id 写判据；
4. 在 `core/metrics/` 的测试里加断言；
5. 在 [`../metric-definitions.md`](../metric-definitions.md) 里补一行：**口径 / 出处 / 偏差**三缺一不可；
6. 若这个度量在某些语言上不成立，在该语言的规则集里换判据，并在规则文件里写明理由。

## 8. 口径陷阱（写给后来人）

1. **`WMC` 与 `WOC` 同值**。文献里 `WMC` 是方法数、`WOC` 是加权方法数；本工具按 Lanza & Marinescu 走，
   `WMC` 是复杂度之和、`WOC` 是它的第二个名字。`WOC` **没有**加 DIT 项。
2. **`LCOM` 不是 Hitz-Montazeri 的 LCOM**，是 `1 − LCC`。文献口径另给 `LCOM_H`。
3. **`CBO` 是双向的**，但**不计入「在别人签名里被点名」**——那是使用不是耦合；「有多少人在用我」由 `FANIN` 承担。
4. **`FANIN` / `FANOUT` 与 `SYS_AVG_FANOUT` 同名异义**：前两个按类型计，后者按行为体计。
5. **`ATFD` 直接读字段与经 getter 读同权**；`ATFD_W` 才加权（直访 2 / 访问器 1，**权重是本工具的约定，没有可核到的出处**，见 C3）。
6. **`DUP_LINES` 按连续 5 行的块判**，不是单行。单行口径会被 `}` 这种噪声行主导。
7. **`NLOC` 在方法级、类型级、系统级是同一个口径**，各前端必须一致。
8. **`LAA_MIN` 只在至少碰过一个属性的方法里取最小值**，否则恒为 1 的方法会把最小值拖高。
9. **`MIF` 没有可核到的出处，已定案**，按工具自定义声明；它与 Martin 1994 的不稳定度 `I` 的关系是 `1/(1+类型数/(CE+CA))`（见 C2）。
10. **`SHARED_ATTRIBUTES` 是类型级的霰弹式修改**；`CALLERS` 是方法级的高扇入瓶颈，两者不是一回事。
11. **继承族量的是「层次边」**：一个类实现的接口**不是它的祖先** —— 类与接口之间的边是**守约**，
    不是继承。两端同族（两个类之间、两个契约之间）才算继承边，类的树与契约的树是两棵独立的树。
    **耦合没丢**：`CBO` / `FANIN` 仍然算那个接口，`NOO` / `NOI` / `NNEW` 仍然数着接口的操作
    （那是「替换」，不是「继承」）。见《度量口径》§4 与 §11 第 31 条。

---
