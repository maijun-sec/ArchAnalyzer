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

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The global variables of a project and the members that read them.
 *
 * <p>A global variable belongs to no type: it stands at file scope in a
 * package. The sample carries three of them: one in the root of the project,
 * one in the package of the configuration and one in the package of the shop.
 * A member of the shop reads the one of the configuration, a member of the
 * shop reads the one of its own package, and a function of the root reads
 * the one of the root.
 *
 * <p>The three cases have to be told apart, because the measures and the rule
 * of the global data access are about the first one: a type that reaches
 * into the global state of another package has a dependency that no
 * interface states.
 */
class PythonGlobalAccessTest {

    /** The sample: a project with global variables in three packages. */
    private static final Path GLOBALS = Path.of("src", "test", "resources", "globals");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(GLOBALS)));
    }

    private AnalysisResult analyse() {
        PythonFrontend frontend = new PythonFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(GLOBALS)));
        return new Analyzer(frontend.defaultRules()).analyze(model);
    }

    @Test
    @DisplayName("the variables of the modules are fields of their package")
    void theVariablesOfTheModulesAreFieldsOfTheirPackage() {
        SystemModel model = model();

        PackageNode config = model.packageByFqn("config").orElseThrow();
        assertEquals(List.of("LIMIT"), names(config));
        StructuralNode limit = config.fields().get(0);
        assertEquals("config.limits::LIMIT", limit.fqn());
        assertNull(limit.owner(), "a global variable belongs to no type");
        assertEquals(config, limit.owningPackage());
        assertTrue(limit.isStatic());

        PackageNode shop = model.packageByFqn("shop").orElseThrow();
        assertEquals(List.of("BUDGET"), names(shop));

        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals(List.of("RETRIES"), names(root));
    }

    @Test
    @DisplayName("a member that reads a global of another package is recorded")
    void aMemberThatReadsAGlobalOfAnotherPackageIsRecorded() {
        SystemModel model = model();
        assertTrue(hasRelation(model, "shop.Order.check(0)", "config.limits::LIMIT"),
                "the edge of the global of another package is missing");

        MetricContext context = new MetricContext(model);
        TypeNode order = model.typeByFqn("shop.Order").orElseThrow();
        assertEquals(1, measure(context, "GAGD", order));
        assertEquals(1, measure(context, "CROSS_PACKAGE_GLOBAL_ACCESSES", order));
        assertEquals(1, measure(context, "GLOBAL_ACCESSES",
                order.memberByFqn("shop.Order.check(0)")));
    }

    @Test
    @DisplayName("a member that reads a global of its own package is recorded")
    void aMemberThatReadsAGlobalOfItsOwnPackageIsRecorded() {
        SystemModel model = model();
        assertTrue(hasRelation(model, "shop.Budget.remaining(0)", "shop.orders::BUDGET"),
                "the edge of the global of the own package is missing");

        MetricContext context = new MetricContext(model);
        TypeNode budget = model.typeByFqn("shop.Budget").orElseThrow();
        assertEquals(1, measure(context, "GAGD", budget));
        assertEquals(0, measure(context, "CROSS_PACKAGE_GLOBAL_ACCESSES", budget));
        assertEquals(1, measure(context, "GLOBAL_ACCESSES",
                budget.memberByFqn("shop.Budget.remaining(0)")));
    }

    @Test
    @DisplayName("a local variable hides the global of the same name")
    void aLocalVariableHidesTheGlobal() {
        SystemModel model = model();
        assertFalse(hasRelation(model, "shop.Order.with_limit(1)", "config.LIMIT"),
                "the global was counted although a local variable hides it");

        MetricContext context = new MetricContext(model);
        BehaviouralNode member = model.typeByFqn("shop.Order").orElseThrow()
                .memberByFqn("shop.Order.with_limit(1)");
        assertEquals(0, measure(context, "GLOBAL_ACCESSES", member));
    }

    @Test
    @DisplayName("the references of the new kind are the edges that were recorded")
    void theReferencesAreTheEdges() {
        SystemModel model = model();
        int edges = (int) model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .collect(Collectors.toList()).size();
        assertEquals(3, edges);
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).total());
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).unresolved());

        // The model is complete: every reference it looked for was found.
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    @Test
    @DisplayName("the rule of the global data access fires for the type that reads another package")
    void theRuleFiresForTheTypeThatReadsAnotherPackage() {
        AnalysisResult result = analyse();

        FlawInstance flaw = flaw(result, "GLOBAL_DATA_ACCESS", "shop.Order");
        assertNotNull(flaw, "the rule did not fire for the type that reads another package");
        assertEquals("MEDIUM", flaw.severity().name());
        assertEquals(1.0, flaw.evidence().get("cross_package_global_accesses"));
        assertFalse(flaw.trace().isEmpty());

        assertNull(flaw(result, "GLOBAL_DATA_ACCESS", "shop.Budget"),
                "the rule fired for a type that reads the global of its own package");
    }

    // ---- helpers -------------------------------------------------------------

    private static List<String> names(PackageNode pkg) {
        return pkg.fields().stream().map(StructuralNode::simpleName).toList();
    }

    private static boolean hasRelation(SystemModel model, String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.GLOBAL_ACCESS
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** The value of a measure of the model. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private int measure(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.intValue() : -1;
    }

    /** The finding of a rule for an entity, or null when there is none. */
    private static FlawInstance flaw(AnalysisResult result, String id, String entityFqn) {
        for (FlawInstance flaw : result.flaws()) {
            if (flaw.flawId().equals(id) && flaw.entityFqn().equals(entityFqn)) {
                return flaw;
            }
        }
        return null;
    }
}
