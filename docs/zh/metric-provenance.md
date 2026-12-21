> [../en/metric-provenance.md](../en/metric-provenance.md) | **中文**

# 度量与坏味道的出处台账

> **一条铁律：本工具不自己造指标，也不自己造坏味道。**
> 每一个度量与每一条坏味道，都要能指到一处可查的出处 —— 一份工具帮助文档、一篇论文、
> 或者一本坏味道目录。指不到的，就不是度量，是本工具自己发明的东西：它要么被撤掉，
> 要么被明确标注为「本工具自定义」，并且只许去支撑那些本身有出处的判据。

这份台账是这条铁律的账本。它逐条列出 113 个度量 id 与 36 条坏味道规则的出处，
并把出处分成三档，让「哪些是学来的、哪些是推来的、哪些是本工具自己写的」一眼可辨。

## 1. 出处的三档

| 档 | 含义 | 允许怎么用 |
|---|---|---|
| **文献** | 出自一份工具帮助文档、一篇论文或一本坏味道目录，名字与口径都对得上 | 可以直接作为判据的度量 |
| **派生** | 由文献度量算出来的极值、均值、占比或比值，本身不是新的概念 | 可以作为判据的度量，但要说清派生出谁 |
| **本工具自定义** | 本工具为了让某条判据能落地而造的中间量 | **只能支撑本来就有出处的判据**，不能单独当判据 |

坏味道的出处与它的**阈值出处**是两件事，分别记：坏味道说的是「这条缺陷确实存在」，
阈值说的是「多算才算」。学术基线（FEW=5、VERY_HIGH=47、TIGHT_COHESION=1/3、
DEPTH_HIERARCHY_MAX=6、CYCLOMATIC_HIGH=10、LOC_BLOB_CLASS=1000）与工具自定阈值，
在规则文件里是分开标注的。

### 1.1 阈值住在基线文件里

学术基线的那些数字现在住在一个文件里，而不是散在十份规则文件里：

    arch-analyzer-core/src/main/resources/baselines/academic-baseline.yml

规则文件不再写死数字，而是按名字引用：

    condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"

引用在读规则文件时就解析掉，引擎只看见数字；引用一个谁也没定义过的常量是错误，不是零。

| 常量 | 值 | 出处 |
|---|---|---|
| `FEW` | 5 | Lanza & Marinescu 2006 |
| `VERY_HIGH` | 47 | Lanza & Marinescu 2006 |
| `TIGHT_COHESION` | 0.333 | Lanza & Marinescu 2006（1/3；写作 0.333 以保持规则集行为不变） |
| `DEPTH_HIERARCHY_MAX` | 6 | 继承深度上限 6 |
| `LOC_BLOB_CLASS` | 1000 | inFusion 帮助文档 v1.8.0 Blob Class |
| `CYCLOMATIC_HIGH` | 10 | Lanza & Marinescu 2006 圈复杂度高值档 |
| `WOC_GOD_CLASS` | 65 | inFusion 帮助文档 v1.8.0 God Class |
| `CPFD_MANY` | 3 | inFusion 帮助文档 v1.8.0 God Class 判据写「CPFD 多」，没有给出数字；**这个数是本工具自定的** |
| `ATFD_FEATURE_ENVY` | 5 | 与 `FEW` 同值，按使用它的判据命名 |
| `LAA_FEATURE_ENVY` | 0.333 | 与 `TIGHT_COHESION` 同值，按使用它的判据命名 |

方案 §12.10「阈值基线工程」还列了 `ND_RANGE` 与 `HIT_RANGE`。本工具目前没有任何规则
用得上它们（它们属于标准距离与命中率判据），所以没有写进文件 —— 不留没有读者的数字。

还有第二层基线：**项目自适应基线**（`--baseline adaptive`）。它把三个阈值换成被测项目
自身的分位数：VERY_HIGH 取 WMC 的 P90，FEW 取类级 ATFD 的 P90，TIGHT_COHESION 取 TCC 的
P10；样本不足时回退到学术基线。方案只规定了「样本不足则回退」这条规则，没有给出具体
样本数，本工具取 30，写在基线文件的 `minSamples` 里 —— 这一项是本工具自定的。其余阈值
保持学术基线的值，因为它们是结构性判定，不随项目形状改变。

第三层基线是**历史基线**：团队自己积累的那一份。`--save-snapshot <file>` 把本次运行的快照
写下来（缺陷清单、当时生效的阈值、QDI 与项目规模），`--snapshot <file>` 与上一次快照对比，
`--only-new` 只报新增的缺陷。快照里也记着阈值，所以两次运行的阈值不同时，比较会明说
「差异不只是代码的变化」。这一层正是方案 §12.10 说的「每次提交时存档度量分布，形成趋势」：
工具负责存与比，趋势是团队自己攒出来的。

### 1.2 核查里的数字不是判据

`audit` 命令给出三组数字：每一类引用的解析率、没解析出来的引用清单、每个度量的可计算性与
它依赖哪几类引用。**这三组数字都不是度量**，不参与任何判据，也不产生任何缺陷：它们回答的是
「这份报告的数字能不能信」，而不是「代码里有没有问题」。

按上面的三档说，它们的档位是：

| 数字 | 档 | 说明 |
|---|---|---|
| 某一类引用的解析率 | **本工具自定义** | 它是「找到的引用数 ÷ 找过的引用数」这一比值，不是文献里的度量；它只用来判断模型完整不完整 |
| 未解析引用的清单 | **事实** | 每一行都是前端真的没找到的一条引用，不是算出来的数 |
| 度量的可计算性（覆盖率 / 零值数 / 最小中位最大） | **事实** | 都是模型里已有的数：算得出来的个数、值为零的个数、取值范围 |
| 度量依赖哪几类引用 | **实测** | 把某一类引用从模型里拿掉，值变了的度量就是依赖这一类引用的度量 |
| 度量依赖的类别里前端没统计的那几类 | **事实** | 前端没统计就是没统计：这些度量的数字算得出来，但没人说得清它们所依据的引用解析得好不好 |

它们不进规则文件，因此也不需要阈值 —— 核查的结论只有「度量依赖的每一类都找齐了 /
有几类没找齐 / 根本没找过」三种，不带任何自造的百分比门槛。

**「前端根本没统计某一类引用」不等于「这一类都解析成功」。** 解析率是空的，不是 100%：
前者是没人量过，后者是量过了而且都找到了。这两件事在核查里是分开报的，
结论也就不是 `COMPLETE`。

## 2. 度量：逐个 id 的出处

| id | 分组 | 出处 | 档 |
|---|---|---|---|


| `NOM` | SIZE 族 | Lanza & Marinescu 2006 | 文献 |
| `NOA` | SIZE 族 | Lanza & Marinescu 2006 | 文献 |
| `NOPUBM` | SIZE 族 | inFusion 帮助文档 v1.8.0（public 方法数；缺陷预测文献中亦作 NPM） | 文献 |
| `NOM_ACC` | SIZE 族 | Lanza & Marinescu 2006 | 文献 |
| `NOM_NONACC` | SIZE 族 | Lanza & Marinescu 2006 | 文献 |
| `WMC` | SIZE 族 | Chidamber & Kemerer 1994 | 文献 |
| `WMC_SUB` | SIZE 族 | Lanza & Marinescu 2006（God Class 判据的 WMC_sub） | 文献 |
| `CYCLO` | SIZE 族 | McCabe 1976 | 文献 |
| `WOC` | SIZE 族 | Lanza & Marinescu 2006（God Class 用的 WOC = WMC + DIT） | 文献 |
| `LOC` | SIZE 族 | inFusion 指标金字塔（Lanza & Marinescu 2006 提出） | 文献 |
| `NOC` | SIZE 族 | Henry & Kafura 1981（包内类数） | 文献 |
| `NOC_TREE` | SIZE 族 | Henry & Kafura 1981（包内类数） | 文献 |
| `TCC` | COHESION 族 | Lanza & Marinescu 2006 | 文献 |
| `LCC` | COHESION 族 | Lanza & Marinescu 2006 | 文献 |
| `CM_PAIRS` | COHESION 族 | Lanza & Marinescu 2006（CM 家族） | 文献 |
| `CM` | COHESION 族 | Lanza & Marinescu 2006（CM） | 文献 |
| `NCM` | COHESION 族 | Lanza & Marinescu 2006（NCM） | 文献 |
| `LCOM` | COHESION 族 | Lanza & Marinescu 2006（LCOM = 1 − LCC 口径） | 派生 |
| `LCOM_H` | COHESION 族 | Hitz & Montazeri 1996 | 文献 |
| `ATFD` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `FDP` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `LAA` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `CBO` | COUPLING 族 | Chidamber & Kemerer 1994 | 文献 |
| `FANOUT` | COUPLING 族 | Chidamber & Kemerer 1994 | 文献 |
| `FANIN` | COUPLING 族 | Chidamber & Kemerer 1994 | 文献 |
| `CALLERS` | COUPLING 族 | 本工具自定义 | 本工具自定义 |
| `EXTERNAL_CALLS` | COUPLING 族 | 方法调用的外部方法数（口径见《度量口径》§3）；判据的措辞出自 inFusion 帮助文档 v1.8.0 的 Intensive Coupling | 本工具自定义 |
| `EXTERNAL_TYPES` | COUPLING 族 | 外部调用所集中的类型数（口径见《度量口径》§3）；判据的措辞出自 inFusion 帮助文档 v1.8.0 的 Intensive Coupling | 本工具自定义 |
| `UNUSED_IMPORTS` | COUPLING 族 | inFusion 帮助文档 v1.8.0 Unnecessary Coupling 所依据的事实（计数口径见《度量口径》§0.7） | 文献 |
| `GAGD` | COUPLING 族 | inFusion 帮助文档 v1.8.0 GAGD（Global Access of Global Data）：一个类型读到的不同全局变量数（口径见《度量口径》§0.8） | 文献 |
| `GLOBAL_ACCESSES` | COUPLING 族 | 一个成员读到的不同全局变量数（口径见《度量口径》§0.8） | 本工具自定义 |
| `CROSS_PACKAGE_GLOBAL_ACCESSES` | COUPLING 族 | 一个类型读到的、属于别的包的全局变量数（口径见《度量口径》§0.8）；`GLOBAL_DATA_ACCESS` 判据所依据的事实 | 本工具自定义 |
| `AFD` | COUPLING 族 | Lanza & Marinescu 2006（God Class 判据） | 文献 |
| `ATFD_MAX` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `FDP_MAX` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `LAA_MIN` | COUPLING 族 | Lanza & Marinescu 2006 | 文献 |
| `IF` | COUPLING 族 | Martin 1994 | 文献 |
| `CE` | COUPLING 族 | Martin 1994 | 文献 |
| `CA` | COUPLING 族 | Martin 1994 | 文献 |
| `MAX_DEP_IF` | COUPLING 族 | 派生自 IF | 派生 |
| `A` | COUPLING 族 | Martin 1994 | 文献 |
| `DIT` | INHERITANCE 族 | Chidamber & Kemerer 1994（深度口径） | 文献 |
| `ANCESTORS` | INHERITANCE 族 | 本工具自定义 | 本工具自定义 |
| `DESCENDANT_RATIO` | INHERITANCE 族 | 本工具自定义 | 本工具自定义 |
| `NDD` | INHERITANCE 族 | Chidamber & Kemerer 1994 | 文献 |
| `HIT` | INHERITANCE 族 | Chidamber & Kemerer 1994 | 文献 |
| `AVG_NDD` | INHERITANCE 族 | inFusion 指标金字塔（平均继承宽度） | 文献 |
| `AVG_HIT` | INHERITANCE 族 | inFusion 指标金字塔（平均继承深度） | 文献 |
| `NPARAM` | 形态族 | Lanza & Marinescu 2006 | 文献 |
| `NLOC` | 形态族 | 派生自 LOC（去掉空行与注释） | 派生 |
| `MAX_LOC` | 形态族 | 派生自 LOC | 派生 |
| `AVG_LOC` | 形态族 | 派生自 LOC | 派生 |
| `MAX_CYCLO` | 形态族 | 派生自 CYCLO（McCabe 1976） | 派生 |
| `AVG_CYCLO` | 形态族 | 派生自 CYCLO（McCabe 1976） | 派生 |
| `MAX_NESTING` | 形态族 | Lanza & Marinescu 2006 | 文献 |
| `NSTATIC` | 形态族 | 本工具自定义 | 本工具自定义 |
| `NSTATIC_FIELDS` | 形态族 | 本工具自定义 | 本工具自定义 |
| `RFC` | 关系族 | Chidamber & Kemerer 1994 | 文献 |
| `NOO` | 关系族 | Chidamber & Kemerer 1994 | 文献 |
| `NOO_SUPERCLASS` | 关系族 | Chidamber & Kemerer 1994 | 本工具自定义（只数**父类**的覆盖，接口实现不算） |
| `NIF` | 关系族 | inFusion 帮助文档 v1.8.0 精神分裂类判据里的「实现的接口数」 | 文献（度量本身；把抽象类当契约来算的口径由本工具定义） |
| `NOI` | 关系族 | Chidamber & Kemerer 1994 | 文献 |
| `NNEW` | 关系族 | Lanza & Marinescu 2006 | 文献 |
| `INHERITED_USED` | 关系族 | Refused Bequest 判据 | 文献 |
| `INHERITED_OPS_USED` | 关系族 | Refused Bequest 判据 | 文献 |
| `ATTR` | 关系族 | 本工具自定义 | 本工具自定义 |
| `ACCESSED_TYPES` | 关系族 | 本工具自定义 | 本工具自定义 |
| `CPFD` | 关系族 | inFusion 帮助文档 v1.8.0 God Class 判据（CPFD：提供外部数据的胶囊数）；**「不相关」的读法与阈值 3 是本工具自定的** | 文献（度量本身；口径与数字是本工具自定） |
| `DELEGATIONS` | 关系族 | Fowler 1999（Middle Man） | 文献 |
| `DUP_LINES` | 关系族 | Lanza & Marinescu 2006（Duplicated Code） | 文献 |
| `DUP_LINES_LOCAL` | 关系族 | 本工具自定义 | 本工具自定义 |
| `DUP_LINES_SIBLING` | 关系族 | inFusion 帮助文档 v1.8.0 兄弟重复（Significant Sibling Duplication）所依据的事实；**计数口径与「兄弟」的读法是本工具自定的** | 文献（缺陷本身；口径是本工具自定） |
| `DUP_RATIO` | 关系族 | 本工具自定义 | 本工具自定义 |
| `CHAIN_LENGTH` | 关系族 | Lanza & Marinescu 2006（NSD） | 文献 |
| `INHERITED_FIELDS` | 关系族 | Refused Bequest 判据 | 文献 |
| `INHERITED_MEMBERS` | 关系族 | inFusion 帮助文档 v1.8.0 的 Refused Parent Bequest 判据（取比例的那些继承成员）；**「继承成员」的读法由本工具定义** | 文献（度量本身；读法由本工具定义） |
| `INHERITED_REFUSED` | 关系族 | inFusion 帮助文档 v1.8.0 的 Refused Parent Bequest 判据（既没被使用也没被重写的那些成员）；**「使用」的口径由本工具定义** | 文献（度量本身；口径由本工具定义） |
| `ATFD_W` | 跨过程族 | 本工具自定义（加权形式）；度量本身见 Hitz & Montazeri 1998；**权重（直访 2 / 访问器 1）是本工具的约定，没有可核到的出处**（本轮核实：Crossref 与 Springer Link 两个索引都查不到此前引用的 Berg & Zazworka 2012） | 本工具自定义（加权形式） |
| `CLIENT_CLASSES` | 跨过程族 | Lanza & Marinescu 2006（Divergent Change） | 文献 |
| `INDIRECT_DEPS` | 跨过程族 | 本工具自定义 | 本工具自定义 |
| `UNUSED_MEMBERS` | 跨过程族 | Fowler 1999（Speculative Generality） | 文献 |
| `RECURSIVE` | 跨过程族 | 本工具自定义 | 本工具自定义 |
| `AFFECTED_CALLERS` | 跨过程族 | 本工具自定义 | 本工具自定义 |
| `SHARED_ATTRIBUTES` | 跨过程族 | Fowler 1999（Shotgun Surgery） | 文献 |
| `D` | 包形态族 | Martin《Agile Software Development》(2002) 的主序列距离（Distance from the Main Sequence） | 文献 |
| `MIF` | 包形态族 | 本工具自定义（**没有可核到的出处，已定案**；按 Martin 1994 的 `I = Ce/(Ce+CA)` 写，本度量等于 `1/(1+类型数/(CE+CA))`） | 本工具自定义 |
| `PACKAGE_LOC` | 包形态族 | 本工具自定义 | 本工具自定义 |
| `PACKAGE_CYCLO` | 包形态族 | 本工具自定义 | 本工具自定义 |
| `DUP_LINES_PACKAGE` | 包形态族 | 本工具自定义 | 本工具自定义 |
| `CLUMP_PARAMS` | 包形态族 | Lanza & Marinescu 2006（Data Clumps） | 文献 |
| `SYS_TYPES` | 系统族 | 派生自 Overview Pyramid 的类数与包数 | 派生 |
| `SYS_PACKAGES` | 系统族 | 派生自 Overview Pyramid 的包数 | 派生 |
| `SYS_METHODS` | 系统族 | 派生自 Overview Pyramid 的方法数 | 派生 |
| `SYS_FREE_FUNCTIONS` | 系统族 | 派生自 Overview Pyramid 的方法数（自由函数单列） | 派生 |
| `SYS_GLOBALS` | 系统族 | 派生自 Overview Pyramid 的方法数（全局变量单列） | 派生 |
| `SYS_LOC` | 系统族 | 派生自 Overview Pyramid 的代码行数 | 派生 |
| `SYS_NLOC` | 系统族 | 派生自 NLOC | 派生 |
| `SYS_COMPLEXITY` | 系统族 | 派生自 Overview Pyramid 的圈复杂度总量 | 派生 |
| `SYS_AVG_COMPLEXITY` | 系统族 | 派生自 Overview Pyramid 的圈复杂度均值 | 派生 |
| `SYS_ABSTRACTNESS` | 系统族 | 派生自 Overview Pyramid 的抽象类型占比 | 派生 |
| `SYS_AVG_FANOUT` | 系统族 | 派生自 Overview Pyramid 的扇出 | 派生 |
| `SYS_CALLS` | 系统族 | 派生自 Overview Pyramid 的调用数 | 派生 |
| `SYS_DUPLICATION` | 系统族 | Lanza & Marinescu 2006 | 文献 |
| `SYS_TYPE_DEPS` | 系统族 | 派生自模型的依赖关系 | 派生 |
| `SYS_PACKAGE_DEPS` | 系统族 | 派生自模型的依赖关系 | 派生 |
| `IS_INTERFACE` | 类型标记族 | 类型种别标记（结构性谓词，不是度量） | 派生 |
| `IS_ABSTRACT` | 类型标记族 | 类型种别标记（结构性谓词，不是度量） | 派生 |
| `IS_ENUM` | 类型标记族 | 类型种别标记（结构性谓词，不是度量） | 派生 |
| `IS_STRUCT` | 类型标记族 | 类型种别标记（结构性谓词，不是度量） | 派生 |
| `IS_EXPORTED` | 类型标记族 | 是否对外导出（1 / 0；前端读 `export` 修饰符，见《度量口径》§0.6） | 本工具自定义 |
| `NPA` | 可见性族 | 缺陷预测文献的 NPA（公开属性数；Lanza & Marinescu 2006 的目录中作 NOPA） | 文献 |

### 2.1 十九个本工具自定义的度量：逐条评估

上表里标着「本工具自定义」的度量有两类：一类是**只为有出处的判据落的中间量**
（`GLOBAL_ACCESSES`、`CROSS_PACKAGE_GLOBAL_ACCESSES`、`NOO_SUPERCLASS`、`IS_EXPORTED`），
它们按定义不能单独当判据；另一类是**能独立评价的度量**，共 19 个。gap-list 的 C1 问的是
后者：每一个能不能换成文献里有名字的度量。**本轮逐条评估过了，结论是：绝大多数没有可追溯的
同名度量**，只有两三个能说出最接近的邻居，而邻居的口径并不一样。下表写的是**实现本身**
（读代码读出来的），不是印象。

| 度量 | 实现是什么 | 最接近的有名字的度量 | 差在哪 | 结论 |
|---|---|---|---|---|
| `CALLERS` | 调用这个方法的**不同方法**数 | 类型级扇入 `FANIN`（Chidamber & Kemerer 1994）计的是**类型** | 粒度不同：扇入是类型级，本度量是方法级 | 无同名度量；它是扇入在方法上的对应物 |
| `EXTERNAL_CALLS` | 方法调用的**外部方法**数：被调用者由工程内的类型声明，且不是方法自身所属类型的成员 | 无（文献的耦合族计的是方法读到的数据，不是方法发出的调用） | 文献里没有度量方法调用数的度量 | 无同名度量；它是 inFusion 帮助文档 v1.8.0 的 Intensive Coupling 所依据的度量 |
| `EXTERNAL_TYPES` | 外部调用所集中的类型数 | 无（文献的扇出计的是**类型**依赖的类型，不是方法调用的类型） | 文献里没有度量调用集中度的度量 | 无同名度量；它是 inFusion 帮助文档 v1.8.0 该判据的后半句 |
| `ANCESTORS` | 继承树上的**祖先个数**（所有路径；只算**层次边** —— 实现接口不算继承，见《度量口径》§4） | `DIT`（Chidamber & Kemerer 1994）计的是**深度** | 深度与个数不是同一个数 | 无同名度量可追溯 |
| `DESCENDANT_RATIO` | 包内类型的**传递后代**占包内类型数的比 | 继承族的 `DIT`/`NDD`/`HIT` | 那些是类型级，这一个是包级 | 无同名度量；是包级的继承形态 |
| `NSTATIC` | 类型的**静态成员**数（方法 + 字段） | `DSM`（Chidamber & Kemerer 1994，静态方法数） | DSM 只数静态方法，本度量还数静态字段 | `NSTATIC` = DSM + 静态字段数 |
| `NSTATIC_FIELDS` | 类型的**静态字段**数 | 无（DSM 只管方法） | — | 无同名度量；它是类型与所有人共享的状态 |
| `ATTR` | 类型的成员**访问到的不同属性**数（自有 + 外部） | `NOA`（Chidamber & Kemerer 1994）数的是**声明**的属性 | 「声明了多少」与「碰到了多少」不是一回事 | 无同名度量；它是类型的数据面 |
| `ACCESSED_TYPES` | 成员的**数据来自多少个类型**（去掉自己） | `FDP`（Lanza & Marinescu 2006）数的是**方法**的外部数据提供者 | FDP 是方法级且只算外部数据，本度量是类型级且并上自有数据 | 无同名度量；它是各成员 FDP 的并集 |
| `DUP_LINES_LOCAL` | 类型**内部**被复制的行数 | Fowler 1999「Duplicated Code」是坏味道，不是度量 | — | 无同名度量 |
| `DUP_RATIO` | 复制行数 / 成员 NLOC | 无 | — | 无同名度量 |
| `INDIRECT_DEPS` | 依赖的**传递闭包**的大小 | 依赖图的传递闭包本身 | 家族里没有给这个数起名字 | 无同名度量 |
| `RECURSIVE` | 成员**是否调用自己** | 无（架构层的 `CYCLIC_DEPENDENCIES` 是包级的环） | — | 无同名度量 |
| `AFFECTED_CALLERS` | 调用本类型成员的**成员**数 | 无可追溯 | 粒度与 `CALLERS` 对称 | 无同名度量；是 `CALLERS` 在类型上的对应物 |
| `MIF` | (CE + CA) / (类型数 + CE + CA) | Martin 1994 的不稳定度 `I` | 本度量等于 `1/(1+类型数/(CE+CA))`，见 C2 | 自定义（没有可核到的出处，已定案） |
| `ATFD_W` | 加权 ATFD：直接读字段记 2，经访问器读 1 | `ATFD`（Lanza & Marinescu 2006）数的是外部属性数 | 加权形式没有同名度量，**权重（2 / 1）没有可核到的出处**，见 C3 | 无同名度量；是 `ATFD` 的加权变体，权重按工具自定义声明 |
| `PACKAGE_LOC` | 包内成员的行数之和（含自由函数） | 无（文献有类型级 LOC） | 层级不同 | 是**有名字度量的和**（LOC 的和） |
| `PACKAGE_CYCLO` | 包内成员的复杂度之和（含自由函数） | 无（文献有类型级复杂度） | 层级不同 | 是**有名字度量的和**（复杂度的和） |
| `DUP_LINES_PACKAGE` | 本包代码行中被**另一个包**也写出同样一块的那些行数 | 无（文献的重复一族数的是两个类型共享的代码，层级是类型） | 文献里没有包这一层级上的重复度量 | 无同名度量；它是 inFusion 帮助文档 v1.8.0 Significant External Duplication 所依据的度量 |

**结论**：19 个里，15 个在文献里找不到可追溯的同名度量（其中 `ATFD_W` 是 `ATFD` 的加权变体，
权重本身没有可核到的出处），2 个是已有度量在另一层级的和
（`PACKAGE_LOC`、`PACKAGE_CYCLO`），1 个与文献度量只差一个字段（`NSTATIC` = DSM + 静态
字段），1 个没有可核到的出处（`MIF`）。因此**它们继续按「本工具自定义」声明**，并且仍然只被
允许支撑**本身有出处的判据** —— 这条规矩已经写在本仓库的规则文件与度量口径里。


## 3. 坏味道：36 条规则的出处与阈值出处

> 下表的判定式与代码里的规则文件**逐条核对过**：《坏味道设计报告》§2 的 36 条、
> 《度量口径》§9 的 35 条，以及《坏味道设计报告》§4.1 的跨语言判定式（37 行、
> **129 个「规则 × 语言」组合**）与八份规则文件**一致** —— 其中 124 个组合的判定式与规则文件
> 一字不差，另外 5 个是文档写明的「该语言不适用」（Go 与 Rust 没有实现继承；Go 与 C/C++ 没有
> 未使用的 import；Java 没有全局变量）。

| 规则 | 名称 | 出处 | 阈值出处 |
|---|---|---|---|
| `GOD_CLASS` | 上帝类 (God Class) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) God Class 判据；inFusion 帮助文档 v1.8.0 God Class | 学术基线：VERY_HIGH=47、FEW=5、TIGHT_COHESION=1/3（Lanza & Marinescu 2006） |
| `GOD_CLASS_INFUSION` | 上帝类（inFusion 口径）(God Class, inFusion form) | inFusion 帮助文档 v1.8.0 God Class（CPFD 多 ∧ WOC > 65 ∧ TCC < 1/3）；机制分析指出两套判据并存、各自标定 | 工具文档：WOC_GOD_CLASS=65、TIGHT_COHESION=0.333（均出自 inFusion 帮助文档）、CPFD_MANY=3（帮助文档只写「多」，**数值是本工具自定**） |
| `BLOB_CLASS` | 臃肿类 (Blob Class) | inFusion 帮助文档 v1.8.0 Blob Class（体量大 + 圈复杂度高 + 嵌套深） | 学术基线：LOC_BLOB_CLASS=1000；圈复杂度阈值由本工具标定 |
| `DATA_CLASS` | 数据类 (Data Class) | inFusion 帮助文档 v1.8.0 Data Class（轻量类 + 大量 getter/setter 或 public 属性 + 低复杂度 + 高频引用） | getter 阈值参考 PMD DataClass 的 3；其余项由本工具按语言标定 |
| `SCHIZOPHRENIC_CLASS` | 精神分裂的类 (Schizophrenic Class) | inFusion 帮助文档 v1.8.0 Schizophrenic Class（低内聚 + 定义大量接口 + 被不同 client 使用） | 本工具标定（inFusion 未给出数值）：内聚低于 0.2、兑现的契约多于一个、client 类型多于两个；JavaScript 少读契约那一段（该语言没有接口也没有抽象类） |
| `DISTORTED_HIERARCHY` | 扭曲的层次 (Distorted Hierarchy) | inFusion 帮助文档 v1.8.0 Distorted Hierarchy（继承过窄或过深） | 学术基线：DEPTH_HIERARCHY_MAX=6（研究指出人脑难记超过 6 层） |
| `UNDERUTILIZED_INTERFACE` | 未充分利用的接口 (Underutilized Interface) | inFusion 帮助文档 v1.8.0 Underutilized Interface（对外暴露但大量未被其他模块使用） | 本工具标定（inFusion 未给出数值）；JavaScript 的判据落在**导出的类型**上（`is_exported == 1 and fanin == 0 and nom >= 1`），C/C++ 与 Python 用 `is_abstract == 1`，其余五种用 `is_interface == 1` |
| `EXCESSIVE_COUPLING` | 过度耦合 (Excessive Coupling) | inFusion 帮助文档 v1.8.0 Intensive Coupling（调用大量外部方法，且集中于少数几个类） | 本工具标定（inFusion 未给出数值） |
| `DATA_CLUMPS` | 数据泥团 (Data Clumps) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Data Clumps；Fowler《Refactoring》 Data Clumps | 学术基线：项集大小 2~4、支持度 ≥3；本工具按「同一组参数出现于几个成员」标定 |
| `REFUSED_BEQUEST` | 被拒绝的继承 (Refused Bequest) | inFusion 帮助文档 v1.8.0 Refused Parent Bequest；Fowler《Refactoring》 Refused Bequest | 本工具标定（inFusion 未给出数值） |
| `TRADITION_BREAKER` | 传统破坏者 (Tradition Breaker) | inFusion 帮助文档 v1.8.0 Tradition Breaker；Fowler《Refactoring》 | 本工具标定（inFusion 未给出数值） |
| `MIDDLE_MAN` | 中间人 (Middle Man) | Fowler《Refactoring》 Middle Man（几乎全部方法都转交给另一个类） | 本工具标定（Fowler 未给出数值） |
| `UTILITY_CLASS` | 工具类 (Utility Class) | Fowler《Refactoring》 Utility Function 的类级形态；PMD 规则 UseUtilityClass | 本工具标定（Fowler 与 PMD 均未给出数值） |
| `DUPLICATED_CODE` | 重复代码 (Duplicated Code) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Duplicated Code；inFusion 帮助文档 v1.8.0 内部/外部/兄弟三型重复；Fowler《Refactoring》 Duplicated Code | 本工具标定：重复块口径为连续 5 行的规范化块 |
| `SIGNIFICANT_SIBLING_DUPLICATION` | 显著兄弟重复 (Significant Sibling Duplication) | inFusion 帮助文档 v1.8.0 三型重复之一（兄弟重复 Significant Sibling Duplication）；Lanza & Marinescu 2006 Duplicated Code（跨类重复） | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「兄弟」的读法（共享同一个直接父类型）是本工具自定 |
| `SIGNIFICANT_INTERNAL_DUPLICATION` | 类内显著重复 (Significant Internal Duplication) | inFusion 帮助文档 v1.8.0 类内重复（一个类型内部被写了两遍的代码）；Lanza & Marinescu 2006 Duplicated Code | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行） |
| `SIGNIFICANT_EXTERNAL_DUPLICATION` | 跨包显著重复 (Significant External Duplication) | inFusion 帮助文档 v1.8.0 三型重复之一（外部重复 Significant External Duplication，两个包写着同样的代码）；Lanza & Marinescu 2006 Duplicated Code（跨包重复） | 本工具标定：与 DUPLICATED_CODE 同口径（重复块为连续 5 行的规范化块，阈值 10 行）；「外部」的读法（同一个块被两个不同的包写出）由本工具定义 |
| `DIVERGENT_CHANGE` | 发散式修改 (Divergent Change) | Fowler《Refactoring》 Divergent Change（一个类因不同的原因而以不同的方式变化） | 本工具标定（Fowler 未给出数值） |
| `SPECULATIVE_GENERALITY` | 夸夸其谈的通用性 (Speculative Generality) | Fowler《Refactoring》 Speculative Generality（为永远不会出现的需求预留的抽象） | 本工具标定（Fowler 未给出数值） |
| `SHOTGUN_SURGERY` | 霰弹式修改 (Shotgun Surgery) | Fowler《Refactoring》 Shotgun Surgery；inFusion 帮助文档 v1.8.0 Shotgun Surgery | 本工具标定（inFusion 未给出数值） |
| `UNNECESSARY_COUPLING` | 多余耦合 (Unnecessary Coupling) | inFusion 帮助文档 v1.8.0 Unnecessary Coupling（文件 import 了它没有用到的类） | 结构判定，无阈值：有一个没被用到的 import 就是一条 |
| `GLOBAL_DATA_ACCESS` | 全局数据访问 (Global Data Access) | inFusion 帮助文档 v1.8.0 GAGD 族（Global Access of Global Data）：一个类型读了别的包的全局变量 | 结构判定，无阈值：读到一个就是一条 |
| `FEATURE_ENVY` | 特性依恋 (Feature Envy) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) Feature Envy（inFusion 与 iPlasma 采用同一套判据） | 学术基线：FEW=5、LAA=1/3（Lanza & Marinescu 2006） |
| `INTENSIVE_COUPLING` | 过度紧密耦合 (Intensive Coupling) | inFusion 帮助文档 v1.8.0 Intensive Coupling | 本工具标定：超过十次外部调用，且集中在至多三个类型里（inFusion 未给出数值） |
| `LONG_METHOD` | 过长方法 (Long Method) | Fowler《Refactoring》 Long Method | 本工具按语言行宽标定 |
| `BLOB_OPERATION` | 臃肿操作 (Blob Operation) | inFusion 帮助文档 v1.8.0 Blob Operation（又长又复杂的方法） | 学术基线：CYCLOMATIC_HIGH=10（Lanza & Marinescu 2006 的圈复杂度高带）；40 行是本工具标定（该语言「长方法」上限 80 行的一半） |
| `COMPLEX_METHOD` | 复杂方法 (Complex Method) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 圈复杂度 CYCLO；PMD 规则 CyclomaticComplexity | 学术基线：CYCLOMATIC_HIGH=10；本工具取更严一档 |
| `LONG_PARAMETER_LIST` | 过长参数列表 (Long Parameter List) | Fowler《Refactoring》 Long Parameter List；Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) | 本工具标定（Fowler 与文献均未给出数值） |
| `MESSAGE_CHAINS` | 过长的消息链 (Message Chains) | Fowler《Refactoring》 Message Chains；inFusion 帮助文档 v1.8.0 Message Chains | 学术基线：链长 >3；本工具取 5 |
| `DEEP_NESTING` | 过深的嵌套 (Deep Nesting) | inFusion 帮助文档 v1.8.0 Blob Class 判据中的「嵌套深」；Fowler《Refactoring》 Long Method | 本工具按语言标定 |
| `SAP_BREAKER` | 破坏稳定抽象原则 (SAP Breaker) | Martin《Design Principles and Code Packages》(1979) 的稳定抽象原则 SAP；inFusion 帮助文档 v1.8.0 SAP Breaker | 学术基线：容差 0.3（inFusion 帮助文档 v1.8.0） |
| `UNSTABLE_DEPENDENCIES` | 不稳定依赖 (Unstable Dependencies) | Martin《Design Principles and Code Packages》(1979) 的稳定依赖原则 SDP；inFusion 帮助文档 v1.8.0 Unstable Dependencies | 结构判定，无阈值 |
| `GOD_MODULE` | 上帝模块 (God Module) | Lanza & Marinescu《Object-Oriented Metrics in Practice》(Springer, 2006) 的上帝类判据，在模块的粒度上读；inFusion 帮助文档 v1.8.0 God Module | 学术基线：VERY_HIGH=47，模块背着十个；「模块」的读法是模型里的包，由本工具定义 |
| `BLOB_MODULE` | 臃肿模块 (Blob Module) | inFusion 帮助文档 v1.8.0 Blob Class（体量大、复杂度高），在模块的粒度上读 | 学术基线：LOC_BLOB_CLASS=1000；复杂度阈值取自类级判据 |
| `DATA_MODULE` | 数据模块 (Data Module) | inFusion 帮助文档 v1.8.0 Data Module（暴露太多数据、自己实现太少），在模块的粒度上读 | 属性的阈值取自 PMD DataClass 的 3；「模块」的读法是模型里的包 —— 一个只有常量、没有行为的包 —— 由本工具定义 |

## 4. 本轮做的修正

| 动作 | 对象 | 原因 |
|---|---|---|
| **删除** | `NOAP`（非公开属性数） | 没有任何文献里有这个度量，它只是 `NOA` 减 `NPA` 的算术差；本工具不新增一个只由别的度量减出来的度量 |
| **改名** | `AP` → `NPA` | 文献里的实名是 NPA（公开属性数），Lanza & Marinescu 2006 的目录中作 NOPA；原来的 `AP` 与那句「Lanza & Marinescu 2006」的归属都是本工具自己写的 |
| **补源** | `D` | 来源列原本是空的，补为 Martin《Agile Software Development》(2002) 的主序列距离 |
| **补源** | 28 个空来源的度量 | `LOC`、`NLOC`、`MAX_*`、`AVG_*`、`SYS_*` 归为派生自金字塔度量；`NPARAM` 归 Lanza & Marinescu 2006；`IS_*` 归为结构性谓词；`NSTATIC` 明确标为本工具自定义 |
| **补源** | `LCOM` | 原标本工具自定义，它是 `1 − LCC` 的口径，来源应为 Lanza & Marinescu 2006 |
| **带出处** | 37 条规则 × 9 份规则文件（327 个规则实例） | 规则文件新增 `source` 与 `thresholdSource` 两个字段，报告的 JSON 与 HTML 都会显示，于是每一条告警都自带出处 |
| **新增** | `CPFD` 度量与 `GOD_CLASS_INFUSION` 规则（八份规则文件） | 机制分析指出 inFusion 口径的 God Class 判据（CPFD 多 ∧ WOC > 65 ∧ TCC < 1/3）与 Lanza 口径并存、且各自标定。补上 `CPFD` 度量与第二套阈值之后，两套判据各自成一条规则，团队可以在自己的规则文件里只留一条。「不相关」的读法与 CPFD 的阈值 3 是本工具自定的，两处都写明 |

## 5. 参考文献

- **inFusion 帮助文档 v1.8.0（Hydrogen）** —— 24 类设计缺陷与阈值
- **Lanza, M.; Marinescu, R.《Object-Oriented Metrics in Practice》**（Springer, 2006）—— God Class 与 Feature Envy 判据、FEW=5、VERY_HIGH=47；Overview Pyramid 的原始提出
- **Chidamber, N.; Kemerer, C.** *A metrics suite for object-oriented design*, IEEE TSE, 1994 —— WMC、CBO、DIT、NOC、RFC、NOO、NOI 等
- **Hitz, M.; Montazeri, B.** *Measuring the quality of object-oriented software*, 1996 —— LCOM 的图论口径
- **McCabe, T.** *A complexity measure*, IEEE TSE, 1976 —— 圈复杂度
- **Martin, R. C.《Agile Software Development: Principles, Patterns, and Practices》**（Prentice Hall, 2002）—— 主序列距离 D；《Design Principles and Code Packages》(1979) 的 SAP 与 SDP
- **Fowler, M.《Refactoring: Improving the Design of Existing Code》**（Addison-Wesley）—— 坏味道目录
- **Riel, A.《Object-Oriented Design Heuristics》**（Addison-Wesley, 1996）
- **（已撤下）Berg, R.; Zazworka, M.** *Towards a framework for measuring the effectiveness of the HIT-MEP metric*, 2012 —— 原先记为加权 ATFD 的出处；本轮在 Crossref 与 Springer Link 两个索引里都查不到（对照检索有效），作者首字母与可查记录（**N.** Zazworka）也不符，故撤下，`ATFD_W` 改按本工具自定义声明
- **Henry, S.; Kafura, D.** *Using structured decomposition to facilitate modeling and analysis*, IEEE TSE, 1981
- **Rebro, D.; Rossi, B.; Chren, S.** *Source Code Metrics for Software Defects Prediction*, 2023 —— NPA 与 NPM 的定义与用法
- **Marinescu, R.** *Detection strategies: metrics-based rules for detecting design flaws*, ICSM 2004 —— 检测策略的原始定义

---
