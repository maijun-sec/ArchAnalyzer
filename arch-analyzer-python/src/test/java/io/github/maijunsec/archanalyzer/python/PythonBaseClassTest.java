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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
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
 * A base class of another module is not a gap of the model.
 *
 * <p>The base classes of the standard library are not part of the model of a
 * project, and the frontend has to know that before it looks for them. It
 * knows it from the import statement of the module: the name of a base class
 * that the module imports comes from another module.
 *
 * <p>The name of a base class may carry the module it comes from, as
 * {@code abc.ABC} does, and it may carry the type arguments of a generic
 * type, as {@code Generic[RT, CT]} does. The frontend used to drop both, and
 * to look for the simple name alone: a base class of the standard library
 * was then a name that the model did not hold, and it was counted as a gap.
 *
 * <p>An import inside a block of the module binds a name of the module all
 * the same, and the extractor used to leave it out. A base class that the
 * module imports in a {@code try} was then a name that nothing defined.
 */
class PythonBaseClassTest {

    private static final Path BASES = Path.of("src", "test", "resources", "bases");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(BASES)));
    }

    @Test
    @DisplayName("the base class of another module is not a gap of the model")
    void theBaseClassOfAnotherModuleIsNotAGap() {
        SystemModel model = model();

        // Only the base class that no module of the project holds is a gap.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(Set.of("MissingBase"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.INHERIT)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the base class of the project is found through its module")
    void theBaseClassOfTheProjectIsFoundThroughItsModule() {
        SystemModel model = model();

        // "class OfProject(models.Base)" derives from the class of the
        // module "models", and not from a class that has the same simple
        // name and comes from somewhere else. The package of the model is
        // the directory the file lives in, so the class is "data.Base".
        TypeNode type = model.typeByFqn("data.OfProject").orElseThrow();
        assertEquals(Set.of("data.Base"),
                type.superTypes().stream()
                        .map(superType -> superType.fqn())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the base class of the standard library is not looked for")
    void theBaseClassOfTheStandardLibraryIsNotLookedFor() {
        SystemModel model = model();

        // The classes that derive from the standard library have no
        // ancestor in the model, and the model does not miss one.
        for (String name : List.of("data.Qualified", "data.Parameterized",
                "data.OfAlias", "data.OfBuiltin", "data.OfConditional")) {
            TypeNode type = model.typeByFqn(name).orElseThrow();
            assertTrue(type.superTypes().isEmpty(), name + " has an ancestor");
        }
    }

    @Test
    @DisplayName("the method of the base class of the project is reached")
    void theMethodOfTheBaseClassOfTheProjectIsReached() {
        SystemModel model = model();

        // The call "self.greet()" of the class that derives from the class
        // of the module "models" reaches the method of that class.
        BehaviouralNode caller = model.typeByFqn("data.Caller").orElseThrow()
                .memberByFqn("data.Caller.greet_loudly(0)");
        assertEquals(Set.of("data.Base.greet(0)"), caller.calledMethods());
    }
}
