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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parameter that a method names "cls" was taken for the class of the
 * method.
 *
 * <p>"cls" names the class of a class method, and a parameter of that name
 * takes the place of the class: "def register(self, cls: type[VersionControl])"
 * holds a class in "cls", and "cls.name" reads the member of that class. The
 * frontend took "cls" for the class that holds the method, looked for the
 * member in it, did not find it, and counted the read as a gap in the model -
 * and the model does not miss it: the class of the parameter holds the
 * member.
 */
class PythonClsParameterTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "clsparam");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the read of the member of the class of the parameter is not a gap")
    void theReadOfTheMemberOfTheClassOfTheParameterIsNotAGap() {
        SystemModel model = model();

        // "cls.name" reads the member of the class that the parameter
        // holds, and the model holds it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved fields: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the read reaches the member of the class of the parameter")
    void theReadReachesTheMemberOfTheClassOfTheParameter() {
        SystemModel model = model();

        // The read reaches the member that the class declares, and not
        // nothing at all.
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.target().fqn()
                            .equals("shop.VersionControl.name")
                    && relation.source().fqn().contains("register")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the member of the class: "
                + model.relations());
    }

    @Test
    @DisplayName("the class method still reads the class")
    void theClassMethodStillReadsTheClass() {
        SystemModel model = model();

        // "cls" is the class of a class method that takes no parameter of
        // that name, and "cls.name" reads the member of the class.
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.target().fqn()
                            .equals("shop.VersionControl.name")
                    && relation.source().fqn().contains("label")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the member of the class: "
                + model.relations());
    }
}
