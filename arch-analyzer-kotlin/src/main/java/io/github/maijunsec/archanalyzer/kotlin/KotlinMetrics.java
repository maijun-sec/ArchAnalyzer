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

package io.github.maijunsec.archanalyzer.kotlin;

import org.jetbrains.kotlin.com.intellij.psi.PsiElement;
import org.jetbrains.kotlin.lexer.KtTokens;
import org.jetbrains.kotlin.psi.KtBinaryExpression;
import org.jetbrains.kotlin.psi.KtCatchClause;
import org.jetbrains.kotlin.psi.KtDoWhileExpression;
import org.jetbrains.kotlin.psi.KtForExpression;
import org.jetbrains.kotlin.psi.KtIfExpression;
import org.jetbrains.kotlin.psi.KtSafeQualifiedExpression;
import org.jetbrains.kotlin.psi.KtTryExpression;
import org.jetbrains.kotlin.psi.KtWhenEntry;
import org.jetbrains.kotlin.psi.KtWhenExpression;
import org.jetbrains.kotlin.psi.KtWhileExpression;

/**
 * The two syntactic measures that only the frontend can compute: the
 * complexity of a body and the depth of its nesting.
 *
 * <p>The definitions are the ones of the Java frontend, so that the same code
 * written in two languages comes out with the same numbers. A branch, a loop,
 * a catch clause, a conditional expression and the short-circuit operators add
 * one path each.
 *
 * <p>Kotlin adds two constructs that Java does not have: the safe call
 * operator, which is a branch on the receiver, and the elvis operator, which
 * is the conditional expression of the language.
 *
 * <p>A try block is not a decision point of its own: the catch clauses beside
 * it are the alternatives to the block, so it is the catch that is counted
 * and not the try. The try still opens a level of nesting.
 */
final class KotlinMetrics {

    private KotlinMetrics() {
    }

    /** A visitor over the elements of a tree. */
    private interface Visitor {
        void visit(PsiElement element);
    }

    /**
     * The complexity of a body: one plus the number of its decision points.
     *
     * @param body the body of a member, null when it has none
     * @return the complexity
     */
    static int complexity(PsiElement body) {
        if (body == null) {
            return 1;
        }
        int[] decisions = {0};
        walk(body, element -> {
            if (element instanceof KtIfExpression
                    || element instanceof KtForExpression
                    || element instanceof KtWhileExpression
                    || element instanceof KtDoWhileExpression
                    || element instanceof KtSafeQualifiedExpression
                    || element instanceof KtCatchClause) {
                decisions[0]++;
            } else if (element instanceof KtWhenExpression when) {
                decisions[0] += branchesOf(when);
            } else if (element instanceof KtBinaryExpression binary) {
                if (isShortCircuit(binary) || isElvis(binary)) {
                    decisions[0]++;
                }
            }
        });
        return 1 + decisions[0];
    }

    /**
     * The number of paths a {@code when} expression opens.
     *
     * <p>Every condition of an entry is a path of its own, and the entry that
     * holds everything else - the {@code else} of the language - is one path
     * as well. This is the same count the Java frontend makes for the entries
     * of a switch.
     */
    private static int branchesOf(KtWhenExpression when) {
        int branches = 0;
        for (KtWhenEntry entry : when.getEntries()) {
            int conditions = entry.getConditions().length;
            if (conditions == 0) {
                // The entry that catches everything else.
                branches++;
            } else {
                branches += conditions;
            }
        }
        return branches;
    }

    /** Whether the operator of the expression is one of the short-circuit ones. */
    private static boolean isShortCircuit(KtBinaryExpression binary) {
        return KtTokens.ANDAND.equals(binary.getOperationToken())
                || KtTokens.OROR.equals(binary.getOperationToken());
    }

    /** Whether the operator of the expression is the elvis operator. */
    private static boolean isElvis(KtBinaryExpression binary) {
        return KtTokens.ELVIS.equals(binary.getOperationToken());
    }

    /**
     * The deepest nesting of the control structures of a body.
     *
     * <p>A control structure that stands on its own has depth one, a control
     * structure inside it has depth two, and so on. A body without any control
     * structure has depth zero.
     *
     * <p>The catch clauses of a try block belong to that try block, because a
     * catch clause is an alternative to the try block rather than something
     * nested inside it.
     *
     * @param body the body of a member, null when it has none
     * @return the depth of the nesting
     */
    static int nesting(PsiElement body) {
        return body == null ? 0 : nestingOf(body, 0);
    }

    /**
     * The deepest nesting of a subtree, one level deeper than its enclosing one.
     *
     * <p>Only a control structure opens a level. Everything else - a block, a
     * lambda, the body of a catch clause - keeps the level it is in.
     */
    private static int nestingOf(PsiElement element, int depth) {
        int deepest = depth;
        for (PsiElement child = element.getFirstChild(); child != null;
                child = child.getNextSibling()) {
            int childDepth = isControlStructure(child) ? depth + 1 : depth;
            deepest = Math.max(deepest, nestingOf(child, childDepth));
        }
        return deepest;
    }

    /**
     * Whether the element is a control structure.
     *
     * <p>A catch clause is not one of them: it belongs to the try block around
     * it.
     */
    private static boolean isControlStructure(PsiElement element) {
        return element instanceof KtIfExpression
                || element instanceof KtForExpression
                || element instanceof KtWhileExpression
                || element instanceof KtDoWhileExpression
                || element instanceof KtWhenExpression
                || element instanceof KtTryExpression;
    }

    /**
     * Walks a tree, visiting every element of it once.
     */
    private static void walk(PsiElement element, Visitor visitor) {
        if (element == null) {
            return;
        }
        visitor.visit(element);
        for (PsiElement child = element.getFirstChild(); child != null;
                child = child.getNextSibling()) {
            walk(child, visitor);
        }
    }
}
