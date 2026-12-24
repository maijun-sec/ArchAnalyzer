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

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The constructs that shape the flow of a body.
 *
 * <p>The audit of the frontends named three of them: a "with" that opened
 * no block, an "await" that was not a decision point and a lambda whose
 * body was counted as the complexity of the member that holds it. A
 * "with" is a level of nesting in Python, an "await" is a point where the
 * flow of the body waits, and the body of a lambda is a callable of its
 * own.
 *
 * <p>The sample holds a class attribute that an augmented assignment adds
 * to as well: an augmented assignment writes the attribute of the class
 * all the same.
 */
class PythonControlFlowTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "controlflow");

    private static SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a with opens a block of its own")
    void aWithOpensABlockOfItsOwn() {
        // The branch and the "with" that stands inside it: two levels.
        assertEquals(2, nesting("read"));
    }

    @Test
    @DisplayName("an await is a decision point")
    void anAwaitIsADecisionPoint() {
        // One base, the "await" and the branch.
        assertEquals(3, complexity("fetch"));
    }

    @Test
    @DisplayName("the body of a lambda is not a decision point of the member that holds it")
    void theBodyOfALambdaIsNotADecisionPoint() {
        // One base and the branch. The ternary of the lambda is a decision
        // point of the lambda and not of the member that holds it.
        assertEquals(2, complexity("pick"));
    }

    @Test
    @DisplayName("the class holds the attribute that an augmented assignment adds to")
    void theClassHoldsTheAttributeOfAnAugmentedAssignment() {
        Set<String> attributes = attributes();
        assertTrue(attributes.contains("read_count"),
                "the class holds no attribute of the augmented assignment: " + attributes);
    }

    /** The complexity of the member with the given simple name. */
    private static int complexity(String name) {
        return member(name).cyclomaticComplexity();
    }

    /** The depth of the deepest block of the member with the given simple name. */
    private static int nesting(String name) {
        return member(name).maxNestingDepth();
    }

    /** The member with the given simple name. */
    private static BehaviouralNode member(String name) {
        SystemModel model = model();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (simpleNameOf(member.fqn()).equals(name)) {
                    return member;
                }
            }
        }
        for (BehaviouralNode member : model.types().stream()
                .flatMap(type -> type.members().stream()).toList()) {
            if (simpleNameOf(member.fqn()).equals(name)) {
                return member;
            }
        }
        throw new AssertionError("the model has no member " + name);
    }

    /** The attributes of the class of the sample. */
    private static Set<String> attributes() {
        TypeNode type = model().typeByFqn("_root.Reader").orElseThrow();
        return type.fields().stream()
                .map(StructuralNode::simpleName)
                .collect(Collectors.toSet());
    }

    /** The name of a member without its package and without its arity. */
    private static String simpleNameOf(String fqn) {
        String head = fqn;
        int at = head.indexOf("(");
        if (at >= 0) {
            head = head.substring(0, at);
        }
        int dot = head.lastIndexOf(".");
        return dot < 0 ? head : head.substring(dot + 1);
    }
}
