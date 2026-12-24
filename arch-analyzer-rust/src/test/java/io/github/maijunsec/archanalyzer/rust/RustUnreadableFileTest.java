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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of a file the grammar cannot read.
 *
 * <p>A file that the grammar cannot read is a gap in the analysis and not the
 * end of it: the frontend reads the other files of the project, and the
 * declaration it could not read is left out of the model.
 */
class RustUnreadableFileTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "unreadable");

    /** The model of the sample program. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    void theFileThatCanBeReadIsStillMeasured() {
        SystemModel model = model();
        TypeNode readable = model.types().stream()
                .filter(t -> t.simpleName().equals("Readable"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the readable file was not read"));
        // The file is a module of the crate, so its package is the crate
        // and the name of the file.
        assertEquals("unreadable.readable.Readable", readable.fqn());
        // The function is a free function of the module, so it is a
        // member of the package and not a member of the type.
        PackageNode module = model.packageByFqn("unreadable.readable").orElseThrow();
        assertTrue(module.members().stream()
                .anyMatch(m -> m.simpleName().equals("helper")),
                "the function of the readable file was not read");
    }

    @Test
    void theDeclarationThatCouldNotBeReadIsLeftOut() {
        SystemModel model = model();
        Set<String> names = new LinkedHashSet<>();
        for (TypeNode type : model.types()) {
            names.add(type.simpleName());
        }
        assertTrue(names.contains("Readable"), "the readable file is in the model");
        assertTrue(!names.contains("Unreadable"),
                "a structure whose declaration could not be read is not in the model");
    }

    @Test
    void everyMemberOfTheModelHasAName() {
        SystemModel model = model();
        List<String> nameless = new ArrayList<>();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.simpleName() == null || member.fqn() == null) {
                    nameless.add(pkg.fqn());
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.simpleName() == null || member.fqn() == null) {
                    nameless.add(type.fqn());
                }
            }
        }
        assertEquals(List.of(), nameless, "a member without a name is in the model");
    }

    @Test
    void theFieldsOfTheModelAreNamedAsWell() {
        SystemModel model = model();
        for (TypeNode type : model.types()) {
            for (StructuralNode field : type.fields()) {
                assertNotNull(field.simpleName(), "a field without a name is in the model");
            }
        }
    }
}