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
import io.github.maijunsec.archanalyzer.core.detection.RuleDecision;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end analysis of a Go project.
 *
 * <p>The sample carries a god class, a data class, a method that is more
 * interested in somebody else's data than in its own, a body that is nested
 * three levels deep, a signature with five parameters, an interface that
 * nobody uses and an interface that only forwards another one. The analysis
 * has to find all of them.
 *
 * <p>The sample carries a clean package as well, and the analysis has to
 * leave it alone.
 */
class GoAnalysisTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");
    private static final Path CLEAN = Path.of("src", "test", "resources", "sample", "clean");

    private AnalysisResult analyse() {
        return analyse(SAMPLE);
    }

    private AnalysisResult analyse(Path path) {
        GoFrontend frontend = new GoFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(path)));
        return new Analyzer(frontend.defaultRules()).analyze(model);
    }

    @Test
    @DisplayName("the analysis finds the smells of the sample")
    void findsTheSmells() {
        AnalysisResult result = analyse();
        Set<String> kinds = result.flaws().stream()
                .map(FlawInstance::flawId).collect(Collectors.toSet());
        assertTrue(kinds.containsAll(Set.of("GOD_CLASS", "DATA_CLASS", "FEATURE_ENVY",
                "DEEP_NESTING", "LONG_PARAMETER_LIST", "UNDERUTILIZED_INTERFACE",
                "TRADITION_BREAKER", "DISTORTED_HIERARCHY", "UTILITY_CLASS")),
                "found " + kinds);
    }

    @Test
    @DisplayName("the god class of the sample is reported with its numbers")
    void findsTheGodClass() {
        FlawInstance god = flaw("GOD_CLASS", "shop.ShopEngine");
        assertEquals("MEDIUM", god.severity().name());
        assertEquals(51.0, god.evidence().get("wmc"));
        assertEquals(0.047619047619047616, god.evidence().get("tcc"));
        assertEquals(6.142857142857143, god.evidence().get("afd"));
        assertEquals(3, god.trace().size());
        assertTrue(god.advice().contains("composition"), god.advice());
    }

    @Test
    @DisplayName("the data class of the sample is reported")
    void findsTheDataClass() {
        FlawInstance data = flaw("DATA_CLASS", "billing.Invoice");
        assertEquals("LOW", data.severity().name());
        assertEquals(5.0, data.evidence().get("noa"));
        assertEquals(0.0, data.evidence().get("nom_nonacc"));
        assertEquals(0.0, data.evidence().get("wmc_sub"));
    }

    @Test
    @DisplayName("the method that envies the customer is reported")
    void findsTheFeatureEnvy() {
        FlawInstance envy = flaw("FEATURE_ENVY", "shop.ShopEngine.AuditOrder(3)");
        assertEquals("MEDIUM", envy.severity().name());
        assertEquals(20.0, envy.evidence().get("atfd"));
        assertEquals(4.0, envy.evidence().get("fdp"));
        assertEquals(0.0, envy.evidence().get("laa"));
        assertEquals(3, envy.trace().size());
    }

    @Test
    @DisplayName("the deeply nested body is reported with the depth it reached")
    void findsTheDeepNesting() {
        FlawInstance deep = flaw("DEEP_NESTING", "shop.Reconciler.Compare(0)");
        assertEquals("MEDIUM", deep.severity().name());
        assertEquals(3.0, deep.evidence().get("max_nesting"));

        RuleDecision decision = deep.trace().get(0);
        assertEquals("max_nesting >= 3.0", decision.condition());
        assertTrue(decision.passed());
        assertEquals("max_nesting=3", decision.actualValue());
        assertEquals("3", decision.threshold());
    }

    @Test
    @DisplayName("the long signature is reported with the number of parameters")
    void findsTheLongParameterList() {
        FlawInstance longList = flaw("LONG_PARAMETER_LIST", "shop.ShopEngine.Quote(5)");
        assertEquals("LOW", longList.severity().name());
        assertEquals(5.0, longList.evidence().get("nparam"));
        RuleDecision decision = longList.trace().get(0);
        assertEquals("nparam > 4.0", decision.condition());
        assertTrue(decision.passed());
    }

    @Test
    @DisplayName("the interface nobody uses is reported")
    void findsTheUnderutilizedInterface() {
        FlawInstance unused = flaw("UNDERUTILIZED_INTERFACE", "shop.Audit");
        assertEquals("LOW", unused.severity().name());
        assertEquals(0.0, unused.evidence().get("fanin"));
        assertEquals(1.0, unused.evidence().get("nom"));
        assertEquals(1.0, unused.evidence().get("is_interface"));
    }

    @Test
    @DisplayName("the interface that only forwards another one is reported")
    void findsTheTraditionBreaker() {
        FlawInstance breaker = flaw("TRADITION_BREAKER", "shop.Legacy");
        assertEquals("LOW", breaker.severity().name());
        assertEquals(1.0, breaker.evidence().get("noi"));
        assertEquals(0.0, breaker.evidence().get("nnew"));
    }

    @Test
    @DisplayName("the deep hierarchy of interfaces is reported")
    void findsTheDistortedHierarchy() {
        FlawInstance distorted = flaw("DISTORTED_HIERARCHY", "shop.FullReader");
        assertEquals("MEDIUM", distorted.severity().name());
        assertEquals(3.0, distorted.evidence().get("dit"));
    }

    @Test
    @DisplayName("the type that carries no state is reported")
    void findsTheUtilityClass() {
        FlawInstance utility = flaw("UTILITY_CLASS", "shop.Formatter");
        assertEquals("LOW", utility.severity().name());
        assertEquals(3.0, utility.evidence().get("nom"));
        assertEquals(0.0, utility.evidence().get("noa"));
    }

    @Test
    @DisplayName("the code that was copied from one type to another is reported")
    void findsTheDuplicatedCode() {
        FlawInstance duplicated = flaw("DUPLICATED_CODE", "shop.Reconciler");
        assertEquals("MEDIUM", duplicated.severity().name());
        assertEquals(10.0, duplicated.evidence().get("dup_lines"));
    }

    @Test
    @DisplayName("the clean package of the sample is not reported")
    void theCleanPackageIsNotReported() {
        AnalysisResult result = analyse(CLEAN);
        assertTrue(result.flaws().isEmpty(),
                "the clean package was reported: "
                        + result.flaws().stream().map(FlawInstance::flawId).toList());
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

    @Test
    @DisplayName("every rule of the set is asked, and the hits are counted")
    void everyRuleIsAsked() {
        AnalysisResult result = analyse();
        TreeMap<String, Integer> hits = new TreeMap<>();
        for (FlawInstance flaw : result.flaws()) {
            hits.merge(flaw.flawId(), 1, Integer::sum);
        }
        // The rules that the sample does not trigger are asked as well: a
        // rule that is never evaluated would look like a rule that never
        // fires.
        // The criterion of the intensive coupling counts the external calls
        // of the method now, and the method of the sample that the old
        // criterion reported reads twelve attributes of another type and calls
        // no external method at all - so the sample has one finding less.
        // The rule of the exposed state asks for a type that hands out every
        // one of its attributes and keeps no behaviour; four types of the
        // sample are of that kind (Invoice, Order, Quote and AuditReport),
        // so the sample has four findings more.
        assertEquals(29, result.flaws().size(), "the hits of the sample: " + hits);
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
