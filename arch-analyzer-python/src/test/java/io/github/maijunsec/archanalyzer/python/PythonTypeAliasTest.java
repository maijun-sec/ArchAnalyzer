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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A name that stands for a type is the type behind it.
 *
 * <p>A module may bind a name to a type: {@code Alias = Base} makes
 * {@code Alias} another name of {@code Base}. The frontend used to look for
 * the name among the types of the project, fail, and count the base class
 * as a gap of the model. The methods of the base class were lost with it,
 * so every call to one of them was a gap as well.
 *
 * <p>The name is followed where the module that binds it stands, and the
 * walk ends when it comes back to a name it has already been: two names
 * that stand for each other say nothing about a type.
 */
class PythonTypeAliasTest {

    private static final Path ALIASES = Path.of("src", "test", "resources", "aliases");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(ALIASES)));
    }

    @Test
    @DisplayName("the class that derives from an alias derives from the type behind it")
    void theClassDerivesFromTheTypeBehindTheAlias() {
        SystemModel model = model();

        // "class ThroughAlias(Alias)" derives from the class that the
        // module binds the name to. The base class is counted and resolved.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the method of the base class is reached through the alias")
    void theMethodOfTheBaseClassIsReachedThroughTheAlias() {
        SystemModel model = model();

        // "self.greet()" reaches the method that the class inherits.
        BehaviouralNode caller = model.typeByFqn("data.ThroughAlias").orElseThrow()
                .memberByFqn("data.ThroughAlias.call(0)");
        assertEquals(Set.of("data.Base.greet(0)"), caller.calledMethods());
    }
}
