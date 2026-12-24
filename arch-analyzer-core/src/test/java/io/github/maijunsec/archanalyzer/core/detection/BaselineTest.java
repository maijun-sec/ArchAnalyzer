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

package io.github.maijunsec.archanalyzer.core.detection;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the threshold baseline.
 *
 * <p>The baseline is the place where the numbers live, so these tests are
 * about the numbers themselves: that they are the ones the literature gives,
 * that each of them says where it comes from, and that a rule really is
 * compared against them.
 */
class BaselineTest {

    private final MetricRegistry registry = Analyzer.defaultMetrics();

    @Test
    @DisplayName("the shipped baseline holds the numbers of the literature")
    void theShippedBaselineHoldsTheNumbersOfTheLiterature() {
        Baseline baseline = BaselineLoader.bundled();
        assertEquals("academic", baseline.name());
        assertEquals(5.0, baseline.constant("FEW"));
        assertEquals(47.0, baseline.constant("VERY_HIGH"));
        assertEquals(0.333, baseline.constant("TIGHT_COHESION"));
        assertEquals(6.0, baseline.constant("DEPTH_HIERARCHY_MAX"));
        assertEquals(1000.0, baseline.constant("LOC_BLOB_CLASS"));
        assertEquals(10.0, baseline.constant("CYCLOMATIC_HIGH"));
        assertEquals(65.0, baseline.constant("WOC_GOD_CLASS"));
    }

    @Test
    @DisplayName("every constant of the baseline says where it comes from")
    void everyConstantHasItsSource() {
        Baseline baseline = BaselineLoader.bundled();
        for (String key : baseline.constants().keySet()) {
            String source = baseline.sources().get(key);
            assertTrue(source != null && !source.isBlank(),
                    "the constant " + key + " has no source");
        }
    }

    @Test
    @DisplayName("a reference is resolved to the number of the baseline")
    void aReferenceIsResolved() {
        Baseline baseline = BaselineLoader.bundled();
        assertEquals("wmc >= 47 and afd > 5 and tcc < 0.333",
                baseline.resolve(
                        "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"));
    }

    @Test
    @DisplayName("a reference to a constant nobody defined is an error")
    void anUnknownReferenceIsAnError() {
        Baseline baseline = BaselineLoader.bundled();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> baseline.resolve("wmc >= ${NO_SUCH_CONSTANT}"));
        assertTrue(error.getMessage().contains("NO_SUCH_CONSTANT"));
    }

    @Test
    @DisplayName("the rules of the tool are loaded against the baseline")
    void theRulesAreLoadedAgainstTheBaseline() throws IOException {
        Rule godClass = rule("GOD_CLASS");
        assertEquals(47.0, godClass.variables().get("VERY_HIGH"));
        assertEquals(5.0, godClass.variables().get("FEW"));
        assertEquals(0.333, godClass.variables().get("TIGHT_COHESION"));
    }

    @Test
    @DisplayName("a rule is compared against the number of the baseline, to the point")
    void theThresholdOfARuleIsTheNumberOfTheBaseline() throws IOException {
        Rule blobClass = rule("BLOB_CLASS");
        assertFalse(blobClassFires(blobClass, 10, 10),
                "a type of exactly 1000 lines is not more than 1000");
        assertTrue(blobClassFires(blobClass, 11, 10),
                "a type of 1100 lines and 110 of complexity is a blob");
    }

    @Test
    @DisplayName("a team can run the same criteria with another set of numbers")
    void anotherBaselineChangesTheThreshold() throws IOException {
        Baseline academic = BaselineLoader.bundled();
        Baseline team = academic.withConstants(
                Map.of("VERY_HIGH", 10.0),
                Map.of("VERY_HIGH", "the calibration of the team"));

        List<Rule> rules = RuleLoader.loadResource("/rules/class-flaws.yml", team);
        Rule godClass = rules.stream()
                .filter(rule -> rule.id().equals("GOD_CLASS"))
                .findFirst()
                .orElseThrow();
        assertEquals(10.0, godClass.variables().get("VERY_HIGH"));
    }

    @Test
    @DisplayName("a distribution that is too small falls back to the academic baseline")
    void tooFewValuesFallBackToTheAcademicBaseline() {
        List<Double> values = List.of(1.0, 2.0, 3.0);
        assertEquals(47.0, AdaptiveBaseline.quantile(values, 0.90, 47.0, 30));
    }

    @Test
    @DisplayName("a quantile is taken of the sorted values")
    void aQuantileIsTakenOfTheSortedValues() {
        List<Double> values = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            values.add((double) i);
        }
        // The index is the one the mechanism analysis gives: round(0.9 * (40 - 1)).
        assertEquals(36.0, AdaptiveBaseline.quantile(values, 0.90, 47.0, 30));
    }

    @Test
    @DisplayName("the adaptive baseline replaces the thresholds with the quantiles of the project")
    void theAdaptiveBaselineUsesTheQuantilesOfTheProject() {
        SystemModel model = modelOfFortyTypes();

        Baseline academic = BaselineLoader.bundled();
        Baseline adaptive = AdaptiveBaseline.from(model, new MetricContext(model), registry, academic);

        assertEquals("project-adaptive", adaptive.name());
        assertEquals(36.0, adaptive.constant("VERY_HIGH"));
        // The thresholds that have no adaptive rule keep their academic value.
        assertEquals(1000.0, adaptive.constant("LOC_BLOB_CLASS"));
        assertTrue(adaptive.sources().get("VERY_HIGH").contains("36"),
                "the report has to say which value was used");
    }

    @Test
    @DisplayName("a bound of zero is not a calibration: the academic value stays")
    void aZeroBoundFallsBackToTheAcademicBaseline() {
        SystemModel model = modelOfFortyTypes();

        Baseline academic = BaselineLoader.bundled();
        Baseline adaptive = AdaptiveBaseline.from(model, new MetricContext(model), registry, academic);

        // The 90th percentile of the class level ATFD is 0 here: not one of the
        // types reads foreign data. A bound of zero would make the criterion
        // of the feature envy unsatisfiable - that switches the rule off
        // instead of tuning it - so the academic value is kept.
        assertEquals(5.0, adaptive.constant("FEW"));
        assertTrue(adaptive.sources().get("FEW").contains("a bound of zero"),
                "the report has to say why the academic value was kept");
    }

    /** A project of forty types that read no foreign data at all. */
    private SystemModel modelOfFortyTypes() {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        for (int i = 1; i <= 40; i++) {
            TypeNode type = new TypeNode("p.T" + i, "T" + i, TypeKind.CLASS, false, pkg,
                    "A.java", 1, 10);
            model.addType(type);
            BehaviouralNode member = new BehaviouralNode("p.T" + i + ".m", "m", type, pkg,
                    "A.java", 1, 10, i, 10, 8, false, false, false);
            type.addMember(member);
        }
        return model;
    }

    private Rule rule(String id) throws IOException {
        return RuleLoader.loadResource("/rules/class-flaws.yml").stream()
                .filter(rule -> rule.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    /**
     * Whether the blob class criterion fires for a type of the given shape.
     *
     * @param members         how many members the type has
     * @param complexityEach  the complexity of each of them
     */
    private boolean blobClassFires(Rule rule, int members, int complexityEach) {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 1000);
        model.addType(type);
        for (int i = 0; i < members; i++) {
            BehaviouralNode member = new BehaviouralNode("p.A.m" + i, "m" + i, type, pkg,
                    "A.java", 1, 10, complexityEach, 100, 80, false, false, false);
            type.addMember(member);
        }
        MetricContext metricContext = new MetricContext(model);
        EvaluationContext context = new EvaluationContext(type, metricContext, registry);
        rule.variables().forEach(context::with);
        return ExpressionEvaluator.evaluate(rule.condition(), context);
    }
}
