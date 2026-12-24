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
import io.github.maijunsec.archanalyzer.core.analysis.PyramidRanges;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.architecture.DesignTopology;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.impact.ChangeImpact;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.RuleDecision;
import io.github.maijunsec.archanalyzer.core.detection.Severity;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.quality.DesignProperty;
import io.github.maijunsec.archanalyzer.core.quality.QdiCalculator;
import io.github.maijunsec.archanalyzer.core.quality.QualityAttribute;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import io.github.maijunsec.archanalyzer.core.trend.Snapshot;
import io.github.maijunsec.archanalyzer.core.trend.SnapshotComparison;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the analysis result as a single self-contained HTML page.
 *
 * <p>The page holds everything: the style, the behaviour and the data. It
 * needs no server, no network and no build step, so it can be opened from a
 * file, attached to a build or kept in a repository as the record of a run.
 *
 * <p>The page is the review surface of the tool. Every finding shows the
 * values that produced it and the thresholds it was compared with, so that a
 * developer can decide whether the finding is real without opening the rule
 * files.
 */
public final class HtmlReportWriter {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** How many rows of the change impact the page holds. */
    private static final int IMPACT_ROWS = 200;

    /** The link to the dependency map of the same run, when there is one. */
    private final String graphHref;

    /** The link to the city of the same run, when there is one. */
    private final String cityHref;

    /** The link to the inheritance map of the same run, when there is one. */
    private final String inheritanceHref;

    /**
     * The level the dependency map of the same run was drawn on.
     *
     * <p>The table of the dependencies shows the edges between packages, so
     * a link into the map only works when the map was drawn on the same
     * level. The level therefore travels with the link.
     */
    private final DependencyGraph.Level graphLevel;

    /**
     * The architecture the project declares.
     *
     * <p>The services and the databases are not part of the model of the
     * run: the model knows packages and types, and only the project knows
     * that a group of packages is a service. So the project declares it in
     * its architecture file, and the report is drawn from that
     * declaration.
     */
    private final ServiceTopology topology;

    /**
     * The design the project declares.
     *
     * <p>The design says which layer may depend on which; the model says
     * what the code does. The report puts the two side by side.
     */
    private final DesignTopology design;

    /**
     * The reach of the change the run was asked about.
     *
     * <p>Null when the run did not ask about a change: the section says so
     * instead of showing an empty table.
     */
    private final ChangeImpact impact;

    /** Writes a report without a dependency map. */
    public HtmlReportWriter() {
        this("");
    }

    /**
     * Writes a report that points at the dependency map of the same run.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     */
    public HtmlReportWriter(String graphHref) {
        this(graphHref, DependencyGraph.Level.PACKAGE);
    }

    /**
     * Writes a report that points at the dependency map of the same run.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     * @param graphLevel the level the map was drawn on
     */
    public HtmlReportWriter(String graphHref, DependencyGraph.Level graphLevel) {
        this(graphHref, graphLevel, (ServiceTopology) null);
    }

    /**
     * Writes a report that points at the dependency map of the same run and
     * that carries the architecture the project declares.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     * @param graphLevel the level the map was drawn on
     * @param topology  the architecture the project declares
     */
    public HtmlReportWriter(String graphHref,
                            DependencyGraph.Level graphLevel,
                            ServiceTopology topology) {
        this(graphHref, graphLevel, topology, null);
    }

    /**
     * Writes a report that points at the dependency map of the same run and
     * that carries the architecture the project declares.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     * @param graphLevel the level the map was drawn on
     * @param topology  the services and the databases the project declares
     * @param design    the design the project declares
     */
    public HtmlReportWriter(String graphHref,
                            DependencyGraph.Level graphLevel,
                            ServiceTopology topology,
                            DesignTopology design) {
        this(graphHref, graphLevel, new ReportFacts(topology, design, null));
    }

    /**
     * Writes a report that points at the dependency map of the same run and
     * that carries what the project declared and what the change reaches.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     * @param graphLevel the level the map was drawn on
     * @param facts     what the project declared and what the change reaches
     */
    public HtmlReportWriter(String graphHref,
                            DependencyGraph.Level graphLevel,
                            ReportFacts facts) {
        this(graphHref, graphLevel, facts, "");
    }

    /**
     * Writes a report that points at the dependency map and at the city of
     * the same run.
     *
     * @param graphHref the link to the dependency map, empty when the run
     *                  did not write one
     * @param graphLevel the level the map was drawn on
     * @param facts     what the project declared and what the change reaches
     * @param cityHref  the link to the city, empty when the run did not
     *                  write one
     */
    public HtmlReportWriter(String graphHref,
                            DependencyGraph.Level graphLevel,
                            ReportFacts facts,
                            String cityHref) {
        this(graphHref, graphLevel, facts, cityHref, "");
    }

    /**
     * Writes a report that points at the dependency map, at the city and at
     * the inheritance of the same run.
     *
     * @param graphHref       the link to the dependency map, empty when the run
     *                        did not write one
     * @param graphLevel      the level the map was drawn on
     * @param facts           what the project declared and what the change reaches
     * @param cityHref        the link to the city, empty when the run did not
     *                        write one
     * @param inheritanceHref the link to the inheritance map, empty when the
     *                        run did not write one
     */
    public HtmlReportWriter(String graphHref,
                            DependencyGraph.Level graphLevel,
                            ReportFacts facts,
                            String cityHref,
                            String inheritanceHref) {
        this.graphHref = graphHref == null ? "" : graphHref;
        this.cityHref = cityHref == null ? "" : cityHref;
        this.inheritanceHref = inheritanceHref == null ? "" : inheritanceHref;
        this.graphLevel = graphLevel == null
                ? DependencyGraph.Level.PACKAGE : graphLevel;
        ReportFacts chosen = facts == null ? ReportFacts.empty() : facts;
        this.topology = chosen.services();
        this.design = chosen.design();
        this.impact = chosen.impact();
    }

    /** Writes the report to a file. */
    public void write(AnalysisResult result, Path target) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toHtml(result), StandardCharsets.UTF_8);
    }

    /** Renders the report as an HTML page. */
    public String toHtml(AnalysisResult result) {
        StringBuilder html = new StringBuilder(1 << 16);
        html.append("<!DOCTYPE html>\n");
        html.append("<html lang=\"en\">\n<head>\n");
        html.append("<meta charset=\"utf-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        html.append("<title>arch-analyzer Report · ").append(escape(result.model().name())).append("</title>\n");
        html.append("<style>").append(style()).append("</style>\n</head>\n<body>\n");

        header(html, result);
        kpis(html, result);
        thresholds(html, result);
        qualityModel(html, result);
        snapshotComparison(html, result);
        pyramid(html, result);
        quality(html, result);
        findings(html, result);
        hotspots(html, result);
        dependencies(html, result);
        services(html);
        databases(html);
        design(html);
        impact(html);
        metricSummary(html, result);
        entityTable(html, result);
        footer(html, result);

        html.append("</body>\n</html>\n");
        return html.toString();
    }

    // ---- sections -----------------------------------------------------------

    private void header(StringBuilder html, AnalysisResult result) {
        html.append("<header class=\"head\">\n");
        html.append("<div class=\"head-main\">\n");
        html.append("<h1>arch-analyzer Architecture Analysis Report</h1>\n");
        html.append("<p class=\"sub\">System <code>").append(escape(result.model().name()))
                .append("</code> · Generated at ").append(LocalDateTime.now().format(STAMP))
                .append("</p>\n");
        html.append("</div>\n");
        html.append("<nav class=\"toc\">");
        sectionLink(html, "kpi", "Overview");
        sectionLink(html, "thresholds", "Thresholds");
        sectionLink(html, "quality-model", "Quality Model");
        sectionLink(html, "snapshot", "Since last time");
        sectionLink(html, "pyramid", "Metric Pyramid");
        sectionLink(html, "quality", "Quality");
        sectionLink(html, "findings", "Findings");
        sectionLink(html, "hotspots", "Hotspots");
        sectionLink(html, "dependencies", "Dependencies");
        sectionLink(html, "services", "Service map");
        sectionLink(html, "databases", "Database map");
        sectionLink(html, "design", "Design");
        sectionLink(html, "impact", "Change impact");
        sectionLink(html, "metrics", "Metrics");
        html.append("</nav>\n</header>\n");
    }

    private void sectionLink(StringBuilder html, String id, String label) {
        html.append("<a href=\"#").append(id).append("\">").append(label).append("</a>");
    }

    private void kpis(StringBuilder html, AnalysisResult result) {
        var p = result.pyramid();
        SystemModel model = result.model();
        html.append("<section id=\"kpi\">\n<h2>Overview</h2>\n<div class=\"cards\">\n");
        card(html, "Packages", String.valueOf(p.packages()), "Package count");
        card(html, "Types", String.valueOf(p.classes()), "Type count");
        card(html, "Behavioural entities", String.valueOf(p.methods()),
                "Including free functions " + p.freeFunctions());
        card(html, "Lines of code", String.valueOf(p.linesOfCode()),
                "NLOC, see the metrics table");
        card(html, "Cyclomatic complexity", String.valueOf(p.cyclomaticComplexity()),
                "Total");
        card(html, "Calls", String.valueOf(p.calls()), "After deduplication");
        card(html, "Defects", String.valueOf(result.flaws().size()),
                "Bad-smell instances");
        card(html, "QDI", round(result.qdi().normalized(), 2), "Per thousand lines");
        html.append("</div>\n");
        if (!graphHref.isBlank() || !cityHref.isBlank() || !inheritanceHref.isBlank()) {
            html.append("<p class=\"note\">Other views of this run: ");
            boolean first = true;
            if (!graphHref.isBlank()) {
                html.append("<a href=\"").append(escape(graphHref))
                        .append("\">the dependency map</a>");
                first = false;
            }
            if (!cityHref.isBlank()) {
                if (!first) {
                    html.append(" · ");
                }
                html.append("<a href=\"").append(escape(cityHref))
                        .append("\">the city</a>");
                first = false;
            }
            if (!inheritanceHref.isBlank()) {
                if (!first) {
                    html.append(" · ");
                }
                html.append("<a href=\"").append(escape(inheritanceHref))
                        .append("\">the inheritance map</a>");
            }
            html.append(".</p>\n");
}

        double ratio = model.resolutionRatio();
        html.append("<p class=\"note\">Model completeness: ")
                .append(pct(ratio))
                .append(" (").append(model.totalReferences())
                .append(" type references in total, ").append(model.unresolvedReferences())
                .append(" unresolved). Many unresolved references mean that the conclusions rest on an incomplete model.")
                .append("</p>\n");
        html.append("<p class=\"note\">By kind of reference: ");
        for (io.github.maijunsec.archanalyzer.core.model.ReferenceKind kind
                : io.github.maijunsec.archanalyzer.core.model.ReferenceKind.values()) {
            var counts = model.referenceCounts(kind);
            if (counts.total() == 0) {
                continue;
            }
            html.append(escape(kind.label())).append(" ")
                    .append(pct(counts.ratio()))
                    .append(" (").append(counts.unresolved()).append("/")
                    .append(counts.total()).append(") · ");
        }
        html.append("</p>\n");
        html.append("</section>\n");
    }

    /**
     * The thresholds that were in effect, and where each of them comes from.
     *
     * <p>The mechanism analysis asks for this to be visible: a reader who
     * does not know which numbers the findings were compared against cannot
     * judge them.
     */
    private void thresholds(StringBuilder html, AnalysisResult result) {
        Baseline baseline = result.baseline();
        html.append("<section id=\"thresholds\">\n<h2>Threshold Source</h2>\n");
        if (baseline.name().isBlank()) {
            html.append("<p class=\"empty\">This run did not record a threshold baseline.</p>\n");
            html.append("</section>\n");
            return;
        }
        html.append("<p class=\"note\">Baseline in effect <code>")
                .append(escape(baseline.name())).append("</code>");
        if (!baseline.description().isBlank()) {
            html.append(" · ").append(escape(baseline.description()));
        }
        html.append("</p>\n");
        html.append("<table class=\"grid\"><thead><tr><th>Threshold</th>"
                + "<th>Value</th><th>Source</th></tr></thead><tbody>\n");
        for (Map.Entry<String, Double> entry : baseline.constants().entrySet()) {
            html.append("<tr><td><code>").append(escape(entry.getKey())).append("</code></td><td>")
                    .append(escape(Baseline.format(entry.getValue())))
                    .append("</td><td class=\"source\">")
                    .append(escape(baseline.sources().getOrDefault(entry.getKey(), "")))
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n</section>\n");
    }

    /**
     * The quality model the quality index was aggregated with.
     *
     * <p>The weights decide how the defects of a project add up to a number
     * of quality, so a reader who does not know them cannot judge that
     * number. The mechanism analysis asks for this to be visible.
     */
    private void qualityModel(StringBuilder html, AnalysisResult result) {
        QualityModel model = result.qualityModel();
        html.append("<section id=\"quality-model\">\n<h2>Quality Model</h2>\n");
        if (model.name().isBlank()) {
            html.append("<p class=\"empty\">This run did not record a quality model.</p>\n");
            html.append("</section>\n");
            return;
        }
        html.append("<p class=\"note\">Model in effect <code>")
                .append(escape(model.name())).append("</code>");
        if (!model.description().isBlank()) {
            html.append(" · ").append(escape(model.description()));
        }
        html.append(" · Source <code>").append(escape(model.source()))
                .append("</code>").append("</p>\n");
        html.append("<table class=\"grid\"><thead><tr><th>Design property</th>"
                + "<th>Quality attribute</th></tr></thead><tbody>\n");
        for (Map.Entry<DesignProperty, List<QualityAttribute>> entry
                : model.propertyMapping().entrySet()) {
            String attributes = entry.getValue().stream()
                    .map(a -> a.name() + " (" + a.label() + ")")
                    .collect(java.util.stream.Collectors.joining(", "));
            html.append("<tr><td><code>").append(escape(entry.getKey().name()))
                    .append("</code> ").append(escape(entry.getKey().label()))
                    .append("</td><td>").append(escape(attributes))
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
        html.append("<table class=\"grid\"><thead><tr><th>Quality attribute</th>"
                + "<th>Weight</th></tr></thead><tbody>\n");
        for (Map.Entry<QualityAttribute, Double> entry : model.attributeWeights().entrySet()) {
            html.append("<tr><td><code>").append(escape(entry.getKey().name())).append("</code> ")
                    .append(escape(entry.getKey().label())).append("</td><td>")
                    .append(escape(Baseline.format(entry.getValue())))
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n</section>\n");
    }

    /**
     * How the run compares with the snapshot of an earlier run.
     *
     * <p>The mechanism analysis asks for it: a team keeps a snapshot of every
     * run, and the question is what is new since the last one.
     */
    private void snapshotComparison(StringBuilder html, AnalysisResult result) {
        SnapshotComparison comparison = result.snapshotComparison();
        html.append("<section id=\"snapshot\">\n<h2>Compared with the last snapshot</h2>\n");
        if (comparison.snapshot().isBlank()) {
            html.append("<p class=\"empty\">This run was not compared with a snapshot.</p>\n");
            html.append("</section>\n");
            return;
        }
        html.append("<p class=\"note\">Snapshot <code>")
                .append(escape(comparison.snapshot()))
                .append("</code> · New <strong>").append(comparison.newFindings().size())
                .append("</strong> · Fixed <strong>")
                .append(comparison.fixedFindings().size())
                .append("</strong> · QDI ").append(escape(String.format("%+.2f", comparison.qdiDelta())))
                .append(" per thousand lines</p>\n");
        if (!comparison.sameThresholds()) {
            html.append("<p class=\"note\">The thresholds of the two runs are not the same, so the difference "
                    + "is not only the code.</p>\n");
        }
        if (!comparison.newFindings().isEmpty()) {
            html.append("<table class=\"grid\"><thead><tr><th>New flaw</th>"
                    + "<th>Entity</th><th>Severity</th></tr></thead><tbody>\n");
            for (FlawInstance flaw : comparison.newFindings()) {
                html.append("<tr><td><code>").append(escape(flaw.flawId())).append("</code> ")
                        .append(escape(flaw.name())).append("</td><td><code>")
                        .append(escape(flaw.entityFqn())).append("</code></td><td>")
                        .append(escape(flaw.severity() == null ? "" : flaw.severity().name()))
                        .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }
        if (!comparison.fixedFindings().isEmpty()) {
            html.append("<table class=\"grid\"><thead><tr><th>Fixed</th>"
                    + "<th>Entity</th><th>Severity</th></tr></thead><tbody>\n");
            for (Snapshot.Finding finding : comparison.fixedFindings()) {
                html.append("<tr><td><code>").append(escape(finding.flawId())).append("</code></td><td><code>")
                        .append(escape(finding.entity())).append("</code></td><td>")
                        .append(escape(finding.severity())).append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }
        html.append("</section>\n");
    }

    private void card(StringBuilder html, String label, String value, String hint) {
        html.append("<div class=\"card\"><div class=\"card-label\">").append(label)
                .append("</div><div class=\"card-value\">").append(escape(value))
                .append("</div><div class=\"card-hint\">").append(escape(hint)).append("</div></div>\n");
    }

    private void pyramid(StringBuilder html, AnalysisResult result) {
        var p = result.pyramid();
        List<PyramidRanges.Ratio> ranges = PyramidRanges.of(p, result.baseline());
        html.append("<section id=\"pyramid\">\n<h2>Metric Pyramid</h2>\n");
        html.append("<div class=\"bars\">\n");
        bar(html, "Classes / Packages", p.classesPerPackage(),
                "Average types per package", 0, null);
        bar(html, "Methods / Classes", p.methodsPerClass(),
                "Average behavioural entities per type", 0, null);
        bar(html, "Lines / Method", p.linesPerMethod(),
                "Average lines per behavioural entity", 0, null);
        bar(html, "Complexity Density", p.complexityDensity(),
                "Cyclomatic complexity per KLOC", 0, null);
        bar(html, "Coupling Intensity", p.couplingIntensity(),
                "Average types called per behavioural entity", 0, null);
        bar(html, "Coupling Dispersion", p.couplingDispersion(),
                "Spread of the call targets across the types", 0, null);
        bar(html, "Average Inheritance Width", p.averageInheritanceWidth(),
                "Average number of direct descendants per type", 0,
                rangeOf(ranges, "averageInheritanceWidth"));
        bar(html, "Average Inheritance Height", p.averageInheritanceHeight(),
                "Mean depth of the inheritance trees of the package", 0,
                rangeOf(ranges, "averageInheritanceHeight"));
        html.append("</div>\n");
        if (!ranges.isEmpty()) {
            legend(html);
        }
        html.append("</section>\n");
    }

    /**
     * The range of one ratio of the pyramid, when it has one.
     *
     * @param ranges the ranges of the pyramid
     * @param name   the name of the ratio
     * @return the range of the ratio, null when it has none
     */
    private PyramidRanges.Ratio rangeOf(List<PyramidRanges.Ratio> ranges, String name) {
        for (PyramidRanges.Ratio range : ranges) {
            if (range.name().equals(name)) {
                return range;
            }
        }
        return null;
    }

    /**
     * The key of the colours of the pyramid.
     *
     * <p>Both ends of a range carry a meaning, so the key names all three:
     * below the range, inside it and above it.
     */
    private void legend(StringBuilder html) {
        html.append("<div class=\"pyramid-legend\">\n");
        html.append("<span class=\"key\"><span class=\"swatch swatch-low\"></span>"
                + "below the industry range</span>\n");
        html.append("<span class=\"key\"><span class=\"swatch swatch-in\"></span>"
                + "inside the industry range</span>\n");
        html.append("<span class=\"key\"><span class=\"swatch swatch-high\"></span>"
                + "above the industry range</span>\n");
        html.append("</div>\n");
    }

    private void bar(StringBuilder html, String label, double value, String hint, double max,
                     PyramidRanges.Ratio range) {
        double scale = max > 0 ? max : Math.max(value, 1.0);
        double percent = Math.min(100.0, Math.max(1.5, value / scale * 100.0));
        html.append("<div class=\"bar-row\"><div class=\"bar-label\">").append(label)
                .append("</div><div class=\"bar-track\"><div class=\"bar-fill")
                .append(range == null ? "" : " range-" + range.status().cssClass())
                .append("\" style=\"width:")
                .append(round(percent, 1)).append("%\"></div></div><div class=\"bar-value\">")
                .append(round(value, 2)).append("</div><div class=\"bar-hint\">")
                .append(hint);
        if (range != null) {
            html.append(" &middot; industry range ").append(round(range.low(), 2))
                    .append(" to ").append(round(range.high(), 2));
        }
        html.append("</div></div>\n");
    }

    private void quality(StringBuilder html, AnalysisResult result) {
        var qdi = result.qdi();
        html.append("<section id=\"quality\">\n<h2>Quality</h2>\n");
        html.append("<div class=\"cards cards-3\">\n");
        card(html, "QDI total", round(qdi.total(), 2),
                "Sum of the impact of all the defects");
        card(html, "QDI per thousand lines", round(qdi.normalized(), 2),
                "Over the lines including comments");
        card(html, "QDI per thousand effective lines", round(qdi.normalizedEffective(), 2),
                "Over the lines that carry code");
        card(html, "Defect instances", String.valueOf(result.flaws().size()),
                "in total");
        html.append("</div>\n");

        html.append("<div class=\"split\">\n");
        html.append("<div><h3>Impact by bad smell</h3>").append(impactTable(qdi.flawImpacts())).append("</div>\n");
        html.append("<div><h3>By design property</h3>").append(doubleTable(qdi.byDesignProperty())).append("</div>\n");
        html.append("<div><h3>By quality attribute</h3>").append(doubleTable(qdi.byQualityAttribute())).append("</div>\n");
        html.append("</div>\n</section>\n");
    }

    private String impactTable(List<QdiCalculator.QdiResult.FlawImpact> impacts) {
        if (impacts.isEmpty()) {
            return "<p class=\"empty\">No defects detected.</p>";
        }
        StringBuilder out = new StringBuilder("<table class=\"mini\"><thead><tr><th>Bad smell</th>"
                + "<th>Count</th><th>Impact of one</th><th>Total impact</th></tr></thead><tbody>");
        for (QdiCalculator.QdiResult.FlawImpact impact : impacts) {
            out.append("<tr><td>").append(escape(impact.flawId()))
                    .append("</td><td class=\"num\">").append(impact.count())
                    .append("</td><td class=\"num\">").append(round(impact.impactPerFlaw(), 2))
                    .append("</td><td class=\"num\">").append(round(impact.totalImpact(), 2))
                    .append("</td></tr>");
        }
        return out.append("</tbody></table>").toString();
    }

    private String doubleTable(Map<String, Double> values) {
        if (values.isEmpty()) {
            return "<p class=\"empty\">No defects detected.</p>";
        }
        StringBuilder out = new StringBuilder("<table class=\"mini\"><thead><tr><th>Category</th>"
                + "<th>Contribution</th></tr></thead><tbody>");
        values.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .forEach(entry -> out.append("<tr><td>").append(escape(entry.getKey()))
                        .append("</td><td class=\"num\">").append(round(entry.getValue(), 2)).append("</td></tr>"));
        return out.append("</tbody></table>").toString();
    }

    private void findings(StringBuilder html, AnalysisResult result) {
        html.append("<section id=\"findings\">\n<h2>Findings</h2>\n");
        List<FlawInstance> flaws = result.flaws();
        if (flaws.isEmpty()) {
            html.append("<p class=\"empty\">No defects detected.</p>\n</section>\n");
            return;
        }
        html.append("<div class=\"toolbar\">")
                .append("<input id=\"search\" type=\"search\" "
                        + "placeholder=\"Search defects, entities or locations…\">")
                .append("<span class=\"chips\" id=\"sev-chips\">");
        for (Severity severity : Severity.values()) {
            long count = flaws.stream().filter(f -> f.severity() == severity).count();
            if (count == 0) {
                continue;
            }
            html.append("<button class=\"chip\" data-sev=\"").append(severity.name())
                    .append("\">").append(severity.name()).append(" · ").append(count).append("</button>");
        }
        html.append("<button class=\"chip chip-all\" data-sev=\"ALL\">All · ").append(flaws.size())
                .append("</button></span></div>\n");

        html.append("<table class=\"grid\" id=\"findings-table\"><thead><tr>")
                .append("<th>Bad smell</th><th>Severity</th><th>Entity</th>")
                .append("<th>Location</th><th>Score</th><th>Source</th>")
                .append("<th>Evidence</th>")
                .append("</tr></thead><tbody>\n");
        for (FlawInstance flaw : flaws) {
            html.append("<tr class=\"finding\" data-sev=\"").append(flaw.severity().name()).append("\">");
            html.append("<td><span class=\"flaw-id\">").append(escape(flaw.flawId())).append("</span> ")
                    .append(escape(flaw.name())).append("</td>");
            html.append("<td><span class=\"sev sev-").append(flaw.severity().name().toLowerCase(Locale.ROOT))
                    .append("\">").append(flaw.severity().name()).append("</span></td>");
            html.append("<td><code>").append(escape(flaw.entityFqn())).append("</code></td>");
            html.append("<td class=\"loc\">").append(escape(flaw.location())).append("</td>");
            html.append("<td class=\"num\">").append(round(flaw.score(), 2)).append("</td>");
            html.append("<td class=\"source\">").append(sourceOf(flaw)).append("</td>");
            html.append("<td class=\"trace\">").append(traceOf(flaw)).append("</td>");
            html.append("</tr>\n");
        }
        html.append("</tbody></table>\n</section>\n");
    }

    /**
     * Where a finding comes from.
     *
     * <p>A finding that cannot be looked up cannot be reviewed, so the rule
     * carries its source and the report shows it. The source of the flaw and
     * the source of its numbers are two things and are shown as two things.
     */
    private String sourceOf(FlawInstance flaw) {
        StringBuilder out = new StringBuilder();
        if (!flaw.source().isBlank()) {
            out.append("<div class=\"src-flaw\">").append(escape(flaw.source())).append("</div>");
        }
        if (!flaw.thresholdSource().isBlank()) {
            out.append("<div class=\"src-threshold\">Threshold: ")
                    .append(escape(flaw.thresholdSource())).append("</div>");
        }
        return out.length() == 0 ? "<span class=\"no-source\">—</span>" : out.toString();
    }

    /**
     * The evidence of a finding: the values that were read and the thresholds
     * they were compared with.
     */
    private String traceOf(FlawInstance flaw) {
        StringBuilder out = new StringBuilder(
                "<details><summary>Drill-down</summary><table class=\"trace-table\"><thead>")
                .append("<tr><th>Condition</th><th>Actual value</th>"
                        + "<th>Threshold</th></tr></thead><tbody>");
        for (RuleDecision decision : flaw.trace()) {
            out.append("<tr><td>").append(escape(decision.condition()))
                    .append(decision.passed() ? " <span class=\"pass\">✓</span>"
                            : " <span class=\"fail\">✗</span>")
                    .append("</td><td class=\"num\">").append(escape(String.valueOf(decision.actualValue())))
                    .append("</td><td class=\"num\">").append(escape(String.valueOf(decision.threshold())))
                    .append("</td></tr>");
        }
        out.append("</tbody></table>");
        if (flaw.degree() > 0.0) {
            out.append("<p class=\"degree\">Degree: ")
                    .append(round(flaw.degree() * 100.0, 0))
                    .append("% past the threshold of the comparison that decided it</p>");
        }
        if (!flaw.advice().isBlank()) {
            out.append("<p class=\"advice\">Advice: ")
                    .append(escape(flaw.advice())).append("</p>");
        }
        return out.append("</details>").toString();
    }

    private void hotspots(StringBuilder html, AnalysisResult result) {
        html.append("<section id=\"hotspots\">\n<h2>Hotspots</h2>\n");
        Map<String, Map<String, Double>> metrics = result.metrics();
        html.append("<div class=\"split\">\n");

        html.append("<div><h3>Most complex types</h3>")
                .append(ranking(metrics, typeFqns(result), "CYCLO"))
                .append("</div>\n");
        html.append("<div><h3>Most complex behavioural entities</h3>")
                .append(ranking(metrics, memberFqns(result), "CYCLO"))
                .append("</div>\n");
        html.append("<div><h3>Most coupled types</h3>")
                .append(ranking(metrics, typeFqns(result), "CBO"))
                .append("</div>\n");
        html.append("<div><h3>Types with the most duplicated code</h3>")
                .append(ranking(metrics, typeFqns(result), "DUP_LINES"))
                .append("</div>\n");
        html.append("<div><h3>Behavioural entities with the most external data access</h3>")
                .append(ranking(metrics, memberFqns(result), "ATFD"))
                .append("</div>\n");
        html.append("<div><h3>Behavioural entities with the most parameters</h3>")
                .append(ranking(metrics, memberFqns(result), "NPARAM"))
                .append("</div>\n");

        html.append("</div>\n</section>\n");
    }

    /**
     * The packages that are coupled the most.
     *
     * <p>A list of edges says how many dependencies there are; it does not
     * say which packages carry the coupling. The dependency map draws that,
     * and the table of the hubs says it without a picture.
     */
    private void hubs(StringBuilder html, DependencyGraph graph) {
        if (graph.nodes().isEmpty()) {
            return;
        }
        html.append("<h3>Most coupled packages</h3>\n");
        html.append("<table class=\"mini\"><thead><tr><th>Package</th><th>Depends on</th>")
                .append("<th>Depended on by</th><th>In a cycle</th></tr></thead><tbody>\n");
        for (DependencyGraph.Node node : graph.hubs(10)) {
            html.append("<tr><td><code>").append(escape(node.id()))
                    .append("</code></td><td class=\"num\">").append(node.fanOut())
                    .append("</td><td class=\"num\">").append(node.fanIn())
                    .append("</td><td>").append(node.inCycle() ? "yes" : "-")
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
    }

    private List<String> typeFqns(AnalysisResult result) {
        List<String> out = new ArrayList<>();
        for (TypeNode type : result.model().types()) {
            out.add(type.fqn());
        }
        return out;
    }

    private List<String> memberFqns(AnalysisResult result) {
        List<String> out = new ArrayList<>();
        for (TypeNode type : result.model().types()) {
            for (BehaviouralNode member : type.members()) {
                out.add(member.fqn());
            }
        }
        for (PackageNode pkg : result.model().packages()) {
            for (BehaviouralNode member : pkg.members()) {
                out.add(member.fqn());
            }
        }
        return out;
    }

    /**
     * The entities with the highest value of a metric.
     *
     * @param candidates the entities the metric may be computed for
     */
    private String ranking(Map<String, Map<String, Double>> metrics,
                           List<String> candidates,
                           String metricId) {
        List<Map.Entry<String, Double>> rows = new ArrayList<>();
        for (String fqn : candidates) {
            Map<String, Double> values = metrics.get(fqn);
            if (values == null) {
                continue;
            }
            Double value = values.get(metricId);
            if (value == null || value == 0.0) {
                continue;
            }
            rows.add(Map.entry(fqn, value));
        }
        if (rows.isEmpty()) {
            return "<p class=\"empty\">No data.</p>";
        }
        rows.sort(Map.Entry.<String, Double>comparingByValue().reversed());
        StringBuilder out = new StringBuilder("<table class=\"mini\"><thead><tr><th>Entity</th><th>")
                .append(escape(metricId)).append("</th></tr></thead><tbody>");
        for (int i = 0; i < Math.min(rows.size(), 10); i++) {
            out.append("<tr><td><code>").append(escape(rows.get(i).getKey()))
                    .append("</code></td><td class=\"num\">").append(round(rows.get(i).getValue(), 2))
                    .append("</td></tr>");
        }
        return out.append("</tbody></table>").toString();
    }

    /**
     * The dependencies of the system.
     *
     * <p>The model holds an edge for every pair of entities that knows about
     * each other. A list of those edges is the model, not the architecture:
     * on a real project it runs into thousands of rows, and a reader cannot
     * hold them in their head. The table below therefore holds one row per
     * pair of packages - the architecture - and says how many edges of the
     * model lie behind each of them. The JSON report carries every edge,
     * and the dependency map draws them.
     */
    private void dependencies(StringBuilder html, AnalysisResult result) {
        html.append("<section id=\"dependencies\">\n<h2>Dependencies</h2>\n");
        DependencyGraph graph = DependencyGraph.of(result.model(),
                DependencyGraph.Level.PACKAGE);
        List<Relation> relations = result.model().relations();
        if (!graphHref.isBlank()) {
            html.append("<p class=\"note\">The dependency map of this run: <a href=\"")
                    .append(escape(graphHref))
                    .append("\">open the dependency map</a>. It draws the same edges as a "
                            + "graph, with the layers of the architecture, the cycles and the "
                            + "hubs.</p>\n");
        }
        if (relations.isEmpty()) {
            html.append("<p class=\"empty\">The model has no dependency edges.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">The model holds <strong>")
                .append(relations.size())
                .append("</strong> dependency edges between types and behavioural entities. "
                        + "They collapse into <strong>")
                .append(graph.edges().size())
                .append("</strong> edges between packages, and those are the ones below: "
                        + "one row per pair of packages, with the number of the edges of "
                        + "the model behind it. The JSON report carries every edge.</p>\n");
        hubs(html, graph);
        edgeTable(html, graph);
        html.append("</section>\n");
    }

    /**
     * The edges between the packages, with the tools to look at them.
     *
     * <p>The table is the index of the dependency map: every row carries a
     * link that opens the map on that pair of packages. The reader who wants
     * to know what a row means follows the link; the reader who wants to
     * know where a package stands in the architecture looks at the hubs.
     */
    private void edgeTable(StringBuilder html, DependencyGraph graph) {
        List<DependencyGraph.Edge> edges = new ArrayList<>(graph.edges());
        edges.sort(Comparator
                .comparingInt(DependencyGraph.Edge::weight).reversed()
                .thenComparing(DependencyGraph.Edge::from)
                .thenComparing(DependencyGraph.Edge::to));
        if (edges.isEmpty()) {
            html.append("<p class=\"empty\">The packages of the system do not depend "
                    + "on each other.</p>\n");
            return;
        }
        Map<RelationKind, Integer> byKind = new LinkedHashMap<>();
        for (DependencyGraph.Edge edge : edges) {
            for (RelationKind kind : edge.kinds().keySet()) {
                byKind.merge(kind, 1, Integer::sum);
            }
        }

        html.append("<h3>Edges between packages</h3>\n");
        html.append("<div class=\"toolbar\">")
                .append("<input id=\"edge-search\" type=\"search\" ")
                .append("placeholder=\"Search the packages of an edge…\">")
                .append("<span class=\"chips\" id=\"edge-kind-chips\">");
        for (Map.Entry<RelationKind, Integer> entry : byKind.entrySet()) {
            html.append("<button class=\"chip active\" data-kind=\"")
                    .append(entry.getKey().name())
                    .append("\">").append(entry.getKey().name())
                    .append(" · ").append(entry.getValue()).append("</button>");
        }
        html.append("</span>");
        html.append("<button class=\"chip\" id=\"edge-cycles\">Cycles only</button>");
        html.append("</div>\n");

        html.append("<table class=\"grid\" id=\"edge-table\"><thead><tr><th>From</th>"
                + "<th>To</th><th>Kinds</th><th>Edges</th><th>Cycle</th><th>Map</th>"
                + "</tr></thead><tbody>\n");
        boolean linked = !graphHref.isBlank()
                && graphLevel == DependencyGraph.Level.PACKAGE;
        for (DependencyGraph.Edge edge : edges) {
            boolean inCycle = graph.edgeInCycle(edge.from(), edge.to());
            html.append("<tr class=\"edge-row\" data-from=\"").append(escape(edge.from()))
                    .append("\" data-to=\"").append(escape(edge.to()))
                    .append("\" data-kinds=\"").append(String.join(",", edge.kindNames()))
                    .append("\" data-cycle=\"").append(inCycle).append("\">");
            html.append("<td><code>").append(escape(edge.from())).append("</code></td>");
            html.append("<td><code>").append(escape(edge.to())).append("</code></td>");
            html.append("<td>");
            for (RelationKind kind : edge.kinds().keySet().stream().sorted().toList()) {
                html.append("<span class=\"kind kind-")
                        .append(kind.name().toLowerCase(Locale.ROOT))
                        .append("\" data-kind=\"").append(kind.name())
                        .append("\" title=\"").append(kind.name()).append(" x")
                        .append(edge.kinds().get(kind)).append("\">")
                        .append(kind.name()).append("</span> ");
            }
            html.append("</td>");
            html.append("<td class=\"num\">").append(edge.weight()).append("</td>");
            html.append("<td>").append(inCycle ? "yes" : "-").append("</td>");
            html.append("<td>");
            if (linked) {
                html.append("<a href=\"").append(escape(graphHref))
                        .append("#focus=").append(encodeForUrl(edge.from()))
                        .append("~").append(encodeForUrl(edge.to()))
                        .append("\">open</a>");
            } else {
                html.append("<span class=\"no-source\">-</span>");
            }
            html.append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
    }

    /**
     * The services of the project, and who uses whom.
     *
     * <p>The map comes from the declaration of the project: the services
     * it named, the interfaces it offers, and the relations of the model
     * read at the level of the services. The packages that no service
     * claims are named as well, so that the reader knows what the map does
     * not cover.
     */
    private void services(StringBuilder html) {
        List<ServiceTopology.ServiceNode> services = topology.services();
        html.append("<section id=\"services\">\n<h2>Service map</h2>\n");
        if (services.isEmpty()) {
            html.append("<p class=\"empty\">The project declares no service. "
                    + "A project declares its services in the architecture "
                    + "file that sits next to its rule file.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">The project declares <strong>")
                .append(services.size())
                .append("</strong> services. The edges below are the "
                        + "dependencies of the model read at the level of "
                        + "the services: they are what the code does, not "
                        + "what the declaration says.</p>\n");

        html.append("<table class=\"grid\"><thead><tr><th>Service</th>"
                + "<th>Packages</th><th>Exposes</th><th>Used by</th>"
                + "<th>Uses</th></tr></thead><tbody>\n");
        for (ServiceTopology.ServiceNode service : services) {
            html.append("<tr><td><code>").append(escape(service.name()))
                    .append("</code>");
            if (!service.description().isBlank()) {
                html.append("<br><span class=\"no-source\">")
                        .append(escape(service.description()))
                        .append("</span>");
            }
            html.append("</td>");
            html.append("<td class=\"num\">").append(service.packages().size())
                    .append("</td>");
            html.append("<td>").append(names(service.exposes())).append("</td>");
            html.append("<td>").append(names(topology.consumersOf(service.name())))
                    .append("</td>");
            html.append("<td>").append(names(topology.dependenciesOf(service.name())))
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");

        List<ServiceTopology.Edge> edges = topology.serviceEdges();
        if (!edges.isEmpty()) {
            html.append("<h3>Service dependencies</h3>\n");
            html.append("<table class=\"grid\"><thead><tr><th>From</th>"
                    + "<th>To</th><th>Kinds</th><th>Edges</th>"
                    + "</tr></thead><tbody>\n");
            for (ServiceTopology.Edge edge : edges) {
                html.append("<tr><td><code>").append(escape(edge.from()))
                        .append("</code></td><td><code>")
                        .append(escape(edge.to())).append("</code></td><td>");
                for (RelationKind kind
                        : edge.kinds().keySet().stream().sorted().toList()) {
                    html.append("<span class=\"kind kind-")
                            .append(kind.name().toLowerCase(Locale.ROOT))
                            .append("\">").append(kind.name())
                            .append("</span> ");
                }
                html.append("</td><td class=\"num\">").append(edge.weight())
                        .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }
        if (!topology.unassignedPackages().isEmpty()) {
            html.append("<p class=\"note\"><strong>")
                    .append(topology.unassignedPackages().size())
                    .append("</strong> packages of the model belong to no "
                            + "declared service and are not part of the map.</p>\n");
        }
        html.append("</section>\n");
    }

    /**
     * The databases of the project, and which service talks to which.
     *
     * <p>A database is reached by the service that owns the packages which
     * talk to it. The tool does not guess which table a query touches: the
     * project says which packages talk to which database, and the map is
     * drawn from that.
     */
    private void databases(StringBuilder html) {
        List<ServiceTopology.DatabaseNode> databases = topology.databases();
        html.append("<section id=\"databases\">\n<h2>Database map</h2>\n");
        if (databases.isEmpty()) {
            html.append("<p class=\"empty\">The project declares no database. "
                    + "A project declares its databases in the architecture "
                    + "file that sits next to its rule file.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">The project declares <strong>")
                .append(databases.size())
                .append("</strong> databases. The service that reaches a "
                        + "database is the service that owns the packages "
                        + "which talk to it.</p>\n");
        html.append("<table class=\"grid\"><thead><tr><th>Database</th>"
                + "<th>Kind</th><th>Used by</th><th>Packages</th>"
                + "</tr></thead><tbody>\n");
        for (ServiceTopology.DatabaseNode database : databases) {
            html.append("<tr><td><code>").append(escape(database.name()))
                    .append("</code>");
            if (!database.description().isBlank()) {
                html.append("<br><span class=\"no-source\">")
                        .append(escape(database.description()))
                        .append("</span>");
            }
            html.append("</td><td>").append(escape(database.kind()))
                    .append("</td><td>").append(names(database.services()))
                    .append("</td><td class=\"num\">")
                    .append(database.packages().size())
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
        if (!topology.missingPackages().isEmpty()) {
            html.append("<p class=\"note\">The declaration names packages "
                    + "the model does not have: ")
                    .append(escape(String.join(", ", topology.missingPackages())))
                    .append(".</p>\n");
        }
        html.append("</section>\n");
    }

    /**
     * The design of the project, and what the code does against it.
     *
     * <p>The layers come from the declaration of the project; the
     * dependencies between them come from the relations of the model. A
     * dependency that the design does not allow is marked here, and it is
     * reported as a finding of the architecture layer as well.
     */
    private void design(StringBuilder html) {
        html.append("<section id=\"design\">\n<h2>Design</h2>\n");
        if (design.isEmpty()) {
            html.append("<p class=\"empty\">The project declares no design. A "
                    + "project declares the layers it wants in the architecture "
                    + "file that sits next to its rule file.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">The project declares <strong>")
                .append(design.layers().size())
                .append("</strong> layers. The dependencies below are the "
                        + "relations of the model read at the level of the "
                        + "layers: the ones the design does not allow are "
                        + "marked, and they are findings as well.</p>\n");
        html.append("<table class=\"grid\"><thead><tr><th>Layer</th>"
                + "<th>Packages</th></tr></thead><tbody>\n");
        for (DesignTopology.LayerNode layer : design.layers()) {
            html.append("<tr><td><code>").append(escape(layer.name()))
                    .append("</code></td><td class=\"num\">")
                    .append(layer.packages().size()).append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");

        List<DesignTopology.Dependency> dependencies = design.dependencies();
        if (!dependencies.isEmpty()) {
            html.append("<h3>Dependencies between the layers</h3>\n");
            html.append("<table class=\"grid\"><thead><tr><th>From</th>"
                    + "<th>To</th><th>Allowed</th><th>Kinds</th>"
                    + "<th>Relations</th></tr></thead><tbody>\n");
            for (DesignTopology.Dependency dependency : dependencies) {
                html.append("<tr><td><code>").append(escape(dependency.from()))
                        .append("</code></td><td><code>")
                        .append(escape(dependency.to())).append("</code></td>");
                html.append("<td>").append(dependency.allowed() ? "yes" : "no")
                        .append("</td><td>");
                for (RelationKind kind
                        : dependency.kinds().keySet().stream().sorted().toList()) {
                    html.append("<span class=\"kind kind-")
                            .append(kind.name().toLowerCase(Locale.ROOT))
                            .append("\">").append(kind.name())
                            .append("</span> ");
                }
                html.append("</td><td class=\"num\">").append(dependency.weight())
                        .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }
        if (!design.outsidePackages().isEmpty()) {
            html.append("<p class=\"note\"><strong>")
                    .append(design.outsidePackages().size())
                    .append("</strong> packages of the model belong to no layer "
                            + "of the design and are not part of the comparison.</p>\n");
        }
        html.append("</section>\n");
    }

    /**
     * The reach of the change the run was asked about.
     *
     * <p>The changed files come from the diff of the commit range, the
     * changed entities are the ones in those files, and the impacted ones
     * are the entities that use them, with the number of steps it takes to
     * reach them.
     */
    private void impact(StringBuilder html) {
        html.append("<section id=\"impact\">\n<h2>Change impact</h2>\n");
        if (impact == null) {
            html.append("<p class=\"empty\">The run did not ask for the impact "
                    + "of a change. The command line asks with --impact.</p>\n"
                    + "</section>\n");
            return;
        }
        html.append("<p class=\"note\">The change touched <strong>")
                .append(impact.changedFiles().size())
                .append("</strong> files. The entities in them are <strong>")
                .append(impact.changed().size())
                .append("</strong>, and <strong>")
                .append(impact.impacted().size())
                .append("</strong> more entities are reached by them, over "
                        + "<strong>").append(impact.packages())
                .append("</strong> packages. The longest reach is "
                        + "<strong>").append(impact.maxDistance())
                .append("</strong> steps.</p>\n");

        if (impact.impacted().isEmpty()) {
            html.append("<p class=\"empty\">The change reaches nothing else.</p>\n"
                    + "</section>\n");
            return;
        }
        html.append("<table class=\"grid\"><thead><tr><th>Entity</th>"
                + "<th>Kind</th><th>File</th><th>Package</th>"
                + "<th>Distance</th></tr></thead><tbody>\n");
        List<ChangeImpact.Hit> impacted = impact.impacted();
        int shown = Math.min(impacted.size(), IMPACT_ROWS);
        for (int i = 0; i < shown; i++) {
            ChangeImpact.Hit hit = impacted.get(i);
            html.append("<tr><td><code>").append(escape(hit.fqn()))
                    .append("</code></td><td>").append(escape(hit.kind()))
                    .append("</td><td>").append(escape(hit.file()))
                    .append("</td><td>").append(escape(hit.pkg()))
                    .append("</td><td class=\"num\">").append(hit.distance())
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
        if (impacted.size() > shown) {
            html.append("<p class=\"note\">and ")
                    .append(impacted.size() - shown)
                    .append(" more, which the JSON report carries.</p>\n");
        }
        html.append("</section>\n");
    }

    /** A list of names, as the report shows them. */
    private static String names(List<String> values) {
        if (values.isEmpty()) {
            return "<span class=\"no-source\">-</span>";
        }
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append("<code>").append(escape(value)).append("</code>");
        }
        return out.toString();
    }

    private void metricSummary(StringBuilder html, AnalysisResult result) {
        html.append("<section id=\"metrics\">\n<h2>Metrics</h2>\n");
        Map<String, List<Double>> byMetric = new LinkedHashMap<>();
        for (Map<String, Double> values : result.metrics().values()) {
            values.forEach((id, value) ->
                    byMetric.computeIfAbsent(id, k -> new ArrayList<>()).add(value));
        }
        html.append("<table class=\"grid\"><thead><tr><th>Metric</th><th>Entities</th>"
                + "<th>Min</th><th>Max</th><th>Average</th></tr></thead><tbody>\n");
        byMetric.entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey()))
                .forEach(entry -> {
                    List<Double> values = entry.getValue();
                    double min = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
                    double max = values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
                    double avg = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                    html.append("<tr><td><code>").append(escape(entry.getKey())).append("</code></td>")
                            .append("<td class=\"num\">").append(values.size()).append("</td>")
                            .append("<td class=\"num\">").append(round(min, 2)).append("</td>")
                            .append("<td class=\"num\">").append(round(max, 2)).append("</td>")
                            .append("<td class=\"num\">").append(round(avg, 2)).append("</td></tr>");
                });
        html.append("</tbody></table>\n</section>\n");
    }

    private void entityTable(StringBuilder html, AnalysisResult result) {
        html.append("<section id=\"entities\">\n<h2>Entity Metrics</h2>\n");
        html.append("<div class=\"toolbar\"><input id=\"entity-search\" type=\"search\" ")
                .append("placeholder=\"Search entities…\"></div>\n");
        html.append("<table class=\"grid\" id=\"entity-table\"><thead><tr><th>Entity</th>"
                + "<th>Metric</th></tr></thead><tbody>\n");
        result.metrics().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    html.append("<tr class=\"entity\"><td><code>").append(escape(entry.getKey()))
                            .append("</code></td><td class=\"kv\">");
                    entry.getValue().entrySet().stream()
                            .sorted(Map.Entry.comparingByKey())
                            .forEach(metric -> html.append("<span class=\"pill\"><b>")
                                    .append(escape(metric.getKey())).append("</b> ")
                                    .append(round(metric.getValue(), 2)).append("</span>"));
                    html.append("</td></tr>\n");
                });
        html.append("</tbody></table>\n</section>\n");
    }

    private void footer(StringBuilder html, AnalysisResult result) {
        html.append("<footer><p>Generated by arch-analyzer. The JSON report is the machine-readable contract of ")
                .append("the same data and carries every edge of the model; the HTML page is only one ")
                .append("view of it, and the dependency map is another.</p></footer>\n");
        html.append("<script>").append(script()).append("</script>\n");
    }

    // ---- helpers ------------------------------------------------------------

    private String round(double value, int decimals) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0";
        }
        double factor = Math.pow(10, decimals);
        return String.valueOf(Math.round(value * factor) / factor);
    }

    private String pct(double ratio) {
        return round(ratio * 100.0, 1) + "%";
    }

    /** Escapes the characters that would break the markup. */
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Encodes a name so that it can be carried in the address of a page.
     *
     * <p>The name of a package goes into the fragment of the address of the
     * dependency map, and only the characters that are safe in an address
     * are kept. The names of packages hold letters, digits, dots and
     * underscores, so the encoded name is the name itself in practice.
     *
     * @param value the name to encode
     * @return the name, safe to put into an address
     */
    static String encodeForUrl(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (byte raw : value.getBytes(StandardCharsets.UTF_8)) {
            int c = raw & 0xFF;
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_'
                    || c == '.' || c == '~') {
                out.append((char) c);
            } else {
                out.append('%');
                out.append(Character.toUpperCase(Character.forDigit(c >> 4, 16)));
                out.append(Character.toUpperCase(Character.forDigit(c & 0x0F, 16)));
            }
        }
        return out.toString();
    }

    private String style() {
        return """
                :root {
                  --bg: #0f1117; --panel: #161a23; --panel-2: #1c212c; --line: #2a3040;
                  --fg: #e6e9ef; --muted: #9aa4b8; --accent: #4f8cff; --ok: #3fb950;
                  --warn: #d29922; --high: #f85149; --crit: #ff7b72; --mid: #db8b5b;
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
                .cards-3 { grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); }
                .card { background: var(--panel); border: 1px solid var(--line); border-radius: 10px; padding: 14px 16px; }
                .card-label { color: var(--muted); font-size: 12px; }
                .card-value { font-size: 24px; font-weight: 600; margin: 4px 0 2px; }
                .card-hint { color: var(--muted); font-size: 11px; }
                .bars { display: grid; gap: 10px; }
                .bar-row { display: grid; grid-template-columns: 150px 1fr 90px 260px; gap: 12px;
                           align-items: center; background: var(--panel); border: 1px solid var(--line);
                           border-radius: 8px; padding: 8px 12px; }
                .bar-track { background: var(--panel-2); border-radius: 999px; height: 10px; overflow: hidden; }
                .bar-fill { height: 100%; background: linear-gradient(90deg, #4f8cff, #7ee787); }
                .bar-fill.range-low { background: #4f8cff; }
                .bar-fill.range-in { background: #7ee787; }
                .bar-fill.range-high { background: #f97583; }
                .pyramid-legend { display: flex; gap: 18px; flex-wrap: wrap;
                                   color: var(--muted); font-size: 12px; margin-top: 10px; }
                .pyramid-legend .key { display: inline-flex; align-items: center; gap: 6px; }
                .pyramid-legend .swatch { width: 10px; height: 10px; border-radius: 3px;
                                          display: inline-block; }
                .swatch-low { background: #4f8cff; }
                .swatch-in { background: #7ee787; }
                .swatch-high { background: #f97583; }
                .bar-value { text-align: right; font-variant-numeric: tabular-nums; }
                .bar-hint { color: var(--muted); font-size: 12px; }
                .split { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 18px; }
                table { border-collapse: collapse; width: 100%; }
                .mini { font-size: 12.5px; }
                .mini th, .mini td { text-align: left; padding: 5px 8px; border-bottom: 1px solid var(--line); }
                .mini th { color: var(--muted); font-weight: 500; }
                .grid { font-size: 13px; margin-top: 12px; }
                .grid th { text-align: left; color: var(--muted); font-weight: 500; padding: 8px 10px;
                           border-bottom: 1px solid var(--line); position: sticky; top: 0; background: var(--bg); }
                .grid td { padding: 7px 10px; border-bottom: 1px solid var(--line); vertical-align: top; }
                .grid tr:hover td { background: var(--panel); }
                .num { text-align: right; font-variant-numeric: tabular-nums; }
                .loc { color: var(--muted); font-size: 12px; }
                code { background: var(--panel-2); padding: 1px 5px; border-radius: 4px; font-size: 12px; }
                .flaw-id { color: var(--accent); font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
                .sev, .kind, .chip, .pill { display: inline-block; border-radius: 999px; padding: 1px 9px;
                                           font-size: 11.5px; border: 1px solid var(--line); }
                .sev-low { color: var(--muted); }
                .sev-medium { color: var(--mid); border-color: var(--mid); }
                .sev-high { color: var(--high); border-color: var(--high); }
                .sev-critical { color: #fff; background: var(--crit); border-color: var(--crit); }
                .kind-access { color: var(--warn); border-color: var(--warn); }
                .kind-call { color: var(--ok); border-color: var(--ok); }
                .kind-refer { color: var(--accent); border-color: var(--accent); }
                .kind-inherit { color: var(--mid); border-color: var(--mid); }
                .kind-off { opacity: .28; text-decoration: line-through; }
                .toolbar { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin-bottom: 10px; }
                input[type=search] { background: var(--panel); border: 1px solid var(--line); color: var(--fg);
                                     padding: 7px 11px; border-radius: 8px; min-width: 280px; }
                .chip { cursor: pointer; background: var(--panel); color: var(--muted); }
                .chip:hover { color: var(--fg); }
                .chip.active { background: var(--accent); color: #fff; border-color: var(--accent); }
                .chip.static { cursor: default; }
                .empty { color: var(--muted); font-style: italic; }
                .note { color: var(--muted); font-size: 12.5px; }
                details summary { cursor: pointer; color: var(--accent); font-size: 12px; }
                .trace-table { margin-top: 8px; font-size: 12px; }
                .trace-table th, .trace-table td { padding: 3px 8px; border-bottom: 1px solid var(--line);
                                                   text-align: left; }
                .pass { color: var(--ok); }
                .fail { color: var(--high); }
                .advice { color: var(--muted); font-size: 12px; margin: 6px 0 0; }
                .degree { color: var(--accent); font-size: 12px; margin: 6px 0 0; }
                td.source { max-width: 260px; font-size: 12px; line-height: 1.45; }
                .src-flaw { color: var(--fg); }
                .src-threshold { color: var(--muted); margin-top: 4px; }
                .no-source { color: var(--muted); }
                .kv { display: flex; flex-wrap: wrap; gap: 4px; }
                .pill { border-color: var(--line); color: var(--muted); }
                .pill b { color: var(--fg); font-weight: 500; }
                footer { padding: 20px 32px; color: var(--muted); font-size: 12px; }
                """;
    }

    private String script() {
        return """
                (function () {
                  function filterRows(table, predicate) {
                    if (!table) return;
                    table.querySelectorAll('tbody tr').forEach(function (row) {
                      row.style.display = predicate(row) ? '' : 'none';
                    });
                  }
                  var search = document.getElementById('search');
                  var chips = document.getElementById('sev-chips');
                  var findings = document.getElementById('findings-table');
                  var severity = 'ALL';
                  function applyFindings() {
                    var text = search ? search.value.trim().toLowerCase() : '';
                    filterRows(findings, function (row) {
                      if (severity !== 'ALL' && row.getAttribute('data-sev') !== severity) return false;
                      if (!text) return true;
                      return row.textContent.toLowerCase().indexOf(text) >= 0;
                    });
                  }
                  if (search) search.addEventListener('input', applyFindings);
                  if (chips) chips.addEventListener('click', function (event) {
                    var chip = event.target.closest('.chip');
                    if (!chip || chip.classList.contains('chip-all') === false && !chip.dataset.sev) return;
                    severity = chip.dataset.sev || 'ALL';
                    chips.querySelectorAll('.chip').forEach(function (other) {
                      other.classList.toggle('active', other === chip);
                    });
                    applyFindings();
                  });
                  var entitySearch = document.getElementById('entity-search');
                  var entities = document.getElementById('entity-table');
                  if (entitySearch) entitySearch.addEventListener('input', function () {
                    var text = entitySearch.value.trim().toLowerCase();
                    filterRows(entities, function (row) {
                      return !text || row.textContent.toLowerCase().indexOf(text) >= 0;
                    });
                  });

                  // ---- the edges between the packages ---------------------------------
                  // The table holds one row per pair of packages. The reader looks
                  // for the pairs of one package, or for the pairs that close a
                  // cycle, or for the pairs of one kind of dependency.
                  var edgeSearch = document.getElementById('edge-search');
                  var edgeTable = document.getElementById('edge-table');
                  var edgeChips = document.getElementById('edge-kind-chips');
                  var edgeHidden = {};
                  var edgeCyclesOnly = false;
                  function applyEdges() {
                    if (!edgeTable) { return; }
                    var text = edgeSearch ? edgeSearch.value.trim().toLowerCase() : '';
                    Array.prototype.forEach.call(edgeTable.querySelectorAll('tbody tr'),
                      function (row) {
                        var kinds = (row.getAttribute('data-kinds') || '').split(',');
                        var byKind = kinds.some(function (kind) {
                          return !edgeHidden[kind];
                        });
                        var inCycle = row.getAttribute('data-cycle') === 'true';
                        var byCycle = !edgeCyclesOnly || inCycle;
                        var byText = !text
                          || row.textContent.toLowerCase().indexOf(text) >= 0;
                        row.style.display = (byKind && byCycle && byText) ? '' : 'none';
                        var marks = row.querySelectorAll('.kind[data-kind]');
                        Array.prototype.forEach.call(marks, function (mark) {
                          mark.classList.toggle('kind-off',
                            !!edgeHidden[mark.getAttribute('data-kind')]);
                        });
                      });
                  }
                  if (edgeSearch) { edgeSearch.addEventListener('input', applyEdges); }
                  if (edgeChips) {
                    edgeChips.addEventListener('click', function (event) {
                      var chip = event.target.closest('.chip');
                      if (!chip || !chip.dataset.kind) { return; }
                      edgeHidden[chip.dataset.kind] = !edgeHidden[chip.dataset.kind];
                      chip.classList.toggle('active', !edgeHidden[chip.dataset.kind]);
                      applyEdges();
                    });
                  }
                  var edgeCycles = document.getElementById('edge-cycles');
                  if (edgeCycles) {
                    edgeCycles.addEventListener('click', function () {
                      edgeCyclesOnly = !edgeCyclesOnly;
                      edgeCycles.classList.toggle('active', edgeCyclesOnly);
                      applyEdges();
                    });
                  }
                })();
                """;
    }
}
