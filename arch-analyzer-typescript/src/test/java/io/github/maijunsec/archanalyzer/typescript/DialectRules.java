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

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.EvaluationContext;
import io.github.maijunsec.archanalyzer.core.detection.ExpressionEvaluator;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The checks that every rule set of the family of TypeScript has to pass.
 *
 * <p>The rule set of a dialect is the rule set of the family with the
 * thresholds of the language, so the criteria are the same ones and the
 * differences are in the numbers. These helpers hold the checks that are the
 * same for every dialect, so that a rule set of a new dialect is checked in
 * the same way.
 */
final class DialectRules {

    /** The criteria of the family, in the order they are shipped. */
    static final List<String> EXPECTED = List.of(
            "GOD_CLASS", "GOD_CLASS_INFUSION", "BLOB_CLASS", "DATA_CLASS",
            "SCHIZOPHRENIC_CLASS", "DISTORTED_HIERARCHY", "UNDERUTILIZED_INTERFACE",
            "EXCESSIVE_COUPLING", "DATA_CLUMPS", "REFUSED_BEQUEST", "TRADITION_BREAKER",
            "MIDDLE_MAN", "UTILITY_CLASS", "DUPLICATED_CODE", "SIGNIFICANT_SIBLING_DUPLICATION",
            "SIGNIFICANT_INTERNAL_DUPLICATION", "DIVERGENT_CHANGE", "SPECULATIVE_GENERALITY",
            "FEATURE_ENVY", "INTENSIVE_COUPLING", "LONG_METHOD", "BLOB_OPERATION",
            "COMPLEX_METHOD", "LONG_PARAMETER_LIST", "MESSAGE_CHAINS", "DEEP_NESTING",
            "SHOTGUN_SURGERY", "SAP_BREAKER", "UNSTABLE_DEPENDENCIES",
            "SIGNIFICANT_EXTERNAL_DUPLICATION", "GOD_MODULE", "BLOB_MODULE",
            "DATA_MODULE", "SCHIZOPHRENIC_MODULE", "UNNECESSARY_COUPLING",
            "GLOBAL_DATA_ACCESS", "EXPOSED_STATE");

    private DialectRules() {
    }

    /** The rule set carries every criterion of the family and nothing else. */
    static void shipsTheExpectedRules(List<Rule> rules) {
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules) {
            ids.add(rule.id());
        }
        assertTrue(ids.containsAll(EXPECTED),
                "missing rules: " + EXPECTED.stream().filter(id -> !ids.contains(id)).toList());
        assertEquals(EXPECTED.size(), ids.size(),
                "the rule set carries rules that are not documented");
    }

    /** Every condition of the rule set can be evaluated. */
    static void everyConditionEvaluates(List<Rule> rules) {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.DIRECTORY,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.ts", 1, 1);
        model.addType(type);
        BehaviouralNode method = new BehaviouralNode("p.A.m", "m", type, pkg, "A.ts", 1, 1,
                1, 1, 1, false, false, true);
        type.addMember(method);
        MetricContext metricContext = new MetricContext(model);
        MetricRegistry registry = Analyzer.defaultMetrics();

        for (Rule rule : rules) {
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

    /** The condition of one criterion, as it was written. */
    static String conditionOf(List<Rule> rules, String id) {
        for (Rule rule : rules) {
            if (rule.id().equals(id)) {
                return rule.condition().describe();
            }
        }
        throw new AssertionError("no rule " + id);
    }
}
