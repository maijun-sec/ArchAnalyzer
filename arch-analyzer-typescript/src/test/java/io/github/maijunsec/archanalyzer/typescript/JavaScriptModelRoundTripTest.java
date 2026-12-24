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
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The model of a JavaScript project survives the trip through the form the
 * core reads.
 */
class JavaScriptModelRoundTripTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jsample");

    @Test
    @DisplayName("every measure of every entity survives the trip")
    void everyMeasureSurvives() {
        SystemModel original = new JavaScriptFrontend()
                .parse(ParseRequest.ofSources(List.of(SAMPLE)));
        DialectRoundTrip.assertEveryMeasureSurvives(original);
    }

    @Test
    @DisplayName("the members of a class of JavaScript are public")
    void theMembersOfAClassArePublic() {
        SystemModel original = new JavaScriptFrontend()
                .parse(ParseRequest.ofSources(List.of(SAMPLE)));
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        // JavaScript has no access levels, so a member of a class is read
        // from everywhere the class itself is read, and it is public. The
        // hash in front of a name is the one thing the language keeps to
        // itself.
        for (TypeNode type : reloaded.types()) {
            for (BehaviouralNode member : type.members()) {
                assertEquals(Visibility.PUBLIC, member.visibility(),
                        "the visibility of " + member.fqn());
            }
            for (StructuralNode field : type.fields()) {
                Visibility expected = field.simpleName().startsWith("#")
                        ? Visibility.PRIVATE
                        : Visibility.PUBLIC;
                assertEquals(expected, field.visibility(),
                        "the visibility of " + field.fqn());
            }
        }

        // The type that a member gives back is a fact of its own, and it
        // survives the trip: the compiler knows the type a constructor gives.
        BehaviouralNode constructor = reloaded.typeByFqn("shop.Product").orElseThrow()
                .memberByFqn("shop.Product.constructor(3)");
        assertEquals("shop.Product", constructor.returnTypeFqn());
    }
}
