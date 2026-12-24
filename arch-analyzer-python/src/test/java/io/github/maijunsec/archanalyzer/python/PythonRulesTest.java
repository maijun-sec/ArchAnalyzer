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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the detection strategies that the Python rule set ships with.
 *
 * <p>Every condition is evaluated against a small model. A rule that mentions
 * a metric which does not exist, or a condition the expression language cannot
 * parse, fails here instead of silently disappearing from the report.
 */
class PythonRulesTest {

    private static final List<String> EXPECTED_RULES = List.of(
            "GOD_CLASS", "GOD_CLASS_INFUSION", "BLOB_CLASS", "DATA_CLASS",
            "SCHIZOPHRENIC_CLASS", "DISTORTED_HIERARCHY", "UNDERUTILIZED_INTERFACE",
            "EXCESSIVE_COUPLING", "DATA_CLUMPS", "REFUSED_BEQUEST", "TRADITION_BREAKER",
            "MIDDLE_MAN", "UTILITY_CLASS", "DUPLICATED_CODE", "SIGNIFICANT_SIBLING_DUPLICATION",
            "SIGNIFICANT_INTERNAL_DUPLICATION", "FEATURE_ENVY", "INTENSIVE_COUPLING",
            "LONG_METHOD", "BLOB_OPERATION", "COMPLEX_METHOD", "LONG_PARAMETER_LIST",
            "MESSAGE_CHAINS", "DEEP_NESTING", "DIVERGENT_CHANGE", "SPECULATIVE_GENERALITY",
            "SHOTGUN_SURGERY", "SAP_BREAKER", "UNSTABLE_DEPENDENCIES",
            "SIGNIFICANT_EXTERNAL_DUPLICATION", "GOD_MODULE", "BLOB_MODULE",
            "DATA_MODULE", "SCHIZOPHRENIC_MODULE", "UNNECESSARY_COUPLING",
            "GLOBAL_DATA_ACCESS", "EXPOSED_STATE");

    private final MetricRegistry registry = Analyzer.defaultMetrics();

    private List<Rule> rules() throws IOException {
        return RuleLoader.loadResource("/rules/python-flaws.yml");
    }

    @Test
    @DisplayName("the Python rule set covers every documented defect")
    void shipsTheExpectedRules() throws IOException {
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules()) {
            ids.add(rule.id());
        }
        assertTrue(ids.containsAll(EXPECTED_RULES),
                "missing rules: " + EXPECTED_RULES.stream().filter(id -> !ids.contains(id)).toList());
        assertEquals(EXPECTED_RULES.size(), ids.size(),
                "the rule set carries rules that are not documented");
    }

    @Test
    @DisplayName("the frontend ships the same rule set")
    void theFrontendShipsTheRules() {
        List<String> ids = new ArrayList<>();
        for (Rule rule : new PythonFrontend().defaultRules()) {
            ids.add(rule.id());
        }
        assertEquals(EXPECTED_RULES, ids);
    }

    @Test
    @DisplayName("every rule of the Python set can be evaluated")
    void everyConditionEvaluates() throws IOException {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.DIRECTORY,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.py", 1, 1);
        model.addType(type);
        BehaviouralNode method = new BehaviouralNode("p.A.m", "m", type, pkg, "A.py", 1, 1,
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
    @DisplayName("the thresholds of Python differ from the ones of the other languages where Python differs")
    void theThresholdsFitPython() throws IOException {
        // Python is written with an indentation, so a body that is nested three
        // levels deep is already hard to read.
        assertEquals("max_nesting >= 3.0", conditionOf("DEEP_NESTING"));
        // Python has keyword arguments and default values, so a signature of
        // five parameters is already long.
        assertEquals("nparam > 4.0", conditionOf("LONG_PARAMETER_LIST"));
        // Python has no interface: the criterion looks at the abstract classes.
        assertEquals("((is_abstract == 1.0 and fanin == 0.0) and nom >= 1.0)",
                conditionOf("UNDERUTILIZED_INTERFACE"));
        // Python has properties, so a class with a property and a constructor
        // is a data class.
        assertEquals("((noa >= 3.0 and nom_nonacc <= 2.0) and wmc_sub <= 3.0)",
                conditionOf("DATA_CLASS"));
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
        assertTrue(conditionOf("EXPOSED_STATE").contains("npa >= 6.0"),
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
