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

package io.github.maijunsec.archanalyzer.core.architecture;

import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Severity;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Detects architecture-level defects that live in the shape of the package
 * dependency graph rather than in individual entities.
 *
 * <p>Cyclic dependencies are computed here, because a cycle is a property of the
 * graph and not of any single metric. The metric-based architecture defects, such
 * as the SAP Breaker and Unstable Dependencies, stay in the rule files so that
 * their thresholds remain editable.
 */
public final class ArchitectureAnalyzer {

    private final SystemModel model;
    private final MetricContext metricContext;
    private final ArchitectureConfig config;

    public ArchitectureAnalyzer(SystemModel model, MetricContext metricContext) {
        this(model, metricContext, ArchitectureConfig.defaults());
    }

    public ArchitectureAnalyzer(SystemModel model,
                                MetricContext metricContext,
                                ArchitectureConfig config) {
        this.model = model;
        this.metricContext = metricContext;
        this.config = config == null ? ArchitectureConfig.defaults() : config;
    }

    /** Runs the structural architecture checks. */
    public List<FlawInstance> analyze() {
        List<FlawInstance> findings = new ArrayList<>();
        findings.addAll(detectCyclicDependencies());
        findings.addAll(detectDesignViolations());
        return findings;
    }

    /**
     * The dependencies that the design of the project does not allow.
     *
     * <p>The design says which layer may depend on which, and the model
     * says what the code does. A dependency from a layer to a layer that
     * the design does not allow is a finding of the architecture layer.
     */
    private List<FlawInstance> detectDesignViolations() {
        List<FlawInstance> findings = new ArrayList<>();
        ArchitectureConfig.Design design = config.design();
        if (!design.enabled() || design.layers().isEmpty()) {
            return findings;
        }
        DesignTopology topology = DesignTopology.of(model, design);
        for (DesignTopology.Dependency dependency : topology.violations()) {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("fromLayer", dependency.from());
            evidence.put("toLayer", dependency.to());
            evidence.put("relations", dependency.weight());
            evidence.put("kinds", dependency.kinds());
            findings.add(new FlawInstance(
                    "DESIGN_VIOLATION",
                    "Design Violation",
                    null,
                    dependency.from() + " -> " + dependency.to(),
                    design.severity(),
                    design.score() + dependency.weight() * 0.1,
                    0.0,
                    evidence,
                    List.of(),
                    "The design of the project does not allow the layer "
                            + dependency.from() + " to depend on the layer "
                            + dependency.to() + "; turn the dependency around, or "
                            + "change the design if the dependency is the right one.",
                    "The architecture that the project declares in its architecture file",
                    "A structural criterion, the architecture the project declares"));
        }
        return findings;
    }

    private List<FlawInstance> detectCyclicDependencies() {
        List<FlawInstance> findings = new ArrayList<>();
        ArchitectureConfig.CyclicDependencies settings = config.cyclicDependencies();
        if (!settings.enabled()) {
            return findings;
        }
        PackageGraph graph = PackageGraph.from(model);
        for (List<String> cycle : graph.cycles()) {
            if (cycle.size() < settings.minCycleSize()) {
                continue;
            }
            String breakPoint = graph.bestBreakPoint(cycle);
            // The edge that closes the cycle is the one that caused it: the
            // members of the cycle and the place to break it do not name it,
            // and a reader had to find it in the dependency map himself.
            List<String> closing = graph.closingEdge(cycle);
            String closingEdge = closing.isEmpty() ? "" : String.join(" -> ", closing);
            List<String> origins = closing.isEmpty()
                    ? List.of()
                    : new ArrayList<>(graph.originsOf(closing.get(0), closing.get(1)));
            Map<String, Object> evidence = Map.of(
                    "cycleSize", cycle.size(),
                    "cycleMembers", cycle,
                    "suggestedBreakPoint", breakPoint == null ? "" : breakPoint,
                    "closingEdge", closingEdge,
                    "closingEdgeOrigins", origins);
            findings.add(new FlawInstance(
                    "CYCLIC_DEPENDENCIES",
                    "Cyclic Dependencies",
                    null,
                    String.join(" -> ", cycle),
                    settings.severity(),
                    settings.score() + cycle.size() * 0.1,
                    0.0,
                    evidence,
                    List.of(),
                    "Extract a common abstraction or turn the dependency around to break the cycle; start from "
                            + breakPoint
                            + (closingEdge.isBlank() ? "" : ", and look at the edge " + closingEdge
                                    + " - it is the one that closes the cycle"),
                    "Cyclic Dependencies of the inFusion help documentation v1.8.0; the Acyclic Dependencies Principle of Martin, Design Principles and Code Packages (1979)",
                    "A structural criterion, no threshold"));
        }
        return findings;
    }
}