> **English** | [../zh/archguard-benchmark.md](../zh/archguard-benchmark.md)

# ArchGuard Benchmark - What ArchGuard Does and What We Took From It

> **Scope**: a comparison between ArchGuard, the open source architecture governance platform that
> Thoughtworks started, and this tool. The question is not "which one is better" but "what does
> ArchGuard do that we do not, and what of it is worth taking".
>
> **Method**: the public pages of ArchGuard were read directly (the overview, the feature pages, the
> release notes of 1.6.0 and the readme of the repository), and the report layer of this tool was
> read directly as well. Every statement about ArchGuard below is taken from those pages and names
> its source. Every statement about this tool was measured in this round.
>
> **Date of the comparison**: the state of ArchGuard in the release 1.6.0, the last commit of its
> repository about six months before this round.

## 1. What ArchGuard is

ArchGuard is an open source architecture governance platform for distributed systems. Its idea is
the **three-state model with a double ring of guardianship**:

| State | What it holds | How ArchGuard serves it |
|---|---|---|
| Design | the target architecture | a DSL for architecture design, analysis and governance (Fklang) and an architecture workbench |
| Development | the architecture that is implemented | scanning, visualisation, custom analysis and governance |
| Runtime | the architecture that runs | an APM tool (planned) |

The part that is implemented and that a user sees is the **development state**. It holds:

- **Scanning** - a scanner CLI, a Gradle plugin and a library, with pluggable rules.
- **Visualisation on the C4 model** - the same system is looked at on four levels: the context
  (an API service map of the producers and the consumers), the container (with a database map),
  the component and the code (modules, packages, classes and methods).
- **Advanced analysis** - the modules that are unstable, and the precise test and change analysis
  between the containers.
- **Architecture metrics in five dimensions** - volume (oversized components), coupling (hub
  components, too deep calls, cyclic dependencies), cohesion (shotgun modification), redundancy
  (redundant elements, over-generalization) and quality (test protection).
- **Governance** - rules for SQL, for test smells, for comments and for web APIs, with the
  severities HINT, WARN, INFO and BLOCKER.
- **Insight** - a small query language over the analysis data, so that a team can ask its own
  questions without waiting for the tool to grow a button for them.

The deployment is a web application: a backend, a frontend, MySQL and InfluxDB, started with
docker compose. The frontend is written in Kotlin and draws the graphs with SVG and Canvas, so
the pictures are part of the product and not a report that is exported from it.

## 2. The comparison

| Capability | ArchGuard | This tool, before this round | This tool, now |
|---|---|---|---|
| Dependency graph | drawn per C4 level, interactive | the edges of the model were a flat table in the HTML report and an array in the JSON report | a dedicated interactive page, on the package level and on the type level |
| Layers of the architecture | four levels (context, container, component, code) | none | the dependency order is drawn in layers, the packages that nothing depends on at the top |
| Cycles | a metric of the coupling dimension | the CYCLIC_DEPENDENCIES rule at the architecture layer | the same rule, and the cycles are drawn, listed and marked on the map |
| Hub components | a metric of the coupling dimension | CBO, fan-in and fan-out as measures | the same measures, and the hubs are named in the report and on the map |
| Export of the graph for another tool | the ecosystem draws the same data with Mermaid | none | the page writes the graph out as a Mermaid diagram, with a copy button |
| Service map (API producers and consumers) | yes | no | open |
| Database map (JPA, JDBI, MyBatis) | yes | no | open |
| Change impact analysis (a commit range) | yes | no | open |
| Design state (the target architecture) | yes, as a DSL | no | open |
| Insight (a query language over the data) | yes | no | open |
| Metrics | the five dimensions as dashboards | 105 measure ids, 30 kinds of defect, the QDI | the same, and the QDI is aggregated by the quality model |
| Custom rules | pluggable rules | YAML rule files, every threshold editable | the same |
| Languages | Java, Kotlin, C#, TypeScript, JavaScript, Go, Python | nine frontends | the same nine frontends |
| The form of the report | a web application with a database | a command line that writes a self-contained page and a JSON report | the same, plus the dependency map |
| Runtime state | planned, with APM | none | open |

## 3. The gaps that were found

| # | Gap | What it costs | Status |
|---|---|---|---|
| G1 | The dependencies were a list of edges and nothing else. A reader who wanted to know whether two packages form a cycle, or which package everything depends on, had to read the list and hold it in their head | the shape of the architecture is invisible in the report | closed this round |
| G2 | No layers. The direction of the dependencies was not shown anywhere | a wrong layering is found late, when the code is already written | closed this round |
| G3 | No hubs. The measures said how coupled a package is, but the report did not say which packages carry the coupling | the place where a change travels far is not named | closed this round |
| G4 | No export of the graph. The data could only be read inside the tool | the architecture cannot be put into a wiki page or into a design document | closed this round |
| G5 | The HTML report lists every edge of the model, so the page grows with the size of the project | a report of a large project is slow to open and hard to read | open |
| G6 | No service map and no database map. The model records what an entity uses, but not that a call leaves the process or that a query goes to a table | the couplings that cross a process boundary are invisible | open |
| G7 | No change impact analysis. The snapshot compares the findings of two runs, but not the range that a change would reach | the tests of a change are chosen by hand | open |
| G8 | No design state. There is no target architecture to compare the implementation with | the architecture is described in a document that the tool never reads | open |
| G9 | No insight. The JSON report is a contract, but there is no way to ask a question that was not thought of in advance | every new question needs a new feature | open |
| G10 | The C4 levels of the system context and of the container are not in the model. The model knows packages and types | a service cannot be looked at as a unit | open |

## 4. What was built this round: the dependency map

### 4.1 The command

| Option | Meaning |
|---|---|
| `--deps-html <file>` | write the dependency map as a page of its own |
| `--deps-level <x>` | the level the map is drawn on: `package` (the default) or `type` |

The map is written before the report, and the report of the run points at it:

```
arch-analyzer analyze -s <source-root> --html report.html --deps-html deps.html
```

The link in the report is relative, so the two files can be archived together or moved as a pair.

### 4.2 What the page does

| Part | What it does |
|---|---|
| The drawing | the dependency graph, drawn on the server as an SVG, so that the page is the same in every browser, can be printed and can be archived |
| Move and zoom | the wheel zooms on the point under the cursor, the pointer drags the picture, and every point of the screen is turned into a point of the drawing first, so that the picture behaves the same on every screen |
| The kind chips | ACCESS, CALL, REFER, INHERIT and GLOBAL_ACCESS are drawn in five colours; a chip hides or shows the edges of its kind |
| The search | finds a node by name or by FQN, marks the ones that match and dims the others |
| The focus | a click on a node dims everything that does not depend on it and does not depend on it, and opens a panel that names what the node depends on and what depends on it; every entry of the panel is a link that moves the focus |
| The cycles only mode | leaves only the nodes that are in a cycle and the edges between them |
| The hubs | the nodes with the most dependencies, with their layer and the number of their dependencies |
| The cycles | the cyclic components of the graph, as they were found |
| The Mermaid export | the same graph as a Mermaid diagram, for a wiki page or for another tool that draws such diagrams, with a copy button |

Nothing is loaded from the network: the page carries its own style, its own script and its own
data, so it works from a file, from a build artifact or from an archive.

### 4.3 How the drawing is computed

The drawing is done on the server, in three classical steps, so that it is the same every time
and so that the tests can check the geometry:

1. The cyclic components are condensed into single blocks, because the members of a cycle depend
   on each other and no order of them is right.
2. The blocks are put into layers: a block is one layer below the deepest block it depends on.
   The block that nothing depends on is at the top.
3. The blocks inside a layer are ordered by the barycentre of their neighbours, so that the lines
   of the picture cross as little as possible.

The edges come from the relations of the model, so that the map and the JSON report always tell
the same story. An edge of the package level is the union of the edges of the types it holds, the
kind of an edge is the set of the kinds of the relations behind it, and its weight is their number.

The cycles of the map are the cycles of the relation graph. The CYCLIC_DEPENDENCIES rule of the
architecture layer works on the import graph of the packages, which is a different graph; both
are reported and neither pretends to be the other.

### 4.4 The measured numbers

| Corpus | Nodes | Edges | Layers | Cycles | The page | The whole run |
|---|---|---|---|---|---|---|
| The Java sample of the frontend (3 packages) | 3 | 2 | 1 | 1 | 24.6 KB | under a second |
| The narrow Python corpus (1384 modules, 50 packages) | 50 | 188 | 3 | 2 | 98 KB | 87 seconds |

The interactions of the page were checked in a browser on the Java sample: a click on a node
opens the panel and marks the two edges of the node, the search finds 1 of 3 nodes, the cycles
only mode leaves 2 of 3 nodes, the reset restores all of them, and the Mermaid export holds the
header and the two edges.

The regression tests of the round are in the core: 10 for the graph and the layout, 7 for the
page and 5 for the command line. Turning the drawing off makes 4 of them fail, and turning the
cycle detection off makes 2 of them fail; the 178 tests of the core pass with both of them on.

## 5. What stays open

The six gaps that this round did not close are not forgotten: they stand in the table of
section 3 with the state "open". The benchmark against ArchGuard is a document of its own;
the gap list of this repository keeps the gaps of the analysis itself. They are, in the
order of what they cost:

1. **G5** - the report of a large project lists every edge. The fix is to page the table and to
   point at the map instead of repeating it.
2. **G6** - the service map and the database map. The model has to learn what a remote call and a
   database access are, in every language; that is a change of the model and not of the report.
3. **G7** - the change impact analysis. The tool has the call graph; what it does not have is the
   diff of a commit range, and the rule that says which of the changed entities reach which of the
   others.
4. **G8** - the design state. A target architecture that the tool can read, and the difference
   between it and the implementation.
5. **G9** - the insight. The JSON report is a contract, but a team cannot ask a question the tool
   was not told about. The fix is a small query language over the report, the way ArchGuard has
   one over its database.
6. **G10** - the levels of the system context and of the container. The model knows packages and
   types, so a service cannot be looked at as a unit. The fix is to let a project name its
   services and to draw the map on that level as well.

## 6. The sources

| What | Where |
|---|---|
| The idea, the three states, the features | <https://archguard.org/> |
| The overview of the pages | <https://archguard.org/overview> |
| The database map | <https://archguard.org/overview/database-map> |
| The component overview and the five dimensions | <https://archguard.org/overview/module-analysis> |
| The service map | <https://archguard.org/overview/services-map> |
| The change impact analysis | <https://archguard.org/overview/change-detect> |
| The insight query language | <https://archguard.org/overview/insight> |
| The release 1.6.0 (the database map, the change analysis) | <https://archguard.org/release/archguard-1-6-0> |
| The repository and the frontend | <https://github.com/archguard/archguard> |

The other documents of this repository that describe what this tool measures are
[metric-definitions.md](metric-definitions.md) and [gap-list.md](gap-list.md).
