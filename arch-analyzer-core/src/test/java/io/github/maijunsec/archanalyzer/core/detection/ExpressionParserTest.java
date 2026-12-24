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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for the rule condition language. */
class ExpressionParserTest {

    private final MetricRegistry registry = Analyzer.defaultMetrics();

    private EvaluationContext context() {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 1);
        model.addType(type);
        EvaluationContext context = new EvaluationContext(type, new MetricContext(model), registry);
        context.with("x", 5.0);
        context.with("y", 5.0);
        return context;
    }

    private boolean evaluate(String condition) {
        Expression expression = ExpressionParser.parse(condition);
        return ExpressionEvaluator.evaluate(expression, context());
    }

    @Test
    @DisplayName("a comparison reads a constant and compares it")
    void evaluatesComparisons() {
        assertTrue(evaluate("x > 3"));
        assertFalse(evaluate("x > 5"));
        assertTrue(evaluate("x == 5"));
        assertTrue(evaluate("x != 6"));
        assertTrue(evaluate("x >= 5 and x <= 5"));
    }

    @Test
    @DisplayName("arithmetic combines values")
    void evaluatesArithmetic() {
        assertTrue(evaluate("x + y > 5"));
        assertTrue(evaluate("x - 3 == 2"));
        assertTrue(evaluate("x * 2 == 10"));
        assertTrue(evaluate("x / 5 == 1"));
    }

    @Test
    @DisplayName("the built-in functions compute on their arguments")
    void evaluatesFunctions() {
        assertTrue(evaluate("abs(x - 10) == 5"));
        assertTrue(evaluate("abs(y - 1) > 0.3"));
        assertTrue(evaluate("min(x, 3) == 3"));
        assertTrue(evaluate("max(x, 3) == 5"));
    }

    @Test
    @DisplayName("parentheses group a whole condition")
    void evaluatesGroupedConditions() {
        assertTrue(evaluate("(x > 10 and y > 10) or x == 5"));
        assertFalse(evaluate("(x > 10 and y > 10) or x == 6"));
        assertTrue(evaluate("not (x > 10)"));
    }

    @Test
    @DisplayName("a metric reference reads the model")
    void readsMetricsFromTheModel() {
        // The type has no members, so the counts are zero.
        assertFalse(evaluate("nom > 0"));
        assertTrue(evaluate("nom == 0"));
    }

    @Test
    @DisplayName("an unknown name is an error rather than a silent zero")
    void rejectsUnknownNames() {
        assertThrows(IllegalArgumentException.class, () -> evaluate("nonsense > 1"));
    }

    @Test
    @DisplayName("the trace records one decision per comparison")
    void recordsADecisionPerComparison() {
        Expression expression = ExpressionParser.parse("x > 3 and y < 1");
        List<RuleDecision> trace = new ArrayList<>();
        ExpressionEvaluator.evaluate(expression, context(), trace);
        assertEquals(2, trace.size());
        assertTrue(trace.get(0).passed());
        assertFalse(trace.get(1).passed());
        assertEquals("x=5", trace.get(0).actualValue());
        assertEquals("3", trace.get(0).threshold());
    }
}