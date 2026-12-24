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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.analysis.PyramidRanges;
import io.github.maijunsec.archanalyzer.core.architecture.DesignTopology;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.impact.ChangeImpact;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the analysis result as JSON.
 *
 * <p>The output is the tool's public contract: the HTML report, the CI gate and
 * any future visualization all read this same structure rather than recomputing
 * anything.
 */
public final class ReportWriter {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    /** Writes the report to a file. */
    public void write(AnalysisResult result, Path target) throws IOException {
        write(result, target, (ServiceTopology) null);
    }

    /**
     * Writes the report to a file.
     *
     * @param result   the analysis to write
     * @param target   the file to write it to
     * @param topology the architecture the project declares
     * @throws IOException when the file cannot be written
     */
    public void write(AnalysisResult result, Path target, ServiceTopology topology)
            throws IOException {
        write(result, target, topology, null);
    }

    /**
     * Writes the report to a file.
     *
     * @param result the analysis to write
     * @param target the file to write it to
     * @param facts  what the project declared and what the change reaches
     * @throws IOException when the file cannot be written
     */
    public void write(AnalysisResult result, Path target, ReportFacts facts)
            throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toJson(result, facts), StandardCharsets.UTF_8);
    }

    /**
     * Writes the report to a file.
     *
     * @param result   the analysis to write
     * @param target   the file to write it to
     * @param topology the services and the databases the project declares
     * @param design   the design the project declares
     * @throws IOException when the file cannot be written
     */
    public void write(AnalysisResult result,
                      Path target,
                      ServiceTopology topology,
                      DesignTopology design) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toJson(result, topology, design), StandardCharsets.UTF_8);
    }

    /** Renders the report as a JSON string. */
    public String toJson(AnalysisResult result) {
        return toJson(result, (ServiceTopology) null);
    }

    /**
     * Renders the report as a JSON string.
     *
     * @param result   the analysis to write
     * @param topology the architecture the project declares
     * @return the report
     */
    public String toJson(AnalysisResult result, ServiceTopology topology) {
        return toJson(result, topology, null);
    }

    /**
     * Renders the report as a JSON string.
     *
     * @param result   the analysis to write
     * @param topology the services and the databases the project declares
     * @param design   the design the project declares
     * @return the report
     */
    public String toJson(AnalysisResult result,
                         ServiceTopology topology,
                         DesignTopology design) {
        return toJson(result, new ReportFacts(topology, design, null));
    }

    /**
     * Renders the report as a JSON string.
     *
     * @param result the analysis to write
     * @param facts  what the project declared and what the change reaches
     * @return the report
     */
    public String toJson(AnalysisResult result, ReportFacts facts) {
        ReportFacts chosen = facts == null ? ReportFacts.empty() : facts;
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("system", result.model().name());

        Map<String, Object> completeness = new LinkedHashMap<>();
        completeness.put("totalReferences", result.model().totalReferences());
        completeness.put("unresolvedReferences", result.model().unresolvedReferences());
        completeness.put("resolutionRatio", round(result.model().resolutionRatio(), 4));
        // The four kinds of reference are resolved in different ways and
        // fail in different ways, so they are reported one by one.
        Map<String, Object> byKind = new LinkedHashMap<>();
        for (io.github.maijunsec.archanalyzer.core.model.ReferenceKind kind
                : io.github.maijunsec.archanalyzer.core.model.ReferenceKind.values()) {
            var counts = result.model().referenceCounts(kind);
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("total", counts.total());
            one.put("resolved", counts.resolved());
            one.put("unresolved", counts.unresolved());
            one.put("ratio", round(counts.ratio(), 4));
            byKind.put(kind.name(), one);
        }
        completeness.put("byKind", byKind);
        root.put("modelCompleteness", completeness);

        root.put("thresholdBaseline", baselineMap(result));
        root.put("qualityModel", qualityModelMap(result));
        root.put("snapshotComparison", snapshotMap(result));
        root.put("pyramid", pyramidMap(result));
        root.put("relations", relationsMap(result));
        root.put("packages", packagesMap(result));
        root.put("services", servicesMap(chosen.services()));
        root.put("databases", databasesMap(chosen.services()));
        root.put("design", designMap(chosen.design()));
        root.put("changeImpact", impactMap(chosen.impact()));

        Map<String, Object> qdi = new LinkedHashMap<>();
        qdi.put("total", round(result.qdi().total(), 2));
        qdi.put("normalizedPerKloc", round(result.qdi().normalized(), 2));
        qdi.put("normalizedPerKlocEffective", round(result.qdi().normalizedEffective(), 2));
        qdi.put("totalLoc", result.qdi().totalLoc());
        qdi.put("totalEffectiveLoc", result.qdi().effectiveLoc());
        qdi.put("byFlawType", roundMap(result.qdi().byFlawType()));
        qdi.put("byFlawImpact", result.qdi().flawImpacts().stream()
                .map(this::flawImpactMap).toList());
        qdi.put("byDesignProperty", roundMap(result.qdi().byDesignProperty()));
        qdi.put("byQualityAttribute", roundMap(result.qdi().byQualityAttribute()));
        root.put("qdi", qdi);

        root.put("flawCounts", result.qdi().flawCounts());
        root.put("flaws", result.flaws().stream().map(this::flawMap).toList());
        root.put("metrics", result.metrics());

        try {
            return mapper.writeValueAsString(root);
        } catch (IOException ex) {
            throw new IllegalStateException("failed to render report", ex);
        }
    }

    /**
     * The thresholds that were in effect, and where each of them comes from.
     *
     * <p>The report is read by machines as well as by people, and a machine
     * that compares two runs has to know whether the two runs were compared
     * against the same thresholds. That is why the baseline travels with the
     * report and not only with the rules.
     */
    private Map<String, Object> baselineMap(AnalysisResult result) {
        io.github.maijunsec.archanalyzer.core.detection.Baseline baseline = result.baseline();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", baseline.name());
        map.put("description", baseline.description());
        Map<String, Object> constants = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : baseline.constants().entrySet()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("value", entry.getValue());
            one.put("source", baseline.sources().getOrDefault(entry.getKey(), ""));
            constants.put(entry.getKey(), one);
        }
        map.put("constants", constants);
        return map;
    }

    /**
     * The impact of one defect of a kind, with the number of them and the
     * impact of all of them.
     *
     * <p>The three columns are the ones of inFusion: the number of the
     * defects, what one of them is worth and what they are worth together.
     *
     * @param impact the impact of one kind of defect
     * @return the impact as it goes into the report
     */
    private Map<String, Object> flawImpactMap(QdiCalculator.QdiResult.FlawImpact impact) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("flawId", impact.flawId());
        map.put("count", impact.count());
        map.put("impactPerFlaw", round(impact.impactPerFlaw(), 2));
        map.put("totalImpact", round(impact.totalImpact(), 2));
        return map;
    }

    /**
     * The quality model the quality index was aggregated with.
     *
     * <p>The weights decide how the defects of a project add up to a number
     * of quality, so a machine that compares two runs has to know whether
     * the two were weighed the same way. The model therefore travels with
     * the report, the way the threshold baseline does.
     */
    private Map<String, Object> qualityModelMap(AnalysisResult result) {
        QualityModel model = result.qualityModel();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", model.name());
        map.put("description", model.description());
        map.put("source", model.source());

        Map<String, Object> properties = new LinkedHashMap<>();
        for (Map.Entry<DesignProperty, List<QualityAttribute>> entry
                : model.propertyMapping().entrySet()) {
            properties.put(entry.getKey().name(),
                    entry.getValue().stream().map(Enum::name).toList());
        }
        map.put("properties", properties);

        Map<String, Object> attributes = new LinkedHashMap<>();
        for (Map.Entry<QualityAttribute, Double> entry : model.attributeWeights().entrySet()) {
            attributes.put(entry.getKey().name(), entry.getValue());
        }
        map.put("attributes", attributes);
        map.put("flawWeights", model.flawWeights());
        return map;
    }

    /**
     * How the run compares with the snapshot of an earlier run.
     *
     * <p>The mechanism analysis asks for a comparison with the last snapshot
     * and for a report of what is new only. The comparison travels with the
     * result, so the report can say what changed since then - and the
     * machine that reads it can gate on the new findings.
     */
    private Map<String, Object> snapshotMap(AnalysisResult result) {
        SnapshotComparison comparison = result.snapshotComparison();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("snapshot", comparison.snapshot());
        map.put("sameThresholds", comparison.sameThresholds());
        map.put("totalFindings", comparison.totalFindings());
        map.put("newFindings", comparison.newFindings().size());
        map.put("fixedFindings", comparison.fixedFindings().size());
        map.put("qdiDeltaPerKloc", round(comparison.qdiDelta(), 2));

        Map<String, Object> fresh = new LinkedHashMap<>();
        for (FlawInstance flaw : comparison.newFindings()) {
            fresh.put(flaw.flawId() + "@" + flaw.entityFqn(),
                    flaw.severity() == null ? "" : flaw.severity().name());
        }
        map.put("newFlaws", fresh);

        List<Map<String, Object>> fixed = new ArrayList<>();
        for (Snapshot.Finding finding : comparison.fixedFindings()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("flawId", finding.flawId());
            one.put("entity", finding.entity());
            one.put("severity", finding.severity());
            fixed.add(one);
        }
        map.put("fixedFlaws", fixed);
        return map;
    }

    /**
     * The edges of the model.
     *
     * <p>The edges are the evidence behind the coupling metrics: the report
     * says how many of them there are and of which kind, so that a reader can
     * tell a system that is barely coupled from a system whose model was
     * never filled in.
     */
    private Map<String, Object> relationsMap(AnalysisResult result) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("total", result.model().relations().size());
        Map<String, Long> byKind = new LinkedHashMap<>();
        for (io.github.maijunsec.archanalyzer.core.model.RelationKind kind
                : io.github.maijunsec.archanalyzer.core.model.RelationKind.values()) {
            byKind.put(kind.name(), 0L);
        }
        for (io.github.maijunsec.archanalyzer.core.model.Relation relation : result.model().relations()) {
            byKind.merge(relation.kind().name(), 1L, Long::sum);
        }
        map.put("byKind", byKind);
        List<Map<String, Object>> edges = new ArrayList<>();
        for (io.github.maijunsec.archanalyzer.core.model.Relation relation : result.model().relations()) {
            Map<String, Object> edge = new LinkedHashMap<>();
            edge.put("kind", relation.kind().name());
            edge.put("from", relation.source().fqn());
            edge.put("to", relation.target().fqn());
            edges.add(edge);
        }
        map.put("edges", edges);
        map.put("byPackage", packageEdges(result));
        return map;
    }

    /**
     * The edges between the packages.
     *
     * <p>The edges of the model run between types and behavioural entities.
     * The pairs of packages are the architecture, and the HTML report shows
     * them as one row per pair. The JSON report carries them as well, so
     * that a reader of the JSON does not have to work them out again.
     *
     * @param result the result of the run
     * @return one entry per pair of packages that depends on each other
     */
    private List<Map<String, Object>> packageEdges(AnalysisResult result) {
        DependencyGraph graph = DependencyGraph.of(result.model(),
                DependencyGraph.Level.PACKAGE);
        List<Map<String, Object>> out = new ArrayList<>();
        for (DependencyGraph.Edge edge : graph.edges()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("from", edge.from());
            one.put("to", edge.to());
            one.put("count", edge.weight());
            one.put("kinds", edge.kindNames());
            one.put("inCycle", graph.edgeInCycle(edge.from(), edge.to()));
            out.add(one);
        }
        return out;
    }

    /**
     * The packages and the entities that belong to no type.
     *
     * <p>The free functions and the global variables of a C or C++ program are
     * part of its code, and a report that leaves them out would describe a
     * smaller program than the one that was analysed.
     */
    private Map<String, Object> packagesMap(AnalysisResult result) {
        List<Map<String, Object>> packages = new ArrayList<>();
        for (io.github.maijunsec.archanalyzer.core.model.PackageNode pkg : result.model().packages()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("fqn", pkg.fqn());
            map.put("kind", pkg.kind().name());
            map.put("types", pkg.directTypes().stream().map(t -> t.fqn()).toList());
            map.put("freeFunctions", pkg.members().stream()
                    .map(m -> Map.of("fqn", m.fqn(),
                            "loc", m.loc(),
                            "complexity", m.cyclomaticComplexity(),
                            "location", m.sourceFile() == null ? m.fqn()
                                    : m.sourceFile() + ":" + m.startLine()))
                    .toList());
            map.put("globals", pkg.fields().stream()
                    .map(f -> Map.of("fqn", f.fqn(),
                            "type", f.typeFqn() == null ? "" : f.typeFqn(),
                            "location", f.sourceFile() == null ? f.fqn()
                                    : f.sourceFile() + ":" + f.startLine()))
                    .toList());
            packages.add(map);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("count", packages.size());
        root.put("items", packages);
        return root;
    }

    /**
     * The services the project declares, and the map between them.
     *
     * @param topology the architecture the project declares
     * @return the services and the edges between them
     */
    private Map<String, Object> servicesMap(ServiceTopology topology) {
        ServiceTopology chosen = topology == null ? ServiceTopology.empty() : topology;
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> declared = new ArrayList<>();
        for (ServiceTopology.ServiceNode service : chosen.services()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", service.name());
            one.put("description", service.description());
            one.put("packages", service.packages());
            one.put("exposes", service.exposes());
            one.put("usedBy", chosen.consumersOf(service.name()));
            one.put("uses", chosen.dependenciesOf(service.name()));
            declared.add(one);
        }
        map.put("declared", declared);
        map.put("edges", serviceEdges(chosen.serviceEdges()));
        map.put("unassignedPackages", chosen.unassignedPackages());
        return map;
    }

    /**
     * The databases the project declares, and who talks to them.
     *
     * @param topology the architecture the project declares
     * @return the databases and the edges to them
     */
    private Map<String, Object> databasesMap(ServiceTopology topology) {
        ServiceTopology chosen = topology == null ? ServiceTopology.empty() : topology;
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> declared = new ArrayList<>();
        for (ServiceTopology.DatabaseNode database : chosen.databases()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", database.name());
            one.put("kind", database.kind());
            one.put("description", database.description());
            one.put("packages", database.packages());
            one.put("usedBy", database.services());
            declared.add(one);
        }
        map.put("declared", declared);
        map.put("edges", serviceEdges(chosen.databaseEdges()));
        map.put("missingPackages", chosen.missingPackages());
        return map;
    }

    /**
     * The design the project declares, and what the code does against it.
     *
     * @param design the design the project declares
     * @return the layers, the dependencies between them and the violations
     */
    private Map<String, Object> designMap(DesignTopology design) {
        DesignTopology chosen = design == null ? DesignTopology.empty() : design;
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> layers = new ArrayList<>();
        for (DesignTopology.LayerNode layer : chosen.layers()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", layer.name());
            one.put("packages", layer.packages());
            one.put("weight", layer.weight());
            layers.add(one);
        }
        map.put("layers", layers);
        List<Map<String, Object>> dependencies = new ArrayList<>();
        List<Map<String, Object>> violations = new ArrayList<>();
        for (DesignTopology.Dependency dependency : chosen.dependencies()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("from", dependency.from());
            one.put("to", dependency.to());
            Map<String, Object> kinds = new LinkedHashMap<>();
            dependency.kinds().forEach((kind, count) -> kinds.put(kind.name(), count));
            one.put("kinds", kinds);
            one.put("weight", dependency.weight());
            one.put("allowed", dependency.allowed());
            dependencies.add(one);
            if (!dependency.allowed()) {
                violations.add(one);
            }
        }
        map.put("dependencies", dependencies);
        map.put("violations", violations);
        map.put("outsidePackages", chosen.outsidePackages());
        return map;
    }

    /**
     * The reach of the change the run was asked about.
     *
     * @param impact what a range of commits reaches, null when the run did
     *               not ask about a change
     * @return the files, the changed entities and the impacted ones
     */
    private Map<String, Object> impactMap(ChangeImpact impact) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (impact == null) {
            map.put("changedFiles", List.of());
            map.put("changed", List.of());
            map.put("impacted", List.of());
            map.put("packages", 0);
            map.put("maxDistance", 0);
            return map;
        }
        map.put("changedFiles", impact.changedFiles());
        map.put("changed", hits(impact.changed()));
        map.put("impacted", hits(impact.impacted()));
        map.put("packages", impact.packages());
        map.put("maxDistance", impact.maxDistance());
        return map;
    }

    /** The entities the change reaches, as the report writes them. */
    private List<Map<String, Object>> hits(List<ChangeImpact.Hit> hits) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ChangeImpact.Hit hit : hits) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("entity", hit.fqn());
            one.put("kind", hit.kind());
            one.put("file", hit.file());
            one.put("package", hit.pkg());
            one.put("distance", hit.distance());
            out.add(one);
        }
        return out;
    }

    /** The edges of the declared architecture, as the report writes them. */
    private List<Map<String, Object>> serviceEdges(List<ServiceTopology.Edge> edges) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ServiceTopology.Edge edge : edges) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("from", edge.from());
            one.put("to", edge.to());
            Map<String, Object> kinds = new LinkedHashMap<>();
            edge.kinds().forEach((kind, count) -> kinds.put(kind.name(), count));
            one.put("kinds", kinds);
            one.put("weight", edge.weight());
            out.add(one);
        }
        return out;
    }

    private Map<String, Object> pyramidMap(AnalysisResult result) {
        var p = result.pyramid();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("packages", p.packages());
        map.put("classes", p.classes());
        map.put("methods", p.methods());
        map.put("freeFunctions", p.freeFunctions());
        map.put("linesOfCode", p.linesOfCode());
        map.put("cyclomaticComplexity", p.cyclomaticComplexity());
        map.put("calls", p.calls());
        map.put("fanOut", p.fanOut());
        map.put("classesPerPackage", round(p.classesPerPackage(), 2));
        map.put("methodsPerClass", round(p.methodsPerClass(), 2));
        map.put("linesPerMethod", round(p.linesPerMethod(), 2));
        map.put("complexityDensity", round(p.complexityDensity(), 4));
        map.put("couplingIntensity", round(p.couplingIntensity(), 2));
        map.put("couplingDispersion", round(p.couplingDispersion(), 2));
        map.put("averageInheritanceWidth", round(p.averageInheritanceWidth(), 3));
        map.put("averageInheritanceHeight", round(p.averageInheritanceHeight(), 3));
        map.put("ranges", pyramidRanges(result));
        return map;
    }

    /**
     * The industry ranges of the ratios of the pyramid.
     *
     * <p>Every range says where the value stands against it, so that a
     * machine can tell a ratio that is too high from one that is too low.
     *
     * @param result the run
     * @return the ranges of the ratios
     */
    private List<Map<String, Object>> pyramidRanges(AnalysisResult result) {
        List<Map<String, Object>> ranges = new ArrayList<>();
        for (PyramidRanges.Ratio range
                : PyramidRanges.of(result.pyramid(), result.baseline())) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", range.name());
            one.put("value", round(range.value(), 3));
            one.put("low", range.low());
            one.put("high", range.high());
            one.put("status", range.status().name());
            ranges.add(one);
        }
        return ranges;
    }

    private Map<String, Object> flawMap(FlawInstance flaw) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("flawId", flaw.flawId());
        map.put("name", flaw.name());
        map.put("entity", flaw.entityFqn());
        map.put("location", flaw.location());
        map.put("severity", flaw.severity().name());
        map.put("score", round(flaw.score(), 2));
        map.put("degree", round(flaw.degree(), 3));
        map.put("advice", flaw.advice());
        map.put("source", flaw.source());
        map.put("thresholdSource", flaw.thresholdSource());
        map.put("evidence", flaw.evidence());
        List<Map<String, Object>> trace = new ArrayList<>();
        for (var decision : flaw.trace()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("condition", decision.condition());
            entry.put("passed", decision.passed());
            entry.put("actual", decision.actualValue());
            entry.put("threshold", decision.threshold());
            trace.add(entry);
        }
        map.put("trace", trace);
        return map;
    }

    private Map<String, Double> roundMap(Map<String, Double> input) {
        Map<String, Double> out = new LinkedHashMap<>();
        input.forEach((key, value) -> out.put(key, round(value, 2)));
        return out;
    }

    private double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
