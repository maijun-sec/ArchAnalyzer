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
import io.github.maijunsec.archanalyzer.core.detection.RuleDecision;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end analysis of a Python project.
 *
 * <p>The sample carries a god class, a data class, a method that is more
 * interested in somebody else's data than in its own, a body that is nested
 * four levels deep and a signature with seven parameters. The analysis has to
 * find all of them.
 */
class PythonAnalysisTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private AnalysisResult analyse() {
        PythonFrontend frontend = new PythonFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(SAMPLE)));
        return new Analyzer(frontend.defaultRules()).analyze(model);
    }

    @Test
    @DisplayName("the analysis finds the smells of the sample")
    void findsTheSmells() {
        AnalysisResult result = analyse();
        Set<String> kinds = result.flaws().stream()
                .map(FlawInstance::flawId).collect(Collectors.toSet());
        System.out.println("FLAWS " + result.flaws().size() + " " + kinds);
        for (FlawInstance flaw : result.flaws()) {
            System.out.println("  " + flaw.flawId() + " " + flaw.entityFqn()
                    + " " + flaw.severity() + " " + flaw.trace());
        }

        // At least three kinds of smell.
        assertTrue(kinds.size() >= 3, "found only " + kinds);
        assertTrue(kinds.containsAll(Set.of("GOD_CLASS", "DATA_CLASS", "FEATURE_ENVY",
                "DEEP_NESTING", "LONG_PARAMETER_LIST")), "found " + kinds);
    }

    @Test
    @DisplayName("the god class of the sample is reported with its numbers")
    void findsTheGodClass() {
        FlawInstance god = flaw("GOD_CLASS", "shop.OrderService");
        assertEquals("MEDIUM", god.severity().name());
        assertEquals(57.0, god.evidence().get("wmc"));
        assertEquals(0.0, god.evidence().get("tcc"));
        assertEquals(6.875, god.evidence().get("afd"));
        assertEquals(3, god.trace().size());
        assertTrue(god.advice().contains("mixin"), god.advice());
    }

    @Test
    @DisplayName("the data class of the sample is reported")
    void findsTheDataClass() {
        FlawInstance data = flaw("DATA_CLASS", "shop.Customer");
        assertEquals("LOW", data.severity().name());
        assertEquals(5.0, data.evidence().get("noa"));
        assertEquals(2.0, data.evidence().get("nom_nonacc"));
        assertEquals(2.0, data.evidence().get("wmc_sub"));
    }

    @Test
    @DisplayName("the method that envies the order is reported")
    void findsTheFeatureEnvy() {
        FlawInstance envy = flaw("FEATURE_ENVY", "shop.OrderService.register(2)");
        assertEquals(7.0, envy.evidence().get("atfd"));
        assertEquals(3.0, envy.evidence().get("fdp"));
        assertEquals(0.125, envy.evidence().get("laa"));
        assertEquals(3, envy.trace().size());
    }

    @Test
    @DisplayName("the deeply nested body is reported with the depth it reached")
    void findsTheDeepNesting() {
        FlawInstance deep = flaw("DEEP_NESTING", "shop.PriceCalculator.price_of(3)");
        assertEquals(4.0, deep.evidence().get("max_nesting"));
        assertEquals(1, deep.trace().size());

        RuleDecision decision = deep.trace().get(0);
        assertEquals("max_nesting >= 3.0", decision.condition());
        assertTrue(decision.passed());
        assertEquals("max_nesting=4", decision.actualValue());
        assertEquals("3", decision.threshold());
    }

    @Test
    @DisplayName("the long signature is reported with the number of parameters")
    void findsTheLongParameterList() {
        FlawInstance longList = flaw("LONG_PARAMETER_LIST", "billing.Invoice.__init__(7)");
        assertEquals(7.0, longList.evidence().get("nparam"));
        RuleDecision decision = longList.trace().get(0);
        assertEquals("nparam > 4.0", decision.condition());
        assertTrue(decision.passed());
        assertEquals("nparam=7", decision.actualValue());
        assertEquals("4", decision.threshold());
    }

    @Test
    @DisplayName("every finding explains itself")
    void everyFindingHasATrace() {
        AnalysisResult result = analyse();
        assertFalse(result.flaws().isEmpty());
        for (FlawInstance flaw : result.flaws()) {
            assertNotNull(flaw.advice(), flaw.flawId() + " has no advice");
            assertFalse(flaw.trace().isEmpty(), flaw.flawId() + " has no trace");
            for (RuleDecision decision : flaw.trace()) {
                assertNotNull(decision.condition());
                assertNotNull(decision.actualValue());
                assertNotNull(decision.threshold());
            }
        }
    }

    private FlawInstance flaw(String id, String entityFqn) {
        for (FlawInstance flaw : analyse().flaws()) {
            if (flaw.flawId().equals(id) && flaw.entityFqn().equals(entityFqn)) {
                return flaw;
            }
        }
        throw new AssertionError("no " + id + " was reported for " + entityFqn);
    }
}
