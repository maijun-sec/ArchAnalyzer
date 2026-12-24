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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the sealed class.
 *
 * <p>A sealed class cannot be created: only the classes that extend it in
 * the same file can, and the language names them. The model therefore holds
 * an abstract type and no constructor for it.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinSealedClassTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sealed");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("a sealed class is abstract")
    void treatsTheSealedClassAsAbstract() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("_root.Shape").orElseThrow().isAbstract(),
                "the sealed class is not abstract");
    }

    @Test
    @DisplayName("a sealed class has no constructor")
    void writesNoConstructorForTheSealedClass() {
        SystemModel model = model();
        assertNull(model.typeByFqn("_root.Shape").orElseThrow()
                .memberByFqn("_root.Shape.Shape(0)"), "the sealed class got a constructor");
    }

    @Test
    @DisplayName("the classes that extend the sealed class are types of their own")
    void keepsTheSubclasses() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("_root.Shape.Circle").isPresent(), "the subclass is missing");
        assertTrue(model.typeByFqn("_root.Shape.Square").isPresent(), "the subclass is missing");
    }
}
