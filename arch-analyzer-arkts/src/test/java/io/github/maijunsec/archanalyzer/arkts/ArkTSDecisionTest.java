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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The constructs that are decision points.
 *
 * <p>The definition is the one the metric definitions of this repository
 * write down: one plus the decision points, and a decision point is a branch,
 * a loop, a case, a catch clause, the ternary expression or a short-circuit
 * operator. A try block is not one of them, because the catch clauses beside
 * it are the alternatives to the block.
 *
 * <p>The eight frontends agree on this, and every one of them holds a test
 * of its own that says so. The test was written because three of them did
 * not: the TypeScript family counted the try block and the switch statement
 * of its own, and Kotlin counted the try block, so the same code came out
 * with a different complexity in three of the eight languages.
 */
class ArkTSDecisionTest {

    private static final Path DECISIONS = Path.of("src", "test", "resources", "arkts-decisions");

    private static SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(DECISIONS)));
    }

    @Test
    @DisplayName("a branch and a short circuit are decision points")
    void countsTheBranches() {
        // One base, the branch and the short circuit.
        assertEquals(3, complexity("guarded"));
    }

    @Test
    @DisplayName("the conditional expression is a decision point")
    void countsTheTernary() {
        // One base and the ternary.
        assertEquals(2, complexity("chosen"));
    }

    @Test
    @DisplayName("every case of a switch is a decision point")
    void countsTheCases() {
        // One base, the two cases and the default.
        assertEquals(4, complexity("counted"));
    }

    @Test
    @DisplayName("the catch clause is the decision point of a try")
    void countsTheCatchClauses() {
        // One base, the branch and the catch clause. The try block itself is
        // not a decision point. ArkTS allows only one catch clause beside a
        // try, so the sample holds one and the complexity is three.
        assertEquals(3, complexity("guardedByTry"));
    }

    /** The complexity of the member with the given simple name. */
    private static int complexity(String name) {
        SystemModel model = model();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (simpleNameOf(member.fqn()).equals(name)) {
                    return member.cyclomaticComplexity();
                }
            }
        }
        for (BehaviouralNode member : model.types().stream()
                .flatMap(type -> type.members().stream()).toList()) {
            if (simpleNameOf(member.fqn()).equals(name)) {
                return member.cyclomaticComplexity();
            }
        }
        throw new AssertionError("the model has no member " + name);
    }

    /** The name of a member without its package and without its arity. */
    private static String simpleNameOf(String fqn) {
        String head = fqn;
        int at = head.indexOf('(');
        if (at >= 0) {
            head = head.substring(0, at);
        }
        int dot = head.lastIndexOf('.');
        return dot < 0 ? head : head.substring(dot + 1);
    }
}
