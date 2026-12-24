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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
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
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the accesses to the global variables.
 *
 * <p>A global variable is one that belongs to no type: it stands at file
 * scope in a package. The sample of this test carries the three cases that
 * matter: a type that reads the global of another package, a type that reads
 * the global of its own package, and a type whose local variable hides the
 * global that has the same name.
 */
class KotlinGlobalAccessTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "globals");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    /** The result of the analysis of the sample. */
    private static AnalysisResult result;

    /** The measures of the core. */
    private final MetricRegistry registry = Analyzer.defaultMetrics();

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    private static synchronized AnalysisResult analyse() {
        if (result == null) {
            KotlinFrontend frontend = new KotlinFrontend();
            result = new Analyzer(frontend.defaultRules()).analyze(model());
        }
        return result;
    }

    @Test
    @DisplayName("the top level properties are the globals of their package")
    void buildsTheGlobals() {
        SystemModel model = model();

        // A global belongs to no type: it belongs to its package.
        StructuralNode global = model.packageByFqn("settings").orElseThrow().fields().get(0);
        assertEquals("settings.environmentName", global.fqn());
        assertEquals("environmentName", global.simpleName());
        assertNull(global.owner());
        assertEquals("settings", global.owningPackage().fqn());
        assertTrue(global.isStatic());

        // The other packages carry their own globals.
        assertEquals(List.of("local.localName"),
                model.packageByFqn("local").orElseThrow().fields().stream()
                        .map(StructuralNode::fqn).toList());
        assertTrue(model.packageByFqn("reader").orElseThrow().fields().isEmpty());
    }

    @Test
    @DisplayName("a member that reads the global of another package is reported")
    void readsTheGlobalOfAnotherPackage() {
        SystemModel model = model();

        // The edge goes from the member to the global it reads.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                "reader.Reader.read(0)", "settings.environmentName"));

        // The measures of the global data.
        assertEquals(1.0, measure("GAGD", model.typeByFqn("reader.Reader").orElseThrow()));
        assertEquals(1.0, measure("CROSS_PACKAGE_GLOBAL_ACCESSES",
                model.typeByFqn("reader.Reader").orElseThrow()));
        assertEquals(1.0, measure("GLOBAL_ACCESSES",
                model.typeByFqn("reader.Reader").orElseThrow()
                        .memberByFqn("reader.Reader.read(0)")));

        // The rule of the smell fires for that type, and for the other types
        // that reach into the global state of another package.
        assertEquals(Set.of("reader.Reader", "accessors.WithGetter", "accessors.WithInit"),
                entitiesOf("GLOBAL_DATA_ACCESS"));
    }

    @Test
    @DisplayName("the accessor of a property is a member that reads the global")
    void theAccessorReadsTheGlobal() {
        SystemModel model = model();

        // The accessor is a member of the class, and it reads the global.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                "accessors.WithGetter.getName(0)", "settings.environmentName"));
        assertEquals(1.0, measure("GAGD", model.typeByFqn("accessors.WithGetter").orElseThrow()));
        assertEquals(1.0, measure("CROSS_PACKAGE_GLOBAL_ACCESSES",
                model.typeByFqn("accessors.WithGetter").orElseThrow()));
        assertEquals(1.0, measure("GLOBAL_ACCESSES",
                model.typeByFqn("accessors.WithGetter").orElseThrow()
                        .memberByFqn("accessors.WithGetter.getName(0)")));
    }

    @Test
    @DisplayName("the initialiser block of a class is the body of its constructor")
    void theConstructorReadsTheGlobal() {
        SystemModel model = model();

        // The initialiser block is the body of the constructor.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                "accessors.WithInit.WithInit(0)", "settings.environmentName"));
        assertEquals(1.0, measure("GAGD", model.typeByFqn("accessors.WithInit").orElseThrow()));
        assertEquals(1.0, measure("CROSS_PACKAGE_GLOBAL_ACCESSES",
                model.typeByFqn("accessors.WithInit").orElseThrow()));
        assertEquals(1.0, measure("GLOBAL_ACCESSES",
                model.typeByFqn("accessors.WithInit").orElseThrow()
                        .memberByFqn("accessors.WithInit.WithInit(0)")));
    }

    @Test
    @DisplayName("a member that reads the global of its own package is not reported")
    void readsTheGlobalOfItsOwnPackage() {
        SystemModel model = model();

        // The edge is there: the member does read the global.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                "local.LocalReader.read(0)", "local.localName"));

        // The type depends on the global state of the system.
        assertEquals(1.0, measure("GAGD", model.typeByFqn("local.LocalReader").orElseThrow()));
        assertEquals(1.0, measure("GLOBAL_ACCESSES",
                model.typeByFqn("local.LocalReader").orElseThrow()
                        .memberByFqn("local.LocalReader.read(0)")));

        // But it does not reach into the global state of another package, so
        // the rule of the smell does not fire.
        assertEquals(0.0, measure("CROSS_PACKAGE_GLOBAL_ACCESSES",
                model.typeByFqn("local.LocalReader").orElseThrow()));
        assertFalse(entitiesOf("GLOBAL_DATA_ACCESS").contains("local.LocalReader"));
    }

    @Test
    @DisplayName("a local variable hides the global that has the same name")
    void theLocalVariableHidesTheGlobal() {
        SystemModel model = model();

        // The body reads the local variable, not the global.
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                "reader.Shadowed.read(0)", "settings.environmentName"));
        assertEquals(0.0, measure("GAGD", model.typeByFqn("reader.Shadowed").orElseThrow()));
        assertEquals(0.0, measure("CROSS_PACKAGE_GLOBAL_ACCESSES",
                model.typeByFqn("reader.Shadowed").orElseThrow()));
        assertEquals(0.0, measure("GLOBAL_ACCESSES",
                model.typeByFqn("reader.Shadowed").orElseThrow()
                        .memberByFqn("reader.Shadowed.read(0)")));
        assertFalse(entitiesOf("GLOBAL_DATA_ACCESS").contains("reader.Shadowed"));
    }

    @Test
    @DisplayName("the references of the new kind are the edges that were written")
    void countsTheGlobalReferences() {
        SystemModel model = model();
        int edges = (int) model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .count();

        // Four edges: one that crosses a package, one that does not, and the
        // two that the accessor and the constructor of a class make.
        assertEquals(4, edges);

        // Every one of them was found, so the model stays complete.
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).total());
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).unresolved());
        assertEquals(1.0, model.resolutionRatio(ReferenceKind.GLOBAL), 1e-9);
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    @Test
    @DisplayName("the edge survives the trip through the language-neutral form")
    void theEdgeSurvivesTheRoundTrip() {
        SystemModel original = model();
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        assertEquals(original.relations().size(), reloaded.relations().size());
        assertTrue(hasRelation(reloaded, RelationKind.GLOBAL_ACCESS,
                "reader.Reader.read(0)", "settings.environmentName"));
        assertTrue(hasRelation(reloaded, RelationKind.GLOBAL_ACCESS,
                "local.LocalReader.read(0)", "local.localName"));

        // The measure of the global data is the same after the trip.
        assertEquals(1.0, measure(reloaded, "CROSS_PACKAGE_GLOBAL_ACCESSES",
                reloaded.typeByFqn("reader.Reader").orElseThrow()));
        assertEquals(1.0, measure(reloaded, "GLOBAL_ACCESSES",
                reloaded.typeByFqn("reader.Reader").orElseThrow()
                        .memberByFqn("reader.Reader.read(0)")));
    }

    // ---- helpers -------------------------------------------------------------

    /** The value of one of the measures of the core. */
    private double measure(String metricId, ModelEntity entity) {
        return measure(model(), metricId, entity);
    }

    /**
     * The value of one of the measures of the core.
     *
     * @param model    the model the entity belongs to
     * @param metricId the id of the measure
     * @param entity   the entity the measure is computed for
     */
    private double measure(SystemModel model, String metricId, ModelEntity entity) {
        MetricContext context = new MetricContext(model);
        MetricCalculator<?, ?> calculator = registry.find(metricId, entity);
        assertNotNull(calculator, "no measure " + metricId);
        return context.computeUnchecked(calculator, entity);
    }

    /** The types that a rule reported. */
    private Set<String> entitiesOf(String flawId) {
        return analyse().flaws().stream()
                .filter(flaw -> flaw.flawId().equals(flawId))
                .map(FlawInstance::entityFqn)
                .collect(Collectors.toSet());
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
