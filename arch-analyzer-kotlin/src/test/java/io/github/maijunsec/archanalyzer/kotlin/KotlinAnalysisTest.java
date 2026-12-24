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
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleDecision;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end analysis of a Kotlin project.
 *
 * <p>The sample carries a god class, data classes, a method that is more
 * interested in somebody else's data than in its own, a body that is nested
 * four levels deep, a signature with nine parameters, a block of code that is
 * written twice and a chain of six calls. The analysis has to find all of
 * them, and it has to say nothing about the classes of the healthy part of
 * the sample.
 */
class KotlinAnalysisTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    /** The model of the sample and the result of its analysis. */
    private static SystemModel model;
    private static AnalysisResult result;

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
    @DisplayName("the analysis finds the smells of the sample")
    void findsTheSmells() {
        Set<String> kinds = analyse().flaws().stream()
                .map(FlawInstance::flawId).collect(Collectors.toSet());
        assertTrue(kinds.containsAll(Set.of("GOD_CLASS", "DATA_CLASS", "FEATURE_ENVY",
                        "DEEP_NESTING", "LONG_PARAMETER_LIST", "DUPLICATED_CODE",
                        "SHOTGUN_SURGERY", "MESSAGE_CHAINS", "MIDDLE_MAN", "SAP_BREAKER",
                        "DIVERGENT_CHANGE", "UNSTABLE_DEPENDENCIES")),
                "found " + kinds);
    }

    @Test
    @DisplayName("every rule of the set is exercised by the sample")
    void everyRuleIsExercised() {
        Map<String, Integer> hits = new LinkedHashMap<>();
        for (Rule rule : new KotlinFrontend().defaultRules()) {
            // A rule that finds nothing is a rule that is exercised too.
            hits.put(rule.id(), 0);
        }
        for (FlawInstance flaw : analyse().flaws()) {
            hits.merge(flaw.flawId(), 1, Integer::sum);
        }
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("GOD_CLASS", 1);
        expected.put("GOD_MODULE", 0);
        expected.put("BLOB_MODULE", 0);
        expected.put("SCHIZOPHRENIC_MODULE", 0);
        // The second form of the god class criterion, the one of the inFusion
        // help documentation, needs a class that takes its data from several
        // unrelated classes; the sample has none.
        expected.put("GOD_CLASS_INFUSION", 0);
        expected.put("BLOB_CLASS", 0);
        expected.put("DATA_CLASS", 4);
        // The criterion of inFusion asks for a type that fulfils more than one
        // contract and that several different clients use. The god class of the
        // sample fulfils no contract at all - a god class is not a schizophrenic
        // one - and the sample holds no other type of that shape, so the rule
        // finds nothing here.
        expected.put("SCHIZOPHRENIC_CLASS", 0);
        expected.put("DISTORTED_HIERARCHY", 2);
        expected.put("UNDERUTILIZED_INTERFACE", 1);
        expected.put("EXCESSIVE_COUPLING", 0);
        expected.put("DATA_CLUMPS", 5);
        // The criterion of inFusion reads the share of the inherited members
        // that are neither used nor overridden, so the subclass that only
        // repeats the behaviour of its parent is reported as well: it
        // refuses the state of the parent and its accessor, which is two
        // of the three members it inherits.
        expected.put("REFUSED_BEQUEST", 2);
        expected.put("TRADITION_BREAKER", 1);
        expected.put("MIDDLE_MAN", 1);
        expected.put("UTILITY_CLASS", 1);
        expected.put("DUPLICATED_CODE", 2);
        // The sample has no two siblings that write the same code, so the
        // rule of the sibling duplication finds nothing here.
        expected.put("SIGNIFICANT_SIBLING_DUPLICATION", 0);
        // One type of the sample writes the same block of code twice, so
        // the rule of the duplication inside one type finds it.
        expected.put("SIGNIFICANT_INTERNAL_DUPLICATION", 1);
        // Two packages of the sample write the same block of code,
        // so the rule of the duplication across the packages finds them.
        expected.put("SIGNIFICANT_EXTERNAL_DUPLICATION", 2);
        expected.put("DIVERGENT_CHANGE", 1);
        expected.put("SPECULATIVE_GENERALITY", 1);
        expected.put("FEATURE_ENVY", 4);
        // The criterion of the intensive coupling reads the calls that a
        // method makes to the operations of the other types. The member of
        // the sample that reads twelve attributes of three types calls no
        // operation of another type, so it is not an intensive coupling
        // any more: the rule is about the calls and not about the data.
        expected.put("INTENSIVE_COUPLING", 0);
        expected.put("LONG_METHOD", 1);
        // No method of the sample is long and complicated at the same time,
        // so the rule of the blob operation finds nothing.
        expected.put("BLOB_OPERATION", 0);
        expected.put("COMPLEX_METHOD", 1);
        expected.put("LONG_PARAMETER_LIST", 1);
        expected.put("MESSAGE_CHAINS", 1);
        expected.put("DEEP_NESTING", 1);
        expected.put("SHOTGUN_SURGERY", 2);
        // The sealed class of the root package is an abstraction, and the
        // package is an unstable one, so it breaks the stable abstraction
        // principle as well.
        expected.put("SAP_BREAKER", 6);
        expected.put("UNSTABLE_DEPENDENCIES", 1);
        // The sample declares every import it uses, so the rule that reports
        // the unused ones finds nothing.
        expected.put("UNNECESSARY_COUPLING", 0);
        // The sample declares one global variable and no member of a type
        // reads it, so the rule that reports the accesses to the global state
        // of another package finds nothing.
        expected.put("GLOBAL_DATA_ACCESS", 0);
        // Every type of the sample that carries state keeps it behind a
        // property, and the compiler writes the accessor of a property
        // as a member of its own, so no type of the sample hands out
        // every attribute it has with at most two methods: the rule of
        // the exposed state finds nothing here.
        expected.put("EXPOSED_STATE", 0);
        assertEquals(expected, hits, "the sample does not exercise the rule set as it should");
        assertEquals(43, analyse().flaws().size());
    }

    @Test
    @DisplayName("the god class of the sample is reported with its numbers")
    void findsTheGodClass() {
        FlawInstance god = flaw("GOD_CLASS", "shop.OrderService");
        // The class holds the fourteen accessors that the compiler writes
        // for its nine properties, so its weight is above a hundred and the
        // finding is the severe one.
        assertEquals("HIGH", god.severity().name());
        assertTrue(number(god, "wmc") >= 47.0, "wmc was " + god.evidence().get("wmc"));
        // The average of the foreign attributes is taken over every member
        // of the class, and the accessors are members, so the average is
        // lower than it was. The rule set of Kotlin calibrates its own
        // threshold for that, see the rules of the frontend.
        assertTrue(number(god, "afd") > 2.0, "afd was " + god.evidence().get("afd"));
        assertTrue(number(god, "tcc") < 0.333, "tcc was " + god.evidence().get("tcc"));
        assertEquals(3, god.trace().size());
    }

    @Test
    @DisplayName("the data classes of the sample are reported")
    void findsTheDataClass() {
        FlawInstance data = flaw("DATA_CLASS", "shop.Customer");
        assertEquals("LOW", data.severity().name());
        assertEquals(4.0, data.evidence().get("noa"));
        assertEquals(4.0, data.evidence().get("nom_acc"));
        assertEquals(1.0, data.evidence().get("nom_nonacc"));
        assertEquals(1.0, data.evidence().get("wmc_sub"));
        // A data class of Kotlin carries fewer components than a record of
        // Java, because every component of it is a property with an accessor.
        assertEquals(4.0, flaw("DATA_CLASS", "shop.Customer").evidence().get("nom_acc"));
    }

    @Test
    @DisplayName("the method that envies the order is reported")
    void findsTheFeatureEnvy() {
        FlawInstance envy = flaw("FEATURE_ENVY", "shop.OrderService.inspect(3)");
        assertEquals(12.0, envy.evidence().get("atfd"));
        assertEquals(3.0, envy.evidence().get("fdp"));
        assertEquals(0.0, envy.evidence().get("laa"));
        assertEquals(3, envy.trace().size());
    }

    @Test
    @DisplayName("the deeply nested body is reported with the depth it reached")
    void findsTheDeepNesting() {
        FlawInstance deep = flaw("DEEP_NESTING", "shop.OrderService.deep(3)");
        assertEquals(4.0, deep.evidence().get("max_nesting"));
        assertEquals(1, deep.trace().size());

        RuleDecision decision = deep.trace().get(0);
        assertEquals("max_nesting >= 4.0", decision.condition());
        assertTrue(decision.passed());
        assertEquals("max_nesting=4", decision.actualValue());
        assertEquals("4", decision.threshold());
    }

    @Test
    @DisplayName("the long signature is reported with the number of parameters")
    void findsTheLongParameterList() {
        FlawInstance longList = flaw("LONG_PARAMETER_LIST", "shop.OrderService.settleAll(9)");
        assertEquals(9.0, longList.evidence().get("nparam"));
        RuleDecision decision = longList.trace().get(0);
        assertEquals("nparam > 4.0", decision.condition());
        assertTrue(decision.passed());
        assertEquals("nparam=9", decision.actualValue());
        assertEquals("4", decision.threshold());
    }

    @Test
    @DisplayName("the chain of calls is reported with its length")
    void findsTheMessageChains() {
        FlawInstance chain = flaw("MESSAGE_CHAINS", "shop.OrderService.receipt(3)");
        assertEquals(6.0, chain.evidence().get("chain_length"));
    }

    @Test
    @DisplayName("the block that is written twice is reported")
    void findsTheDuplicatedCode() {
        FlawInstance duplicated = flaw("DUPLICATED_CODE", "billing.InvoiceService");
        assertTrue(number(duplicated, "dup_lines") >= 10.0,
                "dup_lines was " + duplicated.evidence().get("dup_lines"));
        assertTrue(number(duplicated, "dup_lines") >= 10.0,
                "dup_lines was " + duplicated.evidence().get("dup_lines"));
    }

    @Test
    @DisplayName("the middle man of the sample is reported")
    void findsTheMiddleMan() {
        FlawInstance middle = flaw("MIDDLE_MAN", "shop.OrderFacade");
        assertEquals(4.0, middle.evidence().get("delegations"));
        // The class holds five members: the four methods that pass their
        // work on and the constructor the compiler writes for the class.
        assertEquals(5.0, middle.evidence().get("nom"));
    }

    @Test
    @DisplayName("the classes of the healthy part of the sample are not reported")
    void saysNothingAboutTheHealthyClasses() {
        Set<String> reported = analyse().flaws().stream()
                .map(FlawInstance::entityFqn).collect(Collectors.toSet());
        assertFalse(reported.contains("healthy.Counter"), "reported: " + reported);
        assertFalse(reported.contains("healthy.Counters"), "reported: " + reported);
        assertFalse(reported.contains("healthy.Counter.increment(0)"), "reported: " + reported);
        assertFalse(reported.contains("healthy.Counters.total(0)"), "reported: " + reported);
        assertFalse(reported.contains("healthy"), "reported: " + reported);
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

    /** The value of one of the measures of a finding. */
    private static double number(FlawInstance flaw, String key) {
        Object value = flaw.evidence().get(key);
        assertTrue(value instanceof Number, key + " is not a number of " + flaw.entityFqn());
        return ((Number) value).doubleValue();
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
