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
 * The type that a guard gives the object is the type of the value that is
 * written to an attribute.
 *
 * <p>A guard says what the object it tests is: "isinstance(image, Dib)" says
 * that the image is a bitmap, and the attribute that the image is written to
 * holds a bitmap. The frontend looked for the type of the attribute in the
 * parameter of the constructor, and the parameter of the constructor may
 * hold more than one type: "image: Image | Dib" is an image or a bitmap.
 * The frontend took the first of them, and the call of a member that only
 * the bitmap has was counted as a gap in the model - and the model does not
 * miss it: the window holds a bitmap.
 *
 * <p>The guard alone does not say it either: the body of the "if" gives the
 * name another value, and the two branches have to agree before the code
 * that follows the "if" sees the narrowed type.
 */
class PythonNarrowedWriteTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "narrowwrite");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the attribute holds what the guard says the value is")
    void theAttributeHoldsWhatTheGuardSaysTheValueIs() {
        SystemModel model = model();

        TypeNode window = model.typeByFqn("shop.ImageWindow").orElseThrow();
        StructuralNode image = null;
        for (StructuralNode field : window.fields()) {
            if ("image".equals(field.simpleName())) {
                image = field;
            }
        }
        assertTrue(image != null, "the model holds no attribute image");
        assertEquals("shop.Dib", image.typeFqn(),
                "the type of the attribute: " + image.typeFqn());
    }

    @Test
    @DisplayName("the call of a member that only the narrowed type holds is resolved")
    void theCallOfAMemberThatOnlyTheNarrowedTypeHoldsIsResolved() {
        SystemModel model = model();

        boolean call = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.source().fqn().equals("shop.ImageWindow.repair(0)")
                    && relation.target().fqn().equals("shop.Dib.draw(2)")) {
                call = true;
            }
        }
        assertTrue(call, "the call of the draw: " + model.relations());
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
