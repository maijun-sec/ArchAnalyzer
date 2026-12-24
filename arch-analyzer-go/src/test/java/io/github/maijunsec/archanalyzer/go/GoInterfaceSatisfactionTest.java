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

package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The implicit satisfaction of an interface.
 *
 * <p>Go has no implements keyword: the relation between a type and an
 * interface is a comparison of their method sets. A type that satisfies an
 * interface uses it, so the interface is not an abstraction that nobody
 * needed.
 */
class GoInterfaceSatisfactionTest {

    private static final Path IDIOMS = Path.of("src", "test", "resources", "idioms");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(IDIOMS)));
    }

    private AnalysisResult analyse() {
        GoFrontend frontend = new GoFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(IDIOMS)));
        return new Analyzer(frontend.defaultRules()).analyze(model);
    }

    @Test
    @DisplayName("a type that satisfies an interface is linked to it")
    void aSatisfiedInterfaceIsLinked() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "idioms.Hello", "idioms.Greeter"),
                "the relation between the type and the interface it satisfies is missing");
    }

    @Test
    @DisplayName("a type that satisfies an interface through another one is linked to it")
    void aPromotedSatisfactionIsLinked() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "idioms.Counter", "idioms.Tally"),
                "the relation between the counter and the tally is missing");
    }

    @Test
    @DisplayName("an interface that is satisfied is not reported as underutilized")
    void aSatisfiedInterfaceIsNotUnderutilized() {
        AnalysisResult result = analyse();
        assertNull(flaw(result, "UNDERUTILIZED_INTERFACE", "idioms.Greeter"),
                "the interface that the hello satisfies was reported as underutilized");
        assertNull(flaw(result, "UNDERUTILIZED_INTERFACE", "idioms.Tally"),
                "the interface that the counter satisfies was reported as underutilized");
    }

    @Test
    @DisplayName("the satisfaction is counted as a reference that was resolved")
    void theSatisfactionIsACountedReference() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.INHERIT).total() >= 3,
                "the satisfactions are not counted: "
                        + model.referenceCounts(ReferenceKind.INHERIT).total());
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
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
