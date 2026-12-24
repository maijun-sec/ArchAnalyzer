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
 * The degree of a finding: how much the value that decided it went past the
 * threshold it was compared with.
 *
 * <p>A severity band says <em>how bad</em> a defect of a kind is: a method of
 * 90 lines is a long method and a method of 400 lines is a long method, and the
 * band tells them apart. The band alone does not say how much worse the second
 * one is than the first, so two findings of the same kind that exceed their
 * threshold by very different amounts weigh the same. inFusion writes the
 * impact of a defect as a number that carries the degree of the violation, and
 * this class computes that degree here.
 *
 * <p>The degree is the share of the threshold that the value went past it by:
 * a value of 12 against a threshold of 10 has a degree of 0.2, a value of 30
 * against the same threshold has a degree of 2. The degree is capped at
 * {@value #CAP}, so a finding weighs at most twice what its band says: one
 * metric that is enormous must not carry the quality index of a whole system.
 *
 * <p>Which comparison decides the finding:
 *
 * <ul>
 *   <li>Only the comparisons that hold are read. The comparison that did not
 *       hold is the reason the rule did not fire on the other side of an
 *       {@code or}, and it says nothing about how bad this finding is.</li>
 *   <li>A comparison that says the value is too large ({@code >} and
 *       {@code >=}) is preferred over one that says it is too small
 *       ({@code <} and {@code <=}). A criterion that fires on a measure that
 *       grew too much is measured on that measure.</li>
 *   <li>An equality ({@code ==} and {@code !=}) carries no degree: a value
 *       that is exactly the threshold it was compared with is not past it.</li>
 *   <li>A threshold of zero has no share to compute, so such a comparison
 *       carries no degree either, and it does not stand in for the other
 *       group.</li>
 *   <li>A comparison under a negation is left alone: the condition that
 *       holds there is the opposite of what the comparison says.</li>
 * </ul>
 *
 * <p>The reading of "how much" is <strong>defined by this tool</strong>:
 * inFusion keeps the formula of its impact inside the product.
 */
public final class ImpactDegree {

    /** The largest degree a finding can have. */
    public static final double CAP = 1.0;

    private ImpactDegree() {
    }

    /**
     * The degree of a finding under a rule condition.
     *
     * @param condition the condition of the rule
     * @param context   the values the condition is read against
     * @return the share of the threshold the deciding value went past it by,
     *         between 0 and {@value #CAP}
     */
    public static double of(Expression condition, EvaluationContext context) {
        List<Expression.Comparison> comparisons = new ArrayList<>();
        collect(condition, comparisons);

        boolean tooLargeSeen = false;
        double tooLarge = 0.0;
        double tooSmall = 0.0;
        for (Expression.Comparison comparison : comparisons) {
            double left;
            double right;
            try {
                left = Expression.numericValue(comparison.left(), context);
                right = Expression.numericValue(comparison.right(), context);
            } catch (RuntimeException ex) {
                // A comparison that cannot be read carries no degree; the
                // rule itself was already evaluated, so the finding stands.
                continue;
            }
            if (!ExpressionEvaluator.compare(left, comparison.operator(), right)) {
                continue;
            }
            String operator = comparison.operator();
            boolean larger = ">".equals(operator) || ">=".equals(operator);
            boolean smaller = "<".equals(operator) || "<=".equals(operator);
            if (!larger && !smaller) {
                continue;
            }
            if (right <= 0.0) {
                // A threshold of zero has no share to compute, so such a
                // comparison carries no degree - and it does not stand in
                // for the other group either.
                continue;
            }
            double excess = excessOf(left, operator, right);
            if (larger) {
                tooLargeSeen = true;
                tooLarge = Math.max(tooLarge, excess);
            } else {
                tooSmall = Math.max(tooSmall, excess);
            }
        }
        double degree = tooLargeSeen ? tooLarge : tooSmall;
        return Math.min(degree, CAP);
    }

    /**
     * How far the value went past the threshold, as a share of the threshold.
     *
     * @param left     the observed value
     * @param operator the operator of the comparison
     * @param right    the threshold
     * @return the share, or 0 when the threshold has no share to give
     */
    private static double excessOf(double left, String operator, double right) {
        if (right <= 0.0) {
            // A threshold of zero has no share to compute.
            return 0.0;
        }
        return switch (operator) {
            case ">", ">=" -> (left - right) / right;
            case "<", "<=" -> (right - left) / right;
            default -> 0.0;
        };
    }

    /**
     * Collects the comparisons of a condition.
     *
     * <p>A comparison under a negation is left out: the negation inverts it,
     * so what holds there is the opposite of what it says.
     *
     * @param expression  the expression to walk
     * @param comparisons the comparisons found so far
     */
    private static void collect(Expression expression, List<Expression.Comparison> comparisons) {
        if (expression instanceof Expression.Comparison comparison) {
            comparisons.add(comparison);
        } else if (expression instanceof Expression.Logical logical) {
            collect(logical.left(), comparisons);
            collect(logical.right(), comparisons);
        } else if (expression instanceof Expression.Arithmetic arithmetic) {
            collect(arithmetic.left(), comparisons);
            collect(arithmetic.right(), comparisons);
        } else if (expression instanceof Expression.Function function) {
            for (Expression argument : function.args()) {
                collect(argument, comparisons);
            }
        }
    }
}
