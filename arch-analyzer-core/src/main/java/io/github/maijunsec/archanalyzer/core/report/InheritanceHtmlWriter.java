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
import io.github.maijunsec.archanalyzer.core.inheritance.InheritanceLayout;
import io.github.maijunsec.archanalyzer.core.inheritance.InheritanceMap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Writes the inheritance of a system as a self-contained HTML page.
 *
 * <p>The report of a run says what the code does and the dependency map
 * says how the parts of it lean on each other. Neither of them shows how
 * the types of the system stand to each other: which type extends which,
 * which class keeps the promise of which contract, how deep the hierarchy
 * runs and where it turns into a fan.
 *
 * <p>This page is that picture. The types are the boxes of the drawing,
 * the rows of the drawing are the depths of the inheritance tree, a solid
 * line is an inheritance and a dashed line is a promise. The colour of a box
 * is the number of the defects that were found in it.
 *
 * <p>Nothing is loaded from the network: the page has no script and no style
 * of its own beyond what it carries, so it works from a file, from a build
 * artifact or from an archive.
 */
public final class InheritanceHtmlWriter {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** How many rows of the table of the page lists. */
    private static final int TABLE_ROWS = 300;

    /**
     * Writes the page to a file.
     *
     * @param result the analysis whose model holds the system
     * @param target the file the page is written to
     * @throws IOException when the page cannot be written
     */
    public void write(AnalysisResult result, Path target) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toHtml(result), StandardCharsets.UTF_8);
    }

    /**
     * Renders the page.
     *
     * @param result the analysis whose model holds the system
     * @return the page
     */
    public String toHtml(AnalysisResult result) {
        InheritanceMap map = InheritanceMap.of(result);
        InheritanceLayout.Drawing drawing = InheritanceLayout.draw(map);

        StringBuilder html = new StringBuilder(1 << 16);
        html.append("<!DOCTYPE html>\n");
        html.append("<html lang=\"en\">\n<head>\n");
        html.append("<meta charset=\"utf-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        html.append("<title>arch-analyzer Inheritance · ")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</title>\n");
        html.append("<style>").append(style()).append("</style>\n</head>\n<body>\n");

        header(html, result, map);
        kpis(html, map);
        mapSection(html, map, drawing);
        typesSection(html, map);
        footer(html);

        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private void header(StringBuilder html, AnalysisResult result, InheritanceMap map) {
        html.append("<div class=\"head\">\n");
        html.append("<h1>arch-analyzer Inheritance · ")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</h1>\n");
        html.append("<p class=\"sub\">System ").append(HtmlReportWriter.escape(result.model().name()))
                .append(" · ").append(map.nodes().size()).append(" types in the inheritance")
                .append(" · generated at ")
                .append(LocalDateTime.now().format(STAMP)).append("</p>\n");
        html.append("<nav class=\"toc\">")
                .append("<a href=\"#map\">The map</a>")
                .append("<a href=\"#types\">The types</a>")
                .append("</nav>\n</div>\n");
    }

    private void kpis(StringBuilder html, InheritanceMap map) {
        html.append("<section id=\"overview\">\n<h2>Overview</h2>\n");
        html.append("<div class=\"cards cards-5\">\n");
        card(html, "Types in the map", String.valueOf(map.nodes().size()),
                "Types that stand in an inheritance");
        card(html, "Roots", String.valueOf(map.roots().size()),
                "Types that extend nothing");
        card(html, "Leaves", String.valueOf(map.leaves().size()),
                "Types that nothing extends");
        card(html, "Height", String.valueOf(map.height()),
                "The deepest inheritance tree");
        int promises = 0;
        for (InheritanceMap.Edge edge : map.edges()) {
            if (edge.kind() == InheritanceMap.EdgeKind.IMPLEMENTS) {
                promises++;
            }
        }
        card(html, "Promises", String.valueOf(promises),
                "Classes that keep a contract");
        html.append("</div>\n");
        html.append("<p class=\"note\">").append(map.typesOutside())
                .append(" types of the model stand in no inheritance at all and are "
                        + "not drawn. The types and the edges of the map are the ones of "
                        + "the model of the run.</p>\n");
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

    private void mapSection(StringBuilder html,
                            InheritanceMap map,
                            InheritanceLayout.Drawing drawing) {
        html.append("<section id=\"map\">\n<h2>The inheritance map</h2>\n");
        html.append("<div class=\"toolbar\">");
        html.append("<input id=\"inheritance-search\" type=\"search\" "
                + "placeholder=\"Search the types…\">");
        html.append("<button id=\"inheritance-clear\" type=\"button\">Clear</button>");
        html.append("<span id=\"inheritance-hits\" class=\"muted\"></span>");
        html.append("</div>\n");

        if (map.nodes().isEmpty()) {
            html.append("<p class=\"empty\">The model holds no inheritance to draw."
                    + "</p>\n</section>\n");
            return;
        }

        html.append("<div class=\"map-wrap\">\n");
        html.append("<svg id=\"inheritance-svg\" width=\"").append(round(drawing.width()))
                .append("\" height=\"").append(round(drawing.height()))
                .append("\" viewBox=\"0 0 ").append(round(drawing.width()))
                .append(" ").append(round(drawing.height()))
                .append("\" preserveAspectRatio=\"xMidYMin meet")
                .append("\" xmlns=\"http://www.w3.org/2000/svg\">\n");
        html.append("<g id=\"inheritance-viewport\">\n");

        for (InheritanceLayout.EdgeLine edge : drawing.edges()) {
            html.append("<path class=\"edge ")
                    .append(edge.kind() == InheritanceMap.EdgeKind.EXTENDS
                            ? "extends" : "promise")
                    .append("\" data-from=\"").append(HtmlReportWriter.escape(edge.from()))
                    .append("\" data-to=\"").append(HtmlReportWriter.escape(edge.to()))
                    .append("\" d=\"M").append(round(edge.x1())).append(",")
                    .append(round(edge.y1()))
                    .append(" C").append(round(edge.cx1())).append(",")
                    .append(round(edge.cy1()))
                    .append(" ").append(round(edge.cx2())).append(",")
                    .append(round(edge.cy2()))
                    .append(" ").append(round(edge.x2())).append(",")
                    .append(round(edge.y2()))
                    .append("\"/>\n");
        }

        for (InheritanceLayout.NodeBox node : drawing.nodes()) {
            html.append("<g class=\"node ")
                    .append(severity(node.defects()))
                    .append(node.contract() ? " contract" : "")
                    .append("\" data-id=\"").append(HtmlReportWriter.escape(node.id()))
                    .append("\" data-name=\"").append(HtmlReportWriter.escape(node.name()))
                    .append("\" data-kind=\"").append(HtmlReportWriter.escape(node.kind()))
                    .append("\" data-package=\"").append(HtmlReportWriter.escape(node.packageName()))
                    .append("\" data-depth=\"").append(node.depth())
                    .append("\" data-children=\"").append(node.children())
                    .append("\" data-promises=\"").append(node.promises())
                    .append("\" data-descendants=\"").append(node.descendants())
                    .append("\" data-loc=\"").append(node.loc())
                    .append("\" data-members=\"").append(node.members())
                    .append("\" data-defects=\"").append(node.defects())
                    .append("\">\n");
            html.append("<rect class=\"body\" x=\"").append(round(node.x()))
                    .append("\" y=\"").append(round(node.y()))
                    .append("\" width=\"").append(round(node.width()))
                    .append("\" height=\"").append(round(node.height()))
                    .append("\"/>\n");
            html.append("<text class=\"label\" x=\"").append(round(node.x() + 10))
                    .append("\" y=\"").append(round(node.y() + 17))
                    .append("\">").append(HtmlReportWriter.escape(node.name()))
                    .append("</text>\n");
            html.append("<text class=\"sub\" x=\"").append(round(node.x() + 10))
                    .append("\" y=\"").append(round(node.y() + 32))
                    .append("\">").append(HtmlReportWriter.escape(node.subtitle()))
                    .append("</text>\n");
            html.append("</g>\n");
        }

        html.append("</g>\n</svg>\n");
        html.append("<div id=\"inheritance-panel\"><p class=\"muted\">Click a type to see "
                + "its numbers.</p></div>\n");
        html.append("</div>\n");

        html.append("<div class=\"legend\">");
        html.append("<span class=\"swatch s0\"></span>no defect");
        html.append("<span class=\"swatch s1\"></span>1 to 2 defects");
        html.append("<span class=\"swatch s2\"></span>3 to 5 defects");
        html.append("<span class=\"swatch s3\"></span>more than 5 defects");
        html.append("<span class=\"muted\">A solid line is an inheritance, "
                + "a dashed line is a promise that a class keeps.</span>");
        html.append("</div>\n");
        html.append("</section>\n");
    }

    /** The class of a type, by the number of the defects it holds. */
    private static String severity(int defects) {
        if (defects <= 0) {
            return "s0";
        }
        if (defects <= 2) {
            return "s1";
        }
        if (defects <= 5) {
            return "s2";
        }
        return "s3";
    }

    private void typesSection(StringBuilder html, InheritanceMap map) {
        html.append("<section id=\"types\">\n<h2>The types</h2>\n");
        if (map.nodes().isEmpty()) {
            html.append("<p class=\"empty\">There is no type to list.</p>\n</section>\n");
            return;
        }
        html.append("<table class=\"grid\"><thead><tr><th>Type</th><th>Kind</th>")
                .append("<th>Package</th><th class=\"num\">Depth</th>")
                .append("<th class=\"num\">Children</th><th class=\"num\">Promises</th>")
                .append("<th class=\"num\">Descendants</th>")
                .append("<th class=\"num\">Lines of code</th><th class=\"num\">Defects</th>")
                .append("</tr></thead><tbody>\n");
        List<InheritanceMap.Node> nodes = map.nodes();
        int shown = Math.min(nodes.size(), TABLE_ROWS);
        for (int i = 0; i < shown; i++) {
            InheritanceMap.Node node = nodes.get(i);
            html.append("<tr><td><code>").append(HtmlReportWriter.escape(node.fqn()))
                    .append("</code></td><td>").append(HtmlReportWriter.escape(node.kind()))
                    .append("</td><td>").append(HtmlReportWriter.escape(node.packageName()))
                    .append("</td><td class=\"num\">").append(node.depth())
                    .append("</td><td class=\"num\">").append(node.children())
                    .append("</td><td class=\"num\">").append(node.promises())
                    .append("</td><td class=\"num\">").append(node.descendants())
                    .append("</td><td class=\"num\">").append(node.loc())
                    .append("</td><td class=\"num\">").append(node.defects())
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
        if (nodes.size() > shown) {
            html.append("<p class=\"note\">and ").append(nodes.size() - shown)
                    .append(" more, which the JSON report carries.</p>\n");
        }
        html.append("</section>\n");
    }

    private void footer(StringBuilder html) {
        html.append("<footer><p>Generated by arch-analyzer. The JSON report is the "
                + "machine-readable contract of the same data and carries every edge of "
                + "the model; the HTML page is only one view of it, the dependency map is "
                + "another, the city is a third and the inheritance is a fourth.</p></footer>\n");
        html.append("<script>").append(script()).append("</script>\n");
    }

    private String round(double value) {
        return String.valueOf(Math.round(value * 10.0) / 10.0);
    }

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
                h2 { margin: 0 0 14px; font-size: 17px; font-weight: 600; }
                .cards { display: grid; gap: 12px; grid-template-columns: repeat(5, minmax(0, 1fr)); }
                .card { background: var(--panel); border: 1px solid var(--line);
                        border-radius: 10px; padding: 14px 16px; }
                .card-label { color: var(--muted); font-size: 12px; text-transform: uppercase;
                              letter-spacing: .6px; }
                .card-value { font-size: 24px; font-weight: 600; margin-top: 4px; }
                .card-hint { color: var(--muted); font-size: 12px; }
                .toolbar { display: flex; gap: 8px; align-items: center; margin-bottom: 12px; }
                .toolbar input[type="search"] {
                  background: var(--panel-2); border: 1px solid var(--line); color: var(--fg);
                  border-radius: 8px; padding: 6px 10px; min-width: 260px;
                }
                .toolbar button {
                  background: var(--panel-2); border: 1px solid var(--line); color: var(--fg);
                  border-radius: 8px; padding: 6px 12px; cursor: pointer;
                }
                .toolbar button:hover { border-color: var(--accent); }
                .muted { color: var(--muted); }
                .note { color: var(--muted); font-size: 13px; }
                .empty { color: var(--muted); font-style: italic; }
                .map-wrap { display: grid; grid-template-columns: 1fr 300px; gap: 16px;
                            align-items: start; }
                .map-wrap svg { background: var(--panel); border: 1px solid var(--line);
                                border-radius: 10px; max-width: 100%; height: auto;
                                min-width: 0; }
                #inheritance-panel { background: var(--panel); border: 1px solid var(--line);
                                     border-radius: 10px; padding: 14px 16px; min-height: 120px; }
                #inheritance-panel h3 { margin: 0 0 6px; font-size: 15px; }
                .edge { fill: none; stroke: #5b6478; stroke-width: 1.6; }
                .edge.promise { stroke: #6f7ea3; stroke-dasharray: 5 4; }
                .node .body { stroke: #39415380; stroke-width: 1; }
                .node.s0 .body { fill: #1d2431; }
                .node.s1 .body { fill: #23303f; }
                .node.s2 .body { fill: #3a3220; }
                .node.s3 .body { fill: #3d2226; }
                .node.contract .body { stroke: #4f8cff; stroke-width: 1.6; stroke-dasharray: 4 3; }
                .node .label { fill: var(--fg); font-size: 13px; font-weight: 600; }
                .node .sub { fill: var(--muted); font-size: 10.5px; }
                .node.match .body { stroke: var(--accent); stroke-width: 2.4; }
                .node.faded { opacity: .22; }
                .node.selected .body { stroke: var(--accent); stroke-width: 2.4; }
                .legend { display: flex; gap: 14px; align-items: center; flex-wrap: wrap;
                          margin-top: 14px; font-size: 12px; color: var(--muted); }
                .swatch { width: 12px; height: 12px; border-radius: 3px; display: inline-block;
                          border: 1px solid var(--line); margin-right: 5px; }
                .swatch.s0 { background: #1d2431; }
                .swatch.s1 { background: #23303f; }
                .swatch.s2 { background: #3a3220; }
                .swatch.s3 { background: #3d2226; }
                table.grid { width: 100%; border-collapse: collapse; margin-top: 8px; }
                table.grid th, table.grid td { text-align: left; padding: 6px 10px;
                                              border-bottom: 1px solid var(--line); font-size: 13px; }
                table.grid th { color: var(--muted); font-weight: 600; font-size: 12px;
                                text-transform: uppercase; letter-spacing: .5px; }
                table.grid td.num, table.grid th.num { text-align: right; }
                table.mini { width: 100%; border-collapse: collapse; margin-top: 6px; }
                table.mini th { text-align: left; color: var(--muted); font-weight: 500;
                                padding: 2px 0; font-size: 12.5px; }
                table.mini td { text-align: right; padding: 2px 0; font-size: 12.5px; }
                code { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
                footer { padding: 20px 32px 34px; color: var(--muted); font-size: 12.5px; }
                """;
    }

    private String script() {
        return """
                (function () {
                  var svg = document.getElementById('inheritance-svg');
                  var panel = document.getElementById('inheritance-panel');
                  var search = document.getElementById('inheritance-search');
                  var hits = document.getElementById('inheritance-hits');
                  if (!svg || !panel) { return; }

                  var nodes = [];
                  var edges = [];

                  Array.prototype.forEach.call(document.querySelectorAll('.node'), function (g) {
                    nodes.push({
                      id: g.getAttribute('data-id'),
                      name: g.getAttribute('data-name'),
                      kind: g.getAttribute('data-kind'),
                      pkg: g.getAttribute('data-package'),
                      depth: g.getAttribute('data-depth'),
                      children: g.getAttribute('data-children'),
                      promises: g.getAttribute('data-promises'),
                      descendants: g.getAttribute('data-descendants'),
                      loc: g.getAttribute('data-loc'),
                      members: g.getAttribute('data-members'),
                      defects: g.getAttribute('data-defects'),
                      element: g
                    });
                  });

                  Array.prototype.forEach.call(document.querySelectorAll('.edge'), function (p) {
                    edges.push({
                      from: p.getAttribute('data-from'),
                      to: p.getAttribute('data-to'),
                      element: p
                    });
                  });

                  function esc(value) {
                    return String(value === null || value === undefined ? '' : value)
                      .replace(/&/g, '&amp;').replace(/</g, '&lt;')
                      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
                  }

                  function rows(pairs) {
                    var out = '<table class="mini">';
                    for (var i = 0; i < pairs.length; i++) {
                      out += '<tr><th>' + esc(pairs[i][0]) + '</th><td class="num">'
                        + esc(pairs[i][1]) + '</td></tr>';
                    }
                    return out + '</table>';
                  }

                  function show(node) {
                    for (var i = 0; i < nodes.length; i++) {
                      nodes[i].element.classList.remove('selected');
                    }
                    node.element.classList.add('selected');
                    panel.innerHTML = '<h3>' + esc(node.name) + '</h3>'
                      + '<p class="muted">' + esc(node.kind) + ' · ' + esc(node.pkg) + '</p>'
                      + rows([['Depth of the tree', node.depth],
                              ['Children', node.children],
                              ['Promises kept', node.promises],
                              ['Descendants', node.descendants],
                              ['Lines of code', node.loc],
                              ['Members', node.members],
                              ['Defects', node.defects]]);
                  }

                  nodes.forEach(function (node) {
                    node.element.addEventListener('click', function (event) {
                      event.stopPropagation();
                      show(node);
                    });
                  });

                  function searchNodes() {
                    var wanted = search ? search.value.trim().toLowerCase() : '';
                    var found = 0;
                    for (var i = 0; i < nodes.length; i++) {
                      var node = nodes[i];
                      var hit = wanted !== ''
                        && (node.name.toLowerCase().indexOf(wanted) >= 0
                          || node.id.toLowerCase().indexOf(wanted) >= 0);
                      node.element.classList.toggle('match', hit);
                      node.element.classList.toggle('faded', wanted !== '' && !hit);
                      if (hit) { found++; }
                    }
                    if (hits) {
                      hits.textContent = wanted === '' ? '' : found + ' of ' + nodes.length;
                    }
                  }
                  if (search) {
                    search.addEventListener('input', searchNodes);
                  }

                  var clear = document.getElementById('inheritance-clear');
                  if (clear) {
                    clear.addEventListener('click', function () {
                      if (search) { search.value = ''; }
                      searchNodes();
                      for (var i = 0; i < nodes.length; i++) {
                        nodes[i].element.classList.remove('selected');
                      }
                      panel.innerHTML = '<p class="muted">Click a type to see its numbers.</p>';
                    });
                  }
                })();
                """;
    }
}
