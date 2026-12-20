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

| Capability | ArchGuard | This tool, at the start of the benchmark | This tool, now |
|---|---|---|---|
| Dependency graph | drawn per C4 level, interactive | the edges of the model were a flat table in the HTML report and an array in the JSON report | a dedicated interactive page, on the package level and on the type level, and the report of the same run links into it edge by edge |
| The edges in a report | the graph is the view; the edges are reached through it | every edge of the model was a row of a table | one row per pair of packages, with the number of the edges of the model behind it, and a link into the map |
| Layers of the architecture | four levels (context, container, component, code) | none | the dependency order is drawn in layers, the packages that nothing depends on at the top |
| Cycles | a metric of the coupling dimension | the CYCLIC_DEPENDENCIES rule at the architecture layer | the same rule, and the cycles are drawn, listed and marked on the map, and the finding of a cycle names the edge that closes it and the type that causes it |
| Hub components | a metric of the coupling dimension | CBO, fan-in and fan-out as measures | the same measures, and the hubs are named in the report and on the map |
| Export of the graph for another tool | the ecosystem draws the same data with Mermaid | none | the page writes the graph out as a Mermaid diagram, with a copy button |
| Service map (API producers and consumers) | yes | no | a service map, drawn from the services the project declares |
| Database map (JPA, JDBI, MyBatis) | yes | no | the same map, with the databases the project declares |
| Change impact analysis (a commit range) | yes | no | the reach of a change: the diff of the range, the entities in the files it touched and everything that uses them |
| Design state (the target architecture) | yes, as a DSL | no | a design the project declares, and the dependencies of the code that go against it |
| Insight (a query language over the data) | yes | no | closed this round |
| Metrics | the five dimensions as dashboards | 111 measure ids, 34 kinds of defect, the QDI | the same, and the QDI is aggregated by the quality model |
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
| G5 | The HTML report lists every edge of the model, so the page grows with the size of the project | a report of a large project is slow to open and hard to read | closed this round |
| G6 | No service map and no database map. The model records what an entity uses, but not that a call leaves the process or that a query goes to a table | the couplings that cross a process boundary are invisible | closed this round |
| G7 | No change impact analysis. The snapshot compares the findings of two runs, but not the range that a change would reach | the tests of a change are chosen by hand | closed this round |
| G8 | No design state. There is no target architecture to compare the implementation with | the architecture is described in a document that the tool never reads | closed this round |
| G9 | No insight. The JSON report is a contract, but there is no way to ask a question that was not thought of in advance | every new question needs a new feature | closed this round |
| G10 | The C4 levels of the system context and of the container are not in the model. The model knows packages and types | a service cannot be looked at as a unit | closed this round |

## 4. What the dependency map brought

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

The regression tests of that round are in the core: 10 for the graph and the layout, 7 for the
page and 5 for the command line. Turning the drawing off makes 4 of them fail, and turning the
cycle detection off makes 2 of them fail; the 178 tests of the core pass with both of them on.

## 5. What was built this round: the table of the dependencies

### 5.1 The gap, measured

The HTML report wrote one table row for every relation of the model. A relation is a pair of
entities that know about each other, so the number of rows grew with the size of the project.
On the narrow Python corpus (1384 modules, 50 packages) the model holds **40918** edges, and
the report wrote **40918 rows**: a dump of the model, not a view of the architecture.

### 5.2 What the table holds now

The table holds one row per pair of packages: the architecture, seen from the outside. The page
says how many edges of the model lie behind each row, and it says where every edge of the
model is: the JSON report carries them all, and the dependency map draws them.

| Part | What it does |
|---|---|
| The rows | one per pair of packages, the pairs that carry the most edges of the model first |
| The kinds | the kinds of the relations behind the edge, with their numbers |
| The cycle mark | the edge that closes a cycle is marked; the edge between two packages that are each in a cycle, but that closes neither, is not |
| The link | every row opens the dependency map on that pair of packages |
| The search | the packages of the edges can be searched |
| The kind chips | the marks of one kind can be taken out of the rows; a row whose kinds are all taken out disappears |
| The cycles only mode | leaves the edges that close a cycle |

### 5.3 The link into the map

The link carries the pair in the fragment of the address of the map
(`deps.html#focus=com.example.a~com.example.b`). The map reads the fragment when it opens: it
marks the two packages, dims everything that is not related to them, centres the picture
between them, and writes the pair above the drawing with a link that shows the whole graph
again. The link is only made when the map was drawn on the package level, because a package is
not a node of a map of the types.

### 5.4 The JSON report

The JSON report keeps every edge of the model in `relations.edges`, and it now carries the same
package-level view in `relations.byPackage`: one entry per pair of packages, with the number of
the edges behind it, the kinds and the mark of the cycle. The report, the map and the JSON
therefore speak about the same pairs.

### 5.5 The measured numbers

The narrow Python corpus (1384 modules, 50 packages), the same run in both cases:

| Measure | The old report | The new report |
|---|---|---|
| The rows of the table of the dependencies | 40918 | 188 |
| The size of the HTML page | 28.8 MB | 22.0 MB |
| The size of the JSON report | 20.2 MB | 20.2 MB |
| The size of the dependency map | 98.7 KB | 101.3 KB |
| The whole run | 84.9 seconds | 86.7 seconds |

The JSON report grows by 28 KB, which is the package-level view it now carries; it keeps all
40918 edges, because the machine contract is not allowed to lose anything. The HTML page
shrinks by 6.8 MB and the table of the dependencies is 217 times shorter. The run needs two
seconds more, which is the package graph and the aggregate of the JSON.

The page is still large, because the table of the entity metrics holds a pill for every measure
of every entity. That is another table and another story.

The regression tests of this round are in the core: 10 for the table of the dependencies, 1 for
the cycle mark of an edge, 1 for the focus of the map and 1 for the command line. Turning the
aggregation off makes 10 of them fail, turning the links into the map off makes 2 of them fail,
and turning the focus of the map off makes 1 of them fail; the 191 tests of the core pass with
all of them on.

## 6. What was built this round: the questions a team can ask

The rules of the tool decide which defects are reported, and they are fixed when the rule file
is written. A team that wants to ask a question nobody thought of - which packages depend on the
service layer, which entities are both complex and widely coupled - should not have to wait for
a new rule. The query language is that question.

### 6.1 The language

```
edge kind == CALL and to_package =~ /service/
entity kind == CLASS and CYCLO > 20
```

| Part | What it does |
|---|---|
| The subject | `edge` asks about the dependencies, `entity` asks about the entities the measures were computed for |
| The fields of an edge | `kind`, `from`, `to`, `from_package`, `to_package`, `from_file`, `to_file` |
| The fields of an entity | `name`, `package`, `kind`, `file`, `location` and every measure of the run |
| The operators | `==`, `!=`, `=~` (the pattern is searched for), `contains`, `startsWith`, `>`, `>=`, `<`, `<=` |
| The values | a text in quotes, a pattern between slashes, a number, `true` or `false` |
| The logic | `and`, `or`, `not` and parentheses |

A question about a field that does not exist is refused with the list of the fields that do: a
question about something nobody has is a mistake of the question, and the tool says so instead of
answering with nothing.

### 6.2 The command

| Option | Meaning |
|---|---|
| `--query <text>` | ask the question and print the answer |
| `--query-output <file>` | write the answer as JSON, so that a build can read it |

The answer is printed as a table; the JSON file holds every row, also when there are more rows
than the 200 the console shows.

### 6.3 The measured numbers

The narrow Python corpus (1384 modules, 50 packages) holds 40918 edges. The question `edge kind
== CALL` answers with 13648 of them, and the question `edge kind == CALL and to_package =~
/service/` answers with none: the standard library of Python has no package that is named
*service*. The question `entity kind == CLASS and CYCLO > 20` answers with 367 classes of that
corpus. On the code of this repository the question `edge kind == CALL and to_package =~ /report/`
answers with 132 edges, and `entity kind == CLASS and CYCLO > 20` answers with 27 classes.

A question costs nothing worth measuring. With the model of the corpus written out once, the
analysis of that model takes 53.5 seconds and 55.4 seconds without a question, and 54.1 seconds
and 54.4 seconds with one, because the model and the measures are computed anyway. The run that
reads the sources is not comparable: the Python frontend hands the work to a real Python
interpreter, and that process needs 151 seconds for the 1384 modules of the corpus.

The regression tests of the round are in the core: 11 for the language and the engine, 3 for the
command line. Turning the matching off makes 9 of them fail, and turning the refusal of an
unknown field off makes 3 of them fail; the 205 tests of the core pass with both of them on.

## 7. What was built this round: the service map and the database map

### 7.1 The gap, and what the tool cannot learn by itself

ArchGuard looks at the same system on four levels of the C4 model: the context (the service
map of the API producers and the consumers), the container (the service map with the
database map), the component and the code. This tool had the last two: packages and types.

The model cannot learn the other two by itself. Whether a call leaves the process is a
property of the deployment and not of the code: the same method is a remote call in one
deployment and a local call in the next. Whether a query reaches a table is a property of
the framework and not of the code. Only the project knows which of its services are separate
processes, and which packages talk to which database. So the project declares it, and the
tool draws the map of what it was told - and says out loud what it does not know.

### 7.2 The declaration

The architecture file that sits next to the rule file carries the services and the
databases:

```
architecture:
  services:
    - name: order-service
      description: The orders of the shop
      packages:
        - com.example.order
      exposes:
        - POST /orders
  databases:
    - name: orders-db
      kind: mysql
      packages:
        - com.example.order.store
```

| Part | What it does |
|---|---|
| `name` | the name of the service or of the database |
| `packages` | the packages that belong to it; a name covers the package itself and the packages below it |
| `exposes` | the interfaces a service offers |
| `kind` | what kind of database it is |
| `description` | what it does, in the words of the project |

A service that is declared twice, or without a name, is refused: a declaration that cannot
be read is not a map.

### 7.3 The map that is drawn from it

| Where | What it holds |
|---|---|
| The report, section "Service map" | the services, the packages each of them holds, the interfaces it offers, the services that use it and the services it uses |
| The report, section "Service dependencies" | one row per pair of services, with the kinds of the relations behind it and their number |
| The report, section "Database map" | the databases, their kind, the services that reach them and the packages that talk to them |
| The JSON report | the same, under `services` and `databases` |
| The dependency map | the same graph, drawn as a page of its own, on the level of the services or of the containers |

The edges of the service map are not taken from the declaration: they are the relations of
the model, read at the level of the services. The declaration says which packages belong to
which service; the model says which service calls which one, and how often.

What the map does not cover is said out loud: the packages that no service claims are
counted in the report, and a package that the declaration names but the model does not have
is named as well.

The map is drawn on the level of the services with `--deps-level service`, and on the level
of the containers with `--deps-level container`; the second one holds the databases as well.

### 7.4 The measured numbers

The code of this repository, the core module, with a declaration of four services and one
database:

| Measure | The number |
|---|---|
| The services of the declaration | 4, holding 2, 8, 1 and 1 packages |
| The edges between the services | 6, with 804, 487, 119, 33, 12 and 1 relations behind them |
| The edges to the databases | 1 |
| The packages that belong to no service | 1 (the command line) |
| The size of the HTML report | 2033648 bytes with the map, 2031189 without |
| The size of the JSON report | 2013617 bytes with the map, 2011211 without |
| The whole run | 13.9, 14.2 and 14.8 seconds with the map, 13.6, 13.9 and 14.6 without |

The map of the services of that run has 4 nodes and 6 edges in 2 layers, and one cycle: the
engine and the model depend on each other. The map of the containers has 5 nodes and 7 edges,
the database among them.

The two sections of the report cost 2459 bytes of the page and 2406 bytes of the JSON, and
the map itself costs nothing worth measuring: the run takes the same time with and without
it.

The regression tests of the round are in the core: 11 for the declaration and the map, 7 for
the report and 5 for the command line. Turning the edges between the services off makes 6 of
them fail, turning the edges to the databases off makes 3 of them fail, and turning the
sections of the report off makes 8 of them fail; the 228 tests of the core pass with all of
them on.

## 8. What was built this round: the design state

### 8.1 The gap

ArchGuard has three states: the design, the development and the runtime. The
design is the architecture the project wants, written in a DSL and checked
against the code. This tool had the development state only: it said what the
code does, and it had nothing to put that against.

### 8.2 The declaration

The architecture file that sits next to the rule file carries the design as
well:

```
architecture:
  design:
    enabled: true
    severity: HIGH
    score: 3.0
    layers:
      - name: domain
        packages:
          - com.example.domain
      - name: application
        packages:
          - com.example.application
      - name: infrastructure
        packages:
          - com.example.infrastructure
```

The layers are written from the most abstract to the most concrete. A layer
may depend on the layers above it, and never on the ones below it. A project
that wants a different rule names the dependencies it allows:

```
    allowed:
      - from: application
        to: domain
```

When the project names them, only those are allowed; the order of the layers
decides nothing then.

### 8.3 The difference between the design and the code

| Where | What it holds |
|---|---|
| The findings of the run | one finding per dependency the design does not allow, with the two layers, the number of the relations behind it and their kinds |
| The report, section "Design" | the layers, the dependencies between them, and the verdict of the design on each of them |
| The JSON report | the same, under `design` |

The packages that belong to no layer of the design are counted in the report:
the design does not cover them, and the tool says so instead of pretending
that they are fine.

### 8.4 The measured numbers

The code of this repository, the core module, with a declaration of twelve
layers:

| Measure | The number |
|---|---|
| The layers of the declaration | 12, holding all 12 packages of the module |
| The dependencies between the layers | 42 |
| The dependencies the design does not allow | 5, with 18, 9, 6, 5 and 1 relations behind them |
| The packages that belong to no layer | 0 |
| The size of the HTML report | 2109751 bytes with the design, 2100082 without |
| The size of the JSON report | 2093465 bytes with the design, 2083217 without |
| The whole run | 15.5, 15.6 and 15.7 seconds with the design, 15.0, 15.0 and 15.1 without |

The five violations are real: the analysis pipeline uses the quality model,
the snapshots and the architecture layer, and the model package uses the
frontend package. The declaration that was written for this measurement put
those layers the wrong way round, and the tool said so.

The section of the report costs 9669 bytes of the page and 10248 bytes of the
JSON, and the check itself costs nothing worth measuring: the run takes the
same time with and without it.

The regression tests of the round are in the core: 8 for the design and the
violations, 5 for the report and 2 for the command line. Turning the
detection of the violations off makes 2 of them fail, and turning the section
of the report off makes 5 of them fail; the 243 tests of the core pass with
both of them on.

## 9. What was built this round: the change impact

### 9.1 The gap

The snapshot of the tool compares the findings of two runs: it says what is new since the last
time. It says nothing about the range a change would reach. A team that wants to know which
tests a change needs picks them by hand, and the picking is where the mistakes happen.

The call graph the tool has was not the missing part; the diff was. The diff lives in the
repository, and git knows it.

### 9.2 The command

| Option | Meaning |
|---|---|
| `--impact <range>` | the reach of a change: the range of commits to read, for example `HEAD~3..HEAD` |

The range is handed to git as one argument, and git reads an argument that starts with a dash as
an option. A range that does not start with a letter or a digit is refused before git is called,
and a range that git cannot read ends the run with the reason of git and the exit code 2.

### 9.3 How the reach is computed

| Step | What happens |
|---|---|
| The diff | `git diff --name-only <range>` gives the files the range touched; nothing is guessed |
| The changed entities | the entities the model holds in those files; a file of the model and a file of the diff are the same file when one of the two paths ends with the other |
| The reach | from every changed entity to the entities that use it, and from those to the entities that use them |
| The distance | a changed entity is at distance zero, an entity that uses it at distance one, and so on; the longest distance is how far the change travels |

The distance is what a team needs to choose the tests of a change: the entities that are close to
it are the ones that break first.

### 9.4 Where it is shown

| Where | What it holds |
|---|---|
| The command line | five lines: the changed files, the changed entities, the impacted entities, the packages reached and the longest reach |
| The report | the "Change impact" section: the same numbers and a table of the impacted entities with their distance; the page holds 200 rows of it, the JSON report holds all of them |
| The JSON report | the same content under `changeImpact` |

### 9.5 The measured numbers

The code of this repository, the core module, with the range `HEAD~3..HEAD`:

| Measure | The number |
|---|---|
| The files the range touched | 16 |
| The entities in them | 299, of them 193 methods, 83 fields, 12 records, 10 types and 1 package |
| The entities the change reaches | 17, over 4 packages |
| The longest reach | 2 steps |
| The size of the HTML report | 2158497 bytes with the section, 2153124 without |
| The size of the JSON report | 2245130 bytes with the block, 2137320 without |
| The whole run | 15.5, 16.0 and 17.1 seconds with the section, 15.4, 15.5 and 15.1 without |

Twelve of the 17 entities the change reaches use a changed class directly: the two entry points
of the dependency graph, the eight methods of the writer of the dependency map, and `ReportFacts`
with its `empty()`. The other five are two steps away, and they use one of those twelve.

The section of the report costs 5373 bytes of the page and 107810 bytes of the JSON. The JSON
grows more than the page because it carries all 299 changed entities, while the page shows the
17 entities the change reaches. The check itself costs nothing worth measuring: the run takes
the same time with and without it.

The regression tests of the round are in the core: 6 for the reach itself, 3 for the diff, 3 for
the report and 3 for the command line. Turning the propagation off makes 4 of them fail, and
turning the section of the report off makes 3 of them fail; the 258 tests of the core pass with
both of them on.

## 10. What stays open

No gap of the list of section 3 is open any more: G7 was closed this round, and the ten of them
are all closed. What is still missing against ArchGuard is the runtime state, the row of the
table of section 2 that is still marked "open": the readings of a running system, with an APM
behind them. That is not a gap of the analysis of the source, and the gap list of this repository
keeps the gaps of the analysis itself - three of them are open there, and that list is a document
of its own.

## 11. The sources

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
