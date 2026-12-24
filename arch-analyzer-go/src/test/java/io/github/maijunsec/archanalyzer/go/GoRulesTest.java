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

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.EvaluationContext;
import io.github.maijunsec.archanalyzer.core.detection.ExpressionEvaluator;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the detection strategies that the Go rule set ships with.
 *
 * <p>Every condition is evaluated against a small model. A rule that mentions
 * a metric which does not exist, or a condition the expression language cannot
 * parse, fails here instead of silently disappearing from the report.
 */
class GoRulesTest {

    private static final List<String> EXPECTED_RULES = List.of(
            "GOD_CLASS", "GOD_CLASS_INFUSION", "BLOB_CLASS", "DATA_CLASS",
            "SCHIZOPHRENIC_CLASS", "DISTORTED_HIERARCHY", "UNDERUTILIZED_INTERFACE",
            "EXCESSIVE_COUPLING", "DATA_CLUMPS", "TRADITION_BREAKER", "MIDDLE_MAN",
            "UTILITY_CLASS", "DUPLICATED_CODE", "SIGNIFICANT_SIBLING_DUPLICATION",
            "SIGNIFICANT_INTERNAL_DUPLICATION", "FEATURE_ENVY", "INTENSIVE_COUPLING",
            "LONG_METHOD", "BLOB_OPERATION", "COMPLEX_METHOD", "LONG_PARAMETER_LIST",
            "MESSAGE_CHAINS", "DEEP_NESTING", "DIVERGENT_CHANGE", "SPECULATIVE_GENERALITY",
            "SHOTGUN_SURGERY", "SAP_BREAKER", "UNSTABLE_DEPENDENCIES",
            "SIGNIFICANT_EXTERNAL_DUPLICATION", "GOD_MODULE", "BLOB_MODULE",
            "DATA_MODULE", "SCHIZOPHRENIC_MODULE", "GLOBAL_DATA_ACCESS", "EXPOSED_STATE");

    private final MetricRegistry registry = Analyzer.defaultMetrics();

    private List<Rule> rules() throws IOException {
        return RuleLoader.loadResource("/rules/go-flaws.yml");
    }

    @Test
    @DisplayName("the Go rule set covers every defect that fits Go")
    void shipsTheExpectedRules() throws IOException {
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules()) {
            ids.add(rule.id());
        }
        assertEquals(EXPECTED_RULES, ids);
    }

    @Test
    @DisplayName("the refused bequest does not exist in Go")
    void theRefusedBequestDoesNotExistInGo() throws IOException {
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules()) {
            ids.add(rule.id());
        }
        // An embedded interface brings no state: there is no parent state to
        // refuse.
        assertFalse(ids.contains("REFUSED_BEQUEST"),
                "Go has no implementation inheritance, so the criterion does not exist");
    }

    @Test
    @DisplayName("the frontend ships the same rule set")
    void theFrontendShipsTheRules() {
        List<String> ids = new ArrayList<>();
        for (Rule rule : new GoFrontend().defaultRules()) {
            ids.add(rule.id());
        }
        assertEquals(EXPECTED_RULES, ids);
    }

    @Test
    @DisplayName("every rule of the Go set can be evaluated")
    void everyConditionEvaluates() throws IOException {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "a.go", 1, 1);
        model.addType(type);
        BehaviouralNode method = new BehaviouralNode("p.A.m", "m", type, pkg, "a.go", 1, 1,
                1, 1, 1, false, false, true);
        type.addMember(method);
        MetricContext metricContext = new MetricContext(model);

        for (Rule rule : rules()) {
            ModelEntity entity = switch (rule.scope()) {
                case TYPE -> type;
                case METHOD -> method;
                case PACKAGE -> pkg;
                case SYSTEM -> null;
            };
            EvaluationContext context = new EvaluationContext(entity, metricContext, registry);
            rule.variables().forEach(context::with);
            assertDoesNotThrow(() -> ExpressionEvaluator.evaluate(rule.condition(), context,
                    new ArrayList<>()), "rule " + rule.id() + " cannot be evaluated");
            for (Rule.SeverityBand band : rule.severityBands()) {
                if (band.condition() == null) {
                    continue;
                }
                assertDoesNotThrow(() -> ExpressionEvaluator.evaluate(band.condition(), context,
                        new ArrayList<>()),
                        "severity band of " + rule.id() + " cannot be evaluated");
            }
        }
    }

    @Test
    @DisplayName("the thresholds of Go follow the language")
    void theThresholdsFollowGo() throws IOException {
        // Go has interfaces, so the criterion for an unused abstraction looks
        // at the interfaces themselves.
        assertEquals("((is_interface == 1.0 and fanin == 0.0) and nom >= 1.0)",
                conditionOf("UNDERUTILIZED_INTERFACE"));
        // Go has no static methods, so the utility class is a type that
        // carries only behaviour and no state.
        assertEquals("(nom >= 3.0 and noa == 0.0)", conditionOf("UTILITY_CLASS"));
        // Go has no class inheritance: the only hierarchy is the embedding of
        // an interface, and three levels are already deep. The width of the
        // hierarchy is read as well: a type with more than ten direct
        // descendants is a distorted hierarchy on both branches.
        assertEquals("(dit > 2.0 or ndd > 10.0)", conditionOf("DISTORTED_HIERARCHY"));
        // An interface that only forwards another one is the Go counterpart
        // of a subclass that adds nothing. A concrete type that implements
        // an interface and adds nothing is the ordinary way of writing Go,
        // so the criterion looks at the interfaces alone.
        assertEquals("((is_interface == 1.0 and noi >= 1.0) and nnew == 0.0)",
                conditionOf("TRADITION_BREAKER"));
    }

    private String conditionOf(String id) throws IOException {
        for (Rule rule : rules()) {
            if (rule.id().equals(id)) {
                return rule.condition().describe();
            }
        }
        throw new AssertionError("no rule " + id);
    }

    @Test
    @DisplayName("the threshold of the exposed state follows the language")
    void theExposedStateThresholdFitsTheLanguage() throws IOException {
        // The number of public attributes that counts as too much state
        // is calibrated for the language: it is the smallest number at
        // which the criterion reports at most two percent of the types of
        // a real project of the language.
        assertTrue(conditionOf("EXPOSED_STATE").contains("npa >= 5.0"),
                conditionOf("EXPOSED_STATE"));
    }

    @Test
    @DisplayName("the criteria of the module follow the language")
    void theModuleCriteriaFollowTheLanguage() throws IOException {
        // The module of the criteria is read as the package of the
        // model, and the thresholds of the module are the ones of
        // the academic baseline, calibrated for the language.
        assertTrue(conditionOf("GOD_MODULE").contains("package_cyclo >= 470.0"),
                conditionOf("GOD_MODULE"));
        assertTrue(conditionOf("BLOB_MODULE").contains("package_loc > 1000.0"),
                conditionOf("BLOB_MODULE"));
        assertTrue(conditionOf("DATA_MODULE").contains("package_attributes >= 3.0"),
                conditionOf("DATA_MODULE"));
        assertTrue(conditionOf("SCHIZOPHRENIC_MODULE").contains("ca >= 5.0"),
                conditionOf("SCHIZOPHRENIC_MODULE"));
    }
}
