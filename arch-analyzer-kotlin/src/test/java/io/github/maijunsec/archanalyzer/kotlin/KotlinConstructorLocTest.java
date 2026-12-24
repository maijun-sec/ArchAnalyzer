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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the length of the constructor of a class that declares none.
 *
 * <p>The body of the constructor is the initialiser block of the class, and
 * only that: the lines of the class are the lines of its members as well,
 * and counting them again would misreport the size of the class.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinConstructorLocTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "loc");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the constructor is the initialiser block and not the whole class")
    void boundsTheConstructorToTheInitialiserBlock() {
        SystemModel model = model();
        BehaviouralNode constructor = model.typeByFqn("_root.WithInit").orElseThrow()
                .memberByFqn("_root.WithInit.WithInit(0)");
        assertTrue(constructor.isConstructor(), "the class has no constructor");
        // The block holds three lines: "init {", the statement and the
        // closing brace.
        assertEquals(3, constructor.loc());
    }

    @Test
    @DisplayName("the lines of the class are not counted twice")
    void doesNotCountTheClassTwice() {
        SystemModel model = model();
        TypeNode type = model.typeByFqn("_root.WithInit").orElseThrow();
        BehaviouralNode constructor = type.memberByFqn("_root.WithInit.WithInit(0)");
        int classLoc = type.endLine() - type.startLine() + 1;
        assertTrue(classLoc > constructor.loc(),
                "the class holds " + classLoc + " lines and its constructor "
                        + constructor.loc());
    }
}
