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
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;

import java.util.ArrayList;
import java.util.List;

/**
 * Extracts the chains of calls that a body performs.
 *
 * <p>A chain is a call that is made on the result of another call, as in
 * {@code a.b().c()}. Such a chain spreads one request over several objects,
 * which is what the core counts as a message chain.
 */
public final class CallChainExtractor {

    private CallChainExtractor() {
    }

    /**
     * The chains of calls in a body.
     *
     * <p>Every chain is the list of the qualified names of the calls that form
     * it, the receiver of the chain first. A chain whose calls cannot all be
     * resolved is left out, because an unresolved call has no qualified name.
     */
    public static List<List<String>> extract(Node body) {
        List<List<String>> chains = new ArrayList<>();
        if (body == null) {
            return chains;
        }
        for (MethodCallExpr call : body.findAll(MethodCallExpr.class)) {
            if (receiverOf(call) == null || isPartOfLongerChain(call)) {
                continue;
            }
            List<String> chain = chainOf(call);
            if (chain != null) {
                chains.add(chain);
            }
        }
        return chains;
    }

    /**
     * The qualified names of the calls of the chain that ends in the given call.
     *
     * <p>The chain is walked from the outermost call down to its receiver, so
     * the names come out in the order in which the calls are written.
     */
    private static List<String> chainOf(MethodCallExpr call) {
        List<String> chain = new ArrayList<>();
        MethodCallExpr current = call;
        while (current != null) {
            String qualifiedName = qualifiedNameOf(current);
            if (qualifiedName == null) {
                // One unresolved call leaves the whole chain unknown.
                return null;
            }
            chain.add(0, qualifiedName);
            current = receiverOf(current);
        }
        return chain.size() > 1 ? chain : null;
    }

    /** The call that produces the receiver of the given call, if there is one. */
    private static MethodCallExpr receiverOf(MethodCallExpr call) {
        Expression scope = unwrap(call.getScope().orElse(null));
        return scope instanceof MethodCallExpr receiver ? receiver : null;
    }

    /** The expression behind parentheses and casts. */
    private static Expression unwrap(Expression expression) {
        Expression current = expression;
        while (current != null) {
            if (current instanceof EnclosedExpr enclosed) {
                current = enclosed.getInner();
            } else if (current instanceof CastExpr cast) {
                current = cast.getExpression();
            } else {
                break;
            }
        }
        return current;
    }

    /** Whether the given call is only part of a chain that starts further out. */
    private static boolean isPartOfLongerChain(MethodCallExpr call) {
        Node parent = call.getParentNode().orElse(null);
        if (!(parent instanceof MethodCallExpr outer)) {
            return false;
        }
        return unwrap(outer.getScope().orElse(null)) == call;
    }

    /** The qualified name of the called method, or null when it is unresolved. */
    private static String qualifiedNameOf(MethodCallExpr call) {
        try {
            ResolvedMethodDeclaration declaration = call.resolve();
            return declaration.getQualifiedName();
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
