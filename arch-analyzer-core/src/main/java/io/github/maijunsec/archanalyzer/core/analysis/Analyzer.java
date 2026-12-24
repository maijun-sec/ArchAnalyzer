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

package io.github.maijunsec.archanalyzer.core.analysis;

import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureAnalyzer;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.DetectionEngine;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CohesionMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CouplingMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CrossProceduralMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.GlobalDataMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.ImportMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.InheritanceMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.MethodShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.PackageShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.SizeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.SystemShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.TypeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.VisibilityMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.quality.QdiCalculator;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs the full analysis pipeline over a model.
 *
 * <p>The order matters: metrics are computed first, then detection strategies run
 * over them, then the architecture-level structural checks run, and finally the
 * findings are aggregated into the quality deficit.
 */
public final class Analyzer {

    private final MetricRegistry metricRegistry;
    private final QualityModel qualityModel;
    private final List<Rule> rules;
    private final ArchitectureConfig architectureConfig;
    private final Baseline baseline;

    /**
     * Design properties of the flaws that the architecture layer produces itself.
     *
     * <p>Those defects are structural, so they carry no rule, but they still have
     * to contribute to the quality model like every other flaw.
     */
    private static final Map<String, List<String>> ARCHITECTURE_FLAW_PROPERTIES = Map.of(
            "CYCLIC_DEPENDENCIES", List.of("COUPLING", "HIERARCHIES"),
            "DESIGN_VIOLATION", List.of("COUPLING", "HIERARCHIES"));

    public Analyzer(List<Rule> rules) {
        this(rules, QualityModel.defaults(), defaultMetrics(), ArchitectureConfig.defaults(),
                Baseline.empty());
    }

    public Analyzer(List<Rule> rules,
                    QualityModel qualityModel,
                    MetricRegistry metricRegistry,
                    ArchitectureConfig architectureConfig) {
        this(rules, qualityModel, metricRegistry, architectureConfig, Baseline.empty());
    }

    /**
     * Runs the pipeline over a model, with the thresholds that were in effect.
     *
     * <p>The baseline is not used to evaluate anything here - the rules carry
     * the numbers already. It travels with the result so that the report can
     * say which thresholds produced the findings.
     *
     * @param baseline the thresholds that were in effect
     */
    public Analyzer(List<Rule> rules,
                    QualityModel qualityModel,
                    MetricRegistry metricRegistry,
                    ArchitectureConfig architectureConfig,
                    Baseline baseline) {
        this.rules = rules;
        this.qualityModel = qualityModel;
        this.metricRegistry = metricRegistry;
        this.architectureConfig = architectureConfig == null
                ? ArchitectureConfig.defaults()
                : architectureConfig;
        this.baseline = baseline == null ? Baseline.empty() : baseline;
    }

    /** The metric set every frontend gets for free. */
    public static MetricRegistry defaultMetrics() {
        MetricRegistry registry = new MetricRegistry();
        registry.registerAll(List.of(
                new SizeMetrics.Nom(),
                new SizeMetrics.Noa(),
                new SizeMetrics.NoPubM(),
                new SizeMetrics.NomAccessor(),
                new SizeMetrics.NomNonAccessor(),
                new SizeMetrics.Wmc(),
                new SizeMetrics.WmcNonAccessor(),
                new SizeMetrics.Cyclo(),
                new SizeMetrics.Woc(),
                new SizeMetrics.MethodCyclo(),
                new SizeMetrics.Loc(),
                new SizeMetrics.Noc(),
                new SizeMetrics.NocTree(),
                new CohesionMetrics.Tcc(),
                new CohesionMetrics.Lcc(),
                new CouplingMetrics.Atfd(),
                new CouplingMetrics.Fdp(),
                new CouplingMetrics.Laa(),
                new CouplingMetrics.Cbo(),
                new CouplingMetrics.FanOut(),
                new CouplingMetrics.FanIn(),
                new CouplingMetrics.Callers(),
                new CouplingMetrics.Afd(),
                new CouplingMetrics.AtfdMax(),
                new CouplingMetrics.FdpMax(),
                new CouplingMetrics.LaaMin(),
                new CouplingMetrics.Instability(),
                new CouplingMetrics.EfferentCoupling(),
                new CouplingMetrics.AfferentCoupling(),
                new CouplingMetrics.MaxDependencyInstability(),
                new CouplingMetrics.Abstractness(),
                new InheritanceMetrics.Dit(),
                new InheritanceMetrics.Ancestors(),
                new InheritanceMetrics.DescendantRatio(),
                new InheritanceMetrics.Ndd(),
                new InheritanceMetrics.Hit(),
                new InheritanceMetrics.AvgNdd(),
                new InheritanceMetrics.AvgHit(),
                new TypeMetrics.IsInterface(),
                new TypeMetrics.IsAbstract(),
                new TypeMetrics.IsEnum(),
                new TypeMetrics.IsStruct(),
                new TypeMetrics.IsExported(),
                new ImportMetrics.UnusedImports(),
                new GlobalDataMetrics.Gagd(),
                new GlobalDataMetrics.GlobalAccesses(),
                new GlobalDataMetrics.CrossPackageGlobalAccesses(),
                new MethodShapeMetrics.Nparam(),
                new MethodShapeMetrics.Loc(),
                new MethodShapeMetrics.Nloc(),
                new MethodShapeMetrics.TypeNloc(),
                new MethodShapeMetrics.MaxLoc(),
                new MethodShapeMetrics.AvgLoc(),
                new MethodShapeMetrics.MaxCyclo(),
                new MethodShapeMetrics.AvgCyclo(),
                new MethodShapeMetrics.MaxNesting(),
                new MethodShapeMetrics.MethodNesting(),
                new MethodShapeMetrics.StaticMembers(),
                new MethodShapeMetrics.StaticFields(),
                new RelationShapeMetrics.Rfc(),
                new RelationShapeMetrics.Noo(),
                new RelationShapeMetrics.NooSuperclass(),
                new RelationShapeMetrics.Nif(),
                new RelationShapeMetrics.Noi(),
                new RelationShapeMetrics.Nnew(),
                new RelationShapeMetrics.InheritedUsed(),
                new RelationShapeMetrics.InheritedOperationsUsed(),
                new RelationShapeMetrics.Attributes(),
                new RelationShapeMetrics.AccessedTypes(),
                new RelationShapeMetrics.CapsulesProvidingForeignData(),
                new RelationShapeMetrics.Delegations(),
                new RelationShapeMetrics.DuplicatedLines(),
                new RelationShapeMetrics.DuplicatedLinesLocal(),
                new RelationShapeMetrics.DuplicatedLinesSibling(),
                new RelationShapeMetrics.DuplicationRatio(),
                new RelationShapeMetrics.ChainLength(),
                new CrossProceduralMetrics.AtfdWeighted(),
                new CrossProceduralMetrics.ExternalCalls(),
                new CrossProceduralMetrics.ExternalTypes(),
                new CrossProceduralMetrics.ClientClasses(),
                new CrossProceduralMetrics.IndirectDependencies(),
                new CrossProceduralMetrics.UnusedMembers(),
                new CrossProceduralMetrics.Recursive(),
                new CrossProceduralMetrics.AffectedCallers(),
                new CrossProceduralMetrics.SharedAttributes(),
                new RelationShapeMetrics.InheritedFields(),
                new RelationShapeMetrics.InheritedMembers(),
                new RelationShapeMetrics.InheritedRefused(),
                new CohesionMetrics.CohesivePairs(),
                new CohesionMetrics.CohesiveMembers(),
                new CohesionMetrics.NonCohesiveMembers(),
                new CohesionMetrics.LackOfCohesion(),
                new CohesionMetrics.LackOfCohesionH(),
                new PackageShapeMetrics.Distance(),
                new PackageShapeMetrics.ModifiedInstability(),
                new PackageShapeMetrics.PackageLoc(),
                new PackageShapeMetrics.PackageCyclo(),
                new PackageShapeMetrics.PackageAttributes(),
                new PackageShapeMetrics.PackageMethods(),
                new PackageShapeMetrics.DuplicatedLinesPackage(),
                new PackageShapeMetrics.ClumpParameters(),
                new SystemShapeMetrics.Types(),
                new SystemShapeMetrics.Packages(),
                new SystemShapeMetrics.Methods(),
                new SystemShapeMetrics.FreeFunctions(),
                new SystemShapeMetrics.Globals(),
                new SystemShapeMetrics.Loc(),
                new SystemShapeMetrics.Nloc(),
                new SystemShapeMetrics.Complexity(),
                new SystemShapeMetrics.AverageComplexity(),
                new SystemShapeMetrics.Abstractness(),
                new SystemShapeMetrics.AverageFanOut(),
                new SystemShapeMetrics.Calls(),
                new SystemShapeMetrics.Duplication(),
                new SystemShapeMetrics.TypeDependencies(),
                new SystemShapeMetrics.PackageDependencies(),
                new VisibilityMetrics.Npa()));
        return registry;
    }

    /** Runs the pipeline and returns the result. */
    public AnalysisResult analyze(SystemModel model) {
        // The package dependencies are derived from the relations of the
        // model, so that the package metrics and the architecture analysis
        // work on the same edges as the coupling metrics.
        model.derivePackageDependencies();
        MetricContext metricContext = new MetricContext(model);

        DetectionEngine engine = new DetectionEngine(model, metricContext, metricRegistry, rules);
        List<FlawInstance> flaws = new ArrayList<>(engine.detect());

        ArchitectureAnalyzer architectureAnalyzer =
                new ArchitectureAnalyzer(model, metricContext, architectureConfig);
        flaws.addAll(architectureAnalyzer.analyze());

        int totalLoc = computeTotalLoc(model, metricContext);
        int effectiveLoc = computeEffectiveLoc(model, metricContext);
        QdiCalculator qdiCalculator = new QdiCalculator(qualityModel)
                .withDesignProperties(this::designPropertiesOf);
        QdiCalculator.QdiResult qdi = qdiCalculator.compute(flaws, totalLoc, effectiveLoc);

        Map<String, Map<String, Double>> metrics = collectMetrics(model, metricContext);
        AnalysisResult.PyramidMetrics pyramid = computePyramid(model, metricContext, totalLoc);

        return new AnalysisResult(model, flaws, qdi, metrics, pyramid, baseline,
                qualityModel, io.github.maijunsec.archanalyzer.core.trend.SnapshotComparison.none());
    }

    private List<String> designPropertiesOf(String flawId) {
        for (Rule rule : rules) {
            if (rule.id().equals(flawId)) {
                return rule.designProperties();
            }
        }
        return ARCHITECTURE_FLAW_PROPERTIES.getOrDefault(flawId, List.of());
    }

    private int computeTotalLoc(SystemModel model, MetricContext metricContext) {
        int total = 0;
        for (BehaviouralNode member : metricContext.allMembers()) {
            total += member.loc();
        }
        return total;
    }

    /**
     * The lines of code that carry code.
     *
     * <p>The line count of inFusion includes the comments and the blank
     * lines, and the effective line count does not. The quality index is
     * normalised by both of them, so both are counted here and the report
     * can say which one a figure belongs to.
     *
     * @param model         the analysed system
     * @param metricContext the metrics of the system
     * @return the number of the lines that carry code
     */
    private int computeEffectiveLoc(SystemModel model, MetricContext metricContext) {
        int total = 0;
        for (BehaviouralNode member : metricContext.allMembers()) {
            total += member.nloc();
        }
        return total;
    }

    private Map<String, Map<String, Double>> collectMetrics(SystemModel model, MetricContext metricContext) {
        Map<String, Map<String, Double>> out = new LinkedHashMap<>();
        for (MetricCalculator<?, ?> calculator : metricRegistry.calculators()) {
            for (ModelEntity entity : entitiesFor(model, calculator.scope())) {
                double value = metricContext.computeUnchecked(calculator, entity);
                if (!Double.isNaN(value)) {
                    out.computeIfAbsent(entity.fqn(), k -> new LinkedHashMap<>())
                       .put(calculator.id(), value);
                }
            }
        }
        return out;
    }

    private List<ModelEntity> entitiesFor(SystemModel model, MetricScope scope) {
        List<ModelEntity> entities = new ArrayList<>();
        switch (scope) {
            case TYPE -> entities.addAll(model.types());
            case METHOD -> {
                for (TypeNode type : model.types()) {
                    entities.addAll(type.members());
                }
                // The free functions belong to a package, not to a type, but
                // they are behavioural entities like the members are.
                for (PackageNode pkg : model.packages()) {
                    entities.addAll(pkg.members());
                }
            }
            case PACKAGE -> entities.addAll(model.packages());
            case SYSTEM -> entities.add(new io.github.maijunsec.archanalyzer.core.model.SystemEntity(model));
            default -> throw new IllegalStateException("unsupported scope " + scope);
        }
        return entities;
    }

    /**
     * Computes the metrics pyramid, the summary view that inFusion uses to place a
     * project against the industry ranges.
     */
    private AnalysisResult.PyramidMetrics computePyramid(SystemModel model,
                                                          MetricContext metricContext,
                                                          int totalLoc) {
        long packages = model.packages().size();
        long classes = model.types().size();

        long methods = 0;
        long cyclo = 0;
        long calls = 0;
        long fanOut = 0;
        for (BehaviouralNode member : metricContext.allMembers()) {
            methods++;
            cyclo += member.cyclomaticComplexity();
            calls += member.calledMethods().size();
            fanOut += member.calledTypes().size();
        }

        double avgWidth = 0;
        double avgHeight = 0;
        int counted = 0;
        for (PackageNode pkg : model.packages()) {
            if (pkg.directTypes().isEmpty()) {
                continue;
            }
            avgWidth += metricContext.value(new InheritanceMetrics.AvgNdd(), pkg);
            avgHeight += metricContext.value(new InheritanceMetrics.AvgHit(), pkg);
            counted++;
        }
        if (counted > 0) {
            avgWidth /= counted;
            avgHeight /= counted;
        }

        long freeFunctions = 0;
        for (PackageNode pkg : model.packages()) {
            freeFunctions += pkg.members().size();
        }

        return new AnalysisResult.PyramidMetrics(
                packages, classes, methods, freeFunctions, totalLoc, cyclo, calls, fanOut,
                classes == 0 ? 0 : (double) classes / Math.max(packages, 1),
                classes == 0 ? 0 : (double) methods / classes,
                methods == 0 ? 0 : (double) totalLoc / methods,
                totalLoc == 0 ? 0 : (double) cyclo / totalLoc,
                methods == 0 ? 0 : (double) calls / methods,
                methods == 0 ? 0 : (double) fanOut / methods,
                avgWidth, avgHeight);
    }
}
