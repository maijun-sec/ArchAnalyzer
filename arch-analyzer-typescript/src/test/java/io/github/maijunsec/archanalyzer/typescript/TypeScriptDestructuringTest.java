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
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The names that a destructuring binds.
 *
 * <p>A destructuring takes an object apart, and every name it takes apart is
 * a name of its own: the declaration of a pair of names is not one name but
 * two. The frontend read the declaration and kept no name at all, so the
 * names that the destructuring bound were nowhere in the model: the member
 * that reads them reached no variable of the file scope, and the coupling of
 * the program was smaller than the program has.
 *
 * <p>The test was written because of that, and it says what the names are
 * worth: they are variables of the file scope, the compiler knows the type
 * of every one of them, and the member that reads them reaches them.
 */
class TypeScriptDestructuringTest {

    private static final Path TYPESCRIPT = Path.of("src", "test", "resources", "destructuring");
    private static final Path JAVASCRIPT = Path.of("src", "test", "resources", "jdestructuring");

    @Test
    @DisplayName("a destructuring binds several names of the file scope")
    void aDestructuringBindsSeveralNamesOfTheFileScope() {
        SystemModel model = model(new TypeScriptFrontend(), TYPESCRIPT);
        List<String> names = names(model, "destructuring");
        assertTrue(names.contains("first"), "the names of the package: " + names);
        assertTrue(names.contains("second"), "the names of the package: " + names);
    }

    @Test
    @DisplayName("the name that a destructuring binds knows the type of its value")
    void theNameThatADestructuringBindsKnowsTheTypeOfItsValue() {
        SystemModel model = model(new TypeScriptFrontend(), TYPESCRIPT);
        assertEquals("destructuring.Money", field(model, "destructuring", "first").typeFqn(),
                "the type of the name that the destructuring binds");
    }

    @Test
    @DisplayName("the member that reads the names of a destructuring reaches them")
    void theMemberThatReadsTheNamesOfADestructuringReachesThem() {
        SystemModel model = model(new TypeScriptFrontend(), TYPESCRIPT);
        assertEquals(List.of("destructuring.first", "destructuring.second"),
                globalsOf(model, "destructuring.Reader.read(0)"),
                "the globals that the member reaches");
    }

    @Test
    @DisplayName("a destructuring opens no path of its own")
    void aDestructuringOpensNoPathOfItsOwn() {
        SystemModel model = model(new TypeScriptFrontend(), TYPESCRIPT);
        // One base and nothing else.
        assertEquals(1, complexity(model, "read"));
    }

    @Test
    @DisplayName("JavaScript binds the names of a destructuring as well")
    void javaScriptBindsTheNamesOfADestructuringAsWell() {
        SystemModel model = model(new JavaScriptFrontend(), JAVASCRIPT);
        List<String> names = names(model, "jdestructuring");
        assertTrue(names.contains("first"), "the names of the package: " + names);
        assertTrue(names.contains("second"), "the names of the package: " + names);
        assertEquals("jdestructuring.Money", field(model, "jdestructuring", "first").typeFqn(),
                "the type of the name that the destructuring binds");
        assertEquals(List.of("jdestructuring.first", "jdestructuring.second"),
                globalsOf(model, "jdestructuring.Reader.read(0)"),
                "the globals that the member reaches");
    }

    /** The model of a sample. */
    private static SystemModel model(SourceFrontend frontend, Path sample) {
        return frontend.parse(ParseRequest.ofSources(List.of(sample)));
    }

    /** The names of the variables of the file scope of a package. */
    private static List<String> names(SystemModel model, String packageFqn) {
        PackageNode pkg = model.packageByFqn(packageFqn).orElseThrow(
                () -> new AssertionError("the model has no package " + packageFqn));
        return pkg.fields().stream().map(StructuralNode::simpleName).toList();
    }

    /** The variable of the file scope that carries the given name. */
    private static StructuralNode field(SystemModel model, String packageFqn, String name) {
        PackageNode pkg = model.packageByFqn(packageFqn).orElseThrow(
                () -> new AssertionError("the model has no package " + packageFqn));
        return pkg.fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the package " + packageFqn + " holds no variable " + name));
    }

    /** The globals that a member reaches. */
    private static List<String> globalsOf(SystemModel model, String memberFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .filter(relation -> relation.source().fqn().equals(memberFqn))
                .map(relation -> relation.target().fqn())
                .sorted()
                .toList();
    }

    /** The complexity of the member with the given simple name. */
    private static int complexity(SystemModel model, String name) {
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.simpleName().equals(name)) {
                    return member.cyclomaticComplexity();
                }
            }
        }
        throw new AssertionError("the model has no member " + name);
    }
}
