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

package io.github.maijunsec.archanalyzer.core.insight;

import java.util.List;

/**
 * A question that is asked about the analysis data.
 *
 * <p>The rules of the tool decide which defects are worth reporting, and they
 * are fixed when the rule file is written. A team that wants to ask a question
 * nobody thought of - which packages depend on the service layer, which
 * entities are both complex and widely coupled - should not have to wait for
 * a new rule. This record is that question: what is asked, and of what.
 *
 * <p>The language is deliberately small. It has a subject, a set of
 * conditions and nothing else: no arithmetic, no functions and no script.
 */
public record InsightQuery(Subject subject, List<Condition> conditions, String source) {

    public InsightQuery {
        if (subject == null) {
            throw new IllegalArgumentException("a query needs a subject");
        }
        conditions = List.copyOf(conditions);
    }

    /** What the question is about. */
    public enum Subject {

        /** The dependencies between the entities of the model. */
        EDGE("edge"),

        /** The entities the metrics were computed for. */
        ENTITY("entity");

        private final String label;

        Subject(String label) {
            this.label = label;
        }

        /** The word that names the subject in a query. */
        public String label() {
            return label;
        }
    }

    /** The comparisons a condition can make. */
    public enum Operator {

        EQUAL("=="),
        NOT_EQUAL("!="),
        MATCHES("=~"),
        CONTAINS("contains"),
        STARTS_WITH("startsWith"),
        GREATER(">"),
        GREATER_OR_EQUAL(">="),
        LESS("<"),
        LESS_OR_EQUAL("<=");

        private final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        /** The word or symbol that names the operator in a query. */
        public String symbol() {
            return symbol;
        }
    }

    /** The value a condition compares against. */
    public sealed interface Value {

        /** A piece of text. */
        record Text(String value) implements Value {
        }

        /** A regular expression. */
        record Pattern(String regex) implements Value {
        }

        /** A number. */
        record Number(double value) implements Value {
        }

        /** A truth value. */
        record Flag(boolean value) implements Value {
        }
    }

    /** What a question is made of. */
    public sealed interface Condition {

        /** A field compared against a value. */
        record Comparison(String field, Operator operator, Value value) implements Condition {
        }

        /** Two conditions joined by "and" or by "or". */
        record Logical(String operator, Condition left, Condition right) implements Condition {
        }

        /** A condition that is negated. */
        record Negation(Condition condition) implements Condition {
        }
    }
}
