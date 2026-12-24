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

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates a parsed {@link Expression} and records the evaluation trace.
 */
public final class ExpressionEvaluator {

    private ExpressionEvaluator() {
    }

    /**
     * Evaluates an expression.
     *
     * @param trace collects one decision per comparison
     * @return the boolean result of the expression
     */
    public static boolean evaluate(Expression expression, EvaluationContext context, List<RuleDecision> trace) {
        return expression.evaluate(context, trace);
    }

    /** Applies a comparison operator. */
    static boolean compare(double left, String operator, double right) {
        return switch (operator) {
            case ">" -> left > right;
            case ">=" -> left >= right;
            case "<" -> left < right;
            case "<=" -> left <= right;
            case "==" -> Math.abs(left - right) < 1e-9;
            case "!=" -> Math.abs(left - right) >= 1e-9;
            default -> throw new IllegalStateException("unknown comparison " + operator);
        };
    }

    /** Convenience for evaluating without collecting a trace. */
    public static boolean evaluate(Expression expression, EvaluationContext context) {
        return evaluate(expression, context, new ArrayList<>());
    }
}
