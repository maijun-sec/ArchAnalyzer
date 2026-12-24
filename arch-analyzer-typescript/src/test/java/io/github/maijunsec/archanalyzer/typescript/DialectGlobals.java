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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The checks that every dialect of the family has to pass for the accesses
 * to the global variables.
 *
 * <p>A global variable belongs to no type: it stands at the file scope of a
 * package. The frontend says which variables are globals and who reads
 * them, and the measures of the core are computed from that. The sample
 * carries a variable of the file scope in every package, a type that reads
 * the variable of another package and a type that reads the variable of its
 * own one.
 */
final class DialectGlobals {

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private DialectGlobals() {
    }

    /**
     * The variables of the file scope are the fields of the packages, and
     * they belong to no type.
     */
    static void assertTheGlobalsArePackageFields(SystemModel model) {
        StructuralNode counter = field(model, "state", "sharedCounter");
        assertNull(counter.owner(), "a global belongs to no type");
        assertEquals("state.sharedCounter", counter.fqn());
        assertEquals("state", counter.owningPackage().fqn());

        // The variable that is read under another name is a global as well.
        assertNull(field(model, "state", "sharedTotal").owner());
        assertNull(field(model, "local", "localCounter").owner());
        assertNull(field(model, "local", "localTotal").owner());
    }

    /**
     * The members that read a global variable are bound to it by an edge of
     * its own kind.
     */
    static void assertTheEdgesAreDrawn(SystemModel model) {
        assertTrue(hasEdge(model, "reader.Reader.read(0)", "state.sharedCounter"),
                "the member of the other package reads the global");
        assertTrue(hasEdge(model, "reader.readShared(0)", "state.sharedCounter"),
                "the function of the file reads the global");
        assertTrue(hasEdge(model, "local.Local.read(0)", "local.localCounter"),
                "the member reads the global of its own package");
        assertTrue(hasEdge(model, "local.Renamed.read(0)", "local.localTotal"),
                "the global that is imported under another name is read as well");

        // A local variable hides the global one, so the body that declares
        // it reaches no global at all.
        assertEquals(List.of(), edges(model, "reader.Reader.shadowed(0)"),
                "the local variable hides the global one");
    }

    /**
     * The measures of the accesses to the global data.
     */
    static void assertTheMeasuresAreComputed(SystemModel model) {
        MetricContext context = new MetricContext(model);

        // The type that reads the global of another package.
        TypeNode reader = model.typeByFqn("reader.Reader").orElseThrow();
        assertEquals(1.0, measure(context, "GAGD", reader));
        assertEquals(1.0, measure(context, "CROSS_PACKAGE_GLOBAL_ACCESSES", reader));
        assertEquals(1.0, measure(context, "GLOBAL_ACCESSES", member(model, "reader.Reader.read(0)")));

        // The type that reads the global of its own package.
        TypeNode local = model.typeByFqn("local.Local").orElseThrow();
        assertEquals(1.0, measure(context, "GAGD", local));
        assertEquals(0.0, measure(context, "CROSS_PACKAGE_GLOBAL_ACCESSES", local));
        assertEquals(1.0, measure(context, "GLOBAL_ACCESSES", member(model, "local.Local.read(0)")));

        // The type that reads the global of its own package under another
        // name.
        TypeNode renamed = model.typeByFqn("local.Renamed").orElseThrow();
        assertEquals(1.0, measure(context, "GAGD", renamed));
        assertEquals(0.0, measure(context, "CROSS_PACKAGE_GLOBAL_ACCESSES", renamed));
        assertEquals(1.0, measure(context, "GLOBAL_ACCESSES", member(model, "local.Renamed.read(0)")));

        // The member whose local variable hides the global one reaches none.
        assertEquals(0.0, measure(context, "GLOBAL_ACCESSES",
                member(model, "reader.Reader.shadowed(0)")));
    }

    /**
     * The accesses are counted as the references they are, and the model
     * stays complete.
     */
    static void assertTheReferencesAreCounted(SystemModel model) {
        long edges = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .count();
        assertEquals(4, edges, "the edges of the globals");

        SystemModel.ReferenceCounts counts = model.referenceCounts(ReferenceKind.GLOBAL);
        assertEquals(edges, counts.total(), "the references of the globals");
        assertEquals(edges, counts.resolved(), "the references that were found");
        assertEquals(0, counts.unresolved(), "the references that were not found");

        // Every reference that was looked for was found.
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
        assertEquals(0, model.unresolvedReferences());
    }

    /**
     * The criterion of the global data access fires for the type that reads
     * the global of another package, and for no other type.
     */
    static void assertTheRuleFires(SystemModel model, List<Rule> rules) {
        AnalysisResult result = new Analyzer(rules).analyze(model);
        Set<String> reported = result.flaws().stream()
                .filter(flaw -> flaw.flawId().equals("GLOBAL_DATA_ACCESS"))
                .map(FlawInstance::entityFqn)
                .collect(Collectors.toSet());
        assertEquals(Set.of("reader.Reader"), reported, "the global data access was reported");
    }

    /**
     * The edges of the globals survive the trip through the language-neutral
     * form of the core.
     */
    static void assertTheEdgesSurvive(SystemModel original) {
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));
        for (Relation relation : original.relations()) {
            if (relation.kind() != RelationKind.GLOBAL_ACCESS) {
                continue;
            }
            assertTrue(hasEdge(reloaded, relation.source().fqn(), relation.target().fqn()),
                    "the edge " + relation.source().fqn() + " -> " + relation.target().fqn()
                            + " was lost on the way");
        }
        assertEquals(original.referenceCounts(ReferenceKind.GLOBAL).total(),
                reloaded.referenceCounts(ReferenceKind.GLOBAL).total(),
                "the references of the globals were lost on the way");
    }

    // ---- the helpers ---------------------------------------------------------

    /** The global variable of a package. */
    private static StructuralNode field(SystemModel model, String packageFqn, String name) {
        PackageNode pkg = model.packageByFqn(packageFqn).orElseThrow();
        return pkg.fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the package " + packageFqn + " holds no variable " + name));
    }

    /** The member of the model, be it a member of a type or of a package. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode member = type.memberByFqn(fqn);
            if (member != null) {
                return member;
            }
        }
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    /** The globals a member reaches. */
    private static List<String> edges(SystemModel model, String memberFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .filter(relation -> relation.source().fqn().equals(memberFqn))
                .map(relation -> relation.target().fqn())
                .toList();
    }

    /** Whether the member reaches the global. */
    private static boolean hasEdge(SystemModel model, String memberFqn, String globalFqn) {
        return edges(model, memberFqn).contains(globalFqn);
    }

    /** The value of one of the measures of the model. */
    private static double measure(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.doubleValue() : Double.NaN;
    }
}
