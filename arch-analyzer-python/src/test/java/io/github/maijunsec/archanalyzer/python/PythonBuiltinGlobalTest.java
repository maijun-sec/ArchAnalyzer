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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name of the builtins of the language is not a global of another module.
 *
 * <p>Python writes its builtins into the interpreter: there is no Python
 * source for "repr" or "dict". A body that reads such a name reads the
 * builtin of the language, and the tool read it as the one global of that
 * name in the whole project - so the edge pointed at a global variable of
 * another module that the code never touches.
 */
class PythonBuiltinGlobalTest {

    /** The sample: the names of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "globalshadow");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the read of a builtin is not a global of another module")
    void theReadOfABuiltinIsNotAGlobalOfAnotherModule() {
        SystemModel model = model();

        // "repr(value)" reads the builtin of the language, and not the
        // global "repr" that the module "names" holds.
        List<Relation> globals = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .toList();
        assertTrue(globals.isEmpty(),
                "the reads of a global of another module: " + globals);
    }

    @Test
    @DisplayName("the global of the module is in the model all the same")
    void theGlobalOfTheModuleIsInTheModelAllTheSame() {
        SystemModel model = model();

        // The model holds the global of the module: the rule that reads a
        // global across the modules is the one that is wrong, and not the
        // model that misses the global.
        assertTrue(model.packages().stream()
                        .flatMap(pkg -> pkg.fields().stream())
                        .anyMatch(field -> field.simpleName().equals("repr")),
                "the global of the module is not in the model");
    }
}
