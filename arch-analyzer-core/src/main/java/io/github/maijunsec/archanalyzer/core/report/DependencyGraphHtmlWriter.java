/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.core.report;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraphLayout;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes the dependency map of a system as a self-contained HTML page.
 *
 * <p>The JSON report carries every edge of the model, and the HTML report
 * lists them. Neither of them shows the shape of the architecture: a reader
 * who wants to know whether two packages form a cycle, or which package
 * every other package depends on, has to read the list and do the work in
 * their head.
 *
 * <p>This page is that picture. It holds the drawing of the dependency
 * graph, and the drawing is done on the server, so the page is the same in
 * every browser, can be archived as it is and can be printed. The script
 * inside it only adds what a picture cannot do by itself: it moves, it
 * filters, it focuses on one node, and it writes the picture out as a
 * Mermaid diagram that another tool can draw.
 *
 * <p>Nothing is loaded from the network: the page has no script and no style
 * of its own beyond what it carries, so it works from a file, from a build
 * artifact or from an archive.
 */
public final class DependencyGraphHtmlWriter {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** The colour of every kind of dependency. */
    private static final Map<RelationKind, String> COLORS = colors();

    private static Map<RelationKind, String> colors() {
        Map<RelationKind, String> map = new LinkedHashMap<>();
        map.put(RelationKind.ACCESS, "#d29922");
        map.put(RelationKind.CALL, "#3fb950");
        map.put(RelationKind.REFER, "#4f8cff");
        map.put(RelationKind.INHERIT, "#db8b5b");
        map.put(RelationKind.GLOBAL_ACCESS, "#a371f7");
        return map;
    }

    /** Writes the page to a file. */
    public void write(AnalysisResult result, Path target, DependencyGraph.Level level)
            throws IOException {
        write(result, target, level, null);
    }

    /**
     * Writes the page to a file.
     *
     * @param result   the analysis whose model holds the dependencies
     * @param target   the file the page is written to
     * @param level    the level of abstraction the map is drawn on
     * @param topology the architecture the project declares
     * @throws IOException when the page cannot be written
     */
    public void write(AnalysisResult result,
                      Path target,
                      DependencyGraph.Level level,
                      ServiceTopology topology) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toHtml(result, level, topology), StandardCharsets.UTF_8);
    }

    /**
     * Renders the page.
     *
     * @param result the analysis whose model holds the dependencies
     * @param level  the level of abstraction the map is drawn on
     * @return the page
     */
    public String toHtml(AnalysisResult result, DependencyGraph.Level level) {
        return toHtml(result, level, null);
    }

    /**
     * Renders the page.
     *
     * @param result   the analysis whose model holds the dependencies
     * @param level    the level of abstraction the map is drawn on
     * @param topology the architecture the project declares
     * @return the page
     */
    public String toHtml(AnalysisResult result,
                         DependencyGraph.Level level,
                         ServiceTopology topology) {
        DependencyGraph graph = DependencyGraph.of(result.model(), level, topology);
        DependencyGraphLayout.Drawing drawing = DependencyGraphLayout.draw(graph);

        StringBuilder html = new StringBuilder(1 << 16);
        html.append("<!DOCTYPE html>\n");
        html.append("<html lang=\"en\">\n<head>\n");
        html.append("<meta charset=\"utf-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        html.append("<title>arch-analyzer Dependency Map · ")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</title>\n");
        html.append("<style>").append(style()).append("</style>\n</head>\n<body>\n");

        header(html, result, graph);
        kpis(html, graph, drawing);
        mapSection(html, graph, drawing);
        hubs(html, graph, drawing);
        cycles(html, graph);
        exportSection(html, graph);
        footer(html);

        html.append("</body>\n</html>\n");
        return html.toString();
    }

    // ---- the sections -------------------------------------------------------

    private void header(StringBuilder html,
                        AnalysisResult result,
                        DependencyGraph graph) {
        html.append("<header class=\"head\">\n<div class=\"head-main\">\n");
        html.append("<h1>Dependency Map</h1>\n");
        html.append("<p class=\"sub\">System <code>")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</code> · ")
                .append(graph.level().label())
                .append(" · ").append(graph.nodes().size()).append(" nodes · ")
                .append(graph.edges().size()).append(" edges · Generated at ")
                .append(LocalDateTime.now().format(STAMP))
                .append("</p>\n</div>\n");
        html.append("<nav class=\"toc\">");
        sectionLink(html, "kpi", "Overview");
        sectionLink(html, "map", "Dependency graph");
        sectionLink(html, "hubs", "Hubs");
        sectionLink(html, "cycles", "Cycles");
        sectionLink(html, "export", "Mermaid export");
        html.append("</nav>\n</header>\n");
    }

    private void sectionLink(StringBuilder html, String id, String label) {
        html.append("<a href=\"#").append(id).append("\">").append(label).append("</a>");
    }

    private void kpis(StringBuilder html,
                      DependencyGraph graph,
                      DependencyGraphLayout.Drawing drawing) {
        Map<RelationKind, Integer> byKind = new LinkedHashMap<>();
        for (RelationKind kind : RelationKind.values()) {
            int count = 0;
            for (DependencyGraph.Edge edge : graph.edges()) {
                if (edge.kinds().containsKey(kind)) {
                    count++;
                }
            }
            if (count > 0) {
                byKind.put(kind, count);
            }
        }
        html.append("<section id=\"kpi\">\n<h2>Overview</h2>\n<div class=\"cards\">\n");
        card(html, "Nodes", String.valueOf(graph.nodes().size()),
                graph.level() == DependencyGraph.Level.PACKAGE
                        ? "Packages of the system" : "Types of the system");
        card(html, "Edges", String.valueOf(graph.edges().size()),
                "Dependencies between the nodes");
        card(html, "Layers", String.valueOf(drawing.layers()),
                "The depth of the dependency order");
        card(html, "Cycles", String.valueOf(graph.cycles().size()),
                "Cyclic components of the graph");
        String hub = "-";
        if (!graph.nodes().isEmpty()) {
            hub = graph.hubs(1).get(0).label();
        }
        card(html, "Most coupled", hub, "The node with the most dependencies");
        html.append("</div>\n");
        if (!byKind.isEmpty()) {
            html.append("<div class=\"chips static-row\">");
            for (Map.Entry<RelationKind, Integer> entry : byKind.entrySet()) {
                html.append("<span class=\"chip static\" style=\"border-color:")
                        .append(COLORS.get(entry.getKey()))
                        .append(";color:").append(COLORS.get(entry.getKey()))
                        .append("\">").append(entry.getKey().name())
                        .append(" · ").append(entry.getValue()).append("</span>");
            }
            html.append("</div>\n");
        }
        html.append("</section>\n");
    }

    private void card(StringBuilder html, String label, String value, String hint) {
        html.append("<div class=\"card\"><div class=\"card-label\">")
                .append(HtmlReportWriter.escape(label))
                .append("</div><div class=\"card-value\">")
                .append(HtmlReportWriter.escape(value))
                .append("</div><div class=\"card-hint\">")
                .append(HtmlReportWriter.escape(hint))
                .append("</div></div>\n");
    }

    /**
     * The map itself: the drawing, the toolbar and the panel that explains
     * the node the reader clicks.
     */
    private void mapSection(StringBuilder html,
                            DependencyGraph graph,
                            DependencyGraphLayout.Drawing drawing) {
        html.append("<section id=\"map\">\n<h2>Dependency graph</h2>\n");
        html.append("<div class=\"toolbar\">");
        html.append("<input id=\"search\" type=\"search\" placeholder=\"Search nodes…\">");
        html.append("<span id=\"search-count\" class=\"note\"></span>");
        html.append("<span id=\"kind-chips\" class=\"chips\">");
        for (RelationKind kind : RelationKind.values()) {
            int count = 0;
            for (DependencyGraph.Edge edge : graph.edges()) {
                if (edge.kinds().containsKey(kind)) {
                    count++;
                }
            }
            if (count == 0) {
                continue;
            }
            html.append("<span class=\"chip active\" data-kind=\"")
                    .append(kind.name())
                    .append("\" style=\"border-color:").append(COLORS.get(kind))
                    .append(";color:").append(COLORS.get(kind))
                    .append("\">").append(kind.name()).append(" · ")
                    .append(count).append("</span>");
        }
        html.append("</span>");
        html.append("<button id=\"fit\" type=\"button\">Fit</button>");
        html.append("<button id=\"zoom-in\" type=\"button\">Zoom in</button>");
        html.append("<button id=\"zoom-out\" type=\"button\">Zoom out</button>");
        html.append("<button id=\"reset\" type=\"button\">Reset</button>");
        html.append("<button id=\"cycles-only\" type=\"button\">Cycles only</button>");
        html.append("<label class=\"note\"><input type=\"checkbox\" id=\"labels\" checked> Labels</label>");
        html.append("</div>\n");
        html.append("<p id=\"focus\" class=\"note\"></p>\n");
        if (graph.nodes().isEmpty()) {
            html.append("<p class=\"empty\">There is nothing to draw at "
                    + "this level: the project declared no service.</p>\n");
        }

        html.append("<div class=\"graph-wrap\">\n");
        html.append(svg(graph, drawing));
        html.append("<aside id=\"panel\"><p class=\"empty\">")
                .append("Click a node to see what it depends on and what depends on it.")
                .append("</p></aside>\n");
        html.append("</div>\n</section>\n");
    }

    /** The drawing of the graph, as an SVG that the browser can work with. */
    private String svg(DependencyGraph graph, DependencyGraphLayout.Drawing drawing) {
        StringBuilder out = new StringBuilder(1 << 15);
        double width = Math.max(drawing.width(), 240);
        double height = Math.max(drawing.height(), 140);
        out.append("<svg id=\"graph\" xmlns=\"http://www.w3.org/2000/svg\" ")
                .append("viewBox=\"0 0 ").append(round(width)).append(" ")
                .append(round(height)).append("\" data-width=\"")
                .append(round(width)).append("\" data-height=\"")
                .append(round(height)).append("\" data-node-height=\"")
                .append(DependencyGraphLayout.NODE_HEIGHT)
                .append("\" preserveAspectRatio=\"xMidYMin meet\">\n");
        out.append("<defs>\n");
        for (RelationKind kind : RelationKind.values()) {
            out.append("<marker id=\"arrow-").append(kind.name())
                    .append("\" markerWidth=\"9\" markerHeight=\"9\" refX=\"8\" refY=\"3\" ")
                    .append("orient=\"auto\" markerUnits=\"strokeWidth\">")
                    .append("<path d=\"M0,0 L0,6 L8,3 z\" fill=\"")
                    .append(COLORS.get(kind)).append("\"/></marker>\n");
        }
        out.append("</defs>\n");
        out.append("<g id=\"viewport\">\n");

        // the bands of the layers
        out.append("<g class=\"layer-bands\">\n");
        for (int layer = 0; layer < drawing.layers(); layer++) {
            double y = DependencyGraphLayout.TOP + layer
                    * (DependencyGraphLayout.NODE_HEIGHT + DependencyGraphLayout.LAYER_GAP)
                    - DependencyGraphLayout.NODE_HEIGHT / 2 - 16;
            double bandHeight = DependencyGraphLayout.NODE_HEIGHT + 32;
            out.append("<rect class=\"layer-band\" x=\"0\" y=\"")
                    .append(round(y)).append("\" width=\"")
                    .append(round(width)).append("\" height=\"")
                    .append(round(bandHeight)).append("\"></rect>\n");
            out.append("<text class=\"layer-label\" x=\"10\" y=\"")
                    .append(round(y + 16)).append("\">layer ").append(layer)
                    .append("</text>\n");
        }
        out.append("</g>\n");

        // the edges
        out.append("<g class=\"edges\">\n");
        for (DependencyGraph.Edge edge : graph.edges()) {
            DependencyGraphLayout.Placement from = drawing.of(edge.from());
            DependencyGraphLayout.Placement to = drawing.of(edge.to());
            if (from == null || to == null) {
                continue;
            }
            RelationKind primary = edge.primaryKind();
            out.append("<path class=\"edge\" data-from=\"")
                    .append(HtmlReportWriter.escape(edge.from()))
                    .append("\" data-to=\"")
                    .append(HtmlReportWriter.escape(edge.to()))
                    .append("\" data-kinds=\"")
                    .append(String.join(",", edge.kindNames()))
                    .append("\" data-weight=\"").append(edge.weight())
                    .append("\" marker-end=\"url(#arrow-")
                    .append(primary == null ? "CALL" : primary.name())
                    .append(")\" style=\"stroke:")
                    .append(COLORS.get(primary == null ? RelationKind.CALL : primary))
                    .append("\" d=\"").append(path(from, to)).append("\">")
                    .append("<title>").append(HtmlReportWriter.escape(edge.kindSummary()))
                    .append("</title></path>\n");
        }
        out.append("</g>\n");

        // the nodes
        out.append("<g class=\"nodes\">\n");
        for (DependencyGraph.Node node : graph.nodes()) {
            DependencyGraphLayout.Placement place = drawing.of(node.id());
            if (place == null) {
                continue;
            }
            out.append("<g class=\"node")
                    .append(node.inCycle() ? " node-cycle" : "")
                    .append("\" data-id=\"")
                    .append(HtmlReportWriter.escape(node.id()))
                    .append("\" data-kind=\"")
                    .append(HtmlReportWriter.escape(node.kind()))
                    .append("\" data-layer=\"").append(place.layer())
                    .append("\" data-cycle=\"").append(node.inCycle())
                    .append("\" data-label=\"")
                    .append(HtmlReportWriter.escape(node.label()))
                    .append("\">");
            out.append("<rect x=\"").append(round(place.x()))
                    .append("\" y=\"").append(round(place.y()))
                    .append("\" width=\"").append(round(place.width()))
                    .append("\" height=\"").append(round(place.height()))
                    .append("\" rx=\"7\"></rect>");
            out.append("<text class=\"node-label\" x=\"")
                    .append(round(place.centerX())).append("\" y=\"")
                    .append(round(place.centerY() + 4)).append("\">")
                    .append(HtmlReportWriter.escape(label(node, place.width())))
                    .append("</text>");
            out.append("<title>").append(HtmlReportWriter.escape(node.id()))
                    .append("</title>");
            out.append("</g>\n");
        }
        out.append("</g>\n</svg>\n");
        return out.toString();
    }

    /** The name on a node, shortened to the width of the node. */
    private String label(DependencyGraph.Node node, double width) {
        int room = (int) ((width - 18) / 7.2);
        String label = node.label();
        if (label.length() <= room) {
            return label;
        }
        if (room <= 1) {
            return label.substring(0, Math.max(1, room));
        }
        return label.substring(0, room - 1) + "…";
    }

    /**
     * The line of an edge.
     *
     * <p>Three cases, and each of them has its own shape:
     *
     * <ul>
     *   <li>The dependency goes down: a curve from the bottom of the node
     *       that depends to the top of the node that is depended upon.</li>
     *   <li>The dependency stays in the layer: a straight line between the
     *       two sides that face each other, a little above or below the
     *       middle of the nodes, so that the two directions of a cycle do
     *       not lie on each other.</li>
     *   <li>The dependency goes back up: a curve that bulges out to the
     *       side, so that it does not run through the nodes.</li>
     * </ul>
     */
    private String path(DependencyGraphLayout.Placement from,
                        DependencyGraphLayout.Placement to) {
        double x1 = from.centerX();
        double y1 = from.y() + from.height();
        double x2 = to.centerX();
        double y2 = to.y();
        if (to.layer() > from.layer()) {
            double middle = (y1 + y2) / 2;
            return "M " + round(x1) + " " + round(y1)
                    + " C " + round(x1) + " " + round(middle)
                    + " " + round(x2) + " " + round(middle)
                    + " " + round(x2) + " " + round(y2);
        }
        if (to.layer() == from.layer()) {
            boolean toTheRight = x2 >= x1;
            double y = from.centerY() + (toTheRight ? 7 : -7);
            double start = toTheRight
                    ? from.x() + from.width()
                    : from.x();
            double end = toTheRight
                    ? to.x() - 4
                    : to.x() + to.width() + 4;
            return "M " + round(start) + " " + round(y)
                    + " L " + round(end) + " " + round(y);
        }
        double bulge = 92 + 16 * Math.abs(to.layer() - from.layer());
        return "M " + round(x1) + " " + round(y1)
                + " C " + round(x1 + bulge) + " " + round(y1)
                + " " + round(x2 + bulge) + " " + round(y2)
                + " " + round(x2) + " " + round(y2);
    }

    /** The nodes that are coupled the most. */
    private void hubs(StringBuilder html,
                      DependencyGraph graph,
                      DependencyGraphLayout.Drawing drawing) {
        html.append("<section id=\"hubs\">\n<h2>Hubs</h2>\n");
        html.append("<p class=\"note\">The nodes with the most dependencies. "
                + "A node with many dependencies in and many out is a place "
                + "where a change travels far.</p>\n");
        List<DependencyGraph.Node> hubs = graph.hubs(15);
        if (hubs.isEmpty()) {
            html.append("<p class=\"empty\">The graph has no nodes.</p>\n</section>\n");
            return;
        }
        html.append("<table class=\"grid\"><thead><tr><th>Node</th><th>Kind</th>")
                .append("<th>Layer</th><th class=\"num\">Depends on</th>")
                .append("<th class=\"num\">Depended on by</th>")
                .append("<th>Cycle</th></tr></thead><tbody>\n");
        for (DependencyGraph.Node node : hubs) {
            DependencyGraphLayout.Placement place = drawing.of(node.id());
            html.append("<tr><td><code>").append(HtmlReportWriter.escape(node.id()))
                    .append("</code></td><td>").append(HtmlReportWriter.escape(node.kind()))
                    .append("</td><td class=\"num\">")
                    .append(place == null ? "-" : String.valueOf(place.layer()))
                    .append("</td><td class=\"num\">")
                    .append(node.fanOut()).append("</td><td class=\"num\">")
                    .append(node.fanIn()).append("</td><td>")
                    .append(node.inCycle() ? "yes" : "-").append("</td></tr>\n");
        }
        html.append("</tbody></table>\n</section>\n");
    }

    /** The cycles of the graph. */
    private void cycles(StringBuilder html, DependencyGraph graph) {
        html.append("<section id=\"cycles\">\n<h2>Cycles</h2>\n");
        if (graph.cycles().isEmpty()) {
            html.append("<p class=\"empty\">The dependency graph has no cycle. "
                    + "The dependency order is acyclic.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">A cyclic component is a set of nodes that "
                + "depend on each other. Every one of them has to change "
                + "together, or the dependency has to be turned around.</p>\n");
        html.append("<table class=\"grid\"><thead><tr><th class=\"num\">Size</th>")
                .append("<th>The cycle</th></tr></thead><tbody>\n");
        for (List<String> cycle : graph.cycles()) {
            html.append("<tr><td class=\"num\">").append(cycle.size())
                    .append("</td><td><code>")
                    .append(HtmlReportWriter.escape(String.join(" → ", cycle)))
                    .append("</code></td></tr>\n");
        }
        html.append("</tbody></table>\n</section>\n");
    }

    /** The picture as a Mermaid diagram, for the tools that draw those. */
    private void exportSection(StringBuilder html, DependencyGraph graph) {
        html.append("<section id=\"export\">\n<h2>Mermaid export</h2>\n");
        html.append("<p class=\"note\">The same graph as a Mermaid diagram, for a "
                + "wiki page or for another tool that draws such diagrams.</p>\n");
        html.append("<textarea id=\"mermaid\" rows=\"14\" readonly>")
                .append(HtmlReportWriter.escape(mermaid(graph)))
                .append("</textarea>\n");
        html.append("<div class=\"toolbar\"><button id=\"copy\" type=\"button\">")
                .append("Copy to the clipboard</button>")
                .append("<span id=\"copy-state\" class=\"note\"></span></div>\n");
        html.append("</section>\n");
    }

    /** The graph as a Mermaid diagram. */
    private String mermaid(DependencyGraph graph) {
        StringBuilder out = new StringBuilder("graph LR\n");
        Map<String, String> ids = new LinkedHashMap<>();
        int index = 0;
        for (DependencyGraph.Node node : graph.nodes()) {
            ids.put(node.id(), "n" + index++);
        }
        for (DependencyGraph.Edge edge : graph.edges()) {
            String from = ids.get(edge.from());
            String to = ids.get(edge.to());
            if (from == null || to == null) {
                continue;
            }
            out.append("  ").append(from).append("[\"")
                    .append(mermaidLabel(graph, edge.from()))
                    .append("\"] --> ").append(to).append("[\"")
                    .append(mermaidLabel(graph, edge.to()))
                    .append("\"]\n");
        }
        return out.toString();
    }

    private String mermaidLabel(DependencyGraph graph, String id) {
        for (DependencyGraph.Node node : graph.nodes()) {
            if (node.id().equals(id)) {
                return node.label().replace("\"", "'");
            }
        }
        return id.replace("\"", "'");
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** The foot of the page and the script that makes the picture work. */
    private void footer(StringBuilder html) {
        html.append("<footer><p>Generated by arch-analyzer. The drawing is computed "
                + "on the server, so the page is the same in every browser and can be "
                + "archived as it is; the script only moves the picture, filters it and "
                + "writes it out as a Mermaid diagram.</p></footer>\n");
        html.append("<script>").append(script()).append("</script>\n");
    }

    // ---- the style and the script ------------------------------------------

    private String style() {
        return """
                :root {
                  --bg: #0f1117; --panel: #161a23; --panel-2: #1c212c; --line: #2a3040;
                  --fg: #e6e9ef; --muted: #9aa4b8; --accent: #4f8cff; --ok: #3fb950;
                  --warn: #d29922; --high: #f85149; --crit: #ff7b72;
                }
                * { box-sizing: border-box; }
                body {
                  margin: 0; background: var(--bg); color: var(--fg);
                  font: 14px/1.6 -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                }
                .head { padding: 28px 32px 16px; border-bottom: 1px solid var(--line);
                        background: linear-gradient(180deg, #151a26, #0f1117); }
                .head h1 { margin: 0 0 6px; font-size: 22px; letter-spacing: .3px; }
                .sub { margin: 0; color: var(--muted); font-size: 13px; }
                .toc { margin-top: 14px; display: flex; flex-wrap: wrap; gap: 8px; }
                .toc a { color: var(--muted); text-decoration: none; border: 1px solid var(--line);
                         padding: 3px 10px; border-radius: 999px; font-size: 12px; }
                .toc a:hover { color: var(--fg); border-color: var(--accent); }
                section { padding: 26px 32px; border-bottom: 1px solid var(--line); }
                h2 { margin: 0 0 16px; font-size: 17px; }
                h3 { margin: 0 0 8px; font-size: 13px; color: var(--muted);
                     text-transform: uppercase; letter-spacing: .6px; }
                .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; }
                .card { background: var(--panel); border: 1px solid var(--line); border-radius: 10px; padding: 14px 16px; }
                .card-label { color: var(--muted); font-size: 12px; }
                .card-value { font-size: 24px; font-weight: 600; margin: 4px 0 2px; }
                .card-hint { color: var(--muted); font-size: 11px; }
                .toolbar { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-bottom: 12px; }
                input[type=search] { background: var(--panel); border: 1px solid var(--line); color: var(--fg);
                                     padding: 7px 11px; border-radius: 8px; min-width: 240px; }
                button { background: var(--panel); border: 1px solid var(--line); color: var(--fg);
                         padding: 6px 12px; border-radius: 8px; cursor: pointer; font-size: 12.5px; }
                button:hover { border-color: var(--accent); }
                button.active { background: var(--accent); border-color: var(--accent); color: #fff; }
                .chips { display: inline-flex; gap: 6px; flex-wrap: wrap; }
                .static-row { margin-top: 12px; }
                .chip { display: inline-block; border-radius: 999px; padding: 1px 9px; font-size: 11.5px;
                        border: 1px solid var(--line); cursor: pointer; background: var(--panel);
                        color: var(--muted); }
                .chip.active { color: #fff; }
                .chip.static { cursor: default; }
                .graph-wrap { display: grid; grid-template-columns: 1fr 320px; gap: 16px; align-items: start; }
                @media (max-width: 900px) { .graph-wrap { grid-template-columns: 1fr; } }
                svg#graph { width: 100%; height: 640px; min-height: 320px; background: var(--panel);
                            border: 1px solid var(--line); border-radius: 12px; cursor: grab; touch-action: none; }
                svg#graph.dragging { cursor: grabbing; }
                .layer-band { fill: #12161f; }
                .layer-band:nth-child(even) { fill: #151a24; }
                .layer-label { fill: var(--muted); font-size: 10px; }
                .edge { fill: none; stroke-width: 1.2; opacity: .62; }
                .edge.active { stroke-width: 2.4; opacity: 1; }
                .edge.off { display: none; }
                .node rect { fill: var(--panel-2); stroke: var(--line); stroke-width: 1.2; }
                .node text { fill: var(--fg); font-size: 12px; text-anchor: middle; pointer-events: none; }
                .node-cycle rect { stroke: var(--crit); stroke-width: 1.8; fill: #251a1e; }
                .node.selected rect { stroke: var(--accent); stroke-width: 2.2; }
                .node.match rect { stroke: var(--ok); stroke-width: 2.2; }
                .node.faded { opacity: .18; }
                .node.off { display: none; }
                .labels-off .node text { display: none; }
                #panel { background: var(--panel); border: 1px solid var(--line); border-radius: 12px;
                         padding: 14px 16px; max-height: 640px; overflow: auto; }
                #panel ul { list-style: none; margin: 6px 0 0; padding: 0; }
                #panel li { padding: 2px 0; font-size: 12.5px; border-bottom: 1px solid var(--line); }
                #panel a { color: var(--accent); text-decoration: none; }
                #panel a:hover { text-decoration: underline; }
                .muted { color: var(--muted); font-size: 11.5px; }
                table { border-collapse: collapse; width: 100%; }
                .grid { font-size: 13px; margin-top: 12px; }
                .grid th { text-align: left; color: var(--muted); font-weight: 500; padding: 8px 10px;
                           border-bottom: 1px solid var(--line); }
                .grid td { padding: 7px 10px; border-bottom: 1px solid var(--line); vertical-align: top; }
                .grid tr:hover td { background: var(--panel); }
                .num { text-align: right; font-variant-numeric: tabular-nums; }
                .mini { font-size: 12.5px; }
                .mini th, .mini td { text-align: left; padding: 4px 6px; border-bottom: 1px solid var(--line); }
                .mini th { color: var(--muted); font-weight: 500; }
                code { background: var(--panel-2); padding: 1px 5px; border-radius: 4px; font-size: 12px; }
                .note { color: var(--muted); font-size: 12.5px; }
                .empty { color: var(--muted); font-style: italic; }
                textarea { width: 100%; background: var(--panel); color: var(--fg); border: 1px solid var(--line);
                           border-radius: 8px; padding: 10px; font-family: ui-monospace, Consolas, monospace;
                           font-size: 12px; }
                footer { padding: 20px 32px; color: var(--muted); font-size: 12px; }
                """;
    }

    private String script() {
        return """
                (function () {
                  var svg = document.getElementById('graph');
                  var viewport = document.getElementById('viewport');
                  if (!svg || !viewport) { return; }

                  var nodes = [];
                  var edges = [];
                  var byId = {};
                  var hidden = {};
                  var cyclesOnly = false;
                  var selected = null;

                  Array.prototype.forEach.call(document.querySelectorAll('.node'), function (g) {
                    var label = g.querySelector('.node-label');
                    nodes.push({
                      id: g.getAttribute('data-id'),
                      label: g.getAttribute('data-label')
                        || (label ? label.textContent : g.getAttribute('data-id')),
                      kind: g.getAttribute('data-kind'),
                      layer: parseInt(g.getAttribute('data-layer'), 10) || 0,
                      cycle: g.getAttribute('data-cycle') === 'true',
                      element: g
                    });
                    byId[nodes[nodes.length - 1].id] = nodes[nodes.length - 1];
                  });
                  Array.prototype.forEach.call(document.querySelectorAll('.edge'), function (p) {
                    edges.push({
                      from: p.getAttribute('data-from'),
                      to: p.getAttribute('data-to'),
                      kinds: (p.getAttribute('data-kinds') || '').split(',').filter(Boolean),
                      element: p
                    });
                  });

                  function esc(value) {
                    return String(value)
                      .replace(/&/g, '&amp;').replace(/</g, '&lt;')
                      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
                  }

                  // ---- the view --------------------------------------------------------
                  // The page is drawn in the coordinates of the drawing, and the drawing is
                  // scaled into the box of the page. Every point of the screen is turned
                  // into a point of the drawing before it is used, so that the zoom and
                  // the move work the same way on every screen.
                  var view = { x: 0, y: 0, k: 1 };

                  function applyView() {
                    viewport.setAttribute('transform',
                      'translate(' + view.x + ',' + view.y + ') scale(' + view.k + ')');
                  }

                  function toUser(clientX, clientY) {
                    var ctm = svg.getScreenCTM();
                    if (!ctm) { return { x: 0, y: 0 }; }
                    var inverse = ctm.inverse();
                    if (window.DOMPoint) {
                      var mapped = new DOMPoint(clientX, clientY).matrixTransform(inverse);
                      return { x: mapped.x, y: mapped.y };
                    }
                    var legacy = svg.createSVGPoint();
                    legacy.x = clientX;
                    legacy.y = clientY;
                    var old = legacy.matrixTransform(inverse);
                    return { x: old.x, y: old.y };
                  }

                  function boxOfSvg() {
                    var rect = svg.getBoundingClientRect();
                    return { rect: rect, width: rect.width, height: rect.height };
                  }

                  function contentSize() {
                    return {
                      w: parseFloat(svg.getAttribute('data-width')) || 800,
                      h: parseFloat(svg.getAttribute('data-height')) || 600
                    };
                  }

                  var fitting = false;
                  var labelsTouched = false;
                  function fit() {
                    var box = boxOfSvg();
                    if (!box.width || !box.height) { return; }
                    var size = contentSize();
                    var topLeft = toUser(box.rect.left, box.rect.top);
                    var bottomRight = toUser(box.rect.left + box.width, box.rect.top + box.height);
                    var spanX = bottomRight.x - topLeft.x;
                    var spanY = bottomRight.y - topLeft.y;
                    if (!spanX || !spanY) { return; }
                    var k = Math.min(spanX / size.w, spanY / size.h) * 0.94;
                    if (!isFinite(k) || k <= 0) { k = 1; }
                    view.k = Math.max(0.02, Math.min(4, k));
                    view.x = (topLeft.x + bottomRight.x) / 2 - size.w * view.k / 2;
                    view.y = (topLeft.y + bottomRight.y) / 2 - size.h * view.k / 2;
                    applyView();

                    // A label that is too small to be read is left out of the
                    // picture; the reader zooms in and the labels are there
                    // again. The name of a node is always in its tooltip.
                    if (!labelsTouched) {
                      var unit = box.width / spanX;
                      var textSize = 12 * unit * view.k;
                      svg.classList.toggle('labels-off', textSize < 8);
                      var box2 = document.getElementById('labels');
                      if (box2) {
                        box2.checked = !svg.classList.contains('labels-off');
                      }
                    }

                    // The box takes the height the drawing needs, so that a small
                    // drawing does not leave a large empty page under it.
                    if (!fitting) {
                      var scale = box.width / spanX;
                      var wanted = Math.round(
                        Math.max(320, Math.min(900, size.h * view.k * scale + 70)));
                      if (Math.abs(wanted - box.height) > 40) {
                        fitting = true;
                        svg.style.height = wanted + 'px';
                        fit();
                        fitting = false;
                      }
                    }
                  }

                  function zoomAt(clientX, clientY, factor) {
                    var point = toUser(clientX, clientY);
                    var k = Math.max(0.02, Math.min(12, view.k * factor));
                    view.x = point.x - (point.x - view.x) * (k / view.k);
                    view.y = point.y - (point.y - view.y) * (k / view.k);
                    view.k = k;
                    applyView();
                  }

                  function centerOn(node) {
                    var box = boxOfSvg();
                    var rect = node.element.getBoundingClientRect();
                    var nodeUser = toUser(rect.left + rect.width / 2, rect.top + rect.height / 2);
                    var boxUser = toUser(box.rect.left + box.width / 2, box.rect.top + box.height / 2);
                    view.x += boxUser.x - nodeUser.x;
                    view.y += boxUser.y - nodeUser.y;
                    applyView();
                  }

                  svg.addEventListener('wheel', function (event) {
                    event.preventDefault();
                    zoomAt(event.clientX, event.clientY, event.deltaY < 0 ? 1.12 : 1 / 1.12);
                  }, { passive: false });

                  var drag = null;
                  svg.addEventListener('pointerdown', function (event) {
                    if (event.target && event.target.closest && event.target.closest('.node')) {
                      return;
                    }
                    drag = { start: toUser(event.clientX, event.clientY), x: view.x, y: view.y };
                    svg.classList.add('dragging');
                    if (svg.setPointerCapture) { svg.setPointerCapture(event.pointerId); }
                  });
                  svg.addEventListener('pointermove', function (event) {
                    if (!drag) { return; }
                    var now = toUser(event.clientX, event.clientY);
                    view.x = drag.x + (now.x - drag.start.x);
                    view.y = drag.y + (now.y - drag.start.y);
                    applyView();
                  });
                  function endDrag() {
                    drag = null;
                    svg.classList.remove('dragging');
                  }
                  svg.addEventListener('pointerup', endDrag);
                  svg.addEventListener('pointercancel', endDrag);

                  // ---- the selection ----------------------------------------------------
                  function select(node) {
                    selected = node;
                    var related = {};
                    if (node) { related[node.id] = true; }
                    edges.forEach(function (edge) {
                      var touches = node && (edge.from === node.id || edge.to === node.id);
                      edge.element.classList.toggle('active', !!touches);
                      if (touches) {
                        related[edge.from] = true;
                        related[edge.to] = true;
                      }
                    });
                    nodes.forEach(function (other) {
                      other.element.classList.toggle('selected', other === node);
                      other.element.classList.toggle('faded', !!node && !related[other.id]);
                    });
                    renderPanel(node);
                  }
                  nodes.forEach(function (node) {
                    node.element.addEventListener('click', function (event) {
                      event.stopPropagation();
                      select(node);
                    });
                  });
                  svg.addEventListener('click', function (event) {
                    if (!event.target || !event.target.closest || !event.target.closest('.node')) {
                      select(null);
                    }
                  });

                  function renderPanel(node) {
                    var panel = document.getElementById('panel');
                    if (!panel) { return; }
                    if (!node) {
                      panel.innerHTML = '<p class="empty">Click a node to see what it depends on '
                        + 'and what depends on it.</p>';
                      return;
                    }
                    var outs = edges.filter(function (e) { return e.from === node.id; });
                    var ins = edges.filter(function (e) { return e.to === node.id; });
                    var out = ['<h3>' + esc(node.label) + '</h3>'];
                    out.push('<p class="note"><code>' + esc(node.id) + '</code></p>');
                    out.push('<table class="mini"><tbody>');
                    out.push('<tr><th>Kind</th><td>' + esc(node.kind) + '</td></tr>');
                    out.push('<tr><th>Layer</th><td>' + node.layer + '</td></tr>');
                    out.push('<tr><th>Depends on</th><td>' + outs.length + '</td></tr>');
                    out.push('<tr><th>Depended on by</th><td>' + ins.length + '</td></tr>');
                    out.push('<tr><th>In a cycle</th><td>' + (node.cycle ? 'yes' : 'no') + '</td></tr>');
                    out.push('</tbody></table>');
                    out.push(list('Depends on', outs.map(function (e) { return e.to; }),
                                  outs.map(function (e) { return e.kinds.join('/'); })));
                    out.push(list('Depended on by', ins.map(function (e) { return e.from; }),
                                  ins.map(function (e) { return e.kinds.join('/'); })));
                    panel.innerHTML = out.join('');
                  }
                  function list(title, ids, kinds) {
                    var out = ['<h3>' + title + ' (' + ids.length + ')</h3>'];
                    if (!ids.length) {
                      out.push('<p class="empty">None.</p>');
                      return out.join('');
                    }
                    out.push('<ul>');
                    ids.forEach(function (id, index) {
                      var other = byId[id];
                      out.push('<li><a href="#" data-goto="' + esc(id) + '">'
                        + esc(other ? other.label : id) + '</a> '
                        + '<span class="muted">' + esc(kinds[index] || '') + '</span></li>');
                    });
                    out.push('</ul>');
                    return out.join('');
                  }
                  var panel = document.getElementById('panel');
                  if (panel) {
                    panel.addEventListener('click', function (event) {
                      var link = event.target.closest('[data-goto]');
                      if (!link) { return; }
                      event.preventDefault();
                      var target = byId[link.getAttribute('data-goto')];
                      if (target) {
                        select(target);
                        centerOn(target);
                      }
                    });
                  }

                  // ---- the filters --------------------------------------------------------
                  function edgeVisible(edge) {
                    var byKind = edge.kinds.some(function (kind) { return !hidden[kind]; });
                    if (!byKind) { return false; }
                    if (cyclesOnly) {
                      var from = byId[edge.from];
                      var to = byId[edge.to];
                      return from && to && from.cycle && to.cycle;
                    }
                    return true;
                  }
                  function applyFilters() {
                    edges.forEach(function (edge) {
                      edge.element.classList.toggle('off', !edgeVisible(edge));
                    });
                    nodes.forEach(function (node) {
                      node.element.classList.toggle('off', cyclesOnly && !node.cycle);
                    });
                    refreshMermaid();
                  }
                  var chips = document.querySelectorAll('#kind-chips .chip');
                  Array.prototype.forEach.call(chips, function (chip) {
                    chip.addEventListener('click', function () {
                      var kind = chip.getAttribute('data-kind');
                      hidden[kind] = !hidden[kind];
                      chip.classList.toggle('active', !hidden[kind]);
                      applyFilters();
                    });
                  });
                  var cyclesButton = document.getElementById('cycles-only');
                  if (cyclesButton) {
                    cyclesButton.addEventListener('click', function () {
                      cyclesOnly = !cyclesOnly;
                      cyclesButton.classList.toggle('active', cyclesOnly);
                      applyFilters();
                    });
                  }
                  var labels = document.getElementById('labels');
                  if (labels) {
                    labels.addEventListener('change', function () {
                      labelsTouched = true;
                      svg.classList.toggle('labels-off', !labels.checked);
                    });
                  }

                  // ---- the search ---------------------------------------------------------
                  var search = document.getElementById('search');
                  var counter = document.getElementById('search-count');
                  if (search) {
                    search.addEventListener('input', function () {
                      var text = search.value.trim().toLowerCase();
                      var hits = 0;
                      nodes.forEach(function (node) {
                        var match = !text
                          || node.label.toLowerCase().indexOf(text) >= 0
                          || node.id.toLowerCase().indexOf(text) >= 0;
                        node.element.classList.toggle('match', !!text && match);
                        node.element.classList.toggle('faded',
                          !!text && !match && (!selected || selected.id !== node.id));
                        if (text && match) { hits++; }
                      });
                      if (counter) {
                        counter.textContent = text ? (hits + ' of ' + nodes.length + ' nodes') : '';
                      }
                    });
                    search.addEventListener('keydown', function (event) {
                      if (event.key !== 'Enter') { return; }
                      var text = search.value.trim().toLowerCase();
                      if (!text) { return; }
                      for (var i = 0; i < nodes.length; i++) {
                        if (nodes[i].label.toLowerCase().indexOf(text) >= 0
                            || nodes[i].id.toLowerCase().indexOf(text) >= 0) {
                          select(nodes[i]);
                          centerOn(nodes[i]);
                          return;
                        }
                      }
                    });
                  }

                  // ---- the buttons --------------------------------------------------------
                  var fitButton = document.getElementById('fit');
                  if (fitButton) { fitButton.addEventListener('click', fit); }
                  var zoomIn = document.getElementById('zoom-in');
                  if (zoomIn) {
                    zoomIn.addEventListener('click', function () {
                      var box = boxOfSvg();
                      zoomAt(box.rect.left + box.width / 2, box.rect.top + box.height / 2, 1.2);
                    });
                  }
                  var zoomOut = document.getElementById('zoom-out');
                  if (zoomOut) {
                    zoomOut.addEventListener('click', function () {
                      var box = boxOfSvg();
                      zoomAt(box.rect.left + box.width / 2, box.rect.top + box.height / 2, 1 / 1.2);
                    });
                  }
                  var reset = document.getElementById('reset');
                  if (reset) {
                    reset.addEventListener('click', function () {
                      select(null);
                      cyclesOnly = false;
                      if (cyclesButton) { cyclesButton.classList.remove('active'); }
                      hidden = {};
                      Array.prototype.forEach.call(chips, function (chip) {
                        chip.classList.add('active');
                      });
                      if (search) { search.value = ''; }
                      if (counter) { counter.textContent = ''; }
                      nodes.forEach(function (node) {
                        node.element.classList.remove('match');
                        node.element.classList.remove('faded');
                        node.element.classList.remove('off');
                      });
                      applyFilters();
                      fit();
                    });
                  }

                  // ---- the mermaid export --------------------------------------------------
                  function mermaidText() {
                    var ids = {};
                    nodes.forEach(function (node, index) { ids[node.id] = 'n' + index; });
                    var lines = ['graph LR'];
                    edges.forEach(function (edge) {
                      if (!edgeVisible(edge)) { return; }
                      var from = byId[edge.from];
                      var to = byId[edge.to];
                      if (!from || !to) { return; }
                      lines.push('  ' + ids[edge.from] + '["' + mermaidLabel(from.label)
                        + '"] --> ' + ids[edge.to] + '["' + mermaidLabel(to.label) + '"]');
                    });
                    return lines.join('\\n');
                  }
                  function mermaidLabel(value) {
                    return String(value).replace(/"/g, "'");
                  }
                  function refreshMermaid() {
                    var area = document.getElementById('mermaid');
                    if (area) { area.value = mermaidText(); }
                  }
                  var copy = document.getElementById('copy');
                  if (copy) {
                    copy.addEventListener('click', function () {
                      var area = document.getElementById('mermaid');
                      var state = document.getElementById('copy-state');
                      if (!area) { return; }
                      area.select();
                      var done = false;
                      try { done = document.execCommand('copy'); } catch (error) { done = false; }
                      if (state) {
                        state.textContent = done ? 'Copied.' : 'Select the text and copy it.';
                      }
                    });
                  }

                  // ---- the focus from the report ---------------------------------------
                  // The report links every pair of packages to this page, so that the
                  // reader can go from the table to the picture without looking for the
                  // two packages in the drawing.
                  function readFocus() {
                    var hash = (window.location.hash || '').replace(/^#/, '');
                    if (hash.indexOf('focus=') !== 0) { return null; }
                    var parts = hash.slice('focus='.length).split('~');
                    for (var i = 0; i < parts.length - 1; i++) {
                      var from = decodeURIComponent(parts[i]);
                      var to = decodeURIComponent(parts.slice(i + 1).join('~'));
                      if (byId[from] && byId[to]) {
                        return { from: from, to: to };
                      }
                    }
                    return null;
                  }
                  function centreBetween(a, b) {
                    var box = boxOfSvg();
                    var ra = a.element.getBoundingClientRect();
                    var rb = b.element.getBoundingClientRect();
                    var ua = toUser(ra.left + ra.width / 2, ra.top + ra.height / 2);
                    var ub = toUser(rb.left + rb.width / 2, rb.top + rb.height / 2);
                    var centre = toUser(box.rect.left + box.width / 2,
                                        box.rect.top + box.height / 2);
                    view.x += centre.x - (ua.x + ub.x) / 2;
                    view.y += centre.y - (ua.y + ub.y) / 2;
                    applyView();
                  }
                  function focusPair(pair) {
                    var a = byId[pair.from];
                    var b = byId[pair.to];
                    if (!a || !b) { return false; }
                    selected = a;
                    var related = {};
                    related[a.id] = true;
                    related[b.id] = true;
                    edges.forEach(function (edge) {
                      var touches = edge.from === a.id || edge.to === a.id
                        || edge.from === b.id || edge.to === b.id;
                      edge.element.classList.toggle('active', touches);
                      if (touches) {
                        related[edge.from] = true;
                        related[edge.to] = true;
                      }
                    });
                    nodes.forEach(function (other) {
                      other.element.classList.toggle('selected', other === a || other === b);
                      other.element.classList.toggle('faded', !related[other.id]);
                    });
                    var banner = document.getElementById('focus');
                    if (banner) {
                      banner.innerHTML = 'Focused on <code>' + esc(a.id) + '</code> → <code>'
                        + esc(b.id) + '</code> · <a href="#" id="focus-clear">show all</a>';
                    }
                    var clear = document.getElementById('focus-clear');
                    if (clear) {
                      clear.addEventListener('click', function (event) {
                        event.preventDefault();
                        window.location.hash = '';
                        select(null);
                        fit();
                      });
                    }
                    centreBetween(a, b);
                    renderPanel(a);
                    return true;
                  }

                  refreshMermaid();
                  fit();
                  var focus = readFocus();
                  if (focus) { focusPair(focus); }
                  window.addEventListener('resize', fit);
                })();

                """;
    }
}
