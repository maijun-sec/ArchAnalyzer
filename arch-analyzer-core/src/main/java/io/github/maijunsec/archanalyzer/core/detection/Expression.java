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

import java.util.List;

/**
 * A parsed rule condition.
 *
 * <p>The grammar is intentionally tiny - comparison, boolean combination,
 * arithmetic and parentheses - because a rule language that can compute anything
 * is also a rule language that can execute anything. No scripting engine is used.
 */
public sealed interface Expression {

    /**
     * Evaluates this expression against a context.
     *
     * @param trace collects one decision per comparison, in evaluation order
     * @return the boolean result of the expression
     */
    boolean evaluate(EvaluationContext context, List<RuleDecision> trace);

    /** The original source text of this expression, for display. */
    String describe();

    /**
     * Resolves an expression to a number.
     *
     * <p>Only arithmetic operands, literals, metrics and constants can be turned
     * into a number; a boolean expression cannot.
     */
    static double numericValue(Expression expression, EvaluationContext context) {
        if (expression instanceof Arithmetic arithmetic) {
            return arithmetic.value(context);
        }
        if (expression instanceof Literal literal) {
            return literal.value();
        }
        if (expression instanceof Operand operand) {
            return operand.resolve(context);
        }
        if (expression instanceof MetricRef ref) {
            return context.metric(ref.name());
        }
        if (expression instanceof VariableRef ref) {
            Object value = context.variable(ref.name());
            return value instanceof Number number ? number.doubleValue() : 0.0;
        }
        if (expression instanceof Function function) {
            return function.value(context);
        }
        throw new IllegalStateException("cannot evaluate " + expression);
    }

    /**
     * Renders the right-hand side of a comparison.
     *
     * <p>A literal is shown as the bare number, because repeating it as
     * "5.0=5" adds noise to the trace. A metric is shown with its value, because
     * that is what makes the trace a drill-down.
     */
    static String describeThreshold(Expression expression, double value) {
        if (expression instanceof Literal literal) {
            return formatNumber(literal.value());
        }
        if (expression instanceof Expression.Operand.LiteralOperand literal) {
            return formatNumber(literal.value());
        }
        return describeWithValue(expression, value);
    }

    /** Renders a number without a trailing ".0" when it is a whole number. */
    private static String formatNumber(double value) {
        if (value == Math.rint(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    /** Renders an expression together with its numeric value. */
    static String describeWithValue(Expression expression, double value) {
        String base = expression.describe();
        if (value == Math.rint(value) && !Double.isInfinite(value)) {
            return base + "=" + (long) value;
        }
        return base + "=" + String.format(java.util.Locale.ROOT, "%.4f", value);
    }

    /** A metric reference such as "wmc". */
    record MetricRef(String name) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            return context.metric(name) != 0.0;
        }

        @Override
        public String describe() { return name; }
    }

    /** A named constant such as "few". */
    record VariableRef(String name) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            Object value = context.variable(name);
            return value instanceof Number number
                    ? number.doubleValue() != 0.0
                    : Boolean.parseBoolean(String.valueOf(value));
        }

        @Override
        public String describe() { return name; }
    }

    /** A numeric literal. */
    record Literal(double value) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            return value != 0.0;
        }

        @Override
        public String describe() { return String.valueOf(value); }
    }

    /** A comparison between two expressions. */
    record Comparison(Expression left, String operator, Expression right) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            double leftValue = numericValue(left, context);
            double rightValue = numericValue(right, context);
            boolean result = ExpressionEvaluator.compare(leftValue, operator, rightValue);
            trace.add(RuleDecision.of(
                    describe(),
                    result,
                    describeWithValue(left, leftValue),
                    describeThreshold(right, rightValue)));
            return result;
        }

        @Override
        public String describe() {
            return left.describe() + " " + operator + " " + right.describe();
        }
    }

    /**
     * Arithmetic between two expressions.
     *
     * <p>Only the four basic operators are supported. Division by zero yields zero
     * rather than an exception, so that a malformed rule cannot abort a run.
     */
    record Arithmetic(String operator, Expression left, Expression right) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            return value(context) != 0.0;
        }

        /** The numeric value of this arithmetic expression. */
        public double value(EvaluationContext context) {
            double leftValue = numericValue(left, context);
            double rightValue = numericValue(right, context);
            return switch (operator) {
                case "+" -> leftValue + rightValue;
                case "-" -> leftValue - rightValue;
                case "*" -> leftValue * rightValue;
                case "/" -> rightValue == 0.0 ? 0.0 : leftValue / rightValue;
                default -> throw new IllegalStateException("unknown operator " + operator);
            };
        }

        @Override
        public String describe() {
            return "(" + left.describe() + " " + operator + " " + right.describe() + ")";
        }
    }

    /** Logical negation. */
    record Negation(Expression operand) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            return !operand.evaluate(context, trace);
        }

        @Override
        public String describe() { return "not " + operand.describe(); }
    }

    /** Boolean combination of two expressions. */
    record Logical(String operator, Expression left, Expression right) implements Expression {
        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            boolean leftValue = left.evaluate(context, trace);
            boolean rightValue = right.evaluate(context, trace);
            return switch (operator) {
                case "and" -> leftValue && rightValue;
                case "or" -> leftValue || rightValue;
                default -> throw new IllegalStateException("unknown operator " + operator);
            };
        }

        @Override
        public String describe() {
            return "(" + left.describe() + " " + operator + " " + right.describe() + ")";
        }
    }

    /**
     * A call to one of the built-in numeric functions.
     *
     * <p>The whitelist is deliberately tiny - {@code abs}, {@code min} and
     * {@code max} - because these are the only operations the detection strategies
     * actually need, for example the distance of a package from the main sequence
     * in the SAP rule.
     */
    record Function(String name, List<Expression> args) implements Expression {

        @Override
        public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
            return value(context) != 0.0;
        }

        /** The numeric value of this call. */
        public double value(EvaluationContext context) {
            double[] values = new double[args.size()];
            for (int i = 0; i < args.size(); i++) {
                values[i] = numericValue(args.get(i), context);
            }
            return switch (name) {
                case "abs" -> values.length == 1 ? Math.abs(values[0]) : 0.0;
                case "min" -> values.length == 2 ? Math.min(values[0], values[1]) : 0.0;
                case "max" -> values.length == 2 ? Math.max(values[0], values[1]) : 0.0;
                default -> throw new IllegalStateException("unknown function " + name);
            };
        }

        @Override
        public String describe() {
            StringBuilder out = new StringBuilder(name).append('(');
            for (int i = 0; i < args.size(); i++) {
                if (i > 0) {
                    out.append(", ");
                }
                out.append(args.get(i).describe());
            }
            return out.append(')').toString();
        }
    }

    /**
     * Either side of a comparison.
     *
     * <p>A {@link NameOperand} resolves at evaluation time: it is looked up first
     * among the registered metrics and then among the rule's own constants. That
     * lets a rule file write "wmc" and "few" with the same syntax without the
     * parser needing to know which is which.
     */
    sealed interface Operand extends Expression permits Operand.NameOperand, Operand.LiteralOperand {

        /** Resolves this operand to a number in the given context. */
        double resolve(EvaluationContext context);

        /** Renders the operand for display, without a value. */
        @Override
        String describe();

        /** Renders the operand together with its resolved value. */
        default String describe(double value) {
            return describeWithValue(this, value);
        }

        /** A name that may refer to a metric or a constant. */
        record NameOperand(String name) implements Operand {
            @Override
            public double resolve(EvaluationContext context) {
                return context.resolve(name);
            }

            @Override
            public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
                return resolve(context) != 0.0;
            }

            @Override
            public String describe() { return name; }
        }

        /** A numeric literal. */
        record LiteralOperand(double value) implements Operand {
            @Override
            public double resolve(EvaluationContext context) { return value; }

            @Override
            public boolean evaluate(EvaluationContext context, List<RuleDecision> trace) {
                return value != 0.0;
            }

            @Override
            public String describe() { return String.valueOf(value); }
        }
    }
}