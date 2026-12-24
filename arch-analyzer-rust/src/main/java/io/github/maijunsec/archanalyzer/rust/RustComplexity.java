/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without restriction the rights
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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.rust.antlr.RustParser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;

/**
 * Counts the complexity of a Rust body.
 *
 * <p>The complexity is one plus the number of decision points, with the
 * standard definition: the branches, the loops, the cases of a match and the
 * short circuit operators.
 *
 * <p>The decision points of Rust are the following.
 *
 * <ul>
 *   <li>{@code if cond {}} is one, and so is every {@code else if}: the
 *       condition of an {@code else if} is a condition of its own;</li>
 *   <li>{@code else} is none: it is the branch that is left when the others
 *       are not taken;</li>
 *   <li>{@code if let} is one: a pattern is a decision;</li>
 *   <li>{@code match} is the number of its arms: the match itself decides
 *       nothing, the arms do;</li>
 *   <li>{@code while}, {@code while let}, {@code for} and {@code loop} are
 *       one each;</li>
 *   <li>{@code &&} and {@code ||} are one each, because they are short
 *       circuits;</li>
 *   <li>{@code ?} is none: it propagates an error, it does not branch.</li>
 * </ul>
 *
 * <p>The count is made before the member exists, because the complexity is
 * part of the member when it is created.
 */
public final class RustComplexity {

    /** The complexity of a body. */
    public RustComplexity() {
    }

    /**
     * Counts the complexity of a body.
     *
     * @param context the tree of the body
     * @return the cyclomatic complexity of the body
     */
    public int of(ParserRuleContext context) {
        if (context == null) {
            return 1;
        }
        Counter counter = new Counter();
        counter.visit(context);
        return counter.complexity;
    }

    /** The counter of one body. */
    private static final class Counter {

        private int complexity = 1;

        void visit(ParseTree node) {
            if (node == null) {
                return;
            }
            if (node instanceof RustParser.IfExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.IfLetExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.MatchExpressionContext match) {
                complexity += armsOf(match);
            } else if (node instanceof RustParser.PredicateLoopExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.PredicatePatternLoopExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.IteratorLoopExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.InfiniteLoopExpressionContext) {
                complexity++;
            } else if (node instanceof RustParser.LazyBooleanExpressionContext) {
                complexity++;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                visit(node.getChild(i));
            }
        }

        /** The number of paths the arms of a match open. */
        private static int armsOf(RustParser.MatchExpressionContext match) {
            if (match.matchArms() == null) {
                return 0;
            }
            return match.matchArms().matchArm().size();
        }
    }
}
