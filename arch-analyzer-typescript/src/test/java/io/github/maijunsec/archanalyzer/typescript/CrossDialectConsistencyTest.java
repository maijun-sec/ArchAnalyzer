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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The same code, written in the dialects of the family, has to produce the
 * same numbers.
 *
 * <p>The samples of the test carry the same statements, the same
 * control structures and the same members. Every measure that does not
 * depend on the conventions of a language therefore has to come out equal:
 * the complexity, the depth of the nesting, the number of parameters, the
 * number of attributes and the weight of the type.
 *
 * <p>The length of a member is the one measure that cannot be compared, and
 * neither can the types of the parameters: a TypeScript source states them
 * and a JavaScript source does not.
 */
class CrossDialectConsistencyTest {

    private static final Path CROSS = Path.of("src", "test", "resources", "cross");

    @Test
    @DisplayName("the same code yields the same numbers in JavaScript and in TypeScript")
    void javascriptYieldsTheSameNumbers() {
        SystemModel typescript = new TypeScriptFrontend()
                .parse(ParseRequest.ofSources(List.of(CROSS)));
        SystemModel javascript = new JavaScriptFrontend()
                .parse(ParseRequest.ofSources(List.of(CROSS)));

        for (String name : List.of("Sample", "Helper")) {
            compare(typeNamed(typescript, name), typeNamed(javascript, name));
        }

        for (String name : List.of("run", "step")) {
            BehaviouralNode one = memberNamed(typeNamed(typescript, "Sample"), name);
            BehaviouralNode two = memberNamed(typeNamed(javascript, "Sample"), name);
            assertEquals(one.cyclomaticComplexity(), two.cyclomaticComplexity(),
                    "the complexity of " + name);
            assertEquals(one.maxNestingDepth(), two.maxNestingDepth(),
                    "the nesting of " + name);
            assertEquals(one.parameterTypes().size(), two.parameterTypes().size(),
                    "the parameters of " + name);
        }
    }

    /** The measures that do not depend on the conventions of a language. */
    private void compare(TypeNode typescript, TypeNode other) {
        String name = typescript.simpleName();
        assertEquals(typescript.fields().size(), other.fields().size(),
                "the number of attributes of " + name);
        assertEquals(typescript.members().size(), other.members().size(),
                "the number of members of " + name);
        assertEquals(weight(typescript), weight(other), "the weight of " + name);
    }

    private TypeNode typeNamed(SystemModel model, String name) {
        return model.types().stream()
                .filter(type -> type.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the sample has no type " + name));
    }

    private BehaviouralNode memberNamed(TypeNode type, String name) {
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + type.fqn() + " has no member " + name));
    }

    /** The sum of the complexities of the members, the weight of a type. */
    private int weight(TypeNode type) {
        int total = 0;
        for (BehaviouralNode member : type.members()) {
            total += member.cyclomaticComplexity();
        }
        return total;
    }
}
