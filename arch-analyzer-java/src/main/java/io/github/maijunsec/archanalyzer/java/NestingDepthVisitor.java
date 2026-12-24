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
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;

/**
 * Computes the deepest nesting of the control structures of a body.
 *
 * <p>A control structure that stands on its own has depth one, a control
 * structure inside it has depth two, and so on. A body without any control
 * structure has depth zero.
 *
 * <p>The catch clauses of a try block belong to that try block, because a catch
 * clause is an alternative to the try block rather than something nested
 * inside it.
 */
public final class NestingDepthVisitor extends VoidVisitorAdapter<Void> {

    private int depth;
    private int maxDepth;

    /** The deepest nesting of the control structures of a subtree. */
    public static int compute(Node node) {
        NestingDepthVisitor visitor = new NestingDepthVisitor();
        node.accept(visitor, null);
        return visitor.maxDepth;
    }

    /** Enters a control structure, one level deeper than the enclosing one. */
    private void enter() {
        depth++;
        if (depth > maxDepth) {
            maxDepth = depth;
        }
    }

    /** Leaves a control structure. */
    private void exit() {
        depth--;
    }

    @Override public void visit(IfStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(ForStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(ForEachStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(WhileStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(DoStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(SwitchStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }
    @Override public void visit(TryStmt n, Void arg) { enter(); super.visit(n, arg); exit(); }

    /** A catch clause is an alternative to the try block, not a deeper level. */
    @Override public void visit(CatchClause n, Void arg) { super.visit(n, arg); }
}
