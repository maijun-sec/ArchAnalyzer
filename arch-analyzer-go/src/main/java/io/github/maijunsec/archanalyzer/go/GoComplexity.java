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

import io.github.maijunsec.archanalyzer.go.antlr.GoParser;

/**
 * Counts the complexity and the nesting of a Go body.
 *
 * <p>The complexity is one plus the number of decision points, with the
 * standard definition: the branches, the loops, the cases of a switch, the
 * cases of a select and the short circuit operators.
 *
 * <p>The nesting is the depth of the control structures that are nested in
 * one another. A body without any control structure has a depth of zero, and
 * a control structure that stands on its own has a depth of one.
 *
 * <p>The count is made before the member exists, because the complexity is
 * part of the member when it is created.
 */
final class GoComplexity {

    /** The complexity and the nesting of a body. */
    record Counts(int complexity, int maxNesting) {
    }

    private GoComplexity() {
    }

    /** Counts the complexity and the nesting of a body. */
    static Counts of(GoParser.BlockContext body) {
        Counter counter = new Counter();
        counter.visit(body, 0);
        return new Counts(counter.complexity, counter.maxNesting);
    }

    /** The counter of one body. */
    private static final class Counter {

        private int complexity = 1;
        private int maxNesting;

        void visit(org.antlr.v4.runtime.tree.ParseTree node, int depth) {
            if (node == null) {
                return;
            }
            int here = depth;
            if (node instanceof GoParser.IfStmtContext) {
                complexity++;
                here = depth + 1;
            } else if (node instanceof GoParser.ForStmtContext) {
                complexity++;
                here = depth + 1;
            } else if (node instanceof GoParser.SwitchStmtContext) {
                here = depth + 1;
            } else if (node instanceof GoParser.SelectStmtContext) {
                here = depth + 1;
            } else if (node instanceof GoParser.ExprCaseClauseContext clause) {
                complexity += casesOf(clause.exprSwitchCase());
            } else if (node instanceof GoParser.TypeCaseClauseContext clause) {
                complexity += typesOf(clause.typeSwitchCase());
            } else if (node instanceof GoParser.CommClauseContext) {
                complexity++;
            } else if (node instanceof GoParser.ExpressionContext expression) {
                if (expression.LOGICAL_AND() != null) {
                    complexity++;
                }
                if (expression.LOGICAL_OR() != null) {
                    complexity++;
                }
            }
            if (here > maxNesting) {
                maxNesting = here;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                visit(node.getChild(i), here);
            }
        }

        /** The number of paths a case of a switch opens. */
        private static int casesOf(GoParser.ExprSwitchCaseContext context) {
            if (context == null) {
                return 0;
            }
            if (context.expressionList() == null) {
                // The default case: one path of its own.
                return 1;
            }
            return Math.max(context.expressionList().expression().size(), 1);
        }

        /** The number of paths a case of a type switch opens. */
        private static int typesOf(GoParser.TypeSwitchCaseContext context) {
            if (context == null) {
                return 0;
            }
            if (context.typeList() == null) {
                return 1;
            }
            return Math.max(context.typeList().type_().size(), 1);
        }
    }
}
