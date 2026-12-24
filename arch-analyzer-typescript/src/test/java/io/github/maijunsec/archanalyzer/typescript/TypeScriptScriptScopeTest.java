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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A type of the project that no file imports.
 *
 * <p>The files of the sample are scripts: they have no import and no
 * export at the top level, so their declarations are global and one file
 * may use the type of another one without an import. The name is resolved
 * by the compiler, so the model holds the type and the member points at
 * it.
 */
class TypeScriptScriptScopeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "scripts");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the type of the other file is in the model")
    void theTypeOfTheOtherFileIsInTheModel() {
        SystemModel model = model();

        assertTrue(model.typeByFqn("scope.Shared").isPresent(),
                "the type of the other file is missing: " + model.types());
    }

    @Test
    @DisplayName("the member that uses it points at it")
    void theMemberThatUsesItPointsAtIt() {
        SystemModel model = model();
        PackageNode scope = model.packageByFqn("scope").orElseThrow();
        BehaviouralNode use = scope.members().stream()
                .filter(member -> member.simpleName().equals("use"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the package has no member use"));

        assertEquals(List.of("scope.Shared"), List.copyOf(use.parameterTypes()),
                "the type of the other file is not the type of the parameter");
    }

    @Test
    @DisplayName("the member depends on the type of the other file")
    void theMemberDependsOnTheTypeOfTheOtherFile() {
        SystemModel model = model();

        assertTrue(model.relations().stream()
                        .anyMatch(relation -> relation.kind() == RelationKind.REFER
                                && relation.source().fqn().equals("scope.use(1)")
                                && relation.target().fqn().equals("scope.Shared")),
                "the member does not depend on the type of the other file: " + model.relations());
    }
}
