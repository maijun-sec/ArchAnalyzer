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
import io.github.maijunsec.archanalyzer.core.city.City;
import io.github.maijunsec.archanalyzer.core.city.CityLayout;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Writes the city of a system as a self-contained HTML page.
 *
 * <p>The report of a run says what the code does, and the dependency map says
 * how the parts of it lean on each other. Neither of them shows how big the
 * parts are and how many defects they carry at the same time, which is the
 * pair of facts a reader needs to decide where to look first.
 *
 * <p>This page is that picture: the packages of the system are the districts
 * of the city, the types are the buildings, the height of a building is the
 * lines of code it holds and its colour is the number of the defects that
 * were found in it. The roads are the dependencies of the model.
 *
 * <p>The drawing is computed on the server, so the page is the same in every
 * browser, can be archived as it is and can be printed. The script inside it
 * only adds what a picture cannot do by itself: it moves, it zooms, it
 * searches and it shows the numbers of the building that was clicked.
 *
 * <p>Nothing is loaded from the network: the page has no script and no style
 * of its own beyond what it carries, so it works from a file, from a build
 * artifact or from an archive.
 */
public final class CityHtmlWriter {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** How many districts the table of the page lists. */
    private static final int TABLE_ROWS = 200;

    /**
     * Writes the page to a file.
     *
     * @param result the analysis whose model holds the system
     * @param target the file the page is written to
     * @param level  the level the city is drawn on
     * @throws IOException when the page cannot be written
     */
    public void write(AnalysisResult result, Path target, City.Level level) throws IOException {
        write(result, target, level, City.Channels.defaults());
    }

    /**
     * Writes the page to a file, with the channels bound to the given measures.
     *
     * @param result   the analysis whose model holds the system
     * @param target   the file the page is written to
     * @param level    the level the city is drawn on
     * @param channels the measures the channels of the city are bound to
     * @throws IOException when the page cannot be written
     */
    public void write(AnalysisResult result,
                      Path target,
                      City.Level level,
                      City.Channels channels) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toHtml(result, level, channels), StandardCharsets.UTF_8);
    }

    /**
     * Renders the page.
     *
     * @param result the analysis whose model holds the system
     * @param level  the level the city is drawn on
     * @return the page
     */
    public String toHtml(AnalysisResult result, City.Level level) {
        return toHtml(result, level, City.Channels.defaults());
    }

    /**
     * Renders the page, with the channels bound to the given measures.
     *
     * @param result   the analysis whose model holds the system
     * @param level    the level the city is drawn on
     * @param channels the measures the channels of the city are bound to
     * @return the page
     */
    public String toHtml(AnalysisResult result, City.Level level, City.Channels channels) {
        City city = City.of(result, level, channels);
        CityLayout.Drawing drawing = CityLayout.draw(city);

        StringBuilder html = new StringBuilder(1 << 16);
        html.append("<!DOCTYPE html>\n");
        html.append("<html lang=\"en\">\n<head>\n");
        html.append("<meta charset=\"utf-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        html.append("<title>arch-analyzer City · ")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</title>\n");
        html.append("<style>").append(style()).append("</style>\n</head>\n<body>\n");

        header(html, result, city);
        kpis(html, city, drawing);
        citySection(html, city, drawing);
        districtsSection(html, city);
        measuresSection(html, city);
        footer(html);

        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private void header(StringBuilder html, AnalysisResult result, City city) {
        html.append("<div class=\"head\">\n");
        html.append("<h1>arch-analyzer City · ")
                .append(HtmlReportWriter.escape(result.model().name()))
                .append("</h1>\n");
        html.append("<p class=\"sub\">System ").append(HtmlReportWriter.escape(result.model().name()))
                .append(" · drawn on the ").append(city.level().id()).append(" level")
                .append(" · generated at ")
                .append(LocalDateTime.now().format(STAMP)).append("</p>\n");
        html.append("<nav class=\"toc\">")
                .append("<a href=\"#city\">The city</a>")
                .append("<a href=\"#districts\">The districts</a>")
                .append("<a href=\"#measures\">The measures</a>")
                .append("</nav>\n</div>\n");
    }

    private void kpis(StringBuilder html, City city, CityLayout.Drawing drawing) {
        html.append("<section id=\"overview\">\n<h2>Overview</h2>\n");
        html.append("<div class=\"cards cards-5\">\n");
        card(html, "Districts", String.valueOf(city.districts().size()),
                city.level().id().equals("package") ? "Packages of the system" : "Types of the system");
        card(html, "Buildings", String.valueOf(drawing.buildings()),
                city.level().id().equals("package") ? "Types of the system" : "Members of the types");
        card(html, "Lines of code", String.valueOf(city.linesOfCode()), "In the buildings");
        card(html, "Defects", String.valueOf(city.defects()), "Found in the buildings");
        City.District worst = city.worstDistrict();
        card(html, "Worst district", worst == null ? "-" : worst.name(),
                worst == null ? "Nothing to name" : worst.defects() + " defects");
        html.append("</div>\n</section>\n");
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

    private void citySection(StringBuilder html, City city, CityLayout.Drawing drawing) {
        html.append("<section id=\"city\">\n<h2>The city</h2>\n");
        html.append("<div class=\"toolbar\">");
        html.append("<input id=\"city-search\" type=\"search\" placeholder=\"Search the buildings…\">");
        html.append("<button id=\"city-fit\" type=\"button\">Fit</button>");
        html.append("<button id=\"city-clear\" type=\"button\">Clear</button>");
        html.append("<span id=\"city-hits\" class=\"muted\"></span>");
        html.append("</div>\n");

        if (city.districts().isEmpty()) {
            html.append("<p class=\"empty\">The model holds nothing to draw.</p>\n</section>\n");
            return;
        }

        html.append("<div class=\"city-wrap\">\n");
        html.append("<svg id=\"city-svg\" data-width=\"").append(round(drawing.width()))
                .append("\" data-height-measure=\"").append(HtmlReportWriter.escape(city.channels().height()))
                .append("\" data-width-measure=\"").append(HtmlReportWriter.escape(city.channels().width()))
                .append("\" data-colour-measure=\"").append(HtmlReportWriter.escape(city.channels().colour()))
                .append("\" data-height=\"").append(round(drawing.height()))
                .append("\" xmlns=\"http://www.w3.org/2000/svg\">\n");
        html.append("<g id=\"city-viewport\">\n");

        for (CityLayout.Road road : drawing.roads()) {
            html.append("<path class=\"road\" data-from=\"").append(HtmlReportWriter.escape(road.from()))
                    .append("\" data-to=\"").append(HtmlReportWriter.escape(road.to()))
                    .append("\" data-weight=\"").append(road.weight())
                    .append("\" data-kind=\"").append(HtmlReportWriter.escape(road.kind()))
                    .append("\" d=\"M").append(round(road.x1())).append(",").append(round(road.y1()))
                    .append(" L").append(round(road.x2())).append(",").append(round(road.y2()))
                    .append("\"/>\n");
        }

        for (CityLayout.DistrictBox district : drawing.districts()) {
            html.append("<g class=\"district\" data-id=\"")
                    .append(HtmlReportWriter.escape(district.id()))
                    .append("\" data-name=\"").append(HtmlReportWriter.escape(district.name()))
                    .append("\" data-loc=\"").append(district.loc())
                    .append("\" data-defects=\"").append(district.defects())
                    .append("\" data-buildings=\"").append(district.buildings().size())
                    .append("\">\n");
            html.append("<rect class=\"ground\" x=\"").append(round(district.x()))
                    .append("\" y=\"").append(round(district.y()))
                    .append("\" width=\"").append(round(district.width()))
                    .append("\" height=\"").append(round(district.height()))
                    .append("\"/>\n");
            html.append("<text class=\"district-label\" x=\"")
                    .append(round(district.x() + 8))
                    .append("\" y=\"").append(round(district.y() + 15))
                    .append("\">").append(HtmlReportWriter.escape(district.name()))
                    .append("</text>\n");
            for (CityLayout.BuildingBox building : district.buildings()) {
                html.append("<g class=\"building ").append(severity(city.colourClass(building.colourValue())))
                        .append(building.aggregate() ? " aggregate" : "")
                        .append("\" data-id=\"").append(HtmlReportWriter.escape(building.id()))
                        .append("\" data-name=\"").append(HtmlReportWriter.escape(building.name()))
                        .append("\" data-kind=\"").append(HtmlReportWriter.escape(building.kind()))
                        .append("\" data-height=\"").append(number(building.heightValue()))
                        .append("\" data-width=\"").append(number(building.widthValue()))
                        .append("\" data-colour=\"").append(number(building.colourValue()))
                        .append("\" data-defects=\"").append(building.defects())
                        .append("\" data-district=\"").append(HtmlReportWriter.escape(district.name()))
                        .append("\">\n");
                html.append("<rect class=\"body\" x=\"").append(round(building.x()))
                        .append("\" y=\"").append(round(building.y()))
                        .append("\" width=\"").append(round(building.width()))
                        .append("\" height=\"").append(round(building.height()))
                        .append("\"/>\n");
                html.append("</g>\n");
            }
            html.append("</g>\n");
        }

        html.append("</g>\n</svg>\n");
        html.append("<div id=\"city-panel\"><p class=\"muted\">Click a building to see "
                + "its numbers.</p></div>\n");
        html.append("</div>\n");

        html.append("<div class=\"legend\">");
        if (City.Channels.DEFECTS.equalsIgnoreCase(city.channels().colour())) {
            html.append("<span class=\"swatch s0\"></span>no defect");
            html.append("<span class=\"swatch s1\"></span>1 to 2 defects");
            html.append("<span class=\"swatch s2\"></span>3 to 5 defects");
            html.append("<span class=\"swatch s3\"></span>more than 5 defects");
        } else {
            html.append("<span class=\"swatch s0\"></span>the lowest quarter");
            html.append("<span class=\"swatch s1\"></span>the second quarter");
            html.append("<span class=\"swatch s2\"></span>the third quarter");
            html.append("<span class=\"swatch s3\"></span>the highest quarter");
        }
        html.append("<span class=\"muted\">The height of a building is ")
                .append(HtmlReportWriter.escape(city.channels().height()))
                .append(", the width of it is ")
                .append(HtmlReportWriter.escape(city.channels().width()))
                .append(" and the colour is ")
                .append(HtmlReportWriter.escape(city.channels().colour()))
                .append(".</span>");
        html.append("</div>\n");
        html.append("</div>\n");

        if (drawing.omitted() > 0) {
            html.append("<p class=\"note\">").append(drawing.omitted())
                    .append(" buildings were summed up into one block per district, "
                            + "because a district shows at most ")
                    .append(CityLayout.MAX_BUILDINGS_PER_DISTRICT)
                    .append(" of them.</p>\n");
        }
        html.append("</section>\n");
    }

    /** The class of a building, by the number of the defects it holds. */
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

    private void districtsSection(StringBuilder html, City city) {
        html.append("<section id=\"districts\">\n<h2>The districts</h2>\n");
        if (city.districts().isEmpty()) {
            html.append("<p class=\"empty\">There is no district to list.</p>\n</section>\n");
            return;
        }
        html.append("<table class=\"grid\"><thead><tr><th>District</th>")
                .append("<th class=\"num\">Buildings</th><th class=\"num\">Lines of code</th>")
                .append("<th class=\"num\">Defects</th></tr></thead><tbody>\n");
        List<City.District> districts = city.districts();
        int shown = Math.min(districts.size(), TABLE_ROWS);
        for (int i = 0; i < shown; i++) {
            City.District district = districts.get(i);
            html.append("<tr><td><code>").append(HtmlReportWriter.escape(district.fqn()))
                    .append("</code></td><td class=\"num\">")
                    .append(district.buildings().size())
                    .append("</td><td class=\"num\">").append(district.loc())
                    .append("</td><td class=\"num\">").append(district.defects())
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
        if (districts.size() > shown) {
            html.append("<p class=\"note\">and ").append(districts.size() - shown)
                    .append(" more, which the JSON report carries.</p>\n");
        }
        html.append("</section>\n");
    }

    /**
     * The measures the channels of the city are bound to.
     *
     * <p>The page names the measures a channel can be bound to, so that a
     * reader knows what the city can be asked to draw.
     */
    private void measuresSection(StringBuilder html, City city) {
        html.append("<section id=\"measures\">\n<h2>The measures</h2>\n");
        html.append("<p class=\"note\">The height of a building is ")
                .append(HtmlReportWriter.escape(city.channels().height()))
                .append(", the width of it is ")
                .append(HtmlReportWriter.escape(city.channels().width()))
                .append(", the colour is ")
                .append(HtmlReportWriter.escape(city.channels().colour()))
                .append(" and the order of the buildings in a district is ")
                .append(HtmlReportWriter.escape(city.channels().order()))
                .append(".</p>\n");
        html.append("<p class=\"muted\">A channel can be bound to: ");
        boolean first = true;
        for (String measure : City.offeredMeasures()) {
            if (!first) {
                html.append(", ");
            }
            html.append("<code>").append(HtmlReportWriter.escape(measure)).append("</code>");
            first = false;
        }
        html.append(".</p>\n</section>\n");
    }


    private void footer(StringBuilder html) {
        html.append("<footer><p>Generated by arch-analyzer. The JSON report is the "
                + "machine-readable contract of the same data and carries every edge of "
                + "the model; the HTML page is only one view of it, the dependency map is "
                + "another and the city is a third.</p></footer>\n");
        html.append("<script>").append(script()).append("</script>\n");
    }

    private String round(double value) {
        return String.valueOf(Math.round(value * 10.0) / 10.0);
    }

    /**
     * A measure of the run, written the way a reader reads it.
     *
     * <p>A measure that is a whole number is written without its fraction,
     * so that the page shows the number the report shows.
     */
    private static String number(double value) {
        if (value == Math.rint(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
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
                .city-wrap { display: grid; grid-template-columns: 1fr 320px; gap: 16px; align-items: start; }
                @media (max-width: 900px) { .city-wrap { grid-template-columns: 1fr; } }
                svg#city-svg { width: 100%; height: 680px; min-height: 320px; background: var(--panel);
                               border: 1px solid var(--line); border-radius: 12px; cursor: grab;
                               touch-action: none; }
                svg#city-svg.dragging { cursor: grabbing; }
                .ground { fill: #12161f; stroke: var(--line); stroke-width: 1; }
                .district-label { fill: var(--muted); font-size: 11px; pointer-events: none; }
                .building .body { stroke: #0b0e14; stroke-width: 0.6; }
                .building.s0 .body { fill: #2f4a6d; }
                .building.s1 .body { fill: #6d5a2f; }
                .building.s2 .body { fill: #8a5524; }
                .building.s3 .body { fill: #8a2f2f; }
                .building.aggregate .body { fill: #3c4353; stroke-dasharray: 3 2; }
                .building:hover .body { stroke: var(--accent); stroke-width: 1.6; }
                .building.selected .body { stroke: var(--accent); stroke-width: 2; }
                .building.match .body { stroke: var(--ok); stroke-width: 2; }
                .building.faded { opacity: .16; }
                .road { fill: none; stroke: #4f8cff; stroke-width: 1.1; opacity: .5; }
                .road.active { stroke-width: 2.4; opacity: 1; }
                .road.off { display: none; }
                #city-panel { background: var(--panel); border: 1px solid var(--line); border-radius: 12px;
                              padding: 14px 16px; max-height: 680px; overflow: auto; }
                #city-panel ul { list-style: none; margin: 6px 0 0; padding: 0; }
                #city-panel li { padding: 2px 0; font-size: 12.5px; border-bottom: 1px solid var(--line); }
                .muted { color: var(--muted); font-size: 11.5px; }
                .legend { display: flex; gap: 14px; align-items: center; flex-wrap: wrap; margin-top: 12px;
                          color: var(--muted); font-size: 12px; }
                .swatch { display: inline-block; width: 14px; height: 14px; border-radius: 3px;
                          margin-right: 5px; vertical-align: -2px; }
                .swatch.s0 { background: #2f4a6d; }
                .swatch.s1 { background: #6d5a2f; }
                .swatch.s2 { background: #8a5524; }
                .swatch.s3 { background: #8a2f2f; }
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
                footer { padding: 20px 32px; color: var(--muted); font-size: 12px; }
                """;
    }

    private String script() {
        return """
                (function () {
                  var svg = document.getElementById('city-svg');
                  var viewport = document.getElementById('city-viewport');
                  var panel = document.getElementById('city-panel');
                  var heightMeasure = svg.getAttribute('data-height-measure');
                  var widthMeasure = svg.getAttribute('data-width-measure');
                  var colourMeasure = svg.getAttribute('data-colour-measure');
                  var search = document.getElementById('city-search');
                  var hits = document.getElementById('city-hits');
                  if (!svg || !viewport || !panel) { return; }

                  var buildings = [];
                  var districts = [];
                  var roads = [];
                  var selected = null;

                  Array.prototype.forEach.call(document.querySelectorAll('.building'), function (g) {
                    buildings.push({
                      id: g.getAttribute('data-id'),
                      name: g.getAttribute('data-name'),
                      kind: g.getAttribute('data-kind'),
                      height: g.getAttribute('data-height'),
                      width: g.getAttribute('data-width'),
                      colour: g.getAttribute('data-colour'),
                      defects: g.getAttribute('data-defects'),
                      district: g.getAttribute('data-district'),
                      element: g
                    });
                  });
                  Array.prototype.forEach.call(document.querySelectorAll('.district'), function (g) {
                    districts.push({
                      id: g.getAttribute('data-id'),
                      name: g.getAttribute('data-name'),
                      loc: g.getAttribute('data-loc'),
                      defects: g.getAttribute('data-defects'),
                      count: g.getAttribute('data-buildings'),
                      element: g
                    });
                  });
                  Array.prototype.forEach.call(document.querySelectorAll('.road'), function (p) {
                    roads.push({
                      from: p.getAttribute('data-from'),
                      to: p.getAttribute('data-to'),
                      weight: p.getAttribute('data-weight'),
                      kind: p.getAttribute('data-kind'),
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

                  function nameOf(id) {
                    for (var i = 0; i < districts.length; i++) {
                      if (districts[i].id === id) { return districts[i].name; }
                    }
                    return id;
                  }

                  function showBuilding(building) {
                    selected = building;
                    for (var i = 0; i < buildings.length; i++) {
                      buildings[i].element.classList.remove('selected');
                    }
                    building.element.classList.add('selected');
                    panel.innerHTML = '<h3>' + esc(building.name) + '</h3>'
                      + '<p class="muted">' + esc(building.kind) + ' · '
                      + esc(building.district) + '</p>'
                      + rows([['Height (' + heightMeasure + ')', building.height],
                              ['Width (' + widthMeasure + ')', building.width],
                              ['Colour (' + colourMeasure + ')', building.colour],
                              ['Defects', building.defects]]);
                  }

                  function showDistrict(district) {
                    selected = null;
                    panel.innerHTML = '<h3>' + esc(district.name) + '</h3>'
                      + '<p class="muted">district</p>'
                      + rows([['Buildings', district.count],
                              ['Lines of code', district.loc],
                              ['Defects', district.defects]]);
                  }

                  function showRoad(road) {
                    selected = null;
                    panel.innerHTML = '<h3>' + esc(nameOf(road.from)) + ' to '
                      + esc(nameOf(road.to)) + '</h3>'
                      + '<p class="muted">a dependency of the model</p>'
                      + rows([['Relations', road.weight], ['Kind', road.kind]]);
                  }

                  buildings.forEach(function (building) {
                    building.element.addEventListener('click', function (event) {
                      event.stopPropagation();
                      if (moved) { return; }
                      showBuilding(building);
                    });
                  });
                  districts.forEach(function (district) {
                    district.element.addEventListener('click', function (event) {
                      event.stopPropagation();
                      if (moved) { return; }
                      showDistrict(district);
                    });
                  });
                  roads.forEach(function (road) {
                    road.element.addEventListener('click', function (event) {
                      event.stopPropagation();
                      if (moved) { return; }
                      showRoad(road);
                    });
                  });

                  // ---- the search ----------------------------------------------------
                  function searchBuildings() {
                    var wanted = search ? search.value.trim().toLowerCase() : '';
                    var found = 0;
                    for (var i = 0; i < buildings.length; i++) {
                      var building = buildings[i];
                      var hit = wanted !== ''
                        && (building.name.toLowerCase().indexOf(wanted) >= 0
                          || building.id.toLowerCase().indexOf(wanted) >= 0);
                      building.element.classList.toggle('match', hit);
                      building.element.classList.toggle('faded', wanted !== '' && !hit);
                      if (hit) { found++; }
                    }
                    if (hits) {
                      hits.textContent = wanted === '' ? '' : found + ' of ' + buildings.length;
                    }
                  }
                  if (search) {
                    search.addEventListener('input', searchBuildings);
                  }

                  var clear = document.getElementById('city-clear');
                  if (clear) {
                    clear.addEventListener('click', function () {
                      if (search) { search.value = ''; }
                      searchBuildings();
                      for (var i = 0; i < buildings.length; i++) {
                        buildings[i].element.classList.remove('selected');
                      }
                      selected = null;
                    });
                  }

                  // ---- the view ------------------------------------------------------
                  var view = { x: 0, y: 0, k: 1 };

                  function applyView() {
                    viewport.setAttribute('transform',
                      'translate(' + view.x + ',' + view.y + ') scale(' + view.k + ')');
                  }

                  function fit() {
                    var rect = svg.getBoundingClientRect();
                    if (!rect.width || !rect.height) { return; }
                    var width = parseFloat(svg.getAttribute('data-width')) || 800;
                    var height = parseFloat(svg.getAttribute('data-height')) || 600;
                    var k = Math.min(rect.width / width, rect.height / height);
                    if (!isFinite(k) || k <= 0) { k = 1; }
                    view.k = k;
                    view.x = (rect.width - width * k) / 2;
                    view.y = (rect.height - height * k) / 2;
                    applyView();
                  }

                  var fitButton = document.getElementById('city-fit');
                  if (fitButton) {
                    fitButton.addEventListener('click', fit);
                  }
                  window.addEventListener('resize', fit);
                  fit();

                  // The drag is tracked on the window and the pointer is not
                  // captured: a captured pointer sends the click to the
                  // element that captured it, and the click of a building
                  // would never arrive. A drag that moved is not a click, so
                  // the click handlers ignore it.
                  var dragging = false;
                  var moved = false;
                  var last = null;

                  svg.addEventListener('pointerdown', function (event) {
                    dragging = true;
                    moved = false;
                    last = { x: event.clientX, y: event.clientY };
                    svg.classList.add('dragging');
                  });
                  window.addEventListener('pointermove', function (event) {
                    if (!dragging) { return; }
                    var dx = event.clientX - last.x;
                    var dy = event.clientY - last.y;
                    if (Math.abs(dx) > 2 || Math.abs(dy) > 2) { moved = true; }
                    view.x += dx;
                    view.y += dy;
                    last = { x: event.clientX, y: event.clientY };
                    applyView();
                  });
                  function stopDragging() {
                    dragging = false;
                    svg.classList.remove('dragging');
                  }
                  window.addEventListener('pointerup', stopDragging);
                  window.addEventListener('pointercancel', stopDragging);
                  svg.addEventListener('wheel', function (event) {
                    event.preventDefault();
                    var rect = svg.getBoundingClientRect();
                    var px = event.clientX - rect.left;
                    var py = event.clientY - rect.top;
                    var factor = event.deltaY < 0 ? 1.12 : 1 / 1.12;
                    var k = Math.max(0.05, Math.min(20, view.k * factor));
                    view.x = px - (px - view.x) * (k / view.k);
                    view.y = py - (py - view.y) * (k / view.k);
                    view.k = k;
                    applyView();
                  }, { passive: false });
                })();
                """;
    }
}
