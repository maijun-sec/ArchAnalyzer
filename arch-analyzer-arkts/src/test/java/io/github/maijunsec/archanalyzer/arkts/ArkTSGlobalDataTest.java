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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.GlobalDataMetrics;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The accesses of the members of a type to the global variables of the
 * project.
 *
 * <p>A global variable belongs to no type: it stands at file scope in a
 * package. A type that reads the global variable of another package has a
 * dependency that no interface states, and that is the smell the rule set
 * of ArkTS reports.
 *
 * <p>The sample holds a global variable of a package and a reader of it in
 * another package, a global variable of the package of its own reader, and
 * two readers that do not read the global at all: one keeps the name of the
 * global for itself, because a local variable shadows a global, and the
 * other only mentions the name of the global in a comment and in a string.
 */
class ArkTSGlobalDataTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "globals");

    private static final String SERVICE = "app.Service";
    private static final String LOCAL = "app.Local";
    private static final String SHADOWED = "app.Shadowed";
    private static final String MENTIONED = "app.Mentioned";
    private static final String RENAMED = "app.Renamed";
    private static final String COUNTER = "state.counter";
    private static final String LEGACY = "state.legacy";
    private static final String LIMIT = "app.limit";

    private static SystemModel model;

    private static Set<String> flaws;

    /** The model of the sample, read once for the whole class. */
    private static synchronized SystemModel model() {
        if (model == null) {
            model = new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the global variables of the project are fields of their packages")
    void theGlobalsAreFieldsOfTheirPackages() {
        SystemModel model = model();

        // A global variable belongs to no type: it stands at file scope in
        // the package of its file.
        assertTrue(hasField(model, "state", COUNTER),
                "the model has no global variable " + COUNTER);
        assertTrue(hasField(model, "app", LIMIT),
                "the model has no global variable " + LIMIT);

        // The keyword of the language does not matter: a variable that
        // stands at file scope is a global variable, whatever it is written
        // with.
        assertTrue(hasField(model, "state", LEGACY),
                "the model has no global variable " + LEGACY);
    }

    @Test
    @DisplayName("a type that reads a global of another package is reported")
    void readsAGlobalOfAnotherPackage() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The edge says that the member reads the global.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                SERVICE + ".total(0)", COUNTER),
                "the model has no edge from the reader to the global");

        // The measures of the family GAGD are computed from the edges.
        TypeNode service = model.typeByFqn(SERVICE).orElseThrow();
        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(), service));
        assertEquals(1, context.value(new GlobalDataMetrics.CrossPackageGlobalAccesses(), service));
        assertEquals(1, context.value(new GlobalDataMetrics.GlobalAccesses(),
                service.memberByFqn(SERVICE + ".total(0)")));

        // And the rule fires for the type that reaches into the global state
        // of another package.
        assertTrue(flaws().contains("GLOBAL_DATA_ACCESS@" + SERVICE),
                "the access to the global data was not reported: " + flaws());
    }

    @Test
    @DisplayName("a global of the own package is read but not reported")
    void readsAGlobalOfTheOwnPackage() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The edge is there: the member does read the global.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                LOCAL + ".total(0)", LIMIT),
                "the model has no edge from the reader to the global");

        TypeNode local = model.typeByFqn(LOCAL).orElseThrow();
        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(), local));
        assertEquals(1, context.value(new GlobalDataMetrics.GlobalAccesses(),
                local.memberByFqn(LOCAL + ".total(0)")));

        // The global of the own package is not a dependency that no
        // interface states, so the rule stays quiet.
        assertEquals(0, context.value(new GlobalDataMetrics.CrossPackageGlobalAccesses(), local));
        assertFalse(flaws().contains("GLOBAL_DATA_ACCESS@" + LOCAL),
                "a global of the own package must not be reported: " + flaws());
    }

    @Test
    @DisplayName("a local variable that shadows a global is not an access")
    void aLocalVariableShadowsTheGlobal() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The name of the global stands in the body, but a local variable
        // of the member shadows it, so the member does not read the global.
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                SHADOWED + ".total(0)", COUNTER),
                "a local variable shadows the global");
        assertEquals(0, context.value(new GlobalDataMetrics.Gagd(),
                model.typeByFqn(SHADOWED).orElseThrow()));
        assertFalse(flaws().contains("GLOBAL_DATA_ACCESS@" + SHADOWED),
                "the reader of a shadowed name must not be reported: " + flaws());
    }

    @Test
    @DisplayName("a global that is imported under another name is read as well")
    void readsAGlobalUnderAnotherName() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The import binds the global under another name, and the name that
        // stands in the body is the one of the import.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                RENAMED + ".total(0)", LIMIT),
                "the model has no edge from the reader to the global");

        TypeNode renamed = model.typeByFqn(RENAMED).orElseThrow();
        assertEquals(1, context.value(new GlobalDataMetrics.Gagd(), renamed));
        assertEquals(1, context.value(new GlobalDataMetrics.GlobalAccesses(),
                renamed.memberByFqn(RENAMED + ".total(0)")));

        // The global is still the one of the own package.
        assertEquals(0, context.value(new GlobalDataMetrics.CrossPackageGlobalAccesses(), renamed));
        assertFalse(flaws().contains("GLOBAL_DATA_ACCESS@" + RENAMED),
                "a global of the own package must not be reported: " + flaws());
    }

    @Test
    @DisplayName("a name in a comment or in a literal is not an access")
    void aMentionIsNotAnAccess() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The name of the global stands in the body, but it stands in a
        // comment and in a string, and neither of them is a read of the
        // variable.
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                MENTIONED + ".label(0)", COUNTER),
                "a name in a comment and in a string is not an access");
        assertEquals(0, context.value(new GlobalDataMetrics.Gagd(),
                model.typeByFqn(MENTIONED).orElseThrow()));
        assertFalse(flaws().contains("GLOBAL_DATA_ACCESS@" + MENTIONED),
                "the reader of a mention must not be reported: " + flaws());
    }

    @Test
    @DisplayName("the accesses to the global data are counted as references")
    void countsTheReferences() {
        SystemModel model = model();

        // One reference for every edge that was recorded.
        long edges = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .count();
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).total());
        assertEquals(edges, model.referenceCounts(ReferenceKind.GLOBAL).resolved());

        // Every reference of that kind was found, so the model is complete.
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

    /** The findings of the sample, found once for the whole class. */
    private static synchronized Set<String> flaws() {
        if (flaws == null) {
            ArkTSFrontend frontend = new ArkTSFrontend();
            SystemModel parsed = frontend.parse(ParseRequest.ofSources(List.of(SAMPLE)));
            flaws = new Analyzer(frontend.defaultRules()).analyze(parsed).flaws().stream()
                    .map(flaw -> flaw.flawId() + "@" + flaw.entityFqn())
                    .collect(Collectors.toSet());
        }
        return flaws;
    }

    /** Whether the model holds a global variable of that name in a package. */
    private boolean hasField(SystemModel model, String packageFqn, String fqn) {
        return model.packageByFqn(packageFqn).orElseThrow().fields().stream()
                .anyMatch(field -> field.fqn().equals(fqn) && field.owner() == null);
    }

    /** Whether the model holds an edge of that kind. */
    private boolean hasRelation(SystemModel model, RelationKind kind,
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
