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

package io.github.maijunsec.archanalyzer.core;

import io.github.maijunsec.archanalyzer.core.accuracy.AccuracyAudit;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CouplingMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.GlobalDataMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The accesses to the global data of a project.
 *
 * <p>A global variable belongs to no type: it stands at file scope in a
 * package. A type that reads the global state of another package has a
 * dependency that no interface states, and the measures of the family GAGD
 * say how much of it there is.
 */
class GlobalDataTest {

    private static final String STATE = "com.example.state";
    private static final String DATA = "com.example.data";
    private static final String APP = "com.example.app";
    private static final String TYPE = APP + ".Service";

    /**
     * A project with one global variable in the package {@code state} and a
     * type in the package {@code app} that reads it.
     */
    private SystemModel modelWithGlobalAccess() {
        SystemModel model = new SystemModel("global-data");
        model.declareAllReferenceKinds();

        PackageNode state = new PackageNode(STATE, "state",
                PackageNode.Kind.PACKAGE, null, "State.java", 1, 10);
        model.addPackage(state);
        StructuralNode global = new StructuralNode(STATE + ".counter", "counter", null, state,
                "State.java", 3, 3, true);
        state.addField(global);

        PackageNode app = new PackageNode(APP, "app",
                PackageNode.Kind.PACKAGE, null, "Service.java", 1, 20);
        model.addPackage(app);
        TypeNode type = new TypeNode(TYPE, "Service", TypeKind.CLASS, false, app,
                "Service.java", 1, 20);
        model.addType(type);
        BehaviouralNode member = new BehaviouralNode(TYPE + ".run(0)", "run", type, app,
                "Service.java", 5, 8, 1, 4, 3, false, false, true);
        type.addMember(member);

        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, member, global));
        model.countReference(ReferenceKind.GLOBAL, true);
        return model;
    }

    /** The same project, but the global belongs to the package of the type. */
    private SystemModel modelWithOwnPackageGlobal() {
        SystemModel model = new SystemModel("global-data");
        model.declareAllReferenceKinds();

        PackageNode app = new PackageNode(APP, "app",
                PackageNode.Kind.PACKAGE, null, "Service.java", 1, 20);
        model.addPackage(app);
        StructuralNode global = new StructuralNode(APP + ".counter", "counter", null, app,
                "Service.java", 3, 3, true);
        app.addField(global);

        TypeNode type = new TypeNode(TYPE, "Service", TypeKind.CLASS, false, app,
                "Service.java", 1, 20);
        model.addType(type);
        BehaviouralNode member = new BehaviouralNode(TYPE + ".run(0)", "run", type, app,
                "Service.java", 5, 8, 1, 4, 3, false, false, true);
        type.addMember(member);

        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, member, global));
        model.countReference(ReferenceKind.GLOBAL, true);
        return model;
    }

    /**
     * A project with two packages and a call that crosses them, and no
     * global variable at all: Java has no global data to speak of, so the
     * frontend looks for four kinds of reference and finds nothing of the
     * fifth.
     */
    private SystemModel modelWithoutGlobals() {
        SystemModel model = new SystemModel("no-globals");
        model.declareStandardReferenceKinds();

        PackageNode data = new PackageNode(DATA, "data",
                PackageNode.Kind.PACKAGE, null, "Store.java", 1, 10);
        model.addPackage(data);
        TypeNode store = new TypeNode(DATA + ".Store", "Store", TypeKind.CLASS, false, data,
                "Store.java", 1, 10);
        model.addType(store);
        BehaviouralNode load = new BehaviouralNode(DATA + ".Store.load(0)", "load", store, data,
                "Store.java", 3, 5, 1, 3, 3, false, false, true);
        store.addMember(load);

        PackageNode app = new PackageNode(APP, "app",
                PackageNode.Kind.PACKAGE, null, "Service.java", 1, 20);
        model.addPackage(app);
        TypeNode service = new TypeNode(APP + ".Service", "Service", TypeKind.CLASS, false, app,
                "Service.java", 1, 20);
        model.addType(service);
        BehaviouralNode run = new BehaviouralNode(APP + ".Service.run(0)", "run", service, app,
                "Service.java", 5, 8, 1, 4, 3, false, false, true);
        service.addMember(run);

        model.addRelation(new Relation(RelationKind.CALL, run, load));
        model.countReference(ReferenceKind.CALL, true);
        return model;
    }

    @Test
    @DisplayName("the measure counts the global variables a type reads")
    void theMeasureCountsTheGlobals() {
        SystemModel model = modelWithGlobalAccess();
        MetricContext context = new MetricContext(model);

        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(),
                model.typeByFqn(TYPE).orElseThrow()));
        assertEquals(1, context.value(new GlobalDataMetrics.GlobalAccesses(),
                model.typeByFqn(TYPE).orElseThrow().members().get(0)));
    }

    @Test
    @DisplayName("a global of the own package is not a cross package access")
    void aGlobalOfTheOwnPackageIsNotCrossPackage() {
        SystemModel model = modelWithOwnPackageGlobal();
        MetricContext context = new MetricContext(model);

        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(),
                model.typeByFqn(TYPE).orElseThrow()));
        assertEquals(0, context.value(new GlobalDataMetrics.CrossPackageGlobalAccesses(),
                model.typeByFqn(TYPE).orElseThrow()));
    }

    @Test
    @DisplayName("the coupling measures are not polluted by a global")
    void theCouplingMeasuresAreNotPolluted() {
        SystemModel model = modelWithGlobalAccess();
        MetricContext context = new MetricContext(model);
        BehaviouralNode member = model.typeByFqn(TYPE).orElseThrow().members().get(0);

        assertEquals(0, context.value(new CouplingMetrics.Fdp(), member),
                "a package must not be counted as if it were a type");
        assertEquals(0, context.value(new CouplingMetrics.Atfd(), member));
    }

    @Test
    @DisplayName("the rule is fired for the type that reads a global of another package")
    void theRuleIsFired() throws IOException {
        List<Rule> rules = RuleLoader.loadResource("/rules/global-data-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(modelWithGlobalAccess());

        assertTrue(result.flaws().stream()
                        .anyMatch(flaw -> flaw.flawId().equals("GLOBAL_DATA_ACCESS")),
                "the access to the global data was not reported: "
                        + result.flaws().stream().map(f -> f.flawId()).toList());
    }

    @Test
    @DisplayName("the rule stays quiet for a global of the own package")
    void theRuleStaysQuietForTheOwnPackage() throws IOException {
        List<Rule> rules = RuleLoader.loadResource("/rules/global-data-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(modelWithOwnPackageGlobal());

        assertTrue(result.flaws().stream()
                        .noneMatch(flaw -> flaw.flawId().equals("GLOBAL_DATA_ACCESS")),
                "a global of the own package must not be reported");
    }

    @Test
    @DisplayName("the contract carries the accesses to the global data")
    void theContractCarriesTheAccesses(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("model.json");
        ModelExporter.write(modelWithGlobalAccess(), file);

        SystemModel read = ModelImporter.read(file);
        MetricContext context = new MetricContext(read);

        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(),
                read.typeByFqn(TYPE).orElseThrow()));
    }

    @Test
    @DisplayName("the audit does not read a dependency the model does not have")
    void theAuditDoesNotReadAFalseDependency() {
        AccuracyAudit audit = AccuracyAudit.of(modelWithoutGlobals(), Analyzer.defaultMetrics());

        assertEquals("COMPLETE", audit.verdict().state(),
                "the audit reported a gap that is not there: " + audit.verdict().findings());
        AccuracyAudit.MetricAccuracy ce = audit.metricAccuracy().stream()
                .filter(m -> m.id().equals("CE"))
                .findFirst()
                .orElseThrow();
        assertTrue(ce.dependsOn().contains(ReferenceKind.CALL),
                "the coupling of the packages rests on the calls: " + ce.dependsOn());
        assertFalse(ce.dependsOn().contains(ReferenceKind.GLOBAL),
                "a project without global data cannot rest on it: " + ce.dependsOn());
        for (AccuracyAudit.MetricAccuracy metric : audit.metricAccuracy()) {
            assertTrue(metric.unmeasuredDependencies().isEmpty(),
                    metric.id() + " rests on " + metric.unmeasuredDependencies());
        }
    }

    @Test
    @DisplayName("the audit finds that the measures rest on the accesses to the global data")
    void theAuditFindsTheDependency() {
        MetricRegistry registry = Analyzer.defaultMetrics();
        AccuracyAudit audit = AccuracyAudit.of(modelWithGlobalAccess(), registry);

        AccuracyAudit.MetricAccuracy gagd = audit.metricAccuracy().stream()
                .filter(m -> m.id().equals("GAGD"))
                .findFirst()
                .orElseThrow();
        assertTrue(gagd.dependsOn().contains(ReferenceKind.GLOBAL),
                "the measure of the global accesses must be measured, not declared: "
                        + gagd.dependsOn());
        assertTrue(gagd.unmeasuredDependencies().isEmpty(),
                "the kind of the accesses to the global data was not measured: "
                        + gagd.unmeasuredDependencies());
    }
}
