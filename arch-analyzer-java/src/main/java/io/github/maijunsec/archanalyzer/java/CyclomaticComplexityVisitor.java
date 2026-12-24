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

package io.github.maijunsec.archanalyzer.java;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;

/**
 * Counts cyclomatic complexity with the standard definition: one plus the number
 * of decision points.
 *
 * <p>The counted constructs are the ones that introduce an alternative path:
 * branches, loops, switch entries, catch clauses, the ternary operator and the
 * short-circuit operators.
 *
 * <p>A try block is not a decision point of its own: the catch clauses
 * beside it are the alternatives to the block, and they are counted. This is
 * the definition the metric definitions of this repository write down, and
 * the one the other frontends follow.
 */
public final class CyclomaticComplexityVisitor extends VoidVisitorAdapter<Void> {

    private int complexity = 1;

    /** The complexity of a subtree. */
    public static int compute(Node node) {
        CyclomaticComplexityVisitor visitor = new CyclomaticComplexityVisitor();
        node.accept(visitor, null);
        return visitor.complexity;
    }

    @Override public void visit(IfStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ForEachStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(WhileStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(DoStmt n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(CatchClause n, Void arg) { complexity++; super.visit(n, arg); }
    @Override public void visit(ConditionalExpr n, Void arg) { complexity++; super.visit(n, arg); }

    @Override
    public void visit(SwitchStmt n, Void arg) {
        countEntries(n.getEntries());
        super.visit(n, arg);
    }

    /**
     * A switch expression is a different node than a switch statement, and
     * it is the modern way of writing a switch. Its cases are decision
     * points just like the cases of a statement are.
     */
    @Override
    public void visit(SwitchExpr n, Void arg) {
        countEntries(n.getEntries());
        super.visit(n, arg);
    }

    /** The cases of a switch, whether it is a statement or an expression. */
    private void countEntries(NodeList<SwitchEntry> entries) {
        for (SwitchEntry entry : entries) {
            complexity += entry.getLabels().size();
            // A fall-through entry with statements but no label still adds a path.
            if (entry.getLabels().isEmpty() && !entry.getStatements().isEmpty()) {
                complexity++;
            }
            // The guard of a pattern case is a condition of its own.
            if (entry.getGuard().isPresent()) {
                complexity++;
            }
        }
    }

    @Override
    public void visit(BinaryExpr n, Void arg) {
        if (n.getOperator() == BinaryExpr.Operator.AND
                || n.getOperator() == BinaryExpr.Operator.OR) {
            complexity++;
        }
        super.visit(n, arg);
    }
}
