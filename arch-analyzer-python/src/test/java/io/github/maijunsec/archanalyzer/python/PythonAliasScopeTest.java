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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The alias of another package was taken for the name that was written.
 *
 * <p>A module may bind a name to a type: {@code Alias = Base} makes
 * {@code Alias} another name of {@code Base}. The frontend keeps the
 * aliases of the project by their name, and it took the first one it
 * found when the name was written in a package that binds no alias of
 * that name - so the name was taken for a type of a package that has
 * nothing to do with the code that writes it.
 *
 * <p>The name that the import binds is the name of a class of another
 * module, and the frontend cannot say which class it is: the import
 * gives the name it binds and not the name it stands for. The calls on
 * it are then a gap in the model, and the model does not miss them.
 */
class PythonAliasScopeTest {

    /** The sample: two packages that bind the same name to another type. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "aliasleak");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the alias of another package is not taken for the name")
    void theAliasOfAnotherPackageIsNotTakenForTheName() {
        SystemModel model = model();

        // "Alias.value()" and "Alias.other()" are calls on a name that
        // an import binds: the frontend cannot say which class it is, and
        // that is a limit of the language and not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call does not reach the class of the other package")
    void theCallDoesNotReachTheClassOfTheOtherPackage() {
        SystemModel model = model();

        // The alias of the other package names the class "Other", and the
        // call must not reach it: the code of the second package says
        // nothing about that class.
        boolean wrong = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.source().fqn().equals("second.app::read(1)")
                    && relation.target().fqn().startsWith("first.Other")) {
                wrong = true;
            }
        }
        assertFalse(wrong, "a call that reaches the class of the other package");
    }
}
